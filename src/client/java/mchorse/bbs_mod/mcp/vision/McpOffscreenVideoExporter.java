package mchorse.bbs_mod.mcp.vision;

import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.FlawlessFrames;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.VideoExportSession;
import mchorse.bbs_mod.mcp.workspace.McpWorkspace;
import mchorse.bbs_mod.utils.FFMpegUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.video.VideoSettingsHelper;
import net.minecraft.client.render.RenderTickCounter;

import java.io.File;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Offscreen background video exporter piping AI workspace frames into FFmpeg without touching user UI.
 */
public class McpOffscreenVideoExporter
{
    private static final McpOffscreenVideoExporter INSTANCE = new McpOffscreenVideoExporter();

    private volatile boolean exporting = false;
    private String filmId = "";
    private Project film;
    private int startTick;
    private int endTick;
    private int width;
    private int height;
    private float fps;
    private int currentFrame;
    private int totalFrames;
    private String movieName = "";
    private String lastError = "";
    private Process process;
    private OutputStream stdin;


    public static McpOffscreenVideoExporter getInstance()
    {
        return INSTANCE;
    }


    public static int[] clampEvenDimensions(int width, int height)
    {
        int clampedW = McpCameraPose.clampWidth(width) & ~1;
        int clampedH = McpCameraPose.clampHeight(height) & ~1;

        return new int[] {clampedW, clampedH};
    }


    public static List<String> buildFfmpegArgs(
        String ffmpegExe,
        String rawParams,
        int width,
        int height,
        float fps,
        String movieName
    )
    {
        String params = BBSSettings.videoCqp != null ? VideoSettingsHelper.apply(rawParams) : rawParams;
        List<String> args = new ArrayList<>();
        args.add(ffmpegExe);

        for (String token : params.split(" "))
        {
            if (token.isEmpty())
            {
                continue;
            }

            String arg = token
                .replace("%WIDTH%", String.valueOf(width))
                .replace("%HEIGHT%", String.valueOf(height))
                .replace("%FPS%", String.valueOf(fps))
                .replace("%NAME%", movieName)
                .replace("%FILTERS%", "null");
            args.add(arg);
        }

        return args;
    }


    private McpOffscreenVideoExporter()
    {}


    public boolean isExporting()
    {
        return this.exporting;
    }


    public float getProgress()
    {
        if (this.totalFrames <= 0)
        {
            return 0F;
        }

        return Math.max(0F, Math.min(1F, (float) this.currentFrame / (float) this.totalFrames));
    }


    public synchronized JsonObject startExport(Project film, int startTick, int endTick, int width, int height, float fps, String requestedName)
    {
        if (this.exporting)
        {
            throw new IllegalStateException("An offscreen AI export is already in progress");
        }

        if (film == null)
        {
            throw new IllegalArgumentException("Film may not be null");
        }

        int durationTicks = endTick - startTick;

        if (durationTicks <= 0)
        {
            throw new IllegalStateException("Film export duration must be > 0 ticks");
        }

        int[] dims = clampEvenDimensions(width, height);
        int clampedW = dims[0];
        int clampedH = dims[1];
        float clampedFps = Math.max(10F, Math.min(240F, fps));
        int frames = Math.max(1, (int) Math.round(durationTicks * (clampedFps / 20D)));

        File folder = BBSRendering.getVideoFolder();
        folder.mkdirs();

        String format = BBSSettings.videoExportFilenameFormat != null ? BBSSettings.videoExportFilenameFormat.get() : "{name}";
        String name = requestedName != null && !requestedName.isEmpty()
            ? requestedName.replace("/", "_").replace("..", "_")
            : VideoExportSession.uniqueName(folder, StringUtils.resolveExportFilename(format, film.getId(), clampedW, clampedH, Math.round(clampedFps), durationTicks));

        String rawArgs = BBSSettings.videoArguments != null
            ? BBSSettings.videoArguments.get()
            : BBSSettings.DEFAULT_FFMPEG_ARGUMENTS;
        List<String> cmd = buildFfmpegArgs(FFMpegUtils.getFFMPEG(), rawArgs, clampedW, clampedH, clampedFps, name);

        try
        {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.directory(folder);
            pb.redirectErrorStream(true);
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            this.process = pb.start();
            this.stdin = this.process.getOutputStream();
        }
        catch (Exception e)
        {
            this.lastError = e.getMessage();
            throw new RuntimeException("Failed to start FFmpeg offscreen export: " + e.getMessage(), e);
        }

        this.film = film;
        this.filmId = film.getId();
        this.startTick = startTick;
        this.endTick = endTick;
        this.width = clampedW;
        this.height = clampedH;
        this.fps = clampedFps;
        this.movieName = name;
        this.currentFrame = 0;
        this.totalFrames = frames;
        this.lastError = "";
        this.exporting = true;
        FlawlessFrames.setActive("mcp_offscreen", true);

        return this.getStatusJson();
    }


