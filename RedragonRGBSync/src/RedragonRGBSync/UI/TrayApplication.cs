namespace RedragonRGBSync.UI;

using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;
using System.Windows.Forms;
using RedragonRGBSync.Bridges;
using RedragonRGBSync.Config;
using RedragonRGBSync.Core;
using RedragonRGBSync.Devices;
using RedragonRGBSync.Effects;

/// <summary>
/// Windows Forms application context managing the system tray NotifyIcon and context menus.
/// </summary>
public class TrayApplication : ApplicationContext
{
    private readonly SyncController _syncController;
    private readonly SettingsManager _settingsManager;
    private readonly SynchronizationContext? _uiContext;
    private readonly NotifyIcon _notifyIcon;
    private readonly ContextMenuStrip _contextMenu;

    private ToolStripMenuItem _devicesMenuItem = null!;
    private ToolStripMenuItem _effectsMenuItem = null!;
    private ToolStripMenuItem _brightnessMenuItem = null!;
    private ToolStripMenuItem _syncModeMenuItem = null!;
    private ToolStripMenuItem _bridgesMenuItem = null!;
    private ToolStripMenuItem _startWithWindowsMenuItem = null!;

    private SettingsForm? _settingsForm;
    private Icon? _dynamicIcon;
    private IntPtr _previousHIcon = IntPtr.Zero;

    [DllImport("user32.dll", CharSet = CharSet.Auto)]
    private static extern bool DestroyIcon(IntPtr handle);

    /// <summary>
    /// Initializes a new instance of <see cref="TrayApplication"/>.
    /// </summary>
    /// <param name="syncController">The sync controller instance.</param>
    /// <param name="settingsManager">The settings manager instance.</param>
    public TrayApplication(SyncController syncController, SettingsManager settingsManager)
    {
        _syncController = syncController ?? throw new ArgumentNullException(nameof(syncController));
        _settingsManager = settingsManager ?? throw new ArgumentNullException(nameof(settingsManager));
        _uiContext = SynchronizationContext.Current;

        _contextMenu = new ContextMenuStrip();
        BuildContextMenu();

        _notifyIcon = new NotifyIcon
        {
            Icon = SystemIcons.Application,
            ContextMenuStrip = _contextMenu,
            Visible = true,
            Text = TruncateTooltip($"RedragonRGBSync - {_syncController.StatusString}")
        };

        _notifyIcon.DoubleClick += (_, _) => OpenSettingsWindow();

        // Wire sync events
        _syncController.StatusChanged += OnStatusChanged;
        _syncController.NotificationRequested += OnNotificationRequested;
        _syncController.PrimaryColorChanged += OnPrimaryColorChanged;

        UpdateTooltip();
    }

