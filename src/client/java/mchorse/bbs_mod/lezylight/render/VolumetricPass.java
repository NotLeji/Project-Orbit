package mchorse.bbs_mod.lezylight.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.lezylight.iris.IrisCompat;
import mchorse.bbs_mod.lezylight.iris.PackPatcher;
import mchorse.bbs_mod.lezylight.shadow.ShadowAtlas;
import mchorse.bbs_mod.lezylight.shadow.ShadowMapper;
import mchorse.bbs_mod.mixin.client.GameRendererInvoker;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Half-resolution shadowed volumetric beam march, bilateral upsample, and post dust/flare pass.
 */
public final class VolumetricPass
{
    private static final int MAX_BEAMS = 14;
    private static final boolean BEAM_DEBUG = System.getProperty("lezylight.beam.debug") != null;
    private static final boolean NO_HAND_MASK = System.getProperty("lezylight.beam.nohandmask") != null;
    private static final Logger LOG = LoggerFactory.getLogger("lezylight");

    private static final Matrix4f SNAP_INV_VIEW_PROJ = new Matrix4f();
    private static final Matrix4f SNAP_VIEW_PROJ = new Matrix4f();
    private static final List<Light> PACK_SNAPSHOT = new ArrayList<>();
    private static final List<Light> PACK_SNAPSHOT_POOL = new ArrayList<>();

    private static ShaderProgram shader;
    private static ShaderProgram upShader;
    private static SimpleFramebuffer depthCopy;
    private static int depthWidth;
    private static int depthHeight;
    private static SimpleFramebuffer postDepthCopy;
    private static int beamFbo = -1;
    private static int beamTex = -1;
    private static int beamWidth;
    private static int beamHeight;
    private static long lastBeamDebug;
    private static Vec3d snapCamera = Vec3d.ZERO;
    private static Vec3d snapEye = Vec3d.ZERO;
    private static boolean framePrepared;


    /**
     * Registers the loaded volumetric raymarch shader program.
     */
    public static void setShader(ShaderProgram program)
    {
        shader = program;
    }


    /**
     * Registers the loaded bilateral volumetric upsample shader program.
     */
    public static void setUpShader(ShaderProgram program)
    {
        upShader = program;
    }


    /**
     * Clears the Iris pack light snapshot when no lights are active or LezyLight is disabled.
     */
    public static void clearPackSnapshot()
    {
        PACK_SNAPSHOT.clear();
    }


    /**
     * Returns whether any light in {@code lights} casts volumetric beams or ambient haze.
     */
    public static boolean anyVolumetricEligible(List<Light> lights)
    {
        if (lights == null || lights.isEmpty())
        {
            return false;
        }

        for (Light light : lights)
        {
            if (volumetricEligible(light))
            {
                return true;
            }
        }

        return false;
    }


    /**
     * Captures the exact light snapshot uploaded for Iris packs so air passes stay frame-synced.
     */
    public static void snapshotPackLights(List<Light> lights)
    {
        PACK_SNAPSHOT.clear();

        int used = 0;

        for (Light light : lights)
        {
            if (!volumetricEligible(light) && !DustPass.eligible(light) && !FlarePass.eligible(light))
            {
                continue;
            }

            Light copy;

            if (used < PACK_SNAPSHOT_POOL.size())
            {
                copy = PACK_SNAPSHOT_POOL.get(used);
            }
            else
            {
                copy = new Light();
                PACK_SNAPSHOT_POOL.add(copy);
            }

            used++;
            copy.copyFrom(light);
            copy.shadowTile = light.shadowTile;
            copy.shadowMatrix.set(light.shadowMatrix);

            for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
            {
                copy.actorTile[slot] = light.actorTile[slot];
                copy.actorNear[slot] = light.actorNear[slot];
                copy.actorFar[slot] = light.actorFar[slot];
                copy.actorTan[slot] = light.actorTan[slot];
                copy.actorMatrix[slot].set(light.actorMatrix[slot]);
            }

            PACK_SNAPSHOT.add(copy);
        }
    }


