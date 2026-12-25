package mchorse.bbs_mod.lezylight;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.CameraUtils;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.lights.AmbientLightForm;
import mchorse.bbs_mod.forms.forms.lights.AreaLightForm;
import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.forms.forms.lights.PointLightForm;
import mchorse.bbs_mod.forms.forms.lights.SpotLightForm;
import mchorse.bbs_mod.lezylight.collect.FormLightCollector;
import mchorse.bbs_mod.lezylight.render.LightGuide;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.controller.UIProjectController;
import mchorse.bbs_mod.ui.forms.editors.utils.UIPickableFormRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import net.minecraft.client.MinecraftClient;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Interactive mouse dragging for light radius, cone, range, and area dimensions via stencil handles.
 */
public final class LightGuideDrag
{
    public static final String HANDLE_RADIUS = "radius";
    public static final String HANDLE_INNER = "inner_radius";
    public static final String HANDLE_RANGE = "range";
    public static final String HANDLE_WIDTH = "width";
    public static final String HANDLE_HEIGHT = "height";

    private static final float MAX_GUIDE_LENGTH = 12F;
    private static final Map<LightForm, Matrix4f> GUIDE_MATRICES = new WeakHashMap<>();

    private static WeakReference<GuideSync> panel = new WeakReference<>(null);
    private static WeakReference<UIProjectPanel> filmPanelCache = new WeakReference<>(null);
    private static LightForm dragForm;
    private static String dragHandle;
    private static Object dragHost;
    private static Camera dragCamera;
    private static Area dragViewport;
    @SuppressWarnings("rawtypes")
    private static Keyframe dragKeyframe;


    /**
     * Binds the active editor panel to receive live trackpad sync updates during a drag.
     */
    public static void bindPanel(GuideSync activePanel)
    {
        panel = new WeakReference<>(activePanel);
    }


    /**
     * Captures the latest form render matrix for ray un-projection during drag updates.
     */
    public static void captureGuideMatrix(Form form, Matrix4f matrix)
    {
        if (form instanceof LightForm light)
        {
            GUIDE_MATRICES.put(light, new Matrix4f(matrix));
        }
    }


    /**
     * Returns whether a handle drag is currently active.
     */
    public static boolean isDragging()
    {
        return dragForm != null;
    }


    /**
     * Attempts to start a handle drag in the form editor viewport.
     */
    public static boolean tryStart(UIPickableFormRenderer renderer, UIContext context)
    {
        return tryStartWith(renderer, renderer.getStencil(), renderer.camera, renderer.area, context);
    }


    /**
     * Attempts to start a handle drag in the film editor viewport.
     */
    public static boolean tryStartFilm(UIProjectController controller, UIContext context)
    {
        if (controller.panel.isFlying() || MinecraftClient.getInstance().mouse.isCursorLocked())
        {
            return false;
        }

        if (!tryStartWith(controller, controller.getGizmoStencil(), controller.panel.getCamera(),
            controller.panel.preview.getViewport(), context))
        {
            return false;
        }

        dragKeyframe = resolveFilmKeyframe(controller);

        if (dragKeyframe == null)
        {
            stop();

            return false;
        }

        return true;
    }


    /**
     * Ends any active drag on mouse release.
     */
    public static boolean mouseReleased()
    {
        if (dragForm == null)
        {
            return false;
        }

        stop();

        return true;
    }


    /**
     * Clears active drag state.
     */
    public static void stop()
    {
        dragForm = null;
        dragHandle = null;
        dragHost = null;
        dragCamera = null;
        dragViewport = null;
        dragKeyframe = null;
    }


