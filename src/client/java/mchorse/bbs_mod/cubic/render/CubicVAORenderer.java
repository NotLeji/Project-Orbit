package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.loaders.CubicModelLoader;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.cubic.weld.WeldBinding;
import mchorse.bbs_mod.forms.FormTranslucentQueue;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormMaterial;
import mchorse.bbs_mod.forms.renderers.utils.FormMaterialLevels;
import mchorse.bbs_mod.forms.renderers.utils.FormOverlay;
import mchorse.bbs_mod.forms.renderers.utils.FormPbr;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.interps.Lerps;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

public class CubicVAORenderer extends CubicCubeRenderer
{
    private ShaderProgram program;
    private ModelInstance model;
    private Function<String, Link> textureResolver;

    /**
     * Non-null puts the renderer in hybrid mode (a welded model): these groups — and any group with no baked VAO —
     * fall through to the CPU immediate path so their welded cubes can deform against a live neighbour, while every
     * other group still rides its VAO on the GPU. Null keeps the plain all-VAO behaviour for unwelded models.
     */
    private Set<ModelGroup> weldedGroups;
    private List<DeferredDraw> deferredDraws;


    public CubicVAORenderer(ShaderProgram program, ModelInstance model, int light, int overlay, StencilMap stencilMap, ShapeKeys shapeKeys, Function<String, Link> textureResolver)
    {
        super(light, overlay, stencilMap, shapeKeys);

        this.program = program;
        this.model = model;
        this.textureResolver = textureResolver;
        this.setMaterialVisibility((material) -> FormMaterialLevels.materialVisible(model.form instanceof ModelForm form ? form : null, material));
    }

    public void setWeldedGroups(Set<ModelGroup> weldedGroups)
    {
        this.weldedGroups = weldedGroups;
    }

    /* Hybrid mode's two halves can run as separate walks: the VAO groups every pass (they ride the GPU),
     * the CPU groups only when the welded-geometry cache misses. The CPU set is decided once per rebuild
     * and handed in, so both walks agree on which bones are which even when the seams' live state has
     * since moved on to another pose (the cache serving an older pose than the last capture). */
    private Set<ModelGroup> cpuGroups;
    private boolean drawVaoGroups = true;
    private boolean emitCpuGroups = true;

    public void setCpuGroups(Set<ModelGroup> cpuGroups)
    {
        this.cpuGroups = cpuGroups;
    }

    public void setHybridPasses(boolean drawVaoGroups, boolean emitCpuGroups)
    {
        this.drawVaoGroups = drawVaoGroups;
        this.emitCpuGroups = emitCpuGroups;
    }

    /** Whether the group tessellates on the CPU in hybrid mode: a welded bone whose seam bends, or a bone with no VAO. */
    public boolean isCpuGroup(ModelGroup group)
    {
        if (this.cpuGroups != null)
        {
            return this.cpuGroups.contains(group);
        }

        List<ModelVAO> groupVaos = this.model.getVaos().get(group);

        /* A welded bone tessellates on the CPU only while its seam actually bends — at rest it rides
         * its VAO like everything else. Groups with no VAO (shape-keyed meshes) always render immediate. */
        boolean welded = this.weldedGroups.contains(group) && WeldBinding.hasActiveSeam(this.welds, group);

        return welded || groupVaos == null || groupVaos.isEmpty();
    }


