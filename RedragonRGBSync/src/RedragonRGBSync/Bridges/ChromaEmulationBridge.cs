namespace RedragonRGBSync.Bridges;

using System.Net.Http;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
using RedragonRGBSync.Core;

/// <summary>
/// Razer Chroma SDK emulation bridge.
/// Connects to Chroma SDK REST API, registers as a Chroma App,
/// and receives keyboard/mouse color data from games that support Razer Chroma.
/// </summary>
public sealed class ChromaEmulationBridge : IBridge
{
    public string Name => "Razer Chroma SDK";
    public BridgeType Type => BridgeType.ChromaSDK;
    public bool IsAvailable => CheckChromaAvailable();
    public bool IsConnected => _connected;
    public int Priority => 100; // Highest priority — games take precedence

    public event EventHandler<BridgeColorEventArgs>? ColorsReceived;

    private readonly HttpClient _httpClient = new() { Timeout = TimeSpan.FromSeconds(5) };
    private string? _sessionUri;
    private volatile bool _connected;
    private CancellationTokenSource? _cts;
    private Task? _pollTask;
    private Task? _heartbeatTask;
    private bool _disposed;

    // Chroma keyboard grid: 6 rows × 22 columns
    private const int ChromaRows = 6;
    private const int ChromaCols = 22;
    private const int TargetKeyboardLeds = 87;
    private const int TargetMouseLeds = 3;

    // Chroma REST API endpoints
    private const string ChromaInitUrl = "https://chromasdk.io:54236/razer/chromasdk";
    private const string ChromaLocalUrl = "http://localhost:54236/razer/chromasdk";

    public async Task<bool> ConnectAsync(CancellationToken ct = default)
    {
        try
        {
            // Try to register as a Chroma App
            var initPayload = new
            {
                title = "RedragonRGBSync",
                description = "Redragon RGB Synchronization Bridge",
                author = new { name = "RedragonRGBSync", contact = "github.com/RedragonRGBSync" },
                device_supported = new[] { "keyboard", "mouse", "mousepad", "headset", "keypad", "chromalink" },
                category = "application"
            };

            string json = JsonSerializer.Serialize(initPayload);
            var content = new StringContent(json, Encoding.UTF8, "application/json");

            HttpResponseMessage? response = null;

            // Try HTTPS first, then HTTP (local)
            foreach (var url in new[] { ChromaInitUrl, ChromaLocalUrl })
            {
                try
                {
                    response = await _httpClient.PostAsync(url, content, ct);
                    if (response.IsSuccessStatusCode) break;
                }
                catch { continue; }
            }

            if (response == null || !response.IsSuccessStatusCode)
            {
                System.Diagnostics.Debug.WriteLine("[Chroma] Failed to connect to Chroma SDK");
                return false;
            }

            var responseJson = await response.Content.ReadAsStringAsync(ct);
            var doc = JsonDocument.Parse(responseJson);

            if (doc.RootElement.TryGetProperty("uri", out var uriElement))
            {
                _sessionUri = uriElement.GetString();
            }

            if (string.IsNullOrEmpty(_sessionUri))
            {
                System.Diagnostics.Debug.WriteLine("[Chroma] No session URI received");
                return false;
            }

            _connected = true;
            _cts = CancellationTokenSource.CreateLinkedTokenSource(ct);

            // Start heartbeat (required every 1-10 seconds)
            _heartbeatTask = Task.Run(() => HeartbeatLoop(_cts.Token), _cts.Token);

            // Start polling for effects
            _pollTask = Task.Run(() => PollEffectsLoop(_cts.Token), _cts.Token);

            System.Diagnostics.Debug.WriteLine($"[Chroma] Connected. Session: {_sessionUri}");
            return true;
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[Chroma] Connection error: {ex.Message}");
            return false;
        }
    }

    public void Disconnect()
    {
        _connected = false;
        _cts?.Cancel();

        if (_sessionUri != null)
        {
            try
            {
                // Uninitialize Chroma session
                _httpClient.DeleteAsync(_sessionUri).Wait(2000);
            }
            catch { }
        }

        _sessionUri = null;
        System.Diagnostics.Debug.WriteLine("[Chroma] Disconnected.");
    }

