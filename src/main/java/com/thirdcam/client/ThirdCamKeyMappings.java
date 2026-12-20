package com.thirdcam.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

public final class ThirdCamKeyMappings {

    public static final String CATEGORY = "key.categories.thirdcam";

    public static final KeyMapping TOGGLE_CAMERA = new KeyMapping(
            "key.thirdcam.toggle",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F6,
            CATEGORY
    );

    public static final KeyMapping CYCLE_PRESET = new KeyMapping(
            "key.thirdcam.cycle_preset",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F8,
            CATEGORY
    );

    public static final KeyMapping SWAP_SHOULDER = new KeyMapping(
            "key.thirdcam.swap_shoulder",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_J,
            CATEGORY
    );

    public static final KeyMapping AIM_ZOOM = new KeyMapping(
            "key.thirdcam.aim_zoom",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_RIGHT_ALT,
            CATEGORY
    );

    public static final KeyMapping OPEN_SETTINGS = new KeyMapping(
            "key.thirdcam.open_settings",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F9,
            CATEGORY
    );

    private ThirdCamKeyMappings() {
    }
}
