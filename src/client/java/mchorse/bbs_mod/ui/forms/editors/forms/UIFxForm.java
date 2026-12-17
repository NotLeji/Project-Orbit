package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.forms.forms.FxForm;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.ui.forms.editors.panels.UIFxFormPanel;

/**
 * Form editor for {@link FxForm}.
 * Ported from BBS FX Toolkit (MIT License, Copyright 2026 ZCode).
 */
public class UIFxForm extends UIForm<FxForm>
{
    public UIFxFormPanel fxPanel;


    public UIFxForm()
    {
        super();

        this.fxPanel = new UIFxFormPanel(this);
        this.defaultPanel = this.fxPanel;

        this.registerPanel(this.fxPanel, L10n.lang("bbs.ui.fx.title"), FxForm.ICON);
        this.registerDefaultPanels();
    }
}