    private async Task HeartbeatLoop(CancellationToken ct)
    {
        while (!ct.IsCancellationRequested && _connected)
        {
            try
            {
                if (_sessionUri != null)
                {
                    var content = new StringContent("{}", Encoding.UTF8, "application/json");
                    await _httpClient.PutAsync($"{_sessionUri}/heartbeat", content, ct);
                }
                await Task.Delay(5000, ct);
            }
            catch (OperationCanceledException) { break; }
            catch (Exception ex)
            {
                System.Diagnostics.Debug.WriteLine($"[Chroma] Heartbeat error: {ex.Message}");
                await Task.Delay(2000, ct);
            }
        }
    }

    private async Task PollEffectsLoop(CancellationToken ct)
    {
        while (!ct.IsCancellationRequested && _connected)
        {
            try
            {
                await PollKeyboardEffect(ct);
                await PollMouseEffect(ct);
                await Task.Delay(33, ct); // ~30 FPS polling
            }
            catch (OperationCanceledException) { break; }
            catch (Exception ex)
            {
                System.Diagnostics.Debug.WriteLine($"[Chroma] Poll error: {ex.Message}");
                await Task.Delay(1000, ct);
            }
        }
    }

    private async Task PollKeyboardEffect(CancellationToken ct)
    {
        if (_sessionUri == null) return;

        try
        {
            var response = await _httpClient.GetAsync($"{_sessionUri}/keyboard", ct);
            if (!response.IsSuccessStatusCode) return;

            var json = await response.Content.ReadAsStringAsync(ct);
            var doc = JsonDocument.Parse(json);

            if (!doc.RootElement.TryGetProperty("effect", out var effectProp)) return;

            string effectType = effectProp.GetString() ?? "";
            RGBColor[]? keyboardColors = null;

            switch (effectType)
            {
                case "CHROMA_STATIC":
                    keyboardColors = ParseStaticEffect(doc.RootElement, TargetKeyboardLeds);
                    break;

                case "CHROMA_CUSTOM":
                case "CHROMA_CUSTOM2":
                case "CHROMA_CUSTOM_KEY":
                    keyboardColors = ParseCustomKeyboardEffect(doc.RootElement);
                    break;

                case "CHROMA_NONE":
                    keyboardColors = new RGBColor[TargetKeyboardLeds];
                    break;
            }

            if (keyboardColors != null)
            {
                ColorsReceived?.Invoke(this, new BridgeColorEventArgs
                {
                    KeyboardColors = keyboardColors,
                    SourceApplication = "Razer Chroma"
                });
            }
        }
        catch { }
    }

    private async Task PollMouseEffect(CancellationToken ct)
    {
        if (_sessionUri == null) return;

        try
        {
            var response = await _httpClient.GetAsync($"{_sessionUri}/mouse", ct);
            if (!response.IsSuccessStatusCode) return;

            var json = await response.Content.ReadAsStringAsync(ct);
            var doc = JsonDocument.Parse(json);

            if (!doc.RootElement.TryGetProperty("effect", out var effectProp)) return;

            string effectType = effectProp.GetString() ?? "";
            RGBColor[]? mouseColors = null;

            switch (effectType)
            {
                case "CHROMA_STATIC":
                    mouseColors = ParseStaticEffect(doc.RootElement, TargetMouseLeds);
                    break;

                case "CHROMA_CUSTOM2":
                    mouseColors = ParseCustomMouseEffect(doc.RootElement);
                    break;

                case "CHROMA_NONE":
                    mouseColors = new RGBColor[TargetMouseLeds];
                    break;
            }

            if (mouseColors != null)
            {
                ColorsReceived?.Invoke(this, new BridgeColorEventArgs
                {
                    MouseColors = mouseColors,
                    SourceApplication = "Razer Chroma"
                });
            }
        }
        catch { }
    }

