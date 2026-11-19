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
    private static int scratchWidth;
    private static int scratchHeight;
    private static SimpleFramebuffer handDepth;
    private static int handDepthWidth;
    private static int handDepthHeight;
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

        ensureScratch(main.textureWidth, main.textureHeight);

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
            ensureHandDepth(main.textureWidth, main.textureHeight);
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

        setMatrix("InvViewProj", invViewProj);
        setVec3("CameraPos", (float) cameraPos.x, (float) cameraPos.y, (float) cameraPos.z);
        setFloat("HandMask", maskHand ? 1F : 0F);
        setFloat("HandDebug", HAND_DEBUG ? 1F : 0F);
        setFloat("HasCharMask", hasCharMask ? 1F : 0F);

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

            ShadowMapper.applyPersisted(light);

            boolean groupFiltered = false;

            if (light.groupFilter && !light.groups.isEmpty())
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

        int location = GlUniform.getUniformLocation(shader.getGlRef(), "ShadowAtlas");

        if (location >= 0)
        {
            GlUniform.uniform1(location, 2);
        }

        GlStateManager._activeTexture(GL13.GL_TEXTURE2);
        GlStateManager._bindTexture(atlas);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, atlas);

        int color = ShadowAtlas.getColorTexture();

        if (color != -1)
        {
            int colorLocation = GlUniform.getUniformLocation(shader.getGlRef(), "ShadowColor");

            if (colorLocation >= 0)
            {
                GlUniform.uniform1(colorLocation, 3);
            }

            GlStateManager._activeTexture(GL13.GL_TEXTURE3);
            GlStateManager._bindTexture(color);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, color);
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

        int location = GlUniform.getUniformLocation(shader.getGlRef(), "HandDepth");

        if (location >= 0)
        {
            GlUniform.uniform1(location, 6);
        }

        GlStateManager._activeTexture(GL13.GL_TEXTURE6);
        GlStateManager._bindTexture(handDepthTexForFrame);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, handDepthTexForFrame);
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

        setVec3("LightPos", (float) light.x, (float) light.y, (float) light.z);
        setVec3("LightColor", light.r, light.g, light.b);
        setVec4("LightParams", light.intensity, light.range, light.effectiveSourceRadius(), typeIndex(light));
        setVec4("LightDir", light.dirX, light.dirY, light.dirZ, light.cosOuter);

        if (ambient)
        {
            float mode = light.hemisphere ? 2F : (light.boxVolume ? 1F : 0F);

            setVec4("LightShape", light.edgeFalloff, light.sizeX, light.sizeY, mode);
            setVec4("LightUp", light.upX, light.upY, light.upZ, light.sizeZ);
            setVec4("LightBarn", light.groundR, light.groundG, light.groundB, light.occlusion);
        }
        else
        {
            setVec4("LightShape",
                area ? light.barnSoftness : light.cosInner,
                area ? light.width : light.coneScaleX,
                tube ? light.thickness : (area ? light.height : light.coneScaleY),
                light.areaShape.ordinal() + (area && light.twoSided ? 10F : 0F));
            setVec4("LightUp", light.upX, light.upY, light.upZ, light.spread);
            setVec4("LightBarn", light.barnTop, light.barnBottom, light.barnLeft, light.barnRight);
        }

        float across = light.type == Light.Type.SPOT && ShadowMapper.usesCube(light)
            ? -ShadowAtlas.TILES_ACROSS : ShadowAtlas.TILES_ACROSS;

        setVec4("ShadowSlot", light.shadowTile, across, ShadowAtlas.NEAR, light.shadowSoft);
        setVec4("AtlasInfo", ShadowAtlas.TILE_SIZE, LezyLightAPI.shadowFilterStep(), 0F, 0F);

        float waterDist = System.getProperty("lezylight.water.off") != null ? -3F : light.waterDist;

        setVec4("Dispersion", light.dispersion, light.dispersionScale, Light.dispersionPhase(), waterDist);
        setVec4("LightExtra", light.translucency, light.iesProfile, light.waterY, light.rim);
        setVec4("LightCel", light.cel ? 1F : 0F, light.celSoftness, light.celShadowShift, light.celShadowLevel);
        setVec4("LightAffect", (light.affectBlocks ? 1F : 0F) + (light.affectEntities ? 2F : 0F),
            PROBE, light.outline, light.outlineWidth);
        setVec4("LightContour", light.outlineBlur, light.rimWidth, groupFiltered ? 1F : 0F,
            groupFiltered && CharacterMask.hasCharacters() ? 1F : 0F);
        setVec4("LightOutlineX", light.outlineInner, light.outlineTarget,
            CharacterMask.hasCharacters() ? 1F : 0F, light.outlineBlend);
        setFloat("LightFalloff", (float) light.falloffMode);
        setFloat("GateDebug", GATE_DEBUG ? 1F : 0F);
        setFloat("LightDebug", LIGHT_DEBUG ? 1F : 0F);
        setFloat("WaterDebug", System.getProperty("lezylight.water.debug") != null ? 1F : 0F);
        setFloat("SpecRim", light.specRim);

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
        unbindSamplerObjects();
        bindShadowAtlasHard();
        bindHandDepthHard();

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


    private static float typeIndex(Light light)
    {
        return switch (light.type)
        {
            case SPOT -> 1F;
            case AREA -> 2F;
            case AMBIENT -> 3F;
            case POINT -> 0F;
        };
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


    private static void setFloat(String name, float x)
    {
        GlUniform uniform = shader.getUniform(name);

        if (uniform != null)
        {
            uniform.set(x);
        }
    }


    private static void ensureScratch(int width, int height)
    {
        if (scratch != null && scratchWidth == width && scratchHeight == height)
        {
            return;
        }

        if (scratch != null)
        {
            scratch.delete();
        }

        scratch = new SimpleFramebuffer(width, height, true, MinecraftClient.IS_SYSTEM_MAC);
        scratchWidth = width;
        scratchHeight = height;
    }


    private static void ensureHandDepth(int width, int height)
    {
        if (handDepth != null && handDepthWidth == width && handDepthHeight == height)
        {
            return;
        }

        if (handDepth != null)
        {
            handDepth.delete();
        }

        handDepth = new SimpleFramebuffer(width, height, true, MinecraftClient.IS_SYSTEM_MAC);
        handDepthWidth = width;
        handDepthHeight = height;
    }


    private LightCompositor()
    {}
}
