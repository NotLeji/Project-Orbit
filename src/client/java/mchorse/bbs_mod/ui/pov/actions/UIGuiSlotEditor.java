package mchorse.bbs_mod.ui.pov.actions;

import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIUnifiedPickOverlayPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Interactive visual slot grid editor for {@link GuiPovActionClip}, displaying container
 * and crafting grid slots for the active {@link GuiSlotSchema} and letting the user assign
 * or clear {@link ItemStack}s directly from the clip panel.
 */
public class UIGuiSlotEditor extends UIElement
{
    public static final int SLOT_SIZE = 18;
    public static final int PADDING = 4;

    private final GuiPovActionClip clip;
    private final Supplier<Float> tickSupplier;
    private final Runnable onChanged;

    private final List<SlotCell> cells = new ArrayList<>();
    private int gridOriginX;
    private int gridOriginY;
    private float gridScale = 1F;


    public UIGuiSlotEditor(GuiPovActionClip clip, Supplier<Float> tickSupplier, Runnable onChanged)
    {
        super();

        this.clip = clip;
        this.tickSupplier = tickSupplier;
        this.onChanged = onChanged;

        this.context((menu) ->
        {
            UIContext context = this.getContext();
            SlotCell cell = context == null ? null : this.findCellAt(context.mouseX, context.mouseY);

            if (cell != null)
            {
                menu.action(Icons.SEARCH, IKey.constant("Pick Item (" + cell.def.label() + ")"), () -> this.openPicker(cell));
                menu.action(Icons.ADD, IKey.constant("Count = 1"), () -> this.updateCellCount(cell, 1));
                menu.action(Icons.ADD, IKey.constant("Count = 16"), () -> this.updateCellCount(cell, 16));
                menu.action(Icons.ADD, IKey.constant("Count = 64"), () -> this.updateCellCount(cell, 64));
                menu.action(Icons.CLOSE, IKey.constant("Clear Slot"), () -> this.writeCell(cell, ItemStack.EMPTY));
            }
        });

        this.rebuildLayout();
    }


    /**
     * Recomputes slot cells and element height for the clip's current {@code guiId}.
     */
    public void rebuildLayout()
    {
        this.cells.clear();

        GuiSlotSchema schema = this.clip.getSchema();
        List<GuiSlotSchema.SlotDef> container = schema.containerSlots();
        List<GuiSlotSchema.SlotDef> crafting = schema.craftingSlots();

        if (container.isEmpty() && crafting.isEmpty())
        {
            this.setVisible(false);
            this.h(0);

            return;
        }

        this.setVisible(true);

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;

        for (GuiSlotSchema.SlotDef def : container)
        {
            this.cells.add(new SlotCell(GuiSlotChannels.GUI_SLOTS, def));
            minX = Math.min(minX, def.x() - 1);
            minY = Math.min(minY, def.y() - 1);
            maxX = Math.max(maxX, def.x() - 1 + SLOT_SIZE);
            maxY = Math.max(maxY, def.y() - 1 + SLOT_SIZE);
        }

        for (GuiSlotSchema.SlotDef def : crafting)
        {
            this.cells.add(new SlotCell(GuiSlotChannels.CRAFTING_GRID, def));
            minX = Math.min(minX, def.x() - 1);
            minY = Math.min(minY, def.y() - 1);
            maxX = Math.max(maxX, def.x() - 1 + SLOT_SIZE);
            maxY = Math.max(maxY, def.y() - 1 + SLOT_SIZE);
        }

        this.gridOriginX = minX;
        this.gridOriginY = minY;

        int spanW = Math.max(SLOT_SIZE, maxX - minX);
        int spanH = Math.max(SLOT_SIZE, maxY - minY);
        float availW = Math.max(60F, this.area.w > 0 ? this.area.w - PADDING * 2 : 160F);

        this.gridScale = Math.min(1F, availW / spanW);

        int height = Math.max(28, Math.round(spanH * this.gridScale) + PADDING * 2 + 12);

        this.h(height);
    }


    @Override
    public void resize()
    {
        if (this.area.w > 0 && !this.cells.isEmpty())
        {
            int maxX = Integer.MIN_VALUE;
            int minX = this.gridOriginX;
            int minY = this.gridOriginY;
            int maxY = Integer.MIN_VALUE;

            for (SlotCell cell : this.cells)
            {
                maxX = Math.max(maxX, cell.def.x() - 1 + SLOT_SIZE);
                maxY = Math.max(maxY, cell.def.y() - 1 + SLOT_SIZE);
            }

            int spanW = Math.max(SLOT_SIZE, maxX - minX);
            int spanH = Math.max(SLOT_SIZE, maxY - minY);
            float availW = Math.max(60F, this.area.w - PADDING * 2);

            this.gridScale = Math.min(1F, availW / spanW);
            this.h(Math.max(28, Math.round(spanH * this.gridScale) + PADDING * 2 + 12));
        }

        super.resize();
    }


    private float getRelativeTick()
    {
        return this.tickSupplier == null ? 0F : this.tickSupplier.get();
    }


    private void openPicker(SlotCell cell)
    {
        ItemStack current = this.readCell(cell);
        UIUnifiedPickOverlayPanel panel = UIUnifiedPickOverlayPanel.forItem((stack) ->
        {
            this.writeCell(cell, stack);
        }, current);

        UIOverlay.addOverlay(this.getContext(), panel, 0.5F, 0.75F);
    }


