package mchorse.bbs_mod.pov.data;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;

/**
 * Shared first-person hand bone name constants and overlay track helpers.
 */
public class HandBoneUtils
{
    public static final String DEFAULT_MAIN_BONE = "right_arm";
    public static final String DEFAULT_OFFHAND_BONE = "left_arm";
    public static final String VIRTUAL_MAIN_HAND_ITEM = "Main Hand Item";
    public static final String VIRTUAL_OFF_HAND_ITEM = "Off Hand Item";


    public static String resolveMainBone(Form form)
    {
        if (form instanceof ModelForm modelForm && !modelForm.fpMain.get().isEmpty())
        {
            return modelForm.fpMain.get();
        }

        return DEFAULT_MAIN_BONE;
    }


    public static String resolveOffhandBone(Form form)
    {
        if (form instanceof ModelForm modelForm && !modelForm.fpOffhand.get().isEmpty())
        {
            return modelForm.fpOffhand.get();
        }

        return DEFAULT_OFFHAND_BONE;
    }


    /**
     * Enables {@code boneTracks} and syncs overlay tracks recursively across form parts.
     */
    public static void ensureOverlays(Form form)
    {
        if (form == null)
        {
            return;
        }

        if (form instanceof ModelForm modelForm)
        {
            modelForm.boneTracks.set(true);
        }

        form.syncOverlayTracks();

        for (BodyPart part : form.parts.getList())
        {
            ensureOverlays(part.getForm());
        }
    }
}
