package mchorse.bbs_mod.utils.resources;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.texture.Texture;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Function;

public class MultiLinkThread
{
    private static final Map<MultiLink, Object> inFlight = new ConcurrentHashMap<>();
    private static volatile int generation;
    private static ExecutorService executor;
    /**
     * Get stream for multi resource location
     */
    public static Pixels getStreamForMultiLink(MultiLink multi) throws IOException
    {
        if (multi.children.isEmpty())
        {
            throw new IOException("Given MultiLink is empty!");
        }

        try
        {
            if (BBSSettings.multiskinMultiThreaded.get())
            {
                add(multi);

                return null;
            }
            else
            {
                clear();

                return TextureProcessor.process(multi);
            }
        }
        catch (Exception e)
        {
            throw new IOException(e);
        }
    }

    public static synchronized void add(MultiLink location)
    {
        add(location, TextureProcessor::process, (link, pixels) ->
        {
            MinecraftClient.getInstance().execute(() ->
            {
                Texture newTexture = BBSModClient.getTextures().createTexture(link);

                newTexture.bind();
                newTexture.uploadTexture(pixels);

                if (newTexture.isMipmap())
                {
                    newTexture.generateMipmap();
                }
            });
        });
    }


    public static synchronized void add(MultiLink location, Function<MultiLink, Pixels> processor, BiConsumer<MultiLink, Pixels> uploader)
    {
        if (location == null)
        {
            return;
        }

        Object token = new Object();

        if (inFlight.putIfAbsent(location, token) != null)
        {
            return;
        }

        final int taskGeneration = generation;

        getExecutor().submit(() ->
        {
            try
            {
                if (Thread.currentThread().isInterrupted() || taskGeneration != generation)
                {
                    return;
                }

                Pixels pixels = processor.apply(location);

                if (pixels != null)
                {
                    if (Thread.currentThread().isInterrupted() || taskGeneration != generation)
                    {
                        pixels.delete();

                        return;
                    }

                    uploader.accept(location, pixels);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
            finally
            {
                inFlight.remove(location, token);
            }
        });
    }


    public static boolean isPending(MultiLink location)
    {
        return location != null && inFlight.containsKey(location);
    }


    public static synchronized void clear()
    {
        generation += 1;

        if (executor != null)
        {
            executor.shutdownNow();
            executor = null;
        }

        inFlight.clear();
    }


    private static synchronized ExecutorService getExecutor()
    {
        if (executor == null || executor.isShutdown())
        {
            executor = Executors.newVirtualThreadPerTaskExecutor();
        }

        return executor;
    }
}