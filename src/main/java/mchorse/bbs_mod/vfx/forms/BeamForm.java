package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;

/**
 * Energy beam VFX form: closed form of {@link #progress} * {@link #duration}.
 */
public class BeamForm extends Form
{
    public final ValueFloat progress = new ValueFloat("progress", 1F, 0F, 1F);
    public final ValueFloat opacity = new ValueFloat("opacity", 1F, 0F, 1F);
    public final ValueFloat duration = new ValueFloat("duration", 3F, 0.1F, 120F);

    public final ValueFloat height = new ValueFloat("height", 24F, 0.1F, Float.POSITIVE_INFINITY);
    public final ValueFloat radius = new ValueFloat("radius", 0.6F, 0.01F, Float.POSITIVE_INFINITY);
    public final ValueInt direction = new ValueInt("direction", 1, 0, 1);
    public final ValueColor color = new ValueColor("color", new Color(1F, 0.96F, 0.78F, 1F));
    public final ValueColor rimColor = new ValueColor("rim_color", new Color(1F, 0.62F, 0.16F, 1F));

    public final ValueInt strands = new ValueInt("strands", 7, 0, 64);
    public final ValueFloat softness = new ValueFloat("softness", 1F, 0F, 3F);

    public final ValueBoolean helix = new ValueBoolean("helix", true);
    public final ValueInt helixCount = new ValueInt("helix_count", 2, 0, 8);
    public final ValueFloat helixRadius = new ValueFloat("helix_radius", 1.9F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat helixTurns = new ValueFloat("helix_turns", 4F, 0F, 64F);
    public final ValueFloat helixThickness = new ValueFloat("helix_thickness", 0.28F, 0.001F, Float.POSITIVE_INFINITY);
    public final ValueFloat helixSpin = new ValueFloat("helix_spin", 0.6F, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY);

    public final ValueInt rings = new ValueInt("rings", 6, 0, 64);
    public final ValueFloat ringMax = new ValueFloat("ring_max", 3.2F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat ringRise = new ValueFloat("ring_rise", 9F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat ringThickness = new ValueFloat("ring_thickness", 0.3F, 0.001F, Float.POSITIVE_INFINITY);

    public final ValueInt dashes = new ValueInt("dashes", 40, 0, 2000);
    public final ValueFloat dashSpeed = new ValueFloat("dash_speed", 1.1F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat groundRadius = new ValueFloat("ground_radius", 4F, 0F, Float.POSITIVE_INFINITY);

    public final ValueBoolean destruction = new ValueBoolean("destruction", false);
    public final ValueFloat destructRadius = new ValueFloat("destruct_radius", 12F, 1F, 64F);
    public final ValueFloat destructDepth = new ValueFloat("destruct_depth", 7F, 1F, 32F);
    public final ValueFloat impactAt = new ValueFloat("impact_at", 0.2F, 0F, 1F);
    public final DestructionBlockList blocks = new DestructionBlockList("blocks");
    public final ValueBoolean bloom = new ValueBoolean("bloom", true);
    public final ValueFloat bloomIntensity = new ValueFloat("bloom_intensity", 1.0F, 0F, 3F);

    public final ValueBoolean hasCaptureOrigin = new ValueBoolean("has_capture_origin", false);
    public final ValueInt captureOriginX = new ValueInt("capture_origin_x", 0);
    public final ValueInt captureOriginY = new ValueInt("capture_origin_y", 0);
    public final ValueInt captureOriginZ = new ValueInt("capture_origin_z", 0);

    public final ValueBoolean affectPhysics = new ValueBoolean("affect_physics", true);
    public final ValueFloat physicsForceScale = new ValueFloat("physics_force_scale", 1F, 0F, 10F);


    public BeamForm()
    {
        super();

        this.blocks.invisible();
        this.opacity.invisible();
        this.duration.invisible();
        this.height.invisible();
        this.radius.invisible();
        this.direction.invisible();
        this.color.invisible();
        this.rimColor.invisible();
        this.strands.invisible();
        this.softness.invisible();
        this.helix.invisible();
        this.helixCount.invisible();
        this.helixRadius.invisible();
        this.helixTurns.invisible();
        this.helixThickness.invisible();
        this.helixSpin.invisible();
        this.rings.invisible();
        this.ringMax.invisible();
        this.ringRise.invisible();
        this.ringThickness.invisible();
        this.dashes.invisible();
        this.dashSpeed.invisible();
        this.groundRadius.invisible();
        this.destruction.invisible();
        this.destructRadius.invisible();
        this.destructDepth.invisible();
        this.impactAt.invisible();
        this.bloom.invisible();
        this.bloomIntensity.invisible();
        this.hasCaptureOrigin.invisible();
        this.captureOriginX.invisible();
        this.captureOriginY.invisible();
        this.captureOriginZ.invisible();
        this.affectPhysics.invisible();
        this.physicsForceScale.invisible();

        this.add(this.progress);
        this.add(this.opacity);
        this.add(this.duration);
        this.add(this.height);
        this.add(this.radius);
        this.add(this.direction);
        this.add(this.color);
        this.add(this.rimColor);
        this.add(this.strands);
        this.add(this.softness);
        this.add(this.helix);
        this.add(this.helixCount);
        this.add(this.helixRadius);
        this.add(this.helixTurns);
        this.add(this.helixThickness);
        this.add(this.helixSpin);
        this.add(this.rings);
        this.add(this.ringMax);
        this.add(this.ringRise);
        this.add(this.ringThickness);
        this.add(this.dashes);
        this.add(this.dashSpeed);
        this.add(this.groundRadius);
        this.add(this.destruction);
        this.add(this.destructRadius);
        this.add(this.destructDepth);
        this.add(this.impactAt);
        this.add(this.blocks);
        this.add(this.bloom);
        this.add(this.bloomIntensity);
        this.add(this.hasCaptureOrigin);
        this.add(this.captureOriginX);
        this.add(this.captureOriginY);
        this.add(this.captureOriginZ);
        this.add(this.affectPhysics);
        this.add(this.physicsForceScale);
    }


    @Override
    protected String getDefaultDisplayName()
    {
        return "beam";
    }


    @Override
    public String getFormId()
    {
        return "bbs:beam";
    }


    public float simTime()
    {
        return this.progress.get() * this.duration.get();
    }
}
