package mchorse.bbs_mod.vfx.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.vfx.forms.BlendMode;
import mchorse.bbs_mod.vfx.forms.IBlendBone;
import mchorse.bbs_mod.vfx.forms.ISmearBone;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Encapsulates the blend, smear, and motion-lines UI sections attached to {@link mchorse.bbs_mod.ui.utils.pose.UIPoseEditor}.
 */
public class UIPoseVfxControls
{
    private final UIElement owner;
    private final Supplier<Pose> poseSupplier;
    private final Consumer<Consumer<? super PoseTransform>> forEachSelected;

    public final UIElement blendBlock;
    public final UISection smearSection;
    public final UISection linesSection;

    private final UIToggle wholeToggle;
    private final UIButton wholeMode;
    private final UITrackpad wholeFactor;
    private final UIButton blendMode;
    private final UITrackpad blendFactor;

    private final UITrackpad smearX;
    private final UITrackpad smearY;
    private final UITrackpad smearZ;
    private final UITrackpad smearCount;
    private final UITrackpad smearFalloff;
    private final UITrackpad smearDissolve;
    private final UIToggle smearManual;
    private final UIToggle smearArc;
    private final UITrackpad smearTime;
    private final UITrackpad smearStretch;
    private final UITrackpad smearDensity;
    private final UITrackpad smearOpacity;

    private final UIToggle linesAuto;
    private final UIToggle linesManual;
    private final UITrackpad linesCount;
    private final UITrackpad linesWidth;
    private final UITrackpad linesSpread;
    private final UITrackpad linesReach;
    private final UITrackpad linesLength;
    private final UIToggle linesBlunt;
    private final UIToggle linesTexture;

    private final UIElement manualRow;
    private final UIElement manualRow2;
    private final UIElement autoRow1;
    private final UIElement autoRow2;
    private final UIElement commonRow;
    private final UIElement smearBlock;

    private final UIElement linesRow1;
    private final UIElement linesRow2;
    private final UIElement linesAutoRow;
    private final UIElement linesBlock;

    private boolean manualOpen;
    private boolean autoOpen;
    private boolean linesAutoOpen;
    private boolean linesManualOpen;


