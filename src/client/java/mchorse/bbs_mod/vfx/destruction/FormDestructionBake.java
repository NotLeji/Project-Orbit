package mchorse.bbs_mod.vfx.destruction;

import com.github.stephengold.joltjni.BodyCreationSettings;
import com.github.stephengold.joltjni.BodyInterface;
import com.github.stephengold.joltjni.BoxShape;
import com.github.stephengold.joltjni.BroadPhaseLayerInterfaceTable;
import com.github.stephengold.joltjni.FixedConstraint;
import com.github.stephengold.joltjni.FixedConstraintSettings;
import com.github.stephengold.joltjni.JobSystem;
import com.github.stephengold.joltjni.JobSystemSingleThreaded;
import com.github.stephengold.joltjni.ObjectLayerPairFilterTable;
import com.github.stephengold.joltjni.ObjectVsBroadPhaseLayerFilterTable;
import com.github.stephengold.joltjni.PhysicsSystem;
import com.github.stephengold.joltjni.Quat;
import com.github.stephengold.joltjni.RVec3;
import com.github.stephengold.joltjni.TempAllocator;
import com.github.stephengold.joltjni.TempAllocatorImplWithMallocFallback;
import com.github.stephengold.joltjni.Vec3;
import com.github.stephengold.joltjni.enumerate.EActivation;
import com.github.stephengold.joltjni.enumerate.EConstraintSpace;
import com.github.stephengold.joltjni.enumerate.EMotionQuality;
import com.github.stephengold.joltjni.enumerate.EMotionType;
import mchorse.bbs_mod.physics.engine.JoltEngine;
import mchorse.bbs_mod.physics.engine.PhysicsLayers;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.vfx.forms.FormDestructionProperties;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Self-contained Jolt physics bake and deterministic parametric evaluator
 * for per-form VFX destruction ({@link FormDestructionProperties}).
 */
public final class FormDestructionBake
{
    public static volatile int rebakeNonce;
    private static final Set<Long> FAILED = ConcurrentHashMap.newKeySet();

    private static final float SAMPLE_HZ = 30F;
    private static final float FIXED_DT = 1F / 60F;
    private static final int FLOATS_PER_SHARD = 7;
    private static final int MAX_CACHE_ENTRIES = 32;
    private static final int JOB_QUEUE = 1024;
    private static final int MAX_WORLD_COLLIDERS = 512;
    private static final int LAYER_STATIC = 0;
    private static final int LAYER_MOVING = 1;

    private static final LinkedHashMap<Long, Bake> CACHE = new LinkedHashMap<>(16, 0.75F, true);
    private static final Set<Long> PENDING = ConcurrentHashMap.newKeySet();

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor((r) ->
    {
        Thread thread = new Thread(r, "bbsvfx-form-destruction");

        thread.setDaemon(true);

        return thread;
    });


    public static void clearCache()
    {
        rebakeNonce += 1;
        FAILED.clear();

        synchronized (CACHE)
        {
            CACHE.clear();
        }
    }


    public static boolean hasError(long key)
    {
        return FAILED.contains(key);
    }


    public static Bake cached(long key)
    {
        synchronized (CACHE)
        {
            return CACHE.get(key);
        }
    }


    public static boolean isPending(long key)
    {
        return PENDING.contains(key);
    }


