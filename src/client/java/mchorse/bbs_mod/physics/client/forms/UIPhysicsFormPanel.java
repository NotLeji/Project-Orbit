package mchorse.bbs_mod.physics.client.forms;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.physics.structure.StructureDestruction;
import mchorse.bbs_mod.physics.destruction.FormDestructionConfig;
import mchorse.bbs_mod.physics.destruction.FormDestructions;
import mchorse.bbs_mod.vfx.forms.FormDestructionProperties;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.physics.BBSPhysics;
import mchorse.bbs_mod.physics.client.scene.ProjectScene;
import mchorse.bbs_mod.physics.client.scene.ProjectScenes;
import mchorse.bbs_mod.physics.client.scene.PhysicsBake;
import mchorse.bbs_mod.ui.forms.editors.panels.UIFormPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.physics.chain.FormChains;
import mchorse.bbs_mod.physics.client.chain.UIChainSection;
import mchorse.bbs_mod.physics.client.ragdoll.UIRagdollSection;
import mchorse.bbs_mod.physics.forms.FormBody;
import mchorse.bbs_mod.physics.forms.PhysicsForms;
import mchorse.bbs_mod.physics.forms.PhysicsType;
import mchorse.bbs_mod.physics.ragdoll.FormRagdoll;
import mchorse.bbs_mod.physics.ragdoll.FormRagdolls;

import java.util.function.UnaryOperator;

/** Selects one physics type and edits its settings without changing collision markup. */
public class UIPhysicsFormPanel extends UIFormPanel<Form>
{
    private final UIButton physicsType;
    private final UIElement physicsTypeRow;
    private final UITrackpad destructionStrength;
    private final UIElement destructionStrengthRow;
    private final UIButton formDestructionSubMode;
    private final UIElement formDestructionSubModeRow;
    private final UITrackpad formBreakStrength;
    private final UIElement formBreakStrengthRow;
    private final UITrackpad formShatterStrength;
    private final UIElement formShatterStrengthRow;
    private final UIButton formFractureStyle;
    private final UITrackpad formPieceCount;
    private final UIElement formPieceCountRow;
    private final UIToggle formLimbSubShatter;
    private final UITrackpad formShardMass;
    private final UIElement formShardMassRow;
    private final UITrackpad formShardFriction;
    private final UITrackpad formShardRestitution;
    private final UIElement formShardMaterialRow;
    private final UIToggle formCustomInnerColor;
    private final UIColor formInnerColor;
    private final UITrackpad formDestructionAuthority;
    private final UIElement formDestructionAuthorityRow;

    /** Blender's "Bake to Keyframes": the recording becomes ordinary keys, see {@link PhysicsBake}. */
    private final UIButton bake;

    private final UICirculate type;
    private final UIElement typeRow;
    private final UITrackpad mass;
    private final UIElement massRow;
    private final UITrackpad friction;
    private final UIElement frictionRow;
    private final UITrackpad restitution;
    private final UIElement restitutionRow;

    public UITrackpad linearDamping;
    public UITrackpad angularDamping;
    private final UIElement dampingRow;
    public UITrackpad gravity;
    private final UIElement gravityRow;
    public UIToggle asleep;
    private final UIToggle[] lockMove = new UIToggle[3];
    private final UIToggle[] lockSpin = new UIToggle[3];
    private final UIElement lockMoveRow;
    private final UIElement lockSpinRow;

    public UITrackpad ragdollMass;
    private final UIElement ragdollMassRow;
    public UITrackpad ragdollDamping;
    private final UIElement ragdollDampingRow;
    public UITrackpad ragdollFriction;
    private final UIElement ragdollFrictionRow;
    public UITrackpad ragdollGravity;
    private final UIElement ragdollGravityRow;
    public UITrackpad muscles;
    public UITrackpad muscleDamping;
    private final UIElement musclesRow;
    public UIToggle ragdollSelfCollide;

    private final UIRagdollSection ragdollBones;

    private final UIChainSection chainBones;
    private final UITrackpad chainAuthority;
    private final UIElement chainAuthorityRow;

