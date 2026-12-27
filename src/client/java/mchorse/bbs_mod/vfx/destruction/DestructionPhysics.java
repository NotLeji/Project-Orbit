package mchorse.bbs_mod.vfx.destruction;

import com.github.stephengold.joltjni.Body;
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
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import mchorse.bbs_mod.physics.engine.JoltEngine;
import mchorse.bbs_mod.physics.engine.PhysicsLayers;
import mchorse.bbs_mod.utils.BBSLog;
import net.fabricmc.loader.api.FabricLoader;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.DoubleBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Jolt Physics bake for the Destruction Box physics mode: every captured block becomes a 1x1x1
 * rigid body (or 8 half-size octants when shattered), the collapse is simulated ONCE with a fixed
 * step on Orbit's bundled {@code jolt-jni}, and every step's positions + rotations are cached.
 * The renderer then scrubs the cache with {@code destruction} (0..1 -> sim time), keeping playback
 * deterministic and scrub-safe in both directions.
 */
public class DestructionPhysics
{
    /** Bake sample rate. The renderer lerps between steps, so 30 Hz reads smooth at any playback speed. */
    private static final float SAMPLE_HZ = 30F;

    /** Memory guard: cap a single bake's float count (~64 MB); the rate drops for huge structure x duration. */
    private static final long MAX_FLOATS = 16_000_000L;

    /** Memory guard for the whole cache: evict old bakes past this total (~96 MB). */
    private static final long MAX_CACHE_FLOATS = 24_000_000L;

    /** Cap shattered blocks so Jolt never allocates tens of thousands of bodies/joints on huge blasts. */
    private static final int MAX_SHATTER_BLOCKS = 400;
    private static final int MAX_PARTICLE_BLOCKS = 120;

    private static final int IO_CHUNK_FLOATS = 16_384;

    private static final int FLOATS_PER_BLOCK = 7;
    private static final int FILE_MAGIC = 0x58444232;
    private static final long MAX_DISK_BYTES = 2_000_000_000L;
    private static final int MIN_TEMP_ALLOCATOR_BYTES = 16 * 1024 * 1024;
    private static final int MAX_TEMP_ALLOCATOR_BYTES = 64 * 1024 * 1024;
    private static final int BYTES_PER_BODY_ESTIMATE = 2048;
    private static final int JOB_QUEUE = 2048;

    /** Bumped by the UI "Rebake" button — part of the bake key, forces a re-simulation. */
    public static int rebakeNonce;

    /** Human-readable reason of the last init/bake failure, shown by the physics UI; null = healthy. */
    public static volatile String lastError;

    private static boolean initTried;
    private static boolean initOk;

    /** Finished bakes by content key, LRU. Guarded by {@code CACHE} itself. */
    private static final LinkedHashMap<Long, Bake> CACHE = new LinkedHashMap<>(16, 0.75F, true);

    /** Last render-thread access per key — entries still being drawn must never be evicted. */
    private static final Map<Long, Long> LAST_USED = new ConcurrentHashMap<>();

    /** Keys currently being simulated on the worker. */
    private static final Set<Long> PENDING = ConcurrentHashMap.newKeySet();

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor((r) ->
    {
        Thread thread = new Thread(r, "bbsvfx-destruction-physics");

        thread.setDaemon(true);

        return thread;
    });


    /**
     * Pure blast impulse formula: quadratic falloff from distance to radius.
     */
    public static float blastImpulse(float dist, float radius, float strength)
    {
        float r = Math.max(1F, radius);
        float falloff = Math.max(0F, 1F - dist / r);

        return strength * falloff * falloff;
    }


    /**
     * Scales the pre-allocated Jolt temp slab by body count while clamping to [16 MiB, 64 MiB].
     * Larger single-step spikes spill safely to malloc via TempAllocatorImplWithMallocFallback.
     */
    public static int computeTempAllocatorBytes(int maxBodies)
    {
        long estimated = (long) Math.max(1, maxBodies) * BYTES_PER_BODY_ESTIMATE;
        long clamped = Math.max(MIN_TEMP_ALLOCATOR_BYTES, Math.min(MAX_TEMP_ALLOCATOR_BYTES, estimated));

        return (int) clamped;
    }


    /**
     * Computes overflow-safe {maxBodies, maxPairs, maxContacts} limits for Jolt PhysicsSystem.init.
     */
    public static int[] computeSystemLimits(int units, int staticsCount)
    {
        long bodies = Math.max(4096L, (long) units + (long) staticsCount + 64L);
        int maxBodies = (int) Math.min(Integer.MAX_VALUE / 8L, bodies);
        int maxPairs = (int) Math.min(Integer.MAX_VALUE / 4L, Math.max(8192L, (long) maxBodies * 4L));
        int maxContacts = (int) Math.min(Integer.MAX_VALUE / 4L, Math.max(8192L, (long) maxBodies * 4L));

        return new int[] {maxBodies, maxPairs, maxContacts};
    }


    /** True when Jolt init was attempted and failed. */
    public static boolean failed()
    {
        return initTried && !initOk;
    }


    /** Whether Jolt Physics is initialised and ready. */
    public static boolean available()
    {
        if (!initTried)
        {
            initTried = true;

            try
            {
                initOk = JoltEngine.available();

                if (!initOk)
                {
                    lastError = "Jolt Physics failed to initialise";
                }
            }
            catch (Throwable e)
            {
                lastError = String.valueOf(e);
                initOk = false;
                BBSLog.error("DESTRUCTION", "JOLT_INIT_FAIL", e);
            }
        }

        return initOk;
    }


