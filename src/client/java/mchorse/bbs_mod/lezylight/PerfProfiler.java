package mchorse.bbs_mod.lezylight;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL33C;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.IntBuffer;
import java.util.ArrayDeque;
import java.util.Locale;

/**
 * Pass-by-pass GPU/CPU profiler enabled via {@code -Dlezylight.perf} or {@code -Dlezylight.perf.sweep}.
 */
public final class PerfProfiler
{
    private static final Logger LOG = LoggerFactory.getLogger("lezylight");
    private static final boolean ENABLED =
        Boolean.getBoolean("lezylight.perf") || Boolean.getBoolean("lezylight.perf.sweep");
    private static final boolean SWEEP = Boolean.getBoolean("lezylight.perf.sweep");
    private static final int REPORT_FRAMES = 300;
    private static final int SWEEP_CONFIG_FRAMES = 120;
    private static final int SECTIONS = Section.values().length;

    @SuppressWarnings("unchecked")
    private static final ArrayDeque<Integer>[] pending = new ArrayDeque[SECTIONS];
    private static final ArrayDeque<Integer> freeElapsed = new ArrayDeque<>();
    private static final ArrayDeque<Integer> freeTimestamp = new ArrayDeque<>();
    private static final ArrayDeque<long[]> framePairs = new ArrayDeque<>();
    private static final int[] activeQuery = new int[SECTIONS];
    private static final long[] cpuStart = new long[SECTIONS];
    private static final long[] gpuNanos = new long[SECTIONS];
    private static final long[] cpuNanos = new long[SECTIONS];
    private static final int[] samples = new int[SECTIONS];
    private static final long[] sweepFrameNanos = new long[SweepConfig.values().length];
    private static final long[] sweepFps = new long[SweepConfig.values().length];
    private static final int[] sweepFrames = new int[SweepConfig.values().length];
    private static final IntBuffer queryScratch = BufferUtils.createIntBuffer(1);

    private static long frameTotalNanos;
    private static int frameTotalSamples;
    private static long fpsSum;
    private static int frames;
    private static int sweepIndex = -1;
    private static int lastSweepIndex = -1;
    private static boolean announced;

    static
    {
        for (int i = 0; i < SECTIONS; i++)
        {
            pending[i] = new ArrayDeque<>();
        }
    }


    /**
     * Polls completed queries, rotates sweep config, and issues frame-start timestamp.
     */
    public static void frame()
    {
        if (!ENABLED)
        {
            return;
        }

        if (!announced)
        {
            announced = true;
            LOG.info("[perf] profiler active (sweep={})", SWEEP);
        }

        poll();

        if (SWEEP)
        {
            int index = (frames / SWEEP_CONFIG_FRAMES) % SweepConfig.values().length;

            if (index != lastSweepIndex)
            {
                if (lastSweepIndex >= 0 && sweepFrames[lastSweepIndex] > 0)
                {
                    logWindow(SweepConfig.values()[lastSweepIndex], lastSweepIndex);
                }

                lastSweepIndex = index;
            }

            sweepIndex = index;
        }

        fpsSum += MinecraftClient.getInstance().getCurrentFps();
        frames++;

        int id = allocQuery(true);

        GL33C.glQueryCounter(id, GL33C.GL_TIMESTAMP);
        framePairs.addLast(new long[] {id, -1});
    }


    /**
     * Issues frame-end timestamp after all measured LAST passes.
     */
    public static void endFrame()
    {
        if (!ENABLED || framePairs.isEmpty())
        {
            return;
        }

        long[] pair = framePairs.peekLast();

        if (pair[1] == -1)
        {
            int id = allocQuery(true);

            GL33C.glQueryCounter(id, GL33C.GL_TIMESTAMP);
            pair[1] = id;
        }
    }


    /**
     * Starts timing {@code section}.
     */
    public static void begin(Section section)
    {
        if (!ENABLED)
        {
            return;
        }

        cpuStart[section.ordinal()] = System.nanoTime();

        if (section.gpu)
        {
            if (currentElapsedQuery() != 0)
            {
                activeQuery[section.ordinal()] = 0;

                return;
            }

            int id = allocQuery(false);

            GL33C.glBeginQuery(GL33C.GL_TIME_ELAPSED, id);
            activeQuery[section.ordinal()] = id;
        }
    }


    /**
     * Ends timing {@code section}.
     */
    public static void end(Section section)
    {
        if (!ENABLED)
        {
            return;
        }

        cpuNanos[section.ordinal()] += System.nanoTime() - cpuStart[section.ordinal()];

        if (section.gpu)
        {
            int id = activeQuery[section.ordinal()];

            if (id != 0 && currentElapsedQuery() == id)
            {
                GL33C.glEndQuery(GL33C.GL_TIME_ELAPSED);
                pending[section.ordinal()].addLast(id);
            }

            activeQuery[section.ordinal()] = 0;
        }
        else
        {
            samples[section.ordinal()]++;
        }
    }


    /**
     * Returns whether differential sweep mode suppresses {@code feature} this window.
     */
    public static boolean skip(Feature feature)
    {
        if (!SWEEP)
        {
            return false;
        }

        return SweepConfig.values()[sweepIndex].off == feature;
    }


