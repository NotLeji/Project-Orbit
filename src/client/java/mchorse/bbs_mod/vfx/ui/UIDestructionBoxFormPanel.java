package mchorse.bbs_mod.vfx.ui;

import mchorse.bbs_mod.vfx.destruction.DestructionBoxFormRenderer;
import mchorse.bbs_mod.vfx.destruction.DestructionFractureMesh;
import mchorse.bbs_mod.vfx.destruction.DestructionPhysics;

import mchorse.bbs_mod.l10n.keys.IKey;

import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIFormPanel;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.vfx.forms.DestructionBoxForm;

/**
 * Editor panel for {@link DestructionBoxForm}: the animatable destruction amount, the blast direction
 * / radial / random scatter sliders, and (v1, until the wand exists) debug buttons to fill or clear a
 * test structure.
 */
public class UIDestructionBoxFormPanel extends UIFormPanel<DestructionBoxForm>
{
    public final UITrackpad destruction;
    public final UIToggle pointMode;
    public final UIToggle physicsMode;
    public final UITrackpad physDuration;
    public final UITrackpad physMaxBodies;
    public final UITrackpad physGravity;
    public final UITrackpad physFriction;
    public final UITrackpad physBounciness;
    public final UIToggle physGround;
    public final UIToggle physWorld;
    public final UITrackpad physWorldMargin;
    public final UIButton physRebake;
    public final UIToggle physExplosionEnabled;
    public final UITrackpad physExplosionStrength;
    public final UITrackpad physExplosionRadius;
    public final UITrackpad physExplosionCone;
    public final UIToggle physWave;
    public final UITrackpad physWaveTime;
    public final UIToggle physInvertOrder;
    public final UIToggle physSupport;
    public final UITrackpad physClusterSize;
    public final UITrackpad physClusterStrength;
    public final UIButton fractureStyle;
    public final UITrackpad physShatter;
    public final UITrackpad physShatterStrength;
    public final UITrackpad shatterJitter;
    public final UIToggle shatterFade;
    public final UIToggle shatterParticles;
    public final UITrackpad shatterParticleCount;
    public final UITrackpad dirYaw;
    public final UITrackpad dirPitch;
    public final UITrackpad dirStrength;
    public final UITrackpad radialStrength;
    public final UITrackpad randomAmount;
    public final UITrackpad seed;
    public final UITrackpad rotationAmount;
    public final UITrackpad pointStrength;
    public final UITrackpad stagger;
    public final UIToggle pointAway;
    public final UIToggle invertOrder;
    public final UITrackpad fillSize;
    public final UIButton fillTest;
    public final UIButton clear;
    public final UILabel count;
    public final UILabel physStatus;
    public final UIToggle affectPhysics;
    public final UITrackpad physicsForceScale;
    public final UIToggle debrisCollidePhysics;
    public final UITrackpad debrisPhysicsCap;

    /* Pre-built sections, added/removed per mode (the inactive mode's section is left out entirely).
     * Built ONCE and re-added (not rebuilt) so the contained widgets are never re-parented. */
    public mchorse.bbs_mod.ui.framework.elements.UISection destructionSection;
    public mchorse.bbs_mod.ui.framework.elements.UISection directionSection;
    public mchorse.bbs_mod.ui.framework.elements.UISection pointSection;
    public mchorse.bbs_mod.ui.framework.elements.UISection physicsSection;
    public mchorse.bbs_mod.ui.framework.elements.UISection explosionSection;
    public mchorse.bbs_mod.ui.framework.elements.UISection waveSection;
    public mchorse.bbs_mod.ui.framework.elements.UISection fractureSection;
    public mchorse.bbs_mod.ui.framework.elements.UISection randomSection;
    public mchorse.bbs_mod.ui.framework.elements.UISection rotationSection;
    public mchorse.bbs_mod.ui.framework.elements.UISection blocksSection;

