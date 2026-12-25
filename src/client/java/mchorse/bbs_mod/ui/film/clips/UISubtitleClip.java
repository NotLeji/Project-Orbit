package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.camera.clips.misc.SubtitleEffectMath;
import mchorse.bbs_mod.camera.clips.misc.SubtitleMotionType;
import mchorse.bbs_mod.camera.clips.misc.SubtitleStyleType;
import mchorse.bbs_mod.camera.clips.misc.SubtitleTrackMode;
import mchorse.bbs_mod.camera.clips.misc.SubtitleTransitionType;
import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.fonts.FontManager;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.lipsync.ui.AudioClipPicker;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.clips.modules.UIPointModule;
import mchorse.bbs_mod.ui.film.clips.widgets.UIPlacement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIChoiceButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIAnchorKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIFontOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.io.File;
import java.util.Arrays;

public class UISubtitleClip extends UIClip<SubtitleClip>
{
    public UIPlacement placement;
    public UIColor color;
    public UIToggle textShadow;
    public UIColor background;
    public UITrackpad backgroundOffset;
    public UITrackpad shadow;
    public UIToggle shadowOpaque;
    public UIPropTransform transform;
    public UIButton pickFont;
    public UIIcon openFontFolder;
    public UITrackpad fontSize;
    public UITrackpad lineHeight;
    public UITrackpad maxWidth;
    public UIButton pickImage;
    public UIToggle imageRight;
    public UITrackpad imageScale;

    /* Transitions */
    public UIChoiceButton<SubtitleTransitionType> transitionIn;
    public UIChoiceButton<SubtitleTransitionType> transitionOut;
    public UITrackpad transitionInDuration;
    public UITrackpad transitionOutDuration;
    public UITrackpad transitionDistance;

    /* Continuous motion */
    public UIChoiceButton<SubtitleMotionType> motionType;
    public UITrackpad motionAmplitude;
    public UITrackpad motionSpeed;
    public UITrackpad motionFrequency;

    /* Text styles & blur */
    public UIChoiceButton<SubtitleStyleType> styleType;
    public UITrackpad styleIntensity;
    public UITrackpad styleSpeed;
    public UIColor styleColor;
    public UITrackpad blurAmount;

    /* Text behind object */
    public UIToggle behindObject;
    public UITrackpad behindDepth;
    public UIToggle behindUseTrackDepth;
    public UITrackpad behindDepthBias;
    public UITrackpad behindSoftness;

    /* Motion tracking */
    public UIToggle trackEnabled;
    public UIChoiceButton<SubtitleTrackMode> trackMode;
    public UIButton trackTarget;
    public UIButton trackGroup;
    public UIPointModule trackOffset;
    public UIToggle trackScaleByDistance;
    public UITrackpad trackReferenceDistance;
    public UIButton speechToText;


