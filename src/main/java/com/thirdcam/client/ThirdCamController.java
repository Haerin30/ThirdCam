package com.thirdcam.client;

import com.thirdcam.client.gui.ThirdCamSettingsScreen;
import com.thirdcam.config.ThirdCamConfig;
import com.thirdcam.config.ThirdCamConfig.CameraPreset;
import com.thirdcam.config.ThirdCamConfig.ShoulderSide;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ExperienceBottleItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.WindChargeItem;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Core controller for ThirdCam's GTA V / IV style over-the-shoulder third-person camera.
 * Handles framerate-independent spring trailing, shoulder swapping, distance presets,
 * context-aware zoom (aiming, sprinting, vehicles, elytra), strafe roll, and two-stage wall collision.
 */
public final class ThirdCamController {

    private static final double MIN_DT = 0.0001;
    private static final double MAX_DT = 0.1;
    private static final double TELEPORT_RESET_DIST_SQR = 144.0; // 12 blocks
    private static final double HIDE_PLAYER_DISTANCE_THRESHOLD = 0.85;

    private static boolean initializedFromConfig = false;
    private static boolean runtimeEnabled = true;
    private static CameraPreset currentPreset = CameraPreset.MEDIUM;
    private static ShoulderSide currentShoulder = ShoulderSide.RIGHT;

    // Smoothed camera state
    private static Vec3 smoothedAnchor = null;
    private static double currentDistance = 3.85;
    private static double currentShoulderOffset = 0.72;
    private static double currentHeightOffset = 0.32;
    private static double smoothedCollisionDistance = 3.85;
    private static double currentFovMultiplier = 1.0;
    private static float currentRoll = 0.0f;

    // Telemetry for player hiding, cursor, & raycasting
    private static double lastDistanceToEye = 4.0;
    private static long lastFrameNanos = -1L;
    private static boolean wasActiveLastFrame = false;
    private static boolean currentlyAiming = false;

    // Decoupled camera angles for true 3D crosshair aim convergence
    private static boolean cameraAnglesInitialized = false;
    private static float cameraYaw = 0.0f;
    private static float cameraPitch = 0.0f;
    private static float lastAppliedAimYaw = Float.NaN;
    private static float lastAppliedAimPitch = Float.NaN;

    // Smooth GUI / Spatial GUI close-up zoom state
    private static double currentGuiZoomForward = 0.0;
    private static double currentGuiFovMultiplier = 1.0;
    private static long lastGuiZoomNanos = -1L;

    private ThirdCamController() {
    }

    public static void syncFromConfig() {
        if (!ThirdCamConfig.SPEC.isLoaded()) {
            return;
        }
        runtimeEnabled = ThirdCamConfig.ENABLED.get();
        currentPreset = ThirdCamConfig.DEFAULT_PRESET.get();
        currentShoulder = ThirdCamConfig.DEFAULT_SHOULDER.get();
        initializedFromConfig = true;
    }

    public static void resetState() {
        restorePlayerAnglesIfNeeded();
        smoothedAnchor = null;
        lastFrameNanos = -1L;
        wasActiveLastFrame = false;
        currentFovMultiplier = 1.0;
        currentRoll = 0.0f;
        lastDistanceToEye = 4.0;
        currentlyAiming = false;
        cameraAnglesInitialized = false;
        lastAppliedAimYaw = Float.NaN;
        lastAppliedAimPitch = Float.NaN;
        currentGuiZoomForward = 0.0;
        currentGuiFovMultiplier = 1.0;
        lastGuiZoomNanos = -1L;
    }

    public static boolean isRuntimeEnabled() {
        if (!ThirdCamConfig.SPEC.isLoaded()) {
            return false;
        }
        if (!initializedFromConfig) {
            syncFromConfig();
        }
        return runtimeEnabled;
    }

    public static boolean isThirdCamActive(Minecraft mc) {
        if (!isRuntimeEnabled()) {
            return false;
        }
        if (mc == null || mc.player == null || mc.level == null) {
            return false;
        }
        return mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK;
    }

    public static boolean shouldHideLocalPlayer() {
        Minecraft mc = Minecraft.getInstance();
        return isThirdCamActive(mc)
                && ThirdCamConfig.HIDE_PLAYER_WHEN_CLOSE.get()
                && lastDistanceToEye < HIDE_PLAYER_DISTANCE_THRESHOLD;
    }

