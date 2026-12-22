package mchorse.bbs_mod.vfx.blend;

import java.util.Collections;
import java.util.Set;

/**
 * Active set of bones to hide during a model render for per-bone blend isolation.
 */
public final class BlendBoneState
{
    public static boolean active;
    public static Set<String> hide = Collections.emptySet();


    public static void begin(Set<String> hiddenBones)
    {
        active = true;
        hide = hiddenBones;
    }


    public static void end()
    {
        active = false;
        hide = Collections.emptySet();
    }


    private BlendBoneState()
    {}
}
