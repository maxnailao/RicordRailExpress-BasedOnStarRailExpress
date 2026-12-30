package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import com.mojang.blaze3d.systems.RenderSystem;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

public final class CharaIntroDialogue {
    private int height, optionsTop;
    private float curX, curY;
    private long lastFrame;
    private boolean minimized;
    private long opened, started;
    private String scene;
    private String resolvedSceneKey;
    private static final java.util.Map<String, String> lastSceneKeys = new java.util.HashMap<>();
    private String[] options;
    private int typed, hover = -1, left, top, width, turns;
    private float scale;
    private boolean scribbled;
    private boolean wasSilenced;
    private int dodgeRemaining, dodges, headerX;
    private boolean headerHovered, slowMockery;
    private String transientKey;
    private long transientUntil;

    public void select(boolean selected) {
        if (!selected) {
            if (scene != null && turns > 0 && !minimized && CharaClientConfig.enabled())
                CharaMetaMemory.armCarryover("fled_intro", "intro");
            scale = 0;
            lastFrame = 0;
            minimized = false;
            scene = null;
            scribbled = false;
            wasSilenced = false;
            turns = 0;
            options = null;
            transientKey = null;
            return;
        }
        if (scene != null || !CharaClientConfig.enabled() || CharaMetaMemory.inCalm()) return;
        opened = Util.getMillis();
        dodges = 0;
        headerHovered = slowMockery = false;
        dodgeRemaining = CharaClientConfig.full()
                ? CharaClientArchive.isSoulless() || CharaMetaMemory.dismissCount() >= 2 ? 2 : 1 : 0;
        if (!CharaHud.inRound() && CharaMetaMemory.recordCollectAttempt()) {
            enter("open.collect_all");
            return;
        }
        String grudge = CharaMetaMemory.freshGrudge();
        String remembered = switch (grudge == null ? "" : grudge) {
            case "banned_roster" -> "grudge_roster";
            case "muted_options" -> "grudge_mute";
            case "zero_rateup" -> "grudge_rateup";
            case "file_deleted" -> "grudge_file";
            case "cmd_strip" -> "grudge_cmd";
            case "hijack_repel", "hijack_timeout", "hijack_erase", "chara_refugee" -> grudge;
            default -> null;
        };
        if (remembered != null) {
            enter("open." + remembered);
            return;
        }
        if (CharaMetaMemory.recentCharaRefugeeExperience()) {
            enter("open.chara_refugee");
            return;
        }
        if (!CharaHud.inRound() && (grudge == null || grudge.isEmpty()) && CharaClientArchive.isSoulless()
                && CharaClientArchive.hijackCount() > 0 && CharaClientArchive.wasLastHijacker()) {
            enter("open.soul_hijacked");
            return;
        }
        if (!CharaHud.inRound()) {
            String username = Minecraft.getInstance().getUser().getName().toLowerCase(java.util.Locale.ROOT);
            for (String name : new String[]{"chara", "frisk", "sans", "asriel", "gaster"}) {
                if (username.contains(name)) {
                    if (CharaMetaMemory.tryAckUtName()) {
                        enter("open.name_" + name);
                        return;
                    }
                    break;
                }
            }
        }
        if (!CharaHud.inRound() && !CharaClientArchive.isSoulless()) {
            if (CharaClientArchive.cleansedCount() > 0) {
                enter("open.cleansed");
                return;
            }
            if (CharaClientArchive.peaceRuns() >= 3
                    && CharaClientArchive.peaceRuns() > CharaClientArchive.genocideRuns() * 2L) {
                enter("open.peace_drift");
                return;
            }
            if (CharaClientArchive.genocideRuns() >= 3
                    && CharaClientArchive.genocideRuns() > CharaClientArchive.peaceRuns()) {
                enter("open.genocide_drift");
                return;
            }
            if (CharaMetaMemory.tone() == CharaMetaMemory.Tone.DEFY) {
                enter("open.defy");
                return;
            }
            if (CharaMetaMemory.tone() == CharaMetaMemory.Tone.BOND) {
                enter("open.bond");
                return;
            }
        }
        String greeting = CharaHud.inRound() ? (CharaHud.isHuman() ? "frisk" : "fallen")
                : CharaClientArchive.isSoulless() ? "soul" : CharaClientArchive.lastEraser() ? "eraser"
                : CharaClientArchive.killedChara() ? "killer" : CharaClientArchive.wasErased() ? "victim" : "new";
        enter("open." + greeting);
    }

    private void enter(String next) {
        scene = next;
        String base = "intro." + next;
        int count = CharaClientArchive.variantCount(base);
        resolvedSceneKey = base;
        if (count > 0) {
            var random = java.util.concurrent.ThreadLocalRandom.current();
            int index = random.nextInt(count);
            if (count > 1 && (base + "." + index).equals(lastSceneKeys.get(base)))
                index = (index + 1 + random.nextInt(count - 1)) % count;
            resolvedSceneKey = base + "." + index;
            lastSceneKeys.put(base, resolvedSceneKey);
        }
        typed = 0;
        hover = -1;
        started = Util.getMillis();
        transientKey = null;
        options = switch (scene) {
            case "peace" -> new String[]{"trust", "draw"};
            case "file" -> new String[]{"forget", "soul"};
            case "ink" -> new String[]{"erase", "keep"};
            case "trust", "draw", "forget", "soul", "erase", "keep" -> new String[]{"promise", "doubt"};
            case "promise", "doubt" -> new String[]{"again", "quiet"};
            case "quiet" -> new String[]{"again"};
            default -> new String[]{"peace", CharaClientArchive.isSoulless() ? "soul" : "file"};
        };
    }

