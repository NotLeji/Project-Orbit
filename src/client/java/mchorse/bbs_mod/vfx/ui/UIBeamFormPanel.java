package mchorse.bbs_mod.vfx.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIFormPanel;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.vfx.forms.BeamForm;

/**
 * Editor panel for {@link BeamForm}.
 */
public class UIBeamFormPanel extends UIFormPanel<BeamForm>
{
    public final UITrackpad progress;
    public final UITrackpad opacity;
    public final UITrackpad duration;
    public final UITrackpad height;
    public final UITrackpad radius;
    public final UIToggle fromSky;
    public final UIColor color;
    public final UIColor rimColor;

    public final UITrackpad strands;
    public final UITrackpad softness;

    public final UIToggle helix;
    public final UITrackpad helixCount;
    public final UITrackpad helixRadius;
    public final UITrackpad helixTurns;
    public final UITrackpad helixThickness;
    public final UITrackpad helixSpin;

    public final UITrackpad rings;
    public final UITrackpad ringMax;
    public final UITrackpad ringRise;
    public final UITrackpad ringThickness;

    public final UITrackpad dashes;
    public final UITrackpad dashSpeed;
    public final UITrackpad groundRadius;

    public final UIToggle bloom;
    public final UITrackpad bloomIntensity;

    public final UIToggle destruction;
    public final UITrackpad destructRadius;
    public final UITrackpad destructDepth;
    public final UITrackpad impactAt;
    public final UIToggle affectPhysics;
    public final UITrackpad physicsForceScale;


    public UIBeamFormPanel(UIForm editor)
    {
        super(editor);

        this.progress = new UITrackpad((v) -> this.form.progress.set(v.floatValue()));
        this.progress.limit(0F, 1F).values(0.01F);
        this.opacity = new UITrackpad((v) -> this.form.opacity.set(v.floatValue()));
        this.opacity.limit(0F, 1F).values(0.01F);
        this.duration = new UITrackpad((v) -> this.form.duration.set(v.floatValue()));
        this.duration.limit(0.1F, 120F).values(0.1F);
        this.height = new UITrackpad((v) -> this.form.height.set(v.floatValue()));
        this.height.limit(0.1F, Float.POSITIVE_INFINITY).values(0.5F);
        this.radius = new UITrackpad((v) -> this.form.radius.set(v.floatValue()));
        this.radius.limit(0.01F, Float.POSITIVE_INFINITY).values(0.05F);
        this.fromSky = new UIToggle(IKey.constant("From sky (else erupt up)"), (b) -> this.form.direction.set(b.getValue() ? 1 : 0));

        this.color = new UIColor((c) -> this.form.color.set(Color.rgba(c))).withAlpha();
        this.rimColor = new UIColor((c) -> this.form.rimColor.set(Color.rgba(c))).withAlpha();

        this.strands = new UITrackpad((v) -> this.form.strands.set(v.intValue()));
        this.strands.limit(0, 64, true).increment(1);
        this.softness = new UITrackpad((v) -> this.form.softness.set(v.floatValue()));
        this.softness.limit(0F, 3F).values(0.1F);

        this.helix = new UIToggle(IKey.constant("Helix ribbons"), (b) -> this.form.helix.set(b.getValue()));
        this.helixCount = new UITrackpad((v) -> this.form.helixCount.set(v.intValue()));
        this.helixCount.limit(0, 8, true).increment(1);
        this.helixRadius = new UITrackpad((v) -> this.form.helixRadius.set(v.floatValue()));
        this.helixRadius.limit(0F, Float.POSITIVE_INFINITY).values(0.1F);
        this.helixTurns = new UITrackpad((v) -> this.form.helixTurns.set(v.floatValue()));
        this.helixTurns.limit(0F, 64F).values(0.25F);
        this.helixThickness = new UITrackpad((v) -> this.form.helixThickness.set(v.floatValue()));
        this.helixThickness.limit(0.001F, Float.POSITIVE_INFINITY).values(0.02F);
        this.helixSpin = new UITrackpad((v) -> this.form.helixSpin.set(v.floatValue()));
        this.helixSpin.values(0.05F);

        this.rings = new UITrackpad((v) -> this.form.rings.set(v.intValue()));
        this.rings.limit(0, 64, true).increment(1);
        this.ringMax = new UITrackpad((v) -> this.form.ringMax.set(v.floatValue()));
        this.ringMax.limit(0F, Float.POSITIVE_INFINITY).values(0.1F);
        this.ringRise = new UITrackpad((v) -> this.form.ringRise.set(v.floatValue()));
        this.ringRise.limit(0F, Float.POSITIVE_INFINITY).values(0.25F);
        this.ringThickness = new UITrackpad((v) -> this.form.ringThickness.set(v.floatValue()));
        this.ringThickness.limit(0.001F, Float.POSITIVE_INFINITY).values(0.02F);

        this.dashes = new UITrackpad((v) -> this.form.dashes.set(v.intValue()));
        this.dashes.limit(0, 2000, true).increment(5);
        this.dashSpeed = new UITrackpad((v) -> this.form.dashSpeed.set(v.floatValue()));
        this.dashSpeed.limit(0F, Float.POSITIVE_INFINITY).values(0.05F);

        this.groundRadius = new UITrackpad((v) -> this.form.groundRadius.set(v.floatValue()));
        this.groundRadius.limit(0F, Float.POSITIVE_INFINITY).values(0.25F);

        this.bloom = VfxUI.tip(new UIToggle(IKey.constant("Bloom"), (b) -> this.form.bloom.set(b.getValue())),
            "Dual-Kawase HDR glow bloom (great with shaders)");
        this.bloomIntensity = VfxUI.tip(new UITrackpad((v) -> this.form.bloomIntensity.set(v.floatValue())),
            "Bloom glow intensity (0..3)");
        this.bloomIntensity.limit(0F, 3F).values(0.05F);

        this.destruction = VfxUI.tip(new UIToggle(IKey.constant("Devour terrain"), (b) -> this.form.destruction.set(b.getValue())),
            "Pull captured world blocks upward into the beam");
        this.destructRadius = VfxUI.tip(new UITrackpad((v) -> this.form.destructRadius.set(v.floatValue())),
            "Radius around beam center to devour");
        this.destructRadius.limit(1F, 64F).increment(1);
        this.destructDepth = VfxUI.tip(new UITrackpad((v) -> this.form.destructDepth.set(v.floatValue())),
            "Maximum crater depth in blocks");
        this.destructDepth.limit(1F, 32F).increment(1);
        this.impactAt = VfxUI.tip(new UITrackpad((v) -> this.form.impactAt.set(v.floatValue())),
            "Normalized progress (0..1) when beam hits the ground");
        this.impactAt.limit(0F, 1F).values(0.01F);
        this.affectPhysics = VfxUI.tip(new UIToggle(IKey.constant("Affect BBS Physics"), (b) -> this.form.affectPhysics.set(b.getValue())),
            "Apply impact blast and beam column push to BBS Physics rigs");
        this.physicsForceScale = VfxUI.tip(new UITrackpad((v) -> this.form.physicsForceScale.set(v.floatValue())),
            "Force multiplier applied to BBS Physics rigs");
        this.physicsForceScale.limit(0F, 10F).values(0.1F);

        this.buildSections();
    }


