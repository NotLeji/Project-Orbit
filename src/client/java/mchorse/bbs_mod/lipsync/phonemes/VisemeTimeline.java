package mchorse.bbs_mod.lipsync.phonemes;

import mchorse.bbs_mod.lipsync.model.Word;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Converts timed words into cleaned {@link Segment} spans and quantized {@link Key} frames.
 */
public class VisemeTimeline
{
    public static final float TPS = 20F;

    private static final float IDLE_MIN_TICKS = 3F;
    private static final float TRANSITION = 1.5F;
    private static final float HOLD_MIN = 3.5F;
    private static final float IDLE_HOLD_MIN = TRANSITION + 0.5F;
    private static final float CLOSURE_MIN = 1F;
    private static final float STEP_MIN = 1.5F;
    private static final float MIN_GAP = 0.5F;
    private static final float MIN_WORD = 0.05F;


    /**
     * Builds viseme segments from timed words and timing thresholds in ticks.
     */
    public static List<Segment> segments(List<Word> words, LetterMap map, float weakMin, float minPause, float closeDelay)
    {
        float delay = Math.max(0F, closeDelay) / TPS;
        List<Segment> segments = spell(words, map, Math.max(IDLE_MIN_TICKS, minPause) / TPS, delay);

        if (segments.isEmpty())
        {
            return segments;
        }

        absorbWeak(segments, weakMin / TPS);
        ensureClosures(segments, CLOSURE_MIN / TPS);
        absorbShort(segments, MIN_GAP / TPS);
        mergeSame(segments);
        delayClosing(segments, delay);

        return segments;
    }


    private static List<Segment> spell(List<Word> words, LetterMap map, float minPause, float closeDelay)
    {
        List<Word> sorted = new ArrayList<>(words);
        List<Segment> segments = new ArrayList<>();
        Viseme last = Viseme.IDLE;
        float lastEnd = 0F;

        sorted.sort(Comparator.comparingDouble(Word::start));

        for (Word word : sorted)
        {
            int[] letters = map.letters(word.text());

            if (letters.length == 0)
            {
                continue;
            }

            float start = Math.max(word.start(), lastEnd);
            float end = Math.max(word.end(), start + MIN_WORD);

            if (!segments.isEmpty())
            {
                float gap = start - lastEnd;

                if (gap >= minPause && gap - closeDelay >= IDLE_MIN_TICKS / TPS)
                {
                    segments.add(new Segment(Viseme.IDLE, lastEnd, start));
                }
                else if (gap > 0F)
                {
                    int index = segments.size() - 1;

                    segments.set(index, segments.get(index).to(start));
                }
            }

            float total = 0F;

            for (int letter : letters)
            {
                total += map.weight(letter);
            }

            float cursor = start;

            for (int letter : letters)
            {
                float length = (end - start) * map.weight(letter) / total;
                Viseme viseme = map.viseme(letter);

                if (viseme == null)
                {
                    viseme = last;
                }

                last = viseme;
                segments.add(new Segment(viseme, cursor, cursor + length));
                cursor += length;
            }

            lastEnd = end;
        }

        return segments;
    }


    private static void absorbWeak(List<Segment> segments, float weakMin)
    {
        for (int i = 0; i < segments.size(); )
        {
            Segment segment = segments.get(i);

            if (!segment.viseme().isWeak() || segment.length() >= weakMin)
            {
                i++;

                continue;
            }

            Segment next = i + 1 < segments.size() ? segments.get(i + 1) : null;
            Segment prev = i > 0 ? segments.get(i - 1) : null;

            if (next != null && next.viseme() != Viseme.IDLE)
            {
                segments.set(i + 1, next.from(segment.start()));
            }
            else if (prev != null)
            {
                segments.set(i - 1, prev.to(segment.end()));
            }
            else if (next != null)
            {
                segments.set(i + 1, next.from(segment.start()));
            }
            else
            {
                i++;

                continue;
            }

            segments.remove(i);
        }
    }


