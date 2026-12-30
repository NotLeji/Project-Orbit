package mchorse.bbs_mod;

import mchorse.bbs_mod.api.client.editor.TrackCategories;
import mchorse.bbs_mod.api.client.events.RegisterTrackCategoriesEvent;

import mchorse.bbs_mod.api.client.events.RegisterProjectToolsEvent;
import mchorse.bbs_mod.api.client.events.RegisterFormPanelsEvent;
import mchorse.bbs_mod.api.client.events.RegisterCharacterActionsEvent;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.audio.MinecraftSoundCapture;
import mchorse.bbs_mod.audio.SoundManager;
import mchorse.bbs_mod.blocks.ModelBlock;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.clips.misc.AudioClientClip;
import mchorse.bbs_mod.camera.clips.misc.CurveClientClip;
import mchorse.bbs_mod.camera.clips.misc.TrackerClientClip;
import mchorse.bbs_mod.camera.clips.misc.VideoClientClip;
import mchorse.bbs_mod.fonts.FontManager;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpHarnessInstaller;
import mchorse.bbs_mod.mcp.McpManager;
import mchorse.bbs_mod.mcp.tools.BbsClientTools;
import mchorse.bbs_mod.mcp.tools.McpAiVisionTools;
import mchorse.bbs_mod.mcp.tools.McpAiWorkspaceTools;
import mchorse.bbs_mod.mcp.tools.MinecraftClientTools;
import mchorse.bbs_mod.mcp.ui.McpHudBadge;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import mchorse.bbs_mod.mcp.workspace.McpWorkspace;
import mchorse.bbs_mod.video.VideoManager;
import mchorse.bbs_mod.video.EncoderProbe;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.PreviewSnap;
import mchorse.bbs_mod.client.ChromaSkyBillboard;
import mchorse.bbs_mod.pov.camera.PovBlockOutlineRenderer;
import mchorse.bbs_mod.pov.camera.PovHeadLookEvaluator;
import mchorse.bbs_mod.pov.camera.PovPlaybackInput;
import mchorse.bbs_mod.client.NightVision;
import mchorse.bbs_mod.client.renderer.LivePlayerItemUse;
import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;
import mchorse.bbs_mod.client.renderer.ThirdPersonItemUse;
import mchorse.bbs_mod.cubic.animation.ItemUsePose;
import mchorse.bbs_mod.client.renderer.entity.ActorEntityRenderer;
import mchorse.bbs_mod.client.renderer.entity.GunProjectileEntityRenderer;
import mchorse.bbs_mod.client.renderer.item.GunItemRenderer;
import mchorse.bbs_mod.client.renderer.item.ModelBlockItemRenderer;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.cubic.model.ModelSetupQueue;
import mchorse.bbs_mod.graphics.texture.TextureUploadQueue;
import mchorse.bbs_mod.utils.BBSExecutors;
import mchorse.bbs_mod.utils.resources.MultiLinkThread;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.api.client.events.RegisterClientSettingsEvent;
import mchorse.bbs_mod.api.client.events.RegisterClipPanelsEvent;
import mchorse.bbs_mod.api.client.events.RegisterClipRenderersEvent;
import mchorse.bbs_mod.api.client.events.RegisterFormSectionsEvent;
import mchorse.bbs_mod.api.client.events.RegisterFrameOverlaysEvent;
import mchorse.bbs_mod.api.client.events.ProjectEvents;
import mchorse.bbs_mod.graphics.screen.ColorGradeRenderer;
import mchorse.bbs_mod.ui.film.FrameOverlays;
import mchorse.bbs_mod.ui.forms.FormThumbnailCache;
import mchorse.bbs_mod.ui.framework.elements.utils.UIModelRenderer;
import mchorse.bbs_mod.api.client.events.RegisterImportersEvent;
import mchorse.bbs_mod.api.client.events.RegisterKeybindsEvent;
import mchorse.bbs_mod.api.client.events.RegisterModelLoadersEvent;
import mchorse.bbs_mod.api.client.events.RegisterPreviewOverlaysEvent;
import mchorse.bbs_mod.api.client.events.RegisterTrackStylesEvent;
import mchorse.bbs_mod.film.replays.tracks.TrackStyle;
import mchorse.bbs_mod.importers.Importers;
import mchorse.bbs_mod.ui.film.clips.renderer.UIClipRenderers;
import mchorse.bbs_mod.api.client.events.RegisterFormEditorsEvent;
import mchorse.bbs_mod.api.client.events.RegisterFormRenderersEvent;
import mchorse.bbs_mod.api.client.events.RegisterKeyframeEditorsEvent;
import mchorse.bbs_mod.api.client.events.RegisterValueWidgetsEvent;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.particles.vanilla.VanillaParticlePreview;
import mchorse.bbs_mod.settings.ui.UIValueMap;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.api.client.events.RegisterL10nEvent;
import mchorse.bbs_mod.discord.DiscordRpcManager;
import mchorse.bbs_mod.film.Projects;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.WorldVideoExportSession;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.lod.LodEngine;
import mchorse.bbs_mod.film.perf.PerfPolicy;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.async.DataKeysCache;
import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.categories.UserFormCategory;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.structure.BakedStructure;
import mchorse.bbs_mod.forms.structure.StructureSelection;
import mchorse.bbs_mod.forms.structure.StructureWand;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.FramebufferManager;
import mchorse.bbs_mod.graphics.texture.TextureManager;
import mchorse.bbs_mod.items.GunProperties;
import mchorse.bbs_mod.items.GunZoom;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lezylight.LezyLightRenderer;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.particles.ParticleManager;
import mchorse.bbs_mod.physics.actions.ImpulseActionClip;
import mchorse.bbs_mod.physics.actions.TearActionClip;
import mchorse.bbs_mod.physics.balloon.BalloonForm;
import mchorse.bbs_mod.physics.chain.ChainForm;
import mchorse.bbs_mod.physics.chain.ChainKnob;
import mchorse.bbs_mod.physics.client.PhysicsApiIntegration;
import mchorse.bbs_mod.physics.client.PhysicsKeybinds;
import mchorse.bbs_mod.physics.client.clips.PhysicsProjectTool;
import mchorse.bbs_mod.physics.client.clips.UIImpulseActionClip;
import mchorse.bbs_mod.physics.client.clips.UITearActionClip;
import mchorse.bbs_mod.physics.client.collision.UICollisionFormPanel;
import mchorse.bbs_mod.physics.client.forms.BalloonFormRenderer;
import mchorse.bbs_mod.physics.client.forms.ChainFormRenderer;
import mchorse.bbs_mod.physics.client.forms.ClothFormRenderer;
import mchorse.bbs_mod.vfx.beam.BeamFormRenderer;
import mchorse.bbs_mod.vfx.beam.BeamHeat;
import mchorse.bbs_mod.vfx.beam.BeamVolume;
import mchorse.bbs_mod.vfx.blend.FormBlend;
import mchorse.bbs_mod.vfx.blend.VfxOIT;
import mchorse.bbs_mod.vfx.camera.FollowCurveClip;
import mchorse.bbs_mod.vfx.camera.ImpactClip;
import mchorse.bbs_mod.actions.DamageControl;
import mchorse.bbs_mod.vfx.curve.CurveFormRenderer;
import mchorse.bbs_mod.vfx.curve.FollowCurveClientClip;
import mchorse.bbs_mod.vfx.destruction.DestructionBoxFormRenderer;
import mchorse.bbs_mod.vfx.destruction.DestructionCapture;
import mchorse.bbs_mod.vfx.destruction.DestructionPhysics;
import mchorse.bbs_mod.vfx.dome.DomeFormRenderer;
import mchorse.bbs_mod.vfx.dome.DomeVolume;
import mchorse.bbs_mod.vfx.explosion.CracksVolume;
import mchorse.bbs_mod.vfx.explosion.ExplosionFx;
import mchorse.bbs_mod.vfx.explosion.ExplosionSmokeVolume;
import mchorse.bbs_mod.vfx.explosion.SmokeVolume;
import mchorse.bbs_mod.vfx.forms.BeamForm;
import mchorse.bbs_mod.vfx.forms.CurveForm;
import mchorse.bbs_mod.vfx.forms.DestructionBoxForm;
import mchorse.bbs_mod.vfx.forms.DomeForm;
import mchorse.bbs_mod.vfx.forms.ExplosionForm;
import mchorse.bbs_mod.vfx.forms.VfxKeyframeFactories;
import mchorse.bbs_mod.vfx.forms.VfxPoseFactories;
import mchorse.bbs_mod.vfx.forms.WindForm;
import mchorse.bbs_mod.vfx.ui.UIBeamForm;
import mchorse.bbs_mod.vfx.ui.UIBlendKeyframeFactory;
import mchorse.bbs_mod.vfx.ui.UIBlendModeKeyframeFactory;
import mchorse.bbs_mod.vfx.ui.UICurveForm;
import mchorse.bbs_mod.vfx.ui.UIDestructionBoxForm;
import mchorse.bbs_mod.vfx.ui.UIDestructionFormPanel;
import mchorse.bbs_mod.vfx.ui.VfxIcons;
import mchorse.bbs_mod.vfx.forms.FormDestructionProperties;
import mchorse.bbs_mod.vfx.ui.UIDestructionKeyframeFactory;
import mchorse.bbs_mod.vfx.ui.UIDomeForm;
import mchorse.bbs_mod.vfx.ui.UIExplosionForm;
import mchorse.bbs_mod.vfx.ui.UIFollowCurveClip;
import mchorse.bbs_mod.vfx.ui.UIFormSmearKeyframeFactory;
import mchorse.bbs_mod.vfx.ui.UIImpactClip;
import mchorse.bbs_mod.vfx.ui.UIWindForm;
import mchorse.bbs_mod.vfx.quality.VfxQuality;
import mchorse.bbs_mod.vfx.wind.WindFoliage;
import mchorse.bbs_mod.vfx.wind.WindFormRenderer;
import mchorse.bbs_mod.vfx.wind.WindVolume;
import mchorse.bbs_mod.vfx.ui.UILinesKeyframeFactory;
import mchorse.bbs_mod.vfx.ui.UISmearKeyframeFactory;
import mchorse.bbs_mod.physics.client.forms.PhysicsFormSection;
import mchorse.bbs_mod.vfx.ui.VfxFormSection;
import mchorse.bbs_mod.physics.client.forms.PhysicsKeys;
import mchorse.bbs_mod.physics.client.forms.UIBalloonFormPanel;
import mchorse.bbs_mod.physics.client.forms.UIChainFormPanel;
import mchorse.bbs_mod.physics.client.forms.UIClothFormPanel;
import mchorse.bbs_mod.physics.client.forms.UIPhysicsFormPanel;
import mchorse.bbs_mod.physics.client.forms.UISoftForm;
import mchorse.bbs_mod.physics.client.scene.ProjectBake;
import mchorse.bbs_mod.physics.client.scene.ProjectScenes;
import mchorse.bbs_mod.physics.client.scene.SceneStatusOverlay;
import mchorse.bbs_mod.physics.cloth.ClothForm;
import mchorse.bbs_mod.physics.engine.JoltEngine;
import mchorse.bbs_mod.physics.forms.BodyKnob;
import mchorse.bbs_mod.physics.forms.PhysicsForms;
import mchorse.bbs_mod.physics.ragdoll.RagdollKnob;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.packs.URLError;
import mchorse.bbs_mod.resources.packs.URLRepository;
import mchorse.bbs_mod.resources.packs.URLSourcePack;
import mchorse.bbs_mod.resources.packs.URLTextureErrorCallback;
import mchorse.bbs_mod.selectors.EntitySelectors;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.DashboardWarmup;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanels;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.UIProjectPreview;
import mchorse.bbs_mod.ui.film.UISubtitleRenderer;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.film.replays.UICharacterPropertiesPanel;
import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.LipSyncSettings;
import mchorse.bbs_mod.lipsync.settings.ValueModelManager;
import mchorse.bbs_mod.lipsync.settings.ValueSpeechLanguage;
import mchorse.bbs_mod.lipsync.settings.ValueTimingPreset;
import mchorse.bbs_mod.lipsync.ui.UILipSyncFormPanel;
import mchorse.bbs_mod.lipsync.ui.UILipSyncKeyframeFactory;
import mchorse.bbs_mod.ui.forms.editors.forms.UIBlockForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIBillboardForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIExtrudedForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIItemForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UILabelForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIMobForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIStructureForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIVideoForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIModelForm;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockEditorMenu;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.settings.ClipsPanelSettings;
import mchorse.bbs_mod.ui.utils.keys.KeybindSettings;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.ScreenshotRecorder;
import mchorse.bbs_mod.utils.VideoRecorder;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.util.Identifier;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import mchorse.bbs_mod.cubic.jem.VanillaRigs;
import mchorse.bbs_mod.utils.resources.CemSourcePack;
import mchorse.bbs_mod.utils.resources.MinecraftSourcePack;
import mchorse.bbs_mod.utils.resources.PlayerSkinSourcePack;
import mchorse.bbs_mod.utils.resources.PlayerSkins;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.InvalidateRenderStateCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.impl.client.rendering.BlockEntityRendererRegistryImpl;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.opengl.GL11;
import mchorse.bbs_mod.data.GameRegistries;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.Window;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;
import java.util.Collections;
import java.util.List;

