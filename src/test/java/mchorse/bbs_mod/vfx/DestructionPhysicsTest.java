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
}
