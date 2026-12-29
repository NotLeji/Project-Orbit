package mchorse.bbs_mod.vfx;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.tracks.TrackContext;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.film.replays.tracks.behaviours.PropertyTrack;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.forms.forms.lights.PointLightForm;
import mchorse.bbs_mod.physics.destruction.FormDestructionConfig;
import mchorse.bbs_mod.physics.destruction.FormDestructionState;
import mchorse.bbs_mod.physics.destruction.FormDestructions;
import mchorse.bbs_mod.physics.forms.PhysicsForms;
import mchorse.bbs_mod.physics.forms.PhysicsType;
import mchorse.bbs_mod.physics.structure.StructureDestruction;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.vfx.destruction.MeshFractureEngine;
import mchorse.bbs_mod.vfx.forms.DestructionBoxForm;
import mchorse.bbs_mod.vfx.forms.FormDestructionProperties;
import org.joml.Matrix4f;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Headless tests for Issue #138: FormDestructionProperties, FormDestructions, and MeshFractureEngine.
 */
public final class FormDestructionTest
{
    private static int checks;


    public static void main(String[] args) throws Exception
    {
        testSupportMatrix();
        testPropertiesDefaultsAndPresets();
        testKeyframeableDestructionTrack();
        testPhysicsDestructionConfigAndTypes();
        testFormDestructionState();
        testFractureVoronoiAndVoxelAndPolygonAndParticles();
        testFractureLimbAndFallback();
        testFractureDenseMeshGuard();
        testDeterminism();

        System.out.println("FormDestructionTest: " + checks + " checks passed");
    }


    private static void testSupportMatrix() throws Exception
    {
        Field f = Unsafe.class.getDeclaredField("theUnsafe");

        f.setAccessible(true);

        Unsafe unsafe = (Unsafe) f.get(null);

        assertTrue(FormDestructionProperties.supportsFormDestruction(new ModelForm()), "ModelForm supported");
        assertTrue(FormDestructionProperties.supportsFormDestruction(new MobForm()), "MobForm supported");
        assertTrue(FormDestructionProperties.supportsFormDestruction((BlockForm) unsafe.allocateInstance(BlockForm.class)), "BlockForm supported");
        assertTrue(FormDestructionProperties.supportsFormDestruction((ItemForm) unsafe.allocateInstance(ItemForm.class)), "ItemForm supported");
        assertTrue(FormDestructionProperties.supportsFormDestruction(new StructureForm()), "StructureForm supported");
        assertTrue(FormDestructionProperties.supportsFormDestruction(new BillboardForm()), "BillboardForm supported");
        assertTrue(FormDestructionProperties.supportsFormDestruction(new ExtrudedForm()), "ExtrudedForm supported");
        assertTrue(FormDestructionProperties.supportsFormDestruction(new LabelForm()), "LabelForm supported");
        assertTrue(FormDestructionProperties.supportsFormDestruction(new VideoForm()), "VideoForm supported");

        assertTrue(!FormDestructionProperties.supportsFormDestruction(new PointLightForm()), "PointLightForm excluded");
        assertTrue(!FormDestructionProperties.supportsFormDestruction(new AnchorForm()), "AnchorForm excluded");
        assertTrue(!FormDestructionProperties.supportsFormDestruction(new DestructionBoxForm()), "DestructionBoxForm excluded");
    }


