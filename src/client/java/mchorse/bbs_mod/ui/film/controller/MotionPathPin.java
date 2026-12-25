package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.film.ProjectTarget;
import mchorse.bbs_mod.film.replays.Character;

/**
 * Which replay's motion path stays on screen when the selection moves on. Without a pin the
 * path follows whatever is selected, which is exactly wrong while lining one actor up against
 * another's route.
 */
public class MotionPathPin
{
    private final UIProjectController controller;

    public MotionPathPin(UIProjectController controller)
    {
        this.controller = controller;
    }

    private Character pinnedReplay;
    private ProjectTarget pinnedTarget = ProjectTarget.NONE;

    public boolean isPinned()
    {
        if (this.pinnedReplay != null && this.controller.panel.getData() != null && !this.controller.panel.getData().replays.getList().contains(this.pinnedReplay))
        {
            this.unpin();
        }

        return this.pinnedReplay != null;
    }

    /** Pin the currently selected replay and target so its motion path stays shown. */
    public void pin()
    {
        Character replay = this.controller.getReplay();

        this.pinnedReplay = replay;
        this.pinnedTarget = replay == null ? ProjectTarget.NONE : this.controller.getEditTarget();
    }

    public void unpin()
    {
        this.pinnedReplay = null;
        this.pinnedTarget = ProjectTarget.NONE;
    }

    public void toggle()
    {
        if (this.isPinned())
        {
            this.unpin();
        }
        else
        {
            this.pin();
        }
    }

    /** The pinned replay, or null when the path should follow the selection. */
    public Character getReplay()
    {
        return this.pinnedReplay;
    }

    /** What the pin was taken on, so the path keeps tracking the same point of the actor. */
    public ProjectTarget getTarget()
    {
        return this.pinnedTarget;
    }
}
