package com.thirdcam;

import com.mojang.logging.LogUtils;
import com.thirdcam.client.ThirdCamController;
import com.thirdcam.client.ThirdCamCursorOverlay;
import com.thirdcam.client.ThirdCamKeyMappings;
import com.thirdcam.config.ThirdCamConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(value = ThirdCamMod.MOD_ID, dist = Dist.CLIENT)
public class ThirdCamMod {

    public static final String MOD_ID = "thirdcam";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ThirdCamMod(IEventBus modEventBus, ModContainer modContainer) {
        LOGGER.info("Initializing ThirdCam client mod");
        modContainer.registerConfig(ModConfig.Type.CLIENT, ThirdCamConfig.SPEC);
        modContainer.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        // Mod lifecycle events
        modEventBus.addListener(this::onRegisterKeyMappings);
        modEventBus.addListener(this::onRegisterGuiLayers);
        modEventBus.addListener(this::onConfigLoad);
        modEventBus.addListener(this::onConfigReload);

        // Gameplay / rendering events
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        NeoForge.EVENT_BUS.addListener(this::onComputeCameraAngles);
        NeoForge.EVENT_BUS.addListener(this::onComputeFov);
        NeoForge.EVENT_BUS.addListener(this::onRenderPlayerPre);
        NeoForge.EVENT_BUS.addListener(this::onLoggingOut);
    }

    private void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(ThirdCamKeyMappings.TOGGLE_CAMERA);
        event.register(ThirdCamKeyMappings.CYCLE_PRESET);
        event.register(ThirdCamKeyMappings.SWAP_SHOULDER);
        event.register(ThirdCamKeyMappings.AIM_ZOOM);
    }

    private void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(
                VanillaGuiLayers.CROSSHAIR,
                ResourceLocation.fromNamespaceAndPath(MOD_ID, "cursor"),
                ThirdCamCursorOverlay::render
        );
        LOGGER.info("Registered ThirdCam cursor HUD layer");
    }

    private void onConfigLoad(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == ThirdCamConfig.SPEC) {
            ThirdCamController.syncFromConfig();
            LOGGER.info("Loaded ThirdCam client config (enabled={}, cursorEnabled={}, style={})",
                    ThirdCamConfig.ENABLED.get(),
                    ThirdCamConfig.CURSOR_ENABLED.get(),
                    ThirdCamConfig.CURSOR_STYLE.get());
        }
    }

    private void onConfigReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == ThirdCamConfig.SPEC) {
            ThirdCamController.syncFromConfig();
        }
    }

    private void onClientTick(ClientTickEvent.Post event) {
        ThirdCamController.handleClientTick(Minecraft.getInstance());
    }

    private void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (ThirdCamController.isThirdCamActive(mc)) {
            float roll = ThirdCamController.getCurrentRoll();
            if (Math.abs(roll) > 0.001f) {
                event.setRoll(event.getRoll() + roll);
            }
        }
    }

    private void onComputeFov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        if (ThirdCamController.isThirdCamActive(mc)) {
            double mult = ThirdCamController.getCurrentFovMultiplier();
            if (Math.abs(mult - 1.0) > 0.0005) {
                event.setFOV(event.getFOV() * mult);
            }
        }
    }

    private void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getEntity() == mc.player && ThirdCamController.shouldHideLocalPlayer()) {
            event.setCanceled(true);
        }
    }

    private void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ThirdCamController.resetState();
    }
}
