package mchorse.bbs_mod.physics.client.scene;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.physics.forms.FormTreeWalk;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.vfx.forms.BeamForm;
import mchorse.bbs_mod.vfx.forms.DestructionBoxForm;
import mchorse.bbs_mod.vfx.forms.DomeForm;
import mchorse.bbs_mod.vfx.forms.WindForm;
import mchorse.bbs_mod.vfx.physics.VfxPhysicsField;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Deterministic per-tick bridge (Issue #117) evaluating active VFX forms
 * ({@link DestructionBoxForm}, {@code ExplosionForm}, {@link WindForm},
 * {@link BeamForm}, {@link DomeForm}) into {@link SceneImpulse} force fields
 * delivered to every {@link SceneRig} in the {@link ProjectScene}.
 */
public final class SceneVfxBridge
{
    private static final float DT = 1F / 20F;

    private final ProjectScene scene;
    private final Map<Form, Float> previousProgress = new IdentityHashMap<>();


    public SceneVfxBridge(ProjectScene scene)
    {
        this.scene = scene;
    }


    public void reset()
    {
        this.previousProgress.clear();
    }


    public void apply(SceneCast cast, int tick)
    {
        float simTime = tick * DT;

        for (SceneCast.Member member : cast)
        {
            Form root = member.entity.getForm();

            if (root == null)
            {
                continue;
            }

            float ox = (float) (member.entity.getX() - this.scene.getOriginX());
            float oy = (float) (member.entity.getY() - this.scene.getOriginY());
            float oz = (float) (member.entity.getZ() - this.scene.getOriginZ());

            FormTreeWalk.walk(root, (form, path, anchor) ->
            {
                if (!form.visible.get())
                {
                    return false;
                }

                float formX = ox + form.transform.get().translate.x;
                float formY = oy + form.transform.get().translate.y;
                float formZ = oz + form.transform.get().translate.z;

                if (form instanceof DestructionBoxForm box)
                {
                    float curr = box.destruction.get();
                    float prev = this.previousProgress.getOrDefault(box, 0F);

                    this.previousProgress.put(box, curr);

                    if (box.affectPhysics.get() && curr > 0F)
                    {
                        this.dispatch(box, SceneImpulse.ofField((px, py, pz, out) ->
                            VfxPhysicsField.sampleDestruction(box, formX, formY, formZ, prev, curr, DT, px, py, pz, out)));
                    }
                }
                else if (form instanceof WindForm wind)
                {
                    if (wind.affectPhysics.get() && wind.progress.get() > 0F && wind.opacity.get() > 0F)
                    {
                        this.dispatch(wind, SceneImpulse.ofField((px, py, pz, out) ->
                            VfxPhysicsField.sampleWind(wind, formX, formY, formZ, simTime, DT, px, py, pz, out)));
                    }
                }
                else if (form instanceof BeamForm beam)
                {
                    float curr = beam.progress.get();
                    float prev = this.previousProgress.getOrDefault(beam, 0F);

                    this.previousProgress.put(beam, curr);

                    if (beam.affectPhysics.get() && curr >= beam.impactAt.get())
                    {
                        this.dispatch(beam, SceneImpulse.ofField((px, py, pz, out) ->
                            VfxPhysicsField.sampleBeam(beam, formX, formY, formZ, prev, curr, DT, px, py, pz, out)));
                    }
                }
                else if (form instanceof DomeForm dome)
                {
                    float curr = dome.progress.get();
                    float prev = this.previousProgress.getOrDefault(dome, 0F);

                    this.previousProgress.put(dome, curr);

                    if (dome.affectPhysics.get() && curr >= dome.impactAt.get())
                    {
                        this.dispatch(dome, SceneImpulse.ofField((px, py, pz, out) ->
                            VfxPhysicsField.sampleDome(dome, formX, formY, formZ, prev, curr, DT, px, py, pz, out)));
                    }
                }

                return true;
            });
        }
    }


    private void dispatch(Form source, SceneImpulse push)
    {
        if (push == null || this.scene.getActors().isEmpty())
        {
            return;
        }

        BBSLog.once("vfx-phys-bridge-" + source.getFormIdOrName(), "VFX_PHYS", "BRIDGE_ACTIVE",
            "form", source.getFormIdOrName(),
            "actors", this.scene.getActors().size());

        for (SceneActor actor : this.scene.getActors())
        {
            for (SceneRig rig : actor.getRigs())
            {
                if (rig.getForm() == source)
                {
                    continue;
                }

                rig.impulse(this.scene.getWorld(), push);
            }
        }
    }
}
