package mchorse.bbs_mod.physics.client.scene;

import com.github.stephengold.joltjni.Quat;
import com.github.stephengold.joltjni.RVec3;
import mchorse.bbs_mod.physics.engine.PhysicsMath;
import mchorse.bbs_mod.utils.MathUtils;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Shared frame conversions between BBS animation matrices, Jolt scene poses, and recorded caches.
 */
final class SceneMath
{
    /**
     * Converts a local {@code entryMatrix} under {@code actorWorld} into scene-origin coordinates
     * and rotation ready for Jolt.
     */
    static void toScenePose(Matrix4f actorWorld, Matrix4f entryMatrix, ProjectScene scene, Matrix4f worldScratch, Vector3f posScratch, Quaternionf rotScratch, RVec3 outPos, Quat outRot)
    {
        worldScratch.set(actorWorld).mul(entryMatrix);
        worldScratch.getTranslation(posScratch);
        worldScratch.getUnnormalizedRotation(rotScratch);

        outPos.set(
            posScratch.x - scene.getOriginX(),
            posScratch.y - scene.getOriginY(),
            posScratch.z - scene.getOriginZ());
        outRot.set(rotScratch.x, rotScratch.y, rotScratch.z, rotScratch.w);
    }


    /**
     * Converts a simulated bone body's Jolt pose back into the model's Y180-flipped pivot frame.
     */
    static void toBonePivotFrame(ProjectScene scene, RVec3 pos, Quat rot, Matrix4f baseInverse, Matrix4f poseScratch, Vector3f outPos, Quaternionf outRot)
    {
        outRot.set(rot.getX(), rot.getY(), rot.getZ(), rot.getW());
        poseScratch.translationRotate(
            (float) (pos.xx() + scene.getOriginX()),
            (float) (pos.yy() + scene.getOriginY()),
            (float) (pos.zz() + scene.getOriginZ()),
            outRot);

        /* The body follows the bone's cache frame, which carries the cubic flip on its right;
         * multiplying Ry(pi) undoes it and baseInverse peels the actor and form off the left. */
        poseScratch.rotateY(MathUtils.PI);
        baseInverse.mul(poseScratch, poseScratch);

        poseScratch.getTranslation(outPos);
        poseScratch.getUnnormalizedRotation(outRot);
    }


    /** Whether all seven translation and orientation components of a Jolt pose are finite. */
    static boolean isPoseFinite(RVec3 pos, Quat rot)
    {
        return PhysicsMath.finite(pos.xx()) && PhysicsMath.finite(pos.yy()) && PhysicsMath.finite(pos.zz())
            && PhysicsMath.finite(rot.getX()) && PhysicsMath.finite(rot.getY())
            && PhysicsMath.finite(rot.getZ()) && PhysicsMath.finite(rot.getW());
    }


    /** Converts a point in scene coordinates into the owning form's local frame. */
    static void toFormPoint(ProjectScene scene, Matrix4f formWorldInverse, float x, float y, float z, Vector3f out)
    {
        out.set(
            (float) (x + scene.getOriginX()),
            (float) (y + scene.getOriginY()),
            (float) (z + scene.getOriginZ()));
        formWorldInverse.transformPosition(out);
    }


    private SceneMath()
    {}
}
