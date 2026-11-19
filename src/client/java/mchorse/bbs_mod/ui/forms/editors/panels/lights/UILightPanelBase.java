package mchorse.bbs_mod.ui.forms.editors.panels.lights;

import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lezylight.LightPresets;
import mchorse.bbs_mod.lezylight.collect.FormLightCollector;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIFormPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Shared base for light editor tabs: preset dirtying, dynamic sections, and Simple/Advanced toggle.
 */
public abstract class UILightPanelBase <T extends LightForm> extends UIFormPanel<T>
{
    private static boolean advanced;

    private final List<UILightSection> sections = new ArrayList<>();
    private boolean dirty = true;


    public static boolean isAdvanced()
    {
        return advanced;
    }


    protected static UIElement row(IKey label, UIElement element)
    {
        return UI.labelRow(label, element);
    }


    protected static UIElement row(UILabel label, UIElement element)
    {
        UIElement row = new UIElement();

        row.row(UIConstants.MARGIN).preferred(0).height(UIConstants.CONTROL_HEIGHT);
        row.add(label, element.w(UIConstants.VALUE_WIDTH));

        return row;
    }


    protected static UILabel label(IKey text)
    {
        return UI.label(text, UIConstants.CONTROL_HEIGHT).labelAnchor(0, 0.5F);
    }


    protected static BooleanSupplier advancedOr(BooleanSupplier set)
    {
        return () -> advanced || set.getAsBoolean();
    }


    public UILightPanelBase(UIForm editor)
    {
        super(editor);
    }


    protected UILightSection section(IKey title)
    {
        UILightSection section = new UILightSection(title);

        this.sections.add(section);

        return section;
    }


    protected <V> Consumer<V> dial(Consumer<V> callback)
    {
        return (v) ->
        {
            callback.accept(v);
            this.markCustom();
            this.dirty = true;

            if (this.form != null)
            {
                FormLightCollector.refreshFromForm(this.form);
            }
        };
    }


    protected <V> Consumer<V> dial(Function<T, ? extends BaseValue> group, Consumer<V> callback)
    {
        return this.dial((v) ->
        {
            BaseValue value = group.apply(this.form);

            value.preNotify();
            callback.accept(v);

            if (value instanceof BaseValueBasic<?> basic)
            {
                LightPresets.syncRuntime(basic);
            }

            value.postNotify();
        });
    }


    protected void markCustom()
    {
        if (this.form == null || this.form.preset.get().isEmpty() || this.form.presetTweaked.get())
        {
            return;
        }

        this.form.presetTweaked.set(true);

        if (this.editor instanceof UILightForm<?> light)
        {
            light.refreshPreset();
        }
    }


    @SuppressWarnings("unchecked")
    protected void refreshEditor()
    {
        if (this.editor != null && this.form != null)
        {
            this.editor.startEdit(this.form, this.getClass());
        }
    }


    protected void setAdvanced(boolean value)
    {
        advanced = value;
        this.refreshEditor();
    }


    @Override
    public void startEdit(T form)
    {
        super.startEdit(form);

        this.dirty = true;
    }


    @Override
    public void render(UIContext context)
    {
        if (this.dirty)
        {
            this.dirty = false;
            this.refreshSections();
        }

        super.render(context);
    }


    private void refreshSections()
    {
        if (this.form == null)
        {
            return;
        }

        boolean changed = false;

        for (UILightSection section : this.sections)
        {
            changed |= section.refresh();
        }

        if (changed)
        {
            this.options.resize();
        }
    }
}
