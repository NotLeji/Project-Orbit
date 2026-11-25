package mchorse.bbs_mod.lezylight.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.forms.renderers.lights.LightFormRenderer;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * Deferred gizmo wireframe pass rendered either at {@code AFTER_TRANSLUCENT} or over the editor viewport.
 */
public final class GizmoPass
{
    private static final List<Entry> QUEUE = new ArrayList<>();
    private static final List<Entry> PENDING = new ArrayList<>();
    private static final Matrix4f CAPTURED_PROJECTION = new Matrix4f();
    private static final Matrix4f CAPTURED_MODELVIEW = new Matrix4f();


    /**
     * Queues a light form gizmo for deferred drawing outside entity render matrix stacks.
     */
    public static void submit(LightFormRenderer<? extends LightForm> renderer, Matrix4f matrix,
        float r, float g, float b, float a)
    {
        QUEUE.add(new Entry(renderer, matrix, r, g, b, a));
    }


    /**
     * World-render {@code AFTER_TRANSLUCENT} flush (or hand-off to UI pass when dashboard is open).
     */
    public static void renderAndClear(WorldRenderContext context)
    {
        if (McpVisionRenderer.isRendering())
        {
            QUEUE.clear();

            return;
        }

        boolean uiFlush = uiFlushExpected();

        if (uiFlush && BBSRendering.isUnfocusedDualPreviewFrame(UIScreen.getCurrentMenu()))
        {
            QUEUE.clear();

            return;
        }

        if (QUEUE.isEmpty())
        {
            PENDING.clear();

            return;
        }

        if (uiFlush)
        {
            PENDING.clear();
            PENDING.addAll(QUEUE);
            QUEUE.clear();

            CAPTURED_PROJECTION.set(RenderSystem.getProjectionMatrix());
            CAPTURED_MODELVIEW.set(RenderSystem.getModelViewMatrix());

            return;
        }

        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        for (Entry entry : QUEUE)
        {
            entry.renderer.drawGizmoInto(buffer, entry.matrix, entry.r, entry.g, entry.b, entry.a);
        }

        QUEUE.clear();
        drawBuffer(buffer);
    }


    /**
     * Clears deferred UI gizmos so switching focused panes does not flash the prior pane's gizmos.
     */
    public static void clearPending()
    {
        PENDING.clear();
    }


    /**
     * Flushes queued world gizmos over the dashboard preview viewport in the UI pass.
     */
    public static void renderInUI(UIContext context, Area area)
    {
        if (PENDING.isEmpty() || area == null)
        {
            return;
        }

        context.batcher.flush();

        MatrixStackUtils.cacheMatrices();
        RenderSystem.setProjectionMatrix(new Matrix4f(CAPTURED_PROJECTION), VertexSorter.BY_Z);
        UIUtils.viewportArea(area);

        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
        Matrix4f baked = new Matrix4f();

        for (Entry entry : PENDING)
        {
            entry.renderer.drawGizmoInto(buffer, baked.set(CAPTURED_MODELVIEW).mul(entry.matrix),
                entry.r, entry.g, entry.b, entry.a);
        }

        if (!BBSRendering.isDualPreviewActive())
        {
            PENDING.clear();
        }

        drawBuffer(buffer);

        MinecraftClient mc = MinecraftClient.getInstance();

        RenderSystem.viewport(0, 0, mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());
        MatrixStackUtils.restoreMatrices();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
    }


    private static boolean uiFlushExpected()
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

        return dashboard != null && UIScreen.getCurrentMenu() == dashboard;
    }


    private static void drawBuffer(BufferBuilder buffer)
    {
        BuiltBuffer built = buffer.endNullable();

        if (built == null)
        {
            return;
        }

        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();

        BufferRenderer.drawWithGlobalProgram(built);

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
    }


    private GizmoPass()
    {}


    private record Entry(LightFormRenderer<? extends LightForm> renderer, Matrix4f matrix,
        float r, float g, float b, float a)
    {}
}
