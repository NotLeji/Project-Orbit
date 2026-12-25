package mchorse.bbs_mod.pov.overlay;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.pov.actions.ParticleEffectPovActionClip;
import mchorse.bbs_mod.pov.camera.PovPlaybackContext;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.hand.HandSampler;
import mchorse.bbs_mod.pov.hand.HandState;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;

/**
 * Emits 3D vanilla particles from {@link ParticleEffectPovActionClip} at most once per tick
 * per replay (yielding to eating/drinking hand particles), and suppresses live player particles
 * within {@value #SUPPRESSION_RADIUS} blocks during POV playback or editor preview.
 */
public class ParticleActionRenderer
{
    public static final double SUPPRESSION_RADIUS = 4.5D;
    public static final double SUPPRESSION_RADIUS_SQ = SUPPRESSION_RADIUS * SUPPRESSION_RADIUS;

    private static final Map<String, Integer> LAST_EMITTED_TICK = new HashMap<>();
    private static boolean emittingPovParticle;


    /**
     * Pure spatial gate checking whether a live particle at {@code (px, py, pz)} lies within
     * {@value #SUPPRESSION_RADIUS} blocks of {@code (camX, camY, camZ)}.
     */
    public static boolean isWithinSuppressionRadius(double px, double py, double pz, double camX, double camY, double camZ)
    {
        double dx = px - camX;
        double dy = py - camY;
        double dz = pz - camZ;

        return dx * dx + dy * dy + dz * dz <= SUPPRESSION_RADIUS_SQ;
    }


    /**
     * Returns whether live vanilla particles spawned at {@code (x, y, z)} should be suppressed
     * by active POV playback or editor preview.
     */
    public static boolean shouldSuppressLiveParticle(double x, double y, double z)
    {
        if (emittingPovParticle || BBSModClient.getFilms().getRecorder() != null)
        {
            return false;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.gameRenderer == null || mc.gameRenderer.getCamera() == null)
        {
            return false;
        }

        boolean povActive = PovPlaybackContext.getActive() != null || isEditorPovActive();

        if (!povActive)
        {
            return false;
        }

        Vec3d camPos = mc.gameRenderer.getCamera().getPos();

        return isWithinSuppressionRadius(x, y, z, camPos.x, camPos.y, camPos.z);
    }


    private static boolean isEditorPovActive()
    {
        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIProjectPanel filmPanel)
        {
            Project film = filmPanel.getData();

            if (film == null || !filmPanel.isVisible())
            {
                return false;
            }

            int mode = filmPanel.getController().getRenderPovMode();

            if (mode == UIProjectController.CAMERA_MODE_POV)
            {
                return true;
            }

            if (mode == UIProjectController.CAMERA_MODE_CAMERA)
            {
                float cursor = PovPlaybackContext.getRunnerCursor(filmPanel.getRunner(), 0F);

                return PovCameraClips.getActivePovClip(film.camera, (int) Math.floor(cursor)) != null;
            }
        }

        return false;
    }


    /**
     * Ticks particle emission once per replay tick, giving hand eating/drinking particles priority.
     */
    public static void tickReplayParticles(MinecraftClient mc, Character replay, int tick, boolean enabled)
    {
        if (!enabled || mc == null || mc.world == null || replay == null)
        {
            return;
        }

        int wrappedTick = replay.getTick(tick);
        Integer last = LAST_EMITTED_TICK.get(replay.getId());

        if (last != null && last == wrappedTick)
        {
            return;
        }

        LAST_EMITTED_TICK.put(replay.getId(), wrappedTick);

        HandState handState = HandSampler.sample(replay, wrappedTick);

        if (handState.showUseParticles && handState.useTime > 0 && !handState.activeItem.isEmpty())
        {
            return;
        }

        for (Clip clip : replay.povActions.getClips(wrappedTick))
        {
            if (!clip.enabled.get() || !(clip instanceof ParticleEffectPovActionClip emitter))
            {
                continue;
            }

            int rel = wrappedTick - emitter.tick.get();

            if (!emitter.isActiveAt(rel))
            {
                continue;
            }

            int freq = emitter.resolveFrequency(rel);

            if (rel % freq != 0)
            {
                continue;
            }

            emitBurst(mc, replay, emitter, wrappedTick, rel);

            break;
        }
    }


    private static void emitBurst(MinecraftClient mc, Character replay, ParticleEffectPovActionClip emitter, int tick, int rel)
    {
        ParticleEffect effect = resolveParticleEffect(emitter, rel);

        if (effect == null)
        {
            return;
        }

        double ox = emitter.resolveFloat(emitter.offsetX, rel, 0F);
        double oy = emitter.resolveFloat(emitter.offsetY, rel, 0F);
        double oz = emitter.resolveFloat(emitter.offsetZ, rel, 0F);
        double vx = emitter.resolveFloat(emitter.velocityX, rel, 0F);
        double vy = emitter.resolveFloat(emitter.velocityY, rel, 0F);
        double vz = emitter.resolveFloat(emitter.velocityZ, rel, 0F);
        float spread = emitter.resolveFloat(emitter.spread, rel, 0F);
        int count = emitter.resolveCount(rel);

        double baseX;
        double baseY;
        double baseZ;

        if (emitter.cameraRelative.get() && mc.gameRenderer != null && mc.gameRenderer.getCamera() != null)
        {
            Camera camera = mc.gameRenderer.getCamera();
            Vec3d camPos = camera.getPos();

            baseX = camPos.x + ox;
            baseY = camPos.y + oy;
            baseZ = camPos.z + oz;
        }
        else
        {
            baseX = replay.keyframes.x.interpolate(tick) + ox;
            baseY = replay.keyframes.y.interpolate(tick) + 1.5D + oy;
            baseZ = replay.keyframes.z.interpolate(tick) + oz;
        }

        emittingPovParticle = true;

        try
        {
            for (int i = 0; i < count; i++)
            {
                double jx = spread > 0F ? (mc.world.random.nextDouble() - 0.5D) * 2D * spread : 0D;
                double jy = spread > 0F ? (mc.world.random.nextDouble() - 0.5D) * 2D * spread : 0D;
                double jz = spread > 0F ? (mc.world.random.nextDouble() - 0.5D) * 2D * spread : 0D;

                mc.world.addParticle(effect, true, baseX + jx, baseY + jy, baseZ + jz, vx, vy, vz);
            }
        }
        finally
        {
            emittingPovParticle = false;
        }
    }


    private static ParticleEffect resolveParticleEffect(ParticleEffectPovActionClip emitter, int rel)
    {
        String typeId = emitter.particleType.get();
        Identifier id = typeId == null ? null : Identifier.tryParse(typeId);
        ParticleType<?> type = id == null ? null : Registries.PARTICLE_TYPE.get(id);

        if (type == ParticleTypes.ITEM)
        {
            ItemStack stack = emitter.resolveItemStack(rel);

            return stack.isEmpty() ? null : new ItemStackParticleEffect(ParticleTypes.ITEM, stack);
        }

        if (type == ParticleTypes.BLOCK)
        {
            ItemStack stack = emitter.resolveItemStack(rel);

            if (stack.getItem() instanceof BlockItem blockItem)
            {
                return new BlockStateParticleEffect(ParticleTypes.BLOCK, blockItem.getBlock().getDefaultState());
            }

            return null;
        }

        if (type instanceof SimpleParticleType simple)
        {
            return simple;
        }

        return ParticleTypes.CRIT;
    }


    public static void clear()
    {
        LAST_EMITTED_TICK.clear();
    }
}
