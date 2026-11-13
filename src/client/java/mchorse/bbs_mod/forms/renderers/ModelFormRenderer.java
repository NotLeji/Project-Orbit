package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.api.client.events.FormPoseEvents;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.ItemPredicateDonor;
import mchorse.bbs_mod.client.renderer.ThirdPersonItemUse;
import mchorse.bbs_mod.client.renderer.entity.ActorEntityRenderer;
import mchorse.bbs_mod.cubic.IBoneHierarchy;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.Animator;
import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.cubic.animation.ItemUsePose;
import mchorse.bbs_mod.cubic.animation.ProceduralAnimator;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.ik.ModelIKDebug;
import mchorse.bbs_mod.cubic.ik.ModelIKRuntime;
import mchorse.bbs_mod.cubic.jem.CemAnimator;
import mchorse.bbs_mod.cubic.jem.CemVanillaStage;
import mchorse.bbs_mod.cubic.constraints.ModelConstraintsRuntime;
import mchorse.bbs_mod.cubic.physics.ModelPhysicsDebug;
import mchorse.bbs_mod.cubic.physics.ModelPhysicsRuntime;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormTranslucentQueue;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.vfx.IModelSmearChannels;
import mchorse.bbs_mod.forms.vfx.ISmearBone;
import mchorse.bbs_mod.forms.renderers.utils.FormColorBlend;
import mchorse.bbs_mod.forms.renderers.utils.FormPbr;
import mchorse.bbs_mod.forms.renderers.utils.FramebufferDebug;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.ui.utils.pose.PoseBones;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.forms.renderers.utils.RenderFrame;
import mchorse.bbs_mod.math.Operation;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.profiler.BBSProfiler;
import mchorse.bbs_mod.vfx.blend.VfxBlendBoneState;
import mchorse.bbs_mod.vfx.blend.VfxBlendGL;
import mchorse.bbs_mod.vfx.blend.VfxBlendState;
import mchorse.bbs_mod.vfx.impact.ImpactSilhouette;
import mchorse.bbs_mod.vfx.VfxTextureColor;
import mchorse.bbs_mod.vfx.smear.ArcTrail;
import mchorse.bbs_mod.vfx.smear.IArcTrailDrawer;
import mchorse.bbs_mod.vfx.smear.IMotionLineDrawer;
import mchorse.bbs_mod.vfx.smear.SmearRenderState;
import mchorse.bbs_mod.vfx.smear.SmearReplayState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import mchorse.bbs_mod.graphics.texture.Texture;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;
import org.joml.Vector3f;
import org.joml.Quaternionf;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.function.Supplier;

public class ModelFormRenderer extends FormRenderer<ModelForm> implements ITickable, IArcTrailDrawer, IMotionLineDrawer
{
    private static Matrix4f uiMatrix = new Matrix4f();

    public ModelForm getForm()
    {
        return this.form;
    }

    private MatrixCache bones = new MatrixCache();

    private ActionsConfig lastConfigs;
    private IAnimator animator;
    private ModelInstance lastModel;
    private boolean renderingArm;
    private static boolean trailLogged;
    private Matrix4f smearLineMat;

    private IEntity entity = new StubEntity();

    /**
     * Render the bind pose alone — no actions, no default pose, no form pose: what the model editor
     * edits the model's geometry against.
     */
    private boolean rest;

    @Override
    protected void applyTransforms(MatrixStack stack, boolean origin, float transition)
    {
        super.applyTransforms(stack, origin, transition);

        ModelInstance model = this.getModel();

        if (model != null)
        {
            Vector3f scale = model.getScale();

            stack.scale(scale.x, scale.y, scale.z);
        }
    }

    @Override
    protected void applyTransforms(Matrix4f matrix, float transition)
    {
        super.applyTransforms(matrix, transition);

        ModelInstance model = this.getModel();

        if (model != null)
        {
            Vector3f scale = model.getScale();

            matrix.scale(scale.x, scale.y, scale.z);
        }
    }

    public static Matrix4f getUIMatrix(UIContext context, int x1, int y1, int x2, int y2)
    {
        float scale = (y2 - y1) / 2.5F;
        int x = x1 + (x2 - x1) / 2;
        float y = y1 + (y2 - y1) * 0.85F;
        float angle = MathUtils.toRad(context.mouseX - (x1 + x2) / 2) + MathUtils.PI;

        if (BBSSettings.freezeModels.get())
        {
            angle = -MathUtils.PI + MathUtils.PI / 8;
        }

        uiMatrix.identity();
        uiMatrix.translate(x, y, 40);
        uiMatrix.scale(scale, -scale, scale);
        uiMatrix.rotateX(MathUtils.PI / 8);
        uiMatrix.rotateY(angle);

        return uiMatrix;
    }

    public static ModelInstance getModel(ModelForm form)
    {
        return BBSModClient.getModels().getModel(form.model.get());
    }

    public ModelFormRenderer(ModelForm form)
    {
        super(form);
    }

    public IAnimator getAnimator()
    {
        return this.animator;
    }

    public ModelInstance getModel()
    {
        return getModel(this.form);
    }

    @Override
    public IBoneHierarchy getBoneHierarchy()
    {
        ModelInstance model = this.getModel();

        return model == null ? null : model.model;
    }

    public Pose getPose()
    {
        this.form.syncOverlayTracks();
        BBSProfiler.count(BBSProfiler.Section.POSE_COPY);

        Pose pose = this.form.pose.get().copy();
        Pose overlay = this.form.poseOverlay.get();

        this.applyPose(pose, overlay);

        for (ValuePose newPose : this.form.additionalOverlays)
        {
            this.applyPose(pose, newPose.get());
        }

        if (ImpactSilhouette.replaying)
        {
            for (PoseTransform pt : pose.transforms.values())
            {
                pt.color.a = 1F;
            }
        }

        if (this.form != null)
        {
            copySmear(pose, this.form.smear.get());
        }

        if (VfxBlendBoneState.active && !VfxBlendBoneState.hide.isEmpty())
        {
            for (String bone : VfxBlendBoneState.hide)
            {
                pose.getOrCreate(bone).color.a = 0F;
            }
        }

        if (!SmearRenderState.active || SmearRenderState.target != this)
        {
            return pose;
        }

        if (SmearRenderState.hide != null)
        {
            for (String bone : SmearRenderState.hide)
            {
                pose.getOrCreate(bone).color.a = 0F;
            }
        }

        if (SmearRenderState.arc)
        {
            float s = SmearRenderState.arcStretch;
            float taper = SmearRenderState.arcTaper;

            if (s > 0F)
            {
                float along = 1F + s;
                float across = 1F / (float) Math.sqrt(along);
                float shrink = 1F - 0.12F * taper;

                for (PoseTransform pt : pose.transforms.values())
                {
                    if (pt.smearArc() > 0F)
                    {
                        pt.scale.x *= across * shrink;
                        pt.scale.y *= along * shrink;
                        pt.scale.z *= across * shrink;
                    }
                }
            }

            return pose;
        }

        float f = SmearRenderState.fraction;
        float stretch = Math.abs(f) * SmearRenderState.stretch;

        for (PoseTransform pt : pose.transforms.values())
        {
            if (!pt.hasSmear())
            {
                continue;
            }

            float sx = pt.smearX();
            float sy = pt.smearY();
            float sz = pt.smearZ();

            pt.translate.add(sx * f, sy * f, sz * f);

            if (stretch > 0F)
            {
                float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);

                if (len > 1e-5F)
                {
                    pt.scale.x *= 1F + stretch * Math.abs(sx) / len;
                    pt.scale.y *= 1F + stretch * Math.abs(sy) / len;
                    pt.scale.z *= 1F + stretch * Math.abs(sz) / len;
                }
            }
        }