    /** One per type, because the same element cannot hang under two parents. */
    private final UITrackpad bodyAuthority;
    private final UIElement bodyAuthorityRow;
    private final UITrackpad ragdollAuthority;
    private final UIElement ragdollAuthorityRow;

    private boolean syncing;

    public UIPhysicsFormPanel(UIForm editor)
    {
        super(editor);

        this.physicsType = new UIButton(PhysicsKeys.PHYSICS_NONE, (b) -> this.openTypeMenu());
        this.physicsTypeRow = UI.labelRow(PhysicsKeys.PHYSICS_TYPE, this.physicsType);
        this.destructionStrength = new UITrackpad(value ->
        {
            if (!this.syncing && this.form != null) StructureDestruction.setStrength(this.form, value.floatValue());
        });
        this.destructionStrength.limit(0D, 1000D).increment(0.5D);
        this.destructionStrength.tooltip(PhysicsKeys.DESTRUCTION_STRENGTH_TOOLTIP);
        this.destructionStrengthRow = UI.labelRow(PhysicsKeys.DESTRUCTION_STRENGTH, this.destructionStrength);

        this.formDestructionSubMode = new UIButton(IKey.constant("Intact -> Shatter"), (b) -> this.openDestructionSubModeMenu());
        this.formDestructionSubModeRow = UI.labelRow(IKey.constant("Sub-mode"), this.formDestructionSubMode);
        this.formBreakStrength = new UITrackpad((v) -> this.editFormDestruction((c) -> c.withBreakStrength(v.floatValue())));
        this.formBreakStrength.limit(0D, 1000D).increment(0.5D);
        this.formBreakStrengthRow = UI.labelRow(IKey.constant("Break strength"), this.formBreakStrength);
        this.formShatterStrength = new UITrackpad((v) -> this.editFormDestruction((c) -> c.withShatterStrength(v.floatValue())));
        this.formShatterStrength.limit(0D, 1000D).increment(0.5D);
        this.formShatterStrengthRow = UI.labelRow(IKey.constant("Shatter strength"), this.formShatterStrength);
        this.formFractureStyle = new UIButton(IKey.constant("Style: Voronoi (Jagged)"), (b) -> this.openDestructionStyleMenu());
        this.formPieceCount = new UITrackpad((v) -> this.editFormDestruction((c) -> c.withPieceCount(v.intValue())));
        this.formPieceCount.limit(FormDestructionProperties.MIN_PIECES, FormDestructions.MAX_LIVE_BODIES, true).increment(4);
        this.formPieceCountRow = UI.labelRow(IKey.constant("Pieces (<= 128)"), this.formPieceCount);
        this.formLimbSubShatter = new UIToggle(IKey.constant("Sub-shatter limbs"), (b) -> this.editFormDestruction((c) -> c.withLimbSubShatter(b.getValue())));
        this.formShardMass = new UITrackpad((v) -> this.editFormDestruction((c) -> c.withShardMass(v.floatValue())));
        this.formShardMass.limit(0.05D, 1000D).increment(0.25D);
        this.formShardMassRow = UI.labelRow(IKey.constant("Shard mass"), this.formShardMass);
        this.formShardFriction = new UITrackpad((v) -> this.editFormDestruction((c) -> c.withShardFriction(v.floatValue())));
        this.formShardFriction.limit(0D, 2D).increment(0.05D);
        this.formShardRestitution = new UITrackpad((v) -> this.editFormDestruction((c) -> c.withShardRestitution(v.floatValue())));
        this.formShardRestitution.limit(0D, 1D).increment(0.05D);
        this.formShardMaterialRow = UI.row(this.formShardFriction, this.formShardRestitution);
        this.formCustomInnerColor = new UIToggle(IKey.constant("Custom inner color"), (b) ->
        {
            if (!this.syncing && this.form != null)
            {
                this.form.vfxDestruction().customInnerColor.set(b.getValue());
            }
        });
        this.formInnerColor = new UIColor((c) ->
        {
            if (!this.syncing && this.form != null)
            {
                this.form.vfxDestruction().innerColor.set(Color.rgb(c));
            }
        });
        this.formDestructionAuthority = PhysicsFields.authority(this::setAuthority);
        this.formDestructionAuthorityRow = UI.labelRow(PhysicsKeys.AUTHORITY, this.formDestructionAuthority);
        this.bake = new UIButton(PhysicsKeys.BAKE, (b) -> this.confirmBake());
        this.bake.tooltip(PhysicsKeys.BAKE_TOOLTIP);

        /* Type, as three-way as it needs to be: Blender's Active/Passive, no more. */
        this.type = new UICirculate((b) -> this.editBody((body) -> body.withPassive(b.getValue() == 1)));
        this.type.addLabel(PhysicsKeys.BODY_TYPE_ACTIVE);
        this.type.addLabel(PhysicsKeys.BODY_TYPE_PASSIVE);
        this.type.tooltip(PhysicsKeys.BODY_TYPE_TOOLTIP);
        this.typeRow = UI.labelRow(PhysicsKeys.BODY_TYPE, this.type);

        this.mass = new UITrackpad((v) -> this.editBody((body) -> body.withMass(v.floatValue())));
        this.mass.limit(0.01D, 10000D).increment(1D);
        this.mass.tooltip(PhysicsKeys.BODY_MASS_TOOLTIP);

        /* The material estimate is a one-off calculation rather than a property, so it belongs on
         * the number it fills in — not on a row of its own reading like a sentence. */
        UIIcon material = new UIIcon(Icons.MORE, (b) -> this.openMaterialMenu());

        material.tooltip(PhysicsKeys.MATERIAL_TOOLTIP);

        UIElement massGroup = new UIElement();

        massGroup.h(UIConstants.CONTROL_HEIGHT);
        this.mass.relative(massGroup).w(1F, -16 - UIConstants.MARGIN).h(UIConstants.CONTROL_HEIGHT);
        material.relative(massGroup).x(1F).y(0.5F).wh(16, 16).anchor(1F, 0.5F);
        massGroup.add(this.mass, material);

        this.massRow = UI.labelRow(PhysicsKeys.MASS, UIConstants.VALUE_WIDTH, massGroup);

        this.friction = new UITrackpad((v) -> this.editBody((body) -> body.withFriction(v.floatValue())));
        this.friction.limit(0D, 1D).increment(0.05D);
        this.frictionRow = UI.labelRow(PhysicsKeys.FRICTION, this.friction);

        this.restitution = new UITrackpad((v) -> this.editBody((body) -> body.withRestitution(v.floatValue())));
        this.restitution.limit(0D, 1D).increment(0.05D);
        this.restitutionRow = UI.labelRow(PhysicsKeys.RESTITUTION, this.restitution);

        this.linearDamping = new UITrackpad((v) -> this.editBody((body) -> body.withLinearDamping(v.floatValue())));
        this.linearDamping.limit(0D, 1D).increment(0.01D).values(0.01D, 0.001D, 0.05D);
        this.linearDamping.tooltip(PhysicsKeys.BODY_LINEAR_DAMPING_TOOLTIP);
        this.angularDamping = new UITrackpad((v) -> this.editBody((body) -> body.withAngularDamping(v.floatValue())));
        this.angularDamping.limit(0D, 1D).increment(0.01D).values(0.01D, 0.001D, 0.05D);
        this.angularDamping.tooltip(PhysicsKeys.BODY_ANGULAR_DAMPING_TOOLTIP);
        this.dampingRow = UI.column(UIConstants.MARGIN, 0, UI.label(PhysicsKeys.BODY_DAMPING), UI.row(this.linearDamping, this.angularDamping));

        this.gravity = new UITrackpad((v) -> this.editBody((body) -> body.withGravity(v.floatValue())));
        this.gravity.limit(-2D, 2D).increment(0.05D);
        this.gravity.tooltip(PhysicsKeys.BODY_GRAVITY_TOOLTIP);
        this.gravityRow = UI.labelRow(PhysicsKeys.BODY_GRAVITY, this.gravity);

        this.asleep = new UIToggle(PhysicsKeys.BODY_ASLEEP, (b) -> this.editBody((body) -> body.withAsleep(b.getValue())));
        this.asleep.tooltip(PhysicsKeys.BODY_ASLEEP_TOOLTIP);

        /* One tick per axis, two rows: what the body may not do. A frozen axis is a door, a
         * wheel, a swing — without a joint. */
        IKey[] axes = {IKey.constant("X"), IKey.constant("Y"), IKey.constant("Z")};
        int[] bits = {FormBody.AXIS_X, FormBody.AXIS_Y, FormBody.AXIS_Z};

        for (int i = 0; i < 3; i++)
        {
            int bit = bits[i];

            this.lockMove[i] = new UIToggle(axes[i], (b) -> this.editBody((body) -> body.withLockMove(FormBody.toggle(body.lockMove(), bit, b.getValue()))));
            this.lockSpin[i] = new UIToggle(axes[i], (b) -> this.editBody((body) -> body.withLockSpin(FormBody.toggle(body.lockSpin(), bit, b.getValue()))));
        }

        this.lockMoveRow = UI.labelRow(PhysicsKeys.BODY_LOCK_MOVE, UI.row(this.lockMove[0], this.lockMove[1], this.lockMove[2]));
        this.lockMoveRow.tooltip(PhysicsKeys.BODY_LOCK_TOOLTIP);
        this.lockSpinRow = UI.labelRow(PhysicsKeys.BODY_LOCK_SPIN, UI.row(this.lockSpin[0], this.lockSpin[1], this.lockSpin[2]));
        this.lockSpinRow.tooltip(PhysicsKeys.BODY_LOCK_TOOLTIP);

        this.ragdollMass = new UITrackpad((v) -> this.editRagdoll((ragdoll) -> ragdoll.withMass(v.floatValue())));
        this.ragdollMass.limit(0D, 10000D).increment(1D);
        this.ragdollMass.tooltip(PhysicsKeys.RAGDOLL_MASS_TOOLTIP);
        this.ragdollMassRow = UI.labelRow(PhysicsKeys.RAGDOLL_MASS, this.ragdollMass);

        this.ragdollDamping = new UITrackpad((v) -> this.editRagdoll((ragdoll) -> ragdoll.withDamping(v.floatValue())));
        this.ragdollDamping.limit(0D, 1D).increment(0.05D);
        this.ragdollDamping.tooltip(PhysicsKeys.RAGDOLL_DAMPING_TOOLTIP);
        this.ragdollDampingRow = UI.labelRow(PhysicsKeys.RAGDOLL_DAMPING, this.ragdollDamping);

        this.ragdollFriction = new UITrackpad((v) -> this.editRagdoll((ragdoll) -> ragdoll.withFriction(v.floatValue())));
        this.ragdollFriction.limit(0D, 100D).increment(0.5D);
        this.ragdollFriction.tooltip(PhysicsKeys.RAGDOLL_FRICTION_TOOLTIP);
        this.ragdollFrictionRow = UI.labelRow(PhysicsKeys.RAGDOLL_FRICTION, this.ragdollFriction);

        this.ragdollGravity = new UITrackpad((v) -> this.editRagdoll((ragdoll) -> ragdoll.withGravity(v.floatValue())));
        this.ragdollGravity.limit(-2D, 2D).increment(0.05D);
        this.ragdollGravity.tooltip(PhysicsKeys.BODY_GRAVITY_TOOLTIP);
        this.ragdollGravityRow = UI.labelRow(PhysicsKeys.BODY_GRAVITY, this.ragdollGravity);

        this.muscles = new UITrackpad((v) -> this.editRagdoll((ragdoll) -> ragdoll.withMuscles(v.floatValue())));
        this.muscles.limit(0D, 1D).increment(0.05D);
        this.muscles.tooltip(PhysicsKeys.RAGDOLL_MUSCLES_TOOLTIP);
        this.muscleDamping = new UITrackpad((v) -> this.editRagdoll((ragdoll) -> ragdoll.withMuscleDamping(v.floatValue())));
        this.muscleDamping.limit(0D, 1D).increment(0.05D);
        this.muscleDamping.tooltip(PhysicsKeys.RAGDOLL_MUSCLE_DAMPING_TOOLTIP);
        this.musclesRow = UI.column(UIConstants.MARGIN, 0, UI.label(PhysicsKeys.RAGDOLL_MUSCLES), UI.row(this.muscles, this.muscleDamping));

        this.ragdollSelfCollide = new UIToggle(PhysicsKeys.RAGDOLL_SELF_COLLIDE, (b) -> this.editRagdoll((ragdoll) -> ragdoll.withSelfCollide(b.getValue())));
        this.ragdollSelfCollide.tooltip(PhysicsKeys.RAGDOLL_SELF_COLLIDE_TOOLTIP);

        this.bodyAuthority = PhysicsFields.authority(this::setAuthority);
        this.bodyAuthorityRow = UI.labelRow(PhysicsKeys.AUTHORITY, this.bodyAuthority);
        this.ragdollAuthority = PhysicsFields.authority(this::setAuthority);
        this.ragdollAuthorityRow = UI.labelRow(PhysicsKeys.AUTHORITY, this.ragdollAuthority);

        this.ragdollBones = new UIRagdollSection(() -> this.options.resize());

        this.chainAuthority = PhysicsFields.authority(this::setAuthority);
        this.chainAuthorityRow = UI.labelRow(PhysicsKeys.AUTHORITY, this.chainAuthority);
        this.chainBones = new UIChainSection(() -> this.options.resize());

    }

