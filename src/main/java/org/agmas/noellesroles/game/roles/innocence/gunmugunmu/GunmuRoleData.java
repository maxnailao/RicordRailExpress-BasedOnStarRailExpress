package org.agmas.noellesroles.game.roles.innocence.gunmugunmu;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.ModRoles;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 只向旁观客户端同步外观效果，金币和目击名单由服务端管理。 */
public final class GunmuRoleData extends SimpleRoleData {
    public static final int NORMAL = -1, HIDDEN = 0, FACE = 1, MASK = 2;
    private static final int COST = 150, SCARE = 100, MASK_TIME = 200;
    private static final List<Holder<MobEffect>> PASSIVES = List.of(
            ModEffects.FOOTSTEP_VANISH, ModEffects.USED_BANED, ModEffects.VOICE_SILENCE,
            ModEffects.CHAT_BAN, ModEffects.MOOD_DRAIN_IMMUNITY, ModEffects.INFINITE_STAMINA);
    private final Map<Holder<MobEffect>, MobEffectInstance> owned = new HashMap<>();
    private final Set<UUID> startled = new HashSet<>();
    private int phase = NORMAL;
    private long end;

    public GunmuRoleData(RoleDataContext context) {
        super(context);
    }

    public static int form(Player p) {
        var effect = p.getEffect(ModEffects.GUNMU_FORM);
        // 对局死亡会切换旁观模式，玩家实体本身仍可能存活。
        if (effect == null || effect.getDuration() <= 0 || !p.isAlive() || p.isSpectator()
                || !SREGameWorldComponent.getInstance(p).isRunning()) return NORMAL;
        return effect.getAmplifier();
    }

    public static boolean restricted(Player p) {
        int f = form(p);
        return f == HIDDEN || f == FACE;
    }

    public static boolean ready(Player p) {
        return form(p) == HIDDEN || (form(p) == NORMAL && SREPlayerShopComponent.KEY.get(p).balance >= COST);
    }

    public static Component status(Player p) {
        var effect = p.getEffect(ModEffects.GUNMU_FORM);
        if (effect == null) return Component.translatable("hud.noellesroles.gunmugunmu.cost", COST);
        if (effect.getAmplifier() == HIDDEN) return Component.translatable("hud.noellesroles.gunmugunmu.hidden");
        return Component.translatable(effect.getAmplifier() == FACE
                ? "hud.noellesroles.gunmugunmu.face" : "hud.noellesroles.gunmugunmu.mask",
                (effect.getDuration() + 19) / 20);
    }