    public static float getCurrentRoll() {
        return currentRoll;
    }

    public static double getCurrentFovMultiplier() {
        return currentFovMultiplier * currentGuiFovMultiplier;
    }

    public static boolean isCurrentlyAiming() {
        return currentlyAiming;
    }

    public static boolean isAimConvergenceActive(Minecraft mc) {
        return isThirdCamActive(mc)
                && ThirdCamConfig.AIM_CONVERGENCE.get()
                && mc.screen == null
                && mc.getCameraEntity() == mc.player
                && mc.player != null
                && !mc.player.isSleeping();
    }

    /**
     * Smoothly moves the camera closer along its look vector while an inventory/container
     * screen (such as Spatial GUI) is open, returning null when no offset is needed.
     */
    public static Vec3 computeGuiZoomPosition(Camera camera, BlockGetter level, Entity entity, Minecraft mc) {
        if (!ThirdCamConfig.SPEC.isLoaded()) {
            return null;
        }

        double dt = consumeGuiZoomDeltaSeconds();
        boolean shouldZoom = ThirdCamConfig.GUI_ZOOM_ENABLED.get() && isGuiZoomScreen(mc.screen);
        double targetForward = shouldZoom ? ThirdCamConfig.GUI_ZOOM_FORWARD.get() : 0.0;
        double targetFov = shouldZoom ? ThirdCamConfig.GUI_ZOOM_FOV_MULTIPLIER.get() : 1.0;

        double alpha = expAlpha(Math.max(8.0, ThirdCamConfig.TRANSITION_SMOOTHING.get()), dt);
        currentGuiZoomForward = Mth.lerp(alpha, currentGuiZoomForward, targetForward);
        currentGuiFovMultiplier = Mth.lerp(alpha, currentGuiFovMultiplier, targetFov);

        if (currentGuiZoomForward <= 0.002) {
            currentGuiZoomForward = 0.0;
            if (!shouldZoom) {
                currentGuiFovMultiplier = 1.0;
            }
            return null;
        }

        Vec3 camPos = camera.getPosition();
        Vec3 forward = new Vec3(camera.getLookVector()).normalize();
        Vec3 desiredPos = camPos.add(forward.scale(currentGuiZoomForward));

        HitResult hit = level.clip(new ClipContext(
                camPos,
                desiredPos,
                ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE,
                entity
        ));

        if (hit.getType() == HitResult.Type.MISS) {
            return desiredPos;
        }

        double hitDist = hit.getLocation().distanceTo(camPos);
        double safeDist = Math.max(0.0, hitDist - 0.14);
        return camPos.add(forward.scale(safeDist));
    }

    private static boolean isGuiZoomScreen(Screen screen) {
        if (screen == null) {
            return false;
        }
        return !(screen instanceof PauseScreen)
                && !(screen instanceof ChatScreen)
                && !(screen instanceof OptionsScreen)
                && !(screen instanceof ThirdCamSettingsScreen);
    }

    private static double consumeGuiZoomDeltaSeconds() {
        long now = System.nanoTime();
        if (lastGuiZoomNanos < 0L) {
            lastGuiZoomNanos = now;
            return 1.0 / 60.0;
        }
        double dt = (now - lastGuiZoomNanos) * 1.0e-9;
        lastGuiZoomNanos = now;
        return Mth.clamp(dt, MIN_DT, MAX_DT);
    }

    public static float getCameraYaw() {
        return cameraYaw;
    }

    public static float getCameraPitch() {
        return cameraPitch;
    }

    public static void ensureCameraAnglesInitialized(float fallbackYaw, float fallbackPitch) {
        Minecraft mc = Minecraft.getInstance();
        if (!cameraAnglesInitialized) {
            cameraYaw = fallbackYaw;
            cameraPitch = Mth.clamp(fallbackPitch, -90.0F, 90.0F);
            cameraAnglesInitialized = true;
            lastAppliedAimYaw = Float.NaN;
            lastAppliedAimPitch = Float.NaN;
            return;
        }
        syncExternalRotationIfChanged(mc.player);
    }

