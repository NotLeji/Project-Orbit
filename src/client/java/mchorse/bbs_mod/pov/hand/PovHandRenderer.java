package mchorse.bbs_mod.pov.hand;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.types.DamageActionClip;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.LiveActorState;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.pov.camera.CameraShakeApplier;
import mchorse.bbs_mod.pov.camera.PovFirstPersonModel;
import mchorse.bbs_mod.pov.camera.PovPlaybackContext;
import mchorse.bbs_mod.pov.camera.PovSmoothSneak;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.data.HandBoneUtils;
import mchorse.bbs_mod.pov.hud.PovHudRenderer;
import mchorse.bbs_mod.pov.overlay.PovOverlayRenderer;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.interps.Lerps;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.OverlayBlend;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import java.util.function.Consumer;

/**
 * Renders the Form-backed first-person POV hands, held items, and attached bodyparts
 * in both standard OpenGL and Iris shader pipelines.
 */
public class PovHandRenderer
{
    public static final float HAND_FOV = 70F;
    public static final float HAND_NEAR = 0.05F;
    public static final float HAND_FAR = 100.0F;

    private static boolean inHandEditor;
    private static boolean renderingIrisHand;
    private static boolean renderingStencil;
    private static Form activeHandForm;
    private static HandState activeHandState;
    private static Hand activeRenderHand = Hand.MAIN_HAND;
    private static int activeHandOverlay = OverlayTexture.DEFAULT_UV;
    private static ItemStack activeIdentityStack;


    /**
     * Marks whether {@code UIPovHandEditor} is currently active so in-game hand rendering defers to it.
     */
    public static void setInHandEditor(boolean value)
    {
        inHandEditor = value;
    }


    public static boolean isInHandEditor()
    {
        return inHandEditor;
    }


    public static boolean isRenderingIrisHand()
    {
        return renderingIrisHand;
    }


    public static void setRenderingIrisHand(boolean value)
    {
        renderingIrisHand = value;
    }


    public static boolean isRenderingStencil()
    {
        return renderingStencil;
    }


    public static void setRenderingStencil(boolean value)
    {
        renderingStencil = value;
    }


    public static Hand getActiveRenderHand()
    {
        return activeRenderHand;
    }


    public static ItemStack getActiveIdentityStack()
    {
        return activeIdentityStack != null ? activeIdentityStack : ItemStack.EMPTY;
    }


    /**
     * Builds the fixed {@code 70°} vertical FOV hand projection matrix ({@code near=0.05F, far=100F}).
     */
    public static Matrix4f createHandProjection(float aspect)
    {
        float safeAspect = aspect > 0F && Float.isFinite(aspect) ? aspect : 16F / 9F;

        return new Matrix4f().perspective((float) Math.toRadians(HAND_FOV), safeAspect, HAND_NEAR, HAND_FAR);
    }


    /**
     * Returns the game's POV hand aspect ratio from video export resolution or {@code 16:9} fallback.
     */
    public static float getGameAspect()
    {
        int width = BBSSettings.videoWidth != null ? BBSRendering.getVideoWidth() : 0;
        int height = BBSSettings.videoHeight != null ? BBSRendering.getVideoHeight() : 0;

        return width > 0 && height > 0 ? (float) width / height : 16F / 9F;
    }


    /**
     * Applies camera-lag inertia rotation scaled by {@code state.lagInfluence}.
     */
    public static void applyCameraLag(MatrixStack stack, HandState state, float viewYaw, float viewPitch, boolean hasYaw, boolean hasPitch)
    {
        if (stack == null || state == null || state.lagInfluence <= 0F)
        {
            return;
        }

        if (hasPitch)
        {
            stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees((viewPitch - state.renderPitch) * 0.1F * state.lagInfluence));
        }

