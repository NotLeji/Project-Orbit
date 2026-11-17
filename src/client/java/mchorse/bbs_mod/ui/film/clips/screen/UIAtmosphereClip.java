package mchorse.bbs_mod.ui.film.clips.screen;

import mchorse.bbs_mod.camera.clips.screen.AtmosphereClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.modules.UIPointModule;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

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
    protected List<TrackSpec> getTrackSpecs()
    {
        UIKeyframeSheet.Section weather = new UIKeyframeSheet.Section("atmo/weather", IKey.raw("Weather"), Icons.DROP, 0x3399cc);
        UIKeyframeSheet.Section leak = new UIKeyframeSheet.Section("atmo/leak", IKey.raw("Light Leak"), Icons.LIGHT, Colors.YELLOW);
        UIKeyframeSheet.Section heat = new UIKeyframeSheet.Section("atmo/heat", IKey.raw("Heat Haze"), Icons.SUN, Colors.ORANGE);

        return List.of(
            new TrackSpec(weather, "rain", IKey.raw("Rain"), 0x3399cc, Icons.DROP, this.clip.rainChannel, null),
            new TrackSpec(weather, "dust", IKey.raw("Dust"), 0xaaaaaa, Icons.PARTICLE, this.clip.dustChannel, null),
            new TrackSpec(leak, "lightLeak", IKey.raw("Light Leak"), Colors.YELLOW, Icons.LIGHT, this.clip.lightLeakChannel, null),
            new TrackSpec(leak, "light_leak_center_x", IKey.raw("Leak Center X"), Colors.RED, Icons.X, this.clip.lightLeakCenterXChannel, null),
            new TrackSpec(leak, "light_leak_center_y", IKey.raw("Leak Center Y"), Colors.GREEN, Icons.Y, this.clip.lightLeakCenterYChannel, null),
            new TrackSpec(heat, "heat_strength", IKey.raw("Heat Strength"), Colors.ORANGE, Icons.SUN, this.clip.heatStrengthChannel, null),
            new TrackSpec(heat, "heat_speed", IKey.raw("Heat Speed"), Colors.CYAN, Icons.TIME, this.clip.heatSpeedChannel, null),
            new TrackSpec(heat, "heat_scale", IKey.raw("Heat Scale"), Colors.MAGENTA, Icons.SCALE, this.clip.heatScaleChannel, null)
        );
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.rain = this.autoTrackpad(this.clip.rain, 0D, this.clip.rainChannel).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.rain.tooltip(IKey.raw("Refractive raindrops and condensation on the lens"));

        this.dust = this.autoTrackpad(this.clip.dust, 0D, this.clip.dustChannel).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.dust.tooltip(IKey.raw("Projector dust specks and hairs"));

        this.lightLeak = this.autoTrackpad(this.clip.lightLeak, 0D, this.clip.lightLeakChannel).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.lightLeak.tooltip(IKey.raw("Cinematic warm and cool light leak flare"));

        this.lightLeakCenter = this.autoPoint2D(
            IKey.raw("Light Leak Center"),
            this.clip.lightLeakCenter,
            AtmosphereClip.DEFAULT_LIGHT_LEAK_X,
            AtmosphereClip.DEFAULT_LIGHT_LEAK_Y,
            this.clip.lightLeakCenterXChannel,
            this.clip.lightLeakCenterYChannel,
            false
        );
        this.lightLeakCenter.x.values(0.01D, 0.001D, 0.05D);
        this.lightLeakCenter.y.values(0.01D, 0.001D, 0.05D);

        this.heatStrength = this.autoTrackpad(this.clip.heatStrength, 0D, this.clip.heatStrengthChannel).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.heatStrength.tooltip(IKey.raw("Heat haze refraction distortion strength"));

        this.heatSpeed = this.autoTrackpad(this.clip.heatSpeed, AtmosphereClip.DEFAULT_HEAT_SPEED, this.clip.heatSpeedChannel).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.heatSpeed.tooltip(IKey.raw("Heat haze wave animation speed"));

        this.heatScale = this.autoTrackpad(this.clip.heatScale, AtmosphereClip.DEFAULT_HEAT_SCALE, this.clip.heatScaleChannel).limit(0D, 10D).values(0.05D, 0.01D, 0.2D);
        this.heatScale.tooltip(IKey.raw("Heat haze wave frequency scale"));
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        UISection weather = this.section(
            IKey.raw("Weather"),
            UI.labelRow(IKey.raw("Rain"), this.rain),
            UI.labelRow(IKey.raw("Dust"), this.dust)
        );
        this.withResetMenu(weather, "Weather", this::resetWeather);

        UISection leak = this.section(
            IKey.raw("Light Leak"),
            UI.labelRow(IKey.raw("Intensity"), this.lightLeak),
            UI.labelRow(IKey.raw("Center X"), this.lightLeakCenter.x),
            UI.labelRow(IKey.raw("Center Y"), this.lightLeakCenter.y)
        );
        this.withResetMenu(leak, "Light Leak", this::resetLightLeak);

        UISection heat = this.section(
            IKey.raw("Heat Haze"),
            UI.labelRow(IKey.raw("Strength"), this.heatStrength),
            UI.labelRow(IKey.raw("Speed"), this.heatSpeed),
            UI.labelRow(IKey.raw("Scale"), this.heatScale)
        );
        this.withResetMenu(heat, "Heat Haze", this::resetHeatHaze);

        this.panels.add(weather, leak, heat);
        this.panels.add(this.section(IKey.raw("Keyframe Tracks"), this.edit).tooltip(
            IKey.raw("Animate rain, dust, light leak, and heat haze parameters")
        ));
        this.context((menu) ->
        {
            menu.action(Icons.REFRESH, IKey.raw("Reset Weather"), () -> this.runReset(this::resetWeather));
            menu.action(Icons.REFRESH, IKey.raw("Reset Light Leak"), () -> this.runReset(this::resetLightLeak));
            menu.action(Icons.REFRESH, IKey.raw("Reset Heat Haze"), () -> this.runReset(this::resetHeatHaze));
            menu.action(Icons.REFRESH, IKey.raw("Reset All"), this::resetAll);
        });
    }


    @Override
    protected void resetAllValues()
    {
        this.resetWeather();
        this.resetLightLeak();
        this.resetHeatHaze();
    }


    private void resetWeather()
    {
        this.resetDouble(this.clip.rain, 0D, this.clip.rainChannel);
        this.resetDouble(this.clip.dust, 0D, this.clip.dustChannel);
    }


    private void resetLightLeak()
    {
        this.resetDouble(this.clip.lightLeak, 0D, this.clip.lightLeakChannel);
        this.resetPoint2D(
            this.clip.lightLeakCenter,
            AtmosphereClip.DEFAULT_LIGHT_LEAK_X,
            AtmosphereClip.DEFAULT_LIGHT_LEAK_Y,
            this.clip.lightLeakCenterXChannel,
            this.clip.lightLeakCenterYChannel
        );
    }


    private void resetHeatHaze()
    {
        this.resetDouble(this.clip.heatStrength, 0D, this.clip.heatStrengthChannel);
        this.resetDouble(this.clip.heatSpeed, AtmosphereClip.DEFAULT_HEAT_SPEED, this.clip.heatSpeedChannel);
        this.resetDouble(this.clip.heatScale, AtmosphereClip.DEFAULT_HEAT_SCALE, this.clip.heatScaleChannel);
    }
}
