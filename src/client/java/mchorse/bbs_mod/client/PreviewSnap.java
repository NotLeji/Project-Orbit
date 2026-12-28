package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.PlayerUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import org.joml.Vector3d;

/**
 * State machine managing F6 camera snap, preview coordinates snapshotting,
 * deadband network throttling, and player coordinate restoration upon exit.
 */
public class PreviewSnap
{
    public static double[] snapshot = null;
    public static boolean active = false;
    private static Boolean savedClientNoGravity = null;

    private static double lastSnapX = Double.NaN;
    private static double lastSnapY = Double.NaN;
    private static double lastSnapZ = Double.NaN;
    private static float lastSnapYaw = Float.NaN;
    private static float lastSnapPitch = Float.NaN;


    /**
     * Evaluates whether preview snapping conditions are satisfied.
     */
    public static boolean shouldSnap(boolean setting, boolean hasContext, boolean controlling)
    {
        return setting && hasContext && !controlling;
    }


    /**
     * Checks if player interactions should be suppressed while snapping is active.
     */
    public static boolean blocksInteractions()
    {
        return active;
    }


    /**
     * Checks if the entity is the local player and should be hidden from camera preview.
     */
    public static boolean shouldHidePlayer(Entity entity)
    {
        if (entity == null)
        {
            return false;
        }

        boolean cameraActive = active;

        if (!cameraActive)
        {
            try
            {
                cameraActive = mchorse.bbs_mod.BBSModClient.getCameraController() != null
                    && mchorse.bbs_mod.BBSModClient.getCameraController().getCurrent() != null;
            }
            catch (Throwable ignored)
            {}
        }

        if (!cameraActive)
        {
            return false;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        return mc != null && isPlayerEntity(entity, mc.player, mc.cameraEntity);
    }


    /**
     * Checks if given entity is the player, camera entity, or a vehicle ridden by the player.
     */
    public static boolean isPlayerEntity(Entity entity, Entity player, Entity cameraEntity)
    {
        if (entity == null)
        {
            return false;
        }

        if (entity == player || (cameraEntity != null && entity == cameraEntity))
        {
            return true;
        }

        return player != null && (entity == player.getVehicle() || entity.hasPassengerDeep(player));
    }


    /**
     * Safely returns coordinate from active snapshot or fallback if absent.
     */
    public static double getSnapshotCoordinate(int index, double fallback)
    {
        if (snapshot != null && index >= 0 && index < snapshot.length)
        {
            return snapshot[index];
        }

        return fallback;
    }


    /**
     * Updates snapshot coordinates when manual teleport occurs from film panel.
     */
    public static void onManualTeleport(UIProjectPanel panel)
    {
        if (panel == null)
        {
            return;
        }

        Camera camera = panel.getCamera();

        if (camera == null || camera.position == null)
        {
            return;
        }

        snapshot = new double[] {
            camera.position.x,
            camera.position.y,
            camera.position.z,
            (double) (MathUtils.toDeg(camera.rotation.y) - 180.0F),
            (double) MathUtils.toDeg(camera.rotation.x),
            (double) (MathUtils.toDeg(camera.rotation.y) - 180.0F),
            (double) (MathUtils.toDeg(camera.rotation.y) - 180.0F)
        };

        active = true;
    }


    /**
     * Signals manual teleport activation.
     */
    public static void onManualTeleport()
    {
        active = true;
    }


    /**
     * Captures player coordinates upon opening the film editor.
     */
    public static void onEnter(UIProjectPanel panel)
    {
        try
        {
            if (BBSSettings.snapPlayerToPreview == null || !BBSSettings.snapPlayerToPreview.get())
            {
                return;
            }

            if (panel == null || panel.getContext() == null)
            {
                return;
            }

            MinecraftClient mc = MinecraftClient.getInstance();

            if (mc == null || mc.player == null)
            {
                return;
            }

            ClientPlayerEntity player = mc.player;

            if (snapshot == null)
            {
                snapshot = new double[] {
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    (double) player.getYaw(),
                    (double) player.getPitch(),
                    (double) player.getHeadYaw(),
                    (double) player.getBodyYaw()
                };
            }

            lastSnapX = Double.NaN;
            lastSnapY = Double.NaN;
            lastSnapZ = Double.NaN;
            lastSnapYaw = Float.NaN;
            lastSnapPitch = Float.NaN;

            active = true;

            if (savedClientNoGravity == null)
            {
                savedClientNoGravity = Boolean.FALSE;
            }

            player.setNoGravity(true);
            player.setVelocity(0D, 0D, 0D);
            player.fallDistance = 0F;
            ClientNetwork.sendSnapLock(true);

            teleportToCamera(panel, panel.getCamera());

            teleportToCamera(panel, panel.getCamera());
        }
        catch (Throwable ignored)
        {}
    }


    /**
     * Updates player position towards preview camera using deadband network throttling.
     */
    public static void onUpdate(UIProjectPanel panel, Camera camera)
    {
        try
        {
            if (BBSSettings.snapPlayerToPreview == null || !BBSSettings.snapPlayerToPreview.get())
            {
                if (active)
                {
                    onLeave(panel);
                }

                return;
            }

            if (!active)
            {
                onEnter(panel);

                return;
            }

            if (panel == null || panel.getContext() == null)
            {
                return;
            }

            if (panel.getController() != null && panel.getController().isControlling())
            {
                return;
            }

            MinecraftClient mc = MinecraftClient.getInstance();

            if (mc == null || mc.player == null)
            {
                return;
            }

            mc.player.setNoGravity(true);
            mc.player.setVelocity(0D, 0D, 0D);
            mc.player.fallDistance = 0F;

            teleportToCamera(panel, camera);
        }
        catch (Throwable ignored)
        {}
    }


    /**
     * Restores original player coordinates when exiting film editor.
     */
    public static void onLeave(UIProjectPanel panel)
    {
        try
        {
            if (panel != null && panel.playerToCamera)
            {
                return;
            }

            if (active && snapshot != null)
            {
                MinecraftClient mc = MinecraftClient.getInstance();

                if (mc != null && mc.player != null)
                {
                    PlayerUtils.teleport(
                        snapshot[0],
                        snapshot[1],
                        snapshot[2],
                        (float) snapshot[3],
                        (float) (snapshot.length > 6 ? snapshot[6] : snapshot[3]),
                        (float) snapshot[4]
                    );
                }
            }
        }
        catch (Throwable ignored)
        {}
        finally
        {
            active = false;
            snapshot = null;
            lastSnapX = Double.NaN;
            lastSnapY = Double.NaN;
            lastSnapZ = Double.NaN;
            lastSnapYaw = Float.NaN;
            lastSnapPitch = Float.NaN;

            try
            {
                MinecraftClient mc = MinecraftClient.getInstance();

                if (mc != null && mc.player != null)
                {
                    if (savedClientNoGravity != null)
                    {
                        mc.player.setNoGravity(savedClientNoGravity);
                    }

                    mc.player.setVelocity(0D, 0D, 0D);
                    mc.player.fallDistance = 0F;
                }

                ClientNetwork.sendSnapLock(false);
            }
            catch (Throwable ignored)
            {}

            savedClientNoGravity = null;
        }
    }


    /**
     * Clears client-side preview snap state on world disconnect so stale flags
     * or poisoned gravity state cannot leak into the next session.
     */
    public static void reset()
    {
        active = false;
        snapshot = null;
        lastSnapX = Double.NaN;
        lastSnapY = Double.NaN;
        lastSnapZ = Double.NaN;
        lastSnapYaw = Float.NaN;
        lastSnapPitch = Float.NaN;
        savedClientNoGravity = null;
    }


    /**
     * Sends teleport packet only when camera exceeds deadband threshold.
     */
    public static void teleportToCamera(UIProjectPanel panel, Camera camera)
    {
        if (camera == null)
        {
            camera = panel != null ? panel.getCamera() : null;
        }

        if (camera == null || camera.position == null)
        {
            return;
        }

        Vector3d cameraPos = camera.position;
        float targetYaw = MathUtils.toDeg(camera.rotation.y) - 180.0F;
        float targetPitch = MathUtils.toDeg(camera.rotation.x);

        /* Deadband: avoid sending network packets if camera has not moved significantly */
        if (!Double.isNaN(lastSnapX))
        {
            double dx = cameraPos.x - lastSnapX;
            double dy = cameraPos.y - lastSnapY;
            double dz = cameraPos.z - lastSnapZ;
            float dyaw = Math.abs(targetYaw - lastSnapYaw);
            float dpitch = Math.abs(targetPitch - lastSnapPitch);

            if (dx * dx + dy * dy + dz * dz < 0.0025D && dyaw < 0.5F && dpitch < 0.5F)
            {
                return;
            }
        }

        lastSnapX = cameraPos.x;
        lastSnapY = cameraPos.y;
        lastSnapZ = cameraPos.z;
        lastSnapYaw = targetYaw;
        lastSnapPitch = targetPitch;

        PlayerUtils.teleport(cameraPos.x, cameraPos.y, cameraPos.z, targetYaw, targetPitch);
    }
}
