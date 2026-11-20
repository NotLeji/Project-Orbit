package mchorse.bbs_mod.pov.recording;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.mixin.client.AdvancementToastPovAccessor;
import mchorse.bbs_mod.mixin.client.RecipeToastPovAccessor;
import mchorse.bbs_mod.mixin.client.SystemToastPovAccessor;
import mchorse.bbs_mod.mixin.client.TutorialToastPovAccessor;
import mchorse.bbs_mod.pov.actions.PovActionClip;
import mchorse.bbs_mod.pov.actions.ToastPovActionClip;
import mchorse.bbs_mod.pov.data.RecordedPovActions;
import net.minecraft.advancement.AdvancementDisplay;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.advancement.AdvancementFrame;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.toast.AdvancementToast;
import net.minecraft.client.toast.RecipeToast;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.client.toast.Toast;
import net.minecraft.client.toast.TutorialToast;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.RecipeEntry;

import java.util.ArrayList;
import java.util.List;

/**
 * Captures incoming Minecraft {@link Toast} notifications from {@code ToastManager.add}
 * onto seeded toast layers {@code 7..11}.
 */
public class ToastRecorder
{
    public static final int DEFAULT_TOAST_DURATION = 100;

    private static volatile ToastRecorder activeInstance;

    private final List<PendingToast> pending = new ArrayList<>();
    private final List<ToastPovActionClip> emittedClips = new ArrayList<>();


    /**
     * Binds or clears the active {@link ToastRecorder} for {@code ToastManagerPovRecordMixin}.
     */
    public static void setActiveInstance(ToastRecorder recorder)
    {
        activeInstance = recorder;
    }


    /**
     * Invoked by {@code ToastManagerPovRecordMixin} when {@code ToastManager.add(Toast)} fires.
     */
    public static void onToastAdded(Toast toast)
    {
        ToastRecorder recorder = activeInstance;

        if (recorder == null || toast == null)
        {
            return;
        }

        if (BBSSettings.povBakeActions != null && !BBSSettings.povBakeActions.get())
        {
            return;
        }

        PendingToast parsed = extractToast(toast);

        if (parsed != null)
        {
            synchronized (recorder.pending)
            {
                recorder.pending.add(parsed);
            }
        }
    }


    private static PendingToast extractToast(Toast toast)
    {
        if (toast instanceof AdvancementToast adv && adv instanceof AdvancementToastPovAccessor accessor)
        {
            AdvancementEntry entry = accessor.bbs$getAdvancement();
            AdvancementDisplay display = entry == null ? null : entry.value().display().orElse(null);

            if (display != null)
            {
                String frame = switch (display.getFrame())
                {
                    case GOAL -> ToastPovActionClip.FRAME_GOAL;
                    case CHALLENGE -> ToastPovActionClip.FRAME_CHALLENGE;
                    default -> ToastPovActionClip.FRAME_TASK;
                };
                String title = display.getTitle() == null ? "Advancement Made!" : display.getTitle().getString();
                String desc = display.getDescription() == null ? "" : display.getDescription().getString();
                ItemStack icon = display.getIcon() == null ? ItemStack.EMPTY : display.getIcon().copy();

                return new PendingToast(frame, title, desc, "", icon, DEFAULT_TOAST_DURATION);
            }
        }
        else if (toast instanceof RecipeToast recipe && recipe instanceof RecipeToastPovAccessor accessor)
        {
            List<RecipeEntry<?>> recipes = accessor.bbs$getRecipes();
            ItemStack icon = ItemStack.EMPTY;
            MinecraftClient mc = MinecraftClient.getInstance();

            if (recipes != null && !recipes.isEmpty() && mc != null && mc.world != null)
            {
                ItemStack result = recipes.get(0).value().getResult(mc.world.getRegistryManager());

                if (result != null && !result.isEmpty())
                {
                    icon = result.copy();
                }
            }

            return new PendingToast(ToastPovActionClip.FRAME_RECIPE, "New Recipes Unlocked!", "Check your recipe book", "", icon, DEFAULT_TOAST_DURATION);
        }
        else if (toast instanceof TutorialToast tut && tut instanceof TutorialToastPovAccessor accessor)
        {
            String tutIcon = mapTutorialIcon(accessor.bbs$getType());
            String title = accessor.bbs$getTitle() == null ? "" : accessor.bbs$getTitle().getString();
            String desc = accessor.bbs$getDescription() == null ? "" : accessor.bbs$getDescription().getString();

            return new PendingToast(ToastPovActionClip.FRAME_TUTORIAL, title, desc, tutIcon, ItemStack.EMPTY, DEFAULT_TOAST_DURATION);
        }
        else if (toast instanceof SystemToast sys && sys instanceof SystemToastPovAccessor accessor)
        {
            String title = accessor.bbs$getTitle() == null ? "System" : accessor.bbs$getTitle().getString();

            return new PendingToast(ToastPovActionClip.FRAME_SYSTEM, title, "", "", ItemStack.EMPTY, DEFAULT_TOAST_DURATION);
        }

        return null;
    }


