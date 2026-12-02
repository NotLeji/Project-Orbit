package mchorse.bbs_mod.film.replays.tracks.behaviours;

import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.tracks.TrackBehaviour;
import mchorse.bbs_mod.film.replays.tracks.TrackBlend;
import mchorse.bbs_mod.film.replays.tracks.TrackContext;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;

/**
 * A plain form property: the track drives the property's runtime value, which is what the form
 * reports while something is animating it. Off the end of the track the runtime value is dropped
 * and the property shows its own again.
 */
public class PropertyTrack implements TrackBehaviour
{
    @Override
    public void apply(TrackContext context, TrackId track, KeyframeChannel channel, float tick, float blend)
    {
        BaseValueBasic property = FormUtils.getProperty(context.root(), track.toKey());

        if (property == null)
        {
            return;
        }

        KeyframeSegment segment = channel.find(tick);

        if (segment != null)
        {
            property.setRuntimeValue(TrackBlend.value(channel, property.get(), segment, blend));
            updateLipSyncBlend(track, property, segment);
        }
        else if (blend >= 1F)
        {
            property.setRuntimeValue(null);
            clearLipSyncBlend(track, property);
        }
    }

    @Override
    public void reset(Form root, TrackId track)
    {
        BaseValueBasic property = FormUtils.getProperty(root, track.toKey());

        /* A track whose path no longer resolves on this form (a removed body part, or a state authored
         * against another form) is skipped, not thrown on. */
        if (property != null)
        {
            property.setRuntimeValue(null);
            clearLipSyncBlend(track, property);
        }
    }

    private static void updateLipSyncBlend(TrackId track, BaseValueBasic property, KeyframeSegment segment)
    {
        if (!FormProperties.LIPSYNC_PROPERTY.equals(track.subject()) || !(property.getParent() instanceof Form form))
        {
            return;
        }

        if (segment.isSame() || segment.a == null || segment.b == null)
        {
            form.lipsyncNext = "";
            form.lipsyncBlend = 0F;

            return;
        }

        float factor = (float) segment.a.getInterpolation().interpolate(0D, 1D, segment.x);

        form.lipsyncNext = segment.b.getValue() == null ? "" : String.valueOf(segment.b.getValue());
        form.lipsyncBlend = Math.max(0F, Math.min(1F, factor));
    }

    private static void clearLipSyncBlend(TrackId track, BaseValueBasic property)
    {
        if (FormProperties.LIPSYNC_PROPERTY.equals(track.subject()) && property.getParent() instanceof Form form)
        {
            form.lipsyncNext = "";
            form.lipsyncBlend = 0F;
        }
    }
}
