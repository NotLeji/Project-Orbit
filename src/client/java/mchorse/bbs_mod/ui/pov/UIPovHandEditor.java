package mchorse.bbs_mod.ui.pov;

import mchorse.bbs_mod.cubic.IBoneHierarchy;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.pov.hand.HandBoneHierarchy;
import mchorse.bbs_mod.pov.hand.PovHandRenderer;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIModelForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIModelConstraintsFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIModelFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIModelIKFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIModelPhysicsFormPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Full-screen 16:9 letterboxed transparent first-person workspace for editing {@code pov_base_form}.
 */
public class UIPovHandEditor extends UIFormPalette
{
    public static final int LETTERBOX_COLOR = 0x88000000;
    public static final int LETTERBOX_BORDER_COLOR = 0x88ffffff;

    private final Character replay;
    private final Consumer<Form> syncCallback;
    private BaseType initialSnapshot;
    private boolean openingInitial;
    private boolean closed;


    /**
     * Computes the largest centered 16:9 rectangle fitting inside {@code viewport}.
     */
    public static Area computeCentered16x9(Area viewport)
    {
        if (viewport == null || viewport.w <= 0 || viewport.h <= 0)
        {
            return new Area(0, 0, 0, 0);
        }

        int frameW;
        int frameH;

        if (viewport.w * 9 > viewport.h * 16)
        {
            frameH = viewport.h;
            frameW = Math.round(viewport.h * 16F / 9F);
        }
        else
        {
            frameW = viewport.w;
            frameH = Math.round(viewport.w * 9F / 16F);
        }

        int frameX = viewport.x + (viewport.w - frameW) / 2;
        int frameY = viewport.y + (viewport.h - frameH) / 2;

        return new Area(frameX, frameY, frameW, frameH);
    }


    /**
     * Computes the outer viewport vertical FOV in degrees so the centered 16:9 region subtends
     * {@link PovHandRenderer#HAND_FOV} vertically across top/bottom letterbox gaps.
     */
    public static float computeOuterVerticalFov(int viewW, int viewH)
    {
        if (viewW <= 0 || viewH <= 0)
        {
            return PovHandRenderer.HAND_FOV;
        }

        Area frame = computeCentered16x9(new Area(0, 0, viewW, viewH));

        if (frame.h <= 0 || frame.h >= viewH)
        {
            return PovHandRenderer.HAND_FOV;
        }

        double halfInner = Math.tan(Math.toRadians(PovHandRenderer.HAND_FOV * 0.5D));
        double halfOuter = halfInner * ((double) viewH / (double) frame.h);

        return (float) Math.toDegrees(2D * Math.atan(halfOuter));
    }


    /**
     * Opens the full-screen hand workspace inside {@code parent} (typically {@code dashboard.main}).
     */
    public static UIPovHandEditor open(UIElement parent, Character replay, Form initialForm, Consumer<Form> onSync)
    {
        if (parent == null || initialForm == null)
        {
            return null;
        }

        UIContext context = parent.getContext();

        if (context == null || !parent.getRoot().getChildren(UIPovHandEditor.class).isEmpty())
        {
            return null;
        }

        context.unfocus();

        UIPovHandEditor editor = new UIPovHandEditor(replay, initialForm, onSync);

        editor.resetFlex().full(parent);
        editor.resize();
        parent.add(editor);
        editor.openInitialForm(initialForm);

        return editor;
    }


    public UIPovHandEditor(Character replay, Form initialForm, Consumer<Form> syncCallback)
    {
        super((form) -> {});

        this.replay = replay;
        this.syncCallback = syncCallback;
        this.initialSnapshot = initialForm == null ? null : FormUtils.toData(initialForm);

        this.noBackground();

        this.editor.removeFromParent();
        this.editor = new HandFormEditor(this);
        this.editor.full(this);
        this.editor.setVisible(false);
        this.editor.renderer.grid = false;
        this.add(this.editor);

        this.updatable();
        PovHandRenderer.setInHandEditor(true);
    }


    private void openInitialForm(Form initialForm)
    {
        this.openingInitial = true;

        Form workingCopy = FormUtils.copy(initialForm);

        this.setSelected(workingCopy);

        boolean edited = this.editor.edit(workingCopy);

        this.openingInitial = false;

        if (edited)
        {
            this.list.setVisible(false);
            this.editor.setVisible(true);
            this.resize();
        }
        else
        {
            this.closeWorkspace();
        }
    }


    public Character getReplay()
    {
        return this.replay;
    }


    public void syncToReplay()
    {
        if (this.openingInitial || this.syncCallback == null || this.editor == null || this.editor.form == null)
        {
            return;
        }

        BaseType currentSnapshot = FormUtils.toData(this.editor.form);

        if (this.initialSnapshot != null && this.initialSnapshot.equals(currentSnapshot))
        {
            return;
        }

        this.syncCallback.accept(FormUtils.copy(this.editor.form));
        this.initialSnapshot = currentSnapshot;
    }


