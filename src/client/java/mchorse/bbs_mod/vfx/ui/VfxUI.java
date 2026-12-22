package mchorse.bbs_mod.vfx.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;

/**
 * Small UI helper for VFX panels reusing BBS Orbit's {@link UISection}.
 */
public final class VfxUI
{
    public static UISection section(IKey title, IUIElement... fields)
    {
        UISection section = new UISection(title);

        section.fields.add(fields);

        return section;
    }


    public static UISection section(String title, IUIElement... fields)
    {
        return section(IKey.constant(title), fields);
    }


    private VfxUI()
    {}
}
