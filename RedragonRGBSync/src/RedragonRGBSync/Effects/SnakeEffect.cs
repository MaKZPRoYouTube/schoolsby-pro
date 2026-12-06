namespace RedragonRGBSync.Effects;

using RedragonRGBSync.Core;

/// <summary>
/// Snake effect — a colored trail moves through the LEDs like a snake.
/// </summary>
public sealed class SnakeEffect : BaseEffect
{
    public override string Name => "Snake";
    public override string Description => "Цветной «змейка» движется по клавиатуре";
    public override EffectType Type => EffectType.Snake;

    private double _position;
    private readonly List<int> _path = new();
    private int _direction = 1;
    private double _turnTimer;

    public SnakeEffect()
    {
        RegisterParameter(new EffectParameter("Color", "Цвет", typeof(RGBColor), RGBColor.Green));
        RegisterParameter(new EffectParameter("Speed", "Скорость", typeof(double), 2.0, 0.1, 10.0));
        RegisterParameter(new EffectParameter("Length", "Длина", typeof(int), 10, 3, 30));
        RegisterParameter(new EffectParameter("Rainbow", "Радужный хвост", typeof(bool), true));
    }

    public override void Initialize(int ledCount)
    {
        base.Initialize(ledCount);
        _position = 0;
        _direction = 1;
        _turnTimer = 0;
        _path.Clear();
        // Build a simple path through all LEDs
        for (int i = 0; i < ledCount; i++)
            _path.Add(i);
    }

    public override RGBColor[] Update(double deltaTime, int ledCount)
    {
        var colors = new RGBColor[ledCount];
        var speed = GetParam<double>("Speed");
        var length = GetParam<int>("Length");
        var color = GetParam<RGBColor>("Color");
        var rainbow = GetParam<bool>("Rainbow");

        _elapsed += deltaTime;
        _position += deltaTime * speed * 5.0;

        int pathLen = _path.Count;
        if (pathLen == 0) return colors;

        int headPos = (int)(_position % pathLen);
        if (headPos < 0) headPos += pathLen;

        for (int i = 0; i < length; i++)
        {
            int pathIndex = (headPos - i + pathLen * 100) % pathLen;
            int ledIndex = _path[pathIndex];

            if (ledIndex < 0 || ledIndex >= ledCount) continue;

            double fade = 1.0 - (double)i / length;
            fade = fade * fade; // Quadratic falloff for nicer tail

            RGBColor segmentColor;
            if (rainbow)
            {
                double hue = (360.0 * i / length + _elapsed * 60.0) % 360.0;
                segmentColor = RGBColor.FromHSV(hue, 1.0, 1.0);
            }
            else
            {
                segmentColor = color;
            }

            colors[ledIndex] = segmentColor.WithBrightness(fade);
        }

        return colors;
    }
}
