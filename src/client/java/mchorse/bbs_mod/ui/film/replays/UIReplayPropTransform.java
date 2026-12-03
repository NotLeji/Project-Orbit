package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.pose.Transform;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/**
 * The gizmo target for a replay's own placement in the world &mdash; where the actor
 * stands and which way it faces &mdash; as opposed to a bone inside its form.
 *
 * <p>A replay has no {@link Transform}: its placement lives in the keyframe channels
 * {@code x/y/z} and {@code yaw/pitch/headYaw/bodyYaw}. This editor is the adapter
 * between the two. It holds a scratch transform for the gizmo to read and turns every
 * write back into keyframes at the playhead, which is what "the pose on the current
 * frame" means for a record.
 *
 * <p>The mapping, and why:
 * <ul>
 * <li>{@code translate} is the world position, one unit per block, so the drag needs no
 *     Jacobian of its own.</li>
 * <li>{@code rotate.y} is {@code -yaw} in radians, because the renderer places the whole
 *     actor with {@code rotateY(-bodyYaw)} &mdash; the sign has to match or the actor
 *     would turn against the ring.</li>
 * <li>{@code rotate.x} is {@code pitch}.</li>
 * <li>{@code rotate.z} stays zero and {@code scale} stays one: a record has neither roll
 *     nor size. {@link #MASK} keeps the handles that would drive them off the screen and
 *     out of the pick stencil entirely, rather than letting a gesture start and quietly
 *     go nowhere.</li>
 * </ul>
 *
 * <p>Turning the Y ring moves all three yaw channels by the same amount, keeping the
 * angles they were offset by when the gesture started. Only {@code bodyYaw} turns the
 * actor's matrix, but moving it alone leaves the head aimed where it was and wrings the
 * neck round; the whole-actor turn is also what {@code LOOK_AT} in
 * {@link ReplayBatchProcessor} does to a whole record.
 */
public class UIReplayPropTransform extends UIPropTransform
{
    /**
     * What a record can be driven by: the move bars, planes and screen cube, plus the
     * rotation rings for yaw (Y) and pitch (X). No scale, no roll ring, no trackball or
     * view ring &mdash; those all need a third rotational degree of freedom to land in.
     */
    public static final Gizmo.HandleMask MASK = Gizmo.HandleMask.of(
        EnumSet.of(Gizmo.Op.MOVE, Gizmo.Op.SCREEN, Gizmo.Op.ROTATE),
        EnumSet.of(Axis.X, Axis.Y)
    );

    /**
     * What a multi-replay group can be driven by: move bars, planes, screen cube, and the
     * vertical Y rotation ring (orbiting all selected replays around their shared centroid).
     */
    public static final Gizmo.HandleMask MULTI_MASK = Gizmo.HandleMask.of(
        EnumSet.of(Gizmo.Op.MOVE, Gizmo.Op.SCREEN, Gizmo.Op.ROTATE),
        EnumSet.of(Axis.Y)
    );

    private final Transform scratch = new Transform();

    private final List<ReplaySnapshot> multiTargets = new ArrayList<>();
    private final Vector3d startCentroid = new Vector3d();

    private Replay replay;
    private IEntity entity;
    private float tick;

    /** Angles the head and body were offset from {@code yaw} when the record was loaded,
     *  kept across a turn so the actor rotates as one piece. */
    private double headYawOffset;
    private double bodyYawOffset;

    public UIReplayPropTransform()
    {
        /* One undo entry per gesture rather than per written channel: every write is
         * bracketed on the affected replay keyframes (producing a single mergeable
         * CompoundUndo in multi-select without serializing untouched replays), and the
         * gesture's end closes the block so consecutive drags stay separately undoable.
         * This is also what tells UIFilmUndoHandler to sync the change to the server. */
        this.callbacks(
            () -> this.notifyPre(0),
            this::notifyPost,
            () -> this.notifyPre(IValueListener.FLAG_UNMERGEABLE)
        );

        this.setVisible(false);
    }

    private void notifyPre(int flag)
    {
        if (this.isMultiMode())
        {
            for (ReplaySnapshot target : this.multiTargets)
            {
                target.replay.keyframes.preNotify(flag);
            }
        }
        else if (this.replay != null)
        {
            this.replay.keyframes.preNotify(flag);
        }
    }


    private void notifyPost()
    {
        if (this.isMultiMode())
        {
            for (ReplaySnapshot target : this.multiTargets)
            {
                target.replay.keyframes.postNotify();
            }
        }
        else if (this.replay != null)
        {
            this.replay.keyframes.postNotify();
        }
    }


    public boolean isMultiMode()
    {
        return this.multiTargets.size() >= 2;
    }


    public Replay getReplay()
    {
        return this.replay;
    }


