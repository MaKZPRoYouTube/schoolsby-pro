namespace RedragonRGBSync.UI;

using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Globalization;
using System.Windows.Forms;
using RedragonRGBSync.Bridges;
using RedragonRGBSync.Config;
using RedragonRGBSync.Core;
using RedragonRGBSync.Devices;
using RedragonRGBSync.Effects;

/// <summary>
/// Settings configuration dialog for RedragonRGBSync.
/// </summary>
public class SettingsForm : Form
{
    private readonly SyncController _syncController;
    private readonly AppSettings _settings;

    // Controls
    private TabControl _tabControl = null!;
    private TabPage _tabDevices = null!;
    private TabPage _tabEffects = null!;
    private TabPage _tabBridges = null!;
    private TabPage _tabGeneral = null!;

    // Devices tab
    private ListView _lvDevices = null!;
    private Button _btnRescan = null!;
    private TextBox _txtKbVid = null!;
    private TextBox _txtKbPid = null!;
    private TextBox _txtMouseVid = null!;
    private TextBox _txtMousePid = null!;

    // Effects tab
    private ComboBox _cboEffects = null!;
    private Panel _pnlPreview = null!;
    private Panel _pnlParameters = null!;
    private System.Windows.Forms.Timer _previewTimer = null!;
    private double _previewTime;
    private readonly Dictionary<string, Control> _parameterControls = new();

    // Bridges tab
    private CheckBox _chkOpenRgb = null!;
    private CheckBox _chkChroma = null!;
    private CheckBox _chkDynamicLighting = null!;
    private CheckBox _chkIcue = null!;
    private CheckBox _chkGameSense = null!;
    private TextBox _txtOpenRgbHost = null!;
    private NumericUpDown _numOpenRgbPort = null!;
    private ListView _lvBridges = null!;
    private Button _btnReconnectBridges = null!;

    // General tab
    private TrackBar _trackBrightness = null!;
    private Label _lblBrightnessVal = null!;
    private NumericUpDown _numFps = null!;
    private ComboBox _cboSyncMode = null!;
    private CheckBox _chkAutoStart = null!;
    private CheckBox _chkMinimizeToTray = null!;
    private CheckBox _chkStartMinimized = null!;

    // Buttons
    private Button _btnOk = null!;
    private Button _btnCancel = null!;
    private Button _btnApply = null!;

    /// <summary>
    /// Initializes a new instance of <see cref="SettingsForm"/>.
    /// </summary>
    /// <param name="syncController">The active sync controller instance.</param>
    public SettingsForm(SyncController syncController)
    {
        _syncController = syncController ?? throw new ArgumentNullException(nameof(syncController));
        _settings = _syncController.SettingsManager.Settings;

        InitializeComponent();
        PopulateFromSettings();
        RefreshDevicesList();
        RefreshBridgesList();
    }

