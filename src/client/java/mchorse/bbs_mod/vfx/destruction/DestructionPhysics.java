package mchorse.bbs_mod.vfx.destruction;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.math.BlockPos;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import physx.PxTopLevelFunctions;
import physx.common.PxDefaultAllocator;
import physx.common.PxDefaultCpuDispatcher;
import physx.common.PxDefaultErrorCallback;
import physx.common.PxFoundation;
import physx.common.PxIDENTITYEnum;
import physx.common.PxQuat;
import physx.common.PxTolerancesScale;
import physx.common.PxTransform;
import physx.common.PxVec3;
import physx.extensions.PxFixedJoint;
import physx.extensions.PxRigidBodyExt;
import physx.geometry.PxBoxGeometry;
import physx.physics.PxFilterData;
import physx.physics.PxForceModeEnum;
import physx.physics.PxMaterial;
import physx.physics.PxPhysics;
import physx.physics.PxRigidBodyFlagEnum;
import physx.physics.PxRigidDynamic;
import physx.physics.PxRigidStatic;
import physx.physics.PxScene;
import physx.physics.PxSceneDesc;
import physx.physics.PxSceneFlagEnum;
import physx.physics.PxSceneFlags;
import physx.physics.PxShape;
import physx.physics.PxShapeFlagEnum;
import physx.physics.PxShapeFlags;
import physx.physics.PxSimulationFilterShader;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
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
 * NVIDIA PhysX 5 rigid-body bake and cache for DestructionBoxForm and ExplosionForm.
 */
public class DestructionPhysics
{
    private static final float SAMPLE_HZ = 30F;
    private static final long MAX_FLOATS = 80_000_000L;
    private static final long MAX_CACHE_FLOATS = 60_000_000L;
    private static final int FLOATS_PER_BLOCK = 7;
    private static final int FILE_MAGIC = 0x58444231;
    private static final long MAX_DISK_BYTES = 2_000_000_000L;

    public static int rebakeNonce;
    public static volatile String lastError;

    private static PxFoundation foundation;
    private static PxPhysics physics;
    private static PxDefaultCpuDispatcher dispatcher;
    private static PxSimulationFilterShader filterShader;
    private static boolean initTried;
    private static boolean initOk;

    private static final LinkedHashMap<Long, Bake> CACHE = new LinkedHashMap<>(16, 0.75F, true);
    private static final Map<Long, Long> LAST_USED = new ConcurrentHashMap<>();
    private static final Set<Long> PENDING = ConcurrentHashMap.newKeySet();

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor((r) ->
    {
        Thread thread = new Thread(r, "bbsvfx-destruction-physics");

        thread.setDaemon(true);

        return thread;
    });


    public static float blastImpulse(float dist, float radius, float strength)
    {
        float r = Math.max(1F, radius);
        float falloff = Math.max(0F, 1F - dist / r);

        return strength * falloff * falloff;
    }


    public static boolean failed()
    {
        return initTried && !initOk;
    }


    public static boolean available()
    {
        if (!initTried)
        {
            initTried = true;

            try
            {
                int version = PxTopLevelFunctions.getPHYSICS_VERSION();

                if (!adoptPhysicsModInstance())
                {
                    foundation = PxTopLevelFunctions.CreateFoundation(version, new PxDefaultAllocator(), new PxDefaultErrorCallback());
                    physics = PxTopLevelFunctions.CreatePhysics(version, foundation, new PxTolerancesScale());
                }

                dispatcher = PxTopLevelFunctions.DefaultCpuDispatcherCreate(Math.max(2, Runtime.getRuntime().availableProcessors() - 2));
                filterShader = PxTopLevelFunctions.DefaultFilterShader();

                try
                {
                    PxTopLevelFunctions.InitExtensions(physics);
                }
                catch (Throwable ignored)
                {}

                initOk = true;
                System.out.println("[bbsvfx] PhysX " + (version >> 24) + "." + ((version >> 16) & 0xff) + "." + ((version >> 8) & 0xff) + " initialised");
            }
            catch (Throwable e)
            {
                lastError = String.valueOf(e);
                System.err.println("[bbsvfx] PhysX unavailable, destruction physics mode disabled: " + e);
            }
        }

        return initOk;
    }


