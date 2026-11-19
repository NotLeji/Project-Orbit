package mchorse.bbs_mod.lezylight.collect;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.lights.AmbientLightForm;
import mchorse.bbs_mod.forms.forms.lights.AreaLightForm;
import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.forms.forms.lights.PointLightForm;
import mchorse.bbs_mod.forms.forms.lights.SpotLightForm;
import mchorse.bbs_mod.forms.forms.lights.values.LightAir;
import mchorse.bbs_mod.forms.forms.lights.values.LightBarn;
import mchorse.bbs_mod.forms.forms.lights.values.LightStyle;
import mchorse.bbs_mod.forms.forms.lights.values.LightToon;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.lezylight.LampKey;
import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.LezyLightRenderer;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.LightPresets;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.colors.Color;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Collects rendered {@link LightForm} instances into {@link LightRegistry} in absolute MC 1.21.1 world space.
 */
public final class FormLightCollector
{
    /**
     * Converts a MC 1.21.1 camera-relative unrotated model-block matrix into absolute world position.
     */
    public static void applyModelBlockTransform(Light light, Matrix4f matrix, Vec3d cameraPos)
    {
        Vector4f origin = matrix.transform(new Vector4f(0F, 0F, 0F, 1F));

        light.x = origin.x + cameraPos.x;
        light.y = origin.y + cameraPos.y;
        light.z = origin.z + cameraPos.z;
    }


    /**
     * Registers {@code form} into {@link LightRegistry} when rendered in an active world pass.
     */
    public static void collect(LightForm form, FormRenderingContext context)
    {
        if (!shouldCollect(form, context))
        {
            if (context != null && (context.ui || context.type == FormRenderType.PREVIEW))
            {
                LightRegistry.touchAll();
                refreshSnapshot(form);
            }

            return;
        }

        Light light = LightRegistry.submit(lampKey(form, context));

        if (light == null)
        {
            return;
        }

        light.formId = form.vfxId.get();

        boolean modelBlock = context.type == FormRenderType.MODEL_BLOCK;
        MatrixStack stack = !modelBlock && context.world != null ? context.world : context.stack;
        Matrix4f matrix = stack.peek().getPositionMatrix();
        Vector4f forward = matrix.transform(new Vector4f(0F, 0F, 1F, 0F));
        Vector4f up = matrix.transform(new Vector4f(0F, 1F, 0F, 0F));

        if (modelBlock)
        {
            Vec3d cameraPos = MinecraftClient.getInstance().gameRenderer.getCamera().getPos();

            applyModelBlockTransform(light, matrix, cameraPos);
            light.sourceBlock = ModelBlockRenderTracker.get();

            if (LightRegistry.isKilled(light.sourceBlock))
            {
                LightRegistry.discard(light);

                return;
            }
        }
        else
        {
            Vector4f origin = matrix.transform(new Vector4f(0F, 0F, 0F, 1F));

            light.x = origin.x;
            light.y = origin.y;
            light.z = origin.z;
        }

        light.dirX = forward.x;
        light.dirY = forward.y;
        light.dirZ = forward.z;
        light.upX = up.x;
        light.upY = up.y;
        light.upZ = up.z;
        light.normaliseDirection();

        copyParams(form, light);
    }


    /**
     * Immediately pushes editor form changes into both persisted and active registry entries.
     */
    public static void refreshFromForm(LightForm lightForm)
    {
        if (lightForm.air instanceof BaseValueBasic<?> basic)
        {
            LightPresets.syncRuntime(basic);
        }

        if (lightForm.style instanceof BaseValueBasic<?> basic)
        {
            LightPresets.syncRuntime(basic);
        }

        if (lightForm.toon instanceof BaseValueBasic<?> basic)
        {
            LightPresets.syncRuntime(basic);
        }

        Light persisted = LightRegistry.findPersistedByFormId(lightForm.ensureVfxId());

        if (persisted != null)
        {
            copyParams(lightForm, persisted);
        }

        Light active = LightRegistry.findActiveByFormId(lightForm.ensureVfxId());

        if (active != null)
        {
            copyParams(lightForm, active);
        }
    }


    private static Object lampKey(LightForm form, FormRenderingContext context)
    {
        String formId = form.ensureVfxId();

        if (context != null && context.entity instanceof MCEntity mc)
        {
            return LampKey.ofUuid(mc.getMcEntity().getUuid(), formId);
        }

        if (context != null && context.entity != null)
        {
            return LampKey.ofEntity(context.entity, formId);
        }

        return LampKey.ofForm(form, formId);
    }


    private static void refreshSnapshot(Form form)
    {
        if (form instanceof LightForm lightForm)
        {
            refreshFromForm(lightForm);
        }
    }


