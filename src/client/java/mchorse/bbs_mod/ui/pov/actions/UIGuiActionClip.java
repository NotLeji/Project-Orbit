package mchorse.bbs_mod.ui.pov.actions;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.item.ItemStack;

import java.util.List;

/**
 * Panel-first inspector for {@link GuiPovActionClip} supporting all 29 GUI types,
 * visual slot editing via {@link UIGuiSlotEditor}, screen-specific parameters,
 * recipe book toggles, and embedded {@code "Edit Keyframes"}.
 */
public class UIGuiActionClip extends UIPovActionClip<GuiPovActionClip>
{
    private static final List<String> BEACON_PRIMARY_EFFECTS = List.of(
        "", "minecraft:speed", "minecraft:haste", "minecraft:resistance", "minecraft:jump_boost", "minecraft:strength"
    );
    private static final List<String> BEACON_SECONDARY_EFFECTS = List.of("", "minecraft:regeneration");
    private static final List<String> CARTOGRAPHY_MODES = List.of("None", "Map", "Duplicate", "Scaled", "Locked", "Error");
    private static final List<String> GAMEMODE_NAMES = List.of("Creative", "Survival", "Adventure", "Spectator");
    private static final List<String> MOUNT_TYPES = List.of("horse", "donkey", "mule", "skeleton_horse", "zombie_horse");
    private static final List<String> CREATIVE_TABS = List.of(
        "minecraft:building_blocks", "minecraft:colored_blocks", "minecraft:natural_blocks",
        "minecraft:functional_blocks", "minecraft:redstone_blocks", "minecraft:hotbar",
        "minecraft:search", "minecraft:tools_and_utilities", "minecraft:combat",
        "minecraft:food_and_drinks", "minecraft:ingredients", "minecraft:spawn_eggs",
        "minecraft:op_blocks", "minecraft:inventory"
    );

    public UIButton guiTypeButton;
    public UITextbox guiTitle;
    public UIPropTransform guiLayoutTransform;
    public UITrackpad guiOpacity;
    public UITrackpad bgOpacity;
    public UIToggle cursorVisible;
    public UIItemStack cursorItem;
    public UIGuiSlotEditor slotEditor;

    public UISection recipeBookSection;
    public UIToggle recipeBookOpen;
    public UIToggle recipeBookFilter;
    public UITrackpad recipeBookTab;
    public UITrackpad recipeBookPage;
    public UITextbox recipeBookSearch;

    public UISection screenSection;
    public UITextbox anvilName;
    public UITrackpad anvilCost;
    public UIToggle anvilTooExpensive;
    public UITrackpad beaconLevels;
    public UIButton beaconPrimaryButton;
    public UIButton beaconSecondaryButton;
    public UIToggle beaconConfirmActive;
    public UIToggle bookWritable;
    public UIToggle bookSigning;
    public UITrackpad bookPage;
    public UITextbox bookTitle;
    public UITextbox bookAuthor;
    public UITextbox bookPages;
    public UITextbox signLines;
    public UITrackpad signRow;
    public UITextbox signWood;
    public UIToggle signHanging;
    public UITrackpad brewProgress;
    public UITrackpad brewFuel;
    public UIButton cartographyModeButton;
    public UIToggle crafterPowered;
    public UITextbox crafterDisabledSlots;
    public UIButton creativeTabButton;
    public UITextbox creativeSearch;
    public UITrackpad creativeScroll;
    public UITrackpad enchantSeed;
    public UITrackpad enchantHovered;
    public UITrackpad enchantOffer0Level;
    public UITrackpad enchantOffer1Level;
    public UITrackpad enchantOffer2Level;
    public UITrackpad enchantOffer0Cost;
    public UITrackpad enchantOffer1Cost;
    public UITrackpad enchantOffer2Cost;
    public UITextbox enchantOffer0Hint;
    public UITextbox enchantOffer1Hint;
    public UITextbox enchantOffer2Hint;
    public UITrackpad burnProgress;
    public UITrackpad cookProgress;
    public UIButton gamemodeSelectedButton;
    public UIButton gamemodePreviousButton;
    public UIToggle grindstoneError;
    public UIButton mountTypeButton;
    public UITrackpad mountVariant;
    public UIToggle mountHasChest;
    public UITrackpad loomPatternIndex;
    public UITrackpad loomScroll;
    public UIToggle loomError;
    public UIToggle smithingError;
    public UITrackpad stonecutterSelected;
    public UITrackpad stonecutterScroll;
    public UITrackpad villagerLevel;
    public UITrackpad villagerXp;
    public UITrackpad villagerMaxXp;
    public UITrackpad villagerSelected;
    public UITrackpad villagerScroll;