    public UIPoseVfxControls(UIElement owner, Supplier<Pose> poseSupplier, Consumer<Consumer<? super PoseTransform>> forEachSelected)
    {
        this.owner = owner;
        this.poseSupplier = poseSupplier;
        this.forEachSelected = forEachSelected;

        this.wholeToggle = new UIToggle(IKey.constant("Blend whole model"), (b) ->
        {
            IBlendBone w = this.whole();

            if (w != null)
            {
                if (b.getValue())
                {
                    if (w.vfxBlendMode() == BlendMode.NORMAL.ordinal())
                    {
                        w.vfxSetBlendMode(BlendMode.ADD.ordinal());
                    }
                }
                else
                {
                    w.vfxSetBlendMode(BlendMode.NORMAL.ordinal());
                }

                this.syncWhole();
            }
        });
        this.wholeToggle.tooltip(IKey.constant("Enable blend mode compositing on the entire model"));

        this.wholeMode = new UIButton(IKey.constant("Blend mode"), (b) -> this.openWholePicker());
        this.wholeMode.tooltip(IKey.constant("Select blend mode for the whole model (Add, Multiply, Screen, etc.)"));
        this.wholeFactor = new UITrackpad((v) ->
        {
            IBlendBone w = this.whole();

            if (w != null)
            {
                w.vfxSetBlendFactor(v.floatValue());
            }
        });
        this.wholeFactor.limit(0, 1).values(0.05F);
        this.wholeFactor.tooltip(IKey.constant("Whole-model blend strength"));

        this.blendMode = new UIButton(IKey.constant("Blend mode"), (b) -> this.openBonePicker());
        this.blendMode.tooltip(IKey.constant("Select blend mode for the selected bone"));
        this.blendFactor = new UITrackpad((v) -> this.forEachSelected.accept((s) -> s.vfxSetBlendFactor(v.floatValue())));
        this.blendFactor.limit(0, 1).values(0.05F);
        this.blendFactor.tooltip(IKey.constant("Blend strength"));

        this.blendBlock = UI.column(
            VfxUI.section(IKey.constant("Whole model"), this.wholeToggle, this.wholeMode, this.wholeFactor),
            VfxUI.section(IKey.constant("Bone blend"), this.blendMode, this.blendFactor));

        this.smearX = new UITrackpad((v) -> this.applyAxis(0, v.floatValue())).values(0.05F);
        this.smearX.tooltip(IKey.constant("Manual smear trail offset along X axis"));
        this.smearY = new UITrackpad((v) -> this.applyAxis(1, v.floatValue())).values(0.05F);
        this.smearY.tooltip(IKey.constant("Manual smear trail offset along Y axis"));
        this.smearZ = new UITrackpad((v) -> this.applyAxis(2, v.floatValue())).values(0.05F);
        this.smearZ.tooltip(IKey.constant("Manual smear trail offset along Z axis"));

        this.smearCount = new UITrackpad((v) -> this.forEachSelected.accept((s) -> s.vfxSetSmearCount(v.floatValue())));
        this.smearCount.limit(0F, 32F).increment(1).tooltip(IKey.constant("Smear copies (0 = default 4)"));
        this.smearFalloff = new UITrackpad((v) -> this.forEachSelected.accept((s) -> s.vfxSetSmearFalloff(v.floatValue())));
        this.smearFalloff.limit(0F, 1F).values(0.01F).tooltip(IKey.constant("Fade toward the tail"));
        this.smearDissolve = new UITrackpad((v) -> this.forEachSelected.accept((s) -> s.vfxSetSmearDissolve(v.floatValue())));
        this.smearDissolve.limit(0F, 1F).values(0.01F).tooltip(IKey.constant("Dissolve: noise holes eat trailing copies"));

        this.smearManual = new UIToggle(IKey.constant("Manual"), (b) -> this.selectSmearMode(false, b.getValue()));
        this.smearArc = new UIToggle(IKey.constant("Auto"), (b) -> this.selectSmearMode(true, b.getValue()));
        this.smearTime = new UITrackpad((v) -> this.forEachSelected.accept((s) -> s.vfxSetSmearTime(v.floatValue())));
        this.smearTime.limit(0F, 40F).values(0.5F).tooltip(IKey.constant("Arc trail length in ticks"));
        this.smearStretch = new UITrackpad((v) -> this.forEachSelected.accept((s) -> s.vfxSetSmearStretch(v.floatValue())));
        this.smearStretch.limit(0F, 4F).values(0.05F).tooltip(IKey.constant("Copy stretch along bone length"));
        this.smearDensity = new UITrackpad((v) -> this.forEachSelected.accept((s) -> s.vfxSetSmearDensity(v.floatValue())));
        this.smearDensity.limit(0F, 48F).increment(1).tooltip(IKey.constant("Overlap density (0 = default 16)"));
        this.smearOpacity = new UITrackpad((v) -> this.forEachSelected.accept((s) -> s.vfxSetSmearOpacity(v.floatValue())));
        this.smearOpacity.limit(0F, 1F).values(0.01F).tooltip(IKey.constant("Opacity of overlap copies"));

        this.manualRow = UI.row(this.smearX, this.smearY, this.smearZ);
        this.manualRow2 = UI.row(this.smearCount, this.smearFalloff);
        this.autoRow1 = UI.row(this.smearTime, this.smearStretch);
        this.autoRow2 = UI.row(this.smearDensity, this.smearOpacity);
        this.commonRow = UI.row(this.smearDissolve);

        this.smearBlock = UI.column();
        this.rebuildSmear();
        this.smearSection = VfxUI.section(IKey.constant("Smear"), this.smearBlock);

        this.linesAuto = new UIToggle(IKey.constant("Auto"), (b) -> this.selectLinesMode(true, b.getValue()));
        this.linesManual = new UIToggle(IKey.constant("Manual"), (b) -> this.selectLinesMode(false, b.getValue()));
        this.linesCount = new UITrackpad((v) -> this.forEachSelected.accept((s) -> s.vfxSetSmearLinesCount(v.floatValue())));
        this.linesCount.limit(0F, 64F).increment(1).tooltip(IKey.constant("Lines count"));
        this.linesWidth = new UITrackpad((v) -> this.forEachSelected.accept((s) -> s.vfxSetSmearLinesWidth(v.floatValue())));
        this.linesWidth.limit(0F, Float.POSITIVE_INFINITY).values(0.001F).tooltip(IKey.constant("Lines thickness"));
        this.linesSpread = new UITrackpad((v) -> this.forEachSelected.accept((s) -> s.vfxSetSmearLinesSpread(v.floatValue())));
        this.linesSpread.limit(0F, Float.POSITIVE_INFINITY).values(0.01F).tooltip(IKey.constant("Volume radius / fan spread"));
        this.linesLength = new UITrackpad((v) -> this.forEachSelected.accept((s) -> s.vfxSetSmearLinesOffset(s.vfxSmearLinesOffsetX(), v.floatValue(), s.vfxSmearLinesOffsetZ())));
        this.linesLength.limit(0F, Float.POSITIVE_INFINITY).values(0.05F).tooltip(IKey.constant("Length multiplier"));
        this.linesReach = new UITrackpad((v) -> this.forEachSelected.accept((s) -> s.vfxSetSmearLinesOffset(v.floatValue(), s.vfxSmearLinesOffsetY(), s.vfxSmearLinesOffsetZ())));
        this.linesReach.limit(0F, Float.POSITIVE_INFINITY).values(0.02F).tooltip(IKey.constant("Reach along limb"));
        this.linesBlunt = new UIToggle(IKey.constant("Blunt ends"), (b) -> this.forEachSelected.accept((s) -> s.vfxSetSmearLinesOffset(s.vfxSmearLinesOffsetX(), s.vfxSmearLinesOffsetY(), b.getValue() ? 1F : 0F)));
        this.linesTexture = new UIToggle(IKey.constant("Texture color"), (b) -> this.forEachSelected.accept((s) -> s.vfxSetSmearLinesTexture(b.getValue() ? 1F : 0F)));

        this.linesRow1 = UI.row(this.linesCount, this.linesWidth, this.linesSpread);
        this.linesRow2 = UI.row(this.linesLength, this.linesTexture);
        this.linesAutoRow = UI.row(this.linesReach, this.linesBlunt);

        this.linesBlock = UI.column();
        this.rebuildLines();
        this.linesSection = VfxUI.section(IKey.constant("Motion lines"), this.linesBlock);
    }


