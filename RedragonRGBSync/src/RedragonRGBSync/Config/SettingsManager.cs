namespace RedragonRGBSync.Config;

using System.Diagnostics;
using System.IO;
using System.Text.Json;
using System.Text.Json.Serialization;
using Microsoft.Win32;

/// <summary>
/// Manages loading, saving, and persisting application configuration.
/// Stored in %APPDATA%\RedragonRGBSync\settings.json.
/// </summary>
public class SettingsManager
{
    private const string AppName = "RedragonRGBSync";
    private const string SettingsFileName = "settings.json";
    private const string RunRegistryKey = @"Software\Microsoft\Windows\CurrentVersion\Run";

    private readonly object _lock = new();
    private readonly JsonSerializerOptions _jsonOptions;

    /// <summary>
    /// Gets the path to the settings file.
    /// </summary>
    public string SettingsFilePath { get; }

    /// <summary>
    /// Gets the current application settings.
    /// </summary>
    public AppSettings Settings { get; private set; }

    /// <summary>
    /// Occurs when application settings are updated or saved.
    /// </summary>
    public event EventHandler<AppSettings>? SettingsChanged;

    /// <summary>
    /// Initializes a new instance of <see cref="SettingsManager"/>.
    /// </summary>
    /// <param name="customPath">Optional custom path to settings file for testing.</param>
    public SettingsManager(string? customPath = null)
    {
        _jsonOptions = new JsonSerializerOptions
        {
            WriteIndented = true,
            PropertyNameCaseInsensitive = true,
            Converters = { new JsonStringEnumConverter() }
        };

        if (!string.IsNullOrWhiteSpace(customPath))
        {
            SettingsFilePath = customPath;
        }
        else
        {
            var appData = Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData);
            var appFolder = Path.Combine(appData, AppName);
            SettingsFilePath = Path.Combine(appFolder, SettingsFileName);
        }

        Settings = new AppSettings();
        Load();
    }

    /// <summary>
    /// Loads settings from disk. If the file does not exist or is invalid, default settings are created and saved.
    /// </summary>
    public void Load()
    {
        lock (_lock)
        {
            try
            {
                if (File.Exists(SettingsFilePath))
                {
                    var json = File.ReadAllText(SettingsFilePath);
                    var loaded = JsonSerializer.Deserialize<AppSettings>(json, _jsonOptions);
                    if (loaded != null)
                    {
                        Settings = loaded;
                        Debug.WriteLine($"[SettingsManager] Loaded settings from: {SettingsFilePath}");
                        return;
                    }
                }
            }
            catch (Exception ex)
            {
                Debug.WriteLine($"[SettingsManager] Error loading settings: {ex.Message}. Falling back to defaults.");
            }

            // Defaults fallback
            Settings = new AppSettings();
            Save();
        }
    }

    /// <summary>
    /// Saves the current configuration to disk and updates Windows startup registry if needed.
    /// </summary>
    public void Save()
    {
        lock (_lock)
        {
            try
            {
                var directory = Path.GetDirectoryName(SettingsFilePath);
                if (!string.IsNullOrEmpty(directory) && !Directory.Exists(directory))
                {
                    Directory.CreateDirectory(directory);
                }

                var json = JsonSerializer.Serialize(Settings, _jsonOptions);
                File.WriteAllText(SettingsFilePath, json);
                Debug.WriteLine($"[SettingsManager] Settings saved successfully to: {SettingsFilePath}");

                UpdateAutoStartRegistry(Settings.AutoStart);

                SettingsChanged?.Invoke(this, Settings);
            }
            catch (Exception ex)
            {
                Debug.WriteLine($"[SettingsManager] Failed to save settings: {ex.Message}");
            }
        }
    }

    /// <summary>
    /// Resets all settings to their default values and saves them to disk.
    /// </summary>
    public void ResetToDefaults()
    {
        lock (_lock)
        {
            Settings = new AppSettings();
            Save();
        }
    }

    /// <summary>
    /// Updates the Windows Run registry key according to the auto-start setting.
    /// </summary>
    /// <param name="enable">Whether to enable auto-start.</param>
    public static void UpdateAutoStartRegistry(bool enable)
    {
        try
        {
            using var key = Registry.CurrentUser.OpenSubKey(RunRegistryKey, writable: true);
            if (key == null) return;

            if (enable)
            {
                var exePath = Environment.ProcessPath;
                if (!string.IsNullOrEmpty(exePath))
                {
                    key.SetValue(AppName, $"\"{exePath}\" --minimized");
                }
            }
            else
            {
                if (key.GetValue(AppName) != null)
                {
                    key.DeleteValue(AppName, false);
                }
            }
        }
        catch (Exception ex)
        {
            Debug.WriteLine($"[SettingsManager] Failed to update AutoStart registry: {ex.Message}");
        }
    }
}
