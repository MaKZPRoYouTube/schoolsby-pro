namespace RedragonRGBSync.Bridges;

using Microsoft.Win32;
using RedragonRGBSync.Core;

/// <summary>
/// Windows 11 Dynamic Lighting bridge.
/// Monitors Windows Settings > Personalization > Dynamic Lighting registry keys
/// and applies those settings to Redragon devices.
/// </summary>
public sealed class DynamicLightingBridge : IBridge
{
    public string Name => "Windows Dynamic Lighting";
    public BridgeType Type => BridgeType.DynamicLighting;
    public bool IsAvailable => CheckDynamicLightingAvailable();
    public bool IsConnected => _connected;
    public int Priority => 30;

    public event EventHandler<BridgeColorEventArgs>? ColorsReceived;

    private volatile bool _connected;
    private CancellationTokenSource? _cts;
    private Task? _monitorTask;
    private bool _disposed;

    // Registry paths for Dynamic Lighting
    private const string LightingRegPath = @"Software\Microsoft\Lighting";
    private const string LightingEffectRegPath = @"Software\Microsoft\Lighting\Effects";

    // Cached last-known settings to detect changes
    private uint _lastColor;
    private int _lastEffect;
    private int _lastBrightness;
    private int _lastSpeed;

    public async Task<bool> ConnectAsync(CancellationToken ct = default)
    {
        if (!IsAvailable) return false;

        _cts = CancellationTokenSource.CreateLinkedTokenSource(ct);
        _connected = true;

        // Start registry monitoring
        _monitorTask = Task.Run(() => MonitorRegistryLoop(_cts.Token), _cts.Token);

        // Initial read
        ReadAndApplySettings();

        System.Diagnostics.Debug.WriteLine("[DynamicLighting] Connected. Monitoring registry.");
        return await Task.FromResult(true);
    }

    public void Disconnect()
    {
        _connected = false;
        _cts?.Cancel();
        System.Diagnostics.Debug.WriteLine("[DynamicLighting] Disconnected.");
    }

    private async Task MonitorRegistryLoop(CancellationToken ct)
    {
        while (!ct.IsCancellationRequested && _connected)
        {
            try
            {
                ReadAndApplySettings();
                await Task.Delay(33, ct); // ~30 FPS for animated Windows Dynamic Lighting effects
            }
            catch (OperationCanceledException) { break; }
            catch (Exception ex)
            {
                System.Diagnostics.Debug.WriteLine($"[DynamicLighting] Monitor error: {ex.Message}");
                await Task.Delay(2000, ct);
            }
        }
    }

    private void ReadAndApplySettings()
    {
        try
        {
            using var key = Registry.CurrentUser.OpenSubKey(LightingRegPath);
            if (key == null) return;

            // Read actual Windows 11 Dynamic Lighting registry keys
            bool ambientEnabled = Convert.ToInt32(key.GetValue("AmbientLightingEnabled", 1) ?? 1) != 0;
            if (!ambientEnabled) return;

            int brightness = Math.Clamp(Convert.ToInt32(key.GetValue("Brightness", 100) ?? 100), 0, 100);
            int effectType = Convert.ToInt32(key.GetValue("EffectType", 0) ?? 0);
            int speed = Math.Clamp(Convert.ToInt32(key.GetValue("Speed", 5) ?? 5), 1, 20);
            bool useAccent = Convert.ToInt32(key.GetValue("UseSystemAccentColor", 0) ?? 0) != 0;
            uint rawColor = Convert.ToUInt32(key.GetValue("Color", 0xFF0078D4) ?? 0xFF0078D4);

            if (useAccent)
            {
                using var dwm = Registry.CurrentUser.OpenSubKey(@"Software\Microsoft\Windows\DWM");
                if (dwm?.GetValue("ColorizationColor") is int colInt)
                {
                    rawColor = unchecked((uint)colInt);
                }
            }

            // Static mode (0 or 1) only needs to emit when settings change; animated modes tick continuously
            bool isAnimated = effectType >= 2;
            if (!isAnimated && rawColor == _lastColor && effectType == _lastEffect &&
                brightness == _lastBrightness && speed == _lastSpeed)
                return;

            _lastColor = rawColor;
            _lastEffect = effectType;
            _lastBrightness = brightness;
            _lastSpeed = speed;

            var color = WindowsColorToRgb(rawColor);
            double brightnessFactor = brightness / 100.0;

            var (keyboardColors, mouseColors) = isAnimated
                ? GenerateEffectColors(effectType, color, speed * 10, brightnessFactor)
                : (Enumerable.Repeat(color.WithBrightness(brightnessFactor), 87).ToArray(),
                   Enumerable.Repeat(color.WithBrightness(brightnessFactor), 3).ToArray());

            ColorsReceived?.Invoke(this, new BridgeColorEventArgs
            {
                KeyboardColors = keyboardColors,
                MouseColors = mouseColors,
                AmbientColor = color,
                SourceApplication = "Windows Dynamic Lighting"
            });
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[DynamicLighting] Settings read error: {ex.Message}");
        }
    }

