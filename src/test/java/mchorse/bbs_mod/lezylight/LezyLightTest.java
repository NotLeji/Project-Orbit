package mchorse.bbs_mod.lezylight;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.forms.FormArchitect;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.lights.AmbientLightForm;
import mchorse.bbs_mod.forms.forms.lights.AreaLightForm;
import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.forms.forms.lights.PointLightForm;
import mchorse.bbs_mod.forms.forms.lights.SpotLightForm;
import mchorse.bbs_mod.forms.forms.lights.values.LightAir;
import mchorse.bbs_mod.forms.forms.lights.values.LightBarn;
import mchorse.bbs_mod.forms.forms.lights.values.LightFactories;
import mchorse.bbs_mod.forms.forms.lights.values.LightStyle;
import mchorse.bbs_mod.forms.forms.lights.values.LightToon;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToLongFunction;

/**
 * Headless Part 1 verification for LezyLight core model, registry, forms, presets, icons, and 1.21.1 transforms.
 */
public class LezyLightTest
{
    public static void main(String[] args) throws Exception
    {
        testBlackbodyAndEffectiveColor();
        testRegistryLifecycleAndGhostPruning();
        testFormsSerializationAndFactories();
        testValueGroupRemovalClearsLight();

        if (hasClientClasses())
        {
            testModelBlockTransform();
            testClientIconsKeysAndPresets();
            testShadowMapperUsesCube();
            testLightScreenRect();
            testShaderConstantsParity();
            testPackPatcherPart3();
            testStep1IdleBypassesPart4();
            testStep3ShadowCachingAndSettingsPart4();
            testStep4ClusterGridPart4();
            testPart4ReviewRegressions();
            testToonDepthGateAndPhase1();
            testShadowBudgetPhase2();
            testTimeSlicingPhase3();
            testAutoSplitPhase4();
            testEffectBudgetsPhase5();
        }

        System.out.println("LezyLightTest: all checks passed!");
    }


    private static void testBlackbodyAndEffectiveColor()
    {
        Color warm = LightForm.blackbody(1900F);
        Color day = LightForm.blackbody(5600F);
        Color cool = LightForm.blackbody(15000F);

        check(warm.r > warm.g && warm.g >= warm.b, "1900K blackbody must be warm (R > G >= B)");
        check(day.r > 0.8F && day.g > 0.8F && day.b > 0.8F, "5600K blackbody must be near-white");
        check(cool.b >= cool.r, "15000K blackbody must be cool (B >= R)");

        PointLightForm form = new PointLightForm();

        form.color.set(new Color(0.5F, 0.8F, 1F, 1F));
        form.useTemperature.set(false);
        checkNear(form.effectiveColor().r, 0.5F, "RGB mode returns direct color.r");

        form.useTemperature.set(true);
        form.temperature.set(1900F);
        Color tinted = form.effectiveColor();

        checkNear(tinted.r, warm.r * 0.5F, "Temperature mode multiplies blackbody by tint.r");
        checkNear(tinted.g, warm.g * 0.8F, "Temperature mode multiplies blackbody by tint.g");
    }


    private static void testRegistryLifecycleAndGhostPruning()
    {
        LightRegistry.clearAllPersisted();

        for (int i = 0; i < 4; i++)
        {
            LightRegistry.beginFrame();
        }

        Light anonymous = LightRegistry.submit();

        check(anonymous != null, "Pool must yield anonymous light");
        LightRegistry.discard(anonymous);
        check(LightRegistry.getCount() == 0, "discard() must decrement active count");

        Object keyA = LampKey.ofForm(new Object(), "lamp-a");
        Light first = LightRegistry.submit(keyA);

        check(first != null, "First keyed submit succeeds");
        check(LightRegistry.submit(keyA) == null, "Duplicate keyed submit in same frame returns null");

        first.formId = "lamp-a";
        first.x = 10D;
        first.y = 65D;
        first.z = -4D;

        /* Advance one frame so keyA moves into PERSIST. */
        LightRegistry.beginFrame();
        check(LightRegistry.getPersisted(keyA) != null, "Keyed light must persist across frame");
        check(LightRegistry.getLights().size() == 1, "Persisted light remains visible during grace");

        /* Recreated form with same formId under new key must prune old ghost on next frame. */
        Object keyB = LampKey.ofForm(new Object(), "lamp-a");
        Light recreated = LightRegistry.submit(keyB);

        check(recreated != null, "Recreated key submits cleanly");
        recreated.formId = "lamp-a";
        recreated.x = 15D;
        recreated.y = 65D;
        recreated.z = -4D;
        LightRegistry.beginFrame();

        check(LightRegistry.getPersisted(keyA) == null, "Recreated formId must prune old ghost key");
        check(LightRegistry.getPersisted(keyB) != null, "Recreated key must persist");

        /* Block break kill-cooldown check. */
        BlockPos pos = new BlockPos(3, 70, 8);
        Light blockLight = LightRegistry.submit(LampKey.ofForm(new Object(), "block-lamp"));

        blockLight.sourceBlock = pos;
        LightRegistry.clearPersistedAtBlock(pos);
        check(LightRegistry.isKilled(pos), "Cleared block position enters kill cooldown");
        LightRegistry.clearAllPersisted();
    }


    private static void testFormsSerializationAndFactories()
    {
        LightFactories.register();
        KeyframeFactories.setup();

        check(KeyframeFactories.FACTORIES.get("lezylight:air") == LightFactories.AIR, "AIR factory registered");
        check(KeyframeFactories.FACTORIES.get("lezylight:style") == LightFactories.STYLE, "STYLE factory registered");
        check(KeyframeFactories.FACTORIES.get("lezylight:toon") == LightFactories.TOON, "TOON factory registered");
        check(KeyframeFactories.FACTORIES.get("lezylight:barn") == LightFactories.BARN, "BARN factory registered");

        FormArchitect architect = new FormArchitect();

        architect
            .register(Link.bbs("point_light"), PointLightForm.class, null)
            .register(Link.bbs("spot_light"), SpotLightForm.class, null)
            .register(Link.bbs("area_light"), AreaLightForm.class, null)
            .register(Link.bbs("ambient_light"), AmbientLightForm.class, null);

        PointLightForm point = new PointLightForm();
        point.intensity.set(4.25F);
        point.sourceRadius.set(0.5F);
        roundtripCheck(architect, point, "bbs:point_light", PointLightForm.class);

        SpotLightForm spot = new SpotLightForm();
        spot.angle.set(60F);
        spot.innerAngle.set(25F);
        roundtripCheck(architect, spot, "bbs:spot_light", SpotLightForm.class);

        AreaLightForm area = new AreaLightForm();
        area.shape.set(AreaLightForm.Shape.TUBE.ordinal());
        area.width.set(3.5F);
        area.barn.get().top = 0.4F;
        roundtripCheck(architect, area, "bbs:area_light", AreaLightForm.class);

        AmbientLightForm ambient = new AmbientLightForm();
        ambient.mode.set(AmbientLightForm.Mode.HEMISPHERE.ordinal());
        ambient.sizeX.set(12F);
        roundtripCheck(architect, ambient, "bbs:ambient_light", AmbientLightForm.class);

        LightAir air = new LightAir();
        air.beam = 2.5F;
        air.dust = 0.6F;
        MapType airMap = new MapType();
        air.toData(airMap);
        LightAir airRead = new LightAir();
        airRead.fromData(airMap);
        check(air.equals(airRead), "LightAir roundtrip");

        LightStyle style = new LightStyle();
        style.rim = 1.2F;
        style.outline = 0.8F;
        MapType styleMap = new MapType();
        style.toData(styleMap);
        LightStyle styleRead = new LightStyle();
        styleRead.fromData(styleMap);
        check(style.equals(styleRead), "LightStyle roundtrip");

        LightToon toon = new LightToon();
        toon.enabled = true;
        toon.shadowLevel = 0.35F;
        MapType toonMap = new MapType();
        toon.toData(toonMap);
        LightToon toonRead = new LightToon();
        toonRead.fromData(toonMap);
        check(toon.equals(toonRead), "LightToon roundtrip");

        LightBarn barn = new LightBarn();
        barn.left = 0.5F;
        MapType barnMap = new MapType();
        barn.toData(barnMap);
        LightBarn barnRead = new LightBarn();
        barnRead.fromData(barnMap);
        check(barn.equals(barnRead), "LightBarn roundtrip");
    }


