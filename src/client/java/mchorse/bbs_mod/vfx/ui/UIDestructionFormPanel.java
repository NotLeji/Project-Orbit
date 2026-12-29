package mchorse.bbs_mod.vfx.ui;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIFormPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.vfx.destruction.FormDestructionBake;
import mchorse.bbs_mod.vfx.destruction.FormDestructionRenderer;
import mchorse.bbs_mod.vfx.forms.FormDestructionProperties;

/**
 * Per-form VFX destruction tab attached to all geometry BBS forms.
 */
public class UIDestructionFormPanel extends UIFormPanel<Form>
{
    private final UIToggle enabled;
    private final UIButton presetBtn;
    private final UITrackpad destruction;
    private final UIToggle includeBodyParts;
    private final UIButton recaptureBtn;
    private final UIToggle pointMode;
    private final UIToggle physicsMode;
    private final UIButton rebakeBtn;
    private final UILabel statusLabel;

    private final UIButton styleBtn;
    private final UITrackpad pieceCount;
    private final UITrackpad jitter;
    private final UIToggle customInner;
    private final UIColor innerColor;
    private final UIToggle fadeOut;
    private final UIToggle dustBurst;
    private final UITrackpad dustCount;

    private final UITrackpad physDuration;
    private final UITrackpad physGravity;
    private final UITrackpad physFriction;
    private final UITrackpad physBounciness;
    private final UIToggle physGround;
    private final UIToggle physWorld;
    private final UITrackpad physWorldMargin;
    private final UITrackpad physMaxBodies;

    private final UIToggle explosionEnabled;
    private final UITrackpad explosionStrength;
    private final UITrackpad explosionRadius;
    private final UITrackpad explosionCone;

    private final UIToggle waveEnabled;
    private final UITrackpad waveTime;
    private final UIToggle supportIntegrity;
    private final UIToggle invertOrder;
    private final UITrackpad clusterSize;
    private final UITrackpad clusterStrength;

    private final UITrackpad dirYaw;
    private final UITrackpad dirPitch;
    private final UITrackpad dirStrength;
    private final UITrackpad radialStrength;
    private final UITrackpad randomAmount;
    private final UITrackpad seed;
    private final UITrackpad rotationAmount;

    private final UITrackpad pointStrength;
    private final UITrackpad stagger;
    private final UIToggle pointAway;

    private UISection essentialsSection;
    private UISection fractureSection;
    private UISection physicsSection;
    private UISection explosionSection;
    private UISection waveSection;
    private UISection directionSection;
    private UISection pointSection;
    private UISection randomSection;

    private boolean syncing;


