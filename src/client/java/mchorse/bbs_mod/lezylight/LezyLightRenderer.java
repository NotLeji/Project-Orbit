package mchorse.bbs_mod.lezylight;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.VideoExportSession;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.lights.AmbientLightForm;
import mchorse.bbs_mod.forms.forms.lights.AreaLightForm;
import mchorse.bbs_mod.forms.forms.lights.PointLightForm;
import mchorse.bbs_mod.forms.forms.lights.SpotLightForm;
import mchorse.bbs_mod.forms.forms.lights.values.LightFactories;
import mchorse.bbs_mod.forms.renderers.lights.AmbientLightFormRenderer;
import mchorse.bbs_mod.forms.renderers.lights.AreaLightFormRenderer;
import mchorse.bbs_mod.forms.renderers.lights.PointLightFormRenderer;
import mchorse.bbs_mod.forms.renderers.lights.SpotLightFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lezylight.collect.BounceLight;
import mchorse.bbs_mod.lezylight.collect.DisabledLightSweeper;
import mchorse.bbs_mod.lezylight.collect.FilmLightTracker;
import mchorse.bbs_mod.lezylight.collect.GlassDispersion;
import mchorse.bbs_mod.lezylight.collect.GlassFormCollector;
import mchorse.bbs_mod.lezylight.collect.WaterLight;
import mchorse.bbs_mod.lezylight.iris.IrisCompat;
import mchorse.bbs_mod.lezylight.iris.PackLightUploader;
import mchorse.bbs_mod.lezylight.iris.PackPatcher;
import mchorse.bbs_mod.lezylight.render.CategoryMask;
import mchorse.bbs_mod.lezylight.render.CharacterMask;
import mchorse.bbs_mod.lezylight.render.GizmoPass;
import mchorse.bbs_mod.lezylight.render.GroupMask;
import mchorse.bbs_mod.lezylight.render.LightCompositor;
import mchorse.bbs_mod.lezylight.render.VolumetricPass;
import mchorse.bbs_mod.lezylight.shadow.ShadowAtlas;
import mchorse.bbs_mod.lezylight.shadow.ShadowMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.forms.editors.panels.lights.UIAmbientLightFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.lights.UIAreaLightFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.lights.UILightForm;
import mchorse.bbs_mod.ui.forms.editors.panels.lights.UILightStructKeyframeFactory;
import mchorse.bbs_mod.ui.forms.editors.panels.lights.UIPointLightFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.lights.UISpotLightFormPanel;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/**
 * Client lifecycle bootstrap for LezyLight renderers, UI editors, collectors, and world-render hooks.
 */
public final class LezyLightRenderer
{
    private static final Logger LOG = LoggerFactory.getLogger("lezylight");
    private static final Pattern TILE_DEF = Pattern.compile("LEZY_TILE\\s*=\\s*([0-9.]+)");
    private static final Pattern NEAR_DEF = Pattern.compile("LEZY_NEAR\\s*=\\s*([0-9.]+)");

    private static boolean shadowPassActive;
    private static boolean maskCapturing;


    /**
     * Returns whether LezyLight's shadow-map render pass is currently active.
     */
    public static boolean isShadowPassActive()
    {
        return shadowPassActive || ShadowMapper.isActive();
    }


    /**
     * Sets whether LezyLight's shadow-map render pass is currently active.
     */
    public static void setShadowPassActive(boolean active)
    {
        shadowPassActive = active;
    }


    /**
     * Returns whether a character or group mask re-render pass is currently capturing.
     */
    public static boolean isMaskCapturing()
    {
        return maskCapturing || CharacterMask.isCapturing();
    }


    /**
     * Sets whether a character or group mask re-render pass is currently capturing.
     */
    public static void setMaskCapturing(boolean active)
    {
        maskCapturing = active;
    }


