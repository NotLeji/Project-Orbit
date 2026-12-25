package mchorse.bbs_mod.ui.film.controller;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.CameraUtils;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.ProjectControllerContext;
import mchorse.bbs_mod.film.ProjectEntityRenderer;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.film.replays.CharacterFactory;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.RayTracing;
import mchorse.bbs_mod.utils.colors.Colors;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/**
 * Axiom-style viewport placement state for stamping single or brushed replays with fixed orientation.
 */
public class CharacterPlacementTool
{
    public static final double AIR_FALLBACK_DISTANCE = 8D;
    public static final float MAX_RAYCAST_DISTANCE = 256F;
    public static final int MAX_GHOST_ENTITIES = 32;

    private final UIProjectController controller;

    private final Vector3d targetPos = new Vector3d();
    private final List<Vector3d> targetPoints = new ArrayList<>();
    private final Random scatterRandom = new Random();
    private CharacterPlacementMath.BrushMode brushMode = CharacterPlacementMath.BrushMode.SINGLE;
    private SourceMode sourceMode = SourceMode.FORM;
    private Form templateForm;
    private Character templateReplay;
    private StubEntity ghostEntity;

    private long scatterSeed = 1L;
    private float brushRadius = 3F;
    private float brushSpacing = 2F;
    private float targetYaw;
    private float targetPitch;
    private float rotationStep = 90F;
    private int brushCount = 6;
    private boolean snapToSurface = true;
    private boolean active;
    private boolean placeAtCurrentTick;
    private boolean hasTarget;
    private boolean pendingOrbitClick;

    private boolean targetCacheValid;
    private int cachedMouseX;
    private int cachedMouseY;
    private int cachedViewX;
    private int cachedViewY;
    private int cachedViewW;
    private int cachedViewH;
    private double cachedCamX;
    private double cachedCamY;
    private double cachedCamZ;
    private float cachedCamRotX;
    private float cachedCamRotY;
    private float cachedCamRotZ;
    private float cachedCamFov;
    private CharacterPlacementMath.BrushMode cachedBrushMode;
    private float cachedBrushRadius;
    private int cachedBrushCount;
    private float cachedBrushSpacing;
    private boolean cachedSnapToSurface;
    private float cachedTargetYaw;
    private long cachedScatterSeed;
    private boolean cachedBlockSnap;
    private long cachedWorldBucket = Long.MIN_VALUE;

    private Character lastGhostTemplateReplay;
    private int lastGhostTemplateTick = Integer.MIN_VALUE;


    public CharacterPlacementTool(UIProjectController controller)
    {
        this.controller = controller;
    }


    public boolean isActive()
    {
        return this.active;
    }


    public SourceMode getSourceMode()
    {
        return this.sourceMode;
    }


    public CharacterPlacementMath.BrushMode getBrushMode()
    {
        return this.brushMode;
    }


    public void setBrushMode(CharacterPlacementMath.BrushMode brushMode)
    {
        this.brushMode = brushMode == null ? CharacterPlacementMath.BrushMode.SINGLE : brushMode;
    }


    public float getBrushRadius()
    {
        return this.brushRadius;
    }


    public void setBrushRadius(float radius)
    {
        this.brushRadius = MathUtils.clamp(radius, 0.5F, 32F);
    }


    public int getBrushCount()
    {
        return this.brushCount;
    }


    public void setBrushCount(int count)
    {
        this.brushCount = MathUtils.clamp(count, 1, CharacterPlacementMath.MAX_BRUSH_POINTS);
    }


    public float getBrushSpacing()
    {
        return this.brushSpacing;
    }


    public void setBrushSpacing(float spacing)
    {
        this.brushSpacing = MathUtils.clamp(spacing, 0.5F, 16F);
    }


    public boolean isSnapToSurface()
    {
        return this.snapToSurface;
    }


    public void setSnapToSurface(boolean snapToSurface)
    {
        this.snapToSurface = snapToSurface;
    }


    public float getTargetYaw()
    {
        return this.targetYaw;
    }


