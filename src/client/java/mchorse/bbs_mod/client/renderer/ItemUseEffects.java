package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.animation.ItemUsePose;
import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterItemUse;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.mixin.client.AbstractSoundInstanceAccessor;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Vanilla's eating and drinking effects for actors playing back a film: the
 * crumbs flying out of the mouth, the chewing and gulping, the burp at the end.
 *
 * <p>Live players get all of this from vanilla itself - it runs while the item
 * use ticks. A film's actor never ticks one: the use is a clip, so the schedule
 * ({@code LivingEntity.tickItemStackUsage} and its consumption effects, taken
 * off the 1.20.4 bytecode) is replayed from the clip's own phase instead. The
 * long window an author may give a clip is respected: crumbs keep flying for as
 * long as the eating lasts.</p>
 */
public class ItemUseEffects
{
    /** The last film tick each hand emitted on, per actor. */
    private static final Map<IEntity, int[]> LAST = new WeakHashMap<>();

    public static void tick(Character replay, IEntity entity, int tick)
    {
        emit(replay, entity, tick, true);
        emit(replay, entity, tick, false);
    }

    public static void clear()
    {
        LAST.clear();
    }


    /**
     * Returns whether vanilla consumption effects (chew/drink sound + crumbs) are due at
     * {@code elapsed} ticks given the item's vanilla {@code maxUseTime} (after 21.875% of
     * {@code maxUseTime}, every 4th remaining tick).
     */
    public static boolean shouldEmitConsumptionStep(int elapsed, int maxUseTime)
    {
        int max = Math.max(1, maxUseTime);
        int clampedElapsed = Math.max(0, elapsed);
        int left = max - clampedElapsed;
        boolean due = clampedElapsed > (int) (max * 0.21875F);

        return due && Math.floorMod(left, 4) == 0;
    }


    /**
     * Returns whether an eating use that was active on the previous tick ({@code beforeElapsed})
     * reached its full vanilla {@code maxUseTime} and just finished on the current tick.
     */
    public static boolean shouldEmitEatFinish(UseAction beforeAction, float beforeElapsed, int maxUseTime, boolean currentUseContinuing)
    {
        if (beforeAction != UseAction.EAT || currentUseContinuing)
        {
            return false;
        }

        int max = Math.max(1, maxUseTime);

        return Math.round(beforeElapsed) + 1 >= max;
    }

    private static void emit(Character replay, IEntity entity, int tick, boolean mainHand)
    {
        int[] last = LAST.computeIfAbsent(entity, (e) -> new int[] {Integer.MIN_VALUE, Integer.MIN_VALUE});
        int index = mainHand ? 0 : 1;
        int previous = last[index];

        last[index] = tick;

        /* Effects ride a running film only: a paused timeline would spit crumbs
         * forever and a scrubbed one would spit a whole meal at once. */
        if (tick != previous + 1)
        {
            return;
        }

        LivingEntity user = ItemUsePose.livingOf(entity);
        ItemUsePose.Use before = CharacterItemUse.compute(replay, tick - 1, mainHand, user);
        ItemUsePose.Use use = CharacterItemUse.compute(replay, tick, mainHand, user);
        boolean continuing = use != null && Math.round(use.elapsed()) > 0;

        if (before != null)
        {
            int beforeMax = Math.round(CharacterItemUse.naturalWindow(before.action(), before.stack(), user));

            if (shouldEmitEatFinish(before.action(), before.elapsed(), beforeMax, continuing))
            {
                spawn(entity, before.stack(), UseAction.EAT, 16);
                burp(entity, before.stack());
            }
        }

        if (use == null || (use.action() != UseAction.EAT && use.action() != UseAction.DRINK))
        {
            return;
        }

        /* shouldSpawnConsumptionEffects: 1.21.1 dropped the snack exception the
         * older versions had - the crumbs start once 21.875% of the item's
         * vanilla maxUseTime is behind, and then fly every 4th tick left. */
        int max = Math.round(CharacterItemUse.naturalWindow(use.action(), use.stack(), user));
        int elapsed = Math.round(use.elapsed());

        if (shouldEmitConsumptionStep(elapsed, max))
        {
            spawn(entity, use.stack(), use.action(), 5);
        }
    }

    /** {@code LivingEntity.spawnConsumptionEffects} plus its {@code spawnItemParticles}. */
    private static void spawn(IEntity entity, ItemStack stack, UseAction action, int count)
    {
        World world = entity.getWorld();

        if (world == null || stack.isEmpty())
        {
            return;
        }

        Random random = world.random;
        double x = entity.getX();
        double y = entity.getY() + entity.getEyeHeight();
        double z = entity.getZ();

        if (action == UseAction.DRINK)
        {
            playSound(entity, true, stack.getDrinkSound(), 0.5F, random.nextFloat() * 0.1F + 0.9F);

            return;
        }

        float pitch = -entity.getPitch() * 0.017453292F;
        float yaw = -entity.getYaw() * 0.017453292F;

        for (int i = 0; i < count; i++)
        {
            Vec3d velocity = new Vec3d((random.nextFloat() - 0.5D) * 0.1D, Math.random() * 0.1D + 0.1D, 0D)
                .rotateX(pitch)
                .rotateY(yaw);
            Vec3d position = new Vec3d((random.nextFloat() - 0.5D) * 0.3D, -random.nextFloat() * 0.6D - 0.3D, 0.6D)
                .rotateX(pitch)
                .rotateY(yaw)
                .add(x, y, z);

            world.addParticle(new ItemStackParticleEffect(ParticleTypes.ITEM, stack), position.x, position.y, position.z, velocity.x, velocity.y + 0.05D, velocity.z);
        }

        playSound(entity, true, stack.getEatSound(),
            0.5F + 0.5F * random.nextInt(2),
            (random.nextFloat() - random.nextFloat()) * 0.2F + 1F);
    }

