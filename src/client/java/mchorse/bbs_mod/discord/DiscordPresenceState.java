package mchorse.bbs_mod.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.Objects;

/**
 * Immutable snapshot of a Discord Rich Presence activity state.
 */
public class DiscordPresenceState
{
    public static final int MAX_TEXT_LENGTH = 128;
    public static final String LARGE_IMAGE_KEY = "bbs_orbit_logo";
    public static final String REPO_URL = "https://github.com/NotLeji/Project-Orbit";

    public final String details;
    public final String state;
    public final String largeImageKey;
    public final String largeImageText;
    public final String smallImageKey;
    public final String smallImageText;
    public final long startTimestampSeconds;
    public final String projectKey;
    public final boolean showButtons;


    /**
     * Clamp a Discord presence string to the valid 2..128 character range,
     * returning null when blank or shorter than 2 characters.
     */
    public static String clampText(String text)
    {
        if (text == null)
        {
            return null;
        }

        String trimmed = text.trim();

        if (trimmed.length() < 2)
        {
            return null;
        }

        if (trimmed.length() > MAX_TEXT_LENGTH)
        {
            return trimmed.substring(0, MAX_TEXT_LENGTH - 3) + "...";
        }

        return trimmed;
    }


    public DiscordPresenceState(
        String details,
        String state,
        String largeImageKey,
        String largeImageText,
        String smallImageKey,
        String smallImageText,
        long startTimestampSeconds,
        String projectKey,
        boolean showButtons
    )
    {
        this.details = clampText(details);
        this.state = clampText(state);
        this.largeImageKey = largeImageKey;
        this.largeImageText = clampText(largeImageText);
        this.smallImageKey = smallImageKey;
        this.smallImageText = clampText(smallImageText);
        this.startTimestampSeconds = startTimestampSeconds;
        this.projectKey = projectKey == null ? "" : projectKey;
        this.showButtons = showButtons;
    }


    /**
     * Build a Discord IPC SET_ACTIVITY command payload for this presence state.
     */
    public JsonObject toSetActivityPayload(long pid, String nonce)
    {
        JsonObject root = new JsonObject();
        JsonObject args = new JsonObject();
        JsonObject activity = new JsonObject();

        root.addProperty("cmd", "SET_ACTIVITY");

        args.addProperty("pid", pid);

        if (this.details != null)
        {
            activity.addProperty("details", this.details);
        }

        if (this.state != null)
        {
            activity.addProperty("state", this.state);
        }

        if (this.startTimestampSeconds > 0L)
        {
            JsonObject timestamps = new JsonObject();

            timestamps.addProperty("start", this.startTimestampSeconds);
            activity.add("timestamps", timestamps);
        }

        JsonObject assets = this.buildAssetsJson();

        if (assets.size() > 0)
        {
            activity.add("assets", assets);
        }

        if (this.showButtons)
        {
            JsonArray buttons = new JsonArray();
            JsonObject repoButton = new JsonObject();

            repoButton.addProperty("label", "BBS Orbit");
            repoButton.addProperty("url", REPO_URL);
            buttons.add(repoButton);
            activity.add("buttons", buttons);
        }

        args.add("activity", activity);
        root.add("args", args);
        root.addProperty("nonce", nonce);

        return root;
    }


    private JsonObject buildAssetsJson()
    {
        JsonObject assets = new JsonObject();

        if (this.largeImageKey != null && !this.largeImageKey.isEmpty())
        {
            assets.addProperty("large_image", this.largeImageKey);

            if (this.largeImageText != null)
            {
                assets.addProperty("large_text", this.largeImageText);
            }
        }

        if (this.smallImageKey != null && !this.smallImageKey.isEmpty())
        {
            assets.addProperty("small_image", this.smallImageKey);

            if (this.smallImageText != null)
            {
                assets.addProperty("small_text", this.smallImageText);
            }
        }

        return assets;
    }


    /**
     * Compare visual fields ignoring project key.
     */
    public boolean sameDisplayAs(DiscordPresenceState other)
    {
        if (other == null)
        {
            return false;
        }

        return Objects.equals(this.details, other.details)
            && Objects.equals(this.state, other.state)
            && Objects.equals(this.largeImageKey, other.largeImageKey)
            && Objects.equals(this.largeImageText, other.largeImageText)
            && Objects.equals(this.smallImageKey, other.smallImageKey)
            && Objects.equals(this.smallImageText, other.smallImageText)
            && this.startTimestampSeconds == other.startTimestampSeconds
            && this.showButtons == other.showButtons;
    }


    @Override
    public boolean equals(Object obj)
    {
        if (this == obj)
        {
            return true;
        }

        if (!(obj instanceof DiscordPresenceState other))
        {
            return false;
        }

        return this.sameDisplayAs(other) && Objects.equals(this.projectKey, other.projectKey);
    }


    @Override
    public int hashCode()
    {
        return Objects.hash(
            this.details,
            this.state,
            this.largeImageKey,
            this.largeImageText,
            this.smallImageKey,
            this.smallImageText,
            this.startTimestampSeconds,
            this.projectKey,
            this.showButtons
        );
    }
}