public class BBSModClient implements ClientModInitializer
{
    private static TextureManager textures;
    private static FramebufferManager framebuffers;
    private static SoundManager sounds;
    private static VideoManager videos;
    private static FontManager fonts;
    private static L10n l10n;

    private static ModelManager models;
    private static FormCategories formCategories;
    private static ScreenshotRecorder screenshotRecorder;
    private static VideoRecorder videoRecorder;
    private static final MinecraftSoundCapture minecraftSoundCapture = new MinecraftSoundCapture();
    private static EntitySelectors selectors;

    private static ParticleManager particles;

    private static KeyBinding keyDashboard;
    private static KeyBinding keyItemEditor;
    private static KeyBinding keyPlayFilm;
    private static KeyBinding keyPauseFilm;
    private static KeyBinding keyRecordReplay;
    private static KeyBinding keyRecordVideo;
    private static KeyBinding keyPlayFilmAndRecord;
    private static KeyBinding keyOpenReplays;
    private static KeyBinding keyOpenMorphing;
    private static KeyBinding keyDemorph;
    private static KeyBinding keyTeleport;
    private static KeyBinding keyNightVision;
    private static KeyBinding keyZoom;

    private static UIDashboard dashboard;

    private static CameraController cameraController = new CameraController();
    private static ModelBlockItemRenderer modelBlockItemRenderer = new ModelBlockItemRenderer();
    private static GunItemRenderer gunItemRenderer = new GunItemRenderer();
    private static Projects films;
    private static GunZoom gunZoom;

    private static final WorldVideoExportSession worldExportSession = new WorldVideoExportSession();

    private static float originalFramebufferScale;
    private static boolean customGUIScale;

    /** The OptiFine CEM models of the installed resource packs; null until the client has started. */
    private static CemSourcePack cemSourcePack;

    /** Minecraft's own textures; null until the client has started. */
    private static MinecraftSourcePack minecraftSourcePack;

    public static CemSourcePack getCemSourcePack()
    {
        return cemSourcePack;
    }

    /**
     * Read the resource packs again and drop everything built on what they said before. A pack going
     * on or off changes which models and textures exist, and nothing else would notice: the watchdog
     * watches BBS's own folder, and a link a pack serves has no file behind it to watch.
     */
    private static void reloadFromResourcePacks()
    {
        VanillaParticlePreview.clearCache();

        /* The first reload runs before the client has started; both packs index themselves when made. */
        if (cemSourcePack == null)
        {
            return;
        }

        minecraftSourcePack.setupPaths();
        cemSourcePack.reindex();
        VanillaRigs.clear();

        getModels().forgetFolder(CemSourcePack.NAME + "/");
        getFormCategories().setup();
        FormThumbnailCache.markDirty();
    }

