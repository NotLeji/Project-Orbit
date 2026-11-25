package mchorse.bbs_mod.audio;

import mchorse.bbs_mod.audio.ogg.VorbisReader;
import mchorse.bbs_mod.audio.wav.WaveReader;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.FFMpegUtils;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

public class AudioReader
{
    private static final String[] AUDIO_EXTENSIONS = {
        ".wav", ".ogg", ".oga",
        ".mp3", ".m4a", ".aac", ".opus", ".wma",
        ".flac", ".aiff", ".aif", ".alac", ".weba", ".mka"
    };

    public static boolean isAudio(String pathLower)
    {
        if (pathLower == null)
        {
            return false;
        }

        for (String extension : AUDIO_EXTENSIONS)
        {
            if (pathLower.endsWith(extension))
            {
                return true;
            }
        }

        return false;
    }

    public static boolean isVideo(String pathLower)
    {
        if (pathLower == null)
        {
            return false;
        }

        return pathLower.endsWith(".mp4") || pathLower.endsWith(".mov") || pathLower.endsWith(".mkv")
            || pathLower.endsWith(".webm") || pathLower.endsWith(".avi") || pathLower.endsWith(".m4v");
    }

    public static boolean isSupported(String pathLower)
    {
        return isAudio(pathLower) || isVideo(pathLower);
    }

    public static Wave read(AssetProvider provider, Link link) throws Exception
    {
        if (provider == null || link == null)
        {
            return null;
        }

        String pathLower = link.path.toLowerCase(Locale.ROOT);

        if (!isSupported(pathLower))
        {
            return null;
        }

        if (pathLower.endsWith(".wav"))
        {
            try (InputStream asset = provider.getAsset(link))
            {
                return new WaveReader().read(asset);
            }
        }

        if (pathLower.endsWith(".ogg") || pathLower.endsWith(".oga"))
        {
            try (InputStream asset = provider.getAsset(link))
            {
                return VorbisReader.read(link, asset);
            }
            catch (Exception e)
            {
                /* Ogg containers (.oga/.ogg) can carry Opus or FLAC rather than Vorbis. */
                try
                {
                    Wave decoded = readWithFFMpeg(provider, link);

                    if (decoded != null)
                    {
                        return decoded;
                    }
                }
                catch (Exception ignored)
                {}

                throw e;
            }
        }

        return readWithFFMpeg(provider, link);
    }

    /**
     * Decode any ffmpeg-supported audio or video track as 16-bit stereo PCM at 44.1 kHz.
     * Returns null when the asset is unreachable, ffmpeg is not set up, or it has no audio.
     */
    private static Wave readWithFFMpeg(AssetProvider provider, Link link) throws Exception
    {
        File file = provider.getFile(link);
        Path tempFile = null;

        if (file == null || !file.isFile())
        {
            if (!provider.hasAsset(link))
            {
                return null;
            }

            int dot = link.path.lastIndexOf('.');
            String extension = dot > link.path.lastIndexOf('/') ? link.path.substring(dot) : ".tmp";

            tempFile = Files.createTempFile("bbs_audio_", extension);

            try (InputStream asset = provider.getAsset(link))
            {
                Files.copy(asset, tempFile, StandardCopyOption.REPLACE_EXISTING);
            }

            file = tempFile.toFile();
        }

        try
        {
            ProcessBuilder builder = new ProcessBuilder(
                FFMpegUtils.getFFMPEG(),
                "-i", file.getAbsolutePath(),
                "-vn", "-sn", "-dn",
                "-ac", "2", "-ar", "44100",
                "-acodec", "pcm_s16le", "-f", "s16le",
                "pipe:1"
            );

            builder.redirectError(ProcessBuilder.Redirect.DISCARD);

            Process process = builder.start();
            byte[] data;

            try (InputStream stream = process.getInputStream())
            {
                data = stream.readAllBytes();
            }
            finally
            {
                process.destroy();
            }

            if (data.length < 4)
            {
                return null;
            }

            return new Wave(1, 2, 44100, 16, data);
        }
        finally
        {
            if (tempFile != null)
            {
                Files.deleteIfExists(tempFile);
            }
        }
    }
}
