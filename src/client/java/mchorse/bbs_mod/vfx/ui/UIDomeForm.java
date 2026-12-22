package mchorse.bbs_mod.vfx.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.vfx.forms.DomeForm;

/**
 * Form editor wrapper for {@link DomeForm}.
 */
public class UIDomeForm extends UIForm<DomeForm>
{
    public UIDomeForm()
    {
        super();

        this.defaultPanel = new UIDomeFormPanel(this);

        this.registerPanel(this.defaultPanel, IKey.constant("Dome"), VfxIcons.DOME);
        this.registerDefaultPanels();
    }
}
