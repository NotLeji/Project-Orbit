package mchorse.bbs_mod.ui.pov;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.pov.actions.GuiPovActionClip;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotChannels;
import mchorse.bbs_mod.pov.actions.gui.GuiSlotSchema;
import mchorse.bbs_mod.pov.camera.PovPlaybackContext;
import mchorse.bbs_mod.pov.clip.PovCameraClips;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.data.RecordedHudData;
import mchorse.bbs_mod.pov.gui.GuiActionRenderer;
import mchorse.bbs_mod.pov.gui.GuiStandardLayoutRenderer;
import mchorse.bbs_mod.pov.hud.HotbarLayoutTransform;
import mchorse.bbs_mod.pov.hud.PovHudRenderer;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;

/**
 * 2D move and resize gizmo drawn over the POV preview for active Fake GUIs
 * ({@link GuiPovActionClip}) and HUD/Hotbar elements ({@link RecordedHudData}).
 */
public class PovOverlayGizmo
{
    private static final int HANDLE_SIZE = 5;
    private static final float MIN_SIZE = 6F;
    private static final float TICK_SNAP_EPSILON = 0.01F;

    private static final int KIND_GUI = 0;
    private static final int KIND_HOTBAR = 1;
    private static final int KIND_SUB_LAYOUT = 2;
    private static final int KIND_CURSOR = 3;

    private static final float HOTBAR_W = 182F;
    private static final float HOTBAR_H = 22F;
    private static final float HEARTS_W = 81F;
    private static final float HEARTS_H = 9F;
    private static final float EXP_W = 182F;
    private static final float EXP_H = 5F;
    private static final float CURSOR_SIZE = 16F;

    private static boolean directCursorDrag;

    private final UIFilmPanel panel;


    public static boolean isDirectCursorDragEnabled()
    {
        return directCursorDrag;
    }


    public static void setDirectCursorDragEnabled(boolean enabled)
    {
        directCursorDrag = enabled;
    }

    private boolean dragging;
    private boolean moveMode;
    private boolean dragLeft;
    private boolean dragRight;
    private boolean dragTop;
    private boolean dragBottom;

    private KeyframeChannel<Transform> editedChannel;
    private float dragTick;
    private float startGuiX;
    private float startGuiY;
    private Rect startRect;
    private Transform startTransform;
    private Target dragTarget;


    /**
     * Computes scaled-screen bounding box for a {@link GuiPovActionClip} GUI panel.
     */
    public static Rect computeGuiRect(GuiSlotSchema schema, Transform layout, int scaledW, int scaledH, boolean recipeBookOpen)
    {
        int[] origin = GuiStandardLayoutRenderer.computeGuiOrigin(schema, 0, 0, scaledW, scaledH, recipeBookOpen);
        float guiX = origin[0];
        float guiY = origin[1];
        float bgW = origin[2];
        float bgH = origin[3];
        Transform safe = layout == null ? Transform.DEFAULT : layout;
        float sx = HotbarLayoutTransform.safeScale(safe.scale.x);
        float sy = HotbarLayoutTransform.safeScale(safe.scale.y);
        float cx = guiX + bgW * 0.5F + safe.translate.x * HotbarLayoutTransform.PIXELS_PER_UNIT;
        float cy = guiY + bgH * 0.5F - safe.translate.y * HotbarLayoutTransform.PIXELS_PER_UNIT;
        float halfW = bgW * 0.5F * sx;
        float halfH = bgH * 0.5F * sy;

        return new Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
    }


    /**
     * Maps a scaled-screen bounding box back onto {@code gui_layout} transform values.
     */
    public static Transform applyGuiRect(GuiSlotSchema schema, Transform base, float x1, float y1, float x2, float y2, int scaledW, int scaledH, boolean recipeBookOpen)
    {
        int[] origin = GuiStandardLayoutRenderer.computeGuiOrigin(schema, 0, 0, scaledW, scaledH, recipeBookOpen);
        float bgW = origin[2];
        float bgH = origin[3];
        float baseCx = origin[0] + bgW * 0.5F;
        float baseCy = origin[1] + bgH * 0.5F;
        Transform edited = (base == null ? Transform.DEFAULT : base).copy();

        edited.scale.x = Math.max(HotbarLayoutTransform.MIN_SCALE, (x2 - x1) / bgW);
        edited.scale.y = Math.max(HotbarLayoutTransform.MIN_SCALE, (y2 - y1) / bgH);
        edited.translate.x = ((x1 + x2) * 0.5F - baseCx) / HotbarLayoutTransform.PIXELS_PER_UNIT;
        edited.translate.y = (baseCy - (y1 + y2) * 0.5F) / HotbarLayoutTransform.PIXELS_PER_UNIT;

        return edited;
    }