    public static TextureManager getTextures()
    {
        return textures;
    }

    public static FramebufferManager getFramebuffers()
    {
        return framebuffers;
    }

    public static SoundManager getSounds()
    {
        return sounds;
    }

    public static VideoManager getVideos()
    {
        return videos;
    }

    public static FontManager getFonts()
    {
        return fonts;
    }

    public static L10n getL10n()
    {
        return l10n;
    }

    public static ModelManager getModels()
    {
        return models;
    }

    public static FormCategories getFormCategories()
    {
        return formCategories;
    }

    public static ScreenshotRecorder getScreenshotRecorder()
    {
        return screenshotRecorder;
    }

    public static VideoRecorder getVideoRecorder()
    {
        return videoRecorder;
    }

    /**
     * Whether frames are being captured right now (a video export or a manual recording). Every
     * frame is a deliverable then, so scene performance shortcuts must stand down.
     */
    public static boolean isCapturingFrames()
    {
        return (videoRecorder != null && videoRecorder.isRecording()) || isVideoExportDelayPending();
    }

    public static MinecraftSoundCapture getMinecraftSoundCapture()
    {
        return minecraftSoundCapture;
    }

    public static EntitySelectors getSelectors()
    {
        return selectors;
    }

    public static ParticleManager getParticles()
    {
        return particles;
    }

    public static CameraController getCameraController()
    {
        return cameraController;
    }

    public static Projects getFilms()
    {
        return films;
    }

    public static GunZoom getGunZoom()
    {
        return gunZoom;
    }

    public static KeyBinding getKeyZoom()
    {
        return keyZoom;
    }

    public static KeyBinding getKeyRecordVideo()
    {
        return keyRecordVideo;
    }

    public static KeyBinding getKeyRecordReplay()
    {
        return keyRecordReplay;
    }

    public static KeyBinding getKeyPlayFilm()
    {
        return keyPlayFilm;
    }

    public static boolean isVideoExportDelayPending()
    {
        return worldExportSession.isWarmingUp();
    }

    public static long getVideoExportDelayRemainingMs()
    {
        return worldExportSession.getWarmupRemainingMs();
    }

    /** Returns the dashboard without creating it. Used to avoid creating UI when handling keys (e.g. F6) before user has opened BBS. */
    public static UIDashboard getDashboardIfCreated()
    {
        if (dashboard != null)
        {
            dashboard.finishBuilding();
        }

        return dashboard;
    }

    /** Returns the dashboard only if it has already been created and fully built. */
    public static UIDashboard getBuiltDashboard()
    {
        return dashboard != null && dashboard.isFullyBuilt() ? dashboard : null;
    }

    public static UIDashboard getDashboard()
    {
        UIDashboard dashboard = getUnfinishedDashboard();

        dashboard.finishBuilding();

        return dashboard;
    }

    /**
     * The dashboard, created if it wasn't there, but not necessarily built in full.
     *
     * <p>Only {@link DashboardWarmup}, which is what finishes it a step at a time, has any
     * business with a half built dashboard — everybody else wants {@link #getDashboard()}.</p>
     */
    public static UIDashboard getUnfinishedDashboard()
    {
        if (dashboard == null)
        {
            dashboard = new UIDashboard();
        }

        return dashboard;
    }

    /**
     * Whether BBS's UI is on screen right now, i.e. whether the ui_scale setting
     * should drive the window's scale factor (see WindowMixin).
     */
    public static void setCustomGUIScale(boolean enabled)
    {
        customGUIScale = enabled;
    }

    /**
     * GUI scale that should be forced upon the window, or 0 to leave
     * Minecraft's own scale in charge (BBS UI closed, or ui_scale is 0).
     */
    public static float getCustomGUIScale()
    {
        return customGUIScale ? BBSSettings.userIntefaceScale.get() : 0F;
    }