    /* Editing */

    private void openTypeMenu()
    {
        if (this.form == null)
        {
            return;
        }

        this.getContext().replaceContextMenu((menu) ->
        {
            menu.action(Icons.CLOSE, PhysicsKeys.PHYSICS_NONE, () -> this.selectType(PhysicsType.NONE));
            menu.action(Icons.BLOCK, PhysicsKeys.BODY_TITLE, () -> this.selectType(PhysicsType.BODY));

            if (this.form instanceof StructureForm || FormDestructionProperties.supportsFormDestruction(this.form))
            {
                menu.action(Icons.BLOCK, PhysicsKeys.DESTRUCTION, () -> this.selectType(PhysicsType.DESTRUCTION));
            }

            if (this.form instanceof ModelForm)
            {
                menu.action(Icons.LIMB, PhysicsKeys.RAGDOLL_TITLE, () -> this.selectType(PhysicsType.RAGDOLL));
                menu.action(Icons.CURVES, PhysicsKeys.PHYSICS_CHAINS, () -> this.selectType(PhysicsType.CHAIN));
            }
        });
    }

    private void selectType(PhysicsType type)
    {
        PhysicsForms.setType(this.form, type);
        this.sync();
    }

    /** Fills the mass in from a material's density and the volume of what is marked up. */
    private void openMaterialMenu()
    {
        if (this.form == null)
        {
            return;
        }

        this.getContext().replaceContextMenu((menu) ->
        {
            for (BodyMaterials.Material material : BodyMaterials.ALL)
            {
                menu.action(Icons.MATERIAL, material.label(), () ->
                {
                    float estimated = BodyMaterials.estimate(this.form, material);

                    if (estimated > 0F)
                    {
                        this.editBody((body) -> body.withMass(estimated));
                        this.mass.setValue(estimated);
                    }
                });
            }
        });
    }

