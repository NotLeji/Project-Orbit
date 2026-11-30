package mchorse.bbs_mod.ui.dashboard.textures.undo;

import mchorse.bbs_mod.ui.dashboard.textures.data.Document;
import mchorse.bbs_mod.ui.dashboard.textures.data.TextureLayer;
import mchorse.bbs_mod.utils.undo.IUndo;

/**
 * Lightweight undo entry for layer opacity slider drags, avoiding full-document pixel snapshots
 * and GPU texture rebuilds on every slider tick.
 */
public class LayerPropertyUndo implements IUndo<Document>
{
    private final int layerIndex;
    private final float beforeOpacity;
    private float afterOpacity;
    private boolean merging = true;


    public LayerPropertyUndo(int layerIndex, float beforeOpacity, float afterOpacity)
    {
        this.layerIndex = layerIndex;
        this.beforeOpacity = beforeOpacity;
        this.afterOpacity = afterOpacity;
    }


    @Override
    public IUndo<Document> noMerging()
    {
        this.merging = false;

        return this;
    }


    @Override
    public boolean isMergeable(IUndo<Document> undo)
    {
        return this.merging
            && undo instanceof LayerPropertyUndo other
            && this.layerIndex == other.layerIndex;
    }


    @Override
    public void merge(IUndo<Document> undo)
    {
        if (undo instanceof LayerPropertyUndo other)
        {
            this.afterOpacity = other.afterOpacity;
        }
    }


    @Override
    public void undo(Document context)
    {
        this.applyOpacity(context, this.beforeOpacity);
    }


    @Override
    public void redo(Document context)
    {
        this.applyOpacity(context, this.afterOpacity);
    }


    private void applyOpacity(Document context, float opacity)
    {
        if (context == null || this.layerIndex < 0 || this.layerIndex >= context.layers.size())
        {
            return;
        }

        TextureLayer layer = context.layers.get(this.layerIndex);

        if (layer != null)
        {
            layer.opacity = opacity;
        }
    }
}
