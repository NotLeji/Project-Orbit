package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.forms.renderers.mob.MobModelResolver;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseApplier;
import mchorse.bbs_mod.forms.renderers.mob.MobRig;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.SinglePartEntityModel;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Headless verification of non-living mob model resolution, posing, and restore (#104).
 */
public class MobNonLivingPoseTest
{
    private static int failures;


    public static void main(String[] args) throws Exception
    {
        testSyntheticMinecartPoseAndRestore();
        testReflectiveNonLivingModelResolver();

        if (failures > 0)
        {
            throw new AssertionError(failures + " non-living mob pose checks failed");
        }

        System.out.println("MobNonLivingPoseTest: all checks passed!");
    }


    private static void testSyntheticMinecartPoseAndRestore() throws Exception
    {
        ModelPart bottom = emptyPart(0F, 4F, 0F);
        ModelPart front = emptyPart(0F, 4F, -8F);
        ModelPart back = emptyPart(0F, 4F, 8F);
        ModelPart left = emptyPart(-8F, 4F, 0F);
        ModelPart right = emptyPart(8F, 4F, 0F);
        ModelPart contents = emptyPart(0F, 2F, 0F);

        Map<String, ModelPart> parts = new LinkedHashMap<>();

        parts.put("bottom", bottom);
        parts.put("front", front);
        parts.put("back", back);
        parts.put("left", left);
        parts.put("right", right);
        parts.put("contents", contents);

        MobRig rig = allocateSyntheticRig(parts);
        List<String> keys = rig.getGroupKeysInHierarchyOrder();

        check(keys.contains("bottom") && keys.contains("front") && keys.contains("contents"), "Synthetic Minecart rig exposes bottom, front, and contents bones");

        Pose pose = new Pose();
        PoseTransform bottomPose = pose.getOrCreate("bottom");

        bottomPose.translate.set(2F, 3F, -1F);
        bottomPose.rotate.set(0.5F, 0.25F, -0.1F);
        bottomPose.scale.set(1.5F, 2.0F, 0.5F);

        Map<ModelPart, Transform> saved = new IdentityHashMap<>();

        MobPoseApplier.apply(rig, pose, saved);

        check(Math.abs(bottom.pivotX - 2F) < 0.001F && Math.abs(bottom.pivotY - 7F) < 0.001F, "MobPoseApplier translates Minecart bottom pivot");
        check(Math.abs(bottom.pitch - 0.5F) < 0.001F && Math.abs(bottom.yaw - 0.25F) < 0.001F, "MobPoseApplier rotates Minecart bottom");
        check(Math.abs(bottom.xScale - 1.5F) < 0.001F && Math.abs(bottom.yScale - 2.0F) < 0.001F, "MobPoseApplier scales Minecart bottom");

        MobPoseApplier.restore(saved);

        check(Math.abs(bottom.pivotX - 0F) < 0.001F && Math.abs(bottom.pivotY - 4F) < 0.001F && Math.abs(bottom.pivotZ - 0F) < 0.001F, "MobPoseApplier.restore resets Minecart bottom pivot");
        check(Math.abs(bottom.pitch) < 0.001F && Math.abs(bottom.yaw) < 0.001F && Math.abs(bottom.roll) < 0.001F, "MobPoseApplier.restore resets Minecart bottom rotation");
        check(Math.abs(bottom.xScale - 1F) < 0.001F && Math.abs(bottom.yScale - 1F) < 0.001F && Math.abs(bottom.zScale - 1F) < 0.001F, "MobPoseApplier.restore resets Minecart bottom scale");
    }


    private static void testReflectiveNonLivingModelResolver() throws Exception
    {
        ModelPart root = new ModelPart(Collections.emptyList(), Collections.singletonMap("body", emptyPart(0F, 0F, 0F)));
        EntityModel<Entity> model = new SyntheticMinecartModel(root);

        Unsafe unsafe = getUnsafe();
        SyntheticNonLivingRenderer renderer = (SyntheticNonLivingRenderer) unsafe.allocateInstance(SyntheticNonLivingRenderer.class);

        renderer.model = model;

        EntityModel<?> resolved = MobModelResolver.resolveModel(renderer, null);

        check(resolved == model, "MobModelResolver resolves EntityModel field from non-living EntityRenderer");
        check(MobModelResolver.resolveModel(null, null) == null, "MobModelResolver returns null safely for null renderer");
    }


    private static MobRig allocateSyntheticRig(Map<String, ModelPart> parts) throws Exception
    {
        Unsafe unsafe = getUnsafe();
        MobRig rig = (MobRig) unsafe.allocateInstance(MobRig.class);

        List<ModelPart> ordered = new ArrayList<>();
        Map<ModelPart, Integer> indices = new IdentityHashMap<>();
        Map<ModelPart, String> names = new IdentityHashMap<>();
        Map<String, ModelPart> byName = new LinkedHashMap<>();
        Map<String, String> parents = new LinkedHashMap<>();
        Map<String, List<String>> children = new LinkedHashMap<>();
        List<String> roots = new ArrayList<>();
        Map<String, String> legacyNames = new LinkedHashMap<>();

        int index = 0;

        for (Map.Entry<String, ModelPart> entry : parts.entrySet())
        {
            String name = entry.getKey();
            ModelPart part = entry.getValue();

            ordered.add(part);
            indices.put(part, index++);
            names.put(part, name);
            byName.put(name, part);
            children.put(name, Collections.emptyList());
            roots.add(name);
        }

        setField(rig, "ordered", ordered);
        setField(rig, "indices", indices);
        setField(rig, "names", names);
        setField(rig, "byName", byName);
        setField(rig, "parents", parents);
        setField(rig, "children", children);
        setField(rig, "roots", roots);
        setField(rig, "legacyNames", legacyNames);

        return rig;
    }


    private static void setField(Object target, String fieldName, Object value) throws Exception
    {
        Field field = MobRig.class.getDeclaredField(fieldName);

        field.setAccessible(true);
        field.set(target, value);
    }


    private static Unsafe getUnsafe() throws Exception
    {
        Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");

        unsafeField.setAccessible(true);

        return (Unsafe) unsafeField.get(null);
    }


    private static ModelPart emptyPart(float px, float py, float pz)
    {
        ModelPart part = new ModelPart(Collections.emptyList(), Collections.emptyMap());

        part.setPivot(px, py, pz);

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


    private static class SyntheticMinecartModel extends SinglePartEntityModel<Entity>
    {
        private final ModelPart root;


        SyntheticMinecartModel(ModelPart root)
        {
            this.root = root;
        }


        @Override
        public ModelPart getPart()
        {
            return this.root;
        }


        @Override
        public void setAngles(Entity entity, float limbAngle, float limbDistance, float animationProgress, float headYaw, float headPitch)
        {}
    }


    private static class SyntheticNonLivingRenderer extends EntityRenderer<Entity>
    {
        protected EntityModel<Entity> model;


        SyntheticNonLivingRenderer()
        {
            super(null);
        }


        @Override
        public Identifier getTexture(Entity entity)
        {
            return null;
        }
    }
}
