namespace RedragonRGBSync.Effects;

using System;
using System.Collections.Generic;
using RedragonRGBSync.Core;

/// <summary>
/// Renders a moving gradient wave using an arbitrary list of custom keyframe colors.
/// </summary>
public class GradientWaveEffect : BaseEffect
{
    private double _phase;
    private bool _bounceForward = true;

    /// <inheritdoc/>
    public override string Name => "Gradient Wave";

    /// <inheritdoc/>
    public override string Description => "Sweeps a custom multi-color gradient across the keyboard with smooth blending.";

    /// <inheritdoc/>
    public override EffectType Type => EffectType.GradientWave;

    /// <summary>
    /// Initializes a new instance of the <see cref="GradientWaveEffect"/> class.
    /// </summary>
    public GradientWaveEffect()
    {
        var defaultPalette = new List<RGBColor>
        {
            new(255, 0, 0),     // Red
            new(255, 127, 0),   // Orange
            new(255, 255, 0),   // Yellow
            new(0, 255, 0),     // Green
            new(0, 200, 255),   // Cyan
            new(0, 50, 255),    // Blue
            new(160, 32, 240)   // Purple
        };

        RegisterParameter(new EffectParameter(
            Name: "Colors",
            DisplayName: "Gradient Colors",
            ValueType: typeof(List<RGBColor>),
            DefaultValue: defaultPalette
        ));

        RegisterParameter(new EffectParameter(
            Name: "Speed",
            DisplayName: "Wave Speed",
            ValueType: typeof(double),
            DefaultValue: 1.0,
            MinValue: 0.1,
            MaxValue: 5.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "WaveLength",
            DisplayName: "Wave Length (LEDs)",
            ValueType: typeof(double),
            DefaultValue: 20.0,
            MinValue: 5.0,
            MaxValue: 100.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "Direction",
            DisplayName: "Direction (Forward/Backward/Bounce)",
            ValueType: typeof(string),
            DefaultValue: "Forward"
        ));
    }

    /// <inheritdoc/>
    public override void Reset()
    {
        base.Reset();
        _phase = 0.0;
        _bounceForward = true;
    }

    /// <inheritdoc/>
    public override RGBColor[] Update(double deltaTime, int ledCount)
    {
        if (ledCount <= 0)
        {
            return Array.Empty<RGBColor>();
        }

        var colorsParam = GetParam<List<RGBColor>>("Colors");
        var palette = (colorsParam is { Count: > 0 }) ? colorsParam : new List<RGBColor> { new(255, 0, 0), new(0, 0, 255) };
        var speed = Math.Clamp(GetParam<double>("Speed"), 0.1, 5.0);
        var waveLength = Math.Clamp(GetParam<double>("WaveLength"), 5.0, 100.0);
        var direction = (GetParam<string>("Direction") ?? "Forward").Trim().ToLowerInvariant();

        if (direction == "bounce")
        {
            double step = deltaTime * speed * 0.5;
            if (_bounceForward)
            {
                _phase += step;
                if (_phase >= 1.0)
                {
                    _phase = 1.0;
                    _bounceForward = false;
                }
            }
            else
            {
                _phase -= step;
                if (_phase <= 0.0)
                {
                    _phase = 0.0;
                    _bounceForward = true;
                }
            }
        }
        else if (direction == "backward")
        {
            _phase = (_phase - (deltaTime * speed * 0.5)) % 1.0;
            if (_phase < 0.0) _phase += 1.0;
        }
        else // "forward"
        {
            _phase = (_phase + (deltaTime * speed * 0.5)) % 1.0;
        }

        var result = new RGBColor[ledCount];

        for (int i = 0; i < ledCount; i++)
        {
            double spatialOffset = (double)i / waveLength;
            double t = (spatialOffset - _phase) % 1.0;
            if (t < 0.0) t += 1.0;

            result[i] = SampleGradient(palette, t);
        }

        return result;
    }

    private static RGBColor SampleGradient(IReadOnlyList<RGBColor> palette, double t)
    {
        if (palette.Count == 1)
        {
            return palette[0];
        }

        double scaled = t * palette.Count;
        int index = (int)scaled % palette.Count;
        int nextIndex = (index + 1) % palette.Count;
        double localT = scaled - Math.Floor(scaled);

        return palette[index].Blend(palette[nextIndex], localT);
    }
}
