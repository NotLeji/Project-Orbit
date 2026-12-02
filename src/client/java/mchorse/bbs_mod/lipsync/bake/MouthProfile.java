package mchorse.bbs_mod.lipsync.bake;

import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.lipsync.Bundled;
import mchorse.bbs_mod.lipsync.phonemes.Viseme;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.IOUtils;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;

/**
 * Reads and writes {@code lipsync.json} sidecar overrides for model poses and texture sets.
 */
public class MouthProfile
{
    public static final String FILE = "lipsync.json";

    private static final String POSES = "poses";
    private static final String TEXTURES = "textures";


    public static Map<Viseme, String> poses(String modelId)
    {
        Map<Viseme, String> poses = new EnumMap<>(Viseme.class);
        MapType section = read(modelFile(modelId)).getMap(POSES);

        for (Viseme viseme : Viseme.values())
        {
            String pose = section.getString(viseme.id, "");

            if (!pose.isEmpty())
            {
                poses.put(viseme, pose);
            }
        }

        return poses;
    }


    public static void setPose(String modelId, Viseme viseme, String pose)
    {
        Link file = modelFile(modelId);
        MapType data = read(file);
        MapType section = data.getMap(POSES);

        if (pose == null || pose.isEmpty())
        {
            section.remove(viseme.id);
        }
        else
        {
            section.putString(viseme.id, pose);
        }

        put(data, POSES, section);
        write(file, data);
        LipSyncEvaluator.invalidateCache();
    }


    public static Map<Viseme, Link> textures(Link closed)
    {
        Map<Viseme, Link> textures = new EnumMap<>(Viseme.class);
        MapType section = read(folderFile(closed)).getMap(TEXTURES).getMap(fileName(closed));

        for (Viseme viseme : Viseme.values())
        {
            String texture = section.getString(viseme.id, "");

            if (!texture.isEmpty())
            {
                textures.put(viseme, resolve(closed, texture));
            }
        }

        return textures;
    }


    public static void setTexture(Link closed, Viseme viseme, Link texture)
    {
        Link file = folderFile(closed);
        MapType data = read(file);
        MapType textures = data.getMap(TEXTURES);
        MapType section = textures.getMap(fileName(closed));

        if (texture == null)
        {
            section.remove(viseme.id);
        }
        else
        {
            section.putString(viseme.id, relative(closed, texture));
        }

        put(textures, fileName(closed), section);
        put(data, TEXTURES, textures);
        write(file, data);
        LipSyncEvaluator.invalidateCache();
    }


    public static String fileName(Link link)
    {
        int slash = link.path.lastIndexOf('/');

        return slash < 0 ? link.path : link.path.substring(slash + 1);
    }


    private static Link modelFile(String modelId)
    {
        return Link.assets(ModelManager.MODELS_PREFIX + modelId + "/" + FILE);
    }


    private static Link folderFile(Link closed)
    {
        return closed.parent().combine(FILE);
    }


    private static Link resolve(Link closed, String texture)
    {
        return texture.contains(":") ? Link.create(texture) : closed.parent().combine(texture);
    }


    private static String relative(Link closed, Link texture)
    {
        Link folder = closed.parent();

        return texture.source.equals(folder.source) && folder.combine(fileName(texture)).path.equals(texture.path)
            ? fileName(texture)
            : texture.toString();
    }


    private static void put(MapType parent, String key, MapType section)
    {
        if (section.isEmpty())
        {
            parent.remove(key);
        }
        else
        {
            parent.put(key, section);
        }
    }


    private static MapType read(Link file)
    {
        AssetProvider provider = Bundled.provider();

        if (provider == null)
        {
            return new MapType();
        }

        try (InputStream stream = provider.getAsset(file))
        {
            MapType data = DataToString.mapFromString(IOUtils.readText(stream));

            return data == null ? new MapType() : data;
        }
        catch (FileNotFoundException e)
        {
            return new MapType();
        }
        catch (Exception e)
        {
            System.err.println("[lipsync] Failed to read " + file);
            e.printStackTrace();

            return new MapType();
        }
    }


    private static void write(Link link, MapType data)
    {
        AssetProvider provider = Bundled.provider();
        File file = provider == null ? null : provider.getFile(link);

        if (file == null)
        {
            System.err.println("[lipsync] Nowhere to save " + link);

            return;
        }

        if (data.isEmpty())
        {
            file.delete();

            return;
        }

        file.getParentFile().mkdirs();
        DataToString.writeSilently(file, data, true);
    }
}
