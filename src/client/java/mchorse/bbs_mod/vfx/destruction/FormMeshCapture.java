package mchorse.bbs_mod.vfx.destruction;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelData;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.ICubicRenderer;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.mob.MobRenderContext;
import mchorse.bbs_mod.forms.renderers.mob.MobRig;
import mchorse.bbs_mod.forms.renderers.mob.MobRigMatrices;
import mchorse.bbs_mod.forms.renderers.mob.MobStandIn;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.forms.structure.StructureRenderData;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.lipsync.bake.LipSyncEvaluator;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.resources.Pixels;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Captures any supported BBS {@link Form} at its current evaluated pose into a
 * format-agnostic {@link FormMeshSnapshot} in form-local coordinate space.
 * Supports future .glb/.gltf models via {@link IFormMeshSource}.
 */
public final class FormMeshCapture
{
    private static final Pattern LAYER_TEXTURE_PATTERN = Pattern.compile("([a-z0-9_.-]+:[a-z0-9_./-]+\\.png)");
    private static final Identifier NO_TEX_MATCH = Identifier.of("bbs", "internal/no_tex_match");
    private static final ThreadLocal<Boolean> CAPTURING = ThreadLocal.withInitial(() -> false);
    private static final Map<String, Identifier> LAYER_TEX_CACHE = new HashMap<>();
    private static final Map<Link, Integer> LINK_RGB_CACHE = new HashMap<>();
    private static final int DEFAULT_AVG_RGB = 0x8A847E;
    private static final float CAP_DARKEN = 0.78F;
    private static final int MAX_SAMPLE_DIM = 4096;
    private static final float SLAB_HALF_THICKNESS = 0.02F;


    public static boolean isCapturing()
    {
        return CAPTURING.get();
    }


    /**
     * Captures {@code form} (and optionally its attached {@link BodyPart}s) in form-local space.
     */
    public static FormMeshSnapshot capture(Form form, FormRenderingContext context, boolean includeBodyParts)
    {
        if (form == null || CAPTURING.get())
        {
            return null;
        }

        CAPTURING.set(true);

        try
        {
            FormMeshSnapshot.Builder builder = new FormMeshSnapshot.Builder();
            Matrix4f rootLocal = new Matrix4f().identity();

            captureForm(form, context, rootLocal, "", includeBodyParts, builder);

            FormMeshSnapshot snapshot = builder.build();

            BBSLog.once("form-capture-" + form.getFormIdOrName(), "DESTRUCTION", "FORM_CAPTURE",
                "form", form.getFormIdOrName(),
                "tris", snapshot.mesh.triangles.size(),
                "batches", snapshot.batches.size(),
                "bones", snapshot.mesh.boneNames.size());

            return snapshot;
        }
        catch (Throwable e)
        {
            BBSLog.warnOnce("form-capture-fail-" + form.getFormIdOrName(), "DESTRUCTION", "FORM_CAPTURE_FAIL",
                "form", form.getFormIdOrName(),
                "err", String.valueOf(e));

            return null;
        }
        finally
        {
            CAPTURING.set(false);
        }
    }


    private static void captureForm(Form form, FormRenderingContext context, Matrix4f localMatrix,
        String boneTag, boolean includeBodyParts, FormMeshSnapshot.Builder builder)
    {
        if (form == null || !form.visible.get())
        {
            return;
        }

        if (form instanceof ModelForm modelForm)
        {
            captureModelForm(modelForm, context, localMatrix, boneTag, includeBodyParts, builder);
            return;
        }

        if (form instanceof MobForm mobForm)
        {
            captureMobForm(mobForm, context, localMatrix, boneTag, includeBodyParts, builder);
            return;
        }

        if (form instanceof BillboardForm billboard)
        {
            captureBillboard(billboard, localMatrix, boneTag, builder);
        }
        else if (form instanceof ExtrudedForm extruded)
        {
            captureExtruded(extruded, localMatrix, boneTag, builder);
        }
        else if (form instanceof BlockForm || form instanceof ItemForm || form instanceof StructureForm || form instanceof LabelForm)
        {
            captureViaRenderer(form, context, localMatrix, boneTag, builder);
        }

        if (includeBodyParts)
        {
            for (BodyPart part : form.parts.getAllTyped())
            {
                if (part.getForm() != null)
                {
                    Matrix4f child = new Matrix4f(localMatrix).mul(part.transform.get().createMatrix());

                    captureForm(part.getForm(), context, child, boneTag.isEmpty() ? part.getId() : boneTag, true, builder);
                }
            }
        }
    }


    private static void captureModelForm(ModelForm form, FormRenderingContext context, Matrix4f localMatrix,
        String fallbackBone, boolean includeBodyParts, FormMeshSnapshot.Builder builder)
    {
        FormRenderer<?> rawRenderer = FormUtilsClient.getRenderer(form);

        if (!(rawRenderer instanceof ModelFormRenderer renderer))
        {
            return;
        }

        ModelInstance instance = renderer.evaluateChannels(context.entity, context.getTransition());

        if (instance == null || instance.model == null)
        {
            return;
        }

        Vector3f modelScale = instance.getScale();
        Matrix4f modelBase = new Matrix4f(localMatrix)
            .rotateY(MathUtils.PI)
            .scale(modelScale.x, modelScale.y, modelScale.z);

        /* Future .glb/.gltf loaders implementing IFormMeshSource plug directly in here. */
        if (instance.model instanceof IFormMeshSource source)
        {
            source.extractMesh(form, context, modelBase, fallbackBone, builder);
        }
        else if (instance.model instanceof Model cubic)
        {
            MatrixStack stack = new MatrixStack();
            Map<String, Matrix4f> boneMats = new HashMap<>();

            stack.peek().getPositionMatrix().set(modelBase);
            extractCubicModel(form, instance, cubic, stack, fallbackBone, builder, boneMats);

            if (includeBodyParts)
            {
                for (BodyPart part : form.parts.getAllTyped())
                {
                    if (part.getForm() == null)
                    {
                        continue;
                    }

                    Matrix4f boneMat = boneMats.getOrDefault(part.bone.get(), modelBase);
                    Matrix4f child = new Matrix4f(boneMat).mul(part.transform.get().createMatrix());

                    captureForm(part.getForm(), context, child, part.bone.get().isEmpty() ? part.getId() : part.bone.get(), true, builder);
                }
            }

            return;
        }
        else if (instance.model instanceof BOBJModel bobj)
        {
            extractBobjModel(form, instance, bobj, modelBase, fallbackBone, builder);
        }

        if (includeBodyParts)
        {
            for (BodyPart part : form.parts.getAllTyped())
            {
                if (part.getForm() != null)
                {
                    Matrix4f child = new Matrix4f(modelBase).mul(part.transform.get().createMatrix());

                    captureForm(part.getForm(), context, child, part.bone.get().isEmpty() ? part.getId() : part.bone.get(), true, builder);
                }
            }
        }
    }


