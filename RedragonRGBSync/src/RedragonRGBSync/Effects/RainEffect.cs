namespace RedragonRGBSync.Effects;

using System;
using System.Collections.Generic;
using RedragonRGBSync.Core;

/// <summary>
/// Simulates digital Matrix-style falling rain with glowing heads and fading trails.
/// </summary>
public class RainEffect : BaseEffect
{
    private const int Rows = 6;
    private const int Cols = 18;

    private sealed class RainDrop
    {
        public int Column { get; set; }
        public double CurrentRow { get; set; }
        public double Speed { get; set; }
        public int TrailLength { get; set; }
    }

    private readonly List<RainDrop> _drops = new();

    /// <inheritdoc/>
    public override string Name => "Rain";

    /// <inheritdoc/>
    public override string Description => "Simulates digital code matrix rain falling down the columns of the keyboard.";

    /// <inheritdoc/>
    public override EffectType Type => EffectType.Rain;

    /// <summary>
    /// Initializes a new instance of the <see cref="RainEffect"/> class.
    /// </summary>
    public RainEffect()
    {
        RegisterParameter(new EffectParameter(
            Name: "Color",
            DisplayName: "Rain Trail Color",
            ValueType: typeof(RGBColor),
            DefaultValue: new RGBColor(0, 255, 70)
        ));

        RegisterParameter(new EffectParameter(
            Name: "HeadColor",
            DisplayName: "Drop Head Color",
            ValueType: typeof(RGBColor),
            DefaultValue: new RGBColor(220, 255, 220)
        ));

        RegisterParameter(new EffectParameter(
            Name: "Speed",
            DisplayName: "Fall Speed",
            ValueType: typeof(double),
            DefaultValue: 3.5,
            MinValue: 0.5,
            MaxValue: 10.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "Density",
            DisplayName: "Drop Frequency / Density",
            ValueType: typeof(double),
            DefaultValue: 0.15,
            MinValue: 0.01,
            MaxValue: 0.5
        ));

        RegisterParameter(new EffectParameter(
            Name: "TrailLength",
            DisplayName: "Trail Length (Keys)",
            ValueType: typeof(int),
            DefaultValue: 4,
            MinValue: 1,
            MaxValue: 10
        ));

        RegisterParameter(new EffectParameter(
            Name: "BackgroundColor",
            DisplayName: "Background Color",
            ValueType: typeof(RGBColor),
            DefaultValue: RGBColor.Black
        ));
    }

    /// <inheritdoc/>
    public override void Reset()
    {
        base.Reset();
        lock (_lock)
        {
            _drops.Clear();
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
            var trailColor = GetParam<RGBColor>("Color");
            var headColor = GetParam<RGBColor>("HeadColor");
            var baseSpeed = Math.Clamp(GetParam<double>("Speed"), 0.5, 10.0);
            var density = Math.Clamp(GetParam<double>("Density"), 0.01, 0.5);
            var trailLength = Math.Clamp(GetParam<int>("TrailLength"), 1, 10);
            var backgroundColor = GetParam<RGBColor>("BackgroundColor");

            // Advance existing drops
            for (int i = _drops.Count - 1; i >= 0; i--)
            {
                var drop = _drops[i];
                drop.CurrentRow += deltaTime * drop.Speed;

                if (drop.CurrentRow - drop.TrailLength > Rows)
                {
                    _drops.RemoveAt(i);
                }
            }

            // Spawn new drops across columns
            for (int col = 0; col < Cols; col++)
            {
                if (_random.NextDouble() < (density * deltaTime * 3.0))
                {
                    _drops.Add(new RainDrop
                    {
                        Column = col,
                        CurrentRow = -_random.NextDouble() * 2.0,
                        Speed = baseSpeed * (0.8 + (_random.NextDouble() * 0.4)),
                        TrailLength = trailLength
                    });
                }
            }

            var colors = new RGBColor[ledCount];

            for (int i = 0; i < ledCount; i++)
            {
                var (normX, normY) = GetLedCoordinates(i, ledCount);
                int col = Math.Clamp((int)(normX * Cols), 0, Cols - 1);
                int row = Math.Clamp((int)(normY * Rows), 0, Rows - 1);

                RGBColor pixelColor = backgroundColor;

                foreach (var drop in _drops)
                {
                    if (drop.Column != col)
                    {
                        continue;
                    }

                    double distFromHead = drop.CurrentRow - row;
                    if (distFromHead >= 0.0 && distFromHead < drop.TrailLength)
                    {
                        if (distFromHead < 0.75)
                        {
                            // Bright drop head
                            double headFactor = 1.0 - (distFromHead / 0.75);
                            pixelColor = pixelColor.Blend(headColor, headFactor);
                        }
                        else
                        {
                            // Fading tail
                            double tailFactor = 1.0 - (distFromHead / drop.TrailLength);
                            pixelColor = pixelColor.Blend(trailColor, Math.Clamp(tailFactor, 0.0, 1.0));
                        }
                    }
                }

                colors[i] = pixelColor;
            }

            return colors;
        }
    }
}
