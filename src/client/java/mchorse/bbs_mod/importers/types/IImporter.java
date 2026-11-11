package mchorse.bbs_mod.importers.types;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.importers.ImporterContext;
import mchorse.bbs_mod.l10n.keys.IKey;

import java.io.File;

public interface IImporter
{
    public IKey getName();

    public default File getDefaultFolder()
    {
        return BBSMod.getAssetsFolder();
    }

    public boolean canImport(ImporterContext context);

    /**
     * Whether importing runs ffmpeg. A missing encoder must not block the importers that only
     * copy or rewrite a file — they work without one.
     */
    public default boolean needsFFMpeg()
    {
        return true;
    }

    public void importFiles(ImporterContext context);
}