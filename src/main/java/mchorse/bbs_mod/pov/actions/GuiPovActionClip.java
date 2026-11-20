package mchorse.bbs_mod.pov.actions;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.pov.actions.gui.GuiClipNormalizer;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.item.ItemStack;

import java.util.Map;

/**
 * POV action clip rendering any of the 29 supported vanilla/fake GUI screens with
 * layout, opacity, cursor, drag-split, recipe book, and namespaced per-{@code guiId} state.
 */
public class GuiPovActionClip extends PovActionClip
{
    public final ValueString guiId = new ValueString("gui_id", GuiSlotSchema.GUI_INVENTORY);
    public final ValueString guiTitle = new ValueString("gui_title", "");

    public final KeyframeChannel<Transform> guiLayout = new KeyframeChannel<>("gui_layout", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Float> guiOpacity = new KeyframeChannel<>("gui_opacity", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Float> bgOpacity = new KeyframeChannel<>("bg_opacity", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Transform> cursorLayout = new KeyframeChannel<>("cursor_layout", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Boolean> cursorVisible = new KeyframeChannel<>("cursor_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<ItemStack> cursorItem = new KeyframeChannel<>("cursor_item", KeyframeFactories.ITEM_STACK);
    public final KeyframeChannel<Integer> mouseButtons = new KeyframeChannel<>("mouse_buttons", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Float> mouseScroll = new KeyframeChannel<>("mouse_scroll", KeyframeFactories.FLOAT);
    public final KeyframeChannel<String> guiDragSlots = new KeyframeChannel<>("gui_drag_slots", KeyframeFactories.STRING);

    public final GuiSlotChannels slotChannels = new GuiSlotChannels();


    public GuiPovActionClip()
    {
        super();

        this.layer.set(RecordedPovActions.LAYER_GUI);

        this.add(this.guiId);
        this.add(this.guiTitle);
        this.add(this.guiLayout);
        this.add(this.guiOpacity);
        this.add(this.bgOpacity);
        this.add(this.cursorLayout);
        this.add(this.cursorVisible);
        this.add(this.cursorItem);
        this.add(this.mouseButtons);
        this.add(this.mouseScroll);
        this.add(this.guiDragSlots);
        this.add(this.slotChannels);
    }


    public GuiSlotSchema getSchema()
    {
        return GuiSlotSchema.getOrDefault(this.guiId.get());
    }


    public String resolveTitle()
    {
        String custom = this.guiTitle.get();

        if (custom != null && !custom.isEmpty())
        {
            return custom;
        }

        return this.getSchema().defaultTitle();
    }


    public Transform resolveGuiLayout(float relativeTick)
    {
        if (this.guiLayout.isEmpty())
        {
            return Transform.DEFAULT;
        }

        Transform value = this.guiLayout.interpolate(relativeTick);

        return value == null ? Transform.DEFAULT : value;
    }


    public float resolveGuiOpacity(float relativeTick)
    {
        if (this.guiOpacity.isEmpty())
        {
            return 1F;
        }

        Float value = this.guiOpacity.interpolate(relativeTick);

        return clamp(value == null ? 1F : value, 0F, 1F);
    }


    public float resolveBgOpacity(float relativeTick)
    {
        if (this.bgOpacity.isEmpty())
        {
            return GuiSlotSchema.GUI_GAMEMODE_SWITCHER.equals(this.guiId.get()) ? 0F : 1F;
        }

        Float value = this.bgOpacity.interpolate(relativeTick);

        return clamp(value == null ? 1F : value, 0F, 1F);
    }


    public Transform resolveCursorLayout(float relativeTick)
    {
        if (this.cursorLayout.isEmpty())
        {
            return Transform.DEFAULT;
        }

        Transform value = this.cursorLayout.interpolate(relativeTick);

        return value == null ? Transform.DEFAULT : value;
    }


    public boolean isCursorVisible(float relativeTick)
    {
        if (this.cursorVisible.isEmpty())
        {
            return true;
        }

        return Boolean.TRUE.equals(this.cursorVisible.interpolate(relativeTick));
    }


    public ItemStack resolveCursorItem(float relativeTick)
    {
        if (this.cursorItem.isEmpty())
        {
            return ItemStack.EMPTY;
        }

        ItemStack stack = this.cursorItem.interpolate(relativeTick, ItemStack.EMPTY);

        return stack == null ? ItemStack.EMPTY : stack;
    }


    public int resolveMouseButtons(float relativeTick)
    {
        if (this.mouseButtons.isEmpty())
        {
            return 0;
        }

        Integer value = this.mouseButtons.interpolate(relativeTick);

        return value == null ? 0 : value;
    }


    public float resolveMouseScroll(float relativeTick)
    {
        if (this.mouseScroll.isEmpty())
        {
            return 0F;
        }

        Float value = this.mouseScroll.interpolate(relativeTick);

        return value == null ? 0F : value;
    }


    public String resolveDragSlots(float relativeTick)
    {
        if (this.guiDragSlots.isEmpty())
        {
            return "";
        }

        String value = this.guiDragSlots.interpolate(relativeTick);

        return value == null ? "" : value;
    }


    public Map<Integer, ItemStack> getContainerSlots(float relativeTick)
    {
        return this.slotChannels.getSlotsAt(this.guiId.get(), GuiSlotChannels.GUI_SLOTS, relativeTick);
    }


    public Map<Integer, ItemStack> getCraftingSlots(float relativeTick)
    {
        return this.slotChannels.getSlotsAt(this.guiId.get(), GuiSlotChannels.CRAFTING_GRID, relativeTick);
    }


    public boolean resolveScreenBool(String channelName, float relativeTick, boolean fallback)
    {
        KeyframeChannel<?> channel = this.slotChannels.getExisting(this.guiId.get(), channelName);

        if (channel == null || channel.isEmpty())
        {
            return fallback;
        }

        Object value = channel.interpolate(relativeTick);

        return value instanceof Boolean b ? b : fallback;
    }


    public int resolveScreenInt(String channelName, float relativeTick, int fallback)
    {
        KeyframeChannel<?> channel = this.slotChannels.getExisting(this.guiId.get(), channelName);

        if (channel == null || channel.isEmpty())
        {
            return fallback;
        }

        Object value = channel.interpolate(relativeTick);

        return value instanceof Number n ? n.intValue() : fallback;
    }


    public float resolveScreenFloat(String channelName, float relativeTick, float fallback)
    {
        KeyframeChannel<?> channel = this.slotChannels.getExisting(this.guiId.get(), channelName);

        if (channel == null || channel.isEmpty())
        {
            return fallback;
        }

        Object value = channel.interpolate(relativeTick);

        return value instanceof Number n ? n.floatValue() : fallback;
    }


    public String resolveScreenString(String channelName, float relativeTick, String fallback)
    {
        KeyframeChannel<?> channel = this.slotChannels.getExisting(this.guiId.get(), channelName);

        if (channel == null || channel.isEmpty())
        {
            return fallback;
        }

        Object value = channel.interpolate(relativeTick);

        return value instanceof String s ? s : fallback;
    }


    @Override
    public void trimToRecording(int endTick)
    {
        super.trimToRecording(endTick);

        int startTick = this.tick.get();

        if (endTick > startTick)
        {
            int maxDuration = Math.max(1, endTick - startTick);

            this.slotChannels.trimEnd((float) maxDuration);
        }
    }


    @Override
    protected void breakDownClip(Clip original, int offset)
    {
        super.breakDownClip(original, offset);
        this.slotChannels.shiftAndTrimStart(offset);
    }


    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);
        GuiClipNormalizer.normalize(this);
    }


    @Override
    public int getDefaultLayer()
    {
        return RecordedPovActions.LAYER_GUI;
    }


    @Override
    protected Clip create()
    {
        return new GuiPovActionClip();
    }
}
