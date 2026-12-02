package mchorse.bbs_mod.lipsync;

import mchorse.bbs_mod.lipsync.phonemes.Viseme;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;

import java.util.Locale;

/**
 * Localization keys for BBS Orbit's native lip-sync UI, errors, progress, and settings.
 */
public class LipSyncKeys
{
    public static final IKey TRACK_LIPSYNC = L10n.lang("lipsync.ui.track");
    public static final IKey PANEL_SHAPES = L10n.lang("lipsync.ui.panel.shapes");
    public static final IKey PANEL_NONE = L10n.lang("lipsync.ui.panel.none");
    public static final IKey PANEL_ACTIONS = L10n.lang("lipsync.ui.panel.actions");
    public static final IKey PANEL_RIG_READY = L10n.lang("lipsync.ui.panel.rig_ready");
    public static final IKey PANEL_RIG_MISSING = L10n.lang("lipsync.ui.panel.rig_missing");

    public static final IKey GENERATE = L10n.lang("lipsync.ui.generate");
    public static final IKey CANCEL = L10n.lang("lipsync.ui.cancel");
    public static final IKey LANGUAGE = L10n.lang("lipsync.ui.language");
    public static final IKey PICK_LANGUAGE_TITLE = L10n.lang("lipsync.ui.pick_language.title");

    public static final IKey TEXT_GENERATE = L10n.lang("lipsync.ui.text.generate");
    public static final IKey TEXT_TITLE = L10n.lang("lipsync.ui.text.title");
    public static final IKey TEXT_PLACEHOLDER = L10n.lang("lipsync.ui.text.placeholder");
    public static final IKey TEXT_SPEED = L10n.lang("lipsync.ui.text.speed");
    public static final IKey TEXT_SPEED_TOOLTIP = L10n.lang("lipsync.ui.text.speed_tooltip");
    public static final IKey TEXT_DURATION = L10n.lang("lipsync.ui.text.duration");
    public static final IKey TEXT_NO_LETTERS = L10n.lang("lipsync.ui.text.no_letters");
    public static final IKey TEXT_BUTTON = L10n.lang("lipsync.ui.text.button");

    public static final IKey PICK_AUDIO_TITLE = L10n.lang("lipsync.ui.pick_audio.title");
    public static final IKey NO_AUDIO_TITLE = L10n.lang("lipsync.ui.no_audio.title");
    public static final IKey NO_AUDIO_MESSAGE = L10n.lang("lipsync.ui.no_audio.message");
    public static final IKey NO_SHAPES_TITLE = L10n.lang("lipsync.ui.no_shapes.title");
    public static final IKey NO_SHAPES_MESSAGE = L10n.lang("lipsync.ui.no_shapes.message");
    public static final IKey NO_TEXTURE_MESSAGE = L10n.lang("lipsync.ui.no_shapes.no_texture");

    public static final IKey FORM_TITLE = L10n.lang("lipsync.ui.form.title");
    public static final IKey FORM_POSES = L10n.lang("lipsync.ui.form.poses");
    public static final IKey FORM_TEXTURES = L10n.lang("lipsync.ui.form.textures");
    public static final IKey FORM_NOT_ENOUGH = L10n.lang("lipsync.ui.form.not_enough");
    public static final IKey FORM_NO_POSES = L10n.lang("lipsync.ui.form.no_poses");
    public static final IKey FORM_NO_TEXTURE = L10n.lang("lipsync.ui.form.no_texture");
    public static final IKey FORM_PICK_POSE = L10n.lang("lipsync.ui.form.pick_pose");
    public static final IKey FORM_RESET = L10n.lang("lipsync.ui.form.reset");
    public static final IKey FORM_SAMPLE = L10n.lang("lipsync.ui.form.sample");
    public static final IKey FORM_PLAY_TOOLTIP = L10n.lang("lipsync.ui.form.play_tooltip");
    public static final IKey FORM_STOP_TOOLTIP = L10n.lang("lipsync.ui.form.stop_tooltip");

    public static final IKey ERROR_TITLE = L10n.lang("lipsync.ui.error.title");
    public static final IKey ERROR_AUDIO_UNREADABLE = L10n.lang("lipsync.ui.error.audio_unreadable");
    public static final IKey ERROR_LETTERS = L10n.lang("lipsync.ui.error.letters");
    public static final IKey ERROR_WHISPER_MISSING = L10n.lang("lipsync.ui.error.whisper_missing");
    public static final IKey ERROR_GENERIC = L10n.lang("lipsync.ui.error.generic");

    public static final IKey PROGRESS_LOADING = L10n.lang("lipsync.ui.progress.loading");
    public static final IKey PROGRESS_RECOGNIZING = L10n.lang("lipsync.ui.progress.recognizing");
    public static final IKey PROGRESS_BAKING = L10n.lang("lipsync.ui.progress.baking");
    public static final IKey PROGRESS_DONE = L10n.lang("lipsync.ui.progress.done");
    public static final IKey PROGRESS_NO_SPEECH = L10n.lang("lipsync.ui.progress.no_speech");
    public static final IKey PROGRESS_CANCELLED = L10n.lang("lipsync.ui.progress.cancelled");