    private void setAuthority(float value)
    {
        if (!this.syncing && this.form != null)
        {
            PhysicsForms.setAuthority(this.form, value);
        }
    }

    private void editBody(UnaryOperator<FormBody> edit)
    {
        if (this.syncing || this.form == null)
        {
            return;
        }

        PhysicsForms.setBody(this.form, edit.apply(PhysicsForms.getBody(this.form)));
    }

    private void editRagdoll(UnaryOperator<FormRagdoll> edit)
    {
        if (this.syncing || this.form == null)
        {
            return;
        }

        FormRagdolls.set(this.form, edit.apply(FormRagdolls.get(this.form)));
    }


    private void editFormDestruction(UnaryOperator<FormDestructionConfig> edit)
    {
        if (this.syncing || this.form == null)
        {
            return;
        }

        FormDestructions.set(this.form, edit.apply(FormDestructions.get(this.form)));
    }


    private void openDestructionSubModeMenu()
    {
        if (this.form == null)
        {
            return;
        }

        this.getContext().replaceContextMenu((menu) ->
        {
            menu.action(Icons.BLOCK, IKey.constant(FormDestructionConfig.SubMode.INTACT_SHATTER.label), () ->
            {
                this.editFormDestruction((c) -> c.withSubMode(FormDestructionConfig.SubMode.INTACT_SHATTER));
                this.sync();
            });

            if (FormDestructions.supportsSubModes(this.form))
            {
                menu.action(Icons.LIMB, IKey.constant(FormDestructionConfig.SubMode.LIMB_DISMEMBER.label), () ->
                {
                    this.editFormDestruction((c) -> c.withSubMode(FormDestructionConfig.SubMode.LIMB_DISMEMBER));
                    this.sync();
                });
                menu.action(Icons.POSE, IKey.constant(FormDestructionConfig.SubMode.RAGDOLL_SHATTER.label), () ->
                {
                    this.editFormDestruction((c) -> c.withSubMode(FormDestructionConfig.SubMode.RAGDOLL_SHATTER));
                    this.sync();
                });
            }
        });
    }


