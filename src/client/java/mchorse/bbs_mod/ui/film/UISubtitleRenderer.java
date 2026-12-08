package mchorse.bbs_mod.ui.film;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.ImageClip;
import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.Subtitle;
import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.camera.clips.misc.SubtitleEffectMath;
import mchorse.bbs_mod.camera.clips.misc.SubtitleMotionType;
import mchorse.bbs_mod.camera.clips.misc.SubtitleStyleType;
import mchorse.bbs_mod.camera.clips.misc.SubtitleTrackMode;
import mchorse.bbs_mod.camera.clips.misc.TrackerFrame;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.lezylight.render.RenderPassHelper;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public class UISubtitleRenderer
{
    private static final Matrix4f WORLD_VIEW = new Matrix4f();
    private static final Matrix4f WORLD_PROJ = new Matrix4f();
    private static final Vector3d WORLD_CAMERA = new Vector3d();
    private static boolean hasWorldCamera;
    private static boolean hasCapturedDepth;
    private static boolean depthNeededLastRender;
    private static SimpleFramebuffer sceneDepthCopy;


    /**
     * Captures the 3D world camera matrices and (when needed) scene depth buffer at
     * {@code WorldRenderEvents.LAST}, while the active world/Iris depth buffer is still intact.
     */
    public static void captureWorldCamera(Matrix4f viewMatrix, Matrix4f projMatrix, Vec3d cameraPos)
    {
        if (McpVisionRenderer.isRendering() || viewMatrix == null || projMatrix == null || cameraPos == null)
        {
            return;
        }

        WORLD_VIEW.set(viewMatrix);
        WORLD_PROJ.set(projMatrix);
        WORLD_CAMERA.set(cameraPos.x, cameraPos.y, cameraPos.z);
        hasWorldCamera = true;
        hasCapturedDepth = false;

        if (shouldCaptureSceneDepth())
        {
            net.minecraft.client.gl.Framebuffer main = MinecraftClient.getInstance().getFramebuffer();

            if (main != null && main.textureWidth > 0 && main.textureHeight > 0)
            {
                copySceneDepthFromActivePass(main);
                hasCapturedDepth = sceneDepthCopy != null && sceneDepthCopy.getDepthAttachment() > 0;
            }
        }
    }


    private static boolean shouldCaptureSceneDepth()
    {
        if (depthNeededLastRender)
        {
            return true;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof PlayCameraController controller)
        {
            if (contextNeedsDepth(controller.getContext()))
            {
                return true;
            }
        }

        UIBaseMenu currentMenu = UIScreen.getCurrentMenu();

        if (currentMenu instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIFilmPanel panel)
        {
            return contextNeedsDepth(panel.getRunner().getContext());
        }

        return false;
    }


    private static boolean contextNeedsDepth(ClipContext context)
    {
        if (context == null)
        {
            return false;
        }

        if (anyNeedsDepth(SubtitleClip.getSubtitles(context)))
        {
            return true;
        }

        for (ImageOverlay image : ImageClip.getImages(context))
        {
            if (image.behindObject)
            {
                return true;
            }
        }

        return false;
    }


    public static boolean hasWorldCamera()
    {
        return hasWorldCamera;
    }


    public static float getProjM22()
    {
        return WORLD_PROJ.m22();
    }


    public static float getProjM32()
    {
        return WORLD_PROJ.m32();
    }


    /**
     * Returns the scene depth texture captured in {@code WorldRenderEvents.LAST} (or copies it on demand).
     */
    public static int getSceneDepthTexture(net.minecraft.client.gl.Framebuffer mainFb)
    {
        depthNeededLastRender = true;

        if (!hasWorldCamera)
        {
            return -1;
        }

        if (hasCapturedDepth && sceneDepthCopy != null)
        {
            return sceneDepthCopy.getDepthAttachment();
        }

        return copySceneDepth(mainFb);
    }


    private static void copySceneDepthFromActivePass(net.minecraft.client.gl.Framebuffer mainFb)
    {
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[] prevViewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);

        int source = BBSRendering.isIrisShadersEnabled() && prevDraw != 0 ? prevDraw : mainFb.fbo;

        sceneDepthCopy = RenderPassHelper.ensureFramebuffer(sceneDepthCopy, mainFb.textureWidth, mainFb.textureHeight);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, sceneDepthCopy.fbo);
        GL30.glBlitFramebuffer(
            0, 0, mainFb.textureWidth, mainFb.textureHeight,
            0, 0, sceneDepthCopy.textureWidth, sceneDepthCopy.textureHeight,
            GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST
        );
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
        RenderSystem.viewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
    }


    private static Framebuffer getTextFramebuffer()
    {
        return BBSModClient.getFramebuffers().getFramebuffer(Link.bbs("camera_subtitles"), (f) ->
        {
            Texture texture = BBSModClient.getTextures().createTexture(Link.bbs("test"));

            texture.setFilter(GL11.GL_NEAREST);
            texture.setWrap(GL13.GL_CLAMP_TO_EDGE);

            f.deleteTextures();
            f.attach(texture, GL30.GL_COLOR_ATTACHMENT0);

            f.unbind();
        });
    }


    private static int copySceneDepth(net.minecraft.client.gl.Framebuffer mainFb)
    {
        if (mainFb == null || mainFb.textureWidth <= 0 || mainFb.textureHeight <= 0)
        {
            return -1;
        }

        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[] prevViewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);

        sceneDepthCopy = RenderPassHelper.ensureFramebuffer(sceneDepthCopy, mainFb.textureWidth, mainFb.textureHeight);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mainFb.fbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, sceneDepthCopy.fbo);
        GL30.glBlitFramebuffer(
            0, 0, mainFb.textureWidth, mainFb.textureHeight,
            0, 0, sceneDepthCopy.textureWidth, sceneDepthCopy.textureHeight,
            GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST
        );
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
        RenderSystem.viewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);

        return sceneDepthCopy.getDepthAttachment();
    }


    private static boolean anyNeedsDepth(List<Subtitle> subtitles)
    {
        for (Subtitle subtitle : subtitles)
        {
            if (subtitle.behindObject)
            {
                return true;
            }
        }

        return false;
    }


    public static void renderSubtitles(MatrixStack stack, Batcher2D batcher, List<Subtitle> subtitles)
    {
        if (subtitles.isEmpty())
        {
            return;
        }

        ShaderProgram program = BBSShaders.getSubtitlesProgram();
        Supplier<ShaderProgram> supplier = () -> program;

        net.minecraft.client.gl.Framebuffer fb = MinecraftClient.getInstance().getFramebuffer();
        float width = UIImageRenderer.getUnitWidth();
        float height = Placement.HEIGHT;
        int depthTexId = -1;

        boolean needsDepth = anyNeedsDepth(subtitles);

        depthNeededLastRender = needsDepth;

        if (hasWorldCamera && needsDepth)
        {
            if (hasCapturedDepth && sceneDepthCopy != null)
            {
                depthTexId = sceneDepthCopy.getDepthAttachment();
            }
            else
            {
                depthTexId = copySceneDepth(fb);
            }
        }

        Matrix4f cache = new Matrix4f(RenderSystem.getProjectionMatrix());
        Framebuffer framebuffer = getTextFramebuffer();
        Texture texture = framebuffer.getMainTexture();
        Matrix4f ortho = new Matrix4f().ortho(0, width, height, 0, -100, 100);

        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.disableCull();

        for (Subtitle subtitle : subtitles)
        {
            renderSingleSubtitle(stack, batcher, program, supplier, fb, framebuffer, texture, ortho, width, height, depthTexId, subtitle);
        }

        RenderSystem.setProjectionMatrix(cache, VertexSorter.BY_Z);
        RenderSystem.enableCull();
    }


    private static void renderSingleSubtitle(
        MatrixStack stack,
        Batcher2D batcher,
        ShaderProgram program,
        Supplier<ShaderProgram> supplier,
        net.minecraft.client.gl.Framebuffer mainFb,
        Framebuffer framebuffer,
        Texture texture,
        Matrix4f ortho,
        float width,
        float height,
        int depthTexId,
        Subtitle subtitle
    )
    {
        SubtitleEffectMath.TransitionState trans = SubtitleEffectMath.evaluateTransitions(
            subtitle.transitionIn,
            subtitle.transitionInDuration,
            subtitle.transitionOut,
            subtitle.transitionOutDuration,
            subtitle.transitionDistance,
            subtitle.relativeTick,
            subtitle.clipDuration
        );

        float alpha = Colors.getA(subtitle.color) * trans.alpha;

        if (alpha <= 0F)
        {
            return;
        }

        Placement placement = subtitle.placement;
        float x = width * placement.windowX + placement.offsetX;
        float y = height * placement.windowY + placement.offsetY;
        float distanceScale = 1F;
        float trackedDepth = -1F;

        if (subtitle.trackEnabled && hasWorldCamera)
        {
            Vector3d worldPos = resolveTrackedWorldPos(subtitle);

            if (worldPos == null)
            {
                return;
            }

            Vector3f projected = new Vector3f();

            if (!SubtitleEffectMath.projectWorldToScreen(worldPos, WORLD_CAMERA, WORLD_VIEW, WORLD_PROJ, width, height, projected))
            {
                return;
            }

            x = projected.x + placement.offsetX;
            y = projected.y + placement.offsetY;
            trackedDepth = projected.z;

            if (subtitle.trackScaleByDistance && trackedDepth > 0.05F)
            {
                distanceScale = Math.max(0.1F, Math.min(8F, subtitle.trackReferenceDistance / trackedDepth));
            }
        }

        String rawLabel = StringUtils.processColoredText(subtitle.label);
        String label = trans.typewriter < 1F ? SubtitleEffectMath.applyTypewriter(rawLabel, trans.typewriter) : rawLabel;

        if (label.isEmpty() && subtitle.image == null)
        {
            return;
        }

        FontRenderer font = BBSModClient.getFonts().get(subtitle.font, subtitle.fontSize, placement.scaleX);

        if (font == null)
        {
            font = Batcher2D.getDefaultTextRenderer();
        }

        int lineHeight = subtitle.lineHeight > 0 ? subtitle.lineHeight : font.getLineHeight();
        float scaleX = placement.scaleX;
        float scaleY = placement.scaleY;
        List<String> strings = subtitle.maxWidth <= 10 ? Arrays.asList(label) : font.wrap(label, subtitle.maxWidth);
        int w = 0;

        for (String string : strings)
        {
            w = Math.max(w, font.getWidth(string.trim()));
        }

        int h = (strings.size() - 1) * lineHeight + font.getHeight();
        Texture imgTex = resolveImageTexture(subtitle);
        float gap = 6F;
        float imgH = imgTex != null ? Math.max(0F, lineHeight * subtitle.imageScale) : 0F;
        float imgW = (imgTex != null && imgTex.height > 0 && imgH > 0F) ? imgTex.width * (imgH / imgTex.height) : 0F;

        float contentW = w + (imgTex != null && imgH > 0F ? (gap + imgW) : 0F);
        float contentH = Math.max(h, imgH);
        float totalBlur = Math.max(subtitle.blurAmount, trans.blur);
        float pad = computePadding(subtitle, totalBlur, scaleX);

        int fw = Math.max(1, (int) ((contentW + pad * 2F) * scaleX));
        int fh = Math.max(1, (int) ((contentH + pad * 2F) * scaleY));

        RenderSystem.setProjectionMatrix(new Matrix4f().ortho(0, contentW + pad * 2F, 0, contentH + pad * 2F, -100, 100), VertexSorter.BY_Z);

        framebuffer.resize(fw, fh);
        framebuffer.applyClear();

        renderContentToFramebuffer(batcher, font, subtitle, strings, w, h, lineHeight, imgTex, imgW, imgH, gap, contentW, contentH, pad, alpha);

        mainFb.beginWrite(true);

        float drawX = x + trans.offsetX;
        float drawY = y + trans.offsetY;

        subtitle.box.set(drawX - fw * placement.anchorX, drawY - fh * placement.anchorY, fw, fh, width);

        RenderSystem.setProjectionMatrix(ortho, VertexSorter.BY_Z);

        Transform transform = new Transform();

        transform.lerp(subtitle.transform, 1F - subtitle.factor);

        stack.push();
        stack.translate(drawX, drawY, 0F);
        stack.scale(trans.scaleX * distanceScale, trans.scaleY * distanceScale, 1F);
        MatrixStackUtils.applyTransform(stack, transform);

        batcher.flush();
        configureShaderUniforms(program, mainFb, texture, subtitle, totalBlur, trackedDepth, depthTexId);

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA);

        GL33.glBindSampler(1, 0);
        batcher.texturedBox(supplier, texture.id, Colors.setA(Colors.WHITE, alpha), -fw * placement.anchorX, -fh * placement.anchorY, texture.width, texture.height, 0, 0, texture.width, texture.height, texture.width, texture.height);

        stack.pop();
    }


    private static void renderContentToFramebuffer(
        Batcher2D batcher,
        FontRenderer font,
        Subtitle subtitle,
        List<String> strings,
        int textAreaW,
        int h,
        int lineHeight,
        Texture imgTex,
        float imgW,
        float imgH,
        float gap,
        float contentW,
        float contentH,
        float pad,
        float alpha
    )
    {
        float baseX = pad;
        float baseY = pad;
        float textLeft = baseX + ((imgTex != null && imgH > 0F && !subtitle.imageRight) ? (imgW + gap) : 0F);
        float yy = baseY + (contentH - h) / 2F;

        if (Colors.getA(subtitle.backgroundColor) > 0F)
        {
            float o = subtitle.backgroundOffset;
            float bgX1 = baseX - o;
            float bgY1 = yy - o;
            float bgX2 = baseX + contentW + o - 1F;
            float bgY2 = yy + h + o;

            batcher.box(bgX1, bgY1, bgX2, bgY2, Colors.mulA(subtitle.backgroundColor, alpha));
        }

        if (imgTex != null && imgH > 0F)
        {
            float imgX = subtitle.imageRight ? baseX + contentW - imgW : baseX;
            float imgY = baseY + (contentH - imgH) / 2F;

            batcher.texturedBox(imgTex, Colors.setA(Colors.WHITE, 1F), imgX, imgY, imgW, imgH, 0, 0, imgTex.width, imgTex.height, imgTex.width, imgTex.height);
        }

        FontRenderer previousFont = batcher.setFont(font);
        int textColor = Colors.setA(subtitle.color, 1F);
        float timeSeconds = subtitle.timeTicks / 20F;
        int charIndex = 0;

        try
        {
            for (String line : strings)
            {
                String trimmed = line.trim();
                float xx = textLeft + (textAreaW - font.getWidth(trimmed)) / 2F;

                if (subtitle.motionType == SubtitleMotionType.NONE || subtitle.motionAmplitude == 0F)
                {
                    batcher.text(trimmed, (int) xx, (int) yy, textColor, subtitle.textShadow);
                }
                else
                {
                    charIndex = drawLineWithMotion(batcher, font, subtitle, trimmed, xx, yy, textColor, timeSeconds, charIndex);
                }

                yy += lineHeight;
            }
        }
        finally
        {
            batcher.setFont(previousFont);
        }
    }


    private static int drawLineWithMotion(
        Batcher2D batcher,
        FontRenderer font,
        Subtitle subtitle,
        String line,
        float startX,
        float baseY,
        int textColor,
        float timeSeconds,
        int startIndex
    )
    {
        Vector2f offset = new Vector2f();
        StringBuilder activeCodes = new StringBuilder();
        float cursorX = startX;
        int charIndex = startIndex;

        for (int i = 0; i < line.length(); i++)
        {
            char c = line.charAt(i);

            if (c == '\u00A7' && i + 1 < line.length())
            {
                char code = Character.toLowerCase(line.charAt(i + 1));

                if (code == 'r')
                {
                    activeCodes.setLength(0);
                }
                else
                {
                    activeCodes.append('\u00A7').append(code);
                }

                i++;
                continue;
            }

            String glyph = activeCodes.length() > 0 ? activeCodes.toString() + c : String.valueOf(c);

            SubtitleEffectMath.evaluateCharMotion(
                subtitle.motionType,
                charIndex,
                timeSeconds,
                subtitle.motionAmplitude,
                subtitle.motionSpeed,
                subtitle.motionFrequency,
                offset
            );

            batcher.text(glyph, Math.round(cursorX + offset.x), Math.round(baseY + offset.y), textColor, subtitle.textShadow);
            cursorX += font.getWidth(glyph);
            charIndex++;
        }

        return charIndex;
    }


    private static void configureShaderUniforms(
        ShaderProgram program,
        net.minecraft.client.gl.Framebuffer mainFb,
        Texture texture,
        Subtitle subtitle,
        float totalBlur,
        float trackedDepth,
        int depthTexId
    )
    {
        GlUniform blur = program.getUniform("Blur");
        GlUniform textureSize = program.getUniform("TextureSize");
        GlUniform styleParams = program.getUniform("StyleParams");
        GlUniform styleColor = program.getUniform("StyleColor");
        GlUniform screenSize = program.getUniform("ScreenSize");
        GlUniform projParams = program.getUniform("ProjParams");
        GlUniform occlusion = program.getUniform("Occlusion");

        if (blur != null)
        {
            blur.set(subtitle.shadow, subtitle.shadowOpaque ? 1F : 0F);
        }

        if (textureSize != null)
        {
            textureSize.set((float) texture.width, (float) texture.height);
        }

        if (styleParams != null)
        {
            styleParams.set(
                (float) subtitle.styleType.ordinal(),
                subtitle.styleIntensity,
                subtitle.styleSpeed,
                subtitle.timeTicks / 20F
            );
        }

        if (styleColor != null)
        {
            styleColor.set(
                Colors.getR(subtitle.styleColor),
                Colors.getG(subtitle.styleColor),
                Colors.getB(subtitle.styleColor),
                totalBlur
            );
        }

        if (screenSize != null)
        {
            screenSize.set((float) Math.max(1, mainFb.textureWidth), (float) Math.max(1, mainFb.textureHeight));
        }

        if (projParams != null)
        {
            projParams.set(WORLD_PROJ.m22(), WORLD_PROJ.m32());
        }

        boolean useOcclusion = subtitle.behindObject && hasWorldCamera && depthTexId > 0;
        float targetDepth = subtitle.behindDepth;

        if (subtitle.behindUseTrackDepth && trackedDepth > 0F)
        {
            targetDepth = Math.max(0.05F, trackedDepth + subtitle.behindDepthBias);
        }

        if (occlusion != null)
        {
            occlusion.set(useOcclusion ? 1F : 0F, targetDepth, subtitle.behindSoftness, 0F);
        }

        int sampler1Tex = useOcclusion ? depthTexId : texture.id;

        program.addSampler("Sampler1", sampler1Tex);
        RenderSystem.setShaderTexture(1, sampler1Tex);
    }


    private static float computePadding(Subtitle subtitle, float totalBlur, float scaleX)
    {
        float pad = 5F;

        if (subtitle.motionType != SubtitleMotionType.NONE)
        {
            pad += Math.abs(subtitle.motionAmplitude) + 2F;
        }

        float invScale = 1F / Math.max(1F, scaleX);

        if (totalBlur > 0.01F)
        {
            pad += totalBlur * invScale + 2F;
        }

        if (subtitle.styleType == SubtitleStyleType.NEON)
        {
            pad += (6F + 8F * subtitle.styleIntensity) * invScale + 3F;
        }
        else if (subtitle.styleType == SubtitleStyleType.GLITCH || subtitle.styleType == SubtitleStyleType.DISTORTION)
        {
            pad += (6F * subtitle.styleIntensity) * invScale + 3F;
        }

        return pad;
    }


    private static Texture resolveImageTexture(Subtitle subtitle)
    {
        if (subtitle.image == null || !BBSModClient.getTextures().has(subtitle.image))
        {
            return null;
        }

        Texture imgTex = BBSModClient.getTextures().getTexture(subtitle.image);

        return imgTex == BBSModClient.getTextures().getError() ? null : imgTex;
    }


    /**
     * Resolves a tracked 3D actor/bone or world point and projects it into virtual overlay coordinates
     * {@code (x, y, viewDepth)}. Returns {@code false} if no camera snapshot is available, the target
     * cannot be resolved, or the point lies behind the camera.
     */
    public static boolean projectTrackedTarget(
        SubtitleTrackMode mode,
        String target,
        String group,
        Point offset,
        float subTick,
        Map<String, IEntity> entities,
        float unitWidth,
        float unitHeight,
        Vector3f outScreenAndDepth
    )
    {
        if (!hasWorldCamera)
        {
            return false;
        }

        Vector3d worldPos = resolveWorldPoint(mode, target, group, offset, subTick, entities);

        if (worldPos == null)
        {
            return false;
        }

        return SubtitleEffectMath.projectWorldToScreen(worldPos, WORLD_CAMERA, WORLD_VIEW, WORLD_PROJ, unitWidth, unitHeight, outScreenAndDepth);
    }


    private static Vector3d resolveTrackedWorldPos(Subtitle subtitle)
    {
        return resolveWorldPoint(subtitle.trackMode, subtitle.trackTarget, subtitle.trackGroup, subtitle.trackOffset, subtitle.subTick, subtitle.entities);
    }


    private static Vector3d resolveWorldPoint(
        SubtitleTrackMode mode,
        String target,
        String group,
        Point offset,
        float subTick,
        Map<String, IEntity> entities
    )
    {
        if (mode == SubtitleTrackMode.WORLD_POINT)
        {
            return new Vector3d(offset.x, offset.y, offset.z);
        }

        if (entities == null || target == null || target.isEmpty())
        {
            return null;
        }

        IEntity entity = entities.get(target);

        if (entity == null)
        {
            return null;
        }

        if (group != null && !group.isEmpty())
        {
            TrackerFrame frame = TrackerFrame.resolve(
                entities,
                entity,
                group,
                WORLD_CAMERA.x,
                WORLD_CAMERA.y,
                WORLD_CAMERA.z,
                subTick
            );

            if (frame != null)
            {
                return frame.position(offset);
            }
        }

        double ex = Lerps.lerp(entity.getPrevX(), entity.getX(), subTick);
        double ey = Lerps.lerp(entity.getPrevY(), entity.getY(), subTick);
        double ez = Lerps.lerp(entity.getPrevZ(), entity.getZ(), subTick);

        return new Vector3d(ex + offset.x, ey + offset.y, ez + offset.z);
    }
}
