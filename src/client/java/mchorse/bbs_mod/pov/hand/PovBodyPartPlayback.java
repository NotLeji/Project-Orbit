package mchorse.bbs_mod.pov.hand;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Map;

/**
 * Renders {@code pov_base_form.parts} attached to captured {@link PovHandMatrices} bones
 * with {@code pov_bodypart_tracks} property animations.
 */
public class PovBodyPartPlayback
{
    private static IEntity fallbackEntity;


    /**
     * Deep-syncs {@code partsData} onto {@code workingForm.parts}.
     */
    public static void syncParts(Form workingForm, BaseType partsData)
    {
        if (workingForm == null || partsData == null)
        {
            return;
        }

        workingForm.parts.fromData(partsData);
    }


    /**
     * Deep-syncs {@code sourceForm.parts} onto {@code workingForm.parts} when structure or properties diverge.
     */
    public static void syncParts(Form workingForm, Form sourceForm)
    {
        if (workingForm == null || sourceForm == null || workingForm == sourceForm)
        {
            return;
        }

        syncParts(workingForm, sourceForm.parts.toData());
    }


    /**
     * Renders all nested bodyparts on {@code workingForm} using {@link PovHandMatrices} bone attachments
     * or the camera-space fallback {@code translate(0, -0.75, -1.2) * rotY(180)}.
     */
    public static void render(Form workingForm, Character replay, IEntity entity, MatrixStack stack, int light, int overlay, float exactTick, float transition, StencilMap stencilMap)
    {
        if (workingForm == null)
        {
            return;
        }

        List<BodyPart> parts = workingForm.parts.getAllTyped();

        if (parts.isEmpty())
        {
            return;
        }

        if (entity == null && fallbackEntity == null)
        {
            fallbackEntity = new StubEntity();
        }

        IEntity targetEntity = entity == null ? fallbackEntity : entity;

        if (replay != null)
        {
            replay.keyframes.hand.bodypartTracks.applyProperties(workingForm, exactTick);
        }

        try
        {
            for (BodyPart part : parts)
            {
                Form partForm = part.getForm();

                if (partForm == null)
                {
                    continue;
                }

                Matrix4f attachMatrix = resolveAttachmentMatrix(part);
                IEntity partEntity = part.getRenderEntity(targetEntity);

                stack.push();
                stack.peek().getPositionMatrix().identity();
                stack.peek().getNormalMatrix().identity();
                MatrixStackUtils.multiply(stack, attachMatrix);
                MatrixStackUtils.applyTransform(stack, part.transform.get());

                Matrix4f partMatrix = new Matrix4f(stack.peek().getPositionMatrix());

                PovHandMatrices.putFull(part.getId(), partMatrix);
                PovHandMatrices.putOrigin(part.getId(), attachMatrix);

                FormRenderingContext renderContext = new FormRenderingContext()
                    .set(FormRenderType.ENTITY, partEntity, stack, light, overlay, transition)
                    .stencilMap(stencilMap);

                FormUtilsClient.render(partForm, renderContext);

                captureSubMatrices(part.getId(), partForm, partEntity, stack, transition);
                stack.pop();
            }
        }
        finally
        {
            if (replay != null)
            {
                replay.keyframes.hand.bodypartTracks.resetProperties(workingForm);
            }
        }
    }


    /**
     * Resolves the attachment matrix for {@code part} from {@link PovHandMatrices},
     * falling back to camera-space {@code translate(0, -0.75, -1.2) * rotY(180)}.
     */
    public static Matrix4f resolveAttachmentMatrix(BodyPart part)
    {
        if (part != null)
        {
            String bone = part.bone.get();

            if (bone != null && !bone.isEmpty())
            {
                Matrix4f boneMatrix = PovHandMatrices.getFull(bone);

                if (boneMatrix != null)
                {
                    return part.filterBoneMatrix(boneMatrix);
                }
            }
        }

        return PovHandMatrices.getFallbackBodyPartMatrix();
    }


    private static void captureSubMatrices(String prefix, Form form, IEntity entity, MatrixStack stack, float transition)
    {
        FormRenderer renderer = FormUtilsClient.getRenderer(form);

        if (renderer == null)
        {
            return;
        }

        MatrixCache subMatrices = renderer.collectMatrices(entity, transition);
        Matrix4f base = stack.peek().getPositionMatrix();

        for (Map.Entry<String, MatrixCacheEntry> entry : subMatrices.entrySet())
        {
            String subKey = entry.getKey();

            if (subKey == null || subKey.isEmpty())
            {
                continue;
            }

            Matrix4f combined = new Matrix4f(base).mul(entry.getValue().matrix());
            Matrix4f originSource = entry.getValue().origin();
            String combinedKey = StringUtils.combinePaths(prefix, subKey);

            PovHandMatrices.putFull(combinedKey, combined);

            if (originSource != null)
            {
                PovHandMatrices.putOrigin(combinedKey, new Matrix4f(base).mul(originSource));
            }
        }
    }
}
