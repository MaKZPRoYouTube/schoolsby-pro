namespace RedragonRGBSync;

using System.Diagnostics;
using RedragonRGBSync.Bridges;
using RedragonRGBSync.Config;
using RedragonRGBSync.Core;
using RedragonRGBSync.Devices;
using RedragonRGBSync.Effects;

/// <summary>
/// Orchestrates device management, lighting effects, bridge synchronization,
/// and master brightness. Serves as the central coordination hub.
/// </summary>
public class SyncController : IDisposable
{
    private readonly object _syncLock = new();
    private readonly KeyboardHook _keyboardHook = new();
    private bool _disposed;

    private RGBColor[] _lastEffectKbColors = Array.Empty<RGBColor>();
    private RGBColor[] _lastEffectMouseColors = Array.Empty<RGBColor>();
    private RGBColor[] _lastBridgeKbColors = Array.Empty<RGBColor>();
    private RGBColor[] _lastBridgeMouseColors = Array.Empty<RGBColor>();

    private int _previousDeviceCount = -1;

    /// <summary>
    /// Gets the device manager handling HID communication with Redragon hardware.
    /// </summary>
    public DeviceManager DeviceManager { get; }

    /// <summary>
    /// Gets the effect engine running internal procedural RGB animations.
    /// </summary>
    public EffectEngine EffectEngine { get; }

    /// <summary>
    /// Gets the bridge manager interfacing with third-party RGB SDKs.
    /// </summary>
    public BridgeManager BridgeManager { get; }

    /// <summary>
    /// Gets the application configuration manager.
    /// </summary>
    public SettingsManager SettingsManager { get; }

    /// <summary>
    /// Gets the active synchronization mode.
    /// </summary>
    public SyncMode SyncMode => SettingsManager.Settings.SyncMode;

    /// <summary>
    /// Gets the current master brightness (0 - 255).
    /// </summary>
    public byte Brightness => SettingsManager.Settings.Brightness;

    /// <summary>
    /// Indicates whether synchronization is currently active.
    /// </summary>
    public bool IsRunning { get; private set; }

    /// <summary>
    /// Gets the most recent primary color computed for UI or tray icon tinting.
    /// </summary>
    public RGBColor LastPrimaryColor { get; private set; } = new(255, 0, 0);

    /// <summary>
    /// Gets a formatted status string suitable for display in UI or tray tooltip.
    /// </summary>
    public string StatusString
    {
        get
        {
            var deviceCount = DeviceManager.ConnectedDevices.Count;
            return SyncMode switch
            {
                SyncMode.InternalEffect =>
                    $"Effect: {EffectEngine.CurrentEffect?.Name ?? SettingsManager.Settings.ActiveEffect} ({deviceCount} dev)",
                SyncMode.BridgeSync =>
                    $"Bridge: {BridgeManager.ActiveBridge?.Name ?? "Waiting"} ({deviceCount} dev)",
                SyncMode.Hybrid =>
                    $"Hybrid: {EffectEngine.CurrentEffect?.Name ?? "Effect"} + {BridgeManager.ActiveBridge?.Name ?? "Bridge"} ({deviceCount} dev)",
                _ => $"RedragonRGBSync ({deviceCount} dev)"
            };
        }
    }

    /// <summary>
    /// Occurs when the operational status text or state changes.
    /// </summary>
    public event EventHandler<string>? StatusChanged;

    /// <summary>
    /// Occurs when connected devices are scanned or their connection state changes.
    /// </summary>
    public event EventHandler? DevicesChanged;

    /// <summary>
    /// Occurs when the calculated primary RGB color updates.
    /// </summary>
    public event EventHandler<RGBColor>? PrimaryColorChanged;

    /// <summary>
    /// Occurs when an informational or warning balloon notification is requested.
    /// </summary>
    public event EventHandler<(string Title, string Message, bool IsError)>? NotificationRequested;

