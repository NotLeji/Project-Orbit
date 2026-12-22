package mchorse.bbs_mod.vfx;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.vfx.forms.SmearProperties;
import mchorse.bbs_mod.vfx.forms.VfxPoseFactories;

/**
 * Standalone verification checks for {@link SmearProperties} and {@link VfxPoseFactories}.
 */
public class SmearPropertiesTest
{
    public static void main(String[] args)
    {
        SmearProperties p = new SmearProperties("test_smear");

        p.enabled.set(true);
        p.count.set(8);
        p.falloff.set(0.75F);
        p.amount.set(2.5F);
        p.manual.set(true);
        p.manualX.set(1.2F);
        p.manualY.set(3.4F);
        p.manualZ.set(5.6F);

        MapType data = (MapType) p.toData();
        SmearProperties restored = new SmearProperties("test_smear");

        restored.fromData(data);

        check(restored.enabled.get(), "enabled roundtrip");
        check(restored.count.get() == 8, "count roundtrip");
        check(Math.abs(restored.falloff.get() - 0.75F) < 1e-5F, "falloff roundtrip");
        check(Math.abs(restored.amount.get() - 2.5F) < 1e-5F, "amount roundtrip");
        check(restored.manual.get(), "manual roundtrip");
        check(Math.abs(restored.manualX.get() - 1.2F) < 1e-5F, "manualX roundtrip");
        check(Math.abs(restored.manualY.get() - 3.4F) < 1e-5F, "manualY roundtrip");
        check(Math.abs(restored.manualZ.get() - 5.6F) < 1e-5F, "manualZ roundtrip");

        check(VfxPoseFactories.SMEAR != null && VfxPoseFactories.LINES != null && VfxPoseFactories.FORM_SMEAR != null, "factories present");
        check(VfxPoseFactories.SMEAR != VfxPoseFactories.LINES, "smear != lines");
        check(VfxPoseFactories.SMEAR != VfxPoseFactories.FORM_SMEAR, "smear != form_smear");
        check(VfxPoseFactories.LINES != VfxPoseFactories.FORM_SMEAR, "lines != form_smear");

        System.out.println("SmearPropertiesTest passed");
    }


    private static void check(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
