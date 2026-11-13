package mchorse.bbs_mod.vfx.destruction;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.DestructionBlock;
import mchorse.bbs_mod.forms.forms.ExplosionForm;
import mchorse.bbs_mod.vfx.VfxQuality;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Deterministic fire, smoke, dust, spark, bokeh, ground-wave, haze, wind-streak, leaf-shed, and
 * bird-scatter effects for {@link ExplosionForm}.
 */
public final class ExplosionFx
{
    private static final Identifier FLAME_TEX = Identifier.of(BBSMod.MOD_ID, "fx/flame");
    private static final Identifier SMOKE_TEX = Identifier.of(BBSMod.MOD_ID, "fx/smoke");
    private static final Identifier FIREBALL_TEX = Identifier.of(BBSMod.MOD_ID, "fx/fireball");
    private static final Identifier SPARK_TEX = Identifier.of(BBSMod.MOD_ID, "fx/spark");
    private static final Identifier RING_TEX = Identifier.of(BBSMod.MOD_ID, "fx/ring");
    private static final Identifier DEBRIS_TEX = Identifier.of(BBSMod.MOD_ID, "fx/debris");
    private static final Identifier BIRD_TEX = Identifier.of(BBSMod.MOD_ID, "fx/bird");
    private static final Identifier BOKEH_TEX = Identifier.of(BBSMod.MOD_ID, "fx/bokeh");

    private static final int K_FLAME = 0;
    private static final int K_FIREBALL = 1;
    private static final int K_SMOKE = 2;
    private static final int K_RING = 3;
    private static final int K_CHIP = 4;
    private static final int K_BOKEH = 5;
    private static final int K_SPARK = 6;

    private static boolean texturesReady;

    private static final LinkedHashMap<Long, float[]> SITES = new LinkedHashMap<>(8, 0.75F, true);
    private static final List<Quad> QUADS = new ArrayList<>();
    private static final Vector3f SAMPLE_POS = new Vector3f();
    private static final Quaternionf SAMPLE_ROT = new Quaternionf();

    private static final List<float[]> DEFERRED = new ArrayList<>();
    private static final List<float[]> DEFERRED_CHIP = new ArrayList<>();
    private static final List<float[]> DEFERRED_BIRD = new ArrayList<>();
    private static float[] BURST_TREES = new float[0];
    private static int BURST_TREE_COUNT;
    private static final LinkedHashMap<Long, Crowns> CROWNS = new LinkedHashMap<>(4, 0.75F, true);


    private ExplosionFx()
    {}


    public static void render(ExplosionForm form, List<DestructionBlock> allBlocks, long contentKey,
        float simTime, MatrixStack stack, int light, double ox, double oy, double oz, boolean inWorld,
        DestructionPhysics.Bake bake, int[] blockFirstUnit, float[] physPose)
    {
        if (simTime <= 0F)
        {
            return;
        }

        ensureTextures();

        int fireCount = form.fireCount.get();
        float[] sites = fireCount > 0 ? sites(form, allBlocks, contentKey, fireCount) : new float[0];
        Vector3f epic = form.point();

        MinecraftClient mc = MinecraftClient.getInstance();
        Quaternionf camRot = mc.gameRenderer.getCamera().getRotation();
        Vector3f right = camRot.transform(new Vector3f(1F, 0F, 0F));
        Vector3f up = camRot.transform(new Vector3f(0F, 1F, 0F));
        Vector3f toCam = camRot.transform(new Vector3f(0F, 0F, 1F));
        Vector3f camLocal = new Vector3f(
            (float) (mc.gameRenderer.getCamera().getPos().x - ox),
            (float) (mc.gameRenderer.getCamera().getPos().y - oy),
            (float) (mc.gameRenderer.getCamera().getPos().z - oz));
        Matrix4f matrix = stack.peek().getPositionMatrix();

        QUADS.clear();

        float ballR = 0F;
        float ballHeat = 0F;

        if (simTime < 1.5F)
        {
            float ft = simTime / 1.5F;

            ballR = Math.max(3F, form.physExplosionRadius.get() * 0.45F) * (float) Math.pow(ft, 0.55D);
            ballHeat = (float) Math.pow(1F - ft, 0.5D);
        }

        addFlashAndRings(form, simTime, epic);
        addDebrisSmokeTrails(form, simTime, bake, blockFirstUnit);
        addScorchRing(form, simTime, epic, ox, oy, oz, inWorld, mc);
        addPopcornBursts(form, simTime, epic);
        addFountainEmbers(form, simTime, epic, camLocal);
        renderSparks(form, simTime, epic, camLocal);
        addBokehEmbers(form, simTime, epic);
        addHeroCloud(form, simTime, epic, stack, ballR, ballHeat);
        addIgnitionSites(form, sites, simTime, epic, bake, blockFirstUnit, physPose);
        addDustWave(form, simTime, epic);
        addWorldReaction(form, simTime, epic, ox, oy, oz, inWorld, mc, light);
        addEpicenterColumn(form, simTime, epic);

        if (!QUADS.isEmpty())
        {
            flushQuads(matrix, right, up, toCam, camLocal, light, ox, oy, oz, inWorld);
        }
    }


    private static void addFlashAndRings(ExplosionForm form, float simTime, Vector3f epic)
    {
        float front = Math.max(1F, form.windFrontSpeed.get());

        if (simTime < 0.3F)
        {
            float ft = simTime / 0.3F;
            float flashR = Math.max(4F, form.physExplosionRadius.get() * 0.8F) * (0.6F + 0.6F * ft);

            QUADS.add(new Quad(K_FIREBALL, epic.x, epic.y + 2F, epic.z,
                flashR * (1F - 0.55F * ft), 0, 1F, 1F, 0.97F, 1F - 0.4F * ft));
        }

        if (simTime < 1.2F)
        {
            float rt = simTime / 1.2F;
            float ringR = front * simTime * 2.4F + 1.5F;
            float fade = (1F - rt) * (1F - rt);

            QUADS.add(new Quad(K_RING, epic.x, epic.y + 1.3F, epic.z, ringR * 2F,
                (int) (simTime * 9F) & 3, 1F, 0.96F, 0.86F, fade).flat());
            QUADS.add(new Quad(K_RING, epic.x, epic.y + 2.5F, epic.z, ringR * 1.5F,
                (int) (simTime * 9F + 1) & 3, 1F, 0.9F, 0.75F, fade * 0.7F));
        }
    }


    private static void addDebrisSmokeTrails(ExplosionForm form, float simTime, DestructionPhysics.Bake bake, int[] blockFirstUnit)
    {
        float smoke = form.smokeScale.get();

        if (bake == null || blockFirstUnit == null || smoke <= 0F)
        {
            return;
        }

        float bakeDuration = bake.duration;
        int trailBlocks = bake.count;
        int trailCount = Math.max(6, Math.round(Math.min(26, trailBlocks) * VfxQuality.getParticleThrottle()));
        int tier = VfxQuality.getEffectiveTier();
        int maxPuffs = tier == VfxQuality.TIER_LOW ? 3 : (tier == VfxQuality.TIER_MEDIUM ? 4 : 6);

        for (int s = 0; s < trailCount; s++)
        {
            int unit = s < trailBlocks && blockFirstUnit[s] >= 0 ? blockFirstUnit[s] : -1;

            if (unit < 0 || hash(s, 81) > 0.8F)
            {
                continue;
            }

            bake.sample(unit, Math.min(1F, simTime / bakeDuration), SAMPLE_POS, SAMPLE_ROT);

            float nx = SAMPLE_POS.x;
            float nyy = SAMPLE_POS.y;
            float nz = SAMPLE_POS.z;

            bake.sample(unit, Math.max(0F, (simTime - 0.15F) / bakeDuration), SAMPLE_POS, SAMPLE_ROT);

            float mdx = nx - SAMPLE_POS.x;
            float mdy = nyy - SAMPLE_POS.y;
            float mdz = nz - SAMPLE_POS.z;

            if (mdx * mdx + mdy * mdy + mdz * mdz < 0.05F)
            {
                continue;
            }

            for (int p = 0; p < maxPuffs; p++)
            {
                float ts = simTime - (0.08F + p * 0.14F);

                if (ts <= 0F)
                {
                    break;
                }

                bake.sample(unit, Math.min(1F, ts / bakeDuration), SAMPLE_POS, SAMPLE_ROT);

                float u = p / 6F;
                float hp = hash(s * 7 + p, 82);
                float alpha = 0.34F * (1F - u) * (0.7F + 0.3F * hp);
                float size = 0.55F + 0.45F * hp + 1.1F * u;
                float grey = 0.4F - 0.12F * u;
                float warm = p == 0 ? 0.25F : 0F;

                QUADS.add(new Quad(K_SMOKE, SAMPLE_POS.x, SAMPLE_POS.y + 0.4F * u, SAMPLE_POS.z,
                    size, (s + p) & 3, grey + warm, grey + warm * 0.4F, grey, alpha));
            }
        }
    }