    /**
     * Computes scaled-screen bounding box for the master hotbar layout.
     */
    public static Rect computeHotbarRect(Transform master, float scaledW, float scaledH)
    {
        Transform safe = master == null ? Transform.DEFAULT : master;
        float sx = HotbarLayoutTransform.safeScale(safe.scale.x);
        float sy = HotbarLayoutTransform.safeScale(safe.scale.y);
        float cx = scaledW * 0.5F + safe.translate.x * HotbarLayoutTransform.PIXELS_PER_UNIT;
        float y2 = scaledH - safe.translate.y * HotbarLayoutTransform.PIXELS_PER_UNIT;

        return new Rect(cx - 91F * sx, y2 - HOTBAR_H * sy, cx + 91F * sx, y2);
    }


    /**
     * Maps a scaled-screen bounding box back onto {@code hotbar_layout} transform values.
     */
    public static Transform applyHotbarRect(Transform base, float x1, float y1, float x2, float y2, float scaledW, float scaledH)
    {
        Transform edited = (base == null ? Transform.DEFAULT : base).copy();

        edited.scale.x = Math.max(HotbarLayoutTransform.MIN_SCALE, (x2 - x1) / HOTBAR_W);
        edited.scale.y = Math.max(HotbarLayoutTransform.MIN_SCALE, (y2 - y1) / HOTBAR_H);
        edited.translate.x = ((x1 + x2) * 0.5F - scaledW * 0.5F) / HotbarLayoutTransform.PIXELS_PER_UNIT;
        edited.translate.y = (scaledH - y2) / HotbarLayoutTransform.PIXELS_PER_UNIT;

        return edited;
    }


    /**
     * Computes scaled-screen bounding box for a HUD sub-layout under {@code master}.
     */
    public static Rect computeSubLayoutRect(Transform master, Transform sub, float pivotX, float pivotY, float localW, float localH, float scaledW, float scaledH)
    {
        Transform safeMaster = master == null ? Transform.DEFAULT : master;
        Transform safeSub = sub == null ? Transform.DEFAULT : sub;
        float msx = HotbarLayoutTransform.safeScale(safeMaster.scale.x);
        float msy = HotbarLayoutTransform.safeScale(safeMaster.scale.y);
        float ssx = HotbarLayoutTransform.safeScale(safeSub.scale.x);
        float ssy = HotbarLayoutTransform.safeScale(safeSub.scale.y);
        float subCx = pivotX + safeSub.translate.x * HotbarLayoutTransform.PIXELS_PER_UNIT;
        float subCy = pivotY - safeSub.translate.y * HotbarLayoutTransform.PIXELS_PER_UNIT;
        float mx1 = subCx - localW * 0.5F * ssx;
        float mx2 = subCx + localW * 0.5F * ssx;
        float my1 = subCy - localH * 0.5F * ssy;
        float my2 = subCy + localH * 0.5F * ssy;
        float originScreenX = scaledW * 0.5F + safeMaster.translate.x * HotbarLayoutTransform.PIXELS_PER_UNIT;
        float originScreenY = scaledH - safeMaster.translate.y * HotbarLayoutTransform.PIXELS_PER_UNIT - 21.5F * msy;

        return new Rect(
            originScreenX + (mx1 - HotbarLayoutTransform.MASTER_PIVOT_X) * msx,
            originScreenY + (my1 - HotbarLayoutTransform.MASTER_PIVOT_Y) * msy,
            originScreenX + (mx2 - HotbarLayoutTransform.MASTER_PIVOT_X) * msx,
            originScreenY + (my2 - HotbarLayoutTransform.MASTER_PIVOT_Y) * msy
        );
    }


