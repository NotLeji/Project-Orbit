package mchorse.bbs_mod.cubic.model;

import mchorse.bbs_mod.utils.BBSExecutors;
import mchorse.bbs_mod.utils.BBSLog;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded multi-worker LIFO model loader with queue deduplication backed by {@link BBSExecutors#cpu()}.
 *
 * <p>Keys are taken newest first so models visible on screen load ahead of scrolled-past entries.
 * Duplicate keys already queued are ignored, and each loaded model receives its own isolated
 * {@code MolangParser} via {@link ModelManager#loadModel(String, int)}.</p>
 */
public class ModelLoader
{
    private final ModelManager manager;
    private final LinkedBlockingDeque<LoadRequest> queue = new LinkedBlockingDeque<>();
    private final Set<String> queued = ConcurrentHashMap.newKeySet();
    private final AtomicInteger activeWorkers = new AtomicInteger();

    private volatile boolean stopped;


    public ModelLoader(ModelManager manager)
    {
        this.manager = manager;
    }


    public void add(String key)
    {
        this.add(key, this.manager.getGeneration());
    }


    public void add(String key, int generation)
    {
        if (this.stopped || key == null || !this.queued.add(key))
        {
            return;
        }

        this.queue.offerFirst(new LoadRequest(key, generation));
        this.ensureWorkers();
    }


    public int queuedCount()
    {
        return this.queued.size();
    }


    public void clear()
    {
        this.queue.clear();
        this.queued.clear();
    }


    public void shutdown()
    {
        this.stopped = true;
        this.clear();
    }


    private void ensureWorkers()
    {
        int maxWorkers = Math.max(1, Math.min(2, BBSExecutors.cpuThreads()));

        while (true)
        {
            int running = this.activeWorkers.get();

            if (running >= maxWorkers || this.stopped)
            {
                return;
            }

            if (this.activeWorkers.compareAndSet(running, running + 1))
            {
                try
                {
                    BBSExecutors.cpu().submit(this::drain);
                }
                catch (RejectedExecutionException e)
                {
                    this.activeWorkers.decrementAndGet();

                    return;
                }
            }
        }
    }


    private void drain()
    {
        try
        {
            while (!this.stopped)
            {
                LoadRequest request = this.queue.pollFirst();

                if (request == null)
                {
                    return;
                }

                this.queued.remove(request.key());

                try
                {
                    this.manager.loadModel(request.key(), request.generation());
                }
                catch (Exception e)
                {
                    BBSLog.warnOnce("model:load:" + request.key(), "MODEL", "LOAD_FAIL", "model", request.key(), "err", e.getMessage());
                }
            }
        }
        finally
        {
            this.activeWorkers.decrementAndGet();

            if (!this.stopped && !this.queue.isEmpty())
            {
                this.ensureWorkers();
            }
        }
    }


    private record LoadRequest(String key, int generation)
    {}
}