    private static List<Light> airPassLights()
    {
        boolean packPatched = IrisCompat.packInUse() && PackPatcher.isCurrentPackPatched();

        return packPatched ? PACK_SNAPSHOT : LightRegistry.getLights();
    }


    /**
     * Captures scene depth and view-projection matrices at the end of world rendering.
     */
    public static void render(WorldRenderContext context)
    {
        framePrepared = false;

        if (shader == null)
        {
            shader = BBSShaders.getLightVolumetricProgram();
        }

        if (!LezyLightAPI.isEnabled() || shader == null)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        Framebuffer main = mc.getFramebuffer();
        List<Light> lights = airPassLights();

        if (lights.isEmpty())
        {
            return;
        }

        boolean fallback = !IrisCompat.packInUse() || !PackPatcher.isCurrentPackPatched();
        int drawn = 0;

        for (Light light : lights)
        {
            if (volumetricEligible(light) || FlarePass.eligible(light) || DustPass.eligible(light)
                || fallback)
            {
                drawn++;
            }
        }

        if (drawn == 0)
        {
            return;
        }

        ensureDepthCopy(main.textureWidth, main.textureHeight);

        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int source = BBSRendering.isIrisShadersEnabled() && prevDraw != 0 ? prevDraw : main.fbo;

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, depthCopy.fbo);
        GL30.glBlitFramebuffer(0, 0, main.textureWidth, main.textureHeight,
            0, 0, depthCopy.textureWidth, depthCopy.textureHeight,
            GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);

        Matrix4f viewProj = new Matrix4f(RenderSystem.getProjectionMatrix());

        viewProj.mul(context.positionMatrix());
        SNAP_VIEW_PROJ.set(viewProj);
        SNAP_INV_VIEW_PROJ.set(viewProj).invert();
        snapCamera = context.camera().getPos();

        float fovTickDelta = context.tickCounter().getTickDelta(true);
        double fov = ((GameRendererInvoker) mc.gameRenderer).bbs$getFov(context.camera(), fovTickDelta, true);
        Matrix4f basicInv = new Matrix4f(mc.gameRenderer.getBasicProjectionMatrix(fov)).invert();
        Matrix4f bobTransform = basicInv.mul(viewProj);
        Vector3f bobT = new Vector3f(bobTransform.m30(), bobTransform.m31(), bobTransform.m32());

