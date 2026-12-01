package mchorse.bbs_mod.lipsync.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.LipSyncSettings;
import mchorse.bbs_mod.lipsync.TextLipSync;
import mchorse.bbs_mod.lipsync.bake.KeyframeBaker;
import mchorse.bbs_mod.lipsync.bake.MouthProfile;
import mchorse.bbs_mod.lipsync.bake.MouthRig;
import mchorse.bbs_mod.lipsync.bake.PoseLibrary;
import mchorse.bbs_mod.lipsync.bake.TextureLibrary;
import mchorse.bbs_mod.lipsync.phonemes.Viseme;
import mchorse.bbs_mod.lipsync.phonemes.VisemeTimeline;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIFormPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIStringOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.RowStyle;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

/**
 * Form editor "Lip Sync" tab for mapping viseme poses/textures and previewing sample speech.
 */
public class UILipSyncFormPanel <T extends Form> extends UIFormPanel<T>
{
    private static final int MODE_POSES = 0;
    private static final int MODE_TEXTURES = 1;
    private static final int ROW_HEIGHT = 28;
    private static final float PLAY_TAIL = 10F;

    private static final Map<Form, Integer> MODES = new WeakHashMap<>();
    private static final Map<Form, Viseme> PICKED = new WeakHashMap<>();

    private static String phrase;

    private final ModeSwitch mode;
    private final UIText status;
    private final TextLipSync.Tables tables = new TextLipSync.Tables();

    private PoseLibrary poses;
    private TextureLibrary textures;
    private String loaded;
    private Playback playback;


    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <F extends UIForm> F attach(F editor)
    {
        editor.registerPanel(new UILipSyncFormPanel(editor), LipSyncKeys.FORM_TITLE, Icons.VOICE);

        return editor;
    }


    public UILipSyncFormPanel(UIForm editor)
    {
        super(editor);

        this.mode = new ModeSwitch();
        this.status = new UIText().color(Colors.GRAY, false);

        if (phrase == null)
        {
            phrase = LipSyncKeys.FORM_SAMPLE.get();
        }

        UITextbox text = new UITextbox((string) -> phrase = string)
        {
            @Override
            public boolean subKeyPressed(UIContext context)
            {
                if (this.isFocused() && (context.isPressed(GLFW.GLFW_KEY_ENTER) || context.isPressed(GLFW.GLFW_KEY_KP_ENTER)))
                {
                    UILipSyncFormPanel.this.play();

                    return true;
                }

                return super.subKeyPressed(context);
            }
        };

        text.setText(phrase);
        text.tooltip(LipSyncKeys.FORM_PLAY_TOOLTIP);

        UIIcon play = new UIIcon(() -> this.playback != null ? Icons.PAUSE : Icons.PLAY, (b) -> this.togglePlay());
        UIElement phraseRow = new UIElement();

        play.tooltip(() -> (this.playback != null ? LipSyncKeys.FORM_STOP_TOOLTIP : LipSyncKeys.FORM_PLAY_TOOLTIP).get());
        text.relative(phraseRow).w(1F, -UIConstants.CONTROL_HEIGHT - UIConstants.MARGIN).h(1F);
        play.relative(phraseRow).x(1F, -UIConstants.CONTROL_HEIGHT).wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        phraseRow.h(UIConstants.CONTROL_HEIGHT);
        phraseRow.add(text, play);

        this.options.add(this.mode, phraseRow);

        for (Viseme viseme : Viseme.values())
        {
            this.options.add(new Row(viseme));
        }

        this.options.add(this.status);
    }


    @Override
    public void startEdit(T form)
    {
        this.playback = null;
        MouthPreview.clear(this);

        super.startEdit(form);

        boolean model = form instanceof ModelForm;
        Integer remembered = MODES.get(form);

        this.mode.setVisible(model);
        this.mode.value = !model ? MODE_TEXTURES : remembered != null ? remembered : this.defaultMode((ModelForm) form);
        this.refresh();
    }


    @Override
    public void finishEdit()
    {
        this.playback = null;
        MouthPreview.clear(this);

        super.finishEdit();
    }


    @Override
    protected void onRemove(UIElement parent)
    {
        this.playback = null;
        MouthPreview.clear(this);

        super.onRemove(parent);
    }


