package mchorse.bbs_mod.lezylight;

import net.minecraft.util.math.BlockPos;
import org.joml.Matrix4f;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * One light source for one frame in absolute world space, pooled by {@link LightRegistry}.
 */
public class Light
{
    /**
     * Maximum number of actor-fitted shadow maps one lamp can carry.
     */
    public static final int ACTOR_SLOTS = 4;

    private static final float CAUSTIC_WRAP = (float) (1000D * Math.PI / 3D);
    private static final Light DEFAULTS = new Light();

    private static float effectSeconds;

    public Object key;
    public Type type = Type.POINT;

    public double x;
    public double y;
    public double z;

    public float dirX;
    public float dirY = -1F;
    public float dirZ;
    public float upX;
    public float upY;
    public float upZ = 1F;

    public float r = 1F;
    public float g = 1F;
    public float b = 1F;
    public float intensity = 1F;
    public float range = 12F;
    public float sourceRadius;
    public int falloffMode;

    public float cosOuter = 0.7F;
    public float cosInner = 0.85F;
    public float coneScaleX = 1F;
    public float coneScaleY = 1F;

    public AreaShape areaShape = AreaShape.RECT;
    public float width = 1F;
    public float height = 1F;
    public float thickness = 0.1F;
    public boolean twoSided;
    public float spread = 1F;
    public float barnTop;
    public float barnBottom;
    public float barnLeft;
    public float barnRight;
    public float barnSoftness;

    public boolean hemisphere;
    public boolean boxVolume;
    public float sizeX = 8F;
    public float sizeY = 4F;
    public float sizeZ = 8F;
    public float edgeFalloff = 0.35F;
    public float groundR = 0.25F;
    public float groundG = 0.22F;
    public float groundB = 0.18F;
    public float occlusion = 1F;

    public boolean shadows = true;
    public float shadowSoft;
    public boolean affectBlocks = true;
    public boolean affectEntities = true;

    public float volumetric;
    public float haze;
    public float dust;
    public float dustSize = 1F;
    public BlockPos sourceBlock;
    public String formId;

    public float dispersion;
    public float dispersionScale = 1F;
    public float bounce;

    public float waterDist = -1F;
    public float waterY;
    public boolean reflected;

    public float flare;
    public int flareStyle;

    public float translucency;
    public int iesProfile;

    public float rim;
    public float rimWidth = 0.35F;
    public float specRim = 1F;

    public float outline;
    public float outlineWidth = 2F;
    public float outlineInner;
    public int outlineTarget;
    public int outlineBlend;
    public float outlineBlur = 0.3F;

    public boolean cel;
    public float celSoftness = 0.03F;
    public float celShadowShift = 0.6F;
    public float celShadowLevel = 0.22F;

    public float flicker;
    public float flickerSpeed = 1F;

    public final Set<String> groups = new HashSet<>();
    public boolean groupFilter;

    public int shadowTile = -1;
    public final Matrix4f shadowMatrix = new Matrix4f();

    public final int[] actorTile = {-1, -1, -1, -1};
    public final float[] actorNear = new float[ACTOR_SLOTS];
    public final float[] actorFar = new float[ACTOR_SLOTS];
    public final float[] actorTan = new float[ACTOR_SLOTS];
    public final Matrix4f[] actorMatrix = {new Matrix4f(), new Matrix4f(), new Matrix4f(), new Matrix4f()};
    public float cachedImportance;


    /**
     * Updates the shared world-time effect clock in seconds.
     */
    public static void updateEffectClock(float seconds)
    {
        effectSeconds = seconds;
    }


    /**
     * Returns the caustic phase wrapped at a period aligned with shader frequency multipliers.
     */
    public static float dispersionPhase()
    {
        return effectSeconds % CAUSTIC_WRAP;
    }


    /**
     * Returns the raw effect clock in seconds.
     */
    public static float effectClock()
    {
        return effectSeconds;
    }


    /**
     * Caps emitting bulb radius to at most half the light's range.
     */
    public static float capSourceRadius(float sourceRadius, float range)
    {
        return Math.min(sourceRadius, range * 0.5F);
    }


    /**
     * Returns the effective source radius capped against range.
     */
    public float effectiveSourceRadius()
    {
        return capSourceRadius(this.sourceRadius, this.range);
    }


    /**
     * Resets all fields to defaults so a pooled instance never leaks prior frame state.
     */
    public Light reset()
    {
        this.copyFrom(DEFAULTS);
        this.shadowTile = -1;
        Arrays.fill(this.actorTile, -1);

        return this;
    }


