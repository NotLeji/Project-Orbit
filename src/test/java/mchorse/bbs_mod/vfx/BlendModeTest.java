package mchorse.bbs_mod.vfx;

import mchorse.bbs_mod.vfx.forms.BlendMode;
import mchorse.bbs_mod.vfx.forms.BlendModeKeyframeFactory;
import mchorse.bbs_mod.vfx.forms.IBlendBone;

/**
 * Standalone verification checks for {@link BlendMode} and {@link BlendModeKeyframeFactory}.
 */
public class BlendModeTest
{
    public static void main(String[] args)
    {
        check(BlendMode.byIndex(0) == BlendMode.NORMAL, "index 0 normal");
        check(BlendMode.byIndex(BlendMode.ADD.ordinal()) == BlendMode.ADD, "add ordinal");
        check(BlendMode.byIndex(-1) == BlendMode.NORMAL, "negative clamps to normal");
        check(BlendMode.byIndex(9999) == BlendMode.NORMAL, "high clamps to normal");

        check(BlendMode.values().length == BlendMode.DISPLAY_NAMES.size(), "display names count");
        check("Normal".equals(BlendMode.DISPLAY_NAMES.get(0)), "display 0 Normal");
        check("Add".equals(BlendMode.DISPLAY_NAMES.get(1)), "display 1 Add");

        for (int i = 0; i < BlendMode.values().length; i++)
        {
            check(BlendMode.values()[i].display.equals(BlendMode.DISPLAY_NAMES.get(i)), "display order " + i);
        }

        check(BlendMode.NORMAL.fixedFunction && BlendMode.ADD.fixedFunction && BlendMode.SCREEN.fixedFunction, "fixed func");
        check(BlendMode.MULTIPLY.fixedFunction && BlendMode.DARKEN.fixedFunction && BlendMode.LIGHTEN.fixedFunction, "fixed func 2");
        check(!BlendMode.OVERLAY.fixedFunction && !BlendMode.DIFFERENCE.fixedFunction, "shader modes");

        BlendModeKeyframeFactory factory = new BlendModeKeyframeFactory();

        check(Integer.valueOf(BlendMode.ADD.ordinal()).equals(
            factory.interpolate(BlendMode.NORMAL.ordinal(), BlendMode.ADD.ordinal(), BlendMode.MULTIPLY.ordinal(), BlendMode.SCREEN.ordinal(), null, 0.5F)),
            "blend mode steps left");
        check("xavin$whole".equals(IBlendBone.WHOLE_BONE), "legacy WHOLE_BONE sentinel");

        System.out.println("BlendModeTest passed");
    }


    private static void check(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