    /// <summary>
    /// Initializes a new instance of <see cref="SyncController"/>.
    /// </summary>
    /// <param name="settingsManager">The settings manager instance.</param>
    /// <param name="deviceManager">Optional pre-created DeviceManager.</param>
    /// <param name="effectEngine">Optional pre-created EffectEngine.</param>
    /// <param name="bridgeManager">Optional pre-created BridgeManager.</param>
    public SyncController(
        SettingsManager settingsManager,
        DeviceManager? deviceManager = null,
        EffectEngine? effectEngine = null,
        BridgeManager? bridgeManager = null)
    {
        SettingsManager = settingsManager ?? throw new ArgumentNullException(nameof(settingsManager));
        DeviceManager = deviceManager ?? new DeviceManager();
        EffectEngine = effectEngine ?? new EffectEngine();
        BridgeManager = bridgeManager ?? new BridgeManager();

        EffectEngine.ColorsUpdated += OnEffectColorsUpdated;
        BridgeManager.ColorsReceived += OnBridgeColorsReceived;
        SettingsManager.SettingsChanged += OnSettingsChanged;
        _keyboardHook.KeyEvent += (keyIdx, pressed) => EffectEngine.OnKeyEvent(keyIdx, pressed);
    }

    /// <summary>
    /// Starts synchronization, scans for devices, connects bridges, and starts effect engine if applicable.
    /// </summary>
    public void Start()
    {
        lock (_syncLock)
        {
            if (IsRunning) return;

            Debug.WriteLine("[SyncController] Starting sync controller...");

            // Initial device scan
            RescanDevices();

            // Set initial effect from settings
            if (Enum.TryParse<EffectType>(SettingsManager.Settings.ActiveEffect, true, out var effectType))
            {
                EffectEngine.SetEffect(effectType);
            }
            else
            {
                EffectEngine.SetEffect(EffectType.RainbowWave);
            }

            // Connect bridges in background
            _ = Task.Run(async () =>
            {
                try
                {
                    await BridgeManager.ConnectAllAsync();
                    NotifyStatus();
                }
                catch (Exception ex)
                {
                    Debug.WriteLine($"[SyncController] Bridge connection error: {ex.Message}");
                }
            });

            // Start global keyboard hook for Reactive / Ripple effects
            try { _keyboardHook.Start(); } catch { }

            // Start internal effect engine if required
            if (SyncMode is SyncMode.InternalEffect or SyncMode.Hybrid)
            {
                EffectEngine.Start();
            }

            IsRunning = true;
            NotifyStatus();
        }
    }

    /// <summary>
    /// Stops color generation and synchronization.
    /// </summary>
    public void Stop()
    {
        lock (_syncLock)
        {
            if (!IsRunning) return;

            Debug.WriteLine("[SyncController] Stopping sync controller...");
            EffectEngine.Stop();
            IsRunning = false;
            NotifyStatus();
        }
    }

    /// <summary>
    /// Switches the synchronization mode.
    /// </summary>
    /// <param name="mode">The target synchronization mode.</param>
    public void SetSyncMode(SyncMode mode)
    {
        lock (_syncLock)
        {
            if (SettingsManager.Settings.SyncMode == mode) return;

            SettingsManager.Settings.SyncMode = mode;
            SettingsManager.Save();

            if (IsRunning)
            {
                if (mode is SyncMode.InternalEffect or SyncMode.Hybrid)
                {
                    EffectEngine.Start();
                }
                else
                {
                    EffectEngine.Stop();
                }
            }

            NotifyStatus();
        }
    }

    /// <summary>
    /// Switches the active built-in effect.
    /// </summary>
    /// <param name="effectType">The target effect type.</param>
    public void SetEffect(EffectType effectType)
    {
        lock (_syncLock)
        {
            EffectEngine.SetEffect(effectType);
            SettingsManager.Settings.ActiveEffect = effectType.ToString();
            SettingsManager.Save();
            NotifyStatus();
        }
    }

    /// <summary>
    /// Switches the active built-in effect by name.
    /// </summary>
    /// <param name="effectName">The target effect name.</param>
    public void SetEffect(string effectName)
    {
        if (Enum.TryParse<EffectType>(effectName, true, out var effectType))
        {
            SetEffect(effectType);
        }
    }

