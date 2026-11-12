package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Aggregate camera clip supplying keyframeable screen-space cinematic post-processing parameters.
 */
public class CinematicClip extends CameraClip
{
    public static final double DEFAULT_CHROMATIC_CENTER_X = 0.5D;
    public static final double DEFAULT_CHROMATIC_CENTER_Y = 0.5D;

    public static final float DEFAULT_LENS_RADIUS = 1F;
    public static final LensRadiusSettings DEFAULT_LENS_RADIUS_SETTINGS = new LensRadiusSettings(DEFAULT_LENS_RADIUS, DEFAULT_LENS_RADIUS);
    public static final double DEFAULT_LENS_HARDNESS = 1D;
    public static final double DEFAULT_LENS_SHARPEN = 1D;
    public static final double DEFAULT_LENS_DISTANCE_FACTOR = 0D;
    public static final double DEFAULT_LENS_CENTER_X = 0.5D;
    public static final double DEFAULT_LENS_CENTER_Y = 0.5D;
    public static final double DEFAULT_RADIAL_BLUR_CENTER_X = 0.5D;
    public static final double DEFAULT_RADIAL_BLUR_CENTER_Y = 0.5D;
    public static final double DEFAULT_LIGHT_LEAK_CENTER_X = 0.0D;
    public static final double DEFAULT_LIGHT_LEAK_CENTER_Y = 0.4D;

