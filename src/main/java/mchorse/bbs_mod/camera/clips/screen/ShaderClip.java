package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;

/**
 * Camera clip for built-in post-processing shaders (including Dual-Kawase Deep Glow bloom)
 * and user-authored custom GLSL {@code .fsh} fragment shaders loaded from BBS assets.
 */
public class ShaderClip extends CameraClip
{
    public static final double DEFAULT_INTENSITY = 1D;
    public static final double DEFAULT_PARAM1 = 0.65D;
    public static final double DEFAULT_PARAM2 = 1D;
    public static final double DEFAULT_PARAM3 = 1.4D;
    public static final double DEFAULT_PARAM4 = 0.35D;
    public static final double DEFAULT_CENTER = 0.5D;
    public static final double DEFAULT_SPEED = 1D;

    public final ValueInt preset = new ValueInt("preset", ShaderPreset.DEEP_GLOW.ordinal(), 0, ShaderPreset.values().length - 1);
    public final ValueLink shader = new ValueLink("shader", null);
    public final ValueInt color1 = new ValueInt("color1", Colors.WHITE);
    public final ValueInt color2 = new ValueInt("color2", Colors.A100);

    public final ValueDouble intensityBase = new ValueDouble("intensityBase", DEFAULT_INTENSITY, 0D, 4D);
    public final ValueDouble param1Base = new ValueDouble("param1Base", DEFAULT_PARAM1, -1000D, 1000D);
    public final ValueDouble param2Base = new ValueDouble("param2Base", DEFAULT_PARAM2, -1000D, 1000D);
    public final ValueDouble param3Base = new ValueDouble("param3Base", DEFAULT_PARAM3, -1000D, 1000D);
    public final ValueDouble param4Base = new ValueDouble("param4Base", DEFAULT_PARAM4, -1000D, 1000D);
    public final ValueDouble centerXBase = new ValueDouble("centerXBase", DEFAULT_CENTER, 0D, 1D);
    public final ValueDouble centerYBase = new ValueDouble("centerYBase", DEFAULT_CENTER, 0D, 1D);
    public final ValueDouble speedBase = new ValueDouble("speedBase", DEFAULT_SPEED, -10D, 10D);

    public final KeyframeChannel<Double> intensity = new KeyframeChannel<>("intensity", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> param1 = new KeyframeChannel<>("param1", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> param2 = new KeyframeChannel<>("param2", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> param3 = new KeyframeChannel<>("param3", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> param4 = new KeyframeChannel<>("param4", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Color> color1Channel = new KeyframeChannel<>("color_1", KeyframeFactories.COLOR);
    public final KeyframeChannel<Color> color2Channel = new KeyframeChannel<>("color_2", KeyframeFactories.COLOR);
    public final KeyframeChannel<Double> centerX = new KeyframeChannel<>("center_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> centerY = new KeyframeChannel<>("center_y", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> speed = new KeyframeChannel<>("speed", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<?>[] channels;

    private final ShaderEffect effect = new ShaderEffect();


    public static List<ShaderEffect> getEffects(ClipContext context)
    {
        return context.clipData.get("shaderEffects", ArrayList::new);
    }


    public ShaderClip()
    {
        this.channels = new KeyframeChannel<?>[]
        {
            this.intensity,
            this.param1,
            this.param2,
            this.param3,
            this.param4,
            this.color1Channel,
            this.color2Channel,
            this.centerX,
            this.centerY,
            this.speed
        };

        this.add(this.preset);
        this.add(this.shader);
        this.add(this.color1);
        this.add(this.color2);
        this.add(this.intensityBase);
        this.add(this.param1Base);
        this.add(this.param2Base);
        this.add(this.param3Base);
        this.add(this.param4Base);
        this.add(this.centerXBase);
        this.add(this.centerYBase);
        this.add(this.speedBase);
        this.add(this.intensity);
        this.add(this.param1);
        this.add(this.param2);
        this.add(this.param3);
        this.add(this.param4);
        this.add(this.color1Channel);
        this.add(this.color2Channel);
        this.add(this.centerX);
        this.add(this.centerY);
        this.add(this.speed);
    }


    /**
     * Applies default parameter values for the selected {@link ShaderPreset}.
     */
    public void applyPresetDefaults(ShaderPreset shaderPreset)
    {
        if (shaderPreset == null)
        {
            return;
        }

        this.preset.set(shaderPreset.ordinal());
        this.param1Base.set(shaderPreset.defaultParam1);
        this.param2Base.set(shaderPreset.defaultParam2);
        this.param3Base.set(shaderPreset.defaultParam3);
        this.param4Base.set(shaderPreset.defaultParam4);
        this.color1.set(shaderPreset.defaultColor1);
        this.color2.set(shaderPreset.defaultColor2);
    }


    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        float t = context.relativeTick + context.transition;
        float env = this.envelope.factorEnabled(this.duration.get(), t);
        float intensityVal = Math.max(0F, ScreenClipUtils.resolve(this.intensityBase, DEFAULT_INTENSITY, this.intensity, t) * env);

        if (intensityVal <= 0.0001F)
        {
            return;
        }

        ShaderPreset activePreset = ShaderPreset.fromOrdinal(this.preset.get());
        float speedVal = ScreenClipUtils.resolve(this.speedBase, DEFAULT_SPEED, this.speed, t);
        Link link = this.shader.get();

        this.effect.reset();
        this.effect.layer = this.layer.get();
        this.effect.renderOrder = context.count;
        this.effect.preset = activePreset;
        this.effect.shaderLink = link;
        this.effect.intensity = intensityVal;
        this.effect.param1 = ScreenClipUtils.resolve(this.param1Base, activePreset.defaultParam1, this.param1, t);
        this.effect.param2 = ScreenClipUtils.resolve(this.param2Base, activePreset.defaultParam2, this.param2, t);
        this.effect.param3 = ScreenClipUtils.resolve(this.param3Base, activePreset.defaultParam3, this.param3, t);
        this.effect.param4 = ScreenClipUtils.resolve(this.param4Base, activePreset.defaultParam4, this.param4, t);
        this.effect.color1 = this.resolveColor(this.color1, this.color1Channel, t);
        this.effect.color2 = this.resolveColor(this.color2, this.color2Channel, t);
        this.effect.centerX = MathUtils.clamp(ScreenClipUtils.resolve(this.centerXBase, DEFAULT_CENTER, this.centerX, t), 0F, 1F);
        this.effect.centerY = MathUtils.clamp(ScreenClipUtils.resolve(this.centerYBase, DEFAULT_CENTER, this.centerY, t), 0F, 1F);
        this.effect.time = (t / 20F) * speedVal;

        getEffects(context).add(this.effect);
    }


    private int resolveColor(ValueInt base, KeyframeChannel<Color> channel, float t)
    {
        if (channel.isEmpty())
        {
            return base.get();
        }

        return channel.interpolate(t, Color.rgba(base.get())).getARGBColor();
    }


    @Override
    protected Clip create()
    {
        return new ShaderClip();
    }
}
