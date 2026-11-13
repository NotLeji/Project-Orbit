package mchorse.bbs_mod.forms.renderers.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrays;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.DestructionBlock;
import mchorse.bbs_mod.forms.forms.DestructionBoxForm;
import mchorse.bbs_mod.forms.forms.ExplosionForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.utils.FormColorBlend;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.vfx.VfxQuality;
import mchorse.bbs_mod.vfx.destruction.DestructionBallisticVAO;
import mchorse.bbs_mod.vfx.destruction.DestructionBlockDraw;
import mchorse.bbs_mod.vfx.destruction.DestructionCapture;
import mchorse.bbs_mod.vfx.destruction.DestructionPhysVAO;
import mchorse.bbs_mod.vfx.destruction.DestructionPhysics;
import mchorse.bbs_mod.vfx.destruction.DestructionSectorDraw;
import mchorse.bbs_mod.vfx.destruction.DestructionShader;
import mchorse.bbs_mod.vfx.destruction.DestructionStaticVAO;
import mchorse.bbs_mod.vfx.destruction.DestructionVAO;
import mchorse.bbs_mod.vfx.destruction.ExplosionFoliageVAO;
import mchorse.bbs_mod.vfx.destruction.ExplosionFx;
import mchorse.bbs_mod.vfx.smear.SmearReplayState;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.EmptyBlockView;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders {@link DestructionBoxForm} and {@link ExplosionForm} via GPU shatter VAO, batched CPU
 * shatter fallback under Iris, or baked NVIDIA PhysX 5 rigid-body + ballistic LOD debris.
 */
public class DestructionBoxFormRenderer extends FormRenderer<DestructionBoxForm>
{
    public static boolean USE_GPU = true;

    public static final int PHYS_STATUS_NONE = 0;
    public static final int PHYS_STATUS_UNAVAILABLE = 1;
    public static final int PHYS_STATUS_BAKING = 2;
    public static final int PHYS_STATUS_BAKING_PREVIOUS = 3;
    public static final int PHYS_STATUS_READY = 4;

    private static final int BAKE_LOGIC_VERSION = 6;
    private static final int MAX_WORLD_COLLIDERS = 60000;
    private static final Map<BlockState, Boolean> OCCLUDES = new HashMap<>();
    private static final Map<BlockState, Integer> STATE_IDS = new IdentityHashMap<>();

    private final DestructionVAO vao = new DestructionVAO();
    private List<DestructionBlock> vaoList;
    private int vaoSize = -1;
    private int vaoSeed = Integer.MIN_VALUE;

    private final BlockForm blockForm = new BlockForm();
    private final Color color = new Color();
    private final Vector3f scratch = new Vector3f();

    private final Long2IntOpenHashMap posToIndex = new Long2IntOpenHashMap();
    private boolean[] occludes = new boolean[0];
    private float[] progress = new float[0];
    private List<DestructionBlock> cachedList;
    private int cachedSize = -1;

    private long physContentHash;
    private List<DestructionBlock> physContentList;
    private int physContentSize = -1;

    private DestructionBoxForm physSrc;

    public int physStatus = PHYS_STATUS_NONE;
    public int physStatusUnits;
    public int physStatusSteps;
    public float physStatusDuration;

    private List<DestructionBlock> tierAList;
    private int[] tierCIdx;
    private float tierMinY;
    private List<DestructionBlock> tierSrcList;
    private int tierSrcSize = -1;
    private int tierSrcCap;
    private float tierPx;
    private float tierPy;
    private float tierPz;

    private long physWantKey;
    private long physWantSince = -1L;
    private DestructionPhysics.Bake physLast;
    private float[] physPose = new float[0];
    private boolean[] physUnitMoved = new boolean[0];
    private final Quaternionf physRot = new Quaternionf();

    private DestructionPhysics.Bake fxBake;
    private int[] fxFirstUnit;

    private List<DestructionBlock> lightBoundsList;
    private int lightBoundsSize = -1;
    private final Vector3f lightSample = new Vector3f();


    public DestructionBoxFormRenderer(DestructionBoxForm form)
    {
        super(form);

        this.posToIndex.defaultReturnValue(-1);
    }


    private DestructionBoxForm physSourceForm(FormRenderingContext context)
    {
        if (context.entity != null && SmearReplayState.has(context.entity)
            && SmearReplayState.replay.form.get() instanceof DestructionBoxForm original)
        {
            return original;
        }

        return this.form;
    }


    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {}


    @Override
    protected void render3D(FormRenderingContext context)
    {
        if (context.stencilMap != null)
        {
            return;
        }

        List<DestructionBlock> blocks = this.form.blocks.getAllTyped();

        if (blocks.isEmpty())
        {
            return;
        }

        if (context.type != FormRenderType.PREVIEW && context.entity != null)
        {
            MinecraftClient mc = MinecraftClient.getInstance();

            if (mc.world != null)
            {
                Vector3f bounds = this.localBoundsCenterTop(blocks);
                Vector3f ft = this.form.transform.get().translate;
                BlockPos sample = BlockPos.ofFloored(
                    context.entity.getX() + ft.x + bounds.x,
                    context.entity.getY() + ft.y + bounds.y,
                    context.entity.getZ() + ft.z + bounds.z);

                context.light = WorldRenderer.getLightmapCoordinates(mc.world, sample);
            }
        }

        if (this.physSourceForm(context).physicsMode.get() && this.renderPhysics(context, blocks))
        {
            return;
        }

        if (USE_GPU && DestructionShader.PROGRAM != null && !BBSRendering.isIrisShadersEnabled())
        {
            this.renderGpu(context, blocks);

            return;
        }

        this.renderParametricCpu(context, blocks);
    }


    private void renderParametricCpu(FormRenderingContext context, List<DestructionBlock> blocks)
    {
        this.ensureOcclusionCache(blocks);

        Vector3f center = this.form.center();
        Vector3f point = this.form.point();
        float maxDist = this.form.maxDistanceToPoint(point);
        MatrixStack stack = context.stack;

        for (int i = 0; i < blocks.size(); i++)
        {
            DestructionBlock block = blocks.get(i);

            this.scratch.set(block.x.get(), block.y.get(), block.z.get());
            this.progress[i] = this.form.localProgress(this.scratch, point, maxDist);
        }

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        this.color.set(context.color);
        FormColorBlend.blend(this.color, this.blockForm.color.get());
        consumers.setSubstitute(BBSRendering.getColorConsumer(this.color));
        CustomVertexConsumerProvider.hijackVertexFormat((l) -> RenderSystem.enableBlend());

        int light = context.light;
        int overlay = context.overlay;

        for (int i = 0; i < blocks.size(); i++)
        {
            DestructionBlock block = blocks.get(i);
            int bx = block.x.get();
            int by = block.y.get();
            int bz = block.z.get();

            if (this.progress[i] == 0F && this.isHidden(bx, by, bz))
            {
                continue;
            }

            this.scratch.set(bx, by, bz);

            Vector3f p = this.form.displacedPosition(i, this.scratch, center, point, this.progress[i]);
            boolean shattered = this.progress[i] > 0F;

            stack.push();
            stack.translate(p.x + 0.5F, p.y + 0.5F, p.z + 0.5F);

            if (shattered)
            {
                stack.multiply(this.form.blockSpin(i, this.progress[i]));
            }

            stack.translate(-0.5F, -0.5F, -0.5F);

            int bLight = block.light.get() >= 0 ? block.light.get() : light;
            long renderSeed = block.blockState().getRenderingSeed(new BlockPos(bx, by, bz));

            DestructionBlockDraw.draw(block.blockState(), block.tint.get(), renderSeed, stack.peek(), consumers, bLight, overlay);
            stack.pop();
        }

        consumers.draw();
        consumers.setSubstitute(null);
        CustomVertexConsumerProvider.clearRunnables();
        RenderSystem.enableDepthTest();

        if (context.type == FormRenderType.PREVIEW)
        {
            float s = 0.35F;

            Draw.renderBox(stack, point.x - s, point.y - s, point.z - s, s * 2F, s * 2F, s * 2F, 0.2F, 0.9F, 1F);
        }
    }


