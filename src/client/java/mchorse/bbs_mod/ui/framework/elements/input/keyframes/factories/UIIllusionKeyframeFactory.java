package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.forms.forms.utils.Illusion;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.function.Consumer;

public class UIIllusionKeyframeFactory extends UIKeyframeFactory<Illusion>
{
    private UIToggle enabled;
    private UITrackpad count;
    private UITrackpad spread;
    private UIToggle front;
    private UIToggle back;
    private UIToggle left;
    private UIToggle right;
    private UIToggle up;
    private UIToggle down;
    private UIToggle uniform;
    private UITrackpad spacing;
    private UITrackpad offset;
    private UITrackpad opacity;
    private UIToggle opacityUniform;
    private UIToggle invert;
    private UIToggle gradual;
    private UIToggle gradualInvert;
    private UIPropTransform illusionTransform;
    private UIToggle real;
    private UITrackpad delay;
    private UITrackpad distort;
    private UIToggle distortUniform;
    private UIToggle distortInvert;


    public UIIllusionKeyframeFactory(Keyframe<Illusion> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.enabled = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_ENABLED, (b) -> this.editKeyframe((il) -> il.enabled = b.getValue()));
        this.enabled.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_ENABLED_TOOLTIP);

        this.count = new UITrackpad((v) -> this.editKeyframe((il) -> il.count = v.intValue()));
        this.count.limit(0D).integer().tooltip(UIKeys.FORMS_EDITORS_ILLUSION_COUNT_TOOLTIP);

        this.spread = new UITrackpad((v) -> this.editKeyframe((il) -> il.spread = v.floatValue()));
        this.spread.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_SPREAD_TOOLTIP);

        this.front = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_FRONT, (b) -> this.toggleDirection(Illusion.FRONT, b.getValue()));
        this.back = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_BACK, (b) -> this.toggleDirection(Illusion.BACK, b.getValue()));
        this.left = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_LEFT, (b) -> this.toggleDirection(Illusion.LEFT, b.getValue()));
        this.right = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_RIGHT, (b) -> this.toggleDirection(Illusion.RIGHT, b.getValue()));
        this.up = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_UP, (b) -> this.toggleDirection(Illusion.UP, b.getValue()));
        this.down = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_DOWN, (b) -> this.toggleDirection(Illusion.DOWN, b.getValue()));

        this.uniform = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_UNIFORM, (b) -> this.editKeyframe((il) -> il.uniform = b.getValue()));
        this.uniform.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_UNIFORM_TOOLTIP);

        this.spacing = new UITrackpad((v) -> this.editKeyframe((il) -> il.spacing = v.floatValue()));
        this.spacing.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_SPACING_TOOLTIP);

        this.offset = new UITrackpad((v) -> this.editKeyframe((il) -> il.offset = v.floatValue()));
        this.offset.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_OFFSET_TOOLTIP);

        this.opacity = new UITrackpad((v) -> this.editKeyframe((il) -> il.opacity = v.floatValue() / 100F));
        this.opacity.limit(0D, 100D).tooltip(UIKeys.FORMS_EDITORS_ILLUSION_OPACITY_TOOLTIP);

        this.opacityUniform = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_OPACITY_UNIFORM, (b) -> this.editKeyframe((il) -> il.opacityUniform = b.getValue()));
        this.opacityUniform.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_OPACITY_UNIFORM_TOOLTIP);

        this.invert = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_INVERT, (b) -> this.editKeyframe((il) -> il.invert = b.getValue()));

        this.real = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_REAL, (b) -> this.editKeyframe((il) -> il.real = b.getValue()));
        this.real.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_REAL_TOOLTIP);

        this.delay = new UITrackpad((v) -> this.editKeyframe((il) -> il.delay = v.floatValue()));
        this.delay.limit(0D).tooltip(UIKeys.FORMS_EDITORS_ILLUSION_DELAY_TOOLTIP);

        this.distort = new UITrackpad((v) -> this.editKeyframe((il) -> il.distort = v.floatValue()));
        this.distort.limit(0D, 1D).tooltip(UIKeys.FORMS_EDITORS_ILLUSION_DISTORT_TOOLTIP);

        this.distortUniform = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_DISTORT_UNIFORM, (b) -> this.editKeyframe((il) -> il.distortUniform = b.getValue()));
        this.distortInvert = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_DISTORT_INVERT, (b) -> this.editKeyframe((il) -> il.distortInvert = b.getValue()));

        this.gradual = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_GRADUAL, (b) -> this.editKeyframe((il) -> il.gradual = b.getValue()));
        this.gradual.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_GRADUAL_TOOLTIP);

        this.gradualInvert = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_GRADUAL_INVERT, (b) -> this.editKeyframe((il) -> il.gradualInvert = b.getValue()));
        this.gradualInvert.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_GRADUAL_INVERT_TOOLTIP);

        this.illusionTransform = new UIPropTransform();
        this.illusionTransform.callbacks(null, () ->
        {
            if (this.keyframe != null && this.keyframe.getValue() != null)
            {
                this.editKeyframe((il) -> il.transform.copy(this.illusionTransform.getTransform()));
            }
        });

        UIElement fields = UI.column(5, 0,
            this.enabled,
            UI.labelRow(UIKeys.FORMS_EDITORS_ILLUSION_COUNT, this.count),
            UI.labelRow(UIKeys.FORMS_EDITORS_ILLUSION_SPREAD, this.spread),
            UI.row(this.front, this.back),
            UI.row(this.left, this.right),
            UI.row(this.up, this.down),
            this.uniform,
            UI.labelRow(UIKeys.FORMS_EDITORS_ILLUSION_SPACING, this.spacing),
            UI.labelRow(UIKeys.FORMS_EDITORS_ILLUSION_OFFSET, this.offset),
            UI.labelRow(UIKeys.FORMS_EDITORS_ILLUSION_OPACITY, this.opacity),
            UI.row(this.opacityUniform, this.invert),
            UI.labelRow(UIKeys.FORMS_EDITORS_ILLUSION_DELAY, this.delay),
            UI.labelRow(UIKeys.FORMS_EDITORS_ILLUSION_DISTORT, this.distort),
            UI.row(this.distortUniform, this.distortInvert),
            this.real,
            this.illusionTransform,
            UI.row(this.gradual, this.gradualInvert)
        );

        this.scroll.add(fields);
        this.updateKeyframe(keyframe);
    }


    private void editKeyframe(Consumer<Illusion> consumer)
    {
        if (this.keyframe != null && this.keyframe.getValue() != null)
        {
            Illusion copy = this.keyframe.getValue().copy();

            consumer.accept(copy);
            this.setValue(copy);
        }
    }


    private void toggleDirection(int bit, boolean enabled)
    {
        this.editKeyframe((il) -> il.directions = enabled ? il.directions | bit : il.directions & ~bit);
    }


    @Override
    public void update()
    {
        super.update();
        this.updateKeyframe(this.keyframe);
    }


    private void updateKeyframe(Keyframe<Illusion> keyframe)
    {
        if (keyframe == null || keyframe.getValue() == null)
        {
            return;
        }

        Illusion illusion = this.getDisplayValue();

        this.enabled.setValue(illusion.enabled);
        this.count.setValue(illusion.count);
        this.spread.setValue(illusion.spread);
        this.front.setValue((illusion.directions & Illusion.FRONT) != 0);
        this.back.setValue((illusion.directions & Illusion.BACK) != 0);
        this.left.setValue((illusion.directions & Illusion.LEFT) != 0);
        this.right.setValue((illusion.directions & Illusion.RIGHT) != 0);
        this.up.setValue((illusion.directions & Illusion.UP) != 0);
        this.down.setValue((illusion.directions & Illusion.DOWN) != 0);
        this.uniform.setValue(illusion.uniform);
        this.spacing.setValue(illusion.spacing);
        this.offset.setValue(illusion.offset);
        this.opacity.setValue(illusion.opacity * 100F);
        this.opacityUniform.setValue(illusion.opacityUniform);
        this.invert.setValue(illusion.invert);
        this.real.setValue(illusion.real);
        this.delay.setValue(illusion.delay);
        this.distort.setValue(illusion.distort);
        this.distortUniform.setValue(illusion.distortUniform);
        this.distortInvert.setValue(illusion.distortInvert);
        this.gradual.setValue(illusion.gradual);
        this.gradualInvert.setValue(illusion.gradualInvert);
        this.illusionTransform.setTransform(illusion.transform);
    }
}