    private static void ensureClosures(List<Segment> segments, float closureMin)
    {
        for (int i = 0; i < segments.size(); i++)
        {
            Segment segment = segments.get(i);

            if (!segment.viseme().isClosure() || segment.length() >= closureMin)
            {
                continue;
            }

            float needed = closureMin - segment.length();
            Segment next = i + 1 < segments.size() ? segments.get(i + 1) : null;
            Segment prev = i > 0 ? segments.get(i - 1) : null;

            if (next != null && next.length() - needed >= closureMin)
            {
                segments.set(i + 1, next.from(next.start() + needed));
                segments.set(i, segment.to(segment.end() + needed));
            }
            else if (prev != null && prev.length() - needed >= closureMin)
            {
                segments.set(i - 1, prev.to(prev.end() - needed));
                segments.set(i, segment.from(segment.start() - needed));
            }
        }
    }


    private static void absorbShort(List<Segment> segments, float min)
    {
        for (int i = 0; i < segments.size() && segments.size() > 1; )
        {
            Segment segment = segments.get(i);

            if (segment.length() >= min)
            {
                i++;

                continue;
            }

            Segment next = i + 1 < segments.size() ? segments.get(i + 1) : null;
            Segment prev = i > 0 ? segments.get(i - 1) : null;

            if (next != null && (prev == null || next.length() >= prev.length()))
            {
                segments.set(i + 1, next.from(segment.start()));
            }
            else
            {
                segments.set(i - 1, prev.to(segment.end()));
            }

            segments.remove(i);
        }
    }


    private static void delayClosing(List<Segment> segments, float delay)
    {
        if (delay <= 0F)
        {
            return;
        }

        for (int i = 1; i < segments.size(); i++)
        {
            Segment idle = segments.get(i);

            if (idle.viseme() != Viseme.IDLE)
            {
                continue;
            }

            float shift = Math.min(delay, idle.length() - IDLE_MIN_TICKS / TPS);

            if (shift > 0F)
            {
                segments.set(i - 1, segments.get(i - 1).to(idle.start() + shift));
                segments.set(i, idle.from(idle.start() + shift));
            }
        }

        int last = segments.size() - 1;
        Segment tail = segments.get(last);

        if (tail.viseme() != Viseme.IDLE)
        {
            segments.set(last, tail.to(tail.end() + delay));
        }
    }


    private static void mergeSame(List<Segment> segments)
    {
        for (int i = segments.size() - 1; i > 0; i--)
        {
            Segment a = segments.get(i - 1);
            Segment b = segments.get(i);

            if (a.viseme() == b.viseme())
            {
                segments.set(i - 1, a.to(b.end()));
                segments.remove(i);
            }
        }
    }


    /**
     * Generates eased keyframes with hold frames for smooth pose rigs.
     */
    public static List<Key> keys(List<Segment> segments, int clipTick, int clipDuration, float anticipation)
    {
        List<Key> keys = new ArrayList<>();

        if (segments.isEmpty())
        {
            return keys;
        }

        float first = clipTick;
        float last = clipTick + clipDuration - MIN_GAP;
        Segment head = segments.get(0);

        if (head.viseme() != Viseme.IDLE)
        {
            float speech = clipTick + head.start() * TPS - anticipation;

            if (speech - clipTick > TRANSITION)
            {
                add(keys, Viseme.IDLE, clipTick, false, first, last);

                if (speech - clipTick >= IDLE_HOLD_MIN)
                {
                    add(keys, Viseme.IDLE, speech - TRANSITION, true, first, last);
                }
            }
        }

        for (Segment segment : segments)
        {
            float start = clipTick + segment.start() * TPS - anticipation;
            float end = clipTick + segment.end() * TPS - anticipation;
            float holdMin = segment.viseme() == Viseme.IDLE ? IDLE_HOLD_MIN : HOLD_MIN;

            add(keys, segment.viseme(), start, false, first, last);

            if (end - start >= holdMin)
            {
                add(keys, segment.viseme(), end - TRANSITION, true, first, last);
            }
        }

        Segment tail = segments.get(segments.size() - 1);

        if (tail.viseme() != Viseme.IDLE)
        {
            add(keys, Viseme.IDLE, clipTick + tail.end() * TPS - anticipation, false, first, last);
        }

        return keys;
    }


