package mchorse.bbs_mod.pov.recording;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.mixin.client.AbstractSignEditScreenPovAccessor;
import mchorse.bbs_mod.mixin.client.AnvilScreenPovAccessor;
import mchorse.bbs_mod.mixin.client.BookEditScreenPovAccessor;
import mchorse.bbs_mod.mixin.client.BookScreenPovAccessor;
import mchorse.bbs_mod.mixin.client.CreativeInventoryScreenPovAccessor;
import mchorse.bbs_mod.mixin.client.HandledScreenPovAccessor;
import mchorse.bbs_mod.mixin.client.HorseScreenHandlerPovAccessor;
import mchorse.bbs_mod.mixin.client.LoomScreenPovAccessor;
import mchorse.bbs_mod.mixin.client.MerchantScreenPovAccessor;
import mchorse.bbs_mod.mixin.client.RecipeBookResultsPovAccessor;
import mchorse.bbs_mod.mixin.client.RecipeBookWidgetPovAccessor;
import mchorse.bbs_mod.mixin.client.StonecutterScreenPovAccessor;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.pov.data.RecordedHudData;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.pov.gui.CreativeInventoryTabs;
import mchorse.bbs_mod.pov.gui.GuiTypeResolver;
import mchorse.bbs_mod.pov.gui.screens.BookScreenRenderer;
import mchorse.bbs_mod.pov.gui.screens.SignScreenRenderer;
import mchorse.bbs_mod.pov.hud.HotbarLayoutTransform;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;
import net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen;
import net.minecraft.block.WoodType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameModeSelectionScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.AbstractSignEditScreen;
import net.minecraft.client.gui.screen.ingame.AnvilScreen;
import net.minecraft.client.gui.screen.ingame.BeaconScreen;
import net.minecraft.client.gui.screen.ingame.BookEditScreen;
import net.minecraft.client.gui.screen.ingame.BookScreen;
import net.minecraft.client.gui.screen.ingame.BrewingStandScreen;
import net.minecraft.client.gui.screen.ingame.CartographyTableScreen;
import net.minecraft.client.gui.screen.ingame.CrafterScreen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.EnchantmentScreen;
import net.minecraft.client.gui.screen.ingame.AbstractFurnaceScreen;
import net.minecraft.client.gui.screen.ingame.GrindstoneScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HangingSignEditScreen;
import net.minecraft.client.gui.screen.ingame.HorseScreen;
import net.minecraft.client.gui.screen.ingame.LoomScreen;
import net.minecraft.client.gui.screen.ingame.MerchantScreen;
import net.minecraft.client.gui.screen.ingame.SmithingScreen;
import net.minecraft.client.gui.screen.ingame.StonecutterScreen;
import net.minecraft.client.gui.screen.recipebook.RecipeBookProvider;
import net.minecraft.client.gui.screen.recipebook.RecipeBookWidget;
import net.minecraft.client.gui.screen.recipebook.RecipeGroupButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.ToggleButtonWidget;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.mob.SkeletonHorseEntity;
import net.minecraft.entity.mob.ZombieHorseEntity;
import net.minecraft.entity.passive.AbstractDonkeyEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.HorseEntity;
import net.minecraft.entity.passive.MuleEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.recipe.StonecuttingRecipe;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.AbstractFurnaceScreenHandler;
import net.minecraft.screen.AnvilScreenHandler;
import net.minecraft.screen.BeaconScreenHandler;
import net.minecraft.screen.BrewingStandScreenHandler;
import net.minecraft.screen.CrafterScreenHandler;
import net.minecraft.screen.EnchantmentScreenHandler;
import net.minecraft.screen.GrindstoneScreenHandler;
import net.minecraft.screen.HorseScreenHandler;
import net.minecraft.screen.LoomScreenHandler;
import net.minecraft.screen.MerchantScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.SmithingScreenHandler;
import net.minecraft.screen.StonecutterScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import org.joml.Vector2f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Captures all 29 POV GUI screens ({@link GuiTypeResolver}), sub-tick cursor motion
 * ({@code > 0.05t} &amp; {@code > 0.005} with {@code 0.05F} hold), mouse buttons/scroll,
 * drag-split slot previews, recipe book state, and specialized screen channels.
 */
public class GuiRecorder
{
    private static final float CURSOR_TICK_THRESHOLD = 0.05F;
    private static final float CURSOR_POS_THRESHOLD = 0.005F;
    private static final float CURSOR_HOLD_OFFSET = 0.05F;

    private static volatile GuiRecorder activeInstance;

    private GuiPovActionClip activeClip;
    private String activeGuiId = "";
    private String lastContainerSlots = "";
    private String lastCraftingSlots = "";
    private String lastDragSlots = "";
    private ItemStack lastCursorItem;
    private boolean lastCursorVisible;
    private int currentMouseMask;
    private int lastRecordedMouseMask;
    private float pendingScrollDelta;
    private float lastRecordedScroll;

    private boolean hasCursor;
    private float lastCursorTick = -1F;
    private float lastCursorTx;
    private float lastCursorTy;

    private final Map<String, Object> lastChannelValues = new LinkedHashMap<>();


    /**
     * Binds or clears the active recording {@link GuiRecorder} for mixin callbacks.
     */
    public static void setActiveInstance(GuiRecorder recorder)
    {
        activeInstance = recorder;
    }


    /**
     * Returns whether a {@link GuiRecorder} session is currently active.
     */
    public static boolean isRecordingActive()
    {
        return activeInstance != null;
    }


