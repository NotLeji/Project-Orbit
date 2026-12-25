package mchorse.bbs_mod.ui.pov;

import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.pov.data.RecordedHudData;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.IUIKeyframeGraph;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import net.minecraft.item.ItemStack;

/**
 * Keyframe property editor for hotbar/inventory/block item stacks with a {@code 1..64} count
 * trackpad that automatically hides on {@code suffocation_block} and {@code *_block} tracks.
 */
public class UIHotbarItemKeyframeFactory extends UIKeyframeFactory<ItemStack>
{
    public static final int MIN_COUNT = 1;
    public static final int MAX_COUNT = 64;

    private static boolean registered;

    private final UIItemStack itemEditor;
    private final UITrackpad count;
    private final boolean countHidden;


    /**
     * Registers hotbar, inventory, cursor, active item, and block channels in {@link UIKeyframeFactory}.
     */
    public static void register()
    {
        if (registered)
        {
            return;
        }

        registered = true;

        for (int i = 0; i < CharacterKeyframes.HOTBAR_SIZE; i++)
        {
            UIKeyframeFactory.registerProperty(CharacterKeyframes.hotbarChannelId(i), UIHotbarItemKeyframeFactory::new);
        }

        for (int i = 0; i < RecordedHudData.INVENTORY_SIZE; i++)
        {
            UIKeyframeFactory.registerProperty(RecordedHudData.inventoryChannelId(i), UIHotbarItemKeyframeFactory::new);
        }

        UIKeyframeFactory.registerProperty("item_off_hand", UIHotbarItemKeyframeFactory::new);
        UIKeyframeFactory.registerProperty("hotbar_cursor_item", UIHotbarItemKeyframeFactory::new);
        UIKeyframeFactory.registerProperty("pov_hand_active_item", UIHotbarItemKeyframeFactory::new);
        UIKeyframeFactory.registerProperty("suffocation_block", UIHotbarItemKeyframeFactory::new);
    }


    /**
     * Returns whether the stack count trackpad should be hidden for {@code channelId}.
     */
    public static boolean shouldHideCount(String channelId)
    {
        return channelId != null && ("suffocation_block".equals(channelId) || channelId.endsWith("_block"));
    }


    private static String resolveChannelId(Keyframe<ItemStack> keyframe, UIKeyframes editor)
    {
        IUIKeyframeGraph graph = editor == null ? null : editor.getGraph();
        UIKeyframeSheet sheet = graph == null ? null : graph.getSheet(keyframe);

        if (sheet != null && sheet.channel != null)
        {
            return sheet.channel.getId();
        }

        return null;
    }


    public UIHotbarItemKeyframeFactory(Keyframe<ItemStack> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        ItemStack initial = keyframe.getValue() == null ? ItemStack.EMPTY : keyframe.getValue();
        String channelId = resolveChannelId(keyframe, editor);

        this.countHidden = shouldHideCount(channelId);
        this.itemEditor = new UIItemStack(this::onItemChanged);
        this.itemEditor.setStack(initial);

        this.count = new UITrackpad(this::onCountChanged);
        this.count.limit(MIN_COUNT, MAX_COUNT).integer();
        this.count.setValue(MathUtils.clamp(initial.getCount(), MIN_COUNT, MAX_COUNT));
        this.count.setVisible(!this.countHidden);

        this.scroll.add(this.itemEditor);

        if (!this.countHidden)
        {
            this.scroll.add(this.count);
        }
    }


    private void onItemChanged(ItemStack stack)
    {
        ItemStack copy = stack == null ? ItemStack.EMPTY : stack.copy();

        if (!this.countHidden && !copy.isEmpty())
        {
            int targetCount = MathUtils.clamp(copy.getCount(), MIN_COUNT, MAX_COUNT);

            this.count.setValue(targetCount);
        }

        this.setValue(copy);
    }


    private void onCountChanged(double value)
    {
        ItemStack current = this.getDisplayValue();
        ItemStack copy = current == null ? ItemStack.EMPTY : current.copy();

        if (copy.isEmpty())
        {
            return;
        }

        copy.setCount(MathUtils.clamp((int) value, MIN_COUNT, MAX_COUNT));
        this.itemEditor.setStack(copy);
        this.setValue(copy);
    }


    @Override
    public void update()
    {
        super.update();

        ItemStack display = this.getDisplayValue();
        ItemStack safe = display == null ? ItemStack.EMPTY : display;

        this.itemEditor.setStack(safe);

        if (!this.countHidden && !this.count.isDragging() && !this.count.textbox.isFocused())
        {
            this.count.setValue(safe.isEmpty() ? MIN_COUNT : MathUtils.clamp(safe.getCount(), MIN_COUNT, MAX_COUNT));
        }
    }
}
