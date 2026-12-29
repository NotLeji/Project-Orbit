package mchorse.bbs_mod.physics.destruction;

import mchorse.bbs_mod.vfx.forms.FormDestructionProperties;

/**
 * Immutable configuration for live ProjectScene physics destruction on any non-Structure form.
 */
public record FormDestructionConfig(
    SubMode subMode,
    float breakStrength,
    float shatterStrength,
    int fractureStyle,
    int pieceCount,
    float shardMass,
    float shardFriction,
    float shardRestitution,
    boolean limbSubShatter
)
{
    public static final float DEFAULT_BREAK_STRENGTH = 3F;
    public static final float DEFAULT_SHATTER_STRENGTH = 6F;
    public static final float DEFAULT_MASS = 1F;
    public static final float DEFAULT_FRICTION = 0.6F;
    public static final float DEFAULT_RESTITUTION = 0.15F;

    public static final FormDestructionConfig DEFAULT = new FormDestructionConfig(
        SubMode.INTACT_SHATTER,
        DEFAULT_BREAK_STRENGTH,
        DEFAULT_SHATTER_STRENGTH,
        FormDestructionProperties.STYLE_VORONOI,
        FormDestructionProperties.DEFAULT_PIECES,
        DEFAULT_MASS,
        DEFAULT_FRICTION,
        DEFAULT_RESTITUTION,
        false
    );


    public FormDestructionConfig withSubMode(SubMode value)
    {
        return new FormDestructionConfig(
            value == null ? SubMode.INTACT_SHATTER : value,
            this.breakStrength,
            this.shatterStrength,
            this.fractureStyle,
            this.pieceCount,
            this.shardMass,
            this.shardFriction,
            this.shardRestitution,
            this.limbSubShatter
        );
    }


    public FormDestructionConfig withBreakStrength(float value)
    {
        return new FormDestructionConfig(
            this.subMode,
            clamp(value, 0F, 1000F, DEFAULT_BREAK_STRENGTH),
            this.shatterStrength,
            this.fractureStyle,
            this.pieceCount,
            this.shardMass,
            this.shardFriction,
            this.shardRestitution,
            this.limbSubShatter
        );
    }


    public FormDestructionConfig withShatterStrength(float value)
    {
        return new FormDestructionConfig(
            this.subMode,
            this.breakStrength,
            clamp(value, 0F, 1000F, DEFAULT_SHATTER_STRENGTH),
            this.fractureStyle,
            this.pieceCount,
            this.shardMass,
            this.shardFriction,
            this.shardRestitution,
            this.limbSubShatter
        );
    }


    public FormDestructionConfig withFractureStyle(int value)
    {
        int clamped = Math.max(FormDestructionProperties.STYLE_VORONOI, Math.min(FormDestructionProperties.STYLE_LIMB, value));

        return new FormDestructionConfig(
            this.subMode,
            this.breakStrength,
            this.shatterStrength,
            clamped,
            this.pieceCount,
            this.shardMass,
            this.shardFriction,
            this.shardRestitution,
            this.limbSubShatter
        );
    }


    public FormDestructionConfig withPieceCount(int value)
    {
        int clamped = Math.max(FormDestructionProperties.MIN_PIECES, Math.min(FormDestructions.MAX_LIVE_BODIES, value));

        return new FormDestructionConfig(
            this.subMode,
            this.breakStrength,
            this.shatterStrength,
            this.fractureStyle,
            clamped,
            this.shardMass,
            this.shardFriction,
            this.shardRestitution,
            this.limbSubShatter
        );
    }


    public FormDestructionConfig withShardMass(float value)
    {
        return new FormDestructionConfig(
            this.subMode,
            this.breakStrength,
            this.shatterStrength,
            this.fractureStyle,
            this.pieceCount,
            clamp(value, 0.05F, 1000F, DEFAULT_MASS),
            this.shardFriction,
            this.shardRestitution,
            this.limbSubShatter
        );
    }


    public FormDestructionConfig withShardFriction(float value)
    {
        return new FormDestructionConfig(
            this.subMode,
            this.breakStrength,
            this.shatterStrength,
            this.fractureStyle,
            this.pieceCount,
            this.shardMass,
            clamp(value, 0F, 2F, DEFAULT_FRICTION),
            this.shardRestitution,
            this.limbSubShatter
        );
    }


    public FormDestructionConfig withShardRestitution(float value)
    {
        return new FormDestructionConfig(
            this.subMode,
            this.breakStrength,
            this.shatterStrength,
            this.fractureStyle,
            this.pieceCount,
            this.shardMass,
            this.shardFriction,
            clamp(value, 0F, 1F, DEFAULT_RESTITUTION),
            this.limbSubShatter
        );
    }


    public FormDestructionConfig withLimbSubShatter(boolean value)
    {
        return new FormDestructionConfig(
            this.subMode,
            this.breakStrength,
            this.shatterStrength,
            this.fractureStyle,
            this.pieceCount,
            this.shardMass,
            this.shardFriction,
            this.shardRestitution,
            value
        );
    }


    private static float clamp(float value, float min, float max, float fallback)
    {
        return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
    }


    public enum SubMode
    {
        INTACT_SHATTER("intact_shatter", "Intact -> Shatter"),
        LIMB_DISMEMBER("limb_dismember", "Limb Dismember"),
        RAGDOLL_SHATTER("ragdoll_shatter", "Ragdoll -> Shatter");

        public final String id;
        public final String label;

        SubMode(String id, String label)
        {
            this.id = id;
            this.label = label;
        }

        public static SubMode fromId(String id)
        {
            if (id == null)
            {
                return INTACT_SHATTER;
            }

            String normalized = id.trim().toLowerCase();

            for (SubMode mode : values())
            {
                if (mode.id.equals(normalized) || mode.name().equalsIgnoreCase(normalized))
                {
                    return mode;
                }
            }

            return INTACT_SHATTER;
        }
    }
}