    public UIDestructionBoxFormPanel(UIForm editor)
    {
        super(editor);

        this.destruction = new UITrackpad((v) -> this.form.destruction.set(v.floatValue()));
        this.destruction.limit(0F, 1F).values(0.01F);
        this.pointMode = new UIToggle(IKey.constant("Point destruction"), (b) ->
        {
            this.form.pointMode.set(b.getValue());

            if (b.getValue())
            {
                this.form.physicsMode.set(false);
            }

            this.bbsvfx$syncModeToggles();
            this.bbsvfx$updateModeVisibility();
        });
        this.physicsMode = new UIToggle(IKey.constant("Physics"), (b) ->
        {
            this.form.physicsMode.set(b.getValue());

            if (b.getValue())
            {
                this.form.pointMode.set(false);
            }

            this.bbsvfx$syncModeToggles();
            this.bbsvfx$updateModeVisibility();
        });
        this.physDuration = new UITrackpad((v) -> this.form.physDuration.set(v.floatValue()));
        this.physDuration.limit(0.5F, 60F).values(0.1F);
        this.physMaxBodies = new UITrackpad((v) -> this.form.physMaxBodies.set(v.intValue()));
        this.physMaxBodies.limit(0, 200_000, true).increment(1000);
        this.physGravity = new UITrackpad((v) -> this.form.physGravity.set(v.floatValue()));
        this.physGravity.values(0.5F);
        this.physFriction = new UITrackpad((v) -> this.form.physFriction.set(v.floatValue()));
        this.physFriction.limit(0F, 2F).values(0.05F);
        this.physBounciness = new UITrackpad((v) -> this.form.physBounciness.set(v.floatValue()));
        this.physBounciness.limit(0F, 1F).values(0.05F);
        this.physGround = new UIToggle(IKey.constant("Ground plane"), (b) -> this.form.physGround.set(b.getValue()));
        this.physWorld = new UIToggle(IKey.constant("World collision"), (b) -> this.form.physWorld.set(b.getValue()));
        this.physWorldMargin = new UITrackpad((v) -> this.form.physWorldMargin.set(v.floatValue()));
        this.physWorldMargin.limit(0F, 64F, true).increment(1);
        /* World blocks aren't hashed (too expensive), so terrain edits need a manual re-simulation.
         * Also wipes the PERSISTED bakes — they'd otherwise resurrect the stale sim after a restart. */
        this.physRebake = new UIButton(IKey.constant("Rebake"), (b) ->
        {
            DestructionPhysics.rebakeNonce++;
            DestructionPhysics.clearPersisted();
        });
        this.physExplosionEnabled = new UIToggle(IKey.constant("Explosion"), (b) -> this.form.physExplosionEnabled.set(b.getValue()));
        this.physExplosionStrength = new UITrackpad((v) -> this.form.physExplosionStrength.set(v.floatValue()));
        this.physExplosionStrength.limit(0F, Float.POSITIVE_INFINITY).values(0.5F);
        this.physExplosionRadius = new UITrackpad((v) -> this.form.physExplosionRadius.set(v.floatValue()));
        this.physExplosionRadius.limit(1F, Float.POSITIVE_INFINITY).values(0.5F);
        this.physExplosionCone = new UITrackpad((v) -> this.form.physExplosionCone.set(v.floatValue()));
        this.physExplosionCone.limit(0F, 1F).values(0.01F);
        this.physWave = new UIToggle(IKey.constant("Release wave"), (b) -> this.form.physWave.set(b.getValue()));
        this.physWaveTime = new UITrackpad((v) -> this.form.physWaveTime.set(v.floatValue()));
        this.physWaveTime.limit(0F, Float.POSITIVE_INFINITY).values(0.1F);
        /* Second widget over the SAME form value — the point-mode section owns the other instance. */
        this.physInvertOrder = new UIToggle(IKey.constant("Far blocks first"), (b) -> this.form.invertOrder.set(b.getValue()));
        this.physSupport = new UIToggle(IKey.constant("Support integrity"), (b) -> this.form.physSupport.set(b.getValue()));
        this.physClusterSize = new UITrackpad((v) -> this.form.physClusterSize.set(v.intValue()));
        this.physClusterSize.limit(1, 8, true).increment(1);
        this.physClusterStrength = new UITrackpad((v) -> this.form.physClusterStrength.set(v.floatValue()));
        this.physClusterStrength.limit(0F, Float.POSITIVE_INFINITY).values(10F);
        this.fractureStyle = new UIButton(IKey.constant("Style: Voronoi (Jagged)"), (b) ->
        {
            b.getContext().replaceContextMenu((menu) ->
            {
                for (int s = 0; s <= DestructionFractureMesh.STYLE_PARTICLES; s++)
                {
                    int styleIndex = s;

                    menu.action(VfxIcons.DESTRUCTION, IKey.constant(DestructionFractureMesh.styleLabel(styleIndex)), () ->
                    {
                        this.form.fractureStyle.set(styleIndex);
                        this.bbsvfx$updateFractureStyleLabel();
                    });
                }
            });
        });
        this.physShatter = new UITrackpad((v) -> this.form.physShatter.set(v.floatValue()));
        this.physShatter.limit(0F, 1F).values(0.05F);
        this.physShatterStrength = new UITrackpad((v) -> this.form.physShatterStrength.set(v.floatValue()));
        this.physShatterStrength.limit(0F, Float.POSITIVE_INFINITY).values(10F);
        this.shatterJitter = new UITrackpad((v) -> this.form.shatterJitter.set(v.floatValue()));
        this.shatterJitter.limit(0F, 1F).values(0.05F);
        this.shatterFade = new UIToggle(IKey.constant("Fade out pieces"), (b) -> this.form.shatterFade.set(b.getValue()));
        this.shatterParticles = new UIToggle(IKey.constant("Dust burst"), (b) -> this.form.shatterParticles.set(b.getValue()));
        this.shatterParticleCount = new UITrackpad((v) -> this.form.shatterParticleCount.set(v.intValue()));
        this.shatterParticleCount.limit(1, 32, true).increment(1);
        this.dirYaw = new UITrackpad((v) -> this.form.dirYaw.set(v.floatValue()));
        this.dirPitch = new UITrackpad((v) -> this.form.dirPitch.set(v.floatValue()));
        this.dirStrength = new UITrackpad((v) -> this.form.dirStrength.set(v.floatValue()));
        this.dirStrength.limit(0F, Float.POSITIVE_INFINITY).values(0.1F);
        this.radialStrength = new UITrackpad((v) -> this.form.radialStrength.set(v.floatValue()));
        this.radialStrength.limit(0F, Float.POSITIVE_INFINITY).values(0.1F);
        this.randomAmount = new UITrackpad((v) -> this.form.randomAmount.set(v.floatValue()));
        this.randomAmount.limit(0F, Float.POSITIVE_INFINITY).values(0.1F);
        this.seed = new UITrackpad((v) -> this.form.seed.set(v.intValue()));
        this.seed.limit(0, Integer.MAX_VALUE, true).increment(1);
        this.rotationAmount = new UITrackpad((v) -> this.form.rotationAmount.set(v.floatValue()));
        this.rotationAmount.limit(0F, Float.POSITIVE_INFINITY).values(0.1F);

        this.pointStrength = new UITrackpad((v) -> this.form.pointStrength.set(v.floatValue()));
        this.pointStrength.limit(0F, Float.POSITIVE_INFINITY).values(0.1F);
        this.stagger = new UITrackpad((v) -> this.form.stagger.set(v.floatValue()));
        this.stagger.limit(0F, 1F).values(0.01F);
        this.pointAway = new UIToggle(IKey.constant("Away from point"), (b) -> this.form.pointAway.set(b.getValue()));
        this.invertOrder = new UIToggle(IKey.constant("Far blocks first"), (b) -> this.form.invertOrder.set(b.getValue()));

        this.fillSize = new UITrackpad((v) -> {});
        this.fillSize.limit(1, 64, true).increment(1);
        this.fillSize.setValue(20);
        this.fillTest = new UIButton(IKey.constant("Fill test cube"), (b) ->
        {
            this.form.fillTestStructure((int) this.fillSize.getValue());
            this.bbsvfx$updateCount();
        });
        this.clear = new UIButton(IKey.constant("Clear"), (b) ->
        {
            this.form.blocks.clearBlocks();
            this.bbsvfx$updateCount();
        });
        this.count = UI.label(IKey.constant(""));
        this.physStatus = UI.label(IKey.constant(""));
        this.affectPhysics = VfxUI.tip(new UIToggle(IKey.constant("Affect BBS Physics"), (b) -> this.form.affectPhysics.set(b.getValue())),
            "Push nearby rigid bodies, ragdolls, cloth, and destructible forms");
        this.physicsForceScale = VfxUI.tip(new UITrackpad((v) -> this.form.physicsForceScale.set(v.floatValue())),
            "Multiplier for force applied to BBS Physics rigs");
        this.physicsForceScale.limit(0F, 10F).values(0.1F);
        this.debrisCollidePhysics = VfxUI.tip(new UIToggle(IKey.constant("Debris collides physics"), (b) -> this.form.debrisCollidePhysics.set(b.getValue())),
            "Spawn capped kinematic rubble colliders in ProjectScene");
        this.debrisPhysicsCap = VfxUI.tip(new UITrackpad((v) -> this.form.debrisPhysicsCap.set(v.intValue())),
            "Max kinematic debris colliders (8..128)");
        this.debrisPhysicsCap.limit(8, 128, true).increment(8);

        this.initSections();
        this.bbsvfx$rebuildOptions();
    }