    /**
     * Synchronizes this transform from either a multi-replay selection (placing the gizmo at
     * the group centroid) or a single replay when fewer than two live replays are selected.
     */
    public void syncFromReplays(List<Replay> selected, Map<String, IEntity> entities, Replay primaryReplay, IEntity primaryEntity, float tick)
    {
        if (this.isEditing())
        {
            return;
        }

        this.multiTargets.clear();

        if (selected != null && selected.size() >= 2 && entities != null)
        {
            List<Vector3d> positions = new ArrayList<>();

            for (Replay item : selected)
            {
                IEntity itemEntity = entities.get(item.getId());

                if (itemEntity == null || !item.enabled.get())
                {
                    continue;
                }

                this.multiTargets.add(new ReplaySnapshot(
                    item,
                    itemEntity,
                    itemEntity.getX(),
                    itemEntity.getY(),
                    itemEntity.getZ(),
                    itemEntity.getYaw(),
                    itemEntity.getHeadYaw(),
                    itemEntity.getBodyYaw()
                ));
                positions.add(new Vector3d(itemEntity.getX(), itemEntity.getY(), itemEntity.getZ()));
            }

            if (this.multiTargets.size() >= 2)
            {
                this.replay = primaryReplay;
                this.entity = primaryEntity;
                this.tick = tick;
                this.startCentroid.set(ReplayMultiTransform.computeCentroid(positions));

                this.scratch.rotationMode = Transform.RotationMode.EULER;
                this.scratch.translate.set((float) this.startCentroid.x, (float) this.startCentroid.y, (float) this.startCentroid.z);
                this.scratch.rotate.set(0F, 0F, 0F);
                this.scratch.scale.set(1F, 1F, 1F);

                this.setTransform(this.scratch);

                return;
            }

            this.multiTargets.clear();
        }

        this.syncFromReplay(primaryReplay, primaryEntity, tick);
    }

    /**
     * Load the record's placement at the playhead into the scratch transform, ready for a
     * gesture. Read from the live entity rather than the channels: that is where the actor
     * is actually drawn (and so where the gizmo sits), it already accounts for looping and
     * for a channel that has no keyframes at all, and it is the only reading that cannot
     * drift from the picture.
     */
    public void syncFromReplay(Replay replay, IEntity entity, float tick)
    {
        /* A running gesture owns these values: it rebuilds them every frame from the pose it
         * grabbed at. Re-reading the entity here would fight it — the film re-resolves the
         * gizmo target on every frame, so this is the common path, not an edge case. */
        if (this.isEditing())
        {
            return;
        }

        this.replay = replay;
        this.entity = entity;
        this.tick = tick;

        if (replay == null || entity == null)
        {
            this.setTransform(null);

            return;
        }

        double yaw = entity.getYaw();

        this.headYawOffset = entity.getHeadYaw() - yaw;
        this.bodyYawOffset = entity.getBodyYaw() - yaw;

        this.scratch.rotationMode = Transform.RotationMode.EULER;
        this.scratch.translate.set((float) entity.getX(), (float) entity.getY(), (float) entity.getZ());
        this.scratch.rotate.set(MathUtils.toRad(entity.getPitch()), MathUtils.toRad((float) -yaw), 0F);
        this.scratch.scale.set(1F, 1F, 1F);

        this.setTransform(this.scratch);
    }

    /*
     * Why every write also pushes its value straight onto the live entity:
     *
     * a bone's edit is re-applied to the form on EVERY rendered frame (the render pass calls
     * replay.properties.applyProperties), so its gizmo tracks the cursor exactly. A record's
     * placement isn't: the entity only reads its channels back in updateEntities, which runs
     * on the client tick — 20 times a second. Writing the keyframe alone therefore leaves the
     * actor, and the gizmo drawn on it, stepping along at 20 Hz behind a cursor moving at the
     * frame rate, which reads as the whole drag being choppy.
     *
     * So the derived state is refreshed at the same moment the source of truth changes. The
     * next tick recomputes exactly these values from the very keyframes just written, so this
     * only moves the update earlier — it is not a second, competing source of position.
     * Deliberately not ReplayKeyframes#apply: that would re-interpolate thirty-odd channels
     * and rebuild fourteen equipment stacks per frame to restate what is already in hand.
     */

    /** The tick a write lands on. Looping replays read their channels through
     *  {@link Replay#getTick(int)}, so a write has to go to the same place playback
     *  will look, not to the raw playhead. */
    private float writeTick()
    {
        int whole = (int) this.tick;

        return this.replay.getTick(whole) + (this.tick - whole);
    }

    @Override
    public boolean isRotationChannelOnly()
    {
        return true;
    }

    /**
     * Name the record in the drag readout. This editor draws nothing of its own — the chip
     * row that names a bone drag's operation and axis lives in the editor's render, which
     * never runs here — so the readout floating over the gizmo is the only place that can
     * say which of the two things under the cursor is being moved.
     */
    @Override
    public String readoutPrefix()
    {
        if (this.isMultiMode())
        {
            return this.multiTargets.size() + " replays: ";
        }

        return this.replay == null ? null : this.replay.getName() + ": ";
    }

