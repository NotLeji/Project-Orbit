package mchorse.bbs_mod.pov.recording;

import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Thread-scoped recording range {@code [start, end]} honored by {@link KeyframeChannel#copyOver}
 * during partial {@code onMark} ({@code "Outside"}) re-recording so keyframes outside the
 * active take remain untouched.
 */
public final class ActiveRecordingRange
{
    /**
     * Activates range slicing for {@code [start, end]}.
     */
    public static void set(int start, int end)
    {
        KeyframeChannel.setActiveRecordingRange(start, end);
    }


    /**
     * Clears any active recording range.
     */
    public static void clear()
    {
        KeyframeChannel.clearActiveRecordingRange();
    }


    /**
     * Returns the active recording range {@code [start, end]}, or {@code null} if inactive.
     */
    public static int[] get()
    {
        return KeyframeChannel.getActiveRecordingRange();
    }


    /**
     * Returns whether a recording range is currently active.
     */
    public static boolean isActive()
    {
        return get() != null;
    }


    private ActiveRecordingRange()
    {}
}
