package mchorse.bbs_mod.discord;

import mchorse.bbs_mod.BBSSettings;
import net.minecraft.client.MinecraftClient;

/**
 * Coordinates Discord Rich Presence lifecycle, settings callbacks, and client tick sampling.
 */
public class DiscordRpcManager
{
    public static final String APPLICATION_ID = "1577132101952606379";

    private static final int SAMPLE_INTERVAL_TICKS = 20;

    private static final DiscordRpcManager INSTANCE = new DiscordRpcManager();

    private final DiscordRpcClient client;
    private final DiscordPresenceSampler sampler;

    private boolean initialized;
    private int tickCounter;


    public static DiscordRpcManager getInstance()
    {
        return INSTANCE;
    }


    private DiscordRpcManager()
    {
        long startEpoch = System.currentTimeMillis() / 1000L;

        this.client = new DiscordRpcClient(APPLICATION_ID);
        this.sampler = new DiscordPresenceSampler(startEpoch);
    }


    /**
     * Wire settings listeners and start RPC if enabled.
     */
    public void init()
    {
        if (this.initialized)
        {
            return;
        }

        this.initialized = true;

        if (BBSSettings.discordRpcEnabled != null)
        {
            BBSSettings.discordRpcEnabled.postCallback((v, f) -> this.syncWithSettings());
        }

        if (BBSSettings.discordRpcShowProjectName != null)
        {
            BBSSettings.discordRpcShowProjectName.postCallback((v, f) -> this.forceRefresh());
        }

        if (BBSSettings.discordRpcShowTab != null)
        {
            BBSSettings.discordRpcShowTab.postCallback((v, f) -> this.forceRefresh());
        }

        if (BBSSettings.discordRpcTimerMode != null)
        {
            BBSSettings.discordRpcTimerMode.postCallback((v, f) -> this.forceRefresh());
        }

        if (BBSSettings.discordRpcIdleMinutes != null)
        {
            BBSSettings.discordRpcIdleMinutes.postCallback((v, f) -> this.forceRefresh());
        }

        if (BBSSettings.discordRpcShowButtons != null)
        {
            BBSSettings.discordRpcShowButtons.postCallback((v, f) -> this.forceRefresh());
        }

        this.syncWithSettings();
    }


    /**
     * Start or stop the RPC worker according to {@link BBSSettings#discordRpcEnabled}.
     */
    public void syncWithSettings()
    {
        boolean enabled = BBSSettings.discordRpcEnabled != null && BBSSettings.discordRpcEnabled.get();

        if (enabled)
        {
            this.sampler.markActive(System.currentTimeMillis() / 1000L);
            this.client.start();
            this.forceRefresh();
        }
        else
        {
            this.client.stop();
        }
    }


    /**
     * Periodically sample client state on the Minecraft client tick.
     */
    public void tick(MinecraftClient mc)
    {
        if (!this.initialized || !this.client.isRunning())
        {
            return;
        }

        this.sampler.observeInput(mc, System.currentTimeMillis() / 1000L);
        this.tickCounter++;

        if (this.tickCounter < SAMPLE_INTERVAL_TICKS)
        {
            return;
        }

        this.tickCounter = 0;
        this.pushSample(mc);
    }


    /**
     * Stop the Discord RPC worker and close the IPC connection.
     */
    public void shutdown()
    {
        this.client.stop();
        this.initialized = false;
    }


    private void forceRefresh()
    {
        if (!this.client.isRunning())
        {
            return;
        }

        this.tickCounter = 0;
        this.pushSample(MinecraftClient.getInstance());
    }


    private void pushSample(MinecraftClient mc)
    {
        long nowEpoch = System.currentTimeMillis() / 1000L;
        DiscordPresenceState state = this.sampler.sample(mc, nowEpoch);

        this.client.updatePresence(state);
    }
}