    /**
     * Forwards live mouse button press/release events from {@code MouseMixin}.
     */
    public static void onMouseButton(int button, int action)
    {
        GuiRecorder recorder = activeInstance;

        if (recorder == null || button < 0 || button > 7)
        {
            return;
        }

        int bit = 1 << button;

        if (action == GLFW.GLFW_PRESS)
        {
            recorder.currentMouseMask |= bit;
        }
        else if (action == GLFW.GLFW_RELEASE)
        {
            recorder.currentMouseMask &= ~bit;
        }
    }


    /**
     * Forwards live mouse scroll delta from {@code MouseMixin}.
     */
    public static void onMouseScroll(double vertical)
    {
        GuiRecorder recorder = activeInstance;

        if (recorder != null && Math.abs(vertical) > 0.0001D)
        {
            recorder.pendingScrollDelta += (float) vertical;
        }
    }


    /**
     * Hook invoked from {@code ScreenPovRecordMixin} on live screen renders.
     */
    public static void onScreenRender(Screen screen)
    {
        GuiRecorder recorder = activeInstance;

        if (recorder == null || screen == null)
        {
            return;
        }

        if (BBSSettings.povBakeActions != null && !BBSSettings.povBakeActions.get())
        {
            return;
        }

        /* Active screen tracked per tick & sub-tick cursor sampling */
    }


    /**
     * Formats drag-split slot state as {@code "button|originalCount|itemId|key1,key2,..."}.
     */
    public static String formatDragSlots(int button, int originalCount, String itemId, List<String> slotKeys)
    {
        if (slotKeys == null || slotKeys.isEmpty() || itemId == null || itemId.isEmpty())
        {
            return "";
        }

        return button + "|" + Math.max(1, originalCount) + "|" + itemId + "|" + String.join(",", slotKeys);
    }


    /**
     * Captures live GUI state at {@code tick} when {@code bake_actions} is enabled.
     */
    public void capture(MinecraftClient mc, RecordedPovActions actions, RecordedHudData hud, int tick)
    {
        if (mc == null || actions == null)
        {
            return;
        }

        if (BBSSettings.povBakeActions != null && !BBSSettings.povBakeActions.get())
        {
            this.closeActiveClip(hud, tick);

            return;
        }

        Screen screen = mc.currentScreen;
        String guiId = GuiTypeResolver.resolve(screen);

        if (guiId == null)
        {
            if (screen != null)
            {
                String screenName = screen.getClass().getName();

                BBSLog.once("pov:gui_unmapped:" + screenName, "POV", "GUI_UNMAPPED", "screen", screenName);
            }

            this.closeActiveClip(hud, tick);

            return;
        }

        if (this.activeClip == null || !guiId.equals(this.activeGuiId))
        {
            this.closeActiveClip(hud, tick);
            this.openClip(actions, screen, guiId, tick);
        }

        int rel = Math.max(0, tick - this.activeClip.tick.get());

        this.activeClip.duration.set(Math.max(this.activeClip.duration.get(), rel + 1));

        this.recordHeldRow(mc, screen, hud, rel, tick);
        this.extractScreenSpecific(mc, screen, guiId, rel);
        this.sampleCursor(mc, hud, (float) tick);
    }


    /**
     * Samples sub-tick cursor coordinates while a mapped POV GUI screen is open.
     */
    public void sampleCursor(MinecraftClient mc, RecordedHudData hud, float exactTick)
    {
        if (mc == null || hud == null || this.activeClip == null || mc.getWindow() == null)
        {
            return;
        }

        if (BBSSettings.povBakeActions != null && !BBSSettings.povBakeActions.get())
        {
            return;
        }

        if (GuiTypeResolver.resolve(mc.currentScreen) == null)
        {
            return;
        }

        Vector2f cursor = HotbarLayoutTransform.sampleHudCursor(mc);

        this.tryRecordCursor(hud, exactTick, cursor.x, cursor.y);
    }


    /**
     * Records cursor layout if {@code > 0.05t} elapsed and position moved {@code > 0.005},
     * inserting a {@code 0.05F} hold before initial cursor entry.
     */
    public boolean tryRecordCursor(RecordedHudData hud, float exactTick, float tx, float ty)
    {
        if (hud == null)
        {
            return false;
        }

        if (this.hasCursor && exactTick - this.lastCursorTick <= CURSOR_TICK_THRESHOLD)
        {
            return false;
        }

        if (this.hasCursor && Math.abs(tx - this.lastCursorTx) <= CURSOR_POS_THRESHOLD && Math.abs(ty - this.lastCursorTy) <= CURSOR_POS_THRESHOLD)
        {
            return false;
        }

        if (!this.hasCursor && exactTick > CURSOR_HOLD_OFFSET)
        {
            Transform hold = new Transform();

            hold.translate.set(tx, ty, 0F);
            PovActionClip.linear(hud.cursorLayout, Math.max(0F, exactTick - CURSOR_HOLD_OFFSET), hold);
        }

        Transform layout = new Transform();

        layout.translate.set(tx, ty, 0F);
        PovActionClip.linear(hud.cursorLayout, exactTick, layout);

        this.hasCursor = true;
        this.lastCursorTick = exactTick;
        this.lastCursorTx = tx;
        this.lastCursorTy = ty;

        return true;
    }


