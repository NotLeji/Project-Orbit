package mchorse.bbs_mod.ui.pov;

import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/**
 * Keyframe property editor for {@code pov_hand_model}, reusing the model picker button UI.
 */
public class UIModelKeyframeFactory extends mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIModelKeyframeFactory
{
    public static final String MODEL_PROPERTY = "pov_hand_model";

    private static boolean registered;


    /**
     * Registers {@link #MODEL_PROPERTY} in {@link UIKeyframeFactory} once.
     */
    public static void register()
    {
        if (registered)
        {
            return;
        }

        registered = true;
        UIKeyframeFactory.registerProperty(MODEL_PROPERTY, UIModelKeyframeFactory::new);
    }


    public UIModelKeyframeFactory(Keyframe<String> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);
    }
}
