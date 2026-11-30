package mchorse.bbs_mod.mcp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mchorse.bbs_mod.BBSMod;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Auto-installs BBS MCP server configuration and skill files into supported AI harness config directories.
 */
public class McpHarnessInstaller
{
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final String[] SKILL_TOPICS = {
        "film-camera-export",
        "actors-animation-pov",
        "world-lights-physics",
        "ai-player-workspace-vision"
    };


    public static Path getDefaultSettingsSkillPath()
    {
        return BBSMod.getSettingsFolder().toPath().resolve("mcp_skill/bbs-mcp");
    }


    public static Path getSkillPath(Harness harness)
    {
        Path home = Path.of(System.getProperty("user.home"));

        return switch (harness)
        {
            case OMP -> home.resolve(".omp/agent/skills/bbs-mcp");
            case OPENCODE -> home.resolve(".config/opencode/skills/bbs-mcp");
            case CLAUDE_CODE -> home.resolve(".claude/skills/bbs-mcp");
            case ANTIGRAVITY -> home.resolve(".gemini/config/skills/bbs-mcp");
        };
    }


    public static Path exportSkillToSettings() throws IOException
    {
        return exportSkillTo(getDefaultSettingsSkillPath());
    }


    public static Path exportSkillTo(Path targetDir) throws IOException
    {
        Path refsDir = targetDir.resolve("references");
        Files.createDirectories(refsDir);

        String skillMd = "---\n"
            + "name: bbs-mcp\n"
            + "description: Use when operating the Minecraft BBS Orbit MCP server to inspect worlds, build films, animate actors, place cameras, lights, or physics, preview frames, or export videos, especially when tempted to guess tool parameters, skip visual inspection, or touch user UI.\n"
            + "---\n\n"
            + McpGuide.readTopic("overview")
            + "\n\n## Bundled References\n"
            + "- `references/film-camera-export.md`\n"
            + "- `references/actors-animation-pov.md`\n"
            + "- `references/world-lights-physics.md`\n"
            + "- `references/ai-player-workspace-vision.md`\n";

        Files.writeString(targetDir.resolve("SKILL.md"), skillMd, StandardCharsets.UTF_8);

        for (String topic : SKILL_TOPICS)
        {
            Files.writeString(refsDir.resolve(topic + ".md"), McpGuide.readTopic(topic), StandardCharsets.UTF_8);
        }

        return targetDir;
    }


    public static Path getConfigPath(Harness harness)
    {
        Path home = Path.of(System.getProperty("user.home"));

        return switch (harness)
        {
            case OMP -> home.resolve(".omp/agent/mcp.json");
            case OPENCODE -> home.resolve(".config/opencode/opencode.json");
            case CLAUDE_CODE -> home.resolve(".claude.json");
            case ANTIGRAVITY -> home.resolve(".gemini/antigravity/mcp_config.json");
        };
    }


    public static boolean isInstalled(Harness harness, int port, String token)
    {
        Path path = getConfigPath(harness);

        if (!Files.exists(path))
        {
            return false;
        }

        try
        {
            JsonElement parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));

            if (parsed == null || !parsed.isJsonObject())
            {
                return false;
            }

            JsonObject root = parsed.getAsJsonObject();
            String containerKey = harness == Harness.OPENCODE ? "mcp" : "mcpServers";

            if (!root.has(containerKey) || !root.get(containerKey).isJsonObject())
            {
                return false;
            }

            JsonObject container = root.getAsJsonObject(containerKey);

            if (!container.has("bbs") || !container.get("bbs").isJsonObject())
            {
                return false;
            }

            JsonObject expected = buildEntry(harness, port, token);

