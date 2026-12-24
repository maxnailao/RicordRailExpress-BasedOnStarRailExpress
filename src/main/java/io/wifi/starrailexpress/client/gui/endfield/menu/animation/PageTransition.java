package io.wifi.starrailexpress.client.gui.endfield.menu.animation;

import io.wifi.starrailexpress.client.gui.lobby.HorologiumTransition;
import io.wifi.starrailexpress.client.gui.lobby.LobbyLiveSyncBus;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 兼容旧 6 个大厅子页调用签名的过场桥接器：已彻底移除旧 CRT 闪屏，
 * 统一委托给 {@link HorologiumTransition}（非联轨独立打开时自动绘制星环过场，联轨会话内交由全局过场避免重绘）。
 */
public final class PageTransition {
    public static final long CRT_TOTAL_MS = 200;
    public static final long RETURN_MS = 165;

    private boolean standaloneStarted;

    public void beginCrt() {
        if (!LobbyLiveSyncBus.isSessionActive()) {
            HorologiumTransition.playIrisReveal(SRETheme.GILT);
            standaloneStarted = true;
        }
    }

    public void beginCrtOnce(Minecraft client) {
        if (!standaloneStarted && !LobbyLiveSyncBus.isSessionActive()) {
            HorologiumTransition.playIrisReveal(SRETheme.GILT);
            standaloneStarted = true;
        }
    }

    public void startReturn(Runnable action) {
        if (!LobbyLiveSyncBus.isSessionActive()) {
            HorologiumTransition.playRailSlide(-1, SRETheme.GILT);
        }
        if (action != null) {
            action.run();
        }
    }

    public boolean returning() {
        return false;
    }

    public boolean crtActive() {
        return false;
    }

    public void render(GuiGraphics graphics, int width, int height) {
        // 大厅联轨会话内由 LobbyQuickRailOverlay 统一绘制 HorologiumTransition；仅独立打开时由此补绘
        if (!LobbyLiveSyncBus.isSessionActive() && HorologiumTransition.isActive()) {
            HorologiumTransition.render(graphics, width, height);
        }
    }
}
