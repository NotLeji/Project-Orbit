package mchorse.bbs_mod.cubic.model;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.cubic.CubicLoader;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.MolangHelper;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.config.ModelConfig;
import mchorse.bbs_mod.cubic.physics.ModelPhysicsRuntime;
import mchorse.bbs_mod.cubic.model.loaders.BOBJModelLoader;
import mchorse.bbs_mod.cubic.model.loaders.CubicModelLoader;
import mchorse.bbs_mod.cubic.model.loaders.GeoCubicModelLoader;
import mchorse.bbs_mod.cubic.model.loaders.IModelLoader;
import mchorse.bbs_mod.cubic.model.loaders.JemModelLoader;
import mchorse.bbs_mod.cubic.model.loaders.VoxModelLoader;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.forms.FormThumbnailCache;
import mchorse.bbs_mod.utils.IOUtils;
import mchorse.bbs_mod.utils.PNGEncoder;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.resources.Pixels;
import mchorse.bbs_mod.utils.pose.PoseManager;
import mchorse.bbs_mod.utils.pose.ShapeKeysManager;
import mchorse.bbs_mod.utils.watchdog.IWatchDogListener;
import mchorse.bbs_mod.utils.watchdog.WatchDogEvent;
import org.joml.Vector2f;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.MinecraftClient;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.Stream;

public class ModelManager implements IWatchDogListener
{
    public static final String MODELS_PREFIX = "models/";

    /** A new model's texture sheet, a side: the box unwrap of its cube fills the top half exactly. */
    private static final int NEW_MODEL_TEXTURE = 64;

    /** A new model's cube, a side in pixels: one block. */
    private static final int NEW_MODEL_CUBE = 16;

    /**
     * Model loaders an addon added.
     *
     * <p>Suppliers rather than loaders: the list is rebuilt from scratch on every asset
     * reload, so anything added to it directly would survive exactly until the user saved a
     * file in the assets folder.</p>
     */
    private static final List<Supplier<IModelLoader>> EXTRA_LOADERS = new ArrayList<>();

    /* Loaded models only (a concurrent map holds no nulls); which keys were ever queued lives
     * in {@link #requested} — both sides are touched by the render thread and the loader. */
    public final Map<String, ModelInstance> models = new ConcurrentHashMap<>();
    private final Set<String> requested = ConcurrentHashMap.newKeySet();
    private final Set<String> pending = ConcurrentHashMap.newKeySet();
    private final AtomicInteger generation = new AtomicInteger();
    private final Map<String, Integer> keyGeneration = new ConcurrentHashMap<>();
    private final Object lifecycleLock = new Object();
    private final ThreadLocal<MolangParser> activeLoadParser = new ThreadLocal<>();
    public final List<IModelLoader> loaders = new ArrayList<>();
    public final AssetProvider provider;
    public final MolangParser parser;

    private ModelLoader loader = new ModelLoader(this);

    public ModelManager(AssetProvider provider)
    {
        this.provider = provider;
        this.parser = this.createParser();

        this.setupLoaders();
    }


    /** Creates an isolated {@link MolangParser} populated with standard BBS Molang variables. */
    public MolangParser createParser()
    {
        MolangParser created = new MolangParser();

        MolangHelper.registerVars(created);

        return created;
    }


    /**
     * Returns the isolated per-load parser bound to the current worker thread during
     * {@link #loadModel(String, int)}, falling back to {@link #parser} for direct callers.
     */
    public MolangParser getLoadParser()
    {
        MolangParser active = this.activeLoadParser.get();

        return active != null ? active : this.parser;
    }


    public int getGeneration()
    {
        return this.generation.get();
    }


    public boolean isCurrentGeneration(String id, int loadGen)
    {
        return loadGen == this.generation.get() && Integer.valueOf(loadGen).equals(this.keyGeneration.get(id));
    }


