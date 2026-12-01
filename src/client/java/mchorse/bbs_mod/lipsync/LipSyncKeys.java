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

    public static final IKey SETUP_TITLE = L10n.lang("lipsync.ui.setup.title");
    public static final IKey SETUP_STATUS_READY = L10n.lang("lipsync.ui.setup.status_ready");
    public static final IKey SETUP_STATUS_MISSING_PYTHON = L10n.lang("lipsync.ui.setup.status_missing_python");
    public static final IKey SETUP_STATUS_MISSING_WHISPER = L10n.lang("lipsync.ui.setup.status_missing_whisper");
    public static final IKey SETUP_HINT = L10n.lang("lipsync.ui.setup.hint");
    public static final IKey SETUP_MODEL_INFO = L10n.lang("lipsync.ui.setup.model_info");
    public static final IKey SETUP_DOWNLOAD_MODEL = L10n.lang("lipsync.ui.setup.download_model");
    public static final IKey SETUP_DOWNLOADING = L10n.lang("lipsync.ui.setup.downloading");
    public static final IKey SETUP_DOWNLOAD_DONE = L10n.lang("lipsync.ui.setup.download_done");
    public static final IKey SETUP_CHECK_AGAIN = L10n.lang("lipsync.ui.setup.check_again");
    public static final IKey SETUP_COPY_COMMAND = L10n.lang("lipsync.ui.setup.copy_command");
    public static final IKey SETUP_OPEN_FOLDER = L10n.lang("lipsync.ui.setup.open_folder");
    public static final IKey SETUP_CANCEL = L10n.lang("lipsync.ui.setup.cancel");

    public static final IKey CONFIG_LANGUAGE_AUTO = L10n.lang("lipsync.config.speech.language.auto");
    public static final IKey CONFIG_MODEL_TINY = L10n.lang("lipsync.config.speech.model_size.tiny");
    public static final IKey CONFIG_MODEL_BASE = L10n.lang("lipsync.config.speech.model_size.base");
    public static final IKey CONFIG_MODEL_SMALL = L10n.lang("lipsync.config.speech.model_size.small");
    public static final IKey CONFIG_MODEL_MEDIUM = L10n.lang("lipsync.config.speech.model_size.medium");
    public static final IKey CONFIG_MODEL_LARGE_TURBO = L10n.lang("lipsync.config.speech.model_size.large_v3_turbo");
    public static final IKey CONFIG_WHISPER_SETUP_BUTTON = L10n.lang("lipsync.config.speech.whisper_setup.button");

    public static final IKey CONFIG_CURVE_CONSTANT = L10n.lang("lipsync.config.timing.curve.constant");
    public static final IKey CONFIG_CURVE_SMOOTH = L10n.lang("lipsync.config.timing.curve.smooth");
    public static final IKey CONFIG_CURVE_LINEAR = L10n.lang("lipsync.config.timing.curve.linear");
    public static final IKey TIMING_CUSTOM = L10n.lang("lipsync.config.timing.preset.custom");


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