    private void initSections()
    {
        UIButton presetBtn = VfxUI.tip(new UIButton(IKey.constant("Preset..."), (b) ->
        {
            b.getContext().replaceContextMenu((menu) ->
            {
                for (DestructionBoxForm.Preset preset : DestructionBoxForm.Preset.values())
                {
                    menu.action(preset == DestructionBoxForm.Preset.CINEMATIC_BLAST ? VfxIcons.EXPLOSION : VfxIcons.DESTRUCTION, IKey.constant(preset.label), () ->
                    {
                        this.form.applyPreset(preset);
                        this.startEdit(this.form);
                    });
                }
            });
        }), "Apply a ready-made destruction preset");

        this.destructionSection = VfxUI.section("Destruction Essentials", true,
            presetBtn,
            VfxUI.tip(this.destruction, "Scrub progress (0 = intact, 1 = settled)"),
            VfxUI.tip(this.pointMode, "Parametric pull/push from point"),
            VfxUI.tip(this.physicsMode, "Rigid-body Jolt physics bake"),
            VfxUI.tip(this.physRebake, "Clear cache and re-simulate physics"),
            VfxUI.tip(this.physStatus, "Physics bake status (scrub Destruction to play)"),
            this.affectPhysics,
            UI.label(IKey.constant("Force scale")), this.physicsForceScale,
            this.debrisCollidePhysics,
            UI.label(IKey.constant("Debris collider cap")), this.debrisPhysicsCap);
        this.physicsSection = VfxUI.section("Physics Tuning", false,
            UI.label(IKey.constant("Max duration (s)")), VfxUI.tip(this.physDuration, "Maximum simulated seconds"),
            UI.label(IKey.constant("Max bodies (0 = all, rest fly ballistic)")), VfxUI.tip(this.physMaxBodies, "Tier-A rigid body cap"),
            UI.label(IKey.constant("Gravity")), VfxUI.tip(this.physGravity, "Gravity acceleration (negative floats)"),
            UI.row(
                VfxUI.tip(this.physFriction, "Surface friction (0..2)"),
                VfxUI.tip(this.physBounciness, "Restitution bounce (0..1)")),
            VfxUI.tip(this.physGround, "Collide with infinite flat plane at base"),
            VfxUI.tip(this.physWorld, "Collide with real world terrain"),
            UI.label(IKey.constant("World margin (0 = auto)")), VfxUI.tip(this.physWorldMargin, "Extra collider scan radius"));
        this.explosionSection = VfxUI.section("Explosion", false,
            VfxUI.tip(this.physExplosionEnabled, "Enable radial blast impulse (off = gravity crumble)"),
            ((UIDestructionBoxForm) this.editor).explosionGizmo(),
            UI.label(IKey.constant("Strength")), VfxUI.tip(this.physExplosionStrength, "Radial blast impulse"),
            UI.row(
                VfxUI.tip(this.physExplosionRadius, "Blast falloff radius"),
                VfxUI.tip(this.physExplosionCone, "0 = sphere, 1 = directed cone")),
            UI.label(IKey.constant("Radius / Cone (0 = sphere, 1 = directed)")));
        this.waveSection = VfxUI.section("Staged collapse", false,
            VfxUI.tip(this.physWave, "Release blocks sequentially in a wave"),
            UI.label(IKey.constant("Wave time (s)")), VfxUI.tip(this.physWaveTime, "Total wave release span"),
            VfxUI.tip(this.physInvertOrder, "Release farthest blocks first"),
            VfxUI.tip(this.physSupport, "Drop unsupported overhangs automatically"));
        this.fractureSection = VfxUI.section("Fracture", false,
            UI.label(IKey.constant("Fracture style")), VfxUI.tip(this.fractureStyle, "Sub-block geometry: Octant, Voronoi shards, Voxel rubble, or 3D Pebble Particles"),
            UI.label(IKey.constant("Cluster size (1 = off)")), VfxUI.tip(this.physClusterSize, "Glue neighboring blocks into chunks"),
            UI.label(IKey.constant("Cluster strength (0 = unbreakable)")), VfxUI.tip(this.physClusterStrength, "Break force for clusters"),
            UI.label(IKey.constant("Sub-block shatter (0..1 of radius)")), VfxUI.tip(this.physShatter, "Fraction of blast radius to fracture into sub-block pieces"),
            UI.label(IKey.constant("Shatter strength")), VfxUI.tip(this.physShatterStrength, "Sub-block glue break force (0 = free immediately)"),
            UI.label(IKey.constant("Fracture jitter")), VfxUI.tip(this.shatterJitter, "Optional scale jitter for non-particle shards"),
            VfxUI.tip(this.shatterFade, "Shrink/fade pieces near destruction = 1 (off = stay on floor)"),
            VfxUI.tip(this.shatterParticles, "Spawn extra vanilla block-crack dust particles on release"),
            UI.label(IKey.constant("Dust count")), VfxUI.tip(this.shatterParticleCount, "Extra dust particles spawned per released piece"));
        this.directionSection = VfxUI.section("Direction / radial", false,
            UI.label(IKey.constant("Direction yaw / pitch")),
            UI.row(
                VfxUI.tip(this.dirYaw, "Horizontal blast direction (degrees)"),
                VfxUI.tip(this.dirPitch, "Vertical blast direction (degrees)")),
            UI.label(IKey.constant("Direction strength")),
            VfxUI.tip(this.dirStrength, "Linear launch speed along yaw/pitch"),
            UI.label(IKey.constant("Radial strength")),
            VfxUI.tip(this.radialStrength, "Outward burst speed from box center"));
        this.pointSection = VfxUI.section("Point", false, ((UIDestructionBoxForm) this.editor).pointGizmo(),
            this.pointStrength, this.stagger, this.pointAway, this.invertOrder);
        this.randomSection = VfxUI.section("Random", false, UI.row(this.randomAmount, this.seed));
        this.rotationSection = VfxUI.section("Rotation", false, this.rotationAmount);
        this.blocksSection = VfxUI.section("Blocks (debug)", false, this.count,
            UI.label(IKey.constant("Cube size")), this.fillSize, this.fillTest, this.clear);
    }

