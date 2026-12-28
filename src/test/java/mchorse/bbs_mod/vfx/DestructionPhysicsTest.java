package mchorse.bbs_mod.vfx;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.vfx.destruction.DestructionBoxFormRenderer;
import mchorse.bbs_mod.vfx.destruction.DestructionCapture;
import mchorse.bbs_mod.vfx.destruction.DestructionPhysics;
import mchorse.bbs_mod.vfx.forms.BeamForm;
import mchorse.bbs_mod.vfx.forms.DestructionBoxForm;
import mchorse.bbs_mod.vfx.forms.DomeForm;
import mchorse.bbs_mod.vfx.forms.ExplosionForm;
import java.util.List;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Physics math and Jolt simulation checks for {@link DestructionPhysics}.
 */
public class DestructionPhysicsTest
{
    public static void main(String[] args)
    {
        float near = DestructionPhysics.blastImpulse(1F, 8F, 10F);
        float far = DestructionPhysics.blastImpulse(6F, 8F, 10F);

        if (!(near > far))
        {
            throw new AssertionError("Impulse should fall off with distance: near=" + near + ", far=" + far);
        }

        float beyond = DestructionPhysics.blastImpulse(10F, 4F, 10F);

        if (Math.abs(beyond) > 1e-6F)
        {
            throw new AssertionError("Expected 0 blast beyond radius, got " + beyond);
        }

        testStagedBodyGravity();
        testTempAllocatorScalingAndLargeBake();
        testShatterFractureCollapseAndParticlesPresets();
        testCapturedFormUndoRedoDiff();
        testUndergroundWorldColliderFilter();

        System.out.println("DestructionPhysicsTest passed");
    }


    private static void testStagedBodyGravity()
    {
        if (!DestructionPhysics.available())
        {
            System.out.println("DestructionPhysicsTest: Jolt unavailable, skipping staged gravity check");

            return;
        }

        DestructionPhysics.BakeInput in = new DestructionPhysics.BakeInput();

        in.count = 2;
        in.rest = new int[] {0, 0, 0, 0, 6, 0};
        in.linVel = new float[6];
        in.angVel = new float[6];
        in.releaseTimes = new float[] {0F, 0.2F};
        in.groundY = -4F;
        in.gravity = 16F;
        in.friction = 0.6F;
        in.restitution = 0.1F;
        in.duration = 2.0F;

        DestructionPhysics.Bake bake = DestructionPhysics.simulateForTest(in);
        Vector3f pos = new Vector3f();
        Quaternionf rot = new Quaternionf();

        bake.sample(1, 1F, pos, rot);

        if (!(pos.y < 6.0F))
        {
            throw new AssertionError("Staged Kinematic->Dynamic top body must fall under gravity, got y=" + pos.y);
        }
    }


    private static void testTempAllocatorScalingAndLargeBake()
    {
        int smallBytes = DestructionPhysics.computeTempAllocatorBytes(4096);
        int largeBytes = DestructionPhysics.computeTempAllocatorBytes(25000);

        if (smallBytes < 16 * 1024 * 1024)
        {
            throw new AssertionError("Expected >= 16 MiB base slab, got " + smallBytes);
        }

        if (!(largeBytes >= smallBytes && largeBytes <= 64 * 1024 * 1024))
        {
            throw new AssertionError("Unexpected scaled slab size: " + largeBytes);
        }

        int[] limits = DestructionPhysics.computeSystemLimits(20000, 5000);

        if (limits[0] < 25064 || limits[1] <= 0 || limits[2] <= 0)
        {
            throw new AssertionError("Invalid Jolt system limits: " + java.util.Arrays.toString(limits));
        }

        if (!DestructionPhysics.available())
        {
            return;
        }

        /* Stress bake with 18,000 bodies (exceeds the old 16 MiB fixed TempAllocatorImpl). */
        int side = 30;
        int height = 20;
        int count = side * side * height;
        DestructionPhysics.BakeInput in = new DestructionPhysics.BakeInput();

        in.count = count;
        in.rest = new int[count * 3];
        in.linVel = new float[count * 3];
        in.angVel = new float[count * 3];
        in.duration = 0.6F;
        in.gravity = 16F;
        in.friction = 0.6F;
        in.restitution = 0.1F;
        in.groundY = 0F;
        in.groundCx = 15F;
        in.groundCz = 15F;
        in.worldBoxes = new float[0];

        int idx = 0;

        for (int y = 0; y < height; y++)
        {
            for (int z = 0; z < side; z++)
            {
                for (int x = 0; x < side; x++)
                {
                    in.rest[idx * 3] = x;
                    in.rest[idx * 3 + 1] = y;
                    in.rest[idx * 3 + 2] = z;
                    in.linVel[idx * 3] = (x - 15F) * 0.5F;
                    in.linVel[idx * 3 + 1] = 4F;
                    in.linVel[idx * 3 + 2] = (z - 15F) * 0.5F;
                    idx++;
                }
            }
        }

        DestructionPhysics.Bake bake = DestructionPhysics.simulateForTest(in);

        if (bake == null || bake.units != count || bake.steps < 2)
        {
            throw new AssertionError("Expected successful 18,000-body Jolt bake without TempAllocator OOM");
        }
    }


