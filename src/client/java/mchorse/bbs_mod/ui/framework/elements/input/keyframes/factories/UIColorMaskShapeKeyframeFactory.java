package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.camera.clips.screen.ColorMaskShapeData;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/**
 * Keyframe editor widget for {@link ColorMaskShapeData}.
 * Vertex editing is performed interactively in the film preview via {@code UIColorMaskGizmo}.
 */
public class UIColorMaskShapeKeyframeFactory extends UIKeyframeFactory<ColorMaskShapeData>
{
    private UILabel info;


    public UIColorMaskShapeKeyframeFactory(Keyframe<ColorMaskShapeData> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.info = UI.label(IKey.raw("4 control points"));

        UIButton reset = new UIButton(IKey.raw("Reset Shape"), (b) ->
        {
            this.setValue(ColorMaskShapeData.createDefault());
            this.update();
        });

        this.scroll.add(this.info, reset);
        this.update();
    }


    @Override
    public void update()
    {
        super.update();

        ColorMaskShapeData value = this.getDisplayValue();
        int count = value == null ? 0 : value.getPoints().size();

        this.info.label = IKey.raw(count + " control points (edit in preview)");
    }
}