    /**
     * Maps a scaled-screen bounding box back onto a HUD sub-layout transform under {@code master}.
     */
    public static Transform applySubLayoutRect(Transform master, Transform baseSub, float pivotX, float pivotY, float localW, float localH, float x1, float y1, float x2, float y2, float scaledW, float scaledH)
    {
        Transform safeMaster = master == null ? Transform.DEFAULT : master;
        float msx = HotbarLayoutTransform.safeScale(safeMaster.scale.x);
        float msy = HotbarLayoutTransform.safeScale(safeMaster.scale.y);
        float originScreenX = scaledW * 0.5F + safeMaster.translate.x * HotbarLayoutTransform.PIXELS_PER_UNIT;
        float originScreenY = scaledH - safeMaster.translate.y * HotbarLayoutTransform.PIXELS_PER_UNIT - 21.5F * msy;
        float mx1 = HotbarLayoutTransform.MASTER_PIVOT_X + (x1 - originScreenX) / msx;
        float mx2 = HotbarLayoutTransform.MASTER_PIVOT_X + (x2 - originScreenX) / msx;
        float my1 = HotbarLayoutTransform.MASTER_PIVOT_Y + (y1 - originScreenY) / msy;
        float my2 = HotbarLayoutTransform.MASTER_PIVOT_Y + (y2 - originScreenY) / msy;
        Transform edited = (baseSub == null ? Transform.DEFAULT : baseSub).copy();

        edited.scale.x = Math.max(HotbarLayoutTransform.MIN_SCALE, (mx2 - mx1) / localW);
        edited.scale.y = Math.max(HotbarLayoutTransform.MIN_SCALE, (my2 - my1) / localH);
        edited.translate.x = ((mx1 + mx2) * 0.5F - pivotX) / HotbarLayoutTransform.PIXELS_PER_UNIT;
        edited.translate.y = (pivotY - (my1 + my2) * 0.5F) / HotbarLayoutTransform.PIXELS_PER_UNIT;

        return edited;
    }


    /**
     * Computes scaled-screen bounding box for the cursor sprite.
     */
    public static Rect computeCursorRect(Transform layout, float baseScale, float scaledW, float scaledH)
    {
        Transform safe = layout == null ? Transform.DEFAULT : layout;
        float safeBase = Math.max(HotbarLayoutTransform.MIN_SCALE, baseScale);
        float sx = HotbarLayoutTransform.safeScale(safe.scale.x) * safeBase;
        float sy = HotbarLayoutTransform.safeScale(safe.scale.y) * safeBase;
        float x1 = scaledW * 0.5F + safe.translate.x * HotbarLayoutTransform.PIXELS_PER_UNIT;
        float y1 = scaledH * 0.5F - safe.translate.y * HotbarLayoutTransform.PIXELS_PER_UNIT;

        return new Rect(x1, y1, x1 + CURSOR_SIZE * sx, y1 + CURSOR_SIZE * sy);
    }


    /**
     * Maps a scaled-screen bounding box back onto cursor layout transform values.
     */
    public static Transform applyCursorRect(Transform base, float x1, float y1, float x2, float y2, float baseScale, float scaledW, float scaledH)
    {
        float safeBase = Math.max(HotbarLayoutTransform.MIN_SCALE, baseScale);
        Transform edited = (base == null ? Transform.DEFAULT : base).copy();

        edited.scale.x = Math.max(HotbarLayoutTransform.MIN_SCALE, (x2 - x1) / (CURSOR_SIZE * safeBase));
        edited.scale.y = Math.max(HotbarLayoutTransform.MIN_SCALE, (y2 - y1) / (CURSOR_SIZE * safeBase));
        edited.translate.x = (x1 - scaledW * 0.5F) / HotbarLayoutTransform.PIXELS_PER_UNIT;
        edited.translate.y = (scaledH * 0.5F - y1) / HotbarLayoutTransform.PIXELS_PER_UNIT;

        return edited;
    }


    public PovOverlayGizmo(UIFilmPanel panel)
    {
        this.panel = panel;
    }


