package mchorse.bbs_mod.ui.vfx;

import mchorse.bbs_mod.forms.vfx.BlendMode;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/**
 * Keyframe editor for the {@code blend_mode} channel: a dropdown of {@link BlendMode} names.
 */
public class UIBlendModeKeyframeFactory extends UIKeyframeFactory<Integer>
{
    private final UIButton button;


    public UIBlendModeKeyframeFactory(Keyframe<Integer> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.button = new UIButton(IKey.constant(label(keyframe.getValue())), (b) -> this.openPicker());
        this.scroll.add(this.button);
    }


    private static String label(Integer index)
    {
        return BlendMode.byIndex(index == null ? 0 : index).display;
    }


    private void openPicker()
    {
        UIListOverlayPanel overlay = new UIListOverlayPanel(IKey.constant("Blend mode"), (value) ->
        {
            int index = BlendMode.DISPLAY_NAMES.indexOf(value);

            if (index >= 0)
            {
                this.setValue(index);
                this.button.label = IKey.constant(value);
            }
        });

        overlay.addValues(BlendMode.DISPLAY_NAMES);
        overlay.setValue(label(this.keyframe.getValue()));

        UIOverlay.addOverlay(this.getContext(), overlay);
    }
}
