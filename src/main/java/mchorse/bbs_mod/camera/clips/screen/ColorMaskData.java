package mchorse.bbs_mod.camera.clips.screen;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Keyframable list of 2D screen-space masks (Ellipse, Rectangle, Linear Gradient, and Pen/Bezier paths)
 * for {@link ColorClip}.
 */
public class ColorMaskData
{
    public static final int MAX_PATH_POINTS = 128;

    private final List<MaskEntry> masks = new ArrayList<>();


    public static void autoSmoothNodes(List<BezierNode> nodes, boolean closed)
    {
        for (int i = 0; i < nodes.size(); i++)
        {
            applyNodeSmoothness(nodes, i, closed, 1F);
        }
    }


    public static void autoSmoothNode(List<BezierNode> nodes, int index, boolean closed)
    {
        applyNodeSmoothness(nodes, index, closed, 1F);
    }


    public static void applyNodeSmoothness(List<BezierNode> nodes, int index, boolean closed, float smoothness)
    {
        int n = nodes.size();

        if (n == 0 || index < 0 || index >= n)
        {
            return;
        }

        BezierNode cur = nodes.get(index);
        float s = MathUtils.clamp(smoothness, 0F, 2F);

        if (s <= 1.0e-4F || n < 2)
        {
            cur.makeCorner();
            cur.smoothness = s;

            return;
        }

        BezierNode prev = nodes.get((index - 1 + n) % n);
        BezierNode next = nodes.get((index + 1) % n);

        if (!closed && index == 0)
        {
            prev = cur;
        }
        else if (!closed && index == n - 1)
        {
            next = cur;
        }

        float tx = (next.x - prev.x) * 0.2F * s;
        float ty = (next.y - prev.y) * 0.2F * s;

        cur.inX = -tx;
        cur.inY = -ty;
        cur.outX = tx;
        cur.outY = ty;
        cur.smooth = true;
        cur.smoothness = s;
    }


    public List<MaskEntry> getMasks()
    {
        return this.masks;
    }


    public boolean isEmpty()
    {
        return this.masks.isEmpty();
    }


    public boolean hasRenderableMasks()
    {
        for (MaskEntry entry : this.masks)
        {
            if (entry.isRenderable())
            {
                return true;
            }
        }

        return false;
    }


    public ColorMaskData copy()
    {
        ColorMaskData copy = new ColorMaskData();

        for (MaskEntry entry : this.masks)
        {
            copy.masks.add(entry.copy());
        }

        return copy;
    }


    public void fromData(BaseType data)
    {
        this.masks.clear();

        if (!(data instanceof ListType list))
        {
            return;
        }

        for (BaseType element : list)
        {
            if (element instanceof MapType map)
            {
                MaskEntry entry = new MaskEntry();

                entry.fromData(map);
                this.masks.add(entry);
            }
        }
    }


    public BaseType toData()
    {
        ListType list = new ListType();

        for (MaskEntry entry : this.masks)
        {
            list.add(entry.toData());
        }

        return list;
    }


    @Override
    public boolean equals(Object obj)
    {
        if (this == obj)
        {
            return true;
        }

        if (!(obj instanceof ColorMaskData other))
        {
            return false;
        }

        return Objects.equals(this.masks, other.masks);
    }


    @Override
    public int hashCode()
    {
        return Objects.hash(this.masks);
    }


    public static class BezierNode
    {
        public float x;
        public float y;
        public float inX;
        public float inY;
        public float outX;
        public float outY;
        public boolean smooth;
        public float smoothness;


        public BezierNode()
        {}


        public BezierNode(float x, float y)
        {
            this.x = x;
            this.y = y;
        }


        public BezierNode(float x, float y, float inX, float inY, float outX, float outY, boolean smooth)
        {
            this(x, y, inX, inY, outX, outY, smooth, smooth ? 1F : 0F);
        }


        public BezierNode(float x, float y, float inX, float inY, float outX, float outY, boolean smooth, float smoothness)
        {
            this.x = x;
            this.y = y;
            this.inX = inX;
            this.inY = inY;
            this.outX = outX;
            this.outY = outY;
            this.smooth = smooth;
            this.smoothness = smoothness;
        }


        public BezierNode copy()
        {
            return new BezierNode(this.x, this.y, this.inX, this.inY, this.outX, this.outY, this.smooth, this.smoothness);
        }


        public void makeCorner()
        {
            this.inX = 0F;
            this.inY = 0F;
            this.outX = 0F;
            this.outY = 0F;
            this.smooth = false;
            this.smoothness = 0F;
        }


