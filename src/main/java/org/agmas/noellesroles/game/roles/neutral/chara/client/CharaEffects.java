package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.client.StatusBarHUD;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.AgentListenStepHandler;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.Scene;

public final class CharaEffects {
    private static final String BAR = "chara_judgement";
    private static int cut, pulse, markTicks;
    private static Component rival;

    static void mark(String name) {
        rival = CharaClientArchive.text("mark", name);
        markTicks = 90;
    }
    private static boolean active, blue;
    private static Vec3 echo;

    static boolean watched() { return cut > 0 || markTicks > 0 || active; }

    static void tick() {
        if (markTicks > 0) markTicks--;
        if (cut > 0) cut--;
        if (pulse > 0 && --pulse == 0) echo = null;
    }

    static void judgement(CompoundTag tag) {
        active = true;
        blue = tag.getBoolean("blue");
        float progress = tag.getFloat("judgement");
        StatusBarHUD.getInstance().addStatusBar(BAR,
                Component.translatable("hud.noellesroles.chara.judgement").getString(), () -> progress, 3000, true);
        if (tag.contains("x")) {
            echo = new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
            pulse = 32;
        }
    }

    static void play(Scene scene) {
        if (scene == Scene.END_JUDGE || scene == Scene.CLEAR) {
            StatusBarHUD.getInstance().removeStatusBar(BAR);
            active = blue = false;
            pulse = 0;
            echo = null;
            if (scene == Scene.CLEAR) {
                CharaUiMeta.reset();
                markTicks = cut = 0;
                CharaCombatOverlay.start(null);
            }
            return;
        }
        if (scene == Scene.ERASE) CharaUiMeta.erase();
        if (scene == Scene.CUT) cut = 120;
        CharaCombatOverlay.start(scene);
    }

    static void render(GuiGraphics g) {
        if (markTicks > 0 && CharaClientConfig.enabled()) {
            int alpha = Math.min(255, markTicks * 14);
            g.drawCenteredString(Minecraft.getInstance().font, rival, g.guiWidth() / 2, g.guiHeight() / 2 - 46,
                    alpha << 24 | 0xFF1831);
        }
        if (active) {
            int w = g.guiWidth(), h = g.guiHeight();
            int depth = Math.max(1, Math.min(w, h) / 10);
            for (int i = 0; i < depth; i++) {
                int color = ((depth - i) * 112 / depth << 24) | 0x690715;
                g.fill(i, i, w - i, i + 1, color);
                g.fill(i, h - i - 1, w - i, h - i, color);
                g.fill(i, i, i + 1, h - i, color);
                g.fill(w - i - 1, i, w - i, h - i, color);
            }
            if (blue) g.drawCenteredString(Minecraft.getInstance().font, "♥", w / 2, h - 62, 0xFF51CFFF);
            if (echo != null) {
                var pos = AgentListenStepHandler.worldToScreen(echo.x, echo.y + 1, echo.z);
                if (Float.isFinite(pos.x) && Float.isFinite(pos.y)) {
                    int x = (int) pos.x, y = (int) pos.y;
                    int alpha = Math.min(255, pulse * 18);
                    g.fill(x - 4, y - 27, x + 4, y + 9, (alpha / 3 << 24) | 0xFF001F);
                    g.fill(x - 1, y - 34, x + 1, y + 10, (alpha << 24) | 0xFF1736);
                    for (int i = 0; i < 10; i++) {
                        int dx = x + i * 13 % 17 - 8, dy = y - (i * 11 + 32 - pulse) % 32;
                        g.fill(dx, dy, dx + 2, dy + 2, (alpha << 24) | 0xFF243B);
                    }
                }
            }
        }
        cracks(g, false);
    }

    public static void cracks(GuiGraphics g, boolean inventory) {
        if (cut <= 0) return;
        int x = g.guiWidth() / 2, y = inventory ? g.guiHeight() / 2 : g.guiHeight() - 35;
        int size = inventory ? 32 : 10;
        g.pose().pushPose();
        g.pose().translate(0, 0, inventory ? 500 : 0);
        for (int i = -size; i <= size; i++) {
            g.fill(x + i - 1, y + i - 1, x + i + 2, y + i + 2, 0xFFFF1731);
            g.fill(x + i - 2, y - i - 2, x + i + 2, y - i + 2, 0xFFBA0019);
        }
        for (int i = -85; i <= 85; i++) {
            int dy = y - i / 6 + (int) (4 * Math.sin(i * .21) + 2 * Math.sin(i * .57));
            g.fill(x + i, dy, x + i + 1, dy + 2, 0xE0E00021);
        }
        g.drawCenteredString(Minecraft.getInstance().font,
                Component.translatable("hud.noellesroles.chara.cut", (cut + 19) / 20), x, y - size - 14, 0xFFFF424B);
        g.pose().popPose();
    }

    public static float shake() {
        if (!CharaClientConfig.full() || io.wifi.starrailexpress.SREClientConfig.instance().disableScreenShake) return 0;
        return CharaCombatOverlay.shake();
    }

    public static void slash(GuiGraphics g, float t) {
        int w = g.guiWidth(), h = g.guiHeight();
        for (int x = 0; x < w * Math.min(1, t * 5); x += 2) {
            float u = (float) x / w;
            int y = (int) (h * (.69 - .38 * u)) + ((x / 12) % 3 - 1);
            int size = (int) ((3 + 19 * Math.sin(u * Math.PI)) * (1 - t));
            g.fill(x, y - size - 2, x + 2, y + size + 2, 0xFF370008);
            g.fill(x, y - size, x + 2, y + size, 0xFFFF0025);
            g.fill(x, y - size / 4, x + 2, y + size / 4 + 1, 0xFFFFCEB8);
        }
    }
}
