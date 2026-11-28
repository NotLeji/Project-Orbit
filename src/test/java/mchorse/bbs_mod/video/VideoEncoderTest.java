package mchorse.bbs_mod.video;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.VideoMuxer;
import java.io.File;
import java.nio.file.Files;
import java.util.Collections;
import java.util.Set;
import java.util.List;

/**
 * Headless checks of the encoder argument rewriting: which codec, which quality knob, and the
 * hardware/CPU switches, across the settings the exporter can be in.
 */
public class VideoEncoderTest
{
    private static final String RECORD_ARGUMENTS = "-f rawvideo -pix_fmt bgr24 -s %WIDTH%x%HEIGHT% -r %FPS% -i - -vf %FILTERS% -c:v libx264 -preset ultrafast -tune zerolatency -qp 18 -pix_fmt yuv420p %NAME%.mp4";

    private static int failures;


    public static void main(String[] args)
    {
        testCpuDefaults();
        testCpuHevc();
        testCpuAv1();
        testCpuVp9();
        testForcedCpuOnce();
        testNvenc();
        testNvencAv1();
        testUnsupportedVp9OnHardware();
        testAutoFallbackHardwareToCpu();
        testAutoFallbackMissingCpuEncoder();
        testMuxerArgsAndExecution();
        testDefaultExportFilenameFormat();
        if (failures > 0)
        {
            throw new AssertionError(failures + " video encoder checks failed");
        }

        System.out.println("VideoEncoderTest: all checks passed!");
    }


    private static void settings(int codec, int vendor, boolean hardware, int quality)
    {
        BBSSettings.videoCodec = new ValueInt("video_codec", codec);
        BBSSettings.gpuVendor = new ValueInt("gpu_vendor", vendor);
        BBSSettings.hardwareAcceleration = new ValueBoolean("hardware_acceleration", hardware);
        BBSSettings.videoCqp = new ValueInt("video_cqp", quality);
    }

    private static void settings(String codec, String vendor, boolean hardware, int quality)
    {
        int c = VideoSettingsHelper.H264;
        if ("h265".equalsIgnoreCase(codec) || "hevc".equalsIgnoreCase(codec)) c = VideoSettingsHelper.HEVC;
        else if ("av1".equalsIgnoreCase(codec)) c = VideoSettingsHelper.AV1;
        else if ("vp9".equalsIgnoreCase(codec)) c = VideoSettingsHelper.VP9;

        int v = VideoSettingsHelper.GPU_AUTO;
        if ("nvidia".equalsIgnoreCase(vendor)) v = VideoSettingsHelper.NVIDIA;
        else if ("amd".equalsIgnoreCase(vendor)) v = VideoSettingsHelper.AMD;
        else if ("intel".equalsIgnoreCase(vendor)) v = VideoSettingsHelper.INTEL;

        settings(c, v, hardware, quality);
    }


    private static void testCpuDefaults()
    {
        settings("auto", "auto", false, 18);
        String params = VideoSettingsHelper.apply(RECORD_ARGUMENTS);

        check(params.contains("-c:v libx264"), "Hardware off keeps the CPU H.264 encoder");
        check(params.contains("-qp 18"), "Hardware off keeps the configured quality");
        check(!params.contains("nvenc") && !params.contains("vaapi") && !params.contains("qsv"), "No hardware encoder leaks into the CPU path");
    }


    private static void testCpuHevc()
    {
        settings("h265", "auto", false, 20);
        String params = VideoSettingsHelper.apply(RECORD_ARGUMENTS);

        check(params.contains("-c:v libx265"), "HEVC selects the CPU HEVC encoder");
        check(params.contains("-tag:v hvc1"), "HEVC tags the stream so players accept it");
        check(params.contains("-qp 20"), "HEVC keeps the configured quality");
    }
    private static void testCpuAv1()
    {
        settings("av1", "auto", false, 24);
        String params = VideoSettingsHelper.apply(RECORD_ARGUMENTS);

        check(params.contains("-c:v libsvtav1"), "AV1 selects the CPU SVT-AV1 encoder");
        check(params.contains("-crf 24"), "AV1 takes quality as CRF rather than QP");
    }



    private static void testCpuVp9()
    {
        settings("vp9", "auto", false, 22);
        String params = VideoSettingsHelper.apply(RECORD_ARGUMENTS);

        check(params.contains("-c:v libvpx-vp9"), "VP9 selects its encoder");
        check(params.contains("-crf 22"), "VP9 takes quality as CRF rather than QP");
        check(params.contains("%NAME%.webm"), "VP9 writes a WebM container");
        String audioParams = VideoSettingsHelper.apply(BBSSettings.DEFAULT_AUDIO_FFMPEG_ARGUMENTS);
        check(audioParams.contains("-c:a libopus") && audioParams.contains("%NAME%.webm"), "VP9 with audio uses Opus codec in WebM container");
    }


