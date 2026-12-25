package mchorse.bbs_mod.film.replays.tracks;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;

import mchorse.bbs_mod.forms.entities.EntityState;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.lezylight.LightIcons;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * What each kind of track looks like in a timeline: its colour and its icon.
 *
 * <p>Both are keyed by the last segment of a track's address — the property's own name — so the same
 * kind of thing wears the same colour and icon wherever it appears, on any form and in any film.
 * These tables used to sit inside the replay editor panel, which made every other timeline ask a
 * panel what a track should look like.</p>
 */
public class TrackStyle
{
    private static final Map<String, Integer> COLORS = new HashMap<>();
    private static final Map<String, Icon> ICONS = new HashMap<>();
    private static final Map<String, IKey> LABELS = new HashMap<>();
    private static final Map<String, IKey> BONE_LABELS = new HashMap<>();
    private static final Set<String> UPPERCASE_WORDS = Set.of("x", "y", "z", "ik", "id", "nbt", "fov", "uv", "xp", "hud", "gui", "sss");

    public static void registerLabel(String property, IKey label)
    {
        LABELS.put(property, Objects.requireNonNull(label));
    }


    /**
     * Converts raw underscore/hyphen/camelCase identifiers (e.g. {@code left_arm},
     * {@code headYaw}, {@code pose_overlay_2}) into readable display words without altering ids.
     */
    public static String formatIdentifier(String raw)
    {
        if (raw == null || raw.isEmpty())
        {
            return "";
        }

        StringBuilder spaced = new StringBuilder(raw.length() + 4);

        for (int i = 0; i < raw.length(); i++)
        {
            char c = raw.charAt(i);

            if (c == '_' || c == '-')
            {
                spaced.append(' ');
            }
            else if (i > 0 && Character.isUpperCase(c) && Character.isLowerCase(raw.charAt(i - 1)))
            {
                spaced.append(' ').append(c);
            }
            else
            {
                spaced.append(c);
            }
        }

        StringBuilder result = new StringBuilder(spaced.length());
        String[] parts = spaced.toString().trim().split("\\s+");

        for (String part : parts)
        {
            if (part.isEmpty())
            {
                continue;
            }

            if (result.length() > 0)
            {
                result.append(' ');
            }

            String lower = part.toLowerCase(Locale.ROOT);

            if (UPPERCASE_WORDS.contains(lower))
            {
                result.append(part.toUpperCase(Locale.ROOT));
            }
            else
            {
                result.append(Character.toUpperCase(lower.charAt(0))).append(lower.substring(1));
            }
        }

        return result.toString();
    }


    private static IKey langOrFallback(String langKey, String fallback)
    {
        return BBSModClient.getL10n() != null ? L10n.lang(langKey) : IKey.constant(fallback);
    }


    private static boolean hasTranslation(String langKey)
    {
        return BBSModClient.getL10n() != null && BBSModClient.getL10n().getStrings().containsKey(langKey);
    }


    /**
     * Resolves a friendly property or curated track label without altering serialized channel ids.
     */
    public static IKey label(String key)
    {
        if (key == null || key.isEmpty())
        {
            return IKey.EMPTY;
        }

        IKey registered = LABELS.get(key);

        if (registered != null)
        {
            return registered;
        }

        String langKey = "bbs.ui.tracks." + key;

        if (hasTranslation(langKey))
        {
            return L10n.lang(langKey);
        }

        return IKey.constant(formatIdentifier(key));
    }


    /**
     * Resolves a friendly bone display label without altering its serialized bone id.
     */
    public static IKey boneLabel(String bone)
    {
        if (bone == null || bone.isEmpty())
        {
            return IKey.EMPTY;
        }

        IKey registered = BONE_LABELS.get(bone);

        if (registered != null)
        {
            return registered;
        }

        String langKey = "bbs.ui.tracks.bone." + bone;

        if (hasTranslation(langKey))
        {
            return L10n.lang(langKey);
        }

        return IKey.constant(formatIdentifier(bone));
    }


    /**
     * Resolves a friendly label for a bone's constraint track.
     */
    public static IKey boneConstraintLabel(String bone)
    {
        IKey boneKey = boneLabel(bone);
        IKey constraintKey = label("constraints");

        return () -> boneKey.get() + " " + constraintKey.get();
    }