    /** (Re)build the option list for the current mode — the inactive modes' sections are left out entirely. */
    public void bbsvfx$rebuildOptions()
    {
        boolean point = this.form != null && this.form.pointMode.get();
        boolean physics = this.form != null && this.form.physicsMode.get();

        this.options.removeAll();
        this.options.add(this.destructionSection);

        if (physics)
        {
            /* Direction/Radial/Random become initial velocities, Rotation the initial tumble speed. */
            this.options.add(this.physicsSection);
            this.options.add(this.explosionSection);
            this.options.add(this.waveSection);
            this.options.add(this.fractureSection);
            this.options.add(this.directionSection);
        }
        else
        {
            this.options.add(point ? this.pointSection : this.directionSection);
        }

        /* Shared by all modes. */
        this.options.add(this.randomSection);
        this.options.add(this.rotationSection);
        this.options.add(this.blocksSection);
        this.options.resize();
    }

    /** The two mode toggles are mutually exclusive; mirror the form state back into both widgets. */
    private void bbsvfx$syncModeToggles()
    {
        this.pointMode.setValue(this.form.pointMode.get());
        this.physicsMode.setValue(this.form.physicsMode.get());
    }

    private void bbsvfx$updateCount()
    {
        this.count.label = IKey.constant(this.form.blocks.getList().size() + " blocks");
    }


