package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.data.migration.FormStableIds;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.actions.types.DamageActionClip;
import mchorse.bbs_mod.camera.data.Point;
import org.joml.Vector3d;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.lights.LightForm;
import mchorse.bbs_mod.lezylight.LightRegistry;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.categories.CategoryPath;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.factory.MapFactory;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.entity.LivingEntity;

import java.util.List;

public class Character extends ValueGroup
{
    public final ValueForm form = new ValueForm("form");
    public final CharacterKeyframes keyframes = new CharacterKeyframes("keyframes");
    public final FormProperties properties = new FormProperties("properties");
    public final Clips actions;
    public final RecordedPovActions povActions = new RecordedPovActions();

    public final ValueBoolean enabled = new ValueBoolean("enabled", true);
    public final ValueBoolean processCpu = new ValueBoolean("process_cpu", false);
    /**
     * Path of the folder this replay sits in for the replay list, {@code "Crowd/Guards"};
     * empty is the root. See {@link CategoryPath} for why the path itself is the address.
     */
    public final ValueString category = new ValueString("category", "");
    public final ValueString label = new ValueString("label", "");
    public final ValueString nameTag = new ValueString("name_tag", "");
    public final ValueBoolean shadow = new ValueBoolean("shadow", true);
    public final ValueFloat shadowSize = new ValueFloat("shadow_size", 0.5F);
    /** When enabled, the shadow follows the form's perceived position (anchor/transform motion). */
    public final ValueBoolean shadowFollow = new ValueBoolean("shadow_follow", false);
    /** Extra world-space offset added to the followed shadow position (corrects a model's shifted floor level). */
    public final ValuePoint shadowOffset = new ValuePoint("shadow_offset", new Point(0, 0, 0));
    public final ValueInt looping = new ValueInt("looping", 0);

    /* What the last client action pass ran for. The editor calls this every tick even while the
     * cursor stands still, and replaying the same tick's actions 20 times a second (a hurt sound,
     * a hurt flash) is not what an action means. Runtime only, never saved. */
    private transient int lastClientActionTick = Integer.MIN_VALUE;
    private transient IEntity lastClientActionEntity;

    public final ValueBoolean actor = new ValueBoolean("actor", false);
    /** Whether the actor's body sweeps up items it walks over. What it takes is given back when the film stops. */
    public final ValueBoolean actorPickup = new ValueBoolean("actor_pickup", true);
    public final ValueBoolean fp = new ValueBoolean("fp", false);
    public final ValueBoolean povHandPhysics = new ValueBoolean("pov_hand_physics", false);
    public final ValueBoolean relative = new ValueBoolean("relative", false);
    public final ValuePoint relativeOffset = new ValuePoint("relativeOffset", new Point(0, 0, 0));

    public final ValueBoolean axesPreview = new ValueBoolean("axes_preview", false);
    public final ValueString axesPreviewBone = new ValueString("axes_preview_bone", "");

    public final ValueBoolean povEnabled = new ValueBoolean("bbs_pov_enabled", false);
    public final ValueBoolean povCameraShake = new ValueBoolean("bbs_pov_camera_shake", true);

    public Character(String id)
    {
        this(id, BBSMod.getFactoryActionClips());
    }


    public Character(String id, MapFactory<Clip, ClipFactoryData> actionFactory)
    {
        super(id);

        this.actions = new Clips("actions", actionFactory);

        this.add(this.form);
        this.add(this.keyframes);
        this.add(this.properties);
        this.add(this.actions);
        this.add(this.povActions);

        this.add(this.enabled);
        this.add(this.processCpu);
        this.add(this.category);
        this.add(this.label);
        this.add(this.nameTag);
        this.add(this.shadow);
        this.add(this.shadowSize);
        this.add(this.shadowFollow);
        this.add(this.shadowOffset);
        this.add(this.looping);

        this.add(this.actor);
        this.add(this.actorPickup);
        this.add(this.fp);
        this.add(this.povHandPhysics);
        this.add(this.relative);
        this.add(this.relativeOffset);

        this.add(this.axesPreview);
        this.add(this.axesPreviewBone);

        this.add(this.povEnabled);
        this.add(this.povCameraShake);

        this.add(new ValueBoolean("xavin_follow_enabled", false));
        this.add(new ValueInt("xavin_follow_target", -1));
        this.add(new ValueBoolean("xavin_follow_align", true));

        this.enabled.postCallback((value, flag) ->
        {
            if (!this.enabled.get())
            {
                clearLightFormTree(this.form.get());
            }
        });
    }


    private static void clearLightFormTree(Form form)
    {
        if (form == null)
        {
            return;
        }

        if (form instanceof LightForm lightForm)
        {
            LightRegistry.clearByFormId(lightForm.ensureVfxId());
        }

        for (BodyPart part : form.parts.getList())
        {
            clearLightFormTree(part.getForm());
        }
    }

