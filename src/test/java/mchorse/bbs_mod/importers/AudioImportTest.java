package mchorse.bbs_mod.importers;

import mchorse.bbs_mod.audio.AudioReader;
import mchorse.bbs_mod.importers.types.CopyAudioImporter;
import mchorse.bbs_mod.importers.types.CopyVideoImporter;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.importers.types.ToWAVImporter;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.packs.FileSourcePack;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Which importer claims a dropped audio file, without starting Minecraft. Pins the extension
 * tables the registry is built from: a format nobody claims is a file the player silently cannot
 * import, and a format copied without a transcoder has to be one the game can read.
 */
public class AudioImportTest
{
    private static int failures;


    public static void main(String[] args)
    {
        CopyAudioImporter copy = new CopyAudioImporter();
        ToWAVImporter mpeg = new ToWAVImporter(IKey.constant("mpeg"), Importers.MPEG_AUDIO);
        ToWAVImporter flac = new ToWAVImporter(IKey.constant("flac"), Importers.FLAC_AUDIO);
        ToWAVImporter aiff = new ToWAVImporter(IKey.constant("aiff"), Importers.AIFF_AUDIO);

        for (String extension : CopyAudioImporter.EXTENSIONS)
        {
            check(copy.canImport(context(extension)), extension + " is copied");
            check(!copy.needsFFMpeg(), extension + " imports without ffmpeg");
            check(AudioReader.isSupported(("audio/test" + extension).toLowerCase(Locale.ROOT)), extension + " is listed and readable");
        }

        for (String extension : Importers.MPEG_AUDIO)
        {
            check(mpeg.canImport(context(extension)), extension + " is transcoded");
            check(AudioReader.isSupported(("audio/test" + extension).toLowerCase(Locale.ROOT)), extension + " is listed and readable");
        }

        for (String extension : Importers.FLAC_AUDIO)
        {
            check(flac.canImport(context(extension)), extension + " is transcoded");
            check(AudioReader.isSupported(("audio/test" + extension).toLowerCase(Locale.ROOT)), extension + " is listed and readable");
        }

        for (String extension : Importers.AIFF_AUDIO)
        {
            check(aiff.canImport(context(extension)), extension + " is transcoded");
            check(AudioReader.isSupported(("audio/test" + extension).toLowerCase(Locale.ROOT)), extension + " is listed and readable");
        }

        check(mpeg.needsFFMpeg() && flac.needsFFMpeg() && aiff.needsFFMpeg(), "transcoders ask for ffmpeg");
        check(!copy.canImport(context(".wma")), "wma is not copied blindly");
        check(copy.canImport(context(".opus")), ".opus is copied natively without forcing WAV");
        check(copy.canImport(context(".aac")), ".aac is copied natively without forcing WAV");
        check(!mpeg.canImport(context(".txt")), "an unrelated file is not claimed");
        check(!copy.canImport(context(".wav", ".wma")), "a mixed drop with unsupported format is not copied blindly");
        check(!AudioReader.isSupported("audio/readme.txt"), "text files are not listed as audio");
        check(!AudioReader.isSupported("audio/cover.png"), "image files are not listed as audio");
        check(AudioReader.isSupported("audio/TRACK.MP3".toLowerCase(Locale.ROOT)), "uppercase audio extension is supported");

        checkVideoAndClipboardImport();
        checkContainerSniffing();
        checkFileSourcePack();

        if (failures > 0)
        {
            throw new AssertionError(failures + " audio import checks failed");
        }

        System.out.println("AudioImportTest: all checks passed!");
    }


