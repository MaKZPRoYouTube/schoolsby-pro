namespace RedragonRGBSync.Config;

using RedragonRGBSync.Core;

/// <summary>
/// Application settings model for RedragonRGBSync.
/// Serialized and stored in user application data.
/// </summary>
public class AppSettings
{
    /// <summary>
    /// Active synchronization mode (InternalEffect, BridgeSync, or Hybrid).
    /// </summary>
    public SyncMode SyncMode { get; set; } = SyncMode.InternalEffect;

    /// <summary>
    /// Currently selected built-in lighting effect name.
    /// </summary>
    public string ActiveEffect { get; set; } = "RainbowWave";

    /// <summary>
    /// Saved parameters per effect: EffectName -> (ParameterName -> ParameterValue).
    /// </summary>
    public Dictionary<string, Dictionary<string, object>> EffectSettings { get; set; } = new(StringComparer.OrdinalIgnoreCase);

    /// <summary>
    /// Master brightness level (0 - 255).
    /// </summary>
    public byte Brightness { get; set; } = 200;

    /// <summary>
    /// Target frame rate for effect calculation and device updates.
    /// </summary>
    public int EffectFps { get; set; } = 60;

    /// <summary>
    /// Whether to start the application automatically on Windows logon.
    /// </summary>
    public bool AutoStart { get; set; } = false;

    /// <summary>
    /// Whether closing the main settings window minimizes to system tray instead of exiting.
    /// </summary>
    public bool MinimizeToTray { get; set; } = true;

    /// <summary>
    /// Whether the application starts hidden in the system tray.
    /// </summary>
    public bool StartMinimized { get; set; } = false;

    // Bridge settings

    /// <summary>
    /// Enable or disable the OpenRGB SDK bridge.
    /// </summary>
    public bool EnableOpenRGB { get; set; } = true;

    /// <summary>
    /// OpenRGB SDK server host address.
    /// </summary>
    public string OpenRGBHost { get; set; } = "127.0.0.1";

    /// <summary>
    /// OpenRGB SDK server port (default 6742).
    /// </summary>
    public int OpenRGBPort { get; set; } = 6742;

    /// <summary>
    /// Enable or disable the Razer Chroma SDK bridge.
    /// </summary>
    public bool EnableChroma { get; set; } = true;

    /// <summary>
    /// Enable or disable the Windows 11 Dynamic Lighting bridge.
    /// </summary>
    public bool EnableDynamicLighting { get; set; } = true;

    /// <summary>
    /// Enable or disable the Corsair iCUE SDK bridge.
    /// </summary>
    public bool EnableIcue { get; set; } = true;

    /// <summary>
    /// Enable or disable the SteelSeries GameSense bridge.
    /// </summary>
    public bool EnableGameSense { get; set; } = true;

    // Device settings

    /// <summary>
    /// USB Vendor ID override for Redragon keyboard (default: 0x258A).
    /// </summary>
    public ushort KeyboardVid { get; set; } = 0x258A;

    /// <summary>
    /// USB Product ID override for Redragon keyboard (default: 0x0090).
    /// </summary>
    public ushort KeyboardPid { get; set; } = 0x0090;

    /// <summary>
    /// USB Vendor ID override for Redragon mouse (default: 0x258A).
    /// </summary>
    public ushort MouseVid { get; set; } = 0x258A;

    /// <summary>
    /// USB Product ID override for Redragon mouse (default: 0x0036).
    /// </summary>
    public ushort MousePid { get; set; } = 0x0036;
}