    private static void extractCubicModel(ModelForm form, ModelInstance instance, Model cubic, MatrixStack stack,
        String fallbackBone, FormMeshSnapshot.Builder builder, Map<String, Matrix4f> outBoneMatrices)
    {
        Link baseTex = form.texture.get() != null ? form.texture.get() : instance.getTexture();
        Color formColor = form.color.get();

        for (ModelGroup group : cubic.topGroups)
        {
            extractCubicGroup(form, instance, cubic, group, stack, baseTex, formColor, fallbackBone, builder, outBoneMatrices);
        }
    }


    private static void extractCubicGroup(ModelForm form, ModelInstance instance, Model cubic, ModelGroup group, MatrixStack stack,
        Link baseTex, Color formColor, String fallbackBone, FormMeshSnapshot.Builder builder, Map<String, Matrix4f> outBoneMatrices)
    {
        if (!group.isVisible())
        {
            return;
        }

        stack.push();
        ICubicRenderer.offsetGroup(stack, group);
        ICubicRenderer.translateGroup(stack, group);
        ICubicRenderer.moveToGroupPivot(stack, group);
        ICubicRenderer.rotateGroup(stack, group);
        ICubicRenderer.scaleGroup(stack, group);
        ICubicRenderer.moveBackFromGroupPivot(stack, group);

        Matrix4f mat = new Matrix4f(stack.peek().getPositionMatrix());
        Matrix3f nMat = new Matrix3f(mat).invert().transpose();
        String boneName = fallbackBone.isEmpty() ? group.id : fallbackBone;
        int boneId = builder.bone(boneName);

        outBoneMatrices.put(group.id, mat);

        for (ModelCube cube : group.cubes)
        {
            extractCubicCube(form, instance, group, cube, mat, nMat, baseTex, formColor, boneId, builder);
        }

        for (ModelMesh mesh : group.meshes)
        {
            extractCubicMesh(form, instance, cubic, group, mesh, mat, baseTex, formColor, boneId, builder);
        }

        for (ModelGroup child : group.children)
        {
            extractCubicGroup(form, instance, cubic, child, stack, baseTex, formColor, fallbackBone, builder, outBoneMatrices);
        }

        stack.pop();
    }


    private static void extractCubicCube(ModelForm form, ModelInstance instance, ModelGroup group, ModelCube cube,
        Matrix4f mat, Matrix3f nMat, Link baseTex, Color formColor, int boneId, FormMeshSnapshot.Builder builder)
    {
        String material = cube.material == null ? "" : cube.material;

        if (isMaterialHidden(form, material))
        {
            return;
        }

        Link tex = resolveMaterialTexture(form, instance, material, baseTex);
        int argb = resolveMaterialColor(form, material, formColor, group.color);
        FormMeshSnapshot.LayerKind kind = (argb >>> 24) < 250 ? FormMeshSnapshot.LayerKind.TRANSLUCENT : FormMeshSnapshot.LayerKind.CUTOUT;
        int batch = builder.batch(null, tex, kind, argb);
        int avgRgb = sampleLinkAverageRgb(tex, argb);
        Matrix4f cubeMat = mat;
        Matrix3f cubeNMat = nMat;
        Vector3f p = new Vector3f();
        Vector3f n = new Vector3f();

        if (cube.rotate.x != 0F || cube.rotate.y != 0F || cube.rotate.z != 0F)
        {
            cubeMat = new Matrix4f(mat)
                .translate(cube.pivot.x / 16F, cube.pivot.y / 16F, cube.pivot.z / 16F)
                .rotateZ(MathUtils.toRad(cube.rotate.z))
                .rotateY(MathUtils.toRad(cube.rotate.y))
                .rotateX(MathUtils.toRad(cube.rotate.x))
                .translate(-cube.pivot.x / 16F, -cube.pivot.y / 16F, -cube.pivot.z / 16F);
            cubeNMat = new Matrix3f(cubeMat).invert().transpose();
        }

        for (ModelQuad quad : cube.quads)
        {
            if (quad.vertices.size() < 3)
            {
                continue;
            }

            float[] xs = new float[quad.vertices.size()];
            float[] ys = new float[quad.vertices.size()];
            float[] zs = new float[quad.vertices.size()];
            float[] us = new float[quad.vertices.size()];
            float[] vs = new float[quad.vertices.size()];

            n.set(quad.normal.x, quad.normal.y, quad.normal.z);
            cubeNMat.transform(n);

            if (n.lengthSquared() > 1e-6F)
            {
                n.normalize();
            }

            for (int i = 0; i < quad.vertices.size(); i++)
            {
                ModelVertex v = quad.vertices.get(i);

                p.set(v.vertex.x, v.vertex.y, v.vertex.z);
                cubeMat.transformPosition(p);
                xs[i] = p.x;
                ys[i] = p.y;
                zs[i] = p.z;
                us[i] = v.uv.x;
                vs[i] = v.uv.y;
            }

            for (int k = 1; k < quad.vertices.size() - 1; k++)
            {
                builder.addTriangle(
                    xs[0], ys[0], zs[0], xs[k], ys[k], zs[k], xs[k + 1], ys[k + 1], zs[k + 1],
                    n.x, n.y, n.z, n.x, n.y, n.z, n.x, n.y, n.z,
                    us[0], vs[0], us[k], vs[k], us[k + 1], vs[k + 1],
                    argb, batch, boneId, avgRgb
                );
            }
        }
    }


