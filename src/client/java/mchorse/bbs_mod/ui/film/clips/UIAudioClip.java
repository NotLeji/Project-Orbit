package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.audio.SoundBuffer;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.importers.Importers;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UISliderTrackpad;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UISoundOverlayPanel;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIFileDialogs;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.clips.Clip;

import java.io.File;
import java.util.List;

public class UIAudioClip <T extends AudioClip> extends UIClip<T>
{
    public UIButton pickAudio;
    public UIButton relink;
    public UIIcon openFolder;
    public UIIcon extendDuration;
    public UITrackpad offset;
    public UISliderTrackpad volume;
    public UIToggle reverse;
    public UIButton speechToText;

    public UIAudioClip(T clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.pickAudio = new UIButton(UIKeys.CAMERA_PANELS_AUDIO_PICK_AUDIO, (b) ->
        {
            UISoundOverlayPanel panel = new UISoundOverlayPanel((l) ->
            {
                this.clip.audio.set(l);

                Project project = this.editor.getFilm();

                if (project != null)
                {
                    project.addMediaLink(l);
                }
            }, this.getContext());

            panel.setProject(this.editor.getFilm());
            UIOverlay.addOverlay(this.getContext(), panel.set(this.clip.audio.get()));
        });

        this.relink = new UIButton(IKey.constant("Relink"), (b) -> this.promptRelink());
        this.relink.tooltip(IKey.constant("Locate missing external media file and relink matching clips in the same folder"));

        this.openFolder = new UIIcon(Icons.FOLDER, (b) ->
        {
            Link link = this.clip.audio.get();
            File file = BBSMod.getAudioFolder();

            if (link != null)
            {
                File audioFile = BBSMod.getProvider().getFile(link);

                if (audioFile != null && audioFile.exists())
                {
                    file = audioFile.getParentFile();
                }
            }

            UIUtils.openFolder(file);
        });

        this.extendDuration = new UIIcon(Icons.RIGHTLOAD, (b) -> this.extendToMediaDuration());
        this.extendDuration.tooltip(UIKeys.CAMERA_PANELS_AUDIO_EXTEND_DURATION);

        this.offset = this.trackpad(this.clip.offset);
        this.offset.integer();

        this.volume = this.bind(new UISliderTrackpad((v) -> this.clip.volume.set(v.floatValue())), () -> this.volume.setValue(this.clip.volume.get()));
        this.volume.limit(this.clip.volume).values(0.05F, 0.01F, 0.2F).increment(0.1F).tooltip(UIKeys.CAMERA_PANELS_AUDIO_VOLUME);

        this.reverse = this.toggle(UIKeys.CAMERA_PANELS_AUDIO_REVERSE, this.clip.reverse);
        this.reverse.tooltip(UIKeys.CAMERA_PANELS_AUDIO_REVERSE_TOOLTIP);

        this.speechToText = new UIButton(UIKeys.CAMERA_PANELS_SUBTITLE_STT_BUTTON, (b) ->
        {
            UIProjectPanel panel = this.getParent(UIProjectPanel.class);

            if (panel != null && this.getContext() != null)
            {
                UIOverlay.addOverlay(this.getContext(), new UISpeechToSubtitleOverlayPanel(panel, this.clip, null), 260, 260);
            }
        });
    }

    /** Stretch the clip to the end of its media, counted from the offset it starts playing at. */
    private void extendToMediaDuration()
    {
        Link link = this.clip.audio.get();
        double duration = link == null ? 0D : this.getMediaDuration(link);

        if (duration > 0D)
        {
            this.clip.duration.set((int) ((duration * 20) - this.clip.offset.get()));
            this.fillData();
        }
    }

    /** How long the picked media runs, in seconds — zero when it isn't there or isn't loaded yet. */
    protected double getMediaDuration(Link link)
    {
        SoundBuffer buffer = BBSModClient.getSounds().get(link, true);

        return buffer == null ? 0D : buffer.getDuration();
    }

    protected IKey getMediaTitle()
    {
        return UIKeys.C_CLIP.get("bbs:audio");
    }

    /**
     * Open a file dialog to relink this clip's missing external media file and also relink any
     * other missing audio/video clips in the same film whose filename exists in the chosen folder.
     */
    private void promptRelink()
    {
        Link current = this.clip.audio.get();
        File startFile = current == null ? BBSMod.getAudioFolder() : BBSMod.getProvider().getFile(current);

        if (startFile != null && !startFile.exists())
        {
            startFile = startFile.getParentFile();
        }

        UIFileDialogs.pickFiles(
            IKey.constant("Relink Media"),
            startFile,
            this.getRelinkFilterPatterns(),
            this.getRelinkFilterDescription(),
            (files) -> this.applyRelink(files)
        );
    }

    private void applyRelink(List<File> files)
    {
        if (files == null || files.isEmpty())
        {
            return;
        }

        File picked = files.get(0);
        Link newLink = Link.file(picked);

        if (newLink == null)
        {
            return;
        }

        this.clip.audio.set(newLink);

        Project film = this.editor.getFilm();

        if (film != null)
        {
            film.addMediaLink(newLink);
        }

        File folder = picked.getParentFile();

        if (folder != null && folder.isDirectory() && film != null)
        {
            for (Clip sibling : film.camera.get())
            {
                if (sibling == this.clip || !(sibling instanceof AudioClip audioClip))
                {
                    continue;
                }

                Link siblingLink = audioClip.audio.get();

                if (siblingLink == null || BBSMod.getProvider().hasAsset(siblingLink))
                {
                    continue;
                }

                String fileName = StringUtils.fileName(siblingLink.path);
                File match = new File(folder, fileName);

                if (!fileName.isEmpty() && match.isFile())
                {
                    Link matchedLink = Link.file(match);

                    audioClip.audio.set(matchedLink);
                    film.addMediaLink(matchedLink);
                }
            }
        }

        this.fillData();
    }

    protected String[] getRelinkFilterPatterns()
    {
        return Importers.AUDIO_FILTER_PATTERNS;
    }

    protected IKey getRelinkFilterDescription()
    {
        return UIKeys.OVERLAYS_SOUNDS_IMPORT_FILTER;
    }

    private void updateRelinkVisibility()
    {
        if (this.relink == null)
        {
            return;
        }

        Link link = this.clip.audio.get();
        boolean missing = link != null && !BBSMod.getProvider().hasAsset(link);

        this.relink.setVisible(missing);
    }

    protected UIElement createMediaPickerRow()
    {
        return UI.row(this.pickAudio, this.relink, this.extendDuration, this.openFolder);
    }

    @Override
    public void fillData()
    {
        super.fillData();

        this.updateRelinkVisibility();
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(this.getMediaTitle(),
            this.createMediaPickerRow(),
            UI.labelRow(UIKeys.CAMERA_PANELS_AUDIO_OFFSET, this.offset).marginTop(UIConstants.SECTION_GAP),
            UI.labelRow(UIKeys.CAMERA_PANELS_AUDIO_VOLUME, this.volume),
            this.reverse,
            this.speechToText
        ));
    }
}