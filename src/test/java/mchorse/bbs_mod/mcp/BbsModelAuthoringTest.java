package mchorse.bbs_mod.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.CubeFace;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.data.model.ModelUV;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.values.ValueModelTransformationMode;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.mcp.tools.BbsAnimationMcpTools;
import mchorse.bbs_mod.mcp.tools.BbsProjectExtraTools;
import mchorse.bbs_mod.mcp.tools.BbsModelAuthoring;
import mchorse.bbs_mod.mcp.tools.McpToolHelpers;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.categories.Categories;
import mchorse.bbs_mod.utils.resources.Pixels;
import net.minecraft.client.render.model.json.ModelTransformationMode;

import java.util.ArrayList;
import java.util.List;

/**
 * Headless verification suite for Issue #69 (bbs_form fixes, category expansion)
 * and Issue #70 (BbsModelAuthoring CRUD, UV auto-pack, texture painting, mesh/animation round-trip).
 */
public class BbsModelAuthoringTest
{
    public static void main(String[] args) throws Exception
    {
        testIssue69NullSafeDataAndStrictFormPath();
        testIssue69EnumValidation();
        testIssue69InspectAndCategoryAutoExpand();
        testIssue70BoneAndCubeCrudAndMirror();
        testIssue70MeshOriginRoundTrip();
        testIssue70UvAliasesAutoPackAndPaint();
        testIssue70AnimationSerializationRoundTrip();
        testIssue70BatchOps();

        System.out.println("BbsModelAuthoringTest PASSED (all Issue #69 and #70 checks)");
    }


    private static void testIssue69NullSafeDataAndStrictFormPath()
    {
        if (!"null".equals(McpToolHelpers.dataToString(null)))
        {
            throw new AssertionError("Expected null BaseType to serialize as 'null'");
        }

        ModelForm root = new ModelForm();
        root.model.set("steve");

        if (McpToolHelpers.resolveForm(root, "") != root)
        {
            throw new AssertionError("Expected empty formPath to return root form");
        }

        boolean threw = false;

        try
        {
            McpToolHelpers.resolveForm(root, "0");
        }
        catch (IllegalArgumentException expected)
        {
            threw = true;
        }

        if (!threw)
        {
            throw new AssertionError("Expected unresolved numeric formPath '0' on empty parts to throw instead of returning parent form");
        }
    }


    private static void testIssue69EnumValidation()
    {
        /* Attach ValueModelTransformationMode directly to avoid ItemStack.EMPTY Bootstrap in bare JVM. */
        ModelForm host = new ModelForm();
        ValueModelTransformationMode mode = new ValueModelTransformationMode("modelTransform", ModelTransformationMode.NONE);
        host.add(mode);

        List<String> valid = BbsAnimationMcpTools.getValidEnumValues(mode);

        if (valid == null || !valid.contains("thirdperson_righthand"))
        {
            throw new AssertionError("Expected ValueModelTransformationMode to expose valid enum values");
        }

        BbsAnimationMcpTools.applySingleProperty(host, "modelTransform", new JsonPrimitive("thirdperson_righthand"));

        if (mode.get() != ModelTransformationMode.THIRD_PERSON_RIGHT_HAND)
        {
            throw new AssertionError("Expected modelTransform to be THIRD_PERSON_RIGHT_HAND");
        }

        boolean threw = false;

        try
        {
            BbsAnimationMcpTools.applySingleProperty(host, "modelTransform", new JsonPrimitive("THIRD_PERSON_RIGHT_HAND"));
        }
        catch (IllegalArgumentException expected)
        {
            threw = expected.getMessage().contains("thirdperson_righthand");
        }

        if (!threw)
        {
            throw new AssertionError("Expected invalid enum string to throw with valid values list");
        }
    }