    private static void testPropertiesDefaultsAndPresets()
    {
        ModelForm form = new ModelForm();
        FormDestructionProperties props = form.vfxDestruction();

        assertTrue(props.isDefault(), "Default properties flagged default");
        assertTrue(props.physExplosionStrength.get() == 10F, "Default explosion strength ready when toggled on");
        assertTrue(props.effectiveExplosionStrength() == 0F, "Explosion effective strength 0 while disabled");
        assertTrue(!props.isWorthStoring(), "Default properties skipped on persist");
        assertTrue(!props.isVisible(), "Disabled properties hidden from timeline");

        for (FormDestructionProperties.Preset preset : FormDestructionProperties.Preset.values())
        {
            props.applyPreset(preset);
            assertTrue(props.enabled.get(), "Preset enables destruction: " + preset);
            assertTrue(props.isWorthStoring(), "Preset worth storing: " + preset);
            assertTrue(props.preset.get() == preset.ordinal(), "Preset index recorded: " + preset);
        }

        props.applyPreset(FormDestructionProperties.Preset.CINEMATIC_BLAST);
        props.customInnerColor.set(true);
        props.innerColor.set(Color.rgb(0xB81D24));
        assertTrue(props.physExplosionEnabled.get(), "Cinematic blast enables explosion");
        assertTrue(props.physExplosionStrength.get() > 0F, "Cinematic blast explosion strength > 0");
        assertTrue(props.shatterParticles.get(), "Cinematic blast enables dust burst");

        MapType saved = (MapType) props.toData();
        FormDestructionProperties restored = new FormDestructionProperties("vfx_destruction");

        restored.fromData(saved);
        assertTrue(restored.enabled.get(), "Round-trip enabled");
        assertTrue(restored.customInnerColor.get(), "Round-trip customInnerColor");
        assertTrue((restored.innerColor.get().getRGBColor() & 0xFFFFFF) == 0xB81D24, "Round-trip flesh red innerColor");
        assertTrue(restored.fractureStyle.get().intValue() == props.fractureStyle.get().intValue(), "Round-trip fractureStyle");
        assertTrue(restored.pieceCount.get().intValue() == props.pieceCount.get().intValue(), "Round-trip pieceCount");
        assertTrue(Math.abs(restored.physExplosionStrength.get() - props.physExplosionStrength.get()) < 1e-4F, "Round-trip explosion strength");

        props.innerColor.set(Color.rgb(0x22CC44));
        FormDestructionProperties greenRestored = new FormDestructionProperties("vfx_destruction");

        greenRestored.fromData((MapType) props.toData());
        assertTrue((greenRestored.innerColor.get().getRGBColor() & 0xFFFFFF) == 0x22CC44, "Round-trip alien green innerColor");
    }


    private static void testKeyframeableDestructionTrack() throws Exception
    {
        ModelForm form = new ModelForm();
        PointLightForm light = new PointLightForm();
        FormProperties tracks = new FormProperties("properties");
        TrackId tid = TrackId.property("", "vfx_destruction:destruction");

        assertTrue(tracks.getOrCreate(form, tid) == null, "Disabled form hides destruction track");

        form.vfxDestruction().enabled.set(true);
        assertTrue(tracks.getOrCreate(light, tid) == null, "Unsupported form hides destruction track");

        KeyframeChannel channel = tracks.getOrCreate(form, tid);

        assertTrue(channel != null, "Enabled form exposes vfx_destruction:destruction track");

        form.vfxDestruction().destruction.set(0.2F);
        channel.insert(0F, 0F);
        channel.insert(20F, 1F);

        PropertyTrack track = new PropertyTrack();
        TrackContext ctx = TrackContext.of(form);

        track.apply(ctx, tid, channel, 10F, 1F);
        assertTrue(Math.abs(form.vfxDestruction().destruction.get() - 0.5F) < 1e-3F, "PropertyTrack drives destruction at midpoint");

        track.reset(form, tid);
        assertTrue(Math.abs(form.vfxDestruction().destruction.get() - 0.2F) < 1e-3F, "PropertyTrack reset restores base destruction");

        Method canPersist = Form.class.getDeclaredMethod("canPersist", BaseValue.class);

        canPersist.setAccessible(true);
        assertTrue(!(Boolean) canPersist.invoke(form, form.getBasic("vfx_destruction:destruction")), "Duplicate alias key is not persisted");
        assertTrue((Boolean) canPersist.invoke(form, form.vfxDestruction()), "vfx_destruction group remains persisted source of truth");
    }