    private static void copyParams(LightForm form, Light light)
    {
        Color color = form.effectiveColor();

        light.r = color.r;
        light.g = color.g;
        light.b = color.b;
        light.intensity = form.intensity.get() * color.a;
        light.flicker = form.flicker.get();
        light.flickerSpeed = form.flickerSpeed.get();

        if (light.flicker > 0.001F)
        {
            World world = MinecraftClient.getInstance().world;
            float t = (world == null ? 0L : world.getTime()) * 0.15F * light.flickerSpeed;
            int i = (int) Math.floor(t);
            float f = t - i;
            int seed = System.identityHashCode(form);
            float from = hashFlicker(i + seed);
            float to = hashFlicker(i + 1 + seed);
            float n = from + (to - from) * f * f * (3F - 2F * f);

            light.intensity *= Math.max(1F - light.flicker * n * 1.5F, 0F);
        }

        light.range = form.range.get();
        light.falloffMode = form.falloffPhysical.get() ? 1 : 0;
        light.shadows = form.shadows.get();
        light.shadowSoft = form.shadowSoftness.get();

        LightAir air = form.air.get();
        LightStyle style = form.style.get();
        LightToon toon = form.toon.get();

        light.volumetric = air.beam;
        light.haze = air.haze;
        light.dust = air.dust;
        light.dustSize = air.dustSize;
        light.dispersion = air.prism;
        light.dispersionScale = air.prismScale;
        light.bounce = air.bounce;
        light.flare = form.flare.get();
        light.flareStyle = form.flareStyle.get();
        light.translucency = style.translucency;
        light.iesProfile = form.iesProfile.get();
        light.rim = style.rim;
        light.rimWidth = style.rimWidth;
        light.specRim = style.sheen;
        light.outline = style.outline;
        light.outlineWidth = style.outlineWidth;
        light.outlineBlur = style.outlineBlur;
        light.outlineInner = style.outlineInner;
        light.outlineTarget = style.outlineTarget;
        light.outlineBlend = style.outlineBlend;
        light.cel = toon.enabled;
        light.celSoftness = toon.softness;
        light.celShadowShift = toon.shadowTint;
        light.celShadowLevel = toon.shadowLevel;
        light.affectBlocks = form.affectBlocks.get();
        light.affectEntities = form.affectEntities.get();
        light.groups.clear();
        light.groups.addAll(form.groups.get());
        light.groupFilter = form.groupFilter.get();

        fillShape(form, light);
    }


    private static float hashFlicker(int i)
    {
        int h = i * 73856093;

        h ^= h >>> 13;
        h *= 0x85ebca6b;
        h ^= h >>> 16;

        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }


    private static void fillShape(LightForm form, Light light)
    {
        if (form instanceof AreaLightForm area)
        {
            light.type = Light.Type.AREA;
            light.areaShape = Light.AreaShape.values()[area.getShape().ordinal()];
            light.width = area.width.get();
            light.height = area.height.get();
            light.thickness = area.thickness.get();
            light.twoSided = area.twoSided.get();
            light.spread = area.spread.get();

            LightBarn barn = area.barn.get();

            light.barnTop = barn.top;
            light.barnBottom = barn.bottom;
            light.barnLeft = barn.left;
            light.barnRight = barn.right;
            light.barnSoftness = barn.softness;
        }
        else if (form instanceof AmbientLightForm ambient)
        {
            Color ground = ambient.groundColor.get();

            light.type = Light.Type.AMBIENT;
            light.hemisphere = ambient.getMode() == AmbientLightForm.Mode.HEMISPHERE;
            light.boxVolume = ambient.getVolume() == AmbientLightForm.Volume.BOX;
            light.sizeX = ambient.sizeX.get();
            light.sizeY = ambient.sizeY.get();
            light.sizeZ = ambient.sizeZ.get();
            light.edgeFalloff = ambient.edgeFalloff.get();
            light.groundR = ground.r;
            light.groundG = ground.g;
            light.groundB = ground.b;
            light.occlusion = ambient.occlusion.get();
        }
        else if (form instanceof SpotLightForm spot)
        {
            light.type = Light.Type.SPOT;
            light.sourceRadius = spot.sourceRadius.get();
            light.setCone(spot.angle.get(), spot.innerAngle.get());
        }
        else if (form instanceof PointLightForm point)
        {
            light.type = Light.Type.POINT;
            light.sourceRadius = point.sourceRadius.get();
        }
    }


    private static boolean shouldCollect(LightForm form, FormRenderingContext context)
    {
        if (context == null || !form.visible.get())
        {
            return false;
        }

        if (!LezyLightAPI.isEnabled())
        {
            return false;
        }

        if (LezyLightRenderer.isShadowPassActive() || FilmLightTracker.isMaskCapturing())
        {
            return false;
        }

        if (context.ui || context.type == FormRenderType.PREVIEW)
        {
            return false;
        }

        try
        {
            if (BBSRendering.isIrisShadowPass())
            {
                return false;
            }
        }
        catch (Throwable ignored)
        {}

        return true;
    }


    private FormLightCollector()
    {}
}
