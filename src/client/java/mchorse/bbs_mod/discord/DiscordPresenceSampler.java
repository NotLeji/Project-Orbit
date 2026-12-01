package mchorse.bbs_mod.discord;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureManagerPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.ui.model_editor.UIModelEditorPanel;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.ui.particles.UIParticleSchemePanel;
import mchorse.bbs_mod.ui.utility.audio.UIAudioEditorPanel;
import mchorse.bbs_mod.utils.VideoRecorder;
import net.minecraft.client.MinecraftClient;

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

    private final long sessionStartEpochSeconds;

    private String lastProjectKey = "";
    private long projectStartEpochSeconds;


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
                state = "In World";
                smallKey = "tab_film";
                smallText = "Playing";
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

        String projectKey = kind.name() + ":" + (projectName == null ? "" : projectName);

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


    public DiscordPresenceSampler(long sessionStartEpochSeconds)
    {
        this.sessionStartEpochSeconds = sessionStartEpochSeconds;
        this.projectStartEpochSeconds = sessionStartEpochSeconds;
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

        ActivityKind kind = ActivityKind.MAIN_MENU;
        String projectName = null;
        String subTab = null;
        int renderFrame = 0;

        VideoRecorder videoRecorder = BBSModClient.getVideoRecorder();
        UIBaseMenu currentMenu = UIScreen.getCurrentMenu();
        UIDashboard dashboard = currentMenu instanceof UIDashboard ? (UIDashboard) currentMenu : null;

        if (videoRecorder != null && videoRecorder.isRecording())
        {
            kind = ActivityKind.RENDERING;
            projectName = this.readActiveFilmId(dashboard);
            /* Quantize frame count to multiples of 30 so we avoid spamming Discord every second */
            renderFrame = (videoRecorder.getCounter() / 30) * 30;
        }
        else if (dashboard != null && dashboard.getPanels() != null && dashboard.getPanels().panel != null)
        {
            UIDashboardPanel panel = dashboard.getPanels().panel;

            if (panel instanceof UIFilmPanel filmPanel)
            {
                projectName = this.readDataId(filmPanel);

                if (filmPanel.recorder != null && filmPanel.recorder.isRecording())
                {
                    kind = ActivityKind.RECORDING_REPLAY;
                }
                else
                {
                    kind = ActivityKind.FILM_PANEL;
                    subTab = this.describeFilmSubEditor(filmPanel);
                }
            }
            else if (panel instanceof UIModelEditorPanel modelPanel)
            {
                kind = ActivityKind.MODEL_EDITOR;
                projectName = this.readDataId(modelPanel);
            }
            else if (panel instanceof UIParticleSchemePanel particlePanel)
            {
                kind = ActivityKind.PARTICLE_EDITOR;
                projectName = this.readDataId(particlePanel);
            }
            else if (panel instanceof UIModelBlockPanel)
            {
                kind = ActivityKind.MODEL_BLOCKS;
            }
            else if (panel instanceof UIMorphingPanel)
            {
                kind = ActivityKind.MORPHING;
            }
            else if (panel instanceof UITextureManagerPanel)
            {
                kind = ActivityKind.TEXTURE_MANAGER;
            }
            else if (panel instanceof UIAudioEditorPanel)
            {
                kind = ActivityKind.AUDIO_EDITOR;
            }
            else
            {
                kind = ActivityKind.ADDON_PANEL;
                subTab = panel.getClass().getSimpleName();
            }
        }
        else if (client != null && client.world != null)
        {
            String playingFilm = this.readWorldPlayingFilmId();

            if (playingFilm != null)
            {
                kind = ActivityKind.IN_WORLD_PLAYING;
                projectName = playingFilm;
            }
            else
            {
                kind = ActivityKind.IN_WORLD;
                subTab = client.isInSingleplayer() ? "Singleplayer" : "Multiplayer";
            }
        }

        long timestamp = this.resolveStartTimestamp(timerMode, kind, projectName, nowEpochSeconds);

        return buildState(kind, projectName, subTab, renderFrame, showProject, showTab, showButtons, timestamp);
    }


    private long resolveStartTimestamp(int timerMode, ActivityKind kind, String projectName, long nowEpochSeconds)
    {
        if (timerMode == TIMER_OFF)
        {
            return 0L;
        }

        if (timerMode == TIMER_PROJECT)
        {
            String key = kind.name() + ":" + (projectName == null ? "" : projectName);

            if (!key.equals(this.lastProjectKey))
            {
                this.lastProjectKey = key;
                this.projectStartEpochSeconds = nowEpochSeconds;
            }

            return this.projectStartEpochSeconds;
        }

        return this.sessionStartEpochSeconds;
    }


    private String describeFilmSubEditor(UIFilmPanel filmPanel)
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
        if (dashboard != null && dashboard.getPanels() != null && dashboard.getPanels().panel instanceof UIFilmPanel filmPanel)
        {
            return this.readDataId(filmPanel);
        }

        return this.readWorldPlayingFilmId();
    }


    private String readWorldPlayingFilmId()
    {
        if (BBSModClient.getFilms() == null)
        {
            return null;
        }

        List<BaseFilmController> controllers = BBSModClient.getFilms().getControllers();

        if (controllers == null)
        {
            return null;
        }

        for (BaseFilmController controller : controllers)
        {
            Film film = controller != null ? controller.film : null;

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


    /**
     * High-level BBS Orbit client activity categories.
     */
    public enum ActivityKind
    {
        MAIN_MENU,
        IN_WORLD,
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