    private boolean renderPhysics(FormRenderingContext context, List<DestructionBlock> blocks)
    {
        if (!DestructionPhysics.available())
        {
            this.physStatus = PHYS_STATUS_UNAVAILABLE;

            return false;
        }

        this.physSrc = this.physSourceForm(context);

        if (this.physSrc != this.form)
        {
            blocks = this.physSrc.blocks.getAllTyped();
        }

        List<DestructionBlock> allBlocks = blocks;
        int tierCap = VfxQuality.getPhysMaxBodiesCap(this.physSrc.physMaxBodies.get());
        int[] tierC = null;

        if (tierCap > 0 && blocks.size() > tierCap)
        {
            this.ensureTierSplit(blocks, tierCap);
            tierC = this.tierCIdx;
            blocks = this.tierAList;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        boolean withWorld = this.physSrc.physWorld.get()
            && context.type != FormRenderType.PREVIEW
            && context.entity != null
            && mc.world != null;

        DestructionPhysics.Bake bake = this.pollPhysicsBake(blocks, allBlocks, withWorld, context, mc);

        this.ensureOcclusionCache(blocks);

        float t = this.form.destruction.get();
        MatrixStack stack = context.stack;

        if (tierC != null && tierC.length > 0)
        {
            this.renderTierC(context, allBlocks, tierC, tierCap, bake, t, withWorld, mc);
        }

        int unitCount = bake != null ? bake.units : blocks.size();

        this.sampleBakePoses(blocks, bake, unitCount, t);

        if (DestructionPhysVAO.USE_VAO && bake != null)
        {
            DestructionPhysVAO vaoPath = DestructionPhysVAO.of(bake, blocks);

            if (vaoPath != null)
            {
                this.color.set(context.color);
                FormColorBlend.blend(this.color, this.blockForm.color.get());
                vaoPath.render(this.physPose, unitCount, stack, this.color.r, this.color.g, this.color.b, this.color.a,
                    context.light, context.overlay);
                this.renderExplosionFx(context, allBlocks, bake, t, stack);
                this.drawPhysicsPreviewMarker(context, stack);

                return true;
            }
        }

        this.renderPhysicsCpuUnits(context, blocks, bake, unitCount);
        this.renderExplosionFx(context, allBlocks, bake, t, stack);
        this.drawPhysicsPreviewMarker(context, stack);

        return true;
    }


    private DestructionPhysics.Bake pollPhysicsBake(List<DestructionBlock> blocks, List<DestructionBlock> allBlocks,
        boolean withWorld, FormRenderingContext context, MinecraftClient mc)
    {
        long key = this.physKey(blocks, withWorld, context);
        DestructionPhysics.Bake bake = DestructionPhysics.cached(key);
        boolean fresh = bake != null;

        if (bake == null)
        {
            long now = System.currentTimeMillis();

            if (key != this.physWantKey)
            {
                this.physWantKey = key;
                this.physWantSince = now;
            }

            if ((this.physLast == null || now - this.physWantSince > 350L) && !DestructionPhysics.isPending(key))
            {
                DestructionPhysics.request(key, this.physInput(blocks, allBlocks, withWorld, context, mc));
            }

            bake = this.physLast != null && this.physLast.count == blocks.size() ? this.physLast : null;
        }

        this.physLast = bake;
        this.physStatus = bake == null
            ? PHYS_STATUS_BAKING
            : (fresh ? PHYS_STATUS_READY : PHYS_STATUS_BAKING_PREVIOUS);

        if (bake != null)
        {
            this.physStatusUnits = bake.units;
            this.physStatusSteps = bake.steps;
            this.physStatusDuration = bake.duration;
        }

        return bake;
    }


    private void renderTierC(FormRenderingContext context, List<DestructionBlock> allBlocks, int[] tierC,
        int tierCap, DestructionPhysics.Bake bake, float t, boolean withWorld, MinecraftClient mc)
    {
        float simTime = t * (bake != null ? bake.duration : this.physSrc.physDuration.get());
        DestructionBallisticVAO ballistic = null;

        if (!BBSRendering.isIrisShadersEnabled() && DestructionShader.BALLISTIC != null)
        {
            Vector3f ft = this.physSrc.transform.get().translate;
            double ox = withWorld ? context.entity.getX() + ft.x : 0D;
            double oy = withWorld ? context.entity.getY() + ft.y : 0D;
            double oz = withWorld ? context.entity.getZ() + ft.z : 0D;

            ballistic = DestructionBallisticVAO.of(
                this.physBallisticKey(allBlocks, withWorld, ox, oy, oz, tierCap), this.physSrc, allBlocks, tierC,
                this.tierMinY, withWorld ? mc.world : null, ox, oy, oz);
        }

        if (ballistic != null)
        {
            ballistic.render(context.stack, simTime, this.physSrc.physGravity.get(),
                this.physSrc.physBounciness.get(), context.light, context.overlay);
        }
        else
        {
            DestructionStaticVAO shell = DestructionStaticVAO.of(this.physStaticKey(allBlocks, tierCap), allBlocks, tierC);

            if (shell != null)
            {
                this.color.set(context.color);
                FormColorBlend.blend(this.color, this.blockForm.color.get());
                shell.render(context.stack, this.color.r, this.color.g, this.color.b, this.color.a, context.light, context.overlay);
            }
        }
    }


    private void sampleBakePoses(List<DestructionBlock> blocks, DestructionPhysics.Bake bake, int unitCount, float t)
    {
        if (this.physPose.length < unitCount * 7)
        {
            this.physPose = new float[unitCount * 7];
        }

        if (this.physUnitMoved.length < unitCount)
        {
            this.physUnitMoved = new boolean[unitCount];
        }

        Arrays.fill(this.progress, 0, blocks.size(), 0F);

        Vector3f pos = this.scratch;

        for (int u = 0; u < unitCount; u++)
        {
            int bi = bake != null ? bake.unitBlock[u] : u;
            int oct = bake != null ? bake.unitOctant[u] : -1;
            DestructionBlock block = blocks.get(bi);
            int o = u * 7;

            float rx = block.x.get() + (oct < 0 ? 0.5F : (oct & 1) == 0 ? 0.25F : 0.75F);
            float ry = block.y.get() + (oct < 0 ? 0.5F : (oct & 2) == 0 ? 0.25F : 0.75F);
            float rz = block.z.get() + (oct < 0 ? 0.5F : (oct & 4) == 0 ? 0.25F : 0.75F);

            if (bake == null)
            {
                this.physPose[o] = rx;
                this.physPose[o + 1] = ry;
                this.physPose[o + 2] = rz;
                this.physPose[o + 3] = 0F;
                this.physPose[o + 4] = 0F;
                this.physPose[o + 5] = 0F;
                this.physPose[o + 6] = 1F;
                this.physUnitMoved[u] = false;

                continue;
            }

            bake.sample(u, t, pos, this.physRot);

            this.physPose[o] = pos.x;
            this.physPose[o + 1] = pos.y;
            this.physPose[o + 2] = pos.z;
            this.physPose[o + 3] = this.physRot.x;
            this.physPose[o + 4] = this.physRot.y;
            this.physPose[o + 5] = this.physRot.z;
            this.physPose[o + 6] = this.physRot.w;

            float dx = pos.x - rx;
            float dy = pos.y - ry;
            float dz = pos.z - rz;
            boolean moved = dx * dx + dy * dy + dz * dz > 1e-6F || Math.abs(this.physRot.w) < 0.99999F;

            this.physUnitMoved[u] = moved;

            if (moved)
            {
                this.progress[bi] = 1F;
            }
        }
    }


    private void renderPhysicsCpuUnits(FormRenderingContext context, List<DestructionBlock> blocks,
        DestructionPhysics.Bake bake, int unitCount)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        this.color.set(context.color);
        FormColorBlend.blend(this.color, this.blockForm.color.get());
        consumers.setSubstitute(BBSRendering.getColorConsumer(this.color));
        CustomVertexConsumerProvider.hijackVertexFormat((l) -> RenderSystem.enableBlend());

        int light = context.light;
        int overlay = context.overlay;
        MatrixStack stack = context.stack;

        for (int u = 0; u < unitCount; u++)
        {
            int bi = bake != null ? bake.unitBlock[u] : u;
            int oct = bake != null ? bake.unitOctant[u] : -1;
            DestructionBlock block = blocks.get(bi);

            if (this.progress[bi] == 0F && this.isHidden(block.x.get(), block.y.get(), block.z.get()))
            {
                continue;
            }

            int o = u * 7;

            stack.push();
            stack.translate(this.physPose[o], this.physPose[o + 1], this.physPose[o + 2]);

            if (this.physUnitMoved[u])
            {
                this.physRot.set(this.physPose[o + 3], this.physPose[o + 4], this.physPose[o + 5], this.physPose[o + 6]);
                stack.multiply(this.physRot);
            }

            int bLight = block.light.get() >= 0 ? block.light.get() : light;

            if (oct >= 0 && DestructionSectorDraw.canDraw(block.blockState()))
            {
                stack.translate(
                    -((oct & 1) == 0 ? 0.25F : 0.75F),
                    -((oct & 2) == 0 ? 0.25F : 0.75F),
                    -((oct & 4) == 0 ? 0.25F : 0.75F));
                DestructionSectorDraw.draw(block.blockState(), block.tint.get(), oct, stack.peek(), consumers, bLight, overlay);
                stack.pop();

                continue;
            }

            if (oct >= 0)
            {
                stack.scale(0.5F, 0.5F, 0.5F);
            }

            stack.translate(-0.5F, -0.5F, -0.5F);

            long renderSeed = block.blockState().getRenderingSeed(new BlockPos(block.x.get(), block.y.get(), block.z.get()));

            DestructionBlockDraw.draw(block.blockState(), block.tint.get(), renderSeed, stack.peek(), consumers, bLight, overlay);
            stack.pop();
        }

        consumers.draw();
        consumers.setSubstitute(null);
        CustomVertexConsumerProvider.clearRunnables();
        RenderSystem.enableDepthTest();
    }


