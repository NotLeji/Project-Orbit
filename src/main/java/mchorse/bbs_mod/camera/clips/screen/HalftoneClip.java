package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;

/**
 * Camera clip for comic-book screentone halftone dot rasterization.
 */
public class HalftoneClip extends CameraClip
{
    public static final double DEFAULT_CELLS = 130D;
    public static final double DEFAULT_HIGHLIGHT_THRESHOLD = 0.85D;
    public static final double DEFAULT_DOT_SOFTNESS = 0.05D;
    public static final double DEFAULT_ANGLE = 45D;

    public ValueInt mode = new ValueInt("mode", HalftoneEffect.MODE_BW);
    public ValueInt inkColor = new ValueInt("inkColor", Colors.A100);
    public final ValueDouble cellsBase = new ValueDouble("cellsBase", DEFAULT_CELLS, 1D, 500D);
    public final ValueDouble highlightThresholdBase = new ValueDouble("highlightThresholdBase", DEFAULT_HIGHLIGHT_THRESHOLD, 0.01D, 1D);
    public final ValueDouble dotSoftnessBase = new ValueDouble("dotSoftnessBase", DEFAULT_DOT_SOFTNESS, 0.001D, 1D);
    public final ValueDouble angleBase = new ValueDouble("angleBase", DEFAULT_ANGLE, -180D, 180D);

    public final KeyframeChannel<Color> inkColorChannel = new KeyframeChannel<>("ink_color", KeyframeFactories.COLOR);
    public final KeyframeChannel<Double> cells = new KeyframeChannel<>("cells", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> highlightThreshold = new KeyframeChannel<>("highlight_threshold", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> dotSoftness = new KeyframeChannel<>("dot_softness", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> angle = new KeyframeChannel<>("angle", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<?>[] channels;

    private HalftoneEffect effect = new HalftoneEffect();


    public static List<HalftoneEffect> getEffects(ClipContext context)
    {
        return context.clipData.get("halftoneEffects", ArrayList::new);
    }


    public HalftoneClip()
    {
        this.channels = new KeyframeChannel<?>[]
        {
            this.inkColorChannel,
            this.cells,
            this.highlightThreshold,
            this.dotSoftness,
            this.angle
        };

        this.add(this.mode);
        this.add(this.inkColor);
        this.add(this.cellsBase);
        this.add(this.highlightThresholdBase);
        this.add(this.dotSoftnessBase);
        this.add(this.angleBase);
        this.add(this.inkColorChannel);
        this.add(this.cells);
        this.add(this.highlightThreshold);
        this.add(this.dotSoftness);
        this.add(this.angle);
    }


    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        float t = context.relativeTick + context.transition;

        this.effect.reset();
        this.effect.layer = this.layer.get();
        this.effect.renderOrder = context.count;
        this.effect.mode = this.mode.get();
        this.effect.inkColor = this.inkColorChannel.isEmpty() ? this.inkColor.get() : this.inkColorChannel.interpolate(t, Color.rgba(this.inkColor.get())).getARGBColor();
        this.effect.cells = Math.max(1F, ScreenClipUtils.resolve(this.cellsBase, DEFAULT_CELLS, this.cells, t));
        this.effect.highlightThreshold = Math.max(0.01F, ScreenClipUtils.resolve(this.highlightThresholdBase, DEFAULT_HIGHLIGHT_THRESHOLD, this.highlightThreshold, t));
        this.effect.dotSoftness = Math.max(0.001F, ScreenClipUtils.resolve(this.dotSoftnessBase, DEFAULT_DOT_SOFTNESS, this.dotSoftness, t));
        this.effect.angle = ScreenClipUtils.resolve(this.angleBase, DEFAULT_ANGLE, this.angle, t);

        getEffects(context).add(this.effect);
    }


    @Override
    protected Clip create()
    {
        return new HalftoneClip();
    }
}
