namespace RedragonRGBSync.Effects;

using RedragonRGBSync.Core;

/// <summary>
/// Manages all lighting effects and provides continuous updates.
/// Runs a background thread at configurable FPS.
/// </summary>
public sealed class EffectEngine : IDisposable
{
    private readonly List<IEffect> _effects = new();
    private readonly object _lock = new();
    private IEffect? _currentEffect;
    private Thread? _updateThread;
    private volatile bool _running;
    private int _fps = 60;
    private int _keyboardLedCount = 87;
    private int _mouseLedCount = 3;
    private bool _disposed;

    /// <summary>All registered effects.</summary>
    public IReadOnlyList<IEffect> AvailableEffects
    {
        get { lock (_lock) return _effects.ToList(); }
    }

    /// <summary>Currently active effect.</summary>
    public IEffect? CurrentEffect
    {
        get { lock (_lock) return _currentEffect; }
    }

    /// <summary>Target frames per second for effect updates.</summary>
    public int Fps
    {
        get => _fps;
        set => _fps = Math.Clamp(value, 1, 144);
    }

    /// <summary>Keyboard LED count (default 87 for TKL).</summary>
    public int KeyboardLedCount
    {
        get => _keyboardLedCount;
        set => _keyboardLedCount = Math.Max(1, value);
    }

    /// <summary>Mouse LED count (default 3 zones).</summary>
    public int MouseLedCount
    {
        get => _mouseLedCount;
        set => _mouseLedCount = Math.Max(1, value);
    }

    /// <summary>Fired when effect produces new colors.</summary>
    public event Action<RGBColor[], RGBColor[]>? ColorsUpdated;

    public EffectEngine()
    {
        RegisterBuiltInEffects();
    }

    /// <summary>Register all built-in effects.</summary>
    private void RegisterBuiltInEffects()
    {
        RegisterEffect(new StaticEffect());
        RegisterEffect(new BreathingEffect());
        RegisterEffect(new ColorCycleEffect());
        RegisterEffect(new RainbowWaveEffect());
        RegisterEffect(new ReactiveEffect());
        RegisterEffect(new RippleEffect());
        RegisterEffect(new StarlightEffect());
        RegisterEffect(new FireEffect());
        RegisterEffect(new RainEffect());
        RegisterEffect(new GradientWaveEffect());
        RegisterEffect(new SnakeEffect());
        RegisterEffect(new MarqueeEffect());
        RegisterEffect(new AudioVisualizeEffect());
        RegisterEffect(new ScreenAmbientEffect());
    }

    /// <summary>Register a custom effect.</summary>
    public void RegisterEffect(IEffect effect)
    {
        lock (_lock)
        {
            _effects.Add(effect);
        }
    }

    /// <summary>Set the active effect by type.</summary>
    public bool SetEffect(EffectType type)
    {
        lock (_lock)
        {
            var effect = _effects.FirstOrDefault(e => e.Type == type);
            if (effect == null) return false;
            SetEffectInternal(effect);
            return true;
        }
    }

    /// <summary>Set the active effect by name or enum type name.</summary>
    public bool SetEffect(string effectName)
    {
        lock (_lock)
        {
            var effect = _effects.FirstOrDefault(e =>
                e.Name.Equals(effectName, StringComparison.OrdinalIgnoreCase) ||
                e.Type.ToString().Equals(effectName, StringComparison.OrdinalIgnoreCase));
            if (effect == null) return false;
            SetEffectInternal(effect);
            return true;
        }
    }

    private void SetEffectInternal(IEffect effect)
    {
        _currentEffect?.Reset();
        _currentEffect = effect;
        _currentEffect.Initialize(_keyboardLedCount);
        System.Diagnostics.Debug.WriteLine($"[EffectEngine] Active effect: {effect.Name}");
    }

    /// <summary>Set a parameter on the current effect.</summary>
    public void SetEffectParameter(string paramName, object value)
    {
        lock (_lock)
        {
            if (_currentEffect?.CurrentValues != null)
            {
                _currentEffect.CurrentValues[paramName] = value;
            }
        }
    }

    /// <summary>Forward key events to the current effect.</summary>
    public void OnKeyEvent(int keyIndex, bool pressed)
    {
        lock (_lock)
        {
            _currentEffect?.OnKeyEvent(keyIndex, pressed);
        }
    }

