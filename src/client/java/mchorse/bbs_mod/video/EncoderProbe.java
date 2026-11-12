package mchorse.bbs_mod.video;

import mchorse.bbs_mod.utils.FFMpegUtils;
import mchorse.bbs_mod.utils.OS;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Asks the host's ffmpeg which hardware encoders it really has, off the render thread.
 *
 * <p>Listing encoders is not enough — a build can carry {@code h264_nvenc} and still have no card,
 * or a VA-API encoder and no usable render node. Every candidate is therefore tried on a throwaway
 * 128×128 encode, and only a clean exit counts. Until this finishes, the encoder helper assumes the
 * safe answer is the CPU.</p>
 */
public final class EncoderProbe
{
    private static final Logger LOG = LogManager.getLogger("bbs");
    private static final Pattern ENCODER_LINE = Pattern.compile("^\\s*[VA][\\w.]{5}\\s+(\\S+)");
    private static final AtomicBoolean STARTED = new AtomicBoolean(false);

    public static volatile boolean done;
    public static volatile boolean succeeded;
    public static volatile boolean nvencH264;
    public static volatile boolean nvencHevc;
    public static volatile boolean nvencAv1;
    public static volatile boolean amfH264;
    public static volatile boolean amfHevc;
    public static volatile boolean amfAv1;
    public static volatile boolean vaapiH264;
    public static volatile boolean vaapiHevc;
    public static volatile boolean vaapiAv1;
    public static volatile boolean qsvH264;
    public static volatile boolean qsvHevc;
    public static volatile boolean qsvAv1;
    public static volatile String vaapiDevice;
    public static volatile String qsvDevice;
    public static volatile Set<String> availableEncoders = Collections.emptySet();
    public static volatile int nodeVendor;
    public static volatile int glVendor;

    public static boolean isDone()
    {
        return done;
    }
    public static boolean hasEncoder(String name)
    {
        return availableEncoders.contains(name);
    }

    /** Starts the probe once; safe to call from the client initializer. */
    public static void startAsync()
    {
        if (!STARTED.compareAndSet(false, true))
        {
            return;
        }

        /* The GL strings have to be read while the context is current, which is here. */
        glVendor = detectGlVendor();

        Thread thread = new Thread(EncoderProbe::run, "BBS encoder probe");

        thread.setDaemon(true);
        thread.start();
    }

    private static void run()
    {
        try
        {
            String ffmpeg = resolveFfmpeg();
            Set<String> encoders = queryEncoders(ffmpeg);
            availableEncoders = encoders;

            if (encoders.isEmpty())
            {
                LOG.warn("ffmpeg encoder probe returned no encoders; sticking to the CPU");

                return;
            }

            nvencH264 = encoders.contains("h264_nvenc") && testEncode(ffmpeg, null, null, "h264_nvenc", false);
            nvencHevc = encoders.contains("hevc_nvenc") && testEncode(ffmpeg, null, null, "hevc_nvenc", false);
            nvencAv1 = encoders.contains("av1_nvenc") && testEncode(ffmpeg, null, null, "av1_nvenc", false);
            amfH264 = encoders.contains("h264_amf") && testEncode(ffmpeg, null, null, "h264_amf", false);
            amfHevc = encoders.contains("hevc_amf") && testEncode(ffmpeg, null, null, "hevc_amf", false);
            amfAv1 = encoders.contains("av1_amf") && testEncode(ffmpeg, null, null, "av1_amf", false);

            List<String> nodes = findRenderNodes(glVendor);

            if (encoders.contains("h264_qsv") || encoders.contains("hevc_qsv") || encoders.contains("av1_qsv"))
            {
                for (String node : nodes)
                {
                    boolean h264 = encoders.contains("h264_qsv") && testEncode(ffmpeg, "-qsv_device", node, "h264_qsv", false);
                    boolean hevc = encoders.contains("hevc_qsv") && testEncode(ffmpeg, "-qsv_device", node, "hevc_qsv", false);
                    boolean av1 = encoders.contains("av1_qsv") && testEncode(ffmpeg, "-qsv_device", node, "av1_qsv", false);

                    if (h264 || hevc || av1)
                    {
                        qsvDevice = node;
                        qsvH264 = h264;
                        qsvHevc = hevc;
                        qsvAv1 = av1;

                        break;
                    }
                }
            }

            if (encoders.contains("h264_vaapi") || encoders.contains("hevc_vaapi") || encoders.contains("av1_vaapi"))
            {
                for (String node : nodes)
                {
                    boolean h264 = encoders.contains("h264_vaapi") && testEncode(ffmpeg, "-vaapi_device", node, "h264_vaapi", true);
                    boolean hevc = encoders.contains("hevc_vaapi") && testEncode(ffmpeg, "-vaapi_device", node, "hevc_vaapi", true);
                    boolean av1 = encoders.contains("av1_vaapi") && testEncode(ffmpeg, "-vaapi_device", node, "av1_vaapi", true);

                    if (h264 || hevc || av1)
                    {
                        vaapiDevice = node;
                        vaapiH264 = h264;
                        vaapiHevc = hevc;
                        vaapiAv1 = av1;

                        break;
                    }
                }
            }

            succeeded = true;

            LOG.info(
                "ffmpeg encoder probe: nvenc(h264={}, hevc={}, av1={}), amf(h264={}, hevc={}, av1={}), vaapi(device={}, h264={}, hevc={}, av1={}), qsv(device={}, h264={}, hevc={}, av1={})",
                nvencH264, nvencHevc, nvencAv1, amfH264, amfHevc, amfAv1, vaapiDevice, vaapiH264, vaapiHevc, vaapiAv1, qsvDevice, qsvH264, qsvHevc, qsvAv1
            );
        }
        catch (Throwable t)
        {
            LOG.warn("ffmpeg encoder probe failed; sticking to the CPU", t);
        }
        finally
        {
            done = true;
        }
    }

