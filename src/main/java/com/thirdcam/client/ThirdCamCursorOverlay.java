package com.thirdcam.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.thirdcam.config.ThirdCamConfig;
import com.thirdcam.config.ThirdCamConfig.CursorStyle;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Renders ThirdCam's center screen cursor/reticle in third-person view.
 * Vanilla Minecraft hides the crosshair outside first person; this layer draws a crisp
 * GTA-style dot/crosshair (or vanilla crosshair) with optional entity-target tinting,
 * dynamic aim ticks, and attack cooldown indicator.
 */
public final class ThirdCamCursorOverlay {

    private static final ResourceLocation CROSSHAIR_SPRITE =
            ResourceLocation.withDefaultNamespace("hud/crosshair");
    private static final ResourceLocation ATTACK_INDICATOR_FULL_SPRITE =
            ResourceLocation.withDefaultNamespace("hud/crosshair_attack_indicator_full");
    private static final ResourceLocation ATTACK_INDICATOR_BG_SPRITE =
            ResourceLocation.withDefaultNamespace("hud/crosshair_attack_indicator_background");
    private static final ResourceLocation ATTACK_INDICATOR_PROGRESS_SPRITE =
            ResourceLocation.withDefaultNamespace("hud/crosshair_attack_indicator_progress");

    private static final int COLOR_WHITE_RGB = 0xFFFFFF;
    private static final int COLOR_TARGET_RED_RGB = 0xFF4B4B;
    private static final int COLOR_OUTLINE_RGB = 0x000000;

    private ThirdCamCursorOverlay() {
    }

    public static void render(GuiGraphics guiGraphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (!shouldRenderCursor(mc)) {
            return;
        }

        int centerX = guiGraphics.guiWidth() / 2;
        int centerY = guiGraphics.guiHeight() / 2;

        boolean hasLivingTarget = mc.crosshairPickEntity instanceof LivingEntity living && living.isAlive();
        boolean highlightTarget = hasLivingTarget && ThirdCamConfig.CURSOR_TARGET_HIGHLIGHT.get();
        boolean isAiming = ThirdCamController.isCurrentlyAiming();
        float opacity = (float) Mth.clamp(ThirdCamConfig.CURSOR_OPACITY.get(), 0.1, 1.0);

        CursorStyle style = ThirdCamConfig.CURSOR_STYLE.get();

        RenderSystem.enableBlend();
        switch (style) {
            case GTA_DOT -> renderGtaDot(guiGraphics, centerX, centerY, highlightTarget, isAiming, opacity, true);
            case DOT_ONLY -> renderGtaDot(guiGraphics, centerX, centerY, highlightTarget, false, opacity, false);
            case GTA_CROSS -> renderGtaCross(guiGraphics, centerX, centerY, highlightTarget, isAiming, opacity);
            case VANILLA -> renderVanillaCrosshair(guiGraphics, centerX, centerY, opacity);
        }

        if (ThirdCamConfig.CURSOR_SHOW_ATTACK_INDICATOR.get()) {
            renderAttackIndicator(guiGraphics, mc, centerX, centerY, opacity);
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }

    private static boolean shouldRenderCursor(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) {
            return false;
        }
        if (mc.options.hideGui || mc.screen != null) {
            return false;
        }
        if (!ThirdCamController.isThirdCamActive(mc)) {
            return false;
        }
        if (!ThirdCamConfig.SPEC.isLoaded() || !ThirdCamConfig.CURSOR_ENABLED.get()) {
            return false;
        }
        if (mc.gameMode.getPlayerMode() == GameType.SPECTATOR && !canRenderSpectatorCrosshair(mc)) {
            return false;
        }
        return true;
    }

    private static boolean canRenderSpectatorCrosshair(Minecraft mc) {
        HitResult hit = mc.hitResult;
        if (hit == null) {
            return false;
        }
        if (hit.getType() == HitResult.Type.ENTITY) {
            return ((EntityHitResult) hit).getEntity() instanceof MenuProvider;
        }
        if (hit.getType() == HitResult.Type.BLOCK && mc.level != null) {
            var pos = ((BlockHitResult) hit).getBlockPos();
            return mc.level.getBlockState(pos).getMenuProvider(mc.level, pos) != null;
        }
        return false;
    }

