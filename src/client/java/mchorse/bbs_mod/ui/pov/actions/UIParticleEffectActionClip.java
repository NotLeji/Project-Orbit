package mchorse.bbs_mod.ui.pov.actions;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.pov.actions.ParticleEffectPovActionClip;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Panel-first inspector for {@link ParticleEffectPovActionClip} and {@link mchorse.bbs_mod.pov.actions.ViewParticlePovActionClip}.
 */
public class UIParticleEffectActionClip extends UIPovActionClip<ParticleEffectPovActionClip>
{
    public UITextbox particleType;
    public UIButton pickParticle;
    public UIToggle cameraRelative;
    public UIToggle active;
    public UITrackpad count;
    public UITrackpad frequency;
    public UITrackpad offsetX;
    public UITrackpad offsetY;
    public UITrackpad offsetZ;
    public UITrackpad velocityX;
    public UITrackpad velocityY;
    public UITrackpad velocityZ;
    public UITrackpad spread;
    public UIItemStack itemStack;


    public UIParticleEffectActionClip(ParticleEffectPovActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }


    @Override
    protected String getKeyframeUndoId()
    {
        return "pov_particle_effect_keyframes";
    }


    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.registerKeyframeControls();

        this.particleType = this.textbox(256, this.clip.particleType);
        this.pickParticle = new UIButton(IKey.constant("Pick Particle..."), (b) -> this.openParticleMenu());
        this.cameraRelative = this.toggle(IKey.constant("Camera relative"), this.clip.cameraRelative);

        this.active = new UIToggle(IKey.constant("Active"), (b) -> this.writeChannelConstant(this.clip.active, b.getValue()));
        this.bind(this.active, () -> this.active.setValue(this.clip.isActiveAt(this.getActionSampleTick())));

        this.count = new UITrackpad((v) -> this.writeChannelConstant(this.clip.count, v.intValue()));
        this.count.limit(0, 256, true);
        this.bind(this.count, () ->
        {
            if (!this.count.isUserEditing())
            {
                this.count.setValue(this.clip.resolveCount(this.getActionSampleTick()));
            }
        });

        this.frequency = new UITrackpad((v) -> this.writeChannelConstant(this.clip.frequency, v.intValue()));
        this.frequency.limit(1, 1000, true);
        this.bind(this.frequency, () ->
        {
            if (!this.frequency.isUserEditing())
            {
                this.frequency.setValue(this.clip.resolveFrequency(this.getActionSampleTick()));
            }
        });

        this.offsetX = this.floatTrackpad(this.clip.offsetX, 0F);
        this.offsetY = this.floatTrackpad(this.clip.offsetY, 0F);
        this.offsetZ = this.floatTrackpad(this.clip.offsetZ, 0F);
        this.velocityX = this.floatTrackpad(this.clip.velocityX, 0F);
        this.velocityY = this.floatTrackpad(this.clip.velocityY, 0F);
        this.velocityZ = this.floatTrackpad(this.clip.velocityZ, 0F);
        this.spread = this.floatTrackpad(this.clip.spread, 0F);
        this.spread.limit(0F, 16F);

        this.itemStack = new UIItemStack((stack) -> this.writeChannelConstant(this.clip.itemStack, stack == null ? ItemStack.EMPTY : stack.copy()));
        this.bindOnDemand(this.itemStack, () -> this.itemStack.setStack(this.clip.resolveItemStack(this.getActionSampleTick())));
    }


    private UITrackpad floatTrackpad(KeyframeChannel<Float> channel, float fallback)
    {
        UITrackpad trackpad = new UITrackpad((v) -> this.writeChannelLinear(channel, v.floatValue()));

        this.bind(trackpad, () ->
        {
            if (!trackpad.isUserEditing())
            {
                trackpad.setValue(this.clip.resolveFloat(channel, this.getActionSampleTick(), fallback));
            }
        });

        return trackpad;
    }


    private void openParticleMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            for (Identifier id : Registries.PARTICLE_TYPE.getIds())
            {
                menu.action(Icons.PARTICLE, IKey.constant(id.toString()), () ->
                {
                    this.editor.editMultiple(this.clip.particleType, (v) -> v.set(id.toString()));
                });
            }
        });
    }


    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.section(
            IKey.constant("Particle Effect"),
            this.pickParticle,
            this.particleType,
            this.cameraRelative,
            this.active,
            UI.row(this.count, this.frequency),
            UI.label(IKey.constant("Offset (X / Y / Z)")),
            UI.row(this.offsetX, this.offsetY, this.offsetZ),
            UI.label(IKey.constant("Velocity (X / Y / Z)")),
            UI.row(this.velocityX, this.velocityY, this.velocityZ),
            UI.label(IKey.constant("Spread")),
            this.spread,
            UI.label(IKey.constant("Item / Block (for item/block particles)")),
            this.itemStack,
            this.editKeyframes
        ));
    }


    @Override
    protected void collectKeyframeSheets(List<UIKeyframeSheet> sheets)
    {
        this.addSheet(sheets, "Active", Colors.WHITE, Icons.VISIBLE, this.clip.active);
        this.addSheet(sheets, "Count", Colors.YELLOW, Icons.PARTICLE, this.clip.count);
        this.addSheet(sheets, "Frequency", Colors.CYAN, Icons.TIME, this.clip.frequency);
        this.addSheet(sheets, "Offset X", Colors.RED, Icons.X, this.clip.offsetX);
        this.addSheet(sheets, "Offset Y", Colors.GREEN, Icons.Y, this.clip.offsetY);
        this.addSheet(sheets, "Offset Z", Colors.BLUE, Icons.Z, this.clip.offsetZ);
        this.addSheet(sheets, "Velocity X", Colors.RED, Icons.ARROW_RIGHT, this.clip.velocityX);
        this.addSheet(sheets, "Velocity Y", Colors.GREEN, Icons.ARROW_UP, this.clip.velocityY);
        this.addSheet(sheets, "Velocity Z", Colors.BLUE, Icons.FORWARD, this.clip.velocityZ);
        this.addSheet(sheets, "Spread", Colors.ORANGE, Icons.SPHERE, this.clip.spread);
        this.addSheet(sheets, "Item Stack", Colors.LIGHTEST_GRAY, Icons.BLOCK, this.clip.itemStack);
    }
}
