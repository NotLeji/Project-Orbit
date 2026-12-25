package mchorse.bbs_mod.discord;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureManagerPanel;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.ui.model_editor.UIModelEditorPanel;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.ui.particles.UIParticleSchemePanel;
import mchorse.bbs_mod.ui.utility.audio.UIAudioEditorPanel;
import mchorse.bbs_mod.utils.VideoRecorder;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;

import java.util.List;

/**
 * Samples the active BBS Orbit client state into a {@link DiscordPresenceState}.
 */
public class DiscordPresenceSampler
{
    public static final int TIMER_SESSION = 0;
    public static final int TIMER_PROJECT = 1;
    public static final int TIMER_OFF = 2;

    private static final String LARGE_TEXT = "BBS Orbit";
    private static final int DEFAULT_IDLE_MINUTES = 5;

    private final long sessionStartEpochSeconds;

    private String lastProjectKey = "";
    private long projectStartEpochSeconds;
    private long lastActivityEpochSeconds;

    private boolean hasInputBaseline;
    private double lastMouseX;
    private double lastMouseY;
    private double lastPlayerX;
    private double lastPlayerY;
    private double lastPlayerZ;
    private float lastPlayerYaw;
    private float lastPlayerPitch;
    private Screen lastScreen;


    /**
     * Check whether the user has been inactive for at least {@code idleMinutes}.
     */
    public static boolean isIdle(long lastActivityEpochSeconds, long nowEpochSeconds, int idleMinutes)
    {
        if (idleMinutes <= 0)
        {
            return false;
        }

        return nowEpochSeconds - lastActivityEpochSeconds >= idleMinutes * 60L;
    }


    /**
     * Build a presence state from pure snapshot inputs (used directly and by headless tests).
     */
    public static DiscordPresenceState buildState(
        ActivityKind kind,
        String projectName,
        String subTab,
        int renderFrame,
        boolean showProjectName,
        boolean showTab,
        boolean showButtons,
        long startTimestampSeconds
    )
    {
        String safeProject = showProjectName && projectName != null && !projectName.isEmpty() ? projectName : null;
        String details;
        String state;
        String smallKey = null;
        String smallText = null;

        switch (kind)
        {
            case RENDERING ->
            {
                details = safeProject != null ? "Rendering: " + safeProject : "Rendering Video";
                state = renderFrame > 0 ? "Frame " + renderFrame : "Exporting Video";
                smallKey = "status_rendering";
                smallText = "Rendering";
            }
            case RECORDING_REPLAY ->
            {
                details = safeProject != null ? "Recording: " + safeProject : "Recording Replay";
                state = showTab ? "Film Editor" : "BBS Orbit";
                smallKey = "status_recording";
                smallText = "Recording";
            }
            case FILM_PANEL ->
            {
                details = safeProject != null ? "Film: " + safeProject : "Film Editor";
                state = showTab && subTab != null && !subTab.isEmpty() ? subTab : "Editing Film";
                smallKey = "tab_film";
                smallText = "Film Editor";
            }
            case MODEL_EDITOR ->
            {
                details = safeProject != null ? "Model: " + safeProject : "Model Editor";
                state = showTab ? "Editing Model" : "BBS Orbit";
                smallKey = "tab_model";
                smallText = "Model Editor";
            }
            case PARTICLE_EDITOR ->
            {
                details = safeProject != null ? "Particles: " + safeProject : "Particle Editor";
                state = showTab ? "Editing Particles" : "BBS Orbit";
                smallKey = "tab_particle";
                smallText = "Particle Editor";
            }
            case MODEL_BLOCKS ->
            {
                details = showTab ? "Model Blocks" : "BBS Dashboard";
                state = "Editing World Props";
                smallKey = "tab_block";
                smallText = "Model Blocks";
            }
            case MORPHING ->
            {
                details = showTab ? "Morphing" : "BBS Dashboard";
                state = "Selecting Form";
                smallKey = "tab_morph";
                smallText = "Morphing";
            }
            case TEXTURE_MANAGER ->
            {
                details = showTab ? "Texture Manager" : "BBS Dashboard";
                state = "Editing Textures";
                smallKey = "tab_texture";
                smallText = "Texture Manager";
            }
            case AUDIO_EDITOR ->
            {
                details = showTab ? "Audio Editor" : "BBS Dashboard";
                state = "Editing Audio";
                smallKey = "tab_audio";
                smallText = "Audio Editor";
            }
            case ADDON_PANEL ->
            {
                details = "BBS Dashboard";
                state = showTab && subTab != null && !subTab.isEmpty() ? subTab : "Add-on Panel";
            }
            case IN_WORLD_PLAYING ->
            {
                details = safeProject != null ? "Playing Film: " + safeProject : "Playing Film";
                state = "Playback";
                smallKey = "tab_film";
                smallText = "Playing";
            }
            case IN_WORLD_FILM ->
            {
                details = safeProject != null ? "Film: " + safeProject : "Film Editor";
                state = showTab ? "Preparing Film" : "Editing Film";
                smallKey = "tab_film";
                smallText = "Film";
            }
            case IDLE ->
            {
                details = safeProject != null ? "Film: " + safeProject : "Idle";
                state = safeProject != null ? "Idle" : "BBS Orbit";
                smallKey = "status_idle";
                smallText = "Idle";
            }
            case PAUSED ->
            {
                details = safeProject != null ? "Film: " + safeProject : "Pause Menu";
                state = safeProject != null ? "Pause Menu" : "BBS Orbit";
                smallKey = "status_paused";
                smallText = "Paused";
            }
            case IN_WORLD ->
            {
                details = "In World";
                state = subTab != null && !subTab.isEmpty() ? subTab : "BBS Orbit";
            }
            default ->
            {
                details = "Main Menu";
                state = "BBS Orbit";
            }
        }

        String projectKey = computeProjectKey(kind, projectName);

        return new DiscordPresenceState(
            details,
            state,
            DiscordPresenceState.LARGE_IMAGE_KEY,
            LARGE_TEXT,
            smallKey,
            smallText,
            startTimestampSeconds,
            projectKey,
            showButtons
        );
    }