    public UIDestructionFormPanel(UIForm editor)
    {
        super(editor);

        this.enabled = new UIToggle(IKey.constant("Enable destruction"), (b) ->
        {
            if (!this.syncing && this.form != null)
            {
                this.form.vfxDestruction().enabled.set(b.getValue());
            }
        });
        this.presetBtn = new UIButton(IKey.constant("Preset..."), (b) -> this.openPresetMenu());
        this.destruction = new UITrackpad((v) ->
        {
            if (!this.syncing && this.form != null)
            {
                this.form.vfxDestruction().destruction.set(v.floatValue());
            }
        });
        this.destruction.limit(0F, 1F).values(0.01F);
        this.includeBodyParts = new UIToggle(IKey.constant("Include body parts"), (b) ->
        {
            if (!this.syncing && this.form != null)
            {
                this.form.vfxDestruction().includeBodyParts.set(b.getValue());
                FormDestructionRenderer.requestRecapture();
            }
        });
        this.recaptureBtn = new UIButton(IKey.constant("Re-capture pose"), (b) -> FormDestructionRenderer.requestRecapture());
        this.pointMode = new UIToggle(IKey.constant("Point wave"), (b) ->
        {
            if (!this.syncing && this.form != null)
            {
                FormDestructionProperties p = this.form.vfxDestruction();

                p.pointMode.set(b.getValue());

                if (b.getValue())
                {
                    p.physicsMode.set(false);
                }

                this.syncModeToggles();
                this.rebuildSections();
            }
        });
        this.physicsMode = new UIToggle(IKey.constant("Physics bake"), (b) ->
        {
            if (!this.syncing && this.form != null)
            {
                FormDestructionProperties p = this.form.vfxDestruction();

                p.physicsMode.set(b.getValue());

                if (b.getValue())
                {
                    p.pointMode.set(false);
                }

                this.syncModeToggles();
                this.rebuildSections();
            }
        });
        this.rebakeBtn = new UIButton(IKey.constant("Rebake"), (b) ->
        {
            FormDestructionBake.clearCache();
            FormDestructionRenderer.requestRecapture();
        });
        this.statusLabel = UI.label(IKey.constant(""));

        this.styleBtn = new UIButton(IKey.constant("Style: Voronoi (Jagged)"), (b) -> this.openStyleMenu());
        this.pieceCount = new UITrackpad((v) ->
        {
            if (!this.syncing && this.form != null)
            {
                this.form.vfxDestruction().pieceCount.set(v.intValue());
            }
        });
        this.pieceCount.limit(FormDestructionProperties.MIN_PIECES, FormDestructionProperties.MAX_PARTICLE_PIECES, true).increment(4);
        this.jitter = new UITrackpad((v) ->
        {
            if (!this.syncing && this.form != null)
            {
                this.form.vfxDestruction().shatterJitter.set(v.floatValue());
            }
        });
        this.jitter.limit(0F, 1F).values(0.05F);
        this.customInner = new UIToggle(IKey.constant("Custom inner color"), (b) ->
        {
            if (!this.syncing && this.form != null)
            {
                this.form.vfxDestruction().customInnerColor.set(b.getValue());
            }
        });
        this.innerColor = new UIColor((c) ->
        {
            if (!this.syncing && this.form != null)
            {
                this.form.vfxDestruction().innerColor.set(Color.rgb(c));
            }
        });
        this.fadeOut = new UIToggle(IKey.constant("Fade out pieces"), (b) ->
        {
            if (!this.syncing && this.form != null)
            {
                this.form.vfxDestruction().shatterFade.set(b.getValue());
            }
        });
        this.dustBurst = new UIToggle(IKey.constant("Dust burst"), (b) ->
        {
            if (!this.syncing && this.form != null)
            {
                this.form.vfxDestruction().shatterParticles.set(b.getValue());
            }
        });
        this.dustCount = new UITrackpad((v) ->
        {
            if (!this.syncing && this.form != null)
            {
                this.form.vfxDestruction().shatterParticleCount.set(v.intValue());
            }
        });
        this.dustCount.limit(1, 32, true).increment(1);

        this.physDuration = new UITrackpad((v) -> this.setFloat((p) -> p.physDuration.set(v.floatValue())));
        this.physDuration.limit(0.5F, 60F).values(0.2F);
        this.physGravity = new UITrackpad((v) -> this.setFloat((p) -> p.physGravity.set(v.floatValue())));
        this.physGravity.values(0.5F);
        this.physFriction = new UITrackpad((v) -> this.setFloat((p) -> p.physFriction.set(v.floatValue())));
        this.physFriction.limit(0F, 2F).values(0.05F);
        this.physBounciness = new UITrackpad((v) -> this.setFloat((p) -> p.physBounciness.set(v.floatValue())));
        this.physBounciness.limit(0F, 1F).values(0.05F);
        this.physGround = new UIToggle(IKey.constant("Ground plane"), (b) -> this.setFloat((p) -> p.physGround.set(b.getValue())));
        this.physWorld = new UIToggle(IKey.constant("World collision"), (b) -> this.setFloat((p) -> p.physWorld.set(b.getValue())));
        this.physWorldMargin = new UITrackpad((v) -> this.setFloat((p) -> p.physWorldMargin.set(v.floatValue())));
        this.physWorldMargin.limit(0F, 64F, true).increment(1);
        this.physMaxBodies = new UITrackpad((v) -> this.setFloat((p) -> p.physMaxBodies.set(v.intValue())));
        this.physMaxBodies.limit(0, FormDestructionProperties.MAX_BAKE_BODIES, true).increment(16);

        this.explosionEnabled = new UIToggle(IKey.constant("Explosion"), (b) -> this.setFloat((p) -> p.physExplosionEnabled.set(b.getValue())));
        this.explosionStrength = new UITrackpad((v) -> this.setFloat((p) -> p.physExplosionStrength.set(v.floatValue())));
        this.explosionStrength.limit(0F, Float.POSITIVE_INFINITY).values(0.5F);
        this.explosionRadius = new UITrackpad((v) -> this.setFloat((p) -> p.physExplosionRadius.set(v.floatValue())));
        this.explosionRadius.limit(1F, Float.POSITIVE_INFINITY).values(0.5F);
        this.explosionCone = new UITrackpad((v) -> this.setFloat((p) -> p.physExplosionCone.set(v.floatValue())));
        this.explosionCone.limit(0F, 1F).values(0.05F);

        this.waveEnabled = new UIToggle(IKey.constant("Release wave"), (b) -> this.setFloat((p) -> p.physWave.set(b.getValue())));
        this.waveTime = new UITrackpad((v) -> this.setFloat((p) -> p.physWaveTime.set(v.floatValue())));
        this.waveTime.limit(0F, Float.POSITIVE_INFINITY).values(0.1F);
        this.supportIntegrity = new UIToggle(IKey.constant("Support integrity"), (b) -> this.setFloat((p) -> p.physSupport.set(b.getValue())));
        this.invertOrder = new UIToggle(IKey.constant("Invert order"), (b) -> this.setFloat((p) -> p.invertOrder.set(b.getValue())));
        this.clusterSize = new UITrackpad((v) -> this.setFloat((p) -> p.physClusterSize.set(v.intValue())));
        this.clusterSize.limit(1, 8, true).increment(1);
        this.clusterStrength = new UITrackpad((v) -> this.setFloat((p) -> p.physClusterStrength.set(v.floatValue())));
        this.clusterStrength.limit(0F, Float.POSITIVE_INFINITY).values(10F);

        this.dirYaw = new UITrackpad((v) -> this.setFloat((p) -> p.dirYaw.set(v.floatValue())));
        this.dirPitch = new UITrackpad((v) -> this.setFloat((p) -> p.dirPitch.set(v.floatValue())));
        this.dirStrength = new UITrackpad((v) -> this.setFloat((p) -> p.dirStrength.set(v.floatValue())));
        this.dirStrength.limit(0F, Float.POSITIVE_INFINITY).values(0.1F);
        this.radialStrength = new UITrackpad((v) -> this.setFloat((p) -> p.radialStrength.set(v.floatValue())));
        this.radialStrength.limit(0F, Float.POSITIVE_INFINITY).values(0.1F);
        this.randomAmount = new UITrackpad((v) -> this.setFloat((p) -> p.randomAmount.set(v.floatValue())));
        this.randomAmount.limit(0F, Float.POSITIVE_INFINITY).values(0.1F);
        this.seed = new UITrackpad((v) -> this.setFloat((p) -> p.seed.set(v.intValue())));
        this.seed.limit(0, Integer.MAX_VALUE, true).increment(1);
        this.rotationAmount = new UITrackpad((v) -> this.setFloat((p) -> p.rotationAmount.set(v.floatValue())));
        this.rotationAmount.limit(0F, Float.POSITIVE_INFINITY).values(0.1F);

        this.pointStrength = new UITrackpad((v) -> this.setFloat((p) -> p.pointStrength.set(v.floatValue())));
        this.pointStrength.limit(0F, Float.POSITIVE_INFINITY).values(0.1F);
        this.stagger = new UITrackpad((v) -> this.setFloat((p) -> p.stagger.set(v.floatValue())));
        this.stagger.limit(0F, 1F).values(0.05F);
        this.pointAway = new UIToggle(IKey.constant("Away from point"), (b) -> this.setFloat((p) -> p.pointAway.set(b.getValue())));

        this.initSections();
    }


