package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.replays.LookTrack;
import mchorse.bbs_mod.film.replays.LookAtTarget;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.film.replays.overlays.UIBakingProgressOverlayPanel;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ForkJoinPool;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Helper utilities for baking non-destructive look-at keyframes and resetting look channels.
 */
public class LookAtHelper
{
    public static class BakedChannel
    {
        public final KeyframeChannel<Double> channel;
        public final float tick;
        public final double angle;

        public BakedChannel(KeyframeChannel<Double> channel, float tick, double angle)
        {
            this.channel = channel;
            this.tick = tick;
            this.angle = angle;
        }

        public void apply()
        {
            this.channel.insertInheriting(this.tick, this.angle);
        }
    }


    public static class BakedReplay
    {
        public final List<BakedChannel> channels = new ArrayList<>();

        public void apply()
        {
            for (BakedChannel channel : this.channels)
            {
                channel.apply();
            }
        }
    }

    private static final String[] ROTATION_CHANNELS = {
        "yaw", "pitch", "headYaw", "bodyYaw",
        LookTrack.TRACK_LOOK_YAW, LookTrack.TRACK_LOOK_PITCH,
        LookTrack.LEGACY_LOOK_YAW, LookTrack.LEGACY_LOOK_PITCH,
        "look_yaw", "look_pitch"
    };


    private static boolean wantsYaw(List<String> channels)
    {
        if (channels == null)
        {
            return false;
        }

        for (String ch : channels)
        {
            if ("yaw".equals(ch) || "headYaw".equals(ch) || "bodyYaw".equals(ch)
                || LookTrack.TRACK_LOOK_YAW.equals(ch) || LookTrack.LEGACY_LOOK_YAW.equals(ch) || "look_yaw".equals(ch))
            {
                return true;
            }
        }

        return false;
    }


    private static boolean wantsPitch(List<String> channels)
    {
        if (channels == null)
        {
            return false;
        }

        for (String ch : channels)
        {
            if ("pitch".equals(ch) || LookTrack.TRACK_LOOK_PITCH.equals(ch) || LookTrack.LEGACY_LOOK_PITCH.equals(ch) || "look_pitch".equals(ch))
            {
                return true;
            }
        }

        return false;
    }


    public static BakedReplay computeForReplay(
        Replay replay,
        Replay target,
        float tick,
        boolean allChannels,
        List<String> channels)
    {
        if (replay == null || replay.keyframes == null || replay == target || target == null || target.keyframes == null)
        {
            return null;
        }

        return computeForKeyframes(replay.keyframes, target.keyframes, tick, allChannels, channels);
    }


    public static BakedReplay computeForKeyframes(
        ReplayKeyframes src,
        ReplayKeyframes target,
        float tick,
        boolean allChannels,
        List<String> channels)
    {
        if (src == null || target == null || src == target)
        {
            return null;
        }

        BakedReplay baked = new BakedReplay();

        boolean wantYaw = allChannels || wantsYaw(channels);
        boolean wantPitch = allChannels || wantsPitch(channels);

        if (wantYaw)
        {
            KeyframeChannel<Double> lookYawChannel = LookTrack.getOrCreateLookYaw(src);
            if (lookYawChannel != null)
            {
                double targetYaw = computeAngle(tick, src, target, false);
                double baseYaw = src.yaw.interpolate(tick);
                double deltaYaw = LookTrack.normalizeDelta(targetYaw - baseYaw);
                double unwrapped = unwrap(lookYawChannel, tick, deltaYaw);

                baked.channels.add(new BakedChannel(lookYawChannel, tick, unwrapped));
            }
        }

        if (wantPitch)
        {
            KeyframeChannel<Double> lookPitchChannel = LookTrack.getOrCreateLookPitch(src);
            if (lookPitchChannel != null)
            {
                double targetPitch = computeAngle(tick, src, target, true);
                double basePitch = src.pitch.interpolate(tick);
                double deltaPitch = targetPitch - basePitch;

                baked.channels.add(new BakedChannel(lookPitchChannel, tick, deltaPitch));
            }
        }

        return baked.channels.isEmpty() ? null : baked;
    }


