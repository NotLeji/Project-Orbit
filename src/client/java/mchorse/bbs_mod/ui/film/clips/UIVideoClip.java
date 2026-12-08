package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSResources;
import mchorse.bbs_mod.audio.AudioReader;
import mchorse.bbs_mod.camera.clips.misc.SubtitleTrackMode;
import mchorse.bbs_mod.camera.clips.misc.VideoClientClip;
import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.importers.ImporterUtils;
import mchorse.bbs_mod.importers.Importers;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.clips.modules.UIPointModule;
import mchorse.bbs_mod.ui.film.clips.widgets.UIPlacement;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIChoiceButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIAnchorKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIStringOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIFileDialogs;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.video.VideoPlayer;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

public class UIVideoClip extends UIAudioClip<VideoClientClip>
{
    public UIIcon importVideo;
    public UIToggle loop;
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


    public static List<Link> getVideoLinks()
    {
        List<Link> links = new ArrayList<>();

        for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets("video")))
        {
            if (AudioReader.isVideo(link.path.toLowerCase()))
            {
                links.add(link);
            }
        }

        return links;
    }


    /**
     * Open a native file picker to import video files into {@code assets/video}.
     */
    public static void promptImportVideo(UIContext context, Consumer<Link> callback)
    {
        File folder = BBSMod.getAssetsPath("video");

        UIFileDialogs.pickFiles(UIKeys.CAMERA_PANELS_VIDEO_IMPORT, folder, Importers.VIDEO_FILTER_PATTERNS, UIKeys.CAMERA_PANELS_VIDEO_IMPORT_FILTER, (files) ->
        {
            List<File> copied = ImporterUtils.copyFiles(files, folder);

            if (!copied.isEmpty())
            {
                UIBaseMenu menu = context != null ? context.menu : UIScreen.getCurrentMenu();

                BBSResources.markAssetsChanged();

                if (menu != null)
                {
                    menu.context.notifySuccess(UIKeys.IMPORTER_SUCCESS_NOTIFICATION.format(UIKeys.IMPORTER_VIDEO));
                }

                if (callback != null)
                {
                    callback.accept(Link.assets("video/" + copied.get(0).getName()));
                }
            }
        });
    }


    public UIVideoClip(VideoClientClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.pickAudio = new UIButton(UIKeys.CAMERA_PANELS_VIDEO_PICK, (b) ->
        {
            UIStringOverlayPanel panel = UIStringOverlayPanel.links(UIKeys.CAMERA_PANELS_VIDEO_PICK, getVideoLinks(), (l) -> this.clip.audio.set(l));

            UIOverlay.addOverlay(this.getContext(), panel.set(this.clip.audio.get()));
        });

        this.importVideo = new UIIcon(Icons.UPLOAD, (b) -> promptImportVideo(this.getContext(), (l) -> this.clip.audio.set(l)));
        this.importVideo.tooltip(UIKeys.CAMERA_PANELS_VIDEO_IMPORT);

        this.openFolder = new UIIcon(Icons.FOLDER, (b) ->
        {
            File folder = new File(BBSMod.getAssetsFolder(), "video");

            folder.mkdirs();
            UIUtils.openFolder(folder);
        });

        this.loop = this.toggle(UIKeys.CAMERA_PANELS_VIDEO_LOOP, this.clip.loop);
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
    protected double getMediaDuration(Link link)
    {
        VideoPlayer player = BBSModClient.getVideos().get(link);

        if (player != null)
        {
            player.ensureProbed();
        }

        return player != null && player.isValid() ? player.getDuration() : 0D;
    }

    @Override
    protected UIElement createMediaPickerRow()
    {
        return UI.row(this.pickAudio, this.importVideo, this.extendDuration, this.openFolder);
    }


    @Override
    protected IKey getMediaTitle()
    {
        return UIKeys.C_CLIP.get("bbs:video");
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(UIKeys.CAMERA_PANELS_IMAGE_IMAGE, this.loop, this.fullscreen, this.smooth, this.color));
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
