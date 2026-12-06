namespace RedragonRGBSync.Devices;

using System.Diagnostics;
using RedragonRGBSync.Core;

/// <summary>
/// Central manager for discovering, tracking, and synchronizing Redragon RGB peripheral devices.
/// Handles hot-plug detection via a periodic 5-second polling timer, lifecycle events, and batch color updates.
/// </summary>
public sealed class DeviceManager : IDisposable
{
    private readonly object _lock = new();
    private readonly List<IRedragonDevice> _devices = new();
    private readonly System.Threading.Timer? _rescanTimer;

    private bool _isDisposed;
    private int _isScanning;

    /// <summary>
    /// Event triggered when a new device is detected and successfully connected.
    /// </summary>
    public event EventHandler<IRedragonDevice>? DeviceConnected;

    /// <summary>
    /// Event triggered when a connected device disconnects or is removed from the USB bus.
    /// </summary>
    public event EventHandler<IRedragonDevice>? DeviceDisconnected;

    /// <summary>
    /// Initializes a new instance of the <see cref="DeviceManager"/> class.
    /// Begins device enumeration and starts the background hot-plug monitoring timer.
    /// </summary>
    /// <param name="startRescanTimer">Whether to immediately start the 5-second periodic scan timer.</param>
    public DeviceManager(bool startRescanTimer = true)
    {
        ScanForDevices();

        if (startRescanTimer)
        {
            _rescanTimer = new System.Threading.Timer(
                callback: _ => ScanForDevices(),
                state: null,
                dueTime: TimeSpan.FromSeconds(5),
                period: TimeSpan.FromSeconds(5)
            );
        }
    }

    /// <summary>
    /// Gets a snapshot list of all currently connected and responsive Redragon devices.
    /// </summary>
    public IReadOnlyList<IRedragonDevice> ConnectedDevices
    {
        get
        {
            lock (_lock)
            {
                return _devices.Where(d => d.IsConnected).ToList();
            }
        }
    }

    /// <summary>
    /// Gets all registered devices, whether currently connected or awaiting reconnect.
    /// </summary>
    public IReadOnlyList<IRedragonDevice> AllDevices
    {
        get
        {
            lock (_lock)
            {
                return _devices.ToList();
            }
        }
    }

    /// <summary>
    /// Scans USB HID devices on the host system, connects newly discovered peripherals,
    /// and detects disconnections.
    /// </summary>
    public void ScanForDevices()
    {
        // Prevent concurrent overlapping scan executions
        if (Interlocked.CompareExchange(ref _isScanning, 1, 0) != 0)
            return;

        try
        {
            lock (_lock)
            {
                if (_isDisposed)
                    return;

                // 1. Verify health of existing devices
                for (int i = _devices.Count - 1; i >= 0; i--)
                {
                    var dev = _devices[i];
                    if (!dev.IsConnected)
                    {
                        // Attempt reconnect
                        bool reconnected = dev.Connect();
                        if (!reconnected)
                        {
                            Debug.WriteLine($"[DeviceManager] Device {dev.Name} disconnected.");
                            DeviceDisconnected?.Invoke(this, dev);
                        }
                    }
                }

                // 2. Scan for Redragon Ryze Keyboard if not already attached and connected
                var existingKeyboard = GetKeyboard();
                if (existingKeyboard == null || !existingKeyboard.IsConnected)
                {
                    var keyboard = existingKeyboard ?? new RedragonRyzeKeyboard();
                    if (keyboard.Connect())
                    {
                        if (!_devices.Contains(keyboard))
                        {
                            _devices.Add(keyboard);
                        }

                        Debug.WriteLine($"[DeviceManager] Keyboard attached: {keyboard.Name}");
                        DeviceConnected?.Invoke(this, keyboard);
                    }
                    else if (!_devices.Contains(keyboard))
                    {
                        // Keep instance in tracking list for future auto-connect attempts
                        _devices.Add(keyboard);
                    }
                }

                // 3. Scan for Redragon Bomber Mouse if not already attached and connected
                var existingMouse = GetMouse();
                if (existingMouse == null || !existingMouse.IsConnected)
                {
                    var mouse = existingMouse ?? new RedragonBomberMouse();
                    if (mouse.Connect())
                    {
                        if (!_devices.Contains(mouse))
                        {
                            _devices.Add(mouse);
                        }

                        Debug.WriteLine($"[DeviceManager] Mouse attached: {mouse.Name}");
                        DeviceConnected?.Invoke(this, mouse);
                    }
                    else if (!_devices.Contains(mouse))
                    {
                        // Keep instance in tracking list for future auto-connect attempts
                        _devices.Add(mouse);
                    }
                }
            }
        }
        catch (Exception ex)
        {
            Debug.WriteLine($"[DeviceManager] Error during device scan: {ex.Message}");
        }
        finally
        {
            Interlocked.Exchange(ref _isScanning, 0);
        }
    }

