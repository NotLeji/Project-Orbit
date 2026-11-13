package mchorse.bbs_mod.video;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import java.util.Collections;
import java.util.Set;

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
