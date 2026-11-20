package mchorse.bbs_mod.ui.pov;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UICropEditor;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import org.joml.Vector4f;

import java.util.function.Consumer;

/**
 * Overlay panel for editing POV cursor crop insets with confirmation normalization.
 */
public class UICursorCropOverlayPanel extends UIOverlayPanel
{
    public UICropEditor cropEditor;
    public UIButton confirm;

    private final Vector4f crop;
    private final Consumer<Vector4f> callback;


    /**
     * Normalizes legacy sentinel bottom inset {@code 1F} to {@code 0F}.
     */
    public static Vector4f normalizeCrop(Vector4f crop)
    {
        if (crop == null)
        {
            return new Vector4f();
        }

        if (crop.w == 1F)
        {
            crop.w = 0F;
        }

        return crop;
    }


    public UICursorCropOverlayPanel(Link texture, Vector4f initialCrop, Consumer<Vector4f> callback)
    {
        super(UIKeys.FORMS_CROP_TITLE);

        Link effectiveTexture = texture != null ? texture : Icons.ATLAS;
        Texture t = BBSModClient.getTextures().getTexture(effectiveTexture);
        int w = t != null ? Math.max(1, t.width) : 16;
        int h = t != null ? Math.max(1, t.height) : 16;
        float zoom = 1F / (Math.max(w, h) / 128F);

        this.crop = initialCrop == null ? new Vector4f() : new Vector4f(initialCrop);
        this.callback = callback;

        this.cropEditor = new UICropEditor();
        this.cropEditor.fill(effectiveTexture, this.crop);
        this.cropEditor.setSize(w, h);
        this.cropEditor.relative(this.content).xy(0, 0).w(1F).h(1F, -28);
        this.cropEditor.scaleX.setZoom(zoom);
        this.cropEditor.scaleY.setZoom(zoom);

        this.confirm = new UIButton(UIKeys.GENERAL_CONFIRM, (b) -> this.confirm());
        this.confirm.relative(this.content).x(0.5F).y(1F, -4).w(90).anchor(0.5F, 1F);

        this.content.add(this.cropEditor, this.confirm);
    }


    @Override
    public void confirm()
    {
        normalizeCrop(this.crop);

        if (this.callback != null)
        {
            this.callback.accept(new Vector4f(this.crop));
        }

        this.close();
    }
}