    private static void renderGtaDot(
            GuiGraphics guiGraphics,
            int cx,
            int cy,
            boolean highlightTarget,
            boolean isAiming,
            float opacity,
            boolean allowAimTicks
    ) {
        RenderSystem.defaultBlendFunc();
        int mainColor = withAlpha(highlightTarget ? COLOR_TARGET_RED_RGB : COLOR_WHITE_RGB, opacity);
        int outlineColor = withAlpha(COLOR_OUTLINE_RGB, opacity * 0.72f);

        // Crisp 2x2 center dot with 1px dark outline (4x4 outer, 2x2 inner)
        guiGraphics.fill(cx - 2, cy - 2, cx + 2, cy + 2, outlineColor);
        guiGraphics.fill(cx - 1, cy - 1, cx + 1, cy + 1, mainColor);

        // Subtle GTA V outer aim ticks when aiming
        if (allowAimTicks && isAiming && ThirdCamConfig.CURSOR_SHOW_AIM_TICKS.get()) {
            int gap = 5;
            int len = 3;
            int tickOutline = withAlpha(COLOR_OUTLINE_RGB, opacity * 0.55f);
            int tickColor = withAlpha(highlightTarget ? COLOR_TARGET_RED_RGB : COLOR_WHITE_RGB, opacity * 0.9f);

            // Top tick
            drawOutlinedRect(guiGraphics, cx - 1, cy - gap - len, cx + 1, cy - gap, tickColor, tickOutline);
            // Bottom tick
            drawOutlinedRect(guiGraphics, cx - 1, cy + gap, cx + 1, cy + gap + len, tickColor, tickOutline);
            // Left tick
            drawOutlinedRect(guiGraphics, cx - gap - len, cy - 1, cx - gap, cy + 1, tickColor, tickOutline);
            // Right tick
            drawOutlinedRect(guiGraphics, cx + gap, cy - 1, cx + gap + len, cy + 1, tickColor, tickOutline);
        }
    }

    private static void renderGtaCross(
            GuiGraphics guiGraphics,
            int cx,
            int cy,
            boolean highlightTarget,
            boolean isAiming,
            float opacity
    ) {
        RenderSystem.defaultBlendFunc();
        int mainColor = withAlpha(highlightTarget ? COLOR_TARGET_RED_RGB : COLOR_WHITE_RGB, opacity);
        int outlineColor = withAlpha(COLOR_OUTLINE_RGB, opacity * 0.65f);

        int gap = isAiming ? 2 : 4;
        int len = isAiming ? 4 : 5;

        // Top, bottom, left, right tactical bars
        drawOutlinedRect(guiGraphics, cx, cy - gap - len, cx + 1, cy - gap, mainColor, outlineColor);
        drawOutlinedRect(guiGraphics, cx, cy + gap + 1, cx + 1, cy + gap + 1 + len, mainColor, outlineColor);
        drawOutlinedRect(guiGraphics, cx - gap - len, cy, cx - gap, cy + 1, mainColor, outlineColor);
        drawOutlinedRect(guiGraphics, cx + gap + 1, cy, cx + gap + 1 + len, cy + 1, mainColor, outlineColor);

        // Tiny center pinpoint while aiming
        if (isAiming) {
            guiGraphics.fill(cx, cy, cx + 1, cy + 1, mainColor);
        }
    }

    private static void renderVanillaCrosshair(GuiGraphics guiGraphics, int cx, int cy, float opacity) {
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR,
                GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO
        );
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, opacity);
        guiGraphics.blitSprite(CROSSHAIR_SPRITE, cx - 7, cy - 7, 15, 15);
    }

    private static void renderAttackIndicator(
            GuiGraphics guiGraphics,
            Minecraft mc,
            int cx,
            int cy,
            float opacity
    ) {
        if (mc.player == null || mc.options.attackIndicator().get() != AttackIndicatorStatus.CROSSHAIR) {
            return;
        }

        float attackScale = mc.player.getAttackStrengthScale(0.0F);
        boolean showFullTargetIcon = false;
        if (mc.crosshairPickEntity instanceof LivingEntity living && attackScale >= 1.0F) {
            showFullTargetIcon = mc.player.getCurrentItemAttackStrengthDelay() > 5.0F && living.isAlive();
        }

        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR,
                GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO
        );
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, opacity);

        int x = cx - 8;
        int y = cy + 10;
        if (showFullTargetIcon) {
            guiGraphics.blitSprite(ATTACK_INDICATOR_FULL_SPRITE, x, y, 16, 16);
        } else if (attackScale < 1.0F) {
            int progressWidth = (int) (attackScale * 17.0F);
            guiGraphics.blitSprite(ATTACK_INDICATOR_BG_SPRITE, x, y, 16, 4);
            guiGraphics.blitSprite(ATTACK_INDICATOR_PROGRESS_SPRITE, 16, 4, 0, 0, x, y, progressWidth, 4);
        }
    }

    private static void drawOutlinedRect(
            GuiGraphics guiGraphics,
            int x1,
            int y1,
            int x2,
            int y2,
            int fillColor,
            int outlineColor
    ) {
        guiGraphics.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1, outlineColor);
        guiGraphics.fill(x1, y1, x2, y2, fillColor);
    }

    private static int withAlpha(int rgb, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0f), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
