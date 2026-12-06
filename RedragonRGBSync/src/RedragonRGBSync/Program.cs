using System.Diagnostics;
using System.Runtime.InteropServices;
using RedragonRGBSync.Config;
using RedragonRGBSync.UI;

namespace RedragonRGBSync;

/// <summary>
/// Entry point for the RedragonRGBSync application.
/// Manages single-instance enforcement, global error handling,
/// and application lifecycle.
/// </summary>
internal static class Program
{
    private const string MutexName = "Global\\RedragonRGBSync_SingleInstance";
    private static Mutex? _mutex;
    private static SyncController? _syncController;
    private static TrayApplication? _trayApp;

    [DllImport("kernel32.dll")]
    private static extern bool AllocConsole();

    [DllImport("kernel32.dll")]
    private static extern bool AttachConsole(int dwProcessId);

    [STAThread]
    static void Main(string[] args)
    {
        // Parse command-line arguments
        bool showConsole = args.Contains("--console") || args.Contains("-c");
        bool resetSettings = args.Contains("--reset");
        bool startMinimized = args.Contains("--minimized") || args.Contains("-m");

        // Enable console for debugging if requested
        if (showConsole)
        {
            if (!AttachConsole(-1)) // ATTACH_PARENT_PROCESS
                AllocConsole();
            Console.WriteLine("RedragonRGBSync — Debug Console");
            Console.WriteLine("================================");
        }

        // Single instance check
        _mutex = new Mutex(true, MutexName, out bool createdNew);
        if (!createdNew)
        {
            if (showConsole)
                Console.WriteLine("Another instance is already running. Exiting.");
            return;
        }

        // Global exception handlers
        Application.SetUnhandledExceptionMode(UnhandledExceptionMode.CatchException);
        Application.ThreadException += OnThreadException;
        AppDomain.CurrentDomain.UnhandledException += OnUnhandledException;
        TaskScheduler.UnobservedTaskException += OnUnobservedTaskException;

        // High DPI support
        Application.SetHighDpiMode(HighDpiMode.PerMonitorV2);
        Application.EnableVisualStyles();
        Application.SetCompatibleTextRenderingDefault(false);

        try
        {
            // Initialize settings
            var settingsManager = new SettingsManager();
            if (resetSettings)
            {
                settingsManager.ResetToDefaults();
                Debug.WriteLine("[Program] Settings reset to defaults.");
            }
            settingsManager.Load();

            Debug.WriteLine("[Program] Settings loaded.");
            Debug.WriteLine($"[Program] Sync mode: {settingsManager.Settings.SyncMode}");
            Debug.WriteLine($"[Program] Active effect: {settingsManager.Settings.ActiveEffect}");

            // Create the main sync controller
            _syncController = new SyncController(settingsManager);

            // Create tray application (manages system tray icon and menus)
            _trayApp = new TrayApplication(_syncController, settingsManager);

            // Start synchronization
            _syncController.Start();
            Debug.WriteLine("[Program] Sync controller started.");

            if (!startMinimized)
            {
                _trayApp.OpenSettingsWindow();
            }

            if (showConsole)
            {
                Console.WriteLine("Sync controller started.");
                Console.WriteLine($"Sync mode: {settingsManager.Settings.SyncMode}");
                Console.WriteLine($"Effect: {settingsManager.Settings.ActiveEffect}");
                Console.WriteLine("Press Ctrl+C to exit, or close the tray icon.");
                Console.CancelKeyPress += (_, e) =>
                {
                    e.Cancel = true;
                    Application.Exit();
                };
            }

            // Run the Windows Forms message loop
            Application.Run();
        }
        catch (Exception ex)
        {
            HandleFatalError(ex);
        }
        finally
        {
            Shutdown();
        }
    }

    /// <summary>Graceful shutdown of all components.</summary>
    private static void Shutdown()
    {
        Debug.WriteLine("[Program] Shutting down...");

        try
        {
            _trayApp?.Dispose();
            _syncController?.Dispose();
        }
        catch (Exception ex)
        {
            Debug.WriteLine($"[Program] Shutdown error: {ex.Message}");
        }
        finally
        {
            _mutex?.ReleaseMutex();
            _mutex?.Dispose();
        }

        Debug.WriteLine("[Program] Shutdown complete.");
    }

    private static void OnThreadException(object sender, ThreadExceptionEventArgs e)
    {
        Debug.WriteLine($"[Program] Thread exception: {e.Exception}");
        LogError(e.Exception);
    }

    private static void OnUnhandledException(object sender, UnhandledExceptionEventArgs e)
    {
        if (e.ExceptionObject is Exception ex)
        {
            Debug.WriteLine($"[Program] Unhandled exception: {ex}");
            LogError(ex);

            if (e.IsTerminating)
                HandleFatalError(ex);
        }
    }

    private static void OnUnobservedTaskException(object? sender, UnobservedTaskExceptionEventArgs e)
    {
        Debug.WriteLine($"[Program] Unobserved task exception: {e.Exception}");
        LogError(e.Exception);
        e.SetObserved(); // Prevent process termination
    }

    private static void HandleFatalError(Exception ex)
    {
        string message = $"RedragonRGBSync encountered a fatal error:\n\n{ex.Message}\n\n" +
                         $"Stack trace:\n{ex.StackTrace}";

        Debug.WriteLine($"[Program] FATAL: {ex}");
        LogError(ex);

        try
        {
            MessageBox.Show(message, "RedragonRGBSync — Fatal Error",
                MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
        catch { }
    }

    /// <summary>Write error to a log file in %APPDATA%.</summary>
    private static void LogError(Exception ex)
    {
        try
        {
            string logDir = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData),
                "RedragonRGBSync");
            Directory.CreateDirectory(logDir);

            string logFile = Path.Combine(logDir, "error.log");
            string entry = $"[{DateTime.Now:yyyy-MM-dd HH:mm:ss}] {ex}\n---\n";

            File.AppendAllText(logFile, entry);

            // Keep log file under 1MB
            var fi = new FileInfo(logFile);
            if (fi.Length > 1_048_576)
            {
                string content = File.ReadAllText(logFile);
                File.WriteAllText(logFile, content[^524_288..]); // Keep last 512KB
            }
        }
        catch { }
    }
}
