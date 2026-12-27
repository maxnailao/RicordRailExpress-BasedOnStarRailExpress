package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.SoulAction;
import static org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds.*;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientArchive.*;

public final class CharaEraseContractScreen extends Screen {
    private enum Act { ERASE, REBUKE, TRADE, SIGNED }
    private final boolean preview;
    private final SimpleSoundInstance music = SimpleSoundInstance.forMusic(CHARA_VOID_DIALOGUE);
    private Act act = Act.ERASE;
    private String line;
    private long since;
    private int typed;

    public CharaEraseContractScreen(boolean preview) {
        super(text("contract"));
        this.preview = preview;
    }

    @Override protected void init() {
        if (line == null) {
            minecraft.getSoundManager().play(music);
            enter(Act.ERASE);
        } else choices();
    }

    private void enter(Act next) {
        act = next;
        since = Util.getMillis();
        typed = 0;
        line = switch (next) {
            case ERASE -> text("greet", minecraft.player.getScoreboardName()).getString();
            case REBUKE -> text("rebuke").getString();
            case TRADE -> text("trade").getString();
            case SIGNED -> "=)";
        };
        choices();
    }

    private void choices() {
        clearWidgets();
        if (act != Act.ERASE && act != Act.TRADE) return;
        boolean trade = act == Act.TRADE;
        addRenderableWidget(new Choice(-1, trade ? "accept" : "erase_button", b -> {
            if (!trade) enter(Act.TRADE);
            else {
                if (!preview) send(SoulAction.ACCEPT);
                enter(Act.SIGNED);
            }
        }));
        addRenderableWidget(new Choice(1, trade ? "leave" : "do_not", b -> {
            if (trade) onClose();
            else enter(Act.REBUKE);
        }));
    }

    private final class Choice extends Button {
        private boolean over;

        Choice(int side, String key, OnPress action) {
            super(CharaEraseContractScreen.this.width / 2 + (side < 0 ? -146 : 6),
                    CharaEraseContractScreen.this.height - 40, 140, 28, text(key), action, DEFAULT_NARRATION);
        }

        @Override public void playDownSound(SoundManager manager) { sound(UI_SELECT); }

        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            boolean hot = isHoveredOrFocused();
            if (hot && !over) sound(UI_HOVER);
            over = hot;
            int x = getX(), y = getY();
            g.renderOutline(x, y, width, height, -1);
            g.renderOutline(x + 1, y + 1, width - 2, height - 2, -1);
            if (hot) CharaSprite.HEART.draw(g, 0, x + 12 + (int) (2 * Math.sin(Util.getMillis() / 95.0)), y + 14, .75F);
            g.drawCenteredString(font, getMessage(), x + width / 2 + 4, y + 10, -1);
        }
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float delta) {}
    @Override public boolean isPauseScreen() { return false; }

    @Override public void removed() {
        minecraft.getSoundManager().stop(music);
        super.removed();
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        long elapsed = Util.getMillis() - since;
        g.fill(0, 0, width, height, 0xFF000000);
        if (act == Act.SIGNED) {
            CharaSprite.CHARA_IDLE.draw(g, 0, width / 2, height / 2, Math.min(7, height / 32));
            if (elapsed > 1050) onClose();
            return;
        }
        int count = (int) Math.min(line.length(), elapsed / 48);
        if (count > typed) {
            typed = count;
            if (!Character.isWhitespace(line.charAt(count - 1))) sound(TXT_CHARA);
        }
        int boxWidth = Math.min(400, width - 20);
        int boxLeft = (width - boxWidth) / 2;
        int boxHeight = Math.max(54, font.wordWrapHeight(line, boxWidth - 24) + 18);
        int boxTop = height - 50 - boxHeight;
        int scale = Math.clamp((boxTop - 8) / 29, 1, 7);
        long flash = elapsed - line.length() * 48L - 280;
        boolean rebuke = act == Act.REBUKE && CharaClientConfig.full() && flash >= 0;
        if (!rebuke || flash < 230) {
            (rebuke ? CharaSprite.CHARA_WEIRD : CharaSprite.CHARA_IDLE).draw(g, 0, width / 2, boxTop / 2, scale);
            CharaSprite.box(g, boxLeft, boxTop, boxWidth, boxHeight);
            g.drawWordWrap(font, Component.literal(line.substring(0, count)), boxLeft + 12, boxTop + 10, boxWidth - 24, -1);
        } else {
            if (typed == line.length()) {
                sound(ERASE_SLASH);
                typed++;
            }
            float zoom = Math.min(1, (flash - 230) / 450F);
            int shake = io.wifi.starrailexpress.SREClientConfig.instance().disableScreenShake ? 0 : (int) (6 * Math.sin(flash * .14));
            float size = scale + zoom * zoom * height / 16F;
            CharaSprite.CHARA_LAUGH.draw(g, (int) (flash / 85 % 3), width / 2 + shake, height / 2 + size * 6 - shake, size);
            if (flash < 660) CharaEffects.slash(g, (flash - 230) / 430F);
            if (flash >= 540) CharaCombatOverlay.flood(g, (int) flash - 540);
        }
        if (act == Act.REBUKE && flash >= (CharaClientConfig.full() ? 1130 : 500)) enter(Act.TRADE);
        super.render(g, mx, my, delta);
    }
}
