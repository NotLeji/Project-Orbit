package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.data.migration.ProjectStableIds;
import mchorse.bbs_mod.data.migration.ProjectCharacterRenameMigration;
import mchorse.bbs_mod.data.migration.SaveVersion;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.markers.ProjectMarkers;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.Characters;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueLinkList;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.settings.values.numeric.ValueLong;
import mchorse.bbs_mod.utils.categories.Categories;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.factory.MapFactory;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class Project extends ValueGroup
{
    public final Clips camera;
    public final Characters replays;
    /**
     * The replay list's folders: their order, whether they are open, and the empty ones that
     * would otherwise not exist at all. What folder a replay is in is on the replay
     * ({@link Character#category}), so this list is free to know nothing about most of them.
     */
    public final Categories replayCategories = new Categories("character_categories");

    /** Author's notes pinned to ticks, drawn on every timeline's ruler. */
    public final ProjectMarkers markers = new ProjectMarkers("markers");

    public final ValueFloat hp = new ValueFloat("hp", 20F);
    public final ValueFloat hunger = new ValueFloat("hunger", 20F);
    public final ValueInt xpLevel = new ValueInt("xp_level", 0);
    public final ValueFloat xpProgress = new ValueFloat("xp_progress", 0F);

    /**
     * Radius (in blocks) around the player within which nearby mobs are captured
     * into separate replays when recording a player replay (Right Alt). {@code 0} disables it.
     */
    public final ValueFloat mobRecordingRadius = new ValueFloat("mob_recording_radius", 0F);

    public final ValueString description = new ValueString("description", "");
    /** UTC instant as ISO-8601 ({@link Instant#toString()}), set when the film is first created. */
    public final ValueString createdAt = new ValueString("created_at", "");
    /** Time spent editing with recent input (excludes AFK idle in the film editor). */
    public final ValueLong timeSpentActive = new ValueLong("time_spent_active", 0L);

    /** Per-project dual camera preview state (client editor only, not synced to server). */
    public final ValueBoolean dualPreview = new ValueBoolean("dual_preview", false);
    public final ValueBoolean dualPreviewVertical = new ValueBoolean("dual_preview_vertical", false);
    public final ValueFloat dualPreviewSplit = new ValueFloat("dual_preview_split", 0.6F, 0.15F, 0.85F);
    public final ValueInt dualPreviewSecondaryMode = new ValueInt("dual_preview_secondary_mode", -1);

    /** External media links scoped strictly to this project (NLE-style, no copy into assets). */
    public final ValueLinkList media = new ValueLinkList("media");

    public Project()
    {
        this(BBSMod.getFactoryCameraClips(), BBSMod.getFactoryActionClips());
    }


    public Project(MapFactory<Clip, ClipFactoryData> cameraFactory, MapFactory<Clip, ClipFactoryData> actionFactory)
    {
        super("");

        this.camera = new Clips("camera", cameraFactory);
        this.replays = new Characters("characters", actionFactory);

        /* The server drives the actors from the replays — their keyframes, properties, action
         * clips and flags — so any edit in that subtree has to reach its copy of the film. One
         * declaration on the subtree replaces the hand-written list of path endings that used to
         * decide this (and kept falling behind as channels were added). The camera stays
         * client-side: the server never plays it, and saving ships the whole film anyway. */
        this.replays.synced();

        this.add(this.camera);
        this.add(this.replays);
        this.add(this.replayCategories);
        this.add(this.markers);

        this.add(this.hp);
        this.add(this.hunger);
        this.add(this.xpLevel);
        this.add(this.xpProgress);
        this.add(this.mobRecordingRadius);

        this.add(this.description);
        this.add(this.createdAt);
        this.add(this.timeSpentActive);

        this.add(this.dualPreview);
        this.add(this.dualPreviewVertical);
        this.add(this.dualPreviewSplit);
        this.add(this.dualPreviewSecondaryMode);
        this.add(this.media);
    }

    /**
     * Registers an external {@code file:} media link on this project only (deduplicated).
     */
    public void addMediaLink(Link link)
    {
        if (link == null || !Link.FILE.equals(link.source))
        {
            return;
        }

        List<Link> current = this.media.get();

        if (!current.contains(link))
        {
            current.add(link);
            this.media.postNotify();
        }
    }

    /**
     * Returns a snapshot copy of external media links owned by this project.
     */
    public List<Link> getMediaLinks()
    {
        return new ArrayList<>(this.media.get());
    }

    @Override
    public void fromData(BaseType data)
    {
        /* Imports, clipboard data and network repositories can bypass BaseManager.load().
         * Resolve legacy references before ValueStableList assigns ids and properties are read. */
        if (data.isMap())
        {
            MapType map = data.asMap();
            int version = SaveVersion.read(map);

            if (version < 2)
            {
                new ProjectStableIds().migrate(map);
            }

            if (version < 3)
            {
                new ProjectCharacterRenameMigration().migrate(map);
            }
        }

        super.fromData(data);

        ProjectLegacy.migrateHotbar(this, data);
    }

    public void stampCreationTimeNow()
    {
        this.createdAt.set(Instant.now().toString());
    }

    /**
     * @return Localized date/time for UI, or {@code null} if missing/legacy films without {@link #createdAt}.
     */
    public static String formatCreatedAtForDisplay(String isoUtc)
    {
        if (isoUtc == null || isoUtc.isEmpty())
        {
            return null;
        }

        try
        {
            return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
                .withLocale(Locale.getDefault())
                .format(Instant.parse(isoUtc).atZone(ZoneId.systemDefault()));
        }
        catch (DateTimeException e)
        {
            return isoUtc;
        }
    }

    public Character getFirstPersonReplay()
    {
        for (Character replay : this.replays.getList())
        {
            if (replay.fp.get())
            {
                return replay;
            }
        }

        return null;
    }

    public boolean hasFirstPerson()
    {
        return this.getFirstPersonReplay() != null;
    }

    /**
     * How long this film actually runs: the camera's length, or the last keyframe of any enabled
     * replay when a take outlives the shot.
     *
     * <p>Playback used to end at the camera's duration alone, and ending a playback discards its
     * actors &mdash; a scene authored longer than its camera lost its bodies mid-take. The camera
     * still decides what is <em>shown</em>; this decides how long the world keeps acting.
     */
    public int calculateDuration()
    {
        int duration = this.camera.calculateDuration();

        for (Character replay : this.replays.getList())
        {
            if (!replay.enabled.get())
            {
                continue;
            }

            for (KeyframeChannel<?> channel : replay.keyframes.getChannels())
            {
                duration = Math.max(duration, (int) channel.getLength() + 1);
            }

            for (KeyframeChannel<?> channel : replay.properties.tracks.values())
            {
                duration = Math.max(duration, (int) channel.getLength() + 1);
            }
        }

        return duration;
    }
}
