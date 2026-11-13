package mchorse.bbs_mod.utils.resources;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.texture.Texture;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MultiLinkThread
{
    private static final Set<MultiLink> inFlight = ConcurrentHashMap.newKeySet();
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
        if (location == null || !inFlight.add(location))
        {
            return;
        }

        getExecutor().submit(() ->
        {
            try
            {
                Pixels pixels = TextureProcessor.process(location);

                if (pixels != null)
                {
                    MinecraftClient.getInstance().execute(() ->
                    {
                        Texture newTexture = BBSModClient.getTextures().createTexture(location);

                        newTexture.bind();
                        newTexture.uploadTexture(pixels);

                        if (newTexture.isMipmap())
                        {
                            newTexture.generateMipmap();
                        }
                    });
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
            finally
            {
                inFlight.remove(location);
            }
        });
    }


    public static synchronized void clear()
    {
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