namespace RedragonRGBSync.Bridges;

using RedragonRGBSync.Core;

/// <summary>
/// Manages all RGB bridges and coordinates color data flow.
/// Routes colors from the highest-priority connected bridge to devices.
/// </summary>
public sealed class BridgeManager : IDisposable
{
    private readonly List<IBridge> _bridges = new();
    private readonly object _lock = new();
    private CancellationTokenSource? _cts;
    private Task? _availabilityTask;
    private bool _disposed;

    /// <summary>All registered bridges.</summary>
    public IReadOnlyList<IBridge> Bridges
    {
        get { lock (_lock) return _bridges.ToList(); }
    }

    /// <summary>
    /// The bridge currently providing color data (highest priority among connected bridges).
    /// </summary>
    public IBridge? ActiveBridge
    {
        get
        {
            lock (_lock)
            {
                return _bridges
                    .Where(b => b.IsConnected)
                    .OrderByDescending(b => b.Priority)
                    .FirstOrDefault();
            }
        }
    }

    /// <summary>Consolidated event: fired when any bridge provides new color data.</summary>
    public event EventHandler<BridgeColorEventArgs>? ColorsReceived;

    /// <summary>Fired when a bridge connects or disconnects.</summary>
    public event Action<IBridge, bool>? BridgeStateChanged;

    public BridgeManager()
    {
        RegisterBuiltInBridges();
    }

    private void RegisterBuiltInBridges()
    {
        RegisterBridge(new ChromaEmulationBridge());
        RegisterBridge(new OpenRGBBridge());
        RegisterBridge(new GameSenseBridge());
        RegisterBridge(new IcueBridge());
        RegisterBridge(new DynamicLightingBridge());
    }

    /// <summary>Register a bridge for use.</summary>
    public void RegisterBridge(IBridge bridge)
    {
        lock (_lock)
        {
            bridge.ColorsReceived += OnBridgeColorsReceived;
            _bridges.Add(bridge);
        }
    }

    /// <summary>Connect all available bridges.</summary>
    public async Task ConnectAllAsync(CancellationToken ct = default)
    {
        _cts = CancellationTokenSource.CreateLinkedTokenSource(ct);

        List<IBridge> bridges;
        lock (_lock)
        {
            bridges = _bridges.ToList();
        }

        var tasks = new List<Task>();
        foreach (var bridge in bridges)
        {
            tasks.Add(ConnectBridgeAsync(bridge, ct));
        }

        await Task.WhenAll(tasks);

        // Start periodic availability check
        _availabilityTask = Task.Run(() => AvailabilityCheckLoop(_cts.Token), _cts.Token);

        System.Diagnostics.Debug.WriteLine(
            $"[BridgeManager] Connected bridges: {string.Join(", ", _bridges.Where(b => b.IsConnected).Select(b => b.Name))}");
    }

    /// <summary>Connect only specific bridge types.</summary>
    public async Task ConnectBridgeAsync(BridgeType type, CancellationToken ct = default)
    {
        IBridge? bridge;
        lock (_lock)
        {
            bridge = _bridges.FirstOrDefault(b => b.Type == type);
        }
        if (bridge != null)
            await ConnectBridgeAsync(bridge, ct);
    }

    private async Task ConnectBridgeAsync(IBridge bridge, CancellationToken ct)
    {
        try
        {
            if (!bridge.IsAvailable)
            {
                System.Diagnostics.Debug.WriteLine($"[BridgeManager] {bridge.Name} is not available");
                return;
            }

            bool connected = await bridge.ConnectAsync(ct);
            System.Diagnostics.Debug.WriteLine(
                $"[BridgeManager] {bridge.Name}: {(connected ? "connected" : "failed to connect")}");

            if (connected)
                BridgeStateChanged?.Invoke(bridge, true);
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine(
                $"[BridgeManager] Error connecting {bridge.Name}: {ex.Message}");
        }
    }

    /// <summary>Disconnect all bridges.</summary>
    public void DisconnectAll()
    {
        _cts?.Cancel();

        lock (_lock)
        {
            foreach (var bridge in _bridges)
            {
                try
                {
                    if (bridge.IsConnected)
                    {
                        bridge.Disconnect();
                        BridgeStateChanged?.Invoke(bridge, false);
                    }
                }
                catch (Exception ex)
                {
                    System.Diagnostics.Debug.WriteLine(
                        $"[BridgeManager] Error disconnecting {bridge.Name}: {ex.Message}");
                }
            }
        }
    }

    /// <summary>Disconnect a specific bridge type.</summary>
    public void DisconnectBridge(BridgeType type)
    {
        lock (_lock)
        {
            var bridge = _bridges.FirstOrDefault(b => b.Type == type);
            if (bridge is { IsConnected: true })
            {
                bridge.Disconnect();
                BridgeStateChanged?.Invoke(bridge, false);
            }
        }
    }

    /// <summary>Get a bridge by type.</summary>
    public IBridge? GetBridge(BridgeType type)
    {
        lock (_lock)
        {
            return _bridges.FirstOrDefault(b => b.Type == type);
        }
    }

    /// <summary>
    /// Handle color data from a bridge. Only forward if it's from the highest-priority bridge.
    /// </summary>
    private void OnBridgeColorsReceived(object? sender, BridgeColorEventArgs e)
    {
        if (sender is not IBridge sourceBridge) return;

        lock (_lock)
        {
            // Only process colors from the highest-priority connected bridge
            var activeBridge = _bridges
                .Where(b => b.IsConnected)
                .OrderByDescending(b => b.Priority)
                .FirstOrDefault();

            if (activeBridge == null || activeBridge != sourceBridge) return;
        }

        // Forward the colors
        ColorsReceived?.Invoke(this, e);
    }

    /// <summary>Periodically check bridge availability and try to reconnect.</summary>
    private async Task AvailabilityCheckLoop(CancellationToken ct)
    {
        int backoffMs = 10000; // Start with 10 seconds

        while (!ct.IsCancellationRequested)
        {
            try
            {
                await Task.Delay(backoffMs, ct);

                List<IBridge> disconnected;
                lock (_lock)
                {
                    disconnected = _bridges
                        .Where(b => !b.IsConnected && b.IsAvailable)
                        .ToList();
                }

                if (disconnected.Count > 0)
                {
                    foreach (var bridge in disconnected)
                    {
                        await ConnectBridgeAsync(bridge, ct);
                    }
                    backoffMs = 10000; // Reset backoff on successful scan
                }
                else
                {
                    // Increase backoff up to 30 seconds
                    backoffMs = Math.Min(backoffMs + 5000, 30000);
                }
            }
            catch (OperationCanceledException) { break; }
            catch (Exception ex)
            {
                System.Diagnostics.Debug.WriteLine(
                    $"[BridgeManager] Availability check error: {ex.Message}");
                await Task.Delay(5000, ct);
            }
        }
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        DisconnectAll();

        lock (_lock)
        {
            foreach (var bridge in _bridges)
            {
                bridge.ColorsReceived -= OnBridgeColorsReceived;
                bridge.Dispose();
            }
            _bridges.Clear();
        }

        _cts?.Dispose();
    }
}