    /**
     * Closes any active GUI clip cleanly at {@code endTick}.
     */
    public void finish(RecordedHudData hud, int endTick)
    {
        this.closeActiveClip(hud, endTick);
    }


    private void openClip(RecordedPovActions actions, Screen screen, String guiId, int tick)
    {
        this.activeClip = new GuiPovActionClip();
        this.activeClip.tick.set(tick);
        this.activeClip.duration.set(1);
        this.activeClip.layer.set(RecordedPovActions.LAYER_GUI);
        this.activeClip.guiId.set(guiId);
        this.activeGuiId = guiId;

        String title = screen.getTitle() == null ? "" : screen.getTitle().getString();

        if (!title.isEmpty() && !title.equals(this.activeClip.getSchema().defaultTitle()))
        {
            this.activeClip.guiTitle.set(title);
        }

        PovActionClip.constant(this.activeClip.guiOpacity, 0F, 1F);
        PovActionClip.constant(this.activeClip.bgOpacity, 0F, GuiSlotSchema.GUI_GAMEMODE_SWITCHER.equals(guiId) ? 0F : 1F);
        PovActionClip.constant(this.activeClip.cursorVisible, 0F, true);

        actions.addClip(this.activeClip);

        this.lastContainerSlots = "";
        this.lastCraftingSlots = "";
        this.lastDragSlots = "";
        this.lastCursorItem = null;
        this.lastRecordedMouseMask = -1;
        this.lastRecordedScroll = 0F;
        this.lastChannelValues.clear();

        BBSLog.info("POV", "GUI_OPEN", "guiId", guiId, "screen", screen.getClass().getSimpleName(), "tick", tick, "title", title);
    }


    private void closeActiveClip(RecordedHudData hud, int tick)
    {
        if (this.activeClip == null)
        {
            return;
        }

        int dur = Math.max(1, tick - this.activeClip.tick.get());

        this.activeClip.duration.set(dur);
        this.activeClip.trimToRecording(this.activeClip.tick.get() + dur);

        if (hud != null)
        {
            if (this.lastCursorVisible)
            {
                PovActionClip.constant(hud.cursorVisible, (float) tick, false);
                this.lastCursorVisible = false;
            }

            if (this.lastCursorItem != null && !this.lastCursorItem.isEmpty())
            {
                PovActionClip.constant(hud.cursorItem, (float) tick, ItemStack.EMPTY);
            }
        }

        String closedGuiId = this.activeGuiId;

        this.activeClip = null;
        this.activeGuiId = "";
        this.lastCursorItem = null;
        this.hasCursor = false;
        this.lastChannelValues.clear();

        BBSLog.info("POV", "GUI_CLOSE", "guiId", closedGuiId, "tick", tick, "duration", dur);

        if (GuiSlotSchema.GUI_SIGN.equals(closedGuiId))
        {
            BBSLog.info("POV", "SIGN_EDIT", "phase", "close", "tick", tick, "duration", dur);
        }
    }


    private void recordHeldRow(MinecraftClient mc, Screen screen, RecordedHudData hud, int rel, int tick)
    {
        if (hud != null && !this.lastCursorVisible)
        {
            PovActionClip.constant(hud.cursorVisible, (float) tick, true);
            this.lastCursorVisible = true;
        }

        if (this.currentMouseMask != this.lastRecordedMouseMask)
        {
            PovActionClip.constant(this.activeClip.mouseButtons, (float) rel, this.currentMouseMask);
            this.lastRecordedMouseMask = this.currentMouseMask;
        }

        if (Math.abs(this.pendingScrollDelta) > 0.001F || Math.abs(this.lastRecordedScroll) > 0.001F)
        {
            PovActionClip.constant(this.activeClip.mouseScroll, (float) rel, this.pendingScrollDelta);
            this.lastRecordedScroll = this.pendingScrollDelta;
            this.pendingScrollDelta = 0F;
        }

        if (!(screen instanceof HandledScreen<?> handled))
        {
            return;
        }

        ScreenHandler handler = handled.getScreenHandler();

        if (handler == null)
        {
            return;
        }

        ItemStack cursor = handler.getCursorStack();
        ItemStack safeCursor = cursor == null || cursor.isEmpty() ? ItemStack.EMPTY : cursor;

        if (this.lastCursorItem == null || !ItemStack.areEqual(safeCursor, this.lastCursorItem))
        {
            ItemStack copy = safeCursor.isEmpty() ? ItemStack.EMPTY : safeCursor.copy();

            PovActionClip.constant(this.activeClip.cursorItem, (float) rel, copy);

            if (hud != null)
            {
                PovActionClip.constant(hud.cursorItem, (float) tick, copy.copy());
            }

            this.lastCursorItem = copy.copy();
        }

        this.recordHandlerSlots(handler, rel);
        this.recordDragSplit(handled, handler, safeCursor, rel);
    }


