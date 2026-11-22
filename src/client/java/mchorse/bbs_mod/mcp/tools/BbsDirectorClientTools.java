package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.Map;

/**
 * Client-side director MCP tools for model skeleton introspection,
 * viewport camera control, storyboard previews, and live physics scenes.
 */
public class BbsDirectorClientTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_model_inspect",
            "Inspect a BBS model's bone hierarchy, rest translations, animations, shape keys, anchor, and materials.",
            false,
            MinecraftServerTools.schema(new String[] {"model"},
                "model", "string", "Model key from bbs_form_list_models / bbs_model_search"),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnClient(() -> inspectModel(args)).toString())
        ));
    }


    private static JsonObject inspectModel(JsonObject args)
    {
        String key = MinecraftServerTools.requireString(args, "model");
        ModelInstance inst = BBSModClient.getModels().getModel(key);

        if (inst == null)
        {
            inst = BBSModClient.getModels().loadModel(key);
        }

        if (inst == null || inst.getModel() == null)
        {
            throw new IllegalArgumentException("Model not found or failed to load: " + key);
        }

        IModel model = inst.getModel();
        JsonObject out = new JsonObject();
        out.addProperty("model", key);
        out.addProperty("modelClass", model.getClass().getSimpleName());
        out.addProperty("anchor", inst.getAnchor());

        if (inst.baseTexture != null)
        {
            out.addProperty("baseTexture", inst.baseTexture.toString());
        }

        JsonArray bonesArr = new JsonArray();

        for (String boneName : model.getGroupKeysInHierarchyOrder())
        {
            JsonObject b = new JsonObject();
            b.addProperty("name", boneName);

            String parent = model.getParentGroupKey(boneName);

            if (parent != null)
            {
                b.addProperty("parent", parent);
            }

            Collection<String> children = model.getDirectChildrenKeys(boneName);

            if (children != null && !children.isEmpty())
            {
                JsonArray chArr = new JsonArray();

                for (String c : children)
                {
                    chArr.add(c);
                }

                b.add("children", chArr);
            }

            RigBone rigBone = model.getBone(boneName);

            if (rigBone != null)
            {
                Vector3f rest = rigBone.getRestTranslation();

                if (rest != null)
                {
                    JsonArray restArr = new JsonArray();
                    restArr.add(rest.x);
                    restArr.add(rest.y);
                    restArr.add(rest.z);
                    b.add("restTranslation", restArr);
                }

                b.addProperty("rotationInDegrees", rigBone.isRotationInDegrees());
            }

            bonesArr.add(b);
        }

        out.addProperty("boneCount", bonesArr.size());
        out.add("bones", bonesArr);

        JsonArray animsArr = new JsonArray();

        if (inst.getAnimations() != null)
        {
            for (Map.Entry<String, Animation> entry : inst.getAnimations().animations.entrySet())
            {
                JsonObject a = new JsonObject();
                a.addProperty("id", entry.getKey());
                a.addProperty("length", entry.getValue().getLength());
                animsArr.add(a);
            }
        }

        out.add("animations", animsArr);

        JsonArray shapeKeysArr = new JsonArray();

        for (String sk : model.getShapeKeys())
        {
            shapeKeysArr.add(sk);
        }

        out.add("shapeKeys", shapeKeysArr);

        JsonArray matsArr = new JsonArray();

        if (inst.materials != null)
        {
            for (String m : inst.materials)
            {
                matsArr.add(m);
            }
        }

        out.add("materials", matsArr);

        return out;
    }
}
