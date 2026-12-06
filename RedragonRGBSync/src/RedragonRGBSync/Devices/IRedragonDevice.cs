namespace RedragonRGBSync.Devices;

using RedragonRGBSync.Core;

/// <summary>
/// Common contract for all Redragon RGB peripheral devices (keyboards, mice, mats, headsets).
/// </summary>
public interface IRedragonDevice : IDisposable
{
    /// <summary>
    /// Gets the human-readable display name of the device (e.g. "Redragon K633 Ryze RGB").
    /// </summary>
    string Name { get; }

    /// <summary>
    /// Gets the unique hardware identifier or USB path for this device.
    /// </summary>
    string DeviceId { get; }

    /// <summary>
    /// Gets the category type of peripheral (Keyboard or Mouse).
    /// </summary>
    DeviceType Type { get; }

    /// <summary>
    /// Gets a value indicating whether the USB HID stream is actively open and communication is healthy.
    /// </summary>
    bool IsConnected { get; }

    /// <summary>
    /// Gets the total number of controllable RGB LEDs or lighting zones.
    /// </summary>
    int LedCount { get; }

    /// <summary>
    /// Synchronously attempts to open the USB HID connection to the hardware device.
    /// </summary>
    /// <returns><c>true</c> if successfully connected; otherwise, <c>false</c>.</returns>
    bool Connect();

    /// <summary>
    /// Asynchronously attempts to open the USB HID connection to the hardware device.
    /// </summary>
    /// <returns>A task returning <c>true</c> if successfully connected; otherwise, <c>false</c>.</returns>
    Task<bool> ConnectAsync();

    /// <summary>
    /// Closes the active USB HID communication channel and releases handle resources.
    /// </summary>
    void Disconnect();

    /// <summary>
    /// Sets the target color for an individual LED in the local staging buffer.
    /// Call <see cref="ApplyColors"/> to transmit changes to the hardware.
    /// </summary>
    /// <param name="ledIndex">Zero-based index of the target LED (0 to <see cref="LedCount"/> - 1).</param>
    /// <param name="color">RGB color value to assign.</param>
    void SetColor(int ledIndex, RGBColor color);

    /// <summary>
    /// Sets all LEDs in the local staging buffer to a uniform color.
    /// Call <see cref="ApplyColors"/> to transmit changes to the hardware.
    /// </summary>
    /// <param name="color">RGB color value to assign.</param>
    void SetAllColors(RGBColor color);

    /// <summary>
    /// Copies an array of colors into the local staging buffer.
    /// Call <see cref="ApplyColors"/> to transmit changes to the hardware.
    /// </summary>
    /// <param name="colors">Array of RGB colors. Length must match or exceed the device requirements.</param>
    void SetColors(RGBColor[] colors);

    /// <summary>
    /// Encodes and flushes the staging color buffer to the hardware over the USB HID connection.
    /// </summary>
    void ApplyColors();

    /// <summary>
    /// Retrieves a snapshot copy of the current staging color buffer.
    /// </summary>
    /// <returns>Array of current <see cref="RGBColor"/> values.</returns>
    RGBColor[] GetCurrentColors();

    /// <summary>
    /// Sets the hardware or master brightness level (0 = Off, 255 = Maximum brightness).
    /// </summary>
    /// <param name="brightness">Brightness level (0–255).</param>
    void SetBrightness(byte brightness);

    /// <summary>
    /// Gets the current master brightness level (0–255).
    /// </summary>
    /// <returns>Brightness level.</returns>
    byte GetBrightness();
}
