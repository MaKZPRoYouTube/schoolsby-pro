namespace RedragonRGBSync.Effects;

using RedragonRGBSync.Core;

/// <summary>
/// Defines the contract for an RGB lighting effect that can be rendered onto devices.
/// </summary>
public interface IEffect : IDisposable
{
    /// <summary>
    /// Gets the user-friendly name of the effect.
    /// </summary>
    string Name { get; }

    /// <summary>
    /// Gets a brief description of what the effect does.
    /// </summary>
    string Description { get; }

    /// <summary>
    /// Gets the effect type category.
    /// </summary>
    EffectType Type { get; }

    /// <summary>
    /// Gets the dictionary of configurable parameters and their metadata.
    /// </summary>
    Dictionary<string, EffectParameter> Parameters { get; }

    /// <summary>
    /// Gets or sets the dictionary of current parameter values by parameter name.
    /// </summary>
    Dictionary<string, object> CurrentValues { get; set; }

    /// <summary>
    /// Initializes or prepares the effect for a specific number of LEDs.
    /// </summary>
    /// <param name="ledCount">Total number of LEDs on the target layout.</param>
    void Initialize(int ledCount);

    /// <summary>
    /// Updates the effect state and calculates new RGB colors for all LEDs.
    /// </summary>
    /// <param name="deltaTime">Time elapsed in seconds since the last update.</param>
    /// <param name="ledCount">Number of LEDs to calculate colors for.</param>
    /// <returns>An array of <see cref="RGBColor"/> containing color for each LED index.</returns>
    RGBColor[] Update(double deltaTime, int ledCount);

    /// <summary>
    /// Handles physical or virtual key press/release events for interactive effects.
    /// </summary>
    /// <param name="keyIndex">The index of the key pressed or released.</param>
    /// <param name="pressed">True if key was pressed down, false if released.</param>
    void OnKeyEvent(int keyIndex, bool pressed);

    /// <summary>
    /// Resets the internal state and animation timers of the effect.
    /// </summary>
    void Reset();
}
