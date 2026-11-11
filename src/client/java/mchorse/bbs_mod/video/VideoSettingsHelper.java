package mchorse.bbs_mod.video;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.utils.OS;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Turns the video settings into the encoder arguments ffmpeg is given: which codec, which hardware
 * engine, and the constant-quality knob that engine understands.
 *
 * <p>The probe answers what the host can really do; until it has, the CPU is the only answer on
 * platforms that need a device, and the vendor's own encoder is tried on the others.</p>
 */
public final class VideoSettingsHelper
{
    private static final Logger LOG = LogManager.getLogger("bbs");

    /** Set by the fallback dialog: the next export renders on the CPU, then this clears itself. */
    public static volatile boolean forceCpuOnce;

    private static final int H264 = 0;
    private static final int HEVC = 1;
    private static final int VP9 = 2;

    private static final int NVIDIA = 1;
    private static final int AMD = 2;
    private static final int INTEL = 3;

    /**
     * Rewrites the argument string the recorder is about to run: cpu tuning is stripped when a
     * hardware encoder takes over, and the encoder arguments are replaced with the matching set.
     */
    public static String apply(String params)
    {
        if (params == null || params.isEmpty())
        {
            return params;
        }

        int codec = codecMode();
        int quality = BBSSettings.videoCqp.get();
        int vendor = vendorMode();

        if (forceCpuOnce || !Boolean.TRUE.equals(BBSSettings.hardwareAcceleration.get()))
        {
            forceCpuOnce = false;

            return cpu(params, codec, quality);
        }

        if (!EncoderProbe.isDone())
        {
            /* Linux hardware needs devices probed and tested; elsewhere the vendor encoder is a
             * fair bet. */
            if (EncoderProbe.isDeviceProbePlatform() || vendor == 0)
            {
                return cpu(params, codec, quality);
            }

            return generic(params, codec, vendor, quality);
        }

        if (!EncoderProbe.succeeded)
        {
            return cpu(params, codec, quality);
        }

        return probed(params, codec, vendor, quality);
    }

    /**
     * Whether the export is about to ask for hardware that this host does not have. False while
     * the answer is not known yet, so the dialog never blocks an export over a guess.
     */
    public static boolean isHwAccelUnsupported()
    {
        if (forceCpuOnce || !Boolean.TRUE.equals(BBSSettings.hardwareAcceleration.get()))
        {
            return false;
        }

        int codec = codecMode();

        /* VP9 has no hardware encoder on consumer cards of any of the three vendors. */
        if (codec == VP9)
        {
            return true;
        }

        if (!EncoderProbe.isDone() || !EncoderProbe.succeeded)
        {
            return false;
        }

        return encoderFor(codec, vendorMode()) == null;
    }

    public static String getGpuName()
    {
        int vendor = vendorMode();

        switch (vendor)
        {
            case NVIDIA: return "NVIDIA (NVENC)";
            case AMD: return OS.CURRENT == OS.LINUX ? "AMD (VA-API)" : "AMD (AMF)";
            case INTEL: return OS.CURRENT == OS.LINUX ? "Intel (QSV/VA-API)" : "Intel (QSV)";
            default: return "GPU";
        }
    }

    public static String getCodecName()
    {
        switch (codecMode())
        {
            case HEVC: return "H.265 / HEVC";
            case VP9: return "VP9";
            default: return "H.264";
        }
    }

    private static int codecMode()
    {
        String codec = BBSSettings.videoCodec == null ? "auto" : BBSSettings.videoCodec.get();

        if (codec == null)
        {
            return H264;
        }

        switch (codec.trim().toLowerCase())
        {
            case "h265":
            case "h.265":
            case "hevc":
                return HEVC;

            case "vp9":
            case "webm":
                return VP9;

            default:
                return H264;
        }
    }

    private static int vendorMode()
    {
        String vendor = BBSSettings.gpuVendor == null ? "auto" : BBSSettings.gpuVendor.get();

        if (vendor != null)
        {
            switch (vendor.trim().toLowerCase())
            {
                case "nvidia": return NVIDIA;
                case "amd": return AMD;
                case "intel": return INTEL;
            }
        }

        if (EncoderProbe.glVendor != 0)
        {
            return EncoderProbe.glVendor;
        }

        return EncoderProbe.nodeVendor;
    }

    /** The hardware encoder the probe actually tested, or null when the CPU has to do it. */
    private static String encoderFor(int codec, int vendor)
    {
        switch (vendor)
        {
            case NVIDIA:
                return codec == HEVC ? (EncoderProbe.nvencHevc ? "hevc_nvenc" : null) : (EncoderProbe.nvencH264 ? "h264_nvenc" : null);

            case AMD:
                if (OS.CURRENT == OS.LINUX)
                {
                    return (codec == HEVC ? EncoderProbe.vaapiHevc : EncoderProbe.vaapiH264) ? (codec == HEVC ? "hevc_vaapi" : "h264_vaapi") : null;
                }

                return codec == HEVC ? (EncoderProbe.amfHevc ? "hevc_amf" : null) : (EncoderProbe.amfH264 ? "h264_amf" : null);

            case INTEL:
                if (OS.CURRENT == OS.LINUX)
                {
                    boolean qsv = codec == HEVC ? EncoderProbe.qsvHevc : EncoderProbe.qsvH264;

                    if (qsv)
                    {
                        return codec == HEVC ? "hevc_qsv" : "h264_qsv";
                    }

                    boolean vaapi = codec == HEVC ? EncoderProbe.vaapiHevc : EncoderProbe.vaapiH264;

                    return vaapi ? (codec == HEVC ? "hevc_vaapi" : "h264_vaapi") : null;
                }

                return codec == HEVC ? (EncoderProbe.qsvHevc ? "hevc_qsv" : null) : (EncoderProbe.qsvH264 ? "h264_qsv" : null);
        }

        return null;
    }

