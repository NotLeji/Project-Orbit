package mchorse.bbs_mod.vfx.destruction;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.DamageControl;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.BeamForm;
import mchorse.bbs_mod.forms.forms.DestructionBlock;
import mchorse.bbs_mod.forms.forms.DestructionBoxForm;
import mchorse.bbs_mod.forms.forms.DomeForm;
import mchorse.bbs_mod.forms.forms.ExplosionForm;
import mchorse.bbs_mod.forms.structure.StructureSelection;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Captures world regions into DestructionBox, Explosion, Beam, and Dome VFX forms and manages
 * undo / rescan / damage-control restoration verification.
 */
public final class DestructionCapture
{
    private static final float DOME_EXTENT_DEFAULT = 40F;

    private static List<BlockPos> lastCutPos;
    private static List<BlockState> lastCutState;
    private static RegistryKey<World> lastWorld;

    private static final WeakHashMap<ExplosionForm, double[]> ORIGINS = new WeakHashMap<>();
    private static volatile double[] lastOrigin;
    private static volatile ExplosionForm lastForm;

    private static DomeForm lastDomeForm;
    private static Replay lastDomeReplay;
    private static int lastDomeOx;
    private static int lastDomeOz;

    private static volatile DomeForm renderedDomeForm;
    private static volatile double[] lastDomeOrigin;

    private static final AtomicBoolean RESCAN_RUNNING = new AtomicBoolean();


    private DestructionCapture()
    {}


    private static float hash01(int x, int y, int z)
    {
        long h = x * 374761393L + y * 668265263L + z * 2147483647L;

        h = (h ^ (h >>> 13)) * 1274126177L;

        return ((h ^ (h >>> 16)) & 0xffffff) / (float) 0x1000000;
    }


    public static void capture(Film film)
    {
        if (film == null || !StructureSelection.isReady())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        World world = mc.world;

        if (world == null)
        {
            return;
        }

        BlockPos min = StructureSelection.getMin();
        BlockPos max = StructureSelection.getMax();
        DestructionBoxForm form = new DestructionBoxForm();
        List<BlockPos> cut = new ArrayList<>();
        List<BlockState> old = new ArrayList<>();

        float rough = BBSSettings.destructionRoughness == null ? 0F : BBSSettings.destructionRoughness.get() / 100F;
        int feather = rough <= 0F ? 0 : 1 + Math.round(rough * 3F);

        for (int x = min.getX(); x <= max.getX(); x++)
        {
            for (int y = min.getY(); y <= max.getY(); y++)
            {
                for (int z = min.getZ(); z <= max.getZ(); z++)
                {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = world.getBlockState(pos);

                    if (state.isAir() || shouldFeatherSkip(x, y, z, min, max, feather))
                    {
                        continue;
                    }

                    int tint = mc.getBlockColors().getColor(state, world, pos, 0);
                    int light = VfxWorldCapture.captureLight(world, pos);

                    form.blocks.addBlock(x - min.getX(), y - min.getY(), z - min.getZ(), state, tint, light);
                    cut.add(pos);
                    old.add(state);
                }
            }
        }

        if (form.blocks.getList().isEmpty())
        {
            return;
        }

        addActorReplay(film, form, min.getX(), min.getY(), min.getZ());
        cutOnServer(mc, world, cut, old, false);
        StructureSelection.clear();
    }


    private static boolean shouldFeatherSkip(int x, int y, int z, BlockPos min, BlockPos max, int feather)
    {
        if (feather <= 0)
        {
            return false;
        }

        int d = Math.min(
            Math.min(Math.min(x - min.getX(), max.getX() - x), Math.min(y - min.getY(), max.getY() - y)),
            Math.min(z - min.getZ(), max.getZ() - z));

        return d < feather && hash01(x, y, z) > (d + 0.5F) / feather;
    }


