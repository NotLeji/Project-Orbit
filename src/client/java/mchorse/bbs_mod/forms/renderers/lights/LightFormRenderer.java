package mchorse.bbs_mod.forms.renderers.lights;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.forms.forms.lights.SpotLightForm;
import mchorse.bbs_mod.forms.forms.lights.values.LightAir;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.LezyLightRenderer;
import mchorse.bbs_mod.lezylight.LightGuideDrag;
import mchorse.bbs_mod.lezylight.collect.FormLightCollector;
import mchorse.bbs_mod.lezylight.collect.ModelBlockRenderTracker;
import mchorse.bbs_mod.lezylight.render.GizmoPass;
import mchorse.bbs_mod.lezylight.render.LightGuide;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.colors.Color;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.math.BlockPos;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Shared 3D gizmo, stencil grab handle, and UI portrait renderer for all light forms.
 */
public abstract class LightFormRenderer <T extends LightForm> extends FormRenderer<T>
{
    protected static final float MAX_GIZMO_REACH = 12F;
    private static final int LARGE_CELL = 56;


    protected static float stencilR(int index)
    {
        return (index & 255) / 255F;
    }


    protected static float stencilG(int index)
    {
        return ((index >> 8) & 255) / 255F;
    }


    protected static float stencilB(int index)
    {
        return ((index >> 16) & 255) / 255F;
    }


    protected static float coneMouth(float angleDegrees, float length)
    {
        return (float) (Math.tan(Math.toRadians(angleDegrees * 0.5F)) * length);
    }


    private static void drawBuilt(BuiltBuffer built)
    {
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);