    public static void updateEntitiesAfterBaking(UIFilmPanel filmPanel, List<ReplayBatchProcessor.VisibleReplay> selected)
    {
        if (filmPanel == null || filmPanel.getData() == null || filmPanel.getController() == null)
        {
            return;
        }

        UIFilmController controller = filmPanel.getController();
        Map<String, IEntity> entities = controller.getEntities();

        if (entities == null || entities.isEmpty())
        {
            controller.createEntities();
            return;
        }

        int filmTick = filmPanel.getCursor();

        if (selected != null)
        {
            for (ReplayBatchProcessor.VisibleReplay vr : selected)
            {
                if (vr == null || vr.replay == null || vr.replay.keyframes == null)
                {
                    continue;
                }

                Replay replay = vr.replay;
                IEntity entity = entities.get(replay.getId());

            if (entity != null)
            {
                int ticks = replay.getTick(filmTick);
                replay.keyframes.apply(ticks, entity);
                LookTrack.applyLiveLookAt(replay, filmPanel.getData().replays.getList(), filmTick, entity, null);
                entity.setPrevYaw(entity.getYaw());
                entity.setPrevHeadYaw(entity.getHeadYaw());
                entity.setPrevPitch(entity.getPitch());
                entity.setPrevBodyYaw(entity.getBodyYaw());
            }
            }
        }
    }



    /**
     * Inserts non-destructive keyframeable Look At target entries at the current tick
     * without modifying base rotation channels.
     */
    public static ReplayBatchProcessor.Error keyframeLookAt(List<ReplayBatchProcessor.VisibleReplay> selected, Replay target, float tick, UIFilmPanel filmPanel)
    {
        if (target == null)
        {
            return ReplayBatchProcessor.Error.NEED_TARGET;
        }

        if (selected == null || selected.isEmpty())
        {
            return null;
        }

        if (filmPanel != null && filmPanel.getUndoHandler() != null)
        {
            filmPanel.getUndoHandler().submitUndo(true);
        }

        UIFormUndoHandler.setBatchLock(true);

        try
        {
            String targetId = target.getId();

            for (ReplayBatchProcessor.VisibleReplay vr : selected)
            {
                if (vr == null || vr.replay == null || vr.replay.keyframes == null || vr.replay == target)
                {
                    continue;
                }
                insertLookAtKeyframe(vr.replay.keyframes, vr.replay.getTick(tick), targetId);
            }
        }
        finally
        {
            UIFormUndoHandler.setBatchLock(false);

            if (filmPanel != null && filmPanel.getUndoHandler() != null)
            {
                filmPanel.getUndoHandler().submitUndo(true);
                updateEntitiesAfterBaking(filmPanel, selected);

                if (filmPanel.replayEditor != null)
                {
                    filmPanel.replayEditor.updateChannelsList();
                }

                if (filmPanel.getUndoHandler().getUndoManager() != null)
                {
                    filmPanel.getUndoHandler().getUndoManager().markLastUndoNoMerging();
                }
            }
            else if (filmPanel != null)
            {
                updateEntitiesAfterBaking(filmPanel, selected);

                if (filmPanel.replayEditor != null)
                {
                    filmPanel.replayEditor.updateChannelsList();
                }
            }
        }

        return null;
    }


    public static void insertLookAtKeyframe(ReplayKeyframes keyframes, float tick, String targetId)
    {
        if (keyframes == null)
        {
            return;
        }

        KeyframeChannel<LookAtTarget> lookAtChannel = LookTrack.getOrCreateLookAt(keyframes);

        if (lookAtChannel != null)
        {
            lookAtChannel.insertInheriting(tick, new LookAtTarget(targetId, 1D, true));
        }
    }

