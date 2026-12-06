namespace RedragonRGBSync.Effects;

using System.Drawing;
using RedragonRGBSync.Core;

/// <summary>
/// Screen ambient effect — captures screen colors and maps them to keyboard LEDs.
/// Creates an Ambilight-like experience.
/// </summary>
public sealed class ScreenAmbientEffect : BaseEffect, IDisposable
{
    public override string Name => "ScreenAmbient";
    public override string Description => "Захват цветов экрана для подсветки (Ambilight)";
    public override EffectType Type => EffectType.ScreenAmbient;

    private RGBColor[] _screenColors = Array.Empty<RGBColor>();
    private RGBColor[] _smoothedColors = Array.Empty<RGBColor>();
    private double _captureTimer;
    private bool _disposed;
    private readonly object _colorLock = new();

    public ScreenAmbientEffect()
    {
        RegisterParameter(new EffectParameter("SampleRate", "Частота захвата (FPS)", typeof(int), 15, 1, 30));
        RegisterParameter(new EffectParameter("Smoothing", "Сглаживание", typeof(double), 0.5, 0.0, 0.95));
        RegisterParameter(new EffectParameter("Saturation", "Усиление насыщенности", typeof(double), 1.5, 0.5, 3.0));
        RegisterParameter(new EffectParameter("Brightness", "Яркость", typeof(double), 1.0, 0.1, 2.0));
    }

    public override void Initialize(int ledCount)
    {
        base.Initialize(ledCount);
        _screenColors = new RGBColor[ledCount];
        _smoothedColors = new RGBColor[ledCount];
        _captureTimer = 0;
    }

    public override RGBColor[] Update(double deltaTime, int ledCount)
    {
        var colors = new RGBColor[ledCount];
        _elapsed += deltaTime;
        _captureTimer += deltaTime;

        var sampleRate = GetParam<int>("SampleRate");
        var smoothing = GetParam<double>("Smoothing");
        var satBoost = GetParam<double>("Saturation");
        var brightness = GetParam<double>("Brightness");

        double captureInterval = 1.0 / Math.Max(sampleRate, 1);

        if (_captureTimer >= captureInterval)
        {
            _captureTimer = 0;
            CaptureScreenColors(ledCount, satBoost);
        }

        // Smooth transition
        lock (_colorLock)
        {
            for (int i = 0; i < ledCount; i++)
            {
                if (i < _screenColors.Length)
                {
                    byte r = (byte)Math.Clamp(
                        _smoothedColors[i].R * smoothing + _screenColors[i].R * (1 - smoothing), 0, 255);
                    byte g = (byte)Math.Clamp(
                        _smoothedColors[i].G * smoothing + _screenColors[i].G * (1 - smoothing), 0, 255);
                    byte b = (byte)Math.Clamp(
                        _smoothedColors[i].B * smoothing + _screenColors[i].B * (1 - smoothing), 0, 255);

                    _smoothedColors[i] = new RGBColor(r, g, b);
                }

                colors[i] = i < _smoothedColors.Length
                    ? _smoothedColors[i].WithBrightness(brightness)
                    : RGBColor.Black;
            }
        }

        return colors;
    }

    private void CaptureScreenColors(int ledCount, double satBoost)
    {
        try
        {
            // Get primary screen resolution
            var screenBounds = System.Windows.Forms.Screen.PrimaryScreen?.Bounds
                ?? new Rectangle(0, 0, 1920, 1080);

            int width = screenBounds.Width;
            int height = screenBounds.Height;

            // Use a small capture for performance (downscaled)
            int captureWidth = 64;
            int captureHeight = 16;

            using var bitmap = new Bitmap(captureWidth, captureHeight);
            using var graphics = Graphics.FromImage(bitmap);

            // Capture and downscale the screen
            graphics.CopyFromScreen(
                screenBounds.Left, screenBounds.Top,
                0, 0,
                new Size(captureWidth, captureHeight),
                CopyPixelOperation.SourceCopy);

            // Map screen zones to LEDs
            // Keyboard is roughly laid out as a wide rectangle
            // We sample from the bottom portion of the screen for keyboard
            // and divide into columns matching LED count
            lock (_colorLock)
            {
                for (int i = 0; i < ledCount; i++)
                {
                    // Map LED index to screen X position
                    int x = (int)((double)i / ledCount * captureWidth);
                    x = Math.Clamp(x, 0, captureWidth - 1);

                    // Sample from bottom half of screen (more relevant for ambient)
                    int y = captureHeight * 3 / 4;

                    var pixel = bitmap.GetPixel(x, Math.Clamp(y, 0, captureHeight - 1));

                    // Apply saturation boost
                    var rgb = new RGBColor(pixel.R, pixel.G, pixel.B);
                    if (Math.Abs(satBoost - 1.0) > 0.01)
                    {
                        rgb = BoostSaturation(rgb, satBoost);
                    }

                    if (i < _screenColors.Length)
                        _screenColors[i] = rgb;
                }
            }
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[ScreenAmbient] Capture error: {ex.Message}");
        }
    }

    private static RGBColor BoostSaturation(RGBColor color, double factor)
    {
        var (h, s, v) = color.ToHSV();
        s = Math.Clamp(s * factor, 0, 1);
        return RGBColor.FromHSV(h, s, v);
    }

    public new void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        base.Dispose();
    }
}
