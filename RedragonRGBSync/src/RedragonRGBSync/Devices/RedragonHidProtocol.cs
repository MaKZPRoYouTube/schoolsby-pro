namespace RedragonRGBSync.Devices;

using System.Diagnostics;
using HidSharp;
using RedragonRGBSync.Core;

/// <summary>
/// Status and metadata parsed from a Redragon HID response packet.
/// </summary>
public record DeviceResponse(
    bool IsSuccess,
    byte ReportId,
    byte Command,
    byte StatusCode,
    byte[] Payload
);

/// <summary>
/// Low-level USB HID protocol implementation for Redragon RGB gaming peripherals.
/// Handles 65-byte packet serialization, command formatting, and device discovery via HidSharp.
/// </summary>
/// <remarks>
/// Packet Wire Format (65 bytes total):
/// <code>
/// +----------+-------------+-------------------------------------------------------+
/// | Byte(s)  | Field       | Description                                           |
/// +----------+-------------+-------------------------------------------------------+
/// | 0        | Report ID   | Standard HID report identifier (typically 0x04)       |
/// | 1        | Command     | 0x01: Info/Query, 0x02: SetColor, 0x03: SetEffect,   |
/// |          |             | 0x04: SetBrightness, 0x05: Reset                     |
/// | 2        | Zone / Page | Lighting zone or memory page (0x00 = All / Primary)   |
/// | 3..4     | Offset      | 16-bit little-endian starting LED offset (0–65535)   |
/// | 5        | Count       | Number of LEDs encoded in this packet (max 19)        |
/// | 6..62    | Color Data  | RGB triplets (3 bytes per LED: R, G, B)               |
/// | 63..64   | Padding     | Zero-padding to align to exactly 65 bytes             |
/// +----------+-------------+-------------------------------------------------------+
/// </code>
/// </remarks>
public static class RedragonHidProtocol
{
    #region Vendor and Product IDs

    /// <summary>
    /// Primary SinoWealth / EVision USB Vendor ID used by the majority of Redragon peripherals.
    /// </summary>
    public const int VendorId = 0x258A;

    /// <summary>
    /// Secondary Sonix USB Vendor ID used by select Redragon models.
    /// </summary>
    public const int SecondaryVendorId = 0x0C45;

    /// <summary>
    /// Holtek Semiconductor USB Vendor ID used by select Redragon mice (e.g. Bomber).
    /// </summary>
    public const int HoltekVendorId = 0x04D9;

    /// <summary>
    /// Redragon K633 Ryze RGB TKL Keyboard Product ID.
    /// </summary>
    public const int RyzePid = 0x0090;

    /// <summary>
    /// Redragon Bomber RGB Mouse Product ID.
    /// </summary>
    public const int BomberPid = 0x0036;

    /// <summary>
    /// Redragon Bomber RGB Mouse Product ID (Holtek variant).
    /// </summary>
    public const int BomberHoltekPid = 0xFC70;

    /// <summary>
    /// Known alternative Redragon keyboard Product IDs (Kumara, Draconic, Devarajas, Horus, Fizz, etc.).
    /// </summary>
    public static readonly int[] AlternativeKeyboardPids =
    [
        0x0016, // K552 Kumara v1
        0x0049, // K552 Kumara v2 / K530 Draconic
        0x002A, // K556 Devarajas
        0x0084, // K582 Surara
        0x0091, // K621 Horus
        0x0109  // K599 Deimos
    ];

    /// <summary>
    /// Known alternative Redragon mouse Product IDs (Cobra, Impact, Storm, Predator, etc.).
    /// </summary>
    public static readonly int[] AlternativeMousePids =
    [
        BomberHoltekPid, // Bomber (Holtek)
        0x1007, // M711 Cobra
        0x2001, // M908 Impact
        0x0029, // M808 Storm
        0x0040  // M602 Griffin
    ];

    #endregion

    #region Protocol Constants

    /// <summary>Fixed HID packet length required by Redragon firmware (1 byte Report ID + 64 data bytes).</summary>
    public const int PacketSize = 65;

    /// <summary>Standard HID report ID for RGB control feature reports.</summary>
    public const byte DefaultReportId = 0x04;