    /**
     * Where this replay's own frame sits when it is {@link #relative}: its first keyframe plus the
     * authored offset. A relative replay is built around a fixed origin instead of around wherever
     * the camera happens to be, so every consumer that places it has to ask the same question — the
     * renderer, the bone matrices and the motion path all did it with their own copy of this sum.
     */
    public Vector3d getRelativeOrigin()
    {
        Point offset = this.relativeOffset.get();

        return new Vector3d(
            this.keyframes.x.interpolate(0F) + offset.x,
            this.keyframes.y.interpolate(0F) + offset.y,
            this.keyframes.z.interpolate(0F) + offset.z
        );
    }


    public static Vector3d applyRelativeOrigin(boolean relative, Vector3d origin, Vector3d out)
    {
        if (relative && origin != null)
        {
            out.add(origin);
        }

        return out;
    }


    public Vector3d applyRelativeOrigin(Vector3d out)
    {
        return this.relative.get() ? applyRelativeOrigin(true, this.getRelativeOrigin(), out) : out;
    }


    /**
     * Normalizes a user-supplied folder path; see {@link CategoryPath#normalize(String)}.
     */
    public static String normalizeCategory(String raw)
    {
        return CategoryPath.normalize(raw);
    }

    @Override
    public void fromData(BaseType data)
    {
        if (data.isMap())
        {
            FormStableIds.ensureReplay(data.asMap());
        }

        super.fromData(data);
    }

    public String getName()
    {
        String label = this.label.get();

        if (!label.isEmpty())
        {
            return label;
        }

        Form form = this.form.get();

        if (form == null)
        {
            return "-";
        }

        return form.getDisplayName();
    }

    public void shift(float tick)
    {
        this.keyframes.shift(tick);
        this.properties.shift(tick);
        this.actions.shift(tick);
        this.povActions.shift(tick);
    }

    /**
     * The tick of the replay's last keyframe over its own channels and every property track —
     * where its authored motion ends; {@code -1} when it has no keyframes at all.
     */
    public float getLastKeyframeTick()
    {
        float last = -1F;

        for (KeyframeChannel<?> channel : this.keyframes.getChannels())
        {
            last = Math.max(last, lastTick(channel));
        }

        for (KeyframeChannel<?> channel : this.properties.tracks.values())
        {
            last = Math.max(last, lastTick(channel));
        }

        return last;
    }

    private static float lastTick(KeyframeChannel<?> channel)
    {
        List<?> keyframes = channel.getKeyframes();

        return keyframes.isEmpty() ? -1F : ((Keyframe<?>) keyframes.get(keyframes.size() - 1)).getTick();
    }

    public void applyActions(LivingEntity actor, SuperFakePlayer fakePlayer, Project film, int tick)
    {
        this.applyActions(actor, fakePlayer, film, tick, false);
        this.applyActions(actor, fakePlayer, film, tick, true);
    }


    /**
     * Applies either non-damage action clips ({@code damagePass = false}) or {@link DamageActionClip}s
     * ({@code damagePass = true}) so attacks always run before fallback self-damage clips regardless of replay order.
     */
    public void applyActions(LivingEntity actor, SuperFakePlayer fakePlayer, Project film, int tick, boolean damagePass)
    {
        List<Clip> clips = this.actions.getClips(tick);

        for (Clip clip : clips)
        {
            if ((clip instanceof DamageActionClip) == damagePass)
            {
                ((ActionClip) clip).apply(actor, fakePlayer, film, this, tick);
            }
        }
    }

    public void applyClientActions(int tick, IEntity entity, Project film)
    {
        tick = this.getTick(tick);

        boolean sameTick = tick == this.lastClientActionTick && entity == this.lastClientActionEntity;

        if (!sameTick)
        {
            this.lastClientActionTick = tick;
            this.lastClientActionEntity = entity;
        }

        List<Clip> clips = this.actions.getClips(tick);

        for (Clip clip : clips)
        {
            if (clip instanceof ActionClip actionClip && actionClip.isClient())
            {
                if (actionClip.enabled.get())
                {
                    actionClip.applyClientRange(entity, film, this, tick);
                }

                if (!sameTick)
                {
                    actionClip.applyClient(entity, film, this, tick);
                }
            }
        }
    }

    public int getTick(int tick)
    {
        return this.looping.get() > 0 ? tick % this.looping.get() : tick;
    }


    public float getTick(float tick)
    {
        int loop = this.looping.get();

        if (loop <= 0)
        {
            return tick;
        }

        float wrapped = tick % loop;

        return wrapped < 0F ? wrapped + loop : wrapped;
    }
}
