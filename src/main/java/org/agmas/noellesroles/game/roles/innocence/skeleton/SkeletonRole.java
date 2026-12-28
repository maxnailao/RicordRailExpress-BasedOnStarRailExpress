package org.agmas.noellesroles.game.roles.innocence.skeleton;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.disguise.EntityDisguise;
import io.wifi.starrailexpress.disguise.EntityDisguiseState;
import io.wifi.starrailexpress.event.AllowPlayerPunching;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import io.wifi.starrailexpress.util.Scheduler;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.innocence.SkeletonRoleData;

/**
 * 骷髅（平民阵营）。
 *
 * <p>
 * 「嘟嘟哒嘟嘟哒」——一具会走路的骷髅。它不知疲倦、不会失智，但脆得离谱：
 * </p>
 * <ul>
 * <li><b>无限体力 / 理智不掉</b>：{@code maxSprintTime = Integer.MAX_VALUE}，
 * 每 tick 保证 {@code MOOD_DRAIN_IMMUNITY} 并把 SAN 夹到满值。</li>
 * <li><b>模型是骷髅</b>：通过 {@link EntityDisguise} 把玩家整体渲染成原版骷髅实体。</li>
 * <li><b>被刀左键一下即散架</b>：持任意 {@link KnifeItem} 左键命中直接结算死亡（死因 {@code knife_stab}）。</li>
 * <li><b>被空手 10 秒内打 3 下散架</b>：只有「能空手打人」的职业（熊孩子 / 武术家 / 红美铃等，
 * 由 {@link AllowPlayerPunching} 判定）能造成有效空手命中；第 3 下致死，死因
 * {@link #DEATH_COLLAPSE}，且该死因已加入小脑白名单 —— 误杀骷髅的一方会吃到小脑惩罚。</li>
 * <li><b>白天自燃</b>：白天头顶持续无方块遮挡超过 {@code skeletonSunburnSeconds} 秒即自燃身亡
 * （死因 {@link #DEATH_SUNBURN}），期间有倒计时预警。</li>
 * <li><b>技能「骷髅音效」</b>：发出一串骨节响（嘟嘟哒嘟嘟哒），冷却
 * {@code skeletonSkillCooldownSeconds} 秒。</li>
 * </ul>
 *
 * <p>
 * 设计意图：骷髅是完全「信息透明」的平民 —— 附近持刀的人都会收到红字提示，
 * 告诉他们可以一刀送走这具骨头。所有数值都放在 {@link NoellesRolesConfig} 里，方便平衡。
 * </p>
 */
public class SkeletonRole extends NormalRole {

    /** 空手连击致死的死因：拳头把骨头打散架。 */
    public static final ResourceLocation DEATH_COLLAPSE = Noellesroles.id("skeleton_collapse");

    /** 白天自燃的死因。 */
    public static final ResourceLocation DEATH_SUNBURN = Noellesroles.id("skeleton_daytime_self_ignite");

    /** 专用音频随模组一起打包，未提供时沿用原有四声骨响。 */
    private static final boolean HAS_RATTLE_CLIP =
            SkeletonRole.class.getResource("/assets/noellesroles/sounds/skeleton/rattle.ogg") != null;

    private static final SoundEvent[] RATTLE_SOUNDS = new SoundEvent[] {
            SoundEvents.SKELETON_AMBIENT,
            SoundEvents.SKELETON_STEP,
            SoundEvents.SKELETON_AMBIENT,
            SoundEvents.SKELETON_STEP
    };

    /** 四声骨响的音高：doo-da-doo-da。 */
    private static final float[] RATTLE_PITCHES = new float[] { 0.9F, 1.4F, 0.9F, 1.4F };

    /** 相邻两声的间隔（tick）。 */
    private static final int RATTLE_NOTE_INTERVAL = 4;

