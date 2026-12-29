package mchorse.bbs_mod.vfx.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIFormPanel;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.vfx.forms.WindForm;
import mchorse.bbs_mod.vfx.wind.WindFoliage;

/**
 * Editor panel for {@link WindForm}.
 */
public class UIWindFormPanel extends UIFormPanel<WindForm>
{
    public final UIButton scan;
    public final UITrackpad scanRadius;
    public final UITrackpad strength;
    public final UITrackpad windAngle;
    public final UITrackpad streaks;
    public final UITrackpad leaves;
    public final UITrackpad dust;
    public final UIColor color;

    public final UICirculate windType;
    public final UIButton preset;
    public final UITrackpad coreRadius;
    public final UITrackpad funnelFlare;
    public final UITrackpad funnelHeight;
    public final UITrackpad swirl;
    public final UITrackpad updraft;
    public final UITrackpad suction;
    public final UISection vortexSection;

    public final UITrackpad progress;
    public final UITrackpad opacity;
    public final UITrackpad duration;
    public final UIToggle sway;
    public final UITrackpad swayAmount;
    public final UIToggle affectPhysics;
    public final UITrackpad physicsForceScale;
    public final UIButton restore;

    public final UISection windSection;
    public final UISection directionSection;
    public final UISection swaySection;
    public final UISection timelineSection;


    public UIWindFormPanel(UIForm editor)
    {
        super(editor);

        this.scan = new UIButton(IKey.constant("Scan territory"), (b) ->
        {
            this.form.scanned.set(true);
            ((UIWindForm) this.editor).syncPointWidget();
            this.rebuild();
        });

        this.scanRadius = new UITrackpad((v) -> this.form.scanRadius.set(v.floatValue()));
        this.scanRadius.limit(1F, 512F).increment(1);
        this.strength = new UITrackpad((v) -> this.form.strength.set(v.floatValue()));
        this.strength.limit(0F, Float.POSITIVE_INFINITY).values(0.5F);
        this.windAngle = new UITrackpad((v) ->
        {
            if (this.form != null)
            {
                this.form.setAngle(v.floatValue());
                ((UIWindForm) this.editor).syncPointWidget();
            }
        });
        this.windAngle.limit(0F, 360F).values(5F);
        this.streaks = new UITrackpad((v) -> this.form.streaks.set(v.floatValue()));
        this.streaks.limit(0F, 1F).values(0.05F);
        this.leaves = new UITrackpad((v) -> this.form.leaves.set(v.floatValue()));
        this.leaves.limit(0F, 1F).values(0.05F);
        this.dust = new UITrackpad((v) -> this.form.dust.set(v.floatValue()));
        this.dust.limit(0F, 1F).values(0.05F);
        this.color = new UIColor((c) -> this.form.color.set(Color.rgba(c)));

        this.windType = new UICirculate((b) ->
        {
            if (this.form != null)
            {
                this.form.windType.set(b.getValue());
                this.rebuild();
            }
        });
        this.windType.addLabel(IKey.constant("Directional"));
        this.windType.addLabel(IKey.constant("Storm"));
        this.windType.addLabel(IKey.constant("Tornado"));

        this.coreRadius = new UITrackpad((v) -> this.form.coreRadius.set(v.floatValue()));
        this.coreRadius.limit(0.5F, 128F).values(0.5F);
        this.funnelFlare = new UITrackpad((v) -> this.form.funnelFlare.set(v.floatValue()));
        this.funnelFlare.limit(0F, 8F).values(0.1F);
        this.funnelHeight = new UITrackpad((v) -> this.form.funnelHeight.set(v.floatValue()));
        this.funnelHeight.limit(2F, 320F).values(1F);
        this.swirl = new UITrackpad((v) -> this.form.swirl.set(v.floatValue()));
        this.swirl.limit(0F, 120F).values(0.5F);
        this.updraft = new UITrackpad((v) -> this.form.updraft.set(v.floatValue()));
        this.updraft.limit(0F, 60F).values(0.5F);
        this.suction = new UITrackpad((v) -> this.form.suction.set(v.floatValue()));
        this.suction.limit(0F, 60F).values(0.5F);

        this.preset = new UIButton(IKey.constant("Apply preset"), (b) ->
        {
            if (this.form != null)
            {
                this.form.applyPreset(this.form.windType.get());
                this.syncWidgets(this.form);
                this.rebuild();
            }
        });

        this.vortexSection = VfxUI.section("Vortex (funnel)", false,
            UI.label(IKey.constant("Core radius / flare")), UI.row(
                VfxUI.tip(this.coreRadius, "Funnel radius at ground"),
                VfxUI.tip(this.funnelFlare, "How wide the funnel opens toward the top")),
            UI.label(IKey.constant("Funnel height")), VfxUI.tip(this.funnelHeight, "Funnel height in blocks"),
            UI.label(IKey.constant("Swirl / updraft / suction")), UI.row(
                VfxUI.tip(this.swirl, "Leaf swirl speed"),
                VfxUI.tip(this.updraft, "Leaf lift speed"),
                VfxUI.tip(this.suction, "Inward pull toward funnel core")));

        this.progress = VfxUI.tip(new UITrackpad((v) -> this.form.progress.set(v.floatValue())), "Timeline progress (0..1)");
        this.progress.limit(0F, 1F).values(0.01F);
        this.opacity = VfxUI.tip(new UITrackpad((v) -> this.form.opacity.set(v.floatValue())), "Overall wind opacity");
        this.opacity.limit(0F, 1F).values(0.01F);
        this.duration = VfxUI.tip(new UITrackpad((v) -> this.form.duration.set(v.floatValue())), "Loop duration in seconds");
        this.duration.limit(0.1F, 600F).values(0.1F);
        this.affectPhysics = VfxUI.tip(new UIToggle(IKey.constant("Affect BBS Physics"), (b) -> this.form.affectPhysics.set(b.getValue())),
            "Push/swirl/lift nearby BBS Physics rigs");
        this.physicsForceScale = VfxUI.tip(new UITrackpad((v) -> this.form.physicsForceScale.set(v.floatValue())),
            "Force multiplier applied to BBS Physics rigs");
        this.physicsForceScale.limit(0F, 10F).values(0.1F);

        this.sway = VfxUI.tip(new UIToggle(IKey.constant("Sway foliage (film only)"), (b) ->
        {
            if (this.form != null)
            {
                this.form.sway.set(b.getValue());
            }
        }), "Replace nearby trees/plants with swaying proxy geometry");
        this.swayAmount = VfxUI.tip(new UITrackpad((v) -> this.form.swayAmount.set(v.floatValue())), "Maximum foliage bend angle in degrees");
        this.swayAmount.limit(0F, 45F).values(0.5F);

        this.restore = VfxUI.tip(new UIButton(IKey.constant("Restore foliage"), (b) ->
        {
            if (this.form != null)
            {
                this.form.sway.set(false);
                this.sway.setValue(false);
            }

            WindFoliage.restore();
        }), "Restore swapped world foliage blocks back to vanilla");

        this.windSection = VfxUI.section("Wind Essentials", true,
            VfxUI.tip(this.scan, "Scan surrounding trees and plants for wind sway"),
            UI.label(IKey.constant("Scan range (blocks)")), VfxUI.tip(this.scanRadius, "Wind cylinder radius in blocks"),
            UI.label(IKey.constant("Field type")), VfxUI.tip(this.windType, "Switch Directional, Storm, or Tornado"),
            VfxUI.tip(this.preset, "Apply default values for selected field type"),
            UI.label(IKey.constant("Strength")), VfxUI.tip(this.strength, "Wind force multiplier"),
            UI.label(IKey.constant("Wind colour")), VfxUI.tip(this.color, "Volumetric streak tint color"),
            this.restore);

        this.directionSection = VfxUI.section("Direction", false,
            UI.label(IKey.constant("Wind direction angle (0-360)")), VfxUI.tip(this.windAngle, "Horizontal compass angle"),
            ((UIWindForm) this.editor).pointGizmo());

        this.swaySection = VfxUI.section("Streaks & Foliage", false,
            UI.label(IKey.constant("Streaks / leaves / dust")), UI.row(
                VfxUI.tip(this.streaks, "Volumetric air streak density"),
                VfxUI.tip(this.leaves, "Drifting leaf particle density"),
                VfxUI.tip(this.dust, "Low ground dust haze density")),
            this.sway,
            UI.label(IKey.constant("Sway amount (deg)")), this.swayAmount);

        this.timelineSection = VfxUI.section("Timeline", false,
            UI.label(IKey.constant("Progress / opacity")), UI.row(this.progress, this.opacity),
            UI.label(IKey.constant("Duration (s)")), this.duration,
            this.affectPhysics,
            UI.label(IKey.constant("Force scale")), this.physicsForceScale);

        this.rebuild();
    }


