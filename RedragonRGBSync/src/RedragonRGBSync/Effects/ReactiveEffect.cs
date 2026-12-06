namespace RedragonRGBSync.Effects;

using System;
using RedragonRGBSync.Core;

/// <summary>
/// Reacts to user key presses by lighting up the pressed key and smoothly fading it out.
/// </summary>
public class ReactiveEffect : BaseEffect
{
    private double[] _remainingFade = Array.Empty<double>();
    private RGBColor[] _keyColors = Array.Empty<RGBColor>();

    /// <inheritdoc/>
    public override string Name => "Reactive";

    /// <inheritdoc/>
    public override string Description => "Lights up individual keys upon press and smoothly fades back to background color.";

    /// <inheritdoc/>
    public override EffectType Type => EffectType.Reactive;

    /// <summary>
    /// Initializes a new instance of the <see cref="ReactiveEffect"/> class.
    /// </summary>
    public ReactiveEffect()
    {
        RegisterParameter(new EffectParameter(
            Name: "Color",
            DisplayName: "Reaction Color",
            ValueType: typeof(RGBColor),
            DefaultValue: new RGBColor(0, 255, 255)
        ));

        RegisterParameter(new EffectParameter(
            Name: "FadeTime",
            DisplayName: "Fade Time (seconds)",
            ValueType: typeof(double),
            DefaultValue: 1.0,
            MinValue: 0.1,
            MaxValue: 3.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "RandomColor",
            DisplayName: "Random Key Colors",
            ValueType: typeof(bool),
            DefaultValue: false
        ));

        RegisterParameter(new EffectParameter(
            Name: "BackgroundColor",
            DisplayName: "Background Color",
            ValueType: typeof(RGBColor),
            DefaultValue: RGBColor.Black
        ));
    }

    /// <inheritdoc/>
    public override void Initialize(int ledCount)
    {
        base.Initialize(ledCount);
        EnsureCapacity(ledCount);
    }

    /// <inheritdoc/>
    public override void Reset()
    {
        base.Reset();
        lock (_lock)
        {
            Array.Clear(_remainingFade);
            Array.Clear(_keyColors);
        }
    }

    /// <inheritdoc/>
    public override void OnKeyEvent(int keyIndex, bool pressed)
    {
        if (!pressed)
        {
            return;
        }

        lock (_lock)
        {
            EnsureCapacity(keyIndex + 1);

            if (keyIndex >= 0 && keyIndex < _remainingFade.Length)
            {
                var fadeTime = Math.Clamp(GetParam<double>("FadeTime"), 0.1, 3.0);
                var randomColor = GetParam<bool>("RandomColor");
                var baseColor = GetParam<RGBColor>("Color");

                _remainingFade[keyIndex] = fadeTime;
                _keyColors[keyIndex] = randomColor
                    ? RGBColor.FromHSV(_random.NextDouble() * 360.0, 1.0, 1.0)
                    : baseColor;
            }
        }
    }

    /// <inheritdoc/>
    public override RGBColor[] Update(double deltaTime, int ledCount)
    {
        if (ledCount <= 0)
        {
            return Array.Empty<RGBColor>();
        }

        lock (_lock)
        {
            EnsureCapacity(ledCount);

            var fadeTime = Math.Clamp(GetParam<double>("FadeTime"), 0.1, 3.0);
            var backgroundColor = GetParam<RGBColor>("BackgroundColor");
            var colors = new RGBColor[ledCount];

            for (int i = 0; i < ledCount; i++)
            {
                if (_remainingFade[i] > 0.0)
                {
                    _remainingFade[i] = Math.Max(0.0, _remainingFade[i] - deltaTime);
                    double ratio = Math.Clamp(_remainingFade[i] / fadeTime, 0.0, 1.0);
                    colors[i] = backgroundColor.Blend(_keyColors[i], ratio);
                }
                else
                {
                    colors[i] = backgroundColor;
                }
            }

            return colors;
        }
    }

    private void EnsureCapacity(int count)
    {
        if (count > _remainingFade.Length)
        {
            int newSize = Math.Max(count, _remainingFade.Length * 2);
            Array.Resize(ref _remainingFade, newSize);
            Array.Resize(ref _keyColors, newSize);
        }
    }
}
