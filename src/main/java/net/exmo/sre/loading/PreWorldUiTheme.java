package net.exmo.sre.loading;

import io.wifi.starrailexpress.SREClientConfig;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

import java.lang.ref.WeakReference;

import static net.exmo.sre.loading.CinemaVectorAssets.*;
import static net.exmo.sre.loading.TrainLoadingPresentation.tint;

public final class PreWorldUiTheme {
    public static final int BUTTON_HOVER = 0xFF3C2A24;
    public static final int PANEL = 0xC7111014;
    private static final long TRANSITION_MS = 240;
    private static final long BACKDROP_EPOCH = Util.getMillis();
    public static final int EDGE = COPPER;
    public static final int GOLD = BRASS;
    public static final int HIGHLIGHT = GILT;
    public static final int TEXT = IVORY;
    public static final int DIM = MUTED;
    public static final int FOCUS = EMBER;
    private static WeakReference<Screen> vanillaTitle = new WeakReference<>(null);
    private static WeakReference<Screen> current = new WeakReference<>(null);
    private static long changedAt;

    private PreWorldUiTheme() { }

    public static boolean isUnifiedPreWorldScreen(Screen screen) {
        Minecraft client = Minecraft.getInstance();
        return client != null && client.level == null && screen != null
                && !SREClientConfig.instance().disableCustomTitleScreen
                && screen.getClass() != TitleScreen.class
                && !(screen instanceof StarRailExpressTitleScreen || screen instanceof PauseScreen
                    || screen instanceof TrainLoadingScreen || screen instanceof LevelLoadingScreen
                    || screen instanceof ReceivingLevelScreen);
    }

    public static boolean shouldRenderTrainBackdrop(Screen screen) {
        Minecraft client = Minecraft.getInstance();
        return client != null && client.screen == screen && isUnifiedPreWorldScreen(screen);
    }

    public static boolean shouldThemeWidgets(Screen screen) { return isUnifiedPreWorldScreen(screen); }

    public static boolean shouldThemeCurrentWidgets() {
        Minecraft client = Minecraft.getInstance();
        return client != null && shouldThemeWidgets(client.screen);
    }

    public static void openVanillaTitle(Minecraft minecraft, TitleScreen screen) {
        vanillaTitle = new WeakReference<>(screen);
        minecraft.setScreen(screen);
    }

    public static boolean isVanillaTitleRequested(Screen screen) { return screen != null && vanillaTitle.get() == screen; }

    public static void screenChanged(Screen screen) {
        if (screen != current.get()) {
            current = new WeakReference<>(screen);
            changedAt = Util.getMillis();
        }
    }

    public static void renderBackdrop(GuiGraphics graphics) {
        float seconds = (Util.getMillis() - BACKDROP_EPOCH) * 0.001F;
        MidnightWindowRenderer.render(graphics, MidnightWindowRenderer.SUBSCREEN, seconds, seconds * 0.23F, 0.23F);
        int w = graphics.guiWidth(), h = graphics.guiHeight();
        int edge = Math.max(3, Math.min(7, h / 45));
        graphics.fillGradient(0, 0, w, edge, 0xD5111014, 0x81111014);
        graphics.fillGradient(0, h - edge, w, h, 0x81111014, 0xD5111014);
        graphics.fill(0, edge - 1, w, edge, 0xA057422D);
        graphics.fill(0, h - edge, w, h - edge + 1, 0xA057422D);
        int outer = Math.max(5, w / 43);
        for (int x : new int[]{outer, w - outer}) {
            TrainLoadingPresentation.diamond(graphics, x, edge - 1, 5, 0xB9D9A441);
            TrainLoadingPresentation.diamond(graphics, x, h - edge, 5, 0xB9D9A441);
        }
    }

    public static void controlFrame(GuiGraphics graphics, int x, int y, int w, int h,
                                    boolean active, boolean hovered, boolean focused, float alpha) {
        boolean hot = active && (hovered || focused);
        graphics.fillGradient(x, y, x + w, y + h, tint(hot ? BUTTON_HOVER : 0xFF252025, alpha),
                tint(active ? INK : 0xFF1C181D, alpha));
        graphics.renderOutline(x, y, w, h, tint(hot ? BRASS : COPPER, alpha));
        if (hot && w > 7 && h > 5) {
            graphics.fill(x + 1, y + 1, x + w - 1, y + 2, tint(0xFF795738, alpha));
            graphics.fill(x + 1, y + 2, x + 2, y + Math.min(8, h - 1), tint(GILT, alpha));
            if (focused) graphics.fill(x + w - 7, y + h - 2, x + w - 2, y + h - 1, tint(EMBER, alpha));
        }
    }

    public static void renderTransition(Screen screen, GuiGraphics graphics) {
        if (current.get() != screen || !isUnifiedPreWorldScreen(screen) || !MidnightWindowRenderer.motionEnabled()) return;
        long elapsed = Util.getMillis() - changedAt;
        if (elapsed >= TRANSITION_MS) return;
        int w = graphics.guiWidth(), h = graphics.guiHeight();
        float shutter = LoadingFx.easeOutCubic(elapsed / (float) TRANSITION_MS);
        int panel = Math.round((h + 1) * 0.5F * (1 - shutter));
        if (panel <= 0) return;
        graphics.fillGradient(0, 0, w, panel, INK, 0xFF32241F);
        graphics.fillGradient(0, h - panel, w, h, 0xFF32241F, INK);
        graphics.fill(0, panel - 1, w, panel, BRASS);
        graphics.fill(0, h - panel, w, h - panel + 1, BRASS);
        int sheen = Math.round(w * shutter);
        int length = Math.max(6, w / 11);
        graphics.fill(Math.max(0, sheen - length), panel - 1, sheen, panel, GILT);
        graphics.fill(w - sheen, h - panel, Math.min(w, w - sheen + length), h - panel + 1, GILT);
    }
}
