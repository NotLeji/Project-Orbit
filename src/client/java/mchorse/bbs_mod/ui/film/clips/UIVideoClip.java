package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSResources;
import mchorse.bbs_mod.audio.AudioReader;
import mchorse.bbs_mod.camera.clips.misc.VideoClientClip;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.importers.ImporterUtils;
import mchorse.bbs_mod.importers.Importers;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.widgets.UIPlacement;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIStringOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIFileDialogs;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.video.VideoPlayer;

import java.io.File;
import java.util.ArrayList;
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


    public static List<Link> getVideoLinks()
    {
        return getVideoLinks(null);
    }


    public static List<Link> getVideoLinks(Project project)
    {
        List<Link> links = new ArrayList<>();

        for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets("video")))
        {
            if (AudioReader.isVideo(link.path.toLowerCase()))
            {
                links.add(link);
            }
        }

        if (project != null)
        {
            for (Link link : project.getMediaLinks())
            {
                if (AudioReader.isVideo(link.path.toLowerCase()) && !links.contains(link))
                {
                    links.add(link);
                }
            }
        }

        return links;
    }


    /**
     * Open a native file picker to link external video files directly via {@code file:} links.
     */
    public static void promptImportVideo(UIContext context, Consumer<Link> callback)
    {
        File folder = BBSMod.getAssetsPath("video");

        UIFileDialogs.pickFiles(UIKeys.CAMERA_PANELS_VIDEO_IMPORT, folder, Importers.VIDEO_FILTER_PATTERNS, UIKeys.CAMERA_PANELS_VIDEO_IMPORT_FILTER, (files) ->
        {
            if (files != null && !files.isEmpty())
            {
                Link link = Link.file(files.get(0));
                UIBaseMenu menu = context != null ? context.menu : UIScreen.getCurrentMenu();

                if (menu != null)
                {
                    menu.context.notifySuccess(UIKeys.IMPORTER_SUCCESS_NOTIFICATION.format(UIKeys.IMPORTER_VIDEO));
                }

                if (callback != null && link != null)
                {
                    callback.accept(link);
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
            UIStringOverlayPanel panel = UIStringOverlayPanel.links(UIKeys.CAMERA_PANELS_VIDEO_PICK, getVideoLinks(this.editor.getFilm()), (l) -> this.clip.audio.set(l));

            UIOverlay.addOverlay(this.getContext(), panel.set(this.clip.audio.get()));
        });

        this.importVideo = new UIIcon(Icons.UPLOAD, (b) -> promptImportVideo(this.getContext(), (l) ->
        {
            this.clip.audio.set(l);

            Project project = this.editor.getFilm();

            if (project != null)
            {
                project.addMediaLink(l);
            }
        }));
        this.importVideo.tooltip(UIKeys.CAMERA_PANELS_VIDEO_IMPORT);

        this.openFolder = new UIIcon(Icons.FOLDER, (b) ->
        {
            Link link = this.clip.audio.get();
            File folder = new File(BBSMod.getAssetsFolder(), "video");

            if (link != null)
            {
                File videoFile = BBSMod.getProvider().getFile(link);

                if (videoFile != null && videoFile.exists())
                {
                    folder = videoFile.getParentFile();
                }
            }

            if (folder != null)
            {
                folder.mkdirs();
                UIUtils.openFolder(folder);
            }
        });

        this.loop = this.toggle(UIKeys.CAMERA_PANELS_VIDEO_LOOP, this.clip.loop);
        this.fullscreen = this.toggle(UIKeys.CAMERA_PANELS_IMAGE_FULLSCREEN, this.clip.fullscreen);
        this.smooth = this.toggle(UIKeys.CAMERA_PANELS_IMAGE_SMOOTH, this.clip.smooth);
        this.color = this.color(this.clip.color).withAlpha();
        this.placement = this.placement(this.clip.placement, new Placement());
        this.transform = this.transform(this.clip.transform);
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
    protected String[] getRelinkFilterPatterns()
    {
        return Importers.VIDEO_FILTER_PATTERNS;
    }

    @Override
    protected IKey getRelinkFilterDescription()
    {
        return UIKeys.CAMERA_PANELS_VIDEO_IMPORT_FILTER;
    }

    @Override
    protected UIElement createMediaPickerRow()
    {
        return UI.row(this.pickAudio, this.importVideo, this.relink, this.extendDuration, this.openFolder);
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
        this.panels.add(this.section(UIKeys.CAMERA_PANELS_IMAGE_TRANSFORM, this.transform));
    }
}
