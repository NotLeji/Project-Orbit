package mchorse.bbs_mod.resources.packs;

import mchorse.bbs_mod.resources.ISourcePack;
import mchorse.bbs_mod.resources.Link;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;

/**
 * Source pack resolving {@code file:<absolute-path>} links directly from disk without copying
 * external media into {@code config/bbs/assets/}.
 */
public class FileSourcePack implements ISourcePack
{
    @Override
    public String getPrefix()
    {
        return Link.FILE;
    }

    @Override
    public boolean hasAsset(Link link)
    {
        File file = this.getFile(link);

        return file != null && file.isFile();
    }

    @Override
    public InputStream getAsset(Link link) throws IOException
    {
        File file = this.getFile(link);

        if (file == null || !file.isFile())
        {
            throw new FileNotFoundException("External file asset " + link + " couldn't be found!");
        }

        return new FileInputStream(file);
    }

    @Override
    public File getFile(Link link)
    {
        if (link == null || !Link.FILE.equals(link.source) || link.path == null || link.path.isEmpty())
        {
            return null;
        }

        return new File(link.path);
    }

    /**
     * Intentionally returns {@code null} so {@code AssetProvider.getLink(File)} never shadows
     * managed {@code assets:} links inside {@code config/bbs/assets/}.
     */
    @Override
    public Link getLink(File file)
    {
        return null;
    }

    @Override
    public void getLinksFromPath(Collection<Link> links, Link link, boolean recursive)
    {}
}