    public void shutdown()
    {
        synchronized (this.lifecycleLock)
        {
            this.generation.incrementAndGet();
            this.keyGeneration.clear();
            this.pending.clear();
            this.loader.shutdown();
        }
    }

    private void setupLoaders()
    {
        this.loaders.clear();
        this.loaders.addAll(createLoaders());
    }

    /** Teaches BBS to read a model format of an addon's. */
    public static void registerLoader(Supplier<IModelLoader> loader)
    {
        EXTRA_LOADERS.add(loader);
    }

    private static List<IModelLoader> createLoaders()
    {
        List<IModelLoader> loaders = new ArrayList<>();

        loaders.add(new BOBJModelLoader());
        loaders.add(new CubicModelLoader());
        loaders.add(new GeoCubicModelLoader());
        loaders.add(new JemModelLoader());
        loaders.add(new VoxModelLoader());

        for (Supplier<IModelLoader> extra : EXTRA_LOADERS)
        {
            loaders.add(extra.get());
        }

        return loaders;
    }

    /**
     * Get all models that can be loaded by
     */
    public List<String> getAvailableKeys()
    {
        List<Link> models = new ArrayList<>(BBSMod.getProvider().getLinksFromPath(Link.assets("models"), true));
        Set<String> keys = new HashSet<>();

        models.sort((a, b) -> a.toString().compareToIgnoreCase(b.toString()));

        for (Link link : models)
        {
            if (this.isRelodable(link))
            {
                String path = link.path;

                int slash = path.indexOf('/');
                int lastSlash = path.lastIndexOf('/');

                if (slash != lastSlash)
                {
                    path = path.substring(slash + 1, lastSlash);

                    keys.add(path);
                }
            }
        }

        return new ArrayList<>(keys);
    }

    public ModelInstance getModel(String id)
    {
        ModelInstance model = this.models.get(id);

        if (model != null)
        {
            return model;
        }

        /* Queued exactly once; a failed load stays in requested and is never retried, which
         * is what the old null-in-the-map marker meant. */
        if (this.requested.add(id))
        {
            int loadGen = this.generation.get();

            this.keyGeneration.put(id, loadGen);
            this.pending.add(id);
            this.loader.add(id, loadGen);
        }

        return null;
    }

    public boolean isPending(String id)
    {
        return this.pending.contains(id);
    }

    public ModelInstance loadModel(String id)
    {
        int loadGen = this.generation.get();

        this.keyGeneration.putIfAbsent(id, loadGen);

        return this.loadModel(id, loadGen);
    }


    public ModelInstance loadModel(String id, int loadGen)
    {
        MolangParser loadParser = this.createParser();
        MolangParser previousParser = this.activeLoadParser.get();

        this.activeLoadParser.set(loadParser);

        try
        {
            if (!this.isCurrentGeneration(id, loadGen))
            {
                return null;
            }

            ModelInstance model = null;
            Link modelLink = Link.assets(MODELS_PREFIX + id);
            Collection<Link> links = this.provider.getLinksFromPath(modelLink, true);
            MapType config = this.loadConfig(modelLink);

            /* Fresh loaders per load: BOBJModelLoader keeps state between calls, and the shared
             * set would leak one model's leftovers into the next. */
            for (IModelLoader loader : createLoaders())
            {
                model = loader.load(id, this, modelLink, links, config);

                if (model != null)
                {
                    break;
                }
            }

            ModelInstance stale = null;

            synchronized (this.lifecycleLock)
            {
                if (!this.isCurrentGeneration(id, loadGen))
                {
                    stale = model;
                }
                else if (model == null)
                {
                    System.err.println("Model \"" + id + "\" wasn't loaded properly, or was loaded with no top level groups!");
                }
                else
                {
                    System.out.println("Model \"" + id + "\" was loaded!");

                    model.setup();
                    this.models.put(id, model);
                }
            }

            if (stale != null)
            {
                ModelInstance toDelete = stale;
                MinecraftClient client = MinecraftClient.getInstance();

                if (client != null && !client.isOnThread())
                {
                    client.execute(toDelete::delete);
                }
                else
                {
                    toDelete.delete();
                }

                return null;
            }

            return model;
        }
        finally
        {
            if (previousParser == null)
            {
                this.activeLoadParser.remove();
            }
            else
            {
                this.activeLoadParser.set(previousParser);
            }

            if (this.isCurrentGeneration(id, loadGen))
            {
                this.pending.remove(id);
            }
        }
    }