    /**
     * The scale at which GUI is being rendered right now (GUI pixels to
     * framebuffer pixels). Unlike the ui_scale setting itself, this is always
     * the actual applied value, including the "0 = Minecraft's scale" mode.
     */
    public static float getGUIScale()
    {
        return (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
    }

    public static float getOriginalFramebufferScale()
    {
        return Math.max(originalFramebufferScale, 1);
    }

    public static ModelProperties getItemStackProperties(ItemStack stack)
    {
        ModelBlockItemRenderer.Item item = modelBlockItemRenderer.get(stack);

        if (item != null)
        {
            return item.entity.getProperties();
        }

        GunItemRenderer.Item gunItem = gunItemRenderer.get(stack);

        if (gunItem != null)
        {
            return gunItem.properties;
        }

        return null;
    }

    public static void onEndKey(long window, int key, int scancode, int action, int modifiers, CallbackInfo info)
    {
        if (action != GLFW.GLFW_PRESS)
        {
            return;
        }

        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (player == null || MinecraftClient.getInstance().currentScreen != null)
        {
            return;
        }

        Morph morph = Morph.getMorph(player);

        /* Animation state trigger */
        if (morph != null && morph.getForm() != null && morph.getForm().findState(key, (form, state) ->
        {
            ClientNetwork.sendFormTrigger(state.id.get(), ServerNetwork.STATE_TRIGGER_MORPH);
            form.playState(state);
        }))
            return;

        /* Animation state trigger for items*/
        ModelProperties main = getItemStackProperties(player.getStackInHand(Hand.MAIN_HAND));
        ModelProperties offhand = getItemStackProperties(player.getStackInHand(Hand.OFF_HAND));

        if (main != null && main.getForm() != null && main.getForm().findState(key, (form, state) ->
        {
            ClientNetwork.sendFormTrigger(state.id.get(), ServerNetwork.STATE_TRIGGER_MAIN_HAND_ITEM);
            form.playState(state);
        }))
            return;

        if (offhand != null && offhand.getForm() != null && offhand.getForm().findState(key, (form, state) ->
        {
            ClientNetwork.sendFormTrigger(state.id.get(), ServerNetwork.STATE_TRIGGER_OFF_HAND_ITEM);
            form.playState(state);
        }))
            return;

        /* Change form based on the hotkey */
        for (Form form : BBSModClient.getFormCategories().getRecentForms().getCategories().get(0).getForms())
        {
            if (form.hotkey.get() == key)
            {
                ClientNetwork.sendPlayerForm(form);

                return;
            }
        }

        for (UserFormCategory category : BBSModClient.getFormCategories().getUserForms().categories)
        {
            for (Form form : category.getForms())
            {
                if (form.hotkey.get() == key)
                {
                    ClientNetwork.sendPlayerForm(form);

                    return;
                }
            }
        }
    }

    @Override
    public void onInitializeClient()
    {
        AssetProvider provider = this.registerRegistriesAndManagers();

        BBSLog.setContext("iris", this.modState("iris"));
        BBSLog.setContext("sodium", this.modState("sodium"));

        this.registerSettingsCallbacks();
        this.registerClientRegistries();
        this.registerKeybinds();

        StructureWand.register();

        /* Film scene performance: actor LOD capping and the replay evaluation budget. */
        LodEngine.register();
        PerfPolicy.register();
        DataKeysCache.setMainExecutor((task) -> MinecraftClient.getInstance().execute(task));

        /* Asks the host's ffmpeg what it can encode with, off the render thread. */
        EncoderProbe.startAsync();

        this.registerRenderEvents();
        this.registerTickEvents();
        this.registerLifecycleEvents(provider);
        this.registerRenderersAndDirectories();

        JoltEngine.available();
        PhysicsApiIntegration.register();

        ProjectEvents.CREATED.register(ProjectScenes::onSetup);
        ProjectEvents.TICK_AFTER.register(ProjectScenes::onTick);
        ProjectEvents.RENDER_AFTER.register(ProjectScenes::onRender);
        ProjectEvents.SHUTDOWN.register(ProjectScenes::onShutdown);

        BBSMod.events.post(new BBSClientReadyEvent());
    }


    private String modState(String modId)
    {
        return FabricLoader.getInstance()
            .getModContainer(modId)
            .map((container) -> container.getMetadata().getVersion().getFriendlyString())
            .orElse("absent");
    }


    private AssetProvider registerRegistriesAndManagers()
    {
        /* The client's own registries, for the vanilla codecs BBS serializes data with (see
         * GameRegistries). Taken from the play connection, and NOT interchangeable with an
         * integrated server's: the client builds its own copy of the dynamic registries, so a
         * stack held by the client player is owned by this set and refuses to be written down
         * with the server's. Registered before the common (server) source, so on the client this
         * is what answers whenever the calling thread doesn't settle it. */
        GameRegistries.addPreferredSource(new GameRegistries.Source()
        {
            @Override
            public RegistryWrapper.WrapperLookup lookup()
            {
                ClientPlayNetworkHandler handler = MinecraftClient.getInstance().getNetworkHandler();

                return handler == null ? null : handler.getRegistryManager();
            }

            @Override
            public boolean isOwnThread()
            {
                return MinecraftClient.getInstance().isOnThread();
            }
        });

        /* Every resource reload: the pack list changed, or the user pressed F3+T. It fires before the
         * client has started too, which reloadFromResourcePacks sits out. */
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener()
        {
            @Override
            public Identifier getFabricId()
            {
                return Identifier.of(BBSMod.MOD_ID, "resource_pack_models");
            }

            @Override
            public void reload(ResourceManager manager)
            {
                reloadFromResourcePacks();
            }
        });

        /* The client half of the addons, picked up before anything client side is posted. Their
         * common half is registered by BBSMod, from the "bbs-addon" entrypoint. */
        FabricLoader.getInstance()
            .getEntrypointContainers("bbs-client-addon", BBSAddonMod.class)
            .forEach((container) ->
            {
                BBSMod.events.register(container.getEntrypoint());
            });

        AssetProvider provider = BBSMod.getProvider();

        textures = new TextureManager(provider);
        framebuffers = new FramebufferManager();
        sounds = new SoundManager(provider);
        videos = new VideoManager();
        fonts = new FontManager();
        l10n = new L10n();
        l10n.register((lang) -> Collections.singletonList(Link.assets("strings/" + lang + ".json")));

        /* Addons add their own language files here, so the event goes out before the load and not
         * after it — otherwise every addon label would show its raw key until the next language
         * switch, or every addon would have to reload the whole thing a second time. */
        BBSMod.events.post(new RegisterL10nEvent(l10n));

        l10n.reload();

        File parentFile = BBSMod.getSettingsFolder().getParentFile();

        particles = new ParticleManager(() -> new File(BBSMod.getAssetsFolder(), "particles"));

        /* Both of these are read by the objects made right below, and both lists are rebuilt
         * on every asset reload — so the moment to add to them is before the first build. */
        BBSMod.events.post(new RegisterModelLoadersEvent());
        FormCategories.registerSection(PhysicsFormSection::new);
        FormCategories.registerSection(VfxFormSection::new);
        BBSMod.events.post(new RegisterFormSectionsEvent());

        models = new ModelManager(provider);
        formCategories = new FormCategories();
        screenshotRecorder = new ScreenshotRecorder(new File(parentFile, "screenshots"));
        videoRecorder = new VideoRecorder();
        selectors = new EntitySelectors();
        selectors.read();
        films = new Projects();

        BBSResources.init();

        /* While the dashboard is open or a model block is held, model blocks
         * are targetable as at least a full cube even with a tiny hitbox. */
        ModelBlock.editingCheck = () ->
        {
            if (UIScreen.getCurrentMenu() instanceof UIDashboard)
            {
                return true;
            }

            MinecraftClient mc = MinecraftClient.getInstance();

            return mc.player != null && mc.player.getMainHandStack().isOf(BBSMod.MODEL_BLOCK_ITEM);
        };

        URLRepository repository = new URLRepository(new File(parentFile, "url_cache"));

        provider.register(new URLSourcePack("http", repository));
        provider.register(new URLSourcePack("https", repository));

        PlayerSkins.init(new File(parentFile, "skin_cache"));

        provider.register(new PlayerSkinSourcePack());

        BBSMod.events.post(new RegisterTrackCategoriesEvent());
        TrackCategories.finishRegistration();

        KeybindSettings.registerClasses();
        KeybindSettings.register(PhysicsKeybinds.class);
        KeybindSettings.registerCategoryIcon("bbs_physics", Icons.PHYSICS);

        BBSMod.events.post(new RegisterKeybindsEvent());

        BBSMod.setupConfig(Icons.KEY_CAP, "keybinds", new File(BBSMod.getSettingsFolder(), "keybinds.json"), KeybindSettings::register);
        BBSMod.setupConfig(Icons.FILM, ClipsPanelSettings.ID, new File(BBSMod.getSettingsFolder(), "clips_panel.json"), ClipsPanelSettings::register);
        BBSMod.setupConfig(Icons.VOICE, "lipsync", new File(BBSMod.getSettingsFolder(), "lipsync.json"), LipSyncSettings::register);

        return provider;
    }


    private void registerSettingsCallbacks()
    {
        BBSMod.events.post(new RegisterClientSettingsEvent());

        BBSSettings.language.postCallback((v, f) -> reloadLanguage(getLanguageKey()));
        BBSSettings.userIntefaceScale.postCallback((v, f) ->
        {
            MinecraftClient mc = MinecraftClient.getInstance();

            if (mc.currentScreen instanceof UIScreen)
            {
                mc.onResolutionChanged();
            }
        });
        BBSSettings.editorSeconds.postCallback((v, f) ->
        {
            if (dashboard != null && dashboard.getPanels().panel instanceof UIProjectPanel panel)
            {
                panel.fillData();
            }
        });

        BBSSettings.taskbarSide.postCallback((v, f) ->
        {
            if (dashboard != null)
            {
                dashboard.getPanels().setSide(UIDashboardPanels.getSettingsSide());
            }
        });

        BBSSettings.taskbarSide.modes(UIDashboardPanels.getSideLabels());

        BBSSettings.keystrokeMode.modes(
            UIKeys.ENGINE_KEYSTROKES_POSITION_AUTO,
            UIKeys.ENGINE_KEYSTROKES_POSITION_BOTTOM_LEFT,
            UIKeys.ENGINE_KEYSTROKES_POSITION_BOTTOM_RIGHT,
            UIKeys.ENGINE_KEYSTROKES_POSITION_TOP_RIGHT,
            UIKeys.ENGINE_KEYSTROKES_POSITION_TOP_LEFT
        );

        BBSSettings.rotate3dSphereMode.modes(
            UIKeys.ENGINE_ROTATE_3D_SPHERE_MODE_TRACKBALL,
            UIKeys.ENGINE_ROTATE_3D_SPHERE_MODE_ARCBALL
        );

        BBSSettings.gizmoPalette.modes(
            IKey.constant("Deuteranopia (Okabe-Ito)"),
            IKey.constant("Protanopia"),
            IKey.constant("Tritanopia"),
            IKey.constant("High-Contrast")
        );

        BBSSettings.translateHotkeyOrder
            .labels(
                UIKeys.TRANSFORMS_TARGET_SCREEN,
                IKey.constant("X"),
                IKey.constant("Y"),
                IKey.constant("Z")
            )
            .colors(0, Colors.A100 | Colors.RED, Colors.A100 | Colors.GREEN, Colors.A100 | Colors.BLUE);

        BBSSettings.scaleHotkeyOrder
            .labels(
                UIKeys.TRANSFORMS_TARGET_ALL,
                IKey.constant("X"),
                IKey.constant("Y"),
                IKey.constant("Z")
            )
            .colors(0, Colors.A100 | Colors.RED, Colors.A100 | Colors.GREEN, Colors.A100 | Colors.BLUE);

        BBSSettings.rotateHotkeyOrder
            .labels(
                UIKeys.TRANSFORMS_TARGET_VIEW,
                UIKeys.TRANSFORMS_TARGET_SPHERE,
                IKey.constant("X"),
                IKey.constant("Y"),
                IKey.constant("Z")
            )
            .colors(0, 0, Colors.A100 | Colors.RED, Colors.A100 | Colors.GREEN, Colors.A100 | Colors.BLUE);

        UIKeys.C_KEYBIND_CATGORIES.load(KeyCombo.getCategoryKeys());
        UIKeys.C_KEYBIND_CATGORIES_TOOLTIP.load(KeyCombo.getCategoryKeys());

        BBSSettings.lezyLightEnabled.postCallback((v, f) ->
        {
            if (formCategories != null)
            {
                formCategories.setup();
            }

            if (!BBSSettings.lezyLightEnabled.get())
            {
                LightRegistry.clearAllPersisted();
            }
        });
    }