    @Override
    public void render(UIContext context)
    {
        if (this.form != null && !Objects.equals(this.source(), this.loaded))
        {
            this.refresh();
        }

        if (this.playback != null && !this.playback.step())
        {
            this.playback = null;
            MouthPreview.clear(this);
        }

        Viseme picked = this.form == null ? null : PICKED.get(this.form);

        if (this.playback == null && picked != null && !MouthPreview.isShownBy(this))
        {
            this.preview(picked);
        }

        MouthPreview.confirm(this);

        super.render(context);
    }


    private int defaultMode(ModelForm form)
    {
        if (PoseLibrary.of(form.model.get()).isUsable())
        {
            return MODE_POSES;
        }

        Link closed = TextureLibrary.closedTexture(form);

        return closed != null && TextureLibrary.of(closed).isUsable() ? MODE_TEXTURES : MODE_POSES;
    }


    private String source()
    {
        if (this.mode.value == MODE_TEXTURES)
        {
            Link closed = TextureLibrary.closedTexture(this.form);

            return closed == null ? null : closed.toString();
        }

        return ((ModelForm) this.form).model.get();
    }


    private void switchMode(int mode)
    {
        this.mode.value = mode;
        MODES.put(this.form, mode);
        this.refresh();
    }


    private void refresh()
    {
        this.playback = null;
        MouthPreview.clear(this);

        this.poses = null;
        this.textures = null;
        this.loaded = this.source();

        IKey statusKey;

        if (this.mode.value == MODE_TEXTURES)
        {
            Link closed = TextureLibrary.closedTexture(this.form);

            this.textures = closed == null ? null : TextureLibrary.of(closed);
            statusKey = closed == null ? LipSyncKeys.FORM_NO_TEXTURE : this.textures.isUsable() ? null : LipSyncKeys.FORM_NOT_ENOUGH;
        }
        else
        {
            this.poses = PoseLibrary.of(((ModelForm) this.form).model.get());
            statusKey = this.poses.all().isEmpty() ? LipSyncKeys.FORM_NO_POSES : this.poses.isUsable() ? null : LipSyncKeys.FORM_NOT_ENOUGH;
        }

        this.status.setVisible(statusKey != null);
        this.status.text(statusKey == null ? IKey.EMPTY : statusKey);

        if (this.hasParent())
        {
            this.resize();
        }
    }


    private void pick(Viseme viseme)
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        PICKED.put(this.form, viseme);
        this.preview(viseme);

