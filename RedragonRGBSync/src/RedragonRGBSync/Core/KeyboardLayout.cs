namespace RedragonRGBSync.Core;

/// <summary>
/// Represents a single physical key on the keyboard with spatial coordinates.
/// </summary>
/// <param name="Index">Zero-based hardware LED index (0–86).</param>
/// <param name="Name">Canonical key name or label (e.g., "Escape", "A", "Enter").</param>
/// <param name="Row">Vertical keyboard row index (0–5, where 0 is top function row).</param>
/// <param name="Column">Sequential column index along the row.</param>
/// <param name="X">Normalized horizontal coordinate [0.0, 1.0], left to right.</param>
/// <param name="Y">Normalized vertical coordinate [0.0, 1.0], top to bottom.</param>
public readonly record struct Key(int Index, string Name, int Row, int Column, double X, double Y);

/// <summary>
/// Defines the physical layout and spatial geometry for the Redragon Ryze (K633) TKL 87-key keyboard.
/// Provides spatial lookup, row grouping, and Euclidean proximity queries for lighting effects.
/// </summary>
public static class KeyboardLayout
{
    /// <summary>
    /// Total number of RGB LEDs / physical keys on the Redragon Ryze K633 TKL layout.
    /// </summary>
    public const int TotalKeys = 87;

    private static readonly Dictionary<string, Key> _keysByName;
    private static readonly Key[] _keys;

    static KeyboardLayout()
    {
        _keys = CreateRyze87Layout();
        _keysByName = new Dictionary<string, Key>(TotalKeys, StringComparer.OrdinalIgnoreCase);

        foreach (var key in _keys)
        {
            _keysByName[key.Name] = key;
        }
    }

    /// <summary>
    /// Gets all 87 keys mapped in physical hardware order.
    /// </summary>
    public static IReadOnlyList<Key> Keys => _keys;

    /// <summary>
    /// Finds a key by its label/name (case-insensitive, e.g. "Space", "Enter", "F1", "A").
    /// </summary>
    /// <param name="name">Key name.</param>
    /// <returns>Matching <see cref="Key"/>, or <c>null</c> if not found.</returns>
    public static Key? GetKeyByName(string name)
    {
        if (string.IsNullOrWhiteSpace(name))
            return null;

        return _keysByName.TryGetValue(name, out var key) ? key : null;
    }

    /// <summary>
    /// Gets a key by its zero-based hardware index (0–86).
    /// </summary>
    /// <param name="index">Key index.</param>
    /// <returns>Matching <see cref="Key"/>, or <c>null</c> if index is out of bounds.</returns>
    public static Key? GetKeyByIndex(int index)
    {
        if (index < 0 || index >= _keys.Length)
            return null;

        return _keys[index];
    }

    /// <summary>
    /// Returns all keys residing in the specified physical row (0–5).
    /// </summary>
    /// <param name="row">Row index (0 = Function row, 5 = Spacebar row).</param>
    /// <returns>Enumerable of keys in that row.</returns>
    public static IEnumerable<Key> GetKeysByRow(int row)
    {
        for (int i = 0; i < _keys.Length; i++)
        {
            if (_keys[i].Row == row)
            {
                yield return _keys[i];
            }
        }
    }

    /// <summary>
    /// Finds all keys within a normalized Euclidean radius from the target key.
    /// Useful for ripple, explosion, and radial gradient lighting effects.
    /// </summary>
    /// <param name="keyIndex">Source key index (0–86).</param>
    /// <param name="radius">Search radius in normalized space [0.0, 1.0].</param>
    /// <returns>Keys within the specified Euclidean radius.</returns>
    public static IEnumerable<Key> GetNearbyKeys(int keyIndex, double radius)
    {
        if (keyIndex < 0 || keyIndex >= _keys.Length)
            yield break;

        var source = _keys[keyIndex];
        double radiusSq = radius * radius;

        for (int i = 0; i < _keys.Length; i++)
        {
            var target = _keys[i];
            double dx = target.X - source.X;
            double dy = target.Y - source.Y;
            double distSq = (dx * dx) + (dy * dy);

            if (distSq <= radiusSq)
            {
                yield return target;
            }
        }
    }

