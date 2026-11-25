package mchorse.bbs_mod.mcp.agent;

import com.mojang.authlib.GameProfile;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.actions.types.blocks.InteractBlockActionClip;
import mchorse.bbs_mod.actions.types.chat.ChatActionClip;
import mchorse.bbs_mod.actions.types.chat.CommandActionClip;
import mchorse.bbs_mod.morphing.Morph;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.entity.SignText;
import net.minecraft.entity.Entity;
import net.minecraft.entity.MovementType;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.EntityPositionS2CPacket;
import net.minecraft.network.packet.s2c.play.EntitySetHeadYawS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerListS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRemoveS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Autonomous server-side fake ServerPlayerEntity controlled by MCP tools.
 */
public class McpAgentPlayer extends SuperFakePlayer
{
    public static final ChunkTicketType<ChunkPos> AI_TICKET = ChunkTicketType.create("bbs_mcp_ai", Comparator.comparingLong(ChunkPos::toLong));

    private ServerWorld ticketWorld;
    private ChunkPos ticketChunk;
    private int ticketRadius = 2;
    private boolean spawned = false;
    private boolean ghostMode = false;

    private Vec3d pendingStepDelta = Vec3d.ZERO;
    private int pendingMoveTicks = 0;
    private float targetYaw;
    private float targetPitch;
    private boolean pendingRotation = false;


    public McpAgentPlayer(ServerWorld world, UUID uuid, String name)
    {
        super(world, new GameProfile(uuid, name));

        this.interactionManager.changeGameMode(GameMode.CREATIVE);
        this.getAbilities().allowFlying = true;
        this.getAbilities().flying = true;
    }


    public boolean isSpawned()
    {
        return this.spawned;
    }


    public boolean isGhostMode()
    {
        return this.ghostMode;
    }


    public int getTicketRadius()
    {
        return this.ticketRadius;
    }


    public ChunkPos getTicketChunk()
    {
        return this.ticketChunk;
    }


    public void spawnInWorld(ServerWorld world, double x, double y, double z, float yaw, float pitch, boolean ghost)
    {
        if (this.spawned && this.getServerWorld() != world)
        {
            this.despawnFromWorld();
        }

        this.refreshPositionAndAngles(x, y, z, yaw, pitch);
        this.setHeadYaw(yaw);
        this.setBodyYaw(yaw);
        this.setVelocity(Vec3d.ZERO);

        if (!this.spawned)
        {
            world.onPlayerConnected(this);
            this.spawned = true;
            this.broadcastPlayerListAdd();
        }
        else
        {
            this.syncEntityTransform();
        }

        this.setGhostMode(ghost);
        this.updateChunkTicket(world, this.ticketRadius);
    }


    public void despawnFromWorld()
    {
        this.pendingMoveTicks = 0;
        this.pendingRotation = false;
        this.releaseChunkTicket();

        if (this.spawned)
        {
            this.broadcastPlayerListRemove();
            this.getServerWorld().removePlayer(this, RemovalReason.DISCARDED);
            this.spawned = false;
        }
    }


    public void setGhostMode(boolean ghost)
    {
        this.ghostMode = ghost;
        this.setInvisible(ghost);
    }


    public void setFlying(boolean flying)
    {
        this.getAbilities().allowFlying = true;
        this.getAbilities().flying = flying;
        this.setNoGravity(flying);
    }


    public void teleportTo(ServerWorld targetWorld, double x, double y, double z, float yaw, float pitch)
    {
        this.pendingMoveTicks = 0;
        this.pendingRotation = false;

        if (!this.spawned)
        {
            this.spawnInWorld(targetWorld, x, y, z, yaw, pitch, this.ghostMode);

            return;
        }

        if (this.getServerWorld() != targetWorld)
        {
            this.releaseChunkTicket();
            this.getServerWorld().removePlayer(this, RemovalReason.CHANGED_DIMENSION);
            this.unsetRemoved();
            this.setServerWorld(targetWorld);
            this.interactionManager.setWorld(targetWorld);
            this.refreshPositionAndAngles(x, y, z, yaw, pitch);
            targetWorld.onPlayerConnected(this);
            this.broadcastPlayerListAdd();
        }
        else
        {
            this.refreshPositionAndAngles(x, y, z, yaw, pitch);
        }

        this.setHeadYaw(yaw);
        this.setBodyYaw(yaw);
        this.setVelocity(Vec3d.ZERO);
        this.updateChunkTicket(targetWorld, this.ticketRadius);
        this.syncEntityTransform();
    }


