package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import java.time.LocalTime;
import java.util.Objects;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.sounds.SoundSource;

/** 只读本机状态的窗口与环境演出，不改变窗口焦点、音量或退出行为。 */
public final class CharaWindowMeta {
    private static String titleDigest;
    private static long blurStartedMs = -1, joinedAtMs = -1;
    private static boolean blurDuringSpeech, volumeZeroTriggered, disconnecting;
    private static double previousVolume = 1;
    private static int clockTicks;

    private CharaWindowMeta() {}

    private static String localizedOr(String key, String fallback) {
        return I18n.exists(key) ? I18n.get(key) : fallback;
    }

    public static String resolveTitle(String baseTitle) {
        if (disconnecting || !CharaClientConfig.full() || CharaMetaMemory.inCalm()) return baseTitle;
        var mc = Minecraft.getInstance();
        long now = Util.getMillis();
        if (CharaCombatOverlay.erasing() || mc.screen instanceof CharaEraseChoiceScreen) return "ERASE";
        if (CharaEffects.isGenocideActive()) return localizedOr("message.noellesroles.chara." + CharaClientArchive.pickVariantKey("window.genocide", now / 25_000L), baseTitle);
        if (CharaHud.inRound() && !CharaHud.isHuman() && now % 28_000L < 3500L)
            return baseTitle + " - LV " + CharaHud.state().getInt("lv") + " =)";
        if ((CharaClientArchive.isSoulless() || mc.level == null && CharaSoulFile.existsLocal()) && now % 45_000L < 4500L)
            return localizedOr("message.noellesroles.chara." + CharaClientArchive.pickVariantKey("window.soulless", now / 45_000L), baseTitle);
        return baseTitle;
    }

    public static void refreshTitle(Minecraft mc) {
        titleDigest = null;
        if (mc.getWindow() != null) mc.updateTitle();
    }

    public static void onJoinedWorld() {
        disconnecting = false;
        joinedAtMs = Util.getMillis();
        clockTicks = 0;
        volumeZeroTriggered = false;
        blurStartedMs = -1;
    }

    public static void tick(Minecraft mc) {
        if (disconnecting && mc.level == null) disconnecting = false;
        String expected = resolveTitle("");
        if (!Objects.equals(expected, titleDigest) && mc.getWindow() != null) {
            titleDigest = expected;
            mc.updateTitle();
        }
        if (mc.player == null) return;
        double volume = mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).get();
        boolean eligible = CharaClientConfig.full() && !CharaMetaMemory.inCalm()
                && (CharaHud.inRound() || CharaClientArchive.isSoulless() || CharaDialogueOverlay.hasVisibleBubble());
        if (eligible && volume <= 0.001 && (previousVolume > 0.001 || !volumeZeroTriggered)) {
            CharaDialogueOverlay.reactMeta("meta.volume_zero", 300_000L);
            volumeZeroTriggered = true;
        }
        previousVolume = volume;
        if (++clockTicks % 40 != 0 || joinedAtMs < 0 || Util.getMillis() - joinedAtMs < 12_000L
                || !CharaClientConfig.enabled() || CharaMetaMemory.inCalm() || GameUtils.isGameRunning(mc.player)
                || !(CharaClientArchive.isSoulless() || CharaClientArchive.wasErased() || CharaClientArchive.killedChara())) return;
        if (!LocalTime.now().isAfter(LocalTime.of(4, 30)) && CharaMetaMemory.tryConsumeLateNightToday())
            CharaDialogueOverlay.reactMeta("meta.late_night", 60_000L);
    }

    public static void onWindowFocusChanged(boolean focused) {
        var mc = Minecraft.getInstance();
        long now = Util.getMillis();
        if (!focused) {
            if (blurStartedMs < 0) {
                blurStartedMs = now;
                blurDuringSpeech = CharaDialogueOverlay.hasVisibleBubble() || CharaHud.inRound();
            }
            return;
        }
        long away = blurStartedMs < 0 ? 0 : now - blurStartedMs;
        blurStartedMs = -1;
        if (CharaClientConfig.full() && !CharaMetaMemory.inCalm() && away >= 15_000L && mc.player != null
                && (blurDuringSpeech || CharaHud.inRound() || CharaClientArchive.isSoulless()))
            CharaDialogueOverlay.reactMeta(blurDuringSpeech ? "meta.alt_tab_mid" : "meta.alt_tab_lobby", 180_000L);
        blurDuringSpeech = false;
    }

    public static void onScreenshotTaken() {
        var mc = Minecraft.getInstance();
        if (CharaClientConfig.enabled() && !CharaMetaMemory.inCalm() && mc.player != null
                && (CharaHud.inRound() || CharaClientArchive.isSoulless() || CharaDialogueOverlay.hasVisibleBubble()
                || CharaEffects.isGenocideActive() || mc.screen instanceof CharaEraseChoiceScreen))
            CharaDialogueOverlay.reactMeta(CharaClientArchive.isSoulless() ? "meta.screenshot_soulless" : "meta.screenshot", 90_000L);
    }

    public static void onDisconnect(Minecraft mc) {
        if (CharaClientConfig.enabled() && mc.level != null && SREGameWorldComponent.KEY.get(mc.level).isRunning()) {
            String kind = CharaCombatOverlay.erasing() || mc.screen instanceof CharaEraseChoiceScreen ? "erase"
                    : CharaHud.inRound() && CharaHud.state().getBoolean("refugeeHijack") ? "hijack"
                    : CharaHud.inRound() && CharaHud.state().getInt("lv") >= 19 ? "judgement" : "";
            if (!kind.isEmpty()) CharaMetaMemory.markAbandonedFinale(kind);
        }
        disconnecting = true;
        joinedAtMs = blurStartedMs = -1;
        blurDuringSpeech = volumeZeroTriggered = false;
        refreshTitle(mc);
    }
}