    public static ReplayBatchProcessor.Error lookAt(List<ReplayBatchProcessor.VisibleReplay> selected, Replay target, float tick, List<String> channels, UIFilmPanel filmPanel)
    {
        if (target == null)
        {
            return ReplayBatchProcessor.Error.NEED_TARGET;
        }

        if (selected == null || selected.isEmpty())
        {
            return null;
        }
        if (filmPanel != null && filmPanel.getUndoHandler() != null)
        {
            filmPanel.getUndoHandler().submitUndo(true);
        }

        UIFormUndoHandler.setBatchLock(true);
        try
        {
            boolean hasAnyRotation = false;

            if (channels != null)
            {
                for (String ch : channels)
                {
                    for (String rot : ROTATION_CHANNELS)
                    {
                        if (rot.equals(ch))
                        {
                            hasAnyRotation = true;
                            break;
                        }
                    }
                }
            }

            boolean allChannels = !hasAnyRotation;

            for (ReplayBatchProcessor.VisibleReplay replay : selected)
            {
                if (replay == null || replay.replay == null)
                {
                    continue;
                }

                BakedReplay baked = computeForReplay(replay.replay, target, tick, allChannels, channels);

                if (baked != null)
                {
                    baked.apply();
                }
            }
        }
        finally
        {
            UIFormUndoHandler.setBatchLock(false);

            if (filmPanel != null && filmPanel.getUndoHandler() != null)
            {
                filmPanel.getUndoHandler().submitUndo(true);
                updateEntitiesAfterBaking(filmPanel, selected);
                if (filmPanel.replayEditor != null)
                {
                    filmPanel.replayEditor.updateChannelsList();
                }
                if (filmPanel.getUndoHandler().getUndoManager() != null)
                {
                    filmPanel.getUndoHandler().getUndoManager().markLastUndoNoMerging();
                }
            }
            else if (filmPanel != null)
            {
                updateEntitiesAfterBaking(filmPanel, selected);
                if (filmPanel.replayEditor != null)
                {
                    filmPanel.replayEditor.updateChannelsList();
                }
            }
        }

        return null;
    }


    public static void lookAtAsync(
        List<ReplayBatchProcessor.VisibleReplay> selected,
        Replay target,
        float tick,
        List<String> channels,
        UIBakingProgressOverlayPanel progressPanel,
        UIFilmPanel filmPanel)
    {
        if (selected == null || selected.isEmpty() || target == null)
        {
            return;
        }
        boolean hasAnyRotation = false;

        if (channels != null)
        {
            for (String ch : channels)
            {
                for (String rot : ROTATION_CHANNELS)
                {
                    if (rot.equals(ch))
                    {
                        hasAnyRotation = true;
                        break;
                    }
                }
            }
        }

        boolean allChannels = !hasAnyRotation;
        if (filmPanel != null && filmPanel.getUndoHandler() != null)
        {
            filmPanel.getUndoHandler().submitUndo(true);
        }

        UIFormUndoHandler.setBatchLock(true);
        int total = selected.size();
        int percent = BBSSettings.bakingBatchPercent != null ? BBSSettings.bakingBatchPercent.get() : 5;
        percent = Math.max(1, Math.min(100, percent));
        int batchSize = Math.max(1, (int) Math.ceil(total * (percent / 100.0D)));
        long delayMs = Math.max(10L, Math.min(30L, 450L / Math.max(1, (int) Math.ceil((double) total / batchSize))));

        if (progressPanel != null)
        {
            progressPanel.updateProgress(0.05F, "Calculating orientation vectors...");
        }

        try
        {
            ForkJoinPool.commonPool().execute(() ->
            {
                try
                {
                    List<BakedReplay> bakedList = selected.parallelStream()
                        .filter(Objects::nonNull)
                        .map(vr -> vr.replay == null ? null : computeForReplay(vr.replay, target, tick, allChannels, channels))
                        .filter(Objects::nonNull)
                        .collect(Collectors.toList());

                    MinecraftClient mc = MinecraftClient.getInstance();

                    if (mc != null)
                    {
                        mc.execute(() ->
                        {
                            applyNextLookAtBatch(bakedList, selected, 0, batchSize, delayMs, progressPanel, filmPanel);
                        });
                    }
                    else
                    {
                        abortAsyncBatch(progressPanel);
                    }
                }
                catch (Throwable t)
                {
                    abortAsyncBatchFromWorker(progressPanel);
                }
            });
        }
        catch (Throwable t)
        {
            abortAsyncBatch(progressPanel);

            throw t;
        }
    }

