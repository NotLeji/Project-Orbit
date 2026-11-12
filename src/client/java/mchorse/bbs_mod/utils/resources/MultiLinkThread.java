package mchorse.bbs_mod.utils.resources;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.texture.Texture;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.util.Set;
import java.util.Stack;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MultiLinkThread implements Runnable
{
    private static final Set<MultiLink> processing = ConcurrentHashMap.newKeySet();
    private static final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    private static MultiLinkThread instance;
    private static Thread thread;

    public Stack<MultiLink> links = new Stack<>();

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

    public static void add(MultiLink location)
    {
        if (location == null || !processing.add(location))
        {
            return;
        }

        executor.submit(() ->
        {
            try
            {
                Pixels pixels = TextureProcessor.process(location);

                MinecraftClient.getInstance().execute(() ->
                {
                    try
                    {
                        Texture newTexture = BBSModClient.getTextures().createTexture(location);

                        newTexture.bind();
                        newTexture.uploadTexture(pixels);

                        if (newTexture.isMipmap())
                        {
                            newTexture.generateMipmap();
                        }
                    }
                    finally
                    {
                        processing.remove(location);
                    }
                });
            }
            catch (Exception e)
            {
                processing.remove(location);
                e.printStackTrace();
            }
        });
    }


    public static void clear()
    {
        processing.clear();
        instance = null;
    }

    public synchronized void addLink(MultiLink link)
    {
        if (this.links.contains(link))
        {
            return;
        }

        this.links.add(link);
    }

    @Override
    public void run()
    {
        while (!this.links.isEmpty() && instance != null)
        {
            MultiLink location = this.links.peek();

            try
            {
                this.links.pop();

                Pixels pixels = TextureProcessor.process(location);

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
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        instance = null;
        thread = null;
    }
}