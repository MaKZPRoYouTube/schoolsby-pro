namespace RedragonRGBSync.Effects;

using System;
using RedragonRGBSync.Core;

/// <summary>
/// Renders a dynamic spatial rainbow wave across the keyboard in multiple directions.
/// </summary>
public class RainbowWaveEffect : BaseEffect
{
    private double _phase;

    /// <inheritdoc/>
    public override string Name => "Rainbow Wave";

    /// <inheritdoc/>
    public override string Description => "Sweeps a smooth rainbow wave across the device in configurable directions.";

    /// <inheritdoc/>
    public override EffectType Type => EffectType.RainbowWave;

    /// <summary>
    /// Initializes a new instance of the <see cref="RainbowWaveEffect"/> class.
    /// </summary>
    public RainbowWaveEffect()
    {
        RegisterParameter(new EffectParameter(
            Name: "Speed",
            DisplayName: "Wave Speed",
            ValueType: typeof(double),
            DefaultValue: 1.0,
            MinValue: 0.1,
            MaxValue: 5.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "Direction",
            DisplayName: "Wave Direction (Left/Right/Up/Down/Radial)",
            ValueType: typeof(string),
            DefaultValue: "Right"
        ));

        RegisterParameter(new EffectParameter(
            Name: "WaveLength",
            DisplayName: "Wave Length (LEDs per cycle)",
            ValueType: typeof(double),
            DefaultValue: 20.0,
            MinValue: 5.0,
            MaxValue: 100.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "Saturation",
            DisplayName: "Saturation",
            ValueType: typeof(double),
            DefaultValue: 1.0,
            MinValue: 0.0,
            MaxValue: 1.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "Brightness",
            DisplayName: "Brightness",
            ValueType: typeof(double),
            DefaultValue: 1.0,
            MinValue: 0.0,
            MaxValue: 1.0
        ));
    }

    /// <inheritdoc/>
    public override void Reset()
    {
        base.Reset();
        _phase = 0.0;
    }

    /// <inheritdoc/>
    public override RGBColor[] Update(double deltaTime, int ledCount)
    {
        if (ledCount <= 0)
        {
            return Array.Empty<RGBColor>();
        }

        var speed = Math.Clamp(GetParam<double>("Speed"), 0.1, 5.0);
        var direction = (GetParam<string>("Direction") ?? "Right").Trim();
        var waveLength = Math.Clamp(GetParam<double>("WaveLength"), 5.0, 100.0);
        var saturation = Math.Clamp(GetParam<double>("Saturation"), 0.0, 1.0);
        var brightness = Math.Clamp(GetParam<double>("Brightness"), 0.0, 1.0);

        // Advance phase
        _phase = WrapAngle(_phase + (deltaTime * speed * 360.0));

        double cyclesAcrossBoard = Math.Max(1.0, ledCount / waveLength);
        var colors = new RGBColor[ledCount];

        for (int i = 0; i < ledCount; i++)
        {
            var (normX, normY) = GetLedCoordinates(i, ledCount);

            double spatialCoord = direction.ToLowerInvariant() switch
            {
                "left" => 1.0 - normX,
                "up" => 1.0 - normY,
                "down" => normY,
                "radial" => Math.Sqrt(Math.Pow(normX - 0.5, 2) + Math.Pow(normY - 0.5, 2)) * 1.5,
                _ => normX // "right" or default
            };

            double hue = WrapAngle((spatialCoord * cyclesAcrossBoard * 360.0) - _phase);
            colors[i] = RGBColor.FromHSV(hue, saturation, brightness);
        }

        return colors;
    }
}