    private void openDestructionStyleMenu()
    {
        if (this.form == null)
        {
            return;
        }

        this.getContext().replaceContextMenu((menu) ->
        {
            for (int s = FormDestructionProperties.STYLE_VORONOI; s <= FormDestructionProperties.STYLE_LIMB; s++)
            {
                int styleIndex = s;

                menu.action(Icons.BLOCK, IKey.constant(FormDestructionProperties.styleLabel(styleIndex)), () ->
                {
                    this.editFormDestruction((c) -> c.withFractureStyle(styleIndex));
                    this.sync();
                });
            }
        });
    }

    /* Syncing the UI */

    @Override
    public void startEdit(Form form)
    {
        super.startEdit(form);

        this.ragdollBones.setForm(form);
        this.chainBones.setForm(form);
        this.sync();
    }

    /**
     * A body part clicked in the viewport should land in the bone list on screen, instead of
     * bouncing the author into the pose editor.
     */
    @Override
    public boolean pickBoneInList(String bone)
    {
        if (this.form == null)
        {
            return false;
        }

        if (FormRagdolls.isEnabled(this.form) && this.ragdollBones.pickBoneInList(bone))
        {
            return true;
        }

        return FormChains.isEnabled(this.form) && this.chainBones.pickBoneInList(bone);
    }

