package mchorse.bbs_mod.mcp.agent;

import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.ActionRecorder;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.mcp.tools.BbsCommonTools;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

import java.util.List;

/**
 * Records the autonomous McpAgentPlayer directly into a BBS Film replay without disturbing the user.
 */
public class McpActorRecorder
{
    private boolean recording = false;
    private String filmId = "";
    private int replayIndex = -1;
    private int startTick = 0;
    private int currentTick = 0;
    private Project film;
    private Character replay;
    private ActionRecorder actionRecorder;
    private McpAgentPlayer recordedAgent;


    public static void recordSample(
        CharacterKeyframes keyframes,
        int tick,
        double x,
        double y,
        double z,
        float yaw,
        float pitch,
        float bodyYaw,
        double vx,
        double vy,
        double vz,
        boolean sneaking,
        boolean sprinting,
        boolean grounded
    )
    {
        keyframes.x.insert(tick, x);
        keyframes.y.insert(tick, y);
        keyframes.z.insert(tick, z);
        keyframes.vX.insert(tick, vx);
        keyframes.vY.insert(tick, vy);
        keyframes.vZ.insert(tick, vz);
        keyframes.yaw.insert(tick, (double) yaw);
        keyframes.pitch.insert(tick, (double) pitch);
        keyframes.headYaw.insert(tick, (double) yaw);
        keyframes.bodyYaw.insert(tick, (double) bodyYaw);
        keyframes.sneaking.insert(tick, sneaking ? 1D : 0D);
        keyframes.sprinting.insert(tick, sprinting ? 1D : 0D);
        keyframes.grounded.insert(tick, grounded ? 1D : 0D);
    }


    public synchronized boolean isRecording()
    {
        return this.recording;
    }


    public synchronized JsonObject start(McpAgentPlayer agent, String filmId, Integer replayIdxArg, int startTick)
    {
        if (this.recording)
        {
            throw new IllegalStateException("AI actor recording is already active for film: " + this.filmId);
        }

        Project loaded = BbsCommonTools.loadFilmOrThrow(filmId);
        Character targetReplay;
        int idx;

        if (replayIdxArg != null)
        {
            List<Character> list = loaded.replays.getList();

            if (replayIdxArg < 0 || replayIdxArg >= list.size())
            {
                throw new IllegalArgumentException("Invalid replayIndex: " + replayIdxArg);
            }

            idx = replayIdxArg;
            targetReplay = list.get(idx);
        }
        else
        {
            targetReplay = loaded.replays.addReplay();
            idx = loaded.replays.getList().size() - 1;
            Morph morph = Morph.getMorph(agent);

            if (morph != null && morph.getForm() != null)
            {
                targetReplay.form.set(FormUtils.copy(morph.getForm()));
            }
            else
            {
                ModelForm mf = new ModelForm();
                mf.model.set("steve");
                targetReplay.form.set(mf);
            }
        }

        this.film = loaded;
        this.filmId = loaded.getId();
        this.replay = targetReplay;
        this.replayIndex = idx;
        this.startTick = Math.max(0, startTick);
        this.currentTick = this.startTick;
        this.recordedAgent = agent;
        this.actionRecorder = new ActionRecorder(loaded, agent, 0, 0, idx);
        BBSMod.getActions().registerExternalRecorder(agent, this.actionRecorder);
        this.recording = true;

        this.sampleAgentTick(agent);

        return this.getStatusJson();
    }


    public synchronized JsonObject step(McpAgentPlayer agent, int ticks)
    {
        if (!this.recording || agent == null)
        {
            throw new IllegalStateException("AI actor recording is not active");
        }

        int count = Math.max(1, Math.min(200, ticks));

        for (int i = 0; i < count; i++)
        {
            this.tick(agent);
        }

        return this.getStatusJson();
    }


    public synchronized void tick(McpAgentPlayer agent)
    {
        if (!this.recording || agent == null || this.replay == null)
        {
            return;
        }

        this.currentTick++;
        this.sampleAgentTick(agent);

        if (this.actionRecorder != null)
        {
            this.actionRecorder.tick(agent);
        }
    }


    public synchronized JsonObject stop(McpAgentPlayer agent)
    {
        if (!this.recording)
        {
            return this.getStatusJson();
        }

        McpAgentPlayer targetAgent = agent != null ? agent : this.recordedAgent;

        if (targetAgent != null)
        {
            BBSMod.getActions().unregisterExternalRecorder(targetAgent);
        }

        if (this.actionRecorder != null && this.replay != null)
        {
            Clips composed = this.actionRecorder.composeClips();

            for (Clip clip : composed.get())
            {
                Clip copy = clip.copy();
                copy.tick.set(copy.tick.get() + this.startTick);
                this.replay.actions.addClip(copy);
            }

            this.replay.actions.sortLayers();
        }

        int recordedTicks = Math.max(1, this.currentTick - this.startTick);
        String savedId = this.filmId;
        int savedReplayIndex = this.replayIndex;
        Project savedFilm = this.film;

        this.recording = false;
        this.actionRecorder = null;
        this.recordedAgent = null;
        this.film = null;
        this.replay = null;

        boolean saved = savedFilm != null && BbsCommonTools.saveFilmToDiskAndBridge(savedId, savedFilm);

        JsonObject out = new JsonObject();
        out.addProperty("recording", false);
        out.addProperty("filmId", savedId);
        out.addProperty("replayIndex", savedReplayIndex);
        out.addProperty("startTick", this.startTick);
        out.addProperty("endTick", this.currentTick);
        out.addProperty("recordedTicks", recordedTicks);
        out.addProperty("saved", saved);

        return out;
    }


    public synchronized JsonObject getStatusJson()
    {
        JsonObject out = new JsonObject();
        out.addProperty("recording", this.recording);
        out.addProperty("filmId", this.filmId);
        out.addProperty("replayIndex", this.replayIndex);
        out.addProperty("startTick", this.startTick);
        out.addProperty("currentTick", this.currentTick);

        return out;
    }


    private void sampleAgentTick(McpAgentPlayer agent)
    {
        if (agent == null || this.replay == null)
        {
            return;
        }

        this.replay.keyframes.record(this.currentTick, new MCEntity(agent), null);
    }
}
