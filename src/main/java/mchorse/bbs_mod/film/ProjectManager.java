package mchorse.bbs_mod.film;

import com.mojang.logging.LogUtils;
import mchorse.bbs_mod.data.migration.ProjectStableIds;
import mchorse.bbs_mod.data.migration.IDataMigration;
import mchorse.bbs_mod.data.migration.ProjectCharacterRenameMigration;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.manager.BaseManager;
import mchorse.bbs_mod.utils.manager.storage.CompressedDataStorage;
import org.slf4j.Logger;

import java.io.File;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

public class ProjectManager extends BaseManager<Project>
{
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Supplier<File> legacyFolder;

    public ProjectManager(Supplier<File> folder)
    {
        this(folder, () -> defaultLegacyFolder(folder == null ? null : folder.get()));
    }

    public ProjectManager(Supplier<File> folder, Supplier<File> legacyFolder)
    {
        super(folder);

        this.legacyFolder = legacyFolder;
        this.backUps = true;
        this.storage = new CompressedDataStorage();
    }

    private static File defaultLegacyFolder(File primary)
    {
        if (primary != null && primary.getName().equals("projects") && primary.getParentFile() != null)
        {
            return new File(primary.getParentFile(), "films");
        }

        return null;
    }

    @Override
    protected List<IDataMigration> getMigrations()
    {
        return List.of(new ProjectStableIds(), new ProjectCharacterRenameMigration());
    }

    @Override
    public Collection<String> getKeys()
    {
        Set<String> keys = new HashSet<>(super.getKeys());
        File legacyDir = this.getLegacyFolder();

        if (legacyDir != null && legacyDir.isDirectory())
        {
            this.collectLegacyKeys(keys, legacyDir, "");
        }

        return keys;
    }

    @Override
    public boolean exists(String name)
    {
        if (super.exists(name))
        {
            return true;
        }

        File legacyFile = this.getLegacyFile(name);

        return legacyFile != null && legacyFile.isFile();
    }

    @Override
    public Project load(String id)
    {
        File file = this.getFile(id);

        if (file != null && file.exists())
        {
            return super.load(id);
        }

        File legacyFile = this.getLegacyFile(id);

        if (legacyFile == null || !legacyFile.isFile())
        {
            return null;
        }

        try
        {
            MapType mapType = this.storage.load(legacyFile);

            if (!this.upgrade(id, mapType))
            {
                return null;
            }

            /* Persist migrated v3 copy in primary folder while keeping the legacy backup intact. */
            this.save(id, mapType);

            return this.create(id, mapType);
        }
        catch (Exception e)
        {
            LOGGER.error("Failed to auto-convert legacy project \"" + id + "\" from " + legacyFile + "!", e);
        }

        return null;
    }

    private File getLegacyFolder()
    {
        return this.legacyFolder == null ? null : this.legacyFolder.get();
    }

    private File getLegacyFile(String id)
    {
        File legacyDir = this.getLegacyFolder();

        if (legacyDir == null || id == null || id.isEmpty())
        {
            return null;
        }

        return new File(legacyDir, id + this.getExtension());
    }

    private void collectLegacyKeys(Set<String> set, File folder, String prefix)
    {
        File[] files = folder.listFiles();

        if (files == null)
        {
            return;
        }

        for (File file : files)
        {
            String name = file.getName();

            if (file.isFile() && this.isData(file))
            {
                set.add(prefix + name.substring(0, name.lastIndexOf(".")));
            }
            else if (file.isDirectory() && !name.startsWith("_"))
            {
                File[] nested = file.listFiles();

                if (nested == null || nested.length == 0)
                {
                    set.add(prefix + name + "/");
                }
                else
                {
                    this.collectLegacyKeys(set, file, prefix + name + "/");
                }
            }
        }
    }

    @Override
    protected Project createData(String id, MapType mapType)
    {
        Project film = new Project();

        if (mapType != null)
        {
            film.fromData(mapType);
        }

        return film;
    }

    @Override
    protected String getExtension()
    {
        return ".dat";
    }
}