    private static void testIssue69InspectAndCategoryAutoExpand()
    {
        /* Verify every BaseValue on a fresh ModelForm (including null ValueData collision/body/texture) serializes without NPE. */
        ModelForm mf = new ModelForm();
        mf.model.set("steve");
        boolean sawNull = false;

        for (BaseValue value : mf.getAll())
        {
            if (value.toData() == null)
            {
                sawNull = true;
            }

            String serialized = McpToolHelpers.dataToString(value.toData());

            if (serialized == null)
            {
                throw new AssertionError("dataToString must never return null for property " + value.getId());
            }
        }

        if (!sawNull)
        {
            throw new AssertionError("Expected at least one null-data BaseValue on fresh ModelForm");
        }

        /* Verify auto-created categories default to expanded=true across ancestor chain. */
        Categories categories = new Categories("character_categories");
        BbsProjectExtraTools.ensureAndExpandCategory(categories, "Army/Squad");

        if (!categories.isExpanded("Army") || !categories.isExpanded("Army/Squad"))
        {
            throw new AssertionError("Expected newly created category and ancestors to default to expanded=true");
        }
    }


    private static void testIssue70BoneAndCubeCrudAndMirror()
    {
        MolangParser parser = new MolangParser();
        Model model = new Model(parser);
        model.textureWidth = 64;
        model.textureHeight = 64;
        Animations anims = new Animations(parser);
        List<String[]> renames = new ArrayList<>();

        JsonObject addRoot = new JsonObject();
        addRoot.addProperty("bone", "root");
        addRoot.add("pivot", vec3(0F, 8F, 0F));
        BbsModelAuthoring.addBone(model, addRoot);

        JsonObject addArm = new JsonObject();
        addArm.addProperty("bone", "arm_l");
        addArm.addProperty("parent", "root");
        addArm.add("pivot", vec3(4F, 12F, 0F));
        BbsModelAuthoring.addBone(model, addArm);

        /* Cycle rejection on reparent */
        boolean cycleRejected = false;

        try
        {
            JsonObject badReparent = new JsonObject();
            badReparent.addProperty("bone", "root");
            badReparent.addProperty("parent", "arm_l");
            BbsModelAuthoring.reparentBone(model, badReparent);
        }
        catch (IllegalArgumentException expected)
        {
            cycleRejected = true;
        }

        if (!cycleRejected)
        {
            throw new AssertionError("Expected reparent into own descendant to fail");
        }

        /* Add cube + mirrorX duplicate */
        JsonObject addCube = new JsonObject();
        addCube.addProperty("bone", "arm_l");
        addCube.addProperty("name", "left_sleeve");
        addCube.add("origin", vec3(2F, 6F, -2F));
        addCube.add("size", vec3(4F, 10F, 4F));
        BbsModelAuthoring.addCube(model, addCube);

        JsonObject dupCube = new JsonObject();
        dupCube.addProperty("bone", "arm_l");
        dupCube.addProperty("cubeName", "left_sleeve");
        dupCube.addProperty("mirrorX", true);
        dupCube.addProperty("name", "right_sleeve");
        BbsModelAuthoring.duplicateCube(model, dupCube);

        ModelCube mirrored = model.getGroup("arm_l").cubes.get(1);

        if (Math.abs(mirrored.origin.x - (-6F)) > 0.001F)
        {
            throw new AssertionError("Expected mirrorX origin.x == -6, got " + mirrored.origin.x);
        }

        /* Rename bone cascades */
        JsonObject renameArgs = new JsonObject();
        renameArgs.addProperty("bone", "arm_l");
        renameArgs.addProperty("rename", "arms");
        BbsModelAuthoring.setBone(model, anims, renameArgs, renames);

        if (model.getGroup("arms") == null || model.getGroup("arm_l") != null || renames.size() != 1)
        {
            throw new AssertionError("Expected bone rename to update group and record rename pair");
        }
    }


    private static void testIssue70MeshOriginRoundTrip()
    {
        MolangParser parser = new MolangParser();
        Model model = new Model(parser);
        model.textureWidth = 64;
        model.textureHeight = 64;

        JsonObject addRoot = new JsonObject();
        addRoot.addProperty("bone", "mesh_bone");
        BbsModelAuthoring.addBone(model, addRoot);

        JsonObject meshArgs = new JsonObject();
        meshArgs.addProperty("bone", "mesh_bone");
        meshArgs.add("origin", vec3(10F, 20F, 30F));
        JsonArray verts = new JsonArray();
        verts.add(0F); verts.add(0F); verts.add(0F);
        verts.add(4F); verts.add(0F); verts.add(0F);
        verts.add(2F); verts.add(6F); verts.add(0F);
        meshArgs.add("vertices", verts);
        JsonArray uvs = new JsonArray();
        uvs.add(0F); uvs.add(0F);
        uvs.add(1F); uvs.add(0F);
        uvs.add(0.5F); uvs.add(1F);
        meshArgs.add("uvs", uvs);

        BbsModelAuthoring.addMesh(model, meshArgs);

        ModelMesh original = model.getGroup("mesh_bone").meshes.get(0);
        MapType saved = original.toData();
        ModelMesh reloaded = new ModelMesh();
        reloaded.fromData(saved);

        if (Math.abs(reloaded.baseData.vertices.get(0).x - 10F) > 0.001F
            || Math.abs(reloaded.baseData.vertices.get(1).x - 14F) > 0.001F)
        {
            throw new AssertionError("ModelMesh origin double-shifted on round-trip: " + reloaded.baseData.vertices.get(0));
        }
    }


