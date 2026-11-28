package mchorse.bbs_mod.obj;

import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.model.loaders.CubicModelLoader;
import mchorse.bbs_mod.data.types.MapType;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

/**
 * Standalone headless checks for OBJ/MTL transparency parsing, MTS {@code translucent*}
 * defaults, and {@link ModelMesh#alpha} serialization.
 */
public class ObjTransparencyTest
{
    public static void main(String[] args) throws Exception
    {
        testMtlAlphaParsing();
        testMeshAlphaResolution();
        testModelMeshSerialization();

        System.out.println("ObjTransparencyTest PASSED");
    }


    private static void testMtlAlphaParsing() throws Exception
    {
        String mtl = ""
            + "# Leading comment and orphan directive before newmtl\n"
            + "d 0.1\n"
            + "\n"
            + "newmtl Body\n"
            + "  Kd 1.0 1.0 1.0\n"
            + "  map_Kd texture.png\n"
            + "\n"
            + "newmtl GlassD\n"
            + "  Kd 0.1 0.1 0.1\n"
            + "  d 0.45\n"
            + "\n"
            + "newmtl GlassHalo\n"
            + "  d -halo 0.3\n"
            + "\n"
            + "newmtl GlassTr\n"
            + "  Tr 0.6\n"
            + "\n"
            + "newmtl ClampedLow\n"
            + "  d -0.5\n"
            + "\n"
            + "newmtl ClampedHigh\n"
            + "  Tr -0.4\n"
            + "\n"
            + "newmtl ExplicitOpaque\n"
            + "  d 1.0\n";

        OBJParser parser = new OBJParser(
            new ByteArrayInputStream(new byte[0]),
            new ByteArrayInputStream(mtl.getBytes(StandardCharsets.UTF_8))
        );

        parser.readMTL();

        OBJMaterial body = parser.materials.get("Body");
        OBJMaterial glassD = parser.materials.get("GlassD");
        OBJMaterial glassHalo = parser.materials.get("GlassHalo");
        OBJMaterial glassTr = parser.materials.get("GlassTr");
        OBJMaterial clampedLow = parser.materials.get("ClampedLow");
        OBJMaterial clampedHigh = parser.materials.get("ClampedHigh");
        OBJMaterial explicitOpaque = parser.materials.get("ExplicitOpaque");

        check(body != null && !body.hasAlpha && approx(body.alpha, 1F), "Material without d/Tr must stay opaque with hasAlpha=false");
        check(glassD != null && glassD.hasAlpha && approx(glassD.alpha, 0.45F), "d directive must parse alpha");
        check(glassHalo != null && glassHalo.hasAlpha && approx(glassHalo.alpha, 0.3F), "d -halo directive must parse alpha");
        check(glassTr != null && glassTr.hasAlpha && approx(glassTr.alpha, 0.4F), "Tr directive must invert transparency to alpha");
        check(clampedLow != null && clampedLow.hasAlpha && approx(clampedLow.alpha, 0F), "Negative d must clamp to 0");
        check(clampedHigh != null && clampedHigh.hasAlpha && approx(clampedHigh.alpha, 1F), "Tr < 0 must clamp alpha to 1");
        check(explicitOpaque != null && explicitOpaque.hasAlpha && approx(explicitOpaque.alpha, 1F), "Explicit d 1.0 must set hasAlpha=true");
    }


