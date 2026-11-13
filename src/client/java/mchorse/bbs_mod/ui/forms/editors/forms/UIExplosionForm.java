package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.forms.editors.panels.UIDestructionBoxFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIExplosionFormPanel;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.vfx.VfxIcons;

/**
 * Form editor for {@code bbs:explosion}: reuses {@link UIDestructionBoxForm}'s gizmo machinery
 * with the explosion-shaped panel.
 */
public class UIExplosionForm extends UIDestructionBoxForm
{
    @Override
    protected UIDestructionBoxFormPanel createPanel()
    {
        return new UIExplosionFormPanel(this);
    }


    @Override
    protected IKey panelTitle()
    {
        return IKey.constant("Explosion");
    }


    @Override
    protected Icon panelIcon()
    {
        return VfxIcons.EXPLOSION;
    }
}