    public static long bakeKey(long meshHash, FormDestructionProperties props, int shardCount, float groundY, int worldX, int worldY, int worldZ)
    {
        long h = meshHash;

        h = h * 31L + shardCount;
        h = h * 31L + rebakeNonce;
        h = h * 31L + props.fractureStyle.get();
        h = h * 31L + props.seed.get();
        h = h * 31L + Float.floatToRawIntBits(props.physDuration.get());
        h = h * 31L + Float.floatToRawIntBits(props.physGravity.get());
        h = h * 31L + Float.floatToRawIntBits(props.physFriction.get());
        h = h * 31L + Float.floatToRawIntBits(props.physBounciness.get());
        h = h * 31L + (props.physGround.get() ? 1 : 0);
        h = h * 31L + (props.physWorld.get() ? 2 : 0);
        h = h * 31L + Float.floatToRawIntBits(props.dirYaw.get());
        h = h * 31L + Float.floatToRawIntBits(props.dirPitch.get());
        h = h * 31L + Float.floatToRawIntBits(props.dirStrength.get());
        h = h * 31L + Float.floatToRawIntBits(props.radialStrength.get());
        h = h * 31L + Float.floatToRawIntBits(props.randomAmount.get());
        h = h * 31L + Float.floatToRawIntBits(props.rotationAmount.get());
        h = h * 31L + Float.floatToRawIntBits(props.pointX.get());
        h = h * 31L + Float.floatToRawIntBits(props.pointY.get());
        h = h * 31L + Float.floatToRawIntBits(props.pointZ.get());
        h = h * 31L + (props.physExplosionEnabled.get() ? 4 : 0);
        h = h * 31L + Float.floatToRawIntBits(props.physExplosionStrength.get());
        h = h * 31L + Float.floatToRawIntBits(props.physExplosionRadius.get());
        h = h * 31L + Float.floatToRawIntBits(props.physExplosionCone.get());
        h = h * 31L + (props.physWave.get() ? 8 : 0);
        h = h * 31L + Float.floatToRawIntBits(props.physWaveTime.get());
        h = h * 31L + (props.invertOrder.get() ? 16 : 0);
        h = h * 31L + (props.physSupport.get() ? 32 : 0);
        h = h * 31L + props.physClusterSize.get();
        h = h * 31L + Float.floatToRawIntBits(props.physClusterStrength.get());
        h = h * 31L + props.physMaxBodies.get();
        h = h * 31L + Float.floatToRawIntBits(props.physWorldMargin.get());
        h = h * 31L + Float.floatToRawIntBits(groundY);
        h = h * 31L + worldX * 73856093L + worldY * 19349663L + worldZ * 83492791L;

        return h;
    }