        public MapType toData()
        {
            MapType map = new MapType();

            map.putFloat("x", this.x);
            map.putFloat("y", this.y);
            map.putFloat("inX", this.inX);
            map.putFloat("inY", this.inY);
            map.putFloat("outX", this.outX);
            map.putFloat("outY", this.outY);
            map.putBool("smooth", this.smooth);
            map.putFloat("smoothness", this.smoothness);

            return map;
        }


        public void fromData(MapType map)
        {
            this.x = map.getFloat("x");
            this.y = map.getFloat("y");
            this.inX = map.getFloat("inX");
            this.inY = map.getFloat("inY");
            this.outX = map.getFloat("outX");
            this.outY = map.getFloat("outY");
            this.smooth = map.getBool("smooth");
            this.smoothness = map.has("smoothness") ? MathUtils.clamp(map.getFloat("smoothness"), 0F, 2F) : (this.smooth ? 1F : 0F);
        }


        @Override
        public boolean equals(Object obj)
        {
            if (this == obj)
            {
                return true;
            }

            if (!(obj instanceof BezierNode o))
            {
                return false;
            }

            return Float.compare(this.x, o.x) == 0
                && Float.compare(this.y, o.y) == 0
                && Float.compare(this.inX, o.inX) == 0
                && Float.compare(this.inY, o.inY) == 0
                && Float.compare(this.outX, o.outX) == 0
                && Float.compare(this.outY, o.outY) == 0
                && this.smooth == o.smooth
                && Float.compare(this.smoothness, o.smoothness) == 0;
        }


        @Override
        public int hashCode()
        {
            return Objects.hash(this.x, this.y, this.inX, this.inY, this.outX, this.outY, this.smooth, this.smoothness);
        }
    }


    public static class MaskEntry
    {
        public String name = "Mask";
        public boolean enabled = true;
        public ColorMaskShape shape = ColorMaskShape.ELLIPSE;
        public ColorMaskBlendMode blendMode = ColorMaskBlendMode.ADD;
        public boolean invert;
        public float centerX = 0.5F;
        public float centerY = 0.5F;
        public float sizeX = 0.35F;
        public float sizeY = 0.35F;
        public float rotation;
        public float feather = 0.15F;
        public float opacity = 1F;
        public boolean closed = true;
        public final List<BezierNode> nodes = new ArrayList<>();


        public MaskEntry()
        {}


        public MaskEntry(ColorMaskShape shape, String name)
        {
            this.shape = shape == null ? ColorMaskShape.ELLIPSE : shape;
            this.name = name == null ? "Mask" : name;
        }


        public boolean isRenderable()
        {
            if (!this.enabled || this.shape == ColorMaskShape.NONE || this.opacity <= 1.0e-5F)
            {
                return false;
            }

            if (this.shape == ColorMaskShape.PATH)
            {
                return this.nodes.size() >= 3;
            }

            return true;
        }


        /**
         * Tessellates this mask's Bezier path into flat {@code [x0, y0, x1, y1, ...]} normalized screen coordinates.
         */
        public float[] tessellatePath(int maxPoints)
        {
            int n = this.nodes.size();

            if (n < 2)
            {
                return new float[0];
            }

            int limit = Math.max(3, Math.min(maxPoints, MAX_PATH_POINTS));
            int segments = this.closed ? n : n - 1;
            int stepsPerSeg = Math.max(1, limit / Math.max(1, segments));
            List<Float> coords = new ArrayList<>(segments * stepsPerSeg * 2);

            for (int i = 0; i < segments; i++)
            {
                BezierNode a = this.nodes.get(i);
                BezierNode b = this.nodes.get((i + 1) % n);
                boolean curved = Math.abs(a.outX) > 1.0e-5F || Math.abs(a.outY) > 1.0e-5F
                    || Math.abs(b.inX) > 1.0e-5F || Math.abs(b.inY) > 1.0e-5F;
                int sub = curved ? stepsPerSeg : 1;

                for (int s = 0; s < sub; s++)
                {
                    if (coords.size() / 2 >= limit)
                    {
                        break;
                    }

                    float t = s / (float) sub;
                    float[] pt = evalCubic(a, b, t);

                    coords.add(pt[0]);
                    coords.add(pt[1]);
                }
            }

            if (!this.closed && coords.size() / 2 < limit)
            {
                BezierNode last = this.nodes.get(n - 1);

                coords.add(last.x);
                coords.add(last.y);
            }

            float[] out = new float[coords.size()];

            for (int i = 0; i < coords.size(); i++)
            {
                out[i] = coords.get(i);
            }

            return out;
        }


