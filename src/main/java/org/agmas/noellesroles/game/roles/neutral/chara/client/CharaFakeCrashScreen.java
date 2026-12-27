package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class CharaFakeCrashScreen extends Screen {
    private final long started = Util.getMillis();

    CharaFakeCrashScreen() {
        super(Component.translatable("disconnect.lost"));
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float delta) {}

    @Override public void tick() {
        if (!CharaClientConfig.full() || Util.getMillis() - started >= 3000) onClose();
    }

    @Override public void removed() { CharaUiMeta.endTitle(); }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        onClose();
        return true;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        onClose();
        return true;
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long elapsed = Util.getMillis() - started;
        int x = width / 2, y = height / 2;
        g.fillGradient(0, 0, width, height, 0xFF201817, 0xFF080506);
        CharaUiMeta.quitting(g);
        g.drawCenteredString(font, title, x, y - 48, 0xFFFFFFFF);
        g.drawCenteredString(font, "Internal Exception: World data corrupted", x, y - 27, 0xFFAAAAAA);
        String line = "* " + minecraft.getUser().getName() + "，你以为这样就结束了吗？";
        g.drawCenteredString(font, line.substring(0, (int) Math.min(line.length(), elapsed / 55)), x, y + 5, 0xFFEC233A);
        if (elapsed > 1950) CharaSprite.CHARA_HEAD.draw(g, 0, x, y + 32, 1.5F);
        g.drawCenteredString(font, "演出中 · 任意键或点击跳过  " + Math.max(0, 3 - elapsed / 1000) + "s",
                x, height - 24, 0xFFA49898);
    }
}
