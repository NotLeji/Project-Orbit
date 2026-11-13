package mchorse.bbs_mod.ui.vfx;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;

/**
 * UI helper for constructing collapsible {@link VfxSection} blocks.
 */
public final class VfxUI
{
    /**
     * Builds a collapsible section titled {@code title} containing {@code fields}.
     */
    public static VfxSection section(IKey title, IUIElement... fields)
    {
        VfxSection section = new VfxSection(title);

        section.fields.add(fields);

        return section;
    }


    /**
     * Builds a collapsible section with a plain string title.
     */
    public static VfxSection section(String title, IUIElement... fields)
    {
        return section(IKey.constant(title), fields);
    }


    private VfxUI()
    {}
}