    public int reserve(int available) {
        return 0;
    }

    public boolean isScribbled() {
        if (CharaClientConfig.full() && scene != null && Util.getMillis() - opened >= 4000) scribble();
        return CharaClientConfig.full() && scribbled;
    }

    public boolean isVoidAmbienceActive() {
        return CharaClientConfig.full() && !CharaMetaMemory.inCalm() && scene != null && !minimized;
    }

    private void scribble() {
        if (!CharaClientConfig.full()) return;
        if (!scribbled) {
            CharaMusicClient.glitch(.24F, 1000L);
            CharaMetaMemory.triggerTamper("intro_header", "tamper.intro_header", 2, 1300);
        }
        scribbled = true;
    }

    public void mark(GuiGraphics graphics, int column, int row, int lineWidth, int available) {
        if (!CharaClientConfig.full() || !scribbled || scene == null) return;
        float alpha = Screen.hasAltDown() ? .22F : 1F;
        int length = Math.min(available - 2, lineWidth);
        for (int pixel = 0; pixel < length; pixel += 4) {
            int offset = row + 5 - pixel * 3 / Math.max(1, length) + pixel / 4 % 2;
            graphics.fill(column + pixel, offset, column + pixel + 4, offset + 2, ((int) (255 * alpha) << 24) | 0xCD0924);
        }
    }

    public void margin(GuiGraphics graphics, int column, int row, int available) {
        if (!CharaClientConfig.full()) return;
        CharaFont.fit(graphics, line("margin"), column + 2, row, available - 4,
                Screen.hasAltDown() ? 0x38FF3B4D : 0xFFFF3B4D, false);
    }

    private static String line(String key) {
        return CharaClientArchive.text("intro." + key).getString();
    }

    private int optionCount() {
        return options.length + (scribbled && options.length == 2 && !scene.equals("ink") ? 1 : 0);
    }

    private String choice(int index) { return index == options.length ? "ink" : options[index]; }

    private int hit(double mouseX, double mouseY) {
        if (scene == null || scale <= 0 || mouseX < left || mouseX >= left + width) return -1;
        double row = (mouseY - top) / scale - optionsTop;
        return row >= 0 && row < optionCount() * 12 ? (int) (row / 12) : -1;
    }

    public boolean click(double mouseX, double mouseY, int button) {
        if (!CharaClientConfig.enabled() || CharaMetaMemory.inCalm() || Screen.hasAltDown()) return false;
        if (scene == null || scale <= 0 || mouseX < left || mouseX >= left + width
                || mouseY < top || mouseY >= top + height) return false;
        if (button != 0) return true;
        if (minimized || headerHit(mouseX, mouseY, 0)) {
            if (!minimized) CharaMetaMemory.onDismiss();
            else CharaMetaMemory.onPositiveEngage();
            minimized = !minimized;
            if (!minimized && wasSilenced) {
                wasSilenced = false;
                enter("reopen");
            }
            scale = 0;
            CharaClientArchive.sound(CharaSounds.UI_SELECT);
            return true;
        }
        int index = hit(mouseX, mouseY);
        if (index < 0) {
            String plain = CharaFont.plain(CharaClientArchive.text(resolvedSceneKey).getString());
            if ((mouseY - top) / scale >= 8 && (mouseY - top) / scale < optionsTop
                    && Util.getMillis() - started < plain.length() * typingDelay()) {
                if (CharaMetaMemory.onInterrupt() && CharaClientConfig.full()) {
                    slowMockery = true;
                    showTransient("meta.interrupt." + Math.floorMod(CharaMetaMemory.interruptCount() - 1, 3));
                }
                started = Util.getMillis() - plain.length() * typingDelay();
                typed = plain.length();
            }
            return true;
        }
        String next = choice(index);
        CharaClientArchive.sound(CharaSounds.UI_SELECT);
        scribble();
        turns++;
        if (next.equals("again")) enter(turns >= 6 ? "persistent2" : turns >= 4 ? "open.persistent" : "open.again");
        else enter(next);
        if (next.equals("quiet")) {
            CharaMetaMemory.onDismiss();
            wasSilenced = true;
            minimized = true;
            scale = 0;
        }
        return true;
    }

    private long typingDelay() { return slowMockery ? 70L : 32L; }

    private void showTransient(String key) {
        transientKey = key;
        transientUntil = Util.getMillis() + 1300;
    }