    private void drawPhysicsPreviewMarker(FormRenderingContext context, MatrixStack stack)
    {
        if (context.type == FormRenderType.PREVIEW)
        {
            Vector3f point = this.physSrc.point();
            float s = 0.35F;

            Draw.renderBox(stack, point.x - s, point.y - s, point.z - s, s * 2F, s * 2F, s * 2F, 1F, 0.6F, 0.2F);
        }
    }


    private void renderExplosionFx(FormRenderingContext context, List<DestructionBlock> allBlocks,
        DestructionPhysics.Bake bake, float t, MatrixStack stack)
    {
        if (!(this.physSrc instanceof ExplosionForm explosion))
        {
            return;
        }

        float simTime = t * (bake != null ? bake.duration : this.physSrc.physDuration.get());
        double ox = 0D;
        double oy = 0D;
        double oz = 0D;

        if (context.entity != null)
        {
            Vector3f ft = this.physSrc.transform.get().translate;

            ox = context.entity.getX() + ft.x;
            oy = context.entity.getY() + ft.y;
            oz = context.entity.getZ() + ft.z;

            if (context.type != FormRenderType.PREVIEW)
            {
                DestructionCapture.noteOrigin(explosion, ox, oy, oz);
            }
        }

        if (bake != null && this.fxBake != bake)
        {
            this.fxFirstUnit = new int[bake.count];
            Arrays.fill(this.fxFirstUnit, -1);

            for (int u = 0; u < bake.units; u++)
            {
                int b = bake.unitBlock[u];

                if (this.fxFirstUnit[b] < 0)
                {
                    this.fxFirstUnit[b] = u;
                }
            }

            this.fxBake = bake;
        }

        ExplosionFoliageVAO foliage = ExplosionFoliageVAO.of(explosion);

        if (foliage != null)
        {
            this.color.set(context.color);
            FormColorBlend.blend(this.color, this.blockForm.color.get());
            foliage.render(explosion, simTime, stack, this.color.r, this.color.g, this.color.b, this.color.a,
                context.light, context.overlay);

            if (context.entity != null && simTime > 0F && !BBSRendering.isIrisShadowPass())
            {
                ExplosionFx.renderFoliageBursts(explosion, foliage, simTime, ox, oy, oz, context.light);
            }
        }

        if (!BBSRendering.isIrisShadowPass())
        {
            ExplosionFx.render(explosion, allBlocks, this.physBlocksContentHash(allBlocks),
                simTime, stack, context.light, ox, oy, oz, context.entity != null,
                bake, bake != null ? this.fxFirstUnit : null, bake != null ? this.physPose : null);
        }
    }