    private void BuildContextMenu()
    {
        _contextMenu.Items.Clear();

        // 1. Device Status
        _devicesMenuItem = new ToolStripMenuItem("Device Status");
        _devicesMenuItem.DropDownOpening += (_, _) => PopulateDevicesSubmenu();
        _contextMenu.Items.Add(_devicesMenuItem);

        _contextMenu.Items.Add(new ToolStripSeparator());

        // 2. Effects submenu
        _effectsMenuItem = new ToolStripMenuItem("Effects");
        _effectsMenuItem.DropDownOpening += (_, _) => PopulateEffectsSubmenu();
        _contextMenu.Items.Add(_effectsMenuItem);

        // 3. Brightness submenu
        _brightnessMenuItem = new ToolStripMenuItem("Brightness");
        PopulateBrightnessSubmenu();
        _contextMenu.Items.Add(_brightnessMenuItem);

        // 4. Sync Mode submenu
        _syncModeMenuItem = new ToolStripMenuItem("Sync Mode");
        PopulateSyncModeSubmenu();
        _contextMenu.Items.Add(_syncModeMenuItem);

        _contextMenu.Items.Add(new ToolStripSeparator());

        // 5. Bridges submenu
        _bridgesMenuItem = new ToolStripMenuItem("Bridges");
        _bridgesMenuItem.DropDownOpening += (_, _) => PopulateBridgesSubmenu();
        _contextMenu.Items.Add(_bridgesMenuItem);

        _contextMenu.Items.Add(new ToolStripSeparator());

        // 6. Settings...
        var settingsItem = new ToolStripMenuItem("Settings...", null, (_, _) => OpenSettingsWindow())
        {
            Font = new Font(_contextMenu.Font, FontStyle.Bold)
        };
        _contextMenu.Items.Add(settingsItem);

        _contextMenu.Items.Add(new ToolStripSeparator());

        // 7. Start with Windows
        _startWithWindowsMenuItem = new ToolStripMenuItem("Start with Windows")
        {
            CheckOnClick = true,
            Checked = _settingsManager.Settings.AutoStart
        };
        _startWithWindowsMenuItem.Click += (_, _) =>
        {
            _settingsManager.Settings.AutoStart = _startWithWindowsMenuItem.Checked;
            _settingsManager.Save();
        };
        _contextMenu.Items.Add(_startWithWindowsMenuItem);

        _contextMenu.Items.Add(new ToolStripSeparator());

        // 8. Exit
        var exitItem = new ToolStripMenuItem("Exit", null, (_, _) => ExitApplication());
        _contextMenu.Items.Add(exitItem);

        _contextMenu.Opening += (_, _) =>
        {
            _startWithWindowsMenuItem.Checked = _settingsManager.Settings.AutoStart;
            UpdateBrightnessChecks();
            UpdateSyncModeChecks();
        };
    }

    private void PopulateDevicesSubmenu()
    {
        _devicesMenuItem.DropDownItems.Clear();
        var devices = _syncController.DeviceManager.ConnectedDevices;

        if (devices.Count == 0)
        {
            var emptyItem = new ToolStripMenuItem("No devices connected") { Enabled = false };
            _devicesMenuItem.DropDownItems.Add(emptyItem);
        }
        else
        {
            foreach (var dev in devices)
            {
                var text = $"{dev.Type}: {dev.Name} ({(dev.IsConnected ? "Connected" : "Offline")})";
                var item = new ToolStripMenuItem(text) { Enabled = false };
                _devicesMenuItem.DropDownItems.Add(item);
            }
        }

        _devicesMenuItem.DropDownItems.Add(new ToolStripSeparator());
        var rescanItem = new ToolStripMenuItem("Rescan Hardware", null, (_, _) =>
        {
            _syncController.RescanDevices();
            PopulateDevicesSubmenu();
        });
        _devicesMenuItem.DropDownItems.Add(rescanItem);
    }

    private void PopulateEffectsSubmenu()
    {
        _effectsMenuItem.DropDownItems.Clear();
        var currentEffect = _settingsManager.Settings.ActiveEffect;

        foreach (var effect in Enum.GetNames<EffectType>())
        {
            var item = new ToolStripMenuItem(effect)
            {
                Checked = string.Equals(currentEffect, effect, StringComparison.OrdinalIgnoreCase)
            };
            item.Click += (_, _) =>
            {
                _syncController.SetEffect(effect);
                UpdateTooltip();
            };
            _effectsMenuItem.DropDownItems.Add(item);
        }
    }

    private void PopulateBrightnessSubmenu()
    {
        _brightnessMenuItem.DropDownItems.Clear();
        var levels = new (string Label, byte Value)[]
        {
            ("25%", 64),
            ("50%", 128),
            ("75%", 191),
            ("100%", 255)
        };

        foreach (var (label, val) in levels)
        {
            var item = new ToolStripMenuItem(label)
            {
                Tag = val,
                Checked = Math.Abs(_settingsManager.Settings.Brightness - val) < 32
            };
            item.Click += (_, _) =>
            {
                _syncController.SetBrightness(val);
                UpdateBrightnessChecks();
            };
            _brightnessMenuItem.DropDownItems.Add(item);
        }
    }

