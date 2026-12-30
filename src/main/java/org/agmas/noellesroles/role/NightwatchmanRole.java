package org.agmas.noellesroles.role;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeath;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role_data.innocence.NightwatchmanRoleData;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 守夜人（Nightwatchman）—— 乘客阵营。
 *
 * <p>
 * 主动技能「庇护」：花费 150 金币、冷却 90 秒，在下一轮黑灯开始前对准一名存活玩家使用。
 * </p>
 * <ul>
 * <li>被庇护者在黑灯期间进入静止状态：{@code MOVE_BANED}（不能移动）、
 * {@code USED_BANED}（不能使用道具/攻击）、{@code INVINCIBLE}（不能被杀）；</li>
 * <li>如果被庇护者自己使用关灯，庇护会被消耗，直接 {@code reset()} 本次黑灯，
 * 并把该玩家的职业身份告诉守夜人；</li>
 * <li>每名玩家只能被同一位守夜人庇护一次。</li>
 * </ul>
 *
 * <p>
 * 「黑灯是否开始」通过世界组件 {@link SREWorldBlackoutComponent} 的
 * {@code isBlackoutActive()} 边沿检测；玩家主动关灯由组件公开字段
 * {@code lastBlackoutTriggeredBy} 识别（商店关灯与午夜狼嚎都会写入该字段）。
 * </p>
 */
public final class NightwatchmanRole extends NormalRole {

    /** 技能金币花费。 */
    public static final int SKILL_COST = 150;
    /** 技能冷却（秒）。 */
    public static final int SKILL_COOLDOWN_SECONDS = 90;

    /** 每个维度的黑灯状态边沿缓存。 */
    private static final Map<ResourceKey<Level>, Boolean> ACTIVE_BLACKOUT = new HashMap<>();
    /** 每个维度上一次识别到的关灯触发者，用于区分“玩家新关灯”和定时事件/旧值。 */
    private static final Map<ResourceKey<Level>, UUID> LAST_BLACKOUT_TRIGGER = new HashMap<>();
    /** 本次黑灯正在受庇护的玩家（死亡事件会查这个集合）。 */
    private static final Set<UUID> PROTECTED_PLAYERS = new HashSet<>();

    public NightwatchmanRole(ResourceLocation id, int color) {
        super(id, color, true, false, MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false);
        setCanSeeCoin(true);
    }

    // ==================== 事件注册 ====================