    /**
     * Updates the dragged light property from the current mouse ray.
     */
    public static void update(Object host, UIContext context)
    {
        if (dragForm == null || dragHost != host)
        {
            return;
        }

        if (host instanceof UIProjectController controller && controller.panel.isFlying())
        {
            return;
        }

        Matrix4f guide = GUIDE_MATRICES.get(dragForm);

        if (guide == null)
        {
            stop();

            return;
        }

        Matrix4f localToWorld = new Matrix4f(dragCamera.view).invert().mul(guide);

        if (Math.abs(localToWorld.determinant()) < 1.0E-12F)
        {
            return;
        }

        Matrix4f worldToLocal = new Matrix4f(localToWorld).invert();
        Vector3f dirWorld = CameraUtils.getMouseDirection(dragCamera.projection, dragCamera.view,
            context.mouseX, context.mouseY, dragViewport.x, dragViewport.y, dragViewport.w, dragViewport.h);
        Vector3f o = worldToLocal.transformPosition(new Vector3f(0F, 0F, 0F));
        Vector3f d = worldToLocal.transformDirection(new Vector3f(dirWorld));

        if (d.lengthSquared() < 1.0E-10F)
        {
            return;
        }

        if (HANDLE_RANGE.equals(dragHandle) && (dragForm instanceof SpotLightForm || dragForm instanceof AreaLightForm))
        {
            updateRange(o, d, dragForm.range);
        }
        else if (dragForm instanceof SpotLightForm spot)
        {
            updateAngle(o, d, spot, HANDLE_INNER.equals(dragHandle));
        }
        else if (dragForm instanceof PointLightForm point)
        {
            updateSphereRadius(o, d, point.sourceRadius, 0F, 16F);
        }
        else if (dragForm instanceof AmbientLightForm ambient)
        {
            updateSphereRadius(o, d, ambient.range, 0.1F, 256F);
        }
        else if (dragForm instanceof AreaLightForm area)
        {
            updateAreaDimension(o, d, area, HANDLE_HEIGHT.equals(dragHandle));
        }

        GuideSync sync = panel.get();

        if (sync != null)
        {
            sync.syncShape(dragForm);
        }
    }


    /**
     * Returns whether the film replay keyframe editor is currently open.
     */
    public static boolean isReplayEditorActive()
    {
        UIProjectPanel film = filmPanel();

        return film != null && film.replayEditor != null && film.replayEditor.isVisible()
            && !film.replayEditor.isActionsMode();
    }


    /**
     * Returns whether {@code bone} matches a registered light guide handle name.
     */
    public static boolean isHandle(String bone)
    {
        return HANDLE_RADIUS.equals(bone) || HANDLE_INNER.equals(bone) || HANDLE_RANGE.equals(bone)
            || HANDLE_WIDTH.equals(bone) || HANDLE_HEIGHT.equals(bone);
    }


    @SuppressWarnings("rawtypes")
    private static Keyframe resolveFilmKeyframe(UIProjectController controller)
    {
        Character replay = selectedReplay();

        if (replay == null || dragForm == null || dragHandle == null)
        {
            return null;
        }

        ValueFloat value = valueForHandle(dragForm, dragHandle);
        String key = value == null ? null : FormUtils.getPropertyPath(value);
        KeyframeChannel channel = key == null ? null : replay.properties.get(TrackId.parse(key));

        if (channel == null || channel.isEmpty())
        {
            return null;
        }

        KeyframeSegment segment = channel.findSegment(controller.panel.getCursor());

        return segment == null ? null : segment.a;
    }


    private static boolean tryStartWith(Object host, StencilFormFramebuffer stencil, Camera camera,
        Area viewport, UIContext context)
    {
        if (context.mouseButton != 0 || !stencil.hasPicked())
        {
            return false;
        }

        Pair<Form, String> pair = stencil.getPicked();

        if (pair == null || !(pair.a instanceof LightForm light) || pair.b == null)
        {
            return false;
        }

        if (!isHandle(pair.b) || !GUIDE_MATRICES.containsKey(light))
        {
            return false;
        }

        dragForm = light;
        dragHandle = pair.b;
        dragHost = host;
        dragCamera = camera;
        dragViewport = viewport;

        return true;
    }


    private static void updateRange(Vector3f o, Vector3f d, ValueFloat target)
    {
        float a = d.lengthSquared();
        float b = d.z;
        float denom = a - b * b;

        if (denom < 1.0E-5F)
        {
            return;
        }

        float axisZ = (a * o.z - b * o.dot(d)) / denom;

        writeValue(LightGuide.clamp(axisZ, 0.1F, 256F), target);
    }