    private void registerClientRegistries()
    {
        /* Replace audio clip with client version that plays audio */
        BBSMod.getFactoryCameraClips()
            .register(Link.bbs("audio"), AudioClientClip.class, new ClipFactoryData(Icons.SOUND, 0xffc825))
            .register(Link.bbs("video"), VideoClientClip.class, new ClipFactoryData(Icons.VIDEO_CAMERA, 0xd21f3c))
            .register(Link.bbs("tracker"), TrackerClientClip.class, new ClipFactoryData(Icons.USER, 0x4cedfc))
            .register(Link.bbs("curve"), CurveClientClip.class, new ClipFactoryData(Icons.ARC, 0xff1493))
            .register(Link.bbs("follow_curve"), FollowCurveClientClip.class, new ClipFactoryData(Icons.CURVES, 0x3ec6ff));

        /* The client-side registries, each followed by the event that lets addons add to it.
         * They used to fill themselves in static initialisers, so the moment depended on who
         * touched the class first — a moment nobody chose and an addon could not aim at. */
        FormUtilsClient.setup();
        FormUtilsClient.register(ClothForm.class, ClothFormRenderer::new);
        FormUtilsClient.register(BalloonForm.class, BalloonFormRenderer::new);
        FormUtilsClient.register(ChainForm.class, ChainFormRenderer::new);
        FormUtilsClient.register(CurveForm.class, CurveFormRenderer::new);
        FormUtilsClient.register(BeamForm.class, BeamFormRenderer::new);
        FormUtilsClient.register(DomeForm.class, DomeFormRenderer::new);
        FormUtilsClient.register(WindForm.class, WindFormRenderer::new);
        FormUtilsClient.register(DestructionBoxForm.class, DestructionBoxFormRenderer::new);
        FormUtilsClient.register(ExplosionForm.class, (form) -> (FormRenderer<ExplosionForm>) (FormRenderer<?>) new DestructionBoxFormRenderer(form));
        DamageControl.setOnRestoreListener(DestructionCapture::onDamageRestored);
        BBSMod.events.post(new RegisterFormRenderersEvent());

        UIFormEditor.setup();
        UIFormEditor.register(ClothForm.class, () -> new UISoftForm<>(UIClothFormPanel::new, PhysicsKeys.CLOTH_TITLE, Icons.MATERIAL));
        UIFormEditor.register(BalloonForm.class, () -> new UISoftForm<>(UIBalloonFormPanel::new, PhysicsKeys.BALLOON_TITLE, Icons.SPHERE));
        UIFormEditor.register(ChainForm.class, () -> new UISoftForm<>(UIChainFormPanel::new, PhysicsKeys.CHAIN_TITLE, Icons.CURVES));
        UIFormEditor.register(CurveForm.class, UICurveForm::new);
        UIFormEditor.register(BeamForm.class, UIBeamForm::new);
        UIFormEditor.register(DomeForm.class, UIDomeForm::new);
        UIFormEditor.register(WindForm.class, UIWindForm::new);
        UIFormEditor.register(DestructionBoxForm.class, UIDestructionBoxForm::new);
        UIFormEditor.register(ExplosionForm.class, UIExplosionForm::new);
        BBSMod.events.post(new RegisterFormEditorsEvent());
        this.registerPhysicsFormPanels();
        this.registerDestructionFormPanels();
        this.registerLipSyncFormPanels();
        BBSMod.events.post(new RegisterFormPanelsEvent());
        UICharacterPropertiesPanel.registerAction(ProjectBake::button);
        BBSMod.events.post(new RegisterCharacterActionsEvent());

        UIClip.setup();
        UIClip.register(ImpulseActionClip.class, UIImpulseActionClip::new);
        UIClip.register(TearActionClip.class, UITearActionClip::new);
        UIClip.register(ImpactClip.class, UIImpactClip::new);
        UIClip.register(FollowCurveClip.class, UIFollowCurveClip::new);
        UIClip.register(FollowCurveClientClip.class, UIFollowCurveClip::new);
        BBSMod.events.post(new RegisterClipPanelsEvent());

        UIKeyframeFactory.setup();
        UIKeyframeFactory.registerProperty(FormProperties.LIPSYNC_PROPERTY, UILipSyncKeyframeFactory::new);
        UIKeyframeFactory.register(VfxPoseFactories.SMEAR, UISmearKeyframeFactory::new);
        UIKeyframeFactory.register(VfxPoseFactories.LINES, UILinesKeyframeFactory::new);
        UIKeyframeFactory.register(VfxPoseFactories.FORM_SMEAR, UIFormSmearKeyframeFactory::new);
        UIKeyframeFactory.register(VfxPoseFactories.BLEND, UIBlendKeyframeFactory::new);
        UIKeyframeFactory.register(VfxKeyframeFactories.BLEND_MODE, UIBlendModeKeyframeFactory::new);
        UIKeyframeFactory.registerProperty("smear_frames", UISmearKeyframeFactory::new);
        UIKeyframeFactory.registerProperty("motion_lines", UILinesKeyframeFactory::new);
        UIKeyframeFactory.registerProperty("smear", UIFormSmearKeyframeFactory::new);
        UIKeyframeFactory.registerProperty("blend", UIBlendKeyframeFactory::new);
        UIKeyframeFactory.registerProperty("destruction", UIDestructionKeyframeFactory::new);
        LezyLightRenderer.register();
        PovHeadLookEvaluator.register();
        BBSMod.events.post(new RegisterKeyframeEditorsEvent());

        UIValueMap.setup();
        UIValueMap.register(ValueSpeechLanguage.class, ValueSpeechLanguage::widget);
        UIValueMap.register(ValueTimingPreset.class, ValueTimingPreset::widget);
        UIValueMap.register(ValueModelManager.class, ValueModelManager::widget);
        BBSMod.events.post(new RegisterValueWidgetsEvent());

        UIClipRenderers.setup();
        BBSMod.events.post(new RegisterClipRenderersEvent());

        TrackStyle.setup();
        TrackStyle.register(FormProperties.LIPSYNC_PROPERTY, Icons.VOICE, 0xf06292);
        TrackStyle.registerLabel(FormProperties.LIPSYNC_PROPERTY, LipSyncKeys.TRACK_LIPSYNC);
        this.registerPhysicsTrackStyles();
        TrackStyle.register("smear_frames", Icons.POSE, 0xffaa00);
        TrackStyle.registerLabel("smear_frames", IKey.constant("Smear Frames"));
        TrackStyle.register("motion_lines", Icons.ARC, 0x00d0ff);
        TrackStyle.registerLabel("motion_lines", IKey.constant("Motion Lines"));
        TrackStyle.register("smear", Icons.POSE, 0xffaa00);
        TrackStyle.registerLabel("smear", IKey.constant("Smear"));
        TrackStyle.register("blend", Icons.EXCHANGE, 0x9b6bff);
        TrackStyle.registerLabel("blend", IKey.constant("Blend"));
        TrackStyle.register("blend_mode", Icons.EXCHANGE, 0x9b6bff);
        TrackStyle.registerLabel("blend_mode", IKey.constant("Blend mode"));
        TrackStyle.register("follow_offset", Icons.CURVES, 0xffd54f);
        TrackStyle.registerLabel("follow_offset", IKey.constant("Follow offset"));
        TrackStyle.register("destruction", mchorse.bbs_mod.vfx.ui.VfxIcons.DESTRUCTION, Colors.NEGATIVE);
        TrackStyle.registerLabel("destruction", IKey.constant("Destruction"));
        BBSMod.events.post(new RegisterTrackStylesEvent());

        Importers.setup();
        BBSMod.events.post(new RegisterImportersEvent());

        FrameOverlays.setup();
        BBSMod.events.post(new RegisterFrameOverlaysEvent());

        UIProjectPreview.registerOverlay(SceneStatusOverlay::new);
        BBSMod.events.post(new RegisterPreviewOverlaysEvent());
        UIProjectController.registerTool(PhysicsProjectTool::new);
        BBSMod.events.post(new RegisterProjectToolsEvent());
    }


