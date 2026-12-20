package com.thirdcam.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class ThirdCamConfig {

    public enum CameraPreset {
        CLOSE("thirdcam.preset.close"),
        MEDIUM("thirdcam.preset.medium"),
        FAR("thirdcam.preset.far");

        private final String translationKey;

        CameraPreset(String translationKey) {
            this.translationKey = translationKey;
        }

        public String getTranslationKey() {
            return translationKey;
        }

        public CameraPreset next() {
            CameraPreset[] values = values();
            return values[(this.ordinal() + 1) % values.length];
        }
    }

    public enum ShoulderSide {
        RIGHT(1.0),
        LEFT(-1.0);

        private final double sign;

        ShoulderSide(double sign) {
            this.sign = sign;
        }

        public double getSign() {
            return sign;
        }

        public ShoulderSide opposite() {
            return this == RIGHT ? LEFT : RIGHT;
        }
    }

    public enum TargetingMode {
        CAMERA_TRACE,
        VANILLA
    }

    public enum CursorStyle {
        GTA_DOT,
        GTA_CROSS,
        DOT_ONLY,
        VANILLA
    }

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // --- General ---
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.EnumValue<CameraPreset> DEFAULT_PRESET;
    public static final ModConfigSpec.EnumValue<ShoulderSide> DEFAULT_SHOULDER;
    public static final ModConfigSpec.BooleanValue SHOW_ACTION_BAR_HINTS;

    // --- Framing & Distances ---
    public static final ModConfigSpec.DoubleValue CLOSE_DISTANCE;
    public static final ModConfigSpec.DoubleValue MEDIUM_DISTANCE;
    public static final ModConfigSpec.DoubleValue FAR_DISTANCE;
    public static final ModConfigSpec.DoubleValue SHOULDER_OFFSET;
    public static final ModConfigSpec.DoubleValue HEIGHT_OFFSET;
    public static final ModConfigSpec.DoubleValue CROUCH_HEIGHT_DROP;

    // --- Trailing & Smoothing ---
    public static final ModConfigSpec.DoubleValue POSITION_SMOOTHING;
    public static final ModConfigSpec.DoubleValue VERTICAL_SMOOTHING;
    public static final ModConfigSpec.DoubleValue MAX_LAG_DISTANCE;
    public static final ModConfigSpec.DoubleValue TRANSITION_SMOOTHING;
    public static final ModConfigSpec.DoubleValue STRAFE_ROLL_AMOUNT;

    // --- Dynamic Context (Aim / Sprint / Vehicles / GUI) ---
    public static final ModConfigSpec.BooleanValue AIM_ZOOM_ENABLED;
    public static final ModConfigSpec.DoubleValue AIM_DISTANCE;
    public static final ModConfigSpec.DoubleValue AIM_SHOULDER_OFFSET;
    public static final ModConfigSpec.DoubleValue AIM_FOV_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue SPRINT_PULLBACK;
    public static final ModConfigSpec.DoubleValue VEHICLE_EXTRA_DISTANCE;
    public static final ModConfigSpec.DoubleValue VEHICLE_EXTRA_HEIGHT;
    public static final ModConfigSpec.BooleanValue CENTER_CAMERA_IN_VEHICLES;
    public static final ModConfigSpec.BooleanValue GUI_ZOOM_ENABLED;
    public static final ModConfigSpec.DoubleValue GUI_ZOOM_FORWARD;
    public static final ModConfigSpec.DoubleValue GUI_ZOOM_FOV_MULTIPLIER;

    // --- Targeting & Visibility ---
    public static final ModConfigSpec.EnumValue<TargetingMode> TARGETING_MODE;
    public static final ModConfigSpec.BooleanValue AIM_CONVERGENCE;
    public static final ModConfigSpec.BooleanValue HIDE_PLAYER_WHEN_CLOSE;

    // --- Cursor / Reticle ---
    public static final ModConfigSpec.BooleanValue CURSOR_ENABLED;
    public static final ModConfigSpec.EnumValue<CursorStyle> CURSOR_STYLE;
    public static final ModConfigSpec.BooleanValue CURSOR_TARGET_HIGHLIGHT;
    public static final ModConfigSpec.BooleanValue CURSOR_SHOW_AIM_TICKS;
    public static final ModConfigSpec.BooleanValue CURSOR_SHOW_ATTACK_INDICATOR;
    public static final ModConfigSpec.DoubleValue CURSOR_OPACITY;

    public static final ModConfigSpec SPEC;

    static {
        BUILDER.push("general");
        ENABLED = BUILDER
                .comment("Enable ThirdCam's GTA over-the-shoulder camera when in Third-Person Back view.")
                .define("enabled", true);
        DEFAULT_PRESET = BUILDER
                .comment("Default ThirdCam distance preset (cycle in-game with F8).")
                .defineEnum("defaultPreset", CameraPreset.MEDIUM);
        DEFAULT_SHOULDER = BUILDER
                .comment("Default shoulder side for the over-the-shoulder offset (swap in-game with J).")
                .defineEnum("defaultShoulder", ShoulderSide.RIGHT);
        SHOW_ACTION_BAR_HINTS = BUILDER
                .comment("Show a brief action bar message when toggling ThirdCam, distance preset, or shoulder side.")
                .define("showActionBarHints", true);
        BUILDER.pop();

        BUILDER.push("framing");
        CLOSE_DISTANCE = BUILDER
                .comment("Camera distance in blocks for the Close (over-the-shoulder) preset.")
                .defineInRange("closeDistance", 2.65, 1.2, 16.0);
        MEDIUM_DISTANCE = BUILDER
                .comment("Camera distance in blocks for the Medium (classic GTA V) preset.")
                .defineInRange("mediumDistance", 3.85, 1.2, 16.0);
        FAR_DISTANCE = BUILDER
                .comment("Camera distance in blocks for the Far (exploration/driving) preset.")
                .defineInRange("farDistance", 5.4, 1.2, 16.0);
        SHOULDER_OFFSET = BUILDER
                .comment("Horizontal over-the-shoulder offset in blocks.")
                .defineInRange("shoulderOffset", 0.72, 0.0, 2.5);
        HEIGHT_OFFSET = BUILDER
                .comment("Vertical height lift above player eye level in blocks.")
                .defineInRange("heightOffset", 0.32, -1.0, 2.0);
        CROUCH_HEIGHT_DROP = BUILDER
                .comment("Extra vertical drop when sneaking for a stealth camera angle.")
                .defineInRange("crouchHeightDrop", 0.14, 0.0, 1.0);
        BUILDER.pop();

        BUILDER.push("smoothing");
        POSITION_SMOOTHING = BUILDER
                .comment("Horizontal follow responsiveness. Lower values give more cinematic camera lag; higher values feel snappier.")
                .defineInRange("positionSmoothing", 14.0, 2.0, 60.0);
        VERTICAL_SMOOTHING = BUILDER
                .comment("Vertical follow smoothness for stairs, jumps, and slopes.")
                .defineInRange("verticalSmoothing", 12.0, 2.0, 60.0);
        MAX_LAG_DISTANCE = BUILDER
                .comment("Maximum horizontal trailing distance in blocks so fast movement never loses sight of your character.")
                .defineInRange("maxLagDistance", 1.25, 0.0, 5.0);
        TRANSITION_SMOOTHING = BUILDER
                .comment("Smoothing speed for shoulder swaps, distance preset changes, aim zoom, and wall recovery.")
                .defineInRange("transitionSmoothing", 10.0, 1.0, 40.0);
        STRAFE_ROLL_AMOUNT = BUILDER
                .comment("Subtle camera banking/roll in degrees when strafing or turning. Set to 0 to disable.")
                .defineInRange("strafeRollAmount", 1.25, 0.0, 6.0);
        BUILDER.pop();

        BUILDER.push("dynamicContext");
        AIM_ZOOM_ENABLED = BUILDER
                .comment("Smoothly zoom tightly over the shoulder when aiming bows/crossbows/tridents/shields or holding the Aim key.")
                .define("aimZoomEnabled", true);
        AIM_DISTANCE = BUILDER
                .comment("Camera distance in blocks while aiming.")
                .defineInRange("aimDistance", 1.85, 1.0, 5.0);
        AIM_SHOULDER_OFFSET = BUILDER
                .comment("Horizontal shoulder offset in blocks while aiming.")
                .defineInRange("aimShoulderOffset", 0.62, 0.0, 2.0);
        AIM_FOV_MULTIPLIER = BUILDER
                .comment("FOV multiplier while aiming (lower = tighter zoom).")
                .defineInRange("aimFovMultiplier", 0.86, 0.5, 1.0);
        SPRINT_PULLBACK = BUILDER
                .comment("Extra camera pullback distance in blocks while sprinting.")
                .defineInRange("sprintPullback", 0.55, 0.0, 3.0);
        VEHICLE_EXTRA_DISTANCE = BUILDER
                .comment("Extra camera pullback distance in blocks while riding mounts, boats, or minecarts.")
                .defineInRange("vehicleExtraDistance", 1.55, 0.0, 6.0);
        VEHICLE_EXTRA_HEIGHT = BUILDER
                .comment("Extra camera height lift in blocks while riding mounts or vehicles.")
                .defineInRange("vehicleExtraHeight", 0.45, 0.0, 3.0);
        CENTER_CAMERA_IN_VEHICLES = BUILDER
                .comment("Gradually center the horizontal shoulder offset while riding vehicles/mounts or Elytra flying.")
                .define("centerCameraInVehicles", true);
        GUI_ZOOM_ENABLED = BUILDER
                .comment("Smoothly move the camera closer when opening inventory/container screens (makes 3D Spatial GUI panels larger and easier to read).")
                .define("guiZoomEnabled", true);
        GUI_ZOOM_FORWARD = BUILDER
                .comment("How many blocks closer to move the camera toward open GUI screens (e.g. Spatial GUI).")
                .defineInRange("guiZoomForward", 1.2, 0.0, 3.0);
        GUI_ZOOM_FOV_MULTIPLIER = BUILDER
                .comment("FOV multiplier while an inventory/container GUI is open (lower = closer zoom).")
                .defineInRange("guiZoomFovMultiplier", 0.88, 0.55, 1.0);
        BUILDER.pop();

        BUILDER.push("targeting");
        TARGETING_MODE = BUILDER
                .comment("CAMERA_TRACE aligns block/entity targeting directly to the center crosshair (with player reach & line-of-sight checks). VANILLA keeps default Minecraft eye-ray targeting.")
                .defineEnum("targetingMode", TargetingMode.CAMERA_TRACE);
        AIM_CONVERGENCE = BUILDER
                .comment("Decouple camera rotation from player aim so bows, crossbows, tridents, and thrown projectiles converge accurately onto the exact 3D point under the center cursor.")
                .define("aimConvergence", true);
        HIDE_PLAYER_WHEN_CLOSE = BUILDER
                .comment("Hide the local player model when a wall pushes the camera very close to your head.")
                .define("hidePlayerWhenClose", true);
        BUILDER.pop();

        BUILDER.push("cursor");
        CURSOR_ENABLED = BUILDER
                .comment("Render a center screen cursor/reticle while ThirdCam is active (vanilla hides the crosshair in third person).")
                .define("cursorEnabled", true);
        CURSOR_STYLE = BUILDER
                .comment("Cursor style: GTA_DOT (GTA V dot + aim ticks), GTA_CROSS (tactical open cross), DOT_ONLY (minimal dot), or VANILLA (Minecraft crosshair sprite).")
                .defineEnum("cursorStyle", CursorStyle.GTA_DOT);
        CURSOR_TARGET_HIGHLIGHT = BUILDER
                .comment("Tint the GTA cursor red when hovering a living entity within attack reach.")
                .define("cursorTargetHighlight", true);
        CURSOR_SHOW_AIM_TICKS = BUILDER
                .comment("Show subtle outer reticle ticks around the GTA dot when aiming.")
                .define("cursorShowAimTicks", true);
        CURSOR_SHOW_ATTACK_INDICATOR = BUILDER
                .comment("Show Minecraft's attack cooldown indicator beneath the cursor when Attack Indicator is set to Crosshair.")
                .define("cursorShowAttackIndicator", true);
        CURSOR_OPACITY = BUILDER
                .comment("Cursor opacity (0.1 = very transparent, 1.0 = solid).")
                .defineInRange("cursorOpacity", 0.95, 0.1, 1.0);
        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    private ThirdCamConfig() {
    }
}
