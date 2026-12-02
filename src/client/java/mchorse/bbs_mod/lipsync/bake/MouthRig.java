package mchorse.bbs_mod.lipsync.bake;

import mchorse.bbs_mod.lipsync.phonemes.Viseme;

/**
 * Provides mouth shape values (pose or texture link) for every {@link Viseme}.
 */
public interface MouthRig <T>
{
    boolean isUsable();


    T value(Viseme viseme);


    boolean isSmooth();


    String source();


    default int mappedCount()
    {
        int count = 0;

        for (Viseme viseme : Viseme.values())
        {
            if (this.value(viseme) != null)
            {
                count++;
            }
        }

        return count;
    }
}