    private void bbsvfx$updateFractureStyleLabel()
    {
        if (this.form != null)
        {
            this.fractureStyle.label = IKey.constant(DestructionFractureMesh.styleLabel(this.form.fractureStyle.get()));
        }
    }

    /**
     * Live physics status line at the top of the Physics section — the tester feedback was that a failed
     * Jolt init / a pending bake looked like "the settings do nothing", with the only trace in the log.
     */
    @Override
    public void render(mchorse.bbs_mod.ui.framework.UIContext context)
    {
        this.bbsvfx$updatePhysStatus();

        super.render(context);
    }

    private void bbsvfx$updatePhysStatus()
    {
        if (this.form == null || !this.form.physicsMode.get())
        {
            return;
        }

        String line = "";
        int status = mchorse.bbs_mod.forms.FormUtilsClient.getRenderer(this.form) instanceof DestructionBoxFormRenderer renderer
            ? renderer.physStatus
            : DestructionBoxFormRenderer.PHYS_STATUS_NONE;

        if (DestructionPhysics.failed() || status == DestructionBoxFormRenderer.PHYS_STATUS_UNAVAILABLE)
        {
            line = "Jolt failed to load - physics disabled: " + bbsvfx$shortError();
        }
        else if (DestructionPhysics.lastError != null)
        {
            line = "Simulation failed: " + bbsvfx$shortError();
        }
        else if (status == DestructionBoxFormRenderer.PHYS_STATUS_BAKING
            || status == DestructionBoxFormRenderer.PHYS_STATUS_BAKING_PREVIOUS)
        {
            line = "Simulating...";
        }
        else if (status == DestructionBoxFormRenderer.PHYS_STATUS_READY
            && mchorse.bbs_mod.forms.FormUtilsClient.getRenderer(this.form) instanceof DestructionBoxFormRenderer renderer)
        {
            line = "Baked: " + renderer.physStatusUnits + " bodies ("
                + String.format("%.1f", renderer.physStatusDuration) + "s)";
        }

        this.physStatus.label = IKey.constant(line);
    }