    private static void testShatterFractureCollapseAndParticlesPresets()
    {
        DestructionBoxForm form = new DestructionBoxForm();

        form.applyPreset(DestructionBoxForm.Preset.SHATTER_FRACTURED);

        if (!form.physicsMode.get() || Math.abs(form.physShatter.get() - 1.0F) > 1e-4F || form.fractureStyle.get() != 1 || form.shatterFade.get())
        {
            throw new AssertionError("SHATTER_FRACTURED preset must enable physicsMode, physShatter=1.0F, fractureStyle=Voronoi(1), and shatterFade=false");
        }

        form.applyPreset(DestructionBoxForm.Preset.FRACTURED_VOXEL);

        if (!form.physicsMode.get() || Math.abs(form.physShatter.get() - 1.0F) > 1e-4F || form.fractureStyle.get() != 2 || form.shatterFade.get())
        {
            throw new AssertionError("FRACTURED_VOXEL preset must enable physicsMode, physShatter=1.0F, fractureStyle=Voxel(2), and shatterFade=false");
        }

        form.applyPreset(DestructionBoxForm.Preset.COLLAPSE);

        if (!form.physicsMode.get() || !form.physSupport.get() || !form.physWave.get() || form.effectiveExplosionStrength() > 0F)
        {
            throw new AssertionError("COLLAPSE preset must enable physSupport + physWave with explosion disabled");
        }

        form.applyPreset(DestructionBoxForm.Preset.SHATTER_PARTICLES);

        if (form.fractureStyle.get() != 3 || form.physShatter.get() < 0.99F || form.shatterFade.get())
        {
            throw new AssertionError("SHATTER_PARTICLES preset must use fractureStyle=Particles(3), physShatter=1.0F, and shatterFade=false");
        }

        if (!form.preset.isVisible() || !form.physExplosionEnabled.isVisible() || !form.fractureStyle.isVisible()
            || !form.shatterFade.isVisible() || !form.shatterJitter.isVisible()
            || !form.shatterParticles.isVisible() || !form.shatterParticleCount.isVisible())
        {
            throw new AssertionError("New DestructionBoxForm settings must remain visible for keyframe tracks");
        }

        for (int v = 0; v < mchorse.bbs_mod.vfx.destruction.DestructionFractureMesh.VARIANT_COUNT; v++)
        {
            for (int p = 0; p < mchorse.bbs_mod.vfx.destruction.DestructionFractureMesh.PARTICLE_COUNT; p++)
            {
                mchorse.bbs_mod.vfx.destruction.DestructionFractureMesh.ParticlePebble pebble =
                    mchorse.bbs_mod.vfx.destruction.DestructionFractureMesh.particlePebble(v, p);

                if (pebble.size < 0.119F || pebble.size > 0.201F
                    || pebble.uvA0 < 0F || pebble.uvB0 < 0F
                    || pebble.uvA0 + pebble.size > 1.001F || pebble.uvB0 + pebble.size > 1.001F)
                {
                    throw new AssertionError("Particle pebble UV/size out of bounds: size=" + pebble.size
                        + " uvA0=" + pebble.uvA0 + " uvB0=" + pebble.uvB0);
                }
            }
        }
        float j0 = DestructionBoxForm.shardJitterScale(0, 0, 42, 0.35F, 0);
        float j0Repeat = DestructionBoxForm.shardJitterScale(0, 0, 42, 0.35F, 0);
        float j1 = DestructionBoxForm.shardJitterScale(0, 1, 42, 0.35F, 0);
        float jOff = DestructionBoxForm.shardJitterScale(0, 0, 42, 0F, 0);

        if (Math.abs(j0 - j0Repeat) > 1e-6F || Math.abs(jOff - 1F) > 1e-6F || Math.abs(j0 - j1) < 1e-4F)
        {
            throw new AssertionError("shardJitterScale must be deterministic and vary across octants: j0=" + j0 + ", j1=" + j1);
        }

        boolean[] emitted = new boolean[4];
        boolean[] moved = new boolean[] {true, false, true, false};
        List<Integer> bursts = DestructionBoxFormRenderer.collectParticleBurstIndices(emitted, moved, 0.0F, 0.25F, 4, 16);

        if (bursts.size() != 2 || bursts.get(0) != 0 || bursts.get(1) != 2)
        {
            throw new AssertionError("Expected 2 newly-released particle bursts [0, 2], got " + bursts);
        }

        List<Integer> repeat = DestructionBoxFormRenderer.collectParticleBurstIndices(emitted, moved, 0.25F, 0.30F, 4, 16);

        if (!repeat.isEmpty())
        {
            throw new AssertionError("Already-emitted units must not re-burst on next forward frame");
        }

        List<Integer> afterRewind = DestructionBoxFormRenderer.collectParticleBurstIndices(emitted, moved, 0.30F, 0.05F, 4, 16);

        if (afterRewind.size() != 2)
        {
            throw new AssertionError("Backward scrub must reset emitted flags so particles replay deterministically");
        }

        if (DestructionPhysics.available())
        {
            DestructionPhysics.BakeInput in = new DestructionPhysics.BakeInput();

            in.count = 8;
            in.rest = new int[] {
                0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 1, 0,
                0, 0, 1, 1, 0, 1, 0, 1, 1, 1, 1, 1
            };
            in.linVel = new float[24];
            in.angVel = new float[24];
            in.duration = 0.5F;
            in.gravity = 16F;
            in.friction = 0.6F;
            in.restitution = 0.1F;
            in.groundY = 0F;
            in.groundCx = 0.5F;
            in.groundCz = 0.5F;
            in.worldBoxes = new float[0];
            in.shattered = new boolean[] {true, true, true, true, true, true, true, true};
            in.shatterBreak = 80F;

            DestructionPhysics.Bake bake = DestructionPhysics.simulateForTest(in);

            if (bake == null || bake.units != 64)
            {
                throw new AssertionError("Expected 8 blocks * 8 octants = 64 shattered shard units, got " + (bake == null ? "null" : bake.units));
            }

            /* Verify Voronoi (style=1) and Particles (style=3, 27 pebbles/block) simulate and drop under gravity. */
            DestructionPhysics.BakeInput pIn = new DestructionPhysics.BakeInput();

            pIn.count = 1;
            pIn.rest = new int[] {0, 2, 0};
            pIn.linVel = new float[3];
            pIn.angVel = new float[3];
            pIn.duration = 1.0F;
            pIn.gravity = 16F;
            pIn.friction = 0.6F;
            pIn.restitution = 0.1F;
            pIn.groundY = 0F;
            pIn.groundCx = 0.5F;
            pIn.groundCz = 0.5F;
            pIn.worldBoxes = new float[0];
            pIn.shattered = new boolean[] {true};
            pIn.fractureStyle = 3;
            pIn.shatterBreak = 0F;
            pIn.shatterSpread = 0.45F;

            DestructionPhysics.Bake pBake = DestructionPhysics.simulateForTest(pIn);

            if (pBake == null || pBake.units != 27 || pBake.fractureStyle != 3)
            {
                throw new AssertionError("Expected 1 block * 27 pebble particles = 27 units, got " + (pBake == null ? "null" : pBake.units));
            }

            org.joml.Vector3f pos0 = new org.joml.Vector3f();
            org.joml.Vector3f pos1 = new org.joml.Vector3f();
            org.joml.Quaternionf rot = new org.joml.Quaternionf();

            pBake.sample(0, 0F, pos0, rot);
            pBake.sample(0, 1F, pos1, rot);

            if (pos1.y >= pos0.y - 0.5F)
            {
                throw new AssertionError("Expected particle pebble to fall under gravity, startY=" + pos0.y + ", endY=" + pos1.y);
            }
        }
    }