    private void rebuild()
    {
        boolean scanned = this.form != null && this.form.scanned.get();

        this.options.removeAll();
        this.options.add(this.windSection);

        if (this.form != null && this.form.isVortex())
        {
            this.options.add(this.vortexSection);
        }

        if (scanned)
        {
            this.options.add(this.directionSection);
        }

        this.options.add(this.swaySection);
        this.options.add(this.timelineSection);
        this.options.resize();
    }


    @Override
    public void startEdit(WindForm form)
    {
        super.startEdit(form);

        this.syncWidgets(form);
        ((UIWindForm) this.editor).syncPointWidget();
        this.rebuild();
    }


    private void syncWidgets(WindForm form)
    {
        this.scanRadius.setValue(form.scanRadius.get());
        this.strength.setValue(form.strength.get());
        this.windAngle.setValue(form.angle.get());
        this.streaks.setValue(form.streaks.get());
        this.leaves.setValue(form.leaves.get());
        this.dust.setValue(form.dust.get());
        this.color.setColor(form.color.get().getARGBColor());
        this.windType.setValue(form.windType.get());
        this.coreRadius.setValue(form.coreRadius.get());
        this.funnelFlare.setValue(form.funnelFlare.get());
        this.funnelHeight.setValue(form.funnelHeight.get());
        this.swirl.setValue(form.swirl.get());
        this.updraft.setValue(form.updraft.get());
        this.suction.setValue(form.suction.get());
        this.progress.setValue(form.progress.get());
        this.opacity.setValue(form.opacity.get());
        this.duration.setValue(form.duration.get());
        this.sway.setValue(form.sway.get());
        this.swayAmount.setValue(form.swayAmount.get());
        this.affectPhysics.setValue(form.affectPhysics.get());
        this.physicsForceScale.setValue(form.physicsForceScale.get());
    }
}