    private static void testPhysicsDestructionConfigAndTypes() throws Exception
    {
        Field f = Unsafe.class.getDeclaredField("theUnsafe");

        f.setAccessible(true);

        Unsafe unsafe = (Unsafe) f.get(null);
        ModelForm model = new ModelForm();
        MobForm mob = new MobForm();
        BlockForm block = (BlockForm) unsafe.allocateInstance(BlockForm.class);
        StructureForm structure = new StructureForm();

        assertTrue(FormDestructions.supportsSubModes(model), "ModelForm supports player/mob sub-modes");
        assertTrue(FormDestructions.supportsSubModes(mob), "MobForm supports player/mob sub-modes");
        assertTrue(!FormDestructions.supportsSubModes(block), "BlockForm does not support limb/ragdoll sub-modes");

        PhysicsForms.setType(model, PhysicsType.DESTRUCTION);
        assertTrue(PhysicsForms.getType(model) == PhysicsType.DESTRUCTION, "ModelForm accepts DESTRUCTION");
        assertTrue(PhysicsForms.isSimulated(model), "ModelForm destruction is simulated");
        assertTrue(FormDestructions.isEnabled(model), "FormDestructions enabled on ModelForm");
        assertTrue(!StructureDestruction.isEnabled(model), "StructureDestruction disabled on ModelForm");

        FormDestructionConfig cfg = FormDestructionConfig.DEFAULT
            .withSubMode(FormDestructionConfig.SubMode.RAGDOLL_SHATTER)
            .withBreakStrength(5.5F)
            .withShatterStrength(11F)
            .withPieceCount(200)
            .withLimbSubShatter(true);

        FormDestructions.set(model, cfg);
        FormDestructionConfig read = FormDestructions.get(model);

        assertTrue(read.subMode() == FormDestructionConfig.SubMode.RAGDOLL_SHATTER, "SubMode round-trip");
        assertTrue(Math.abs(read.breakStrength() - 5.5F) < 1e-4F, "breakStrength round-trip");
        assertTrue(Math.abs(read.shatterStrength() - 11F) < 1e-4F, "shatterStrength round-trip");
        assertTrue(read.pieceCount() == FormDestructions.MAX_LIVE_BODIES, "Live body cap enforced at 128");
        assertTrue(read.limbSubShatter(), "limbSubShatter round-trip");

        PhysicsForms.setType(structure, PhysicsType.DESTRUCTION);
        assertTrue(PhysicsForms.getType(structure) == PhysicsType.DESTRUCTION, "StructureForm keeps DESTRUCTION");
        assertTrue(!FormDestructions.isEnabled(structure), "StructureForm stays on StructureDestruction");
        assertTrue(StructureDestruction.isEnabled(structure), "StructureDestruction enabled on StructureForm");
    }


    private static void testFormDestructionState()
    {
        FormDestructionState state = new FormDestructionState(
            FormDestructionConfig.SubMode.LIMB_DISMEMBER,
            List.of("head", "body"),
            new Vector3f[] {new Vector3f(0F, 1.5F, 0F), new Vector3f(0F, 1F, 0F)}
        );

        state.renderFrame(new Matrix4f().identity());
        assertTrue(!state.isBroken(), "Fresh state is intact");
        assertTrue(state.count() == 2, "Piece count matches");
    }


    private static void testFractureVoronoiAndVoxelAndPolygonAndParticles()
    {
        MeshFractureEngine.RawMesh cube = buildUnitCubeMesh(0, 0xCC4422);

        List<MeshFractureEngine.FractureShard> voronoi = MeshFractureEngine.fracture(cube, FormDestructionProperties.STYLE_VORONOI, 12, 7, 0.25F);
        assertTrue(voronoi.size() >= 4, "Voronoi produces multiple shards: " + voronoi.size());
        assertValidShards(voronoi, true, "Voronoi");

        List<MeshFractureEngine.FractureShard> voxel = MeshFractureEngine.fracture(cube, FormDestructionProperties.STYLE_VOXEL, 16, 3, 0F);
        assertTrue(voxel.size() >= 4, "Voxel produces multiple shards: " + voxel.size());
        assertValidShards(voxel, true, "Voxel");

        List<MeshFractureEngine.FractureShard> poly = MeshFractureEngine.fracture(cube, FormDestructionProperties.STYLE_POLYGON, 16, 5, 0.2F);
        assertTrue(poly.size() >= 4, "Polygon produces multiple shards: " + poly.size());
        assertValidShards(poly, true, "Polygon");

        List<MeshFractureEngine.FractureShard> particles = MeshFractureEngine.fracture(cube, FormDestructionProperties.STYLE_PARTICLES, 64, 9, 0.5F);
        assertTrue(particles.size() == 64, "Particles produces exact requested pebble count: " + particles.size());
        assertValidShards(particles, false, "Particles");
    }