    @Override
    public boolean renderGroup(BufferBuilder builder, MatrixStack stack, ModelGroup group, Model model)
    {
        List<ModelVAO> groupVaos = this.model.getVaos().get(group);

        if (this.weldedGroups != null)
        {
            if (this.isCpuGroup(group))
            {
                return this.emitCpuGroups && super.renderGroup(builder, stack, group, model);
            }

            if (!this.drawVaoGroups)
            {
                return false;
            }
        }

        if (groupVaos == null || groupVaos.isEmpty() || !group.isVisible())
        {
            return false;
        }

        float groupR = this.r * group.color.r;
        float groupG = this.g * group.color.g;
        float groupB = this.b * group.color.b;
        float groupA = this.a * group.color.a;
        int groupLight = this.light;

        if (this.stencilMap != null)
        {
            groupLight = this.stencilMap.increment ? group.index : 0;
        }
        else
        {
            int u = (int) Lerps.lerp(groupLight & '\uffff', LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, MathUtils.clamp(group.lighting, 0F, 1F));
            int v = groupLight >> 16 & '\uffff';

            groupLight = u | v << 16;
        }

        /* The material level of the material tab: color/glow/overlay/culling per material of this
         * bone's draws, layered between the form level (already in this.r/g/b/a and this.light) and
         * the bone level (group.color/lighting/overlay above). Picking keeps everything neutral
         * (light carries stencil ids there), and a hurt flash in the overlay UV wins over the color
         * overlay by design. */
        ModelForm modelForm = this.model.form instanceof ModelForm form ? form : null;
        boolean plain = this.stencilMap == null;
        boolean hurtFlash = this.overlay != OverlayTexture.DEFAULT_UV;

        /* One draw per (material, alpha) VAO; bind that material's resolved texture before each. */
        for (ModelVAO vao : groupVaos)
        {
            String material = vao.material;

            if (!this.materialVisibility.test(material))
            {
                continue;
            }

            Texture texture = this.resolveTexture(modelForm, material);
            float r = groupR;
            float g = groupG;
            float b = groupB;
            float a = groupA;
            int light = groupLight;
            Color overlayColor = null;
            int culling = FormMaterial.CULLING_MODEL;
            boolean translucentMesh = vao.translucent;
            boolean allowTranslucentDefer = modelForm == null
                || (modelForm.renderLayer.get() != Form.LAYER_SOLID && modelForm.renderLayer.get() != Form.LAYER_CUTOUT);

            if (plain)
            {
                boolean textureHasTranslucency = texture != null && texture.hasTranslucency();

                a *= CubicModelLoader.resolveEffectiveAlpha(vao.alpha, translucentMesh, textureHasTranslucency);

                if (modelForm != null)
                {
                    Color materialColor = FormMaterialLevels.materialColor(modelForm, material);

                    if (materialColor != null)
                    {
                        r *= materialColor.r;
                        g *= materialColor.g;
                        b *= materialColor.b;
                        a *= materialColor.a;
                    }

                    float glow = FormMaterialLevels.materialGlow(modelForm, material);

                    if (glow > 0F)
                    {
                        int u = (int) Lerps.lerp(light & '\uffff', LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, glow);

                        light = u | (light >> 16 & '\uffff') << 16;
                    }

                    culling = FormMaterialLevels.materialCulling(modelForm, material);
                }

                if (!hurtFlash)
                {
                    overlayColor = FormOverlay.combine(modelForm, material, group);
                }
            }

            int overlay = overlayColor != null ? 0 : this.overlay;
            boolean modelCulling = this.model.isCulling();
            boolean effectiveCull = this.resolveCulling(culling, translucentMesh, modelCulling);

            this.submitVao(stack, vao, texture, overlayColor, r, g, b, a, light, overlay, translucentMesh, allowTranslucentDefer, effectiveCull, modelCulling);
        }

        return false;
    }


