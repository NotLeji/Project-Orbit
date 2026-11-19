package mchorse.bbs_mod.forms.renderers.lights;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.forms.forms.lights.SpotLightForm;
import mchorse.bbs_mod.forms.forms.lights.values.LightAir;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.LezyLightRenderer;
import mchorse.bbs_mod.lezylight.LightGuideDrag;
import mchorse.bbs_mod.lezylight.collect.FilmLightTracker;
import mchorse.bbs_mod.lezylight.collect.FormLightCollector;
import mchorse.bbs_mod.lezylight.collect.ModelBlockRenderTracker;
import mchorse.bbs_mod.lezylight.render.GizmoPass;
import mchorse.bbs_mod.lezylight.render.LightGuide;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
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
    protected static final int CIRCLE_SEGMENTS = 32;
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


    protected static void line(BufferBuilder b, Matrix4f m, float x1, float y1, float z1,
        float x2, float y2, float z2, float r, float g, float bl, float a)
    {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dz = z2 - z1;
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        LightGuide.line(b, m, x1, y1, z1, x2, y2, z2, LightGuide.wireThickness(length), r, g, bl, a);
    }


    protected static void circle(BufferBuilder b, Matrix4f m, float cx, float cy, float cz, float radius,
        float ax, float ay, float az, float bx, float by, float bz, float r, float g, float bl, float a)
    {
        LightGuide.ring(b, m, cx, cy, cz, radius, LightGuide.wireThickness(radius), ax, ay, az, bx, by, bz, r, g, bl, a);
    }


    protected static void box(BufferBuilder b, Matrix4f m, float hx, float hy, float hz,
        float r, float g, float bl, float a)
    {
        for (int i = 0; i < 4; i++)
        {
            float sy = (i & 1) == 0 ? -hy : hy;
            float sz = (i & 2) == 0 ? -hz : hz;

            line(b, m, -hx, sy, sz, hx, sy, sz, r, g, bl, a);
        }

        for (int i = 0; i < 4; i++)
        {
            float sx = (i & 1) == 0 ? -hx : hx;
            float sz = (i & 2) == 0 ? -hz : hz;

            line(b, m, sx, -hy, sz, sx, hy, sz, r, g, bl, a);
        }

        for (int i = 0; i < 4; i++)
        {
            float sx = (i & 1) == 0 ? -hx : hx;
            float sy = (i & 2) == 0 ? -hy : hy;

            line(b, m, sx, sy, -hz, sx, sy, hz, r, g, bl, a);
        }
    }


    protected static void fan(BufferBuilder b, Matrix4f m, float cx, float cy, float cz, float radius,
        float ax, float ay, float az, float bx, float by, float bz, float r, float g, float bl, float a)
    {
        for (int i = 0; i < CIRCLE_SEGMENTS; i++)
        {
            double a0 = i / (double) CIRCLE_SEGMENTS * Math.PI * 2D;
            double a1 = (i + 1) / (double) CIRCLE_SEGMENTS * Math.PI * 2D;
            float x0 = cx + ax * (float) Math.cos(a0) * radius + bx * (float) Math.sin(a0) * radius;
            float y0 = cy + ay * (float) Math.cos(a0) * radius + by * (float) Math.sin(a0) * radius;
            float z0 = cz + az * (float) Math.cos(a0) * radius + bz * (float) Math.sin(a0) * radius;
            float x1 = cx + ax * (float) Math.cos(a1) * radius + bx * (float) Math.sin(a1) * radius;
            float y1 = cy + ay * (float) Math.cos(a1) * radius + by * (float) Math.sin(a1) * radius;
            float z1 = cz + az * (float) Math.cos(a1) * radius + bz * (float) Math.sin(a1) * radius;

            b.vertex(m, cx, cy, cz).color(r, g, bl, a);
            b.vertex(m, x0, y0, z0).color(r, g, bl, 0F);
            b.vertex(m, x1, y1, z1).color(r, g, bl, 0F);
            b.vertex(m, x1, y1, z1).color(r, g, bl, 0F);
        }
    }


    protected static void sphere(BufferBuilder b, Matrix4f m, float cx, float cy, float cz, float radius,
        float r, float g, float bl, float a)
    {
        circle(b, m, cx, cy, cz, radius, 1F, 0F, 0F, 0F, 1F, 0F, r, g, bl, a);
        circle(b, m, cx, cy, cz, radius, 1F, 0F, 0F, 0F, 0F, 1F, r, g, bl, a);
        circle(b, m, cx, cy, cz, radius, 0F, 1F, 0F, 0F, 0F, 1F, r, g, bl, a);
    }


    private static void coneFan(BufferBuilder b, Matrix4f m, float length, float mouth,
        float r, float g, float bl, float a)
    {
        for (int i = 0; i < CIRCLE_SEGMENTS; i++)
        {
            double a0 = i / (double) CIRCLE_SEGMENTS * Math.PI * 2D;
            double a1 = (i + 1) / (double) CIRCLE_SEGMENTS * Math.PI * 2D;
            float x0 = (float) Math.cos(a0) * mouth;
            float y0 = (float) Math.sin(a0) * mouth;
            float x1 = (float) Math.cos(a1) * mouth;
            float y1 = (float) Math.sin(a1) * mouth;

            b.vertex(m, 0F, 0F, 0F).color(r, g, bl, a);
            b.vertex(m, x0, y0, length).color(r, g, bl, 0F);
            b.vertex(m, x1, y1, length).color(r, g, bl, 0F);
            b.vertex(m, x1, y1, length).color(r, g, bl, 0F);
        }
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
        UIFilmPanel panel = dashboard.getPanel(UIFilmPanel.class);

        if (panel == null)
        {
            return false;
        }

        UIFilmController controller = panel.getController();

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

        if (mchorse.bbs_mod.client.BBSRendering.isIrisShadowPass())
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
            && !mchorse.bbs_mod.client.BBSRendering.isCustomSize()
            && !LezyLightRenderer.isShadowPassActive()
            && !FilmLightTracker.isMaskCapturing()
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

        fan(b, m, 0F, 0F, 0F, glowR, 1F, 0F, 0F, 0F, 1F, 0F, r, g, bl, glowA);
        fan(b, m, 0F, 0F, 0F, glowR, 1F, 0F, 0F, 0F, 0F, 1F, r, g, bl, glowA);
        fan(b, m, 0F, 0F, 0F, glowR, 0F, 1F, 0F, 0F, 0F, 1F, r, g, bl, glowA);

        if (air.haze > 0.001F)
        {
            float hazeR = Math.min(range * 0.6F, 8F);
            float hazeA = Math.min(0.22F, air.haze * 0.05F);

            fan(b, m, 0F, 0F, 0F, hazeR, 1F, 0F, 0F, 0F, 1F, 0F, r, g, bl, hazeA);
            fan(b, m, 0F, 0F, 0F, hazeR, 1F, 0F, 0F, 0F, 0F, 1F, r, g, bl, hazeA);
            fan(b, m, 0F, 0F, 0F, hazeR, 0F, 1F, 0F, 0F, 0F, 1F, r, g, bl, hazeA);
        }

        /* Place ground pool on camera-unrotated preview floor plane (y = 0.02) via sceneToView so rotating the lamp never tilts the pool. */
        Matrix4f sceneToView = context != null && context.camera != null ? context.camera.view : m;

        if (Math.abs(sceneToView.determinant()) > 1.0E-8F)
        {
            Vector4f viewPos = m.transform(new Vector4f(0F, 0F, 0F, 1F));
            Vector4f scenePos = new Matrix4f(sceneToView).invert().transform(viewPos);
            float poolR = Math.min(range, 24F);
            float poolA = Math.min(0.3F, 0.04F + intensity * 0.025F);

            fan(b, sceneToView, scenePos.x, 0.02F, scenePos.z, poolR, 1F, 0F, 0F, 0F, 0F, 1F, r, g, bl, poolA);
        }

        if (this.form instanceof SpotLightForm spot && air.beam > 0.001F)
        {
            float length = Math.min(range, 12F);
            float mouth = (float) Math.tan(Math.toRadians(spot.angle.get() * 0.5F)) * length;
            float coneA = Math.min(0.28F, 0.05F + air.beam * 0.05F);

            coneFan(b, m, length, mouth, r, g, bl, coneA);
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
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.depthMask(false);
            RenderSystem.disableDepthTest();

            BufferRenderer.drawWithGlobalProgram(built);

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
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();

            BufferRenderer.drawWithGlobalProgram(fxBuilt);
        }

        BufferBuilder gizmo = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        this.buildGizmo(gizmo, matrix, color.r, color.g, color.b, 0.85F);

        BuiltBuffer gizmoBuilt = gizmo.endNullable();

        if (gizmoBuilt != null)
        {
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.depthMask(false);
            RenderSystem.disableDepthTest();

            BufferRenderer.drawWithGlobalProgram(gizmoBuilt);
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

            if (!(current instanceof UIFilmPanel))
            {
                return false;
            }
        }

        return filmNotPlaying(dashboard);
    }
}
