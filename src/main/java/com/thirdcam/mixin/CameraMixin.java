package com.thirdcam.mixin;

import com.thirdcam.client.ThirdCamController;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Camera.class, priority = 900)
public abstract class CameraMixin {

    @Shadow
    private float eyeHeight;

    @Shadow
    private float eyeHeightOld;

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Inject(method = "setup", at = @At("TAIL"))
    private void thirdcam$applyCamera(
            BlockGetter level,
            Entity entity,
            boolean detached,
            boolean thirdPersonReverse,
            float partialTick,
            CallbackInfo ci
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (detached && !thirdPersonReverse && ThirdCamController.isThirdCamActive(mc)) {
            Vec3 baseEyePos = new Vec3(
                    Mth.lerp((double) partialTick, entity.xo, entity.getX()),
                    Mth.lerp((double) partialTick, entity.yo, entity.getY()) + (double) Mth.lerp(partialTick, this.eyeHeightOld, this.eyeHeight),
                    Mth.lerp((double) partialTick, entity.zo, entity.getZ())
            );
            Camera self = (Camera) (Object) this;
            Vec3 thirdCamPos = ThirdCamController.computeCameraPosition(self, level, entity, baseEyePos, partialTick);
            this.setPosition(thirdCamPos);
            ThirdCamController.updatePlayerAimFromCamera(mc, self, partialTick);
        } else {
            ThirdCamController.markInactive();
        }
    }
}