    private static void extractCubicMesh(ModelForm form, ModelInstance instance, Model cubic, ModelGroup group, ModelMesh mesh,
        Matrix4f mat, Link baseTex, Color formColor, int boneId, FormMeshSnapshot.Builder builder)
    {
        String material = mesh.material == null ? "" : mesh.material;

        if (isMaterialHidden(form, material))
        {
            return;
        }

        ModelData data = mesh.baseData;

        if (data == null || data.vertices.size() < 3)
        {
            return;
        }

        Link tex = resolveMaterialTexture(form, instance, material, baseTex);
        int argb = resolveMaterialColor(form, material, formColor, group.color);
        FormMeshSnapshot.LayerKind kind = mesh.translucent || mesh.alpha < 0.99F || (argb >>> 24) < 250
            ? FormMeshSnapshot.LayerKind.TRANSLUCENT
            : FormMeshSnapshot.LayerKind.CUTOUT;
        int batch = builder.batch(null, tex, kind, argb);
        int avgRgb = sampleLinkAverageRgb(tex, argb);
        Matrix4f meshMat = new Matrix4f(mat);

        if (mesh.rotate.x != 0F || mesh.rotate.y != 0F || mesh.rotate.z != 0F)
        {
            meshMat.translate(mesh.origin.x / 16F, mesh.origin.y / 16F, mesh.origin.z / 16F)
                .rotateZ(MathUtils.toRad(mesh.rotate.z))
                .rotateY(MathUtils.toRad(mesh.rotate.y))
                .rotateX(MathUtils.toRad(mesh.rotate.x))
                .translate(-mesh.origin.x / 16F, -mesh.origin.y / 16F, -mesh.origin.z / 16F);
        }

        Matrix3f meshNMat = new Matrix3f(meshMat).invert().transpose();
        float invTexW = 1F / Math.max(1, cubic.textureWidth);
        float invTexH = 1F / Math.max(1, cubic.textureHeight);
        int triCount = data.vertices.size() / 3;

        for (int t = 0; t < triCount; t++)
        {
            int i0 = t * 3;
            int i1 = i0 + 1;
            int i2 = i0 + 2;
            Vector3f v0 = meshMat.transformPosition(new Vector3f(data.vertices.get(i0)).div(16F));
            Vector3f v1 = meshMat.transformPosition(new Vector3f(data.vertices.get(i1)).div(16F));
            Vector3f v2 = meshMat.transformPosition(new Vector3f(data.vertices.get(i2)).div(16F));
            Vector3f n0 = i0 < data.normals.size() ? meshNMat.transform(new Vector3f(data.normals.get(i0))) : new Vector3f(0F, 1F, 0F);
            Vector3f n1 = i1 < data.normals.size() ? meshNMat.transform(new Vector3f(data.normals.get(i1))) : n0;
            Vector3f n2 = i2 < data.normals.size() ? meshNMat.transform(new Vector3f(data.normals.get(i2))) : n0;

            if (n0.lengthSquared() > 1e-6F)
            {
                n0.normalize();
            }

            if (n1.lengthSquared() > 1e-6F)
            {
                n1.normalize();
            }

            if (n2.lengthSquared() > 1e-6F)
            {
                n2.normalize();
            }

            float u0 = (i0 < data.uvs.size() ? data.uvs.get(i0).x : 0F) * invTexW;
            float vv0 = (i0 < data.uvs.size() ? data.uvs.get(i0).y : 0F) * invTexH;
            float u1 = (i1 < data.uvs.size() ? data.uvs.get(i1).x : 0F) * invTexW;
            float vv1 = (i1 < data.uvs.size() ? data.uvs.get(i1).y : 0F) * invTexH;
            float u2 = (i2 < data.uvs.size() ? data.uvs.get(i2).x : 0F) * invTexW;
            float vv2 = (i2 < data.uvs.size() ? data.uvs.get(i2).y : 0F) * invTexH;

            builder.addTriangle(
                v0.x, v0.y, v0.z, v1.x, v1.y, v1.z, v2.x, v2.y, v2.z,
                n0.x, n0.y, n0.z, n1.x, n1.y, n1.z, n2.x, n2.y, n2.z,
                u0, vv0, u1, vv1, u2, vv2,
                argb, batch, boneId, avgRgb
            );
        }
    }


    private static void extractBobjModel(ModelForm form, ModelInstance instance, BOBJModel bobj,
        Matrix4f modelBase, String fallbackBone, FormMeshSnapshot.Builder builder)
    {
        BOBJArmature arm = bobj.getArmature();

        arm.setupMatrices();

        Link baseTex = form.texture.get() != null ? form.texture.get() : instance.getTexture();
        Color formColor = form.color.get();

        for (BOBJLoader.CompiledData data : bobj.getMeshes())
        {
            String material = data.mesh != null && data.mesh.name != null ? data.mesh.name : "";

            if (isMaterialHidden(form, material))
            {
                continue;
            }

            Link tex = resolveMaterialTexture(form, instance, material, baseTex);
            int argb = resolveMaterialColor(form, material, formColor, Color.white());
            int batch = builder.batch(null, tex, FormMeshSnapshot.LayerKind.CUTOUT, argb);
            int avgRgb = sampleLinkAverageRgb(tex, argb);
            int vertCount = data.posData.length / 3;
            float[] px = new float[vertCount];
            float[] py = new float[vertCount];
            float[] pz = new float[vertCount];
            float[] nx = new float[vertCount];
            float[] ny = new float[vertCount];
            float[] nz = new float[vertCount];
            int[] domBone = new int[vertCount];
            Vector4f tmp = new Vector4f();
            Vector3f acc = new Vector3f();
            Vector3f nAcc = new Vector3f();
            Vector3f outV = new Vector3f();

            for (int i = 0; i < vertCount; i++)
            {
                float x = data.posData[i * 3];
                float y = data.posData[i * 3 + 1];
                float z = data.posData[i * 3 + 2];
                float vx = data.normData[i * 3];
                float vy = data.normData[i * 3 + 1];
                float vz = data.normData[i * 3 + 2];

                acc.zero();
                nAcc.zero();

                float totalW = 0F;
                float bestW = -1F;
                int bestBone = -1;

                for (int j = 0; j < 4; j++)
                {
                    int k = i * 4 + j;

                    if (k >= data.boneIndexData.length || k >= data.weightData.length)
                    {
                        break;
                    }

                    int bi = data.boneIndexData[k];
                    float w = data.weightData[k];

                    if (bi >= 0 && bi < arm.matrices.length && w > 0F && arm.matrices[bi] != null)
                    {
                        Matrix4f bm = arm.matrices[bi];

                        tmp.set(x, y, z, 1F);
                        bm.transform(tmp);
                        acc.add(tmp.x * w, tmp.y * w, tmp.z * w);

                        tmp.set(vx, vy, vz, 0F);
                        bm.transform(tmp);
                        nAcc.add(tmp.x * w, tmp.y * w, tmp.z * w);

                        totalW += w;

                        if (w > bestW)
                        {
                            bestW = w;
                            bestBone = bi;
                        }
                    }
                }

                if (totalW <= 1e-4F)
                {
                    acc.set(x, y, z);
                    nAcc.set(vx, vy, vz);
                }

                outV.set(acc);
                modelBase.transformPosition(outV);
                px[i] = outV.x;
                py[i] = outV.y;
                pz[i] = outV.z;

                modelBase.transformDirection(nAcc);

                if (nAcc.lengthSquared() > 1e-6F)
                {
                    nAcc.normalize();
                }

                nx[i] = nAcc.x;
                ny[i] = nAcc.y;
                nz[i] = nAcc.z;

                if (!fallbackBone.isEmpty())
                {
                    domBone[i] = builder.bone(fallbackBone);
                }
                else if (bestBone >= 0 && bestBone < arm.orderedBones.size())
                {
                    BOBJBone b = arm.orderedBones.get(bestBone);

                    domBone[i] = builder.bone(b.name);
                }
                else
                {
                    domBone[i] = builder.bone("root");
                }
            }

            int[] indices = data.indexData;

            for (int t = 0; t + 2 < indices.length; t += 3)
            {
                int i0 = indices[t];
                int i1 = indices[t + 1];
                int i2 = indices[t + 2];

                builder.addTriangle(
                    px[i0], py[i0], pz[i0], px[i1], py[i1], pz[i1], px[i2], py[i2], pz[i2],
                    nx[i0], ny[i0], nz[i0], nx[i1], ny[i1], nz[i1], nx[i2], ny[i2], nz[i2],
                    data.texData[i0 * 2], data.texData[i0 * 2 + 1],
                    data.texData[i1 * 2], data.texData[i1 * 2 + 1],
                    data.texData[i2 * 2], data.texData[i2 * 2 + 1],
                    argb, batch, domBone[i0], avgRgb
                );
            }
        }
    }


