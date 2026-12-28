package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;

/** 幽灵邮件内的契约交谈，只在最终焚毁选择后清除本地记录。 */
public final class CharaMailDialogue {
    private String reply;
    private boolean opened;
    private long started;
    private int typed, hover = -1, left, top, width, height, optionsTop;
    private float scale;

    public void open() {
        if (opened) return;
        opened = true;
        CharaClientArchive.readLetter();
        reply = null;
        started = Util.getMillis();
        typed = 0;
        scale = 0;
        CharaClientArchive.sound(CharaSounds.UI_SELECT);
    }

    public void close() {
        opened = false;
        scale = 0;
        hover = -1;
    }

    private String[] options() {
        if (reply == null) return new String[]{"opt.regret", "opt.restart", "opt.keep"};
        return reply.equals("keep") ? new String[]{"back"} : new String[]{"burn_confirm", "back"};
    }

    private int hit(double mouseX, double mouseY) {
        if (!opened || scale <= 0 || mouseX < left || mouseX >= left + width) return -1;
        double y = (mouseY - top) / scale - optionsTop;
        return y >= 0 && y < options().length * 16 ? (int) (y / 16) : -1;
    }

    public boolean click(double mouseX, double mouseY, int button) {
        if (!opened || scale <= 0 || mouseX < left || mouseX >= left + width
                || mouseY < top || mouseY >= top + height) return false;
        if (button != 0) return true;
        int index = hit(mouseX, mouseY);
        if (index < 0) return true;
        String choice = options()[index];
        CharaClientArchive.sound(CharaSounds.UI_SELECT);
        if (choice.startsWith("opt.")) {
            reply = choice.substring(4);
            if (reply.equals("keep")) CharaUiMeta.onMailCleanseChoice(false);
            started = Util.getMillis();
            typed = 0;
            hover = -1;
        } else {
            if (choice.equals("burn_confirm")) {
                if (CharaClientArchive.isSoulless()) CharaClientArchive.cleanse();
                CharaUiMeta.onMailCleanseChoice(true);
            }
            close();
        }
        return true;
    }

    public void render(GuiGraphics graphics, int x, int y, int availableWidth, int availableHeight,
                       int mouseX, int mouseY) {
        scale = 0;
        if (!opened || !CharaClientConfig.enabled() || !CharaClientArchive.isSoulless()
                || availableWidth < 24 || availableHeight < 24) return;
        var font = Minecraft.getInstance().font;
        int logical = Math.clamp(availableWidth - 16, 178, 250);
        String speech = CharaClientArchive.text("mail." + (reply == null ? "step1" : "reply." + reply)).getString();
        String plain = CharaFont.plain(speech);
        optionsTop = 12 + font.wordWrapHeight(CharaFont.text(plain), logical - 24) + 10;
        String[] choices = options();
        int logicalHeight = optionsTop + choices.length * 16 + 10;
        scale = Math.min(1F, Math.min((availableWidth - 8F) / logical, (availableHeight - 8F) / logicalHeight));
        width = Math.round(logical * scale);
        height = Math.round(logicalHeight * scale);
        left = x + (availableWidth - width) / 2;
        top = y + availableHeight - height - 4;
        int hot = hit(mouseX, mouseY);
        if (hot >= 0 && hot != hover) CharaClientArchive.sound(CharaSounds.UI_HOVER);
        hover = hot;
        int count = (int) Math.min(plain.length(), (Util.getMillis() - started) / 33);
        for (; typed < count; typed++) CharaDialogueOverlay.voice(plain.charAt(typed), CharaSounds.TXT_CHARA);
        graphics.pose().pushPose();
        graphics.pose().translate(left, top, 960);
        graphics.pose().scale(scale, scale, 1);
        CharaSprite.box(graphics, 0, 0, logical, logicalHeight);
        graphics.drawWordWrap(font, CharaFont.rich(speech, count), 12, 12, logical - 24, -1);
        for (int index = 0; index < choices.length; index++) {
            int row = optionsTop + index * 16;
            if (hot == index) CharaSprite.HEART.draw(graphics, 0, 15, row + 4, .55F);
            CharaFont.fit(graphics, CharaClientArchive.text("mail." + choices[index]).getString(),
                    28, row, logical - 38, hot == index ? 0xFFFFFF00 : 0xFFFFA82E, false);
        }
        graphics.pose().popPose();
    }
}