    /**
     * A no-physics bake: one whole-block unit per block (no shatter), no step data.
     */
    public static Bake trivialUnitBake(int count)
    {
        int[] unitBlock = new int[count];
        byte[] unitOctant = new byte[count];

        for (int i = 0; i < count; i++)
        {
            unitBlock[i] = i;
            unitOctant[i] = -1;
        }

        return new Bake(count, count, unitBlock, unitOctant, 0, 0, 0, 0F, new float[0]);
    }


    /**
     * A no-physics bake with a caller-supplied unit layout.
     */
    public static Bake customUnitBake(int count, int[] unitBlock, byte[] unitOctant)
    {
        return new Bake(count, unitBlock.length, unitBlock, unitOctant, 0, 0, 0, 0F, new float[0]);
    }


    /** The finished bake for {@code key}, or null (not baked / still pending). */
    public static Bake cached(long key)
    {
        LAST_USED.put(key, System.currentTimeMillis());

        synchronized (CACHE)
        {
            return CACHE.get(key);
        }
    }


    public static boolean isPending(long key)
    {
        return PENDING.contains(key);
    }


    /** Queue an async bake for {@code key}; no-op if already baked or in flight. */
    public static void request(long key, BakeInput input)
    {
        if (!available() || input.count == 0 || cached(key) != null || !PENDING.add(key))
        {
            return;
        }

        WORKER.submit(() ->
        {
            try
            {
                Bake bake = loadBake(key);

                if (bake == null)
                {
                    bake = simulate(input);

                    if (bake != null)
                    {
                        saveBake(key, bake);
                    }
                }

                if (bake != null)
                {
                    lastError = null;
                    storeBake(key, bake);
                }
            }
            catch (Throwable e)
            {
                lastError = String.valueOf(e);
                BBSLog.error("DESTRUCTION", "BAKE_FAIL", e,
                    "key", Long.toHexString(key),
                    "count", input.count);
            }
            finally
            {
                PENDING.remove(key);
            }
        });
    }


    /** Drop all cached bakes (called on world disconnect so old worlds never stay pinned in RAM). */
    public static void clearCache()
    {
        synchronized (CACHE)
        {
            CACHE.clear();
        }

        LAST_USED.clear();
    }


    private static void storeBake(long key, Bake bake)
    {
        synchronized (CACHE)
        {
            CACHE.put(key, bake);

            long total = 0L;

            for (Bake cachedBake : CACHE.values())
            {
                total += cachedBake.floats();
            }

            long now = System.currentTimeMillis();
            Iterator<Map.Entry<Long, Bake>> it = CACHE.entrySet().iterator();

            while (total > MAX_CACHE_FLOATS && CACHE.size() > 1 && it.hasNext())
            {
                Map.Entry<Long, Bake> entry = it.next();
                Long used = LAST_USED.get(entry.getKey());

                if (entry.getValue() == bake || (used != null && now - used < 10_000L))
                {
                    continue;
                }

                total -= entry.getValue().floats();
                it.remove();
                LAST_USED.remove(entry.getKey());
            }
        }
    }


    private static File bakesDir()
    {
        File dir = FabricLoader.getInstance().getGameDir()
            .resolve("config").resolve("bbs").resolve("destruction_bakes").toFile();

        dir.mkdirs();

        return dir;
    }


    private static File bakeFile(long key)
    {
        return new File(bakesDir(), Long.toHexString(key) + ".dbake");
    }


    /** Wipe all persisted bakes (called by the UI Rebake button). */
    public static void clearPersisted()
    {
        File[] files = bakesDir().listFiles();

        if (files != null)
        {
            for (File file : files)
            {
                file.delete();
            }
        }
    }


    private static Bake loadBake(long key)
    {
        File file = bakeFile(key);

        if (!file.isFile())
        {
            return null;
        }

        long start = System.nanoTime();

        try (DataInputStream input = new DataInputStream(new BufferedInputStream(new FileInputStream(file), 1 << 16)))
        {
            if (input.readInt() != FILE_MAGIC)
            {
                throw new IOException("bad magic");
            }

            int count = input.readInt();
            int units = input.readInt();
            int fractureStyle = input.readInt();
            int seed = input.readInt();
            int steps = input.readInt();
            float duration = input.readFloat();
            int[] unitBlock = new int[units];
            byte[] unitOctant = new byte[units];
            for (int u = 0; u < units; u++)
            {
                unitBlock[u] = input.readInt();
            }

            input.readFully(unitOctant);

            int floats = input.readInt();

            if (floats < 0 || floats > MAX_FLOATS)
            {
                throw new IOException("bake exceeds memory cap: " + floats + " floats");
            }

            float[] data = new float[floats];
            byte[] chunk = new byte[Math.min(floats, IO_CHUNK_FLOATS) * 4];
            FloatBuffer floatBuf = ByteBuffer.wrap(chunk).asFloatBuffer();

            for (int off = 0; off < floats; off += IO_CHUNK_FLOATS)
            {
                int n = Math.min(IO_CHUNK_FLOATS, floats - off);

                input.readFully(chunk, 0, n * 4);
                floatBuf.clear();
                floatBuf.get(data, off, n);
            }

            BBSLog.info("DESTRUCTION", "BAKE_LOAD",
                "key", Long.toHexString(key),
                "blocks", count,
                "units", units,
                "steps", steps,
                "ms", (System.nanoTime() - start) / 1_000_000L);

            return new Bake(count, units, unitBlock, unitOctant, fractureStyle, seed, steps, duration, data);
        }
        catch (Exception e)
        {
            BBSLog.warn("DESTRUCTION", "BAKE_CORRUPT",
                "file", file.getName(),
                "action", "resimulate",
                "err", e);
            file.delete();

            return null;
        }
    }