    /**
     * Registers Part 1 client renderers, form editors, keyframe factories, l10n, and world-render hooks.
     */
    public static void register()
    {
        LezyLightAPI.setExportCheck(() -> VideoExportSession.isAnyExportActive()
            || BBSModClient.isCapturingFrames()
            || (BBSModClient.getVideoRecorder() != null && BBSModClient.getVideoRecorder().isRecording()));
        LezyLightAPI.setExportReadyCheck(ShadowMapper::isReadyForExport);

        WorldRenderEvents.START.register((context) ->
        {
            PerfProfiler.frame();
            FilmLightTracker.beginFrame();

            ClientWorld world = MinecraftClient.getInstance().world;

            if (world != null)
            {
                Light.updateEffectClock((world.getTime() % 100_000L + context.tickCounter().getTickDelta(false)) / 20F);
            }

            if (IrisCompat.packInUse())
            {
                Vec3d cam = context.camera().getPos();
                List<Light> startLights = LightRegistry.getLights(cam.x, cam.y, cam.z, PackLightUploader.MAX_LIGHTS);
                boolean enabled = LezyLightAPI.isEnabled();
                boolean activePackLights = enabled && !startLights.isEmpty();

                if (activePackLights && !PerfProfiler.skip(PerfProfiler.Feature.SHADOWS))
                {
                    Matrix4f viewProj = new Matrix4f(context.projectionMatrix()).mul(context.positionMatrix());

                    PerfProfiler.begin(PerfProfiler.Section.SHADOWS);
                    ShadowMapper.renderAll(startLights, viewProj);
                    PerfProfiler.end(PerfProfiler.Section.SHADOWS);
                }

                if (activePackLights)
                {
                    VolumetricPass.snapshotPackLights(startLights);

                    if (!PerfProfiler.skip(PerfProfiler.Feature.MASKS))
                    {
                        PerfProfiler.begin(PerfProfiler.Section.MASKS);

                        if (CategoryMask.anyGroupFilteredLight(startLights))
                        {
                            CategoryMask.capture(context);
                        }
                        else
                        {
                            CategoryMask.clearIfDirty();
                        }

                        if (PackPatcher.isCurrentPackPatched()
                            && CharacterMask.needsCapture(startLights))
                        {
                            CharacterMask.capture(context);
                        }
                        else
                        {
                            CharacterMask.clearIfDirty();
                        }

                        PerfProfiler.end(PerfProfiler.Section.MASKS);
                    }
                }
                else
                {
                    VolumetricPass.clearPackSnapshot();
                    CategoryMask.clearIfDirty();
                    CharacterMask.clearIfDirty();
                }

                PerfProfiler.begin(PerfProfiler.Section.PACK_UPLOAD);
                PackLightUploader.upload(
                    !activePackLights || PerfProfiler.skip(PerfProfiler.Feature.PACK_LIGHTS)
                        ? Collections.emptyList()
                        : startLights,
                    context.camera().getPos(),
                    context.positionMatrix(),
                    context.projectionMatrix());
                PerfProfiler.end(PerfProfiler.Section.PACK_UPLOAD);
            }

            PerfProfiler.begin(PerfProfiler.Section.REGISTRY);
            LightRegistry.beginFrame();
            GlassFormCollector.beginFrame();
            DisabledLightSweeper.sweep();
            PerfProfiler.end(PerfProfiler.Section.REGISTRY);
        });

        verifyModelConstants();

        WorldRenderEvents.LAST.register((context) ->
        {
            if (!LezyLightAPI.isEnabled() || LightRegistry.getLights().isEmpty())
            {
                CharacterMask.clearIfDirty();
                CategoryMask.clearIfDirty();
                GroupMask.clearIfDirty();
                PerfProfiler.endFrame();

                return;
            }

            PerfProfiler.begin(PerfProfiler.Section.EFFECTS);
            GlassDispersion.process(context);
            BounceLight.process(context);
            WaterLight.process(context);
            PerfProfiler.end(PerfProfiler.Section.EFFECTS);

            List<Light> lastLights = LightRegistry.getLights();

            PerfProfiler.begin(PerfProfiler.Section.MASKS);

            if (!IrisCompat.packInUse() || !PackPatcher.isCurrentPackPatched())
            {
                if (CharacterMask.needsCapture(lastLights))
                {
                    CharacterMask.capture(context);
                }
                else
                {
                    CharacterMask.clearIfDirty();
                }
            }

            GroupMask.capture(context);
            PerfProfiler.end(PerfProfiler.Section.MASKS);

            PerfProfiler.begin(PerfProfiler.Section.SHADOWS);
            LightCompositor.render(context);
            PerfProfiler.end(PerfProfiler.Section.SHADOWS);

            PerfProfiler.begin(PerfProfiler.Section.VOLUMETRIC);
            VolumetricPass.render(context);
            PerfProfiler.end(PerfProfiler.Section.VOLUMETRIC);
            PerfProfiler.endFrame();
        });

        WorldRenderEvents.AFTER_TRANSLUCENT.register(GizmoPass::renderAndClear);

        registerFormRenderersAndUI();
    }


