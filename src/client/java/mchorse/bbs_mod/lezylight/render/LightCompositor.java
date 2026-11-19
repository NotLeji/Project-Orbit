package mchorse.bbs_mod.lezylight.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.lezylight.iris.IrisCompat;
import mchorse.bbs_mod.lezylight.shadow.ShadowAtlas;
import mchorse.bbs_mod.lezylight.shadow.ShadowMapper;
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
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

import java.util.List;

/**
 * Per-light scissored deferred surface compositor over the finished vanilla frame.
 */
public final class LightCompositor
{
    static final int MAX_SHADED = 32;
    public static final float PROBE =
        System.getenv("LEZYLIGHT_PROBE") != null || Boolean.getBoolean("lezylight.probe") ? 1F : 0F;

    private static final boolean GATE_DEBUG = System.getProperty("lezylight.shadow.gatedebug") != null;
    private static final boolean LIGHT_DEBUG = System.getProperty("lezylight.light.debug") != null;
    private static final boolean HAND_DEBUG = System.getProperty("lezylight.hand.debug") != null;

    private static ShaderProgram shader;
    private static SimpleFramebuffer scratch;
    private static SimpleFramebuffer handDepth;
    private static int handDepthTexForFrame = -1;


    /**
     * Registers the loaded composite surface shader program.
     */
    public static void setShader(ShaderProgram program)
    {
        shader = program;
    }


    /**
     * Prepares the shadow atlas at world render end so the post stage can sample shadows.
     */
    public static void render(WorldRenderContext context)
    {
        if (shader == null)
        {
            shader = BBSShaders.getLightCompositeProgram();
        }

        if (!LezyLightAPI.isEnabled() || shader == null
            || IrisCompat.packInUse() || BBSRendering.isIrisShadersEnabled())
        {
            return;
        }

        Vec3d cameraPos = context.camera().getPos();
        List<Light> lights = LightRegistry.getLights(cameraPos.x, cameraPos.y, cameraPos.z, MAX_SHADED);

        if (lights.isEmpty())
        {
            return;
        }

        Matrix4f proj = context.projectionMatrix() != null
            ? context.projectionMatrix() : RenderSystem.getProjectionMatrix();
        Matrix4f viewProj = new Matrix4f(proj).mul(context.positionMatrix());

        ShadowMapper.renderAll(lights, viewProj);
    }


