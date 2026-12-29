package mchorse.bbs_mod.vfx;

import mchorse.bbs_mod.vfx.forms.BeamForm;
import mchorse.bbs_mod.vfx.forms.DestructionBoxForm;
import mchorse.bbs_mod.vfx.forms.DomeForm;
import mchorse.bbs_mod.vfx.forms.ExplosionForm;
import mchorse.bbs_mod.vfx.forms.WindForm;
import mchorse.bbs_mod.vfx.physics.VfxPhysicsField;
import org.joml.Vector3f;

/**
 * Headless tests for Issue #117: VfxPhysicsField across DestructionBox, Explosion, Wind, Beam, and Dome.
 */
public final class VfxPhysicsFieldTest
{
    private static int checks;


    public static void main(String[] args)
    {
        testDestructionBoxField();
        testExplosionShockwaveAndSuction();
        testWindDirectionalStormAndTornado();
        testBeamField();
        testDomeField();

        System.out.println("VfxPhysicsFieldTest: " + checks + " checks passed");
    }


    private static void testDestructionBoxField()
    {
        DestructionBoxForm box = new DestructionBoxForm();
        Vector3f out = new Vector3f();

        box.physExplosionEnabled.set(true);
        box.physExplosionStrength.set(20F);
        box.physExplosionRadius.set(10F);

        assertTrue(!VfxPhysicsField.sampleDestruction(box, 0F, 0F, 0F, 0F, 0F, 0.05F, 2F, 0F, 0F, out), "No force when destruction == 0");
        assertTrue(VfxPhysicsField.sampleDestruction(box, 0F, 0F, 0F, 0F, 0.1F, 0.05F, 2F, 0F, 0F, out), "Onset blast fires");
        assertTrue(out.x > 0F, "Radial blast pushes outward along +X: " + out.x);

        float baseX = out.x;

        box.physicsForceScale.set(2F);
        assertTrue(VfxPhysicsField.sampleDestruction(box, 0F, 0F, 0F, 0F, 0.1F, 0.05F, 2F, 0F, 0F, out), "Scaled blast fires");
        assertTrue(Math.abs(out.x - baseX * 2F) < 1e-4F, "Force scale multiplies output");

        box.affectPhysics.set(false);
        assertTrue(!VfxPhysicsField.sampleDestruction(box, 0F, 0F, 0F, 0F, 0.1F, 0.05F, 2F, 0F, 0F, out), "affectPhysics=false disables blast");

        box.affectPhysics.set(true);
        box.physicsForceScale.set(1F);
        assertTrue(!VfxPhysicsField.sampleDestruction(box, 0F, 0F, 0F, 0.1F, 0.2F, 0.05F, 2F, 0F, 0F, out), "Box blast fires only once at onset");
    }


    private static void testExplosionShockwaveAndSuction()
    {
        ExplosionForm explosion = new ExplosionForm();
        Vector3f out = new Vector3f();

        explosion.windFrontSpeed.set(20F);
        explosion.windStrength.set(15F);
        explosion.windDecay.set(0.5F);
        explosion.windHold.set(0.5F);
        explosion.windSuction.set(1.5F);
        explosion.physDuration.set(10F);

        assertTrue(VfxPhysicsField.sampleDestruction(explosion, 0F, 0F, 0F, 0F, 0.02F, 0.05F, 3F, 0F, 0F, out), "Explosion onset blast fires");
        assertTrue(out.x > 0F, "Explosion onset pushes outward");

        assertTrue(!VfxPhysicsField.sampleDestruction(explosion, 0F, 0F, 0F, 0.01F, 0.02F, 0.05F, 18F, 0F, 0F, out), "Shockwave has not reached 18m at t=0.2s");

        assertTrue(VfxPhysicsField.sampleDestruction(explosion, 0F, 0F, 0F, 0.09F, 0.1F, 0.05F, 18F, 0F, 0F, out), "Shockwave reaches 18m at t=1.0s");
        assertTrue(out.x > 0F, "Shockwave pushes outward");

        assertTrue(VfxPhysicsField.sampleDestruction(explosion, 0F, 0F, 0F, 0.24F, 0.25F, 0.05F, 5F, 0F, 0F, out), "Suction phase active behind front");
        assertTrue(out.x < 0F, "Suction reverses wind toward epicenter: " + out.x);
    }


