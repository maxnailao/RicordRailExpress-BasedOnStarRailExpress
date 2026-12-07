package net.exmo.sre.loading;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

import java.lang.ref.WeakReference;

public final class PreWorldUiTheme {
    public static final int BUTTON_HOVER = 0xFF2D2923;
    public static final int PANEL = 0xB81A1A1A;
    private static final long TRANSITION_MS = 205;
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

    public static void renderTransition(Screen screen, GuiGraphics graphics) {
        if (current.get() != screen || !isUnifiedPreWorldScreen(screen)) return;
        long elapsed = Util.getMillis() - changedAt;
        if (elapsed >= TRANSITION_MS) return;
        float amount = 1 - LoadingFx.smoothstep(elapsed / (float) TRANSITION_MS);
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(),
                SRETheme.withAlpha(SRETheme.SURFACE_TOP, Math.round(94 * amount)));
    }
}
