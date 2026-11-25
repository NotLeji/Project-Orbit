package mchorse.bbs_mod.importers;

import mchorse.bbs_mod.audio.AudioReader;
import mchorse.bbs_mod.importers.types.CopyAudioImporter;
import mchorse.bbs_mod.importers.types.IImporter;
import mchorse.bbs_mod.importers.types.ToWAVImporter;
import mchorse.bbs_mod.l10n.keys.IKey;

import java.io.File;
import java.util.ArrayList;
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
        check(!copy.canImport(context(".mp3")), "a compressed format is never copied blindly");
        check(!mpeg.canImport(context(".txt")), "an unrelated file is not claimed");
        check(!copy.canImport(context(".wav", ".mp3")), "a mixed drop is not copied blindly");
        check(!AudioReader.isSupported("audio/readme.txt"), "text files are not listed as audio");
        check(!AudioReader.isSupported("audio/cover.png"), "image files are not listed as audio");
        check(AudioReader.isSupported("audio/TRACK.MP3".toLowerCase(Locale.ROOT)), "uppercase audio extension is supported");

        if (failures > 0)
        {
            throw new AssertionError(failures + " audio import checks failed");
        }

        System.out.println("AudioImportTest: all checks passed!");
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
