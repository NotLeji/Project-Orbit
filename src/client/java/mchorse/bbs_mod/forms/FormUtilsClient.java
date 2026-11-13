package mchorse.bbs_mod.forms;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.GlStateManager;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.vfx.IFormSmear;
import mchorse.bbs_mod.forms.vfx.ISmearBone;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.vfx.smear.IMotionLineDrawer;
import mchorse.bbs_mod.vfx.smear.SmearRenderState;
import mchorse.bbs_mod.vfx.smear.SmearReplayState;
import net.minecraft.client.MinecraftClient;
import mchorse.bbs_mod.camera.clips.screen.ImpactState;
import mchorse.bbs_mod.vfx.impact.ImpactSilhouette;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.vfx.BlendMode;
import mchorse.bbs_mod.forms.vfx.IBlendBone;
import mchorse.bbs_mod.forms.vfx.ValueBlendPose;
import mchorse.bbs_mod.vfx.blend.VfxBlendBoneState;
import mchorse.bbs_mod.vfx.blend.VfxBlendState;
import mchorse.bbs_mod.vfx.blend.VfxFormBlend;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL14;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.cubic.IBoneHierarchy;
import mchorse.bbs_mod.forms.forms.CurveForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.BeamForm;
import mchorse.bbs_mod.forms.forms.DomeForm;
import mchorse.bbs_mod.forms.forms.WindForm;
import mchorse.bbs_mod.forms.forms.DestructionBoxForm;
import mchorse.bbs_mod.forms.forms.ExplosionForm;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.ParticleForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.TrailForm;
import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.forms.renderers.AnchorFormRenderer;
import mchorse.bbs_mod.forms.renderers.BillboardFormRenderer;
import mchorse.bbs_mod.forms.renderers.BlockFormRenderer;
import mchorse.bbs_mod.forms.renderers.ExtrudedFormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.utils.profiler.BBSProfiler;
import mchorse.bbs_mod.api.client.events.FormRenderEvents;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.FramebufferFormRenderer;
import mchorse.bbs_mod.forms.renderers.ItemFormRenderer;
import mchorse.bbs_mod.forms.renderers.LabelFormRenderer;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.ParticleFormRenderer;
import mchorse.bbs_mod.forms.renderers.StructureFormRenderer;
import mchorse.bbs_mod.forms.renderers.TrailFormRenderer;
import mchorse.bbs_mod.forms.renderers.VanillaParticleFormRenderer;
import mchorse.bbs_mod.forms.renderers.VideoFormRenderer;
import mchorse.bbs_mod.forms.renderers.vfx.CurveFormRenderer;
import mchorse.bbs_mod.forms.structure.BakedStructure;
import mchorse.bbs_mod.forms.renderers.vfx.BeamFormRenderer;
import mchorse.bbs_mod.forms.renderers.vfx.DomeFormRenderer;
import mchorse.bbs_mod.forms.renderers.vfx.DestructionBoxFormRenderer;
import java.util.ArrayList;
import mchorse.bbs_mod.forms.renderers.vfx.WindFormRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.ModelLoader;
import net.minecraft.client.util.BufferAllocator;
import org.slf4j.Logger;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.Set;
import java.util.Stack;

public class FormUtilsClient
{
    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Render failures already reported, keyed by form class, exception class and throw
     * site. Rendering runs every frame, so an unguarded log buries the game in one
     * repeating stack trace — which is why this used to be a silent catch, and why
     * thousands of lines of IK, physics and material code could fail invisibly.
     */
    private static final Set<String> reportedRenderFailures = new HashSet<>();

    private static Map<Class, IFormRendererFactory> map = new HashMap<>();
    private static CustomVertexConsumerProvider customVertexConsumerProvider;
    private static Stack<Form> currentForm = new Stack<>();

