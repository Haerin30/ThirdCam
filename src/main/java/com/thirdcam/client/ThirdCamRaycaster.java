package com.thirdcam.client;

import com.thirdcam.config.ThirdCamConfig;
import com.thirdcam.config.ThirdCamConfig.TargetingMode;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Aligns Minecraft's block and entity interaction targeting with ThirdCam's over-the-shoulder
 * center crosshair while strictly respecting player reach and line-of-sight.
 */
public final class ThirdCamRaycaster {

    private ThirdCamRaycaster() {
    }

    public static void updateCrosshairTarget(Minecraft mc, float partialTick) {
        if (!ThirdCamController.isThirdCamActive(mc)) {
            return;
        }
        if (ThirdCamConfig.TARGETING_MODE.get() != TargetingMode.CAMERA_TRACE) {
            return;
        }

        Entity cameraEntity = mc.getCameraEntity();
        Level level = mc.level;
        if (cameraEntity == null || level == null || mc.player == null) {
            return;
        }

        Camera camera = mc.gameRenderer.getMainCamera();
        if (!camera.isInitialized()) {
            return;
        }

        Vec3 camPos = camera.getPosition();
        Vec3 camLook = new Vec3(camera.getLookVector()).normalize();
        Vec3 eyePos = cameraEntity.getEyePosition(partialTick);

        double blockReach = mc.player.blockInteractionRange();
        double entityReach = mc.player.entityInteractionRange();
        double maxReach = Math.max(blockReach, entityReach);

        // Begin tracing near the player's depth plane so blocks/mobs behind the player
        // (between the shoulder camera and the player's back) are never targeted.
        double distToPlayerPlane = eyePos.subtract(camPos).dot(camLook);
        double startOffset = Math.max(0.0, distToPlayerPlane - 0.35);
        double traceLength = Math.max(0.0, distToPlayerPlane) + maxReach + 1.5;

        Vec3 traceStart = camPos.add(camLook.scale(startOffset));
        Vec3 traceEnd = camPos.add(camLook.scale(traceLength));

        // 1. Block trace from camera center reticle
        BlockHitResult blockHit = level.clip(new ClipContext(
                traceStart,
                traceEnd,
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,
                cameraEntity
        ));

        // If traceStart started inside a solid block next to the player's shoulder,
        // keep Minecraft's vanilla eye-ray target instead of wiping it to a miss.
        if (blockHit.getType() == HitResult.Type.BLOCK
                && blockHit.getLocation().distanceToSqr(traceStart) < 0.0025) {
            return;
        }

        boolean blockValid = false;
        Vec3 entityTraceEnd = traceEnd;

        if (blockHit.getType() == HitResult.Type.BLOCK) {
            entityTraceEnd = blockHit.getLocation();
            if (isBlockWithinReachAndSight(level, cameraEntity, eyePos, blockHit, blockReach)) {
                blockValid = true;
            }
        }

        // 2. Entity trace from camera center reticle up to the nearest occluding block
        AABB searchBox = new AABB(traceStart, entityTraceEnd).inflate(1.0);
        double entityTraceDistSqr = traceStart.distanceToSqr(entityTraceEnd);

        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                cameraEntity,
                traceStart,
                entityTraceEnd,
                searchBox,
                entity -> !entity.isSpectator()
                        && entity.isPickable()
                        && entity != cameraEntity
                        && (entity.getRootVehicle() != cameraEntity.getRootVehicle() || entity.canRiderInteract()),
                entityTraceDistSqr
        );

        if (entityHit != null && isEntityWithinReachAndSight(level, cameraEntity, eyePos, entityHit, entityReach)) {
            mc.hitResult = entityHit;
            mc.crosshairPickEntity = entityHit.getEntity();
            return;
        }

        if (blockValid) {
            mc.hitResult = blockHit;
            mc.crosshairPickEntity = null;
            return;
        }

        // Camera crosshair isn't pointing at any reachable block or entity -> clean miss
        Vec3 missPos = eyePos.add(camLook.scale(blockReach));
        mc.hitResult = BlockHitResult.miss(
                missPos,
                Direction.getNearest(camLook.x, camLook.y, camLook.z),
                BlockPos.containing(missPos)
        );
        mc.crosshairPickEntity = null;
    }

    private static boolean isBlockWithinReachAndSight(
            Level level,
            Entity cameraEntity,
            Vec3 eyePos,
            BlockHitResult target,
            double blockReach
    ) {
        Vec3 hitLoc = target.getLocation();
        if (!hitLoc.closerThan(eyePos, blockReach)) {
            return false;
        }

        // Verify unobstructed line of sight from the player's actual eyes so shoulder peeking
        // around corners cannot mine or interact through solid walls.
        BlockHitResult losCheck = level.clip(new ClipContext(
                eyePos,
                hitLoc,
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,
                cameraEntity
        ));

        return losCheck.getType() == HitResult.Type.MISS
                || losCheck.getBlockPos().equals(target.getBlockPos());
    }

    private static boolean isEntityWithinReachAndSight(
            Level level,
            Entity cameraEntity,
            Vec3 eyePos,
            EntityHitResult target,
            double entityReach
    ) {
        Vec3 hitLoc = target.getLocation();
        if (!hitLoc.closerThan(eyePos, entityReach)) {
            return false;
        }

        BlockHitResult losCheck = level.clip(new ClipContext(
                eyePos,
                hitLoc,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                cameraEntity
        ));

        return losCheck.getType() == HitResult.Type.MISS;
    }
}
