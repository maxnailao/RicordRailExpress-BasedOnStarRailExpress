package org.agmas.noellesroles.game.roles.innocence.mage;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.disguise.EntityDisguise;
import io.wifi.starrailexpress.event.AllowPlayerDeath;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.harpymodloader.events.ResetPlayerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 魔法师（平民阵营）。
 *
 * <p>
 * 「变形术」：打开背包点击一名玩家的头像，花费金币把对方随机变成鸡 / 牛 / 羊 / 猪之一，持续 8 秒。
 * 变形期间目标：<b>无法使用任何道具与技能</b>（{@code USED_BANED} + {@code SKILL_BANED}），
 * 但<b>无敌</b>（死亡被否决，仅「掉下列车」这种环境死亡不受保护）。
 * </p>
 *
 * <p>
 * 设计意图：既能<b>废掉</b>一个杀手 8 秒，也能<b>保护</b>一个队友 8 秒（变成动物期间打不死）。
 * 代价是 175 金币与 100 秒冷却，所以每次都要想清楚用在哪一边。
 * </p>
 *
 * <p>
 * 冷却走统一技能组件的「独立技能状态」（{@link SREAbilityPlayerComponent#getSkillState}），
 * 因此 {@code UnifiedSkillHud} 会自动显示冷却；技能本体由背包选人触发，技能键只给提示。
 * </p>
 */
public class MageRole extends NormalRole {

    /** 变形术技能 id（统一技能系统 + HUD 冷却共用）。 */
    public static final ResourceLocation SKILL_ID = Noellesroles.id("mage_polymorph");

    /** 处于变形术状态的玩家 → 结束时刻（游戏刻）。 */
    private static final Map<UUID, Long> POLYMORPH_UNTIL_TICK = new ConcurrentHashMap<>();

    public MageRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            SRERole.MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }

    // ==================== 配置 ====================

    /** 释放一次变形术的花费（金币）。 */
    public static int skillCost() {
        return Math.max(0, NoellesRolesConfig.instance().mageSkillCost);
    }

    /** 变形持续时长（tick）。 */
    public static int durationTicks() {
        return Math.max(20, NoellesRolesConfig.instance().mageDurationSeconds * 20);
    }

    /** 变形持续时长（秒，用于提示文案）。 */
    public static int durationSeconds() {
        return durationTicks() / 20;
    }

    /** 变形术冷却（tick）。 */
    public static int cooldownTicks() {
        return Math.max(20, NoellesRolesConfig.instance().mageCooldownSeconds * 20);
    }

    // ==================== 事件注册（只注册一次） ====================

    /**
     * 注册魔法师相关的全局事件。
     * <p>
     * 由 {@code ModEventsRegister.registerEvents()} 统一调用一次。
     * </p>
     */
    public static void registerEvents() {
        // 变形期间无敌：所有死亡入口最终都会走 GameMode#killPlayer（含血量归零时的 SpawnMixin 转换），
        // 所以在这里否决即可。掉下列车不保护（与 ModEffects.INVINCIBLE 的口径一致），
        // 否则玩家会被卡在虚空里一直上不来。
        AllowPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (!isPolymorphed(victim)) {
                return true;
            }
            return GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason);
        });
        // 状态是纯局内临时数据：局末 / 玩家重置时清掉，避免带进下一局。
        OnGameEnd.EVENT.register((level, game) -> POLYMORPH_UNTIL_TICK.clear());
        ResetPlayerEvent.EVENT.register(player -> POLYMORPH_UNTIL_TICK.remove(player.getUUID()));
    }

    // ==================== 变形状态查询 ====================

    public static void endPolymorph(ServerPlayer target) {
        if (POLYMORPH_UNTIL_TICK.remove(target.getUUID()) != null) EntityDisguise.clear(target);
    }

    /**
     * 该玩家现在是否处于「被变成动物」的状态（随时惰性清理过期条目）。
     */
    public static boolean isPolymorphed(@Nullable Player player) {
        if (player == null || player.level() == null) {
            return false;
        }
        Long until = POLYMORPH_UNTIL_TICK.get(player.getUUID());
        if (until == null) {
            return false;
        }
        if (player.level().getGameTime() >= until) {
            POLYMORPH_UNTIL_TICK.remove(player.getUUID());
            return false;
        }
        return true;
    }

    // ==================== 技能：变形术 ====================

    /**
     * 随机挑一种动物。
     * <p>
     * 刻意在调用时才取 {@link EntityType} 常量，而不是写成静态数组：静态初始化发生在职业注册期间，
     * 那时实体注册表刚就绪，晚一点取更稳，也不影响任何行为。
     * </p>
     */
    private static EntityType<?> randomAnimal(RandomSource random) {
        EntityType<?>[] animals = new EntityType<?>[] {
                EntityType.CHICKEN,
                EntityType.COW,
                EntityType.SHEEP,
                EntityType.PIG
        };
        return animals[random.nextInt(animals.length)];
    }

    /**
     * 技能就绪（冷却好 & 不在安全期）。客户端也用它来决定头像是否可点。
     */
    public static boolean isSkillReady(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        return SREAbilityPlayerComponent.KEY.get(player).canUseSkill(SKILL_ID);
    }

    /** 技能剩余冷却（tick），客户端画灰显与提示用。 */
    public static int cooldownRemaining(@Nullable Player player) {
        if (player == null) {
            return 0;
        }
        return SREAbilityPlayerComponent.KEY.get(player).getSkillState(SKILL_ID).cooldown;
    }

    /** 钱够不够（客户端灰显用；服务端会再校验一次）。 */
    public static boolean hasEnoughMoney(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        return SREPlayerShopComponent.KEY.get(player).balance >= skillCost();
    }

    /**
     * 把目标玩家随机变成一种动物（服务端权威）。
     * <p>
     * 校验顺序：职业 / 存活 / 安全期 / 冷却 / 目标合法性 / 金币 —— 任何一项不满足都<b>不扣钱、不进冷却</b>。
     *
     * @param caster     施法者（魔法师）
     * @param targetUuid 目标玩家 UUID
     * @return {@code true} 表示真的施法成功
     */
    public static boolean castPolymorph(ServerPlayer caster, UUID targetUuid) {
        if (caster == null || targetUuid == null) {
            return false;
        }
        ServerLevel level = caster.serverLevel();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (game == null || !game.isRunning() || !game.isRole(caster, ModRoles.MAGE)) {
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(caster) || caster.isSpectator()) {
            return false;
        }
        if (caster.hasEffect(ModEffects.SAFE_TIME)) {
            return false;
        }

        SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(caster);
        if (!ability.canUseSkill(SKILL_ID)) {
            // 冷却/安全期：走统一技能的提示（会显示剩余秒数）
            ability.showUnavailableMessage(SKILL_ID);
            return false;
        }

        if (caster.getUUID().equals(targetUuid)) {
            caster.displayClientMessage(
                    Component.translatable("message.noellesroles.mage.target_invalid")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        ServerPlayer target = level.getServer() == null ? null
                : level.getServer().getPlayerList().getPlayer(targetUuid);
        if (target == null || !GameUtils.isPlayerAliveAndSurvival(target) || target.isSpectator()) {
            caster.displayClientMessage(
                    Component.translatable("message.noellesroles.mage.target_invalid")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        if (isPolymorphed(target)) {
            caster.displayClientMessage(
                    Component.translatable("message.noellesroles.mage.target_already_animal")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        int cost = skillCost();
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(caster);
        if (shop.balance < cost) {
            caster.displayClientMessage(
                    Component.translatable("message.noellesroles.mage.not_enough_money",
                            String.valueOf(cost)).withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        int ticks = durationTicks();
        EntityType<?> animal = randomAnimal(level.random);
        // 先应用外观：万一伪装被上游事件否决，就不扣钱、不进冷却。
        if (!EntityDisguise.disguise(target, animal, ticks)) {
            caster.displayClientMessage(
                    Component.translatable("message.noellesroles.mage.cast_failed")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        shop.addToBalance(-cost);
        ability.setSkillCooldown(SKILL_ID, cooldownTicks());
        POLYMORPH_UNTIL_TICK.put(target.getUUID(), level.getGameTime() + ticks);

        // 变形期间：禁止使用道具 / 技能，但无敌。
        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, ticks, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, ticks, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, ticks, 0, false, false, false));

        // 反馈：施法者知道变成了什么，被变形者知道持续时间与被禁用的能力。
        Component animalName = EntityDisguise.displayName(animal);
        caster.displayClientMessage(
                Component.translatable("message.noellesroles.mage.cast_success", target.getDisplayName(), animalName)
                        .withStyle(ChatFormatting.GREEN),
                true);
        target.displayClientMessage(
                Component.translatable("message.noellesroles.mage.transformed", animalName,
                        String.valueOf(durationSeconds())).withStyle(ChatFormatting.GOLD),
                true);

        // 特效只发一次包（ParticleFx 内部一次 sendParticles = 一个包）。
        ParticleFx.burst(level, ParticleTypes.WITCH,
                target.getX(), target.getY() + 0.8D, target.getZ(),
                24, 0.4D, 0.6D, 0.4D, 0.02D);
        level.playSound(null, target.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE,
                SoundSource.PLAYERS, 1.0F, 1.0F);
        level.playSound(null, target.blockPosition(), SoundEvents.EVOKER_CAST_SPELL,
                SoundSource.PLAYERS, 0.8F, 1.2F);
        return true;
    }
}
