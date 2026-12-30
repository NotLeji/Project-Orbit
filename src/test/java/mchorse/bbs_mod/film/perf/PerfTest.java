package mchorse.bbs_mod.film.perf;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.resources.packs.URLRepository;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.FilteredLink;
import mchorse.bbs_mod.utils.resources.MultiLink;
import mchorse.bbs_mod.utils.resources.MultiLinkThread;
import mchorse.bbs_mod.utils.resources.Pixels;
import mchorse.bbs_mod.settings.values.core.ValueString;

import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.film.BaseProjectController;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.lod.LodEngine;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.cubic.model.ModelLoader;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.graphics.texture.TextureUploadQueue;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.utils.BBSExecutors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.resources.TextureProcessor;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.perf.UIWorldSkip;
import mchorse.bbs_mod.utils.async.KeyCache;
import org.joml.Vector3d;

import java.util.ArrayList;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.TimeUnit;
import java.io.File;
import java.nio.file.Files;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Headless verification of the performance paths: the replay evaluation budget's distance bands,
 * the LOD ranking score, the opaque-dashboard skip predicate, and the async key cache.
 */
public class PerfTest
{
    private static int failures;


    public static void main(String[] args)
    {
        testNearBand();
        testThrottleBand();
        testSkipBand();
        testProtections();
        testFrustum();
        testDisabledThrottle();
        testFramePath();
        testScore();
        testWorldSkip();
        testKeyCacheFreshness();
        testKeyCacheInvalidation();
        testKeyCacheInvalidationDuringWalk();
        testConcurrentUrlRepository();
        testMultiLinkClearAndStaleToken();
        testResolveWorldPositionSkyDescent();
        testCullingRadiusWithFormTransform();
        testActionClipRelativePosition();
        testDualPreviewMinDistanceSq();
        testDualPreviewLodSlotIsolation();
        testProcessCpuInactiveHelper();
        testLodCulledForCpuDualPreview();
        testVisibleTrackWakeup();
        testTextureUploadQueueBudgetAndStaleDiscard();
        testTextureProcessorPartialFailure();
        testParallelMolangParserIsolation();
        testModelLoaderDedupAndGeneration();

        if (failures > 0)
        {
            throw new AssertionError(failures + " performance checks failed");
        }

        System.out.println("PerfTest: all checks passed!");
    }


    private static PerfDecision.Inputs inputs(double distSq)
    {
        return new PerfDecision.Inputs(distSq, true, false, false, false, false, 4L, 4, 32D * 32D, 96D * 96D);
    }


    private static void testNearBand()
    {
        check(PerfDecision.evaluate(inputs(16D * 16D)) == PerfDecision.Verdict.FULL, "Near actor evaluates in full");
        check(PerfDecision.evaluate(inputs(32D * 32D)) == PerfDecision.Verdict.FULL, "Actor on the throttle boundary still runs in full");
    }


    private static void testThrottleBand()
    {
        PerfDecision.Inputs in = inputs(64D * 64D);

        check(PerfDecision.evaluate(in) == PerfDecision.Verdict.THROTTLE, "Throttled actor evaluates on the phase tick");
        check(PerfDecision.evaluate(in.withReplayTicks(5L)) == PerfDecision.Verdict.SKIP, "Throttled actor is left alone off the phase tick");
        check(PerfDecision.evaluate(in.withThrottleEvery(1)) == PerfDecision.Verdict.THROTTLE, "A throttle interval of one tick always evaluates");
    }


    private static void testSkipBand()
    {
        check(PerfDecision.evaluate(inputs(96D * 96D)) == PerfDecision.Verdict.SKIP, "Actor on the skip boundary is skipped");
        check(PerfDecision.evaluate(inputs(200D * 200D)) == PerfDecision.Verdict.SKIP, "Distant actor is skipped");
    }


    private static void testProtections()
    {
        PerfDecision.Inputs far = inputs(200D * 200D);

        check(PerfDecision.evaluate(far.withShellActor(true)) == PerfDecision.Verdict.FULL, "A shell actor always evaluates");
        check(PerfDecision.evaluate(far.withAnchoredByOther(true)) == PerfDecision.Verdict.FULL, "An anchored target always evaluates");
        check(PerfDecision.evaluate(far.withCameraLocked(true)) == PerfDecision.Verdict.FULL, "A camera locked form always evaluates");
        check(PerfDecision.evaluate(far.withException(true)) == PerfDecision.Verdict.FULL, "A recording exception always evaluates");
    }