    private void initSections()
    {
        this.essentialsSection = VfxUI.section("Destruction Essentials", true,
            this.enabled,
            VfxUI.tip(this.presetBtn, "Apply a ready-made form destruction preset"),
            UI.label(IKey.constant("Destruction (0..1)")), this.destruction,
            this.includeBodyParts,
            this.recaptureBtn,
            UI.row(this.pointMode, this.physicsMode),
            this.rebakeBtn,
            this.statusLabel);

        this.fractureSection = VfxUI.section("Fracture Geometry", true,
            this.styleBtn,
            UI.label(IKey.constant("Piece count")), this.pieceCount,
            UI.label(IKey.constant("Shard jitter")), this.jitter,
            this.customInner,
            this.innerColor,
            this.fadeOut,
            UI.row(this.dustBurst, this.dustCount));

        this.physicsSection = VfxUI.section("Physics Tuning", false,
            UI.label(IKey.constant("Duration (s)")), this.physDuration,
            UI.label(IKey.constant("Gravity")), this.physGravity,
            UI.row(this.physFriction, this.physBounciness),
            this.physGround,
            this.physWorld,
            UI.label(IKey.constant("World margin")), this.physWorldMargin,
            UI.label(IKey.constant("Max bodies (<= 512)")), this.physMaxBodies);

        this.explosionSection = VfxUI.section("Explosion", false,
            this.explosionEnabled,
            UI.label(IKey.constant("Strength")), this.explosionStrength,
            UI.label(IKey.constant("Radius")), this.explosionRadius,
            UI.label(IKey.constant("Cone")), this.explosionCone);

        this.waveSection = VfxUI.section("Wave & Support", false,
            this.waveEnabled,
            UI.label(IKey.constant("Wave time (s)")), this.waveTime,
            this.supportIntegrity,
            this.invertOrder,
            UI.label(IKey.constant("Cluster size")), this.clusterSize,
            UI.label(IKey.constant("Cluster strength")), this.clusterStrength);

        this.directionSection = VfxUI.section("Direction & Radial", false,
            UI.row(this.dirYaw, this.dirPitch),
            UI.label(IKey.constant("Direction strength")), this.dirStrength,
            UI.label(IKey.constant("Radial strength")), this.radialStrength);

        this.pointSection = VfxUI.section("Point Wave", true,
            UI.label(IKey.constant("Point strength")), this.pointStrength,
            UI.label(IKey.constant("Stagger")), this.stagger,
            this.pointAway,
            this.invertOrder);

        this.randomSection = VfxUI.section("Random & Tumble", false,
            UI.label(IKey.constant("Random amount")), this.randomAmount,
            UI.label(IKey.constant("Seed")), this.seed,
            UI.label(IKey.constant("Rotation / tumble")), this.rotationAmount);
    }