    /**
     * Resolves a friendly label for a whole-form or per-material appearance slider.
     */
    public static IKey materialPropLabel(String material, String prop)
    {
        IKey propKey = label(prop);

        if (material == null || material.isEmpty())
        {
            return propKey;
        }

        String matLabel = formatIdentifier(material);

        return () -> matLabel + " / " + propKey.get();
    }


    /** Labels never change serialized addresses. IKey remains live across language reloads. */
    public static IKey label(TrackId id)
    {
        if (id == null)
        {
            return IKey.EMPTY;
        }

        if (id.kind() == TrackKind.PROPERTY)
        {
            return label(id.subject());
        }

        if (id.kind() == TrackKind.BONE)
        {
            return boneLabel(id.subject());
        }

        if (id.kind() == TrackKind.BONE_CONSTRAINT)
        {
            return boneConstraintLabel(id.subject());
        }

        return IKey.constant(formatIdentifier(id.label()));
    }

    /**
     * The model track swaps out the whole thing being animated, so it doesn't belong to any of the
     * families below - it gets a violet of its own, clear of the axes, the items and the armour.
     */
    private static final int MODEL_TRACK = 0x9d6cff;

    /* Item channel families - see setupItemColors() */
    private static final int HOTBAR_FIRST = Colors.ORANGE;
    private static final int HOTBAR_LAST = 0xe0245e;
    private static final int OFF_HAND = 0xff3a74;
    private static final int ARMOR_HEAD = 0x8fd0ff;
    private static final int ARMOR_CHEST = 0x6fb4f0;
    private static final int ARMOR_LEGS = 0x5698db;
    private static final int ARMOR_FEET = 0x407cc0;

    /**
     * Fills the tables. Called by BBS while it initialises, and followed by the event that
     * lets addons add to them.
     */
    public static void setup()
    {
        setupColors();
        setupIcons();
        setupLabels();
        LABELS.put("look_yaw", L10n.lang("bbs.ui.film.replays.look_yaw"));
        LABELS.put("look_pitch", L10n.lang("bbs.ui.film.replays.look_pitch"));
        LABELS.put("bbs:look_yaw", L10n.lang("bbs.ui.film.replays.look_yaw"));
        LABELS.put("bbs:look_pitch", L10n.lang("bbs.ui.film.replays.look_pitch"));
        registerLabel("illusion", UIKeys.FORMS_EDITORS_ILLUSION_TITLE);
        registerLabel("illusion_transform", UIKeys.FORMS_EDITORS_ILLUSION_SECTION_TRANSFORM);
    }


    private static void setupLabels()
    {
        String[] bones = {
            "anchor", "anchor_low", "body", "low_body", "body_end", "head", "headwear",
            "left_arm", "left_arm_end", "right_arm", "right_arm_end",
            "left_leg", "left_leg_end", "right_leg", "right_leg_end",
            "left_sleeve", "right_sleeve", "left_pants", "right_pants",
            "jacket", "cape", "left_hand", "right_hand", "left_foot", "right_foot"
        };

        for (String bone : bones)
        {
            BONE_LABELS.put(bone, langOrFallback("bbs.ui.tracks.bone." + bone, formatIdentifier(bone)));
        }

        String[] properties = {
            "x", "y", "z", "yaw", "pitch", "headYaw", "bodyYaw",
            "sneaking", "sprinting", "grounded", "swimming", "riding", "flying", "gliding", "damage",
            "item_off_hand", "item_head", "item_chest", "item_legs", "item_feet", "selected_slot",
            "stick_lx", "stick_ly", "stick_rx", "stick_ry", "trigger_l", "trigger_r",
            "extra1_x", "extra1_y", "extra2_x", "extra2_y",
            "visible", "lighting", "color", "color_overlay", "culling", "texture", "model", "actions",
            "pose", "pose_overlay", "transform", "transform_overlay", "anchor", "shape_keys", "physics_targets",
            "smoothness", "metallic", "sss", "pixel_emission", "relief",
            "block_state", "item_stack", "modelTransform", "scale", "mobId", "mobNbt", "length", "loop",
            "text", "anchorLines", "shadowX", "shadowY", "shadowColor", "background",
            "offset", "offset_x", "offset_y", "offset_z",
            "paused", "frequency", "count", "settings",
            "intensity", "range", "temperature", "shadow_softness", "flicker", "shadows",
            "air", "style", "toon", "barn", "source_radius", "angle", "inner_angle",
            "width", "height", "spread", "flare", "ik", "physics", "wind", "constraints"
        };

        for (String prop : properties)
        {
            LABELS.put(prop, langOrFallback("bbs.ui.tracks." + prop, formatIdentifier(prop)));
        }

        LABELS.put("vX", langOrFallback("bbs.ui.tracks.vX", "Velocity X"));
        LABELS.put("vY", langOrFallback("bbs.ui.tracks.vY", "Velocity Y"));
        LABELS.put("vZ", langOrFallback("bbs.ui.tracks.vZ", "Velocity Z"));

        for (int i = 0; i < CharacterKeyframes.HOTBAR_SIZE; i++)
        {
            String id = CharacterKeyframes.hotbarChannelId(i);

            LABELS.put(id, langOrFallback("bbs.ui.tracks." + id, "Hotbar " + (i + 1)));
        }
    }