    /// <summary>
    /// Updates the master brightness level (0 - 255).
    /// </summary>
    /// <param name="brightness">Brightness value between 0 and 255.</param>
    public void SetBrightness(byte brightness)
    {
        lock (_syncLock)
        {
            SettingsManager.Settings.Brightness = brightness;
            SettingsManager.Save();
        }
    }

    /// <summary>
    /// Rescans USB devices and raises event notifications if hardware changes were detected.
    /// </summary>
    public void RescanDevices()
    {
        try
        {
            DeviceManager.ScanForDevices();
            var currentCount = DeviceManager.ConnectedDevices.Count;

            if (_previousDeviceCount != -1 && currentCount != _previousDeviceCount)
            {
                var diff = currentCount - _previousDeviceCount;
                var msg = diff > 0
                    ? $"Connected {diff} new Redragon device(s)."
                    : $"Disconnected {Math.Abs(diff)} Redragon device(s).";

                NotificationRequested?.Invoke(this, ("Device Update", msg, false));
            }

            _previousDeviceCount = currentCount;
            DevicesChanged?.Invoke(this, EventArgs.Empty);
            NotifyStatus();
        }
        catch (Exception ex)
        {
            Debug.WriteLine($"[SyncController] Rescan devices error: {ex.Message}");
        }
    }

    private void OnEffectColorsUpdated(RGBColor[] kbColors, RGBColor[] mouseColors)
    {
        if (!IsRunning) return;

        lock (_syncLock)
        {
            _lastEffectKbColors = kbColors;
            _lastEffectMouseColors = mouseColors;

            if (SyncMode == SyncMode.InternalEffect)
            {
                var dimmedKb = ApplyBrightness(kbColors, Brightness);
                var dimmedMouse = ApplyBrightness(mouseColors, Brightness);

                UpdatePrimaryColor(dimmedKb, dimmedMouse);
                DeviceManager.ApplyToAll(dimmedKb, dimmedMouse);
            }
            else if (SyncMode == SyncMode.Hybrid)
            {
                ApplyHybridBlend();
            }
        }
    }

    private void OnBridgeColorsReceived(object? sender, BridgeColorEventArgs e)
    {
        if (!IsRunning) return;

        lock (_syncLock)
        {
            // Resolve keyboard buffer
            if (e.KeyboardColors != null && e.KeyboardColors.Length > 0)
            {
                _lastBridgeKbColors = e.KeyboardColors;
            }
            else if (e.AmbientColor.HasValue)
            {
                var kb = DeviceManager.GetKeyboard();
                var count = kb?.LedCount ?? 104;
                _lastBridgeKbColors = CreateUniformColorArray(e.AmbientColor.Value, count);
            }

            // Resolve mouse buffer
            if (e.MouseColors != null && e.MouseColors.Length > 0)
            {
                _lastBridgeMouseColors = e.MouseColors;
            }
            else if (e.AmbientColor.HasValue)
            {
                var mouse = DeviceManager.GetMouse();
                var count = mouse?.LedCount ?? 16;
                _lastBridgeMouseColors = CreateUniformColorArray(e.AmbientColor.Value, count);
            }

            if (SyncMode == SyncMode.BridgeSync)
            {
                var dimmedKb = ApplyBrightness(_lastBridgeKbColors, Brightness);
                var dimmedMouse = ApplyBrightness(_lastBridgeMouseColors, Brightness);

                UpdatePrimaryColor(dimmedKb, dimmedMouse);
                DeviceManager.ApplyToAll(dimmedKb, dimmedMouse);
            }
            else if (SyncMode == SyncMode.Hybrid)
            {
                ApplyHybridBlend();
            }
        }
    }

    private void ApplyHybridBlend()
    {
        var blendedKb = BlendColorArrays(_lastEffectKbColors, _lastBridgeKbColors);
        var blendedMouse = BlendColorArrays(_lastEffectMouseColors, _lastBridgeMouseColors);

        var dimmedKb = ApplyBrightness(blendedKb, Brightness);
        var dimmedMouse = ApplyBrightness(blendedMouse, Brightness);

        UpdatePrimaryColor(dimmedKb, dimmedMouse);
        DeviceManager.ApplyToAll(dimmedKb, dimmedMouse);
    }

