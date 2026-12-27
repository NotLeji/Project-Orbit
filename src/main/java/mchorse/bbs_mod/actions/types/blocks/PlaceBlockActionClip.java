package mchorse.bbs_mod.actions.types.blocks;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.film.replays.Character;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.mc.ValueBlockState;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;

/**
 * Action clip that places or breaks a block, optionally restoring block-entity NBT (e.g. Shulker Box contents).
 */
public class PlaceBlockActionClip extends BlockActionClip
{
    public static final String BLOCK_ENTITY_KEY = "blockEntity";

    public final ValueBlockState state = new ValueBlockState("state");
    public final ValueBoolean drop = new ValueBoolean("drop", false);

    private MapType blockEntity;


    public static MapType encodeBlockEntityNbt(NbtCompound nbt)
    {
        if (nbt == null || nbt.isEmpty())
        {
            return null;
        }

        if (DataStorageUtils.fromNbt(nbt) instanceof MapType map && !map.isEmpty())
        {
            return map;
        }

        return null;
    }


    public static NbtCompound decodeBlockEntityNbt(MapType data)
    {
        if (data == null || data.isEmpty())
        {
            return null;
        }

        if (DataStorageUtils.toNbt(data) instanceof NbtCompound compound && !compound.isEmpty())
        {
            return compound;
        }

        return null;
    }


    public static void writeBlockEntity(MapType target, MapType blockEntity)
    {
        if (target != null && blockEntity != null && !blockEntity.isEmpty())
        {
            target.put(BLOCK_ENTITY_KEY, blockEntity.copy());
        }
    }


    public static MapType readBlockEntity(MapType source)
    {
        if (source != null && source.has(BLOCK_ENTITY_KEY) && source.get(BLOCK_ENTITY_KEY) instanceof MapType beMap && !beMap.isEmpty())
        {
            return (MapType) beMap.copy();
        }

        return null;
    }


    public PlaceBlockActionClip()
    {
        super();

        this.add(this.state);
        this.add(this.drop);
    }


    public MapType getBlockEntityData()
    {
        return this.blockEntity;
    }


    public void setBlockEntityData(MapType data)
    {
        this.blockEntity = (data == null || data.isEmpty()) ? null : (MapType) data.copy();
    }


    public NbtCompound getBlockEntityNbt()
    {
        return decodeBlockEntityNbt(this.blockEntity);
    }


    public void setBlockEntityNbt(NbtCompound nbt)
    {
        this.blockEntity = encodeBlockEntityNbt(nbt);
    }


    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Project film, Character replay, int tick)
    {
        BlockPos pos = new BlockPos(this.x.get(), this.y.get(), this.z.get());
        BlockState blockState = this.state.get();
        boolean air = blockState.getBlock() == Blocks.AIR;
        boolean changed;
        boolean sound = false;
        boolean hasNbt = false;
        boolean beCreated = false;

        if (air)
        {
            changed = player.getWorld().breakBlock(pos, this.drop.get());
        }
        else
        {
            NbtCompound nbt = this.getBlockEntityNbt();

            hasNbt = nbt != null;
            changed = player.getWorld().setBlockState(pos, blockState);

            if (changed)
            {
                BlockSoundGroup soundGroup = blockState.getSoundGroup();

                player.getWorld().playSound(
                    null,
                    pos,
                    soundGroup.getPlaceSound(),
                    SoundCategory.BLOCKS,
                    (soundGroup.getVolume() + 1F) / 2F,
                    soundGroup.getPitch() * 0.8F
                );
                sound = true;
            }

            if (nbt != null)
            {
                BlockEntity blockEntity = BlockEntity.createFromNbt(pos, blockState, nbt, player.getWorld().getRegistryManager());

                if (blockEntity != null)
                {
                    player.getWorld().addBlockEntity(blockEntity);
                    beCreated = true;
                }
            }
        }

        BBSLog.info(
            "ACTION", "PLACE_BLOCK",
            "pos", pos.toShortString(),
            "block", Registries.BLOCK.getId(blockState.getBlock()),
            "air", air,
            "changed", changed,
            "sound", sound,
            "hasNbt", hasNbt,
            "beCreated", beCreated
        );
    }


    @Override
    public void copy(BaseValueGroup group)
    {
        super.copy(group);

        if (group instanceof PlaceBlockActionClip other)
        {
            this.setBlockEntityData(other.blockEntity);
        }
    }


    @Override
    public BaseType toData()
    {
        BaseType data = super.toData();

        if (data instanceof MapType map)
        {
            writeBlockEntity(map, this.blockEntity);
        }

        return data;
    }


    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        this.blockEntity = data instanceof MapType map ? readBlockEntity(map) : null;
    }


    @Override
    protected Clip create()
    {
        return new PlaceBlockActionClip();
    }
}