    private static void registerFormRenderersAndUI()
    {

        FormUtilsClient.register(AreaLightForm.class, AreaLightFormRenderer::new);
        FormUtilsClient.register(AmbientLightForm.class, AmbientLightFormRenderer::new);
        FormUtilsClient.register(PointLightForm.class, PointLightFormRenderer::new);
        FormUtilsClient.register(SpotLightForm.class, SpotLightFormRenderer::new);

        BBSMod.events.register(new LightKeys());
        LightKeys.apply(BBSModClient.getL10n());

        UIKeyframeFactory.register(LightFactories.AIR, (keyframe, editor) ->
            new UILightStructKeyframeFactory<>(keyframe, editor, new IKey[]
            {
                LightKeys.BEAM, LightKeys.HAZE, LightKeys.DUST, LightKeys.MOTE_SIZE,
                LightKeys.PRISM, LightKeys.PRISM_SCALE, LightKeys.BOUNCE
            }));
        UIKeyframeFactory.register(LightFactories.STYLE, (keyframe, editor) ->
            new UILightStructKeyframeFactory<>(keyframe, editor, new IKey[]
            {
                LightKeys.RIM, LightKeys.RIM_WIDTH, LightKeys.GRAZING_SHEEN, LightKeys.TRANSLUCENCY,
                LightKeys.OUTLINE, LightKeys.OUTLINE_WIDTH, LightKeys.OUTLINE_BLUR,
                LightKeys.OUTLINE_INNER, LightKeys.OUTLINE_TARGET, LightKeys.OUTLINE_BLEND
            }));
        UIKeyframeFactory.register(LightFactories.TOON, (keyframe, editor) ->
            new UILightStructKeyframeFactory<>(keyframe, editor, new IKey[]
            {
                LightKeys.TOON_SHADING, LightKeys.EDGE_SOFTNESS,
                LightKeys.SHADOW_TINT, LightKeys.SHADOW_BRIGHTNESS
            }));
        UIKeyframeFactory.register(LightFactories.BARN, (keyframe, editor) ->
            new UILightStructKeyframeFactory<>(keyframe, editor, new IKey[]
            {
                LightKeys.BARN_TOP, LightKeys.BARN_BOTTOM, LightKeys.BARN_LEFT,
                LightKeys.BARN_RIGHT, LightKeys.SOFTNESS
            }));

        UIFormEditor.register(AreaLightForm.class, () -> new UILightForm<>(
            UIAreaLightFormPanel::new, LightKeys.AREA_LIGHT, LightIcons.AREA, true));
        UIFormEditor.register(AmbientLightForm.class, () -> new UILightForm<>(
            UIAmbientLightFormPanel::new, LightKeys.AMBIENT_LIGHT, LightIcons.AMBIENT, false));
        UIFormEditor.register(PointLightForm.class, () -> new UILightForm<>(
            UIPointLightFormPanel::new, LightKeys.POINT_LIGHT, LightIcons.POINT, true));
        UIFormEditor.register(SpotLightForm.class, () -> new UILightForm<>(
            UISpotLightFormPanel::new, LightKeys.SPOT_LIGHT, LightIcons.SPOT, true));
    }


    private static void verifyModelConstants()
    {
        try (InputStream stream = LezyLightRenderer.class.getResourceAsStream(
            "/assets/bbs/shaders/include/lezylight_model.glsl"))
        {
            if (stream == null)
            {
                return;
            }

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8)))
            {
                String line;

                while ((line = reader.readLine()) != null)
                {
                    Matcher tile = TILE_DEF.matcher(line);

                    if (tile.find() && Math.abs(Float.parseFloat(tile.group(1)) - ShadowAtlas.DEFAULT_TILE_SIZE) > 0.01F)
                    {
                        LOG.error("Shader LEZY_TILE {} disagrees with ShadowAtlas.DEFAULT_TILE_SIZE {}",
                            tile.group(1), ShadowAtlas.DEFAULT_TILE_SIZE);
                    }

                    Matcher near = NEAR_DEF.matcher(line);

                    if (near.find() && Math.abs(Float.parseFloat(near.group(1)) - ShadowAtlas.NEAR) > 0.0001F)
                    {
                        LOG.error("Shader LEZY_NEAR {} disagrees with ShadowAtlas.NEAR {}",
                            near.group(1), ShadowAtlas.NEAR);
                    }
                }
            }
        }
        catch (Throwable ignored)
        {}
    }


    private LezyLightRenderer()
    {}
}
