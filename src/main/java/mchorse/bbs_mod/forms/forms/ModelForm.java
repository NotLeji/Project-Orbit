package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.constraints.BoneConstraintsIO;
import mchorse.bbs_mod.cubic.ik.BoneIKIO;
import mchorse.bbs_mod.cubic.physics.BonePhysicsIO;
import mchorse.bbs_mod.cubic.physics.WindControl;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.utils.ValueBones;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.forms.values.ValueActionsConfig;
import mchorse.bbs_mod.forms.values.ValueShapeKeys;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.physics.chain.ChainKnob;
import mchorse.bbs_mod.physics.chain.FormChains;
import mchorse.bbs_mod.physics.forms.IModelPhysicsForm;
import mchorse.bbs_mod.physics.forms.PhysicsKnobValue;
import mchorse.bbs_mod.physics.forms.ValueData;
import mchorse.bbs_mod.physics.ragdoll.FormRagdolls;
import mchorse.bbs_mod.physics.ragdoll.RagdollKnob;
import mchorse.bbs_mod.physics.ragdoll.RagdollState;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueLinks;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.core.ValueWindControl;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.vfx.forms.IModelSmearChannels;
import mchorse.bbs_mod.vfx.forms.ValueLinesPose;
import mchorse.bbs_mod.vfx.forms.ValueSmearPose;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

public class ModelForm extends Form implements IPosedForm, IModelPhysicsForm, IModelSmearChannels
{
    /** Also what its main tab in the form editor wears — see {@link Form#getIcon()}. */
    public static final Icon ICON = Icons.POSE;

    public final ValueLink texture = new ValueLink("texture", null);
    public final ValueLinks materialTextures = new ValueLinks("material_textures");
    public final ValueString model = new ValueString("model", "");
    public final ValuePose pose = new ValuePose("pose", new Pose());
    public final ValuePose poseOverlay = new ValuePose("pose_overlay", new Pose());
    public final ValueString lipsync = new ValueString("lipsync", "");
    public final ValueActionsConfig actions = new ValueActionsConfig("actions", new ActionsConfig());
    public final ValueColor color = new ValueColor("color", Color.white());
    public final ValueMaterials materials = new ValueMaterials("materials");
    public final ValueShapeKeys shapeKeys = new ValueShapeKeys("shape_keys", new ShapeKeys());
    public final ValueBoolean boneTracks = new ValueBoolean("bone_tracks", true);
    public final ValueBones bones = new ValueBones("bones");
    public final ValueString fpMain = new ValueString("fp_main", "");
    public final ValueString fpOffhand = new ValueString("fp_offhand", "");

    /** The global wind of the form's physics — one compound animatable property, not bound to a bone. */
    public final ValueWindControl wind = new ValueWindControl("wind", new WindControl());

    /**
     * The entity states an OptiFine CEM model asks about and a form cannot know — see
     * {@link mchorse.bbs_mod.cubic.jem.CemStatus}.
     * Every one of them lies over what the entity says, so their defaults change nothing, and they only
     * appear in the editor for a model that carries a CEM program.
     */
    public final ValueBoolean cemSitting = new ValueBoolean("cem_sitting", false);
    public final ValueBoolean cemTamed = new ValueBoolean("cem_tamed", false);
    public final ValueBoolean cemAggressive = new ValueBoolean("cem_aggressive", false);
    public final ValueBoolean cemOnShoulder = new ValueBoolean("cem_on_shoulder", false);
    public final ValueBoolean cemBurning = new ValueBoolean("cem_burning", false);
    public final ValueBoolean cemInLava = new ValueBoolean("cem_in_lava", false);
    public final ValueBoolean cemClimbing = new ValueBoolean("cem_climbing", false);
    public final ValueBoolean cemCrawling = new ValueBoolean("cem_crawling", false);
    public final ValueFloat cemHealth = new ValueFloat("cem_health", 1F);

    /**
     * Runtime per-material texture overrides driven by the per-material animation tracks
     * (keyed by material name). Set each frame by {@code FormProperties} during playback and
     * read first by the renderer's texture resolver; empty means "no track override, use the
     * material's default / the form's default texture".
     */
    public final transient Map<String, Link> materialTextureOverrides = new HashMap<>();

    /**
     * Runtime per-material appearance overrides driven by the material animation tracks
     * (keyed by material name), same lifecycle as {@link #materialTextureOverrides}: set
     * each frame by {@code FormProperties} during playback, read by the renderer over the
     * static {@link #materials} values.
     */
    public final transient Map<String, Color> materialColorOverrides = new HashMap<>();
    public final transient Map<String, Color> materialOverlayOverrides = new HashMap<>();
    public final transient Map<String, Float> materialLightingOverrides = new HashMap<>();
    public final transient Map<String, Integer> materialCullingOverrides = new HashMap<>();
    public final transient Map<String, Boolean> materialVisibilityOverrides = new HashMap<>();

    /** PBR slider overrides (keyed by material name, then by the slider's property name). */
    public final transient Map<String, Map<String, Float>> materialPbrOverrides = new HashMap<>();

    public final transient Map<String, Vector3f> ikTargetOverrides = new HashMap<>();
    public final transient Map<String, Vector3f> poleTargetOverrides = new HashMap<>();
    public final transient Map<String, Float> ikTargetWeights = new HashMap<>();
    public final transient Map<String, Float> poleTargetWeights = new HashMap<>();
    public final transient Map<String, Vector3f> physicsTargetOverrides = new HashMap<>();
    public final transient Map<String, Float> physicsTargetWeights = new HashMap<>();