    /**
     * @param identifier   职业 ID
     * @param color        职业颜色
     * @param isInnocent   是否平民阵营
     * @param canUseKiller 是否拥有杀手能力
     * @param moodType     心情系统类型
     * @param maxSprintTime 冲刺上限 tick
     * @param canSeeTime   是否显示对局时间
     */
    public SkeletonRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            SRERole.MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }

    // ==================== 数值（配置） ====================

    /** 白天头顶无方块多久后自燃（秒）。 */
    public static int sunburnSeconds() {
        return Math.max(1, NoellesRolesConfig.instance().skeletonSunburnSeconds);
    }

    /** 空手连击致死需要的有效命中次数。 */
    public static int punchKillHits() {
        return Math.max(1, NoellesRolesConfig.instance().skeletonPunchKillHits);
    }

    /** 空手连击计数的时间窗口（tick）。 */
    public static int punchWindowTicks() {
        return Math.max(20, NoellesRolesConfig.instance().skeletonPunchWindowSeconds * 20);
    }

    /** 向附近持刀者提示的半径（格）。 */
    public static double knifeHintRadius() {
        return Math.max(0.0D, NoellesRolesConfig.instance().skeletonKnifeHintRadius);
    }

    // ==================== 事件注册（只注册一次） ====================

    /**
     * 注册骷髅相关的全局事件。
     * <p>
     * 由 {@code ModEventsRegister.registerEvents()} 统一调用一次；不要在职业实例里注册，
     * 也不要给每个玩家注册。
     * </p>
     */
    public static void registerEvents() {
        AttackEntityCallback.EVENT.register(SkeletonRole::onAttackEntity);
        // 换职业时把骷髅模型摘掉：RoleData 在换职时是被直接丢弃的（不会调用 clear），
        // 所以必须挂在这里，否则「骷髅被改职成别的职业」会一直顶着骷髅皮。
        org.agmas.harpymodloader.events.ModdedRoleRemoved.EVENT.register((player, removedRole) -> {
            if (player instanceof ServerPlayer serverPlayer && removedRole != null
                    && removedRole.identifier().equals(ModRoles.SKELETON_ID)) {
                clearSkeletonDisguise(serverPlayer);
            }
        });
    }

    /**
     * 左键点击实体的统一入口（服务端）。
     * <p>
     * 两种情形在这里一次性处理：
     * <ul>
     * <li>持刀：骷髅一碰就散架（原版持刀左键通常只是普通伤害，这里对骷髅特化为即死）。</li>
     * <li>空手：只统计「确实能空手打人」的攻击者，在时间窗口内累计有效命中，达到次数即散架。</li>
     * </ul>
     * 返回 {@link InteractionResult#SUCCESS} 会取消本次原版攻击（已经用 {@code killPlayer} 结算过了）。
     */
    private static InteractionResult onAttackEntity(Player attacker, Level level, InteractionHand hand, Entity target,
            EntityHitResult hitResult) {
        if (level.isClientSide() || SRE.isLobby) {
            return InteractionResult.PASS;
        }
        if (!(attacker instanceof ServerPlayer serverAttacker) || !(target instanceof ServerPlayer victim)) {
            return InteractionResult.PASS;
        }
        if (attacker == victim) {
            return InteractionResult.PASS;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(attacker) || !GameUtils.isPlayerAliveAndSurvival(victim)) {
            return InteractionResult.PASS;
        }
        // 只有当前职业数据是骷髅数据时才生效（换职业后数据会被清掉）。
        SkeletonRoleData data = RoleData.getNullable(SkeletonRoleData.class, victim);
        if (data == null) {
            return InteractionResult.PASS;
        }

        // ① 持刀左键一下 → 直接散架（死因沿用标准刀刺，回放 / 尸体 / 小脑链路都走原版口径）。
        if (isHoldingKnife(attacker)) {
            GameUtils.killPlayer(victim, true, serverAttacker, GameConstants.DeathReasons.KNIFE);
            return InteractionResult.SUCCESS;
        }

        // ② 空手：只认「能空手打人」的职业造成的有效命中。
        if (!attacker.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!AllowPlayerPunching.EVENT.invoker().allowPunching(attacker)) {
            return InteractionResult.PASS;
        }
        boolean lethal = data.registerPunch(attacker.getUUID(), level.getGameTime());
        if (!lethal) {
            // 还没打散架：给攻击者一个进度提示，顺便让骷髅知道自己在挨打。
            int hits = data.punchCount(attacker.getUUID(), level.getGameTime());
            attacker.displayClientMessage(
                    net.minecraft.network.chat.Component
                            .translatable("message.noellesroles.skeleton.punch_progress",
                                    String.valueOf(hits), String.valueOf(punchKillHits()))
                            .withStyle(net.minecraft.ChatFormatting.YELLOW),
                    true);
            return InteractionResult.PASS;
        }
        GameUtils.killPlayer(victim, true, serverAttacker, DEATH_COLLAPSE);
        return InteractionResult.SUCCESS;
    }

    // ==================== 工具方法 ====================

    /** 主手是否拿着「刀」（原版刀 / 特殊刀 / 海盗弯刀 / 忍者苦无等同族物品都算）。 */
    public static boolean isHoldingKnife(Player player) {
        if (player == null) {
            return false;
        }
        ItemStack stack = player.getMainHandItem();
        return !stack.isEmpty() && stack.getItem() instanceof KnifeItem;
    }

    /**
     * 头顶是否有任意非空气方块遮挡（屏障不算遮挡）。
     * <p>
     * 从眼睛位置往上一路扫到建筑高度上限；行为与 DIO 的日照判定保持一致，
     * 这样「室内 / 车厢里」是安全的，露天站台会晒到。
     */
    public static boolean hasSunlightCover(Level level, Player player) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ())
                .above().mutable();
        for (; pos.getY() < level.getMaxBuildHeight(); pos.move(0, 1, 0)) {
            var state = level.getBlockState(pos);
            if (!state.isAir() && !state.is(Blocks.BARRIER)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 保证该玩家正被渲染成骷髅。
     * <p>
     * 只在「当前不是骷髅伪装」时才真正下发一次同步包：{@link EntityDisguise#disguise} 内部要建探针实体，
     * 每 tick 调用会白白开销。
     */
    public static void ensureSkeletonDisguise(ServerPlayer player) {
        if (player == null || player.isSpectator() || !(player.level() instanceof ServerLevel)) {
            return;
        }
        // 被魔法师变成动物期间，让「动物外观」优先；变形结束后这里会自动把骷髅模型补回来。
        if (org.agmas.noellesroles.game.roles.innocence.mage.MageRole.isPolymorphed(player)) {
            return;
        }
        EntityDisguiseState state = EntityDisguise.get(player);
        if (!state.isNone() && state.type() == EntityType.SKELETON) {
            return;
        }
        EntityDisguise.disguise(player, EntityType.SKELETON);
    }

    /** 解除骷髅模型（只解除「确实是骷髅」的那一份，避免误清别的伪装）。 */
    public static void clearSkeletonDisguise(ServerPlayer player) {
        if (player == null) {
            return;
        }
        EntityDisguiseState state = EntityDisguise.get(player);
        if (!state.isNone() && state.type() == EntityType.SKELETON) {
            EntityDisguise.clear(player);
        }
    }

    // ==================== 技能：骷髅音效 ====================

    /**
     * 技能「骷髅音效」：向周围发出一串骨节响（嘟嘟哒嘟嘟哒）。
     *
     * @return {@code true} 表示技能生效（会进入冷却）
     */
    public static boolean playSkeletonSound(ServerPlayer player) {
        if (player == null || player.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        if (HAS_RATTLE_CLIP) {
            level.playSound(null, x, y, z, NRSounds.SKELETON_RATTLE, SoundSource.PLAYERS, 1.4F, 1.0F);
        } else {
            playFallbackRattle(player);
        }
        // 骨头抖落的细碎骨粒（一次发包，count 表示颗数）。
        ParticleFx.burst(level, new ItemParticleOption(ParticleTypes.ITEM, Items.BONE.getDefaultInstance()),
                x, y + 1.0D, z, 10, 0.25D, 0.35D, 0.25D, 0.05D);
        return true;
    }

    private static void playFallbackRattle(ServerPlayer player) {
        for (int i = 0; i < RATTLE_SOUNDS.length; i++) {
            SoundEvent sound = RATTLE_SOUNDS[i];
            float pitch = RATTLE_PITCHES[i];
            int delay = i * RATTLE_NOTE_INTERVAL;
            Runnable play = () -> {
                if (player.isRemoved() || !(player.level() instanceof ServerLevel serverLevel)) {
                    return;
                }
                serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(), sound,
                        SoundSource.PLAYERS, 1.4F, pitch);
            };
            if (delay <= 0) {
                play.run();
            } else {
                Scheduler.schedule(play, delay);
            }
        }
    }

    // ==================== 死亡表现：散架 ====================

    @Override
    public void onDeath(Player victim, boolean spawnBody, Player killer, ResourceLocation deathReason) {
        // 只表现一次死亡特效，不改变任何结算；实际死亡流程仍由 GameMode 统一处理。
        if (!(victim.level() instanceof ServerLevel level)) {
            return;
        }
        double x = victim.getX();
        double y = victim.getY() + 0.8D;
        double z = victim.getZ();
        if (DEATH_SUNBURN.equals(deathReason)) {
            // 白天自燃：一团火 + 烟，而不是骨头散落。
            ParticleFx.burst(level, ParticleTypes.FLAME, x, y, z, 24, 0.4D, 0.5D, 0.4D, 0.02D);
            ParticleFx.burst(level, ParticleTypes.LARGE_SMOKE, x, y + 0.4D, z, 16, 0.35D, 0.45D, 0.35D, 0.01D);
            level.playSound(null, victim.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.2F, 0.8F);
            return;
        }
        // 被刀 / 拳头打散架：骨头四散。
        ParticleFx.burst(level, new ItemParticleOption(ParticleTypes.ITEM, Items.BONE.getDefaultInstance()),
                x, y, z, 22, 0.35D, 0.5D, 0.35D, 0.08D);
        level.playSound(null, victim.blockPosition(), SoundEvents.SKELETON_DEATH, SoundSource.PLAYERS, 1.0F, 1.0F);
        level.playSound(null, victim.blockPosition(), SoundEvents.BONE_BLOCK_BREAK, SoundSource.PLAYERS, 0.8F, 1.0F);
    }

    /**
     * 骷髅死后<b>只留骨架</b>：把刚生成的尸体标记为「腐化」，尸体渲染器在该标记下会跳过玩家模型，
     * 只画骷髅模型 + 骷髅贴图（与食尸鬼吃完尸体后的「只剩骨架」是同一条既有链路）。
     *
     * <p>
     * 副作用都是正向的：尸体不再可被食尸类能力二次搜刮，天启统计也不会把它当成「新鲜尸体」。
     * </p>
     */
    @Override
    public void onDeathWithBody(Player victim, boolean spawnBody, Player killer, ResourceLocation deathReason,
            PlayerBodyEntity body) {
        if (body != null) {
            body.setCorrupted(true);
        }
    }

    /**
     * 该玩家当前是不是骷髅职业。
     * <p>
     * 客户端也可用（职业表是同步到所有客户端的），伪装状态 HUD 的过滤就靠它。
     * </p>
     */
    public static boolean isSkeleton(Player player) {
        if (player == null || player.level() == null) {
            return false;
        }
        var game = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(player.level());
        return game != null && game.isRole(player, ModRoles.SKELETON);
    }
}