            return expected.equals(container.getAsJsonObject("bbs"))
                && Files.exists(getSkillPath(harness).resolve("SKILL.md"));
        }
        catch (Exception e)
        {
            return false;
        }
    }


    public static InstallResult install(Harness harness, int port, String token)
    {
        return installToPath(harness, getConfigPath(harness), getSkillPath(harness), port, token);
    }


    public static InstallResult installToPath(Harness harness, Path targetPath, int port, String token)
    {
        return installToPath(harness, targetPath, null, port, token);
    }


    public static InstallResult installToPath(Harness harness, Path targetPath, Path skillDir, int port, String token)
    {
        try
        {
            JsonObject root = new JsonObject();
            Path backupPath = null;

            if (Files.exists(targetPath))
            {
                String raw = Files.readString(targetPath, StandardCharsets.UTF_8);

                if (!raw.isBlank())
                {
                    JsonElement parsed = JsonParser.parseString(raw);

                    if (parsed == null || !parsed.isJsonObject())
                    {
                        return new InstallResult(false, "Existing config is not a JSON object: " + targetPath, null);
                    }

                    root = parsed.getAsJsonObject();
                }

                String ts = LocalDateTime.now().format(TS_FMT);
                backupPath = targetPath.resolveSibling(targetPath.getFileName() + ".bak-bbs-mcp-" + ts);
                Files.copy(targetPath, backupPath, StandardCopyOption.REPLACE_EXISTING);
            }
            else if (targetPath.getParent() != null)
            {
                Files.createDirectories(targetPath.getParent());
            }

            String containerKey = harness == Harness.OPENCODE ? "mcp" : "mcpServers";
            JsonObject container;

            if (root.has(containerKey))
            {
                if (!root.get(containerKey).isJsonObject())
                {
                    return new InstallResult(false, "Expected JSON object for key '" + containerKey + "'", backupPath);
                }

                container = root.getAsJsonObject(containerKey);
            }
            else
            {
                container = new JsonObject();
                root.add(containerKey, container);
            }

            container.add("bbs", buildEntry(harness, port, token));
            Files.writeString(targetPath, GSON.toJson(root) + "\n", StandardCharsets.UTF_8);

            if (skillDir != null)
            {
                exportSkillTo(skillDir);

                return new InstallResult(true, "Installed MCP + bbs-mcp skill to " + targetPath + " & " + skillDir, backupPath);
            }

            return new InstallResult(true, "Installed to " + targetPath, backupPath);
        }
        catch (Exception e)
        {
            return new InstallResult(false, "Failed: " + e.getMessage(), null);
        }
    }


    public static String buildGenericConfigJson(int port, String token)
    {
        JsonObject root = new JsonObject();
        JsonObject servers = new JsonObject();
        servers.add("bbs", buildEntry(Harness.CLAUDE_CODE, port, token));
        root.add("mcpServers", servers);

        return GSON.toJson(root);
    }


    public static String buildPromptTemplate(int port, String token)
    {
        String url = "http://127.0.0.1:" + port + "/mcp";
        String sseUrl = "http://127.0.0.1:" + port + "/sse";
        StringBuilder sb = new StringBuilder();
        sb.append("Connect to the BBS (Minecraft 1.21.1) MCP server:\n");
        sb.append("- Streamable HTTP URL: ").append(url).append("\n");
        sb.append("- Legacy SSE URL: ").append(sseUrl).append("\n");

        if (token != null && !token.isEmpty())
        {
            sb.append("- Header: Authorization: Bearer ").append(token).append("\n");
        }

        sb.append("\nExample mcpServers JSON:\n");
        sb.append(buildGenericConfigJson(port, token)).append("\n");

        return sb.toString();
    }


    public static String buildSkillCopyPrompt(Path skillDir)
    {
        return "Install the BBS Orbit MCP skill (`bbs-mcp`) from `" + skillDir + "`:\n"
            + "1. Copy the entire folder `" + skillDir + "` (including `SKILL.md` and `references/`) into your agent's skills directory "
            + "(for example `~/.omp/agent/skills/bbs-mcp`, `~/.config/opencode/skills/bbs-mcp`, `~/.claude/skills/bbs-mcp`, or `~/.gemini/config/skills/bbs-mcp`).\n"
            + "2. Read `SKILL.md` and the relevant `references/*.md` files before calling any BBS MCP tools.\n"
            + "3. Wrap multi-step edits in `bbs_session(action=\"task_begin\")` / `task_end` and batch edits with `bbs_batch`.\n";
    }


    private static JsonObject buildEntry(Harness harness, int port, String token)
    {
        String url = "http://127.0.0.1:" + port + "/mcp";
        JsonObject entry = new JsonObject();

        if (harness == Harness.OPENCODE)
        {
            entry.addProperty("type", "remote");
            entry.addProperty("enabled", true);
            entry.addProperty("url", url);
        }
        else if (harness == Harness.ANTIGRAVITY)
        {
            entry.addProperty("serverUrl", url);
        }
        else
        {
            entry.addProperty("type", "http");
            entry.addProperty("url", url);
        }

        if (token != null && !token.isEmpty())
        {
            JsonObject headers = new JsonObject();
            headers.addProperty("Authorization", "Bearer " + token);
            entry.add("headers", headers);
        }

        return entry;
    }


    public enum Harness
    {
        OMP,
        OPENCODE,
        CLAUDE_CODE,
        ANTIGRAVITY
    }


    public record InstallResult(boolean success, String message, Path backupPath)
    {}
}
