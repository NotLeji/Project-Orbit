package mchorse.bbs_mod.vfx.impact;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.camera.clips.screen.ImpactState;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.vfx.VfxQuality;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.Uniform;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.resource.ResourceFactory;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;

/**
 * Full-screen impact frame post-pass shader.
 */
public final class VfxImpactShader
{
    private static final Logger LOG = LogUtils.getLogger();

    private static ShaderProgram program;
    private static Framebuffer scratch;
    private static boolean buildTried;

    private static Uniform uSilhouette;
    private static Uniform uSilColor;
    private static Uniform uBgColor;
    private static Uniform uSilStrokes;
    private static Uniform uSilStrokeAngle;
    private static Uniform uSilStrokeLength;
    private static Uniform uSilStrokeScale;
    private static Uniform uSilStrokeRough;
    private static Uniform uInkBurst;
    private static Uniform uInkColor;
    private static Uniform uInkRadius;
    private static Uniform uInkInner;
    private static Uniform uInkSpikes;
    private static Uniform uInkRough;
    private static Uniform uInkSeed;
    private static Uniform uShockwave;
    private static Uniform uShockwaveProgress;
    private static Uniform uShockwaveRadius;
    private static Uniform uShockwaveWidth;
    private static Uniform uShockwaveColor;
    private static Uniform uFlashStar;
    private static Uniform uFlashStarSize;
    private static Uniform uFlashStarWidth;
    private static Uniform uFlashStarGlow;
    private static Uniform uFlashStarRotation;
    private static Uniform uFlashStarColor;
    private static Uniform uInvert;
    private static Uniform uFlash;
    private static Uniform uGrayscale;
    private static Uniform uThreshold;
    private static Uniform uThresholdLevel;
    private static Uniform uThresholdSoft;
    private static Uniform uChroma;
    private static Uniform uFlashColor;
    private static Uniform uDarkColor;
    private static Uniform uLightColor;
    private static Uniform uFocus;
    private static Uniform uZoomBlur;
    private static Uniform uBlurMode;
    private static Uniform uZoomLines;
    private static Uniform uLinesCount;
    private static Uniform uLinesThickness;
    private static Uniform uLinesInner;
    private static Uniform uLinesMode;
    private static Uniform uLinesSeed;
    private static Uniform uLinesColor;
    private static Uniform uShapes;
    private static Uniform uShapesCount;
    private static Uniform uShapesSize;
    private static Uniform uShapesSpread;
    private static Uniform uCenterStar;
    private static Uniform uCenterCircle;
    private static Uniform uShapesColor;
    private static Uniform uAspect;
    private static Uniform uBlurSamples;
    private static Uniform uShapesMax;


    private VfxImpactShader()
    {}


    public static void build()
    {
        if (program != null)
        {
            program.close();
            program = null;
        }

        try
        {
            program = new ShaderProgram(factory(), "impact", VertexFormats.POSITION_TEXTURE);
            cacheUniforms();
        }
        catch (Exception e)
        {
            LOG.error("[impact] shader program build failed", e);
        }
    }


