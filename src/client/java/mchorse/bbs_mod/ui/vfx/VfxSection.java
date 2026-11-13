package mchorse.bbs_mod.ui.vfx;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

/**
 * Collapsible UI section with a clickable header card, fold arrow, and body container.
 */
public class VfxSection extends UIElement
{
    private static final int HEADER_HEIGHT = 10;
    private static final int ARROW_SIZE = 8;

    public UILabel title;
    public UIElement fields;

    private boolean expanded = true;


    public VfxSection()
    {
        this(IKey.EMPTY);
    }


    public VfxSection(IKey title)
    {
        super();

        this.title = new UILabel(title)
        {
            @Override
            public void render(UIContext context)
            {
                VfxSection.this.renderHeader(context, this);
            }
        };
        this.title.h(HEADER_HEIGHT);

        this.fields = new UIElement();
        this.fields.column().stretch().vertical().height(20);

        this.column(UIConstants.MARGIN).stretch().vertical().padding(4);
        this.add(this.title, this.fields);
    }


    public VfxSection title(IKey title)
    {
        this.title.label = title;

        return this;
    }


    public boolean isExpanded()
    {
        return this.expanded;
    }


    public void toggle()
    {
        this.setExpanded(!this.expanded);
    }


    public void setExpanded(boolean expanded)
    {
        if (this.expanded == expanded)
        {
            return;
        }

        this.expanded = expanded;

        if (expanded)
        {
            this.add(this.fields);
        }
        else
        {
            this.fields.removeFromParent();
        }

        this.resizeParent();
    }


    public void resizeParent()
    {
        if (this.getParent() != null)
        {
            this.getParent().resize();
        }
    }


    @Override
    public void render(UIContext context)
    {
        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), BBSSettings.raisedSurface());

        /* Raised card switches child inputs to the deep surface for contrast. */
        boolean lightInputs = BBSSettings.lightInputs;

        BBSSettings.lightInputs = false;

        try
        {
            super.render(context);
        }
        finally
        {
            BBSSettings.lightInputs = lightInputs;
        }
    }


    private void renderHeader(UIContext context, UILabel title)
    {
        Area header = title.area;
        FontRenderer font = context.batcher.getFont();

        this.renderArrow(context, header.ex() - ARROW_SIZE / 2F, header.my());

        String label = font.limitToWidth(title.label.get(), header.w - ARROW_SIZE - 2);

        context.batcher.textShadow(label, header.x, header.my() - font.getHeight() / 2, title.color);
    }


    /**
     * Draws {@link Icons#ARROW_SMALL} centered at {@code cx}/{@code cy}, rotated for open state.
     */
    private void renderArrow(UIContext context, float cx, float cy)
    {
        MatrixStack matrices = context.batcher.getContext().getMatrices();

        matrices.push();
        matrices.translate(cx, cy, 0F);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(this.expanded ? 90F : 0F), 0F, 0F, 0F);
        context.batcher.icon(Icons.ARROW_SMALL, Colors.WHITE, 0, 0, 0.5F, 0.5F);
        matrices.pop();
    }


    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.title.area.isInside(context))
        {
            this.toggle();

            return true;
        }

        return super.subMouseClicked(context);
    }
}
