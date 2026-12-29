package mchorse.bbs_mod.physics.destruction;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.physics.forms.IPhysicsForm;
import mchorse.bbs_mod.physics.forms.ModifierIO;
import mchorse.bbs_mod.physics.forms.PhysicsForms;
import mchorse.bbs_mod.physics.forms.PhysicsType;
import mchorse.bbs_mod.physics.forms.ValueData;

/**
 * Storage and runtime accessors for universal live physics destruction on non-Structure forms.
 */
public final class FormDestructions
{
    public static final String KEY = "bbs_physics:form_destruction";
    public static final int MAX_LIVE_BODIES = 128;


    public static boolean supportsSubModes(Form form)
    {
        return form instanceof ModelForm || form instanceof MobForm;
    }


    public static boolean isEnabled(Form form)
    {
        return !(form instanceof StructureForm) && PhysicsForms.getType(form) == PhysicsType.DESTRUCTION;
    }


    public static FormDestructionConfig get(Form form)
    {
        if (!(form instanceof IPhysicsForm physics))
        {
            return FormDestructionConfig.DEFAULT;
        }

        ValueData value = physics.bbs_physics$getFormDestruction();

        if (value == null || !(value.get() instanceof MapType map))
        {
            return FormDestructionConfig.DEFAULT;
        }

        FormDestructionConfig config = FormDestructionConfig.DEFAULT;

        if (map.has("sub_mode"))
        {
            config = config.withSubMode(FormDestructionConfig.SubMode.fromId(map.getString("sub_mode")));
        }

        if (map.has("break_strength"))
        {
            config = config.withBreakStrength(map.getFloat("break_strength"));
        }

        if (map.has("shatter_strength"))
        {
            config = config.withShatterStrength(map.getFloat("shatter_strength"));
        }

        if (map.has("fracture_style"))
        {
            config = config.withFractureStyle(map.getInt("fracture_style"));
        }

        if (map.has("piece_count"))
        {
            config = config.withPieceCount(map.getInt("piece_count"));
        }

        if (map.has("shard_mass"))
        {
            config = config.withShardMass(map.getFloat("shard_mass"));
        }

        if (map.has("shard_friction"))
        {
            config = config.withShardFriction(map.getFloat("shard_friction"));
        }

        if (map.has("shard_restitution"))
        {
            config = config.withShardRestitution(map.getFloat("shard_restitution"));
        }

        if (map.has("limb_sub_shatter"))
        {
            config = config.withLimbSubShatter(map.getBool("limb_sub_shatter"));
        }

        return config;
    }


    public static void set(Form form, FormDestructionConfig config)
    {
        if (!(form instanceof IPhysicsForm physics) || config == null)
        {
            return;
        }

        ValueData value = physics.bbs_physics$getFormDestruction();

        if (value == null)
        {
            return;
        }

        MapType map = value.get() instanceof MapType stored ? (MapType) stored.copy() : new MapType();

        map.putString("sub_mode", config.subMode().id);
        map.putFloat("break_strength", config.breakStrength());
        map.putFloat("shatter_strength", config.shatterStrength());
        map.putInt("fracture_style", config.fractureStyle());
        map.putInt("piece_count", config.pieceCount());
        map.putFloat("shard_mass", config.shardMass());
        map.putFloat("shard_friction", config.shardFriction());
        map.putFloat("shard_restitution", config.shardRestitution());
        map.putBool("limb_sub_shatter", config.limbSubShatter());

        value.set(map);
    }


    public static boolean isBlobEnabled(ValueData value)
    {
        return value != null && ModifierIO.isEnabled(value.get());
    }


    public static FormDestructionState state(Form form)
    {
        return form instanceof IPhysicsForm physics ? physics.bbs_physics$getFormDestructionState() : null;
    }


    public static void setState(Form form, FormDestructionState state)
    {
        if (form instanceof IPhysicsForm physics)
        {
            physics.bbs_physics$setFormDestructionState(state);
        }
    }


    private FormDestructions()
    {}
}