    /**
     * Generates stepped keyframes without holds for texture swaps or constant pose curves.
     */
    public static List<Key> steps(List<Segment> segments, int clipTick, int clipDuration, float anticipation)
    {
        List<Key> keys = new ArrayList<>();

        if (segments.isEmpty())
        {
            return keys;
        }

        List<Segment> merged = new ArrayList<>(segments);

        absorbFlashes(merged, STEP_MIN / TPS);
        mergeSame(merged);

        float first = clipTick;
        float last = clipTick + clipDuration - MIN_GAP;
        Segment head = merged.get(0);

        if (head.viseme() != Viseme.IDLE && clipTick + head.start() * TPS - anticipation >= clipTick + MIN_GAP)
        {
            add(keys, Viseme.IDLE, clipTick, false, first, last);
        }

        for (Segment segment : merged)
        {
            add(keys, segment.viseme(), clipTick + segment.start() * TPS - anticipation, false, first, last);
        }

        Segment tail = merged.get(merged.size() - 1);

        if (tail.viseme() != Viseme.IDLE)
        {
            add(keys, Viseme.IDLE, clipTick + tail.end() * TPS - anticipation, false, first, last);
        }

        return keys;
    }


    private static void absorbFlashes(List<Segment> segments, float min)
    {
        for (int i = 0; i < segments.size(); )
        {
            Segment segment = segments.get(i);
            boolean closure = segment.viseme().isClosure() && segment.length() >= CLOSURE_MIN / TPS - 0.0001F;

            if (segment.viseme() == Viseme.IDLE || closure || segment.length() >= min - 0.0001F)
            {
                i++;

                continue;
            }

            Segment prev = i > 0 && isOpen(segments.get(i - 1)) ? segments.get(i - 1) : null;
            Segment next = i + 1 < segments.size() && isOpen(segments.get(i + 1)) ? segments.get(i + 1) : null;

            if (next != null && (prev == null || next.length() >= prev.length()))
            {
                segments.set(i + 1, next.from(segment.start()));
            }
            else if (prev != null)
            {
                segments.set(i - 1, prev.to(segment.end()));
            }
            else
            {
                i++;

                continue;
            }

            segments.remove(i);
        }
    }


    private static boolean isOpen(Segment segment)
    {
        return segment.viseme() != Viseme.IDLE && !segment.viseme().isClosure();
    }


    private static void add(List<Key> keys, Viseme viseme, float tick, boolean hold, float first, float last)
    {
        tick = Math.round(Math.max(first, Math.min(last, tick)) * 4F) / 4F;

        if (!keys.isEmpty())
        {
            Key previous = keys.get(keys.size() - 1);

            if (previous.viseme() == viseme && !hold)
            {
                return;
            }

            if (tick - previous.tick() < MIN_GAP)
            {
                if (hold)
                {
                    return;
                }

                keys.remove(keys.size() - 1);
                tick = previous.tick();
            }
        }

        keys.add(new Key(viseme, tick, hold));
    }


    public static boolean hasSpeech(List<Segment> segments)
    {
        for (Segment segment : segments)
        {
            if (segment.viseme() != Viseme.IDLE)
            {
                return true;
            }
        }

        return false;
    }


    public record Segment(Viseme viseme, float start, float end)
    {
        public float length()
        {
            return this.end - this.start;
        }


        Segment from(float start)
        {
            return new Segment(this.viseme, start, this.end);
        }


        Segment to(float end)
        {
            return new Segment(this.viseme, this.start, end);
        }
    }


    public record Key(Viseme viseme, float tick, boolean hold)
    {}
}