    private boolean eligible() {
        var game = SREGameWorldComponent.getInstance(player);
        return game.isRunning() && game.isRole(player, ModRoles.GUNMUGUNMU)
                && player.isAlive() && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player);
    }

    private boolean atLeastHalf() {
        var game = SREGameWorldComponent.getInstance(player);
        int total = game.getStartingPlayerCount();
        if (total <= 0) total = game.getPlayerCount();
        return GameUtils.getAlivePlayerCount(player.level()) * 2 >= total;
    }

    public boolean cast() {
        if (!(player instanceof ServerPlayer sp) || !eligible()) return false;
        updatePhase(sp);
        if (phase == FACE || phase == MASK) return false;
        if (phase == NORMAL) {
            var shop = SREPlayerShopComponent.KEY.get(player);
            if (shop.balance < COST) {
                player.displayClientMessage(Component.translatable("message.noellesroles.insufficient_funds"), true);
                return false;
            }
            shop.spendCoins(COST, MoneyFlow.ExpenseType.SKILL);
            switchTo(sp, MASK, MASK_TIME);
        } else {
            switchTo(sp, FACE, SCARE);
        }
        return true;
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) return;
        if (!eligible()) {
            clear();
            return;
        }
        updatePhase(sp);
        if (phase == HIDDEN || phase == FACE) {
            for (var effect : PASSIVES) maintain(effect);
            if (phase == HIDDEN) maintain(MobEffects.INVISIBILITY);
            var mood = SREPlayerMoodComponent.KEY.get(player);
            if (mood.getMood() < 1) mood.setMood(1);
        }
        if (phase == FACE || (phase == MASK && end - sp.level().getGameTime() > MASK_TIME - SCARE)) {
            scareViewers(sp);
        }
    }

    private void updatePhase(ServerPlayer sp) {
        long now = sp.level().getGameTime();
        boolean early = atLeastHalf();
        int next = early ? (phase == FACE && now < end ? FACE : HIDDEN)
                : (phase == MASK && now < end ? MASK : NORMAL);
        if (next != phase) switchTo(sp, next, 0);
        else if (phase != NORMAL) {
            var marker = sp.getEffect(ModEffects.GUNMU_FORM);
            if (marker == null || marker.getAmplifier() != phase
                    || (phase == HIDDEN && marker.getDuration() <= 10)) show(sp);
        }
    }

    private void switchTo(ServerPlayer sp, int next, int duration) {
        startled.clear();
        if (next != HIDDEN) release(MobEffects.INVISIBILITY);
        if (next == NORMAL || next == MASK) PASSIVES.forEach(this::release);
        phase = next;
        end = sp.level().getGameTime() + duration;
        show(sp);
    }

    private void show(ServerPlayer sp) {
        // 切换等级前移除旧标记，避免原版把较弱效果压在隐藏队列里。
        var previous = sp.getEffect(ModEffects.GUNMU_FORM);
        // 死亡时其他逻辑可能已经移除了服务端效果，仍需通知跟踪者清除外观。
        if (phase == NORMAL || (previous != null && previous.getAmplifier() != phase)) {
            sp.removeEffect(ModEffects.GUNMU_FORM);
            var remove = new ClientboundRemoveMobEffectPacket(sp.getId(), ModEffects.GUNMU_FORM);
            PlayerLookup.tracking(sp).forEach(p -> p.connection.send(remove));
        }
        if (phase == NORMAL) return;
        int duration = phase == HIDDEN ? 60 : (int) (end - sp.level().getGameTime());
        var effect = new MobEffectInstance(ModEffects.GUNMU_FORM, duration, phase, false, false, false);
        sp.addEffect(effect);
        var packet = new ClientboundUpdateMobEffectPacket(sp.getId(), effect, false);
        PlayerLookup.tracking(sp).forEach(p -> p.connection.send(packet));
    }

    // 短效续期，不接管其他来源已有的同类效果。
    private void maintain(Holder<MobEffect> type) {
        var current = player.getEffect(type);
        if (current != null && (current != owned.get(type) || current.getDuration() > 5)) return;
        var effect = new MobEffectInstance(type, 25, 0, false, false, false);
        if (player.addEffect(effect)) owned.put(type, player.getEffect(type));
    }

    private void release(Holder<MobEffect> type) {
        var effect = owned.remove(type);
        if (effect != null && player.getEffect(type) == effect && effect.getAmplifier() == 0
                && !effect.isInfiniteDuration() && effect.getDuration() <= 25) player.removeEffect(type);
    }

    private void scareViewers(ServerPlayer sp) {
        for (ServerPlayer viewer : PlayerLookup.tracking(sp)) {
            if (viewer == sp || startled.contains(viewer.getUUID()) || !viewer.isAlive()
                    || viewer.hasEffect(ModEffects.PLAYER_ISOLATION) || viewer.hasEffect(MobEffects.BLINDNESS)
                    || !GameUtils.isPlayerAliveAndSurvival(viewer)) continue;
            var direction = sp.getEyePosition().subtract(viewer.getEyePosition()).normalize();
            if (viewer.getLookAngle().dot(direction) < 0.7071 || !viewer.hasLineOfSight(sp)) continue;
            startled.add(viewer.getUUID());
            sp.serverLevel().playSound(null, viewer.getX(), viewer.getY(), viewer.getZ(),
                    NRSounds.GUNMU_SCREAM, SoundSource.PLAYERS, 0.32f, 1f);
            var v = viewer.getDeltaMovement();
            viewer.setDeltaMovement(v.x, 0.42, v.z);
            viewer.hurtMarked = true;
            viewer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 1));
        }
    }

    // 客户端直接读取同步的形态效果和剩余时间。
    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {}

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {}

    @Override
    public void clear() {
        if (player instanceof ServerPlayer sp && (phase != NORMAL || sp.hasEffect(ModEffects.GUNMU_FORM))) {
            switchTo(sp, NORMAL, 0);
        }
    }
}