        BufferRenderer.drawWithGlobalProgram(built);
    }


    private static int readable(int rgb)
    {
        return 0xFF000000 | (BBSSettings.lightSurfaces() ? mix(rgb, 0x000000, 0.35F) : mix(rgb, 0xFFFFFF, 0.5F));
    }


    private static int mix(int rgb, int target, float factor)
    {
        int out = 0;

        for (int shift = 0; shift <= 16; shift += 8)
        {
            int a = (rgb >> shift) & 0xFF;
            int b = (target >> shift) & 0xFF;

            out |= (int) (a + (b - a) * factor) << shift;
        }

        return out;
    }


    private static boolean filmNotPlaying(UIDashboard dashboard)
    {
        UIProjectPanel panel = dashboard.getPanel(UIProjectPanel.class);

        if (panel == null)
        {
            return false;
        }

        UIProjectController controller = panel.getController();

        return controller.getContext() == null || !controller.isPlaying();
    }


    public LightFormRenderer(T form)
    {
        super(form);
    }


    protected abstract void buildGizmo(BufferBuilder buffer, Matrix4f matrix, float r, float g, float b, float a);


    protected abstract Icon icon();


    @Override
    protected final void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        Color color = this.form.effectiveColor();
        Icon icon = this.icon();
        int cell = Math.min(x2 - x1, y2 - y1);
        boolean large = cell >= LARGE_CELL;
        int rgb = color.getRGBColor() & 0xFFFFFF;
        int cx = (x1 + x2) / 2;
        int cy = (y1 + y2) / 2;
        float punch = Math.min(1F, this.form.intensity.get() / 6F);
        int alpha = 0x28 + (int) (0x58 * punch);
        int radius = Math.max(6, Math.round(cell * 0.42F));

        context.batcher.dropCircleShadow(cx, cy, radius, 0, 32, (alpha << 24) | rgb, rgb);

        float glyph = large ? icon.w * 2F : icon.w;

        context.batcher.texturedBox(BBSModClient.getTextures().getTexture(icon.texture), readable(rgb),
            cx - glyph / 2F, cy - glyph / 2F, glyph, glyph,
            icon.x, icon.y, icon.x + icon.w, icon.y + icon.h, icon.textureW, icon.textureH);
    }


    @Override
    protected void render3D(FormRenderingContext context)
    {
        FormLightCollector.collect(this.form, context);

        if (BBSRendering.isIrisShadowPass())
        {
            return;
        }

        if (context.isPicking())
        {
            this.renderGrabHandles(context);

            return;
        }

        if (context.modelRenderer || context.type == FormRenderType.ENTITY)
        {
            LightGuideDrag.captureGuideMatrix(this.form, context.stack.peek().getPositionMatrix());
        }

        Color color = this.form.effectiveColor();

        if (context.ui || context.modelRenderer)
        {
            this.renderPreview(context, color);

            return;
        }

        if (!this.gizmosVisible())
        {
            return;
        }

        GizmoPass.submit(this, new Matrix4f(context.stack.peek().getPositionMatrix()), color.r, color.g, color.b, 0.85F);
    }


    /**
     * Emits this light's wireframe gizmo into {@code buffer}.
     */
    public final void drawGizmoInto(BufferBuilder buffer, Matrix4f matrix, float r, float g, float b, float a)
    {
        this.buildGizmo(buffer, matrix, r, g, b, a);
    }


    protected boolean gizmosVisible()
    {
        return LezyLightAPI.isEnabled()
            && MinecraftClient.getInstance().currentScreen instanceof UIScreen
            && !BBSRendering.isCustomSize()
            && !LezyLightRenderer.isShadowPassActive()
            && !LezyLightRenderer.isMaskCapturing()
            && UIBaseMenu.shouldRenderAxes()
            && this.editingSession();
    }


    protected void buildGrabHandles(BufferBuilder buffer, Matrix4f matrix, FormRenderingContext context)
    {}


    protected void buildEffect(BufferBuilder b, Matrix4f m, FormRenderingContext context)
    {
        Color color = this.form.effectiveColor();
        float r = color.r;
        float g = color.g;
        float bl = color.b;
        float intensity = this.form.intensity.get();
        float range = this.form.range.get();
        LightAir air = this.form.air.get();
        float glowA = Math.min(0.85F, 0.1F + intensity * 0.07F);
        float glowR = 0.45F + Math.min(intensity, 10F) * 0.05F;

        LightGuide.threePlaneFan(b, m, glowR, r, g, bl, glowA);

        if (air.haze > 0.001F)
        {
            float hazeR = Math.min(range * 0.6F, 8F);
            float hazeA = Math.min(0.22F, air.haze * 0.05F);

            LightGuide.threePlaneFan(b, m, hazeR, r, g, bl, hazeA);
        }

        /* Place ground pool on camera-unrotated preview floor plane (y = 0.02) via sceneToView so rotating the lamp never tilts the pool. */
        Matrix4f sceneToView = context != null && context.camera != null ? context.camera.view : m;

        if (Math.abs(sceneToView.determinant()) > 1.0E-8F)
        {
            Vector4f viewPos = m.transform(new Vector4f(0F, 0F, 0F, 1F));
            Vector4f scenePos = new Matrix4f(sceneToView).invert().transform(viewPos);
            float poolR = Math.min(range, 24F);
            float poolA = Math.min(0.3F, 0.04F + intensity * 0.025F);

            LightGuide.fan(b, sceneToView, scenePos.x, 0.02F, scenePos.z, poolR, 1F, 0F, 0F, 0F, 0F, 1F, r, g, bl, poolA);
        }

        if (this.form instanceof SpotLightForm spot && air.beam > 0.001F)
        {
            float length = this.gizmoReach();
            float mouth = coneMouth(spot.angle.get(), length);
            float coneA = Math.min(0.28F, 0.05F + air.beam * 0.05F);

            LightGuide.coneFan(b, m, length, mouth, r, g, bl, coneA);
        }
    }


    protected float gizmoReach()
    {
        return Math.min(this.form.range.get(), MAX_GIZMO_REACH);
    }


    protected void sphereGrabHandles(BufferBuilder buffer, Matrix4f matrix, FormRenderingContext context,
        float radius, float grab, String handle)
    {
        for (float[] axes : LightGuide.SPHERE_AXES)
        {
            int index = context.getPickingIndex();

            LightGuide.ring(buffer, matrix, 0F, 0F, 0F, radius, grab, axes[0], axes[1], axes[2], axes[3], axes[4], axes[5],
                stencilR(index), stencilG(index), stencilB(index), 1F);
            context.stencilMap.addPicking(this.form, handle);
        }
    }


    private void renderGrabHandles(FormRenderingContext context)
    {
        if (context.stencilMap == null || !context.stencilMap.increment)
        {
            return;
        }

        if (!context.modelRenderer && (context.type != FormRenderType.ENTITY || !LightGuideDrag.isReplayEditorActive()))
        {
            return;
        }

        BufferBuilder handles = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        this.buildGrabHandles(handles, context.stack.peek().getPositionMatrix(), context);

        BuiltBuffer built = handles.endNullable();

        if (built != null)
        {
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();

            drawBuilt(built);

            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.enableBlend();
        }
    }


    private void renderPreview(FormRenderingContext context, Color color)
    {
        Matrix4f matrix = context.stack.peek().getPositionMatrix();
        BufferBuilder fx = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        this.buildEffect(fx, matrix, context);

        BuiltBuffer fxBuilt = fx.endNullable();

        if (fxBuilt != null)
        {
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
            RenderSystem.enableDepthTest();

            drawBuilt(fxBuilt);
        }

        BufferBuilder gizmo = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        this.buildGizmo(gizmo, matrix, color.r, color.g, color.b, 0.85F);

        BuiltBuffer gizmoBuilt = gizmo.endNullable();

        if (gizmoBuilt != null)
        {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();

            drawBuilt(gizmoBuilt);
        }

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
    }


    private boolean editingSession()
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

        if (dashboard == null)
        {
            return false;
        }

        if (UIScreen.getCurrentMenu() == dashboard)
        {
            UIDashboardPanel current = dashboard.getPanels().panel;

            if (current instanceof UIModelBlockPanel modelPanel)
            {
                ModelBlockEntity edited = modelPanel.getModelBlock();
                BlockPos rendering = ModelBlockRenderTracker.get();

                return edited != null && rendering != null && rendering.equals(edited.getPos());
            }

            if (!(current instanceof UIProjectPanel))
            {
                return false;
            }
        }

        return filmNotPlaying(dashboard);
    }
}
