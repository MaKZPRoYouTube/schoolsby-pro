namespace RedragonRGBSync.Effects;

using System;
using System.Collections.Generic;
using RedragonRGBSync.Core;

/// <summary>
/// Spawns expanding circular ripples across the keyboard triggered by key presses.
/// </summary>
public class RippleEffect : BaseEffect
{
    private sealed class ActiveRipple
    {
        public double OriginX { get; set; }
        public double OriginY { get; set; }
        public double Elapsed { get; set; }
        public double MaxLife { get; set; }
        public RGBColor Color { get; set; }
    }

    private readonly List<ActiveRipple> _ripples = new();

    /// <inheritdoc/>
    public override string Name => "Ripple";

    /// <inheritdoc/>
    public override string Description => "Spreads circular ripples outward from pressed keys across the keyboard layout.";

    /// <inheritdoc/>
    public override EffectType Type => EffectType.Ripple;

    /// <summary>
    /// Initializes a new instance of the <see cref="RippleEffect"/> class.
    /// </summary>
    public RippleEffect()
    {
        RegisterParameter(new EffectParameter(
            Name: "Color",
            DisplayName: "Ripple Color",
            ValueType: typeof(RGBColor),
            DefaultValue: new RGBColor(0, 150, 255)
        ));

        RegisterParameter(new EffectParameter(
            Name: "Speed",
            DisplayName: "Ripple Speed",
            ValueType: typeof(double),
            DefaultValue: 12.0,
            MinValue: 1.0,
            MaxValue: 50.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "FadeTime",
            DisplayName: "Ripple Duration (s)",
            ValueType: typeof(double),
            DefaultValue: 1.5,
            MinValue: 0.2,
            MaxValue: 5.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "RandomColor",
            DisplayName: "Random Ripple Color",
            ValueType: typeof(bool),
            DefaultValue: false
        ));

        RegisterParameter(new EffectParameter(
            Name: "RippleWidth",
            DisplayName: "Wave Width",
            ValueType: typeof(double),
            DefaultValue: 1.8,
            MinValue: 0.5,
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
    public override void Reset()
    {
        base.Reset();
        lock (_lock)
        {
            _ripples.Clear();
        }
    }

    /// <inheritdoc/>
    public override void OnKeyEvent(int keyIndex, bool pressed)
    {
        if (!pressed || _ledCount <= 0)
        {
            return;
        }

        lock (_lock)
        {
            var (normX, normY) = GetLedCoordinates(keyIndex, _ledCount);
            var fadeTime = Math.Clamp(GetParam<double>("FadeTime"), 0.2, 5.0);
            var randomColor = GetParam<bool>("RandomColor");
            var baseColor = GetParam<RGBColor>("Color");

            _ripples.Add(new ActiveRipple
            {
                OriginX = normX * 18.0,
                OriginY = normY * 6.0,
                Elapsed = 0.0,
                MaxLife = fadeTime,
                Color = randomColor ? RGBColor.FromHSV(_random.NextDouble() * 360.0, 1.0, 1.0) : baseColor
            });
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
            _ledCount = ledCount;
            var speed = Math.Clamp(GetParam<double>("Speed"), 1.0, 50.0);
            var rippleWidth = Math.Clamp(GetParam<double>("RippleWidth"), 0.5, 5.0);
            var backgroundColor = GetParam<RGBColor>("BackgroundColor");

            // Advance and prune ripples
            for (int i = _ripples.Count - 1; i >= 0; i--)
            {
                _ripples[i].Elapsed += deltaTime;
                if (_ripples[i].Elapsed >= _ripples[i].MaxLife)
                {
                    _ripples.RemoveAt(i);
                }
            }

            var colors = new RGBColor[ledCount];
            Array.Fill(colors, backgroundColor);

            if (_ripples.Count == 0)
            {
                return colors;
            }

            for (int i = 0; i < ledCount; i++)
            {
                var (normX, normY) = GetLedCoordinates(i, ledCount);
                double gridX = normX * 18.0;
                double gridY = normY * 6.0;

                RGBColor ledColor = backgroundColor;

                foreach (var ripple in _ripples)
                {
                    double currentRadius = ripple.Elapsed * speed;
                    double lifeFactor = Math.Max(0.0, 1.0 - (ripple.Elapsed / ripple.MaxLife));

                    double dx = gridX - ripple.OriginX;
                    double dy = gridY - ripple.OriginY;
                    double dist = Math.Sqrt((dx * dx) + (dy * dy));

                    double delta = Math.Abs(dist - currentRadius);
                    if (delta < rippleWidth)
                    {
                        double intensity = Math.Cos(delta / rippleWidth * Math.PI * 0.5) * lifeFactor;
                        intensity = Math.Clamp(intensity, 0.0, 1.0);
                        ledColor = ledColor.Blend(ripple.Color, intensity);
                    }
                }

                colors[i] = ledColor;
            }

            return colors;
        }
    }
}
