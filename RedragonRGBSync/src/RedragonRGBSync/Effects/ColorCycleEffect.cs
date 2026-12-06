namespace RedragonRGBSync.Effects;

using System;
using RedragonRGBSync.Core;

/// <summary>
/// Synchronously cycles all LEDs through the continuous spectrum of hues over time.
/// </summary>
public class ColorCycleEffect : BaseEffect
{
    private double _currentHue;

    /// <inheritdoc/>
    public override string Name => "Color Cycle";

    /// <inheritdoc/>
    public override string Description => "Cycles all device LEDs through the entire rainbow spectrum synchronously.";

    /// <inheritdoc/>
    public override EffectType Type => EffectType.ColorCycle;

    /// <summary>
    /// Initializes a new instance of the <see cref="ColorCycleEffect"/> class.
    /// </summary>
    public ColorCycleEffect()
    {
        RegisterParameter(new EffectParameter(
            Name: "Speed",
            DisplayName: "Cycle Speed",
            ValueType: typeof(double),
            DefaultValue: 1.0,
            MinValue: 0.1,
            MaxValue: 5.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "Saturation",
            DisplayName: "Color Saturation",
            ValueType: typeof(double),
            DefaultValue: 1.0,
            MinValue: 0.0,
            MaxValue: 1.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "Value",
            DisplayName: "Brightness (Value)",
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
        _currentHue = 0.0;
    }

    /// <inheritdoc/>
    public override RGBColor[] Update(double deltaTime, int ledCount)
    {
        if (ledCount <= 0)
        {
            return Array.Empty<RGBColor>();
        }

        var speed = Math.Clamp(GetParam<double>("Speed"), 0.1, 5.0);
        var saturation = Math.Clamp(GetParam<double>("Saturation"), 0.0, 1.0);
        var value = Math.Clamp(GetParam<double>("Value"), 0.0, 1.0);

        // 60 degrees per second at base speed 1.0 (full cycle in 6 seconds)
        _currentHue = WrapAngle(_currentHue + (deltaTime * speed * 60.0));

        var currentColor = RGBColor.FromHSV(_currentHue, saturation, value);

        var colors = new RGBColor[ledCount];
        Array.Fill(colors, currentColor);
        return colors;
    }
}
