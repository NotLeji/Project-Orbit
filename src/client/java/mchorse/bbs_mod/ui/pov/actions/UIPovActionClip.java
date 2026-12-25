package mchorse.bbs_mod.ui.pov.actions;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.replays.UICharactersEditor;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIProjectKeyframes;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.items.FoldState;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Shared base inspector for panel-first {@link PovActionClip} UIs with embedded
 * {@link UIKeyframeEditor} toggle support.
 */
public abstract class UIPovActionClip <T extends PovActionClip> extends UIClip<T>
{
    private static final Map<Class<?>, FoldState<String>> SECTION_FOLDS = new HashMap<>();
    public UIButton editKeyframes;
    public UIKeyframeEditor keyframeEditor;


    public UIPovActionClip(T clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected void addEnvelopes()
    {}


    /**
     * Returns whether {@code "Edit Keyframes"} should be shown for the clip's current mode.
     */
    protected boolean isKeyframesAllowed()
    {
        return true;
    }


    protected abstract String getKeyframeUndoId();


    protected abstract void collectKeyframeSheets(List<UIKeyframeSheet> sheets);


    protected void addSheet(List<UIKeyframeSheet> sheets, String label, int color, Icon icon, KeyframeChannel<?> channel)
    {
        this.addSheet(sheets, null, label, color, icon, channel);
    }


    protected void addSheet(List<UIKeyframeSheet> sheets, UIKeyframeSheet.Section section, String label, int color, Icon icon, KeyframeChannel<?> channel)
    {
        if (channel == null)
        {
            return;
        }

        UIKeyframeSheet sheet = new UIKeyframeSheet(channel.getId(), IKey.constant(label), color, channel, null).icon(icon);

        sheet.section = section;
        sheets.add(sheet);
    }


    protected void registerKeyframeControls()
    {
        this.keyframeEditor = new UIKeyframeEditor((consumer) -> new UIProjectKeyframes(this.editor, consumer));
        this.keyframeEditor.view.rulerRenderer((context) ->
        {
            if (this.editor instanceof UIClipsPanel clipsPanel && this.clip.getParent() instanceof Clips clips)
            {
                UICharactersEditor.renderRuler(context, this.keyframeEditor.view, clipsPanel, clips, this.clip.tick.get());
            }
        });
        this.keyframeEditor.view.duration(() -> this.clip.duration.get());
        this.keyframeEditor.setUndoId(this.getKeyframeUndoId());

        this.editKeyframes = new UIButton(UIKeys.CAMERA_PANELS_EDIT_KEYFRAMES, (b) -> this.openKeyframeEditor());
    }


    protected void openKeyframeEditor()
    {
        if (!this.isKeyframesAllowed())
        {
            return;
        }

        this.refreshKeyframeSheets();
        this.editor.embedView(this.keyframeEditor);
        this.keyframeEditor.view.resetView();
        this.keyframeEditor.view.getGraph().clearSelection();
    }


    protected void refreshKeyframeSheets()
    {
        if (this.keyframeEditor == null)
        {
            return;
        }

        List<UIKeyframeSheet> sheets = new ArrayList<>();

        this.collectKeyframeSheets(sheets);
        this.keyframeEditor.view.removeAllSheets();

        for (UIKeyframeSheet sheet : sheets)
        {
            this.keyframeEditor.view.addSheet(sheet);
        }

        FoldState<String> folds = SECTION_FOLDS.computeIfAbsent(this.getClass(), (k) -> new FoldState<>(true));

        this.keyframeEditor.view.getDopeSheet().setExpanded(folds);
    }


    protected float getActionSampleTick()
    {
        return this.getRelativeCursor();
    }


    protected <V> void writeChannelConstant(KeyframeChannel<V> channel, V value)
    {
        if (channel == null)
        {
            return;
        }

        float targetTick = channel.isEmpty() ? 0F : this.getActionSampleTick();

        this.editor.editMultiple(channel, (ch) -> PovActionClip.constant(ch, targetTick, value));
    }


    protected <V> void writeChannelLinear(KeyframeChannel<V> channel, V value)
    {
        if (channel == null)
        {
            return;
        }

        float targetTick = channel.isEmpty() ? 0F : this.getActionSampleTick();

        this.editor.editMultiple(channel, (ch) -> PovActionClip.linear(ch, targetTick, value));
    }


    @Override
    public void fillData()
    {
        super.fillData();

        if (this.editKeyframes != null)
        {
            this.editKeyframes.setVisible(this.isKeyframesAllowed());
        }

        this.refreshKeyframeSheets();
    }


    @Override
    public void applyUndoData(MapType data)
    {
        if ("pov_action_keyframes".equals(data.getString("embed")) && this.isKeyframesAllowed())
        {
            this.refreshKeyframeSheets();
            this.editor.embedView(this.keyframeEditor);
            this.keyframeEditor.view.resetView();
        }

        super.applyUndoData(data);
    }


    @Override
    public void collectUndoData(MapType data)
    {
        if (this.keyframeEditor != null && this.keyframeEditor.hasParent())
        {
            data.putString("embed", "pov_action_keyframes");
        }

        super.collectUndoData(data);
    }
}