    private long physKey(List<DestructionBlock> blocks, boolean withWorld, FormRenderingContext context)
    {
        long h = this.physBlocksContentHash(blocks);

        h = h * 31 + BAKE_LOGIC_VERSION;
        h = h * 31 + this.physSrc.seed.get();
        h = h * 31 + Float.floatToIntBits(this.physSrc.dirYaw.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.dirPitch.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.dirStrength.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.radialStrength.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.randomAmount.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.rotationAmount.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.physDuration.get());
        h = h * 31 + this.physSrc.physMaxBodies.get();
        h = h * 31 + this.physGravityKeyHash(context);

        if (this.physSrc instanceof ExplosionForm explosion
            && (explosion.windStrength.get() != 0F || explosion.windAmbientStrength.get() != 0F))
        {
            h = h * 31 + Float.floatToIntBits(explosion.windStrength.get());
            h = h * 31 + Float.floatToIntBits(explosion.windFrontSpeed.get());
            h = h * 31 + Float.floatToIntBits(explosion.windDecay.get());
            h = h * 31 + Float.floatToIntBits(explosion.windAmbientYaw.get());
            h = h * 31 + Float.floatToIntBits(explosion.windAmbientStrength.get());
            h = h * 31 + Float.floatToIntBits(this.physSrc.pointX.get());
            h = h * 31 + Float.floatToIntBits(this.physSrc.pointY.get());
            h = h * 31 + Float.floatToIntBits(this.physSrc.pointZ.get());
        }

        h = h * 31 + Float.floatToIntBits(this.physSrc.physFriction.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.physBounciness.get());
        h = h * 31 + (withWorld ? 1 : 0);
        h = h * 31 + DestructionPhysics.rebakeNonce;

        float explosion = this.physSrc.physExplosionStrength.get();
        boolean wave = this.physSrc.physWave.get();

        h = h * 31 + Float.floatToIntBits(explosion);
        h = h * 31 + (wave ? 1 : 0);
        h = h * 31 + (this.physSrc.physSupport.get() ? 1 : 0);

        int clusterSize = this.physSrc.physClusterSize.get();

        h = h * 31 + clusterSize;

        if (clusterSize > 1)
        {
            h = h * 31 + Float.floatToIntBits(this.physSrc.physClusterStrength.get());
        }

        float shatter = this.physSrc.physShatter.get();

        h = h * 31 + Float.floatToIntBits(shatter);

        if (shatter > 0F)
        {
            h = h * 31 + Float.floatToIntBits(this.physSrc.physShatterStrength.get());
            h = h * 31 + Float.floatToIntBits(this.physSrc.physExplosionRadius.get());
        }

        if (wave)
        {
            h = h * 31 + Float.floatToIntBits(this.physSrc.physWaveTime.get());
            h = h * 31 + (this.physSrc.invertOrder.get() ? 1 : 0);
        }

        if (explosion != 0F || wave || this.physSrc.physSupport.get() || this.physSrc.physShatter.get() > 0F)
        {
            h = h * 31 + Float.floatToIntBits(this.physSrc.physExplosionRadius.get());
            h = h * 31 + Float.floatToIntBits(this.physSrc.physExplosionCone.get());
            h = h * 31 + Float.floatToIntBits(this.physSrc.pointX.get());
            h = h * 31 + Float.floatToIntBits(this.physSrc.pointY.get());
            h = h * 31 + Float.floatToIntBits(this.physSrc.pointZ.get());
        }

        if (withWorld)
        {
            h = h * 31 + Float.floatToIntBits(this.physSrc.physWorldMargin.get());

            Vector3f ft = this.physSrc.transform.get().translate;

            h = h * 31 + Math.round(context.entity.getX() + ft.x);
            h = h * 31 + Math.round(context.entity.getY() + ft.y);
            h = h * 31 + Math.round(context.entity.getZ() + ft.z);
        }
        else
        {
            h = h * 31 + (this.physSrc.physGround.get() ? 1 : 0);
        }

        return h;
    }


    private long physGravityKeyHash(FormRenderingContext context)
    {
        KeyframeChannel channel = this.physGravityChannel(context);

        if (channel == null)
        {
            return Float.floatToIntBits(this.physSrc.physGravity.get());
        }

        long h = 7L;

        for (Object o : channel.getKeyframes())
        {
            Keyframe<?> kf = (Keyframe<?>) o;

            h = h * 31 + Float.floatToIntBits(kf.getTick());
            h = h * 31 + Float.floatToIntBits(((Number) kf.getValue()).floatValue());
        }

        return h;
    }


    private KeyframeChannel physGravityChannel(FormRenderingContext context)
    {
        if (context.entity == null || !SmearReplayState.has(context.entity))
        {
            return null;
        }

        KeyframeChannel channel = SmearReplayState.replay.properties.get(TrackId.property("", "phys_gravity"));

        return channel == null || channel.isEmpty() ? null : channel;
    }


    private float[] physGravityCurve(FormRenderingContext context, int samples)
    {
        KeyframeChannel gravity = this.physGravityChannel(context);

        if (gravity == null)
        {
            return null;
        }

        float t0;
        float t1;
        KeyframeChannel destruction = SmearReplayState.replay.properties.get(TrackId.property("", "destruction"));

        if (destruction != null && !destruction.isEmpty() && destruction.getKeyframes().size() >= 2)
        {
            List<?> kfs = destruction.getKeyframes();

            t0 = ((Keyframe<?>) kfs.get(0)).getTick();
            t1 = ((Keyframe<?>) kfs.get(kfs.size() - 1)).getTick();
        }
        else
        {
            List<?> kfs = gravity.getKeyframes();

            t0 = ((Keyframe<?>) kfs.get(0)).getTick();
            t1 = ((Keyframe<?>) kfs.get(kfs.size() - 1)).getTick();
        }

        float[] curve = new float[Math.max(2, samples)];

        for (int i = 0; i < curve.length; i++)
        {
            float tick = t0 + (t1 - t0) * (i / (float) (curve.length - 1));

            curve[i] = ((Number) gravity.interpolate(tick)).floatValue();
        }

        return curve;
    }


    private static int physStateId(BlockState state)
    {
        Integer cached = STATE_IDS.get(state);

        if (cached == null)
        {
            cached = String.valueOf(state).hashCode();
            STATE_IDS.put(state, cached);
        }

        return cached;
    }


    private long physBlocksContentHash(List<DestructionBlock> blocks)
    {
        if (blocks == this.physContentList && blocks.size() == this.physContentSize)
        {
            return this.physContentHash;
        }

        long h = 1L;

        for (DestructionBlock block : blocks)
        {
            h = h * 31 + block.x.get();
            h = h * 31 + block.y.get();
            h = h * 31 + block.z.get();
            h = h * 31 + physStateId(block.blockState());
        }

        this.physContentList = blocks;
        this.physContentSize = blocks.size();
        this.physContentHash = h;

        return h;
    }