        if (hasYaw)
        {
            stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(MathHelper.wrapDegrees(viewYaw - state.renderYaw) * 0.1F * state.lagInfluence));
        }
    }


    /**
     * Applies first-person walk bobbing translation and rotation scaled by {@code state.lagInfluence}.
     */
    public static void applyBobbing(MatrixStack stack, HandState state)
    {
        if (stack == null || state == null || state.bobStrength <= 0F || state.lagInfluence <= 0F)
        {
            return;
        }

        float phase = -state.bobPhase;
        float strength = state.bobStrength * state.lagInfluence;

        stack.translate(
            MathHelper.sin(phase * MathUtils.PI) * strength * 0.5F,
            -Math.abs(MathHelper.cos(phase * MathUtils.PI) * strength),
            0F
        );
        stack.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(MathHelper.sin(phase * MathUtils.PI) * strength * 3F));
        stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(Math.abs(MathHelper.cos(phase * MathUtils.PI - 0.2F) * strength) * 5F));
    }


    /**
     * Applies vanilla's first-person bare-arm placement, equip offset, and swing offset onto {@code stack}.
     */
    public static void applyBareArmTransform(MatrixStack stack, Arm arm, float equipProgress, float swingProgress)
    {
        float side = arm != Arm.LEFT ? 1F : -1F;
        float sqrtSwing = MathHelper.sqrt(swingProgress);
        float dx = -0.3F * MathHelper.sin(sqrtSwing * MathUtils.PI);
        float dy = 0.4F * MathHelper.sin(sqrtSwing * MathUtils.PI * 2F);
        float dz = -0.4F * MathHelper.sin(swingProgress * MathUtils.PI);

        stack.translate(side * (dx + 0.64F), dy - 0.6F + equipProgress * -0.6F, dz - 0.72F);
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 45F));

        float sinSwingSq = MathHelper.sin(swingProgress * swingProgress * MathUtils.PI);
        float sinSqrt = MathHelper.sin(sqrtSwing * MathUtils.PI);

        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * sinSqrt * 70F));
        stack.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * sinSwingSq * -20F));
        stack.translate(side * -1F, 3.6F, 3.5F);
        stack.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 120F));
        stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(200F));
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -135F));
        stack.translate(side * 5.6F, 0F, 0F);
    }


    /**
     * Places a full non-arm model upright at the first-person hand anchor with vanilla equip and swing motion.
     */
    public static void applyHandObjectTransform(MatrixStack stack, Arm arm, float equipProgress, float swingProgress)
    {
        float side = arm != Arm.LEFT ? 1F : -1F;
        float sqrtSwing = MathHelper.sqrt(swingProgress);
        float dx = -0.4F * MathHelper.sin(sqrtSwing * MathUtils.PI);
        float dy = 0.2F * MathHelper.sin(sqrtSwing * MathUtils.PI * 2F);
        float dz = -0.2F * MathHelper.sin(swingProgress * MathUtils.PI);
        float sinSwingSq = MathHelper.sin(swingProgress * swingProgress * MathUtils.PI);
        float sinSqrt = MathHelper.sin(sqrtSwing * MathUtils.PI);

        stack.translate(side * (dx + 0.56F), dy - 0.52F + equipProgress * -0.6F, dz - 0.72F);
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (45F + sinSwingSq * -20F)));
        stack.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * sinSqrt * -20F));
        stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(sinSqrt * -80F));
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -45F));
        stack.scale(0.5F, 0.5F, 0.5F);
    }


    /**
     * Returns whether POV first-person hand rendering should take over the world hand pass.
     */
    public static boolean shouldRenderInGame()
    {
        if (inHandEditor || renderingStencil)
        {
            return false;
        }

        return resolveRenderTarget(0F) != null;
    }


    /**
     * Returns whether auxiliary world/replay depth buffer copies are needed for POV hand depth masking.
     */
    public static boolean shouldCaptureDepth(float tickDelta)
    {
        if (inHandEditor || renderingStencil)
        {
            return false;
        }

        RenderTarget target = resolveRenderTarget(tickDelta);

        if (target == null)
        {
            return false;
        }

        HandState state = HandSampler.sample(target.replay, target.exactTick);

        return state.visible && (BBSRendering.isIrisShadersEnabled() || state.worldInteraction != state.replayInteraction);
    }


    /**
     * Resolves the active world-playback or film-editor POV target, or {@code null} when inactive.
     */
    public static RenderTarget resolveRenderTarget(float tickDelta)
    {
        if (PovFirstPersonModel.shouldSuppressFloatingHands(tickDelta))
        {
            return null;
        }

        PovPlaybackContext playback = PovPlaybackContext.getActive();

        if (playback != null && playback.replay != null)
        {
            float cursor = PovPlaybackContext.getPlaybackCursor(playback.controller, tickDelta);
            float clipRelTick = playback.povClip == null ? 0F : cursor - playback.povClip.tick.get();
            float exactTick = playback.replay.getTick(cursor);

            if (playback.povClip != null && !playback.povClip.isHandsActive(clipRelTick))
            {
                return null;
            }

            if (PovHudRenderer.isSpectatorMode(playback.povClip, clipRelTick, playback.replay, exactTick))
            {
                return null;
            }

            IEntity entity = playback.controller.getEntities().get(playback.replay.getId());
            boolean cameraShake = playback.povClip == null || playback.povClip.cameraShake.get();

            return new RenderTarget(playback.replay, entity, exactTick, playback.controller.paused ? 0F : tickDelta, playback.controller.paused, cameraShake);
        }

        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIFilmPanel filmPanel)
        {
            Film film = filmPanel.getData();

            if (film == null || !filmPanel.isVisible())
            {
                return null;
            }

            int mode = filmPanel.getController().getRenderPovMode();
            float cursor = PovPlaybackContext.getRunnerCursor(filmPanel.getRunner(), tickDelta);
            Replay replay = null;
            PovClip activeClip = null;
            boolean cameraShake = true;

            if (mode == UIFilmController.CAMERA_MODE_POV)
            {
                replay = filmPanel.replayEditor != null ? filmPanel.replayEditor.getReplay() : null;

                if (replay == null)
                {
                    replay = film.getFirstPersonReplay();
                }

                if (replay == null && !film.replays.getList().isEmpty())
                {
                    replay = film.replays.getList().get(0);
                }

                if (replay != null)
                {
                    activeClip = PovFirstPersonModel.resolveActiveEditorClip(filmPanel, film, replay, cursor);
                }
            }
            else if (mode == UIFilmController.CAMERA_MODE_CAMERA)
            {
                activeClip = PovCameraClips.getActivePovClip(film.camera, (int) Math.floor(cursor));

                if (activeClip == null || !activeClip.isHandsActive(cursor - activeClip.tick.get()))
                {
                    return null;
                }

                replay = PovCameraClips.resolveReplay(film, activeClip);
                cameraShake = activeClip.cameraShake.get();
            }

            if (replay == null)
            {
                return null;
            }

            float exactTick = replay.getTick(cursor);
            float clipRelTick = activeClip == null ? 0F : cursor - activeClip.tick.get();

            if (PovHudRenderer.isSpectatorMode(activeClip, clipRelTick, replay, exactTick))
            {
                return null;
            }

            IEntity entity = filmPanel.getController().getEntities().get(replay.getId());
            boolean paused = !filmPanel.isRunning();

            return new RenderTarget(replay, entity, exactTick, paused ? 0F : tickDelta, paused, cameraShake);
        }

        return null;
    }


    /**
     * Renders the POV hands in the standard (non-Iris) world pass with {@code 70°} projection and depth setup.
     */
    public static void renderStandardInGame(float tickDelta, VertexConsumerProvider.Immediate vertexConsumers, int light)
    {
        RenderTarget target = resolveRenderTarget(tickDelta);

        if (target == null)
        {
            return;
        }

        HandState state = HandSampler.sample(target.replay, target.exactTick);

        if (!state.visible)
        {
            return;
        }

        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        Matrix4fStack mvStack = RenderSystem.getModelViewStack();

        PovHandDepthManager.beginStandardHandDepth(state.worldInteraction, state.replayInteraction);
        RenderSystem.setProjectionMatrix(createHandProjection(getGameAspect()), VertexSorter.BY_Z);
        mvStack.pushMatrix();
        mvStack.identity();
        RenderSystem.applyModelViewMatrix();

        try
        {
            MinecraftClient mc = MinecraftClient.getInstance();
            Camera cam = mc.gameRenderer.getCamera();
            int camLight = computeCameraLight(cam, light);

            renderHandsInternal(target, state, new MatrixStack(), vertexConsumers, camLight, cam.getYaw(), cam.getPitch(), null);
            vertexConsumers.draw();
        }
        finally
        {
            mvStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProj, VertexSorter.BY_Z);
            PovHandDepthManager.endStandardHandDepth(state.worldInteraction, state.replayInteraction);
        }
    }


    /**
     * Renders the POV hands inside Iris's {@code HandRenderer} solid or translucent pass.
     */
    public static void renderIrisInGame(MatrixStack stack, VertexConsumerProvider vertexConsumers, float tickDelta, int light)
    {
        RenderTarget target = resolveRenderTarget(tickDelta);

        if (target == null)
        {
            return;
        }

        HandState state = HandSampler.sample(target.replay, target.exactTick);

        if (!state.visible)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        Camera cam = mc.gameRenderer.getCamera();
        int camLight = computeCameraLight(cam, light);

        renderHandsInternal(target, state, stack, vertexConsumers, camLight, cam.getYaw(), cam.getPitch(), null);
    }


    /**
     * Renders the POV hands inside an explicit UI/editor or stencil-picking pass without changing projection.
     */
    public static void renderInContext(Replay replay, IEntity entity, float exactTick, float transition, MatrixStack stack, VertexConsumerProvider vertexConsumers, int light, float viewYaw, float viewPitch, StencilMap stencilMap)
    {
        if (replay == null)
        {
            return;
        }

        HandState state = HandSampler.sample(replay, exactTick);

        if (!state.visible)
        {
            return;
        }

        RenderTarget target = new RenderTarget(replay, entity, replay.getTick(exactTick), transition, true, false);

        renderHandsInternal(target, state, stack, vertexConsumers, light, viewYaw, viewPitch, stencilMap);
    }


    /**
     * Returns the eye-local to world rotation matrix matching {@link #renderWorldSpace}.
     */
    public static Matrix4f createEyeRotation(float headYaw, float pitch)
    {
        return new Matrix4f()
            .rotateY((float) Math.toRadians(180F - headYaw))
            .rotateX((float) Math.toRadians(-pitch));
    }


    /**
     * Returns the interpolated eye-local to world rotation matrix for {@code entity}.
     */
    public static Matrix4f createEyeRotation(IEntity entity, float transition)
    {
        if (entity == null)
        {
            return new Matrix4f();
        }

        float headYaw = (float) Lerps.lerpYaw(entity.getPrevHeadYaw(), entity.getHeadYaw(), transition);
        float pitch = Lerps.lerp(entity.getPrevPitch(), entity.getPitch(), transition);

        return createEyeRotation(headYaw, pitch);
    }


    /**
     * Returns the eye-local to camera-relative transform matching {@link #renderWorldSpace}.
     */
    public static Matrix4f createEyeToCameraMatrix(Replay replay, IEntity entity, float exactTick, float transition, Vec3d camPos)
    {
        if (replay == null || entity == null || camPos == null)
        {
            return new Matrix4f();
        }

        double eyeHeight = PovSmoothSneak.computeEyeHeight(replay, entity.getForm(), exactTick);
        double eyeX = Lerps.lerp(entity.getPrevX(), entity.getX(), transition);
        double eyeY = Lerps.lerp(entity.getPrevY(), entity.getY(), transition) + eyeHeight;
        double eyeZ = Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition);

        return new Matrix4f()
            .translate((float) (eyeX - camPos.x), (float) (eyeY - camPos.y), (float) (eyeZ - camPos.z))
            .mul(createEyeRotation(entity, transition));
    }


    /**
     * Renders a POV replay's first-person hands and attached POV bodyparts directly in 3D world
     * space at the replay's eye pose, so secondary viewports (e.g. Dual Preview Orbit/Free) show
     * the POV hands/bodyparts in the actual world matching {@code PovHandRig} physics.
     */
    public static void renderWorldSpace(WorldRenderContext context, Replay replay, IEntity entity, float exactTick, float transition, boolean paused, boolean cameraShake)
    {
        renderWorldSpace(context, replay, entity, exactTick, transition, paused, cameraShake, null, null);
    }


    /**
     * Renders a POV replay's first-person hands and attached POV bodyparts in 3D world space,
     * optionally into {@code stencilMap} and invoking {@code afterRender} with the base matrix
     * while {@link PovHandMatrices} holds the live world-space transforms.
     */
    public static void renderWorldSpace(WorldRenderContext context, Replay replay, IEntity entity, float exactTick, float transition, boolean paused, boolean cameraShake, StencilMap stencilMap, Consumer<Matrix4f> afterRender)
    {
        if (context == null || replay == null || entity == null)
        {
            return;
        }

        HandState state = HandSampler.sample(replay, exactTick);

        if (!state.visible)
        {
            return;
        }

        double eyeHeight = PovSmoothSneak.computeEyeHeight(replay, entity.getForm(), exactTick);
        double eyeX = Lerps.lerp(entity.getPrevX(), entity.getX(), transition);
        double eyeY = Lerps.lerp(entity.getPrevY(), entity.getY(), transition) + eyeHeight;
        double eyeZ = Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition);
        float headYaw = (float) Lerps.lerpYaw(entity.getPrevHeadYaw(), entity.getHeadYaw(), transition);
        float pitch = Lerps.lerp(entity.getPrevPitch(), entity.getPitch(), transition);
        Vec3d camPos = context.camera().getPos();
        int light = stencilMap != null ? LightmapTextureManager.MAX_LIGHT_COORDINATE : computeWorldLight(eyeX, eyeY, eyeZ);

        MinecraftClient mc = MinecraftClient.getInstance();
        MatrixStack stack = context.matrixStack();
        PovHandMatrices.Snapshot snapshot = PovHandMatrices.save();

        stack.push();
        stack.translate(eyeX - camPos.x, eyeY - camPos.y, eyeZ - camPos.z);
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F - headYaw));
        stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-pitch));

        Matrix4f baseMatrix = new Matrix4f(stack.peek().getPositionMatrix());

        if (stencilMap != null)
        {
            setRenderingStencil(true);
        }

        try
        {
            RenderTarget target = new RenderTarget(replay, entity, exactTick, transition, paused, cameraShake);
            VertexConsumerProvider.Immediate consumers = mc.getBufferBuilders().getEntityVertexConsumers();

            renderHandsInternal(target, state, stack, consumers, light, headYaw, pitch, stencilMap);
            consumers.draw();

            if (afterRender != null)
            {
                afterRender.accept(baseMatrix);
            }
        }
        finally
        {
            if (stencilMap != null)
            {
                setRenderingStencil(false);
            }

            stack.pop();
            PovHandMatrices.restore(snapshot);
        }
    }


    private static int computeWorldLight(double x, double y, double z)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        World world = mc.world;

        if (world == null)
        {
            return LightmapTextureManager.MAX_LIGHT_COORDINATE;
        }

        BlockPos pos = BlockPos.ofFloored(x, y, z);

        return LightmapTextureManager.pack(world.getLightLevel(LightType.BLOCK, pos), world.getLightLevel(LightType.SKY, pos));
    }


    /**
     * Returns whether the POV item held in {@code hand} uses a translucent block render layer (for Iris).
     */
    public static boolean isPovHandTranslucent(Hand hand)
    {
        RenderTarget target = resolveRenderTarget(0F);

        if (target == null)
        {
            return false;
        }

        HandState state = HandSampler.sample(target.replay, target.exactTick);
        ItemStack stack = hand == Hand.OFF_HAND ? state.offHandItem : state.mainHandItem;

        if (stack != null && stack.getItem() instanceof BlockItem blockItem)
        {
            Block block = blockItem.getBlock();

            return RenderLayers.getBlockLayer(block.getDefaultState()) == RenderLayer.getTranslucent();
        }

        return false;
    }


    public static boolean isPovHandTranslucent(ItemStack stack)
    {
        if (stack == null || stack.isEmpty())
        {
            return isPovHandTranslucent(Hand.MAIN_HAND) || isPovHandTranslucent(Hand.OFF_HAND);
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        Hand hand = mc.player != null && stack == mc.player.getOffHandStack() ? Hand.OFF_HAND : Hand.MAIN_HAND;

        return isPovHandTranslucent(hand);
    }


    /**
     * Resolves vanilla hurt flash {@link OverlayTexture} UV from entity timer, {@link DamageActionClip},
     * or live server actor state.
     */
    public static int resolveHurtOverlay(Replay replay, IEntity entity, float exactTick)
    {
        LiveActorState liveActor = PovOverlayRenderer.resolveLiveActorState(replay);
        boolean hurt = (entity != null && entity.getHurtTimer() > 0)
            || DamageActionClip.hasHurtAt(replay, exactTick)
            || (liveActor != null && liveActor.hurtTime > 0 && !liveActor.isDeadAt(exactTick));

        return packHurtOverlay(hurt);
    }


    /**
     * Packs vanilla red hurt flash {@link OverlayTexture} UV for {@code hurt}.
     */
    public static int packHurtOverlay(boolean hurt)
    {
        return OverlayTexture.packUv(OverlayTexture.getU(0F), OverlayTexture.getV(hurt));
    }


    /**
     * Renders the Form-backed arm when vanilla {@code HeldItemRenderer} invokes {@code renderArm} or {@code renderArmHoldingItem}.
     */
    public static void renderHeldItemArm(MatrixStack matrices, int light, Arm arm)
    {
        if (activeHandForm == null)
        {
            return;
        }

        FormRenderer<?> renderer = FormUtilsClient.getRenderer(activeHandForm);

        if (renderer instanceof ModelFormRenderer modelRenderer)
        {
            Hand hand = activeRenderHand;
            Color tint = activeHandState != null ? activeHandState.color : Color.white();

            modelRenderer.renderPovArmBranch(matrices, light, activeHandOverlay, hand, tint, 0F, null);
        }
    }


    private static void renderHandsInternal(RenderTarget target, HandState state, MatrixStack stack, VertexConsumerProvider vertexConsumers, int light, float viewYaw, float viewPitch, StencilMap stencilMap)
    {
        LiveActorState liveActor = PovOverlayRenderer.resolveLiveActorState(target.replay);

        if (liveActor != null && liveActor.isDeadAt(target.exactTick))
        {
            PovHandMatrices.clear();

            return;
        }

        Form workingForm = HandStateApplier.prepareRenderForm(target.replay, state, target.exactTick);

        if (workingForm == null)
        {
            return;
        }

        PovHandMatrices.clear();

        boolean hasYaw = !target.replay.keyframes.hand.renderYaw.isEmpty();
        boolean hasPitch = !target.replay.keyframes.hand.renderPitch.isEmpty();
        int overlay = resolveHurtOverlay(target.replay, target.entity, target.exactTick);

        stack.push();
        CameraShakeApplier.applyToHand(stack, target.replay, target.exactTick, target.transition, target.paused, target.cameraShake);
        applyCameraLag(stack, state, state.viewYaw, state.viewPitch, hasYaw, hasPitch);
        applyBobbing(stack, state);
        MatrixStackUtils.applyTransform(stack, state.cameraOffset);
        PovHandMatrices.setCameraRoot(stack.peek().getPositionMatrix());

        activeHandForm = workingForm;
        activeHandState = state;
        activeHandOverlay = overlay;
        HandPlaybackSession.begin(state, target.exactTick);

        try
        {
            renderSingleHand(target, state, workingForm, Hand.MAIN_HAND, stack, vertexConsumers, light, overlay, stencilMap);
            renderSingleHand(target, state, workingForm, Hand.OFF_HAND, stack, vertexConsumers, light, overlay, stencilMap);
            PovBodyPartPlayback.render(workingForm, target.replay, target.entity, stack, light, overlay, target.exactTick, target.transition, stencilMap);
        }
        finally
        {
            HandPlaybackSession.end();
            activeHandForm = null;
            activeHandState = null;
            activeHandOverlay = OverlayTexture.DEFAULT_UV;
            HandStateApplier.reset(workingForm, target.replay);
            stack.pop();
        }
    }


    private static void renderSingleHand(RenderTarget target, HandState state, Form workingForm, Hand hand, MatrixStack stack, VertexConsumerProvider vertexConsumers, int light, int overlay, StencilMap stencilMap)
    {
        boolean isMain = hand == Hand.MAIN_HAND;
        boolean isRight = isMain != state.mainArm;
        boolean armVisible = isRight ? state.rightHandVisible : state.leftHandVisible;
        PoseTransform sidePose = isRight ? state.rightPose : state.leftPose;

        if (!sidePose.visible)
        {
            return;
        }

        ItemStack item = isMain ? state.mainHandItem : state.offHandItem;
        boolean hasItem = item != null && !item.isEmpty();

        if (!hasItem && !armVisible)
        {
            return;
        }

        Arm arm = isRight ? Arm.RIGHT : Arm.LEFT;
        float equipProgress = 1F - (isMain ? state.mainEquip : state.offEquip);
        float swingProgress = HandPlaybackSession.getEffectiveSwingProgress(state, hand);

        stack.push();
        MatrixStackUtils.applyTransform(stack, sidePose);
        applySideColorOverlay(workingForm, state, sidePose);
        activeRenderHand = hand;

        try
        {
            String armBone = isMain ? HandBoneUtils.resolveMainBone(workingForm) : HandBoneUtils.resolveOffhandBone(workingForm);

            if (!hasItem)
            {
                renderBareArm(workingForm, armBone, stack, light, overlay, hand, arm, equipProgress, swingProgress, sidePose, state, target.transition, stencilMap);
            }
            else if (stencilMap == null)
            {
                stack.push();
                applyHandObjectTransform(stack, arm, equipProgress, swingProgress);
                PovHandMatrices.putFull(armBone, stack.peek().getPositionMatrix());
                PovHandMatrices.putOrigin(armBone, stack.peek().getPositionMatrix());
                stack.pop();

                renderHeldItem(state, hand, item, equipProgress, swingProgress, viewPitchForItem(state, target), stack, vertexConsumers, light);
            }
            else if (armVisible)
            {
                renderBareArm(workingForm, armBone, stack, light, overlay, hand, arm, equipProgress, swingProgress, sidePose, state, target.transition, stencilMap);
            }
            else
            {
                stack.push();
                applyHandObjectTransform(stack, arm, equipProgress, swingProgress);
                PovHandMatrices.putFull(armBone, stack.peek().getPositionMatrix());
                PovHandMatrices.putOrigin(armBone, stack.peek().getPositionMatrix());
                stack.pop();
            }
        }
        finally
        {
            restoreSideColorOverlay(workingForm, state);
            stack.pop();
        }
    }


    private static void renderBareArm(Form workingForm, String armBone, MatrixStack stack, int light, int overlay, Hand hand, Arm arm, float equipProgress, float swingProgress, PoseTransform sidePose, HandState state, float transition, StencilMap stencilMap)
    {
        FormRenderer<?> renderer = FormUtilsClient.getRenderer(workingForm);

        if (!(renderer instanceof ModelFormRenderer modelRenderer))
        {
            return;
        }

        Color tint = state.color.copy();

        tint.mul(sidePose.color);

        boolean hasArmBranch = modelRenderer.hasPovArmBranch(hand);

        stack.push();

        if (hasArmBranch)
        {
            applyBareArmTransform(stack, arm, equipProgress, swingProgress);
        }
        else
        {
            applyHandObjectTransform(stack, arm, equipProgress, swingProgress);
        }

        modelRenderer.renderPovArmBranch(stack, light, overlay, hand, tint, transition, stencilMap);

        if (!hasArmBranch && PovHandMatrices.getFull(armBone) == null)
        {
            PovHandMatrices.putFull(armBone, stack.peek().getPositionMatrix());
        }

        stack.pop();
    }


    private static void renderHeldItem(HandState state, Hand hand, ItemStack item, float equipProgress, float swingProgress, float pitch, MatrixStack stack, VertexConsumerProvider vertexConsumers, int light)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        AbstractClientPlayerEntity player = mc.player;

        if (player == null || mc.gameRenderer == null || mc.gameRenderer.firstPersonRenderer == null)
        {
            return;
        }

        HeldItemRenderer held = mc.gameRenderer.firstPersonRenderer;

        if (held instanceof HeldItemAccessor accessor)
        {
            activeIdentityStack = item;

            try
            {
                accessor.bbs$renderFirstPersonItem(
                    player,
                    HandPlaybackSession.getItemRenderTickDelta(),
                    pitch,
                    hand,
                    swingProgress,
                    item,
                    equipProgress,
                    stack,
                    vertexConsumers,
                    light
                );
            }
            finally
            {
                activeIdentityStack = null;
            }
        }
    }


    private static float viewPitchForItem(HandState state, RenderTarget target)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc != null && mc.gameRenderer != null && mc.gameRenderer.getCamera() != null)
        {
            return mc.gameRenderer.getCamera().getPitch();
        }

        return state.renderPitch;
    }


    private static void applySideColorOverlay(Form workingForm, HandState state, PoseTransform sidePose)
    {
        if (workingForm instanceof ModelForm modelForm)
        {
            Color combined = modelForm.color.getOriginalValue().copy();

            combined.mul(state.color);
            combined.mul(sidePose.color);
            modelForm.color.setRuntimeValue(combined);
        }

        if (sidePose.overlay.a > 0F)
        {
            Color overlay = workingForm.overlayColor.get().copy();

            OverlayBlend.stack(overlay, sidePose.overlay);
            workingForm.overlayColor.setRuntimeValue(overlay);
        }
    }


    private static void restoreSideColorOverlay(Form workingForm, HandState state)
    {
        if (workingForm instanceof ModelForm modelForm)
        {
            Color base = modelForm.color.getOriginalValue().copy();

            base.mul(state.color);
            modelForm.color.setRuntimeValue(base);
        }

        if (state.colorOverlay.a > 0F)
        {
            Color overlay = workingForm.overlayColor.getOriginalValue().copy();

            OverlayBlend.stack(overlay, state.colorOverlay);
            workingForm.overlayColor.setRuntimeValue(overlay);
        }
        else
        {
            workingForm.overlayColor.setRuntimeValue(null);
        }
    }


    private static int computeCameraLight(Camera camera, int fallbackLight)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        World world = mc == null ? null : mc.world;

        if (world == null || camera == null)
        {
            return fallbackLight;
        }

        BlockPos pos = camera.getBlockPos();
        int block = world.getLightLevel(LightType.BLOCK, pos);
        int sky = world.getLightLevel(LightType.SKY, pos);

        return LightmapTextureManager.pack(block, sky);
    }


    /**
     * Resolved replay, entity, and tick for a POV hand render pass.
     */
    public static final class RenderTarget
    {
        public final Replay replay;
        public final IEntity entity;
        public final float exactTick;
        public final float transition;
        public final boolean paused;
        public final boolean cameraShake;


        public RenderTarget(Replay replay, IEntity entity, float exactTick, float transition, boolean paused, boolean cameraShake)
        {
            this.replay = replay;
            this.entity = entity;
            this.exactTick = exactTick;
            this.transition = transition;
            this.paused = paused;
            this.cameraShake = cameraShake;
        }
    }


    /**
     * Duck interface implemented by {@code HeldItemRendererPovMixin} to invoke {@code renderFirstPersonItem}
     * and read live equip progress for recording.
     */
    public interface HeldItemAccessor
    {
        public void bbs$renderFirstPersonItem(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light);

        public float bbs$getEquipProgressMainHand();

        public float bbs$getEquipProgressOffHand();
    }
}