    private static void captureMobForm(MobForm form, FormRenderingContext context, Matrix4f localMatrix,
        String fallbackBone, boolean includeBodyParts, FormMeshSnapshot.Builder builder)
    {
        MobStandIn standIn = new MobStandIn();
        Entity entity = standIn.ensure(form.mobID.get(), form.mobNBT.get(), form.slim.get(), form.isPlayer());

        if (entity == null)
        {
            return;
        }

        FormRenderer<?> rawRenderer = FormUtilsClient.getRenderer(form);
        MobRig rig = rawRenderer instanceof MobFormRenderer mobRenderer ? mobRenderer.getRig() : null;
        Pose pose = form.pose.get();
        MatrixCache bones = new MatrixCache();

        if (rig != null)
        {
            MobRigMatrices.evaluate(entity, rig, pose, form.poseOverlay.get(), context.getTransition(), bones);
        }

        List<BoneBox> boneBoxes = buildMobBoneBoxes(rig, bones, localMatrix);
        Identifier entityTex = resolveEntityTexture(entity);
        CapturingProvider provider = new CapturingProvider(builder, form.texture.get(), entityTex, fallbackBone, boneBoxes, localMatrix);
        MatrixStack stack = new MatrixStack();

        if (form.mobID.get().equals("minecraft:ender_dragon"))
        {
            stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
        }

        MobRenderContext mobCtx = MobRenderContext.push(rig, pose, form.poseOverlay.get());

        try
        {
            MinecraftClient.getInstance().getEntityRenderDispatcher().render(
                entity, 0D, 0D, 0D, 0F, context.getTransition(), stack, provider, context.light
            );
            provider.flush();
        }
        finally
        {
            mobCtx.pop();
        }

        if (includeBodyParts)
        {
            for (BodyPart part : form.parts.getAllTyped())
            {
                if (part.getForm() == null)
                {
                    continue;
                }

                MatrixCacheEntry entry = bones.get(part.bone.get());
                Matrix4f child = new Matrix4f(localMatrix);

                if (entry.matrix() != null)
                {
                    child.mul(entry.matrix());
                }

                child.mul(part.transform.get().createMatrix());
                captureForm(part.getForm(), context, child, part.bone.get().isEmpty() ? part.getId() : part.bone.get(), true, builder);
            }
        }
    }


    private static void captureBillboard(BillboardForm form, Matrix4f localMatrix, String boneTag, FormMeshSnapshot.Builder builder)
    {
        Link link = LipSyncEvaluator.resolveTexture(form, form.texture.get());
        Texture texture = link == null ? null : BBSModClient.getTextures().getTexture(link);

        if (texture == null)
        {
            return;
        }

        float w = texture.width;
        float h = texture.height;
        Vector4f crop = form.crop.get();
        float uvTLx = crop.x / Math.max(1F, w);
        float uvTLy = crop.y / Math.max(1F, h);
        float uvBRx = 1F - crop.z / Math.max(1F, w);
        float uvBRy = 1F - crop.w / Math.max(1F, h);
        float effW = form.resizeCrop.get() ? Math.max(1F, w - crop.x - crop.z) : w;
        float effH = form.resizeCrop.get() ? Math.max(1F, h - crop.y - crop.w) : h;
        float rx = effW > effH ? effH / effW : 1F;
        float ry = effH > effW ? effW / effH : 1F;
        float fx0 = ((form.resizeCrop.get() ? 0F : uvTLx) - 0.5F) * ry;
        float fy0 = -((form.resizeCrop.get() ? 0F : uvTLy) - 0.5F) * rx;
        float fx1 = ((form.resizeCrop.get() ? 1F : uvBRx) - 0.5F) * ry;
        float fy1 = -((form.resizeCrop.get() ? 1F : uvBRy) - 0.5F) * rx;

        int argb = form.color.get().getARGBColor();
        int batch = builder.batch(null, link, FormMeshSnapshot.LayerKind.TRANSLUCENT, argb);
        int boneId = builder.bone(boneTag);
        int avgRgb = sampleLinkAverageRgb(link, argb);
        Vector3f p0 = localMatrix.transformPosition(new Vector3f(fx0, fy0, SLAB_HALF_THICKNESS));
        Vector3f p1 = localMatrix.transformPosition(new Vector3f(fx1, fy0, SLAB_HALF_THICKNESS));
        Vector3f p2 = localMatrix.transformPosition(new Vector3f(fx1, fy1, SLAB_HALF_THICKNESS));
        Vector3f p3 = localMatrix.transformPosition(new Vector3f(fx0, fy1, SLAB_HALF_THICKNESS));
        Vector3f b0 = localMatrix.transformPosition(new Vector3f(fx0, fy0, -SLAB_HALF_THICKNESS));
        Vector3f b1 = localMatrix.transformPosition(new Vector3f(fx1, fy0, -SLAB_HALF_THICKNESS));
        Vector3f b2 = localMatrix.transformPosition(new Vector3f(fx1, fy1, -SLAB_HALF_THICKNESS));
        Vector3f b3 = localMatrix.transformPosition(new Vector3f(fx0, fy1, -SLAB_HALF_THICKNESS));
        Vector3f fn = localMatrix.transformDirection(new Vector3f(0F, 0F, 1F)).normalize();
        Vector3f bn = new Vector3f(fn).negate();

        builder.addQuad(p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z,
            fn.x, fn.y, fn.z, uvTLx, uvTLy, uvBRx, uvTLy, uvBRx, uvBRy, uvTLx, uvBRy, argb, batch, boneId, avgRgb);
        builder.addQuad(b1.x, b1.y, b1.z, b0.x, b0.y, b0.z, b3.x, b3.y, b3.z, b2.x, b2.y, b2.z,
            bn.x, bn.y, bn.z, uvBRx, uvTLy, uvTLx, uvTLy, uvTLx, uvBRy, uvBRx, uvBRy, argb, batch, boneId, avgRgb);
    }


