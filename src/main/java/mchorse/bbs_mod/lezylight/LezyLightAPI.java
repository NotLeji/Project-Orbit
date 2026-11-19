package mchorse.bbs_mod.lezylight;

import mchorse.bbs_mod.BBSSettings;

import java.util.function.BooleanSupplier;

/**
 * Public per-frame light submission API and shared quality preset accessors.
 */
public final class LezyLightAPI
{
    public static final int DEFAULT_QUALITY_PRESET = 1;
    public static final int MAX_QUALITY_PRESET = 3;
    public static final int DEFAULT_EXPORT_QUALITY_PRESET = 3;
    public static final int MAX_EXPORT_QUALITY_PRESET = 4;
    public static final int DEFAULT_ACTOR_PRESET = 1;
    public static final int MAX_ACTOR_PRESET = 3;
    public static final int OPT_OFF = 0;
    public static final int OPT_AUTO = 1;
    public static final int OPT_ON = 2;
    public static final long EXPORT_WARMUP_MS = 350L;

    private static final int[] PRESET_TILE = {512, 1024, 2048, 2048};
    private static final int[] PRESET_MEMORY = {0, 2, 2, 2};
    private static final int[] PRESET_FILTER = {0, 1, 2, 3};
    private static final int[] PRESET_SHADOW_BUDGET = {4, 8, Integer.MAX_VALUE, Integer.MAX_VALUE};
    private static final float[] PRESET_POINT_SHADOW_DIST = {24F, Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
    private static final int[] PRESET_DYN_CADENCE = {3, 2, 1, 1};
    private static final int[] PRESET_REBAKE_BUDGET = {1, 2, 4, 4};
    private static final int[] PRESET_MAX_BEAMS = {4, 8, 14, 14};
    private static final int[] PRESET_EFFECT_LIGHTS = {4, 8, Integer.MAX_VALUE, Integer.MAX_VALUE};
    private static final float[] PRESET_VOL_DENSITY = {2F, 4F, 6F, 8F};
    private static final float[] PRESET_VOL_MIN = {8F, 16F, 24F, 32F};
    private static final float[] PRESET_VOL_MAX = {24F, 64F, 96F, 128F};
    private static final float[] PRESET_VOL_MAX_BRIGHT = {32F, 96F, 128F, 160F};
    private static final int[] PRESET_VOL_DIVISOR = {4, 2, 2, 2};

    private static BooleanSupplier exportCheck = () -> false;
    private static BooleanSupplier exportReadyCheck = () -> true;


    /**
     * Registers a client predicate reporting whether video export or recording is active.
     */
    public static void setExportCheck(BooleanSupplier check)
    {
        exportCheck = check == null ? () -> false : check;
    }


    /**
     * Registers a client predicate reporting whether shadow maps have settled for export.
     */
    public static void setExportReadyCheck(BooleanSupplier check)
    {
        exportReadyCheck = check == null ? () -> true : check;
    }


    /**
     * Returns whether video export or recording is currently active.
     */
    public static boolean isExporting()
    {
        return exportCheck.getAsBoolean();
    }


    /**
     * Returns whether shadow atlas and rebakes have finished settling for export capture.
     */
    public static boolean isExportShadowReady()
    {
        return !isEnabled() || exportReadyCheck.getAsBoolean();
    }


    /**
     * Returns minimum warmup delay in milliseconds needed when export switches quality preset.
     */
    public static long exportWarmupDelayMs()
    {
        if (!isEnabled() || LightRegistry.getLights().isEmpty()
            || BBSSettings.lezyLightExportQualityPreset == null)
        {
            return 0L;
        }

        int exportPreset = BBSSettings.lezyLightExportQualityPreset.get();

        if (exportPreset <= 0)
        {
            return 0L;
        }

        int previewPreset = BBSSettings.lezyLightQualityPreset == null ? DEFAULT_QUALITY_PRESET
            : Math.max(0, Math.min(BBSSettings.lezyLightQualityPreset.get(), MAX_QUALITY_PRESET));

        return Math.min(exportPreset - 1, MAX_QUALITY_PRESET) != previewPreset ? EXPORT_WARMUP_MS : 0L;
    }


    /**
     * Returns whether LezyLight rendering and collection are enabled.
     */
    public static boolean isEnabled()
    {
        return BBSSettings.lezyLightEnabled == null || BBSSettings.lezyLightEnabled.get();
    }


    /**
     * Returns the clamped quality preset index, honoring export preset override while exporting.
     */
    public static int qualityPreset()
    {
        if (isExporting() && BBSSettings.lezyLightExportQualityPreset != null)
        {
            int exportPreset = BBSSettings.lezyLightExportQualityPreset.get();

            if (exportPreset > 0)
            {
                return Math.max(0, Math.min(exportPreset - 1, MAX_QUALITY_PRESET));
            }
        }

        return BBSSettings.lezyLightQualityPreset == null ? DEFAULT_QUALITY_PRESET
            : Math.max(0, Math.min(BBSSettings.lezyLightQualityPreset.get(), MAX_QUALITY_PRESET));
    }


    /**
     * Returns the requested shadow tile resolution in texels.
     */
    public static int shadowTileSize()
    {
        return PRESET_TILE[qualityPreset()];
    }


    /**
     * Returns the maximum atlas memory ladder step.
     */
    public static int shadowMemoryStep()
    {
        return PRESET_MEMORY[qualityPreset()];
    }


    /**
     * Returns the shadow filtering quality step (0..3).
     */
    public static int shadowFilterStep()
    {
        return PRESET_FILTER[qualityPreset()];
    }


    /**
     * Returns the maximum number of shadowed lights allowed for the active quality preset.
     */
    public static int shadowBudget()
    {
        return PRESET_SHADOW_BUDGET[qualityPreset()];
    }


    /**
     * Returns the maximum camera distance at which cube/point lights cast shadows.
     */
    public static float pointShadowMaxDistance()
    {
        return PRESET_POINT_SHADOW_DIST[qualityPreset()];
    }


    /**
     * Returns the frame cadence for dynamic shadow and actor-tile redraws (1 during export).
     */
    public static int dynCadence()
    {
        return isExporting() ? 1 : PRESET_DYN_CADENCE[qualityPreset()];
    }


    /**
     * Returns the maximum number of static shadow rebakes and occluder builds per frame.
     */
    public static int rebakeBudget()
    {
        return PRESET_REBAKE_BUDGET[qualityPreset()];
    }


    /**
     * Returns the maximum number of volumetric beam marches per frame.
     */
    public static int maxBeams()
    {
        return PRESET_MAX_BEAMS[qualityPreset()];
    }


    /**
     * Returns the maximum number of lights processed by bounce, water, and dispersion effects.
     */
    public static int effectLights()
    {
        return PRESET_EFFECT_LIGHTS[qualityPreset()];
    }


    /**
     * Returns volumetric march samples per travelled block.
     */
    public static float volStepsPerBlock()
    {
        return PRESET_VOL_DENSITY[qualityPreset()];
    }


    /**
     * Returns the volumetric step floor.
     */
    public static float volMinSteps()
    {
        return PRESET_VOL_MIN[qualityPreset()];
    }


    /**
     * Returns the volumetric step ceiling.
     */
    public static float volMaxSteps()
    {
        return PRESET_VOL_MAX[qualityPreset()];
    }


    /**
     * Returns the volumetric step ceiling for bright beams.
     */
    public static float volMaxStepsBright()
    {
        return PRESET_VOL_MAX_BRIGHT[qualityPreset()];
    }


    /**
     * Returns the volumetric framebuffer resolution divisor for the active quality preset.
     */
    public static int volDivisor()
    {
        return PRESET_VOL_DIVISOR[qualityPreset()];
    }


    /**
     * Returns whether 16-bit depth storage is requested for the shadow atlas.
     */
    public static boolean shadowDepth16()
    {
        return BBSSettings.lezyLightDepth16 != null && BBSSettings.lezyLightDepth16.get();
    }


    /**
     * Returns the shadow & culling optimization mode (0 = Off, 1 = Auto, 2 = On).
     */
    public static int fastShadowsMode()
    {
        return BBSSettings.lezyLightFastShadows == null ? OPT_AUTO
            : Math.max(OPT_OFF, Math.min(BBSSettings.lezyLightFastShadows.get(), OPT_ON));
    }


    /**
     * Returns whether aggressive shadow caching is explicitly forced on.
     */
    public static boolean fastShadows()
    {
        return fastShadowsMode() == OPT_ON;
    }


    /**
     * Returns the clamped actor second-layer shadow preset (0..3).
     */
    public static int actorPreset()
    {
        return BBSSettings.lezyLightActorPreset == null ? DEFAULT_ACTOR_PRESET
            : Math.max(0, Math.min(BBSSettings.lezyLightActorPreset.get(), MAX_ACTOR_PRESET));
    }


    /**
     * Returns whether actor-fitted shadow tiles are enabled.
     */
    public static boolean qualityActorTiles()
    {
        return actorPreset() > 0;
    }


    /**
     * Returns the fit-cone tightening scale for actor-fitted shadow maps.
     */
    public static float actorFitScale()
    {
        return actorPreset() >= 3 ? 0.65F : (actorPreset() >= 2 ? 0.75F : 1F);
    }


    /**
     * Submits an omnidirectional point light for the current frame.
     */
    public static Light point(double x, double y, double z, float r, float g, float b, float intensity, float range)
    {
        Light light = LightRegistry.submit();

        if (light == null)
        {
            return null;
        }

        light.type = Light.Type.POINT;
        light.x = x;
        light.y = y;
        light.z = z;
        light.r = r;
        light.g = g;
        light.b = b;
        light.intensity = intensity;
        light.range = range;

        return light;
    }


    /**
     * Submits a spherical area light for the current frame.
     */
    public static Light sphere(double x, double y, double z, float radius, float r, float g, float b, float intensity, float range)
    {
        Light light = LightRegistry.submit();

        if (light == null)
        {
            return null;
        }

        light.type = Light.Type.AREA;
        light.areaShape = Light.AreaShape.SPHERE;
        light.x = x;
        light.y = y;
        light.z = z;
        light.width = Math.max(0.01F, radius * 2F);
        light.r = r;
        light.g = g;
        light.b = b;
        light.intensity = intensity;
        light.range = range;

        return light;
    }


    /**
     * Submits a directed cone spotlight for the current frame.
     */
    public static Light spot(double x, double y, double z, float dirX, float dirY, float dirZ,
        float angle, float innerAngle, float r, float g, float b, float intensity, float range)
    {
        Light light = LightRegistry.submit();

        if (light == null)
        {
            return null;
        }

        light.type = Light.Type.SPOT;
        light.x = x;
        light.y = y;
        light.z = z;
        light.dirX = dirX;
        light.dirY = dirY;
        light.dirZ = dirZ;
        light.normaliseDirection();
        light.setCone(angle, innerAngle);
        light.r = r;
        light.g = g;
        light.b = b;
        light.intensity = intensity;
        light.range = range;

        return light;
    }


    /**
     * Submits a rectangular area emitter for the current frame.
     */
    public static Light rect(double x, double y, double z, float dirX, float dirY, float dirZ,
        float width, float height, float r, float g, float b, float intensity, float range)
    {
        Light light = LightRegistry.submit();

        if (light == null)
        {
            return null;
        }

        light.type = Light.Type.AREA;
        light.areaShape = Light.AreaShape.RECT;
        light.x = x;
        light.y = y;
        light.z = z;
        light.dirX = dirX;
        light.dirY = dirY;
        light.dirZ = dirZ;
        light.normaliseDirection();
        light.width = width;
        light.height = height;
        light.r = r;
        light.g = g;
        light.b = b;
        light.intensity = intensity;
        light.range = range;

        return light;
    }


    /**
     * Submits a tubular area emitter for the current frame.
     */
    public static Light tube(double x, double y, double z, float dirX, float dirY, float dirZ,
        float length, float thickness, float r, float g, float b, float intensity, float range)
    {
        Light light = LightRegistry.submit();

        if (light == null)
        {
            return null;
        }

        light.type = Light.Type.AREA;
        light.areaShape = Light.AreaShape.TUBE;
        light.x = x;
        light.y = y;
        light.z = z;
        light.dirX = dirX;
        light.dirY = dirY;
        light.dirZ = dirZ;
        light.normaliseDirection();
        light.width = length;
        light.thickness = thickness;
        light.r = r;
        light.g = g;
        light.b = b;
        light.intensity = intensity;
        light.range = range;

        return light;
    }


    /**
     * Submits a bounded ambient fill volume for the current frame.
     */
    public static Light ambientZone(double x, double y, double z, float radius, float r, float g, float b, float intensity)
    {
        Light light = LightRegistry.submit();

        if (light == null)
        {
            return null;
        }

        light.type = Light.Type.AMBIENT;
        light.x = x;
        light.y = y;
        light.z = z;
        light.range = radius;
        light.r = r;
        light.g = g;
        light.b = b;
        light.intensity = intensity;
        light.shadows = false;

        return light;
    }


    /**
     * Submits a raw pooled light for manual configuration.
     */
    public static Light submit()
    {
        return LightRegistry.submit();
    }


    /**
     * Returns the number of lights submitted in the current frame.
     */
    public static int getLightCount()
    {
        return LightRegistry.getCount();
    }


    private LezyLightAPI()
    {}
}