    private static void roundtripCheck(FormArchitect architect, LightForm source, String expectedId, Class<?> expectedType)
    {
        MapType data = valuesToMap(source);
        Link type = architect.getTypeSilent(source);

        data.putString(architect.getTypeKey(), String.valueOf(type));
        check(expectedId.equals(data.getString("id")), "Serialized id must match " + expectedId);

        Form restored = architect.fromData(data);

        check(expectedType.isInstance(restored), "Deserialized form must match " + expectedType.getSimpleName());
        check(valuesToMap(source).equals(valuesToMap(restored)), "Roundtrip data must match for " + expectedId);
    }


    private static MapType valuesToMap(Form form)
    {
        MapType map = new MapType();

        for (BaseValue value : form.getAll())
        {
            map.put(value.getId(), value.toData());
        }

        return map;
    }


    private static void testValueGroupRemovalClearsLight()
    {
        LightRegistry.clearAllPersisted();

        for (int i = 0; i < 4; i++)
        {
            LightRegistry.beginFrame();
        }

        PointLightForm form = new PointLightForm();
        ValueGroup group = new ValueGroup("root");

        form.setId("lamp");
        group.add(form);

        Light light = LightRegistry.submit(form);

        check(light != null, "Light submitted with form key");
        LightRegistry.beginFrame();
        check(LightRegistry.getPersisted(form) != null, "Form key persisted");

        group.remove(form);
        check(LightRegistry.getPersisted(form) == null, "Removing LightForm from ValueGroup clears persisted light");
    }


    private static void testModelBlockTransform() throws Exception
    {
        Class<?> collector = Class.forName("mchorse.bbs_mod.lezylight.collect.FormLightCollector");
        Method apply = collector.getMethod("applyModelBlockTransform", Light.class, Matrix4f.class, Vec3d.class);
        Light light = new Light();
        Matrix4f stack = new Matrix4f().translation(2.5F, -1.0F, 4.25F);
        Vec3d camera = new Vec3d(100D, 65D, -20D);

        apply.invoke(null, light, stack, camera);

        checkNear((float) light.x, 102.5F, "ModelBlock transform adds camera.x + stackOrigin.x");
        checkNear((float) light.y, 64.0F, "ModelBlock transform adds camera.y + stackOrigin.y");
        checkNear((float) light.z, -15.75F, "ModelBlock transform adds camera.z + stackOrigin.z");
    }


    private static void testClientIconsKeysAndPresets() throws Exception
    {
        try (InputStream stream = LezyLightTest.class.getResourceAsStream("/assets/bbs/assets/textures/lezylight/lezylight_icons.png"))
        {
            check(stream != null, "lezylight_icons.png must exist on classpath");
        }

        Class<?> icons = Class.forName("mchorse.bbs_mod.lezylight.LightIcons");
        check(icons.getField("POINT").get(null) != null, "LightIcons.POINT present");
        check(icons.getField("SPOT").get(null) != null, "LightIcons.SPOT present");
        check(icons.getField("AREA").get(null) != null, "LightIcons.AREA present");
        check(icons.getField("AMBIENT").get(null) != null, "LightIcons.AMBIENT present");

        Class<?> keys = Class.forName("mchorse.bbs_mod.lezylight.LightKeys");
        check(keys.getField("POINT_LIGHT").get(null) != null, "LightKeys.POINT_LIGHT present");

        PointLightForm form = new PointLightForm();
        LightToon runtimeToon = new LightToon();

        form.toon.setRuntimeValue(runtimeToon);

        Class<?> presets = Class.forName("mchorse.bbs_mod.lezylight.LightPresets");
        Method apply = presets.getMethod("apply", LightForm.class, String.class);

        apply.invoke(null, form, "anime");
        check(form.toon.getOriginalValue().enabled, "Anime preset enables toon on original value");
        check(form.toon.get().enabled, "Anime preset syncs toon runtime value");
        check("anime".equals(form.preset.get()), "Anime preset records preset id");
    }


    private static void testShadowMapperUsesCube() throws Exception
    {
        Class<?> mapper = Class.forName("mchorse.bbs_mod.lezylight.shadow.ShadowMapper");
        Method usesCube = mapper.getMethod("usesCube", Light.class);

        Light point = new Light();
        point.type = Light.Type.POINT;
        check((Boolean) usesCube.invoke(null, point), "Point light always uses 6-face cube shadow map");

        Light narrowSpot = new Light();
        narrowSpot.type = Light.Type.SPOT;
        narrowSpot.cosOuter = (float) Math.cos(Math.toRadians(30D));
        check(!(Boolean) usesCube.invoke(null, narrowSpot), "Narrow spot uses single-tile frustum shadow map");

        Light wideSpot = new Light();
        wideSpot.type = Light.Type.SPOT;
        wideSpot.cosOuter = (float) Math.cos(Math.toRadians(75D));
        check((Boolean) usesCube.invoke(null, wideSpot), "Wide spot (>120deg) falls back to cube shadow map");
    }


    private static void testLightScreenRect() throws Exception
    {
        Class<?> rect = Class.forName("mchorse.bbs_mod.lezylight.render.LightScreenRect");
        Method compute = rect.getMethod("compute", Light.class, Matrix4f.class, Vec3d.class, int.class, int.class);
        int offscreen = rect.getField("OFFSCREEN").getInt(null);
        int partial = rect.getField("PARTIAL").getInt(null);
        int fullscreen = rect.getField("FULLSCREEN").getInt(null);
        int[] box = (int[]) rect.getField("RECT").get(null);

        Matrix4f viewProj = new Matrix4f()
            .perspective((float) Math.toRadians(70D), 16F / 9F, 0.05F, 256F);
        Vec3d camera = new Vec3d(0D, 0D, 0D);

        Light ambient = new Light();
        ambient.type = Light.Type.AMBIENT;
        check((Integer) compute.invoke(null, ambient, viewProj, camera, 1920, 1080) == fullscreen,
            "Ambient light must classify as FULLSCREEN");

        Light front = new Light();
        front.type = Light.Type.POINT;
        front.x = 0D;
        front.y = 0D;
        front.z = -12D;
        front.range = 2F;
        check((Integer) compute.invoke(null, front, viewProj, camera, 1920, 1080) == partial,
            "Small point light ahead of camera must classify as PARTIAL");
        check(box[2] > 0 && box[3] > 0 && box[0] >= 0 && box[1] >= 0 && box[0] + box[2] <= 1920,
            "Partial scissor box must stay inside viewport bounds");

        Light side = new Light();
        side.type = Light.Type.POINT;
        side.x = 40D;
        side.y = 0D;
        side.z = -10D;
        side.range = 2F;
        check((Integer) compute.invoke(null, side, viewProj, camera, 1920, 1080) == offscreen,
            "Point light outside horizontal frustum must classify as OFFSCREEN");

        Light behind = new Light();
        behind.type = Light.Type.POINT;
        behind.x = 0D;
        behind.y = 0D;
        behind.z = 12D;
        behind.range = 2F;
        check((Integer) compute.invoke(null, behind, viewProj, camera, 1920, 1080) == fullscreen,
            "Box behind near plane (w <= 0) conservatively falls back to FULLSCREEN");

        Light enclosing = new Light();
        enclosing.type = Light.Type.POINT;
        enclosing.x = 0D;
        enclosing.y = 0D;
        enclosing.z = -1D;
        enclosing.range = 5F;
        check((Integer) compute.invoke(null, enclosing, viewProj, camera, 1920, 1080) == fullscreen,
            "Camera inside light range sphere must classify as FULLSCREEN");
    }


