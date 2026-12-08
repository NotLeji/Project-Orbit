package mchorse.bbs_mod.ui.film;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.VideoOverlay;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.video.VideoPlayer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL33;

import java.util.List;
import java.util.function.Supplier;

public class UIImageRenderer
{
    /**
     * The virtual frame's width in units: always {@link Placement#HEIGHT} tall,
     * as wide as the frame's aspect ratio makes it.
     */
    public static float getUnitWidth()
    {
        net.minecraft.client.gl.Framebuffer fb = MinecraftClient.getInstance().getFramebuffer();

        return fb.textureWidth * Placement.HEIGHT / fb.textureHeight;
    }

    public static void renderImages(MatrixStack stack, Batcher2D batcher, List<ImageOverlay> images)
    {
        if (images.isEmpty())
        {
            return;
        }

        float width = getUnitWidth();
        float height = Placement.HEIGHT;
        net.minecraft.client.gl.Framebuffer mainFb = MinecraftClient.getInstance().getFramebuffer();
        ShaderProgram occlusionProgram = BBSShaders.getSubtitlesProgram();
        Supplier<ShaderProgram> occlusionSupplier = () -> occlusionProgram;
        int depthTexId = -1;

        for (ImageOverlay image : images)
        {
            if (image.behindObject)
            {
                depthTexId = UISubtitleRenderer.getSceneDepthTexture(mainFb);
                break;
            }
        }

        Matrix4f cache = new Matrix4f(RenderSystem.getProjectionMatrix());

        RenderSystem.setProjectionMatrix(new Matrix4f().ortho(0, width, height, 0, -100, 100), VertexSorter.BY_Z);
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        for (ImageOverlay image : images)
        {
            float alpha = Colors.getA(image.color);

            if (alpha <= 0)
            {
                continue;
            }

            Texture texture;

            if (image instanceof VideoOverlay video)
            {
                /* The overlay is the clip's own object, so it IS the decoder's owner:
                 * two clips playing the same file sit on different timestamps and
                 * cannot share one. */
                VideoPlayer player = video.video == null ? null : BBSModClient.getVideos().getPlayer(video, video.video);

                texture = player == null ? null : player.getFrame(video.seconds);

                if (texture == null)
                {
                    continue;
                }
            }
            else
            {
                if (image.texture == null || !BBSModClient.getTextures().has(image.texture))
                {
                    continue;
                }

                texture = BBSModClient.getTextures().getTexture(image.texture);

                if (texture == BBSModClient.getTextures().getError())
                {
                    continue;
                }
            }

            texture.bind();
            texture.setFilter(image.smooth ? GL11.GL_LINEAR : GL11.GL_NEAREST);
            texture.setWrap(GL13.GL_CLAMP_TO_EDGE);

            Placement placement = image.placement;
            float w;
            float h;
            float x;
            float y;
            float anchorX;
            float anchorY;
            float distanceScale = 1F;
            float trackedDepth = -1F;

            if (image.fullscreen)
            {
                w = width;
                h = height;
                x = width / 2F;
                y = height / 2F;
                anchorX = 0.5F;
                anchorY = 0.5F;
            }
            else
            {
                w = texture.width * placement.scaleX;
                h = texture.height * placement.scaleY;
                x = width * placement.windowX + placement.offsetX;
                y = height * placement.windowY + placement.offsetY;
                anchorX = placement.anchorX;
                anchorY = placement.anchorY;

                if (image.trackEnabled)
                {
                    Vector3f projected = new Vector3f();

                    if (!UISubtitleRenderer.projectTrackedTarget(
                        image.trackMode,
                        image.trackTarget,
                        image.trackGroup,
                        image.trackOffset,
                        image.subTick,
                        image.entities,
                        width,
                        height,
                        projected
                    ))
                    {
                        continue;
                    }

                    x = projected.x + placement.offsetX;
                    y = projected.y + placement.offsetY;
                    trackedDepth = projected.z;

                    if (image.trackScaleByDistance && projected.z > 0.05F)
                    {
                        distanceScale = Math.max(0.1F, Math.min(8F, image.trackReferenceDistance / projected.z));
                    }
                }
            }

            image.box.set(x - w * distanceScale * anchorX, y - h * distanceScale * anchorY, w * distanceScale, h * distanceScale, width);

            Transform transform = new Transform();

            transform.lerp(image.transform, 1F - image.factor);

            stack.push();
            stack.translate(x, y, 0);
            stack.scale(distanceScale, distanceScale, 1F);
            MatrixStackUtils.applyTransform(stack, transform);

            if (image.behindObject && occlusionProgram != null && depthTexId > 0 && UISubtitleRenderer.hasWorldCamera())
            {
                batcher.flush();
                configureOcclusionUniforms(occlusionProgram, mainFb, texture, image, trackedDepth, depthTexId);
                GL33.glBindSampler(1, 0);
                batcher.texturedBox(occlusionSupplier, texture.id, image.color, -w * anchorX, -h * anchorY, w, h, 0, 0, texture.width, texture.height, texture.width, texture.height);
            }
            else
            {
                batcher.texturedBox(texture, image.color, -w * anchorX, -h * anchorY, w, h, 0, 0, texture.width, texture.height, texture.width, texture.height);
            }

            stack.pop();
        }

        RenderSystem.setProjectionMatrix(cache, VertexSorter.BY_Z);
        RenderSystem.enableCull();
    }


    private static void configureOcclusionUniforms(
        ShaderProgram program,
        net.minecraft.client.gl.Framebuffer mainFb,
        Texture texture,
        ImageOverlay image,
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
            blur.set(0F, 0F);
        }

        if (textureSize != null)
        {
            textureSize.set((float) Math.max(1, texture.width), (float) Math.max(1, texture.height));
        }

        if (styleParams != null)
        {
            styleParams.set(0F, 1F, 1F, 0F);
        }

        if (styleColor != null)
        {
            styleColor.set(0F, 0F, 0F, 0F);
        }

        if (screenSize != null)
        {
            screenSize.set((float) Math.max(1, mainFb.textureWidth), (float) Math.max(1, mainFb.textureHeight));
        }

        if (projParams != null)
        {
            projParams.set(UISubtitleRenderer.getProjM22(), UISubtitleRenderer.getProjM32());
        }

        float targetDepth = image.behindDepth;

        if (image.behindUseTrackDepth && trackedDepth > 0F)
        {
            targetDepth = Math.max(0.05F, trackedDepth + image.behindDepthBias);
        }

        if (occlusion != null)
        {
            occlusion.set(1F, targetDepth, image.behindSoftness, 0F);
        }

        program.addSampler("Sampler1", depthTexId);
        RenderSystem.setShaderTexture(1, depthTexId);
    }
}
