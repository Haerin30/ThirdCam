package com.thirdcam.mixin;

import com.thirdcam.client.ThirdCamController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Decouples mouse camera turning and WASD movement direction from the player's converged
 * aim rotation while ThirdCam's 3D aim convergence is active, preventing feedback loops
 * and diagonal movement drift.
 */
@Mixin(Entity.class)
public abstract class EntityMixin {

    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void thirdcam$turnDecoupledCamera(double yRot, double xRot, CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer localPlayer) {
            Minecraft mc = Minecraft.getInstance();
            if (localPlayer == mc.player && ThirdCamController.isAimConvergenceActive(mc)) {
                ThirdCamController.turnCamera(localPlayer, yRot, xRot);
                ci.cancel();
            }
        }
    }

    @Redirect(
            method = "moveRelative",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getYRot()F")
    )
    private float thirdcam$moveAlongCameraYaw(Entity self) {
        if (self instanceof LocalPlayer localPlayer) {
            Minecraft mc = Minecraft.getInstance();
            if (localPlayer == mc.player && ThirdCamController.isAimConvergenceActive(mc)) {
                return ThirdCamController.getCameraYaw();
            }
        }
        return self.getYRot();
    }
}
