namespace RedragonRGBSync.Devices;

using System.Diagnostics;
using HidSharp;
using RedragonRGBSync.Core;

/// <summary>
/// Hardware controller for the Redragon K633 Ryze RGB mechanical TKL keyboard.
/// Manages 87 per-key LEDs, USB HID stream communication, multi-packet frame transmission, and auto-reconnection.
/// </summary>
public sealed class RedragonRyzeKeyboard : IRedragonDevice
{
    // Exact 68-key Sinodragon matrix mapping for Redragon K633CGO-RGB (VID 0x258A, PID 0x0049)
    // (SinodragonPos 0..95, Normalized X 0..1, Normalized Y 0..1)
    private static readonly (int Pos, double X, double Y)[] K633SinodragonMap =
    [
        // Row 0: Esc, 1..=, Backspace, Delete, PgUp
        (1,  0.00, 0.00), (7,  0.07, 0.00), (13, 0.13, 0.00), (19, 0.20, 0.00), (25, 0.27, 0.00),
        (31, 0.33, 0.00), (37, 0.40, 0.00), (43, 0.47, 0.00), (49, 0.53, 0.00), (55, 0.60, 0.00),
        (61, 0.67, 0.00), (67, 0.73, 0.00), (73, 0.80, 0.00), (79, 0.88, 0.00), (85, 0.98, 0.00),
        // Row 1: Tab, Q..], \, `, PgDn
        (2,  0.02, 0.25), (8,  0.10, 0.25), (14, 0.17, 0.25), (20, 0.23, 0.25), (26, 0.30, 0.25),
        (32, 0.37, 0.25), (38, 0.43, 0.25), (44, 0.50, 0.25), (50, 0.57, 0.25), (56, 0.63, 0.25),
        (62, 0.70, 0.25), (68, 0.77, 0.25), (74, 0.83, 0.25), (80, 0.90, 0.25), (86, 0.98, 0.25),
        // Row 2: CapsLock, A..', Enter, PgUp(87)
        (3,  0.03, 0.50), (9,  0.12, 0.50), (15, 0.18, 0.50), (21, 0.25, 0.50), (27, 0.32, 0.50),
        (33, 0.38, 0.50), (39, 0.45, 0.50), (45, 0.52, 0.50), (51, 0.58, 0.50), (57, 0.65, 0.50),
        (63, 0.72, 0.50), (69, 0.78, 0.50), (81, 0.88, 0.50), (87, 0.98, 0.50),
        // Row 3: LShift, Z../, RShift, Up, PgDn(88)
        (4,  0.04, 0.75), (10, 0.15, 0.75), (16, 0.22, 0.75), (22, 0.28, 0.75), (28, 0.35, 0.75),
        (34, 0.42, 0.75), (40, 0.48, 0.75), (46, 0.55, 0.75), (52, 0.62, 0.75), (58, 0.68, 0.75),
        (64, 0.75, 0.75), (70, 0.83, 0.75), (82, 0.92, 0.75), (88, 0.98, 0.75),
        // Row 4: LCtrl, LWin, LAlt, Space, RAlt, Fn, App, Left, Down, Right
        (5,  0.02, 1.00), (11, 0.10, 1.00), (17, 0.18, 1.00), (35, 0.42, 1.00), (53, 0.66, 1.00),
        (59, 0.73, 1.00), (65, 0.79, 1.00), (77, 0.85, 1.00), (83, 0.92, 1.00), (89, 0.98, 1.00),
    ];

    private static readonly int[] K633NearestLayoutIndex = BuildK633NearestMap();

    private static int[] BuildK633NearestMap()
    {
        var keys = KeyboardLayout.Keys;
        var map = new int[K633SinodragonMap.Length];
        for (int i = 0; i < K633SinodragonMap.Length; i++)
        {
            var (_, kx, ky) = K633SinodragonMap[i];
            int bestIdx = 0;
            double bestDist = double.MaxValue;
            for (int j = 0; j < keys.Count; j++)
            {
                double dx = keys[j].X - kx;
                double dy = keys[j].Y - ky;
                double d = dx * dx + dy * dy;
                if (d < bestDist)
                {
                    bestDist = d;
                    bestIdx = j;
                }
            }
            map[i] = bestIdx;
        }
        return map;
    }

    private readonly object _lock = new();
    private readonly RGBColor[] _colors = new RGBColor[KeyboardLayout.TotalKeys];

    private HidDevice? _hidDevice;
    private HidStream? _hidStream;
    private bool _isDisposed;
    private bool _isSinodragon382;
    private byte _brightness = 255;