    public static BakeInput snapshotInput(List<MeshFractureEngine.FractureShard> shards,
        FormDestructionProperties props, float groundY, World world, double actorX, double actorY, double actorZ)
    {
        int cap = props.physMaxBodies.get() > 0
            ? Math.min(FormDestructionProperties.MAX_BAKE_BODIES, props.physMaxBodies.get())
            : FormDestructionProperties.MAX_BAKE_BODIES;
        int n = Math.min(shards.size(), cap);
        float[] cx = new float[n];
        float[] cy = new float[n];
        float[] cz = new float[n];
        float[] hx = new float[n];
        float[] hy = new float[n];
        float[] hz = new float[n];
        float sumX = 0F;
        float sumY = 0F;
        float sumZ = 0F;

        for (int i = 0; i < n; i++)
        {
            MeshFractureEngine.FractureShard s = shards.get(i);

            cx[i] = s.cx();
            cy[i] = s.cy();
            cz[i] = s.cz();
            hx[i] = Math.max(0.02F, Math.min(0.45F, s.hx() * 0.65F));
            hy[i] = Math.max(0.02F, Math.min(0.45F, s.hy() * 0.65F));
            hz[i] = Math.max(0.02F, Math.min(0.45F, s.hz() * 0.65F));
            sumX += cx[i];
            sumY += cy[i];
            sumZ += cz[i];
        }

        List<float[]> colliders = new ArrayList<>();

        if (props.physWorld.get() && world != null)
        {
            int margin = Math.max(2, Math.min(12, props.physWorldMargin.get() > 0F ? Math.round(props.physWorldMargin.get()) : 4));
            int bx = (int) Math.floor(actorX);
            int by = (int) Math.floor(actorY);
            int bz = (int) Math.floor(actorZ);
            BlockPos.Mutable pos = new BlockPos.Mutable();

            for (int dx = -margin; dx <= margin && colliders.size() < MAX_WORLD_COLLIDERS; dx++)
            {
                for (int dz = -margin; dz <= margin && colliders.size() < MAX_WORLD_COLLIDERS; dz++)
                {
                    for (int dy = -2; dy <= 2 && colliders.size() < MAX_WORLD_COLLIDERS; dy++)
                    {
                        pos.set(bx + dx, by + dy, bz + dz);
                        BlockState state = world.getBlockState(pos);

                        if (!state.isAir() && !state.getCollisionShape(world, pos).isEmpty())
                        {
                            colliders.add(new float[]
                            {
                                (float) (pos.getX() + 0.5D - actorX),
                                (float) (pos.getY() + 0.5D - actorY),
                                (float) (pos.getZ() + 0.5D - actorZ)
                            });
                        }
                    }
                }
            }
        }

        BakeInput input = new BakeInput();

        input.count = n;
        input.cx = cx;
        input.cy = cy;
        input.cz = cz;
        input.hx = hx;
        input.hy = hy;
        input.hz = hz;
        input.centerX = n > 0 ? sumX / n : 0F;
        input.centerY = n > 0 ? sumY / n : 0F;
        input.centerZ = n > 0 ? sumZ / n : 0F;
        input.groundY = groundY;
        input.ground = props.physGround.get();
        input.worldColliders = colliders;
        input.duration = Math.max(0.5F, Math.min(60F, props.physDuration.get()));
        input.gravity = props.physGravity.get();
        input.friction = props.physFriction.get();
        input.restitution = props.physBounciness.get();
        input.dirYaw = props.dirYaw.get();
        input.dirPitch = props.dirPitch.get();
        input.dirStrength = props.dirStrength.get();
        input.radialStrength = props.radialStrength.get();
        input.randomAmount = props.randomAmount.get();
        input.rotationAmount = props.rotationAmount.get();
        input.seed = props.seed.get();
        input.pointX = props.pointX.get();
        input.pointY = props.pointY.get();
        input.pointZ = props.pointZ.get();
        input.explosionStrength = props.effectiveExplosionStrength();
        input.explosionRadius = Math.max(1F, props.physExplosionRadius.get());
        input.explosionCone = props.physExplosionCone.get();
        input.wave = props.physWave.get();
        input.waveTime = Math.max(0F, props.physWaveTime.get());
        input.invertOrder = props.invertOrder.get();
        input.support = props.physSupport.get();
        input.clusterSize = props.physClusterSize.get();
        input.clusterStrength = props.physClusterStrength.get();

        return input;
    }


    public static void request(long key, BakeInput input)
    {
        if (input == null || input.count <= 0 || cached(key) != null || !PENDING.add(key))
        {
            return;
        }

        if (!JoltEngine.available())
        {
            FAILED.add(key);
            PENDING.remove(key);

            return;
        }

        WORKER.submit(() ->
        {
            try
            {
                Bake bake = simulate(input);

                FAILED.remove(key);

                synchronized (CACHE)
                {
                    CACHE.put(key, bake);

                    while (CACHE.size() > MAX_CACHE_ENTRIES)
                    {
                        Long oldest = CACHE.keySet().iterator().next();

                        CACHE.remove(oldest);
                    }
                }

                BBSLog.info("DESTRUCTION", "FORM_BAKE_READY",
                    "shards", bake.units,
                    "steps", bake.steps,
                    "duration", String.format(Locale.ROOT, "%.2f", bake.duration));
            }
            catch (Throwable e)
            {
                FAILED.add(key);
                BBSLog.error("DESTRUCTION", "FORM_BAKE_FAIL", e);
            }
            finally
            {
                PENDING.remove(key);
            }
        });
    }


