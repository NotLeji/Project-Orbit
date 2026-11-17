package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.camera.clips.screen.ColorCurveData;
import mchorse.bbs_mod.ui.framework.elements.input.color.UIColorCurves;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/**
 * Keyframe editor widget for {@link ColorCurveData}.
 */
public class UIColorCurveKeyframeFactory extends UIKeyframeFactory<ColorCurveData>
{
    private UIColorCurves curves;


    public UIColorCurveKeyframeFactory(Keyframe<ColorCurveData> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.curves = new UIColorCurves((data) -> this.setValue(data));
        this.scroll.add(this.curves);
        this.update();
    }


    @Override
    public void update()
    {
        super.update();

        if (!this.curves.isUserEditing())
        {
            ColorCurveData value = this.getDisplayValue();

            this.curves.setCurves(value == null ? new ColorCurveData() : value);
        }
    }
}
