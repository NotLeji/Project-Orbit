package mchorse.bbs_mod.ui.dashboard.textures.data;

import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.resources.Pixels;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * One layer of a texture project: its pixels, and the same pixels on the video card.
 *
 * <p>A picture may be taller than a card takes one texture — the strip of an animation of a few
 * thousand frames is. Such a picture goes up in bands instead, and {@link #draw} puts a piece of
 * it on screen out of whichever bands that piece falls into; everything else works in the
 * picture's own pixels and doesn't know the difference.</p>
 */
public class TextureLayer
{
    public String name;
    public Pixels pixels;

    /** The picture as one texture on the card; null when it didn't fit and lives in {@link #bands}. */
    public Texture texture;

    public boolean visible = true;
    public float opacity = 1.0F;

    /** Pixel offset of this layer within the document, applied by the move tool and baked in on flatten. */
    public int offsetX;
    public int offsetY;

    /** The picture in bands of {@link #bandHeight} rows; one band, the same object as {@link #texture}, when it fits. */
    private final List<Texture> bands = new ArrayList<>();
    private int bandHeight;

    private int dirtyMinX = Integer.MAX_VALUE;
    private int dirtyMinY = Integer.MAX_VALUE;
    private int dirtyMaxX = -1;
    private int dirtyMaxY = -1;

    /** What the card said, asked once. */
    private static int maxBandHeight;

    /**
     * How tall a band may be: what the card takes for one texture, halved the way
     * {@link mchorse.bbs_mod.audio.Waveform} halves it — drivers don't always hand out the
     * whole limit in one allocation.
     */
    public static int maxBandHeight()
    {
        if (maxBandHeight <= 0)
        {
            maxBandHeight = Math.max(1, GL11.glGetInteger(GL11.GL_MAX_TEXTURE_SIZE) / 2);
        }

        return maxBandHeight;
    }

    public TextureLayer(String name, Pixels pixels)
    {
        this.name = name;
        this.pixels = pixels;

        this.updateTexture();
    }

    /** The picture's size, whatever it takes on the card. */
    public int width()
    {
        return this.pixels == null ? 0 : this.pixels.width;
    }

    public int height()
    {
        return this.pixels == null ? 0 : this.pixels.height;
    }

    public void markDirtyPixel(int x, int y)
    {
        this.markDirtyRect(x, y, x, y);
    }


    public void markDirtyRect(int x1, int y1, int x2, int y2)
    {
        int minX = Math.min(x1, x2);
        int maxX = Math.max(x1, x2);
        int minY = Math.min(y1, y2);
        int maxY = Math.max(y1, y2);

        if (minX < this.dirtyMinX)
        {
            this.dirtyMinX = minX;
        }

        if (minY < this.dirtyMinY)
        {
            this.dirtyMinY = minY;
        }

        if (maxX > this.dirtyMaxX)
        {
            this.dirtyMaxX = maxX;
        }

        if (maxY > this.dirtyMaxY)
        {
            this.dirtyMaxY = maxY;
        }
    }


    public void clearDirtyRect()
    {
        this.dirtyMinX = Integer.MAX_VALUE;
        this.dirtyMinY = Integer.MAX_VALUE;
        this.dirtyMaxX = -1;
        this.dirtyMaxY = -1;
    }


    public boolean hasDirtyRect()
    {
        return this.dirtyMaxX >= this.dirtyMinX && this.dirtyMaxY >= this.dirtyMinY;
    }


    public int[] getDirtyBounds(int width, int height)
    {
        if (!this.hasDirtyRect() || width <= 0 || height <= 0)
        {
            return null;
        }

        int minX = Math.max(0, this.dirtyMinX);
        int minY = Math.max(0, this.dirtyMinY);
        int maxX = Math.min(width - 1, this.dirtyMaxX);
        int maxY = Math.min(height - 1, this.dirtyMaxY);

        if (maxX < minX || maxY < minY)
        {
            return null;
        }

        return new int[] {minX, minY, maxX, maxY};
    }


    /** Upload only the accumulated dirty pixel rectangle to matching GPU bands via glTexSubImage2D. */
    public void flushDirtyTexture()
    {
        if (this.pixels == null)
        {
            this.clearDirtyRect();

            return;
        }

        int[] bounds = this.getDirtyBounds(this.pixels.width, this.pixels.height);

        if (bounds == null)
        {
            this.clearDirtyRect();

            return;
        }

        int height = Math.min(this.pixels.height, maxBandHeight());
        int count = Math.max(1, (this.pixels.height + height - 1) / height);

        if (this.bands.size() != count || this.bandHeight != height)
        {
            this.updateTexture();

            return;
        }

        int minX = bounds[0];
        int minY = bounds[1];
        int maxX = bounds[2];
        int maxY = bounds[3];
        int firstBand = minY / this.bandHeight;
        int lastBand = Math.min(count - 1, maxY / this.bandHeight);
        ByteBuffer buffer = this.pixels.getBuffer();

        buffer.limit(buffer.capacity());
        buffer.position(0);

        for (int i = firstBand; i <= lastBand; i++)
        {
            Texture band = this.bands.get(i);
            int top = i * this.bandHeight;
            int rows = Math.min(this.bandHeight, this.pixels.height - top);

            if (band.width != this.pixels.width || band.height != rows)
            {
                this.updateTexture();

                return;
            }

            int localY1 = Math.max(0, minY - top);
            int localY2 = Math.min(rows - 1, maxY - top);

            if (localY2 >= localY1)
            {
                band.bind();
                band.uploadSubTexture(minX, localY1, maxX - minX + 1, localY2 - localY1 + 1, minX, top + localY1, this.pixels.width, buffer);
            }
        }

        this.pixels.rewindBuffer();
        this.clearDirtyRect();
    }


    /** Put the pixels on the card, in as many bands as their height takes. */
    public void updateTexture()
    {
        if (this.pixels == null)
        {
            return;
        }

        int height = Math.min(this.pixels.height, maxBandHeight());
        int count = Math.max(1, (this.pixels.height + height - 1) / height);

        this.bandHeight = height;

        while (this.bands.size() > count)
        {
            this.bands.remove(this.bands.size() - 1).delete();
        }

        while (this.bands.size() < count)
        {
            Texture band = new Texture();

            band.setFilter(GL11.GL_NEAREST);
            this.bands.add(band);
        }

        ByteBuffer buffer = this.pixels.getBuffer();

        for (int i = 0; i < count; i++)
        {
            Texture band = this.bands.get(i);
            int top = i * height;
            int rows = Math.min(height, this.pixels.height - top);

            /* The rows of a band lie together in the buffer, so the band is uploaded straight
             * out of it — glTexImage2D reads from wherever the buffer stands */
            buffer.limit(buffer.capacity());
            buffer.position(top * this.pixels.width * this.pixels.bits);

            band.bind();
            band.uploadTexture(band.target, 0, this.pixels.width, rows, buffer);
        }

        this.pixels.rewindBuffer();
        this.texture = count == 1 ? this.bands.get(0) : null;
        this.clearDirtyRect();
    }

    /**
     * Draw a piece of the layer, given in the layer's own pixels, into a rectangle on screen.
     * Only the piece: a band wraps, so a quad reaching past its edge would show the rows on the
     * other side of it. A piece crossing bands is drawn band by band, each getting the share of
     * the rectangle its rows take, so the two stay the same scale.
     */
    public void draw(Batcher2D batcher, int color, float x, float y, float w, float h, int x1, int y1, int x2, int y2)
    {
        if (this.bands.isEmpty() || x2 <= x1 || y2 <= y1)
        {
            return;
        }

        float scale = h / (float) (y2 - y1);
        int last = Math.min(this.bands.size() - 1, (y2 - 1) / this.bandHeight);

        for (int i = Math.max(0, y1 / this.bandHeight); i <= last; i++)
        {
            Texture band = this.bands.get(i);
            int top = i * this.bandHeight;
            int by1 = Math.max(y1, top);
            int by2 = Math.min(y2, top + band.height);

            if (by2 <= by1)
            {
                continue;
            }

            batcher.texturedBox(band, color, x, y + (by1 - y1) * scale, w, (by2 - by1) * scale, x1, by1 - top, x2, by2 - top, band.width, band.height);
        }
    }

    public void delete()
    {
        if (this.pixels != null)
        {
            this.pixels.delete();
        }

        for (Texture band : this.bands)
        {
            band.delete();
        }

        this.bands.clear();
        this.texture = null;
    }
}
