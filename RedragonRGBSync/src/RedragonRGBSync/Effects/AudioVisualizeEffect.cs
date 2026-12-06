namespace RedragonRGBSync.Effects;

using System.Runtime.InteropServices;
using RedragonRGBSync.Core;

/// <summary>
/// Audio visualization effect — reacts to system audio output.
/// Uses NAudio WasapiLoopbackCapture to capture system audio.
/// Supports bar, wave, and pulse visualization modes.
/// </summary>
public sealed class AudioVisualizeEffect : BaseEffect, IDisposable
{
    public override string Name => "AudioVisualize";
    public override string Description => "Визуализация системного звука на клавиатуре";
    public override EffectType Type => EffectType.AudioVisualize;

    private float _currentVolume;
    private float _peakVolume;
    private float[] _fftBuffer = Array.Empty<float>();
    private float[] _smoothedBands = Array.Empty<float>();
    private object? _capture;
    private bool _audioAvailable;
    private bool _disposed;

    public AudioVisualizeEffect()
    {
        RegisterParameter(new EffectParameter("Color1", "Цвет низких частот", typeof(RGBColor), RGBColor.Blue));
        RegisterParameter(new EffectParameter("Color2", "Цвет высоких частот", typeof(RGBColor), RGBColor.Red));
        RegisterParameter(new EffectParameter("Sensitivity", "Чувствительность", typeof(double), 2.0, 0.1, 10.0));
        RegisterParameter(new EffectParameter("Mode", "Режим (bar/wave/pulse)", typeof(string), "bar"));
        RegisterParameter(new EffectParameter("Smoothing", "Сглаживание", typeof(double), 0.3, 0.0, 0.95));
    }

    public override void Initialize(int ledCount)
    {
        base.Initialize(ledCount);
        _smoothedBands = new float[ledCount];
        _fftBuffer = new float[1024];
        _currentVolume = 0;
        _peakVolume = 0.01f;

        try
        {
            StartAudioCapture();
            _audioAvailable = true;
        }
        catch (Exception ex)
        {
            System.Diagnostics.Debug.WriteLine($"[AudioVisualize] Audio capture unavailable: {ex.Message}");
            _audioAvailable = false;
        }
    }

    private void StartAudioCapture()
    {
        // Use reflection to load NAudio types to avoid hard dependency failure
        try
        {
            var naudioAsm = System.Reflection.Assembly.Load("NAudio");
            if (naudioAsm == null) return;

            var wasapiType = naudioAsm.GetType("NAudio.Wave.WasapiLoopbackCapture");
            if (wasapiType == null) return;

            _capture = Activator.CreateInstance(wasapiType);
            if (_capture == null) return;

            // Subscribe to DataAvailable event
            var dataAvailableEvent = wasapiType.GetEvent("DataAvailable");
            if (dataAvailableEvent != null)
            {
                var handler = CreateDataHandler(naudioAsm);
                if (handler != null)
                    dataAvailableEvent.AddEventHandler(_capture, handler);
            }

            // Start recording
            var startMethod = wasapiType.GetMethod("StartRecording");
            startMethod?.Invoke(_capture, null);
        }
        catch
        {
            _audioAvailable = false;
        }
    }

    private Delegate? CreateDataHandler(System.Reflection.Assembly naudioAsm)
    {
        try
        {
            var argsType = naudioAsm.GetType("NAudio.Wave.WaveInEventArgs");
            if (argsType == null) return null;

            var handlerType = typeof(EventHandler<>).MakeGenericType(argsType);

            // Create a handler that processes audio data
            var method = GetType().GetMethod(nameof(OnDataAvailable),
                System.Reflection.BindingFlags.NonPublic | System.Reflection.BindingFlags.Instance);

            return method != null ? Delegate.CreateDelegate(handlerType, this, method) : null;
        }
        catch
        {
            return null;
        }
    }