    private void sync()
    {
        if (this.form == null)
        {
            return;
        }

        this.syncing = true;

        FormBody body = PhysicsForms.getBody(this.form);
        boolean ragdoll = FormRagdolls.isEnabled(this.form);
        boolean chain = FormChains.isEnabled(this.form);
        float authority = PhysicsForms.getAuthority(this.form);

        this.physicsType.label = switch (PhysicsForms.getType(this.form))
        {
            case NONE -> PhysicsKeys.PHYSICS_NONE;
            case BODY -> PhysicsKeys.BODY_TITLE;
            case RAGDOLL -> PhysicsKeys.RAGDOLL_TITLE;
            case CHAIN -> PhysicsKeys.PHYSICS_CHAINS;
            case DESTRUCTION -> PhysicsKeys.DESTRUCTION;
        };
        this.destructionStrength.setValue(StructureDestruction.strength(this.form));
        FormDestructionConfig fdc = FormDestructions.get(this.form);

        this.formDestructionSubMode.label = IKey.constant(fdc.subMode().label);
        this.formBreakStrength.setValue(fdc.breakStrength());
        this.formShatterStrength.setValue(fdc.shatterStrength());
        this.formFractureStyle.label = IKey.constant("Style: " + FormDestructionProperties.styleLabel(fdc.fractureStyle()));
        this.formPieceCount.setValue(fdc.pieceCount());
        this.formLimbSubShatter.setValue(fdc.limbSubShatter());
        this.formShardMass.setValue(fdc.shardMass());
        this.formShardFriction.setValue(fdc.shardFriction());
        this.formShardRestitution.setValue(fdc.shardRestitution());
        this.formCustomInnerColor.setValue(this.form.vfxDestruction().customInnerColor.get());
        this.formInnerColor.setColor(this.form.vfxDestruction().innerColor.get().getARGBColor());
        this.formDestructionAuthority.setValue(authority);
        this.type.setValue(body.passive() ? 1 : 0);
        this.mass.setValue(body.mass());
        this.friction.setValue(body.friction());
        this.restitution.setValue(body.restitution());
        this.linearDamping.setValue(body.linearDamping());
        this.angularDamping.setValue(body.angularDamping());
        this.gravity.setValue(body.gravity());
        this.asleep.setValue(body.asleep());

        int[] bits = {FormBody.AXIS_X, FormBody.AXIS_Y, FormBody.AXIS_Z};

        for (int i = 0; i < 3; i++)
        {
            this.lockMove[i].setValue((body.lockMove() & bits[i]) != 0);
            this.lockSpin[i].setValue((body.lockSpin() & bits[i]) != 0);
        }

        FormRagdoll ragdollConfig = FormRagdolls.get(this.form);

        this.ragdollMass.setValue(ragdollConfig.mass());
        this.ragdollDamping.setValue(ragdollConfig.damping());
        this.ragdollFriction.setValue(ragdollConfig.friction());
        this.ragdollGravity.setValue(ragdollConfig.gravity());
        this.muscles.setValue(ragdollConfig.muscles());
        this.muscleDamping.setValue(ragdollConfig.muscleDamping());
        this.ragdollSelfCollide.setValue(ragdollConfig.selfCollide());
        this.bodyAuthority.setValue(authority);
        this.ragdollAuthority.setValue(authority);
        this.chainAuthority.setValue(authority);

        if (ragdoll)
        {
            this.ragdollBones.setForm(this.form);
        }

        if (chain)
        {
            this.chainBones.setForm(this.form);
        }

        this.rebuild(body.enabled(), ragdoll, chain);

        this.syncing = false;
    }

