package mchorse.bbs_mod.ui.forms.editors.panels.lights;

import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.forms.forms.lights.PointLightForm;
import mchorse.bbs_mod.lezylight.LightGuideDrag;
import mchorse.bbs_mod.lezylight.LightKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;

/**
 * Form editor panel for {@link PointLightForm}.
 */
public class UIPointLightFormPanel extends UILightFormPanel<PointLightForm> implements LightGuideDrag.GuideSync
{
    public final UITrackpad sourceRadius;


    public UIPointLightFormPanel(UIForm editor)
    {
        super(editor);

        this.sourceRadius = new UITrackpad(this.dial((v) -> this.form.sourceRadius.set(v.floatValue())));
        this.sourceRadius.limit(0F, 16F).values(0.01F);
        this.sourceRadius.tooltip(LightKeys.BULB_SIZE_TOOLTIP);

        UILightSection bulb = this.section(LightKeys.SECTION_BULB);

        bulb.row(row(LightKeys.BULB_SIZE, this.sourceRadius));
        this.buildLightTab(bulb);
    }


    @Override
    public void startEdit(PointLightForm form)
    {
        LightGuideDrag.bindPanel(this);
        this.sourceRadius.setValue(form.sourceRadius.get());
        super.startEdit(form);
    }


    @Override
    public void syncShape(LightForm form)
    {
        if (form != this.form)
        {
            return;
        }

        this.sourceRadius.setValue(this.form.sourceRadius.get());
    }
}
