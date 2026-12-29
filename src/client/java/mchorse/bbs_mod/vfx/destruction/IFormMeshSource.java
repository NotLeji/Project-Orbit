package mchorse.bbs_mod.vfx.destruction;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import org.joml.Matrix4f;

/**
 * Format-agnostic mesh extraction contract for universal form destruction.
 * Future model loaders (such as .glb / .gltf) can implement this interface directly
 * to inherit VFX shattering and live ProjectScene physics destruction automatically.
 */
public interface IFormMeshSource
{
    void extractMesh(Form form, FormRenderingContext context, Matrix4f localMatrix, String boneTag, FormMeshSnapshot.Builder out);
}
