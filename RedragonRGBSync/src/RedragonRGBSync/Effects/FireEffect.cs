namespace RedragonRGBSync.Effects;

using System;
using RedragonRGBSync.Core;

/// <summary>
/// Simulates realistic flames rising across the keyboard with heat diffusion and sparking.
/// </summary>
public class FireEffect : BaseEffect
{
    private const int Rows = 6;
    private const int Cols = 18;
    private readonly byte[,] _heatMap = new byte[Cols, Rows];
    private double _timeAccumulator;

    /// <inheritdoc/>
    public override string Name => "Fire";

    /// <inheritdoc/>
    public override string Description => "Simulates realistic burning flames rising from the bottom of the keyboard.";

    /// <inheritdoc/>
    public override EffectType Type => EffectType.Fire;

    /// <summary>
    /// Initializes a new instance of the <see cref="FireEffect"/> class.
    /// </summary>
    public FireEffect()
    {
        RegisterParameter(new EffectParameter(
            Name: "Intensity",
            DisplayName: "Fire Intensity",
            ValueType: typeof(double),
            DefaultValue: 0.85,
            MinValue: 0.1,
            MaxValue: 1.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "Cooling",
            DisplayName: "Cooling Rate (0-255)",
            ValueType: typeof(double),
            DefaultValue: 55.0,
            MinValue: 0.0,
            MaxValue: 255.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "Sparking",
            DisplayName: "Sparking Probability (0-255)",
            ValueType: typeof(double),
            DefaultValue: 120.0,
            MinValue: 0.0,
            MaxValue: 255.0
        ));

        RegisterParameter(new EffectParameter(
            Name: "Speed",
            DisplayName: "Simulation Speed",
            ValueType: typeof(double),
            DefaultValue: 1.0,
            MinValue: 0.1,
            MaxValue: 3.0
        ));
    }

    /// <inheritdoc/>
    public override void Reset()
    {
        base.Reset();
        lock (_lock)
        {
            Array.Clear(_heatMap, 0, _heatMap.Length);
            _timeAccumulator = 0.0;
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
            var intensity = Math.Clamp(GetParam<double>("Intensity"), 0.1, 1.0);
            var cooling = Math.Clamp(GetParam<double>("Cooling"), 0.0, 255.0);
            var sparking = Math.Clamp(GetParam<double>("Sparking"), 0.0, 255.0);
            var speed = Math.Clamp(GetParam<double>("Speed"), 0.1, 3.0);

            // Update simulation at fixed rate (~30 Hz)
            const double stepTime = 1.0 / 30.0;
            _timeAccumulator += deltaTime * speed;

            while (_timeAccumulator >= stepTime)
            {
                StepSimulation(cooling, sparking);
                _timeAccumulator -= stepTime;
            }

            var colors = new RGBColor[ledCount];

            for (int i = 0; i < ledCount; i++)
            {
                var (normX, normY) = GetLedCoordinates(i, ledCount);
                int col = Math.Clamp((int)(normX * Cols), 0, Cols - 1);
                int row = Math.Clamp((int)(normY * Rows), 0, Rows - 1);

                byte heat = _heatMap[col, row];
                colors[i] = MapHeatToColor(heat, intensity);
            }

            return colors;
        }
    }

    private void StepSimulation(double cooling, double sparking)
    {
        // Step 1: Cool down every cell
        for (int x = 0; x < Cols; x++)
        {
            for (int y = 0; y < Rows; y++)
            {
                int cool = _random.Next(0, (int)((cooling * 10.0 / Rows) + 2));
                _heatMap[x, y] = (byte)Math.Max(0, _heatMap[x, y] - cool);
            }
        }

        // Step 2: Heat diffuses and drifts upward (from row 5 bottom to row 0 top)
        for (int y = 0; y < Rows - 1; y++)
        {
            for (int x = 0; x < Cols; x++)
            {
                int belowY = y + 1;
                int leftX = (x > 0) ? x - 1 : x;
                int rightX = (x < Cols - 1) ? x + 1 : x;

                // Average heat from the cells below
                int heatBelow = (_heatMap[leftX, belowY] + _heatMap[x, belowY] + _heatMap[rightX, belowY]) / 3;
                _heatMap[x, y] = (byte)Math.Clamp(heatBelow, 0, 255);
            }
        }

        // Step 3: Randomly ignite new sparks at the bottom row (y = Rows - 1)
        for (int x = 0; x < Cols; x++)
        {
            if (_random.Next(255) < sparking)
            {
                int sparkHeat = _random.Next(160, 255);
                _heatMap[x, Rows - 1] = (byte)Math.Clamp(_heatMap[x, Rows - 1] + sparkHeat, 0, 255);
            }
        }
    }

    private static RGBColor MapHeatToColor(byte heat, double intensity)
    {
        byte r, g, b;

        // Palette mapping: Black -> Red -> Yellow -> White
        if (heat < 85)
        {
            r = (byte)Math.Clamp(heat * 3, 0, 255);
            g = 0;
            b = 0;
        }
        else if (heat < 170)
        {
            r = 255;
            g = (byte)Math.Clamp((heat - 85) * 3, 0, 255);
            b = 0;
        }
        else
        {
            r = 255;
            g = 255;
            b = (byte)Math.Clamp((heat - 170) * 3, 0, 255);
        }

        var color = new RGBColor(r, g, b);
        return intensity < 1.0 ? color.WithBrightness(intensity) : color;
    }
}
