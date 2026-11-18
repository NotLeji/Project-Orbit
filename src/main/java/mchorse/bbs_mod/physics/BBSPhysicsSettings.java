package mchorse.bbs_mod.physics;

import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Physics settings module, saved as {@code config/bbs/settings/bbs_physics.json}.
 *
 * <p>Labels come from the mod's language files, keyed by the value's path.</p>
 */
public class BBSPhysicsSettings
{
    public static final int DEFAULT_COLLISION_STEPS = 3;

    public static ValueBoolean enabled;
    public static ValueBoolean debug;

    /**
     * Whether the collision markup is drawn over the model it belongs to. Its own switch rather
     * than a share of the film's debug overlay: this one is for authoring, it belongs on while a
     * shape is being placed and off the rest of the time, and it is toggled straight from the
     * collision tab.
     */
    public static ValueBoolean collisionPreview;

    /**
     * How thick the outlines of the debug overlays are drawn, as a multiple of a deliberately fine
     * default.
     */
    public static ValueFloat debugLineWidth;

    /**
     * Whether a plate — a box thinner than a quarter pixel along one axis — is outlined as a flat
     * rectangle in its mid-plane rather than as the twelve edges of the sliver it really is.
     */
    public static ValueBoolean debugFlatPlates;

    /**
     * How far around the scene the world's blocks are collected, in blocks.
     */
    public static ValueInt worldRadius;
    public static ValueInt worldBelow;
    public static ValueInt worldAbove;

    /**
     * How hard things fall, in blocks per second squared.
     */
    public static ValueFloat gravity;

    /** Physical time per film tick; animation is still sampled at the original film tick. */
    public static ValueFloat speed;

    /**
     * How many times Jolt re-solves collisions inside one film tick.
     */
    public static ValueInt collisionSteps;


    public static void register(SettingsBuilder builder)
    {
        builder.category("general", Icons.PHYSICS);

        enabled = builder.getBoolean("enabled", true);
        debug = builder.getBoolean("debug", false);
        collisionPreview = builder.getBoolean("collision_preview", true);
        debugLineWidth = builder.getFloat("debug_line_width", 1F, 0.25F, 6F);
        debugFlatPlates = builder.getBoolean("debug_flat_plates", true);

        gravity = builder.getFloat("gravity", 9.81F, 0F, 40F);
        speed = builder.getFloat("speed", 1F, 0.1F, 4F);
        collisionSteps = builder.getInt("collision_steps", DEFAULT_COLLISION_STEPS, 1, 8);

        worldRadius = builder.getInt("world_radius", 32, 8, 96);
        worldBelow = builder.getInt("world_below", 32, 4, 128);
        worldAbove = builder.getInt("world_above", 24, 4, 128);
    }
}