    private static String mapTutorialIcon(TutorialToast.Type type)
    {
        if (type == null)
        {
            return "movement_keys";
        }

        return switch (type)
        {
            case MOUSE -> "mouse";
            case WOODEN_PLANKS -> "wooden_planks";
            case SOCIAL_INTERACTIONS -> "social_interactions";
            case RIGHT_CLICK -> "right_click";
            case RECIPE_BOOK -> "recipe_book";
            case TREE -> "tree";
            default -> "movement_keys";
        };
    }


    /**
     * Flushes any queued toasts into {@code actions} at {@code tick}.
     */
    public void capture(RecordedPovActions actions, int tick)
    {
        if (actions == null)
        {
            return;
        }

        List<PendingToast> batch = new ArrayList<>();

        synchronized (this.pending)
        {
            batch.addAll(this.pending);
            this.pending.clear();
        }

        if (BBSSettings.povBakeActions != null && !BBSSettings.povBakeActions.get())
        {
            return;
        }

        for (PendingToast item : batch)
        {
            this.emitToast(actions, tick, item.frameType, item.title, item.description, item.tutorialIcon, item.iconItem, item.duration);
        }
    }


    /**
     * Emits a {@link ToastPovActionClip} at {@code tick} onto a free seeded layer in {@code 7..11}.
     */
    public ToastPovActionClip emitToast(RecordedPovActions actions, int tick, String frameType, String title, String description, String tutorialIcon, int duration)
    {
        return this.emitToast(actions, tick, frameType, title, description, tutorialIcon, null, duration);
    }


    /**
     * Emits a {@link ToastPovActionClip} with optional {@code iconItem} at {@code tick} onto layers {@code 7..11}.
     */
    public ToastPovActionClip emitToast(RecordedPovActions actions, int tick, String frameType, String title, String description, String tutorialIcon, ItemStack iconItem, int duration)
    {
        if (actions == null)
        {
            return null;
        }

        ToastPovActionClip clip = new ToastPovActionClip();

        clip.tick.set(tick);
        clip.duration.set(Math.max(1, duration));
        clip.frameType.set(frameType == null ? ToastPovActionClip.FRAME_TASK : frameType);

        if (tutorialIcon != null && !tutorialIcon.isEmpty())
        {
            clip.tutorialIcon.set(tutorialIcon);
        }

        PovActionClip.constant(clip.title, 0F, title == null ? "" : title);
        PovActionClip.constant(clip.description, 0F, description == null ? "" : description);
        PovActionClip.constant(clip.toastVisible, 0F, true);

        if (iconItem != null)
        {
            PovActionClip.constant(clip.iconItem, 0F, iconItem);
        }

        clip.layer.set(actions.findSeededLayer(clip));
        actions.addClip(clip);
        this.emittedClips.add(clip);

        return clip;
    }


    /**
     * Clamps any emitted toast clips whose end extends past {@code endTick}.
     */
    public void finish(RecordedPovActions actions, int endTick)
    {
        for (ToastPovActionClip clip : this.emittedClips)
        {
            int clipEnd = clip.tick.get() + clip.duration.get();

            if (clipEnd > endTick)
            {
                clip.trimToRecording(endTick);
            }
        }

        this.emittedClips.clear();
    }


    private record PendingToast(String frameType, String title, String description, String tutorialIcon, ItemStack iconItem, int duration)
    {}
}
