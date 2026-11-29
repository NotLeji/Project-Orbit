package mchorse.bbs_mod.ui.film.controller;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.CameraUtils;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmControllerContext;
import mchorse.bbs_mod.film.FilmEntityRenderer;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.utils.RenderFrame;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.film.replays.ReplayFactory;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.RayTracing;
import mchorse.bbs_mod.utils.colors.Colors;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.List;
import java.util.Objects;

/**
 * Axiom-style viewport placement state for stamping replays directly at the cursor raycast.
 */
public class ReplayPlacementTool
{
    public static final double AIR_FALLBACK_DISTANCE = 8D;
    public static final float MAX_RAYCAST_DISTANCE = 256F;

    private final UIFilmController controller;

    private final Vector3d targetPos = new Vector3d();
    private SourceMode sourceMode = SourceMode.FORM;
    private Form templateForm;
    private Replay templateReplay;
    private StubEntity ghostEntity;

    private boolean active;
    private boolean placeAtCurrentTick;
    private float targetYaw;
    private boolean hasTarget;
    private boolean pendingOrbitClick;


    public ReplayPlacementTool(UIFilmController controller)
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


    public boolean isPlaceAtCurrentTick()
    {
        return this.placeAtCurrentTick;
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


    public void setFilm(Film film)
    {
        this.templateReplay = null;

        if (this.sourceMode == SourceMode.CLONE_REPLAY)
        {
            this.sourceMode = SourceMode.FORM;
        }

        this.hasTarget = false;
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
        Replay selected = this.controller.getReplay();

        if (selected == null)
        {
            return false;
        }

        Replay copy = new Replay("");

        copy.copy(selected);
        this.templateReplay = copy;
        this.sourceMode = SourceMode.CLONE_REPLAY;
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

            return;
        }

        Area viewport = this.controller.panel.preview.getViewport();

        if (!viewport.isInside(context) || this.controller.panel.preview.icons.area.isInside(context))
        {
            this.hasTarget = false;

            return;
        }

        World world = MinecraftClient.getInstance().world;

        if (world == null)
        {
            this.hasTarget = false;

            return;
        }

        Camera camera = this.controller.panel.getCamera();
        Vector3f rayOffset = new Vector3f();
        Vector3f rayDirection = CameraUtils.getMouseRay(camera.projection, camera.view, context.mouseX, context.mouseY, viewport.x, viewport.y, viewport.w, viewport.h, rayOffset);
        Vector3d rayOrigin = new Vector3d(camera.position).add(rayOffset.x, rayOffset.y, rayOffset.z);

        BlockHitResult hit = RayTracing.rayTrace(
            world,
            RayTracing.fromVector3d(rayOrigin),
            RayTracing.fromVector3f(rayDirection),
            MAX_RAYCAST_DISTANCE
        );

        Vector3d rawPos = hit.getType() != HitResult.Type.MISS
            ? new Vector3d(hit.getPos().x, hit.getPos().y, hit.getPos().z)
            : ReplayPlacementMath.fallbackAirPosition(rayOrigin, rayDirection, AIR_FALLBACK_DISTANCE);

        this.targetPos.set(ReplayPlacementMath.snapPosition(rawPos, Window.isShiftPressed()));
        this.targetYaw = ReplayPlacementMath.facingCameraYaw(camera.rotation.y);
        this.hasTarget = true;
    }


    public void renderGhost(WorldRenderContext context)
    {
        if (BBSRendering.isIrisShadowPass() || !this.active || !this.hasTarget || this.controller.panel.isFlying() || this.controller.isCovered())
        {
            return;
        }

        this.renderAnchorMarker(context);

        if (this.ghostEntity == null || this.ghostEntity.getForm() == null)
        {
            return;
        }

        this.ghostEntity.setPosition(this.targetPos.x, this.targetPos.y, this.targetPos.z);
        this.ghostEntity.setPrevX(this.targetPos.x);
        this.ghostEntity.setPrevY(this.targetPos.y);
        this.ghostEntity.setPrevZ(this.targetPos.z);
        this.ghostEntity.setYaw(this.targetYaw);
        this.ghostEntity.setPrevYaw(this.targetYaw);
        this.ghostEntity.setHeadYaw(this.targetYaw);
        this.ghostEntity.setPrevHeadYaw(this.targetYaw);
        this.ghostEntity.setBodyYaw(this.targetYaw);
        this.ghostEntity.setPrevBodyYaw(this.targetYaw);
        this.ghostEntity.setPitch(0F);
        this.ghostEntity.setPrevPitch(0F);

        if (this.sourceMode == SourceMode.CLONE_REPLAY && this.templateReplay != null)
        {
            this.templateReplay.properties.applyProperties(this.ghostEntity.getForm(), this.getTargetTick());
        }

        RenderFrame.invalidate();
        RenderSystem.enableBlend();

        FilmEntityRenderer.renderEntity(FilmControllerContext.instance
            .setup(this.controller.getEntities(), this.ghostEntity, null, context)
            .color(Colors.setA(0x88DDFF, 0.55F))
            .transition(0F));

        RenderFrame.invalidate();
    }


    public boolean stamp()
    {
        Film film = this.controller.panel.getData();

        if (!this.active || !this.hasTarget || film == null)
        {
            return false;
        }

        Vector3d pos = new Vector3d(this.targetPos);
        Replay[] created = new Replay[1];
        int tick = this.getTargetTick();
        float yaw = this.targetYaw;

        this.controller.panel.flushUndo();

        BaseValue.edit(film.replays, IValueListener.FLAG_UNMERGEABLE, (replays) ->
        {
            if (this.sourceMode == SourceMode.CLONE_REPLAY && this.templateReplay != null)
            {
                created[0] = ReplayFactory.fromTemplate(film, this.templateReplay, pos, 0F, yaw, tick);
            }
            else
            {
                created[0] = ReplayFactory.fromForm(film, this.templateForm, "", pos, 0F, yaw, tick);
            }
        });

        this.controller.panel.flushUndo();

        if (created[0] != null)
        {
            this.recordRecentForm(created[0].form.get());
            this.controller.panel.replayEditor.replaysList.replays.showPlacedReplay(created[0]);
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
        Replay selected = this.controller.getReplay();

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
    }


    private void renderAnchorMarker(WorldRenderContext context)
    {
        net.minecraft.client.render.Camera camera = context.camera();
        MatrixStack stack = context.matrixStack();
        double rx = this.targetPos.x - camera.getPos().x;
        double ry = this.targetPos.y - camera.getPos().y;
        double rz = this.targetPos.z - camera.getPos().z;

        RenderSystem.enableBlend();
        Draw.renderBox(stack, rx - 0.3D, ry, rz - 0.3D, 0.6D, 0.02D, 0.6D, 0.45F, 0.85F, 1F, 0.7F, 0.015F);
    }


    public enum SourceMode
    {
        FORM,
        CLONE_REPLAY
    }
}
