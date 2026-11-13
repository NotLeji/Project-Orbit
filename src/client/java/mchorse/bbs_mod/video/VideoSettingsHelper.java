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

    public static final int H264 = 0;
    public static final int HEVC = 1;
    public static final int AV1 = 2;
    public static final int VP9 = 3;

    public static final int GPU_AUTO = 0;
    public static final int NVIDIA = 1;
    public static final int AMD = 2;
    public static final int INTEL = 3;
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

        /* VP9 has no hardware encoder on consumer cards */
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
        return getGpuName(vendorMode());
    }

    public static String getGpuName(int vendor)
    {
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
        return getCodecName(codecMode());
    }

    public static String getCodecName(int codec)
    {
        switch (codec)
        {
            case HEVC: return "H.265 / HEVC";
            case AV1: return "AV1";
            case VP9: return "VP9";
            default: return "H.264";
        }
    }

    public static int codecMode()
    {
        if (BBSSettings.videoCodec == null)
        {
            return H264;
        }

        int val = BBSSettings.videoCodec.get();

        return (val < 0 || val > 3) ? H264 : val;
    }

    public static int vendorMode()
    {
        int vendor = BBSSettings.gpuVendor == null ? GPU_AUTO : BBSSettings.gpuVendor.get();

        if (vendor > 0)
        {
            return vendor;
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
                if (codec == HEVC) return EncoderProbe.nvencHevc ? "hevc_nvenc" : null;
                if (codec == AV1) return EncoderProbe.nvencAv1 ? "av1_nvenc" : null;
                if (codec == VP9) return null;
                return EncoderProbe.nvencH264 ? "h264_nvenc" : null;

            case AMD:
                if (OS.CURRENT == OS.LINUX)
                {
                    if (codec == HEVC) return EncoderProbe.vaapiHevc ? "hevc_vaapi" : null;
                    if (codec == AV1) return EncoderProbe.vaapiAv1 ? "av1_vaapi" : null;
                    if (codec == VP9) return null;
                    return EncoderProbe.vaapiH264 ? "h264_vaapi" : null;
                }

                if (codec == HEVC) return EncoderProbe.amfHevc ? "hevc_amf" : null;
                if (codec == AV1) return EncoderProbe.amfAv1 ? "av1_amf" : null;
                if (codec == VP9) return null;
                return EncoderProbe.amfH264 ? "h264_amf" : null;

            case INTEL:
                if (OS.CURRENT == OS.LINUX)
                {
                    if (codec == HEVC) return EncoderProbe.qsvHevc ? "hevc_qsv" : (EncoderProbe.vaapiHevc ? "hevc_vaapi" : null);
                    if (codec == AV1) return EncoderProbe.qsvAv1 ? "av1_qsv" : (EncoderProbe.vaapiAv1 ? "av1_vaapi" : null);
                    if (codec == VP9) return null;
                    return EncoderProbe.qsvH264 ? "h264_qsv" : (EncoderProbe.vaapiH264 ? "h264_vaapi" : null);
                }

                if (codec == HEVC) return EncoderProbe.qsvHevc ? "hevc_qsv" : null;
                if (codec == AV1) return EncoderProbe.qsvAv1 ? "av1_qsv" : null;
                if (codec == VP9) return null;
                return EncoderProbe.qsvH264 ? "h264_qsv" : null;
        }

        return null;
    }

    private static String probed(String params, int codec, int vendor, int quality)
    {
        String encoder = (codec == VP9) ? null : encoderFor(codec, vendor);

        if (encoder == null)
        {
            LOG.info("Hardware encoder for {} on {} not available, falling back to CPU/software encoding", getCodecName(codec), getGpuName(vendor));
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
            if (codec == HEVC)
            {
                encoderArgs = "-c:v hevc_nvenc -preset p4 -tune hq -rc constqp -qp " + quality + " -tag:v hvc1";
            }
            else if (codec == AV1)
            {
                encoderArgs = "-c:v av1_nvenc -preset p4 -tune hq -rc constqp -qp " + quality;
            }
            else
            {
                encoderArgs = "-c:v h264_nvenc -preset p4 -tune hq -rc constqp -qp " + quality;
            }
        }
        else if (vendor == AMD)
        {
            if (codec == HEVC)
            {
                encoderArgs = "-c:v hevc_amf -rc cqp -qp_i " + quality + " -qp_p " + quality + " -tag:v hvc1";
            }
            else if (codec == AV1)
            {
                encoderArgs = "-c:v av1_amf -rc cqp -qp_i " + quality + " -qp_p " + quality;
            }
            else
            {
                encoderArgs = "-c:v h264_amf -rc cqp -qp_i " + quality + " -qp_p " + quality;
            }
        }
        else
        {
            if (codec == HEVC)
            {
                encoderArgs = "-c:v hevc_qsv -global_quality " + quality + " -tag:v hvc1";
            }
            else if (codec == AV1)
            {
                encoderArgs = "-c:v av1_qsv -global_quality " + quality;
            }
            else
            {
                encoderArgs = "-c:v h264_qsv -global_quality " + quality;
            }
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

        String encoderArgs;
        if (codec == HEVC)
        {
            encoderArgs = "-c:v hevc_vaapi -qp " + quality + " -tag:v hvc1";
        }
        else if (codec == AV1)
        {
            encoderArgs = "-c:v av1_vaapi -qp " + quality;
        }
        else
        {
            encoderArgs = "-c:v h264_vaapi -qp " + quality;
        }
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

        String encoderArgs;
        if (codec == HEVC)
        {
            encoderArgs = "-c:v hevc_qsv -global_quality " + quality + " -tag:v hvc1";
        }
        else if (codec == AV1)
        {
            encoderArgs = "-c:v av1_qsv -global_quality " + quality;
        }
        else
        {
            encoderArgs = "-c:v h264_qsv -global_quality " + quality;
        }
        LOG.info("encoder: {} device={}", codec == HEVC ? "hevc_qsv" : "h264_qsv", device);

        return params.replaceAll("-c:v \\S+", encoderArgs).replaceAll("\\s+", " ").trim();
    }

    /**
     * Before the probe has answered, the vendor's encoder is tried on platforms where it needs no
     * device; the arguments are the same ones a probed pass would use.
     */
    private static String generic(String params, int codec, int vendor, int quality)
    {
        if (codec == VP9 || codec == AV1)
        {
            return cpu(params, codec, quality);
        }

        return nvencOrAmf(params, codec, quality, vendor);
    }

    public static String fallbackToCpu(String params, int codec, int quality)
    {
        return cpu(params, codec, quality);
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

        boolean probedEncoders = EncoderProbe.isDone() && !EncoderProbe.availableEncoders.isEmpty();

        if (codec == HEVC)
        {
            if (probedEncoders && !EncoderProbe.hasEncoder("libx265"))
            {
                LOG.warn("CPU encoder libx265 not found in ffmpeg; automatically falling back to libx264");
                params = params.replaceAll("-c:v \\S+", "-c:v libx264");
            }
            else
            {
                params = params.replaceAll("-c:v \\S+", "-c:v libx265 -tag:v hvc1");
            }
        }
        else if (codec == AV1)
        {
            if (probedEncoders && !EncoderProbe.hasEncoder("libsvtav1"))
            {
                if (EncoderProbe.hasEncoder("libaom-av1"))
                {
                    params = params.replaceAll("-c:v \\S+", "-c:v libaom-av1 -crf " + quality);
                    params = params.replaceAll("-preset \\S+", "");
                    params = params.replaceAll("-tune \\S+", "");
                }
                else if (EncoderProbe.hasEncoder("librav1e"))
                {
                    params = params.replaceAll("-c:v \\S+", "-c:v librav1e -qp " + quality);
                    params = params.replaceAll("-preset \\S+", "");
                    params = params.replaceAll("-tune \\S+", "");
                }
                else
                {
                    LOG.warn("No AV1 CPU encoder found in ffmpeg; automatically falling back to libx264");
                    params = params.replaceAll("-c:v \\S+", "-c:v libx264");
                }
            }
            else
            {
                params = params.replaceAll("-c:v \\S+", "-c:v libsvtav1");
                params = params.replaceAll("-preset \\S+", "");
                params = params.replaceAll("-tune \\S+", "");
                params = params.replaceAll("-qp \\d+", "-crf " + quality);
            }
        }
        else if (codec == VP9)
        {
            if (probedEncoders && !EncoderProbe.hasEncoder("libvpx-vp9"))
            {
                LOG.warn("CPU encoder libvpx-vp9 not found in ffmpeg; automatically falling back to libx264");
                params = params.replaceAll("-c:v \\S+", "-c:v libx264");
            }
            else
            {
                String audioCodec = (!probedEncoders || EncoderProbe.hasEncoder("libopus")) ? "libopus" : "libvorbis";
                params = params.replaceAll("-c:v \\S+", "-c:v libvpx-vp9 -b:v 0");
                params = params.replaceAll("-tune zerolatency", "-deadline realtime");
                params = params.replaceAll("-qp \\d+", "-crf " + quality);
                params = params.replaceAll("-c:a aac", "-c:a " + audioCodec);
                params = params.replaceAll("%NAME%\\.mp4", "%NAME%.webm");
            }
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
