package mchorse.bbs_mod.client;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Integrates with the standard Fabric {@code frex_flawless_frames} entrypoint so mods such as
 * Dynamic FPS, Iris, and Sodium disable background throttling while a BBS video export runs.
 */
public class FlawlessFrames implements Consumer<Function<String, Consumer<Boolean>>>
{
    private static final List<Consumer<Boolean>> CONSUMERS = new CopyOnWriteArrayList<>();
    private static final Set<String> ACTIVE_SOURCES = ConcurrentHashMap.newKeySet();


    /**
     * Marks an export source active or inactive and notifies consumers on 0/1 transitions.
     */
    public static synchronized void setActive(String source, boolean active)
    {
        if (source == null || source.isEmpty())
        {
            return;
        }

        boolean wasActive = !ACTIVE_SOURCES.isEmpty();

        if (active)
        {
            ACTIVE_SOURCES.add(source);
        }
        else
        {
            ACTIVE_SOURCES.remove(source);
        }

        boolean isActive = !ACTIVE_SOURCES.isEmpty();

        if (wasActive != isActive)
        {
            notifyConsumers(isActive);
        }
    }


    /**
     * Returns whether at least one export source currently requires flawless frames.
     */
    public static boolean isActive()
    {
        return !ACTIVE_SOURCES.isEmpty();
    }


    private static void notifyConsumers(boolean active)
    {
        for (Consumer<Boolean> consumer : CONSUMERS)
        {
            notifyConsumer(consumer, active);
        }
    }


    private static void notifyConsumer(Consumer<Boolean> consumer, boolean active)
    {
        try
        {
            consumer.accept(active);
        }
        catch (Throwable t)
        {
            t.printStackTrace();
        }
    }


    @Override
    public void accept(Function<String, Consumer<Boolean>> provider)
    {
        if (provider == null)
        {
            return;
        }

        Consumer<Boolean> consumer = provider.apply("bbs");

        if (consumer != null)
        {
            synchronized (FlawlessFrames.class)
            {
                CONSUMERS.add(consumer);

                if (isActive())
                {
                    notifyConsumer(consumer, true);
                }
            }
        }
    }
}