    private void buildSections()
    {
        this.options.add(VfxUI.tip(new UIButton(IKey.constant("Preset..."), (b) ->
        {
            b.getContext().replaceContextMenu((menu) ->
            {
                menu.action(VfxIcons.BEAM, IKey.constant("Orbital Strike"), () ->
                {
                    this.form.direction.set(1);
                    this.form.height.set(48F);
                    this.form.radius.set(1.2F);
                    this.form.helix.set(true);
                    this.form.rings.set(8);
                    this.form.destruction.set(false);
                    this.startEdit(this.form);
                });
                menu.action(VfxIcons.BEAM, IKey.constant("Ground Erupt"), () ->
                {
                    this.form.direction.set(0);
                    this.form.height.set(28F);
                    this.form.radius.set(0.9F);
                    this.form.helix.set(true);
                    this.form.rings.set(6);
                    this.form.destruction.set(false);
                    this.startEdit(this.form);
                });
                menu.action(VfxIcons.BEAM, IKey.constant("Devouring"), () ->
                {
                    this.form.direction.set(1);
                    this.form.height.set(40F);
                    this.form.radius.set(2.0F);
                    this.form.destruction.set(true);
                    this.form.destructRadius.set(10F);
                    this.startEdit(this.form);
                });
            });
        }), "Apply a ready-made beam preset"));

        this.options.add(VfxUI.section("Beam Essentials", true,
            UI.label(IKey.constant("Progress / opacity")), UI.row(
                VfxUI.tip(this.progress, "Animation progress (0..1)"),
                VfxUI.tip(this.opacity, "Overall beam opacity")),
            UI.label(IKey.constant("Height / radius")), UI.row(
                VfxUI.tip(this.height, "Beam length in blocks"),
                VfxUI.tip(this.radius, "Core beam radius in blocks")),
            VfxUI.tip(this.fromSky, "Fire downward from sky instead of erupting upward"),
            UI.label(IKey.constant("Core / rim colour")), UI.row(
                VfxUI.tip(this.color, "Hot inner core color"),
                VfxUI.tip(this.rimColor, "Outer glow/rim color")),
            UI.row(this.bloom, this.bloomIntensity)));

        this.options.add(VfxUI.section("Timing & Core", false,
            UI.label(IKey.constant("Duration (s) / strands")), UI.row(
                VfxUI.tip(this.duration, "Total duration in seconds"),
                VfxUI.tip(this.strands, "Number of internal energy ribbons")),
            UI.label(IKey.constant("Softness (edge blur)")), VfxUI.tip(this.softness, "Volumetric edge softness")));

        this.options.add(VfxUI.section("Helix", false, VfxUI.tip(this.helix, "Enable spiraling helix ribbons"),
            UI.label(IKey.constant("Count / radius (x beam)")), UI.row(
                VfxUI.tip(this.helixCount, "Number of helix strands"),
                VfxUI.tip(this.helixRadius, "Helix orbit radius multiplier")),
            UI.label(IKey.constant("Turns / thickness")), UI.row(
                VfxUI.tip(this.helixTurns, "Number of spirals along height"),
                VfxUI.tip(this.helixThickness, "Helix ribbon thickness")),
            UI.label(IKey.constant("Spin (turns/s)")), VfxUI.tip(this.helixSpin, "Helix rotation speed")));

        this.options.add(VfxUI.section("Rings", false,
            UI.label(IKey.constant("Count / max radius (x beam)")), UI.row(
                VfxUI.tip(this.rings, "Shockwave ring count"),
                VfxUI.tip(this.ringMax, "Maximum expanded ring radius")),
            UI.label(IKey.constant("Rise (bl/s) / thickness")), UI.row(
                VfxUI.tip(this.ringRise, "Ring travel speed"),
                VfxUI.tip(this.ringThickness, "Ring thickness"))));

        this.options.add(VfxUI.section("Sparks & glow", false,
            UI.label(IKey.constant("Dashes / rise speed")), UI.row(
                VfxUI.tip(this.dashes, "Rising energy spark count"),
                VfxUI.tip(this.dashSpeed, "Spark vertical speed")),
            UI.label(IKey.constant("Ground glow radius")), VfxUI.tip(this.groundRadius, "Impact glow circle radius")));

        this.options.add(VfxUI.section("Devour terrain", false,
            this.destruction,
            UI.label(IKey.constant("Radius / crater depth")), UI.row(this.destructRadius, this.destructDepth),
            UI.label(IKey.constant("Impact at (progress)")), this.impactAt,
            this.affectPhysics,
            UI.label(IKey.constant("Force scale")), this.physicsForceScale));
    }


