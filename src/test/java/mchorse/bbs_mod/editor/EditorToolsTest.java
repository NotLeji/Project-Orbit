package mchorse.bbs_mod.editor;

import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.actions.types.DamageActionClip;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.clips.misc.AudioClientClip;
import mchorse.bbs_mod.camera.clips.misc.ImageClip;
import mchorse.bbs_mod.camera.clips.modifiers.LookClip;
import mchorse.bbs_mod.camera.clips.modifiers.ProceduralShakeClip;
import mchorse.bbs_mod.camera.clips.modifiers.ShakeClip;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.clips.screen.CinematicClip;
import mchorse.bbs_mod.camera.clips.screen.HalftoneClip;
import mchorse.bbs_mod.camera.clips.screen.VignetteClip;
import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.camera.values.ValuePosition;
import mchorse.bbs_mod.cubic.render.vao.Attributes;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.film.replays.PlacementBrush;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.film.replays.Characters;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.CensorForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.states.AnimationState;
import sun.misc.Unsafe;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.ClipsPanelSettings;
import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.SettingsManager;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValuePlacement;
import mchorse.bbs_mod.settings.values.core.ValueStableList;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.settings.values.misc.ValueVector4f;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.IUITabsHost;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.UITabList;
import mchorse.bbs_mod.ui.dashboard.textures.TextureStrokeShape;
import mchorse.bbs_mod.ui.dashboard.textures.UIPixelsEditor;
import mchorse.bbs_mod.ui.dashboard.textures.data.TextureLayer;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.ui.film.UIClips;
import mchorse.bbs_mod.ui.film.controller.CharacterPlacementMath;
import mchorse.bbs_mod.ui.film.controller.CharacterViewportMarquee;
import mchorse.bbs_mod.ui.film.controller.ProjectEditorController;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.film.replays.CharacterActions;
import mchorse.bbs_mod.ui.film.replays.CharacterFactory;
import mchorse.bbs_mod.ui.film.replays.CharacterMultiTransform;
import mchorse.bbs_mod.ui.film.replays.UICharacterList;
import mchorse.bbs_mod.ui.film.utils.UIProjectUndoHandler;
import mchorse.bbs_mod.ui.film.utils.undo.ValueChangeUndo;
import mchorse.bbs_mod.ui.forms.FormThumbnailCache;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.BBSClipboard;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.categories.Categories;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipFactory;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.Pixels;
import mchorse.bbs_mod.utils.resources.PlayerSkins;
import mchorse.bbs_mod.utils.undo.UndoManager;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Headless verification of the editor tools: the damage clip's client half, the duplicate-to-total
 * split, and the slim/classic skin layout detection.
 */
public class EditorToolsTest
{
    private static int failures;


    public static void main(String[] args) throws Exception
    {
        testDamageClip();
        testShares();
        testSlimDetection();
        testFramingGuides();
        testClipsPanelSettings();
        testIrisShadowAttributes();
        testDuplicateToTotalAndSync();
        testReplayPlacement();
        testReplayMultiTransform();
        testReplayViewportMarquee();
        testCensorForm();
        testTabListClose();
        testTabListOpenOrFocusAndMany();
        testPerformanceOptimizations();
        testAudioStaleOwnerEviction();
        testMotionPathExportHide();
        testBBSClipboardAndCrossFilmPaste();
        testPreviewTransitionAlignment();
        testFormThumbnailAutoInvalidation();
        mchorse.bbs_mod.camera.clips.ProceduralShakeClipTest.main(args);
        mchorse.bbs_mod.camera.clips.ScreenClipsTest.main(args);

        if (failures > 0)
        {
            throw new AssertionError(failures + " editor tools checks failed");
        }

        System.out.println("EditorToolsTest: all checks passed!");
    }


    private static void testDamageClip()
    {
        DamageActionClip clip = new DamageActionClip();

        check(clip.isClient(), "A damage clip also plays on the client");
        check(clip.damage.getDefaultValue() == 1F, "A new damage clip deals one point by default");
    }
    private static void testFramingGuides()
    {
        mchorse.bbs_mod.ui.utils.Area area = new mchorse.bbs_mod.ui.utils.Area(0, 0, 1920, 1080);
        float asW = area.w * 0.90F;
        float asH = area.h * 0.90F;

        check(asW == 1728F, "Action safe width is 90%");
        check(asH == 972F, "Action safe height is 90%");

        float tsW = area.w * 0.80F;
        float tsH = area.h * 0.80F;

        check(tsW == 1536F, "Title safe width is 80%");
        check(tsH == 864F, "Title safe height is 80%");

        float vertW = area.h * (9F / 16F);

        check(vertW == 607.5F, "9:16 vertical width matches 1080 * 9/16");

        float scopeH = area.w / 2.39F;

        check(Math.abs(scopeH - 803.347F) < 0.01F, "2.39:1 scope height matches 1920 / 2.39");
    }




    private static void testShares()
    {
        check(Arrays.equals(CharacterActions.shares(2, 5), new int[] {3, 2}), "Five over two is three and two");
        check(Arrays.equals(CharacterActions.shares(4, 150), new int[] {38, 38, 37, 37}), "The remainder goes to the earlier picks");
        check(Arrays.equals(CharacterActions.shares(3, 3), new int[] {1, 1, 1}), "A total at the pick count is one share each");
        check(Arrays.equals(CharacterActions.shares(3, 1), new int[] {1, 0, 0}), "A total below the pick count copies nothing");
        check(CharacterActions.shares(0, 10).length == 0, "No picks have no shares");
    }


    private static void testSlimDetection() throws Exception
    {
        File slim = skin(64, 1, false);
        File classic = skin(64, 1, true);
        File classicScaled = skin(128, 2, true);

        check(PlayerSkins.isSlim(slim), "An empty classic arm slot reads as a slim skin");
        check(!PlayerSkins.isSlim(classic), "An opaque classic arm slot reads as a classic skin");
        check(!PlayerSkins.isSlim(classicScaled), "The doubled resolution is read at the same arm slots");
        check(!PlayerSkins.isSlim(null), "No file is not a slim skin");

        slim.delete();
        classic.delete();
        classicScaled.delete();
    }

    /**
     * A square skin; the arms are painted into the classic slots when {@code opaque} is set, and
     * the slim slots are always left empty — exactly the shape the detector has to tell apart.
     */
    private static File skin(int size, int scale, boolean opaque) throws Exception
    {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);

        if (opaque)
        {
            image.setRGB(54 * scale, 20 * scale, 0xFFFFFFFF);
            image.setRGB(46 * scale, 52 * scale, 0xFFFFFFFF);
        }

        File file = Files.createTempFile("bbs-skin-", ".png").toFile();

        ImageIO.write(image, "png", file);

