package mchorse.bbs_mod.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;

/**
 * Headless checks for Discord IPC framing, payload building, clamping, and privacy toggles.
 */
public class DiscordRpcTest
{
    public static void main(String[] args)
    {
        testFrameEncodingAndHeaderDecode();
        testTextClamping();
        testActivityPayloadJson();
        testPrivacyAndTabRedaction();
        testRenderAndRecordingStates();

        System.out.println("DiscordRpcTest passed.");
    }


    private static void testFrameEncodingAndHeaderDecode()
    {
        String json = "{\"v\":1,\"client_id\":\"1577132101952606379\"}";
        byte[] frame = DiscordIpcTransport.encodeFrame(DiscordIpcTransport.OP_HANDSHAKE, json);
        int[] header = DiscordIpcTransport.decodeHeader(frame);
        byte[] payloadBytes = json.getBytes(StandardCharsets.UTF_8);

        assertEquals(DiscordIpcTransport.OP_HANDSHAKE, header[0], "opcode");
        assertEquals(payloadBytes.length, header[1], "payload length");
        assertEquals(8 + payloadBytes.length, frame.length, "total frame length");

        String decoded = new String(frame, 8, header[1], StandardCharsets.UTF_8);

        assertEquals(json, decoded, "decoded json body");
    }


    private static void testTextClamping()
    {
        assertEquals(null, DiscordPresenceState.clampText(null), "null text");
        assertEquals(null, DiscordPresenceState.clampText(" "), "blank text");
        assertEquals(null, DiscordPresenceState.clampText("a"), "1-char text");
        assertEquals("ab", DiscordPresenceState.clampText(" ab "), "2-char trimmed text");

        StringBuilder longText = new StringBuilder();

        for (int i = 0; i < 150; i++)
        {
            longText.append('x');
        }

        String clamped = DiscordPresenceState.clampText(longText.toString());

        assertEquals(DiscordPresenceState.MAX_TEXT_LENGTH, clamped.length(), "clamped length");
        assertTrue(clamped.endsWith("..."), "clamped ellipsis");
    }


    private static void testActivityPayloadJson()
    {
        DiscordPresenceState state = DiscordPresenceSampler.buildState(
            DiscordPresenceSampler.ActivityKind.FILM_PANEL,
            "intro_scene",
            "Camera Editor",
            0,
            true,
            true,
            true,
            1700000000L
        );

        JsonObject payload = state.toSetActivityPayload(12345L, "nonce-1");

        assertEquals("SET_ACTIVITY", payload.get("cmd").getAsString(), "cmd");
        assertEquals("nonce-1", payload.get("nonce").getAsString(), "nonce");

        JsonObject args = payload.getAsJsonObject("args");
        JsonObject activity = args.getAsJsonObject("activity");
        JsonObject assets = activity.getAsJsonObject("assets");
        JsonObject timestamps = activity.getAsJsonObject("timestamps");
        JsonArray buttons = activity.getAsJsonArray("buttons");

        assertEquals(12345L, args.get("pid").getAsLong(), "pid");
        assertEquals("Film: intro_scene", activity.get("details").getAsString(), "details");
        assertEquals("Camera Editor", activity.get("state").getAsString(), "state");
        assertEquals(DiscordPresenceState.LARGE_IMAGE_KEY, assets.get("large_image").getAsString(), "large_image");
        assertEquals("tab_film", assets.get("small_image").getAsString(), "small_image");
        assertEquals(1700000000L, timestamps.get("start").getAsLong(), "start timestamp");
        assertEquals(1, buttons.size(), "button count");
    }


    private static void testPrivacyAndTabRedaction()
    {
        DiscordPresenceState hidden = DiscordPresenceSampler.buildState(
            DiscordPresenceSampler.ActivityKind.FILM_PANEL,
            "secret_client_film",
            "POV Editor",
            0,
            false,
            false,
            false,
            0L
        );

        JsonObject payload = hidden.toSetActivityPayload(1L, "n");
        JsonObject activity = payload.getAsJsonObject("args").getAsJsonObject("activity");

        assertEquals("Film Editor", activity.get("details").getAsString(), "redacted project name");
        assertEquals("Editing Film", activity.get("state").getAsString(), "redacted tab");
        assertTrue(!activity.has("timestamps"), "timer off omits timestamps");
        assertTrue(!activity.has("buttons"), "buttons off omits buttons");
    }


