package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.camera.clips.misc.ImageClip;
import mchorse.bbs_mod.camera.clips.misc.SubtitleTrackMode;
import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.clips.modules.UIPointModule;
import mchorse.bbs_mod.ui.film.clips.widgets.UIPlacement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIChoiceButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIAnchorKeyframeFactory;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.Arrays;

public class UIImageClip extends UIClip<ImageClip>
{
    public UIButton pickTexture;
    public UIToggle fullscreen;
    public UIToggle smooth;
    public UIColor color;
    public UIPlacement placement;
    public UIPropTransform transform;

    /* Motion tracking */
    public UIToggle trackEnabled;
    public UIChoiceButton<SubtitleTrackMode> trackMode;
    public UIButton trackTarget;
    public UIButton trackGroup;
    public UIPointModule trackOffset;
    public UIToggle trackScaleByDistance;
    public UITrackpad trackReferenceDistance;

    /* Behind object */
    public UIToggle behindObject;
    public UITrackpad behindDepth;
    public UIToggle behindUseTrackDepth;
    public UITrackpad behindDepthBias;
    public UITrackpad behindSoftness;


    public UIImageClip(ImageClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.pickTexture = new UIButton(UIKeys.CAMERA_PANELS_IMAGE_PICK, (b) ->
        {
            UITexturePicker.open(this.getContext(), this.clip.texture.get(), (l) -> this.editor.editMultiple(this.clip.texture, (value) -> value.set(l)));
        });
        this.fullscreen = this.toggle(UIKeys.CAMERA_PANELS_IMAGE_FULLSCREEN, this.clip.fullscreen);
        this.smooth = this.toggle(UIKeys.CAMERA_PANELS_IMAGE_SMOOTH, this.clip.smooth);
        this.color = this.color(this.clip.color).withAlpha();
        this.placement = this.placement(this.clip.placement, new Placement());
        this.transform = this.transform(this.clip.transform);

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
            UIFilmPanel panel = this.getParent(UIFilmPanel.class);

            if (panel != null)
            {
                UIAnchorKeyframeFactory.displayActors(this.getContext(), panel.getController().getEntities(), this.clip.trackTarget.get(), (id) -> this.clip.trackTarget.set(id));
            }
        });
        this.trackGroup = new UIButton(UIKeys.GENERIC_KEYFRAMES_ANCHOR_PICK_ATTACHMENT, (b) ->
        {
            UIAnchorKeyframeFactory.displayAttachments(this.getParent(UIFilmPanel.class), this.clip.trackTarget.get(), this.clip.trackGroup.get(), (attachment) -> this.clip.trackGroup.set(attachment));
        });
        this.trackOffset = this.bind(new UIPointModule(this.editor, UIKeys.CAMERA_PANELS_OFFSET).contextMenu(), () -> this.trackOffset.fill(this.clip.trackOffset));
        this.trackScaleByDistance = this.toggle(UIKeys.CAMERA_PANELS_SUBTITLE_TRACK_SCALE, this.clip.trackScaleByDistance);
        this.trackReferenceDistance = this.trackpad(this.clip.trackReferenceDistance).limit(0.5F, 256F).values(0.25F, 1F, 4F);
        this.trackReferenceDistance.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_TRACK_REF_DIST, Direction.BOTTOM);

        this.behindObject = this.toggle(UIKeys.CAMERA_PANELS_SUBTITLE_BEHIND_ENABLED, this.clip.behindObject);
        this.behindDepth = this.trackpad(this.clip.behindDepth).limit(0.05F, 512F).values(0.1F, 0.5F, 2F);
        this.behindDepth.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_BEHIND_DEPTH, Direction.BOTTOM);
        this.behindUseTrackDepth = this.toggle(UIKeys.CAMERA_PANELS_SUBTITLE_BEHIND_USE_TRACK, this.clip.behindUseTrackDepth);
        this.behindDepthBias = this.trackpad(this.clip.behindDepthBias).limit(-64F, 64F).values(0.05F, 0.25F, 1F);
        this.behindDepthBias.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_BEHIND_BIAS, Direction.BOTTOM);
        this.behindSoftness = this.trackpad(this.clip.behindSoftness).limit(0F, 10F).values(0.02F, 0.1F, 0.5F);
        this.behindSoftness.tooltip(UIKeys.CAMERA_PANELS_SUBTITLE_BEHIND_SOFTNESS, Direction.BOTTOM);
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(UIKeys.CAMERA_PANELS_IMAGE_IMAGE, this.pickTexture, this.fullscreen, this.smooth, this.color));
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_PLACEMENT, this.placement.fields()));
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
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_IMAGE_TRANSFORM, this.transform));
    }
}