    private void recordHandlerSlots(ScreenHandler handler, int rel)
    {
        if (GuiSlotSchema.GUI_CREATIVE_INVENTORY.equals(this.activeGuiId))
        {
            return;
        }

        Map<Integer, ItemStack> containerMap = new LinkedHashMap<>();
        Map<Integer, ItemStack> craftingMap = new LinkedHashMap<>();
        GuiSlotSchema schema = this.activeClip.getSchema();
        int craftingCount = schema.craftingSlots().size();
        int containerIndex = 0;

        for (Slot slot : handler.slots)
        {
            if (slot.inventory instanceof PlayerInventory)
            {
                continue;
            }

            ItemStack stack = slot.getStack();

            if (craftingCount > 0 && containerIndex < craftingCount)
            {
                if (stack != null && !stack.isEmpty())
                {
                    int mapped = GuiSlotSchema.GUI_CRAFTER.equals(this.activeGuiId)
                        ? containerIndex
                        : (containerIndex == 0 ? craftingCount - 1 : containerIndex - 1);

                    craftingMap.put(mapped, stack.copy());
                }
            }
            else if (stack != null && !stack.isEmpty())
            {
                int slotIdx = craftingCount > 0 ? containerIndex - craftingCount : containerIndex;

                containerMap.put(slotIdx, stack.copy());
            }

            containerIndex += 1;
        }

        String containerStr = GuiSlotChannels.serializeSlots(containerMap);
        String craftingStr = GuiSlotChannels.serializeSlots(craftingMap);

        if (rel == 0 || !containerStr.equals(this.lastContainerSlots))
        {
            this.activeClip.slotChannels.setSlotsAt(this.activeGuiId, GuiSlotChannels.GUI_SLOTS, (float) rel, containerMap);
            this.lastContainerSlots = containerStr;
        }

        if (craftingCount > 0 && (rel == 0 || !craftingStr.equals(this.lastCraftingSlots)))
        {
            this.activeClip.slotChannels.setSlotsAt(this.activeGuiId, GuiSlotChannels.CRAFTING_GRID, (float) rel, craftingMap);
            this.lastCraftingSlots = craftingStr;
        }
    }


    private void recordDragSplit(HandledScreen<?> handled, ScreenHandler handler, ItemStack cursorStack, int rel)
    {
        String dragStr = "";

        if (handled instanceof HandledScreenPovAccessor accessor && accessor.bbs$isCursorDragging() && !cursorStack.isEmpty())
        {
            Set<Slot> dragSlots = accessor.bbs$getCursorDragSlots();

            if (dragSlots != null && !dragSlots.isEmpty())
            {
                List<String> keys = new ArrayList<>();
                GuiSlotSchema schema = this.activeClip.getSchema();
                int craftingCount = schema.craftingSlots().size();

                for (Slot slot : dragSlots)
                {
                    String key = this.resolveSlotKey(handler, slot, craftingCount);

                    if (key != null)
                    {
                        keys.add(key);
                    }
                }

                String itemId = Registries.ITEM.getId(cursorStack.getItem()).toString();

                dragStr = formatDragSlots(accessor.bbs$getHeldButtonType(), cursorStack.getCount(), itemId, keys);
            }
        }

        if (!dragStr.equals(this.lastDragSlots))
        {
            PovActionClip.constant(this.activeClip.guiDragSlots, (float) rel, dragStr);
            this.lastDragSlots = dragStr;
        }
    }


    private String resolveSlotKey(ScreenHandler handler, Slot target, int craftingCount)
    {
        if (target.inventory instanceof PlayerInventory)
        {
            int idx = target.getIndex();

            if (idx >= 0 && idx < 9)
            {
                return "hotbar_" + idx;
            }

            if (idx >= 9 && idx < 36)
            {
                return "inv_" + (idx - 9);
            }

            return null;
        }

        int containerIndex = 0;

        for (Slot slot : handler.slots)
        {
            if (slot.inventory instanceof PlayerInventory)
            {
                continue;
            }

            if (slot == target)
            {
                if (craftingCount > 0 && containerIndex < craftingCount)
                {
                    int mapped = GuiSlotSchema.GUI_CRAFTER.equals(this.activeGuiId)
                        ? containerIndex
                        : (containerIndex == 0 ? craftingCount - 1 : containerIndex - 1);

                    return "craft_" + mapped;
                }

                return "slot_" + (craftingCount > 0 ? containerIndex - craftingCount : containerIndex);
            }

            containerIndex += 1;
        }

        return null;
    }


