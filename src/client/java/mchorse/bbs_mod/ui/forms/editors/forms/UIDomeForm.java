package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.forms.forms.DomeForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.forms.editors.panels.UIDomeFormPanel;
import mchorse.bbs_mod.vfx.VfxIcons;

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