    private static void testForcedCpuOnce()
    {
        settings("auto", "auto", true, 18);
        VideoSettingsHelper.forceCpuOnce = true;

        String params = VideoSettingsHelper.apply(RECORD_ARGUMENTS);

        check(params.contains("-c:v libx264"), "The fallback flag renders on the CPU");
        check(!VideoSettingsHelper.forceCpuOnce, "The fallback flag clears itself after one export");
    }


    private static void testNvenc()
    {
        settings("h264", "nvidia", true, 22);

        boolean done = EncoderProbe.done;
        boolean succeeded = EncoderProbe.succeeded;
        boolean nvenc = EncoderProbe.nvencH264;

        EncoderProbe.done = true;
        EncoderProbe.succeeded = true;
        EncoderProbe.nvencH264 = true;

        String params = VideoSettingsHelper.apply(RECORD_ARGUMENTS);

        check(params.contains("-c:v h264_nvenc"), "A probed NVIDIA card takes over the H.264 encode");
        check(params.contains("-rc constqp") && params.contains("-qp 22"), "NVENC is driven by a constant quality parameter");
        check(params.contains("-preset p4"), "NVENC keeps its own preset");
        check(!params.contains("-tune zerolatency"), "CPU tuning is stripped when the GPU encodes");
        check(!params.contains("-preset ultrafast"), "The CPU preset is stripped when the GPU encodes");

        EncoderProbe.done = done;
        EncoderProbe.succeeded = succeeded;
        EncoderProbe.nvencH264 = nvenc;
    }
    private static void testNvencAv1()
    {
        settings("av1", "nvidia", true, 26);

        boolean done = EncoderProbe.done;
        boolean succeeded = EncoderProbe.succeeded;
        boolean nvencAv1 = EncoderProbe.nvencAv1;

        EncoderProbe.done = true;
        EncoderProbe.succeeded = true;
        EncoderProbe.nvencAv1 = true;

        String params = VideoSettingsHelper.apply(RECORD_ARGUMENTS);

        check(params.contains("-c:v av1_nvenc"), "A probed NVIDIA card with AV1 takes over the AV1 encode");
        check(params.contains("-rc constqp") && params.contains("-qp 26"), "AV1 NVENC is driven by constant quality");

        EncoderProbe.done = done;
        EncoderProbe.succeeded = succeeded;
        EncoderProbe.nvencAv1 = nvencAv1;
    }

    private static void testAutoFallbackHardwareToCpu()
    {
        /* When hardware acceleration is on, but the GPU lacks the hardware encoder (e.g. VP9, or AV1 on older GPU),
         * it must automatically fall back to CPU software encoding. */
        settings("vp9", "nvidia", true, 28);
        EncoderProbe.done = true;
        EncoderProbe.succeeded = true;

        String vp9Params = VideoSettingsHelper.apply(RECORD_ARGUMENTS);
        check(vp9Params.contains("-c:v libvpx-vp9"), "Unsupported hardware VP9 automatically falls back to CPU VP9");
        check(vp9Params.contains("%NAME%.webm"), "Fallen-back VP9 preserves webm output");

        /* AV1 on card without AV1 hardware encoder */
        settings("av1", "nvidia", true, 20);
        EncoderProbe.nvencAv1 = false;

        String av1Params = VideoSettingsHelper.apply(RECORD_ARGUMENTS);
        check(av1Params.contains("-c:v libsvtav1"), "Unsupported hardware AV1 automatically falls back to CPU AV1");
    }

    private static void testAutoFallbackMissingCpuEncoder()
    {
        /* When a software encoder is completely missing from ffmpeg, fall back to standard libx264 */
        Set<String> originalEncoders = EncoderProbe.availableEncoders;
        boolean originalDone = EncoderProbe.done;

        EncoderProbe.done = true;
        EncoderProbe.availableEncoders = Set.of("libx264"); // Minimal ffmpeg without libsvtav1 or libvpx-vp9

        settings("av1", "auto", false, 20);
        String params = VideoSettingsHelper.apply(RECORD_ARGUMENTS);
        check(params.contains("-c:v libx264"), "Missing libsvtav1 in ffmpeg automatically falls back to libx264");

        settings("vp9", "auto", false, 20);
        String vp9Params = VideoSettingsHelper.apply(RECORD_ARGUMENTS);
        check(vp9Params.contains("-c:v libx264"), "Missing libvpx-vp9 in ffmpeg automatically falls back to libx264");

        EncoderProbe.done = originalDone;
        EncoderProbe.availableEncoders = originalEncoders;
    }



