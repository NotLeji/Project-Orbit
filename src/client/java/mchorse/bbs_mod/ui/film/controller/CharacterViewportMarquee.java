package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Marquee;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.AABB;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Rubber-band marquee selection for replays inside the 3D film viewport.
 * Active only while the Replay Editor tab is selected, projecting each live
 * replay's picking hitbox into viewport screen space and selecting every replay
 * whose screen bounds overlap the dragged rectangle.
 */
public class CharacterViewportMarquee
{
    public static final double MIN_HITBOX_SIZE = 0.4D;

    private final UIProjectController controller;
    private final Marquee marquee = new Marquee();
    private final List<Character> baseSelection = new ArrayList<>();
    private final List<Character> lastApplied = new ArrayList<>();
    private boolean additive;
    private int pendingToggleIndex = -1;


    /**
     * Tests whether a camera-relative 3D bounding box projects onto any part of
     * {@code selection} inside {@code viewport}.
     */
    public static boolean intersectsBox(Matrix4f viewProj, Area viewport, Area selection, double minX, double minY, double minZ, double maxX, double maxY, double maxZ)
    {
        if (viewport == null || selection == null || viewport.w <= 0 || viewport.h <= 0)
        {
            return false;
        }

        double[] xs = new double[] {minX, maxX};
        double[] ys = new double[] {minY, maxY};
        double[] zs = new double[] {minZ, maxZ};
        float minSx = Float.POSITIVE_INFINITY;
        float minSy = Float.POSITIVE_INFINITY;
        float maxSx = Float.NEGATIVE_INFINITY;
        float maxSy = Float.NEGATIVE_INFINITY;
        int valid = 0;
        Vector4f clip = new Vector4f();

        for (int ix = 0; ix < 2; ix++)
        {
            for (int iy = 0; iy < 2; iy++)
            {
                for (int iz = 0; iz < 2; iz++)
                {
                    if (projectPoint(viewProj, viewport, xs[ix], ys[iy], zs[iz], clip))
                    {
                        minSx = Math.min(minSx, clip.x);
                        minSy = Math.min(minSy, clip.y);
                        maxSx = Math.max(maxSx, clip.x);
                        maxSy = Math.max(maxSy, clip.y);
                        valid += 1;
                    }
                }
            }
        }

        double cx = (minX + maxX) * 0.5D;
        double cy = (minY + maxY) * 0.5D;
        double cz = (minZ + maxZ) * 0.5D;

        if (projectPoint(viewProj, viewport, cx, cy, cz, clip))
        {
            minSx = Math.min(minSx, clip.x);
            minSy = Math.min(minSy, clip.y);
            maxSx = Math.max(maxSx, clip.x);
            maxSy = Math.max(maxSy, clip.y);
            valid += 1;
        }

        if (valid == 0)
        {
            return false;
        }

        return maxSx >= selection.x && minSx <= selection.ex() && maxSy >= selection.y && minSy <= selection.ey();
    }


    private static boolean projectPoint(Matrix4f viewProj, Area viewport, double x, double y, double z, Vector4f out)
    {
        out.set((float) x, (float) y, (float) z, 1F);
        viewProj.transform(out);

        if (out.w <= 1e-5F)
        {
            return false;
        }

        float invW = 1F / out.w;
        float ndcX = out.x * invW;
        float ndcY = out.y * invW;
        float ndcZ = out.z * invW;

        if (ndcZ < -1F || ndcZ > 1F)
        {
            return false;
        }

        out.x = viewport.x + (ndcX * 0.5F + 0.5F) * viewport.w;
        out.y = viewport.y + (0.5F - ndcY * 0.5F) * viewport.h;

        return true;
    }


    /**
     * Combines the pre-drag base selection with the replays currently inside the marquee box.
     */
    public static <T> List<T> mergeSelection(List<T> base, List<T> boxed, boolean additive)
    {
        if (!additive)
        {
            return new ArrayList<>(boxed);
        }

        List<T> merged = new ArrayList<>(base);

        for (T item : boxed)
        {
            if (CollectionUtils.getIndex(merged, item) == -1)
            {
                merged.add(item);
            }
        }

        return merged;
    }


    private static boolean sameReplayList(List<Character> a, List<Character> b)
    {
        if (a.size() != b.size())
        {
            return false;
        }

        for (int i = 0; i < a.size(); i++)
        {
            if (a.get(i) != b.get(i))
            {
                return false;
            }
        }

        return true;
    }


    public CharacterViewportMarquee(UIProjectController controller)
    {
        this.controller = controller;
    }


    public boolean canStart()
    {
        if (this.controller.panel.getData() == null
            || this.controller.panel.replayEditor == null
            || !this.controller.panel.isReplayEditorSelected())
        {
            return false;
        }

        if (this.controller.panel.isFlying()
            || this.controller.canControl()
            || this.controller.isRecording()
            || this.controller.placement.isActive()
            || this.controller.picker.isPickingTarget())
        {
            return false;
        }

        return !this.controller.panel.replayEditor.replayTransform.isEditing();
    }