    private void InitializeComponent()
    {
        Text = "RedragonRGBSync Settings";
        ClientSize = new Size(650, 500);
        MinimumSize = new Size(650, 500);
        StartPosition = FormStartPosition.CenterScreen;
        Font = new Font("Segoe UI", 9F, FontStyle.Regular, GraphicsUnit.Point);
        BackColor = SystemColors.Window;
        ForeColor = SystemColors.WindowText;
        Icon = SystemIcons.Application;

        // Bottom action buttons panel
        var bottomPanel = new Panel
        {
            Dock = DockStyle.Bottom,
            Height = 48,
            BackColor = SystemColors.Control
        };

        _btnApply = new Button
        {
            Text = "Apply",
            Size = new Size(80, 28),
            Location = new Point(ClientSize.Width - 95, 10),
            Anchor = AnchorStyles.Bottom | AnchorStyles.Right,
            UseVisualStyleBackColor = true
        };
        _btnApply.Click += (_, _) => ApplySettings();

        _btnCancel = new Button
        {
            Text = "Cancel",
            Size = new Size(80, 28),
            Location = new Point(ClientSize.Width - 185, 10),
            Anchor = AnchorStyles.Bottom | AnchorStyles.Right,
            UseVisualStyleBackColor = true,
            DialogResult = DialogResult.Cancel
        };
        _btnCancel.Click += (_, _) => Close();

        _btnOk = new Button
        {
            Text = "OK",
            Size = new Size(80, 28),
            Location = new Point(ClientSize.Width - 275, 10),
            Anchor = AnchorStyles.Bottom | AnchorStyles.Right,
            UseVisualStyleBackColor = true
        };
        _btnOk.Click += (_, _) =>
        {
            ApplySettings();
            Close();
        };

        bottomPanel.Controls.AddRange(new Control[] { _btnOk, _btnCancel, _btnApply });

        // Tab Control
        _tabControl = new TabControl
        {
            Dock = DockStyle.Fill,
            Padding = new Point(12, 6)
        };

        CreateDevicesTab();
        CreateEffectsTab();
        CreateBridgesTab();
        CreateGeneralTab();

        _tabControl.TabPages.AddRange(new[] { _tabDevices, _tabEffects, _tabBridges, _tabGeneral });

        Controls.Add(_tabControl);
        Controls.Add(bottomPanel);

        AcceptButton = _btnOk;
        CancelButton = _btnCancel;

        // Preview timer
        _previewTimer = new System.Windows.Forms.Timer { Interval = 33 }; // ~30 FPS
        _previewTimer.Tick += (_, _) =>
        {
            if (_tabControl.SelectedTab == _tabEffects && _pnlPreview.Visible)
            {
                _previewTime += 0.033;
                _pnlPreview.Invalidate();
            }
        };
        _previewTimer.Start();
    }

    private void CreateDevicesTab()
    {
        _tabDevices = new TabPage("Devices");
        _tabDevices.Padding = new Padding(12);

        var lblHeader = new Label
        {
            Text = "Detected Redragon Hardware",
            Font = new Font("Segoe UI", 10F, FontStyle.Bold),
            AutoSize = true,
            Location = new Point(12, 12)
        };

        _lvDevices = new ListView
        {
            Location = new Point(12, 38),
            Size = new Size(600, 180),
            View = View.Details,
            FullRowSelect = true,
            GridLines = true
        };
        _lvDevices.Columns.Add("Device Name", 200);
        _lvDevices.Columns.Add("Type", 90);
        _lvDevices.Columns.Add("Status", 90);
        _lvDevices.Columns.Add("LED Count", 80);
        _lvDevices.Columns.Add("Device ID", 120);

        _btnRescan = new Button
        {
            Text = "Rescan Devices",
            Location = new Point(12, 226),
            Size = new Size(130, 28),
            UseVisualStyleBackColor = true
        };
        _btnRescan.Click += (_, _) =>
        {
            _syncController.RescanDevices();
            RefreshDevicesList();
        };

        var grpOverrides = new GroupBox
        {
            Text = "Hardware VID/PID Overrides (Hexadecimal)",
            Location = new Point(12, 264),
            Size = new Size(600, 130)
        };

        var lblKb = new Label { Text = "Keyboard:", Location = new Point(16, 28), AutoSize = true };
        var lblKbVid = new Label { Text = "VID:", Location = new Point(110, 28), AutoSize = true };
        _txtKbVid = new TextBox { Location = new Point(145, 25), Size = new Size(70, 23) };
        var lblKbPid = new Label { Text = "PID:", Location = new Point(230, 28), AutoSize = true };
        _txtKbPid = new TextBox { Location = new Point(265, 25), Size = new Size(70, 23) };

        var lblMouse = new Label { Text = "Mouse:", Location = new Point(16, 62), AutoSize = true };
        var lblMouseVid = new Label { Text = "VID:", Location = new Point(110, 62), AutoSize = true };
        _txtMouseVid = new TextBox { Location = new Point(145, 59), Size = new Size(70, 23) };
        var lblMousePid = new Label { Text = "PID:", Location = new Point(230, 62), AutoSize = true };
        _txtMousePid = new TextBox { Location = new Point(265, 59), Size = new Size(70, 23) };

        var lblHint = new Label
        {
            Text = "* Default Redragon VID is 0x258A. Changes apply after restarting hardware scan.",
            ForeColor = SystemColors.GrayText,
            Location = new Point(16, 96),
            AutoSize = true
        };

        grpOverrides.Controls.AddRange(new Control[]
        {
            lblKb, lblKbVid, _txtKbVid, lblKbPid, _txtKbPid,
            lblMouse, lblMouseVid, _txtMouseVid, lblMousePid, _txtMousePid,
            lblHint
        });

        _tabDevices.Controls.AddRange(new Control[] { lblHeader, _lvDevices, _btnRescan, grpOverrides });
    }