    private static void testFractureLimbAndFallback()
    {
        List<MeshFractureEngine.RawTriangle> multi = new ArrayList<>();

        multi.addAll(buildBoxTriangles(-0.25F, 1.4F, -0.25F, 0.25F, 1.9F, 0.25F, 0, 0xE0B090));
        multi.addAll(buildBoxTriangles(-0.25F, 0.7F, -0.15F, 0.25F, 1.4F, 0.15F, 1, 0x3366CC));
        multi.addAll(buildBoxTriangles(-0.5F, 0.7F, -0.15F, -0.25F, 1.4F, 0.15F, 2, 0x3366CC));

        MeshFractureEngine.RawMesh rigged = new MeshFractureEngine.RawMesh(multi, List.of("head", "body", "left_arm"));
        List<MeshFractureEngine.FractureShard> limbs = MeshFractureEngine.fracture(rigged, FormDestructionProperties.STYLE_LIMB, 12, 1, 0F);

        assertTrue(limbs.size() == 3, "Limb style produces 3 bone shards: " + limbs.size());
        assertTrue(limbs.get(0).boneId() == 0 && limbs.get(1).boneId() == 1 && limbs.get(2).boneId() == 2, "Bone ids preserved");
        assertTrue(!limbs.get(0).caps().isEmpty() && limbs.get(0).caps().get(0).y0() < 1.4F, "Head cap sits below head at neck");
        assertTrue(!limbs.get(1).caps().isEmpty() && limbs.get(1).caps().get(0).y0() > 1.4F, "Body cap offset above top seam");
        assertTrue(!limbs.get(2).caps().isEmpty() && limbs.get(2).caps().get(0).y0() > 1.4F, "Limb cap offset above top seam");

        MeshFractureEngine.RawMesh unrigged = buildUnitCubeMesh(0, 0x888888);
        List<MeshFractureEngine.FractureShard> fallback = MeshFractureEngine.fracture(unrigged, FormDestructionProperties.STYLE_LIMB, 12, 1, 0F);

        assertTrue(fallback.size() >= 4, "Unrigged limb style falls back to Voronoi: " + fallback.size());
    }


    private static void testFractureDenseMeshGuard()
    {
        List<MeshFractureEngine.RawTriangle> dense = new ArrayList<>(12_600);

        for (int i = 0; i < 1050; i++)
        {
            float ox = (i % 15) * 0.2F;
            float oy = ((i / 15) % 10) * 0.2F;
            float oz = (i / 150) * 0.2F;

            dense.addAll(buildBoxTriangles(ox, oy, oz, ox + 0.15F, oy + 0.15F, oz + 0.15F, 0, 0x99AA77));
        }

        MeshFractureEngine.RawMesh mesh = new MeshFractureEngine.RawMesh(dense, List.of("root"));
        long start = System.currentTimeMillis();
        List<MeshFractureEngine.FractureShard> shards = MeshFractureEngine.fracture(mesh, FormDestructionProperties.STYLE_VORONOI, 24, 2, 0.1F);
        long elapsed = System.currentTimeMillis() - start;

        assertTrue(shards.size() >= 4, "Dense mesh guard returns shards: " + shards.size());
        assertTrue(elapsed < 5000L, "Dense mesh guard stays fast: " + elapsed + "ms");
    }


    private static void testDeterminism()
    {
        MeshFractureEngine.RawMesh cube = buildUnitCubeMesh(0, 0x55AAFF);
        List<MeshFractureEngine.FractureShard> a = MeshFractureEngine.fracture(cube, FormDestructionProperties.STYLE_VORONOI, 16, 42, 0.3F);
        List<MeshFractureEngine.FractureShard> b = MeshFractureEngine.fracture(cube, FormDestructionProperties.STYLE_VORONOI, 16, 42, 0.3F);

        assertTrue(a.size() == b.size(), "Deterministic shard count");

        for (int i = 0; i < a.size(); i++)
        {
            assertTrue(Math.abs(a.get(i).cx() - b.get(i).cx()) < 1e-6F, "Deterministic cx at " + i);
            assertTrue(a.get(i).exterior().size() == b.get(i).exterior().size(), "Deterministic exterior count at " + i);
            assertTrue(a.get(i).caps().size() == b.get(i).caps().size(), "Deterministic cap count at " + i);
        }
    }


