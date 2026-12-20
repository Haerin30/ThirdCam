package com.thirdcam.client.gui;

import com.thirdcam.client.ThirdCamController;
import com.thirdcam.config.ThirdCamConfig;
import com.thirdcam.config.ThirdCamConfig.CameraPreset;
import com.thirdcam.config.ThirdCamConfig.CursorStyle;
import com.thirdcam.config.ThirdCamConfig.ShoulderSide;
import com.thirdcam.config.ThirdCamConfig.TargetingMode;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Custom ThirdCam configuration screen featuring category tabs, scrollable option lists,
 * and smooth horizontal slider bars (including live Camera Distance adjustment).
 */
public class ThirdCamSettingsScreen extends Screen {

    private enum Tab {
        CAMERA("thirdcam.gui.tab.camera"),
        PHYSICS("thirdcam.gui.tab.physics"),
        CURSOR("thirdcam.gui.tab.cursor");

        private final String translationKey;

        Tab(String translationKey) {
            this.translationKey = translationKey;
        }

        Component getLabel() {
            return Component.translatable(translationKey);
        }
    }

    private static final int HEADER_HEIGHT = 56;
    private static final int FOOTER_HEIGHT = 36;
    private static final int ROW_WIDTH = 310;
    private static final int ROW_HEIGHT = 25;

    @Nullable
    private final Screen parent;
    private Tab activeTab = Tab.CAMERA;
    private SettingsList settingsList;
    private HorizontalSlider activeDistanceSlider;

