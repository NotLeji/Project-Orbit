package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.clips.IPlaceableClip;
import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValuePoint;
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

public class ImageClip extends CameraClip implements IPlaceableClip
{
    public ValueLink texture = new ValueLink("texture", null);
    public ValuePlacement placement = new ValuePlacement("placement", new Placement());
    public ValueInt color = new ValueInt("color", Colors.WHITE);
    public ValueBoolean fullscreen = new ValueBoolean("fullscreen", false);
    public ValueBoolean smooth = new ValueBoolean("smooth", true);
    public ValueTransform transform = new ValueTransform("transform", new Transform());

    /* 3D Motion tracking */
    public ValueBoolean trackEnabled = new ValueBoolean("trackEnabled", false);
    public ValueInt trackMode = new ValueInt("trackMode", 0, 0, SubtitleTrackMode.values().length - 1);
    public ValueString trackTarget = new ValueString("trackTarget", "");
    public ValueString trackGroup = new ValueString("trackGroup", "");
    public ValuePoint trackOffset = new ValuePoint("trackOffset", new Point(0D, 2D, 0D));
    public ValueBoolean trackScaleByDistance = new ValueBoolean("trackScaleByDistance", false);
    public ValueFloat trackReferenceDistance = new ValueFloat("trackReferenceDistance", 8F, 0.5F, 256F);

    /* Behind object (scene depth occlusion) */
    public ValueBoolean behindObject = new ValueBoolean("behindObject", false);
    public ValueFloat behindDepth = new ValueFloat("behindDepth", 10F, 0.05F, 512F);
    public ValueBoolean behindUseTrackDepth = new ValueBoolean("behindUseTrackDepth", false);
    public ValueFloat behindDepthBias = new ValueFloat("behindDepthBias", 0.25F, -64F, 64F);
    public ValueFloat behindSoftness = new ValueFloat("behindSoftness", 0.15F, 0F, 10F);

    private ImageOverlay image = new ImageOverlay();


    public static List<ImageOverlay> getImages(ClipContext context)
    {
        return context.clipData.get("images", ArrayList::new);
    }


    public ImageClip()
    {
        this.add(this.texture);
        this.add(this.placement);
        this.add(this.color);
        this.add(this.fullscreen);
        this.add(this.smooth);
        this.add(this.transform);

        this.add(this.trackEnabled);
        this.add(this.trackMode);
        this.add(this.trackTarget);
        this.add(this.trackGroup);
        this.add(this.trackOffset);
        this.add(this.trackScaleByDistance);
        this.add(this.trackReferenceDistance);

        this.add(this.behindObject);
        this.add(this.behindDepth);
        this.add(this.behindUseTrackDepth);
        this.add(this.behindDepthBias);
        this.add(this.behindSoftness);
    }


    public ImageOverlay getOverlay()
    {
        return this.image;
    }


    @Override
    public ValuePlacement getPlacement()
    {
        /* Nothing to move while it covers the frame. */
        return this.fullscreen.get() ? null : this.placement;
    }


    @Override
    public OverlayBox getOverlayBox()
    {
        return this.image.box;
    }


    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        List<ImageOverlay> images = getImages(context);
        float factor = this.envelope.factorEnabled(this.duration.get(), context.relativeTick + context.transition);
        int color = Colors.setA(this.color.get(), factor * Colors.getA(this.color.get()));
        Map<String, IEntity> entities = context instanceof CameraClipContext cameraContext ? cameraContext.entities : null;

        this.image.update(this.texture.get(), this.placement.get(), color, this.fullscreen.get(), this.smooth.get());
        this.image.updateTransform(this.transform.get(), factor);
        this.image.updateTracking(
            this.trackEnabled.get(),
            SubtitleTrackMode.fromOrdinal(this.trackMode.get()),
            this.trackTarget.get(),
            this.trackGroup.get(),
            this.trackOffset.get(),
            this.trackScaleByDistance.get(),
            this.trackReferenceDistance.get(),
            context.transition,
            entities
        );
        this.image.updateBehindObject(
            this.behindObject.get(),
            this.behindDepth.get(),
            this.behindUseTrackDepth.get(),
            this.behindDepthBias.get(),
            this.behindSoftness.get()
        );
        images.add(this.image);
    }


    @Override
    protected Clip create()
    {
        return new ImageClip();
    }
}