    @SuppressWarnings({"rawtypes", "unchecked"})
    private void registerPhysicsFormPanels()
    {
        UIForm.registerPanelExtension((editor) ->
        {
            if (editor instanceof UISoftForm)
            {
                return;
            }

            UIForm raw = editor;

            raw.registerPanel(new UICollisionFormPanel(raw), PhysicsKeys.COLLISION_TITLE, Icons.SHAPES);
            raw.registerPanel(new UIPhysicsFormPanel(raw), PhysicsKeys.PHYSICS_TITLE, Icons.PHYSICS);
        });
    }


    @SuppressWarnings({"rawtypes", "unchecked"})
    private void registerDestructionFormPanels()
    {
        UIForm.registerPanelExtension((editor) ->
        {
            if (editor instanceof UIDestructionBoxForm || editor instanceof UISoftForm)
            {
                return;
            }

            if (editor instanceof UIModelForm || editor instanceof UIMobForm
                || editor instanceof UIBlockForm || editor instanceof UIItemForm
                || editor instanceof UIStructureForm || editor instanceof UIBillboardForm
                || editor instanceof UIExtrudedForm || editor instanceof UILabelForm
                || editor instanceof UIVideoForm)
            {
                UIForm raw = editor;

                raw.registerPanel(new UIDestructionFormPanel(raw), IKey.constant("Destruction"), VfxIcons.DESTRUCTION);
            }
        });
    }


    @SuppressWarnings({"rawtypes", "unchecked"})
    private void registerLipSyncFormPanels()
    {
        UIForm.registerPanelExtension((editor) ->
        {
            if (editor instanceof UIModelForm || editor instanceof UIBillboardForm || editor instanceof UIExtrudedForm)
            {
                UIForm raw = editor;

                raw.registerPanel(new UILipSyncFormPanel(raw), LipSyncKeys.FORM_TITLE, Icons.VOICE);
            }
        });
    }


    private void registerPhysicsTrackStyles()
    {
        TrackStyle.register(PhysicsForms.AUTHORITY_KEY, Icons.PHYSICS, 0x62c980);
        TrackStyle.registerLabel(PhysicsForms.AUTHORITY_KEY, PhysicsKeys.AUTHORITY);

        for (BodyKnob knob : BodyKnob.values())
        {
            TrackStyle.register(knob.id, Icons.BLOCK, 0xe5a45b);
            TrackStyle.registerLabel(knob.id, switch (knob)
            {
                case MASS -> PhysicsKeys.MASS;
                case FRICTION -> PhysicsKeys.FRICTION;
                case RESTITUTION -> PhysicsKeys.RESTITUTION;
                case LINEAR_DAMPING -> PhysicsKeys.BODY_DAMPING;
                case ANGULAR_DAMPING -> PhysicsKeys.BODY_DAMPING;
                case GRAVITY -> PhysicsKeys.BODY_GRAVITY;
            });
        }

        for (RagdollKnob knob : RagdollKnob.values())
        {
            TrackStyle.register(knob.id, Icons.POSE, 0xb28be0);
            TrackStyle.registerLabel(knob.id, switch (knob)
            {
                case MASS -> PhysicsKeys.RAGDOLL_MASS;
                case DAMPING -> PhysicsKeys.RAGDOLL_DAMPING;
                case FRICTION -> PhysicsKeys.RAGDOLL_FRICTION;
                case GRAVITY -> PhysicsKeys.BODY_GRAVITY;
                case MUSCLES -> PhysicsKeys.RAGDOLL_MUSCLES;
                case MUSCLE_DAMPING -> PhysicsKeys.RAGDOLL_DAMPING;
            });
        }

        for (ChainKnob knob : ChainKnob.values())
        {
            TrackStyle.register(knob.id, Icons.CURVES, 0x58bec9);
            TrackStyle.registerLabel(knob.id, switch (knob)
            {
                case STIFFNESS -> PhysicsKeys.CHAIN_STIFFNESS_LABEL;
                case DAMPING -> PhysicsKeys.CHAIN_DAMPING_LABEL;
                case GRAVITY -> PhysicsKeys.BODY_GRAVITY;
                case MASS -> PhysicsKeys.CHAIN_MASS;
                case FALLOFF -> PhysicsKeys.CHAIN_FALLOFF_LABEL;
                case BEND -> PhysicsKeys.CHAIN_BEND_LABEL;
            });
        }

        TrackStyle.register("vfx_destruction:destruction", VfxIcons.DESTRUCTION, 0xe06b4f);
        TrackStyle.registerLabel("vfx_destruction:destruction", IKey.constant("Destruction"));
    }


    private void registerKeybinds()
    {
        /* Keybinds */
        keyDashboard = this.createKey("dashboard", GLFW.GLFW_KEY_0);
        keyItemEditor = this.createKey("item_editor", GLFW.GLFW_KEY_HOME);
        keyPlayFilm = this.createKey("play_film", GLFW.GLFW_KEY_RIGHT_CONTROL);
        keyPauseFilm = this.createKey("pause_film", GLFW.GLFW_KEY_BACKSLASH);
        keyRecordReplay = this.createKey("record_replay", GLFW.GLFW_KEY_RIGHT_ALT);
        keyRecordVideo = this.createKey("record_video", GLFW.GLFW_KEY_F4);
        keyPlayFilmAndRecord = this.createKey("play_film_and_record", GLFW.GLFW_KEY_F6);
        keyOpenReplays = this.createKey("open_replays", GLFW.GLFW_KEY_RIGHT_SHIFT);
        keyOpenMorphing = this.createKey("open_morphing", GLFW.GLFW_KEY_B);
        keyDemorph = this.createKey("demorph", GLFW.GLFW_KEY_PERIOD);
        keyTeleport = this.createKey("teleport", GLFW.GLFW_KEY_Y);
        keyNightVision = this.createKey("night_vision", GLFW.GLFW_KEY_H);
        keyZoom = this.createKeyMouse("zoom", 2);
    }


    private void registerRenderEvents()
    {
        PovBlockOutlineRenderer.register();

        WorldRenderEvents.BEFORE_ENTITIES.register((context) -> BBSRendering.beginEntityPass());

        WorldRenderEvents.AFTER_ENTITIES.register((context) ->
        {
            if (McpVisionRenderer.isRendering())
            {
                McpVisionRenderer.renderAiFilm(context);
                BBSRendering.endEntityPass();

                return;
            }

            StructureWand.renderWorld(context);

            if (!BBSRendering.isIrisShadersEnabled())
            {
                BBSRendering.renderCoolStuff(context);
            }

            BBSRendering.endEntityPass();

            VfxOIT.captureDepth();
            ChromaSkyBillboard.render(context);
        });

        /* The procedural animator poses actor arms from the film's use state
         * (a drawn bow, a raised shield), and that state is computed here on
         * the client - hand it the lookup. */
        ItemUsePose.setSource(ThirdPersonItemUse::get);

        WorldRenderEvents.LAST.register((context) ->
        {
            WindVolume.captureDepth();
            BeamVolume.captureDepth();
            CracksVolume.captureDepth(context);
            DomeVolume.captureDepth();
            SmokeVolume.captureDepth(context);
            ExplosionSmokeVolume.captureDepth(context);
            BeamHeat.captureDepth();
            FormBlend.captureDepth();
            ExplosionFx.drawDeferred(context);
            UISubtitleRenderer.captureWorldCamera(context.positionMatrix(), context.projectionMatrix(), context.camera().getPos());

            if (videoRecorder.isRecording() && BBSRendering.canRender)
            {
                minecraftSoundCapture.captureFrame();
                videoRecorder.recordFrame();
            }
        });
    }