    private static void testUnsupportedVp9OnHardware()
    {
        settings("vp9", "nvidia", true, 18);
        VideoSettingsHelper.forceCpuOnce = false;

        check(VideoSettingsHelper.isHwAccelUnsupported(), "VP9 on hardware is reported as unsupported");
        check(VideoSettingsHelper.getCodecName().contains("VP9"), "The reported codec name matches the setting");
    }

    private static void testMuxerArgsAndExecution()
    {
        BBSSettings.videoEncoderPath = new ValueString("encoder_path", "ffmpeg");
        BBSSettings.videoArgumentsMux = new ValueString("arguments_mux", BBSSettings.DEFAULT_MUX_FFMPEG_ARGUMENTS);
        BBSSettings.videoEncoderLog = new ValueBoolean("log", true);

        File mp4 = new File("test.mp4");
        File webm = new File("test.webm");
        File audio = new File("test.wav");
        File film = new File("film.wav");
        File game = new File("game.wav");

        List<String> singleMp4 = VideoMuxer.buildMuxArgs(mp4, audio);
        check("ffmpeg".equals(singleMp4.get(0)), "Single-track mux starts with ffmpeg executable");
        check(singleMp4.contains("-map") && singleMp4.contains("1:a:0"), "Single-track mux maps audio input");
        check(hasArgPair(singleMp4, "-ac", "2"), "Single-track mux forces stereo audio channels");
        check("%NAME%.mp4".equals(singleMp4.get(singleMp4.size() - 1)), "Single-track MP4 mux targets %NAME%.mp4");

        BBSSettings.videoArgumentsMux.set("-y -i %VIDEO% -i %AUDIO_TRACK% -map 0:v:0 -map 1:a:0 -c:v copy -c:a aac -b:a 192k -shortest %NAME%.mp4");
        List<String> legacySingleMp4 = VideoMuxer.buildMuxArgs(mp4, audio);
        check(hasArgPair(legacySingleMp4, "-ac", "2"), "Legacy single-track mux config without -ac gets stereo -ac 2");

        BBSSettings.videoArgumentsMux.set("-y -i %VIDEO% -i %AUDIO_TRACK% -map 0:v:0 -map 1:a:0 -c:v copy -c:a copy -shortest %NAME%.mp4");
        List<String> copySingleMp4 = VideoMuxer.buildMuxArgs(mp4, audio);
        check(!copySingleMp4.contains("-ac"), "Stream-copy audio mux config does not inject -ac");

        BBSSettings.videoArgumentsMux.set("-y -i %VIDEO% -i %AUDIO_TRACK% -map 0:v:0 -map 1:a:0 -c:v copy -c:a aac -ac 1 -b:a 128k -shortest %NAME%.mp4");
        List<String> explicitMonoMp4 = VideoMuxer.buildMuxArgs(mp4, audio);
        check(hasArgPair(explicitMonoMp4, "-ac", "1") && !hasArgPair(explicitMonoMp4, "-ac", "2"), "Explicit -ac in mux config is preserved");
        BBSSettings.videoArgumentsMux.set(BBSSettings.DEFAULT_MUX_FFMPEG_ARGUMENTS);

        List<String> singleWebm = VideoMuxer.buildMuxArgs(webm, audio);
        check("ffmpeg".equals(singleWebm.get(0)), "Single-track WebM mux starts with ffmpeg executable");
        check(singleWebm.contains("libopus"), "Single-track WebM mux uses libopus");
        check("%NAME%.webm".equals(singleWebm.get(singleWebm.size() - 1)), "Single-track WebM mux targets %NAME%.webm");

        List<String> dualMp4 = VideoMuxer.buildMuxDualArgs(mp4, film, game);
        check("ffmpeg".equals(dualMp4.get(0)), "Dual-track mux starts with ffmpeg executable");
        check(dualMp4.contains("1:a:0") && dualMp4.contains("2:a:0"), "Dual-track mux maps both audio streams");
        check(hasArgPair(dualMp4, "-ac", "2"), "Dual-track mux forces stereo audio channels");
        check(dualMp4.contains("title=" + VideoMuxer.FILM_TRACK_TITLE), "Dual-track mux titles film audio stream");
        check(dualMp4.contains("title=" + VideoMuxer.GAME_TRACK_TITLE), "Dual-track mux titles game SFX stream");
        check("%NAME%.mp4".equals(dualMp4.get(dualMp4.size() - 1)), "Dual-track MP4 mux targets %NAME%.mp4");

        List<String> dualWebm = VideoMuxer.buildMuxDualArgs(webm, film, game);
        check(dualWebm.contains("libopus") && hasArgPair(dualWebm, "-ac", "2") && "%NAME%.webm".equals(dualWebm.get(dualWebm.size() - 1)), "Dual-track WebM mux uses libopus, -ac 2, and %NAME%.webm");

        if (hasBinary("ffmpeg") && hasBinary("ffprobe"))
        {
            File dir = null;

            try
            {
                dir = Files.createTempDirectory("bbs-mux-test").toFile();

                File singleVideo = new File(dir, "single.mp4");
                File singleWav = new File(dir, "single.wav");

                runCommand(dir, "ffmpeg", "-y", "-f", "lavfi", "-i", "testsrc=duration=0.5:size=160x90:rate=30", "-c:v", "libx264", "-pix_fmt", "yuv420p", singleVideo.getName());
                runCommand(dir, "ffmpeg", "-y", "-f", "lavfi", "-i", "sine=frequency=440:duration=0.5", "-ar", "48000", "-ac", "1", singleWav.getName());

                File mergedSingle = VideoMuxer.mux(singleVideo, singleWav, "single");
                check(mergedSingle != null && mergedSingle.isFile(), "Single-track VideoMuxer.mux produces combined MP4");
                check(mergedSingle != null && countAudioStreams(mergedSingle) == 1, "Single-track muxed MP4 contains 1 audio stream");

                File dualVideo = new File(dir, "dual.mp4");
                File filmWav = new File(dir, "film.wav");
                File gameWav = new File(dir, "game.wav");

                runCommand(dir, "ffmpeg", "-y", "-f", "lavfi", "-i", "testsrc=duration=0.5:size=160x90:rate=30", "-c:v", "libx264", "-pix_fmt", "yuv420p", dualVideo.getName());
                runCommand(dir, "ffmpeg", "-y", "-f", "lavfi", "-i", "sine=frequency=440:duration=0.5", "-ar", "48000", "-ac", "1", filmWav.getName());
                runCommand(dir, "ffmpeg", "-y", "-f", "lavfi", "-i", "sine=frequency=880:duration=0.5", "-ar", "48000", "-ac", "2", gameWav.getName());

                File mergedDual = VideoMuxer.muxDual(dualVideo, filmWav, gameWav, "dual");
                check(mergedDual != null && mergedDual.isFile(), "Dual-track VideoMuxer.muxDual produces combined MP4");
                check(mergedDual != null && countAudioStreams(mergedDual) == 2, "Dual-track muxed MP4 contains 2 separate audio streams");
            }
            catch (Exception e)
            {
                e.printStackTrace();
                check(false, "VideoMuxer execution threw: " + e.getMessage());
            }
            finally
            {
                deleteRecursive(dir);
            }
        }
    }