    /**
     * Compute a stable project key so toggling between timeline editor, in-world prep,
     * replay recording, and rendering on the same film does not reset the Project timer.
     */
    public static String computeProjectKey(ActivityKind kind, String projectName)
    {
        String safeName = projectName == null ? "" : projectName;

        if (!safeName.isEmpty() && (
            kind == ActivityKind.FILM_PANEL
            || kind == ActivityKind.IN_WORLD_FILM
            || kind == ActivityKind.IN_WORLD_PLAYING
            || kind == ActivityKind.RECORDING_REPLAY
            || kind == ActivityKind.RENDERING
            || kind == ActivityKind.IDLE
            || kind == ActivityKind.PAUSED
        ))
        {
            return "FILM:" + safeName;
        }

        return kind.name() + ":" + safeName;
    }


    public DiscordPresenceSampler(long sessionStartEpochSeconds)
    {
        this.sessionStartEpochSeconds = sessionStartEpochSeconds;
        this.projectStartEpochSeconds = sessionStartEpochSeconds;
        this.lastActivityEpochSeconds = sessionStartEpochSeconds;
    }


    /**
     * Track mouse, player movement, and screen changes to keep idle detection accurate.
     */
    public void observeInput(MinecraftClient client, long nowEpochSeconds)
    {
        if (client == null)
        {
            return;
        }

        double mouseX = client.mouse != null ? client.mouse.getX() : 0D;
        double mouseY = client.mouse != null ? client.mouse.getY() : 0D;
        boolean mousePressed = client.mouse != null && (client.mouse.wasLeftButtonClicked() || client.mouse.wasRightButtonClicked());
        ClientPlayerEntity player = client.player;
        double px = player != null ? player.getX() : 0D;
        double py = player != null ? player.getY() : 0D;
        double pz = player != null ? player.getZ() : 0D;
        float yaw = player != null ? player.getYaw() : 0F;
        float pitch = player != null ? player.getPitch() : 0F;
        Screen screen = client.currentScreen;

        if (!this.hasInputBaseline)
        {
            this.hasInputBaseline = true;
            this.lastMouseX = mouseX;
            this.lastMouseY = mouseY;
            this.lastPlayerX = px;
            this.lastPlayerY = py;
            this.lastPlayerZ = pz;
            this.lastPlayerYaw = yaw;
            this.lastPlayerPitch = pitch;
            this.lastScreen = screen;

            return;
        }

        boolean moved = mousePressed
            || mouseX != this.lastMouseX
            || mouseY != this.lastMouseY
            || px != this.lastPlayerX
            || py != this.lastPlayerY
            || pz != this.lastPlayerZ
            || yaw != this.lastPlayerYaw
            || pitch != this.lastPlayerPitch
            || screen != this.lastScreen;

        if (moved)
        {
            this.lastActivityEpochSeconds = nowEpochSeconds;
            this.lastMouseX = mouseX;
            this.lastMouseY = mouseY;
            this.lastPlayerX = px;
            this.lastPlayerY = py;
            this.lastPlayerZ = pz;
            this.lastPlayerYaw = yaw;
            this.lastPlayerPitch = pitch;
            this.lastScreen = screen;
        }
    }