    private static void testIssue70UvAliasesAutoPackAndPaint()
    {
        if (BbsModelAuthoring.parseFace("north") != CubeFace.FRONT
            || BbsModelAuthoring.parseFace("up") != CubeFace.TOP
            || BbsModelAuthoring.parseFace("east") != CubeFace.RIGHT)
        {
            throw new AssertionError("Expected Blockbench/Bedrock face aliases to map cleanly to CubeFace");
        }

        MolangParser parser = new MolangParser();
        Model model = new Model(parser);
        model.textureWidth = 32;
        model.textureHeight = 32;

        JsonObject root = new JsonObject();
        root.addProperty("bone", "body");
        BbsModelAuthoring.addBone(model, root);

        for (int i = 0; i < 8; i++)
        {
            JsonObject cube = new JsonObject();
            cube.addProperty("bone", "body");
            cube.add("origin", vec3(i * 4F, 0F, 0F));
            cube.add("size", vec3(6F, 8F, 6F));
            BbsModelAuthoring.addCube(model, cube);
        }

        JsonObject packArgs = new JsonObject();
        packArgs.addProperty("padding", 1);
        packArgs.addProperty("autoResize", true);
        JsonObject packed = BbsModelAuthoring.autoPackUvs(model, packArgs);

        if (packed.get("packedCubes").getAsInt() != 8 || model.textureWidth < 64)
        {
            throw new AssertionError("Expected autoPackUvs to pack all 8 cubes and auto-resize atlas");
        }

        /* Verify zero overlap between packed cube UV bounding boxes */
        List<int[]> boxes = new ArrayList<>();

        for (ModelCube cube : model.getGroup("body").cubes)
        {
            float minX = Float.POSITIVE_INFINITY;
            float minY = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY;
            float maxY = Float.NEGATIVE_INFINITY;

            for (CubeFace face : CubeFace.values())
            {
                ModelUV uv = cube.getUV(face);
                minX = Math.min(minX, Math.min(uv.sx(), uv.ex()));
                minY = Math.min(minY, Math.min(uv.sy(), uv.ey()));
                maxX = Math.max(maxX, Math.max(uv.sx(), uv.ex()));
                maxY = Math.max(maxY, Math.max(uv.sy(), uv.ey()));
            }

            int[] rect = new int[] {(int) minX, (int) minY, (int) maxX, (int) maxY};

            for (int[] other : boxes)
            {
                boolean overlap = rect[0] < other[2] && rect[2] > other[0] && rect[1] < other[3] && rect[3] > other[1];

                if (overlap)
                {
                    throw new AssertionError("Detected overlapping packed UV boxes");
                }
            }

            boxes.add(rect);
        }

        Pixels template = BbsModelAuthoring.renderUvTemplate(model);
        Pixels painted = null;

        try
        {
            if (template.width != model.textureWidth || template.height != model.textureHeight)
            {
                throw new AssertionError("UV template dimensions mismatch");
            }

            JsonObject paintArgs = new JsonObject();
            paintArgs.addProperty("clear", true);
            paintArgs.addProperty("bgColor", "#FF000000");
            JsonArray fills = new JsonArray();
            JsonObject fill = new JsonObject();
            fill.addProperty("bone", "body");
            fill.addProperty("cubeIndex", 0);
            fill.addProperty("color", "#FF00FF00");
            fills.add(fill);
            paintArgs.add("fills", fills);

            painted = BbsModelAuthoring.paintTexture(model, null, paintArgs);
            ModelUV front = model.getGroup("body").cubes.get(0).getUV(CubeFace.FRONT);
            int px = (int) Math.min(front.sx(), front.ex()) + 1;
            int py = (int) Math.min(front.sy(), front.ey()) + 1;

            if (painted.getColor(px, py).g < 0.9F)
            {
                throw new AssertionError("Expected UV-aligned fill to paint green inside cube 0 front face");
            }
        }
        finally
        {
            template.delete();

            if (painted != null)
            {
                painted.delete();
            }
        }
    }


