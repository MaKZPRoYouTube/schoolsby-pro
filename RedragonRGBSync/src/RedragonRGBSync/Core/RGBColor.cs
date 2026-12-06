namespace RedragonRGBSync.Core;

/// <summary>
/// Represents an 8-bit per channel RGB color value used throughout the RGB synchronization pipeline.
/// </summary>
/// <param name="R">Red channel intensity (0–255).</param>
/// <param name="G">Green channel intensity (0–255).</param>
/// <param name="B">Blue channel intensity (0–255).</param>
public readonly record struct RGBColor(byte R, byte G, byte B)
{
    #region Static Presets

    /// <summary>Black / Off (0, 0, 0).</summary>
    public static readonly RGBColor Black = new(0, 0, 0);

    /// <summary>Pure White (255, 255, 255).</summary>
    public static readonly RGBColor White = new(255, 255, 255);

    /// <summary>Pure Red (255, 0, 0).</summary>
    public static readonly RGBColor Red = new(255, 0, 0);

    /// <summary>Pure Green (0, 255, 0).</summary>
    public static readonly RGBColor Green = new(0, 255, 0);

    /// <summary>Pure Blue (0, 0, 255).</summary>
    public static readonly RGBColor Blue = new(0, 0, 255);

    /// <summary>Yellow (255, 255, 0).</summary>
    public static readonly RGBColor Yellow = new(255, 255, 0);

    /// <summary>Cyan (0, 255, 255).</summary>
    public static readonly RGBColor Cyan = new(0, 255, 255);

    /// <summary>Magenta (255, 0, 255).</summary>
    public static readonly RGBColor Magenta = new(255, 0, 255);

    /// <summary>Orange (255, 165, 0).</summary>
    public static readonly RGBColor Orange = new(255, 165, 0);

    /// <summary>Purple (128, 0, 128).</summary>
    public static readonly RGBColor Purple = new(128, 0, 128);

    /// <summary>Pink (255, 192, 203).</summary>
    public static readonly RGBColor Pink = new(255, 192, 203);

    #endregion

    #region Color Conversions

    /// <summary>
    /// Creates an <see cref="RGBColor"/> from HSV (Hue, Saturation, Value) coordinates.
    /// </summary>
    /// <param name="h">Hue angle in degrees [0, 360).</param>
    /// <param name="s">Saturation in range [0, 1].</param>
    /// <param name="v">Value (brightness) in range [0, 1].</param>
    /// <returns>Calculated <see cref="RGBColor"/>.</returns>
    public static RGBColor FromHSV(double h, double s, double v)
    {
        h = ((h % 360.0) + 360.0) % 360.0;
        s = Math.Clamp(s, 0.0, 1.0);
        v = Math.Clamp(v, 0.0, 1.0);

        double c = v * s;
        double x = c * (1.0 - Math.Abs((h / 60.0 % 2.0) - 1.0));
        double m = v - c;

        (double rPrime, double gPrime, double bPrime) = (h / 60.0) switch
        {
            < 1.0 => (c, x, 0.0),
            < 2.0 => (x, c, 0.0),
            < 3.0 => (0.0, c, x),
            < 4.0 => (0.0, x, c),
            < 5.0 => (x, 0.0, c),
            _ => (c, 0.0, x)
        };

        byte r = (byte)Math.Clamp(Math.Round((rPrime + m) * 255.0), 0, 255);
        byte g = (byte)Math.Clamp(Math.Round((gPrime + m) * 255.0), 0, 255);
        byte b = (byte)Math.Clamp(Math.Round((bPrime + m) * 255.0), 0, 255);

        return new RGBColor(r, g, b);
    }

    /// <summary>
    /// Creates an <see cref="RGBColor"/> from HSL (Hue, Saturation, Lightness) coordinates.
    /// </summary>
    /// <param name="h">Hue angle in degrees [0, 360).</param>
    /// <param name="s">Saturation in range [0, 1].</param>
    /// <param name="l">Lightness in range [0, 1].</param>
    /// <returns>Calculated <see cref="RGBColor"/>.</returns>
    public static RGBColor FromHSL(double h, double s, double l)
    {
        h = ((h % 360.0) + 360.0) % 360.0;
        s = Math.Clamp(s, 0.0, 1.0);
        l = Math.Clamp(l, 0.0, 1.0);

        double c = (1.0 - Math.Abs(2.0 * l - 1.0)) * s;
        double x = c * (1.0 - Math.Abs((h / 60.0 % 2.0) - 1.0));
        double m = l - (c / 2.0);

        (double rPrime, double gPrime, double bPrime) = (h / 60.0) switch
        {
            < 1.0 => (c, x, 0.0),
            < 2.0 => (x, c, 0.0),
            < 3.0 => (0.0, c, x),
            < 4.0 => (0.0, x, c),
            < 5.0 => (x, 0.0, c),
            _ => (c, 0.0, x)
        };

        byte r = (byte)Math.Clamp(Math.Round((rPrime + m) * 255.0), 0, 255);
        byte g = (byte)Math.Clamp(Math.Round((gPrime + m) * 255.0), 0, 255);
        byte b = (byte)Math.Clamp(Math.Round((bPrime + m) * 255.0), 0, 255);

        return new RGBColor(r, g, b);
    }

    /// <summary>
    /// Converts this <see cref="RGBColor"/> to its HSV representation.
    /// </summary>
    /// <returns>A tuple of Hue [0, 360), Saturation [0, 1], and Value [0, 1].</returns>
    public (double h, double s, double v) ToHSV()
    {
        double r = R / 255.0;
        double g = G / 255.0;
        double b = B / 255.0;

        double max = Math.Max(r, Math.Max(g, b));
        double min = Math.Min(r, Math.Min(g, b));
        double delta = max - min;

        double h = 0.0;
        if (delta > 1e-6)
        {
            if (Math.Abs(max - r) < 1e-6)
            {
                h = 60.0 * (((g - b) / delta) % 6.0);
            }
            else if (Math.Abs(max - g) < 1e-6)
            {
                h = 60.0 * (((b - r) / delta) + 2.0);
            }
            else
            {
                h = 60.0 * (((r - g) / delta) + 4.0);
            }

            if (h < 0.0)
            {
                h += 360.0;
            }
        }

        double s = max > 1e-6 ? delta / max : 0.0;
        double v = max;

        return (h, s, v);
    }

    #endregion

    #region Color Manipulation

    /// <summary>
    /// Linearly blends this color with another color by a given factor.
    /// </summary>
    /// <param name="other">Target color to blend into.</param>
    /// <param name="factor">Interpolation factor between 0.0 (current color) and 1.0 (other color).</param>
    /// <returns>Blended color.</returns>
    public RGBColor Blend(RGBColor other, double factor)
    {
        factor = Math.Clamp(factor, 0.0, 1.0);
        byte r = (byte)Math.Clamp(Math.Round(R + (other.R - R) * factor), 0, 255);
        byte g = (byte)Math.Clamp(Math.Round(G + (other.G - G) * factor), 0, 255);
        byte b = (byte)Math.Clamp(Math.Round(B + (other.B - B) * factor), 0, 255);
        return new RGBColor(r, g, b);
    }

    /// <summary>
    /// Scales color channels by a brightness scalar factor in range [0, 1].
    /// </summary>
    /// <param name="brightness">Brightness factor between 0.0 (off) and 1.0 (full intensity).</param>
    /// <returns>Scaled color.</returns>
    public RGBColor WithBrightness(double brightness)
    {
        brightness = Math.Clamp(brightness, 0.0, 1.0);
        return Multiply(brightness);
    }

    /// <summary>
    /// Multiplies all color channels by a scalar factor.
    /// </summary>
    /// <param name="factor">Non-negative multiplier.</param>
    /// <returns>Multiplied color.</returns>
    public RGBColor Multiply(double factor)
    {
        if (factor <= 0.0) return Black;
        byte r = (byte)Math.Clamp(Math.Round(R * factor), 0, 255);
        byte g = (byte)Math.Clamp(Math.Round(G * factor), 0, 255);
        byte b = (byte)Math.Clamp(Math.Round(B * factor), 0, 255);
        return new RGBColor(r, g, b);
    }

    /// <summary>
    /// Generates a randomized vibrant color with full saturation.
    /// </summary>
    public static RGBColor Random() => Random(System.Random.Shared);

    /// <summary>
    /// Generates a randomized color using the provided random number generator.
    /// </summary>
    public static RGBColor Random(Random rng)
    {
        ArgumentNullException.ThrowIfNull(rng);
        return new RGBColor((byte)rng.Next(256), (byte)rng.Next(256), (byte)rng.Next(256));
    }

    #endregion

    #region Operators and Conversions

    /// <summary>
    /// Scales an RGB color by a floating-point multiplier.
    /// </summary>
    public static RGBColor operator *(RGBColor color, double factor) => color.Multiply(factor);

    /// <summary>
    /// Scales an RGB color by a floating-point multiplier.
    /// </summary>
    public static RGBColor operator *(double factor, RGBColor color) => color.Multiply(factor);

    /// <summary>
    /// Implicitly converts a tuple of 3 bytes into an <see cref="RGBColor"/>.
    /// </summary>
    public static implicit operator RGBColor((byte R, byte G, byte B) tuple) => new(tuple.R, tuple.G, tuple.B);

    /// <summary>
    /// Implicitly converts an <see cref="RGBColor"/> into a tuple of 3 bytes.
    /// </summary>
    public static implicit operator (byte R, byte G, byte B)(RGBColor color) => (color.R, color.G, color.B);

    /// <inheritdoc/>
    public override string ToString() => $"RGB({R}, {G}, {B}) [#{R:X2}{G:X2}{B:X2}]";

    #endregion
}