    /// <summary>
    /// Constructs the 87 keys with accurate physical ANSI TKL geometry and normalized coordinates.
    /// </summary>
    private static Key[] CreateRyze87Layout()
    {
        const double totalWidth = 18.25;
        const double totalHeight = 5.25;

        static double NormX(double x) => Math.Clamp(x / totalWidth, 0.0, 1.0);
        static double NormY(double y) => Math.Clamp(y / totalHeight, 0.0, 1.0);

        var list = new List<Key>(TotalKeys);
        int idx = 0;

        // --- ROW 0: Function row + Nav Top (16 keys) ---
        // Esc, F1..F4, F5..F8, F9..F12, PrtSc, ScrLk, Pause
        const double r0Y = 0.0;
        list.Add(new Key(idx++, "Escape", 0, 0, NormX(0.5), NormY(r0Y)));

        // F1..F4
        list.Add(new Key(idx++, "F1", 0, 1, NormX(2.0), NormY(r0Y)));
        list.Add(new Key(idx++, "F2", 0, 2, NormX(3.0), NormY(r0Y)));
        list.Add(new Key(idx++, "F3", 0, 3, NormX(4.0), NormY(r0Y)));
        list.Add(new Key(idx++, "F4", 0, 4, NormX(5.0), NormY(r0Y)));

        // F5..F8
        list.Add(new Key(idx++, "F5", 0, 5, NormX(6.5), NormY(r0Y)));
        list.Add(new Key(idx++, "F6", 0, 6, NormX(7.5), NormY(r0Y)));
        list.Add(new Key(idx++, "F7", 0, 7, NormX(8.5), NormY(r0Y)));
        list.Add(new Key(idx++, "F8", 0, 8, NormX(9.5), NormY(r0Y)));

        // F9..F12
        list.Add(new Key(idx++, "F9", 0, 9, NormX(11.0), NormY(r0Y)));
        list.Add(new Key(idx++, "F10", 0, 10, NormX(12.0), NormY(r0Y)));
        list.Add(new Key(idx++, "F11", 0, 11, NormX(13.0), NormY(r0Y)));
        list.Add(new Key(idx++, "F12", 0, 12, NormX(14.0), NormY(r0Y)));

        // Nav cluster top
        list.Add(new Key(idx++, "PrintScreen", 0, 13, NormX(15.25), NormY(r0Y)));
        list.Add(new Key(idx++, "ScrollLock", 0, 14, NormX(16.25), NormY(r0Y)));
        list.Add(new Key(idx++, "Pause", 0, 15, NormX(17.25), NormY(r0Y)));

        // --- ROW 1: Numbers + Backspace + Nav Row 1 (17 keys) ---
        const double r1Y = 1.25;
        string[] row1Names = ["Grave", "1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "Minus", "Equals"];
        for (int c = 0; c < row1Names.Length; c++)
        {
            list.Add(new Key(idx++, row1Names[c], 1, c, NormX(0.5 + c), NormY(r1Y)));
        }
        list.Add(new Key(idx++, "Backspace", 1, 13, NormX(14.0), NormY(r1Y)));
        list.Add(new Key(idx++, "Insert", 1, 14, NormX(15.25), NormY(r1Y)));
        list.Add(new Key(idx++, "Home", 1, 15, NormX(16.25), NormY(r1Y)));
        list.Add(new Key(idx++, "PageUp", 1, 16, NormX(17.25), NormY(r1Y)));

        // --- ROW 2: Tab + QWERTY + Nav Row 2 (17 keys) ---
        const double r2Y = 2.25;
        list.Add(new Key(idx++, "Tab", 2, 0, NormX(0.75), NormY(r2Y)));
        string[] row2Letters = ["Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P", "OpenBracket", "CloseBracket"];
        for (int c = 0; c < row2Letters.Length; c++)
        {
            list.Add(new Key(idx++, row2Letters[c], 2, c + 1, NormX(2.0 + c), NormY(r2Y)));
        }
        list.Add(new Key(idx++, "Backslash", 2, 13, NormX(14.25), NormY(r2Y)));
        list.Add(new Key(idx++, "Delete", 2, 14, NormX(15.25), NormY(r2Y)));
        list.Add(new Key(idx++, "End", 2, 15, NormX(16.25), NormY(r2Y)));
        list.Add(new Key(idx++, "PageDown", 2, 16, NormX(17.25), NormY(r2Y)));

        // --- ROW 3: Caps + ASDF + Enter (13 keys) ---
        const double r3Y = 3.25;
        list.Add(new Key(idx++, "CapsLock", 3, 0, NormX(0.875), NormY(r3Y)));
        string[] row3Letters = ["A", "S", "D", "F", "G", "H", "J", "K", "L", "Semicolon", "Apostrophe"];
        for (int c = 0; c < row3Letters.Length; c++)
        {
            list.Add(new Key(idx++, row3Letters[c], 3, c + 1, NormX(2.25 + c), NormY(r3Y)));
        }
        list.Add(new Key(idx++, "Enter", 3, 12, NormX(14.0), NormY(r3Y)));

        // --- ROW 4: Shift + ZXCV + RightShift + UpArrow (13 keys) ---
        const double r4Y = 4.25;
        list.Add(new Key(idx++, "LeftShift", 4, 0, NormX(1.125), NormY(r4Y)));
        string[] row4Letters = ["Z", "X", "C", "V", "B", "N", "M", "Comma", "Period", "Slash"];
        for (int c = 0; c < row4Letters.Length; c++)
        {
            list.Add(new Key(idx++, row4Letters[c], 4, c + 1, NormX(2.75 + c), NormY(r4Y)));
        }
        list.Add(new Key(idx++, "RightShift", 4, 11, NormX(13.625), NormY(r4Y)));
        list.Add(new Key(idx++, "UpArrow", 4, 12, NormX(16.25), NormY(r4Y)));

        // --- ROW 5: Bottom Modifier Row + Space + Arrows (11 keys) ---
        const double r5Y = 5.25;
        list.Add(new Key(idx++, "LeftControl", 5, 0, NormX(0.625), NormY(r5Y)));
        list.Add(new Key(idx++, "LeftWindows", 5, 1, NormX(1.875), NormY(r5Y)));
        list.Add(new Key(idx++, "LeftAlt", 5, 2, NormX(3.125), NormY(r5Y)));
        list.Add(new Key(idx++, "Space", 5, 3, NormX(7.125), NormY(r5Y)));
        list.Add(new Key(idx++, "RightAlt", 5, 4, NormX(11.125), NormY(r5Y)));
        list.Add(new Key(idx++, "Function", 5, 5, NormX(12.375), NormY(r5Y)));
        list.Add(new Key(idx++, "Menu", 5, 6, NormX(13.625), NormY(r5Y)));
        list.Add(new Key(idx++, "RightControl", 5, 7, NormX(14.875), NormY(r5Y)));

        list.Add(new Key(idx++, "LeftArrow", 5, 8, NormX(15.25), NormY(r5Y)));
        list.Add(new Key(idx++, "DownArrow", 5, 9, NormX(16.25), NormY(r5Y)));
        list.Add(new Key(idx++, "RightArrow", 5, 10, NormX(17.25), NormY(r5Y)));

        return list.ToArray();
    }
}