    // This method is called via reflection from NAudio's DataAvailable event
    // ReSharper disable once UnusedMember.Local
    private void OnDataAvailable(object? sender, EventArgs e)
    {
        try
        {
            var bufferProp = e.GetType().GetProperty("Buffer");
            var bytesProp = e.GetType().GetProperty("BytesRecorded");

            if (bufferProp?.GetValue(e) is not byte[] buffer) return;
            if (bytesProp?.GetValue(e) is not int bytesRecorded) return;

            int samples = bytesRecorded / 4; // 32-bit float
            if (samples <= 0) return;

            float maxSample = 0;
            float sumSquared = 0;

            int fftSize = Math.Min(samples, _fftBuffer.Length);
            for (int i = 0; i < fftSize; i++)
            {
                float sample = BitConverter.ToSingle(buffer, i * 4);
                _fftBuffer[i] = sample;
                float abs = Math.Abs(sample);
                if (abs > maxSample) maxSample = abs;
                sumSquared += sample * sample;
            }

            _currentVolume = (float)Math.Sqrt(sumSquared / fftSize); // RMS
            _peakVolume = Math.Max(_peakVolume * 0.999f, _currentVolume);

            // Simple frequency band decomposition via averaging segments
            int bands = _smoothedBands.Length;
            if (bands > 0)
            {
                var smoothing = (float)GetParam<double>("Smoothing");
                for (int b = 0; b < bands; b++)
                {
                    // Logarithmic frequency distribution
                    int startIdx = (int)(fftSize * Math.Pow((double)b / bands, 2));
                    int endIdx = (int)(fftSize * Math.Pow((double)(b + 1) / bands, 2));
                    endIdx = Math.Max(endIdx, startIdx + 1);
                    endIdx = Math.Min(endIdx, fftSize);

                    float bandValue = 0;
                    for (int i = startIdx; i < endIdx; i++)
                        bandValue += Math.Abs(_fftBuffer[i]);
                    bandValue /= (endIdx - startIdx);

                    _smoothedBands[b] = _smoothedBands[b] * smoothing + bandValue * (1 - smoothing);
                }
            }
        }
        catch
        {
            // Silently ignore audio processing errors
        }
    }

    public override RGBColor[] Update(double deltaTime, int ledCount)
    {
        var colors = new RGBColor[ledCount];
        _elapsed += deltaTime;

        var color1 = GetParam<RGBColor>("Color1");
        var color2 = GetParam<RGBColor>("Color2");
        var sensitivity = GetParam<double>("Sensitivity");
        var mode = GetParam<string>("Mode");

        if (!_audioAvailable)
        {
            // Fallback: simulated audio visualization
            return GenerateSimulatedAudio(ledCount, color1, color2);
        }

        switch (mode.ToLowerInvariant())
        {
            case "bar":
                return GenerateBarMode(ledCount, color1, color2, sensitivity);
            case "wave":
                return GenerateWaveMode(ledCount, color1, color2, sensitivity);
            case "pulse":
                return GeneratePulseMode(ledCount, color1, color2, sensitivity);
            default:
                return GenerateBarMode(ledCount, color1, color2, sensitivity);
        }
    }

    private RGBColor[] GenerateBarMode(int ledCount, RGBColor low, RGBColor high, double sensitivity)
    {
        var colors = new RGBColor[ledCount];
        float peak = Math.Max(_peakVolume, 0.001f);

        for (int i = 0; i < ledCount; i++)
        {
            float bandValue = i < _smoothedBands.Length ? _smoothedBands[i] : 0;
            float normalized = Math.Clamp(bandValue / peak * (float)sensitivity, 0f, 1f);

            double t = (double)i / Math.Max(ledCount - 1, 1);
            var baseColor = low.Blend(high, t);
            colors[i] = baseColor.WithBrightness(normalized);
        }
        return colors;
    }

    private RGBColor[] GenerateWaveMode(int ledCount, RGBColor low, RGBColor high, double sensitivity)
    {
        var colors = new RGBColor[ledCount];
        float volume = Math.Clamp(_currentVolume * (float)sensitivity * 10f, 0f, 1f);

        for (int i = 0; i < ledCount; i++)
        {
            double t = (double)i / Math.Max(ledCount - 1, 1);
            double wave = Math.Sin(t * Math.PI * 4 + _elapsed * 3) * 0.5 + 0.5;
            wave *= volume;

            var baseColor = low.Blend(high, t);
            colors[i] = baseColor.WithBrightness(wave);
        }
        return colors;
    }

    private RGBColor[] GeneratePulseMode(int ledCount, RGBColor low, RGBColor high, double sensitivity)
    {
        var colors = new RGBColor[ledCount];
        float volume = Math.Clamp(_currentVolume * (float)sensitivity * 10f, 0f, 1f);

        double hue = (_elapsed * 30) % 360;
        var color = RGBColor.FromHSV(hue, 1.0, volume);

        for (int i = 0; i < ledCount; i++)
            colors[i] = color;

        return colors;
    }

    private RGBColor[] GenerateSimulatedAudio(int ledCount, RGBColor low, RGBColor high)
    {
        var colors = new RGBColor[ledCount];
        for (int i = 0; i < ledCount; i++)
        {
            double t = (double)i / Math.Max(ledCount - 1, 1);
            double wave = Math.Sin(t * Math.PI * 3 + _elapsed * 2) * 0.5 + 0.5;
            double pulse = Math.Sin(_elapsed * 1.5) * 0.3 + 0.7;
            var baseColor = low.Blend(high, t);
            colors[i] = baseColor.WithBrightness(wave * pulse);
        }
        return colors;
    }

    public new void Dispose()
    {
        if (_disposed) return;
        _disposed = true;

        try
        {
            if (_capture != null)
            {
                var stopMethod = _capture.GetType().GetMethod("StopRecording");
                stopMethod?.Invoke(_capture, null);

                if (_capture is IDisposable disposable)
                    disposable.Dispose();
            }
        }
        catch { }

        base.Dispose();
    }
}
