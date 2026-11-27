package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.utils.colors.Color;
import net.caffeinemc.mods.sodium.api.vertex.attributes.common.ColorAttribute;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormatElement;
import org.lwjgl.system.MemoryStack;

/**
 * Sodium 0.8 {@link VertexBufferWriter} wrapper that tints packed ABGR vertex colors in-place
 * before forwarding the stack buffer to the underlying writer, covering both item quads and
 * {@code EntityRenderer.renderCuboid} without a global {@code ColorAttribute} mixin.
 */
public class RecolorVertexSodiumConsumer extends RecolorVertexConsumer implements VertexBufferWriter
{
    public RecolorVertexSodiumConsumer(VertexConsumer consumer, Color color)
    {
        super(consumer, color);
    }

    @Override
    public boolean canUseIntrinsics()
    {
        return this.consumer instanceof VertexBufferWriter writer && writer.canUseIntrinsics();
    }

    @Override
    public boolean canUseIntrinsics(VertexFormat format)
    {
        return this.consumer instanceof VertexBufferWriter writer && writer.canUseIntrinsics(format);
    }

    @Override
    public void push(MemoryStack memoryStack, long ptr, int count, VertexFormat vertexFormat)
    {
        if (this.consumer instanceof VertexBufferWriter writer)
        {
            if (this.color != null && count > 0 && (this.color.r != 1F || this.color.g != 1F || this.color.b != 1F || this.color.a != 1F))
            {
                int colorOffset = vertexFormat.getOffset(VertexFormatElement.COLOR);

                if (colorOffset >= 0)
                {
                    int stride = vertexFormat.getVertexSizeByte();
                    long addr = ptr + colorOffset;

                    for (int i = 0; i < count; i++, addr += stride)
                    {
                        ColorAttribute.set(addr, tintPackedABGR(ColorAttribute.get(addr), this.color));
                    }
                }
            }

            writer.push(memoryStack, ptr, count, vertexFormat);
        }
    }
}
