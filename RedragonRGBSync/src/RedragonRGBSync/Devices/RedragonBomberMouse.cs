namespace RedragonRGBSync.Devices;

using System.Diagnostics;
using HidSharp;
using RedragonRGBSync.Core;

/// <summary>
/// Hardware controller for the Redragon Bomber RGB gaming mouse.
/// Manages 3 independently addressable RGB zones: Logo, Scroll Wheel, and Side Strip.
/// </summary>
public sealed class RedragonBomberMouse : IRedragonDevice
{
    /// <summary>Hardware zone index for the rear palm Logo LED (0).</summary>
    public const int ZoneLogo = 0;

    /// <summary>Hardware zone index for the Scroll Wheel LED (1).</summary>
    public const int ZoneScrollWheel = 1;

    /// <summary>Hardware zone index for the Side Accent Strip LED (2).</summary>
    public const int ZoneSideStrip = 2;

    /// <summary>Total number of addressable LED lighting zones on the Bomber mouse.</summary>
    public const int TotalZones = 3;

    private readonly object _lock = new();
    private readonly RGBColor[] _colors = new RGBColor[TotalZones];

    private HidDevice? _hidDevice;
    private HidStream? _hidStream;
    private bool _isDisposed;
    private bool _isHoltek2048;
    private RGBColor _lastHoltekColor;
    private DateTime _lastHoltekWriteUtc = DateTime.MinValue;
    private byte _brightness = 255;

    /// <summary>
    /// Initializes a new instance of the <see cref="RedragonBomberMouse"/> class.
    /// </summary>
    public RedragonBomberMouse()
    {
        DeviceId = $"VID_{RedragonHidProtocol.VendorId:X4}&PID_{RedragonHidProtocol.BomberPid:X4}";
    }

    #region IRedragonDevice Properties

    /// <inheritdoc/>
    public string Name => "Redragon Bomber Mouse";

    /// <inheritdoc/>
    public string DeviceId { get; private set; }

    /// <inheritdoc/>
    public DeviceType Type => DeviceType.Mouse;

    /// <inheritdoc/>
    public bool IsConnected
    {
        get
        {
            lock (_lock)
            {
                return _hidStream != null && _hidStream.CanWrite;
            }
        }
    }

    /// <inheritdoc/>
    public int LedCount => TotalZones;

    /// <summary>
    /// Gets or sets a value indicating whether <see cref="ApplyColors"/> should automatically attempt
    /// to re-establish a dropped USB HID connection.
    /// </summary>
    public bool AutoReconnect { get; set; } = true;

    /// <summary>
    /// Gets or sets the HID Report ID used for transmitting color frames (defaults to 0x04).
    /// </summary>
    public byte ReportId { get; set; } = RedragonHidProtocol.DefaultReportId;

    #endregion

    #region Connection Management

    /// <inheritdoc/>
    public bool Connect()
    {
        lock (_lock)
        {
            if (IsConnected)
                return true;

            DisconnectInternal();

            Debug.WriteLine($"[BomberMouse] Scanning for Redragon Bomber mouse (VID: 0x{RedragonHidProtocol.VendorId:X4}, PID: 0x{RedragonHidProtocol.BomberPid:X4})...");

            var candidates = RedragonHidProtocol.FindDevices()
                .Where(d => d.ProductID == RedragonHidProtocol.BomberPid ||
                            Array.IndexOf(RedragonHidProtocol.AlternativeMousePids, d.ProductID) >= 0)
                .OrderByDescending(d => d.GetMaxFeatureReportLength() == 2048)
                .ThenByDescending(d => d.GetMaxFeatureReportLength() >= RedragonHidProtocol.PacketSize)
                .ThenByDescending(d => d.GetMaxOutputReportLength() >= RedragonHidProtocol.PacketSize)
                .ToList();

            if (candidates.Count == 0)
            {
                Debug.WriteLine("[BomberMouse] No matching mouse device found on USB bus.");
                return false;
            }

            foreach (var candidate in candidates)
            {
                try
                {
                    if (candidate.TryOpen(out var stream))
                    {
                        _hidDevice = candidate;
                        _hidStream = stream;
                        _isHoltek2048 = candidate.GetMaxFeatureReportLength() == 2048;
                        _lastHoltekWriteUtc = DateTime.MinValue;
                        DeviceId = candidate.DevicePath;

                        Debug.WriteLine($"[BomberMouse] Successfully connected to {Name} at {DeviceId}");
                        return true;
                    }
                }
                catch (Exception ex)
                {
                    Debug.WriteLine($"[BomberMouse] Failed to open candidate device {candidate.DevicePath}: {ex.Message}");
                }
            }

            Debug.WriteLine("[BomberMouse] Could not open any matching mouse HID endpoint.");
            return false;
        }
    }

    /// <inheritdoc/>
    public Task<bool> ConnectAsync() => Task.Run(Connect);

    /// <inheritdoc/>
    public void Disconnect()
    {
        lock (_lock)
        {
            DisconnectInternal();
        }
    }

    private void DisconnectInternal()
    {
        if (_hidStream != null)
        {
            try
            {
                _hidStream.Dispose();
            }
            catch (Exception ex)
            {
                Debug.WriteLine($"[BomberMouse] Exception during stream disposal: {ex.Message}");
            }
            finally
            {
                _hidStream = null;
                _hidDevice = null;
                Debug.WriteLine($"[BomberMouse] Disconnected from {Name}.");
            }
        }
    }

    #endregion

    #region Lighting Control

    /// <summary>
    /// Sets the color of the palm logo LED zone.
    /// </summary>
    public void SetLogoColor(RGBColor color) => SetColor(ZoneLogo, color);

