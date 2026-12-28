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
    public enum ContainerType
    {
        WAV_PCM,
        WAV_NON_PCM,
        OGG_VORBIS,
        OGG_OPUS,
        MP4_ISO,
        WEBM_MKV,
        FLAC,
        MP3_ADTS,
        UNKNOWN
    }

    private static final int HEADER_PEEK_BYTES = 256;


    public static final String[] VIDEO_EXTENSIONS = {
        ".mp4", ".mov", ".mkv", ".webm", ".avi", ".m4v",
        ".flv", ".wmv", ".ts", ".mts", ".m2ts", ".ogv",
        ".3gp", ".mpg", ".mpeg", ".vob"
    };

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

        for (String extension : VIDEO_EXTENSIONS)
        {
            if (pathLower.endsWith(extension))
            {
                return true;
            }
        }

        return false;
    }


    public static String[] getVideoFilterPatterns()
    {
        String[] patterns = new String[VIDEO_EXTENSIONS.length];

        for (int i = 0; i < VIDEO_EXTENSIONS.length; i++)
        {
            patterns[i] = "*" + VIDEO_EXTENSIONS[i];
        }

        return patterns;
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

        byte[] header = new byte[HEADER_PEEK_BYTES];
        int headerLength = peekHeader(provider, link, header);
        ContainerType container = detectContainer(header, headerLength);

        if (container == ContainerType.WAV_PCM)
        {
            try (InputStream asset = provider.getAsset(link))
            {
                return new WaveReader().read(asset);
            }
            catch (Exception e)
            {
                Wave decoded = tryReadWithFFMpeg(provider, link);

                if (decoded != null)
                {
                    return decoded;
                }

                throw e;
            }
        }

        if (container == ContainerType.OGG_VORBIS)
        {
            try (InputStream asset = provider.getAsset(link))
            {
                return VorbisReader.read(link, asset);
            }
            catch (Exception e)
            {
                Wave decoded = tryReadWithFFMpeg(provider, link);

                if (decoded != null)
                {
                    return decoded;
                }

                throw e;
            }
        }

        return readWithFFMpeg(provider, link);
    }


    public static ContainerType detectContainer(byte[] header, int length)
    {
        if (header == null || length <= 0)
        {
            return ContainerType.UNKNOWN;
        }

        int len = Math.min(length, header.length);

        if (len >= 12 && matchesAscii(header, 0, "RIFF") && matchesAscii(header, 8, "WAVE"))
        {
            return detectWaveFormat(header, len);
        }

        if (len >= 4 && matchesAscii(header, 0, "OggS"))
        {
            if (containsBytes(header, len, new byte[] {'O', 'p', 'u', 's', 'H', 'e', 'a', 'd'}))
            {
                return ContainerType.OGG_OPUS;
            }

            if (containsBytes(header, len, new byte[] {1, 'v', 'o', 'r', 'b', 'i', 's'}))
            {
                return ContainerType.OGG_VORBIS;
            }

            return ContainerType.UNKNOWN;
        }

        if (len >= 8 && matchesAscii(header, 4, "ftyp"))
        {
            return ContainerType.MP4_ISO;
        }

        if (len >= 4 && (header[0] & 0xFF) == 0x1A && (header[1] & 0xFF) == 0x45
            && (header[2] & 0xFF) == 0xDF && (header[3] & 0xFF) == 0xA3)
        {
            return ContainerType.WEBM_MKV;
        }

        if (len >= 4 && matchesAscii(header, 0, "fLaC"))
        {
            return ContainerType.FLAC;
        }

        if (len >= 3 && matchesAscii(header, 0, "ID3"))
        {
            return ContainerType.MP3_ADTS;
        }

        if (len >= 2 && (header[0] & 0xFF) == 0xFF && (header[1] & 0xE0) == 0xE0)
        {
            return ContainerType.MP3_ADTS;
        }

        return ContainerType.UNKNOWN;
    }


    private static ContainerType detectWaveFormat(byte[] header, int len)
    {
        int offset = 12;

        while (offset + 8 <= len)
        {
            int chunkSize = (header[offset + 4] & 0xFF)
                | ((header[offset + 5] & 0xFF) << 8)
                | ((header[offset + 6] & 0xFF) << 16)
                | ((header[offset + 7] & 0xFF) << 24);

            if (matchesAscii(header, offset, "fmt "))
            {
                if (offset + 10 > len)
                {
                    return ContainerType.WAV_NON_PCM;
                }

                int audioFormat = (header[offset + 8] & 0xFF) | ((header[offset + 9] & 0xFF) << 8);

                return audioFormat == 1 || audioFormat == 3 ? ContainerType.WAV_PCM : ContainerType.WAV_NON_PCM;
            }

            if (chunkSize < 0)
            {
                break;
            }

            int paddedSize = chunkSize + (chunkSize & 1);
            int nextOffset = offset + 8 + paddedSize;

            if (nextOffset <= offset)
            {
                break;
            }

            offset = nextOffset;
        }

        return ContainerType.WAV_NON_PCM;
    }


    private static boolean matchesAscii(byte[] data, int offset, String ascii)
    {
        if (offset < 0 || offset + ascii.length() > data.length)
        {
            return false;
        }

        for (int i = 0; i < ascii.length(); i++)
        {
            if ((data[offset + i] & 0xFF) != ascii.charAt(i))
            {
                return false;
            }
        }

        return true;
    }


    private static boolean containsBytes(byte[] data, int len, byte[] needle)
    {
        if (needle.length == 0 || len < needle.length)
        {
            return false;
        }

        int limit = len - needle.length;

        for (int i = 0; i <= limit; i++)
        {
            boolean match = true;

            for (int j = 0; j < needle.length; j++)
            {
                if (data[i + j] != needle[j])
                {
                    match = false;
                    break;
                }
            }

            if (match)
            {
                return true;
            }
        }

        return false;
    }


    private static int peekHeader(AssetProvider provider, Link link, byte[] buffer)
    {
        try (InputStream asset = provider.getAsset(link))
        {
            if (asset == null)
            {
                return 0;
            }

            int total = 0;

            while (total < buffer.length)
            {
                int read = asset.read(buffer, total, buffer.length - total);

                if (read < 0)
                {
                    break;
                }

                total += read;
            }

            return total;
        }
        catch (Exception ignored)
        {
            return 0;
        }
    }


    private static Wave tryReadWithFFMpeg(AssetProvider provider, Link link)
    {
        try
        {
            return readWithFFMpeg(provider, link);
        }
        catch (Exception ignored)
        {
            return null;
        }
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
