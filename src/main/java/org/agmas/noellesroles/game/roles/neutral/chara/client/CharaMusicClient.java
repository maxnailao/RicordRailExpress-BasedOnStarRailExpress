package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.content.mail.MailboxScreen;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.MomentMusicClient;
import org.agmas.noellesroles.client.screen.RoleIntroduceScreen;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRole;
import static org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds.*;

/** 客户端独占音乐轨；时刻音乐始终拥有抢占权。 */
public final class CharaMusicClient {
    private CharaMusicClient() {}
    private static Track nobodyTrack, pacifistTrack, voidTrack;
    private static long bellNobodyUntilMs, pacifistStartedMs, pacifistPendingUntilMs, lastGlitchMs;
    private static int publicTier;
    private static boolean sawSettlementScreen, pacifistSawInactive;

    private static final class Track extends AbstractTickableSoundInstance {
        float targetVolume, fadeInStep, fadeOutStep;
        boolean fadingOut;

        Track(SoundEvent event, boolean loop, float target) {
            super(event, SoundSource.MASTER, SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
            looping = loop;
            volume = .01F;
            targetVolume = target;
            fadeInStep = target / 20F;
        }

        void fadeOut(int ticks) {
            if (fadingOut) return;
            fadingOut = true;
            fadeOutStep = Math.max(.002F, volume / ticks);
        }

        @Override public void tick() {
            volume = Mth.approach(volume, fadingOut ? 0 : targetVolume, fadingOut ? fadeOutStep : fadeInStep);
            if (fadingOut && volume <= .002F) stop();
        }

        void stopImmediately() {
            stop();
            Minecraft.getInstance().getSoundManager().stop(this);
        }
    }

    public static void onBellNobodyCame(int ticks) {
        bellNobodyUntilMs = Util.getMillis() + ticks * 50L;
    }

    public static void setPublicTier(int tier) { publicTier = tier; }

    private static Track play(SoundEvent event, boolean loop, float volume) {
        var track = new Track(event, loop, volume);
        Minecraft.getInstance().getSoundManager().play(track);
        return track;
    }

    private static boolean masterAudible(Minecraft client) {
        return client != null && client.options.getSoundSourceVolume(SoundSource.MASTER) > 0F;
    }

    public static void startPacifistWin() {
        if (!CharaClientConfig.enabled() || pacifistTrack != null) return;
        // CharaRole 的 OnGameEnd 注册早于 MomentManager，局末时刻清空包可能稍晚抵达。
        if (MomentMusicClient.current() != null) {
            pacifistPendingUntilMs = Util.getMillis() + 2000L;
            return;
        }
        launchPacifistWin(Minecraft.getInstance());
    }

    private static void launchPacifistWin(Minecraft client) {
        pacifistPendingUntilMs = 0;
        if (!CharaClientConfig.enabled() || MomentMusicClient.current() != null
                || pacifistTrack != null || !masterAudible(client)) return;
        stopInRoundMusic();
        pacifistStartedMs = Util.getMillis();
        sawSettlementScreen = pacifistSawInactive = false;
        pacifistTrack = play(CHARA_PACIFIST_WIN, false, CharaClientConfig.full() ? .52F : .36F);
    }

    public static void cutPacifistImmediately() {
        pacifistPendingUntilMs = 0;
        if (pacifistTrack != null) pacifistTrack.stopImmediately();
        pacifistTrack = null;
        Minecraft.getInstance().getSoundManager().stop(CHARA_PACIFIST_WIN.getLocation(), SoundSource.MASTER);
    }

    private static boolean settlement(Minecraft client) {
        return client.screen instanceof io.wifi.starrailexpress.client.gui.settlement.RoundSettlementScreen;
    }