    private void ensureTierSplit(List<DestructionBlock> blocks, int cap)
    {
        Vector3f point = this.physSrc.point();

        if (blocks == this.tierSrcList && blocks.size() == this.tierSrcSize && cap == this.tierSrcCap
            && point.x == this.tierPx && point.y == this.tierPy && point.z == this.tierPz)
        {
            return;
        }

        int n = blocks.size();
        long[] keys = new long[n];
        float minY = Float.POSITIVE_INFINITY;

        for (int i = 0; i < n; i++)
        {
            DestructionBlock block = blocks.get(i);
            float dx = block.x.get() + 0.5F - point.x;
            float dy = block.y.get() + 0.5F - point.y;
            float dz = block.z.get() + 0.5F - point.z;
            float d2 = dx * dx + dy * dy + dz * dz;

            keys[i] = ((long) Float.floatToIntBits(d2) << 20) | i;
            minY = Math.min(minY, block.y.get());
        }

        Arrays.sort(keys);

        List<DestructionBlock> tierA = new ArrayList<>(cap);
        int[] tierCIndices = new int[n - cap];

        for (int k = 0; k < n; k++)
        {
            int i = (int) (keys[k] & 0xFFFFF);

            if (k < cap)
            {
                tierA.add(blocks.get(i));
            }
            else
            {
                tierCIndices[k - cap] = i;
            }
        }

        this.tierAList = tierA;
        this.tierCIdx = tierCIndices;
        this.tierMinY = minY;
        this.tierSrcList = blocks;
        this.tierSrcSize = n;
        this.tierSrcCap = cap;
        this.tierPx = point.x;
        this.tierPy = point.y;
        this.tierPz = point.z;
    }


    private long physBallisticKey(List<DestructionBlock> allBlocks, boolean withWorld, double ox, double oy, double oz, int tierCap)
    {
        long h = this.physBlocksContentHash(allBlocks);

        h = h * 31 + 1;
        h = h * 31 + (withWorld ? 1 : 0);

        if (withWorld)
        {
            h = h * 31 + Math.round(ox);
            h = h * 31 + Math.round(oy);
            h = h * 31 + Math.round(oz);
        }

        h = h * 31 + tierCap;
        h = h * 31 + this.physSrc.seed.get();
        h = h * 31 + Float.floatToIntBits(this.physSrc.dirYaw.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.dirPitch.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.dirStrength.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.radialStrength.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.randomAmount.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.rotationAmount.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.physExplosionStrength.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.physExplosionRadius.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.physExplosionCone.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.pointX.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.pointY.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.pointZ.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.physGravity.get());

        if (this.physSrc instanceof ExplosionForm explosion)
        {
            h = h * 31 + Float.floatToIntBits(explosion.windStrength.get());
            h = h * 31 + Float.floatToIntBits(explosion.windFrontSpeed.get());
            h = h * 31 + Float.floatToIntBits(explosion.windDecay.get());
            h = h * 31 + Float.floatToIntBits(explosion.windAmbientYaw.get());
            h = h * 31 + Float.floatToIntBits(explosion.windAmbientStrength.get());
        }

        return h;
    }


    private long physStaticKey(List<DestructionBlock> allBlocks, int tierCap)
    {
        long h = this.physBlocksContentHash(allBlocks);

        h = h * 31 + 2;
        h = h * 31 + tierCap;
        h = h * 31 + Float.floatToIntBits(this.physSrc.pointX.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.pointY.get());
        h = h * 31 + Float.floatToIntBits(this.physSrc.pointZ.get());

        return h;
    }


    private DestructionPhysics.BakeInput physInput(List<DestructionBlock> blocks, List<DestructionBlock> allBlocks,
        boolean withWorld, FormRenderingContext context, MinecraftClient mc)
    {
        DestructionPhysics.BakeInput input = new DestructionPhysics.BakeInput();
        int count = blocks.size();

        input.count = count;
        input.rest = new int[count * 3];
        input.linVel = new float[count * 3];
        input.angVel = new float[count * 3];
        input.gravity = this.physSrc.physGravity.get();
        input.friction = this.physSrc.physFriction.get();
        input.restitution = this.physSrc.physBounciness.get();
        input.duration = this.physSrc.physDuration.get();
        input.gravityCurve = this.physGravityCurve(context, (int) (input.duration * 30F) + 1);

        if (this.physSrc instanceof ExplosionForm explosion)
        {
            Vector3f epic = this.physSrc.point();

            input.windStrength = explosion.windStrength.get();
            input.windFrontSpeed = explosion.windFrontSpeed.get();
            input.windDecay = explosion.windDecay.get();
            input.windAmbX = explosion.windAmbientX();
            input.windAmbZ = explosion.windAmbientZ();
            input.epicX = epic.x;
            input.epicY = epic.y;
            input.epicZ = epic.z;
        }

        if (input.gravityCurve != null)
        {
            input.gravity = input.gravityCurve[0];
        }

        int[] bounds = this.populateInitialKinematics(input, blocks, count);

        if (withWorld)
        {
            this.populateWorldColliders(input, allBlocks, bounds, context, mc);
        }
        else if (this.physSrc.physGround.get())
        {
            Vector3f center = this.physSrc.center();

            input.groundY = bounds[1];
            input.groundCx = center.x;
            input.groundCz = center.z;
        }

        this.populateShatterAndClusters(input, blocks, count);
        this.populateReleaseAndAnchors(input, count, bounds[1], withWorld, context, mc);

        return input;
    }


    private int[] populateInitialKinematics(DestructionPhysics.BakeInput input, List<DestructionBlock> blocks, int count)
    {
        Vector3f center = this.physSrc.center();
        Vector3f tmp = new Vector3f();
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (int i = 0; i < count; i++)
        {
            DestructionBlock block = blocks.get(i);
            int bx = block.x.get();
            int by = block.y.get();
            int bz = block.z.get();

            input.rest[i * 3] = bx;
            input.rest[i * 3 + 1] = by;
            input.rest[i * 3 + 2] = bz;

            minX = Math.min(minX, bx);
            minY = Math.min(minY, by);
            minZ = Math.min(minZ, bz);
            maxX = Math.max(maxX, bx);
            maxY = Math.max(maxY, by);
            maxZ = Math.max(maxZ, bz);

            tmp.set(bx, by, bz);

            Vector3f vel = this.physSrc.initialVelocity(i, tmp, center);

            input.linVel[i * 3] = vel.x;
            input.linVel[i * 3 + 1] = vel.y;
            input.linVel[i * 3 + 2] = vel.z;

            Vector3f ang = this.physSrc.initialAngularVelocity(i);

            input.angVel[i * 3] = ang.x;
            input.angVel[i * 3 + 1] = ang.y;
            input.angVel[i * 3 + 2] = ang.z;
        }

        return new int[] {minX, minY, minZ, maxX, maxY, maxZ};
    }


