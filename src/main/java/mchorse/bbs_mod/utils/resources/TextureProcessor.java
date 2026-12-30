package mchorse.bbs_mod.utils.resources;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public class TextureProcessor
{
    public static Pixels process(MultiLink multi)
    {
        return process(multi, (link) ->
        {
            try (InputStream asset = BBSMod.getProvider().getAsset(link))
            {
                return Pixels.fromPNGStream(asset);
            }
            catch (Exception e)
            {
                BBSLog.warnOnce("tex:child:" + link, "TEXTURE", "MULTILINK_CHILD_FAIL", "link", link, "err", e.getMessage());

                return null;
            }
        });
    }


    public static Pixels process(MultiLink multi, Function<Link, Pixels> loader)
    {
        List<Pixels> images = new ArrayList<>(multi.children.size());
        Pixels output = null;
        int w = 0;
        int h = 0;

        try
        {
            for (int i = 0; i < multi.children.size(); i++)
            {
                FilteredLink child = multi.children.get(i);
                Pixels pixels = null;

                try
                {
                    pixels = loader.apply(child.path);
                }
                catch (Exception e)
                {
                    BBSLog.warnOnce("tex:child:" + child.path, "TEXTURE", "MULTILINK_CHILD_FAIL", "link", child.path, "err", e.getMessage());
                }

                if (pixels != null)
                {
                    w = Math.max(w, child.getWidth(pixels.width));
                    h = Math.max(h, child.getHeight(pixels.height));
                }

                /* Keep 1:1 alignment with multi.children even when a layer fails to load. */
                images.add(pixels);
            }

            if (w <= 0 || h <= 0)
            {
                return null;
            }

            output = Pixels.fromSize(w, h);

            for (int i = 0; i < multi.children.size(); i++)
            {
                Pixels pixels = images.get(i);

                if (pixels == null)
                {
                    continue;
                }

                FilteredLink filter = multi.children.get(i);
                int iw = pixels.width;
                int ih = pixels.height;

                if (filter.scaleToLargest)
                {
                    iw = w;
                    ih = h;
                }
                else if (filter.scale != 0 && filter.scale > 0)
                {
                    iw = (int) (iw * filter.scale);
                    ih = (int) (ih * filter.scale);
                }

                if (iw > 0 && ih > 0)
                {
                    if (filter.erase)
                    {
                        processErase(output, pixels, filter, iw, ih);
                    }
                    else
                    {
                        if (filter.color != Colors.WHITE || filter.pixelate > 1)
                        {
                            processImage(pixels, filter);
                        }

                        output.draw(pixels, filter.shiftX, filter.shiftY, iw, ih);
                    }
                }
            }

            output.rewindBuffer();

            Pixels result = output;

            output = null;

            return result;
        }
        finally
        {
            if (output != null)
            {
                output.delete();
            }

            for (Pixels pixels : images)
            {
                if (pixels != null)
                {
                    pixels.delete();
                }
            }
        }
    }

    /**
     * Apply erasing
     */
    private static void processErase(Pixels image, Pixels pixels, FilteredLink filter, int iw, int ih)
    {
        Pixels mask = Pixels.fromSize(image.width, image.height);

        mask.draw(pixels, filter.shiftX, filter.shiftY, iw, ih);

        for (int p = 0, c = mask.getCount(); p < c; p++)
        {
            Color pixel = mask.getColor(p);

            if (pixel.a > 0.999F)
            {
                pixel = image.getColor(p);
                pixel.a = 0;
                image.setColor(p, pixel);
            }
        }

        mask.delete();
    }

    /**
     * Apply filters
     */
    private static void processImage(Pixels pixels, FilteredLink link)
    {
        Color filter = new Color().set(link.color);
        Color pixel = new Color();
        int pixelate = link.pixelate;

        for (int i = 0, c = pixels.getCount(); i < c; i++)
        {
            pixel.copy(pixels.getColor(i));

            if (pixelate > 1)
            {
                int x = pixels.toX(i);
                int y = pixels.toY(i);
                boolean origin = x % pixelate == 0 && y % pixelate == 0;

                x -= x % pixelate;
                y -= y % pixelate;

                pixel.copy(pixels.getColor(x, y));
                pixels.setColor(i, pixel);

                if (!origin)
                {
                    continue;
                }
            }

            pixel.r *= filter.r;
            pixel.g *= filter.g;
            pixel.b *= filter.b;
            pixel.a *= filter.a;
            pixels.setColor(i, pixel);
        }
    }
}