    public UIGuiActionClip(GuiPovActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected String getKeyframeUndoId()
    {
        return "pov_gui_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.registerKeyframeControls();
        this.registerGeneralControls();
        this.registerRecipeBookControls();
        this.registerScreenSpecificControls();
    }


    private void registerGeneralControls()
    {
        this.guiTypeButton = new UIButton(IKey.constant("GUI: " + this.clip.guiId.get()), (b) -> this.openGuiTypeMenu());
        this.bind(this.guiTypeButton, () -> this.guiTypeButton.label = IKey.constant("GUI: " + this.clip.guiId.get()));

        this.guiTitle = this.textbox(128, this.clip.guiTitle);
        this.guiTitle.placeholder(IKey.constant("Custom Title (optional)"));

        this.guiLayoutTransform = new UIPropTransform();
        this.guiLayoutTransform.callbacks(
            () -> {},
            () ->
            {
                Transform copy = this.guiLayoutTransform.getTransform().copy();

                this.writeChannelLinear(this.clip.guiLayout, copy);
            }
        );
        this.bind(this.guiLayoutTransform, () ->
        {
            this.guiLayoutTransform.setTransform(this.clip.resolveGuiLayout(this.getActionSampleTick()).copy());
        });

        this.guiOpacity = new UITrackpad((v) -> this.writeChannelLinear(this.clip.guiOpacity, v.floatValue()));
        this.guiOpacity.limit(0F, 1F);
        this.bind(this.guiOpacity, () ->
        {
            if (!this.guiOpacity.isUserEditing())
            {
                this.guiOpacity.setValue(this.clip.resolveGuiOpacity(this.getActionSampleTick()));
            }
        });

        this.bgOpacity = new UITrackpad((v) -> this.writeChannelLinear(this.clip.bgOpacity, v.floatValue()));
        this.bgOpacity.limit(0F, 1F);
        this.bind(this.bgOpacity, () ->
        {
            if (!this.bgOpacity.isUserEditing())
            {
                this.bgOpacity.setValue(this.clip.resolveBgOpacity(this.getActionSampleTick()));
            }
        });

        this.cursorVisible = new UIToggle(IKey.constant("Cursor visible"), (b) -> this.writeChannelConstant(this.clip.cursorVisible, b.getValue()));
        this.bind(this.cursorVisible, () -> this.cursorVisible.setValue(this.clip.isCursorVisible(this.getActionSampleTick())));

        this.cursorItem = new UIItemStack((stack) -> this.writeChannelConstant(this.clip.cursorItem, stack == null ? ItemStack.EMPTY : stack.copy()));
        this.bindOnDemand(this.cursorItem, () -> this.cursorItem.setStack(this.clip.resolveCursorItem(this.getActionSampleTick())));

        this.slotEditor = new UIGuiSlotEditor(this.clip, this::getActionSampleTick, this::refreshKeyframeSheets);
    }


    private void registerRecipeBookControls()
    {
        this.recipeBookOpen = this.screenToggle("Recipe Book Open", GuiSlotChannels.RECIPE_BOOK_OPEN, false);
        this.recipeBookFilter = this.screenToggle("Craftable Only", GuiSlotChannels.RECIPE_BOOK_FILTER, false);
        this.recipeBookTab = this.screenIntTrackpad(GuiSlotChannels.RECIPE_BOOK_TAB, 0, 4, 0);
        this.recipeBookPage = this.screenIntTrackpad(GuiSlotChannels.RECIPE_BOOK_PAGE, 0, 99, 0);
        this.recipeBookSearch = this.screenTextbox(GuiSlotChannels.RECIPE_BOOK_SEARCH, 128, "");
    }


    private void registerScreenSpecificControls()
    {
        this.anvilName = this.screenTextbox(GuiSlotChannels.ANVIL_NAME, 64, "");
        this.anvilCost = this.screenIntTrackpad(GuiSlotChannels.ANVIL_COST, 0, 999, 0);
        this.anvilTooExpensive = this.screenToggle("Too Expensive!", GuiSlotChannels.ANVIL_TOO_EXPENSIVE, false);

        this.beaconLevels = this.screenIntTrackpad(GuiSlotChannels.BEACON_LEVELS, 0, 4, 4);
        this.beaconPrimaryButton = new UIButton(IKey.constant("Primary: none"), (b) -> this.openListMenu(BEACON_PRIMARY_EFFECTS, GuiSlotChannels.BEACON_PRIMARY));
        this.bind(this.beaconPrimaryButton, () ->
        {
            String id = this.clip.resolveScreenString(GuiSlotChannels.BEACON_PRIMARY, this.getActionSampleTick(), "");

            this.beaconPrimaryButton.label = IKey.constant("Primary: " + (id.isEmpty() ? "none" : id));
        });

        this.beaconSecondaryButton = new UIButton(IKey.constant("Secondary: none"), (b) -> this.openListMenu(BEACON_SECONDARY_EFFECTS, GuiSlotChannels.BEACON_SECONDARY));
        this.bind(this.beaconSecondaryButton, () ->
        {
            String id = this.clip.resolveScreenString(GuiSlotChannels.BEACON_SECONDARY, this.getActionSampleTick(), "");

            this.beaconSecondaryButton.label = IKey.constant("Secondary: " + (id.isEmpty() ? "none" : id));
        });
        this.beaconConfirmActive = this.screenToggle("Confirm Active", GuiSlotChannels.BEACON_CONFIRM_ACTIVE, true);

        this.bookWritable = this.screenToggle("Writable (Edit Mode)", GuiSlotChannels.BOOK_WRITABLE, false);
        this.bookSigning = this.screenToggle("Signing Screen", GuiSlotChannels.BOOK_SIGNING, false);
        this.bookPage = this.screenIntTrackpad(GuiSlotChannels.BOOK_PAGE, 0, 99, 0);
        this.bookTitle = this.screenTextbox(GuiSlotChannels.BOOK_TITLE, 64, "");
        this.bookAuthor = this.screenTextbox(GuiSlotChannels.BOOK_AUTHOR, 64, "");
        this.bookPages = this.screenTextbox(GuiSlotChannels.BOOK_PAGES, 4096, "");

        this.signLines = this.screenTextbox(GuiSlotChannels.SIGN_LINES, 512, "");
        this.signRow = this.screenIntTrackpad(GuiSlotChannels.SIGN_ROW, 0, 3, 0);
        this.signWood = this.screenTextbox(GuiSlotChannels.SIGN_WOOD, 32, "oak");
        this.signHanging = this.screenToggle("Hanging Sign", GuiSlotChannels.SIGN_HANGING, false);

        this.brewProgress = this.screenFloatTrackpad(GuiSlotChannels.BREW_PROGRESS, 0F, 1F, 0F);
        this.brewFuel = this.screenFloatTrackpad(GuiSlotChannels.BREW_FUEL, 0F, 1F, 1F);

        this.cartographyModeButton = new UIButton(IKey.constant("Mode: None"), (b) -> this.openIndexedMenu(CARTOGRAPHY_MODES, GuiSlotChannels.CARTOGRAPHY_MODE));
        this.bind(this.cartographyModeButton, () ->
        {
            int idx = Math.max(0, Math.min(CARTOGRAPHY_MODES.size() - 1, this.clip.resolveScreenInt(GuiSlotChannels.CARTOGRAPHY_MODE, this.getActionSampleTick(), 0)));

            this.cartographyModeButton.label = IKey.constant("Mode: " + CARTOGRAPHY_MODES.get(idx));
        });

        this.crafterPowered = this.screenToggle("Redstone Powered", GuiSlotChannels.CRAFTER_POWERED, false);
        this.crafterDisabledSlots = this.screenTextbox(GuiSlotChannels.CRAFTER_DISABLED_SLOTS, 64, "");

        this.creativeTabButton = new UIButton(IKey.constant("Tab: building_blocks"), (b) -> this.openCreativeTabMenu());
        this.bind(this.creativeTabButton, () ->
        {
            String id = this.clip.resolveScreenString(GuiSlotChannels.CREATIVE_TAB_ID, this.getActionSampleTick(), "minecraft:building_blocks");

            this.creativeTabButton.label = IKey.constant("Tab: " + id);
        });
        this.creativeSearch = this.screenTextbox(GuiSlotChannels.CREATIVE_SEARCH, 128, "");
        this.creativeScroll = this.screenFloatTrackpad(GuiSlotChannels.CREATIVE_SCROLL, 0F, 1F, 0F);

        this.enchantSeed = this.screenIntTrackpad(GuiSlotChannels.ENCHANT_SEED, Integer.MIN_VALUE, Integer.MAX_VALUE, 0);
        this.enchantHovered = this.screenIntTrackpad(GuiSlotChannels.ENCHANT_HOVERED, -1, 2, -1);
        this.enchantOffer0Level = this.screenIntTrackpad(GuiSlotChannels.ENCHANT_OFFER_0_LEVEL, 0, 50, 1);
        this.enchantOffer1Level = this.screenIntTrackpad(GuiSlotChannels.ENCHANT_OFFER_1_LEVEL, 0, 50, 5);
        this.enchantOffer2Level = this.screenIntTrackpad(GuiSlotChannels.ENCHANT_OFFER_2_LEVEL, 0, 50, 30);
        this.enchantOffer0Cost = this.screenIntTrackpad(GuiSlotChannels.ENCHANT_OFFER_0_COST, 0, 3, 1);
        this.enchantOffer1Cost = this.screenIntTrackpad(GuiSlotChannels.ENCHANT_OFFER_1_COST, 0, 3, 2);
        this.enchantOffer2Cost = this.screenIntTrackpad(GuiSlotChannels.ENCHANT_OFFER_2_COST, 0, 3, 3);
        this.enchantOffer0Hint = this.screenTextbox(GuiSlotChannels.ENCHANT_OFFER_0_HINT, 64, "");
        this.enchantOffer1Hint = this.screenTextbox(GuiSlotChannels.ENCHANT_OFFER_1_HINT, 64, "");
        this.enchantOffer2Hint = this.screenTextbox(GuiSlotChannels.ENCHANT_OFFER_2_HINT, 64, "");

        this.burnProgress = this.screenFloatTrackpad(GuiSlotChannels.BURN_PROGRESS, 0F, 1F, 0F);
        this.cookProgress = this.screenFloatTrackpad(GuiSlotChannels.COOK_PROGRESS, 0F, 1F, 0F);

        this.gamemodeSelectedButton = new UIButton(IKey.constant("Selected: Creative"), (b) -> this.openIndexedMenu(GAMEMODE_NAMES, GuiSlotChannels.GAMEMODE_SELECTED));
        this.bind(this.gamemodeSelectedButton, () ->
        {
            int idx = Math.max(0, Math.min(GAMEMODE_NAMES.size() - 1, this.clip.resolveScreenInt(GuiSlotChannels.GAMEMODE_SELECTED, this.getActionSampleTick(), 0)));

            this.gamemodeSelectedButton.label = IKey.constant("Selected: " + GAMEMODE_NAMES.get(idx));
        });

        this.gamemodePreviousButton = new UIButton(IKey.constant("Previous: Survival"), (b) -> this.openIndexedMenu(GAMEMODE_NAMES, GuiSlotChannels.GAMEMODE_PREVIOUS));
        this.bind(this.gamemodePreviousButton, () ->
        {
            int idx = Math.max(0, Math.min(GAMEMODE_NAMES.size() - 1, this.clip.resolveScreenInt(GuiSlotChannels.GAMEMODE_PREVIOUS, this.getActionSampleTick(), 1)));

            this.gamemodePreviousButton.label = IKey.constant("Previous: " + GAMEMODE_NAMES.get(idx));
        });

        this.grindstoneError = this.screenToggle("Show Error X", GuiSlotChannels.GRINDSTONE_ERROR, false);

        this.mountTypeButton = new UIButton(IKey.constant("Mount: horse"), (b) -> this.openListMenu(MOUNT_TYPES, GuiSlotChannels.MOUNT_TYPE));
        this.bind(this.mountTypeButton, () ->
        {
            String fallback = GuiSlotSchema.GUI_DONKEY.equals(this.clip.guiId.get()) ? "donkey" : "horse";
            String type = this.clip.resolveScreenString(GuiSlotChannels.MOUNT_TYPE, this.getActionSampleTick(), fallback);

            this.mountTypeButton.label = IKey.constant("Mount: " + type);
        });
        this.mountVariant = this.screenIntTrackpad(GuiSlotChannels.MOUNT_VARIANT, 0, 34, 0);
        this.mountHasChest = this.screenToggle("Has Chest (15 slots)", GuiSlotChannels.MOUNT_HAS_CHEST, true);

        this.loomPatternIndex = this.screenIntTrackpad(GuiSlotChannels.LOOM_PATTERN_INDEX, -1, 64, -1);
        this.loomScroll = this.screenFloatTrackpad(GuiSlotChannels.LOOM_SCROLL, 0F, 1F, 0F);
        this.loomError = this.screenToggle("Show Error X", GuiSlotChannels.LOOM_ERROR, false);

        this.smithingError = this.screenToggle("Show Error X", GuiSlotChannels.SMITHING_ERROR, false);

        this.stonecutterSelected = this.screenIntTrackpad(GuiSlotChannels.STONECUTTER_SELECTED, -1, 64, -1);
        this.stonecutterScroll = this.screenFloatTrackpad(GuiSlotChannels.STONECUTTER_SCROLL, 0F, 1F, 0F);

        this.villagerLevel = this.screenIntTrackpad(GuiSlotChannels.VILLAGER_LEVEL, 1, 5, 1);
        this.villagerXp = this.screenIntTrackpad(GuiSlotChannels.VILLAGER_XP, 0, 1000, 0);
        this.villagerMaxXp = this.screenIntTrackpad(GuiSlotChannels.VILLAGER_MAX_XP, 1, 1000, 10);
        this.villagerSelected = this.screenIntTrackpad(GuiSlotChannels.VILLAGER_SELECTED, -1, 64, 0);
        this.villagerScroll = this.screenFloatTrackpad(GuiSlotChannels.VILLAGER_SCROLL, 0F, 1F, 0F);
    }


    private UIToggle screenToggle(String label, String channelName, boolean fallback)
    {
        UIToggle toggle = new UIToggle(IKey.constant(label), (b) ->
        {
            KeyframeChannel<Boolean> ch = this.clip.slotChannels.getBooleanChannel(this.clip.guiId.get(), channelName);

            this.writeChannelConstant(ch, b.getValue());
        });

        this.bind(toggle, () -> toggle.setValue(this.clip.resolveScreenBool(channelName, this.getActionSampleTick(), fallback)));

        return toggle;
    }


    private UITrackpad screenIntTrackpad(String channelName, int min, int max, int fallback)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            KeyframeChannel<Integer> ch = this.clip.slotChannels.getIntChannel(this.clip.guiId.get(), channelName);

            this.writeChannelConstant(ch, v.intValue());
        });

        trackpad.limit(min, max, true);
        this.bind(trackpad, () ->
        {
            if (!trackpad.isUserEditing())
            {
                trackpad.setValue(this.clip.resolveScreenInt(channelName, this.getActionSampleTick(), fallback));
            }
        });

        return trackpad;
    }


    private UITrackpad screenFloatTrackpad(String channelName, float min, float max, float fallback)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            KeyframeChannel<Float> ch = this.clip.slotChannels.getFloatChannel(this.clip.guiId.get(), channelName);

            this.writeChannelLinear(ch, v.floatValue());
        });

        trackpad.limit(min, max);
        this.bind(trackpad, () ->
        {
            if (!trackpad.isUserEditing())
            {
                trackpad.setValue(this.clip.resolveScreenFloat(channelName, this.getActionSampleTick(), fallback));
            }
        });

        return trackpad;
    }


    private UITextbox screenTextbox(String channelName, int maxLength, String fallback)
    {
        UITextbox textbox = new UITextbox(maxLength, (text) ->
        {
            KeyframeChannel<String> ch = this.clip.slotChannels.getStringChannel(this.clip.guiId.get(), channelName);

            this.writeChannelConstant(ch, text);
        });

        this.bind(textbox, () ->
        {
            if (!textbox.isFocused())
            {
                textbox.setText(this.clip.resolveScreenString(channelName, this.getActionSampleTick(), fallback));
            }
        });

        return textbox;
    }


    private void openGuiTypeMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            for (String id : GuiSlotSchema.ALL_GUI_IDS)
            {
                menu.action(Icons.LAYOUT, IKey.constant(id), () ->
                {
                    this.editor.editMultiple(this.clip.guiId, (v) -> v.set(id));
                    this.fillData();
                });
            }
        });
    }


    private void openListMenu(List<String> items, String channelName)
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            for (String item : items)
            {
                menu.action(Icons.PROPERTIES, IKey.constant(item.isEmpty() ? "(none)" : item), () ->
                {
                    KeyframeChannel<String> ch = this.clip.slotChannels.getStringChannel(this.clip.guiId.get(), channelName);

                    this.writeChannelConstant(ch, item);
                });
            }
        });
    }


    private void openIndexedMenu(List<String> labels, String channelName)
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            for (int i = 0; i < labels.size(); i++)
            {
                int index = i;

                menu.action(Icons.PROPERTIES, IKey.constant(labels.get(i)), () ->
                {
                    KeyframeChannel<Integer> ch = this.clip.slotChannels.getIntChannel(this.clip.guiId.get(), channelName);

                    this.writeChannelConstant(ch, index);
                });
            }
        });
    }


    private void openCreativeTabMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            for (int i = 0; i < CREATIVE_TABS.size(); i++)
            {
                int index = i;
                String tabId = CREATIVE_TABS.get(i);

                menu.action(Icons.BLOCK, IKey.constant(tabId), () ->
                {
                    String guiId = this.clip.guiId.get();

                    this.writeChannelConstant(this.clip.slotChannels.getIntChannel(guiId, GuiSlotChannels.CREATIVE_TAB), index);
                    this.writeChannelConstant(this.clip.slotChannels.getStringChannel(guiId, GuiSlotChannels.CREATIVE_TAB_ID), tabId);
                });
            }
        });
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.constant("GUI"),
            this.guiTypeButton,
            this.guiTitle,
            UI.label(IKey.constant("Layout")),
            this.guiLayoutTransform,
            UI.label(IKey.constant("GUI Opacity / BG Opacity")),
            UI.row(this.guiOpacity, this.bgOpacity),
            this.cursorVisible,
            UI.label(IKey.constant("Cursor Item")),
            this.cursorItem,
            this.slotEditor,
            this.editKeyframes
        ));

        this.recipeBookSection = this.section(
            IKey.constant("Recipe Book"),
            this.recipeBookOpen,
            this.recipeBookFilter,
            UI.label(IKey.constant("Tab / Page")),
            UI.row(this.recipeBookTab, this.recipeBookPage),
            UI.label(IKey.constant("Search")),
            this.recipeBookSearch
        );
        this.panels.add(this.recipeBookSection);

        this.screenSection = this.section(IKey.constant("Screen Options"));
        this.panels.add(this.screenSection);
    }


    private void rebuildScreenSection()
    {
        if (this.screenSection == null)
        {
            return;
        }

        this.screenSection.fields.removeAll();

        String guiId = this.clip.guiId.get();

        if (GuiSlotSchema.GUI_ANVIL.equals(guiId))
        {
            this.screenSection.fields.add(UI.label(IKey.constant("Anvil Name")), this.anvilName, UI.label(IKey.constant("Repair Cost")), this.anvilCost, this.anvilTooExpensive);
        }
        else if (GuiSlotSchema.GUI_BEACON.equals(guiId))
        {
            this.screenSection.fields.add(UI.label(IKey.constant("Pyramid Levels (0..4)")), this.beaconLevels, this.beaconPrimaryButton, this.beaconSecondaryButton, this.beaconConfirmActive);
        }
        else if (GuiSlotSchema.GUI_BOOK.equals(guiId))
        {
            this.screenSection.fields.add(this.bookWritable, this.bookSigning, UI.label(IKey.constant("Page Index")), this.bookPage, UI.label(IKey.constant("Title")), this.bookTitle, UI.label(IKey.constant("Author")), this.bookAuthor, UI.label(IKey.constant("Pages (\\u001e separated)")), this.bookPages);
        }
        else if (GuiSlotSchema.GUI_SIGN.equals(guiId))
        {
            this.screenSection.fields.add(this.signHanging, UI.label(IKey.constant("Active Row (0..3)")), this.signRow, UI.label(IKey.constant("Wood Type")), this.signWood, UI.label(IKey.constant("Lines (\\u001e separated)")), this.signLines);
        }
        else if (GuiSlotSchema.GUI_BREWING_STAND.equals(guiId))
        {
            this.screenSection.fields.add(UI.label(IKey.constant("Brew Progress / Fuel")), UI.row(this.brewProgress, this.brewFuel));
        }
        else if (GuiSlotSchema.GUI_CARTOGRAPHY_TABLE.equals(guiId))
        {
            this.screenSection.fields.add(this.cartographyModeButton);
        }
        else if (GuiSlotSchema.GUI_CRAFTER.equals(guiId))
        {
            this.screenSection.fields.add(this.crafterPowered, UI.label(IKey.constant("Disabled Slots (e.g. 0,4)")), this.crafterDisabledSlots);
        }
        else if (GuiSlotSchema.GUI_CREATIVE_INVENTORY.equals(guiId))
        {
            this.screenSection.fields.add(this.creativeTabButton, UI.label(IKey.constant("Search")), this.creativeSearch, UI.label(IKey.constant("Scroll")), this.creativeScroll);
        }
        else if (GuiSlotSchema.GUI_ENCHANTING_TABLE.equals(guiId))
        {
            this.screenSection.fields.add(
                UI.label(IKey.constant("Seed / Hovered Slot")),
                UI.row(this.enchantSeed, this.enchantHovered),
                UI.label(IKey.constant("Offer 1 (Lvl / Cost / Hint)")),
                UI.row(this.enchantOffer0Level, this.enchantOffer0Cost),
                this.enchantOffer0Hint,
                UI.label(IKey.constant("Offer 2 (Lvl / Cost / Hint)")),
                UI.row(this.enchantOffer1Level, this.enchantOffer1Cost),
                this.enchantOffer1Hint,
                UI.label(IKey.constant("Offer 3 (Lvl / Cost / Hint)")),
                UI.row(this.enchantOffer2Level, this.enchantOffer2Cost),
                this.enchantOffer2Hint
            );
        }
        else if (GuiSlotSchema.GUI_FURNACE.equals(guiId) || GuiSlotSchema.GUI_BLAST_FURNACE.equals(guiId) || GuiSlotSchema.GUI_SMOKER.equals(guiId))
        {
            this.screenSection.fields.add(UI.label(IKey.constant("Burn / Cook Progress")), UI.row(this.burnProgress, this.cookProgress));
        }
        else if (GuiSlotSchema.GUI_GAMEMODE_SWITCHER.equals(guiId))
        {
            this.screenSection.fields.add(this.gamemodeSelectedButton, this.gamemodePreviousButton);
        }
        else if (GuiSlotSchema.GUI_GRINDSTONE.equals(guiId))
        {
            this.screenSection.fields.add(this.grindstoneError);
        }
        else if (GuiSlotSchema.GUI_HORSE.equals(guiId) || GuiSlotSchema.GUI_DONKEY.equals(guiId))
        {
            this.screenSection.fields.add(this.mountTypeButton, UI.label(IKey.constant("Horse Variant (0..34)")), this.mountVariant);

            if (GuiSlotSchema.GUI_DONKEY.equals(guiId))
            {
                this.screenSection.fields.add(this.mountHasChest);
            }
        }
        else if (GuiSlotSchema.GUI_LOOM.equals(guiId))
        {
            this.screenSection.fields.add(UI.label(IKey.constant("Pattern Index / Scroll")), UI.row(this.loomPatternIndex, this.loomScroll), this.loomError);
        }
        else if (GuiSlotSchema.GUI_SMITHING_TABLE.equals(guiId))
        {
            this.screenSection.fields.add(this.smithingError);
        }
        else if (GuiSlotSchema.GUI_STONECUTTER.equals(guiId))
        {
            this.screenSection.fields.add(UI.label(IKey.constant("Selected Recipe / Scroll")), UI.row(this.stonecutterSelected, this.stonecutterScroll));
        }
        else if (GuiSlotSchema.GUI_VILLAGER.equals(guiId))
        {
            this.screenSection.fields.add(
                UI.label(IKey.constant("Level (1..5) / Selected Trade")),
                UI.row(this.villagerLevel, this.villagerSelected),
                UI.label(IKey.constant("XP / Max XP")),
                UI.row(this.villagerXp, this.villagerMaxXp),
                UI.label(IKey.constant("Scroll")),
                this.villagerScroll
            );
        }

        this.screenSection.setVisible(!this.screenSection.fields.getChildren().isEmpty());
    }


    @Override
    public void fillData()
    {
        super.fillData();

        if (this.slotEditor != null)
        {
            this.slotEditor.rebuildLayout();
        }

        if (this.recipeBookSection != null)
        {
            this.recipeBookSection.setVisible(this.clip.getSchema().supportsRecipeBook());
        }

        this.rebuildScreenSection();
        this.resize();
    }


    @Override
    protected void collectKeyframeSheets(List<UIKeyframeSheet> sheets)
    {
        UIKeyframeSheet.Section guiSection = new UIKeyframeSheet.Section("gui_action/gui", IKey.constant("GUI"), Icons.LAYOUT, Colors.GREEN);
        UIKeyframeSheet.Section cursorSection = new UIKeyframeSheet.Section("gui_action/cursor", IKey.constant("Cursor"), Icons.POINTER, Colors.CYAN);
        UIKeyframeSheet.Section slotsSection = new UIKeyframeSheet.Section("gui_action/slots", IKey.constant("Slots"), Icons.ADD, Colors.ORANGE);
        UIKeyframeSheet.Section recipeSection = new UIKeyframeSheet.Section("gui_action/recipe_book", IKey.constant("Recipe Book"), Icons.FILE, 0x40bfff);
        UIKeyframeSheet.Section screenSection = new UIKeyframeSheet.Section("gui_action/screen", IKey.constant("Screen"), Icons.PROPERTIES, Colors.LIGHTEST_GRAY);

        this.addSheet(sheets, guiSection, "GUI Layout", Colors.GREEN, Icons.POSE, this.clip.guiLayout);
        this.addSheet(sheets, guiSection, "GUI Opacity", Colors.WHITE, Icons.FADING, this.clip.guiOpacity);
        this.addSheet(sheets, guiSection, "BG Opacity", Colors.LIGHTEST_GRAY, Icons.FADING, this.clip.bgOpacity);
        this.addSheet(sheets, cursorSection, "Cursor Layout", Colors.CYAN, Icons.POINTER, this.clip.cursorLayout);
        this.addSheet(sheets, cursorSection, "Cursor Visible", Colors.WHITE, Icons.VISIBLE, this.clip.cursorVisible);
        this.addSheet(sheets, cursorSection, "Cursor Item", Colors.ORANGE, Icons.BLOCK, this.clip.cursorItem);
        this.addSheet(sheets, cursorSection, "Mouse Buttons", Colors.YELLOW, Icons.POINTER, this.clip.mouseButtons);
        this.addSheet(sheets, cursorSection, "Mouse Scroll", Colors.BLUE, Icons.MOVE_UP, this.clip.mouseScroll);
        this.addSheet(sheets, cursorSection, "Drag Slots", Colors.MAGENTA, Icons.EXCHANGE, this.clip.guiDragSlots);

        String guiId = this.clip.guiId.get();
        GuiSlotSchema schema = this.clip.getSchema();

        if (!schema.containerSlots().isEmpty())
        {
            this.addSheet(sheets, slotsSection, guiId + " Slots", Colors.ORANGE, Icons.LAYOUT, this.clip.slotChannels.getStringChannel(guiId, GuiSlotChannels.GUI_SLOTS));
        }

        if (!schema.craftingSlots().isEmpty())
        {
            this.addSheet(sheets, slotsSection, guiId + " Crafting Grid", Colors.GREEN, Icons.ADD, this.clip.slotChannels.getStringChannel(guiId, GuiSlotChannels.CRAFTING_GRID));
        }

        if (schema.supportsRecipeBook())
        {
            this.addSheet(sheets, recipeSection, "Recipe Book Open", Colors.CYAN, Icons.FILE, this.clip.slotChannels.getBooleanChannel(guiId, GuiSlotChannels.RECIPE_BOOK_OPEN));
            this.addSheet(sheets, recipeSection, "Recipe Book Filter", Colors.CYAN, Icons.FILTER, this.clip.slotChannels.getBooleanChannel(guiId, GuiSlotChannels.RECIPE_BOOK_FILTER));
            this.addSheet(sheets, recipeSection, "Recipe Book Tab", Colors.CYAN, Icons.PROPERTIES, this.clip.slotChannels.getIntChannel(guiId, GuiSlotChannels.RECIPE_BOOK_TAB));
            this.addSheet(sheets, recipeSection, "Recipe Book Page", Colors.CYAN, Icons.ARROW_RIGHT, this.clip.slotChannels.getIntChannel(guiId, GuiSlotChannels.RECIPE_BOOK_PAGE));
            this.addSheet(sheets, recipeSection, "Recipe Book Search", Colors.CYAN, Icons.SEARCH, this.clip.slotChannels.getStringChannel(guiId, GuiSlotChannels.RECIPE_BOOK_SEARCH));
            this.addSheet(sheets, recipeSection, "Recipe Book Ghost", Colors.CYAN, Icons.VISIBLE, this.clip.slotChannels.getStringChannel(guiId, GuiSlotChannels.RECIPE_BOOK_GHOST));
        }

        for (KeyframeChannel<?> extra : this.clip.slotChannels.getChannelsForGui(guiId))
        {
            String base = GuiSlotChannels.parseChannelName(extra.getId());

            if (!GuiSlotChannels.GUI_SLOTS.equals(base)
                && !GuiSlotChannels.CRAFTING_GRID.equals(base)
                && !base.startsWith("recipe_book_"))
            {
                this.addSheet(sheets, screenSection, guiId + "." + base, Colors.LIGHTEST_GRAY, Icons.PROPERTIES, extra);
            }
        }
    }
}
