package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.Map;

public class Subtitle
{
    public String label = "";
    public Placement placement;
    public int color;
    public boolean textShadow;
    public int backgroundColor;
    public float backgroundOffset;
    public float shadow;
    public boolean shadowOpaque;

    public Transform transform;
    public float factor;

    public final OverlayBox box = new OverlayBox();

    public int lineHeight;
    public int maxWidth;

    public Link image;
    public boolean imageRight;
    public float imageScale;

    public Link font;
    public int fontSize;

    /* Timing for animations & effects */
    public float timeTicks;
    public float relativeTick;
    public float subTick;
    public int clipDuration;

    /* Transitions */
    public SubtitleTransitionType transitionIn = SubtitleTransitionType.NONE;
    public SubtitleTransitionType transitionOut = SubtitleTransitionType.NONE;
    public float transitionInDuration = 10F;
    public float transitionOutDuration = 10F;
    public float transitionDistance = 80F;

    /* Continuous per-character motion */
    public SubtitleMotionType motionType = SubtitleMotionType.NONE;
    public float motionAmplitude = 4F;
    public float motionSpeed = 1F;
    public float motionFrequency = 0.6F;

    /* Shader text styles & blur */
    public SubtitleStyleType styleType = SubtitleStyleType.NONE;
    public float styleIntensity = 1F;
    public float styleSpeed = 1F;
    public int styleColor = Colors.setA(0x00FFFF, 1F);
    public float blurAmount = 0F;

    /* Text behind object (scene depth occlusion) */
    public boolean behindObject;
    public float behindDepth = 10F;
    public boolean behindUseTrackDepth;
    public float behindDepthBias = 0.25F;
    public float behindSoftness = 0.15F;

    /* 3D Motion tracking */
    public boolean trackEnabled;
    public SubtitleTrackMode trackMode = SubtitleTrackMode.ACTOR;
    public String trackTarget = "";
    public String trackGroup = "";
    public final Point trackOffset = new Point(0D, 2D, 0D);
    public boolean trackScaleByDistance;
    public float trackReferenceDistance = 8F;
    public Map<String, IEntity> entities;


    public void update(String label, Placement placement, int color, boolean textShadow)
    {
        this.label = label;
        this.placement = placement;
        this.color = color;
        this.textShadow = textShadow;
    }


    public void updateBackground(int backgroundColor, float backgroundOffset, float shadow, boolean shadowOpaque)
    {
        this.backgroundColor = backgroundColor;
        this.backgroundOffset = backgroundOffset;
        this.shadow = shadow;
        this.shadowOpaque = shadowOpaque;
    }


    public void updateTransform(Transform transform, float factor)
    {
        this.transform = transform;
        this.factor = factor;
    }


    public void updateConstraints(int lineHeight, int maxWidth)
    {
        this.lineHeight = lineHeight;
        this.maxWidth = maxWidth;
    }


    public void updateFont(Link font, int fontSize)
    {
        this.font = font;
        this.fontSize = fontSize;
    }


    public void updateImage(Link image, boolean imageRight, float imageScale)
    {
        this.image = image;
        this.imageRight = imageRight;
        this.imageScale = imageScale;
    }


    public void updateTiming(float timeTicks, float relativeTick, float subTick, int clipDuration)
    {
        this.timeTicks = timeTicks;
        this.relativeTick = relativeTick;
        this.subTick = subTick;
        this.clipDuration = clipDuration;
    }


    public void updateTransitions(SubtitleTransitionType inType, float inDuration, SubtitleTransitionType outType, float outDuration, float distance)
    {
        this.transitionIn = inType;
        this.transitionInDuration = inDuration;
        this.transitionOut = outType;
        this.transitionOutDuration = outDuration;
        this.transitionDistance = distance;
    }


    public void updateMotion(SubtitleMotionType type, float amplitude, float speed, float frequency)
    {
        this.motionType = type;
        this.motionAmplitude = amplitude;
        this.motionSpeed = speed;
        this.motionFrequency = frequency;
    }


    public void updateStyle(SubtitleStyleType type, float intensity, float speed, int color, float blurAmount)
    {
        this.styleType = type;
        this.styleIntensity = intensity;
        this.styleSpeed = speed;
        this.styleColor = color;
        this.blurAmount = blurAmount;
    }


    public void updateBehindObject(boolean enabled, float depth, boolean useTrackDepth, float bias, float softness)
    {
        this.behindObject = enabled;
        this.behindDepth = depth;
        this.behindUseTrackDepth = useTrackDepth;
        this.behindDepthBias = bias;
        this.behindSoftness = softness;
    }


    public void updateTracking(boolean enabled, SubtitleTrackMode mode, String target, String group, Point offset, boolean scaleByDistance, float referenceDistance, Map<String, IEntity> entities)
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
        this.entities = entities;
    }
}
