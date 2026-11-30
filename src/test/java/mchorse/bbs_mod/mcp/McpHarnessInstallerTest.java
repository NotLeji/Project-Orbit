package mchorse.bbs_mod.mcp;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class McpHarnessInstallerTest
{
    public static void main(String[] args) throws Exception
    {
        Path tmp = Files.createTempDirectory("bbs-mcp-test");

        /* 1. Missing path creates parent dirs and valid JSON */
        Path ompPath = tmp.resolve(".omp/agent/mcp.json");
        McpHarnessInstaller.InstallResult res1 = McpHarnessInstaller.installToPath(
            McpHarnessInstaller.Harness.OMP,
            ompPath,
            3847,
            "tok123"
        );

        if (!res1.success() || !Files.exists(ompPath))
        {
            throw new AssertionError("Expected OMP install success");
        }

        JsonObject ompJson = JsonParser.parseString(Files.readString(ompPath, StandardCharsets.UTF_8)).getAsJsonObject();

        if (!ompJson.getAsJsonObject("mcpServers").has("bbs"))
        {
            throw new AssertionError("Missing bbs entry in OMP config");
        }

        /* 2. Existing JSON preserves unrelated keys AND creates .bak-bbs-mcp-* backup */
        Path ocPath = tmp.resolve(".config/opencode/opencode.json");
        Files.createDirectories(ocPath.getParent());
        Files.writeString(ocPath, "{\"model\":\"gpt-5\",\"mcp\":{\"other\":{\"type\":\"local\"}}}", StandardCharsets.UTF_8);

        McpHarnessInstaller.InstallResult res2 = McpHarnessInstaller.installToPath(
            McpHarnessInstaller.Harness.OPENCODE,
            ocPath,
            3847,
            ""
        );

        if (!res2.success() || res2.backupPath() == null || !Files.exists(res2.backupPath()))
        {
            throw new AssertionError("Expected backup path on existing file");
        }

        JsonObject ocJson = JsonParser.parseString(Files.readString(ocPath, StandardCharsets.UTF_8)).getAsJsonObject();

        if (!"gpt-5".equals(ocJson.get("model").getAsString()) || !ocJson.getAsJsonObject("mcp").has("other") || !ocJson.getAsJsonObject("mcp").has("bbs"))
        {
            throw new AssertionError("Unrelated keys not preserved: " + ocJson);
        }

        /* 2b. Same-second re-install must not fail with FileAlreadyExistsException */
        McpHarnessInstaller.InstallResult res2b = McpHarnessInstaller.installToPath(
            McpHarnessInstaller.Harness.OPENCODE,
            ocPath,
            3847,
            "tok2"
        );

        if (!res2b.success())
        {
            throw new AssertionError("Expected same-second re-install to succeed, got: " + res2b.message());
        }

        /* 3. Corrupt JSON aborts without overwriting */
        Path corruptPath = tmp.resolve(".claude.json");
        Files.writeString(corruptPath, "{not-valid-json", StandardCharsets.UTF_8);

        McpHarnessInstaller.InstallResult res3 = McpHarnessInstaller.installToPath(
            McpHarnessInstaller.Harness.CLAUDE_CODE,
            corruptPath,
            3847,
            "tok"
        );

        if (res3.success() || !"{not-valid-json".equals(Files.readString(corruptPath, StandardCharsets.UTF_8)))
        {
            throw new AssertionError("Expected corrupt JSON to abort without modifying file");
        }

        /* 4. Prompt template contains URL and auth header */
        String prompt = McpHarnessInstaller.buildPromptTemplate(3847, "tok");

        if (!prompt.contains("http://127.0.0.1:3847/mcp") || !prompt.contains("Bearer tok"))
        {
            throw new AssertionError("Prompt template missing endpoint or token");
        }

        /* 5. Skill export writes SKILL.md + 4 references and installToPath injects skill into harness */
        Path skillDir = tmp.resolve("settings/mcp_skill/bbs-mcp");
        McpHarnessInstaller.exportSkillTo(skillDir);

        String skillMd = Files.readString(skillDir.resolve("SKILL.md"), StandardCharsets.UTF_8);

        if (!skillMd.contains("name: bbs-mcp") || !skillMd.contains("bbs_batch") || !skillMd.contains("task_begin"))
        {
            throw new AssertionError("Exported SKILL.md missing expected frontmatter or 23-tool workflow");
        }

        String[] refs = {
            "film-camera-export.md",
            "actors-animation-pov.md",
            "world-lights-physics.md",
            "ai-player-workspace-vision.md"
        };

        for (String ref : refs)
        {
            if (!Files.exists(skillDir.resolve("references").resolve(ref)))
            {
                throw new AssertionError("Missing exported skill reference: " + ref);
            }
        }

        String skillPrompt = McpHarnessInstaller.buildSkillCopyPrompt(skillDir);

        if (!skillPrompt.contains(skillDir.toString()) || !skillPrompt.contains("bbs-mcp"))
        {
            throw new AssertionError("Skill copy prompt missing exported path or skill name: " + skillPrompt);
        }

        Path ocSkillDir = tmp.resolve(".config/opencode/skills/bbs-mcp");
        McpHarnessInstaller.InstallResult resSkill = McpHarnessInstaller.installToPath(
            McpHarnessInstaller.Harness.OPENCODE,
            ocPath,
            ocSkillDir,
            3847,
            "tok3"
        );

        if (!resSkill.success() || !Files.exists(ocSkillDir.resolve("SKILL.md")))
        {
            throw new AssertionError("Expected OpenCode install to also inject SKILL.md");
        }

        System.out.println("McpHarnessInstallerTest PASSED");
    }
}