    private static RGBColor[] BlendColorArrays(RGBColor[] baseEffect, RGBColor[] overlayBridge)
    {
        if (overlayBridge.Length == 0) return baseEffect;
        if (baseEffect.Length == 0) return overlayBridge;

        var length = Math.Max(baseEffect.Length, overlayBridge.Length);
        var result = new RGBColor[length];

        for (int i = 0; i < length; i++)
        {
            var bColor = i < baseEffect.Length ? baseEffect[i] : new RGBColor(0, 0, 0);
            var oColor = i < overlayBridge.Length ? overlayBridge[i] : new RGBColor(0, 0, 0);

            // If overlay has color, blend 70% bridge + 30% background effect
            if (oColor.R > 0 || oColor.G > 0 || oColor.B > 0)
            {
                result[i] = new RGBColor(
                    (byte)Math.Clamp((int)(bColor.R * 0.30 + oColor.R * 0.70), 0, 255),
                    (byte)Math.Clamp((int)(bColor.G * 0.30 + oColor.G * 0.70), 0, 255),
                    (byte)Math.Clamp((int)(bColor.B * 0.30 + oColor.B * 0.70), 0, 255)
                );
            }
            else
            {
                result[i] = bColor;
            }
        }

        return result;
    }

    private static RGBColor[] CreateUniformColorArray(RGBColor color, int count)
    {
        var array = new RGBColor[count];
        Array.Fill(array, color);
        return array;
    }

    /// <summary>
    /// Scales an array of RGB colors by a master brightness factor (0 - 255).
    /// </summary>
    public static RGBColor[] ApplyBrightness(RGBColor[] colors, byte brightness)
    {
        if (colors == null || colors.Length == 0) return Array.Empty<RGBColor>();
        if (brightness == 255) return colors;
        if (brightness == 0) return new RGBColor[colors.Length];

        var result = new RGBColor[colors.Length];
        for (int i = 0; i < colors.Length; i++)
        {
            result[i] = ApplyBrightness(colors[i], brightness);
        }
        return result;
    }

    /// <summary>
    /// Scales a single RGB color by a brightness factor (0 - 255).
    /// </summary>
    public static RGBColor ApplyBrightness(RGBColor color, byte brightness)
    {
        if (brightness == 255) return color;
        if (brightness == 0) return new RGBColor(0, 0, 0);

        return new RGBColor(
            (byte)((color.R * brightness + 127) / 255),
            (byte)((color.G * brightness + 127) / 255),
            (byte)((color.B * brightness + 127) / 255)
        );
    }

    private void UpdatePrimaryColor(RGBColor[] kb, RGBColor[] mouse)
    {
        RGBColor candidate = new(0, 0, 0);

        // Pick first non-black color or mid color
        if (kb.Length > 0)
        {
            var mid = kb.Length / 2;
            candidate = kb[mid];
            if (candidate.R == 0 && candidate.G == 0 && candidate.B == 0)
            {
                for (int i = 0; i < kb.Length; i++)
                {
                    if (kb[i].R > 0 || kb[i].G > 0 || kb[i].B > 0)
                    {
                        candidate = kb[i];
                        break;
                    }
                }
            }
        }
        else if (mouse.Length > 0)
        {
            candidate = mouse[0];
        }

        if (candidate.R > 0 || candidate.G > 0 || candidate.B > 0)
        {
            LastPrimaryColor = candidate;
            PrimaryColorChanged?.Invoke(this, candidate);
        }
    }

    private void OnSettingsChanged(object? sender, AppSettings e)
    {
        NotifyStatus();
    }

    private void NotifyStatus()
    {
        StatusChanged?.Invoke(this, StatusString);
    }

    /// <summary>
    /// Releases managed and unmanaged resources.
    /// </summary>
    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;

        Stop();

        EffectEngine.ColorsUpdated -= OnEffectColorsUpdated;
        BridgeManager.ColorsReceived -= OnBridgeColorsReceived;
        SettingsManager.SettingsChanged -= OnSettingsChanged;

        _keyboardHook.Dispose();
        BridgeManager.Dispose();
        DeviceManager.Dispose();

        GC.SuppressFinalize(this);
    }
}
