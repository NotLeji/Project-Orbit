package mchorse.bbs_mod.pov.actions;

import mchorse.bbs_mod.pov.data.RecordedPovActions;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import net.minecraft.item.ItemStack;

import java.util.List;

/**
 * POV action clip displaying a vanilla-style toast notification (layers {@code 7..11}).
 */
public class ToastPovActionClip extends PovActionClip
{
    public static final String FRAME_TASK = "task";
    public static final String FRAME_GOAL = "goal";
    public static final String FRAME_CHALLENGE = "challenge";
    public static final String FRAME_RECIPE = "recipe";
    public static final String FRAME_TUTORIAL = "tutorial";
    public static final String FRAME_SYSTEM = "system";

    public static final List<String> FRAME_TYPES = List.of(
        FRAME_TASK, FRAME_GOAL, FRAME_CHALLENGE, FRAME_RECIPE, FRAME_TUTORIAL, FRAME_SYSTEM
    );

    public static final List<String> TUTORIAL_ICONS = List.of(
        "movement_keys", "mouse", "tree", "recipe_book", "wooden_planks", "social_interactions", "right_click"
    );

    public final ValueString preset = new ValueString("preset", "");
    public final ValueString frameType = new ValueString("frame_type", FRAME_TASK);
    public final KeyframeChannel<String> title = new KeyframeChannel<>("toast_title", KeyframeFactories.STRING);
    public final KeyframeChannel<String> description = new KeyframeChannel<>("toast_description", KeyframeFactories.STRING);
    public final KeyframeChannel<ItemStack> iconItem = new KeyframeChannel<>("icon_item", KeyframeFactories.ITEM_STACK);
    public final ValueLink customTexture = new ValueLink("custom_texture", null);
    public final ValueString tutorialIcon = new ValueString("tutorial_icon", "movement_keys");
    public final KeyframeChannel<Boolean> toastVisible = new KeyframeChannel<>("toast_visible", KeyframeFactories.BOOLEAN);


    public ToastPovActionClip()
    {
        super();

        this.layer.set(RecordedPovActions.LAYER_TOAST_MIN);

        this.add(this.preset);
        this.add(this.frameType);
        this.add(this.title);
        this.add(this.description);
        this.add(this.iconItem);
        this.add(this.customTexture);
        this.add(this.tutorialIcon);
        this.add(this.toastVisible);
    }


    public String resolveTitle(float relativeTick)
    {
        if (this.title.isEmpty())
        {
            return "Advancement Made!";
        }

        String value = this.title.interpolate(relativeTick);

        return value == null ? "" : value;
    }


    public String resolveDescription(float relativeTick)
    {
        if (this.description.isEmpty())
        {
            return "";
        }

        String value = this.description.interpolate(relativeTick);

        return value == null ? "" : value;
    }


    public ItemStack resolveIconItem(float relativeTick)
    {
        if (this.iconItem.isEmpty())
        {
            return ItemStack.EMPTY;
        }

        ItemStack stack = this.iconItem.interpolate(relativeTick, ItemStack.EMPTY);

        return stack == null ? ItemStack.EMPTY : stack;
    }


    public boolean isToastVisible(float relativeTick)
    {
        if (this.toastVisible.isEmpty())
        {
            return true;
        }

        return Boolean.TRUE.equals(this.toastVisible.interpolate(relativeTick));
    }


    @Override
    public int getDefaultLayer()
    {
        return RecordedPovActions.LAYER_TOAST_MIN;
    }


    @Override
    protected Clip create()
    {
        return new ToastPovActionClip();
    }
}