        return file;
    }


    private static void testClipsPanelSettings()
    {
        SettingsManager manager = new SettingsManager();

        manager.modules.put("bbs", new Settings(Icons.SETTINGS, "bbs", null));
        manager.modules.put("bbs_physics", new Settings(Icons.PHYSICS, "bbs_physics", null));
        manager.modules.put("keybinds", new Settings(Icons.KEY_CAP, "keybinds", null));

        ClipFactory factory = new ClipFactory();

        factory.register(Link.bbs("idle"), IdleClip.class, new ClipFactoryData(Icons.FRUSTUM, 0x159e64));
        factory.register(Link.bbs("look"), LookClip.class, new ClipFactoryData(Icons.VISIBLE, 0x197fff));
        factory.register(Link.bbs("image"), ImageClip.class, new ClipFactoryData(Icons.PICTURE, 0x2d4fd2));
        factory.register(Link.bbs("shake"), ShakeClip.class, new ClipFactoryData(Icons.EXCHANGE, 0x159e64));
        factory.register(Link.bbs("procedural_shake"), ProceduralShakeClip.class, new ClipFactoryData(Icons.EXCHANGE, 0x950347));
        factory.register(Link.bbs("cinematic"), CinematicClip.class, new ClipFactoryData(Icons.CAMERA, 0xff8800).hidden());
        factory.register(Link.bbs("vignette"), VignetteClip.class, new ClipFactoryData(Icons.CIRCLE, 0x333333));
        factory.register(Link.bbs("halftone"), HalftoneClip.class, new ClipFactoryData(Icons.MORE, 0x111111));
        factory.register(Link.bbs("pov"), PovClip.class, new ClipFactoryData(Icons.VISIBLE, 0x55AAFF));

        ClipFactory actionFactory = new ClipFactory();

        actionFactory.register(Link.bbs("attack"), AttackActionClip.class, new ClipFactoryData(Icons.SPHERE, 0xff4444));
        actionFactory.register(Link.bbs("damage"), DamageActionClip.class, new ClipFactoryData(Icons.CLOSE, 0xaa2222));

        SettingsBuilder builder = new SettingsBuilder(Icons.FILM, ClipsPanelSettings.ID, null);

        ClipsPanelSettings.register(builder, factory, actionFactory);
        manager.modules.put(ClipsPanelSettings.ID, builder.getConfig());

        List<String> moduleKeys = new ArrayList<>(manager.modules.keySet());

        check(moduleKeys.equals(Arrays.asList("bbs", "bbs_physics", "keybinds", "clips_panel")), "Clips panel sits right below keybinds in SettingsManager");

        Settings config = builder.getConfig();

        check(config.categories.containsKey("pov"), "POV category is registered in Clips panel");
        check(config.categories.containsKey("shake"), "Shake category is registered in Clips panel");
        check(config.categories.containsKey("procedural_shake"), "Procedural shake category is registered in Clips panel");
        check(config.categories.containsKey("idle"), "Idle clip registers enabled, duration, and position defaults");
        check(config.categories.containsKey("attack"), "Action clips are registered in Clips panel");
        check(!config.categories.containsKey("cinematic"), "Hidden legacy clip is skipped");

        List<String> categoryOrder = new ArrayList<>(config.categories.keySet());

        check("pov".equals(categoryOrder.get(0)), "POV appears first in Clips panel sidebar");
        check(config.get("pov", "tick") == null && config.get("pov", "selector") == null, "Per-instance clip fields are excluded");
        check(config.get("pov", "enabled") != null && config.get("pov", "duration") != null, "Clip lifecycle defaults (enabled, duration) are exposed");
        check(((ValueInt) config.get("pov", "perspective")).getSubtype() == ValueInt.Subtype.MODES, "POV perspective exposes labeled MODES selector");
        check(((ValueInt) config.get("pov", "hud_game_mode")).getSubtype() == ValueInt.Subtype.MODES, "POV HUD game mode exposes labeled MODES selector");
        check(config.get("pov", "cursor_texture") instanceof ValueLink && config.get("pov", "cursor_crop") instanceof ValueVector4f, "POV cursor texture and crop are exposed");
        check(config.get("shake", "autoTrack") == null, "autoTrack is excluded on clips without keyframe tracks");

        ((ValueBoolean) config.get("pov", "enabled")).set(false);
        ((ValueInt) config.get("pov", "duration")).set(180);
        ((ValueBoolean) config.get("pov", "first_person_model")).set(true);
        ((ValueFloat) config.get("pov", "fov")).set(92F);
        ((ValueLink) config.get("pov", "cursor_texture")).set(Link.assets("textures/cursor.png"));
        ((ValueVector4f) config.get("pov", "cursor_crop")).set(new Vector4f(2F, 3F, 4F, 5F));
        ((ValueBoolean) config.get("shake", "noise")).set(true);

        Position idlePos = new Position(10F, 64F, -5F, 45F, 15F, 5F, 55F);

        ((ValuePosition) config.get("idle", "position")).set(idlePos);
        ((ValuePoint) config.get("look", "block")).set(new Point(1D, 2D, 3D));
        ((ValueLink) config.get("image", "texture")).set(Link.assets("textures/overlay.png"));

        Placement placement = new Placement();

        placement.offsetX = 12F;
        placement.scaleX = 2F;
        ((ValuePlacement) config.get("image", "placement")).set(placement);

        Transform imageTransform = new Transform();

        imageTransform.translate.x = 3F;
        ((ValueTransform) config.get("image", "transform")).set(imageTransform);
        ((ValueFloat) config.get("attack", "damage")).set(7.5F);
        ((ValueBoolean) config.get("attack", "critical")).set(true);

        PovClip povClip = new PovClip();
        ShakeClip shakeClip = new ShakeClip();
        IdleClip idleClip = new IdleClip();
        LookClip lookClip = new LookClip();
        ImageClip imageClip = new ImageClip();
        AttackActionClip attackClip = new AttackActionClip();

        ClipsPanelSettings.applyDefaults(povClip, factory);
        ClipsPanelSettings.applyDefaults(shakeClip, factory);
        ClipsPanelSettings.applyDefaults(idleClip, factory);
        ClipsPanelSettings.applyDefaults(lookClip, factory);
        ClipsPanelSettings.applyDefaults(imageClip, factory);
        ClipsPanelSettings.applyDefaults(attackClip, actionFactory);

        check(!povClip.enabled.get(), "POV default enabled applies to new PovClip");
        check(povClip.duration.get() == 180, "POV custom default duration applies when > 0");
        check(ClipsPanelSettings.getDefaultDuration(Link.bbs("pov")) == 180, "getDefaultDuration reports configured POV duration");
        check(ClipsPanelSettings.getDefaultDuration(Link.bbs("shake")) == 0, "Unmodified duration stays 0 (timeline fallback)");
        check(povClip.firstPersonModel.get(), "POV default firstPersonModel applies to new PovClip");
        check(povClip.fov.get() == 92F, "POV default fov applies to new PovClip");
        check(Link.assets("textures/cursor.png").equals(povClip.cursorTexture.get()), "POV default cursor_texture applies to new PovClip");
        check(new Vector4f(2F, 3F, 4F, 5F).equals(povClip.cursorCrop.get()), "POV default cursor_crop applies to new PovClip");
        check(povClip.hands.get(), "Unmodified POV defaults keep constructor values");
        check(shakeClip.noise.get(), "Non-POV Shake clip default applies to new ShakeClip");
        check(idleClip.position.get().point.x == 10D && idleClip.position.get().angle.fov == 55F, "IdleClip default ValuePosition applies");
        check(lookClip.block.get().y == 2D && lookClip.block.get().z == 3D, "LookClip default ValuePoint applies");
        check(Link.assets("textures/overlay.png").equals(imageClip.texture.get()), "ImageClip default ValueLink applies");
        check(imageClip.placement.get().offsetX == 12F && imageClip.placement.get().scaleX == 2F, "ImageClip default ValuePlacement applies");
        check(imageClip.transform.get().translate.x == 3F, "ImageClip default ValueTransform applies");
        check(attackClip.damage.get() == 7.5F && attackClip.critical.get(), "Action clip defaults apply to new AttackActionClip");

        BaseType serialized = config.toData();
        ((ValueBoolean) config.get("pov", "first_person_model")).set(false);
        ((ValueLink) config.get("pov", "cursor_texture")).set(null);
        config.fromData(serialized);

        check(((ValueBoolean) config.get("pov", "first_person_model")).get(), "Clips panel defaults round-trip through Settings JSON data");
        check(Link.assets("textures/cursor.png").equals(((ValueLink) config.get("pov", "cursor_texture")).get()), "POV cursor_texture round-trips through Settings JSON data");
        check(config.get("vignette", "color").isDefault(), "Untouched RGB color setting remains default after JSON round-trip");
        check(config.get("halftone", "inkColor").isDefault(), "Untouched halftone inkColor remains default after JSON round-trip");

        ((ValueInt) config.get("halftone", "inkColor")).set(0x112233);
        HalftoneClip halftoneClip = new HalftoneClip();
        ClipsPanelSettings.applyDefaults(halftoneClip, factory);

        check(halftoneClip.inkColor.get() == 0xFF112233, "Customized RGB color preserves opaque alpha byte on clip creation");
        check("HUD Game Mode".equals(ClipsPanelSettings.humanizeId("hud_game_mode")), "Humanizer formats snake_case acronyms");
        check("Intensity".equals(ClipsPanelSettings.humanizeId("intensityBase")), "Humanizer strips trailing Base suffix");
    }


    private static void testIrisShadowAttributes()
    {
        check(Attributes.MID_TEXTURE_UV == 7, "Iris 1.21.1 mc_midTexCoord binds at attribute index 7");
        check(Attributes.TANGENTS == 8, "Iris 1.21.1 at_tangent binds at attribute index 8");
    }


    private static void testDuplicateToTotalAndSync()
    {
        check("Replay D #".equals(CharacterActions.categoryBase("")), "Empty replay name keeps D # suffix");
        check("Replay D #".equals(CharacterActions.categoryBase(null)), "Null replay name keeps D # suffix");
        check("Replay D #".equals(CharacterActions.categoryBase(" / \\ ")), "Slash-only replay name normalizes to Replay D #");
        check("player steve D #".equals(CharacterActions.categoryBase("player/steve")), "Model path flattens slashes into single category segment");

        Set<String> used = new HashSet<>();
        Categories categories = new Categories("replay_categories");
        String first = CharacterActions.uniqueCategory(used, CharacterActions.categoryBase("/"));

        check("Replay D #1".equals(first), "First generated category for slash name is normalized Replay D #1");
        categories.ensure(first);
        used.add(first);
        check(categories.getByPath("Replay D #1") != null, "Categories.ensure registers Replay D #1");

        String second = CharacterActions.uniqueCategory(used, CharacterActions.categoryBase("/"));

        check("Replay D #2".equals(second), "Second generated category increments to Replay D #2 without collision");

        /* Root Film sync collection must collect synced replays subtree without syncing unsynced siblings. */
        ValueGroup root = new ValueGroup("film");
        ValueGroup replays = new ValueGroup("replays");
        ValueGroup camera = new ValueGroup("camera");
        ValueGroup replayCategories = new ValueGroup("replay_categories");

        replays.synced();
        root.add(replays);
        root.add(camera);
        root.add(replayCategories);

        Set<BaseValue> synced = new HashSet<>();
        boolean found = UIProjectUndoHandler.collectSyncedTargets(root, synced);

        check(found && synced.size() == 1 && synced.contains(replays),
            "collectSyncedTargets finds synced replays under root Film without syncing camera or categories");
    }


    private static void testReplayPlacement()
    {
        Vector3d exact = CharacterPlacementMath.snapPosition(new Vector3d(-2.3D, 64.02D, 5.8D), false);

        check(Math.abs(exact.x - (-2.3D)) < 1e-6D && Math.abs(exact.y - 64.02D) < 1e-6D && Math.abs(exact.z - 5.8D) < 1e-6D, "Unsnapped placement preserves exact raycast point");

        Vector3d snapped = CharacterPlacementMath.snapPosition(new Vector3d(-2.3D, 64.02D, 5.8D), true);

        check(Math.abs(snapped.x - (-2.5D)) < 1e-6D && Math.abs(snapped.y - 64.0D) < 1e-6D && Math.abs(snapped.z - 5.5D) < 1e-6D, "Block-center snap floors negative XZ and rounds Y");

        Vector3d fallback = CharacterPlacementMath.fallbackAirPosition(new Vector3d(10D, 20D, 30D), new Vector3f(0F, 0F, 2F), 8D);

        check(Math.abs(fallback.x - 10D) < 1e-6D && Math.abs(fallback.y - 20D) < 1e-6D && Math.abs(fallback.z - 38D) < 1e-6D, "Air fallback projects normalized ray to requested distance");

        float yawDeg = CharacterPlacementMath.facingCameraYaw((float) Math.PI);

        check(Math.abs(yawDeg - 180F) < 1e-3F, "Facing camera yaw converts radians to degrees");

        check("Guards/East".equals(Character.normalizeCategory("/Guards//East/")), "Placement normalizes category path");

        CharacterKeyframes placed = new CharacterKeyframes("placed");

        CharacterFactory.applyPlacement(placed, new Vector3d(12.5D, 70D, -4.5D), 5F, 90F, 24);
        check(placed.x.getKeyframes().size() == 1 && placed.x.getKeyframes().get(0).getTick() == 24F, "Placement writes X keyframe at requested tick");
        check(Math.abs(placed.x.interpolate(24F) - 12.5D) < 1e-6D, "Placement writes exact X coordinate");
        check(Math.abs(placed.yaw.interpolate(24F) - 90D) < 1e-6D, "Placement writes yaw at requested tick");

        CharacterKeyframes staticTemplate = new CharacterKeyframes("tpl_static");

        staticTemplate.x.insert(0, 100D);
        staticTemplate.y.insert(0, 64D);
        staticTemplate.z.insert(0, 100D);
        staticTemplate.yaw.insert(0, 15D);
        staticTemplate.headYaw.insert(0, 45D);
        CharacterFactory.repositionTemplate(staticTemplate, new Vector3d(4D, 65D, 8D), -20F, 135F, 10);

        check(staticTemplate.x.getKeyframes().size() == 1 && staticTemplate.x.getKeyframes().get(0).getTick() == 10F, "Cloned static replay replaces position at placement tick");
        check(Math.abs(staticTemplate.x.interpolate(10F) - 4D) < 1e-6D && Math.abs(staticTemplate.z.interpolate(10F) - 8D) < 1e-6D, "Cloned static replay moves to target coordinates");
        check(Math.abs(staticTemplate.yaw.interpolate(10F) - 135D) < 1e-6D, "Cloned static replay updates static yaw");
        check(Math.abs(staticTemplate.headYaw.interpolate(10F) - 165D) < 1e-6D, "Cloned static replay preserves head yaw offset when rotated");
        check(Math.abs(staticTemplate.pitch.interpolate(10F) - (-20D)) < 1e-6D, "Cloned static replay applies fixed pitch");

        CharacterKeyframes animatedTemplate = new CharacterKeyframes("tpl_anim");

        animatedTemplate.x.insert(0, 10D);
        animatedTemplate.x.insert(20, 14D);
        animatedTemplate.y.insert(0, 64D);
        animatedTemplate.y.insert(20, 66D);
        animatedTemplate.z.insert(0, -5D);
        animatedTemplate.z.insert(20, -1D);
        animatedTemplate.yaw.insert(0, 45D);
        animatedTemplate.yaw.insert(20, 90D);
        CharacterFactory.repositionTemplate(animatedTemplate, new Vector3d(30D, 70D, 15D), 15F, 180F, 0);

        check(animatedTemplate.x.getKeyframes().size() == 2, "Cloned animated replay preserves motion keyframes");
        check(Math.abs(animatedTemplate.x.interpolate(0F) - 30D) < 1e-6D && Math.abs(animatedTemplate.x.interpolate(20F) - 34D) < 1e-6D, "Cloned animated replay translates X motion curve by delta");
        check(Math.abs(animatedTemplate.y.interpolate(0F) - 70D) < 1e-6D && Math.abs(animatedTemplate.y.interpolate(20F) - 72D) < 1e-6D, "Cloned animated replay translates Y motion curve by delta");
        check(Math.abs(animatedTemplate.yaw.interpolate(0F) - 180D) < 1e-6D && Math.abs(animatedTemplate.yaw.interpolate(20F) - 225D) < 1e-6D, "Cloned animated replay shifts rotation curve by delta");
        check(Math.abs(animatedTemplate.pitch.interpolate(0F) - 15D) < 1e-6D, "Cloned animated replay applies fixed pitch");

        check(Math.abs(CharacterPlacementMath.stepYaw(135F, 90F) - (-135F)) < 1e-4F, "stepYaw wraps across 180 degrees");
        check(Math.abs(CharacterPlacementMath.clampPitch(-120F) - (-90F)) < 1e-4F && Math.abs(CharacterPlacementMath.clampPitch(120F) - 90F) < 1e-4F, "clampPitch bounds pitch to [-90, 90]");

        Vector3d brushCenter = new Vector3d(10D, 64D, -4D);

        List<Vector3d> single = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.SINGLE, brushCenter, 90F, 4F, 6, 2F, 42L);

        check(single.size() == 1 && single.get(0).distance(brushCenter) < 1e-6D, "Single brush emits 1 point at center");

        List<Vector3d> ring = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.RING, brushCenter, 45F, 3F, 4, 2F, 42L);

        check(ring.size() == 4, "Ring brush emits requested count");
        check(Math.abs(ring.get(0).distance(brushCenter) - 3D) < 1e-6D && Math.abs(ring.get(2).distance(brushCenter) - 3D) < 1e-6D, "Ring points lie on requested radius");

        List<Vector3d> grid = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.GRID, brushCenter, 0F, 2F, 6, 2F, 42L);

        check(grid.size() == 9, "Grid brush with radius 2 and spacing 2 emits 3x3 lattice");

        List<Vector3d> gridCapped = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.GRID, brushCenter, 0F, 8F, 6, 1F, 42L);
        boolean gridContainsCenter = gridCapped.stream().anyMatch((p) -> p.distance(brushCenter) < 1e-6D);

        check(gridCapped.size() == CharacterPlacementMath.MAX_BRUSH_POINTS && gridContainsCenter, "Capped Grid brush stays centered on cursor");

        List<Vector3d> line = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.LINE, brushCenter, 0F, 2F, 3, 2F, 42L);

        check(line.size() == 3 && Math.abs(line.get(0).distance(line.get(2)) - 4D) < 1e-6D, "Line brush spaces count points centered around cursor");

        List<Vector3d> lineRotated = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.LINE, brushCenter, 90F, 2F, 3, 2F, 42L);

        check(Math.abs(lineRotated.get(0).x - brushCenter.x) < 1e-6D && Math.abs((lineRotated.get(2).z - lineRotated.get(0).z) - 4D) < 1e-6D, "Line brush rotates along Z when yaw is 90 degrees");

        List<Vector3d> scatterA = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.SCATTER, brushCenter, 0F, 5F, 8, 2F, 123L);
        List<Vector3d> scatterB = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.SCATTER, brushCenter, 0F, 5F, 8, 2F, 123L);
        List<Vector3d> scatterC = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.SCATTER, brushCenter, 0F, 5F, 8, 2F, 456L);

        check(scatterA.size() == 8 && scatterA.get(0).distance(scatterB.get(0)) < 1e-6D && scatterA.get(0).distance(scatterC.get(0)) > 1e-4D, "Scatter brush is deterministic per seed");
        check(scatterA.stream().allMatch((p) -> p.distance(brushCenter) <= 5D + 1e-6D), "Scatter points stay inside radius");

        List<Vector3d> circle = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.CIRCLE, brushCenter, 0F, 4F, 10, 2F, 42L);
        List<Vector3d> circleRotated = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.CIRCLE, brushCenter, 90F, 4F, 10, 2F, 42L);

        check(circle.size() == 10 && circle.get(0).distance(brushCenter) < 1e-6D, "Circle brush starts at center and emits requested count");
        check(circle.stream().allMatch((p) -> p.distance(brushCenter) <= 4D + 1e-6D), "Circle brush fills inside radius");
        check(circle.get(9).distance(circleRotated.get(9)) > 1e-3D, "Circle brush rotates with yaw");

        List<Vector3d> arc = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.ARC, brushCenter, 0F, 3F, 5, 2F, 42L);

        check(arc.size() == 5 && arc.stream().allMatch((p) -> Math.abs(p.distance(brushCenter) - 3D) < 1e-6D), "Arc brush places count points on radius");
        check(Math.abs(arc.get(0).distance(arc.get(4)) - 6D) < 1e-6D && Math.abs((arc.get(2).x - brushCenter.x) - 3D) < 1e-6D, "Arc brush spans 180 degrees centered on yaw");

        List<Vector3d> square = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.SQUARE, brushCenter, 0F, 3F, 4, 2F, 42L);

        check(square.size() == 4 && Math.abs((square.get(0).x - brushCenter.x) - (-3D)) < 1e-6D && Math.abs((square.get(0).z - brushCenter.z) - (-3D)) < 1e-6D, "Square brush corners trace radius square");

        List<Vector3d> spiral = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.SPIRAL, brushCenter, 0F, 4F, 9, 2F, 42L);

        check(spiral.size() == 9 && spiral.get(0).distance(brushCenter) < 1e-6D && Math.abs(spiral.get(8).distance(brushCenter) - 4D) < 1e-6D, "Spiral brush winds from center to outer radius");

        ValueGroup root = new ValueGroup("");
        ValueStableList<ValueGroup> replays = new ValueStableList<ValueGroup>("replays")
        {
            @Override
            protected ValueGroup create(String id)
            {
                ValueGroup entry = new ValueGroup(id);

                entry.add(new ValueString("name", ""));

                return entry;
            }
        };

        replays.synced();
        root.add(replays);

        BaseType before = replays.toData();
        ValueGroup added = new ValueGroup("");

        replays.add(added);

        BaseType after = replays.toData();
        UndoManager<ValueGroup> undoManager = new UndoManager<>(10);
        Set<BaseValue> synced = new HashSet<>();

        undoManager.setCallback((undo, redo) -> UIProjectUndoHandler.collectSyncedTargets(replays, synced));
        undoManager.pushUndo(new ValueChangeUndo(replays.getPath(), before, after).noMerging());
        check(replays.getList().size() == 1, "Simulated placement adds one replay entry");
        check(undoManager.undo(root) && replays.getList().isEmpty(), "Undo rolls back placed replay entries");
        check(synced.contains(replays), "Undo queues synced replays list for server sync");
    }


    private static void testPerformanceOptimizations()
    {
        /* 1. PlacementBrush.appendGrid equivalence at large radius/small spacing */
        Vector3d center = new Vector3d(5D, 64D, -3D);

        for (float yaw : new float[] {0F, 45F, 137F})
        {
            List<Vector3d> actual = CharacterPlacementMath.generateBrushPoints(CharacterPlacementMath.BrushMode.GRID, center, yaw, 32F, 6, 0.5F, 1L);
            List<Vector3d> expected = bruteForceGrid(center, yaw, 32F, 0.5F);

            check(actual.size() == expected.size() && actual.size() == PlacementBrush.MAX_BRUSH_POINTS, "Capped GRID brush emits 64 points at radius 32, spacing 0.5");

            boolean same = actual.size() == expected.size();

            for (int i = 0; i < actual.size() && same; i++)
            {
                if (actual.get(i).distance(expected.get(i)) > 1e-6D)
                {
                    same = false;
                }
            }

            check(same, "Capped GRID brush matches unbounded lattice sort at yaw=" + yaw);
        }

        /* 2. FormThumbnailCache slot dimensions & LRU allocator */
        int[] scaled = FormThumbnailCache.fitSlotDimensions(60, 68, 2, 128);
        int[] nativeFit = FormThumbnailCache.fitSlotDimensions(60, 68, 1, 128);

        check(scaled[0] <= 128 && scaled[1] == 128 && scaled[0] == 113, "fitSlotDimensions scales oversized cell proportionally to fit 128x128 tile");
        check(nativeFit[0] == 60 && nativeFit[1] == 68, "fitSlotDimensions preserves native pixels within tile size");

        FormThumbnailCache.SlotAllocator allocator = new FormThumbnailCache.SlotAllocator(3);

        check(allocator.acquire() == 0 && allocator.acquire() == 1 && allocator.acquire() == 2, "SlotAllocator hands out sequential slots");
        check(allocator.acquire() == -1, "SlotAllocator returns -1 when full");
        allocator.release(1);
        check(allocator.acquire() == 1, "SlotAllocator reuses released slot");
        allocator.reset();
        check(allocator.acquire() == 0, "SlotAllocator resets cleanly");

        /* 3. Pixels.fromSize (memCalloc) & row-major Pixels.draw */
        Pixels canvas = Pixels.fromSize(4, 4);
        Pixels overlay = Pixels.fromSize(2, 2);

        try
        {
            check(canvas.getColor(2, 2).a == 0F, "Pixels.fromSize initializes buffer to zeroed transparent pixels");

            overlay.setColor(0, 0, new Color(1F, 0F, 0F, 1F));
            overlay.setColor(1, 0, new Color(0F, 1F, 0F, 0.5F));
            canvas.setColor(1, 1, new Color(0F, 0F, 1F, 1F));
            canvas.draw(overlay, 0, 1, 1F);

            Color opaqueHit = canvas.getColor(0, 1).copy();
            Color blendedHit = canvas.getColor(1, 1).copy();

            check(Math.abs(opaqueHit.r - 1F) < 0.02F && Math.abs(opaqueHit.a - 1F) < 0.02F, "Row-major Pixels.draw writes opaque source pixel");
            check(Math.abs(blendedHit.g - 0.5F) < 0.03F && Math.abs(blendedHit.b - 0.5F) < 0.03F && Math.abs(blendedHit.a - 1F) < 0.02F, "Row-major Pixels.draw alpha-blends semi-transparent source over destination");
        }
        finally
        {
            canvas.delete();
            overlay.delete();
        }

        /* 4. TextureLayer dirty-rect tracking */
        TextureLayer layer = new TextureLayer("dirty", null);

        check(!layer.hasDirtyRect(), "Fresh TextureLayer has no dirty rect");
        layer.markDirtyPixel(3, 5);
        layer.markDirtyPixel(10, 2);
        layer.markDirtyRect(-4, 0, 40, 20);

        int[] bounds = layer.getDirtyBounds(32, 32);

        check(bounds != null && bounds[0] == 0 && bounds[1] == 0 && bounds[2] == 31 && bounds[3] == 20, "TextureLayer dirty bounds union and clamp to texture dimensions");
        layer.clearDirtyRect();
        check(!layer.hasDirtyRect(), "clearDirtyRect resets dirty state");

        /* 5. UIPixelsEditor precomputed brush kernel */
        float[] circleKernel = UIPixelsEditor.buildBrushKernel(7, TextureStrokeShape.CIRCLE, 0.5F);
        float[] hardCircleKernel = UIPixelsEditor.buildBrushKernel(5, TextureStrokeShape.CIRCLE, 0F);
        float[] squareKernel = UIPixelsEditor.buildBrushKernel(5, TextureStrokeShape.SQUARE, 0F);

        check(circleKernel.length == 49 && Math.abs(circleKernel[24] - 1F) < 1e-6F && circleKernel[0] == 0F, "Soft 7x7 circle brush kernel has full center and zero corner");
        check(hardCircleKernel[12] == 1F && hardCircleKernel[0] == 0F, "Hard 5x5 circle brush kernel has full center and zero corner");
        check(Math.abs(circleKernel[1] - circleKernel[5]) < 1e-6F && Math.abs(circleKernel[7] - circleKernel[35]) < 1e-6F, "Soft circle brush kernel is symmetric");
        check(squareKernel[0] == 1F && squareKernel[24] == 1F, "Hard square brush kernel fills full 5x5 block");

        /* 6. Persistent disk thumbnail cache helpers */
        String h1 = FormThumbnailCache.hashKey("sample_form|128x128");
        String h2 = FormThumbnailCache.hashKey("sample_form|128x128");
        String h3 = FormThumbnailCache.hashKey("sample_form_edited|128x128");

        check(h1.length() == 24 && h1.equals(h2) && !h1.equals(h3), "hashKey produces deterministic 24-char hex keys");

        java.nio.ByteBuffer flipBuf = java.nio.ByteBuffer.allocate(16);

        flipBuf.put(new byte[] {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16});
        FormThumbnailCache.flipRows(flipBuf, 4, 4);
        check(flipBuf.get(0) == 13 && flipBuf.get(4) == 9 && flipBuf.get(8) == 5 && flipBuf.get(12) == 1, "flipRows reverses image scanlines vertically");

        try
        {
            java.nio.file.Path tempDir = Files.createTempDirectory("bbs-thumb-cache-");
            File dir = tempDir.toFile();
            File pngA = new File(dir, "a.png");
            File pngB = new File(dir, "b.png");
            File tmpC = new File(dir, "c.png.tmp");
            File keep = new File(dir, "keep.txt");

            Files.write(pngA.toPath(), new byte[] {1, 2, 3, 4});
            Files.write(pngB.toPath(), new byte[] {5, 6});
            Files.write(tmpC.toPath(), new byte[] {7});
            Files.write(keep.toPath(), new byte[] {8});

            FormThumbnailCache.CacheStats beforeClear = FormThumbnailCache.inspectCacheDirectory(dir);

            check(beforeClear.count == 2 && beforeClear.bytes == 6L, "inspectCacheDirectory counts PNG cache files and bytes");
            check(FormThumbnailCache.clearCacheDirectory(dir), "clearCacheDirectory deletes cached thumbnails");

            FormThumbnailCache.CacheStats afterClear = FormThumbnailCache.inspectCacheDirectory(dir);

            check(afterClear.count == 0 && afterClear.bytes == 0L && !tmpC.exists() && keep.exists(), "clearCacheDirectory removes .png/.tmp files without touching unrelated files");

            keep.delete();
            dir.delete();
        }
        catch (Exception e)
        {
            check(false, "Disk thumbnail cache temp directory check failed: " + e.getMessage());
        }

        /* 7. LinkIndex targeted invalidation & content key deduplication */
        FormThumbnailCache.LinkIndex linkIndex = new FormThumbnailCache.LinkIndex();
        Link linkA = Link.assets("textures/a.png");
        Link linkB = Link.assets("textures/b.png");
        Link linkC = Link.assets("textures/c.png");
        Set<Link> sharedLinks = new HashSet<>();
        Set<Link> otherLinks = new HashSet<>();

        sharedLinks.add(linkA);
        sharedLinks.add(linkB);
        otherLinks.add(linkC);

        String sharedKey = FormThumbnailCache.hashKey("identical_form|128x128") + "_64x64";
        String duplicateKey = FormThumbnailCache.hashKey("identical_form|128x128") + "_64x64";
        String unrelatedKey = FormThumbnailCache.hashKey("other_form|128x128") + "_64x64";

        check(sharedKey.equals(duplicateKey), "Identical form content maps to one shared cache key");

        linkIndex.register(sharedKey, sharedLinks);
        linkIndex.register(duplicateKey, sharedLinks);
        linkIndex.register(unrelatedKey, otherLinks);
        check(linkIndex.size() == 2, "Registering duplicate diskKey deduplicates LinkIndex entry");

        Set<String> invalidated = linkIndex.removeLink(linkA);

        check(invalidated.contains(sharedKey) && !invalidated.contains(unrelatedKey), "invalidateLink removes only keys referencing the updated link");
        check(!linkIndex.containsKey(sharedKey) && linkIndex.containsKey(unrelatedKey), "Unrelated thumbnail key survives targeted link invalidation");
        check(linkIndex.removeLink(linkB).isEmpty(), "Removing linkA cleans up sibling reverse references for the evicted key");

        /* 8. Empty/transparent pixel and error-texture disk persistence guards */
        ByteBuffer emptyRgba = ByteBuffer.allocate(16);
        ByteBuffer visibleRgba = ByteBuffer.allocate(16);

        emptyRgba.put(new byte[]
        {
            (byte) 255, (byte) 255, (byte) 255, 0,
            0, 0, 0, 0,
            12, 34, 56, 0,
            90, 90, 90, 0
        });
        emptyRgba.rewind();

        visibleRgba.put(new byte[]
        {
            0, 0, 0, 0,
            (byte) 200, 100, 50, (byte) 255,
            0, 0, 0, 0,
            0, 0, 0, 0
        });
        visibleRgba.rewind();

        check(!FormThumbnailCache.hasVisiblePixels(emptyRgba, 4), "Fully transparent RGBA buffer is detected as empty");
        check(FormThumbnailCache.hasVisiblePixels(visibleRgba, 4), "RGBA buffer with non-zero alpha is detected as visible");
        check(!FormThumbnailCache.hasVisiblePixels(null, 4), "Null buffer is rejected as empty");
        check(!FormThumbnailCache.hasVisiblePixels(visibleRgba, 8), "Truncated buffer is rejected as empty");
        check(!FormThumbnailCache.shouldPersistCapture(false, emptyRgba, 4), "Empty capture must not be persisted to disk");
        check(!FormThumbnailCache.shouldPersistCapture(true, visibleRgba, 4), "Error-texture capture must not be persisted to disk");
        check(FormThumbnailCache.shouldPersistCapture(false, visibleRgba, 4), "Valid non-empty capture is persisted to disk");
        check(emptyRgba.position() == 0 && visibleRgba.position() == 0, "hasVisiblePixels does not mutate buffer position");
    }


    private static List<Vector3d> bruteForceGrid(Vector3d center, float yawDeg, float radius, float spacing)
    {
        int steps = (int) Math.floor(radius / spacing);
        List<int[]> cells = new ArrayList<>();

        for (int gx = -steps; gx <= steps; gx++)
        {
            for (int gz = -steps; gz <= steps; gz++)
            {
                cells.add(new int[] {gx, gz});
            }
        }

        cells.sort((a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));

        double yawRad = Math.toRadians(yawDeg);
        double cos = Math.cos(yawRad);
        double sin = Math.sin(yawRad);
        int limit = Math.min(cells.size(), PlacementBrush.MAX_BRUSH_POINTS);
        List<Vector3d> points = new ArrayList<>(limit);

        for (int i = 0; i < limit; i++)
        {
            int[] c = cells.get(i);
            double lx = c[0] * spacing;
            double lz = c[1] * spacing;

            points.add(new Vector3d(center.x + lx * cos - lz * sin, center.y, center.z + lx * sin + lz * cos));
        }

        return points;
    }


    private static void testReplayMultiTransform()
    {
        /* 1. Centroid computation */
        Vector3d emptyCentroid = CharacterMultiTransform.computeCentroid(List.of());

        check(emptyCentroid.lengthSquared() < 1e-9D, "computeCentroid returns origin for empty list");

        Vector3d centroid = CharacterMultiTransform.computeCentroid(List.of(
            new Vector3d(-2D, 4D, 6D),
            new Vector3d(6D, 8D, -2D)
        ));

        check(Math.abs(centroid.x - 2D) < 1e-6D && Math.abs(centroid.y - 6D) < 1e-6D && Math.abs(centroid.z - 2D) < 1e-6D,
            "computeCentroid averages positions across negative and positive coordinates");

        /* 2. Y-axis orbit rotation around pivot matching Minecraft rotateY(-yaw) */
        Vector3d pivot = new Vector3d(10D, 5D, 10D);
        Vector3d south = new Vector3d(10D, 7D, 12D);
        Vector3d rot90 = CharacterMultiTransform.rotateAroundPivot(south, pivot, 90D);
        Vector3d rotNeg90 = CharacterMultiTransform.rotateAroundPivot(south, pivot, -90D);
        Vector3d rot180 = CharacterMultiTransform.rotateAroundPivot(south, pivot, 180D);
        Vector3d rot360 = CharacterMultiTransform.rotateAroundPivot(south, pivot, 360D);

        check(Math.abs(rot90.x - 8D) < 1e-6D && Math.abs(rot90.y - 7D) < 1e-6D && Math.abs(rot90.z - 10D) < 1e-6D,
            "rotateAroundPivot +90 deg swings +Z toward -X while preserving Y");
        check(Math.abs(rotNeg90.x - 12D) < 1e-6D && Math.abs(rotNeg90.z - 10D) < 1e-6D,
            "rotateAroundPivot -90 deg swings +Z toward +X");
        check(Math.abs(rot180.x - 10D) < 1e-6D && Math.abs(rot180.z - 8D) < 1e-6D,
            "rotateAroundPivot 180 deg mirrors across pivot");
        check(rot360.distance(south) < 1e-6D, "rotateAroundPivot 360 deg returns original position");

        /* 3. Move group at current tick preserves relative formation and per-replay ticks */
        CharacterKeyframes r1 = new CharacterKeyframes("r1");
        CharacterKeyframes r2 = new CharacterKeyframes("r2");

        CharacterMultiTransform.moveGroupKeyframesAtTick(
            List.of(r1, r2),
            List.of(new Vector3d(0D, 0D, 0D), new Vector3d(4D, 2D, 0D)),
            new Vector3d(10D, 5D, 6D),
            new float[] {15F, 5F}
        );

        check(Math.abs(r1.x.interpolate(15F) - 8D) < 1e-6D
            && Math.abs(r1.y.interpolate(15F) - 4D) < 1e-6D
            && Math.abs(r1.z.interpolate(15F) - 6D) < 1e-6D,
            "moveGroupKeyframesAtTick shifts first replay relative to centroid");
        check(Math.abs(r2.x.interpolate(5F) - 12D) < 1e-6D
            && Math.abs(r2.y.interpolate(5F) - 6D) < 1e-6D
            && Math.abs(r2.z.interpolate(5F) - 6D) < 1e-6D,
            "moveGroupKeyframesAtTick writes second replay at its wrapped tick while preserving offset");

        /* 4. Shift all keyframes moves multi-keyframe animation paths and static replays */
        CharacterKeyframes animated = new CharacterKeyframes("animated");

        animated.x.insert(0F, 1D);
        animated.x.insert(20F, 5D);
        animated.y.insert(0F, 2D);
        animated.z.insert(0F, 3D);
        animated.z.insert(20F, -1D);

        CharacterKeyframes staticReplay = new CharacterKeyframes("static");

        CharacterMultiTransform.shiftPositionKeyframes(animated, 10D, -2D, 4D, 5F);
        CharacterMultiTransform.shiftPositionKeyframes(staticReplay, 10D, -2D, 4D, 5F);

        check(Math.abs(animated.x.interpolate(0F) - 11D) < 1e-6D
            && Math.abs(animated.x.interpolate(20F) - 15D) < 1e-6D
            && Math.abs(animated.y.interpolate(0F) - 0D) < 1e-6D
            && Math.abs(animated.z.interpolate(20F) - 3D) < 1e-6D,
            "shiftPositionKeyframes shifts every x/y/z keyframe across the animation");
        check(Math.abs(staticReplay.x.interpolate(5F) - 10D) < 1e-6D
            && Math.abs(staticReplay.y.interpolate(5F) + 2D) < 1e-6D
            && Math.abs(staticReplay.z.interpolate(5F) - 4D) < 1e-6D,
            "shiftPositionKeyframes inserts fallback keyframe when a replay has empty channels");

        /* 5. Per-replay value notifications merge into one CompoundUndo across drag frames */
        ValueGroup root = new ValueGroup("film");
        ValueGroup replays = new ValueGroup("replays");
        ValueGroup a = new ValueGroup("a");
        ValueGroup b = new ValueGroup("b");
        ValueGroup untouched = new ValueGroup("untouched");
        ValueFloat ax = new ValueFloat("x", 1F);
        ValueFloat bx = new ValueFloat("x", 5F);
        ValueFloat ux = new ValueFloat("x", 99F);

        a.add(ax);
        b.add(bx);
        untouched.add(ux);
        replays.add(a);
        replays.add(b);
        replays.add(untouched);
        root.add(replays);

        UIFormUndoHandler undoHandler = new UIFormUndoHandler(new UIElement());

        /* Frame 1 of drag */
        undoHandler.handlePreValues(a, 0);
        undoHandler.handlePreValues(b, 0);
        ax.set(3F);
        bx.set(7F);
        undoHandler.submitUndo();

        /* Frame 2 of drag (should merge into same CompoundUndo) */
        undoHandler.handlePreValues(a, 0);
        undoHandler.handlePreValues(b, 0);
        ax.set(6F);
        bx.set(10F);
        undoHandler.submitUndo();

        check(undoHandler.getUndoManager().getTotalUndos() == 1,
            "consecutive multi-replay drag frames merge into a single CompoundUndo");

        undoHandler.getUndoManager().undo(root);

        check(Math.abs(ax.get() - 1F) < 1e-6F
            && Math.abs(bx.get() - 5F) < 1e-6F
            && Math.abs(ux.get() - 99F) < 1e-6F,
            "single undo restores all dragged replays to their pre-drag positions");
    }


    private static void testReplayViewportMarquee()
    {
        Area viewport = new Area(100, 50, 800, 600);
        Matrix4f projection = new Matrix4f().perspective((float) Math.toRadians(60D), 800F / 600F, 0.1F, 100F);
        Matrix4f view = new Matrix4f().identity();
        Matrix4f viewProj = new Matrix4f(projection).mul(view);

        Area centerBand = new Area(450, 300, 100, 100);
        Area leftBand = new Area(110, 250, 120, 150);

        check(CharacterViewportMarquee.intersectsBox(viewProj, viewport, centerBand, -0.3D, -0.5D, -5.3D, 0.3D, 0.5D, -4.7D),
            "replay centered in front of camera intersects center marquee band");
        check(!CharacterViewportMarquee.intersectsBox(viewProj, viewport, leftBand, -0.3D, -0.5D, -5.3D, 0.3D, 0.5D, -4.7D),
            "replay centered in front of camera does not intersect far-left marquee band");
        check(!CharacterViewportMarquee.intersectsBox(viewProj, viewport, centerBand, -0.3D, -0.5D, 4.7D, 0.3D, 0.5D, 5.3D),
            "replay behind camera never intersects marquee band");

        Object a = new Object();
        Object b = new Object();
        Object c = new Object();
        List<Object> replaced = CharacterViewportMarquee.mergeSelection(List.of(a), List.of(b, c), false);
        List<Object> added = CharacterViewportMarquee.mergeSelection(List.of(a, b), List.of(b, c), true);

        check(replaced.size() == 2 && replaced.get(0) == b && replaced.get(1) == c,
            "non-additive marquee replaces selection with boxed replays");
        check(added.size() == 3 && added.get(0) == a && added.get(1) == b && added.get(2) == c,
            "additive marquee preserves base selection and appends new replays without duplicates");
    }


    private static void testCensorForm()
    {
        CensorForm censor = new CensorForm();

        check(censor.mode.get() == CensorForm.MODE_PIXELATE, "CensorForm defaults to pixelate mode");
        check(censor.shape.get() == CensorForm.SHAPE_RECT, "CensorForm defaults to rectangle shape");
        check(censor.billboard.get(), "CensorForm defaults to billboard enabled");
        check(!censor.alwaysOnTop.get(), "CensorForm defaults to alwaysOnTop disabled");
        check(Math.abs(censor.cameraOffset.get() - 0.5F) < 1E-5F, "CensorForm defaults to 0.5 cameraOffset");

        censor.mode.set(CensorForm.MODE_TEXTURE);
        censor.shape.set(CensorForm.SHAPE_CIRCLE);
        censor.strength.set(24F);
        censor.texture.set(Link.bbs("textures/censor.png"));
        censor.alwaysOnTop.set(true);
        censor.cameraOffset.set(0.25F);

        check(censor.mode.get() == CensorForm.MODE_TEXTURE, "CensorForm updates mode to texture");
        check(censor.shape.get() == CensorForm.SHAPE_CIRCLE, "CensorForm updates shape to circle");
        check(Math.abs(censor.strength.get() - 24F) < 1E-5F, "CensorForm updates strength");
        check(Link.bbs("textures/censor.png").equals(censor.texture.get()), "CensorForm updates custom texture link");
        check(censor.alwaysOnTop.get(), "CensorForm updates alwaysOnTop");
        check(Math.abs(censor.cameraOffset.get() - 0.25F) < 1E-5F, "CensorForm updates cameraOffset");
    }


    private static void testTabListClose()
    {
        String[] openId = new String[] {null};
        int[] saveCount = new int[] {0};
        IUITabsHost host = new IUITabsHost()
        {
            @Override
            public void openTab(String id)
            {
                openId[0] = id;
            }

            @Override
            public String getOpenId()
            {
                return openId[0];
            }

            @Override
            public void saveOpen()
            {
                saveCount[0] += 1;
            }

            @Override
            public IKey getNewTabLabel()
            {
                return IKey.raw("New");
            }

            @Override
            public Icon getTabIcon(String id)
            {
                return Icons.FILM;
            }
        };

        UITabList tabs = new UITabList(host);

        tabs.pick("film_a");
        tabs.addTab();
        tabs.pick("film_b");
        tabs.addTab();
        tabs.pick("film_c");

        /* Closing active last tab must close film_c and open film_b without overwriting film_b */
        tabs.closeTab(2);

        check(tabs.getTabCount() == 2, "Closing active last tab leaves 2 tabs");
        check(tabs.getCurrentTab() == 1, "Closing active last tab activates previous tab");
        check("film_b".equals(openId[0]), "Closing active last tab opens film_b");
        check("film_a".equals(tabs.get(0).dataId) && "film_b".equals(tabs.get(1).dataId),
            "Closing active last tab preserves film_a and film_b intact");

        /* Add film_c back, select middle tab film_b, close film_b -> must open film_a and keep film_c */
        tabs.addTab();
        tabs.pick("film_c");
        tabs.switchTab(1);
        tabs.closeTab(1);

        check(tabs.getTabCount() == 2, "Closing active middle tab leaves 2 tabs");
        check(tabs.getCurrentTab() == 0, "Closing active middle tab activates tab 0");
        check("film_a".equals(openId[0]), "Closing active middle tab opens film_a");
        check("film_a".equals(tabs.get(0).dataId) && "film_c".equals(tabs.get(1).dataId),
            "Closing active middle tab keeps film_a and film_c");

        /* Closing active first tab opens film_c */
        tabs.closeTab(0);

        check(tabs.getTabCount() == 1 && tabs.getCurrentTab() == 0, "Closing active first tab leaves 1 active tab");
        check("film_c".equals(openId[0]) && "film_c".equals(tabs.get(0).dataId),
            "Closing active first tab opens film_c without corruption");

        /* Closing inactive tab before current keeps current film active */
        tabs.addTab();
        tabs.pick("film_d");
        tabs.closeTab(0);

        check(tabs.getTabCount() == 1 && tabs.getCurrentTab() == 0, "Closing inactive left tab shifts current to 0");
        check("film_d".equals(openId[0]) && "film_d".equals(tabs.get(0).dataId),
            "Closing inactive left tab preserves active film_d");

        /* Closing the only remaining tab empties it */
        tabs.closeTab(0);

        check(tabs.getTabCount() == 1 && openId[0] == null && tabs.get(0).dataId == null,
            "Closing the last remaining tab empties it");
        check(saveCount[0] > 0, "Tab switches and closes flush open document via saveOpen");
    }


    private static void testTabListOpenOrFocusAndMany()
    {
        String[] openId = new String[] {null};
        int[] saveCount = new int[] {0};
        List<String> openCalls = new ArrayList<>();
        IUITabsHost host = new IUITabsHost()
        {
            @Override
            public void openTab(String id)
            {
                openId[0] = id;
                openCalls.add(id);
            }

            @Override
            public String getOpenId()
            {
                return openId[0];
            }

            @Override
            public void saveOpen()
            {
                saveCount[0] += 1;
            }

            @Override
            public IKey getNewTabLabel()
            {
                return IKey.raw("New");
            }

            @Override
            public Icon getTabIcon(String id)
            {
                return Icons.FILM;
            }
        };

        UITabList tabs = new UITabList(host);

        tabs.openOrFocus("alpha", false);
        check(tabs.getTabCount() == 1 && "alpha".equals(openId[0]), "openOrFocus replaces empty initial tab");

        openCalls.clear();
        tabs.openOrFocus("beta", true);
        check(tabs.getTabCount() == 2 && tabs.getCurrentTab() == 1 && "beta".equals(openId[0]), "openOrFocus newTab appends beta");
        check(openCalls.size() == 1 && "beta".equals(openCalls.get(0)), "openOrFocus newTab opens beta directly without flashing null");

        /* Focusing existing tab must not duplicate it. */
        tabs.openOrFocus("alpha", true);
        check(tabs.getTabCount() == 2 && tabs.getCurrentTab() == 0 && "alpha".equals(openId[0]), "openOrFocus deduplicates existing alpha");

        /* openMany preserves order, deduplicates, skips intermediate loads, and focuses activeId. */
        openCalls.clear();
        int savesBefore = saveCount[0];
        int active = tabs.openMany(Arrays.asList("beta", "gamma", "gamma", "delta"), "gamma", false);

        check(active == 2, "openMany returns index of activeId gamma");
        check(tabs.getTabIds().equals(Arrays.asList("alpha", "beta", "gamma", "delta")), "openMany appends deduplicated tabs without duplicating beta");
        check("gamma".equals(openId[0]), "openMany opens requested activeId");
        check(openCalls.size() == 1 && "gamma".equals(openCalls.get(0)), "openMany loads only the target active tab");
        check(saveCount[0] == savesBefore + 1, "openMany flushes active tab once via saveOpen");

        /* replaceTabs replaces existing tabs and defaults focus to first id when activeId is null. */
        openCalls.clear();
        int replacedActive = tabs.openMany(Arrays.asList("shot_1", "shot_2", "shot_1"), null, true);

        check(replacedActive == 0, "openMany replaceTabs focuses first id by default");
        check(tabs.getTabIds().equals(Arrays.asList("shot_1", "shot_2")), "openMany replaceTabs removes old tabs and deduplicates");
        check("shot_1".equals(openId[0]) && openCalls.size() == 1, "openMany replaceTabs opens shot_1 once");
        check(tabs.findTabById("shot_2") == 1 && tabs.findTabById("missing") == -1, "findTabById locates open tab or returns -1");
    }


    private static void testAudioStaleOwnerEviction()
    {
        Object clipA = new Object();
        Object clipB = new Object();
        Object clipC = new Object();

        Set<Object> previous = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<Object> current = Collections.newSetFromMap(new IdentityHashMap<>());

        previous.add(clipA);
        previous.add(clipB);
        current.add(clipB);
        current.add(clipC);

        List<Object> stale = AudioClientClip.collectStaleOwners(previous, current);

        check(stale.size() == 1 && stale.get(0) == clipA, "Evicts disabled/removed audio owner clipA immediately");
        check(!previous.contains(clipA) && previous.contains(clipB), "Removes stale owner and retains active owner clipB");

        /* Clearing all active clips evicts remaining owners. */
        List<Object> remainingStale = AudioClientClip.collectStaleOwners(previous, Collections.emptySet());

        check(remainingStale.size() == 1 && remainingStale.get(0) == clipB, "Evicts remaining owner clipB when playback map empties");
        check(previous.isEmpty(), "Previous owners set is empty after evicting all clips");
    }


    private static void testMotionPathExportHide()
    {
        check(!UIProjectController.shouldRenderMotionPath(true, false, true, false, false), "Motion path must hide during video export (BBSRendering.isRecording)");
        check(!UIProjectController.shouldRenderMotionPath(true, false, false, true, false), "Motion path must hide during Iris shadow pass");
        check(!UIProjectController.shouldRenderMotionPath(true, true, false, false, false), "Motion path must hide during actor recording");
        check(!UIProjectController.shouldRenderMotionPath(true, false, false, false, true), "Motion path must hide when viewport is covered");
        check(!UIProjectController.shouldRenderMotionPath(false, false, false, false, false), "Motion path must hide when disabled");
        check(UIProjectController.shouldRenderMotionPath(true, false, false, false, false), "Motion path should render in normal editor preview");
    }



    private static void testBBSClipboardAndCrossFilmPaste()
    {
        BBSClipboard.clear();

        /* Deep-copy isolation and multi-MB payload round-trip. */
        MapType large = new MapType();
        String bigPayload = "A".repeat(2 * 1024 * 1024);

        large.putString("payload", bigPayload);
        large.putString("label", "original");
        BBSClipboard.put("_TestLarge", large);

        large.putString("label", "mutated-source");

        MapType fetched = BBSClipboard.get("_TestLarge");

        check(fetched != null && fetched.getString("payload").length() == 2 * 1024 * 1024, "BBSClipboard preserves multi-MB payload without truncation");
        check(fetched != null && "original".equals(fetched.getString("label")), "BBSClipboard deep-copies on put so source mutation is isolated");

        fetched.putString("label", "mutated-fetched");

        check("original".equals(BBSClipboard.get("_TestLarge").getString("label")), "BBSClipboard deep-copies on get so caller mutation is isolated");

        /* Camera vs Action clip clipboard tag isolation + legacy fallback. */
        MapType cameraData = new MapType();
        MapType actionData = new MapType();

        cameraData.putString("kind", "camera");
        actionData.putString("kind", "action");
        BBSClipboard.put(UIClips.CLIPBOARD_CAMERA, cameraData);
        BBSClipboard.put(UIClips.CLIPBOARD_ACTION, actionData);

        check("camera".equals(BBSClipboard.getAny(UIClips.CLIPBOARD_CAMERA, UIClips.CLIPBOARD_LEGACY).getString("kind")), "Camera clipboard tag reads camera payload");
        check("action".equals(BBSClipboard.getAny(UIClips.CLIPBOARD_ACTION, UIClips.CLIPBOARD_LEGACY).getString("kind")), "Action clipboard tag reads action payload");

        BBSClipboard.clear();

        MapType legacyData = new MapType();

        legacyData.putString("kind", "legacy");
        BBSClipboard.put(UIClips.CLIPBOARD_LEGACY, legacyData);

        check("legacy".equals(BBSClipboard.getAny(UIClips.CLIPBOARD_CAMERA, UIClips.CLIPBOARD_LEGACY).getString("kind")), "Legacy _CopyClips fallback works when new tag is empty");

        /* Replay ID regeneration and out-of-range follow target cleanup on paste. */
        Characters replays = new Characters("replays", new ClipFactory());
        Character original = replays.addReplay();
        String originalId = original.getId();
        MapType serialized = original.toData().asMap();

        serialized.putString("id", originalId);
        serialized.putInt("xavin_follow_target", 5);
        serialized.putBool("xavin_follow_enabled", true);

        Character pasted = replays.addReplay();
        BaseType cleaned = UICharacterList.stripReplayIdForPaste(serialized);

        BaseValue.edit(pasted, (r) -> r.fromData(cleaned));
        UICharacterList.sanitizeFollowTargetAfterPaste(pasted, replays.getList().size());

        check(!originalId.equals(pasted.getId()), "Pasted replay receives a fresh unique stable ID instead of colliding");
        check(serialized.has("id"), "stripReplayIdForPaste does not mutate the caller's map");
        check(((ValueInt) pasted.get("xavin_follow_target")).get() == -1, "Out-of-range follow target is cleared to -1 after paste");
        check(!((ValueBoolean) pasted.get("xavin_follow_enabled")).get(), "Follow enabled flag is cleared when target is out of range");

        BBSClipboard.clear();
    }


    private static void testPreviewTransitionAlignment()
    {
        check(ProjectEditorController.resolvePreviewTransition(false, false, true, 0.75F, 0.6F, 0F) == 0F, "Stopped preview with Freeze when paused OFF stays at 0F instead of leaking raw tickDelta");
        check(ProjectEditorController.resolvePreviewTransition(false, false, false, 0.75F, 0.6F, 0F) == 0F, "Stopped preview with Freeze when paused ON stays at 0F");
        check(ProjectEditorController.resolvePreviewTransition(false, false, true, 0.4F, 0.8F, 0.25F) == 0.25F, "Stopped preview preserves paused fractional cursor");
        check(ProjectEditorController.resolvePreviewTransition(false, true, true, 0.65F, 0.8F, 0F) == 0.65F, "Running playback uses runner transition");
        check(ProjectEditorController.resolvePreviewTransition(false, true, false, 0.65F, 0.8F, 0F) == 0F, "Running timeline blocked by overlay stays frozen");
        check(ProjectEditorController.resolvePreviewTransition(true, false, true, 0.65F, 0.42F, 0F) == 0.42F, "Controlled current actor keeps raw transition while stopped");
        check(ProjectEditorController.resolvePreviewTransition(true, true, true, 0.65F, 0.42F, 0F) == 0.65F, "Controlled current actor uses runner transition while playing");
    }


    private static void testFormThumbnailAutoInvalidation() throws Exception
    {
        ModelForm form = new ModelForm();
        int initial = form.getMutationVersion();

        form.visible.set(false);
        check(form.getMutationVersion() > initial, "Editing a Form property bumps mutationVersion");

        int afterProp = form.getMutationVersion();
        BodyPart part = allocateBodyPart("hat");

        form.parts.addBodyPart(part);
        check(form.getMutationVersion() > afterProp, "Adding a BodyPart bumps root Form mutationVersion");

        int afterAdd = form.getMutationVersion();
        ModelForm nested = new ModelForm();

        part.setForm(nested);
        check(form.getMutationVersion() > afterAdd, "Setting a BodyPart form bumps root Form mutationVersion");

        int afterPartSet = form.getMutationVersion();

        nested.uiScale.set(2F);
        check(form.getMutationVersion() > afterPartSet, "Editing a nested BodyPart form bumps root Form mutationVersion");

        int afterNestedEdit = form.getMutationVersion();

        form.parts.moveBodyPart(part, 0);
        check(form.getMutationVersion() > afterNestedEdit, "Moving a BodyPart bumps root Form mutationVersion");

        int afterMove = form.getMutationVersion();

        form.parts.removeBodyPart(part);
        check(form.getMutationVersion() > afterMove, "Removing a BodyPart bumps root Form mutationVersion");

        int beforeStates = form.getMutationVersion();
        int poseBeforeStates = form.getPoseVersion();
        AnimationState state = new AnimationState("idle");

        form.playState(state);
        form.applyStates(0F);
        form.unapplyStates();
        check(form.getPoseVersion() > poseBeforeStates, "applyStates/unapplyStates still bumps poseVersion");
        check(form.getMutationVersion() == beforeStates, "applyStates/unapplyStates does NOT bump mutationVersion");

        int beforeCopy = form.getMutationVersion();
        ModelForm other = new ModelForm();

        other.uiScale.set(3F);
        form.copy(other);
        check(form.getMutationVersion() > beforeCopy, "Form.copy bumps mutationVersion");

        int beforeFromData = form.getMutationVersion();

        form.fromData(new MapType());
        check(form.getMutationVersion() > beforeFromData, "Form.fromData bumps mutationVersion");

        check(FormThumbnailCache.isCacheStateValid(64, 64, 1L, 5, 64, 64, 1L, 5), "Matching thumbnail cache state is valid");
        check(!FormThumbnailCache.isCacheStateValid(64, 64, 1L, 5, 64, 64, 1L, 6), "Mutated formVersion invalidates cached thumbnail state");
        check(!FormThumbnailCache.isCacheStateValid(64, 64, 1L, 5, 128, 64, 1L, 5), "Changed texW invalidates cached thumbnail state");
        check(!FormThumbnailCache.isCacheStateValid(64, 64, 1L, 5, 64, 64, 2L, 5), "Changed globalVersion invalidates cached thumbnail state");
        check(FormThumbnailCache.isResolvedVersionCurrent(7, 7), "Current resolved version is accepted");
        check(!FormThumbnailCache.isResolvedVersionCurrent(6, 7), "Stale async resolved version is rejected");
    }


    private static BodyPart allocateBodyPart(String id) throws Exception
    {
        java.lang.reflect.Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");

        unsafeField.setAccessible(true);

        Unsafe unsafe = (Unsafe) unsafeField.get(null);
        BodyPart part = (BodyPart) unsafe.allocateInstance(BodyPart.class);

        java.lang.reflect.Field idField = BaseValue.class.getDeclaredField("id");

        idField.setAccessible(true);
        idField.set(part, id);

        java.lang.reflect.Field childrenField = ValueGroup.class.getDeclaredField("children");

        childrenField.setAccessible(true);
        childrenField.set(part, new java.util.LinkedHashMap<>());

        return part;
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
}
