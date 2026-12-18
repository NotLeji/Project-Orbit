package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.cubic.model.config.ModelConfig;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.vision.McpStudioPreviewRenderer;
import mchorse.bbs_mod.mcp.workspace.McpWorkspace;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.forms.FormThumbnailCache;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model_editor.UIModelEditorPanel;
import mchorse.bbs_mod.utils.PNGEncoder;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Client-side consolidated MCP tool ({@code bbs_model}) exposing full 3D Model Editor authoring:
 * model project lifecycle, bone/cube/mesh CRUD, batch geometry edits, UV mapping & auto-pack,
 * UV-aligned texture painting & template PNG export, animation clip authoring, config editing,
 * live hot-reload across Model Editor & films, unified Ctrl+Z undo, and studio multi-angle preview.
 */
public final class BbsModelMcpTools
{
    private static volatile String activeModelId = "";


    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_model",
            "Full 3D Model Editor authoring tool (Blockbench-style): create/open/save/duplicate/delete/reload/convert models, author bones/cubes/meshes/batch_edit, map/auto-pack UVs, export UV templates & paint/reload textures, author animation clips & config, and render multi-angle studio previews.",
            true,
            modelSchema(),
            BbsModelMcpTools::dispatch
        ));
    }


    private static JsonObject dispatch(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase(Locale.ROOT);

        if ("preview".equals(action))
        {
            JsonObject previewArgs = args.deepCopy();

            if (!McpToolHelpers.hasArg(previewArgs, "model"))
            {
                String resolved = resolveModelId(previewArgs);

                if (!resolved.isEmpty())
                {
                    previewArgs.addProperty("model", resolved);
                }
            }

            return McpStudioPreviewRenderer.handleModelPreview(previewArgs);
        }

        if ("texture_export_uv_template".equals(action) && McpToolHelpers.optionalBool(args, "returnImage", true))
        {
            return McpDispatcher.runOnClient(() -> handleExportUvTemplateWithImage(args));
        }

        return McpProtocol.textResult(McpDispatcher.runOnClient(() -> handleAction(action, args)).toString());
    }


    private static JsonObject handleAction(String action, JsonObject args)
    {
        return switch (action)
        {
            case "list" -> listModels(args);
            case "inspect" -> inspectModel(args);
            case "create" -> createModel(args);
            case "open" -> openModel(args);
            case "save" -> saveModel(args);
            case "duplicate" -> duplicateModel(args);
            case "delete" -> deleteModel(args);
            case "reload" -> reloadModel(args);
            case "convert_editable" -> convertToEditable(args);
            case "bone_add", "bone_set", "bone_remove", "bone_reparent",
                "cube_add", "cube_set", "cube_remove", "cube_duplicate",
                "mesh_add", "mesh_remove", "uv_set", "uv_auto_pack",
                "anim_create", "anim_delete", "anim_set_keyframe", "batch_edit" -> mutateModel(action, args);
            case "uv_get" -> getUvs(args);
            case "texture_export_uv_template" -> exportUvTemplateJson(args);
            case "texture_create" -> createOrPaintTexture(args);
            case "texture_reload" -> reloadTexture(args);
            case "anim_list" -> listAnimations(args);
            case "config_get" -> getConfig(args);
            case "config_set" -> setConfig(args);
            default -> throw new IllegalArgumentException("Unsupported bbs_model action: " + action);
        };
    }


    private static JsonObject listModels(JsonObject args)
    {
        ModelManager models = BBSModClient.getModels();
        String query = McpToolHelpers.optionalString(args, "query", "").toLowerCase(Locale.ROOT);
        int limit = Math.max(1, McpToolHelpers.optionalInt(args, "limit", 100));
        List<String> keys = models.getAvailableKeys();
        JsonArray list = new JsonArray();

        for (String key : keys)
        {
            if (!query.isEmpty() && !key.toLowerCase(Locale.ROOT).contains(query))
            {
                continue;
            }

            if (list.size() >= limit)
            {
                break;
            }

            JsonObject item = new JsonObject();
            item.addProperty("model", key);
            ModelInstance cached = models.models.get(key);

            if (cached != null)
            {
                item.addProperty("loaded", true);
                item.addProperty("editable", cached.isEditable());
                item.addProperty("modelClass", cached.model != null ? cached.model.getClass().getSimpleName() : "none");
            }
            else
            {
                File folder = models.resolveUserModelFolder(key);
                item.addProperty("loaded", false);
                item.addProperty("editable", folder != null && new File(folder, "model.bbs.json").isFile());
            }

            list.add(item);
        }

        JsonObject out = new JsonObject();
        out.addProperty("activeModel", activeModelId);
        out.addProperty("count", list.size());
        out.add("models", list);

        return out;
    }


    private static JsonObject inspectModel(JsonObject args)
    {
        String id = requireModelId(args);
        ModelInstance instance = requireLoadedInstance(id);
        JsonObject out = new JsonObject();
        out.addProperty("model", id);
        out.addProperty("editable", instance.isEditable());
        out.addProperty("modelClass", instance.model != null ? instance.model.getClass().getSimpleName() : "none");

        if (instance.model instanceof Model cubic)
        {
            JsonObject data = BbsModelAuthoring.inspectModelData(cubic, instance.animations);

            for (Map.Entry<String, JsonElement> entry : data.entrySet())
            {
                out.add(entry.getKey(), entry.getValue());
            }
        }
        else
        {
            out.addProperty("note", "Non-cubic model; call convert_editable only for cubic/geo models.");
        }

        out.add("config", serializeConfig(instance.config));

        return out;
    }


    private static JsonObject createModel(JsonObject args)
    {
        String id = MinecraftServerTools.requireString(args, "id").trim();
        int texW = McpToolHelpers.optionalInt(args, "textureWidth", 64);
        int texH = McpToolHelpers.optionalInt(args, "textureHeight", 64);
        boolean empty = McpToolHelpers.optionalBool(args, "empty", false);
        ModelManager models = BBSModClient.getModels();

        if (!models.createModel(id, texW, texH, empty))
        {
            throw new IllegalArgumentException("Could not create model '" + id + "' (already exists or invalid path)");
        }

        ModelInstance loaded = models.reloadModel(id);
        activeModelId = id;

        if (McpToolHelpers.optionalBool(args, "openUi", false))
        {
            openInModelEditorUi(id);
        }

        JsonObject out = new JsonObject();
        out.addProperty("model", id);
        out.addProperty("created", true);
        out.addProperty("editable", loaded != null && loaded.isEditable());
        out.addProperty("textureWidth", texW);
        out.addProperty("textureHeight", texH);
        out.addProperty("empty", empty);

        return out;
    }


    private static JsonObject openModel(JsonObject args)
    {
        String id = requireModelId(args);
        ModelInstance instance = requireLoadedInstance(id);
        activeModelId = id;

        boolean openedUi = false;

        if (McpToolHelpers.optionalBool(args, "openUi", false))
        {
            openInModelEditorUi(id);
            openedUi = true;
        }

        JsonObject out = new JsonObject();
        out.addProperty("model", id);
        out.addProperty("editable", instance.isEditable());
        out.addProperty("openedUi", openedUi);

        return out;
    }


    private static JsonObject saveModel(JsonObject args)
    {
        String id = requireModelId(args);
        ModelInstance instance = requireEditableCubicInstance(id);
        ModelManager models = BBSModClient.getModels();
        boolean writeAnims = McpToolHelpers.optionalBool(args, "writeAnimations", true);
        boolean modelSaved = models.saveModelFull(instance, List.of(), writeAnims);
        boolean configSaved = instance.config != null && models.saveConfig(id, instance.config);

        JsonObject out = new JsonObject();
        out.addProperty("model", id);
        out.addProperty("modelSaved", modelSaved);
        out.addProperty("configSaved", configSaved);

        return out;
    }


    private static JsonObject duplicateModel(JsonObject args)
    {
        String sourceId = McpToolHelpers.optionalString(args, "sourceModel", resolveModelId(args));
        String targetId = MinecraftServerTools.requireString(args, "targetModel").trim();

        if (sourceId == null || sourceId.isEmpty())
        {
            throw new IllegalArgumentException("Missing required sourceModel");
        }

        ModelManager models = BBSModClient.getModels();

        if (!models.duplicateModel(sourceId, targetId))
        {
            throw new IllegalArgumentException("Failed to duplicate model '" + sourceId + "' to '" + targetId + "'");
        }

        ModelInstance loaded = models.reloadModel(targetId);
        activeModelId = targetId;

        JsonObject out = new JsonObject();
        out.addProperty("sourceModel", sourceId);
        out.addProperty("model", targetId);
        out.addProperty("editable", loaded != null && loaded.isEditable());

        return out;
    }


    private static JsonObject deleteModel(JsonObject args)
    {
        String id = requireModelId(args);
        ModelManager models = BBSModClient.getModels();

        if (!models.deleteModel(id))
        {
            throw new IllegalArgumentException("Failed to delete model '" + id + "' (must exist in user assets/models folder)");
        }

        if (id.equals(activeModelId))
        {
            activeModelId = "";
        }

        notifyModelEditorPanel(id, "MCP Delete Model", null, null, null);

        JsonObject out = new JsonObject();
        out.addProperty("deleted", id);

        return out;
    }


    private static JsonObject reloadModel(JsonObject args)
    {
        String id = requireModelId(args);
        ModelInstance reloaded = BBSModClient.getModels().reloadModel(id);

        if (reloaded == null)
        {
            throw new IllegalArgumentException("Failed to reload model: " + id);
        }

        notifyModelEditorPanel(id, "MCP Reload Model", null, null, reloaded);

        JsonObject out = new JsonObject();
        out.addProperty("model", id);
        out.addProperty("reloaded", true);
        out.addProperty("editable", reloaded.isEditable());

        return out;
    }


    private static JsonObject convertToEditable(JsonObject args)
    {
        String sourceId = requireModelId(args);
        String targetId = McpToolHelpers.optionalString(args, "targetModel", sourceId);
        ModelManager models = BBSModClient.getModels();
        ModelInstance source = requireLoadedInstance(sourceId);

        if (!(source.model instanceof Model cubic))
        {
            throw new IllegalArgumentException("Model '" + sourceId + "' is not a Cubic/Geo model and cannot be converted to .bbs.json");
        }

        File folder = models.resolveUserModelFolder(targetId);

        if (folder == null)
        {
            throw new IllegalArgumentException("Invalid target model id: " + targetId);
        }

        folder.mkdirs();

        MapType data = new MapType(false);
        data.put("model", cubic.toData());

        if (source.animations != null && !source.animations.animations.isEmpty())
        {
            data.put("animations", source.animations.toData());
        }

        File bbsFile = new File(folder, "model.bbs.json");

        if (!DataToString.writeSilently(bbsFile, data, true))
        {
            throw new IllegalStateException("Failed to write converted model.bbs.json for " + targetId);
        }

        if (source.config != null)
        {
            models.saveConfig(targetId, source.config);
        }

        ModelInstance reloaded = models.reloadModel(targetId);
        activeModelId = targetId;
        notifyModelEditorPanel(targetId, "MCP Convert Editable", null, null, reloaded);

        JsonObject out = new JsonObject();
        out.addProperty("sourceModel", sourceId);
        out.addProperty("model", targetId);
        out.addProperty("editable", reloaded != null && reloaded.isEditable());

        return out;
    }


    private static JsonObject mutateModel(String action, JsonObject args)
    {
        String id = requireModelId(args);
        ModelManager models = BBSModClient.getModels();
        ModelInstance instance = requireEditableCubicInstance(id);
        Model cubic = (Model) instance.model;
        Animations animations = instance.animations != null ? instance.animations : new Animations(models.parser);
        instance.animations = animations;

        MapType modelBefore = cubic.toData();
        MapType configBefore = instance.config != null ? instance.config.toData().asMap() : null;
        List<String[]> renames = new ArrayList<>();
        boolean writeAnimations = action.startsWith("anim_");

        JsonObject result = switch (action)
        {
            case "bone_add" -> BbsModelAuthoring.addBone(cubic, args);
            case "bone_set" -> BbsModelAuthoring.setBone(cubic, animations, args, renames);
            case "bone_remove" -> BbsModelAuthoring.removeBone(cubic, args);
            case "bone_reparent" -> BbsModelAuthoring.reparentBone(cubic, args);
            case "cube_add" -> BbsModelAuthoring.addCube(cubic, args);
            case "cube_set" -> BbsModelAuthoring.setCube(cubic, args);
            case "cube_remove" -> BbsModelAuthoring.removeCube(cubic, args);
            case "cube_duplicate" -> BbsModelAuthoring.duplicateCube(cubic, args);
            case "mesh_add" -> BbsModelAuthoring.addMesh(cubic, args);
            case "mesh_remove" -> BbsModelAuthoring.removeMesh(cubic, args);
            case "uv_set" -> BbsModelAuthoring.setUv(cubic, args);
            case "uv_auto_pack" -> BbsModelAuthoring.autoPackUvs(cubic, args);
            case "anim_create" -> BbsModelAuthoring.createAnimation(animations, models.parser, args);
            case "anim_delete" -> BbsModelAuthoring.deleteAnimation(animations, args);
            case "anim_set_keyframe" -> BbsModelAuthoring.setAnimationKeyframes(animations, models.parser, args);
            case "batch_edit" ->
            {
                JsonArray ops = BbsAnimationMcpTools.requireArray(args, "ops");
                JsonObject batchRes = BbsModelAuthoring.applyBatchOps(cubic, animations, models.parser, ops, renames);
                writeAnimations = batchRes.has("touchedAnimations") && batchRes.get("touchedAnimations").getAsBoolean();

                yield batchRes;
            }
            default -> throw new IllegalArgumentException("Unsupported mutation action: " + action);
        };

        if (!renames.isEmpty() && instance.config != null)
        {
            for (String[] pair : renames)
            {
                instance.config.renameBone(pair[0], pair[1]);
            }

            models.saveConfig(id, instance.config);
        }

        boolean saved = models.saveModelFull(instance, renames, writeAnimations);
        ModelInstance reloaded = models.reloadModel(id);
        activeModelId = id;
        notifyModelEditorPanel(id, "MCP " + action, modelBefore, configBefore, reloaded);

        result.addProperty("model", id);
        result.addProperty("saved", saved);
        result.addProperty("reloaded", reloaded != null);

        return result;
    }


    private static JsonObject getUvs(JsonObject args)
    {
        String id = requireModelId(args);
        ModelInstance instance = requireLoadedInstance(id);

        if (!(instance.model instanceof Model cubic))
        {
            throw new IllegalArgumentException("UV inspection requires a cubic model: " + id);
        }

        JsonObject out = BbsModelAuthoring.getUvs(cubic, args);
        out.addProperty("model", id);

        return out;
    }


    private static JsonObject handleExportUvTemplateWithImage(JsonObject args)
    {
        TemplateExport exported = buildAndWriteUvTemplate(args);
        String b64 = Base64.getEncoder().encodeToString(exported.pngBytes);

        return McpProtocol.imageWithTextResult(b64, "image/png", exported.meta.toString());
    }


    private static JsonObject exportUvTemplateJson(JsonObject args)
    {
        return buildAndWriteUvTemplate(args).meta;
    }


    private static TemplateExport buildAndWriteUvTemplate(JsonObject args)
    {
        String id = requireModelId(args);
        ModelInstance instance = requireLoadedInstance(id);

        if (!(instance.model instanceof Model cubic))
        {
            throw new IllegalArgumentException("UV template export requires a cubic model: " + id);
        }

        File outFile = resolveTextureOutputFile(id, McpToolHelpers.optionalString(args, "savePath"), "uv_template.png");
        Pixels pixels = BbsModelAuthoring.renderUvTemplate(cubic);
        byte[] pngBytes;

        try
        {
            outFile.getParentFile().mkdirs();
            PNGEncoder.writeToFile(pixels, outFile);
            pngBytes = Files.readAllBytes(outFile.toPath());
        }
        catch (Exception e)
        {
            throw new RuntimeException("Failed to export UV template PNG: " + e.getMessage(), e);
        }
        finally
        {
            pixels.delete();
        }

        JsonObject meta = new JsonObject();
        meta.addProperty("model", id);
        meta.addProperty("textureWidth", cubic.textureWidth);
        meta.addProperty("textureHeight", cubic.textureHeight);
        meta.addProperty("savedPath", outFile.getAbsolutePath());

        return new TemplateExport(pngBytes, meta);
    }


    private static JsonObject createOrPaintTexture(JsonObject args)
    {
        String id = requireModelId(args);
        ModelManager models = BBSModClient.getModels();
        ModelInstance instance = requireLoadedInstance(id);

        if (!(instance.model instanceof Model cubic))
        {
            throw new IllegalArgumentException("Texture authoring requires a cubic model: " + id);
        }

        String fileName = McpToolHelpers.optionalString(args, "filename", "model.png");
        File outFile = resolveModelAssetFile(id, fileName);
        outFile.getParentFile().mkdirs();

        String base64Png = McpToolHelpers.optionalString(args, "base64Png");

        if (base64Png != null && !base64Png.isEmpty())
        {
            try
            {
                Files.write(outFile.toPath(), Base64.getDecoder().decode(base64Png));
            }
            catch (Exception e)
            {
                throw new RuntimeException("Failed to write base64 PNG texture: " + e.getMessage(), e);
            }
        }
        else
        {
            Pixels existing = null;

            if (outFile.isFile() && !McpToolHelpers.optionalBool(args, "clear", false))
            {
                try (FileInputStream fis = new FileInputStream(outFile))
                {
                    existing = Pixels.fromPNGStream(fis);
                }
                catch (Exception ignored)
                {}
            }

            Pixels painted = BbsModelAuthoring.paintTexture(cubic, existing, args);

            try
            {
                PNGEncoder.writeToFile(painted, outFile);
            }
            catch (Exception e)
            {
                throw new RuntimeException("Failed to write painted texture PNG: " + e.getMessage(), e);
            }
            finally
            {
                if (existing != null && existing != painted)
                {
                    existing.delete();
                }

                painted.delete();
            }
        }

        Link texLink = Link.assets(ModelManager.MODELS_PREFIX + id + "/" + fileName.replace('\\', '/'));

        if (McpToolHelpers.optionalBool(args, "bind", false) && instance.config != null)
        {
            instance.config.texture.set(texLink);
            models.saveConfig(id, instance.config);
        }

        BBSModClient.getTextures().delete(texLink);
        FormThumbnailCache.markDirty();
        ModelInstance reloaded = models.reloadModel(id);
        notifyModelEditorPanel(id, "MCP Texture Update", null, null, reloaded);

        JsonObject out = new JsonObject();
        out.addProperty("model", id);
        out.addProperty("texture", texLink.toString());
        out.addProperty("savedPath", outFile.getAbsolutePath());
        out.addProperty("reloaded", true);

        return out;
    }


    private static JsonObject reloadTexture(JsonObject args)
    {
        String id = resolveModelId(args);
        String texture = McpToolHelpers.optionalString(args, "texture");
        Link link;

        if (texture != null && !texture.isEmpty())
        {
            link = Link.create(texture);
        }
        else if (!id.isEmpty())
        {
            String fileName = McpToolHelpers.optionalString(args, "filename", "model.png");
            link = Link.assets(ModelManager.MODELS_PREFIX + id + "/" + fileName.replace('\\', '/'));
        }
        else
        {
            throw new IllegalArgumentException("Missing required model or texture parameter");
        }

        BBSModClient.getTextures().delete(link);
        FormThumbnailCache.markDirty();

        if (!id.isEmpty())
        {
            ModelInstance reloaded = BBSModClient.getModels().reloadModel(id);
            notifyModelEditorPanel(id, "MCP Texture Reload", null, null, reloaded);
        }

        JsonObject out = new JsonObject();
        out.addProperty("texture", link.toString());
        out.addProperty("reloaded", true);

        return out;
    }


    private static JsonObject listAnimations(JsonObject args)
    {
        String id = requireModelId(args);
        ModelInstance instance = requireLoadedInstance(id);

        JsonObject out = new JsonObject();
        out.addProperty("model", id);
        out.add("animations", BbsModelAuthoring.listAnimations(instance.animations));

        return out;
    }


    private static JsonObject getConfig(JsonObject args)
    {
        String id = requireModelId(args);
        ModelInstance instance = requireLoadedInstance(id);

        JsonObject out = new JsonObject();
        out.addProperty("model", id);
        out.add("config", serializeConfig(instance.config));

        return out;
    }


    private static JsonObject setConfig(JsonObject args)
    {
        String id = requireModelId(args);
        ModelManager models = BBSModClient.getModels();
        ModelInstance instance = requireLoadedInstance(id);

        if (instance.config == null)
        {
            throw new IllegalStateException("Model has no config: " + id);
        }

        MapType configBefore = instance.config.toData().asMap();
        MapType modelBefore = instance.model instanceof Model cubic ? cubic.toData() : null;

        if (args.has("properties") && args.get("properties").isJsonObject())
        {
            for (Map.Entry<String, JsonElement> entry : args.getAsJsonObject("properties").entrySet())
            {
                applyConfigProperty(instance.config, entry.getKey(), entry.getValue());
            }
        }

        if (McpToolHelpers.hasArg(args, "texture"))
        {
            instance.config.texture.set(Link.create(args.get("texture").getAsString()));
        }

        if (McpToolHelpers.hasArg(args, "anchor"))
        {
            instance.config.anchor.set(args.get("anchor").getAsString());
        }

        if (McpToolHelpers.hasArg(args, "uiScale"))
        {
            instance.config.uiScale.set(args.get("uiScale").getAsFloat());
        }

        if (McpToolHelpers.hasArg(args, "culling"))
        {
            instance.config.culling.set(args.get("culling").getAsBoolean());
        }

        if (McpToolHelpers.hasArg(args, "procedural"))
        {
            instance.config.procedural.set(args.get("procedural").getAsBoolean());
        }

        boolean saved = models.saveConfig(id, instance.config);
        ModelInstance reloaded = models.reloadModel(id);
        notifyModelEditorPanel(id, "MCP Config Update", modelBefore, configBefore, reloaded);

        JsonObject out = new JsonObject();
        out.addProperty("model", id);
        out.addProperty("saved", saved);
        out.add("config", serializeConfig(reloaded != null ? reloaded.config : instance.config));

        return out;
    }


    private static void applyConfigProperty(ModelConfig config, String key, JsonElement valueEl)
    {
        BaseValue prop = config.get(key);

        if (prop == null)
        {
            throw new IllegalArgumentException("Unknown ModelConfig property: " + key);
        }

        prop.preNotify();

        if (prop instanceof ValueString vs && valueEl != null && valueEl.isJsonPrimitive())
        {
            vs.set(valueEl.getAsString());
        }
        else
        {
            String raw = valueEl.isJsonPrimitive() && valueEl.getAsJsonPrimitive().isString()
                ? valueEl.getAsString()
                : valueEl.toString();
            BaseType parsed = DataToString.fromString(raw);

            if (parsed == null)
            {
                parsed = new StringType(raw);
            }

            prop.fromData(parsed);
        }

        prop.postNotify();
    }


    private static JsonObject serializeConfig(ModelConfig config)
    {
        JsonObject out = new JsonObject();

        if (config == null)
        {
            return out;
        }

        for (BaseValue value : config.getAll())
        {
            out.addProperty(value.getId(), McpToolHelpers.dataToString(value.toData()));
        }

        return out;
    }


    private static void openInModelEditorUi(String id)
    {
        McpWorkspace.assertUserUiAllowed("bbs_model openUi", McpAgentManager.isUserControlAllowed());
        UIDashboard dashboard = BBSModClient.getDashboard();
        UIModelEditorPanel panel = dashboard.getPanel(UIModelEditorPanel.class);
        dashboard.setPanel(panel);

        if (panel != null)
        {
            panel.requestData(id);
        }

        UIScreen.open(dashboard);
    }


    private static void notifyModelEditorPanel(String modelId, String label, MapType modelBefore, MapType configBefore, ModelInstance reloaded)
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIModelEditorPanel panel = dashboard != null ? dashboard.getPanel(UIModelEditorPanel.class) : null;

        if (panel != null)
        {
            panel.onExternalModelReloaded(modelId, label, modelBefore, configBefore, reloaded);
        }
    }


    private static String resolveModelId(JsonObject args)
    {
        String explicit = McpToolHelpers.optionalString(args, "model");

        if (explicit != null && !explicit.isEmpty())
        {
            return explicit;
        }

        String id = McpToolHelpers.optionalString(args, "id");

        if (id != null && !id.isEmpty())
        {
            return id;
        }

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIModelEditorPanel panel = dashboard != null ? dashboard.getPanel(UIModelEditorPanel.class) : null;

        if (panel != null && panel.getData() != null && panel.getData().getId() != null && !panel.getData().getId().isEmpty())
        {
            return panel.getData().getId();
        }

        return activeModelId;
    }


    private static String requireModelId(JsonObject args)
    {
        String id = resolveModelId(args);

        if (id == null || id.isEmpty())
        {
            throw new IllegalArgumentException("Missing required model parameter (and no model is currently active)");
        }

        return id;
    }


    private static ModelInstance requireLoadedInstance(String id)
    {
        ModelManager models = BBSModClient.getModels();
        ModelInstance instance = models.models.get(id);

        if (instance == null)
        {
            instance = models.loadModel(id);
        }

        if (instance == null)
        {
            throw new IllegalArgumentException("Model not found: " + id);
        }

        return instance;
    }


    private static ModelInstance requireEditableCubicInstance(String id)
    {
        ModelInstance instance = requireLoadedInstance(id);

        if (!instance.isEditable() || !(instance.model instanceof Model))
        {
            throw new IllegalArgumentException("Model '" + id + "' is not editable (.bbs.json). Call bbs_model(action=\"convert_editable\", model=\"" + id + "\") first.");
        }

        return instance;
    }


    private static File resolveModelAssetFile(String modelId, String relativeName)
    {
        File folder = BBSModClient.getModels().resolveUserModelFolder(modelId);

        if (folder == null)
        {
            throw new IllegalArgumentException("Invalid model id: " + modelId);
        }

        Path root = folder.toPath().toAbsolutePath().normalize();
        Path resolved = root.resolve(relativeName).normalize();

        if (!resolved.startsWith(root) || resolved.equals(root))
        {
            throw new IllegalArgumentException("Texture filename must stay inside model folder: " + relativeName);
        }

        return resolved.toFile();
    }


    private static File resolveTextureOutputFile(String modelId, String savePath, String defaultName)
    {
        if (savePath != null && !savePath.isEmpty())
        {
            return McpToolHelpers.resolveGameSafePath(savePath).toFile();
        }

        return resolveModelAssetFile(modelId, defaultName);
    }


    private static JsonObject modelSchema()
    {
        JsonObject schema = MinecraftServerTools.schema(
            new String[] {"action"},
            "action", "string", "list | inspect | create | open | save | duplicate | delete | reload | convert_editable | bone_add | bone_set | bone_remove | bone_reparent | cube_add | cube_set | cube_remove | cube_duplicate | mesh_add | mesh_remove | batch_edit | uv_get | uv_set | uv_auto_pack | texture_export_uv_template | texture_create | texture_reload | anim_list | anim_create | anim_delete | anim_set_keyframe | config_get | config_set | preview",
            "model", "string", "Model key under assets/models/<key> (optional if open in Model Editor or set via create/open)",
            "id", "string", "Alias for model (required for create)",
            "sourceModel", "string", "Source model key (duplicate)",
            "targetModel", "string", "Target model key (duplicate, convert_editable)",
            "query", "string", "Case-insensitive filter substring (list)",
            "limit", "integer", "Max results (list, default 100)",
            "textureWidth", "integer", "Texture atlas width 16..2048 (create, uv_set, default 64)",
            "textureHeight", "integer", "Texture atlas height 16..2048 (create, uv_set, default 64)",
            "empty", "boolean", "Create model with no starter cube (create, default false)",
            "openUi", "boolean", "Also open in UIModelEditorPanel (requires mcpAllowUserControl=true)",
            "writeAnimations", "boolean", "Persist animations into model.bbs.json (save, default true)",
            "bone", "string", "Bone/group name (bone_*, cube_*, mesh_*, uv_*, anim_set_keyframe)",
            "parent", "string", "Parent bone name or empty string for root (bone_add, bone_reparent)",
            "rename", "string", "New bone name (bone_set; cascades to config and animations)",
            "pivotOnly", "boolean", "Move bone pivot without shifting geometry (bone_set, default true)",
            "centerPivot", "boolean", "Center bone pivot on its geometry bounds (bone_set)",
            "keepChildren", "boolean", "Reparent child bones to parent on bone_remove (default false)",
            "index", "integer", "Sibling index (bone_reparent)",
            "cubeIndex", "integer", "0-based cube index inside bone (cube_set/remove/duplicate, uv_get/set)",
            "cubeName", "string", "Cube name lookup alternative to cubeIndex",
            "targetBone", "string", "Destination bone for cube_duplicate",
            "meshIndex", "integer", "0-based mesh index inside bone (mesh_remove)",
            "name", "string", "Cube name (cube_add/set/duplicate) or animation clip name (anim_*)",
            "material", "string", "Optional cube/mesh material name",
            "inflate", "number", "Cube inflate/offset in model pixels (cube_add/set)",
            "mirror", "boolean", "Mirror box-UV unwrap (cube_add/set, uv_set, uv_auto_pack)",
            "mirrorX", "boolean", "Mirror duplicated cube across X=0 (cube_duplicate)",
            "padding", "integer", "Pixel gap between packed UV blocks (uv_auto_pack, default 1)",
            "autoResize", "boolean", "Grow texture atlas to fit all cubes (uv_auto_pack, default true)",
            "filename", "string", "Relative PNG filename inside model folder (texture_create/reload, default model.png)",
            "texture", "string", "Texture link path (texture_reload, config_set)",
            "base64Png", "string", "Optional raw base64-encoded PNG bytes (texture_create)",
            "bgColor", "string", "Background hex color (texture_create, preview)",
            "clear", "boolean", "Clear existing texture before painting (texture_create, default false)",
            "bind", "boolean", "Bind created texture to config.texture (texture_create, default false)",
            "returnImage", "boolean", "Return UV template PNG inline as image (texture_export_uv_template, default true)",
            "duration", "number", "Animation duration in seconds (anim_create)",
            "durationTicks", "integer", "Animation duration in ticks (anim_create)",
            "tick", "integer", "Keyframe tick (anim_set_keyframe) or preview tick",
            "time", "number", "Keyframe time in seconds (anim_set_keyframe)",
            "interp", "string", "Animation interpolation key e.g. linear, catmullrom, step, easeInOutCubic",
            "anchor", "string", "ModelConfig anchor bone (config_set)",
            "uiScale", "number", "ModelConfig UI scale (config_set)",
            "culling", "boolean", "ModelConfig frustum culling flag (config_set)",
            "procedural", "boolean", "ModelConfig procedural animation flag (config_set)",
            "animation", "string", "Animation name to evaluate in preview",
            "angle", "string", "Preview camera preset: sheet (default) | three_quarter | front | back | left | right | top | bottom",
            "focusBone", "string", "Bone to center and zoom on in preview",
            "highlightBone", "string", "Bone to highlight in wireframe preview",
            "highlightCube", "integer", "Cube index to highlight in wireframe preview",
            "showPivots", "boolean", "Render bone pivot XYZ axes in preview",
            "showWireframe", "boolean", "Render cube wireframe outlines in preview",
            "showBounds", "boolean", "Render model bounding box in preview",
            "width", "integer", "Image width in pixels (preview/texture_create)",
            "height", "integer", "Image height in pixels (preview/texture_create)",
            "savePath", "string", "Optional game-folder relative PNG output path (preview, texture_export_uv_template)",
            "format", "string", "Preview output format: image (default PNG) | text | ascii | emoji | hybrid",
            "cols", "integer", "Text/ASCII/Emoji grid columns 16..96 (preview, default 40)",
            "rows", "integer", "Text/ASCII/Emoji grid rows 8..48 (preview, default 20)"
        );

        JsonObject props = schema.getAsJsonObject("properties");
        McpToolHelpers.addArrayProp(props, "ticks", "integer", "Optional array of ticks (max 16) for frame-by-frame animation preview in text/ascii/emoji/hybrid format");
        McpToolHelpers.addArrayProp(props, "pivot", "number", "[x,y,z] pivot in model pixels");
        McpToolHelpers.addArrayProp(props, "origin", "number", "[x,y,z] cube min corner in model pixels (alias: from)");
        McpToolHelpers.addArrayProp(props, "from", "number", "[x,y,z] cube min corner in model pixels");
        McpToolHelpers.addArrayProp(props, "size", "number", "[w,h,d] cube dimensions in model pixels");
        McpToolHelpers.addArrayProp(props, "rotate", "number", "[rx,ry,rz] Euler rotation in degrees");
        McpToolHelpers.addArrayProp(props, "offset", "number", "[dx,dy,dz] translation offset (cube_duplicate)");
        McpToolHelpers.addArrayProp(props, "scaleBranch", "number", "[sx,sy,sz] subtree scale factors (bone_set)");
        McpToolHelpers.addArrayProp(props, "boxUv", "number", "[u,v] box-UV origin in texture pixels");
        McpToolHelpers.addArrayProp(props, "hiddenFaces", "string", "Face names to hide (front/north, back/south, right/east, left/west, top/up, bottom/down)");
        McpToolHelpers.addArrayProp(props, "vertices", "number", "Flat float triangle vertex list (mesh_add)");
        McpToolHelpers.addArrayProp(props, "uvs", "number", "Flat float UV list for mesh_add (or object for per-face cube UVs)");
        McpToolHelpers.addArrayProp(props, "translate", "number", "[x,y,z] translation keyframe (anim_set_keyframe)");
        McpToolHelpers.addArrayProp(props, "scale", "number", "[sx,sy,sz] scale keyframe (anim_set_keyframe)");
        McpToolHelpers.addObjectProp(props, "faces", "Per-face UV rectangles: {front|north: [x1,y1,x2,y2(,rot)], ...}");
        McpToolHelpers.addObjectProp(props, "properties", "ModelConfig key->value overrides (config_set)");
        McpToolHelpers.addArrayProp(props, "ops", "object", "Atomic batch ops array for batch_edit (each {op: 'bone_add'|'cube_add'|..., ...})");
        McpToolHelpers.addArrayProp(props, "fills", "object", "UV-aligned color fills for texture_create: [{bone?, cubeIndex?, face?, color}]");
        McpToolHelpers.addArrayProp(props, "rects", "object", "2D texture rectangles for texture_create: [{x,y,w,h,color}]");
        McpToolHelpers.addArrayProp(props, "pixels", "object", "2D pixel writes for texture_create: [{x,y,color}]");
        McpToolHelpers.addArrayProp(props, "entries", "object", "Bulk animation keyframes for anim_set_keyframe: [{bone?, tick|time, translate?, rotate?, scale?, interp?}]");

        return schema;
    }


    private BbsModelMcpTools()
    {}


    private record TemplateExport(byte[] pngBytes, JsonObject meta)
    {}
}