    private static void addScorchRing(ExplosionForm form, float simTime, Vector3f epic,
        double ox, double oy, double oz, boolean inWorld, MinecraftClient mc)
    {
        if (!inWorld || mc.world == null)
        {
            return;
        }

        float front = Math.max(1F, form.windFrontSpeed.get());
        int scorchCount = Math.max(12, Math.round(44 * VfxQuality.getParticleThrottle()));

        for (int i = 0; i < scorchCount; i++)
        {
            float h1 = hash(i, 85);
            float h2 = hash(i, 86);
            float h3 = hash(i, 87);
            float ang = i * 2.399963F + h1 * 0.6F;
            float dist = Math.max(4F, form.physExplosionRadius.get()) * (0.4F + 0.8F * h2);
            float arrive = dist / front;

            if (simTime <= arrive)
            {
                continue;
            }

            float lx = epic.x + (float) Math.cos(ang) * dist;
            float lz = epic.z + (float) Math.sin(ang) * dist;
            int wx = (int) Math.floor(ox + lx);
            int wz = (int) Math.floor(oz + lz);
            int top = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, wx, wz);

            if (top <= mc.world.getBottomY() + 1)
            {
                continue;
            }

            float ramp = Math.min(1F, (simTime - arrive) / 0.8F);
            float ly = (float) (top - oy) + 0.07F;
            float size = (2.4F + 3.2F * h3) * (0.5F + 0.5F * ramp);

            QUADS.add(new Quad(K_SMOKE, lx, ly, lz, size, i & 3,
                0.07F, 0.055F, 0.045F, 0.5F * ramp).flat());
        }
    }


    private static void addPopcornBursts(ExplosionForm form, float simTime, Vector3f epic)
    {
        float popReach = Math.max(4F, form.physExplosionRadius.get());
        float smoke = form.smokeScale.get();

        for (int i = 0; i < 7; i++)
        {
            float h1 = hash(i, 71);
            float h2 = hash(i, 72);
            float h3 = hash(i, 73);
            float h4 = hash(i, 74);
            float t = simTime - (0.45F + 2.4F * h1);
            float life = 0.8F + 0.35F * h2;

            if (t <= 0F || t >= life + 1.8F)
            {
                continue;
            }

            float ang = h3 * 6.2832F;
            float dist = popReach * (0.35F + 0.55F * h4);
            float bx = epic.x + (float) Math.cos(ang) * dist;
            float bz = epic.z + (float) Math.sin(ang) * dist;
            float by = epic.y + 1F + 2.5F * h2;
            float maxS = popReach * 0.16F * (0.7F + 0.6F * h1);

            if (t < life)
            {
                float ft = t / life;
                float envelope = ft < 0.22F ? ft / 0.22F : 1F - (ft - 0.22F) / 0.78F;

                for (int j = 0; j < 3; j++)
                {
                    float hj = hash(i * 13 + j, 75);
                    float ox2 = ((hash(i * 13 + j, 76) - 0.5F) * 1.6F) * maxS;
                    float oy2 = (hj - 0.3F) * maxS + envelope * maxS * 0.4F;
                    float oz2 = ((hash(i * 13 + j, 77) - 0.5F) * 1.6F) * maxS;
                    int frame = (int) (t * 14F + hj * 4F) & 3;

                    QUADS.add(new Quad(K_FIREBALL, bx + ox2, by + oy2, bz + oz2,
                        maxS * (0.8F + 0.5F * hj) * envelope, frame, 1F, 0.95F, 0.85F, 1F));
                }

                if (t < 0.55F)
                {
                    for (int j = 0; j < 6; j++)
                    {
                        float hs = hash(i * 29 + j, 78);
                        float sAng = hs * 6.2832F;
                        float sEl = 0.3F + 1.1F * hash(i * 29 + j, 79);
                        float sSpd = 8F + 14F * hs;
                        float sdx = (float) (Math.cos(sAng) * Math.cos(sEl));
                        float sdy = (float) Math.sin(sEl);
                        float sdz = (float) (Math.sin(sAng) * Math.cos(sEl));
                        float fade = 1F - t / 0.55F;

                        QUADS.add(new Quad(K_FIREBALL,
                            bx + sdx * sSpd * t, by + sdy * sSpd * t - 8F * t * t, bz + sdz * sSpd * t,
                            (0.3F + 0.03F * sSpd) * fade, 0, 1F, 0.9F, 0.6F, 1F)
                            .streak(sdx * sSpd, sdy * sSpd - 16F * t, sdz * sSpd, 0.06F * fade + 0.015F));
                    }
                }
            }

            if (smoke > 0F && t > life * 0.45F)
            {
                float st = t - life * 0.45F;

                if (st < 1.6F)
                {
                    float u = st / 1.6F;
                    float alpha = 0.42F * (float) Math.pow(Math.sin(Math.PI * Math.min(u * 1.15F, 1F)), 0.7D);
                    float grey = 0.4F - 0.15F * u;

                    QUADS.add(new Quad(K_SMOKE, bx, by + 0.5F + 1.6F * st, bz,
                        maxS * (0.9F + 1.3F * u), i & 3, grey + 0.12F, grey + 0.05F, grey, alpha));
                }
            }
        }
    }


    private static void addFountainEmbers(ExplosionForm form, float simTime, Vector3f epic, Vector3f camLocal)
    {
        if (simTime >= 9F)
        {
            return;
        }

        float fw = Math.min(1F, simTime / 0.15F);
        float mushF = Math.max(0.001F, form.mushroomScale.get());
        float rc = Math.max(4F, form.physExplosionRadius.get() * 0.45F) * mushF;
        float riseHc = rc * 2.8F;
        float ambX = form.windAmbientX();
        float ambZ = form.windAmbientZ();

        int fountainCount = Math.max(24, Math.round(120 * VfxQuality.getParticleThrottle()));
        int tier = VfxQuality.getEffectiveTier();
        int maxFountainTrail = tier == VfxQuality.TIER_LOW ? 2 : (tier == VfxQuality.TIER_MEDIUM ? 3 : 5);

        for (int i = 0; i < fountainCount; i++)
        {
            float h1 = hash(i, 101);
            float h2 = hash(i, 102);
            float h3 = hash(i, 103);
            float h4 = hash(i, 104);
            float h5 = hash(i, 105);
            float spawn = h1 * 0.3F;
            float age = simTime - spawn;
            float life = 3F + 3F * h4;

            if (age <= 0F || age >= life)
            {
                continue;
            }

            float coreY = epic.y + 2F + riseHc * (1F - (float) Math.exp(-spawn / 4.5F));
            float coreX = epic.x + 0.15F * ambX * spawn * spawn;
            float coreZ = epic.z + 0.15F * ambZ * spawn * spawn;
            float coreR = rc * (0.5F + 0.5F * Math.min(1F, spawn / 2F));

            float el = 0.1F + 1.2F * h3;
            float az = h5 * 6.2832F;
            float dx = (float) (Math.cos(az) * Math.cos(el));
            float dy = (float) Math.sin(el);
            float dz = (float) (Math.sin(az) * Math.cos(el));
            float orgX = coreX + dx * coreR;
            float orgY = coreY + dy * coreR;
            float orgZ = coreZ + dz * coreR;
            float speed = 11F + 20F * h2;
            float headFade = (float) Math.cos(age / life * 1.5708F) * fw;

            for (int j = 0; j <= maxFountainTrail; j++)
            {
                float a = age - j * 0.07F;

                if (a <= 0.001F)
                {
                    break;
                }

                float px = orgX + dx * speed * a;
                float py = orgY + dy * speed * a - 9F * a * a;
                float pz = orgZ + dz * speed * a;

                if (py < epic.y + 0.15F)
                {
                    continue;
                }

                float ddx = px - camLocal.x;
                float ddy = py - camLocal.y;
                float ddz = pz - camLocal.z;
                float dscale = Math.min(3F, Math.max(1F,
                    (float) Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz) / 45F));

                if (j == 0)
                {
                    QUADS.add(new Quad(K_FIREBALL, px, py, pz, (0.7F + 0.6F * h4) * dscale, 0, 1F, 0.85F, 0.5F, headFade));
                }
                else
                {
                    float tj = j / 5F;
                    float ta = headFade * (1F - tj);
                    float sz = (0.35F + 0.7F * tj) * dscale;

                    if (j <= 1)
                    {
                        QUADS.add(new Quad(K_FIREBALL, px, py, pz, sz, 0, 1F, 0.62F, 0.3F, ta * 0.75F));
                    }
                    else
                    {
                        QUADS.add(new Quad(K_SMOKE, px, py, pz, sz, j & 3, 0.396F, 0.36F, 0.3312F, ta * 0.6F));
                    }
                }
            }
        }
    }


    private static void addBokehEmbers(ExplosionForm form, float simTime, Vector3f epic)
    {
        float emberDur = form.fireDuration.get() + 8F;
        float bokehWin = Math.min(1F, simTime / 0.5F) * Math.max(0F, 1F - Math.max(0F, simTime - emberDur) / 3F);

        if (bokehWin <= 0.01F)
        {
            return;
        }

        float br = Math.max(4F, form.physExplosionRadius.get() * 0.55F);
        float ambX = form.windAmbientX();
        float ambZ = form.windAmbientZ();
        int bokehCount = Math.round(360 * VfxQuality.getParticleThrottle());

        for (int i = 0; i < bokehCount; i++)
        {
            float h1 = hash(i, 71);
            float h2 = hash(i, 72);
            float h3 = hash(i, 73);
            float h4 = hash(i, 74);
            float h5 = hash(i, 75);
            float mlife = 2F + 3.5F * h2;
            float ma = simTime - h1 * emberDur;

            if (ma <= 0F || ma >= mlife)
            {
                continue;
            }

            float mu = ma / mlife;
            float ang = h3 * 6.2832F;
            float rad = br * (0.15F + 0.85F * h4);
            float bx = epic.x + (float) Math.cos(ang) * rad;
            float bz = epic.z + (float) Math.sin(ang) * rad;
            float by = epic.y + 0.4F + 3F * h5;
            float rise = 1.4F + 3F * h5;
            float px = bx + 0.35F * ambX * ma * ma + (float) Math.sin(h2 * 40F + ma * 1.7F) * 0.6F;
            float py = by + rise * ma;
            float pz = bz + 0.35F * ambZ * ma * ma + (float) Math.cos(h3 * 33F + ma * 1.5F) * 0.6F;

            float depth = h1;
            float size = 0.09F + 2.1F * depth * depth * depth;
            float soft = Math.min(1F, size / 1.2F);
            float flick = 0.7F + 0.3F * (float) Math.sin(h4 * 60F + ma * 9F);
            float fade = Math.min(1F, mu / 0.15F) * (1F - mu) * bokehWin * flick;
            float alpha = fade * (0.85F - 0.5F * soft);

            if (alpha <= 0.004F)
            {
                continue;
            }

            QUADS.add(new Quad(K_BOKEH, px, py, pz, size * (1F + 0.35F * mu), i & 3,
                1F, 0.42F + 0.28F * (1F - mu), 0.12F + 0.14F * (1F - mu), alpha));
        }
    }


    private static void addHeroCloud(ExplosionForm form, float simTime, Vector3f epic, MatrixStack stack, float ballR, float ballHeat)
    {
        float mush = form.mushroomScale.get();
        int shape = form.shape.get();
        float sphereScale = form.sphereScale.get();
        float ambX = form.windAmbientX();
        float ambZ = form.windAmbientZ();

        if (sphereScale > 0F && simTime > 0.05F && shape == 1)
        {
            if (stack != null)
            {
                Matrix4f vm = new Matrix4f(stack.peek().getPositionMatrix()).translate(epic.x, epic.y + 1F, epic.z);
                float expand = Math.max(0.1F, form.sphereExpand.get());
                float grow = 1F - (float) Math.exp(-simTime * expand * 0.45F);
                float radius = form.sphereRadius.get() * sphereScale * (0.2F + 0.8F * grow);
                float heat = form.sphereHeat.get() * Math.min(1F, simTime * 2.5F) * (float) Math.exp(-simTime / 3.5F);
                float fadeAll = Math.max(0F, 1F - Math.max(0F, simTime - 9F) / 5F);
                float driftX = 0.15F * ambX * simTime * simTime;
                float driftZ = 0.15F * ambZ * simTime * simTime;
                float grey = 0.35F - 0.07F * Math.min(1F, simTime / 4F) + 0.08F * Math.max(0F, simTime - 7F) / 7F;

                ExplosionSmokeVolume.queue(vm, 0F, 0F, 0F, 0.16F * fadeAll * sphereScale, 1F, 1.1F,
                    heat, 1.7F, fadeAll, simTime % 3600F,
                    grey + heat * 0.30F, grey + heat * 0.12F, grey,
                    driftX, driftZ, 0F, 0F, 1F, radius, heat);
            }

            return;
        }

        if (mush <= 0F || simTime <= 0.05F)
        {
            return;
        }

        float r = Math.max(4F, form.physExplosionRadius.get() * 0.45F) * mush;
        float h = r * 2.8F * (1F - (float) Math.exp(-simTime / 4.5F));
        float birth = Math.min(1F, simTime / 1.6F);
        float capR = r * (0.85F + 0.6F * (1F - (float) Math.exp(-simTime / 6F))) * (0.25F + 0.75F * birth);
        float heat = (float) Math.exp(-simTime / 4.8F);
        float fadeAll = Math.max(0F, 1F - Math.max(0F, simTime - 11F) / 5F);
        float driftX = 0.15F * ambX * simTime * simTime;
        float driftZ = 0.15F * ambZ * simTime * simTime;

        if (stack != null)
        {
            Matrix4f vm = new Matrix4f(stack.peek().getPositionMatrix()).translate(epic.x, epic.y + 1F, epic.z);
            float grey = 0.35F - 0.07F * Math.min(1F, simTime / 4F) + 0.08F * Math.max(0F, simTime - 7F) / 7F;

            ExplosionSmokeVolume.queue(vm, h, capR, r * 0.42F, 0.16F * fadeAll, 1F, 1.1F,
                heat, 1.7F, fadeAll, simTime % 3600F,
                grey + heat * 0.30F, grey + heat * 0.12F, grey,
                driftX, driftZ, ballR, ballHeat, 0F, 0F, 0F);
        }

        addMushroomGarnish(simTime, epic, r, h, capR, heat, fadeAll, driftX, driftZ);
    }


    private static void addMushroomGarnish(float simTime, Vector3f epic, float r, float h, float capR,
        float heat, float fadeAll, float driftX, float driftZ)
    {
        float emberWin = Math.min(1F, simTime / 0.8F) * Math.max(0F, 1F - Math.max(0F, simTime - 9F) / 4.5F);

        if (emberWin > 0.01F)
        {
            for (int k = 0; k < 26; k++)
            {
                float ha = hash(k, 51);
                float hb = hash(k, 52);
                float hc = hash(k, 53);
                float period = 1.3F + 1.2F * ha;
                float phased = simTime + hb * period;
                float tau = phased - (float) Math.floor(phased / period) * period;
                float elife = period * 0.85F;

                if (tau >= elife)
                {
                    continue;
                }

                float eu = tau / elife;
                float az = hc * 6.2832F + tau * 0.8F;
                float rad = r * (0.22F + 0.5F * ha) * (0.5F + 0.7F * eu);
                float ex = epic.x + (float) Math.cos(az) * rad + driftX * eu;
                float ez = epic.z + (float) Math.sin(az) * rad + driftZ * eu;
                float ey = epic.y + 1.5F + (3F + 4F * hb) * tau;

                QUADS.add(new Quad(K_FIREBALL, ex, ey, ez, (0.17F + 0.13F * hc) * (1F - eu) * emberWin, 0,
                    1F, 0.70F, 0.36F, 1F));
            }
        }

        int capCount = Math.max(10, Math.round(30 * VfxQuality.getParticleThrottle()));

        for (int k = 0; k < capCount; k++)
        {
            float ha = hash(k, 31);
            float hb = hash(k, 32);
            float hc = hash(k, 33);
            float az = k * 2.399963F + ha;
            float theta = hb * 6.2832F - simTime * 0.42F;
            float radial = capR * 0.55F + capR * (0.42F + 0.1F * hc) * (float) Math.cos(theta) * 0.85F;
            float px = epic.x + (float) Math.cos(az) * radial + driftX;
            float pz = epic.z + (float) Math.sin(az) * radial + driftZ;
            float py = epic.y + 1F + h + capR * (0.42F + 0.1F * hc) * (float) Math.sin(theta) * 0.8F;
            float size = capR * (0.55F + 0.4F * hc);
            float cool = Math.min(1F, simTime / 4F);
            float grey = 0.35F - 0.07F * cool + 0.08F * Math.max(0F, simTime - 7F) / 7F;
            float warm = Math.max(0F, heat - 0.15F) * 0.8F;
            float alpha = 0.18F * cool * fadeAll;

            if (alpha > 0.01F)
            {
                QUADS.add(new Quad(K_SMOKE, px, py, pz, size * (1.05F + 0.25F * cool), (k + 1) & 3,
                    grey + warm, grey + warm * 0.45F, grey, alpha));
            }
        }

        int stemCount = Math.max(8, Math.round(22 * VfxQuality.getParticleThrottle()));

        for (int k = 0; k < stemCount; k++)
        {
            float f = (k + 0.5F) / 22F;
            float hk = hash(k, 34);
            float stemY = h * f * 0.88F;
            float stemR = r * (0.32F + 0.3F * (1F - f) + 0.06F * (float) Math.sin(simTime * 0.7F + hk * 6.28F));
            float az = hk * 6.2832F + f * 2.2F;
            float px = epic.x + (float) Math.cos(az) * stemR * 0.6F + driftX * f;
            float pz = epic.z + (float) Math.sin(az) * stemR * 0.6F + driftZ * f;
            float alpha = Math.min(0.5F, Math.max(0F, simTime * 0.7F - f * 2.2F)) * fadeAll * 0.35F;

            if (alpha > 0.01F)
            {
                float grey = 0.42F + 0.12F * hk;

                QUADS.add(new Quad(K_SMOKE, px, epic.y + 0.6F + stemY, pz, stemR * (1.5F + 0.6F * hk), k & 3,
                    grey * 1.05F, grey * 0.95F, grey * 0.82F, alpha));
            }
        }
    }


    private static void addIgnitionSites(ExplosionForm form, float[] sites, float simTime, Vector3f epic,
        DestructionPhysics.Bake bake, int[] blockFirstUnit, float[] physPose)
    {
        float front = Math.max(1F, form.windFrontSpeed.get());
        float burn = form.fireDuration.get();
        float flameSize = form.fireSize.get();
        float smoke = form.smokeScale.get();
        float ambX = form.windAmbientX();
        float ambZ = form.windAmbientZ();
        float windStr = form.windStrength.get();
        float windDecay = Math.max(0.05F, form.windDecay.get());
        float suck = form.windSuction.get();
        float hold = form.windHold.get();
        float bakeDuration = bake != null ? bake.duration : form.physDuration.get();
        int siteCount = sites.length / 3;
        int bakeBlocks = bake != null ? bake.count : 0;
        int tier = VfxQuality.getEffectiveTier();
        int puffWin = tier == VfxQuality.TIER_LOW ? 3 : (tier == VfxQuality.TIER_MEDIUM ? 5 : 9);

        for (int s = 0; s < siteCount; s++)
        {
            float rx = sites[s * 3] + 0.5F;
            float ry = sites[s * 3 + 1] + 0.5F;
            float rz = sites[s * 3 + 2] + 0.5F;
            float dx = rx - epic.x;
            float dy = ry - epic.y;
            float dz = rz - epic.z;
            float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float ignite = dist / front;
            float age = simTime - ignite;

            if (age <= 0F)
            {
                continue;
            }

            int unit = bake != null && s < bakeBlocks && blockFirstUnit != null && blockFirstUnit[s] >= 0
                ? blockFirstUnit[s] : -1;
            float sx = unit >= 0 && physPose != null ? physPose[unit * 7] : rx;
            float sy = unit >= 0 && physPose != null ? physPose[unit * 7 + 1] : ry;
            float sz = unit >= 0 && physPose != null ? physPose[unit * 7 + 2] : rz;

            addSiteFlamesAndEmbers(s, simTime, age, burn, flameSize, ambX, ambZ, sx, sy, sz);

            if (smoke > 0F)
            {
                addSiteSmokePuffs(s, simTime, age, burn, smoke, rx, ry, rz, dx, dz, dist,
                    windStr, windDecay, hold, front, ambX, ambZ, suck, ignite, bake, bakeDuration, unit, puffWin);
            }
        }
    }


    private static void addSiteFlamesAndEmbers(int s, float simTime, float age, float burn, float flameSize,
        float ambX, float ambZ, float sx, float sy, float sz)
    {
        float h1 = hash(s, 1);
        float h2 = hash(s, 2);
        float h3 = hash(s, 3);
        float h4 = hash(s, 4);
        float life = burn * (0.9F + 0.3F * h1);

        if (age < life)
        {
            float envelope = Math.min(age / 0.9F, 1F) * Math.min((life - age) / (life * 0.35F), 1F);

            if (envelope > 0.005F)
            {
                float flicker = 0.85F + 0.2F * (float) Math.sin(h2 * 37F + simTime * (11F + 5F * h3));
                float size = flameSize * (0.8F + 0.7F * h4) * envelope * flicker;
                int frame = (int) (simTime * (10F + 4F * h1) + h2 * 4F) & 3;

                QUADS.add(new Quad(K_FLAME, sx, sy + 0.1F + 0.35F * size, sz, size,
                    frame, 1F, 1F, 1F, Math.min(1F, envelope * 2F)));
            }
        }

        if (h4 > 0.66F && age < life + 1F)
        {
            float period = 0.7F + 0.4F * h1;
            int last = (int) (age / period);

            for (int k = Math.max(0, last - 1); k <= last; k++)
            {
                float spawn = k * period + hash(s, 45 + (k & 3)) * 0.3F;
                float emberAge = age - spawn;
                float emberLife = 1.1F + 0.6F * h2;

                if (emberAge <= 0F || emberAge >= emberLife || spawn > life)
                {
                    continue;
                }

                float he = hash(s * 17 + k, 46);
                float fade = 1F - emberAge / emberLife;
                float exx = sx + (float) Math.sin(he * 50F + emberAge * 3F) * 0.5F + 0.5F * ambX * emberAge * emberAge;
                float ezz = sz + (float) Math.cos(he * 33F + emberAge * 2.6F) * 0.5F + 0.5F * ambZ * emberAge * emberAge;
                float eyy = sy + 0.6F + (2.2F + 1.5F * he) * emberAge;

                QUADS.add(new Quad(K_FIREBALL, exx, eyy, ezz, (0.14F + 0.12F * he) * fade, 0,
                    1F, 0.85F, 0.55F, 1F));
            }
        }
    }


    private static void addSiteSmokePuffs(int s, float simTime, float age, float burn, float smoke,
        float rx, float ry, float rz, float dx, float dz, float dist,
        float windStr, float windDecay, float hold, float front, float ambX, float ambZ, float suck,
        float ignite, DestructionPhysics.Bake bake, float bakeDuration, int unit, int puffWin)
    {
        float h1 = hash(s, 1);
        float h2 = hash(s, 2);
        float h3 = hash(s, 3);
        float life = burn * (0.9F + 0.3F * h1);
        float period = 0.5F + 0.25F * h3;
        float puffLife = 3.5F * (0.8F + 0.4F * h2) * Math.max(0.4F, smoke);
        int last = (int) (age / period);

        for (int k = Math.max(0, last - puffWin); k <= last; k++)
        {
            float spawn = k * period + hash(s, 5 + (k & 7)) * 0.2F;
            float puffAge = age - spawn;

            if (puffAge <= 0F || puffAge >= puffLife || spawn > life + 4F)
            {
                continue;
            }

            float bx = rx;
            float by = ry;
            float bz = rz;

            if (unit >= 0 && bake != null)
            {
                bake.sample(unit, Math.min(1F, (ignite + spawn) / bakeDuration), SAMPLE_POS, SAMPLE_ROT);
                bx = SAMPLE_POS.x;
                by = SAMPLE_POS.y;
                bz = SAMPLE_POS.z;
            }

            float u = puffAge / puffLife;
            float hp = hash(s * 31 + k, 6);
            float rise = (1.1F + 0.7F * hp) * puffAge * (1F - 0.25F * u);
            float wobble = 0.35F * u;
            float px = bx + (float) Math.sin(hp * 43F + puffAge * 0.9F) * wobble + windX(dx, dist, windStr, windDecay, hold, front, puffAge, ambX, simTime - spawn, suck);
            float pz = bz + (float) Math.cos(hp * 61F + puffAge * 0.8F) * wobble + windZ(dz, dist, windStr, windDecay, hold, front, puffAge, ambZ, simTime - spawn, suck);
            float py = by + 0.6F + rise;
            float size = (0.55F + 0.45F * hp + 1.7F * u) * smoke;
            float smolder = spawn > life ? Math.max(0.25F, 1F - (spawn - life) / 4F) : 1F;
            float alpha = 0.5F * smolder * (float) Math.pow(Math.sin(Math.PI * Math.min(u * 1.2F, 1F)), 0.7D);
            float grey = 0.38F - 0.13F * u;
            float warm = Math.max(0F, 0.35F - u) * (age < life ? 1F : 0F);

            QUADS.add(new Quad(K_SMOKE, px, py, pz, size,
                (s * 7 + k) & 3, grey + warm * 0.5F, grey + warm * 0.25F, grey, alpha));
        }
    }


    private static void addDustWave(ExplosionForm form, float simTime, Vector3f epic)
    {
        float dust = form.dustScale.get();

        if (dust <= 0F)
        {
            return;
        }

        float front = Math.max(1F, form.windFrontSpeed.get());
        float waveSpeed = front * 0.85F;
        float reach = Math.max(6F, form.physExplosionRadius.get() * 0.9F);
        float windStr = form.windStrength.get();
        float windDecay = Math.max(0.05F, form.windDecay.get());
        float suck = form.windSuction.get();
        float hold = form.windHold.get();
        float ambX = form.windAmbientX();
        float ambZ = form.windAmbientZ();
        int dustRays = Math.max(14, Math.round(44 * VfxQuality.getParticleThrottle()));

        for (int j = 0; j < dustRays; j++)
        {
            float hj = hash(j, 21);
            float az = j * 2.399963F + hj * 0.5F;
            float cos = (float) Math.cos(az);
            float sin = (float) Math.sin(az);
            float rNow = Math.min(waveSpeed * simTime, reach) * (0.9F + 0.2F * hj);

            for (int p = 0; p < 3; p++)
            {
                float r = rNow - p * 2.4F - hj * 1.6F;

                if (r < 1.5F)
                {
                    continue;
                }

                float pAge = simTime - r / waveSpeed;
                float hpp = hash(j * 5 + p, 22);
                float pLife = 3.5F * (0.75F + 0.5F * hpp);

                if (pAge <= 0F || pAge >= pLife)
                {
                    continue;
                }

                float u = pAge / pLife;
                float size = (2.4F + 0.09F * r + 2.8F * u) * dust;
                float alpha = 0.45F * (float) Math.pow(1F - u, 1.15D) * Math.min(simTime * 2.5F, 1F);
                float rEff = Math.max(1F, r + sustained(windStr, hold, pAge) * 0.5F - suction(windStr, windDecay, hold, pAge, suck));
                float px = epic.x + cos * rEff + 0.5F * ambX * pAge * pAge;
                float pz = epic.z + sin * rEff + 0.5F * ambZ * pAge * pAge;
                float py = epic.y + 0.5F + size * 0.3F + u * 1.4F;
                float tone = 0.82F + 0.25F * hpp;

                QUADS.add(new Quad(K_SMOKE, px, py, pz, size, (j + p) & 3,
                    0.62F * tone, 0.55F * tone, 0.46F * tone, alpha));
            }
        }
    }


    private static void addWorldReaction(ExplosionForm form, float simTime, Vector3f epic,
        double ox, double oy, double oz, boolean inWorld, MinecraftClient mc, int light)
    {
        if (!inWorld || mc.world == null)
        {
            return;
        }

        float reactReach = Math.max(form.physExplosionRadius.get() * 1.2F, form.worldReach.get());

        if (form.groundWave.get() > 0F)
        {
            addGroundWaveAndLitter(form, simTime, epic, ox, oy, oz, mc, reactReach);
        }

        if (form.hazeScale.get() > 0F)
        {
            addLingeringHaze(form, simTime, epic, ox, oy, oz, mc, reactReach);
        }

        if (form.windStreaks.get() > 0F)
        {
            addWindStreaks(form, simTime, epic, ox, oy, oz, mc, reactReach, light);
        }

        if (form.bendLeaves.get() > 0F || form.birdCount.get() > 0)
        {
            addWorldCrownsAndBirds(form, simTime, epic, ox, oy, oz, mc, reactReach, light);
        }
    }


    private static void addGroundWaveAndLitter(ExplosionForm form, float simTime, Vector3f epic,
        double ox, double oy, double oz, MinecraftClient mc, float reactReach)
    {
        float groundWave = form.groundWave.get();
        float front = Math.max(1F, form.windFrontSpeed.get());
        float windStr = form.windStrength.get();
        float windDecay = Math.max(0.05F, form.windDecay.get());
        float suck = form.windSuction.get();
        float hold = form.windHold.get();
        float ambX = form.windAmbientX();
        float ambZ = form.windAmbientZ();

        float spacing = Math.max(4F, (reactReach / 48F) / Math.max(0.25F, VfxQuality.getParticleThrottle()));
        int bands = (int) (reactReach / spacing);
        BlockPos.Mutable surfPos = new BlockPos.Mutable();
        int waveRays = Math.max(16, Math.round(56 * VfxQuality.getParticleThrottle()));

        for (int j = 0; j < waveRays; j++)
        {
            float hj = hash(j, 121);
            float ang = j * 2.399963F + hj * 0.9F;
            float cos = (float) Math.cos(ang);
            float sin = (float) Math.sin(ang);

            for (int b = 0; b < bands; b++)
            {
                float hb = hash(j * 61 + b, 122);
                float r = (b + 0.3F + 0.55F * hb) * spacing;

                if (r > reactReach)
                {
                    break;
                }

                float age = simTime - r / front;
                float life = 2.4F * (0.75F + 0.5F * hb);

                if (age <= 0F || age >= life)
                {
                    continue;
                }

                float roll = 2.2F * (1F - (float) Math.exp(-age / 0.7F))
                    + sustained(windStr, hold, age) * 0.6F
                    - suction(windStr, windDecay, hold, age, suck) * 0.5F;
                float lx = epic.x + cos * (r + roll);
                float lz = epic.z + sin * (r + roll);
                int wx = (int) Math.floor(ox + lx);
                int wz = (int) Math.floor(oz + lz);
                int top = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, wx, wz);

                if (top <= mc.world.getBottomY() + 1)
                {
                    continue;
                }

                float u = age / life;
                float falloff = 0.35F + 0.65F * Math.max(0F, 1F - r / reactReach);
                float size = (2.2F + 2.8F * u) * groundWave * (0.7F + 0.6F * hb);
                float alpha = 0.5F * (float) Math.pow(1F - u, 1.3D) * falloff;
                float py = (float) (top - oy) + 0.3F + size * 0.3F + age * 1.1F;
                float tone = 0.8F + 0.3F * hb;

                surfPos.set(wx, top - 1, wz);

                int mapCol = mc.world.getBlockState(surfPos).getMapColor(mc.world, surfPos).color;
                float mr = ((mapCol >> 16) & 0xFF) / 255F;
                float mg = ((mapCol >> 8) & 0xFF) / 255F;
                float mb = (mapCol & 0xFF) / 255F;

                QUADS.add(new Quad(K_SMOKE, lx, py, lz, size, (j + b) & 3,
                    (mr * 0.55F + 0.6F * 0.45F) * tone,
                    (mg * 0.55F + 0.54F * 0.45F) * tone,
                    (mb * 0.55F + 0.45F * 0.45F) * tone, alpha));
            }
        }

        int litterCount = Math.max(24, Math.round(120 * VfxQuality.getParticleThrottle()));

        for (int i = 0; i < litterCount; i++)
        {
            float h1 = hash(i, 125);
            float h2 = hash(i, 126);
            float h3 = hash(i, 127);
            float h4 = hash(i, 128);
            float ang = h1 * 6.2832F;
            float d0 = (0.1F + 0.75F * h2) * reactReach * 0.85F;
            float age = simTime - d0 / front;

            if (age <= 0F)
            {
                continue;
            }

            float slideTau = 0.9F + 0.7F * h3;
            float slideDist = (6F + 10F * h4) * slideTau * (1F - (float) Math.exp(-age / slideTau))
                + sustained(windStr, hold, age) * (0.4F + 0.5F * h4);
            float alpha = 1F - Math.max(0F, (age - 3F * slideTau) / 0.8F);

            if (alpha <= 0F)
            {
                continue;
            }

            float cos = (float) Math.cos(ang);
            float sin = (float) Math.sin(ang);
            float lx = epic.x + cos * (d0 + slideDist) + 0.5F * ambX * age * age * 0.3F;
            float lz = epic.z + sin * (d0 + slideDist) + 0.5F * ambZ * age * age * 0.3F;
            int top = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, (int) Math.floor(ox + lx), (int) Math.floor(oz + lz));

            if (top <= mc.world.getBottomY() + 1)
            {
                continue;
            }

            float hopH = (0.45F + 0.5F * h2) * (float) Math.exp(-age / 1.1F);
            float py = (float) (top - oy) + 0.2F + Math.abs((float) Math.sin(Math.PI * age * (2.2F + 1.5F * h3))) * hopH;
            float size = (0.28F + 0.27F * h4) * Math.min(1.5F, groundWave);

            QUADS.add(new Quad(K_CHIP, lx, py, lz, size, i & 3,
                0.28F + 0.2F * h1, 0.22F + 0.15F * h1, 0.16F + 0.1F * h1, Math.min(1F, alpha)));
        }
    }


    private static void addLingeringHaze(ExplosionForm form, float simTime, Vector3f epic,
        double ox, double oy, double oz, MinecraftClient mc, float reactReach)
    {
        float haze = form.hazeScale.get();
        float front = Math.max(1F, form.windFrontSpeed.get());
        float windStr = form.windStrength.get();
        float windDecay = Math.max(0.05F, form.windDecay.get());
        float suck = form.windSuction.get();
        float hold = form.windHold.get();
        float ambX = form.windAmbientX();
        float ambZ = form.windAmbientZ();
        int hazeCount = Math.max(12, Math.round(48 * VfxQuality.getParticleThrottle()));

        for (int i = 0; i < hazeCount; i++)
        {
            float h1 = hash(i, 131);
            float h2 = hash(i, 132);
            float h3 = hash(i, 133);
            float ang = i * 2.399963F + h1;
            float d0 = (float) Math.sqrt(h2) * reactReach * 0.85F;
            float age = simTime - (d0 / front + 0.5F);
            float life = 30F + 25F * h3;

            if (age <= 0F || age >= life)
            {
                continue;
            }

            float u = age / life;
            float rEff = Math.max(2F, d0 + sustained(windStr, hold, age) * 0.7F
                - suction(windStr, windDecay, hold, age, suck) * 0.6F - age * 0.12F * haze);
            float tA = Math.min(age, 8F);
            float driftX = 0.5F * ambX * tA * tA + ambX * 8F * Math.max(0F, age - 8F);
            float driftZ = 0.5F * ambZ * tA * tA + ambZ * 8F * Math.max(0F, age - 8F);
            float churn = 2.2F * (float) Math.sin(age * 0.55F + h1 * 6.28F) * (float) Math.exp(-age / 14F);
            float perpX = -(float) Math.sin(ang);
            float perpZ = (float) Math.cos(ang);
            float lx = epic.x + (float) Math.cos(ang) * rEff + driftX + perpX * churn;
            float lz = epic.z + (float) Math.sin(ang) * rEff + driftZ + perpZ * churn;
            int top = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, (int) Math.floor(ox + lx), (int) Math.floor(oz + lz));

            if (top <= mc.world.getBottomY() + 1)
            {
                continue;
            }

            float size = (6.5F + 5.5F * h2) * (1F + 0.7F * u);
            float ramp = Math.min(1F, age / 3F);
            float alpha = 0.12F * Math.min(1.5F, haze) * ramp * (float) Math.pow(1F - u, 1.3D);
            float py = (float) (top - oy) + 2F + 2.5F * h3 + Math.min(age * 0.12F, 2.5F);
            float tone = 0.85F + 0.25F * h1;

            QUADS.add(new Quad(K_SMOKE, lx, py, lz, size, i & 3,
                0.58F * tone, 0.54F * tone, 0.47F * tone, alpha));
        }
    }


    private static void addWindStreaks(ExplosionForm form, float simTime, Vector3f epic,
        double ox, double oy, double oz, MinecraftClient mc, float reactReach, int light)
    {
        float streaks = form.windStreaks.get();
        float front = Math.max(1F, form.windFrontSpeed.get());
        float hold = form.windHold.get();
        int slots = Math.round(70F * Math.min(2F, streaks));

        for (int i = 0; i < slots; i++)
        {
            float h1 = hash(i, 181);
            float h2 = hash(i, 182);
            float h3 = hash(i, 183);
            float h5 = hash(i, 185);
            float ang = h1 * 6.2832F;
            float d0 = (0.08F + 0.85F * h2) * reactReach;
            float since = simTime - d0 / front;

            if (since <= 0F)
            {
                continue;
            }

            float gustEnv = (float) Math.exp(-since / (4F + 2F * hold));

            if (gustEnv < 0.06F)
            {
                continue;
            }

            float period = 1.6F + 1.4F * h3;
            int k = (int) (since / period);
            float tau = since - (k * period + hash(i * 57 + k, 186) * 0.5F);
            float life = 0.9F + 0.5F * hash(i * 13 + k, 187);

            if (tau <= 0F || tau >= life)
            {
                continue;
            }

            float h4 = hash(i * 91 + k, 188);
            float pressure = hold > 0.05F ? (float) Math.exp(-since / Math.max(hold, 0.5F)) : 0F;
            float v = (k == 0 ? front * 0.7F : (7F + 9F * h4) * (0.5F + 1.1F * pressure)) * (0.6F + 0.4F * gustEnv);
            float swirl = 0.5F * (hash(i * 7 + k, 189) - 0.5F);
            float dirX = (float) Math.cos(ang + swirl);
            float dirZ = (float) Math.sin(ang + swirl);
            float bx = epic.x + (float) Math.cos(ang) * d0 + (hash(i * 3 + k, 190) - 0.5F) * 16F;
            float bz = epic.z + (float) Math.sin(ang) * d0 + (hash(i * 5 + k, 191) - 0.5F) * 16F;
            float lx = bx + dirX * v * tau;
            float lz = bz + dirZ * v * tau;
            int top = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, (int) Math.floor(ox + lx), (int) Math.floor(oz + lz));

            if (top <= mc.world.getBottomY() + 1)
            {
                continue;
            }

            boolean low = h5 < 0.6F;
            float py = (float) (top - oy) + (low ? 0.4F + 0.9F * h4 : 2.5F + 4.5F * h4);
            float halfLen = (1.6F + 2F * h4) * (0.5F + 0.5F * v / Math.max(front, 1F)) + 0.8F;
            float envA = (float) Math.sin(Math.PI * tau / life);
            float alpha = 0.28F * envA * (0.45F + 0.55F * gustEnv) * Math.min(1.5F, streaks);

            DEFERRED.add(new float[] {
                (float) (lx + ox), (float) (py + oy), (float) (lz + oz),
                halfLen, (i + k) & 3, 0.78F, 0.74F, 0.67F, alpha, light, 0F,
                dirX, 0F, dirZ, 0.1F + 0.1F * h4
            });
        }
    }


    private static void addWorldCrownsAndBirds(ExplosionForm form, float simTime, Vector3f epic,
        double ox, double oy, double oz, MinecraftClient mc, float reactReach, int light)
    {
        float leafScale = form.bendLeaves.get();
        int birdCount = form.birdCount.get();
        float skipR = form.foliage.getAllTyped().isEmpty() ? 0F : form.bendScanRadius.get();
        double epicWx = ox + epic.x;
        double epicWz = oz + epic.z;
        Crowns crowns = crowns(mc.world, epicWx, epicWz, reactReach, skipR);
        int n = crowns.count;

        if (n > 0 && leafScale > 0F)
        {
            addWorldCrownLeaves(form, simTime, crowns, epicWx, epicWz, reactReach, leafScale, light);
        }

        int treePool = n + BURST_TREE_COUNT;

        if (treePool > 0 && birdCount > 0 && simTime < 9F)
        {
            addScatteredBirds(simTime, crowns, n, treePool, birdCount, epicWx, epicWz, light);
        }
    }


    private static void addWorldCrownLeaves(ExplosionForm form, float simTime, Crowns crowns,
        double epicWx, double epicWz, float reactReach, float leafScale, int light)
    {
        float front = Math.max(1F, form.windFrontSpeed.get());
        float windStr = form.windStrength.get();
        float windDecay = Math.max(0.05F, form.windDecay.get());
        float suck = form.windSuction.get();
        float hold = form.windHold.get();
        float ambX = form.windAmbientX();
        float ambZ = form.windAmbientZ();

        for (int i = 0; i < crowns.count; i++)
        {
            float dist = crowns.dist[i];
            float arrive = dist / front;

            if (simTime <= arrive || simTime > arrive + 6F)
            {
                continue;
            }

            float falloff = Math.max(0F, 1.05F - dist / reactReach);

            if (falloff <= 0F || hash(i, 171) > 0.35F + 0.55F * falloff)
            {
                continue;
            }

            int count = Math.round((3F + 4F * hash(i, 172)) * Math.min(1F, falloff) * leafScale);

            if (count <= 0)
            {
                continue;
            }

            float cx = crowns.pos[i * 3];
            float cy = crowns.pos[i * 3 + 1];
            float cz = crowns.pos[i * 3 + 2];
            float inv = dist > 1e-3F ? 1F / dist : 0F;
            float rx = (float) (cx - epicWx) * inv;
            float rz = (float) (cz - epicWz) * inv;
            float tintR = crowns.color[i * 3];
            float tintG = crowns.color[i * 3 + 1];
            float tintB = crowns.color[i * 3 + 2];

            for (int k = 0; k < Math.min(count, 8); k++)
            {
                float h1 = hash(i * 37 + k, 173);
                float h2 = hash(i * 37 + k, 174);
                float h3 = hash(i * 37 + k, 175);
                float h4 = hash(i * 37 + k, 176);
                boolean caught = hash(i * 37 + k, 177) < 0.35F;
                float age = simTime - (arrive + h1 * 0.6F);
                float life = (2.8F + 2.2F * h2) * (caught ? 2.2F : 1F);

                if (age <= 0F || age >= life)
                {
                    continue;
                }

                float crownAng = h3 * 6.2832F;
                float crownR = 0.5F + 1.6F * h4;
                float x0 = cx + (float) Math.cos(crownAng) * crownR;
                float z0 = cz + (float) Math.sin(crownAng) * crownR;
                float y0 = cy - 0.4F - 1.6F * h2;
                float kick = (3F + 3.5F * h1) * (1F - (float) Math.exp(-age / 0.9F)) * 2F
                    + sustained(windStr, hold, age) * (0.5F + 0.6F * h1)
                    - suction(windStr, windDecay, hold, age, suck) * 0.5F;

                if (caught)
                {
                    kick += (5F + 6F * h1) * 3F * (1F - (float) Math.exp(-age / 3F));
                }

                float swirlAmp = caught ? 1F : 0.4F;
                float lx = x0 + rx * kick + 0.5F * ambX * age * age + swirlAmp * (float) Math.sin(age * (2.5F + 2F * h3) + h4 * 6.28F);
                float lz = z0 + rz * kick + 0.5F * ambZ * age * age + swirlAmp * (float) Math.cos(age * (2.1F + 2F * h4) + h3 * 6.28F);
                float ly = y0 - (0.75F + 0.55F * h2) * (caught ? 0.45F : 1F) * age + (caught ? 0.6F : 0.3F) * (float) Math.sin(age * (3F + 2F * h1));
                float fade = Math.min(1F, (life - age) / (life * 0.3F));
                float bright = 0.75F + 0.4F * h4;

                DEFERRED_CHIP.add(new float[] {
                    lx, ly, lz, 0.3F + 0.18F * h3, (i + k) & 3,
                    tintR * bright, tintG * bright, tintB * bright, fade, light, 0F
                });
            }
        }
    }


    private static void addScatteredBirds(float simTime, Crowns crowns, int n, int treePool,
        int birdCount, double epicWx, double epicWz, int light)
    {
        for (int b = 0; b < birdCount; b++)
        {
            float h1 = hash(b, 151);
            float h2 = hash(b, 152);
            float h3 = hash(b, 153);
            float h4 = hash(b, 154);
            int i = Math.min(treePool - 1, (int) (h1 * treePool));
            float cx;
            float cy;
            float cz;

            if (i < n)
            {
                cx = crowns.pos[i * 3];
                cy = crowns.pos[i * 3 + 1];
                cz = crowns.pos[i * 3 + 2];
            }
            else
            {
                int t = (i - n) * 3;

                cx = BURST_TREES[t];
                cy = BURST_TREES[t + 1] + 5F;
                cz = BURST_TREES[t + 2];
            }

            float age = simTime - (0.12F + 0.35F * h2);
            float life = 8F;

            if (age <= 0F || age >= life)
            {
                continue;
            }

            float ang = (float) Math.atan2(cz - epicWz, cx - epicWx) + (h3 - 0.5F) * 1.4F;
            float speed = 7F + 4F * h4;
            float alt = 4.5F * (age - 1.2F * (1F - (float) Math.exp(-age / 1.2F)));
            float lx = cx + (float) Math.cos(ang) * speed * age;
            float lz = cz + (float) Math.sin(ang) * speed * age;
            float ly = cy + 0.5F + 2F * h2 + alt + 0.25F * (float) Math.sin(age * 7F + h1 * 6.28F);
            float fade = Math.min(1F, (life - age) / 2F);
            int frame = (int) (age * (9F + 3F * h3)) & 3;

            DEFERRED_BIRD.add(new float[] {
                lx, ly, lz, 0.8F + 0.35F * h4, frame,
                0.07F, 0.07F, 0.09F, 0.9F * fade, light, 0F
            });
        }
    }


    private static void addEpicenterColumn(ExplosionForm form, float simTime, Vector3f epic)
    {
        float smoke = form.smokeScale.get();

        if (smoke <= 0F)
        {
            return;
        }

        float ambX = form.windAmbientX();
        float ambZ = form.windAmbientZ();
        float colLife = form.fireDuration.get() + 8F;
        float period = 0.6F;
        int last = (int) (Math.min(simTime, colLife) / period);

        for (int k = Math.max(0, last - 14); k <= last; k++)
        {
            float spawn = k * period;
            float puffAge = simTime - spawn;
            float hp = hash(k, 9);
            float puffLife = 7F * (0.8F + 0.4F * hp);

            if (puffAge <= 0F || puffAge >= puffLife || spawn > colLife)
            {
                continue;
            }

            float u = puffAge / puffLife;
            float rise = (2.2F + 1.2F * hp) * puffAge * (1F - 0.2F * u);
            float px = epic.x + (float) Math.sin(hp * 53F + puffAge * 0.5F) * (0.6F + 1.5F * u) + 0.5F * ambX * puffAge * puffAge;
            float pz = epic.z + (float) Math.cos(hp * 29F + puffAge * 0.45F) * (0.6F + 1.5F * u) + 0.5F * ambZ * puffAge * puffAge;
            float py = epic.y + 1F + rise;
            float size = (2.2F + 1.2F * hp + 4.5F * u) * smoke;
            float alpha = 0.55F * (float) Math.pow(Math.sin(Math.PI * Math.min(u * 1.15F, 1F)), 0.6D);
            float grey = 0.38F - 0.12F * u;
            float warm = Math.max(0F, 0.3F - u);

            QUADS.add(new Quad(K_SMOKE, px, py, pz, size,
                k & 3, grey + warm * 0.6F, grey + warm * 0.3F, grey, alpha));
        }
    }


    private static void flushQuads(Matrix4f matrix, Vector3f right, Vector3f up, Vector3f toCam, Vector3f camLocal,
        int light, double ox, double oy, double oz, boolean inWorld)
    {
        for (Quad quad : QUADS)
        {
            float ddx = quad.x - camLocal.x;
            float ddy = quad.y - camLocal.y;
            float ddz = quad.z - camLocal.z;

            quad.depth = ddx * ddx + ddy * ddy + ddz * ddz;
        }

        QUADS.sort((a, b) -> Float.compare(b.depth, a.depth));

        CustomVertexConsumerProvider provider = FormUtilsClient.getProvider();

        emitKindLayer(provider, RenderLayer.getEntityTranslucentEmissive(FLAME_TEX), K_FLAME, matrix, right, up, toCam, 0xF000F0);

        if (hasKind(K_FIREBALL) && BBSRendering.isIrisShadersEnabled())
        {
            drawFireballDepthPrepass(matrix, right, up, toCam);
        }

        emitKindLayer(provider, RenderLayer.getEntityTranslucentEmissive(FIREBALL_TEX), K_FIREBALL, matrix, right, up, toCam, 0xF000F0);
        emitKindLayer(provider, RenderLayer.getEntityTranslucentEmissive(SPARK_TEX), K_SPARK, matrix, right, up, toCam, 0xF000F0);
        emitKindLayer(provider, RenderLayer.getEntityTranslucentEmissive(BOKEH_TEX), K_BOKEH, matrix, right, up, toCam, 0xF000F0);
        emitKindLayer(provider, RenderLayer.getEntityTranslucentEmissive(RING_TEX), K_RING, matrix, right, up, toCam, 0xF000F0);

        if (inWorld)
        {
            for (Quad quad : QUADS)
            {
                if (quad.kind == K_SMOKE)
                {
                    DEFERRED.add(new float[] {
                        (float) (quad.x + ox), (float) (quad.y + oy), (float) (quad.z + oz),
                        quad.size, quad.frame, quad.r, quad.g, quad.b, quad.a, light,
                        quad.flat ? 1F : 0F
                    });
                }
                else if (quad.kind == K_CHIP)
                {
                    DEFERRED_CHIP.add(new float[] {
                        (float) (quad.x + ox), (float) (quad.y + oy), (float) (quad.z + oz),
                        quad.size, quad.frame, quad.r, quad.g, quad.b, quad.a, light, 0F
                    });
                }
            }
        }
        else
        {
            emitKindLayer(provider, RenderLayer.getEntityTranslucent(SMOKE_TEX), K_SMOKE, matrix, right, up, toCam, light);
        }
    }


    private static boolean hasKind(int kind)
    {
        for (Quad quad : QUADS)
        {
            if (quad.kind == kind)
            {
                return true;
            }
        }

        return false;
    }


    private static void drawFireballDepthPrepass(Matrix4f matrix, Vector3f right, Vector3f up, Vector3f toCam)
    {
        RenderLayer depthLayer = RenderLayer.getEntityCutoutNoCull(FIREBALL_TEX);

        depthLayer.startDrawing();
        RenderSystem.colorMask(false, false, false, false);

        BufferBuilder prepass = Tessellator.getInstance().begin(
            VertexFormat.DrawMode.QUADS,
            VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);

        for (Quad quad : QUADS)
        {
            if (quad.kind == K_FIREBALL)
            {
                emit(prepass, matrix, quad, right, up, toCam, 0xF000F0);
            }
        }

        BuiltBuffer built = prepass.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        RenderSystem.colorMask(true, true, true, true);
        depthLayer.endDrawing();
    }


    private static void emitKindLayer(CustomVertexConsumerProvider provider, RenderLayer layer, int kind,
        Matrix4f matrix, Vector3f right, Vector3f up, Vector3f toCam, int light)
    {
        if (!hasKind(kind))
        {
            return;
        }

        VertexConsumer vc = provider.getBuffer(layer);

        for (Quad quad : QUADS)
        {
            if (quad.kind == kind)
            {
                emit(vc, matrix, quad, right, up, toCam, light);
            }
        }

        provider.draw();
    }


    private static void renderSparks(ExplosionForm form, float simTime, Vector3f epic, Vector3f camLocal)
    {
        int count = form.sparkCount.get();

        if (count <= 0)
        {
            return;
        }

        float size = form.sparkSize.get();
        float speed = form.sparkSpeed.get();
        float grav = form.sparkGravity.get();
        float life = form.sparkLife.get();
        float spread = form.sparkSpread.get();
        float cr = form.sparkColorR.get();
        float cg = form.sparkColorG.get();
        float cb = form.sparkColorB.get();
        float hr = Math.min(1F, cr * 0.25F + 0.75F);
        float hg = Math.min(1F, cg * 0.25F + 0.75F);
        float hb = Math.min(1F, cb * 0.25F + 0.55F);
        float drag = 0.35F;
        int sparkTotal = Math.round(count * VfxQuality.getParticleThrottle());

        for (int i = 0; i < sparkTotal; i++)
        {
            float h1 = hash(i, 201);
            float h2 = hash(i, 202);
            float h3 = hash(i, 203);
            float h4 = hash(i, 204);
            float h5 = hash(i, 205);
            float age = simTime - h1 * 0.06F;
            float sLife = life * (0.7F + 0.6F * h4);

            if (age <= 0F || age >= sLife)
            {
                continue;
            }

            float az = h5 * 6.2832F;
            float el = 1.5708F * (1F - spread * h3);
            float dx = (float) (Math.cos(az) * Math.sin(el));
            float dy = (float) Math.cos(el);
            float dz = (float) (Math.sin(az) * Math.cos(el));
            float v = speed * (0.55F + 0.9F * h2);
            float fade = (float) Math.cos(age / sLife * 1.5708F);
            float term = (1F - (float) Math.exp(-drag * age)) / drag;
            float dragFall = grav * (age - term) / drag;
            float px = epic.x + (hash(i, 206) - 0.5F) * 1.2F + dx * v * term;
            float py = epic.y + (hash(i, 207) - 0.5F) * 1.2F + 1.5F + dy * v * term - dragFall;
            float pz = epic.z + (hash(i, 208) - 0.5F) * 1.2F + dz * v * term;

            if (py < epic.y - 8F)
            {
                continue;
            }

            float e = (float) Math.exp(-drag * age);
            float vx = dx * v * e;
            float vy = dy * v * e - grav * (1F - e) / drag;
            float vz = dz * v * e;
            float ddx = px - camLocal.x;
            float ddy = py - camLocal.y;
            float ddz = pz - camLocal.z;
            float dscale = Math.min(5F, Math.max(1F, (float) Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz) / 25F));
            float baseLen = (1.4F + 1.0F * h4) * size * dscale;
            float baseW = 0.22F * size * dscale;

            QUADS.add(new Quad(K_SPARK, px, py, pz, baseLen, variant(i),
                cr * 0.95F, cg * 0.65F, cb * 0.35F, fade * 0.95F).streak(vx, vy, vz, baseW));
            QUADS.add(new Quad(K_SPARK, px, py, pz, baseLen * 0.55F, variant(i),
                hr, hg, hb, fade).streak(vx, vy, vz, baseW * 0.85F));
        }
    }


    private static int variant(int i)
    {
        return ((i * 73856093) >> 8) & 3;
    }


    public static void renderFoliageBursts(ExplosionForm form, ExplosionFoliageVAO foliage,
        float simTime, double ox, double oy, double oz, int light)
    {
        int trees = foliage.treeCount();

        if (trees <= 0 || simTime <= 0F)
        {
            return;
        }

        ensureTextures();

        float[] pivots = foliage.unitPivots();

        if (BURST_TREES.length < trees * 3)
        {
            BURST_TREES = new float[trees * 3];
        }

        for (int u = 0; u < trees; u++)
        {
            BURST_TREES[u * 3] = (float) (pivots[u * 3] + ox);
            BURST_TREES[u * 3 + 1] = (float) (pivots[u * 3 + 1] + oy);
            BURST_TREES[u * 3 + 2] = (float) (pivots[u * 3 + 2] + oz);
        }

        BURST_TREE_COUNT = trees;

        float leafScale = form.bendLeaves.get();

        if (leafScale <= 0F)
        {
            return;
        }

        emitTreeLeafShed(form, foliage, simTime, ox, oy, oz, light, trees, leafScale, pivots);
    }


    private static void emitTreeLeafShed(ExplosionForm form, ExplosionFoliageVAO foliage,
        float simTime, double ox, double oy, double oz, int light, int trees, float leafScale, float[] pivots)
    {
        Vector3f epic = form.point();
        float front = Math.max(1F, form.windFrontSpeed.get());
        float reach = Math.max(1F, form.bendRadius.get());
        float windStr = form.windStrength.get();
        float windDecay = Math.max(0.05F, form.windDecay.get());
        float suck = form.windSuction.get();
        float hold = form.windHold.get();
        float ambX = form.windAmbientX();
        float ambZ = form.windAmbientZ();
        float[] tints = foliage.treeLeafTints();

        for (int u = 0; u < trees; u++)
        {
            float px = pivots[u * 3];
            float py = pivots[u * 3 + 1];
            float pz = pivots[u * 3 + 2];
            float dx = px - epic.x;
            float dz = pz - epic.z;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            float arrive = dist / front;

            if (simTime <= arrive || simTime > arrive + 7F)
            {
                continue;
            }

            float falloff = Math.max(0F, 1.1F - dist / reach);

            if (falloff <= 0F)
            {
                continue;
            }

            int count = Math.round((6F + 7F * hash(u, 141)) * Math.min(1F, falloff) * leafScale * VfxQuality.getParticleThrottle());

            if (count <= 0)
            {
                continue;
            }

            float inv = dist > 1e-3F ? 1F / dist : 0F;
            float rx = dx * inv;
            float rz = dz * inv;
            float tintR = tints[u * 3];
            float tintG = tints[u * 3 + 1];
            float tintB = tints[u * 3 + 2];

            for (int k = 0; k < Math.min(count, 14); k++)
            {
                float h1 = hash(u * 31 + k, 142);
                float h2 = hash(u * 31 + k, 143);
                float h3 = hash(u * 31 + k, 144);
                float h4 = hash(u * 31 + k, 145);
                boolean caught = hash(u * 31 + k, 146) < 0.35F;
                float age = simTime - (arrive + h1 * 0.6F);
                float life = (2.8F + 2.2F * h2) * (caught ? 2.2F : 1F);

                if (age <= 0F || age >= life)
                {
                    continue;
                }

                float crownAng = h3 * 6.2832F;
                float crownR = 0.6F + 1.8F * h4;
                float x0 = px + (float) Math.cos(crownAng) * crownR;
                float z0 = pz + (float) Math.sin(crownAng) * crownR;
                float y0 = py + 3.2F + 2.6F * h2;
                float kick = (3F + 3.5F * h1) * (1F - (float) Math.exp(-age / 0.9F)) * 2F
                    + sustained(windStr, hold, age) * (0.5F + 0.6F * h1)
                    - suction(windStr, windDecay, hold, age, suck) * 0.5F;

                if (caught)
                {
                    kick += (5F + 6F * h1) * 3F * (1F - (float) Math.exp(-age / 3F));
                }

                float swirlAmp = caught ? 1F : 0.4F;
                float lx = x0 + rx * kick + 0.5F * ambX * age * age + swirlAmp * (float) Math.sin(age * (2.5F + 2F * h3) + h4 * 6.28F);
                float lz = z0 + rz * kick + 0.5F * ambZ * age * age + swirlAmp * (float) Math.cos(age * (2.1F + 2F * h4) + h3 * 6.28F);
                float ly = y0 - (0.75F + 0.55F * h2) * (caught ? 0.45F : 1F) * age + (caught ? 0.6F : 0.3F) * (float) Math.sin(age * (3F + 2F * h1));
                float fade = Math.min(1F, (life - age) / (life * 0.3F));
                float bright = 0.75F + 0.4F * h4;

                DEFERRED_CHIP.add(new float[] {
                    (float) (lx + ox), (float) (ly + oy), (float) (lz + oz),
                    0.3F + 0.18F * h3, (u + k) & 3,
                    tintR * bright, tintG * bright, tintB * bright, fade, light, 0F
                });
            }
        }
    }


    private static final class Crowns
    {
        int count;
        float[] pos;
        float[] color;
        float[] dist;
        boolean provisional;
        long scanTime;
    }


    private static Crowns crowns(ClientWorld world, double ex, double ez, float reach, float skipRadius)
    {
        long key = ((long) Math.floor(ex / 4D) * 341873128712L) ^ ((long) Math.floor(ez / 4D) * 132897987541L)
            ^ ((long) reach << 20) ^ (long) skipRadius;
        Crowns cached = CROWNS.get(key);
        long now = System.currentTimeMillis();

        if (cached != null && (!cached.provisional || now - cached.scanTime < 4000L))
        {
            return cached;
        }

        Crowns crowns = scanWorldCrowns(world, ex, ez, reach, skipRadius, now);

        CROWNS.put(key, crowns);

        while (CROWNS.size() > 4)
        {
            CROWNS.remove(CROWNS.entrySet().iterator().next().getKey());
        }

        return crowns;
    }


    private static Crowns scanWorldCrowns(ClientWorld world, double ex, double ez, float reach, float skipRadius, long now)
    {
        Crowns crowns = new Crowns();

        crowns.scanTime = now;

        int r = (int) reach;
        int step = Math.max(6, r / 40);
        List<float[]> found = new ArrayList<>();
        BlockPos.Mutable pos = new BlockPos.Mutable();
        MinecraftClient mc = MinecraftClient.getInstance();
        int unloaded = 0;
        int total = 0;

        for (int gx = -r; gx <= r; gx += step)
        {
            for (int gz = -r; gz <= r; gz += step)
            {
                if (gx * gx + gz * gz > r * r)
                {
                    continue;
                }

                int wx = (int) Math.floor(ex + gx + (hash(gx * 7349 + gz * 131, 161) - 0.5F) * step);
                int wz = (int) Math.floor(ez + gz + (hash(gx * 131 + gz * 7349, 162) - 0.5F) * step);

                total++;

                if (!world.getChunkManager().isChunkLoaded(wx >> 4, wz >> 4))
                {
                    unloaded++;

                    continue;
                }

                int top = world.getTopY(Heightmap.Type.MOTION_BLOCKING, wx, wz);

                if (top <= world.getBottomY() + 1)
                {
                    continue;
                }

                pos.set(wx, top - 1, wz);

                BlockState state = world.getBlockState(pos);

                if (!state.isIn(BlockTags.LEAVES))
                {
                    continue;
                }

                double ddx = wx + 0.5D - ex;
                double ddz = wz + 0.5D - ez;
                double d = Math.sqrt(ddx * ddx + ddz * ddz);

                if (skipRadius > 0F && d < skipRadius)
                {
                    continue;
                }

                int col = mc.getBlockColors().getColor(state, world, pos, 0);
                float lr = col == -1 ? 0.35F : ((col >> 16) & 0xFF) / 255F;
                float lg = col == -1 ? 0.55F : ((col >> 8) & 0xFF) / 255F;
                float lb = col == -1 ? 0.22F : (col & 0xFF) / 255F;

                found.add(new float[] {wx + 0.5F, top - 0.5F, wz + 0.5F, lr, lg, lb, (float) d});
            }
        }

        crowns.count = found.size();
        crowns.pos = new float[crowns.count * 3];
        crowns.color = new float[crowns.count * 3];
        crowns.dist = new float[crowns.count];

        for (int i = 0; i < crowns.count; i++)
        {
            float[] f = found.get(i);

            crowns.pos[i * 3] = f[0];
            crowns.pos[i * 3 + 1] = f[1];
            crowns.pos[i * 3 + 2] = f[2];
            crowns.color[i * 3] = f[3];
            crowns.color[i * 3 + 1] = f[4];
            crowns.color[i * 3 + 2] = f[5];
            crowns.dist[i] = f[6];
        }

        crowns.provisional = unloaded > total / 10;
        System.out.println("[bbsvfx] world crown scan: " + crowns.count + " crowns (step " + step
            + (crowns.provisional ? ", provisional)" : ")"));

        return crowns;
    }


    public static void drawDeferred(WorldRenderContext context)
    {
        if (DEFERRED.isEmpty() && DEFERRED_CHIP.isEmpty() && DEFERRED_BIRD.isEmpty())
        {
            return;
        }

        ensureTextures();

        MinecraftClient mc = MinecraftClient.getInstance();
        Vec3d cam = context.camera().getPos();
        Quaternionf camRot = context.camera().getRotation();
        Vector3f right = camRot.transform(new Vector3f(1F, 0F, 0F));
        Vector3f up = camRot.transform(new Vector3f(0F, 1F, 0F));
        Matrix4f mat = context.matrixStack() != null
            ? new Matrix4f(context.matrixStack().peek().getPositionMatrix())
            : new Matrix4f(context.positionMatrix());

        mat.translate((float) -cam.x, (float) -cam.y, (float) -cam.z);

        RenderSystem.setShader(GameRenderer::getParticleProgram);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        mc.gameRenderer.getLightmapTextureManager().enable();

        drawDeferredBatch(DEFERRED_CHIP, DEBRIS_TEX, mat, cam, right, up);
        drawDeferredBatch(DEFERRED, SMOKE_TEX, mat, cam, right, up);
        drawDeferredBatch(DEFERRED_BIRD, BIRD_TEX, mat, cam, right, up);

        mc.gameRenderer.getLightmapTextureManager().disable();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }


    private static void drawDeferredBatch(List<float[]> list, Identifier texture, Matrix4f mat,
        Vec3d cam, Vector3f right, Vector3f up)
    {
        if (list.isEmpty())
        {
            return;
        }

        list.sort((a, b) -> Float.compare(
            sq(b[0] - (float) cam.x) + sq(b[1] - (float) cam.y) + sq(b[2] - (float) cam.z),
            sq(a[0] - (float) cam.x) + sq(a[1] - (float) cam.y) + sq(a[2] - (float) cam.z)));

        RenderSystem.setShaderTexture(0, texture);

        BufferBuilder builder = Tessellator.getInstance().begin(
            VertexFormat.DrawMode.QUADS,
            VertexFormats.POSITION_TEXTURE_COLOR_LIGHT);

        for (float[] q : list)
        {
            emitDeferredQuad(builder, mat, cam, right, up, q);
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        list.clear();
    }


    private static void emitDeferredQuad(BufferBuilder builder, Matrix4f mat, Vec3d cam,
        Vector3f right, Vector3f up, float[] q)
    {
        float half = q[3] * 0.5F;
        int frame = (int) q[4];
        float u0 = (frame & 1) * 0.5F;
        float v0 = (frame >> 1) * 0.5F;
        int lightPacked = (int) q[9];
        boolean flat = q.length > 10 && q[10] > 0.5F;
        boolean streak = q.length > 14 && q[14] > 0F;
        float srx = 0F;
        float sry = 0F;
        float srz = 0F;
        float sux = 0F;
        float suy = 0F;
        float suz = 0F;

        if (streak)
        {
            srx = q[11] * q[3];
            sry = q[12] * q[3];
            srz = q[13] * q[3];

            float tx = q[0] - (float) cam.x;
            float ty = q[1] - (float) cam.y;
            float tz = q[2] - (float) cam.z;
            float cx = q[12] * tz - q[13] * ty;
            float cy = q[13] * tx - q[11] * tz;
            float cz = q[11] * ty - q[12] * tx;
            float cl = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);

            if (cl < 1e-4F)
            {
                cx = up.x;
                cy = up.y;
                cz = up.z;
                cl = 1F;
            }

            sux = cx / cl * q[14];
            suy = cy / cl * q[14];
            suz = cz / cl * q[14];
        }

        for (int c = 0; c < 4; c++)
        {
            float sx = (c == 0 || c == 3) ? -half : half;
            float sy = (c < 2) ? half : -half;
            float x;
            float y;
            float z;

            if (streak)
            {
                float fs = (c == 0 || c == 3) ? -1F : 1F;
                float fu = (c < 2) ? 1F : -1F;

                x = q[0] + srx * fs + sux * fu;
                y = q[1] + sry * fs + suy * fu;
                z = q[2] + srz * fs + suz * fu;
            }
            else if (flat)
            {
                x = q[0] + sx;
                y = q[1];
                z = q[2] + sy;
            }
            else
            {
                x = q[0] + right.x * sx + up.x * sy;
                y = q[1] + right.y * sx + up.y * sy;
                z = q[2] + right.z * sx + up.z * sy;
            }

            float u = (c == 0 || c == 3) ? u0 : u0 + 0.5F;
            float v = (c < 2) ? v0 : v0 + 0.5F;

            builder.vertex(mat, x, y, z).texture(u, v).color(q[5], q[6], q[7], q[8]).light(lightPacked);
        }
    }


    private static float sq(float v)
    {
        return v * v;
    }


    private static void emit(VertexConsumer vc, Matrix4f matrix, Quad quad, Vector3f right, Vector3f up, Vector3f normal, int light)
    {
        float u0 = (quad.frame & 1) * 0.5F;
        float v0 = (quad.frame >> 1) * 0.5F;
        float u1 = u0 + 0.5F;
        float v1 = v0 + 0.5F;
        float rx;
        float ry;
        float rz;
        float ux;
        float uy;
        float uz;

        if (quad.flat)
        {
            float half = quad.size * 0.5F;

            rx = half;
            ry = 0F;
            rz = 0F;
            ux = 0F;
            uy = 0F;
            uz = half;
        }
        else if (quad.w > 0F)
        {
            rx = quad.ax * quad.size;
            ry = quad.ay * quad.size;
            rz = quad.az * quad.size;

            float cx = quad.ay * normal.z - quad.az * normal.y;
            float cy = quad.az * normal.x - quad.ax * normal.z;
            float cz = quad.ax * normal.y - quad.ay * normal.x;
            float cl = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);

            if (cl < 1e-4F)
            {
                cx = up.x;
                cy = up.y;
                cz = up.z;
                cl = 1F;
            }

            ux = cx / cl * quad.w;
            uy = cy / cl * quad.w;
            uz = cz / cl * quad.w;
        }
        else
        {
            float half = quad.size * 0.5F;

            rx = right.x * half;
            ry = right.y * half;
            rz = right.z * half;
            ux = up.x * half;
            uy = up.y * half;
            uz = up.z * half;
        }

        for (int c = 0; c < 4; c++)
        {
            float fs = (c == 0 || c == 3) ? -1F : 1F;
            float fu = (c < 2) ? 1F : -1F;
            float x = quad.x + rx * fs + ux * fu;
            float y = quad.y + ry * fs + uy * fu;
            float z = quad.z + rz * fs + uz * fu;
            float u = (c == 0 || c == 3) ? u0 : u1;
            float v = (c < 2) ? v0 : v1;

            vc.vertex(matrix, x, y, z).color(quad.r, quad.g, quad.b, quad.a)
                .texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(normal.x, normal.y, normal.z);
        }
    }


    private static float windX(float dx, float dist, float str, float decay, float hold, float front, float t, float amb, float sinceIgnite, float suck)
    {
        float kick = frontKick(dist, str, decay, front, sinceIgnite) + sustained(str, hold, sinceIgnite)
            - suction(str, decay, hold, sinceIgnite, suck);

        return (dist > 1e-3F ? dx / dist : 0F) * kick + 0.5F * amb * t * t;
    }


    private static float windZ(float dz, float dist, float str, float decay, float hold, float front, float t, float amb, float sinceIgnite, float suck)
    {
        float kick = frontKick(dist, str, decay, front, sinceIgnite) + sustained(str, hold, sinceIgnite)
            - suction(str, decay, hold, sinceIgnite, suck);

        return (dist > 1e-3F ? dz / dist : 0F) * kick + 0.5F * amb * t * t;
    }


    private static float frontKick(float dist, float str, float decay, float front, float t)
    {
        if (str == 0F || t <= 0F)
        {
            return 0F;
        }

        return str * decay * (t - decay * (1F - (float) Math.exp(-t / decay))) * 0.35F;
    }


    private static float sustained(float str, float hold, float t)
    {
        if (hold <= 0.05F || str == 0F || t <= 0F)
        {
            return 0F;
        }

        return 0.35F * str * hold * (1F - (float) Math.exp(-t / hold));
    }


    private static float suction(float str, float decay, float hold, float sinceFront, float suck)
    {
        float u = sinceFront - (1.4F * decay + 0.8F * hold);

        if (suck <= 0F || str == 0F || u <= 0F)
        {
            return 0F;
        }

        float tau = 1.3F * decay + 0.3F * hold;
        float vs = 0.5F * str * decay * suck;

        return vs * 2.71828F * (tau - (u + tau) * (float) Math.exp(-u / tau));
    }


    private static float[] sites(ExplosionForm form, List<DestructionBlock> allBlocks, long contentKey, int count)
    {
        Vector3f epic = form.point();
        long key = contentKey * 31 + count;

        key = key * 31 + Float.floatToIntBits(epic.x);
        key = key * 31 + Float.floatToIntBits(epic.y);
        key = key * 31 + Float.floatToIntBits(epic.z);

        float[] cached = SITES.get(key);

        if (cached != null)
        {
            return cached;
        }

        int n = allBlocks.size();
        long[] keys = new long[n];

        for (int i = 0; i < n; i++)
        {
            DestructionBlock block = allBlocks.get(i);
            float dx = block.x.get() + 0.5F - epic.x;
            float dy = block.y.get() + 0.5F - epic.y;
            float dz = block.z.get() + 0.5F - epic.z;

            keys[i] = ((long) Float.floatToIntBits(dx * dx + dy * dy + dz * dz) << 20) | i;
        }

        Arrays.sort(keys);

        int take = Math.min(count, n);
        float[] sites = new float[take * 3];

        for (int k = 0; k < take; k++)
        {
            DestructionBlock block = allBlocks.get((int) (keys[k] & 0xFFFFF));

            sites[k * 3] = block.x.get();
            sites[k * 3 + 1] = block.y.get();
            sites[k * 3 + 2] = block.z.get();
        }

        SITES.put(key, sites);

        while (SITES.size() > 4)
        {
            SITES.remove(SITES.entrySet().iterator().next().getKey());
        }

        return sites;
    }


    private static float hash(int i, int salt)
    {
        int x = (i ^ 0x9e3779b9) * 0x85ebca6b + salt * 0x165667b1;

        x ^= x >>> 13;
        x *= 0x27d4eb2d;
        x ^= x >>> 15;

        return (x & 0xFFFF) / (float) 0xFFFF;
    }


    private static void ensureTextures()
    {
        if (texturesReady)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        mc.getTextureManager().registerTexture(FLAME_TEX, new NativeImageBackedTexture(buildFlameAtlas()));
        mc.getTextureManager().registerTexture(SMOKE_TEX, new NativeImageBackedTexture(buildSmokeAtlas()));
        mc.getTextureManager().registerTexture(FIREBALL_TEX, new NativeImageBackedTexture(buildFireballAtlas()));
        mc.getTextureManager().registerTexture(SPARK_TEX, new NativeImageBackedTexture(buildSparkAtlas()));
        mc.getTextureManager().registerTexture(BOKEH_TEX, new NativeImageBackedTexture(buildBokehAtlas()));
        mc.getTextureManager().registerTexture(RING_TEX, new NativeImageBackedTexture(buildRingAtlas()));
        mc.getTextureManager().registerTexture(DEBRIS_TEX, new NativeImageBackedTexture(buildDebrisAtlas()));
        mc.getTextureManager().registerTexture(BIRD_TEX, new NativeImageBackedTexture(buildBirdAtlas()));
        texturesReady = true;
    }


    private static NativeImage buildFlameAtlas()
    {
        NativeImage flame = new NativeImage(128, 128, false);

        for (int frame = 0; frame < 4; frame++)
        {
            int ox = (frame & 1) * 64;
            int oy = (frame >> 1) * 64;

            for (int y = 0; y < 64; y++)
            {
                for (int x = 0; x < 64; x++)
                {
                    float yn = (56F - y) / 48F;
                    float body = yn < 0F ? 0F : 1F - yn;
                    float width = 0.55F * (float) Math.pow(body, 0.65D) + 0.06F;
                    float d = Math.abs((x - 32F) / 30F) / Math.max(width, 1e-3F);
                    float core = 1F - d * d - Math.max(0F, yn) * Math.max(0F, yn) * 0.55F;

                    core -= noise(x * 0.11F + frame * 17F, y * 0.13F - frame * 9F) * 0.4F
                        + noise(x * 0.27F + frame * 31F, y * 0.31F - frame * 13F) * 0.22F;

                    if (core <= 0F || yn < 0F)
                    {
                        flame.setColor(ox + x, oy + y, 0);

                        continue;
                    }

                    float i = Math.min(1F, core * 1.6F);
                    int g = (int) (255 * Math.min(1F, 0.15F + i * 0.80F));
                    int b = (int) (255 * Math.max(0F, i * 1.9F - 1.10F));
                    int a = (int) (255 * Math.min(1F, core * 2.2F));

                    flame.setColor(ox + x, oy + y, a << 24 | b << 16 | g << 8 | 255);
                }
            }
        }

        return flame;
    }


    private static NativeImage buildSmokeAtlas()
    {
        NativeImage smoke = new NativeImage(128, 128, false);

        for (int variant = 0; variant < 4; variant++)
        {
            int ox = (variant & 1) * 64;
            int oy = (variant >> 1) * 64;

            for (int y = 0; y < 64; y++)
            {
                for (int x = 0; x < 64; x++)
                {
                    float dxn = (x - 32F) / 30F;
                    float dyn = (y - 32F) / 30F;
                    float r2 = dxn * dxn + dyn * dyn;
                    float n = noise(x * 0.09F + variant * 23F, y * 0.09F + variant * 41F);
                    float a = (float) Math.pow(Math.max(0F, 1F - r2), 1.6D) * (0.62F + 0.38F * n);

                    if (a < 0.4F && cell(x * 7 + variant * 131, y * 13) > a / 0.4F)
                    {
                        a = 0F;
                    }

                    smoke.setColor(ox + x, oy + y, a <= 0.01F ? 0 : ((int) (255 * Math.min(1F, a)) << 24 | 0xFFFFFF));
                }
            }
        }

        return smoke;
    }


    private static NativeImage buildFireballAtlas()
    {
        NativeImage fireball = new NativeImage(128, 128, false);

        for (int variant = 0; variant < 4; variant++)
        {
            int ox = (variant & 1) * 64;
            int oy = (variant >> 1) * 64;
            float o1 = (hash(variant, 61) - 0.5F) * 14F;
            float o2 = (hash(variant, 62) - 0.5F) * 20F;
            float o3 = (hash(variant, 63) - 0.5F) * 26F;

            for (int y = 0; y < 64; y++)
            {
                for (int x = 0; x < 64; x++)
                {
                    float d = flameBlob(x, y, 32F, 44F, 21F);

                    d = Math.max(d, flameBlob(x, y, 32F + o1, 31F, 13.5F));
                    d = Math.max(d, flameBlob(x, y, 32F + o2, 19F, 8F));
                    d = Math.max(d, flameBlob(x, y, 32F + o3, 37F, 10F));
                    d *= 0.55F + 0.45F * noise(x * 0.11F + variant * 37F, y * 0.11F + variant * 53F);
                    d -= noise(x * 0.29F + variant * 57F, y * 0.31F + variant * 13F) * 0.22F;

                    if (d < 0.35F && cell(x * 11 + variant * 71, y * 17) > d / 0.35F)
                    {
                        d = 0F;
                    }

                    if (d <= 0.02F)
                    {
                        fireball.setColor(ox + x, oy + y, 0);

                        continue;
                    }

                    float r;
                    float g;
                    float b;

                    if (d > 0.7F)
                    {
                        float t = Math.min(1F, (d - 0.7F) / 0.3F);

                        r = 1F;
                        g = 0.55F + 0.40F * t;
                        b = 0.15F + 0.65F * t;
                    }
                    else if (d > 0.4F)
                    {
                        float t = (d - 0.4F) / 0.3F;

                        r = 0.5F + 0.5F * t;
                        g = 0.10F + 0.45F * t;
                        b = 0.02F + 0.13F * t;
                    }
                    else
                    {
                        float t = d / 0.4F;

                        r = 0.22F + 0.28F * t;
                        g = 0.04F + 0.06F * t;
                        b = 0.01F + 0.01F * t;
                    }

                    int alpha = (int) (255 * Math.min(1F, d * 2.4F));

                    fireball.setColor(ox + x, oy + y, alpha << 24 | (int) (b * 255) << 16 | (int) (g * 255) << 8 | (int) (r * 255));
                }
            }
        }

        return fireball;
    }


    private static NativeImage buildSparkAtlas()
    {
        NativeImage spark = new NativeImage(128, 128, false);

        for (int variant = 0; variant < 4; variant++)
        {
            int ox = (variant & 1) * 64;
            int oy = (variant >> 1) * 64;
            float lean = (hash(variant, 71) - 0.5F) * 6F;

            for (int y = 0; y < 64; y++)
            {
                for (int x = 0; x < 64; x++)
                {
                    float yn = 1F - (y + 0.5F) / 64F;
                    float rr = Math.abs((x + lean * (yn - 0.5F) - 31.5F) / 30F);
                    float width = 0.10F + 0.12F * yn;
                    float a = Math.max(0F, 1F - rr / width) * (float) Math.pow(yn, 0.35D);

                    if (a <= 0.01F)
                    {
                        spark.setColor(ox + x, oy + y, 0);

                        continue;
                    }

                    float core = Math.min(1F, a * 3F);
                    float g = 0.50F + 0.50F * core;
                    float b = 0.15F + 0.45F * core * core - (1F - yn) * 0.20F;
                    int alpha = (int) (255 * Math.min(1F, a * 2.5F));

                    spark.setColor(ox + x, oy + y, alpha << 24 | (int) (Math.max(0F, b) * 255) << 16 | (int) (g * 255) << 8 | 255);
                }
            }
        }

        return spark;
    }


    private static NativeImage buildBokehAtlas()
    {
        NativeImage bokeh = new NativeImage(128, 128, false);

        for (int variant = 0; variant < 4; variant++)
        {
            int bx0 = (variant & 1) * 64;
            int by0 = (variant >> 1) * 64;
            float ring = variant == 1 || variant == 2 ? 0.35F : 0F;

            for (int y = 0; y < 64; y++)
            {
                for (int x = 0; x < 64; x++)
                {
                    float dx = (x - 31.5F) / 30F;
                    float dy = (y - 31.5F) / 30F;
                    float rr = (float) Math.sqrt(dx * dx + dy * dy);

                    if (rr >= 1F)
                    {
                        bokeh.setColor(bx0 + x, by0 + y, 0);

                        continue;
                    }

                    float core = (1F - rr) * (1F - rr);
                    float rim = ring * Math.max(0F, 1F - Math.abs(rr - 0.78F) / 0.16F);
                    float a = Math.min(1F, core * 0.9F + rim * 0.5F);
                    float cg = 0.68F + 0.3F * core;
                    float cb = 0.34F + 0.5F * core;

                    bokeh.setColor(bx0 + x, by0 + y, (int) (255 * a) << 24 | (int) (cb * 255) << 16 | (int) (cg * 255) << 8 | 255);
                }
            }
        }

        return bokeh;
    }


    private static NativeImage buildRingAtlas()
    {
        NativeImage ring = new NativeImage(128, 128, false);

        for (int variant = 0; variant < 4; variant++)
        {
            int ox = (variant & 1) * 64;
            int oy = (variant >> 1) * 64;

            for (int y = 0; y < 64; y++)
            {
                for (int x = 0; x < 64; x++)
                {
                    float dxn = (x + 0.5F - 32F) / 31F;
                    float dyn = (y + 0.5F - 32F) / 31F;
                    float r = (float) Math.sqrt(dxn * dxn + dyn * dyn);
                    float band = 1F - Math.abs(r - 0.8F) / 0.14F;

                    if (band <= 0F || r > 0.98F)
                    {
                        ring.setColor(ox + x, oy + y, 0);

                        continue;
                    }

                    float a = band * (0.65F + 0.35F * noise(x * 0.2F + variant * 29F, y * 0.2F + variant * 47F));

                    if (a < 0.35F && cell(x * 5 + variant * 97, y * 9) > a / 0.35F)
                    {
                        a = 0F;
                    }

                    ring.setColor(ox + x, oy + y, (int) (255 * Math.min(1F, a * 1.4F)) << 24 | 0xFFFFFF);
                }
            }
        }

        return ring;
    }


    private static NativeImage buildDebrisAtlas()
    {
        NativeImage debris = new NativeImage(64, 64, false);

        for (int variant = 0; variant < 4; variant++)
        {
            int ox = (variant & 1) * 32;
            int oy = (variant >> 1) * 32;

            for (int y = 0; y < 32; y++)
            {
                for (int x = 0; x < 32; x++)
                {
                    float dxn = (x + 0.5F - 16F) / 13F;
                    float dyn = (y + 0.5F - 16F) / 13F;
                    float angle = (float) Math.atan2(dyn, dxn);
                    float edge = 0.55F + 0.35F * noise(
                        (float) Math.cos(angle) * 2.3F + variant * 19F,
                        (float) Math.sin(angle) * 2.3F + variant * 31F);
                    float r = (float) Math.sqrt(dxn * dxn + dyn * dyn);

                    if (r > edge)
                    {
                        debris.setColor(ox + x, oy + y, 0);

                        continue;
                    }

                    int c = (int) (255 * (0.82F + 0.18F * (1F - r / edge)));

                    debris.setColor(ox + x, oy + y, 0xFF << 24 | c << 16 | c << 8 | c);
                }
            }
        }

        return debris;
    }


    private static NativeImage buildBirdAtlas()
    {
        NativeImage bird = new NativeImage(128, 128, false);
        float[] lifts = {14F, 3F, -10F, 3F};

        for (int frame = 0; frame < 4; frame++)
        {
            int ox = (frame & 1) * 64;
            int oy = (frame >> 1) * 64;
            float lift = lifts[frame];

            for (int y = 0; y < 64; y++)
            {
                for (int x = 0; x < 64; x++)
                {
                    float dx = x + 0.5F - 32F;
                    float dy = y + 0.5F - 34F;
                    float a = 0F;
                    float bodyD = (dx * dx) / (4.5F * 4.5F) + (dy * dy) / (2.6F * 2.6F);

                    if (bodyD < 1F)
                    {
                        a = 1F;
                    }
                    else
                    {
                        float span = Math.abs(dx) / 24F;

                        if (span <= 1F)
                        {
                            float wingY = -lift * (float) Math.pow(span, 0.85D) + 4F * span * span;
                            float thick = 3.2F - 2.2F * span;

                            if (Math.abs(dy - wingY) < thick)
                            {
                                a = 1F;
                            }
                        }
                    }

                    bird.setColor(ox + x, oy + y, a > 0F ? 0xFFFFFFFF : 0);
                }
            }
        }

        return bird;
    }


    private static float flameBlob(int x, int y, float cx, float cy, float r)
    {
        float dx = (x - cx) / r;
        float dy = (y - cy) / r;

        return Math.max(0F, 1F - (dx * dx + dy * dy));
    }


    private static float noise(float x, float y)
    {
        return valueNoise(x, y) * 0.65F + valueNoise(x * 2.3F + 71F, y * 2.3F - 37F) * 0.35F;
    }


    private static float valueNoise(float x, float y)
    {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        float fx = x - x0;
        float fy = y - y0;

        fx = fx * fx * (3F - 2F * fx);
        fy = fy * fy * (3F - 2F * fy);

        float a = cell(x0, y0);
        float b = cell(x0 + 1, y0);
        float c = cell(x0, y0 + 1);
        float d = cell(x0 + 1, y0 + 1);

        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }


    private static float cell(int x, int y)
    {
        int h = x * 374761393 + y * 668265263;

        h = (h ^ (h >> 13)) * 1274126177;

        return ((h ^ (h >> 16)) & 0xFFFF) / (float) 0xFFFF;
    }


    private static final class Quad
    {
        final int kind;
        final float x;
        final float y;
        final float z;
        final float size;
        final int frame;
        final float r;
        final float g;
        final float b;
        final float a;
        float ax;
        float ay;
        float az;
        float w;
        boolean flat;
        float depth;


        Quad(int kind, float x, float y, float z, float size, int frame, float r, float g, float b, float a)
        {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.z = z;
            this.size = size;
            this.frame = frame;
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
        }


        Quad streak(float ax, float ay, float az, float w)
        {
            float len = (float) Math.sqrt(ax * ax + ay * ay + az * az);

            if (len > 1e-4F)
            {
                this.ax = ax / len;
                this.ay = ay / len;
                this.az = az / len;
                this.w = w;
            }

            return this;
        }


        Quad flat()
        {
            this.flat = true;

            return this;
        }
    }
}