    private static void testCapturedFormUndoRedoDiff()
    {
        DestructionBoxForm boxBefore = makeCapturedBox(10, 64, 20);
        DestructionBoxForm boxAfterRedo = makeCapturedBox(10, 64, 20);
        ExplosionForm explosion = makeCapturedExplosion(30, 70, 40);
        BeamForm beam = makeCapturedBeam(50, 65, 60);
        DomeForm dome = makeCapturedDome(70, 68, 80);
        DestructionBoxForm uncaptured = new DestructionBoxForm();

        List<Form> initial = List.of(boxBefore, explosion, beam, dome, uncaptured);
        List<Form> afterUndo = List.of(explosion, beam, dome);

        DestructionCapture.CaptureDiff undoDiff = DestructionCapture.diffCapturedForms(initial, afterUndo);

        if (undoDiff.toRestore().size() != 1 || undoDiff.toRestore().get(0) != boxBefore || !undoDiff.toRecut().isEmpty())
        {
            throw new AssertionError("Undo must restore removed DestructionBoxForm only: " + undoDiff);
        }

        /* Redo deserializes a new Form instance with identical capture origin and counts. */
        List<Form> afterRedo = List.of(boxAfterRedo, explosion, beam, dome);
        DestructionCapture.CaptureDiff redoDiff = DestructionCapture.diffCapturedForms(afterUndo, afterRedo);

        if (!redoDiff.toRestore().isEmpty() || redoDiff.toRecut().size() != 1 || redoDiff.toRecut().get(0) != boxAfterRedo)
        {
            throw new AssertionError("Redo must recut re-added DestructionBoxForm instance: " + redoDiff);
        }

        /* Second undo must restore the redone instance again. */
        DestructionCapture.CaptureDiff secondUndoDiff = DestructionCapture.diffCapturedForms(afterRedo, afterUndo);

        if (secondUndoDiff.toRestore().size() != 1 || secondUndoDiff.toRestore().get(0) != boxAfterRedo || !secondUndoDiff.toRecut().isEmpty())
        {
            throw new AssertionError("Second undo must restore redone DestructionBoxForm: " + secondUndoDiff);
        }

        /* Same captured forms across instances must produce an empty diff. */
        DestructionCapture.CaptureDiff sameDiff = DestructionCapture.diffCapturedForms(
            List.of(boxBefore, explosion),
            List.of(boxAfterRedo, makeCapturedExplosion(30, 70, 40))
        );

        if (!sameDiff.toRestore().isEmpty() || !sameDiff.toRecut().isEmpty())
        {
            throw new AssertionError("Identical captured forms must yield an empty diff: " + sameDiff);
        }
    }