    private static boolean adoptPhysicsModInstance()
    {
        if (!FabricLoader.getInstance().isModLoaded("physicsmod"))
        {
            return false;
        }

        try
        {
            Class<?> starter = Class.forName("net.diebuddies.physics.StarterClient");
            Object theirFoundation = starter.getField("foundation").get(null);
            Object theirPhysics = starter.getField("physics").get(null);

            if (theirFoundation == null || theirPhysics == null)
            {
                return false;
            }

            foundation = (PxFoundation) theirFoundation;
            physics = (PxPhysics) theirPhysics;
            System.out.println("[bbsvfx] Sharing Physics Mod's PhysX foundation/physics instance");

            return true;
        }
        catch (Throwable e)
        {
            System.err.println("[bbsvfx] Could not adopt Physics Mod's PhysX instance, creating our own: " + e);

            return false;
        }
    }


    public static Bake trivialUnitBake(int count)
    {
        int[] unitBlock = new int[count];
        byte[] unitOctant = new byte[count];

        for (int i = 0; i < count; i++)
        {
            unitBlock[i] = i;
            unitOctant[i] = -1;
        }

        return new Bake(count, count, unitBlock, unitOctant, 0, 0F, new float[0]);
    }


    public static Bake customUnitBake(int count, int[] unitBlock, byte[] unitOctant)
    {
        return new Bake(count, unitBlock.length, unitBlock, unitOctant, 0, 0F, new float[0]);
    }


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
                    cacheBake(key, bake);
                }
            }
            catch (Throwable e)
            {
                lastError = String.valueOf(e);
                System.err.println("[bbsvfx] Destruction physics bake failed: " + e);
            }
            finally
            {
                PENDING.remove(key);
            }
        });
    }


    private static void cacheBake(long key, Bake bake)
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
        try
        {
            File dir = FabricLoader.getInstance().getGameDir()
                .resolve("config").resolve("bbs").resolve("destruction_bakes").toFile();

            dir.mkdirs();

            return dir;
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }


    private static File bakeFile(long key)
    {
        File dir = bakesDir();

        return dir == null ? null : new File(dir, Long.toHexString(key) + ".dbake");
    }


    public static void clearPersisted()
    {
        File dir = bakesDir();

        if (dir == null)
        {
            return;
        }

        File[] files = dir.listFiles();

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

        if (file == null || !file.isFile())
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
            byte[] raw = new byte[floats * 4];

            input.readFully(raw);

            float[] data = new float[floats];

            ByteBuffer.wrap(raw).asFloatBuffer().get(data);
            System.out.println("[bbsvfx] Destruction physics bake loaded from disk: " + count + " blocks (" + units + " units), "
                + steps + " steps, " + ((System.nanoTime() - start) / 1_000_000) + " ms");

            return new Bake(count, units, unitBlock, unitOctant, steps, duration, data);
        }
        catch (Exception e)
        {
            System.err.println("[bbsvfx] Destruction physics: unreadable bake file " + file.getName() + " (" + e + "), re-simulating");
            file.delete();

            return null;
        }
    }


    private static void saveBake(long key, Bake bake)
    {
        File file = bakeFile(key);

        if (file == null)
        {
            return;
        }

        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file), 1 << 16)))
        {
            out.writeInt(FILE_MAGIC);
            out.writeInt(bake.count);
            out.writeInt(bake.units);
            out.writeInt(bake.steps);
            out.writeFloat(bake.duration);

            for (int u = 0; u < bake.units; u++)
            {
                out.writeInt(bake.unitBlock[u]);
            }

            out.write(bake.unitOctant);

            float[] data = bake.rawData();
            byte[] raw = new byte[data.length * 4];

            ByteBuffer.wrap(raw).asFloatBuffer().put(data);
            out.writeInt(data.length);
            out.write(raw);
        }
        catch (Exception e)
        {
            System.err.println("[bbsvfx] Destruction physics: failed to persist bake (" + e + ")");
            file.delete();

            return;
        }

        trimBakesFolder(file);
    }


    private static void trimBakesFolder(File keep)
    {
        File dir = bakesDir();

        if (dir == null)
        {
            return;
        }

        File[] files = dir.listFiles((d, name) -> name.endsWith(".dbake"));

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


    private static Bake simulate(BakeInput in)
    {
        long start = System.nanoTime();
        int count = in.count;
        float duration = Math.max(0.5F, in.duration);

        int[] firstUnit = new int[count];
        int units = 0;

        for (int i = 0; i < count; i++)
        {
            firstUnit[i] = units;
            units += in.shattered != null && in.shattered[i] ? 8 : 1;
        }

        int[] unitBlock = new int[units];
        byte[] unitOctant = new byte[units];

        fillUnitLayout(count, in.shattered, unitBlock, unitOctant);

        float hz = computeSampleHz(units, duration);
        int steps = Math.max(2, (int) (duration * hz) + 1);
        float dt = duration / (steps - 1);

        SimContext sim = new SimContext(units);

        try
        {
            sim.initScene(in);

            boolean[] released = new boolean[units];
            int releasedCount = sim.populateBodies(in, units, unitBlock, unitOctant, released);

            if (in.shattered != null)
            {
                sim.createShatterJoints(in, count, firstUnit);
            }

            int[] neighbours = in.anchors != null || in.clusterIds != null ? buildNeighbours(in) : null;

            if (in.clusterIds != null)
            {
                sim.createClusterJoints(in, count, firstUnit, neighbours);
            }

            float[] data = new float[steps * units * FLOATS_PER_BLOCK];

            record(sim.bodies, data, 0);

            int baked = runSteps(sim, in, count, units, unitBlock, firstUnit, neighbours, released, releasedCount, steps, dt, data);

            if (baked < steps)
            {
                data = Arrays.copyOf(data, baked * units * FLOATS_PER_BLOCK);
            }

            System.out.println("[bbsvfx] Destruction physics baked: " + count + " blocks (" + units + " units), " + baked + "/" + steps + " steps @ " + Math.round(hz)
                + " Hz (settled at " + String.format("%.1f", (baked - 1) * dt) + "s), " + (sim.statics.size() - (Float.isNaN(in.groundY) ? 0 : 1))
                + " world colliders, " + sim.joints.size() + " joints, " + ((System.nanoTime() - start) / 1_000_000) + " ms");

            return new Bake(count, units, unitBlock, unitOctant, baked, (baked - 1) * dt, data);
        }
        finally
        {
            sim.dispose();
        }
    }


    private static void fillUnitLayout(int count, boolean[] shattered, int[] unitBlock, byte[] unitOctant)
    {
        for (int i = 0, u = 0; i < count; i++)
        {
            if (shattered != null && shattered[i])
            {
                for (byte o = 0; o < 8; o++)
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
    }


    private static float computeSampleHz(int units, float duration)
    {
        float hz = SAMPLE_HZ;
        long floatsAt30 = (long) (duration * SAMPLE_HZ + 2) * units * FLOATS_PER_BLOCK;

        if (floatsAt30 > MAX_FLOATS)
        {
            hz = MAX_FLOATS / ((float) units * FLOATS_PER_BLOCK * duration);
            hz = Math.max(5F, hz);
        }

        return hz;
    }


    private static int runSteps(SimContext sim, BakeInput in, int count, int units, int[] unitBlock, int[] firstUnit,
        int[] neighbours, boolean[] released, int releasedCount, int steps, float dt, float[] data)
    {
        boolean[] reached = in.anchors != null ? new boolean[count] : null;
        int[] queue = in.anchors != null ? new int[count] : null;
        boolean supportDirty = in.anchors != null;

        boolean wind = in.windStrength != 0F || in.windAmbX != 0F || in.windAmbZ != 0F;
        float[] windPass = wind ? new float[units] : null;
        float[] windDir = wind ? new float[units * 3] : null;
        float windOver = wind ? computeWindTables(in, units, unitBlock, windPass, windDir) : 0F;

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
                        sim.bodies[u].setRigidBodyFlag(PxRigidBodyFlagEnum.eKINEMATIC, false);
                        launch(sim.bodies[u], in, unitBlock[u], sim.tmpVec);
                        sim.bodies[u].wakeUp();
                        released[u] = true;
                        releasedCount++;
                        releasedThisStep = true;
                    }
                }
            }

            if (in.anchors != null && (supportDirty || releasedThisStep))
            {
                releasedCount += supportCheck(in, sim.bodies, released, firstUnit, neighbours, reached, queue);
                supportDirty = false;
            }

            if (in.gravityCurve != null)
            {
                currentGravity = updateStepGravity(sim, in, released, units, step, steps, currentGravity);
            }

            if (wind)
            {
                applyWindForces(sim, in, released, units, t, windPass, windDir);
            }

            sim.scene.simulate(dt);
            sim.scene.fetchResults(true);
            record(sim.bodies, data, step);
            baked++;

            if (in.gravityCurve == null && releasedCount >= units && step % 5 == 0
                && (!wind || t > windOver) && allAsleep(sim.bodies))
            {
                break;
            }
        }

        return baked;
    }


    private static float computeWindTables(BakeInput in, int units, int[] unitBlock, float[] windPass, float[] windDir)
    {
        float windOver = 0F;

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

        return windOver + 3F * Math.max(0.05F, in.windDecay);
    }


    private static float updateStepGravity(SimContext sim, BakeInput in, boolean[] released, int units,
        int step, int steps, float currentGravity)
    {
        float g = in.gravityCurve[Math.min(in.gravityCurve.length - 1,
            (int) ((step / (float) (steps - 1)) * (in.gravityCurve.length - 1)))];

        if (Math.abs(g - currentGravity) > 1e-4F)
        {
            sim.tmpVec.setX(0F);
            sim.tmpVec.setY(-g);
            sim.tmpVec.setZ(0F);
            sim.scene.setGravity(sim.tmpVec);

            for (int u = 0; u < units; u++)
            {
                if (released[u])
                {
                    sim.bodies[u].wakeUp();
                }
            }

            return g;
        }

        return currentGravity;
    }


    private static void applyWindForces(SimContext sim, BakeInput in, boolean[] released, int units,
        float t, float[] windPass, float[] windDir)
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
                sim.tmpVec.setX(fx);
                sim.tmpVec.setY(fy);
                sim.tmpVec.setZ(fz);
                sim.bodies[u].addForce(sim.tmpVec, PxForceModeEnum.eACCELERATION, wake);
            }
        }
    }


    private static void addStaticBox(PxScene scene, List<PxRigidStatic> statics, PxShapeFlags shapeFlags,
        PxFilterData filterData, PxMaterial material, PxVec3 tmpVec, PxTransform tmpPose,
        float cx, float cy, float cz, float hx, float hy, float hz)
    {
        tmpVec.setX(cx);
        tmpVec.setY(cy);
        tmpVec.setZ(cz);
        tmpPose.setP(tmpVec);

        PxBoxGeometry geom = new PxBoxGeometry(hx, hy, hz);
        PxShape shape = physics.createShape(geom, material, true, shapeFlags);

        shape.setSimulationFilterData(filterData);
        geom.destroy();

        PxRigidStatic body = physics.createRigidStatic(tmpPose);

        body.attachShape(shape);
        scene.addActor(body);
        statics.add(body);
    }


    private static int[] buildNeighbours(BakeInput in)
    {
        int count = in.count;
        Long2IntOpenHashMap index = new Long2IntOpenHashMap(count);

        index.defaultReturnValue(-1);

        for (int i = 0; i < count; i++)
        {
            index.put(BlockPos.asLong(in.rest[i * 3], in.rest[i * 3 + 1], in.rest[i * 3 + 2]), i);
        }

        int[] offsets = {1, 0, 0, -1, 0, 0, 0, 1, 0, 0, -1, 0, 0, 0, 1, 0, 0, -1};
        int[] neighbours = new int[count * 6];

        for (int i = 0; i < count; i++)
        {
            for (int k = 0; k < 6; k++)
            {
                neighbours[i * 6 + k] = index.get(BlockPos.asLong(
                    in.rest[i * 3] + offsets[k * 3],
                    in.rest[i * 3 + 1] + offsets[k * 3 + 1],
                    in.rest[i * 3 + 2] + offsets[k * 3 + 2]));
            }
        }

        return neighbours;
    }


    private static int supportCheck(BakeInput in, PxRigidDynamic[] bodies, boolean[] released, int[] firstUnit,
        int[] neighbours, boolean[] reached, int[] queue)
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

            int unitsOfBlock = in.shattered != null && in.shattered[i] ? 8 : 1;

            for (int u = firstUnit[i]; u < firstUnit[i] + unitsOfBlock; u++)
            {
                bodies[u].setRigidBodyFlag(PxRigidBodyFlagEnum.eKINEMATIC, false);
                bodies[u].wakeUp();
                released[u] = true;
                releasedNow++;
            }
        }

        return releasedNow;
    }


    private static void launch(PxRigidDynamic body, BakeInput in, int i, PxVec3 tmpVec)
    {
        float vx = in.linVel[i * 3];
        float vy = in.linVel[i * 3 + 1];
        float vz = in.linVel[i * 3 + 2];

        if (vx * vx + vy * vy + vz * vz > 1e-8F)
        {
            tmpVec.setX(vx);
            tmpVec.setY(vy);
            tmpVec.setZ(vz);
            body.setLinearVelocity(tmpVec);
        }

        float ax = in.angVel[i * 3];
        float ay = in.angVel[i * 3 + 1];
        float az = in.angVel[i * 3 + 2];

        if (ax * ax + ay * ay + az * az > 1e-8F)
        {
            tmpVec.setX(ax);
            tmpVec.setY(ay);
            tmpVec.setZ(az);
            body.setAngularVelocity(tmpVec);
        }
    }


    private static boolean allAsleep(PxRigidDynamic[] bodies)
    {
        for (PxRigidDynamic body : bodies)
        {
            if (!body.isSleeping())
            {
                return false;
            }
        }

        return true;
    }


    private static void record(PxRigidDynamic[] bodies, float[] data, int step)
    {
        int base = step * bodies.length * FLOATS_PER_BLOCK;

        for (int i = 0; i < bodies.length; i++)
        {
            PxTransform pose = bodies[i].getGlobalPose();
            PxVec3 p = pose.getP();
            PxQuat q = pose.getQ();
            int o = base + i * FLOATS_PER_BLOCK;

            data[o] = p.getX();
            data[o + 1] = p.getY();
            data[o + 2] = p.getZ();
            data[o + 3] = q.getX();
            data[o + 4] = q.getY();
            data[o + 5] = q.getZ();
            data[o + 6] = q.getW();
        }
    }


    private static final class SimContext
    {
        private final PxRigidDynamic[] bodies;
        private final List<PxRigidStatic> statics = new ArrayList<>();
        private final List<PxFixedJoint> joints = new ArrayList<>();
        private final PxVec3 tmpVec = new PxVec3();
        private final PxTransform tmpPose = new PxTransform(PxIDENTITYEnum.PxIdentity);

        private PxScene scene;
        private PxMaterial material;
        private PxShape blockShape;
        private PxShape sectorShape;
        private PxSceneDesc sceneDesc;
        private PxSceneFlags sceneFlags;
        private PxShapeFlags shapeFlags;
        private PxFilterData filterData;
        private PxBoxGeometry blockGeom;
        private PxBoxGeometry sectorGeom;


        private SimContext(int units)
        {
            this.bodies = new PxRigidDynamic[units];
        }


        private void initScene(BakeInput in)
        {
            this.tmpVec.setX(0F);
            this.tmpVec.setY(-in.gravity);
            this.tmpVec.setZ(0F);

            this.sceneDesc = new PxSceneDesc(physics.getTolerancesScale());
            this.sceneDesc.setGravity(this.tmpVec);
            this.sceneDesc.setCpuDispatcher(dispatcher);
            this.sceneDesc.setFilterShader(filterShader);
            this.sceneFlags = new PxSceneFlags(PxSceneFlagEnum.eENABLE_ENHANCED_DETERMINISM.value
                | PxSceneFlagEnum.eENABLE_STABILIZATION.value | PxSceneFlagEnum.eENABLE_CCD.value);
            this.sceneDesc.setFlags(this.sceneFlags);
            this.scene = physics.createScene(this.sceneDesc);

            this.material = physics.createMaterial(in.friction, in.friction, in.restitution);
            this.shapeFlags = new PxShapeFlags((byte) (PxShapeFlagEnum.eSCENE_QUERY_SHAPE.value | PxShapeFlagEnum.eSIMULATION_SHAPE.value));
            this.filterData = new PxFilterData(1, 1, 0, 0);

            this.blockGeom = new PxBoxGeometry(0.5F, 0.5F, 0.5F);
            this.blockShape = physics.createShape(this.blockGeom, this.material, false, this.shapeFlags);
            this.blockShape.setSimulationFilterData(this.filterData);
            this.sectorGeom = new PxBoxGeometry(0.25F, 0.25F, 0.25F);
            this.sectorShape = physics.createShape(this.sectorGeom, this.material, false, this.shapeFlags);
            this.sectorShape.setSimulationFilterData(this.filterData);

            if (!Float.isNaN(in.groundY))
            {
                addStaticBox(this.scene, this.statics, this.shapeFlags, this.filterData, this.material, this.tmpVec, this.tmpPose,
                    in.groundCx, in.groundY - 1F, in.groundCz, 500F, 1F, 500F);
            }

            for (int b = 0; b < in.worldBoxes.length; b += 6)
            {
                addStaticBox(this.scene, this.statics, this.shapeFlags, this.filterData, this.material, this.tmpVec, this.tmpPose,
                    in.worldBoxes[b], in.worldBoxes[b + 1], in.worldBoxes[b + 2],
                    in.worldBoxes[b + 3], in.worldBoxes[b + 4], in.worldBoxes[b + 5]);
            }
        }


        private int populateBodies(BakeInput in, int units, int[] unitBlock, byte[] unitOctant, boolean[] released)
        {
            int releasedCount = 0;

            for (int u = 0; u < units; u++)
            {
                int i = unitBlock[u];
                int o = unitOctant[u];

                if (o < 0)
                {
                    this.tmpVec.setX(in.rest[i * 3] + 0.5F);
                    this.tmpVec.setY(in.rest[i * 3 + 1] + 0.5F);
                    this.tmpVec.setZ(in.rest[i * 3 + 2] + 0.5F);
                }
                else
                {
                    this.tmpVec.setX(in.rest[i * 3] + ((o & 1) == 0 ? 0.25F : 0.75F));
                    this.tmpVec.setY(in.rest[i * 3 + 1] + ((o & 2) == 0 ? 0.25F : 0.75F));
                    this.tmpVec.setZ(in.rest[i * 3 + 2] + ((o & 4) == 0 ? 0.25F : 0.75F));
                }

                this.tmpPose.setP(this.tmpVec);

                PxRigidDynamic body = physics.createRigidDynamic(this.tmpPose);

                body.attachShape(o < 0 ? this.blockShape : this.sectorShape);
                PxRigidBodyExt.updateMassAndInertia(body, 1F);
                body.setRigidBodyFlag(PxRigidBodyFlagEnum.eENABLE_CCD, true);
                body.setLinearDamping(0.05F);
                body.setAngularDamping(0.15F);
                body.setSleepThreshold(0.05F);

                if (in.releaseTimes != null && in.releaseTimes[i] > 0F)
                {
                    body.setRigidBodyFlag(PxRigidBodyFlagEnum.eKINEMATIC, true);
                }
                else
                {
                    launch(body, in, i, this.tmpVec);
                    released[u] = true;
                    releasedCount++;
                }

                this.scene.addActor(body);
                this.bodies[u] = body;
            }

            return releasedCount;
        }


        private void createShatterJoints(BakeInput in, int count, int[] firstUnit)
        {
            float breakForce = in.shatterBreak > 0F ? in.shatterBreak : Float.MAX_VALUE;
            PxTransform frame0 = new PxTransform(PxIDENTITYEnum.PxIdentity);
            PxTransform frame1 = new PxTransform(PxIDENTITYEnum.PxIdentity);

            try
            {
                for (int i = 0; i < count; i++)
                {
                    if (!in.shattered[i])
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

                            this.tmpVec.setX(dx);
                            this.tmpVec.setY(dy);
                            this.tmpVec.setZ(dz);
                            frame0.setP(this.tmpVec);
                            this.tmpVec.setX(-dx);
                            this.tmpVec.setY(-dy);
                            this.tmpVec.setZ(-dz);
                            frame1.setP(this.tmpVec);

                            PxFixedJoint joint = PxTopLevelFunctions.FixedJointCreate(physics,
                                this.bodies[firstUnit[i] + o], frame0, this.bodies[firstUnit[i] + o2], frame1);

                            joint.setBreakForce(breakForce, breakForce);
                            this.joints.add(joint);
                        }
                    }
                }
            }
            finally
            {
                frame0.destroy();
                frame1.destroy();
            }
        }


        private void createClusterJoints(BakeInput in, int count, int[] firstUnit, int[] neighbours)
        {
            float breakForce = in.clusterBreak > 0F ? in.clusterBreak : Float.MAX_VALUE;
            PxTransform frame0 = new PxTransform(PxIDENTITYEnum.PxIdentity);
            PxTransform frame1 = new PxTransform(PxIDENTITYEnum.PxIdentity);

            try
            {
                for (int i = 0; i < count; i++)
                {
                    if (in.shattered != null && in.shattered[i])
                    {
                        continue;
                    }

                    for (int k = 0; k < 6; k++)
                    {
                        int j = neighbours[i * 6 + k];

                        if (j <= i || in.clusterIds[i] != in.clusterIds[j] || (in.shattered != null && in.shattered[j]))
                        {
                            continue;
                        }

                        float dx = (in.rest[j * 3] - in.rest[i * 3]) * 0.5F;
                        float dy = (in.rest[j * 3 + 1] - in.rest[i * 3 + 1]) * 0.5F;
                        float dz = (in.rest[j * 3 + 2] - in.rest[i * 3 + 2]) * 0.5F;

                        this.tmpVec.setX(dx);
                        this.tmpVec.setY(dy);
                        this.tmpVec.setZ(dz);
                        frame0.setP(this.tmpVec);
                        this.tmpVec.setX(-dx);
                        this.tmpVec.setY(-dy);
                        this.tmpVec.setZ(-dz);
                        frame1.setP(this.tmpVec);

                        PxFixedJoint joint = PxTopLevelFunctions.FixedJointCreate(physics,
                            this.bodies[firstUnit[i]], frame0, this.bodies[firstUnit[j]], frame1);

                        joint.setBreakForce(breakForce, breakForce);
                        this.joints.add(joint);
                    }
                }
            }
            finally
            {
                frame0.destroy();
                frame1.destroy();
            }
        }


        private void dispose()
        {
            for (PxFixedJoint joint : this.joints)
            {
                joint.release();
            }

            for (PxRigidDynamic body : this.bodies)
            {
                if (body != null)
                {
                    body.release();
                }
            }

            for (PxRigidStatic collider : this.statics)
            {
                collider.release();
            }

            if (this.blockShape != null) this.blockShape.release();
            if (this.sectorShape != null) this.sectorShape.release();
            if (this.material != null) this.material.release();
            if (this.scene != null) this.scene.release();
            if (this.blockGeom != null) this.blockGeom.destroy();
            if (this.sectorGeom != null) this.sectorGeom.destroy();
            if (this.filterData != null) this.filterData.destroy();
            if (this.shapeFlags != null) this.shapeFlags.destroy();
            if (this.sceneFlags != null) this.sceneFlags.destroy();
            if (this.sceneDesc != null) this.sceneDesc.destroy();

            this.tmpPose.destroy();
            this.tmpVec.destroy();
        }
    }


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
        public float windStrength;
        public float windFrontSpeed = 25F;
        public float windDecay = 0.8F;
        public float windAmbX;
        public float windAmbZ;
        public float epicX;
        public float epicY;
        public float epicZ;
    }


    public static class Bake
    {
        public final int count;
        public final int units;
        public final int[] unitBlock;
        public final byte[] unitOctant;
        public final int steps;
        public final float duration;
        private final float[] data;


        private Bake(int count, int units, int[] unitBlock, byte[] unitOctant, int steps, float duration, float[] data)
        {
            this.count = count;
            this.units = units;
            this.unitBlock = unitBlock;
            this.unitOctant = unitOctant;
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