    private void CreateEffectsTab()
    {
        _tabEffects = new TabPage("Effects");
        _tabEffects.Padding = new Padding(12);

        var lblEffect = new Label
        {
            Text = "Active Lighting Effect:",
            Location = new Point(12, 14),
            AutoSize = true,
            Font = new Font("Segoe UI", 9.5F, FontStyle.Bold)
        };

        _cboEffects = new ComboBox
        {
            Location = new Point(170, 11),
            Size = new Size(200, 25),
            DropDownStyle = ComboBoxStyle.DropDownList
        };
        _cboEffects.SelectedIndexChanged += OnEffectSelectionChanged;

        // Populate effects from Enum
        foreach (var effect in Enum.GetNames<EffectType>())
        {
            _cboEffects.Items.Add(effect);
        }

        var lblPreview = new Label
        {
            Text = "Live Simulation Preview:",
            Location = new Point(12, 48),
            AutoSize = true
        };

        _pnlPreview = new Panel
        {
            Location = new Point(12, 70),
            Size = new Size(600, 60),
            BorderStyle = BorderStyle.FixedSingle,
            BackColor = Color.FromArgb(20, 20, 20)
        };
        _pnlPreview.Paint += DrawEffectPreview;

        var grpParams = new GroupBox
        {
            Text = "Effect Parameters",
            Location = new Point(12, 140),
            Size = new Size(600, 250)
        };

        _pnlParameters = new Panel
        {
            Dock = DockStyle.Fill,
            AutoScroll = true,
            Padding = new Padding(10)
        };
        grpParams.Controls.Add(_pnlParameters);

        _tabEffects.Controls.AddRange(new Control[] { lblEffect, _cboEffects, lblPreview, _pnlPreview, grpParams });
    }

