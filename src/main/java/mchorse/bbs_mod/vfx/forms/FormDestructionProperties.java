package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;

/**
 * Per-form VFX destruction configuration attached to every {@link Form}.
 * Only persisted when enabled or modified from defaults so untouched forms stay compact.
 */
public class FormDestructionProperties extends ValueGroup
{
    public static final int STYLE_VORONOI = 0;
    public static final int STYLE_VOXEL = 1;
    public static final int STYLE_POLYGON = 2;
    public static final int STYLE_PARTICLES = 3;
    public static final int STYLE_LIMB = 4;

    public static final int MIN_PIECES = 4;
    public static final int DEFAULT_PIECES = 24;
    public static final int MAX_SHARD_PIECES = 256;
    public static final int MAX_PARTICLE_PIECES = 512;
    public static final int MAX_BAKE_BODIES = 512;

    public static final Color DEFAULT_INNER_COLOR = new Color(0.55F, 0.52F, 0.50F, 1F);

    public final ValueBoolean enabled = new ValueBoolean("enabled", false);
    public final ValueFloat destruction = new ValueFloat("destruction", 0F, 0F, 1F);
    public final ValueBoolean includeBodyParts = new ValueBoolean("include_body_parts", true);
    public final ValueInt preset = new ValueInt("preset", 0, 0, Preset.values().length - 1);
    public final ValueInt fractureStyle = new ValueInt("fracture_style", STYLE_VORONOI, STYLE_VORONOI, STYLE_LIMB);
    public final ValueInt pieceCount = new ValueInt("piece_count", DEFAULT_PIECES, MIN_PIECES, MAX_PARTICLE_PIECES);

    public final ValueBoolean customInnerColor = new ValueBoolean("custom_inner_color", false);
    public final ValueColor innerColor = new ValueColor("inner_color", DEFAULT_INNER_COLOR.copy());
    public final ValueBoolean shatterFade = new ValueBoolean("shatter_fade", false);
    public final ValueFloat shatterJitter = new ValueFloat("shatter_jitter", 0.15F, 0F, 1F);
    public final ValueBoolean shatterParticles = new ValueBoolean("shatter_particles", false);
    public final ValueInt shatterParticleCount = new ValueInt("shatter_particle_count", 4, 1, 32);

    public final ValueBoolean pointMode = new ValueBoolean("point_mode", false);
    public final ValueBoolean physicsMode = new ValueBoolean("physics_mode", true);

