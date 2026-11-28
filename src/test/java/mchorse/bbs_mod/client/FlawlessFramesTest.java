package mchorse.bbs_mod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Headless verification for {@link FlawlessFrames} multi-source export tracking and fabric.mod.json wiring.
 */
public class FlawlessFramesTest
{
    public static void main(String[] args) throws Exception
    {
        testSingleAndMultiSourceTransitions();
        testLateRegisteredConsumerAndFaultIsolation();
        testFabricEntrypointDeclared();

        System.out.println("FlawlessFramesTest PASSED");
    }


    private static void testSingleAndMultiSourceTransitions()
    {
        List<Boolean> events = new ArrayList<>();
        FlawlessFrames entrypoint = new FlawlessFrames();

        entrypoint.accept((id) ->
        {
            if (!"bbs".equals(id))
            {
                throw new AssertionError("Expected provider id 'bbs', got: " + id);
            }

            return events::add;
        });

        FlawlessFrames.setActive("video_export_session", true);
        FlawlessFrames.setActive("video_recorder", true);
        FlawlessFrames.setActive("video_recorder", false);

        if (!FlawlessFrames.isActive())
        {
            throw new AssertionError("Expected FlawlessFrames to stay active while video_export_session remains");
        }

        if (events.size() != 1 || !Boolean.TRUE.equals(events.get(0)))
        {
            throw new AssertionError("Expected single true transition while overlapping sources active, got: " + events);
        }

        FlawlessFrames.setActive("video_export_session", false);

        if (FlawlessFrames.isActive())
        {
            throw new AssertionError("Expected FlawlessFrames to be inactive after all sources stopped");
        }

        if (events.size() != 2 || !Boolean.FALSE.equals(events.get(1)))
        {
            throw new AssertionError("Expected [true, false] transitions, got: " + events);
        }
    }


    private static void testLateRegisteredConsumerAndFaultIsolation()
    {
        AtomicBoolean lateInitialState = new AtomicBoolean(false);
        AtomicBoolean healthyNotifiedOff = new AtomicBoolean(false);
        FlawlessFrames entrypoint = new FlawlessFrames();

        FlawlessFrames.setActive("mcp_offscreen", true);

        entrypoint.accept((id) -> (active) ->
        {
            throw new RuntimeException("Simulated third-party failure");
        });
        entrypoint.accept((id) -> (active) ->
        {
            if (active)
            {
                lateInitialState.set(true);
            }
            else
            {
                healthyNotifiedOff.set(true);
            }
        });

        if (!lateInitialState.get())
        {
            throw new AssertionError("Expected consumer registered during active export to receive true immediately");
        }

        FlawlessFrames.setActive("mcp_offscreen", false);

        if (!healthyNotifiedOff.get())
        {
            throw new AssertionError("Expected healthy consumer to receive false despite prior throwing consumer");
        }
    }


    private static void testFabricEntrypointDeclared() throws Exception
    {
        try (InputStream stream = FlawlessFramesTest.class.getResourceAsStream("/fabric.mod.json"))
        {
            if (stream == null)
            {
                throw new AssertionError("Missing /fabric.mod.json on classpath");
            }

            JsonObject root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject entrypoints = root.getAsJsonObject("entrypoints");
            JsonArray flawless = entrypoints.getAsJsonArray("frex_flawless_frames");
            boolean found = false;

            for (JsonElement el : flawless)
            {
                if ("mchorse.bbs_mod.client.FlawlessFrames".equals(el.getAsString()))
                {
                    found = true;
                }
            }

            if (!found)
            {
                throw new AssertionError("fabric.mod.json missing mchorse.bbs_mod.client.FlawlessFrames in frex_flawless_frames");
            }
        }
    }
}
