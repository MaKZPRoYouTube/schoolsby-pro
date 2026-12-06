namespace RedragonRGBSync.Effects;

using System;
using RedragonRGBSync.Core;

/// <summary>
/// Pulses lighting between colors using a smooth sinusoidal breathing curve.
/// </summary>
public class BreathingEffect : BaseEffect
{
    private RGBColor _randomColorCurrent = new(255, 0, 0);
    private RGBColor _randomColorNext = new(0, 255, 0);
    private double _previousPhase;

    /// <inheritdoc/>
    public override string Name => "Breathing";

    /// <inheritdoc/>
    public override string Description => "Smoothly pulses lighting between colors or fades in and out.";

    /// <inheritdoc/>
    public override EffectType Type => EffectType.Breathing;

    /// <summary>
    /// Initializes a new instance of the <see cref="BreathingEffect"/> class.
    /// </summary>
    public BreathingEffect()
    {
        RegisterParameter(new EffectParameter(
            Name: "Color1",
            DisplayName: "Primary Color",
            ValueType: typeof(RGBColor),
            DefaultValue: new RGBColor(255, 0, 0)
        ));

        RegisterParameter(new EffectParameter(
            Name: "Color2",
            DisplayName: "Secondary Color",
            ValueType: typeof(RGBColor),
            DefaultValue: new RGBColor(0, 150, 255)
        ));

        RegisterParameter(new EffectParameter(
            Name: "Speed",
            DisplayName: "Breathing Speed",
            ValueType: typeof(double),
            DefaultValue: 1.0,
            MinValue: 0.1,
            MaxValue: 5.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "Mode",
            DisplayName: "Breathing Mode (Single/Dual/Random)",
            ValueType: typeof(string),
            DefaultValue: "Single"
        ));
    }

    /// <inheritdoc/>
    public override void Reset()
    {
        base.Reset();
        _previousPhase = 0.0;
        _randomColorCurrent = GenerateRandomColor();
        _randomColorNext = GenerateRandomColor();
    }

    /// <inheritdoc/>
    public override RGBColor[] Update(double deltaTime, int ledCount)
    {
        if (ledCount <= 0)
        {
            return Array.Empty<RGBColor>();
        }

        var color1 = GetParam<RGBColor>("Color1");
        var color2 = GetParam<RGBColor>("Color2");
        var speed = Math.Clamp(GetParam<double>("Speed"), 0.1, 5.0);
        var mode = (GetParam<string>("Mode") ?? "Single").Trim();

        _elapsed += deltaTime * speed;

        // Normalized phase in [0, 1)
        double currentCycle = _elapsed;
        double phase = currentCycle - Math.Floor(currentCycle);

        // Sinusoidal factor 0.0 -> 1.0 -> 0.0
        double factor = (Math.Sin((phase * Math.PI * 2.0) - (Math.PI / 2.0)) + 1.0) / 2.0;

        // Check if cycle wrapped to pick new colors in Random mode
        if (phase < _previousPhase)
        {
            _randomColorCurrent = _randomColorNext;
            _randomColorNext = GenerateRandomColor();
        }
        _previousPhase = phase;

        RGBColor resultColor;
        if (mode.Equals("Dual", StringComparison.OrdinalIgnoreCase))
        {
            resultColor = color1.Blend(color2, factor);
        }
        else if (mode.Equals("Random", StringComparison.OrdinalIgnoreCase))
        {
            resultColor = _randomColorCurrent.Blend(_randomColorNext, factor).WithBrightness(factor);
        }
        else // Single mode
        {
            resultColor = color1.WithBrightness(factor);
        }

        var colors = new RGBColor[ledCount];
        Array.Fill(colors, resultColor);
        return colors;
    }

    private RGBColor GenerateRandomColor()
    {
        double hue = _random.NextDouble() * 360.0;
        return RGBColor.FromHSV(hue, 1.0, 1.0);
    }
}