    /**
     * Evaluates deterministic parametric displacement and rotation (Normal or Point Wave mode).
     */
    public static void sampleParametric(MeshFractureEngine.FractureShard shard, int index,
        FormDestructionProperties props, float centerX, float centerY, float centerZ, float maxDist,
        float destruction, Vector3f outPos, Quaternionf outRot)
    {
        float d = Math.max(0F, Math.min(1F, destruction));
        int seed = props.seed.get();
        float localD = d;

        if (props.pointMode.get())
        {
            float px = shard.cx() - props.pointX.get();
            float py = shard.cy() - props.pointY.get();
            float pz = shard.cz() - props.pointZ.get();
            float dist = (float) Math.sqrt(px * px + py * py + pz * pz);
            float norm = maxDist > 1e-4F ? Math.min(1F, dist / maxDist) : 0F;

            if (props.invertOrder.get())
            {
                norm = 1F - norm;
            }

            float stagger = props.stagger.get();
            float start = norm * stagger * 0.7F;
            float span = Math.max(0.2F, 1F - stagger * 0.7F);

            localD = Math.max(0F, Math.min(1F, (d - start) / span));

            float pull = props.pointStrength.get() * localD;

            if (dist > 1e-4F)
            {
                float sign = props.pointAway.get() ? 1F : -1F;

                outPos.set(
                    shard.cx() + (px / dist) * pull * sign,
                    shard.cy() + (py / dist) * pull * sign,
                    shard.cz() + (pz / dist) * pull * sign
                );
            }
            else
            {
                outPos.set(shard.cx(), shard.cy(), shard.cz());
            }
        }
        else
        {
            float[] dir = dirFromYawPitch(props.dirYaw.get(), props.dirPitch.get());
            float rx = shard.cx() - centerX;
            float ry = shard.cy() - centerY;
            float rz = shard.cz() - centerZ;
            float rLen = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);

            if (rLen > 1e-4F)
            {
                rx /= rLen;
                ry /= rLen;
                rz /= rLen;
            }
            else
            {
                rx = 0F;
                ry = 1F;
                rz = 0F;
            }

            float dirAmt = props.dirStrength.get() * localD;
            float radAmt = props.radialStrength.get() * localD;

            outPos.set(
                shard.cx() + dir[0] * dirAmt + rx * radAmt,
                shard.cy() + dir[1] * dirAmt + ry * radAmt,
                shard.cz() + dir[2] * dirAmt + rz * radAmt
            );
        }

        float rndAmt = props.randomAmount.get() * localD;
        Vector3f rnd = randomUnit(seed, index);

        outPos.add(rnd.x * rndAmt, rnd.y * rndAmt, rnd.z * rndAmt);

        float rotAmt = props.rotationAmount.get() * localD;
        Vector3f axis = randomUnit(seed ^ 0x5A3C, index + 17);
        float angle = rotAmt * (float) (Math.PI * 2D) * (0.5F + 0.5F * hash01(seed ^ index, 7));