    /**
     * Gives a property of an addon's its own look on the timeline.
     *
     * <p>Keyed by the property's own name, the last segment of a track's address — the same
     * way BBS keys its own, so the same thing wears the same colour wherever it appears.</p>
     */
    public static void register(String property, Icon icon, int color)
    {
        ICONS.put(property, icon);
        COLORS.put(property, color & Colors.RGB);
    }

    private static void setupColors()
    {
        putColors(Colors.RED, "x", "vX", "stick_lx", "stick_rx", "extra1_x", "extra2_x", "user1", "user5", "frequency", "offset_x");
        putColors(Colors.GREEN, "y", "vY", "stick_ly", "stick_ry", "trigger_l", "trigger_r", "extra1_y", "extra2_y", "user3", "count", "offset_y", "transform");
        putColors(Colors.BLUE, "z", "vZ", "user4", "offset_z");
        putColors(Colors.YELLOW, "yaw", "lighting", "look_yaw", "bbs:look_yaw");
        putColors(Colors.CYAN, "pitch", "look_pitch", "bbs:look_pitch");
        putColors(Colors.MAGENTA, "bodyYaw", "actions", "settings");
        putColors(Colors.ORANGE, "pose_overlay", "user2", "user6");

        setupItemColors();

        COLORS.put("visible", Colors.WHITE & Colors.RGB);
        COLORS.put("pose", Colors.RED);
        COLORS.put("physics_targets", Colors.MAGENTA);
        COLORS.put("transform_overlay", 0xaaff00);
        COLORS.put("color", Colors.INACTIVE);
        COLORS.put("color_overlay", 0xc46aff);
        COLORS.put("culling", 0x8899bb);
        putColors(0xd9b23f, "smoothness", "metallic", "sss", "pixel_emission", "relief");
        COLORS.put("shape_keys", Colors.PINK);
        COLORS.put("model", MODEL_TRACK);
        COLORS.put("illusion", Colors.DEEP_PINK);
        COLORS.put("illusion_transform", 0xdd66ff);

        putColors(0xffcc55, "intensity", "range");
        putColors(0xff9955, "temperature", "flicker");
        putColors(0x8899aa, "shadows", "shadow_softness");
        COLORS.put("air", 0x66ccff);
        COLORS.put("style", 0x88dd88);
        COLORS.put("toon", 0xff88cc);
        COLORS.put("barn", 0xccaa66);
        putColors(0xffdd88, "source_radius", "angle", "inner_angle", "width", "height", "spread");
        COLORS.put("flare", 0xffee99);
    }

    /**
     * Fourteen item rows sat in one shade of orange, which read as one long stripe. They are
     * two things, so they get two families: the hands warm, the armour cool as metal.
     *
     * The hotbar drifts from orange to raspberry down its nine rows, and the off hand - which
     * comes right after them - carries on where they end, a shade brighter. So the warm run
     * reads as one thing with an order, while a glance still tells row from row. The armour
     * cools downwards the same way, lightest at the helmet.
     */
    private static void setupItemColors()
    {
        int last = CharacterKeyframes.HOTBAR_SIZE - 1;

        for (int i = 0; i <= last; i++)
        {
            COLORS.put(CharacterKeyframes.hotbarChannelId(i), Colors.lerp(HOTBAR_FIRST, HOTBAR_LAST, i / (float) last) & Colors.RGB);
        }

        /* Sits right below the hotbar in the list, so it picks the run up where it ends */
        COLORS.put("item_off_hand", OFF_HAND);

        COLORS.put("item_head", ARMOR_HEAD);
        COLORS.put("item_chest", ARMOR_CHEST);
        COLORS.put("item_legs", ARMOR_LEGS);
        COLORS.put("item_feet", ARMOR_FEET);

        /* Not an item but the pointer at one, so it stays out of both families. Without this it
         * falls through to the default blue, which is now the armour's tone. */
        COLORS.put("selected_slot", Colors.WHITE & Colors.RGB);
    }