    /**
     * Mark the user as active at the given epoch second (e.g. when RPC is enabled).
     */
    public void markActive(long nowEpochSeconds)
    {
        this.lastActivityEpochSeconds = nowEpochSeconds;
    }


    /**
     * Sample the current Minecraft and BBS client state into a presence snapshot.
     */
    public DiscordPresenceState sample(MinecraftClient client, long nowEpochSeconds)
    {
        boolean showProject = BBSSettings.discordRpcShowProjectName == null || BBSSettings.discordRpcShowProjectName.get();
        boolean showTab = BBSSettings.discordRpcShowTab == null || BBSSettings.discordRpcShowTab.get();
        boolean showButtons = BBSSettings.discordRpcShowButtons == null || BBSSettings.discordRpcShowButtons.get();
        int timerMode = BBSSettings.discordRpcTimerMode == null ? TIMER_SESSION : BBSSettings.discordRpcTimerMode.get();

        VideoRecorder videoRecorder = BBSModClient.getVideoRecorder();
        UIBaseMenu currentMenu = UIScreen.getCurrentMenu();
        UIDashboard openDashboard = currentMenu instanceof UIDashboard ? (UIDashboard) currentMenu : null;
        UIDashboard builtDashboard = openDashboard != null ? openDashboard : BBSModClient.getBuiltDashboard();
        UIProjectPanel cachedFilmPanel = builtDashboard != null ? builtDashboard.getPanel(UIProjectPanel.class) : null;

        SampledActivity sampled = this.sampleActivity(client, videoRecorder, openDashboard, builtDashboard, cachedFilmPanel);
        ActivityKind kind = sampled.kind();
        boolean busyTask = kind == ActivityKind.RENDERING
            || kind == ActivityKind.RECORDING_REPLAY
            || kind == ActivityKind.IN_WORLD_PLAYING
            || (cachedFilmPanel != null && cachedFilmPanel.isRunning());

        if (busyTask)
        {
            this.lastActivityEpochSeconds = nowEpochSeconds;
        }
        else
        {
            int idleMinutes = BBSSettings.discordRpcIdleMinutes == null ? DEFAULT_IDLE_MINUTES : BBSSettings.discordRpcIdleMinutes.get();

            if (isIdle(this.lastActivityEpochSeconds, nowEpochSeconds, idleMinutes))
            {
                kind = ActivityKind.IDLE;
            }
        }

        long timestamp = this.resolveStartTimestamp(timerMode, kind, sampled.projectName(), nowEpochSeconds);

        return buildState(kind, sampled.projectName(), sampled.subTab(), sampled.renderFrame(), showProject, showTab, showButtons, timestamp);
    }


    private SampledActivity sampleActivity(
        MinecraftClient client,
        VideoRecorder videoRecorder,
        UIDashboard openDashboard,
        UIDashboard builtDashboard,
        UIProjectPanel cachedFilmPanel
    )
    {
        if (videoRecorder != null && videoRecorder.isRecording())
        {
            /* Quantize frame count to multiples of 30 so we avoid spamming Discord every second */
            int frame = (videoRecorder.getCounter() / 30) * 30;

            return new SampledActivity(ActivityKind.RENDERING, this.readActiveFilmId(builtDashboard), null, frame);
        }

        if (cachedFilmPanel != null && cachedFilmPanel.recorder != null && cachedFilmPanel.recorder.isRecording())
        {
            return new SampledActivity(ActivityKind.RECORDING_REPLAY, this.readDataId(cachedFilmPanel), null, 0);
        }

        if (openDashboard != null && openDashboard.getPanels() != null && openDashboard.getPanels().panel != null)
        {
            return this.sampleDashboardPanel(openDashboard.getPanels().panel);
        }

        if (client != null && client.world != null)
        {
            return this.sampleWorld(client, cachedFilmPanel);
        }

        return new SampledActivity(ActivityKind.MAIN_MENU, null, null, 0);
    }


    private SampledActivity sampleDashboardPanel(UIDashboardPanel panel)
    {
        if (panel instanceof UIProjectPanel filmPanel)
        {
            return new SampledActivity(ActivityKind.FILM_PANEL, this.readDataId(filmPanel), this.describeFilmSubEditor(filmPanel), 0);
        }

        if (panel instanceof UIModelEditorPanel modelPanel)
        {
            return new SampledActivity(ActivityKind.MODEL_EDITOR, this.readDataId(modelPanel), null, 0);
        }

        if (panel instanceof UIParticleSchemePanel particlePanel)
        {
            return new SampledActivity(ActivityKind.PARTICLE_EDITOR, this.readDataId(particlePanel), null, 0);
        }

        if (panel instanceof UIModelBlockPanel)
        {
            return new SampledActivity(ActivityKind.MODEL_BLOCKS, null, null, 0);
        }

        if (panel instanceof UIMorphingPanel)
        {
            return new SampledActivity(ActivityKind.MORPHING, null, null, 0);
        }

        if (panel instanceof UITextureManagerPanel)
        {
            return new SampledActivity(ActivityKind.TEXTURE_MANAGER, null, null, 0);
        }

        if (panel instanceof UIAudioEditorPanel)
        {
            return new SampledActivity(ActivityKind.AUDIO_EDITOR, null, null, 0);
        }

        return new SampledActivity(ActivityKind.ADDON_PANEL, null, panel.getClass().getSimpleName(), 0);
    }


