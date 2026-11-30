package mchorse.bbs_mod.settings.ui;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.camera.values.ValuePosition;
import mchorse.bbs_mod.fonts.FontManager;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.value.ValueKeyCombo;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValuePlacement;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.settings.values.misc.ValueVector4f;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.settings.values.ui.ValueKeyframeStyle;
import mchorse.bbs_mod.settings.values.ui.ValueLanguage;
import mchorse.bbs_mod.settings.values.ui.ValueOrder;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.clips.widgets.UIPlacement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UIKeybind;
import mchorse.bbs_mod.ui.framework.elements.input.UIOrder;
import mchorse.bbs_mod.ui.framework.elements.input.UISimpleTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.UINumericInput;
import mchorse.bbs_mod.ui.framework.elements.context.UIInterpolationContextMenu;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.overlays.UIKeyframeStyleOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UILabelOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UISoundOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIStringOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.pov.UICursorCropOverlayPanel;
import mchorse.bbs_mod.ui.utils.Label;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.values.UIValues;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class UIValueMap
{
    private static Map<Class<? extends BaseValue>, IUIValueFactory<? extends BaseValue>> factories = new HashMap<>();

    /**
     * Fills the registry. Called by BBS while it initialises, and followed by the event that
     * lets addons add to it.
     *
     * <p>This used to be a static initialiser, which ran whenever something first touched the
     * class — a moment nobody chose and an addon could not aim at.</p>
     */
    public static void setup()
    {
        registerNumericEditors();
        registerSettingsEditors();
        registerClipValueEditors();
    }


    private static void registerNumericEditors()
    {
        register(ValueBoolean.class, (value, ui) ->
        {
            UIToggle toggle = UIValueFactory.booleanUI(value, null);
            toggle.resetFlex();
            return Arrays.asList(toggle);
        });

        register(ValueDouble.class, (value, ui) ->
        {
            UINumericInput<?> trackpad = UIValueFactory.doubleUI(value, null);

            trackpad.w(90);

            return Arrays.asList(UIValueFactory.column(trackpad, value));
        });

        register(ValueFloat.class, (value, ui) ->
        {
            UINumericInput<?> trackpad = UIValueFactory.floatUI(value, null);

            trackpad.w(90);

            return Arrays.asList(UIValueFactory.column(trackpad, value));
        });

        register(ValueInt.class, (value, ui) ->
        {
            if (value == BBSSettings.editorPreviewSizeMode)
            {
                UICirculate button = new UICirculate(null);
                button.addLabel(UIKeys.CONFIG_EDITOR_PREVIEW_MODE_EXPORT);
                button.addLabel(UIKeys.CONFIG_EDITOR_PREVIEW_MODE_CUSTOM);
                button.addLabel(UIKeys.CONFIG_EDITOR_PREVIEW_MODE_AUTO);
                button.callback = (b) ->
                {
                    value.set(button.getValue());

                    if (ui instanceof UISettingsOverlayPanel panel)
                    {
                        panel.refresh();
                    }
                };
                button.valueBinding(() -> button.setValue(value.get()));
                button.w(90);

                return Arrays.asList(UIValueFactory.column(button, value));
            }

            if (value.getSubtype() == ValueInt.Subtype.COLOR || value.getSubtype() == ValueInt.Subtype.COLOR_ALPHA)
            {
                UIColor color = UIValueFactory.colorUI(value, null);

                color.w(90);

                return Arrays.asList(UIValueFactory.column(color, value));
            }
            else if (value.getSubtype() == ValueInt.Subtype.MODES)
            {
                UICirculate button = new UICirculate(null);

                for (IKey key : value.getLabels())
                {
                    button.addLabel(key);
                }

                button.callback = (b) -> value.set(button.getValue());
                button.valueBinding(() -> button.setValue(value.get()));
                button.w(90);

                return Arrays.asList(UIValueFactory.column(button, value));
            }

            UINumericInput<?> trackpad = UIValueFactory.intUI(value, null);

            trackpad.w(90);

            return Arrays.asList(UIValueFactory.column(trackpad, value));
        });
    }


    private static void registerSettingsEditors()
    {
        register(ValueLanguage.class, (value, ui) ->
        {
            UIButton button = new UIButton(UIKeys.LANGUAGE_PICK, (b) ->
            {
                List<Label<String>> labels = BBSModClient.getL10n().getSupportedLanguageLabels();
                UILabelOverlayPanel<String> panel = new UILabelOverlayPanel<>(UIKeys.LANGUAGE_PICK_TITLE, labels, (str) -> value.set(str.value));

                panel.set(value.get());
                UIOverlay.addOverlay(ui.getContext(), panel);
            });

            button.w(90);

            UIText credits = new UIText().text(UIKeys.LANGUAGE_CREDITS).updates();

            return Arrays.asList(UIValueFactory.column(button, value), credits.marginBottom(8));
        });

        register(ValueLink.class, (value, ui) ->
        {
            String id = value.getId();
            IKey label = id.equals("audio")
                ? UIKeys.CAMERA_PANELS_AUDIO_PICK_AUDIO
                : (id.equals("font") ? UIKeys.CAMERA_PANELS_SUBTITLE_FONT_PICK : UIKeys.TEXTURE_PICK_TEXTURE);
            UIButton pick = new UIButton(label, (button) ->
            {
                if (id.equals("audio"))
                {
                    UISoundOverlayPanel panel = new UISoundOverlayPanel(value::set, ui.getContext());

                    UIOverlay.addOverlay(ui.getContext(), panel.set(value.get()));
                }
                else if (id.equals("font"))
                {
                    UIStringOverlayPanel panel = UIStringOverlayPanel.links(UIKeys.CAMERA_PANELS_SUBTITLE_FONT_PICK, FontManager.getFontLinks(), value::set);

                    UIOverlay.addOverlay(ui.getContext(), panel.set(value.get()));
                }
                else
                {
                    UITexturePicker.open(ui.getContext(), value.get(), value::set);
                }
            });

            pick.w(90);

            return Arrays.asList(UIValueFactory.column(pick, value));
        });

        register(ValueString.class, (value, ui) ->
        {
            if (value == BBSSettings.keyframeDefaultInterpolation)
            {
                UIIcon button = new UIIcon(
                    () -> UIInterpolationContextMenu.INTERP_ICON_MAP.getOrDefault(BBSSettings.getDefaultKeyframeInterpolation(), Icons.INTERP_LINEAR),
                    (b) ->
                    {
                        /* Open the same interpolation picker used everywhere else (grid + graph preview),
                         * seeded from the current value, and store the picked type's key back. */
                        Interpolation interpolation = new Interpolation("interp", Interpolations.MAP, BBSSettings.getDefaultKeyframeInterpolation());

                        b.getContext().replaceContextMenu(new UIInterpolationContextMenu(interpolation)
                            .callback(() -> value.set(interpolation.getInterp().getKey())));
                    }
                );

                return Arrays.asList(UIValueFactory.column(button, value));
            }

            UITextbox textbox = UIValueFactory.stringUI(value, null);

            textbox.w(90);

            return Arrays.asList(UIValueFactory.column(textbox, value));
        });

        register(ValueOrder.class, (value, ui) ->
        {
            return Arrays.asList(UIValueFactory.column(new UIOrder(value), value));
        });

        /* The very panel that restyles a keyframe, pointed at the style new keyframes are born with */
        register(ValueKeyframeStyle.class, (value, ui) ->
        {
            UIButton button = new UIButton(UIKeys.CONFIG_KEYFRAME_STYLE_EDIT, (b) -> UIOverlay.addOverlay(
                ui.getContext(),
                new UIKeyframeStyleOverlayPanel(value.get(), (style) -> value.set(style.copy())),
                220, 200
            ));

            button.w(90);

            return Arrays.asList(UIValueFactory.column(button, value));
        });

        register(ValueKeyCombo.class, (value, ui) ->
        {
            UILabel label = UI.label(value.get().label, 0).labelAnchor(0, 0.5F);
            UIKeybind keybind = new UIKeybind(value::set).mouse().escape();

            keybind.setKeyCombo(value.get());
            keybind.w(100);

            return Arrays.asList(UI.row(label, keybind).tooltip(value.get().label));
        });

        register(BBSSettings.BakeToggleAllValue.class, (value, ui) ->
        {
            UIToggle toggle = UIValueFactory.booleanUI(value, (b) ->
            {
                if (ui instanceof UISettingsOverlayPanel panel)
                {
                    panel.refresh();
                }
            });

            toggle.resetFlex();

            return Arrays.asList(toggle);
        });
    }

    private static void registerClipValueEditors()
    {
        register(ValueVector4f.class, (value, ui) ->
        {
            UIButton button = new UIButton(UIKeys.FORMS_EDITORS_BILLBOARD_EDIT_CROP, (b) ->
            {
                Link texture = resolveCropTexture(value);

                UIOverlay.addOverlay(ui.getContext(), new UICursorCropOverlayPanel(texture, value.get(), value::set), 0.5F, 0.5F);
            });

            button.w(90);

            return Arrays.asList(UIValueFactory.column(button, value));
        });

        register(ValueColor.class, (value, ui) ->
        {
            UIColor color = new UIColor((integer) -> value.set(Color.rgba(integer)));

            color.withAlpha();
            color.tooltip(UIValueFactory.getValueComment(value));
            color.valueBinding(() -> color.setColor(value.get().getARGBColor()));
            color.w(90);

            return Arrays.asList(UIValueFactory.column(color, value));
        });

        register(ValuePoint.class, (value, ui) ->
        {
            UIElement row = createPointRow(value.get(), (mutator) ->
            {
                Point copy = value.get().copy();

                mutator.accept(copy);
                value.set(copy);
            });

            return Arrays.asList(UIValueFactory.column(row, value));
        });

        register(ValuePosition.class, (value, ui) ->
        {
            Position pos = value.get();
            UIElement pointRow = createPointRow(pos.point, (mutator) ->
            {
                Position copy = new Position();

                copy.set(value.get());
                mutator.accept(copy.point);
                value.set(copy);
            });
            UITrackpad yaw = createAngleTrackpad(UIKeys.CAMERA_PANELS_YAW, pos.angle.yaw, (v) -> updatePosition(value, (p) -> p.angle.yaw = v.floatValue()));
            UITrackpad pitch = createAngleTrackpad(UIKeys.CAMERA_PANELS_PITCH, pos.angle.pitch, (v) -> updatePosition(value, (p) -> p.angle.pitch = v.floatValue()));
            UITrackpad roll = createAngleTrackpad(UIKeys.CAMERA_PANELS_ROLL, pos.angle.roll, (v) -> updatePosition(value, (p) -> p.angle.roll = v.floatValue()));
            UITrackpad fov = createAngleTrackpad(UIKeys.CAMERA_PANELS_FOV, pos.angle.fov, (v) -> updatePosition(value, (p) -> p.angle.fov = v.floatValue()));
            UIElement angleRow = UI.row(yaw, pitch, roll, fov);

            angleRow.h(20);

            return Arrays.asList(UIValueFactory.column(pointRow, value), angleRow);
        });

        register(ValueTransform.class, (value, ui) ->
        {
            UIButton button = new UIButton(UIKeys.GENERAL_EDIT, (b) ->
            {
                UIOverlayPanel overlay = new UIOverlayPanel(UIValueFactory.getValueLabel(value));
                UISimpleTransform editor = new UISimpleTransform(null);

                editor.setValue(value);

                UIScrollView view = UI.scrollView(6, 8, editor);

                view.full(overlay.content);
                overlay.content.add(view);
                UIOverlay.addOverlay(ui.getContext(), overlay, 260, 175);
            });

            button.w(90);

            return Arrays.asList(UIValueFactory.column(button, value));
        });

        register(ValuePlacement.class, (value, ui) ->
        {
            UIButton button = new UIButton(UIKeys.GENERAL_EDIT, (b) ->
            {
                UIOverlayPanel overlay = new UIOverlayPanel(UIValueFactory.getValueLabel(value));
                UIPlacement editor = new UIPlacement(new Placement(), value::set);

                editor.setPlacement(value.get());

                UIScrollView view = UI.scrollView(6, 8, editor.fields());

                view.full(overlay.content);
                overlay.content.add(view);
                UIOverlay.addOverlay(ui.getContext(), overlay, 240, 260);
            });

            button.w(90);

            return Arrays.asList(UIValueFactory.column(button, value));
        });
    }

    private static Link resolveCropTexture(ValueVector4f value)
    {
        if (value == BBSSettings.povCursorCrop)
        {
            return BBSSettings.povCursorTexture != null ? BBSSettings.povCursorTexture.get() : null;
        }

        if (value.getParent() instanceof BaseValueGroup group && group.get("cursor_texture") instanceof ValueLink linkVal)
        {
            return linkVal.get();
        }

        return null;
    }

    private static UIElement createPointRow(Point initial, Consumer<Consumer<Point>> updater)
    {
        UITrackpad x = new UITrackpad((v) -> updater.accept((p) -> p.x = v));
        UITrackpad y = new UITrackpad((v) -> updater.accept((p) -> p.y = v));
        UITrackpad z = new UITrackpad((v) -> updater.accept((p) -> p.z = v));

        x.values(0.1F).tooltip(UIKeys.GENERAL_X);
        y.values(0.1F).tooltip(UIKeys.GENERAL_Y);
        z.values(0.1F).tooltip(UIKeys.GENERAL_Z);
        x.setValue(initial.x);
        y.setValue(initial.y);
        z.setValue(initial.z);

        UIElement row = UI.row(x, y, z);

        row.w(160);

        return row;
    }

    private static UITrackpad createAngleTrackpad(IKey tooltip, float initial, Consumer<Double> callback)
    {
        UITrackpad trackpad = new UITrackpad(callback);

        trackpad.tooltip(tooltip);
        trackpad.setValue(initial);

        return trackpad;
    }

    private static void updatePosition(ValuePosition value, Consumer<Position> mutator)
    {
        Position copy = new Position();

        copy.set(value.get());
        mutator.accept(copy);
        value.set(copy);
    }

    public static <T extends BaseValue> void register(Class<T> clazz, IUIValueFactory<T> factory)
    {
        factories.put(clazz, factory);
    }

    public static <T extends BaseValue> List<UIElement> create(T value, UIElement element)
    {
        IUIValueFactory<T> factory = (IUIValueFactory<T>) factories.get(value.getClass());

        if (factory == null)
        {
            return Collections.emptyList();
        }

        List<UIElement> elements = factory.create(value, element);

        /* Every setting answers a right click the same way, so it is hung here
         * rather than in each factory above. Rebuilding the list is what puts
         * the reset on screen — the widgets read their value when they are
         * made, not while they live. */
        Runnable refresh = element instanceof UISettingsOverlayPanel panel ? panel::refresh : null;

        for (UIElement created : elements)
        {
            UIValues.resettable(created, value, refresh);
        }

        return elements;
    }

    public static interface IUIValueFactory <T extends BaseValue>
    {
        public List<UIElement> create(T value, UIElement element);
    }
}
