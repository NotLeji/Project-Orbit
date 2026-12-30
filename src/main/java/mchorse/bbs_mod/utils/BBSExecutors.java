package mchorse.bbs_mod.utils;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Centralized bounded daemon thread pools shared across BBS subsystems.
 *
 * <p>Separating CPU-bound work (pixel compositing, model parsing, keyframe math) from
 * blocking I/O (network/disk skin fetches, font reads, thumbnail disk cache, saves)
 * prevents unbounded thread creation and keeps frame times predictable.</p>
 */
public final class BBSExecutors
{
    private static final int CPU_THREADS = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
    private static final int IO_THREADS = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors()));

    private static ExecutorService cpuPool;
    private static ExecutorService ioPool;
    private static ScheduledExecutorService schedulerPool;


    public static int cpuThreads()
    {
        return CPU_THREADS;
    }


    public static synchronized ExecutorService cpu()
    {
        if (cpuPool == null || cpuPool.isShutdown())
        {
            cpuPool = Executors.newFixedThreadPool(CPU_THREADS, namedDaemonFactory("BBS-CPU-", Thread.NORM_PRIORITY - 1));
        }

        return cpuPool;
    }


    public static synchronized ExecutorService io()
    {
        if (ioPool == null || ioPool.isShutdown())
        {
            ioPool = Executors.newFixedThreadPool(IO_THREADS, namedDaemonFactory("BBS-IO-", Thread.NORM_PRIORITY - 1));
        }

        return ioPool;
    }


    public static synchronized ScheduledExecutorService scheduler()
    {
        if (schedulerPool == null || schedulerPool.isShutdown())
        {
            schedulerPool = Executors.newSingleThreadScheduledExecutor(namedDaemonFactory("BBS-Scheduler-", Thread.NORM_PRIORITY - 1));
        }

        return schedulerPool;
    }


    /**
     * Wraps a shared backing executor with a strict FIFO single-at-a-time lane so writers keep
     * deterministic ordering without owning a dedicated thread that leaks on reload.
     */
    public static Executor createSerialExecutor(Executor backing)
    {
        return new SerialExecutor(() -> backing);
    }


    /**
     * Supplier variant that resolves the current active pool on every submission, so lanes stay
     * usable even after {@link #shutdown()} restarts pools cleanly.
     */
    public static Executor createSerialExecutor(Supplier<Executor> backingSupplier)
    {
        return new SerialExecutor(backingSupplier);
    }


    public static synchronized void shutdown()
    {
        if (cpuPool != null)
        {
            cpuPool.shutdownNow();
            cpuPool = null;
        }

        if (ioPool != null)
        {
            ioPool.shutdownNow();
            ioPool = null;
        }

        if (schedulerPool != null)
        {
            schedulerPool.shutdownNow();
            schedulerPool = null;
        }
    }


    private static ThreadFactory namedDaemonFactory(String prefix, int priority)
    {
        AtomicInteger counter = new AtomicInteger();

        return (runnable) ->
        {
            Thread thread = new Thread(runnable, prefix + counter.incrementAndGet());

            thread.setDaemon(true);
            thread.setPriority(priority);

            return thread;
        };
    }


    private BBSExecutors()
    {}


    private static final class SerialExecutor implements Executor
    {
        private final Supplier<Executor> backingSupplier;
        private final Queue<Runnable> tasks = new ArrayDeque<>();

        private Runnable active;


        private SerialExecutor(Supplier<Executor> backingSupplier)
        {
            this.backingSupplier = backingSupplier;
        }


        @Override
        public synchronized void execute(Runnable command)
        {
            if (command == null)
            {
                return;
            }

            this.tasks.offer(() ->
            {
                try
                {
                    command.run();
                }
                finally
                {
                    this.scheduleNext();
                }
            });

            if (this.active == null)
            {
                this.scheduleNext();
            }
        }


        private synchronized void scheduleNext()
        {
            while ((this.active = this.tasks.poll()) != null)
            {
                try
                {
                    this.backingSupplier.get().execute(this.active);

                    return;
                }
                catch (RuntimeException e)
                {
                    this.active = null;
                }
            }
        }
    }
}