    private SampledActivity sampleWorld(MinecraftClient client, UIProjectPanel cachedFilmPanel)
    {
        String playingFilm = this.readWorldPlayingFilmId();
        String openFilm = cachedFilmPanel != null ? this.readDataId(cachedFilmPanel) : null;
        boolean pauseMenu = client.currentScreen instanceof GameMenuScreen
            || (client.isPaused() && client.currentScreen != null && !(client.currentScreen instanceof UIScreen));

        if (pauseMenu)
        {
            return new SampledActivity(ActivityKind.PAUSED, openFilm != null ? openFilm : playingFilm, null, 0);
        }

        if (playingFilm != null)
        {
            return new SampledActivity(ActivityKind.IN_WORLD_PLAYING, playingFilm, null, 0);
        }

        if (openFilm != null)
        {
            return new SampledActivity(ActivityKind.IN_WORLD_FILM, openFilm, null, 0);
        }

        return new SampledActivity(ActivityKind.IN_WORLD, null, client.isInSingleplayer() ? "Singleplayer" : "Multiplayer", 0);
    }


    private long resolveStartTimestamp(int timerMode, ActivityKind kind, String projectName, long nowEpochSeconds)
    {
        if (timerMode == TIMER_OFF)
        {
            return 0L;
        }

        if (timerMode == TIMER_PROJECT)
        {
            String key = computeProjectKey(kind, projectName);

            if (!key.equals(this.lastProjectKey))
            {
                this.lastProjectKey = key;
                this.projectStartEpochSeconds = nowEpochSeconds;
            }

            return this.projectStartEpochSeconds;
        }

        return this.sessionStartEpochSeconds;
    }


    private String describeFilmSubEditor(UIProjectPanel filmPanel)
    {
        String base;

        if (filmPanel.isPovEditorSelected())
        {
            base = "POV Editor";
        }
        else if (filmPanel.isPlacementEditorSelected())
        {
            base = "Placement Editor";
        }
        else if (filmPanel.isReplayEditorSelected())
        {
            base = "Replay Editor";
        }
        else
        {
            base = "Camera Editor";
        }

        return filmPanel.isRunning() ? base + " (Playing)" : base;
    }


    private String readActiveFilmId(UIDashboard dashboard)
    {
        if (dashboard != null)
        {
            UIProjectPanel filmPanel = dashboard.getPanel(UIProjectPanel.class);

            if (filmPanel != null)
            {
                String id = this.readDataId(filmPanel);

                if (id != null)
                {
                    return id;
                }
            }
        }

        return this.readWorldPlayingFilmId();
    }


    private String readWorldPlayingFilmId()
    {
        if (BBSModClient.getFilms() == null)
        {
            return null;
        }

        List<BaseProjectController> controllers = BBSModClient.getFilms().getControllers();

        if (controllers == null)
        {
            return null;
        }

        for (BaseProjectController controller : controllers)
        {
            Project film = controller != null ? controller.film : null;

            if (film != null && film.getId() != null && !film.getId().isEmpty())
            {
                return film.getId();
            }
        }

        return null;
    }


    private String readDataId(UIDataDashboardPanel<?> panel)
    {
        ValueGroup data = panel.getData();

        if (data == null)
        {
            return null;
        }

        String id = data.getId();

        return id != null && !id.isEmpty() ? id : null;
    }


    private record SampledActivity(ActivityKind kind, String projectName, String subTab, int renderFrame)
    {}


    /**
     * High-level BBS Orbit client activity categories.
     */
    public enum ActivityKind
    {
        MAIN_MENU,
        IDLE,
        PAUSED,
        IN_WORLD,
        IN_WORLD_FILM,
        IN_WORLD_PLAYING,
        FILM_PANEL,
        RECORDING_REPLAY,
        RENDERING,
        MODEL_EDITOR,
        PARTICLE_EDITOR,
        MODEL_BLOCKS,
        MORPHING,
        TEXTURE_MANAGER,
        AUDIO_EDITOR,
        ADDON_PANEL
    }
}