    private void closeWorkspace()
    {
        if (this.closed)
        {
            return;
        }

        this.closed = true;
        PovHandRenderer.setInHandEditor(false);

        if (this.editor != null && this.editor.isEditing())
        {
            Form edited = this.editor.finish();

            if (this.syncCallback != null && edited != null)
            {
                BaseType currentSnapshot = FormUtils.toData(edited);

                if (this.initialSnapshot == null || !this.initialSnapshot.equals(currentSnapshot))
                {
                    this.syncCallback.accept(FormUtils.copy(edited));
                }
            }
        }

        this.removeFromParent();
    }


    @Override
    public void removeFromParent()
    {
        PovHandRenderer.setInHandEditor(false);
        super.removeFromParent();
    }


    @Override
    public void exit()
    {
        this.closeWorkspace();
    }


    @Override
    public void toggleEditor()
    {
        if (this.editor.isEditing())
        {
            this.closeWorkspace();
        }
        else
        {
            super.toggleEditor();
        }
    }


    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        boolean handled = super.subMouseReleased(context);

        this.syncToReplay();

        return handled;
    }


    @Override
    public boolean subKeyPressed(UIContext context)
    {
        if (context.isPressed(GLFW.GLFW_KEY_ESCAPE))
        {
            this.closeWorkspace();

            return true;
        }

        return super.subKeyPressed(context);
    }


    @Override
    public void render(UIContext context)
    {
        if (this.editor != null && this.editor.renderer != null)
        {
            this.editor.renderer.grid = false;
            this.editor.renderer.camera.setFov(computeOuterVerticalFov(this.area.w, this.area.h));
        }

        this.renderLetterbox(context);

        super.render(context);
    }


    private void renderLetterbox(UIContext context)
    {
        Area frame = computeCentered16x9(this.area);

        if (frame.w <= 0 || frame.h <= 0)
        {
            return;
        }

        if (frame.y > this.area.y)
        {
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), frame.y, LETTERBOX_COLOR);
        }

        if (frame.ey() < this.area.ey())
        {
            context.batcher.box(this.area.x, frame.ey(), this.area.ex(), this.area.ey(), LETTERBOX_COLOR);
        }

        if (frame.x > this.area.x)
        {
            context.batcher.box(this.area.x, frame.y, frame.x, frame.ey(), LETTERBOX_COLOR);
        }

        if (frame.ex() < this.area.ex())
        {
            context.batcher.box(frame.ex(), frame.y, this.area.ex(), frame.ey(), LETTERBOX_COLOR);
        }

        context.batcher.outline(frame.x, frame.y, frame.ex(), frame.ey(), LETTERBOX_BORDER_COLOR);
    }


    private static void filterHandEditor(UIForm formEditor, Form form)
    {
        if (!(formEditor instanceof UIModelForm modelForm) || !(form instanceof ModelForm targetForm))
        {
            return;
        }

        stripUnsupportedPanels(modelForm);

        UIModelFormPanel modelPanel = modelForm.modelPanel;

        if (modelPanel != null)
        {
            modelPanel.shapeKeysSection.removeFromParent();
            modelPanel.options.resize();

            ModelInstance model = ModelFormRenderer.getModel(targetForm);
            IBoneHierarchy hierarchy = model == null ? null : HandBoneHierarchy.wrap(model.model, targetForm);

            modelPanel.poseEditor.fillGroups(
                hierarchy,
                model == null ? null : model.getFlippedParts(),
                true,
                model == null ? null : model.getDisabledBones()
            );
        }
    }


    @SuppressWarnings("unchecked")
    private static void stripUnsupportedPanels(UIModelForm modelForm)
    {
        List<UIFormPanel<ModelForm>> keptPanels = new ArrayList<>();
        List<UIElement> keptTabs = new ArrayList<>();

        for (int i = 0; i < modelForm.panels.size(); i++)
        {
            UIFormPanel<ModelForm> panel = modelForm.panels.get(i);

            if (panel instanceof UIModelIKFormPanel
                || panel instanceof UIModelPhysicsFormPanel
                || panel instanceof UIModelConstraintsFormPanel)
            {
                if (modelForm.view == panel)
                {
                    modelForm.setPanel(modelForm.defaultPanel);
                }

                continue;
            }

            keptPanels.add(panel);

            if (i < modelForm.buttons.getTabCount())
            {
                keptTabs.add(modelForm.buttons.getTab(i));
            }
        }

        modelForm.panels.clear();
        modelForm.panels.addAll(keptPanels);
        modelForm.buttons.removeAll();

        for (UIElement tab : keptTabs)
        {
            modelForm.buttons.addTab(tab);
        }
    }


    /**
     * Custom {@link UIFormEditor} that restricts {@link UIModelForm} to hand bones and supported tabs.
     */
    private static class HandFormEditor extends UIFormEditor
    {
        public HandFormEditor(UIFormPalette palette)
        {
            super(palette);
        }


        @Override
        public boolean switchEditor(Form form)
        {
            boolean ok = super.switchEditor(form);

            if (ok)
            {
                filterHandEditor(this.editor, form);
            }

            return ok;
        }
    }
}
