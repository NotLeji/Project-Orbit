package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.clips.IPlaceableClip;
import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValuePlacement;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class SubtitleClip extends CameraClip implements IPlaceableClip
{
    /** Old subtitles scaled their text 10x by default; in frame units that's 20. */
    public static final float DEFAULT_SCALE = 20F;

    public ValuePlacement placement = new ValuePlacement("placement", new Placement(DEFAULT_SCALE));
    public ValueInt color = new ValueInt("color", Colors.WHITE);
    public ValueBoolean textShadow = new ValueBoolean("textShadow", true);
    public ValueInt background = new ValueInt("background", 0);
    public ValueFloat backgroundOffset = new ValueFloat("backgroundOffset", 2F);
    public ValueFloat shadow = new ValueFloat("shadow", 0F);
    public ValueBoolean shadowOpaque = new ValueBoolean("shadowOpaque", false);
    public ValueTransform transform = new ValueTransform("transform", new Transform());
    /** 0 hands the spacing over to the font itself. */
    public ValueInt lineHeight = new ValueInt("lineHeight", 12);
    public ValueInt maxWidth = new ValueInt("maxWidth", 0);
    /* Font: a TrueType file in the assets, empty for Minecraft's own one */
    public ValueLink font = new ValueLink("font", null);
    public ValueInt fontSize = new ValueInt("fontSize", 9);
    public ValueLink image = new ValueLink("image", null);
    public ValueBoolean imageRight = new ValueBoolean("imageRight", true);
    public ValueFloat imageScale = new ValueFloat("imageScale", 1F);

    /* Transitions */
    public ValueInt transitionIn = new ValueInt("transitionIn", 0, 0, SubtitleTransitionType.values().length - 1);
    public ValueInt transitionOut = new ValueInt("transitionOut", 0, 0, SubtitleTransitionType.values().length - 1);
    public ValueFloat transitionInDuration = new ValueFloat("transitionInDuration", 10F, 0F, 200F);
    public ValueFloat transitionOutDuration = new ValueFloat("transitionOutDuration", 10F, 0F, 200F);
    public ValueFloat transitionDistance = new ValueFloat("transitionDistance", 80F, 0F, 1000F);

    /* Continuous per-character motion */
    public ValueInt motionType = new ValueInt("motionType", 0, 0, SubtitleMotionType.values().length - 1);
    public ValueFloat motionAmplitude = new ValueFloat("motionAmplitude", 4F, 0F, 100F);
    public ValueFloat motionSpeed = new ValueFloat("motionSpeed", 1F, 0F, 20F);
    public ValueFloat motionFrequency = new ValueFloat("motionFrequency", 0.6F, 0F, 10F);

    /* Shader text styles & blur */
    public ValueInt styleType = new ValueInt("styleType", 0, 0, SubtitleStyleType.values().length - 1);
    public ValueFloat styleIntensity = new ValueFloat("styleIntensity", 1F, 0F, 5F);
    public ValueFloat styleSpeed = new ValueFloat("styleSpeed", 1F, 0F, 20F);
    public ValueInt styleColor = new ValueInt("styleColor", Colors.setA(0x00FFFF, 1F));
    public ValueFloat blurAmount = new ValueFloat("blurAmount", 0F, 0F, SubtitleEffectMath.MAX_BLUR_RADIUS);

    /* Text behind object (scene depth occlusion) */
    public ValueBoolean behindObject = new ValueBoolean("behindObject", false);
    public ValueFloat behindDepth = new ValueFloat("behindDepth", 10F, 0.05F, 512F);
    public ValueBoolean behindUseTrackDepth = new ValueBoolean("behindUseTrackDepth", false);
    public ValueFloat behindDepthBias = new ValueFloat("behindDepthBias", 0.25F, -64F, 64F);
    public ValueFloat behindSoftness = new ValueFloat("behindSoftness", 0.15F, 0F, 10F);

    /* 3D Motion tracking */
    public ValueBoolean trackEnabled = new ValueBoolean("trackEnabled", false);
    public ValueInt trackMode = new ValueInt("trackMode", 0, 0, SubtitleTrackMode.values().length - 1);
    public ValueString trackTarget = new ValueString("trackTarget", "");
    public ValueString trackGroup = new ValueString("trackGroup", "");
    public ValuePoint trackOffset = new ValuePoint("trackOffset", new Point(0D, 2D, 0D));
    public ValueBoolean trackScaleByDistance = new ValueBoolean("trackScaleByDistance", false);
    public ValueFloat trackReferenceDistance = new ValueFloat("trackReferenceDistance", 8F, 0.5F, 256F);

    private Subtitle subtitle = new Subtitle();


    public static List<Subtitle> getSubtitles(ClipContext context)
    {
        return context.clipData.get("subtitles", ArrayList::new);
    }


    public SubtitleClip()
    {
        this.add(this.placement);
        this.add(this.color);
        this.add(this.textShadow);
        this.add(this.background);
        this.add(this.backgroundOffset);
        this.add(this.shadow);
        this.add(this.shadowOpaque);
        this.add(this.transform);
        this.add(this.lineHeight);
        this.add(this.maxWidth);
        this.add(this.font);
        this.add(this.fontSize);
        this.add(this.image);
        this.add(this.imageRight);
        this.add(this.imageScale);

        this.add(this.transitionIn);
        this.add(this.transitionOut);
        this.add(this.transitionInDuration);
        this.add(this.transitionOutDuration);
        this.add(this.transitionDistance);

        this.add(this.motionType);
        this.add(this.motionAmplitude);
        this.add(this.motionSpeed);
        this.add(this.motionFrequency);

        this.add(this.styleType);
        this.add(this.styleIntensity);
        this.add(this.styleSpeed);
        this.add(this.styleColor);
        this.add(this.blurAmount);

        this.add(this.behindObject);
        this.add(this.behindDepth);
        this.add(this.behindUseTrackDepth);
        this.add(this.behindDepthBias);
        this.add(this.behindSoftness);

        this.add(this.trackEnabled);
        this.add(this.trackMode);
        this.add(this.trackTarget);
        this.add(this.trackGroup);
        this.add(this.trackOffset);
        this.add(this.trackScaleByDistance);
        this.add(this.trackReferenceDistance);
    }


    public Subtitle getSubtitle()
    {
        return this.subtitle;
    }


    @Override
    public ValuePlacement getPlacement()
    {
        return this.placement;
    }


    @Override
    public OverlayBox getOverlayBox()
    {
        return this.subtitle.box;
    }


    /**
     * Subtitles used to carry flat half-framebuffer-pixel fields; their presence marks
     * pre-placement data that gets converted (values doubled - see {@link Placement#fromLegacy}),
     * the transform's translation included.
     */
    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        if (data.isMap() && (data.asMap().has("windowX") || data.asMap().has("x") || data.asMap().has("size")))
        {
            this.placement.set(Placement.fromLegacy(data.asMap(), "size", 10F));

            Transform transform = this.transform.get();

            transform.translate.x *= 2F;
            transform.translate.y *= 2F;
        }
    }


    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        List<Subtitle> subtitles = getSubtitles(context);
        float relativeTick = context.relativeTick + context.transition;
        float factor = this.envelope.factorEnabled(this.duration.get(), relativeTick);
        int color = Colors.setA(this.color.get(), factor * Colors.getA(this.color.get()));
        Map<String, IEntity> entities = context instanceof CameraClipContext cameraContext ? cameraContext.entities : null;

        this.subtitle.update(this.title.get(), this.placement.get(), color, this.textShadow.get());
        this.subtitle.updateBackground(this.background.get(), this.backgroundOffset.get(), this.shadow.get(), this.shadowOpaque.get());
        this.subtitle.updateTransform(this.transform.get(), factor);
        this.subtitle.updateConstraints(this.lineHeight.get(), this.maxWidth.get());
        this.subtitle.updateFont(this.font.get(), this.fontSize.get());
        this.subtitle.updateImage(this.image.get(), this.imageRight.get(), this.imageScale.get());
        this.subtitle.updateTiming(context.ticks + context.transition, relativeTick, context.transition, this.duration.get());
        this.subtitle.updateTransitions(
            SubtitleTransitionType.fromOrdinal(this.transitionIn.get()),
            this.transitionInDuration.get(),
            SubtitleTransitionType.fromOrdinal(this.transitionOut.get()),
            this.transitionOutDuration.get(),
            this.transitionDistance.get()
        );
        this.subtitle.updateMotion(
            SubtitleMotionType.fromOrdinal(this.motionType.get()),
            this.motionAmplitude.get(),
            this.motionSpeed.get(),
            this.motionFrequency.get()
        );
        this.subtitle.updateStyle(
            SubtitleStyleType.fromOrdinal(this.styleType.get()),
            this.styleIntensity.get(),
            this.styleSpeed.get(),
            this.styleColor.get(),
            this.blurAmount.get()
        );
        this.subtitle.updateBehindObject(
            this.behindObject.get(),
            this.behindDepth.get(),
            this.behindUseTrackDepth.get(),
            this.behindDepthBias.get(),
            this.behindSoftness.get()
        );
        this.subtitle.updateTracking(
            this.trackEnabled.get(),
            SubtitleTrackMode.fromOrdinal(this.trackMode.get()),
            this.trackTarget.get(),
            this.trackGroup.get(),
            this.trackOffset.get(),
            this.trackScaleByDistance.get(),
            this.trackReferenceDistance.get(),
            entities
        );
        subtitles.add(this.subtitle);
    }


    @Override
    protected Clip create()
    {
        return new SubtitleClip();
    }
}