    private void UpdateBrightnessChecks()
    {
        var current = _settingsManager.Settings.Brightness;
        foreach (ToolStripItem item in _brightnessMenuItem.DropDownItems)
        {
            if (item is ToolStripMenuItem mi && mi.Tag is byte val)
            {
                mi.Checked = Math.Abs(current - val) < 32;
            }
        }
    }

    private void PopulateSyncModeSubmenu()
    {
        _syncModeMenuItem.DropDownItems.Clear();
        var modes = new (string Label, SyncMode Mode)[]
        {
            ("Internal Effect", SyncMode.InternalEffect),
            ("Bridge Sync", SyncMode.BridgeSync),
            ("Hybrid (Blend)", SyncMode.Hybrid)
        };

        foreach (var (label, mode) in modes)
        {
            var item = new ToolStripMenuItem(label)
            {
                Tag = mode,
                Checked = _syncController.SyncMode == mode
            };
            item.Click += (_, _) =>
            {
                _syncController.SetSyncMode(mode);
                UpdateSyncModeChecks();
                UpdateTooltip();
            };
            _syncModeMenuItem.DropDownItems.Add(item);
        }
    }

    private void UpdateSyncModeChecks()
    {
        var current = _syncController.SyncMode;
        foreach (ToolStripItem item in _syncModeMenuItem.DropDownItems)
        {
            if (item is ToolStripMenuItem mi && mi.Tag is SyncMode mode)
            {
                mi.Checked = current == mode;
            }
        }
    }

    private void PopulateBridgesSubmenu()
    {
        _bridgesMenuItem.DropDownItems.Clear();
        var s = _settingsManager.Settings;

        AddBridgeToggleItem("OpenRGB SDK", s.EnableOpenRGB, BridgeType.OpenRGB, val => s.EnableOpenRGB = val);
        AddBridgeToggleItem("Razer Chroma SDK", s.EnableChroma, BridgeType.ChromaSDK, val => s.EnableChroma = val);
        AddBridgeToggleItem("Dynamic Lighting", s.EnableDynamicLighting, BridgeType.DynamicLighting, val => s.EnableDynamicLighting = val);
        AddBridgeToggleItem("Corsair iCUE SDK", s.EnableIcue, BridgeType.IcueSDK, val => s.EnableIcue = val);
        AddBridgeToggleItem("SteelSeries GameSense", s.EnableGameSense, BridgeType.GameSense, val => s.EnableGameSense = val);

        _bridgesMenuItem.DropDownItems.Add(new ToolStripSeparator());

        var reconnectItem = new ToolStripMenuItem("Reconnect All Bridges", null, async (_, _) =>
        {
            await _syncController.BridgeManager.ConnectAllAsync();
        });
        _bridgesMenuItem.DropDownItems.Add(reconnectItem);
    }

    private void AddBridgeToggleItem(string name, bool enabled, BridgeType bridgeType, Action<bool> updateSetting)
    {
        var bridge = _syncController.BridgeManager.Bridges.FirstOrDefault(b => b.Type == bridgeType);
        var status = bridge != null && bridge.IsConnected ? "Connected" : "Offline";

        var item = new ToolStripMenuItem($"{name} [{status}]")
        {
            Checked = enabled,
            CheckOnClick = true
        };
        item.Click += (_, _) =>
        {
            updateSetting(item.Checked);
            _settingsManager.Save();
        };
        _bridgesMenuItem.DropDownItems.Add(item);
    }

    /// <summary>
    /// Displays or brings to front the settings window.
    /// </summary>
    public void OpenSettingsWindow()
    {
        if (_settingsForm == null || _settingsForm.IsDisposed)
        {
            _settingsForm = new SettingsForm(_syncController);
            _settingsForm.FormClosed += (_, _) => _settingsForm = null;
            _settingsForm.Show();
        }
        else
        {
            if (_settingsForm.WindowState == FormWindowState.Minimized)
            {
                _settingsForm.WindowState = FormWindowState.Normal;
            }
            _settingsForm.BringToFront();
            _settingsForm.Activate();
        }
    }