    public boolean mouseClicked(UIContext context, Area viewport)
    {
        if (context.mouseButton != 0 || viewport.w <= 0 || viewport.h <= 0 || !viewport.isInside(context))
        {
            return false;
        }

        Target target = this.resolveTarget();

        if (target == null)
        {
            return false;
        }

        Rect rect = this.computeRect(target);
        int x1 = (int) this.toScreenX(rect.x1, viewport, target.scaledW);
        int y1 = (int) this.toScreenY(rect.y1, viewport, target.scaledH);
        int x2 = (int) this.toScreenX(rect.x2, viewport, target.scaledW);
        int y2 = (int) this.toScreenY(rect.y2, viewport, target.scaledH);
        int mx = (x1 + x2) / 2;
        int my = (y1 + y2) / 2;
        int hit = HANDLE_SIZE + 2;

        boolean left = target.kind != KIND_CURSOR && this.isNearX(context, x1, y1, my, y2, hit);
        boolean right = target.kind != KIND_CURSOR && !left && this.isNearX(context, x2, y1, my, y2, hit);
        boolean top = target.kind != KIND_CURSOR && this.isNearY(context, y1, x1, mx, x2, hit);
        boolean bottom = target.kind != KIND_CURSOR && !top && this.isNearY(context, y2, x1, mx, x2, hit);
        boolean inside = context.mouseX >= x1 && context.mouseX <= x2 && context.mouseY >= y1 && context.mouseY <= y2;

        boolean snapMove = target.kind == KIND_CURSOR && !left && !right && !top && !bottom && !inside && viewport.isInside(context);

        if (!left && !right && !top && !bottom && !inside && !snapMove)
        {
            return false;
        }

        this.dragging = true;
        this.dragLeft = left;
        this.dragRight = right;
        this.dragTop = top;
        this.dragBottom = bottom;
        this.moveMode = !left && !right && !top && !bottom;
        this.editedChannel = target.channel;
        this.dragTick = this.resolveWriteTick(target.channel, target.sampleTick);
        this.startGuiX = this.toGuiX(context, viewport, target.scaledW);
        this.startGuiY = this.toGuiY(context, viewport, target.scaledH);
        this.startRect = rect;
        this.startTransform = this.sampleChannel(target.channel, target.sampleTick);
        this.dragTarget = target;

        if (snapMove)
        {
            float halfW = rect.width() * 0.5F;
            float halfH = rect.height() * 0.5F;

            this.startRect = new Rect(this.startGuiX - halfW, this.startGuiY - halfH, this.startGuiX + halfW, this.startGuiY + halfH);
            this.updateDrag(context, viewport, target);
        }

        return true;
    }


    public boolean mouseReleased(UIContext context)
    {
        if (!this.dragging)
        {
            return false;
        }

        this.reset();

        return true;
    }


    public void reset()
    {
        if (!this.dragging)
        {
            return;
        }

        this.dragging = false;
        this.moveMode = false;
        this.editedChannel = null;
        this.startRect = null;
        this.startTransform = null;

        if (this.dragTarget != null && this.dragTarget.isActionClip && this.panel.povEditor != null && this.panel.povEditor.isVisible())
        {
            this.panel.povEditor.actionsSection.clipsPanel.markLastUndoNoMerging();
            this.panel.povEditor.actionsSection.clipsPanel.fillData();
        }
        else if (this.panel.getUndoHandler() != null)
        {
            this.panel.getUndoHandler().getUndoManager().markLastUndoNoMerging();
        }

        this.dragTarget = null;
    }


    public void render(UIContext context, Area viewport)
    {
        if (viewport.w <= 0 || viewport.h <= 0)
        {
            return;
        }

        Target target = this.resolveTarget();

        if (target == null)
        {
            this.dragging = false;

            return;
        }

        if (this.dragging)
        {
            if (target.channel != this.editedChannel)
            {
                this.dragging = false;

                return;
            }

            if (Window.isMouseButtonPressed(0))
            {
                this.updateDrag(context, viewport, target);
                target = this.resolveTarget();

                if (target == null)
                {
                    return;
                }
            }
            else
            {
                this.reset();
            }
        }

        Rect rect = this.computeRect(target);
        int x1 = (int) this.toScreenX(rect.x1, viewport, target.scaledW);
        int y1 = (int) this.toScreenY(rect.y1, viewport, target.scaledH);
        int x2 = (int) this.toScreenX(rect.x2, viewport, target.scaledW);
        int y2 = (int) this.toScreenY(rect.y2, viewport, target.scaledH);
        int mx = (x1 + x2) / 2;
        int my = (y1 + y2) / 2;

        context.batcher.clip(viewport.x, viewport.y, viewport.w, viewport.h, context.menu.width, context.menu.height);

        if (target.kind == KIND_CURSOR)
        {
            int color = BBSSettings.editorCircleGizmoColor == null ? Colors.WHITE : BBSSettings.editorCircleGizmoColor.get();
            Transform current = this.sampleChannel(target.channel, target.sampleTick);

            context.batcher.outline(mx - 5, my - 5, mx + 6, my + 6, color);
            context.batcher.box(mx - 9, my, mx - 5, my + 1, color);
            context.batcher.box(mx + 6, my, mx + 10, my + 1, color);
            context.batcher.box(mx, my - 9, mx + 1, my - 5, color);
            context.batcher.box(mx, my + 6, mx + 1, my + 10, color);
            context.batcher.box(mx - 1, my - 1, mx + 2, my + 2, color);
            context.batcher.unclip(context);

            String label = String.format("Cursor (%.2f, %.2f)", current.translate.x, current.translate.y);

            context.batcher.text(label, mx + 9, my - 8, color);

            return;
        }

        context.batcher.outline(x1, y1, x2, y2, this.dragging ? Colors.WHITE : Colors.A75 | (Colors.WHITE & Colors.RGB));

        this.renderHandle(context, x1, y1);
        this.renderHandle(context, x2, y1);
        this.renderHandle(context, x1, y2);
        this.renderHandle(context, x2, y2);
        this.renderHandle(context, mx, y1);
        this.renderHandle(context, mx, y2);
        this.renderHandle(context, x1, my);
        this.renderHandle(context, x2, my);

        context.batcher.unclip(context);
    }


