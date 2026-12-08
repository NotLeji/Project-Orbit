package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.Map;

public class ImageOverlay
{
    public Link texture;
    public Placement placement;
    public int color;
    public boolean fullscreen;
    public boolean smooth;

    public Transform transform;
    public float factor;

    public final OverlayBox box = new OverlayBox();

    /* 3D Motion tracking */
    public boolean trackEnabled;
    public SubtitleTrackMode trackMode = SubtitleTrackMode.ACTOR;
    public String trackTarget = "";
    public String trackGroup = "";
    public final Point trackOffset = new Point(0D, 2D, 0D);
    public boolean trackScaleByDistance;
    public float trackReferenceDistance = 8F;
    public float subTick;
    public Map<String, IEntity> entities;

    /* Behind object (scene depth occlusion) */
    public boolean behindObject;
    public float behindDepth = 10F;
    public boolean behindUseTrackDepth;
    public float behindDepthBias = 0.25F;
    public float behindSoftness = 0.15F;


    public void update(Link texture, Placement placement, int color, boolean fullscreen, boolean smooth)
    {
        this.texture = texture;
        this.placement = placement;
        this.color = color;
        this.fullscreen = fullscreen;
        this.smooth = smooth;
    }


    public void updateTransform(Transform transform, float factor)
    {
        this.transform = transform;
        this.factor = factor;
    }


    public void updateTracking(
        boolean enabled,
        SubtitleTrackMode mode,
        String target,
        String group,
        Point offset,
        boolean scaleByDistance,
        float referenceDistance,
        float subTick,
        Map<String, IEntity> entities
    )
    {
        this.trackEnabled = enabled;
        this.trackMode = mode;
        this.trackTarget = target == null ? "" : target;
        this.trackGroup = group == null ? "" : group;

        if (offset != null)
        {
            this.trackOffset.set(offset.x, offset.y, offset.z);
        }
        else
        {
            this.trackOffset.set(0D, 0D, 0D);
        }

        this.trackScaleByDistance = scaleByDistance;
        this.trackReferenceDistance = referenceDistance;
        this.subTick = subTick;
        this.entities = entities;
    }


    public void updateBehindObject(boolean enabled, float depth, boolean useTrackDepth, float bias, float softness)
    {
        this.behindObject = enabled;
        this.behindDepth = depth;
        this.behindUseTrackDepth = useTrackDepth;
        this.behindDepthBias = bias;
        this.behindSoftness = softness;
    }
}