    private MapType loadConfig(Link modelLink)
    {
        try (InputStream asset = this.provider.getAsset(modelLink.combine("config.json")))
        {
            String string = IOUtils.readText(asset);

            return (MapType) DataToString.fromString(string);
        }
        catch (Exception e)
        {}

        return null;
    }

    /**
     * Write a model's {@link ModelConfig} back to its {@code config.json}, in the user assets folder
     * ({@code config/bbs/assets/models/<id>/}). For a built-in model served from the jar this forks a
     * user copy that overrides it on the next load. Returns whether the file was written.
     */
    public boolean saveConfig(String id, ModelConfig config)
    {
        return this.saveConfig(id, config.toData().asMap());
    }

    public boolean saveConfig(String id, MapType data)
    {
        File file = this.provider.getFile(Link.assets(MODELS_PREFIX + id).combine("config.json"));

        if (file == null)
        {
            return false;
        }

        file.getParentFile().mkdirs();

        return DataToString.writeSilently(file, data, true);
    }

    /**
     * Make a new model from scratch in the user assets folder ({@code config/bbs/assets/models/<id>/}):
     * a {@code model.bbs.json} with one group holding one block-sized cube on the floor, and a white
     * {@code model.png} it is unwrapped onto. The cube is not decoration — a model with no groups
     * doesn't load at all, and one with an empty group opens as an empty viewport.
     *
     * <p>Refuses a folder that is already there, model or not: writing into it would turn somebody's
     * textures into a model. Returns whether the model was written.</p>
     */
    public boolean createModel(String id)
    {
        return this.createModel(id, NEW_MODEL_TEXTURE, NEW_MODEL_TEXTURE, false);
    }


    public boolean createModel(String id, int textureWidth, int textureHeight, boolean empty)
    {
        File folder = this.resolveUserModelFolder(id);

        if (folder == null || folder.exists() || !folder.mkdirs())
        {
            return false;
        }

        int texW = Math.max(16, Math.min(2048, textureWidth));
        int texH = Math.max(16, Math.min(2048, textureHeight));

        Model model = new Model(this.parser);
        MapType data = new MapType(false);

        model.textureWidth = texW;
        model.textureHeight = texH;

        ModelGroup group = new ModelGroup(empty ? "root" : "group");

        if (!empty)
        {
            ModelCube cube = new ModelCube();

            cube.size.set(NEW_MODEL_CUBE, NEW_MODEL_CUBE, NEW_MODEL_CUBE);
            cube.origin.set(-NEW_MODEL_CUBE / 2F, 0F, -NEW_MODEL_CUBE / 2F);
            cube.setupBoxUV(new Vector2f(0F, 0F), false);
            group.cubes.add(cube);
        }

        model.topGroups.add(group);

        data.put("model", model.toData());

        Pixels pixels = Pixels.fromSize(texW, texH);

        try
        {
            pixels.drawRect(0, 0, texW, texH, Colors.WHITE);
            PNGEncoder.writeToFile(pixels, new File(folder, "model.png"));
        }
        catch (IOException e)
        {
            e.printStackTrace();

            return false;
        }
        finally
        {
            pixels.delete();
        }

        if (!DataToString.writeSilently(new File(folder, "model.bbs.json"), data, true))
        {
            return false;
        }

        /* A model once asked for under this name and not found is never looked for again. */
        this.forget(id);

        return true;
    }


