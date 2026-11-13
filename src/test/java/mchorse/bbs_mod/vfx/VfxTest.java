package mchorse.bbs_mod.vfx;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.vfx.CurveSpline;
import mchorse.bbs_mod.camera.clips.modifiers.FollowCurveClip;
import mchorse.bbs_mod.camera.clips.screen.ImpactClip;
import mchorse.bbs_mod.camera.clips.screen.ImpactState;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.vfx.BlendMode;
import mchorse.bbs_mod.forms.vfx.IBlendBone;
import mchorse.bbs_mod.forms.vfx.ValueBlendPose;
import mchorse.bbs_mod.forms.vfx.VfxKeyframeFactories;
import mchorse.bbs_mod.forms.vfx.ValueFormSmearPose;
import mchorse.bbs_mod.forms.vfx.ValueLinesPose;
import mchorse.bbs_mod.forms.vfx.ValueSmearPose;
import mchorse.bbs_mod.forms.vfx.IFormSmear;
import mchorse.bbs_mod.forms.vfx.IModelSmearChannels;
import mchorse.bbs_mod.forms.vfx.VfxPoseFactories;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import org.joml.Vector3f;
import mchorse.bbs_mod.vfx.beam.BeamMath;
import mchorse.bbs_mod.forms.forms.DomeForm;
import mchorse.bbs_mod.forms.forms.WindForm;
import mchorse.bbs_mod.vfx.wind.WindField;
import mchorse.bbs_mod.vfx.wind.WindMath;
import mchorse.bbs_mod.actions.DamageControl;
import mchorse.bbs_mod.forms.forms.DestructionBoxForm;
import mchorse.bbs_mod.forms.forms.ExplosionForm;
import mchorse.bbs_mod.vfx.destruction.DestructionPhysics;
import org.joml.Quaternionf;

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
import java.util.Arrays;
import java.util.List;

/**
 * Headless verification suite for ported VFX systems.
 */