    /// <summary>
    /// Gets the active Redragon Ryze keyboard instance, or <c>null</c> if none is registered.
    /// </summary>
    /// <returns>Connected or registered <see cref="RedragonRyzeKeyboard"/>.</returns>
    public RedragonRyzeKeyboard? GetKeyboard()
    {
        lock (_lock)
        {
            return _devices.OfType<RedragonRyzeKeyboard>().FirstOrDefault(k => k.IsConnected)
                ?? _devices.OfType<RedragonRyzeKeyboard>().FirstOrDefault();
        }
    }

    /// <summary>
    /// Gets the active Redragon Bomber mouse instance, or <c>null</c> if none is registered.
    /// </summary>
    /// <returns>Connected or registered <see cref="RedragonBomberMouse"/>.</returns>
    public RedragonBomberMouse? GetMouse()
    {
        lock (_lock)
        {
            return _devices.OfType<RedragonBomberMouse>().FirstOrDefault(m => m.IsConnected)
                ?? _devices.OfType<RedragonBomberMouse>().FirstOrDefault();
        }
    }

    /// <summary>
    /// Applies synchronized color arrays to both keyboard and mouse simultaneously.
    /// </summary>
    /// <param name="keyboardColors">Array of 87 RGB colors for the keyboard, or <c>null</c> to skip.</param>
    /// <param name="mouseColors">Array of 3 RGB colors for the mouse, or <c>null</c> to skip.</param>
    public void ApplyToAll(RGBColor[]? keyboardColors, RGBColor[]? mouseColors)
    {
        lock (_lock)
        {
            if (keyboardColors != null)
            {
                var keyboard = GetKeyboard();
                if (keyboard is { IsConnected: true })
                {
                    keyboard.SetColors(keyboardColors);
                    keyboard.ApplyColors();
                }
            }

            if (mouseColors != null)
            {
                var mouse = GetMouse();
                if (mouse is { IsConnected: true })
                {
                    mouse.SetColors(mouseColors);
                    mouse.ApplyColors();
                }
            }
        }
    }

    /// <summary>
    /// Sets a uniform color across all connected devices.
    /// </summary>
    /// <param name="color">Uniform RGB color to apply.</param>
    public void ApplyToAll(RGBColor color)
    {
        lock (_lock)
        {
            foreach (var device in _devices)
            {
                if (device.IsConnected)
                {
                    device.SetAllColors(color);
                    device.ApplyColors();
                }
            }
        }
    }

    /// <summary>
    /// Sets the master brightness level across all connected devices.
    /// </summary>
    /// <param name="brightness">Brightness level (0–255).</param>
    public void SetMasterBrightness(byte brightness)
    {
        lock (_lock)
        {
            foreach (var device in _devices)
            {
                if (device.IsConnected)
                {
                    device.SetBrightness(brightness);
                }
            }
        }
    }

    #region IDisposable

    /// <summary>
    /// Disposes the rescan timer and disconnects all managed devices.
    /// </summary>
    public void Dispose()
    {
        if (_isDisposed)
            return;

        _isDisposed = true;

        _rescanTimer?.Dispose();

        lock (_lock)
        {
            foreach (var device in _devices)
            {
                try
                {
                    device.Dispose();
                }
                catch (Exception ex)
                {
                    Debug.WriteLine($"[DeviceManager] Exception disposing device {device.Name}: {ex.Message}");
                }
            }

            _devices.Clear();
        }

        GC.SuppressFinalize(this);
    }

    #endregion
}
