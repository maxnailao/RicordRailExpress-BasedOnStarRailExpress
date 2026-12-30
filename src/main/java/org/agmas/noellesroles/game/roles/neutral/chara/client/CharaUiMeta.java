package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.client.gui.screen.PlayerStatsScreen;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaReplay;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;

import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientConfig.*;

public final class CharaUiMeta {
    private static final int INK = 0xFFD92339;
    private static final java.util.Map<net.minecraft.client.gui.screens.Screen, Long> screenSeeds = new java.util.WeakHashMap<>();
    private static long screenSeed() {
        var screen = mc().screen;
        return screen == null ? 0L : screenSeeds.computeIfAbsent(screen,
                ignored -> java.util.concurrent.ThreadLocalRandom.current().nextLong());
    }
    private static Component variant(String base) {
        return CharaClientArchive.text(CharaClientArchive.pickVariantKey(base, screenSeed()));
    }
    private static boolean bellCut;
    private static net.minecraft.client.gui.screens.Screen mapScreen;
    private static boolean voidMapSoundPlayed;

    static void trackScreen(net.minecraft.client.gui.screens.Screen screen) {
        if (mapScreen != screen) {
            mapScreen = screen;
            voidMapSoundPlayed = false;
        }
    }

    private static final java.util.Map<net.minecraft.client.gui.screens.Screen, Long> lobbyWhisperStarts =
            new java.util.WeakHashMap<>();

