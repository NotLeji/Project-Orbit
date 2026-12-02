package mchorse.bbs_mod.lipsync.bake;

import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.lipsync.phonemes.Viseme;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Evaluates a form's dedicated {@code lipsync} viseme track into a non-destructive mouth pose
 * overlay or texture override at render time without modifying main {@code pose} or {@code texture} tracks.
 */
public class LipSyncEvaluator
{
    private static final long CACHE_TTL_MS = 1000L;
    private static final PoseTransform REST = new PoseTransform();

    private static final Map<String, CachedEntry<PoseLibrary>> POSE_CACHE = new HashMap<>();
    private static final Map<Link, CachedEntry<TextureLibrary>> TEXTURE_CACHE = new HashMap<>();


    /**
     * Clears cached mouth pose and texture libraries after sidecar profile edits.
     */
    public static synchronized void invalidateCache()
    {
        POSE_CACHE.clear();
        TEXTURE_CACHE.clear();
    }


    /**
     * Returns the {@code lipsync} property owned by {@code form}, or {@code null} if unsupported.
     */
    public static ValueString property(Form form)
    {
        if (form instanceof ModelForm modelForm)
        {
            return modelForm.lipsync;
        }

        if (form instanceof BillboardForm billboardForm)
        {
            return billboardForm.lipsync;
        }

        if (form instanceof ExtrudedForm extrudedForm)
        {
            return extrudedForm.lipsync;
        }

        return null;
    }


    /**
     * Resolves an optional lip-sync mouth pose overlay for {@code form}, supporting Smooth/Linear
     * blending between adjacent viseme keyframes and inheritance from a parent actor's {@code lipsync} track.
     */
    public static Pose resolvePose(ModelForm form)
    {
        if (form == null)
        {
            return null;
        }

        String modelId = form.model.get();

        if (modelId == null || modelId.isEmpty())
        {
            return null;
        }

        PoseLibrary library = cachedPoseLibrary(modelId);

        if (library == null || !library.isUsable())
        {
            return null;
        }

        ActiveState state = resolveActiveState(form, false);

        if (state == null)
        {
            return null;
        }

        Pose from = library.value(state.current());

        if (from == null)
        {
            return null;
        }

        if (state.next() != null && state.next() != state.current() && state.blend() > 0F)
        {
            Pose to = library.value(state.next());

            if (to != null)
            {
                return blendPoses(from, to, state.blend());
            }
        }

        return from;
    }


    /**
     * Resolves an optional viseme texture override for {@code form}; returns {@code baseTexture}
     * unchanged when lip sync is inactive or the form has no usable texture mouth rig.
     */
    public static Link resolveTexture(Form form, Link baseTexture)
    {
        if (form == null || baseTexture == null)
        {
            return baseTexture;
        }

        ActiveState state = resolveActiveState(form, true);

        if (state == null)
        {
            return baseTexture;
        }

        TextureLibrary library = cachedTextureLibrary(baseTexture);

        if (library == null || !library.isUsable())
        {
            return baseTexture;
        }

        Link resolved = library.value(state.current());

        return resolved == null ? baseTexture : resolved;
    }


    /**
     * Linearly blends two mouth poses across the union of their bone transforms.
     */
    public static Pose blendPoses(Pose a, Pose b, float factor)
    {
        float clamped = Math.max(0F, Math.min(1F, factor));

        if (clamped <= 0F)
        {
            return a.copy();
        }

        if (clamped >= 1F)
        {
            return b.copy();
        }

        Pose out = new Pose();
        Set<String> bones = new HashSet<>();

        bones.addAll(a.transforms.keySet());
        bones.addAll(b.transforms.keySet());

        for (String bone : bones)
        {
            PoseTransform at = a.get(bone);
            PoseTransform bt = b.get(bone);
            PoseTransform from = at == null ? REST : at;
            PoseTransform to = bt == null ? REST : bt;

            out.getOrCreate(bone).lerp(from, from, to, to, Interpolations.LINEAR, clamped);
        }

        return out;
    }


    private static ActiveState resolveActiveState(Form form, boolean textureMode)
    {
        ActiveState own = ownActiveState(form);

        if (own != null)
        {
            return own;
        }

        /* Allow a parent actor's lipsync track to drive a nested mouth body part when the parent has no rig itself. */
        Form parent = parentForm(form);

        while (parent != null)
        {
            ActiveState inherited = ownActiveState(parent);

            if (inherited != null && !hasOwnUsableRig(parent, textureMode))
            {
                return inherited;
            }

            parent = parentForm(parent);
        }

        return null;
    }


    private static ActiveState ownActiveState(Form form)
    {
        ValueString prop = property(form);

        if (prop == null)
        {
            return null;
        }

        String raw = prop.get();

        if (raw == null || raw.isBlank())
        {
            return null;
        }

        Viseme current = Viseme.byId(raw.trim());

        if (current == null)
        {
            return null;
        }

        Viseme next = form.lipsyncNext == null || form.lipsyncNext.isBlank() ? null : Viseme.byId(form.lipsyncNext.trim());

        return new ActiveState(current, next, form.lipsyncBlend);
    }


    private static boolean hasOwnUsableRig(Form form, boolean textureMode)
    {
        if (!textureMode && form instanceof ModelForm modelForm)
        {
            PoseLibrary library = cachedPoseLibrary(modelForm.model.get());

            return library != null && library.isUsable();
        }

        if (textureMode)
        {
            Link closed = TextureLibrary.closedTexture(form);

            if (closed != null)
            {
                TextureLibrary library = cachedTextureLibrary(closed);

                return library != null && library.isUsable();
            }
        }

        return false;
    }


    private static Form parentForm(Form form)
    {
        BaseValue parent = form.getParent();

        while (parent != null)
        {
            if (parent instanceof Form parentForm && parentForm != form)
            {
                return parentForm;
            }

            if (parent instanceof BodyPart bodyPart)
            {
                parent = bodyPart.getParent();

                continue;
            }

            parent = parent.getParent();
        }

        return null;
    }


    private static synchronized PoseLibrary cachedPoseLibrary(String modelId)
    {
        if (modelId == null || modelId.isEmpty())
        {
            return null;
        }

        long now = System.currentTimeMillis();
        CachedEntry<PoseLibrary> cached = POSE_CACHE.get(modelId);

        if (cached != null && (now - cached.loadedAt()) < CACHE_TTL_MS)
        {
            return cached.value();
        }

        PoseLibrary fresh = PoseLibrary.of(modelId);

        POSE_CACHE.put(modelId, new CachedEntry<>(fresh, now));

        return fresh;
    }


    private static synchronized TextureLibrary cachedTextureLibrary(Link closed)
    {
        if (closed == null)
        {
            return null;
        }

        long now = System.currentTimeMillis();
        CachedEntry<TextureLibrary> cached = TEXTURE_CACHE.get(closed);

        if (cached != null && (now - cached.loadedAt()) < CACHE_TTL_MS)
        {
            return cached.value();
        }

        TextureLibrary fresh = TextureLibrary.of(closed);

        TEXTURE_CACHE.put(closed, new CachedEntry<>(fresh, now));

        return fresh;
    }


    private record ActiveState(Viseme current, Viseme next, float blend)
    {}


    private record CachedEntry<T>(T value, long loadedAt)
    {}
}