    private static void testDefaultExportFilenameFormat()
    {
        String filmResolved = StringUtils.resolveExportFilename("{name}", "ngantri-rekrut-5", 1920, 1080, 60, 327);
        check("ngantri-rekrut-5".equals(filmResolved), "Default {name} template resolves to film/project name");

        String emptyFilmResolved = StringUtils.resolveExportFilename("{name}", "", 1920, 1080, 60, 0);
        check(emptyFilmResolved.matches("\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}"), "Empty film name falls back to timestamp");
    }


    private static boolean hasArgPair(List<String> args, String key, String value)
    {
        for (int i = 0; i < args.size() - 1; i++)
        {
            if (key.equals(args.get(i)) && value.equals(args.get(i + 1)))
            {
                return true;
            }
        }

        return false;
    }


    private static boolean hasBinary(String name)
    {
        try
        {
            Process p = new ProcessBuilder(name, "-version").redirectErrorStream(true).start();
            p.getInputStream().readAllBytes();

            return p.waitFor() == 0;
        }
        catch (Exception e)
        {
            return false;
        }
    }


    private static void runCommand(File dir, String... cmd) throws Exception
    {
        Process p = new ProcessBuilder(cmd).directory(dir).redirectErrorStream(true).start();
        p.getInputStream().readAllBytes();
        int code = p.waitFor();

        if (code != 0)
        {
            throw new IllegalStateException(String.join(" ", cmd) + " exited with " + code);
        }
    }


    private static int countAudioStreams(File video) throws Exception
    {
        Process p = new ProcessBuilder(
            "ffprobe", "-v", "error", "-select_streams", "a",
            "-show_entries", "stream=index", "-of", "csv=p=0", video.getAbsolutePath()
        ).redirectErrorStream(true).start();
        String output = new String(p.getInputStream().readAllBytes()).trim();

        if (p.waitFor() != 0 || output.isEmpty())
        {
            return 0;
        }

        return output.split("\\R").length;
    }


    private static void deleteRecursive(File file)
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
                deleteRecursive(child);
            }
        }

        file.delete();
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
