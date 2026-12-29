package mchorse.bbs_mod.vfx.physics;

import mchorse.bbs_mod.vfx.forms.BeamForm;
import mchorse.bbs_mod.vfx.forms.DestructionBoxForm;
import mchorse.bbs_mod.vfx.forms.DomeForm;
import mchorse.bbs_mod.vfx.forms.ExplosionForm;
import mchorse.bbs_mod.vfx.forms.WindForm;
import org.joml.Vector3f;

/**
 * Pure-Java deterministic spatial force and impulse evaluator for Issue #117.
 * Translates active VFX forms (DestructionBox, Explosion, Wind, Beam, Dome) into
 * velocity deltas sampled in scene coordinates.
 */
public final class VfxPhysicsField
{
    private static final float MIN_DIST = 1e-4F;


    /**
     * Evaluates a {@link DestructionBoxForm} (or {@link ExplosionForm}) blast + shockwave field.
     */
    public static boolean sampleDestruction(
        DestructionBoxForm form,
        float originX, float originY, float originZ,
        float prevDestruction, float currDestruction, float dt,
        float px, float py, float pz, Vector3f out
    )
    {
        if (form == null || !form.affectPhysics.get())
        {
            return false;
        }

        float scale = form.physicsForceScale.get();

        if (!(scale > 0F) || currDestruction <= 0F)
        {
            return false;
        }

        float epiX = originX + form.pointX.get();
        float epiY = originY + form.pointY.get();
        float epiZ = originZ + form.pointZ.get();
        boolean onset = prevDestruction <= 0F && currDestruction > 0F;

        if (form instanceof ExplosionForm explosion)
        {
            return sampleExplosion(explosion, epiX, epiY, epiZ, onset, currDestruction, dt, scale, px, py, pz, out);
        }

        if (!onset)
        {
            return false;
        }

        float radius = Math.max(1F, form.physExplosionRadius.get());
        float strength = form.effectiveExplosionStrength();

        if (strength <= 0F)
        {
            strength = Math.max(form.radialStrength.get(), form.dirStrength.get()) * 3F;
        }

        if (form.pointMode.get() && form.pointStrength.get() > 0F)
        {
            strength = Math.max(strength, form.pointStrength.get() * 3F);
        }

        if (strength <= 0F)
        {
            return false;
        }

        float dx = px - epiX;
        float dy = py - epiY;
        float dz = pz - epiZ;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (dist >= radius)
        {
            return false;
        }

        float falloff = 1F - dist / radius;
        float mag = strength * falloff * falloff * scale;

        if (form.pointMode.get() && !form.pointAway.get())
        {
            mag = -mag;
        }

        float dirCone = form.physExplosionCone.get();

        if (dirCone > 0F || (form.dirStrength.get() > 0F && form.radialStrength.get() <= 0F && form.effectiveExplosionStrength() <= 0F))
        {
            float[] dir = dirFromYawPitch(form.dirYaw.get(), form.dirPitch.get());
            float rx = dist > MIN_DIST ? dx / dist : 0F;
            float ry = dist > MIN_DIST ? dy / dist : 1F;
            float rz = dist > MIN_DIST ? dz / dist : 0F;
            float blend = form.dirStrength.get() > 0F && form.radialStrength.get() <= 0F && form.effectiveExplosionStrength() <= 0F ? 1F : dirCone;
            float vx = rx * (1F - blend) + dir[0] * blend;
            float vy = ry * (1F - blend) + dir[1] * blend;
            float vz = rz * (1F - blend) + dir[2] * blend;
            float vLen = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);

            if (vLen > MIN_DIST)
            {
                out.set(vx / vLen * mag, vy / vLen * mag, vz / vLen * mag);
            }
            else
            {
                out.set(0F, mag, 0F);
            }

            return true;
        }

        if (dist < MIN_DIST)
        {
            out.set(0F, mag, 0F);
            return true;
        }

        out.set(dx / dist * mag, dy / dist * mag, dz / dist * mag);

