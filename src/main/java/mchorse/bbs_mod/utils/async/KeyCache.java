package mchorse.bbs_mod.utils.async;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Per-key cache of disk scan results (one entry per manager instance), fully dependency injected:
 * the clock, the worker executor and the main executor can all be replaced in a test.
 *
 * <p>Thread-safety is explicit: the state map is a {@link ConcurrentHashMap} and the cached keys
 * are volatile. A stale (TTL expired) or invalidated entry always re-walks on the worker, and
 * callbacks always run on the main executor.</p>
 */
public class KeyCache
{
    private static final long TTL_MILLIS = 2000L;

    private final Supplier<Long> clock;
    private final Executor worker;
    private final Executor main;

    /* Shared between the caller's thread (requestKeys, invalidate) and the worker (walk results). */
    private final Map<Object, Entry> states = new ConcurrentHashMap<>();

    private static class Entry
    {
        public volatile Collection<String> keys;
        public volatile long refreshAt;

        /* Bumped by every invalidation, so a walk that started before a mutation cannot publish
         * its pre-mutation result over the invalidation. */
        public final AtomicLong generation = new AtomicLong();
        public final AtomicBoolean inFlight = new AtomicBoolean(false);
        public final Queue<Consumer<Collection<String>>> waiters = new ConcurrentLinkedQueue<>();
    }

    public KeyCache(Supplier<Long> clock, Executor worker, Executor main)
    {
        this.clock = clock;
        this.worker = worker;
        this.main = main;
    }

    public void requestKeys(Object key, Supplier<? extends Collection<String>> walker, Consumer<Collection<String>> callback)
    {
        Entry entry = this.stateFor(key);
        Collection<String> cached = entry.keys;
        boolean fresh = cached != null && this.clock.get() - entry.refreshAt < TTL_MILLIS;

        if (fresh)
        {
            this.deliver(callback, cached);

            return;
        }

        if (cached != null)
        {
            /* Serve the stale copy while the refresh runs */
            this.deliver(callback, cached);

            if (entry.inFlight.compareAndSet(false, true))
            {
                this.scheduleWorker(entry, walker);
            }

            return;
        }

        entry.waiters.add(callback);

        if (entry.inFlight.compareAndSet(false, true))
        {
            this.scheduleWorker(entry, walker);
        }
    }

    public void clear()
    {
        this.states.clear();
    }


    public void invalidate(Object key)
    {
        Entry entry = this.states.get(key);

        if (entry != null)
        {
            entry.generation.incrementAndGet();
            entry.refreshAt = Long.MIN_VALUE / 2;
        }
    }

    private void scheduleWorker(Entry entry, Supplier<? extends Collection<String>> walker)
    {
        Runnable drain = () -> this.drainWaiters(entry);

        /* Snapshot taken before the walk is queued, so a mutation that lands while it waits in the
         * queue invalidates the result too. */
        long generation = entry.generation.get();

        try
        {
            this.worker.execute(() ->
            {
                Collection<String> keys = null;

                try
                {
                    keys = walker.get(); /* The heavy disk walk, on the worker */

                    if (keys != null && entry.generation.get() == generation)
                    {
                        entry.keys = keys;
                        entry.refreshAt = this.clock.get();
                    }
                }
                catch (Throwable t)
                {
                    t.printStackTrace();
                }
                finally
                {
                    entry.inFlight.set(false);

                    /* Our result predates a mutation: walk again instead of publishing it, and
                     * leave the queued callers waiting for the newer keys. */
                    if (entry.generation.get() != generation && entry.inFlight.compareAndSet(false, true))
                    {
                        this.scheduleWorker(entry, walker);
                    }
                    else
                    {
                        drain.run();
                    }
                }
            });
        }
        catch (Throwable t)
        {
            t.printStackTrace();
            entry.inFlight.set(false);
            drain.run();
        }
    }

    private void drainWaiters(Entry entry)
    {
        List<Consumer<Collection<String>>> pending = new ArrayList<>();
        Consumer<Collection<String>> waiter;

        while ((waiter = entry.waiters.poll()) != null)
        {
            pending.add(waiter);
        }

        if (!pending.isEmpty())
        {
            Collection<String> result = entry.keys != null ? entry.keys : Collections.emptyList();

            this.main.execute(() ->
            {
                for (Consumer<Collection<String>> callback : pending)
                {
                    try
                    {
                        callback.accept(result);
                    }
                    catch (Throwable t)
                    {
                        t.printStackTrace();
                    }
                }
            });
        }
    }

    private void deliver(Consumer<Collection<String>> callback, Collection<String> keys)
    {
        this.main.execute(() -> callback.accept(keys));
    }

    private Entry stateFor(Object key)
    {
        return this.states.computeIfAbsent(key, (k) -> new Entry());
    }
}
