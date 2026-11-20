package mchorse.bbs_mod.pov.data;

import mchorse.bbs_mod.utils.clips.ClipFactory;
import mchorse.bbs_mod.utils.clips.Clips;

/**
 * Dedicated POV action clip timeline on a {@link mchorse.bbs_mod.film.replays.Replay}.
 */
public class RecordedPovActions extends Clips
{
    public static final ClipFactory FACTORY = new ClipFactory();


    public RecordedPovActions()
    {
        super("pov_actions", FACTORY);
    }
}