    private static void saveBake(long key, Bake bake)
    {
        File file = bakeFile(key);

        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file), 1 << 16)))
        {
            out.writeInt(FILE_MAGIC);
            out.writeInt(bake.count);
            out.writeInt(bake.units);
            out.writeInt(bake.fractureStyle);
            out.writeInt(bake.seed);
            out.writeInt(bake.steps);
            out.writeFloat(bake.duration);
            for (int u = 0; u < bake.units; u++)
            {
                out.writeInt(bake.unitBlock[u]);
            }

            out.write(bake.unitOctant);

            float[] data = bake.rawData();
            byte[] chunk = new byte[Math.min(data.length, IO_CHUNK_FLOATS) * 4];
            FloatBuffer floatBuf = ByteBuffer.wrap(chunk).asFloatBuffer();

            out.writeInt(data.length);

            for (int off = 0; off < data.length; off += IO_CHUNK_FLOATS)
            {
                int n = Math.min(IO_CHUNK_FLOATS, data.length - off);

                floatBuf.clear();
                floatBuf.put(data, off, n);
                out.write(chunk, 0, n * 4);
            }
        }
        catch (Exception e)
        {
            BBSLog.warn("DESTRUCTION", "BAKE_SAVE_FAIL",
                "file", file.getName(),
                "err", e);
            file.delete();

            return;
        }

        trimDiskCache(file);
    }


    private static void trimDiskCache(File keep)
    {
        File[] files = bakesDir().listFiles((d, name) -> name.endsWith(".dbake"));

        if (files == null)
        {
            return;
        }

        long total = 0L;

        for (File f : files)
        {
            total += f.length();
        }

        Arrays.sort(files, Comparator.comparingLong(File::lastModified));

        for (File f : files)
        {
            if (total <= MAX_DISK_BYTES)
            {
                break;
            }

            if (f.equals(keep))
            {
                continue;
            }

            total -= f.length();
            f.delete();
        }
    }


    /** Public wrapper for headless physics regression tests. */
    public static Bake simulateForTest(BakeInput in)
    {
        return simulate(in);
    }


    /** Blocking Jolt simulation, worker thread only. */
    private static Bake simulate(BakeInput in)
    {
        long start = System.nanoTime();
        int count = in.count;
        float duration = Math.max(0.5F, in.duration);

        int style = DestructionFractureMesh.clampStyle(in.fractureStyle);
        int pieces = DestructionFractureMesh.piecesPerBlock(style);
        int shatterCap = style == DestructionFractureMesh.STYLE_PARTICLES ? MAX_PARTICLE_BLOCKS : MAX_SHATTER_BLOCKS;
        boolean[] shattered = capShattered(in.shattered, count, shatterCap);
        int[] firstUnit = new int[count];
        int units = 0;

        for (int i = 0; i < count; i++)
        {
            firstUnit[i] = units;
            units += shattered != null && shattered[i] ? pieces : 1;
        }

        int[] unitBlock = new int[units];
        byte[] unitOctant = new byte[units];

        for (int i = 0, u = 0; i < count; i++)
        {
            if (shattered != null && shattered[i])
            {
                for (byte o = 0; o < pieces; o++)
                {
                    unitBlock[u] = i;
                    unitOctant[u++] = o;
                }
            }
            else
            {
                unitBlock[u] = i;
                unitOctant[u++] = -1;
            }
        }

        float hz = SAMPLE_HZ;
        long floatsAt30 = (long) (duration * SAMPLE_HZ + 2) * units * FLOATS_PER_BLOCK;

        if (floatsAt30 > MAX_FLOATS)
        {
            hz = Math.max(5F, MAX_FLOATS / ((float) units * FLOATS_PER_BLOCK * duration));
        }

        long maxSteps = Math.max(2L, MAX_FLOATS / Math.max(1L, (long) units * FLOATS_PER_BLOCK));
        int steps = (int) Math.min(maxSteps, Math.max(2L, (long) (duration * hz) + 1L));
        float dt = duration / (steps - 1);
        int staticsCount = (Float.isNaN(in.groundY) ? 0 : 1) + in.worldBoxes.length / 6;
        int[] limits = computeSystemLimits(units, staticsCount);
        int maxBodies = limits[0];
        int maxPairs = limits[1];
        int maxContacts = limits[2];

        ObjectLayerPairFilterTable pairFilter = null;
        BroadPhaseLayerInterfaceTable broadPhaseLayers = null;
        ObjectVsBroadPhaseLayerFilterTable broadPhaseFilter = null;
        PhysicsSystem system = null;
        TempAllocator temp = null;
        JobSystem jobs = null;
        BoxShape blockShape = null;
        BoxShape sectorShape = null;
        int[] bodyIds = new int[units];
        Body[] bodyObjs = new Body[units];
        Arrays.fill(bodyIds, -1);
        List<Integer> staticIds = new ArrayList<>();
        List<JointEntry> joints = new ArrayList<>();

        try
        {
            pairFilter = PhysicsLayers.newPairFilter();
            broadPhaseLayers = PhysicsLayers.newBroadPhaseLayers();
            broadPhaseFilter = PhysicsLayers.newBroadPhaseFilter(broadPhaseLayers, pairFilter);

            system = new PhysicsSystem();
            system.init(maxBodies, 0, maxPairs, maxContacts, broadPhaseLayers, broadPhaseFilter, pairFilter);
            system.setGravity(0F, -in.gravity, 0F);

            temp = new TempAllocatorImplWithMallocFallback(computeTempAllocatorBytes(maxBodies));
            jobs = new JobSystemSingleThreaded(JOB_QUEUE);

            BodyInterface bodies = system.getBodyInterface();

            float sectorHalf = style == DestructionFractureMesh.STYLE_PARTICLES
                ? 0.075F
                : (style == DestructionFractureMesh.STYLE_OCTANT ? 0.25F : 0.20F);

            blockShape = new BoxShape(0.5F, 0.5F, 0.5F);
            sectorShape = new BoxShape(sectorHalf, sectorHalf, sectorHalf);
            if (!Float.isNaN(in.groundY))
            {
                addStaticBox(bodies, staticIds, in.groundCx, in.groundY - 1F, in.groundCz,
                    500F, 1F, 500F, in.friction, in.restitution);
            }

            for (int b = 0; b < in.worldBoxes.length; b += 6)
            {
                addStaticBox(bodies, staticIds,
                    in.worldBoxes[b], in.worldBoxes[b + 1], in.worldBoxes[b + 2],
                    in.worldBoxes[b + 3], in.worldBoxes[b + 4], in.worldBoxes[b + 5],
                    in.friction, in.restitution);
            }

            boolean[] released = new boolean[units];
            int releasedCount = 0;
            int[] neighbours = (in.anchors != null || in.clusterIds != null) ? buildNeighbours(in) : null;

            releasedCount = createDynamicUnits(bodies, blockShape, sectorShape, in,
                unitBlock, unitOctant, bodyIds, bodyObjs, released);
            createJoints(system, in, count, shattered, firstUnit, neighbours, bodyObjs, joints);

            float[] data = new float[steps * units * FLOATS_PER_BLOCK];
            RVec3 tmpPos = new RVec3();
            Quat tmpRot = new Quat();
            Vec3 tmpVec = new Vec3();

            record(bodies, bodyIds, data, 0, tmpPos, tmpRot);

            int baked = runLoop(system, bodies, temp, jobs, in, count, units, steps, dt,
                firstUnit, unitBlock, unitOctant, neighbours, bodyIds, released, releasedCount,
                joints, data, tmpPos, tmpRot, tmpVec);

            if (baked < steps)
            {
                data = Arrays.copyOf(data, baked * units * FLOATS_PER_BLOCK);
            }

            BBSLog.info("DESTRUCTION", "BAKE_DONE",
                "blocks", count,
                "units", units,
                "steps", baked + "/" + steps,
                "hz", Math.round(hz),
                "settledSec", String.format("%.1f", (baked - 1) * dt),
                "colliders", staticIds.size() - (Float.isNaN(in.groundY) ? 0 : 1),
                "joints", joints.size(),
                "ms", (System.nanoTime() - start) / 1_000_000L);

            return new Bake(count, units, unitBlock, unitOctant, style, in.seed, baked, (baked - 1) * dt, data);
        }
        finally
        {
            cleanupJolt(system, joints, bodyIds, staticIds, blockShape, sectorShape, jobs, temp,
                broadPhaseFilter, broadPhaseLayers, pairFilter);
        }
    }


    private static int createDynamicUnits(BodyInterface bodies, BoxShape blockShape, BoxShape sectorShape,
        BakeInput in, int[] unitBlock, byte[] unitOctant, int[] bodyIds, Body[] bodyObjs, boolean[] released)
    {
        int units = unitBlock.length;
        int releasedCount = 0;
        int style = DestructionFractureMesh.clampStyle(in.fractureStyle);
        float[] center = new float[3];
        RVec3 pos = new RVec3();
        Vec3 tmpVec = new Vec3();

        for (int u = 0; u < units; u++)
        {
            int i = unitBlock[u];
            int o = unitOctant[u];

            if (o < 0)
            {
                pos.set(in.rest[i * 3] + 0.5D, in.rest[i * 3 + 1] + 0.5D, in.rest[i * 3 + 2] + 0.5D);
            }
            else
            {
                int variant = DestructionFractureMesh.variantFor(i, in.seed);

                DestructionFractureMesh.unitCenter(style, variant, o, center);
                pos.set(
                    in.rest[i * 3] + center[0],
                    in.rest[i * 3 + 1] + center[1],
                    in.rest[i * 3 + 2] + center[2]
                );
            }
            boolean staged = in.releaseTimes != null && in.releaseTimes[i] > 0F;
            BodyCreationSettings settings = new BodyCreationSettings(
                o < 0 ? blockShape : sectorShape,
                pos,
                Quat.sIdentity(),
                staged ? EMotionType.Kinematic : EMotionType.Dynamic,
                PhysicsLayers.MOVING
            );

            settings.setFriction(in.friction);
            settings.setRestitution(in.restitution);
            settings.setLinearDamping(0.05F);
            settings.setAngularDamping(0.15F);
            settings.setMotionQuality(EMotionQuality.LinearCast);
            settings.setAllowSleeping(true);
            settings.setAllowDynamicOrKinematic(true);

            Body body = bodies.createBody(settings);
            int id = body.getId();

            bodies.addBody(id, staged ? EActivation.DontActivate : EActivation.Activate);
            bodyObjs[u] = body;
            bodyIds[u] = id;

            if (!staged)
            {
                launch(bodies, id, in, i, o, tmpVec);
                released[u] = true;
                releasedCount++;
            }
        }

        return releasedCount;
    }


    private static boolean[] capShattered(boolean[] shattered, int count, int maxCap)
    {
        if (shattered == null)
        {
            return null;
        }

        int shatterCount = 0;

        for (int i = 0; i < count && i < shattered.length; i++)
        {
            if (shattered[i])
            {
                shatterCount++;
            }
        }

        if (shatterCount <= maxCap)
        {
            return shattered;
        }

        boolean[] capped = new boolean[count];
        int kept = 0;

        for (int i = 0; i < count && i < shattered.length && kept < maxCap; i++)
        {
            if (shattered[i])
            {
                capped[i] = true;
                kept++;
            }
        }

        return capped;
    }


    private static void createJoints(PhysicsSystem system, BakeInput in, int count, boolean[] shattered, int[] firstUnit,
        int[] neighbours, Body[] bodyObjs, List<JointEntry> joints)
    {
        int style = DestructionFractureMesh.clampStyle(in.fractureStyle);

        if (shattered != null && in.shatterBreak > 0F && style != DestructionFractureMesh.STYLE_PARTICLES)
        {
            float breakForce = in.shatterBreak > 0F ? in.shatterBreak : Float.MAX_VALUE;

            for (int i = 0; i < count; i++)
            {
                if (!shattered[i])
                {
                    continue;
                }

                for (int o = 0; o < 8; o++)
                {
                    for (int bit = 0; bit < 3; bit++)
                    {
                        if ((o & (1 << bit)) != 0)
                        {
                            continue;
                        }

                        int o2 = o | (1 << bit);
                        float dx = bit == 0 ? 0.25F : 0F;
                        float dy = bit == 1 ? 0.25F : 0F;
                        float dz = bit == 2 ? 0.25F : 0F;

                        addFixedJoint(system, bodyObjs[firstUnit[i] + o], bodyObjs[firstUnit[i] + o2],
                            dx, dy, dz, breakForce, joints);
                    }
                }
            }
        }

        if (in.clusterIds != null && neighbours != null)
        {
            float breakForce = in.clusterBreak > 0F ? in.clusterBreak : Float.MAX_VALUE;

            for (int i = 0; i < count; i++)
            {
                if (shattered != null && shattered[i])
                {
                    continue;
                }

                for (int k = 0; k < 6; k++)
                {
                    int j = neighbours[i * 6 + k];

                    if (j <= i || in.clusterIds[i] != in.clusterIds[j] || (shattered != null && shattered[j]))
                    {
                        continue;
                    }

                    float dx = (in.rest[j * 3] - in.rest[i * 3]) * 0.5F;
                    float dy = (in.rest[j * 3 + 1] - in.rest[i * 3 + 1]) * 0.5F;
                    float dz = (in.rest[j * 3 + 2] - in.rest[i * 3 + 2]) * 0.5F;

                    addFixedJoint(system, bodyObjs[firstUnit[i]], bodyObjs[firstUnit[j]],
                        dx, dy, dz, breakForce, joints);
                }
            }
        }
    }


    private static void addFixedJoint(PhysicsSystem system, Body a, Body b,
        float dx, float dy, float dz, float breakForce, List<JointEntry> joints)
    {
        FixedConstraintSettings settings = new FixedConstraintSettings();

        settings.setSpace(EConstraintSpace.LocalToBodyCom);
        settings.setAutoDetectPoint(false);
        settings.setPoint1(new RVec3(dx, dy, dz));
        settings.setPoint2(new RVec3(-dx, -dy, -dz));

        FixedConstraint constraint = (FixedConstraint) settings.create(a, b);

        system.addConstraint(constraint);
        joints.add(new JointEntry(constraint, breakForce));
    }


    private static int runLoop(PhysicsSystem system, BodyInterface bodies, TempAllocator temp, JobSystem jobs,
        BakeInput in, int count, int units, int steps, float dt, int[] firstUnit, int[] unitBlock, byte[] unitOctant,
        int[] neighbours, int[] bodyIds, boolean[] released, int releasedCount, List<JointEntry> joints,
        float[] data, RVec3 tmpPos, Quat tmpRot, Vec3 tmpVec)
    {
        boolean[] reached = in.anchors != null ? new boolean[count] : null;
        int[] queue = in.anchors != null ? new int[count] : null;
        boolean supportDirty = in.anchors != null;

        boolean wind = in.windStrength != 0F || in.windAmbX != 0F || in.windAmbZ != 0F;
        float[] windPass = null;
        float[] windDir = null;
        float windOver = 0F;

        if (wind)
        {
            windPass = new float[units];
            windDir = new float[units * 3];

            for (int u = 0; u < units; u++)
            {
                int b = unitBlock[u];
                float dx = in.rest[b * 3] + 0.5F - in.epicX;
                float dy = in.rest[b * 3 + 1] + 0.5F - in.epicY;
                float dz = in.rest[b * 3 + 2] + 0.5F - in.epicZ;
                float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

                windPass[u] = in.windFrontSpeed > 1e-4F ? d / in.windFrontSpeed : 0F;
                windOver = Math.max(windOver, windPass[u]);

                if (d > 1e-4F)
                {
                    windDir[u * 3] = dx / d;
                    windDir[u * 3 + 1] = dy / d;
                    windDir[u * 3 + 2] = dz / d;
                }
                else
                {
                    windDir[u * 3 + 1] = 1F;
                }
            }

            windOver += 3F * Math.max(0.05F, in.windDecay);
        }

        int baked = 1;
        float currentGravity = in.gravity;

        for (int step = 1; step < steps; step++)
        {
            float t = step * dt;
            boolean releasedThisStep = false;

            if (in.releaseTimes != null && releasedCount < units)
            {
                for (int u = 0; u < units; u++)
                {
                    if (!released[u] && in.releaseTimes[unitBlock[u]] <= t)
                    {
                        bodies.setMotionType(bodyIds[u], EMotionType.Dynamic, EActivation.Activate);
                        launch(bodies, bodyIds[u], in, unitBlock[u], unitOctant[u], tmpVec);
                        bodies.activateBody(bodyIds[u]);
                        released[u] = true;
                        releasedCount++;
                        releasedThisStep = true;
                    }
                }
            }

            if (in.anchors != null && (supportDirty || releasedThisStep))
            {
                releasedCount += supportCheck(in, bodies, bodyIds, released, firstUnit, neighbours, reached, queue, tmpVec);
                supportDirty = false;
            }

            if (in.gravityCurve != null)
            {
                int idx = Math.min(in.gravityCurve.length - 1,
                    (int) ((step / (float) (steps - 1)) * (in.gravityCurve.length - 1)));
                float g = in.gravityCurve[idx];

                if (Math.abs(g - currentGravity) > 1e-4F)
                {
                    currentGravity = g;
                    system.setGravity(0F, -g, 0F);

                    for (int u = 0; u < units; u++)
                    {
                        if (released[u])
                        {
                            bodies.activateBody(bodyIds[u]);
                        }
                    }
                }
            }

            if (wind)
            {
                applyWind(bodies, bodyIds, released, units, t, dt, in, windPass, windDir, tmpVec);
            }

            system.update(dt, 1, temp, jobs);
            checkJointBreaks(system, joints, dt);
            record(bodies, bodyIds, data, step, tmpPos, tmpRot);
            baked++;

            int minSettleStep = Math.min(steps - 1, Math.round(1.5F / Math.max(dt, 1e-4F)));

            if (in.gravityCurve == null && releasedCount >= units && step >= minSettleStep && step % 5 == 0
                && (!wind || t > windOver) && allAsleep(bodies, bodyIds))
            {
                break;
            }
        }

        return baked;
    }


    private static void applyWind(BodyInterface bodies, int[] bodyIds, boolean[] released,
        int units, float t, float dt, BakeInput in, float[] windPass, float[] windDir, Vec3 tmpVec)
    {
        for (int u = 0; u < units; u++)
        {
            if (!released[u])
            {
                continue;
            }

            float fx = in.windAmbX;
            float fy = 0F;
            float fz = in.windAmbZ;
            boolean wake = false;

            if (in.windStrength != 0F)
            {
                float tw = t - windPass[u];

                if (tw >= 0F)
                {
                    float mag = in.windStrength * (float) Math.exp(-tw / Math.max(0.05F, in.windDecay));

                    fx += windDir[u * 3] * mag;
                    fy += windDir[u * 3 + 1] * mag;
                    fz += windDir[u * 3 + 2] * mag;
                    wake = mag > 0.5F;
                }
            }

            if (fx != 0F || fy != 0F || fz != 0F)
            {
                if (!wake && !bodies.isActive(bodyIds[u]))
                {
                    continue;
                }

                Vec3 cur = bodies.getLinearVelocity(bodyIds[u]);

                tmpVec.set(cur.getX() + fx * dt, cur.getY() + fy * dt, cur.getZ() + fz * dt);
                bodies.setLinearVelocity(bodyIds[u], tmpVec);

                if (wake)
                {
                    bodies.activateBody(bodyIds[u]);
                }
            }
        }
    }


    private static void checkJointBreaks(PhysicsSystem system, List<JointEntry> joints, float dt)
    {
        if (joints.isEmpty())
        {
            return;
        }

        DoubleBuffer p1 = ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asDoubleBuffer();
        DoubleBuffer p2 = ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asDoubleBuffer();

        for (int i = 0; i < joints.size(); i++)
        {
            JointEntry entry = joints.get(i);

            if (entry.broken || entry.breakForce >= Float.MAX_VALUE * 0.5F)
            {
                continue;
            }

            p1.clear();
            p2.clear();
            entry.constraint.getBody1PivotLocation(p1);
            entry.constraint.getBody2PivotLocation(p2);

            double dx = p1.get(0) - p2.get(0);
            double dy = p1.get(1) - p2.get(1);
            double dz = p1.get(2) - p2.get(2);
            double gap = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double threshold = Math.max(0.012D, entry.breakForce * 0.0005D);

            if (gap > threshold)
            {
                entry.broken = true;
                entry.constraint.setEnabled(false);
            }
        }
    }


    private static void addStaticBox(BodyInterface bodies, List<Integer> staticIds,
        float cx, float cy, float cz, float hx, float hy, float hz, float friction, float restitution)
    {
        BoxShape shape = new BoxShape(hx, hy, hz);
        BodyCreationSettings settings = new BodyCreationSettings(
            shape,
            new RVec3(cx, cy, cz),
            Quat.sIdentity(),
            EMotionType.Static,
            PhysicsLayers.STATIC
        );

        settings.setFriction(friction);
        settings.setRestitution(restitution);

        int id = bodies.createAndAddBody(settings, EActivation.DontActivate);

        staticIds.add(id);
    }


    private static void cleanupJolt(PhysicsSystem system, List<JointEntry> joints, int[] bodyIds,
        List<Integer> staticIds, BoxShape blockShape, BoxShape sectorShape, JobSystem jobs,
        TempAllocator temp, ObjectVsBroadPhaseLayerFilterTable broadPhaseFilter,
        BroadPhaseLayerInterfaceTable broadPhaseLayers, ObjectLayerPairFilterTable pairFilter)
    {
        if (system != null)
        {
            for (JointEntry entry : joints)
            {
                system.removeConstraint(entry.constraint);
            }

            BodyInterface bodies = system.getBodyInterface();

            for (int id : bodyIds)
            {
                if (id != -1)
                {
                    bodies.removeBody(id);
                    bodies.destroyBody(id);
                }
            }

            for (int id : staticIds)
            {
                bodies.removeBody(id);
                bodies.destroyBody(id);
            }

            system.close();
        }

        if (blockShape != null) blockShape.close();
        if (sectorShape != null) sectorShape.close();
        if (jobs != null) jobs.close();
        if (temp != null) temp.close();
        if (broadPhaseFilter != null) broadPhaseFilter.close();
        if (broadPhaseLayers != null) broadPhaseLayers.close();
        if (pairFilter != null) pairFilter.close();
    }


    private static long packPos(int x, int y, int z)
    {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (long) (y & 0xFFF);
    }


    private static int[] buildNeighbours(BakeInput in)
    {
        int count = in.count;
        Long2IntOpenHashMap index = new Long2IntOpenHashMap(count);

        index.defaultReturnValue(-1);

        for (int i = 0; i < count; i++)
        {
            index.put(packPos(in.rest[i * 3], in.rest[i * 3 + 1], in.rest[i * 3 + 2]), i);
        }

        int[] offsets = {1, 0, 0, -1, 0, 0, 0, 1, 0, 0, -1, 0, 0, 0, 1, 0, 0, -1};
        int[] neighbours = new int[count * 6];

        for (int i = 0; i < count; i++)
        {
            for (int k = 0; k < 6; k++)
            {
                neighbours[i * 6 + k] = index.get(packPos(
                    in.rest[i * 3] + offsets[k * 3],
                    in.rest[i * 3 + 1] + offsets[k * 3 + 1],
                    in.rest[i * 3 + 2] + offsets[k * 3 + 2]
                ));
            }
        }

        return neighbours;
    }


    private static int supportCheck(BakeInput in, BodyInterface bodies, int[] bodyIds,
        boolean[] released, int[] firstUnit, int[] neighbours, boolean[] reached, int[] queue, Vec3 tmpVec)
    {
        int count = in.count;

        Arrays.fill(reached, false);

        int head = 0;
        int tail = 0;

        for (int i = 0; i < count; i++)
        {
            if (!released[firstUnit[i]] && in.anchors[i])
            {
                reached[i] = true;
                queue[tail++] = i;
            }
        }

        while (head < tail)
        {
            int cur = queue[head++];

            for (int k = 0; k < 6; k++)
            {
                int nb = neighbours[cur * 6 + k];

                if (nb >= 0 && !released[firstUnit[nb]] && !reached[nb])
                {
                    reached[nb] = true;
                    queue[tail++] = nb;
                }
            }
        }

        int releasedNow = 0;

        for (int i = 0; i < count; i++)
        {
            if (released[firstUnit[i]] || reached[i])
            {
                continue;
            }

            int endUnit = i + 1 < count ? firstUnit[i + 1] : bodyIds.length;

            for (int u = firstUnit[i]; u < endUnit; u++)
            {
                bodies.setMotionType(bodyIds[u], EMotionType.Dynamic, EActivation.Activate);
                bodies.activateBody(bodyIds[u]);
                /* Collapse topple nudge so unsupported blocks buckle instead of resting in static equilibrium. */
                float latX = (hashUnit(i, u, in.seed, 10) - 0.5F) * 2.8F;
                float latZ = (hashUnit(i, u, in.seed, 11) - 0.5F) * 2.8F;
                tmpVec.set(latX, -1.8F, latZ);
                bodies.setLinearVelocity(bodyIds[u], tmpVec);
                tmpVec.set(
                    (hashUnit(i, u, in.seed, 12) - 0.5F) * 3.0F,
                    (hashUnit(i, u, in.seed, 13) - 0.5F) * 2.0F,
                    (hashUnit(i, u, in.seed, 14) - 0.5F) * 3.0F
                );
                bodies.setAngularVelocity(bodyIds[u], tmpVec);
                released[u] = true;
                releasedNow++;
            }
        }

        return releasedNow;
    }


    private static void launch(BodyInterface bodies, int bodyId, BakeInput in, int i, int octant, Vec3 tmpVec)
    {
        float vx = in.linVel[i * 3];
        float vy = in.linVel[i * 3 + 1];
        float vz = in.linVel[i * 3 + 2];

        float ax = in.angVel[i * 3];
        float ay = in.angVel[i * 3 + 1];
        float az = in.angVel[i * 3 + 2];

        if (octant >= 0 && in.shatterSpread > 0F)
        {
            int style = DestructionFractureMesh.clampStyle(in.fractureStyle);
            int variant = DestructionFractureMesh.variantFor(i, in.seed);
            float[] center = new float[3];

            DestructionFractureMesh.unitCenter(style, variant, octant, center);

            float sx = center[0] - 0.5F;
            float sy = center[1] - 0.5F;
            float sz = center[2] - 0.5F;
            float slen = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);

            if (slen > 1e-4F)
            {
                sx /= slen;
                sy /= slen;
                sz /= slen;
            }
            else
            {
                sx = (hashUnit(i, octant, in.seed, 6) - 0.5F) * 2F;
                sy = 0.25F;
                sz = (hashUnit(i, octant, in.seed, 7) - 0.5F) * 2F;
            }

            float spread = in.shatterSpread * (style == DestructionFractureMesh.STYLE_PARTICLES ? 2.2F : 2.8F);

            vx += sx * spread * (0.45F + hashUnit(i, octant, in.seed, 0));
            vy += (sy * 0.5F + 0.1F) * spread * (0.35F + hashUnit(i, octant, in.seed, 1)) + 0.35F * in.shatterSpread;
            vz += sz * spread * (0.45F + hashUnit(i, octant, in.seed, 2));

            float spin = in.shatterSpread * (style == DestructionFractureMesh.STYLE_PARTICLES ? 7F : 5F);

            ax += (hashUnit(i, octant, in.seed, 3) - 0.5F) * spin;
            ay += (hashUnit(i, octant, in.seed, 4) - 0.5F) * spin;
            az += (hashUnit(i, octant, in.seed, 5) - 0.5F) * spin;
        }
        if (vx * vx + vy * vy + vz * vz > 1e-8F)
        {
            tmpVec.set(vx, vy, vz);
            bodies.setLinearVelocity(bodyId, tmpVec);
        }

        if (ax * ax + ay * ay + az * az > 1e-8F)
        {
            tmpVec.set(ax, ay, az);
            bodies.setAngularVelocity(bodyId, tmpVec);
        }
    }


    private static float hashUnit(int a, int b, int seed, int channel)
    {
        int h = a * 374761393 + b * 668265263 + seed * 1442695041 + channel * 224682251;

        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= (h >>> 16);

        return (h & 0x7FFFFFFF) / 2147483648F;
    }


    private static boolean allAsleep(BodyInterface bodies, int[] bodyIds)
    {
        for (int id : bodyIds)
        {
            if (bodies.isActive(id))
            {
                return false;
            }
        }

        return true;
    }


    private static void record(BodyInterface bodies, int[] bodyIds, float[] data, int step,
        RVec3 tmpPos, Quat tmpRot)
    {
        int base = step * bodyIds.length * FLOATS_PER_BLOCK;

        for (int i = 0; i < bodyIds.length; i++)
        {
            bodies.getPositionAndRotation(bodyIds[i], tmpPos, tmpRot);

            int o = base + i * FLOATS_PER_BLOCK;

            data[o] = (float) tmpPos.xx();
            data[o + 1] = (float) tmpPos.yy();
            data[o + 2] = (float) tmpPos.zz();
            data[o + 3] = tmpRot.getX();
            data[o + 4] = tmpRot.getY();
            data[o + 5] = tmpRot.getZ();
            data[o + 6] = tmpRot.getW();
        }
    }


    private static final class JointEntry
    {
        final FixedConstraint constraint;
        final float breakForce;
        boolean broken;


        JointEntry(FixedConstraint constraint, float breakForce)
        {
            this.constraint = constraint;
            this.breakForce = breakForce;
        }
    }


    /**
     * Everything the simulation needs, snapshotted on the render thread.
     */
    public static class BakeInput
    {
        public int count;
        public int[] rest;
        public float[] linVel;
        public float[] angVel;
        public float groundY = Float.NaN;
        public float groundCx;
        public float groundCz;
        public float[] worldBoxes = new float[0];
        public float gravity;
        public float friction;
        public float restitution;
        public float duration;
        public float[] gravityCurve;
        public float[] releaseTimes;
        public boolean[] anchors;
        public int[] clusterIds;
        public float clusterBreak;
        public boolean[] shattered;
        public float shatterBreak;
        public float shatterSpread;
        public int fractureStyle;
        public int seed;
        public float windStrength;
        public float windFrontSpeed = 25F;
        public float windDecay = 0.8F;
        public float windAmbX;
        public float windAmbZ;
        public float epicX;
        public float epicY;
        public float epicZ;
    }


    /**
     * A finished bake: unit-centre positions + rotations per step.
     */
    public static class Bake
    {
        public final int count;
        public final int units;
        public final int[] unitBlock;
        public final byte[] unitOctant;
        public final int fractureStyle;
        public final int seed;
        public final int steps;
        public final float duration;
        private final float[] data;


        private Bake(int count, int units, int[] unitBlock, byte[] unitOctant, int fractureStyle, int seed, int steps, float duration, float[] data)
        {
            this.count = count;
            this.units = units;
            this.unitBlock = unitBlock;
            this.unitOctant = unitOctant;
            this.fractureStyle = fractureStyle;
            this.seed = seed;
            this.steps = steps;
            this.duration = duration;
            this.data = data;
        }

        public int floats()
        {
            return this.data.length;
        }


        float[] rawData()
        {
            return this.data;
        }


        public void sample(int index, float t01, Vector3f outPos, Quaternionf outRot)
        {
            float t = Math.min(Math.max(t01, 0F), 1F) * (this.steps - 1);
            int k = (int) t;
            float frac = t - k;
            int a = (k * this.units + index) * FLOATS_PER_BLOCK;

            if (frac <= 0F || k >= this.steps - 1)
            {
                outPos.set(this.data[a], this.data[a + 1], this.data[a + 2]);
                outRot.set(this.data[a + 3], this.data[a + 4], this.data[a + 5], this.data[a + 6]);

                return;
            }

            int b = a + this.units * FLOATS_PER_BLOCK;

            outPos.set(
                this.data[a] + (this.data[b] - this.data[a]) * frac,
                this.data[a + 1] + (this.data[b + 1] - this.data[a + 1]) * frac,
                this.data[a + 2] + (this.data[b + 2] - this.data[a + 2]) * frac
            );
            outRot.set(this.data[a + 3], this.data[a + 4], this.data[a + 5], this.data[a + 6]);
            outRot.slerp(new Quaternionf(this.data[b + 3], this.data[b + 4], this.data[b + 5], this.data[b + 6]), frac);
        }
    }
}