        return pose;
    }

    private void applyPose(Pose targetPose, Pose pose)
    {
        for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
        {
            PoseTransform poseTransform = targetPose.getOrCreate(entry.getKey());
            PoseTransform value = entry.getValue();
            poseTransform.visible &= value.visible;

            if (!Operation.equals(value.fix, 0))
            {
                poseTransform.translate.lerp(value.translate, value.fix);
                poseTransform.scale.lerp(value.scale, value.fix);
                poseTransform.lerpRotation(value, value.fix);
            }
            else
            {
                poseTransform.translate.add(value.translate);
                poseTransform.scale.add(value.scale).sub(1, 1, 1);
                poseTransform.addRotation(value);
            }
        }

        for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
        {
            ISmearBone overlay = entry.getValue();

            if (overlay.hasSmear())
            {
                ISmearBone target = targetPose.getOrCreate(entry.getKey());

                target.setSmear(
                    target.smearX() + overlay.smearX(),
                    target.smearY() + overlay.smearY(),
                    target.smearZ() + overlay.smearZ()
                );
            }
        }
    }

    public void resetAnimator()
    {
        this.animator = null;
        this.lastModel = null;
    }

    public void setRest(boolean rest)
    {
        this.rest = rest;
    }

    /**
     * The channels phase of the bone pipeline (rest &rarr; actions &rarr; pose): resets every bone
     * to its bind pose, applies the animator's actions, then the form's pose stack. After this the
     * channels are the FK truth; the constraint stages (IK &rarr; physics &rarr; limits) run on top
     * of it separately (render: the apply* trio; matrix capture: its explicit IK solve) and
     * write only evaluated orientations, never the channels.
     */
    private void evaluateChannels(IEntity entity, ModelInstance model, float transition)
    {
        /* The asset already holds this exact evaluation (same form, entity, transition, frame
         * and pose version) — every render pass of a frame used to redo it: the main render,
         * the shadow displacement's two samples, the stencil pass, the Iris shadow pass.
         * Skipping rewinds the constraint stack's orient/offset writes to the channels-phase
         * snapshot, because IK/physics blend FROM the evaluated state and must not stack on
         * their own previous output. Both skeleton flavours keep such a snapshot. */
        if (this.rest)
        {
            /* Nothing stamped: the cached evaluation is of the posed model, and leaving rest must not restore it. */
            model.model.resetPose();
            model.clearChannels();

            return;
        }
        if (model != null && ((SmearRenderState.active && this == SmearRenderState.target) || VfxBlendBoneState.active || ImpactSilhouette.replaying))
        {
            model.clearChannels();
        }


        boolean cacheable = this.form != null && model.model != null && RenderFrame.isEnabled();

        if (cacheable && model.matchesChannels(this.form, entity, transition, RenderFrame.getEpoch(), this.form.getPoseVersion()))
        {
            BBSProfiler.count(BBSProfiler.Section.CHANNELS_SKIPPED);

            model.model.restoreChannels();

            return;
        }

        BBSProfiler.count(BBSProfiler.Section.EVALUATE_CHANNELS);

        model.model.resetPose();

        /* The states a CEM pack asks about that only the form can answer — sitting, tamed, angry. Read
         * here rather than kept in sync, so a keyframe on one of them lands the frame it changes. */
        if (this.animator instanceof CemAnimator cem)
        {
            cem.status.read(this.form);
        }

        this.animator.applyActions(entity, model, transition);

        /* The config's default pose sits under the form's, the same additive layer: the posture the
         * model has before anything of the form is applied, whichever animator drove it. */
        model.model.applyPose(model.getDefaultPose());
        model.model.applyPose(this.getPose());

        if (cacheable)
        {
            model.model.snapshotChannels();
            model.stampChannels(this.form, entity, transition, RenderFrame.getEpoch(), this.form.getPoseVersion());
        }
        else
        {
            model.clearChannels();
        }
    }

    public void ensureAnimator(float transition)
    {
        ModelInstance model = this.getModel();
        ActionsConfig actionsConfig = this.form.actions.get();

        if (model == null || this.lastModel == model)
        {
            /* Update the config */
            if (this.animator != null && !Objects.equals(actionsConfig, this.lastConfigs))
            {
                this.animator.setup(model, actionsConfig, true);

                this.lastConfigs = new ActionsConfig();
                this.lastConfigs.copy(actionsConfig);
            }

            return;
        }

        this.animator = createAnimator(model);
        this.animator.setup(model, actionsConfig, false);

        this.lastConfigs = new ActionsConfig();
        this.lastConfigs.copy(actionsConfig);
        this.lastModel = model;
    }

    /**
     * The animator stage for a model: a .jem's live CEM program drives it, otherwise the config's
     * choice between vanilla-like procedural and keyframe actions.
     */
    private static IAnimator createAnimator(ModelInstance model)
    {
        if (model.cemAnimation != null)
        {
            if (model.config.cemAnimation.get())
            {
                return new CemAnimator(model.cemAnimation, new CemVanillaStage(model.cemAnimation.jem));
            }

            /* CEM drove the bones' visibility and nothing else resets it: switched off, every bone shows again. */
            for (ModelGroup group : model.model.getAllGroups())
            {
                group.visible = true;
            }
        }

        return model.isProcedural() ? new ProceduralAnimator() : new Animator();
    }

    @Override
    public List<String> getBones()
    {
        ModelInstance model = this.getModel();

        if (model == null)
        {
            return Collections.emptyList();
        }

        List<String> bones = new ArrayList<>(model.model.getGroupKeysInHierarchyOrder());
        bones.removeIf((bone) -> PoseBones.isHidden(model.getDisabledBones(), bone));

        return bones;
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        context.batcher.flush();

        this.ensureAnimator(context.getTransition());

        ModelInstance model = this.getModel();

        if (this.animator != null && model != null)
        {
            MatrixStack stack = context.batcher.getContext().getMatrices();

            stack.push();

            Matrix4f uiMatrix = getUIMatrix(context, x1, y1, x2, y2);

            this.applyTransforms(uiMatrix, context.getTransition());

            Link link = this.form.texture.get();
            Link texture = link == null ? model.getTexture() : link;
            Color contextColor = Color.white();
            Color formColor = this.form.color.get();
            float scale = this.form.uiScale.get() * model.getUiScale();

            this.evaluateChannels(null, model, context.getTransition());

            MatrixStackUtils.multiply(stack, uiMatrix);
            stack.scale(scale, scale, scale);

            BBSModClient.getTextures().bindTexture(FormPbr.resolveAlbedo(this.form, "", texture, BBSModClient.getTextures().getTexture(texture)));
            RenderSystem.depthFunc(GL11.GL_LEQUAL);

            Supplier<ShaderProgram> mainShader = BBSRendering.isIrisWorldShadersEnabled() || !model.isVAORendered()
                ? GameRenderer::getRenderTypeEntityTranslucentCullProgram
                : BBSShaders::getModel;

            this.renderModel(this.entity, mainShader, stack, model, LightmapTextureManager.pack(15, 15), OverlayTexture.DEFAULT_UV, contextColor, formColor, true, null, context.getTransition(), null);

            /* Render body parts */
            stack.push();
            stack.peek().getNormalMatrix().getScale(Vectors.EMPTY_3F);
            stack.peek().getNormalMatrix().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

            this.renderBodyParts(new FormRenderingContext()
                .set(FormRenderType.ENTITY, this.entity, stack, LightmapTextureManager.pack(15, 15), OverlayTexture.DEFAULT_UV, context.getTransition())
                .inUI());

            stack.pop();
            stack.pop();

            RenderSystem.depthFunc(GL11.GL_ALWAYS);
        }
    }

    private void renderModel(IEntity target, Supplier<ShaderProgram> program, MatrixStack stack, ModelInstance model, int light, int overlay, Color contextColor, Color formColor, boolean ui, StencilMap stencilMap, float transition, MatrixStack world)
    {
        Color finalColor = contextColor.copy();
        FormColorBlend.blend(finalColor, formColor);

        if (!model.isCulling())
        {
            RenderSystem.disableCull();
        }

        RenderSystem.enableBlend();
        boolean blendApplied = VfxBlendState.active && VfxBlendGL.apply(VfxBlendState.mode, VfxBlendState.factor);

        if (!blendApplied)
        {
            RenderSystem.defaultBlendFunc();
        }
        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

        gameRenderer.getLightmapTextureManager().enable();
        gameRenderer.getOverlayTexture().setupOverlayColor();

        MatrixStack newStack = new MatrixStack();

        MatrixStackUtils.multiply(newStack, stack.peek().getPositionMatrix());
        newStack.peek().getNormalMatrix().set(stack.peek().getNormalMatrix());

        if (ui)
        {
            newStack.peek().getNormalMatrix().getScale(Vectors.EMPTY_3F);
            newStack.peek().getNormalMatrix().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);
        }

        /* Strictly the world frame: it's what places the model in the world for the simulating subsystems
         * (bone physics resolves gravity, wind and its collisions against it), so falling back to the render
         * stack when there is no world stack — the first person arm — resolved them against the camera
         * instead, and gravity pulled toward the bottom of the screen. Without a world frame there is no
         * honest answer, so they run model-local, as they do in the UI. */
        Matrix4f baseTransform = ui || world == null ? null : new Matrix4f(world.peek().getPositionMatrix());

        this.applyIK(model, baseTransform);
        this.applyPhysics(target, model, transition, baseTransform);
        this.applyConstraints(model);

        /* Default texture for materials without their own: the form's texture override, else the
         * model's default. Per-material textures (folder defaults now, animation tracks later)
         * layer on top via the resolver. */
        Link defaultTexture = this.form.texture.get();

        if (defaultTexture == null)
        {
            defaultTexture = model.getTexture();
        }

        final Link resolvedDefault = defaultTexture;

        /* A model with at most one material ignores the material system entirely: a single texture
         * (form.texture, else the model's base texture) covers the whole model, regardless of any
         * per-material folder/Kd default, editor pick, or animation track. Only with multiple materials
         * is the Default ambiguous - it's hidden in the editor then and must not affect them here either,
         * so they fall back to the model base texture. */
        final boolean ignoreMaterials = model.materials.size() <= 1;
        final Link materialFallback = ignoreMaterials ? resolvedDefault : model.getTexture();

        model.render(newStack, program, finalColor, light, overlay, stencilMap, this.form.shapeKeys.get(), (material) ->
        {
            if (ignoreMaterials)
            {
                return resolvedDefault;
            }

            /* Resolution order: animated per-material track > editor-picked static per-material
             * texture > the material's loaded default (folder/Kd) > the model base texture. */
            Link override = this.form.materialTextureOverrides.get(material);

            if (override != null)
            {
                return override;
            }

            Link picked = this.form.materialTextures.getLink(material);

            if (picked != null)
            {
                return picked;
            }

            return model.getMaterialTexture(material, materialFallback);
        });

        if (stencilMap == null && !this.renderingArm && this.form != null)
        {
            ModelIKDebug.render(newStack, model.model, this.form, "");
        }

        if (stencilMap == null && !this.renderingArm && this.form != null)
        {
            ModelPhysicsDebug.render(newStack, model.model, this.form, target.getAge(), "");
        }

        gameRenderer.getLightmapTextureManager().disable();
        gameRenderer.getOverlayTexture().teardownOverlayColor();
        if (blendApplied)
        {
            VfxBlendGL.resetEquation();
        }

        RenderSystem.disableBlend();

        if (!model.isCulling())
        {
            RenderSystem.enableCull();
        }

        /* Render items. The capture allocates ~4 matrices per bone, and its only readers here
         * are the item/armor block right below (skipped in the picking pass entirely) and
         * renderBodyParts afterwards - so a model with neither pays for neither. */
        boolean hasEquipment = !model.getItemsMain().isEmpty() || !model.getItemsOff().isEmpty() || !model.getArmorSlots().isEmpty();
        boolean hasBodyParts = this.form != null && !this.form.parts.getAllTyped().isEmpty();

        boolean needsSmearBones = SmearRenderState.active && SmearRenderState.arc && ArcTrail.active;

        if (hasBodyParts || needsSmearBones || (stencilMap == null && hasEquipment))
        {
            this.captureMatrices(model);
        }

        if (stencilMap == null && hasEquipment)
        {
            this.renderItems(target, model, stack, EquipmentSlot.MAINHAND, ModelTransformationMode.THIRD_PERSON_RIGHT_HAND, model.getItemsMain(), finalColor, overlay, light);
            this.renderItems(target, model, stack, EquipmentSlot.OFFHAND, ModelTransformationMode.THIRD_PERSON_LEFT_HAND, model.getItemsOff(), finalColor, overlay, light);

            for (Map.Entry<ArmorType, ArmorSlot> entry : model.getArmorSlots().entrySet())
            {
                this.renderArmor(target, stack, entry.getKey(), entry.getValue(), finalColor, overlay, light);
            }
        }
    }

    /**
     * The channels phase for a reader outside the render: poses the model for the entity the
     * way the render does (rest &rarr; actions &rarr; pose) and leaves it there — the FK truth
     * the constraint stack starts from. {@code null} when the form has no model. A reader's
     * sample is never a repeat of the frame's evaluation, so the frame stamp is dropped first
     * and the evaluation always runs.
     */
    public ModelInstance evaluateChannels(IEntity entity, float transition)
    {
        this.ensureAnimator(transition);

        ModelInstance model = this.getModel();

        if (this.animator == null || model == null || model.model == null)
        {
            return null;
        }

        model.clearChannels();
        this.evaluateChannels(entity, model, transition);

        return model;
    }

    /**
     * The IK stage on the model as it stands (see {@link #evaluateChannels(IEntity, float)}):
     * the form's chains solved onto the bones' orientations, exactly as the render does before
     * drawing. {@code entityWorld} is the frame the film stands the entity in — what
     * {@code FilmEntityRenderer} renders it under — so the film's world-space targets are brought
     * into the model the way the render brings them; {@code null} solves against the model alone.
     */
    public void solveIK(ModelInstance model, Matrix4f entityWorld, float transition)
    {
        Matrix4f base = null;

        if (entityWorld != null)
        {
            /* The model's frame as the render establishes it: the entity's, then the form's own
             * transform and the model's scale, then the half turn every model renders under. */
            base = new Matrix4f(entityWorld);

            this.applyTransforms(base, transition);
            base.rotateY(MathUtils.PI);
        }

        this.applyIK(model, base);
    }

    private void applyIK(ModelInstance model, Matrix4f baseTransform)
    {
        model.form = this.form;

        boolean hasOverrides = baseTransform != null && this.form != null
            && (!this.form.ikTargetOverrides.isEmpty() || !this.form.poleTargetOverrides.isEmpty());

        if (!hasOverrides)
        {
            ModelIKRuntime.apply(model, null, null);
            return;
        }

        Matrix4f inv = new Matrix4f(baseTransform).invert();
        Map<String, Vector3f> local = toModelSpace(this.form.ikTargetOverrides, inv);
        Map<String, Vector3f> poleLocal = toModelSpace(this.form.poleTargetOverrides, inv);

        if (local.isEmpty() && poleLocal.isEmpty())
        {
            ModelIKRuntime.apply(model, null, null);
            return;
        }

        ModelIKRuntime.apply(model, local.isEmpty() ? null : local, poleLocal.isEmpty() ? null : poleLocal);
    }

    /** World-space target overrides into the model's local space (the space the solver and pivot frames use). */
    private static Map<String, Vector3f> toModelSpace(Map<String, Vector3f> world, Matrix4f inv)
    {
        Map<String, Vector3f> local = new HashMap<>(world.size() * 2);

        for (Map.Entry<String, Vector3f> entry : world.entrySet())
        {
            String key = entry.getKey();
            Vector3f worldPos = entry.getValue();

            if (key == null || key.isEmpty() || worldPos == null)
            {
                continue;
            }

            Vector3f pos = new Vector3f(worldPos);
            inv.transformPosition(pos);
            local.put(key, pos);
        }

        return local;
    }

    private void applyPhysics(IEntity target, ModelInstance model, float transition, Matrix4f baseTransform)
    {
        if (SmearRenderState.active && this == SmearRenderState.target)
        {
            return;
        }

        FormPoseEvents.MODEL_POSE.invoker().apply(this.form, target, model, transition, baseTransform, FormPoseEvents.Pass.RENDER);
        model.lastBaseTransform = baseTransform;
        model.form = this.form;
        ModelPhysicsRuntime.apply(target, model, transition, baseTransform);
    }

    private void applyConstraints(ModelInstance model)
    {
        ModelConstraintsRuntime.apply(model);
    }

    private void renderArmor(IEntity target, MatrixStack stack, ArmorType type, ArmorSlot armorSlot, Color color, int overlay, int light)
    {
        Matrix4f matrix = this.bones.get(armorSlot.group).matrix();

        if (matrix != null)
        {
            CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

            stack.push();
            MatrixStackUtils.multiply(stack, matrix);
            MatrixStackUtils.applyTransform(stack, armorSlot.transform);
            stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(180F));

            CustomVertexConsumerProvider.hijackVertexFormat((l) -> RenderSystem.enableBlend());

            /* Translucent armor layers ride the deferred sorted pass (see
             * CustomVertexConsumerProvider#draw(RenderLayer)); only reached outside picking. */
            Vector3f armorOrigin = stack.peek().getPositionMatrix().getTranslation(new Vector3f());

            FormTranslucentQueue.setSortOrigin(new Matrix4f(RenderSystem.getModelViewMatrix()).transformPosition(armorOrigin));

            ActorEntityRenderer.armorRenderer.renderArmorSlot(stack, consumers, target, type.slot, type, light);
            consumers.draw();
            FormTranslucentQueue.setSortOrigin(null);

            CustomVertexConsumerProvider.clearRunnables();

            stack.pop();

            RenderSystem.enableBlend();
            RenderSystem.enableDepthTest();
        }
    }

    private void renderItems(IEntity target, ModelInstance model, MatrixStack stack, EquipmentSlot slot, ModelTransformationMode mode, List<ArmorSlot> items, Color color, int overlay, int light)
    {
        ItemStack itemStack = target.getEquipmentStack(slot);

        if (itemStack != null && itemStack.isEmpty())
        {
            return;
        }

        /* The film's use state makes the vanilla item model predicates fire in
         * the third person too: a drawn bow bends and shows its arrow, a shield
         * blocks, a trident lifts. The donor must hold the very stack instance
         * being rendered - the predicates compare by identity. */
        ItemUsePose.Use use = ThirdPersonItemUse.get(target, slot == EquipmentSlot.MAINHAND);
        LivingEntity holder = use == null ? liveHolder(target) : ItemPredicateDonor.get(itemStack, use);

        for (ArmorSlot armorSlot : items)
        {
            Matrix4f matrix = this.bones.get(armorSlot.group).matrix();

            if (matrix != null)
            {
                CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

                stack.push();
                MatrixStackUtils.multiply(stack, matrix);
                stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90F));
                stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));
                stack.translate(0F, 0.125F, 0F);
                MatrixStackUtils.applyTransform(stack, armorSlot.transform);

                CustomVertexConsumerProvider.hijackVertexFormat((l) -> RenderSystem.enableBlend());

                /* Translucent item layers (potions, glass blocks in hand) ride the deferred
                 * sorted pass; only reached outside picking. */
                Vector3f itemOrigin = stack.peek().getPositionMatrix().getTranslation(new Vector3f());

                FormTranslucentQueue.setSortOrigin(new Matrix4f(RenderSystem.getModelViewMatrix()).transformPosition(itemOrigin));

                consumers.setSubstitute(BBSRendering.getColorConsumer(color));

                /* For some reason, due to Sodium and my color consumer, in some cases items like Trident,
                 * shield, etc. not get rendered, but if in another arm there is another item, it does render...
                 * So, I render a 0 size oak button to circumvent that bug! */
                if (model.model instanceof BOBJModel)
                {
                    stack.push();
                    stack.scale(0F, 0F, 0F);
                    MinecraftClient.getInstance().getItemRenderer().renderItem(null, new ItemStack(Items.OAK_BUTTON), mode, mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND, stack, consumers, target.getWorld(), light, overlay, 0);
                    consumers.draw();
                    stack.pop();
                }

                MinecraftClient.getInstance().getItemRenderer().renderItem(holder, itemStack, mode, mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND, stack, consumers, target.getWorld(), light, overlay, 0);
                consumers.draw();
                consumers.setSubstitute(null);
                FormTranslucentQueue.setSortOrigin(null);

                CustomVertexConsumerProvider.clearRunnables();

                stack.pop();

                RenderSystem.enableDepthTest();
            }
        }
    }

    /**
     * Outside of a film - a player morphed into a form, or the one being
     * recorded - the entity holding the item is real and knows what it is doing,
     * so vanilla's model predicates get it as is. The film's own actors never
     * reach here: their state comes from the clips through the donor above.
     */
    private static LivingEntity liveHolder(IEntity target)
    {
        return target instanceof MCEntity mc && mc.getMcEntity() instanceof LivingEntity living ? living : null;
    }

    @Override
    public boolean renderArm(MatrixStack matrices, int light, AbstractClientPlayerEntity player, Hand hand)
    {
        if (this.renderFirstPersonHand(matrices, light, hand))
        {
            return true;
        }

        return super.renderArm(matrices, light, player, hand);
    }

    /**
     * Vanilla's frame for an empty first-person hand — {@code HeldItemRenderer#renderArmHoldingItem}
     * with no swing and no equip progress, up to where {@code PlayerEntityRenderer#renderArm} (and so
     * {@link #renderArm} above) is entered. This is what the model editor's first-person preview
     * multiplies before {@link #renderFirstPersonHand}, so the preview matches the game. The main hand
     * is the right arm; a left-handed player is not modelled here.
     */
    public static void applyFirstPersonArm(MatrixStack stack, boolean mainHand)
    {
        float f = mainHand ? 1F : -1F;

        stack.translate(f * 0.64F, -0.6F, -0.72F);
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(f * 45F));
        stack.translate(f * -1F, 3.6F, 3.5F);
        stack.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(f * 120F));
        stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(200F));
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(f * -135F));
        stack.translate(f * 5.6F, 0F, 0F);
    }

    /**
     * The model's first-person hand: only the branch under the slot's bone, placed by the slot's
     * transform in the arm frame the caller has set up (the game's own, or
     * {@link #applyFirstPersonArm}). Shared by the in-game arm and the model editor's preview.
     * Returns false when the model has no slot for that hand.
     */
    public boolean renderFirstPersonHand(MatrixStack matrices, int light, Hand hand)
    {
        ModelInstance model = this.getModel();

        if (this.animator != null && model != null)
        {
            ArmorSlot slot = hand == Hand.MAIN_HAND ? model.getFpMain() : model.getFpOffhand();

            if (slot == null)
            {
                return false;
            }

            Link link = this.form.texture.get();
            Link texture = link == null ? model.getTexture() : link;
            Color contextColor = Color.white();
            Color formColor = this.form.color.get();

            for (ModelGroup group : model.getModel().getAllGroups())
            {
                ModelGroup g = group;
                boolean visible = false;

                while (g != null)
                {
                    if (g.id.equals(slot.group))
                    {
                        visible = true;

                        break;
                    }

                    g = g.parent;
                }

                group.visible = visible;
            }

            /* The cached channel evaluation is of the posed model, and this reset leaves the
             * bind pose behind: a stamp left standing would have the next pass restore only
             * the constraint writes on top of it - see evaluateChannels' own rest branch. */
            model.model.resetPose();
            model.clearChannels();

            matrices.push();
            matrices.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
            MatrixStackUtils.applyTransform(matrices, slot.transform);

            BBSModClient.getTextures().bindTexture(FormPbr.resolveAlbedo(this.form, "", texture, BBSModClient.getTextures().getTexture(texture)));

            Supplier<ShaderProgram> mainShader = BBSRendering.isIrisWorldShadersEnabled() || !model.isVAORendered()
                ? GameRenderer::getRenderTypeEntityTranslucentCullProgram
                : BBSShaders::getModel;

            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();

            this.renderingArm = true;

            /* Vanilla's renderArm zeroes the arm's pitch: the first person arm
             * is never bent by the use poses, they belong to the third person. */
            ItemUsePose.setSuppressed(true);

            try
            {
                this.renderModel(this.entity, mainShader, matrices, model, light, OverlayTexture.DEFAULT_UV, contextColor, formColor, false, null, 0F, null);
            }
            finally
            {
                this.renderingArm = false;
                ItemUsePose.setSuppressed(false);
            }

            for (ModelGroup group : model.getModel().getAllGroups())
            {
                group.visible = true;
            }

            matrices.pop();

            return true;
        }

        return false;
    }

    @Override
    public void render3D(FormRenderingContext context)
    {
        this.ensureAnimator(context.getTransition());

        ModelInstance model = this.getModel();

        if (this.animator != null && model != null)
        {
            Link link = this.form.texture.get();
            Link texture = link == null ? model.getTexture() : link;
            Color contextColor = new Color().set(context.color, true);
            Color formColor = this.form.color.get();

            if (context.isPicking())
            {
                contextColor.mul(formColor);
                formColor = Color.white();
            }
            this.evaluateChannels(context.entity, model, context.getTransition());

            context.stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
            if (context.world != null)
            {
                context.world.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
            }

            Texture textureObject = BBSModClient.getTextures().getTexture(texture);

            BBSModClient.getTextures().bindTexture(FormPbr.resolveAlbedo(this.form, "", texture, textureObject));

            /* Deliberately the wider question - "is a pack loaded at all" - and not
             * isIrisWorldShadersEnabled(). What hangs off this below is the alpha handling, and
             * that has to stay put where a pack can see the result. Inside a framebuffer form
             * the pack stops shading, but the pixels still end up in its world: dropping the
             * cutout degrade there turns blending back on, the parts land in the buffer
             * premultiplied with alpha squared, and the quad multiplies by alpha once more. */
            boolean irisWorld = BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld();

            /* Under shaders we can't split opaque/translucent per pixel (Iris strips our PassMode),
             * so a texture with semi-transparent texels would either hide what's behind it or drop
             * the whole model out of Photon's translucent handling. Degrade gracefully to alpha
             * cutout: the cutout program's baked alpha test turns fully-transparent texels into
             * proper holes and draws the rest as a solid, normally-shaded entity. Only for texture
             * translucency at full colour — a uniform colour fade must stay translucent, or the
             * cutout test would erase the whole faded model.
             *
             * The material tab's explicit render layer overrides the heuristic: SOLID and CUTOUT
             * draw immediately with blending off (CUTOUT rides the cutout program's alpha test
             * under Iris; without Iris the BBS shader's own discard covers it), TRANSLUCENT forbids
             * the cutout degrade so the model stays in the pack's translucent phase. */
            int renderLayer = this.form.renderLayer.get();
            boolean cutout = renderLayer == Form.LAYER_AUTO
                ? irisWorld && textureObject != null && textureObject.hasTranslucency()
                    && contextColor.a >= 1F && formColor.a >= 1F
                : renderLayer == Form.LAYER_CUTOUT && irisWorld;
            boolean noBlend = cutout || renderLayer == Form.LAYER_SOLID
                || (renderLayer == Form.LAYER_CUTOUT && !irisWorld);
            boolean suspendQueue = irisWorld || renderLayer == Form.LAYER_SOLID || renderLayer == Form.LAYER_CUTOUT;

            /* The program, unlike the alpha handling above, does follow whether the pack is
             * shading this very draw: off-screen it has stopped, and our own is the better one. */
            Supplier<ShaderProgram> mainShader = cutout
                ? GameRenderer::getRenderTypeEntityCutoutProgram
                : (BBSRendering.isIrisWorldShadersEnabled() || !model.isVAORendered())
                    ? GameRenderer::getRenderTypeEntityTranslucentCullProgram
                    : BBSShaders::getModel;
            Supplier<ShaderProgram> shader = this.getShader(context, mainShader, BBSShaders::getPickerModelsProgram);

            if (FramebufferDebug.inside())
            {
                FramebufferDebug.log("model", "shader=" + FramebufferDebug.shader(shader.get())
                    + " irisWorld=" + irisWorld + " shadingThisDraw=" + BBSRendering.isIrisWorldShadersEnabled()
                    + " vao=" + model.isVAORendered() + " cutout=" + cutout + " noBlend=" + noBlend + " suspendQueue=" + suspendQueue
                    + " picking=" + context.isPicking() + " renderLayer=" + renderLayer
                    + " texture=" + (textureObject == null ? "null" : textureObject.id + "/translucent=" + textureObject.hasTranslucency())
                    + " alpha=" + contextColor.a + "/" + formColor.a
                    + " | " + FramebufferDebug.bindings());
            }

            boolean wasActive = false;

            if (suspendQueue)
            {
                /* Under Iris the model always draws right now, in the phase its program is meant
                 * for. The end-of-frame replay runs after a deferred pack's shading composite —
                 * Photon never shades it and the model vanishes (a 1% colour fade used to fall
                 * into that path). Vanilla translucent entities don't sort either: vanilla-level
                 * blending is the ceiling under shaders, the sorted queue stays a no-shader
                 * feature. The explicit SOLID/CUTOUT layers opt out of the queue too. */
                wasActive = FormTranslucentQueue.suspend();
            }

            if (noBlend)
            {
                /* Blend off to match the vanilla cutout render type: semi-transparent texels
                 * draw solid instead of smearing over the gbuffer. */
                RenderSystem.disableBlend();
            }

            try
            {
                this.renderModel(context.entity, shader, context.stack, model, context.light, context.overlay, contextColor, formColor, false, context.stencilMap, context.getTransition(), context.world);
            }
            finally
            {
                if (FramebufferDebug.inside())
                {
                    FramebufferDebug.log("model", "after draw | " + FramebufferDebug.bindings());
                    FramebufferDebug.log("model", "after draw | " + FramebufferDebug.glState());
                    FramebufferDebug.log("model", "after draw | " + FramebufferDebug.samplers());
                }

                if (noBlend)
                {
                    RenderSystem.enableBlend();
                }

                if (suspendQueue)
                {
                    FormTranslucentQueue.restore(wasActive);
                }
            }
        }

        if (context.stencilMap == null && SmearRenderState.active && SmearRenderState.arc && ArcTrail.active)
        {
            Set<String> hidden = SmearRenderState.hide;

            for (Map.Entry<String, MatrixCacheEntry> entry : this.bones.entrySet())
            {
                if (hidden != null && hidden.contains(entry.getKey()))
                {
                    continue;
                }

                MatrixCacheEntry self = entry.getValue();

                if (self != null && self.matrix() != null)
                {
                    ArcTrail.setPivot(entry.getKey(), self.matrix().getTranslation(new Vector3f()));
                }

                String tip = this.tipBone(entry.getKey());
                MatrixCacheEntry tipEntry = tip.equals(entry.getKey()) ? self : this.bones.get(tip);

                if (tipEntry != null && tipEntry.matrix() != null)
                {
                    ArcTrail.add(entry.getKey(), tipEntry.matrix().getTranslation(new Vector3f()));
                }
            }
        }
    }

    @Override
    protected void updateStencilMap(FormRenderingContext context)
    {
        ModelInstance model = this.getModel();

        if (model == null || model.model == null || context.stencilMap == null)
        {
            return;
        }

        model.fillStencilMap(context.stencilMap, this.form);

        if (this.form != null)
        {
            ModelIKDebug.renderStencil(context.stack, model.model, this.form, context.stencilMap, this.form);
        }

        if (this.form != null)
        {
            ModelPhysicsDebug.renderStencil(context.stack, model.model, this.form, context.stencilMap, this.form);
        }
    }

    private void captureMatrices(ModelInstance model)
    {
        /* this.bones.clear()? */
        model.captureMatrices(this.bones);
    }

    @Override
    public void renderBodyParts(FormRenderingContext context)
    {
        context.stack.push();
        if (context.world != null)
        {
            context.world.push();
        }

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            Matrix4f matrix = part.filterBoneMatrix(this.bones.get(part.bone.get()).matrix());

            context.stack.push();
            if (context.world != null)
            {
                context.world.push();
            }

            if (matrix != null)
            {
                MatrixStackUtils.multiply(context.stack, matrix);
                if (context.world != null)
                {
                    MatrixStackUtils.multiply(context.world, matrix);
                }
            }
            else
            {
                context.stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
                if (context.world != null)
                {
                    context.world.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
                }
            }

            this.renderBodyPart(part, context);

            context.stack.pop();
            if (context.world != null)
            {
                context.world.pop();
            }
        }

        this.bones.clear();
        context.stack.pop();
        if (context.world != null)
        {
            context.world.pop();
        }

        if (context.stencilMap == null && !SmearRenderState.active && this.linesPose() != null && SmearReplayState.has(context.entity))
        {
            Matrix4f mat = new Matrix4f(context.stack.peek().getPositionMatrix());

            if (SmearRenderState.linesPending)
            {
                this.smearLineMat = mat;

                return;
            }

            this.drawMotionLines(mat, context.entity, context.getTransition());
        }
    }

    @Override
    public void collectMatrices(IEntity entity, MatrixStack stack, MatrixCache matrices, String prefix, float transition)
    {
        FormPoseEvents.PARENT_FRAME.invoker().capture(this.form, entity, stack.peek().getPositionMatrix(), prefix, transition);

        ModelInstance model = this.getModel();
        Matrix4f mm = new Matrix4f();
        Matrix4f oo = new Matrix4f();

        stack.push();
        this.applyTransforms(stack, true, transition);
        oo.set(stack.peek().getPositionMatrix());
        stack.pop();

        stack.push();
        this.applyTransforms(stack, false, transition);
        mm.set(stack.peek().getPositionMatrix());

        matrices.put(prefix, mm, oo);

        /* Collect bones and add them to matrix list */
        if (this.animator != null && model != null)
        {
            this.evaluateChannels(entity, model, transition);

            /* Solve IK here too, so a bone anchored to an IK-driven bone (a head pinned to
             * body_upper) rides the solved pose — these matrices feed the anchor system, the
             * gizmo and trackers, which otherwise see the FK-only pose the render path moved
             * past. The live-drag world-space target overrides need a base transform this
             * local pass doesn't carry, so the config/`ik`-track solve runs (controllers
             * keyed into the pose are already baked in and reached). */
            model.form = this.form;
            ModelIKRuntime.apply(model, null, null);
            FormPoseEvents.MODEL_POSE.invoker().apply(this.form, entity, model, transition, null, FormPoseEvents.Pass.MATRICES);

            stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
            this.captureMatrices(model);
        }

        for (Map.Entry<String, MatrixCacheEntry> entry : this.bones.entrySet())
        {
            Matrix4f matrix = new Matrix4f();
            Matrix4f o = new Matrix4f();

            stack.push();
            MatrixStackUtils.multiply(stack, entry.getValue().matrix());
            matrix.set(stack.peek().getPositionMatrix());
            stack.pop();

            stack.push();
            MatrixStackUtils.multiply(stack, entry.getValue().origin());
            o.set(stack.peek().getPositionMatrix());
            stack.pop();

            matrices.put(StringUtils.combinePaths(prefix, entry.getKey()), matrix, o, entry.getValue().evaluatedRotation());
        }

        /* Recursively do the same thing with body parts */
        for (BodyPart part : this.form.parts.getAllTyped())
        {
            Form form = part.getForm();

            if (form != null)
            {
                Matrix4f matrix = part.filterBoneMatrix(this.bones.get(part.bone.get()).matrix());

                stack.push();

                if (matrix != null)
                {
                    MatrixStackUtils.multiply(stack, matrix);
                }
                else
                {
                    stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
                }

                MatrixStackUtils.applyTransform(stack, part.transform.get());

                FormUtilsClient.getRenderer(form).collectMatrices(part.getRenderEntity(entity), stack, matrices, StringUtils.combinePaths(prefix, part.getId()), transition);

                stack.pop();
            }
        }

        stack.pop();

        this.bones.clear();
    }

    /**
     * Form-local displacement that drags the shadow under the model's perceived position: how far the
     * model has moved from its bind pose, counting BOTH the form's own transform (its keyframes) and
     * the anchor bone's root motion. Falls back to the base form-transform displacement when there's
     * no model or no anchor bone, so every form still shifts its shadow by its transform.
     */
    @Override
    public Vector3f getShadowDisplacement(IEntity entity, float transition)
    {
        ModelInstance model = this.getModel();

        if (model == null)
        {
            return super.getShadowDisplacement(entity, transition);
        }

        String anchor = model.getAnchor();

        if (anchor == null || anchor.isEmpty())
        {
            return super.getShadowDisplacement(entity, transition);
        }

        Vector3f current = this.sampleBoneOrigin(entity, transition, anchor, false);
        Vector3f rest = this.sampleBoneOrigin(entity, transition, anchor, true);

        if (current == null || rest == null)
        {
            return super.getShadowDisplacement(entity, transition);
        }

        return current.sub(rest);
    }

    /**
     * Capture a bone's origin translation in form-local space, either in the current animated pose
     * ({@code rest = false}) or the model's rest/bind pose ({@code rest = true}). Mirrors the root-form
     * portion of {@link #collectMatrices} so both samples share the same frame and the form's own
     * transform cancels out when they are subtracted.
     */
    private Vector3f sampleBoneOrigin(IEntity entity, float transition, String bone, boolean rest)
    {
        ModelInstance model = this.getModel();

        if (model == null)
        {
            return null;
        }

        MatrixStack stack = new MatrixStack();

        stack.push();

        /* The current sample includes the form's own transform (so its keyframes move the shadow); the
         * rest sample omits it and stays in the bind pose, so subtracting the two yields the full
         * displacement of the model from rest — form transform plus anchor-bone root motion. The
         * model's default scale is static, though, so it must be applied to BOTH samples or it won't
         * cancel and the bind pose ends up at a different height (a constant ~1/16 shadow sink). */
        if (rest)
        {
            Vector3f scale = model.getScale();

            stack.scale(scale.x, scale.y, scale.z);
        }
        else
        {
            this.applyTransforms(stack, false, transition);
        }

        if (rest || this.animator == null)
        {
            /* Same as above: the rest sample wipes the live channels the posed evaluation left,
             * so the stamp must go with them - otherwise the render that follows this sampling
             * hits the cache and draws the bind pose (the form's pose silently gone). */
            model.model.resetPose();
            model.clearChannels();
        }
        else
        {
            this.evaluateChannels(entity, model, transition);
        }

        stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
        this.captureMatrices(model);

        Vector3f result = null;
        MatrixCacheEntry entry = this.bones.get(bone);

        if (entry != null)
        {
            stack.push();
            MatrixStackUtils.multiply(stack, entry.origin());
            result = stack.peek().getPositionMatrix().getTranslation(new Vector3f());
            stack.pop();
        }

        this.bones.clear();
        stack.pop();

        return result;
    }

    @Override
    public void tick(IEntity entity)
    {
        this.ensureAnimator(0F);

        if (this.animator != null)
        {
            this.animator.update(entity);
        }
    }

    private static void copySmear(Pose target, Pose source)
    {
        for (Map.Entry<String, PoseTransform> entry : source.transforms.entrySet())
        {
            ISmearBone src = entry.getValue();

            if (!src.hasSmear() && src.smearCount() == 0F && src.smearFalloff() == 0F && src.smearDissolve() == 0F)
            {
                continue;
            }

            ISmearBone dst = target.getOrCreate(entry.getKey());

            dst.setSmear(src.smearX(), src.smearY(), src.smearZ());
            dst.setSmearCount(src.smearCount());
            dst.setSmearFalloff(src.smearFalloff());
            dst.setSmearDissolve(src.smearDissolve());
            dst.setSmearManual(src.smearManual());
            dst.setSmearArc(src.smearArc());
            dst.setSmearTime(src.smearTime());
            dst.setSmearStretch(src.smearStretch());
            dst.setSmearDensity(src.smearDensity());
            dst.setSmearOpacity(src.smearOpacity());
        }
    }

    private Link smearTextureLink()
    {
        Link link = this.form != null ? this.form.texture.get() : null;

        if (link == null)
        {
            ModelInstance model = this.getModel();

            if (model != null)
            {
                link = model.getTexture();
            }
        }

        return link;
    }

    private Pose linesPose()
    {
        return this.form instanceof IModelSmearChannels channels ? channels.linesPose().get() : null;
    }

    @Override
    public void drawDeferredLines()
    {
        if (this.smearLineMat == null)
        {
            return;
        }

        Matrix4f mat = this.smearLineMat;

        this.smearLineMat = null;

        if (this.linesPose() == null || SmearReplayState.replay == null)
        {
            return;
        }

        this.drawMotionLines(mat, SmearReplayState.entity, SmearReplayState.transition);
    }

    private void drawMotionLines(Matrix4f mat, IEntity entity, float transition)
    {
        Pose lines = this.linesPose();

        if (lines == null)
        {
            return;
        }

        Replay replay = SmearReplayState.replay;

        if (replay == null)
        {
            return;
        }

        float now = SmearReplayState.time();
        ShaderProgram previous = RenderSystem.getShader();
        boolean drew = false;

        for (Map.Entry<String, PoseTransform> entry : lines.transforms.entrySet())
        {
            ISmearBone line = entry.getValue();

            if (line.smearLines() <= 0F)
            {
                continue;
            }

            if (line.smearLines() >= 1.5F)
            {
                Vector3f pos = this.boneAtNow(entity, transition, replay, this.form, now, entry.getKey());

                if (pos != null)
                {
                    this.drawManualLines(mat, pos, entry.getValue(), line);
                    drew = true;
                }

                continue;
            }

            Vector3f[][] arcs = this.sampleLimb(entity, transition, replay, this.form, now, entry.getKey(), line);

            if (arcs != null)
            {
                this.drawLimbLines(mat, arcs, entry.getValue(), line);
                drew = true;
            }
        }

        replay.properties.applyProperties(this.form, now);
        ModelInstance model = this.getModel();

        if (model != null && this.animator != null)
        {
            model.model.resetPose();
            this.animator.applyActions(entity, model, transition);
            model.model.applyPose(this.getPose());
            model.form = this.form;
            ModelIKRuntime.apply(model, null, null);
        }

        this.bones.clear();

        if (drew && previous != null)
        {
            RenderSystem.setShader(() -> previous);
        }
    }

    private Vector3f boneAtNow(IEntity entity, float transition, Replay replay, Form form, float now, String key)
    {
        ModelInstance model = this.getModel();

        if (model == null || this.animator == null || model.model == null)
        {
            return null;
        }

        replay.properties.applyProperties(form, now);
        model.model.resetPose();
        this.animator.applyActions(entity, model, transition);
        model.model.applyPose(this.getPose());
        model.form = this.form;
        ModelIKRuntime.apply(model, null, null);
        this.captureMatrices(model);

        MatrixCacheEntry e = this.bones.get(this.tipBone(key));
        Vector3f pos = e != null && e.matrix() != null ? e.matrix().getTranslation(new Vector3f()) : null;

        this.bones.clear();

        return pos;
    }

    private Vector3f[][] sampleLimb(IEntity entity, float transition, Replay replay, Form form, float now, String key, ISmearBone line)
    {
        ModelInstance model = this.getModel();

        if (model == null || this.animator == null || model.model == null)
        {
            return null;
        }

        String end = this.tipBone(key);
        String base = model.model.getParentGroupKey(key);

        if (base == null)
        {
            base = key;
        }

        int samples = 10;
        float timeTicks = line.smearTime() > 0F ? line.smearTime() : 4F;
        float window = Math.min(timeTicks, now);

        if (window < 0.05F)
        {
            return null;
        }

        float reach = line.smearLinesOffsetX();
        Vector3f[] tip = new Vector3f[samples];
        Vector3f baseNow = null;

        for (int j = 0; j < samples; j++)
        {
            float f = (float) j / (samples - 1);
            float tk = now - f * window;

            replay.properties.applyProperties(form, tk);
            model.model.resetPose();
            this.animator.applyActions(entity, model, transition);
            model.model.applyPose(this.getPose());
            model.form = this.form;
            ModelIKRuntime.apply(model, null, null);
            this.captureMatrices(model);

            MatrixCacheEntry be = this.bones.get(base);
            MatrixCacheEntry ee = this.bones.get(end);
            Vector3f bp = be != null && be.matrix() != null ? be.matrix().getTranslation(new Vector3f()) : null;
            Vector3f ep = ee != null && ee.matrix() != null ? ee.matrix().getTranslation(new Vector3f()) : null;

            this.bones.clear();

            if (ep == null)
            {
                tip[j] = j > 0 ? tip[j - 1] : null;
                continue;
            }

            Vector3f endAnchor = new Vector3f(ep);

            if (bp != null)
            {
                Vector3f limb = new Vector3f(ep).sub(bp);
                float len = limb.length();

                if (len > 1e-4F)
                {
                    float ext = reach > 0F ? reach : Math.min(len * 0.6F, 0.3F);

                    endAnchor.add(new Vector3f(limb).div(len).mul(ext));
                }
            }

            tip[j] = endAnchor;

            if (j == 0)
            {
                baseNow = bp != null ? bp : new Vector3f(ep);
            }
        }

        if (tip[0] == null)
        {
            return null;
        }

        return new Vector3f[][] {tip, {baseNow != null ? baseNow : tip[0]}};
    }

    private void drawLimbLines(Matrix4f mat, Vector3f[][] data, PoseTransform transform, ISmearBone line)
    {
        Vector3f[] tip = data[0];
        Vector3f baseNow = data[1][0];
        int n = tip.length;

        if (tip[0] == null || tip[n - 1] == null)
        {
            return;
        }

        Vector3f head = tip[0];
        float span = head.distance(tip[n - 1]);
        float recent = head.distance(tip[Math.min(3, n - 1)]);

        if (span < 1e-4F || recent < 5e-3F)
        {
            return;
        }

        int count = line.smearLinesCount() > 0F ? Math.max(1, Math.round(line.smearLinesCount())) : 9;
        float thickness = line.smearLinesWidth() > 0F ? line.smearLinesWidth() : 0.035F;
        float volume = line.smearLinesSpread() > 0F ? line.smearLinesSpread() : 0.14F;
        float lengthMul = line.smearLinesOffsetY() > 0F ? line.smearLinesOffsetY() : 1F;
        boolean blunt = line.smearLinesOffsetZ() > 0F;

        float cr = transform.color.r;
        float cg = transform.color.g;
        float cb = transform.color.b;
        float ca = transform.color.a;

        if (line.smearLinesTexture() > 0F)
        {
            int argb = VfxTextureColor.average(this.smearTextureLink());

            cr = ((argb >> 16) & 0xFF) / 255F;
            cg = ((argb >> 8) & 0xFF) / 255F;
            cb = (argb & 0xFF) / 255F;
        }

        Vector3f limbDir = new Vector3f(head).sub(baseNow);
        limbDir = limbDir.lengthSquared() < 1e-8F ? new Vector3f(0F, 1F, 0F) : limbDir.normalize();
        Vector3f pu = new Vector3f(limbDir).cross(0F, 1F, 0F);
        pu = pu.lengthSquared() < 1e-6F ? new Vector3f(1F, 0F, 0F) : pu.normalize();
        Vector3f pv = new Vector3f(limbDir).cross(pu).normalize();
        Vector3f cam = new Matrix4f(mat).invert().transformPosition(new Vector3f());

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        Vector3f[] p = new Vector3f[n];

        for (int s = 0; s < count; s++)
        {
            float u = 0.05F + 0.95F * smearHash(s, 17);
            double ang = smearHash(s, 3) * Math.PI * 2.0;
            float r = volume * (0.2F + 0.8F * smearHash(s, 5));
            float ox = (float) (r * Math.cos(ang));
            float oy = (float) (r * Math.sin(ang));
            Vector3f origin = new Vector3f(baseNow).lerp(head, u).add(pu.x * ox + pv.x * oy, pu.y * ox + pv.y * oy, pu.z * ox + pv.z * oy);

            float lenJitter = 0.4F + 0.7F * smearHash(s, 7);
            float target = Math.min(recent * 4F * lenJitter, 0.7F) * lengthMul;
            float scale = target / span;

            for (int i = 0; i < n; i++)
            {
                p[i] = new Vector3f(tip[i]).sub(head).mul(scale).add(origin);
            }

            this.ribbonStrip(builder, mat, cam, p, thickness, blunt, cr, cg, cb, ca);
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private void ribbonStrip(BufferBuilder builder, Matrix4f mat, Vector3f cam, Vector3f[] p, float thickness, boolean blunt, float cr, float cg, float cb, float ca)
    {
        int n = p.length;
        Vector3f[] w = new Vector3f[n];

        for (int i = 0; i < n; i++)
        {
            Vector3f tan = new Vector3f();

            if (i > 0)
            {
                Vector3f in = new Vector3f(p[i]).sub(p[i - 1]);

                if (in.lengthSquared() > 1e-12F)
                {
                    tan.add(in.normalize());
                }
            }

            if (i < n - 1)
            {
                Vector3f out = new Vector3f(p[i + 1]).sub(p[i]);

                if (out.lengthSquared() > 1e-12F)
                {
                    tan.add(out.normalize());
                }
            }

            Vector3f wi = tan.cross(new Vector3f(p[i]).sub(cam));

            w[i] = wi.lengthSquared() < 1e-12F ? new Vector3f(1F, 0F, 0F) : wi.normalize();
        }

        for (int i = 0; i < n - 1; i++)
        {
            float t0 = (float) i / (n - 1);
            float t1 = (float) (i + 1) / (n - 1);
            float h0 = blunt ? thickness * 0.5F : thickness * 0.5F * (1F - t0);
            float h1 = blunt ? thickness * 0.5F : thickness * 0.5F * (1F - t1);
            float a0 = ca * (1F - t0 * 0.85F);
            float a1 = ca * (1F - t1 * 0.85F);

            vert(builder, mat, p[i], w[i], h0, cr, cg, cb, a0, 1);
            vert(builder, mat, p[i], w[i], h0, cr, cg, cb, a0, -1);
            vert(builder, mat, p[i + 1], w[i + 1], h1, cr, cg, cb, a1, -1);
            vert(builder, mat, p[i + 1], w[i + 1], h1, cr, cg, cb, a1, 1);
        }
    }

    private static void vert(BufferBuilder builder, Matrix4f mat, Vector3f point, Vector3f w, float half, float r, float g, float b, float a, int sign)
    {
        builder.vertex(mat, point.x + w.x * half * sign, point.y + w.y * half * sign, point.z + w.z * half * sign).color(r, g, b, a);
    }

    private void drawManualLines(Matrix4f mat, Vector3f pos, PoseTransform transform, ISmearBone line)
    {
        MatrixStack ms = new MatrixStack();

        ms.peek().getPositionMatrix().mul(mat);

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        this.drawLines(ms, pos, new Vector3f(), transform, line);
    }

    private void drawLines(MatrixStack stack, Vector3f pos, Vector3f delta, PoseTransform transform, ISmearBone line)
    {
        float motion = delta.length();
        boolean hasMotion = motion >= 0.02F;
        Vector3f dir = hasMotion ? new Vector3f(delta).div(motion) : new Vector3f(1F, 0F, 0F);
        float length = hasMotion ? motion : (line.smearLinesOffsetY() > 0F ? line.smearLinesOffsetY() : 0.3F);
        Quaternionf align = new Quaternionf().rotationTo(new Vector3f(1F, 0F, 0F), dir);

        int count = line.smearLinesCount() > 0F ? Math.max(1, Math.round(line.smearLinesCount())) : 4;
        float thickness = line.smearLinesWidth() > 0F ? line.smearLinesWidth() : 0.02F;
        float spread = line.smearLinesSpread() > 0F ? line.smearLinesSpread() : Math.max(length * 0.08F, 0.02F);

        Color color = transform.color;
        float cr = color.r;
        float cg = color.g;
        float cb = color.b;
        float ca = color.a;

        if (line.smearLinesTexture() > 0F)
        {
            int argb = VfxTextureColor.average(this.smearTextureLink());

            cr = ((argb >> 16) & 0xFF) / 255F;
            cg = ((argb >> 8) & 0xFF) / 255F;
            cb = (argb & 0xFF) / 255F;
        }

        Vector3f off = transform.translate;
        Vector3f rot = transform.rotate;
        Vector3f scale = transform.scale;

        stack.push();
        stack.translate(pos.x + off.x, pos.y + off.y, pos.z + off.z);
        stack.multiply(new Quaternionf().rotationZYX(rot.z, rot.y, rot.x));
        stack.scale(scale.x, scale.y, scale.z);

        for (int i = 0; i < count; i++)
        {
            float oy = (smearHash(i, 1) * 2F - 1F) * spread;
            float oz = (smearHash(i, 2) * 2F - 1F) * spread;
            float len = length * (0.6F + 0.4F * smearHash(i, 3));

            stack.push();
            stack.multiply(align);
            stack.translate(0F, oy, oz);
            Draw.renderBox(stack, 0F, -thickness, -thickness, len, thickness * 2F, thickness * 2F, cr, cg, cb, ca);
            stack.pop();
        }

        stack.pop();
    }

    @Override
    public void drawArcTrail(FormRenderingContext context)
    {
        if (ArcTrail.points.isEmpty())
        {
            return;
        }

        int argb = VfxTextureColor.average(this.smearTextureLink());
        float cr = Math.min(1F, ((argb >> 16) & 0xFF) / 255F + 0.45F);
        float cg = Math.min(1F, ((argb >> 8) & 0xFF) / 255F + 0.45F);
        float cb = Math.min(1F, (argb & 0xFF) / 255F + 0.45F);
        float ca = 0.4F;

        if (!trailLogged && !ArcTrail.points.isEmpty())
        {
            List<Vector3f> first = ArcTrail.points.values().iterator().next();

            if (first.size() >= 2)
            {
                float span = first.get(0).distance(first.get(first.size() - 1));

                if (span > 0.05F)
                {
                    trailLogged = true;
                    com.mojang.logging.LogUtils.getLogger().info("[smear-arc] trail: bones={} pts={} span={}",
                        ArcTrail.points.size(), first.size(), span);
                }
            }
        }

        boolean any = false;

        for (List<Vector3f> pts : ArcTrail.points.values())
        {
            if (pts.size() >= 2)
            {
                any = true;
                break;
            }
        }

        if (!any)
        {
            return;
        }

        ShaderProgram previous = RenderSystem.getShader();

        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        for (Map.Entry<String, List<Vector3f>> entry : ArcTrail.points.entrySet())
        {
            List<Vector3f> pts = entry.getValue();
            Vector3f pivot = ArcTrail.pivots.get(entry.getKey());

            if (pts.size() < 2 || pivot == null)
            {
                continue;
            }

            for (int i = 0; i < pts.size() - 1; i++)
            {
                Vector3f a = pts.get(i);
                Vector3f b = pts.get(i + 1);

                Draw.fillQuad(builder, context.stack,
                    pivot.x, pivot.y, pivot.z,
                    a.x, a.y, a.z,
                    b.x, b.y, b.z,
                    b.x, b.y, b.z,
                    cr, cg, cb, ca);
            }
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();

        if (previous != null)
        {
            RenderSystem.setShader(() -> previous);
        }
    }

    private String tipBone(String bone)
    {
        if (this.getModel() == null || this.getModel().model == null)
        {
            return bone;
        }

        String current = bone;

        for (int depth = 0; depth < 8; depth++)
        {
            java.util.Collection<String> children = this.getModel().model.getDirectChildrenKeys(current);

            if (children == null || children.isEmpty())
            {
                break;
            }

            current = children.iterator().next();
        }

        return current;
    }

    private static float smearHash(int i, int salt)
    {
        int h = (i * 73856093) ^ (salt * 19349663);

        h ^= h >>> 13;
        h *= 0x85ebca6b;
        h ^= h >>> 16;

        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }
}