    /**
     * Returns whether a spatial sound at {@code (targetX, targetY, targetZ)} should play
     * listener-centered because the camera is at or on the speaking subject.
     */
    public static boolean shouldCenterForListener(boolean subjectMatch, double camX, double camY, double camZ, double targetX, double targetY, double targetZ)
    {
        if (subjectMatch)
        {
            return true;
        }

        return Math.hypot(camX - targetX, camZ - targetZ) < 0.85D && Math.abs(camY - targetY) < 1.85D;
    }

    /**
     * Rewrites close-range {@link SoundCategory#PLAYERS} sounds emitted while moving during an
     * active film playback into listener-centered non-directional instances so single-tick server
     * lag never snaps stereo panning hard left/right.
     */
    public static SoundInstance rewriteSoundIfCentered(SoundInstance sound)
    {
        if (sound == null || sound.isRelative() || sound.getCategory() != SoundCategory.PLAYERS || sound.getAttenuationType() != SoundInstance.AttenuationType.LINEAR)
        {
            return sound;
        }

        if (!isAnyFilmPlaying())
        {
            return sound;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.gameRenderer == null || mc.gameRenderer.getCamera() == null)
        {
            return sound;
        }

        Vec3d cam = mc.gameRenderer.getCamera().getPos();
        boolean nearCamera = shouldCenterForListener(false, cam.x, cam.y, cam.z, sound.getX(), sound.getY(), sound.getZ());
        boolean nearPlayer = mc.player != null && mc.options.getPerspective().isFirstPerson()
            && shouldCenterForListener(false, mc.player.getX(), mc.player.getEyeY(), mc.player.getZ(), sound.getX(), sound.getY(), sound.getZ());

        if (!nearCamera && !nearPlayer)
        {
            return sound;
        }

        float volume = sound instanceof AbstractSoundInstanceAccessor accessor ? accessor.bbs$getVolume() : (sound.getSound() != null ? sound.getVolume() : 1F);
        float pitch = sound instanceof AbstractSoundInstanceAccessor accessor ? accessor.bbs$getPitch() : (sound.getSound() != null ? sound.getPitch() : 1F);

        return createCenteredSound(sound.getId(), volume, pitch);
    }

    private static boolean isAnyFilmPlaying()
    {
        for (BaseProjectController controller : BBSModClient.getFilms().getControllers())
        {
            if (controller != null && !controller.paused)
            {
                return true;
            }
        }

        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIProjectPanel filmPanel)
        {
            return filmPanel.getRunner().isRunning();
        }

        return false;
    }

    private static PositionedSoundInstance createCenteredSound(Identifier soundId, float volume, float pitch)
    {
        return new PositionedSoundInstance(soundId, SoundCategory.PLAYERS, volume, pitch, Random.create(), false, 0, SoundInstance.AttenuationType.NONE, 0D, 0D, 0D, true);
    }

    /**
     * Plays an actor sound listener-centered when in POV/first-person or at close range, or
     * tracked to the moving entity for third-person observers.
     */
    private static void playSound(IEntity entity, boolean atEyeHeight, SoundEvent sound, float volume, float pitch)
    {
        if (sound == null || entity == null || !(entity.getWorld() instanceof ClientWorld))
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.getSoundManager() == null)
        {
            return;
        }

        double y = entity.getY() + (atEyeHeight ? entity.getEyeHeight() : 0D);
        boolean subjectMatch = mc.getCameraEntity() == ItemUsePose.livingOf(entity);
        boolean centered = subjectMatch;

        if (!centered && mc.gameRenderer != null && mc.gameRenderer.getCamera() != null)
        {
            Vec3d cam = mc.gameRenderer.getCamera().getPos();

            centered = shouldCenterForListener(false, cam.x, cam.y, cam.z, entity.getX(), y, entity.getZ());
        }

        if (centered)
        {
            mc.getSoundManager().play(createCenteredSound(sound.getId(), volume, pitch));
        }
        else
        {
            mc.getSoundManager().play(new TrackedEntitySoundInstance(entity, atEyeHeight, sound, volume, pitch));
        }
    }

    /** {@code PlayerEntity.eatFood}'s tail: only actual food burps. */
    private static void burp(IEntity entity, ItemStack stack)
    {
        World world = entity.getWorld();

        if (world == null || stack.get(DataComponentTypes.FOOD) == null)
        {
            return;
        }

        playSound(entity, true, SoundEvents.ENTITY_PLAYER_BURP, 0.5F, world.random.nextFloat() * 0.1F + 0.9F);
    }

    private static class TrackedEntitySoundInstance extends MovingSoundInstance
    {
        private final IEntity entity;
        private final boolean atEyeHeight;

        private TrackedEntitySoundInstance(IEntity entity, boolean atEyeHeight, SoundEvent sound, float volume, float pitch)
        {
            super(sound, SoundCategory.PLAYERS, Random.create());

            this.entity = entity;
            this.atEyeHeight = atEyeHeight;
            this.volume = volume;
            this.pitch = pitch;
            this.syncPosition();
        }

        @Override
        public void tick()
        {
            LivingEntity living = ItemUsePose.livingOf(this.entity);

            if (this.entity == null || this.entity.getWorld() == null || (living != null && living.isRemoved()))
            {
                this.setDone();

                return;
            }

            this.syncPosition();
        }

        private void syncPosition()
        {
            this.x = this.entity.getX();
            this.y = this.entity.getY() + (this.atEyeHeight ? this.entity.getEyeHeight() : 0D);
            this.z = this.entity.getZ();
        }
    }
}