        new Matrix3f(bobTransform).invert().transform(bobT);
        snapEye = snapCamera.subtract(bobT.x, bobT.y, bobT.z);
        framePrepared = true;
    }


    /**
     * Composites surface lights, half-res beams, dust motes, and flares at world-render completion.
     */
    public static void renderPost()
    {
        if (shader == null)
        {
            shader = BBSShaders.getLightVolumetricProgram();
        }

        if (upShader == null)
        {
            upShader = BBSShaders.getLightVolumetricUpProgram();
        }

        if (!framePrepared || shader == null || upShader == null)
        {
            return;
        }

        framePrepared = false;

        MinecraftClient mc = MinecraftClient.getInstance();
        Framebuffer main = mc.getFramebuffer();
        Vec3d cameraPos = snapCamera;
        List<Light> ordered = new ArrayList<>(airPassLights());

        ordered.sort((a, b) -> Float.compare(beamWeight(b, cameraPos), beamWeight(a, cameraPos)));

        int[] savedViewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, savedViewport);
        int[] savedScissor = new int[4];
        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, savedScissor);
        boolean savedScissorOn = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);

        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        RenderSystem.viewport(0, 0, main.textureWidth, main.textureHeight);
        RenderSystem.colorMask(true, true, true, true);

        if (!IrisCompat.packInUse() || !PackPatcher.isCurrentPackPatched())
        {
            LightCompositor.renderFallback(SNAP_INV_VIEW_PROJ, SNAP_VIEW_PROJ, cameraPos,
                depthCopy.getDepthAttachment());
        }

        boolean hasBeams = anyVolumetricEligible(ordered);
        boolean hasDust = DustPass.hasEligible(ordered);
        boolean hasFlares = FlarePass.hasEligible(ordered);

        if (hasBeams || hasDust || hasFlares)
        {
            main.beginWrite(false);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, main.fbo);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);

            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE);
            RenderSystem.depthMask(false);
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();

            if (hasBeams)
            {
                ensureBeamBuffer(main.textureWidth, main.textureHeight);
                bindVolumetricSamplers();

                if (beamFbo != -1)
                {
                    marchAndUpsample(main, ordered, cameraPos);
                }
            }

            if (hasDust)
            {
                DustPass.draw(ordered, SNAP_VIEW_PROJ, cameraPos,
                    depthCopy.getDepthAttachment(), main.textureWidth, main.textureHeight,
                    Light.effectClock());
            }

            if (hasFlares)
            {
                FlarePass.draw(ordered, SNAP_VIEW_PROJ, cameraPos,
                    depthCopy.getDepthAttachment(), main.textureWidth, main.textureHeight);
            }
        }

        RenderSystem.disableDepthTest();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableCull();
        RenderSystem.depthMask(false);
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.disableBlend();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE);
        RenderSystem.blendFunc(GlStateManager.SrcFactor.ZERO, GlStateManager.DstFactor.ZERO);
        RenderSystem.defaultBlendFunc();
        GlStateManager._blendEquation(GL14.GL_MIN);
        GlStateManager._blendEquation(GL14.GL_FUNC_ADD);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, main.fbo);

        RenderSystem.viewport(savedViewport[0], savedViewport[1], savedViewport[2], savedViewport[3]);
        GL11.glScissor(savedScissor[0], savedScissor[1], savedScissor[2], savedScissor[3]);

        if (savedScissorOn)
        {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
        }
        else
        {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }


    private static void bindVolumetricSamplers()
    {
        shader.addSampler("DepthSampler", depthCopy.getDepthAttachment());

        if (ShadowAtlas.getTexture() != -1)
        {
            shader.addSampler("ShadowAtlas", ShadowAtlas.getTexture());
        }

        if (ShadowAtlas.getColorTexture() != -1)
        {
            shader.addSampler("ShadowColor", ShadowAtlas.getColorTexture());
        }

        shader.bind();

        int depthLoc = GlUniform.getUniformLocation(shader.getGlRef(), "DepthSampler");
        int atlasLoc = GlUniform.getUniformLocation(shader.getGlRef(), "ShadowAtlas");
        int colorLoc = GlUniform.getUniformLocation(shader.getGlRef(), "ShadowColor");

        if (depthLoc >= 0)
        {
            GlUniform.uniform1(depthLoc, 0);
        }

        if (atlasLoc >= 0)
        {
            GlUniform.uniform1(atlasLoc, 1);
        }

        if (colorLoc >= 0)
        {
            GlUniform.uniform1(colorLoc, 2);
        }

        GL33.glBindSampler(0, 0);
        GL33.glBindSampler(1, 0);
        GL33.glBindSampler(2, 0);

        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, Math.max(ShadowAtlas.getColorTexture(), 0));
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, Math.max(ShadowAtlas.getTexture(), 0));
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, depthCopy.getDepthAttachment());

        GlStateManager._activeTexture(GL13.GL_TEXTURE2);
        GlStateManager._bindTexture(Math.max(ShadowAtlas.getColorTexture(), 0));
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GlStateManager._bindTexture(Math.max(ShadowAtlas.getTexture(), 0));
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(depthCopy.getDepthAttachment());

        setMatrix("InvViewProj", SNAP_INV_VIEW_PROJ);
        setVec3("CameraPos", (float) snapEye.x, (float) snapEye.y, (float) snapEye.z);
        setFloat("GameTime", Light.effectClock());
    }


    private static float beamWeight(Light light, Vec3d camera)
    {
        double dx = light.x - camera.x;
        double dy = light.y - camera.y;
        double dz = light.z - camera.z;

        return (float) ((1D + light.intensity) / (1D + dx * dx + dy * dy + dz * dz));
    }


    private static boolean volumetricEligible(Light light)
    {
        if (light.volumetric <= 0.001F && light.haze <= 0.001F)
        {
            return false;
        }

        return light.type == Light.Type.POINT
            || light.type == Light.Type.SPOT
            || light.type == Light.Type.AREA;
    }


    private static void marchAndUpsample(Framebuffer main, List<Light> ordered, Vec3d cameraPos)
    {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, beamFbo);
        RenderSystem.viewport(0, 0, beamWidth, beamHeight);
        GlStateManager._clearColor(0F, 0F, 0F, 0F);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
        GL11.glDisable(GL11.GL_DEPTH_TEST);

        int budget = MAX_BEAMS;

        for (Light light : ordered)
        {
            if (!volumetricEligible(light))
            {
                continue;
            }

            int fit = LightScreenRect.compute(light, SNAP_VIEW_PROJ, cameraPos, beamWidth, beamHeight);

            if (fit == LightScreenRect.OFFSCREEN)
            {
                continue;
            }

            if (budget-- <= 0)
            {
                continue;
            }

            if (fit == LightScreenRect.PARTIAL)
            {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
                GL11.glScissor(LightScreenRect.RECT[0], LightScreenRect.RECT[1],
                    LightScreenRect.RECT[2], LightScreenRect.RECT[3]);
            }
            else
            {
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
            }

            drawBeam(light);
        }

        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        boolean maskHand = !IrisCompat.packInUse() && !BBSRendering.isIrisShadersEnabled() && !NO_HAND_MASK;

        if (maskHand)
        {
            ensurePostDepthCopy(main.textureWidth, main.textureHeight);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.fbo);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, postDepthCopy.fbo);
            GL30.glBlitFramebuffer(0, 0, main.textureWidth, main.textureHeight,
                0, 0, postDepthCopy.textureWidth, postDepthCopy.textureHeight,
                GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        }

        if (BEAM_DEBUG && System.currentTimeMillis() - lastBeamDebug > 1000L)
        {
            lastBeamDebug = System.currentTimeMillis();

            FloatBuffer px = BufferUtils.createFloatBuffer(4);

            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, beamFbo);
            GL11.glReadPixels(beamWidth / 2, beamHeight / 2, 1, 1, GL11.GL_RGBA, GL11.GL_FLOAT, px);

            String msg = "beam buffer center: r=" + px.get(0) + " g=" + px.get(1)
                + " b=" + px.get(2) + " a(sceneDepth)=" + px.get(3);

            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
            LOG.info(msg + " | maskHand=" + maskHand);
        }

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, main.fbo);
        RenderSystem.viewport(0, 0, main.textureWidth, main.textureHeight);

        int postTex = maskHand ? postDepthCopy.getDepthAttachment() : depthCopy.getDepthAttachment();

        upShader.addSampler("BeamSampler", beamTex);
        upShader.addSampler("DepthSampler", depthCopy.getDepthAttachment());
        upShader.addSampler("PostDepth", postTex);
        upShader.bind();

        int beamLoc = GlUniform.getUniformLocation(upShader.getGlRef(), "BeamSampler");
        int upDepthLoc = GlUniform.getUniformLocation(upShader.getGlRef(), "DepthSampler");
        int postLoc = GlUniform.getUniformLocation(upShader.getGlRef(), "PostDepth");

        if (beamLoc >= 0)
        {
            GlUniform.uniform1(beamLoc, 0);
        }

        if (upDepthLoc >= 0)
        {
            GlUniform.uniform1(upDepthLoc, 1);
        }

        if (postLoc >= 0)
        {
            GlUniform.uniform1(postLoc, 2);
        }

        GL33.glBindSampler(0, 0);
        GL33.glBindSampler(1, 0);
        GL33.glBindSampler(2, 0);

        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, postTex);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, depthCopy.getDepthAttachment());
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, beamTex);

        GlStateManager._activeTexture(GL13.GL_TEXTURE2);
        GlStateManager._bindTexture(postTex);
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GlStateManager._bindTexture(depthCopy.getDepthAttachment());
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(beamTex);

        setUpVec2("BeamTexel", 1F / beamWidth, 1F / beamHeight);
        setUpFloat("HandMask", maskHand ? 1F : 0F);

        RenderSystem.setShader(() -> upShader);
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendEquation(GL14.GL_FUNC_ADD);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);

        BufferBuilder upBuffer = Tessellator.getInstance().begin(
            VertexFormat.DrawMode.QUADS, VertexFormats.POSITION);

        upBuffer.vertex(-1F, -1F, 0F);
        upBuffer.vertex(1F, -1F, 0F);
        upBuffer.vertex(1F, 1F, 0F);
        upBuffer.vertex(-1F, 1F, 0F);

        BuiltBuffer built = upBuffer.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }


    private static void drawBeam(Light light)
    {
        ShadowMapper.applyPersisted(light);

        float type = light.type == Light.Type.SPOT ? 1F : (light.type == Light.Type.AREA ? 2F : 0F);

        setVec3("LightPos", (float) light.x, (float) light.y, (float) light.z);
        setVec3("LightColor", light.r, light.g, light.b);
        setVec4("LightParams", light.volumetric * 0.25F, light.range, light.effectiveSourceRadius(), type);
        setVec4("LightDir", light.dirX, light.dirY, light.dirZ, light.cosOuter);

        float emitterDiameter = light.width;

        if (light.type == Light.Type.AREA)
        {
            emitterDiameter = switch (light.areaShape)
            {
                case RECT -> Math.max(light.width, light.height);
                case TUBE -> Math.max(light.thickness, 0.02F);
                case DISC, SPHERE -> light.width;
            };
        }

        boolean area = light.type == Light.Type.AREA;

        setVec4("LightShape", area ? (light.twoSided ? 1F : 0F) : light.cosInner, emitterDiameter,
            light.haze * 0.25F, area ? light.spread : light.coneScaleX);

        float shadowAcross = light.type == Light.Type.SPOT && ShadowMapper.usesCube(light)
            ? -ShadowAtlas.TILES_ACROSS : ShadowAtlas.TILES_ACROSS;

        setVec4("ShadowSlot", light.shadowTile, shadowAcross, ShadowAtlas.NEAR, 0F);
        setVec4("AtlasInfo", ShadowAtlas.TILE_SIZE, LezyLightAPI.shadowFilterStep(), 0F, 0F);
        setVec4("VolQuality", LezyLightAPI.volStepsPerBlock(),
            LezyLightAPI.volMinSteps(),
            LezyLightAPI.volMaxSteps(),
            LezyLightAPI.volMaxStepsBright());
        setVec4("Dispersion", light.dispersion, light.dispersionScale, Light.dispersionPhase(), light.waterDist);
        setVec4("LightUp", light.upX, light.upY, light.upZ, light.coneScaleY);
        setVec4("LightExtra", light.dust, light.iesProfile, light.waterY, light.rim);
        setFloat("LightFalloff", (float) light.falloffMode);
        setVec4("ActorSlot0", light.actorTile[0], light.actorNear[0], light.actorFar[0], light.actorTan[0]);
        setVec4("ActorSlot1", light.actorTile[1], light.actorNear[1], light.actorFar[1], light.actorTan[1]);
        setVec4("ActorSlot2", light.actorTile[2], light.actorNear[2], light.actorFar[2], light.actorTan[2]);
        setVec4("ActorSlot3", light.actorTile[3], light.actorNear[3], light.actorFar[3], light.actorTan[3]);

        if (light.actorTile[0] >= 0)
        {
            setMatrix("ActorViewProj0", light.actorMatrix[0]);
        }

        if (light.actorTile[1] >= 0)
        {
            setMatrix("ActorViewProj1", light.actorMatrix[1]);
        }

        if (light.actorTile[2] >= 0)
        {
            setMatrix("ActorViewProj2", light.actorMatrix[2]);
        }

        if (light.actorTile[3] >= 0)
        {
            setMatrix("ActorViewProj3", light.actorMatrix[3]);
        }

        if (light.shadowTile >= 0 && light.type == Light.Type.SPOT)
        {
            setMatrix("LightViewProj", light.shadowMatrix);
        }

        RenderSystem.setShader(() -> shader);
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendEquation(GL14.GL_FUNC_ADD);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);

        BufferBuilder buffer = Tessellator.getInstance().begin(
            VertexFormat.DrawMode.QUADS, VertexFormats.POSITION);

        buffer.vertex(-1F, -1F, 0F);
        buffer.vertex(1F, -1F, 0F);
        buffer.vertex(1F, 1F, 0F);
        buffer.vertex(-1F, 1F, 0F);

        BuiltBuffer built = buffer.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }


    private static void setMatrix(String name, Matrix4f value)
    {
        GlUniform uniform = shader.getUniform(name);

        if (uniform != null)
        {
            uniform.set(value);
        }
    }


    private static void setVec3(String name, float x, float y, float z)
    {
        GlUniform uniform = shader.getUniform(name);

        if (uniform != null)
        {
            uniform.set(x, y, z);
        }
    }


    private static void setVec4(String name, float x, float y, float z, float w)
    {
        GlUniform uniform = shader.getUniform(name);

        if (uniform != null)
        {
            uniform.set(x, y, z, w);
        }
    }


    private static void setFloat(String name, float value)
    {
        GlUniform uniform = shader.getUniform(name);

        if (uniform != null)
        {
            uniform.set(value);
        }
    }


    private static void setUpVec2(String name, float x, float y)
    {
        GlUniform uniform = upShader.getUniform(name);

        if (uniform != null)
        {
            uniform.set(x, y);
        }
    }


    private static void setUpFloat(String name, float value)
    {
        GlUniform uniform = upShader.getUniform(name);

        if (uniform != null)
        {
            uniform.set(value);
        }
    }


    private static void ensureDepthCopy(int width, int height)
    {
        if (depthCopy != null && depthWidth == width && depthHeight == height)
        {
            return;
        }

        if (depthCopy != null)
        {
            depthCopy.delete();
        }

        depthCopy = new SimpleFramebuffer(width, height, true, MinecraftClient.IS_SYSTEM_MAC);
        depthWidth = width;
        depthHeight = height;
    }


    private static void ensurePostDepthCopy(int width, int height)
    {
        if (postDepthCopy != null && postDepthCopy.textureWidth == width
            && postDepthCopy.textureHeight == height)
        {
            return;
        }

        if (postDepthCopy != null)
        {
            postDepthCopy.delete();
        }

        postDepthCopy = new SimpleFramebuffer(width, height, true, MinecraftClient.IS_SYSTEM_MAC);
    }


    private static void ensureBeamBuffer(int width, int height)
    {
        int div = LezyLightAPI.volDivisor();
        int w = Math.max(width / div, 1);
        int h = Math.max(height / div, 1);

        if (beamFbo != -1 && beamWidth == w && beamHeight == h)
        {
            return;
        }

        if (beamFbo != -1)
        {
            GL30.glDeleteFramebuffers(beamFbo);
            GL11.glDeleteTextures(beamTex);
            beamFbo = -1;
        }

        beamTex = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, beamTex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, w, h, 0, GL11.GL_RGBA,
            GL11.GL_FLOAT, (FloatBuffer) null);

        int prev = GL30.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);

        beamFbo = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, beamFbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
            GL11.GL_TEXTURE_2D, beamTex, 0);
        GL30.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);

        if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE)
        {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prev);
            GL30.glDeleteFramebuffers(beamFbo);
            GL11.glDeleteTextures(beamTex);
            beamFbo = -1;
            beamTex = -1;

            return;
        }

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prev);
        beamWidth = w;
        beamHeight = h;
    }


    private VolumetricPass()
    {}
}