    public static void renderTitleScreenWhisper(GuiGraphics g, int width, int height, boolean waitingForContinue, float intro) {
        if (!enabled() || CharaMetaMemory.inCalm() || !CharaSoulFile.existsLocal()) return;
        String base = waitingForContinue ? "title_whisper.waiting" : "title_whisper.menu";
        if (CharaClientArchive.variantCount(base) == 0
                && !net.minecraft.client.resources.language.I18n.exists("message.noellesroles.chara." + base)) base = "title_whisper";
        var line = variant(base);
        int color = full() ? 0xCFD92339 : 0x35D92339;
        int top = waitingForContinue
                ? Math.round(height * (.27F + (.102F - .27F) * intro))
                        + Math.clamp(Math.round(height * (.112F + (.070F - .112F) * intro)), 12, 104) + 15 : 8;
        int maxWidth = waitingForContinue ? width - 32 : Math.max(16, width * 2 / 3 - 16);
        float scale = Math.min(1F, Math.max(16, maxWidth) / (float) Math.max(1, mc().font.width(line)));
        int left = waitingForContinue ? Math.round((width - mc().font.width(line) * scale) / 2)
                : Math.max(8, Math.round(width - 12 - mc().font.width(line) * scale));
        g.pose().pushPose();
        try {
            g.pose().translate(left, top, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(mc().font, line, 0, 0, color, false);
        } finally {
            g.pose().popPose();
        }
        if (full()) {
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.setColor(1, 1, 1, .32F);
            try {
                CharaSprite.HEART.draw(g, 0, Math.max(3, left - 9), top + 4, .45F);
            } finally {
                g.setColor(1, 1, 1, 1);
                com.mojang.blaze3d.systems.RenderSystem.disableBlend();
            }
        }
    }

    public static void renderLoadingWhisper(GuiGraphics g, int width, int height) {
        if (!enabled() || CharaMetaMemory.inCalm()
                || !(CharaSoulFile.existsLocal() || CharaClientArchive.isSoulless()
                || CharaClientArchive.isLastRoundErased())) return;
        var screen = mc().screen;
        if (screen == null) return;
        var line = variant("loading_whisper");
        // 原有提示占据下方黑边中央，私语贴着最底部，保持两行分离。
        drawWhisper(g, line, width, Math.max(0, height - 9), .8F, full() ? 0xBBD92339 : 0x35D92339);
    }

    public static void renderLobbyMenuWhisper(GuiGraphics g, int width, int height) {
        if (!enabled() || CharaMetaMemory.inCalm()
                || !(CharaClientArchive.isSoulless() || CharaClientArchive.isLastRoundErased())) return;
        var line = variant("menu_welcome");
        if (!full()) {
            drawWhisper(g, line, width, 8, 1F, 0x35D92339);
            return;
        }
        var screen = mc().screen;
        if (screen == null) return;
        long now = Util.getMillis();
        long started = lobbyWhisperStarts.computeIfAbsent(screen, ignored -> now);
        long age = Math.floorMod(now - started, 14_000L);
        if (age >= 3400L) return;
        float progress = Math.min(1F, age / 850F);
        float fade = Math.min(1F, Math.min(age / 180F, (3400 - age) / 500F));
        int color = (Math.round(230 * fade) << 24) | 0xD92339;
        if ((color >>> 24) < 4) return;
        CharaFont.overwrite(g, "RICORD RAIL EXPRESS", line.getString(), progress, age,
                width / 2, 8, 1F, color, false, width - 80);
    }

    private static void drawWhisper(GuiGraphics g, Component line, int width, int top, float scale, int color) {
        scale = Math.min(scale, Math.max(16, width - 32) / (float) Math.max(1, mc().font.width(line)));
        g.pose().pushPose();
        try {
            g.pose().translate(width / 2F, top, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(mc().font, line, -mc().font.width(line) / 2, 0, color, false);
        } finally {
            g.pose().popPose();
        }
    }

    public static java.util.List<String> appendDebugLine(java.util.List<String> lines) {
        if (!full() || CharaMetaMemory.inCalm()) return lines;
        var state = CharaHud.state();
        int level = state.getInt("lv");
        String intrusion;
        if (CharaHud.inRound() && level >= 7) {
            intrusion = level >= 19 ? "§c§lLV: 19  |  ERASE: READY  |  =)"
                    : "§cLV: " + level + "  |  SOULS: " + state.getInt("souls")
                            + "/" + state.getInt("threshold") + "  |  =)";
        } else if (CharaClientArchive.isSoulless()) {
            intrusion = "§cSOUL: ABSENT [962]  |  =)";
        } else {
            return lines;
        }
        var result = new java.util.ArrayList<>(lines);
        result.add(intrusion);
        return result;
    }

    public static boolean isCharaOverwriteBody(String rawReason) {
        return "noellesroles:chara_overwrite".equals(rawReason);
    }

    public static Component formatCorpseDeathReason(String rawReason, Component original) {
        if (!isCharaOverwriteBody(rawReason) || !full() || CharaMetaMemory.inCalm()) return original;
        long phase = Util.getMillis() % 2200L;
        if (phase < 240L) return CharaFont.text("999999").withColor(0xFFFF1E36);
        if (phase < 480L) return CharaClientArchive.text("corpse_overwritten_tag").copy().withColor(0xFFFF263E);
        return original;
    }

    public static Component corpseOverwriteAside(String rawReason) {
        return corpseOverwriteAside(rawReason, 0);
    }

    public static Component corpseOverwriteAside(String rawReason, int bodyId) {
        return isCharaOverwriteBody(rawReason) && enabled() && !CharaMetaMemory.inCalm()
                ? CharaClientArchive.text(CharaClientArchive.pickVariantKey("corpse_overwrite_aside", bodyId)) : null;
    }

    public static void renderCorpseOverwriteAside(GuiGraphics g, Font font, String rawReason, int centerX, int y) {
        var aside = corpseOverwriteAside(rawReason);
        if (aside != null) g.drawString(font, aside, centerX - font.width(aside) / 2, y, 0xFFD92339, false);
    }

    private static boolean viewingOwnStats() {
        return mc().screen instanceof PlayerStatsScreen screen && mc().player != null
                && mc().player.getUUID().equals(screen.getTargetPlayerUuid());
    }

    public static Component formatStatsValue(String statKey, String rawValue) {
        if (!full() || CharaMetaMemory.inCalm() || !CharaClientArchive.isSoulless()
                || statKey == null || !viewingOwnStats() || Util.getMillis() % 10_000L >= 500L) return null;
        if (statKey.endsWith(".total_kills")) return CharaFont.text("999").withColor(0xFFFF1E36);
        if (statKey.endsWith(".total_games_played")) return CharaFont.text("LV 20").withColor(0xFFFF263E);
        return null;
    }

    public static void renderStatsFooter(GuiGraphics g, int width, int height) {
        if (!enabled() || CharaMetaMemory.inCalm() || !CharaClientArchive.isSoulless() || !viewingOwnStats()) return;
        var line = variant("stats_footer");
        g.drawString(mc().font, line, (width - mc().font.width(line)) / 2, height - 14, 0xAAFF2B42, false);
    }

    public static boolean shouldShowVoteRefugeeTease(String modeResultId) {
        return full() && !CharaMetaMemory.inCalm() && CharaClientArchive.isSoulless()
                && modeResultId != null && modeResultId.toLowerCase(java.util.Locale.ROOT).contains("refugee");
    }

    public static void renderVoteRefugeeTease(GuiGraphics g, Font font, String modeResultId,
                                              int centerX, int y, int maxWidth) {
        if (!shouldShowVoteRefugeeTease(modeResultId) || maxWidth < 24) return;
        String line = variant("vote_refugee_tease").getString();
        int w = Math.min(maxWidth, font.width(CharaFont.text(line)) + 24);
        int left = centerX - w / 2;
        g.fill(left, y - 2, left + w, y + 12, 0xE51C050A);
        CharaSprite.HEART.draw(g, 0, left + 7, y + 4, .45F);
        CharaFont.fit(g, line, left + 15, y, w - 19, 0xFFFF263E, false);
    }

    public static void onNoteEdited(String[] rows) {
        if (!full() || CharaMetaMemory.inCalm() || rows == null
                || !(CharaClientArchive.isSoulless() || CharaHud.inRound())) return;
        String text = java.util.Arrays.stream(rows).filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.joining("\n")).toLowerCase(java.util.Locale.ROOT);
        if (containsNoteWord(text, "chara", "frisk", "962", "无魂")) noteReaction("name");
        if (containsNoteWord(text, "对不起", "抱歉", "sorry")) noteReaction("sorry");
        if (containsNoteWord(text, "reset", "erase", "重置", "抹除")) noteReaction("reset");
    }

    private static boolean containsNoteWord(String text, String... words) {
        for (String word : words) if (text.contains(word)) return true;
        return false;
    }

    private static void noteReaction(String group) {
        if (CharaScreenSensor.matchNoteGroup(group))
            CharaDialogueOverlay.sayPassiveCorner("meta.note." + group, 45_000L);
    }

    private static Minecraft mc() { return Minecraft.getInstance(); }
    private static String id() { return mc().getUser().getName(); }
    private static boolean running() {
        return enabled() && mc().player != null && GameUtils.isGameRunning(mc().player);
    }

    static void atmosphere(CompoundTag tag) {
        CharaMusicClient.setPublicTier(tag.getInt("charaTier"));
        bellCut = tag.getBoolean("bellCut");
    }

    static void reset() {
        bellCut = false;
        mapScreen = null;
        voidMapSoundPlayed = false;
    }

    private static void cracks(GuiGraphics g, int x, int y, int w, int h, int color) {
        for (int i = 0; i < Math.min(24, h); i++) {
            int dx = i / 3 + (i / 4 % 2 == 0 ? i % 4 : 4 - i % 4);
            g.fill(x + dx, y + i, x + dx + 2, y + i + 1, color);
            g.fill(x + w - dx - 2, y + h - i - 1, x + w - dx, y + h - i, color);
            if (i > 8 && i < 16) g.fill(x + i - 5, y + i, x + i - 4, y + i + 1, color);
        }
    }

    private static final java.util.Set<net.minecraft.client.gui.screens.Screen> hoveredCards =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    public static void renderCharaRoleCardOverlay(GuiGraphics g, SRERole role, boolean hovered,
            int x, int y, int w, int h, String hoverKey) {
        if (role != ModRoles.CHARA || !full() || CharaMetaMemory.inCalm()) return;
        cracks(g, x, y, w, h, 0xA78B1126);
        if (!hovered) return;
        var screen = mc().screen;
        if (screen != null && hoveredCards.add(screen)) {
            CharaMusicClient.glitch(.18F, 2500L);
            CharaDialogueOverlay.react(hoverKey);
        }
        long phase = Math.floorMod(Util.getMillis() + screenSeed(), 2371L);
        if (phase >= 105) return;
        int left = x + (w >= 74 && h >= 22 ? 25 : 4);
        int top = y + (h - mc().font.lineHeight) / 2;
        g.fill(left, top - 1, x + w - 3, top + mc().font.lineHeight + 1, 0xFF180409);
        var label = CharaFont.text(phase < 73 ? "=)" : "Chara");
        g.drawString(mc().font, label, (left + x + w - 3 - mc().font.width(label)) / 2, top, 0xFFFF243C, false);
    }

    public static void renderRecordedBadge(GuiGraphics g, int right, int top) {
        if (!full() || CharaMetaMemory.inCalm()) return;
        long phase = Math.floorMod(Util.getMillis() + screenSeed(), 2851L);
        if (phase >= 145) return;
        var badge = CharaFont.text(phase < 90 ? "=)" : "999");
        int left = right - mc().font.width(badge);
        g.fill(left - 2, top - 1, right + 1, top + 9, 0xEB180409);
        g.drawString(mc().font, badge, left, top, 0xFFFF243C, false);
    }

    public static void renderDeductionBookFooter(GuiGraphics g, int bookX, int bookY, int bookWidth, int bookHeight, float scale) {
        if (!enabled() || CharaMetaMemory.inCalm()) return;
        g.pose().pushPose();
        g.pose().translate(bookX, bookY, 0);
        drawWhisper(g, CharaClientArchive.text("cross.detective_book_footer"), bookWidth,
                bookHeight - Math.round(13 * scale), .68F * scale, full() ? 0x8FBA1832 : 0x66BA1832);
        g.pose().popPose();
    }

    static void renderControlCracks(GuiGraphics g) {
        if (!enabled() || CharaMetaMemory.inCalm()) return;
        double pulse = .5 + .5 * Math.sin(Util.getMillis() * .004);
        int alpha = (int) ((full() ? 36 : 16) * (1 + pulse));
        int width = g.guiWidth(), height = g.guiHeight();
        cracks(g, 0, 0, width, height, alpha << 24 | 0xFF243C);
        cracks(g, 0, height / 2 - 19, width, 38, alpha << 24 | 0xFF243C);
    }

    public static boolean isErasedRecordAccent(String winningTeam) {
        return enabled() && CharaReplay.isErasedWinner(winningTeam);
    }

    public static void matchRecordCard(GuiGraphics g, String winningTeam, int x, int y, int w, int h) {
        if (full() && CharaReplay.isErasedWinner(winningTeam)) cracks(g, x, y, w, h, 0x75950817);
    }

    public static void matchRecordPanel(GuiGraphics g, String winningTeam, int x, int y, int w, int h) {
        if (!isErasedRecordAccent(winningTeam)) return;
        g.renderOutline(x, y, w, h, 0x65950817);
        if (!full()) return;
        cracks(g, x, y, w, h, 0x75950817);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.setColor(1, 1, 1, .18F);
        try {
            CharaSprite.HEART_BREAK.draw(g, 0, x + w - 22, y + h - 18, .85F);
        } finally {
            g.setColor(1, 1, 1, 1);
            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        }
    }

    public static Component matchRecordFooter(String winningTeam) {
        return full() && CharaReplay.isErasedWinner(winningTeam)
                ? CharaReplay.crimsonPixel("message.noellesroles.chara.replay.record_peek", false) : null;
    }

    public static void meeting(GuiGraphics g, int x, int y, int w, int h) {
        if (full() && bellCut && running()) cracks(g, x, y, w, h, INK);
    }

    public static void note(GuiGraphics g, int x, int y, int panelH) {
        if (full() && CharaClientArchive.isSoulless()) {
            CharaSprite.HEART.draw(g, 0, x + 14, y + panelH - 16, .5F);
            g.drawString(mc().font, CharaClientArchive.text("ink"), x + 22, y + panelH - 20, 0x65BD2334, false);
        }
    }

    public static void scar(GuiGraphics g, int x, int y, int size, boolean self, boolean settled) {
        if (!self || !settled || !full() || !CharaClientArchive.isSoulless()) return;
        CharaPeace.cross(g, x, y, size, size);
        CharaSprite.HEART_BREAK.draw(g, 0, x + size - 4, y + size - 4, .6F);
    }

    public static void paper(GuiGraphics g, int x, int y, int width, float scale) {
        if (!full() || !CharaClientArchive.isLastRoundErased()) return;
        cracks(g, x, y, width, (int) (50 * scale), 0xCC890813);
        g.pose().pushPose();
        g.pose().translate(x, y, 1);
        g.pose().scale(scale, scale, 1);
        g.fill(46, 16, 254, 31, 0xFF28060B);
        g.drawCenteredString(mc().font, variant(CharaClientArchive.isLastRoundHijacked() ? "paper_hijack" : "paper"), 150, 19, 0xFFFF3343);
        g.pose().popPose();
    }

    public static Component map(GuiGraphics g, int index, int count, int x, int y, int w, int h) {
        if (!full() || !CharaClientArchive.isLastRoundErased() || count == 0) return null;
        if (index != Math.floorMod(id().hashCode(), count)) return null;
        trackScreen(mc().screen);
        if (!voidMapSoundPlayed) {
            voidMapSoundPlayed = true;
            CharaMusicClient.glitch(.22F, 1500L);
        }
        cracks(g, x, y, w, h, 0x75950817);
        CharaSprite.HEART_BREAK.draw(g, 0, x + 14, y + h - 14, .75F);
        return CharaFont.text("THE VOID");
    }

    public static void role(GuiGraphics g, SRERole role, boolean focused, int x, int y, int w, int h) {
        if (!enabled() || role == null || role != ModRoles.CHARA) return;
        if (full()) {
            cracks(g, x, y, w, h, INK);
            g.fill(x + 6, y + h - 4, x + w - 6, y + h - 3, INK);
        }
        if (!focused) return;
        boolean hijacked = CharaClientArchive.isLastRoundHijacked() && CharaClientArchive.isLastRoundErased();
        if (full() && (hijacked || CharaMetaMemory.isTampered("select_badge")
                || (CharaClientArchive.isSoulless() && (Util.getMillis() / 1600L) % 5 == 0))) {
            String badge = hijacked ? CharaClientArchive.text(CharaClientArchive.pickVariantKey("tamper.select_badge_hijack", screenSeed() + Util.getMillis() / 1600L)).getString() : CharaMetaMemory.tamperText("select_badge",
                    CharaClientArchive.text(CharaClientArchive.pickVariantKey("tamper.select_badge", screenSeed() + Util.getMillis() / 1600L)).getString());
            int badgeW = Math.min(w - 12, mc().font.width(badge));
            g.fill(x + w - badgeW - 9, y + 3, x + w - 3, y + 16, 0xE51C050A);
            g.drawString(mc().font, mc().font.plainSubstrByWidth(badge, badgeW),
                    x + w - badgeW - 6, y + 5, 0xFFFF2A42, false);
        }
        String memory = hijacked ? "hijack_void" : CharaClientArchive.isSoulless() ? "soul" : CharaClientArchive.cleansedCount() > 0 ? "cleansed" : CharaClientArchive.wasErased() ? "void"
                : CharaClientArchive.killedChara() ? "killer" : "new";
        var line = CharaClientArchive.text(CharaClientArchive.pickVariantKey("read." + memory, screenSeed()), id());
        int length = mc().font.width(line);
        int left = Math.max(4, Math.min(x + (w - length) / 2, g.guiWidth() - length - 4));
        g.pose().pushPose();
        int top = y + h + 2;
        if (top + 14 > g.guiHeight() - 4) top = y - 15;
        g.pose().translate(0, top, 260);
        g.fill(left - 3, 0, left + length + 3, 13, 0xF219090D);
        g.drawString(mc().font, line, left, 2, 0xFFFF475A);
        g.pose().popPose();
    }

    public static boolean isCharaId(String id) {
        return ModRoles.CHARA.identifier().toString().equals(id);
    }

    public static void onRateUpChange(String id, int oldRate, int newRate) {
        if (!enabled() || !isCharaId(id) || oldRate == newRate) return;
        if (full() && CharaMetaMemory.recordRateUpChange()) {
            CharaMetaMemory.triggerTamper("rateup_pct", "tamper.rateup_pct", 1, 1600);
            CharaClientArchive.sound(CharaSounds.GLITCH_NOISE);
            CharaDialogueOverlay.openRateUpTease();
            return;
        }
        if (newRate == 0) CharaMetaMemory.onZeroRateUp();
        if (newRate == 100) CharaDialogueOverlay.react("ui_rateup_max");
        else if (newRate > oldRate) CharaDialogueOverlay.react("ui_rateup_up", newRate);
        else if (newRate == 0) CharaDialogueOverlay.react("ui_rateup_remove");
        else CharaDialogueOverlay.react("ui_rateup_down", newRate);
    }

    public static void onRateUpClear(boolean hadChara) {
        if (enabled() && hadChara) {
            CharaMetaMemory.onZeroRateUp();
            CharaDialogueOverlay.react("ui_rateup_remove");
        }
    }

    public static void onRateUpToggle(boolean enabled, int charaRate) {
        if (charaRate <= 0) return;
        CharaDialogueOverlay.react(enabled ? "ui_rateup_up" : "ui_rateup_off", charaRate);
    }

    public static void onRateUpViewOpened(boolean enabled, int charaRate) {
        if (enabled && charaRate > 0) CharaDialogueOverlay.react("ui_rateup_view", charaRate);
    }

    public static void onRosterToggle(String id, boolean enabled) {
        if (!CharaClientConfig.enabled() || !isCharaId(id)) return;
        if (!enabled) {
            CharaMetaMemory.onRosterBan();
            CharaMetaMemory.triggerTamper("roster_pill", "tamper.roster_pill", 2, 1800);
            CharaDialogueOverlay.openRosterBan();
        } else {
            CharaMetaMemory.shiftAttitude(2);
            CharaDialogueOverlay.react("ui_roster_on");
        }
    }

    public static void onRosterClear(boolean hadChara) {
        if (hadChara) onRosterToggle(ModRoles.CHARA.identifier().toString(), false);
    }

    public static void onRoleCardPick(SRERole role, boolean locked) {
        if (role != ModRoles.CHARA) return;
        CharaDialogueOverlay.react(locked ? "ui_select_locked" : "ui_select_pick");
    }

    public static void onRoleCardCancel(net.minecraft.resources.ResourceLocation previousRoleId) {
        if (previousRoleId != null && previousRoleId.equals(ModRoles.CHARA.identifier())) {
            CharaDialogueOverlay.react("ui_select_cancel");
        }
    }

    public static void onCustomRolePick(SRERole role) {
        if (role == ModRoles.CHARA) CharaDialogueOverlay.react("ui_select_pick");
    }

    public static void onGamblerPick(SRERole role) {
        if (role == ModRoles.CHARA) CharaDialogueOverlay.react("ui_gambler_pick");
    }

    public static void onMailCleanseChoice(boolean confirmed) {
        CharaDialogueOverlay.react(confirmed ? "ui_mail_burn" : "ui_mail_keep");
    }

    public static void onOptionsOpened() { CharaMetaMemory.resetOptionsIntercept(); }

    public static boolean onOptionsIntensityClick() {
        if (!full() || CharaMetaMemory.inCalm() || CharaMetaMemory.wasOptionsIntercepted()) return false;
        CharaMetaMemory.markOptionsIntercepted();
        CharaMetaMemory.onMuteAttempt();
        CharaMetaMemory.triggerTamper("options_row", "tamper.options_row_title", 2, 2400);
        CharaMetaMemory.triggerTamper("options_header", "tamper.options_header", 2, 1100);
        CharaClientArchive.sound(CharaSounds.GLITCH_NOISE);
        CharaDialogueOverlay.openMuteIntercept();
        return true;
    }

    public static boolean isOptionsHeaderTampered() { return CharaMetaMemory.isTampered("options_header"); }
    public static String tamperOptionsHeader(String orig) { return CharaMetaMemory.tamperText("options_header", orig); }
    public static boolean isOptionsCharaRowTampered() { return CharaMetaMemory.isTampered("options_row"); }
    public static String tamperOptionsRowTitle(String orig) { return CharaMetaMemory.tamperText("options_row", orig); }
    public static String tamperOptionsRowDesc(String orig) {
        return isOptionsCharaRowTampered() ? variant("tamper.options_row_desc").getString() : orig;
    }
    public static String tamperOptionsRowBtn(String orig) {
        return isOptionsCharaRowTampered() ? CharaClientArchive.text(CharaClientArchive.pickVariantKey("tamper.options_row_btn", screenSeed() + Util.getMillis() / 400L)).getString() : orig;
    }
    public static boolean isOptionsBackTampered() { return CharaMetaMemory.isTampered("options_back"); }
    public static String tamperOptionsBack(String orig) { return CharaMetaMemory.tamperText("options_back", orig); }
    public static boolean isIntroHeaderTampered() { return CharaMetaMemory.isTampered("intro_header"); }
    public static String tamperIntroHeader(String orig) { return CharaMetaMemory.tamperText("intro_header", orig); }
    public static boolean isRateUpTampered(String entryId) { return isCharaId(entryId) && CharaMetaMemory.isTampered("rateup_pct"); }
    public static String tamperRateUpPct(String entryId, String orig) {
        return isCharaId(entryId) ? CharaMetaMemory.tamperText("rateup_pct", orig) : orig;
    }

    public static void renderRosterCharaTamper(GuiGraphics g, Font font, int x, int y, int w, int h, boolean on, boolean hovered) {
        if (!full() || !(CharaMetaMemory.isTampered("roster_pill") || (CharaClientArchive.isSoulless() && hovered))) return;
        cracks(g, x, y, w, h, 0x75950817);
        if (!CharaMetaMemory.isTampered("roster_pill")) return;
        String text = CharaMetaMemory.tamperText("roster_pill", "=)");
        int right = x + w - 5;
        int top = y + (h - 14) / 2;
        g.fill(right - 32, top, right, top + 14, 0xFF21060C);
        g.drawCenteredString(font, CharaFont.text(text), right - 16, top + 2, 0xFFFF2A42);
    }

    public static void renderScreenTamperOverlay(GuiGraphics g, int w, int h) {
        float strength = CharaMetaMemory.screenGlitchAlpha();
        if (strength <= 0F) return;
        int alpha = Math.min(0x45, Math.round(0x45 * strength));
        int color = (alpha << 24) | 0xFF1836;
        for (int y = (int) (Util.getMillis() / 15L % 7); y < h; y += 7) g.fill(0, y, w, y + 1, color);
        g.fill(0, 0, w, 2, color);
        g.fill(0, h - 2, w, h, color);
        g.fill(0, 0, 2, h, color);
        g.fill(w - 2, 0, w, h, color);
    }
}