    public void setTargetYaw(float yaw)
    {
        this.targetYaw = CharacterPlacementMath.wrapDegrees(yaw);
    }


    public float getTargetPitch()
    {
        return this.targetPitch;
    }


    public void setTargetPitch(float pitch)
    {
        this.targetPitch = CharacterPlacementMath.clampPitch(pitch);
    }


    public float getRotationStep()
    {
        return this.rotationStep;
    }


    public void setRotationStep(float step)
    {
        this.rotationStep = MathUtils.clamp(step, 1F, 180F);
    }


    public void stepRotate(boolean clockwise)
    {
        this.targetYaw = CharacterPlacementMath.stepYaw(this.targetYaw, clockwise ? this.rotationStep : -this.rotationStep);
        UIUtils.playClick();
    }


    public void faceCamera()
    {
        this.targetYaw = CharacterPlacementMath.wrapDegrees(CharacterPlacementMath.facingCameraYaw(this.controller.panel.getCamera().rotation.y));
        UIUtils.playClick();
    }


    public void resetOrientation()
    {
        this.targetYaw = 0F;
        this.targetPitch = 0F;
        UIUtils.playClick();
    }


    public void reseedScatter()
    {
        this.scatterSeed = this.scatterRandom.nextLong();
        UIUtils.playClick();
    }


    public void adjustBrushSize(float delta)
    {
        if (this.brushMode == CharacterPlacementMath.BrushMode.LINE)
        {
            this.setBrushSpacing(this.brushSpacing + delta);

            return;
        }

        this.setBrushRadius(this.brushRadius + delta);
    }


    public boolean handleScrollResize(double wheel, boolean shift)
    {
        if (wheel == 0D)
        {
            return false;
        }

        int dir = wheel > 0D ? 1 : -1;

        if (shift)
        {
            if (this.brushMode == CharacterPlacementMath.BrushMode.GRID)
            {
                this.setBrushSpacing(this.brushSpacing + dir * 0.5F);
            }
            else if (this.brushMode != CharacterPlacementMath.BrushMode.SINGLE)
            {
                this.setBrushCount(this.brushCount + dir);
            }

            return true;
        }

        if (this.brushMode == CharacterPlacementMath.BrushMode.SINGLE)
        {
            return false;
        }

        this.adjustBrushSize(dir * 0.5F);

        return true;
    }


    public boolean isPlaceAtCurrentTick()
    {
        return this.placeAtCurrentTick;
    }


    public void setPlaceAtCurrentTick(boolean placeAtCurrentTick)
    {
        this.placeAtCurrentTick = placeAtCurrentTick;
    }


    public void togglePlaceAtCurrentTick()
    {
        this.placeAtCurrentTick = !this.placeAtCurrentTick;
    }


    public Form getActiveForm()
    {
        if (this.sourceMode == SourceMode.CLONE_REPLAY && this.templateReplay != null)
        {
            return this.templateReplay.form.get();
        }

        return this.templateForm;
    }


    public String getSourceSummary()
    {
        if (this.sourceMode == SourceMode.CLONE_REPLAY && this.templateReplay != null)
        {
            return "Clone: " + this.templateReplay.getName();
        }

        return this.templateForm == null ? "Empty" : this.templateForm.getDisplayName();
    }


    public int getTargetTick()
    {
        return this.placeAtCurrentTick ? this.controller.panel.getCursor() : 0;
    }


    public boolean hasTarget()
    {
        return this.hasTarget;
    }


    public Vector3d getTargetPos()
    {
        return new Vector3d(this.targetPos);
    }


    public int getTargetPointCount()
    {
        return this.targetPoints.size();
    }


    public void setActive(boolean active)
    {
        if (active == this.active)
        {
            return;
        }

        if (!active)
        {
            this.active = false;
            this.hasTarget = false;
            this.targetPoints.clear();
            this.pendingOrbitClick = false;
            this.ghostEntity = null;

            return;
        }

        if (this.controller.panel.getData() == null || this.controller.isRecording() || this.controller.isControlling())
        {
            return;
        }

        this.active = true;
        this.hasTarget = false;
        this.targetPoints.clear();
        this.pendingOrbitClick = false;
        this.controller.picker.cancelTargetPick();
        this.controller.picker.clearCache();

        if (this.getActiveForm() == null)
        {
            this.seedInitialTemplate();
        }
        else
        {
            this.syncGhostEntity();
        }
    }