    private static int currentElapsedQuery()
    {
        queryScratch.clear();
        GL33C.glGetQueryiv(GL33C.GL_TIME_ELAPSED, GL33C.GL_CURRENT_QUERY, queryScratch);

        return queryScratch.get(0);
    }


    private static int allocQuery(boolean timestamp)
    {
        Integer id = timestamp ? freeTimestamp.poll() : freeElapsed.poll();

        return id != null ? id : GL33C.glGenQueries();
    }


    private static void poll()
    {
        for (int s = 0; s < SECTIONS; s++)
        {
            if (!Section.values()[s].gpu)
            {
                continue;
            }

            while (!pending[s].isEmpty())
            {
                int id = pending[s].peek();

                if (GL33C.glGetQueryObjecti(id, GL33C.GL_QUERY_RESULT_AVAILABLE) != GL33C.GL_TRUE)
                {
                    break;
                }

                gpuNanos[s] += GL33C.glGetQueryObjecti64(id, GL33C.GL_QUERY_RESULT);
                samples[s]++;
                pending[s].poll();
                freeElapsed.add(id);
            }
        }

        while (!framePairs.isEmpty())
        {
            long[] pair = framePairs.peek();

            if (pair[1] == -1
                || GL33C.glGetQueryObjecti((int) pair[0], GL33C.GL_QUERY_RESULT_AVAILABLE) != GL33C.GL_TRUE
                || GL33C.glGetQueryObjecti((int) pair[1], GL33C.GL_QUERY_RESULT_AVAILABLE) != GL33C.GL_TRUE)
            {
                break;
            }

            long total = GL33C.glGetQueryObjecti64((int) pair[1], GL33C.GL_QUERY_RESULT)
                - GL33C.glGetQueryObjecti64((int) pair[0], GL33C.GL_QUERY_RESULT);

            if (total > 0)
            {
                frameTotalNanos += total;
                frameTotalSamples++;

                if (SWEEP)
                {
                    sweepFrameNanos[sweepIndex] += total;
                }
            }

            if (SWEEP)
            {
                sweepFps[sweepIndex] += MinecraftClient.getInstance().getCurrentFps();
                sweepFrames[sweepIndex]++;
            }

            freeTimestamp.add((int) pair[0]);
            freeTimestamp.add((int) pair[1]);
            framePairs.poll();
        }

        if (!SWEEP && frames >= REPORT_FRAMES)
        {
            logReport();
        }
    }


    private static void logReport()
    {
        StringBuilder sb = new StringBuilder("[perf] frames=").append(frames)
            .append(" fps=").append(fpsSum / frames)
            .append(" lamps=").append(LightRegistry.getLights().size())
            .append(" frameGPU=").append(ms(frameTotalNanos, frameTotalSamples)).append(" ms |");

        for (Section section : Section.values())
        {
            int i = section.ordinal();

            sb.append(' ').append(section.name()).append('=');

            if (section.gpu)
            {
                sb.append(ms(gpuNanos[i], samples[i])).append("ms GPU / ");
            }

            sb.append(ms(cpuNanos[i], samples[i])).append("ms CPU |");
        }

        LOG.info(sb.toString());
        reset();
    }


    private static void logWindow(SweepConfig config, int i)
    {
        LOG.info("[perf-sweep] {} = {} ms GPU @ {} fps ({} frames)",
            config.name(), ms(sweepFrameNanos[i], sweepFrames[i]),
            sweepFps[i] / sweepFrames[i], sweepFrames[i]);

        sweepFrameNanos[i] = 0;
        sweepFps[i] = 0;
        sweepFrames[i] = 0;
    }


    private static String ms(long nanos, int count)
    {
        if (count == 0)
        {
            return "0.00";
        }

        return String.format(Locale.ROOT, "%.2f", nanos / 1_000_000D / count);
    }


    private static void reset()
    {
        for (int i = 0; i < SECTIONS; i++)
        {
            gpuNanos[i] = 0;
            cpuNanos[i] = 0;
            samples[i] = 0;
        }

        frameTotalNanos = 0;
        frameTotalSamples = 0;
        fpsSum = 0;
        frames = 0;
    }


    private PerfProfiler()
    {}


    /**
     * Profiled pipeline sections.
     */
    public enum Section
    {
        SHADOWS(true),
        PACK_UPLOAD(true),
        MASKS(true),
        COMPOSITE(true),
        VOLUMETRIC(true),
        REGISTRY(false),
        EFFECTS(false);

        final boolean gpu;


        Section(boolean gpu)
        {
            this.gpu = gpu;
        }
    }


    /**
     * Features toggleable by differential sweep profiling.
     */
    public enum Feature
    {
        SHADOWS,
        MASKS,
        COMPOSITE,
        VOLUMETRIC,
        PACK_LIGHTS
    }


    private enum SweepConfig
    {
        ALL_ON(null),
        NO_SHADOWS(Feature.SHADOWS),
        NO_PACK(Feature.PACK_LIGHTS),
        NO_MASKS(Feature.MASKS),
        NO_COMPOSITE(Feature.COMPOSITE),
        NO_VOLUMETRIC(Feature.VOLUMETRIC);

        final Feature off;


        SweepConfig(Feature off)
        {
            this.off = off;
        }
    }
}
