namespace RedragonRGBSync.Effects;

using System;
using System.Collections.Generic;
using RedragonRGBSync.Core;

/// <summary>
/// Provides a base implementation for RGB lighting effects with common parameter management and utilities.
/// </summary>
public abstract class BaseEffect : IEffect
{
    /// <summary>
    /// The number of LEDs initialized for this effect.
    /// </summary>
    protected int _ledCount;

    /// <summary>
    /// Cumulative elapsed animation time in seconds.
    /// </summary>
    protected double _elapsed;

    /// <summary>
    /// Shared random number generator for effect procedural generation.
    /// </summary>
    protected readonly Random _random = new();

    /// <summary>
    /// Synchronization lock for thread-safe parameter and state operations.
    /// </summary>
    protected readonly object _lock = new();

    /// <inheritdoc/>
    public abstract string Name { get; }

    /// <inheritdoc/>
    public abstract string Description { get; }

    /// <inheritdoc/>
    public abstract EffectType Type { get; }

    /// <inheritdoc/>
    public Dictionary<string, EffectParameter> Parameters { get; } = new(StringComparer.OrdinalIgnoreCase);

    /// <inheritdoc/>
    public Dictionary<string, object> CurrentValues { get; set; } = new(StringComparer.OrdinalIgnoreCase);

    /// <inheritdoc/>
    public virtual void Initialize(int ledCount)
    {
        lock (_lock)
        {
            _ledCount = Math.Max(0, ledCount);
            Reset();
        }
    }

    /// <inheritdoc/>
    public abstract RGBColor[] Update(double deltaTime, int ledCount);

    /// <inheritdoc/>
    public virtual void OnKeyEvent(int keyIndex, bool pressed)
    {
        // Default no-op for non-interactive effects
    }

    /// <inheritdoc/>
    public virtual void Reset()
    {
        lock (_lock)
        {
            _elapsed = 0.0;
        }
    }

    /// <summary>
    /// Registers a configurable parameter and assigns its default value.
    /// </summary>
    /// <param name="param">The effect parameter definition.</param>
    protected void RegisterParameter(EffectParameter param)
    {
        Parameters[param.Name] = param;
        CurrentValues[param.Name] = param.DefaultValue;
    }

    /// <summary>
    /// Gets the current value of a parameter with fallback to default and type conversion.
    /// </summary>
    /// <typeparam name="T">The expected type of the parameter value.</typeparam>
    /// <param name="name">The name of the parameter.</param>
    /// <returns>The parameter value converted to type <typeparamref name="T"/>.</returns>
    protected T GetParam<T>(string name)
    {
        lock (_lock)
        {
            if (CurrentValues.TryGetValue(name, out var val) && val is not null)
            {
                if (val is T typedVal)
                {
                    return typedVal;
                }

                try
                {
                    var targetType = Nullable.GetUnderlyingType(typeof(T)) ?? typeof(T);

                    if (targetType.IsEnum)
                    {
                        if (val is string strVal)
                        {
                            return (T)Enum.Parse(targetType, strVal, ignoreCase: true);
                        }
                        return (T)Enum.ToObject(targetType, val);
                    }

                    if (targetType == typeof(RGBColor) && val is RGBColor colorVal)
                    {
                        return (T)(object)colorVal;
                    }

                    return (T)Convert.ChangeType(val, targetType);
                }
                catch
                {
                    // Fall back to default value if conversion fails
                }
            }

            if (Parameters.TryGetValue(name, out var param) && param.DefaultValue is not null)
            {
                if (param.DefaultValue is T defTyped)
                {
                    return defTyped;
                }

                try
                {
                    var targetType = Nullable.GetUnderlyingType(typeof(T)) ?? typeof(T);
                    return (T)Convert.ChangeType(param.DefaultValue, targetType);
                }
                catch
                {
                    // Fall back to default(T)
                }
            }

            return default!;
        }
    }

    /// <summary>
    /// Sets the value of a parameter thread-safely.
    /// </summary>
    /// <param name="name">The name of the parameter.</param>
    /// <param name="value">The new value.</param>
    public void SetParam(string name, object value)
    {
        lock (_lock)
        {
            CurrentValues[name] = value;
        }
    }

    /// <summary>
    /// Wraps an angle in degrees into the range [0.0, 360.0).
    /// </summary>
    /// <param name="angle">The angle in degrees.</param>
    /// <returns>The wrapped angle between 0.0 inclusive and 360.0 exclusive.</returns>
    protected static double WrapAngle(double angle)
    {
        double wrapped = angle % 360.0;
        return wrapped < 0.0 ? wrapped + 360.0 : wrapped;
    }

    /// <summary>
    /// Releases resources used by the effect.
    /// </summary>
    public virtual void Dispose()
    {
        // Base implementation is a no-op; override in subclasses with resources.
    }

    /// <summary>
    /// Calculates normalized 2D coordinates (X in [0, 1], Y in [0, 1]) for an LED index on a keyboard layout.
    /// </summary>
    /// <param name="ledIndex">The 0-based index of the LED.</param>
    /// <param name="totalLeds">The total count of LEDs.</param>
    /// <returns>Normalized X and Y coordinates.</returns>
    protected static (double X, double Y) GetLedCoordinates(int ledIndex, int totalLeds)
    {
        if (totalLeds <= 1)
        {
            return (0.5, 0.5);
        }

        // Standard 87-key keyboard layout approximation (6 rows, ~18 columns)
        const int rowCount = 6;
        int colsPerRow = Math.Max(1, (int)Math.Ceiling((double)totalLeds / rowCount));

        int row = ledIndex / colsPerRow;
        int col = ledIndex % colsPerRow;

        if (row >= rowCount)
        {
            row = rowCount - 1;
        }

        double normX = colsPerRow > 1 ? (double)col / (colsPerRow - 1) : 0.5;
        double normY = rowCount > 1 ? (double)row / (rowCount - 1) : 0.5;

        return (normX, normY);
    }
}
