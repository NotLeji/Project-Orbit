package mchorse.bbs_mod.utils.async;

import mchorse.bbs_mod.utils.BBSExecutors;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.manager.FolderManager;

import java.util.Collection;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Static facade over {@link KeyCache} for the repository layer: a single daemon worker thread does
 * the disk walking, and results are handed back on the main executor the client configures.
 *
 * <p>Lives in the common source set because the folder managers are shared: the client only supplies
 * its main-thread executor, and an unconfigured server falls back to running callbacks inline.</p>
 */
public final class DataKeysCache
{
    private static final Executor WORKER = BBSExecutors.createSerialExecutor(BBSExecutors.io());

    /* Read through on every hand-off, so configuring it after the first use still takes effect. */
    private static volatile Executor main = Runnable::run;

    private static final KeyCache CACHE = new KeyCache(
        System::currentTimeMillis, WORKER, (task) -> main.execute(task)
    );

    /**
     * Sets the executor that delivers results back to the game thread. Called once from the client
     * initializer with {@code MinecraftClient.getInstance()::execute}.
     */
    public static void setMainExecutor(Executor executor)
    {
        main = executor == null ? Runnable::run : executor;
    }

    public static void requestKeys(FolderManager<?> manager, Consumer<Collection<String>> callback)
    {
        try
        {
            CACHE.requestKeys(manager, manager::getKeys, callback);
        }
        catch (Throwable t)
        {
            BBSLog.warnOnce("keys:req:" + t.getClass().getSimpleName(), "CACHE", "KEYS_FAIL", "err", t.getMessage());

            callback.accept(manager.getKeys());
        }
    }

    public static void clear()
    {
        CACHE.clear();
    }


    public static void invalidate(FolderManager<?> manager)
    {
        CACHE.invalidate(manager);
    }

    private DataKeysCache()
    {}
}