    private void CreateBridgesTab()
    {
        _tabBridges = new TabPage("Bridges");
        _tabBridges.Padding = new Padding(12);

        var lblStatus = new Label
        {
            Text = "External RGB Bridges Status & Toggles",
            Font = new Font("Segoe UI", 10F, FontStyle.Bold),
            AutoSize = true,
            Location = new Point(12, 12)
        };

        _lvBridges = new ListView
        {
            Location = new Point(12, 38),
            Size = new Size(600, 130),
            View = View.Details,
            FullRowSelect = true,
            GridLines = true
        };
        _lvBridges.Columns.Add("Bridge Ecosystem", 200);
        _lvBridges.Columns.Add("Type", 120);
        _lvBridges.Columns.Add("Status", 120);
        _lvBridges.Columns.Add("Priority", 80);

        var grpIntegrations = new GroupBox
        {
            Text = "Enabled Bridges",
            Location = new Point(12, 178),
            Size = new Size(600, 100)
        };

        _chkOpenRgb = new CheckBox { Text = "OpenRGB SDK", Location = new Point(16, 26), AutoSize = true };
        _chkChroma = new CheckBox { Text = "Razer Chroma SDK", Location = new Point(160, 26), AutoSize = true };
        _chkDynamicLighting = new CheckBox { Text = "Windows Dynamic Lighting", Location = new Point(330, 26), AutoSize = true };
        _chkIcue = new CheckBox { Text = "Corsair iCUE SDK", Location = new Point(16, 60), AutoSize = true };
        _chkGameSense = new CheckBox { Text = "SteelSeries GameSense", Location = new Point(160, 60), AutoSize = true };

        grpIntegrations.Controls.AddRange(new Control[]
        {
            _chkOpenRgb, _chkChroma, _chkDynamicLighting, _chkIcue, _chkGameSense
        });

        var grpOpenRgb = new GroupBox
        {
            Text = "OpenRGB SDK Server Connection",
            Location = new Point(12, 288),
            Size = new Size(600, 70)
        };

        var lblHost = new Label { Text = "Host:", Location = new Point(16, 28), AutoSize = true };
        _txtOpenRgbHost = new TextBox { Location = new Point(60, 25), Size = new Size(130, 23) };
        var lblPort = new Label { Text = "Port:", Location = new Point(220, 28), AutoSize = true };
        _numOpenRgbPort = new NumericUpDown { Location = new Point(260, 25), Size = new Size(80, 23), Minimum = 1, Maximum = 65535 };

        grpOpenRgb.Controls.AddRange(new Control[] { lblHost, _txtOpenRgbHost, lblPort, _numOpenRgbPort });

        _btnReconnectBridges = new Button
        {
            Text = "Reconnect All Bridges",
            Location = new Point(12, 368),
            Size = new Size(160, 28),
            UseVisualStyleBackColor = true
        };
        _btnReconnectBridges.Click += async (_, _) =>
        {
            _btnReconnectBridges.Enabled = false;
            try
            {
                await _syncController.BridgeManager.ConnectAllAsync();
                RefreshBridgesList();
            }
            finally
            {
                _btnReconnectBridges.Enabled = true;
            }
        };

        var lblDynNote = new Label
        {
            Text = "Windows Dynamic Lighting reads your Windows 11 color/effect settings directly.",
            ForeColor = SystemColors.GrayText,
            Location = new Point(182, 374),
            Size = new Size(430, 20),
            AutoSize = false
        };

        _tabBridges.Controls.AddRange(new Control[]
        {
            lblStatus, _lvBridges, grpIntegrations, grpOpenRgb, _btnReconnectBridges, lblDynNote
        });
    }

    private void CreateGeneralTab()
    {
        _tabGeneral = new TabPage("General");
        _tabGeneral.Padding = new Padding(12);

        var grpLighting = new GroupBox
        {
            Text = "Lighting & Performance",
            Location = new Point(12, 12),
            Size = new Size(600, 170)
        };

        var lblSyncMode = new Label { Text = "Sync Mode:", Location = new Point(16, 30), AutoSize = true };
        _cboSyncMode = new ComboBox
        {
            Location = new Point(120, 27),
            Size = new Size(180, 23),
            DropDownStyle = ComboBoxStyle.DropDownList
        };
        foreach (var mode in Enum.GetNames<SyncMode>())
        {
            _cboSyncMode.Items.Add(mode);
        }

        var lblBrightness = new Label { Text = "Brightness:", Location = new Point(16, 70), AutoSize = true };
        _trackBrightness = new TrackBar
        {
            Location = new Point(115, 65),
            Size = new Size(300, 45),
            Minimum = 0,
            Maximum = 255,
            TickFrequency = 25
        };
        _lblBrightnessVal = new Label { Location = new Point(425, 70), Size = new Size(120, 23), AutoSize = true };
        _trackBrightness.ValueChanged += (_, _) => UpdateBrightnessLabel();

        var lblFps = new Label { Text = "Effect FPS:", Location = new Point(16, 120), AutoSize = true };
        _numFps = new NumericUpDown
        {
            Location = new Point(120, 118),
            Size = new Size(80, 23),
            Minimum = 10,
            Maximum = 144
        };

        grpLighting.Controls.AddRange(new Control[]
        {
            lblSyncMode, _cboSyncMode,
            lblBrightness, _trackBrightness, _lblBrightnessVal,
            lblFps, _numFps
        });

        var grpApp = new GroupBox
        {
            Text = "Application Behavior",
            Location = new Point(12, 194),
            Size = new Size(600, 150)
        };

        _chkAutoStart = new CheckBox
        {
            Text = "Start automatically with Windows (minimized to system tray)",
            Location = new Point(16, 30),
            AutoSize = true
        };

        _chkMinimizeToTray = new CheckBox
        {
            Text = "Minimize to notification area instead of closing",
            Location = new Point(16, 65),
            AutoSize = true
        };

        _chkStartMinimized = new CheckBox
        {
            Text = "Start minimized when launched manually",
            Location = new Point(16, 100),
            AutoSize = true
        };

        grpApp.Controls.AddRange(new Control[] { _chkAutoStart, _chkMinimizeToTray, _chkStartMinimized });

        _tabGeneral.Controls.AddRange(new Control[] { grpLighting, grpApp });
    }

