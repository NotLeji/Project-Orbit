package mchorse.bbs_mod.video;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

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
        testCpuVp9();
        testForcedCpuOnce();
        testNvenc();
        testUnsupportedVp9OnHardware();

        if (failures > 0)
        {
            throw new AssertionError(failures + " video encoder checks failed");
        }

        System.out.println("VideoEncoderTest: all checks passed!");
    }


    private static void settings(String codec, String vendor, boolean hardware, int quality)
    {
        BBSSettings.videoCodec = new ValueString("video_codec", codec);
        BBSSettings.gpuVendor = new ValueString("gpu_vendor", vendor);
        BBSSettings.hardwareAcceleration = new ValueBoolean("hardware_acceleration", hardware);
        BBSSettings.videoCqp = new ValueInt("video_cqp", quality);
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


    private static void testCpuVp9()
    {
        settings("vp9", "auto", false, 22);
        String params = VideoSettingsHelper.apply(RECORD_ARGUMENTS);

        check(params.contains("-c:v libvpx-vp9"), "VP9 selects its encoder");
        check(params.contains("-crf 22"), "VP9 takes quality as CRF rather than QP");
        check(params.contains("%NAME%.webm"), "VP9 writes a WebM container");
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
