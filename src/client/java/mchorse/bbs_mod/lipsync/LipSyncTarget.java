package mchorse.bbs_mod.lipsync;

import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lipsync.bake.MouthRig;
import mchorse.bbs_mod.lipsync.bake.PoseLibrary;
import mchorse.bbs_mod.lipsync.bake.TextureLibrary;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;
import java.util.function.Function;

/**
 * Target timeline channel and form for lip-sync keyframing, with nested mouth body-part resolution.
 */
public record LipSyncTarget(KeyframeChannel channel, Form form, boolean textures)
{
    public static LipSyncTarget of(UIKeyframeSheet sheet)
    {
        return of(null, sheet);
    }


    /**
     * Resolves a clicked timeline row ({@code lipsync}, {@code pose}, or {@code texture}) to a lip-sync
     * target, preferring the dedicated {@code lipsync} channel and falling back to nested mouth body parts.
     */
    public static LipSyncTarget of(List<UIKeyframeSheet> allSheets, UIKeyframeSheet sheet)
    {
        if (sheet == null || sheet.channel == null)
        {
            return null;
        }

        if (isLipSyncSheet(sheet))
        {
            Form form = FormUtils.getForm(sheet.property);

            if (form != null)
            {
                return targetForLipSyncChannel(sheet.channel, form);
            }
        }

        ModelForm posed = sheet.getPoseForm();

        if (posed != null)
        {
            KeyframeChannel preferred = findSiblingLipSyncChannel(allSheets, posed, sheet.channel);

            if (PoseLibrary.of(posed.model.get()).isUsable())
            {
                return new LipSyncTarget(preferred, posed, false);
            }

            if (allSheets != null)
            {
                LipSyncTarget nested = findBodyPartTarget(allSheets, posed, false);

                if (nested != null)
                {
                    return nested;
                }
            }

            LipSyncTarget nestedOnSameChannel = findNestedRigOnChannel(preferred, posed);

            if (nestedOnSameChannel != null && preferred != sheet.channel)
            {
                return nestedOnSameChannel;
            }

            return new LipSyncTarget(preferred, posed, false);
        }

        if (sheet.property instanceof ValueLink && "texture".equals(sheet.property.getId()) && sheet.channel.getFactory() == KeyframeFactories.LINK)
        {
            Form form = FormUtils.getForm(sheet.property);

            if (isTextureForm(form))
            {
                KeyframeChannel preferred = findSiblingLipSyncChannel(allSheets, form, sheet.channel);
                Link closed = TextureLibrary.closedTexture(form);

                if (closed != null && TextureLibrary.of(closed).isUsable())
                {
                    return new LipSyncTarget(preferred, form, true);
                }

                if (allSheets != null)
                {
                    LipSyncTarget nested = findBodyPartTarget(allSheets, form, true);

                    if (nested != null)
                    {
                        return nested;
                    }
                }

                return new LipSyncTarget(preferred, form, true);
            }
        }

        return null;
    }


    /**
     * Detects the active mouth rig (pose or texture) on {@code form} or its nested body parts.
     */
    public static MouthRig<?> detectRig(Form form)
    {
        if (form == null)
        {
            return null;
        }

        LipSyncTarget dummy = targetForLipSyncChannel(null, form);

        return dummy == null ? null : dummy.rig();
    }


    private static boolean isLipSyncSheet(UIKeyframeSheet sheet)
    {
        return sheet.property instanceof ValueString
            && FormProperties.LIPSYNC_PROPERTY.equals(sheet.property.getId())
            && sheet.channel.getFactory() == KeyframeFactories.STRING;
    }


    private static KeyframeChannel findSiblingLipSyncChannel(List<UIKeyframeSheet> allSheets, Form form, KeyframeChannel fallback)
    {
        if (allSheets == null || form == null)
        {
            return fallback;
        }

        for (UIKeyframeSheet candidate : allSheets)
        {
            if (candidate != null && candidate.channel != null && isLipSyncSheet(candidate) && FormUtils.getForm(candidate.property) == form)
            {
                return candidate.channel;
            }
        }

        return fallback;
    }


    private static LipSyncTarget targetForLipSyncChannel(KeyframeChannel channel, Form form)
    {
        if (form instanceof ModelForm modelForm && PoseLibrary.of(modelForm.model.get()).isUsable())
        {
            return new LipSyncTarget(channel, modelForm, false);
        }

        if (isTextureForm(form))
        {
            Link closed = TextureLibrary.closedTexture(form);

            if (closed != null && TextureLibrary.of(closed).isUsable())
            {
                return new LipSyncTarget(channel, form, true);
            }
        }

        LipSyncTarget nested = findNestedRigOnChannel(channel, form);

        if (nested != null)
        {
            return nested;
        }

        if (form instanceof ModelForm)
        {
            return new LipSyncTarget(channel, form, false);
        }

        return isTextureForm(form) ? new LipSyncTarget(channel, form, true) : null;
    }


    private static LipSyncTarget findNestedRigOnChannel(KeyframeChannel channel, Form parent)
    {
        return walkBodyParts(parent, (partForm) ->
        {
            if (partForm instanceof ModelForm modelPart && PoseLibrary.of(modelPart.model.get()).isUsable())
            {
                return new LipSyncTarget(channel, modelPart, false);
            }

            if (isTextureForm(partForm))
            {
                Link closed = TextureLibrary.closedTexture(partForm);

                if (closed != null && TextureLibrary.of(closed).isUsable())
                {
                    return new LipSyncTarget(channel, partForm, true);
                }
            }

            return null;
        });
    }