    private static void testRenderAndRecordingStates()
    {
        DiscordPresenceState rendering = DiscordPresenceSampler.buildState(
            DiscordPresenceSampler.ActivityKind.RENDERING,
            "ep01",
            null,
            240,
            true,
            true,
            true,
            1000L
        );

        assertEquals("Rendering: ep01", rendering.details, "rendering details");
        assertEquals("Frame 240", rendering.state, "rendering state");
        assertEquals("status_rendering", rendering.smallImageKey, "rendering icon");

        DiscordPresenceState recording = DiscordPresenceSampler.buildState(
            DiscordPresenceSampler.ActivityKind.RECORDING_REPLAY,
            "ep01",
            null,
            0,
            true,
            true,
            true,
            1000L
        );

        assertEquals("Recording: ep01", recording.details, "recording details");
        assertEquals("status_recording", recording.smallImageKey, "recording icon");

        DiscordPresenceState inWorldFilm = DiscordPresenceSampler.buildState(
            DiscordPresenceSampler.ActivityKind.IN_WORLD_FILM,
            "ep01",
            null,
            0,
            true,
            true,
            true,
            1000L
        );

        assertEquals("Film: ep01", inWorldFilm.details, "in-world film details");
        assertEquals("Preparing Film", inWorldFilm.state, "in-world film state");
        assertEquals(
            DiscordPresenceSampler.computeProjectKey(DiscordPresenceSampler.ActivityKind.FILM_PANEL, "ep01"),
            inWorldFilm.projectKey,
            "shared film project key across editor and in-world prep"
        );

        assertTrue(!DiscordPresenceSampler.isIdle(1000L, 1299L, 5), "not idle before 5 min");
        assertTrue(DiscordPresenceSampler.isIdle(1000L, 1300L, 5), "idle at 5 min");
        assertTrue(!DiscordPresenceSampler.isIdle(1000L, 99999L, 0), "idle disabled when 0");

        DiscordPresenceState idleWithFilm = DiscordPresenceSampler.buildState(
            DiscordPresenceSampler.ActivityKind.IDLE,
            "ep01",
            null,
            0,
            true,
            true,
            true,
            1000L
        );

        assertEquals("Film: ep01", idleWithFilm.details, "idle film details");
        assertEquals("Idle", idleWithFilm.state, "idle film state");
        assertEquals("status_idle", idleWithFilm.smallImageKey, "idle icon");

        DiscordPresenceState idlePlain = DiscordPresenceSampler.buildState(
            DiscordPresenceSampler.ActivityKind.IDLE,
            null,
            null,
            0,
            true,
            true,
            true,
            1000L
        );

        assertEquals("Idle", idlePlain.details, "idle plain details");
        assertEquals("BBS Orbit", idlePlain.state, "idle plain state");

        DiscordPresenceState pausedWithFilm = DiscordPresenceSampler.buildState(
            DiscordPresenceSampler.ActivityKind.PAUSED,
            "ep01",
            null,
            0,
            true,
            true,
            true,
            1000L
        );

        assertEquals("Film: ep01", pausedWithFilm.details, "paused film details");
        assertEquals("Pause Menu", pausedWithFilm.state, "paused film state");
        assertEquals(
            DiscordPresenceSampler.computeProjectKey(DiscordPresenceSampler.ActivityKind.FILM_PANEL, "ep01"),
            pausedWithFilm.projectKey,
            "paused preserves film project key"
        );

        DiscordPresenceState pausedPlain = DiscordPresenceSampler.buildState(
            DiscordPresenceSampler.ActivityKind.PAUSED,
            null,
            null,
            0,
            true,
            true,
            true,
            1000L
        );

        assertEquals("Pause Menu", pausedPlain.details, "paused plain details");
        assertEquals("BBS Orbit", pausedPlain.state, "paused plain state");
    }


    private static void assertEquals(Object expected, Object actual, String label)
    {
        if (expected == null ? actual != null : !expected.equals(actual))
        {
            throw new AssertionError(label + ": expected <" + expected + "> but got <" + actual + ">");
        }
    }


    private static void assertTrue(boolean condition, String label)
    {
        if (!condition)
        {
            throw new AssertionError("Expected true: " + label);
        }
    }
}
