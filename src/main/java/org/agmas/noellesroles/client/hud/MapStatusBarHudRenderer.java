package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StaminaRenderer;
import io.wifi.starrailexpress.client.hud.TrainBottomHudLayout;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole;

public final class MapStatusBarHudRenderer {
    private static final ResourceLocation WARMTH_ICON = Noellesroles.id("stamina/warmth_icon");
    private static final ResourceLocation THIRST_ICON = Noellesroles.id("stamina/thirst_icon");
    private static final ResourceLocation HUNGER_ICON = ResourceLocation.fromNamespaceAndPath("minecraft",
            "hud/food_full");


    /** 低于此比例触发屏幕边框效果 */
    private static final float LOW_THRESHOLD = 0.35f;
    private static final float LOW_THRESHOLD_1 = 0.3f;
    private static final float LOW_THRESHOLD_2 = 0.25f;
    private static final float LOW_THRESHOLD_3 = 0.2f;
    private static final float LOW_THRESHOLD_4 = 0.15f;
    private static final float LOW_THRESHOLD_5 = 0.1f;
    /** 边框颜色：口渴=蓝色、保暖=雪色、饥饿=棕色 */
    private static final int THIRST_EDGE_COLOR = 0xFF4488FF;
    private static final int WARMTH_EDGE_COLOR = 0xFFFFFAFA;
    private static final int HUNGER_EDGE_COLOR = 0xFFC89632;
    private static long lastWarnedTime = 0;

    private MapStatusBarHudRenderer() {
    }

    public static boolean isVisible() {
        return visibleType(Minecraft.getInstance()) != MapStatusBarType.NONE;
    }

    private static MapStatusBarType visibleType(Minecraft client) {
        if (client.player == null || client.level == null || client.options.hideGui
                || !SREClient.isPlayerAliveAndInSurvival()) {
            return MapStatusBarType.NONE;
        }
        var game = SREGameWorldComponent.KEY.get(client.level);
        if (game == null || !game.isRunning()) {
            return MapStatusBarType.NONE;
        }
        if (RouletteDevilRole.isDevil(client.player)) {
            return MapStatusBarType.NONE;
        }
        MapStatusBarType synced = MapStatusBarClientState.type();
        if (synced != null && synced != MapStatusBarType.NONE) {
            return synced;
        }
        AreasWorldComponent areas = SREClient.areaComponent;
        MapStatusBarType cached = areas == null ? null : areas.areasSettings.mapStatusBar;
        return cached == null ? MapStatusBarType.NONE : cached;
    }

    public static void render(GuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        MapStatusBarType type = visibleType(client);
        if (type == MapStatusBarType.NONE) {
            return;
        }

        float value = (float) MapStatusBarClientState.value() / MapStatusBarClientState.maxValue();

        // 低于35%时触发屏幕边框效果
        if (value < LOW_THRESHOLD) {
            int warnGap = 20; // 1s = 20tick
            float intensity = 0.5f;
            if (value < LOW_THRESHOLD_5) {
                warnGap = 5;
                intensity = 1f;
            } else if (value < LOW_THRESHOLD_4) {
                warnGap = 10;
                intensity = 0.9f;
            } else if (value < LOW_THRESHOLD_3) {
                warnGap = 20;
                intensity = 0.8f;
            } else if (value < LOW_THRESHOLD_2) {
                warnGap = 30;
                intensity = 0.7f;
            } else if (value < LOW_THRESHOLD_1) {
                warnGap = 40;
                intensity = 0.6f;
            }
            long nowTime = client.level.getGameTime();
            if (lastWarnedTime <= 0 || nowTime - lastWarnedTime >= warnGap) {
                int edgeColor = switch (type) {
                    case WARMTH -> WARMTH_EDGE_COLOR;
                    case THIRST -> THIRST_EDGE_COLOR;
                    case HUNGER -> HUNGER_EDGE_COLOR;
                    default -> 0xFFFFFFFF;
                };
                StaminaRenderer.triggerScreenEdgeEffect(edgeColor, 100, intensity);
                lastWarnedTime = nowTime;
            }
        } else {
            lastWarnedTime = 0;
        }

        int slot = TrainBottomHudLayout.statusBarSlot();
        int barX = graphics.guiWidth() / 2 - TrainBottomHudLayout.BAR_WIDTH / 2;
        int barY = TrainBottomHudLayout.barY(graphics, slot);
        if (TrainBottomHudLayout.showBarIcons()) {
            graphics.blitSprite(icon(type), TrainBottomHudLayout.barIconX(graphics),
                    TrainBottomHudLayout.barIconY(graphics, slot),
                    TrainBottomHudLayout.BAR_ICON_SIZE, TrainBottomHudLayout.BAR_ICON_SIZE);
        }

        // 绘制背景条
        graphics.fill(barX, barY, barX + TrainBottomHudLayout.BAR_WIDTH, barY + TrainBottomHudLayout.BAR_HEIGHT, 0x66000000);

        // 绘制填充条
        int fillWidth = Math.round(TrainBottomHudLayout.BAR_WIDTH * value);
        if (fillWidth > 0) {
            graphics.fill(barX, barY, barX + fillWidth, barY + TrainBottomHudLayout.BAR_HEIGHT, color(type, value));
        }
    }

    private static ResourceLocation icon(MapStatusBarType type) {
        return switch (type) {
            case WARMTH -> WARMTH_ICON;
            case THIRST -> THIRST_ICON;
            case HUNGER -> HUNGER_ICON;
            default -> HUNGER_ICON;
        };
    }

    private static int color(MapStatusBarType type, float value) {
        if (value < 0.2f) {
            return 0xFFDD3333; // 红色 (低于1/5)
        }
        return switch (type) {
            case WARMTH -> 0xFFFF8830; // 橙色
            case THIRST -> 0xFF4488FF; // 蓝色
            case HUNGER -> 0xFFC89632; // 棕黄色
            default -> 0xFFFFFFFF;
        };
    }
}