    private static void applyNextLookAtBatch(
        List<BakedReplay> baked,
        List<ReplayBatchProcessor.VisibleReplay> selected,
        int index,
        int batchSize,
        long delayMs,
        UIBakingProgressOverlayPanel progressPanel,
        UIFilmPanel filmPanel)
    {
        int total = baked.size();
        int end = Math.min(index + batchSize, total);


        try
        {
            for (int i = index; i < end; i++)
            {
                baked.get(i).apply();
            }

            float bakeFraction = total == 0 ? 1.0F : (float) end / total;
            float p = bakeFraction * 0.80F;
            int pct = Math.round(p * 100.0F);
            String status = "Baking keyframes: " + pct + "% (" + end + " / " + total + ")";

            if (progressPanel != null)
            {
                progressPanel.updateProgress(p, status);
            }

            if (end < total)
            {
                ForkJoinPool.commonPool().execute(() ->
                {
                    try
                    {
                        Thread.sleep(delayMs);
                    }
                    catch (InterruptedException ignored)
                    {}

                    MinecraftClient mc = MinecraftClient.getInstance();

                    if (mc != null)
                    {
                        mc.execute(() ->
                        {
                            applyNextLookAtBatch(baked, selected, end, batchSize, delayMs, progressPanel, filmPanel);
                        });
                    }
                    else
                    {
                        abortAsyncBatch(progressPanel);
                    }
                });
            }
            else
            {
                if (progressPanel != null)
                {
                    progressPanel.updateProgress(0.95F, "Updating replay scene...");
                }

                ForkJoinPool.commonPool().execute(() ->
                {
                    try
                    {
                        Thread.sleep(30L);
                    }
                    catch (InterruptedException ignored)
                    {}

                    MinecraftClient mc = MinecraftClient.getInstance();

                    if (mc != null)
                    {
                        mc.execute(() ->
                        {
                            boolean unlocked = false;

                            try
                            {
                                UIFormUndoHandler.setBatchLock(false);
                                unlocked = true;

                                if (filmPanel != null && filmPanel.getUndoHandler() != null)
                                {
                                    filmPanel.getUndoHandler().submitUndo(true);
                                    updateEntitiesAfterBaking(filmPanel, selected);
                                    if (filmPanel.replayEditor != null)
                                    {
                                        filmPanel.replayEditor.updateChannelsList();
                                    }
                                    if (filmPanel.getUndoHandler().getUndoManager() != null)
                                    {
                                        filmPanel.getUndoHandler().getUndoManager().markLastUndoNoMerging();
                                    }
                                }
                                else if (filmPanel != null)
                                {
                                    updateEntitiesAfterBaking(filmPanel, selected);
                                    if (filmPanel.replayEditor != null)
                                    {
                                        filmPanel.replayEditor.updateChannelsList();
                                    }
                                }

                                if (progressPanel != null)
                                {
                                    progressPanel.updateProgress(1.0F, "Done!");
                                }
                            }
                            catch (Throwable ignored)
                            {}
                            finally
                            {
                                if (!unlocked)
                                {
                                    UIFormUndoHandler.setBatchLock(false);
                                }

                                finishProgress(progressPanel);
                            }
                        });
                    }
                    else
                    {
                        abortAsyncBatch(progressPanel);
                    }
                });
            }
        }
        catch (Throwable t)
        {
            abortAsyncBatch(progressPanel);
        }
    }


