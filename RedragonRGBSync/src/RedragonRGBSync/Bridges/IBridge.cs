namespace RedragonRGBSync.Bridges;

using System;
using System.Threading;
using System.Threading.Tasks;
using RedragonRGBSync.Core;

/// <summary>
/// Defines the contract for an RGB ecosystem integration bridge.
/// Bridges receive lighting colors and animation frames from third-party RGB software,
/// game SDKs, or operating system lighting services and convert them to Redragon RGB color data.
/// </summary>
public interface IBridge : IDisposable
{
    /// <summary>
    /// Gets the display name of this integration bridge (e.g. "OpenRGB", "Razer Chroma SDK").
    /// </summary>
    string Name { get; }

    /// <summary>
    /// Gets the ecosystem bridge type.
    /// </summary>
    BridgeType Type { get; }

    /// <summary>
    /// Gets a value indicating whether the bridge's external dependencies (server, SDK, registry, or service)
    /// are installed and currently available on this machine.
    /// </summary>
    bool IsAvailable { get; }

    /// <summary>
    /// Gets a value indicating whether the bridge is actively connected and processing lighting frames.
    /// </summary>
    bool IsConnected { get; }

    /// <summary>
    /// Gets the priority of this bridge. Higher numerical values take precedence when multiple bridges are active.
    /// For example: ChromaSDK (100) > GameSense (60) > OpenRGB (50) > IcueSDK (40) > DynamicLighting (30).
    /// </summary>
    int Priority { get; }

    /// <summary>
    /// Asynchronously establishes a connection to the external RGB ecosystem or service.
    /// </summary>
    /// <param name="ct">Cancellation token for aborting the connection attempt.</param>
    /// <returns>True if the connection was established successfully; otherwise, false.</returns>
    Task<bool> ConnectAsync(CancellationToken ct = default);

    /// <summary>
    /// Disconnects from the external RGB ecosystem and halts any active background polling or listeners.
    /// </summary>
    void Disconnect();

    /// <summary>
    /// Event raised whenever new lighting colors or animation frames are received from this bridge.
    /// </summary>
    event EventHandler<BridgeColorEventArgs>? ColorsReceived;
}
