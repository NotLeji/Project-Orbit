package mchorse.bbs_mod.lipsync.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lipsync.LipSyncController;
import mchorse.bbs_mod.lipsync.LipSyncJob;
import mchorse.bbs_mod.lipsync.LipSyncKeys;
import mchorse.bbs_mod.lipsync.LipSyncTarget;
import mchorse.bbs_mod.lipsync.TextLipSync;
import mchorse.bbs_mod.lipsync.bake.MouthRig;
import mchorse.bbs_mod.lipsync.model.Language;
import mchorse.bbs_mod.lipsync.model.Languages;
import mchorse.bbs_mod.lipsync.phonemes.Viseme;
import mchorse.bbs_mod.ui.film.replays.UICharactersEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.EnumMap;
import java.util.Map;

/**
 * Right-side keyframe editor panel for the dedicated {@code lipsync} track.
 * Provides one-click viseme buttons, mouth rig status, audio/text lip-sync generation,
 * job progress/cancel, and quick language/model controls.
 */
public class UILipSyncKeyframeFactory extends UIKeyframeFactory<String>
{
    private static final Viseme[] GRID_ORDER =
    {
        Viseme.IDLE, Viseme.A, Viseme.O,
        Viseme.U, Viseme.EE, Viseme.B,
        Viseme.F, Viseme.D, Viseme.L
    };

    private static final int WARN_COLOR = 0xffff8a80;

    private final Map<Viseme, UIButton> visemeButtons = new EnumMap<>(Viseme.class);
    private final UIButton offButton;
    private final UIText rigStatus;
    private final UIText jobStatus;
    private final UIButton generateAudio;
    private final UIButton generateText;
    private final UIButton cancelJob;
    private final UIButton languageButton;
    private final UIButton modelsButton;


    public UILipSyncKeyframeFactory(Keyframe<String> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        UIElement grid = UI.column(UIConstants.MARGIN, 0);

        for (int row = 0; row < 3; row++)
        {
            UIButton[] rowButtons = new UIButton[3];

            for (int col = 0; col < 3; col++)
            {
                Viseme viseme = GRID_ORDER[row * 3 + col];
                UIButton button = new UIButton(LipSyncKeys.shape(viseme), (b) -> this.selectViseme(viseme));
                IKey more = LipSyncKeys.shapeMore(viseme);

                if (more != null && !more.get().isEmpty())
                {
                    button.tooltip(IKey.constant(LipSyncKeys.shape(viseme).get() + " (" + more.get() + ")"));
                }

                this.visemeButtons.put(viseme, button);
                rowButtons[col] = button;
            }

            grid.add(UI.row(UIConstants.MARGIN, 0, UIConstants.CONTROL_HEIGHT, rowButtons));
        }

        this.offButton = new UIButton(LipSyncKeys.PANEL_NONE, (b) -> this.clearViseme());
        this.rigStatus = new UIText().color(Colors.GRAY, false);
        this.jobStatus = new UIText().color(Colors.LIGHTEST_GRAY, false);

        this.generateAudio = new UIButton(LipSyncKeys.GENERATE, (b) -> this.runAudioGenerate());
        this.generateText = new UIButton(LipSyncKeys.TEXT_GENERATE, (b) -> this.runTextGenerate());
        this.cancelJob = new UIButton(LipSyncKeys.CANCEL, (b) -> this.cancelActiveJob());
        this.cancelJob.color(0xc93b3b);

        this.languageButton = new UIButton(IKey.EMPTY, (b) -> this.pickLanguage());
        this.modelsButton = new UIButton(LipSyncKeys.CONFIG_MODEL_OPEN_MANAGER, (b) -> this.openModelManager());

        this.scroll.add(
            UI.column(UIConstants.MARGIN, 0,
                UI.label(LipSyncKeys.PANEL_SHAPES),
                grid,
                this.offButton
            ).marginTop(UIConstants.SECTION_GAP),
            UI.column(UIConstants.MARGIN, 0,
                UI.label(LipSyncKeys.PANEL_ACTIONS),
                this.rigStatus,
                this.jobStatus,
                this.generateAudio,
                this.generateText,
                this.cancelJob,
                this.languageButton,
                this.modelsButton
            ).marginTop(UIConstants.SECTION_GAP)
        );

        this.update();
    }


    private void selectViseme(Viseme viseme)
    {
        this.setValue(viseme.id);

        Keyframe<String> target = this.getEditTarget();

        if (target != null)
        {
            target.getStyle().setColor(Color.rgb(viseme.rgb));
            target.getStyle().setFilled(true);
        }

        this.refreshVisemeHighlights();
    }