    private static void assertValidShards(List<MeshFractureEngine.FractureShard> shards, boolean expectCaps, String label)
    {
        int totalCaps = 0;
        float capEps = 0.03F;

        for (MeshFractureEngine.FractureShard s : shards)
        {
            assertTrue(!s.exterior().isEmpty(), label + " shard has exterior tris");
            assertTrue(Float.isFinite(s.cx()) && Float.isFinite(s.cy()) && Float.isFinite(s.cz()), label + " finite centroid");
            assertTrue(s.hx() > 0F && s.hy() > 0F && s.hz() > 0F, label + " positive half extents");

            float minX = Float.POSITIVE_INFINITY;
            float minY = Float.POSITIVE_INFINITY;
            float minZ = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY;
            float maxY = Float.NEGATIVE_INFINITY;
            float maxZ = Float.NEGATIVE_INFINITY;

            for (MeshFractureEngine.RawTriangle tri : s.exterior())
            {
                minX = Math.min(minX, Math.min(tri.x0(), Math.min(tri.x1(), tri.x2())));
                minY = Math.min(minY, Math.min(tri.y0(), Math.min(tri.y1(), tri.y2())));
                minZ = Math.min(minZ, Math.min(tri.z0(), Math.min(tri.z1(), tri.z2())));
                maxX = Math.max(maxX, Math.max(tri.x0(), Math.max(tri.x1(), tri.x2())));
                maxY = Math.max(maxY, Math.max(tri.y0(), Math.max(tri.y1(), tri.y2())));
                maxZ = Math.max(maxZ, Math.max(tri.z0(), Math.max(tri.z1(), tri.z2())));
            }

            for (MeshFractureEngine.RawTriangle cap : s.caps())
            {
                assertCapVertexInBounds(cap.x0(), cap.y0(), cap.z0(), minX, minY, minZ, maxX, maxY, maxZ, capEps, label);
                assertCapVertexInBounds(cap.x1(), cap.y1(), cap.z1(), minX, minY, minZ, maxX, maxY, maxZ, capEps, label);
                assertCapVertexInBounds(cap.x2(), cap.y2(), cap.z2(), minX, minY, minZ, maxX, maxY, maxZ, capEps, label);
            }

            totalCaps += s.caps().size();
        }

        if (expectCaps)
        {
            assertTrue(totalCaps > 0, label + " generates solid interior cap triangles");
        }
    }


    private static void assertCapVertexInBounds(float x, float y, float z,
        float minX, float minY, float minZ, float maxX, float maxY, float maxZ, float eps, String label)
    {
        boolean inside = x >= minX - eps && x <= maxX + eps
            && y >= minY - eps && y <= maxY + eps
            && z >= minZ - eps && z <= maxZ + eps;

        assertTrue(inside, label + " cap vertex within shard exterior AABB");
    }


    private static MeshFractureEngine.RawMesh buildUnitCubeMesh(int boneId, int rgb)
    {
        return new MeshFractureEngine.RawMesh(buildBoxTriangles(-0.5F, 0F, -0.5F, 0.5F, 1F, 0.5F, boneId, rgb), List.of("root"));
    }


    private static List<MeshFractureEngine.RawTriangle> buildBoxTriangles(float x0, float y0, float z0, float x1, float y1, float z1, int boneId, int rgb)
    {
        int argb = 0xFF000000 | rgb;
        List<MeshFractureEngine.RawTriangle> out = new ArrayList<>(12);

        addQuad(out, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0F, 0F, 1F, argb, boneId, rgb);
        addQuad(out, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0F, 0F, -1F, argb, boneId, rgb);
        addQuad(out, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1F, 0F, 0F, argb, boneId, rgb);
        addQuad(out, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1F, 0F, 0F, argb, boneId, rgb);
        addQuad(out, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0F, 1F, 0F, argb, boneId, rgb);
        addQuad(out, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0F, -1F, 0F, argb, boneId, rgb);

        return out;
    }


    private static void addQuad(List<MeshFractureEngine.RawTriangle> out,
        float x0, float y0, float z0, float x1, float y1, float z1,
        float x2, float y2, float z2, float x3, float y3, float z3,
        float nx, float ny, float nz, int argb, int boneId, int rgb)
    {
        out.add(new MeshFractureEngine.RawTriangle(x0, y0, z0, x1, y1, z1, x2, y2, z2, nx, ny, nz, nx, ny, nz, nx, ny, nz, 0F, 0F, 1F, 0F, 1F, 1F, argb, 0, boneId, rgb));
        out.add(new MeshFractureEngine.RawTriangle(x0, y0, z0, x2, y2, z2, x3, y3, z3, nx, ny, nz, nx, ny, nz, nx, ny, nz, 0F, 0F, 1F, 1F, 0F, 1F, argb, 0, boneId, rgb));
    }


    private static void assertTrue(boolean condition, String message)
    {
        checks += 1;

        if (!condition)
        {
            throw new AssertionError("FAILED: " + message);
        }
    }
}