    private ItemStack readCell(SlotCell cell)
    {
        Map<Integer, ItemStack> map = this.clip.slotChannels.getSlotsAt(this.clip.guiId.get(), cell.channelName, this.getRelativeTick());
        ItemStack stack = map.get(cell.def.index());

        return stack == null ? ItemStack.EMPTY : stack;
    }


    private void writeCell(SlotCell cell, ItemStack stack)
    {
        this.clip.slotChannels.setSlotAt(this.clip.guiId.get(), cell.channelName, this.getRelativeTick(), cell.def.index(), stack);

        if (this.onChanged != null)
        {
            this.onChanged.run();
        }
    }


    private void updateCellCount(SlotCell cell, int count)
    {
        ItemStack current = this.readCell(cell);

        if (current.isEmpty())
        {
            return;
        }

        ItemStack copy = current.copy();

        copy.setCount(MathUtils.clamp(count, 1, 64));
        this.writeCell(cell, copy);
    }


    private SlotCell findCellAt(int mouseX, int mouseY)
    {
        if (!this.area.isInside(mouseX, mouseY))
        {
            return null;
        }

        for (SlotCell cell : this.cells)
        {
            int x = this.cellScreenX(cell);
            int y = this.cellScreenY(cell);
            int size = Math.max(8, Math.round(SLOT_SIZE * this.gridScale));

            if (mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size)
            {
                return cell;
            }
        }

        return null;
    }


    private int cellScreenX(SlotCell cell)
    {
        return this.area.x + PADDING + Math.round((cell.def.x() - 1 - this.gridOriginX) * this.gridScale);
    }


    private int cellScreenY(SlotCell cell)
    {
        return this.area.y + PADDING + Math.round((cell.def.y() - 1 - this.gridOriginY) * this.gridScale);
    }


    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (this.area.isInside(context) && context.mouseButton == 0)
        {
            SlotCell cell = this.findCellAt(context.mouseX, context.mouseY);

            if (cell != null)
            {
                UIUtils.playClick();
                this.openPicker(cell);

                return true;
            }
        }

        return super.subMouseClicked(context);
    }


    @Override
    public void render(UIContext context)
    {
        super.render(context);

        if (!this.isVisible() || this.cells.isEmpty())
        {
            return;
        }

        float rel = this.getRelativeTick();
        String guiId = this.clip.guiId.get();
        Map<Integer, ItemStack> containerMap = this.clip.slotChannels.getSlotsAt(guiId, GuiSlotChannels.GUI_SLOTS, rel);
        Map<Integer, ItemStack> craftingMap = this.clip.slotChannels.getSlotsAt(guiId, GuiSlotChannels.CRAFTING_GRID, rel);

        this.area.render(context.batcher, Colors.A25);

        SlotCell hovered = this.findCellAt(context.mouseX, context.mouseY);
        int slotPx = Math.max(8, Math.round(SLOT_SIZE * this.gridScale));
        DrawContext drawContext = context.batcher.getContext();
        MinecraftClient mc = MinecraftClient.getInstance();

        for (SlotCell cell : this.cells)
        {
            int sx = this.cellScreenX(cell);
            int sy = this.cellScreenY(cell);
            boolean isHover = cell == hovered;
            int bgColor = isHover ? 0xFF607080 : (cell.def.result() ? 0xFF4A4A38 : 0xFF373737);

            context.batcher.box(sx, sy, sx + slotPx, sy + slotPx, 0xFF8B8B8B);
            context.batcher.box(sx + 1, sy + 1, sx + slotPx - 1, sy + slotPx - 1, bgColor);

            Map<Integer, ItemStack> source = GuiSlotChannels.CRAFTING_GRID.equals(cell.channelName) ? craftingMap : containerMap;
            ItemStack stack = source.get(cell.def.index());

            if (stack != null && !stack.isEmpty())
            {
                this.drawSlotItem(drawContext, mc, stack, sx, sy);
            }
        }

        FontRenderer font = context.batcher.getFont();
        String hint = hovered == null ? "Click slot to assign item (RMB: count/clear)" : this.buildHoverHint(hovered, containerMap, craftingMap);

        context.batcher.textShadow(font.limitToWidth(hint, Math.max(10, this.area.w - PADDING * 2)), this.area.x + PADDING, this.area.ey() - 10, Colors.LIGHTER_GRAY);
    }


    private String buildHoverHint(SlotCell cell, Map<Integer, ItemStack> containerMap, Map<Integer, ItemStack> craftingMap)
    {
        Map<Integer, ItemStack> source = GuiSlotChannels.CRAFTING_GRID.equals(cell.channelName) ? craftingMap : containerMap;
        ItemStack stack = source.get(cell.def.index());

        if (stack == null || stack.isEmpty())
        {
            return cell.def.label() + " (Empty)";
        }

        return cell.def.label() + ": " + stack.getName().getString() + " x" + stack.getCount();
    }


    private void drawSlotItem(DrawContext drawContext, MinecraftClient mc, ItemStack stack, int sx, int sy)
    {
        MatrixStack matrices = drawContext.getMatrices();
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        matrices.push();
        matrices.translate(sx + this.gridScale, sy + this.gridScale, 0F);
        matrices.scale(this.gridScale, this.gridScale, 1F);
        consumers.setUI(true);

        try
        {
            drawContext.drawItem(stack, 0, 0);

            if (mc != null && mc.textRenderer != null)
            {
                drawContext.drawItemInSlot(mc.textRenderer, stack, 0, 0);
            }
        }
        finally
        {
            consumers.setUI(false);
            matrices.pop();
        }
    }


    private record SlotCell(String channelName, GuiSlotSchema.SlotDef def)
    {}
}
