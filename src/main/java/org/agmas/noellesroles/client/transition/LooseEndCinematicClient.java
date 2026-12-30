package org.agmas.noellesroles.client.transition;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientConfig;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaGenocideHud;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.transition.LooseEndAwakenPayload;
import org.agmas.noellesroles.game.transition.LooseEndOmenPayload;
import org.agmas.noellesroles.game.transition.LooseEndPreviewPayload;
import org.agmas.noellesroles.game.transition.RoleTransitionRules;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

import static org.agmas.noellesroles.client.transition.RoleTransitionAnimation.smooth;
import static org.agmas.noellesroles.client.transition.RoleTransitionSoundPlayer.play;

public final class LooseEndCinematicClient {
    static final ResourceLocation BLOOD_FLAG = Noellesroles.id("hud/mood_loose_end");
    private static final ResourceLocation BUTCHER_FLAG = Noellesroles.id("hud/mood_tufu_morelooseend");
    private static final ResourceLocation LIQUIDATOR_FLAG = Noellesroles.id("hud/mood_qingsuanzhe_morelooseend");
    static final int BURST_MS = 3600;
    static final int LOCAL_LOCK_MS = 1320;
    private static final int CLIMB_MS = 10_000;
    static final int HEARTBEAT_MS = 570;

    private static ClientLevel world;
    private static GameStatus phase = GameStatus.INACTIVE;
    private static boolean countdown;
    private static boolean previewCountdown;
    private static boolean hijackPreview;
    private static boolean hijackOmen, hijackBurst, cutPlayed;
    private static long glitchUntil, nextGlitch;
    static final int REWIND_MS = 2200;
    private static long rewindAt;
    private static boolean rewindLoadPending;
    private static String rewindSubtitle;
    private static int rewindFrom, rewindTo;

    public static void hijackState(net.minecraft.nbt.CompoundTag tag) {
        syncContext(Minecraft.getInstance());
        hijackOmen = tag.getBoolean("refugeeHijackOmen");
        glitchUntil = nextGlitch = 0;
    }

    public static void charaRewindState(net.minecraft.nbt.CompoundTag tag) {
        var client = Minecraft.getInstance();
        syncContext(client);
        long now = Util.getMillis();
        if (world == null || client.player == null || rewindAt != 0 && now - rewindAt < REWIND_MS) return;
        rewindAt = now;
        burstAt = localBurstAt = omenAt = 0;
        finalRole = null;
        setMoodDockHeld(false);
        String kind = tag.getBoolean("refugeeHijackRewind") ? "hijack" : tag.getString("charaRewindKind");
        rewindSubtitle = Component.translatable("hijack".equals(kind)
                ? "hud.noellesroles.chara.hijack_rewind_sub"
                : "hud.noellesroles.chara.genocide_rewind_sub." + kind).getString();
        rewindFrom = tag.contains("charaRewindFromSec") ? tag.getInt("charaRewindFromSec") : -1;
        rewindTo = tag.contains("charaRewindToSec") ? tag.getInt("charaRewindToSec") : -1;
        rewindLoadPending = CharaClientConfig.enabled();
        if (rewindLoadPending) play(client, CharaSounds.TIME_TEAR, .92F, .78F);
    }

    private static int hijackBurstDuration() {
        return localPreview ? 2500 : 1050;
    }

    public static boolean hijackBannerVisible() {
        return hijackBurst && burstAt != 0 && Util.getMillis() - burstAt < hijackBurstDuration();
    }

    static boolean glitch(long now) {
        return now < glitchUntil && !pausedCountdown && CharaClientConfig.enabled();
    }
    private static boolean blockedCountdown;
    private static boolean pausedCountdown;
    private static boolean leftBroken;
    private static boolean rightBroken;
    private static int totalMs;
    private static int heartbeatSecond;
    private static long deadlineMs;
    private static long heldMs;
    private static long heartbeatAt;
    private static long chainLeftAt;
    private static long chainRightAt;
    private static long omenAt;
    private static int omenMs;
    private static boolean omenPreview;
    private static boolean omenPlayed;
    private static long burstAt;
    private static long localBurstAt;
    private static boolean localPreview;
    private static boolean moodDockHeld;
    private static SRERole countdownRole;
    private static ResourceLocation oldFlag;
    private static ResourceLocation finalFlag;
    private static ResourceLocation finalRole;
    private static ResourceLocation previewOld;
    private static ResourceLocation previewNew;
    private static String burstTitle;
    private static String burstSubtitle;
    private static int titleWidth;
    private static int subtitleWidth;