    /**
     * Renders surface lighting over the finished main framebuffer during the post stage.
     */
    public static void renderFallback(Matrix4f invViewProj, Matrix4f viewProj, Vec3d cameraPos, int depthTexture)
    {
        if (shader == null)
        {
            shader = BBSShaders.getLightCompositeProgram();
        }

        if (shader == null)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        Framebuffer main = mc.getFramebuffer();
        List<Light> lights = LightRegistry.getLights(cameraPos.x, cameraPos.y, cameraPos.z, MAX_SHADED);

        if (lights.isEmpty())
        {
            return;
        }

        scratch = RenderPassHelper.ensureFramebuffer(scratch, main.textureWidth, main.textureHeight);

        int prevFbo = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);

        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.fbo);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, scratch.fbo);
        GL30.glBlitFramebuffer(0, 0, main.textureWidth, main.textureHeight,
            0, 0, scratch.textureWidth, scratch.textureHeight,
            GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);

        boolean maskHand = !IrisCompat.packInUse()
            && !BBSRendering.isIrisShadersEnabled()
            && mc.options.getPerspective().isFirstPerson();

        if (maskHand)
        {
            handDepth = RenderPassHelper.ensureFramebuffer(handDepth, main.textureWidth, main.textureHeight);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.fbo);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, handDepth.fbo);
            GL30.glBlitFramebuffer(0, 0, main.textureWidth, main.textureHeight,
                0, 0, handDepth.textureWidth, handDepth.textureHeight,
                GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        }

        main.beginWrite(false);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, main.fbo);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDepthMask(false);
        GL11.glColorMask(true, true, true, true);
        GL11.glEnable(GL11.GL_BLEND);

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();

        shader.addSampler("DiffuseSampler", scratch.getColorAttachment());
        shader.addSampler("DepthSampler", depthTexture);
        handDepthTexForFrame = maskHand ? handDepth.getDepthAttachment() : depthTexture;
        shader.addSampler("HandDepth", handDepthTexForFrame);

        int charMask = CharacterMask.getDepthTexture();
        boolean hasCharMask = CharacterMask.hasCharacters() && charMask > 0;

        shader.addSampler("CharMask", charMask > 0 ? charMask : depthTexture);

        if (ShadowAtlas.getTexture() != -1)
        {
            shader.addSampler("ShadowAtlas", ShadowAtlas.getTexture());
        }

        if (ShadowAtlas.getColorTexture() != -1)
        {
            shader.addSampler("ShadowColor", ShadowAtlas.getColorTexture());
        }

        RenderPassHelper.setMatrix(shader, "InvViewProj", invViewProj);
        RenderPassHelper.setVec3(shader, "CameraPos", (float) cameraPos.x, (float) cameraPos.y, (float) cameraPos.z);
        RenderPassHelper.setFloat(shader, "HandMask", maskHand ? 1F : 0F);
        RenderPassHelper.setFloat(shader, "HandDebug", HAND_DEBUG ? 1F : 0F);
        RenderPassHelper.setFloat(shader, "HasCharMask", hasCharMask ? 1F : 0F);

        if (maskHand)
        {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
        }

        for (Light light : lights)
        {
            int fit = LightScreenRect.compute(light, viewProj, cameraPos,
                main.textureWidth, main.textureHeight);

            if (fit == LightScreenRect.OFFSCREEN)
            {
                continue;
            }

            RenderPassHelper.applyScissor(fit);

            ShadowMapper.applyPersisted(light);

            boolean groupFiltered = false;

            if (light.isGroupFiltered())
            {
                int mask = GroupMask.slotFor(light);

                if (mask > 0)
                {
                    groupFiltered = true;
                    shader.addSampler("GroupMaskTex", mask);
                }
            }

            if (!groupFiltered)
            {
                shader.addSampler("GroupMaskTex", depthTexture);
            }

            drawLight(light, groupFiltered);
        }

        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        if (maskHand)
        {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
    }


    private static void bindShadowAtlasHard()
    {
        int atlas = ShadowAtlas.getTexture();

        if (atlas == -1)
        {
            return;
        }

        shader.bind();
        RenderPassHelper.bindTextureUnit(shader, "ShadowAtlas", 2, atlas);

        int color = ShadowAtlas.getColorTexture();

        if (color != -1)
        {
            RenderPassHelper.bindTextureUnit(shader, "ShadowColor", 3, color);
        }

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
    }


    private static void bindHandDepthHard()
    {
        if (handDepthTexForFrame <= 0)
        {
            return;
        }

        shader.bind();
        RenderPassHelper.bindTextureUnit(shader, "HandDepth", 6, handDepthTexForFrame);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
    }


    private static void unbindSamplerObjects()
    {
        for (int u = 0; u <= 6; u++)
        {
            GL33.glBindSampler(u, 0);
        }
    }


    private static void drawLight(Light light, boolean groupFiltered)
    {
        if (light.intensity <= 0.001F)
        {
            return;
        }

        boolean area = light.type == Light.Type.AREA;
        boolean ambient = light.type == Light.Type.AMBIENT;
        boolean tube = area && light.areaShape == Light.AreaShape.TUBE;

        RenderPassHelper.setVec3(shader, "LightPos", (float) light.x, (float) light.y, (float) light.z);
        RenderPassHelper.setVec3(shader, "LightColor", light.r, light.g, light.b);
        RenderPassHelper.setVec4(shader, "LightParams", light.intensity, light.range, light.effectiveSourceRadius(), RenderPassHelper.typeIndex(light));
        RenderPassHelper.setVec4(shader, "LightDir", light.dirX, light.dirY, light.dirZ, light.cosOuter);

        if (ambient)
        {
            float mode = light.hemisphere ? 2F : (light.boxVolume ? 1F : 0F);

            RenderPassHelper.setVec4(shader, "LightShape", light.edgeFalloff, light.sizeX, light.sizeY, mode);
            RenderPassHelper.setVec4(shader, "LightUp", light.upX, light.upY, light.upZ, light.sizeZ);
            RenderPassHelper.setVec4(shader, "LightBarn", light.groundR, light.groundG, light.groundB, light.occlusion);
        }
        else
        {
            RenderPassHelper.setVec4(shader, "LightShape",
                area ? light.barnSoftness : light.cosInner,
                area ? light.width : light.coneScaleX,
                tube ? light.thickness : (area ? light.height : light.coneScaleY),
                light.areaShape.ordinal() + (area && light.twoSided ? 10F : 0F));
            RenderPassHelper.setVec4(shader, "LightUp", light.upX, light.upY, light.upZ, light.spread);
            RenderPassHelper.setVec4(shader, "LightBarn", light.barnTop, light.barnBottom, light.barnLeft, light.barnRight);
        }

        float across = light.type == Light.Type.SPOT && ShadowMapper.usesCube(light)
            ? -ShadowAtlas.TILES_ACROSS : ShadowAtlas.TILES_ACROSS;

        RenderPassHelper.setVec4(shader, "ShadowSlot", light.shadowTile, across, ShadowAtlas.NEAR, light.shadowSoft);
        RenderPassHelper.setVec4(shader, "AtlasInfo", ShadowAtlas.TILE_SIZE, LezyLightAPI.shadowFilterStep(), 0F, 0F);
        RenderPassHelper.setVec4(shader, "Dispersion", light.dispersion, light.dispersionScale, Light.dispersionPhase(), RenderPassHelper.waterDist(light));
        RenderPassHelper.setVec4(shader, "LightExtra", light.translucency, light.iesProfile, light.waterY, light.rim);
        RenderPassHelper.setVec4(shader, "LightCel", light.cel ? 1F : 0F, light.celSoftness, light.celShadowShift, light.celShadowLevel);
        RenderPassHelper.setVec4(shader, "LightAffect", (light.affectBlocks ? 1F : 0F) + (light.affectEntities ? 2F : 0F),
            PROBE, light.outline, light.outlineWidth);
        RenderPassHelper.setVec4(shader, "LightContour", light.outlineBlur, light.rimWidth, groupFiltered ? 1F : 0F,
            groupFiltered && CharacterMask.hasCharacters() ? 1F : 0F);
        RenderPassHelper.setVec4(shader, "LightOutlineX", light.outlineInner, light.outlineTarget,
            CharacterMask.hasCharacters() ? 1F : 0F, light.outlineBlend);
        RenderPassHelper.setFloat(shader, "LightFalloff", (float) light.falloffMode);
        RenderPassHelper.setFloat(shader, "GateDebug", GATE_DEBUG ? 1F : 0F);
        RenderPassHelper.setFloat(shader, "LightDebug", LIGHT_DEBUG ? 1F : 0F);
        RenderPassHelper.setFloat(shader, "WaterDebug", System.getProperty("lezylight.water.debug") != null ? 1F : 0F);
        RenderPassHelper.setFloat(shader, "SpecRim", light.specRim);
        RenderPassHelper.setActorSlots(shader, light);

        if (light.shadowTile >= 0 && light.type == Light.Type.SPOT)
        {
            RenderPassHelper.setMatrix(shader, "LightViewProj", light.shadowMatrix);
        }

        RenderSystem.setShader(() -> shader);
        unbindSamplerObjects();
        bindShadowAtlasHard();
        bindHandDepthHard();
        RenderPassHelper.drawAdditiveFullscreenQuad();
    }


    private LightCompositor()
    {}
}