    private void populateWorldColliders(DestructionPhysics.BakeInput input, List<DestructionBlock> allBlocks,
        int[] bounds, FormRenderingContext context, MinecraftClient mc)
    {
        Vector3f ft = this.physSrc.transform.get().translate;
        double ox = context.entity.getX() + ft.x;
        double oy = context.entity.getY() + ft.y;
        double oz = context.entity.getZ() + ft.z;

        LongOpenHashSet restCells = new LongOpenHashSet(allBlocks.size() * 2);
        LongOpenHashSet restColumns = new LongOpenHashSet(allBlocks.size() / 4);
        int wx = (int) Math.round(ox);
        int wy = (int) Math.round(oy);
        int wz = (int) Math.round(oz);

        for (DestructionBlock cell : allBlocks)
        {
            restCells.add(BlockPos.asLong(wx + cell.x.get(), wy + cell.y.get(), wz + cell.z.get()));
            restColumns.add(((long) (wx + cell.x.get()) << 32) ^ ((wz + cell.z.get()) & 0xFFFFFFFFL));
        }

        input.worldBoxes = this.physScanWorld(mc.world, ox, oy, oz,
            bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5], restCells, restColumns);
    }


    private void populateShatterAndClusters(DestructionPhysics.BakeInput input, List<DestructionBlock> blocks, int count)
    {
        int clusterSize = this.physSrc.physClusterSize.get();
        float shatter = this.physSrc.physShatter.get();

        if (shatter > 0F)
        {
            Vector3f point = this.physSrc.point();
            float radius = Math.max(1F, this.physSrc.physExplosionRadius.get()) * shatter;
            int budget = 3000;
            boolean[] shattered = new boolean[count];
            boolean any = false;

            for (int i = 0; i < count && budget > 0; i++)
            {
                float d = new Vector3f(input.rest[i * 3] + 0.5F, input.rest[i * 3 + 1] + 0.5F, input.rest[i * 3 + 2] + 0.5F).distance(point);

                if (d < radius && DestructionSectorDraw.canDraw(blocks.get(i).state.get()))
                {
                    shattered[i] = true;
                    any = true;
                    budget--;
                }
            }

            if (budget == 0)
            {
                System.err.println("[bbsvfx] Destruction physics: sub-block shatter cap (3000 blocks) hit, shrink the zone");
            }

            if (any)
            {
                input.shattered = shattered;
                input.shatterBreak = this.physSrc.physShatterStrength.get();
            }
        }

        if (clusterSize > 1)
        {
            this.applyClusterVelocities(input, clusterSize, count);
        }
    }


    private void applyClusterVelocities(DestructionPhysics.BakeInput input, int clusterSize, int count)
    {
        input.clusterIds = this.physClusters(input, clusterSize);
        input.clusterBreak = this.physSrc.physClusterStrength.get();

        float[] sumLin = new float[count * 3];
        float[] sumAng = new float[count * 3];
        int[] members = new int[count];

        for (int i = 0; i < count; i++)
        {
            if (input.shattered != null && input.shattered[i])
            {
                continue;
            }

            int c = input.clusterIds[i];

            sumLin[c * 3] += input.linVel[i * 3];
            sumLin[c * 3 + 1] += input.linVel[i * 3 + 1];
            sumLin[c * 3 + 2] += input.linVel[i * 3 + 2];
            sumAng[c * 3] += input.angVel[i * 3];
            sumAng[c * 3 + 1] += input.angVel[i * 3 + 1];
            sumAng[c * 3 + 2] += input.angVel[i * 3 + 2];
            members[c]++;
        }

        for (int i = 0; i < count; i++)
        {
            if (input.shattered != null && input.shattered[i])
            {
                continue;
            }

            int c = input.clusterIds[i];
            float n = members[c];

            input.linVel[i * 3] = sumLin[c * 3] / n;
            input.linVel[i * 3 + 1] = sumLin[c * 3 + 1] / n;
            input.linVel[i * 3 + 2] = sumLin[c * 3 + 2] / n;
            input.angVel[i * 3] = sumAng[c * 3] / n;
            input.angVel[i * 3 + 1] = sumAng[c * 3 + 1] / n;
            input.angVel[i * 3 + 2] = sumAng[c * 3 + 2] / n;
        }
    }


    private void populateReleaseAndAnchors(DestructionPhysics.BakeInput input, int count, int minY,
        boolean withWorld, FormRenderingContext context, MinecraftClient mc)
    {
        boolean support = this.physSrc.physSupport.get();

        if (this.physSrc.physWave.get())
        {
            Vector3f point = this.physSrc.point();
            float maxDist = Math.max(1e-3F, this.physSrc.maxDistanceToPoint(point));
            float waveTime = Math.max(0F, this.physSrc.physWaveTime.get());
            boolean invert = this.physSrc.invertOrder.get();

            input.releaseTimes = new float[count];

            for (int i = 0; i < count; i++)
            {
                float d = new Vector3f(input.rest[i * 3], input.rest[i * 3 + 1], input.rest[i * 3 + 2]).distance(point) / maxDist;

                input.releaseTimes[i] = (invert ? 1F - d : d) * waveTime;
            }
        }
        else if (support)
        {
            Vector3f point = this.physSrc.point();
            float explosion = this.physSrc.physExplosionStrength.get();
            float radius = Math.max(1F, this.physSrc.physExplosionRadius.get());

            input.releaseTimes = new float[count];

            for (int i = 0; i < count; i++)
            {
                float d = new Vector3f(input.rest[i * 3] + 0.5F, input.rest[i * 3 + 1] + 0.5F, input.rest[i * 3 + 2] + 0.5F).distance(point);

                input.releaseTimes[i] = explosion > 0F && d < radius ? 0F : Float.POSITIVE_INFINITY;
            }
        }

        if (input.clusterIds != null && input.releaseTimes != null)
        {
            float[] clusterMin = new float[count];

            Arrays.fill(clusterMin, Float.POSITIVE_INFINITY);

            for (int i = 0; i < count; i++)
            {
                int c = input.clusterIds[i];

                clusterMin[c] = Math.min(clusterMin[c], input.releaseTimes[i]);
            }

            for (int i = 0; i < count; i++)
            {
                input.releaseTimes[i] = clusterMin[input.clusterIds[i]];
            }
        }

        if (support)
        {
            input.anchors = new boolean[count];

            for (int i = 0; i < count; i++)
            {
                if (withWorld)
                {
                    BlockPos below = BlockPos.ofFloored(
                        context.entity.getX() + input.rest[i * 3] + 0.5D,
                        context.entity.getY() + input.rest[i * 3 + 1] - 0.5D,
                        context.entity.getZ() + input.rest[i * 3 + 2] + 0.5D);

                    input.anchors[i] = !mc.world.getBlockState(below).getCollisionShape(mc.world, below).isEmpty();
                }
                else
                {
                    input.anchors[i] = input.rest[i * 3 + 1] == minY;
                }
            }
        }
    }


    private int[] physClusters(DestructionPhysics.BakeInput input, int size)
    {
        int count = input.count;
        Long2IntOpenHashMap index = new Long2IntOpenHashMap(count);

        index.defaultReturnValue(-1);

        for (int i = 0; i < count; i++)
        {
            index.put(BlockPos.asLong(input.rest[i * 3], input.rest[i * 3 + 1], input.rest[i * 3 + 2]), i);
        }

        int seed = this.physSrc.seed.get() ^ 0x51ab3e1;
        int[] order = new int[count];

        for (int i = 0; i < count; i++)
        {
            order[i] = i;
        }

        IntArrays.quickSort(order, (a, b) ->
        {
            int ha = (seed ^ a * 0x9E3779B9) * 0x85EBCA6B;
            int hb = (seed ^ b * 0x9E3779B9) * 0x85EBCA6B;

            return Integer.compare(ha, hb);
        });

        int[] ids = new int[count];
        int[] queue = new int[count];
        int[][] offsets = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

        Arrays.fill(ids, -1);

        int nextId = 0;

        for (int s : order)
        {
            if (ids[s] != -1)
            {
                continue;
            }

            int id = nextId++;
            int head = 0;
            int tail = 0;

            ids[s] = id;
            queue[tail++] = s;

            int grown = 1;

            while (head < tail && grown < size)
            {
                int cur = queue[head++];

                for (int[] off : offsets)
                {
                    if (grown >= size)
                    {
                        break;
                    }

                    int nb = index.get(BlockPos.asLong(
                        input.rest[cur * 3] + off[0],
                        input.rest[cur * 3 + 1] + off[1],
                        input.rest[cur * 3 + 2] + off[2]));

                    if (nb >= 0 && ids[nb] == -1)
                    {
                        ids[nb] = id;
                        queue[tail++] = nb;
                        grown++;
                    }
                }
            }
        }

        return ids;
    }


    private boolean physExposed(World world, BlockPos pos, BlockPos.Mutable neighbour, LongOpenHashSet restCells)
    {
        for (Direction dir : Direction.values())
        {
            neighbour.set(pos, dir);

            if (restCells.contains(neighbour.asLong())
                || world.getBlockState(neighbour).getCollisionShape(world, neighbour).isEmpty())
            {
                return true;
            }
        }

        return false;
    }


    private int physMargin()
    {
        float manual = this.physSrc.physWorldMargin.get();

        if (manual > 0.5F)
        {
            return Math.round(manual);
        }

        float speed = this.physSrc.dirStrength.get() + this.physSrc.radialStrength.get()
            + this.physSrc.randomAmount.get() + this.physSrc.physExplosionStrength.get();

        if (this.physSrc instanceof ExplosionForm explosion)
        {
            speed += explosion.windStrength.get() * explosion.windDecay.get()
                + explosion.windAmbientStrength.get() * 2F;
        }

        float travel = Math.min(this.physSrc.physDuration.get(), 4F);

        return Math.min(64, Math.max(8, Math.round(speed * travel * 0.5F + 8F)));
    }


    private float[] physScanWorld(World world, double ox, double oy, double oz,
        int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
        LongOpenHashSet restCells, LongOpenHashSet restColumns)
    {
        int margin = this.physMargin();
        int down = Math.min(96, Math.max(32, margin * 4));
        FloatArrayList boxes = new FloatArrayList();

        int fromX = (int) Math.floor(ox + minX - margin);
        int fromY = (int) Math.floor(oy + minY - down);
        int fromZ = (int) Math.floor(oz + minZ - margin);
        int toX = (int) Math.floor(ox + maxX + 1 + margin);
        int toY = (int) Math.floor(oy + maxY + 1 + margin);
        int toZ = (int) Math.floor(oz + maxZ + 1 + margin);

        this.scanDetailedWorldColliders(world, ox, oy, oz, fromX, fromY, fromZ, toX, toY, toZ, restCells, restColumns, boxes);
        this.scanOuterHeightmapRing(world, ox, oy, oz, fromX, fromZ, toX, toZ, boxes);

        return boxes.toFloatArray();
    }


    private void scanDetailedWorldColliders(World world, double ox, double oy, double oz,
        int fromX, int fromY, int fromZ, int toX, int toY, int toZ,
        LongOpenHashSet restCells, LongOpenHashSet restColumns, FloatArrayList boxes)
    {
        int spanX = toX - fromX + 1;
        int spanZ = toZ - fromZ + 1;
        int[] surface = new int[spanX * spanZ];

        for (int x = fromX; x <= toX; x++)
        {
            for (int z = fromZ; z <= toZ; z++)
            {
                surface[(x - fromX) * spanZ + (z - fromZ)] =
                    world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
            }
        }

        BlockPos.Mutable p = new BlockPos.Mutable();
        BlockPos.Mutable neighbour = new BlockPos.Mutable();
        HashMap<Long, int[]> innerOpen = new HashMap<>();
        HashMap<Long, int[]> innerNext = new HashMap<>();

        for (int y = fromY; y <= toY; y++)
        {
            innerOpen.clear();
            innerNext.clear();

            for (int z = fromZ; z <= toZ + 1; z++)
            {
                this.scanDetailedRow(world, ox, oy, oz, y, z, fromX, fromZ, toX, toZ, spanZ,
                    surface, restCells, restColumns, p, neighbour, innerOpen, innerNext, boxes);

                for (int[] rect : innerOpen.values())
                {
                    boxes.add((float) ((rect[2] + rect[3]) * 0.5D - ox));
                    boxes.add((float) (y + 0.5D - oy));
                    boxes.add((float) ((rect[0] + rect[1] + 1) * 0.5D - oz));
                    boxes.add((rect[3] - rect[2]) * 0.5F);
                    boxes.add(0.5F);
                    boxes.add((rect[1] + 1 - rect[0]) * 0.5F);
                }

                innerOpen.clear();

                HashMap<Long, int[]> swap = innerOpen;

                innerOpen = innerNext;
                innerNext = swap;

                if (boxes.size() / 6 >= MAX_WORLD_COLLIDERS - 10000)
                {
                    System.err.println("[bbsvfx] Destruction physics: world collider cap hit on the detailed scan, shrink the margin");

                    return;
                }
            }
        }
    }


    private void scanDetailedRow(World world, double ox, double oy, double oz,
        int y, int z, int fromX, int fromZ, int toX, int toZ, int spanZ,
        int[] surface, LongOpenHashSet restCells, LongOpenHashSet restColumns,
        BlockPos.Mutable p, BlockPos.Mutable neighbour,
        HashMap<Long, int[]> innerOpen, HashMap<Long, int[]> innerNext, FloatArrayList boxes)
    {
        if (z > toZ)
        {
            return;
        }

        int runStart = Integer.MIN_VALUE;

        for (int x = fromX; x <= toX + 1; x++)
        {
            boolean fullCube = false;
            Box box = null;

            if (x <= toX && !restCells.contains(BlockPos.asLong(x, y, z))
                && (y >= surface[(x - fromX) * spanZ + (z - fromZ)] - 2
                    || restColumns.contains(((long) x << 32) ^ (z & 0xFFFFFFFFL))))
            {
                p.set(x, y, z);

                VoxelShape shape = world.getBlockState(p).getCollisionShape(world, p);

                if (!shape.isEmpty() && this.physExposed(world, p, neighbour, restCells))
                {
                    box = shape.getBoundingBox();
                    fullCube = box.minX <= 1e-4D && box.minY <= 1e-4D && box.minZ <= 1e-4D
                        && box.maxX >= 1D - 1e-4D && box.maxY >= 1D - 1e-4D && box.maxZ >= 1D - 1e-4D;
                }
            }

            if (fullCube)
            {
                if (runStart == Integer.MIN_VALUE)
                {
                    runStart = x;
                }

                continue;
            }

            if (runStart != Integer.MIN_VALUE)
            {
                long key = ((long) (runStart - fromX) << 24) | (x - fromX);
                int[] rect = innerOpen.remove(key);

                if (rect == null)
                {
                    rect = new int[] {z, z, runStart, x};
                }
                else
                {
                    rect[1] = z;
                }

                innerNext.put(key, rect);
                runStart = Integer.MIN_VALUE;
            }

            if (box != null)
            {
                boxes.add((float) (x + (box.minX + box.maxX) * 0.5D - ox));
                boxes.add((float) (y + (box.minY + box.maxY) * 0.5D - oy));
                boxes.add((float) (z + (box.minZ + box.maxZ) * 0.5D - oz));
                boxes.add((float) ((box.maxX - box.minX) * 0.5D));
                boxes.add((float) ((box.maxY - box.minY) * 0.5D));
                boxes.add((float) ((box.maxZ - box.minZ) * 0.5D));
            }
        }
    }


    private void scanOuterHeightmapRing(World world, double ox, double oy, double oz,
        int fromX, int fromZ, int toX, int toZ, FloatArrayList boxes)
    {
        int outer = 128;
        int ringFromX = fromX - outer;
        int ringToX = toX + outer;
        int ringFromZ = fromZ - outer;
        int ringToZ = toZ + outer;
        int bottom = world.getBottomY();

        HashMap<Long, int[]> open = new HashMap<>();
        HashMap<Long, int[]> next = new HashMap<>();

        for (int z = ringFromZ; z <= ringToZ + 1; z++)
        {
            boolean innerZ = z >= fromZ && z <= toZ;
            int runStart = Integer.MIN_VALUE;
            int runTop = Integer.MIN_VALUE;

            if (z <= ringToZ)
            {
                for (int x = ringFromX; x <= ringToX + 1; x++)
                {
                    int top = Integer.MIN_VALUE;

                    if (x <= ringToX && !(innerZ && x >= fromX && x <= toX))
                    {
                        int t = world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);

                        if (t > bottom + 1)
                        {
                            top = (t + 1) & ~1;
                        }
                    }

                    if (top != Integer.MIN_VALUE && top == runTop)
                    {
                        continue;
                    }

                    if (runStart != Integer.MIN_VALUE)
                    {
                        long key = ((long) (runStart - ringFromX) << 40) | ((long) (x - ringFromX) << 20) | (runTop & 0xFFFFF);
                        int[] rect = open.remove(key);

                        if (rect == null)
                        {
                            rect = new int[] {z, z, runStart, x, runTop};
                        }
                        else
                        {
                            rect[1] = z;
                        }

                        next.put(key, rect);
                    }

                    runStart = top != Integer.MIN_VALUE ? x : Integer.MIN_VALUE;
                    runTop = top;
                }
            }

            for (int[] rect : open.values())
            {
                boxes.add((float) ((rect[2] + rect[3]) * 0.5D - ox));
                boxes.add((float) (rect[4] - 2D - oy));
                boxes.add((float) ((rect[0] + rect[1] + 1) * 0.5D - oz));
                boxes.add((rect[3] - rect[2]) * 0.5F);
                boxes.add(2F);
                boxes.add((rect[1] + 1 - rect[0]) * 0.5F);

                if (boxes.size() / 6 >= MAX_WORLD_COLLIDERS)
                {
                    System.err.println("[bbsvfx] Destruction physics: world collider cap (" + MAX_WORLD_COLLIDERS + ") hit on the heightmap ring");

                    return;
                }
            }

            open.clear();

            HashMap<Long, int[]> swap = open;

            open = next;
            next = swap;
        }
    }


    private void renderGpu(FormRenderingContext context, List<DestructionBlock> blocks)
    {
        int seed = this.form.seed.get();

        if (blocks != this.vaoList || blocks.size() != this.vaoSize || seed != this.vaoSeed)
        {
            this.vao.build(this.form, blocks);
            this.vaoList = blocks;
            this.vaoSize = blocks.size();
            this.vaoSeed = seed;
        }

        this.vao.render(this.form, context.stack, context.light, context.overlay);

        if (context.type == FormRenderType.PREVIEW)
        {
            Vector3f point = this.form.point();
            float s = 0.35F;

            Draw.renderBox(context.stack, point.x - s, point.y - s, point.z - s,
                s * 2F, s * 2F, s * 2F, 0.2F, 0.9F, 1F);
        }
    }


    private boolean isHidden(int x, int y, int z)
    {
        return this.occludingNeighbour(x + 1, y, z)
            && this.occludingNeighbour(x - 1, y, z)
            && this.occludingNeighbour(x, y + 1, z)
            && this.occludingNeighbour(x, y - 1, z)
            && this.occludingNeighbour(x, y, z + 1)
            && this.occludingNeighbour(x, y, z - 1);
    }


    private boolean occludingNeighbour(int x, int y, int z)
    {
        int idx = this.posToIndex.get(BlockPos.asLong(x, y, z));

        return idx >= 0 && this.occludes[idx] && this.progress[idx] == 0F;
    }


    private Vector3f localBoundsCenterTop(List<DestructionBlock> blocks)
    {
        if (this.lightBoundsList == blocks && this.lightBoundsSize == blocks.size())
        {
            return this.lightSample;
        }

        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (DestructionBlock block : blocks)
        {
            minX = Math.min(minX, block.x.get());
            minZ = Math.min(minZ, block.z.get());
            maxX = Math.max(maxX, block.x.get());
            maxY = Math.max(maxY, block.y.get());
            maxZ = Math.max(maxZ, block.z.get());
        }

        this.lightBoundsList = blocks;
        this.lightBoundsSize = blocks.size();
        this.lightSample.set((minX + maxX + 1) * 0.5F, maxY + 1.5F, (minZ + maxZ + 1) * 0.5F);

        return this.lightSample;
    }


    private void ensureOcclusionCache(List<DestructionBlock> blocks)
    {
        int size = blocks.size();

        if (blocks == this.cachedList && size == this.cachedSize)
        {
            return;
        }

        this.cachedList = blocks;
        this.cachedSize = size;

        if (this.occludes.length < size)
        {
            this.occludes = new boolean[size];
            this.progress = new float[size];
        }

        this.posToIndex.clear();

        for (int i = 0; i < size; i++)
        {
            DestructionBlock block = blocks.get(i);

            this.posToIndex.put(BlockPos.asLong(block.x.get(), block.y.get(), block.z.get()), i);
            this.occludes[i] = isOccluder(block.blockState());
        }
    }


    public static boolean isOccluder(BlockState state)
    {
        Boolean cached = OCCLUDES.get(state);

        if (cached == null)
        {
            boolean occluder;

            try
            {
                occluder = state.isOpaqueFullCube(EmptyBlockView.INSTANCE, BlockPos.ORIGIN);
            }
            catch (Exception e)
            {
                occluder = false;
            }

            cached = occluder;
            OCCLUDES.put(state, cached);
        }

        return cached;
    }
}