    public void syncWhole()
    {
        Pose pose = this.poseSupplier.get();
        PoseTransform wp = pose == null ? null : pose.transforms.get(IBlendBone.WHOLE_BONE);
        int wm = wp != null ? wp.vfxBlendMode() : 0;

        this.wholeToggle.setValue(wm != BlendMode.NORMAL.ordinal());
        this.wholeMode.label = IKey.constant(BlendMode.byIndex(wm).display);
        this.wholeFactor.setValue(wp != null ? wp.vfxBlendFactor() : 1F);
    }


    public void sync(List<String> bones)
    {
        this.syncWhole();
        Pose pose = this.poseSupplier.get();

        if (bones == null || bones.isEmpty() || pose == null)
        {
            this.blendMode.label = IKey.constant(BlendMode.NORMAL.display);
            this.blendFactor.setValue(1F);
            this.resetSmearAndLines();

            return;
        }

        PoseTransform pt = pose.getOrCreate(bones.get(0));

        this.blendMode.label = IKey.constant(BlendMode.byIndex(pt.vfxBlendMode()).display);
        this.blendFactor.setValue(pt.vfxBlendFactor());
        this.syncSmearAndLines(pt);
    }


    private void resetSmearAndLines()
    {
        this.smearX.setValue(0F);
        this.smearY.setValue(0F);
        this.smearZ.setValue(0F);
        this.smearCount.setValue(0F);
        this.smearFalloff.setValue(0F);
        this.smearDissolve.setValue(0F);
        this.smearTime.setValue(0F);
        this.smearStretch.setValue(0F);
        this.smearDensity.setValue(0F);
        this.smearOpacity.setValue(0F);
        this.linesCount.setValue(0F);
        this.linesWidth.setValue(0F);
        this.linesSpread.setValue(0F);
        this.linesReach.setValue(0F);
        this.linesLength.setValue(0F);
        this.linesBlunt.setValue(false);
        this.linesTexture.setValue(false);
        this.manualOpen = false;
        this.autoOpen = false;
        this.smearManual.setValue(false);
        this.smearArc.setValue(false);
        this.rebuildSmear();
        this.linesAutoOpen = false;
        this.linesManualOpen = false;
        this.linesAuto.setValue(false);
        this.linesManual.setValue(false);
        this.rebuildLines();
    }


    private void syncSmearAndLines(ISmearBone s)
    {
        this.smearX.setValue(s.vfxSmearX());
        this.smearY.setValue(s.vfxSmearY());
        this.smearZ.setValue(s.vfxSmearZ());
        this.smearCount.setValue(s.vfxSmearCount());
        this.smearFalloff.setValue(s.vfxSmearFalloff());
        this.smearDissolve.setValue(s.vfxSmearDissolve());
        this.smearTime.setValue(s.vfxSmearTime());
        this.smearStretch.setValue(s.vfxSmearStretch());
        this.smearDensity.setValue(s.vfxSmearDensity());
        this.smearOpacity.setValue(s.vfxSmearOpacity());
        this.linesCount.setValue(s.vfxSmearLinesCount());
        this.linesWidth.setValue(s.vfxSmearLinesWidth());
        this.linesSpread.setValue(s.vfxSmearLinesSpread());
        this.linesReach.setValue(s.vfxSmearLinesOffsetX());
        this.linesLength.setValue(s.vfxSmearLinesOffsetY());
        this.linesBlunt.setValue(s.vfxSmearLinesOffsetZ() > 0F);
        this.linesTexture.setValue(s.vfxSmearLinesTexture() > 0F);

        this.autoOpen = s.vfxSmearArc() > 0F;
        this.manualOpen = !this.autoOpen && s.vfxSmearManual() > 0F;
        this.smearManual.setValue(this.manualOpen);
        this.smearArc.setValue(this.autoOpen);
        this.rebuildSmear();

        this.linesAutoOpen = Math.abs(s.vfxSmearLines() - 1F) < 0.5F;
        this.linesManualOpen = s.vfxSmearLines() >= 1.5F;
        this.linesAuto.setValue(this.linesAutoOpen);
        this.linesManual.setValue(this.linesManualOpen);
        this.rebuildLines();
    }