    private static void checkVideoAndClipboardImport()
    {
        CopyVideoImporter video = new CopyVideoImporter();

        for (String extension : CopyVideoImporter.EXTENSIONS)
        {
            check(video.canImport(context(extension)), extension + " is claimed by video importer");
            check(!video.needsFFMpeg(), extension + " imports without ffmpeg");
        }

        check(video.canImport(context(".mp4")), "mp4 is claimed by video importer rather than forced to WAV");
        check(!ImporterUtils.checkFileExtension(Collections.emptyList(), ".png"), "empty drop list is never claimed");

        File tempDir = null;

        try
        {
            tempDir = Files.createTempDirectory("bbs-import-test").toFile();

            File spaced = new File(tempDir, "my clip.png");
            File audio = new File(tempDir, "track.ogg");
            File dest = new File(tempDir, "dest");

            Files.writeString(spaced.toPath(), "png");
            Files.writeString(audio.toPath(), "ogg");

            String uriList = "# comment\r\n" + "file://" + spaced.getAbsolutePath().replace(" ", "%20") + "\r\n" + audio.toURI() + "\r\n" + spaced.toURI() + "\r\nfile:///nonexistent/missing.png";
            List<File> parsedUris = ImporterUtils.parseClipboardFiles(uriList);

            check(parsedUris.size() == 2 && parsedUris.get(0).equals(spaced) && parsedUris.get(1).equals(audio), "text/uri-list parses spaced URIs, ignores comments, deduplicates, and filters missing files");

            String gnomeCopied = "copy\n" + spaced.toURI() + "\n\"" + audio.getAbsolutePath() + "\"\n'" + tempDir.getAbsolutePath() + "'";
            List<File> parsedGnome = ImporterUtils.parseClipboardFiles(gnomeCopied);

            check(parsedGnome.size() == 2 && parsedGnome.get(0).equals(spaced) && parsedGnome.get(1).equals(audio), "x-special/gnome-copied-files parses copy header, quoted paths, and ignores directories");

            List<File> firstCopy = ImporterUtils.copyFiles(Collections.singletonList(audio), dest);
            List<File> secondCopy = ImporterUtils.copyFiles(Collections.singletonList(audio), dest);

            check(firstCopy.size() == 1 && firstCopy.get(0).getName().equals("track.ogg"), "copyFiles preserves filename on first import");
            check(secondCopy.size() == 1 && !secondCopy.get(0).getName().equals("track.ogg") && secondCopy.get(0).isFile(), "copyFiles avoids overwriting existing file on collision");
        }
        catch (IOException e)
        {
            check(false, "temporary file checks threw IOException: " + e.getMessage());
        }
        finally
        {
            deleteRecursively(tempDir);
        }
    }


    private static void checkContainerSniffing()
    {
        byte[] wavPcm = new byte[] {
            'R', 'I', 'F', 'F', 36, 0, 0, 0,
            'W', 'A', 'V', 'E', 'f', 'm', 't', ' ',
            16, 0, 0, 0, 1, 0, 2, 0,
            0x44, (byte) 0xAC, 0, 0, 0x10, (byte) 0xB1, 0x02, 0,
            4, 0, 16, 0
        };
        byte[] wavAdpcm = new byte[] {
            'R', 'I', 'F', 'F', 36, 0, 0, 0,
            'W', 'A', 'V', 'E', 'f', 'm', 't', ' ',
            16, 0, 0, 0, 0x11, 0, 2, 0
        };
        byte[] oggVorbis = new byte[] {
            'O', 'g', 'g', 'S', 0, 2, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 30,
            1, 'v', 'o', 'r', 'b', 'i', 's'
        };
        byte[] oggOpus = new byte[] {
            'O', 'g', 'g', 'S', 0, 2, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 19,
            'O', 'p', 'u', 's', 'H', 'e', 'a', 'd'
        };
        byte[] mp4Iso = new byte[] {
            0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'M', '4', 'A', ' '
        };
        byte[] webmMkv = new byte[] {
            0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 0x01, 0, 0, 0
        };
        byte[] flac = new byte[] {
            'f', 'L', 'a', 'C', 0, 0, 0, 34
        };
        byte[] mp3Id3 = new byte[] {
            'I', 'D', '3', 3, 0, 0, 0, 0
        };
        byte[] adtsSync = new byte[] {
            (byte) 0xFF, (byte) 0xF1, 0x50, (byte) 0x80
        };

        check(AudioReader.detectContainer(wavPcm, wavPcm.length) == AudioReader.ContainerType.WAV_PCM, "RIFF/WAVE PCM header detected as WAV_PCM");
        check(AudioReader.detectContainer(wavAdpcm, wavAdpcm.length) == AudioReader.ContainerType.WAV_NON_PCM, "RIFF/WAVE ADPCM header detected as WAV_NON_PCM");
        check(AudioReader.detectContainer(oggVorbis, oggVorbis.length) == AudioReader.ContainerType.OGG_VORBIS, "OggS vorbis header detected as OGG_VORBIS");
        check(AudioReader.detectContainer(oggOpus, oggOpus.length) == AudioReader.ContainerType.OGG_OPUS, "OggS OpusHead header detected as OGG_OPUS");
        check(AudioReader.detectContainer(mp4Iso, mp4Iso.length) == AudioReader.ContainerType.MP4_ISO, "ISO BMFF ftyp header detected as MP4_ISO");
        check(AudioReader.detectContainer(webmMkv, webmMkv.length) == AudioReader.ContainerType.WEBM_MKV, "EBML header detected as WEBM_MKV");
        check(AudioReader.detectContainer(flac, flac.length) == AudioReader.ContainerType.FLAC, "fLaC header detected as FLAC");
        check(AudioReader.detectContainer(mp3Id3, mp3Id3.length) == AudioReader.ContainerType.MP3_ADTS, "ID3 header detected as MP3_ADTS");
        check(AudioReader.detectContainer(adtsSync, adtsSync.length) == AudioReader.ContainerType.MP3_ADTS, "ADTS sync header detected as MP3_ADTS");
        check(AudioReader.detectContainer(new byte[] {1, 2, 3}, 3) == AudioReader.ContainerType.UNKNOWN, "Short/unknown header detected as UNKNOWN");
    }