    public ThirdCamSettingsScreen(@Nullable Screen parent) {
        super(Component.translatable("thirdcam.gui.title"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        // When opened directly in-game via hotkey (parent == null), keep the world live
        // so dragging sliders like Camera Distance updates the view in real time.
        return this.parent != null;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        this.activeDistanceSlider = null;

        // Category tab buttons across the top
        int tabWidth = 98;
        int tabGap = 6;
        int totalTabWidth = tabWidth * Tab.values().length + tabGap * (Tab.values().length - 1);
        int tabStartX = (this.width - totalTabWidth) / 2;
        int tabY = 28;

        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            Tab tab = tabs[i];
            int x = tabStartX + i * (tabWidth + tabGap);
            Component label = tab == activeTab
                    ? tab.getLabel().copy().withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
                    : tab.getLabel();
            Button tabBtn = Button.builder(label, btn -> {
                if (this.activeTab != tab) {
                    this.activeTab = tab;
                    this.rebuildList();
                }
            }).bounds(x, tabY, tabWidth, 20).build();
            tabBtn.active = (tab != activeTab);
            this.addRenderableWidget(tabBtn);
        }

        // Scrollable settings list in the center
        int listHeight = Math.max(60, this.height - HEADER_HEIGHT - FOOTER_HEIGHT);
        this.settingsList = new SettingsList(this.minecraft, this.width, listHeight, HEADER_HEIGHT, ROW_HEIGHT);
        populateList(this.settingsList);
        this.addRenderableWidget(this.settingsList);

        // Footer buttons: Reset Defaults + Done
        int footerY = this.height - 28;
        int btnWidth = 148;
        int center = this.width / 2;

        this.addRenderableWidget(Button.builder(
                Component.translatable("thirdcam.gui.reset"),
                btn -> resetToDefaults()
        ).bounds(center - btnWidth - 6, footerY, btnWidth, 20).build());

        this.addRenderableWidget(Button.builder(
                CommonComponents.GUI_DONE,
                btn -> this.onClose()
        ).bounds(center + 6, footerY, btnWidth, 20).build());
    }

    private void rebuildList() {
        double scroll = this.settingsList != null ? this.settingsList.getScrollAmount() : 0.0;
        this.init();
        if (this.settingsList != null) {
            this.settingsList.setScrollAmount(0.0);
        }
        // Suppress unused warning while keeping clean tab reset behavior
        if (scroll < 0) {
            this.settingsList.setScrollAmount(0.0);
        }
    }

    private void populateList(SettingsList list) {
        if (!ThirdCamConfig.SPEC.isLoaded()) {
            return;
        }

        switch (this.activeTab) {
            case CAMERA -> populateCameraTab(list);
            case PHYSICS -> populatePhysicsTab(list);
            case CURSOR -> populateCursorTab(list);
        }
    }

    private void populateCameraTab(SettingsList list) {
        list.addSectionHeader(Component.translatable("thirdcam.gui.section.camera_main"));

        // Row 1: Enable toggle + Shoulder Side toggle
        CycleButton<Boolean> enableBtn = CycleButton.onOffBuilder(ThirdCamController.isRuntimeEnabled())
                .create(0, 0, 150, 20, Component.translatable("thirdcam.gui.enabled"),
                        (btn, value) -> ThirdCamController.setRuntimeEnabled(value));

        CycleButton<ShoulderSide> shoulderBtn = CycleButton.<ShoulderSide>builder(side ->
                        Component.translatable(side == ShoulderSide.RIGHT ? "thirdcam.shoulder.right" : "thirdcam.shoulder.left"))
                .withValues(ShoulderSide.values())
                .withInitialValue(ThirdCamController.getCurrentShoulder())
                .create(0, 0, 150, 20, Component.translatable("thirdcam.gui.shoulder"),
                        (btn, value) -> ThirdCamController.setCurrentShoulder(value));
        list.addPairRow(enableBtn, shoulderBtn);

        // Row 2: Active Distance Preset switcher
        CycleButton<CameraPreset> presetBtn = CycleButton.<CameraPreset>builder(preset ->
                        Component.translatable(preset.getTranslationKey()))
                .withValues(CameraPreset.values())
                .withInitialValue(ThirdCamController.getCurrentPreset())
                .create(0, 0, ROW_WIDTH, 20, Component.translatable("thirdcam.gui.preset"),
                        (btn, value) -> {
                            ThirdCamController.setCurrentPreset(value);
                            if (this.activeDistanceSlider != null) {
                                this.activeDistanceSlider.setExternalValue(ThirdCamController.getActivePresetDistance());
                            }
                        });
        list.addFullRow(presetBtn);

        // Row 3: Primary live Camera Distance horizontal slider
        this.activeDistanceSlider = new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                1.2, 16.0, 0.05,
                ThirdCamController.getActivePresetDistance(),
                val -> Component.translatable("thirdcam.gui.camera_distance", formatDecimal(val)),
                ThirdCamController::setActivePresetDistance
        );
        list.addFullRow(this.activeDistanceSlider);

        // Row 4: Shoulder Offset horizontal slider
        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                0.0, 2.5, 0.02,
                ThirdCamConfig.SHOULDER_OFFSET.get(),
                val -> Component.translatable("thirdcam.gui.shoulder_offset", formatDecimal(val)),
                ThirdCamConfig.SHOULDER_OFFSET::set
        ));

        // Row 5: Camera Height horizontal slider
        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                -1.0, 2.0, 0.02,
                ThirdCamConfig.HEIGHT_OFFSET.get(),
                val -> Component.translatable("thirdcam.gui.height_offset", formatDecimal(val)),
                ThirdCamConfig.HEIGHT_OFFSET::set
        ));

        // Row 6: Sneak Height Drop slider
        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                0.0, 1.0, 0.02,
                ThirdCamConfig.CROUCH_HEIGHT_DROP.get(),
                val -> Component.translatable("thirdcam.gui.crouch_drop", formatDecimal(val)),
                ThirdCamConfig.CROUCH_HEIGHT_DROP::set
        ));

        list.addSectionHeader(Component.translatable("thirdcam.gui.section.presets"));

        // Individual preset distance sliders
        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                1.2, 10.0, 0.05,
                ThirdCamConfig.CLOSE_DISTANCE.get(),
                val -> Component.translatable("thirdcam.gui.close_distance", formatDecimal(val)),
                val -> {
                    ThirdCamConfig.CLOSE_DISTANCE.set(val);
                    if (ThirdCamController.getCurrentPreset() == CameraPreset.CLOSE && this.activeDistanceSlider != null) {
                        this.activeDistanceSlider.setExternalValue(val);
                    }
                }
        ));

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                1.2, 12.0, 0.05,
                ThirdCamConfig.MEDIUM_DISTANCE.get(),
                val -> Component.translatable("thirdcam.gui.medium_distance", formatDecimal(val)),
                val -> {
                    ThirdCamConfig.MEDIUM_DISTANCE.set(val);
                    if (ThirdCamController.getCurrentPreset() == CameraPreset.MEDIUM && this.activeDistanceSlider != null) {
                        this.activeDistanceSlider.setExternalValue(val);
                    }
                }
        ));

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                1.5, 16.0, 0.05,
                ThirdCamConfig.FAR_DISTANCE.get(),
                val -> Component.translatable("thirdcam.gui.far_distance", formatDecimal(val)),
                val -> {
                    ThirdCamConfig.FAR_DISTANCE.set(val);
                    if (ThirdCamController.getCurrentPreset() == CameraPreset.FAR && this.activeDistanceSlider != null) {
                        this.activeDistanceSlider.setExternalValue(val);
                    }
                }
        ));

        list.addSectionHeader(Component.translatable("thirdcam.gui.section.gui_zoom"));

        CycleButton<Boolean> guiZoomBtn = CycleButton.onOffBuilder(ThirdCamConfig.GUI_ZOOM_ENABLED.get())
                .create(0, 0, ROW_WIDTH, 20, Component.translatable("thirdcam.gui.gui_zoom_enabled"),
                        (btn, value) -> ThirdCamConfig.GUI_ZOOM_ENABLED.set(value));
        list.addFullRow(guiZoomBtn);

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                0.0, 3.0, 0.05,
                ThirdCamConfig.GUI_ZOOM_FORWARD.get(),
                val -> Component.translatable("thirdcam.gui.gui_zoom_forward", formatDecimal(val)),
                ThirdCamConfig.GUI_ZOOM_FORWARD::set
        ));

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                0.55, 1.0, 0.01,
                ThirdCamConfig.GUI_ZOOM_FOV_MULTIPLIER.get(),
                val -> Component.translatable("thirdcam.gui.gui_zoom_fov", Math.round(val * 100.0) + "%"),
                ThirdCamConfig.GUI_ZOOM_FOV_MULTIPLIER::set
        ));
    }

    private void populatePhysicsTab(SettingsList list) {
        list.addSectionHeader(Component.translatable("thirdcam.gui.section.smoothing"));

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                2.0, 45.0, 0.5,
                ThirdCamConfig.POSITION_SMOOTHING.get(),
                val -> Component.translatable("thirdcam.gui.position_smoothing", formatOneDecimal(val)),
                ThirdCamConfig.POSITION_SMOOTHING::set
        ));

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                2.0, 45.0, 0.5,
                ThirdCamConfig.VERTICAL_SMOOTHING.get(),
                val -> Component.translatable("thirdcam.gui.vertical_smoothing", formatOneDecimal(val)),
                ThirdCamConfig.VERTICAL_SMOOTHING::set
        ));

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                0.0, 4.0, 0.05,
                ThirdCamConfig.MAX_LAG_DISTANCE.get(),
                val -> Component.translatable("thirdcam.gui.max_lag", formatDecimal(val)),
                ThirdCamConfig.MAX_LAG_DISTANCE::set
        ));

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                1.0, 30.0, 0.5,
                ThirdCamConfig.TRANSITION_SMOOTHING.get(),
                val -> Component.translatable("thirdcam.gui.transition_smoothing", formatOneDecimal(val)),
                ThirdCamConfig.TRANSITION_SMOOTHING::set
        ));

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                0.0, 6.0, 0.1,
                ThirdCamConfig.STRAFE_ROLL_AMOUNT.get(),
                val -> Component.translatable("thirdcam.gui.strafe_roll", formatOneDecimal(val)),
                ThirdCamConfig.STRAFE_ROLL_AMOUNT::set
        ));

        list.addSectionHeader(Component.translatable("thirdcam.gui.section.dynamic"));

        CycleButton<Boolean> aimZoomBtn = CycleButton.onOffBuilder(ThirdCamConfig.AIM_ZOOM_ENABLED.get())
                .create(0, 0, 150, 20, Component.translatable("thirdcam.gui.aim_zoom"),
                        (btn, value) -> ThirdCamConfig.AIM_ZOOM_ENABLED.set(value));

        CycleButton<Boolean> vehicleCenterBtn = CycleButton.onOffBuilder(ThirdCamConfig.CENTER_CAMERA_IN_VEHICLES.get())
                .create(0, 0, 150, 20, Component.translatable("thirdcam.gui.center_vehicles"),
                        (btn, value) -> ThirdCamConfig.CENTER_CAMERA_IN_VEHICLES.set(value));
        list.addPairRow(aimZoomBtn, vehicleCenterBtn);

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                1.0, 5.0, 0.05,
                ThirdCamConfig.AIM_DISTANCE.get(),
                val -> Component.translatable("thirdcam.gui.aim_distance", formatDecimal(val)),
                ThirdCamConfig.AIM_DISTANCE::set
        ));

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                0.0, 2.0, 0.02,
                ThirdCamConfig.AIM_SHOULDER_OFFSET.get(),
                val -> Component.translatable("thirdcam.gui.aim_shoulder", formatDecimal(val)),
                ThirdCamConfig.AIM_SHOULDER_OFFSET::set
        ));

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                0.5, 1.0, 0.01,
                ThirdCamConfig.AIM_FOV_MULTIPLIER.get(),
                val -> Component.translatable("thirdcam.gui.aim_fov", Math.round(val * 100.0) + "%"),
                ThirdCamConfig.AIM_FOV_MULTIPLIER::set
        ));

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                0.0, 3.0, 0.05,
                ThirdCamConfig.SPRINT_PULLBACK.get(),
                val -> Component.translatable("thirdcam.gui.sprint_pullback", formatDecimal(val)),
                ThirdCamConfig.SPRINT_PULLBACK::set
        ));

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                0.0, 6.0, 0.05,
                ThirdCamConfig.VEHICLE_EXTRA_DISTANCE.get(),
                val -> Component.translatable("thirdcam.gui.vehicle_distance", formatDecimal(val)),
                ThirdCamConfig.VEHICLE_EXTRA_DISTANCE::set
        ));

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                0.0, 3.0, 0.05,
                ThirdCamConfig.VEHICLE_EXTRA_HEIGHT.get(),
                val -> Component.translatable("thirdcam.gui.vehicle_height", formatDecimal(val)),
                ThirdCamConfig.VEHICLE_EXTRA_HEIGHT::set
        ));
    }

    private void populateCursorTab(SettingsList list) {
        list.addSectionHeader(Component.translatable("thirdcam.gui.section.cursor"));

        CycleButton<Boolean> cursorEnabledBtn = CycleButton.onOffBuilder(ThirdCamConfig.CURSOR_ENABLED.get())
                .create(0, 0, 150, 20, Component.translatable("thirdcam.gui.cursor_enabled"),
                        (btn, value) -> ThirdCamConfig.CURSOR_ENABLED.set(value));

        CycleButton<CursorStyle> styleBtn = CycleButton.<CursorStyle>builder(this::formatCursorStyle)
                .withValues(CursorStyle.values())
                .withInitialValue(ThirdCamConfig.CURSOR_STYLE.get())
                .create(0, 0, 150, 20, Component.translatable("thirdcam.gui.cursor_style"),
                        (btn, value) -> ThirdCamConfig.CURSOR_STYLE.set(value));
        list.addPairRow(cursorEnabledBtn, styleBtn);

        list.addFullRow(new HorizontalSlider(
                0, 0, ROW_WIDTH, 20,
                0.1, 1.0, 0.05,
                ThirdCamConfig.CURSOR_OPACITY.get(),
                val -> Component.translatable("thirdcam.gui.cursor_opacity", Math.round(val * 100.0) + "%"),
                ThirdCamConfig.CURSOR_OPACITY::set
        ));

        CycleButton<Boolean> targetHighlightBtn = CycleButton.onOffBuilder(ThirdCamConfig.CURSOR_TARGET_HIGHLIGHT.get())
                .create(0, 0, 150, 20, Component.translatable("thirdcam.gui.target_highlight"),
                        (btn, value) -> ThirdCamConfig.CURSOR_TARGET_HIGHLIGHT.set(value));

        CycleButton<Boolean> aimTicksBtn = CycleButton.onOffBuilder(ThirdCamConfig.CURSOR_SHOW_AIM_TICKS.get())
                .create(0, 0, 150, 20, Component.translatable("thirdcam.gui.aim_ticks"),
                        (btn, value) -> ThirdCamConfig.CURSOR_SHOW_AIM_TICKS.set(value));
        list.addPairRow(targetHighlightBtn, aimTicksBtn);

        CycleButton<Boolean> attackIndBtn = CycleButton.onOffBuilder(ThirdCamConfig.CURSOR_SHOW_ATTACK_INDICATOR.get())
                .create(0, 0, ROW_WIDTH, 20, Component.translatable("thirdcam.gui.attack_indicator"),
                        (btn, value) -> ThirdCamConfig.CURSOR_SHOW_ATTACK_INDICATOR.set(value));
        list.addFullRow(attackIndBtn);

        list.addSectionHeader(Component.translatable("thirdcam.gui.section.targeting"));

        CycleButton<TargetingMode> targetingBtn = CycleButton.<TargetingMode>builder(mode ->
                        Component.translatable(mode == TargetingMode.CAMERA_TRACE
                                ? "thirdcam.gui.targeting.camera"
                                : "thirdcam.gui.targeting.vanilla"))
                .withValues(TargetingMode.values())
                .withInitialValue(ThirdCamConfig.TARGETING_MODE.get())
                .create(0, 0, ROW_WIDTH, 20, Component.translatable("thirdcam.gui.targeting_mode"),
                        (btn, value) -> ThirdCamConfig.TARGETING_MODE.set(value));
        list.addFullRow(targetingBtn);

        CycleButton<Boolean> aimConvBtn = CycleButton.onOffBuilder(ThirdCamConfig.AIM_CONVERGENCE.get())
                .create(0, 0, ROW_WIDTH, 20, Component.translatable("thirdcam.gui.aim_convergence"),
                        (btn, value) -> {
                            ThirdCamConfig.AIM_CONVERGENCE.set(value);
                            if (!value) {
                                ThirdCamController.resetState();
                            }
                        });
        list.addFullRow(aimConvBtn);

        CycleButton<Boolean> hideCloseBtn = CycleButton.onOffBuilder(ThirdCamConfig.HIDE_PLAYER_WHEN_CLOSE.get())
                .create(0, 0, 150, 20, Component.translatable("thirdcam.gui.hide_close"),
                        (btn, value) -> ThirdCamConfig.HIDE_PLAYER_WHEN_CLOSE.set(value));

        CycleButton<Boolean> hintsBtn = CycleButton.onOffBuilder(ThirdCamConfig.SHOW_ACTION_BAR_HINTS.get())
                .create(0, 0, 150, 20, Component.translatable("thirdcam.gui.hints"),
                        (btn, value) -> ThirdCamConfig.SHOW_ACTION_BAR_HINTS.set(value));
        list.addPairRow(hideCloseBtn, hintsBtn);
    }

    private Component formatCursorStyle(CursorStyle style) {
        return switch (style) {
            case GTA_DOT -> Component.translatable("thirdcam.cursor_style.gta_dot");
            case GTA_CROSS -> Component.translatable("thirdcam.cursor_style.gta_cross");
            case DOT_ONLY -> Component.translatable("thirdcam.cursor_style.dot_only");
            case VANILLA -> Component.translatable("thirdcam.cursor_style.vanilla");
        };
    }

    private void resetToDefaults() {
        if (!ThirdCamConfig.SPEC.isLoaded()) {
            return;
        }
        ThirdCamConfig.ENABLED.set(true);
        ThirdCamConfig.DEFAULT_PRESET.set(CameraPreset.MEDIUM);
        ThirdCamConfig.DEFAULT_SHOULDER.set(ShoulderSide.RIGHT);
        ThirdCamConfig.SHOW_ACTION_BAR_HINTS.set(true);

        ThirdCamConfig.CLOSE_DISTANCE.set(2.65);
        ThirdCamConfig.MEDIUM_DISTANCE.set(3.85);
        ThirdCamConfig.FAR_DISTANCE.set(5.4);
        ThirdCamConfig.SHOULDER_OFFSET.set(0.72);
        ThirdCamConfig.HEIGHT_OFFSET.set(0.32);
        ThirdCamConfig.CROUCH_HEIGHT_DROP.set(0.14);

        ThirdCamConfig.POSITION_SMOOTHING.set(14.0);
        ThirdCamConfig.VERTICAL_SMOOTHING.set(12.0);
        ThirdCamConfig.MAX_LAG_DISTANCE.set(1.25);
        ThirdCamConfig.TRANSITION_SMOOTHING.set(10.0);
        ThirdCamConfig.STRAFE_ROLL_AMOUNT.set(1.25);

        ThirdCamConfig.AIM_ZOOM_ENABLED.set(true);
        ThirdCamConfig.AIM_DISTANCE.set(1.85);
        ThirdCamConfig.AIM_SHOULDER_OFFSET.set(0.62);
        ThirdCamConfig.AIM_FOV_MULTIPLIER.set(0.86);
        ThirdCamConfig.SPRINT_PULLBACK.set(0.55);
        ThirdCamConfig.VEHICLE_EXTRA_DISTANCE.set(1.55);
        ThirdCamConfig.VEHICLE_EXTRA_HEIGHT.set(0.45);
        ThirdCamConfig.CENTER_CAMERA_IN_VEHICLES.set(true);
        ThirdCamConfig.GUI_ZOOM_ENABLED.set(true);
        ThirdCamConfig.GUI_ZOOM_FORWARD.set(1.2);
        ThirdCamConfig.GUI_ZOOM_FOV_MULTIPLIER.set(0.88);

        ThirdCamConfig.TARGETING_MODE.set(TargetingMode.CAMERA_TRACE);
        ThirdCamConfig.AIM_CONVERGENCE.set(true);
        ThirdCamConfig.HIDE_PLAYER_WHEN_CLOSE.set(true);

        ThirdCamConfig.CURSOR_ENABLED.set(true);
        ThirdCamConfig.CURSOR_STYLE.set(CursorStyle.GTA_DOT);
        ThirdCamConfig.CURSOR_TARGET_HIGHLIGHT.set(true);
        ThirdCamConfig.CURSOR_SHOW_AIM_TICKS.set(true);
        ThirdCamConfig.CURSOR_SHOW_ATTACK_INDICATOR.set(true);
        ThirdCamConfig.CURSOR_OPACITY.set(0.95);

        ThirdCamConfig.SPEC.save();
        ThirdCamController.syncFromConfig();
        this.init();
    }

    @Override
    protected void renderBlurredBackground(float partialTick) {
        // Keep the world crisp and unblurred when opened in-game via hotkey for live camera preview
        if (this.parent != null) {
            super.renderBlurredBackground(partialTick);
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, 10, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        if (ThirdCamConfig.SPEC.isLoaded()) {
            ThirdCamConfig.SPEC.save();
        }
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    private static String formatDecimal(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String formatOneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    /**
     * Smooth horizontal slider bar backed by Minecraft's native AbstractSliderButton.
     */
    private static final class HorizontalSlider extends AbstractSliderButton {

        private final double min;
        private final double max;
        private final double step;
        private final DoubleFunction<Component> labelFormatter;
        private final DoubleConsumer onValueChanged;

        HorizontalSlider(
                int x,
                int y,
                int width,
                int height,
                double min,
                double max,
                double step,
                double initialValue,
                DoubleFunction<Component> labelFormatter,
                DoubleConsumer onValueChanged
        ) {
            super(x, y, width, height, CommonComponents.EMPTY, normalize(initialValue, min, max));
            this.min = min;
            this.max = max;
            this.step = step;
            this.labelFormatter = labelFormatter;
            this.onValueChanged = onValueChanged;
            this.updateMessage();
        }

        void setExternalValue(double newValue) {
            this.value = normalize(newValue, this.min, this.max);
            this.updateMessage();
        }

        private double denormalize() {
            double raw = Mth.lerp(this.value, this.min, this.max);
            if (this.step > 0.0) {
                raw = Math.round(raw / this.step) * this.step;
            }
            return Mth.clamp(raw, this.min, this.max);
        }

        private static double normalize(double val, double min, double max) {
            if (max <= min) {
                return 0.0;
            }
            return Mth.clamp((val - min) / (max - min), 0.0, 1.0);
        }

        @Override
        protected void updateMessage() {
            this.setMessage(this.labelFormatter.apply(denormalize()));
        }

        @Override
        protected void applyValue() {
            this.onValueChanged.accept(denormalize());
        }
    }

    /**
     * Scrollable settings container supporting section headers, full-width horizontal sliders,
     * and two-column toggle pairs.
     */
    private final class SettingsList extends ContainerObjectSelectionList<SettingsEntry> {

        SettingsList(Minecraft minecraft, int width, int height, int y, int itemHeight) {
            super(minecraft, width, height, y, itemHeight);
        }

        @Override
        public int getRowWidth() {
            return ROW_WIDTH;
        }

        @Override
        protected int getScrollbarPosition() {
            return this.width / 2 + ROW_WIDTH / 2 + 12;
        }

        void addSectionHeader(Component title) {
            this.addEntry(new HeaderEntry(title));
        }

        void addFullRow(AbstractWidget widget) {
            this.addEntry(new SingleWidgetEntry(widget));
        }

        void addPairRow(AbstractWidget left, AbstractWidget right) {
            this.addEntry(new PairWidgetEntry(left, right));
        }
    }

    private abstract static class SettingsEntry extends ContainerObjectSelectionList.Entry<SettingsEntry> {
    }

    private final class HeaderEntry extends SettingsEntry {

        private final Component label;

        HeaderEntry(Component label) {
            this.label = label.copy().withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        }

        @Override
        public void render(
                GuiGraphics guiGraphics,
                int index,
                int top,
                int left,
                int width,
                int height,
                int mouseX,
                int mouseY,
                boolean hovering,
                float partialTick
        ) {
            guiGraphics.drawCenteredString(ThirdCamSettingsScreen.this.font, this.label, left + width / 2, top + 8, 0xFFFFFF);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of();
        }
    }

    private static final class SingleWidgetEntry extends SettingsEntry {

        private final AbstractWidget widget;

        SingleWidgetEntry(AbstractWidget widget) {
            this.widget = widget;
        }

        @Override
        public void render(
                GuiGraphics guiGraphics,
                int index,
                int top,
                int left,
                int width,
                int height,
                int mouseX,
                int mouseY,
                boolean hovering,
                float partialTick
        ) {
            this.widget.setX(left);
            this.widget.setY(top + 2);
            this.widget.setWidth(width);
            this.widget.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(this.widget);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(this.widget);
        }
    }

    private static final class PairWidgetEntry extends SettingsEntry {

        private static final int GAP = 10;
        private final AbstractWidget leftWidget;
        private final AbstractWidget rightWidget;

        PairWidgetEntry(AbstractWidget leftWidget, AbstractWidget rightWidget) {
            this.leftWidget = leftWidget;
            this.rightWidget = rightWidget;
        }

        @Override
        public void render(
                GuiGraphics guiGraphics,
                int index,
                int top,
                int left,
                int width,
                int height,
                int mouseX,
                int mouseY,
                boolean hovering,
                float partialTick
        ) {
            int halfWidth = (width - GAP) / 2;
            this.leftWidget.setX(left);
            this.leftWidget.setY(top + 2);
            this.leftWidget.setWidth(halfWidth);
            this.leftWidget.render(guiGraphics, mouseX, mouseY, partialTick);

            this.rightWidget.setX(left + halfWidth + GAP);
            this.rightWidget.setY(top + 2);
            this.rightWidget.setWidth(width - halfWidth - GAP);
            this.rightWidget.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(this.leftWidget, this.rightWidget);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(this.leftWidget, this.rightWidget);
        }
    }
}
