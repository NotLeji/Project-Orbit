package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Extra bones whose motion paths are drawn next to the main one, per replay, for this session
 * only. Keyed by identity: replays compare equal by content, so two identical replays would
 * otherwise share their bones.
 */
public class MotionPathBones
{
    private final Map<Replay, List<String>> bones = new IdentityHashMap<>();


    private static boolean contains(Film film, Replay replay)
    {
        for (Replay other : film.replays.getList())
        {
            if (other == replay)
            {
                return true;
            }
        }

        return false;
    }


    public List<String> get(Replay replay)
    {
        List<String> list = this.bones.get(replay);

        return list == null ? Collections.emptyList() : list;
    }


    public void set(Replay replay, List<String> bones)
    {
        if (bones.isEmpty())
        {
            this.bones.remove(replay);
        }
        else
        {
            this.bones.put(replay, new ArrayList<>(bones));
        }
    }


    /** Forget the bones of replays that are no longer in {@code film}. */
    public void prune(Film film)
    {
        this.bones.keySet().removeIf((replay) -> film == null || !contains(film, replay));
    }
}
