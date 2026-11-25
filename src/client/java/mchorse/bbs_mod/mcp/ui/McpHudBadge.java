package mchorse.bbs_mod.mcp.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.mcp.agent.McpAgentConfig;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.agent.McpAgentSession;
import mchorse.bbs_mod.mcp.vision.McpOffscreenVideoExporter;
import mchorse.bbs_mod.mcp.workspace.McpWorkspace;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * Unobtrusive corner HUD pill showing [BBS AI] status, active film, and last tool activity.
 */
public class McpHudBadge
{
    private static final long RECENT_ACTIVITY_MS = 10_000L;


    public static String formatBadgeText(
        String agentName,
        boolean paused,
        boolean exporting,
        float exportProgress,
        boolean spawned,
        String filmId,
        String lastTool
    )
    {
        String state;

        if (paused)
        {
            state = "PAUSED";
        }
        else if (exporting)
        {
            state = "EXPORTING " + Math.round(exportProgress * 100F) + "%";
        }
        else if (spawned || (filmId != null && !filmId.isEmpty()) || (lastTool != null && !lastTool.isEmpty()))
        {
            state = "ACTIVE";
        }
        else
        {
            state = "IDLE";
        }

        StringBuilder sb = new StringBuilder();
        sb.append(agentName == null || agentName.isEmpty() ? "[BBS AI]" : agentName);
        sb.append(' ').append(state);

        if (filmId != null && !filmId.isEmpty())
        {
            sb.append(" | ").append(filmId);
        }

        if (lastTool != null && !lastTool.isEmpty())
        {
            sb.append(" | ").append(lastTool);
        }

        return sb.toString();
    }


    public static void render(DrawContext context)
    {
        if (BBSSettings.mcpEnabled == null || !BBSSettings.mcpEnabled.get())
        {
            return;
        }

        if (BBSSettings.mcpAiHudBadge != null && !BBSSettings.mcpAiHudBadge.get())
        {
            return;
        }

        McpAgentManager manager = McpAgentManager.getInstance();
        McpAgentSession session = manager.getDefaultSession();
        McpAgentConfig config = session.getConfig();
        boolean paused = config.isPaused();
        boolean spawned = manager.getAgentIfPresent() != null;
        McpOffscreenVideoExporter exporter = McpOffscreenVideoExporter.getInstance();
        boolean exporting = exporter.isExporting();
        String filmId = McpWorkspace.getDefault().getActiveFilmId();
        boolean recent = (System.currentTimeMillis() - session.getLastToolTimestampMs()) < RECENT_ACTIVITY_MS;

        if (!paused && !exporting && !spawned && (filmId == null || filmId.isEmpty()) && !recent)
        {
            return;
        }

        String label = formatBadgeText(
            config.getAgentName(),
            paused,
            exporting,
            exporter.getProgress(),
            spawned,
            filmId,
            recent ? session.getLastToolName() : ""
        );

        MinecraftClient mc = MinecraftClient.getInstance();
        TextRenderer tr = mc.textRenderer;

        if (tr == null)
        {
            return;
        }

        int screenW = context.getScaledWindowWidth();
        int textW = tr.getWidth(label);
        int padX = 5;
        int padY = 3;
        int pillW = textW + padX * 2;
        int pillH = tr.fontHeight + padY * 2;
        int x = Math.max(4, screenW - pillW - 6);
        int y = 6;
        int accent = paused ? 0xCCF59E0B : (exporting ? 0xCC38BDF8 : 0xCC22C55E);

        context.fill(x, y, x + pillW, y + pillH, 0x99111418);
        context.fill(x, y, x + 2, y + pillH, accent);
        context.drawTextWithShadow(tr, label, x + padX, y + padY, 0xFFF3F4F6);
    }
}
