package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.sounds.SoundManager;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets;
import org.lwjgl.glfw.GLFW;
import static org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds.*;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientArchive.*;

public final class CharaEraseChoiceScreen extends Screen {
    private final boolean preview, deciding;
    private long opened, chosen, revealed, lastHeartbeat;
    private boolean refused, sent, stingPlayed, cutPlayed;
    private static final int CUT_DURATION = 880;

    static float cutPhase() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.screen instanceof CharaEraseChoiceScreen screen && screen.cinematic() && screen.opened > 0) {
            float t = (Util.getMillis() - screen.opened) / (float)CUT_DURATION;
            if (t > 0 && t < 1) return t;
        }
        return 0;
    }

    private boolean cinematic() {
        return !preview && revealed == 0 && chosen == 0 && CharaClientConfig.full();
    }

    private void lastCut(GuiGraphics g, float t) {
        int x = width / 2, y = height / 2;
        int shade = Math.round(148 * Math.min(1F, t * 4));
        g.fill(0, 0, width, height, shade << 24);
        if (t >= .42F && !cutPlayed) {
            sound(CUT_BUTTON);
            cutPlayed = true;
        }
        if (t > .11F && t < .6F)
            (t < .43F ? CharaSprite.HEART : CharaSprite.HEART_BREAK).draw(g, 0, x, y, 1.35F);
        float extend = Math.clamp((t - .19F) * 4.9F, 0F, 1F);
        float flash = Math.clamp(1 - (t - .42F) * 4.6F, 0F, 1F);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-23));
        int end = Math.round((extend * 2 - 1) * width);
        if (t >= .19F) g.fill(-width, -1, end, 1, 0xFFFF1138);
        if (t >= .42F) {
            float sweep = Math.clamp((t - .42F) / .52F, 0F, 1F);
            int gap = 1 + Math.round(sweep * sweep * (width + height) * .57F);
            g.fill(-width, -gap, width, gap, 0xFF000000);
            int core = Math.round(flash * height * .036F);
            if (core > 0) g.fill(-width, -core, width, core, -1);
            for (int side = -1; side <= 1; side += 2)
                g.fill(-width, side * gap, width, side * gap + 1, 0xFFEA0828);
        }
        g.pose().popPose();
        if (t >= .49F && t < .935F) {
            float u = (t - .49F) / .445F;
            for (int i = -8; i <= 8; i++) {
                int dir = i % 2 == 0 ? 1 : -1;
                float px = x + i * width * (.014F + .056F * u);
                float py = y - (px - x) * .425F + dir * (8 + u * u * (height * .43F + 13 * (i & 3)));
                g.setColor(1, .045F, .13F, Math.min(1, 3 * (1 - u)));
                CharaSprite.DMG_NUM.draw(g, 9, px, py, .32F + (i & 3) * .07F);
            }
            g.setColor(1, 1, 1, 1);
        }
        if (t > .84F) g.fill(0, 0, width, height, Math.clamp((int)((t - .84F) * 1700), 0, 255) << 24);
    }
    private String line;
    private int typed, selectedIndex;

    CharaEraseChoiceScreen(boolean preview, boolean deciding) {
        super(text("contract"));
        this.preview = preview;
        this.deciding = deciding;
    }

    @Override protected void init() {
        if (opened == 0) {
            opened = Util.getMillis();
            line = text(deciding ? "greet" : "wait_choice", minecraft.player.getScoreboardName()).getString();
        }
        if (!deciding || chosen != 0) return;
        addRenderableWidget(new Choice(0, "erase_button", button -> choose(false)));
        addRenderableWidget(new Choice(1, "do_not", button -> choose(true)));
    }

    private boolean skip() {
        if (!deciding || chosen != 0 || revealed != 0) return false;
        typed = CharaFont.plain(line).length();
        revealed = Util.getMillis();
        return true;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        return skip() || super.mouseClicked(x, y, button);
    }

    private void choose(boolean refuse) {
        if (chosen != 0 || skip()) return;
        chosen = Util.getMillis();
        refused = refuse;
        stingPlayed = false;
        line = text(refuse ? "rebuke" : "partner").getString();
        typed = 0;
        clearWidgets();
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (deciding && chosen == 0) {
            if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A
                    || keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_D) {
                int next = (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A) ? 0 : 1;
                if (next != selectedIndex) {
                    selectedIndex = next;
                    sound(UI_HOVER);
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER
                    || keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_Z) {
                if (skip()) return true;
                sound(UI_SELECT);
                choose(selectedIndex == 1);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public void tick() {
        long now = Util.getMillis();
        if (chosen != 0 && refused && !stingPlayed && now - chosen >= 1050) {
            stingPlayed = true;
            if (CharaClientConfig.full()) sound(FEAR_STING);
        }
        boolean answered = chosen != 0 && now - chosen >= (refused ? 2100 : 1650);
        if (sent || !answered && !(preview && now - opened >= 14000)) return;
        sent = true;
        CharaCombatOverlay.holdBlackUntilErase();
        if (preview) {
            minecraft.setScreen(null);
            CharaCombatOverlay.previewErase();
        } else send(CharaPackets.SoulAction.ADVANCE);
    }

    private final class Choice extends Button {
        private final int index;
        private boolean over;

        Choice(int index, String key, OnPress action) {
            super(CharaEraseChoiceScreen.this.width / 2 + (index == 0 ? -146 : 6),
                    CharaEraseChoiceScreen.this.height - 40, 140, 28, text(key), action, DEFAULT_NARRATION);
            this.index = index;
        }

        @Override public void playDownSound(SoundManager manager) { sound(UI_SELECT); }

        @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            boolean hovered = isHovered();
            if (hovered && !over) {
                if (selectedIndex != index) selectedIndex = index;
                sound(UI_HOVER);
            }
            over = hovered;
            boolean active = hovered || selectedIndex == index;
            int labelWidth = font.width(getMessage());
            int centerX = getX() + width / 2;
            if (active) CharaSprite.HEART.draw(graphics, 0, centerX - labelWidth / 2F - 14, getY() + 14, .75F);
            graphics.drawCenteredString(font, getMessage(), centerX, getY() + 10, active ? 0xFFFFFF00 : -1);
        }
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {}
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return preview; }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        long now = Util.getMillis();
        long age = now - opened;
        if (!deciding && CharaAfterlife.erased(graphics, age)) return;
        boolean cut = cinematic();
        if (cut && age < CUT_DURATION) {
            lastCut(graphics, age / (float)CUT_DURATION);
            return;
        }
        long elapsed = chosen == 0 ? Math.max(0, age - (cut ? CUT_DURATION : 450)) : now - chosen;
        float entry = revealed != 0 || chosen != 0 ? 1 : Math.min(1, age / 450F);
        entry *= entry * (3 - 2 * entry);
        int cx = width / 2, cy = height / 2;
        graphics.fill(0, 0, width, height, (int) (255 * entry) << 24);
        if (sent || chosen != 0 && !refused && elapsed >= 1640) return;
        if (entry < 1) {
            int radius = (int) (cx * (1 - entry));
            graphics.fill(cx - radius, cy, cx + radius, cy + 1, (int) (220 * Math.sin(entry * Math.PI)) << 24 | 0xFF1836);
            return;
        }
        String plain = CharaFont.plain(line);
        int boxW = Math.min(410, width - 24);
        int boxH = Math.max(46, font.wordWrapHeight(CharaFont.text(plain), boxW - 24) + 20);
        int left = cx - boxW / 2, top = deciding ? height - boxH - 48 : cy - boxH / 2;
        int y = deciding ? top / 2 : cy;
        if (!deciding && now - lastHeartbeat >= 1050) {
            lastHeartbeat = now;
            CharaGenocideHud.sound(net.minecraft.sounds.SoundEvents.WARDEN_HEARTBEAT, .23F, .84F);
        }
        float beat = (float) Math.pow(.5 + .5 * Math.cos(now * .006), 6);
        float power = chosen == 0 ? 0 : Math.min(1, elapsed / (refused ? 1900F : 1500F));
        float tremor = refused && CharaClientConfig.full() && !io.wifi.starrailexpress.SREClientConfig.instance().disableScreenShake
                ? power * power * 6 : 0;
        graphics.pose().pushPose();
        graphics.pose().translate(cx + tremor * Math.sin(now * .085), y + tremor * Math.cos(now * .094), 0);
        for (int i = 0; i < 8; i++) {
            graphics.pose().pushPose();
            graphics.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(i * 45 + 9 * (i % 3)));
            int length = (int) ((deciding ? 36 : cx + 14) + i * 5 + beat * 8 + (refused ? power * width : 0));
            int color = (int) (38 + beat * 32 + power * 170) << 24 | 0xFF102C;
            graphics.fill(16, 0, length / 2, 1, color);
            graphics.fill(length / 2, 0, length / 2 + 1, 4, color);
            graphics.fill(length / 2, 3, length, 4, color);
            graphics.pose().popPose();
        }
        if (deciding) {
            if (!refused) graphics.pose().scale(Math.max(.035F, 1 - power * power), 1 + power * 1.9F, 1);
            var heart = refused ? CharaSprite.HEART_BREAK : CharaSprite.HEART;
            float size = 2.4F + beat * .18F;
            graphics.setColor(1, 1, 1, .18F + power * .65F);
            heart.draw(graphics, 0, 0, 0, size + .35F);
            float light = refused ? 0 : 1;
            graphics.setColor(light, light, light, 1);
            heart.draw(graphics, 0, 0, 0, size);
            graphics.setColor(1, 1, 1, 1);
            if (!refused && power > .8F) graphics.fill(-1, -21, 1, 21, (int) ((power - .8F) * 1275) << 24 | 0xFFF5EE);
        }
        graphics.pose().popPose();
        if (refused && elapsed >= 1900) {
            graphics.fill(0, 0, width, height, elapsed >= 2050 ? 0xEEFF1234 : 0xC0000000);
            return;
        }
        int count = Math.min(plain.length(), (int) (elapsed / (chosen == 0 ? 22 : 16)));
        if (chosen == 0 && revealed != 0) count = plain.length();
        if (deciding && count > typed) CharaDialogueOverlay.voice(plain.charAt(count - 1), TXT_CHARA);
        typed = count;
        CharaSprite.box(graphics, left, top, boxW, boxH);
        graphics.drawWordWrap(font, CharaFont.rich(line, count), left + 12, top + 10, boxW - 24, -1);
        if (deciding && chosen == 0 && count == plain.length()) {
            if (revealed == 0) revealed = now;
            graphics.setColor(1, 1, 1, Math.clamp((now - revealed) / 180F, 0, 1));
            super.render(graphics, mouseX, mouseY, delta);
            graphics.setColor(1, 1, 1, 1);
        }
    }
}
