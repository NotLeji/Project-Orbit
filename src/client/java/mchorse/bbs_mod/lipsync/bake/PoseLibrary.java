package mchorse.bbs_mod.lipsync.bake;

import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.lipsync.Bundled;
import mchorse.bbs_mod.lipsync.phonemes.Viseme;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.IOUtils;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseManager;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves a model's viseme poses from {@code lipsync.json} and {@code poses.json} with fallback borrowing.
 */
public class PoseLibrary implements MouthRig<Pose>
{
    private final String modelId;
    private final Map<Viseme, String> names = new EnumMap<>(Viseme.class);
    private final Map<Viseme, Pose> poses = new EnumMap<>(Viseme.class);
    private final List<String> all = new ArrayList<>();


    public static PoseLibrary of(String modelId)
    {
        return new PoseLibrary(modelId);
    }


    private static String find(MapType data, String name)
    {
        if (data.has(name))
        {
            return name;
        }

        for (String key : data.keys())
        {
            if (key.equalsIgnoreCase(name))
            {
                return key;
            }
        }

        return null;
    }


    private static MapType loadPosesData(String modelId)
    {
        if (!Bundled.hasOverrideProvider())
        {
            return PoseManager.INSTANCE.getData(modelId);
        }

        AssetProvider provider = Bundled.provider();
        Link link = Link.assets(ModelManager.MODELS_PREFIX + modelId + "/poses.json");

        try (InputStream stream = provider.getAsset(link))
        {
            MapType loaded = DataToString.mapFromString(IOUtils.readText(stream));

            return loaded == null ? new MapType() : loaded;
        }
        catch (Exception e)
        {
            return new MapType();
        }
    }


    private PoseLibrary(String modelId)
    {
        this.modelId = modelId;

        MapType data = loadPosesData(modelId);
        Map<Viseme, String> picked = MouthProfile.poses(modelId);
        Map<Viseme, Pose> own = new EnumMap<>(Viseme.class);

        this.all.addAll(data.keys());

        for (Viseme viseme : Viseme.values())
        {
            String name = find(data, picked.getOrDefault(viseme, viseme.id));
            BaseType entry = name == null ? null : data.get(name);

            if (entry != null && entry.isMap())
            {
                own.put(viseme, KeyframeFactories.POSE.fromData(entry));
                this.names.put(viseme, name);
            }
        }

        for (Viseme viseme : Viseme.values())
        {
            Pose pose = own.get(viseme);

            if (pose == null)
            {
                for (Viseme fallback : viseme.fallbacks())
                {
                    pose = own.get(fallback);

                    if (pose != null)
                    {
                        break;
                    }
                }
            }

            if (pose == null)
            {
                pose = own.getOrDefault(Viseme.IDLE, new Pose());
            }

            this.poses.put(viseme, pose);
        }
    }


    @Override
    public boolean isUsable()
    {
        return this.names.size() >= 2;
    }


    @Override
    public Pose value(Viseme viseme)
    {
        return this.poses.get(viseme);
    }


    @Override
    public boolean isSmooth()
    {
        return true;
    }


    @Override
    public String source()
    {
        return this.modelId;
    }


    @Override
    public int mappedCount()
    {
        return this.names.size();
    }


    public String name(Viseme viseme)
    {
        return this.names.get(viseme);
    }


    public List<String> all()
    {
        return this.all;
    }
}
