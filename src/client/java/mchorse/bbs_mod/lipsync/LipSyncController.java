package mchorse.bbs_mod.lipsync;

import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lipsync.bake.MouthRig;
import mchorse.bbs_mod.lipsync.model.Language;
import mchorse.bbs_mod.lipsync.model.Languages;
import mchorse.bbs_mod.lipsync.model.ModelStore;
import mchorse.bbs_mod.lipsync.model.WhisperRecognizer;
import mchorse.bbs_mod.lipsync.ui.AudioClipPicker;
import mchorse.bbs_mod.lipsync.ui.UIModelDownloadOverlayPanel;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.replays.UICharactersEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.MinecraftClient;

import java.util.List;

/**
 * Coordinates UI lip-sync generation from a replay track: rig validation, audio pick, Whisper check, and job start.
 */
public class LipSyncController
{
    public static void generate(UICharactersEditor editor, UIKeyframeSheet sheet)
    {
        UIProjectPanel panel = editor.getParent(UIProjectPanel.class);
        Character replay = editor.getReplay();
        List<UIKeyframeSheet> sheets = editor.keyframeEditor != null ? editor.keyframeEditor.view.getGraph().getSheets() : null;
        LipSyncTarget target = LipSyncTarget.of(sheets, sheet);
        UIContext context = editor.getContext();

        if (panel == null || replay == null || target == null || context == null || LipSyncJob.isBusy())
        {
            return;
        }

        MouthRig<?> rig = target.usableRig(context);

        if (rig == null)
        {
            return;
        }

        Project film = panel.getData();

        AudioClipPicker.pick(film, panel.getCursor(), context, (clip) ->
        {
            Thread checkThread = new Thread(() ->
            {
                ModelStore.Spec spec = ModelStore.spec(LipSyncSettings.modelSize());
                boolean downloaded = ModelStore.isDownloaded(spec);
                boolean runtimeAvailable = WhisperRecognizer.isAvailable();

                MinecraftClient.getInstance().execute(() ->
                {
                    if (panel.getData() != film || editor.getReplay() != replay || editor.getContext() == null)
                    {
                        return;
                    }

                    Runnable start = () ->
                    {
                        if (panel.getData() != film || editor.getReplay() != replay)
                        {
                            return;
                        }

                        start(editor, panel, film, replay, target.channel(), rig, clip);
                    };

                    if (downloaded && runtimeAvailable)
                    {
                        start.run();
                    }
                    else
                    {
                        Language language = Languages.current();

                        ModelStore.onceReady(start);
                        UIOverlay.addOverlay(editor.getContext(), new UIModelDownloadOverlayPanel(language, false));
                    }
                });
            }, "BBS-Whisper-Preflight");

            checkThread.setDaemon(true);
            checkThread.start();
        });
    }


    private static void start(UICharactersEditor editor, UIProjectPanel panel, Project film, Character replay, KeyframeChannel channel, MouthRig<?> rig, AudioClip clip)
    {
        if (LipSyncJob.isBusy() || clip.audio.get() == null)
        {
            return;
        }

        expandTrackParents(editor, channel);

        Runnable onBaked = () ->
        {
            if (panel.getData() != film)
            {
                return;
            }

            if (panel.getUndoHandler() != null)
            {
                panel.getUndoHandler().getUndoManager().markLastUndoNoMerging();
            }

            editor.updateChannelsList();
        };

        new LipSyncJob(
            replay,
            channel,
            rig,
            LipSyncSettings.language(),
            WhisperRecognizer.modelName(LipSyncSettings.modelSize()),
            clip.audio.get(),
            clip.offset.get(),
            clip.tick.get(),
            clip.duration.get(),
            onBaked,
            (error) -> message(editor.getContext(), LipSyncKeys.ERROR_TITLE, error)
        ).start();
    }


    /**
     * Expands parent rows in {@code editor} so generated lip-sync tracks are visible.
     */
    public static void expandTrackParents(UICharactersEditor editor, KeyframeChannel channel)
    {
        if (editor == null || editor.keyframeEditor == null || channel == null)
        {
            return;
        }

        for (UIKeyframeSheet sheet : editor.keyframeEditor.view.getGraph().getSheets())
        {
            if (sheet.channel == channel)
            {
                for (UIKeyframeSheet parent = sheet.parent; parent != null; parent = parent.parent)
                {
                    editor.getExpandedTracks().set(parent.id, true);
                }

                editor.updateChannelsList();

                break;
            }
        }
    }


    public static void message(UIContext context, IKey title, IKey message)
    {
        if (context != null)
        {
            UIOverlay.addOverlay(context, new UIMessageOverlayPanel(title, message));
        }
    }
}