    private void rebuild(boolean body, boolean ragdoll, boolean chain)
    {
        this.options.removeAll();
        this.options.add(this.physicsTypeRow);

        if (StructureDestruction.isEnabled(this.form))
        {
            this.options.add(this.destructionStrengthRow);
        }
        else if (FormDestructions.isEnabled(this.form))
        {
            FormDestructionConfig fdc = FormDestructions.get(this.form);

            if (FormDestructions.supportsSubModes(this.form))
            {
                this.options.add(this.formDestructionSubModeRow);
            }

            if (fdc.subMode() == FormDestructionConfig.SubMode.RAGDOLL_SHATTER && FormDestructions.supportsSubModes(this.form))
            {
                this.options.add(this.formDestructionAuthorityRow);
            }

            this.options.add(this.formBreakStrengthRow);

            if (fdc.subMode() == FormDestructionConfig.SubMode.RAGDOLL_SHATTER || fdc.limbSubShatter())
            {
                this.options.add(this.formShatterStrengthRow);
            }

            if (fdc.subMode() == FormDestructionConfig.SubMode.INTACT_SHATTER || !FormDestructions.supportsSubModes(this.form))
            {
                this.options.add(this.formFractureStyle, this.formPieceCountRow);
            }
            else if (fdc.subMode() == FormDestructionConfig.SubMode.LIMB_DISMEMBER)
            {
                this.options.add(this.formLimbSubShatter);
            }

            this.options.add(this.formShardMassRow, this.formShardMaterialRow, this.formCustomInnerColor, this.formInnerColor);
        }

        if (body)
        {
            this.options.add(PhysicsFields.section(PhysicsKeys.SECTION_MOTION, "physics.body.motion",
                this.typeRow, this.massRow, this.gravityRow, this.dampingRow, this.asleep, this.bodyAuthorityRow));
            this.options.add(this.frictionRow, this.restitutionRow);
            this.options.add(PhysicsFields.section(PhysicsKeys.SECTION_LIMITS, "physics.body.limits",
                this.lockMoveRow, this.lockSpinRow));
        }
        else if (ragdoll)
        {
            this.options.add(PhysicsFields.section(PhysicsKeys.SECTION_MOTION, "physics.ragdoll.motion",
                this.ragdollAuthorityRow, this.ragdollMassRow, this.ragdollDampingRow,
                this.ragdollGravityRow, this.musclesRow));
            this.options.add(this.ragdollFrictionRow, this.ragdollSelfCollide);
            this.options.add(this.ragdollBones);
        }
        else if (chain)
        {
            this.options.add(PhysicsFields.section(PhysicsKeys.SECTION_MOTION, "physics.chain.motion", this.chainAuthorityRow), this.chainBones);
        }

        if (body || ragdoll || chain)
        {
            this.options.add(this.bake);
        }

        this.options.resize();
    }