    private void extractScreenSpecific(MinecraftClient mc, Screen screen, String guiId, int rel)
    {
        if (screen instanceof RecipeBookProvider provider)
        {
            this.extractRecipeBook(provider.getRecipeBookWidget(), rel);
        }

        if (screen instanceof AnvilScreen anvil)
        {
            this.extractAnvil(anvil, rel);
        }
        else if (screen instanceof BeaconScreen beacon)
        {
            this.extractBeacon(beacon, rel);
        }
        else if (screen instanceof BookScreen book)
        {
            this.extractBook(book, rel);
        }
        else if (screen instanceof BookEditScreen edit)
        {
            this.extractBookEdit(edit, rel);
        }
        else if (screen instanceof AbstractSignEditScreen sign)
        {
            this.extractSignEdit(sign, rel);
        }
        else if (screen instanceof BrewingStandScreen brewing)
        {
            BrewingStandScreenHandler handler = brewing.getScreenHandler();
            float progress = handler.getBrewTime() > 0 ? MathUtils.clamp(1F - handler.getBrewTime() / 400F, 0F, 1F) : 0F;
            float fuel = MathUtils.clamp(handler.getFuel() / 20F, 0F, 1F);

            this.putFloat(GuiSlotChannels.BREW_PROGRESS, rel, progress);
            this.putFloat(GuiSlotChannels.BREW_FUEL, rel, fuel);
        }
        else if (screen instanceof CartographyTableScreen carto)
        {
            this.extractCartography(carto, rel);
        }
        else if (screen instanceof CrafterScreen crafter)
        {
            this.extractCrafter(crafter, rel);
        }
        else if (screen instanceof CreativeInventoryScreen creative)
        {
            this.extractCreative(creative, rel);
        }
        else if (screen instanceof EnchantmentScreen enchant)
        {
            this.extractEnchanting(mc, enchant, rel);
        }
        else if (screen instanceof AbstractFurnaceScreen<?> furnace)
        {
            AbstractFurnaceScreenHandler handler = furnace.getScreenHandler();
            float burn = handler.isBurning() ? MathUtils.clamp(handler.getFuelProgress(), 0F, 1F) : 0F;
            float cook = MathUtils.clamp(handler.getCookProgress(), 0F, 1F);

            this.putFloat(GuiSlotChannels.BURN_PROGRESS, rel, burn);
            this.putFloat(GuiSlotChannels.COOK_PROGRESS, rel, cook);
        }
        else if (screen instanceof GameModeSelectionScreen)
        {
            this.extractGamemodeSwitcher(screen, rel);
        }
        else if (screen instanceof GrindstoneScreen grind)
        {
            GrindstoneScreenHandler handler = grind.getScreenHandler();
            boolean hasIn = !handler.getSlot(0).getStack().isEmpty() || !handler.getSlot(1).getStack().isEmpty();

            this.putBool(GuiSlotChannels.GRINDSTONE_ERROR, rel, hasIn && handler.getSlot(2).getStack().isEmpty());
        }
        else if (screen instanceof HorseScreen horseScreen)
        {
            this.extractMount(horseScreen, rel);
        }
        else if (screen instanceof LoomScreen loom)
        {
            this.extractLoom(loom, rel);
        }
        else if (screen instanceof SmithingScreen smithing)
        {
            SmithingScreenHandler handler = smithing.getScreenHandler();
            boolean hasIn = !handler.getSlot(0).getStack().isEmpty() || !handler.getSlot(1).getStack().isEmpty() || !handler.getSlot(2).getStack().isEmpty();

            this.putBool(GuiSlotChannels.SMITHING_ERROR, rel, hasIn && handler.getSlot(3).getStack().isEmpty());
        }
        else if (screen instanceof StonecutterScreen stonecutter)
        {
            this.extractStonecutter(stonecutter, rel);
        }
        else if (screen instanceof MerchantScreen merchant)
        {
            this.extractMerchant(merchant, rel);
        }
    }


    private void extractRecipeBook(RecipeBookWidget widget, int rel)
    {
        if (widget == null)
        {
            return;
        }

        boolean open = widget.isOpen();

        this.putBool(GuiSlotChannels.RECIPE_BOOK_OPEN, rel, open);

        if (!open || !(widget instanceof RecipeBookWidgetPovAccessor accessor))
        {
            return;
        }

        ToggleButtonWidget filterBtn = accessor.bbs$getToggleCraftableButton();

        if (filterBtn != null)
        {
            this.putBool(GuiSlotChannels.RECIPE_BOOK_FILTER, rel, filterBtn.isToggled());
        }

        RecipeGroupButtonWidget currentTab = accessor.bbs$getCurrentTab();
        List<RecipeGroupButtonWidget> tabs = accessor.bbs$getTabButtons();

        if (currentTab != null && tabs != null)
        {
            this.putInt(GuiSlotChannels.RECIPE_BOOK_TAB, rel, Math.max(0, tabs.indexOf(currentTab)));
        }

        if (accessor.bbs$getRecipesArea() instanceof RecipeBookResultsPovAccessor results)
        {
            this.putInt(GuiSlotChannels.RECIPE_BOOK_PAGE, rel, Math.max(0, results.bbs$getCurrentPage()));
        }

        TextFieldWidget searchField = accessor.bbs$getSearchField();

        if (searchField != null)
        {
            this.putString(GuiSlotChannels.RECIPE_BOOK_SEARCH, rel, searchField.getText() == null ? "" : searchField.getText());
        }
    }


    private void extractAnvil(AnvilScreen anvil, int rel)
    {
        AnvilScreenHandler handler = anvil.getScreenHandler();
        String name = "";

        if (anvil instanceof AnvilScreenPovAccessor accessor && accessor.bbs$getNameField() != null)
        {
            name = accessor.bbs$getNameField().getText();
        }

        int cost = handler.getLevelCost();
        boolean hasTwo = !handler.getSlot(0).getStack().isEmpty() && !handler.getSlot(1).getStack().isEmpty();
        boolean tooExpensive = cost >= 40 || (hasTwo && handler.getSlot(2).getStack().isEmpty());

        this.putString(GuiSlotChannels.ANVIL_NAME, rel, name == null ? "" : name);
        this.putInt(GuiSlotChannels.ANVIL_COST, rel, Math.max(0, cost));
        this.putBool(GuiSlotChannels.ANVIL_TOO_EXPENSIVE, rel, tooExpensive);
    }


    private void extractBeacon(BeaconScreen beacon, int rel)
    {
        BeaconScreenHandler handler = beacon.getScreenHandler();
        RegistryEntry<StatusEffect> primary = handler.getPrimaryEffect();
        RegistryEntry<StatusEffect> secondary = handler.getSecondaryEffect();

        this.putInt(GuiSlotChannels.BEACON_LEVELS, rel, MathUtils.clamp(handler.getProperties(), 0, 4));
        this.putString(GuiSlotChannels.BEACON_PRIMARY, rel, primary == null ? "" : primary.getIdAsString());
        this.putString(GuiSlotChannels.BEACON_SECONDARY, rel, secondary == null ? "" : secondary.getIdAsString());
        this.putBool(GuiSlotChannels.BEACON_CONFIRM_ACTIVE, rel, handler.hasPayment() && primary != null);
    }


