namespace RedragonRGBSync.Bridges;

using System;
using RedragonRGBSync.Core;

/// <summary>
/// Event arguments containing lighting data received from an external RGB ecosystem bridge.
/// </summary>
public class BridgeColorEventArgs : EventArgs
{
    /// <summary>
    /// Gets the per-key colors for the keyboard, or null if no keyboard colors were provided.
    /// </summary>
    public RGBColor[]? KeyboardColors { get; init; }

    /// <summary>
    /// Gets the per-zone or per-LED colors for the mouse, or null if no mouse colors were provided.
    /// </summary>
    public RGBColor[]? MouseColors { get; init; }

    /// <summary>
    /// Gets an overall ambient color representing the scene or device lighting, if provided.
    /// </summary>
    public RGBColor? AmbientColor { get; init; }

    /// <summary>
    /// Gets the name of the source game or application that provided this color data.
    /// </summary>
    public string? SourceApplication { get; init; }

    /// <summary>
    /// Gets the UTC timestamp when this color frame was received or generated.
    /// </summary>
    public DateTime Timestamp { get; init; } = DateTime.UtcNow;

    /// <summary>
    /// Initializes a new instance of the <see cref="BridgeColorEventArgs"/> class.
    /// </summary>
    public BridgeColorEventArgs()
    {
    }

    /// <summary>
    /// Initializes a new instance of the <see cref="BridgeColorEventArgs"/> class with specified colors and source.
    /// </summary>
    /// <param name="keyboardColors">Array of RGB colors for keyboard keys, or null.</param>
    /// <param name="mouseColors">Array of RGB colors for mouse zones, or null.</param>
    /// <param name="ambientColor">Single ambient RGB color, or null.</param>
    /// <param name="sourceApplication">Name of the sending game or ecosystem, or null.</param>
    public BridgeColorEventArgs(
        RGBColor[]? keyboardColors,
        RGBColor[]? mouseColors = null,
        RGBColor? ambientColor = null,
        string? sourceApplication = null)
    {
        KeyboardColors = keyboardColors;
        MouseColors = mouseColors;
        AmbientColor = ambientColor;
        SourceApplication = sourceApplication;
        Timestamp = DateTime.UtcNow;
    }
}