    private static void captureExtruded(ExtrudedForm form, Matrix4f localMatrix, String boneTag, FormMeshSnapshot.Builder builder)
    {
        Link link = LipSyncEvaluator.resolveTexture(form, form.texture.get());
        Texture texture = link == null ? null : BBSModClient.getTextures().getTexture(link);

        if (texture == null)
        {
            return;
        }

        int argb = form.color.get().getARGBColor();
        int batch = builder.batch(null, link, FormMeshSnapshot.LayerKind.CUTOUT, argb);
        int boneId = builder.bone(boneTag);
        int avgRgb = sampleLinkAverageRgb(link, argb);
        float w = 0.5F;
        float h = 0.5F;
        float d = 0.04F;
        Vector3f[] c = new Vector3f[]
        {
            localMatrix.transformPosition(new Vector3f(-w, 0F, -d)),
            localMatrix.transformPosition(new Vector3f(w, 0F, -d)),
            localMatrix.transformPosition(new Vector3f(w, h * 2F, -d)),
            localMatrix.transformPosition(new Vector3f(-w, h * 2F, -d)),
            localMatrix.transformPosition(new Vector3f(-w, 0F, d)),
            localMatrix.transformPosition(new Vector3f(w, 0F, d)),
            localMatrix.transformPosition(new Vector3f(w, h * 2F, d)),
            localMatrix.transformPosition(new Vector3f(-w, h * 2F, d))
        };

        builder.addQuad(c[4].x, c[4].y, c[4].z, c[5].x, c[5].y, c[5].z, c[6].x, c[6].y, c[6].z, c[7].x, c[7].y, c[7].z, 0F, 0F, 1F, 0F, 1F, 1F, 1F, 1F, 0F, 0F, 0F, argb, batch, boneId, avgRgb);
        builder.addQuad(c[1].x, c[1].y, c[1].z, c[0].x, c[0].y, c[0].z, c[3].x, c[3].y, c[3].z, c[2].x, c[2].y, c[2].z, 0F, 0F, -1F, 1F, 1F, 0F, 1F, 0F, 0F, 1F, 0F, argb, batch, boneId, avgRgb);
        builder.addQuad(c[5].x, c[5].y, c[5].z, c[1].x, c[1].y, c[1].z, c[2].x, c[2].y, c[2].z, c[6].x, c[6].y, c[6].z, 1F, 0F, 0F, 0F, 1F, 1F, 1F, 1F, 0F, 0F, 0F, argb, batch, boneId, avgRgb);
        builder.addQuad(c[0].x, c[0].y, c[0].z, c[4].x, c[4].y, c[4].z, c[7].x, c[7].y, c[7].z, c[3].x, c[3].y, c[3].z, -1F, 0F, 0F, 0F, 1F, 1F, 1F, 1F, 0F, 0F, 0F, argb, batch, boneId, avgRgb);
        builder.addQuad(c[7].x, c[7].y, c[7].z, c[6].x, c[6].y, c[6].z, c[2].x, c[2].y, c[2].z, c[3].x, c[3].y, c[3].z, 0F, 1F, 0F, 0F, 1F, 1F, 1F, 1F, 0F, 0F, 0F, argb, batch, boneId, avgRgb);
        builder.addQuad(c[0].x, c[0].y, c[0].z, c[1].x, c[1].y, c[1].z, c[5].x, c[5].y, c[5].z, c[4].x, c[4].y, c[4].z, 0F, -1F, 0F, 0F, 1F, 1F, 1F, 1F, 0F, 0F, 0F, argb, batch, boneId, avgRgb);
    }


    private static void captureViaRenderer(Form form, FormRenderingContext context, Matrix4f localMatrix,
        String boneTag, FormMeshSnapshot.Builder builder)
    {
        CapturingProvider provider = new CapturingProvider(builder, null, null, boneTag, List.of(), localMatrix);
        MatrixStack stack = new MatrixStack();
        MinecraftClient mc = MinecraftClient.getInstance();

        if (form instanceof BlockForm blockForm)
        {
            stack.translate(-0.5F, 0F, -0.5F);
            mc.getBlockRenderManager().renderBlockAsEntity(blockForm.blockState.get(), stack, provider, context.light, OverlayTexture.DEFAULT_UV);
            provider.flush();
        }
        else if (form instanceof ItemForm itemForm)
        {
            mc.getItemRenderer().renderItem(itemForm.stack.get(), itemForm.modelTransform.get(), context.light, OverlayTexture.DEFAULT_UV, stack, provider, mc.world, 0);
            provider.flush();
        }
        else if (form instanceof StructureForm structureForm)
        {
            StructureRenderData data = StructureManager.get(structureForm.structure.get());

            if (data != null && !data.getBlocks().isEmpty())
            {
                int captured = 0;

                for (Map.Entry<net.minecraft.util.math.BlockPos, net.minecraft.block.BlockState> entry : data.getBlocks().entrySet())
                {
                    if (captured >= 256)
                    {
                        break;
                    }

                    net.minecraft.block.BlockState bs = entry.getValue();

                    if (bs.isAir())
                    {
                        continue;
                    }

                    net.minecraft.util.math.BlockPos bp = entry.getKey();

                    stack.push();
                    stack.translate(bp.getX() - data.size.getX() * 0.5F, bp.getY(), bp.getZ() - data.size.getZ() * 0.5F);
                    mc.getBlockRenderManager().renderBlockAsEntity(bs, stack, provider, context.light, OverlayTexture.DEFAULT_UV);
                    stack.pop();
                    captured += 1;
                }

                provider.flush();
            }
            else
            {
                int argb = Colors.WHITE;
                int batch = builder.batch(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE, null, FormMeshSnapshot.LayerKind.CUTOUT, argb);
                int boneId = builder.bone(boneTag);

                addFallbackUnitBox(localMatrix, argb, batch, boneId, builder);
            }
        }
        else if (form instanceof LabelForm labelForm)
        {
            float w = Math.max(0.4F, labelForm.text.get().length() * 0.14F);
            float h = 0.35F;
            int argb = labelForm.color.get().getARGBColor();
            int batch = builder.batch(null, null, FormMeshSnapshot.LayerKind.SOLID, argb);
            int boneId = builder.bone(boneTag);
            int avgRgb = sampleAverageRgb(argb);
            Vector3f p0 = localMatrix.transformPosition(new Vector3f(-w * 0.5F, 0F, 0.02F));
            Vector3f p1 = localMatrix.transformPosition(new Vector3f(w * 0.5F, 0F, 0.02F));
            Vector3f p2 = localMatrix.transformPosition(new Vector3f(w * 0.5F, h, 0.02F));
            Vector3f p3 = localMatrix.transformPosition(new Vector3f(-w * 0.5F, h, 0.02F));

            builder.addQuad(p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z, 0F, 0F, 1F, 0F, 0F, 1F, 0F, 1F, 1F, 0F, 1F, argb, batch, boneId, avgRgb);
        }
    }