    private void submitVao(
        MatrixStack stack,
        ModelVAO vao,
        Texture texture,
        Color overlayColor,
        float r,
        float g,
        float b,
        float a,
        int light,
        int overlay,
        boolean translucentMesh,
        boolean allowTranslucentDefer,
        boolean effectiveCull,
        boolean modelCulling
    )
    {
        boolean plain = this.stencilMap == null;

        if (plain && translucentMesh && allowTranslucentDefer && FormTranslucentQueue.canDeferIrisTranslucent())
        {
            /* Under Iris, defer translucent meshes (glass/lenses) into the post-deferred
             * translucent pass with ENTITIES_TRANSLUCENT so sky, deferred lighting, and
             * SSAO have already completed before glass blends over them. */
            FormTranslucentQueue.addDeferred(this.createVaoCommand(
                stack, vao, GameRenderer::getRenderTypeEntityTranslucentCullProgram,
                FormTranslucentQueue.PASS_SINGLE, false, texture, overlayColor,
                r, g, b, a, light, overlay, effectiveCull
            ));
        }
        else if (plain && translucentMesh && allowTranslucentDefer && FormTranslucentQueue.isActive() && this.program.getUniform("PassMode") != null)
        {
            /* Vanilla world translucent pass: defer whole translucent mesh without depth writes
             * so panes do not occlude interior geometry or panes behind them. */
            ShaderProgram program = this.program;

            FormTranslucentQueue.add(this.createVaoCommand(
                stack, vao, () -> program,
                FormTranslucentQueue.PASS_SINGLE, false, texture, overlayColor,
                r, g, b, a, light, overlay, effectiveCull
            ));
        }
        else if (FormTranslucentQueue.needsSplit(this.program, this.stencilMap, texture, a))
        {
            int previousOverlayTexture = overlayColor != null ? FormOverlay.bind(overlayColor) : 0;
            Matrix4f modelView = ModelVAORenderer.captureModelView(stack);
            Matrix3f normalMat = new Matrix3f(stack.peek().getNormalMatrix());

            this.applyCulling(effectiveCull, modelCulling);
            FormTranslucentQueue.setPassMode(this.program, FormTranslucentQueue.PASS_OPAQUE);
            ModelVAORenderer.render(this.program, vao, modelView, normalMat, r, g, b, a, light, overlay);
            FormTranslucentQueue.setPassMode(this.program, FormTranslucentQueue.PASS_SINGLE);
            this.restoreCulling(effectiveCull, modelCulling);

            if (overlayColor != null)
            {
                FormOverlay.unbind(previousOverlayTexture);
            }

            FormTranslucentQueue.add(new FormTranslucentQueue.ModelVAOCommand(vao, texture, modelView, normalMat, r, g, b, a, light, overlay, effectiveCull)
                .overlayColor(overlayColor));
        }
        else if (FormTranslucentQueue.needsWholeDefer(this.program, this.stencilMap, a))
        {
            /* Uniform whole-model fades keep depth writes to preserve self-occlusion. */
            ShaderProgram program = this.program;

            FormTranslucentQueue.add(this.createVaoCommand(
                stack, vao, () -> program,
                FormTranslucentQueue.PASS_SINGLE, true, texture, overlayColor,
                r, g, b, a, light, overlay, effectiveCull
            ));
        }
        else if (plain && translucentMesh && allowTranslucentDefer && !BBSRendering.isIrisShadowPass())
        {
            /* Queue inactive (UI preview, Iris shadow pass, offscreen framebuffer, or queue off):
             * defer translucent meshes until after this model's opaque bones have written depth. */
            if (this.deferredDraws == null)
            {
                this.deferredDraws = new ArrayList<>();
            }

            this.deferredDraws.add(new DeferredDraw(
                vao,
                texture,
                overlayColor == null ? null : overlayColor.copy(),
                ModelVAORenderer.captureModelView(stack),
                new Matrix3f(stack.peek().getNormalMatrix()),
                r, g, b, a,
                light, overlay,
                effectiveCull
            ));
        }
        else
        {
            int previousOverlayTexture = overlayColor != null ? FormOverlay.bind(overlayColor) : 0;

            this.applyCulling(effectiveCull, modelCulling);
            ModelVAORenderer.render(this.program, vao, stack, r, g, b, a, light, overlay);
            this.restoreCulling(effectiveCull, modelCulling);

            if (overlayColor != null)
            {
                FormOverlay.unbind(previousOverlayTexture);
            }
        }
    }