    /**
     * Copies authored and effect state from {@code other} into this instance.
     */
    public Light copyFrom(Light other)
    {
        this.key = other.key;
        this.type = other.type;
        this.x = other.x;
        this.y = other.y;
        this.z = other.z;
        this.dirX = other.dirX;
        this.dirY = other.dirY;
        this.dirZ = other.dirZ;
        this.upX = other.upX;
        this.upY = other.upY;
        this.upZ = other.upZ;
        this.r = other.r;
        this.g = other.g;
        this.b = other.b;
        this.intensity = other.intensity;
        this.range = other.range;
        this.sourceRadius = other.sourceRadius;
        this.falloffMode = other.falloffMode;
        this.cosOuter = other.cosOuter;
        this.cosInner = other.cosInner;
        this.coneScaleX = other.coneScaleX;
        this.coneScaleY = other.coneScaleY;
        this.areaShape = other.areaShape;
        this.width = other.width;
        this.height = other.height;
        this.thickness = other.thickness;
        this.twoSided = other.twoSided;
        this.spread = other.spread;
        this.barnTop = other.barnTop;
        this.barnBottom = other.barnBottom;
        this.barnLeft = other.barnLeft;
        this.barnRight = other.barnRight;
        this.barnSoftness = other.barnSoftness;
        this.hemisphere = other.hemisphere;
        this.boxVolume = other.boxVolume;
        this.sizeX = other.sizeX;
        this.sizeY = other.sizeY;
        this.sizeZ = other.sizeZ;
        this.edgeFalloff = other.edgeFalloff;
        this.groundR = other.groundR;
        this.groundG = other.groundG;
        this.groundB = other.groundB;
        this.occlusion = other.occlusion;
        this.shadows = other.shadows;
        this.shadowSoft = other.shadowSoft;
        this.affectBlocks = other.affectBlocks;
        this.affectEntities = other.affectEntities;
        this.volumetric = other.volumetric;
        this.haze = other.haze;
        this.dust = other.dust;
        this.dustSize = other.dustSize;
        this.sourceBlock = other.sourceBlock;
        this.formId = other.formId;
        this.dispersion = other.dispersion;
        this.dispersionScale = other.dispersionScale;
        this.bounce = other.bounce;
        this.waterDist = other.waterDist;
        this.waterY = other.waterY;
        this.reflected = other.reflected;
        this.flare = other.flare;
        this.flareStyle = other.flareStyle;
        this.translucency = other.translucency;
        this.iesProfile = other.iesProfile;
        this.rim = other.rim;
        this.rimWidth = other.rimWidth;
        this.specRim = other.specRim;
        this.outline = other.outline;
        this.outlineWidth = other.outlineWidth;
        this.outlineBlur = other.outlineBlur;
        this.outlineInner = other.outlineInner;
        this.outlineTarget = other.outlineTarget;
        this.outlineBlend = other.outlineBlend;
        this.cel = other.cel;
        this.celSoftness = other.celSoftness;
        this.celShadowShift = other.celShadowShift;
        this.celShadowLevel = other.celShadowLevel;
        this.flicker = other.flicker;
        this.flickerSpeed = other.flickerSpeed;
        this.groups.clear();
        this.groups.addAll(other.groups);
        this.groupFilter = other.groupFilter;

        return this;
    }


    /**
     * Sets the cone cosines from full outer/inner angles in degrees.
     */
    public void setCone(float outerDegrees, float innerDegrees)
    {
        float outer = Math.max(1F, Math.min(179F, outerDegrees));
        float inner = Math.max(0F, Math.min(outer, innerDegrees));

        this.cosOuter = (float) Math.cos(Math.toRadians(outer * 0.5F));
        this.cosInner = (float) Math.cos(Math.toRadians(inner * 0.5F));
    }


    /**
     * Normalises the direction vector, falling back to straight down when degenerate.
     */
    public void normaliseDirection()
    {
        float len = (float) Math.sqrt(this.dirX * this.dirX + this.dirY * this.dirY + this.dirZ * this.dirZ);

        if (len < 1.0E-6F)
        {
            this.dirX = 0F;
            this.dirY = -1F;
            this.dirZ = 0F;

            return;
        }

        this.dirX /= len;
        this.dirY /= len;
        this.dirZ /= len;
    }


    /**
     * Returns whether this light restricts illumination or shadows to specific actor categories.
     */
    public boolean isGroupFiltered()
    {
        return this.groupFilter && !this.groups.isEmpty();
    }


    /**
     * Returns screen-independent importance for prioritizing lights within backend limits.
     */
    public float importance(double camX, double camY, double camZ)
    {
        if (this.type == Type.AMBIENT)
        {
            return Float.MAX_VALUE;
        }

        double dx = this.x - camX;
        double dy = this.y - camY;
        double dz = this.z - camZ;
        double distSq = dx * dx + dy * dy + dz * dz;

        if (distSq > (double) this.range * this.range)
        {
            return 0F;
        }

        return (float) (this.intensity / (1D + distSq));
    }


    /**
     * Light emitter categories.
     */
    public enum Type
    {
        POINT,
        SPOT,
        AREA,
        AMBIENT
    }


    /**
     * Emitter geometry for {@link Type#AREA}.
     */
    public enum AreaShape
    {
        RECT,
        DISC,
        TUBE,
        SPHERE
    }
}
