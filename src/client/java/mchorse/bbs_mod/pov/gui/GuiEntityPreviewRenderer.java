package mchorse.bbs_mod.pov.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.client.PreviewSnap;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.CharacterKeyframes;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.IPosedForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.utils.joml.Vectors;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.block.entity.BannerBlockEntityRenderer;
import net.minecraft.client.render.entity.model.BookModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.model.ModelLoader;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BannerPatternsComponent;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.DonkeyEntity;
import net.minecraft.entity.passive.HorseColor;
import net.minecraft.entity.passive.HorseEntity;
import net.minecraft.entity.passive.HorseMarking;
import net.minecraft.entity.passive.MuleEntity;
import net.minecraft.item.BannerItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/**
 * Renders 3D previews inside POV GUI screens: Player in {@code inventory},
 * Horse/Donkey in {@code horse}/{@code donkey}, opening Book in {@code enchanting_table},
 * Banner in {@code loom}, and rotating Armor Stand in {@code smithing_table}.
 */
public final class GuiEntityPreviewRenderer
{
    private static final Identifier ENCHANT_BOOK_TEX = Identifier.ofVanilla("textures/entity/enchanting_table_book.png");
    private static final StubEntity PREVIEW_STUB = new StubEntity();

    private static BookModel bookModel;
    private static ModelPart bannerFlagPart;
    private static ArmorStandEntity armorStandPreview;
    private static HorseEntity horsePreview;
    private static DonkeyEntity donkeyPreview;
    private static MuleEntity mulePreview;
    private static AbstractHorseEntity skeletonHorsePreview;
    private static AbstractHorseEntity zombieHorsePreview;
    private static Form cachedSourceForm;
    private static Form cachedPreviewForm;
    private static int previewCopyAge;
    private static int lastPreviewUpdateTick = Integer.MIN_VALUE;


    /**
     * Renders the 3D player doll looking toward {@code (cursorScreenX, cursorScreenY)} inside inventory screens.
     */
    public static void renderPlayerPreview(DrawContext drawContext, MinecraftClient mc,
        int x1, int y1, int x2, int y2, int size, float cursorScreenX, float cursorScreenY)
    {
        renderPlayerPreview(drawContext, mc, null, 0F, x1, y1, x2, y2, size, cursorScreenX, cursorScreenY);
    }


    /**
     * Renders the replay's 3D form (or local player fallback) looking toward {@code (cursorScreenX, cursorScreenY)}.
     */
    public static void renderPlayerPreview(DrawContext drawContext, MinecraftClient mc, Character replay, float exactTick,
        int x1, int y1, int x2, int y2, int size, float cursorScreenX, float cursorScreenY)
    {
        if (drawContext == null || mc == null)
        {
            return;
        }

        Form baseForm = replay != null ? replay.form.get() : null;

        if (baseForm != null)
        {
            renderFormPreview(drawContext, mc, replay, exactTick, x1, y1, x2, y2, size, cursorScreenX, cursorScreenY);

            return;
        }

        if (mc.player != null)
        {
            renderLivingPreview(drawContext, mc.player, x1, y1, x2, y2, size, cursorScreenX, cursorScreenY);
        }
    }


    /**
     * Renders the 3D horse/donkey/mule preview in {@code horse}/{@code donkey} screens
     * supporting all 35 {@link HorseColor} x {@link HorseMarking} variants.
     */
    public static void renderMountPreview(DrawContext drawContext, MinecraftClient mc,
        String mountType, int variant, boolean hasChest,
        int x1, int y1, int x2, int y2, float cursorScreenX, float cursorScreenY)
    {
        if (drawContext == null || mc == null || mc.world == null)
        {
            return;
        }

        AbstractHorseEntity entity = resolvePreviewMount(mc, mountType, variant, hasChest);

        if (entity != null)
        {
            renderLivingPreview(drawContext, entity, x1, y1, x2, y2, 17, cursorScreenX, cursorScreenY);
        }
    }