    @Override
    public void setT(Axis axis, double x, double y, double z)
    {
        if (this.isMultiMode())
        {
            this.setMultiT(x, y, z);

            return;
        }

        if (this.replay == null)
        {
            return;
        }

        this.preCallback();

        this.scratch.translate.set((float) x, (float) y, (float) z);

        float tick = this.writeTick();
        ReplayKeyframes keyframes = this.replay.keyframes;

        /* All three, even for a single-axis drag: a position half-keyed at this tick would
         * read one axis from here and the other two from whatever the neighbouring
         * keyframes interpolate to, which is not the place the user just dropped the actor.
         * The existing "Move replay here" and player-teleport insertions do the same. */
        keyframes.x.insert(tick, x);
        keyframes.y.insert(tick, y);
        keyframes.z.insert(tick, z);

        if (this.entity != null)
        {
            this.entity.setPosition(x, y, z);
            this.entity.setPrevX(x);
            this.entity.setPrevY(y);
            this.entity.setPrevZ(z);
        }

        this.postCallback();
    }


    private void setMultiT(double x, double y, double z)
    {
        this.preCallback();

        this.scratch.translate.set((float) x, (float) y, (float) z);

        double dx = x - this.startCentroid.x;
        double dy = y - this.startCentroid.y;
        double dz = z - this.startCentroid.z;

        for (ReplaySnapshot target : this.multiTargets)
        {
            double nx = target.x + dx;
            double ny = target.y + dy;
            double nz = target.z + dz;
            float tick = ReplayMultiTransform.writeTick(target.replay, this.tick);
            ReplayKeyframes keyframes = target.replay.keyframes;

            keyframes.x.insert(tick, nx);
            keyframes.y.insert(tick, ny);
            keyframes.z.insert(tick, nz);

            target.entity.setPosition(nx, ny, nz);
            target.entity.setPrevX(nx);
            target.entity.setPrevY(ny);
            target.entity.setPrevZ(nz);
        }

        this.postCallback();
    }


    @Override
    public void setS(Axis axis, double x, double y, double z)
    {
        /* A record has no size. */
    }

    @Override
    public void setR(Axis axis, double x, double y, double z)
    {
        if (this.isMultiMode())
        {
            this.setMultiR(y);

            return;
        }

        if (this.replay == null)
        {
            return;
        }

        this.preCallback();

        /* Roll is dropped rather than stored: the rings that could produce one are masked
         * off, but the hotkey walk and typed input still hand over a full euler triple. */
        this.scratch.rotate.set(MathUtils.toRad((float) x), MathUtils.toRad((float) y), 0F);

        float tick = this.writeTick();
        ReplayKeyframes keyframes = this.replay.keyframes;
        double yaw = -y;

        keyframes.yaw.insert(tick, yaw);
        keyframes.headYaw.insert(tick, yaw + this.headYawOffset);
        keyframes.bodyYaw.insert(tick, yaw + this.bodyYawOffset);
        keyframes.pitch.insert(tick, x);

        if (this.entity != null)
        {
            this.entity.setYaw((float) yaw);
            this.entity.setHeadYaw((float) (yaw + this.headYawOffset));
            this.entity.setBodyYaw((float) (yaw + this.bodyYawOffset));
            this.entity.setPitch((float) x);
            this.entity.setPrevYaw((float) yaw);
            this.entity.setPrevHeadYaw((float) (yaw + this.headYawOffset));
            this.entity.setPrevBodyYaw((float) (yaw + this.bodyYawOffset));
            this.entity.setPrevPitch((float) x);
        }

        this.postCallback();
    }


    private void setMultiR(double y)
    {
        this.preCallback();

        this.scratch.rotate.set(0F, MathUtils.toRad((float) y), 0F);

        double deltaYaw = -y;

        for (ReplaySnapshot target : this.multiTargets)
        {
            Vector3d rotated = ReplayMultiTransform.rotateAroundPivot(
                new Vector3d(target.x, target.y, target.z),
                this.startCentroid,
                deltaYaw
            );
            float tick = ReplayMultiTransform.writeTick(target.replay, this.tick);
            ReplayKeyframes keyframes = target.replay.keyframes;
            double yaw = target.yaw + deltaYaw;
            double headYaw = target.headYaw + deltaYaw;
            double bodyYaw = target.bodyYaw + deltaYaw;

            keyframes.x.insert(tick, rotated.x);
            keyframes.y.insert(tick, rotated.y);
            keyframes.z.insert(tick, rotated.z);
            keyframes.yaw.insert(tick, yaw);
            keyframes.headYaw.insert(tick, headYaw);
            keyframes.bodyYaw.insert(tick, bodyYaw);

            target.entity.setPosition(rotated.x, rotated.y, rotated.z);
            target.entity.setPrevX(rotated.x);
            target.entity.setPrevY(rotated.y);
            target.entity.setPrevZ(rotated.z);
            target.entity.setYaw((float) yaw);
            target.entity.setHeadYaw((float) headYaw);
            target.entity.setBodyYaw((float) bodyYaw);
            target.entity.setPrevYaw((float) yaw);
            target.entity.setPrevHeadYaw((float) headYaw);
            target.entity.setPrevBodyYaw((float) bodyYaw);
        }

        this.postCallback();
    }


    private record ReplaySnapshot(
        Replay replay,
        IEntity entity,
        double x,
        double y,
        double z,
        double yaw,
        double headYaw,
        double bodyYaw
    )
    {}
}