    public void moveStep(double dx, double dy, double dz, Float yaw, Float pitch, int steps)
    {
        int totalSteps = Math.max(1, steps);

        if (totalSteps == 1)
        {
            this.applySingleMove(dx, dy, dz, yaw, pitch);

            return;
        }

        this.pendingStepDelta = new Vec3d(dx / totalSteps, dy / totalSteps, dz / totalSteps);
        this.pendingMoveTicks = totalSteps;

        if (yaw != null || pitch != null)
        {
            this.targetYaw = yaw != null ? yaw : this.getYaw();
            this.targetPitch = pitch != null ? MathHelper.clamp(pitch, -90F, 90F) : this.getPitch();
            this.pendingRotation = true;
        }
        else
        {
            this.pendingRotation = false;
        }
    }


    public void lookAt(double x, double y, double z)
    {
        double dx = x - this.getX();
        double dy = y - this.getEyeY();
        double dz = z - this.getZ();
        float[] angles = McpAgentConfig.computeLookAngles(dx, dy, dz);

        this.setYaw(angles[0]);
        this.setPitch(angles[1]);
        this.setHeadYaw(angles[0]);
        this.setBodyYaw(angles[0]);
        this.syncEntityTransform();
    }


    public void updateChunkTicket(ServerWorld world, int radius)
    {
        int clamped = MathHelper.clamp(radius, 0, 8);
        ChunkPos current = new ChunkPos(this.getBlockPos());

        if (this.ticketWorld == world && current.equals(this.ticketChunk) && this.ticketRadius == clamped)
        {
            return;
        }

        this.releaseChunkTicket();
        this.ticketRadius = clamped;

        if (world != null && clamped > 0)
        {
            int level = Math.max(1, 33 - clamped);
            world.getChunkManager().addTicket(AI_TICKET, current, level, current);
            this.ticketWorld = world;
            this.ticketChunk = current;
        }
    }


    public void releaseChunkTicket()
    {
        if (this.ticketWorld != null && this.ticketChunk != null && this.ticketRadius > 0)
        {
            int level = Math.max(1, 33 - this.ticketRadius);
            this.ticketWorld.getChunkManager().removeTicket(AI_TICKET, this.ticketChunk, level, this.ticketChunk);
        }

        this.ticketWorld = null;
        this.ticketChunk = null;
    }


    public void tickAgent()
    {
        if (!this.spawned)
        {
            return;
        }

        this.prevX = this.getX();
        this.prevY = this.getY();
        this.prevZ = this.getZ();
        this.prevYaw = this.getYaw();
        this.prevPitch = this.getPitch();
        this.prevHeadYaw = this.headYaw;
        this.prevBodyYaw = this.bodyYaw;

        this.age++;
        this.interactionManager.update();
        Morph morph = Morph.getMorph(this);

        if (morph != null)
        {
            morph.update();
        }

        if (this.pendingMoveTicks > 0)
        {
            Float yaw = this.pendingRotation ? this.targetYaw : null;
            Float pitch = this.pendingRotation ? this.targetPitch : null;

            this.applySingleMove(this.pendingStepDelta.x, this.pendingStepDelta.y, this.pendingStepDelta.z, yaw, pitch);
            this.pendingMoveTicks--;

            if (this.pendingMoveTicks == 0)
            {
                this.pendingRotation = false;
            }
        }
        else if (!this.getAbilities().flying && !this.hasNoGravity())
        {
            Vec3d vel = this.getVelocity();
            double vy = this.isOnGround() && vel.y <= 0D ? 0D : (vel.y - 0.08D) * 0.98D;

            this.setVelocity(vel.x * 0.91D, vy, vel.z * 0.91D);
            this.move(MovementType.SELF, this.getVelocity());
            this.syncEntityTransform();
        }
    }