        outRot.fromAxisAngleRad(axis.x, axis.y, axis.z, angle);
    }


    private static Bake simulate(BakeInput in)
    {
        int n = in.count;
        int statics = (in.ground ? 1 : 0) + in.worldColliders.size();
        int[] limits = DestructionPhysics.computeSystemLimits(n, statics);
        int tempBytes = DestructionPhysics.computeTempAllocatorBytes(limits[0]);

        TempAllocator allocator = new TempAllocatorImplWithMallocFallback(tempBytes);
        JobSystem jobs = new JobSystemSingleThreaded(JOB_QUEUE);
        BroadPhaseLayerInterfaceTable broadPhase = new BroadPhaseLayerInterfaceTable(2, 2);
        ObjectLayerPairFilterTable pairFilter = new ObjectLayerPairFilterTable(2);

        broadPhase.mapObjectToBroadPhaseLayer(LAYER_STATIC, 0);
        broadPhase.mapObjectToBroadPhaseLayer(LAYER_MOVING, 1);
        pairFilter.enableCollision(LAYER_STATIC, LAYER_MOVING);
        pairFilter.enableCollision(LAYER_MOVING, LAYER_MOVING);

        ObjectVsBroadPhaseLayerFilterTable objVsBp = new ObjectVsBroadPhaseLayerFilterTable(broadPhase, 2, pairFilter, 2);

        PhysicsSystem system = new PhysicsSystem();

        system.init(limits[0], 0, limits[1], limits[2], broadPhase, objVsBp, pairFilter);
        system.setGravity(new Vec3(0F, -in.gravity, 0F));

        BodyInterface bodies = system.getBodyInterface();
        List<Integer> createdIds = new ArrayList<>(n + statics);
        List<FixedConstraint> constraints = new ArrayList<>();
        float[] releaseTime = new float[n];
        boolean[] dynamic = new boolean[n];

        try
        {
            int[] bodyIds = createBakeBodies(bodies, in, createdIds, releaseTime, dynamic);

            if (in.clusterSize > 1)
            {
                createClusterConstraints(system, bodies, bodyIds, in, constraints);
            }

            system.optimizeBroadPhase();

            return stepBakeWorld(system, bodies, allocator, jobs, bodyIds, releaseTime, dynamic, in);
        }
        finally
        {
            for (FixedConstraint c : constraints)
            {
                system.removeConstraint(c);
                c.close();
            }

            for (int id : createdIds)
            {
                bodies.removeBody(id);
                bodies.destroyBody(id);
            }

            system.close();
            jobs.close();
            objVsBp.close();
            broadPhase.close();
            pairFilter.close();
            allocator.close();
        }
    }


    private static int[] createBakeBodies(BodyInterface bodies, BakeInput in, List<Integer> createdIds, float[] releaseTime, boolean[] dynamic)
    {
        int n = in.count;

        if (in.ground)
        {
            BodyCreationSettings floor = new BodyCreationSettings(
                new BoxShape(64F, 0.5F, 64F),
                new RVec3(in.centerX, in.groundY - 0.5D, in.centerZ),
                Quat.sIdentity(),
                EMotionType.Static,
                LAYER_STATIC
            );

            floor.setFriction(in.friction);
            floor.setRestitution(in.restitution);
            createdIds.add(bodies.createAndAddBody(floor, EActivation.DontActivate));
        }

        for (float[] col : in.worldColliders)
        {
            BodyCreationSettings block = new BodyCreationSettings(
                new BoxShape(0.5F, 0.5F, 0.5F),
                new RVec3(col[0], col[1], col[2]),
                Quat.sIdentity(),
                EMotionType.Static,
                LAYER_STATIC
            );

            block.setFriction(in.friction);
            block.setRestitution(in.restitution);
            createdIds.add(bodies.createAndAddBody(block, EActivation.DontActivate));
        }

        int[] bodyIds = new int[n];
        float maxDist = 0F;

        for (int i = 0; i < n; i++)
        {
            float d = dist(in.cx[i], in.cy[i], in.cz[i], in.pointX, in.pointY, in.pointZ);

            if (d > maxDist)
            {
                maxDist = d;
            }
        }

        for (int i = 0; i < n; i++)
        {
            float norm = maxDist > 1e-4F ? dist(in.cx[i], in.cy[i], in.cz[i], in.pointX, in.pointY, in.pointZ) / maxDist : 0F;

            if (in.invertOrder)
            {
                norm = 1F - norm;
            }

            releaseTime[i] = in.wave ? norm * in.waveTime : 0F;

            boolean startKinematic = in.wave || in.support;
            BoxShape shape = new BoxShape(
                new Vec3(in.hx[i], in.hy[i], in.hz[i]),
                Math.min(0.01F, Math.min(in.hx[i], Math.min(in.hy[i], in.hz[i])) * 0.5F)
            );
            BodyCreationSettings settings = new BodyCreationSettings(
                shape,
                new RVec3(in.cx[i], in.cy[i], in.cz[i]),
                Quat.sIdentity(),
                startKinematic ? EMotionType.Kinematic : EMotionType.Dynamic,
                startKinematic ? LAYER_STATIC : LAYER_MOVING
            );

            settings.setFriction(in.friction);
            settings.setRestitution(in.restitution);
            settings.setMotionQuality(EMotionQuality.LinearCast);

            int id = bodies.createAndAddBody(settings, startKinematic ? EActivation.DontActivate : EActivation.Activate);

            bodyIds[i] = id;
            createdIds.add(id);

            if (!startKinematic)
            {
                dynamic[i] = true;
                applyLaunchVelocity(bodies, id, i, in);
            }
        }

        return bodyIds;
    }


    private static void createClusterConstraints(PhysicsSystem system, BodyInterface bodies, int[] bodyIds, BakeInput in, List<FixedConstraint> constraints)
    {
        int n = in.count;
        int clusterSize = in.clusterSize;

        for (int i = 0; i < n - 1; i++)
        {
            if ((i + 1) % clusterSize == 0)
            {
                continue;
            }

            FixedConstraintSettings cs = new FixedConstraintSettings();

            cs.setSpace(EConstraintSpace.LocalToBodyCom);
            FixedConstraint c = (FixedConstraint) bodies.createConstraint(cs, bodyIds[i], bodyIds[i + 1]);

            if (c != null)
            {
                system.addConstraint(c);
                constraints.add(c);
            }
        }
    }


    private static Bake stepBakeWorld(PhysicsSystem system, BodyInterface bodies, TempAllocator allocator, JobSystem jobs,
        int[] bodyIds, float[] releaseTime, boolean[] dynamic, BakeInput in)
    {
        int n = in.count;
        int totalSteps = Math.max(2, Math.round(in.duration * SAMPLE_HZ));
        int subSteps = Math.max(1, Math.round((1F / SAMPLE_HZ) / FIXED_DT));
        float[] data = new float[totalSteps * n * FLOATS_PER_SHARD];
        RVec3 pos = new RVec3();
        Quat rot = new Quat();
        int lastMovingStep = 0;

        for (int step = 0; step < totalSteps; step++)
        {
            float simTime = step / SAMPLE_HZ;
            boolean anyActive = false;

            for (int i = 0; i < n; i++)
            {
                if (!dynamic[i])
                {
                    boolean byWave = in.wave && simTime >= releaseTime[i];
                    boolean byBlast = in.support && in.explosionStrength > 0F
                        && dist(in.cx[i], in.cy[i], in.cz[i], in.pointX, in.pointY, in.pointZ) <= in.explosionRadius;
                    boolean unsupported = in.support && in.cy[i] > in.groundY + 0.35F && simTime > 0.05F;

                    if (byWave || byBlast || unsupported || (!in.wave && !in.support))
                    {
                        dynamic[i] = true;
                        bodies.setObjectLayer(bodyIds[i], LAYER_MOVING);
                        bodies.setMotionType(bodyIds[i], EMotionType.Dynamic, EActivation.Activate);
                        applyLaunchVelocity(bodies, bodyIds[i], i, in);
                        anyActive = true;
                    }
                }
            }

            if (step > 0)
            {
                for (int s = 0; s < subSteps; s++)
                {
                    system.update(FIXED_DT, 1, allocator, jobs);
                }
            }

            int base = step * n * FLOATS_PER_SHARD;

            for (int i = 0; i < n; i++)
            {
                bodies.getPositionAndRotation(bodyIds[i], pos, rot);
                int o = base + i * FLOATS_PER_SHARD;

                data[o] = (float) pos.xx();
                data[o + 1] = (float) pos.yy();
                data[o + 2] = (float) pos.zz();
                data[o + 3] = rot.getX();
                data[o + 4] = rot.getY();
                data[o + 5] = rot.getZ();
                data[o + 6] = rot.getW();

                if (!anyActive)
                {
                    if (!dynamic[i])
                    {
                        anyActive = true;
                    }
                    else
                    {
                        Vec3 lv = bodies.getLinearVelocity(bodyIds[i]);
                        Vec3 av = bodies.getAngularVelocity(bodyIds[i]);

                        if (lv.lengthSq() > 0.01F || av.lengthSq() > 0.04F)
                        {
                            anyActive = true;
                        }
                    }
                }
            }

            if (anyActive)
            {
                lastMovingStep = step;
            }
        }

        int trimmedSteps = Math.min(totalSteps, Math.max(30, lastMovingStep + 10));
        float[] trimmedData = trimmedSteps < totalSteps
            ? Arrays.copyOf(data, trimmedSteps * n * FLOATS_PER_SHARD)
            : data;

        return new Bake(n, trimmedSteps, trimmedSteps / SAMPLE_HZ, trimmedData);
    }


    private static void applyLaunchVelocity(BodyInterface bodies, int id, int index, BakeInput in)
    {
        float[] dir = dirFromYawPitch(in.dirYaw, in.dirPitch);
        float rx = in.cx[index] - in.centerX;
        float ry = in.cy[index] - in.centerY;
        float rz = in.cz[index] - in.centerZ;
        float rLen = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);

        if (rLen > 1e-4F)
        {
            rx /= rLen;
            ry /= rLen;
            rz /= rLen;
        }
        else
        {
            rx = 0F;
            ry = 1F;
            rz = 0F;
        }

        Vector3f rnd = randomUnit(in.seed, index);
        float vx = dir[0] * in.dirStrength + rx * in.radialStrength + rnd.x * in.randomAmount;
        float vy = dir[1] * in.dirStrength + ry * in.radialStrength + rnd.y * in.randomAmount;
        float vz = dir[2] * in.dirStrength + rz * in.radialStrength + rnd.z * in.randomAmount;

        if (in.explosionStrength > 0F)
        {
            float ex = in.cx[index] - in.pointX;
            float ey = in.cy[index] - in.pointY;
            float ez = in.cz[index] - in.pointZ;
            float d = (float) Math.sqrt(ex * ex + ey * ey + ez * ez);
            float mag = DestructionPhysics.blastImpulse(d, in.explosionRadius, in.explosionStrength);

            if (mag > 0F)
            {
                float bx = d > 1e-4F ? ex / d : 0F;
                float by = d > 1e-4F ? ey / d : 1F;
                float bz = d > 1e-4F ? ez / d : 0F;
                float cone = in.explosionCone;
                float fx = bx * (1F - cone) + dir[0] * cone;
                float fy = by * (1F - cone) + dir[1] * cone;
                float fz = bz * (1F - cone) + dir[2] * cone;
                float fLen = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);

                if (fLen > 1e-4F)
                {
                    vx += fx / fLen * mag;
                    vy += fy / fLen * mag;
                    vz += fz / fLen * mag;
                }
            }
        }

        if (in.radialStrength > 0F || in.explosionStrength > 0F)
        {
            /* Give low-slung props and vehicles upward lift so shards arc instead of scraping the floor. */
            vy += Math.max(1.2F, Math.max(in.radialStrength, in.explosionStrength * 0.3F) * 0.55F);
        }

        bodies.setLinearVelocity(id, new Vec3(vx, vy, vz));

        Vector3f spin = randomUnit(in.seed ^ 0x5A3C, index + 17);
        float spinMag = in.rotationAmount * 5F * (0.4F + 0.6F * hash01(in.seed ^ index, 11));

        bodies.setAngularVelocity(id, new Vec3(spin.x * spinMag, spin.y * spinMag, spin.z * spinMag));
    }


    private static float[] dirFromYawPitch(float yawDeg, float pitchDeg)
    {
        float yaw = (float) Math.toRadians(yawDeg);
        float pitch = (float) Math.toRadians(pitchDeg);

        return new float[]
        {
            (float) (Math.sin(yaw) * Math.cos(pitch)),
            (float) Math.sin(pitch),
            (float) (Math.cos(yaw) * Math.cos(pitch))
        };
    }


    private static float dist(float ax, float ay, float az, float bx, float by, float bz)
    {
        float dx = ax - bx;
        float dy = ay - by;
        float dz = az - bz;

        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }


    private static Vector3f randomUnit(int seed, int index)
    {
        int h = seed * 73856093 ^ index * 19349663;
        Vector3f v = new Vector3f(hash01(h, 1) * 2F - 1F, hash01(h, 2) * 2F - 1F, hash01(h, 3) * 2F - 1F);

        if (v.lengthSquared() < 1e-6F)
        {
            return new Vector3f(0F, 1F, 0F);
        }

        return v.normalize();
    }


    private static float hash01(int h, int salt)
    {
        int x = h * 0x27D4EB2D + salt * 0x165667B1;

        x ^= x >>> 15;
        x *= 0x85EBCA6B;
        x ^= x >>> 13;

        return (x & 0xFFFFFF) / (float) 0xFFFFFF;
    }


    private FormDestructionBake()
    {}


    public static final class BakeInput
    {
        public int count;
        public float[] cx;
        public float[] cy;
        public float[] cz;
        public float[] hx;
        public float[] hy;
        public float[] hz;
        public float centerX;
        public float centerY;
        public float centerZ;
        public float groundY;
        public boolean ground;
        public List<float[]> worldColliders = new ArrayList<>();
        public float duration;
        public float gravity;
        public float friction;
        public float restitution;
        public float dirYaw;
        public float dirPitch;
        public float dirStrength;
        public float radialStrength;
        public float randomAmount;
        public float rotationAmount;
        public int seed;
        public float pointX;
        public float pointY;
        public float pointZ;
        public float explosionStrength;
        public float explosionRadius;
        public float explosionCone;
        public boolean wave;
        public float waveTime;
        public boolean invertOrder;
        public boolean support;
        public int clusterSize;
        public float clusterStrength;
    }


    public static final class Bake
    {
        public final int units;
        public final int steps;
        public final float duration;
        private final float[] data;
        private final Quaternionf q0 = new Quaternionf();
        private final Quaternionf q1 = new Quaternionf();


        public Bake(int units, int steps, float duration, float[] data)
        {
            this.units = units;
            this.steps = steps;
            this.duration = duration;
            this.data = data;
        }


        public void sample(int index, float t01, Vector3f outPos, Quaternionf outRot)
        {
            if (index < 0 || index >= this.units || this.steps <= 0)
            {
                return;
            }

            float f = Math.max(0F, Math.min(1F, t01)) * (this.steps - 1);
            int s0 = (int) Math.floor(f);
            int s1 = Math.min(this.steps - 1, s0 + 1);
            float alpha = f - s0;
            int o0 = (s0 * this.units + index) * FLOATS_PER_SHARD;
            int o1 = (s1 * this.units + index) * FLOATS_PER_SHARD;

            outPos.set(
                this.data[o0] + (this.data[o1] - this.data[o0]) * alpha,
                this.data[o0 + 1] + (this.data[o1 + 1] - this.data[o0 + 1]) * alpha,
                this.data[o0 + 2] + (this.data[o1 + 2] - this.data[o0 + 2]) * alpha
            );
            this.q0.set(this.data[o0 + 3], this.data[o0 + 4], this.data[o0 + 5], this.data[o0 + 6]);
            this.q1.set(this.data[o1 + 3], this.data[o1 + 4], this.data[o1 + 5], this.data[o1 + 6]);
            this.q0.slerp(this.q1, alpha, outRot);
        }
    }
}