        if (this.textures != null)
        {
            Link closed = this.textures.closed();
            Link current = this.textures.texture(viseme);

            UITexturePicker.open(context, current == null ? closed : current, (link) ->
            {
                if (link != null && this.textures != null && closed.equals(this.textures.closed()))
                {
                    MouthProfile.setTexture(closed, viseme, viseme == Viseme.IDLE && link.equals(closed) ? null : link);
                    this.refresh();
                }
            });
        }
        else if (this.poses != null && !this.poses.all().isEmpty())
        {
            String model = this.poses.source();
            UIStringOverlayPanel[] panel = new UIStringOverlayPanel[1];

            panel[0] = new UIStringOverlayPanel(LipSyncKeys.FORM_PICK_POSE, true, this.poses.all(), (name) ->
            {
                MouthProfile.setPose(model, viseme, name);
                panel[0].close();
                this.refresh();
            });

            String current = this.poses.name(viseme);

            if (current != null)
            {
                panel[0].set(current);
            }

            UIOverlay.addOverlay(context, panel[0], 240, 0.6F);
        }
    }


    private void reset(Viseme viseme)
    {
        if (this.textures != null)
        {
            MouthProfile.setTexture(this.textures.closed(), viseme, null);
        }
        else if (this.poses != null)
        {
            MouthProfile.setPose(this.poses.source(), viseme, null);
        }

        PICKED.put(this.form, viseme);
        this.refresh();
    }


    private void togglePlay()
    {
        if (this.playback != null)
        {
            this.playback = null;
            MouthPreview.clear(this);
        }
        else
        {
            this.play();
        }
    }


    @SuppressWarnings({"unchecked", "rawtypes"})
    private void play()
    {
        if (this.form == null || phrase == null || phrase.isBlank())
        {
            return;
        }

        MouthRig rig = this.textures != null ? this.textures : this.poses;
        BaseValueBasic target = this.textures != null
            ? (this.form.getBasic("texture") instanceof ValueLink texture ? texture : null)
            : (this.form instanceof ModelForm model ? model.pose : null);

        if (rig == null || target == null || !rig.isUsable())
        {
            return;
        }

        TextLipSync.Plan plan = TextLipSync.plan(phrase, LipSyncSettings.textSpeed(), this.tables);

        if (!plan.hasSpeech())
        {
            return;
        }

        boolean stepped = !rig.isSmooth() || LipSyncSettings.keyframeCurve() == LipSyncSettings.CURVE_CONSTANT;
        List<VisemeTimeline.Key> keys = stepped
            ? VisemeTimeline.steps(plan.segments(), 0, plan.ticks(), 0F)
            : VisemeTimeline.keys(plan.segments(), 0, plan.ticks(), 0F);
        KeyframeChannel channel = new KeyframeChannel("preview", rig.isSmooth() ? KeyframeFactories.POSE : KeyframeFactories.LINK);

        for (VisemeTimeline.Key key : keys)
        {
            KeyframeBaker.insert(channel, rig, key, key.tick());
        }

        this.playback = new Playback(channel, keys, target, plan.ticks() + PLAY_TAIL);
    }


    private void preview(Viseme viseme)
    {
        if (this.textures != null && this.form.getBasic("texture") instanceof ValueLink texture)
        {
            MouthPreview.show(this, texture, this.textures.value(viseme));
        }
        else if (this.poses != null && this.form instanceof ModelForm model)
        {
            MouthPreview.show(this, model.pose, this.poses.value(viseme).copy());
        }
    }


    private class Playback
    {
        private final KeyframeChannel<?> channel;
        private final List<VisemeTimeline.Key> keys;
        private final BaseValueBasic<?> target;
        private final float length;
        private final long start = System.currentTimeMillis();
        private Viseme viseme = Viseme.IDLE;


        Playback(KeyframeChannel<?> channel, List<VisemeTimeline.Key> keys, BaseValueBasic<?> target, float length)
        {
            this.channel = channel;
            this.keys = keys;
            this.target = target;
            this.length = length;
        }


        boolean step()
        {
            float tick = (System.currentTimeMillis() - this.start) / 1000F * VisemeTimeline.TPS;

            if (tick > this.length)
            {
                return false;
            }

            for (VisemeTimeline.Key key : this.keys)
            {
                if (key.tick() > tick)
                {
                    break;
                }

                this.viseme = key.viseme();
            }

            MouthPreview.show(UILipSyncFormPanel.this, this.target, this.channel.interpolate(tick));

            return true;
        }
    }


    private class ModeSwitch extends UIElement
    {
        private final Icon[] icons = {Icons.POSE, Icons.MATERIAL};
        private final IKey[] labels = {LipSyncKeys.FORM_POSES, LipSyncKeys.FORM_TEXTURES};

        private int value;


        ModeSwitch()
        {
            this.h(UIConstants.CONTROL_HEIGHT);
        }


        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (context.mouseButton == 0 && this.area.isInside(context))
            {
                int index = context.mouseX < this.area.mx() ? MODE_POSES : MODE_TEXTURES;

                if (index != this.value)
                {
                    UIUtils.playClick();
                    UILipSyncFormPanel.this.switchMode(index);
                }

                return true;
            }

            return super.subMouseClicked(context);
        }


        @Override
        public void render(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();
            boolean hover = this.area.isInside(context);
            int half = this.area.w / 2;

            this.area.render(context.batcher, BBSSettings.deepSurface());

            for (int i = 0; i < 2; i++)
            {
                int x = this.area.x + i * half;
                int w = i == 0 ? half : this.area.w - half;
                boolean active = i == this.value;
                boolean cellHover = hover && (context.mouseX < this.area.mx()) == (i == 0);

                Area.SHARED.set(x, this.area.y, w, this.area.h);

                if (active)
                {
                    context.batcher.highlight(Area.SHARED, Direction.BOTTOM);
                }
                else if (cellHover)
                {
                    RowStyle.hover(context.batcher, x, this.area.y, w, this.area.h, 0);
                }

                if (cellHover && !active)
                {
                    context.requestCursor(GLFW.GLFW_HAND_CURSOR);
                }

                int color = active ? Colors.WHITE : cellHover ? Colors.LIGHTEST_GRAY : Colors.setA(Colors.WHITE, 0.35F);
                String label = this.labels[i].get();
                int room = w - 20;
                boolean withLabel = font.getWidth(label) <= room - 2;
                int contentW = 16 + (withLabel ? font.getWidth(label) + 2 : 0);
                int cx = x + (w - contentW) / 2;

                context.batcher.icon(this.icons[i], color, cx, this.area.my(), 0F, 0.5F);

                if (withLabel)
                {
                    context.batcher.text(label, cx + 18, this.area.my(font.getHeight()), color);
                }
            }

            super.render(context);
        }
    }


    private class Row extends UIElement
    {
        private final Viseme viseme;
        private final IKey letter;
        private final IKey more;


        Row(Viseme viseme)
        {
            this.viseme = viseme;
            this.letter = LipSyncKeys.shape(viseme);
            this.more = LipSyncKeys.shapeMore(viseme);

            this.h(ROW_HEIGHT);
            this.context((menu) -> menu.action(Icons.REFRESH, LipSyncKeys.FORM_RESET, () -> UILipSyncFormPanel.this.reset(viseme)));
        }


        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (context.mouseButton == 0 && this.area.isInside(context))
            {
                UIUtils.playClick();
                UILipSyncFormPanel.this.pick(this.viseme);

                return true;
            }

            return super.subMouseClicked(context);
        }


        @Override
        public void render(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();
            boolean hover = this.area.isInside(context);
            boolean picked = UILipSyncFormPanel.this.playback != null
                ? UILipSyncFormPanel.this.playback.viseme == this.viseme
                : UILipSyncFormPanel.this.form != null && PICKED.get(UILipSyncFormPanel.this.form) == this.viseme && MouthPreview.isShownBy(UILipSyncFormPanel.this);
            boolean lit = hover || picked;

            if (hover)
            {
                context.requestCursor(GLFW.GLFW_HAND_CURSOR);
            }

            RowStyle.row(context.batcher, this.area.x, this.area.y, this.area.w, this.area.h, this.viseme.rgb, false, hover, picked);

            int x = this.area.x + RowStyle.STRIPE + 4;
            String name = null;

            if (UILipSyncFormPanel.this.textures != null)
            {
                Link link = UILipSyncFormPanel.this.textures.texture(this.viseme);
                int size = this.area.h - 6;

                if (link != null)
                {
                    this.thumbnail(context, link, x, this.area.y + 3, size);
                    name = MouthProfile.fileName(link);
                }

                x += size + 4;
            }
            else if (UILipSyncFormPanel.this.poses != null)
            {
                name = UILipSyncFormPanel.this.poses.name(this.viseme);
            }

            int right = this.area.ex() - 4;
            int top = this.area.y + 3;
            String letterText = font.limitToWidth(this.letter.get(), right - x);

            context.batcher.text(letterText, x, top, RowStyle.textColor(lit));

            String moreText = this.more.get();
            int moreX = x + font.getWidth(letterText) + 4;

            if (!moreText.isEmpty() && moreX < right)
            {
                context.batcher.text(font.limitToWidth(moreText, right - moreX), moreX, top, RowStyle.textColor(lit, Colors.GRAY));
            }

            String value = font.limitToWidth(name == null ? "—" : name, right - x);

            context.batcher.text(value, x, top + 12, RowStyle.textColor(lit, name == null ? Colors.GRAY : Colors.LIGHTER_GRAY));

            super.render(context);
        }


        private void thumbnail(UIContext context, Link link, int x, int y, int size)
        {
            Texture texture = context.render.getTextures().getTexture(link);

            if (texture == null || texture.width <= 0 || texture.height <= 0)
            {
                return;
            }

            float scale = Math.min(size / (float) texture.width, size / (float) texture.height);
            float w = texture.width * scale;
            float h = texture.height * scale;

            context.batcher.fullTexturedBox(texture, x + (size - w) / 2F, y + (size - h) / 2F, w, h);
        }
    }
}