    private static void testWindDirectionalStormAndTornado()
    {
        WindForm wind = new WindForm();
        Vector3f out = new Vector3f();

        wind.applyPreset(0);
        wind.angle.set(0F);
        assertTrue(VfxPhysicsField.sampleWind(wind, 0F, 0F, 0F, 1F, 0.05F, 2F, 0F, 0F, out), "Directional wind active");
        assertTrue(out.x > 0F, "Angle 0 pushes +X");
        assertTrue(!VfxPhysicsField.sampleWind(wind, 0F, 0F, 0F, 1F, 0.05F, 999F, 0F, 0F, out), "Outside scanRadius is zero");

        wind.applyPreset(1);
        assertTrue(VfxPhysicsField.sampleWind(wind, 0F, 0F, 0F, 1F, 0.05F, 2F, 0F, 0F, out), "Storm wind active");
        assertTrue(out.y > 0F, "Storm wind adds lift");

        wind.applyPreset(2);
        wind.pointX.set(0F);
        wind.pointY.set(0F);
        wind.pointZ.set(0F);
        assertTrue(VfxPhysicsField.sampleWind(wind, 0F, 0F, 0F, 1F, 0.05F, 4F, 5F, 0F, out), "Tornado vortex active");
        assertTrue(out.y > 0F, "Tornado updraft lifts upward: " + out.y);
        assertTrue(Math.abs(out.z) > 0F, "Tornado produces tangential swirl along Z: " + out.z);
        assertTrue(out.x < 0F, "Tornado suction pulls inward toward core: " + out.x);

        wind.affectPhysics.set(false);
        assertTrue(!VfxPhysicsField.sampleWind(wind, 0F, 0F, 0F, 1F, 0.05F, 4F, 5F, 0F, out), "Disabled wind emits nothing");
    }


    private static void testBeamField()
    {
        BeamForm beam = new BeamForm();
        Vector3f out = new Vector3f();

        beam.impactAt.set(0.2F);
        beam.radius.set(1F);
        beam.height.set(20F);

        assertTrue(!VfxPhysicsField.sampleBeam(beam, 0F, 0F, 0F, 0.05F, 0.1F, 0.05F, 2F, 1F, 0F, out), "No force before impactAt");
        assertTrue(VfxPhysicsField.sampleBeam(beam, 0F, 0F, 0F, 0.18F, 0.22F, 0.05F, 2F, 1F, 0F, out), "Impact blast fires on crossing impactAt");
        assertTrue(out.x > 0F, "Beam impact pushes outward");

        assertTrue(VfxPhysicsField.sampleBeam(beam, 0F, 0F, 0F, 0.4F, 0.45F, 0.05F, 1F, 5F, 0F, out), "Column push active inside beam");
        assertTrue(out.x > 0F && out.y != 0F, "Column pushes radially and vertically");
    }


    private static void testDomeField()
    {
        DomeForm dome = new DomeForm();
        Vector3f out = new Vector3f();

        dome.beamTail.set(false);
        dome.impactAt.set(0.1F);
        dome.expandAt.set(0.5F);
        dome.maxRadius.set(20F);

        assertTrue(VfxPhysicsField.sampleDome(dome, 0F, 0F, 0F, 0.08F, 0.12F, 0.05F, 5F, 0F, 0F, out), "Dome impact burst fires");
        assertTrue(out.x > 0F, "Dome impact pushes outward");

        float midProgress = 0.25F;
        float midRadius = dome.maxRadius.get() * (1F - (float) Math.pow(1F - midProgress / 0.5F, 3D));

        assertTrue(VfxPhysicsField.sampleDome(dome, 0F, 0F, 0F, 0.2F, midProgress, 0.05F, midRadius, 0F, 0F, out), "Expanding shell pushes body at shell radius");
        assertTrue(out.x > 0F, "Shell pushes outward");
    }


    private static void assertTrue(boolean condition, String message)
    {
        checks += 1;

        if (!condition)
        {
            throw new AssertionError("FAILED: " + message);
        }
    }
}
