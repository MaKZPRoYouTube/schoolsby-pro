namespace RedragonRGBSync.Bridges;

using System.Net.Http;
using System.Text;
using System.Text.Json;
using RedragonRGBSync.Core;

/// <summary>
/// SteelSeries GameSense SDK bridge.
/// Connects to the local GameSense HTTP API to receive RGB events from games.
/// </summary>
public sealed class GameSenseBridge : IBridge
{
    public string Name => "SteelSeries GameSense";
    public BridgeType Type => BridgeType.GameSense;
    public bool IsAvailable => CheckGameSenseAvailable();
    public bool IsConnected => _connected;
    public int Priority => 60;

    public event EventHandler<BridgeColorEventArgs>? ColorsReceived;

    private readonly HttpClient _httpClient = new() { Timeout = TimeSpan.FromSeconds(5) };
    private string? _baseUrl;
    private volatile bool _connected;
    private CancellationTokenSource? _cts;
    private Task? _heartbeatTask;
    private bool _disposed;

    private const string CorePropsPath = @"C:\ProgramData\SteelSeries\SteelSeries Engine 3\coreProps.json";
    private const string GameName = "REDRAGONRGBSYNC";
    private const string GameDisplayName = "Redragon RGB Sync";

    public async Task<bool> ConnectAsync(CancellationToken ct = default)
    {
        if (!IsAvailable) return false;

        try
        {
            // Read GameSense port from coreProps.json
            string corePropsJson = await File.ReadAllTextAsync(CorePropsPath, ct);
            var doc = JsonDocument.Parse(corePropsJson);

            if (!doc.RootElement.TryGetProperty("address", out var addressProp))
            {
                System.Diagnostics.Debug.WriteLine("[GameSense] No address in coreProps.json");
                return false;
            }

            _baseUrl = $"http://{addressProp.GetString()}";

            // Register as a GameSense game
            var registerPayload = new
            {
                game = GameName,
                game_display_name = GameDisplayName,
                developer = "RedragonRGBSync"
            };

            var response = await PostJson($"{_baseUrl}/game_metadata", registerPayload, ct);
            if (response == null || !response.IsSuccessStatusCode)
            {
                System.Diagnostics.Debug.WriteLine("[GameSense] Failed to register game");
                return false;
            }

            // Register color event handler
            await RegisterColorEvent(ct);

            _connected = true;
            _cts = CancellationTokenSource.CreateLinkedTokenSource(ct);

            // Start heartbeat (required every 15 seconds)
            _heartbeatTask = Task.Run(() => HeartbeatLoop(_cts.Token), _cts.Token);

            System.Diagnostics.Debug.WriteLine($"[GameSense] Connected to {_baseUrl}");
            return true;
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[GameSense] Connection error: {ex.Message}");
            return false;
        }
    }

    public void Disconnect()
    {
        _connected = false;
        _cts?.Cancel();

        if (_baseUrl != null)
        {
            try
            {
                var payload = new { game = GameName };
                var task = PostJson($"{_baseUrl}/remove_game", payload, CancellationToken.None);
                task?.Wait(2000);
            }
            catch { }
        }

        _baseUrl = null;
        System.Diagnostics.Debug.WriteLine("[GameSense] Disconnected.");
    }

    private async Task RegisterColorEvent(CancellationToken ct)
    {
        // Register a color event that handles keyboard illumination
        var bindPayload = new
        {
            game = GameName,
            @event = "COLOR",
            handlers = new[]
            {
                new
                {
                    @device_type = "rgb-per-key-zones",
                    zone = "all",
                    mode = "color",
                    color = new { gradient = new { zero = new { red = 0, green = 0, blue = 0 }, hundred = new { red = 255, green = 255, blue = 255 } } }
                }
            }
        };

        await PostJson($"{_baseUrl}/bind_game_event", bindPayload, ct);
    }

    private async Task HeartbeatLoop(CancellationToken ct)
    {
        while (!ct.IsCancellationRequested && _connected)
        {
            try
            {
                var payload = new { game = GameName };
                var response = await PostJson($"{_baseUrl}/game_heartbeat", payload, ct);

                if (response == null || !response.IsSuccessStatusCode)
                {
                    System.Diagnostics.Debug.WriteLine("[GameSense] Heartbeat failed, reconnecting...");
                    _connected = false;
                    break;
                }

                await Task.Delay(10000, ct); // Every 10 seconds
            }
            catch (OperationCanceledException) { break; }
            catch (Exception ex)
            {
                System.Diagnostics.Debug.WriteLine($"[GameSense] Heartbeat error: {ex.Message}");
                await Task.Delay(5000, ct);
            }
        }
    }

    /// <summary>Send a color event to GameSense (for outbound control).</summary>
    public async Task SendColorEvent(RGBColor color, int value, CancellationToken ct = default)
    {
        if (!_connected || _baseUrl == null) return;

        try
        {
            var payload = new
            {
                game = GameName,
                @event = "COLOR",
                data = new { value, frame = new { color = new { red = (int)color.R, green = (int)color.G, blue = (int)color.B } } }
            };

            await PostJson($"{_baseUrl}/game_event", payload, ct);
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[GameSense] SendColorEvent error: {ex.Message}");
        }
    }

    private async Task<HttpResponseMessage?> PostJson(string url, object payload, CancellationToken ct)
    {
        try
        {
            string json = JsonSerializer.Serialize(payload);
            var content = new StringContent(json, Encoding.UTF8, "application/json");
            return await _httpClient.PostAsync(url, content, ct);
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[GameSense] HTTP error: {ex.Message}");
            return null;
        }
    }

    private static bool CheckGameSenseAvailable()
    {
        try
        {
            // Check if SteelSeries Engine is installed
            if (!File.Exists(CorePropsPath)) return false;

            // Verify the file has valid content
            string json = File.ReadAllText(CorePropsPath);
            var doc = JsonDocument.Parse(json);
            return doc.RootElement.TryGetProperty("address", out _);
        }
        catch
        {
            return false;
        }
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        Disconnect();
        _httpClient.Dispose();
        _cts?.Dispose();
    }
}