    private static DestructionBoxForm makeCapturedBox(int x, int y, int z)
    {
        DestructionBoxForm form = new DestructionBoxForm();

        form.hasCaptureOrigin.set(true);
        form.captureOriginX.set(x);
        form.captureOriginY.set(y);
        form.captureOriginZ.set(z);
        form.blocks.getAllTyped().add(null);

        return form;
    }


    private static ExplosionForm makeCapturedExplosion(int x, int y, int z)
    {
        ExplosionForm form = new ExplosionForm();

        form.hasCaptureOrigin.set(true);
        form.captureOriginX.set(x);
        form.captureOriginY.set(y);
        form.captureOriginZ.set(z);
        form.blocks.getAllTyped().add(null);

        return form;
    }


    private static BeamForm makeCapturedBeam(int x, int y, int z)
    {
        BeamForm form = new BeamForm();

        form.hasCaptureOrigin.set(true);
        form.captureOriginX.set(x);
        form.captureOriginY.set(y);
        form.captureOriginZ.set(z);
        form.blocks.getAllTyped().add(null);

        return form;
    }


    private static DomeForm makeCapturedDome(int x, int y, int z)
    {
        DomeForm form = new DomeForm();

        form.hasCaptureOrigin.set(true);
        form.captureOriginX.set(x);
        form.captureOriginY.set(y);
        form.captureOriginZ.set(z);
        form.blocks.getAllTyped().add(null);

        return form;
    }


    private static void testUndergroundWorldColliderFilter()
    {
        /* Outdoor structure sitting above surfaceY=8: surface band included, buried rock excluded. */
        if (!DestructionBoxFormRenderer.shouldIncludeWorldColliderCell(7, 8, 9, 12, false))
        {
            throw new AssertionError("Outdoor surface block must be included");
        }

        if (DestructionBoxFormRenderer.shouldIncludeWorldColliderCell(2, 8, 9, 12, false))
        {
            throw new AssertionError("Outdoor buried cave block must be excluded");
        }

        /* Underground/indoor structure at y=2..4 beneath ceiling surfaceY=9: cave band included. */
        if (!DestructionBoxFormRenderer.shouldIncludeWorldColliderCell(0, 9, 2, 4, false))
        {
            throw new AssertionError("Underground cave floor block must be included");
        }

        if (!DestructionBoxFormRenderer.shouldIncludeWorldColliderCell(3, 9, 2, 4, false))
        {
            throw new AssertionError("Underground cave wall block must be included");
        }

        if (DestructionBoxFormRenderer.shouldIncludeWorldColliderCell(-10, 9, 2, 4, false))
        {
            throw new AssertionError("Deep rock far below cave floor must stay excluded");
        }

        /* Rest column is always included regardless of surface height. */
        if (!DestructionBoxFormRenderer.shouldIncludeWorldColliderCell(-20, 64, 70, 72, true))
        {
            throw new AssertionError("Rest column must always be included");
        }
    }
}
