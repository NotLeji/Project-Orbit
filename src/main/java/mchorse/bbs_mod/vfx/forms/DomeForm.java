package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;

/**
 * Expanding energy dome VFX form: closed form of {@link #progress} * {@link #duration}.
 */
public class DomeForm extends Form
{
    public final ValueFloat progress = new ValueFloat("progress", 1F, 0F, 1F);
    public final ValueFloat opacity = new ValueFloat("opacity", 1F, 0F, 1F);
    public final ValueFloat duration = new ValueFloat("duration", 3F, 0.1F, 120F);

    public final ValueFloat maxRadius = new ValueFloat("max_radius", 16F, 0.5F, Float.POSITIVE_INFINITY);
    public final ValueFloat expandAt = new ValueFloat("expand_at", 0.4F, 0.01F, 1F);
    public final ValueFloat impactAt = new ValueFloat("impact_at", 0.25F, 0F, 1F);
    public final ValueFloat lull = new ValueFloat("lull", 0.12F, 0F, 1F);

    public final ValueBoolean beamTail = new ValueBoolean("beam_tail", true);
    public final ValueFloat beamHeight = new ValueFloat("beam_height", 30F, 0.1F, Float.POSITIVE_INFINITY);
    public final ValueFloat beamRadius = new ValueFloat("beam_radius", 0.7F, 0.01F, Float.POSITIVE_INFINITY);
    public final ValueFloat beamFade = new ValueFloat("beam_fade", 0.12F, 0.01F, 1F);
    public final ValueFloat heightScale = new ValueFloat("height_scale", 0.9F, 0.05F, 4F);

    public final ValueColor color = new ValueColor("color", new Color(0.60F, 0.32F, 1F, 1F));
    public final ValueColor rimColor = new ValueColor("rim_color", new Color(0.82F, 0.92F, 1F, 1F));

    public final ValueFloat rimPower = new ValueFloat("rim_power", 3.5F, 0.2F, 12F);
    public final ValueFloat fill = new ValueFloat("fill", 0.3F, 0F, 1F);
    public final ValueFloat turbulence = new ValueFloat("turbulence", 0.06F, 0F, 0.5F);
    public final ValueFloat swirlSpeed = new ValueFloat("swirl_speed", 0.6F, 0F, Float.POSITIVE_INFINITY);

    public final ValueInt segments = new ValueInt("segments", 48, 6, 160);
    public final ValueInt ringsRes = new ValueInt("rings_res", 20, 3, 80);

    public final ValueInt lightning = new ValueInt("lightning", 7, 0, 64);
    public final ValueInt dust = new ValueInt("dust", 160, 0, 2000);

    public final ValueFloat flash = new ValueFloat("flash", 0.7F, 0F, 1F);
    public final ValueFloat flashFade = new ValueFloat("flash_fade", 0.12F, 0.01F, 1F);
    public final ValueBoolean impactBurst = new ValueBoolean("impact_burst", true);

    public final ValueBoolean baseRing = new ValueBoolean("base_ring", true);
    public final ValueFloat ringWidth = new ValueFloat("ring_width", 1.6F, 0.05F, Float.POSITIVE_INFINITY);

    public final ValueBoolean cracks = new ValueBoolean("cracks", false);
    public final ValueColor crackColor = new ValueColor("crack_color", new Color(1F, 0.38F, 0.08F, 1F));
    public final ValueFloat crackReach = new ValueFloat("crack_reach", 1F, 0.05F, 4F);
    public final ValueFloat crackScale = new ValueFloat("crack_scale", 0.35F, 0.02F, 2F);
    public final ValueFloat crackGlow = new ValueFloat("crack_glow", 1.6F, 0F, 8F);
    public final ValueFloat crackDepth = new ValueFloat("crack_depth", 6F, 1F, 32F);

    public final ValueBoolean smoke = new ValueBoolean("smoke", false);
    public final ValueColor smokeColor = new ValueColor("smoke_color", new Color(0.12F, 0.11F, 0.12F, 1F));
    public final ValueFloat smokeHeight = new ValueFloat("smoke_height", 12F, 1F, 96F);
    public final ValueFloat smokeDensity = new ValueFloat("smoke_density", 0.5F, 0F, 4F);
    public final ValueFloat smokeScale = new ValueFloat("smoke_scale", 0.18F, 0.02F, 1F);
    public final ValueFloat smokeRise = new ValueFloat("smoke_rise", 0.6F, 0F, 4F);

