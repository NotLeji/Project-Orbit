package mchorse.bbs_mod.utils.presets;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class PresetManager
{
    public static final PresetManager CLIPS = new PresetManager(BBSMod.getSettingsPath("presets/clips"));
    public static final PresetManager LAYOUTS = new PresetManager(BBSMod.getSettingsPath("presets/layouts"));
    public static final PresetManager PARTICLE_LAYOUTS = new PresetManager(BBSMod.getSettingsPath("presets/particle_layouts"));
    public static final PresetManager BODY_PARTS = new PresetManager(BBSMod.getSettingsPath("presets/body_parts"));
    public static final PresetManager TEXTURES = new PresetManager(BBSMod.getSettingsPath("presets/textures"));
    public static final PresetManager KEYFRAMES = new PresetManager(BBSMod.getSettingsPath("presets/keyframes"));
    public static final PresetManager GUNS = new PresetManager(BBSMod.getSettingsPath("presets/guns"));
    public static final PresetManager ANIMATION_STATES = new PresetManager(BBSMod.getSettingsPath("presets/animation_states"));
    public static final PresetManager REPLAYS = new PresetManager(BBSMod.getSettingsPath("presets/characters"), BBSMod.getSettingsPath("presets/replays"));
    public static final PresetManager CHARACTERS = REPLAYS;
    public static final PresetManager MODEL_WELDS = new PresetManager(BBSMod.getSettingsPath("presets/model_welds"));

    private final File folder;
    private final Path rootPath;
    private final File legacyFolder;
    private final Path legacyRootPath;

    public PresetManager(File folder)
    {
        this(folder, null);
    }

    public PresetManager(File folder, File legacyFolder)
    {
        this.folder = folder;
        this.folder.mkdirs();
        this.rootPath = resolveCanonicalPath(this.folder);
        this.legacyFolder = legacyFolder;
        this.legacyRootPath = legacyFolder == null ? null : resolveCanonicalPath(legacyFolder);
    }

    private static Path resolveCanonicalPath(File dir)
    {
        try
        {
            return dir.getCanonicalFile().toPath();
        }
        catch (IOException e)
        {
            return dir.toPath().toAbsolutePath().normalize();
        }
    }

    public File getFolder()
    {
        return this.folder;
    }

    public MapType load(String id)
    {
        File file = this.fileForPresetId(id);

        if (file == null || !file.isFile())
        {
            file = this.legacyFileForPresetId(id);
        }

        if (file == null || !file.isFile())
        {
            return null;
        }

        try
        {
            BaseType read = DataToString.read(file);

            if (read.isMap())
            {
                return read.asMap();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        return null;
    }

    public void save(String id, MapType mapType)
    {
        File file = this.fileForPresetId(id);

        if (file == null)
        {
            return;
        }

        File parent = file.getParentFile();

        if (parent != null)
        {
            parent.mkdirs();
        }

        DataToString.writeSilently(file, mapType, true);
    }

    public List<String> listDirectory(String relativePath)
    {
        ArrayList<String> strings = new ArrayList<>();
        File dir = this.directoryForRelative(relativePath);
        File legacyDir = this.legacyDirectoryForRelative(relativePath);

        if ((dir == null || !dir.isDirectory()) && (legacyDir == null || !legacyDir.isDirectory()))
        {
            return strings;
        }

        if (relativePath != null && !relativePath.isEmpty())
        {
            strings.add("..");
        }

        List<File> collected = new ArrayList<>();

        if (dir != null && dir.isDirectory())
        {
            File[] primaryFiles = dir.listFiles();

            if (primaryFiles != null)
            {
                collected.addAll(Arrays.asList(primaryFiles));
            }
        }

        if (legacyDir != null && legacyDir.isDirectory())
        {
            File[] legacyFiles = legacyDir.listFiles();

            if (legacyFiles != null)
            {
                collected.addAll(Arrays.asList(legacyFiles));
            }
        }

        if (collected.isEmpty())
        {
            return strings;
        }

        collected.sort((a, b) ->
        {
            if (a.isDirectory() != b.isDirectory())
            {
                return a.isDirectory() ? -1 : 1;
            }

            return a.getName().compareToIgnoreCase(b.getName());
        });

        for (File file : collected)
        {
            String name = file.getName();
            String entry = null;

            if (file.isDirectory())
            {
                entry = name + "/";
            }
            else if (name.endsWith(".json"))
            {
                entry = name.substring(0, name.length() - 5);
            }

            if (entry != null && !strings.contains(entry))
            {
                strings.add(entry);
            }
        }

        return strings;
    }

    /**
     * Preset ids at repository root only (no subfolders), for legacy call sites.
     */
    public List<String> getKeys()
    {
        List<String> keys = new ArrayList<>();

        for (String s : this.listDirectory(""))
        {
            if (!s.endsWith("/"))
            {
                keys.add(s);
            }
        }

        return keys;
    }

    /**
     * Joins cwd and a segment with {@code /} (preset id path).
     */
    public static String joinRelative(String cwd, String name)
    {
        return cwd.isEmpty() ? name : cwd + "/" + name;
    }

    private File directoryForRelative(String relativePath)
    {
        return resolveDirectory(this.folder, this.rootPath, relativePath);
    }

    private File legacyDirectoryForRelative(String relativePath)
    {
        return resolveDirectory(this.legacyFolder, this.legacyRootPath, relativePath);
    }

    private static File resolveDirectory(File baseFolder, Path baseRoot, String relativePath)
    {
        if (baseFolder == null || baseRoot == null)
        {
            return null;
        }

        if (relativePath == null || relativePath.isEmpty())
        {
            return baseFolder;
        }

        Path sub = Paths.get(relativePath.replace('/', File.separatorChar));
        Path resolved = baseRoot.resolve(sub).normalize();

        if (!resolved.startsWith(baseRoot))
        {
            return null;
        }

        return resolved.toFile();
    }

    private File fileForPresetId(String id)
    {
        return resolvePresetFile(this.rootPath, id);
    }

    private File legacyFileForPresetId(String id)
    {
        return resolvePresetFile(this.legacyRootPath, id);
    }

    private static File resolvePresetFile(Path baseRoot, String id)
    {
        if (baseRoot == null || id == null || id.isEmpty())
        {
            return null;
        }

        Path resolved = baseRoot.resolve(id + ".json").normalize();

        if (!resolved.startsWith(baseRoot))
        {
            return null;
        }

        return resolved.toFile();
    }
}