    private static void addFallbackUnitBox(Matrix4f mat, int argb, int batch, int boneId, FormMeshSnapshot.Builder builder)
    {
        int avgRgb = sampleAverageRgb(argb);
        Vector3f[] c = new Vector3f[]
        {
            mat.transformPosition(new Vector3f(-0.5F, 0F, -0.5F)),
            mat.transformPosition(new Vector3f(0.5F, 0F, -0.5F)),
            mat.transformPosition(new Vector3f(0.5F, 1F, -0.5F)),
            mat.transformPosition(new Vector3f(-0.5F, 1F, -0.5F)),
            mat.transformPosition(new Vector3f(-0.5F, 0F, 0.5F)),
            mat.transformPosition(new Vector3f(0.5F, 0F, 0.5F)),
            mat.transformPosition(new Vector3f(0.5F, 1F, 0.5F)),
            mat.transformPosition(new Vector3f(-0.5F, 1F, 0.5F))
        };

        builder.addQuad(c[4].x, c[4].y, c[4].z, c[5].x, c[5].y, c[5].z, c[6].x, c[6].y, c[6].z, c[7].x, c[7].y, c[7].z, 0F, 0F, 1F, 0F, 0F, 1F, 0F, 1F, 1F, 0F, 1F, argb, batch, boneId, avgRgb);
        builder.addQuad(c[1].x, c[1].y, c[1].z, c[0].x, c[0].y, c[0].z, c[3].x, c[3].y, c[3].z, c[2].x, c[2].y, c[2].z, 0F, 0F, -1F, 0F, 0F, 1F, 0F, 1F, 1F, 0F, 1F, argb, batch, boneId, avgRgb);
        builder.addQuad(c[5].x, c[5].y, c[5].z, c[1].x, c[1].y, c[1].z, c[2].x, c[2].y, c[2].z, c[6].x, c[6].y, c[6].z, 1F, 0F, 0F, 0F, 0F, 1F, 0F, 1F, 1F, 0F, 1F, argb, batch, boneId, avgRgb);
        builder.addQuad(c[0].x, c[0].y, c[0].z, c[4].x, c[4].y, c[4].z, c[7].x, c[7].y, c[7].z, c[3].x, c[3].y, c[3].z, -1F, 0F, 0F, 0F, 0F, 1F, 0F, 1F, 1F, 0F, 1F, argb, batch, boneId, avgRgb);
        builder.addQuad(c[7].x, c[7].y, c[7].z, c[6].x, c[6].y, c[6].z, c[2].x, c[2].y, c[2].z, c[3].x, c[3].y, c[3].z, 0F, 1F, 0F, 0F, 0F, 1F, 0F, 1F, 1F, 0F, 1F, argb, batch, boneId, avgRgb);
        builder.addQuad(c[0].x, c[0].y, c[0].z, c[1].x, c[1].y, c[1].z, c[5].x, c[5].y, c[5].z, c[4].x, c[4].y, c[4].z, 0F, -1F, 0F, 0F, 0F, 1F, 0F, 1F, 1F, 0F, 1F, argb, batch, boneId, avgRgb);
    }


    private static List<BoneBox> buildMobBoneBoxes(MobRig rig, MatrixCache bones, Matrix4f localMatrix)
    {
        List<BoneBox> boxes = new ArrayList<>();

        if (rig == null)
        {
            return boxes;
        }

        MatrixStack stack = new MatrixStack();

        for (ModelPart part : rig.ordered())
        {
            String name = rig.name(part);
            MatrixCacheEntry entry = bones.get(name);

            if (entry.matrix() == null)
            {
                continue;
            }

            float[] mm = new float[]
            {
                Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY
            };
            Matrix4f world = new Matrix4f(localMatrix).mul(entry.matrix());

            stack.push();
            stack.peek().getPositionMatrix().set(world);
            part.forEachCuboid(stack, (m, path, idx, cuboid) ->
            {
                float x0 = cuboid.minX / 16F;
                float y0 = cuboid.minY / 16F;
                float z0 = cuboid.minZ / 16F;
                float x1 = cuboid.maxX / 16F;
                float y1 = cuboid.maxY / 16F;
                float z1 = cuboid.maxZ / 16F;
                Matrix4f mat = m.getPositionMatrix();
                Vector3f v = new Vector3f();

                for (int cx = 0; cx < 2; cx++)
                {
                    for (int cy = 0; cy < 2; cy++)
                    {
                        for (int cz = 0; cz < 2; cz++)
                        {
                            v.set(cx == 0 ? x0 : x1, cy == 0 ? y0 : y1, cz == 0 ? z0 : z1);
                            mat.transformPosition(v);
                            mm[0] = Math.min(mm[0], v.x);
                            mm[1] = Math.min(mm[1], v.y);
                            mm[2] = Math.min(mm[2], v.z);
                            mm[3] = Math.max(mm[3], v.x);
                            mm[4] = Math.max(mm[4], v.y);
                            mm[5] = Math.max(mm[5], v.z);
                        }
                    }
                }
            });
            stack.pop();

            if (Float.isFinite(mm[0]))
            {
                boxes.add(new BoneBox(name, (mm[0] + mm[3]) * 0.5F, (mm[1] + mm[4]) * 0.5F, (mm[2] + mm[5]) * 0.5F,
                    mm[0] - 0.06F, mm[1] - 0.06F, mm[2] - 0.06F, mm[3] + 0.06F, mm[4] + 0.06F, mm[5] + 0.06F));
            }
        }

        return boxes;
    }


    private static boolean isMaterialHidden(ModelForm form, String material)
    {
        if (material.isEmpty())
        {
            return false;
        }

        Boolean override = form.materialVisibilityOverrides.get(material);

        return override != null && !override;
    }


    private static Link resolveMaterialTexture(ModelForm form, ModelInstance instance, String material, Link fallback)
    {
        if (!material.isEmpty())
        {
            Link override = form.materialTextureOverrides.get(material);

            if (override != null)
            {
                return override;
            }

            return instance.getMaterialTexture(material, fallback);
        }

        return fallback;
    }


    private static int resolveMaterialColor(ModelForm form, String material, Color formColor, Color groupColor)
    {
        Color merged = new Color().copy(formColor);

        if (groupColor != null)
        {
            merged.mul(groupColor);
        }

        if (!material.isEmpty())
        {
            Color matOverride = form.materialColorOverrides.get(material);

            if (matOverride != null)
            {
                merged.mul(matOverride);
            }
        }

        return merged.getARGBColor();
    }


