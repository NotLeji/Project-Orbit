package mchorse.bbs_mod.lipsync.model;

/**
 * A recognized word and its time span in seconds from the start of the audio.
 */
public record Word(String text, float start, float end)
{
    public float length()
    {
        return this.end - this.start;
    }
}
