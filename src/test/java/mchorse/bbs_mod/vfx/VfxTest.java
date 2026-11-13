package mchorse.bbs_mod.vfx;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormArchitect;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.factory.MapFactory;
import physx.PxTopLevelFunctions;

import java.io.File;

/**
 * Headless verification suite for ported VFX systems.
 */
public class VfxTest
{
    public static void main(String[] args)
    {
        testPhysxDependencyPresent();
        testMapFactoryAliasAndFormArchitect();
        testVfxSettingsDefaults();
        testVfxQualityTiersAndHysteresis();

        System.out.println("VfxTest: all checks passed.");
    }


    private static void testPhysxDependencyPresent()
    {
        int version = PxTopLevelFunctions.getPHYSICS_VERSION();

        require(version > 0, "PhysX JNI version constant must be positive");
    }


    private static void testMapFactoryAliasAndFormArchitect()
    {
        MapFactory<Form, String> factory = new MapFactory<>();
        Link canonical = Link.bbs("billboard");
        Link legacy = Link.create("bbslezy:billboard");

        factory.register(canonical, BillboardForm.class, "bb_data");
        factory.alias(legacy, canonical);

        require(factory.getTypeClass(legacy) == BillboardForm.class, "Alias resolves getTypeClass(Link)");
        require("bb_data".equals(factory.getData(legacy)), "Alias resolves getData(Link)");
        require(!factory.getKeys().contains(legacy), "getKeys() must not include legacy alias");
        require(factory.getKeys().contains(canonical), "getKeys() must include canonical key");

        Form created = factory.create(legacy);

        require(created instanceof BillboardForm, "create(legacy) constructs canonical class");
        require(canonical.equals(factory.getType(created)), "getType(created) returns canonical key, not alias");

        FormArchitect forms = new FormArchitect();

        forms.register(canonical, BillboardForm.class);
        forms.alias(legacy, canonical);

        MapType legacyData = new MapType();

        legacyData.putString("id", legacy.toString());

        require(forms.has(legacyData), "FormArchitect.has() recognizes aliased legacy id");

        Form loaded = forms.fromData(legacyData);

        require(loaded instanceof BillboardForm, "FormArchitect.fromData() loads canonical form via alias");
    }


    private static void testVfxSettingsDefaults()
    {
        BBSSettings.register(new SettingsBuilder(Icons.GEAR, "bbs", new File("build/tmp/vfx-test-settings.json")));

        require(BBSSettings.vfxQuality != null, "vfxQuality setting registered");
        require(BBSSettings.vfxQuality.get() == 0, "vfxQuality defaults to 0 (Auto)");
        require(BBSSettings.vfxQuality.getMin() == 0 && BBSSettings.vfxQuality.getMax() == 3, "vfxQuality range is 0..3");
        require(BBSSettings.vfxQuality.getLabels() != null && BBSSettings.vfxQuality.getLabels().size() == 4, "vfxQuality has 4 mode labels");

        require(BBSSettings.destructionRoughness != null, "destructionRoughness setting registered");
        require(BBSSettings.destructionRoughness.get() == 0, "destructionRoughness defaults to 0");
        require(BBSSettings.destructionRoughness.getMin() == 0 && BBSSettings.destructionRoughness.getMax() == 100, "destructionRoughness range is 0..100");
    }


    private static void testVfxQualityTiersAndHysteresis()
    {
        BBSSettings.vfxQuality.set(0);
        VfxQuality.resetForTest();

        require(VfxQuality.getEffectiveTier() == VfxQuality.TIER_HIGH, "Initial auto tier is HIGH");

        BBSSettings.vfxQuality.set(1);
        require(VfxQuality.getEffectiveTier() == VfxQuality.TIER_HIGH, "Setting 1 resolves to TIER_HIGH");

        BBSSettings.vfxQuality.set(2);
        require(VfxQuality.getEffectiveTier() == VfxQuality.TIER_MEDIUM, "Setting 2 resolves to TIER_MEDIUM");

        BBSSettings.vfxQuality.set(3);
        require(VfxQuality.getEffectiveTier() == VfxQuality.TIER_LOW, "Setting 3 resolves to TIER_LOW");

        require(VfxQuality.resolveTier(3, VfxQuality.TIER_LOW, true) == VfxQuality.TIER_HIGH, "Export lock forces TIER_HIGH");
        require(VfxQuality.getExplosionSteps(VfxQuality.TIER_LOW, true) == 56, "Export lock sets explosion steps to 56");
        require(VfxQuality.getExplosionSteps(VfxQuality.TIER_LOW, false) == 10, "Low tier sets explosion steps to 10");

        /* Test FPS hysteresis in Auto mode: <32 FPS for 2 checks (>=500ms apart) drops tier */
        BBSSettings.vfxQuality.set(0);
        VfxQuality.resetForTest();
        VfxQuality.tickFps(24, 1000L);
        require(VfxQuality.getDynamicTier() == VfxQuality.TIER_HIGH, "Single low-FPS sample does not immediately drop tier");
        VfxQuality.tickFps(24, 1200L);
        require(VfxQuality.getDynamicTier() == VfxQuality.TIER_HIGH, "Sample within 500ms cooldown is ignored");
        VfxQuality.tickFps(24, 1600L);
        require(VfxQuality.getDynamicTier() == VfxQuality.TIER_MEDIUM, "Second low-FPS sample after 500ms drops HIGH -> MEDIUM");
        VfxQuality.tickFps(24, 2200L);
        VfxQuality.tickFps(24, 2800L);
        require(VfxQuality.getDynamicTier() == VfxQuality.TIER_LOW, "Two more low-FPS samples drop MEDIUM -> LOW");

        /* >48 FPS for 4 checks (>=500ms apart) raises tier */
        VfxQuality.tickFps(60, 3400L);
        VfxQuality.tickFps(60, 4000L);
        VfxQuality.tickFps(60, 4600L);
        require(VfxQuality.getDynamicTier() == VfxQuality.TIER_LOW, "Three good-FPS samples do not yet raise tier");
        VfxQuality.tickFps(60, 5200L);
        require(VfxQuality.getDynamicTier() == VfxQuality.TIER_MEDIUM, "Fourth good-FPS sample raises LOW -> MEDIUM");

        BBSSettings.vfxQuality.set(0);
        VfxQuality.resetForTest();
    }


    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
