package mchorse.bbs_mod.lipsync.ui;

import mchorse.bbs_mod.api.client.events.FormRenderEvents;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.utils.RenderFrame;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

/**
 * Temporarily previews selected mouth poses or textures on a form while the Lip Sync tab is open.
 */
@SuppressWarnings({"unchecked", "rawtypes"})
final class MouthPreview
{
    private static final long TIMEOUT = 250L;

    private static BaseValueBasic value;
    private static Object owner;
    private static long confirmed;

    static
    {
        FormRenderEvents.BEFORE.register((form, context) -> expire());
    }


    static void show(Object owner, BaseValueBasic value, Object shape)
    {
        if (MouthPreview.value != null && MouthPreview.value != value)
        {
            clear();
        }

        value.setRuntimeValue(shape);
        invalidateCaches(value);

        MouthPreview.value = value;
        MouthPreview.owner = owner;
        MouthPreview.confirmed = System.currentTimeMillis();
    }


    static boolean isShownBy(Object owner)
    {
        return value != null && MouthPreview.owner == owner;
    }


    static void confirm(Object owner)
    {
        if (isShownBy(owner))
        {
            confirmed = System.currentTimeMillis();
        }
    }


    static void clear(Object owner)
    {
        if (isShownBy(owner))
        {
            clear();
        }
    }


    static void clear()
    {
        if (value != null)
        {
            value.setRuntimeValue(null);
            invalidateCaches(value);
        }

        value = null;
        owner = null;
    }


    private static void invalidateCaches(BaseValueBasic value)
    {
        if (value == null)
        {
            return;
        }

        BaseValue parent = value;

        while (parent != null)
        {
            if (parent instanceof Form form)
            {
                form.bumpPoseVersion();
            }

            parent = parent.getParent();
        }

        RenderFrame.invalidate();
    }


    private static void expire()
    {
        if (value != null && System.currentTimeMillis() - confirmed > TIMEOUT)
        {
            clear();
        }
    }
}
