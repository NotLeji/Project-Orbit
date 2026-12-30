package mchorse.bbs_mod.graphics.texture;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.utils.BBSLog;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.IntSupplier;

/**
 * Budgeted render-thread queue for GL texture uploads produced on background workers.
 *
 * <p>Every queued task carries a generation token and an {@code onDiscard} callback so
 * stale, cleared, or cancelled uploads always release native {@code Pixels} buffers cleanly
 * without uploading stale textures to OpenGL.</p>
 */
public final class TextureUploadQueue
{
    public static final long BUDGET_NANOS = 3_000_000L;

    private static final Queue<UploadTask> QUEUE = new ConcurrentLinkedQueue<>();


    public static void add(int generation, IntSupplier currentGeneration, Runnable upload, Runnable onDiscard)
    {
        QUEUE.add(new UploadTask(generation, currentGeneration, upload, onDiscard));
    }


    public static int size()
    {
        return QUEUE.size();
    }


    public static void drain()
    {
        drain(BBSModClient.isCapturingFrames());
    }


    public static void drain(boolean ignoreBudget)
    {
        if (QUEUE.isEmpty())
        {
            return;
        }

        long start = System.nanoTime();
        UploadTask task;

        while ((task = QUEUE.poll()) != null)
        {
            if (task.generation != task.currentGeneration.getAsInt())
            {
                runQuietly(task.onDiscard, "discard_stale");

                continue;
            }

            try
            {
                task.upload.run();
            }
            catch (Exception e)
            {
                BBSLog.warnOnce("tex:upload:" + e.getClass().getSimpleName(), "TEXTURE", "UPLOAD_FAIL", "err", e.getClass().getSimpleName(), "errMsg", e.getMessage());
                runQuietly(task.onDiscard, "discard_err");
            }

            if (!ignoreBudget && System.nanoTime() - start >= BUDGET_NANOS)
            {
                break;
            }
        }
    }


    public static void clear()
    {
        UploadTask task;

        while ((task = QUEUE.poll()) != null)
        {
            runQuietly(task.onDiscard, "discard_clear");
        }
    }


    private static void runQuietly(Runnable runnable, String event)
    {
        if (runnable == null)
        {
            return;
        }

        try
        {
            runnable.run();
        }
        catch (Exception e)
        {
            BBSLog.warnOnce("tex:discard:" + event + ":" + e.getClass().getSimpleName(), "TEXTURE", "DISCARD_FAIL", "event", event, "err", e.getMessage());
        }
    }


    private TextureUploadQueue()
    {}


    private record UploadTask(int generation, IntSupplier currentGeneration, Runnable upload, Runnable onDiscard)
    {}
}