    private void registerTickEvents()
    {

        ClientTickEvents.START_CLIENT_TICK.register((client) ->
        {
            /* The frame is over: outside of drawing, the player is themselves
             * again and nothing of the film's use answers for them */
            LivePlayerItemUse.endFrame();

            videos.update();
            sounds.update();
            fonts.update();

            BBSRendering.startTick();
            WindFoliage.tick();
            VfxQuality.tick(client);

            getFormCategories().getUserForms().flush();
        });

        ClientTickEvents.END_WORLD_TICK.register((client) ->
        {
            MinecraftClient mc = MinecraftClient.getInstance();

            if (!mc.isPaused())
            {
                films.updateEndWorld();
            }

            BBSResources.tick();
        });

        ClientTickEvents.END_CLIENT_TICK.register((client) ->
        {
            MinecraftClient mc = MinecraftClient.getInstance();

            if (mc.currentScreen instanceof UIScreen screen)
            {
                screen.update();
            }

            cameraController.update();

            if (!mc.isPaused())
            {
                films.update();
                McpWorkspace.getDefault().tick();
                modelBlockItemRenderer.update();
                gunItemRenderer.update();
            }

            /* Animated textures keep going in BBS's own screens even while the game is paused
             * under them — the texture manager pauses it, the film editor doesn't, and a preview
             * should play in both. With no BBS screen the clock stops with the world, as vanilla's does. */
            if (!mc.isPaused() || mc.currentScreen instanceof UIScreen)
            {
                textures.update();
            }

            worldExportSession.update();

            /* Build the dashboard while nothing is asking for it, so that the key below
             * opens one that is already there */
            if (mc.currentScreen == null && mc.isWindowFocused() && mc.mouse != null && mc.mouse.isCursorLocked())
            {
                long win = mchorse.bbs_mod.graphics.window.Window.getWindow();

                if (win != 0L && GLFW.glfwGetInputMode(win, GLFW.GLFW_CURSOR) != GLFW.GLFW_CURSOR_DISABLED)
                {
                    GLFW.glfwSetInputMode(win, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
                }
            }

            DashboardWarmup.tick(mc);
            PovPlaybackInput.tick(mc);
            DiscordRpcManager.getInstance().tick(mc);

            while (keyDashboard.wasPressed()) UIScreen.open(getDashboard());
            while (keyItemEditor.wasPressed()) this.keyOpenModelBlockEditor(mc);
            while (keyPlayFilm.wasPressed()) this.keyPlayFilm();
            while (keyPauseFilm.wasPressed()) this.keyPauseFilm();
            while (keyRecordReplay.wasPressed()) this.keyRecordReplay();
            while (keyRecordVideo.wasPressed()) this.keyRecordVideo(mc);
            while (keyPlayFilmAndRecord.wasPressed()) this.keyPlayFilmAndRecord();
            while (keyOpenReplays.wasPressed()) this.keyOpenReplays();
            while (keyOpenMorphing.wasPressed())
            {
                UIDashboard dashboard = getDashboard();

                UIScreen.open(dashboard);
                dashboard.setPanel(dashboard.getPanel(UIMorphingPanel.class));
            }
            while (keyDemorph.wasPressed()) ClientNetwork.sendPlayerForm(null);
            while (keyTeleport.wasPressed()) this.keyTeleport();
            while (keyNightVision.wasPressed()) NightVision.toggle();

            if (mc.player != null)
            {
                boolean zoom = keyZoom.isPressed();
                ItemStack stack = mc.player.getMainHandStack();

                if (gunZoom == null && zoom && stack.getItem() == BBSMod.GUN_ITEM)
                {
                    GunProperties properties = GunProperties.get(stack);

                    ClientNetwork.sendZoom(true);
                    gunZoom = new GunZoom(properties.fovTarget, properties.fovInterp, properties.fovDuration);
                }
            }
        });

        /* Baked structures hold sprite UVs — stale after resource reload (pack switch, F3+A) */
        InvalidateRenderStateCallback.EVENT.register(BakedStructure::invalidateAll);
    }


    private void registerLifecycleEvents(AssetProvider provider)
    {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
        {
            dashboard = null;
            DashboardWarmup.reset();
            worldExportSession.stop();
            videos.delete();

            /* Corners are raw coordinates: kept across a world change they would point the wand
             * at whatever now stands in their place */
            StructureSelection.clear();

            /* A panel export dies with its dashboard without finishing - the sound
             * capture must not keep accumulating into the next session */
            minecraftSoundCapture.end();

            films = new Projects();

            ClientNetwork.resetHandshake();
            PreviewSnap.reset();
            DataKeysCache.clear();
            DestructionCapture.clearSession();
            DestructionPhysics.clearCache();
            BeamFormRenderer.clearCache();
            WindFoliage.restore();
            films.reset();
            McpWorkspace.getDefault().reset();
            cameraController.reset();
            ProjectScenes.clear();
        });

        HudRenderCallback.EVENT.register((drawContext, tickDelta) ->
        {
            BBSRendering.renderHud(drawContext, tickDelta.getTickDelta(false));
            McpHudBadge.render(drawContext);

            if (gunZoom != null)
            {
                gunZoom.update(keyZoom.isPressed(), MinecraftClient.getInstance().getRenderTickCounter().getLastFrameDuration());

                if (gunZoom.canBeRemoved())
                {
                    ClientNetwork.sendZoom(false);
                    gunZoom = null;
                }
            }
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register((e) ->
        {
            BBSResources.stopWatchdog();

            if (models != null)
            {
                models.shutdown();
            }

            BBSExecutors.shutdown();
            MultiLinkThread.clear();
            TextureUploadQueue.clear();
            ModelSetupQueue.clear();

            if (textures != null)
            {
                textures.delete();
            }

            if (fonts != null)
            {
                fonts.delete();
            }

            FormThumbnailCache.delete();
            UIModelRenderer.deleteGridBuffer();
            McpVisionRenderer.destroy();
            McpManager.getInstance().stop();
            DiscordRpcManager.getInstance().shutdown();
            McpDispatcher.setClientThreadCheck(null);
            McpDispatcher.setClientExecutor(null);
        });
        ProjectEvents.SHUTDOWN.register((controller) -> ColorGradeRenderer.clearTrail());
        ClientLifecycleEvents.CLIENT_STARTED.register((e) ->
        {
            MinecraftClient client = MinecraftClient.getInstance();

            McpDispatcher.setClientExecutor(client);
            McpDispatcher.setClientThreadCheck(client::isOnThread);
            MinecraftClientTools.register(McpManager.getInstance().getRegistry());
            BbsClientTools.register(McpManager.getInstance().getRegistry());
            McpAiVisionTools.register(McpManager.getInstance().getRegistry());
            McpAiWorkspaceTools.register(McpManager.getInstance().getRegistry());
            McpWorkspace.installHooks();
            McpManager.getInstance().syncWithSettings();
            DiscordRpcManager.getInstance().init();

            try
            {
                McpHarnessInstaller.exportSkillToSettings();
            }
            catch (Exception ex)
            {
                ex.printStackTrace();
            }
            BBSRendering.setupFramebuffer();

            minecraftSourcePack = new MinecraftSourcePack();

            provider.register(minecraftSourcePack);

            /* Last under "assets", so the user's own folder and the jar win over a resource pack's
             * models - which is what lets a pack model be given a config.json or replaced outright. */
            cemSourcePack = new CemSourcePack();

            provider.register(cemSourcePack);

            Window window = MinecraftClient.getInstance().getWindow();

            originalFramebufferScale = window.getFramebufferWidth() / window.getWidth();
            mchorse.bbs_mod.graphics.window.Window.installX11ErrorHandler();

            String gpu = "unknown";
            String glVendor = "unknown";

            if (RenderSystem.isOnRenderThread())
            {
                String renderer = GL11.glGetString(GL11.GL_RENDERER);
                String vendor = GL11.glGetString(GL11.GL_VENDOR);

                gpu = renderer == null ? "unknown" : renderer;
                glVendor = vendor == null ? "unknown" : vendor;
            }

            BBSLog.setContext("gpu", gpu);
            BBSLog.info("ENV", "STARTUP",
                "phase", "client",
                "bbs", this.modState(BBSMod.MOD_ID),
                "mc", this.modState("minecraft"),
                "iris", this.modState("iris"),
                "sodium", this.modState("sodium"),
                "gpu", gpu,
                "glVendor", glVendor,
                "fb", window.getFramebufferWidth() + "x" + window.getFramebufferHeight());
        });

        URLTextureErrorCallback.EVENT.register((url, error) ->
        {
            MinecraftClient client = MinecraftClient.getInstance();
            String safeUrl = url.substring(0, MathUtils.clamp(url.length(), 0, 40));
            Runnable notify = () ->
            {
                UIBaseMenu menu = UIScreen.getCurrentMenu();

                if (menu != null)
                {
                    if (error == URLError.FFMPEG)
                    {
                        menu.context.notifyError(UIKeys.TEXTURE_URL_ERROR_FFMPEG.format(safeUrl));
                    }
                    else if (error == URLError.HTTP_ERROR)
                    {
                        menu.context.notifyError(UIKeys.TEXTURE_URL_ERROR_HTTP.format(safeUrl));
                    }
                }
            };

            if (client == null || client.isOnThread())
            {
                notify.run();
            }
            else
            {
                client.execute(notify);
            }
        });

        BBSRendering.setup();
    }


    private void registerRenderersAndDirectories()
    {
        /* Network */
        ClientNetwork.setup();

        /* Entity renderers */
        EntityRendererRegistry.register(BBSMod.ACTOR_ENTITY, ActorEntityRenderer::new);
        EntityRendererRegistry.register(BBSMod.GUN_PROJECTILE_ENTITY, GunProjectileEntityRenderer::new);

        BlockEntityRendererRegistryImpl.register(BBSMod.MODEL_BLOCK_ENTITY, ModelBlockEntityRenderer::new);

        BuiltinItemRendererRegistry.INSTANCE.register(BBSMod.MODEL_BLOCK_ITEM, modelBlockItemRenderer);
        BuiltinItemRendererRegistry.INSTANCE.register(BBSMod.GUN_ITEM, gunItemRenderer);

        /* Create folders */
        BBSMod.getAudioFolder().mkdirs();
        BBSMod.getAssetsPath("textures").mkdirs();

        for (String path : List.of("alex", "alex_simple", "steve", "steve_simple"))
        {
            BBSMod.getAssetsPath("models/emoticons/" + path + "/").mkdirs();
        }

        for (String path : List.of("alex", "alex_bends", "eyes", "eyes_1px", "steve", "steve_bends"))
        {
            BBSMod.getAssetsPath("models/player/" + path + "/").mkdirs();
        }
    }

    private void keyRecordVideo(MinecraftClient mc)
    {
        if (worldExportSession.isExporting())
        {
            worldExportSession.cancel();

            return;
        }

        worldExportSession.start(null, null);
    }

    private KeyBinding createKey(String id, int key)
    {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key." + BBSMod.MOD_ID + "." + id,
            InputUtil.Type.KEYSYM,
            key,
            "category." + BBSMod.MOD_ID + ".main"
        ));
    }

