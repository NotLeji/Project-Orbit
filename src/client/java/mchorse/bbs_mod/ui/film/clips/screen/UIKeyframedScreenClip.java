package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.clips.modules.UIPointModule;
import mchorse.bbs_mod.ui.film.replays.UICharactersEditor;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIProjectKeyframes;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.items.FoldState;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Shared keyframe-editor boilerplate, replay-style sections, and auto-track helpers for screen clips.
 */
public abstract class UIKeyframedScreenClip <T extends CameraClip> extends UIClip<T>
{
    private static final Map<Class<?>, FoldState<String>> SECTION_FOLDS = new HashMap<>();

    public UIButton edit;
    public UIKeyframeEditor keyframes;


    public UIKeyframedScreenClip(T clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected boolean hasKeyframeTracks()
    {
        return true;
    }


    protected abstract KeyframeChannel<?>[] getKeyframeChannels();


    protected abstract String getKeyframeUndoId();


    protected List<TrackSpec> getTrackSpecs()
    {
        KeyframeChannel<?>[] channels = this.getKeyframeChannels();
        List<TrackSpec> specs = new ArrayList<>(channels.length);

        for (KeyframeChannel<?> channel : channels)
        {
            specs.add(new TrackSpec(
                null,
                channel.getId(),
                IKey.constant(channel.getId()),
                channel.getId().hashCode() & Colors.RGB,
                Icons.CURVES,
                channel,
                null
            ));
        }

        return specs;
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.keyframes = new UIKeyframeEditor((consumer) -> new UIProjectKeyframes(this.editor, consumer));
        this.keyframes.view.rulerRenderer((context) ->
        {
            UICharactersEditor.renderRuler(context, this.keyframes.view, (UIClipsPanel) this.editor, (Clips) this.clip.getParent(), this.clip.tick.get());
        });
        this.keyframes.view.duration(() -> this.clip.duration.get());
        this.keyframes.setUndoId(this.getKeyframeUndoId());

        this.edit = new UIButton(UIKeys.GENERAL_EDIT, (b) ->
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
            this.keyframes.view.getGraph().clearSelection();
        });
        this.edit.keys().register(Keys.FORMS_EDIT, () -> this.edit.clickItself());
    }


    @Override
    public void fillData()
    {
        super.fillData();

        this.keyframes.view.removeAllSheets();

        for (TrackSpec spec : this.getTrackSpecs())
        {
            UIKeyframeSheet sheet = new UIKeyframeSheet(spec.id(), spec.title(), spec.color(), spec.channel(), spec.property()).icon(spec.icon());

            sheet.section = spec.section();
            this.keyframes.view.addSheet(sheet);
        }

        FoldState<String> folds = SECTION_FOLDS.computeIfAbsent(this.getClass(), (k) -> new FoldState<>(true));

        this.keyframes.view.getDopeSheet().setExpanded(folds);
    }


    @Override
    public void applyUndoData(MapType data)
    {
        if (this.getKeyframeUndoId().equals(data.getString("embed")))
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
        }