    private static void testFrustum()
    {
        check(PerfDecision.evaluate(inputs(1D).withFrustum(false)) == PerfDecision.Verdict.SKIP, "An actor outside the frustum is skipped");
        check(PerfDecision.evaluateFrame(inputs(1D).withFrustum(false)) == PerfDecision.Verdict.SKIP, "The frame path also drops actors outside the frustum");
    }


    private static void testDisabledThrottle()
    {
        check(PerfDecision.evaluate(inputs(64D * 64D).withThrottleEvery(0)) == PerfDecision.Verdict.FULL, "A zero throttle interval disables throttling");
    }


    private static void testFramePath()
    {
        check(PerfDecision.evaluateFrame(inputs(64D * 64D)) == PerfDecision.Verdict.FULL, "The frame path keeps a throttled actor's interpolation");
        check(PerfDecision.evaluateFrame(inputs(120D * 120D)) == PerfDecision.Verdict.SKIP, "The frame path drops a distant actor");
    }


    private static void testScore()
    {
        check(LodEngine.score(16D, 1D, 16D) < LodEngine.score(32D, 1D, 16D), "The focus shell outranks an actor twice as far");
        check(LodEngine.score(16D, -1D, 16D) > LodEngine.score(16D, 1D, 16D), "An actor behind the camera ranks below one in view");
        check(LodEngine.score(120D, 1D, 0D) < LodEngine.score(120D, -1D, 0D), "Without a focus shell the nearest in-view actor wins");
    }


    private static void testWorldSkip()
    {
        check(UIWorldSkip.shouldSkip(true, true, true, 1F), "An opaque full screen panel skips the world");
        check(!UIWorldSkip.shouldSkip(true, true, true, 0.99F), "A translucent tint keeps the world rendered");
        check(!UIWorldSkip.shouldSkip(true, true, false, 1F), "A panel that shows through keeps the world rendered");
        check(!UIWorldSkip.shouldSkip(false, true, true, 1F), "No dashboard screen keeps the world rendered");
        check(!UIWorldSkip.shouldSkip(true, false, true, 1F), "No dashboard menu keeps the world rendered");
    }


    private static void testKeyCacheFreshness()
    {
        AtomicLong clock = new AtomicLong();
        AtomicInteger walks = new AtomicInteger();
        List<String> delivered = new ArrayList<>();
        KeyCache cache = new KeyCache(clock::get, Runnable::run, Runnable::run);

        cache.requestKeys("k", () -> walk(walks, "a"), (keys) -> delivered.addAll(keys));

        check(walks.get() == 1, "First request walks the folder once");
        check(delivered.contains("a"), "First request delivers the walked keys");

        delivered.clear();
        cache.requestKeys("k", () -> walk(walks, "a"), (keys) -> delivered.addAll(keys));

        check(walks.get() == 1, "A request inside the TTL serves the cache without walking");
        check(delivered.contains("a"), "Cached request delivers the cached keys");

        clock.addAndGet(5000L);
        delivered.clear();
        cache.requestKeys("k", () -> walk(walks, "b"), (keys) -> delivered.addAll(keys));

        check(delivered.contains("a"), "An expired entry serves the stale keys immediately");
        check(walks.get() == 2, "An expired entry re-walks on the worker");

        delivered.clear();
        cache.requestKeys("k", () -> walk(walks, "b"), (keys) -> delivered.addAll(keys));

        check(delivered.contains("b"), "The refreshed keys are served after the re-walk");
    }


    private static void testKeyCacheInvalidation()
    {
        AtomicLong clock = new AtomicLong();
        AtomicInteger walks = new AtomicInteger();
        List<String> delivered = new ArrayList<>();
        KeyCache cache = new KeyCache(clock::get, Runnable::run, Runnable::run);

        cache.requestKeys("k", () -> walk(walks, "a"), (keys) -> delivered.addAll(keys));
        cache.invalidate("k");
        delivered.clear();
        cache.requestKeys("k", () -> walk(walks, "b"), (keys) -> delivered.addAll(keys));

        check(walks.get() == 2, "An invalidated entry walks again");
        check(delivered.contains("a"), "The invalidated entry still serves the stale keys first");

        delivered.clear();
        cache.requestKeys("k", () -> walk(walks, "b"), (keys) -> delivered.addAll(keys));

        check(delivered.contains("b"), "The keys after invalidation are the new ones");
    }


