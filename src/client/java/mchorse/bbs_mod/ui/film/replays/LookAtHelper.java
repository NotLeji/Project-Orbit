package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.replays.LookTrack;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.overlays.UIBakingProgressOverlayPanel;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ForkJoinPool;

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


    /**
     * Bakes look-at rotation keyframes for a replay targeting a Minecraft entity across a tick range.
     */
    public static void bakeLookAt(UIFilmPanel panel, Replay replay, Entity target, int startTick, int endTick, int step)
    {
        if (replay == null || replay.keyframes == null || target == null)
        {
            return;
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

        UIFormUndoHandler.setBatchLock(true);
        applyBatch(panel, bakedList, 0, batchSize, progressPanel);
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
        }
        catch (Throwable t)
        {
            UIFormUndoHandler.setBatchLock(false);

            throw t;
        }

        float progress = total == 0 ? 1.0F : ((float) end / total) * 0.9F;

        if (progressPanel != null)
        {
            progressPanel.updateProgress(progress, "Baking keyframes: " + Math.round(progress * 100.0F) + "% (" + end + " / " + total + ")");
        }

        if (end < total)
        {
            MinecraftClient.getInstance().execute(() ->
            {
                applyBatch(panel, bakedList, end, batchSize, progressPanel);
            });
        }
        else
        {
            UIFormUndoHandler.setBatchLock(false);

            if (progressPanel != null)
            {
                progressPanel.updateProgress(1.0F, "Done!");
                progressPanel.markFinished();
                progressPanel.close();
            }

            notifyPanel(panel);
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

                KeyframeChannel<Double> yawCh = LookTrack.getOrCreateLookYaw(replay.keyframes);

                if (yawCh != null)
                {
                    yawCh.removeAll();
                }

                KeyframeChannel<Double> pitchCh = LookTrack.getOrCreateLookPitch(replay.keyframes);

                if (pitchCh != null)
                {
                    pitchCh.removeAll();
                }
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