    /// <summary>Start the effect update loop.</summary>
    public void Start()
    {
        if (_running) return;
        _running = true;

        // If no effect is set, default to RainbowWave
        lock (_lock)
        {
            if (_currentEffect == null)
            {
                SetEffect(EffectType.RainbowWave);
            }
        }

        _updateThread = new Thread(UpdateLoop)
        {
            IsBackground = true,
            Name = "EffectEngine_UpdateLoop",
            Priority = ThreadPriority.AboveNormal
        };
        _updateThread.Start();

        System.Diagnostics.Debug.WriteLine("[EffectEngine] Started.");
    }

    /// <summary>Stop the effect update loop.</summary>
    public void Stop()
    {
        _running = false;
        _updateThread?.Join(2000);
        _updateThread = null;
        System.Diagnostics.Debug.WriteLine("[EffectEngine] Stopped.");
    }

    private void UpdateLoop()
    {
        var stopwatch = System.Diagnostics.Stopwatch.StartNew();
        double lastTime = 0;

        while (_running)
        {
            double currentTime = stopwatch.Elapsed.TotalSeconds;
            double deltaTime = currentTime - lastTime;
            lastTime = currentTime;

            try
            {
                RGBColor[] keyboardColors;
                RGBColor[] mouseColors;

                lock (_lock)
                {
                    if (_currentEffect == null)
                    {
                        Thread.Sleep(16);
                        continue;
                    }

                    // Update keyboard colors
                    keyboardColors = _currentEffect.Update(deltaTime, _keyboardLedCount);

                    // Generate mouse colors from the effect or derive from keyboard
                    mouseColors = DeriveMouseColors(keyboardColors);
                }

                // Fire update event
                ColorsUpdated?.Invoke(keyboardColors, mouseColors);
            }
            catch (Exception ex)
            {
                System.Diagnostics.Debug.WriteLine($"[EffectEngine] Update error: {ex.Message}");
            }

            // Frame limiter
            double targetFrameTime = 1.0 / _fps;
            double elapsed = stopwatch.Elapsed.TotalSeconds - currentTime;
            int sleepMs = (int)((targetFrameTime - elapsed) * 1000);
            if (sleepMs > 0)
                Thread.Sleep(sleepMs);
        }
    }

    /// <summary>
    /// Derive mouse LED colors from keyboard colors.
    /// Logo = average of all keys, ScrollWheel = average of top row, SideStrip = average of bottom row.
    /// </summary>
    private RGBColor[] DeriveMouseColors(RGBColor[] keyboardColors)
    {
        var mouseColors = new RGBColor[_mouseLedCount];
        if (keyboardColors.Length == 0) return mouseColors;

        // Zone 0 (Logo): average of all keyboard LEDs
        mouseColors[0] = AverageColors(keyboardColors, 0, keyboardColors.Length);

        if (_mouseLedCount > 1)
        {
            // Zone 1 (Scroll wheel): average of first third
            int third = keyboardColors.Length / 3;
            mouseColors[1] = AverageColors(keyboardColors, 0, third);
        }

        if (_mouseLedCount > 2)
        {
            // Zone 2 (Side strip): average of last third
            int third = keyboardColors.Length / 3;
            mouseColors[2] = AverageColors(keyboardColors, keyboardColors.Length - third, third);
        }

        return mouseColors;
    }

    private static RGBColor AverageColors(RGBColor[] colors, int start, int count)
    {
        if (count <= 0) return RGBColor.Black;

        int r = 0, g = 0, b = 0;
        int end = Math.Min(start + count, colors.Length);
        int actual = 0;

        for (int i = start; i < end; i++)
        {
            r += colors[i].R;
            g += colors[i].G;
            b += colors[i].B;
            actual++;
        }

        if (actual == 0) return RGBColor.Black;

        return new RGBColor(
            (byte)(r / actual),
            (byte)(g / actual),
            (byte)(b / actual));
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        Stop();

        lock (_lock)
        {
            foreach (var effect in _effects)
            {
                if (effect is IDisposable disposable)
                    disposable.Dispose();
            }
            _effects.Clear();
        }
    }
}
