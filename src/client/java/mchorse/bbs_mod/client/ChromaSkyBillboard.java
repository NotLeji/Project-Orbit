package mchorse.bbs_mod.client;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

/**
 * Renders the Chroma Sky backdrop billboard strictly in camera view space so
 * that it stays perpendicular to the active camera at the configured distance
 * regardless of camera yaw, pitch, roll, FOV, or aspect ratio.
 */
public final class ChromaSkyBillboard
{
    private static final float FRUSTUM_MARGIN = 1.15F;
    private static final float NEAR_CLAMP_SCALE = 1.05F;
    private static final float FAR_CLAMP_SCALE = 0.99F;
    private static final float EPSILON = 1e-4F;


    /**
     * Renders the chroma sky billboard for the current world frame when
     * enabled and outside of Iris shadow passes.
     */
    public static void render(WorldRenderContext context)
    {
        if (!BBSSettings.chromaSkyEnabled.get() || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        float requestedDistance = BBSSettings.chromaSkyBillboard.get();

        if (requestedDistance <= 0F)
        {
            return;
        }

        MatrixStack stack = context.matrixStack();

        if (stack == null)
        {
            return;
        }

        float fallbackFov = MinecraftClient.getInstance().options.getFov().getValue();
        Matrix4f projection = context.projectionMatrix();

        if (projection == null)
        {
            projection = RenderSystem.getProjectionMatrix();
        }

        QuadLayout layout = computeQuadLayout(projection, requestedDistance, fallbackFov);
        Integer fromCurve = BBSRendering.getChromaSkyColorArgb();
        Color color = Colors.COLOR.set(fromCurve != null ? fromCurve : BBSSettings.chromaSkyColor.get());

        boolean depthWasEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        float[] prevShaderColor = RenderSystem.getShaderColor();
        float prevR = prevShaderColor[0];
        float prevG = prevShaderColor[1];
        float prevB = prevShaderColor[2];
        float prevA = prevShaderColor[3];

        /* Minecraft 1.21.1 keeps the camera view rotation on RenderSystem's
         * model-view stack rather than on context.matrixStack(). Pushing an
         * identity matrix onto the model-view stack places the billboard in
         * view space instead of world space. */
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();

        modelViewStack.pushMatrix();
        modelViewStack.identity();
        RenderSystem.applyModelViewMatrix();

        stack.push();

        try
        {
            MatrixStack.Entry peek = stack.peek();

            peek.getPositionMatrix().identity();
            peek.getNormalMatrix().identity();
            stack.translate(0F, 0F, -layout.distance);

            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);

            BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

            Draw.fillQuad(builder, stack,
                -layout.halfWidth, -layout.halfHeight, 0F,
                layout.halfWidth, -layout.halfHeight, 0F,
                layout.halfWidth, layout.halfHeight, 0F,
                -layout.halfWidth, layout.halfHeight, 0F,
                color.r, color.g, color.b, 1F
            );

            BuiltBuffer built = builder.endNullable();

            if (built != null)
            {
                BufferRenderer.drawWithGlobalProgram(built);
            }
        }
        finally
        {
            stack.pop();

            modelViewStack.popMatrix();
            RenderSystem.applyModelViewMatrix();

            RenderSystem.setShaderColor(prevR, prevG, prevB, prevA);
            RenderSystem.enableCull();

            if (depthWasEnabled)
            {
                RenderSystem.enableDepthTest();
            }
            else
            {
                RenderSystem.disableDepthTest();
            }
        }
    }


    /**
     * Computes the view-space distance and half-extents for a billboard quad
     * that covers the full active frustum while remaining strictly between the
     * near and far clip planes.
     */
    public static QuadLayout computeQuadLayout(Matrix4f projection, float requestedDistance, float fallbackFov)
    {
        float effectiveDistance = Math.max(EPSILON, requestedDistance);

        if (projection != null && isPerspectiveProjection(projection))
        {
            float m22 = projection.m22();
            float m32 = projection.m32();
            float nearDenom = m22 - 1F;
            float farDenom = m22 + 1F;

            if (Math.abs(nearDenom) > EPSILON && Math.abs(farDenom) > EPSILON)
            {
                float zNear = m32 / nearDenom;
                float zFar = m32 / farDenom;

                if (Float.isFinite(zNear) && Float.isFinite(zFar) && zNear > 0F && zFar > zNear)
                {
                    float minDistance = zNear * NEAR_CLAMP_SCALE;
                    float maxDistance = zFar * FAR_CLAMP_SCALE;

                    if (maxDistance > minDistance)
                    {
                        effectiveDistance = Math.max(minDistance, Math.min(maxDistance, effectiveDistance));
                    }
                }
            }

            float m00 = Math.abs(projection.m00());
            float m11 = Math.abs(projection.m11());

            if (m00 > EPSILON && m11 > EPSILON && Float.isFinite(m00) && Float.isFinite(m11))
            {
                float halfWidth = (effectiveDistance / m00) * FRUSTUM_MARGIN;
                float halfHeight = (effectiveDistance / m11) * FRUSTUM_MARGIN;

                return new QuadLayout(effectiveDistance, halfWidth, halfHeight);
            }
        }

        float safeFov = Float.isFinite(fallbackFov) && fallbackFov > 0F ? fallbackFov : 70F;
        float fallbackExtent = effectiveDistance * (float) Math.pow(safeFov / 40F, 2F);

        return new QuadLayout(effectiveDistance, fallbackExtent, fallbackExtent);
    }


    private static boolean isPerspectiveProjection(Matrix4f projection)
    {
        return Math.abs(projection.m23() + 1F) < EPSILON && projection.m32() < 0F;
    }


    private ChromaSkyBillboard()
    {
    }


    /**
     * Immutable view-space placement and half-extents of the chroma billboard.
     */
    public static final class QuadLayout
    {
        public final float distance;
        public final float halfWidth;
        public final float halfHeight;


        public QuadLayout(float distance, float halfWidth, float halfHeight)
        {
            this.distance = distance;
            this.halfWidth = halfWidth;
            this.halfHeight = halfHeight;
        }
    }
}
