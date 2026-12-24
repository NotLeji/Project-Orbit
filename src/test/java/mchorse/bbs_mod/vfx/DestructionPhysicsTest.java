package mchorse.bbs_mod.vfx;

import mchorse.bbs_mod.vfx.destruction.DestructionPhysics;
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
}
