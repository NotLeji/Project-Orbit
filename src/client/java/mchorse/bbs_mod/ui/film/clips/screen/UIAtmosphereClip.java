package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.AtmosphereClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.modules.UIPointModule;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Editor panel for {@link AtmosphereClip}.
 */
public class UIAtmosphereClip extends UIKeyframedScreenClip<AtmosphereClip>
{
    public UITrackpad rain;
    public UITrackpad dust;
    public UITrackpad lightLeak;
    public UIPointModule lightLeakCenter;
    public UITrackpad heatStrength;
    public UITrackpad heatSpeed;
    public UITrackpad heatScale;


    public UIAtmosphereClip(AtmosphereClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected KeyframeChannel<?>[] getKeyframeChannels()
    {
        return this.clip.channels;
    }


    @Override
    protected String getKeyframeUndoId()
    {
        return "atmosphere_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.rain = this.trackpad(this.clip.rain).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.rain.tooltip(IKey.raw("Refractive raindrops and condensation on the lens"));

        this.dust = this.trackpad(this.clip.dust).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.dust.tooltip(IKey.raw("Projector dust specks and hairs"));

        this.lightLeak = this.trackpad(this.clip.lightLeak).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.lightLeak.tooltip(IKey.raw("Cinematic warm and cool light leak flare"));

        this.lightLeakCenter = this.bind(
            new UIPointModule(this.editor, IKey.raw("Light Leak Center")).only2d().contextMenu(),
            () -> this.lightLeakCenter.fill(this.clip.lightLeakCenter)
        );
        this.lightLeakCenter.x.values(0.01D, 0.001D, 0.05D);
        this.lightLeakCenter.y.values(0.01D, 0.001D, 0.05D);

        this.heatStrength = this.trackpad(this.clip.heatStrength).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.heatStrength.tooltip(IKey.raw("Heat haze refraction distortion strength"));

        this.heatSpeed = this.trackpad(this.clip.heatSpeed).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.heatSpeed.tooltip(IKey.raw("Heat haze wave animation speed"));

        this.heatScale = this.trackpad(this.clip.heatScale).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.heatScale.tooltip(IKey.raw("Heat haze wave frequency scale"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.raw("Weather"),
            UI.labelRow(IKey.raw("Rain"), this.rain),
            UI.labelRow(IKey.raw("Dust"), this.dust)
        ));
        this.panels.add(this.section(
            IKey.raw("Light Leak"),
            UI.labelRow(IKey.raw("Intensity"), this.lightLeak)
        ));
        this.panels.add(this.lightLeakCenter);
        this.panels.add(this.section(
            IKey.raw("Heat Haze"),
            UI.labelRow(IKey.raw("Strength"), this.heatStrength),
            UI.labelRow(IKey.raw("Speed"), this.heatSpeed),
            UI.labelRow(IKey.raw("Scale"), this.heatScale)
        ));
        this.panels.add(this.section(IKey.raw("Keyframe Tracks"), this.edit).tooltip(
            IKey.raw("Animate rain, dust, light leak, and heat haze parameters")
        ));
    }
}
