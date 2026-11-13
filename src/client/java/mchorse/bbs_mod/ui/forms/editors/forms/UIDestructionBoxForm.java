package mchorse.bbs_mod.ui.forms.editors.forms;

import mchorse.bbs_mod.forms.forms.DestructionBoxForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.forms.editors.panels.UIDestructionBoxFormPanel;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.vfx.VfxIcons;
import org.joml.Matrix4f;

/**
 * Form editor wrapper for {@link DestructionBoxForm}.
 *
 * <p>Besides the value panel, retargets the editor's viewport gizmo onto the form's attractor
 * point / explosion epicenter whenever point or physics mode is active.</p>
 */
public class UIDestructionBoxForm extends UIForm<DestructionBoxForm>
{
    private final Transform pointTransform = new Transform();
    private UIPropTransform pointGizmo;
    private UIPropTransform explosionGizmo;


    public UIDestructionBoxForm()
    {
        super();

        this.defaultPanel = this.createPanel();

        this.registerPanel(this.defaultPanel, this.panelTitle(), this.panelIcon());
        this.registerDefaultPanels();
    }


    protected UIDestructionBoxFormPanel createPanel()
    {
        return new UIDestructionBoxFormPanel(this);
    }


    protected IKey panelTitle()
    {
        return IKey.constant("Destruction box");
    }


    protected Icon panelIcon()
    {
        return VfxIcons.DESTRUCTION;
    }


    private boolean editingPoint()
    {
        return this.form != null && (this.form.pointMode.get() || this.form.physicsMode.get());
    }


    /**
     * The point's transform editor (lazily built). Must live in the panel tree so ray drag runs.
     */
    public UIPropTransform pointGizmo()
    {
        if (this.pointGizmo == null)
        {
            this.pointGizmo = new UIPropTransform().callbacks(null, this::writePointBack).barBackground();
            this.pointGizmo.setTransform(this.pointTransform);
        }

        return this.pointGizmo;
    }


    /**
     * The explosion epicenter editor for physics mode (separate widget instance over the same
     * point values so it can sit in its own section).
     */
    public UIPropTransform explosionGizmo()
    {
        if (this.explosionGizmo == null)
        {
            this.explosionGizmo = new UIPropTransform().callbacks(null, this::writePointBack).barBackground();
            this.explosionGizmo.setTransform(this.pointTransform);
        }

        return this.explosionGizmo;
    }


    /**
     * Refresh the point editors from the stored point values.
     */
    public void syncPointWidget()
    {
        this.pointTransform.translate.set(
            this.form.pointX.get(), this.form.pointY.get(), this.form.pointZ.get());
        this.pointGizmo().setTransform(this.pointTransform);
        this.explosionGizmo().setTransform(this.pointTransform);
    }


    private void writePointBack()
    {
        if (this.form == null)
        {
            return;
        }

        this.form.pointX.set(this.pointTransform.translate.x);
        this.form.pointY.set(this.pointTransform.translate.y);
        this.form.pointZ.set(this.pointTransform.translate.z);
    }


    @Override
    public UIPropTransform getEditableTransform()
    {
        if (this.editingPoint())
        {
            return this.form.physicsMode.get() ? this.explosionGizmo() : this.pointGizmo();
        }

        return super.getEditableTransform();
    }


    /**
     * The raw actor origin (world placement), bypassing the point-gizmo offset override.
     */
    public Matrix4f actorOrigin(float transition)
    {
        return super.getOriginMatrix(transition);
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


    @Override
    public Matrix4f getParentOriginMatrix(float transition)
    {
        if (this.editingPoint())
        {
            return new Matrix4f(super.getOriginMatrix(transition));
        }

        return super.getParentOriginMatrix(transition);
    }
}