    /**
     * Bakes look-at rotation keyframes for a replay targeting a Minecraft entity across a tick range.
     */
    public static void bakeLookAt(UIFilmPanel panel, Replay replay, Entity target, int startTick, int endTick, int step)
    {
        if (replay == null || replay.keyframes == null || target == null)
        {
            return;
        }
        if (panel != null && panel.getUndoHandler() != null)
        {
            panel.getUndoHandler().submitUndo(true);
        }

        UIFormUndoHandler.setBatchLock(true);

        try
        {
            int stepSize = Math.max(1, step);
            KeyframeChannel<Double> lookYawChannel = LookTrack.getOrCreateLookYaw(replay.keyframes);
            KeyframeChannel<Double> lookPitchChannel = LookTrack.getOrCreateLookPitch(replay.keyframes);

            double targetX = target.getX();
            double targetY = target.getY() + target.getStandingEyeHeight();
            double targetZ = target.getZ();

            for (int t = startTick; t <= endTick; t += stepSize)
            {
                float tick = (float) t;
                double sx = replay.keyframes.x.interpolate(tick);
                double sy = replay.keyframes.y.interpolate(tick);
                double sz = replay.keyframes.z.interpolate(tick);

                double dx = targetX - sx;
                double dy = targetY - sy;
                double dz = targetZ - sz;

                double targetYaw = Math.atan2(dz, dx) * (180.0D / Math.PI) - 90.0D;
                double h = Math.sqrt(dx * dx + dz * dz);
                double targetPitch = -Math.atan2(dy, h) * (180.0D / Math.PI);

                double baseYaw = replay.keyframes.yaw.interpolate(tick);
                double basePitch = replay.keyframes.pitch.interpolate(tick);

                double deltaYaw = LookTrack.normalizeDelta(targetYaw - baseYaw);
                double deltaPitch = targetPitch - basePitch;

                double unwrappedYaw = unwrap(lookYawChannel, tick, deltaYaw);

                lookYawChannel.insertInheriting(tick, unwrappedYaw);
                lookPitchChannel.insertInheriting(tick, deltaPitch);
            }
        }
        finally
        {
            UIFormUndoHandler.setBatchLock(false);
        }
        notifyPanel(panel);
    }


    /**
     * Bakes look-at rotation keyframes for a replay targeting another replay across a tick range.
     */
    public static void bakeLookAt(UIFilmPanel panel, Replay replay, Replay target, int startTick, int endTick, int step)
    {
        if (replay == null || replay.keyframes == null || target == null || target.keyframes == null || replay == target)
        {
            return;
        }

        if (panel != null && panel.getUndoHandler() != null)
        {
            panel.getUndoHandler().submitUndo(true);
        }

        UIFormUndoHandler.setBatchLock(true);

        try
        {
            int stepSize = Math.max(1, step);
            KeyframeChannel<Double> lookYawChannel = LookTrack.getOrCreateLookYaw(replay.keyframes);
            KeyframeChannel<Double> lookPitchChannel = LookTrack.getOrCreateLookPitch(replay.keyframes);

            for (int t = startTick; t <= endTick; t += stepSize)
            {
                float tick = (float) t;
                double targetYaw = computeAngle(tick, replay.keyframes, target.keyframes, false);
                double targetPitch = computeAngle(tick, replay.keyframes, target.keyframes, true);

                double baseYaw = replay.keyframes.yaw.interpolate(tick);
                double basePitch = replay.keyframes.pitch.interpolate(tick);

                double deltaYaw = LookTrack.normalizeDelta(targetYaw - baseYaw);
                double deltaPitch = targetPitch - basePitch;

                double unwrappedYaw = unwrap(lookYawChannel, tick, deltaYaw);

                lookYawChannel.insertInheriting(tick, unwrappedYaw);
                lookPitchChannel.insertInheriting(tick, deltaPitch);
            }
        }
        finally
        {
            UIFormUndoHandler.setBatchLock(false);
        }
        notifyPanel(panel);
    }