    private static void renderFormPreview(DrawContext drawContext, MinecraftClient mc, Character replay,
        float exactTick, int x1, int y1, int x2, int y2, int size, float cursorScreenX, float cursorScreenY)
    {
        Form previewForm = resolvePreviewForm(replay, exactTick);

        if (previewForm == null || FormUtilsClient.getRenderer(previewForm) == null)
        {
            if (mc.player != null)
            {
                renderLivingPreview(drawContext, mc.player, x1, y1, x2, y2, size, cursorScreenX, cursorScreenY);
            }

            return;
        }

        float cx = (x1 + x2) * 0.5F;
        float cy = (y1 + y2) * 0.5F;
        float atanX = (float) Math.atan((cx - cursorScreenX) / 40.0F);
        float atanY = (float) Math.atan((cy - cursorScreenY) / 40.0F);

        preparePreviewStub(mc, replay, exactTick, previewForm, atanX, atanY);

        MatrixStack matrices = drawContext.getMatrices();

        drawContext.draw();
        RenderSystem.depthMask(true);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.setupLevelDiffuseLighting(
            new Vector3f(0F, 1F, -0.2F).normalize(),
            new Vector3f(-0.85F, 0.85F, 1F).normalize()
        );

        matrices.push();
        matrices.translate(cx, cy + size * 0.9625F, 50.0F);
        matrices.scale(size, -size, size);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-atanY * 20.0F));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-atanX * 20.0F));
        matrices.peek().getNormalMatrix().getScale(Vectors.EMPTY_3F);
        matrices.peek().getNormalMatrix().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

        try
        {
            FormRenderingContext formContext = new FormRenderingContext()
                .set(FormRenderType.ENTITY, PREVIEW_STUB, matrices, LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, 1F)
                .inUI();

            if (mc.gameRenderer != null && mc.gameRenderer.getCamera() != null)
            {
                formContext.camera(mc.gameRenderer.getCamera());
            }

            FormUtilsClient.render(previewForm, formContext);
            drawContext.draw();
        }
        finally
        {
            matrices.pop();
            DiffuseLighting.enableGuiDepthLighting();
            RenderSystem.depthMask(true);
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
        }
    }


    private static Form resolvePreviewForm(Character replay, float exactTick)
    {
        Form baseForm = replay.form.get();

        if (baseForm == null)
        {
            cachedSourceForm = null;
            cachedPreviewForm = null;

            return null;
        }

        previewCopyAge += 1;

        if (cachedSourceForm != baseForm || cachedPreviewForm == null || previewCopyAge >= 20)
        {
            cachedSourceForm = baseForm;
            cachedPreviewForm = FormUtils.copy(baseForm);
            previewCopyAge = 0;
        }

        if (cachedPreviewForm != null)
        {
            replay.properties.applyProperties(cachedPreviewForm, exactTick);
            cachedPreviewForm.transform.set(new Transform());
            cachedPreviewForm.transformOverlay.set(new Transform());
            cachedPreviewForm.additionalTransforms.clear();
            cachedPreviewForm.additionalOverlays.clear();

            if (cachedPreviewForm instanceof IPosedForm posed)
            {
                posed.getPose().set(new Pose());
                posed.getPoseOverlay().set(new Pose());
            }
        }

        return cachedPreviewForm;
    }


    private static void preparePreviewStub(MinecraftClient mc, Character replay, float exactTick,
        Form previewForm, float atanX, float atanY)
    {
        PREVIEW_STUB.setWorld(mc.world);
        PREVIEW_STUB.setForm(previewForm);
        PREVIEW_STUB.setSneaking(false);
        PREVIEW_STUB.setSprinting(false);
        PREVIEW_STUB.setOnGround(true);

        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            PREVIEW_STUB.setEquipmentStack(slot, ItemStack.EMPTY);
        }

        for (int i = 0; i < CharacterKeyframes.HOTBAR_SIZE; i++)
        {
            PREVIEW_STUB.setHotbarStack(i, ItemStack.EMPTY);
        }

        replay.keyframes.applyEquipment(exactTick, PREVIEW_STUB);

        float bodyYaw = 180.0F + atanX * 20.0F;
        float headYaw = 180.0F + atanX * 40.0F;
        float pitch = -atanY * 20.0F;

        PREVIEW_STUB.setBodyYaw(bodyYaw);
        PREVIEW_STUB.setPrevBodyYaw(bodyYaw);
        PREVIEW_STUB.setHeadYaw(headYaw);
        PREVIEW_STUB.setPrevHeadYaw(headYaw);
        PREVIEW_STUB.setYaw(headYaw);
        PREVIEW_STUB.setPrevYaw(headYaw);
        PREVIEW_STUB.setPitch(pitch);
        PREVIEW_STUB.setPrevPitch(pitch);

        int intTick = (int) Math.floor(exactTick);

        if (previewForm instanceof MobForm || intTick != lastPreviewUpdateTick)
        {
            lastPreviewUpdateTick = intTick;
            previewForm.update(PREVIEW_STUB);
        }
    }


    private static void renderLivingPreview(DrawContext drawContext, LivingEntity entity,
        int x1, int y1, int x2, int y2, int size, float cursorScreenX, float cursorScreenY)
    {
        float cx = (x1 + x2) * 0.5F;
        float cy = (y1 + y2) * 0.5F;
        float atanX = (float) Math.atan((cx - cursorScreenX) / 40.0F);
        float atanY = (float) Math.atan((cy - cursorScreenY) / 40.0F);
        Quaternionf bodyRot = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf cameraRot = new Quaternionf().rotateX(atanY * 20.0F * 0.017453292F);

        bodyRot.mul(cameraRot);

        float prevBodyYaw = entity.bodyYaw;
        float prevYaw = entity.getYaw();
        float prevPitch = entity.getPitch();
        float prevHeadYaw = entity.headYaw;
        float prevPrevHeadYaw = entity.prevHeadYaw;

        entity.bodyYaw = 180.0F + atanX * 20.0F;
        entity.setYaw(180.0F + atanX * 40.0F);
        entity.setPitch(-atanY * 20.0F);
        entity.headYaw = entity.getYaw();
        entity.prevHeadYaw = entity.getYaw();

        float scale = entity.getScale();
        Vector3f offset = new Vector3f(0F, entity.getHeight() * 0.5F + 0.0625F * scale, 0F);
        boolean wasSnapActive = PreviewSnap.active;

        drawContext.draw();
        RenderSystem.depthMask(true);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
        PreviewSnap.active = false;

        try
        {
            InventoryScreen.drawEntity(drawContext, cx, cy, size / scale, offset, bodyRot, cameraRot, entity);
        }
        finally
        {
            PreviewSnap.active = wasSnapActive;
            entity.bodyYaw = prevBodyYaw;
            entity.setYaw(prevYaw);
            entity.setPitch(prevPitch);
            entity.headYaw = prevHeadYaw;
            entity.prevHeadYaw = prevPrevHeadYaw;
        }

        RenderSystem.depthMask(true);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
    }


    /**
     * Renders the 3D rotating {@link BookModel} above the enchanting table slots.
     */
    public static void renderEnchantingBook(DrawContext drawContext, MinecraftClient mc, int guiX, int guiY, float openness, float pageFlip)
    {
        if (drawContext == null || mc == null)
        {
            return;
        }

        if (bookModel == null && mc.getEntityModelLoader() != null)
        {
            bookModel = new BookModel(mc.getEntityModelLoader().getModelPart(EntityModelLayers.BOOK));
        }

        if (bookModel == null)
        {
            return;
        }

        MatrixStack matrices = drawContext.getMatrices();

        drawContext.draw();
        DiffuseLighting.method_34742();
        matrices.push();
        matrices.translate(guiX + 33F, guiY + 31F, 100F);
        matrices.scale(30F, 30F, -30F);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180F));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(20F));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(30F));
        bookModel.setPageAngles(0F, 0F, pageFlip, openness);

        VertexConsumer consumer = mc.getBufferBuilders().getEntityVertexConsumers().getBuffer(bookModel.getLayer(ENCHANT_BOOK_TEX));

        bookModel.renderBook(matrices, consumer, 0xF000F0, OverlayTexture.DEFAULT_UV, 0xFFFFFFFF);
        drawContext.draw();
        matrices.pop();
        DiffuseLighting.enableGuiDepthLighting();
    }


    /**
     * Renders the 3D banner result preview inside the {@code loom} screen.
     */
    public static void renderLoomBanner(DrawContext drawContext, MinecraftClient mc, ItemStack resultStack, int guiX, int guiY)
    {
        if (drawContext == null || mc == null || resultStack == null || resultStack.isEmpty() || !(resultStack.getItem() instanceof BannerItem bannerItem))
        {
            return;
        }

        if (bannerFlagPart == null && mc.getEntityModelLoader() != null)
        {
            bannerFlagPart = mc.getEntityModelLoader().getModelPart(EntityModelLayers.BANNER).getChild("flag");
        }

        if (bannerFlagPart == null)
        {
            return;
        }

        BannerPatternsComponent patterns = resultStack.getOrDefault(DataComponentTypes.BANNER_PATTERNS, BannerPatternsComponent.DEFAULT);
        DyeColor baseColor = bannerItem.getColor();
        MatrixStack matrices = drawContext.getMatrices();

        drawContext.draw();
        DiffuseLighting.method_34742();
        matrices.push();
        matrices.translate(guiX + 151F, guiY + 20F, 100F);
        matrices.scale(24F, 24F, -24F);
        matrices.translate(0.5F, 0.5F, 0.5F);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));
        bannerFlagPart.pitch = 0F;
        bannerFlagPart.pivotY = -32F;

        BannerBlockEntityRenderer.renderCanvas(
            matrices,
            mc.getBufferBuilders().getEntityVertexConsumers(),
            0xF000F0,
            OverlayTexture.DEFAULT_UV,
            bannerFlagPart,
            ModelLoader.BANNER_BASE,
            true,
            baseColor,
            patterns
        );
        drawContext.draw();
        matrices.pop();
        DiffuseLighting.enableGuiDepthLighting();
    }


    /**
     * Renders the rotating 3D {@link ArmorStandEntity} preview in the {@code smithing_table} screen.
     */
    public static void renderSmithingArmorStand(DrawContext drawContext, MinecraftClient mc, ItemStack previewArmor, int guiX, int guiY, float exactTick)
    {
        if (drawContext == null || mc == null || mc.world == null)
        {
            return;
        }

        if (armorStandPreview == null || armorStandPreview.getWorld() != mc.world)
        {
            armorStandPreview = new ArmorStandEntity(mc.world, 0D, 0D, 0D);
            armorStandPreview.setHideBasePlate(true);
            armorStandPreview.setShowArms(true);
        }

        armorStandPreview.equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
        armorStandPreview.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
        armorStandPreview.equipStack(EquipmentSlot.LEGS, ItemStack.EMPTY);
        armorStandPreview.equipStack(EquipmentSlot.FEET, ItemStack.EMPTY);

        if (previewArmor != null && !previewArmor.isEmpty())
        {
            EquipmentSlot slot = armorStandPreview.getPreferredEquipmentSlot(previewArmor);

            if (slot.isArmorSlot())
            {
                armorStandPreview.equipStack(slot, previewArmor);
            }
        }

        float yaw = 210F + (exactTick * 2F) % 360F;
        Quaternionf rot = new Quaternionf().rotateXYZ(0.43633232F, (float) Math.toRadians(yaw), (float) Math.PI);

        armorStandPreview.bodyYaw = 0F;
        armorStandPreview.setYaw(0F);
        armorStandPreview.headYaw = 0F;

        InventoryScreen.drawEntity(drawContext, guiX + 141F, guiY + 75F, 25F, new Vector3f(), rot, null, armorStandPreview);
    }


    private static AbstractHorseEntity resolvePreviewMount(MinecraftClient mc, String mountType, int variant, boolean hasChest)
    {
        if ("donkey".equals(mountType))
        {
            if (donkeyPreview == null || donkeyPreview.getWorld() != mc.world)
            {
                donkeyPreview = new DonkeyEntity(EntityType.DONKEY, mc.world);
            }

            donkeyPreview.setHasChest(hasChest);

            return donkeyPreview;
        }

        if ("mule".equals(mountType))
        {
            if (mulePreview == null || mulePreview.getWorld() != mc.world)
            {
                mulePreview = new MuleEntity(EntityType.MULE, mc.world);
            }

            mulePreview.setHasChest(hasChest);

            return mulePreview;
        }

        if ("skeleton_horse".equals(mountType))
        {
            if (skeletonHorsePreview == null || skeletonHorsePreview.getWorld() != mc.world)
            {
                skeletonHorsePreview = EntityType.SKELETON_HORSE.create(mc.world);
            }

            return skeletonHorsePreview;
        }

        if ("zombie_horse".equals(mountType))
        {
            if (zombieHorsePreview == null || zombieHorsePreview.getWorld() != mc.world)
            {
                zombieHorsePreview = EntityType.ZOMBIE_HORSE.create(mc.world);
            }

            return zombieHorsePreview;
        }

        if (horsePreview == null || horsePreview.getWorld() != mc.world)
        {
            horsePreview = new HorseEntity(EntityType.HORSE, mc.world);
        }

        int safe = Math.max(0, variant) % 35;
        HorseColor color = HorseColor.byId(safe % 7);
        HorseMarking marking = HorseMarking.byIndex((safe / 7) % 5);
        NbtCompound nbt = new NbtCompound();

        nbt.putInt("Variant", (color.getId() & 0xFF) | ((marking.getId() & 0xFF) << 8));
        horsePreview.readCustomDataFromNbt(nbt);

        return horsePreview;
    }


    private GuiEntityPreviewRenderer()
    {}
}