    private static int sampleLinkAverageRgb(Link link, int argb)
    {
        if (link == null || !RenderSystem.isOnRenderThread())
        {
            return sampleAverageRgb(argb);
        }

        Integer cached = LINK_RGB_CACHE.get(link);

        if (cached == null)
        {
            cached = DEFAULT_AVG_RGB;

            try
            {
                Texture tex = BBSModClient.getTextures().getTexture(link);

                if (tex != null && tex.isValid() && tex.width > 0 && tex.height > 0
                    && tex.width <= MAX_SAMPLE_DIM && tex.height <= MAX_SAMPLE_DIM)
                {
                    Pixels pixels = Texture.pixelsFromTexture(tex);

                    if (pixels != null)
                    {
                        try
                        {
                            int total = pixels.getCount();
                            int stride = Math.max(1, total / 256);
                            double sr = 0D;
                            double sg = 0D;
                            double sb = 0D;
                            int hits = 0;

                            for (int i = 0; i < total; i += stride)
                            {
                                Color c = pixels.getColor(i);

                                if (c != null && c.a > 0.5F)
                                {
                                    sr += c.r;
                                    sg += c.g;
                                    sb += c.b;
                                    hits += 1;
                                }
                            }

                            if (hits > 0)
                            {
                                int r = clampByte(Math.round((float) (sr / hits) * 255F * CAP_DARKEN));
                                int g = clampByte(Math.round((float) (sg / hits) * 255F * CAP_DARKEN));
                                int b = clampByte(Math.round((float) (sb / hits) * 255F * CAP_DARKEN));

                                cached = (r << 16) | (g << 8) | b;
                            }
                        }
                        finally
                        {
                            pixels.delete();
                        }
                    }
                }
            }
            catch (Throwable e)
            {
                BBSLog.warnOnce("form-rgb-sample-" + link, "DESTRUCTION", "FORM_RGB_SAMPLE_FAIL",
                    "link", String.valueOf(link),
                    "err", String.valueOf(e));
            }

            if (LINK_RGB_CACHE.size() > 256)
            {
                LINK_RGB_CACHE.clear();
            }

            LINK_RGB_CACHE.put(link, cached);
        }

        int rgb = argb & 0xFFFFFF;

        if (rgb != 0xFFFFFF && rgb != 0)
        {
            int tr = ((cached >> 16) & 0xFF) * ((rgb >> 16) & 0xFF) / 255;
            int tg = ((cached >> 8) & 0xFF) * ((rgb >> 8) & 0xFF) / 255;
            int tb = (cached & 0xFF) * (rgb & 0xFF) / 255;

            return (tr << 16) | (tg << 8) | tb;
        }

        return cached;
    }


    private static int clampByte(int value)
    {
        return Math.max(0, Math.min(255, value));
    }


    private static int sampleAverageRgb(int argb)
    {
        int rgb = argb & 0xFFFFFF;

        if (rgb == 0xFFFFFF || rgb == 0)
        {
            return DEFAULT_AVG_RGB;
        }

        return rgb;
    }


    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Identifier resolveEntityTexture(Entity entity)
    {
        try
        {
            EntityRenderer renderer = MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(entity);

            return renderer == null ? null : renderer.getTexture(entity);
        }
        catch (Throwable e)
        {
            return null;
        }
    }


    private static Identifier extractTextureId(RenderLayer layer, Identifier fallback)
    {
        String key = layer.toString();
        Identifier cached = LAYER_TEX_CACHE.get(key);

        if (cached == null)
        {
            Matcher matcher = LAYER_TEXTURE_PATTERN.matcher(key);
            Identifier parsed = matcher.find() ? Identifier.tryParse(matcher.group(1)) : null;

            if (LAYER_TEX_CACHE.size() > 256)
            {
                LAYER_TEX_CACHE.clear();
            }

            cached = parsed != null ? parsed : NO_TEX_MATCH;
            LAYER_TEX_CACHE.put(key, cached);
        }

        if (cached == NO_TEX_MATCH)
        {
            return fallback != null ? fallback : SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
        }

        return cached;
    }


    private FormMeshCapture()
    {}


    private record BoneBox(String name, float cx, float cy, float cz, float minX, float minY, float minZ, float maxX, float maxY, float maxZ)
    {
        boolean contains(float x, float y, float z)
        {
            return x >= this.minX && x <= this.maxX && y >= this.minY && y <= this.maxY && z >= this.minZ && z <= this.maxZ;
        }

        float distSq(float x, float y, float z)
        {
            float dx = x - this.cx;
            float dy = y - this.cy;
            float dz = z - this.cz;

            return dx * dx + dy * dy + dz * dz;
        }
    }


    private static final class CapturingProvider implements VertexConsumerProvider
    {
        private final FormMeshSnapshot.Builder builder;
        private final Link linkOverride;
        private final Identifier fallbackTexture;
        private final String fallbackBone;
        private final List<BoneBox> boneBoxes;
        private final Matrix4f localMatrix;
        private final int defaultAvgRgb;
        private final List<CapturingConsumer> consumers = new ArrayList<>();


        CapturingProvider(FormMeshSnapshot.Builder builder, Link linkOverride, Identifier fallbackTexture, String fallbackBone, List<BoneBox> boneBoxes, Matrix4f localMatrix)
        {
            this.builder = builder;
            this.linkOverride = linkOverride;
            this.fallbackTexture = fallbackTexture;
            this.fallbackBone = fallbackBone;
            this.boneBoxes = boneBoxes;
            this.localMatrix = localMatrix;
            this.defaultAvgRgb = sampleLinkAverageRgb(linkOverride, Colors.WHITE);
        }


        @Override
        public VertexConsumer getBuffer(RenderLayer layer)
        {
            Identifier id = extractTextureId(layer, this.fallbackTexture);
            FormMeshSnapshot.LayerKind kind = layer.isTranslucent()
                ? FormMeshSnapshot.LayerKind.TRANSLUCENT
                : FormMeshSnapshot.LayerKind.CUTOUT;
            int batch = this.builder.batch(this.linkOverride == null ? id : null, this.linkOverride, kind, Colors.WHITE);
            CapturingConsumer consumer = new CapturingConsumer(this.builder, batch, this.fallbackBone, this.boneBoxes, this.localMatrix, this.defaultAvgRgb);

            this.consumers.add(consumer);

            return consumer;
        }


        void flush()
        {
            for (CapturingConsumer consumer : this.consumers)
            {
                consumer.flush();
            }

            this.consumers.clear();
        }
    }