    private static String resolveFfmpeg()
    {
        try
        {
            String path = FFMpegUtils.getFFMPEG();

            if (path != null && !path.isEmpty())
            {
                return path;
            }
        }
        catch (Throwable ignored)
        {}

        return "ffmpeg";
    }

    private static Set<String> queryEncoders(String ffmpeg) throws Exception
    {
        Process process = new ProcessBuilder(ffmpeg, "-hide_banner", "-encoders")
            .redirectErrorStream(true)
            .start();

        Set<String> encoders = new HashSet<>();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)))
        {
            String line;

            while ((line = reader.readLine()) != null)
            {
                Matcher matcher = ENCODER_LINE.matcher(line);

                if (matcher.find())
                {
                    encoders.add(matcher.group(1));
                }
            }
        }

        process.waitFor(10, TimeUnit.SECONDS);

        return encoders;
    }

    /** Render nodes worth trying for a device-backed encoder, the preferred vendor's first. */
    private static List<String> findRenderNodes(int preferredVendor)
    {
        File[] files = new File("/dev/dri").listFiles((dir, name) -> name.startsWith("renderD"));

        if (files == null || files.length == 0)
        {
            return List.of();
        }

        Arrays.sort(files, Comparator.comparingInt(EncoderProbe::nodeNumber));

        List<String> matching = new ArrayList<>();
        List<String> others = new ArrayList<>();

        for (File file : files)
        {
            if (!file.canRead() || !file.canWrite())
            {
                LOG.warn("skipping DRM render node {} (insufficient permissions)", file.getAbsolutePath());

                continue;
            }

            int vendor = nodeVendor(file.getName());

            if (nodeVendor == 0 && vendor != 0)
            {
                nodeVendor = vendor;
            }

            if (preferredVendor != 0 && vendor == preferredVendor)
            {
                matching.add(file.getAbsolutePath());
            }
            else
            {
                others.add(file.getAbsolutePath());
            }
        }

        List<String> result = new ArrayList<>(matching.size() + others.size());

        result.addAll(matching);
        result.addAll(others);

        return result;
    }

    private static int nodeNumber(File file)
    {
        try
        {
            return Integer.parseInt(file.getName().substring("renderD".length()));
        }
        catch (NumberFormatException e)
        {
            return Integer.MAX_VALUE;
        }
    }

    /** The vendor of one render node, in the same numbering {@link #detectGlVendor()} returns. */
    private static int nodeVendor(String nodeName)
    {
        try
        {
            Path vendorPath = Path.of("/sys/class/drm", nodeName, "device", "vendor");

            if (!Files.isReadable(vendorPath))
            {
                return 0;
            }

            String hex = Files.readString(vendorPath, StandardCharsets.UTF_8).trim().toLowerCase();

            if (hex.contains("0x10de"))
            {
                return 1;
            }

            if (hex.contains("0x1002"))
            {
                return 2;
            }

            if (hex.contains("0x8086"))
            {
                return 3;
            }
        }
        catch (Throwable ignored)
        {}

        return 0;
    }

    /** Whether ffmpeg can actually encode with this encoder, device flags and all. */
    private static boolean testEncode(String ffmpeg, String deviceFlag, String node, String encoder, boolean vaapiUpload)
    {
        try
        {
            List<String> command = new ArrayList<>();

            command.add(ffmpeg);
            command.add("-hide_banner");

            if (deviceFlag != null && node != null)
            {
                command.add(deviceFlag);
                command.add(node);
            }

            command.add("-f");
            command.add("lavfi");
            command.add("-i");
            command.add("nullsrc=size=128x128:rate=25");
            command.add("-t");
            command.add("0.5");

            if (vaapiUpload)
            {
                command.add("-vf");
                command.add("format=nv12,hwupload");
            }

            command.add("-c:v");
            command.add(encoder);
            command.add("-f");
            command.add("null");
            command.add("-");

            Process process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .start();

            process.getInputStream().readAllBytes();

            if (!process.waitFor(10, TimeUnit.SECONDS))
            {
                process.destroyForcibly();

                return false;
            }

            return process.exitValue() == 0;
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    /**
     * The OpenGL vendor, in the same numbering the render nodes use: 1 NVIDIA, 2 AMD, 3 Intel.
     * Read on the caller's thread, because GL strings need a current context.
     */
    public static int detectGlVendor()
    {
        try
        {
            if (GL.getCapabilities() == null)
            {
                return 0;
            }

            String vendor = (GL11.glGetString(GL11.GL_VENDOR) + " " + GL11.glGetString(GL11.GL_RENDERER)).toLowerCase();

            if (vendor.contains("nvidia") || vendor.contains("geforce") || vendor.contains("quadro"))
            {
                return 1;
            }

            if (vendor.contains("amd") || vendor.contains("ati") || vendor.contains("radeon"))
            {
                return 2;
            }

            if (vendor.contains("intel") || vendor.contains("uhd") || vendor.contains("iris") || vendor.contains("arc"))
            {
                return 3;
            }
        }
        catch (Throwable ignored)
        {}

        return 0;
    }

    /** Whether device probing can even work on this platform. */
    public static boolean isDeviceProbePlatform()
    {
        return OS.CURRENT == OS.LINUX;
    }

    private EncoderProbe()
    {}
}