    private static void updateAngle(Vector3f o, Vector3f d, SpotLightForm spot, boolean inner)
    {
        float capZ = Math.min(Math.max(spot.range.get(), 0.05F), MAX_GUIDE_LENGTH);

        if (Math.abs(d.z) < 1.0E-5F)
        {
            return;
        }

        float t = (capZ - o.z) / d.z;

        if (t <= 0F)
        {
            return;
        }

        float hx = o.x + d.x * t;
        float hy = o.y + d.y * t;
        float radial = (float) Math.sqrt(hx * hx + hy * hy);
        float angle = (float) Math.toDegrees(2D * Math.atan2(radial, Math.abs(capZ)));

        if (inner)
        {
            writeValue(LightGuide.clamp(angle, 0F, spot.angle.get()), spot.innerAngle);
        }
        else
        {
            writeValue(LightGuide.clamp(angle, 1F, 179F), spot.angle);
        }
    }


    private static void updateSphereRadius(Vector3f o, Vector3f d, ValueFloat target, float min, float max)
    {
        Vector3f dn = new Vector3f(d).normalize();
        float along = -o.dot(dn);
        float dx = o.x + dn.x * along;
        float dy = o.y + dn.y * along;
        float dz = o.z + dn.z * along;
        float radius = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        writeValue(LightGuide.clamp(radius, min, max), target);
    }


    private static void updateAreaDimension(Vector3f o, Vector3f d, AreaLightForm area, boolean height)
    {
        if (Math.abs(d.z) < 1.0E-5F)
        {
            return;
        }

        float t = -o.z / d.z;

        if (t <= 0F)
        {
            return;
        }

        float hx = o.x + d.x * t;
        float hy = o.y + d.y * t;

        if (height)
        {
            writeValue(LightGuide.clamp(2F * Math.abs(hy), 0.01F, 128F), area.height);
        }
        else if (area.getShape() == AreaLightForm.Shape.RECT)
        {
            writeValue(LightGuide.clamp(2F * Math.abs(hx), 0.01F, 128F), area.width);
        }
        else
        {
            float radial = (float) Math.sqrt(hx * hx + hy * hy);

            writeValue(LightGuide.clamp(2F * radial, 0.01F, 128F), area.width);
        }
    }


    @SuppressWarnings("unchecked")
    private static void writeValue(float value, ValueFloat directTarget)
    {
        if (dragKeyframe != null)
        {
            dragKeyframe.setValue(value);
        }
        else
        {
            directTarget.set(value);
            FormLightCollector.refreshFromForm(dragForm);
        }
    }


    private static ValueFloat valueForHandle(LightForm form, String handle)
    {
        if (form instanceof SpotLightForm spot)
        {
            return switch (handle)
            {
                case HANDLE_RANGE -> spot.range;
                case HANDLE_INNER -> spot.innerAngle;
                default -> spot.angle;
            };
        }

        if (form instanceof PointLightForm point)
        {
            return point.sourceRadius;
        }

        if (form instanceof AmbientLightForm ambient)
        {
            return ambient.range;
        }

        if (form instanceof AreaLightForm area)
        {
            return switch (handle)
            {
                case HANDLE_RANGE -> area.range;
                case HANDLE_HEIGHT -> area.height;
                default -> area.width;
            };
        }

        return null;
    }


    private static UIProjectPanel filmPanel()
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

        if (dashboard == null || UIScreen.getCurrentMenu() != dashboard)
        {
            return null;
        }

        UIProjectPanel film = filmPanelCache.get();

        if (film == null)
        {
            film = dashboard.getPanel(UIProjectPanel.class);
            filmPanelCache = new WeakReference<>(film);
        }

        return film;
    }


    private static Character selectedReplay()
    {
        UIProjectPanel film = filmPanel();

        return film == null ? null : film.replayEditor.getReplay();
    }


    private LightGuideDrag()
    {}


    /**
     * Callback interface for editor panels syncing trackpads after gizmo handle drags.
     */
    public interface GuideSync
    {
        void syncShape(LightForm form);
    }
}