    private static void putColors(int color, String... keys)
    {
        for (String key : keys) COLORS.put(key, color);
    }

    private static void putIcons(Icon icon, String... keys)
    {
        for (String key : keys) ICONS.put(key, icon);
    }

    /**
     * The face of each state track. Exhaustive on purpose: a state added to the table has to be
     * given an icon here too, and the compiler is what says so rather than a blank icon column
     * noticed later in a timeline.
     */
    private static Icon stateIcon(EntityState state)
    {
        return switch (state)
        {
            case SNEAKING -> Icons.ARROW_DOWN;
            case SPRINTING -> Icons.ARROW_RIGHT;
            case GROUNDED -> Icons.SLAB;
            case SWIMMING -> Icons.DROP;
            case RIDING -> Icons.CHICKEN;
            case FLYING -> Icons.HELICOPTER;
            case GLIDING -> Icons.PLANE;
        };
    }

    /**
     * Every track carries an icon: an empty slot in the icon column reads as "this row is a lesser
     * kind of thing" when it only ever meant "nobody got around to it". Rows that belong together
     * wear the same icon on purpose - the nine hotbar slots, the six particle user values, the label's
     * shadow - so the column groups the timeline at a glance instead of naming each row twice.
     */
    private static void setupIcons()
    {
        /* Axes. Anything that is one component of a vector wears its axis' letter. */
        putIcons(Icons.X, "x", "vX", "offsetX", "offset_x", "anchorX");
        putIcons(Icons.Y, "y", "vY", "offsetY", "offset_y", "anchorY");
        putIcons(Icons.Z, "z", "vZ", "offset_z");

        /* Rotations, by the plane they turn in */
        /* Two pairs, each pair alike: the actor's own yaw and pitch, then the head's and the body's. */
        putIcons(Icons.VERTICAL, "yaw", "pitch", "scattering_pitch", "look_yaw", "bbs:look_yaw");
        putIcons(Icons.HORIZONTAL, "headYaw", "bodyYaw", "scattering_yaw", "max", "look_pitch", "bbs:look_pitch");
        ICONS.put("rotation", Icons.ORBIT);

        /* Movement and state of the actor */
        for (EntityState state : EntityState.values())
        {
            ICONS.put(state.id, stateIcon(state));
        }

        ICONS.put("damage", Icons.SKULL);
        ICONS.put("velocity", Icons.ARROW_RIGHT);
        ICONS.put("leaning", Icons.ARC);
        ICONS.put("roll", Icons.ORBIT);

        /* The form itself */
        ICONS.put("visible", Icons.VISIBLE);
        ICONS.put("texture", Icons.MATERIAL);
        ICONS.put("model", Icons.POSE);
        ICONS.put("color", Icons.BUCKET);
        ICONS.put("color_overlay", Icons.COLOR);
        ICONS.put("lighting", Icons.LIGHT);
        ICONS.put("culling", Icons.CONVERT);
        putIcons(Icons.MATERIAL, "smoothness", "metallic", "sss", "pixel_emission", "relief");
        ICONS.put("actions", Icons.CONVERT);
        ICONS.put("shape_keys", Icons.HEART_ALT);
        ICONS.put("anchor", Icons.LINK);
        ICONS.put("billboard", Icons.CAMERA);
        ICONS.put("shading", Icons.SUN);
        ICONS.put("crop", Icons.FULLSCREEN);
        ICONS.put("block_state", Icons.BLOCK);
        ICONS.put("item_stack", Icons.SHARD);
        ICONS.put("modelTransform", Icons.SPACE_LOCAL);
        ICONS.put("scale", Icons.SCALE);
        ICONS.put("mobId", Icons.CHICKEN);
        ICONS.put("mobNbt", Icons.CODE);
        ICONS.put("length", Icons.LINE);
        ICONS.put("loop", Icons.REFRESH);

        /* Pose and transform, and their overlays - see getIcon(), which folds the numbered
         * overlays onto the thing they overlay: an overlay is that thing, layered. */
        ICONS.put("pose", Icons.POSE);
        ICONS.put("transform", Icons.ALL_DIRECTIONS);

        /* The label */
        ICONS.put("text", Icons.FONT);
        ICONS.put("anchorLines", Icons.LIST);
        putIcons(Icons.FADING, "shadowX", "shadowY");
        ICONS.put("shadowColor", Icons.COLOR);
        ICONS.put("background", Icons.SQUARE);
        ICONS.put("offset", Icons.OUTLINE);

        /* The controller. Both axes of a stick, and both triggers, share their side's icon. */
        putIcons(Icons.LEFT_STICK, "stick_lx", "stick_ly");
        putIcons(Icons.RIGHT_STICK, "stick_rx", "stick_ry");
        putIcons(Icons.TRIGGER, "trigger_l", "trigger_r");
        putIcons(Icons.CURVES, "extra1_x", "extra1_y", "extra2_x", "extra2_y");

        setupItemIcons();

        /* Particles */
        putIcons(Icons.PARTICLE, "user1", "user2", "user3", "user4", "user5", "user6");
        ICONS.put("paused", Icons.TIME);
        ICONS.put("frequency", Icons.STOPWATCH);
        ICONS.put("count", Icons.BUCKET);
        ICONS.put("settings", Icons.GEAR);
        ICONS.put("physics_targets", Icons.PHYSICS);
        ICONS.put("illusion", Icons.POSE);
        ICONS.put("illusion_transform", Icons.ALL_DIRECTIONS);

        ICONS.put("intensity", Icons.LIGHT);
        ICONS.put("range", Icons.SPHERE);
        putIcons(Icons.DROP, "temperature", "shadow_softness");
        ICONS.put("flicker", Icons.STOPWATCH);
        ICONS.put("shadows", Icons.INVISIBLE);
        ICONS.put("air", Icons.SPRAY);
        ICONS.put("style", Icons.SHAPES);
        ICONS.put("toon", Icons.BRUSH);
        ICONS.put("barn", Icons.SLAB);
        ICONS.put("source_radius", LightIcons.POINT);
        putIcons(LightIcons.SPOT, "angle", "inner_angle");
        putIcons(LightIcons.AREA, "width", "height");
        ICONS.put("spread", Icons.FRUSTUM);
        ICONS.put("flare", Icons.TRI_STAR);
    }

