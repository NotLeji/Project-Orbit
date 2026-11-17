package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import org.joml.Vector3f;

/**
 * Camera clip for lens distortion, framing overscan compensation, and chromatic aberration.
 */
public class LensOpticsClip extends CameraClip
{
    public static final double DEFAULT_CENTER_X = 0.5D;
    public static final double DEFAULT_CENTER_Y = 0.5D;
    public static final double DEFAULT_HARDNESS = 1D;
    public static final double DEFAULT_SHARPEN = 1D;
    public static final double DEFAULT_RADIUS = 1D;

    public final ValueDouble distortion = new ValueDouble("distortion", 0D, -5D, 5D);
    public final ValueDouble distanceFactor = new ValueDouble("distanceFactor", 0D, -5D, 5D);
    public final ValueDouble radiusX = new ValueDouble("radiusX", DEFAULT_RADIUS, 0D, 5D);
    public final ValueDouble radiusY = new ValueDouble("radiusY", DEFAULT_RADIUS, 0D, 5D);
    public final ValueDouble hardness = new ValueDouble("hardness", DEFAULT_HARDNESS, 0D, 1D);
    public final ValueDouble sharpen = new ValueDouble("sharpen", DEFAULT_SHARPEN, -5D, 5D);
    public final ValuePoint center = new ValuePoint("center", new Point(DEFAULT_CENTER_X, DEFAULT_CENTER_Y, 0D));

    public final ValueDouble chromaticStrength = new ValueDouble("chromaticStrength", 0D, -10D, 10D);
    public final ValuePoint chromaticCenter = new ValuePoint("chromaticCenter", new Point(DEFAULT_CENTER_X, DEFAULT_CENTER_Y, 0D));

    public final KeyframeChannel<Double> distortionChannel = new KeyframeChannel<>("lensDistortion", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> distanceFactorChannel = new KeyframeChannel<>("lens_distance_factor", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<LensRadiusSettings> radiusChannel = new KeyframeChannel<>("lens_radius", KeyframeFactories.LENS_RADIUS_SETTINGS);
    public final KeyframeChannel<Double> hardnessChannel = new KeyframeChannel<>("lens_hardness", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> sharpenChannel = new KeyframeChannel<>("lens_sharpen", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> centerXChannel = new KeyframeChannel<>("lens_center_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> centerYChannel = new KeyframeChannel<>("lens_center_y", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> chromaticStrengthChannel = new KeyframeChannel<>("chromatic_aberration", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> chromaticCenterXChannel = new KeyframeChannel<>("chromatic_aberration_center_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> chromaticCenterYChannel = new KeyframeChannel<>("chromatic_aberration_center_y", KeyframeFactories.DOUBLE);

    public final KeyframeChannel<?>[] channels;
    public final ValueGroup channelsGroup = new ValueGroup("channels");

    private final ColorEffect colorEffect = new ColorEffect();


    public LensOpticsClip()
    {
        this.channels = new KeyframeChannel<?>[]
        {
            this.distortionChannel,
            this.distanceFactorChannel,
            this.radiusChannel,
            this.hardnessChannel,
            this.sharpenChannel,
            this.centerXChannel,
            this.centerYChannel,
            this.chromaticStrengthChannel,
            this.chromaticCenterXChannel,
            this.chromaticCenterYChannel
        };

        this.add(this.distortion);
        this.add(this.distanceFactor);
        this.add(this.radiusX);
        this.add(this.radiusY);
        this.add(this.hardness);
        this.add(this.sharpen);
        this.add(this.center);
        this.add(this.chromaticStrength);
        this.add(this.chromaticCenter);

        for (KeyframeChannel<?> channel : this.channels)
        {
            this.channelsGroup.add(channel);
        }

        this.add(this.channelsGroup);
    }


    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);
        ScreenClipUtils.loadRootChannels(data, this.channels);
    }


    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        float t = context.relativeTick + context.transition;
        float factor = this.envelope.factorEnabled(this.duration.get(), t);

        this.colorEffect.reset();

        float ld = ScreenClipUtils.resolve(this.distortion, this.distortionChannel, t) * 0.20F;
        float ldf = ScreenClipUtils.resolve(this.distanceFactor, this.distanceFactorChannel, t);
        float radX = (float) (double) this.radiusX.get();
        float radY = (float) (double) this.radiusY.get();

        if (!this.radiusChannel.isEmpty())
        {
            LensRadiusSettings settings = this.radiusChannel.interpolate(t);
            float baseX = settings == null ? 1F : settings.x;
            float baseY = settings == null ? 1F : settings.y;

            radX = (float) (this.radiusX.get() - DEFAULT_RADIUS) + baseX;
            radY = (float) (this.radiusY.get() - DEFAULT_RADIUS) + baseY;
        }

        radX = Math.max(0F, radX);
        radY = Math.max(0F, radY);

        float lh = Math.max(0F, Math.min(1F, ScreenClipUtils.resolve(this.hardness, DEFAULT_HARDNESS, this.hardnessChannel, t)));
        float ls = ScreenClipUtils.resolve(this.sharpen, DEFAULT_SHARPEN, this.sharpenChannel, t);
        float lensCX = ScreenClipUtils.resolvePointX(this.center, DEFAULT_CENTER_X, this.centerXChannel, t);
        float lensCY = ScreenClipUtils.resolvePointY(this.center, DEFAULT_CENTER_Y, this.centerYChannel, t);

        float ca = ScreenClipUtils.resolve(this.chromaticStrength, this.chromaticStrengthChannel, t) * 0.05F;
        float caCX = ScreenClipUtils.resolvePointX(this.chromaticCenter, DEFAULT_CENTER_X, this.chromaticCenterXChannel, t);
        float caCY = ScreenClipUtils.resolvePointY(this.chromaticCenter, DEFAULT_CENTER_Y, this.chromaticCenterYChannel, t);
        float lens = ld * factor;

        if (lens > 1.0e-6F && Math.abs(ldf) > 1.0e-6F)
        {
            float distance = LensDistortionOverscan.framingDistanceOffset(lens, radX, radY, lh) * ldf;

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

        if (ca != 0F || ld != 0F)
        {
            this.colorEffect.hasCinematic = true;
            this.colorEffect.chromaticAberration = ca * factor;
            this.colorEffect.chromaticAberrationCenterX = caCX;
            this.colorEffect.chromaticAberrationCenterY = caCY;
            this.colorEffect.lensDistortion = lens;
            this.colorEffect.lensRadiusX = radX;
            this.colorEffect.lensRadiusY = radY;
            this.colorEffect.lensHardness = lh;
            this.colorEffect.lensCenterX = lensCX;
            this.colorEffect.lensCenterY = lensCY;
            this.colorEffect.lensSharpen = ls * 0.20F * factor;
            this.colorEffect.time = t / 20.0F;
            this.colorEffect.layer = this.layer.get();
            this.colorEffect.renderOrder = context.count;

            ColorClip.getEffects(context).add(this.colorEffect);
        }
    }


    @Override
    protected Clip create()
    {
        return new LensOpticsClip();
    }
}
