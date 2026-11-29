package mchorse.bbs_mod.cubic.render.vao;

/**
 * Вершинные атрибуты (могут измениться в зависимости от версии игры или Iris, см. индексы в {@link net.irisshaders.iris.vertices.IrisVertexFormats})
 */
public class Attributes
{
    /* Vanilla attributes */
    public static final int POSITION = 0;
    public static final int COLOR = 1;
    public static final int TEXTURE_UV = 2;
    public static final int OVERLAY_UV = 3;
    public static final int LIGHTMAP_UV = 4;
    public static final int NORMAL = 5;

    /* Iris 1.21.1 IrisVertexFormats.ENTITY attributes:
     * 6 - Entity ID (iris_Entity)
     * 7 - Mid Texture UV (mc_midTexCoord)
     * 8 - Tangents (at_tangent)
     */
    public static final int MID_TEXTURE_UV = 7;
    public static final int TANGENTS = 8;
}