    /**
     * Resolves a lip-sync target on {@code replay} for headless MCP calls, optionally scoped to {@code formPath}.
     */
    public static LipSyncTarget resolve(Replay replay, String formPath)
    {
        if (replay == null)
        {
            return null;
        }

        return resolve(replay.form.get(), replay.properties, formPath);
    }


    public static LipSyncTarget resolve(Form root, FormProperties properties, String formPath)
    {
        if (root == null || properties == null)
        {
            return null;
        }

        Form start = findStrictForm(root, formPath);

        if (start == null)
        {
            return null;
        }

        LipSyncTarget direct = usableOnForm(root, properties, start);

        if (direct != null)
        {
            return direct;
        }

        return findNestedReplayTarget(root, properties, start);
    }


    private static Form findStrictForm(Form root, String formPath)
    {
        if (formPath == null || formPath.isBlank())
        {
            return root;
        }

        Form current = root;

        for (String segment : formPath.split(FormUtils.PATH_SEPARATOR, -1))
        {
            if (segment.isEmpty() || !(current.parts.get(segment) instanceof BodyPart part) || part.getForm() == null)
            {
                return null;
            }

            current = part.getForm();
        }

        return current;
    }


    private static LipSyncTarget usableOnForm(Form root, FormProperties properties, Form form)
    {
        if (form instanceof ModelForm modelForm && PoseLibrary.of(modelForm.model.get()).isUsable())
        {
            KeyframeChannel channel = properties.getOrCreate(root, TrackId.property(FormUtils.getPath(form), FormProperties.LIPSYNC_PROPERTY));

            return channel == null ? null : new LipSyncTarget(channel, form, false);
        }

        if (isTextureForm(form))
        {
            Link closed = TextureLibrary.closedTexture(form);

            if (closed != null && TextureLibrary.of(closed).isUsable())
            {
                KeyframeChannel channel = properties.getOrCreate(root, TrackId.property(FormUtils.getPath(form), FormProperties.LIPSYNC_PROPERTY));

                return channel == null ? null : new LipSyncTarget(channel, form, true);
            }
        }

        return null;
    }


    private static LipSyncTarget findNestedReplayTarget(Form root, FormProperties properties, Form parent)
    {
        return walkBodyParts(parent, (partForm) -> usableOnForm(root, properties, partForm));
    }


    private static LipSyncTarget findBodyPartTarget(List<UIKeyframeSheet> allSheets, Form parent, boolean textureMode)
    {
        return walkBodyParts(parent, (partForm) -> matchSheet(allSheets, partForm, textureMode));
    }


    private static LipSyncTarget walkBodyParts(Form parent, Function<Form, LipSyncTarget> matcher)
    {
        for (BodyPart part : parent.parts.getAllTyped())
        {
            Form partForm = part.getForm();

            if (partForm == null)
            {
                continue;
            }

            LipSyncTarget matched = matcher.apply(partForm);

            if (matched != null)
            {
                return matched;
            }

            if (!partForm.parts.getAllTyped().isEmpty())
            {
                LipSyncTarget nested = walkBodyParts(partForm, matcher);

                if (nested != null)
                {
                    return nested;
                }
            }
        }

        return null;
    }


    private static LipSyncTarget matchSheet(List<UIKeyframeSheet> allSheets, Form partForm, boolean textureMode)
    {
        if (!textureMode)
        {
            if (!(partForm instanceof ModelForm modelPart) || !PoseLibrary.of(modelPart.model.get()).isUsable())
            {
                return null;
            }

            for (UIKeyframeSheet sheet : allSheets)
            {
                if (sheet.channel != null && sheet.channel.getFactory() == KeyframeFactories.POSE && sheet.getPoseForm() == modelPart)
                {
                    return new LipSyncTarget(sheet.channel, modelPart, false);
                }
            }

            return null;
        }

        Link closed = TextureLibrary.closedTexture(partForm);

        if (closed == null || !TextureLibrary.of(closed).isUsable())
        {
            return null;
        }

        for (UIKeyframeSheet sheet : allSheets)
        {
            if (sheet.channel != null
                && sheet.channel.getFactory() == KeyframeFactories.LINK
                && sheet.property instanceof ValueLink
                && "texture".equals(sheet.property.getId())
                && FormUtils.getForm(sheet.property) == partForm)
            {
                return new LipSyncTarget(sheet.channel, partForm, true);
            }
        }

        return null;
    }


    private static boolean isTextureForm(Form form)
    {
        return form instanceof ModelForm || form instanceof BillboardForm || form instanceof ExtrudedForm;
    }


    public MouthRig<?> rig()
    {
        if (!this.textures)
        {
            return PoseLibrary.of(((ModelForm) this.form).model.get());
        }

        Link closed = TextureLibrary.closedTexture(this.form);

        return closed == null ? null : TextureLibrary.of(closed);
    }


    public MouthRig<?> usableRig(UIContext context)
    {
        MouthRig<?> rig = this.rig();

        if (rig == null)
        {
            showError(context, LipSyncKeys.NO_SHAPES_TITLE, LipSyncKeys.NO_TEXTURE_MESSAGE);

            return null;
        }

        if (!rig.isUsable())
        {
            showError(context, LipSyncKeys.NO_SHAPES_TITLE, LipSyncKeys.NO_SHAPES_MESSAGE.format(rig.source()));

            return null;
        }

        return rig;
    }


    private static void showError(UIContext context, IKey title, IKey body)
    {
        if (context != null)
        {
            UIOverlay.addOverlay(context, new UIMessageOverlayPanel(title, body));
        }
    }
}
