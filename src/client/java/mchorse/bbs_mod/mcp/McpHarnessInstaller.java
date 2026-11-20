package mchorse.bbs_mod.mcp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Auto-installs BBS MCP server configuration into supported AI harness config files.
 */
public class McpHarnessInstaller
{
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");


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

            return expected.equals(container.getAsJsonObject("bbs"));
        }
        catch (Exception e)
        {
            return false;
        }
    }


    public static InstallResult install(Harness harness, int port, String token)
    {
        return installToPath(harness, getConfigPath(harness), port, token);
    }


    public static InstallResult installToPath(Harness harness, Path targetPath, int port, String token)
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