    private void PopulateFromSettings()
    {
        // Devices
        _txtKbVid.Text = $"0x{_settings.KeyboardVid:X4}";
        _txtKbPid.Text = $"0x{_settings.KeyboardPid:X4}";
        _txtMouseVid.Text = $"0x{_settings.MouseVid:X4}";
        _txtMousePid.Text = $"0x{_settings.MousePid:X4}";

        // Effects
        var effectIdx = _cboEffects.Items.IndexOf(_settings.ActiveEffect);
        _cboEffects.SelectedIndex = effectIdx >= 0 ? effectIdx : 0;

        // Bridges
        _chkOpenRgb.Checked = _settings.EnableOpenRGB;
        _chkChroma.Checked = _settings.EnableChroma;
        _chkDynamicLighting.Checked = _settings.EnableDynamicLighting;
        _chkIcue.Checked = _settings.EnableIcue;
        _chkGameSense.Checked = _settings.EnableGameSense;
        _txtOpenRgbHost.Text = _settings.OpenRGBHost;
        _numOpenRgbPort.Value = Math.Clamp(_settings.OpenRGBPort, 1, 65535);

        // General
        _cboSyncMode.SelectedItem = _settings.SyncMode.ToString();
        _trackBrightness.Value = Math.Clamp((int)_settings.Brightness, 0, 255);
        UpdateBrightnessLabel();
        _numFps.Value = Math.Clamp(_settings.EffectFps, 10, 144);
        _chkAutoStart.Checked = _settings.AutoStart;
        _chkMinimizeToTray.Checked = _settings.MinimizeToTray;
        _chkStartMinimized.Checked = _settings.StartMinimized;
    }

    private void ApplySettings()
    {
        try
        {
            // Parse VID / PID
            if (TryParseHexUShort(_txtKbVid.Text, out var kbVid)) _settings.KeyboardVid = kbVid;
            if (TryParseHexUShort(_txtKbPid.Text, out var kbPid)) _settings.KeyboardPid = kbPid;
            if (TryParseHexUShort(_txtMouseVid.Text, out var mouseVid)) _settings.MouseVid = mouseVid;
            if (TryParseHexUShort(_txtMousePid.Text, out var mousePid)) _settings.MousePid = mousePid;

            // Effect
            if (_cboEffects.SelectedItem is string effectName)
            {
                _settings.ActiveEffect = effectName;
                _syncController.SetEffect(effectName);
            }

            // Bridges
            _settings.EnableOpenRGB = _chkOpenRgb.Checked;
            _settings.EnableChroma = _chkChroma.Checked;
            _settings.EnableDynamicLighting = _chkDynamicLighting.Checked;
            _settings.EnableIcue = _chkIcue.Checked;
            _settings.EnableGameSense = _chkGameSense.Checked;
            _settings.OpenRGBHost = _txtOpenRgbHost.Text.Trim();
            _settings.OpenRGBPort = (int)_numOpenRgbPort.Value;

            // General
            if (Enum.TryParse<SyncMode>(_cboSyncMode.SelectedItem?.ToString(), out var mode))
            {
                _settings.SyncMode = mode;
                _syncController.SetSyncMode(mode);
            }

            _settings.Brightness = (byte)_trackBrightness.Value;
            _syncController.SetBrightness(_settings.Brightness);

            _settings.EffectFps = (int)_numFps.Value;
            _settings.AutoStart = _chkAutoStart.Checked;
            _settings.MinimizeToTray = _chkMinimizeToTray.Checked;
            _settings.StartMinimized = _chkStartMinimized.Checked;

            // Save effect parameter changes
            SaveSelectedEffectParameters();

            _syncController.SettingsManager.Save();
        }
        catch (Exception ex)
        {
            MessageBox.Show(
                $"Failed to save settings: {ex.Message}",
                "Settings Error",
                MessageBoxButtons.OK,
                MessageBoxIcon.Error);
        }
    }

