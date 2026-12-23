package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Distinct keyframe-factory instances for non-pose VFX channels.
 */
public final class VfxKeyframeFactories
{
    public static final BlendModeKeyframeFactory BLEND_MODE = new BlendModeKeyframeFactory();


    public static void register()
    {
        KeyframeFactories.FACTORIES.put("blend_mode", BLEND_MODE);
    }


    private VfxKeyframeFactories()
    {}
}
