package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.hand.HandSampler;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.forms.editors.UIForms;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.vfx.destruction.DestructionCapture;
import mchorse.bbs_mod.vfx.ui.VfxIcons;

import java.util.List;
import java.util.function.Consumer;

public class UICharactersListPanel extends UIElement
{
    private static final int BAR_HEIGHT = 20;
    private static final int BAR_ICON_SIZE = 20;
    private static final int BAR_ICON_MARGIN = 2;

    private final UIProjectPanel filmPanel;

    public final UIElement content = new UIElement();
    public final UIElement bar = new UIElement();
    public final UIIcon addReplay;
    public final UIIcon vfxCapture;
    public final UIIcon toTop;
    public final UIIcon toBottom;
    /**
     * The one thing the bar is worth its height for. Duplicating, removing and presets live in the
     * list's own context menu, where every other thing done to a replay lives; searching has
     * nowhere else to go, and a list of a hundred replays needs it far more than it needs buttons.
     */
    public final UITextbox search;

    public final UICharacterList replays;
    public final UIForms bodyParts;
    private Character bodyPartsReplay;
    private boolean povBodyPartsMode;
    private final IKey bodyPartsTitle = L10n.lang("bbs.ui.film.replays.body_parts");
    private final IKey povBodyPartsTitle = IKey.constant("POV Body parts");
    private final UISection bodyPartsSection = new UISection(this.bodyPartsTitle);

    public UICharactersListPanel(UIProjectPanel panel, Consumer<List<Character>> callback, Consumer<Form> formConsumer, Consumer<String> partConsumer)
    {
        this.filmPanel = panel;
        this.replays = new UICharacterList(callback, formConsumer, panel);
        this.bodyParts = new UIForms(list ->
        {
            if (!list.isEmpty())
            {
                partConsumer.accept(list.get(0).getPath());
            }
        });

        this.addReplay = new UIIcon(Icons.ADD, (b) -> this.replays.addReplay());
        this.addReplay.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_ADD);

        this.vfxCapture = new UIIcon(VfxIcons.DESTRUCTION, (b) ->
            b.getContext().replaceContextMenu((menu) ->
            {
                menu.action(VfxIcons.DESTRUCTION, IKey.constant("Capture Destruction Box"), () ->
                {
                    DestructionCapture.capture(this.replays.panel.getData());
                    this.replays.refreshReplayList();
                    this.replays.panel.getController().createEntities();
                });
                menu.action(VfxIcons.EXPLOSION, IKey.constant("Capture Explosion (sphere)"), () ->
                {
                    DestructionCapture.captureExplosion(this.replays.panel.getData());
                    this.replays.refreshReplayList();
                    this.replays.panel.getController().createEntities();
                });
                menu.action(VfxIcons.BEAM, IKey.constant("Capture devouring Beam"), () ->
                {
                    DestructionCapture.captureBeam(this.replays.panel.getData());
                    this.replays.refreshReplayList();
                    this.replays.panel.getController().createEntities();
                });
                menu.action(VfxIcons.DOME, IKey.constant("Capture levelling Dome"), () ->
                {
                    DestructionCapture.captureDome(this.replays.panel.getData());
                    this.replays.refreshReplayList();
                    this.replays.panel.getController().createEntities();
                });
                menu.action(Icons.UNDO, IKey.constant("Restore Last Captured Blocks"), () ->
                {
                    if (this.replays.panel != null)
                    {
                        this.replays.panel.flushUndo();
                    }

                    DestructionCapture.undo();
                });
            }));
        this.vfxCapture.tooltip(IKey.constant("Capture VFX from selection"));

        this.toTop = new UIIcon(Icons.ARROW_UP, (b) -> this.scrollToTop());
        this.toTop.tooltip(UIKeys.FILM_REPLAYS_TOP);

        this.toBottom = new UIIcon(Icons.ARROW_DOWN, (b) -> this.scrollToBottom());
        this.toBottom.tooltip(UIKeys.FILM_REPLAYS_BOTTOM);

        this.search = new UITextbox(1000, (text) -> this.replays.filter(text));
        this.search.placeholder(UIKeys.GENERAL_SEARCH);

        this.bar.relative(this.content).x(0).y(0).w(1F).h(BAR_HEIGHT);

