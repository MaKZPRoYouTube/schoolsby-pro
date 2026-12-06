namespace RedragonRGBSync.Bridges;

using System.Runtime.InteropServices;
using RedragonRGBSync.Core;

/// <summary>
/// Corsair iCUE SDK bridge.
/// Uses P/Invoke to dynamically load the iCUE SDK DLL if Corsair iCUE is installed.
/// Monitors color changes from iCUE-connected devices and applications.
/// </summary>
public sealed class IcueBridge : IBridge
{
    public string Name => "Corsair iCUE";
    public BridgeType Type => BridgeType.IcueSDK;
    public bool IsAvailable => CheckIcueAvailable();
    public bool IsConnected => _connected;
    public int Priority => 40;

    public event EventHandler<BridgeColorEventArgs>? ColorsReceived;

    private volatile bool _connected;
    private CancellationTokenSource? _cts;
    private Task? _pollTask;
    private bool _disposed;
    private IntPtr _dllHandle = IntPtr.Zero;
    private bool _sdkLoaded;

    // iCUE SDK function delegates
    private delegate bool CorsairConnectDelegate();
    private delegate int CorsairGetDeviceCountDelegate();
    private delegate bool CorsairSetLedsColorsBufferByDeviceIndexDelegate(int index, int count, IntPtr colors);
    private delegate bool CorsairSetLedsColorsFlushBufferDelegate();

    private CorsairConnectDelegate? _corsairConnect;
    private CorsairGetDeviceCountDelegate? _corsairGetDeviceCount;

    // iCUE installation paths to check
    private static readonly string[] IcuePaths =
    {
        @"C:\Program Files\Corsair\CORSAIR iCUE 5 Software\iCUESDK.x64_2019.dll",
        @"C:\Program Files\Corsair\CORSAIR iCUE 4 Software\iCUESDK.x64_2019.dll",
        @"C:\Program Files (x86)\Corsair\CORSAIR iCUE 4 Software\iCUESDK.x64_2019.dll",
    };

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern IntPtr LoadLibrary(string lpFileName);

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern IntPtr GetProcAddress(IntPtr hModule, string lpProcName);

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern bool FreeLibrary(IntPtr hModule);

    public async Task<bool> ConnectAsync(CancellationToken ct = default)
    {
        if (!IsAvailable) return false;

        try
        {
            if (!LoadSdk())
            {
                System.Diagnostics.Debug.WriteLine("[iCUE] Failed to load SDK DLL");
                return false;
            }

            // Connect to iCUE
            if (_corsairConnect != null && !_corsairConnect())
            {
                System.Diagnostics.Debug.WriteLine("[iCUE] CorsairConnect failed");
                return false;
            }

            _connected = true;
            _cts = CancellationTokenSource.CreateLinkedTokenSource(ct);

            // Start polling for LED state changes
            _pollTask = Task.Run(() => PollLoop(_cts.Token), _cts.Token);

            System.Diagnostics.Debug.WriteLine("[iCUE] Connected successfully.");
            return await Task.FromResult(true);
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[iCUE] Connection error: {ex.Message}");
            return false;
        }
    }

    public void Disconnect()
    {
        _connected = false;
        _cts?.Cancel();
        UnloadSdk();
        System.Diagnostics.Debug.WriteLine("[iCUE] Disconnected.");
    }

    private bool LoadSdk()
    {
        if (_sdkLoaded) return true;

        foreach (var path in IcuePaths)
        {
            if (!File.Exists(path)) continue;

            try
            {
                _dllHandle = LoadLibrary(path);
                if (_dllHandle == IntPtr.Zero) continue;

                // Load function pointers
                var connectPtr = GetProcAddress(_dllHandle, "CorsairConnect");
                var getCountPtr = GetProcAddress(_dllHandle, "CorsairGetDeviceCount");

                if (connectPtr != IntPtr.Zero)
                    _corsairConnect = Marshal.GetDelegateForFunctionPointer<CorsairConnectDelegate>(connectPtr);
                if (getCountPtr != IntPtr.Zero)
                    _corsairGetDeviceCount = Marshal.GetDelegateForFunctionPointer<CorsairGetDeviceCountDelegate>(getCountPtr);

                _sdkLoaded = true;
                System.Diagnostics.Debug.WriteLine($"[iCUE] Loaded SDK from: {path}");
                return true;
            }
            catch (Exception ex)
            {
                System.Diagnostics.Debug.WriteLine($"[iCUE] Failed to load {path}: {ex.Message}");
                if (_dllHandle != IntPtr.Zero)
                {
                    FreeLibrary(_dllHandle);
                    _dllHandle = IntPtr.Zero;
                }
            }
        }

        return false;
    }

    private void UnloadSdk()
    {
        if (_dllHandle != IntPtr.Zero)
        {
            FreeLibrary(_dllHandle);
            _dllHandle = IntPtr.Zero;
        }
        _sdkLoaded = false;
        _corsairConnect = null;
        _corsairGetDeviceCount = null;
    }

    private async Task PollLoop(CancellationToken ct)
    {
        while (!ct.IsCancellationRequested && _connected)
        {
            try
            {
                // Poll iCUE device count to verify connection is alive
                int deviceCount = _corsairGetDeviceCount?.Invoke() ?? 0;

                if (deviceCount <= 0)
                {
                    // iCUE may have disconnected
                    await Task.Delay(5000, ct);
                    continue;
                }

                // Note: Full iCUE LED reading requires CORSAIR_SESSION_CONTROL
                // which is only available in exclusive mode. For non-exclusive mode,
                // we monitor iCUE via its SDK callbacks (not implemented in this simplified version).
                // In production, you'd use CorsairSubscribeForEvents with a callback.

                await Task.Delay(100, ct);
            }
            catch (OperationCanceledException) { break; }
            catch (Exception ex)
            {
                System.Diagnostics.Debug.WriteLine($"[iCUE] Poll error: {ex.Message}");
                await Task.Delay(2000, ct);
            }
        }
    }

    private static bool CheckIcueAvailable()
    {
        try
        {
            // Check if any iCUE SDK DLL exists
            foreach (var path in IcuePaths)
            {
                if (File.Exists(path)) return true;
            }

            // Check registry for iCUE installation
            using var key = Microsoft.Win32.Registry.LocalMachine.OpenSubKey(
                @"SOFTWARE\Corsair\CORSAIR iCUE 5 Software");
            if (key != null) return true;

            using var key4 = Microsoft.Win32.Registry.LocalMachine.OpenSubKey(
                @"SOFTWARE\Corsair\Corsair Utility Engine");
            return key4 != null;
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
        _cts?.Dispose();
    }
}