    public void setFilm(Project film)
    {
        this.templateReplay = null;

        if (this.sourceMode == SourceMode.CLONE_REPLAY)
        {
            this.sourceMode = SourceMode.FORM;
        }

        this.hasTarget = false;
        this.targetPoints.clear();
        this.pendingOrbitClick = false;

        if (this.active && film != null && this.templateForm == null)
        {
            this.seedInitialTemplate();
        }
        else
        {
            this.syncGhostEntity();
        }
    }


    public void selectFormMode()
    {
        this.sourceMode = SourceMode.FORM;

        if (this.templateForm == null)
        {
            this.seedInitialTemplate();
        }
        else
        {
            this.syncGhostEntity();
        }
    }


    public void selectForm(Form form)
    {
        this.sourceMode = SourceMode.FORM;
        this.templateForm = FormUtils.copy(form);
        this.syncGhostEntity();
    }


    public boolean selectCloneSelected()
    {
        Character selected = this.controller.getReplay();

        if (selected == null)
        {
            return false;
        }

        Character copy = new Character("");

        copy.copy(selected);
        this.templateReplay = copy;
        this.sourceMode = SourceMode.CLONE_REPLAY;

        float baseYaw = copy.keyframes.yaw.getKeyframes().isEmpty()
            ? 0F
            : copy.keyframes.yaw.getKeyframes().get(0).getValue().floatValue();
        float basePitch = copy.keyframes.pitch.getKeyframes().isEmpty()
            ? 0F
            : copy.keyframes.pitch.getKeyframes().get(0).getValue().floatValue();

        this.setTargetYaw(baseYaw);
        this.setTargetPitch(basePitch);
        this.syncGhostEntity();

        return true;
    }


    public void openFormEditor()
    {
        UIFormPalette palette = UIFormPalette.open(this.controller.panel, true, this.getActiveForm(), (form) ->
        {
            this.selectForm(form);
            this.controller.panel.placementEditor.syncSelection();
        });

        if (palette != null)
        {
            palette.updatable();
        }
    }


    public void beginOrbitClick()
    {
        this.pendingOrbitClick = true;
    }


    public boolean consumeOrbitClick(UIContext context, boolean dragged)
    {
        if (!this.pendingOrbitClick)
        {
            return false;
        }

        this.pendingOrbitClick = false;

        if (!this.active || this.controller.panel.isFlying() || dragged || context.mouseButton != 0)
        {
            return false;
        }

        this.stamp();

        return true;
    }


