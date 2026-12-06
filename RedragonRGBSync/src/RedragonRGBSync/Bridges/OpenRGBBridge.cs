namespace RedragonRGBSync.Bridges;

using System;
using System.Diagnostics;
using System.Linq;
using System.Net.Sockets;
using System.Threading;
using System.Threading.Tasks;
using OpenRGB.NET;
using OpenRGBColor = OpenRGB.NET.Color;
using OpenRGBDevice = OpenRGB.NET.Device;
using OpenRGBDeviceType = OpenRGB.NET.DeviceType;
using RedragonRGBSync.Core;

/// <summary>
/// Bridge integration with OpenRGB server (https://openrgb.org/).
/// Connects via the OpenRGB.NET client library, monitors keyboard/mouse controller colors,
/// and provides automatic reconnection with exponential backoff.
/// </summary>
public sealed class OpenRGBBridge : IBridge
{
    private static readonly int[] BackoffDelaysMs = [1000, 2000, 4000, 8000, 16000, 30000];

    private readonly object _lock = new();
    private OpenRgbClient? _client;
    private CancellationTokenSource? _cts;
    private Task? _monitorTask;
    private bool _isDisposed;
    private bool _isConnected;

    // Previous color cache to avoid firing duplicate event updates
    private RGBColor[]? _lastKeyboardColors;
    private RGBColor[]? _lastMouseColors;

    /// <summary>
    /// Gets the human-readable display name of the bridge.
    /// </summary>
    public string Name => "OpenRGB";

    /// <summary>
    /// Gets the ecosystem bridge type.
    /// </summary>
    public BridgeType Type => BridgeType.OpenRGB;

    /// <summary>
    /// Gets the priority of this bridge (50).
    /// </summary>
    public int Priority => 50;

    /// <summary>
    /// Gets or sets the OpenRGB server host address (default is "127.0.0.1").
    /// </summary>
    public string Host { get; set; } = "127.0.0.1";

    /// <summary>
    /// Gets or sets the OpenRGB server port (default is 6742).
    /// </summary>
    public int Port { get; set; } = 6742;

    /// <summary>
    /// Gets or sets the polling interval in milliseconds when reading controller colors from OpenRGB.
    /// Default is 33 ms (~30 FPS).
    /// </summary>
    public int PollingIntervalMs { get; set; } = 33;

    /// <summary>
    /// Gets a value indicating whether the OpenRGB server is currently reachable on the configured host/port.
    /// </summary>
    public bool IsAvailable
    {
        get
        {
            try
            {
                using var tcpClient = new TcpClient();
                var connectTask = tcpClient.ConnectAsync(Host, Port);
                if (connectTask.Wait(500))
                {
                    return tcpClient.Connected;
                }
                return false;
            }
            catch
            {
                return false;
            }
        }
    }

    /// <summary>
    /// Gets a value indicating whether the bridge is actively connected to the OpenRGB server.
    /// </summary>
    public bool IsConnected
    {
        get
        {
            lock (_lock)
            {
                return _isConnected && _client != null && _client.Connected;
            }
        }
        private set
        {
            lock (_lock)
            {
                _isConnected = value;
            }
        }
    }

    /// <summary>
    /// Event raised when new color frame data is received from OpenRGB.
    /// </summary>
    public event EventHandler<BridgeColorEventArgs>? ColorsReceived;

    /// <summary>
    /// Initializes a new instance of the <see cref="OpenRGBBridge"/> class.
    /// </summary>
    /// <param name="host">OpenRGB server hostname or IP address.</param>
    /// <param name="port">OpenRGB server port number.</param>
    public OpenRGBBridge(string host = "127.0.0.1", int port = 6742)
    {
        Host = host;
        Port = port;
    }

