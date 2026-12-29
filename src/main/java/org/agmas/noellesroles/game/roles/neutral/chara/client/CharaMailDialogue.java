package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import com.mojang.blaze3d.systems.RenderSystem;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;

/** 幽灵邮件内的契约交谈，只在最终焚毁选择后清除本地记录。 */
public final class CharaMailDialogue {
    private static boolean anyOpen;
    private String reply;
    private String resolvedSpeechKey;
    private static final java.util.Map<String, String> lastSpeechKeys = new java.util.HashMap<>();
    private boolean opened;
    private boolean hesitating;
    private long started;
    private int typed, hover = -1, left, top, width, height, optionsTop;
    private float scale;

    public void open() {
        if (opened || !CharaClientConfig.enabled()) return;
        opened = true;
        anyOpen = true;
        hesitating = false;
        CharaClientArchive.readLetter();
        reply = null;
        refreshSpeechKey();
        started = Util.getMillis();
        typed = 0;
        scale = 0;
        CharaClientArchive.sound(CharaSounds.UI_SELECT);
    }

    public void close() {
        opened = false;
        anyOpen = false;
        hesitating = false;
        resolvedSpeechKey = null;
        scale = 0;
        hover = -1;
    }

    public static boolean isAnyOpen() { return anyOpen; }

    private String[] options() {
        if (hesitating) return new String[]{"burn_final", "back"};
        if (reply == null) return CharaMetaMemory.fileTamperCount() > 0
                ? new String[]{"opt.regret", "opt.restart", "opt.keep", "opt.file962"}
                : new String[]{"opt.regret", "opt.restart", "opt.keep"};
        return reply.equals("keep") ? new String[]{"back"} : new String[]{"burn_confirm", "back"};
    }

    private int hit(double mouseX, double mouseY) {
        if (!opened || scale <= 0 || mouseX < left || mouseX >= left + width) return -1;
        double y = (mouseY - top) / scale - optionsTop;
        return y >= 0 && y < options().length * 16 ? (int) (y / 16) : -1;
    }

    public boolean click(double mouseX, double mouseY, int button) {
        if (!CharaClientConfig.enabled() || Screen.hasAltDown()) return false;
        if (!opened || scale <= 0 || mouseX < left || mouseX >= left + width
                || mouseY < top || mouseY >= top + height) return false;
        if (button != 0) return true;
        int index = hit(mouseX, mouseY);
        if (index < 0) return true;
        String choice = options()[index];
        CharaClientArchive.sound(CharaSounds.UI_SELECT);
        if (choice.startsWith("opt.")) {
            reply = choice.substring(4);
            refreshSpeechKey();
            if (reply.equals("keep")) CharaUiMeta.onMailCleanseChoice(false);
            started = Util.getMillis();
            typed = 0;
            hover = -1;
        } else {
            if (choice.equals("burn_confirm") && CharaClientConfig.full()) {
                hesitating = true;
                refreshSpeechKey();
                started = Util.getMillis();
                typed = 0;
                hover = -1;
                CharaClientArchive.sound(CharaSounds.GLITCH_NOISE);
                CharaMetaMemory.pulseScreenGlitch(180);
                return true;
            }
            if (choice.equals("burn_final") || choice.equals("burn_confirm")) {
                CharaClientArchive.cleanse();
                CharaUiMeta.onMailCleanseChoice(true);
                CharaMetaMemory.clearGrudge();
            }
            close();
        }
        return true;
    }

    private void refreshSpeechKey() {
        String base = speechKey();
        int count = CharaClientArchive.variantCount(base);
        resolvedSpeechKey = base;
        if (count > 0) {
            var random = java.util.concurrent.ThreadLocalRandom.current();
            int index = random.nextInt(count);
            if (count > 1 && (base + "." + index).equals(lastSpeechKeys.get(base)))
                index = (index + 1 + random.nextInt(count - 1)) % count;
            resolvedSpeechKey = base + "." + index;
            lastSpeechKeys.put(base, resolvedSpeechKey);
        }
    }

    private String speechKey() {
        if (hesitating) return "mail.burn_hesitate";
        if (reply != null) return "mail.reply." + reply;
        if (CharaClientArchive.hasRecentHijack() || CharaMetaMemory.hasFreshGrudge("hijack_repel") || CharaMetaMemory.hasFreshGrudge("hijack_timeout") || CharaMetaMemory.hasFreshGrudge("hijack_erase")) return "mail.step1.hijack";
        if (CharaMetaMemory.fileTamperCount() > 0) return "mail.step1.file";
        if (CharaMetaMemory.muteAttempts() > 0) return "mail.step1.mute";
        return switch (CharaMetaMemory.tone()) {
            case DEFY -> "mail.step1.defy";
            case BOND -> "mail.step1.bond";
            default -> "mail.step1";
        };
    }

    public void render(GuiGraphics graphics, int x, int y, int availableWidth, int availableHeight,
                       int mouseX, int mouseY) {
        scale = 0;
        if (!opened || !CharaClientConfig.enabled() || !CharaClientArchive.isSoulless()
                || availableWidth < 24 || availableHeight < 24) return;
        var font = Minecraft.getInstance().font;
        int logical = Math.clamp(availableWidth - 16, 178, 250);
        String speech = CharaClientArchive.text(resolvedSpeechKey != null ? resolvedSpeechKey : speechKey()).getString();
        String plain = CharaFont.plain(speech);
        optionsTop = 12 + font.wordWrapHeight(CharaFont.text(plain), logical - 24) + 10;
        String[] choices = options();
        int logicalHeight = optionsTop + choices.length * 16 + 10;
        scale = Math.min(1F, Math.min((availableWidth - 8F) / logical, (availableHeight - 8F) / logicalHeight));
        width = Math.round(logical * scale);
        height = Math.round(logicalHeight * scale);
        left = x + (availableWidth - width) / 2;
        top = y + availableHeight - height - 4;
        int hot = Screen.hasAltDown() ? -1 : hit(mouseX, mouseY);
        if (hot >= 0 && hot != hover) CharaClientArchive.sound(CharaSounds.UI_HOVER);
        hover = hot;
        int count = (int) Math.min(plain.length(), (Util.getMillis() - started) / 33);
        for (; typed < count; typed++) CharaDialogueOverlay.voice(plain.charAt(typed), CharaSounds.TXT_CHARA);
        graphics.pose().pushPose();
        graphics.flush();
        RenderSystem.setShaderColor(1, 1, 1, Screen.hasAltDown() ? .22F : 1F);
        graphics.pose().translate(left, top, 960);
        graphics.pose().scale(scale, scale, 1);
        CharaSprite.box(graphics, 0, 0, logical, logicalHeight);
        graphics.drawWordWrap(font, CharaFont.rich(speech, count), 12, 12, logical - 24, -1);
        for (int index = 0; index < choices.length; index++) {
            int row = optionsTop + index * 16;
            if (hot == index) CharaSprite.HEART.draw(graphics, 0, 15, row + 4, .55F);
            CharaFont.fit(graphics, CharaClientArchive.text("mail." + choices[index]).getString(),
                    28, row, logical - 38, choices[index].equals("burn_final")
                            ? 0xFFFF3850 : hot == index ? 0xFFFFFF00 : 0xFFFFA82E, false);
        }
        graphics.pose().popPose();
        graphics.flush();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }
}