    public static void turnCamera(LocalPlayer player, double yRotDelta, double xRotDelta) {
        if (!cameraAnglesInitialized) {
            cameraYaw = player.getYRot();
            cameraPitch = Mth.clamp(player.getXRot(), -90.0F, 90.0F);
            cameraAnglesInitialized = true;
            lastAppliedAimYaw = Float.NaN;
            lastAppliedAimPitch = Float.NaN;
        } else {
            syncExternalRotationIfChanged(player);
        }

        float dPitch = (float) xRotDelta * 0.15F;
        float dYaw = (float) yRotDelta * 0.15F;
        cameraPitch = Mth.clamp(cameraPitch + dPitch, -90.0F, 90.0F);
        cameraYaw = cameraYaw + dYaw;

        if (player.getVehicle() != null) {
            player.getVehicle().onPassengerTurned(player);
        }
    }

    public static void handleClientTickPre(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (isAimConvergenceActive(mc)) {
            updatePlayerAimFromCamera(mc, mc.gameRenderer.getMainCamera(), 1.0F);
        } else if (cameraAnglesInitialized) {
            restorePlayerAnglesIfNeeded();
        }
    }

    /**
     * Traces the exact 3D world point under the center screen cursor and aims the player's
     * yaw and pitch directly at that point so bows, crossbows, tridents, and thrown projectiles
     * converge accurately on the center reticle instead of flying parallel to it.
     */
    public static void updatePlayerAimFromCamera(Minecraft mc, Camera camera, float partialTick) {
        if (!isAimConvergenceActive(mc) || mc.player == null || mc.level == null || !camera.isInitialized()) {
            return;
        }

        LocalPlayer player = mc.player;
        if (!cameraAnglesInitialized) {
            cameraYaw = camera.getYRot();
            cameraPitch = Mth.clamp(camera.getXRot(), -90.0F, 90.0F);
            cameraAnglesInitialized = true;
            lastAppliedAimYaw = Float.NaN;
            lastAppliedAimPitch = Float.NaN;
        } else {
            syncExternalRotationIfChanged(player);
        }

        // During Elytra flight, keep player pitch/yaw aligned straight with the camera for clean steering
        if (player.isFallFlying()) {
            applyAimRotation(player, cameraYaw, cameraPitch);
            return;
        }

        Vec3 camPos = camera.getPosition();
        Vec3 camLook = new Vec3(camera.getLookVector()).normalize();
        Vec3 eyePos = player.getEyePosition(partialTick);

        // Arrows and thrown projectiles spawn 0.1 blocks below eyeY in vanilla Minecraft
        Vec3 aimOrigin = isHoldingProjectileItem(player)
                ? new Vec3(eyePos.x, eyePos.y - 0.1, eyePos.z)
                : eyePos;

        double distToPlayerPlane = eyePos.subtract(camPos).dot(camLook);
        double startOffset = Math.max(0.0, distToPlayerPlane + 0.15);
        double maxTraceDist = Math.max(0.0, distToPlayerPlane) + 128.0;

        Vec3 traceStart = camPos.add(camLook.scale(startOffset));
        Vec3 traceEnd = camPos.add(camLook.scale(maxTraceDist));

        BlockHitResult blockHit = mc.level.clip(new ClipContext(
                traceStart,
                traceEnd,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                player
        ));

        Vec3 entityTraceEnd = blockHit.getType() == HitResult.Type.BLOCK
                ? blockHit.getLocation()
                : traceEnd;

        AABB searchBox = new AABB(traceStart, entityTraceEnd).inflate(1.0);
        double entityDistSqr = traceStart.distanceToSqr(entityTraceEnd);

        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                player,
                traceStart,
                entityTraceEnd,
                searchBox,
                entity -> !entity.isSpectator()
                        && entity.isPickable()
                        && entity != player
                        && (entity.getRootVehicle() != player.getRootVehicle() || entity.canRiderInteract()),
                entityDistSqr
        );

        Vec3 targetPoint;
        if (entityHit != null) {
            targetPoint = entityHit.getLocation();
        } else if (blockHit.getType() == HitResult.Type.BLOCK) {
            targetPoint = blockHit.getLocation();
        } else {
            targetPoint = traceEnd;
        }

        Vec3 toTarget = targetPoint.subtract(aimOrigin);
        if (toTarget.lengthSqr() < 0.04 || toTarget.dot(camLook) < 0.25) {
            targetPoint = camPos.add(camLook.scale(Math.max(distToPlayerPlane + 4.0, 4.0)));
            toTarget = targetPoint.subtract(aimOrigin);
        }

