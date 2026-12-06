namespace RedragonRGBSync.Effects;

using System;
using RedragonRGBSync.Core;

/// <summary>
/// Simulates twinkling stars by fading random LEDs in and out at varied phases and colors.
/// </summary>
public class StarlightEffect : BaseEffect
{
    private struct Star
    {
        public bool IsActive;
        public double Phase; // 0.0 to Math.PI
        public double Speed;
        public RGBColor Color;
    }

    private Star[] _stars = Array.Empty<Star>();

    /// <inheritdoc/>
    public override string Name => "Starlight";

    /// <inheritdoc/>
    public override string Description => "Random keys twinkle smoothly like stars against a night sky.";

    /// <inheritdoc/>
    public override EffectType Type => EffectType.Starlight;

    /// <summary>
    /// Initializes a new instance of the <see cref="StarlightEffect"/> class.
    /// </summary>
    public StarlightEffect()
    {
        RegisterParameter(new EffectParameter(
            Name: "Color1",
            DisplayName: "Primary Star Color",
            ValueType: typeof(RGBColor),
            DefaultValue: new RGBColor(255, 255, 255)
        ));

        RegisterParameter(new EffectParameter(
            Name: "Color2",
            DisplayName: "Secondary Star Color",
            ValueType: typeof(RGBColor),
            DefaultValue: new RGBColor(100, 180, 255)
        ));

        RegisterParameter(new EffectParameter(
            Name: "Density",
            DisplayName: "Star Density",
            ValueType: typeof(double),
            DefaultValue: 0.1,
            MinValue: 0.01,
            MaxValue: 0.5
        ));

        RegisterParameter(new EffectParameter(
            Name: "FadeSpeed",
            DisplayName: "Twinkle Speed",
            ValueType: typeof(double),
            DefaultValue: 1.5,
            MinValue: 0.1,
            MaxValue: 5.0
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
            for (int i = 0; i < _stars.Length; i++)
            {
                _stars[i] = default;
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

            var color1 = GetParam<RGBColor>("Color1");
            var color2 = GetParam<RGBColor>("Color2");
            var density = Math.Clamp(GetParam<double>("Density"), 0.01, 0.5);
            var fadeSpeed = Math.Clamp(GetParam<double>("FadeSpeed"), 0.1, 5.0);
            var backgroundColor = GetParam<RGBColor>("BackgroundColor");

            var colors = new RGBColor[ledCount];

            for (int i = 0; i < ledCount; i++)
            {
                ref var star = ref _stars[i];

                if (star.IsActive)
                {
                    star.Phase += deltaTime * star.Speed;
                    if (star.Phase >= Math.PI)
                    {
                        star.IsActive = false;
                        colors[i] = backgroundColor;
                    }
                    else
                    {
                        // Sinusoidal brightness curve (0 -> 1 -> 0)
                        double brightness = Math.Sin(star.Phase);
                        colors[i] = backgroundColor.Blend(star.Color, brightness);
                    }
                }
                else
                {
                    colors[i] = backgroundColor;

                    // Probability to trigger a new star
                    if (_random.NextDouble() < (density * deltaTime * 2.0))
                    {
                        star.IsActive = true;
                        star.Phase = 0.0;
                        // Vary speed by +-30%
                        star.Speed = fadeSpeed * (0.7 + (_random.NextDouble() * 0.6));
                        // Blend between color1 and color2
                        double blendFactor = _random.NextDouble();
                        star.Color = color1.Blend(color2, blendFactor);
                    }
                }
            }

            return colors;
        }
    }

    private void EnsureCapacity(int count)
    {
        if (count > _stars.Length)
        {
            int newSize = Math.Max(count, _stars.Length * 2);
            Array.Resize(ref _stars, newSize);
        }
    }
}