    private static String probed(String params, int codec, int vendor, int quality)
    {
        String encoder = codec == VP9 ? null : encoderFor(codec, vendor);

        if (encoder == null)
        {
            return cpu(params, codec, quality);
        }

        if (encoder.endsWith("_vaapi"))
        {
            return vaapi(params, codec, quality, EncoderProbe.vaapiDevice);
        }

        if (encoder.endsWith("_qsv") && OS.CURRENT == OS.LINUX)
        {
            return qsv(params, codec, quality, EncoderProbe.qsvDevice);
        }

        return nvencOrAmf(params, codec, quality, vendor);
    }

    private static String nvencOrAmf(String params, int codec, int quality, int vendor)
    {
        params = stripCpuTuning(params);

        String encoderArgs;

        if (vendor == NVIDIA)
        {
            encoderArgs = codec == HEVC
                ? "-c:v hevc_nvenc -preset p4 -tune hq -rc constqp -qp " + quality + " -tag:v hvc1"
                : "-c:v h264_nvenc -preset p4 -tune hq -rc constqp -qp " + quality;
        }
        else if (vendor == AMD)
        {
            encoderArgs = codec == HEVC
                ? "-c:v hevc_amf -rc cqp -qp_i " + quality + " -qp_p " + quality + " -tag:v hvc1"
                : "-c:v h264_amf -rc cqp -qp_i " + quality + " -qp_p " + quality;
        }
        else
        {
            encoderArgs = codec == HEVC
                ? "-c:v hevc_qsv -global_quality " + quality + " -tag:v hvc1"
                : "-c:v h264_qsv -global_quality " + quality;
        }

        LOG.info("encoder: {} (probed)", encoderArgs.split(" ")[1]);

        return params.replaceAll("-c:v \\S+", encoderArgs).replaceAll("\\s+", " ").trim();
    }

    private static String vaapi(String params, int codec, int quality, String device)
    {
        if (device == null || device.isEmpty() || !params.contains("-vf %FILTERS%"))
        {
            return cpu(params, codec, quality);
        }

        params = stripCpuTuning(params);
        params = params.replaceAll("-pix_fmt (?!bgr24)\\S+", "");
        params = params.replace("-vf %FILTERS%", "-vaapi_device " + device + " -vf %FILTERS%,format=nv12,hwupload");

        String encoderArgs = codec == HEVC
            ? "-c:v hevc_vaapi -qp " + quality + " -tag:v hvc1"
            : "-c:v h264_vaapi -qp " + quality;

        LOG.info("encoder: {} device={}", codec == HEVC ? "hevc_vaapi" : "h264_vaapi", device);

        return params.replaceAll("-c:v \\S+", encoderArgs).replaceAll("\\s+", " ").trim();
    }

    private static String qsv(String params, int codec, int quality, String device)
    {
        if (device == null || device.isEmpty() || !params.contains("-vf %FILTERS%"))
        {
            return cpu(params, codec, quality);
        }

        params = stripCpuTuning(params);
        params = params.replace("-vf %FILTERS%", "-qsv_device " + device + " -vf %FILTERS%");

        String encoderArgs = codec == HEVC
            ? "-c:v hevc_qsv -global_quality " + quality + " -tag:v hvc1"
            : "-c:v h264_qsv -global_quality " + quality;

        LOG.info("encoder: {} device={}", codec == HEVC ? "hevc_qsv" : "h264_qsv", device);

        return params.replaceAll("-c:v \\S+", encoderArgs).replaceAll("\\s+", " ").trim();
    }

    /**
     * Before the probe has answered, the vendor's encoder is tried on platforms where it needs no
     * device; the arguments are the same ones a probed pass would use.
     */
    private static String generic(String params, int codec, int vendor, int quality)
    {
        if (codec == VP9)
        {
            return cpu(params, codec, quality);
        }

        return nvencOrAmf(params, codec, quality, vendor);
    }

    private static String cpu(String params, int codec, int quality)
    {
        if (params.contains("-qp "))
        {
            params = params.replaceAll("-qp \\d+", "-qp " + quality);
        }
        else if (params.contains("-crf "))
        {
            params = params.replaceAll("-crf \\d+", "-crf " + quality);
        }

        if (codec == HEVC)
        {
            params = params.replaceAll("-c:v \\S+", "-c:v libx265 -tag:v hvc1");
        }
        else if (codec == VP9)
        {
            params = params.replaceAll("-c:v \\S+", "-c:v libvpx-vp9 -b:v 0");
            params = params.replaceAll("-tune zerolatency", "-deadline realtime");
            params = params.replaceAll("-qp \\d+", "-crf " + quality);
            params = params.replaceAll("%NAME%\\.mp4", "%NAME%.webm");
        }
        else
        {
            params = params.replaceAll("-c:v \\S+", "-c:v libx264");
        }

        return params.replaceAll("\\s+", " ").trim();
    }

    private static String stripCpuTuning(String params)
    {
        return params
            .replaceAll("-preset \\S+", "")
            .replaceAll("-tune \\S+", "")
            .replaceAll("-qp \\d+", "")
            .replaceAll("-crf \\d+", "");
    }

    private VideoSettingsHelper()
    {}
}