    /// <summary>Command: Query device information / hardware status.</summary>
    public const byte CmdGetInfo = 0x01;

    /// <summary>Command: Set per-key / zone RGB colors directly.</summary>
    public const byte CmdSetColor = 0x02;

    /// <summary>Command: Activate onboard hardware lighting effect mode.</summary>
    public const byte CmdSetEffect = 0x03;

    /// <summary>Command: Adjust hardware master brightness level.</summary>
    public const byte CmdSetBrightness = 0x04;

    /// <summary>Maximum number of RGB LEDs that fit into a single 65-byte packet (57 data bytes / 3 = 19).</summary>
    public const int MaxLedsPerPacket = 19;

    #endregion

    #region Packet Builders

    /// <summary>
    /// Builds a 65-byte HID feature report packet containing RGB color data for a slice of LEDs.
    /// </summary>
    /// <param name="reportId">HID Report ID (usually 0x04).</param>
    /// <param name="offset">Zero-based hardware LED index starting offset.</param>
    /// <param name="colors">Array of colors to sample from.</param>
    /// <param name="sourceIndex">Index inside the <paramref name="colors"/> array to start copying from.</param>
    /// <param name="count">Number of LEDs to write (clamped to <see cref="MaxLedsPerPacket"/>).</param>
    /// <param name="zone">Target lighting zone or page (default 0x00).</param>
    /// <returns>A 65-byte array ready to transmit via USB HID SetFeature or Write.</returns>
    public static byte[] BuildColorPacket(
        byte reportId,
        int offset,
        RGBColor[] colors,
        int sourceIndex = 0,
        int count = -1,
        byte zone = 0x00)
    {
        ArgumentNullException.ThrowIfNull(colors);

        if (sourceIndex < 0 || sourceIndex >= colors.Length)
            throw new ArgumentOutOfRangeException(nameof(sourceIndex), "Source index out of range.");

        int available = colors.Length - sourceIndex;
        int ledsToSend = count <= 0 ? Math.Min(available, MaxLedsPerPacket) : Math.Clamp(count, 1, Math.Min(available, MaxLedsPerPacket));

        byte[] packet = new byte[PacketSize];
        packet[0] = reportId;
        packet[1] = CmdSetColor;
        packet[2] = zone;
        packet[3] = (byte)(offset & 0xFF);
        packet[4] = (byte)((offset >> 8) & 0xFF);
        packet[5] = (byte)ledsToSend;

        int byteIndex = 6;
        for (int i = 0; i < ledsToSend; i++)
        {
            var color = colors[sourceIndex + i];
            packet[byteIndex++] = color.R;
            packet[byteIndex++] = color.G;
            packet[byteIndex++] = color.B;
        }

        // Remaining bytes 6..64 are zeroed by default
        return packet;
    }

    /// <summary>
    /// Builds a 65-byte packet adjusting the hardware brightness level.
    /// </summary>
    /// <param name="brightness">Brightness level (0 = Off, 255 = Max).</param>
    /// <param name="reportId">HID Report ID (usually 0x04).</param>
    /// <returns>65-byte HID packet.</returns>
    public static byte[] BuildBrightnessPacket(byte brightness, byte reportId = DefaultReportId)
    {
        byte[] packet = new byte[PacketSize];
        packet[0] = reportId;
        packet[1] = CmdSetBrightness;
        packet[2] = 0x00; // All zones
        packet[3] = brightness;
        packet[4] = 0x00;
        packet[5] = 0x01; // 1 parameter
        return packet;
    }

    /// <summary>
    /// Builds a 65-byte packet configuring onboard hardware lighting effects.
    /// </summary>
    /// <param name="effectId">Firmware effect ID (0 = Off, 1 = Static, 2 = Breathing, 3 = Wave, etc.).</param>
    /// <param name="speed">Effect animation speed (0–255).</param>
    /// <param name="brightness">Brightness level (0–255).</param>
    /// <param name="color">Primary tint color for the hardware effect.</param>
    /// <param name="reportId">HID Report ID (usually 0x04).</param>
    /// <returns>65-byte HID packet.</returns>
    public static byte[] BuildEffectPacket(
        byte effectId,
        byte speed,
        byte brightness,
        RGBColor color,
        byte reportId = DefaultReportId)
    {
        byte[] packet = new byte[PacketSize];
        packet[0] = reportId;
        packet[1] = CmdSetEffect;
        packet[2] = effectId;
        packet[3] = speed;
        packet[4] = brightness;
        packet[5] = 0x03; // 3 color bytes follow
        packet[6] = color.R;
        packet[7] = color.G;
        packet[8] = color.B;
        return packet;
    }

