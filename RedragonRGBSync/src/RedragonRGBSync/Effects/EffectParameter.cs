namespace RedragonRGBSync.Effects;

/// <summary>
/// Represents a configurable parameter for a lighting effect.
/// </summary>
/// <param name="Name">The internal unique identifier for the parameter.</param>
/// <param name="DisplayName">The user-friendly name displayed in UI settings.</param>
/// <param name="ValueType">The runtime type of the parameter value.</param>
/// <param name="DefaultValue">The default value of the parameter.</param>
/// <param name="MinValue">The optional minimum allowed value (for numeric inputs).</param>
/// <param name="MaxValue">The optional maximum allowed value (for numeric inputs).</param>
public record EffectParameter(
    string Name,
    string DisplayName,
    Type ValueType,
    object DefaultValue,
    object? MinValue = null,
    object? MaxValue = null
);