    /// <summary>
    /// Sets the color of the scroll wheel LED zone.
    /// </summary>
    public void SetScrollWheelColor(RGBColor color) => SetColor(ZoneScrollWheel, color);

    /// <summary>
    /// Sets the color of the side accent lighting strip LED zone.
    /// </summary>
    public void SetSideStripColor(RGBColor color) => SetColor(ZoneSideStrip, color);

    /// <inheritdoc/>
    public void SetColor(int ledIndex, RGBColor color)
    {
        if (ledIndex < 0 || ledIndex >= _colors.Length)
            return;

        lock (_lock)
        {
            _colors[ledIndex] = color;
        }
    }

    /// <inheritdoc/>
    public void SetAllColors(RGBColor color)
    {
        lock (_lock)
        {
            Array.Fill(_colors, color);
        }
    }

    /// <inheritdoc/>
    public void SetColors(RGBColor[] colors)
    {
        ArgumentNullException.ThrowIfNull(colors);

        lock (_lock)
        {
            int count = Math.Min(colors.Length, _colors.Length);
            Array.Copy(colors, _colors, count);
        }
    }

    /// <inheritdoc/>
    public void ApplyColors()
    {
        lock (_lock)
        {
            if (!IsConnected)
            {
                if (AutoReconnect)
                {
                    if (!Connect())
                        return;
                }
                else
                {
                    return;
                }
            }

            if (_hidStream == null)
                return;

            try
            {
                if (_isHoltek2048)
                {
                    int r = (_colors[0].R + _colors[1].R + _colors[2].R) / 3;
                    int g = (_colors[0].G + _colors[1].G + _colors[2].G) / 3;
                    int b = (_colors[0].B + _colors[1].B + _colors[2].B) / 3;
                    var avg = new RGBColor((byte)r, (byte)g, (byte)b);

                    var now = DateTime.UtcNow;
                    bool colorChanged = Math.Abs(avg.R - _lastHoltekColor.R) >= 6 ||
                                        Math.Abs(avg.G - _lastHoltekColor.G) >= 6 ||
                                        Math.Abs(avg.B - _lastHoltekColor.B) >= 6;

                    if (_lastHoltekWriteUtc != DateTime.MinValue &&
                        (!colorChanged || (now - _lastHoltekWriteUtc).TotalMilliseconds < 250))
                    {
                        return;
                    }

                    // Unlock EEPROM/config write
                    var unlock = new byte[2048];
                    unlock[0] = 0x02;
                    unlock[1] = 0xF5;
                    unlock[2] = 0x00;
                    _hidStream.SetFeature(unlock);

                    // Write Profile 0 color & static mode at 0x0449 (6 bytes)
                    var write = new byte[2048];
                    write[0] = 0x02;
                    write[1] = 0xF3;
                    write[2] = 0x49;
                    write[3] = 0x04;
                    write[4] = 0x06;
                    write[8] = avg.R;
                    write[9] = avg.G;
                    write[10] = avg.B;
                    write[11] = 0x02; // Static
                    write[12] = 0x08; // Speed
                    write[13] = 0x01; // Mode flag
                    _hidStream.SetFeature(write);

                    // Apply / commit (required by Holtek 04D9 firmware to reload LED state)
                    var apply = new byte[2048];
                    apply[0] = 0x02;
                    apply[1] = 0xF1;
                    apply[2] = 0x02;
                    apply[3] = 0x01;
                    _hidStream.SetFeature(apply);

                    // Lock
                    var commit = new byte[2048];
                    commit[0] = 0x02;
                    commit[1] = 0xF5;
                    commit[2] = 0x01;
                    _hidStream.SetFeature(commit);

                    _lastHoltekColor = avg;
                    _lastHoltekWriteUtc = now;
                    return;
                }

                // Send all 3 zones in a single 65-byte packet
                byte[] packet = RedragonHidProtocol.BuildColorPacket(
                    ReportId,
                    offset: 0,
                    _colors,
                    sourceIndex: 0,
                    count: TotalZones
                );

                bool sent = RedragonHidProtocol.SendPacket(_hidStream, packet);
                if (!sent)
                {
                    Debug.WriteLine("[BomberMouse] Failed to transmit mouse color packet. Triggering disconnect.");
                    DisconnectInternal();
                }
            }
            catch (Exception ex)
            {
                Debug.WriteLine($"[BomberMouse] Hardware transmission exception: {ex.Message}");
                DisconnectInternal();
            }
        }
    }

    /// <inheritdoc/>
    public RGBColor[] GetCurrentColors()
    {
        lock (_lock)
        {
            return (RGBColor[])_colors.Clone();
        }
    }

    /// <inheritdoc/>
    public void SetBrightness(byte brightness)
    {
        lock (_lock)
        {
            _brightness = brightness;

            if (_isHoltek2048)
                return;

            if (IsConnected && _hidStream != null)
            {
                try
                {
                    byte[] packet = RedragonHidProtocol.BuildBrightnessPacket(brightness, ReportId);
                    RedragonHidProtocol.SendPacket(_hidStream, packet);
                }
                catch (Exception ex)
                {
                    Debug.WriteLine($"[BomberMouse] Failed to set brightness: {ex.Message}");
                }
            }
        }
    }

    /// <inheritdoc/>
    public byte GetBrightness() => _brightness;

    #endregion

    #region IDisposable

    /// <summary>
    /// Releases unmanaged resources and closes active USB streams.
    /// </summary>
    public void Dispose()
    {
        if (_isDisposed)
            return;

        _isDisposed = true;
        Disconnect();
        GC.SuppressFinalize(this);
    }

    #endregion
}
