package org.agmas.noellesroles.scene;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.HashMap;
import java.util.Map;

final class SandstormEffects {
    private static final Map<ServerPlayer, SandstormEffects> PLAYERS = new HashMap<>();
    private final Applied blindness = new Applied(MobEffects.BLINDNESS, 0);
    private final Applied slow = new Applied(MobEffects.MOVEMENT_SLOWDOWN, 1);
    private int exposure;

    static void tick(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
                remove(player);
                continue;
            }
            var effects = PLAYERS.computeIfAbsent(player, ignored -> new SandstormEffects());
            boolean outside = level.canSeeSky(player.blockPosition().above());
            effects.blindness.refresh(player);
            if (outside) {
                effects.slow.refresh(player);
                if (++effects.exposure == 40) {
                    effects.exposure = 0;
                    MapStatusBarRuntime.forceAddThirst(player, -1);
                    if (!BlizzardManager.isSandstormActive()) return;
                }
            } else {
                effects.slow.remove(player);
            }
        }
    }

    static void remove(ServerPlayer player) {
        var effects = PLAYERS.remove(player);
        if (effects != null) effects.release(player);
    }

    private void release(ServerPlayer player) {
        blindness.remove(player);
        slow.remove(player);
    }

    static void pause() {
        PLAYERS.forEach((player, effects) -> effects.release(player));
    }

    static void clear() {
        pause();
        PLAYERS.clear();
    }

    // 原版会就地合并同种药水。技能延长或强化了当前实例后，天气不再拥有它。
    private static final class Applied {
        private final Holder<MobEffect> type;
        private final int amplifier;
        private MobEffectInstance owned;
        private int expires;
        private MobEffectInstance weaker;
        private int replacedAt;

        Applied(Holder<MobEffect> type, int amplifier) {
            this.type = type;
            this.amplifier = amplifier;
        }

        private boolean owns(ServerPlayer player, MobEffectInstance current) {
            return current != null && current == owned && current.getAmplifier() == amplifier
                    && !current.isInfiniteDuration() && current.getDuration() + player.tickCount <= expires;
        }

        void refresh(ServerPlayer player) {
            var current = player.getEffect(type);
            if (current != null && current.getAmplifier() < amplifier) {
                weaker = new MobEffectInstance(current);
                replacedAt = player.tickCount;
            } else if (current != null && (!owns(player, current) || current.getDuration() > 25)) {
                return;
            } else if (current == null) {
                weaker = null;
            }
            var effect = new MobEffectInstance(type, 40, amplifier, false, false, false);
            if (player.addEffect(effect)) {
                owned = player.getEffect(type);
                expires = player.tickCount + 40;
            }
        }

        void remove(ServerPlayer player) {
            if (owns(player, player.getEffect(type))) {
                player.removeEffect(type);
                if (weaker != null) {
                    int left = weaker.getDuration() - (player.tickCount - replacedAt);
                    if (weaker.isInfiniteDuration()) player.addEffect(weaker);
                    else if (left > 0) player.addEffect(new MobEffectInstance(type, left, weaker.getAmplifier(),
                            weaker.isAmbient(), weaker.isVisible(), weaker.showIcon()));
                }
            }
            weaker = null;
            owned = null;
        }
    }
}