    private static void testMeshAlphaResolution()
    {
        OBJMaterial sharedCarMat = new OBJMaterial("car_mat");

        check(approx(CubicModelLoader.resolveMeshAlpha("body", sharedCarMat), 1F), "Opaque group must stay 1.0");
        check(!CubicModelLoader.isTranslucentMesh("body", sharedCarMat), "Opaque group must not be translucent");
        check(approx(CubicModelLoader.resolveMeshAlpha("wheel_fl", sharedCarMat), 1F), "Wheel group must stay 1.0");
        check(!CubicModelLoader.isTranslucentMesh("wheel_fl", sharedCarMat), "Wheel group must not be translucent");

        check(approx(CubicModelLoader.resolveMeshAlpha("translucent", sharedCarMat), 1F), "translucent group without MTL d/Tr must keep 1.0 multiplier for PNG alpha");
        check(CubicModelLoader.isTranslucentMesh("translucent", sharedCarMat), "translucent windshield must be marked translucent");
        check(CubicModelLoader.isTranslucentMesh("translucent_l_door", sharedCarMat), "translucent_l_door must be marked translucent");
        check(CubicModelLoader.isTranslucentMesh("Translucent_Headlight", sharedCarMat), "Case-insensitive translucent prefix must match");
        check(CubicModelLoader.isTranslucentMesh("translucent_r", null), "translucent group with null material must be marked translucent");

        check(approx(CubicModelLoader.resolveEffectiveAlpha(1F, true, true), 1F), "Translucent group with semi-transparent PNG must preserve PNG alpha verbatim");
        check(approx(CubicModelLoader.resolveEffectiveAlpha(1F, true, false), CubicModelLoader.DEFAULT_TRANSLUCENT_ALPHA), "Translucent group with opaque PNG must fall back to default glass alpha");
        check(approx(CubicModelLoader.resolveEffectiveAlpha(0.65F, true, true), 0.65F), "Explicit MTL d must always apply regardless of PNG alpha");
        check(approx(CubicModelLoader.resolveEffectiveAlpha(1F, false, false), 1F), "Opaque group must stay 1.0");

        OBJMaterial customGlass = new OBJMaterial("custom_glass");

        customGlass.alpha = 0.65F;
        customGlass.hasAlpha = true;

        check(approx(CubicModelLoader.resolveMeshAlpha("translucent_f", customGlass), 0.65F), "Explicit MTL d must override translucent* default");
        check(CubicModelLoader.isTranslucentMesh("translucent_f", customGlass), "Explicit MTL d < 1 must mark translucent");
        check(approx(CubicModelLoader.resolveMeshAlpha("window_pane", customGlass), 0.65F), "Explicit MTL d must apply to non-translucent-named groups");
        check(CubicModelLoader.isTranslucentMesh("window_pane", customGlass), "Explicit MTL d < 1 must mark non-translucent-named groups translucent");

        OBJMaterial explicitOpaque = new OBJMaterial("opaque_override");

        explicitOpaque.alpha = 1F;
        explicitOpaque.hasAlpha = true;

        check(approx(CubicModelLoader.resolveMeshAlpha("translucent_tail", explicitOpaque), 1F), "Explicit MTL d 1.0 must stay 1.0");
        check(!CubicModelLoader.isTranslucentMesh("translucent_tail", explicitOpaque), "Explicit MTL d 1.0 must override translucent* to opaque");
    }


    private static void testModelMeshSerialization()
    {
        ModelMesh glass = new ModelMesh();

        glass.material = "car_mat";
        glass.alpha = 0.35F;
        glass.translucent = true;

        MapType data = new MapType();

        glass.toData(data);

        ModelMesh restored = new ModelMesh();

        restored.fromData(data);

        check(approx(restored.alpha, 0.35F), "ModelMesh alpha must survive toData/fromData");
        check(restored.translucent, "ModelMesh translucent flag must survive toData/fromData");
        check("car_mat".equals(restored.material), "ModelMesh material must survive toData/fromData");

        ModelMesh pngGlass = new ModelMesh();

        pngGlass.material = "car_mat";
        pngGlass.translucent = true;

        MapType pngData = new MapType();

        pngGlass.toData(pngData);

        ModelMesh restoredPng = new ModelMesh();

        restoredPng.fromData(pngData);

        check(approx(restoredPng.alpha, 1F), "PNG-alpha translucent mesh must keep alpha 1.0");
        check(restoredPng.translucent, "PNG-alpha translucent mesh must survive toData/fromData");

        ModelMesh legacy = new ModelMesh();

        legacy.fromData(new MapType());

        check(approx(legacy.alpha, 1F), "ModelMesh without alpha key must default to 1.0");
        check(!legacy.translucent, "ModelMesh without translucent key must default to false");
    }


    private static boolean approx(float actual, float expected)
    {
        return Math.abs(actual - expected) < 1.0e-5F;
    }


    private static void check(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
