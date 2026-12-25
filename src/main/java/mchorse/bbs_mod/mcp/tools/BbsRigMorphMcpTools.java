package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mchorse.bbs_mod.cubic.constraints.BoneConstraint;
import mchorse.bbs_mod.cubic.constraints.BoneConstraintsIO;
import mchorse.bbs_mod.cubic.ik.BoneIKIO;
import mchorse.bbs_mod.cubic.ik.IKControl;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.McpTool;
import mchorse.bbs_mod.mcp.McpToolRegistry;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.agent.McpAgentPlayer;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ServerNetwork;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Unified common MCP tool for skeleton posing, actions, Cubic IK/bone constraints, and player morph helpers.
 */
public class BbsRigMorphMcpTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool(
            "bbs_pose",
            "Unified limb posing, action overrides, Cubic IK chains, and bone rotation constraints on a replay ModelForm/MobForm.",
            true,
            poseAndRigSchema(),
            (args) -> McpProtocol.textResult(McpDispatcher.runOnMain(() -> handlePoseOrRig(args)).toString())
        ));
    }


    private static JsonObject handlePoseOrRig(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase();

        if (action.startsWith("ik_") || action.startsWith("constraint_"))
        {
            return handleIkConstraints(args);
        }

        return BbsAnimationMcpTools.handlePose(args);
    }


    public static void applyIkSet(ModelForm mf, JsonObject args)
    {
        String boneName = MinecraftServerTools.requireString(args, "bone");
        String target = MinecraftServerTools.requireString(args, "target");
        FormBone bone = mf.bones.getOrCreate(boneName);

        bone.ikTarget.set(target);

        if (args.has("poleTarget") && !args.get("poleTarget").isJsonNull())
        {
            bone.ikPoleTarget.set(args.get("poleTarget").getAsString());
        }

        if (args.has("chainLength") && !args.get("chainLength").isJsonNull())
        {
            bone.ikChainLength.set(Math.max(0, args.get("chainLength").getAsInt()));
        }

        if (args.has("tipRotation") && !args.get("tipRotation").isJsonNull())
        {
            bone.ikTipRotation.set(args.get("tipRotation").getAsBoolean());
        }

        if (args.has("stretch") && !args.get("stretch").isJsonNull())
        {
            bone.ikStretch.set(args.get("stretch").getAsBoolean());
        }

        if (args.has("squash") && !args.get("squash").isJsonNull())
        {
            bone.ikSquash.set(args.get("squash").getAsBoolean());
        }

        if (args.has("classic") && !args.get("classic").isJsonNull())
        {
            bone.ikClassic.set(args.get("classic").getAsBoolean());
        }

        IKControl control = bone.ik.get().copy();

        if (args.has("enabled") && !args.get("enabled").isJsonNull())
        {
            control.enabled = args.get("enabled").getAsBoolean();
        }
        else
        {
            control.enabled = true;
        }

        if (args.has("pole") && !args.get("pole").isJsonNull())
        {
            control.pole = args.get("pole").getAsBoolean();
        }

        if (args.has("poleAngle") && !args.get("poleAngle").isJsonNull())
        {
            control.poleAngle = args.get("poleAngle").getAsFloat();
        }

        if (args.has("softness") && !args.get("softness").isJsonNull())
        {
            control.softness = Math.max(0F, Math.min(1F, args.get("softness").getAsFloat()));
        }

        if (args.has("weight") && !args.get("weight").isJsonNull())
        {
            control.weight = Math.max(0F, Math.min(1F, args.get("weight").getAsFloat()));
        }

        bone.ik.set(control);
    }


    public static void applyIkRemove(ModelForm mf, String boneName)
    {
        FormBone bone = mf.bones.getOrCreate(boneName);
        BoneIKIO.clearChain(bone);
    }


    public static void applyConstraintSet(ModelForm mf, JsonObject args)
    {
        String boneName = MinecraftServerTools.requireString(args, "bone");
        FormBone bone = mf.bones.getOrCreate(boneName);
        BoneConstraint c = bone.constraints.get().copy();

        if (args.has("limits") && args.get("limits").isJsonArray())
        {
            JsonArray arr = args.getAsJsonArray("limits");
            c.limitX = arr.size() > 0 && arr.get(0).getAsBoolean();
            c.limitY = arr.size() > 1 && arr.get(1).getAsBoolean();
            c.limitZ = arr.size() > 2 && arr.get(2).getAsBoolean();
        }
        else
        {
            c.limitX = true;
            c.limitY = true;
            c.limitZ = true;
        }

        if (args.has("min") && args.get("min").isJsonArray())
        {
            JsonArray arr = args.getAsJsonArray("min");

            if (arr.size() > 0)
            {
                c.minX = arr.get(0).getAsFloat();
            }

            if (arr.size() > 1)
            {
                c.minY = arr.get(1).getAsFloat();
            }

            if (arr.size() > 2)
            {
                c.minZ = arr.get(2).getAsFloat();
            }
        }

        if (args.has("max") && args.get("max").isJsonArray())
        {
            JsonArray arr = args.getAsJsonArray("max");

            if (arr.size() > 0)
            {
                c.maxX = arr.get(0).getAsFloat();
            }

            if (arr.size() > 1)
            {
                c.maxY = arr.get(1).getAsFloat();
            }

            if (arr.size() > 2)
            {
                c.maxZ = arr.get(2).getAsFloat();
            }
        }

        bone.constraints.set(c);
    }


    public static void applyConstraintRemove(ModelForm mf, String boneName)
    {
        FormBone bone = mf.bones.getOrCreate(boneName);
        BoneConstraint neutral = bone.constraints.get().copy();
        neutral.identity();
        bone.constraints.set(neutral);
    }


    public static void assertMorphTargetAllowed(String target, boolean allowUserControl)
    {
        if ("user".equalsIgnoreCase(target) && !allowUserControl)
        {
            throw new IllegalStateException("Morphing the user player is disabled by default (enable mcpAllowUserControl in settings)");
        }
    }


    private static JsonObject handleIkConstraints(JsonObject args)
    {
        String action = MinecraftServerTools.requireString(args, "action").toLowerCase();
        Project film = McpToolHelpers.resolveFilm(args);
        String filmId = film.getId();
        int replayIndex = McpToolHelpers.optionalInt(args, "replayIndex", 0);
        String formPath = BbsAnimationMcpTools.optionalString(args, "formPath");

        McpAgentManager.getInstance().getDefaultSession().recordToolActivity("bbs_pose:" + action);
        Character replay = McpToolHelpers.requireReplay(film, replayIndex);
        Form resolved = McpToolHelpers.resolveForm(replay.form.get(), formPath);

        if (!(resolved instanceof ModelForm mf))
        {
            throw new IllegalArgumentException("Target form is not a ModelForm");
        }

        switch (action)
        {
            case "ik_list":
                return mapTypeToJson("ik", BoneIKIO.write(mf.bones));
            case "ik_set":
            {
                applyIkSet(mf, args);
                McpToolHelpers.saveFilm(filmId, film);

                return mapTypeToJson("ik", BoneIKIO.write(mf.bones));
            }
            case "ik_remove":
            {
                applyIkRemove(mf, MinecraftServerTools.requireString(args, "bone"));
                McpToolHelpers.saveFilm(filmId, film);

                return mapTypeToJson("ik", BoneIKIO.write(mf.bones));
            }
            case "constraint_list":
                return mapTypeToJson("constraints", BoneConstraintsIO.write(mf.bones));
            case "constraint_set":
            {
                applyConstraintSet(mf, args);
                McpToolHelpers.saveFilm(filmId, film);

                return mapTypeToJson("constraints", BoneConstraintsIO.write(mf.bones));
            }
            case "constraint_remove":
            {
                applyConstraintRemove(mf, MinecraftServerTools.requireString(args, "bone"));
                McpToolHelpers.saveFilm(filmId, film);

                return mapTypeToJson("constraints", BoneConstraintsIO.write(mf.bones));
            }
            default:
                throw new IllegalArgumentException("Unknown bbs_pose rig action: " + action);
        }
    }


    private static JsonObject mapTypeToJson(String key, MapType map)
    {
        JsonObject out = new JsonObject();
        out.addProperty(key + "Data", DataToString.toString(map, true));

        return out;
    }


    public static JsonObject handleMorph(MinecraftServer server, JsonObject args)
    {
        String rawAction = MinecraftServerTools.requireString(args, "action").toLowerCase();
        String action = rawAction.startsWith("morph_") ? rawAction.substring("morph_".length()) : rawAction;
        String target = args.has("target") && !args.get("target").isJsonNull() ? args.get("target").getAsString() : "ai";
        assertMorphTargetAllowed(target, McpAgentManager.isUserControlAllowed());
        McpAgentManager.getInstance().getDefaultSession().recordToolActivity("bbs_form:" + rawAction);

        ServerPlayerEntity player;

        if ("user".equalsIgnoreCase(target))
        {
            if (server.getPlayerManager().getPlayerList().isEmpty())
            {
                throw new IllegalStateException("No online user player found");
            }

            player = server.getPlayerManager().getPlayerList().get(0);
        }
        else
        {
            player = McpAgentManager.getInstance().getOrSpawnAgent(server);
        }

        Morph morph = Morph.getMorph(player);

        if (morph == null)
        {
            throw new IllegalStateException("Target player has no Morph component");
        }

        switch (action)
        {
            case "get":
                return morphStatusJson(player, morph);
            case "set":
            {
                Form form;

                if (args.has("form") && !args.get("form").isJsonNull() && !args.get("form").getAsString().isEmpty())
                {
                    BaseType parsed = DataToString.fromString(args.get("form").getAsString());

                    if (!(parsed instanceof MapType map))
                    {
                        throw new IllegalArgumentException("Invalid SNBT form data");
                    }

                    form = FormUtils.fromData(map);
                }
                else if (args.has("model") && !args.get("model").isJsonNull() && !args.get("model").getAsString().isEmpty())
                {
                    ModelForm mf = new ModelForm();
                    mf.model.set(args.get("model").getAsString());
                    form = mf;
                }
                else
                {
                    throw new IllegalArgumentException("bbs_morph set requires 'form' (SNBT) or 'model' key");
                }

                morph.setForm(form);
                ServerNetwork.sendMorphToTracked(player, morph.getForm());

                return morphStatusJson(player, morph);
            }
            case "clear":
            {
                morph.setForm(null);
                ServerNetwork.sendMorphToTracked(player, null);

                return morphStatusJson(player, morph);
            }
            default:
                throw new IllegalArgumentException("Unknown bbs_morph action: " + action);
        }
    }


    private static JsonObject morphStatusJson(ServerPlayerEntity player, Morph morph)
    {
        JsonObject out = new JsonObject();
        out.addProperty("player", player.getName().getString());
        out.addProperty("isAiAgent", player instanceof McpAgentPlayer);
        Form form = morph.getForm();
        out.addProperty("morphed", form != null);

        if (form != null)
        {
            out.addProperty("formId", form.getFormId());
            out.addProperty("data", DataToString.toString(FormUtils.toData(form), true));
        }

        return out;
    }


    private static JsonObject poseAndRigSchema()
    {
        JsonObject schema = MinecraftServerTools.schema(
            new String[] {"action"},
            "action", "string", "get | set_bone | reset | keyframe_bone | keyframe_pose | list_tracks | actions_set | ik_list | ik_set | ik_remove | constraint_list | constraint_set | constraint_remove",
            "id", "string", "Film ID (optional if a film is currently open)",
            "replayIndex", "integer", "Replay index (default 0)",
            "formPath", "string", "Optional nested body-part form path",
            "overlay", "boolean", "Target pose_overlay instead of pose (default false)",
            "radians", "boolean", "Interpret rotations as radians instead of degrees (default false)",
            "bone", "string", "Bone/limb name",
            "tick", "number", "Keyframe tick (keyframe_bone / keyframe_pose / actions_set)",
            "interp", "string", "Interpolation key (e.g. linear, cubic_inout, bezier)",
            "fromCurrent", "boolean", "For keyframe_pose: start from current pose (default true)",
            "slot", "string", "Action slot name (actions_set, e.g. idle, running)",
            "name", "string", "Animation name (actions_set)",
            "loop", "boolean", "Action loop flag (actions_set)",
            "speed", "number", "Action playback speed (actions_set)",
            "fade", "number", "Action fade ticks (actions_set)",
            "remove", "boolean", "Remove slot override (actions_set)",
            "target", "string", "IK target bone/anchor name (ik_set)",
            "poleTarget", "string", "IK pole target bone name (ik_set)",
            "chainLength", "integer", "IK chain length (ik_set)",
            "tipRotation", "boolean", "Copy tip rotation (ik_set)",
            "stretch", "boolean", "Allow IK stretch (ik_set)",
            "squash", "boolean", "Allow IK squash (ik_set)",
            "classic", "boolean", "Classic two-bone solver (ik_set)",
            "enabled", "boolean", "Enable IK (ik_set)",
            "pole", "boolean", "Enable pole vector (ik_set)",
            "poleAngle", "number", "Pole angle degrees (ik_set)",
            "softness", "number", "Softness 0..1 (ik_set)",
            "weight", "number", "Weight 0..1 (ik_set)"
        );
        JsonObject props = schema.getAsJsonObject("properties");
        McpToolHelpers.addObjectProp(props, "bones", "Map of boneName -> {translate, rotate, scale, fix, visible, color, lighting} (or array of bone names for reset)");
        addArrayProp(props, "translate", "[x, y, z] translation (set_bone/keyframe_bone)");
        addArrayProp(props, "rotate", "[x, y, z] rotation in degrees/radians (set_bone/keyframe_bone)");
        addArrayProp(props, "scale", "[x, y, z] scale (set_bone/keyframe_bone)");
        addArrayProp(props, "entries", "Bulk array for keyframe_bone: [{bone, tick, translate?, rotate?, scale?, interp?}]");
        addArrayProp(props, "limits", "Boolean array [x, y, z] enabling rotation limits (constraint_set)");
        addArrayProp(props, "min", "Float array [x, y, z] min rotation degrees (constraint_set)");
        addArrayProp(props, "max", "Float array [x, y, z] max rotation degrees (constraint_set)");

        return schema;
    }


    private static void addArrayProp(JsonObject props, String name, String desc)
    {
        JsonObject arr = new JsonObject();
        arr.addProperty("type", "array");
        arr.addProperty("description", desc);
        props.add(name, arr);
    }
}
