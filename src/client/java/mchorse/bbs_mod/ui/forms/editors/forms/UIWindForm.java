package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.forms.forms.WindForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.forms.editors.panels.UIWindFormPanel;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.vfx.VfxIcons;
import org.joml.Matrix4f;

/**
 * Form editor wrapper for {@link WindForm}.
 */
public class UIWindForm extends UIForm<WindForm>
{
    private final Transform pointTransform = new Transform();
    private UIPropTransform pointGizmo;


    public UIWindForm()
    {
        super();

        this.defaultPanel = new UIWindFormPanel(this);

        this.registerPanel(this.defaultPanel, IKey.constant("Wind"), VfxIcons.EXPLOSION);
        this.registerDefaultPanels();
    }


    private boolean editingPoint()
    {
        return this.form != null && this.form.scanned.get();
    }


    public UIPropTransform pointGizmo()
    {
        if (this.pointGizmo == null)
        {
            this.pointGizmo = new UIPropTransform().callbacks(null, this::writePointBack).barBackground();
            this.pointGizmo.setTransform(this.pointTransform);
        }

        return this.pointGizmo;
    }


    public void syncPointWidget()
    {
        if (this.form == null)
        {
            return;
        }

        this.pointTransform.translate.set(this.form.pointX.get(), this.form.pointY.get(), this.form.pointZ.get());
        this.pointGizmo().setTransform(this.pointTransform);
    }


    private void writePointBack()
    {
        if (this.form == null)
        {
            return;
        }

        float px = this.pointTransform.translate.x;
        float pz = this.pointTransform.translate.z;

        this.form.pointX.set(px);
        this.form.pointY.set(this.pointTransform.translate.y);
        this.form.pointZ.set(pz);

        float deg = (float) Math.toDegrees(Math.atan2(pz, px));
        float norm = (deg % 360F + 360F) % 360F;

        this.form.angle.set(norm);

        if (this.defaultPanel instanceof UIWindFormPanel panel)
        {
            panel.windAngle.setValue(norm);
        }
    }


    @Override
    public UIPropTransform getEditableTransform()
    {
        if (this.editingPoint())
        {
            return this.pointGizmo();
        }

        return super.getEditableTransform();
    }


    @Override
    public Matrix4f getOrigin(float transition)
    {
        if (this.editingPoint())
        {
            return new Matrix4f(super.getOriginMatrix(transition)).translate(this.form.point());
        }

        return super.getOrigin(transition);
    }


    @Override
    public Matrix4f getOriginMatrix(float transition)
    {
        if (this.editingPoint())
        {
            return new Matrix4f(super.getOriginMatrix(transition)).translate(this.form.point());
        }

        return super.getOriginMatrix(transition);
    }
}