    private void RefreshDevicesList()
    {
        _lvDevices.Items.Clear();
        foreach (var device in _syncController.DeviceManager.ConnectedDevices)
        {
            var item = new ListViewItem(device.Name);
            item.SubItems.Add(device.Type.ToString());
            item.SubItems.Add(device.IsConnected ? "Connected" : "Disconnected");
            item.SubItems.Add(device.LedCount.ToString());
            item.SubItems.Add(device.DeviceId);
            _lvDevices.Items.Add(item);
        }

        if (_syncController.DeviceManager.ConnectedDevices.Count == 0)
        {
            var item = new ListViewItem("No Redragon devices detected.");
            item.SubItems.AddRange(new[] { "-", "-", "-", "-" });
            _lvDevices.Items.Add(item);
        }
    }

    private void RefreshBridgesList()
    {
        _lvBridges.Items.Clear();
        foreach (var bridge in _syncController.BridgeManager.Bridges)
        {
            var item = new ListViewItem(bridge.Name);
            item.SubItems.Add(bridge.Type.ToString());
            item.SubItems.Add(bridge.IsConnected ? "Connected" : (bridge.IsAvailable ? "Available" : "Offline"));
            item.SubItems.Add(bridge.Priority.ToString());
            _lvBridges.Items.Add(item);
        }

        if (_syncController.BridgeManager.Bridges.Count == 0)
        {
            var item = new ListViewItem("No bridges registered.");
            item.SubItems.AddRange(new[] { "-", "-", "-" });
            _lvBridges.Items.Add(item);
        }
    }