    public final ValueBoolean destruction = new ValueBoolean("destruction", false);
    public final ValueFloat clearSpan = new ValueFloat("clear_span", 3.5F, 0.5F, 32F);
    public final DestructionBlockList blocks = new DestructionBlockList("blocks");
    public final ValueBoolean bloom = new ValueBoolean("bloom", true);
    public final ValueFloat bloomIntensity = new ValueFloat("bloom_intensity", 1.0F, 0F, 3F);

    public final ValueBoolean hasCaptureOrigin = new ValueBoolean("has_capture_origin", false);
    public final ValueInt captureOriginX = new ValueInt("capture_origin_x", 0);
    public final ValueInt captureOriginY = new ValueInt("capture_origin_y", 0);
    public final ValueInt captureOriginZ = new ValueInt("capture_origin_z", 0);

    public final ValueBoolean affectPhysics = new ValueBoolean("affect_physics", true);
    public final ValueFloat physicsForceScale = new ValueFloat("physics_force_scale", 1F, 0F, 10F);


    public DomeForm()
    {
        super();

        this.blocks.invisible();
        this.opacity.invisible();
        this.duration.invisible();
        this.maxRadius.invisible();
        this.expandAt.invisible();
        this.impactAt.invisible();
        this.lull.invisible();
        this.beamTail.invisible();
        this.beamHeight.invisible();
        this.beamRadius.invisible();
        this.beamFade.invisible();
        this.heightScale.invisible();
        this.color.invisible();
        this.rimColor.invisible();
        this.rimPower.invisible();
        this.fill.invisible();
        this.turbulence.invisible();
        this.swirlSpeed.invisible();
        this.segments.invisible();
        this.ringsRes.invisible();
        this.lightning.invisible();
        this.dust.invisible();
        this.flash.invisible();
        this.flashFade.invisible();
        this.impactBurst.invisible();
        this.baseRing.invisible();
        this.ringWidth.invisible();
        this.cracks.invisible();
        this.crackColor.invisible();
        this.crackReach.invisible();
        this.crackScale.invisible();
        this.crackGlow.invisible();
        this.crackDepth.invisible();
        this.smoke.invisible();
        this.smokeColor.invisible();
        this.smokeHeight.invisible();
        this.smokeDensity.invisible();
        this.smokeScale.invisible();
        this.smokeRise.invisible();
        this.destruction.invisible();
        this.clearSpan.invisible();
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
        this.add(this.maxRadius);
        this.add(this.expandAt);
        this.add(this.impactAt);
        this.add(this.lull);
        this.add(this.beamTail);
        this.add(this.beamHeight);
        this.add(this.beamRadius);
        this.add(this.beamFade);
        this.add(this.heightScale);
        this.add(this.color);
        this.add(this.rimColor);
        this.add(this.rimPower);
        this.add(this.fill);
        this.add(this.turbulence);
        this.add(this.swirlSpeed);
        this.add(this.segments);
        this.add(this.ringsRes);
        this.add(this.lightning);
        this.add(this.dust);
        this.add(this.flash);
        this.add(this.flashFade);
        this.add(this.impactBurst);
        this.add(this.baseRing);
        this.add(this.ringWidth);
        this.add(this.cracks);
        this.add(this.crackColor);
        this.add(this.crackReach);
        this.add(this.crackScale);
        this.add(this.crackGlow);
        this.add(this.crackDepth);
        this.add(this.smoke);
        this.add(this.smokeColor);
        this.add(this.smokeHeight);
        this.add(this.smokeDensity);
        this.add(this.smokeScale);
        this.add(this.smokeRise);
        this.add(this.destruction);
        this.add(this.clearSpan);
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
        return "dome";
    }


    @Override
    public String getFormId()
    {
        return "bbs:dome";
    }


    public float simTime()
    {
        return this.progress.get() * this.duration.get();
    }


    public float domeStart()
    {
        return this.beamTail.get() ? this.impactAt.get() + this.lull.get() : 0F;
    }


    public float currentRadius()
    {
        float start = this.domeStart();
        float p = this.progress.get();

        if (p <= start)
        {
            return 0F;
        }

        float e = Math.min(1F, (p - start) / Math.max(0.001F, this.expandAt.get()));
        float ease = 1F - (1F - e) * (1F - e) * (1F - e);

        return this.maxRadius.get() * ease;
    }
}