    private static void cacheUniforms()
    {
        if (program == null)
        {
            return;
        }

        uSilhouette = program.getUniformOrDefault("Silhouette");
        uSilColor = program.getUniformOrDefault("SilColor");
        uBgColor = program.getUniformOrDefault("BgColor");
        uSilStrokes = program.getUniformOrDefault("SilStrokes");
        uSilStrokeAngle = program.getUniformOrDefault("SilStrokeAngle");
        uSilStrokeLength = program.getUniformOrDefault("SilStrokeLength");
        uSilStrokeScale = program.getUniformOrDefault("SilStrokeScale");
        uSilStrokeRough = program.getUniformOrDefault("SilStrokeRough");
        uInkBurst = program.getUniformOrDefault("InkBurst");
        uInkColor = program.getUniformOrDefault("InkColor");
        uInkRadius = program.getUniformOrDefault("InkRadius");
        uInkInner = program.getUniformOrDefault("InkInner");
        uInkSpikes = program.getUniformOrDefault("InkSpikes");
        uInkRough = program.getUniformOrDefault("InkRough");
        uInkSeed = program.getUniformOrDefault("InkSeed");
        uShockwave = program.getUniformOrDefault("Shockwave");
        uShockwaveProgress = program.getUniformOrDefault("ShockwaveProgress");
        uShockwaveRadius = program.getUniformOrDefault("ShockwaveRadius");
        uShockwaveWidth = program.getUniformOrDefault("ShockwaveWidth");
        uShockwaveColor = program.getUniformOrDefault("ShockwaveColor");
        uFlashStar = program.getUniformOrDefault("FlashStar");
        uFlashStarSize = program.getUniformOrDefault("FlashStarSize");
        uFlashStarWidth = program.getUniformOrDefault("FlashStarWidth");
        uFlashStarGlow = program.getUniformOrDefault("FlashStarGlow");
        uFlashStarRotation = program.getUniformOrDefault("FlashStarRotation");
        uFlashStarColor = program.getUniformOrDefault("FlashStarColor");
        uInvert = program.getUniformOrDefault("Invert");
        uFlash = program.getUniformOrDefault("Flash");
        uGrayscale = program.getUniformOrDefault("Grayscale");
        uThreshold = program.getUniformOrDefault("Threshold");
        uThresholdLevel = program.getUniformOrDefault("ThresholdLevel");
        uThresholdSoft = program.getUniformOrDefault("ThresholdSoft");
        uChroma = program.getUniformOrDefault("Chroma");
        uFlashColor = program.getUniformOrDefault("FlashColor");
        uDarkColor = program.getUniformOrDefault("DarkColor");
        uLightColor = program.getUniformOrDefault("LightColor");
        uFocus = program.getUniformOrDefault("Focus");
        uZoomBlur = program.getUniformOrDefault("ZoomBlur");
        uBlurMode = program.getUniformOrDefault("BlurMode");
        uZoomLines = program.getUniformOrDefault("ZoomLines");
        uLinesCount = program.getUniformOrDefault("LinesCount");
        uLinesThickness = program.getUniformOrDefault("LinesThickness");
        uLinesInner = program.getUniformOrDefault("LinesInner");
        uLinesMode = program.getUniformOrDefault("LinesMode");
        uLinesSeed = program.getUniformOrDefault("LinesSeed");
        uLinesColor = program.getUniformOrDefault("LinesColor");
        uShapes = program.getUniformOrDefault("Shapes");
        uShapesCount = program.getUniformOrDefault("ShapesCount");
        uShapesSize = program.getUniformOrDefault("ShapesSize");
        uShapesSpread = program.getUniformOrDefault("ShapesSpread");
        uCenterStar = program.getUniformOrDefault("CenterStar");
        uCenterCircle = program.getUniformOrDefault("CenterCircle");
        uShapesColor = program.getUniformOrDefault("ShapesColor");
        uAspect = program.getUniformOrDefault("Aspect");
        uBlurSamples = program.getUniformOrDefault("uBlurSamples");
        uShapesMax = program.getUniformOrDefault("uShapesMax");
    }


    private static ResourceFactory factory()
    {
        return (id) ->
        {
            ResourceFactory manager = MinecraftClient.getInstance().getResourceManager();

            if (id.getPath().contains("/core/"))
            {
                return manager.getResource(Identifier.of(BBSMod.MOD_ID, id.getPath()));
            }

            return manager.getResource(id);
        };
    }