    private static CustomVertexConsumerProvider createProvider()
    {
        SequencedMap<RenderLayer, BufferAllocator> layers = new Object2ObjectLinkedOpenHashMap<>();

        assignAllocator(layers, TexturedRenderLayers.getEntitySolid());
        assignAllocator(layers, TexturedRenderLayers.getEntityCutout());
        assignAllocator(layers, TexturedRenderLayers.getBannerPatterns());
        /* Dedicated buffers for the terrain block layers, so forms that render real blocks (the
         * structure form) get them keyed — drawn together at draw() with correct depth — instead
         * of falling through to the shared fallback buffer, which flushes on every layer switch
         * and loses depth between opaque layers (e.g. cutout leaves drawing over solid blocks).
         * Kept before the translucent layer so opaque draws first. Empty for forms that don't
         * use terrain layers. */
        assignAllocator(layers, RenderLayer.getSolid());
        assignAllocator(layers, RenderLayer.getCutout());
        assignAllocator(layers, RenderLayer.getCutoutMipped());
        assignAllocator(layers, TexturedRenderLayers.getEntityTranslucentCull());
        /* Right behind the layer it stands in for while a block form carries a color overlay,
         * so the swap does not move when the geometry draws. */
        assignAllocator(layers, BlockFormRenderer.OVERLAY_TRANSLUCENT_LAYER);
        assignAllocator(layers, TexturedRenderLayers.getShieldPatterns());
        assignAllocator(layers, TexturedRenderLayers.getBeds());
        assignAllocator(layers, TexturedRenderLayers.getShulkerBoxes());
        assignAllocator(layers, TexturedRenderLayers.getSign());
        assignAllocator(layers, TexturedRenderLayers.getHangingSign());
        assignAllocator(layers, TexturedRenderLayers.getChest());
        assignAllocator(layers, RenderLayer.getArmorEntityGlint());
        assignAllocator(layers, RenderLayer.getGlint());
        assignAllocator(layers, RenderLayer.getGlintTranslucent());
        assignAllocator(layers, RenderLayer.getEntityGlint());
        assignAllocator(layers, RenderLayer.getDirectEntityGlint());
        assignAllocator(layers, RenderLayer.getWaterMask());

        for (RenderLayer layer : ModelLoader.BLOCK_DESTRUCTION_RENDER_LAYERS)
        {
            assignAllocator(layers, layer);
        }

        /* Last: the structure form's color overlay is a second pass over the whole structure,
         * so it has to flush after every layer the structure itself drew into. */
        assignAllocator(layers, BakedStructure.OVERLAY_LAYER);

        return new CustomVertexConsumerProvider(new BufferAllocator(1536), layers);
    }

    /**
     * Fills the registry. Called by BBS while it initialises, and followed by the event that
     * lets addons add to it.
     *
     * <p>This used to be a static initialiser, which ran whenever something first touched the
     * class — a moment nobody chose and an addon could not aim at.</p>
     */
    public static void setup()
    {
        register(BillboardForm.class, BillboardFormRenderer::new);
        register(VideoForm.class, VideoFormRenderer::new);
        register(ExtrudedForm.class, ExtrudedFormRenderer::new);
        register(LabelForm.class, LabelFormRenderer::new);
        register(ModelForm.class, ModelFormRenderer::new);
        register(ParticleForm.class, ParticleFormRenderer::new);
        register(BlockForm.class, BlockFormRenderer::new);
        register(ItemForm.class, ItemFormRenderer::new);
        register(AnchorForm.class, AnchorFormRenderer::new);
        register(MobForm.class, MobFormRenderer::new);
        register(VanillaParticleForm.class, VanillaParticleFormRenderer::new);
        register(TrailForm.class, TrailFormRenderer::new);
        register(FramebufferForm.class, FramebufferFormRenderer::new);
        register(StructureForm.class, StructureFormRenderer::new);
        register(CurveForm.class, CurveFormRenderer::new);
        register(BeamForm.class, BeamFormRenderer::new);
        register(DomeForm.class, DomeFormRenderer::new);
        register(WindForm.class, WindFormRenderer::new);
        register(DestructionBoxForm.class, DestructionBoxFormRenderer::new);
        register((Class) ExplosionForm.class, (IFormRendererFactory) (form) -> new DestructionBoxFormRenderer((DestructionBoxForm) form));
    }

    /**
     * Forms must render into buffers of their own rather than into Minecraft's shared entity
     * consumers. Form renderers flush the provider themselves and install a {@link
     * CustomVertexConsumerProvider#hijackVertexFormat(java.util.function.Consumer)} hook that
     * overrides GL state (custom texture, picker shader, blending) per drawn layer. On the shared
     * provider that hook also fires for whatever the world or the GUI had buffered but not yet
     * drawn, so the state lands on somebody else's geometry — e.g. a mob form's custom texture
     * ends up on an unrelated layer instead of the mob, since it only applies to the first drawn
     * layer. Own buffers guarantee that everything drawn while the hook is installed belongs to
     * the form being rendered.
     */
    public static CustomVertexConsumerProvider getProvider()
    {
        /* Built on first use rather than while the mod initialises: it allocates the render
         * layers' buffers, and doing that before the game is ready is the kind of thing that
         * goes wrong in the game instead of in the build. */
        if (customVertexConsumerProvider == null)
        {
            customVertexConsumerProvider = createProvider();
        }

        return customVertexConsumerProvider;
    }