    private static void testShaderConstantsParity() throws Exception
    {
        Class<?> atlas = Class.forName("mchorse.bbs_mod.lezylight.shadow.ShadowAtlas");
        int defaultTile = atlas.getField("DEFAULT_TILE_SIZE").getInt(null);
        float near = atlas.getField("NEAR").getFloat(null);

        try (InputStream stream = LezyLightTest.class.getResourceAsStream("/assets/bbs/shaders/include/lezylight_model.glsl"))
        {
            check(stream != null, "lezylight_model.glsl must exist on classpath");
            String glsl = new String(stream.readAllBytes(), StandardCharsets.UTF_8);

            check(glsl.contains("float LEZY_TILE = " + defaultTile + ".0;"),
                "LEZY_TILE default must match ShadowAtlas.DEFAULT_TILE_SIZE");
            check(glsl.contains("const float LEZY_NEAR = " + near + ";"),
                "LEZY_NEAR must match ShadowAtlas.NEAR");
        }
    }


    private static void testStep4ClusterGridPart4() throws Exception
    {
        Class<?> cluster = Class.forName("mchorse.bbs_mod.lezylight.iris.ClusterGridUploader");
        Method begin = cluster.getMethod("begin");
        Method record = cluster.getMethod("record", float.class, float.class, float.class, float.class, int.class);
        Method rasterize = cluster.getMethod("rasterizeForTest", Matrix4f.class, Matrix4f.class);
        Method tileMaskWord = cluster.getMethod("tileWordForTest", int.class, int.class, int.class);

        Matrix4f view = new Matrix4f().identity();
        Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(70D), 16F / 9F, 0.05F, 256F);

        begin.invoke(null);

        for (int i = 0; i < 64; i++)
        {
            if (i == 0)
            {
                record.invoke(null, 0F, 0F, -15F, 2F, i);
            }
            else if (i == 24 || i == 63)
            {
                record.invoke(null, 0F, 0F, -0.5F, 2F, i);
            }
            else
            {
                record.invoke(null, 0F, 0F, 10F, 2F, i);
            }
        }

        rasterize.invoke(null, view, proj);

        int centerBit0 = (Integer) tileMaskWord.invoke(null, 16, 9, 0);
        int cornerBit0 = (Integer) tileMaskWord.invoke(null, 0, 0, 0);
        int farCornerBit1 = (Integer) tileMaskWord.invoke(null, 31, 17, 1);
        int farCornerBit2 = (Integer) tileMaskWord.invoke(null, 31, 17, 2);

        check((centerBit0 & 1) == 1, "Center tile must include light 0 ahead of camera");
        check((cornerBit0 & 1) == 0, "Corner tile (0,0) must cull small light 0 at center");
        check((centerBit0 & 2) == 0 && (cornerBit0 & 2) == 0,
            "Light 1 strictly behind camera must be culled from all tiles");
        check((farCornerBit1 & 1) == 1 && (farCornerBit2 & (1 << 15)) != 0,
            "Near-plane crossing lights must flood all tiles and map bits 24 & 63 into chunks 1 & 2");

        int cornerChunk1 = (Integer) tileMaskWord.invoke(null, 0, 0, 1);
        float floatChunk1 = (float) cornerChunk1;

        check((Math.floor(floatChunk1 / Math.pow(2D, 0)) % 2D) >= 0.5D,
            "24-bit float chunk encoding must decode bit 24 accurately in GLSL");

        Method shouldActivate = cluster.getMethod("shouldActivate", int.class, int.class);

