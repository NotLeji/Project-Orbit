package mchorse.bbs_mod.lezylight;

import mchorse.bbs_mod.data.types.MapType;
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

import java.io.InputStream;
import java.lang.reflect.Method;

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