    /// <summary>
    /// Initializes a new instance of the <see cref="RedragonRyzeKeyboard"/> class.
    /// </summary>
    public RedragonRyzeKeyboard()
    {
        DeviceId = $"VID_{RedragonHidProtocol.VendorId:X4}&PID_{RedragonHidProtocol.RyzePid:X4}";
    }

    #region IRedragonDevice Properties

    /// <inheritdoc/>
    public string Name => "Redragon K633 Ryze RGB";

    /// <inheritdoc/>
    public string DeviceId { get; private set; }

    /// <inheritdoc/>
    public DeviceType Type => DeviceType.Keyboard;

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
    public int LedCount => KeyboardLayout.TotalKeys;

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

            Debug.WriteLine($"[RyzeKeyboard] Scanning for Redragon Ryze keyboard (VID: 0x{RedragonHidProtocol.VendorId:X4}, PID: 0x{RedragonHidProtocol.RyzePid:X4})...");

            var candidates = RedragonHidProtocol.FindDevices()
                .Where(d => d.ProductID == RedragonHidProtocol.RyzePid ||
                            Array.IndexOf(RedragonHidProtocol.AlternativeKeyboardPids, d.ProductID) >= 0)
                .OrderByDescending(d => d.GetMaxFeatureReportLength() == 382)
                .ThenByDescending(d => d.GetMaxFeatureReportLength() >= RedragonHidProtocol.PacketSize)
                .ThenByDescending(d => d.GetMaxOutputReportLength() >= RedragonHidProtocol.PacketSize)
                .ToList();

            if (candidates.Count == 0)
            {
                Debug.WriteLine("[RyzeKeyboard] No matching keyboard device found on USB bus.");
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
                        _isSinodragon382 = candidate.GetMaxFeatureReportLength() == 382;
                        DeviceId = candidate.DevicePath;

                        Debug.WriteLine($"[RyzeKeyboard] Successfully connected to {Name} at {DeviceId}");
                        return true;
                    }
                }
                catch (Exception ex)
                {
                    Debug.WriteLine($"[RyzeKeyboard] Failed to open candidate device {candidate.DevicePath}: {ex.Message}");
                }
            }

            Debug.WriteLine("[RyzeKeyboard] Could not open any matching keyboard HID endpoint.");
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
                Debug.WriteLine($"[RyzeKeyboard] Exception during stream disposal: {ex.Message}");
            }
            finally
            {
                _hidStream = null;
                _hidDevice = null;
                Debug.WriteLine($"[RyzeKeyboard] Disconnected from {Name}.");
            }
        }
    }

    #endregion

    #region Lighting Control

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
                if (_isSinodragon382)
                {
                    var packet = new byte[382];
                    packet[0] = 0x08;
                    packet[1] = 0x0A;
                    packet[2] = 0x7A;
                    packet[3] = 0x01;

                    // Fill all 68 K633CGO-RGB Sinodragon LED slots using exact hardware positions
                    for (int i = 0; i < K633SinodragonMap.Length; i++)
                    {
                        int pos = K633SinodragonMap[i].Pos;
                        int layoutIdx = K633NearestLayoutIndex[i];
                        var c = layoutIdx < _colors.Length ? _colors[layoutIdx] : RGBColor.Black;
                        int off = 4 + pos * 3;
                        packet[off] = c.R;
                        packet[off + 1] = c.G;
                        packet[off + 2] = c.B;
                    }

                    _hidStream.SetFeature(packet);
                    return;
                }

                // Send all 87 LEDs in chunks of up to 19 LEDs per 65-byte packet
                int offset = 0;
                while (offset < LedCount)
                {
                    int chunk = Math.Min(LedCount - offset, RedragonHidProtocol.MaxLedsPerPacket);
                    byte[] packet = RedragonHidProtocol.BuildColorPacket(
                        ReportId,
                        offset,
                        _colors,
                        sourceIndex: offset,
                        count: chunk
                    );

                    bool sent = RedragonHidProtocol.SendPacket(_hidStream, packet);
                    if (!sent)
                    {
                        Debug.WriteLine($"[RyzeKeyboard] Failed to transmit packet at offset {offset}. Triggering disconnect.");
                        DisconnectInternal();
                        break;
                    }

                    offset += chunk;
                }
            }
            catch (Exception ex)
            {
                Debug.WriteLine($"[RyzeKeyboard] Hardware transmission exception: {ex.Message}");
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

            if (_isSinodragon382)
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
                    Debug.WriteLine($"[RyzeKeyboard] Failed to set brightness: {ex.Message}");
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