    private static void testIssue70AnimationSerializationRoundTrip()
    {
        MolangParser parser = new MolangParser();
        Animations anims = new Animations(parser);

        JsonObject createArgs = new JsonObject();
        createArgs.addProperty("name", "swing");
        createArgs.addProperty("durationTicks", 40);
        BbsModelAuthoring.createAnimation(anims, parser, createArgs);

        JsonObject kfArgs = new JsonObject();
        kfArgs.addProperty("name", "swing");
        kfArgs.addProperty("bone", "blade");
        JsonArray entries = new JsonArray();
        JsonObject e0 = new JsonObject();
        e0.addProperty("tick", 0);
        e0.addProperty("interp", "easeInOutCubic");
        e0.add("rotate", vec3(0F, 0F, 0F));
        entries.add(e0);
        JsonObject e1 = new JsonObject();
        e1.addProperty("tick", 20);
        e1.addProperty("interp", "linear");
        e1.add("rotate", vec3(45F, 0F, 0F));
        e1.add("translate", vec3(0F, 2F, 0F));
        entries.add(e1);
        kfArgs.add("entries", entries);

        BbsModelAuthoring.setAnimationKeyframes(anims, parser, kfArgs);

        MapType serialized = anims.toData();
        Animations reloaded = new Animations(parser);
        reloaded.fromData(serialized);

        Animation swing = reloaded.get("swing");

        if (swing == null || swing.getLengthInTicks() != 40)
        {
            throw new AssertionError("Expected swing animation with duration 40 ticks after round-trip");
        }

        AnimationPart blade = swing.parts.get("blade");

        if (blade == null || blade.rx.getKeyframes().size() != 2 || blade.y.getKeyframes().size() != 1)
        {
            throw new AssertionError("Expected AnimationPart keyframes to round-trip losslessly");
        }

        if (Math.abs(blade.rx.getKeyframes().get(1).getValue().get() - 45D) > 0.001D)
        {
            throw new AssertionError("Expected second rx keyframe value 45.0");
        }
    }


    private static void testIssue70BatchOps()
    {
        MolangParser parser = new MolangParser();
        Model model = new Model(parser);
        model.textureWidth = 64;
        model.textureHeight = 64;
        Animations anims = new Animations(parser);

        JsonArray ops = new JsonArray();
        JsonObject op1 = new JsonObject();
        op1.addProperty("op", "bone_add");
        op1.addProperty("bone", "sword");
        ops.add(op1);

        JsonObject op2 = new JsonObject();
        op2.addProperty("op", "cube_add");
        op2.addProperty("bone", "sword");
        op2.addProperty("name", "blade");
        op2.add("origin", vec3(-1F, 4F, -0.5F));
        op2.add("size", vec3(2F, 16F, 1F));
        ops.add(op2);

        JsonObject op3 = new JsonObject();
        op3.addProperty("op", "uv_auto_pack");
        ops.add(op3);

        JsonObject op4 = new JsonObject();
        op4.addProperty("op", "anim_create");
        op4.addProperty("name", "idle");
        op4.addProperty("duration", 1.5D);
        ops.add(op4);

        JsonObject res = BbsModelAuthoring.applyBatchOps(model, anims, parser, ops, new ArrayList<>());

        if (res.get("applied").getAsInt() != 4
            || !res.get("touchedAnimations").getAsBoolean()
            || model.getGroup("sword") == null
            || model.getGroup("sword").cubes.size() != 1
            || anims.get("idle") == null)
        {
            throw new AssertionError("Expected batch_edit to apply all 4 ops cleanly");
        }
    }


    private static JsonArray vec3(float x, float y, float z)
    {
        JsonArray arr = new JsonArray();
        arr.add(x);
        arr.add(y);
        arr.add(z);

        return arr;
    }
}