    #endregion

    #region Response Parsing

    /// <summary>
    /// Validates and parses raw HID response data received from a Redragon peripheral.
    /// </summary>
    /// <param name="data">Raw byte buffer read from HID stream.</param>
    /// <returns>Parsed <see cref="DeviceResponse"/> instance.</returns>
    public static DeviceResponse ParseDeviceResponse(byte[]? data)
    {
        if (data == null || data.Length == 0)
        {
            return new DeviceResponse(false, 0, 0, 0xFF, Array.Empty<byte>());
        }

        byte reportId = data[0];
        byte command = data.Length > 1 ? data[1] : (byte)0;
        byte status = data.Length > 2 ? data[2] : (byte)0;

        byte[] payload = data.Length > 3 ? data[3..] : Array.Empty<byte>();
        bool isSuccess = status == 0x00 || status == 0x01; // Standard ack codes

        return new DeviceResponse(isSuccess, reportId, command, status, payload);
    }

    #endregion

    #region Device Enumeration

    /// <summary>
    /// Scans the system for all connected Redragon USB HID devices matching known Vendor and Product IDs.
    /// </summary>
    /// <returns>Collection of detected HidSharp <see cref="HidDevice"/> instances.</returns>
    public static IEnumerable<HidDevice> FindDevices()
    {
        var allDevices = DeviceList.Local.GetHidDevices();
        foreach (var device in allDevices)
        {
            if (IsMatchingRedragonDevice(device.VendorID, device.ProductID))
            {
                yield return device;
            }
        }
    }

    /// <summary>
    /// Determines whether the given Vendor ID and Product ID correspond to a known Redragon device.
    /// </summary>
    public static bool IsMatchingRedragonDevice(int vid, int pid)
    {
        if (vid != VendorId && vid != SecondaryVendorId && vid != HoltekVendorId)
            return false;

        if (pid == RyzePid || pid == BomberPid)
            return true;

        if (Array.IndexOf(AlternativeKeyboardPids, pid) >= 0)
            return true;

        if (Array.IndexOf(AlternativeMousePids, pid) >= 0)
            return true;

        return false;
    }

    /// <summary>
    /// Identifies the device category based on Product ID.
    /// </summary>
    public static DeviceType? IdentifyDeviceType(int pid)
    {
        if (pid == RyzePid || Array.IndexOf(AlternativeKeyboardPids, pid) >= 0)
            return DeviceType.Keyboard;

        if (pid == BomberPid || Array.IndexOf(AlternativeMousePids, pid) >= 0)
            return DeviceType.Mouse;

        return null;
    }

    /// <summary>
    /// Safely writes an HID packet using Feature Report or standard Output Report.
    /// </summary>
    /// <param name="stream">Active HidStream connected to peripheral.</param>
    /// <param name="packet">65-byte packet to send.</param>
    /// <returns><c>true</c> if transmission succeeded; otherwise, <c>false</c>.</returns>
    public static bool SendPacket(HidStream stream, byte[] packet)
    {
        ArgumentNullException.ThrowIfNull(stream);
        ArgumentNullException.ThrowIfNull(packet);

        try
        {
            // First attempt sending via SetFeature (standard for RGB configuration)
            stream.SetFeature(packet);
            return true;
        }
        catch (Exception exFeature)
        {
            Debug.WriteLine($"[RedragonHid] SetFeature failed ({exFeature.Message}), attempting Write fallback...");
            try
            {
                // Fallback to standard interrupt Write
                stream.Write(packet);
                return true;
            }
            catch (Exception exWrite)
            {
                Debug.WriteLine($"[RedragonHid] Write fallback failed: {exWrite.Message}");
                return false;
            }
        }
    }

    #endregion
}
