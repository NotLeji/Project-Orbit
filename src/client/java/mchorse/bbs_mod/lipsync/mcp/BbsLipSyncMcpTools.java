package mchorse.bbs_mod.lipsync.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.lipsync.LipSyncJob;
import mchorse.bbs_mod.lipsync.LipSyncSettings;
import mchorse.bbs_mod.lipsync.LipSyncTarget;
import mchorse.bbs_mod.lipsync.TextLipSync;
import mchorse.bbs_mod.lipsync.bake.MouthRig;
import mchorse.bbs_mod.lipsync.model.Language;
import mchorse.bbs_mod.lipsync.model.Languages;
import mchorse.bbs_mod.lipsync.model.ModelStore;
import mchorse.bbs_mod.lipsync.model.WhisperRecognizer;
import mchorse.bbs_mod.lipsync.phonemes.TextSpeech;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.mcp.tools.McpToolHelpers;
import mchorse.bbs_mod.mcp.tools.MinecraftServerTools;
import mchorse.bbs_mod.mcp.workspace.McpWorkspace;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Embedded client MCP tool ({@code bbs_lipsync}) for Whisper and text-driven mouth animation.
 */
public class BbsLipSyncMcpTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_lipsync",
            "Multilingual lip-sync generator (faster-whisper audio or offline text): inspect environment status, list languages/models, download models, install managed faster-whisper runtime, generate audio or text lip-sync keyframes on the dedicated lipsync track, or cancel active jobs.",
            true,
            toolSchema(),
            BbsLipSyncMcpTools::dispatch
        ));
    }


    public static int parseModelSize(JsonElement element)
    {
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive())
        {
            return LipSyncSettings.modelSize();
        }

        if (element.getAsJsonPrimitive().isNumber())
        {
            return Math.max(LipSyncSettings.MODEL_TINY, Math.min(LipSyncSettings.MODEL_LARGE_TURBO, element.getAsInt()));
        }

        String raw = element.getAsString().trim().toLowerCase(Locale.ROOT);

        return switch (raw)
        {
            case "tiny", "0" -> LipSyncSettings.MODEL_TINY;
            case "base", "1" -> LipSyncSettings.MODEL_BASE;
            case "small", "2" -> LipSyncSettings.MODEL_SMALL;
            case "medium", "3" -> LipSyncSettings.MODEL_MEDIUM;
            case "large", "large-v3", "large-v3-turbo", "large_v3_turbo", "4" -> LipSyncSettings.MODEL_LARGE_TURBO;
            default -> throw new IllegalArgumentException("Unsupported Whisper modelSize: " + raw);
        };
    }


    public static JsonObject getStatusPayload()
    {
        WhisperRecognizer.Status status = WhisperRecognizer.checkStatus();
        LipSyncJob job = LipSyncJob.latest();
        ModelStore.Spec activeSpec = ModelStore.spec(LipSyncSettings.modelSize());
        JsonObject out = new JsonObject();

        out.addProperty("available", status.available());
        out.addProperty("pythonFound", status.pythonFound());
        out.addProperty("python", status.python());
        out.addProperty("venvReady", WhisperRecognizer.venvPython().isFile());
        out.addProperty("runtimeInstallState", WhisperRecognizer.installState().name().toLowerCase(Locale.ROOT));

        if (!WhisperRecognizer.installMessage().isEmpty())
        {
            out.addProperty("runtimeInstallMessage", WhisperRecognizer.installMessage());
        }

        if (!WhisperRecognizer.installError().isEmpty())
        {
            out.addProperty("runtimeInstallError", WhisperRecognizer.installError());
        }

        out.addProperty("statusMessage", status.message());
        out.addProperty("language", LipSyncSettings.language());
        out.addProperty("modelSize", activeSpec.name());
        out.addProperty("modelDownloaded", ModelStore.isDownloaded(activeSpec));
        out.addProperty("modelDownloadState", ModelStore.state().name().toLowerCase(Locale.ROOT));
        out.addProperty("modelsFolder", WhisperRecognizer.modelsFolder().getAbsolutePath());
        out.addProperty("busy", LipSyncJob.isBusy());

        if (job != null)
        {
            JsonObject jobObj = new JsonObject();

            jobObj.addProperty("stage", job.stage().name().toLowerCase(Locale.ROOT));
            jobObj.addProperty("progress", job.progress());
            jobObj.addProperty("written", job.written());
            jobObj.addProperty("detectedLanguage", job.detectedLanguage());

            if (!job.errorMessage().isEmpty())
            {
                jobObj.addProperty("error", job.errorMessage());
            }

            out.add("job", jobObj);
        }

        return out;
    }


    public static JsonObject listLanguagesAndModels()
    {
        JsonObject out = new JsonObject();
        JsonArray langs = new JsonArray();
        JsonArray models = new JsonArray();

        for (Language language : Languages.all())
        {
            JsonObject entry = new JsonObject();

            entry.addProperty("code", language.code());
            entry.addProperty("name", language.name());
            entry.addProperty("letters", language.letters());
            langs.add(entry);
        }

        for (int i = LipSyncSettings.MODEL_TINY; i <= LipSyncSettings.MODEL_LARGE_TURBO; i++)
        {
            ModelStore.Spec spec = ModelStore.spec(i);
            JsonObject model = new JsonObject();

            model.addProperty("index", i);
            model.addProperty("name", spec.name());
            model.addProperty("repo", spec.repoId());
            model.addProperty("approxMb", spec.megabytes());
            model.addProperty("downloaded", ModelStore.isDownloaded(spec));
            models.add(model);
        }

        out.add("languages", langs);
        out.add("models", models);

        return out;
    }


    private static JsonObject dispatch(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase(Locale.ROOT);

        if ("status".equals(action))
        {
            return McpProtocol.textResult(getStatusPayload().toString());
        }

        if ("languages".equals(action))
        {
            return McpProtocol.textResult(listLanguagesAndModels().toString());
        }

        if ("download_model".equals(action))
        {
            int modelIndex = parseModelSize(args.get("modelSize"));
            ModelStore.Spec spec = ModelStore.spec(modelIndex);
            boolean started = ModelStore.download(spec);
            JsonObject out = new JsonObject();

            out.addProperty("started", started);
            out.addProperty("model", spec.name());
            out.addProperty("repo", spec.repoId());
            out.addProperty("alreadyDownloaded", ModelStore.isDownloaded(spec));
            out.addProperty("state", ModelStore.state().name().toLowerCase(Locale.ROOT));

            return McpProtocol.textResult(out.toString());
        }

        if ("install_runtime".equals(action))
        {
            boolean started = WhisperRecognizer.installRuntime();
            JsonObject out = new JsonObject();

            out.addProperty("started", started);
            out.addProperty("venvReady", WhisperRecognizer.venvPython().isFile());
            out.addProperty("state", WhisperRecognizer.installState().name().toLowerCase(Locale.ROOT));

            if (!WhisperRecognizer.installMessage().isEmpty())
            {
                out.addProperty("message", WhisperRecognizer.installMessage());
            }

            if (!WhisperRecognizer.installError().isEmpty())
            {
                out.addProperty("error", WhisperRecognizer.installError());
            }

            return McpProtocol.textResult(out.toString());
        }

        if ("generate_audio".equals(action))
        {
            WhisperRecognizer.Status status = WhisperRecognizer.checkStatus();

            if (!status.available())
            {
                throw new IllegalStateException("faster-whisper is not ready (" + status.message() + "). Run: " + WhisperRecognizer.PIP_INSTALL_COMMAND);
            }
        }

        return McpProtocol.textResult(McpDispatcher.runOnClient(() -> handleClientAction(action, args)).toString());
    }


    private static JsonObject handleClientAction(String action, JsonObject args)
    {
        return switch (action)
        {
            case "generate_audio" -> generateAudio(args);
            case "generate_text" -> generateText(args);
            case "cancel" -> cancelJob();
            default -> throw new IllegalArgumentException("Unsupported bbs_lipsync action: " + action);
        };
    }


    private static JsonObject generateAudio(JsonObject args)
    {
        if (LipSyncJob.isBusy())
        {
            throw new IllegalStateException("A lip-sync job is already running");
        }

        Project film = McpWorkspace.getDefault().resolveOrOpenFilm(args);
        Character replay = resolveReplay(film, args);
        LipSyncTarget target = resolveUsableTarget(replay, args);
        MouthRig<?> rig = target.rig();
        AudioClip clip = resolveAudioClip(film, args);
        String language = McpToolHelpers.optionalString(args, "language", LipSyncSettings.language());
        int modelIndex = parseModelSize(args.get("modelSize"));
        String modelName = WhisperRecognizer.modelName(modelIndex);

        LipSyncJob job = new LipSyncJob(
            replay,
            target.channel(),
            rig,
            language,
            modelName,
            clip.audio.get(),
            clip.offset.get(),
            clip.tick.get(),
            clip.duration.get(),
            () -> McpToolHelpers.saveFilm(film.getId(), film),
            null
        );

        if (!job.start())
        {
            throw new IllegalStateException("A lip-sync job is already running");
        }

        JsonObject out = new JsonObject();

        out.addProperty("started", true);
        out.addProperty("filmId", film.getId());
        out.addProperty("replayId", replay.getId());
        out.addProperty("formPath", FormUtils.getPath(target.form()));
        out.addProperty("track", target.channel().getId());
        out.addProperty("audio", String.valueOf(clip.audio.get()));
        out.addProperty("tick", clip.tick.get());
        out.addProperty("duration", clip.duration.get());
        out.addProperty("language", language);
        out.addProperty("modelSize", modelName);

        return out;
    }


    private static JsonObject generateText(JsonObject args)
    {
        if (LipSyncJob.isBusy())
        {
            throw new IllegalStateException("Cannot run generate_text while an audio lip-sync job is running");
        }

        String text = MinecraftServerTools.requireString(args, "text");

        if (text.isBlank())
        {
            throw new IllegalArgumentException("text must not be blank");
        }

        Project film = McpWorkspace.getDefault().resolveOrOpenFilm(args);
        Character replay = resolveReplay(film, args);
        LipSyncTarget target = resolveUsableTarget(replay, args);
        MouthRig<?> rig = target.rig();
        int startTick = McpToolHelpers.optionalInt(args, "startTick", McpWorkspace.getDefault().getCursor());
        float speed = TextSpeech.clampSpeed(McpToolHelpers.optionalFloat(args, "speed", LipSyncSettings.textSpeed()));
        String language = McpToolHelpers.optionalString(args, "language", null);
        TextLipSync.Plan plan = TextLipSync.plan(text, speed, new TextLipSync.Tables(), language);

        if (!plan.hasSpeech())
        {
            throw new IllegalArgumentException("No animatable speech letters found in text");
        }

        int written = TextLipSync.bakePlan(replay, target.channel(), rig, startTick, plan);

        McpToolHelpers.saveFilm(film.getId(), film);

        JsonObject out = new JsonObject();

        out.addProperty("generated", true);
        out.addProperty("filmId", film.getId());
        out.addProperty("replayId", replay.getId());
        out.addProperty("formPath", FormUtils.getPath(target.form()));
        out.addProperty("track", target.channel().getId());
        out.addProperty("startTick", startTick);
        out.addProperty("durationTicks", plan.ticks());
        out.addProperty("keyframesWritten", written);

        return out;
    }


    private static JsonObject cancelJob()
    {
        LipSyncJob job = LipSyncJob.current();
        boolean jobCancelled = false;
        boolean downloadCancelled = ModelStore.state() == ModelStore.State.DOWNLOADING;
        boolean installCancelled = WhisperRecognizer.installState() == WhisperRecognizer.InstallState.INSTALLING;
        JsonObject out = new JsonObject();

        if (job != null && !job.isFinished())
        {
            job.cancel();
            jobCancelled = true;
            out.addProperty("stage", job.stage().name().toLowerCase(Locale.ROOT));
        }

        if (downloadCancelled)
        {
            ModelStore.cancelDownload();
        }

        if (installCancelled)
        {
            WhisperRecognizer.cancelInstall();
        }

        out.addProperty("cancelled", jobCancelled || downloadCancelled || installCancelled);
        out.addProperty("downloadCancelled", downloadCancelled);
        out.addProperty("installCancelled", installCancelled);

        return out;
    }


    private static Character resolveReplay(Project film, JsonObject args)
    {
        String replayId = McpToolHelpers.optionalString(args, "replayId", null);

        if (replayId != null && !replayId.isBlank())
        {
            for (Character replay : film.replays.getList())
            {
                if (replayId.equals(replay.getId()))
                {
                    return replay;
                }
            }

            throw new IllegalArgumentException("Replay not found with replayId: " + replayId);
        }

        int index = McpToolHelpers.optionalInt(args, "replayIndex", 0);

        return McpToolHelpers.requireReplay(film, index);
    }


    private static LipSyncTarget resolveUsableTarget(Character replay, JsonObject args)
    {
        String boneOrPath = McpToolHelpers.optionalString(args, "bone", McpToolHelpers.optionalString(args, "formPath", ""));
        LipSyncTarget target = LipSyncTarget.resolve(replay, boneOrPath);

        if (target == null)
        {
            throw new IllegalStateException("No usable mouth rig found on replay '" + replay.getId() + "' (needs >= 2 viseme poses or textures)");
        }

        MouthRig<?> rig = target.rig();

        if (rig == null || !rig.isUsable())
        {
            throw new IllegalStateException("Mouth rig is not usable for target: " + target.form());
        }

        return target;
    }


    private static AudioClip resolveAudioClip(Project film, JsonObject args)
    {
        List<AudioClip> clips = new ArrayList<>();

        for (AudioClip clip : film.camera.getClips(AudioClip.class))
        {
            if (clip.enabled.get() && clip.audio.get() != null)
            {
                clips.add(clip);
            }
        }

        if (clips.isEmpty())
        {
            throw new IllegalStateException("Film has no enabled audio clips");
        }

        if (McpToolHelpers.hasArg(args, "audioClip"))
        {
            JsonElement el = args.get("audioClip");

            if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber())
            {
                int idx = el.getAsInt();

                if (idx < 0 || idx >= clips.size())
                {
                    throw new IllegalArgumentException("Invalid audioClip index: " + idx);
                }

                return clips.get(idx);
            }

            String query = el.getAsString().trim();

            for (AudioClip clip : clips)
            {
                Link audio = clip.audio.get();
                String title = clip.title.get();

                if ((title != null && title.equalsIgnoreCase(query))
                    || (audio != null && (audio.toString().equalsIgnoreCase(query) || audio.path.endsWith(query))))
                {
                    return clip;
                }
            }

            throw new IllegalArgumentException("No audio clip matching: " + query);
        }

        if (clips.size() == 1)
        {
            return clips.get(0);
        }

        int cursor = McpWorkspace.getDefault().getCursor();

        for (AudioClip clip : clips)
        {
            if (clip.isInside(cursor))
            {
                return clip;
            }
        }

        return clips.get(0);
    }


    private static JsonObject toolSchema()
    {
        return MinecraftServerTools.schema(
            new String[] {"action"},
            "action", "string", "Action: status, languages, download_model, install_runtime, generate_audio, generate_text, or cancel",
            "id", "string", "Optional film id (uses active film when omitted)",
            "replayId", "string", "Target replay stable id (optional, alternative to replayIndex)",
            "replayIndex", "integer", "0-based replay index (default 0)",
            "bone", "string", "Optional sub-model/BodyPart path (auto-resolves nested mouth rig if omitted)",
            "audioClip", "string", "Audio clip index, title, or asset path (defaults to clip at playhead or single clip)",
            "text", "string", "Spoken dialogue text for generate_text",
            "startTick", "integer", "Start tick for generate_text (defaults to workspace cursor)",
            "speed", "number", "Speaking speed multiplier (0.5..2.0) for generate_text",
            "language", "string", "ISO language code (e.g. id, en, ru, ja) or 'auto'",
            "modelSize", "string", "Whisper model size: tiny, base, small, medium, or large-v3-turbo"
        );
    }
}