        public static float[] evalCubic(BezierNode a, BezierNode b, float t)
        {
            float u = 1F - t;
            float u2 = u * u;
            float u3 = u2 * u;
            float t2 = t * t;
            float t3 = t2 * t;
            float p1x = a.x + a.outX;
            float p1y = a.y + a.outY;
            float p2x = b.x + b.inX;
            float p2y = b.y + b.inY;
            float x = u3 * a.x + 3F * u2 * t * p1x + 3F * u * t2 * p2x + t3 * b.x;
            float y = u3 * a.y + 3F * u2 * t * p1y + 3F * u * t2 * p2y + t3 * b.y;

            return new float[] {x, y};
        }


        public MaskEntry copy()
        {
            MaskEntry c = new MaskEntry(this.shape, this.name);

            c.enabled = this.enabled;
            c.blendMode = this.blendMode;
            c.invert = this.invert;
            c.centerX = this.centerX;
            c.centerY = this.centerY;
            c.sizeX = this.sizeX;
            c.sizeY = this.sizeY;
            c.rotation = this.rotation;
            c.feather = this.feather;
            c.opacity = this.opacity;
            c.closed = this.closed;

            for (BezierNode node : this.nodes)
            {
                c.nodes.add(node.copy());
            }

            return c;
        }


        public MapType toData()
        {
            MapType map = new MapType();

            map.putString("name", this.name == null ? "Mask" : this.name);
            map.putBool("enabled", this.enabled);
            map.putString("shape", this.shape.name());
            map.putString("blendMode", this.blendMode.name());
            map.putBool("invert", this.invert);
            map.putFloat("centerX", this.centerX);
            map.putFloat("centerY", this.centerY);
            map.putFloat("sizeX", this.sizeX);
            map.putFloat("sizeY", this.sizeY);
            map.putFloat("rotation", this.rotation);
            map.putFloat("feather", this.feather);
            map.putFloat("opacity", this.opacity);
            map.putBool("closed", this.closed);

            if (!this.nodes.isEmpty())
            {
                ListType nodeList = new ListType();

                for (BezierNode node : this.nodes)
                {
                    nodeList.add(node.toData());
                }

                map.put("nodes", nodeList);
            }

            return map;
        }


        public void fromData(MapType map)
        {
            this.name = map.has("name") ? map.getString("name") : "Mask";
            this.enabled = !map.has("enabled") || map.getBool("enabled");
            this.shape = ColorMaskShape.fromName(map.getString("shape"));
            this.blendMode = ColorMaskBlendMode.fromName(map.getString("blendMode"));
            this.invert = map.getBool("invert");
            this.centerX = map.has("centerX") ? map.getFloat("centerX") : 0.5F;
            this.centerY = map.has("centerY") ? map.getFloat("centerY") : 0.5F;
            this.sizeX = map.has("sizeX") ? Math.max(0F, map.getFloat("sizeX")) : 0.35F;
            this.sizeY = map.has("sizeY") ? Math.max(0F, map.getFloat("sizeY")) : 0.35F;
            this.rotation = map.getFloat("rotation");
            this.feather = map.has("feather") ? Math.max(0F, map.getFloat("feather")) : 0.15F;
            this.opacity = map.has("opacity") ? MathUtils.clamp(map.getFloat("opacity"), 0F, 1F) : 1F;
            this.closed = !map.has("closed") || map.getBool("closed");
            this.nodes.clear();

            if (map.has("nodes") && map.get("nodes") instanceof ListType list)
            {
                for (BaseType el : list)
                {
                    if (el instanceof MapType nodeMap)
                    {
                        BezierNode node = new BezierNode();

                        node.fromData(nodeMap);
                        this.nodes.add(node);
                    }
                }
            }
        }


        @Override
        public boolean equals(Object obj)
        {
            if (this == obj)
            {
                return true;
            }

            if (!(obj instanceof MaskEntry o))
            {
                return false;
            }

            return this.enabled == o.enabled
                && this.invert == o.invert
                && this.closed == o.closed
                && this.shape == o.shape
                && this.blendMode == o.blendMode
                && Float.compare(this.centerX, o.centerX) == 0
                && Float.compare(this.centerY, o.centerY) == 0
                && Float.compare(this.sizeX, o.sizeX) == 0
                && Float.compare(this.sizeY, o.sizeY) == 0
                && Float.compare(this.rotation, o.rotation) == 0
                && Float.compare(this.feather, o.feather) == 0
                && Float.compare(this.opacity, o.opacity) == 0
                && Objects.equals(this.name, o.name)
                && Objects.equals(this.nodes, o.nodes);
        }


        @Override
        public int hashCode()
        {
            return Objects.hash(this.name, this.enabled, this.shape, this.blendMode, this.invert, this.centerX, this.centerY, this.sizeX, this.sizeY, this.rotation, this.feather, this.opacity, this.closed, this.nodes);
        }
    }
}