    private static void assignAllocator(SequencedMap<RenderLayer, BufferAllocator> layers, RenderLayer layer)
    {
        layers.put(layer, new BufferAllocator(layer.getExpectedBufferSize()));
    }

    public static <T extends Form> void register(Class<T> clazz, IFormRendererFactory<T> function)
    {
        map.put(clazz, function);
    }

    /**
     * The renderer registered for a form's own class, or for the nearest class it extends.
     *
     * <p>Without the walk up, extending one of BBS's forms bought nothing: the subclass
     * inherited the shape and the data and then drew as nothing at all, until it registered a
     * renderer that was usually a copy of its parent's.</p>
     */
    private static IFormRendererFactory findFactory(Class clazz)
    {
        while (clazz != null && clazz != Object.class)
        {
            IFormRendererFactory factory = map.get(clazz);

            if (factory != null)
            {
                return factory;
            }

            clazz = clazz.getSuperclass();
        }

        return null;
    }

    public static Form getCurrentForm()
    {
        return currentForm.isEmpty() ? null : currentForm.peek();
    }

    public static FormRenderer getRenderer(Form form)
    {
        if (form == null)
        {
            return null;
        }

        if (form.getRenderer() instanceof FormRenderer renderer)
        {
            return renderer;
        }

        IFormRendererFactory factory = findFactory(form.getClass());

        if (factory != null)
        {
            FormRenderer formRenderer = factory.create(form);

            form.setRenderer(formRenderer);

            return formRenderer;
        }

        return null;
    }

    public static void renderUI(Form form, UIContext context, int x1, int y1, int x2, int y2)
    {
        BBSProfiler.count(BBSProfiler.Section.UI_PREVIEW_RENDERS);
        BBSProfiler.begin(BBSProfiler.Timer.UI_PREVIEWS);

        FormRenderer renderer = getRenderer(form);

        if (renderer != null)
        {
            renderer.renderUI(context, x1, y1, x2, y2);
        }

        BBSProfiler.end(BBSProfiler.Timer.UI_PREVIEWS);
    }

    /** The form's picture alone; see {@link FormRenderer#renderPreview}. */
    public static void renderPreview(Form form, UIContext context, int x1, int y1, int x2, int y2)
    {
        BBSProfiler.count(BBSProfiler.Section.UI_PREVIEW_RENDERS);
        BBSProfiler.begin(BBSProfiler.Timer.UI_PREVIEWS);

        FormRenderer renderer = getRenderer(form);

        if (renderer != null)
        {
            renderer.renderPreview(context, x1, y1, x2, y2);
        }

        BBSProfiler.end(BBSProfiler.Timer.UI_PREVIEWS);
    }

    public static void render(Form form, FormRenderingContext context)
    {
        /* A form set to render last skips its turn here and draws when the pass closes its
         * scope — through this very method, so the events fire once, at the real draw. */
        if (FormRenderLast.postpone(form, context))
        {
            return;
        }
        captureImpactSilhouette(form, context);


        if (!beginBlend(form, context))
        {
            return;
        }

        FormRenderer renderer = getRenderer(form);

        if (renderer != null)
        {
            currentForm.push(form);

            FormRenderEvents.BEFORE.invoker().onFormRender(form, context);

            try
            {
                renderWithSmear(renderer, context);
            }
            catch (Exception e)
            {
                reportRenderFailure(form, e);
            }
            finally
            {
                /* After the catch, so a listener that pushed something in BEFORE still gets to
                 * pop it when the form's own renderer threw. */
                FormRenderEvents.AFTER.invoker().onFormRender(form, context);

                currentForm.pop();

                if (currentForm.isEmpty())
                {
                    endBlend();
                }
            }
        }
        else
        {
            endBlend();
        }
    }

    /**
     * Reports the first occurrence of each distinct render failure and drops the repeats.
     * The frame is still let through: a form that throws must not take the rest of the
     * scene with it, which is what the swallow was for.
     */
    private static void reportRenderFailure(Form form, Exception e)
    {
        StackTraceElement[] trace = e.getStackTrace();
        String key = form.getClass().getName() + "|" + e.getClass().getName() + "|" + (trace.length == 0 ? "" : trace[0].toString());

        if (reportedRenderFailures.add(key))
        {
            LOGGER.error("[BBS form] {} failed to render - further repeats of this failure are silenced.", form.getClass().getSimpleName(), e);
        }
    }