    public static void render(net.minecraft.client.gl.Framebuffer main)
    {
        if (program == null && !buildTried)
        {
            buildTried = true;
            build();
        }

        if (program == null || main == null || !ImpactState.hasEffect())
        {
            ImpactState.reset();
            return;
        }

        int w = main.textureWidth;
        int h = main.textureHeight;

        if (w <= 0 || h <= 0)
        {
            return;
        }

        Framebuffer fb = ensureScratch();
        Texture tex = fb.getMainTexture();

        if (tex.width != w || tex.height != h)
        {
            fb.resize(w, h);
        }

        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.fbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fb.id);
        GL30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);

        main.beginWrite(true);

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.setShaderTexture(0, fb.getMainTexture().id);

        int silTex = ImpactSilhouette.ready() ? ImpactSilhouette.textureId() : fb.getMainTexture().id;

        RenderSystem.setShaderTexture(1, silTex);
        RenderSystem.setShader(() -> program);

        uploadUniforms(w, h);

        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);

        buffer.vertex(-1F, -1F, 0F).texture(0F, 0F);
        buffer.vertex(1F, -1F, 0F).texture(1F, 0F);
        buffer.vertex(1F, 1F, 0F).texture(1F, 1F);
        buffer.vertex(-1F, 1F, 0F).texture(0F, 1F);

        BuiltBuffer built = buffer.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);

        ImpactState.reset();
    }


    private static void uploadUniforms(int w, int h)
    {
        uSilhouette.set(ImpactState.silhouette);
        uSilColor.set(ImpactState.silR, ImpactState.silG, ImpactState.silB);
        uBgColor.set(ImpactState.bgR, ImpactState.bgG, ImpactState.bgB);

        uSilStrokes.set(ImpactState.silStrokes);
        uSilStrokeAngle.set(ImpactState.silStrokeAngle);
        uSilStrokeLength.set(ImpactState.silStrokeLength);
        uSilStrokeScale.set(ImpactState.silStrokeScale);
        uSilStrokeRough.set(ImpactState.silStrokeRough);

        uInkBurst.set(ImpactState.inkBurst);
        uInkColor.set(ImpactState.inkR, ImpactState.inkG, ImpactState.inkB);
        uInkRadius.set(ImpactState.inkRadius);
        uInkInner.set(ImpactState.inkInner);
        uInkSpikes.set(ImpactState.inkSpikes);
        uInkRough.set(ImpactState.inkRough);
        uInkSeed.set(ImpactState.inkSeed);

        uShockwave.set(ImpactState.shockwave);
        uShockwaveProgress.set(ImpactState.shockwaveProgress);
        uShockwaveRadius.set(ImpactState.shockwaveRadius);
        uShockwaveWidth.set(ImpactState.shockwaveWidth);
        uShockwaveColor.set(ImpactState.swR, ImpactState.swG, ImpactState.swB);

        uFlashStar.set(ImpactState.flashStar);
        uFlashStarSize.set(ImpactState.flashStarSize);
        uFlashStarWidth.set(ImpactState.flashStarWidth);
        uFlashStarGlow.set(ImpactState.flashStarGlow);
        uFlashStarRotation.set(ImpactState.flashStarRotation);
        uFlashStarColor.set(ImpactState.fsR, ImpactState.fsG, ImpactState.fsB);

        uInvert.set(ImpactState.invert);
        uFlash.set(ImpactState.flash);
        uGrayscale.set(ImpactState.grayscale);
        uThreshold.set(ImpactState.threshold);
        uThresholdLevel.set(ImpactState.thresholdLevel);
        uThresholdSoft.set(ImpactState.thresholdSoft);
        uChroma.set(ImpactState.chroma);
        uFlashColor.set(ImpactState.flashR, ImpactState.flashG, ImpactState.flashB);
        uDarkColor.set(ImpactState.darkR, ImpactState.darkG, ImpactState.darkB);
        uLightColor.set(ImpactState.lightR, ImpactState.lightG, ImpactState.lightB);
        uFocus.set(ImpactState.focusX, ImpactState.focusY);

        uZoomBlur.set(ImpactState.zoomBlur);
        uBlurMode.set(ImpactState.blurMode);
        uZoomLines.set(ImpactState.zoomLines);
        uLinesCount.set(ImpactState.linesCount);
        uLinesThickness.set(ImpactState.linesThickness);
        uLinesInner.set(ImpactState.linesInner);
        uLinesMode.set(ImpactState.linesMode);
        uLinesSeed.set(ImpactState.linesSeed);
        uLinesColor.set(ImpactState.linesR, ImpactState.linesG, ImpactState.linesB);
        uShapes.set(ImpactState.shapes);
        uShapesCount.set(ImpactState.shapesCount);
        uShapesSize.set(ImpactState.shapesSize);
        uShapesSpread.set(ImpactState.shapesSpread);
        uCenterStar.set(ImpactState.centerStar);
        uCenterCircle.set(ImpactState.centerCircle);
        uShapesColor.set(ImpactState.shapesR, ImpactState.shapesG, ImpactState.shapesB);
        uAspect.set((float) w / (float) h);

        if (uBlurSamples != null)
        {
            uBlurSamples.set(VfxQuality.getImpactBlurSamples());
        }

        if (uShapesMax != null)
        {
            uShapesMax.set(VfxQuality.getImpactShapesMax());
        }
    }


    private static Framebuffer ensureScratch()
    {
        if (scratch == null)
        {
            scratch = new Framebuffer();

            Texture texture = new Texture();
            texture.setSize(2, 2);
            texture.setFilter(GL11.GL_NEAREST);
            texture.setWrap(GL13.GL_CLAMP_TO_EDGE);

            scratch.attach(texture, GL30.GL_COLOR_ATTACHMENT0);
            scratch.unbind();
        }

        return scratch;
    }
}
