package mchorse.bbs_mod;

import mchorse.bbs_mod.actions.ActionHandler;
import mchorse.bbs_mod.actions.ActionManager;
import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.actions.types.DamageActionClip;
import mchorse.bbs_mod.actions.types.SwipeActionClip;
import mchorse.bbs_mod.actions.types.blocks.BreakBlockActionClip;
import mchorse.bbs_mod.actions.types.blocks.InteractBlockActionClip;
import mchorse.bbs_mod.actions.types.blocks.PlaceBlockActionClip;
import mchorse.bbs_mod.actions.types.chat.ChatActionClip;
import mchorse.bbs_mod.actions.types.chat.CommandActionClip;
import mchorse.bbs_mod.actions.types.item.ItemDropActionClip;
import mchorse.bbs_mod.actions.types.item.ReleaseUseItemActionClip;
import mchorse.bbs_mod.actions.types.item.UseBlockItemActionClip;
import mchorse.bbs_mod.actions.types.item.UseItemActionClip;
import mchorse.bbs_mod.blocks.ModelBlock;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.clips.converters.DollyToKeyframeConverter;
import mchorse.bbs_mod.camera.clips.converters.DollyToPathConverter;
import mchorse.bbs_mod.camera.clips.converters.IdleConverter;
import mchorse.bbs_mod.camera.clips.converters.IdleToDollyConverter;
import mchorse.bbs_mod.camera.clips.converters.IdleToKeyframeConverter;
import mchorse.bbs_mod.camera.clips.converters.IdleToPathConverter;
import mchorse.bbs_mod.camera.clips.converters.PathToDollyConverter;
import mchorse.bbs_mod.camera.clips.converters.PathToKeyframeConverter;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.clips.misc.ImageClip;
import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.camera.clips.misc.VideoClip;
import mchorse.bbs_mod.camera.clips.modifiers.AngleClip;
import mchorse.bbs_mod.camera.clips.modifiers.DollyZoomClip;
import mchorse.bbs_mod.camera.clips.modifiers.DragClip;
import mchorse.bbs_mod.camera.clips.modifiers.LookClip;
import mchorse.bbs_mod.camera.clips.modifiers.MathClip;
import mchorse.bbs_mod.camera.clips.modifiers.OrbitClip;
import mchorse.bbs_mod.camera.clips.modifiers.RemapperClip;
import mchorse.bbs_mod.camera.clips.modifiers.ProceduralShakeClip;
import mchorse.bbs_mod.camera.clips.modifiers.ShakeClip;
import mchorse.bbs_mod.camera.clips.modifiers.TrackerClip;
import mchorse.bbs_mod.camera.clips.modifiers.TranslateClip;
import mchorse.bbs_mod.camera.clips.overwrite.DollyClip;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.clips.overwrite.KeyframeClip;
import mchorse.bbs_mod.camera.clips.overwrite.PathClip;
import mchorse.bbs_mod.camera.clips.screen.AtmosphereClip;
import mchorse.bbs_mod.camera.clips.screen.ChromaticAberrationClip;
import mchorse.bbs_mod.camera.clips.screen.CinematicClip;
import mchorse.bbs_mod.camera.clips.screen.ColorClip;
import mchorse.bbs_mod.camera.clips.screen.HalftoneClip;
import mchorse.bbs_mod.camera.clips.screen.ImpactFrameClip;
import mchorse.bbs_mod.camera.clips.screen.ShaderClip;
import mchorse.bbs_mod.camera.clips.screen.LensOpticsClip;
import mchorse.bbs_mod.camera.clips.screen.LetterboxClip;
import mchorse.bbs_mod.camera.clips.screen.MotionClip;
import mchorse.bbs_mod.camera.clips.screen.RetroClip;
import mchorse.bbs_mod.camera.clips.screen.VignetteClip;
import mchorse.bbs_mod.camera.clips.screen.RadialBlurClip;
import mchorse.bbs_mod.vfx.camera.FollowCurveClip;
import mchorse.bbs_mod.vfx.camera.ImpactClip;
import mchorse.bbs_mod.vfx.forms.BeamForm;
import mchorse.bbs_mod.vfx.forms.CurveForm;
import mchorse.bbs_mod.vfx.forms.DestructionBoxForm;
import mchorse.bbs_mod.vfx.forms.DomeForm;
import mchorse.bbs_mod.vfx.forms.ExplosionForm;
import mchorse.bbs_mod.vfx.forms.WindForm;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.entity.GunProjectileEntity;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.EventBus;
import mchorse.bbs_mod.api.FormPropertyAliases;
import mchorse.bbs_mod.api.events.BBSReadyEvent;
import mchorse.bbs_mod.api.events.RegisterActionClipsEvent;
import mchorse.bbs_mod.api.events.RegisterCameraClipsEvent;
import mchorse.bbs_mod.api.events.RegisterFormModifiersEvent;
import mchorse.bbs_mod.api.events.RegisterFormsEvent;
import mchorse.bbs_mod.api.events.RegisterKeyframeFactoriesEvent;
import mchorse.bbs_mod.api.events.RegisterSettingsEvent;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.vfx.forms.VfxKeyframeFactories;
import mchorse.bbs_mod.vfx.forms.VfxPoseFactories;
import mchorse.bbs_mod.api.events.RegisterSourcePacksEvent;
import mchorse.bbs_mod.film.ProjectManager;
import mchorse.bbs_mod.forms.FormArchitect;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.CensorForm;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.FxForm;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.ParticleForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.TrailForm;
import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.forms.lights.AmbientLightForm;
import mchorse.bbs_mod.forms.forms.lights.AreaLightForm;
import mchorse.bbs_mod.forms.forms.lights.PointLightForm;
import mchorse.bbs_mod.forms.forms.lights.SpotLightForm;
import mchorse.bbs_mod.forms.forms.lights.values.LightFactories;
import mchorse.bbs_mod.items.GunItem;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpManager;
import mchorse.bbs_mod.mcp.agent.McpAgentManager;
import mchorse.bbs_mod.mcp.tools.BbsCommonTools;
import mchorse.bbs_mod.mcp.tools.BbsRigMorphMcpTools;
import mchorse.bbs_mod.mcp.tools.McpAiPlayerTools;
import mchorse.bbs_mod.mcp.tools.MinecraftServerTools;
import net.fabricmc.api.EnvType;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.PlayerSnapLock;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.physics.BBSPhysics;
import mchorse.bbs_mod.physics.BBSPhysicsSettings;
import mchorse.bbs_mod.physics.actions.ImpulseActionClip;
import mchorse.bbs_mod.physics.actions.TearActionClip;
import mchorse.bbs_mod.physics.balloon.BalloonForm;
import mchorse.bbs_mod.physics.chain.ChainForm;
import mchorse.bbs_mod.physics.cloth.ClothForm;
import mchorse.bbs_mod.pov.actions.PovActionTimelineFactory;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.ISourcePack;
import mchorse.bbs_mod.utils.async.DataKeysCache;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.packs.DynamicSourcePack;
import mchorse.bbs_mod.resources.packs.ExternalAssetsSourcePack;
import mchorse.bbs_mod.resources.packs.FileSourcePack;
import mchorse.bbs_mod.resources.packs.InternalAssetsSourcePack;
import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.SettingsManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipFactory;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.factory.MapFactory;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.fabricmc.loader.api.FabricLoader;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.GameRegistries;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameRules;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class BBSMod implements ModInitializer
{
    public static final String MOD_ID = "bbs";

    public static final EventBus events = new EventBus();

    private static ActionManager actions;

    /* Important folders */
    private static File gameFolder;
    private static File assetsFolder;
    private static File settingsFolder;

    /* Core services */
    private static AssetProvider provider;
    private static DynamicSourcePack dynamicSourcePack;
    private static ExternalAssetsSourcePack originalSourcePack;

    /* Foundation services */
    private static SettingsManager settings;
    private static FormArchitect forms;

    /* Data */
    private static ProjectManager films;

    private static List<Runnable> runnables = new ArrayList<>();

    private static MapFactory<Clip, ClipFactoryData> factoryCameraClips;
    private static MapFactory<Clip, ClipFactoryData> factoryActionClips;

    public static final EntityType<ActorEntity> ACTOR_ENTITY = Registry.register(
        Registries.ENTITY_TYPE,
        Identifier.of(MOD_ID, "actor"),
        FabricEntityTypeBuilder.create(SpawnGroup.CREATURE, ActorEntity::new)
            .dimensions(EntityDimensions.fixed(0.6F, 1.8F))
            .trackRangeBlocks(256)
            .trackedUpdateRate(1)
            .build());

    public static final EntityType<GunProjectileEntity> GUN_PROJECTILE_ENTITY = Registry.register(
        Registries.ENTITY_TYPE,
        Identifier.of(MOD_ID, "gun_projectile"),
        FabricEntityTypeBuilder.create(SpawnGroup.CREATURE, GunProjectileEntity::new)
            .dimensions(EntityDimensions.fixed(0.25F, 0.25F))
            .trackRangeChunks(24)
            .trackedUpdateRate(1)
            .build());

    public static final Block MODEL_BLOCK = new ModelBlock(FabricBlockSettings.create()
        .noBlockBreakParticles()
        .dropsNothing()
        .noCollision()
        .nonOpaque()
        .notSolid()
        .strength(0F)
        /* The hitbox comes from the block entity, so the state's shape cache
         * must stay off — with it on, the per-block shape would never be asked. */
        .dynamicBounds()
        .luminance((state) -> state.get(ModelBlock.LIGHT_LEVEL)));
    public static final Block CHROMA_RED_BLOCK = createChromaBlock();
    public static final Block CHROMA_GREEN_BLOCK = createChromaBlock();
    public static final Block CHROMA_BLUE_BLOCK = createChromaBlock();
    public static final Block CHROMA_CYAN_BLOCK = createChromaBlock();
    public static final Block CHROMA_MAGENTA_BLOCK = createChromaBlock();
    public static final Block CHROMA_YELLOW_BLOCK = createChromaBlock();
    public static final Block CHROMA_BLACK_BLOCK = createChromaBlock();
    public static final Block CHROMA_WHITE_BLOCK = createChromaBlock();

    public static final BlockItem MODEL_BLOCK_ITEM = new BlockItem(MODEL_BLOCK, new Item.Settings());
    public static final GunItem GUN_ITEM = new GunItem(new Item.Settings().maxCount(1));
    /* Plain vanilla item on purpose: the region selection it drives lives entirely on the client,
     * so there is nothing for a custom Item subclass to hold (see StructureSelection). */
    public static final Item STRUCTURE_WAND_ITEM = new Item(new Item.Settings().maxCount(1));
    public static final BlockItem CHROMA_RED_BLOCK_ITEM = new BlockItem(CHROMA_RED_BLOCK, new Item.Settings());
    public static final BlockItem CHROMA_GREEN_BLOCK_ITEM = new BlockItem(CHROMA_GREEN_BLOCK, new Item.Settings());
    public static final BlockItem CHROMA_BLUE_BLOCK_ITEM = new BlockItem(CHROMA_BLUE_BLOCK, new Item.Settings());
    public static final BlockItem CHROMA_CYAN_BLOCK_ITEM = new BlockItem(CHROMA_CYAN_BLOCK, new Item.Settings());
    public static final BlockItem CHROMA_MAGENTA_BLOCK_ITEM = new BlockItem(CHROMA_MAGENTA_BLOCK, new Item.Settings());
    public static final BlockItem CHROMA_YELLOW_BLOCK_ITEM = new BlockItem(CHROMA_YELLOW_BLOCK, new Item.Settings());
    public static final BlockItem CHROMA_BLACK_BLOCK_ITEM = new BlockItem(CHROMA_BLACK_BLOCK, new Item.Settings());
    public static final BlockItem CHROMA_WHITE_BLOCK_ITEM = new BlockItem(CHROMA_WHITE_BLOCK, new Item.Settings());

    public static final GameRules.Key<GameRules.BooleanRule> BBS_EDITING_RULE = GameRuleRegistry.register("bbsEditing", GameRules.Category.MISC, GameRuleFactory.createBooleanRule(true));

    public static final BlockEntityType<ModelBlockEntity> MODEL_BLOCK_ENTITY = Registry.register(
        Registries.BLOCK_ENTITY_TYPE,
        Identifier.of(MOD_ID, "model_block_entity"),
        FabricBlockEntityTypeBuilder.create(ModelBlockEntity::new, MODEL_BLOCK).build()
    );

    public static final ItemGroup ITEM_GROUP = FabricItemGroup.builder()
        .icon(() -> createModelBlockStack(Link.assets("textures/icon.png")))
        .displayName(Text.translatable("itemGroup.bbs.main"))
        .entries((context, entries) ->
        {
            entries.add(createModelBlockStack(Link.assets("textures/model_block.png")));
            entries.add(CHROMA_RED_BLOCK_ITEM);
            entries.add(CHROMA_GREEN_BLOCK_ITEM);
            entries.add(CHROMA_BLUE_BLOCK_ITEM);
            entries.add(CHROMA_CYAN_BLOCK_ITEM);
            entries.add(CHROMA_MAGENTA_BLOCK_ITEM);
            entries.add(CHROMA_YELLOW_BLOCK_ITEM);
            entries.add(CHROMA_BLACK_BLOCK_ITEM);
            entries.add(CHROMA_WHITE_BLOCK_ITEM);
            entries.add(new ItemStack(GUN_ITEM));
            entries.add(new ItemStack(STRUCTURE_WAND_ITEM));
        })
        .build();

    public static final SoundEvent CLICK = registerSound("click");

    private static SoundEvent registerSound(String path)
    {
        Identifier id = Identifier.of(MOD_ID, path);

        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    private static File worldFolder;

    /** The running server, kept only so {@link GameRegistries} can reach its registries. */
    private static MinecraftServer server;

    private static Block createChromaBlock()
    {
        return new Block(FabricBlockSettings.create()
            .noBlockBreakParticles()
            .dropsNothing()
            .requiresTool()
            .strength(-1F, 3600000F));
    }

    private static ItemStack createModelBlockStack(Link texture)
    {
        ItemStack stack = new ItemStack(MODEL_BLOCK_ITEM);
        ModelBlockEntity entity = new ModelBlockEntity(BlockPos.ORIGIN, MODEL_BLOCK.getDefaultState());
        BillboardForm form = new BillboardForm();
        ModelProperties properties = entity.getProperties();

        form.transform.get().translate.set(0F, 0.5F, 0F);
        form.texture.set(texture);
        properties.setForm(form);
        properties.getTransformFirstPerson().translate.set(0F, 0F, -0.25F);

        NbtCompound compound = new NbtCompound();

        compound.putString("id", BlockEntityType.getId(MODEL_BLOCK_ENTITY).toString());
        DataStorageUtils.writeToNbtCompound(compound, "Properties", properties.toData());

        stack.set(DataComponentTypes.BLOCK_ENTITY_DATA, NbtComponent.of(compound));

        return stack;
    }

    /**
     * Main folder, where all the other folders are located.
     */
    public static File getGameFolder()
    {
        return gameFolder;
    }

    public static File getGamePath(String path)
    {
        return new File(gameFolder, path);
    }

    /**
     * Assets folder within game's folder. It's used to store any assets that can
     * be loaded by {@link #provider}.
     */
    public static File getAssetsFolder()
    {
        ISourcePack sourcePack = getDynamicSourcePack().getSourcePack();

        if (sourcePack instanceof ExternalAssetsSourcePack pack)
        {
            return pack.getFolder();
        }

        return assetsFolder;
    }

    public static File getAudioFolder()
    {
        return getAssetsPath("audio");
    }

    public static File getAssetsPath(String path)
    {
        return new File(getAssetsFolder(), path);
    }

    public static File getAudioCacheFolder()
    {
        return getSettingsPath("audio_cache");
    }

    public static File getThumbnailCacheFolder()
    {
        return getSettingsPath("thumbnail_cache");
    }

    /**
     * Config folder within game's folder. It's used to store any configuration
     * files.
     */
    public static File getSettingsFolder()
    {
        return settingsFolder;
    }

    public static File getSettingsPath(String path)
    {
        return new File(settingsFolder, path);
    }

    public static File getExportFolder()
    {
        return getGamePath("export");
    }

    public static ActionManager getActions()
    {
        return actions;
    }

    public static AssetProvider getProvider()
    {
        return provider;
    }

    public static DynamicSourcePack getDynamicSourcePack()
    {
        return dynamicSourcePack;
    }

    public static ExternalAssetsSourcePack getOriginalSourcePack()
    {
        return originalSourcePack;
    }

    public static SettingsManager getSettings()
    {
        return settings;
    }

    public static FormArchitect getForms()
    {
        return forms;
    }

    public static ProjectManager getFilms()
    {
        return films;
    }

    public static MapFactory<Clip, ClipFactoryData> getFactoryCameraClips()
    {
        return factoryCameraClips;
    }

    public static MapFactory<Clip, ClipFactoryData> getFactoryActionClips()
    {
        return factoryActionClips;
    }

    @Override
    public void onInitialize()
    {
        /* Core */
        gameFolder = FabricLoader.getInstance().getGameDir().toFile();
        assetsFolder = new File(gameFolder, "config/bbs/assets");
        settingsFolder = new File(gameFolder, "config/bbs/settings");

        assetsFolder.mkdirs();

        String bbsVersion = this.modVersion(MOD_ID);
        String mcVersion = this.modVersion("minecraft");
        String side = FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER ? "server" : "client";

        BBSLog.setContext("bbs", bbsVersion);
        BBSLog.setContext("mc", mcVersion);
        BBSLog.setContext("side", side);
        BBSLog.info("ENV", "STARTUP",
            "phase", "common",
            "bbs", bbsVersion,
            "mc", mcVersion,
            "side", side,
            "java", System.getProperty("java.version", "unknown"),
            "os", System.getProperty("os.name", "unknown"),
            "arch", System.getProperty("os.arch", "unknown"),
            "maxMemMb", Runtime.getRuntime().maxMemory() / (1024L * 1024L));

        FabricLoader.getInstance()
            .getEntrypointContainers("bbs-addon", BBSAddonMod.class)
            .forEach((container) ->
            {
                events.register(container.getEntrypoint());
            });

        actions = new ActionManager();

        originalSourcePack = new ExternalAssetsSourcePack(Link.ASSETS, assetsFolder).providesFiles();
        dynamicSourcePack = new DynamicSourcePack(originalSourcePack);
        provider = new AssetProvider();
        provider.register(dynamicSourcePack);
        provider.register(new InternalAssetsSourcePack());
        provider.register(new FileSourcePack());

        events.post(new RegisterSourcePacksEvent(provider));

        /* Before the forms, because a form of an addon's may well animate a value type of
         * the same addon's. */
        KeyframeFactories.setup();
        LightFactories.register();
        VfxKeyframeFactories.register();
        VfxPoseFactories.register();

        events.post(new RegisterKeyframeFactoriesEvent());

        settings = new SettingsManager();
        registerPhysicsAliases();

        this.registerBuiltInForms();
        this.registerClipFactories();

        PovActionTimelineFactory.setup();

        setupConfig(Icons.SETTINGS, "bbs", new File(settingsFolder, "bbs.json"), BBSSettings::register);
        setupConfig(Icons.PHYSICS, BBSPhysics.MOD_ID, new File(settingsFolder, "bbs_physics.json"), BBSPhysicsSettings::register);

        events.post(new RegisterSettingsEvent());

        /* Networking */
        ServerNetwork.setup();

        /* Commands */
        CommandRegistrationCallback.EVENT.register(BBSCommands::register);

        /* Event listener */
        this.registerEvents();

        /* Entities & blocks */
        this.registerRegistryEntries();

        McpManager.getInstance().setDedicatedServerMode(FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER);
        MinecraftServerTools.register(McpManager.getInstance().getRegistry());
        McpAiPlayerTools.register(McpManager.getInstance().getRegistry());
        BbsCommonTools.register(McpManager.getInstance().getRegistry());
        BbsRigMorphMcpTools.register(McpManager.getInstance().getRegistry());

        events.post(new BBSReadyEvent());
    }


    private String modVersion(String modId)
    {
        return FabricLoader.getInstance()
            .getModContainer(modId)
            .map((container) -> container.getMetadata().getVersion().getFriendlyString())
            .orElse("unknown");
    }


    private void registerBuiltInForms()
    {
        forms = new FormArchitect();
        forms
            .register(Link.bbs("billboard"), BillboardForm.class, null)
            .register(Link.bbs("video"), VideoForm.class, null)
            .register(Link.bbs("label"), LabelForm.class, null)
            .register(Link.bbs("model"), ModelForm.class, null)
            .register(Link.bbs("particle"), ParticleForm.class, null)
            .register(Link.bbs("extruded"), ExtrudedForm.class, null)
            .register(Link.bbs("block"), BlockForm.class, null)
            .register(Link.bbs("item"), ItemForm.class, null)
            .register(Link.bbs("anchor"), AnchorForm.class, null)
            .register(Link.bbs("mob"), MobForm.class, null)
            .register(Link.bbs("vanilla_particles"), VanillaParticleForm.class, null)
            .register(Link.bbs("trail"), TrailForm.class, null)
            .register(Link.bbs("fx"), FxForm.class, null)
            .register(Link.bbs("framebuffer"), FramebufferForm.class, null)
            .register(Link.bbs("censor"), CensorForm.class, null)
            .register(Link.bbs("structure"), StructureForm.class, null)
            .register(Link.bbs("point_light"), PointLightForm.class, null)
            .register(Link.bbs("spot_light"), SpotLightForm.class, null)
            .register(Link.bbs("area_light"), AreaLightForm.class, null)
            .register(Link.bbs("ambient_light"), AmbientLightForm.class, null)
            .register(new Link(BBSPhysics.MOD_ID, "cloth"), ClothForm.class, null)
            .register(new Link(BBSPhysics.MOD_ID, "balloon"), BalloonForm.class, null)
            .register(new Link(BBSPhysics.MOD_ID, "chain"), ChainForm.class, null)
            .register(Link.bbs("curve"), CurveForm.class, null)
            .register(Link.bbs("beam"), BeamForm.class, null)
            .register(Link.bbs("dome"), DomeForm.class, null)
            .register(Link.bbs("wind"), WindForm.class, null)
            .register(Link.bbs("destruction_box"), DestructionBoxForm.class, null)
            .register(Link.bbs("explosion"), ExplosionForm.class, null);

        events.post(new RegisterFormsEvent(forms));
        events.post(new RegisterFormModifiersEvent());

        films = new ProjectManager(() -> new File(worldFolder, "bbs/projects"));
    }


    private void registerClipFactories()
    {
        factoryCameraClips = new ClipFactory()
            .register(Link.bbs("idle"), IdleClip.class, new ClipFactoryData(Icons.FRUSTUM, 0x159e64)
                .withConverter(Link.bbs("dolly"), new IdleToDollyConverter())
                .withConverter(Link.bbs("path"), new IdleToPathConverter())
                .withConverter(Link.bbs("keyframe"), new IdleToKeyframeConverter()))
            .register(Link.bbs("dolly"), DollyClip.class, new ClipFactoryData(Icons.CAMERA, 0xffa500)
                .withConverter(Link.bbs("idle"), IdleConverter.CONVERTER)
                .withConverter(Link.bbs("path"), new DollyToPathConverter())
                .withConverter(Link.bbs("keyframe"), new DollyToKeyframeConverter()))
            .register(Link.bbs("path"), PathClip.class, new ClipFactoryData(Icons.GALLERY, 0x6820ad)
                .withConverter(Link.bbs("idle"), IdleConverter.CONVERTER)
                .withConverter(Link.bbs("dolly"), new PathToDollyConverter())
                .withConverter(Link.bbs("keyframe"), new PathToKeyframeConverter()))
            .register(Link.bbs("keyframe"), KeyframeClip.class, new ClipFactoryData(Icons.CURVES, 0xde2e9f)
                .withConverter(Link.bbs("idle"), IdleConverter.CONVERTER))
            .register(Link.bbs("translate"), TranslateClip.class, new ClipFactoryData(Icons.UPLOAD, 0x4ba03e))
            .register(Link.bbs("angle"), AngleClip.class, new ClipFactoryData(Icons.ARC, 0xd77a0a))
            .register(Link.bbs("drag"), DragClip.class, new ClipFactoryData(Icons.FADING, 0x4baff7))
            .register(Link.bbs("shake"), ShakeClip.class, new ClipFactoryData(Icons.EXCHANGE, 0x159e64))
            .register(Link.bbs("procedural_shake"), ProceduralShakeClip.class, new ClipFactoryData(Icons.EXCHANGE, 0x950347))
            .register(Link.bbs("math"), MathClip.class, new ClipFactoryData(Icons.GRAPH, 0x6820ad))
            .register(Link.bbs("look"), LookClip.class, new ClipFactoryData(Icons.VISIBLE, 0x197fff))
            .register(Link.bbs("orbit"), OrbitClip.class, new ClipFactoryData(Icons.GLOBE, 0xd82253))
            .register(Link.bbs("remapper"), RemapperClip.class, new ClipFactoryData(Icons.TIME, 0x222222))
            .register(Link.bbs("audio"), AudioClip.class, new ClipFactoryData(Icons.SOUND, 0xffc825))
            .register(Link.bbs("subtitle"), SubtitleClip.class, new ClipFactoryData(Icons.FONT, 0x888899))
            .register(Link.bbs("image"), ImageClip.class, new ClipFactoryData(Icons.PICTURE, 0x2d4fd2))
            .register(Link.bbs("video"), VideoClip.class, new ClipFactoryData(Icons.VIDEO_CAMERA, 0xd21f3c))
            .register(Link.bbs("curve"), CurveClip.class, new ClipFactoryData(Icons.ARC, 0xff1493))
            .register(Link.bbs("tracker"), TrackerClip.class, new ClipFactoryData(Icons.USER, 0xffffff))
            .register(Link.bbs("dolly_zoom"), DollyZoomClip.class, new ClipFactoryData(Icons.FILTER, 0x7d56c9))
            .register(Link.bbs("color"), ColorClip.class, new ClipFactoryData(Icons.IMAGE, 0x4488ff))
            .register(Link.bbs("letterbox"), LetterboxClip.class, new ClipFactoryData(Icons.FULLSCREEN, 0x222222))
            .register(Link.bbs("vignette"), VignetteClip.class, new ClipFactoryData(Icons.CIRCLE, 0x333333))
            .register(Link.bbs("halftone"), HalftoneClip.class, new ClipFactoryData(Icons.MORE, 0x111111))
            .register(Link.bbs("cinematic"), CinematicClip.class, new ClipFactoryData(Icons.CAMERA, 0xff8800).hidden())
            .register(Link.bbs("radial_blur"), RadialBlurClip.class, new ClipFactoryData(Icons.SPHERE, 0x8844aa))
            .register(Link.bbs("lens_optics"), LensOpticsClip.class, new ClipFactoryData(Icons.CAMERA, 0xff8800))
            .register(Link.bbs("chromatic_aberration"), ChromaticAberrationClip.class, new ClipFactoryData(Icons.FILTER, 0xcc3388))
            .register(Link.bbs("retro"), RetroClip.class, new ClipFactoryData(Icons.FILM, 0xcc7722))
            .register(Link.bbs("atmosphere"), AtmosphereClip.class, new ClipFactoryData(Icons.GLOBE, 0x3399cc))
            .register(Link.bbs("motion"), MotionClip.class, new ClipFactoryData(Icons.FADING, 0x66aa44))
            .register(Link.bbs("impact"), ImpactClip.class, new ClipFactoryData(Icons.FOUR_STAR, 0xe65b06))
            .register(Link.bbs("follow_curve"), FollowCurveClip.class, new ClipFactoryData(Icons.CURVES, 0x3ec6ff))
            .register(Link.bbs("impact_frame"), ImpactFrameClip.class, new ClipFactoryData(Icons.LIGHT, 0xee2244).hidden())
            .register(Link.bbs("shader"), ShaderClip.class, new ClipFactoryData(Icons.FILTER, 0x44ccff))
            .register(Link.bbs("pov"), PovClip.class, new ClipFactoryData(Icons.VISIBLE, 0x55AAFF));

        events.post(new RegisterCameraClipsEvent(factoryCameraClips));

        factoryActionClips = new ClipFactory()
            .register(Link.bbs("chat"), ChatActionClip.class, new ClipFactoryData(Icons.BUBBLE, Colors.YELLOW).hidden())
            .register(Link.bbs("command"), CommandActionClip.class, new ClipFactoryData(Icons.PROPERTIES, Colors.ACTIVE))
            .register(Link.bbs("place_block"), PlaceBlockActionClip.class, new ClipFactoryData(Icons.BLOCK, Colors.INACTIVE))
            .register(Link.bbs("interact_block"), InteractBlockActionClip.class, new ClipFactoryData(Icons.FULLSCREEN, Colors.MAGENTA))
            .register(Link.bbs("break_block"), BreakBlockActionClip.class, new ClipFactoryData(Icons.BULLET, Colors.GREEN))
            .register(Link.bbs("use_item"), UseItemActionClip.class, new ClipFactoryData(Icons.POINTER, Colors.BLUE))
            .register(Link.bbs("use_block_item"), UseBlockItemActionClip.class, new ClipFactoryData(Icons.BUCKET, Colors.CYAN))
            .register(Link.bbs("release_use_item"), ReleaseUseItemActionClip.class, new ClipFactoryData(Icons.ARROW_UP, 0x9457ff))
            .register(Link.bbs("drop_item"), ItemDropActionClip.class, new ClipFactoryData(Icons.ARROW_DOWN, Colors.DEEP_PINK))
            .register(Link.bbs("attack"), AttackActionClip.class, new ClipFactoryData(Icons.DROP, Colors.RED))
            .register(Link.bbs("damage"), DamageActionClip.class, new ClipFactoryData(Icons.SKULL, Colors.CURSOR))
            .register(Link.bbs("swipe"), SwipeActionClip.class, new ClipFactoryData(Icons.LIMB, Colors.ORANGE))
            .register(new Link(BBSPhysics.MOD_ID, "impulse"), ImpulseActionClip.class, new ClipFactoryData(Icons.SHARD, 0xff9500))
            .register(new Link(BBSPhysics.MOD_ID, "tear"), TearActionClip.class, new ClipFactoryData(Icons.CUT, 0xff4444));

        events.post(new RegisterActionClipsEvent(factoryActionClips));
    }


    private void registerRegistryEntries()
    {
        FabricDefaultAttributeRegistry.register(ACTOR_ENTITY, ActorEntity.createActorAttributes());

        Registry.register(Registries.BLOCK, Identifier.of(MOD_ID, "model"), MODEL_BLOCK);
        Registry.register(Registries.BLOCK, Identifier.of(MOD_ID, "chroma_red"), CHROMA_RED_BLOCK);
        Registry.register(Registries.BLOCK, Identifier.of(MOD_ID, "chroma_green"), CHROMA_GREEN_BLOCK);
        Registry.register(Registries.BLOCK, Identifier.of(MOD_ID, "chroma_blue"), CHROMA_BLUE_BLOCK);
        Registry.register(Registries.BLOCK, Identifier.of(MOD_ID, "chroma_cyan"), CHROMA_CYAN_BLOCK);
        Registry.register(Registries.BLOCK, Identifier.of(MOD_ID, "chroma_magenta"), CHROMA_MAGENTA_BLOCK);
        Registry.register(Registries.BLOCK, Identifier.of(MOD_ID, "chroma_yellow"), CHROMA_YELLOW_BLOCK);
        Registry.register(Registries.BLOCK, Identifier.of(MOD_ID, "chroma_black"), CHROMA_BLACK_BLOCK);
        Registry.register(Registries.BLOCK, Identifier.of(MOD_ID, "chroma_white"), CHROMA_WHITE_BLOCK);

        Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "model"), MODEL_BLOCK_ITEM);
        Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "gun"), GUN_ITEM);
        Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "structure_wand"), STRUCTURE_WAND_ITEM);
        Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "chroma_red"), CHROMA_RED_BLOCK_ITEM);
        Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "chroma_green"), CHROMA_GREEN_BLOCK_ITEM);
        Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "chroma_blue"), CHROMA_BLUE_BLOCK_ITEM);
        Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "chroma_cyan"), CHROMA_CYAN_BLOCK_ITEM);
        Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "chroma_magenta"), CHROMA_MAGENTA_BLOCK_ITEM);
        Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "chroma_yellow"), CHROMA_YELLOW_BLOCK_ITEM);
        Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "chroma_black"), CHROMA_BLACK_BLOCK_ITEM);
        Registry.register(Registries.ITEM, Identifier.of(MOD_ID, "chroma_white"), CHROMA_WHITE_BLOCK_ITEM);

        Registry.register(Registries.ITEM_GROUP, Identifier.of(MOD_ID, "main"), ITEM_GROUP);
    }

    private void registerEvents()
    {
        /* The server's registries, for the vanilla codecs BBS serializes data with — an enchanted
         * item can be neither written nor read without them, and only with the set that owns it
         * (see GameRegistries). Registered on both sides; the client adds its own in BBSModClient,
         * ahead of this one, and the thread decides between them. */
        GameRegistries.addSource(new GameRegistries.Source()
        {
            @Override
            public RegistryWrapper.WrapperLookup lookup()
            {
                return server == null ? null : server.getRegistryManager();
            }

            @Override
            public boolean isOwnThread()
            {
                return server != null && server.isOnThread();
            }
        });

        ServerEntityEvents.ENTITY_LOAD.register((entity, world) ->
        {
            if (entity instanceof ServerPlayerEntity player)
            {
                Morph morph = Morph.getMorph(player);

                ServerNetwork.sendMorphToTracked(player, morph.getForm());
            }
        });

        ServerLifecycleEvents.SERVER_STARTED.register((event) ->
        {
            worldFolder = event.getSavePath(WorldSavePath.ROOT).toFile();
            DataKeysCache.clear();
            server = event;
            McpDispatcher.setServer(event);
            actions.recoverPersistedDamage(event);

            if (FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER)
            {
                McpManager.getInstance().syncWithSettings();
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, srv) ->
        {
            PlayerSnapLock.onPlayerJoin(handler.getPlayer());
            ServerNetwork.sendHandshake(srv, sender);
            McpAgentManager.getInstance().onPlayerJoin(handler.getPlayer());
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
        {
            PlayerSnapLock.onPlayerDisconnect(handler.getPlayer());
            actions.stopFor(handler.getPlayer());
        });

        ActionHandler.registerHandlers(actions);

        ServerTickEvents.START_SERVER_TICK.register((server) ->
        {
            actions.tick();
        });

        ServerTickEvents.END_SERVER_TICK.register((server) ->
        {
            for (Runnable runnable : runnables)
            {
                runnable.run();
            }

            runnables.clear();
            McpAgentManager.getInstance().tick(server);
        });

        ServerLifecycleEvents.SERVER_STOPPING.register((stopping) ->
        {
            actions.reset();
            PlayerSnapLock.onServerStopping(stopping);
            McpAgentManager.getInstance().onServerStopping(stopping);
        });

        ServerWorldEvents.UNLOAD.register((srv, world) ->
        {
            McpAgentManager.getInstance().onWorldUnload(world);
        });

        ServerLifecycleEvents.SERVER_STOPPED.register((stopped) ->
        {
            DataKeysCache.clear();
            actions.reset();
            ServerNetwork.reset();

            if (BBSMod.server == stopped)
            {
                BBSMod.server = null;
                McpDispatcher.setServer(null);
            }

            if (FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER)
            {
                McpManager.getInstance().stop();
            }
        });

        EntityTrackingEvents.START_TRACKING.register((trackedEntity, player) ->
        {
            runnables.add(() ->
            {
                if (trackedEntity instanceof ServerPlayerEntity playerTwo)
                {
                    Morph morph = Morph.getMorph(trackedEntity);

                    if (morph != null)
                    {
                        ServerNetwork.sendMorph(player, playerTwo.getId(), morph.getForm());
                    }
                }
            });
        });
    }

    public static Settings setupConfig(Icon icon, String id, File destination, Consumer<SettingsBuilder> registerer)
    {
        SettingsBuilder builder = new SettingsBuilder(icon, id, destination);
        Settings settings = builder.getConfig();

        registerer.accept(builder);

        BBSMod.settings.modules.put(settings.getId(), settings);
        BBSMod.settings.load(settings, settings.file);

        return settings;
    }


    private static void registerPhysicsAliases()
    {
        FormPropertyAliases.register("bbs_physics_authority", "bbs_physics:authority");
        FormPropertyAliases.register("bbs_physics_body", "bbs_physics:body");
        FormPropertyAliases.register("bbs_physics_body_angular_damping", "bbs_physics:body_angular_damping");
        FormPropertyAliases.register("bbs_physics_body_friction", "bbs_physics:body_friction");
        FormPropertyAliases.register("bbs_physics_body_gravity", "bbs_physics:body_gravity");
        FormPropertyAliases.register("bbs_physics_body_linear_damping", "bbs_physics:body_linear_damping");
        FormPropertyAliases.register("bbs_physics_body_mass", "bbs_physics:body_mass");
        FormPropertyAliases.register("bbs_physics_body_restitution", "bbs_physics:body_restitution");
        FormPropertyAliases.register("bbs_physics_chain", "bbs_physics:chain");
        FormPropertyAliases.register("bbs_physics_chain_bend", "bbs_physics:chain_bend");
        FormPropertyAliases.register("bbs_physics_chain_damping", "bbs_physics:chain_damping");
        FormPropertyAliases.register("bbs_physics_chain_falloff", "bbs_physics:chain_falloff");
        FormPropertyAliases.register("bbs_physics_chain_gravity", "bbs_physics:chain_gravity");
        FormPropertyAliases.register("bbs_physics_chain_mass", "bbs_physics:chain_mass");
        FormPropertyAliases.register("bbs_physics_chain_stiffness", "bbs_physics:chain_stiffness");
        FormPropertyAliases.register("bbs_physics_collision", "bbs_physics:collision");
        FormPropertyAliases.register("bbs_physics_destruction", "bbs_physics:destruction");
        FormPropertyAliases.register("bbs_physics_ragdoll", "bbs_physics:ragdoll");
        FormPropertyAliases.register("bbs_physics_ragdoll_damping", "bbs_physics:ragdoll_damping");
        FormPropertyAliases.register("bbs_physics_ragdoll_friction", "bbs_physics:ragdoll_friction");
        FormPropertyAliases.register("bbs_physics_ragdoll_gravity", "bbs_physics:ragdoll_gravity");
        FormPropertyAliases.register("bbs_physics_ragdoll_mass", "bbs_physics:ragdoll_mass");
        FormPropertyAliases.register("bbs_physics_ragdoll_muscle_damping", "bbs_physics:ragdoll_muscle_damping");
        FormPropertyAliases.register("bbs_physics_ragdoll_muscles", "bbs_physics:ragdoll_muscles");
    }
}