    public void updateTarget(UIContext context)
    {
        if (!this.active || this.controller.panel.isFlying() || this.controller.isCovered())
        {
            this.hasTarget = false;
            this.targetPoints.clear();
            this.targetCacheValid = false;

            return;
        }

        Area viewport = this.controller.panel.preview.getViewport();

        if (!viewport.isInside(context) || this.controller.panel.preview.icons.area.isInside(context))
        {
            this.hasTarget = false;
            this.targetPoints.clear();
            this.targetCacheValid = false;

            return;
        }

        World world = MinecraftClient.getInstance().world;

        if (world == null)
        {
            this.hasTarget = false;
            this.targetPoints.clear();
            this.targetCacheValid = false;

            return;
        }

        Camera camera = this.controller.panel.getCamera();
        boolean blockSnap = Window.isShiftPressed();
        long worldBucket = world.getTime() / 5L;

        if (this.targetCacheValid
            && this.cachedMouseX == context.mouseX
            && this.cachedMouseY == context.mouseY
            && this.cachedViewX == viewport.x
            && this.cachedViewY == viewport.y
            && this.cachedViewW == viewport.w
            && this.cachedViewH == viewport.h
            && this.cachedCamX == camera.position.x
            && this.cachedCamY == camera.position.y
            && this.cachedCamZ == camera.position.z
            && this.cachedCamRotX == camera.rotation.x
            && this.cachedCamRotY == camera.rotation.y
            && this.cachedCamRotZ == camera.rotation.z
            && this.cachedCamFov == camera.fov
            && this.cachedBrushMode == this.brushMode
            && this.cachedBrushRadius == this.brushRadius
            && this.cachedBrushCount == this.brushCount
            && this.cachedBrushSpacing == this.brushSpacing
            && this.cachedSnapToSurface == this.snapToSurface
            && this.cachedTargetYaw == this.targetYaw
            && this.cachedScatterSeed == this.scatterSeed
            && this.cachedBlockSnap == blockSnap
            && this.cachedWorldBucket == worldBucket)
        {
            return;
        }

        this.targetCacheValid = true;
        this.cachedMouseX = context.mouseX;
        this.cachedMouseY = context.mouseY;
        this.cachedViewX = viewport.x;
        this.cachedViewY = viewport.y;
        this.cachedViewW = viewport.w;
        this.cachedViewH = viewport.h;
        this.cachedCamX = camera.position.x;
        this.cachedCamY = camera.position.y;
        this.cachedCamZ = camera.position.z;
        this.cachedCamRotX = camera.rotation.x;
        this.cachedCamRotY = camera.rotation.y;
        this.cachedCamRotZ = camera.rotation.z;
        this.cachedCamFov = camera.fov;
        this.cachedBrushMode = this.brushMode;
        this.cachedBrushRadius = this.brushRadius;
        this.cachedBrushCount = this.brushCount;
        this.cachedBrushSpacing = this.brushSpacing;
        this.cachedSnapToSurface = this.snapToSurface;
        this.cachedTargetYaw = this.targetYaw;
        this.cachedScatterSeed = this.scatterSeed;
        this.cachedBlockSnap = blockSnap;
        this.cachedWorldBucket = worldBucket;

        Vector3f rayOffset = new Vector3f();
        Vector3f rayDirection = CameraUtils.getMouseRay(camera.projection, camera.view, context.mouseX, context.mouseY, viewport.x, viewport.y, viewport.w, viewport.h, rayOffset);
        Vector3d rayOrigin = new Vector3d(camera.position).add(rayOffset.x, rayOffset.y, rayOffset.z);

        BlockHitResult hit = RayTracing.rayTrace(
            world,
            RayTracing.fromVector3d(rayOrigin),
            RayTracing.fromVector3f(rayDirection),
            MAX_RAYCAST_DISTANCE
        );

        Vector3d rawCenter = hit.getType() != HitResult.Type.MISS
            ? new Vector3d(hit.getPos().x, hit.getPos().y, hit.getPos().z)
            : CharacterPlacementMath.fallbackAirPosition(rayOrigin, rayDirection, AIR_FALLBACK_DISTANCE);
        boolean hitBlock = hit.getType() != HitResult.Type.MISS;

        this.targetPos.set(CharacterPlacementMath.snapPosition(rawCenter, blockSnap));
        this.targetPoints.clear();

        List<Vector3d> points = CharacterPlacementMath.generateBrushPoints(
            this.brushMode,
            rawCenter,
            this.targetYaw,
            this.brushRadius,
            this.brushCount,
            this.brushSpacing,
            this.scatterSeed
        );

        for (Vector3d point : points)
        {
            if (hitBlock && this.snapToSurface && point.distanceSquared(rawCenter) > 1e-6D)
            {
                this.snapPointToSurface(world, rawCenter, point);
            }

            this.targetPoints.add(CharacterPlacementMath.snapPosition(point, blockSnap));
        }

        this.hasTarget = !this.targetPoints.isEmpty();
    }


