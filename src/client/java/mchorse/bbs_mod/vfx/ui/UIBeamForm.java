package mchorse.bbs_mod.vfx.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.vfx.forms.BeamForm;

/**
 * Form editor wrapper for {@link BeamForm}.
 */
public class UIBeamForm extends UIForm<BeamForm>
{
    public UIBeamForm()
    {
        super();

        this.defaultPanel = new UIBeamFormPanel(this);

        this.registerPanel(this.defaultPanel, IKey.constant("Beam"), VfxIcons.BEAM);
        this.registerDefaultPanels();
    }
}