    private void clearViseme()
    {
        this.setValue("");

        Keyframe<String> target = this.getEditTarget();

        if (target != null)
        {
            target.getStyle().setColor(null);
        }

        this.refreshVisemeHighlights();
    }


    private void runAudioGenerate()
    {
        UICharactersEditor replaysEditor = this.findReplaysEditor();
        UIKeyframeSheet sheet = this.findSheet();

        if (replaysEditor != null && sheet != null)
        {
            LipSyncController.generate(replaysEditor, sheet);
        }
    }


    private void runTextGenerate()
    {
        UICharactersEditor replaysEditor = this.findReplaysEditor();
        UIKeyframeSheet sheet = this.findSheet();

        if (replaysEditor != null && sheet != null)
        {
            TextLipSync.open(replaysEditor, sheet);
        }
    }


    private void cancelActiveJob()
    {
        LipSyncJob job = LipSyncJob.current();

        if (job != null && !job.isFinished())
        {
            job.cancel();
        }
    }


    private void pickLanguage()
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        LanguagePicker.open(context, (picked) -> this.refreshLanguageLabel());
    }


    private void openModelManager()
    {
        UIContext context = this.getContext();

        if (context != null)
        {
            UIOverlay.addOverlay(context, new UIModelDownloadOverlayPanel(Languages.current(), true));
        }
    }


    private UICharactersEditor findReplaysEditor()
    {
        return this.editor == null ? null : this.editor.getParent(UICharactersEditor.class);
    }


    private UIKeyframeSheet findSheet()
    {
        return this.editor == null ? null : this.editor.getGraph().getSheet(this.keyframe);
    }


    private void refreshVisemeHighlights()
    {
        String value = this.getDisplayValue();
        Viseme active = value == null || value.isBlank() ? null : Viseme.byId(value.trim());
        int muted = BBSSettings.deepSurface() & Colors.RGB;

        for (Map.Entry<Viseme, UIButton> entry : this.visemeButtons.entrySet())
        {
            UIButton button = entry.getValue();

            if (entry.getKey() == active)
            {
                button.color(entry.getKey().rgb);
            }
            else
            {
                button.color(muted);
            }
        }

        if (active == null)
        {
            this.offButton.color(BBSSettings.primaryColor(Colors.A100));
        }
        else
        {
            this.offButton.color(muted);
        }
    }


    private void refreshRigStatus()
    {
        UIKeyframeSheet sheet = this.findSheet();
        Form form = sheet == null || sheet.property == null ? null : FormUtils.getForm(sheet.property);
        MouthRig<?> rig = LipSyncTarget.detectRig(form);

        if (rig != null && rig.isUsable())
        {
            IKey kind = rig.isSmooth() ? LipSyncKeys.FORM_POSES : LipSyncKeys.FORM_TEXTURES;

            this.rigStatus.color(Colors.GRAY, false);
            this.rigStatus.text(LipSyncKeys.PANEL_RIG_READY.format(kind.get(), rig.mappedCount()));
        }
        else
        {
            this.rigStatus.color(WARN_COLOR, false);
            this.rigStatus.text(LipSyncKeys.PANEL_RIG_MISSING);
        }
    }


    private void refreshLanguageLabel()
    {
        Language language = Languages.current();
        String name = language == null ? "?" : language.name();

        this.languageButton.label = LipSyncKeys.LANGUAGE.format(name);
    }


    private void refreshJobState()
    {
        LipSyncJob job = LipSyncJob.current();
        boolean busy = job != null && !job.isFinished();

        this.generateAudio.setVisible(!busy);
        this.generateText.setVisible(!busy);
        this.cancelJob.setVisible(busy);

        if (job == null)
        {
            this.jobStatus.setVisible(false);

            return;
        }

        IKey label = switch (job.stage())
        {
            case LOADING -> LipSyncKeys.PROGRESS_LOADING;
            case RECOGNIZING -> LipSyncKeys.PROGRESS_RECOGNIZING.format(job.progress());
            case BAKING -> LipSyncKeys.PROGRESS_BAKING;
            case DONE -> LipSyncKeys.PROGRESS_DONE.format(job.written());
            case NO_SPEECH -> LipSyncKeys.PROGRESS_NO_SPEECH;
            case CANCELLED -> LipSyncKeys.PROGRESS_CANCELLED;
            case FAILED -> LipSyncKeys.ERROR_TITLE;
        };

        this.jobStatus.setVisible(true);
        this.jobStatus.text(label);
    }


    @Override
    public void update()
    {
        super.update();

        this.refreshVisemeHighlights();
        this.refreshRigStatus();
        this.refreshLanguageLabel();
        this.refreshJobState();
    }


    @Override
    public void render(UIContext context)
    {
        this.refreshJobState();
        this.refreshLanguageLabel();

        super.render(context);
    }
}
