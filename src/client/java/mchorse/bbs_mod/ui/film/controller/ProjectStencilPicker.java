package mchorse.bbs_mod.ui.film.controller;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.ProjectEntityRenderer;
import mchorse.bbs_mod.film.ProjectControllerContext;
import mchorse.bbs_mod.film.ProjectTarget;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.pov.hand.PovHandPicking;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.profiler.BBSProfiler;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * Hit-testing the film preview: the scene is drawn again into an off-screen buffer where every
 * pickable thing writes its id instead of its colour, and the pixel under the cursor says what
 * is hovered — a bone, a gizmo handle, or (with Alt) another replay.
 *
 * <p>The id space is shared with the gizmo, which owns the low ids ({@link Gizmo#STENCIL_MAX});
 * replays begin right after, so a pixel is never ambiguous about which of the two it is.
 */
public class ProjectStencilPicker
{
    /** Where replay ids begin, past the ids the gizmo's own handles claim. */
    private static final int REPLAY_STENCIL_OFFSET = Gizmo.STENCIL_MAX + 1;

    private final UIProjectController controller;

    private final StencilFormFramebuffer stencil = new StencilFormFramebuffer();
    private final StencilMap stencilMap = new StencilMap();

    /** The replay under the cursor while Alt is held, or -1. */
    private int hoveredReplayIndex = -1;

    /* The pick is a pure function of these inputs; while none of them change, the previous
     * pass's buffer and pick result stand, and the whole scene re-render is skipped. The
     * heartbeat below bounds staleness from anything this key does not see (an undo from the
     * keyboard, physics settling) to a fraction of a second. */
    private final Matrix4f lastPickView = new Matrix4f();
    private final Matrix4f lastPickProjection = new Matrix4f();
    private int lastPickMouseX = Integer.MIN_VALUE;
    private int lastPickMouseY;
    private boolean lastPickAlt;
    private boolean lastPickMultiSelect;
    private int lastPickCursor;
    private int lastPickReplayIndex;
    private ProjectTarget lastPickTarget;
    private int lastPickReplayCount;
    private int lastPickSelectionHash;
    private int framesSincePick;

    /** Repick at least this often (in frames) even when no tracked input changed. */
    private static final int PICK_HEARTBEAT = 15;

    /** One-shot target selection, scoped to the visible control that armed it. */
    private UIElement pickOwner;
    private String excludedReplay;
    private BiConsumer<String, Pair<Form, String>> pickCallback;

    public ProjectStencilPicker(UIProjectController controller)
    {
        this.controller = controller;
    }

    public StencilFormFramebuffer getStencil()
    {
        return this.stencil;
    }

    public void toggleTargetPick(UIElement owner, String excludedReplay, BiConsumer<String, Pair<Form, String>> callback)
    {
        boolean cancel = this.pickOwner == owner;

        this.cancelTargetPick();

        if (!cancel)
        {
            this.pickOwner = owner;
            this.excludedReplay = excludedReplay;
            this.pickCallback = callback;
        }
    }

    public void cancelTargetPick()
    {
        this.pickOwner = null;
        this.pickCallback = null;
        this.excludedReplay = null;
        this.hoveredReplayIndex = -1;
        this.stencil.clearPicking();
        this.lastPickMouseX = Integer.MIN_VALUE;
    }

    public boolean isPickingTarget()
    {
        if (this.pickOwner != null && !this.pickOwner.canBeSeen())
        {
            this.cancelTargetPick();
        }

        return this.pickCallback != null;
    }

    public boolean isPickingTarget(UIElement owner)
    {
        return this.isPickingTarget() && this.pickOwner == owner;
    }

    public boolean pickTarget(UIContext context)
    {
        if (!this.isPickingTarget() || !this.controller.panel.preview.getViewport().isInside(context))
        {
            return false;
        }

        if (context.mouseButton == 1)
        {
            this.cancelTargetPick();
        }
        else if (context.mouseButton == 0)
        {
            Pair<Form, String> pair = this.stencil.getPicked();

            if (pair != null && pair.a != null)
            {
                Form root = FormUtils.getRoot(pair.a);

                for (var entry : this.controller.getEntities().entrySet())
                {
                    if (entry.getValue().getForm() == root && !entry.getKey().equals(this.excludedReplay))
                    {
                        BiConsumer<String, Pair<Form, String>> callback = this.pickCallback;

                        this.cancelTargetPick();
                        callback.accept(entry.getKey(), pair);
                        break;
                    }
                }
            }
        }

        return true;
    }

    public int getHoveredReplayIndex()
    {
        return this.hoveredReplayIndex;
    }


    /**
     * Whether Shift-clicking in the viewport toggles replays in the multi-selection.
     * While editing a bone, Shift+Click stays reserved for the bone hierarchy menu and
     * Alt+Shift+Click is used instead.
     */
    public boolean isMultiSelectMode()
    {
        if (this.isPickingTarget()
            || !Window.isShiftPressed()
            || !this.controller.panel.isReplayEditorSelected()
            || this.controller.marquee.isActive())
        {
            return false;
        }

        if (this.controller.panel.replayEditor != null && this.controller.panel.replayEditor.replayTransform.isEditing())
        {
            return false;
        }

        return Window.isAltPressed() || !this.controller.getEditTarget().is(ProjectTarget.Kind.BONE);
    }


    /**
     * The picking pass of a rendered frame: draw the scene into the pick buffer, read what is
     * under the cursor, then paint the hover highlight and its label back over the viewport.
     */
    public void renderPreview(UIContext context, Area area)
    {
        if (this.controller.panel.isFlying() || this.controller.worldRenderContext() == null || this.controller.placement.isActive())
        {
            return;
        }

        boolean altPressed = Window.isAltPressed() && !this.isPickingTarget();
        boolean multiSelect = this.isMultiSelectMode();

        RenderSystem.depthFunc(GL11.GL_LESS);

        /* Cache the global stuff */
        MatrixStackUtils.cacheMatrices();

        RenderSystem.setProjectionMatrix(this.controller.panel.lastProjection, VertexSorter.BY_Z);
        InverseView.set(new Matrix3f(this.controller.panel.lastView).invert());

        /* Render the stencil */
        MatrixStack worldStack = this.controller.worldRenderContext().matrixStack();

        worldStack.push();
        worldStack.loadIdentity();
        MatrixStackUtils.multiply(worldStack, this.controller.panel.lastView);
        this.renderStencil(this.controller.worldRenderContext(), this.controller.getContext(), altPressed, multiSelect);
        worldStack.pop();

        /* Return back to orthographic projection */
        MatrixStackUtils.restoreMatrices();

        RenderSystem.depthFunc(GL11.GL_ALWAYS);

        this.hoveredReplayIndex = -1;

        if (this.controller.canShowGizmo())
        {
            this.controller.gizmo().update(context);
            this.controller.gizmo().renderSphereHighlight(context);
            this.controller.gizmo().renderReadout(context);
        }

        if (!this.stencil.hasPicked())
        {
            return;
        }

        int index = this.stencil.getIndex();
        Pair<Form, String> pair = this.stencil.getPicked();

        this.stencil.renderPreview(context, area);

        if (multiSelect)
        {
            List<Character> replays = this.controller.panel.getData().replays.getList();
            int stencilIndex = index - REPLAY_STENCIL_OFFSET;

            if (stencilIndex >= 0 && stencilIndex < replays.size())
            {
                this.hoveredReplayIndex = stencilIndex;

                Character hovered = replays.get(stencilIndex);
                String prefix = this.controller.isReplaySelected(hovered) ? "- " : "+ ";

                context.batcher.textCard(prefix + hovered.getName(), context.mouseX + 12, context.mouseY + 8);
            }
        }
        else if (altPressed)
        {
            int selectedReplayIndex = this.controller.getCurrentReplayIndex();
            int stencilIndex = index - REPLAY_STENCIL_OFFSET;

            if (stencilIndex >= 0 && stencilIndex < this.controller.panel.getData().replays.getList().size() && stencilIndex != selectedReplayIndex)
            {
                this.hoveredReplayIndex = stencilIndex;

                String label = this.controller.panel.getData().replays.getList().get(stencilIndex).getName();

                context.batcher.textCard(label, context.mouseX + 12, context.mouseY + 8);
            }
            else if (pair != null && pair.a != null)
            {
                String label = pair.a.getFormIdOrName();

                if (!pair.b.isEmpty())
                {
                    label += " - " + pair.b;
                }

                context.batcher.textCard(label, context.mouseX + 12, context.mouseY + 8);
            }
        }
        else if (pair != null && pair.a != null)
        {
            String label = pair.a.getFormIdOrName();

            if (!pair.b.isEmpty())
            {
                label += " - " + pair.b;
            }

            context.batcher.textCard(label, context.mouseX + 12, context.mouseY + 8);
        }
    }


    public void clearCache()
    {
        this.stencil.clearPicking();
        this.lastPickMouseX = Integer.MIN_VALUE;
    }


    private void renderStencil(WorldRenderContext renderContext, UIContext context, boolean altPressed, boolean multiSelect)
    {
        Area viewport = this.controller.panel.preview.getViewport();

        if (!viewport.isInside(context) || this.controller.getControlled() != null)
        {
            this.stencil.clearPicking();
            this.lastPickMouseX = Integer.MIN_VALUE;

            return;
        }

        if (!this.controller.isRenderingFocusedPane())
        {
            return;
        }

        IEntity entity = this.controller.getCurrentEntity();
        Character currentReplay = this.controller.panel.replayEditor.getReplay();
        boolean povHandPick = PovHandPicking.isPovGizmoActive(this.controller.panel);
        boolean hideCurrent = this.isReplayHidden(currentReplay, entity);
        boolean multiGizmo = this.controller.isMultiReplayRootEdit();

        if ((entity == null || (hideCurrent && !povHandPick)) && !altPressed && !multiSelect && !multiGizmo && !this.isPickingTarget())
        {
            this.stencil.clearPicking();
            this.lastPickMouseX = Integer.MIN_VALUE;

            return;
        }

        if (!this.needsRepick(context, altPressed, multiSelect))
        {
            return;
        }

        BBSProfiler.count(BBSProfiler.Section.STENCIL_PASS);
        BBSProfiler.begin(BBSProfiler.Timer.STENCIL_PASS);

        this.ensureFramebuffer();

        /* Match the visual gizmo's on-screen size compensation (see
         * Gizmo#setViewportHeight) so the pick handles line up with what is drawn. */
        Gizmo.INSTANCE.setViewportHeight(viewport.h);

        boolean isPlaying = this.controller.isPlaying();
        Texture mainTexture = this.stencil.getFramebuffer().getMainTexture();

        this.stencilMap.setup();
        this.stencil.apply();

        if (this.isPickingTarget())
        {
            this.stencilMap.setIncrement(true);

            for (Character replay : this.controller.panel.getData().replays.getList())
            {
                IEntity replayEntity = this.controller.getEntities().get(replay.getId());

                if (replayEntity == null || replay.getId().equals(this.excludedReplay))
                {
                    continue;
                }

                ProjectEntityRenderer.renderEntity(ProjectControllerContext.instance
                    .setup(this.controller.getEntities(), replayEntity, replay, renderContext)
                    .transition(isPlaying ? renderContext.tickCounter().getTickDelta(false) : 0)
                    .stencil(this.stencilMap)
                    .relative(replay.relative.get()));
            }
        }
        else if (multiSelect || altPressed)
        {
            this.renderAllReplaysStencil(renderContext, isPlaying, multiSelect, multiGizmo);
        }
        else if (povHandPick)
        {
            this.stencilMap.setIncrement(true);
            PovHandPicking.renderStencil(this.controller, renderContext, this.stencilMap);
        }
        else
        {
            Character replay = this.controller.panel.replayEditor.getReplay();

            this.stencilMap.setIncrement(true);

            if (entity != null && !hideCurrent)
            {
                ProjectEntityRenderer.renderEntity(ProjectControllerContext.instance
                    .setup(this.controller.getEntities(), entity, replay, renderContext)
                    .transition(isPlaying ? renderContext.tickCounter().getTickDelta(false) : 0)
                    .stencil(this.stencilMap)
                    .relative(replay.relative.get())
                    .gizmoTarget(multiGizmo ? ProjectTarget.NONE : this.controller.getEditTarget())
                    .gizmoView(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(renderContext.matrixStack().peek().getPositionMatrix())));
            }

            if (multiGizmo && this.controller.canShowGizmo())
            {
                this.controller.renderMultiReplayGizmo(renderContext, this.stencilMap);
            }
        }

        int x = (int) ((context.mouseX - viewport.x) / (float) viewport.w * mainTexture.width);
        int y = (int) ((1F - (context.mouseY - viewport.y) / (float) viewport.h) * mainTexture.height);
        int radius = Math.round(BBSSettings.gizmoHoverTolerance.get() * mainTexture.width / (float) viewport.w);

        this.stencil.pick(x, y, radius, Gizmo.STENCIL_MAX);
        this.stencil.unbind(this.stencilMap);

        MinecraftClient.getInstance().getFramebuffer().beginWrite(true);

        BBSProfiler.end(BBSProfiler.Timer.STENCIL_PASS);
    }


    private void renderAllReplaysStencil(WorldRenderContext renderContext, boolean isPlaying, boolean multiSelect, boolean multiGizmo)
    {
        List<Character> replays = this.controller.panel.getData().replays.getList();
        int selectedReplayIndex = this.controller.getCurrentReplayIndex();
        ProjectTarget target = multiGizmo ? ProjectTarget.NONE : this.controller.getEditTarget();

        /* Walked by list position, not by the entity map: the stencil object index IS the
         * replay's position in the film, which is what the pick reads back. */
        for (int i = 0; i < replays.size(); i++)
        {
            Character replay = replays.get(i);
            IEntity replayEntity = this.controller.getEntities().get(replay.getId());

            if (replayEntity == null || this.isReplayHidden(replay, replayEntity))
            {
                continue;
            }

            ProjectControllerContext filmContext = ProjectControllerContext.instance
                .setup(this.controller.getEntities(), replayEntity, replay, renderContext)
                .transition(isPlaying ? renderContext.tickCounter().getTickDelta(false) : 0)
                .stencil(this.stencilMap)
                .relative(replay.relative.get());

            if (i == selectedReplayIndex && !multiSelect)
            {
                this.stencilMap.objectIndex = replays.size() + REPLAY_STENCIL_OFFSET;
                this.stencilMap.setIncrement(true);

                filmContext
                    .gizmoTarget(target)
                    .gizmoView(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(renderContext.matrixStack().peek().getPositionMatrix()));
            }
            else
            {
                this.stencilMap.objectIndex = i + REPLAY_STENCIL_OFFSET;
                this.stencilMap.setIncrement(false);

                if (i == selectedReplayIndex && !multiGizmo && this.controller.canShowGizmo())
                {
                    filmContext
                        .gizmoTarget(target)
                        .gizmoView(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(renderContext.matrixStack().peek().getPositionMatrix()));
                }
            }

            ProjectEntityRenderer.renderEntity(filmContext);
        }

        if (multiGizmo && this.controller.canShowGizmo())
        {
            this.controller.renderMultiReplayGizmo(renderContext, this.stencilMap);
        }
    }


    /**
     * True when any input the pick depends on changed since the buffer was last drawn — or when
     * the heartbeat expires. Doubt resolves toward repicking: a spare pass costs what every
     * frame used to cost, a missed one costs a stale highlight.
     */
    private boolean needsRepick(UIContext context, boolean altPressed, boolean multiSelect)
    {
        this.framesSincePick += 1;

        int cursor = this.controller.panel.getCursor();
        int replayIndex = this.controller.getCurrentReplayIndex();
        ProjectTarget target = this.controller.getEditTarget();
        int replayCount = this.controller.panel.getData().replays.getList().size();
        int selectionHash = this.computeSelectionHash(this.controller.getSelectedReplays());

        boolean unchanged = !this.controller.isPlaying()
            && this.framesSincePick < PICK_HEARTBEAT
            && context.mouseX == this.lastPickMouseX
            && context.mouseY == this.lastPickMouseY
            && altPressed == this.lastPickAlt
            && multiSelect == this.lastPickMultiSelect
            && cursor == this.lastPickCursor
            && replayIndex == this.lastPickReplayIndex
            && target.equals(this.lastPickTarget)
            && replayCount == this.lastPickReplayCount
            && selectionHash == this.lastPickSelectionHash
            && this.controller.panel.lastView.equals(this.lastPickView)
            && this.controller.panel.lastProjection.equals(this.lastPickProjection);

        if (unchanged)
        {
            return false;
        }

        this.framesSincePick = 0;
        this.lastPickMouseX = context.mouseX;
        this.lastPickMouseY = context.mouseY;
        this.lastPickAlt = altPressed;
        this.lastPickMultiSelect = multiSelect;
        this.lastPickCursor = cursor;
        this.lastPickReplayIndex = replayIndex;
        this.lastPickTarget = target;
        this.lastPickReplayCount = replayCount;
        this.lastPickSelectionHash = selectionHash;
        this.lastPickView.set(this.controller.panel.lastView);
        this.lastPickProjection.set(this.controller.panel.lastProjection);

        return true;
    }


    private int computeSelectionHash(List<Character> selected)
    {
        int hash = selected.size();

        for (Character replay : selected)
        {
            hash = 31 * hash + System.identityHashCode(replay);
        }

        return hash;
    }

    private boolean isReplayHidden(Character replay, IEntity entity)
    {
        return this.controller.editorController != null
            && this.controller.editorController.isReplayHiddenInFocusedPane(replay, entity);
    }


    private void ensureFramebuffer()
    {
        this.stencil.setup(Link.bbs("stencil_film"));

        Texture mainTexture = this.stencil.getFramebuffer().getMainTexture();
        int w = BBSRendering.getVideoWidth();
        int h = BBSRendering.getVideoHeight();

        if (mainTexture.width != w || mainTexture.height != h)
        {
            this.stencil.resizeGUI(w, h);
        }
    }
}