    private static void checkFileSourcePack()
    {
        Link winLink = Link.create("file:C:/Music/theme.mp3");
        Link unixLink = Link.create("file:/home/user/theme.ogg");

        check(Link.FILE.equals(winLink.source) && "C:/Music/theme.mp3".equals(winLink.path), "Link.create parses Windows file: link cleanly");
        check(Link.FILE.equals(unixLink.source) && "/home/user/theme.ogg".equals(unixLink.path), "Link.create parses Unix file: link cleanly");
        check(Link.file(null) == null, "Link.file(null) returns null");

        File tempDir = null;

        try
        {
            tempDir = Files.createTempDirectory("bbs-file-pack-test").toFile();

            File media = new File(tempDir, "external.wav");
            String payload = "RIFF-external-audio-bytes";

            Files.writeString(media.toPath(), payload, StandardCharsets.UTF_8);

            Link link = Link.file(media);
            FileSourcePack pack = new FileSourcePack();
            AssetProvider provider = new AssetProvider();

            provider.register(pack);

            check(Link.FILE.equals(link.source), "Link.file uses file source");
            check(!link.path.contains("\\"), "Link.file normalizes path separators to forward slashes");
            check(pack.getLink(media) == null, "FileSourcePack.getLink returns null so it does not shadow assets:");
            check(provider.hasAsset(link), "AssetProvider resolves existing external file via FileSourcePack");
            check(media.equals(provider.getFile(link)), "AssetProvider.getFile returns direct disk File without copying");

            try (InputStream stream = provider.getAsset(link))
            {
                String read = new String(stream.readAllBytes(), StandardCharsets.UTF_8);

                check(payload.equals(read), "AssetProvider.getAsset reads exact bytes from external file");
            }

            check(media.delete(), "Deleted temporary external media file");
            check(!provider.hasAsset(link), "AssetProvider detects missing external file after deletion");

            Project projectA = new Project(null, null);
            Project projectB = new Project(null, null);
            Link assetLink = Link.assets("audio/global.wav");

            projectA.addMediaLink(link);
            projectA.addMediaLink(link);
            projectA.addMediaLink(assetLink);

            check(projectA.getMediaLinks().size() == 1 && link.equals(projectA.getMediaLinks().get(0)), "Project.addMediaLink stores deduplicated file: link only");
            check(projectB.getMediaLinks().isEmpty(), "Project media links are scoped strictly per project");

            Project roundTrip = new Project(null, null);

            roundTrip.fromData(projectA.toData());
            check(roundTrip.getMediaLinks().size() == 1 && link.equals(roundTrip.getMediaLinks().get(0)), "Project media links round-trip via toData/fromData");
        }
        catch (IOException e)
        {
            check(false, "FileSourcePack test threw IOException: " + e.getMessage());
        }
        finally
        {
            deleteRecursively(tempDir);
        }
    }


    private static void deleteRecursively(File file)
    {
        if (file == null || !file.exists())
        {
            return;
        }

        File[] children = file.listFiles();

        if (children != null)
        {
            for (File child : children)
            {
                deleteRecursively(child);
            }
        }

        file.delete();
    }


    private static ImporterContext context(String extension)
    {
        return new ImporterContext(files(extension), null);
    }


    private static ImporterContext context(String extension, String other)
    {
        List<File> files = files(extension);

        files.add(new File("/tmp/sound" + other));

        return new ImporterContext(files, null);
    }


    private static List<File> files(String extension)
    {
        List<File> files = new ArrayList<>();

        files.add(new File("/tmp/sound" + extension));

        return files;
    }


    private static void check(boolean condition, String description)
    {
        if (!condition)
        {
            failures += 1;
            System.err.println("FAIL: " + description);
        }
        else
        {
            System.out.println("PASS: " + description);
        }
    }
}
