package mchorse.bbs_mod.video;

import mchorse.bbs_mod.audio.AudioReader;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Headless checks for {@link AudioReader} video extensions and {@link VideoPlayer#parseProbeOutput(String)}.
 */
public class VideoPlayerProbeTest
{
    private static int checks;
    private static int failures;


    public static void main(String[] args)
    {
        checks = 0;
        failures = 0;

        testVideoExtensionsAndFilters();
        testH264MovProbe();
        testProResMovTbrFallback();
        testRotatedPortraitMov();
        testAttachedPicSkipped();
        testInvalidProbeReturnsNull();

        if (failures > 0)
        {
            throw new AssertionError(failures + " of " + checks + " VideoPlayerProbe checks failed");
        }

        System.out.println("VideoPlayerProbeTest: " + checks + " checks passed!");
    }


    private static void testVideoExtensionsAndFilters()
    {
        String[] expected = {
            ".mp4", ".mov", ".mkv", ".webm", ".avi", ".m4v",
            ".flv", ".wmv", ".ts", ".mts", ".m2ts", ".ogv",
            ".3gp", ".mpg", ".mpeg", ".vob"
        };

        for (String ext : expected)
        {
            check(AudioReader.isVideo("clip" + ext), "isVideo accepts " + ext);
            check(AudioReader.isSupported("clip" + ext), "isSupported accepts " + ext);
        }

        check(!AudioReader.isVideo("clip.txt"), "isVideo rejects .txt");
        check(!AudioReader.isVideo(null), "isVideo rejects null");

        Set<String> patterns = new HashSet<>(Arrays.asList(AudioReader.getVideoFilterPatterns()));

        check(patterns.contains("*.mov"), "Filter patterns include *.mov");
        check(patterns.contains("*.flv"), "Filter patterns include *.flv");
        check(patterns.contains("*.m2ts"), "Filter patterns include *.m2ts");
        check(patterns.size() == expected.length, "Filter pattern count matches VIDEO_EXTENSIONS");
    }


    private static void testH264MovProbe()
    {
        String sample = "Input #0, mov,mp4,m4a,3gp,3g2,mj2, from 'demo.mov':\n"
            + "  Duration: 00:01:02.50, start: 0.000000, bitrate: 4500 kb/s\n"
            + "  Stream #0:0[0x1](und): Video: h264 (High) (avc1 / 0x31637661), yuv420p(progressive), 1280x720 [SAR 1:1 DAR 16:9], 29.97 fps, 29.97 tbr, 30k tbn (default)\n"
            + "  Stream #0:1[0x2](und): Audio: aac (LC) (mp4a / 0x6134706D), 48000 Hz, stereo\n";
        VideoPlayer.ProbeResult result = VideoPlayer.parseProbeOutput(sample);

        check(result != null, "H.264 MOV parsed");
        check(result != null && result.width == 1280 && result.height == 720, "H.264 MOV size is 1280x720");
        check(result != null && Math.abs(result.fps - 29.97F) < 0.01F, "H.264 MOV fps is 29.97");
        check(result != null && Math.abs(result.duration - 62.5F) < 0.01F, "H.264 MOV duration is 62.5s");
    }


    private static void testProResMovTbrFallback()
    {
        String sample = "Input #0, mov,mp4,m4a,3gp,3g2,mj2, from 'alpha.mov':\n"
            + "  Duration: 00:00:05.25, start: 0.000000, bitrate: 98000 kb/s\n"
            + "  Stream #0:0[0x1]: Video: prores (4444) (ap4h / 0x68347061), yuva444p12le, 1920x1080, 24 tbr, 24k tbn\n"
            + "  Stream #0:1[0x2]: Data: none (tmcd / 0x64636D74)\n";
        VideoPlayer.ProbeResult result = VideoPlayer.parseProbeOutput(sample);

        check(result != null, "ProRes 4444 MOV parsed");
        check(result != null && result.width == 1920 && result.height == 1080, "ProRes MOV size is 1920x1080");
        check(result != null && Math.abs(result.fps - 24F) < 0.01F, "ProRes MOV falls back to tbr=24");
        check(result != null && Math.abs(result.duration - 5.25F) < 0.01F, "ProRes MOV duration is 5.25s");
    }


    private static void testRotatedPortraitMov()
    {
        String sample = "Input #0, mov,mp4,m4a,3gp,3g2,mj2, from 'phone.mov':\n"
            + "  Duration: 00:00:08.00, start: 0.000000, bitrate: 12000 kb/s\n"
            + "  Stream #0:0[0x1](und): Video: hevc (hvc1 / 0x31637668), yuv420p, 1920x1080, 30 fps, 30 tbr, 600 tbn\n"
            + "    Side data:\n"
            + "      displaymatrix: rotation of -90.00 degrees\n"
            + "  Stream #0:1[0x2](und): Audio: aac, 44100 Hz, stereo\n";
        VideoPlayer.ProbeResult result = VideoPlayer.parseProbeOutput(sample);

        check(result != null, "Rotated MOV parsed");
        check(result != null && result.width == 1080 && result.height == 1920, "Rotated MOV swaps 1920x1080 to 1080x1920");
        check(result != null && Math.abs(result.fps - 30F) < 0.01F, "Rotated MOV fps is 30");

        String rotateTagSample = "Input #0, mov,mp4,m4a,3gp,3g2,mj2, from 'legacy.mov':\n"
            + "  Duration: 00:00:03.00, start: 0.000000, bitrate: 8000 kb/s\n"
            + "  Stream #0:0(und): Video: h264, yuv420p, 640x480, 25 fps, 25 tbr\n"
            + "    Side data:\n"
            + "      Display Matrix: rotation of -90.00 degrees\n";
        VideoPlayer.ProbeResult rotateTagResult = VideoPlayer.parseProbeOutput(rotateTagSample);

        check(rotateTagResult != null && rotateTagResult.width == 480 && rotateTagResult.height == 640, "Display Matrix: -90.00 swaps 640x480 to 480x640");

        String legacyRotateSample = "Input #0, mov,mp4,m4a,3gp,3g2,mj2, from 'legacy2.mov':\n"
            + "  Duration: 00:00:03.00, start: 0.000000, bitrate: 8000 kb/s\n"
            + "  Stream #0:0(und): Video: h264, yuv420p, 640x480, 25 fps, 25 tbr\n"
            + "    Metadata:\n"
            + "      rotate          : 270\n";
        VideoPlayer.ProbeResult legacyRotateResult = VideoPlayer.parseProbeOutput(legacyRotateSample);

        check(legacyRotateResult != null && legacyRotateResult.width == 480 && legacyRotateResult.height == 640, "rotate: 270 tag swaps 640x480 to 480x640");
    }


    private static void testAttachedPicSkipped()
    {
        String sample = "Input #0, mov,mp4,m4a,3gp,3g2,mj2, from 'cover.mov':\n"
            + "  Duration: 00:00:10.00, start: 0.000000, bitrate: 5000 kb/s\n"
            + "  Stream #0:0[0x1]: Video: mjpeg, yuvj420p, 300x300, 90k tbr, 90k tbn (attached pic)\n"
            + "  Stream #0:1[0x2]: Video: h264, yuv420p, 854x480, 60 fps, 60 tbr\n";
        VideoPlayer.ProbeResult result = VideoPlayer.parseProbeOutput(sample);

        check(result != null, "MOV with attached pic parsed");
        check(result != null && result.width == 854 && result.height == 480, "Attached pic skipped in favor of real video stream");
        check(result != null && Math.abs(result.fps - 60F) < 0.01F, "Real video stream fps is 60");
    }


    private static void testInvalidProbeReturnsNull()
    {
        check(VideoPlayer.parseProbeOutput(null) == null, "Null probe output returns null");
        check(VideoPlayer.parseProbeOutput("") == null, "Empty probe output returns null");
        check(VideoPlayer.parseProbeOutput("Stream #0:0: Video: h264, 1280x720, 30 fps") == null, "Missing Duration returns null");
        check(VideoPlayer.parseProbeOutput("Duration: 00:00:00.00\nStream #0:0: Video: h264, 1280x720, 30 fps") == null, "Zero Duration returns null");
        check(VideoPlayer.parseProbeOutput("Duration: 00:00:05.00\nStream #0:0: Video: mjpeg, 300x300 (attached pic)") == null, "Only attached pic returns null");
    }


    private static void check(boolean condition, String message)
    {
        checks += 1;

        if (!condition)
        {
            failures += 1;
            System.err.println("FAIL: " + message);
        }
    }
}
