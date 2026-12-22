package mchorse.bbs_mod.vfx.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;

import java.util.Map;

/**
 * Small UI helper for VFX panels reusing BBS Orbit's collapsible {@link UISection}.
 */
public final class VfxUI
{
    public static UISection section(IKey title, IUIElement... fields)
    {
        return section(title, true, fields);
    }


    public static UISection section(String title, IUIElement... fields)
    {
        return section(IKey.constant(title), true, fields);
    }


    public static UISection section(IKey title, boolean expanded, IUIElement... fields)
    {
        UISection section = new UISection(title);

        section.fields.add(fields);
        section.setExpanded(expanded);

        return section;
    }


    public static UISection section(String title, boolean expanded, IUIElement... fields)
    {
        return section(IKey.constant(title), expanded, fields);
    }


    public static UISection advanced(String title, Map<String, Boolean> folds, String key, IUIElement... fields)
    {
        UISection section = new UISection(IKey.constant(title));

        section.fields.add(fields);
        section.remember(folds, key, false);

        return section;
    }


    public static <T extends UIElement> T tip(T element, String text)
    {
        element.tooltip(IKey.constant(text));

        return element;
    }


    private VfxUI()
    {}
}
