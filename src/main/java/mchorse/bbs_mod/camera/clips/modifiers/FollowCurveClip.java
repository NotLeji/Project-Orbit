package mchorse.bbs_mod.camera.clips.modifiers;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Camera modifier that rides the camera along a {@link mchorse.bbs_mod.forms.forms.CurveForm} actor.
 */
public class FollowCurveClip extends EntityClip
{
    public final KeyframeChannel<Double> progress = new KeyframeChannel<>("progress", KeyframeFactories.DOUBLE);
    public final ValueBoolean align = new ValueBoolean("align", true);


    public FollowCurveClip()
    {
        super();

        this.add(this.progress);
        this.add(this.align);
    }


    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        /* Client subclass handles camera positioning. */
    }


    @Override
    protected Clip create()
    {
        return new FollowCurveClip();
    }
}