    private KeyBinding createKeyMouse(String id, int button)
    {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key." + BBSMod.MOD_ID + "." + id,
            InputUtil.Type.MOUSE,
            button,
            "category." + BBSMod.MOD_ID + ".main"
        ));
    }

    private void keyOpenModelBlockEditor(MinecraftClient mc)
    {
        ItemStack stack = mc.player.getEquippedStack(EquipmentSlot.MAINHAND);
        ModelBlockItemRenderer.Item item = modelBlockItemRenderer.get(stack);
        GunItemRenderer.Item gunItem = gunItemRenderer.get(stack);

        if (item != null)
        {
            UIScreen.open(new UIModelBlockEditorMenu(item.entity.getProperties()));
        }
        else if (gunItem != null)
        {
            UIScreen.open(new UIModelBlockEditorMenu(gunItem.properties));
        }
    }

    private void keyPlayFilm()
    {
        if (getDashboardIfCreated() == null)
        {
            return;
        }

        UIProjectPanel panel = getDashboard().getPanel(UIProjectPanel.class);
        if (panel.getData() != null)
        {
            Projects.playFilm(panel.getData().getId(), false);
        }
    }

    /**
     * Start video recording and film playback together (F6). Recording stops
     * automatically when the film finishes.
     */
    private void keyPlayFilmAndRecord()
    {
        if (getDashboardIfCreated() == null)
        {
            return;
        }

        UIProjectPanel panel = getDashboard().getPanel(UIProjectPanel.class);

        if (panel.getData() == null)
        {
            return;
        }

        String filmId = panel.getData().getId();

        if (worldExportSession.isExporting())
        {
            /* Toggle off only this film's combo; ignore the key while an unrelated recording runs. */
            if (filmId.equals(worldExportSession.getFilmId()))
            {
                worldExportSession.cancel();
            }

            return;
        }

        worldExportSession.start(filmId, panel.getData());
    }

    private void keyPauseFilm()
    {
        if (getDashboardIfCreated() == null)
        {
            return;
        }

        UIProjectPanel panel = getDashboard().getPanel(UIProjectPanel.class);
        if (panel.getData() != null)
        {
            Projects.pauseFilm(panel.getData().getId());
        }
    }

    private void keyRecordReplay()
    {
        if (PovPlaybackInput.isPlaybackActive())
        {
            return;
        }

        UIDashboard dashboard = getDashboard();
        UIProjectPanel panel = dashboard.getPanel(UIProjectPanel.class);

        if (panel != null && panel.getData() != null)
        {
            Recorder recorder = getFilms().getRecorder();

            if (recorder != null)
            {
                recorder = BBSModClient.getFilms().stopRecording();

                if (recorder == null || recorder.hasNotStarted() || panel.getData() == null)
                {
                    return;
                }

                panel.applyRecordedKeyframes(recorder, panel.getData());
            }
            else
            {
                List<Character> replays = panel.getData().replays.getList();
                Character replay = panel.replayEditor.getReplay();
                int index = replay == null && !replays.isEmpty() ? 0 : replays.indexOf(replay);

                if (index >= 0)
                {
                    panel.save();
                    getFilms().startRecording(panel.getData(), index, 0);
                }
            }
        }
    }

    private void keyOpenReplays()
    {
        UIDashboard dashboard = getDashboard();

        UIScreen.open(dashboard);

        if (dashboard.getPanels().panel instanceof UIProjectPanel panel && panel.getData() != null)
        {
            panel.showPanel(panel.replayEditor);
        }
        else
        {
            dashboard.setPanel(dashboard.getPanel(UIProjectPanel.class));
        }
    }

    private void keyTeleport()
    {
        UIDashboard dashboard = getDashboard();
        UIProjectPanel panel = dashboard.getPanel(UIProjectPanel.class);

        if (panel != null)
        {
            panel.replayEditor.teleport();
        }
    }

    public static String getLanguageKey()
    {
        return getLanguageKey(BBSSettings.language.get());
    }

    public static String getLanguageKey(String key)
    {
        if (key.isEmpty())
        {
            key = MinecraftClient.getInstance().options.language;
        }

        return key;
    }

    public static void reloadLanguage(String language)
    {
        l10n.reload(language, BBSMod.getProvider());
    }
}