    public static void captureExplosion(Film film)
    {
        if (film == null || !StructureSelection.isReady())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        World world = mc.world;

        if (world == null)
        {
            return;
        }

        BlockPos min = StructureSelection.getMin();
        BlockPos max = StructureSelection.getMax();
        float ecx = (min.getX() + max.getX() + 1) * 0.5F;
        float ecy = (min.getY() + max.getY() + 1) * 0.5F;
        float ecz = (min.getZ() + max.getZ() + 1) * 0.5F;
        float radius = Math.max(1F, Math.max(
            max.getX() - min.getX() + 1,
            Math.max(max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1)) * 0.5F);
        float radiusSq = radius * radius;

        ExplosionForm form = new ExplosionForm();
        List<BlockPos> cut = new ArrayList<>();
        List<BlockState> old = new ArrayList<>();
        int[] bounds = scanSphereBlocks(mc, world, form, min, max, ecx, ecy, ecz, radiusSq, cut, old);

        if (form.blocks.getList().isEmpty())
        {
            return;
        }

        float px = (bounds[0] + bounds[3] + 1) * 0.5F;
        float py = bounds[1];
        float pz = (bounds[2] + bounds[4] + 1) * 0.5F;
        float maxDist = maxBlockDistance(form, px, py, pz);

        form.pointX.set(px);
        form.pointY.set(py);
        form.pointZ.set(pz);
        form.scanRadius.set(radius);
        form.physExplosionRadius.set(maxDist * 1.5F);

        float bendR = Math.min(320F, Math.max(form.bendScanRadius.get(), maxDist * 2.2F));

        form.bendScanRadius.set(bendR);
        form.bendRadius.set(bendR);

        scanFoliageInto(world, mc, form, min.getX(), min.getY(), min.getZ(),
            min.getX() + px, min.getY() + py, min.getZ() + pz,
            ecx, ecy, ecz, radiusSq, bendR, cut, old);

        addActorReplay(film, form, min.getX(), min.getY(), min.getZ());
        cutOnServer(mc, world, cut, old, false);
        StructureSelection.clear();
    }


    private static int[] scanSphereBlocks(MinecraftClient mc, World world, ExplosionForm form, BlockPos min, BlockPos max,
        float ecx, float ecy, float ecz, float radiusSq, List<BlockPos> cut, List<BlockState> old)
    {
        boolean hemisphere = form.scanHemisphere.get();
        int lMinX = Integer.MAX_VALUE;
        int lMinY = Integer.MAX_VALUE;
        int lMinZ = Integer.MAX_VALUE;
        int lMaxX = Integer.MIN_VALUE;
        int lMaxZ = Integer.MIN_VALUE;

        for (int x = min.getX(); x <= max.getX(); x++)
        {
            for (int y = min.getY(); y <= max.getY(); y++)
            {
                for (int z = min.getZ(); z <= max.getZ(); z++)
                {
                    float dx = x + 0.5F - ecx;
                    float dy = y + 0.5F - ecy;
                    float dz = z + 0.5F - ecz;

                    if (dx * dx + dy * dy + dz * dz > radiusSq || (hemisphere && y + 0.5F > ecy))
                    {
                        continue;
                    }

                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = world.getBlockState(pos);

                    if (state.isAir())
                    {
                        continue;
                    }

                    int tint = mc.getBlockColors().getColor(state, world, pos, 0);
                    int light = VfxWorldCapture.captureLight(world, pos);
                    int lx = x - min.getX();
                    int ly = y - min.getY();
                    int lz = z - min.getZ();

                    form.blocks.addBlock(lx, ly, lz, state, tint, light);
                    cut.add(pos);
                    old.add(state);

                    lMinX = Math.min(lMinX, lx);
                    lMinY = Math.min(lMinY, ly);
                    lMinZ = Math.min(lMinZ, lz);
                    lMaxX = Math.max(lMaxX, lx);
                    lMaxZ = Math.max(lMaxZ, lz);
                }
            }
        }

        return new int[] {lMinX, lMinY, lMinZ, lMaxX, lMaxZ};
    }


    private static float maxBlockDistance(ExplosionForm form, float px, float py, float pz)
    {
        float maxDist = 1F;

        for (DestructionBlock block : form.blocks.getAllTyped())
        {
            float bx = block.x.get() + 0.5F - px;
            float by = block.y.get() + 0.5F - py;
            float bz = block.z.get() + 0.5F - pz;

            maxDist = Math.max(maxDist, (float) Math.sqrt(bx * bx + by * by + bz * bz));
        }

        return maxDist;
    }


    private static void scanFoliageInto(World world, MinecraftClient mc, ExplosionForm form,
        int originX, int originY, int originZ, float epicWorldX, float epicWorldY, float epicWorldZ,
        float ecx, float ecy, float ecz, float blastRadiusSq, float bendR,
        List<BlockPos> cut, List<BlockState> old)
    {
        if (bendR <= 1F)
        {
            return;
        }

        int cx = Math.round(epicWorldX);
        int cy = Math.round(epicWorldY);
        int cz = Math.round(epicWorldZ);
        int r = Math.round(bendR);
        int[] stats = collectFoliageCylinder(world, mc, form, originX, originY, originZ,
            cx, cy, cz, ecx, ecy, ecz, blastRadiusSq, r, cut, old);
        int grown = expandTreeClosure(world, mc, form, originX, originY, originZ, cx, cz, r, cut, old);

        System.out.println("[bbsvfx] foliage scan r=" + r + " @ " + cx + "," + cy + "," + cz + ": "
            + stats[2] + " blocks + " + grown + " tree-closure, " + stats[1] + "/" + stats[0] + " columns loaded");
    }


