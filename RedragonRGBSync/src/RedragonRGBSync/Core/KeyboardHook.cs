namespace RedragonRGBSync.Core;

using System.Diagnostics;
using System.Runtime.InteropServices;

/// <summary>
/// Global low-level Windows keyboard hook (WH_KEYBOARD_LL) that translates
/// physical key presses into KeyboardLayout key indices for interactive RGB effects
/// (Reactive, Ripple).
/// </summary>
public sealed class KeyboardHook : IDisposable
{
    private const int WH_KEYBOARD_LL = 13;
    private const int WM_KEYDOWN = 0x0100;
    private const int WM_SYSKEYDOWN = 0x0104;
    private const int WM_KEYUP = 0x0101;
    private const int WM_SYSKEYUP = 0x0105;

    private delegate IntPtr LowLevelKeyboardProc(int nCode, IntPtr wParam, IntPtr lParam);

    [DllImport("user32.dll", CharSet = CharSet.Auto, SetLastError = true)]
    private static extern IntPtr SetWindowsHookEx(int idHook, LowLevelKeyboardProc lpfn, IntPtr hMod, uint dwThreadId);

    [DllImport("user32.dll", CharSet = CharSet.Auto, SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool UnhookWindowsHookEx(IntPtr hhk);

    [DllImport("user32.dll", CharSet = CharSet.Auto, SetLastError = true)]
    private static extern IntPtr CallNextHookEx(IntPtr hhk, int nCode, IntPtr wParam, IntPtr lParam);

    [DllImport("kernel32.dll", CharSet = CharSet.Auto, SetLastError = true)]
    private static extern IntPtr GetModuleHandle(string? lpModuleName);

    private readonly LowLevelKeyboardProc _proc;
    private IntPtr _hookId = IntPtr.Zero;
    private bool _disposed;

    /// <summary>
    /// Fired when a key is pressed or released with the mapped KeyboardLayout index.
    /// </summary>
    public event Action<int, bool>? KeyEvent;

    private static readonly Dictionary<int, string> VkToKeyName = new()
    {
        [0x1B] = "Escape",
        [0x31] = "1", [0x32] = "2", [0x33] = "3", [0x34] = "4", [0x35] = "5",
        [0x36] = "6", [0x37] = "7", [0x38] = "8", [0x39] = "9", [0x30] = "0",
        [0xBD] = "Minus", [0xBB] = "Equals", [0x08] = "Backspace",
        [0x09] = "Tab",
        [0x51] = "Q", [0x57] = "W", [0x45] = "E", [0x52] = "R", [0x54] = "T",
        [0x59] = "Y", [0x55] = "U", [0x49] = "I", [0x4F] = "O", [0x50] = "P",
        [0xDB] = "LeftBracket", [0xDD] = "RightBracket", [0xDC] = "Backslash",
        [0x14] = "CapsLock",
        [0x41] = "A", [0x53] = "S", [0x44] = "D", [0x46] = "F", [0x47] = "G",
        [0x48] = "H", [0x4A] = "J", [0x4B] = "K", [0x4C] = "L",
        [0xBA] = "Semicolon", [0xDE] = "Quote", [0x0D] = "Enter",
        [0xA0] = "LeftShift", [0xA1] = "RightShift",
        [0x5A] = "Z", [0x58] = "X", [0x43] = "C", [0x56] = "V", [0x42] = "B",
        [0x4E] = "N", [0x4D] = "M", [0xBC] = "Comma", [0xBE] = "Period", [0xBF] = "Slash",
        [0xA2] = "LeftCtrl", [0xA3] = "RightCtrl",
        [0x5B] = "LeftWin", [0xA4] = "LeftAlt", [0xA5] = "RightAlt",
        [0x20] = "Space", [0x5D] = "Menu",
        [0x2E] = "Delete", [0x21] = "PageUp", [0x22] = "PageDown", [0xC0] = "Grave",
        [0x25] = "Left", [0x26] = "Up", [0x28] = "Down", [0x27] = "Right",
    };

    public KeyboardHook()
    {
        _proc = HookCallback;
    }

    public void Start()
    {
        if (_hookId != IntPtr.Zero || _disposed) return;
        using var curProcess = Process.GetCurrentProcess();
        using var curModule = curProcess.MainModule;
        _hookId = SetWindowsHookEx(WH_KEYBOARD_LL, _proc, GetModuleHandle(curModule?.ModuleName), 0);
    }

    public void Stop()
    {
        if (_hookId != IntPtr.Zero)
        {
            UnhookWindowsHookEx(_hookId);
            _hookId = IntPtr.Zero;
        }
    }

    private IntPtr HookCallback(int nCode, IntPtr wParam, IntPtr lParam)
    {
        if (nCode >= 0)
        {
            int msg = wParam.ToInt32();
            bool pressed = msg == WM_KEYDOWN || msg == WM_SYSKEYDOWN;
            bool released = msg == WM_KEYUP || msg == WM_SYSKEYUP;

            if (pressed || released)
            {
                int vkCode = Marshal.ReadInt32(lParam);
                if (VkToKeyName.TryGetValue(vkCode, out var keyName))
                {
                    var key = KeyboardLayout.GetKeyByName(keyName);
                    if (key.HasValue)
                    {
                        KeyEvent?.Invoke(key.Value.Index, pressed);
                    }
                }
            }
        }
        return CallNextHookEx(_hookId, nCode, wParam, lParam);
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        Stop();
    }
}
