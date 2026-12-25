package io.wifi.starrailexpress.battlepass.client;

import io.wifi.starrailexpress.battlepass.network.PassToastS2CPayload;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;

import java.util.ArrayList;
import java.util.List;

/**
 * 赛季通行证与曜金券轻提示浮条（纯 2D 曜石黄铜质感，不遮挡对局视野）。
 */
@Environment(EnvType.CLIENT)
public final class PassToastHud {
    private static final int MAX_TOASTS = 3;
    private static final long LIFE_MS = 4200L;
    private static final List<ToastItem> TOASTS = new ArrayList<>();

    private record ToastItem(String badge, String title, String detail, int accentRgb, long createdMs) {
    }

    private PassToastHud() {
    }

    public static void reset() {
        TOASTS.clear();
    }

    public static void register() {
        CommonHudRenderCallback.EVENT.register((graphics, deltaTracker) -> render(graphics));
    }

    public static void push(PassToastS2CPayload payload) {
        if (payload == null) return;
        TOASTS.add(new ToastItem(
                payload.badge() == null ? "子夜航迹" : payload.badge(),
                payload.title() == null ? "" : payload.title(),
                payload.detail() == null ? "" : payload.detail(),
                payload.accentColor() & 0x00FFFFFF,
                System.currentTimeMillis()));
        while (TOASTS.size() > MAX_TOASTS) {
            TOASTS.remove(0);
        }
    }

    private static void render(FakeGuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || TOASTS.isEmpty()) return;
        long now = System.currentTimeMillis();
        TOASTS.removeIf(t -> now - t.createdMs > LIFE_MS);
        if (TOASTS.isEmpty()) return;

        int screenW = g.guiWidth();
        int idx = 0;
        for (ToastItem t : List.copyOf(TOASTS)) {
            long age = now - t.createdMs;
            float alpha = age < 220L ? age / 220.0F : (age > LIFE_MS - 520L ? (LIFE_MS - age) / 520.0F : 1.0F);
            alpha = Mth.clamp(alpha, 0.0F, 1.0F);
            int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
            if (a <= 4) {
                idx++;
                continue;
            }
            int w = Math.min(248, Math.max(150, 24 + Math.max(
                    mc.font.width(t.badge + "  " + t.title),
                    mc.font.width(t.detail))));
            int x = screenW - w - 10;
            int y = 48 + idx * 42;
            int h = 36;

            int bg = (Mth.clamp((int) (alpha * 222.0F), 0, 255) << 24) | 0x120F1A;
            int accent = (a << 24) | t.accentRgb;
            int border = (Mth.clamp((int) (alpha * 150.0F), 0, 255) << 24) | t.accentRgb;

            g.fill(x, y, x + w, y + h, bg);
            g.fill(x, y, x + 3, y + h, accent);
            g.fill(x, y, x + w, y + 1, border);
            g.fill(x, y + h - 1, x + w, y + h, border);

            String head = mc.font.plainSubstrByWidth("[" + t.badge + "] " + t.title, w - 14);
            String sub = mc.font.plainSubstrByWidth(t.detail, w - 14);
            g.drawString(mc.font, head, x + 8, y + 6, (a << 24) | 0xFFF3D4, false);
            g.drawString(mc.font, sub, x + 8, y + 19, (a << 24) | 0xC6BBA5, false);
            idx++;
        }
    }
}