    private static int[] collectFoliageCylinder(World world, MinecraftClient mc, ExplosionForm form,
        int originX, int originY, int originZ, int cx, int cy, int cz, float ecx, float ecy, float ecz,
        float blastRadiusSq, int r, List<BlockPos> cut, List<BlockState> old)
    {
        int cols = 0;
        int loadedCols = 0;
        int found = 0;

        for (int x = cx - r; x <= cx + r; x++)
        {
            for (int z = cz - r; z <= cz + r; z++)
            {
                int ddx = x - cx;
                int ddz = z - cz;

                if (ddx * ddx + ddz * ddz > r * r)
                {
                    continue;
                }

                cols++;

                if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4))
                {
                    continue;
                }

                loadedCols++;

                int top = Math.max(world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z), cy + 64);

                for (int y = Math.max(world.getBottomY(), cy - 12); y < top; y++)
                {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = world.getBlockState(pos);

                    if (state.isAir() || !VfxWorldCapture.isFoliage(state))
                    {
                        continue;
                    }

                    if (blastRadiusSq > 0F)
                    {
                        float sdx = x + 0.5F - ecx;
                        float sdy = y + 0.5F - ecy;
                        float sdz = z + 0.5F - ecz;

                        if (sdx * sdx + sdy * sdy + sdz * sdz <= blastRadiusSq)
                        {
                            continue;
                        }
                    }

                    int tint = mc.getBlockColors().getColor(state, world, pos, 0);
                    int light = VfxWorldCapture.captureLight(world, pos);

                    form.foliage.addBlock(x - originX, y - originY, z - originZ, state, tint, light);
                    cut.add(pos);
                    old.add(state);
                    found++;
                }
            }
        }

        return new int[] {cols, loadedCols, found};
    }


    private static int expandTreeClosure(World world, MinecraftClient mc, ExplosionForm form,
        int originX, int originY, int originZ, int cx, int cz, int r,
        List<BlockPos> cut, List<BlockState> old)
    {
        LongOpenHashSet captured = new LongOpenHashSet(cut.size() * 2);

        for (BlockPos pos : cut)
        {
            captured.add(pos.asLong());
        }

        ArrayDeque<BlockPos> queue = new ArrayDeque<>(cut);
        float maxR2 = (r + 16F) * (r + 16F);
        int grown = 0;

        while (!queue.isEmpty())
        {
            BlockPos pos = queue.poll();

            for (Direction dir : Direction.values())
            {
                BlockPos next = pos.offset(dir);

                if (captured.contains(next.asLong()))
                {
                    continue;
                }

                float ddx = next.getX() + 0.5F - cx;
                float ddz = next.getZ() + 0.5F - cz;

                if (ddx * ddx + ddz * ddz > maxR2)
                {
                    continue;
                }

                BlockState state = world.getBlockState(next);

                if (state.isAir() || !(state.isIn(BlockTags.LOGS) || state.isIn(BlockTags.LEAVES)))
                {
                    continue;
                }

                int tint = mc.getBlockColors().getColor(state, world, next, 0);
                int light = VfxWorldCapture.captureLight(world, next);

                form.foliage.addBlock(next.getX() - originX, next.getY() - originY, next.getZ() - originZ,
                    state, tint, light);
                cut.add(next);
                old.add(state);
                captured.add(next.asLong());
                queue.add(next);
                grown++;
            }
        }

        return grown;
    }


    public static void noteOrigin(ExplosionForm form, double ox, double oy, double oz)
    {
        double[] origin = {ox, oy, oz};

        synchronized (ORIGINS)
        {
            ORIGINS.put(form, origin);
        }

        lastOrigin = origin;
        lastForm = form;
    }


    public static void captureBeam(Film film)
    {
        if (film == null || !StructureSelection.isReady())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        World world = mc.world;
        MinecraftServer server = mc.getServer();

        if (world == null || server == null)
        {
            return;
        }

        BlockPos min = StructureSelection.getMin();
        BlockPos max = StructureSelection.getMax();
        int ox = (int) Math.floor((min.getX() + max.getX() + 1) * 0.5F);
        int oz = (int) Math.floor((min.getZ() + max.getZ() + 1) * 0.5F);
        float radius = Math.max(1F, Math.max(max.getX() - min.getX() + 1, max.getZ() - min.getZ() + 1) * 0.5F);
        float depth = Math.min(32F, Math.max(1F, max.getY() - min.getY() + 1));
        int oy = world.getTopY(Heightmap.Type.MOTION_BLOCKING, ox, oz) - Math.round(depth);

        BeamForm form = new BeamForm();

        form.destruction.set(true);
        form.destructRadius.set(radius);
        form.destructDepth.set(depth);

        List<BlockPos> cut = new ArrayList<>();
        List<BlockState> old = new ArrayList<>();
        carveBeamBowl(mc, world, form, ox, oy, oz, radius, depth, cut, old);

        if (cut.isEmpty())
        {
            return;
        }

        addActorReplay(film, form, ox, oy, oz);
        cutClientAndServer(mc, world, cut, old, false);
        StructureSelection.clear();
    }


    private static void carveBeamBowl(MinecraftClient mc, World world, BeamForm form, int ox, int oy, int oz,
        float radius, float depth, List<BlockPos> cut, List<BlockState> old)
    {
        int ri = (int) Math.ceil(radius);
        float r2 = radius * radius;

        for (int dx = -ri; dx <= ri; dx++)
        {
            for (int dz = -ri; dz <= ri; dz++)
            {
                float d2 = dx * dx + dz * dz;

                if (d2 > r2)
                {
                    continue;
                }

                int wx = ox + dx;
                int wz = oz + dz;
                float dn = radius > 0F ? (float) Math.sqrt(d2) / radius : 0F;
                int col = Math.round(depth * (1F - dn * dn));

                if (col <= 0)
                {
                    continue;
                }

                int surf = world.getTopY(Heightmap.Type.MOTION_BLOCKING, wx, wz) - 1;

                for (int y = surf; y > surf - col; y--)
                {
                    BlockPos pos = new BlockPos(wx, y, wz);
                    BlockState state = world.getBlockState(pos);

                    if (state.isAir())
                    {
                        continue;
                    }

                    int tint = mc.getBlockColors().getColor(state, world, pos, 0);
                    int light = VfxWorldCapture.captureLight(world, pos);

                    form.blocks.addBlock(wx - ox, y - oy, wz - oz, state, tint, light);
                    cut.add(pos);
                    old.add(state);
                }
            }
        }
    }


    public static void captureDome(Film film)
    {
        if (film == null || !StructureSelection.isReady())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        World world = mc.world;
        MinecraftServer server = mc.getServer();

        if (world == null || server == null)
        {
            return;
        }

        ServerWorld serverWorld = server.getWorld(world.getRegistryKey());

        if (serverWorld == null)
        {
            return;
        }

        BlockPos min = StructureSelection.getMin();
        BlockPos max = StructureSelection.getMax();
        int ox = (int) Math.floor((min.getX() + max.getX() + 1) * 0.5F);
        int oz = (int) Math.floor((min.getZ() + max.getZ() + 1) * 0.5F);

        DomeForm form = new DomeForm();

        form.destruction.set(true);
        form.maxRadius.set(DOME_EXTENT_DEFAULT);

        Replay replay = film.replays.addReplay();

        replay.category.set("");
        replay.form.set(form);
        replay.keyframes.x.insert(0F, (double) ox);
        replay.keyframes.z.insert(0F, (double) oz);

        razeDomeCircle(mc, world, serverWorld, server, form, ox, oz, replay, false);

        lastDomeForm = form;
        lastDomeReplay = replay;
        lastDomeOx = ox;
        lastDomeOz = oz;

        StructureSelection.clear();
    }


    public static void noteDomeForm(DomeForm form, double ox, double oy, double oz)
    {
        renderedDomeForm = form;
        lastDomeOrigin = new double[] {ox, oy, oz};
    }


    private static void razeDomeCircle(MinecraftClient mc, World world, ServerWorld serverWorld,
        MinecraftServer server, DomeForm form, int ox, int oz, Replay replay, boolean append)
    {
        float radius = Math.max(1F, form.maxRadius.get());
        int ri = (int) Math.ceil(radius);
        float r2 = radius * radius;
        int centerSurf = world.getTopY(Heightmap.Type.MOTION_BLOCKING, ox, oz) - 1;
        int floorY = centerSurf - 1;
        int oy = centerSurf;
        final int maxRaze = 48;
        final int maxBlocks = 220_000;

        form.blocks.clearBlocks();

        List<BlockPos> cut = new ArrayList<>();
        List<BlockState> old = new ArrayList<>();
        boolean capped = false;

        for (int dx = -ri; dx <= ri && !capped; dx++)
        {
            for (int dz = -ri; dz <= ri; dz++)
            {
                if (dx * dx + dz * dz > r2)
                {
                    continue;
                }

                int wx = ox + dx;
                int wz = oz + dz;
                int surf = world.getTopY(Heightmap.Type.MOTION_BLOCKING, wx, wz) - 1;
                int top = Math.min(surf, floorY + maxRaze);

                for (int y = top; y > floorY; y--)
                {
                    BlockPos pos = new BlockPos(wx, y, wz);
                    BlockState state = world.getBlockState(pos);

                    if (state.isAir())
                    {
                        continue;
                    }

                    int tint = mc.getBlockColors().getColor(state, world, pos, 0);
                    int light = VfxWorldCapture.captureLight(world, pos);

                    form.blocks.addBlock(wx - ox, y - oy, wz - oz, state, tint, light);
                    cut.add(pos);
                    old.add(state);
                }

                if (cut.size() >= maxBlocks)
                {
                    capped = true;
                    LoggerFactory.getLogger("bbs").warn("[dome-capture] block cap hit ({}) at radius {} — reduce Max radius to level more", maxBlocks, radius);

                    break;
                }
            }
        }

        if (replay != null)
        {
            replay.keyframes.y.insert(0F, (double) oy);
        }

        cutClientAndServer(world, serverWorld, server, cut, old, append);
    }


    public static void recutDome(DomeForm edited)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        World world = mc.world;
        MinecraftServer server = mc.getServer();

        if (world == null || server == null)
        {
            return;
        }

        ServerWorld serverWorld = server.getWorld(world.getRegistryKey());

        if (serverWorld == null)
        {
            return;
        }

        DomeForm target = edited != null ? edited : renderedDomeForm;
        double[] origin = lastDomeOrigin;
        int ox;
        int oy;
        int oz;

        if (lastDomeReplay != null)
        {
            ox = lastDomeOx;
            oz = lastDomeOz;
            oy = origin != null ? (int) Math.round(origin[1]) : Integer.MIN_VALUE;
        }
        else if (origin != null)
        {
            ox = (int) Math.round(origin[0]);
            oy = (int) Math.round(origin[1]);
            oz = (int) Math.round(origin[2]);
        }
        else
        {
            System.err.println("[bbsvfx] dome re-cut: actor origin unknown yet — let the actor render once");

            return;
        }

        if (target == null)
        {
            return;
        }

        if (lastDomeReplay != null && lastDomeReplay.form.get() instanceof DomeForm rf && rf != target)
        {
            rf.maxRadius.set(target.maxRadius.get());
        }

        if (oy != Integer.MIN_VALUE && !target.blocks.getList().isEmpty())
        {
            restoreStoredBlocks(world, serverWorld, server, target.blocks.getAllTyped(), ox, oy, oz);
            lastCutPos = null;
            lastCutState = null;
        }

        razeDomeCircle(mc, world, serverWorld, server, target, ox, oz, lastDomeReplay, false);
        lastDomeForm = target;
        lastDomeOx = ox;
        lastDomeOz = oz;
    }


    private static void restoreStoredBlocks(World world, ServerWorld serverWorld, MinecraftServer server,
        List<DestructionBlock> stored, int ox, int oy, int oz)
    {
        List<BlockPos> rp = new ArrayList<>(stored.size());
        List<BlockState> rs = new ArrayList<>(stored.size());

        for (DestructionBlock sb : stored)
        {
            rp.add(new BlockPos(ox + sb.x.get(), oy + sb.y.get(), oz + sb.z.get()));
            rs.add(sb.blockState());
        }

        for (int i = 0; i < rp.size(); i++)
        {
            world.setBlockState(rp.get(i), rs.get(i), 2);
        }

        server.execute(() -> withDamageControlSuspended(() ->
        {
            for (int i = 0; i < rp.size(); i++)
            {
                serverWorld.setBlockState(rp.get(i), rs.get(i), 2);
            }
        }));
    }


    public static void rescanFoliage(ExplosionForm uiForm)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        World world = mc.world;
        MinecraftServer server = mc.getServer();

        if (world == null || server == null)
        {
            return;
        }

        double[] origin;

        synchronized (ORIGINS)
        {
            origin = ORIGINS.get(uiForm);
        }

        final ExplosionForm scanTarget = origin != null || lastForm == null ? uiForm : lastForm;

        if (origin == null)
        {
            origin = lastOrigin;
        }

        if (origin == null)
        {
            System.err.println("[bbsvfx] foliage rescan: actor origin unknown yet — let the actor render once");

            return;
        }

        ServerWorld serverWorld = server.getWorld(world.getRegistryKey());

        if (serverWorld == null)
        {
            return;
        }

        if (!RESCAN_RUNNING.compareAndSet(false, true))
        {
            System.err.println("[bbsvfx] foliage rescan is already running — ignored");

            return;
        }

        final ExplosionForm mirrorForm = scanTarget != uiForm ? uiForm : null;
        final float radius = Math.min(320F, uiForm.bendScanRadius.get());

        scanTarget.bendScanRadius.set(radius);
        scanTarget.bendRadius.set(radius);

        int originX = (int) Math.round(origin[0]);
        int originY = (int) Math.round(origin[1]);
        int originZ = (int) Math.round(origin[2]);
        List<DestructionBlock> foliage = new ArrayList<>(scanTarget.foliage.getAllTyped());

        scanTarget.foliage.clearBlocks();
        restoreFoliageToServer(server, serverWorld, foliage, originX, originY, originZ);
        rescanAttempt(mc, world, server, serverWorld, scanTarget, mirrorForm, foliage,
            originX, originY, originZ, radius, 1);
    }


    private static void restoreFoliageToServer(MinecraftServer server, ServerWorld serverWorld,
        List<DestructionBlock> foliage, int originX, int originY, int originZ)
    {
        server.execute(() -> withDamageControlSuspended(() ->
        {
            for (DestructionBlock block : foliage)
            {
                BlockState place = block.blockState();

                if (place.contains(LeavesBlock.PERSISTENT))
                {
                    place = place.with(LeavesBlock.PERSISTENT, true);
                }

                serverWorld.setBlockState(new BlockPos(originX + block.x.get(), originY + block.y.get(),
                    originZ + block.z.get()), place, 2);
            }
        }));
    }


    private static void verifyCut(MinecraftClient mc, World world, MinecraftServer server,
        ServerWorld serverWorld, ExplosionForm scanTarget, int originX, int originY, int originZ)
    {
        verifyCutRound(mc, world, server, serverWorld, scanTarget, originX, originY, originZ, 1);
    }


    private static void verifyCutRound(MinecraftClient mc, World world, MinecraftServer server,
        ServerWorld serverWorld, ExplosionForm scanTarget, int originX, int originY, int originZ, int round)
    {
        Thread delay = new Thread(() ->
        {
            try
            {
                Thread.sleep(3000L);
            }
            catch (InterruptedException ignored)
            {}

            mc.execute(() ->
            {
                List<BlockPos> recut = new ArrayList<>();

                for (DestructionBlock block : scanTarget.foliage.getAllTyped())
                {
                    BlockPos pos = new BlockPos(originX + block.x.get(), originY + block.y.get(),
                        originZ + block.z.get());
                    BlockState state = world.getBlockState(pos);

                    if (!state.isAir() && state.getBlock() == block.blockState().getBlock())
                    {
                        recut.add(pos);
                    }
                }

                if (!recut.isEmpty())
                {
                    server.execute(() -> withDamageControlSuspended(() ->
                    {
                        BlockState air = Blocks.AIR.getDefaultState();

                        for (BlockPos pos : recut)
                        {
                            serverWorld.setBlockState(pos, air, 2);
                        }
                    }));
                }

                System.out.println("[bbsvfx] foliage cut verifier round " + round + ": " + recut.size()
                    + " captured blocks still standing" + (recut.isEmpty() ? " — clean" : " — re-cut"));

                if (!recut.isEmpty() && round < 4)
                {
                    verifyCutRound(mc, world, server, serverWorld, scanTarget,
                        originX, originY, originZ, round + 1);
                }
            });
        }, "bbsvfx-foliage-verify-" + round);

        delay.setDaemon(true);
        delay.start();
    }


    private static void rescanAttempt(MinecraftClient mc, World world, MinecraftServer server,
        ServerWorld serverWorld, ExplosionForm scanTarget, ExplosionForm mirrorForm,
        List<DestructionBlock> foliage, int originX, int originY, int originZ, float radius, int attempt)
    {
        Thread delay = new Thread(() ->
        {
            try
            {
                Thread.sleep(attempt == 1 ? 400L : 600L);
            }
            catch (InterruptedException ignored)
            {}

            mc.execute(() -> runRescanOnClient(mc, world, server, serverWorld, scanTarget, mirrorForm,
                foliage, originX, originY, originZ, radius, attempt));
        }, "bbsvfx-foliage-rescan-" + attempt);

        delay.setDaemon(true);
        delay.start();
    }


    private static void runRescanOnClient(MinecraftClient mc, World world, MinecraftServer server,
        ServerWorld serverWorld, ExplosionForm scanTarget, ExplosionForm mirrorForm,
        List<DestructionBlock> foliage, int originX, int originY, int originZ, float radius, int attempt)
    {
        if (!foliage.isEmpty() && attempt < 15 && !isRestoreVisible(world, foliage, originX, originY, originZ, attempt))
        {
            rescanAttempt(mc, world, server, serverWorld, scanTarget, mirrorForm, foliage,
                originX, originY, originZ, radius, attempt + 1);

            return;
        }

        List<BlockPos> cut = new ArrayList<>();
        List<BlockState> old = new ArrayList<>();
        float ex = originX + scanTarget.pointX.get();
        float ey = originY + scanTarget.pointY.get();
        float ez = originZ + scanTarget.pointZ.get();

        scanFoliageInto(world, mc, scanTarget, originX, originY, originZ, ex, ey, ez,
            0F, 0F, 0F, 0F, radius, cut, old);

        int found = scanTarget.foliage.getList().size();

        if (found < foliage.size() * 7 / 10 && attempt < 4)
        {
            scanTarget.foliage.clearBlocks();
            System.out.println("[bbsvfx] foliage rescan attempt " + attempt + " found " + found
                + " of ~" + foliage.size() + " — restore still syncing, retrying");
            rescanAttempt(mc, world, server, serverWorld, scanTarget, mirrorForm, foliage,
                originX, originY, originZ, radius, attempt + 1);

            return;
        }

        if (scanTarget.foliage.getList().isEmpty() && !foliage.isEmpty())
        {
            for (DestructionBlock block : foliage)
            {
                scanTarget.foliage.addBlock(block.x.get(), block.y.get(), block.z.get(),
                    block.blockState(), block.tint.get(), block.light.get());
                cut.add(new BlockPos(originX + block.x.get(), originY + block.y.get(), originZ + block.z.get()));
                old.add(block.blockState());
            }

            System.err.println("[bbsvfx] foliage rescan found nothing — kept the previous capture");
        }

        server.execute(() -> withDamageControlSuspended(() ->
        {
            for (int i = 0; i < cut.size(); i++)
            {
                serverWorld.setBlockState(cut.get(i), VfxWorldCapture.fillFor(old.get(i)), 2);
            }
        }));

        if (lastCutPos != null && lastWorld == world.getRegistryKey())
        {
            lastCutPos.addAll(cut);
            lastCutState.addAll(old);
        }

        if (mirrorForm != null)
        {
            mirrorFoliage(scanTarget, mirrorForm);
        }

        System.out.println("[bbsvfx] foliage rescan: " + scanTarget.foliage.getList().size()
            + " blocks at r=" + Math.round(scanTarget.bendRadius.get()));

        verifyCut(mc, world, server, serverWorld, scanTarget, originX, originY, originZ);
        RESCAN_RUNNING.set(false);
    }


    private static boolean isRestoreVisible(World world, List<DestructionBlock> foliage,
        int originX, int originY, int originZ, int attempt)
    {
        int sample = 0;
        int present = 0;
        int step = Math.max(1, foliage.size() / 200);

        for (int i = 0; i < foliage.size(); i += step)
        {
            DestructionBlock block = foliage.get(i);
            BlockPos pos = new BlockPos(originX + block.x.get(), originY + block.y.get(),
                originZ + block.z.get());

            sample++;

            if (world.getBlockState(pos).getBlock() == block.blockState().getBlock())
            {
                present++;
            }
        }

        if (present < sample * 98 / 100)
        {
            System.out.println("[bbsvfx] foliage rescan attempt " + attempt + ": restore "
                + present + "/" + sample + " sampled — waiting for sync");

            return false;
        }

        return true;
    }


    private static void mirrorFoliage(ExplosionForm source, ExplosionForm target)
    {
        target.foliage.clearBlocks();

        for (DestructionBlock block : source.foliage.getAllTyped())
        {
            target.foliage.addBlock(block.x.get(), block.y.get(), block.z.get(),
                block.blockState(), block.tint.get(), block.light.get());
        }

        target.bendScanRadius.set(source.bendScanRadius.get());
        target.bendRadius.set(source.bendRadius.get());
    }


    public static void onDamageRestored()
    {
        ExplosionForm form = lastForm;
        double[] origin = lastOrigin;
        MinecraftClient mc = MinecraftClient.getInstance();

        if (form == null || origin == null || mc.world == null || mc.getServer() == null
            || form.foliage.getList().isEmpty())
        {
            return;
        }

        ServerWorld serverWorld = mc.getServer().getWorld(mc.world.getRegistryKey());

        if (serverWorld == null)
        {
            return;
        }

        verifyCut(mc, mc.world, mc.getServer(), serverWorld, form,
            (int) Math.round(origin[0]), (int) Math.round(origin[1]), (int) Math.round(origin[2]));
    }


    public static BlockState fillFor(BlockState cut)
    {
        return VfxWorldCapture.fillFor(cut);
    }


    public static boolean isFoliage(BlockState state)
    {
        return VfxWorldCapture.isFoliage(state);
    }


    public static void withDamageControlSuspended(Runnable edit)
    {
        Collection<DamageControl> controls = new ArrayList<>(BBSMod.getActions().getDamageControls());
        boolean[] previous = new boolean[controls.size()];
        int i = 0;

        for (DamageControl control : controls)
        {
            previous[i++] = control.enable;
            control.enable = false;
        }

        try
        {
            edit.run();
        }
        finally
        {
            i = 0;

            for (DamageControl control : controls)
            {
                control.enable = previous[i++];
            }
        }
    }


    private static void addActorReplay(Film film, mchorse.bbs_mod.forms.forms.Form form, double x, double y, double z)
    {
        Replay replay = film.replays.addReplay();

        replay.category.set("");
        replay.form.set(form);
        replay.keyframes.x.insert(0F, x);
        replay.keyframes.y.insert(0F, y);
        replay.keyframes.z.insert(0F, z);
    }


    private static void cutOnServer(MinecraftClient mc, World world, List<BlockPos> cut, List<BlockState> old, boolean append)
    {
        MinecraftServer server = mc.getServer();

        if (server != null)
        {
            ServerWorld serverWorld = server.getWorld(world.getRegistryKey());

            if (serverWorld != null)
            {
                server.execute(() -> withDamageControlSuspended(() ->
                {
                    for (int i = 0; i < cut.size(); i++)
                    {
                        serverWorld.setBlockState(cut.get(i), VfxWorldCapture.fillFor(old.get(i)), 2);
                    }
                }));

                recordUndo(world, cut, old, append);
            }
        }
    }


    private static void cutClientAndServer(MinecraftClient mc, World world, List<BlockPos> cut, List<BlockState> old, boolean append)
    {
        MinecraftServer server = mc.getServer();

        if (server == null)
        {
            return;
        }

        ServerWorld serverWorld = server.getWorld(world.getRegistryKey());

        if (serverWorld == null)
        {
            return;
        }

        cutClientAndServer(world, serverWorld, server, cut, old, append);
    }


    private static void cutClientAndServer(World world, ServerWorld serverWorld, MinecraftServer server,
        List<BlockPos> cut, List<BlockState> old, boolean append)
    {
        for (int i = 0; i < cut.size(); i++)
        {
            world.setBlockState(cut.get(i), VfxWorldCapture.fillFor(old.get(i)), 2);
        }

        server.execute(() -> withDamageControlSuspended(() ->
        {
            for (int i = 0; i < cut.size(); i++)
            {
                serverWorld.setBlockState(cut.get(i), VfxWorldCapture.fillFor(old.get(i)), 2);
            }
        }));

        recordUndo(world, cut, old, append);
    }


    private static void recordUndo(World world, List<BlockPos> cut, List<BlockState> old, boolean append)
    {
        if (append && lastCutPos != null && lastWorld == world.getRegistryKey())
        {
            lastCutPos.addAll(cut);
            lastCutState.addAll(old);
        }
        else
        {
            lastCutPos = cut;
            lastCutState = old;
            lastWorld = world.getRegistryKey();
        }
    }


    public static void undo()
    {
        if (lastCutPos == null || lastWorld == null)
        {
            return;
        }

        MinecraftServer server = MinecraftClient.getInstance().getServer();

        if (server == null)
        {
            return;
        }

        ServerWorld serverWorld = server.getWorld(lastWorld);

        if (serverWorld == null)
        {
            return;
        }

        List<BlockPos> positions = lastCutPos;
        List<BlockState> states = lastCutState;

        server.execute(() -> withDamageControlSuspended(() ->
        {
            for (int i = 0; i < positions.size(); i++)
            {
                serverWorld.setBlockState(positions.get(i), states.get(i), 2);
            }
        }));

        lastCutPos = null;
        lastCutState = null;
        lastWorld = null;
    }
}
