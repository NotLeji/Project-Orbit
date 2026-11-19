package mchorse.bbs_mod.lezylight;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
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
import mchorse.bbs_mod.lezylight.render.GizmoPass;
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

/**
 * Client lifecycle bootstrap for LezyLight renderers, UI editors, collectors, and world-render hooks.
 */
public final class LezyLightRenderer
{
    private static boolean shadowPassActive;
    private static boolean maskCapturing;


    /**
     * Returns whether LezyLight's shadow-map render pass is currently active.
     */
    public static boolean isShadowPassActive()
    {
        return shadowPassActive;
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
        return maskCapturing;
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
        WorldRenderEvents.START.register((context) ->
        {
            PerfProfiler.frame();
            FilmLightTracker.beginFrame();

            ClientWorld world = MinecraftClient.getInstance().world;

            if (world != null)
            {
                Light.updateEffectClock((world.getTime() % 100_000L + context.tickCounter().getTickDelta(false)) / 20F);
            }

            PerfProfiler.begin(PerfProfiler.Section.REGISTRY);
            LightRegistry.beginFrame();
            GlassFormCollector.beginFrame();
            DisabledLightSweeper.sweep();
            PerfProfiler.end(PerfProfiler.Section.REGISTRY);
        });

        WorldRenderEvents.LAST.register((context) ->
        {
            PerfProfiler.begin(PerfProfiler.Section.EFFECTS);
            GlassDispersion.process(context);
            BounceLight.process(context);
            WaterLight.process(context);
            PerfProfiler.end(PerfProfiler.Section.EFFECTS);
            PerfProfiler.endFrame();
        });

        WorldRenderEvents.AFTER_TRANSLUCENT.register(GizmoPass::renderAndClear);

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


    private LezyLightRenderer()
    {}
}