    private static void setupItemIcons()
    {
        /* The whole hotbar wears one icon: nine rows of the same thing, which is what they are.
         * The row's number is in its name, and its shade already walks down the run. */
        for (int i = 0; i < CharacterKeyframes.HOTBAR_SIZE; i++)
        {
            ICONS.put(CharacterKeyframes.hotbarChannelId(i), Icons.HOTBAR);
        }

        ICONS.put("item_off_hand", Icons.LIMB);
        ICONS.put("item_head", Icons.ARMOR_HELMET);
        ICONS.put("item_chest", Icons.ARMOR_CHESTPLATE);
        ICONS.put("item_legs", Icons.ARMOR_LEGGINGS);
        ICONS.put("item_feet", Icons.ARMOR_BOOTS);

        /* Not an item but the pointer at one */
        ICONS.put("selected_slot", Icons.POINTER);
    }

    public static Icon icon(String key)
    {
        String topLevel = StringUtils.fileName(key);

        if (topLevel.startsWith("pose_overlay")) return ICONS.get("pose");
        if (topLevel.startsWith("transform_overlay")) return ICONS.get("transform");

        return ICONS.getOrDefault(topLevel, Icons.NONE);
    }

    public static int color(String key)
    {
        String topLevel = StringUtils.fileName(key);

        if (topLevel.startsWith("pose_overlay")) return COLORS.get("pose_overlay");
        if (topLevel.startsWith("transform_overlay")) return COLORS.get("transform_overlay");
        if (COLORS.containsKey(topLevel)) return COLORS.get(topLevel);

        return Colors.BLUE;
    }

}