        return true;
    }


    private static boolean sampleExplosion(
        ExplosionForm explosion,
        float epiX, float epiY, float epiZ,
        boolean onset, float currDestruction, float dt, float scale,
        float px, float py, float pz, Vector3f out
    )
    {
        float dx = px - epiX;
        float dy = py - epiY;
        float dz = pz - epiZ;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float rx = dist > MIN_DIST ? dx / dist : 0F;
        float ry = dist > MIN_DIST ? dy / dist : 1F;
        float rz = dist > MIN_DIST ? dz / dist : 0F;
        float vx = 0F;
        float vy = 0F;
        float vz = 0F;
        boolean hit = false;

        if (onset)
        {
            float blastRadius = Math.max(1F, explosion.physExplosionRadius.get());
            float blastStrength = explosion.effectiveExplosionStrength();

            if (blastStrength > 0F && dist < blastRadius)
            {
                float falloff = 1F - dist / blastRadius;
                float mag = blastStrength * falloff * falloff * scale;
                float cone = explosion.physExplosionCone.get();
                float[] dir = dirFromYawPitch(explosion.dirYaw.get(), explosion.dirPitch.get());
                float bx = rx * (1F - cone) + dir[0] * cone;
                float by = ry * (1F - cone) + dir[1] * cone;
                float bz = rz * (1F - cone) + dir[2] * cone;
                float bLen = (float) Math.sqrt(bx * bx + by * by + bz * bz);

                if (bLen > MIN_DIST)
                {
                    vx += bx / bLen * mag;
                    vy += by / bLen * mag;
                    vz += bz / bLen * mag;
                }
                else
                {
                    vy += mag;
                }

                hit = true;
            }
        }

        float simTime = currDestruction * Math.max(0.5F, explosion.physDuration.get());
        float maxReach = Math.max(explosion.physExplosionRadius.get(), explosion.worldReach.get());

        if (dist < maxReach && dt > 0F)
        {
            float frontRadius = simTime * Math.max(1F, explosion.windFrontSpeed.get());
            float age = (frontRadius - dist) / Math.max(1F, explosion.windFrontSpeed.get());

            if (age >= 0F)
            {
                float wind = explosion.windStrength.get();
                float decay = Math.max(0.05F, explosion.windDecay.get());
                float hold = Math.max(0F, explosion.windHold.get());
                float push = wind * (float) Math.exp(-age / decay);

                if (hold > 0F && age < hold)
                {
                    push += wind * 0.35F * (1F - age / hold);
                }

                float suction = explosion.windSuction.get();

                if (suction > 0F && age > decay && age < decay + hold + 1.5F)
                {
                    float sEnv = (float) Math.sin(Math.min(1F, (age - decay) / Math.max(0.25F, hold + 1.5F)) * Math.PI);

                    push -= wind * suction * 0.35F * sEnv;
                }

                float dv = push * dt * scale;

                if (Math.abs(dv) > 1e-4F)
                {
                    vx += rx * dv;
                    vy += ry * dv;
                    vz += rz * dv;
                    hit = true;
                }
            }

            float ambX = explosion.windAmbientX() * dt * scale;
            float ambZ = explosion.windAmbientZ() * dt * scale;

            if (Math.abs(ambX) > 1e-4F || Math.abs(ambZ) > 1e-4F)
            {
                vx += ambX;
                vz += ambZ;
                hit = true;
            }
        }

        if (hit)
        {
            out.set(vx, vy, vz);
        }

        return hit;
    }


    /**
     * Evaluates a {@link WindForm} directional, storm, or tornado vortex field.
     */
    public static boolean sampleWind(
        WindForm form,
        float originX, float originY, float originZ,
        float simTime, float dt,
        float px, float py, float pz, Vector3f out
    )
    {
        if (form == null || !form.affectPhysics.get())
        {
            return false;
        }

        float scale = form.physicsForceScale.get();
        float opacity = form.opacity.get();
        float progress = form.progress.get();

        if (!(scale > 0F) || !(opacity > 0F) || !(progress > 0F) || !(dt > 0F))
        {
            return false;
        }

        float scanRadius = Math.max(1F, form.scanRadius.get());
        float centerX = originX;
        float centerY = originY;
        float centerZ = originZ;

        if (form.isVortex())
        {
            centerX += form.pointX.get();
            centerY += form.pointY.get();
            centerZ += form.pointZ.get();
        }

        float dx = px - centerX;
        float dy = py - centerY;
        float dz = pz - centerZ;
        float distSq = dx * dx + dy * dy + dz * dz;

        if (distSq >= scanRadius * scanRadius)
        {
            return false;
        }

        float dist = (float) Math.sqrt(distSq);
        float env = Math.max(0F, Math.min(1F, 1F - dist / scanRadius)) * opacity * scale * dt;

        if (form.isVortex())
        {
            float height = Math.max(1F, form.funnelHeight.get());

            if (dy < -1F || dy > height)
            {
                return false;
            }

            float hNorm = Math.max(0F, Math.min(1F, dy / height));
            float coreR = Math.max(0.5F, form.coreRadius.get()) * (1F + form.funnelFlare.get() * hNorm);
            float horizDist = (float) Math.sqrt(dx * dx + dz * dz);
            float radialEnv = Math.max(0F, Math.min(1F, 1F - horizDist / (coreR * 3F + scanRadius * 0.25F)));
            float rx = horizDist > MIN_DIST ? dx / horizDist : 0F;
            float rz = horizDist > MIN_DIST ? dz / horizDist : 0F;
            float tx = -rz;
            float tz = rx;
            float swirl = form.swirl.get() * radialEnv;
            float suction = form.suction.get() * (horizDist > coreR ? 1F : 0.25F) * radialEnv;
            float updraft = form.updraft.get() * Math.max(0F, 1F - horizDist / (coreR * 1.8F));

            out.set(
                (tx * swirl - rx * suction) * opacity * scale * dt,
                updraft * opacity * scale * dt,
                (tz * swirl - rz * suction) * opacity * scale * dt
            );

            return out.lengthSquared() > 1e-8F;
        }

        float rad = (float) Math.toRadians(form.angle.get());
        float dirX = (float) Math.cos(rad);
        float dirZ = (float) Math.sin(rad);
        float baseStrength = form.strength.get();
        float lift = 0F;

        if (form.isStorm())
        {
            float gust = 0.7F + 0.6F * (float) Math.sin(simTime * 3.1F + px * 0.17F + pz * 0.23F);

            baseStrength *= Math.max(0.2F, gust);
            lift = baseStrength * 0.15F;
        }

        out.set(dirX * baseStrength * env, lift * env, dirZ * baseStrength * env);

        return out.lengthSquared() > 1e-8F;
    }


    /**
     * Evaluates a {@link BeamForm} impact blast at {@code impactAt} and active column push.
     */
    public static boolean sampleBeam(
        BeamForm form,
        float originX, float originY, float originZ,
        float prevProgress, float currProgress, float dt,
        float px, float py, float pz, Vector3f out
    )
    {
        if (form == null || !form.affectPhysics.get())
        {
            return false;
        }

        float scale = form.physicsForceScale.get();
        float opacity = form.opacity.get();

        if (!(scale > 0F) || !(opacity > 0F))
        {
            return false;
        }

        float impactAt = form.impactAt.get();

        if (currProgress < impactAt)
        {
            return false;
        }

        float dx = px - originX;
        float dy = py - originY;
        float dz = pz - originZ;
        float horizDist = (float) Math.sqrt(dx * dx + dz * dz);
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float vx = 0F;
        float vy = 0F;
        float vz = 0F;
        boolean hit = false;

        if (prevProgress < impactAt && currProgress >= impactAt)
        {
            float blastR = Math.max(4F, Math.max(form.destructRadius.get(), form.groundRadius.get() * 2.5F));

            if (dist < blastR)
            {
                float falloff = 1F - dist / blastR;
                float mag = 16F * falloff * falloff * scale * opacity;

                if (dist > MIN_DIST)
                {
                    vx += dx / dist * mag;
                    vy += (dy / dist + 0.35F) * mag;
                    vz += dz / dist * mag;
                }
                else
                {
                    vy += mag;
                }

                hit = true;
            }
        }

        float colR = Math.max(1.5F, form.radius.get() * 2.5F);
        float height = Math.max(1F, form.height.get());

        if (dt > 0F && horizDist < colR && dy >= -1F && dy <= height)
        {
            float falloff = 1F - horizDist / colR;
            float colPush = 14F * falloff * scale * opacity * dt;
            float dirSign = form.direction.get() == 0 ? 1F : -1F;
            float rx = horizDist > MIN_DIST ? dx / horizDist : 0F;
            float rz = horizDist > MIN_DIST ? dz / horizDist : 0F;

            vx += rx * colPush * 0.85F;
            vy += dirSign * colPush * 0.65F;
            vz += rz * colPush * 0.85F;
            hit = true;
        }

        if (hit)
        {
            out.set(vx, vy, vz);
        }

        return hit;
    }


    /**
     * Evaluates a {@link DomeForm} impact burst and expanding shockwave shell push.
     */
    public static boolean sampleDome(
        DomeForm form,
        float originX, float originY, float originZ,
        float prevProgress, float currProgress, float dt,
        float px, float py, float pz, Vector3f out
    )
    {
        if (form == null || !form.affectPhysics.get())
        {
            return false;
        }

        float scale = form.physicsForceScale.get();
        float opacity = form.opacity.get();

        if (!(scale > 0F) || !(opacity > 0F))
        {
            return false;
        }

        float dx = px - originX;
        float dy = py - originY;
        float dz = pz - originZ;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float rx = dist > MIN_DIST ? dx / dist : 0F;
        float ry = dist > MIN_DIST ? dy / dist : 1F;
        float rz = dist > MIN_DIST ? dz / dist : 0F;
        float vx = 0F;
        float vy = 0F;
        float vz = 0F;
        boolean hit = false;

        float impactAt = form.impactAt.get();
        float maxR = Math.max(1F, form.maxRadius.get());

        if (prevProgress < impactAt && currProgress >= impactAt && dist < maxR)
        {
            float falloff = 1F - dist / maxR;
            float mag = 12F * falloff * scale * opacity;

            vx += rx * mag;
            vy += (ry + 0.25F) * mag;
            vz += rz * mag;
            hit = true;
        }

        float start = form.domeStart();
        float expandAt = Math.max(0.001F, form.expandAt.get());
        float prevR = domeRadius(start, expandAt, maxR, prevProgress);
        float currR = domeRadius(start, expandAt, maxR, currProgress);

        if (currR > prevR && currR > 0F)
        {
            float band = Math.max(2F, (currR - prevR) + maxR * 0.12F);
            float shellDist = Math.abs(dist - currR);

            if (shellDist <= band)
            {
                float shellEnv = 1F - shellDist / band;
                float mag = 14F * shellEnv * scale * opacity * Math.max(dt, 0.05F) * 2F;

                vx += rx * mag;
                vy += (ry + 0.2F) * mag;
                vz += rz * mag;
                hit = true;
            }
        }

        if (hit)
        {
            out.set(vx, vy, vz);
        }

        return hit;
    }


    private static float domeRadius(float start, float expandAt, float maxRadius, float progress)
    {
        if (progress <= start)
        {
            return 0F;
        }

        float e = Math.min(1F, (progress - start) / expandAt);
        float ease = 1F - (1F - e) * (1F - e) * (1F - e);

        return maxRadius * ease;
    }


    private static float[] dirFromYawPitch(float yawDeg, float pitchDeg)
    {
        float yaw = (float) Math.toRadians(yawDeg);
        float pitch = (float) Math.toRadians(pitchDeg);

        return new float[]
        {
            (float) (Math.sin(yaw) * Math.cos(pitch)),
            (float) Math.sin(pitch),
            (float) (Math.cos(yaw) * Math.cos(pitch))
        };
    }


    private VfxPhysicsField()
    {}
}
