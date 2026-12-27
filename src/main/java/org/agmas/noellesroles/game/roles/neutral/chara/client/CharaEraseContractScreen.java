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
                    CharaEraseContractScreen.this.height * 2 / 3, 140, 28, text(key), action, DEFAULT_NARRATION);
        }

        @Override public void playDownSound(SoundManager manager) { sound(UI_SELECT); }

        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            boolean hot = isHoveredOrFocused();
            if (hot && !over) sound(UI_HOVER);
            over = hot;
            int x = getX(), y = getY();
            g.renderOutline(x, y, width, height, -1);
            g.renderOutline(x + 1, y + 1, width - 2, height - 2, -1);
            if (hot) g.drawString(font, "♥", x + 8, y + 10, 0xFFFF0018, false);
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
            if (CharaClientConfig.full()) CharaPeace.smile(g);
            else g.drawCenteredString(font, "=)", width / 2, height / 2, 0xFFCA1532);
            if (elapsed > 1050) onClose();
            return;
        }
        int count = (int) Math.min(line.length(), elapsed / 48);
        if (count > typed) {
            typed = count;
            if (!Character.isWhitespace(line.charAt(count - 1))) sound(TXT_CHARA);
        }
        int scale = width >= 520 ? 2 : 1;
        int wrap = Math.min(310, width / scale - 36);
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1);
        g.drawWordWrap(font, Component.literal(line.substring(0, count)),
                (width / scale - wrap) / 2, height / scale / 3, wrap, -1);
        g.pose().popPose();
        if (act == Act.REBUKE) {
            long flash = elapsed - line.length() * 48L - 280;
            if (flash >= 0) {
                if (typed == line.length()) {
                    sound(ERASE_SLASH);
                    typed++;
                }
                if (CharaClientConfig.full() && flash < 470) CharaEffects.slash(g, flash / 470f);
                else enter(Act.TRADE);
            }
        }
        super.render(g, mx, my, delta);
    }
}