        super.applyUndoData(data);
    }


    @Override
    public void collectUndoData(MapType data)
    {
        if (this.keyframes.hasParent())
        {
            data.putString("embed", this.getKeyframeUndoId());
        }

        super.collectUndoData(data);
    }


    protected void resetAllValues()
    {}


    protected String getResetAllLabel()
    {
        return "Reset All";
    }


    protected void resetAll()
    {
        this.resetAllValues();
        this.editor.markLastUndoNoMerging();
        this.fillData();
    }


    protected void runReset(Runnable action)
    {
        action.run();
        this.editor.markLastUndoNoMerging();
        this.fillData();
    }


    protected void withResetMenu(UIElement element, String label, Runnable action)
    {
        element.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.raw("Reset " + label), () -> this.runReset(action));
            menu.action(Icons.REFRESH, IKey.raw(this.getResetAllLabel()), this::resetAll);
        });
    }


    protected void resetDouble(ValueDouble base, double def, KeyframeChannel<Double> channel)
    {
        this.editor.editMultiple(base, (v) -> v.set(def));

        if (!channel.isEmpty())
        {
            this.editor.editMultiple(channel, KeyframeChannel::removeAll);
        }
    }


    protected void resetPoint2D(ValuePoint base, double defX, double defY, KeyframeChannel<Double> xCh, KeyframeChannel<Double> yCh)
    {
        this.editor.editMultiple(base, (p) -> p.get().set(defX, defY, p.get().z));

        if (!xCh.isEmpty())
        {
            this.editor.editMultiple(xCh, KeyframeChannel::removeAll);
        }

        if (!yCh.isEmpty())
        {
            this.editor.editMultiple(yCh, KeyframeChannel::removeAll);
        }
    }


    protected void resetColorInt(ValueInt base, int defColor, KeyframeChannel<Color> channel)
    {
        this.editor.editMultiple(base, (v) -> v.set(defColor));

        if (!channel.isEmpty())
        {
            this.editor.editMultiple(channel, KeyframeChannel::removeAll);
        }
    }


    protected void resetColorValue(ValueColor base, Color defColor, KeyframeChannel<Color> channel)
    {
        this.editor.editMultiple(base, (v) -> v.set(defColor.copy()));

        if (!channel.isEmpty())
        {
            this.editor.editMultiple(channel, KeyframeChannel::removeAll);
        }
    }


    protected <V> void insertAutoKeyframe(KeyframeChannel<V> channel, V value)
    {
        float tick = this.getRelativeCursor();

        this.editor.editMultiple(channel, (ch) -> ch.insert(tick, value));
    }


    protected UITrackpad autoTrackpad(ValueDouble base, double defaultValue, KeyframeChannel<Double> channel)
    {
        return this.autoTrackpad(base, defaultValue, channel, "Value");
    }


    protected UITrackpad autoTrackpad(ValueDouble base, double defaultValue, KeyframeChannel<Double> channel, String label)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            if (this.isAutoTrackEnabled())
            {
                double chVal = v - (base.get() - defaultValue);

                this.insertAutoKeyframe(channel, chVal);
            }
            else if (!channel.isEmpty())
            {
                double newBase = v - (channel.interpolate(this.getRelativeCursor()) - defaultValue);

                this.editor.editMultiple(base, (d) -> d.set(newBase));
            }
            else
            {
                this.editor.editMultiple(base, (d) -> d.set(v));
            }
        });

        this.withResetMenu(trackpad, label, () -> this.resetDouble(base, defaultValue, channel));

        return this.bind(trackpad, () ->
        {
            double val = channel.isEmpty()
                ? base.get()
                : (base.get() - defaultValue) + channel.interpolate(this.getRelativeCursor());

            trackpad.setValue(val);
        });
    }


    protected UITrackpad autoOverrideTrackpad(ValueDouble base, KeyframeChannel<Double> channel)
    {
        return this.autoOverrideTrackpad(base, base.get(), channel);
    }


    protected UITrackpad autoOverrideTrackpad(ValueDouble base, double defaultValue, KeyframeChannel<Double> channel)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            if (this.isAutoTrackEnabled())
            {
                this.insertAutoKeyframe(channel, v);
            }
            else
            {
                this.editor.editMultiple(base, (d) -> d.set(v));
            }
        });

        this.withResetMenu(trackpad, "Value", () -> this.resetDouble(base, defaultValue, channel));

        return this.bind(trackpad, () ->
        {
            double val = channel.isEmpty() ? base.get() : channel.interpolate(this.getRelativeCursor());

            trackpad.setValue(val);
        });
    }


    protected UIColor autoColor(ValueColor base, Color defColor, KeyframeChannel<Color> channel)
    {
        UIColor picker = new UIColor((c) ->
        {
            Color col = Color.rgba(c);

            if (this.isAutoTrackEnabled())
            {
                this.insertAutoKeyframe(channel, col);
            }
            else
            {
                this.editor.editMultiple(base, (v) -> v.set(col));
            }
        });

        picker.withDefault(() -> defColor.getRGBColor(), () -> this.runReset(() -> this.resetColorValue(base, defColor, channel)));

        return this.bind(picker, () ->
        {
            Color col = channel.isEmpty() ? base.get() : channel.interpolate(this.getRelativeCursor(), base.get());

            picker.setColor(col.getARGBColor());
        });
    }


    protected UIColor autoColor(ValueColor base, KeyframeChannel<Color> channel)
    {
        return this.autoColor(base, Color.rgba(Colors.A100), channel);
    }


    protected UIColor autoColorInt(ValueInt base, int defColor, KeyframeChannel<Color> channel)
    {
        UIColor picker = new UIColor((c) ->
        {
            if (this.isAutoTrackEnabled())
            {
                this.insertAutoKeyframe(channel, Color.rgb(c));
            }
            else
            {
                this.editor.editMultiple(base, (v) -> v.set(c));
            }
        });

        picker.withDefault(() -> defColor, () -> this.runReset(() -> this.resetColorInt(base, defColor, channel)));

        return this.bind(picker, () ->
        {
            int col = channel.isEmpty() ? base.get() : channel.interpolate(this.getRelativeCursor(), Color.rgb(base.get())).getRGBColor();

            picker.setColor(col);
        });
    }


    protected UIPointModule autoPoint2D(IKey title, ValuePoint base, double defX, double defY, KeyframeChannel<Double> xCh, KeyframeChannel<Double> yCh, boolean override)
    {
        UIPointModule module = new UIPointModule(this.editor, title).only2d().contextMenu();

        module.point = base;
        module.x.callback = (v) ->
        {
            if (this.isAutoTrackEnabled())
            {
                double chVal = override ? v : v - (base.get().x - defX);

                this.insertAutoKeyframe(xCh, chVal);
            }
            else if (!override && !xCh.isEmpty())
            {
                double newBase = v - (xCh.interpolate(this.getRelativeCursor()) - defX);

                this.editor.editMultiple(base, (p) -> p.get().x = newBase);
            }
            else
            {
                this.editor.editMultiple(base, (p) -> p.get().x = v);
            }
        };
        module.y.callback = (v) ->
        {
            if (this.isAutoTrackEnabled())
            {
                double chVal = override ? v : v - (base.get().y - defY);

                this.insertAutoKeyframe(yCh, chVal);
            }
            else if (!override && !yCh.isEmpty())
            {
                double newBase = v - (yCh.interpolate(this.getRelativeCursor()) - defY);

                this.editor.editMultiple(base, (p) -> p.get().y = newBase);
            }
            else
            {
                this.editor.editMultiple(base, (p) -> p.get().y = v);
            }
        };

        this.withResetMenu(module.x, "X", () ->
        {
            this.editor.editMultiple(base, (p) -> p.get().x = defX);

            if (!xCh.isEmpty())
            {
                this.editor.editMultiple(xCh, KeyframeChannel::removeAll);
            }
        });
        this.withResetMenu(module.y, "Y", () ->
        {
            this.editor.editMultiple(base, (p) -> p.get().y = defY);

            if (!yCh.isEmpty())
            {
                this.editor.editMultiple(yCh, KeyframeChannel::removeAll);
            }
        });
        this.withResetMenu(module, title.get(), () -> this.resetPoint2D(base, defX, defY, xCh, yCh));

        this.bind(module.x, () ->
        {
            float t = this.getRelativeCursor();
            double vx = xCh.isEmpty() ? base.get().x : (override ? xCh.interpolate(t) : (base.get().x - defX) + xCh.interpolate(t));

            module.x.setValue(vx);
        });
        this.bind(module.y, () ->
        {
            float t = this.getRelativeCursor();
            double vy = yCh.isEmpty() ? base.get().y : (override ? yCh.interpolate(t) : (base.get().y - defY) + yCh.interpolate(t));

            module.y.setValue(vy);
        });

        return module;
    }


    public static record TrackSpec(UIKeyframeSheet.Section section, String id, IKey title, int color, Icon icon, KeyframeChannel<?> channel, BaseValueBasic<?> property)
    {}
}