    /// <summary>
    /// Asynchronously connects to the OpenRGB server and begins monitoring colors.
    /// </summary>
    /// <param name="ct">Cancellation token for cancelling the connection attempt.</param>
    /// <returns>True if connection succeeded; otherwise, false.</returns>
    public async Task<bool> ConnectAsync(CancellationToken ct = default)
    {
        ObjectDisposedException.ThrowIf(_isDisposed, this);

        Disconnect();

        _cts = new CancellationTokenSource();
        var linkedCts = CancellationTokenSource.CreateLinkedTokenSource(_cts.Token, ct);

        try
        {
            bool connected = await Task.Run(() => TryConnectClient(), linkedCts.Token);
            if (!connected)
            {
                Log("[OpenRGBBridge] Failed initial connection to OpenRGB server. Starting background reconnection...");
                // Start background monitor which will handle exponential backoff reconnection
                _monitorTask = Task.Run(() => MonitorAndReconnectLoopAsync(_cts.Token));
                return false;
            }

            IsConnected = true;
            Log($"[OpenRGBBridge] Successfully connected to OpenRGB server at {Host}:{Port}.");

            _monitorTask = Task.Run(() => MonitorAndReconnectLoopAsync(_cts.Token));
            return true;
        }
        catch (OperationCanceledException)
        {
            Log("[OpenRGBBridge] Connection attempt cancelled.");
            return false;
        }
        catch (Exception ex)
        {
            LogError($"[OpenRGBBridge] Error connecting to OpenRGB server: {ex.Message}", ex);
            _monitorTask = Task.Run(() => MonitorAndReconnectLoopAsync(_cts.Token));
            return false;
        }
    }

    /// <summary>
    /// Disconnects from the OpenRGB server and terminates monitoring threads.
    /// </summary>
    public void Disconnect()
    {
        try
        {
            _cts?.Cancel();
        }
        catch
        {
            // Ignore cancel exceptions during shutdown
        }

        try
        {
            _monitorTask?.Wait(1000);
        }
        catch
        {
            // Ignore task wait exceptions during disconnect
        }

        lock (_lock)
        {
            try
            {
                _client?.Dispose();
            }
            catch (Exception ex)
            {
                LogWarning($"[OpenRGBBridge] Exception disposing OpenRGB client: {ex.Message}");
            }
            finally
            {
                _client = null;
                _isConnected = false;
            }
        }

        _cts?.Dispose();
        _cts = null;
        _monitorTask = null;

        Log("[OpenRGBBridge] Disconnected from OpenRGB server.");
    }

    /// <summary>
    /// Attempts to create and connect the OpenRGB.NET client instance.
    /// </summary>
    private bool TryConnectClient()
    {
        lock (_lock)
        {
            try
            {
                _client?.Dispose();
                _client = new OpenRgbClient(
                    ip: Host,
                    port: Port,
                    name: "RedragonRGBSync",
                    autoConnect: false);

                _client.Connect();
                return _client.Connected;
            }
            catch (Exception ex)
            {
                LogWarning($"[OpenRGBBridge] OpenRGBClient connection failed: {ex.Message}");
                _client?.Dispose();
                _client = null;
                return false;
            }
        }
    }

    /// <summary>
    /// Main background loop that queries controller colors at regular intervals
    /// and reconnects with exponential backoff if the connection is lost.
    /// </summary>
    private async Task MonitorAndReconnectLoopAsync(CancellationToken ct)
    {
        int backoffIndex = 0;

        while (!ct.IsCancellationRequested)
        {
            if (!IsConnected)
            {
                int delay = BackoffDelaysMs[Math.Min(backoffIndex, BackoffDelaysMs.Length - 1)];
                Log($"[OpenRGBBridge] Attempting reconnection in {delay} ms (backoff level {backoffIndex})...");

                try
                {
                    await Task.Delay(delay, ct);
                }
                catch (OperationCanceledException)
                {
                    break;
                }

                if (TryConnectClient())
                {
                    IsConnected = true;
                    backoffIndex = 0;
                    Log($"[OpenRGBBridge] Reconnected to OpenRGB server at {Host}:{Port}!");
                }
                else
                {
                    backoffIndex++;
                    continue;
                }
            }

            // Client is connected: poll controller colors
            try
            {
                PollColorsFromControllers();
                await Task.Delay(PollingIntervalMs, ct);
            }
            catch (OperationCanceledException)
            {
                break;
            }
            catch (Exception ex)
            {
                LogWarning($"[OpenRGBBridge] Error during color polling: {ex.Message}. Connection dropped.");
                IsConnected = false;
                backoffIndex = 0;
            }
        }
    }

