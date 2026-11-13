package mchorse.bbs_mod.vfx;

import physx.PxTopLevelFunctions;

/**
 * Headless verification suite for ported VFX systems.
 */
public class VfxTest
{
    public static void main(String[] args)
    {
        testPhysxDependencyPresent();

        System.out.println("VfxTest: all checks passed.");
    }


    private static void testPhysxDependencyPresent()
    {
        int version = PxTopLevelFunctions.getPHYSICS_VERSION();

        require(version > 0, "PhysX JNI version constant must be positive");
    }


    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
