package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.lipsync.model.Word;

import java.util.ArrayList;
import java.util.List;

/**
 * Groups timestamped Whisper {@link Word}s into timeline subtitle cues and builds {@link SubtitleClip}s.
 */
public final class SubtitleSpeechGrouper
{
    public static final int MIN_DURATION_TICKS = 2;


    /**
     * Groups recognized words into sequential, non-overlapping subtitle cues anchored at {@code audioStartTick}.
     */
    public static List<Cue> group(List<Word> words, int audioStartTick, int maxWordsPerCue, float maxPauseSeconds)
    {
        List<Cue> cues = new ArrayList<>();

        if (words == null || words.isEmpty())
        {
            return cues;
        }

        int maxWords = Math.max(1, maxWordsPerCue);
        float maxPause = Math.max(0.05F, maxPauseSeconds);

        List<Word> bucket = new ArrayList<>();

        for (Word word : words)
        {
            if (word == null || word.text() == null || word.text().trim().isEmpty())
            {
                continue;
            }

            if (!bucket.isEmpty())
            {
                Word prev = bucket.get(bucket.size() - 1);
                float gap = word.start() - prev.end();
                boolean reachedLimit = bucket.size() >= maxWords;
                boolean paused = gap > maxPause;
                boolean endedSentence = maxWords > 1 && endsSentence(prev.text());

                if (reachedLimit || paused || endedSentence)
                {
                    flushBucket(bucket, audioStartTick, cues);
                }
            }

            bucket.add(word);
        }

        if (!bucket.isEmpty())
        {
            flushBucket(bucket, audioStartTick, cues);
        }

        return clampOverlaps(cues);
    }


    /**
     * Creates a {@link SubtitleClip} for {@code cue}, optionally copying visual style and effects from {@code template}.
     */
    public static SubtitleClip createSubtitleClip(Cue cue, int layer, SubtitleClip template)
    {
        SubtitleClip clip = new SubtitleClip();

        if (template != null)
        {
            clip.fromData(template.toData());
        }

        clip.title.set(cue.text());
        clip.tick.set(cue.tick());
        clip.duration.set(Math.max(MIN_DURATION_TICKS, cue.duration()));
        clip.layer.set(Math.max(0, layer));
        clip.enabled.set(true);

        return clip;
    }


    private static void flushBucket(List<Word> bucket, int audioStartTick, List<Cue> out)
    {
        StringBuilder text = new StringBuilder();

        for (int i = 0; i < bucket.size(); i++)
        {
            String token = bucket.get(i).text().trim();

            if (token.isEmpty())
            {
                continue;
            }

            if (text.length() > 0 && !isLeadingPunctuation(token))
            {
                text.append(' ');
            }

            text.append(token);
        }

        if (text.length() > 0)
        {
            float startSec = bucket.get(0).start();
            float endSec = bucket.get(bucket.size() - 1).end();
            int startTick = Math.max(0, audioStartTick + Math.round(startSec * 20F));
            int endTick = Math.max(startTick + MIN_DURATION_TICKS, audioStartTick + Math.round(endSec * 20F));

            out.add(new Cue(text.toString(), startTick, endTick - startTick));
        }

        bucket.clear();
    }


    private static List<Cue> clampOverlaps(List<Cue> cues)
    {
        if (cues.size() <= 1)
        {
            return cues;
        }

        List<Cue> fixed = new ArrayList<>(cues.size());

        for (int i = 0; i < cues.size(); i++)
        {
            Cue current = cues.get(i);
            int duration = Math.max(MIN_DURATION_TICKS, current.duration());

            if (i + 1 < cues.size())
            {
                int nextTick = cues.get(i + 1).tick();

                if (nextTick > current.tick() && current.tick() + duration > nextTick)
                {
                    duration = Math.max(1, nextTick - current.tick());
                }
            }

            fixed.add(new Cue(current.text(), current.tick(), duration));
        }

        return fixed;
    }


    private static boolean endsSentence(String token)
    {
        String trimmed = token.trim();

        if (trimmed.isEmpty())
        {
            return false;
        }

        char last = trimmed.charAt(trimmed.length() - 1);

        return last == '.' || last == '!' || last == '?';
    }


    private static boolean isLeadingPunctuation(String token)
    {
        char first = token.charAt(0);

        return first == ',' || first == '.' || first == '!' || first == '?' || first == ';' || first == ':';
    }


    private SubtitleSpeechGrouper()
    {}


    /**
     * A single grouped subtitle segment in timeline ticks.
     */
    public record Cue(String text, int tick, int duration)
    {}
}
