package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.FxForm;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.values.UIValues;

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
            UI.labelRow(L10n.lang("bbs.ui.fx.effect"), this.effect),
            UI.labelRow(L10n.lang("bbs.ui.fx.primary"), UIValues.color(() -> this.form.primary)),
            UI.labelRow(L10n.lang("bbs.ui.fx.secondary"), UIValues.color(() -> this.form.secondary)),
            UI.labelRow(L10n.lang("bbs.ui.fx.size"), UIValues.trackpad(() -> this.form.size)),
            UI.labelRow(L10n.lang("bbs.ui.fx.progress"), UIValues.trackpad(() -> this.form.progress)),
            UIValues.toggle(L10n.lang("bbs.ui.fx.loop"), () -> this.form.loop),
            UI.labelRow(L10n.lang("bbs.ui.fx.speed"), UIValues.trackpad(() -> this.form.speed)),
            UI.labelRow(L10n.lang("bbs.ui.fx.intensity"), UIValues.trackpad(() -> this.form.intensity)),
            UIValues.toggle(L10n.lang("bbs.ui.fx.billboard"), () -> this.form.billboard),
            UIValues.toggle(L10n.lang("bbs.ui.fx.additive"), () -> this.form.additive),
            UI.labelRow(L10n.lang("bbs.ui.fx.count"), UIValues.trackpad(() -> this.form.count)),
            UI.labelRow(L10n.lang("bbs.ui.fx.thickness"), UIValues.trackpad(() -> this.form.thickness)),
            UI.labelRow(L10n.lang("bbs.ui.fx.spin"), UIValues.trackpad(() -> this.form.spin)),
            UI.labelRow(L10n.lang("bbs.ui.fx.layers"), UIValues.trackpad(() -> this.form.layers)),
            UI.labelRow(L10n.lang("bbs.ui.fx.height"), UIValues.trackpad(() -> this.form.height)),
            UI.labelRow(L10n.lang("bbs.ui.fx.flicker"), UIValues.trackpad(() -> this.form.flicker)),
            UI.labelRow(L10n.lang("bbs.ui.fx.color_mix"), UIValues.trackpad(() -> this.form.colorMix)),
            UI.labelRow(L10n.lang("bbs.ui.fx.fade"), UIValues.trackpad(() -> this.form.fade))
        );
    }


    @Override
    public void startEdit(FxForm form)
    {
        super.startEdit(form);

        this.effect.setValue(form.effect.get());
    }
}