    private static void testKeyCacheInvalidationDuringWalk()
    {
        AtomicLong clock = new AtomicLong();
        AtomicInteger walks = new AtomicInteger();
        List<Runnable> queued = new ArrayList<>();
        List<String> delivered = new ArrayList<>();
        KeyCache cache = new KeyCache(clock::get, queued::add, Runnable::run);

        cache.requestKeys("k", () -> walk(walks, "a"), (keys) -> delivered.addAll(keys));

        check(queued.size() == 1, "A cold entry queues one walk");

        /* The mutation lands while the walk is already in flight */
        cache.invalidate("k");
        queued.get(0).run();

        check(walks.get() == 1, "The pre-invalidation result is not published");
        check(queued.size() == 2, "A newer walk is queued after the invalidation");

        queued.get(1).run();

        check(walks.get() == 2, "The queued caller is served by the post-invalidation walk");
        check(!delivered.isEmpty(), "The queued caller receives the walked keys");
        check(queued.size() == 2, "No further walk is queued once the fresh result lands");
    }


    private static Collection<String> walk(AtomicInteger walks, String key)
    {
        walks.incrementAndGet();

        return new ArrayList<>(Collections.singletonList(key));
    }


    private static void check(boolean condition, String description)
    {
        if (!condition)
        {
            failures += 1;
            System.err.println("FAIL: " + description);
        }
        else
        {
            System.out.println("PASS: " + description);
        }
    }