public class VfxTest
{
    public static void main(String[] args)
    {
        KeyframeFactories.setup();

        testPhysxDependencyPresent();
        testMapFactoryAliasAndFormArchitect();
        testVfxSettingsDefaults();
        testVfxQualityTiersAndHysteresis();
        testCurveSplineAndArcLength();
        testCurveFormAndFollowCurveAliases();
        testBeamMathAndQualitySteps();
        testBlendModeAndPoseTransform();
        testWindMathFieldAndForm();
        testImpactClipAndQualityCaps();
        testDestructionPhysicsAndDamageControlListener();
        testSmearPoseTransformAndKeyframeFactories();
        testDomeFormAndAllVfxQualityTiers();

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


    private static void testCurveSplineAndArcLength()
    {
        List<Vector3f> pts = Arrays.asList(
            new Vector3f(-1F, 0F, 0F),
            new Vector3f(0F, 1F, 0F),
            new Vector3f(1F, 0F, 0F)
        );
        float[] widths = new float[] {0.2F, 0.4F, 0.2F};
        List<CurveSpline.Sample> samples = CurveSpline.build(pts, widths, 8, false);

        require(samples.size() == 17, "CurveSpline.build produces segments * resolution + 1 samples");
        require(samples.get(0).pos.distance(pts.get(0)) < 1e-5F, "First sample matches first control point");
        require(samples.get(samples.size() - 1).pos.distance(pts.get(2)) < 1e-5F, "Last sample matches last control point");

        Vector3f tEnd0 = CurveSpline.tangent(pts, 0, 1F, false);
        Vector3f tStart1 = CurveSpline.tangent(pts, 1, 0F, false);

        require(tEnd0.distance(tStart1) < 1e-5F, "Catmull-Rom tangent is continuous across span boundary");

        List<CurveSpline.Sample> trimmed = CurveSpline.trim(samples, 0.25F, 0.75F);

        require(trimmed.size() >= 2, "Trimmed curve keeps endpoints");
        require(trimmed.get(0).pos.distance(samples.get(4).pos) < 1e-5F, "Trim start lands at expected quarter sample");
        require(trimmed.get(trimmed.size() - 1).pos.distance(samples.get(12).pos) < 1e-5F, "Trim end lands at expected three-quarter sample");

        List<Vector3f> arcPts = Arrays.asList(
            new Vector3f(-1F, 0F, 0F),
            new Vector3f(0F, 0.6F, 0F),
            new Vector3f(1F, 0F, 0F)
        );
        Vector3f pStart = new Vector3f();
        Vector3f tStart = new Vector3f();
        Vector3f pMid = new Vector3f();
        Vector3f tMid = new Vector3f();
        Vector3f pEnd = new Vector3f();
        Vector3f tEnd = new Vector3f();

        CurveSpline.arcPoint(arcPts, 16, false, 0F, pStart, tStart);
        CurveSpline.arcPoint(arcPts, 16, false, 0.5F, pMid, tMid);
        CurveSpline.arcPoint(arcPts, 16, false, 1F, pEnd, tEnd);

        require(pStart.distance(new Vector3f(-1F, 0F, 0F)) < 1e-4F, "CurveSpline arcPoint(0) hits start point");
        require(pMid.distance(new Vector3f(0F, 0.6F, 0F)) < 0.02F, "CurveSpline arcPoint(0.5) hits symmetric midpoint");
        require(pEnd.distance(new Vector3f(1F, 0F, 0F)) < 1e-4F, "CurveSpline arcPoint(1) hits end point");
        require(Math.abs(tMid.length() - 1F) < 1e-4F, "CurveSpline arcPoint tangent is normalized");
    }


    private static void testCurveFormAndFollowCurveAliases()
    {
        Form form = new BillboardForm();
        ValueFloat followOffset = (ValueFloat) form.get("follow_offset");

        require(followOffset != null, "Form exposes follow_offset value");
        followOffset.setRuntimeValue(2F);
        require(followOffset.get() == 1F, "follow_offset runtime value clamps to 1");
        require(FormUtils.isPoseProperty("follow_offset"), "FormUtils classifies follow_offset under pose");

        ClipFactory clips = new ClipFactory();

        clips.register(Link.bbs("follow_curve"), FollowCurveClip.class, new ClipFactoryData(Icons.ARC, 0x4ba3ff))
            .alias(Link.create("bbslezy:follow_curve"), Link.bbs("follow_curve"));

        FollowCurveClip clip = new FollowCurveClip();

        clip.align.set(false);

        MapType clipData = clips.toData(clip);

        clipData.putString("type", "bbslezy:follow_curve");

        Clip loadedClip = clips.fromData(clipData);

        require(loadedClip instanceof FollowCurveClip, "ClipFactory loads bbslezy:follow_curve alias as FollowCurveClip");
        require(!((FollowCurveClip) loadedClip).align.get(), "FollowCurveClip preserves align property");
        require(Link.bbs("follow_curve").equals(clips.getType(loadedClip)), "FollowCurveClip re-serializes under canonical bbs:follow_curve");
    }


    private static void testBeamMathAndQualitySteps()
    {
        require(Math.abs(BeamMath.ringOffset(0.2F, 2) - 0.7F) < 1e-5F, "BeamMath ringOffset advances by 0.25 per index");
        require(Math.abs(BeamMath.cyclicFraction(0.8F, 2, 4) - 0.3F) < 1e-5F, "BeamMath cyclicFraction wraps to [0,1)");
        require(BeamMath.cyclicFraction(0.5F, 1, 0) == 0F, "BeamMath cyclicFraction handles non-positive count");

        BBSSettings.vfxQuality.set(1);
        require(VfxQuality.getBeamSteps() == 48 && VfxQuality.getCracksSteps() == 24, "High tier beam=48 cracks=24");

        BBSSettings.vfxQuality.set(2);
        require(VfxQuality.getBeamSteps() == 24 && VfxQuality.getCracksSteps() == 16, "Medium tier beam=24 cracks=16");

        BBSSettings.vfxQuality.set(3);
        require(VfxQuality.getBeamSteps() == 16 && VfxQuality.getCracksSteps() == 10, "Low tier beam=16 cracks=10");

        BBSSettings.vfxQuality.set(0);
    }
    private static void testWindMathFieldAndForm()
    {
        require(Math.abs(WindMath.tangential(2F, 4F) - 0.5F) < 1e-5F, "WindMath linear inside core");
        require(Math.abs(WindMath.tangential(8F, 4F) - 0.5F) < 1e-5F, "WindMath 1/r outside core");
        require(Math.abs(WindMath.tangential(3F, 4F, 5F) - 1F) < 1e-5F, "WindMath 2D tangential at core");

        WindField.Sample s = new WindField.Sample();

        WindField.sample(10F, 5F, false, 0.6F, 0.8F, 7F, 12F, 3F, 6F, s);
        require(Math.abs(s.x - 0.6F) < 1e-5F && Math.abs(s.z - 0.8F) < 1e-5F && s.up == 0F && s.mag == 1F,
            "WindField directional returns input direction");

        WindField.sample(0F, 0F, true, 1F, 0F, 7F, 12F, 3F, 6F, s);
        require(s.x == 0F && s.z == 0F && Math.abs(s.up - 6F) < 1e-5F && s.mag == 1F,
            "WindField vortex origin returns pure updraft");

        WindField.sample(7F, 0F, true, 1F, 0F, 7F, 12F, 3F, 6F, s);
        float magCore = s.mag;
        float horizLen = (float) Math.sqrt(s.x * s.x + s.z * s.z);

        require(Math.abs(horizLen - 1F) < 1e-4F && Math.abs(s.up - 6F) < 1e-4F && magCore > 0.9F,
            "WindField vortex at core has unit horizontal dir and full updraft");

        WindField.sample(70F, 0F, true, 1F, 0F, 7F, 12F, 3F, 6F, s);
        require(s.mag < magCore * 0.25F, "WindField vortex magnitude decays with radius");

        BBSSettings.vfxQuality.set(1);
        require(VfxQuality.getWindSteps(false) == 16 && VfxQuality.getWindSteps(true) == 28, "High tier wind steps");
        BBSSettings.vfxQuality.set(2);
        require(VfxQuality.getWindSteps(false) == 12 && VfxQuality.getWindSteps(true) == 20, "Medium tier wind steps");
        BBSSettings.vfxQuality.set(3);
        require(VfxQuality.getWindSteps(false) == 8 && VfxQuality.getWindSteps(true) == 14, "Low tier wind steps");
        BBSSettings.vfxQuality.set(0);

        WindForm form = new WindForm();

        form.applyPreset(2);
        require(form.isVortex() && form.swayAmount.get() == 24F && form.swirl.get() == 14F, "WindForm tornado preset");
        form.setAngle(90F);
        require(Math.abs(form.point().x) < 1e-4F && Math.abs(form.point().z - 8F) < 1e-4F, "WindForm 90deg points +Z");
        form.progress.set(0.5F);
        form.duration.set(10F);
        require(Math.abs(form.simTime() - 5F) < 1e-5F, "WindForm simTime");
    }


    private static void testDestructionPhysicsAndDamageControlListener()
    {
        int[] fired = {0};
        Runnable listener = () -> fired[0]++;

        DamageControl.addRestoreListener(listener);

        DamageControl dc = new DamageControl(null);

        dc.restore();
        require(fired[0] == 1, "DamageControl.restore() must fire restore listeners");

        DestructionPhysics.Bake trivial = DestructionPhysics.trivialUnitBake(3);

        require(trivial.count == 3 && trivial.units == 3, "trivialUnitBake preserves unit count");

        DestructionPhysics.Bake custom = DestructionPhysics.customUnitBake(2, new int[] {0, 0, 1}, new byte[] {0, 1, -1});

        require(custom.units == 3 && custom.unitOctant[2] == -1, "customUnitBake preserves octant layout");

        if (DestructionPhysics.available())
        {
            DestructionPhysics.BakeInput input = new DestructionPhysics.BakeInput();

            input.count = 2;
            input.rest = new int[] {0, 2, 0, 1, 2, 0};
            input.linVel = new float[] {0F, 0F, 0F, 2F, 5F, 0F};
            input.angVel = new float[] {0F, 0F, 0F, 0F, 1F, 0F};
            input.gravity = 16F;
            input.friction = 0.6F;
            input.restitution = 0.1F;
            input.duration = 0.3F;
            input.groundY = 0F;

            long testKey = 0x56465854455354L;

            DestructionPhysics.request(testKey, input);

            long deadline = System.currentTimeMillis() + 5000L;
            DestructionPhysics.Bake physBake = null;

            while (System.currentTimeMillis() < deadline && (physBake = DestructionPhysics.cached(testKey)) == null)
            {
                try
                {
                    Thread.sleep(10L);
                }
                catch (InterruptedException ignored)
                {}
            }

            require(physBake != null && physBake.steps > 1, "PhysX bake completes when available");

            Vector3f pos = new Vector3f();
            Quaternionf rot = new Quaternionf();

            physBake.sample(1, 0.5F, pos, rot);
            require(Math.abs(rot.lengthSquared() - 1F) < 1e-4F, "Bake.sample returns unit quaternion");
        }
        DestructionBoxForm box = new DestructionBoxForm();

        box.destruction.set(0.5F);
        box.radialStrength.set(4F);
        box.randomAmount.set(0F);
        Vector3f vel = box.initialVelocity(0, new Vector3f(2F, 0F, 0F), new Vector3f(0F, 0F, 0F));

        require(vel.x > 0F, "DestructionBoxForm radial velocity pushes outward");

        ExplosionForm explosion = new ExplosionForm();

        explosion.windAmbientYaw.set(90F);
        explosion.windAmbientStrength.set(10F);
        require(explosion.physicsMode.get(), "ExplosionForm defaults physicsMode to true");
        require(Math.abs(explosion.windAmbientX() - 10F) < 1e-4F, "ExplosionForm ambient wind X at 90deg");
        require(Math.abs(explosion.windAmbientZ()) < 1e-4F, "ExplosionForm ambient wind Z at 90deg");
    }
    private static void testSmearPoseTransformAndKeyframeFactories()
    {
        require(KeyframeFactories.FACTORIES.get("smear_frames") == VfxPoseFactories.SMEAR, "smear_frames factory registered");
        require(KeyframeFactories.FACTORIES.get("motion_lines") == VfxPoseFactories.LINES, "motion_lines factory registered");
        require(KeyframeFactories.FACTORIES.get("smear") == VfxPoseFactories.FORM_SMEAR, "smear factory registered");
        require(KeyframeFactories.FACTORIES.get("xavin_smear") == VfxPoseFactories.SMEAR, "xavin_smear alias registered");
        require(KeyframeFactories.FACTORIES.get("xavin_lines") == VfxPoseFactories.LINES, "xavin_lines alias registered");
        require(FormUtils.isPoseProperty("smear_frames"), "FormUtils classifies smear_frames as pose property");
        require(FormUtils.isPoseProperty("motion_lines"), "FormUtils classifies motion_lines as pose property");

        PoseTransform src = new PoseTransform();

        src.setSmear(1.5F, -0.5F, 2.0F);
        src.setSmearCount(6F);
        src.setSmearFalloff(0.4F);
        src.setSmearDissolve(0.75F);
        src.setSmearManual(1F);
        src.setSmearArc(1F);
        src.setSmearTime(8F);
        src.setSmearStretch(0.5F);
        src.setSmearDensity(24F);
        src.setSmearOpacity(0.25F);
        src.setSmearLines(1F);
        src.setSmearLinesCount(12F);
        src.setSmearLinesWidth(0.05F);
        src.setSmearLinesSpread(0.2F);
        src.setSmearLinesOffset(0.1F, 1.3F, 1F);
        src.setSmearLinesTexture(1F);

        require(src.hasSmear(), "PoseTransform.hasSmear detects non-zero smear vector");
        require(!src.isDefault(), "PoseTransform.isDefault is false with smear data");

        PoseTransform roundTrip = new PoseTransform();

        roundTrip.fromData(src.toData());
        require(roundTrip.equals(src), "PoseTransform smear/lines data round-trips identically");

        PoseTransform lerped = new PoseTransform();

        lerped.lerp(src, 0.4F);
        require(!lerped.hasSmear(), "PoseTransform smear steps only at a >= 0.5");
        lerped.lerp(src, 0.5F);
        require(lerped.equals(src), "PoseTransform smear steps cleanly at a = 0.5");

        lerped.identity();
        require(lerped.isDefault() && !lerped.hasSmear() && lerped.smearDissolve() == 0F, "PoseTransform.identity resets smear fields");

        BillboardForm billboard = new BillboardForm();

        require(billboard instanceof IFormSmear, "BillboardForm exposes IFormSmear");
        ((IFormSmear) billboard).formSmearPose().getOrCreate(IFormSmear.SENTINEL).setSmearArc(1F);

        ValueFormSmearPose formSmearValue = new ValueFormSmearPose("smear", new Pose());

        formSmearValue.set(((IFormSmear) billboard).formSmearPose());
        ValueFormSmearPose loadedFormSmear = new ValueFormSmearPose("smear", new Pose());

        loadedFormSmear.fromData(formSmearValue.toData());
        require(loadedFormSmear.get().getOrCreate(IFormSmear.SENTINEL).smearArc() == 1F, "ValueFormSmearPose round-trips");

        ModelForm model = new ModelForm();

        require(model instanceof IModelSmearChannels, "ModelForm exposes IModelSmearChannels");
        require(model.formSmearPose() == null, "ModelForm omits whole-form smear");
        model.smear.get().getOrCreate("arm_right").setSmear(0F, 1F, 0F);
        model.smear.get().getOrCreate("arm_right").setSmearDissolve(0.6F);
        model.lines.get().getOrCreate("arm_right").setSmearLines(1F);
        model.lines.get().getOrCreate("arm_right").setSmearLinesCount(9F);

        ValueSmearPose loadedSmear = new ValueSmearPose("smear_frames", new Pose());
        ValueLinesPose loadedLines = new ValueLinesPose("motion_lines", new Pose());

        loadedSmear.fromData(model.smear.toData());
        loadedLines.fromData(model.lines.toData());
        require(Math.abs(loadedSmear.get().getOrCreate("arm_right").smearDissolve() - 0.6F) < 1e-5F, "ValueSmearPose smear_frames round-trips");
        require(Math.abs(loadedLines.get().getOrCreate("arm_right").smearLinesCount() - 9F) < 1e-5F, "ValueLinesPose motion_lines round-trips");
    }

    private static void testBlendModeAndPoseTransform()
    {
        require(KeyframeFactories.FACTORIES.get("blend_mode") == VfxKeyframeFactories.BLEND_MODE, "blend_mode factory registered");
        require(KeyframeFactories.FACTORIES.get("blend") == VfxPoseFactories.BLEND, "blend factory registered");
        require(BlendMode.NORMAL.fixedFunction && BlendMode.ADD.fixedFunction && !BlendMode.OVERLAY.fixedFunction, "BlendMode fixedFunction flags match");
        require(BlendMode.byIndex(-1) == BlendMode.NORMAL && BlendMode.byIndex(999) == BlendMode.NORMAL, "BlendMode.byIndex clamps out-of-bounds to NORMAL");
        require(VfxKeyframeFactories.BLEND_MODE.interpolate(0, 3, 7, 9, null, 0.99F) == 3, "BlendModeKeyframeFactory steps discretely");

        PoseTransform a = new PoseTransform();
        PoseTransform b = new PoseTransform();
        PoseTransform out = new PoseTransform();

        a.setBlendMode(BlendMode.ADD.ordinal());
        a.setBlendFactor(0.2F);
        b.setBlendMode(BlendMode.SCREEN.ordinal());
        b.setBlendFactor(0.8F);

        out.copy(a);
        require(out.equals(a) && out.blendMode() == BlendMode.ADD.ordinal() && Math.abs(out.blendFactor() - 0.2F) < 1e-5F, "PoseTransform copy preserves blend fields");
        out.lerp(b, 0.5F);
        require(out.blendMode() == BlendMode.ADD.ordinal() && Math.abs(out.blendFactor() - 0.5F) < 1e-5F, "PoseTransform lerp holds mode until a=1 and lerps factor");
        out.lerp(b, 1F);
        require(out.blendMode() == BlendMode.SCREEN.ordinal() && Math.abs(out.blendFactor() - 0.8F) < 1e-5F, "PoseTransform lerp switches mode at a=1");

        PoseTransform roundTrip = new PoseTransform();

        roundTrip.fromData(b.toData());
        require(roundTrip.equals(b), "PoseTransform blend data round-trips via legacy xavin_blend_* keys");
        roundTrip.identity();
        require(roundTrip.blendMode() == 0 && roundTrip.blendFactor() == 1F && roundTrip.isDefault(), "PoseTransform.identity resets blend fields");

        BillboardForm billboard = new BillboardForm();

        require(billboard.get("blend") instanceof ValueBlendPose, "BillboardForm exposes blend ValueBlendPose channel");
        LabelForm label = new LabelForm();

        require(label.get("blend") == null, "LabelForm skips form blend channel");

        ValueBlendPose blendValue = (ValueBlendPose) billboard.get("blend");

        blendValue.get().getOrCreate(IBlendBone.WHOLE_BONE).setBlendMode(BlendMode.OVERLAY.ordinal());
        blendValue.get().getOrCreate(IBlendBone.WHOLE_BONE).setBlendFactor(0.65F);

        ValueBlendPose loadedBlend = new ValueBlendPose("blend", new Pose());

        loadedBlend.fromData(blendValue.toData());
        require(loadedBlend.get().getOrCreate(IBlendBone.WHOLE_BONE).blendMode() == BlendMode.OVERLAY.ordinal(), "ValueBlendPose preserves WHOLE_BONE mode");
        require(Math.abs(loadedBlend.get().getOrCreate(IBlendBone.WHOLE_BONE).blendFactor() - 0.65F) < 1e-5F, "ValueBlendPose preserves WHOLE_BONE factor");
    }

    private static void testImpactClipAndQualityCaps()
    {
        ImpactClip clip = new ImpactClip();

        clip.duration.set(10);
        clip.envelope.enabled.set(false);
        clip.silhouette.set(0.85F);
        clip.silColor.set(0x112233);
        clip.bgColor.set(0xDDEEFF);
        clip.flash.set(0.5F);
        clip.shapesCount.set(14F);
        clip.shockwaveProgress.set(0.6F);

        MapType data = clip.toData().asMap();
        ImpactClip loaded = new ImpactClip();

        loaded.fromData(data);
        require(Math.abs(loaded.silhouette.get() - 0.85F) < 1e-5F, "ImpactClip preserves silhouette");
        require(loaded.silColor.get() == 0x112233 && loaded.bgColor.get() == 0xDDEEFF, "ImpactClip preserves palette colors");
        require(Math.abs(loaded.shapesCount.get() - 14F) < 1e-5F && Math.abs(loaded.shockwaveProgress.get() - 0.6F) < 1e-5F, "ImpactClip preserves shapes and shockwave");

        ImpactState.reset();
        require(!ImpactState.hasEffect(), "ImpactState starts inactive after reset");

        ClipContext<Clip, Position> ctx = new ClipContext<>()
        {
            @Override
            public boolean apply(Clip c, Position p)
            {
                return true;
            }
        };

        ctx.relativeTick = 2;
        ctx.transition = 0.5F;
        loaded.apply(ctx, new Position());
        require(ImpactState.active && ImpactState.hasEffect() && Math.abs(ImpactState.silhouette - 0.85F) < 1e-5F, "ImpactClip populates ImpactState on apply");

        ImpactState.reset();
        require(!ImpactState.hasEffect(), "ImpactState.reset clears per-frame effects");

        BBSSettings.vfxQuality.set(3);
        require(VfxQuality.getImpactBlurSamples() == 2 && VfxQuality.getImpactShapesMax() == 8 && VfxQuality.getSilhouetteScale() == 0.5F, "VfxQuality LOW impact caps");
        BBSSettings.vfxQuality.set(2);
        require(VfxQuality.getImpactBlurSamples() == 3 && VfxQuality.getImpactShapesMax() == 16 && VfxQuality.getSilhouetteScale() == 0.5F, "VfxQuality MEDIUM impact caps");
        BBSSettings.vfxQuality.set(1);
        require(VfxQuality.getImpactBlurSamples() == 5 && VfxQuality.getImpactShapesMax() == 24 && VfxQuality.getSilhouetteScale() == 1F, "VfxQuality HIGH impact caps");
        BBSSettings.vfxQuality.set(0);
    }


    private static void testDomeFormAndAllVfxQualityTiers()
    {
        FormArchitect forms = new FormArchitect();
        forms.register(Link.bbs("dome"), DomeForm.class);
        forms.alias(Link.create("bbslezy:dome"), Link.bbs("dome"));

        MapType domeData = new MapType();

        domeData.putString("id", "bbslezy:dome");
        domeData.putFloat("max_radius", 14F);
        domeData.putBool("cracks", true);
        domeData.putFloat("crack_glow", 2.5F);
        domeData.putInt("segments", 64);
        domeData.putFloat("rim_power", 4.2F);

        Form loaded = forms.fromData(domeData);
        require(loaded instanceof DomeForm, "FormArchitect loads bbslezy:dome via alias");

        DomeForm loadedDome = (DomeForm) loaded;
        require(Math.abs(loadedDome.maxRadius.get() - 14F) < 1e-5F, "DomeForm preserves maxRadius");
        require(loadedDome.cracks.get(), "DomeForm preserves cracks");
        require(Math.abs(loadedDome.crackGlow.get() - 2.5F) < 1e-5F, "DomeForm preserves crackGlow");
        require(loadedDome.segments.get() == 64, "DomeForm preserves segments");
        require(Math.abs(loadedDome.rimPower.get() - 4.2F) < 1e-5F, "DomeForm preserves rimPower");

        ClipFactory clips = new ClipFactory();
        clips.register(Link.bbs("impact"), ImpactClip.class, null);
        clips.alias(Link.create("bbslezy:impact"), Link.bbs("impact"));
        require(clips.create(Link.create("bbslezy:impact")) instanceof ImpactClip, "ClipFactory loads bbslezy:impact via alias");

        /* Verify all VfxQuality tier getters across Low/Medium/High and export override */
        BBSSettings.vfxQuality.set(3);
        require(VfxQuality.getSmokeSteps() == 8 && VfxQuality.getCracksSteps() == 10, "VfxQuality LOW smoke/cracks steps");
        require(Math.abs(VfxQuality.getParticleThrottle() - 0.35F) < 1e-5F, "VfxQuality LOW particle throttle");
        require(VfxQuality.getPhysMaxBodiesCap(0) == 2000 && VfxQuality.getPhysMaxBodiesCap(150) == 150, "VfxQuality LOW phys body cap");

        BBSSettings.vfxQuality.set(2);
        require(VfxQuality.getSmokeSteps() == 14 && VfxQuality.getCracksSteps() == 16, "VfxQuality MEDIUM smoke/cracks steps");
        require(Math.abs(VfxQuality.getParticleThrottle() - 0.65F) < 1e-5F, "VfxQuality MEDIUM particle throttle");
        require(VfxQuality.getPhysMaxBodiesCap(0) == 5000, "VfxQuality MEDIUM phys body cap");

        BBSSettings.vfxQuality.set(1);
        require(VfxQuality.getSmokeSteps() == 20 && VfxQuality.getCracksSteps() == 24, "VfxQuality HIGH smoke/cracks steps");
        require(Math.abs(VfxQuality.getParticleThrottle() - 1F) < 1e-5F, "VfxQuality HIGH particle throttle");
        require(VfxQuality.getPhysMaxBodiesCap(0) == 0, "VfxQuality HIGH unlimited phys body cap");
        require(VfxQuality.resolveTier(3, VfxQuality.TIER_LOW, true) == VfxQuality.TIER_HIGH, "Exporting overrides Low setting to TIER_HIGH");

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