    public File resolveUserModelFolder(String id)
    {
        if (id == null || id.isEmpty() || id.contains("..") || id.startsWith("/") || id.startsWith("\\") || id.contains("\\"))
        {
            return null;
        }

        File modelsRoot = new File(BBSMod.getAssetsFolder(), "models");
        Path rootPath = modelsRoot.toPath().toAbsolutePath().normalize();
        Path targetPath = rootPath.resolve(id).normalize();

        if (!targetPath.startsWith(rootPath) || targetPath.equals(rootPath))
        {
            return null;
        }

        return targetPath.toFile();
    }


    public boolean saveModel(ModelInstance instance, List<String[]> renames)
    {
        return this.saveModelFull(instance, renames, false);
    }


    public boolean saveModelFull(ModelInstance instance, List<String[]> renames, boolean writeAnimations)
    {
        Link link = instance.getModelFile();
        File file = link == null ? null : this.provider.getFile(link);

        if (file == null || !(instance.getModel() instanceof Model model))
        {
            return false;
        }

        MapType data = this.readModelFile(file);

        data.put("model", model.toData());

        if (writeAnimations && instance.animations != null)
        {
            data.put("animations", instance.animations.toData());
        }
        else if (renames != null && !renames.isEmpty() && data.has("animations"))
        {
            renameAnimationBones(data.getMap("animations"), renames);
        }

        return DataToString.writeSilently(file, data, true);
    }


    public ModelInstance reloadModel(String id)
    {
        if (id == null || id.isEmpty())
        {
            return null;
        }

        this.forget(id);

        return this.loadModel(id);
    }


