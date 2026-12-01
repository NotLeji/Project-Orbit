package mchorse.bbs_mod.lipsync.phonemes;

import mchorse.bbs_mod.lipsync.model.Word;

import java.util.ArrayList;
import java.util.List;

/**
 * Converts typed text and punctuation into timed {@link Word} tokens for offline lip sync.
 */
public class TextSpeech
{
    public static final float SECONDS_PER_WEIGHT = 0.085F;
    public static final float MIN_SPEED = 0.5F;
    public static final float MAX_SPEED = 2F;

    private static final float LEAD_IN = 1.75F / VisemeTimeline.TPS;
    private static final float CLAUSE_PAUSE = 0.3F;
    private static final float SENTENCE_PAUSE = 0.6F;

    private static final String SENTENCE_END = ".!?…";
    private static final String CLAUSE_END = ",;:—–";
    private static final String TRAILING = "\"'»)]}“”’";


    /**
     * Generates synthetic timed words for {@code text} at the given relative speaking speed.
     */
    public static List<Word> words(String text, LetterMap map, float speed)
    {
        List<Entry> entries = new ArrayList<>();

        for (String line : text.split("\n"))
        {
            for (String token : line.trim().split("\\s+"))
            {
                String word = clean(token);
                float pause = pauseAfter(token);
                float weight = 0F;

                for (int letter : map.letters(word))
                {
                    weight += map.weight(letter);
                }

                if (weight > 0F)
                {
                    entries.add(new Entry(word, weight, pause));
                }
                else if (!entries.isEmpty())
                {
                    entries.set(entries.size() - 1, entries.get(entries.size() - 1).pause(pause));
                }
            }

            if (!entries.isEmpty())
            {
                entries.set(entries.size() - 1, entries.get(entries.size() - 1).pause(SENTENCE_PAUSE));
            }
        }

        List<Word> words = new ArrayList<>();
        float secondsPerWeight = SECONDS_PER_WEIGHT / clampSpeed(speed);
        float cursor = LEAD_IN;

        for (Entry entry : entries)
        {
            float end = cursor + entry.weight() * secondsPerWeight;

            words.add(new Word(entry.text(), cursor, end));
            cursor = end + entry.pause();
        }

        return words;
    }


    /**
     * Returns the fraction (0..1) of {@code text} letters recognized by {@code map}.
     */
    public static float coverage(String text, LetterMap map)
    {
        int total = 0;
        int known = 0;

        for (String token : text.split("\\s+"))
        {
            for (int letter : map.letters(clean(token)))
            {
                total++;

                if (map.viseme(letter) != null)
                {
                    known++;
                }
            }
        }

        return total == 0 ? 0F : known / (float) total;
    }


    public static float clampSpeed(float speed)
    {
        return Math.max(MIN_SPEED, Math.min(MAX_SPEED, speed));
    }


    private static String clean(String token)
    {
        int start = 0;

        while (start < token.length() && !Character.isLetterOrDigit(token.charAt(start)))
        {
            start++;
        }

        return token.substring(start);
    }


    private static float pauseAfter(String token)
    {
        int end = token.length();

        while (end > 0 && TRAILING.indexOf(token.charAt(end - 1)) >= 0)
        {
            end--;
        }

        if (end == 0)
        {
            return 0F;
        }

        char last = token.charAt(end - 1);

        if (SENTENCE_END.indexOf(last) >= 0)
        {
            return SENTENCE_PAUSE;
        }

        return CLAUSE_END.indexOf(last) >= 0 ? CLAUSE_PAUSE : 0F;
    }


    private record Entry(String text, float weight, float pause)
    {
        Entry pause(float pause)
        {
            return new Entry(this.text, this.weight, Math.max(this.pause, pause));
        }
    }
}
