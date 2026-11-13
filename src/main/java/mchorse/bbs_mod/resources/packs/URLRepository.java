package mchorse.bbs_mod.resources.packs;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.FFMpegUtils;
import org.apache.commons.io.IOUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class URLRepository
{
    private File folder;
    private File cacheFile;
    private Map<String, File> cache = new ConcurrentHashMap<>();
    private final Object cacheLock = new Object();
    public URLRepository(File folder)
    {
        this.folder = folder;
        this.folder.mkdirs();

        this.cacheFile = new File(this.folder, "cache.json");

        this.readCache();
    }

    public Map<String, File> getCache()
    {
        return this.cache;
    }

    private void readCache()
    {
        synchronized (this.cacheLock)
        {
            try
            {
                MapType type = (MapType) DataToString.read(this.cacheFile);

                this.cache.clear();

                for (String key : type.keys())
                {
                    this.cache.put(key, new File(this.folder, type.getString(key)));
                }
            }
            catch (Exception e)
            {}
        }
    }

    private void saveCache()
    {
        synchronized (this.cacheLock)
        {
            try
            {
                MapType type = new MapType();

                for (Map.Entry<String, File> entry : this.cache.entrySet())
                {
                    type.putString(entry.getKey(), entry.getValue().getName());
                }

                DataToString.writeSilently(this.cacheFile, type, true);
            }
            catch (Exception e)
            {}
        }
    }

    public File getFile(String url)
    {
        return this.cache.get(url);
    }

    public File convertInputStream(String url, InputStream stream) throws Exception
    {
        String uuid = UUID.randomUUID() + ".png";
        String bufferName = "buffer-" + UUID.randomUUID();
        File buffer = new File(this.folder, bufferName);
        File value = new File(this.folder, uuid);

        try
        {
            try (FileOutputStream output = new FileOutputStream(buffer))
            {
                IOUtils.copy(stream, output);
            }

            if (this.convertFile(bufferName, uuid))
            {
                synchronized (this.cacheLock)
                {
                    this.cache.put(url, value);
                    this.saveCache();
                }

                return value;
            }
            else
            {
                URLTextureErrorCallback.EVENT.invoker().onError(url, URLError.FFMPEG);
            }
        }
        finally
        {
            buffer.delete();
        }

        return null;
    }


    protected boolean convertFile(String inputName, String outputName)
    {
        return FFMpegUtils.execute(this.folder, "-i", inputName, outputName);
    }
}