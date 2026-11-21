package mchorse.bbs_mod.pov.overlay;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.pov.actions.StatusEffectEntry;
import mchorse.bbs_mod.pov.actions.StatusEffectsPovActionClip;
import mchorse.bbs_mod.pov.clip.PovClip;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.pov.hud.HotbarLayoutTransform;
import mchorse.bbs_mod.pov.hud.PovHudRenderer;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Renders POV status effects in top-right HUD rows (up to 10 per row, beneficial row 1,
 * harmful row 2, blinking during the final 200 ticks) and exposes {@link #renderInventorySidebar}
 * for open inventory/creative GUI screens.
 */
public class StatusEffectsActionRenderer
{
    public static final int MAX_PER_ROW = 10;
    public static final int BLINK_TICKS = 200;
    public static final int SIDEBAR_LARGE_WIDTH = 120;
    public static final int SIDEBAR_SMALL_WIDTH = 32;
    public static final int SIDEBAR_ROW_HEIGHT = 32;

    private static final Identifier EFFECT_BG = Identifier.ofVanilla("hud/effect_background");
    private static final Identifier EFFECT_BG_AMBIENT = Identifier.ofVanilla("hud/effect_background_ambient");
    private static final Identifier SIDEBAR_LARGE = Identifier.ofVanilla("container/inventory/effect_background_large");
    private static final Identifier SIDEBAR_SMALL = Identifier.ofVanilla("container/inventory/effect_background_small");


    /**
     * Computes vanilla blinking alpha in {@code [0, 1]} for remaining {@code durationTicks}.
     */
    public static float computeIconAlpha(int durationTicks)
    {
        if (durationTicks < 0 || durationTicks > BLINK_TICKS)
        {
            return 1F;
        }

        int k = 10 - durationTicks / 20;
        float base = MathUtils.clamp(durationTicks / 10F / 5F * 0.5F, 0F, 0.5F);
        float pulse = MathHelper.cos(durationTicks * MathUtils.PI / 5F) * MathUtils.clamp(k / 10F * 0.25F, 0F, 0.25F);

        return MathUtils.clamp(base + pulse, 0F, 1F);
    }


    /**
     * Collects visible status effects from active {@link StatusEffectsPovActionClip} tracks.
     */
    public static List<StatusEffectEntry> collectActiveEffects(Replay replay, float exactTick)
    {
        return collectEffects(replay == null ? null : replay.povActions, exactTick, false);
    }


    /**
     * Collects all status effects (ignoring HUD visibility and icon flags) for POV camera/world effects.
     */
    public static List<StatusEffectEntry> collectAllActiveEffects(Replay replay, float exactTick)
    {
        return collectEffects(replay == null ? null : replay.povActions, exactTick, true);
    }


    /**
     * Collects all status effects from {@code actions} (ignoring HUD visibility and icon flags).
     */
    public static List<StatusEffectEntry> collectAllActiveEffects(RecordedPovActions actions, float exactTick)
    {
        return collectEffects(actions, exactTick, true);
    }


    private static List<StatusEffectEntry> collectEffects(RecordedPovActions actions, float exactTick, boolean includeHidden)
    {
        List<StatusEffectEntry> result = new ArrayList<>();

        if (actions == null)
        {
            return result;
        }

        for (Clip clip : actions.getClips((int) Math.floor(exactTick)))
        {
            if (clip.enabled.get() && clip instanceof StatusEffectsPovActionClip statusClip)
            {
                float rel = exactTick - statusClip.tick.get();

                if (includeHidden || statusClip.isEffectsVisible(rel))
                {
                    for (StatusEffectEntry entry : statusClip.getEffectsAt(rel))
                    {
                        if (includeHidden || entry.showIcon)
                        {
                            result.add(entry);
                        }
                    }
                }
            }
        }

        return result;
    }


    /**
     * Renders top-right status effect badges when inventory/creative GUI is NOT open.
     */
    public static void renderHud(DrawContext drawContext, MinecraftClient mc, Replay replay, float exactTick,
        int originX, int originY, int width, boolean hideForInventoryGui)
    {
        renderHud(drawContext, mc, replay, exactTick, originX, originY, width, hideForInventoryGui, true, null, 0F);
    }


    /**
     * Renders top-right status effect badges scaled and visibility-gated with the POV HUD.
     */
    public static void renderHud(DrawContext drawContext, MinecraftClient mc, Replay replay, float exactTick,
        int originX, int originY, int width, boolean hideForInventoryGui, boolean clipHud, PovClip povClip, float clipRelTick)
    {
        if (hideForInventoryGui || !clipHud || drawContext == null || mc == null || replay == null || !PovHudRenderer.resolveHudVisible(replay.keyframes.hud, exactTick))
        {
            return;
        }

        List<StatusEffectEntry> entries = collectActiveEffects(replay, exactTick);

        if (entries.isEmpty())
        {
            return;
        }

        Transform masterLayout = PovHudRenderer.resolveMasterLayout(replay.keyframes.hud, exactTick, povClip, clipRelTick);
        MatrixStack matrices = drawContext.getMatrices();
        int beneficialCol = 0;
        int harmfulCol = 0;

        HotbarLayoutTransform.pushAnchored(matrices, originX + width, originY, masterLayout);

        try
        {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            for (StatusEffectEntry entry : entries)
            {
                RegistryEntry<StatusEffect> regEntry = resolveEffect(entry.effectId);

                if (regEntry == null)
                {
                    continue;
                }

                boolean harmful = regEntry.value().getCategory() == StatusEffectCategory.HARMFUL;
                int col = harmful ? harmfulCol++ : beneficialCol++;

                if (col >= MAX_PER_ROW)
                {
                    continue;
                }

                int x = originX + width - 25 * (col + 1);
                int y = originY + (harmful ? 27 : 1);

                drawContext.drawGuiTexture(entry.ambient ? EFFECT_BG_AMBIENT : EFFECT_BG, x, y, 24, 24);

                float alpha = computeIconAlpha(entry.durationTicks);
                Sprite sprite = mc.getStatusEffectSpriteManager().getSprite(regEntry);

                RenderSystem.setShaderColor(1F, 1F, 1F, alpha);
                drawContext.drawSprite(x + 3, y + 3, 0, 18, 18, sprite);
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            }

            RenderSystem.disableBlend();
        }
        finally
        {
            matrices.pop();
        }
    }


    /**
     * Renders the {@code 120x32} (or compact {@code 32x32}) status effect sidebar beside an open
     * inventory or creative GUI. Invoked from Phase 5 GUI rendering.
     */
    public static void renderInventorySidebar(DrawContext drawContext, MinecraftClient mc, Replay replay, float exactTick,
        int sidebarX, int sidebarY, int availableWidth)
    {
        renderInventorySidebar(drawContext, mc, replay, exactTick, sidebarX, sidebarY, availableWidth, 1F);
    }


    /**
     * Renders the scaled status effect sidebar beside an open inventory or creative GUI.
     */
    public static void renderInventorySidebar(DrawContext drawContext, MinecraftClient mc, Replay replay, float exactTick,
        int sidebarX, int sidebarY, int availableWidth, float guiScale)
    {
        float scale = HotbarLayoutTransform.safeScale(guiScale);

        if (drawContext == null || mc == null || replay == null || availableWidth < SIDEBAR_SMALL_WIDTH * scale)
        {
            return;
        }

        List<StatusEffectEntry> entries = collectActiveEffects(replay, exactTick);

        if (entries.isEmpty())
        {
            return;
        }

        boolean large = availableWidth >= SIDEBAR_LARGE_WIDTH * scale;
        int cardWidth = large ? SIDEBAR_LARGE_WIDTH : SIDEBAR_SMALL_WIDTH;
        int stride = entries.size() > 5 ? Math.max(18, 132 / entries.size()) : 33;
        MatrixStack matrices = drawContext.getMatrices();

        matrices.push();
        matrices.translate(sidebarX, sidebarY, 0F);
        matrices.scale(scale, scale, 1F);
        matrices.translate(-sidebarX, -sidebarY, 0F);

        try
        {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            for (int i = 0; i < entries.size(); i++)
            {
                StatusEffectEntry entry = entries.get(i);
                RegistryEntry<StatusEffect> regEntry = resolveEffect(entry.effectId);

                if (regEntry == null)
                {
                    continue;
                }

                int y = sidebarY + i * stride;

                drawContext.drawGuiTexture(large ? SIDEBAR_LARGE : SIDEBAR_SMALL, sidebarX, y, cardWidth, SIDEBAR_ROW_HEIGHT);

                Sprite sprite = mc.getStatusEffectSpriteManager().getSprite(regEntry);
                float alpha = computeIconAlpha(entry.durationTicks);

                RenderSystem.setShaderColor(1F, 1F, 1F, alpha);
                drawContext.drawSprite(sidebarX + 6, y + 7, 0, 18, 18, sprite);
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);

                if (large && mc.textRenderer != null)
                {
                    String title = regEntry.value().getName().getString();

                    if (entry.amplifier > 0)
                    {
                        title = title + " " + toRoman(entry.amplifier + 1);
                    }

                    String durationText = formatDuration(entry.durationTicks);

                    drawContext.drawTextWithShadow(mc.textRenderer, title, sidebarX + 28, y + 6, 0xFFFFFFFF);
                    drawContext.drawTextWithShadow(mc.textRenderer, durationText, sidebarX + 28, y + 16, 0xFF7F7F7F);
                }
            }

            RenderSystem.disableBlend();
        }
        finally
        {
            matrices.pop();
        }
    }


    private static RegistryEntry<StatusEffect> resolveEffect(String effectId)
    {
        if (effectId == null || effectId.isEmpty())
        {
            return null;
        }

        Identifier id = Identifier.tryParse(effectId);

        if (id == null)
        {
            return null;
        }

        Optional<RegistryEntry.Reference<StatusEffect>> ref = Registries.STATUS_EFFECT.getEntry(id);

        return ref.orElse(null);
    }


    private static String formatDuration(int ticks)
    {
        if (ticks < 0)
        {
            return "∞";
        }

        int totalSeconds = Math.max(0, ticks / 20);
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;

        return minutes + ":" + (seconds < 10 ? "0" : "") + seconds;
    }


    private static String toRoman(int number)
    {
        return switch (number)
        {
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(number);
        };
    }
}
