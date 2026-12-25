package mchorse.bbs_mod.pov.data;

import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Container of recorded and authored HUD, vitals, cursor, and inventory channels.
 */
public class RecordedHudData extends ValueGroup
{
    public static final int INVENTORY_SIZE = 27;

    public final ValueStringKeys disabledTracks = new ValueStringKeys("pov_disabled_tracks");

    public final KeyframeChannel<Transform> layout = new KeyframeChannel<>("hotbar_layout", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Transform> slotsLayout = new KeyframeChannel<>("hotbar_slots_layout", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Transform> heartsLayout = new KeyframeChannel<>("hotbar_hearts_layout", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Transform> foodLayout = new KeyframeChannel<>("hotbar_food_layout", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Transform> expLayout = new KeyframeChannel<>("hotbar_exp_layout", KeyframeFactories.TRANSFORM);

    public final KeyframeChannel<Boolean> visible = new KeyframeChannel<>("hotbar_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> statusBarsVisible = new KeyframeChannel<>("hotbar_status_bars_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Integer> gameMode = new KeyframeChannel<>("hotbar_game_mode", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Boolean> crosshair = new KeyframeChannel<>("hotbar_crosshair", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> absorptionFlash = new KeyframeChannel<>("hotbar_absorption_flash", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Transform> cursorLayout = new KeyframeChannel<>("hotbar_cursor_layout", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Boolean> cursorVisible = new KeyframeChannel<>("hotbar_cursor_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<ItemStack> cursorItem = new KeyframeChannel<>("hotbar_cursor_item", KeyframeFactories.ITEM_STACK);

    public final KeyframeChannel<Integer> health = new KeyframeChannel<>("hotbar_health", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> previousHealth = new KeyframeChannel<>("hotbar_previous_health", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> healthContainer = new KeyframeChannel<>("hotbar_health_container", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> absorption = new KeyframeChannel<>("hotbar_absorption", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> absorptionContainer = new KeyframeChannel<>("hotbar_absorption_container", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> heartType = new KeyframeChannel<>("hotbar_heart_type", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Boolean> hardcore = new KeyframeChannel<>("hotbar_hardcore", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> regeneration = new KeyframeChannel<>("hotbar_regeneration", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Integer> armor = new KeyframeChannel<>("hotbar_armor", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> hunger = new KeyframeChannel<>("hotbar_hunger", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Boolean> hungerEffect = new KeyframeChannel<>("hotbar_hunger_effect", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Integer> mountHealth = new KeyframeChannel<>("hotbar_mount_health", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> mountHealthContainer = new KeyframeChannel<>("hotbar_mount_health_container", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> air = new KeyframeChannel<>("hotbar_air", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Double> experience = new KeyframeChannel<>("hotbar_experience", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Integer> experienceLevel = new KeyframeChannel<>("hotbar_experience_level", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Boolean> heartFlash = new KeyframeChannel<>("hotbar_heart_flash", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Float> attackCooldown = new KeyframeChannel<>("hotbar_attack_cooldown", KeyframeFactories.FLOAT);

    public final KeyframeChannel<Boolean> inventorySlots = new KeyframeChannel<>("hotbar_inventory_slots", KeyframeFactories.BOOLEAN);
    public final List<KeyframeChannel<ItemStack>> inventory = new ArrayList<>();


    public static String inventoryChannelId(int slot)
    {
        return "hotbar_inv_" + slot;
    }


    public RecordedHudData()
    {
        super("pov_hud");

        this.add(this.disabledTracks);

        this.add(this.layout);
        this.add(this.slotsLayout);
        this.add(this.heartsLayout);
        this.add(this.foodLayout);
        this.add(this.expLayout);

        this.add(this.visible);
        this.add(this.statusBarsVisible);
        this.add(this.gameMode);
        this.add(this.crosshair);
        this.add(this.absorptionFlash);
        this.add(this.cursorLayout);
        this.add(this.cursorVisible);
        this.add(this.cursorItem);

        this.add(this.health);
        this.add(this.previousHealth);
        this.add(this.healthContainer);
        this.add(this.absorption);
        this.add(this.absorptionContainer);
        this.add(this.heartType);
        this.add(this.hardcore);
        this.add(this.regeneration);
        this.add(this.armor);
        this.add(this.hunger);
        this.add(this.hungerEffect);
        this.add(this.mountHealth);
        this.add(this.mountHealthContainer);
        this.add(this.air);
        this.add(this.experience);
        this.add(this.experienceLevel);
        this.add(this.heartFlash);
        this.add(this.attackCooldown);

        this.add(this.inventorySlots);

        for (int i = 0; i < INVENTORY_SIZE; i++)
        {
            KeyframeChannel<ItemStack> slot = new KeyframeChannel<>(inventoryChannelId(i), KeyframeFactories.ITEM_STACK);

            this.inventory.add(slot);
            this.add(slot);
        }
    }


    /**
     * Registers all HUD channels directly on a parent {@link CharacterKeyframes} group.
     */
    public void registerInto(ValueGroup target)
    {
        for (BaseValue value : this.getAll())
        {
            target.add(value);
        }
    }
}