    /** 由 {@code ModEventsRegister} 调用一次。 */
    public static void registerEvents() {
        ServerTickEvents.END_SERVER_TICK.register(NightwatchmanRole::tickBlackout);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            PROTECTED_PLAYERS.clear();
            ACTIVE_BLACKOUT.clear();
            LAST_BLACKOUT_TRIGGER.clear();
        });
        OnGameEnd.EVENT.register((level, game) -> clearAll(level));
        AllowPlayerDeath.EVENT.register((player, reason) -> allowDeath(player, reason));
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> allowDeath(victim, reason));
    }

    // ==================== 主动技能：庇护 ====================

    public static boolean useShelter(RoleSkillContext context) {
        ServerPlayer player = context.player();
        if (player == null || player.isSpectator()) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        if (game == null || !game.isRunning() || !game.isRole(player, ModRoles.NIGHTWATCHMAN)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }

        SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(player.level());
        if (blackout.isBlackoutActive()) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.nightwatchman.blackout_active")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        ServerPlayer target = context.target() != null
                && player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer candidate
                        ? candidate
                        : null;
        if (target == null) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.nightwatchman.no_target")
                            .withStyle(ChatFormatting.GRAY),
                    true);
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(target)) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.nightwatchman.target_dead")
                            .withStyle(ChatFormatting.GRAY),
                    true);
            return false;
        }

        NightwatchmanRoleData data = RoleData.getNullable(NightwatchmanRoleData.class, player);
        if (data == null) {
            return false;
        }
        if (data.hasUsedOn(target.getUUID())) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.nightwatchman.already_sheltered",
                            target.getDisplayName()).withStyle(ChatFormatting.GRAY),
                    true);
            return false;
        }

        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
        if (shop.balance < SKILL_COST) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.nightwatchman.not_enough_money",
                            String.valueOf(SKILL_COST)).withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        shop.spendCoins(SKILL_COST, MoneyFlow.ExpenseType.SKILL);
        if (!data.shelter(target.getUUID())) {
            // 理论上不会走到这里；失败则退款
            shop.addToBalance(SKILL_COST);
            return false;
        }

        player.displayClientMessage(
                Component.translatable("message.noellesroles.nightwatchman.sheltered",
                        target.getDisplayName()).withStyle(ChatFormatting.GOLD),
                false);
        return true;
    }

    // ==================== 黑灯监听 ====================

    private static void tickBlackout(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(level);
            if (blackout == null) {
                continue;
            }
            ResourceKey<Level> key = level.dimension();
            boolean active = blackout.isBlackoutActive();
            boolean wasActive = ACTIVE_BLACKOUT.getOrDefault(key, false);

            if (!wasActive && active) {
                onBlackoutStart(level, blackout);
            } else if (wasActive && !active) {
                onBlackoutEnd(level, blackout);
            }
            // onBlackoutStart 可能把本次黑灯取消掉，这里必须重新判断
            if (blackout.isBlackoutActive()) {
                tickProtection(level);
            }
        }
    }

    private static void onBlackoutStart(ServerLevel level, SREWorldBlackoutComponent blackout) {
        ResourceKey<Level> key = level.dimension();
        UUID trigger = blackout.lastBlackoutTriggeredBy;
        UUID previous = LAST_BLACKOUT_TRIGGER.get(key);
        boolean freshPlayerTrigger = trigger != null && !trigger.equals(previous);
        LAST_BLACKOUT_TRIGGER.put(key, trigger);

        // 1) 被庇护者自己关灯：消耗庇护，直接取消本次黑灯并揭示身份
        if (freshPlayerTrigger) {
            for (Watcher watcher : watchers(level)) {
                UUID pending = watcher.data().pendingShelter();
                if (!trigger.equals(pending)) {
                    continue;
                }
                watcher.data().clearPendingShelter();
                blackout.reset();
                clearBlackoutVision(level);
                LAST_BLACKOUT_TRIGGER.put(key, null);
                ACTIVE_BLACKOUT.put(key, false);
                watcher.player().displayClientMessage(
                        Component.translatable("message.noellesroles.nightwatchman.shelter_consumed",
                                nameOf(level, trigger)).withStyle(ChatFormatting.GOLD),
                        false);
                revealIdentity(watcher, level, trigger);
                return;
            }
        }

        // 2) 普通黑灯：所有待庇护目标进入本次黑灯的静止/无敌状态
        for (Watcher watcher : watchers(level)) {
            UUID id = watcher.data().pendingShelter();
            if (id == null) {
                continue;
            }
            ServerPlayer target = level.getServer().getPlayerList().getPlayer(id);
            if (target == null || target.level() != level || !GameUtils.isPlayerAliveAndSurvival(target)) {
                watcher.data().clearPendingShelter();
                continue;
            }
            watcher.data().startActiveProtection();
            PROTECTED_PLAYERS.add(id);
            applyProtection(target);
            watcher.player().displayClientMessage(
                    Component.translatable("message.noellesroles.nightwatchman.protection_started",
                            target.getDisplayName()).withStyle(ChatFormatting.GOLD),
                    false);
        }
        ACTIVE_BLACKOUT.put(key, true);
    }

    private static void onBlackoutEnd(ServerLevel level, SREWorldBlackoutComponent blackout) {
        ResourceKey<Level> key = level.dimension();
        // 效果本身只续 1 秒，黑灯结束后会很快自然过期；不主动 removeEffect，
        // 避免把其它职业预先挂上的 INVINCIBLE / MOVE_BANED 一起删掉。
        for (ServerPlayer player : level.players()) {
            PROTECTED_PLAYERS.remove(player.getUUID());
        }
        PROTECTED_PLAYERS.removeIf(uuid -> {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
            return player == null || player.level() == level;
        });
        for (Watcher watcher : watchers(level)) {
            watcher.data().clearActiveProtection();
        }
        // 自然结束会保留 lastBlackoutTriggeredBy（MVP 统计要用）；reset() 会清空它
        if (blackout.lastBlackoutTriggeredBy == null) {
            LAST_BLACKOUT_TRIGGER.put(key, null);
        }
        ACTIVE_BLACKOUT.put(key, false);
    }

    /** 黑灯持续期间定时续上效果，避免黑灯被延长或效果被其他系统清掉。 */
    private static void tickProtection(ServerLevel level) {
        if (level.getGameTime() % 5L != 0L) {
            return;
        }
        for (Watcher watcher : watchers(level)) {
            UUID id = watcher.data().activeShelterTarget();
            if (id == null) {
                continue;
            }
            ServerPlayer target = level.getServer().getPlayerList().getPlayer(id);
            if (target == null || target.level() != level || !GameUtils.isPlayerAliveAndSurvival(target)) {
                watcher.data().clearActiveProtection();
                PROTECTED_PLAYERS.remove(id);
                continue;
            }
            PROTECTED_PLAYERS.add(id);
            applyProtection(target);
        }
    }

    private static void applyProtection(ServerPlayer target) {
        // 短时长 + 高频续期：黑灯一结束，最多 1 秒内效果自然消失；
        // 同时不会覆盖其它来源更长的同类效果。
        int duration = 20;
        target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, duration, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, duration, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, duration, 0, false, false, false));
    }

    /** 取消黑灯时把已经施加的失明/黑暗也一并移除，让“立刻无效”在画面上成立。 */
    private static void clearBlackoutVision(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            player.removeEffect(MobEffects.BLINDNESS);
            player.removeEffect(MobEffects.DARKNESS);
        }
    }

    private static void revealIdentity(Watcher watcher, ServerLevel level, UUID targetId) {
        ServerPlayer target = level.getServer().getPlayerList().getPlayer(targetId);
        if (target == null) {
            return;
        }
        SRERole role = SREGameWorldComponent.KEY.get(level).getRole(target);
        Component roleName = role == null
                ? Component.translatable("message.noellesroles.nightwatchman.unknown_role")
                : RoleUtils.getRoleName(role).withColor(role.color());
        watcher.player().displayClientMessage(
                Component.translatable("message.noellesroles.nightwatchman.identity",
                        target.getDisplayName(), roleName).withStyle(ChatFormatting.GOLD),
                false);
    }

    // ==================== 死亡否决 / 清理 ====================

    /** 受庇护玩家在黑灯期间不能被击杀；掉下列车沿用 INVINCIBLE 的既有口径。 */
    public static boolean sheltered(Player player) {
        return PROTECTED_PLAYERS.contains(player.getUUID());
    }

    public static void removeShelter(ServerPlayer player) {
        if (!PROTECTED_PLAYERS.remove(player.getUUID())) return;
        for (Watcher watcher : watchers(player.serverLevel())) {
            if (player.getUUID().equals(watcher.data().activeShelterTarget())) watcher.data().clearActiveProtection();
        }
    }

    private static boolean allowDeath(Player player, ResourceLocation deathReason) {
        if (!PROTECTED_PLAYERS.contains(player.getUUID())) {
            return true;
        }
        return deathReason != null && GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason);
    }

    private static void clearAll(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            PROTECTED_PLAYERS.remove(player.getUUID());
        }
        PROTECTED_PLAYERS.removeIf(uuid -> {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
            return player == null || player.level() == level;
        });
        for (Watcher watcher : watchers(level)) {
            watcher.data().clearActiveProtection();
        }
        ACTIVE_BLACKOUT.put(level.dimension(), false);
        LAST_BLACKOUT_TRIGGER.put(level.dimension(), null);
    }

    // ==================== 辅助 ====================

    private static List<Watcher> watchers(ServerLevel level) {
        List<Watcher> result = new ArrayList<>();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (game == null) {
            return result;
        }
        for (ServerPlayer player : level.players()) {
            if (!game.isRole(player, ModRoles.NIGHTWATCHMAN)) {
                continue;
            }
            NightwatchmanRoleData data = RoleData.getNullable(NightwatchmanRoleData.class, player);
            if (data != null) {
                result.add(new Watcher(player, data));
            }
        }
        return result;
    }

    private static Component nameOf(ServerLevel level, UUID uuid) {
        ServerPlayer target = level.getServer().getPlayerList().getPlayer(uuid);
        return target != null ? target.getDisplayName() : Component.literal(String.valueOf(uuid));
    }

    private record Watcher(ServerPlayer player, NightwatchmanRoleData data) {
    }
}
