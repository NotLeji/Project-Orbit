package mchorse.bbs_mod.mcp.agent;

import mchorse.bbs_mod.BBSSettings;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Runtime configuration state for the embedded MCP AI agent session.
 */
public class McpAgentConfig
{
    private volatile boolean paused = false;
    private volatile boolean ghostMode = false;
    private volatile boolean avatarVisible = true;
    private volatile boolean hudBadgeEnabled = true;
    private volatile String agentName = "[BBS AI]";


    public static float[] computeLookAngles(double dx, double dy, double dz)
    {
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90D);
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, horiz)));
        float wrappedYaw = yaw % 360F;

        if (wrappedYaw >= 180F)
        {
            wrappedYaw -= 360F;
        }

        if (wrappedYaw < -180F)
        {
            wrappedYaw += 360F;
        }

        float clampedPitch = Math.max(-90F, Math.min(90F, pitch));

        return new float[] {wrappedYaw, clampedPitch};
    }


    public static <T> List<T> filterOut(List<T> items, Predicate<T> excluded)
    {
        if (items == null || items.isEmpty())
        {
            return items;
        }

        boolean found = false;

        for (T item : items)
        {
            if (excluded.test(item))
            {
                found = true;

                break;
            }
        }

        if (!found)
        {
            return items;
        }

        List<T> filtered = new ArrayList<>(items.size());

        for (T item : items)
        {
            if (!excluded.test(item))
            {
                filtered.add(item);
            }
        }

        return filtered;
    }


    public void syncFromSettings()
    {
        if (BBSSettings.mcpAiAvatarVisible != null)
        {
            this.avatarVisible = BBSSettings.mcpAiAvatarVisible.get();
        }

        if (BBSSettings.mcpAiHudBadge != null)
        {
            this.hudBadgeEnabled = BBSSettings.mcpAiHudBadge.get();
        }

        if (BBSSettings.mcpAiName != null)
        {
            String configured = BBSSettings.mcpAiName.get();

            if (configured != null && !configured.trim().isEmpty())
            {
                this.agentName = configured.trim();
            }
        }
    }


    public boolean isPaused()
    {
        return this.paused;
    }


    public void setPaused(boolean paused)
    {
        this.paused = paused;
    }


    public boolean isGhostMode()
    {
        return this.ghostMode;
    }


    public void setGhostMode(boolean ghostMode)
    {
        this.ghostMode = ghostMode;
    }


    public boolean isAvatarVisible()
    {
        return this.avatarVisible;
    }


    public void setAvatarVisible(boolean avatarVisible)
    {
        this.avatarVisible = avatarVisible;
    }


    public boolean isHudBadgeEnabled()
    {
        return this.hudBadgeEnabled;
    }


    public void setHudBadgeEnabled(boolean hudBadgeEnabled)
    {
        this.hudBadgeEnabled = hudBadgeEnabled;
    }


    public String getAgentName()
    {
        return this.agentName;
    }


    public void setAgentName(String agentName)
    {
        if (agentName != null && !agentName.trim().isEmpty())
        {
            this.agentName = agentName.trim();
        }
    }
}
