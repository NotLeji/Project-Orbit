package mchorse.bbs_mod.ui.forms.editors.panels.lights;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Dynamic {@link UISection} that rebuilds its visible rows from predicates using a bitmask diff.
 */
public class UILightSection
{
    private static final BooleanSupplier ALWAYS = () -> true;

    public final UISection section;
    private final List<UIElement> rows = new ArrayList<>();
    private final List<BooleanSupplier> conditions = new ArrayList<>();
    private long mask = -1L;


    public UILightSection(IKey title)
    {
        this.section = new UISection(title);
    }


    public UILightSection row(UIElement row)
    {
        return this.row(ALWAYS, row);
    }


    public UILightSection row(BooleanSupplier when, UIElement row)
    {
        if (this.rows.size() >= 64)
        {
            throw new IllegalStateException("A light section is limited to 64 rows by its dirty mask");
        }

        this.rows.add(row);
        this.conditions.add(when);

        return this;
    }


    public UILightSection collapsed()
    {
        this.section.setExpanded(false);

        return this;
    }


    /**
     * Re-evaluates row conditions and rebuilds section children when visibility changes.
     */
    public boolean refresh()
    {
        long current = 0L;

        for (int i = 0; i < this.conditions.size(); i++)
        {
            if (this.conditions.get(i).getAsBoolean())
            {
                current |= 1L << i;
            }
        }

        if (current == this.mask)
        {
            return false;
        }

        this.mask = current;
        this.section.fields.removeAll();

        for (int i = 0; i < this.rows.size(); i++)
        {
            if ((current & (1L << i)) != 0L)
            {
                this.section.fields.add(this.rows.get(i));
            }
        }

        return true;
    }
}