    private void OnEffectSelectionChanged(object? sender, EventArgs e)
    {
        _parameterControls.Clear();
        _pnlParameters.Controls.Clear();

        if (_cboEffects.SelectedItem is not string effectName) return;

        var effect = _syncController.EffectEngine.AvailableEffects
            .FirstOrDefault(ef => ef.Name.Equals(effectName, StringComparison.OrdinalIgnoreCase) ||
                                  ef.Type.ToString().Equals(effectName, StringComparison.OrdinalIgnoreCase));

        if (effect == null || effect.Parameters == null || effect.Parameters.Count == 0)
        {
            var lblNone = new Label
            {
                Text = "No customizable parameters for this effect.",
                ForeColor = SystemColors.GrayText,
                AutoSize = true,
                Location = new Point(10, 15)
            };
            _pnlParameters.Controls.Add(lblNone);
            return;
        }

        int yPos = 10;
        foreach (var (paramKey, paramDef) in effect.Parameters)
        {
            var lbl = new Label
            {
                Text = $"{paramDef.DisplayName}:",
                Location = new Point(10, yPos + 3),
                Size = new Size(140, 20),
                AutoSize = false
            };
            _pnlParameters.Controls.Add(lbl);

            object currentVal = paramDef.DefaultValue;
            if (effect.CurrentValues.TryGetValue(paramKey, out var val))
            {
                currentVal = val;
            }

            if (paramDef.ValueType == typeof(int) || paramDef.ValueType == typeof(double) || paramDef.ValueType == typeof(float))
            {
                var min = Convert.ToDecimal(paramDef.MinValue ?? 0);
                var max = Convert.ToDecimal(paramDef.MaxValue ?? 100);
                var num = new NumericUpDown
                {
                    Location = new Point(160, yPos),
                    Size = new Size(90, 23),
                    Minimum = min,
                    Maximum = max,
                    DecimalPlaces = (paramDef.ValueType == typeof(int)) ? 0 : 2,
                    Value = Math.Clamp(Convert.ToDecimal(currentVal), min, max)
                };
                _pnlParameters.Controls.Add(num);
                _parameterControls[paramKey] = num;
            }
            else if (paramDef.ValueType == typeof(bool))
            {
                var chk = new CheckBox
                {
                    Location = new Point(160, yPos),
                    Size = new Size(120, 23),
                    Checked = Convert.ToBoolean(currentVal)
                };
                _pnlParameters.Controls.Add(chk);
                _parameterControls[paramKey] = chk;
            }
            else if (paramDef.ValueType == typeof(RGBColor))
            {
                var rgb = currentVal is RGBColor cVal ? cVal : RGBColor.White;
                var btnColor = new Button
                {
                    Location = new Point(160, yPos),
                    Size = new Size(140, 24),
                    FlatStyle = FlatStyle.Flat,
                    BackColor = Color.FromArgb(rgb.R, rgb.G, rgb.B),
                    ForeColor = (rgb.R * 0.299 + rgb.G * 0.587 + rgb.B * 0.114) > 140 ? Color.Black : Color.White,
                    Text = $"#{rgb.R:X2}{rgb.G:X2}{rgb.B:X2}",
                    Tag = rgb
                };
                btnColor.Click += (_, _) =>
                {
                    var cur = btnColor.Tag is RGBColor tc ? tc : RGBColor.White;
                    using var dlg = new ColorDialog { Color = Color.FromArgb(cur.R, cur.G, cur.B), FullOpen = true };
                    if (dlg.ShowDialog(this) == DialogResult.OK)
                    {
                        var picked = new RGBColor(dlg.Color.R, dlg.Color.G, dlg.Color.B);
                        btnColor.Tag = picked;
                        btnColor.BackColor = dlg.Color;
                        btnColor.ForeColor = (picked.R * 0.299 + picked.G * 0.587 + picked.B * 0.114) > 140 ? Color.Black : Color.White;
                        btnColor.Text = $"#{picked.R:X2}{picked.G:X2}{picked.B:X2}";
                    }
                };
                _pnlParameters.Controls.Add(btnColor);
                _parameterControls[paramKey] = btnColor;
            }
            else
            {
                var txt = new TextBox
                {
                    Location = new Point(160, yPos),
                    Size = new Size(180, 23),
                    Text = currentVal?.ToString() ?? string.Empty
                };
                _pnlParameters.Controls.Add(txt);
                _parameterControls[paramKey] = txt;
            }

            yPos += 34;
        }
    }

    private void SaveSelectedEffectParameters()
    {
        if (_cboEffects.SelectedItem is not string effectName) return;

        var effect = _syncController.EffectEngine.AvailableEffects
            .FirstOrDefault(ef => ef.Name.Equals(effectName, StringComparison.OrdinalIgnoreCase) ||
                                  ef.Type.ToString().Equals(effectName, StringComparison.OrdinalIgnoreCase));

        if (effect == null) return;

        foreach (var (key, ctrl) in _parameterControls)
        {
            if (ctrl is NumericUpDown num)
            {
                if (effect.Parameters.TryGetValue(key, out var paramDef))
                {
                    if (paramDef.ValueType == typeof(int))
                        effect.CurrentValues[key] = (int)num.Value;
                    else if (paramDef.ValueType == typeof(float))
                        effect.CurrentValues[key] = (float)num.Value;
                    else
                        effect.CurrentValues[key] = (double)num.Value;
                }
            }
            else if (ctrl is CheckBox chk)
            {
                effect.CurrentValues[key] = chk.Checked;
            }
            else if (ctrl is Button btnColor && btnColor.Tag is RGBColor pickedRgb)
            {
                effect.CurrentValues[key] = pickedRgb;
            }
            else if (ctrl is TextBox txt)
            {
                effect.CurrentValues[key] = txt.Text;
            }
        }
    }