    public UISubtitleClip(SubtitleClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.placement = this.placement(this.clip.placement, new Placement(SubtitleClip.DEFAULT_SCALE));

        this.color = this.color(this.clip.color).withAlpha();
        this.textShadow = this.toggle(UIKeys.CAMERA_PANELS_SUBTITLE_TEXT_SHADOW, this.clip.textShadow);

        this.background = this.color(this.clip.background).withAlpha();
        this.backgroundOffset = this.trackpad(this.clip.backgroundOffset);
        this.shadow = this.trackpad(this.clip.shadow).limit(0);
        this.shadowOpaque = this.toggle(UIKeys.CAMERA_PANELS_SUBTITLE_OPAQUE, this.clip.shadowOpaque);

        this.transform = this.transform(this.clip.transform);

        this.pickFont = new UIButton(UIKeys.CAMERA_PANELS_SUBTITLE_FONT_PICK, (b) ->
        {
            UIFontOverlayPanel panel = new UIFontOverlayPanel(UIKeys.CAMERA_PANELS_SUBTITLE_FONT_PICK, FontManager.getFontLinks(), (l) ->
            {
                this.editor.editMultiple(this.clip.font, (value) -> value.set(l));
            });

            UIOverlay.addOverlay(this.getContext(), panel.set(this.clip.font.get()));
        });
        this.openFontFolder = new UIIcon(Icons.FOLDER, (b) ->
        {
            File folder = FontManager.getFolder();

            folder.mkdirs();
            UIUtils.openFolder(folder);
        });
        this.fontSize = this.trackpad(this.clip.fontSize);
        this.fontSize.limit(FontManager.MIN_SIZE, FontManager.MAX_SIZE, true).tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_FONT_SIZE, Direction.BOTTOM);
        this.lineHeight = this.trackpad(this.clip.lineHeight);
        this.lineHeight.limit(0).tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_LINE_HEIGHT, Direction.BOTTOM);
        this.maxWidth = this.trackpad(this.clip.maxWidth);
        this.maxWidth.limit(0).tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_MAX_WIDTH, Direction.BOTTOM);
        this.pickImage = new UIButton(UIKeys.CAMERA_PANELS_SUBTITLE_IMAGE_PICK, (b) ->
        {
            UITexturePicker.open(this.getContext(), this.clip.image.get(), (l) -> this.editor.editMultiple(this.clip.image, (value) -> value.set(l)));
        });
        this.imageRight = this.toggle(UIKeys.CAMERA_PANELS_SUBTITLE_IMAGE_RIGHT, this.clip.imageRight);
        this.imageScale = this.trackpad(this.clip.imageScale).limit(0);
        this.imageScale.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_IMAGE_SIZE, Direction.BOTTOM);

        this.registerTransitionUI();
        this.registerStyleUI();
        this.registerAdvancedUI();
    }


    private void registerTransitionUI()
    {
        this.transitionIn = this.bind(new UIChoiceButton<>(
            Arrays.asList(SubtitleTransitionType.values()),
            (t) -> Icons.EXCHANGE,
            (t) -> IKey.raw(t.getLabel())
        ).callback((t) -> this.editor.editMultiple(this.clip.transitionIn, (v) -> v.set(t.ordinal()))), () ->
        {
            this.transitionIn.setValue(SubtitleTransitionType.fromOrdinal(this.clip.transitionIn.get()));
        });
        this.transitionIn.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_TRANSITION_IN, Direction.BOTTOM);

        this.transitionOut = this.bind(new UIChoiceButton<>(
            Arrays.asList(SubtitleTransitionType.values()),
            (t) -> Icons.EXCHANGE,
            (t) -> IKey.raw(t.getLabel())
        ).callback((t) -> this.editor.editMultiple(this.clip.transitionOut, (v) -> v.set(t.ordinal()))), () ->
        {
            this.transitionOut.setValue(SubtitleTransitionType.fromOrdinal(this.clip.transitionOut.get()));
        });
        this.transitionOut.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_TRANSITION_OUT, Direction.BOTTOM);

        this.transitionInDuration = this.trackpad(this.clip.transitionInDuration).limit(0F, 200F);
        this.transitionInDuration.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_TRANSITION_IN_DURATION, Direction.BOTTOM);

        this.transitionOutDuration = this.trackpad(this.clip.transitionOutDuration).limit(0F, 200F);
        this.transitionOutDuration.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_TRANSITION_OUT_DURATION, Direction.BOTTOM);

        this.transitionDistance = this.trackpad(this.clip.transitionDistance).limit(0F, 1000F);
        this.transitionDistance.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_TRANSITION_DISTANCE, Direction.BOTTOM);

        this.motionType = this.bind(new UIChoiceButton<>(
            Arrays.asList(SubtitleMotionType.values()),
            (m) -> Icons.EXCHANGE,
            (m) -> IKey.raw(m.getLabel())
        ).callback((m) -> this.editor.editMultiple(this.clip.motionType, (v) -> v.set(m.ordinal()))), () ->
        {
            this.motionType.setValue(SubtitleMotionType.fromOrdinal(this.clip.motionType.get()));
        });

        this.motionAmplitude = this.trackpad(this.clip.motionAmplitude).limit(0F, 100F).values(0.25F, 1F, 5F);
        this.motionAmplitude.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_MOTION_AMPLITUDE, Direction.BOTTOM);

        this.motionSpeed = this.trackpad(this.clip.motionSpeed).limit(0F, 20F).values(0.05F, 0.2F, 1F);
        this.motionSpeed.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_MOTION_SPEED, Direction.BOTTOM);

        this.motionFrequency = this.trackpad(this.clip.motionFrequency).limit(0F, 10F).values(0.05F, 0.2F, 1F);
        this.motionFrequency.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_MOTION_FREQUENCY, Direction.BOTTOM);
    }


    private void registerStyleUI()
    {
        this.styleType = this.bind(new UIChoiceButton<>(
            Arrays.asList(SubtitleStyleType.values()),
            (s) -> Icons.EXCHANGE,
            (s) -> IKey.raw(s.getLabel())
        ).callback((s) -> this.editor.editMultiple(this.clip.styleType, (v) -> v.set(s.ordinal()))), () ->
        {
            this.styleType.setValue(SubtitleStyleType.fromOrdinal(this.clip.styleType.get()));
        });

        this.styleIntensity = this.trackpad(this.clip.styleIntensity).limit(0F, 5F).values(0.05F, 0.2F, 1F);
        this.styleIntensity.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_STYLE_INTENSITY, Direction.BOTTOM);

        this.styleSpeed = this.trackpad(this.clip.styleSpeed).limit(0F, 20F).values(0.05F, 0.2F, 1F);
        this.styleSpeed.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_STYLE_SPEED, Direction.BOTTOM);

        this.styleColor = this.color(this.clip.styleColor);
        this.styleColor.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_STYLE_COLOR, Direction.BOTTOM);

        this.blurAmount = this.trackpad(this.clip.blurAmount).limit(0F, SubtitleEffectMath.MAX_BLUR_RADIUS).values(0.1F, 0.5F, 2F);
        this.blurAmount.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_BLUR, Direction.BOTTOM);
    }


    private void registerAdvancedUI()
    {
        this.behindObject = this.toggle(UIKeys.CAMERA_PANELS_SUBTITLE_BEHIND_ENABLED, this.clip.behindObject);
        this.behindDepth = this.trackpad(this.clip.behindDepth).limit(0.05F, 512F).values(0.1F, 0.5F, 2F);
        this.behindDepth.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_BEHIND_DEPTH, Direction.BOTTOM);
        this.behindUseTrackDepth = this.toggle(UIKeys.CAMERA_PANELS_SUBTITLE_BEHIND_USE_TRACK, this.clip.behindUseTrackDepth);
        this.behindDepthBias = this.trackpad(this.clip.behindDepthBias).limit(-64F, 64F).values(0.05F, 0.25F, 1F);
        this.behindDepthBias.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_BEHIND_BIAS, Direction.BOTTOM);
        this.behindSoftness = this.trackpad(this.clip.behindSoftness).limit(0F, 10F).values(0.02F, 0.1F, 0.5F);
        this.behindSoftness.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_BEHIND_SOFTNESS, Direction.BOTTOM);

        this.trackEnabled = this.toggle(UIKeys.CAMERA_PANELS_SUBTITLE_TRACK_ENABLED, this.clip.trackEnabled);
        this.trackMode = this.bind(new UIChoiceButton<>(
            Arrays.asList(SubtitleTrackMode.values()),
            (m) -> Icons.USER,
            (m) -> IKey.raw(m.getLabel())
        ).callback((m) -> this.editor.editMultiple(this.clip.trackMode, (v) -> v.set(m.ordinal()))), () ->
        {
            this.trackMode.setValue(SubtitleTrackMode.fromOrdinal(this.clip.trackMode.get()));
        });
        this.trackTarget = new UIButton(UIKeys.CAMERA_PANELS_TARGET_TITLE, (b) ->
        {
            UIProjectPanel panel = this.getParent(UIProjectPanel.class);

            if (panel != null)
            {
                UIAnchorKeyframeFactory.displayActors(this.getContext(), panel.getController().getEntities(), this.clip.trackTarget.get(), (id) -> this.clip.trackTarget.set(id));
            }
        });
        this.trackGroup = new UIButton(UIKeys.GENERIC_KEYFRAMES_ANCHOR_PICK_ATTACHMENT, (b) ->
        {
            UIAnchorKeyframeFactory.displayAttachments(this.getParent(UIProjectPanel.class), this.clip.trackTarget.get(), this.clip.trackGroup.get(), (attachment) -> this.clip.trackGroup.set(attachment));
        });
        this.trackOffset = this.bind(new UIPointModule(this.editor, UIKeys.CAMERA_PANELS_OFFSET).contextMenu(), () -> this.trackOffset.fill(this.clip.trackOffset));
        this.trackScaleByDistance = this.toggle(UIKeys.CAMERA_PANELS_SUBTITLE_TRACK_SCALE, this.clip.trackScaleByDistance);
        this.trackReferenceDistance = this.trackpad(this.clip.trackReferenceDistance).limit(0.5F, 256F).values(0.25F, 1F, 4F);
        this.trackReferenceDistance.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_TRACK_REF_DIST, Direction.BOTTOM);

        this.speechToText = new UIButton(UIKeys.CAMERA_PANELS_SUBTITLE_STT_BUTTON, (b) ->
        {
            UIProjectPanel panel = this.getParent(UIProjectPanel.class);

            if (panel != null && this.getContext() != null)
            {
                AudioClipPicker.pick(panel.getData(), panel.getCursor(), this.getContext(), (audio) ->
                {
                    UIOverlay.addOverlay(this.getContext(), new UISpeechToSubtitleOverlayPanel(panel, audio, this.clip), 260, 260);
                });
            }
        });
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(UIKeys.CAMERA_PANELS_SUBTITLE_TEXT, this.color, this.textShadow, this.speechToText));
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_SUBTITLE_FONT, UI.row(this.pickFont, this.openFontFolder), this.fontSize));
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_PLACEMENT, this.placement.fields()));
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_SUBTITLE_TRANSITIONS,
            UI.row(this.transitionIn, this.transitionOut),
            UI.row(this.transitionInDuration, this.transitionOutDuration),
            this.transitionDistance
        ));
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_SUBTITLE_MOTION,
            this.motionType,
            UI.row(this.motionAmplitude, this.motionSpeed, this.motionFrequency)
        ));
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_SUBTITLE_STYLE,
            this.styleType,
            UI.row(this.styleIntensity, this.styleSpeed),
            UI.row(this.styleColor, this.blurAmount)
        ));
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_SUBTITLE_BEHIND,
            this.behindObject,
            this.behindDepth,
            this.behindUseTrackDepth,
            UI.row(this.behindDepthBias, this.behindSoftness)
        ));
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_SUBTITLE_TRACKING,
            this.trackEnabled,
            this.trackMode,
            UI.row(this.trackTarget, this.trackGroup),
            this.trackOffset,
            this.trackScaleByDistance,
            this.trackReferenceDistance
        ));
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_SUBTITLE_BACKGROUND, this.background, this.backgroundOffset));
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_SUBTITLE_SHADOW, this.shadow, this.shadowOpaque));
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_SUBTITLE_TRANSFORM, this.transform));
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_SUBTITLE_CONSTRAINT, UI.row(this.lineHeight, this.maxWidth)));
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_SUBTITLE_IMAGE, this.pickImage, this.imageRight, this.imageScale));
    }
}