    public static IBoneHierarchy getBoneHierarchy(Form form)
    {
        FormRenderer renderer = getRenderer(form);

        return renderer == null ? null : renderer.getBoneHierarchy();
    }

    public static List<String> getBones(Form form)
    {
        FormRenderer renderer = getRenderer(form);

        if (renderer != null)
        {
            return renderer.getBones();
        }

        return Collections.emptyList();
    }


    private static void renderWithSmear(FormRenderer renderer, FormRenderingContext context)
    {
        Form form = renderer.getForm();

        if (form == null)
        {
            form = getCurrentForm();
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
                Pose fp = fs.formSmearPose();
                ISmearBone smear = fp == null ? null : fp.get(IFormSmear.SENTINEL);

                if (smear != null)
                {
                    if (smear.smearArc() > 0F && SmearReplayState.has(context.entity))
                    {
                        renderFormArc(renderer, context, form, smear);
                        return;
                    }

                    if (smear.smearArc() <= 0F && smear.smearManual() > 0F)
                    {
                        renderFormVector(renderer, context, form, smear);
                        return;
                    }
                }
            }

            renderer.render(context);
            return;
        }

        Pose pose = model.getPose();
        Set<String> arcBones = new HashSet<>();
        Set<String> vectorBones = new HashSet<>();

        for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
        {
            ISmearBone s = entry.getValue();

            if (s.smearArc() > 0F)
            {
                arcBones.add(entry.getKey());
            }
            else if (s.smearManual() > 0F)
            {
                vectorBones.add(entry.getKey());
            }
        }

