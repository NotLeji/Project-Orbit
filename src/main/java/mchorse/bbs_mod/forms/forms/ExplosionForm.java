package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/**
 * Sphere-scanned explosion form extending {@link DestructionBoxForm} with radial wind field,
 * fireball/mushroom/sphere smoke volume, sparks, ground wave, haze, and foliage bend.
 */
public class ExplosionForm extends DestructionBoxForm
{
    public final ValueFloat scanRadius = new ValueFloat("scan_radius", 8F, 1F, 128F);
    public final ValueBoolean scanHemisphere = new ValueBoolean("scan_hemisphere", false);

    public final ValueFloat windStrength = new ValueFloat("wind_strength", 10F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat windFrontSpeed = new ValueFloat("wind_front_speed", 25F, 1F, Float.POSITIVE_INFINITY);
    public final ValueFloat windDecay = new ValueFloat("wind_decay", 0.8F, 0.05F, 10F);
    public final ValueFloat windHold = new ValueFloat("wind_hold", 3.5F, 0F, 15F);
    public final ValueFloat windAmbientYaw = new ValueFloat("wind_ambient_yaw", 0F);
    public final ValueFloat windAmbientStrength = new ValueFloat("wind_ambient", 0F, 0F, Float.POSITIVE_INFINITY);
    public final ValueFloat windSuction = new ValueFloat("wind_suction", 0.6F, 0F, 2F);

    public final ValueInt fireCount = new ValueInt("fire_count", 250, 0, 5000);
    public final ValueFloat fireDuration = new ValueFloat("fire_duration", 6F, 0.5F, 60F);
    public final ValueFloat fireSize = new ValueFloat("fire_size", 2.5F, 0.1F, 10F);
    public final ValueFloat smokeScale = new ValueFloat("smoke_scale", 1F, 0F, 5F);
    public final ValueFloat dustScale = new ValueFloat("dust_scale", 1F, 0F, 5F);
    public final ValueFloat mushroomScale = new ValueFloat("mushroom_scale", 1F, 0F, 5F);

    public final ValueInt shape = new ValueInt("shape", 0, 0, 1);
    public final ValueFloat sphereRadius = new ValueFloat("sphere_radius", 6F, 1F, 64F);
    public final ValueFloat sphereExpand = new ValueFloat("sphere_expand", 1.5F, 0.1F, 10F);
    public final ValueFloat sphereHeat = new ValueFloat("sphere_heat", 1F, 0F, 1F);
    public final ValueFloat sphereScale = new ValueFloat("sphere_scale", 1F, 0F, 5F);

    public final ValueInt sparkCount = new ValueInt("spark_count", 150, 0, 500);
    public final ValueFloat sparkSize = new ValueFloat("spark_size", 2.0F, 0.1F, 5F);
    public final ValueFloat sparkSpeed = new ValueFloat("spark_speed", 30F, 0F, 100F);
    public final ValueFloat sparkGravity = new ValueFloat("spark_gravity", 18F, 0F, 100F);
    public final ValueFloat sparkLife = new ValueFloat("spark_life", 12.0F, 0.1F, 30F);
    public final ValueFloat sparkSpread = new ValueFloat("spark_spread", 0.7F, 0F, 1F);
    public final ValueFloat sparkColorR = new ValueFloat("spark_color_r", 1F, 0F, 1F);
    public final ValueFloat sparkColorG = new ValueFloat("spark_color_g", 0.85F, 0F, 1F);
    public final ValueFloat sparkColorB = new ValueFloat("spark_color_b", 0.45F, 0F, 1F);

    public final ValueFloat groundWave = new ValueFloat("ground_wave", 1F, 0F, 5F);
    public final ValueFloat worldReach = new ValueFloat("world_reach", 200F, 16F, 512F);
    public final ValueFloat hazeScale = new ValueFloat("haze", 1F, 0F, 5F);
    public final ValueInt birdCount = new ValueInt("bird_count", 10, 0, 40);
    public final ValueFloat windStreaks = new ValueFloat("wind_streaks", 1F, 0F, 5F);

    public final ValueFloat bendGusts = new ValueFloat("bend_gusts", 0.4F, 0F, 1F);
    public final ValueFloat bendLeaves = new ValueFloat("bend_leaves", 1F, 0F, 3F);
    public final ValueFloat bendScanRadius = new ValueFloat("bend_scan_radius", 120F, 0F, 320F);
    public final ValueFloat bendRadius = new ValueFloat("bend_radius", 96F, 0F, 320F);
    public final ValueFloat bendAmount = new ValueFloat("bend_amount", 18F, 0F, 80F);
    public final ValueFloat bendFell = new ValueFloat("bend_fell", 0.45F, 0F, 1F);

    public final DestructionBlockList foliage = new DestructionBlockList("foliage");


    public ExplosionForm()
    {
        super();

        this.scanRadius.invisible();
        this.scanHemisphere.invisible();
        this.windStrength.invisible();
        this.windFrontSpeed.invisible();
        this.windDecay.invisible();
        this.windHold.invisible();
        this.windAmbientYaw.invisible();
        this.windAmbientStrength.invisible();
        this.windSuction.invisible();
        this.fireCount.invisible();
        this.fireDuration.invisible();
        this.fireSize.invisible();
        this.smokeScale.invisible();
        this.dustScale.invisible();
        this.mushroomScale.invisible();
        this.shape.invisible();
        this.sphereRadius.invisible();
        this.sphereExpand.invisible();
        this.sphereHeat.invisible();
        this.sphereScale.invisible();
        this.sparkCount.invisible();
        this.sparkSize.invisible();
        this.sparkSpeed.invisible();
        this.sparkGravity.invisible();
        this.sparkLife.invisible();
        this.sparkSpread.invisible();
        this.sparkColorR.invisible();
        this.sparkColorG.invisible();
        this.sparkColorB.invisible();
        this.groundWave.invisible();
        this.worldReach.invisible();
        this.hazeScale.invisible();
        this.birdCount.invisible();
        this.windStreaks.invisible();
        this.bendScanRadius.invisible();
        this.bendRadius.invisible();
        this.bendAmount.invisible();
        this.bendFell.invisible();
        this.bendGusts.invisible();
        this.bendLeaves.invisible();
        this.foliage.invisible();

        this.add(this.scanRadius);
        this.add(this.scanHemisphere);
        this.add(this.windStrength);
        this.add(this.windFrontSpeed);
        this.add(this.windDecay);
        this.add(this.windHold);
        this.add(this.windAmbientYaw);
        this.add(this.windAmbientStrength);
        this.add(this.windSuction);
        this.add(this.fireCount);
        this.add(this.fireDuration);
        this.add(this.fireSize);
        this.add(this.smokeScale);
        this.add(this.dustScale);
        this.add(this.mushroomScale);
        this.add(this.shape);
        this.add(this.sphereRadius);
        this.add(this.sphereExpand);
        this.add(this.sphereHeat);
        this.add(this.sphereScale);
        this.add(this.sparkCount);
        this.add(this.sparkSize);
        this.add(this.sparkSpeed);
        this.add(this.sparkGravity);
        this.add(this.sparkLife);
        this.add(this.sparkSpread);
        this.add(this.sparkColorR);
        this.add(this.sparkColorG);
        this.add(this.sparkColorB);
        this.add(this.groundWave);
        this.add(this.worldReach);
        this.add(this.hazeScale);
        this.add(this.birdCount);
        this.add(this.windStreaks);
        this.add(this.bendScanRadius);
        this.add(this.bendRadius);
        this.add(this.bendAmount);
        this.add(this.bendFell);
        this.add(this.bendGusts);
        this.add(this.bendLeaves);
        this.add(this.foliage);

        this.physicsMode.set(true);
        this.radialStrength.set(0F);
        this.dirStrength.set(0F);
        this.dirPitch.set(90F);
        this.physExplosionStrength.set(30F);
        this.physExplosionCone.set(0.35F);
        this.physExplosionRadius.set(8F);
        this.randomAmount.set(1.5F);
        this.rotationAmount.set(1F);
        this.physWorld.set(true);
        this.physGround.set(true);
        this.physBounciness.set(0.25F);
        this.physMaxBodies.set(20_000);
    }


    @Override
    protected String getDefaultDisplayName()
    {
        return "Explosion";
    }


    public float windAmbientX()
    {
        return (float) (Math.sin(Math.toRadians(this.windAmbientYaw.get())) * this.windAmbientStrength.get());
    }


    public float windAmbientZ()
    {
        return (float) (Math.cos(Math.toRadians(this.windAmbientYaw.get())) * this.windAmbientStrength.get());
    }
}