        check(!(Boolean) shouldActivate.invoke(null, 64, LezyLightAPI.OPT_OFF),
            "ClusterGridUploader must stay inactive in OPT_OFF mode");
        check(!(Boolean) shouldActivate.invoke(null, 0, LezyLightAPI.OPT_AUTO),
            "ClusterGridUploader must stay inactive in OPT_AUTO with 0 lights");
        check(!(Boolean) shouldActivate.invoke(null, 5, LezyLightAPI.OPT_AUTO),
            "ClusterGridUploader must stay inactive in OPT_AUTO below 6 lights");
        check((Boolean) shouldActivate.invoke(null, 6, LezyLightAPI.OPT_AUTO),
            "ClusterGridUploader must activate in OPT_AUTO at 6+ lights");
        check((Boolean) shouldActivate.invoke(null, 1, LezyLightAPI.OPT_ON),
            "ClusterGridUploader must activate in OPT_ON at 1+ lights");
        begin.invoke(null);
    }


    private static void testPart4ReviewRegressions() throws Exception
    {
        Class<?> mapper = Class.forName("mchorse.bbs_mod.lezylight.shadow.ShadowMapper");
        Method driftTest = mapper.getMethod("detectCumulativeDriftOnDynamicReuseForTest",
            double.class, int.class);

        check((Boolean) driftTest.invoke(null, 3e-5D, 10),
            "Dynamic reuse of cached static layer must not ratchet cached coords over slow sub-epsilon movement");
    }


    private static void testToonDepthGateAndPhase1() throws Exception
    {
        try (InputStream stream = LezyLightTest.class.getResourceAsStream("/assets/bbs/shaders/lezylight/patches/lezylight_lights.glsl"))
        {
            check(stream != null, "lezylight_lights.glsl must exist on classpath");
            String adapter = new String(stream.readAllBytes(), StandardCharsets.UTF_8);

            check(adapter.contains("lezyCamFwd") && adapter.contains("charViewZ <= fragViewZ + charTol"),
                "Iris celMask must compare character view depth against fragment view depth");
        }

        try (InputStream stream = LezyLightTest.class.getResourceAsStream("/assets/bbs/shaders/core/light_composite.fsh"))
        {
            check(stream != null, "light_composite.fsh must exist on classpath");
            String composite = new String(stream.readAllBytes(), StandardCharsets.UTF_8);

            check(composite.contains("charDist <= fragDist"),
                "Vanilla celMask must compare character distance against fragment distance");
        }

        /* Verify linear view-depth recovery matches JOML perspective projection. */
        Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(70D), 16F / 9F, 0.05F, 256F);
        float zDist = 6.5F;
        Vector4f clip = new Vector4f(0F, 0F, -zDist, 1F);

        proj.transform(clip);

        float charDepth = (clip.z / clip.w) * 0.5F + 0.5F;
        float denom = (2F * charDepth - 1F) + proj.m22();
        float recovered = proj.m32() / denom;

        checkNear(recovered, zDist, "Linear view-depth recovery must match camera distance");

        /* Cached sorted light list check. */
        LightRegistry.clearAllPersisted();

        for (int i = 0; i < 4; i++)
        {
            LightRegistry.beginFrame();
        }

        Light far = LightRegistry.submit();

        far.x = 0D;
        far.y = 0D;
        far.z = -15D;
        far.range = 20F;
        far.intensity = 1F;

        Light near = LightRegistry.submit();

        near.x = 0D;
        near.y = 0D;
        near.z = -3D;
        near.range = 20F;
        near.intensity = 1F;

        List<Light> top1 = LightRegistry.getLights(0D, 0D, 0D, 1);
        List<Light> top2 = LightRegistry.getLights(0D, 0D, 0D, 2);

        check(top1.size() == 1 && top1.get(0) == near, "Top-1 light must be nearest by importance");
        check(top2.size() == 2 && top2.get(0) == near && top2.get(1) == far,
            "Cached sorted list must preserve importance order");
        LightRegistry.clearAllPersisted();

        /* Frustum-sphere culling check. */
        Class<?> mapper = Class.forName("mchorse.bbs_mod.lezylight.shadow.ShadowMapper");
        Method frustumCull = mapper.getMethod("isCulledForTest",
            double.class, double.class, double.class, Matrix4f.class, Light.class);
        Matrix4f viewProj = new Matrix4f().perspective((float) Math.toRadians(70D), 16F / 9F, 0.05F, 256F);

        Light sideOutside = new Light();

        sideOutside.x = 50D;
        sideOutside.y = 0D;
        sideOutside.z = -10D;
        sideOutside.range = 2F;
        check((Boolean) frustumCull.invoke(null, 0D, 0D, 0D, viewProj, sideOutside),
            "Light strictly outside side frustum plane must be culled");

        Light frontInside = new Light();

        frontInside.x = 0D;
        frontInside.y = 0D;
        frontInside.z = -10D;
        frontInside.range = 2F;
        check(!(Boolean) frustumCull.invoke(null, 0D, 0D, 0D, viewProj, frontInside),
            "Light inside frustum must not be culled");

        /* OccluderCache enclosure hysteresis check. */
        Class<?> occluder = Class.forName("mchorse.bbs_mod.lezylight.shadow.OccluderCache");
        Method encloses = occluder.getMethod("encloses",
            int.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class);

        check((Boolean) encloses.invoke(null, 2, 2, 2, 16, 0, 0, 0, 20),
            "Padded volume with r=20 must enclose shifted sphere at (2,2,2) r=16 (dist 3.46 <= 4)");
        check(!(Boolean) encloses.invoke(null, 4, 0, 0, 17, 0, 0, 0, 20),
            "Volume must reject shifted sphere exceeding margin");
    }


    private static void testShadowBudgetPhase2() throws Exception
    {
        int prevPreset = BBSSettings.lezyLightQualityPreset.get();

        try
        {
            BBSSettings.lezyLightQualityPreset.set(0);
            check(LezyLightAPI.shadowBudget() == 4, "Low preset shadow budget must be 4");
            checkNear(LezyLightAPI.pointShadowMaxDistance(), 24F, "Low preset far point distance must be 24");

            BBSSettings.lezyLightQualityPreset.set(1);
            check(LezyLightAPI.shadowBudget() == 8, "Medium preset shadow budget must be 8");
            check(LezyLightAPI.pointShadowMaxDistance() > 1000F, "Medium preset has no far point distance cutoff");

            BBSSettings.lezyLightQualityPreset.set(2);
            check(LezyLightAPI.shadowBudget() == Integer.MAX_VALUE, "High preset shadow budget must be unlimited");
        }
        finally
        {
            BBSSettings.lezyLightQualityPreset.set(prevPreset);
        }

        Class<?> budgetClass = Class.forName("mchorse.bbs_mod.lezylight.shadow.ShadowBudget");
        Method select = budgetClass.getMethod("select",
            List.class, int.class, ToLongFunction.class, Set.class);
        Method reset = budgetClass.getMethod("resetForTest");

        reset.invoke(null);

        List<Light> lights = new ArrayList<>();

        for (int i = 0; i < 20; i++)
        {
            Light l = new Light();

            l.formId = "L" + i;
            lights.add(l);
        }

        ToLongFunction<Light> idFn = l -> Long.parseLong(l.formId.substring(1));
        Set<Long> selected = new HashSet<>();

        select.invoke(null, lights, 8, idFn, selected);
        check(selected.size() == 8, "Budget 8 over 20 lights must select exactly 8");
        check(selected.contains(7L) && !selected.contains(8L), "Initial selection must match top-8 ranks");

        /* Swap rank 7 and rank 8: light 7 at rank 8 (< 8 + 2) must stay shadowed without popping. */
        Collections.swap(lights, 7, 8);
        select.invoke(null, lights, 8, idFn, selected);
        check(selected.size() == 8 && selected.contains(7L) && !selected.contains(8L),
            "Hysteresis must retain previously shadowed light at rank 9");

        /* Push light 7 below rank 10 (>= 8 + 2) for 20 frames until hold expires. */
        Light l7 = lights.remove(8);

        lights.add(12, l7);

        for (int f = 0; f < 19; f++)
        {
            select.invoke(null, lights, 8, idFn, selected);
            check(selected.contains(7L), "Hold window must retain newly promoted light for 20 frames");
        }

        select.invoke(null, lights, 8, idFn, selected);
        check(selected.size() == 8 && !selected.contains(7L) && selected.contains(8L),
            "Once hold expires and rank drops below budget+2, higher-ranked light takes slot");
        reset.invoke(null);
    }


    private static void testTimeSlicingPhase3() throws Exception
    {
        int prevPreset = BBSSettings.lezyLightQualityPreset.get();
        int prevExport = BBSSettings.lezyLightExportQualityPreset.get();

        try
        {
            BBSSettings.lezyLightExportQualityPreset.set(0);
            LezyLightAPI.setExportCheck(() -> false);

            BBSSettings.lezyLightQualityPreset.set(0);
            check(LezyLightAPI.dynCadence() == 3, "Low preset dynamic cadence must be 3");
            check(LezyLightAPI.rebakeBudget() == 1, "Low preset rebake budget must be 1");

            BBSSettings.lezyLightQualityPreset.set(1);
            check(LezyLightAPI.dynCadence() == 2, "Medium preset dynamic cadence must be 2");
            check(LezyLightAPI.rebakeBudget() == 2, "Medium preset rebake budget must be 2");

            BBSSettings.lezyLightQualityPreset.set(2);
            check(LezyLightAPI.dynCadence() == 1, "High preset dynamic cadence must be 1");
            check(LezyLightAPI.rebakeBudget() == 4, "High preset rebake budget must be 4");

            BBSSettings.lezyLightQualityPreset.set(0);
            LezyLightAPI.setExportCheck(() -> true);
            check(LezyLightAPI.dynCadence() == 1, "Export must force dynamic cadence 1 regardless of preset");
        }
        finally
        {
            LezyLightAPI.setExportCheck(null);
            BBSSettings.lezyLightQualityPreset.set(prevPreset);
            BBSSettings.lezyLightExportQualityPreset.set(prevExport);
        }

        Class<?> mapper = Class.forName("mchorse.bbs_mod.lezylight.shadow.ShadowMapper");
        Method skip = mapper.getMethod("isCadenceSkipForTest",
            int.class, long.class, int.class, boolean.class, boolean.class);

        /* With cadence 3, each light updates on exactly 1 of every 3 frames, staggered by id. */
        int updatesId0 = 0;
        int updatesId1 = 0;

        for (int f = 0; f < 6; f++)
        {
            if (!(Boolean) skip.invoke(null, f, 0L, 3, false, false))
            {
                updatesId0++;
            }

            if (!(Boolean) skip.invoke(null, f, 1L, 3, false, false))
            {
                updatesId1++;
            }
        }

        check(updatesId0 == 2 && updatesId1 == 2, "Cadence 3 must update twice across 6 frames");
        check(!(Boolean) skip.invoke(null, 1, 0L, 3, true, false), "Export flag must disable cadence skips");
        check(!(Boolean) skip.invoke(null, 1, 0L, 1, false, false), "Cadence 1 must never skip");
    }


    private static void testAutoSplitPhase4() throws Exception
    {
        Class<?> mapper = Class.forName("mchorse.bbs_mod.lezylight.shadow.ShadowMapper");
        Method split = mapper.getMethod("shouldUseSplitForTest", int.class, boolean.class, int.class);

        check(!(Boolean) split.invoke(null, LezyLightAPI.OPT_AUTO, false, 5),
            "iGPU AUTO with < 6 shadowed lights must stay on direct path");
        check((Boolean) split.invoke(null, LezyLightAPI.OPT_AUTO, false, 6),
            "iGPU AUTO with 6+ shadowed lights must activate split static-cache path");
        check((Boolean) split.invoke(null, LezyLightAPI.OPT_AUTO, true, 1),
            "Dedicated GPU AUTO must keep split path active");
        check(!(Boolean) split.invoke(null, LezyLightAPI.OPT_OFF, false, 16),
            "OPT_OFF must keep direct path");
        check((Boolean) split.invoke(null, LezyLightAPI.OPT_ON, false, 1),
            "OPT_ON must always activate split path");
    }


    private static void testEffectBudgetsPhase5()
    {
        int prevPreset = BBSSettings.lezyLightQualityPreset.get();
        int prevExport = BBSSettings.lezyLightExportQualityPreset.get();

        try
        {
            BBSSettings.lezyLightExportQualityPreset.set(0);
            LezyLightAPI.setExportCheck(() -> false);

            BBSSettings.lezyLightQualityPreset.set(0);
            check(LezyLightAPI.maxBeams() == 4, "Low preset maxBeams must be 4");
            check(LezyLightAPI.effectLights() == 4, "Low preset effectLights must be 4");

            BBSSettings.lezyLightQualityPreset.set(1);
            check(LezyLightAPI.maxBeams() == 8, "Medium preset maxBeams must be 8");
            check(LezyLightAPI.effectLights() == 8, "Medium preset effectLights must be 8");

            BBSSettings.lezyLightQualityPreset.set(2);
            check(LezyLightAPI.maxBeams() == 14, "High preset maxBeams must be 14");
            check(LezyLightAPI.effectLights() == Integer.MAX_VALUE, "High preset effectLights must be unlimited");

            BBSSettings.lezyLightQualityPreset.set(3);
            check(LezyLightAPI.maxBeams() == 14, "Ultra preset maxBeams must be 14");
            check(LezyLightAPI.effectLights() == Integer.MAX_VALUE, "Ultra preset effectLights must be unlimited");
        }
        finally
        {
            LezyLightAPI.setExportCheck(null);
            BBSSettings.lezyLightQualityPreset.set(prevPreset);
            BBSSettings.lezyLightExportQualityPreset.set(prevExport);
        }
    }


    private static void testStep3ShadowCachingAndSettingsPart4() throws Exception
    {
        check(!LezyLightAPI.shadowDepth16(), "LezyLightAPI.shadowDepth16 default must be false");
        check(LezyLightAPI.OPT_OFF == 0 && LezyLightAPI.OPT_AUTO == 1 && LezyLightAPI.OPT_ON == 2,
            "LezyLightAPI optimization mode constants must be 0/1/2");
        check(LezyLightAPI.fastShadowsMode() == LezyLightAPI.OPT_AUTO,
            "LezyLightAPI.fastShadowsMode default must be OPT_AUTO");
        check(!LezyLightAPI.fastShadows(), "LezyLightAPI.fastShadows default must be false");
        check(LezyLightAPI.volDivisor() == 2, "LezyLightAPI.volDivisor default must be 2");

        Class<?> settingsClass = Class.forName("mchorse.bbs_mod.BBSSettings");

        check(settingsClass.getField("lezyLightDepth16") != null,
            "BBSSettings.lezyLightDepth16 field must exist");
        check(settingsClass.getField("lezyLightFastShadows") != null,
            "BBSSettings.lezyLightFastShadows field must exist");
        check(settingsClass.getField("lezyLightExportQualityPreset") != null,
            "BBSSettings.lezyLightExportQualityPreset field must exist");

        testExportQualityAndSettingsMigration();

        Class<?> mapper = Class.forName("mchorse.bbs_mod.lezylight.shadow.ShadowMapper");
        Method sameState = mapper.getMethod("isSameCachedStateForTest", Light.class, Light.class, int.class);

        Light base = new Light();

        base.type = Light.Type.POINT;
        base.x = 10D;
        base.y = 65D;
        base.z = -12D;
        base.dirX = 0F;
        base.dirY = -1F;
        base.dirZ = 0F;
        base.range = 16F;
        base.cosOuter = 0.7F;

        Light drifted = new Light();

        drifted.copyFrom(base);
        drifted.x += 5e-5D;
        drifted.y -= 5e-5D;
        drifted.z += 5e-5D;
        drifted.dirX += 5e-5F;
        drifted.range += 5e-5F;
        drifted.cosOuter -= 5e-5F;

        check((Boolean) sameState.invoke(null, base, drifted, 6),
            "5e-5 ULP drift must preserve shadow cache");

        Light moved = new Light();

        moved.copyFrom(base);
        moved.x += 2e-4D;
        check(!(Boolean) sameState.invoke(null, base, moved, 6),
            "2e-4 position movement must invalidate shadow cache");

        Light regressedGroup = new Light();

        regressedGroup.copyFrom(base);
        regressedGroup.groupFilter = true;
        regressedGroup.groups.add("a");
        check(!(Boolean) sameState.invoke(null, base, regressedGroup, 6),
            "Group filter toggle must invalidate shadow cache");

        Method mergeRects = mapper.getMethod("mergeRectsForTest",
            int[].class, int.class, int[].class, int.class, int.class, int.class);

        int[] cur = new int[24];
        int[] saved = new int[24];

        cur[0] = 100;
        cur[1] = 120;
        cur[2] = 300;
        cur[3] = 350;
        saved[0] = 80;
        saved[1] = 140;
        saved[2] = 260;
        saved[3] = 400;
        saved[4] = 10;
        saved[5] = 20;
        saved[6] = 50;
        saved[7] = 60;

        int[] merged = (int[]) mergeRects.invoke(null, cur, 1, saved, 3, 6, 1024);

        check(merged[0] == 80 && merged[1] == 120 && merged[2] == 300 && merged[3] == 400,
            "Merged face 0 must equal union bbox");
        check(merged[4] == 10 && merged[5] == 20 && merged[6] == 50 && merged[7] == 60,
            "Merged face 1 must retain previous frame bbox for clean restore blit");
    }


    private static void testStep1IdleBypassesPart4() throws Exception
    {
        Class<?> charMask = Class.forName("mchorse.bbs_mod.lezylight.render.CharacterMask");
        Class<?> catMask = Class.forName("mchorse.bbs_mod.lezylight.render.CategoryMask");
        Class<?> groupMask = Class.forName("mchorse.bbs_mod.lezylight.render.GroupMask");
        Class<?> dustPass = Class.forName("mchorse.bbs_mod.lezylight.render.DustPass");
        Class<?> flarePass = Class.forName("mchorse.bbs_mod.lezylight.render.FlarePass");
        Class<?> volPass = Class.forName("mchorse.bbs_mod.lezylight.render.VolumetricPass");

        Method needsCapture = charMask.getMethod("needsCapture", List.class);
        Method anyGroup = catMask.getMethod("anyGroupFilteredLight", List.class);
        Method dustEligible = dustPass.getMethod("hasEligible", List.class);
        Method flareEligible = flarePass.getMethod("hasEligible", List.class);
        Method volEligible = volPass.getMethod("anyVolumetricEligible", List.class);

        Light plain = new Light();

        plain.type = Light.Type.POINT;
        plain.range = 10F;
        plain.affectBlocks = true;
        plain.affectEntities = true;

        List<Light> empty = Collections.emptyList();
        List<Light> plainList = Collections.singletonList(plain);

        check(!(Boolean) needsCapture.invoke(null, empty), "CharacterMask.needsCapture empty must be false");
        check(!(Boolean) needsCapture.invoke(null, plainList), "CharacterMask.needsCapture plain light must be false");
        check(!(Boolean) anyGroup.invoke(null, empty), "CategoryMask.anyGroupFilteredLight empty must be false");
        check(!(Boolean) anyGroup.invoke(null, plainList), "CategoryMask.anyGroupFilteredLight plain light must be false");
        check(!(Boolean) dustEligible.invoke(null, empty), "DustPass.hasEligible empty must be false");
        check(!(Boolean) dustEligible.invoke(null, plainList), "DustPass.hasEligible plain must be false");
        check(!(Boolean) flareEligible.invoke(null, empty), "FlarePass.hasEligible empty must be false");
        check(!(Boolean) flareEligible.invoke(null, plainList), "FlarePass.hasEligible plain must be false");
        check(!(Boolean) volEligible.invoke(null, empty), "VolumetricPass.anyVolumetricEligible empty must be false");
        check(!(Boolean) volEligible.invoke(null, plainList), "VolumetricPass.anyVolumetricEligible plain must be false");

        Light cel = new Light();

        cel.cel = true;
        check((Boolean) needsCapture.invoke(null, Collections.singletonList(cel)),
            "CharacterMask.needsCapture cel must be true");

        Light targetOutline = new Light();

        targetOutline.outline = 0.5F;
        targetOutline.outlineTarget = 1;
        check((Boolean) needsCapture.invoke(null, Collections.singletonList(targetOutline)),
            "CharacterMask.needsCapture actor-targeted outline must be true");

        Light noEntities = new Light();

        noEntities.affectEntities = false;
        check((Boolean) needsCapture.invoke(null, Collections.singletonList(noEntities)),
            "CharacterMask.needsCapture affectEntities=false must be true");

        Light grouped = new Light();

        grouped.groupFilter = true;
        grouped.groups.add("actors");
        check((Boolean) anyGroup.invoke(null, Collections.singletonList(grouped)),
            "CategoryMask.anyGroupFilteredLight grouped must be true");
        check((Boolean) needsCapture.invoke(null, Collections.singletonList(grouped)),
            "CharacterMask.needsCapture grouped must be true");

        Light fx = new Light();

        fx.type = Light.Type.POINT;
        fx.dust = 0.5F;
        fx.flare = 0.5F;
        fx.volumetric = 0.5F;
        check((Boolean) dustEligible.invoke(null, Collections.singletonList(fx)),
            "DustPass.hasEligible dust must be true");
        check((Boolean) flareEligible.invoke(null, Collections.singletonList(fx)),
            "FlarePass.hasEligible flare must be true");
        check((Boolean) volEligible.invoke(null, Collections.singletonList(fx)),
            "VolumetricPass.anyVolumetricEligible volumetric must be true");

        charMask.getMethod("clearIfDirty").invoke(null);
        catMask.getMethod("clearIfDirty").invoke(null);
        groupMask.getMethod("clearIfDirty").invoke(null);
        volPass.getMethod("clearPackSnapshot").invoke(null);
    }


    private static void testPackPatcherPart3() throws Exception
    {
        try (InputStream stream = LezyLightTest.class.getResourceAsStream("/assets/bbs/shaders/lezylight/patches/lezylight_lights.glsl"))
        {
            check(stream != null, "lezylight_lights.glsl must exist on classpath");
            String adapter = new String(stream.readAllBytes(), StandardCharsets.UTF_8);

            check(adapter.contains("//@LEZY_MODEL@"), "lezylight_lights.glsl must contain //@LEZY_MODEL@ marker");
            check(adapter.contains("lezyAtlas.w"), "lezylight_lights.glsl must guard character mask via lezyAtlas.w");
            check(adapter.contains("lezyHasOutline"), "lezylight_lights.glsl must define lezyHasOutline");
            check(adapter.contains("lezyClusterHeader.w"), "lezylight_lights.glsl must guard group mask via lezyClusterHeader.w");
            check(adapter.contains("if (count <= 0)"), "lezylight_lights.glsl must early-return when count <= 0");
            check(adapter.contains("min(int(lezyCount.x), 64)"),
                "lezylight_lights.glsl must clamp SSBO light count to MAX_LIGHTS to prevent GPU hangs");
            check(adapter.contains("lezyCount.x <= 64.5"),
                "lezylight_lights.glsl must bound lezyCount.x against uninitialized or NaN SSBO values");
            check(adapter.contains("layout(std430, binding = 5) buffer LezyLightData"),
                "lezylight_lights.glsl must declare LezyLightData without GLSL 4.20 readonly qualifier");
            check(adapter.contains("layout(std430, binding = 8) buffer LezyClusterData"),
                "lezylight_lights.glsl must declare LezyClusterData without GLSL 4.20 readonly qualifier");
            check(!adapter.contains("readonly buffer"),
                "lezylight_lights.glsl must not use readonly qualifier on SSBO blocks for pre-420 GLSL compatibility");
        }

        String[] patchNames = {
            "complementary.lezypatch",
            "mellow.lezypatch",
            "photon.lezypatch",
            "eclipse.lezypatch",
            "iterationrp.lezypatch"
        };

        for (String patchName : patchNames)
        {
            try (InputStream patchStream = LezyLightTest.class.getResourceAsStream("/assets/bbs/shaders/lezylight/patches/" + patchName))
            {
                check(patchStream != null, patchName + " must exist on classpath");
                String patchText = new String(patchStream.readAllBytes(), StandardCharsets.UTF_8);

                check(patchText.contains("if (int(lezyCount.x) > 0)"),
                    patchName + " must skip light evaluation when no LezyLight is active");

                if (patchName.equals("complementary.lezypatch"))
                {
                    check(patchText.contains("if (lezyHasOutline())"),
                        "complementary.lezypatch must skip deferred1 17-tap outline pass when no outline light is active");
                }
            }
        }

        Class<?> patcher = Class.forName("mchorse.bbs_mod.lezylight.iris.PackPatcher");
        Method setSsbo = patcher.getMethod("setSsboOverrideForTest", Boolean.class);
        Method targetCount = patcher.getMethod("getLoadedTargetCount");
        Method serveVirtual = patcher.getMethod("serveVirtual", java.nio.file.Path.class);
        Method transform = patcher.getMethod("transform", java.nio.file.Path.class, String.class);
        Method isPatched = patcher.getMethod("isCurrentPackPatched");
        Method resetState = patcher.getMethod("resetStateForTest");

        setSsbo.invoke(null, Boolean.TRUE);

        try
        {
            check((Integer) targetCount.invoke(null) == 5,
                "PackPatcher must load all 5 bundled .lezypatch targets (Complementary, IterationRP, Eclipse, Photon, Mellow)");

            java.nio.file.Path mellowZip = java.nio.file.Paths.get("run/shaderpacks/Mellow Edited v3.2.zip");

            if (!java.nio.file.Files.exists(mellowZip))
            {
                mellowZip = java.nio.file.Paths.get("Plan/Shader/Mellow Edited v3.2.zip");
            }

            if (java.nio.file.Files.exists(mellowZip))
            {
                verifyZipPack(mellowZip, patcher, serveVirtual, transform, isPatched, resetState, true);
            }

            java.nio.file.Path compZip = java.nio.file.Paths.get("run/shaderpacks/ComplementaryUnbound_r5.10.zip");

            if (java.nio.file.Files.exists(compZip))
            {
                verifyZipPack(compZip, patcher, serveVirtual, transform, isPatched, resetState, false);
            }

            /* Synthetic anchor checks for Mellow, IterationRP (both 0.8.9 and 0.8.23+ variants), Eclipse, and Photon. */
            checkSyntheticPatch(patcher, transform, resetState,
                "Mellow_Edited_v3.2/shaders/global/gbuffers.vsh",
                "#include \"/global/water.glsl\"\n",
                "#define LEZYLIGHT_VSH", 0);
            checkSyntheticPatch(patcher, transform, resetState,
                "Mellow_Edited_v3.2/shaders/program/gbuffers_clouds.fsh",
                "#include \"/lib/all_the_libs.glsl\"\n",
                "#define LEZYLIGHT_SKIP", 0);
            checkSyntheticPatch(patcher, transform, resetState,
                "Mellow_Edited_v3.2/shaders/global/lighting.glsl",
                "// Never include this file directly. Use gbuffers.fsh/vsh instead\n"
                + "    LightColorFinal *= Albedo;\n",
                "lezylight_apply(", 0);
            checkSyntheticPatch(patcher, transform, resetState,
                "Mellow_Edited_v3.2/shaders/program/deferred1.fsh",
                "#define DEFERRED\n"
                + "    if (Depth >= 0.56) { // Skip JUST the hand\n",
                "lezylight_ink_only(", 0);
            checkSyntheticPatch(patcher, transform, resetState,
                "IterationRP_v0.8.9/shaders/Lib/Programs/Composite/Soild_FS.glsl",
                "#include \"/Lib/BasicFunctions/HeldLight.glsl\"\n"
                + "if (isMetal) imageStore(colorimg4, texelCoord, vec4(sunlightSpecular + textureLighting * gbuffer.albedo, 0.0));\n",
                "lezylight_apply(", 1);
            checkSyntheticPatch(patcher, transform, resetState,
                "IterationRP_v0.8.23/shaders/Lib/Programs/Composite/Soild_FS.glsl",
                "#include \"/Lib/BasicFunctions/HeldLight.glsl\"\n"
                + "if (isMetal) imageStore(FBIMG_SST_TEMPORAL, texelCoord, vec4(sunlightSpecular + textureLighting * gbuffer.albedo, 0.0));\n",
                "lezylight_apply(", 1);
            checkSyntheticPatch(patcher, transform, resetState,
                "Eclipse_Unstable/shaders/dimensions/composite1.fsh",
                "#include \"/lib/settings.glsl\"\n#include \"/lib/Shadow_Params.glsl\"\n"
                + "vec3 FINAL_COLOR = (Indirect_lighting + Direct_lighting) * albedo;\ngl_FragData[0].rgb = FINAL_COLOR;\n",
                "lezylight_apply(", 0);
            checkSyntheticPatch(patcher, transform, resetState,
                "photon_v1.3b/shaders/program/d4_deferred_shading.fsh",
                "#include \"/include/global.glsl\"\n// Specular highlight\n",
                "lezylight_apply(", 0);
        }
        finally
        {
            setSsbo.invoke(null, new Object[] {null});
            resetState.invoke(null);
        }
    }


    private static void verifyZipPack(java.nio.file.Path zipPath, Class<?> patcher, Method serveVirtual,
        Method transform, Method isPatched, Method resetState, boolean isMellow) throws Exception
    {
        resetState.invoke(null);

        try (java.nio.file.FileSystem fs = java.nio.file.FileSystems.newFileSystem(zipPath))
        {
            String virtual = (String) serveVirtual.invoke(null, fs.getPath("shaders/lib/lezylight_lights.glsl"));

            check(virtual != null && !virtual.contains("//@LEZY_MODEL@") && virtual.contains("lezyShadeLight"),
                zipPath.getFileName() + " must serve spliced /lib/lezylight_lights.glsl");

            int patchedFiles = 0;
            String[] unlitNames = {"gbuffers_clouds.fsh", "gbuffers_damagedblock.fsh",
                "gbuffers_spidereyes.fsh", "gbuffers_weather.fsh", "gbuffers_basic.fsh"};
            int unlitMatched = 0;
            boolean sawVsh = false;
            boolean sawDeferred1 = false;

            try (java.util.stream.Stream<java.nio.file.Path> walk = java.nio.file.Files.walk(fs.getPath("/")))
            {
                java.util.List<java.nio.file.Path> files = walk
                    .filter(java.nio.file.Files::isRegularFile)
                    .toList();

                for (java.nio.file.Path file : files)
                {
                    String norm = file.toString().replace('\\', '/');

                    if (!norm.endsWith(".glsl") && !norm.endsWith(".vsh") && !norm.endsWith(".fsh"))
                    {
                        continue;
                    }

                    String original = java.nio.file.Files.readString(file, StandardCharsets.UTF_8);
                    String updated = (String) transform.invoke(null, file, original);

                    if (!updated.equals(original))
                    {
                        patchedFiles++;
                    }

                    if (isMellow)
                    {
                        if (norm.endsWith("global/gbuffers.vsh"))
                        {
                            sawVsh = updated.contains("#define LEZYLIGHT_VSH");
                        }
                        else if (norm.endsWith("program/deferred1.fsh"))
                        {
                            sawDeferred1 = !updated.contains("LEZYLIGHT_SKIP")
                                && updated.contains("lezylight_ink_only(")
                                && updated.contains("lezyHasOutline()");
                        }
                        else
                        {
                            for (String unlit : unlitNames)
                            {
                                if (norm.endsWith("program/" + unlit) && updated.contains("#define LEZYLIGHT_SKIP"))
                                {
                                    unlitMatched++;
                                }
                            }
                        }
                    }
                }
            }

            check(patchedFiles > 0, zipPath.getFileName() + " must patch at least 1 shader file");
            check((Boolean) isPatched.invoke(null), zipPath.getFileName() + " must mark isCurrentPackPatched() true");

            Method missingMethod = patcher.getMethod("getMissingAnchorCountForTest");
            check((Integer) missingMethod.invoke(null) == 0,
                zipPath.getFileName() + " had missing anchors: " + missingMethod.invoke(null));

            if (isMellow)
            {
                check(sawVsh, "Mellow global/gbuffers.vsh must define LEZYLIGHT_VSH");
                check(unlitMatched == unlitNames.length,
                    "Mellow must define LEZYLIGHT_SKIP on all 5 unlit targets (got " + unlitMatched + ")");
                check(sawDeferred1, "Mellow program/deferred1.fsh must apply lezylight_ink_only without LEZYLIGHT_SKIP");
            }
        }
    }


    private static void checkSyntheticPatch(Class<?> patcher, Method transform, Method resetState,
        String pathStr, String source, String expectedToken, int maxAllowedMissing) throws Exception
    {
        resetState.invoke(null);
        String out = (String) transform.invoke(null, java.nio.file.Paths.get(pathStr), source);

        check(out.contains(expectedToken), "Synthetic patch for " + pathStr + " must inject " + expectedToken);

        Method missingMethod = patcher.getMethod("getMissingAnchorCountForTest");
        int missing = (Integer) missingMethod.invoke(null);

        check(missing <= maxAllowedMissing,
            "Synthetic patch for " + pathStr + " had " + missing + " missing anchors (max " + maxAllowedMissing + ")");
    }


    private static void testExportQualityAndSettingsMigration() throws Exception
    {
        BBSSettings.register(new SettingsBuilder(Icons.GEAR, "bbs", null));
        BBSSettings.lezyLightQualityPreset.set(0);
        BBSSettings.lezyLightExportQualityPreset.set(3);
        LezyLightAPI.setExportCheck(() -> false);
        check(LezyLightAPI.qualityPreset() == 0, "Preview must use lezyLightQualityPreset (Low=0)");

        LezyLightAPI.setExportCheck(() -> true);
        check(LezyLightAPI.qualityPreset() == 2, "Export must override to High (2) when export preset is 3");

        BBSSettings.lezyLightExportQualityPreset.set(0);
        check(LezyLightAPI.qualityPreset() == 0, "Export preset 0 (Match Preview) must keep preview preset");
        LezyLightAPI.setExportCheck(null);

        LightRegistry.clearAllPersisted();
        check(LezyLightAPI.exportWarmupDelayMs() == 0L, "No warmup delay needed when no lights exist");

        Light active = LightRegistry.submit();

        active.range = 16F;
        BBSSettings.lezyLightQualityPreset.set(0);
        BBSSettings.lezyLightExportQualityPreset.set(3);
        check(LezyLightAPI.exportWarmupDelayMs() == LezyLightAPI.EXPORT_WARMUP_MS,
            "Export switching Low->High with active lights must enforce warmup delay");
        BBSSettings.lezyLightExportQualityPreset.set(1);
        check(LezyLightAPI.exportWarmupDelayMs() == 0L,
            "Export matching preview preset needs zero extra warmup delay");
        LightRegistry.clearAllPersisted();

        Class<?> mapperClass = Class.forName("mchorse.bbs_mod.lezylight.shadow.ShadowMapper");
        Method isCulled = mapperClass.getMethod("isCulledForTest",
            double.class, double.class, double.class, Quaternionf.class, Light.class);
        Quaternionf forwardNegZ = new Quaternionf();
        Light front = new Light();

        front.x = 0D;
        front.y = 0D;
        front.z = -50D;
        front.range = 16F;
        check(!(Boolean) isCulled.invoke(null, 0D, 0D, 0D, forwardNegZ, front),
            "Light 50 blocks in front (-Z) must NOT be culled at any distance");

        Light behind = new Light();

        behind.x = 0D;
        behind.y = 0D;
        behind.z = 50D;
        behind.range = 16F;
        check((Boolean) isCulled.invoke(null, 0D, 0D, 0D, forwardNegZ, behind),
            "Light 50 blocks behind (+Z) beyond range must be culled");

        MapType legacy = new MapType();
        MapType guides = new MapType();
        MapType snap = new MapType();
        MapType lighting = new MapType();
        MapType lod = new MapType();
        MapType perf = new MapType();
        MapType uiPerf = new MapType();
        MapType video = new MapType();

        guides.putBool("action_safe", true);
        guides.putInt("color", 0x11223344);
        snap.putBool("player_to_preview", true);
        lighting.putBool("night_vision", true);
        lod.putInt("render_limit", 42);
        perf.putInt("throttle_ticks", 7);
        uiPerf.putBool("world_skip", true);
        video.putBool("open_folder_on_import", false);
        video.putInt("baking_batch_percent", 25);

        legacy.put("guides", guides);
        legacy.put("snap", snap);
        legacy.put("lighting", lighting);
        legacy.put("lod", lod);
        legacy.put("perf", perf);
        legacy.put("ui_perf", uiPerf);
        legacy.put("video", video);

        check(BBSSettings.migrateLegacySettings(legacy),
            "Legacy post-1.21.1 categories must migrate");
        check(legacy.getMap("viewport").getBool("guides_action_safe"),
            "guides.action_safe must migrate to viewport.guides_action_safe");
        check(legacy.getMap("viewport").getInt("framing_guides_color") == 0x11223344,
            "guides.color must migrate to viewport.framing_guides_color");
        check(legacy.getMap("viewport").getBool("snap_player_to_preview"),
            "snap.player_to_preview must migrate to viewport.snap_player_to_preview");
        check(legacy.getMap("viewport").getBool("night_vision"),
            "lighting.night_vision must migrate to viewport.night_vision");
        check(legacy.getMap("performance").getInt("lod_render_limit") == 42,
            "lod.render_limit must migrate to performance.lod_render_limit");
        check(legacy.getMap("performance").getInt("perf_throttle_ticks") == 7,
            "perf.throttle_ticks must migrate to performance.perf_throttle_ticks");
        check(legacy.getMap("performance").getBool("ui_world_skip"),
            "ui_perf.world_skip must migrate to performance.ui_world_skip");
        check(!legacy.getMap("workspace").getBool("open_folder_on_import")
            && legacy.getMap("workspace").getInt("baking_batch_percent") == 25,
            "video import/baking settings must migrate to workspace");
    }


    private static boolean hasClientClasses()
    {
        try
        {
            Class.forName("mchorse.bbs_mod.lezylight.collect.FormLightCollector");

            return true;
        }
        catch (ClassNotFoundException ignored)
        {
            return false;
        }
    }


    private static void checkNear(float actual, float expected, String message)
    {
        check(Math.abs(actual - expected) < 0.001F, message + " (expected " + expected + ", got " + actual + ")");
    }


    private static void check(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
