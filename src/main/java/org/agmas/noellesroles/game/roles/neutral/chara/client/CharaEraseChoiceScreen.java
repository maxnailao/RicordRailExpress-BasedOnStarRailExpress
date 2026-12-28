package org.agmas.noellesroles.game.roles.neutral.chara.client;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets;
import org.lwjgl.glfw.GLFW;
import static org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds.*;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientArchive.*;

public final class CharaEraseChoiceScreen extends Screen {
    private final boolean preview, deciding;
    private final SimpleSoundInstance wind = SimpleSoundInstance.forMusic(CHARA_VOID_DIALOGUE);
    private long opened, chosen;
    private boolean refused, sent, stingPlayed;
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
            minecraft.getSoundManager().play(wind);
            line = text(deciding ? "greet" : "wait_choice", minecraft.player.getScoreboardName()).getString();
        }
        if (!deciding || chosen != 0) return;
        addRenderableWidget(new Choice(0, "erase_button", button -> choose(false)));
        addRenderableWidget(new Choice(1, "do_not", button -> choose(true)));
    }

    private void choose(boolean refuse) {
        if (chosen != 0) return;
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
                sound(UI_SELECT);
                choose(selectedIndex == 1);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public void tick() {
        long now = Util.getMillis();
        if (chosen != 0 && refused && !stingPlayed && now - chosen >= 1150) {
            stingPlayed = true;
            if (CharaClientConfig.full()) sound(FEAR_STING);
        }
        boolean answered = chosen != 0 && now - chosen >= (refused ? 2300 : 1800);
        if (sent || !answered && !(preview && now - opened >= 14000)) return;
        sent = true;
        if (preview) {
            minecraft.setScreen(null);
            CharaCombatOverlay.start(CharaPackets.Scene.ERASE);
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

    @Override public void removed() {
        minecraft.getSoundManager().stop(wind);
        super.removed();
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        long now = Util.getMillis();
        if (!deciding) {
            long elapsed = now - opened;
            graphics.fill(0, 0, width, height, Math.min(235, 80 + (int) (elapsed / 9)) << 24);
            String plain = CharaFont.plain(line);
            int count = Math.min(plain.length(), (int) (elapsed / 38));
            int boxW = Math.min(320, width - 24);
            int boxH = Math.max(36, font.wordWrapHeight(CharaFont.text(plain), boxW - 24) + 18);
            int bx = (width - boxW) / 2, by = height - boxH - 28;
            CharaSprite.box(graphics, bx, by, boxW, boxH);
            graphics.drawWordWrap(font, CharaFont.rich(line, count), bx + 12, by + 9, boxW - 24, 0xFFDDDDDD);
            return;
        }
        graphics.fill(0, 0, width, height, 0xFF000000);
        long elapsed = now - (chosen == 0 ? opened : chosen);
        boolean laugh = refused && elapsed >= 1150 && CharaClientConfig.full();
        boolean shake = laugh && !io.wifi.starrailexpress.SREClientConfig.instance().disableScreenShake;
        var image = laugh ? CharaSprite.CHARA_LAUGH : refused ? CharaSprite.CHARA_WEIRD : CharaSprite.CHARA_IDLE;
        String plain = CharaFont.plain(line);
        int boxWidth = Math.min(410, width - 24);
        int boxHeight = Math.max(58, font.wordWrapHeight(CharaFont.text(plain), boxWidth - 24) + 20);
        int top = height - boxHeight - 48;
        float scale = Math.min(7F, (top - 16F) / image.height);
        if (laugh) scale *= 1 + 3.4F * Math.clamp((elapsed - 1150) / 1000F, 0, 1);
        int jx = shake ? ThreadLocalRandom.current().nextInt(-7, 8) : 0;
        int jy = shake ? ThreadLocalRandom.current().nextInt(-7, 8) : 0;
        graphics.pose().pushPose();
        graphics.pose().translate(jx, jy, 0);
        image.draw(graphics, (int) (elapsed / 65 % image.frames), width / 2F, top / 2F, scale);
        int count = Math.min(plain.length(), (int) (elapsed / (chosen == 0 ? 22 : 16)));
        if (count > typed) CharaDialogueOverlay.voice(plain.charAt(count - 1), TXT_CHARA);
        typed = count;
        int left = (width - boxWidth) / 2;
        if (!laugh || elapsed < 1450) {
            CharaSprite.box(graphics, left, top, boxWidth, boxHeight);
            graphics.drawWordWrap(font, CharaFont.rich(line, count), left + 12, top + 10, boxWidth - 24, -1);
        }
        graphics.pose().popPose();
        super.render(graphics, mouseX, mouseY, delta);
    }
}