    private IBlendBone whole()
    {
        Pose pose = this.poseSupplier.get();

        return pose == null ? null : pose.getOrCreate(IBlendBone.WHOLE_BONE);
    }


    private void openWholePicker()
    {
        UIListOverlayPanel overlay = new UIListOverlayPanel(IKey.constant("Blend mode"), (value) ->
        {
            int index = BlendMode.DISPLAY_NAMES.indexOf(value);
            IBlendBone w = this.whole();

            if (index >= 0 && w != null)
            {
                w.vfxSetBlendMode(index);
                this.syncWhole();
            }
        });

        overlay.addValues(BlendMode.DISPLAY_NAMES);
        UIOverlay.addOverlay(this.owner.getContext(), overlay);
    }


    private void openBonePicker()
    {
        UIListOverlayPanel overlay = new UIListOverlayPanel(IKey.constant("Blend mode"), (value) ->
        {
            int index = BlendMode.DISPLAY_NAMES.indexOf(value);

            if (index >= 0)
            {
                this.forEachSelected.accept((s) -> s.vfxSetBlendMode(index));
                this.blendMode.label = IKey.constant(value);
            }
        });

        overlay.addValues(BlendMode.DISPLAY_NAMES);
        UIOverlay.addOverlay(this.owner.getContext(), overlay);
    }


    private void selectSmearMode(boolean auto, boolean on)
    {
        if (auto)
        {
            this.autoOpen = on;

            if (on)
            {
                this.manualOpen = false;
            }

            this.forEachSelected.accept((s) ->
            {
                s.vfxSetSmearArc(on ? 1F : 0F);

                if (on)
                {
                    s.vfxSetSmearManual(0F);
                }
            });
        }
        else
        {
            this.manualOpen = on;

            if (on)
            {
                this.autoOpen = false;
            }

            this.forEachSelected.accept((s) ->
            {
                s.vfxSetSmearManual(on ? 1F : 0F);

                if (on)
                {
                    s.vfxSetSmearArc(0F);
                }
            });
        }

        this.smearManual.setValue(this.manualOpen);
        this.smearArc.setValue(this.autoOpen);
        this.rebuildSmear();
        this.reflowFrom(this.smearBlock);
    }


    private void selectLinesMode(boolean auto, boolean on)
    {
        if (auto)
        {
            this.linesAutoOpen = on;

            if (on)
            {
                this.linesManualOpen = false;
            }
        }
        else
        {
            this.linesManualOpen = on;

            if (on)
            {
                this.linesAutoOpen = false;
            }
        }

        float mode = this.linesAutoOpen ? 1F : (this.linesManualOpen ? 2F : 0F);

        this.forEachSelected.accept((s) -> s.vfxSetSmearLines(mode));
        this.linesAuto.setValue(this.linesAutoOpen);
        this.linesManual.setValue(this.linesManualOpen);
        this.rebuildLines();
        this.reflowFrom(this.linesBlock);
    }


    private void rebuildSmear()
    {
        this.smearBlock.removeAll();
        this.smearBlock.add(this.smearManual.marginTop(6));

        if (this.manualOpen)
        {
            this.smearBlock.add(this.manualRow, this.manualRow2);
        }

        this.smearBlock.add(this.smearArc);

        if (this.autoOpen)
        {
            this.smearBlock.add(this.autoRow1, this.autoRow2);
        }

        this.smearBlock.add(this.commonRow);
    }


    private void rebuildLines()
    {
        this.linesBlock.removeAll();
        this.linesBlock.add(this.linesAuto.marginTop(6));
        this.linesBlock.add(this.linesManual);

        if (this.linesAutoOpen || this.linesManualOpen)
        {
            this.linesBlock.add(this.linesRow1, this.linesRow2);

            if (this.linesAutoOpen)
            {
                this.linesBlock.add(this.linesAutoRow);
            }
        }
    }


    private void applyAxis(int axis, float value)
    {
        this.forEachSelected.accept((s) ->
        {
            float x = axis == 0 ? value : s.vfxSmearX();
            float y = axis == 1 ? value : s.vfxSmearY();
            float z = axis == 2 ? value : s.vfxSmearZ();

            s.vfxSetSmear(x, y, z);
        });
    }


    private void reflowFrom(UIElement start)
    {
        UIElement root = start;

        while (root.getParent() != null)
        {
            root = root.getParent();
        }

        root.resize();
    }
}
