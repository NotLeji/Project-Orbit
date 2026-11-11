package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.Illusion;
import mchorse.bbs_mod.forms.forms.utils.IllusionHelper;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.function.Consumer;

public class UIIllusionFormPanel <T extends Form> extends UIFormPanel<T>
{
    public UIToggle enabled;
    public UITrackpad count;
    public UITrackpad spread;
    public UIToggle front;
    public UIToggle back;
    public UIToggle left;
    public UIToggle right;
    public UIToggle up;
    public UIToggle down;
    public UIToggle uniform;
    public UITrackpad spacing;
    public UITrackpad offset;
    public UITrackpad opacity;
    public UIToggle opacityUniform;
    public UIToggle invert;
    public UIToggle real;
    public UITrackpad delay;
    public UITrackpad distort;
    public UIToggle distortUniform;
    public UIToggle distortInvert;
    public UIPropTransform illusionTransform;
    public UIToggle gradual;
    public UIToggle gradualInvert;


    public UIIllusionFormPanel(UIForm<T> editor)
    {
        super(editor);

        this.enabled = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_ENABLED, (b) -> this.editIllusion((il) -> il.enabled = b.getValue()));
        this.enabled.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_ENABLED_TOOLTIP);

        this.count = new UITrackpad((v) -> this.editIllusion((il) -> il.count = v.intValue()));
        this.count.limit(0D).integer().tooltip(UIKeys.FORMS_EDITORS_ILLUSION_COUNT_TOOLTIP);

        this.spread = new UITrackpad((v) -> this.editIllusion((il) -> il.spread = v.floatValue()));
        this.spread.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_SPREAD_TOOLTIP);

        this.front = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_FRONT, (b) -> this.toggleDirection(Illusion.FRONT, b.getValue()));
        this.back = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_BACK, (b) -> this.toggleDirection(Illusion.BACK, b.getValue()));
        this.left = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_LEFT, (b) -> this.toggleDirection(Illusion.LEFT, b.getValue()));
        this.right = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_RIGHT, (b) -> this.toggleDirection(Illusion.RIGHT, b.getValue()));
        this.up = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_UP, (b) -> this.toggleDirection(Illusion.UP, b.getValue()));
        this.down = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_DOWN, (b) -> this.toggleDirection(Illusion.DOWN, b.getValue()));

        this.uniform = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_UNIFORM, (b) -> this.editIllusion((il) -> il.uniform = b.getValue()));
        this.uniform.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_UNIFORM_TOOLTIP);

        this.spacing = new UITrackpad((v) -> this.editIllusion((il) -> il.spacing = v.floatValue()));
        this.spacing.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_SPACING_TOOLTIP);

        this.offset = new UITrackpad((v) -> this.editIllusion((il) -> il.offset = v.floatValue()));
        this.offset.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_OFFSET_TOOLTIP);

        this.opacity = new UITrackpad((v) -> this.editIllusion((il) -> il.opacity = v.floatValue() / 100F));
        this.opacity.limit(0D, 100D).tooltip(UIKeys.FORMS_EDITORS_ILLUSION_OPACITY_TOOLTIP);

        this.opacityUniform = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_OPACITY_UNIFORM, (b) -> this.editIllusion((il) -> il.opacityUniform = b.getValue()));
        this.opacityUniform.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_OPACITY_UNIFORM_TOOLTIP);

        this.invert = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_INVERT, (b) -> this.editIllusion((il) -> il.invert = b.getValue()));

        this.real = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_REAL, (b) -> this.editIllusion((il) -> il.real = b.getValue()));
        this.real.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_REAL_TOOLTIP);

        this.delay = new UITrackpad((v) -> this.editIllusion((il) -> il.delay = v.floatValue()));
        this.delay.limit(0D).tooltip(UIKeys.FORMS_EDITORS_ILLUSION_DELAY_TOOLTIP);

        this.distort = new UITrackpad((v) -> this.editIllusion((il) -> il.distort = v.floatValue()));
        this.distort.limit(0D, 1D).tooltip(UIKeys.FORMS_EDITORS_ILLUSION_DISTORT_TOOLTIP);

        this.distortUniform = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_DISTORT_UNIFORM, (b) -> this.editIllusion((il) -> il.distortUniform = b.getValue()));
        this.distortInvert = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_DISTORT_INVERT, (b) -> this.editIllusion((il) -> il.distortInvert = b.getValue()));

        this.illusionTransform = new UIPropTransform().callbacks(null, () ->
        {
            if (this.form != null)
            {
                Transform t = this.illusionTransform.getTransform();

                IllusionHelper.setIllusionTransform(this.form, t);
            }
        }).barBackground();

        this.illusionTransform.valueBinding(() ->
        {
            Transform t = IllusionHelper.getIllusionTransform(this.form);

            this.illusionTransform.setTransform(t != null ? t : (this.form != null ? IllusionHelper.getIllusion(this.form).transform : null));
        });

        this.gradual = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_GRADUAL, (b) -> this.editIllusion((il) -> il.gradual = b.getValue()));
        this.gradual.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_GRADUAL_TOOLTIP);

        this.gradualInvert = new UIToggle(UIKeys.FORMS_EDITORS_ILLUSION_GRADUAL_INVERT, (b) -> this.editIllusion((il) -> il.gradualInvert = b.getValue()));
        this.gradualInvert.tooltip(UIKeys.FORMS_EDITORS_ILLUSION_GRADUAL_INVERT_TOOLTIP);

        UISection general = this.section(UIKeys.FORMS_EDITORS_ILLUSION_SECTION_GENERAL, "illusion.general", true);

        general.fields.add(
            this.enabled,
            UI.labelRow(UIKeys.FORMS_EDITORS_ILLUSION_COUNT, this.count),
            UI.labelRow(UIKeys.FORMS_EDITORS_ILLUSION_SPREAD, this.spread),
            UI.row(this.front, this.back),
            UI.row(this.left, this.right),
            UI.row(this.up, this.down),
            this.uniform,
            UI.labelRow(UIKeys.FORMS_EDITORS_ILLUSION_SPACING, this.spacing),
            UI.labelRow(UIKeys.FORMS_EDITORS_ILLUSION_OFFSET, this.offset),
            this.real
        );

        UISection appearance = this.section(UIKeys.FORMS_EDITORS_ILLUSION_SECTION_APPEARANCE, "illusion.appearance", true);

        appearance.fields.add(
            UI.labelRow(UIKeys.FORMS_EDITORS_ILLUSION_OPACITY, this.opacity),
            UI.row(this.opacityUniform, this.invert),
            UI.labelRow(UIKeys.FORMS_EDITORS_ILLUSION_DELAY, this.delay),
            UI.labelRow(UIKeys.FORMS_EDITORS_ILLUSION_DISTORT, this.distort),
            UI.row(this.distortUniform, this.distortInvert)
        );

        UISection transformSection = this.section(UIKeys.FORMS_EDITORS_ILLUSION_SECTION_TRANSFORM, "illusion.transform", true);

        transformSection.fields.add(
            this.illusionTransform,
            UI.row(this.gradual, this.gradualInvert)
        );

        this.options.add(general, appearance, transformSection);
    }


    private void editIllusion(Consumer<Illusion> consumer)
    {
        if (this.form == null)
        {
            return;
        }

        Illusion illusion = IllusionHelper.getIllusion(this.form);

        if (illusion == null)
        {
            illusion = new Illusion();
        }
        else
        {
            illusion = illusion.copy();
        }

        consumer.accept(illusion);
        IllusionHelper.setIllusion(this.form, illusion);
    }


    private void toggleDirection(int bit, boolean enabled)
    {
        this.editIllusion((il) -> il.directions = enabled ? il.directions | bit : il.directions & ~bit);
    }


    public void startEdit(T form)
    {
        super.startEdit(form);

        Illusion illusion = IllusionHelper.getIllusion(form);

        if (illusion == null)
        {
            illusion = new Illusion();
        }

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

        Transform t = IllusionHelper.getIllusionTransform(form);

        this.illusionTransform.setTransform(t != null ? t : illusion.transform);

        this.options.resize();
    }
}
