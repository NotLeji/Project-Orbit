package mchorse.bbs_mod.vfx.destruction;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.physics.destruction.FormDestructionConfig;
import mchorse.bbs_mod.physics.destruction.FormDestructionState;
import mchorse.bbs_mod.physics.destruction.FormDestructions;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.vfx.forms.FormDestructionProperties;
import mchorse.bbs_mod.vfx.smear.SmearCharacterState;
import mchorse.bbs_mod.vfx.smear.SmearRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Intercepts {@link FormUtilsClient#render} to draw universal per-form VFX destruction
 * and live ProjectScene physics destruction shards using standard Iris-compatible RenderLayers.
 */
public final class FormDestructionRenderer
{
    public static final int STATUS_NONE = 0;
    public static final int STATUS_BAKING = 1;
    public static final int STATUS_READY = 2;
    public static final int STATUS_UNAVAILABLE = 3;

    private static final Map<Form, CachedState> CACHE = new WeakHashMap<>();
    private static volatile int recaptureNonce;
    private static Identifier whiteTextureId;


    public static void requestRecapture()
    {
        recaptureNonce += 1;
        CACHE.clear();
    }


    public static int getStatus(Form form)
    {
        CachedState state = CACHE.get(form);

        return state == null ? STATUS_NONE : state.status;
    }


    public static int getShardCount(Form form)
    {
        CachedState state = CACHE.get(form);

        return state == null || state.shards == null ? 0 : state.shards.size();
    }


    public static float getBakeDuration(Form form)
    {
        CachedState state = CACHE.get(form);

        return state == null ? 0F : state.bakeDuration;
    }


    /**
     * Renders either the live physics-broken shards, the VFX destruction shards,
     * or delegates directly to {@link SmearRenderer#render} with zero overhead when intact.
     */
    public static void render(FormRenderer<?> renderer, FormRenderingContext context)
    {
        Form form = renderer.getForm();

        if (form == null || context.stencilMap != null || FormMeshCapture.isCapturing()
            || !FormDestructionProperties.supportsFormDestruction(form))
        {
            SmearRenderer.render(renderer, context);

            return;
        }

        FormDestructionState liveState = FormDestructions.state(form);

        if (liveState != null && liveState.isBroken())
        {
            renderLiveState(form, liveState, context);

            return;
        }

        FormDestructionProperties sourceProps = resolveSourceProps(form, context);
        Float runtimeD = form.vfxDestruction().destruction.getRuntimeValue();
        float d = runtimeD != null ? runtimeD : (sourceProps == null ? 0F : sourceProps.destruction.get());

        if (sourceProps == null || !sourceProps.enabled.get() || d <= 0F)
        {
            if (d <= 0F)
            {
                CachedState cached = CACHE.get(form);

                if (cached != null)
                {
                    cached.particlesEmitted = false;
                    cached.snapshot = null;
                    cached.shards = null;
                }
            }

            SmearRenderer.render(renderer, context);

            return;
        }

        renderVfxDestruction(form, sourceProps, d, context);
    }


    private static void renderLiveState(Form form, FormDestructionState liveState, FormRenderingContext context)
    {
        MeshBundle bundle = liveState.getMeshHandle() instanceof MeshBundle existing ? existing : null;

        if (bundle == null || bundle.snapshot == null || bundle.shards == null)
        {
            FormMeshSnapshot snapshot = FormMeshCapture.capture(form, context, true);

            if (snapshot == null || snapshot.isEmpty())
            {
                return;
            }

            int style = liveState.subMode == FormDestructionConfig.SubMode.INTACT_SHATTER
                ? FormDestructions.get(form).fractureStyle()
                : FormDestructionProperties.STYLE_LIMB;
            List<MeshFractureEngine.FractureShard> rawShards = MeshFractureEngine.fracture(
                snapshot.mesh,
                style,
                Math.min(liveState.count(), FormDestructions.MAX_LIVE_BODIES),
                0,
                0.15F
            );
            List<MeshFractureEngine.FractureShard> aligned = alignShardsToState(snapshot, rawShards, liveState);

            bundle = new MeshBundle(snapshot, aligned);
            liveState.setMeshHandle(bundle);
        }

        context.stack.push();
        MatrixStackUtils.applyTransform(context.stack, form.transform.get());

        Vector3f localPos = new Vector3f();
        Quaternionf localRot = new Quaternionf();
        int count = Math.min(liveState.count(), bundle.shards.size());
        FormDestructionProperties props = resolveSourceProps(form, context);
        boolean customInner = props != null && props.customInnerColor.get();
        int innerRgb = props == null ? FormDestructionProperties.DEFAULT_INNER_COLOR.getRGBColor() : props.innerColor.get().getRGBColor();

        for (int i = 0; i < count; i++)
        {
            MeshFractureEngine.FractureShard shard = bundle.shards.get(i);

            if (shard == null || liveState.isShattered(i))
            {
                continue;
            }

            Vector3f pivot = liveState.restCentroids[i];

            liveState.pieceLocalPose(i, context.transition, localPos, localRot);

            context.stack.push();
            context.stack.translate(localPos.x, localPos.y, localPos.z);
            context.stack.multiply(localRot);
            context.stack.translate(-pivot.x, -pivot.y, -pivot.z);
            drawShard(bundle.snapshot, shard, context, customInner, innerRgb, 1F);
            context.stack.pop();
        }

        context.stack.pop();
    }


    private static List<MeshFractureEngine.FractureShard> alignShardsToState(
        FormMeshSnapshot snapshot,
        List<MeshFractureEngine.FractureShard> rawShards,
        FormDestructionState liveState
    )
    {
        if (liveState.subMode == FormDestructionConfig.SubMode.INTACT_SHATTER)
        {
            return rawShards;
        }

        Map<String, MeshFractureEngine.FractureShard> byBone = new HashMap<>();

        for (MeshFractureEngine.FractureShard shard : rawShards)
        {
            if (shard.boneId() >= 0 && shard.boneId() < snapshot.mesh.boneNames.size())
            {
                byBone.put(snapshot.mesh.boneNames.get(shard.boneId()), shard);
            }
        }

        List<MeshFractureEngine.FractureShard> aligned = new ArrayList<>(liveState.count());

        for (int i = 0; i < liveState.count(); i++)
        {
            String label = liveState.pieceLabels.get(i);
            MeshFractureEngine.FractureShard match = byBone.get(label);

            aligned.add(match != null ? match : (i < rawShards.size() ? rawShards.get(i) : null));
        }

        return aligned;
    }


    private static void renderVfxDestruction(Form form, FormDestructionProperties props, float d, FormRenderingContext context)
    {
        CachedState state = CACHE.computeIfAbsent(form, (k) -> new CachedState());
        int style = props.fractureStyle.get();
        int pieceCount = props.effectivePieceCount();
        int seed = props.seed.get();
        float jitter = props.shatterJitter.get();
        boolean includeParts = props.includeBodyParts.get();
        boolean needsCapture = state.snapshot == null
            || state.nonce != recaptureNonce
            || state.includeParts != includeParts;

        if (needsCapture)
        {
            FormMeshSnapshot snapshot = FormMeshCapture.capture(form, context, includeParts);

            if (snapshot == null || snapshot.isEmpty())
            {
                BBSLog.warnOnce("form-empty-capture-" + form.getFormIdOrName(), "DESTRUCTION", "FORM_EMPTY_CAPTURE", "form", form.getFormIdOrName());

                return;
            }

            state.snapshot = snapshot;
            state.nonce = recaptureNonce;
            state.includeParts = includeParts;
            state.shards = null;
        }

        boolean needsFracture = state.shards == null
            || state.style != style
            || state.pieceCount != pieceCount
            || state.seed != seed
            || Math.abs(state.jitter - jitter) > 1e-4F;

        if (needsFracture)
        {
            state.shards = MeshFractureEngine.fracture(state.snapshot.mesh, style, pieceCount, seed, jitter);
            state.style = style;
            state.pieceCount = pieceCount;
            state.seed = seed;
            state.jitter = jitter;
            state.computeBounds();
        }

        if (state.shards == null || state.shards.isEmpty())
        {
            return;
        }

        FormDestructionBake.Bake bake = null;

        if (props.physicsMode.get())
        {
            double ax = context.entity == null ? 0D : context.entity.getX();
            double ay = context.entity == null ? 0D : context.entity.getY();
            double az = context.entity == null ? 0D : context.entity.getZ();
            long key = FormDestructionBake.bakeKey(
                state.snapshot.contentHash,
                props,
                state.shards.size(),
                state.minY,
                (int) Math.floor(ax),
                (int) Math.floor(ay),
                (int) Math.floor(az)
            );

            bake = FormDestructionBake.cached(key);

            if (bake == null)
            {
                if (!FormDestructionBake.isPending(key))
                {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    FormDestructionBake.BakeInput input = FormDestructionBake.snapshotInput(
                        state.shards, props, state.minY, mc.world, ax, ay, az
                    );

                    FormDestructionBake.request(key, input);
                }

                state.status = FormDestructionBake.hasError(key) ? STATUS_UNAVAILABLE : STATUS_BAKING;
            }
            else
            {
                state.status = STATUS_READY;
                state.bakeDuration = bake.duration;
            }
        }
        else
        {
            state.status = STATUS_NONE;
        }

        if (props.shatterParticles.get() && !state.particlesEmitted && context.entity != null)
        {
            emitDustBurst(context, state, props.shatterParticleCount.get());
            state.particlesEmitted = true;
        }

        boolean customInner = props.customInnerColor.get();
        int innerRgb = props.innerColor.get().getRGBColor();
        float fadeScale = props.shatterFade.get() && d > 0.72F
            ? Math.max(0.05F, 1F - (d - 0.72F) / 0.28F)
            : 1F;

        context.stack.push();
        MatrixStackUtils.applyTransform(context.stack, form.transform.get());

        Vector3f pos = new Vector3f();
        Quaternionf rot = new Quaternionf();

        for (int i = 0; i < state.shards.size(); i++)
        {
            MeshFractureEngine.FractureShard shard = state.shards.get(i);

            if (bake != null && i < bake.units)
            {
                bake.sample(i, d, pos, rot);
            }
            else
            {
                FormDestructionBake.sampleParametric(shard, i, props, state.centerX, state.centerY, state.centerZ, state.maxDist, d, pos, rot);
            }

            context.stack.push();
            context.stack.translate(pos.x, pos.y, pos.z);
            context.stack.multiply(rot);

            if (fadeScale < 0.999F)
            {
                context.stack.scale(fadeScale, fadeScale, fadeScale);
            }

            context.stack.translate(-shard.cx(), -shard.cy(), -shard.cz());
            drawShard(state.snapshot, shard, context, customInner, innerRgb, fadeScale);
            context.stack.pop();
        }

        context.stack.pop();
    }


    private static void drawShard(FormMeshSnapshot snapshot, MeshFractureEngine.FractureShard shard,
        FormRenderingContext context, boolean customInner, int innerRgb, float alphaMul)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        MatrixStack.Entry entry = context.stack.peek();
        Matrix4f posMat = entry.getPositionMatrix();
        int light = context.light;
        int overlay = context.overlay;
        Identifier whiteId = getWhiteTextureId();

        for (int b = 0; b < snapshot.batches.size(); b++)
        {
            boolean any = false;

            for (MeshFractureEngine.RawTriangle tri : shard.exterior())
            {
                if (tri.batchIndex() == b)
                {
                    any = true;
                    break;
                }
            }

            if (!any)
            {
                continue;
            }

            FormMeshSnapshot.Batch batch = snapshot.batches.get(b);
            RenderLayer layer;

            if (batch.identifier() != null)
            {
                layer = batch.layer() == FormMeshSnapshot.LayerKind.TRANSLUCENT
                    ? RenderLayer.getEntityTranslucent(batch.identifier())
                    : RenderLayer.getEntityCutoutNoCull(batch.identifier());
            }
            else if (batch.link() != null)
            {
                Texture tex = BBSModClient.getTextures().getTexture(batch.link());

                if (tex == null)
                {
                    continue;
                }

                int glId = tex.id;

                CustomVertexConsumerProvider.hijackVertexFormat((l) -> RenderSystem.setShaderTexture(0, glId));
                layer = batch.layer() == FormMeshSnapshot.LayerKind.TRANSLUCENT
                    ? RenderLayer.getEntityTranslucent(whiteId)
                    : RenderLayer.getEntityCutoutNoCull(whiteId);
            }
            else
            {
                layer = RenderLayer.getEntitySolid(whiteId);
            }

            try
            {
                VertexConsumer vc = consumers.getBuffer(layer);

                for (MeshFractureEngine.RawTriangle tri : shard.exterior())
                {
                    if (tri.batchIndex() == b)
                    {
                        emitTriangle(vc, entry, posMat, tri, tri.argb(), alphaMul, light, overlay);
                    }
                }

                consumers.draw();
            }
            finally
            {
                CustomVertexConsumerProvider.clearRunnables();
            }
        }

        if (!shard.caps().isEmpty())
        {
            int capRgb = customInner ? innerRgb : shard.dominantRgb();
            int capArgb = 0xFF000000 | (capRgb & 0xFFFFFF);

            /* Push caps slightly back in depth so coplanar outer textured faces never Z-fight. */
            RenderSystem.enablePolygonOffset();
            RenderSystem.polygonOffset(1.5F, 2.0F);

            try
            {
                VertexConsumer vc = consumers.getBuffer(RenderLayer.getEntityCutoutNoCull(whiteId));

                for (MeshFractureEngine.RawTriangle tri : shard.caps())
                {
                    emitTriangle(vc, entry, posMat, tri, capArgb, alphaMul, light, overlay);
                }

                consumers.draw();
            }
            finally
            {
                RenderSystem.polygonOffset(0F, 0F);
                RenderSystem.disablePolygonOffset();
            }
        }
    }


    private static void emitTriangle(VertexConsumer vc, MatrixStack.Entry entry, Matrix4f posMat,
        MeshFractureEngine.RawTriangle tri, int argb, float alphaMul, int light, int overlay)
    {
        int a = Math.max(0, Math.min(255, Math.round(((argb >>> 24) & 0xFF) * alphaMul)));
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        vc.vertex(posMat, tri.x0(), tri.y0(), tri.z0()).color(r, g, b, a).texture(tri.u0(), tri.v0()).overlay(overlay).light(light).normal(entry, tri.nx0(), tri.ny0(), tri.nz0());
        vc.vertex(posMat, tri.x1(), tri.y1(), tri.z1()).color(r, g, b, a).texture(tri.u1(), tri.v1()).overlay(overlay).light(light).normal(entry, tri.nx1(), tri.ny1(), tri.nz1());
        vc.vertex(posMat, tri.x2(), tri.y2(), tri.z2()).color(r, g, b, a).texture(tri.u2(), tri.v2()).overlay(overlay).light(light).normal(entry, tri.nx2(), tri.ny2(), tri.nz2());
        vc.vertex(posMat, tri.x2(), tri.y2(), tri.z2()).color(r, g, b, a).texture(tri.u2(), tri.v2()).overlay(overlay).light(light).normal(entry, tri.nx2(), tri.ny2(), tri.nz2());
    }


    private static void emitDustBurst(FormRenderingContext context, CachedState state, int count)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.world == null)
        {
            return;
        }

        double x = context.entity.getX() + state.centerX;
        double y = context.entity.getY() + state.centerY;
        double z = context.entity.getZ() + state.centerZ;
        Vector3f color = new Vector3f(0.75F, 0.72F, 0.68F);

        for (int i = 0; i < count; i++)
        {
            double ox = (mc.world.random.nextDouble() - 0.5D) * 0.8D;
            double oy = (mc.world.random.nextDouble() - 0.5D) * 1.2D;
            double oz = (mc.world.random.nextDouble() - 0.5D) * 0.8D;

            mc.world.addParticle(new DustParticleEffect(color, 1F), x + ox, y + oy, z + oz, ox * 0.3D, 0.1D, oz * 0.3D);
        }
    }


    private static FormDestructionProperties resolveSourceProps(Form form, FormRenderingContext context)
    {
        if (context.entity != null && SmearCharacterState.has(context.entity) && SmearCharacterState.replay.form.get() != null)
        {
            return SmearCharacterState.replay.form.get().vfxDestruction();
        }

        return form.vfxDestruction();
    }


    private static Identifier getWhiteTextureId()
    {
        if (whiteTextureId == null)
        {
            NativeImage image = new NativeImage(1, 1, false);

            image.setColor(0, 0, 0xFFFFFFFF);
            NativeImageBackedTexture tex = new NativeImageBackedTexture(image);

            whiteTextureId = Identifier.of("bbs", "dynamic/destruction_white");
            MinecraftClient.getInstance().getTextureManager().registerTexture(whiteTextureId, tex);
        }

        return whiteTextureId;
    }


    private FormDestructionRenderer()
    {}


    private record MeshBundle(FormMeshSnapshot snapshot, List<MeshFractureEngine.FractureShard> shards)
    {}


    private static final class CachedState
    {
        FormMeshSnapshot snapshot;
        List<MeshFractureEngine.FractureShard> shards;
        int nonce = -1;
        boolean includeParts;
        int style = -1;
        int pieceCount = -1;
        int seed = Integer.MIN_VALUE;
        float jitter = -1F;
        float minY;
        float centerX;
        float centerY;
        float centerZ;
        float maxDist;
        int status = STATUS_NONE;
        float bakeDuration;
        boolean particlesEmitted;


        void computeBounds()
        {
            float sx = 0F;
            float sy = 0F;
            float sz = 0F;
            float my = Float.POSITIVE_INFINITY;

            for (MeshFractureEngine.FractureShard s : this.shards)
            {
                sx += s.cx();
                sy += s.cy();
                sz += s.cz();
                my = Math.min(my, s.cy() - s.hy());
            }

            int n = Math.max(1, this.shards.size());

            this.centerX = sx / n;
            this.centerY = sy / n;
            this.centerZ = sz / n;
            this.minY = Float.isFinite(my) ? my : 0F;

            float md = 0F;

            for (MeshFractureEngine.FractureShard s : this.shards)
            {
                float dx = s.cx() - this.centerX;
                float dy = s.cy() - this.centerY;
                float dz = s.cz() - this.centerZ;
                float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

                if (d > md)
                {
                    md = d;
                }
            }

            this.maxDist = md;
        }
    }
}
