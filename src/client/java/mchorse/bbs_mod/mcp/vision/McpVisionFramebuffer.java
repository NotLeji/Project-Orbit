package mchorse.bbs_mod.mcp.vision;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;

import java.io.IOException;

/**
 * Dedicated offscreen framebuffer managed solely for AI vision captures and background export.
 */
public class McpVisionFramebuffer
{
    private SimpleFramebuffer framebuffer;
    private int width;
    private int height;


    public SimpleFramebuffer ensureSize(int targetWidth, int targetHeight)
    {
        int clampedW = McpCameraPose.clampWidth(targetWidth);
        int clampedH = McpCameraPose.clampHeight(targetHeight);

        if (this.framebuffer == null)
        {
            this.framebuffer = new SimpleFramebuffer(clampedW, clampedH, true, MinecraftClient.IS_SYSTEM_MAC);
            this.width = clampedW;
            this.height = clampedH;
        }
        else if (this.width != clampedW || this.height != clampedH)
        {
            this.framebuffer.resize(clampedW, clampedH, MinecraftClient.IS_SYSTEM_MAC);
            this.width = clampedW;
            this.height = clampedH;
        }

        return this.framebuffer;
    }


    public SimpleFramebuffer getFramebuffer()
    {
        return this.framebuffer;
    }


    public byte[] capturePngBytes() throws IOException
    {
        if (this.framebuffer == null)
        {
            throw new IllegalStateException("Offscreen framebuffer has not been initialized");
        }

        try (NativeImage image = ScreenshotRecorder.takeScreenshot(this.framebuffer))
        {
            return image.getBytes();
        }
    }


    public static byte[] abgrToBgr(int[] abgrPixels, int width, int height)
    {
        byte[] bgr = new byte[width * height * 3];
        int idx = 0;

        for (int i = 0; i < abgrPixels.length && idx + 2 < bgr.length; i++)
        {
            packAbgrPixel(bgr, idx, abgrPixels[i]);
            idx += 3;
        }

        return bgr;
    }


    private static void packAbgrPixel(byte[] dst, int offset, int abgr)
    {
        dst[offset] = (byte) ((abgr >> 16) & 0xFF);
        dst[offset + 1] = (byte) ((abgr >> 8) & 0xFF);
        dst[offset + 2] = (byte) (abgr & 0xFF);
    }


    public byte[] captureBgrBytes()
    {
        if (this.framebuffer == null)
        {
            throw new IllegalStateException("Offscreen framebuffer has not been initialized");
        }

        try (NativeImage image = ScreenshotRecorder.takeScreenshot(this.framebuffer))
        {
            int w = image.getWidth();
            int h = image.getHeight();
            byte[] bgr = new byte[w * h * 3];
            int idx = 0;

            for (int y = 0; y < h; y++)
            {
                for (int x = 0; x < w; x++)
                {
                    packAbgrPixel(bgr, idx, image.getColor(x, y));
                    idx += 3;
                }
            }

            return bgr;
        }
    }


    public void destroy()
    {
        if (this.framebuffer != null)
        {
            this.framebuffer.delete();
            this.framebuffer = null;
            this.width = 0;
            this.height = 0;
        }
    }
}
