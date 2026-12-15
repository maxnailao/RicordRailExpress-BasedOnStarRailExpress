package org.agmas.noellesroles.scene;

import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.packet.StormStateS2CPacket;
import org.agmas.noellesroles.packet.StormStateS2CPacket.Kind;
import org.agmas.noellesroles.packet.StormStateS2CPacket.Phase;
import org.agmas.noellesroles.utils.ReplayEventLog;

import java.util.concurrent.ThreadLocalRandom;

final class StormCycle {
    private static final int WARNING = 200;
    private final Kind kind;
    private Phase phase = Phase.IDLE;
    private int next = cooldown();
    private int remaining;
    private int duration;
    private boolean paused;

    StormCycle(Kind kind) {
        this.kind = kind;
    }

    private static int cooldown() {
        return ThreadLocalRandom.current().nextInt(1800, 2401);
    }

    boolean active() {
        return phase.active();
    }

    boolean isFinal() {
        return phase == Phase.FINAL;
    }

    int remaining() {
        return remaining;
    }

    int next() {
        return next;
    }

    void delay(int ticks) {
        next += ticks;
    }

    void tick(ServerLevel level, boolean enabled, boolean freeze, int clock) {
        if (paused != freeze) {
            paused = freeze;
            if (paused && kind == Kind.SANDSTORM) SandstormEffects.pause();
            if (phase != Phase.IDLE) sync(level, phase);
        }
        if (paused) return;
        if (!active()) {
            if (phase == Phase.WARNING && (!enabled || next > WARNING)) {
                phase = Phase.IDLE;
                sync(level, phase);
            }
            if (!enabled) return;
            if (--next <= 0) {
                start(level, Phase.STARTED, 400);
            } else if (next <= WARNING) {
                if (phase != Phase.WARNING) {
                    phase = Phase.WARNING;
                    announce(level, phase);
                } else if (next % 20 == 0) sync(level, phase);
            }
            return;
        }

        if (!isFinal()) remaining--;
        if (kind == Kind.SANDSTORM) {
            SandstormEffects.tick(level);
        } else if (isFinal() ? clock % 100 == 0 : (phase == Phase.FORCED ? remaining : clock) % 40 == 0) {
            for (ServerPlayer player : level.players()) {
                if (GameUtils.isPlayerAliveAndSurvival(player)
                        && (isFinal() || level.canSeeSky(player.blockPosition().above()))) {
                    MapStatusBarRuntime.forceAddWarmth(player, -1);
                }
            }
        }
        if (!active()) return;
        if (remaining == 0) finish(level, Phase.ENDED);
        else if (clock % 20 == 0) sync(level, phase);
    }

    boolean start(ServerLevel level, Phase mode, int ticks) {
        if (isFinal() || (active() && mode != Phase.FINAL) || ticks <= 0) return false;
        phase = mode;
        duration = remaining = ticks;
        paused = BlizzardManager.paused(level);
        BlizzardManager.updateBar(level);
        announce(level, phase);
        return true;
    }

    boolean finish(ServerLevel level, Phase reason) {
        boolean visible = phase != Phase.IDLE;
        if (kind == Kind.SANDSTORM) SandstormEffects.clear();
        phase = Phase.IDLE;
        duration = remaining = 0;
        paused = false;
        next = cooldown();
        BlizzardManager.updateBar(level);
        if (reason == Phase.RESET) sync(level, reason);
        else if (visible) announce(level, reason);
        return visible;
    }

    private void announce(ServerLevel level, Phase event) {
        String key = kind.key() + "." + event.key();
        if (event != Phase.WARNING) ReplayEventLog.record("replay.event." + key);
        var message = Component.translatable("message.noellesroles." + key)
                .withStyle(kind == Kind.SANDSTORM ? ChatFormatting.GOLD : ChatFormatting.AQUA);
        for (ServerPlayer player : level.players()) player.sendSystemMessage(message);
        sync(level, event);
    }

    void send(ServerPlayer player) {
        if (phase != Phase.IDLE) ServerPlayNetworking.send(player, packet(phase));
    }

    private StormStateS2CPacket packet(Phase event) {
        return new StormStateS2CPacket(kind, event, event == Phase.WARNING ? next : remaining,
                event == Phase.WARNING ? WARNING : duration, paused);
    }

    private void sync(ServerLevel level, Phase event) {
        var packet = packet(event);
        for (ServerPlayer player : level.players()) ServerPlayNetworking.send(player, packet);
    }
}