    private static String bbsvfx$shortError()
    {
        String error = DestructionPhysics.lastError;

        if (error == null)
        {
            return "see log";
        }

        return error.length() > 90 ? error.substring(0, 90) + "..." : error;
    }

    /**
     * React to a mode switch: rebuild the list. The point (attractor / explosion epicenter) used to
     * narrow the gizmo to translate-only, but BBS 2.6 dropped display modes from the gizmo — it always
     * carries every element, and a genuine restriction travels as a Gizmo.HandleMask with the capture
     * call, which the form editor viewport makes unmasked.
     */
    public void bbsvfx$updateModeVisibility()
    {
        this.bbsvfx$rebuildOptions();
    }

    @Override
    public void finishEdit()
    {
        super.finishEdit();

        /* BBS 2.6 dropped gizmo display modes: the gizmo always carries every element, and a real
         * restriction is a Gizmo.HandleMask handed to the capture call. Nothing to restore here. */
    }

    @Override
    public void startEdit(DestructionBoxForm form)
    {
        super.startEdit(form);

        this.destruction.setValue(form.destruction.get());
        this.pointMode.setValue(form.pointMode.get());
        this.physicsMode.setValue(form.physicsMode.get());
        this.physDuration.setValue(form.physDuration.get());
        this.physMaxBodies.setValue(form.physMaxBodies.get());
        this.physGravity.setValue(form.physGravity.get());
        this.physFriction.setValue(form.physFriction.get());
        this.physBounciness.setValue(form.physBounciness.get());
        this.physGround.setValue(form.physGround.get());
        this.physWorld.setValue(form.physWorld.get());
        this.physWorldMargin.setValue(form.physWorldMargin.get());
        this.physExplosionEnabled.setValue(form.physExplosionEnabled.get());
        this.physExplosionStrength.setValue(form.physExplosionStrength.get());
        this.physExplosionRadius.setValue(form.physExplosionRadius.get());
        this.physExplosionCone.setValue(form.physExplosionCone.get());
        this.physWave.setValue(form.physWave.get());
        this.physWaveTime.setValue(form.physWaveTime.get());
        this.physInvertOrder.setValue(form.invertOrder.get());
        this.physSupport.setValue(form.physSupport.get());
        this.physClusterSize.setValue(form.physClusterSize.get());
        this.physClusterStrength.setValue(form.physClusterStrength.get());
        this.physShatter.setValue(form.physShatter.get());
        this.physShatterStrength.setValue(form.physShatterStrength.get());
        this.shatterJitter.setValue(form.shatterJitter.get());
        this.shatterFade.setValue(form.shatterFade.get());
        this.shatterParticles.setValue(form.shatterParticles.get());
        this.shatterParticleCount.setValue(form.shatterParticleCount.get());
        this.bbsvfx$updateFractureStyleLabel();
        this.dirYaw.setValue(form.dirYaw.get());
        this.dirPitch.setValue(form.dirPitch.get());
        this.dirStrength.setValue(form.dirStrength.get());
        this.radialStrength.setValue(form.radialStrength.get());
        this.randomAmount.setValue(form.randomAmount.get());
        this.seed.setValue(form.seed.get());
        this.rotationAmount.setValue(form.rotationAmount.get());
        this.pointStrength.setValue(form.pointStrength.get());
        this.stagger.setValue(form.stagger.get());
        this.pointAway.setValue(form.pointAway.get());
        this.invertOrder.setValue(form.invertOrder.get());
        this.affectPhysics.setValue(form.affectPhysics.get());
        this.physicsForceScale.setValue(form.physicsForceScale.get());
        this.debrisCollidePhysics.setValue(form.debrisCollidePhysics.get());
        this.debrisPhysicsCap.setValue(form.debrisPhysicsCap.get());

        ((UIDestructionBoxForm) this.editor).syncPointWidget();

        this.bbsvfx$updateModeVisibility();
        this.bbsvfx$updateCount();
    }
}