    private void OnStatusChanged(object? sender, string status)
    {
        if (_uiContext != null && SynchronizationContext.Current != _uiContext)
        {
            _uiContext.Post(_ => UpdateTooltip(), null);
            return;
        }
        UpdateTooltip();
    }

    private void UpdateTooltip()
    {
        var devCount = _syncController.DeviceManager.ConnectedDevices.Count;
        var modeStr = _syncController.SyncMode switch
        {
            SyncMode.InternalEffect => _syncController.EffectEngine.CurrentEffect?.Name ?? _settingsManager.Settings.ActiveEffect,
            SyncMode.BridgeSync => _syncController.BridgeManager.ActiveBridge?.Name ?? "BridgeSync",
            SyncMode.Hybrid => "Hybrid",
            _ => "RGB Sync"
        };

        var text = $"RedragonRGBSync - {modeStr} - {devCount} dev";
        _notifyIcon.Text = TruncateTooltip(text);
    }

    private static string TruncateTooltip(string text)
    {
        // Windows NotifyIcon.Text max length is 63 chars (or 127 in newer Windows)
        return text.Length <= 63 ? text : text[..63];
    }

    private void OnNotificationRequested(object? sender, (string Title, string Message, bool IsError) e)
    {
        if (_uiContext != null && SynchronizationContext.Current != _uiContext)
        {
            _uiContext.Post(_ => OnNotificationRequested(sender, e), null);
            return;
        }
        _notifyIcon.ShowBalloonTip(
            3000,
            e.Title,
            e.Message,
            e.IsError ? ToolTipIcon.Error : ToolTipIcon.Info
        );
    }

    private void OnPrimaryColorChanged(object? sender, RGBColor color)
    {
        if (_uiContext != null && SynchronizationContext.Current != _uiContext)
        {
            _uiContext.Post(_ => OnPrimaryColorChanged(sender, color), null);
            return;
        }
        try
        {
            // Dynamically generate a colored tray icon
            using var bmp = new Bitmap(16, 16);
            using (var gfx = Graphics.FromImage(bmp))
            {
                gfx.SmoothingMode = SmoothingMode.AntiAlias;

                var c = Color.FromArgb(color.R, color.G, color.B);
                using var brush = new SolidBrush(c);
                gfx.FillEllipse(brush, 1, 1, 13, 13);

                using var pen = new Pen(Color.FromArgb(180, 255, 255, 255), 1.2f);
                gfx.DrawEllipse(pen, 1, 1, 13, 13);
            }

            var hIcon = bmp.GetHicon();
            var newIcon = Icon.FromHandle(hIcon);

            _notifyIcon.Icon = newIcon;

            // Dispose old icon and destroy old handle to avoid GDI leak
            if (_previousHIcon != IntPtr.Zero)
            {
                DestroyIcon(_previousHIcon);
            }
            _dynamicIcon?.Dispose();

            _dynamicIcon = newIcon;
            _previousHIcon = hIcon;
        }
        catch (Exception ex)
        {
            Debug.WriteLine($"[TrayApplication] Icon render error: {ex.Message}");
        }
    }

    private void ExitApplication()
    {
        _notifyIcon.Visible = false;
        _syncController.Stop();
        _syncController.Dispose();

        ExitThread();
        Application.Exit();
    }

    /// <inheritdoc/>
    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            _syncController.StatusChanged -= OnStatusChanged;
            _syncController.NotificationRequested -= OnNotificationRequested;
            _syncController.PrimaryColorChanged -= OnPrimaryColorChanged;

            _notifyIcon.Visible = false;
            _notifyIcon.Dispose();
            _contextMenu.Dispose();
            _settingsForm?.Dispose();
            _dynamicIcon?.Dispose();

            if (_previousHIcon != IntPtr.Zero)
            {
                DestroyIcon(_previousHIcon);
                _previousHIcon = IntPtr.Zero;
            }
        }
        base.Dispose(disposing);
    }
}