    private void DrawEffectPreview(object? sender, PaintEventArgs e)
    {
        var g = e.Graphics;
        g.SmoothingMode = SmoothingMode.AntiAlias;

        const int blockCount = 20;
        float blockWidth = (float)_pnlPreview.ClientSize.Width / blockCount;
        float height = _pnlPreview.ClientSize.Height;
        double brightnessScale = _trackBrightness.Value / 255.0;

        RGBColor[]? previewColors = null;
        if (_cboEffects.SelectedItem is string effectName)
        {
            var effect = _syncController.EffectEngine.AvailableEffects
                .FirstOrDefault(ef => ef.Name.Equals(effectName, StringComparison.OrdinalIgnoreCase) ||
                                      ef.Type.ToString().Equals(effectName, StringComparison.OrdinalIgnoreCase));
            if (effect != null)
            {
                try
                {
                    previewColors = effect.Update(0.033, blockCount);
                }
                catch { }
            }
        }

        for (int i = 0; i < blockCount; i++)
        {
            Color color;
            if (previewColors != null && i < previewColors.Length)
            {
                var c = previewColors[i].WithBrightness(brightnessScale);
                color = Color.FromArgb(c.R, c.G, c.B);
            }
            else
            {
                double hue = (_previewTime * 90.0 + (i * 360.0 / blockCount)) % 360.0;
                color = ColorFromHsv(hue, 1.0, brightnessScale);
            }

            using var brush = new SolidBrush(color);
            var rect = new RectangleF(i * blockWidth + 2, 4, blockWidth - 4, height - 8);
            g.FillRectangle(brush, rect);

            using var borderPen = new Pen(Color.FromArgb(50, 255, 255, 255), 1f);
            g.DrawRectangle(borderPen, rect.X, rect.Y, rect.Width, rect.Height);
        }
    }

    private static Color ColorFromHsv(double hue, double saturation, double value)
    {
        int hi = Convert.ToInt32(Math.Floor(hue / 60)) % 6;
        double f = hue / 60 - Math.Floor(hue / 60);

        value *= 255;
        int v = Convert.ToInt32(value);
        int p = Convert.ToInt32(value * (1 - saturation));
        int q = Convert.ToInt32(value * (1 - f * saturation));
        int t = Convert.ToInt32(value * (1 - (1 - f) * saturation));

        return hi switch
        {
            0 => Color.FromArgb(255, v, t, p),
            1 => Color.FromArgb(255, q, v, p),
            2 => Color.FromArgb(255, p, v, t),
            3 => Color.FromArgb(255, p, q, v),
            4 => Color.FromArgb(255, t, p, v),
            _ => Color.FromArgb(255, v, p, q)
        };
    }

    private void UpdateBrightnessLabel()
    {
        var val = _trackBrightness.Value;
        var pct = (int)Math.Round((double)val / 255.0 * 100.0);
        _lblBrightnessVal.Text = $"{pct}% ({val}/255)";
    }

    private static bool TryParseHexUShort(string text, out ushort result)
    {
        var clean = text.Trim().Replace("0x", "", StringComparison.OrdinalIgnoreCase);
        return ushort.TryParse(clean, NumberStyles.HexNumber, CultureInfo.InvariantCulture, out result);
    }

    /// <inheritdoc/>
    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            _previewTimer?.Stop();
            _previewTimer?.Dispose();
        }
        base.Dispose(disposing);
    }
}
