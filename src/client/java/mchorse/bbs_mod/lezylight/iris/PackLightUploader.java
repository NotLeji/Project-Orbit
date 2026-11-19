package mchorse.bbs_mod.lezylight.iris;

import mchorse.bbs_mod.lezylight.LezyLightAPI;
import mchorse.bbs_mod.lezylight.Light;
import mchorse.bbs_mod.lezylight.render.CategoryMask;
import mchorse.bbs_mod.lezylight.render.CharacterMask;
import mchorse.bbs_mod.lezylight.render.LightCompositor;
import mchorse.bbs_mod.lezylight.shadow.ShadowAtlas;
import mchorse.bbs_mod.lezylight.shadow.ShadowMapper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Uploads camera-relative frame light state and mask flags to SSBOs for patched Iris shaderpacks.
 */
public final class PackLightUploader
{
    public static final int BINDING = 5;
    public static final int MAX_LIGHTS = 64;

    private static final int VEC4_PER_LIGHT = 38;
    private static final int HEADER_VEC4 = 4;

    private static int buffer = -1;
    private static FloatBuffer scratch;
    private static Boolean supported;


    /**
     * Returns whether OpenGL 4.3 or {@code GL_ARB_shader_storage_buffer_object} is available.
     */
    public static boolean isSupported()
    {
        if (supported == null)
        {
            try
            {
                supported = GL.getCapabilities().GL_ARB_shader_storage_buffer_object
                    || GL.getCapabilities().OpenGL43;
            }
            catch (Throwable ignored)
            {
                supported = false;
            }
        }

        return supported;
    }