    private static final class CapturingConsumer implements VertexConsumer
    {
        private final FormMeshSnapshot.Builder builder;
        private final int batchIndex;
        private final String fallbackBone;
        private final List<BoneBox> boneBoxes;
        private final Matrix4f localMatrix;
        private final int defaultAvgRgb;
        private final float[] vx = new float[4];
        private final float[] vy = new float[4];
        private final float[] vz = new float[4];
        private final float[] nx = new float[4];
        private final float[] ny = new float[4];
        private final float[] nz = new float[4];
        private final float[] u = new float[4];
        private final float[] v = new float[4];
        private final int[] argb = new int[4];
        private int count;
        private float curX;
        private float curY;
        private float curZ;
        private float curNx;
        private float curNy = 1F;
        private float curNz;
        private float curU;
        private float curV;
        private int curArgb = Colors.WHITE;
        private boolean hasVertex;


        CapturingConsumer(FormMeshSnapshot.Builder builder, int batchIndex, String fallbackBone, List<BoneBox> boneBoxes, Matrix4f localMatrix, int defaultAvgRgb)
        {
            this.builder = builder;
            this.batchIndex = batchIndex;
            this.fallbackBone = fallbackBone;
            this.boneBoxes = boneBoxes;
            this.localMatrix = localMatrix;
            this.defaultAvgRgb = defaultAvgRgb;
        }


        private void commitPending()
        {
            if (!this.hasVertex)
            {
                return;
            }

            this.hasVertex = false;

            Vector3f pos = this.localMatrix.transformPosition(new Vector3f(this.curX, this.curY, this.curZ));
            Vector3f nrm = this.localMatrix.transformDirection(new Vector3f(this.curNx, this.curNy, this.curNz));

            if (nrm.lengthSquared() > 1e-6F)
            {
                nrm.normalize();
            }

            this.vx[this.count] = pos.x;
            this.vy[this.count] = pos.y;
            this.vz[this.count] = pos.z;
            this.nx[this.count] = nrm.x;
            this.ny[this.count] = nrm.y;
            this.nz[this.count] = nrm.z;
            this.u[this.count] = this.curU;
            this.v[this.count] = this.curV;
            this.argb[this.count] = this.curArgb;
            this.count += 1;

            if (this.count == 4)
            {
                this.emitQuad();
            }
        }


        private void emitQuad()
        {
            float cx = (this.vx[0] + this.vx[1] + this.vx[2] + this.vx[3]) * 0.25F;
            float cy = (this.vy[0] + this.vy[1] + this.vy[2] + this.vy[3]) * 0.25F;
            float cz = (this.vz[0] + this.vz[1] + this.vz[2] + this.vz[3]) * 0.25F;
            int boneId = this.builder.bone(this.resolveBone(cx, cy, cz));
            int avgRgb = (this.argb[0] & 0xFFFFFF) == 0xFFFFFF ? this.defaultAvgRgb : sampleAverageRgb(this.argb[0]);

            this.builder.addTriangle(
                this.vx[0], this.vy[0], this.vz[0], this.vx[1], this.vy[1], this.vz[1], this.vx[2], this.vy[2], this.vz[2],
                this.nx[0], this.ny[0], this.nz[0], this.nx[1], this.ny[1], this.nz[1], this.nx[2], this.ny[2], this.nz[2],
                this.u[0], this.v[0], this.u[1], this.v[1], this.u[2], this.v[2],
                this.argb[0], this.batchIndex, boneId, avgRgb
            );
            this.builder.addTriangle(
                this.vx[0], this.vy[0], this.vz[0], this.vx[2], this.vy[2], this.vz[2], this.vx[3], this.vy[3], this.vz[3],
                this.nx[0], this.ny[0], this.nz[0], this.nx[2], this.ny[2], this.nz[2], this.nx[3], this.ny[3], this.nz[3],
                this.u[0], this.v[0], this.u[2], this.v[2], this.u[3], this.v[3],
                this.argb[0], this.batchIndex, boneId, avgRgb
            );
            this.count = 0;
        }


        private String resolveBone(float cx, float cy, float cz)
        {
            if (!this.fallbackBone.isEmpty())
            {
                return this.fallbackBone;
            }

            if (this.boneBoxes.isEmpty())
            {
                return "root";
            }

            String best = null;
            float bestDist = Float.POSITIVE_INFINITY;

            for (BoneBox box : this.boneBoxes)
            {
                if (box.contains(cx, cy, cz))
                {
                    float d = box.distSq(cx, cy, cz);

                    if (d < bestDist)
                    {
                        bestDist = d;
                        best = box.name;
                    }
                }
            }

            if (best != null)
            {
                return best;
            }

            for (BoneBox box : this.boneBoxes)
            {
                float d = box.distSq(cx, cy, cz);

                if (d < bestDist)
                {
                    bestDist = d;
                    best = box.name;
                }
            }

            return best == null ? "root" : best;
        }


        void flush()
        {
            this.commitPending();

            if (this.count == 3)
            {
                float cx = (this.vx[0] + this.vx[1] + this.vx[2]) / 3F;
                float cy = (this.vy[0] + this.vy[1] + this.vy[2]) / 3F;
                float cz = (this.vz[0] + this.vz[1] + this.vz[2]) / 3F;
                int boneId = this.builder.bone(this.resolveBone(cx, cy, cz));

                this.builder.addTriangle(
                    this.vx[0], this.vy[0], this.vz[0], this.vx[1], this.vy[1], this.vz[1], this.vx[2], this.vy[2], this.vz[2],
                    this.nx[0], this.ny[0], this.nz[0], this.nx[1], this.ny[1], this.nz[1], this.nx[2], this.ny[2], this.nz[2],
                    this.u[0], this.v[0], this.u[1], this.v[1], this.u[2], this.v[2],
                    this.argb[0], this.batchIndex, boneId, (this.argb[0] & 0xFFFFFF) == 0xFFFFFF ? this.defaultAvgRgb : sampleAverageRgb(this.argb[0])
                );
            }

            this.count = 0;
        }


        @Override
        public VertexConsumer vertex(float x, float y, float z)
        {
            this.commitPending();
            this.curX = x;
            this.curY = y;
            this.curZ = z;
            this.hasVertex = true;

            return this;
        }


        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha)
        {
            this.curArgb = ((alpha & 0xFF) << 24) | ((red & 0xFF) << 16) | ((green & 0xFF) << 8) | (blue & 0xFF);

            return this;
        }


        @Override
        public VertexConsumer texture(float u, float v)
        {
            this.curU = u;
            this.curV = v;

            return this;
        }


        @Override
        public VertexConsumer overlay(int u, int v)
        {
            return this;
        }


        @Override
        public VertexConsumer light(int u, int v)
        {
            return this;
        }


        @Override
        public VertexConsumer normal(float x, float y, float z)
        {
            this.curNx = x;
            this.curNy = y;
            this.curNz = z;

            return this;
        }
    }
}
