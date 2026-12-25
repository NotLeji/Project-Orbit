package mchorse.bbs_mod.settings.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.GizmoPalette;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/**
 * Settings row group for gizmo colorblind mode: the enable toggle, the preset
 * selector button, and a live X/Y/Z RGB swatch preview reflecting the active
 * palette colors.
 */
public class UIGizmoColorblindRow implements UISettingsLayout.IValueRow
{
    @Override
    public List<BaseValue> getValues()
    {
        return List.of(BBSSettings.gizmoColorblind, BBSSettings.gizmoPalette);
    }


    @Override
    public List<UIElement> create(UIElement ui)
    {
        UIToggle toggle = UIValueFactory.booleanUI(BBSSettings.gizmoColorblind, null);

        toggle.resetFlex();

        UICirculate button = new UICirculate(null);

        for (IKey key : BBSSettings.gizmoPalette.getLabels())
        {
            button.addLabel(key);
        }

        button.callback = (b) -> BBSSettings.gizmoPalette.set(button.getValue());
        button.valueBinding(() -> button.setValue(BBSSettings.gizmoPalette.get()));
        button.w(112);

        UIElement paletteRow = UIValueFactory.column(button, BBSSettings.gizmoPalette);
        UIElement preview = new ColorblindPreview();

        preview.h(18);

        return List.of(toggle, paletteRow, preview);
    }


    private static class ColorblindPreview extends UIElement
    {
        private static final Axis[] AXES = {Axis.X, Axis.Y, Axis.Z};
        private static final String[] LABELS = {"X", "Y", "Z"};


        @Override
        public void render(UIContext context)
        {
            super.render(context);

            int gap = 4;
            int count = AXES.length;
            int totalGap = gap * (count - 1);
            int swatchW = (this.area.w - totalGap) / count;
            int y = this.area.y;
            int h = this.area.h;
            FontRenderer font = context.batcher.getFont();

            for (int i = 0; i < count; i++)
            {
                int x1 = this.area.x + i * (swatchW + gap);
                int x2 = (i == count - 1) ? this.area.ex() : x1 + swatchW;
                int color = GizmoPalette.axisColor(AXES[i]);
                float lum = 0.299F * Colors.getR(color) + 0.587F * Colors.getG(color) + 0.114F * Colors.getB(color);
                int textColor = lum > 0.6F ? 0xFF141418 : Colors.WHITE;
                String label = LABELS[i];
                int tx = x1 + ((x2 - x1) - font.getWidth(label)) / 2;
                int ty = y + (h - font.getHeight()) / 2;

                context.batcher.box(x1, y, x2, y + h, color);
                context.batcher.outline(x1, y, x2, y + h, 0xFF141418);
                context.batcher.text(label, tx, ty, textColor, false);
            }
        }
    }
}
