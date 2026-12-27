package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets;
import static org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds.*;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientArchive.*;

public final class CharaEraseChoiceScreen extends Screen {
    private final boolean preview, deciding;
    private final SimpleSoundInstance wind = SimpleSoundInstance.forMusic(CHARA_VOID_DIALOGUE);
    private long opened, chosen;
    private boolean refused, sent;
    private String line;
    private int typed;

    CharaEraseChoiceScreen(boolean preview, boolean deciding) {
        super(text("contract"));
        this.preview = preview;
        this.deciding = deciding;
    }

    @Override protected void init() {
        if (opened == 0) {
            opened = Util.getMillis();
            minecraft.getSoundManager().play(wind);
            line = text("greet", minecraft.player.getScoreboardName()).getString();
        }
        if (!deciding || chosen != 0) return;
        addRenderableWidget(new Choice(-1, "erase_button", button -> choose(false)));
        addRenderableWidget(new Choice(1, "do_not", button -> choose(true)));
    }

    private void choose(boolean refuse) {
        if (chosen != 0) return;
        chosen = Util.getMillis();
        refused = refuse;
        line = text(refuse ? "rebuke" : "partner").getString();
        typed = 0;
        clearWidgets();
    }

    @Override public void tick() {
        long now = Util.getMillis();
        boolean answered = chosen != 0 && now - chosen >= (refused ? 1100 : 700);
        if (sent || !answered && !(preview && now - opened >= 6000)) return;
        sent = true;
        if (preview) {
            minecraft.setScreen(null);
            CharaCombatOverlay.start(CharaPackets.Scene.ERASE);
        } else send(CharaPackets.SoulAction.ADVANCE);
    }

    private final class Choice extends Button {
        private boolean over;

        Choice(int side, String key, OnPress action) {
            super(CharaEraseChoiceScreen.this.width / 2 + (side < 0 ? -146 : 6),
                    CharaEraseChoiceScreen.this.height - 40, 140, 28, text(key), action, DEFAULT_NARRATION);
        }

        @Override public void playDownSound(SoundManager manager) { sound(UI_SELECT); }

        @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            boolean hot = isHoveredOrFocused();
            if (hot && !over) sound(UI_HOVER);
            over = hot;
            if (hot) CharaSprite.HEART.draw(graphics, 0, getX() + 10, getY() + 14, .75F);
            graphics.drawCenteredString(font, getMessage(), getX() + width / 2, getY() + 10, hot ? 0xFFFFFF00 : -1);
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
            graphics.fill(0, 0, width, height, Math.min(235, 65 + (int) ((now - opened) / 9)) << 24);
            return;
        }
        graphics.fill(0, 0, width, height, 0xFF000000);
        long elapsed = now - (chosen == 0 ? opened : chosen);
        boolean laugh = refused && elapsed >= 550 && CharaClientConfig.full();
        var image = laugh ? CharaSprite.CHARA_LAUGH : refused ? CharaSprite.CHARA_WEIRD : CharaSprite.CHARA_IDLE;
        String plain = CharaFont.plain(line);
        int boxWidth = Math.min(410, width - 24);
        int boxHeight = Math.max(58, font.wordWrapHeight(CharaFont.text(plain), boxWidth - 24) + 20);
        int top = height - boxHeight - 48;
        float scale = Math.min(7F, (top - 16F) / image.height);
        if (laugh) scale *= 1 + 3 * Math.clamp((elapsed - 550) / 550F, 0, 1);
        image.draw(graphics, (int) (elapsed / 75 % image.frames), width / 2F, top / 2F, scale);
        int count = Math.min(plain.length(), (int) (elapsed / (chosen == 0 ? 22 : 8)));
        if (count > typed) CharaDialogueOverlay.voice(plain.charAt(count - 1), TXT_CHARA);
        typed = count;
        int left = (width - boxWidth) / 2;
        CharaSprite.box(graphics, left, top, boxWidth, boxHeight);
        graphics.drawWordWrap(font, CharaFont.rich(line, count), left + 12, top + 10, boxWidth - 24, -1);
        super.render(graphics, mouseX, mouseY, delta);
    }
}
