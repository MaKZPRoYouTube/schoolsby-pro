namespace RedragonRGBSync.Effects;

using System;
using RedragonRGBSync.Core;

/// <summary>
/// Displays solid static lighting or a fixed gradient across all device LEDs.
/// </summary>
public class StaticEffect : BaseEffect
{
    /// <inheritdoc/>
    public override string Name => "Static";

    /// <inheritdoc/>
    public override string Description => "Displays solid static colors or a static linear gradient.";

    /// <inheritdoc/>
    public override EffectType Type => EffectType.Static;

    /// <summary>
    /// Initializes a new instance of the <see cref="StaticEffect"/> class.
    /// </summary>
    public StaticEffect()
    {
        RegisterParameter(new EffectParameter(
            Name: "Color",
            DisplayName: "Primary Color",
            ValueType: typeof(RGBColor),
            DefaultValue: new RGBColor(255, 0, 0)
        ));

        RegisterParameter(new EffectParameter(
            Name: "SecondaryColor",
            DisplayName: "Secondary Color",
            ValueType: typeof(RGBColor),
            DefaultValue: new RGBColor(0, 0, 255)
        ));

        RegisterParameter(new EffectParameter(
            Name: "EnableGradient",
            DisplayName: "Enable Gradient",
            ValueType: typeof(bool),
            DefaultValue: false
        ));
    }

    /// <inheritdoc/>
    public override RGBColor[] Update(double deltaTime, int ledCount)
    {
        if (ledCount <= 0)
        {
            return Array.Empty<RGBColor>();
        }

        var primary = GetParam<RGBColor>("Color");
        var secondary = GetParam<RGBColor>("SecondaryColor");
        var enableGradient = GetParam<bool>("EnableGradient");

        var colors = new RGBColor[ledCount];

        if (!enableGradient || ledCount == 1)
        {
            Array.Fill(colors, primary);
            return colors;
        }

        double denominator = Math.Max(1, ledCount - 1);
        for (int i = 0; i < ledCount; i++)
        {
            double factor = i / denominator;
            colors[i] = primary.Blend(secondary, factor);
        }

        return colors;
    }
}
