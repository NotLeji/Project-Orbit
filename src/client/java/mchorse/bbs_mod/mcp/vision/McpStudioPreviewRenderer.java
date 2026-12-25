package mchorse.bbs_mod.mcp.vision;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.tracks.TrackContext;
import mchorse.bbs_mod.forms.FormRenderLast;
import mchorse.bbs_mod.forms.FormTranslucentQueue;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.mcp.McpDispatcher;
import mchorse.bbs_mod.mcp.McpProtocol;
import mchorse.bbs_mod.mcp.tools.McpToolHelpers;
import mchorse.bbs_mod.physics.client.collision.FormBounds;
import mchorse.bbs_mod.physics.collision.CollisionShape;
import mchorse.bbs_mod.ui.model_editor.ModelCubeFrames;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/**
 * Isolated offscreen studio renderer for Form and Model MCP previews.
 * Renders directly to an independent FBO without relying on world chunks, player distance,
 * PerfPolicy, or LodEngine.
 */
public final class McpStudioPreviewRenderer
{
    private static final float OUTLINE_THICKNESS = 1F / 256F;
    private static final float DEFAULT_BG_R = 0.118F;
    private static final float DEFAULT_BG_G = 0.125F;
    private static final float DEFAULT_BG_B = 0.149F;

    private static final McpVisionFramebuffer STUDIO_FBO = new McpVisionFramebuffer();


    public static JsonObject handleFormPreview(JsonObject args)
    {
        return McpDispatcher.runOnClient(() -> captureAndBuildResult(args, false));
    }


    public static JsonObject handleModelPreview(JsonObject args)
    {
        return McpDispatcher.runOnClient(() -> captureAndBuildResult(args, true));
    }


    public static void destroy()
    {
        STUDIO_FBO.destroy();
    }


