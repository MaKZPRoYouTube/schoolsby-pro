namespace RedragonRGBSync.Effects;

using RedragonRGBSync.Core;

/// <summary>
/// Marquee effect — scrolling lit sections with gaps, like a theater marquee.
/// </summary>
public sealed class MarqueeEffect : BaseEffect
{
    public override string Name => "Marquee";
    public override string Description => "Бегущие огни с промежутками, как на вывеске";
    public override EffectType Type => EffectType.Marquee;

    public MarqueeEffect()
    {
        RegisterParameter(new EffectParameter("Color", "Цвет", typeof(RGBColor), RGBColor.White));
        RegisterParameter(new EffectParameter("SecondaryColor", "Фоновый цвет", typeof(RGBColor), RGBColor.Black));
        RegisterParameter(new EffectParameter("Speed", "Скорость", typeof(double), 1.5, 0.1, 10.0));
        RegisterParameter(new EffectParameter("Width", "Ширина полосы", typeof(int), 5, 1, 20));
        RegisterParameter(new EffectParameter("Gap", "Промежуток", typeof(int), 3, 1, 20));
        RegisterParameter(new EffectParameter("Reverse", "Обратное направление", typeof(bool), false));
    }

    public override RGBColor[] Update(double deltaTime, int ledCount)
    {
        var colors = new RGBColor[ledCount];
        _elapsed += deltaTime;

        var color = GetParam<RGBColor>("Color");
        var bgColor = GetParam<RGBColor>("SecondaryColor");
        var speed = GetParam<double>("Speed");
        var width = GetParam<int>("Width");
        var gap = GetParam<int>("Gap");
        var reverse = GetParam<bool>("Reverse");

        int period = width + gap;
        double offset = _elapsed * speed * 10.0;
        if (reverse) offset = -offset;

        for (int i = 0; i < ledCount; i++)
        {
            double pos = (i + offset) % period;
            if (pos < 0) pos += period;

            if (pos < width)
            {
                // Smooth edges
                double edgeFade = 1.0;
                if (pos < 1.0) edgeFade = pos;
                else if (pos > width - 1.0) edgeFade = width - pos;
                edgeFade = Math.Clamp(edgeFade, 0.0, 1.0);

                colors[i] = color.WithBrightness(edgeFade);
            }
            else
            {
                colors[i] = bgColor;
            }
        }

        return colors;
    }
}