    public final ValueFloat dirYaw = new ValueFloat("dir_yaw", 0F);
    public final ValueFloat dirPitch = new ValueFloat("dir_pitch", 0F);
    public final ValueFloat dirStrength = new ValueFloat("dir_strength", 0F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat radialStrength = new ValueFloat("radial_strength", 2F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat randomAmount = new ValueFloat("random_amount", 0.75F, 0F, Float.POSITIVE_INFINITY);
    public final ValueInt seed = new ValueInt("seed", 0);
    public final ValueFloat rotationAmount = new ValueFloat("rotation_amount", 1F, 0F, Float.POSITIVE_INFINITY);

    public final ValueFloat pointX = new ValueFloat("point_x", 0F);
    public final ValueFloat pointY = new ValueFloat("point_y", 0.9F);
    public final ValueFloat pointZ = new ValueFloat("point_z", 0F);
    public final ValueFloat pointStrength = new ValueFloat("point_strength", 0F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat stagger = new ValueFloat("stagger", 0F, 0F, 1F);
    public final ValueBoolean pointAway = new ValueBoolean("point_away", true);
    public final ValueBoolean invertOrder = new ValueBoolean("invert_order", false);

    public final ValueFloat physDuration = new ValueFloat("phys_duration", 6F, 0.5F, 60F);
    public final ValueFloat physGravity = new ValueFloat("phys_gravity", 16F, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY);
    public final ValueFloat physFriction = new ValueFloat("phys_friction", 0.6F, 0F, 2F);
    public final ValueFloat physBounciness = new ValueFloat("phys_bounciness", 0.15F, 0F, 1F);
    public final ValueBoolean physGround = new ValueBoolean("phys_ground", true);
    public final ValueBoolean physWorld = new ValueBoolean("phys_world", true);
    public final ValueFloat physWorldMargin = new ValueFloat("phys_world_margin", 0F, 0F, 64F);

    public final ValueBoolean physExplosionEnabled = new ValueBoolean("phys_explosion_enabled", false);
    public final ValueFloat physExplosionStrength = new ValueFloat("phys_explosion", 10F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat physExplosionRadius = new ValueFloat("phys_explosion_radius", 8F, 1F, Float.POSITIVE_INFINITY);
    public final ValueFloat physExplosionCone = new ValueFloat("phys_explosion_cone", 0F, 0F, 1F);

    public final ValueBoolean physWave = new ValueBoolean("phys_wave", false);
    public final ValueFloat physWaveTime = new ValueFloat("phys_wave_time", 1.2F, 0F, Float.POSITIVE_INFINITY);
    public final ValueBoolean physSupport = new ValueBoolean("phys_support", false);

    public final ValueInt physClusterSize = new ValueInt("phys_cluster_size", 1, 1, 8);
    public final ValueFloat physClusterStrength = new ValueFloat("phys_cluster_strength", 400F, 0F, Float.POSITIVE_INFINITY);
    public final ValueInt physMaxBodies = new ValueInt("phys_max_bodies", MAX_BAKE_BODIES, 0, MAX_BAKE_BODIES);


    /**
     * Returns true for every geometry/renderable BBS form type eligible for universal destruction.
     */
    public static boolean supportsFormDestruction(Form form)
    {
        return form instanceof ModelForm
            || form instanceof MobForm
            || form instanceof BlockForm
            || form instanceof ItemForm
            || form instanceof StructureForm
            || form instanceof BillboardForm
            || form instanceof ExtrudedForm
            || form instanceof LabelForm
            || form instanceof VideoForm;
    }


    /**
     * Human-readable name for a fracture style index.
     */
    public static String styleLabel(int style)
    {
        return switch (Math.max(STYLE_VORONOI, Math.min(STYLE_LIMB, style)))
        {
            case STYLE_VOXEL -> "Voxel (Crumbled)";
            case STYLE_POLYGON -> "Polygon (Shell)";
            case STYLE_PARTICLES -> "Dust / Pebbles";
            case STYLE_LIMB -> "Limb / Bone";
            default -> "Voronoi (Jagged)";
        };
    }


    public FormDestructionProperties(String id)
    {
        super(id);

        this.enabled.invisible();
        this.includeBodyParts.invisible();
        this.preset.invisible();
        this.fractureStyle.invisible();
        this.pieceCount.invisible();
        this.customInnerColor.invisible();
        this.innerColor.invisible();
        this.shatterFade.invisible();
        this.shatterJitter.invisible();
        this.shatterParticles.invisible();
        this.shatterParticleCount.invisible();
        this.pointMode.invisible();
        this.physicsMode.invisible();
        this.dirYaw.invisible();
        this.dirPitch.invisible();
        this.dirStrength.invisible();
        this.radialStrength.invisible();
        this.randomAmount.invisible();
        this.seed.invisible();
        this.rotationAmount.invisible();
        this.pointX.invisible();
        this.pointY.invisible();
        this.pointZ.invisible();
        this.pointStrength.invisible();
        this.stagger.invisible();
        this.pointAway.invisible();
        this.invertOrder.invisible();
        this.physDuration.invisible();
        this.physGravity.invisible();
        this.physFriction.invisible();
        this.physBounciness.invisible();
        this.physGround.invisible();
        this.physWorld.invisible();
        this.physWorldMargin.invisible();
        this.physExplosionEnabled.invisible();
        this.physExplosionStrength.invisible();
        this.physExplosionRadius.invisible();
        this.physExplosionCone.invisible();
        this.physWave.invisible();
        this.physWaveTime.invisible();
        this.physSupport.invisible();
        this.physClusterSize.invisible();
        this.physClusterStrength.invisible();
        this.physMaxBodies.invisible();

        this.add(this.enabled);
        this.add(this.destruction);
        this.add(this.includeBodyParts);
        this.add(this.preset);
        this.add(this.fractureStyle);
        this.add(this.pieceCount);
        this.add(this.customInnerColor);
        this.add(this.innerColor);
        this.add(this.shatterFade);
        this.add(this.shatterJitter);
        this.add(this.shatterParticles);
        this.add(this.shatterParticleCount);
        this.add(this.pointMode);
        this.add(this.physicsMode);
        this.add(this.dirYaw);
        this.add(this.dirPitch);
        this.add(this.dirStrength);
        this.add(this.radialStrength);
        this.add(this.randomAmount);
        this.add(this.seed);
        this.add(this.rotationAmount);
        this.add(this.pointX);
        this.add(this.pointY);
        this.add(this.pointZ);
        this.add(this.pointStrength);
        this.add(this.stagger);
        this.add(this.pointAway);
        this.add(this.invertOrder);
        this.add(this.physDuration);
        this.add(this.physGravity);
        this.add(this.physFriction);
        this.add(this.physBounciness);
        this.add(this.physGround);
        this.add(this.physWorld);
        this.add(this.physWorldMargin);
        this.add(this.physExplosionEnabled);
        this.add(this.physExplosionStrength);
        this.add(this.physExplosionRadius);
        this.add(this.physExplosionCone);
        this.add(this.physWave);
        this.add(this.physWaveTime);
        this.add(this.physSupport);
        this.add(this.physClusterSize);
        this.add(this.physClusterStrength);
        this.add(this.physMaxBodies);
    }


    @Override
    public boolean isVisible()
    {
        return super.isVisible() && this.enabled.get() && this.getParent() instanceof Form form && supportsFormDestruction(form);
    }


    /**
     * Returns true when this configuration is still untouched and disabled.
     */
    public boolean isDefault()
    {
        return !this.enabled.get()
            && this.destruction.get() == 0F
            && this.includeBodyParts.get()
            && this.preset.get() == 0
            && this.fractureStyle.get() == STYLE_VORONOI
            && this.pieceCount.get() == DEFAULT_PIECES
            && !this.customInnerColor.get()
            && !this.shatterFade.get()
            && !this.shatterParticles.get()
            && !this.pointMode.get()
            && this.physicsMode.get()
            && !this.physExplosionEnabled.get()
            && this.physExplosionStrength.get() == 10F
            && !this.physWave.get()
            && !this.physSupport.get()
            && this.physClusterSize.get() == 1
            && this.dirStrength.get() == 0F
            && this.radialStrength.get() == 2F
            && this.seed.get() == 0;
    }


    public boolean isWorthStoring()
    {
        return !this.isDefault();
    }


    public float effectiveExplosionStrength()
    {
        return this.physExplosionEnabled.get() ? this.physExplosionStrength.get() : 0F;
    }


    public int effectivePieceCount()
    {
        int style = this.fractureStyle.get();
        int max = style == STYLE_PARTICLES ? MAX_PARTICLE_PIECES : MAX_SHARD_PIECES;

        return Math.max(MIN_PIECES, Math.min(max, this.pieceCount.get()));
    }


    /**
     * Applies one of the 8 ready-made form destruction presets.
     */
    public void applyPreset(Preset preset)
    {
        if (preset == null)
        {
            return;
        }

        this.enabled.set(true);
        this.preset.set(preset.ordinal());
        this.physicsMode.set(true);
        this.pointMode.set(false);
        this.physDuration.set(6F);
        this.physGravity.set(16F);
        this.physFriction.set(0.6F);
        this.physBounciness.set(0.15F);
        this.physGround.set(true);
        this.physWorld.set(true);
        this.dirStrength.set(0F);
        this.radialStrength.set(1.5F);
        this.physExplosionEnabled.set(false);
        this.physExplosionStrength.set(10F);
        this.physExplosionRadius.set(8F);
        this.physExplosionCone.set(0F);
        this.physWave.set(false);
        this.physWaveTime.set(1.2F);
        this.physSupport.set(false);
        this.physClusterSize.set(1);
        this.physClusterStrength.set(400F);
        this.shatterFade.set(false);
        this.shatterParticles.set(false);
        this.shatterParticleCount.set(4);
        this.shatterJitter.set(0.15F);
        this.randomAmount.set(0.75F);
        this.rotationAmount.set(1F);

        if (preset == Preset.SHATTER_VORONOI)
        {
            this.fractureStyle.set(STYLE_VORONOI);
            this.pieceCount.set(24);
            this.radialStrength.set(1.8F);
            this.shatterJitter.set(0.2F);
        }
        else if (preset == Preset.VOXEL_CRUMBLE)
        {
            this.fractureStyle.set(STYLE_VOXEL);
            this.pieceCount.set(32);
            this.radialStrength.set(1.2F);
            this.shatterJitter.set(0F);
        }
        else if (preset == Preset.POLYGON_GLASS)
        {
            this.fractureStyle.set(STYLE_POLYGON);
            this.pieceCount.set(28);
            this.radialStrength.set(2.5F);
            this.physBounciness.set(0.3F);
            this.rotationAmount.set(1.8F);
            this.shatterJitter.set(0.25F);
        }
        else if (preset == Preset.DUST_PEBBLES)
        {
            this.fractureStyle.set(STYLE_PARTICLES);
            this.pieceCount.set(140);
            this.radialStrength.set(2.2F);
            this.randomAmount.set(1.4F);
            this.shatterFade.set(true);
            this.shatterParticles.set(true);
            this.shatterParticleCount.set(6);
        }
        else if (preset == Preset.LIMB_BURST)
        {
            this.fractureStyle.set(STYLE_LIMB);
            this.pieceCount.set(12);
            this.radialStrength.set(3F);
            this.rotationAmount.set(1.5F);
            this.physBounciness.set(0.25F);
        }
        else if (preset == Preset.CINEMATIC_BLAST)
        {
            this.fractureStyle.set(STYLE_VORONOI);
            this.pieceCount.set(42);
            this.physExplosionEnabled.set(true);
            this.physExplosionStrength.set(18F);
            this.physExplosionRadius.set(10F);
            this.physExplosionCone.set(0.25F);
            this.dirPitch.set(25F);
            this.radialStrength.set(3.5F);
            this.randomAmount.set(1.6F);
            this.rotationAmount.set(2.2F);
            this.shatterParticles.set(true);
            this.shatterParticleCount.set(8);
        }
        else if (preset == Preset.SLOW_MO_SHATTER)
        {
            this.fractureStyle.set(STYLE_VORONOI);
            this.pieceCount.set(32);
            this.physDuration.set(12F);
            this.physGravity.set(2.8F);
            this.radialStrength.set(1.4F);
            this.randomAmount.set(0.9F);
            this.rotationAmount.set(0.65F);
            this.shatterJitter.set(0.3F);
        }
        else if (preset == Preset.COLLAPSE)
        {
            this.fractureStyle.set(STYLE_VOXEL);
            this.pieceCount.set(28);
            this.physWave.set(true);
            this.physWaveTime.set(1.4F);
            this.physSupport.set(true);
            this.physClusterSize.set(2);
            this.physClusterStrength.set(40F);
            this.radialStrength.set(0.4F);
            this.randomAmount.set(0.35F);
            this.rotationAmount.set(0.7F);
            this.invertOrder.set(false);
        }
    }


    public enum Preset
    {
        SHATTER_VORONOI("Voronoi Shatter"),
        VOXEL_CRUMBLE("Voxel Crumble"),
        POLYGON_GLASS("Polygon / Shell"),
        DUST_PEBBLES("Dust / Pebbles"),
        LIMB_BURST("Limb / Part Burst"),
        CINEMATIC_BLAST("Cinematic Blast"),
        SLOW_MO_SHATTER("Slow-Mo Shatter"),
        COLLAPSE("Collapse / Melt");

        public final String label;

        Preset(String label)
        {
            this.label = label;
        }
    }
}
