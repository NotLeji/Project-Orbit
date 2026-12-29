package mchorse.bbs_mod.vfx.forms;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;
import org.joml.Vector3f;

/**
 * Zonal wind VFX form: directional, storm, and tornado (vortex) ambient wind fields.
 */
public class WindForm extends Form
{
    public final ValueFloat progress = new ValueFloat("progress", 1F, 0F, 1F);
    public final ValueFloat opacity = new ValueFloat("opacity", 1F, 0F, 1F);
    public final ValueFloat duration = new ValueFloat("duration", 8F, 0.1F, 600F);

    public final ValueFloat scanRadius = new ValueFloat("scan_radius", 48F, 1F, 512F);
    public final ValueBoolean scanned = new ValueBoolean("scanned", true);

    public final ValueInt windType = new ValueInt("wind_type", 0, 0, 2);
    public final ValueFloat strength = new ValueFloat("strength", 6F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat angle = new ValueFloat("angle", 0F, 0F, 360F);

    public final ValueFloat pointX = new ValueFloat("point_x", 8F);
    public final ValueFloat pointY = new ValueFloat("point_y", 0F);
    public final ValueFloat pointZ = new ValueFloat("point_z", 0F);

    public final ValueFloat streaks = new ValueFloat("streaks", 1F, 0F, 1F);
    public final ValueFloat leaves = new ValueFloat("leaves", 1F, 0F, 1F);
    public final ValueFloat dust = new ValueFloat("dust", 1F, 0F, 1F);
    public final ValueColor color = new ValueColor("color", new Color(0.85F, 0.88F, 0.93F, 1F));

    public final ValueFloat coreRadius = new ValueFloat("core_radius", 7F, 0.5F, 128F);
    public final ValueFloat funnelFlare = new ValueFloat("funnel_flare", 1.0F, 0F, 8F);
    public final ValueFloat funnelHeight = new ValueFloat("funnel_height", 40F, 2F, 320F);
    public final ValueFloat swirl = new ValueFloat("swirl", 12F, 0F, 120F);
    public final ValueFloat updraft = new ValueFloat("updraft", 6F, 0F, 60F);
    public final ValueFloat suction = new ValueFloat("suction", 3F, 0F, 60F);

    public final ValueBoolean sway = new ValueBoolean("sway", false);
    public final ValueFloat swayAmount = new ValueFloat("sway_amount", 9F, 0F, 45F);

    public final ValueBoolean affectPhysics = new ValueBoolean("affect_physics", true);
    public final ValueFloat physicsForceScale = new ValueFloat("physics_force_scale", 1F, 0F, 10F);


    public WindForm()
    {
        super();

        this.opacity.invisible();
        this.duration.invisible();
        this.scanRadius.invisible();
        this.scanned.invisible();
        this.windType.invisible();
        this.strength.invisible();
        this.angle.invisible();
        this.pointX.invisible();
        this.pointY.invisible();
        this.pointZ.invisible();
        this.streaks.invisible();
        this.leaves.invisible();
        this.dust.invisible();
        this.color.invisible();
        this.coreRadius.invisible();
        this.funnelFlare.invisible();
        this.funnelHeight.invisible();
        this.swirl.invisible();
        this.updraft.invisible();
        this.suction.invisible();
        this.sway.invisible();
        this.swayAmount.invisible();
        this.affectPhysics.invisible();
        this.physicsForceScale.invisible();

        this.add(this.progress);
        this.add(this.opacity);
        this.add(this.duration);
        this.add(this.scanRadius);
        this.add(this.scanned);
        this.add(this.windType);
        this.add(this.strength);
        this.add(this.pointX);
        this.add(this.angle);
        this.add(this.pointY);
        this.add(this.pointZ);
        this.add(this.streaks);
        this.add(this.leaves);
        this.add(this.dust);
        this.add(this.color);
        this.add(this.coreRadius);
        this.add(this.funnelFlare);
        this.add(this.funnelHeight);
        this.add(this.swirl);
        this.add(this.updraft);
        this.add(this.suction);
        this.add(this.sway);
        this.add(this.swayAmount);
        this.add(this.affectPhysics);
        this.add(this.physicsForceScale);
    }


    @Override
    protected String getDefaultDisplayName()
    {
        return "wind";
    }


    @Override
    public String getFormId()
    {
        return "bbs:wind";
    }


    public boolean isVortex()
    {
        return this.windType.get() == 2;
    }


    public boolean isStorm()
    {
        return this.windType.get() == 1;
    }


    public void applyPreset(int type)
    {
        this.windType.set(type);

        if (type == 2)
        {
            this.strength.set(6F);
            this.streaks.set(1F);
            this.leaves.set(1F);
            this.dust.set(1F);
            this.swayAmount.set(24F);
            this.coreRadius.set(7F);
            this.funnelFlare.set(1F);
            this.funnelHeight.set(40F);
            this.swirl.set(14F);
            this.updraft.set(8F);
            this.suction.set(4F);
        }
        else if (type == 1)
        {
            this.strength.set(11F);
            this.streaks.set(0.9F);
            this.leaves.set(0.75F);
            this.dust.set(0.6F);
            this.swayAmount.set(14F);
        }
        else
        {
            this.strength.set(6F);
            this.streaks.set(0.6F);
            this.leaves.set(0.5F);
            this.dust.set(0.3F);
            this.swayAmount.set(9F);
        }
    }


    public float simTime()
    {
        return this.progress.get() * this.duration.get();
    }


    public Vector3f point()
    {
        float a = this.angle.get();

        if (a != 0F || (this.pointX.get() == 8F && this.pointZ.get() == 0F))
        {
            double rad = Math.toRadians(a);

            return new Vector3f((float) Math.cos(rad) * 8F, this.pointY.get(), (float) Math.sin(rad) * 8F);
        }

        return new Vector3f(this.pointX.get(), this.pointY.get(), this.pointZ.get());
    }


    public void setAngle(float degrees)
    {
        float norm = (degrees % 360F + 360F) % 360F;
        double rad = Math.toRadians(norm);

        this.angle.set(norm);
        this.pointX.set((float) Math.cos(rad) * 8F);
        this.pointZ.set((float) Math.sin(rad) * 8F);
    }
}
