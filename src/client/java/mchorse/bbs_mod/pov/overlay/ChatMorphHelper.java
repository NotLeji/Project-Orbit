package mchorse.bbs_mod.pov.overlay;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Resolves replay and morph actor names for Brigadier chat command suggestions and formatting.
 */
public class ChatMorphHelper
{
    /**
     * Collects distinct display/actor names from all enabled replays in {@code film}.
     */
    public static List<String> collectActorNames(Film film)
    {
        Set<String> names = new LinkedHashSet<>();

        if (film != null)
        {
            for (Replay replay : film.replays.getList())
            {
                if (!replay.enabled.get())
                {
                    continue;
                }

                String name = resolveActorName(replay);

                if (!name.isEmpty())
                {
                    names.add(name);
                }
            }
        }

        return new ArrayList<>(names);
    }


    /**
     * Resolves a clean actor/morph name for {@code replay}, prioritizing {@code nameTag},
     * then {@code label}, then morph form display name.
     */
    public static String resolveActorName(Replay replay)
    {
        if (replay == null)
        {
            return "";
        }

        String tag = replay.nameTag.get();

        if (tag != null && !tag.isEmpty())
        {
            return tag;
        }

        String label = replay.label.get();

        if (label != null && !label.isEmpty())
        {
            return label;
        }

        Form form = replay.form.get();

        if (form instanceof ModelForm modelForm)
        {
            return modelForm.model.get();
        }

        if (form instanceof MobForm mobForm)
        {
            return mobForm.mobID.get();
        }

        return form != null ? form.getDisplayName() : "";
    }


    /**
     * Substitutes {@code @p} / {@code @s} selectors with {@code selfName} when non-empty.
     */
    public static String substituteSelfTarget(String message, String selfName)
    {
        if (message == null || selfName == null || selfName.isEmpty())
        {
            return message == null ? "" : message;
        }

        return message.replace("@s", selfName);
    }


    /**
     * Replaces occurrences of {@code playerName} with {@code actorName} when both are non-empty.
     */
    public static String replacePlayerName(String message, String playerName, String actorName)
    {
        if (message == null || message.isEmpty() || playerName == null || playerName.isEmpty() || actorName == null || actorName.isEmpty() || playerName.equals(actorName))
        {
            return message == null ? "" : message;
        }

        return message.replace(playerName, actorName);
    }
}
