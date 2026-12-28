package mchorse.bbs_mod.vfx.smear;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.vfx.forms.IFormSmear;
import mchorse.bbs_mod.vfx.forms.ISmearBone;
import mchorse.bbs_mod.vfx.impact.ImpactSilhouette;
import net.minecraft.client.MinecraftClient;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Wraps {@link FormRenderer#render(FormRenderingContext)} to emit per-bone or whole-form
 * smear echo copies and trigger deferred motion lines.
 */
public final class SmearRenderer
{
    /**
     * Returns whether {@code renderer} needs smear wrapping for the current form/context.
     * Keeping a direct {@code renderer.render(context)} fallback in {@link FormUtilsClient#render}
     * preserves compatibility with addons that redirect that call (such as IRLights).
     */
    public static boolean shouldWrap(FormRenderer renderer, FormRenderingContext context)
    {
        Form form = renderer.getForm();

        if (form == null)
        {
            form = FormUtilsClient.getCurrentForm();
        }

        if (form == null || context.stencilMap != null || SmearRenderState.active || ImpactSilhouette.replaying)
        {
            return false;
        }

        if (!(renderer instanceof ModelFormRenderer model))
        {
            if (form instanceof IFormSmear fs)
            {
                Pose fp = fs.vfxFormSmearPose();
                ISmearBone smear = fp == null ? null : fp.get(IFormSmear.SENTINEL);

                if (smear != null)
                {
                    return (smear.vfxSmearArc() > 0F && SmearCharacterState.has(context.entity))
                        || (smear.vfxSmearArc() <= 0F && smear.vfxSmearManual() > 0F);
                }
            }

            return false;
        }

        Pose pose = model.getPose();

        for (PoseTransform transform : pose.transforms.values())
        {
            ISmearBone s = transform;

            if (s.vfxSmearArc() > 0F && SmearCharacterState.has(context.entity))
            {
                return true;
            }

            if (s.vfxSmearArc() <= 0F && s.vfxSmearManual() > 0F)
            {
                return true;
            }
        }

        return false;
    }


    public static void render(FormRenderer renderer, FormRenderingContext context)
    {
        Form form = renderer.getForm();

        if (form == null)
        {
            form = FormUtilsClient.getCurrentForm();
        }

        if (form == null || context.stencilMap != null || SmearRenderState.active || ImpactSilhouette.replaying)
        {
            renderer.render(context);

            return;
        }

        if (!(renderer instanceof ModelFormRenderer model))
        {
            if (form instanceof IFormSmear fs)
            {
                Pose fp = fs.vfxFormSmearPose();
                ISmearBone smear = fp == null ? null : fp.get(IFormSmear.SENTINEL);

                if (smear != null)
                {
                    if (smear.vfxSmearArc() > 0F && SmearCharacterState.has(context.entity))
                    {
                        renderFormArc(renderer, context, form, smear);

                        return;
                    }

                    if (smear.vfxSmearArc() <= 0F && smear.vfxSmearManual() > 0F)
                    {
                        renderFormVector(renderer, context, form, smear);

                        return;
                    }
                }
            }

            renderer.render(context);

            return;
        }

        renderModel(renderer, model, context, form);
    }


    private static void renderModel(FormRenderer renderer, ModelFormRenderer model, FormRenderingContext context, Form form)
    {
        Pose pose = model.getPose();
        Set<String> arcBones = new HashSet<>();
        Set<String> vectorBones = new HashSet<>();

        for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
        {
            ISmearBone s = entry.getValue();

            if (s.vfxSmearArc() > 0F)
            {
                arcBones.add(entry.getKey());
            }
            else if (s.vfxSmearManual() > 0F)
            {
                vectorBones.add(entry.getKey());
            }
        }

        boolean doArc = !arcBones.isEmpty() && SmearCharacterState.has(context.entity);
        boolean doVector = !vectorBones.isEmpty();

        if (!doArc && !doVector)
        {
            renderer.render(context);

            return;
        }

        int original = context.color;
        Set<String> allBones = new HashSet<>(model.getBones());

        try
        {
            SmearRenderState.linesPending = true;
            context.color = original;
            renderer.render(context);

            if (doArc)
            {
                Set<String> hide = new HashSet<>(allBones);

                hide.removeAll(withDescendants(model, arcBones));
                arcCopies(renderer, model, context, form, pose, arcBones, hide, original);
            }

            if (doVector)
            {
                Set<String> hide = new HashSet<>(allBones);

                hide.removeAll(withDescendants(model, vectorBones));
                vectorCopies(renderer, model, context, pose, vectorBones, hide, original);
            }
        }
        finally
        {
            SmearRenderState.end();
            SmearRenderState.linesPending = false;
            context.color = original;
        }

        if (model instanceof IMotionLineDrawer drawer)
        {
            drawer.vfxDrawDeferredLines();
        }
    }


    private static void vectorCopies(FormRenderer renderer, ModelFormRenderer model, FormRenderingContext context,
        Pose pose, Set<String> vectorBones, Set<String> hide, int original)
    {
        ISmearBone lead = pose.transforms.get(vectorBones.iterator().next());
        int count = Math.max(1, Math.round(lead.vfxSmearCount() > 0F ? lead.vfxSmearCount() : 4F));
        float falloff = Math.max(lead.vfxSmearFalloff() > 0F ? lead.vfxSmearFalloff() : 0.6F, 0.001F);
        float dissolveAmount = lead.vfxSmearDissolve();

        for (int k = count; k >= 1; k--)
        {
            float fraction = (float) k / count;
            float alpha = (float) Math.pow(falloff, k);

            SmearRenderState.begin(model, -fraction, 1.5F, fraction * dissolveAmount);
            SmearRenderState.hide = hide;
            context.color = withAlpha(original, alpha);
            renderer.render(context);
            SmearRenderState.end();
        }
    }


    private static void arcCopies(FormRenderer renderer, ModelFormRenderer model, FormRenderingContext context,
        Form form, Pose pose, Set<String> arcBones, Set<String> hide, int original)
    {
        ISmearBone lead = pose.transforms.get(arcBones.iterator().next());
        int count = Math.max(1, Math.round(lead.vfxSmearCount() > 0F ? lead.vfxSmearCount() : 4F));
        float fade = Math.max(0F, Math.min(1F, lead.vfxSmearFalloff()));
        float dissolveAmount = lead.vfxSmearDissolve();
        float timeTicks = lead.vfxSmearTime() > 0F ? lead.vfxSmearTime() : 4F;
        float baseStretch = Math.max(0F, lead.vfxSmearStretch());
        Character replay = SmearCharacterState.replay;
        float now = SmearCharacterState.time();

        if (!rewindMoves(form, replay, model, now, timeTicks))
        {
            replay.properties.applyProperties(form, now);

            return;
        }

        RenderSystem.depthMask(false);

        int density = Math.round(lead.vfxSmearDensity() > 0F ? lead.vfxSmearDensity() : 16F);
        float bandOpacity = lead.vfxSmearOpacity() > 0F ? lead.vfxSmearOpacity() : 0.14F;

        for (int j = density; j >= 1; j--)
        {
            float f = (float) j / density;
            float tk = now - f * timeTicks;

            replay.properties.applyProperties(form, tk);
            Matrix4f root = rootBegin(context, replay, tk, now);
            SmearRenderState.beginArc(model, f * dissolveAmount, hide, baseStretch * f, f, pose);
            context.color = withAlpha(desaturate(original, 0.6F * f), bandOpacity);
            renderer.render(context);
            SmearRenderState.end();
            rootEnd(context, root);
        }

        RenderSystem.depthMask(true);

        for (int k = count; k >= 1; k--)
        {
            float f = (float) k / count;
            float tk = now - f * timeTicks;
            float alpha = 1F - fade * f;

            replay.properties.applyProperties(form, tk);
            Matrix4f root = rootBegin(context, replay, tk, now);
            SmearRenderState.beginArc(model, f * dissolveAmount, hide, baseStretch * f, f, pose);
            context.color = withAlpha(desaturate(original, 0.6F * f), alpha);
            renderer.render(context);
            SmearRenderState.end();
            rootEnd(context, root);
        }

        replay.properties.applyProperties(form, now);
        context.color = original;
    }


    private static boolean rewindMoves(Form form, Character replay, ModelFormRenderer model, float now, float timeTicks)
    {
        float far = now - timeTicks;

        if (Math.abs(replay.keyframes.x.interpolate(far).doubleValue() - replay.keyframes.x.interpolate(now).doubleValue()) > 1e-4D
            || Math.abs(replay.keyframes.y.interpolate(far).doubleValue() - replay.keyframes.y.interpolate(now).doubleValue()) > 1e-4D
            || Math.abs(replay.keyframes.z.interpolate(far).doubleValue() - replay.keyframes.z.interpolate(now).doubleValue()) > 1e-4D)
        {
            return true;
        }

        Pose present = model.getPose();

        replay.properties.applyProperties(form, far);

        Pose rewound = model.getPose();

        return !rewound.transforms.equals(present.transforms);
    }


    private static void renderFormArc(FormRenderer renderer, FormRenderingContext context, Form form, ISmearBone smear)
    {
        int count = Math.max(1, Math.round(smear.vfxSmearCount() > 0F ? smear.vfxSmearCount() : 4F));
        float fade = Math.max(0F, Math.min(1F, smear.vfxSmearFalloff()));
        float dissolveAmount = smear.vfxSmearDissolve();
        float timeTicks = smear.vfxSmearTime() > 0F ? smear.vfxSmearTime() : 4F;
        int density = Math.round(smear.vfxSmearDensity() > 0F ? smear.vfxSmearDensity() : 16F);
        float bandOpacity = smear.vfxSmearOpacity() > 0F ? smear.vfxSmearOpacity() : 0.14F;
        int original = context.color;
        Character replay = SmearCharacterState.replay;
        float now = SmearCharacterState.time();

        context.color = original;
        renderer.render(context);

        try
        {
            RenderSystem.depthMask(false);
            drawFormArcPass(renderer, context, form, replay, now, timeTicks, dissolveAmount, density, bandOpacity, 0F, true, original);
            RenderSystem.depthMask(true);
            drawFormArcPass(renderer, context, form, replay, now, timeTicks, dissolveAmount, count, 1F, fade, false, original);
        }
        finally
        {
            RenderSystem.depthMask(true);
            SmearRenderState.end();
            replay.properties.applyProperties(form, now);
            context.color = original;
        }
    }


    private static void drawFormArcPass(FormRenderer renderer, FormRenderingContext context, Form form,
        Character replay, float now, float timeTicks, float dissolveAmount, int steps,
        float baseAlpha, float fade, boolean constantAlpha, int original)
    {
        for (int j = steps; j >= 1; j--)
        {
            float f = (float) j / steps;
            float tk = now - f * timeTicks;
            float alpha = constantAlpha ? baseAlpha : 1F - fade * f;

            replay.properties.applyProperties(form, tk);
            Matrix4f root = rootBegin(context, replay, tk, now);

            try
            {
                SmearRenderState.beginArc(renderer, f * dissolveAmount, null, 0F, f, null);
                context.color = withAlpha(desaturate(original, 0.6F * f), alpha);
                renderer.render(context);
            }
            finally
            {
                SmearRenderState.end();
                rootEnd(context, root);
            }
        }
    }


    private static void renderFormVector(FormRenderer renderer, FormRenderingContext context, Form form, ISmearBone smear)
    {
        int count = Math.max(1, Math.round(smear.vfxSmearCount() > 0F ? smear.vfxSmearCount() : 4F));
        float falloff = Math.max(smear.vfxSmearFalloff() > 0F ? smear.vfxSmearFalloff() : 0.6F, 0.001F);
        float dissolveAmount = smear.vfxSmearDissolve();
        float sx = smear.vfxSmearX();
        float sy = smear.vfxSmearY();
        float sz = smear.vfxSmearZ();
        int original = context.color;
        Vector3f translate = form.transform.get().translate;
        float ox = translate.x;
        float oy = translate.y;
        float oz = translate.z;

        try
        {
            for (int k = count; k >= 1; k--)
            {
                float fraction = (float) k / count;
                float alpha = (float) Math.pow(falloff, k);

                translate.set(ox - sx * fraction, oy - sy * fraction, oz - sz * fraction);
                SmearRenderState.beginArc(renderer, fraction * dissolveAmount, null, 0F, fraction, null);
                context.color = withAlpha(original, alpha);
                renderer.render(context);
                SmearRenderState.end();
            }
        }
        finally
        {
            translate.set(ox, oy, oz);
            SmearRenderState.end();
            context.color = original;
        }

        renderer.render(context);
    }


    private static Matrix4f rootBegin(FormRenderingContext context, Character replay, float tk, float now)
    {
        double dx = replay.keyframes.x.interpolate(tk).doubleValue() - replay.keyframes.x.interpolate(now).doubleValue();
        double dy = replay.keyframes.y.interpolate(tk).doubleValue() - replay.keyframes.y.interpolate(now).doubleValue();
        double dz = replay.keyframes.z.interpolate(tk).doubleValue() - replay.keyframes.z.interpolate(now).doubleValue();

        if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) < 1e-5D)
        {
            return null;
        }

        Vector3f delta = new Vector3f((float) dx, (float) dy, (float) dz);
        Quaternionf camRot = MinecraftClient.getInstance().gameRenderer.getCamera().getRotation();

        new Quaternionf(camRot).conjugate().transform(delta);

        Matrix4f m = context.stack.peek().getPositionMatrix();
        Matrix4f saved = new Matrix4f(m);

        m.set(new Matrix4f().translation(delta).mul(m));

        return saved;
    }


    private static void rootEnd(FormRenderingContext context, Matrix4f saved)
    {
        if (saved != null)
        {
            context.stack.peek().getPositionMatrix().set(saved);
        }
    }


    private static Set<String> withDescendants(ModelFormRenderer model, Set<String> bones)
    {
        Set<String> result = new HashSet<>(bones);

        if (model.getModel() == null || model.getModel().model == null)
        {
            return result;
        }

        Deque<String> stack = new ArrayDeque<>(bones);

        while (!stack.isEmpty())
        {
            Collection<String> children = model.getModel().model.getDirectChildrenKeys(stack.pop());

            if (children != null)
            {
                for (String child : children)
                {
                    if (result.add(child))
                    {
                        stack.push(child);
                    }
                }
            }
        }

        return result;
    }


    private static int withAlpha(int color, float alpha)
    {
        int a = Math.min(255, Math.max(0, Math.round((color >>> 24) * alpha)));

        return (color & 0x00FFFFFF) | (a << 24);
    }


    private static int desaturate(int color, float amount)
    {
        if (amount <= 0F)
        {
            return color;
        }

        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int grey = Math.round(0.299F * r + 0.587F * g + 0.114F * b);

        r = Math.round(r + (grey - r) * amount);
        g = Math.round(g + (grey - g) * amount);
        b = Math.round(b + (grey - b) * amount);

        return (color & 0xFF000000) | (r << 16) | (g << 8) | b;
    }


    private SmearRenderer()
    {}
}