    public static void tick(Minecraft client) {
        CharaUiMeta.trackScreen(client.screen);
        if (client.level == null || client.player == null) { reset(true); return; }
        boolean active = SREGameWorldComponent.KEY.get(client.level).getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE;
        boolean moment = MomentMusicClient.current() != null;
        long now = Util.getMillis();
        if (pacifistTrack != null) {
            if (pacifistTrack.isStopped() || !client.getSoundManager().isActive(pacifistTrack)) pacifistTrack = null;
            else {
                if (settlement(client)) sawSettlementScreen = true;
                if (!active) pacifistSawInactive = true;
                // 结算事件的通知可能先于世界状态同步抵达。
                if (!CharaClientConfig.enabled() || moment || sawSettlementScreen && !settlement(client)
                        || active && (pacifistSawInactive || now - pacifistStartedMs > 3000)
                        || now - pacifistStartedMs >= 45_000L) pacifistTrack.fadeOut(16);
            }
        }
        if (moment) {
            // 时刻轨已由另一入口启动，硬停才能保证没有交叠的一个 tick。
            stopInRoundMusic();
            if (pacifistTrack != null) cutPacifistImmediately();
            return;
        }
        if (pacifistPendingUntilMs > 0) {
            if (now <= pacifistPendingUntilMs) launchPacifistWin(client);
            else pacifistPendingUntilMs = 0;
        }
        boolean enabled = CharaClientConfig.enabled();
        boolean choice = client.screen instanceof CharaEraseChoiceScreen;
        boolean blocked = CharaEffects.isGenocideActive() || CharaCombatOverlay.erasing();
        boolean meta = CharaClientArchive.isSoulless() && !blocked
                && (client.screen instanceof MailboxScreen mail && mail.isViewingGhostMail()
                || client.screen instanceof RoleIntroduceScreen intro && intro.isVoidAmbienceActive());
        float voidVolume = !enabled ? 0 : choice ? (CharaClientConfig.full() ? .48F : .30F)
                : meta ? (CharaClientConfig.full() ? .22F : .14F) : 0;
        float nobodyVolume = 0;
        if (enabled && active && !blocked && !choice && !settlement(client) && voidVolume == 0 && pacifistTrack == null) {
            if (now < bellNobodyUntilMs) nobodyVolume = CharaClientConfig.full() ? .42F : .28F;
            else if (CharaHud.inRound() && CharaHud.state().getInt("lv") >= 13 && CharaHud.state().getInt("lv") < 19)
                nobodyVolume = CharaClientConfig.full() ? .28F : .18F;
            else if (publicTier >= 13 && !(SREGameWorldComponent.KEY.get(client.level).getRole(client.player) instanceof CharaRole)
                    && GameUtils.isPlayerAliveAndSurvival(client.player) && SREWorldBlackoutComponent.KEY.get(client.level).isBlackoutActive())
                nobodyVolume = CharaClientConfig.full() ? .24F : .16F;
        }
        nobodyTrack = update(client, nobodyTrack, CHARA_NOBODY_CAME, nobodyVolume, 7, voidTrack == null && pacifistTrack == null);
        voidTrack = update(client, voidTrack, CHARA_VOID_DIALOGUE, voidVolume, 12, nobodyTrack == null && pacifistTrack == null);
    }

    private static Track update(Minecraft client, Track track, SoundEvent event, float volume, int fadeTicks, boolean free) {
        if (track != null && (track.isStopped() || !client.getSoundManager().isActive(track))) track = null;
        if (track != null) {
            if (volume == 0) track.fadeOut(fadeTicks);
            else {
                track.fadingOut = false;
                track.targetVolume = volume;
            }
        } else if (volume > 0 && free && masterAudible(client)) track = play(event, true, volume);
        return track;
    }

    public static void glitch(float volume, long cooldownMs) {
        long now = Util.getMillis();
        if (!CharaClientConfig.enabled() || now - lastGlitchMs < cooldownMs) return;
        lastGlitchMs = now;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(GLITCH_NOISE, 1F, volume));
    }

    public static void stopInRoundMusic() {
        if (nobodyTrack != null) nobodyTrack.stopImmediately();
        if (voidTrack != null) voidTrack.stopImmediately();
        nobodyTrack = voidTrack = null;
    }

    public static void stopAll() {
        stopInRoundMusic();
        cutPacifistImmediately();
    }

    public static void reset(boolean disconnect) {
        stopInRoundMusic();
        publicTier = 0;
        bellNobodyUntilMs = 0;
        if (disconnect) {
            cutPacifistImmediately();
            lastGlitchMs = 0;
        }
    }
}