    public synchronized void stepFrame(RenderTickCounter tickCounter)
    {
        if (!this.exporting)
        {
            return;
        }

        try
        {
            double tickPos = this.startTick + (this.currentFrame * 20D) / this.fps;
            int tick = (int) Math.floor(tickPos);
            float subTick = (float) (tickPos - tick);

            McpWorkspace ws = McpWorkspace.getDefault();
            ws.seek(tick, subTick);
            McpCameraPose pose = McpWorkspace.evaluateFilmCameraPose(
                this.film,
                tick,
                subTick,
                this.width,
                this.height,
                true,
                false,
                ws.getController() != null ? ws.getController().getEntities() : null
            );

            byte[] bgr = McpVisionRenderer.captureBgrImmediate(pose, tickCounter);
            this.stdin.write(bgr);
            this.currentFrame++;

            if (this.currentFrame >= this.totalFrames)
            {
                this.finish(false);
            }
        }
        catch (Throwable t)
        {
            this.lastError = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
            this.finish(true);
        }
    }


    public synchronized boolean cancel()
    {
        if (!this.exporting)
        {
            return false;
        }

        this.finish(true);

        return true;
    }


    public synchronized JsonObject getStatusJson()
    {
        JsonObject out = new JsonObject();
        out.addProperty("exporting", this.exporting);
        out.addProperty("offscreen", true);
        out.addProperty("filmId", this.filmId);
        out.addProperty("currentFrame", this.currentFrame);
        out.addProperty("totalFrames", this.totalFrames);
        out.addProperty("progress", this.getProgress());
        out.addProperty("movieName", this.movieName);
        out.addProperty("width", this.width);
        out.addProperty("height", this.height);
        out.addProperty("fps", this.fps);
        out.addProperty("videoFolder", BBSRendering.getVideoFolder().getAbsolutePath());

        if (!this.lastError.isEmpty())
        {
            out.addProperty("lastError", this.lastError);
        }

        return out;
    }


    private void finish(boolean destroyNow)
    {
        this.exporting = false;
        FlawlessFrames.setActive("mcp_offscreen", false);

        try
        {
            if (this.stdin != null)
            {
                this.stdin.flush();
                this.stdin.close();
            }
        }
        catch (Exception ignored)
        {}

        Process proc = this.process;
        this.stdin = null;
        this.process = null;
        this.film = null;

        if (proc != null)
        {
            if (destroyNow)
            {
                proc.destroyForcibly();
            }
            else
            {
                Thread reaper = new Thread(() ->
                {
                    try
                    {
                        if (!proc.waitFor(15L, TimeUnit.SECONDS))
                        {
                            proc.destroyForcibly();
                        }
                    }
                    catch (InterruptedException e)
                    {
                        Thread.currentThread().interrupt();
                        proc.destroyForcibly();
                    }
                }, "BBS-MCP-FFmpeg-Reaper");
                reaper.setDaemon(true);
                reaper.start();
            }
        }
    }
}