    /**
     * Uploads {@code lights} into SSBO binding 5 and the cluster culling grid into binding 8.
     */
    public static void upload(List<Light> lights, Vec3d camera, Matrix4f view, Matrix4f projection)
    {
        if (!isSupported())
        {
            return;
        }

        if (buffer == -1)
        {
            buffer = GL15.glGenBuffers();
            scratch = BufferUtils.createFloatBuffer(HEADER_VEC4 * 4 + MAX_LIGHTS * VEC4_PER_LIGHT * 4);
        }

        int count = LezyLightAPI.isEnabled() ? Math.min(lights.size(), MAX_LIGHTS) : 0;

        if (count > 0 && lights.size() > MAX_LIGHTS)
        {
            List<Light> sorted = new ArrayList<>(lights);

            sorted.sort((a, b) -> Float.compare(
                b.importance(camera.x, camera.y, camera.z),
                a.importance(camera.x, camera.y, camera.z)));
            lights = sorted;
        }

        Framebuffer fb = MinecraftClient.getInstance().getFramebuffer();
        boolean hasChar = CharacterMask.hasCharacters() && CharacterMask.getDepthTexture() > 0;
        boolean hasGroup = CategoryMask.hasCategories() && CategoryMask.getColorTexture() > 0;
        boolean hasOutline = false;

        for (int i = 0; i < count; i++)
        {
            Light light = lights.get(i);

            if (light.outline > 0.001F || light.outlineInner > 0.001F)
            {
                hasOutline = true;

                break;
            }
        }

        scratch.clear();
        scratch.put(count).put((float) fb.textureWidth).put((float) fb.textureHeight).put(LightCompositor.PROBE);
        scratch.put(ShadowAtlas.TILES_ACROSS).put(ShadowAtlas.TILE_SIZE)
            .put(LezyLightAPI.shadowFilterStep()).put((hasChar ? 1F : 0F) + (hasOutline ? 2F : 0F));
        scratch.put(view != null ? -view.m02() : 0F)
            .put(view != null ? -view.m12() : 0F)
            .put(view != null ? -view.m22() : -1F)
            .put(projection != null ? projection.m22() : -1F);
        scratch.put(projection != null ? projection.m32() : -0.1F).put(0F).put(0F).put(0F);

        ClusterGridUploader.begin();

        for (int i = 0; i < count; i++)
        {
            Light light = lights.get(i);

            ClusterGridUploader.record((float) (light.x - camera.x), (float) (light.y - camera.y),
                (float) (light.z - camera.z), light.range, i);
            writeLight(light, camera);
        }

        scratch.flip();

        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, buffer);
        GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, scratch, GL15.GL_STREAM_DRAW);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, BINDING, buffer);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);

        ClusterGridUploader.upload(view, projection, hasGroup);
    }


    private static void writeLight(Light light, Vec3d camera)
    {
        scratch.put((float) (light.x - camera.x))
            .put((float) (light.y - camera.y))
            .put((float) (light.z - camera.z))
            .put(typeIndex(light));

        scratch.put(light.r).put(light.g).put(light.b).put(light.intensity);
        scratch.put(light.dirX).put(light.dirY).put(light.dirZ).put(light.range);
        scratch.put(light.upX).put(light.upY).put(light.upZ).put(light.effectiveSourceRadius());

        if (light.type == Light.Type.SPOT)
        {
            scratch.put(light.cosOuter).put(light.cosInner).put(light.coneScaleX).put(light.coneScaleY);
        }
        else
        {
            scratch.put(light.cosOuter).put(light.cosInner).put(light.width).put(light.height);
        }

        if (light.type == Light.Type.AMBIENT)
        {
            scratch.put(light.groundR).put(light.groundG).put(light.groundB).put(light.edgeFalloff);
        }
        else
        {
            scratch.put(light.barnTop).put(light.barnBottom).put(light.barnLeft).put(light.barnRight);
        }

        float shape = light.type == Light.Type.AMBIENT
            ? (light.hemisphere ? 2F : (light.boxVolume ? 1F : 0F))
            : light.areaShape.ordinal() + (light.twoSided ? 10F : 0F);

        scratch.put(light.spread).put(shape).put(light.barnSoftness).put(light.thickness);

        float affect = (light.affectBlocks ? 1F : 0F) + (light.affectEntities ? 2F : 0F);

        scratch.put(light.shadowTile).put(ShadowMapper.usesCube(light) ? 1F : 0F).put(light.shadowSoft).put(affect);

        if (light.type == Light.Type.SPOT && light.shadowTile >= 0)
        {
            writeTranslatedMatrix(light.shadowMatrix, camera);
        }
        else
        {
            writeZeroMatrix();
        }

        float waterDist = System.getProperty("lezylight.water.off") != null ? -3F : light.waterDist;

        scratch.put(light.dispersion).put(light.dispersionScale).put(Light.dispersionPhase()).put(waterDist);
        scratch.put(light.translucency).put(light.iesProfile).put((float) (light.waterY - camera.y)).put(light.rim);
        scratch.put(light.cel ? 1F : 0F).put(light.celSoftness).put(light.celShadowShift).put(light.celShadowLevel);
        scratch.put(light.outline).put(light.occlusion).put(light.outlineWidth).put(light.outlineBlur);

        for (int slot = 0; slot < Light.ACTOR_SLOTS; slot++)
        {
            scratch.put((float) light.actorTile[slot]).put(light.actorNear[slot])
                .put(light.actorFar[slot]).put(light.actorTan[slot]);

            if (light.actorTile[slot] >= 0)
            {
                writeTranslatedMatrix(light.actorMatrix[slot], camera);
            }
            else
            {
                writeZeroMatrix();
            }
        }

        scratch.put(light.rimWidth).put((float) light.falloffMode)
            .put(CategoryMask.groupBits(light)).put(light.specRim);
        scratch.put(light.outlineInner).put((float) light.outlineTarget)
            .put((float) light.outlineBlend).put(0F);
    }


    private static void writeTranslatedMatrix(Matrix4f source, Vec3d camera)
    {
        Matrix4f m = new Matrix4f(source).translate((float) camera.x, (float) camera.y, (float) camera.z);
        Vector4f column = new Vector4f();

        for (int c = 0; c < 4; c++)
        {
            m.getColumn(c, column);
            scratch.put(column.x).put(column.y).put(column.z).put(column.w);
        }
    }


    private static void writeZeroMatrix()
    {
        for (int c = 0; c < 16; c++)
        {
            scratch.put(0F);
        }
    }


    private static float typeIndex(Light light)
    {
        switch (light.type)
        {
            case SPOT:
                return 1F;
            case AREA:
                return 2F;
            case AMBIENT:
                return 3F;
            case POINT:
            default:
                return 0F;
        }
    }


    private PackLightUploader()
    {}
}
