package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.FxForm;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.values.UIValues;
import mchorse.bbs_mod.vfx.ui.VfxUI;

/**
 * Properties panel for {@link FxForm}.
 * Ported from BBS FX Toolkit (MIT License, Copyright 2026 ZCode).
 */
public class UIFxFormPanel extends UIFormPanel<FxForm>
{
    public UICirculate effect;


    public UIFxFormPanel(UIForm editor)
    {
        super(editor);

        this.effect = new UICirculate((b) ->
        {
            if (this.form != null)
            {
                this.form.effect.set(b.getValue());
            }
        });

        for (IKey label : FxForm.EFFECT_LABELS)
        {
            this.effect.addLabel(label);
        }

        this.options.add(
            VfxUI.section("FX Essentials", true,
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.effect"), this.effect), "Choose the procedural 3D FX preset"),
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.primary"), UIValues.color(() -> this.form.primary)), "Primary effect color"),
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.secondary"), UIValues.color(() -> this.form.secondary)), "Secondary accent color"),
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.size"), UIValues.trackpad(() -> this.form.size)), "Overall world scale"),
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.progress"), UIValues.trackpad(() -> this.form.progress)), "Manual animation progress (0..1)"),
                VfxUI.tip(UIValues.toggle(L10n.lang("bbs.ui.fx.loop"), () -> this.form.loop), "Continuously loop the effect")
            ),
            VfxUI.section("FX Advanced", false,
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.speed"), UIValues.trackpad(() -> this.form.speed)), "Playback speed multiplier"),
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.intensity"), UIValues.trackpad(() -> this.form.intensity)), "Brightness and emission strength"),
                VfxUI.tip(UIValues.toggle(L10n.lang("bbs.ui.fx.billboard"), () -> this.form.billboard), "Face the camera"),
                VfxUI.tip(UIValues.toggle(L10n.lang("bbs.ui.fx.additive"), () -> this.form.additive), "Use additive blending"),
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.count"), UIValues.trackpad(() -> this.form.count)), "Element/particle count"),
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.thickness"), UIValues.trackpad(() -> this.form.thickness)), "Stroke/ring thickness"),
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.spin"), UIValues.trackpad(() -> this.form.spin)), "Angular spin rate"),
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.layers"), UIValues.trackpad(() -> this.form.layers)), "Layered ring/shell count"),
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.height"), UIValues.trackpad(() -> this.form.height)), "Vertical extent"),
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.flicker"), UIValues.trackpad(() -> this.form.flicker)), "Energy flicker amplitude"),
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.color_mix"), UIValues.trackpad(() -> this.form.colorMix)), "Blend between primary and secondary colors"),
                VfxUI.tip(UI.labelRow(L10n.lang("bbs.ui.fx.fade"), UIValues.trackpad(() -> this.form.fade)), "Edge and end fade factor")
            )
        );
    }


    @Override
    public void startEdit(FxForm form)
    {
        super.startEdit(form);

        this.effect.setValue(form.effect.get());
    }
}
