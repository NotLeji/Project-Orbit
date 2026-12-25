package mchorse.bbs_mod.film;

import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.vfx.forms.DestructionBoxForm;
import sun.misc.Unsafe;

import java.lang.reflect.Field;

/**
 * Headless verification of large model, replay, and ModelBlock frustum culling bounds (#105).
 */
public class CullingBoundsTest
{
    private static int failures;


    public static void main(String[] args) throws Exception
    {
        testScaledModelCullingRadius();
        testNestedBodyPartCullingRadius();
        testExceedsUnitBlock();

        if (failures > 0)
        {
            throw new AssertionError(failures + " culling bounds checks failed");
        }

        System.out.println("CullingBoundsTest: all checks passed!");
    }


    private static void testScaledModelCullingRadius()
    {
        ModelForm scaled = new ModelForm();

        scaled.transform.get().scale.set(10F, 10F, 10F);

        double radius = BaseProjectController.computeCullingRadius(scaled);

        check(radius >= 320D, "10x scaled ModelForm must expand culling radius to >= 320 (got " + radius + ")");
    }


    private static void testNestedBodyPartCullingRadius() throws Exception
    {
        ModelForm root = new ModelForm();
        ModelForm child = new ModelForm();
        BodyPart part = allocateBodyPart(child, 40F, 0F, 0F);

        root.parts.addBodyPart(part);

        double radius = BaseProjectController.computeCullingRadius(root);

        check(radius >= 72D, "Nested BodyPart translated 40 blocks away must expand culling radius to >= 72 (got " + radius + ")");
    }


    private static void testExceedsUnitBlock() throws Exception
    {
        ModelForm scaled = new ModelForm();

        scaled.transform.get().scale.set(5F, 5F, 5F);

        BillboardForm billboard = new BillboardForm();
        StructureForm structure = new StructureForm();
        DestructionBoxForm destruction = new DestructionBoxForm();

        ModelForm withPart = new ModelForm();
        BodyPart part = allocateBodyPart(new BillboardForm(), 0F, 0F, 0F);

        withPart.parts.addBodyPart(part);

        check(!ModelBlockEntityRenderer.exceedsUnitBlock(null), "Null form does not exceed unit block");
        check(ModelBlockEntityRenderer.exceedsUnitBlock(scaled), "Scaled ModelForm exceeds unit block");
        check(ModelBlockEntityRenderer.exceedsUnitBlock(billboard), "BillboardForm exceeds unit block");
        check(ModelBlockEntityRenderer.exceedsUnitBlock(structure), "StructureForm exceeds unit block");
        check(ModelBlockEntityRenderer.exceedsUnitBlock(destruction), "DestructionBoxForm exceeds unit block");
        check(ModelBlockEntityRenderer.exceedsUnitBlock(withPart), "Form with nested BodyPart exceeds unit block");
    }


    private static BodyPart allocateBodyPart(Form child, float tx, float ty, float tz) throws Exception
    {
        Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");

        unsafeField.setAccessible(true);

        Unsafe unsafe = (Unsafe) unsafeField.get(null);
        BodyPart part = (BodyPart) unsafe.allocateInstance(BodyPart.class);

        Field formField = BodyPart.class.getDeclaredField("form");

        formField.setAccessible(true);
        formField.set(part, child);

        Transform transform = new Transform();

        transform.translate.set(tx, ty, tz);

        Field transformField = BodyPart.class.getDeclaredField("transform");

        transformField.setAccessible(true);
        transformField.set(part, new ValueTransform("transform", transform));

        return part;
    }


    private static void check(boolean condition, String description)
    {
        if (!condition)
        {
            failures += 1;
            System.err.println("FAIL: " + description);
        }
        else
        {
            System.out.println("PASS: " + description);
        }
    }
}
