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
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UISliderTrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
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


    protected UITrackpad trackpad(Consumer<Double> setter, double min, double step, IKey tooltip)
    {
        return this.trackpad(setter, min, Double.POSITIVE_INFINITY, step, tooltip);
    }


    protected UITrackpad trackpad(Function<T, ? extends BaseValue> group, Consumer<Double> setter,
        double min, double step, IKey tooltip)
    {
        return this.trackpad(this.dial(group, setter), min, Double.POSITIVE_INFINITY, step, tooltip, false);
    }


    protected UITrackpad trackpad(Consumer<Double> setter, double min, double max, double step, IKey tooltip)
    {
        return this.trackpad(setter, min, max, step, tooltip, true);
    }


    protected UITrackpad trackpad(Function<T, ? extends BaseValue> group, Consumer<Double> setter,
        double min, double max, double step, IKey tooltip)
    {
        return this.trackpad(this.dial(group, setter), min, max, step, tooltip, false);
    }


    private UITrackpad trackpad(Consumer<Double> callback, double min, double max, double step, IKey tooltip, boolean wrap)
    {
        UITrackpad element = new UITrackpad(wrap ? this.dial(callback) : callback);

        if (Double.isFinite(max))
        {
            element.limit(min, max);
        }
        else
        {
            element.limit(min);
        }

        if (step > 0D)
        {
            element.values(step);
        }

        if (tooltip != null)
        {
            element.tooltip(tooltip);
        }

        return element;
    }


    protected UISliderTrackpad slider(Consumer<Double> setter, double min, double max, double step, IKey tooltip)
    {
        return this.slider(setter, min, max, step, tooltip, true);
    }


    protected UISliderTrackpad slider(Function<T, ? extends BaseValue> group, Consumer<Double> setter,
        double min, double max, double step, IKey tooltip)
    {
        return this.slider(this.dial(group, setter), min, max, step, tooltip, false);
    }


    private UISliderTrackpad slider(Consumer<Double> callback, double min, double max, double step, IKey tooltip, boolean wrap)
    {
        UISliderTrackpad element = new UISliderTrackpad(wrap ? this.dial(callback) : callback);

        element.limit(min, max).values(step);

        if (tooltip != null)
        {
            element.tooltip(tooltip);
        }

        return element;
    }


    protected UIToggle toggle(IKey label, Consumer<UIToggle> setter, IKey tooltip)
    {
        return this.toggle(label, setter, tooltip, true);
    }


    protected UIToggle toggle(IKey label, Function<T, ? extends BaseValue> group, Consumer<UIToggle> setter, IKey tooltip)
    {
        return this.toggle(label, this.dial(group, setter), tooltip, false);
    }


    private UIToggle toggle(IKey label, Consumer<UIToggle> callback, IKey tooltip, boolean wrap)
    {
        UIToggle element = new UIToggle(label, wrap ? this.dial(callback) : callback);

        if (tooltip != null)
        {
            element.tooltip(tooltip);
        }

        return element;
    }


    protected UICirculate circulate(Consumer<UICirculate> setter, IKey tooltip, IKey... labels)
    {
        UICirculate element = new UICirculate(this.dial(setter));

        for (IKey label : labels)
        {
            element.addLabel(label);
        }

        if (tooltip != null)
        {
            element.tooltip(tooltip);
        }

        return element;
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
