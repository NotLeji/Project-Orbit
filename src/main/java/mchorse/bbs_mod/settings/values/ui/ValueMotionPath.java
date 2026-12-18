package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/**
 * The film editor's motion path overlay settings, edited through the preview's
 * motion path button (see the onion skin feature it mirrors). Drawn by
 * {@link mchorse.bbs_mod.ui.film.controller.MotionPath} in the primary color.
 */
public class ValueMotionPath extends ValueGroup
{
    public final ValueBoolean enabled = new ValueBoolean("enabled", false);

    /* A dot on every tick */
    public final ValueBoolean frames = new ValueBoolean("frames", false);
    public final ValueFloat frameSize = new ValueFloat("frame_size", 0.005F, 0.005F, 0.5F);

    /* A marker on every position keyframe */
    public final ValueBoolean keyframes = new ValueBoolean("keyframes", true);
    public final ValueFloat keyframeSize = new ValueFloat("keyframe_size", 0.03F, 0.005F, 0.5F);
    public final ValueInt keyframeColor = new ValueInt("keyframe_color", 0xffffffff);

    /* A highlight on the current frame */
    public final ValueBoolean current = new ValueBoolean("current", true);
    public final ValueFloat currentSize = new ValueFloat("current_size", 0.025F, 0.005F, 0.5F);
    public final ValueInt currentColor = new ValueInt("current_color", 0xffff9e3d);

    /* Limit the path to a window around the current frame */
    public final ValueBoolean aroundCurrent = new ValueBoolean("around_current", false);
    public final ValueInt before = new ValueInt("before", 20, 1, 1000);
    public final ValueInt after = new ValueInt("after", 20, 1, 1000);


    public ValueMotionPath(String id)
    {
        super(id);

        this.add(this.enabled);
        this.add(this.frames);
        this.add(this.frameSize);
        this.add(this.keyframes);
        this.add(this.keyframeSize);
        this.add(this.keyframeColor);
        this.add(this.current);
        this.add(this.currentSize);
        this.add(this.currentColor);
        this.add(this.aroundCurrent);
        this.add(this.before);
        this.add(this.after);
    }
}