    private void extractBook(BookScreen book, int rel)
    {
        this.putBool(GuiSlotChannels.BOOK_WRITABLE, rel, false);
        this.putBool(GuiSlotChannels.BOOK_SIGNING, rel, false);

        if (!(book instanceof BookScreenPovAccessor accessor))
        {
            return;
        }

        BookScreen.Contents contents = accessor.bbs$getContents();
        List<String> pages = new ArrayList<>();

        if (contents != null)
        {
            for (Text pageText : contents.pages())
            {
                pages.add(pageText == null ? "" : pageText.getString());
            }
        }

        this.putInt(GuiSlotChannels.BOOK_PAGE, rel, Math.max(0, accessor.bbs$getPageIndex()));
        this.putString(GuiSlotChannels.BOOK_PAGES, rel, String.join(BookScreenRenderer.PAGE_SEP, pages));
    }


    private void extractBookEdit(BookEditScreen edit, int rel)
    {
        this.putBool(GuiSlotChannels.BOOK_WRITABLE, rel, true);

        if (!(edit instanceof BookEditScreenPovAccessor accessor))
        {
            return;
        }

        List<String> pages = accessor.bbs$getPages();

        this.putBool(GuiSlotChannels.BOOK_SIGNING, rel, accessor.bbs$isSigning());
        this.putInt(GuiSlotChannels.BOOK_PAGE, rel, Math.max(0, accessor.bbs$getCurrentPage()));
        this.putString(GuiSlotChannels.BOOK_PAGES, rel, pages == null ? "" : String.join(BookScreenRenderer.PAGE_SEP, pages));
        this.putString(GuiSlotChannels.BOOK_TITLE, rel, accessor.bbs$getTitle() == null ? "" : accessor.bbs$getTitle());
    }


    private void extractSignEdit(AbstractSignEditScreen sign, int rel)
    {
        if (!(sign instanceof AbstractSignEditScreenPovAccessor accessor))
        {
            return;
        }

        String[] raw = accessor.bbs$getMessages();
        String[] lines = new String[] {"", "", "", ""};

        if (raw != null)
        {
            for (int i = 0; i < 4 && i < raw.length; i++)
            {
                lines[i] = raw[i] == null ? "" : raw[i];
            }
        }

        WoodType woodType = accessor.bbs$getSignType();
        String joinedLines = String.join(SignScreenRenderer.LINE_SEP, lines);
        int row = Math.max(0, Math.min(3, accessor.bbs$getCurrentRow()));
        String wood = woodType == null ? "oak" : woodType.name();
        boolean hanging = sign instanceof HangingSignEditScreen;
        boolean hadSign = this.lastChannelValues.containsKey(GuiSlotChannels.SIGN_LINES);
        boolean changed = !joinedLines.equals(this.lastChannelValues.get(GuiSlotChannels.SIGN_LINES))
            || !Integer.valueOf(row).equals(this.lastChannelValues.get(GuiSlotChannels.SIGN_ROW))
            || !wood.equals(this.lastChannelValues.get(GuiSlotChannels.SIGN_WOOD))
            || !Boolean.valueOf(hanging).equals(this.lastChannelValues.get(GuiSlotChannels.SIGN_HANGING));

        this.putString(GuiSlotChannels.SIGN_LINES, rel, joinedLines);
        this.putInt(GuiSlotChannels.SIGN_ROW, rel, row);
        this.putString(GuiSlotChannels.SIGN_WOOD, rel, wood);
        this.putBool(GuiSlotChannels.SIGN_HANGING, rel, hanging);

        if (changed)
        {
            BBSLog.info(
                "POV", "SIGN_EDIT",
                "phase", hadSign ? "change" : "open",
                "rel", rel,
                "row", row,
                "wood", wood,
                "hanging", hanging,
                "lineLen", joinedLines.length()
            );
        }
    }


    private void extractCartography(CartographyTableScreen carto, int rel)
    {
        ItemStack map = carto.getScreenHandler().getSlot(0).getStack();
        ItemStack mat = carto.getScreenHandler().getSlot(1).getStack();
        ItemStack out = carto.getScreenHandler().getSlot(2).getStack();
        int mode = 0;

        if (!map.isEmpty())
        {
            if (out.isEmpty() && !mat.isEmpty())
            {
                mode = 5;
            }
            else if (mat.isOf(Items.MAP))
            {
                mode = 2;
            }
            else if (mat.isOf(Items.PAPER))
            {
                mode = 3;
            }
            else if (mat.isOf(Items.GLASS_PANE))
            {
                mode = 4;
            }
            else
            {
                mode = 1;
            }
        }

        this.putInt(GuiSlotChannels.CARTOGRAPHY_MODE, rel, mode);
    }


    private void extractCrafter(CrafterScreen crafter, int rel)
    {
        CrafterScreenHandler handler = crafter.getScreenHandler();
        List<String> disabled = new ArrayList<>();

        for (int i = 0; i < 9; i++)
        {
            if (handler.isSlotDisabled(i))
            {
                disabled.add(String.valueOf(i));
            }
        }

        this.putString(GuiSlotChannels.CRAFTER_DISABLED_SLOTS, rel, String.join(",", disabled));
        this.putBool(GuiSlotChannels.CRAFTER_POWERED, rel, handler.isTriggered());
    }