    public void begin(UIContext context, boolean additive, int pendingToggleIndex)
    {
        Area viewport = this.controller.panel.preview.getViewport();
        int x = MathUtils.clamp(context.mouseX, viewport.x, viewport.ex());
        int y = MathUtils.clamp(context.mouseY, viewport.y, viewport.ey());

        this.baseSelection.clear();
        this.baseSelection.addAll(this.controller.getSelectedReplays());
        this.lastApplied.clear();
        this.lastApplied.addAll(this.baseSelection);
        this.additive = additive;
        this.pendingToggleIndex = pendingToggleIndex;
        this.marquee.press(x, y);
    }


    public boolean isPressed()
    {
        return this.marquee.isPressed();
    }


    public boolean isActive()
    {
        return this.marquee.isActive();
    }


    public void cancel()
    {
        if (!this.marquee.isPressed())
        {
            return;
        }

        boolean wasActive = this.marquee.isActive();
        List<Character> restore = new ArrayList<>(this.baseSelection);

        this.resetState();

        if (wasActive && this.controller.panel.replayEditor != null)
        {
            this.controller.panel.replayEditor.replaysList.replays.setSelectedReplays(restore);
            this.controller.picker.clearCache();
        }
    }


    public boolean release(UIContext context)
    {
        if (!this.marquee.isPressed())
        {
            return false;
        }

        boolean wasActive = this.marquee.isActive();
        int toggleIndex = this.pendingToggleIndex;
        boolean changed = false;

        if (wasActive)
        {
            this.applySelection(context);
            changed = !sameReplayList(this.baseSelection, this.lastApplied);
        }

        this.resetState();

        if (!wasActive && toggleIndex >= 0)
        {
            this.controller.togglePickReplay(toggleIndex);
        }
        else if (changed)
        {
            UIUtils.playClick();
        }

        return true;
    }


    public void render(UIContext context)
    {
        if (!this.marquee.isPressed())
        {
            return;
        }

        if (!Window.isMouseButtonPressed(GLFW.GLFW_MOUSE_BUTTON_LEFT) || !this.canStart())
        {
            this.release(context);

            return;
        }

        Area viewport = this.controller.panel.preview.getViewport();
        int x = MathUtils.clamp(context.mouseX, viewport.x, viewport.ex());
        int y = MathUtils.clamp(context.mouseY, viewport.y, viewport.ey());

        this.marquee.update(x, y);

        if (this.marquee.isActive())
        {
            this.applySelection(context);
            this.marquee.render(context, 0, 0);
        }
    }


    private void applySelection(UIContext context)
    {
        Project film = this.controller.panel.getData();

        if (film == null || this.controller.panel.replayEditor == null)
        {
            return;
        }

        Area viewport = this.controller.panel.preview.getViewport();
        Area band = this.marquee.getArea();
        Camera camera = this.controller.panel.getCamera();
        Matrix4f viewProj = new Matrix4f(camera.projection).mul(camera.view);
        double camX = camera.position.x;
        double camY = camera.position.y;
        double camZ = camera.position.z;
        float transition = this.controller.isPlaying() ? context.getTransition() : 0F;
        Map<String, IEntity> entities = this.controller.getEntities();
        List<Character> boxed = new ArrayList<>();

        for (Character replay : film.replays.getList())
        {
            IEntity entity = entities.get(replay.getId());

            if (!this.controller.isReplayLiveInFocusedPane(replay, entity))
            {
                continue;
            }

            double x = Lerps.lerp(entity.getPrevX(), entity.getX(), transition) - camX;
            double y = Lerps.lerp(entity.getPrevY(), entity.getY(), transition) - camY;
            double z = Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition) - camZ;
            AABB box = entity.getPickingHitbox();
            double w = Math.max(MIN_HITBOX_SIZE, box.w);
            double h = Math.max(MIN_HITBOX_SIZE, box.h);
            double d = Math.max(MIN_HITBOX_SIZE, box.d);

            if (intersectsBox(viewProj, viewport, band, x - w / 2D, y, z - d / 2D, x + w / 2D, y + h, z + d / 2D))
            {
                boxed.add(replay);
            }
        }

        List<Character> next = mergeSelection(this.baseSelection, boxed, this.additive);

        if (!sameReplayList(this.lastApplied, next))
        {
            this.lastApplied.clear();
            this.lastApplied.addAll(next);
            this.controller.panel.replayEditor.replaysList.replays.setSelectedReplays(next);
            this.controller.picker.clearCache();
        }
    }


    private void resetState()
    {
        this.marquee.reset();
        this.baseSelection.clear();
        this.lastApplied.clear();
        this.additive = false;
        this.pendingToggleIndex = -1;
    }
}