    private LooseEndCinematicClient() {
    }

    public static void register() {
        LooseEndRiftWorldRenderer.register();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            clear();
            world = null;
            phase = GameStatus.INACTIVE;
        });
        ClientPlayNetworking.registerGlobalReceiver(LooseEndOmenPayload.ID, (payload, context) -> {
            var client = context.client();
            syncContext(client);
            if (phase == GameStatus.ACTIVE) {
                beginOmen(Util.getMillis(), payload.durationMs(), false);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(LooseEndAwakenPayload.ID,
                (payload, context) -> awaken(context.client(), payload, Util.getMillis()));
        ClientPlayNetworking.registerGlobalReceiver(LooseEndPreviewPayload.ID,
                (payload, context) -> beginPreview(context.client(), payload));
        ClientTickEvents.END_CLIENT_TICK.register(LooseEndCinematicClient::tick);
        OnGameFinishedClient.EVENT.register(LooseEndCinematicClient::clear);
        HudRenderCallback.EVENT.register((graphics, delta) -> {
            if (!(Minecraft.getInstance().screen instanceof ChatScreen)) {
                renderOverlay(graphics);
            }
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof ChatScreen) {
                ScreenEvents.afterRender(screen).register((renderedScreen, graphics, mouseX, mouseY, tickDelta) -> {
                    if (renderedScreen instanceof ChatScreen && client.screen == renderedScreen) {
                        renderOverlay(graphics);
                    }
                });
            }
        });
    }

    private static void renderOverlay(GuiGraphics graphics) {
        if (rewindAt == 0 && !countdown && omenAt == 0 && burstAt == 0 && localBurstAt == 0) {
            return;
        }
        var client = Minecraft.getInstance();
        if (client.level != world || client.player == null || client.options.hideGui) {
            return;
        }
        graphics.flush();
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 4000.0F);
        try {
            long now = Util.getMillis();
            if (rewindAt != 0 && now - rewindAt < REWIND_MS) {
                LooseEndCinematicHud.rewind(graphics, client.font, now - rewindAt, rewindSubtitle, rewindFrom, rewindTo);
                return;
            }
            if (omenAt != 0 && now - omenAt < omenMs) {
                LooseEndCinematicHud.omen(graphics, now - omenAt);
            }
            if (countdown && !isYieldingToCharaRefugeeHud()) {
                LooseEndCinematicHud.countdown(graphics, client.font, oldFlag, remaining(now), totalMs,
                        now, heartbeatAt, leftBroken, rightBroken, chainLeftAt, chainRightAt);
            }
            if (hijackBannerVisible()) {
                LooseEndCinematicHud.hijack(graphics, client.font, now - burstAt, burstTitle, titleWidth,
                        burstSubtitle, subtitleWidth, localPreview, localBurstAt != 0);
            } else if (!hijackBurst && burstAt != 0 && now - burstAt < BURST_MS) {
                LooseEndCinematicHud.burst(graphics, client.font, now - burstAt, burstTitle, titleWidth,
                        burstSubtitle, subtitleWidth, bannerTop());
            }
            if (!hijackBurst && localBurstAt != 0 && now - localBurstAt < LOCAL_LOCK_MS) {
                LooseEndCinematicHud.lock(graphics, finalFlag, now - localBurstAt);
            }
        } finally {
            graphics.flush();
            graphics.pose().popPose();
        }
    }

    private static void beginPreview(Minecraft client, LooseEndPreviewPayload payload) {
        syncContext(client);
        if (client.player == null || world == null) {
            return;
        }
        clear();
        long now = Util.getMillis();
        previewOld = payload.oldRoleId();
        hijackPreview = payload.charaHijack();
        previewNew = payload.newRoleId();
        LooseEndCinematicHud.measureTimer(client.font);
        int duration = Math.clamp(payload.durationMs(), 4000, 60_000);
        beginCountdown(TMMRoles.getRole(previewOld), duration, duration, now, true);
    }

    private static void beginCountdown(SRERole role, int total, long left, long now, boolean preview) {
        stopCountdown();
        countdown = true;
        previewCountdown = preview;
        countdownRole = role;
        oldFlag = HudMoodRenderer.getMoodIconByTeam(role);
        totalMs = Math.max(1, total);
        deadlineMs = now + left;
        OptimizedTextRenderer.INSTANCE.markTickDirty();
    }

    private static void beginOmen(long now, int duration, boolean preview) {
        omenAt = now;
        omenMs = Math.clamp(duration, 1, 3000);
        omenPreview = preview;
        omenPlayed = false;
    }

    private static void awaken(Minecraft client, LooseEndAwakenPayload payload, long now) {
        syncContext(client);
        if (client.player == null || world == null || !payload.preview() && phase != GameStatus.ACTIVE) {
            return;
        }
        boolean local = client.player.getUUID().equals(payload.targetUuid());
        if (payload.preview()) {
            clear();
        }
        hijackBurst = payload.charaHijack();
        cutPlayed = false;
        localPreview = payload.preview();
        if (local) {
            hijackOmen = false;
            stopCountdown();
            var role = TMMRoles.getRole(payload.newRoleId());
            finalRole = payload.newRoleId();
            finalFlag = ModRoles.BUTCHER_LOOSE_END_ID.equals(finalRole) ? BUTCHER_FLAG
                    : ModRoles.LIQUIDATOR_LOOSE_END_ID.equals(finalRole) ? LIQUIDATOR_FLAG : BLOOD_FLAG;
            localBurstAt = now;
            setMoodDockHeld(!localPreview);
            if (!hijackBurst && role != null) {
                RoleTransitionClient.looseEndIdentity(client, role, now, localPreview);
            }
        }
        omenAt = 0;
        burstAt = now;
        burstTitle = Component.translatable("title.stupid_express.refugee.active").getString();
        burstSubtitle = Component.translatable("title.stupid_express.refugee.subtlte.active").getString();
        titleWidth = client.font.width(burstTitle);
        subtitleWidth = client.font.width(burstSubtitle);
        if (hijackBurst && !CharaClientConfig.enabled()) return;
        LooseEndRiftWorldRenderer.add(world, payload.x(), payload.y(), payload.z(), now);
        play(client, SoundEvents.WITHER_SPAWN, 0.65F, local ? 0.48F : 0.35F);
        play(client, SoundEvents.GENERIC_EXPLODE.value(), 0.63F, local ? 0.51F : 0.33F);
        play(client, SoundEvents.CHAIN_BREAK, 0.78F, local ? 0.49F : 0.30F);
    }

    private static void tick(Minecraft client) {
        syncContext(client);
        if (client.player == null || world == null) {
            return;
        }
        long now = Util.getMillis();
        if (!previewCountdown && phase == GameStatus.ACTIVE) {
            updateRealCountdown(client, now);
        }
        if (countdown) {
            long left = remaining(now);
            if (!pausedCountdown && rewindAt == 0) {
                countdownCues(client, left, now);
            }
            if (previewCountdown && left == 0) {
                var player = client.player;
                awaken(client, new LooseEndAwakenPayload(player.getUUID(), previewOld, previewNew,
                        player.getX(), player.getY(), player.getZ(), true, hijackPreview), now);
            }
        }
        if (omenAt != 0) {
            if (now - omenAt >= omenMs || !omenPreview && !hasPendingOmen()) {
                omenAt = 0;
            } else if (!omenPlayed) {
                omenPlayed = true;
                play(client, SoundEvents.CHAIN_BREAK, 0.56F, 0.24F);
                play(client, SoundEvents.AMBIENT_BASALT_DELTAS_MOOD.value(), 0.7F, 0.23F);
            }
        }
        if (rewindAt != 0) {
            long age = now - rewindAt;
            if (age >= REWIND_MS) rewindAt = 0;
            else if (rewindLoadPending && age >= 400) {
                rewindLoadPending = false;
                if (CharaClientConfig.enabled()) play(client, CharaSounds.LOAD, .96F, .62F);
            }
        }
        if (hijackBurst && burstAt != 0 && now - burstAt >= 420 && !cutPlayed) {
            cutPlayed = true;
            if (CharaClientConfig.enabled()) {
                float gain = CharaClientConfig.full() ? 1F : .42F;
                play(client, CharaSounds.CUT_BUTTON, 1F, .85F * gain);
                play(client, CharaSounds.HEAVY_DAMAGE, 1F, .72F * gain);
                play(client, CharaSounds.GLITCH_NOISE, 1F, .42F * gain);
                CharaGenocideHud.triggerInvert(.95F);
            }
        }
        if (burstAt != 0 && now - burstAt >= (hijackBurst ? hijackBurstDuration() : BURST_MS)) {
            burstAt = 0;
        }
        if (finalRole != null && !localPreview
                && !finalRole.equals(roleId(SREGameWorldComponent.KEY.get(world).getRole(client.player)))) {
            clear();
        } else if (localBurstAt != 0 && now - localBurstAt >= (hijackBurst ? hijackBurstDuration() : LOCAL_LOCK_MS)) {
            localBurstAt = 0;
            setMoodDockHeld(false);
        }
        if (finalRole != null && !RoleTransitionClient.hasLooseEndIdentity()) {
            finalRole = null;
        }
        LooseEndRiftWorldRenderer.tick(world, client.player.getX(), client.player.getY(), client.player.getZ(), now);
    }

    private static void updateRealCountdown(Minecraft client, long now) {
        var player = client.player;
        if (!player.isSpectator() && !countdown) {
            blockedCountdown = false;
            return;
        }
        var refugee = RefugeeComponent.KEY.get(world);
        var uuid = player.getUUID();
        long due = refugee.getRevivalTime(uuid);
        if (due < 0 || !player.isSpectator()
                || !WorldModifierComponent.KEY.get(world).isModifier(uuid, SEModifiers.REFUGEE)) {
            if (countdown) {
                stopCountdown();
            }
            blockedCountdown = false;
            return;
        }
        var actual = SREGameWorldComponent.KEY.get(world).getRole(player);
        if (countdown && actual != countdownRole) {
            stopCountdown();
            blockedCountdown = true;
        }
        if (blockedCountdown) {
            return;
        }
        long left = Math.max(0, (due - world.getGameTime()) * 50);
        boolean frozen = refugee.isCharaRewindActive() || client.isPaused() || SREGameTimeComponent.KEY.get(world).isTimeFrozen();
        if (!countdown) {
            LooseEndCinematicHud.measureTimer(client.font);
            var visible = actual == null ? null : TMMRoles.getRole(RoleTransitionRules.captureOldDisplayRole(player, actual));
            beginCountdown(actual, refugee.getTotalTicks(uuid) * 50, left, now, false);
            oldFlag = HudMoodRenderer.getMoodIconByTeam(visible);
            heldMs = left;
        }
        if (frozen) {
            if (!pausedCountdown) {
                heldMs = remaining(now);
                heartbeatAt = chainLeftAt = chainRightAt = 0;
            }
        } else if (pausedCountdown || Math.abs(left - remaining(now)) > 170) {
            // Keep interpolation continuous between irregular world ticks and re-anchor on an actual clock jump.
            deadlineMs = now + left;
        }
        pausedCountdown = frozen;
    }

    private static boolean hasPendingOmen() {
        var entries = RefugeeComponent.KEY.get(world).getPendingRevivals();
        long limit = world.getGameTime() + 65;
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            if (!entry.isRevive() && entry.getRevivalTime() <= limit) {
                return true;
            }
        }
        return false;
    }

    private static void countdownCues(Minecraft client, long left, long now) {
        if ((previewCountdown ? hijackPreview : hijackOmen) && left <= 25000 && left > 0
                && CharaClientConfig.enabled() && now >= nextGlitch) {
            boolean full = CharaClientConfig.full();
            glitchUntil = now + (full ? 190 + now % 90 : 155);
            nextGlitch = now + (left > 10000 ? 950 + left / 16 : 390 + left / 26) * (full ? 1 : 2);
            play(client, CharaSounds.GLITCH_NOISE, 1.5F, full ? .105F : .045F);
        }
        int second = (int) ((left + 999) / 1000);
        if (second >= 1 && left <= countdownClimbMs(totalMs) && (heartbeatSecond == 0 || second < heartbeatSecond)) {
            heartbeatSecond = second;
            heartbeatAt = now;
            float tension = Math.max(0F, (5 - second) / 4F);
            float volume = second <= 5 ? 0.51F : 0.22F + (10 - second) * 0.04F;
            play(client, SoundEvents.WARDEN_HEARTBEAT, 0.70F + tension * 0.32F, volume);
            if (second <= 5) {
                play(client, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.71F + tension * 0.24F, 0.16F + tension * 0.12F);
            }
        }
        if (!leftBroken && left <= 4000 && left > 0) {
            leftBroken = true;
            chainLeftAt = now;
            breakChain(client, 0.66F);
        }
        if (!rightBroken && left <= 2000 && left > 0) {
            rightBroken = true;
            chainRightAt = now;
            breakChain(client, 0.78F);
        }
        if (previewCountdown && left <= 3000 && left > 0 && omenAt == 0) {
            beginOmen(now, (int) left, true);
        }
    }

    static int countdownClimbMs(int total) {
        return Math.min(CLIMB_MS, Math.max(1, total * 4 / 5));
    }

    private static void breakChain(Minecraft client, float pitch) {
        play(client, SoundEvents.CHAIN_BREAK, pitch, 0.53F);
        play(client, SoundEvents.ANVIL_LAND, pitch, 0.20F);
    }

    private static long remaining(long now) {
        return pausedCountdown ? heldMs : Math.clamp(deadlineMs - now, 0L, totalMs);
    }

    private static ResourceLocation roleId(SRERole role) {
        return role == null ? null : role.identifier();
    }

    private static void syncContext(Minecraft client) {
        GameStatus status = client.level == null ? GameStatus.INACTIVE
                : SREGameWorldComponent.KEY.get(client.level).getGameStatus();
        if (world != client.level || status != phase && (status == GameStatus.STARTING
                || status == GameStatus.ACTIVE || phase == GameStatus.ACTIVE)) {
            clear();
        }
        world = client.level;
        phase = status;
    }

    private static void stopCountdown() {
        if (countdown) {
            OptimizedTextRenderer.INSTANCE.markTickDirty();
        }
        countdown = previewCountdown = pausedCountdown = leftBroken = rightBroken = false;
        countdownRole = null;
        glitchUntil = nextGlitch = 0;
        heartbeatSecond = 0;
        heartbeatAt = chainLeftAt = chainRightAt = 0;
    }

    private static void clear() {
        hijackPreview = hijackOmen = hijackBurst = false;
        rewindAt = 0;
        rewindLoadPending = false;
        stopCountdown();
        blockedCountdown = false;
        omenAt = burstAt = localBurstAt = 0;
        finalRole = previewOld = previewNew = null;
        setMoodDockHeld(false);
        LooseEndRiftWorldRenderer.clear();
        RoleTransitionClient.clearLooseEndIdentity();
    }

    private static void setMoodDockHeld(boolean hold) {
        if (moodDockHeld != hold) {
            moodDockHeld = hold;
            OptimizedTextRenderer.INSTANCE.markTickDirty();
        }
    }

    private static boolean isYieldingToCharaRefugeeHud() {
        return org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientConfig.full()
                && !org.agmas.noellesroles.game.roles.neutral.chara.client.CharaMetaMemory.inCalm()
                && org.agmas.noellesroles.game.roles.neutral.chara.client.CharaHud.isNativeCharaRefugeeCountdown();
    }

    public static boolean isHandlingRefugeeCountdown() {
        return countdown && world == Minecraft.getInstance().level && !isYieldingToCharaRefugeeHud();
    }

    static boolean isHoldingMoodDock() {
        return moodDockHeld && world == Minecraft.getInstance().level;
    }

    private static int bannerTop() {
        return Math.max(hijackBurst ? 40 : 15, StatusBarHUD.getInstance().getOccupiedBottomEdge() + 7);
    }

    static int bannerBottom() {
        return burstAt == 0 ? 0 : bannerTop() + LooseEndCinematicHud.BANNER_HEIGHT + 8;
    }

    public static float cameraShake(float partialTick) {
        if (rewindAt != 0) {
            if (!CharaClientConfig.full() || world != Minecraft.getInstance().level) return 0;
            return .65F * (1F - smooth((Util.getMillis() - rewindAt) / 200F));
        }
        if ((hijackBurst && burstAt != 0 || countdown && (previewCountdown ? hijackPreview : hijackOmen))
                && !CharaClientConfig.full()) return 0;
        if (burstAt == 0 && heartbeatAt == 0 && localBurstAt == 0) {
            return 0;
        }
        if (world != Minecraft.getInstance().level) {
            return 0;
        }
        long now = Util.getMillis();
        float pulse = heartbeatAt == 0 || heartbeatSecond > 5 ? 0F
                : 1.5F * (1F - smooth((now - heartbeatAt) / 240F));
        float scene = burstAt == 0 ? 0F : 2.1F * (1F - smooth((now - burstAt) / 510F));
        float personal = localBurstAt == 0 ? 0F : 4.2F * (1F - smooth((now - localBurstAt) / 640F));
        return Math.max(personal, Math.max(scene, pulse));
    }
}