    private void extractCreative(CreativeInventoryScreen creative, int rel)
    {
        ItemGroup selected = CreativeInventoryScreenPovAccessor.bbs$getSelectedTab();
        List<ItemGroup> tabs = CreativeInventoryTabs.getTabs();
        int tabIndex = selected == null ? 0 : Math.max(0, tabs.indexOf(selected));
        String tabId = CreativeInventoryTabs.getTabId(selected);

        this.putInt(GuiSlotChannels.CREATIVE_TAB, rel, tabIndex);
        this.putString(GuiSlotChannels.CREATIVE_TAB_ID, rel, tabId);

        if (creative instanceof FabricCreativeInventoryScreen fabricCreative)
        {
            this.putInt(GuiSlotChannels.CREATIVE_PAGE, rel, Math.max(0, fabricCreative.getCurrentPage()));
        }

        if (creative instanceof CreativeInventoryScreenPovAccessor accessor)
        {
            TextFieldWidget search = accessor.bbs$getSearchBox();

            this.putFloat(GuiSlotChannels.CREATIVE_SCROLL, rel, MathUtils.clamp(accessor.bbs$getScrollPosition(), 0F, 1F));
            this.putString(GuiSlotChannels.CREATIVE_SEARCH, rel, search == null || search.getText() == null ? "" : search.getText());
        }
    }


    private void extractEnchanting(MinecraftClient mc, EnchantmentScreen enchant, int rel)
    {
        EnchantmentScreenHandler handler = enchant.getScreenHandler();

        this.putInt(GuiSlotChannels.ENCHANT_SEED, rel, handler.getSeed());
        this.putInt(GuiSlotChannels.ENCHANT_OFFER_0_LEVEL, rel, handler.enchantmentPower[0]);
        this.putInt(GuiSlotChannels.ENCHANT_OFFER_1_LEVEL, rel, handler.enchantmentPower[1]);
        this.putInt(GuiSlotChannels.ENCHANT_OFFER_2_LEVEL, rel, handler.enchantmentPower[2]);
        this.putInt(GuiSlotChannels.ENCHANT_OFFER_0_COST, rel, 1);
        this.putInt(GuiSlotChannels.ENCHANT_OFFER_1_COST, rel, 2);
        this.putInt(GuiSlotChannels.ENCHANT_OFFER_2_COST, rel, 3);

        int hovered = -1;

        if (mc.getWindow() != null)
        {
            int sw = mc.getWindow().getScaledWidth();
            int sh = mc.getWindow().getScaledHeight();
            double mx = mc.mouse.getX() * sw / Math.max(1, mc.getWindow().getWidth());
            double my = mc.mouse.getY() * sh / Math.max(1, mc.getWindow().getHeight());
            int guiX = (sw - 176) / 2;
            int guiY = (sh - 166) / 2;

            for (int i = 0; i < 3; i++)
            {
                if (mx >= guiX + 60 && mx < guiX + 168 && my >= guiY + 14 + 19 * i && my < guiY + 33 + 19 * i)
                {
                    hovered = i;

                    break;
                }
            }
        }

        this.putInt(GuiSlotChannels.ENCHANT_HOVERED, rel, hovered);
    }


    private void extractGamemodeSwitcher(Screen screen, int rel)
    {
        if (screen instanceof GameModeAccess access)
        {
            this.putInt(GuiSlotChannels.GAMEMODE_SELECTED, rel, access.bbs$getSelectedIndex());
            this.putInt(GuiSlotChannels.GAMEMODE_PREVIOUS, rel, access.bbs$getPreviousIndex());
        }
    }


    private void extractMount(HorseScreen horseScreen, int rel)
    {
        if (!(horseScreen.getScreenHandler() instanceof HorseScreenHandlerPovAccessor accessor))
        {
            return;
        }

        AbstractHorseEntity entity = accessor.bbs$getEntity();

        if (entity == null)
        {
            return;
        }

        String mountType = "horse";
        int variant = 0;
        boolean hasChest = false;

        if (entity instanceof MuleEntity mule)
        {
            mountType = "mule";
            hasChest = mule.hasChest();
        }
        else if (entity instanceof AbstractDonkeyEntity donkey)
        {
            mountType = "donkey";
            hasChest = donkey.hasChest();
        }
        else if (entity instanceof SkeletonHorseEntity)
        {
            mountType = "skeleton_horse";
        }
        else if (entity instanceof ZombieHorseEntity)
        {
            mountType = "zombie_horse";
        }
        else if (entity instanceof HorseEntity horse)
        {
            variant = horse.getVariant().getId() + horse.getMarking().getId() * 7;
        }

        this.putString(GuiSlotChannels.MOUNT_TYPE, rel, mountType);
        this.putInt(GuiSlotChannels.MOUNT_VARIANT, rel, variant);
        this.putBool(GuiSlotChannels.MOUNT_HAS_CHEST, rel, hasChest);
    }


    private void extractLoom(LoomScreen loom, int rel)
    {
        LoomScreenHandler handler = loom.getScreenHandler();

        this.putInt(GuiSlotChannels.LOOM_PATTERN_INDEX, rel, handler.getSelectedPattern());

        if (loom instanceof LoomScreenPovAccessor accessor)
        {
            this.putFloat(GuiSlotChannels.LOOM_SCROLL, rel, MathUtils.clamp(accessor.bbs$getScrollPosition(), 0F, 1F));
            this.putBool(GuiSlotChannels.LOOM_ERROR, rel, !accessor.bbs$canApplyDyePattern() && !handler.getBannerSlot().getStack().isEmpty() && !handler.getDyeSlot().getStack().isEmpty());
        }
    }


