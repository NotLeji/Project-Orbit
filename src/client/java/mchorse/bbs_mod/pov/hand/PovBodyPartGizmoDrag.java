package mchorse.bbs_mod.pov.hand;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.utils.Pair;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.function.Supplier;

/**
 * Builds {@link GizmoDrag} snapshots (finite-difference Jacobian, frame axes, and arcball basis)
 * for POV hand bones and attached bodyparts in the {@code 70°} hand projection.
 */
public class PovBodyPartGizmoDrag
{
    /**
     * Creates a camera descriptor matching {@link PovHandRenderer#createHandProjection(float)}
     * in identity camera-relative space.
     */
    public static Camera createPovCamera()
    {
        Camera camera = new Camera();

        camera.projection.set(PovHandRenderer.createHandProjection(PovHandRenderer.getGameAspect()));
        camera.view.identity();
        camera.position.set(0D, 0D, 0D);

        return camera;
    }


    /**
     * Builds a {@link GizmoDrag} anchored at the currently rendered POV gizmo for {@code panel}.
     */
    public static GizmoDrag build(UIFilmPanel panel, Area viewport, UIPropTransform transform, float transition)
    {
        if (panel == null || viewport == null)
        {
            return null;
        }

        Camera povCamera = createPovCamera();
        GizmoDrag drag = GizmoDrag.fromRenderedGizmo(povCamera, viewport);

        if (drag == null)
        {
            return null;
        }

        drag.setGlobalAxes(new Matrix3f());

        if (transform == null || transform.getTransform() == null)
        {
            return drag;
        }

        Replay replay = panel.getReplay();
        IEntity entity = panel.getController().getCurrentEntity();

        if (replay == null)
        {
            return drag;
        }

        float exactTick = replay.getTick(panel.getKeyframeCursor(transition));
        Pair<String, TransformSpace> target = panel.povEditor != null ? panel.povEditor.getSelectedTargetBone() : null;
        String boneKey = target != null && target.a != null ? target.a : "";

        Supplier<Matrix4f> fullSampler = () -> sampleTargetMatrix(replay, entity, exactTick, transition, boneKey, true);
        Supplier<Matrix4f> originSampler = () -> sampleTargetMatrix(replay, entity, exactTick, transition, boneKey, false);

        drag.setRotateAxes(GizmoDrag.computeRotateAxes(transform.getTransform(), fullSampler));
        drag.setJacobian(GizmoDrag.computeTranslateJacobian(
            transform.getTransform(),
            () -> fullSampler.get().getTranslation(new Vector3f())
        ));
        drag.setFrameAxes(fullSampler.get(), originSampler.get());

        return drag;
    }


    /**
     * Resolves the camera-space matrix for the currently edited POV target ({@code ownFrame}
     * selects full bone matrix vs. parent/origin frame).
     */
    public static Matrix4f resolveCurrentMatrix(UIFilmPanel panel, TransformSpace space)
    {
        if (panel == null)
        {
            return null;
        }

        Pair<String, TransformSpace> target = panel.povEditor != null ? panel.povEditor.getSelectedTargetBone() : null;
        String key = target != null && target.a != null ? target.a : "";
        Matrix4f cached = !key.isEmpty() ? PovHandMatrices.getFull(key) : null;

        if (cached != null)
        {
            return new Matrix4f(cached);
        }

        Replay replay = panel.getReplay();
        IEntity entity = panel.getController().getCurrentEntity();

        if (replay != null)
        {
            float exactTick = replay.getTick(panel.getKeyframeCursor(0F));

            return sampleTargetMatrix(replay, entity, exactTick, 0F, key, space == null || space.placesOnOwnFrame());
        }

        return PovHandMatrices.getFallbackBodyPartMatrix();
    }


    private static Matrix4f sampleTargetMatrix(Replay replay, IEntity entity, float exactTick, float transition, String key, boolean ownFrame)
    {
        HandState state = HandSampler.sample(replay, exactTick);
        Form workingForm = HandStateApplier.prepareRenderForm(replay, state, exactTick);

        if (workingForm == null)
        {
            return PovHandMatrices.getFallbackBodyPartMatrix();
        }

        try
        {
            HandStateApplier.apply(workingForm, replay, state, exactTick);
            PovBodyPartPlayback.syncParts(workingForm, HandSampler.resolveBaseForm(replay));

            Matrix4f cached = !key.isEmpty() ? PovHandMatrices.getFull(key) : null;

            if (cached != null)
            {
                return new Matrix4f(cached);
            }

            BodyPart directPart = findBodyPartByPath(workingForm, key);

            if (directPart != null)
            {
                Matrix4f attach = PovBodyPartPlayback.resolveAttachmentMatrix(directPart);
                Matrix4f local = directPart.transform.get().createMatrix();

                return attach.mul(local, new Matrix4f());
            }

            if (!key.isEmpty() && entity != null)
            {
                Form root = FormUtils.getRoot(workingForm);
                FormRenderer<?> renderer = FormUtilsClient.getRenderer(root);

                if (renderer != null)
                {
                    MatrixCache cache = renderer.collectMatrices(entity, transition);
                    MatrixCacheEntry entry = cache.get(key);

                    if (entry != null)
                    {
                        Matrix4f local = ownFrame ? entry.matrix() : entry.origin();

                        if (local != null)
                        {
                            return new Matrix4f(PovHandMatrices.getCameraRoot()).mul(local);
                        }
                    }
                }
            }

            return new Matrix4f(PovHandMatrices.getCameraRoot());
        }
        finally
        {
            HandStateApplier.reset(workingForm, replay);
        }
    }


    private static BodyPart findBodyPartByPath(Form root, String path)
    {
        if (root == null || path == null || path.isEmpty())
        {
            return null;
        }

        for (BodyPart part : root.parts.getList())
        {
            if (path.equals(part.getId()))
            {
                return part;
            }

            if (part.getForm() != null)
            {
                BodyPart nested = findBodyPartByPath(part.getForm(), path);

                if (nested != null)
                {
                    return nested;
                }
            }
        }

        return null;
    }
}
