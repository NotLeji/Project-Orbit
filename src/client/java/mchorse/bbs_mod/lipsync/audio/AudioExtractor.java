package mchorse.bbs_mod.lipsync.audio;

import mchorse.bbs_mod.audio.AudioReader;
import mchorse.bbs_mod.audio.Wave;
import mchorse.bbs_mod.lipsync.Bundled;
import mchorse.bbs_mod.lipsync.LipSyncException;
import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.model.WhisperRecognizer;
import mchorse.bbs_mod.resources.Link;

/**
 * Extracts and resamples film audio clips to 16 kHz mono float samples for Whisper.
 */
public class AudioExtractor
{
    /**
     * Reads {@code link} via BBS's asset provider and extracts {@code [offsetTicks, offsetTicks + durationTicks)}.
     */
    public static float[] extract(Link link, int offsetTicks, int durationTicks) throws LipSyncException
    {
        Wave wave;

        try
        {
            wave = AudioReader.read(Bundled.provider(), link);
        }
        catch (Exception e)
        {
            throw new LipSyncException(LipSyncKeys.ERROR_AUDIO_UNREADABLE.format(String.valueOf(link)), e);
        }

        if (wave == null || wave.data == null)
        {
            throw new LipSyncException(LipSyncKeys.ERROR_AUDIO_UNREADABLE.format(String.valueOf(link)), null);
        }

        return resample(wave, offsetTicks, durationTicks);
    }


    /**
     * Resamples a {@link Wave} into 16 kHz mono samples in [-1, 1] for the requested tick range.
     */
    public static float[] resample(Wave wave, int offsetTicks, int durationTicks) throws LipSyncException
    {
        if (wave == null || wave.data == null)
        {
            throw new LipSyncException(LipSyncKeys.ERROR_AUDIO_UNREADABLE.format("null"), null);
        }

        if (wave.getBytesPerSample() != 2)
        {
            wave = wave.convertTo16();
        }

        if (wave.getBytesPerSample() != 2)
        {
            throw new LipSyncException(LipSyncKeys.ERROR_AUDIO_UNREADABLE.format("PCM16"), null);
        }

        int channels = Math.max(1, wave.numChannels);
        int sourceRate = wave.sampleRate;
        int frames = wave.data.length / (2 * channels);
        float[] mono = new float[frames];

        for (int f = 0; f < frames; f++)
        {
            int sum = 0;

            for (int c = 0; c < channels; c++)
            {
                int i = (f * channels + c) * 2;

                sum += (short) ((wave.data[i] & 0xff) | (wave.data[i + 1] << 8));
            }

            mono[f] = sum / (float) channels / 32768F;
        }

        int outRate = WhisperRecognizer.SAMPLE_RATE;

        if (sourceRate > outRate)
        {
            mono = lowPass(mono, 0.45F * outRate / sourceRate);
        }

        double from = offsetTicks / 20D;
        double seconds = Math.max(0D, durationTicks / 20D);
        int outLength = (int) Math.round(seconds * outRate);
        float[] out = new float[outLength];

        for (int i = 0; i < outLength; i++)
        {
            double t = from + i / (double) outRate;
            double position = t * sourceRate;

            if (position < 0D || position >= frames - 1)
            {
                continue;
            }

            int index = (int) position;
            float fraction = (float) (position - index);

            out[i] = mono[index] + (mono[index + 1] - mono[index]) * fraction;
        }

        return out;
    }


    private static float[] lowPass(float[] in, float cutoff)
    {
        int taps = 33;
        int middle = taps / 2;
        float[] kernel = new float[taps];
        double sum = 0D;

        for (int i = 0; i < taps; i++)
        {
            int n = i - middle;
            double sinc = n == 0 ? 2D * cutoff : Math.sin(2D * Math.PI * cutoff * n) / (Math.PI * n);
            double hamming = 0.54D - 0.46D * Math.cos(2D * Math.PI * i / (taps - 1));

            kernel[i] = (float) (sinc * hamming);
            sum += kernel[i];
        }

        for (int i = 0; i < taps; i++)
        {
            kernel[i] /= (float) sum;
        }

        float[] out = new float[in.length];

        for (int i = 0; i < in.length; i++)
        {
            float acc = 0F;

            for (int j = 0; j < taps; j++)
            {
                int index = i + j - middle;

                if (index >= 0 && index < in.length)
                {
                    acc += kernel[j] * in[index];
                }
            }

            out[i] = acc;
        }

        return out;
    }
}