    private void snapPointToSurface(World world, Vector3d rawCenter, Vector3d point)
    {
        double topY = rawCenter.y + Math.max(4D, this.brushRadius);
        double maxDown = Math.max(16F, this.brushRadius * 2F + 8F);
        BlockHitResult vertical = RayTracing.rayTrace(
            world,
            RayTracing.fromVector3d(new Vector3d(point.x, topY, point.z)),
            RayTracing.fromVector3f(new Vector3f(0F, -1F, 0F)),
            maxDown
        );

        if (vertical.getType() == HitResult.Type.BLOCK)
        {
            point.y = vertical.getPos().y;
        }
    }


    public void renderGhost(WorldRenderContext context)
    {
        if (BBSRendering.isIrisShadowPass() || !this.active || !this.hasTarget || this.targetPoints.isEmpty() || this.controller.panel.isFlying() || this.controller.isCovered())
        {
            return;
        }

        this.renderAnchorMarkers(context);

        if (this.ghostEntity == null || this.ghostEntity.getForm() == null)
        {
            return;
        }

        int entityCap = Math.min(this.targetPoints.size(), MAX_GHOST_ENTITIES);
        int targetTick = this.getTargetTick();

        if (this.sourceMode == SourceMode.CLONE_REPLAY && this.templateReplay != null)
        {
            if (this.lastGhostTemplateReplay != this.templateReplay || this.lastGhostTemplateTick != targetTick)
            {
                this.templateReplay.properties.applyProperties(this.ghostEntity.getForm(), targetTick);
                this.lastGhostTemplateReplay = this.templateReplay;
                this.lastGhostTemplateTick = targetTick;
            }
        }

        RenderSystem.enableBlend();

        for (int i = 0; i < entityCap; i++)
        {
            Vector3d pos = this.targetPoints.get(i);

            this.ghostEntity.setPosition(pos.x, pos.y, pos.z);
            this.ghostEntity.setPrevX(pos.x);
            this.ghostEntity.setPrevY(pos.y);
            this.ghostEntity.setPrevZ(pos.z);
            this.ghostEntity.setYaw(this.targetYaw);
            this.ghostEntity.setPrevYaw(this.targetYaw);
            this.ghostEntity.setHeadYaw(this.targetYaw);
            this.ghostEntity.setPrevHeadYaw(this.targetYaw);
            this.ghostEntity.setBodyYaw(this.targetYaw);
            this.ghostEntity.setPrevBodyYaw(this.targetYaw);
            this.ghostEntity.setPitch(this.targetPitch);
            this.ghostEntity.setPrevPitch(this.targetPitch);

            ProjectEntityRenderer.renderEntity(ProjectControllerContext.instance
                .setup(this.controller.getEntities(), this.ghostEntity, null, context)
                .color(Colors.setA(0x88DDFF, 0.55F))
                .transition(0F));
        }
    }


    public boolean stamp()
    {
        Project film = this.controller.panel.getData();

        if (!this.active || !this.hasTarget || this.targetPoints.isEmpty() || film == null)
        {
            return false;
        }

        List<Vector3d> positions = new ArrayList<>(this.targetPoints.size());

        for (Vector3d point : this.targetPoints)
        {
            positions.add(new Vector3d(point));
        }

        return this.stampPositions(film, positions);
    }


    public int stampAt(Vector3d center)
    {
        Project film = this.controller.panel.getData();

        if (film == null || center == null)
        {
            return 0;
        }

        List<Vector3d> points = CharacterPlacementMath.generateBrushPoints(
            this.brushMode,
            center,
            this.targetYaw,
            this.brushRadius,
            this.brushCount,
            this.brushSpacing,
            this.scatterSeed
        );
        World world = MinecraftClient.getInstance().world;

        for (Vector3d point : points)
        {
            if (world != null && this.snapToSurface && point.distanceSquared(center) > 1e-6D)
            {
                this.snapPointToSurface(world, center, point);
            }
        }

        return this.stampPositions(film, points) ? points.size() : 0;
    }