    /**
     * Asynchronously bakes look-at keyframes with a progress overlay and batched main-thread insertions.
     */
    public static void bakeLookAtAsync(UIFilmPanel panel, List<Replay> replays, Replay target, int startTick, int endTick, int step, UIBakingProgressOverlayPanel progressPanel)
    {
        if (replays == null || replays.isEmpty() || target == null || target.keyframes == null)
        {
            return;
        }

        int percent = BBSSettings.bakingBatchPercent != null ? BBSSettings.bakingBatchPercent.get() : 5;
        int batchPercent = Math.max(1, Math.min(100, percent));
        int totalReplays = replays.size();
        int batchSize = Math.max(1, (int) Math.ceil(totalReplays * (batchPercent / 100.0D)));

        if (progressPanel != null)
        {
            progressPanel.updateProgress(0.05F, "Calculating orientation vectors...");
        }

        if (panel != null && panel.getUndoHandler() != null)
        {
            panel.getUndoHandler().submitUndo(true);
        }

        UIFormUndoHandler.setBatchLock(true);

        try
        {
            List<BakedReplay> bakedList = new ArrayList<>();

            for (Replay replay : replays)
            {
                if (replay == null || replay.keyframes == null || replay == target)
                {
                    continue;
                }

                BakedReplay baked = new BakedReplay();
                KeyframeChannel<Double> lookYawChannel = LookTrack.getOrCreateLookYaw(replay.keyframes);
                KeyframeChannel<Double> lookPitchChannel = LookTrack.getOrCreateLookPitch(replay.keyframes);

                for (int t = startTick; t <= endTick; t += Math.max(1, step))
                {
                    float tick = (float) t;
                    double targetYaw = computeAngle(tick, replay.keyframes, target.keyframes, false);
                    double targetPitch = computeAngle(tick, replay.keyframes, target.keyframes, true);

                    double baseYaw = replay.keyframes.yaw.interpolate(tick);
                    double basePitch = replay.keyframes.pitch.interpolate(tick);

                    double deltaYaw = LookTrack.normalizeDelta(targetYaw - baseYaw);
                    double deltaPitch = targetPitch - basePitch;

                    double unwrappedYaw = unwrap(lookYawChannel, tick, deltaYaw);

                    baked.channels.add(new BakedChannel(lookYawChannel, tick, unwrappedYaw));
                    baked.channels.add(new BakedChannel(lookPitchChannel, tick, deltaPitch));
                }

                bakedList.add(baked);
            }

            applyBatch(panel, bakedList, 0, batchSize, progressPanel);
        }
        catch (Throwable t)
        {
            abortAsyncBatch(progressPanel);

            throw t;
        }
    }

    private static void applyBatch(UIFilmPanel panel, List<BakedReplay> bakedList, int index, int batchSize, UIBakingProgressOverlayPanel progressPanel)
    {
        int total = bakedList.size();
        int end = Math.min(index + batchSize, total);

        try
        {
            for (int i = index; i < end; i++)
            {
                bakedList.get(i).apply();
            }

            float progress = total == 0 ? 1.0F : ((float) end / total) * 0.9F;

            if (progressPanel != null)
            {
                progressPanel.updateProgress(progress, "Baking keyframes: " + Math.round(progress * 100.0F) + "% (" + end + " / " + total + ")");
            }

            if (end < total)
            {
                MinecraftClient mc = MinecraftClient.getInstance();

                if (mc != null)
                {
                    mc.execute(() ->
                    {
                        applyBatch(panel, bakedList, end, batchSize, progressPanel);
                    });
                }
                else
                {
                    abortAsyncBatch(progressPanel);
                }
            }
            else
            {
                UIFormUndoHandler.setBatchLock(false);

                if (progressPanel != null)
                {
                    progressPanel.updateProgress(1.0F, "Done!");
                }

                finishProgress(progressPanel);
                notifyPanel(panel);
            }
        }
        catch (Throwable t)
        {
            abortAsyncBatch(progressPanel);
        }
    }


    private static void finishProgress(UIBakingProgressOverlayPanel progressPanel)
    {
        if (progressPanel != null)
        {
            progressPanel.markFinished();
            progressPanel.close();
        }
    }


    private static void abortAsyncBatch(UIBakingProgressOverlayPanel progressPanel)
    {
        UIFormUndoHandler.setBatchLock(false);
        finishProgress(progressPanel);
    }