    @Override
    public void startEdit(BeamForm form)
    {
        super.startEdit(form);

        this.progress.setValue(form.progress.get());
        this.opacity.setValue(form.opacity.get());
        this.duration.setValue(form.duration.get());
        this.height.setValue(form.height.get());
        this.radius.setValue(form.radius.get());
        this.fromSky.setValue(form.direction.get() == 1);
        this.color.setColor(form.color.get().getARGBColor());
        this.rimColor.setColor(form.rimColor.get().getARGBColor());
        this.strands.setValue(form.strands.get());
        this.softness.setValue(form.softness.get());
        this.helix.setValue(form.helix.get());
        this.helixCount.setValue(form.helixCount.get());
        this.helixRadius.setValue(form.helixRadius.get());
        this.helixTurns.setValue(form.helixTurns.get());
        this.helixThickness.setValue(form.helixThickness.get());
        this.helixSpin.setValue(form.helixSpin.get());
        this.rings.setValue(form.rings.get());
        this.ringMax.setValue(form.ringMax.get());
        this.ringRise.setValue(form.ringRise.get());
        this.ringThickness.setValue(form.ringThickness.get());
        this.dashes.setValue(form.dashes.get());
        this.dashSpeed.setValue(form.dashSpeed.get());
        this.groundRadius.setValue(form.groundRadius.get());
        this.bloom.setValue(form.bloom.get());
        this.bloomIntensity.setValue(form.bloomIntensity.get());
        this.destruction.setValue(form.destruction.get());
        this.destructRadius.setValue(form.destructRadius.get());
        this.destructDepth.setValue(form.destructDepth.get());
        this.impactAt.setValue(form.impactAt.get());
        this.affectPhysics.setValue(form.affectPhysics.get());
        this.physicsForceScale.setValue(form.physicsForceScale.get());
    }
}
