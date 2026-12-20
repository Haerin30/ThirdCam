package com.thirdcam.mixin;

import com.thirdcam.client.ThirdCamController;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Post-setup camera hook running at priority 1100 (after Spatial GUI / Diegesis at 1000).
 * Smoothly moves the camera closer along its forward look axis when an inventory/container
 * screen is open so 3D Spatial GUI panels are larger and much easier to read while preserving
 * exact 3D mouse raycasting.
 */
@Mixin(value = Camera.class, priority = 1100)
public abstract class CameraPostMixin {

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Inject(method = "setup", at = @At("TAIL"))
    private void thirdcam$applyGuiZoom(
            BlockGetter level,
            Entity entity,
            boolean detached,
            boolean thirdPersonReverse,
            float partialTick,
            CallbackInfo ci
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (detached && !thirdPersonReverse && ThirdCamController.isThirdCamActive(mc)) {
            Camera self = (Camera) (Object) this;
            Vec3 adjusted = ThirdCamController.computeGuiZoomPosition(self, level, entity, mc);
            if (adjusted != null) {
                this.setPosition(adjusted);
            }
        }
    }
}