    private void updateDrag(UIContext context, Area viewport, Target target)
    {
        float guiX = this.toGuiX(context, viewport, target.scaledW);
        float guiY = this.toGuiY(context, viewport, target.scaledH);
        float dx = guiX - this.startGuiX;
        float dy = guiY - this.startGuiY;
        float x1 = this.startRect.x1;
        float y1 = this.startRect.y1;
        float x2 = this.startRect.x2;
        float y2 = this.startRect.y2;

        if (this.moveMode)
        {
            x1 += dx;
            x2 += dx;
            y1 += dy;
            y2 += dy;
        }
        else
        {
            if (this.dragLeft)
            {
                x1 = Math.min(this.startRect.x2 - MIN_SIZE, this.startRect.x1 + dx);
            }

            if (this.dragRight)
            {
                x2 = Math.max(this.startRect.x1 + MIN_SIZE, this.startRect.x2 + dx);
            }

            if (this.dragTop)
            {
                y1 = Math.min(this.startRect.y2 - MIN_SIZE, this.startRect.y1 + dy);
            }

            if (this.dragBottom)
            {
                y2 = Math.max(this.startRect.y1 + MIN_SIZE, this.startRect.y2 + dy);
            }

            boolean bothAxes = (this.dragLeft || this.dragRight) && (this.dragTop || this.dragBottom);

            if (bothAxes && Window.isShiftPressed() && this.startRect.height() > 0F)
            {
                float ratio = this.startRect.width() / this.startRect.height();
                float w = x2 - x1;
                float h = Math.max(MIN_SIZE, w / ratio);

                if (this.dragTop)
                {
                    y1 = y2 - h;
                }
                else
                {
                    y2 = y1 + h;
                }
            }
        }

        Transform edited = this.computeTransform(target, x1, y1, x2, y2);

        if (target.isActionClip && this.panel.povEditor != null && this.panel.povEditor.isVisible())
        {
            this.panel.povEditor.actionsSection.clipsPanel.editMultiple(this.editedChannel, (ch) -> this.writeLinear(ch, this.dragTick, edited));
        }
        else
        {
            BaseValue.edit(this.editedChannel, (ch) -> this.writeLinear(ch, this.dragTick, edited));
        }
    }


