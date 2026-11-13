package mchorse.bbs_mod.vfx.blend;

import java.util.Collections;
import java.util.Set;

/**
 * Active set of bones to hide during a model render for per-bone blend isolation.
 */
public final class VfxBlendBoneState
{
    public static boolean active;
    public static Set<String> hide = Collections.emptySet();


    private VfxBlendBoneState()
    {}


    public static void begin(Set<String> hide)
    {
        VfxBlendBoneState.active = true;
        VfxBlendBoneState.hide = hide;
    }


    public static void end()
    {
        VfxBlendBoneState.active = false;
        VfxBlendBoneState.hide = Collections.emptySet();
    }
}