    private FormTranslucentQueue.DrawCommand createVaoCommand(
        MatrixStack stack,
        ModelVAO vao,
        Supplier<ShaderProgram> shader,
        int passMode,
        boolean depthWrite,
        Texture texture,
        Color overlayColor,
        float r,
        float g,
        float b,
        float a,
        int light,
        int overlay,
        boolean cull
    )
    {
        return new FormTranslucentQueue.ModelVAOCommand(
            vao,
            shader,
            passMode,
            depthWrite,
            texture,
            ModelVAORenderer.captureModelView(stack),
            new Matrix3f(stack.peek().getNormalMatrix()),
            r, g, b, a,
            light, overlay,
            cull
        ).overlayColor(overlayColor);
    }


    /**
     * Replays translucent mesh draws collected during immediate rendering (UI preview, Iris shadow
     * pass, offscreen framebuffer, or disabled translucent queue) after all opaque bones of this
     * model have written depth.
     */
    public void flushDeferred()
    {
        if (this.deferredDraws == null || this.deferredDraws.isEmpty())
        {
            return;
        }

        boolean modelCulling = this.model.isCulling();
        boolean shadowPass = BBSRendering.isIrisShadowPass();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(shadowPass);

        for (DeferredDraw draw : this.deferredDraws)
        {
            if (draw.texture() != null)
            {
                BBSModClient.getTextures().bindTexture(draw.texture());
            }

            int previousOverlayTexture = draw.overlayColor() != null ? FormOverlay.bind(draw.overlayColor()) : 0;

            if (!shadowPass)
            {
                if (draw.cull())
                {
                    RenderSystem.enableCull();
                }
                else
                {
                    RenderSystem.disableCull();
                }
            }

            ModelVAORenderer.render(this.program, draw.vao(), draw.modelView(), draw.normalMat(), draw.r(), draw.g(), draw.b(), draw.a(), draw.light(), draw.overlay());

            if (draw.overlayColor() != null)
            {
                FormOverlay.unbind(previousOverlayTexture);
            }
        }

        RenderSystem.depthMask(true);

        if (!shadowPass)
        {
            if (modelCulling)
            {
                RenderSystem.enableCull();
            }
            else
            {
                RenderSystem.disableCull();
            }
        }

        this.deferredDraws.clear();
    }


    private Texture resolveTexture(ModelForm modelForm, String material)
    {
        Texture texture = null;

        if (this.textureResolver != null)
        {
            Link link = this.textureResolver.apply(material);

            if (link != null)
            {
                texture = BBSModClient.getTextures().getTexture(link);
                texture = FormPbr.resolveAlbedo(modelForm, material, link, texture);
                BBSModClient.getTextures().bindTexture(texture);
            }
        }

        if (texture == null)
        {
            /* No per-material override — the draw uses the form's base texture bound earlier. */
            texture = BBSModClient.getTextures().getLastBound();
        }

        return texture;
    }


    private boolean resolveCulling(int culling, boolean translucentMesh, boolean modelCulling)
    {
        if (culling == FormMaterial.CULLING_ON)
        {
            return true;
        }

        if (culling == FormMaterial.CULLING_OFF || translucentMesh)
        {
            return false;
        }

        return modelCulling;
    }


    private void applyCulling(boolean effectiveCull, boolean modelCulling)
    {
        if (effectiveCull == modelCulling || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        if (effectiveCull)
        {
            RenderSystem.enableCull();
        }
        else
        {
            RenderSystem.disableCull();
        }
    }


    private void restoreCulling(boolean effectiveCull, boolean modelCulling)
    {
        if (effectiveCull == modelCulling || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        if (modelCulling)
        {
            RenderSystem.enableCull();
        }
        else
        {
            RenderSystem.disableCull();
        }
    }


    private record DeferredDraw(
        ModelVAO vao,
        Texture texture,
        Color overlayColor,
        Matrix4f modelView,
        Matrix3f normalMat,
        float r,
        float g,
        float b,
        float a,
        int light,
        int overlay,
        boolean cull
    )
    {}
}