    public ActionResult useBlock(BlockPos pos, Direction face, Hand hand, boolean sneak)
    {
        boolean prevSneak = this.isSneaking();
        this.setSneaking(sneak);

        try
        {
            BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(pos), face, pos, false);

            this.emitBlockInteractAction(hit, hand);

            return this.interactionManager.interactBlock(this, this.getServerWorld(), this.getStackInHand(hand), hand, hit);
        }
        finally
        {
            this.setSneaking(prevSneak);
        }
    }


    public ActionResult placeBlock(BlockPos pos, Direction face, Hand hand)
    {
        BlockPos support = pos.offset(face.getOpposite());
        BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(support).add(face.getOffsetX() * 0.5D, face.getOffsetY() * 0.5D, face.getOffsetZ() * 0.5D), face, support, false);

        this.emitBlockInteractAction(hit, hand);

        return this.interactionManager.interactBlock(this, this.getServerWorld(), this.getStackInHand(hand), hand, hit);
    }


    private void emitBlockInteractAction(BlockHitResult hit, Hand hand)
    {
        BBSMod.getActions().addAction(this, () ->
        {
            InteractBlockActionClip clip = new InteractBlockActionClip();

            clip.hit.setHitResult(hit);
            clip.hand.set(hand == Hand.MAIN_HAND);

            return clip;
        });
    }


    public boolean breakBlock(BlockPos pos)
    {
        return this.interactionManager.tryBreakBlock(pos);
    }


    public ActionResult useItem(Hand hand)
    {
        return this.interactionManager.interactItem(this, this.getServerWorld(), this.getStackInHand(hand), hand);
    }


    public ActionResult interactEntity(Entity target, Hand hand, boolean attack)
    {
        if (attack)
        {
            this.attack(target);
            this.swingHand(hand);

            return ActionResult.SUCCESS;
        }

        return this.interact(target, hand);
    }


    public ActionResult toggleRedstone(BlockPos pos)
    {
        ServerWorld world = this.getServerWorld();
        BlockState state = world.getBlockState(pos);
        BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false);

        return state.onUse(world, this, hit);
    }


    public Inventory resolveContainer(BlockPos pos)
    {
        ServerWorld world = this.getServerWorld();
        BlockState state = world.getBlockState(pos);

        if (state.getBlock() instanceof ChestBlock chestBlock)
        {
            Inventory chestInv = ChestBlock.getInventory(chestBlock, state, world, pos, true);

            if (chestInv != null)
            {
                return chestInv;
            }
        }

        BlockEntity be = world.getBlockEntity(pos);

        return be instanceof Inventory inv ? inv : null;
    }


    public SignBlockEntity requireSign(BlockPos pos)
    {
        BlockEntity be = this.getServerWorld().getBlockEntity(pos);

        if (!(be instanceof SignBlockEntity sign))
        {
            throw new IllegalArgumentException("No sign block entity at " + pos.toShortString());
        }

        return sign;
    }


    public void writeSign(BlockPos pos, boolean front, List<String> lines, String colorName, Boolean glowing)
    {
        SignBlockEntity sign = this.requireSign(pos);
        ServerWorld world = this.getServerWorld();

        sign.changeText((existing) ->
        {
            SignText next = existing;

            for (int i = 0; i < 4 && i < lines.size(); i++)
            {
                next = next.withMessage(i, Text.literal(lines.get(i)));
            }

            if (colorName != null && !colorName.isEmpty())
            {
                DyeColor dye = DyeColor.byName(colorName.toLowerCase(), null);

                if (dye == null)
                {
                    throw new IllegalArgumentException("Unknown dye color: " + colorName);
                }

                next = next.withColor(dye);
            }

            if (glowing != null)
            {
                next = next.withGlowing(glowing);
            }

            return next;
        }, front);

        sign.markDirty();
        BlockState state = world.getBlockState(pos);
        world.updateListeners(pos, state, state, Block.NOTIFY_ALL);
    }


    public void sendChat(String message)
    {
        MinecraftServer server = this.getServer();

        if (server != null)
        {
            server.getPlayerManager().broadcast(Text.literal("<" + this.getName().getString() + "> " + message), false);
            BBSMod.getActions().addAction(this, () ->
            {
                ChatActionClip clip = new ChatActionClip();

                clip.message.set(message);

                return clip;
            });
        }
    }


    public List<String> runCommandAsAgent(String command)
    {
        MinecraftServer server = this.getServer();
        List<String> output = new ArrayList<>();

        if (server == null)
        {
            return output;
        }

        CommandOutput capture = new CommandOutput()
        {
            @Override
            public void sendMessage(Text message)
            {
                output.add(message.getString());
            }


            @Override
            public boolean shouldReceiveFeedback()
            {
                return true;
            }


            @Override
            public boolean shouldTrackOutput()
            {
                return true;
            }


            @Override
            public boolean shouldBroadcastConsoleToOps()
            {
                return false;
            }
        };

        ServerCommandSource source = new ServerCommandSource(
            capture,
            this.getPos(),
            this.getRotationClient(),
            this.getServerWorld(),
            2,
            this.getName().getString(),
            this.getDisplayName(),
            server,
            this
        );

        String normalized = command.startsWith("/") ? command.substring(1) : command;
        server.getCommandManager().executeWithPrefix(source, normalized);
        BBSMod.getActions().addAction(this, () ->
        {
            CommandActionClip clip = new CommandActionClip();

            clip.command.set(normalized);

            return clip;
        });

        return output;
    }


    public void sendPlayerListEntryTo(ServerPlayerEntity viewer)
    {
        if (this.spawned && viewer != null && viewer != this && viewer.networkHandler != null)
        {
            viewer.networkHandler.sendPacket(PlayerListS2CPacket.entryFromPlayer(List.of(this)));
        }
    }


    private void applySingleMove(double dx, double dy, double dz, Float yaw, Float pitch)
    {
        this.move(MovementType.SELF, new Vec3d(dx, dy, dz));

        if (yaw != null)
        {
            this.setYaw(yaw);
            this.setHeadYaw(yaw);
            this.setBodyYaw(yaw);
        }

        if (pitch != null)
        {
            this.setPitch(MathHelper.clamp(pitch, -90F, 90F));
        }

        this.updateChunkTicket(this.getServerWorld(), this.ticketRadius);
        this.syncEntityTransform();
    }


    private void broadcastPlayerListAdd()
    {
        MinecraftServer server = this.getServer();

        if (server == null)
        {
            return;
        }

        PlayerListS2CPacket packet = PlayerListS2CPacket.entryFromPlayer(List.of(this));

        for (ServerPlayerEntity real : server.getPlayerManager().getPlayerList())
        {
            if (real != this && real.networkHandler != null)
            {
                real.networkHandler.sendPacket(packet);
            }
        }
    }


    private void broadcastPlayerListRemove()
    {
        MinecraftServer server = this.getServer();

        if (server == null)
        {
            return;
        }

        PlayerRemoveS2CPacket packet = new PlayerRemoveS2CPacket(List.of(this.getUuid()));

        for (ServerPlayerEntity real : server.getPlayerManager().getPlayerList())
        {
            if (real != this && real.networkHandler != null)
            {
                real.networkHandler.sendPacket(packet);
            }
        }
    }


    private void syncEntityTransform()
    {
        if (!this.spawned)
        {
            return;
        }

        ServerWorld world = this.getServerWorld();
        byte headByte = (byte) MathHelper.floor(this.getHeadYaw() * 256F / 360F);

        world.getChunkManager().sendToOtherNearbyPlayers(this, new EntityPositionS2CPacket(this));
        world.getChunkManager().sendToOtherNearbyPlayers(this, new EntitySetHeadYawS2CPacket(this, headByte));
    }


    public void clearAllInventory()
    {
        this.getInventory().clear();
    }


    public ItemStack getHandOrSlotStack(int slot)
    {
        return this.getInventory().getStack(slot);
    }
}
