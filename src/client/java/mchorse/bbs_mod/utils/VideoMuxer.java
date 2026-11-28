package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.video.EncoderProbe;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Second ffmpeg pass that merges audio tracks into an already recorded video.
 * Used by the Minecraft sounds export: the captured sounds are only known once
 * the recording ends, so the audio can't be handed to the recording ffmpeg
 * process upfront like the plain film audio track is.
 */
public class VideoMuxer
{
    /** The stream titles a two-track export writes, so a player shows which track is which. */
    public static final String FILM_TRACK_TITLE = "BBS Film Audio";
    public static final String GAME_TRACK_TITLE = "Minecraft World SFX";

    /**
     * Merge {@code audio} into {@code video}, replacing it: the merged file takes the
     * video's base name with the extension produced by the mux arguments, the original
     * video is deleted. Returns the merged file, or null when the merge failed (the
     * recorded video is left untouched then).
     */
    public static File mux(File video, File audio, String movieName)
    {
        return run(video, movieName, buildMuxArgs(video, audio));
    }

    /**
     * Build the ffmpeg argument list for merging a single audio track into {@code video}.
     */
    public static List<String> buildMuxArgs(File video, File audio)
    {
        boolean webm = video.getName().toLowerCase().endsWith(".webm");
        String ffmpeg = FFMpegUtils.getFFMPEG();
        String webmCodec = webmAudioCodec();
        List<String> args = new ArrayList<>();
        boolean first = true;

        for (String arg : BBSSettings.videoArgumentsMux.get().split(" "))
        {
            if (arg.isEmpty())
            {
                continue;
            }

            if (first)
            {
                first = false;

                if (!arg.equals(ffmpeg) && !arg.equals("ffmpeg"))
                {
                    args.add(ffmpeg);
                }
            }

            arg = arg.replace("%VIDEO%", video.getName()).replace("%AUDIO_TRACK%", audio.getName());

            if (webm)
            {
                if ("aac".equals(arg))
                {
                    arg = webmCodec;
                }
                else if (arg.endsWith(".mp4"))
                {
                    arg = arg.substring(0, arg.length() - 4) + ".webm";
                }
            }

            args.add(arg);
        }

        if (args.isEmpty())
        {
            args.add(ffmpeg);
        }

        ensureStereoChannels(args);

        return args;
    }

    /**
     * Merge a film track and a captured game-sounds track as two independent audio
     * streams, the video copied as it is. Returns null when the merge failed.
     */
    public static File muxDual(File video, File film, File game, String movieName)
    {
        return run(video, movieName, buildMuxDualArgs(video, film, game));
    }

    /**
     * Build the ffmpeg argument list for merging a film audio track and a game-sounds
     * track as two independent audio streams into {@code video}.
     */
    public static List<String> buildMuxDualArgs(File video, File film, File game)
    {
        boolean webm = video.getName().toLowerCase().endsWith(".webm");
        List<String> args = new ArrayList<>();

        args.add(FFMpegUtils.getFFMPEG());
        args.add("-y");
        args.add("-i");
        args.add(video.getName());
        args.add("-i");
        args.add(film.getName());
        args.add("-i");
        args.add(game.getName());
        args.add("-map");
        args.add("0:v:0");
        args.add("-map");
        args.add("1:a:0");
        args.add("-map");
        args.add("2:a:0");
        args.add("-metadata:s:a:0");
        args.add("title=" + FILM_TRACK_TITLE);
        args.add("-metadata:s:a:1");
        args.add("title=" + GAME_TRACK_TITLE);
        args.add("-c:v");
        args.add("copy");
        args.add("-c:a");
        args.add(webm ? webmAudioCodec() : "aac");
        args.add("-ac");
        args.add("2");
        args.add("-b:a");
        args.add("192k");
        args.add("-shortest");
        args.add(webm ? "%NAME%.webm" : "%NAME%.mp4");

        return args;
    }

    /**
     * FFmpeg's native AAC encoder can spin forever on mono input at 192k, so
     * force stereo output whenever an audio encoder is selected without an
     * explicit channel count.
     */
    private static void ensureStereoChannels(List<String> args)
    {
        for (String arg : args)
        {
            if ("-ac".equals(arg) || arg.startsWith("-ac:"))
            {
                return;
            }
        }

        for (int i = 0; i < args.size() - 1; i++)
        {
            String flag = args.get(i);

            if ("-c:a".equals(flag) || "-codec:a".equals(flag))
            {
                if (!"copy".equals(args.get(i + 1)))
                {
                    args.add(i + 2, "-ac");
                    args.add(i + 3, "2");
                }

                return;
            }
        }
    }

    private static String webmAudioCodec()
    {
        boolean probed = EncoderProbe.isDone() && !EncoderProbe.availableEncoders.isEmpty();

        return (!probed || EncoderProbe.hasEncoder("libopus")) ? "libopus" : "libvorbis";
    }

    private static File run(File video, String movieName, List<String> args)
    {
        File folder = video.getParentFile();
        String tempName = movieName + ".tmp";

        try
        {
            /* The output name is the one token every mux argument list shares. */
            for (int i = 0; i < args.size(); i++)
            {
                args.set(i, args.get(i).replace("%NAME%", tempName));
            }

            System.out.println("Muxing audio with following arguments: " + args);

            ProcessBuilder builder = new ProcessBuilder(args);
            File log = new File(folder, movieName + ".mux.log");

            if (!BBSSettings.videoEncoderLog.get())
            {
                log = BBSMod.getSettingsPath("video.log");
            }

            builder.directory(folder);
            builder.redirectErrorStream(true);
            builder.redirectOutput(log);

            Process process = builder.start();

            /* ffmpeg must never wait on stdin (e.g. an overwrite prompt when custom
             * arguments lack -y) - give it an immediate EOF instead */
            process.getOutputStream().close();

            if (!process.waitFor(10, TimeUnit.MINUTES))
            {
                process.destroy();
                deleteTemp(folder, tempName);

                return null;
            }

            File merged = findTemp(folder, tempName);

            if (process.exitValue() != 0 || merged == null)
            {
                deleteTemp(folder, tempName);

                return null;
            }

            /* Swap the merged file in place of the recorded video */
            String extension = merged.getName().substring(tempName.length());
            File result = new File(folder, movieName + extension);

            if (video.exists() && !video.delete())
            {
                /* The original video can't be replaced (e.g. opened in a player) -
                 * keep the merged file under the temp name */
                return merged;
            }

            return merged.renameTo(result) ? result : merged;
        }
        catch (Exception e)
        {
            e.printStackTrace();

            return null;
        }
    }

    private static File findTemp(File folder, String tempName)
    {
        File[] files = folder.listFiles();

        if (files == null)
        {
            return null;
        }

        String prefix = tempName + ".";

        for (File file : files)
        {
            if (file.isFile() && file.getName().startsWith(prefix))
            {
                return file;
            }
        }

        return null;
    }

    private static void deleteTemp(File folder, String tempName)
    {
        File temp = findTemp(folder, tempName);

        if (temp != null)
        {
            temp.delete();
        }
    }
}