    private static void testConcurrentUrlRepository()
    {
        BBSSettings.videoEncoderPath = new ValueString("encoder_path", "ffmpeg");

        try
        {
            File dir = Files.createTempDirectory("bbs-url-repo-test").toFile();
            URLRepository repo = new URLRepository(dir)
            {
                @Override
                protected boolean convertFile(String inputName, String outputName)
                {
                    try
                    {
                        byte[] read = Files.readAllBytes(new File(dir, inputName).toPath());
                        Thread.sleep(15L);
                        byte[] readAfter = Files.readAllBytes(new File(dir, inputName).toPath());

                        if (!java.util.Arrays.equals(read, readAfter))
                        {
                            return false;
                        }

                        Files.write(new File(dir, outputName).toPath(), read);

                        return true;
                    }
                    catch (Exception e)
                    {
                        return false;
                    }
                }
            };

            int count = 8;
            CountDownLatch startGate = new CountDownLatch(1);
            List<Future<File>> futures = new ArrayList<>();

            try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor())
            {
                for (int i = 0; i < count; i++)
                {
                    final int index = i;
                    final String url = "https://example.com/tex_" + index + ".png";
                    byte[] payload = new byte[] {(byte) index, 1, 2, 3};

                    futures.add(exec.submit(() ->
                    {
                        startGate.await();

                        return repo.convertInputStream(url, new ByteArrayInputStream(payload));
                    }));
                }

                startGate.countDown();

                for (int i = 0; i < count; i++)
                {
                    File result = futures.get(i).get();
                    String url = "https://example.com/tex_" + i + ".png";
                    byte[] expected = new byte[] {(byte) i, 1, 2, 3};

                    check(result != null && result.isFile(), "Concurrent URL conversion produced file for " + i);
                    check(result != null && java.util.Arrays.equals(Files.readAllBytes(result.toPath()), expected), "Concurrent URL conversion kept isolated payload for " + i);
                    check(result != null && result.equals(repo.getFile(url)), "URLRepository cached file for " + i);
                }
            }

            File[] leftovers = dir.listFiles((d, name) -> name.startsWith("buffer"));

            check(leftovers == null || leftovers.length == 0, "No leftover buffer temp files after URL conversions");

            File[] all = dir.listFiles();

            if (all != null)
            {
                for (File f : all)
                {
                    f.delete();
                }
            }

            dir.delete();
        }
        catch (Exception e)
        {
            failures++;
            System.err.println("FAIL: Concurrent URLRepository threw " + e);
        }
    }


    private static void testMultiLinkClearAndStaleToken()
    {
        MultiLink link = new MultiLink("multi", "stale_test");
        link.children.add(new FilteredLink(new Link("assets", "a.png")));

        CountDownLatch task1Started = new CountDownLatch(1);
        CountDownLatch task1Release = new CountDownLatch(1);
        CountDownLatch task2Started = new CountDownLatch(1);
        CountDownLatch task2Release = new CountDownLatch(1);
        CountDownLatch task2Finished = new CountDownLatch(1);

        AtomicInteger calls = new AtomicInteger();
        AtomicInteger uploads = new AtomicInteger();

        MultiLinkThread.clear();
        MultiLinkThread.add(link, (l) ->
        {
            calls.incrementAndGet();
            task1Started.countDown();

            try
            {
                task1Release.await(5L, TimeUnit.SECONDS);
            }
            catch (InterruptedException e)
            {
                /* Simulate processor ignoring interruption */
            }

            return Pixels.fromSize(1, 1);
        }, (l, p) -> uploads.incrementAndGet());

        try
        {
            check(task1Started.await(5L, TimeUnit.SECONDS), "Task 1 started");
            MultiLinkThread.clear();

            MultiLinkThread.add(link, (l) ->
            {
                calls.incrementAndGet();
                task2Started.countDown();

                try
                {
                    task2Release.await(5L, TimeUnit.SECONDS);
                }
                catch (InterruptedException ignored)
                {}

                return Pixels.fromSize(1, 1);
            }, (l, p) ->
            {
                uploads.incrementAndGet();
                task2Finished.countDown();
            });

            check(task2Started.await(5L, TimeUnit.SECONDS), "Task 2 started after clear");
            task1Release.countDown();
            Thread.sleep(50L);

            /* Duplicate add while task 2 is still running must be ignored even after task 1 exited. */
            MultiLinkThread.add(link, (l) ->
            {
                calls.incrementAndGet();

                return Pixels.fromSize(1, 1);
            }, (l, p) -> uploads.incrementAndGet());

            Thread.sleep(30L);
            check(calls.get() == 2, "Stale task 1 did not evict active task 2 from inFlight");

            task2Release.countDown();
            check(task2Finished.await(5L, TimeUnit.SECONDS), "Task 2 completed upload");
            check(uploads.get() == 1, "Only active task 2 uploaded (stale task 1 skipped upload)");
            MultiLinkThread.clear();
        }
        catch (Exception e)
        {
            failures++;
            System.err.println("FAIL: MultiLinkThread test threw " + e);
        }
    }


    private static void testResolveWorldPositionSkyDescent()
    {
        CharacterKeyframes keyframes = new CharacterKeyframes("keyframes");

        keyframes.x.insert(0F, 10D);
        keyframes.y.insert(0F, 64D);
        keyframes.z.insert(0F, 10D);
        keyframes.x.insert(40F, 10D);
        keyframes.y.insert(40F, 320D);
        keyframes.z.insert(40F, 10D);
        keyframes.x.insert(80F, 10D);
        keyframes.y.insert(80F, 64D);
        keyframes.z.insert(80F, 10D);

        /* Simulate entity frozen high in the sky when ticks were skipped past skip_distance. */
        StubEntity frozenEntity = new StubEntity(null);

        frozenEntity.setPosition(10D, 320D, 10D);

        Vector3d resolved = PerfPolicy.resolveWorldPosition(keyframes, false, null, frozenEntity, 80, new Vector3d());

        check(Math.abs(resolved.x - 10D) < 1e-4D && Math.abs(resolved.y - 64D) < 1e-4D && Math.abs(resolved.z - 10D) < 1e-4D,
            "resolveWorldPosition follows descending keyframes back to ground instead of frozen sky entity");

        Vector3d origin = new Vector3d(100D, 0D, -50D);
        Vector3d relativeResolved = PerfPolicy.resolveWorldPosition(keyframes, true, origin, frozenEntity, 80, new Vector3d());

        check(Math.abs(relativeResolved.x - 110D) < 1e-4D && Math.abs(relativeResolved.y - 64D) < 1e-4D && Math.abs(relativeResolved.z + 40D) < 1e-4D,
            "resolveWorldPosition adds relative origin on descending relative replay");

        BillboardForm form = new BillboardForm();

        form.transform.get().translate.set(0F, 25F, 5F);
        frozenEntity.setBodyYaw(0F);
        PerfPolicy.addFormTransformOffset(form, frozenEntity, relativeResolved);

        check(Math.abs(relativeResolved.x - 110D) < 1e-4D && Math.abs(relativeResolved.y - 89D) < 1e-4D && Math.abs(relativeResolved.z + 35D) < 1e-4D,
            "addFormTransformOffset applies form transform translation to resolved position");
    }


    private static void testCullingRadiusWithFormTransform()
    {
        BillboardForm form = new BillboardForm();

        form.transform.get().translate.set(0F, 80F, 0F);

        double radius = BaseProjectController.computeCullingRadius(form);

        check(radius >= 112D, "computeCullingRadius expands by form transform translation so offset forms are not frustum-culled");
    }


    private static void testActionClipRelativePosition()
    {
        CharacterKeyframes keyframes = new CharacterKeyframes("keyframes");

        keyframes.x.insert(0F, 5D);
        keyframes.y.insert(0F, 70D);
        keyframes.z.insert(0F, -3D);

        Vector3d pos = ActionClip.resolveActionPosition(keyframes, true, new Vector3d(100D, 10D, 50D), 0);

        check(Math.abs(pos.x - 105D) < 1e-4D && Math.abs(pos.y - 80D) < 1e-4D && Math.abs(pos.z - 47D) < 1e-4D,
            "resolveActionPosition adds relative origin when resolving water/item placement pose");
    }


    private static void testDualPreviewMinDistanceSq()
    {
        Vector3d slot0 = new Vector3d(0D, 64D, 0D);
        Vector3d slot1 = new Vector3d(200D, 64D, 0D);

        double nearSlot0 = PerfPolicy.minDistanceSq(5D, 64D, 0D, 200D, 64D, 0D, true, slot0, true, slot1, true);
        double nearSlot1 = PerfPolicy.minDistanceSq(195D, 64D, 0D, 0D, 64D, 0D, true, slot0, true, slot1, true);
        double singleMode = PerfPolicy.minDistanceSq(5D, 64D, 0D, 200D, 64D, 0D, false, slot0, true, slot1, true);
        double unrecordedSlot1 = PerfPolicy.minDistanceSq(5D, 0D, 0D, 500D, 64D, 0D, true, slot1, true, new Vector3d(), false);

        check(Math.abs(nearSlot0 - 25D) < 1e-6D, "Dual Preview minDistanceSq keeps actor near slot 0 active even when fallback/slot 1 is far");
        check(Math.abs(nearSlot1 - 25D) < 1e-6D, "Dual Preview minDistanceSq keeps actor near slot 1 active even when fallback/slot 0 is far");
        check(Math.abs(singleMode - 195D * 195D) < 1e-6D, "Single preview ignores secondary slot and uses active fallback camera");
        check(unrecordedSlot1 > 10000D, "Unrecorded secondary slot is ignored rather than treated as origin (0,0,0)");
    }


    private static void testDualPreviewLodSlotIsolation()
    {
        ValueBoolean prevLodEnabled = BBSSettings.lodEnabled;
        ValueInt prevLodLimit = BBSSettings.lodRenderLimit;
        ValueDouble prevLodFocus = BBSSettings.lodFocusDistance;

        BBSSettings.lodEnabled = new ValueBoolean("lod_enabled", true);
        BBSSettings.lodRenderLimit = new ValueInt("lod_render_limit", 1, 0, 1000);
        BBSSettings.lodFocusDistance = new ValueDouble("lod_focus_distance", 16D, 0D, 128D);

        try
        {
            BillboardForm formA = new BillboardForm();
            BillboardForm formB = new BillboardForm();
            StubEntity entityA = new StubEntity(null);
            StubEntity entityB = new StubEntity(null);

            entityA.setForm(formA);
            entityB.setForm(formB);
            entityA.setPosition(0D, 64D, 20D);
            entityB.setPosition(0D, 64D, -20D);

            BaseProjectController controller = new BaseProjectController(null)
            {
                @Override
                public Map<String, Integer> getActors()
                {
                    return Collections.emptyMap();
                }

                @Override
                public int getTick()
                {
                    return 0;
                }
            };

            controller.entities.put("a", entityA);
            controller.entities.put("b", entityB);

            /* Slot 0 looks +Z (yaw 0) toward A -> B must be culled, A kept. */
            LodEngine.prepareFrameForSlot(controller, 0, 0D, 64D, 0D, 0F, 0F);
            check(!LodEngine.getCulledForms().contains(formA) && LodEngine.getCulledForms().contains(formB),
                "Slot 0 looking at A keeps A visible and culls B immediately");
            LodEngine.finishFrame();

            /* Slot 1 looks -Z (yaw 180) toward B -> A must be culled, B kept. */
            LodEngine.prepareFrameForSlot(controller, 1, 0D, 64D, 0D, 180F, 0F);
            check(LodEngine.getCulledForms().contains(formA) && !LodEngine.getCulledForms().contains(formB),
                "Slot 1 looking at B keeps B visible and culls A immediately without colliding with slot 0");
            LodEngine.finishFrame();

            /* Returning to stationary Slot 0 immediately restores A without waiting a frame. */
            LodEngine.prepareFrameForSlot(controller, 0, 0D, 64D, 0D, 0F, 0F);
            check(!LodEngine.getCulledForms().contains(formA) && LodEngine.getCulledForms().contains(formB),
                "Returning to stationary slot 0 restores slot 0 culled set immediately");
            LodEngine.finishFrame();
        }
        finally
        {
            BBSSettings.lodEnabled = prevLodEnabled;
            BBSSettings.lodRenderLimit = prevLodLimit;
            BBSSettings.lodFocusDistance = prevLodFocus;
        }
    }


    private static void testProcessCpuInactiveHelper()
    {
        Character defaultReplay = new Character("0", null);

        check(!defaultReplay.processCpu.get(), "processCpu defaults to false");
        check(!PerfDecision.shouldSkipInactive(false, false, true, true, false), "Character Cap off disables Process CPU skipping even when hidden and culled");
        check(!PerfDecision.shouldSkipInactive(true, true, true, true, false), "processCpu=true never skips inactive characters");
        check(!PerfDecision.shouldSkipInactive(true, false, true, true, true), "Protected actor never skips even when Character Cap is on and processCpu=false");
        check(PerfDecision.shouldSkipInactive(true, false, true, false, false), "Character Cap on with processCpu=false skips manually hidden character");
        check(PerfDecision.shouldSkipInactive(true, false, false, true, false), "Character Cap on with processCpu=false skips LOD-culled character");
        check(!PerfDecision.shouldSkipInactive(true, false, false, false, false), "processCpu=false evaluates visible un-culled character");

        ValueBoolean prevPerfEnabled = BBSSettings.perfEnabled;
        ValueBoolean prevLodEnabled = BBSSettings.lodEnabled;
        ValueInt prevLodLimit = BBSSettings.lodRenderLimit;
        ValueDouble prevLodFocus = BBSSettings.lodFocusDistance;

        BBSSettings.perfEnabled = new ValueBoolean("perf_enabled", false);
        BBSSettings.lodEnabled = new ValueBoolean("lod_enabled", false);
        BBSSettings.lodRenderLimit = new ValueInt("lod_render_limit", 1, 0, 1000);
        BBSSettings.lodFocusDistance = new ValueDouble("lod_focus_distance", 16D, 0D, 128D);

        try
        {
            Project film = new Project(null, null);
            Character hiddenOff = new Character("h0", null);
            Character visibleOff = new Character("v0", null);
            Character hiddenOn = new Character("h1", null);
            BillboardForm hiddenForm = new BillboardForm();
            BillboardForm nearForm = new BillboardForm();
            BillboardForm farForm = new BillboardForm();
            StubEntity hiddenEntity = new StubEntity(null);
            StubEntity nearEntity = new StubEntity(null);
            StubEntity farEntity = new StubEntity(null);

            hiddenForm.visible.set(false);
            hiddenOn.processCpu.set(true);
            nearForm.visible.set(true);
            farForm.visible.set(true);
            hiddenEntity.setForm(hiddenForm);
            nearEntity.setForm(nearForm);
            farEntity.setForm(farForm);
            hiddenEntity.setPosition(0D, 64D, 5D);
            nearEntity.setPosition(0D, 64D, 5D);
            farEntity.setPosition(100D, 64D, 0D);

            film.replays.add(hiddenOff);
            film.replays.add(visibleOff);
            film.replays.add(hiddenOn);

            BaseProjectController controller = new BaseProjectController(film)
            {
                @Override
                public Map<String, Integer> getActors()
                {
                    return Collections.emptyMap();
                }

                @Override
                public int getTick()
                {
                    return 0;
                }
            };

            controller.entities.put("h0", hiddenEntity);
            controller.entities.put("v0", nearEntity);
            controller.entities.put("h1", farEntity);

            check(!PerfPolicy.shouldSkipTick(controller, hiddenOff, hiddenEntity, 0), "shouldSkipTick stays false when Character Cap is off");
            check(!PerfPolicy.shouldSkipFrame(controller, hiddenOff, hiddenEntity, 0), "shouldSkipFrame stays false when Character Cap is off");

            BBSSettings.lodEnabled.set(true);
            LodEngine.prepareFrameForSlot(controller, 0, 0D, 64D, 0D, 0F, 0F);

            check(PerfPolicy.shouldSkipTick(controller, hiddenOff, hiddenEntity, 0), "shouldSkipTick skips hidden processCpu=false when Character Cap is on");
            check(PerfPolicy.shouldSkipFrame(controller, hiddenOff, hiddenEntity, 0), "shouldSkipFrame skips hidden processCpu=false when Character Cap is on");
            check(!PerfPolicy.shouldSkipTick(controller, visibleOff, nearEntity, 0), "shouldSkipTick keeps visible un-culled processCpu=false");
            check(!PerfPolicy.shouldSkipTick(controller, hiddenOn, farEntity, 0), "shouldSkipTick keeps culled processCpu=true");
            check(LodEngine.isCulledForRender(farForm), "isCulledForRender matches culled far form");
            check(!LodEngine.isCulledForRender(nearForm), "isCulledForRender keeps near form");
            LodEngine.finishFrame();
        }
        finally
        {
            BBSSettings.perfEnabled = prevPerfEnabled;
            BBSSettings.lodEnabled = prevLodEnabled;
            BBSSettings.lodRenderLimit = prevLodLimit;
            BBSSettings.lodFocusDistance = prevLodFocus;
        }
    }


    private static void testLodCulledForCpuDualPreview()
    {
        ValueBoolean prevLodEnabled = BBSSettings.lodEnabled;
        ValueInt prevLodLimit = BBSSettings.lodRenderLimit;
        ValueDouble prevLodFocus = BBSSettings.lodFocusDistance;

        BBSSettings.lodEnabled = new ValueBoolean("lod_enabled", true);
        BBSSettings.lodRenderLimit = new ValueInt("lod_render_limit", 1, 0, 1000);
        BBSSettings.lodFocusDistance = new ValueDouble("lod_focus_distance", 16D, 0D, 128D);

        try
        {
            BillboardForm formA = new BillboardForm();
            BillboardForm formB = new BillboardForm();
            BillboardForm formC = new BillboardForm();
            StubEntity entityA = new StubEntity(null);
            StubEntity entityB = new StubEntity(null);
            StubEntity entityC = new StubEntity(null);

            entityA.setForm(formA);
            entityB.setForm(formB);
            entityC.setForm(formC);
            entityA.setPosition(0D, 64D, 20D);
            entityB.setPosition(0D, 64D, -20D);
            entityC.setPosition(100D, 64D, 0D);

            BaseProjectController controller = new BaseProjectController(null)
            {
                @Override
                public Map<String, Integer> getActors()
                {
                    return Collections.emptyMap();
                }

                @Override
                public int getTick()
                {
                    return 0;
                }
            };

            controller.entities.put("a", entityA);
            controller.entities.put("b", entityB);
            controller.entities.put("c", entityC);

            LodEngine.prepareFrameForSlot(controller, 0, 0D, 64D, 0D, 0F, 0F);
            LodEngine.prepareFrameForSlot(controller, 1, 0D, 64D, 0D, 180F, 0F);

            check(!LodEngine.isCulledForCpuDual(controller, formA), "Form visible in slot 0 is not culled for CPU in Dual Preview");
            check(!LodEngine.isCulledForCpuDual(controller, formB), "Form visible in slot 1 is not culled for CPU in Dual Preview");
            check(LodEngine.isCulledForCpuDual(controller, formC), "Form culled in both slots is culled for CPU in Dual Preview");
            LodEngine.finishFrame();
        }
        finally
        {
            BBSSettings.lodEnabled = prevLodEnabled;
            BBSSettings.lodRenderLimit = prevLodLimit;
            BBSSettings.lodFocusDistance = prevLodFocus;
        }
    }


    private static void testVisibleTrackWakeup()
    {
        Character replay = new Character("0", null);
        BillboardForm form = new BillboardForm();

        form.visible.set(false);
        replay.processCpu.set(false);

        KeyframeChannel visibleTrack = replay.properties.getOrCreate(form, TrackId.property("", "visible"));

        visibleTrack.insert(0F, false);
        visibleTrack.insert(20F, true);

        check(PerfPolicy.isFormHiddenAtTick(replay, form, 0F), "Hidden at tick 0 when visible track is false");
        check(!PerfPolicy.isFormHiddenAtTick(replay, form, 20F), "Not hidden at tick 20 when visible track flips to true");

        /* Without a visible track, falls back to base form visibility. */
        Character staticHidden = new Character("1", null);
        BillboardForm hiddenForm = new BillboardForm();

        hiddenForm.visible.set(false);
        check(PerfPolicy.isFormHiddenAtTick(staticHidden, hiddenForm, 5F), "Static hidden form reports hidden");

        hiddenForm.visible.set(true);
        check(!PerfPolicy.isFormHiddenAtTick(staticHidden, hiddenForm, 5F), "Static visible form reports not hidden");
    }


    private static void testTextureUploadQueueBudgetAndStaleDiscard()
    {
        TextureUploadQueue.clear();

        AtomicInteger activeGen = new AtomicInteger(1);
        AtomicInteger uploaded = new AtomicInteger();
        AtomicInteger discarded = new AtomicInteger();

        /* Stale task must discard without uploading. */
        TextureUploadQueue.add(0, activeGen::get, uploaded::incrementAndGet, discarded::incrementAndGet);
        TextureUploadQueue.drain(true);

        check(uploaded.get() == 0 && discarded.get() == 1, "Stale upload task calls onDiscard and never uploads");

        /* Budget stops draining once exceeded (each task sleeps 4ms > 3ms budget). */
        uploaded.set(0);
        discarded.set(0);

        for (int i = 0; i < 4; i++)
        {
            TextureUploadQueue.add(1, activeGen::get, () ->
            {
                uploaded.incrementAndGet();

                try
                {
                    Thread.sleep(4L);
                }
                catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                }
            }, discarded::incrementAndGet);
        }

        TextureUploadQueue.drain(false);
        check(uploaded.get() == 1, "Budgeted drain stops after exceeding frame budget");
        check(TextureUploadQueue.size() == 3, "Remaining 3 uploads stay queued for next frame");

        TextureUploadQueue.clear();
        check(discarded.get() == 3 && TextureUploadQueue.size() == 0, "clear() invokes onDiscard on every remaining queued task");
    }


    private static void testTextureProcessorPartialFailure()
    {
        MultiLink empty = new MultiLink();

        empty.children.add(new FilteredLink(Link.create("bbs:missing_a.png")));
        empty.children.add(new FilteredLink(Link.create("bbs:missing_b.png")));

        Pixels result = TextureProcessor.process(empty, (link) ->
        {
            if (link.path.equals("missing_a.png"))
            {
                throw new RuntimeException("simulated missing child");
            }

            return null;
        });

        check(result == null, "TextureProcessor returns null cleanly when all children fail or are missing");

        Pixels partial = TextureProcessor.process(empty, (link) ->
        {
            if (link.path.equals("missing_a.png"))
            {
                throw new RuntimeException("simulated missing child");
            }

            return Pixels.fromSize(4, 4);
        });

        check(partial != null && partial.width == 4 && partial.height == 4, "TextureProcessor skips failed child without IndexOutOfBoundsException");

        if (partial != null)
        {
            partial.delete();
        }
    }


    private static void testParallelMolangParserIsolation()
    {
        ModelManager manager = new ModelManager(null);
        int tasks = 8;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(tasks);
        AtomicInteger errors = new AtomicInteger();

        for (int i = 0; i < tasks; i++)
        {
            final int val = i + 1;

            BBSExecutors.cpu().submit(() ->
            {
                try
                {
                    start.await();

                    MolangParser p = manager.createParser();

                    for (int k = 0; k < 200; k++)
                    {
                        double got = p.parseExpression(val + " + " + k).get();

                        if (Math.abs(got - (val + k)) > 1e-6D)
                        {
                            errors.incrementAndGet();
                        }
                    }
                }
                catch (Exception e)
                {
                    errors.incrementAndGet();
                }
                finally
                {
                    done.countDown();
                }
            });
        }

        start.countDown();

        try
        {
            check(done.await(10L, TimeUnit.SECONDS), "Concurrent MolangParser tasks completed within timeout");
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            check(false, "Interrupted waiting for MolangParser tasks");
        }

        check(errors.get() == 0, "Isolated per-load MolangParsers produce zero concurrent errors");
        BBSExecutors.shutdown();

        /* Supplier-backed SerialExecutor must keep working after BBSExecutors.shutdown(). */
        java.util.concurrent.Executor serial = BBSExecutors.createSerialExecutor(BBSExecutors::io);
        CountDownLatch afterShutdown = new CountDownLatch(1);

        serial.execute(afterShutdown::countDown);

        try
        {
            check(afterShutdown.await(5L, TimeUnit.SECONDS), "Supplier-backed SerialExecutor recovers after shutdown()");
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            check(false, "Interrupted waiting for SerialExecutor after shutdown");
        }
        finally
        {
            BBSExecutors.shutdown();
        }
    }


    private static void testModelLoaderDedupAndGeneration()
    {
        ModelManager manager = new ModelManager(null);
        int genBefore = manager.getGeneration();

        check(manager.isCurrentGeneration("hero", genBefore) == false, "Unregistered model key is not current generation");

        /* Shutdown stops enqueueing cleanly and deduplicates repeated keys before clear. */
        ModelLoader loader = new ModelLoader(manager);

        loader.shutdown();
        loader.add("dup_a", genBefore);
        loader.add("dup_a", genBefore);
        check(loader.queuedCount() == 0, "Stopped ModelLoader rejects queued keys");

        manager.reload();
        check(manager.getGeneration() == genBefore + 1, "ModelManager.reload() increments generation token");
        check(!manager.isCurrentGeneration("hero", genBefore), "Old generation token invalid after reload");
    }
}