    public static final IKey MODEL_TITLE = L10n.lang("lipsync.ui.model.title");
    public static final IKey MODEL_MESSAGE = L10n.lang("lipsync.ui.model.message");
    public static final IKey MODEL_DOWNLOAD = L10n.lang("lipsync.ui.model.download");
    public static final IKey MODEL_DOWNLOAD_SIZE = L10n.lang("lipsync.ui.model.download_size");
    public static final IKey MODEL_REDOWNLOAD = L10n.lang("lipsync.ui.model.redownload");
    public static final IKey MODEL_LATER = L10n.lang("lipsync.ui.model.later");
    public static final IKey MODEL_LANGUAGE = L10n.lang("lipsync.ui.model.language");
    public static final IKey MODEL_DOWNLOADING_HINT = L10n.lang("lipsync.ui.model.downloading_hint");
    public static final IKey MODEL_EXTRACTING = L10n.lang("lipsync.ui.model.extracting");
    public static final IKey MODEL_PROGRESS = L10n.lang("lipsync.ui.model.progress");
    public static final IKey MODEL_PROGRESS_UNKNOWN = L10n.lang("lipsync.ui.model.progress_unknown");
    public static final IKey MODEL_SPEED = L10n.lang("lipsync.ui.model.speed");
    public static final IKey MODEL_HIDE = L10n.lang("lipsync.ui.model.hide");
    public static final IKey MODEL_CANCEL = L10n.lang("lipsync.ui.model.cancel");
    public static final IKey MODEL_RETRY = L10n.lang("lipsync.ui.model.retry");
    public static final IKey MODEL_COPY_LINK = L10n.lang("lipsync.ui.model.copy_link");
    public static final IKey MODEL_COPY_COMMAND = L10n.lang("lipsync.ui.model.copy_command");
    public static final IKey MODEL_OPEN_FOLDER = L10n.lang("lipsync.ui.model.open_folder");
    public static final IKey MODEL_ERROR_NETWORK = L10n.lang("lipsync.ui.model.error_network");
    public static final IKey MODEL_ERROR_CORRUPT = L10n.lang("lipsync.ui.model.error_corrupt");
    public static final IKey MODEL_ERROR_DISK = L10n.lang("lipsync.ui.model.error_disk");
    public static final IKey MODEL_ERROR_HINT = L10n.lang("lipsync.ui.model.error_hint");
    public static final IKey MODEL_WHISPER_HINT = L10n.lang("lipsync.ui.model.whisper_hint");
    public static final IKey MODEL_WHISPER_MISSING_RUNTIME = L10n.lang("lipsync.ui.model.whisper_missing_runtime");
    public static final IKey MODEL_INSTALL = L10n.lang("lipsync.ui.model.install");
    public static final IKey MODEL_INSTALLING = L10n.lang("lipsync.ui.model.installing");
    public static final IKey MODEL_CHECK_AGAIN = L10n.lang("lipsync.ui.model.check_again");
    public static final IKey SIZE_MB = L10n.lang("lipsync.ui.size.mb");
    public static final IKey SIZE_GB = L10n.lang("lipsync.ui.size.gb");

    public static final IKey NOTIFICATION_NO_MODEL_TITLE = L10n.lang("lipsync.ui.no_model.title");
    public static final IKey NOTIFICATION_NO_MODEL_MESSAGE = L10n.lang("lipsync.ui.no_model.message");
    public static final IKey NOTIFICATION_NO_RUNTIME_TITLE = L10n.lang("lipsync.ui.no_runtime.title");
    public static final IKey NOTIFICATION_NO_RUNTIME_MESSAGE = L10n.lang("lipsync.ui.no_runtime.message");
    public static final IKey NOTIFICATION_OPEN_SETTINGS = L10n.lang("lipsync.ui.no_model.open_settings");

    public static final IKey CONFIG_LANGUAGE_AUTO = L10n.lang("lipsync.config.speech.language.auto");
    public static final IKey CONFIG_MODEL_TINY = L10n.lang("lipsync.config.speech.model_size.tiny");
    public static final IKey CONFIG_MODEL_BASE = L10n.lang("lipsync.config.speech.model_size.base");
    public static final IKey CONFIG_MODEL_SMALL = L10n.lang("lipsync.config.speech.model_size.small");
    public static final IKey CONFIG_MODEL_MEDIUM = L10n.lang("lipsync.config.speech.model_size.medium");
    public static final IKey CONFIG_MODEL_LARGE_TURBO = L10n.lang("lipsync.config.speech.model_size.large_v3_turbo");
    public static final IKey CONFIG_MODEL_STATUS_READY = L10n.lang("lipsync.config.speech.model_status_ready");
    public static final IKey CONFIG_MODEL_OPEN_MANAGER = L10n.lang("lipsync.config.speech.open_manager");

    public static final IKey CONFIG_CURVE_CONSTANT = L10n.lang("lipsync.config.timing.curve.constant");
    public static final IKey CONFIG_CURVE_SMOOTH = L10n.lang("lipsync.config.timing.curve.smooth");
    public static final IKey CONFIG_CURVE_LINEAR = L10n.lang("lipsync.config.timing.curve.linear");
    public static final IKey TIMING_CUSTOM = L10n.lang("lipsync.config.timing.preset.custom");


    /**
     * Formats a model size in megabytes as MB or GB using localized unit strings.
     */
    public static IKey size(int megabytes)
    {
        if (megabytes >= 1000)
        {
            return SIZE_GB.format(String.format(Locale.ROOT, "%.1f", megabytes / 1000D));
        }

        return SIZE_MB.format(megabytes);
    }


    public static IKey timingPreset(String id)
    {
        return L10n.lang("lipsync.config.timing.preset." + id.toLowerCase(Locale.ROOT));
    }


    /**
     * Label for a mouth viseme shape.
     */
    public static IKey shape(Viseme viseme)
    {
        return L10n.lang("lipsync.ui.shape." + viseme.id);
    }


    /**
     * Secondary letters associated with a mouth viseme shape.
     */
    public static IKey shapeMore(Viseme viseme)
    {
        return L10n.lang("lipsync.ui.shape." + viseme.id + ".more");
    }
}