    /* Baking */

    /**
     * Asks first. The bake is one step of the film's undo history, so it is not the point of no
     * return it is in Blender — but it overwrites every key on the tracks it touches, and an author
     * who clicked the wrong form would rather hear that before than after.
     */
    private void confirmBake()
    {
        if (this.form == null)
        {
            return;
        }

        UIOverlay.addOverlay(this.getContext(), new UIConfirmOverlayPanel(PhysicsKeys.BAKE_TITLE, PhysicsKeys.BAKE_CONFIRM, (confirmed) ->
        {
            if (confirmed)
            {
                this.bake();
            }
        }));
    }

    /**
     * Bakes this form's physics into the replay it is played from.
     *
     * <p>The form on this panel is the editor's working copy, not the replay's form and not the
     * actor the scene simulates, so the bake is addressed by the one thing all three share — the
     * form's path in the tree — and the replay is the one the film editor has selected, which is
     * the replay this editor was opened for. The keys go straight into the film; the handle on
     * this copy is set to 1 alongside, so that what the author sees here and what the film holds
     * agree, and so that finishing the edit keeps it.</p>
     */
    private void bake()
    {
        UIProjectPanel panel = this.getParent(UIProjectPanel.class);

        if (panel == null)
        {
            UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

            panel = dashboard == null ? null : dashboard.getPanel(UIProjectPanel.class);
        }

        Character replay = panel == null || panel.replayEditor == null ? null : panel.replayEditor.getReplay();
        ProjectScene scene = panel == null || panel.getController() == null ? null : ProjectScenes.get(panel.getController().editorController);

        if (replay == null || scene == null)
        {
            this.message(PhysicsKeys.BAKE_NO_SCENE);

            return;
        }

        PhysicsBake.Result result;

        try
        {
            result = scene.bake(replay, FormUtils.getPath(this.form));
        }
        catch (Throwable e)
        {
            BBSPhysics.LOGGER.error("Baking the physics of '{}' into keyframes failed.", this.form.getDisplayName(), e);

            this.message(PhysicsKeys.BAKE_FAILED);

            return;
        }

        if (result == null)
        {
            this.message(PhysicsKeys.BAKE_NO_ACTOR);

            return;
        }

        PhysicsForms.setAuthority(this.form, 1F);
        this.sync();

        this.message(PhysicsKeys.BAKE_DONE.format(result.keys(), result.channels(), result.ticks()));
    }

    private void message(IKey message)
    {
        UIOverlay.addOverlay(this.getContext(), new UIMessageOverlayPanel(PhysicsKeys.BAKE_TITLE, message));
    }

    @Override
    protected float getDefaultOptionsWidth()
    {
        return 0.3F;
    }
}
