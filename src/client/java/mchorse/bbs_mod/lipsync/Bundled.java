package mchorse.bbs_mod.lipsync;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.IOUtils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/**
 * Resolves bundled lip-sync assets and the user's {@code config/bbs/lipsync} directory.
 */
public class Bundled
{
    private static final String ASSET_PREFIX = "lipsync/";

    private static volatile AssetProvider overrideProvider;
    private static volatile File overrideFolder;


    public static void setProvider(AssetProvider provider)
    {
        overrideProvider = provider;
    }


    public static void setFolder(File folder)
    {
        overrideFolder = folder;
    }


    public static boolean hasOverrideProvider()
    {
        return overrideProvider != null;
    }


    public static AssetProvider provider()
    {
        AssetProvider override = overrideProvider;

        return override != null ? override : BBSMod.getProvider();
    }


    /**
     * Reads a bundled lip-sync text asset, e.g. {@code letters/id.json}.
     */
    public static String read(String path) throws IOException
    {
        Link link = Link.assets(ASSET_PREFIX + path);

        try (InputStream stream = provider().getAsset(link))
        {
            if (stream == null)
            {
                throw new IOException("Missing asset " + link);
            }

            return IOUtils.readText(stream);
        }
    }


    /**
     * Returns {@code config/bbs/lipsync} for cached Whisper models, scripts, and user overrides.
     */
    public static File folder()
    {
        File override = overrideFolder;

        return override != null ? override : new File(BBSMod.getSettingsFolder().getParentFile(), "lipsync");
    }
}
