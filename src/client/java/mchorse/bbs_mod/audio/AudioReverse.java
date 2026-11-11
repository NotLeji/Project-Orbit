package mchorse.bbs_mod.audio;

import mchorse.bbs_mod.camera.clips.misc.AudioClip;

/**
 * The two sample-level passes a clip's mix can need: a volume curve drawn into the samples, and
 * playing the media backwards.
 *
 * <p>Both work on a copy — a {@link Wave} that was read for one clip is shared with the waveform
 * drawing and with the next export, and neither may see scaled or swapped samples.</p>
 */
public final class AudioReverse
{
    /**
     * A copy of the wave with the clip's volume automation baked into 16-bit samples. The mix then
     * runs at gain 1, so the curve is what the samples follow. Other sample formats are left to
     * the flat gain: scaling them blind would corrupt the data.
     */
    public static Wave withVolumeCurve(Wave wave, AudioClip clip)
    {
        if (wave == null || wave.data == null || wave.bitsPerSample != 16 || wave.blockAlign <= 0)
        {
            return wave;
        }

        Wave work = copy(wave);
        byte[] data = work.data;
        int frame = work.blockAlign;
        int frames = data.length / frame;
        int duration = clip.duration.get();

        for (int f = 0; f < frames; f++)
        {
            float tick = f * 20F / work.sampleRate;
            float gain = Math.max(0F, clip.volume.get() * clip.envelope.factorEnabled(duration, tick));

            for (int channel = 0; channel < work.numChannels; channel++)
            {
                int i = f * frame + channel * 2;
                short sample = (short) ((data[i] & 0xFF) | (data[i + 1] << 8));
                int scaled = Math.max(-32768, Math.min(32767, Math.round(sample * gain)));

                data[i] = (byte) (scaled & 0xFF);
                data[i + 1] = (byte) ((scaled >> 8) & 0xFF);
            }
        }

        return work;
    }

    /** A copy of the wave with its frames in the opposite order, channels kept together. */
    public static Wave reversed(Wave wave)
    {
        if (wave == null || wave.data == null || wave.blockAlign <= 0)
        {
            return wave;
        }

        Wave work = copy(wave);
        byte[] data = work.data;
        int frame = work.blockAlign;
        int frames = data.length / frame;
        byte[] swap = new byte[frame];

        for (int i = 0; i < frames / 2; i++)
        {
            int left = i * frame;
            int right = (frames - 1 - i) * frame;

            System.arraycopy(data, left, swap, 0, frame);
            System.arraycopy(data, right, data, left, frame);
            System.arraycopy(swap, 0, data, right, frame);
        }

        return work;
    }

    private static Wave copy(Wave wave)
    {
        return new Wave(
            wave.audioFormat,
            wave.numChannels,
            wave.sampleRate,
            wave.byteRate,
            wave.blockAlign,
            wave.bitsPerSample,
            wave.data.clone()
        );
    }

    private AudioReverse()
    {}
}
