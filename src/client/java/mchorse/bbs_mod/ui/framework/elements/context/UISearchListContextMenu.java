package mchorse.bbs_mod.ui.framework.elements.context;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.list.UILabelList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UILabelOverlayPanel;
import mchorse.bbs_mod.ui.utils.Label;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A compact context menu counterpart of {@link UILabelOverlayPanel}:
 * a searchable list of labels shown as a popup right at the mouse instead of a
 * half-screen overlay panel. The list never grows taller than {@link #MAX_ROWS}
 * rows before it starts scrolling.
 */
public class UISearchListContextMenu <T> extends UIContextMenu
{
    /** Maximum amount of visible rows before the list starts to scroll. */
    public static final int MAX_ROWS = 8;

    /** Height of the search textbox, mirrors {@link UISearchList}'s layout. */
    private static final int SEARCH_HEIGHT = 20;

    private static final Map<String, CachedState> STATES = new HashMap<>();


    public UISearchList<Label<T>> labels;

    private Consumer<Label<T>> callback;
    private Consumer<List<T>> multiCallback;
    private T none;
    private String cacheKey;


    /**
     * The common case of picking one string out of a collection of plain string keys,
     * with an optional localized "None" entry (empty string value) for clearable picks.
     */
    public static UISearchListContextMenu<String> strings(IKey title, boolean allowNone, Collection<String> keys, Consumer<String> callback)
    {
        List<Label<String>> labels = new ArrayList<>();

        if (allowNone)
        {
            labels.add(new Label<>(UIKeys.GENERAL_NONE, ""));
        }

        for (String key : keys)
        {
            labels.add(new Label<>(IKey.constant(key), key));
        }

        return new UISearchListContextMenu<>(title, labels, (label) -> callback.accept(label.value));
    }


    /**
     * Pick any number of strings out of a collection of plain string keys. A click toggles a
     * key and keeps the menu open; the localized "None" entry clears the picks. The callback
     * gets the picked keys after every change.
     */
    public static UISearchListContextMenu<String> multiStrings(IKey title, Collection<String> keys, Collection<String> selected, Consumer<List<String>> callback)
    {
        List<Label<String>> labels = new ArrayList<>();

        labels.add(new Label<>(UIKeys.GENERAL_NONE, ""));

        for (String key : keys)
        {
            labels.add(new Label<>(IKey.constant(key), key));
        }

        return new UISearchListContextMenu<>(title, labels, "", selected, callback);
    }


    public UISearchListContextMenu(IKey title, Collection<Label<T>> keys, Consumer<Label<T>> callback)
    {
        this.callback = callback;

        this.setup(title, keys, new UILabelList<>((list) -> this.accept(list.get(0))));
    }


    /**
     * Multi-select menu: a click toggles a label instead of picking it, and {@code none} (when
     * not null) is the value of the label that clears the selection.
     */
    public UISearchListContextMenu(IKey title, Collection<Label<T>> keys, T none, Collection<T> selected, Consumer<List<T>> callback)
    {
        this.multiCallback = callback;
        this.none = none;

        UILabelList<T> list = new UILabelList<>((labels) -> this.acceptMulti(labels))
        {
            @Override
            protected void applySelectionOnClick(int index)
            {
                this.toggleIndex(index);
            }
        };

        list.multi();
        this.setup(title, keys, list);

        List<Label<T>> current = new ArrayList<>();

        for (Label<T> label : this.labels.list.getList())
        {
            if (selected.contains(label.value) && !label.value.equals(none))
            {
                current.add(label);
            }
        }

        this.labels.list.setCurrent(current);
    }


    private void setup(IKey title, Collection<Label<T>> keys, UILabelList<T> list)
    {
        this.labels = new UISearchList<>(list);
        this.labels.label(title);
        this.labels.relative(this).xy(5, 5).w(1F, -10).hTo(this.area, 1F, -5);

        for (Label<T> label : keys)
        {
            this.labels.list.add(label);
        }

        this.labels.list.sort();
        this.labels.list.update();
        this.labels.list.scroll.scrollSpeed *= 3;

        this.add(this.labels);
    }


    public UISearchListContextMenu<T> rememberAs(String key)
    {
        this.cacheKey = key;

        return this;
    }


    /**
     * Pre-select and scroll to the label that matches the given value.
     */
    public UISearchListContextMenu<T> set(T value)
    {
        this.labels.filter("", true);

        for (Label<T> label : this.labels.list.getList())
        {
            if (label.value.equals(value))
            {
                this.labels.list.setCurrentScroll(label);

                break;
            }
        }

        return this;
    }


    private void acceptMulti(List<Label<T>> labels)
    {
        List<T> values = new ArrayList<>();

        for (Label<T> label : labels)
        {
            if (this.none != null && label.value.equals(this.none))
            {
                this.labels.list.deselect();
                values.clear();

                break;
            }

            values.add(label.value);
        }

        this.multiCallback.accept(values);
    }


    private void accept(Label<T> label)
    {
        if (this.callback != null)
        {
            this.callback.accept(label);
        }

        this.dismiss();
    }


    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        CachedState state = STATES.get(this.cacheKey);

        if (state != null)
        {
            this.labels.filter(state.search, true);
            this.labels.list.deselect();

            for (Label<T> label : this.labels.list.getList())
            {
                if (label.title.get().equals(state.selected))
                {
                    this.labels.list.setCurrentScroll(label);

                    break;
                }
            }
        }

        /* Focus the search box so the user can start typing immediately */
        this.getContext().focus(this.labels.search);
    }


    @Override
    protected void onRemove(UIElement parent)
    {
        if (this.cacheKey != null)
        {
            Label<T> selected = this.labels.list.getCurrentFirst();

            STATES.put(this.cacheKey, new CachedState(this.labels.search.getText(), selected == null ? null : selected.title.get()));
        }

        super.onRemove(parent);
    }


    @Override
    public boolean isEmpty()
    {
        return this.labels.list.getList().isEmpty();
    }


    @Override
    public void setMouse(UIContext context)
    {
        int w = 110;

        for (Label<T> label : this.labels.list.getList())
        {
            w = Math.max(w, context.batcher.getFont().getWidth(label.title.get()) + 20);
        }

        int rows = Math.min(this.labels.list.getList().size(), MAX_ROWS);
        int content = SEARCH_HEIGHT + rows * this.labels.list.scroll.scrollItemSize;

        /* 5px padding on every side, matching UIDataContextMenu */
        this.set(context.mouseX(), context.mouseY(), 10 + Math.min(w, 250), 10 + content).bounds(context.menu.overlay, 5);
    }


    private static class CachedState
    {
        public final String search;
        public final String selected;


        public CachedState(String search, String selected)
        {
            this.search = search;
            this.selected = selected;
        }
    }
}