        double horiz = Math.sqrt(toTarget.x * toTarget.x + toTarget.z * toTarget.z);
        float rawYaw = (float) (Mth.atan2(-toTarget.x, toTarget.z) * Mth.RAD_TO_DEG);
        float aimYaw = cameraYaw + Mth.wrapDegrees(rawYaw - cameraYaw);
        float aimPitch = Mth.clamp((float) (Mth.atan2(-toTarget.y, horiz) * Mth.RAD_TO_DEG), -90.0F, 90.0F);

        applyAimRotation(player, aimYaw, aimPitch);
    }

    private static void applyAimRotation(LocalPlayer player, float aimYaw, float aimPitch) {
        if (Math.abs(aimYaw - player.yRotO) > 180.0F) {
            player.yRotO = aimYaw;
        }
        player.setYRot(aimYaw);
        player.setXRot(aimPitch);
        player.yHeadRot = aimYaw;
        lastAppliedAimYaw = aimYaw;
        lastAppliedAimPitch = aimPitch;
    }

    private static void syncExternalRotationIfChanged(LocalPlayer player) {
        if (player == null || Float.isNaN(lastAppliedAimYaw) || Float.isNaN(lastAppliedAimPitch)) {
            return;
        }
        if (Math.abs(Mth.wrapDegrees(player.getYRot() - lastAppliedAimYaw)) > 2.5F
                || Math.abs(player.getXRot() - lastAppliedAimPitch) > 2.5F) {
            cameraYaw = player.getYRot();
            cameraPitch = Mth.clamp(player.getXRot(), -90.0F, 90.0F);
            lastAppliedAimYaw = Float.NaN;
            lastAppliedAimPitch = Float.NaN;
        }
    }

    private static void restorePlayerAnglesIfNeeded() {
        if (!cameraAnglesInitialized) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.player.setYRot(cameraYaw);
            mc.player.yRotO = cameraYaw;
            mc.player.setXRot(cameraPitch);
            mc.player.xRotO = cameraPitch;
            mc.player.yHeadRot = cameraYaw;
        }
        cameraAnglesInitialized = false;
        lastAppliedAimYaw = Float.NaN;
        lastAppliedAimPitch = Float.NaN;
        currentGuiZoomForward = 0.0;
        currentGuiFovMultiplier = 1.0;
        lastGuiZoomNanos = -1L;
    }

    private static boolean isHoldingProjectileItem(Player player) {
        if (player.isUsingItem()) {
            UseAnim anim = player.getUseItem().getUseAnimation();
            if (anim == UseAnim.BOW || anim == UseAnim.CROSSBOW || anim == UseAnim.SPEAR) {
                return true;
            }
        }
        return isProjectileStack(player.getMainHandItem()) || isProjectileStack(player.getOffhandItem());
    }

    private static boolean isProjectileStack(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        return item instanceof BowItem
                || item instanceof CrossbowItem
                || item instanceof TridentItem
                || item instanceof SnowballItem
                || item instanceof EggItem
                || item instanceof EnderpearlItem
                || item instanceof ThrowablePotionItem
                || item instanceof WindChargeItem
                || item instanceof FishingRodItem
                || item instanceof ExperienceBottleItem;
    }

    public static void setRuntimeEnabled(boolean enabled) {
        runtimeEnabled = enabled;
        if (ThirdCamConfig.SPEC.isLoaded()) {
            ThirdCamConfig.ENABLED.set(enabled);
        }
    }

    public static CameraPreset getCurrentPreset() {
        if (!initializedFromConfig && ThirdCamConfig.SPEC.isLoaded()) {
            syncFromConfig();
        }
        return currentPreset;
    }

    public static void setCurrentPreset(CameraPreset preset) {
        currentPreset = preset;
        if (ThirdCamConfig.SPEC.isLoaded()) {
            ThirdCamConfig.DEFAULT_PRESET.set(preset);
        }
    }

    public static ShoulderSide getCurrentShoulder() {
        if (!initializedFromConfig && ThirdCamConfig.SPEC.isLoaded()) {
            syncFromConfig();
        }
        return currentShoulder;
    }

    public static void setCurrentShoulder(ShoulderSide shoulder) {
        currentShoulder = shoulder;
        if (ThirdCamConfig.SPEC.isLoaded()) {
            ThirdCamConfig.DEFAULT_SHOULDER.set(shoulder);
        }
    }

    public static double getActivePresetDistance() {
        if (!ThirdCamConfig.SPEC.isLoaded()) {
            return 3.85;
        }
        return getPresetDistance(getCurrentPreset());
    }

    public static void setActivePresetDistance(double distance) {
        if (!ThirdCamConfig.SPEC.isLoaded()) {
            return;
        }
        double clamped = Mth.clamp(distance, 1.2, 16.0);
        switch (getCurrentPreset()) {
            case CLOSE -> ThirdCamConfig.CLOSE_DISTANCE.set(clamped);
            case MEDIUM -> ThirdCamConfig.MEDIUM_DISTANCE.set(clamped);
            case FAR -> ThirdCamConfig.FAR_DISTANCE.set(clamped);
        }
    }

    public static void handleClientTick(Minecraft mc) {
        if (mc.player == null) {
            resetState();
            return;
        }

        if (!initializedFromConfig) {
            syncFromConfig();
        }

        while (ThirdCamKeyMappings.TOGGLE_CAMERA.consumeClick()) {
            toggleThirdCam(mc);
        }

        while (ThirdCamKeyMappings.CYCLE_PRESET.consumeClick()) {
            cyclePreset(mc);
        }

        while (ThirdCamKeyMappings.SWAP_SHOULDER.consumeClick()) {
            swapShoulder(mc);
        }

        while (ThirdCamKeyMappings.OPEN_SETTINGS.consumeClick()) {
            if (mc.screen == null) {
                mc.setScreen(new com.thirdcam.client.gui.ThirdCamSettingsScreen(null));
            }
        }
    }

    private static void toggleThirdCam(Minecraft mc) {
        if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
            // One-press jump straight into ThirdCam over-the-shoulder view
            runtimeEnabled = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            resetState();
            showHint(mc, Component.translatable(
                    "thirdcam.message.enabled",
                    Component.translatable(currentPreset.getTranslationKey())
            ));
        } else {
            runtimeEnabled = !runtimeEnabled;
            resetState();
            if (runtimeEnabled) {
                showHint(mc, Component.translatable(
                        "thirdcam.message.enabled",
                        Component.translatable(currentPreset.getTranslationKey())
                ));
            } else {
                showHint(mc, Component.translatable("thirdcam.message.disabled"));
            }
        }
    }

    private static void cyclePreset(Minecraft mc) {
        currentPreset = currentPreset.next();
        if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK && runtimeEnabled) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        showHint(mc, Component.translatable(
                "thirdcam.message.preset",
                Component.translatable(currentPreset.getTranslationKey())
        ));
    }

    private static void swapShoulder(Minecraft mc) {
        currentShoulder = currentShoulder.opposite();
        String key = currentShoulder == ShoulderSide.RIGHT
                ? "thirdcam.shoulder.right"
                : "thirdcam.shoulder.left";
        showHint(mc, Component.translatable(
                "thirdcam.message.shoulder",
                Component.translatable(key)
        ));
    }

    private static void showHint(Minecraft mc, Component message) {
        if (ThirdCamConfig.SHOW_ACTION_BAR_HINTS.get() && mc.player != null) {
            mc.player.displayClientMessage(message, true);
        }
    }

    /**
     * Computes the final ThirdCam world position for this frame, updating trailing springs,
     * dynamic context offsets, strafe roll, FOV multiplier, and two-stage wall collision.
     */
    public static Vec3 computeCameraPosition(
            Camera camera,
            BlockGetter level,
            Entity entity,
            Vec3 baseEyePos,
            float partialTick
    ) {
        double dt = consumeFrameDeltaSeconds();

        boolean isAiming = isEntityAiming(entity);
        currentlyAiming = isAiming;
        boolean isRiding = entity.isPassenger();
        boolean isElytraFlying = entity instanceof LivingEntity living && living.isFallFlying();
        boolean isSprinting = entity.isSprinting() && !isAiming && !isRiding;
        boolean isCrouching = entity.isCrouching() && !isRiding;

        // 1. Determine target framing values from preset + dynamic context
        double entityScale = entity instanceof LivingEntity living ? living.getScale() : 1.0;
        double targetDistance = getPresetDistance(currentPreset) * entityScale;
        double targetShoulder = ThirdCamConfig.SHOULDER_OFFSET.get() * currentShoulder.getSign() * entityScale;
        double targetHeight = ThirdCamConfig.HEIGHT_OFFSET.get() * entityScale;
        double targetFovMult = 1.0;

        if (isCrouching) {
            targetHeight -= ThirdCamConfig.CROUCH_HEIGHT_DROP.get() * entityScale;
        }

        if (isRiding) {
            targetDistance += ThirdCamConfig.VEHICLE_EXTRA_DISTANCE.get() * entityScale;
            targetHeight += ThirdCamConfig.VEHICLE_EXTRA_HEIGHT.get() * entityScale;
            if (ThirdCamConfig.CENTER_CAMERA_IN_VEHICLES.get()) {
                targetShoulder *= 0.25;
            }
        } else if (isElytraFlying) {
            targetDistance += ThirdCamConfig.VEHICLE_EXTRA_DISTANCE.get() * 0.75 * entityScale;
            if (ThirdCamConfig.CENTER_CAMERA_IN_VEHICLES.get()) {
                targetShoulder = 0.0;
            }
        } else if (isSprinting) {
            targetDistance += ThirdCamConfig.SPRINT_PULLBACK.get() * entityScale;
        }

        if (isAiming && ThirdCamConfig.AIM_ZOOM_ENABLED.get()) {
            targetDistance = ThirdCamConfig.AIM_DISTANCE.get() * entityScale;
            targetShoulder = ThirdCamConfig.AIM_SHOULDER_OFFSET.get() * currentShoulder.getSign() * entityScale;
            targetHeight = ThirdCamConfig.HEIGHT_OFFSET.get() * 0.75 * entityScale;
            if (isCrouching) {
                targetHeight -= ThirdCamConfig.CROUCH_HEIGHT_DROP.get() * 0.5 * entityScale;
            }
            targetFovMult = ThirdCamConfig.AIM_FOV_MULTIPLIER.get();
        }

        // 2. Initialize or reset on perspective switch / teleport
        boolean snapReset = !wasActiveLastFrame
                || smoothedAnchor == null
                || smoothedAnchor.distanceToSqr(baseEyePos) > TELEPORT_RESET_DIST_SQR;

        if (snapReset) {
            smoothedAnchor = baseEyePos;
            currentDistance = targetDistance;
            currentShoulderOffset = targetShoulder;
            currentHeightOffset = targetHeight;
            smoothedCollisionDistance = targetDistance;
            currentFovMultiplier = targetFovMult;
            currentRoll = 0.0f;
            wasActiveLastFrame = true;
        } else {
            // Framerate-independent exponential smoothing for trailing camera feel
            double horizAlpha = expAlpha(ThirdCamConfig.POSITION_SMOOTHING.get(), dt);
            double vertAlpha = expAlpha(ThirdCamConfig.VERTICAL_SMOOTHING.get(), dt);
            double transAlpha = expAlpha(ThirdCamConfig.TRANSITION_SMOOTHING.get(), dt);

            // Tighten anchor lag slightly while aiming so ADS feels crisp and steady
            if (isAiming) {
                horizAlpha = expAlpha(ThirdCamConfig.POSITION_SMOOTHING.get() * 2.2, dt);
                vertAlpha = expAlpha(ThirdCamConfig.VERTICAL_SMOOTHING.get() * 2.0, dt);
            }

            double nextX = Mth.lerp(horizAlpha, smoothedAnchor.x, baseEyePos.x);
            double nextY = Mth.lerp(vertAlpha, smoothedAnchor.y, baseEyePos.y);
            double nextZ = Mth.lerp(horizAlpha, smoothedAnchor.z, baseEyePos.z);

            // Soft-clamp horizontal lag so high-speed movement never loses the player
            double maxLag = ThirdCamConfig.MAX_LAG_DISTANCE.get();
            double dx = nextX - baseEyePos.x;
            double dz = nextZ - baseEyePos.z;
            double horizLagSqr = dx * dx + dz * dz;
            if (maxLag <= 0.001) {
                nextX = baseEyePos.x;
                nextZ = baseEyePos.z;
            } else if (horizLagSqr > maxLag * maxLag) {
                double scale = maxLag / Math.sqrt(horizLagSqr);
                nextX = baseEyePos.x + dx * scale;
                nextZ = baseEyePos.z + dz * scale;
            }

            // Soft-clamp vertical lag to keep jumps/falls well-framed
            double dy = Mth.clamp(nextY - baseEyePos.y, -1.0, 1.0);
            nextY = baseEyePos.y + dy;

            smoothedAnchor = new Vec3(nextX, nextY, nextZ);

            currentDistance = Mth.lerp(transAlpha, currentDistance, targetDistance);
            currentShoulderOffset = Mth.lerp(transAlpha, currentShoulderOffset, targetShoulder);
            currentHeightOffset = Mth.lerp(transAlpha, currentHeightOffset, targetHeight);
            currentFovMultiplier = Mth.lerp(transAlpha, currentFovMultiplier, targetFovMult);

            // Subtle strafe camera banking
            updateStrafeRoll(entity, camera.getYRot(), transAlpha, isAiming);
        }

        // 3. Build orthonormal basis vectors
        Vec3 forward = new Vec3(camera.getLookVector()).normalize();
        double yawRad = Math.toRadians(camera.getYRot());
        // Right vector perpendicular to look yaw on horizontal XZ plane (gimbal-safe at +/-90 pitch)
        Vec3 horizontalRight = new Vec3(-Math.cos(yawRad), 0.0, -Math.sin(yawRad));
        Vec3 cameraUp = new Vec3(camera.getUpVector()).normalize();
        Vec3 cameraRight = new Vec3(camera.getLeftVector()).scale(-1.0).normalize();

        // 4. Stage 1 Collision: Player eye -> Desired shoulder pivot
        Vec3 desiredPivot = smoothedAnchor
                .add(horizontalRight.scale(currentShoulderOffset))
                .add(0.0, currentHeightOffset, 0.0);

        Vec3 safePivot = clipPivot(level, entity, baseEyePos, desiredPivot);

        // 5. Stage 2 Collision: Safe shoulder pivot -> Trailing camera position
        Vec3 backDir = forward.scale(-1.0);
        double maxSafeBackDist = clipBackDistance(
                level, entity, safePivot, backDir, cameraRight, cameraUp, currentDistance
        );

        // Snap inward immediately on wall impact; ease outward smoothly when clear
        if (maxSafeBackDist < smoothedCollisionDistance) {
            smoothedCollisionDistance = maxSafeBackDist;
        } else {
            double recoveryAlpha = expAlpha(ThirdCamConfig.TRANSITION_SMOOTHING.get() * 0.9, dt);
            smoothedCollisionDistance = Mth.lerp(recoveryAlpha, smoothedCollisionDistance, maxSafeBackDist);
            if (smoothedCollisionDistance > maxSafeBackDist) {
                smoothedCollisionDistance = maxSafeBackDist;
            }
        }

        Vec3 finalPos = safePivot.add(backDir.scale(smoothedCollisionDistance));
        lastDistanceToEye = finalPos.distanceTo(baseEyePos);
        return finalPos;
    }

    public static void markInactive() {
        restorePlayerAnglesIfNeeded();
        if (wasActiveLastFrame) {
            wasActiveLastFrame = false;
            currentFovMultiplier = 1.0;
            currentRoll = 0.0f;
            lastDistanceToEye = 4.0;
            currentlyAiming = false;
            currentGuiZoomForward = 0.0;
            currentGuiFovMultiplier = 1.0;
            lastGuiZoomNanos = -1L;
        }
    }

    private static void updateStrafeRoll(Entity entity, float cameraYaw, double alpha, boolean isAiming) {
        double maxRoll = ThirdCamConfig.STRAFE_ROLL_AMOUNT.get();
        if (maxRoll <= 0.001 || isAiming) {
            currentRoll = (float) Mth.lerp(alpha, currentRoll, 0.0);
            return;
        }

        Entity motionEntity = entity.isPassenger() && entity.getVehicle() != null
                ? entity.getVehicle()
                : entity;
        Vec3 vel = motionEntity.getDeltaMovement();
        double yawRad = Math.toRadians(cameraYaw);
        double rightX = -Math.cos(yawRad);
        double rightZ = -Math.sin(yawRad);

        // Project horizontal velocity onto camera right vector
        double lateralSpeed = vel.x * rightX + vel.z * rightZ;
        double normalizedLateral = Mth.clamp(lateralSpeed / 0.28, -1.0, 1.0);
        float targetRoll = (float) (normalizedLateral * maxRoll);
        currentRoll = (float) Mth.lerp(alpha * 0.65, currentRoll, targetRoll);
    }

    private static Vec3 clipPivot(BlockGetter level, Entity entity, Vec3 eyePos, Vec3 desiredPivot) {
        Vec3 delta = desiredPivot.subtract(eyePos);
        double length = delta.length();
        if (length < 1.0e-4) {
            return desiredPivot;
        }

        HitResult hit = level.clip(new ClipContext(
                eyePos,
                desiredPivot,
                ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE,
                entity
        ));

        if (hit.getType() == HitResult.Type.MISS) {
            return desiredPivot;
        }

        double hitDist = hit.getLocation().distanceTo(eyePos);
        double safeDist = Math.max(0.0, hitDist - 0.16);
        return eyePos.add(delta.scale(safeDist / length));
    }

    private static double clipBackDistance(
            BlockGetter level,
            Entity entity,
            Vec3 pivot,
            Vec3 backDir,
            Vec3 right,
            Vec3 up,
            double maxDistance
    ) {
        double bestDistance = maxDistance;
        final double boxRadius = 0.11;

        // Check center ray plus 8 small near-plane corners (matches vanilla Camera.getMaxZoom behavior)
        for (int i = 0; i < 9; i++) {
            Vec3 cornerOffset;
            if (i == 0) {
                cornerOffset = Vec3.ZERO;
            } else {
                int idx = i - 1;
                double sx = ((idx & 1) * 2 - 1) * boxRadius;
                double sy = (((idx >> 1) & 1) * 2 - 1) * boxRadius;
                double sz = (((idx >> 2) & 1) * 2 - 1) * boxRadius;
                cornerOffset = right.scale(sx).add(up.scale(sy)).add(backDir.scale(sz));
            }

            Vec3 rayStart = pivot.add(cornerOffset);
            Vec3 rayEnd = rayStart.add(backDir.scale(bestDistance));

            HitResult hit = level.clip(new ClipContext(
                    rayStart,
                    rayEnd,
                    ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE,
                    entity
            ));

            if (hit.getType() != HitResult.Type.MISS) {
                double hitDist = Math.max(0.0, hit.getLocation().distanceTo(rayStart) - 0.08);
                if (hitDist < bestDistance) {
                    bestDistance = hitDist;
                }
            }
        }

        return bestDistance;
    }

    private static boolean isEntityAiming(Entity entity) {
        if (ThirdCamKeyMappings.AIM_ZOOM.isDown()) {
            return true;
        }
        if (!(entity instanceof Player player)) {
            return false;
        }
        if (player.isUsingItem()) {
            UseAnim anim = player.getUseItem().getUseAnimation();
            if (anim == UseAnim.BOW
                    || anim == UseAnim.CROSSBOW
                    || anim == UseAnim.SPEAR
                    || anim == UseAnim.BLOCK
                    || anim == UseAnim.BRUSH
                    || anim == UseAnim.TOOT_HORN) {
                return true;
            }
        }
        // Gently zoom when holding a charged crossbow ready to fire
        ItemStack mainHand = player.getMainHandItem();
        ItemStack offHand = player.getOffhandItem();
        return (mainHand.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(mainHand))
                || (offHand.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(offHand));
    }

    private static double getPresetDistance(CameraPreset preset) {
        return switch (preset) {
            case CLOSE -> ThirdCamConfig.CLOSE_DISTANCE.get();
            case MEDIUM -> ThirdCamConfig.MEDIUM_DISTANCE.get();
            case FAR -> ThirdCamConfig.FAR_DISTANCE.get();
        };
    }

    private static double consumeFrameDeltaSeconds() {
        long now = System.nanoTime();
        if (lastFrameNanos < 0L) {
            lastFrameNanos = now;
            return 1.0 / 60.0;
        }
        double dt = (now - lastFrameNanos) * 1.0e-9;
        lastFrameNanos = now;
        return Mth.clamp(dt, MIN_DT, MAX_DT);
    }

    private static double expAlpha(double speed, double dt) {
        return 1.0 - Math.exp(-speed * dt);
    }
}