    private Target resolveTarget()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || mc.getWindow() == null)
        {
            return null;
        }

        float scaledW = Math.max(1F, (float) (mc.getWindow().getFramebufferWidth() / mc.getWindow().getScaleFactor()));
        float scaledH = Math.max(1F, (float) (mc.getWindow().getFramebufferHeight() / mc.getWindow().getScaleFactor()));
        int intW = Math.max(1, mc.getWindow().getScaledWidth());
        int intH = Math.max(1, mc.getWindow().getScaledHeight());
        float cursor = PovPlaybackContext.getRunnerCursor(this.panel.getRunner(), 0F);

        if (this.panel.povEditor != null && this.panel.povEditor.isVisible())
        {
            UIPovEditor.Section section = this.panel.povEditor.getActiveSection();

            if (section == UIPovEditor.Section.ACTIONS)
            {
                return this.resolveGuiActionTarget(cursor, scaledW, scaledH, intW, intH);
            }

            if (section == UIPovEditor.Section.HOTBAR)
            {
                return this.resolveHudTarget(cursor, scaledW, scaledH);
            }

            if (section == UIPovEditor.Section.CLIP)
            {
                return this.resolveClipCursorTarget(cursor, scaledW, scaledH);
            }

            return null;
        }

        if (this.panel.cameraEditor != null && this.panel.cameraEditor.isVisible() && this.panel.cameraEditor.getClip() instanceof PovClip povClip)
        {
            return this.resolveCameraPovGuiTarget(povClip, cursor, scaledW, scaledH, intW, intH);
        }

        return null;
    }


    private Target resolveCameraPovGuiTarget(PovClip povClip, float cursor, float scaledW, float scaledH, int intW, int intH)
    {
        Film film = this.panel.getData();

        if (film == null || !povClip.isInside((int) Math.floor(cursor)))
        {
            return null;
        }

        float rel = cursor - povClip.tick.get();

        if (!povClip.isActionsActive(rel) || !povClip.isGuiActive(rel))
        {
            return null;
        }

        Replay replay = PovCameraClips.resolveReplay(film, povClip);

        if (replay == null)
        {
            return null;
        }

        float exactTick = replay.getTick(cursor);
        GuiPovActionClip activeGui = GuiActionRenderer.findActiveGui(replay, exactTick);

        if (activeGui == null)
        {
            return null;
        }

        float relTick = exactTick - activeGui.tick.get();
        boolean recipeOpen = activeGui.resolveScreenBool(GuiSlotChannels.RECIPE_BOOK_OPEN, relTick, false);

        return new Target(KIND_GUI, activeGui.guiLayout, null, relTick, scaledW, scaledH, intW, intH, activeGui.getSchema(), recipeOpen, true);
    }


    private Target resolveGuiActionTarget(float cursor, float scaledW, float scaledH, int intW, int intH)
    {
        Clip selected = this.panel.povEditor.actionsSection.clipsPanel.getClip();

        if (!(selected instanceof GuiPovActionClip guiClip) || !guiClip.enabled.get())
        {
            return null;
        }

        if (cursor < guiClip.tick.get() || cursor >= guiClip.tick.get() + guiClip.duration.get())
        {
            return null;
        }

        Replay replay = this.panel.getReplay();
        float exactTick = replay != null ? replay.getTick(cursor) : cursor;
        float relTick = exactTick - guiClip.tick.get();
        boolean recipeOpen = guiClip.resolveScreenBool(GuiSlotChannels.RECIPE_BOOK_OPEN, relTick, false);
        Target target = new Target(KIND_GUI, guiClip.guiLayout, null, relTick, scaledW, scaledH, intW, intH, guiClip.getSchema(), recipeOpen, true);

        return target;
    }


    private Target resolveHudTarget(float cursor, float scaledW, float scaledH)
    {
        Replay replay = this.panel.getReplay();

        if (replay == null)
        {
            return null;
        }

        RecordedHudData hud = replay.keyframes.hud;
        float exactTick = replay.getTick(cursor);
        UIKeyframeSheet sheet = this.panel.povEditor.hudSection.keyframeEditor.view.getDopeSheet().getLastSheet();
        String id = sheet != null ? sheet.id : "";

        if ("hotbar_slots_layout".equals(id))
        {
            return new Target(KIND_SUB_LAYOUT, hud.slotsLayout, hud.layout, exactTick, scaledW, scaledH,
                HotbarLayoutTransform.SLOTS_PIVOT_X, HotbarLayoutTransform.SLOTS_PIVOT_Y, HOTBAR_W, HOTBAR_H, false);
        }

        if ("hotbar_hearts_layout".equals(id))
        {
            return new Target(KIND_SUB_LAYOUT, hud.heartsLayout, hud.layout, exactTick, scaledW, scaledH,
                HotbarLayoutTransform.HEARTS_PIVOT_X, HotbarLayoutTransform.HEARTS_PIVOT_Y, HEARTS_W, HEARTS_H, false);
        }

        if ("hotbar_food_layout".equals(id))
        {
            return new Target(KIND_SUB_LAYOUT, hud.foodLayout, hud.layout, exactTick, scaledW, scaledH,
                HotbarLayoutTransform.FOOD_PIVOT_X, HotbarLayoutTransform.FOOD_PIVOT_Y, HEARTS_W, HEARTS_H, false);
        }

        if ("hotbar_exp_layout".equals(id))
        {
            return new Target(KIND_SUB_LAYOUT, hud.expLayout, hud.layout, exactTick, scaledW, scaledH,
                HotbarLayoutTransform.EXP_PIVOT_X, HotbarLayoutTransform.EXP_PIVOT_Y, EXP_W, EXP_H, false);
        }

        if ("hotbar_cursor_layout".equals(id))
        {
            if (!isDirectCursorDragEnabled())
            {
                return null;
            }

            return new Target(KIND_CURSOR, hud.cursorLayout, null, exactTick, scaledW, scaledH, 0F, 0F, CURSOR_SIZE, CURSOR_SIZE, false);
        }

        if (!PovHudRenderer.resolveHudVisible(hud, exactTick))
        {
            return null;
        }

        return new Target(KIND_HOTBAR, hud.layout, null, exactTick, scaledW, scaledH, 0F, 0F, HOTBAR_W, HOTBAR_H, false);
    }


    private Target resolveClipCursorTarget(float cursor, float scaledW, float scaledH)
    {
        if (!isDirectCursorDragEnabled() || this.panel.povEditor.clipSection.keyframeEditor == null)
        {
            return null;
        }

        UIKeyframeSheet sheet = this.panel.povEditor.clipSection.keyframeEditor.view.getDopeSheet().getLastSheet();
        String id = sheet != null ? sheet.id : "";

        if (!"cursor_keyframes".equals(id) && !"cursor_scale_keyframes".equals(id)
            && !"cursor_x_keyframes".equals(id) && !"cursor_y_keyframes".equals(id))
        {
            return null;
        }

        Replay replay = this.panel.getReplay();

        if (replay == null)
        {
            return null;
        }

        return new Target(KIND_CURSOR, replay.keyframes.hud.cursorLayout, null, replay.getTick(cursor), scaledW, scaledH, 0F, 0F, CURSOR_SIZE, CURSOR_SIZE, false);
    }


    private Rect computeRect(Target target)
    {
        Transform layout = this.sampleChannel(target.channel, target.sampleTick);

        if (target.kind == KIND_GUI)
        {
            return computeGuiRect(target.schema, layout, target.intW, target.intH, target.recipeBookOpen);
        }

        if (target.kind == KIND_HOTBAR)
        {
            return computeHotbarRect(layout, target.scaledW, target.scaledH);
        }

        if (target.kind == KIND_CURSOR)
        {
            float baseScale = BBSSettings.povCursorScale != null ? BBSSettings.povCursorScale.get() : 1F;

            return computeCursorRect(layout, baseScale, target.scaledW, target.scaledH);
        }

        Transform master = this.sampleChannel(target.masterChannel, target.sampleTick);

        return computeSubLayoutRect(master, layout, target.pivotX, target.pivotY, target.localW, target.localH, target.scaledW, target.scaledH);
    }


    private Transform computeTransform(Target target, float x1, float y1, float x2, float y2)
    {
        if (target.kind == KIND_GUI)
        {
            return applyGuiRect(target.schema, this.startTransform, x1, y1, x2, y2, target.intW, target.intH, target.recipeBookOpen);
        }

        if (target.kind == KIND_HOTBAR)
        {
            return applyHotbarRect(this.startTransform, x1, y1, x2, y2, target.scaledW, target.scaledH);
        }

        if (target.kind == KIND_CURSOR)
        {
            float baseScale = BBSSettings.povCursorScale != null ? BBSSettings.povCursorScale.get() : 1F;

            return applyCursorRect(this.startTransform, x1, y1, x2, y2, baseScale, target.scaledW, target.scaledH);
        }

        Transform master = this.sampleChannel(target.masterChannel, target.sampleTick);

        return applySubLayoutRect(master, this.startTransform, target.pivotX, target.pivotY, target.localW, target.localH, x1, y1, x2, y2, target.scaledW, target.scaledH);
    }


    private Transform sampleChannel(KeyframeChannel<Transform> channel, float tick)
    {
        if (channel == null || channel.isEmpty())
        {
            return Transform.DEFAULT;
        }

        Transform value = channel.interpolate(tick);

        return value == null ? Transform.DEFAULT : value;
    }


    private float resolveWriteTick(KeyframeChannel<Transform> channel, float sampleTick)
    {
        if (channel == null || channel.isEmpty())
        {
            return 0F;
        }

        for (Keyframe<Transform> kf : channel.getKeyframes())
        {
            if (Math.abs(kf.getTick() - sampleTick) <= TICK_SNAP_EPSILON)
            {
                return kf.getTick();
            }
        }

        return sampleTick;
    }


    private void writeLinear(KeyframeChannel<Transform> channel, float tick, Transform value)
    {
        PovActionClip.linear(channel, tick, value.copy());
    }


    private float toGuiX(UIContext context, Area viewport, float guiW)
    {
        return (context.mouseX - viewport.x) / (float) viewport.w * guiW;
    }


    private float toGuiY(UIContext context, Area viewport, float guiH)
    {
        return (context.mouseY - viewport.y) / (float) viewport.h * guiH;
    }


    private float toScreenX(float guiX, Area viewport, float guiW)
    {
        return viewport.x + guiX / guiW * viewport.w;
    }


    private float toScreenY(float guiY, Area viewport, float guiH)
    {
        return viewport.y + guiY / guiH * viewport.h;
    }


    private boolean isNearX(UIContext context, int edgeX, int y1, int my, int y2, int radius)
    {
        if (Math.abs(context.mouseX - edgeX) > radius)
        {
            return false;
        }

        return Math.abs(context.mouseY - y1) <= radius
            || Math.abs(context.mouseY - my) <= radius
            || Math.abs(context.mouseY - y2) <= radius;
    }


    private boolean isNearY(UIContext context, int edgeY, int x1, int mx, int x2, int radius)
    {
        if (Math.abs(context.mouseY - edgeY) > radius)
        {
            return false;
        }

        return Math.abs(context.mouseX - x1) <= radius
            || Math.abs(context.mouseX - mx) <= radius
            || Math.abs(context.mouseX - x2) <= radius;
    }


    private void renderHandle(UIContext context, int cx, int cy)
    {
        int half = HANDLE_SIZE / 2;

        context.batcher.box(cx - half - 1, cy - half - 1, cx + half + 2, cy + half + 2, Colors.A75);
        context.batcher.box(cx - half, cy - half, cx + half + 1, cy + half + 1, Colors.WHITE);
    }


    /**
     * Screen-space rectangle in Minecraft scaled GUI pixels.
     */
    public static final class Rect
    {
        public final float x1;
        public final float y1;
        public final float x2;
        public final float y2;

        public Rect(float x1, float y1, float x2, float y2)
        {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
        }


        public float width()
        {
            return this.x2 - this.x1;
        }


        public float height()
        {
            return this.y2 - this.y1;
        }
    }


    private static final class Target
    {
        public final int kind;
        public final KeyframeChannel<Transform> channel;
        public final KeyframeChannel<Transform> masterChannel;
        public final float sampleTick;
        public final float scaledW;
        public final float scaledH;
        public final int intW;
        public final int intH;
        public final GuiSlotSchema schema;
        public final boolean recipeBookOpen;
        public final float pivotX;
        public final float pivotY;
        public final float localW;
        public final float localH;
        public final boolean isActionClip;

        private Target(int kind, KeyframeChannel<Transform> channel, KeyframeChannel<Transform> masterChannel,
            float sampleTick, float scaledW, float scaledH, int intW, int intH, GuiSlotSchema schema,
            boolean recipeBookOpen, boolean isActionClip)
        {
            this.kind = kind;
            this.channel = channel;
            this.masterChannel = masterChannel;
            this.sampleTick = sampleTick;
            this.scaledW = scaledW;
            this.scaledH = scaledH;
            this.intW = intW;
            this.intH = intH;
            this.schema = schema;
            this.recipeBookOpen = recipeBookOpen;
            this.pivotX = 0F;
            this.pivotY = 0F;
            this.localW = 0F;
            this.localH = 0F;
            this.isActionClip = isActionClip;
        }


        private Target(int kind, KeyframeChannel<Transform> channel, KeyframeChannel<Transform> masterChannel,
            float sampleTick, float scaledW, float scaledH, float pivotX, float pivotY,
            float localW, float localH, boolean isActionClip)
        {
            this.kind = kind;
            this.channel = channel;
            this.masterChannel = masterChannel;
            this.sampleTick = sampleTick;
            this.scaledW = scaledW;
            this.scaledH = scaledH;
            this.intW = 0;
            this.intH = 0;
            this.schema = null;
            this.recipeBookOpen = false;
            this.pivotX = pivotX;
            this.pivotY = pivotY;
            this.localW = localW;
            this.localH = localH;
            this.isActionClip = isActionClip;
        }
    }
}
