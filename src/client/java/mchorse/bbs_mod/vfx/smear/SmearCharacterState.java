package mchorse.bbs_mod.vfx.smear;

import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.entities.IEntity;

/**
 * Bridge from {@link mchorse.bbs_mod.film.BaseProjectController} to smear/destruction/impact renderers.
 */
public final class SmearCharacterState
{
    public static Character replay;
    public static IEntity entity;
    public static int baseTick;
    public static float transition;
    public static int replayIndex = -1;


    public static void begin(Character replayVal, IEntity entityVal, int baseTickVal, float transitionVal, int indexVal)
    {
        replay = replayVal;
        entity = entityVal;
        baseTick = baseTickVal;
        transition = transitionVal;
        replayIndex = indexVal;
    }


    public static void end()
    {
        replay = null;
        entity = null;
        baseTick = 0;
        transition = 0F;
        replayIndex = -1;
    }


    public static float time()
    {
        return baseTick + transition;
    }


    public static boolean has(IEntity e)
    {
        return replay != null && (entity == null || entity == e);
    }


    private SmearCharacterState()
    {}
}