        this.addReplay.relative(this.bar).x(0).y(0).w(BAR_ICON_SIZE).h(BAR_HEIGHT);
        this.vfxCapture.relative(this.bar).x(BAR_ICON_SIZE + BAR_ICON_MARGIN).y(0).w(BAR_ICON_SIZE).h(BAR_HEIGHT);
        this.search.relative(this.bar).x(2 * BAR_ICON_SIZE + 2 * BAR_ICON_MARGIN).y(0).w(1F, -4 * BAR_ICON_SIZE - 4 * BAR_ICON_MARGIN).h(BAR_HEIGHT);
        this.toTop.relative(this.bar).x(1F, -2 * BAR_ICON_SIZE - BAR_ICON_MARGIN).y(0).w(BAR_ICON_SIZE).h(BAR_HEIGHT);
        this.toBottom.relative(this.bar).x(1F, -BAR_ICON_SIZE).y(0).w(BAR_ICON_SIZE).h(BAR_HEIGHT);

        this.bar.add(this.addReplay, this.vfxCapture, this.search, this.toTop, this.toBottom);

        this.keys().register(Keys.REPLAYS_TOP, this::scrollToTop).inside().active(() -> this.filmPanel.getData() != null).category(UIKeys.FILM_REPLAY_TITLE);
        this.keys().register(Keys.REPLAYS_BOTTOM, this::scrollToBottom).inside().active(() -> this.filmPanel.getData() != null).category(UIKeys.FILM_REPLAY_TITLE);

        this.replays.relative(this.content).x(0).y(0, BAR_HEIGHT).w(1F).h(1F, -BAR_HEIGHT);
        int padding = UIConstants.MARGIN;

        this.bodyPartsSection.relative(this.content).x(padding).y(1F, -padding).w(1F, -padding * 2).anchorY(1F);
        this.bodyPartsSection.fields.add(this.bodyParts);
        /* Lay out the section first: its natural height sets the bottom of the replay list. */
        this.content.add(this.bar, this.bodyPartsSection, this.replays);

        this.content.relative(this).x(0).y(0).w(1F).h(1F);
        this.add(this.content);
    }


    public void scrollToTop()
    {
        this.replays.scroll.setScroll(0);
    }


    public void scrollToBottom()
    {
        Scroll scroll = this.replays.scroll;
        int size = this.replays.getList().size();
        int last = Math.max(0, size - 1);

        scroll.setScroll(last * scroll.scrollItemSize);
    }

    public String setBodyPartsReplay(Character replay, String path)
    {
        return this.setBodyPartsReplay(replay, path, this.filmPanel != null && this.filmPanel.isPovEditorSelected());
    }


    public String setBodyPartsReplay(Character replay, String path, boolean povMode)
    {
        double scroll = this.bodyPartsReplay == replay && this.povBodyPartsMode == povMode ? this.bodyParts.scroll.getScroll() : 0;

        this.bodyPartsReplay = replay;
        this.povBodyPartsMode = povMode;
        this.bodyPartsSection.title.label = povMode ? this.povBodyPartsTitle : this.bodyPartsTitle;

        if (replay == null)
        {
            this.bodyParts.clear();

            return "";
        }

        Form form = povMode ? HandSampler.resolveBaseForm(replay) : replay.form.get();

        this.bodyParts.setForm(form);
        this.bodyParts.scroll.setScroll(scroll);

        return this.bodyParts.setCurrentPath(path);
    }

    @Override
    public void resize()
    {
        boolean visible = this.bodyPartsReplay != null;
        int rowsHeight = this.bodyParts.getList().size() * this.bodyParts.scroll.scrollItemSize;
        int maxHeight = Math.min(160, this.getFlex().getH() / 2);

        this.bodyParts.h(Math.max(1, Math.min(rowsHeight, maxHeight)));
        this.bodyPartsSection.setVisible(visible);
        this.replays.hTo(visible ? this.bodyPartsSection.area : this.content.area, visible ? 0F : 1F);

        super.resize();
    }

    @Override
    public void render(UIContext context)
    {
        int barBg = BBSSettings.baseSurface();

        boolean hasData = this.filmPanel.getData() != null;
        boolean hasItems = hasData && !this.replays.getList().isEmpty();

        this.addReplay.setEnabled(hasData);
        this.toTop.setEnabled(hasItems);
        this.toBottom.setEnabled(hasItems);
        context.batcher.box(this.bar.area.x, this.bar.area.y, this.bar.area.ex(), this.bar.area.ey(), barBg);

        super.render(context);
    }
}