    private ValueData ragdoll;
    private RagdollState ragdollState;
    private ValueData chain;
    private RagdollState chainState;
    private PhysicsKnobValue[] chainKnobs;
    private PhysicsKnobValue[] ragdollKnobs;
    private ValueSmearPose vfxSmear;
    private ValueLinesPose vfxLines;

    public ModelForm()
    {
        super();

        this.add(this.texture);
        this.materialTextures.invisible();
        this.add(this.materialTextures);
        this.add(this.model);
        this.add(this.pose);
        this.add(this.poseOverlay);

        this.syncOverlayTracks();
        this.add(this.lipsync);

        this.add(this.actions);
        this.add(this.color);
        this.materials.invisible();
        this.add(this.materials);
        this.add(this.shapeKeys);
        this.boneTracks.invisible();
        this.add(this.boneTracks);

        this.bones.invisible();
        this.add(this.bones);
        this.add(this.fpMain);
        this.add(this.fpOffhand);
        this.wind.invisible();
        this.add(this.wind);

        /* Visible, so each is a track of its own: a cat that sits down mid-take is a keyframe like
         * any other. */
        this.add(this.cemSitting);
        this.add(this.cemTamed);
        this.add(this.cemAggressive);
        this.add(this.cemOnShoulder);
        this.add(this.cemBurning);
        this.add(this.cemInLava);
        this.add(this.cemClimbing);
        this.add(this.cemCrawling);
        this.add(this.cemHealth);

        this.ragdoll = new ValueData(FormRagdolls.KEY);
        this.chain = new ValueData(FormChains.KEY);

        this.ragdoll.invisible();
        this.chain.invisible();

        this.add(this.ragdoll);
        this.add(this.chain);

        this.vfxSmear = new ValueSmearPose("smear_frames", new Pose());
        this.vfxLines = new ValueLinesPose("motion_lines", new Pose());
        this.add(this.vfxSmear);
        this.add(this.vfxLines);

        this.chainKnobs = new PhysicsKnobValue[ChainKnob.values().length];
        this.ragdollKnobs = new PhysicsKnobValue[RagdollKnob.values().length];

        for (ChainKnob knob : ChainKnob.values())
        {
            PhysicsKnobValue value = new PhysicsKnobValue(knob.id, knob.fallback, knob.min, knob.max, FormChains::isEnabled);

            this.chainKnobs[knob.ordinal()] = value;
            this.add(value);
        }

        for (RagdollKnob knob : RagdollKnob.values())
        {
            PhysicsKnobValue value = new PhysicsKnobValue(knob.id, knob.fallback, knob.min, knob.max, FormRagdolls::isEnabled);

            this.ragdollKnobs[knob.ordinal()] = value;
            this.add(value);
        }
    }

    @Override
    public ValuePose getPose()
    {
        return this.pose;
    }

    @Override
    public ValuePose getPoseOverlay()
    {
        return this.poseOverlay;
    }

    @Override
    public boolean hasBoneTracks()
    {
        return this.boneTracks.get();
    }

    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        /* Forms saved before the bones group kept the constraints and the IK setup as opaque
         * blobs in the exchange formats; unpack them into the per-bone properties. */
        if (data instanceof MapType map)
        {
            if (map.has("constraints", BaseType.TYPE_MAP))
            {
                BoneConstraintsIO.read(map.getMap("constraints"), this.bones, false);
            }

            if (map.has("ik", BaseType.TYPE_MAP))
            {
                BoneIKIO.read(map.getMap("ik"), this.bones, false);
            }

            if (map.has("physics", BaseType.TYPE_MAP))
            {
                BonePhysicsIO.read(map.getMap("physics"), this.bones, this.wind, false);
            }
        }
    }

    @Override
    public String getDefaultDisplayName()
    {
        return this.model.get();
    }

    @Override
    public Icon getIcon()
    {
        return ICON;
    }


    @Override
    public PhysicsKnobValue bbs_physics$getChainKnob(ChainKnob knob)
    {
        return this.chainKnobs[knob.ordinal()];
    }


    @Override
    public PhysicsKnobValue bbs_physics$getRagdollKnob(RagdollKnob knob)
    {
        return this.ragdollKnobs[knob.ordinal()];
    }


    @Override
    public ValueData bbs_physics$getChain()
    {
        return this.chain;
    }


    @Override
    public RagdollState bbs_physics$getChainState()
    {
        return this.chainState;
    }


    @Override
    public void bbs_physics$setChainState(RagdollState state)
    {
        this.chainState = state;
    }


    @Override
    public ValueData bbs_physics$getRagdoll()
    {
        return this.ragdoll;
    }


    @Override
    public RagdollState bbs_physics$getRagdollState()
    {
        return this.ragdollState;
    }


    @Override
    public void bbs_physics$setRagdollState(RagdollState state)
    {
        this.ragdollState = state;
    }


    @Override
    public BaseKeyframeFactoryValue<Pose> vfxSmearPose()
    {
        return this.vfxSmear;
    }


    @Override
    public BaseKeyframeFactoryValue<Pose> vfxLinesPose()
    {
        return this.vfxLines;
    }
}