    public boolean duplicateModel(String sourceId, String targetId)
    {
        File srcFolder = this.resolveUserModelFolder(sourceId);
        File dstFolder = this.resolveUserModelFolder(targetId);

        if (srcFolder == null || !srcFolder.isDirectory() || dstFolder == null || dstFolder.exists())
        {
            return false;
        }

        try (Stream<Path> stream = Files.walk(srcFolder.toPath()))
        {
            Path srcRoot = srcFolder.toPath();
            Path dstRoot = dstFolder.toPath();

            stream.forEach((path) ->
            {
                try
                {
                    Path dest = dstRoot.resolve(srcRoot.relativize(path));

                    if (Files.isDirectory(path))
                    {
                        Files.createDirectories(dest);
                    }
                    else
                    {
                        Files.createDirectories(dest.getParent());
                        Files.copy(path, dest, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                catch (IOException e)
                {
                    throw new RuntimeException(e);
                }
            });

            this.forget(targetId);

            return true;
        }
        catch (Exception e)
        {
            e.printStackTrace();

            return false;
        }
    }


    public boolean deleteModel(String id)
    {
        File folder = this.resolveUserModelFolder(id);

        if (folder == null || !folder.isDirectory())
        {
            return false;
        }

        try
        {
            Path root = folder.toPath();
            List<Path> paths = new ArrayList<>();

            try (Stream<Path> stream = Files.walk(root))
            {
                stream.forEach(paths::add);
            }

            for (int i = paths.size() - 1; i >= 0; i--)
            {
                Files.deleteIfExists(paths.get(i));
            }

            this.forget(id);

            return true;
        }
        catch (IOException e)
        {
            e.printStackTrace();

            return false;
        }
    }

    /** Move the bone keys of every animation in the file along the renames, oldest first. */
    private static void renameAnimationBones(MapType animations, List<String[]> renames)
    {
        for (Map.Entry<String, BaseType> entry : animations)
        {
            if (!entry.getValue().isMap() || !entry.getValue().asMap().has("groups"))
            {
                continue;
            }

            MapType groups = entry.getValue().asMap().getMap("groups");

            for (String[] rename : renames)
            {
                if (groups.has(rename[0]))
                {
                    BaseType part = groups.get(rename[0]);

                    groups.remove(rename[0]);
                    groups.put(rename[1], part);
                }
            }
        }
    }

    /** The file as it stands, to be written over in place; an empty ordered map when it can't be read. */
    private MapType readModelFile(File file)
    {
        MapType data = null;

        try
        {
            data = CubicLoader.loadFile(new FileInputStream(file));
        }
        catch (IOException e)
        {
            System.err.println("Failed to read the model file before saving it: " + file);
        }

        return data == null ? new MapType(false) : data;
    }

    public void reload()
    {
        List<ModelInstance> oldModels;

        synchronized (this.lifecycleLock)
        {
            this.generation.incrementAndGet();
            this.keyGeneration.clear();
            this.pending.clear();
            this.loader.clear();
            ModelSetupQueue.clear();
            oldModels = new ArrayList<>(this.models.values());
            this.models.clear();
            this.requested.clear();
        }

        for (ModelInstance model : oldModels)
        {
            if (model != null)
            {
                model.delete();
            }
        }

        ModelPhysicsRuntime.clearCache();
        PoseManager.INSTANCE.clear();
        ShapeKeysManager.INSTANCE.clear();
        this.setupLoaders();
    }

    public boolean isRelodable(Link link)
    {
        if (!link.path.startsWith(MODELS_PREFIX))
        {
            return false;
        }

        if (link.path.contains("/animations/") || link.path.contains("/shapes/"))
        {
            return false;
        }

        return link.path.endsWith(".bbs.json")
            || link.path.endsWith(".geo.json")
            || link.path.endsWith(".bobj")
            || link.path.endsWith(".obj")
            || link.path.endsWith(".animation.json")
            || link.path.endsWith(".jem")
            || link.path.endsWith(".jpm")
            || link.path.endsWith(".vox")
            || link.path.endsWith("/config.json");
    }

    /**
     * Watch dog listener implementation. This is a pretty bad hardcoded
     * solution that would only work for the cubic model loader.
     */
    @Override
    public void accept(Path path, WatchDogEvent event)
    {
        Link link = BBSMod.getProvider().getLink(path.toFile());

        if (link == null)
        {
            return;
        }

        if (!link.path.startsWith(MODELS_PREFIX))
        {
            return;
        }

        String modelPath = link.path.substring(MODELS_PREFIX.length());

        if (this.isRelodable(link))
        {
            /* A model is the folder the file sits in. */
            this.forget(StringUtils.parentPath(modelPath));

            return;
        }

        /* Not a file a loader reads. A deleted model folder arrives exactly this way - by the time the
         * event is handled the path is no longer a directory, so it names the model itself - and without
         * this a model deleted and put back under the same name came back as the copy still in memory,
         * which is what made a rejoin the only way to see it change. */
        this.forget(modelPath);

        for (String key : new ArrayList<>(this.models.keySet()))
        {
            if (key.startsWith(modelPath + "/"))
            {
                this.forget(key);
            }
        }
    }

    /**
     * Drop every model of a folder, so the next request loads them again. For a source BBS does not
     * watch — the models a resource pack serves — where a change arrives as one event for all of them
     * rather than as a file the watchdog saw.
     */
    public void forgetFolder(String prefix)
    {
        for (String key : new ArrayList<>(this.models.keySet()))
        {
            if (key.startsWith(prefix))
            {
                this.forget(key);
            }
        }

        /* A model that failed to load is remembered as requested and never retried, so it has to go
         * too, or a pack that arrives later can never be picked up. */
        for (String key : new ArrayList<>(this.requested))
        {
            if (key.startsWith(prefix))
            {
                this.requested.remove(key);
            }
        }
    }

    /** Drop a model from the cache so the next request loads it from disk again. */
    private void forget(String key)
    {
        if (key.isEmpty())
        {
            return;
        }

        ModelInstance model = this.models.remove(key);

        /* Un-mark it too, or the next getModel would treat the key as already queued and
         * the edited model would never reload. */
        this.requested.remove(key);
        this.pending.remove(key);
        this.keyGeneration.remove(key);
        FormThumbnailCache.markDirty();

        if (model != null)
        {
            model.delete();
        }
    }
}
