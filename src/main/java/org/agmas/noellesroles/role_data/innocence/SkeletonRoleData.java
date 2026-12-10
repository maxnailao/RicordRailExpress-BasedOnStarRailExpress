package org.agmas.noellesroles.role_data.innocence;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.roles.innocence.skeleton.SkeletonRole;
import org.agmas.noellesroles.init.ModEffects;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 骷髅的职业数据：日光自燃计时、持刀提示节流、空手连击记录，外加「无限体力 / 理智不掉 / 骷髅模型」的每 tick 维持。
 *
 * <p>
 * 因为每次转职都会新建一份 RoleData，所以不需要在 {@link #init()} 里重置字段；
 * 连击记录是纯局内临时状态，{@link #clear()} 里清空即可。
 * </p>
 */
public final class SkeletonRoleData extends SimpleRoleData {

    /** 「理智不掉」效果的持续时长（tick）：故意不用永久时长，角色数据被丢弃时它会自己过期。 */
    private static final int MOOD_IMMUNITY_DURATION = 120;

    /** 剩余时长低于这个值就续一次，避免每 tick 重复 addEffect 触发同步包。 */
    private static final int MOOD_IMMUNITY_REFRESH_BELOW = 40;

    /** 已连续暴露在日光下的 tick 数。 */
    private int sunTicks;

    /** 距离下一次「持刀提示」还有多少 tick。 */
    private int hintCooldown;

    /** 攻击者 UUID → 时间窗口内的有效空手命中时刻（游戏刻）。 */
    private final Map<UUID, ArrayDeque<Long>> punchHistory = new HashMap<>();

    public SkeletonRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public void init() {
        if (player instanceof ServerPlayer serverPlayer) {
            SkeletonRole.ensureSkeletonDisguise(serverPlayer);
        }
    }

    @Override
    public void clear() {
        punchHistory.clear();
        sunTicks = 0;
        hintCooldown = 0;
        if (player instanceof ServerPlayer serverPlayer) {
            SkeletonRole.clearSkeletonDisguise(serverPlayer);
        }
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            // 死亡（旁观）后不累计任何计时，复活后重新计时。
            sunTicks = 0;
            return;
        }
        Level level = serverPlayer.level();
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        // ---------- 被动：模型 / 无限体力由职业构造参数负责，这里维持理智与模型 ----------
        SkeletonRole.ensureSkeletonDisguise(serverPlayer);
        keepFullSanity(serverPlayer);

        // ---------- 白天自燃 ----------
        if (tickSunburn(serverPlayer, serverLevel)) {
            // 本 tick 已经自燃身亡，别再给周围玩家发持刀提示。
            return;
        }

        // ---------- 半径内持刀玩家的红字提示 ----------
        tickKnifeHint(serverPlayer, serverLevel);
    }

    // ==================== 理智永不下降 ====================

    /**
     * 保证 SAN 永远是满的。
     * <p>
     * 两条路一起兜底：{@code MOOD_DRAIN_IMMUNITY} 让「任务造成的持续掉 SAN」在双端都归零
     * （客户端本地也会掉 SAN，只夹服务端会在两段同步之间看到数字下降）；
     * 夹满值则处理女巫 / 术士这类直接 {@code addMood(-x)} 的瞬间扣减。
     * <p>
     * 效果<b>刻意用有限时长 + 快到期再续</b>，不用 {@code -1} 永久效果：职业数据在换职 / 局末
     * 是被直接丢弃的（不会回调 {@link #clear()}），永久效果会带到下一局、甚至带给下一个职业。
     */
    private void keepFullSanity(ServerPlayer serverPlayer) {
        MobEffectInstance immunity = serverPlayer.getEffect(ModEffects.MOOD_DRAIN_IMMUNITY);
        if (immunity == null || immunity.getDuration() < MOOD_IMMUNITY_REFRESH_BELOW) {
            serverPlayer.addEffect(new MobEffectInstance(ModEffects.MOOD_DRAIN_IMMUNITY,
                    MOOD_IMMUNITY_DURATION, 0, false, false, false));
        }
        SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(serverPlayer);
        if (mood != null && mood.getMood() < 1.0F) {
            mood.setMood(1.0F);
        }
    }

    // ==================== 白天自燃 ====================

    /**
     * 白天 + 头顶无方块：累计到配置秒数后自燃。
     * <p>
     * 期间每 0.5 秒给骷髅一条红色倒计时预警（actionbar），并撒一点火星粒子，
     * 让玩家有足够反应时间躲进遮蔽物。
     *
     * @return {@code true} 表示本 tick 触发了自燃身亡
     */
    private boolean tickSunburn(ServerPlayer serverPlayer, ServerLevel serverLevel) {
        boolean exposed = serverLevel.isDay() && !SkeletonRole.hasSunlightCover(serverLevel, serverPlayer);
        if (!exposed) {
            sunTicks = 0;
            return false;
        }

        int totalTicks = SkeletonRole.sunburnSeconds() * 20;
        sunTicks++;
        if (sunTicks == 1) {
            // 刚开始被晒：一声轻微的炙烤声，提醒玩家已经进入危险状态。
            serverLevel.playSound(null, serverPlayer.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                    SoundSource.PLAYERS, 0.8F, 1.5F);
        }
        if (sunTicks % 10 == 0) {
            int remainSeconds = Math.max(1, (totalTicks - sunTicks + 19) / 20);
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.skeleton.sunburn_warning",
                            String.valueOf(remainSeconds)).withStyle(ChatFormatting.RED),
                    true);
            ParticleFx.burst(serverLevel, ParticleTypes.SMALL_FLAME,
                    serverPlayer.getX(), serverPlayer.getY() + 1.0D, serverPlayer.getZ(),
                    4, 0.25D, 0.4D, 0.25D, 0.01D);
        }
        if (sunTicks >= totalTicks) {
            sunTicks = 0;
            // 自燃：无击杀者，走自定义死因（死亡表现由 SkeletonRole#onDeath 处理）。
            GameUtils.killPlayer(serverPlayer, true, null, SkeletonRole.DEATH_SUNBURN);
            return true;
        }
        return false;
    }

    // ==================== 附近持刀玩家的红字提示 ====================

    /**
     * 每隔 {@code skeletonKnifeHintIntervalSeconds} 秒，给半径内所有「手上拿着刀」的存活玩家
     * 一条红字 actionbar 提示：骷髅可以直接左键打一下散架。
     */
    private void tickKnifeHint(ServerPlayer serverPlayer, ServerLevel serverLevel) {
        if (--hintCooldown > 0) {
            return;
        }
        hintCooldown = SkeletonRole.knifeHintIntervalTicks();

        double radius = SkeletonRole.knifeHintRadius();
        if (radius <= 0.0D) {
            return;
        }
        double radiusSqr = radius * radius;
        Component hint = Component.translatable("message.noellesroles.skeleton.knife_hint")
                .withStyle(ChatFormatting.RED);
        for (ServerPlayer other : serverLevel.players()) {
            if (other == serverPlayer) {
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(other)) {
                continue;
            }
            if (other.distanceToSqr(serverPlayer) > radiusSqr) {
                continue;
            }
            if (!SkeletonRole.isHoldingKnife(other)) {
                continue;
            }
            other.displayClientMessage(hint, true);
        }
    }

    // ==================== 空手连击 ====================

    /**
     * 记录一次有效空手命中，并判断是否达到「散架」次数。
     *
     * @param attackerId 攻击者 UUID
     * @param gameTime   当前游戏刻
     * @return {@code true} 表示本次命中把骷髅打散架了
     */
    public boolean registerPunch(UUID attackerId, long gameTime) {
        ArrayDeque<Long> hits = punchHistory.computeIfAbsent(attackerId, key -> new ArrayDeque<>());
        hits.addLast(gameTime);
        prune(hits, gameTime);
        if (hits.size() >= SkeletonRole.punchKillHits()) {
            punchHistory.remove(attackerId);
            return true;
        }
        return false;
    }

    /** 当前时间窗口内该攻击者已经打中的次数（用于提示文案）。 */
    public int punchCount(UUID attackerId, long gameTime) {
        ArrayDeque<Long> hits = punchHistory.get(attackerId);
        if (hits == null) {
            return 0;
        }
        prune(hits, gameTime);
        return hits.size();
    }

    private void prune(ArrayDeque<Long> hits, long gameTime) {
        long window = SkeletonRole.punchWindowTicks();
        while (!hits.isEmpty() && gameTime - hits.peekFirst() > window) {
            hits.pollFirst();
        }
    }

    // ==================== 同步（无客户端状态需要下发） ====================

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        // 骷髅的所有状态都只服务端用（日光计时 / 连击窗口），不需要同步给客户端。
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