    /// <summary>
    /// Fetches all controllers from the OpenRGB server and extracts keyboard/mouse colors.
    /// </summary>
    private void PollColorsFromControllers()
    {
        OpenRgbClient? client;
        lock (_lock)
        {
            client = _client;
            if (client == null || !client.Connected)
            {
                IsConnected = false;
                return;
            }
        }

        OpenRGBDevice[] devices;
        try
        {
            devices = client.GetAllControllerData();
        }
        catch (Exception)
        {
            IsConnected = false;
            throw;
        }

        if (devices == null || devices.Length == 0)
        {
            return;
        }

        RGBColor[]? keyboardColors = null;
        RGBColor[]? mouseColors = null;
        RGBColor? ambientColor = null;

        // Find primary keyboard controller: prioritize devices with "Redragon" or DeviceType.Keyboard
        var keyboardDevice = devices.FirstOrDefault(d =>
            d.Type == OpenRGBDeviceType.Keyboard &&
            d.Name.Contains("Redragon", StringComparison.OrdinalIgnoreCase))
            ?? devices.FirstOrDefault(d => d.Type == OpenRGBDeviceType.Keyboard)
            ?? devices.FirstOrDefault(d => d.Name.Contains("Keyboard", StringComparison.OrdinalIgnoreCase));

        // Find primary mouse controller
        var mouseDevice = devices.FirstOrDefault(d =>
            d.Type == OpenRGBDeviceType.Mouse &&
            d.Name.Contains("Redragon", StringComparison.OrdinalIgnoreCase))
            ?? devices.FirstOrDefault(d => d.Type == OpenRGBDeviceType.Mouse)
            ?? devices.FirstOrDefault(d => d.Name.Contains("Mouse", StringComparison.OrdinalIgnoreCase));

        if (keyboardDevice != null && keyboardDevice.Colors != null && keyboardDevice.Colors.Length > 0)
        {
            keyboardColors = new RGBColor[keyboardDevice.Colors.Length];
            long totalR = 0, totalG = 0, totalB = 0;

            for (int i = 0; i < keyboardDevice.Colors.Length; i++)
            {
                OpenRGBColor c = keyboardDevice.Colors[i];
                keyboardColors[i] = new RGBColor(c.R, c.G, c.B);
                totalR += c.R;
                totalG += c.G;
                totalB += c.B;
            }

            if (keyboardColors.Length > 0)
            {
                ambientColor = new RGBColor(
                    (byte)(totalR / keyboardColors.Length),
                    (byte)(totalG / keyboardColors.Length),
                    (byte)(totalB / keyboardColors.Length));
            }
        }

        if (mouseDevice != null && mouseDevice.Colors != null && mouseDevice.Colors.Length > 0)
        {
            mouseColors = new RGBColor[mouseDevice.Colors.Length];
            for (int i = 0; i < mouseDevice.Colors.Length; i++)
            {
                OpenRGBColor c = mouseDevice.Colors[i];
                mouseColors[i] = new RGBColor(c.R, c.G, c.B);
            }
        }

        // Only fire event if color data has changed
        if (HasColorsChanged(keyboardColors, mouseColors))
        {
            _lastKeyboardColors = keyboardColors;
            _lastMouseColors = mouseColors;

            ColorsReceived?.Invoke(this, new BridgeColorEventArgs
            {
                KeyboardColors = keyboardColors,
                MouseColors = mouseColors,
                AmbientColor = ambientColor,
                SourceApplication = "OpenRGB"
            });
        }
    }

    /// <summary>
    /// Checks whether the newly queried colors differ from the cached previous frame.
    /// </summary>
    private bool HasColorsChanged(RGBColor[]? newKb, RGBColor[]? newMouse)
    {
        if (_lastKeyboardColors == null && newKb != null) return true;
        if (_lastMouseColors == null && newMouse != null) return true;

        if (newKb != null && _lastKeyboardColors != null)
        {
            if (newKb.Length != _lastKeyboardColors.Length) return true;
            for (int i = 0; i < newKb.Length; i++)
            {
                if (newKb[i] != _lastKeyboardColors[i]) return true;
            }
        }

        if (newMouse != null && _lastMouseColors != null)
        {
            if (newMouse.Length != _lastMouseColors.Length) return true;
            for (int i = 0; i < newMouse.Length; i++)
            {
                if (newMouse[i] != _lastMouseColors[i]) return true;
            }
        }

        return false;
    }

    private static void Log(string message) => Console.WriteLine(message);
    private static void LogWarning(string message) => Trace.TraceWarning(message);
    private static void LogError(string message, Exception ex) => Trace.TraceError($"{message}: {ex}");

    /// <summary>
    /// Disposes the OpenRGBBridge and releases all socket and background task resources.
    /// </summary>
    public void Dispose()
    {
        if (_isDisposed) return;
        _isDisposed = true;

        Disconnect();
        GC.SuppressFinalize(this);
    }
}
