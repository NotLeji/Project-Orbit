package mchorse.bbs_mod.ui.pov.actions;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;

import java.util.function.Consumer;

/**
 * Rich-text formatting textarea with Minecraft {@code §} style buttons and
 * luminance-weighted {@link UIColor} palette snapping ({@code §0..§f}).
 */
public class UIFormattedTextarea extends UIElement
{
    private static final int[] MC_COLORS = {
        0x000000, 0x0000AA, 0x00AA00, 0x00AAAA,
        0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
        0x555555, 0x5555FF, 0x55FF55, 0x55FFFF,
        0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };

    private static final char[] MC_COLOR_CODES = {
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'a', 'b', 'c', 'd', 'e', 'f'
    };

    public final UIElement toolbar;
    public final UIColor colorPicker;
    public final UITextarea<TextLine> textarea;

    private final Consumer<String> callback;
    private boolean updatingText;


    /**
     * Snaps an RGB color to the nearest Minecraft {@code §0..§f} color code using
     * Rec. 601 luminance-weighted squared RGB distance.
     */
    public static char snapColorCode(int rgb)
    {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        double bestDistance = Double.MAX_VALUE;
        int bestIndex = 15;

        for (int i = 0; i < MC_COLORS.length; i++)
        {
            int c = MC_COLORS[i];
            int cr = (c >> 16) & 0xFF;
            int cg = (c >> 8) & 0xFF;
            int cb = c & 0xFF;

            double dr = r - cr;
            double dg = g - cg;
            double db = b - cb;
            double dist = 0.299D * dr * dr + 0.587D * dg * dg + 0.114D * db * db;

            if (dist < bestDistance)
            {
                bestDistance = dist;
                bestIndex = i;
            }
        }

        return MC_COLOR_CODES[bestIndex];
    }


    public UIFormattedTextarea(Consumer<String> callback)
    {
        super();

        this.callback = callback;
        this.colorPicker = new UIColor((rgb) ->
        {
            char code = snapColorCode(rgb);

            this.insertCode("§" + code);
        });
        this.colorPicker.noLabel().direction(Direction.TOP).wh(20, 20);
        this.colorPicker.setColor(0xFFFFFF);
        this.colorPicker.tooltip(IKey.constant("Insert nearest § color code"));

        this.toolbar = UI.row(2, 0, 20,
            this.makeFormatButton("B", "§l", "Bold (§l)"),
            this.makeFormatButton("I", "§o", "Italic (§o)"),
            this.makeFormatButton("U", "§n", "Underline (§n)"),
            this.makeFormatButton("S", "§m", "Strikethrough (§m)"),
            this.makeFormatButton("K", "§k", "Obfuscated (§k)"),
            this.makeFormatButton("R", "§r", "Reset (§r)"),
            this.colorPicker
        );

        this.textarea = new UITextarea<>((text) ->
        {
            if (!this.updatingText && this.callback != null)
            {
                this.callback.accept(text);
            }
        });
        this.textarea.background().wrap(true).padding(6);

        this.column(4).stretch();
        this.add(this.toolbar, this.textarea.h(72));
        this.h(96);
    }


    private UIButton makeFormatButton(String label, String code, String tooltip)
    {
        UIButton button = new UIButton(IKey.constant(label), (b) -> this.insertCode(code));

        button.w(18).h(20);
        button.tooltip(IKey.constant(tooltip));

        return button;
    }


    public void insertCode(String code)
    {
        if (code == null || code.isEmpty())
        {
            return;
        }

        this.textarea.writeString(code);

        if (this.callback != null)
        {
            this.callback.accept(this.textarea.getText());
        }
    }


    public void setText(String text)
    {
        String safe = text == null ? "" : text;

        if (safe.equals(this.textarea.getText()))
        {
            return;
        }

        this.updatingText = true;

        try
        {
            this.textarea.setText(safe);
        }
        finally
        {
            this.updatingText = false;
        }
    }


    public String getText()
    {
        return this.textarea.getText();
    }


    @Override
    public boolean isUserEditing()
    {
        return this.textarea.isFocused() || this.colorPicker.isUserEditing();
    }
}
