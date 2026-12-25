package mchorse.bbs_mod.pov.overlay;

import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.pov.actions.ScreenEffectPovActionClip;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.ModelLoader;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Quaternionf;

import java.util.List;

/**
 * Renders 3D world fire flames on a replay actor when a {@code fire} {@link ScreenEffectPovActionClip}
 * is active for that replay.
 */
public class PovEntityFireRenderer
{
    /**
     * Returns whether {@code replay} has an active enabled {@code fire} screen effect clip at {@code exactTick}.
     */
    public static boolean isReplayOnFire(Character replay, float exactTick)
    {
        if (replay == null)
        {
            return false;
        }

        List<Clip> clips = replay.povActions.getClips((int) Math.floor(exactTick));

        for (Clip clip : clips)
        {
            if (clip.enabled.get()
                && clip instanceof ScreenEffectPovActionClip effect
                && ScreenEffectPovActionClip.EFFECT_FIRE.equals(effect.effectType.get()))
            {
                if (effect.resolveIntensity(exactTick - effect.tick.get()) > 0.01F)
                {
                    return true;
                }
            }
        }

        return false;
    }


    /**
     * Renders vanilla entity fire sprites around an actor's bounding box in {@code matrices}.
     */
    public static void renderActorFire(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Camera camera, float entityWidth, float entityHeight)
    {
        if (matrices == null || vertexConsumers == null || camera == null)
        {
            return;
        }

        Sprite fire0 = ModelLoader.FIRE_0.getSprite();
        Sprite fire1 = ModelLoader.FIRE_1.getSprite();
        float scale = Math.max(0.4F, entityWidth * 1.4F);
        float height = Math.max(0.5F, entityHeight / scale);
        float offsetZ = 0F;
        int slice = 0;

        matrices.push();
        matrices.scale(scale, scale, scale);

        Quaternionf rotation = new Quaternionf(camera.getRotation());

        rotation.x = 0F;
        rotation.z = 0F;
        matrices.multiply(rotation);
        matrices.translate(0F, 0F, 0.3F - (int) height * 0.02F);

        VertexConsumer consumer = vertexConsumers.getBuffer(TexturedRenderLayers.getEntityCutout());
        MatrixStack.Entry entry = matrices.peek();
        float y = 0F;

        while (height > 0F)
        {
            Sprite sprite = slice % 2 == 0 ? fire0 : fire1;
            float minU = sprite.getMinU();
            float minV = sprite.getMinV();
            float maxU = sprite.getMaxU();
            float maxV = sprite.getMaxV();

            if (slice / 2 % 2 == 0)
            {
                float tmp = maxU;
                maxU = minU;
                minU = tmp;
            }

            drawFireVertex(entry, consumer, 0.5F, y, offsetZ, maxU, maxV);
            drawFireVertex(entry, consumer, -0.5F, y, offsetZ, minU, maxV);
            drawFireVertex(entry, consumer, -0.5F, y + 1.4F, offsetZ, minU, minV);
            drawFireVertex(entry, consumer, 0.5F, y + 1.4F, offsetZ, maxU, minV);

            height -= 0.45F;
            y += 0.45F;
            offsetZ -= 0.03F;
            slice++;
        }

        matrices.pop();
    }


    private static void drawFireVertex(MatrixStack.Entry entry, VertexConsumer consumer, float x, float y, float z, float u, float v)
    {
        consumer.vertex(entry, x, y, z)
            .color(255, 255, 255, 255)
            .texture(u, v)
            .overlay(0, 10)
            .light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
            .normal(entry, 0F, 1F, 0F);
    }
}