    private void extractStonecutter(StonecutterScreen stonecutter, int rel)
    {
        StonecutterScreenHandler handler = stonecutter.getScreenHandler();

        this.putInt(GuiSlotChannels.STONECUTTER_SELECTED, rel, handler.getSelectedRecipe());

        if (stonecutter instanceof StonecutterScreenPovAccessor accessor)
        {
            this.putFloat(GuiSlotChannels.STONECUTTER_SCROLL, rel, MathUtils.clamp(accessor.bbs$getScrollAmount(), 0F, 1F));
        }

        ListType recipeList = new ListType();
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc != null && mc.world != null)
        {
            for (RecipeEntry<StonecuttingRecipe> entry : handler.getAvailableRecipes())
            {
                ItemStack result = entry.value().getResult(mc.world.getRegistryManager());

                if (result != null && !result.isEmpty())
                {
                    recipeList.add(KeyframeFactories.ITEM_STACK.toData(result));
                }
            }
        }

        this.putString(GuiSlotChannels.STONECUTTER_RECIPES, rel, DataToString.toString(recipeList, true));
    }


    private void extractMerchant(MerchantScreen merchant, int rel)
    {
        MerchantScreenHandler handler = merchant.getScreenHandler();
        int level = MathUtils.clamp(handler.getLevelProgress(), 1, 5);
        int xp = Math.max(0, handler.getExperience());

        this.putInt(GuiSlotChannels.VILLAGER_LEVEL, rel, level);
        this.putInt(GuiSlotChannels.VILLAGER_XP, rel, xp);
        this.putInt(GuiSlotChannels.VILLAGER_MAX_XP, rel, Math.max(10, xp));

        if (merchant instanceof MerchantScreenPovAccessor accessor)
        {
            int selected = accessor.bbs$getSelectedIndex();
            TradeOfferList offers = handler.getRecipes();
            int overflow = Math.max(1, offers.size() - 7);
            float scroll = offers.size() > 7 ? MathUtils.clamp(accessor.bbs$getIndexStartOffset() / (float) overflow, 0F, 1F) : 0F;

            this.putInt(GuiSlotChannels.VILLAGER_SELECTED, rel, selected);
            this.putFloat(GuiSlotChannels.VILLAGER_SCROLL, rel, scroll);
        }

        ListType tradeList = new ListType();

        for (TradeOffer offer : handler.getRecipes())
        {
            MapType row = new MapType();

            row.put("buyA", KeyframeFactories.ITEM_STACK.toData(offer.getDisplayedFirstBuyItem()));
            row.put("buyB", KeyframeFactories.ITEM_STACK.toData(offer.getDisplayedSecondBuyItem()));
            row.put("sell", KeyframeFactories.ITEM_STACK.toData(offer.getSellItem()));
            row.putInt("origA", offer.getOriginalFirstBuyItem().getCount());
            row.putInt("uses", offer.getUses());
            row.putInt("maxUses", offer.getMaxUses());
            tradeList.add(row);
        }

        this.putString(GuiSlotChannels.VILLAGER_TRADES, rel, DataToString.toString(tradeList, true));
    }


    private void putBool(String channelName, int rel, boolean value)
    {
        Object prev = this.lastChannelValues.get(channelName);

        if (prev instanceof Boolean b && b == value)
        {
            return;
        }

        KeyframeChannel<Boolean> channel = this.activeClip.slotChannels.getBooleanChannel(this.activeGuiId, channelName);

        PovActionClip.constant(channel, (float) rel, value);
        this.lastChannelValues.put(channelName, value);
    }


    private void putInt(String channelName, int rel, int value)
    {
        Object prev = this.lastChannelValues.get(channelName);

        if (prev instanceof Integer i && i == value)
        {
            return;
        }

        KeyframeChannel<Integer> channel = this.activeClip.slotChannels.getIntChannel(this.activeGuiId, channelName);

        PovActionClip.constant(channel, (float) rel, value);
        this.lastChannelValues.put(channelName, value);
    }


    private void putFloat(String channelName, int rel, float value)
    {
        Object prev = this.lastChannelValues.get(channelName);

        if (prev instanceof Float f && Math.abs(f - value) <= 0.0005F)
        {
            return;
        }

        KeyframeChannel<Float> channel = this.activeClip.slotChannels.getFloatChannel(this.activeGuiId, channelName);

        PovActionClip.linear(channel, (float) rel, value);
        this.lastChannelValues.put(channelName, value);
    }


    private void putString(String channelName, int rel, String value)
    {
        String safe = value == null ? "" : value;
        Object prev = this.lastChannelValues.get(channelName);

        if (prev instanceof String s && s.equals(safe))
        {
            return;
        }

        KeyframeChannel<String> channel = this.activeClip.slotChannels.getStringChannel(this.activeGuiId, channelName);

        PovActionClip.constant(channel, (float) rel, safe);
        this.lastChannelValues.put(channelName, safe);
    }


    /**
     * Duck interface implemented by {@code GameModeSelectionScreenPovAccessor}.
     */
    public interface GameModeAccess
    {
        public int bbs$getSelectedIndex();

        public int bbs$getPreviousIndex();
    }
}