    /* Vintage & Retro */
    public final KeyframeChannel<Double> vintage = new KeyframeChannel<>("vintage", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> vhs = new KeyframeChannel<>("vhs", KeyframeFactories.DOUBLE);

    /* Pixelation */
    public final KeyframeChannel<Double> pixelation = new KeyframeChannel<>("pixelation", KeyframeFactories.DOUBLE);

    /* Film Grain */
    public final KeyframeChannel<Double> grainStrength = new KeyframeChannel<>("grain_strength", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> grainSize = new KeyframeChannel<>("grain_size", KeyframeFactories.DOUBLE);

    /* Lens & Optics */
    public final KeyframeChannel<Double> lensDistortion = new KeyframeChannel<>("lensDistortion", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> lensDistanceFactor = new KeyframeChannel<>("lens_distance_factor", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<LensRadiusSettings> lensRadius = new KeyframeChannel<>("lens_radius", KeyframeFactories.LENS_RADIUS_SETTINGS);
    public final KeyframeChannel<Double> lensHardness = new KeyframeChannel<>("lens_hardness", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> lensSharpen = new KeyframeChannel<>("lens_sharpen", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> lensCenterX = new KeyframeChannel<>("lens_center_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> lensCenterY = new KeyframeChannel<>("lens_center_y", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> radialBlur = new KeyframeChannel<>("radialBlur", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> radialBlurCenterX = new KeyframeChannel<>("radial_blur_center_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> radialBlurCenterY = new KeyframeChannel<>("radial_blur_center_y", KeyframeFactories.DOUBLE);

    public final ValuePoint radialBlurCenter = new ValuePoint("radial_blur_center", new Point(DEFAULT_RADIAL_BLUR_CENTER_X, DEFAULT_RADIAL_BLUR_CENTER_Y, 0D));

    /* Chromatic Aberration */
    public final KeyframeChannel<Double> chromaticAberration = new KeyframeChannel<>("chromatic_aberration", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> chromaticAberrationCenterX = new KeyframeChannel<>("chromatic_aberration_center_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> chromaticAberrationCenterY = new KeyframeChannel<>("chromatic_aberration_center_y", KeyframeFactories.DOUBLE);

    /* Atmosphere & Environment */
    public final KeyframeChannel<Double> rain = new KeyframeChannel<>("rain", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> dust = new KeyframeChannel<>("dust", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> lightLeak = new KeyframeChannel<>("lightLeak", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> lightLeakCenterX = new KeyframeChannel<>("light_leak_center_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> lightLeakCenterY = new KeyframeChannel<>("light_leak_center_y", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> heatStrength = new KeyframeChannel<>("heat_strength", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> heatSpeed = new KeyframeChannel<>("heat_speed", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> heatScale = new KeyframeChannel<>("heat_scale", KeyframeFactories.DOUBLE);

    /* Motion */
    public final KeyframeChannel<Double> motionBlur = new KeyframeChannel<>("motion_blur", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> motionTrail = new KeyframeChannel<>("motion_trail", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<?>[] channels;

    private final ColorEffect colorEffect = new ColorEffect();
    private final GrainEffect grainEffect = new GrainEffect();


    public static List<GrainEffect> getGrainEffects(ClipContext<?, ?> context)
    {
        return context.clipData.get("grainEffects", ArrayList::new);
    }


    private static float interpolateOrDefault(KeyframeChannel<Double> channel, float tick, double fallback)
    {
        return channel.isEmpty() ? (float) fallback : (float) (double) channel.interpolate(tick);
    }


    public CinematicClip()
    {
        this.channels = new KeyframeChannel<?>[]
        {
            /* Vintage & Retro */
            this.vintage,
            this.vhs,
            this.pixelation,

            /* Film Grain */
            this.grainStrength,
            this.grainSize,

            /* Lens & Optics */
            this.lensDistortion,
            this.lensDistanceFactor,
            this.lensRadius,
            this.lensHardness,
            this.lensSharpen,
            this.lensCenterX,
            this.lensCenterY,
            this.radialBlur,
            this.radialBlurCenterX,
            this.radialBlurCenterY,

            /* Chromatic Aberration */
            this.chromaticAberration,
            this.chromaticAberrationCenterX,
            this.chromaticAberrationCenterY,

            /* Atmosphere */
            this.rain,
            this.dust,
            this.lightLeak,
            this.lightLeakCenterX,
            this.lightLeakCenterY,
            this.heatStrength,
            this.heatSpeed,
            this.heatScale,

            /* Motion */
            this.motionBlur,
            this.motionTrail,
        };

        for (KeyframeChannel<?> channel : this.channels)
        {
            this.add(channel);
        }

        this.add(this.radialBlurCenter);
    }


    @Override
    public void fromData(BaseType data)
    {
        this.migrateLegacyData(data);
        super.fromData(data);
    }


    private void migrateLegacyData(BaseType data)
    {
        if (!(data instanceof MapType map))
        {
            return;
        }

        if (!map.has("chromatic_aberration") && map.has("aberration"))
        {
            map.put("chromatic_aberration", map.get("aberration"));
            map.remove("aberration");
        }

        if (!map.has("chromatic_aberration_center_x") && map.has("aberration_center_x"))
        {
            map.put("chromatic_aberration_center_x", map.get("aberration_center_x"));
            map.remove("aberration_center_x");
        }

        if (!map.has("radial_blur_center") && map.has("radial_blur_center_x") && map.has("radial_blur_center_y"))
        {
            MapType centerMap = new MapType();

            centerMap.putDouble("x", map.getDouble("radial_blur_center_x"));
            centerMap.putDouble("y", map.getDouble("radial_blur_center_y"));
            centerMap.putDouble("z", 0D);
            map.put("radial_blur_center", centerMap);
        }

        if (!map.has("chromatic_aberration_center_y") && map.has("aberration_center_y"))
        {
            map.put("chromatic_aberration_center_y", map.get("aberration_center_y"));
            map.remove("aberration_center_y");
        }

        if (map.has("lens_radius") && map.get("lens_radius") instanceof MapType radiusMap)
        {
            String type = radiusMap.getString("type");

            if ("double".equals(type) || "float".equals(type) || "integer".equals(type))
            {
                radiusMap.putString("type", "lens_radius_settings");
            }
        }
    }


    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        float t = context.relativeTick + context.transition;
        float factor = this.envelope.factorEnabled(this.duration.get(), t);

        this.colorEffect.reset();

        /* 1. Film Grain */
        float gStr = (this.grainStrength.isEmpty() ? 0F : (float) (double) this.grainStrength.interpolate(t)) * 0.03F;

        if (gStr != 0F)
        {
            float gSize = this.grainSize.isEmpty() ? 1F : (float) (double) this.grainSize.interpolate(t) * 0.25F;

            this.grainEffect.strength = gStr * factor;
            this.grainEffect.size = Math.max(0.25F, gSize);
            this.grainEffect.renderOrder = context.count;
            this.grainEffect.layer = this.layer.get();

            getGrainEffects(context).add(this.grainEffect);
        }

        /* 2. Cinematic Shader Effects */
        float ca = (this.chromaticAberration.isEmpty() ? 0F : (float) (double) this.chromaticAberration.interpolate(t)) * 0.05F;
        float caCX = interpolateOrDefault(this.chromaticAberrationCenterX, t, DEFAULT_CHROMATIC_CENTER_X);
        float caCY = interpolateOrDefault(this.chromaticAberrationCenterY, t, DEFAULT_CHROMATIC_CENTER_Y);
        float vh = (this.vhs.isEmpty() ? 0F : (float) (double) this.vhs.interpolate(t)) * 0.15F;
        float ld = (this.lensDistortion.isEmpty() ? 0F : (float) (double) this.lensDistortion.interpolate(t)) * 0.20F;
        float ldf = this.lensDistanceFactor.isEmpty() ? (float) DEFAULT_LENS_DISTANCE_FACTOR : (float) (double) this.lensDistanceFactor.interpolate(t);
        LensRadiusSettings radiusSettings = this.lensRadius.isEmpty()
            ? DEFAULT_LENS_RADIUS_SETTINGS
            : this.lensRadius.interpolate(t);
        float lh = this.lensHardness.isEmpty() ? (float) DEFAULT_LENS_HARDNESS : (float) (double) this.lensHardness.interpolate(t);
        float ls = this.lensSharpen.isEmpty() ? (float) DEFAULT_LENS_SHARPEN : (float) (double) this.lensSharpen.interpolate(t);
        float vt = (this.vintage.isEmpty() ? 0F : (float) (double) this.vintage.interpolate(t)) * 0.10F;
        float rb = (this.radialBlur.isEmpty() ? 0F : (float) (double) this.radialBlur.interpolate(t)) * 0.08F;
        float rn = (this.rain.isEmpty() ? 0F : (float) (double) this.rain.interpolate(t)) * 0.10F;
        float ds = (this.dust.isEmpty() ? 0F : (float) (double) this.dust.interpolate(t)) * 0.10F;
        float ll = (this.lightLeak.isEmpty() ? 0F : (float) (double) this.lightLeak.interpolate(t)) * 0.10F;
        float hs = (this.heatStrength.isEmpty() ? 0F : (float) (double) this.heatStrength.interpolate(t)) * 0.25F;
        float hsp = (this.heatSpeed.isEmpty() ? 1F : (float) (double) this.heatSpeed.interpolate(t)) * 0.25F;
        float hsc = (this.heatScale.isEmpty() ? 1F : (float) (double) this.heatScale.interpolate(t)) * 0.25F;
        float px = (this.pixelation.isEmpty() ? 0F : (float) (double) this.pixelation.interpolate(t));
        float mb = (this.motionBlur.isEmpty() ? 0F : (float) (double) this.motionBlur.interpolate(t)) * 0.10F;
        float mt = (this.motionTrail.isEmpty() ? 0F : (float) (double) this.motionTrail.interpolate(t)) * 0.10F;
        float lensCX = interpolateOrDefault(this.lensCenterX, t, DEFAULT_LENS_CENTER_X);
        float lensCY = interpolateOrDefault(this.lensCenterY, t, DEFAULT_LENS_CENTER_Y);
        float rbCX = interpolateOrDefault(this.radialBlurCenterX, t, this.radialBlurCenter.get().x);
        float rbCY = interpolateOrDefault(this.radialBlurCenterY, t, this.radialBlurCenter.get().y);
        float llCX = interpolateOrDefault(this.lightLeakCenterX, t, DEFAULT_LIGHT_LEAK_CENTER_X);
        float llCY = interpolateOrDefault(this.lightLeakCenterY, t, DEFAULT_LIGHT_LEAK_CENTER_Y);
        float lens = ld * factor;
        float radiusX = Math.max(0F, radiusSettings == null ? DEFAULT_LENS_RADIUS : radiusSettings.x);
        float radiusY = Math.max(0F, radiusSettings == null ? DEFAULT_LENS_RADIUS : radiusSettings.y);
        float hardness = Math.max(0F, Math.min(1F, lh));

        if (lens > 1.0e-6F && Math.abs(ldf) > 1.0e-6F)
        {
            float distance = LensDistortionOverscan.framingDistanceOffset(lens, radiusX, radiusY, hardness) * ldf;

            if (Math.abs(distance) > 1.0e-6F)
            {
                Vector3f rotation = Matrices.rotation(
                    MathUtils.toRad(position.angle.pitch),
                    MathUtils.toRad(-position.angle.yaw - 180)
                );

                position.point.x += rotation.x * distance;
                position.point.y += rotation.y * distance;
                position.point.z += rotation.z * distance;
            }
        }

        if (ca != 0F || vh != 0F || ld != 0F || vt != 0F || rb != 0F || rn != 0F || ds != 0F || ll != 0F || hs != 0F || px != 0F || mb != 0F || mt != 0F)
        {
            this.colorEffect.hasCinematic = true;
            this.colorEffect.chromaticAberration = ca * factor;
            this.colorEffect.chromaticAberrationCenterX = caCX;
            this.colorEffect.chromaticAberrationCenterY = caCY;
            this.colorEffect.vhs = vh * factor;
            this.colorEffect.lensDistortion = lens;
            this.colorEffect.lensRadiusX = radiusX;
            this.colorEffect.lensRadiusY = radiusY;
            this.colorEffect.lensHardness = hardness;
            this.colorEffect.lensCenterX = lensCX;
            this.colorEffect.lensCenterY = lensCY;
            this.colorEffect.lensSharpen = ls * 0.20F * factor;
            this.colorEffect.vintage = vt * factor;
            this.colorEffect.radialBlur = rb * factor;
            this.colorEffect.radialBlurCenterX = rbCX;
            this.colorEffect.radialBlurCenterY = rbCY;
            this.colorEffect.rain = rn * factor;
            this.colorEffect.dust = ds * factor;
            this.colorEffect.lightLeak = ll * factor;
            this.colorEffect.lightLeakCenterX = llCX;
            this.colorEffect.lightLeakCenterY = llCY;
            this.colorEffect.heatStrength = hs * factor;
            this.colorEffect.heatSpeed = hsp * factor;
            this.colorEffect.heatScale = hsc * factor;
            this.colorEffect.pixelation = px * factor;
            this.colorEffect.motionBlur = mb * factor;
            this.colorEffect.motionTrail = mt * factor;
            this.colorEffect.time = t / 20.0F;
            this.colorEffect.layer = this.layer.get();
            this.colorEffect.renderOrder = context.count;

            ColorClip.getEffects(context).add(this.colorEffect);
        }
    }


    @Override
    protected Clip create()
    {
        return new CinematicClip();
    }
}