    /// <summary>
    /// Generate colors based on Windows Dynamic Lighting effect type.
    /// Effect types: 0=Static, 1=Breathing, 2=Rainbow, 3=Wave, 4=Wheel.
    /// </summary>
    private (RGBColor[] keyboard, RGBColor[] mouse) GenerateEffectColors(
        int effectType, RGBColor baseColor, int speed, double brightness)
    {
        double time = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() / 1000.0;
        double speedFactor = speed / 50.0;

        RGBColor[] kbColors = new RGBColor[87];
        RGBColor[] mouseColors = new RGBColor[3];

        switch (effectType)
        {
            case 0: // Static
                var staticColor = baseColor.WithBrightness(brightness);
                Array.Fill(kbColors, staticColor);
                Array.Fill(mouseColors, staticColor);
                break;

            case 1: // Breathing
                double breathe = (Math.Sin(time * speedFactor * 2) + 1) / 2;
                var breatheColor = baseColor.WithBrightness(breathe * brightness);
                Array.Fill(kbColors, breatheColor);
                Array.Fill(mouseColors, breatheColor);
                break;

            case 2: // Rainbow
                for (int i = 0; i < 87; i++)
                {
                    double hue = ((double)i / 87 * 360 + time * speedFactor * 60) % 360;
                    kbColors[i] = RGBColor.FromHSV(hue, 1.0, brightness);
                }
                for (int i = 0; i < 3; i++)
                {
                    double hue = (time * speedFactor * 60 + i * 120) % 360;
                    mouseColors[i] = RGBColor.FromHSV(hue, 1.0, brightness);
                }
                break;

            case 3: // Wave
                for (int i = 0; i < 87; i++)
                {
                    double wave = (Math.Sin((double)i / 87 * Math.PI * 2 + time * speedFactor * 3) + 1) / 2;
                    kbColors[i] = baseColor.WithBrightness(wave * brightness);
                }
                for (int i = 0; i < 3; i++)
                {
                    double wave = (Math.Sin(i * Math.PI / 3 + time * speedFactor * 3) + 1) / 2;
                    mouseColors[i] = baseColor.WithBrightness(wave * brightness);
                }
                break;

            case 4: // Color Wheel
                double wheelHue = (time * speedFactor * 30) % 360;
                var wheelColor = RGBColor.FromHSV(wheelHue, 1.0, brightness);
                Array.Fill(kbColors, wheelColor);
                Array.Fill(mouseColors, wheelColor);
                break;

            default:
                Array.Fill(kbColors, baseColor.WithBrightness(brightness));
                Array.Fill(mouseColors, baseColor.WithBrightness(brightness));
                break;
        }

        return (kbColors, mouseColors);
    }

    private static RGBColor WindowsColorToRgb(uint argb)
    {
        byte r = (byte)((argb >> 16) & 0xFF);
        byte g = (byte)((argb >> 8) & 0xFF);
        byte b = (byte)(argb & 0xFF);
        return new RGBColor(r, g, b);
    }

    private static bool CheckDynamicLightingAvailable()
    {
        try
        {
            // Check Windows version >= 22621 (Windows 11 22H2+)
            if (Environment.OSVersion.Version.Build < 22621)
                return false;

            // Check if Dynamic Lighting registry key exists
            using var key = Registry.CurrentUser.OpenSubKey(LightingRegPath);
            return key != null;
        }
        catch
        {
            return false;
        }
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        Disconnect();
        _cts?.Dispose();
    }
}
