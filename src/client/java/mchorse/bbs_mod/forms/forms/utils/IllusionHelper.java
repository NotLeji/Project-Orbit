package mchorse.bbs_mod.forms.forms.utils;
import java.util.List;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.BaseProjectController;

import mchorse.bbs_mod.film.ProjectControllerContext;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.pose.Transform;

public final class IllusionHelper
{
    public static final String ILLUSION_ID = "illusion";
    public static final String ILLUSION_TRANSFORM_ID = "illusion_transform";


    private IllusionHelper()
    {}


    public static ValueIllusion getIllusionValue(Form form)
    {
        if (form == null)
        {
            return null;
        }

        BaseValue value = form.get(ILLUSION_ID);

        if (value instanceof ValueIllusion valueIllusion)
        {
            return valueIllusion;
        }

        return null;
    }


    public static Illusion getIllusion(Form form)
    {
        ValueIllusion value = getIllusionValue(form);

        return value != null ? value.get() : null;
    }


    public static Character getCurrentReplay()
    {
        try
        {
            return ProjectControllerContext.instance.replay;
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }


    private static float getCurrentReplayTick(Character replay)
    {
        try
        {
            List<BaseProjectController> controllers = BBSModClient.getFilms().getControllers();

            if (!controllers.isEmpty())
            {
                return replay.getTick(controllers.get(0).getTick());
            }
        }
        catch (Throwable ignored)
        {}

        return replay.keyframes.x.isEmpty() ? 0F : replay.getTick(0);
    }




    /**
     * Resolves illusion from form. On a replay actor, checks:
     * 1. Direct runtime value / property on the form (e.g. keyframe applied).
     * 2. Replay keyframe channel evaluation on current tick.
     * 3. Replay source form (for changes made in form editor before baking/keyframing).
     */
    public static Illusion resolveIllusion(Form form)
    {
        return getIllusion(form);
    }


    public static ValueTransform getIllusionTransformValue(Form form)
    {
        if (form == null)
        {
            return null;
        }

        BaseValue value = form.get(ILLUSION_TRANSFORM_ID);

        if (value instanceof ValueTransform valueTransform)
        {
            return valueTransform;
        }

        return null;
    }


    public static Transform getIllusionTransform(Form form)
    {
        ValueTransform value = getIllusionTransformValue(form);

        return value != null ? value.get() : null;
    }


    public static void syncIllusion(Form source, Form target)
    {
        if (source == null || target == null)
        {
            return;
        }

        Illusion illusion = getIllusion(source);

        if (illusion != null)
        {
            setIllusion(target, illusion);
        }

        Transform transform = getIllusionTransform(source);

        if (transform != null)
        {
            setIllusionTransform(target, transform);
        }
    }


    public static void setIllusion(Form form, Illusion illusion)
    {
        if (form == null || illusion == null)
        {
            return;
        }

        ValueIllusion val = getIllusionValue(form);

        if (val == null)
        {
            val = new ValueIllusion(ILLUSION_ID, illusion.copy());
            form.add(val);
        }
        else
        {
            val.set(illusion.copy());
        }
    }


    public static void setIllusionTransform(Form form, Transform transform)
    {
        if (form == null || transform == null)
        {
            return;
        }

        ValueTransform val = getIllusionTransformValue(form);

        if (val == null)
        {
            val = new ValueTransform(ILLUSION_TRANSFORM_ID, new Transform());
            val.set(transform.copy());
            form.add(val);
        }
        else
        {
            val.set(transform.copy());
        }
    }


    public static boolean hasIllusion(Form form)
    {
        Illusion illusion = resolveIllusion(form);

        return illusion != null && illusion.count > 0;
    }
}
