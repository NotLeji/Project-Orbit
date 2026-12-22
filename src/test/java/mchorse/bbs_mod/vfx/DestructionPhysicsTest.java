package mchorse.bbs_mod.vfx;

import mchorse.bbs_mod.vfx.destruction.DestructionPhysics;

/**
 * Pure physics math checks for blast impulse falloff in {@link DestructionPhysics}.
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

        System.out.println("DestructionPhysicsTest passed");
    }
}