    private boolean stampPositions(Project film, List<Vector3d> positions)
    {
        if (positions.isEmpty())
        {
            return false;
        }

        Character[] lastCreated = new Character[1];
        int tick = this.getTargetTick();
        float yaw = this.targetYaw;
        float pitch = this.targetPitch;

        this.controller.panel.flushUndo();

        BaseValue.edit(film.replays, IValueListener.FLAG_UNMERGEABLE, (replays) ->
        {
            for (Vector3d pos : positions)
            {
                if (this.sourceMode == SourceMode.CLONE_REPLAY && this.templateReplay != null)
                {
                    lastCreated[0] = CharacterFactory.fromTemplate(film, this.templateReplay, pos, pitch, yaw, tick);
                }
                else
                {
                    lastCreated[0] = CharacterFactory.fromForm(film, this.templateForm, "", pos, pitch, yaw, tick);
                }
            }
        });

        this.controller.panel.flushUndo();

        if (lastCreated[0] != null)
        {
            this.recordRecentForm(lastCreated[0].form.get());
            this.controller.panel.replayEditor.replaysList.replays.showPlacedReplay(lastCreated[0]);

            if (this.brushMode == CharacterPlacementMath.BrushMode.SCATTER)
            {
                this.scatterSeed = this.scatterRandom.nextLong();
            }

            UIUtils.playClick();

            return true;
        }

        return false;
    }


    private void recordRecentForm(Form form)
    {
        if (form == null)
        {
            return;
        }

        List<Form> recent = BBSModClient.getFormCategories().getRecentForms().getCategories().get(0).getForms();
        BaseType formData = FormUtils.toData(form);

        for (Form existing : recent)
        {
            if (Objects.equals(FormUtils.toData(existing), formData))
            {
                return;
            }
        }

        BBSModClient.getFormCategories().getRecentForms().getCategories().get(0).addForm(FormUtils.copy(form));
    }


    private void seedInitialTemplate()
    {
        Character selected = this.controller.getReplay();

        if (selected != null && selected.form.get() != null)
        {
            this.templateForm = FormUtils.copy(selected.form.get());
        }
        else
        {
            List<Form> recent = BBSModClient.getFormCategories().getRecentForms().getCategories().get(0).getForms();

            if (!recent.isEmpty())
            {
                this.templateForm = FormUtils.copy(recent.get(0));
            }
        }

        this.syncGhostEntity();
    }


    private void syncGhostEntity()
    {
        Form form = this.getActiveForm();

        if (form == null)
        {
            this.ghostEntity = null;

            return;
        }

        World world = MinecraftClient.getInstance().world;

        if (world == null)
        {
            this.ghostEntity = null;

            return;
        }

        this.ghostEntity = new StubEntity(world);
        this.ghostEntity.setForm(FormUtils.copy(form));
        this.lastGhostTemplateReplay = null;
        this.lastGhostTemplateTick = Integer.MIN_VALUE;
    }


    private void renderAnchorMarkers(WorldRenderContext context)
    {
        if (this.targetPoints.isEmpty())
        {
            return;
        }

        net.minecraft.client.render.Camera camera = context.camera();
        MatrixStack stack = context.matrixStack();
        double camX = camera.getPos().x;
        double camY = camera.getPos().y;
        double camZ = camera.getPos().z;

        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        for (Vector3d point : this.targetPoints)
        {
            double rx = point.x - camX;
            double ry = point.y - camY;
            double rz = point.z - camZ;

            Draw.appendBox(builder, stack, rx - 0.3D, ry, rz - 0.3D, 0.6D, 0.02D, 0.6D, 0.45F, 0.85F, 1F, 0.7F, 0.015F);
        }

        if (this.brushMode != CharacterPlacementMath.BrushMode.SINGLE && this.brushMode != CharacterPlacementMath.BrushMode.LINE)
        {
            double rx = this.targetPos.x - camX;
            double ry = this.targetPos.y - camY;
            double rz = this.targetPos.z - camZ;
            double d = this.brushRadius * 2D;

            Draw.appendBox(builder, stack, rx - this.brushRadius, ry, rz - this.brushRadius, d, 0.02D, d, 0.35F, 0.75F, 1F, 0.45F, 0.015F);
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }


    public enum SourceMode
    {
        FORM,
        CLONE_REPLAY
    }
}