    /// <summary>Parse a CHROMA_STATIC effect — single color for all LEDs.</summary>
    private static RGBColor[] ParseStaticEffect(JsonElement root, int ledCount)
    {
        var colors = new RGBColor[ledCount];

        if (root.TryGetProperty("param", out var param) &&
            param.TryGetProperty("color", out var colorVal))
        {
            // Chroma colors are BGR format in a uint32
            uint bgr = colorVal.GetUInt32();
            var color = ChromaBgrToRgb(bgr);
            Array.Fill(colors, color);
        }

        return colors;
    }

    /// <summary>Parse a CHROMA_CUSTOM keyboard effect — 6×22 color grid.</summary>
    private RGBColor[] ParseCustomKeyboardEffect(JsonElement root)
    {
        var allColors = new RGBColor[ChromaRows * ChromaCols];

        if (root.TryGetProperty("param", out var param))
        {
            int idx = 0;
            foreach (var row in param.EnumerateArray())
            {
                foreach (var cell in row.EnumerateArray())
                {
                    if (idx < allColors.Length)
                    {
                        allColors[idx] = ChromaBgrToRgb(cell.GetUInt32());
                        idx++;
                    }
                }
            }
        }

        // Map 6×22 Chroma grid to our 87-key layout
        return MapChromaGridToKeyboard(allColors);
    }

    /// <summary>Parse a CHROMA_CUSTOM2 mouse effect — 9×7 grid for mouse LEDs.</summary>
    private static RGBColor[] ParseCustomMouseEffect(JsonElement root)
    {
        var mouseColors = new RGBColor[TargetMouseLeds];

        if (root.TryGetProperty("param", out var param))
        {
            var allMouseColors = new List<RGBColor>();
            foreach (var row in param.EnumerateArray())
            {
                foreach (var cell in row.EnumerateArray())
                {
                    uint bgr = cell.GetUInt32();
                    if (bgr != 0) // Skip black/unset
                        allMouseColors.Add(ChromaBgrToRgb(bgr));
                }
            }

            // Map Chroma mouse zones to our 3 zones
            if (allMouseColors.Count > 0)
            {
                mouseColors[0] = allMouseColors[0]; // Logo
                mouseColors[1] = allMouseColors.Count > 1 ? allMouseColors[1] : allMouseColors[0]; // Scroll
                mouseColors[2] = allMouseColors.Count > 2 ? allMouseColors[2] : allMouseColors[0]; // Side
            }
        }

        return mouseColors;
    }

    /// <summary>Convert Chroma BGR uint32 to RGBColor.</summary>
    private static RGBColor ChromaBgrToRgb(uint bgr)
    {
        byte b = (byte)((bgr >> 16) & 0xFF);
        byte g = (byte)((bgr >> 8) & 0xFF);
        byte r = (byte)(bgr & 0xFF);
        return new RGBColor(r, g, b);
    }

    /// <summary>Map 6×22 Chroma keyboard grid to 87-key TKL layout.</summary>
    private static RGBColor[] MapChromaGridToKeyboard(RGBColor[] chromaGrid)
    {
        var result = new RGBColor[TargetKeyboardLeds];

        // Simple linear mapping: map 132 Chroma cells to 87 keys
        for (int i = 0; i < TargetKeyboardLeds; i++)
        {
            int chromaIdx = (int)((double)i / TargetKeyboardLeds * chromaGrid.Length);
            chromaIdx = Math.Clamp(chromaIdx, 0, chromaGrid.Length - 1);
            result[i] = chromaGrid[chromaIdx];
        }

        return result;
    }

    private static bool CheckChromaAvailable()
    {
        try
        {
            // Check if Razer Synapse / Chroma SDK is installed
            var key = Microsoft.Win32.Registry.LocalMachine.OpenSubKey(
                @"SOFTWARE\Razer\Synapse3");
            if (key != null) { key.Close(); return true; }

            // Also check for Chroma SDK
            key = Microsoft.Win32.Registry.LocalMachine.OpenSubKey(
                @"SOFTWARE\Razer Chroma SDK");
            if (key != null) { key.Close(); return true; }

            // Try connecting to the REST API
            using var client = new HttpClient { Timeout = TimeSpan.FromSeconds(2) };
            var task = client.GetAsync(ChromaLocalUrl);
            task.Wait(2000);
            return task.IsCompletedSuccessfully;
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