    private static void abortAsyncBatchFromWorker(UIBakingProgressOverlayPanel progressPanel)
    {
        UIFormUndoHandler.setBatchLock(false);
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc != null)
        {
            mc.execute(() -> finishProgress(progressPanel));
        }
        else
        {
            finishProgress(progressPanel);
        }
    }


    /**
     * Clears all look keyframes on the specified keyframes instance.
     */
    public static void resetLook(ReplayKeyframes keyframes)
    {
        if (keyframes == null)
        {
            return;
        }

        KeyframeChannel<Double> yawCh = LookTrack.getOrCreateLookYaw(keyframes);

        if (yawCh != null)
        {
            yawCh.removeAll();
        }

        KeyframeChannel<Double> pitchCh = LookTrack.getOrCreateLookPitch(keyframes);

        if (pitchCh != null)
        {
            pitchCh.removeAll();
        }

        KeyframeChannel<LookAtTarget> lookAtCh = LookTrack.getOrCreateLookAt(keyframes);

        if (lookAtCh != null)
        {
            lookAtCh.removeAll();
        }
    }


    /**
     * Clears all look keyframes on the specified replay, leaving base rotation keyframes untouched.
     */
    public static void resetLook(UIFilmPanel panel, Replay replay)
    {
        UIFormUndoHandler.setBatchLock(true);

        try
        {
            if (replay != null && replay.keyframes != null)
            {
                resetLook(replay.keyframes);
            }
            else if (panel != null && panel.getData() != null)
            {
                resetLook(panel);

                return;
            }
        }
        finally
        {
            UIFormUndoHandler.setBatchLock(false);
        }
        notifyPanel(panel);
    }


    /**
     * Clears all look keyframes on currently selected replays (or all replays in film).
     */
    public static void resetLook(UIFilmPanel panel)
    {
        if (panel == null || panel.getData() == null)
        {
            return;
        }

        UIFormUndoHandler.setBatchLock(true);

        try
        {
            List<Replay> replays = new ArrayList<>();

            if (panel.replayEditor != null && panel.replayEditor.replaysList != null)
            {
                replays = panel.replayEditor.replaysList.replays.getSelectedReplays();
            }

            if (replays.isEmpty() && panel.replayEditor != null && panel.replayEditor.getReplay() != null)
            {
                replays.add(panel.replayEditor.getReplay());
            }

            if (replays.isEmpty())
            {
                replays = panel.getData().replays.getList();
            }

            for (Replay replay : replays)
            {
                if (replay == null || replay.keyframes == null)
                {
                    continue;
                }

                resetLook(replay.keyframes);
            }
        }
        finally
        {
            UIFormUndoHandler.setBatchLock(false);
        }
        notifyPanel(panel);
    }


    /**
     * Resets replay actors and respawns entities without leaving editor.
     */
    public static void resetReplay(UIFilmPanel panel)
    {
        if (panel == null)
        {
            return;
        }

        if (panel.getController() != null)
        {
            panel.getController().createEntities();
        }

        panel.setCursor(panel.getCursor());

        try
        {
            if (panel.replayEditor != null && panel.replayEditor.replaysList != null)
            {
                panel.replayEditor.replaysList.replays.refreshReplayList();
            }
        }
        catch (Throwable ignored)
        {}
    }


    private static void notifyPanel(UIFilmPanel panel)
    {
        if (panel == null)
        {
            return;
        }

        if (panel.getUndoHandler() != null)
        {
            panel.getUndoHandler().submitUndo(true);
        }

        if (panel.getController() != null)
        {
            panel.getController().createEntities();
        }

        panel.setCursor(panel.getCursor());

        if (panel.replayEditor != null)
        {
            panel.replayEditor.updateChannelsList();
        }
    }


    /**
     * Calculates angular direction from source keyframes to target keyframes at given tick.
     */
    public static double computeAngle(float tick, ReplayKeyframes src, ReplayKeyframes target, boolean pitch)
    {
        double sx = src.x.interpolate(tick);
        double sy = src.y.interpolate(tick);
        double sz = src.z.interpolate(tick);

        double tx = target.x.interpolate(tick);
        double ty = target.y.interpolate(tick);
        double tz = target.z.interpolate(tick);

        double dx = tx - sx;
        double dy = ty - sy;
        double dz = tz - sz;

        if (pitch)
        {
            double h = Math.sqrt(dx * dx + dz * dz);

            return -Math.atan2(dy, h) * (180.0D / Math.PI);
        }

        return Math.atan2(dz, dx) * (180.0D / Math.PI) - 90.0D;
    }


    /**
     * Unwraps angle relative to preceding keyframe to prevent wrapping spins.
     */
    public static double unwrap(KeyframeChannel<Double> channel, float tick, double angle)
    {
        Keyframe<Double> prev = null;

        for (Keyframe<Double> keyframe : channel.getKeyframes())
        {
            if (keyframe.getTick() < tick)
            {
                prev = keyframe;
            }
            else
            {
                break;
            }
        }

        if (prev == null)
        {
            return angle;
        }

        double diff = (angle - prev.getValue()) % 360.0D;

        if (diff < -180.0D)
        {
            diff += 360.0D;
        }
        else if (diff > 180.0D)
        {
            diff -= 360.0D;
        }

        return prev.getValue() + diff;
    }
}