    private void openPresetMenu()
    {
        if (this.form == null)
        {
            return;
        }

        this.getContext().replaceContextMenu((menu) ->
        {
            for (FormDestructionProperties.Preset preset : FormDestructionProperties.Preset.values())
            {
                menu.action(VfxIcons.DESTRUCTION, IKey.constant(preset.label), () ->
                {
                    this.form.vfxDestruction().applyPreset(preset);
                    FormDestructionRenderer.requestRecapture();
                    this.startEdit(this.form);
                });
            }
        });
    }


    private void openStyleMenu()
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

                menu.action(VfxIcons.DESTRUCTION, IKey.constant(FormDestructionProperties.styleLabel(styleIndex)), () ->
                {
                    this.form.vfxDestruction().fractureStyle.set(styleIndex);
                    this.updateStyleLabel();
                });
            }
        });
    }


    private void updateStyleLabel()
    {
        if (this.form != null)
        {
            this.styleBtn.label = IKey.constant("Style: " + FormDestructionProperties.styleLabel(this.form.vfxDestruction().fractureStyle.get()));
        }
    }


    private void syncModeToggles()
    {
        if (this.form == null)
        {
            return;
        }

        FormDestructionProperties p = this.form.vfxDestruction();

        this.pointMode.setValue(p.pointMode.get());
        this.physicsMode.setValue(p.physicsMode.get());
    }


    private void rebuildSections()
    {
        this.options.removeAll();
        this.options.add(this.essentialsSection, this.fractureSection);

        if (this.form != null)
        {
            FormDestructionProperties p = this.form.vfxDestruction();

            if (p.physicsMode.get())
            {
                this.options.add(this.physicsSection, this.explosionSection, this.waveSection, this.directionSection, this.randomSection);
            }
            else if (p.pointMode.get())
            {
                this.options.add(this.pointSection, this.randomSection);
            }
            else
            {
                this.options.add(this.directionSection, this.randomSection);
            }
        }

        this.options.resize();
    }


    private void setFloat(java.util.function.Consumer<FormDestructionProperties> edit)
    {
        if (!this.syncing && this.form != null)
        {
            edit.accept(this.form.vfxDestruction());
        }
    }


    @Override
    public void startEdit(Form form)
    {
        super.startEdit(form);
        this.syncing = true;

        FormDestructionProperties p = form.vfxDestruction();

        this.enabled.setValue(p.enabled.get());
        this.destruction.setValue(p.destruction.get());
        this.includeBodyParts.setValue(p.includeBodyParts.get());
        this.pointMode.setValue(p.pointMode.get());
        this.physicsMode.setValue(p.physicsMode.get());
        this.pieceCount.setValue(p.pieceCount.get());
        this.jitter.setValue(p.shatterJitter.get());
        this.customInner.setValue(p.customInnerColor.get());
        this.innerColor.setColor(p.innerColor.get().getARGBColor());
        this.fadeOut.setValue(p.shatterFade.get());
        this.dustBurst.setValue(p.shatterParticles.get());
        this.dustCount.setValue(p.shatterParticleCount.get());
        this.physDuration.setValue(p.physDuration.get());
        this.physGravity.setValue(p.physGravity.get());
        this.physFriction.setValue(p.physFriction.get());
        this.physBounciness.setValue(p.physBounciness.get());
        this.physGround.setValue(p.physGround.get());
        this.physWorld.setValue(p.physWorld.get());
        this.physWorldMargin.setValue(p.physWorldMargin.get());
        this.physMaxBodies.setValue(p.physMaxBodies.get());
        this.explosionEnabled.setValue(p.physExplosionEnabled.get());
        this.explosionStrength.setValue(p.physExplosionStrength.get());
        this.explosionRadius.setValue(p.physExplosionRadius.get());
        this.explosionCone.setValue(p.physExplosionCone.get());
        this.waveEnabled.setValue(p.physWave.get());
        this.waveTime.setValue(p.physWaveTime.get());
        this.supportIntegrity.setValue(p.physSupport.get());
        this.invertOrder.setValue(p.invertOrder.get());
        this.clusterSize.setValue(p.physClusterSize.get());
        this.clusterStrength.setValue(p.physClusterStrength.get());
        this.dirYaw.setValue(p.dirYaw.get());
        this.dirPitch.setValue(p.dirPitch.get());
        this.dirStrength.setValue(p.dirStrength.get());
        this.radialStrength.setValue(p.radialStrength.get());
        this.randomAmount.setValue(p.randomAmount.get());
        this.seed.setValue(p.seed.get());
        this.rotationAmount.setValue(p.rotationAmount.get());
        this.pointStrength.setValue(p.pointStrength.get());
        this.stagger.setValue(p.stagger.get());
        this.pointAway.setValue(p.pointAway.get());
        this.updateStyleLabel();

        this.syncing = false;
        this.rebuildSections();
    }


    @Override
    public void render(UIContext context)
    {
        if (this.form != null)
        {
            int status = FormDestructionRenderer.getStatus(this.form);
            String label = switch (status)
            {
                case FormDestructionRenderer.STATUS_BAKING -> "Simulating...";
                case FormDestructionRenderer.STATUS_READY -> "Baked: " + FormDestructionRenderer.getShardCount(this.form) + " shards (" + String.format("%.1f", FormDestructionRenderer.getBakeDuration(this.form)) + "s)";
                case FormDestructionRenderer.STATUS_UNAVAILABLE -> "Physics bake unavailable";
                default -> this.form.vfxDestruction().enabled.get() ? "Ready (scrub Destruction > 0)" : "";
            };

            this.statusLabel.label = IKey.constant(label);
        }

        super.render(context);
    }
}