        boolean doArc = !arcBones.isEmpty() && SmearReplayState.has(context.entity);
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
                renderArcCopies(renderer, model, context, form, pose, arcBones, hide, original);
            }

            if (doVector)
            {
                Set<String> hide = new HashSet<>(allBones);

                hide.removeAll(withDescendants(model, vectorBones));
                renderVectorCopies(renderer, model, context, pose, vectorBones, hide, original);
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
            drawer.drawDeferredLines();
        }
    }

    private static void renderVectorCopies(FormRenderer renderer, ModelFormRenderer model, FormRenderingContext context, Pose pose, Set<String> vectorBones, Set<String> hide, int original)
    {
        ISmearBone lead = pose.transforms.get(vectorBones.iterator().next());
        int count = Math.max(1, Math.round(lead.smearCount() > 0F ? lead.smearCount() : 4F));
        float falloff = Math.max(lead.smearFalloff() > 0F ? lead.smearFalloff() : 0.6F, 0.001F);
        float dissolveAmount = lead.smearDissolve();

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

    private static void renderArcCopies(FormRenderer renderer, ModelFormRenderer model, FormRenderingContext context, Form form, Pose pose, Set<String> arcBones, Set<String> hide, int original)
    {
        ISmearBone lead = pose.transforms.get(arcBones.iterator().next());
        int count = Math.max(1, Math.round(lead.smearCount() > 0F ? lead.smearCount() : 4F));
        float fade = Math.max(0F, Math.min(1F, lead.smearFalloff()));
        float dissolveAmount = lead.smearDissolve();
        float timeTicks = lead.smearTime() > 0F ? lead.smearTime() : 4F;
        float baseStretch = Math.max(0F, lead.smearStretch());

        Replay replay = SmearReplayState.replay;
        float now = SmearReplayState.time();

        boolean moved = rewindMoves(form, replay, model, now, timeTicks);

        if (!moved)
        {
            replay.properties.applyProperties(form, now);
            return;
        }

        RenderSystem.depthMask(false);

        int density = Math.round(lead.smearDensity() > 0F ? lead.smearDensity() : 16F);
        float bandOpacity = lead.smearOpacity() > 0F ? lead.smearOpacity() : 0.14F;

        for (int j = density; j >= 1; j--)
        {
            float f = (float) j / density;
            float tk = now - f * timeTicks;
            float copyStretch = baseStretch * f;

            replay.properties.applyProperties(form, tk);

            Matrix4f root = rootBegin(context, replay, tk, now);

            SmearRenderState.beginArc(model, f * dissolveAmount, hide, copyStretch, f, pose);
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
            float copyStretch = baseStretch * f;

            replay.properties.applyProperties(form, tk);

            Matrix4f root = rootBegin(context, replay, tk, now);

            SmearRenderState.beginArc(model, f * dissolveAmount, hide, copyStretch, f, pose);
            context.color = withAlpha(desaturate(original, 0.6F * f), alpha);
            renderer.render(context);
            SmearRenderState.end();
            rootEnd(context, root);
        }

        replay.properties.applyProperties(form, now);
        context.color = original;
    }

    private static boolean rewindMoves(Form form, Replay replay, ModelFormRenderer model, float now, float timeTicks)
    {
        float far = now - timeTicks;

        if (Math.abs(replay.keyframes.x.interpolate(far).doubleValue() - replay.keyframes.x.interpolate(now).doubleValue()) > 1e-4
            || Math.abs(replay.keyframes.y.interpolate(far).doubleValue() - replay.keyframes.y.interpolate(now).doubleValue()) > 1e-4
            || Math.abs(replay.keyframes.z.interpolate(far).doubleValue() - replay.keyframes.z.interpolate(now).doubleValue()) > 1e-4)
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
        int count = Math.max(1, Math.round(smear.smearCount() > 0F ? smear.smearCount() : 4F));
        float fade = Math.max(0F, Math.min(1F, smear.smearFalloff()));
        float dissolveAmount = smear.smearDissolve();
        float timeTicks = smear.smearTime() > 0F ? smear.smearTime() : 4F;
        int density = Math.round(smear.smearDensity() > 0F ? smear.smearDensity() : 16F);
        float bandOpacity = smear.smearOpacity() > 0F ? smear.smearOpacity() : 0.14F;
        int original = context.color;

        Replay replay = SmearReplayState.replay;
        float now = SmearReplayState.time();

        context.color = original;
        renderer.render(context);

        try
        {
            RenderSystem.depthMask(false);

            for (int j = density; j >= 1; j--)
            {
                float f = (float) j / density;
                float tk = now - f * timeTicks;

                replay.properties.applyProperties(form, tk);
                Matrix4f root = rootBegin(context, replay, tk, now);

                try
                {
                    SmearRenderState.beginArc(renderer, f * dissolveAmount, null, 0F, f, null);
                    context.color = withAlpha(desaturate(original, 0.6F * f), bandOpacity);
                    renderer.render(context);
                }
                finally
                {
                    SmearRenderState.end();
                    rootEnd(context, root);
                }
            }

            RenderSystem.depthMask(true);

            for (int k = count; k >= 1; k--)
            {
                float f = (float) k / count;
                float tk = now - f * timeTicks;
                float alpha = 1F - fade * f;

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
        finally
        {
            RenderSystem.depthMask(true);
            SmearRenderState.end();
            replay.properties.applyProperties(form, now);
            context.color = original;
        }
    }

    private static void renderFormVector(FormRenderer renderer, FormRenderingContext context, Form form, ISmearBone smear)
    {
        int count = Math.max(1, Math.round(smear.smearCount() > 0F ? smear.smearCount() : 4F));
        float falloff = Math.max(smear.smearFalloff() > 0F ? smear.smearFalloff() : 0.6F, 0.001F);
        float dissolveAmount = smear.smearDissolve();
        float sx = smear.smearX();
        float sy = smear.smearY();
        float sz = smear.smearZ();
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

    private static Matrix4f rootBegin(FormRenderingContext context, Replay replay, float tk, float now)
    {
        double dx = replay.keyframes.x.interpolate(tk).doubleValue() - replay.keyframes.x.interpolate(now).doubleValue();
        double dy = replay.keyframes.y.interpolate(tk).doubleValue() - replay.keyframes.y.interpolate(now).doubleValue();
        double dz = replay.keyframes.z.interpolate(tk).doubleValue() - replay.keyframes.z.interpolate(now).doubleValue();

        if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) < 1e-5)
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
            java.util.Collection<String> children = model.getModel().model.getDirectChildrenKeys(stack.pop());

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

    private static boolean beginBlend(Form form, FormRenderingContext context)
    {
        if (VfxFormBlend.replaying || ImpactSilhouette.replaying || form == null || getCurrentForm() != null)
        {
            return true;
        }

        if (context.isPicking() || context.stencilMap != null || BBSRendering.isIrisShadowPass())
        {
            return true;
        }

        Pose pose = form.get("blend") instanceof ValueBlendPose vp ? vp.get() : null;
        int mode = 0;
        float factor = 1F;
        PoseTransform wp = pose != null ? pose.transforms.get(IBlendBone.WHOLE_BONE) : null;

        if (wp != null)
        {
            mode = wp.blendMode();
            factor = wp.blendFactor();
        }

        if (mode != BlendMode.NORMAL.ordinal() && factor > 0.004F)
        {
            boolean shaderMode = !BlendMode.byIndex(mode).fixedFunction;

            if (shaderMode || BBSRendering.isIrisShadersEnabled())
            {
                FormRenderer renderer = getRenderer(form);

                if (renderer != null)
                {
                    VfxFormBlend.defer(renderer, form, context.entity,
                        new Matrix4f(RenderSystem.getProjectionMatrix()),
                        new Matrix4f(RenderSystem.getModelViewMatrix()).mul(context.stack.peek().getPositionMatrix()),
                        context.world != null ? new Matrix4f(context.world.peek().getPositionMatrix()) : null,
                        context.light, context.color, context.transition, mode, factor);

                    return false;
                }
            }
            else
            {
                VfxBlendState.begin(mode, factor);
            }

            return true;
        }

        if (form instanceof ModelForm)
        {
            deferPerBoneBlend(form, pose, context);
        }

        return true;
    }

    private static void deferPerBoneBlend(Form form, Pose pose, FormRenderingContext context)
    {
        if (pose == null)
        {
            return;
        }

        Map<Long, VfxFormBlend.Group> groups = new HashMap<>();
        Set<String> blended = new HashSet<>();

        for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
        {
            if (entry.getKey().equals(IBlendBone.WHOLE_BONE))
            {
                continue;
            }

            IBlendBone bone = entry.getValue();
            int mode = bone.blendMode();
            float factor = bone.blendFactor();

            if (mode == BlendMode.NORMAL.ordinal() || factor <= 0.004F)
            {
                continue;
            }

            blended.add(entry.getKey());

            long key = ((long) mode << 32) | Float.floatToIntBits(factor);
            VfxFormBlend.Group group = groups.computeIfAbsent(key, (k) -> new VfxFormBlend.Group(mode, factor, new HashSet<>()));

            group.bones().add(entry.getKey());
        }

        if (blended.isEmpty())
        {
            return;
        }

        FormRenderer renderer = getRenderer(form);

        if (renderer == null)
        {
            return;
        }

        VfxBlendBoneState.begin(blended);

        VfxFormBlend.deferPerBone(renderer, form, context.entity,
            new Matrix4f(RenderSystem.getProjectionMatrix()),
            new Matrix4f(RenderSystem.getModelViewMatrix()).mul(context.stack.peek().getPositionMatrix()),
            context.world != null ? new Matrix4f(context.world.peek().getPositionMatrix()) : null,
            context.light, context.color, context.transition,
            getBones(form), new ArrayList<>(groups.values()));
    }

    private static void endBlend()
    {
        VfxBlendBoneState.end();

        if (VfxBlendState.active)
        {
            GlStateManager._blendEquation(GL14.GL_FUNC_ADD);
            RenderSystem.defaultBlendFunc();
            VfxBlendState.end();
        }
    }

    private static void captureImpactSilhouette(Form form, FormRenderingContext context)
    {
        if (!ImpactState.active || ImpactState.silhouette <= 0.004F)
        {
            return;
        }

        if (ImpactSilhouette.replaying || VfxFormBlend.replaying || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        if (form == null || getCurrentForm() != null || context.isPicking() || context.stencilMap != null || context.ui)
        {
            return;
        }

        if (ImpactState.silTarget >= 0)
        {
            if (SmearReplayState.replay == null || SmearReplayState.replayIndex != ImpactState.silTarget)
            {
                return;
            }
        }

        FormRenderer renderer = getRenderer(form);

        if (renderer == null)
        {
            return;
        }

        ImpactSilhouette.defer(renderer, form, context.entity,
            new Matrix4f(RenderSystem.getProjectionMatrix()),
            new Matrix4f(RenderSystem.getModelViewMatrix()).mul(context.stack.peek().getPositionMatrix()),
            context.world != null ? new Matrix4f(context.world.peek().getPositionMatrix()) : null,
            context.light, context.color, context.transition);
    }
    public static interface IFormRendererFactory <T extends Form>
    {
        public FormRenderer<T> create(T form);
    }
}