    private static JsonObject captureAndBuildResult(JsonObject args, boolean modelMode)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null)
        {
            throw new IllegalStateException("Minecraft client is not initialized");
        }

        ResolvedTarget resolved = resolveTarget(args, modelMode);
        int tick = McpToolHelpers.optionalInt(args, "tick", 0);
        String format = McpTextVision.parseFormat(args);

        if (!McpTextVision.FORMAT_IMAGE.equals(format))
        {
            return buildTextStudioResult(args, mc, resolved, tick, format, modelMode);
        }

        StubEntity entity = new StubEntity(mc.world);
        Form copy = preparePreviewForm(resolved, entity, tick, McpToolHelpers.optionalString(args, "animation"));

        int width = McpCameraPose.clampWidth(McpToolHelpers.optionalInt(args, "width", 512));
        int height = McpCameraPose.clampHeight(McpToolHelpers.optionalInt(args, "height", 512));
        String angle = McpToolHelpers.optionalString(args, "angle", modelMode ? "sheet" : "three_quarter").toLowerCase(Locale.ROOT);
        String focusBone = McpToolHelpers.optionalString(args, "focusBone");
        String highlightBone = McpToolHelpers.optionalString(args, "highlightBone");
        int highlightCube = McpToolHelpers.optionalInt(args, "highlightCube", -1);
        boolean showPivots = McpToolHelpers.optionalBool(args, "showPivots", false);
        boolean showWireframe = McpToolHelpers.optionalBool(args, "showWireframe", false);
        boolean showBounds = McpToolHelpers.optionalBool(args, "showBounds", false);
        boolean hasCustomAngle = McpToolHelpers.hasArg(args, "yaw") || McpToolHelpers.hasArg(args, "pitch");
        float customYaw = (float) McpToolHelpers.optionalDouble(args, "yaw", -35D);
        float customPitch = (float) McpToolHelpers.optionalDouble(args, "pitch", 20D);
        float customFov = MathUtils.clamp((float) McpToolHelpers.optionalDouble(args, "fov", 45D), 15F, 120F);
        float customDistance = McpToolHelpers.hasArg(args, "distance") ? (float) McpToolHelpers.optionalDouble(args, "distance", -1D) : -1F;
        float[] bg = parseBgColor(McpToolHelpers.optionalString(args, "bgColor"));

        Bounds bounds = computeBounds(copy);
        FormRenderer renderer = FormUtilsClient.getRenderer(copy);
        MatrixCache bones = renderer != null ? renderer.collectMatrices(entity, 0F) : null;
        Vector3f center = new Vector3f(
            (bounds.min.x + bounds.max.x) * 0.5F,
            (bounds.min.y + bounds.max.y) * 0.5F,
            (bounds.min.z + bounds.max.z) * 0.5F
        );
        float radius = Math.max(0.25F, bounds.radius());
        boolean focused = false;

        if (focusBone != null && !focusBone.isEmpty() && bones != null && bones.has(focusBone))
        {
            MatrixCacheEntry entry = bones.get(focusBone);

            if (entry != null)
            {
                entry.matrix().getTranslation(center);
                radius = Math.min(radius, 0.75F);
                focused = true;
            }
        }

        float distance = customDistance > 0F
            ? customDistance
            : (float) ((radius / Math.sin(MathUtils.toRad(customFov * 0.5F))) * 1.25D);
        distance = Math.max(0.6F, distance);

        byte[] png = renderStudioImage(
            copy, entity, bones, bounds, center, distance, customFov,
            width, height, angle, hasCustomAngle, customYaw, customPitch, bg,
            showPivots, showWireframe, showBounds, focusBone, highlightBone, highlightCube, tick
        );

        JsonObject meta = buildPreviewMetadata(
            args, copy, resolved, bounds, width, height, angle, tick, distance,
            focused ? focusBone : "", showPivots, showWireframe, showBounds, png
        );

        return McpProtocol.imageWithTextResult(Base64.getEncoder().encodeToString(png), "image/png", meta.toString());
    }


    private static JsonObject buildTextStudioResult(
        JsonObject args,
        MinecraftClient mc,
        ResolvedTarget resolved,
        int defaultTick,
        String format,
        boolean modelMode
    )
    {
        String animation = McpToolHelpers.optionalString(args, "animation");
        String angle = McpToolHelpers.optionalString(args, "angle", modelMode ? "sheet" : "three_quarter").toLowerCase(Locale.ROOT);
        String focusBone = McpToolHelpers.optionalString(args, "focusBone");
        String highlightBone = McpToolHelpers.optionalString(args, "highlightBone");
        int highlightCube = McpToolHelpers.optionalInt(args, "highlightCube", -1);
        boolean hasCustomAngle = McpToolHelpers.hasArg(args, "yaw") || McpToolHelpers.hasArg(args, "pitch");
        float customYaw = (float) McpToolHelpers.optionalDouble(args, "yaw", -35D);
        float customPitch = (float) McpToolHelpers.optionalDouble(args, "pitch", 20D);
        float customFov = MathUtils.clamp((float) McpToolHelpers.optionalDouble(args, "fov", 45D), 15F, 120F);
        float customDistance = McpToolHelpers.hasArg(args, "distance") ? (float) McpToolHelpers.optionalDouble(args, "distance", -1D) : -1F;
        int cols = McpTextVision.resolveCols(args);
        int rows = McpTextVision.resolveRows(args);
        boolean isSheet = "sheet".equals(angle) || "sheet_2x2".equals(angle) || "contact_sheet".equals(angle);
        List<Integer> ticks = McpTextVision.resolveStudioTicks(args, defaultTick);

        JsonArray frames = new JsonArray();
        String formType = "";

        for (int sampleTick : ticks)
        {
            StubEntity entity = new StubEntity(mc.world);
            Form copy = preparePreviewForm(resolved, entity, sampleTick, animation);
            formType = copy.getFormId();

            Bounds bounds = computeBounds(copy);
            FormRenderer renderer = FormUtilsClient.getRenderer(copy);
            MatrixCache bones = renderer != null ? renderer.collectMatrices(entity, 0F) : null;
            Vector3f center = new Vector3f(
                (bounds.min.x + bounds.max.x) * 0.5F,
                (bounds.min.y + bounds.max.y) * 0.5F,
                (bounds.min.z + bounds.max.z) * 0.5F
            );
            float radius = Math.max(0.25F, bounds.radius());

            if (focusBone != null && !focusBone.isEmpty() && bones != null && bones.has(focusBone))
            {
                MatrixCacheEntry entry = bones.get(focusBone);

                if (entry != null && entry.matrix() != null)
                {
                    entry.matrix().getTranslation(center);
                    radius = Math.min(radius, 0.75F);
                }
            }

            float distance = customDistance > 0F
                ? customDistance
                : (float) ((radius / Math.sin(MathUtils.toRad(customFov * 0.5F))) * 1.25D);
            distance = Math.max(0.6F, distance);

            McpTextVision.StudioGeometry geometry = McpTextVision.extractStudioGeometry(
                copy, bones, bounds.min, bounds.max, highlightBone, highlightCube
            );

            JsonObject frameObj = new JsonObject();
            frameObj.addProperty("tick", sampleTick);

            if (isSheet)
            {
                String[] presets = new String[] {"front", "three_quarter", "right", "top"};
                JsonArray views = new JsonArray();

                for (String preset : presets)
                {
                    float[] yp = presetAngles(preset);
                    McpCameraPose pose = McpTextVision.buildStudioCameraPose(center, distance, customFov, yp[0], yp[1], cols, rows);
                    views.add(McpTextVision.renderStudioAngle(copy, geometry, pose, preset, format, cols, rows));
                }

                frameObj.add("views", views);
            }
            else
            {
                float[] yp = hasCustomAngle ? new float[] {customYaw, customPitch} : presetAngles(angle);
                McpCameraPose pose = McpTextVision.buildStudioCameraPose(center, distance, customFov, yp[0], yp[1], cols, rows);
                frameObj.add("view", McpTextVision.renderStudioAngle(copy, geometry, pose, hasCustomAngle ? "custom" : angle, format, cols, rows));
            }

            frames.add(frameObj);
        }

        JsonObject out = new JsonObject();
        out.addProperty("format", format);
        out.addProperty("source", resolved.sourceLabel);
        out.addProperty("formType", formType);
        out.addProperty("angle", angle);

        if (animation != null && !animation.isEmpty())
        {
            out.addProperty("animation", animation);
        }

        out.addProperty("frameCount", frames.size());
        out.add("frames", frames);

        return McpProtocol.textResult(out.toString());
    }


    private static Form preparePreviewForm(ResolvedTarget resolved, StubEntity entity, int tick, String animation)
    {
        Form copy = FormUtils.copy(resolved.form);

        if (copy == null)
        {
            throw new IllegalStateException("Could not clone form for studio preview");
        }

        if (resolved.replay != null)
        {
            resolved.replay.keyframes.apply(tick, entity);
            entity.setPosition(0D, 0D, 0D);
            entity.setPrevX(0D);
            entity.setPrevY(0D);
            entity.setPrevZ(0D);
            entity.setBodyYaw(0F);
            entity.setPrevBodyYaw(0F);
            entity.setYaw(0F);
            entity.setPrevYaw(0F);
            entity.setHeadYaw(0F);
            entity.setPrevHeadYaw(0F);
            resolved.replay.properties.apply(TrackContext.frame(copy, 0F, null), tick, 1F);
        }

        if (copy instanceof ModelForm modelForm && animation != null && !animation.isEmpty())
        {
            FormRenderer renderer = FormUtilsClient.getRenderer(modelForm);

            if (renderer instanceof ModelFormRenderer modelRenderer)
            {
                ModelInstance model = modelRenderer.getModel();

                if (model == null || model.animations == null || !model.animations.animations.containsKey(animation))
                {
                    String available = model != null && model.animations != null
                        ? String.join(", ", model.animations.animations.keySet())
                        : "";

                    throw new IllegalArgumentException("Unknown animation '" + animation + "'. Available: [" + available + "]");
                }

                modelRenderer.ensureAnimator(0F);

                if (modelRenderer.getAnimator() != null)
                {
                    modelRenderer.getAnimator().playAnimation(animation);
                }
            }
        }

        entity.setAge(Math.max(0, tick));
        int stepCount = Math.min(Math.max(tick, 1), 40);

        for (int i = 0; i < stepCount; i++)
        {
            copy.update(entity);
        }

        return copy;
    }


    private static JsonObject buildPreviewMetadata(
        JsonObject args,
        Form copy,
        ResolvedTarget resolved,
        Bounds bounds,
        int width,
        int height,
        String angle,
        int tick,
        float distance,
        String focusedBone,
        boolean showPivots,
        boolean showWireframe,
        boolean showBounds,
        byte[] png
    )
    {
        JsonObject meta = new JsonObject();
        meta.addProperty("width", width);
        meta.addProperty("height", height);
        meta.addProperty("angle", angle);
        meta.addProperty("formType", copy.getFormId());
        meta.addProperty("source", resolved.sourceLabel);
        meta.addProperty("tick", tick);
        meta.addProperty("distance", distance);
        meta.addProperty("focusedBone", focusedBone);
        meta.addProperty("showPivots", showPivots);
        meta.addProperty("showWireframe", showWireframe);
        meta.addProperty("showBounds", showBounds);

        JsonArray minArr = new JsonArray();
        minArr.add(bounds.min.x);
        minArr.add(bounds.min.y);
        minArr.add(bounds.min.z);
        JsonArray maxArr = new JsonArray();
        maxArr.add(bounds.max.x);
        maxArr.add(bounds.max.y);
        maxArr.add(bounds.max.z);
        meta.add("boundsMin", minArr);
        meta.add("boundsMax", maxArr);

        String savePath = McpToolHelpers.optionalString(args, "savePath");

        if (savePath != null && !savePath.isEmpty())
        {
            Path saved = writeSafePng(savePath, png);
            meta.addProperty("savedPath", saved.toString());
        }

        return meta;
    }


    private static byte[] renderStudioImage(
        Form form,
        StubEntity entity,
        MatrixCache bones,
        Bounds bounds,
        Vector3f center,
        float distance,
        float fov,
        int width,
        int height,
        String angle,
        boolean hasCustomAngle,
        float customYaw,
        float customPitch,
        float[] bg,
        boolean showPivots,
        boolean showWireframe,
        boolean showBounds,
        String focusBone,
        String highlightBone,
        int highlightCube,
        int tick
    )
    {
        int[] prevViewport = UIUtils.currentViewport();
        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        boolean prevScissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        int[] prevScissor = new int[4];

        if (prevScissorEnabled)
        {
            GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, prevScissor);
        }

        float[] prevClear = new float[4];
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, prevClear);

        Matrix4f prevProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter prevSorter = RenderSystem.getVertexSorting();
        Matrix4f prevMV = new Matrix4f(RenderSystem.getModelViewMatrix());
        Vector3f prevLight0 = RenderSystem.shaderLightDirections[0];
        Vector3f prevLight1 = RenderSystem.shaderLightDirections[1];
        boolean queueWasActive = FormTranslucentQueue.suspend();
        boolean renderLastWasActive = FormRenderLast.suspend();
        Matrix4fStack mvStack = RenderSystem.getModelViewStack();

        try
        {
            SimpleFramebuffer fbo = STUDIO_FBO.ensureSize(width, height);

            fbo.beginWrite(false);
            RenderSystem.viewport(0, 0, width, height);
            RenderSystem.disableScissor();
            RenderSystem.clearColor(bg[0], bg[1], bg[2], 1F);
            RenderSystem.clearDepth(1D);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);

            mvStack.pushMatrix();
            mvStack.identity();
            RenderSystem.applyModelViewMatrix();

            boolean isSheet = "sheet".equals(angle) || "sheet_2x2".equals(angle) || "contact_sheet".equals(angle);

            if (isSheet)
            {
                int hw = Math.max(1, width / 2);
                int hh = Math.max(1, height / 2);

                renderViewport(form, entity, bones, bounds, center, distance, fov, 0, hh, hw, height - hh, 0F, 10F, showPivots, showWireframe, showBounds, focusBone, highlightBone, highlightCube, tick);
                renderViewport(form, entity, bones, bounds, center, distance, fov, hw, hh, width - hw, height - hh, -35F, 20F, showPivots, showWireframe, showBounds, focusBone, highlightBone, highlightCube, tick);
                renderViewport(form, entity, bones, bounds, center, distance, fov, 0, 0, hw, hh, -90F, 10F, showPivots, showWireframe, showBounds, focusBone, highlightBone, highlightCube, tick);
                renderViewport(form, entity, bones, bounds, center, distance, fov, hw, 0, width - hw, hh, 0F, 82F, showPivots, showWireframe, showBounds, focusBone, highlightBone, highlightCube, tick);
            }
            else
            {
                float[] angles = hasCustomAngle ? new float[] {customYaw, customPitch} : presetAngles(angle);
                renderViewport(form, entity, bones, bounds, center, distance, fov, 0, 0, width, height, angles[0], angles[1], showPivots, showWireframe, showBounds, focusBone, highlightBone, highlightCube, tick);
            }

            mvStack.popMatrix();
            fbo.endWrite();

            return STUDIO_FBO.capturePngBytes();
        }
        catch (Exception e)
        {
            throw new RuntimeException("Studio preview render failed: " + e.getMessage(), e);
        }
        finally
        {
            mvStack.pushMatrix();
            mvStack.identity();
            mvStack.mul(prevMV);
            RenderSystem.applyModelViewMatrix();
            mvStack.popMatrix();

            RenderSystem.setProjectionMatrix(prevProj, prevSorter);
            RenderSystem.setShaderLights(prevLight0, prevLight1);
            FormTranslucentQueue.restore(queueWasActive);
            FormRenderLast.restore(renderLastWasActive);

            RenderSystem.clearColor(prevClear[0], prevClear[1], prevClear[2], prevClear[3]);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
            UIUtils.restoreViewport(prevViewport);

            if (prevScissorEnabled)
            {
                RenderSystem.enableScissor(prevScissor[0], prevScissor[1], prevScissor[2], prevScissor[3]);
            }
            else
            {
                RenderSystem.disableScissor();
            }
        }
    }


    private static void renderViewport(
        Form form,
        StubEntity entity,
        MatrixCache bones,
        Bounds bounds,
        Vector3f center,
        float distance,
        float fov,
        int vx,
        int vy,
        int vw,
        int vh,
        float yawDeg,
        float pitchDeg,
        boolean showPivots,
        boolean showWireframe,
        boolean showBounds,
        String focusBone,
        String highlightBone,
        int highlightCube,
        int tick
    )
    {
        RenderSystem.viewport(vx, vy, vw, vh);
        RenderSystem.enableScissor(vx, vy, vw, vh);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        Camera camera = new Camera();
        camera.setFov(fov);
        camera.setFarNear(0.05F, Math.max(100F, distance * 8F));
        camera.updatePerspectiveProjection(vw, vh);

        float yawRad = MathUtils.toRad(yawDeg);
        float pitchRad = MathUtils.toRad(pitchDeg);
        camera.rotation.set(pitchRad, yawRad, 0F);
        camera.updateView();

        float cosP = (float) Math.cos(pitchRad);
        float sinP = (float) Math.sin(pitchRad);
        float cosY = (float) Math.cos(yawRad);
        float sinY = (float) Math.sin(yawRad);

        camera.position.set(
            center.x - sinY * cosP * distance,
            center.y + sinP * distance,
            center.z + cosY * cosP * distance
        );

        RenderSystem.setProjectionMatrix(camera.projection, VertexSorter.BY_Z);
        InverseView.set(new Matrix3f(camera.view).invert());

        Vector3f lightA = new Vector3f(0F, 0.85F, -1F).normalize();
        Vector3f lightB = new Vector3f(0F, 0.85F, 1F).normalize();
        Matrix3f lightMatrix = new Matrix3f(camera.view);
        lightMatrix.transform(lightA);
        lightMatrix.transform(lightB);
        RenderSystem.setupLevelDiffuseLighting(lightA, lightB);

        MatrixStack stack = new MatrixStack();
        stack.push();
        MatrixStackUtils.multiply(stack, camera.view);
        stack.translate(-camera.position.x, -camera.position.y, -camera.position.z);

        FormRenderingContext formContext = new FormRenderingContext()
            .set(FormRenderType.PREVIEW, entity, stack, LightmapTextureManager.pack(15, 15), OverlayTexture.DEFAULT_UV, 0F)
            .camera(camera)
            .modelRenderer(tick);

        FormTranslucentQueue.begin();
        FormUtilsClient.render(form, formContext);
        FormTranslucentQueue.flush();

        if (showWireframe && form instanceof ModelForm && bones != null)
        {
            renderModelWireframe(stack, form, bones, highlightBone, highlightCube);
        }

        if (showBounds)
        {
            Draw.renderBox(
                stack,
                bounds.min.x, bounds.min.y, bounds.min.z,
                bounds.max.x - bounds.min.x,
                bounds.max.y - bounds.min.y,
                bounds.max.z - bounds.min.z,
                0.35F, 0.85F, 1F, 0.85F,
                OUTLINE_THICKNESS
            );
        }

        if (showPivots && bones != null)
        {
            renderPivotAxes(stack, bones, focusBone, highlightBone, vh);
        }

        DiffuseLighting.disableGuiDepthLighting();
        stack.pop();
        RenderSystem.disableScissor();
    }


    private static void renderModelWireframe(MatrixStack stack, Form form, MatrixCache bones, String highlightBone, int highlightCube)
    {
        if (!(FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer))
        {
            return;
        }

        ModelInstance instance = renderer.getModel();

        if (instance == null || !(instance.model instanceof Model cubic))
        {
            return;
        }

        for (ModelGroup group : cubic.getOrderedGroups())
        {
            MatrixCacheEntry entry = bones.get(group.id);

            if (entry == null)
            {
                continue;
            }

            Matrix4f groupFrame = ModelCubeFrames.groupFrame(entry, group);

            for (int i = 0; i < group.cubes.size(); i++)
            {
                ModelCube cube = group.cubes.get(i);
                Vector3f min = ModelCubeFrames.boxMin(cube, new Vector3f());
                Vector3f max = ModelCubeFrames.boxMax(cube, new Vector3f());
                boolean highlighted = highlightBone != null && highlightBone.equals(group.id)
                    && (highlightCube < 0 || highlightCube == i);
                int color = highlighted ? Colors.setA(0xFFFFB000, 1F) : Colors.setA(Colors.WHITE, 0.65F);

                stack.push();
                MatrixStackUtils.multiply(stack, ModelCubeFrames.cubeFrame(groupFrame, cube));
                Draw.renderBox(
                    stack,
                    min.x, min.y, min.z,
                    max.x - min.x, max.y - min.y, max.z - min.z,
                    Colors.getR(color), Colors.getG(color), Colors.getB(color), Colors.getA(color),
                    OUTLINE_THICKNESS
                );
                stack.pop();
            }
        }
    }


    private static void renderPivotAxes(MatrixStack stack, MatrixCache bones, String focusBone, String highlightBone, int viewportHeight)
    {
        RenderSystem.disableDepthTest();

        String single = (focusBone != null && !focusBone.isEmpty())
            ? focusBone
            : (highlightBone != null && !highlightBone.isEmpty() ? highlightBone : null);

        if (single != null && bones.has(single))
        {
            MatrixCacheEntry entry = bones.get(single);

            if (entry != null)
            {
                drawCompactAxes(stack, entry.matrix(), 0.28F);
            }
        }
        else
        {
            for (String key : bones.keySet())
            {
                MatrixCacheEntry entry = bones.get(key);

                if (entry == null)
                {
                    continue;
                }

                drawCompactAxes(stack, entry.matrix(), 0.14F);
            }
        }

        RenderSystem.enableDepthTest();
    }


    private static void drawCompactAxes(MatrixStack stack, Matrix4f matrix, float length)
    {
        float t = Math.max(0.006F, length * 0.045F);

        stack.push();
        MatrixStackUtils.multiply(stack, matrix);
        Draw.renderBox(stack, 0F, -t, -t, length, t * 2F, t * 2F, 1F, 0.2F, 0.2F, 1F, t);
        Draw.renderBox(stack, -t, 0F, -t, t * 2F, length, t * 2F, 0.2F, 1F, 0.2F, 1F, t);
        Draw.renderBox(stack, -t, -t, 0F, t * 2F, t * 2F, length, 0.25F, 0.55F, 1F, 1F, t);
        Draw.renderBox(stack, -t * 1.6F, -t * 1.6F, -t * 1.6F, t * 3.2F, t * 3.2F, t * 3.2F, 1F, 1F, 1F, 1F, t);
        stack.pop();
    }


    private static ResolvedTarget resolveTarget(JsonObject args, boolean modelMode)
    {
        String modelKey = McpToolHelpers.optionalString(args, "model");

        if (modelMode || (modelKey != null && !modelKey.isEmpty() && !McpToolHelpers.hasArg(args, "replayIndex") && !McpToolHelpers.hasArg(args, "formData")))
        {
            if (modelKey == null || modelKey.isEmpty())
            {
                throw new IllegalArgumentException("Missing required model parameter for model preview");
            }

            ModelInstance instance = BBSModClient.getModels().reloadModel(modelKey);

            if (instance == null)
            {
                throw new IllegalArgumentException("Model not found: " + modelKey);
            }

            ModelForm mf = new ModelForm();
            mf.model.set(modelKey);

            return new ResolvedTarget(mf, null, "model:" + modelKey);
        }

        String rawFormData = McpToolHelpers.optionalString(args, "formData");

        if (rawFormData != null && !rawFormData.isEmpty())
        {
            BaseType parsed = DataToString.fromString(rawFormData);

            if (!(parsed instanceof MapType map))
            {
                throw new IllegalArgumentException("Invalid SNBT formData");
            }

            Form parsedForm = FormUtils.fromData(map);

            if (parsedForm == null)
            {
                throw new IllegalArgumentException("Could not parse formData into a Form");
            }

            return new ResolvedTarget(parsedForm, null, "formData");
        }

        Project film = McpToolHelpers.resolveFilm(args);
        int replayIndex = McpToolHelpers.optionalInt(args, "replayIndex", 0);
        String formPath = McpToolHelpers.optionalString(args, "formPath");
        Character replay = McpToolHelpers.requireReplay(film, replayIndex);
        Form target = McpToolHelpers.resolveForm(replay.form.get(), formPath);

        return new ResolvedTarget(target, (formPath == null || formPath.isEmpty()) ? replay : null, "replay:" + film.getId() + "#" + replayIndex);
    }


    private static Bounds computeBounds(Form form)
    {
        if (form instanceof ModelForm mf)
        {
            ModelInstance instance = BBSModClient.getModels().getModel(mf.model.get());

            if (instance == null && mf.model.get() != null && !mf.model.get().isEmpty())
            {
                instance = BBSModClient.getModels().loadModel(mf.model.get());
            }

            if (instance != null && instance.model instanceof Model cubic)
            {
                Vector3f min = new Vector3f(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY);
                Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY);
                boolean found = false;

                for (ModelGroup group : cubic.getOrderedGroups())
                {
                    Vector3f gMin = new Vector3f();
                    Vector3f gMax = new Vector3f();

                    if (group.getGeometryBounds(gMin, gMax))
                    {
                        min.min(gMin);
                        max.max(gMax);
                        found = true;
                    }
                }

                if (found)
                {
                    /* Model pixel coordinates are 1/16th block; scale to world meters. */
                    Vector3f scale = instance.config != null ? instance.config.scale.get() : new Vector3f(1F, 1F, 1F);
                    min.mul(scale.x / 16F, scale.y / 16F, scale.z / 16F);
                    max.mul(scale.x / 16F, scale.y / 16F, scale.z / 16F);

                    return new Bounds(min, max);
                }
            }
        }

        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY);

        for (CollisionShape shape : FormBounds.of(form))
        {
            Vector3f half = new Vector3f(shape.size()).mul(0.5F);
            min.min(new Vector3f(shape.offset()).sub(half));
            max.max(new Vector3f(shape.offset()).add(half));
        }

        if (!Float.isFinite(min.x))
        {
            return new Bounds(new Vector3f(-0.5F, 0F, -0.5F), new Vector3f(0.5F, 1.8F, 0.5F));
        }

        return new Bounds(min, max);
    }


    private static float[] presetAngles(String angle)
    {
        return switch (angle)
        {
            case "front" -> new float[] {0F, 10F};
            case "back" -> new float[] {180F, 10F};
            case "right" -> new float[] {-90F, 10F};
            case "left" -> new float[] {90F, 10F};
            case "top" -> new float[] {0F, 82F};
            case "bottom" -> new float[] {0F, -82F};
            case "three_quarter", "iso", "isometric", "perspective" -> new float[] {-35F, 20F};
            default -> throw new IllegalArgumentException("Unsupported preview angle: " + angle + " (use front, back, left, right, top, bottom, three_quarter, or sheet)");
        };
    }


    private static float[] parseBgColor(String hex)
    {
        if (hex == null || hex.isEmpty())
        {
            return new float[] {DEFAULT_BG_R, DEFAULT_BG_G, DEFAULT_BG_B};
        }

        String clean = hex.startsWith("#") ? hex.substring(1) : hex;

        try
        {
            int rgb = (int) Long.parseLong(clean, 16);

            return new float[] {
                ((rgb >> 16) & 0xFF) / 255F,
                ((rgb >> 8) & 0xFF) / 255F,
                (rgb & 0xFF) / 255F
            };
        }
        catch (NumberFormatException e)
        {
            return new float[] {DEFAULT_BG_R, DEFAULT_BG_G, DEFAULT_BG_B};
        }
    }


    private static Path writeSafePng(String rawPath, byte[] png)
    {
        try
        {
            Path resolved = McpToolHelpers.resolveGameSafePath(rawPath);

            if (resolved.getParent() != null)
            {
                Files.createDirectories(resolved.getParent());
            }

            Files.write(resolved, png);

            return resolved;
        }
        catch (IllegalArgumentException e)
        {
            throw e;
        }
        catch (Exception e)
        {
            throw new RuntimeException("Failed to write studio preview PNG: " + e.getMessage(), e);
        }
    }


    private McpStudioPreviewRenderer()
    {}


    private record ResolvedTarget(Form form, Character replay, String sourceLabel)
    {}


    private record Bounds(Vector3f min, Vector3f max)
    {
        float radius()
        {
            float dx = this.max.x - this.min.x;
            float dy = this.max.y - this.min.y;
            float dz = this.max.z - this.min.z;

            return (float) Math.sqrt(dx * dx + dy * dy + dz * dz) * 0.5F;
        }
    }
}
