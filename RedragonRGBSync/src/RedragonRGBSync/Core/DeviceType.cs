namespace RedragonRGBSync.Core;

/// <summary>
/// Specifies the hardware device category for RGB lighting control.
/// </summary>
public enum DeviceType
{
    /// <summary>Keyboard peripheral device.</summary>
    Keyboard,

    /// <summary>Mouse peripheral device.</summary>
    Mouse
}

/// <summary>
/// Identifies built-in procedural lighting effects supported by the internal engine.
/// </summary>
public enum EffectType
{
    /// <summary>Constant uniform color.</summary>
    Static,

    /// <summary>Slowly breathes a single color or fades between colors.</summary>
    Breathing,

    /// <summary>Smoothly cycles through full rainbow spectrum across all LEDs uniformly.</summary>
    ColorCycle,

    /// <summary>Horizontal/vertical or diagonal traveling rainbow spectrum wave.</summary>
    RainbowWave,

    /// <summary>Lights up individual keys upon keypress and fades out over time.</summary>
    Reactive,

    /// <summary>Radial outward propagating ripple waves originating from pressed keys.</summary>
    Ripple,

    /// <summary>Random LEDs twinkling like stars against a background color.</summary>
    Starlight,

    /// <summary>Warm flickering flame simulation with vertical convection dynamics.</summary>
    Fire,

    /// <summary>Raindrops falling down across keyboard columns with fading trails.</summary>
    Rain,

    /// <summary>Multi-color gradient wave passing smoothly across the keyboard surface.</summary>
    GradientWave,

    /// <summary>A snake segment slithering along key rows in serpentine order.</summary>
    Snake,

    /// <summary>Chasing lights moving along the perimeter or key clusters.</summary>
    Marquee,

    /// <summary>Real-time audio visualizer displaying frequency bands and peak bars.</summary>
    AudioVisualize,

    /// <summary>Ambient lighting mirroring average screen colors or edge borders.</summary>
    ScreenAmbient,

    /// <summary>User-defined keyframe or custom script-based animation sequence.</summary>
    CustomAnimation
}

/// <summary>
/// Supported third-party RGB ecosystem bridge protocols.
/// </summary>
public enum BridgeType
{
    /// <summary>OpenRGB SDK client bridge.</summary>
    OpenRGB,

    /// <summary>Razer Chroma SDK REST / broadcast bridge.</summary>
    ChromaSDK,

    /// <summary>Windows 11 Dynamic Lighting (HID LampArray) bridge.</summary>
    DynamicLighting,

    /// <summary>Corsair iCUE SDK bridge.</summary>
    IcueSDK,

    /// <summary>SteelSeries GameSense HTTP bridge.</summary>
    GameSense
}

/// <summary>
/// Defines how RGB illumination sources are coordinated across devices.
/// </summary>
public enum SyncMode
{
    /// <summary>Use internal procedural effects engine to generate all lighting.</summary>
    InternalEffect,

    /// <summary>Mirror colors streamed from an external RGB ecosystem bridge.</summary>
    BridgeSync,

    /// <summary>Hybrid mode: bridge supplies ambient background colors, internal engine adds reactive/overlay effects.</summary>
    Hybrid
}
