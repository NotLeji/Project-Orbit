package mchorse.bbs_mod.lipsync.ui;

import mchorse.bbs_mod.lipsync.LipSyncController;
import mchorse.bbs_mod.lipsync.LipSyncJob;
import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.LipSyncTarget;
import mchorse.bbs_mod.lipsync.TextLipSync;
import mchorse.bbs_mod.lipsync.model.Language;
import mchorse.bbs_mod.lipsync.model.Languages;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.List;

/**
 * Attaches lip-sync context actions and progress rendering onto a replay keyframe editor instance.
 */
public class LipSyncTimeline
{
    public static void attach(UIReplaysEditor editor)
    {
        attach(editor, editor == null ? null : editor.keyframeEditor);
    }


    public static void attach(UIReplaysEditor editor, UIKeyframeEditor keyframeEditor)
    {
        if (editor == null || keyframeEditor == null)
        {
            return;
        }

        keyframeEditor.view.context((menu) ->
        {
            UIContext context = editor.getContext();
            UIKeyframeSheet sheet = context == null ? null : keyframeEditor.view.getGraph().getSheet(context.mouseY);
            List<UIKeyframeSheet> sheets = keyframeEditor.view.getGraph().getSheets();
            LipSyncTarget target = LipSyncTarget.of(sheets, sheet);

            if (target == null)
            {
                return;
            }

            LipSyncJob job = LipSyncJob.current();

            if (job != null && !job.isFinished())
            {
                if (job.channel == target.channel())
                {
                    menu.action(Icons.STOP, LipSyncKeys.CANCEL, job::cancel);
                }

                return;
            }

            Language language = Languages.current();
            String name = language == null ? "?" : language.label();

            menu.action(Icons.VOICE, LipSyncKeys.GENERATE, () -> LipSyncController.generate(editor, sheet));
            menu.action(Icons.FONT, LipSyncKeys.TEXT_GENERATE, () -> TextLipSync.open(editor, sheet));
            menu.action(Icons.GLOBE, LipSyncKeys.LANGUAGE.format(name), () -> LanguagePicker.open(context, (picked) -> {}));
        });

        keyframeEditor.add(new UIRenderable((context) -> LipSyncProgressPainter.render(context, keyframeEditor)));
    }
}
