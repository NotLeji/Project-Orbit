package mchorse.bbs_mod.utils.resources;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureUploadQueue;
import mchorse.bbs_mod.utils.BBSExecutors;
import mchorse.bbs_mod.utils.BBSLog;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.BiConsumer;
import java.util.function.Function;

public class MultiLinkThread
{
    private static final Map<MultiLink, Object> inFlight = new ConcurrentHashMap<>();
    private static final Map<MultiLink, Object> pendingUploads = new ConcurrentHashMap<>();
    private static volatile int generation;


    public static int getGeneration()
    {
        return generation;
    }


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
        final int taskGeneration = generation;

        add(location, TextureProcessor::process, (link, pixels) ->
        {
            Object uploadToken = new Object();

            pendingUploads.put(link, uploadToken);
            TextureUploadQueue.add(taskGeneration, MultiLinkThread::getGeneration, () ->
            {
                boolean uploaded = false;

                try
                {
                    Texture newTexture = BBSModClient.getTextures().createTexture(link);

                    newTexture.bind();
                    newTexture.uploadTexture(pixels);
                    uploaded = true;

                    if (newTexture.isMipmap())
                    {
                        newTexture.generateMipmap();
                    }
                }
                finally
                {
                    if (!uploaded)
                    {
                        pixels.delete();
                    }

                    pendingUploads.remove(link, uploadToken);
                }
            }, () ->
            {
                pixels.delete();
                pendingUploads.remove(link, uploadToken);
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

        try
        {
            BBSExecutors.cpu().submit(() ->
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
                    BBSLog.warnOnce("multilink:" + location, "TEXTURE", "MULTILINK_FAIL", "link", location, "err", e.getMessage());
                }
                finally
                {
                    inFlight.remove(location, token);
                }
            });
        }
        catch (RejectedExecutionException e)
        {
            inFlight.remove(location, token);
        }
    }


    public static boolean isPending(MultiLink location)
    {
        return location != null && (inFlight.containsKey(location) || pendingUploads.containsKey(location));
    }


    public static synchronized void clear()
    {
        generation += 1;
        inFlight.clear();
        pendingUploads.clear();
    }
}