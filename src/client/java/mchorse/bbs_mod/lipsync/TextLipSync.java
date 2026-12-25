package mchorse.bbs_mod.lipsync;

import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.lipsync.bake.KeyframeBaker;
import mchorse.bbs_mod.lipsync.bake.MouthRig;
import mchorse.bbs_mod.lipsync.model.Language;
import mchorse.bbs_mod.lipsync.model.Languages;
import mchorse.bbs_mod.lipsync.model.Word;
import mchorse.bbs_mod.lipsync.phonemes.LetterMap;
import mchorse.bbs_mod.lipsync.phonemes.TextSpeech;
import mchorse.bbs_mod.lipsync.phonemes.VisemeTimeline;
import mchorse.bbs_mod.lipsync.ui.UITextLipSyncOverlayPanel;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.replays.UICharactersEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Offline text-to-lip-sync generator converting typed lines into timed viseme keyframes.
 */
public class TextLipSync
{
    public static String lastText = "";

    private static WeakReference<KeyframeChannel> lastChannel = new WeakReference<>(null);
    private static int lastTick;
    private static int lastTicks;


    public static void open(UICharactersEditor editor, UIKeyframeSheet sheet)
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

        UIOverlay.addOverlay(context, new UITextLipSyncOverlayPanel((plan) ->
        {
            if (!LipSyncJob.isBusy() && plan.hasSpeech())
            {
                bake(editor, panel, replay, target.channel(), rig, panel.getCursor(), plan);
            }
        }));
    }


    public static Plan plan(String text, float speed, Tables tables)
    {
        return plan(text, speed, tables, null);
    }


    public static Plan plan(String text, float speed, Tables tables, String preferredLanguage)
    {
        LetterMap map = tables.forText(text, preferredLanguage);

        if (map == null)
        {
            return new Plan(List.of(), 0);
        }

        List<Word> words = TextSpeech.words(text, map, speed);
        List<VisemeTimeline.Segment> segments = VisemeTimeline.segments(
            words,
            map,
            LipSyncSettings.minHold(),
            LipSyncSettings.minPause(),
            LipSyncSettings.closeDelay()
        );
        int ticks = segments.isEmpty() ? 0 : (int) Math.ceil(segments.get(segments.size() - 1).end() * VisemeTimeline.TPS) + 1;

        return new Plan(segments, ticks);
    }


    /**
     * Bakes a text {@link Plan} directly onto {@code replay}/{@code channel} at {@code tick} and returns keyframe count.
     */
    @SuppressWarnings("unchecked")
    public static int bakePlan(Character replay, KeyframeChannel channel, MouthRig rig, int tick, Plan plan)
    {
        boolean stepped = !rig.isSmooth() || LipSyncSettings.keyframeCurve() == LipSyncSettings.CURVE_CONSTANT;
        List<VisemeTimeline.Key> keys = stepped
            ? VisemeTimeline.steps(plan.segments(), tick, plan.ticks(), 0F)
            : VisemeTimeline.keys(plan.segments(), tick, plan.ticks(), 0F);
        int range = lastChannel.get() == channel && lastTick == tick ? Math.max(plan.ticks(), lastTicks) : plan.ticks();
        int written = KeyframeBaker.bake(replay, channel, rig, keys, tick, range);

        lastChannel = new WeakReference<>(channel);
        lastTick = tick;
        lastTicks = plan.ticks();

        return written;
    }


    @SuppressWarnings("unchecked")
    private static void bake(UICharactersEditor editor, UIProjectPanel panel, Character replay, KeyframeChannel channel, MouthRig rig, int tick, Plan plan)
    {
        bakePlan(replay, channel, rig, tick, plan);
        LipSyncController.expandTrackParents(editor, channel);
        panel.getUndoHandler().getUndoManager().markLastUndoNoMerging();
        editor.updateChannelsList();
    }


    public record Plan(List<VisemeTimeline.Segment> segments, int ticks)
    {
        public boolean hasSpeech()
        {
            return VisemeTimeline.hasSpeech(this.segments);
        }
    }


    public static class Tables
    {
        private static final float ENOUGH = 0.8F;

        private final Map<String, LetterMap> loaded = new HashMap<>();


        public LetterMap forText(String text)
        {
            return this.forText(text, null);
        }


        public LetterMap forText(String text, String preferredCode)
        {
            Language preferred = preferredCode == null || preferredCode.isBlank() || Language.AUTO_CODE.equalsIgnoreCase(preferredCode)
                ? null
                : Languages.byCode(preferredCode);
            Language current = preferred != null ? preferred : Languages.current();

            if (current != null && (current.isAuto() || current.letters() == null || current.letters().isBlank()))
            {
                current = Languages.detect();
            }

            if (current == null || current.letters() == null || current.letters().isBlank())
            {
                current = Languages.byCode(Languages.FALLBACK);
            }

            LetterMap best = current == null || current.letters().isBlank() ? null : this.get(current.letters());
            float bestCoverage = best == null ? 0F : TextSpeech.coverage(text, best);

            if (bestCoverage >= ENOUGH)
            {
                return best;
            }

            for (Language language : Languages.all())
            {
                if (language.letters() == null || language.letters().isBlank())
                {
                    continue;
                }

                LetterMap map = this.get(language.letters());
                float coverage = map == null ? 0F : TextSpeech.coverage(text, map);

                if (coverage > bestCoverage)
                {
                    best = map;
                    bestCoverage = coverage;
                }
            }

            return best;
        }


        private LetterMap get(String id)
        {
            if (!this.loaded.containsKey(id))
            {
                LetterMap map = null;

                try
                {
                    map = LetterMap.load(id);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                this.loaded.put(id, map);
            }

            return this.loaded.get(id);
        }
    }
}