    private boolean headerHit(double mouseX, double mouseY, int margin) {
        return mouseX >= left + headerX * scale - margin
                && mouseX < left + (headerX + 14) * scale + margin
                && mouseY >= top + 3 * scale - margin && mouseY < top + 15 * scale + margin;
    }

    private void dodge() {
        dodgeRemaining--;
        dodges++;
        CharaMetaMemory.onDodged();
        showTransient("meta.dodge." + Math.floorMod(CharaMetaMemory.dismissCount() + dodges - 1, 4));
        CharaMetaMemory.triggerTamper("intro_header", "tamper.intro_header", 2, 1300);
    }

    public void render(GuiGraphics graphics, int column, int row, int available, int panelH,
                       int peaceRowY, int mouseX, int mouseY) {
        if (!CharaClientConfig.enabled() || CharaMetaMemory.inCalm() || scene == null || panelH < 34 || available < 34) {
            scale = 0;
            return;
        }
        long now = Util.getMillis(), elapsed = now - started;
        int right = column + available - 8, bottom = row + panelH - 8;
        if (minimized) {
            scale = 1;
            width = height = 18;
            left = right - width;
            top = bottom - height;
            graphics.pose().pushPose();
            graphics.flush();
            RenderSystem.setShaderColor(1, 1, 1, Screen.hasAltDown() ? .22F : 1F);
            graphics.pose().translate(left, top, 110);
            box(graphics, 0, 0, width, height);
            HEART.draw(graphics, 0, 9, 9, .68F + .08F * (float) Math.sin(now / 180.0));
            graphics.pose().popPose();
            graphics.flush();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            return;
        }
        var font = Minecraft.getInstance().font;
        int logical = Math.clamp(available * 58 / 100, 178, 224);
        int textX = 9, textW = logical - textX - 19;
        String speech = CharaClientArchive.text(resolvedSceneKey).getString();
        String plain = CharaFont.plain(speech);
        String transientSpeech = transientKey != null && now < transientUntil
                ? CharaClientArchive.text(transientKey).getString() : null;
        int speechH = font.wordWrapHeight(CharaFont.text(plain), textW);
        if (transientSpeech != null)
            speechH = Math.max(speechH, font.wordWrapHeight(CharaFont.text(CharaFont.plain(transientSpeech)), textW));
        optionsTop = 8 + speechH + 6;
        int boxH = optionsTop + optionCount() * 12 + 8;
        scale = Math.min(1F, Math.min((available - 16F) / logical, (panelH - 16F) / boxH));
        width = Math.round(logical * scale);
        height = Math.round(boxH * scale);
        int targetY = bottom - height;
        if (scribbled && peaceRowY != Integer.MIN_VALUE
                && (turns < 2 || scene.equals("ink") || scene.equals("erase") || scene.equals("keep"))) {
            targetY = peaceRowY + 2 * (font.lineHeight + 2) + 1;
        }
        float glide = 1F - (float) Math.exp((lastFrame - now) / 105.0);
        lastFrame = now;
        curX = Math.clamp(curX + (right - width - curX) * glide, column + 8, right - width);
        curY = Math.clamp(curY + (targetY - curY) * glide, row + 8, bottom - height);
        left = Math.round(curX);
        top = Math.round(curY);
        headerX = Math.max(9, logical - 16 - dodges * 30);
        boolean headerHot = !Screen.hasAltDown() && headerHit(mouseX, mouseY, 4);
        if (CharaClientConfig.full() && headerHot && !headerHovered && dodgeRemaining > 0) {
            dodge();
            headerX = Math.max(9, logical - 16 - dodges * 30);
            headerHot = headerHit(mouseX, mouseY, 4);
        }
        headerHovered = headerHot;
        int hot = Screen.hasAltDown() ? -1 : hit(mouseX, mouseY);
        if (hot != hover && hot >= 0) CharaClientArchive.sound(CharaSounds.UI_HOVER);
        hover = hot;
        graphics.pose().pushPose();
        graphics.flush();
        RenderSystem.setShaderColor(1, 1, 1, Screen.hasAltDown() ? .22F : 1F);
        graphics.pose().translate(left, top, 110);
        graphics.pose().scale(scale, scale, 1);
        box(graphics, 0, 0, logical, boxH);
        graphics.drawString(font, "[-]", headerX, 5, -1, false);
        int count = (int) Math.min(plain.length(), elapsed / typingDelay());
        for (; typed < count; typed++) CharaDialogueOverlay.voice(plain.charAt(typed), CharaSounds.TXT_CHARA);
        graphics.drawWordWrap(font, CharaFont.rich(transientSpeech == null ? speech : transientSpeech,
                transientSpeech == null ? count : -1), textX, 8, textW, -1);
        for (int index = 0; index < optionCount(); index++) {
            int optionTop = optionsTop + index * 12;
            if (index == hot) HEART.draw(graphics, 0, 15, optionTop + 4, .5F);
            CharaFont.fit(graphics, line("ask." + choice(index)), 26, optionTop, logical - 34,
                    index == hot ? 0xFFFFFF00 : 0xFFFFA82E, false);
        }
        graphics.pose().popPose();
        graphics.flush();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }
}
