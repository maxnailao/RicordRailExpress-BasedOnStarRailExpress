package org.agmas.noellesroles.game.roles.neutral.yandere;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.event.AllowPlayerDeath;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ClientHighlightCache;
import io.wifi.starrailexpress.util.ParticleFx;
import io.wifi.starrailexpress.util.ShopEntry;
import net.exmo.sre.subtitle.SubtitleCommand;
import net.exmo.sre.subtitle.SubtitleS2CPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 病娇（Yandere）—— 特殊中立，<b>不再自然刷新</b>，只会由携带「扭曲的爱」的爱慕者二阶段转化而来。
 *
 * <h2>一阶段（观察 / 嫉妒）</h2>
 * <ul>
 * <li>绑定一名爱慕对象（转化而来时沿用原爱慕对象）。</li>
 * <li>SAN 消耗速度为正常 2 倍（由 {@code SREPlayerMoodComponent} 硬编码识别本职业），SAN 过低不减速。</li>
 * <li>无任务可做：只保留「观察爱慕对象」这一条不可完成任务作为理智消耗的载体。</li>
 * <li>注视爱慕对象：每秒恢复少量 SAN，并每秒获得 {@code yandereObserveCoinsPerSecond} 金币。</li>
 * <li>其他玩家在爱慕对象身边<b>累计</b>停留超过 {@code yandereTargetSeconds} 秒成为目标（红色发光）。</li>
 * <li>击杀非目标玩家损失 SAN；击杀任何玩家金币收入只有 {@code yandereKillIncomeStage1}。</li>
 * <li>爱慕对象被他人 / 环境杀死：哭泣 {@code yandereCrySeconds} 秒（无敌、缓慢 I），随后进入疯魔。</li>
 * <li>目标数达到存活人数 2/3 后，才允许亲手杀死爱慕对象。</li>
 * </ul>
 *
 * <h2>二阶段（失控）</h2>
 * <ul>
 * <li>亲手杀死爱慕对象后进入，向全服播报。</li>
 * <li>不再拥有 SAN；击杀恢复正常金币；商店追加「疯魔模式（{@code yanderePsychoPriceStage2}）}」。</li>
 * <li>本能变为特殊透视（见客户端 InstinctRenderer）。</li>
 * </ul>
 *
 * <h2>胜利</h2>
 * 只与爱慕对象共同存活、或仅病娇存活时获胜；病娇存活期间阻止常规结局。
 */
public class YanderePlayerComponent implements RoleComponent, ServerTickingComponent {

    public static final ComponentKey<YanderePlayerComponent> KEY = ModComponents.YANDERE;

    // ==================== 常量 ====================

    /** 第一阶段 / 第二阶段。 */
    public static final int STAGE_ONE = 1;
    public static final int STAGE_TWO = 2;

    /** 靠近爱慕对象的判定半径（格）。 */
    public static final double NEAR_CRUSH_RADIUS = 8.0;
    /** 击杀非目标玩家损失的 SAN。 */
    public static final float SAN_LOSE_KILL_OTHER = 0.15f;
    /** 注视爱慕对象时每秒恢复的 SAN。 */
    public static final float SAN_GAIN_GAZE = 0.01f;
    /** 盯人最大距离（格）。 */
    public static final double GAZE_DISTANCE = 48.0;
    /** 盯人视野半角（度）。 */
    public static final double GAZE_ANGLE = 65.0;

    /** 商店里的「前辈的照片」价格。 */
    public static final int SENPAI_PHOTO_PRICE = 75;

    /** 二阶段「理智锁定」效果：有限时长 + 快过期续，避免换职后永久残留。 */
    private static final int MOOD_LOCK_DURATION = 120;
    private static final int MOOD_LOCK_REFRESH_BELOW = 40;

    // ==================== 状态 ====================

    private final Player player;

    /** 爱慕对象 UUID。 */
    private UUID crushUuid = null;
    /** 爱慕对象已死亡（不再重新分配）。 */
    private boolean crushLost = false;
    /** 被标记为目标的玩家 UUID。 */
    private final Set<UUID> targets = new HashSet<>();
    /** 各玩家在爱慕对象身边的累计 tick（不因离开而清零，符合「累计」）。 */
    private final Map<UUID, Integer> nearCrushTicks = new HashMap<>();
    /** 盯人恢复 SAN / 金币的计时器。 */
    private int gazeTickCounter = 0;

    /** 当前阶段：1 或 2。 */
    private int stage = STAGE_ONE;
    /** 哭泣剩余 tick（>0 表示正在哭泣，无敌并获得缓慢 I）。 */
    private int cryingTicks = 0;
    /** 「回忆」引导剩余 tick（>0 表示正在回 SAN，不能动）。 */
    private int recoverTicks = 0;
    /** 已提示过「可以杀爱慕对象了」。 */
    private boolean crushKillUnlockedAnnounced = false;
    /** 已提示过「目标还不满足」。避免玩家连点刷屏。 */
    private int crushLockedMessageCooldown = 0;

    public YanderePlayerComponent(Player player) {
        this.player = player;
    }

    // ==================== 基础 ====================

    @Override
    public Player getPlayer() {
        return player;
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer p) {
        return p == this.player;
    }

    public void sync() {
        KEY.sync(this.player);
    }

    @Override
    public void init() {
        this.crushUuid = null;
        this.crushLost = false;
        this.targets.clear();
        this.nearCrushTicks.clear();
        this.gazeTickCounter = 0;
        this.stage = STAGE_ONE;
        this.cryingTicks = 0;
        this.recoverTicks = 0;
        this.crushKillUnlockedAnnounced = false;
        this.crushLockedMessageCooldown = 0;
        sync();
    }

    @Override
    public void clear() {
        init();
    }

    // ==================== 查询（客户端也会用） ====================

    @Nullable
    public UUID getCrushUuid() {
        return crushUuid;
    }

    public boolean isCrush(@Nullable UUID uuid) {
        return uuid != null && uuid.equals(this.crushUuid);
    }

    public boolean isTarget(@Nullable UUID uuid) {
        return uuid != null && this.targets.contains(uuid);
    }

    public int getStage() {
        return stage;
    }

    public boolean isStageTwo() {
        return stage >= STAGE_TWO;
    }

    public boolean isCrying() {
        return cryingTicks > 0;
    }

    public boolean isRecovering() {
        return recoverTicks > 0;
    }

    public int getCryingTicks() {
        return cryingTicks;
    }

    public int getTargetCount() {
        return targets.size();
    }

    // ==================== 配置 ====================

    private static int targetMarkTicks() {
        return Math.max(20, NoellesRolesConfig.instance().yandereTargetSeconds * 20);
    }

    private static int killIncomeStageOne() {
        return Math.max(0, NoellesRolesConfig.instance().yandereKillIncomeStage1);
    }

    private static int observeCoinsPerSecond() {
        return Math.max(0, NoellesRolesConfig.instance().yandereObserveCoinsPerSecond);
    }

    private static int cryTicks() {
        return Math.max(20, NoellesRolesConfig.instance().yandereCrySeconds * 20);
    }

    private static int recoverTicksTotal() {
        return Math.max(20, NoellesRolesConfig.instance().yandereRecoverSeconds * 20);
    }

    private static float recoverSanityPerSecond() {
        return Math.max(0.0f, NoellesRolesConfig.instance().yandereRecoverSanityPerSecond);
    }

    public static int psychoPriceStageTwo() {
        return Math.max(0, NoellesRolesConfig.instance().yanderePsychoPriceStage2);
    }

    // ==================== 一阶段：目标 / 击杀限制 ====================

    /** 当前存活玩家数（含病娇自己）。 */
    private static int countAlive(ServerLevel level) {
        int n = 0;
        for (ServerPlayer p : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p)) {
                n++;
            }
        }
        return n;
    }

    /** 杀死爱慕对象所需的目标数：存活人数的 2/3（向上取整，至少 1）。 */
    public int requiredTargets(ServerLevel level) {
        int alive = countAlive(level);
        return Math.max(1, (int) Math.ceil(alive * 2.0 / 3.0));
    }

    /** 当前存活的目标数量。 */
    public int aliveTargetCount(ServerLevel level) {
        int n = 0;
        for (UUID uuid : targets) {
            Player p = level.getPlayerByUUID(uuid);
            if (p != null && GameUtils.isPlayerAliveAndSurvival(p)) {
                n++;
            }
        }
        return n;
    }

    /** 现在是否可以亲手杀死爱慕对象（一阶段 + 目标数达标）。 */
    public boolean canKillCrush(ServerLevel level) {
        return stage == STAGE_ONE && !isCrying() && crushUuid != null && !crushLost
                && aliveTargetCount(level) >= requiredTargets(level);
    }

    // ==================== 转化入口 ====================

    /**
     * 由爱慕者携带「扭曲的爱」完成二阶段转化时调用：重置病娇状态并沿用原有爱慕对象。
     * <p>
     * 必须在 {@code RoleUtils.changeRole(player, ModRoles.YANDERE)} <b>之后</b>调用。
     * </p>
     */
    public void beginFromAdmirer(ServerPlayer self, @Nullable UUID inheritedCrush) {
        init();
        if (inheritedCrush != null && !inheritedCrush.equals(self.getUUID())) {
            this.crushUuid = inheritedCrush;
            Player crush = self.level().getPlayerByUUID(inheritedCrush);
            if (crush != null) {
                self.displayClientMessage(
                        Component.translatable("message.noellesroles.yandere.crush_assigned",
                                crush.getName().getString()).withStyle(ChatFormatting.LIGHT_PURPLE),
                        false);
            }
        }
        sync();
    }

    // ==================== 服务端每 tick ====================

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        if (gameWorld == null || !gameWorld.isRunning()) {
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return;
        }
        // 换职后清掉病娇专属任务。
        if (!gameWorld.isRole(serverPlayer, ModRoles.YANDERE)) {
            removeYandereTask(serverPlayer);
            return;
        }

        boolean changed = false;
        if (crushLockedMessageCooldown > 0) {
            crushLockedMessageCooldown--;
        }

        // 1. 哭泣：无敌、缓慢 I，倒计时结束进入疯魔。优先于其它逻辑。
        if (tickCrying(serverPlayer, serverLevel)) {
            changed = true;
        }

        // 2. 一阶段：观察 / 目标 / 击杀条件。二阶段只维持「无 SAN」。
        if (isStageTwo()) {
            lockSanity(serverPlayer);
        } else {
            changed |= tickCrushObservation(serverPlayer, serverLevel);
            changed |= tickTargets(serverPlayer, serverLevel);
            changed |= tickCrushKillUnlock(serverPlayer, serverLevel);
            changed |= tickRecover(serverPlayer);
        }

        if (changed || serverPlayer.tickCount % 20 == 0) {
            sync();
        }
    }

    /** 哭泣处理：返回是否有状态变化。 */
    private boolean tickCrying(ServerPlayer self, ServerLevel level) {
        if (cryingTicks <= 0) {
            return false;
        }
        cryingTicks--;
        // 每 20 tick 给一次视觉/听觉反馈 + 倒计时提示
        if (cryingTicks > 0 && cryingTicks % 20 == 0) {
            self.displayClientMessage(
                    Component.translatable("hud.noellesroles.yandere.crying",
                            String.valueOf((cryingTicks + 19) / 20)).withStyle(ChatFormatting.GRAY),
                    true);
            ParticleFx.burst(level, ParticleTypes.CLOUD,
                    self.getX(), self.getY() + 1.0D, self.getZ(), 3, 0.25D, 0.25D, 0.25D, 0.01D);
            level.playSound(null, self.blockPosition(), SoundEvents.WOLF_WHINE,
                    SoundSource.PLAYERS, 0.6F, 1.4F);
        }
        if (cryingTicks <= 0) {
            // 崩溃 → 疯魔
            self.removeEffect(ModEffects.USED_BANED);
            self.removeEffect(ModEffects.SKILL_BANED);
            self.displayClientMessage(
                    Component.translatable("message.noellesroles.yandere.frenzy_start")
                            .withStyle(ChatFormatting.DARK_RED),
                    false);
            triggerFrenzy();
            return true;
        }
        return false;
    }

    /** 一阶段：注视爱慕对象 → 回 SAN + 赚钱；同时保持观察任务。 */
    private boolean tickCrushObservation(ServerPlayer self, ServerLevel level) {
        boolean changed = false;

        if (!crushLost && crushUuid == null) {
            changed |= assignCrush(self, level);
        }

        // 只保留观察任务（理智消耗的载体）
        changed |= ensureObserveTask(self);

        Player crush = crushUuid == null ? null : level.getPlayerByUUID(crushUuid);
        boolean crushAlive = crush != null && GameUtils.isPlayerAliveAndSurvival(crush);

        if (crushAlive && isLookingAtCrush(self, crush)) {
            if (++gazeTickCounter >= 20) {
                gazeTickCounter = 0;
                SREPlayerMoodComponent.KEY.get(self).addMood(SAN_GAIN_GAZE);
                int coins = observeCoinsPerSecond();
                if (coins > 0) {
                    SREPlayerShopComponent.KEY.get(self).addToBalance(coins);
                }
                changed = true;
            }
        } else {
            gazeTickCounter = 0;
        }

        // 清理确认死亡的目标（掉线时 getPlayerByUUID 为 null，保留标记）
        List<UUID> deadTargets = new ArrayList<>();
        for (UUID uuid : targets) {
            Player t = level.getPlayerByUUID(uuid);
            if (t != null && !GameUtils.isPlayerAliveAndSurvival(t)) {
                deadTargets.add(uuid);
            }
        }
        if (!deadTargets.isEmpty()) {
            targets.removeAll(deadTargets);
            nearCrushTicks.keySet().removeAll(deadTargets);
            changed = true;
        }
        return changed;
    }

    /** 一阶段：爱慕对象身边累计停留计时。 */
    private boolean tickTargets(ServerPlayer self, ServerLevel level) {
        if (crushUuid == null || crushLost) {
            return false;
        }
        Player crush = level.getPlayerByUUID(crushUuid);
        if (crush == null || !GameUtils.isPlayerAliveAndSurvival(crush)) {
            return false;
        }
        boolean changed = false;
        for (ServerPlayer p : level.players()) {
            if (p.equals(self) || p.getUUID().equals(crushUuid)) {
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(p)) {
                continue;
            }
            UUID uuid = p.getUUID();
            if (targets.contains(uuid)) {
                continue;
            }
            if (p.distanceTo(crush) <= NEAR_CRUSH_RADIUS) {
                // 「累计」停留：离开不清零，达标即成为目标
                int ticks = nearCrushTicks.getOrDefault(uuid, 0) + 1;
                if (ticks >= targetMarkTicks()) {
                    targets.add(uuid);
                    nearCrushTicks.remove(uuid);
                    self.displayClientMessage(
                            Component.translatable("message.noellesroles.yandere.new_target",
                                    p.getName().getString()).withStyle(ChatFormatting.RED),
                            false);
                    changed = true;
                } else {
                    nearCrushTicks.put(uuid, ticks);
                }
            }
        }
        return changed;
    }

    /** 一阶段：目标数达标时给一次「现在可以杀爱慕对象」的提示。 */
    private boolean tickCrushKillUnlock(ServerPlayer self, ServerLevel level) {
        if (crushKillUnlockedAnnounced || stage != STAGE_ONE || crushUuid == null || crushLost) {
            return false;
        }
        if (canKillCrush(level)) {
            crushKillUnlockedAnnounced = true;
            self.displayClientMessage(
                    Component.translatable("message.noellesroles.yandere.crush_unlocked")
                            .withStyle(ChatFormatting.DARK_RED),
                    false);
            return true;
        }
        return false;
    }

    /** 「回忆」引导：每 5 tick 回一点 SAN。 */
    private boolean tickRecover(ServerPlayer self) {
        if (recoverTicks <= 0) {
            return false;
        }
        recoverTicks--;
        if (recoverTicks % 5 == 0) {
            // 每秒 = 20 tick，这里每 5 tick 发一次「1/4 秒」的量
            float slice = recoverSanityPerSecond() / 4.0f;
            SREPlayerMoodComponent.KEY.get(self).addMood(slice);
        }
        if (recoverTicks <= 0) {
            int seconds = recoverTicksTotal() / 20;
            self.displayClientMessage(
                    Component.translatable("message.noellesroles.yandere.recover_done",
                            String.format("%.0f", recoverSanityPerSecond() * seconds * 100))
                            .withStyle(ChatFormatting.LIGHT_PURPLE),
                    true);
            return true;
        }
        return false;
    }

    /** 二阶段：没有 SAN —— 持续拉满并免疫任务掉 SAN。 */
    private void lockSanity(ServerPlayer self) {
        SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(self);
        if (mood != null && mood.getMood() < 1.0F) {
            mood.setMood(1.0F);
        }
        MobEffectInstance immunity = self.getEffect(ModEffects.MOOD_DRAIN_IMMUNITY);
        if (immunity == null || immunity.getDuration() < MOOD_LOCK_REFRESH_BELOW) {
            self.addEffect(new MobEffectInstance(ModEffects.MOOD_DRAIN_IMMUNITY,
                    MOOD_LOCK_DURATION, 0, false, false, false));
        }
    }

    /** 保证只有观察任务（理智按任务数量消耗，这是 2 倍 SAN 消耗的载体）。 */
    private boolean ensureObserveTask(ServerPlayer self) {
        SREPlayerTaskComponent taskComp = SREPlayerTaskComponent.KEY.get(self);
        boolean changed = taskComp.tasks.keySet()
                .removeIf(task -> task != SREPlayerTaskComponent.Task.YANDERE_OBSERVE);
        changed |= taskComp.parallelTaskTypes.removeIf(task -> task != SREPlayerTaskComponent.Task.YANDERE_OBSERVE);
        if (!taskComp.tasks.containsKey(SREPlayerTaskComponent.Task.YANDERE_OBSERVE)) {
            taskComp.tasks.put(SREPlayerTaskComponent.Task.YANDERE_OBSERVE,
                    new SREPlayerTaskComponent.YandereObserveTask());
            changed = true;
        }
        if (changed) {
            taskComp.currentTaskAge = 0;
            taskComp.parallelTaskGenerated = false;
            taskComp.sync();
        }
        return changed;
    }

    private void removeYandereTask(ServerPlayer self) {
        SREPlayerTaskComponent taskComp = SREPlayerTaskComponent.KEY.get(self);
        boolean removed = taskComp.tasks.remove(SREPlayerTaskComponent.Task.YANDERE_OBSERVE) != null;
        removed |= taskComp.parallelTaskTypes.remove(SREPlayerTaskComponent.Task.YANDERE_OBSERVE);
        taskComp.timesGotten.remove(SREPlayerTaskComponent.Task.YANDERE_OBSERVE);
        if (!removed) {
            return;
        }
        if (taskComp.tasks.isEmpty()) {
            taskComp.currentTaskAge = 0;
            taskComp.parallelTaskGenerated = false;
            taskComp.moodWhenTaskAssigned = 1f;
        }
        taskComp.nextTaskTimer = 1;
        taskComp.sync();
    }

    private boolean isLookingAtCrush(ServerPlayer yandere, Player crush) {
        Vec3 eyePosition = yandere.getEyePosition();
        Vec3 targetPosition = crush.getEyePosition();
        if (eyePosition.distanceTo(targetPosition) > GAZE_DISTANCE) {
            return false;
        }
        Vec3 toTarget = targetPosition.subtract(eyePosition).normalize();
        if (yandere.getViewVector(1.0f).dot(toTarget) < Math.cos(Math.toRadians(GAZE_ANGLE))) {
            return false;
        }
        BlockHitResult hit = yandere.level().clip(new ClipContext(
                eyePosition, targetPosition, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, yandere));
        return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(targetPosition) < 1.0;
    }

    /** 从存活玩家中随机挑一名爱慕对象（不能是自己）。 */
    private boolean assignCrush(ServerPlayer self, ServerLevel level) {
        List<ServerPlayer> candidates = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (p.equals(self) || !GameUtils.isPlayerAliveAndSurvival(p)) {
                continue;
            }
            candidates.add(p);
        }
        if (candidates.isEmpty()) {
            return false;
        }
        ServerPlayer chosen = candidates.get(self.getRandom().nextInt(candidates.size()));
        this.crushUuid = chosen.getUUID();
        self.displayClientMessage(
                Component.translatable("message.noellesroles.yandere.crush_assigned",
                        chosen.getName().getString()).withStyle(ChatFormatting.LIGHT_PURPLE),
                false);
        return true;
    }

    // ==================== 哭泣 / 疯魔 ====================

    /** 爱慕对象被他人或环境杀死：哭泣（无敌、缓慢 I），结束后进入疯魔。 */
    public void startCrying(ServerPlayer self) {
        if (isCrying() || isStageTwo()) {
            return;
        }
        this.crushUuid = null;
        this.crushLost = true;
        this.targets.clear();
        this.nearCrushTicks.clear();
        this.cryingTicks = cryTicks();

        int ticks = this.cryingTicks;
        // 回忆引导中转入哭泣时解除自身定身，保留更强或更久的外部限制。
        MobEffectInstance lock = self.getEffect(ModEffects.MOVE_BANED);
        if (isRecovering() && lock != null && lock.getAmplifier() == 0
                && !lock.isInfiniteDuration() && Math.abs(lock.getDuration() - recoverTicks) <= 1) {
            self.removeEffect(ModEffects.MOVE_BANED);
        }
        self.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 0, false, false, true));
        self.addEffect(new MobEffectInstance(ModEffects.USED_BANED, ticks, 0, false, false, false));
        self.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, ticks, 0, false, false, false));
        self.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, ticks, 0, false, false, false));

        self.displayClientMessage(
                Component.translatable("message.noellesroles.yandere.crush_dead")
                        .withStyle(ChatFormatting.DARK_RED),
                false);
        if (self.level() instanceof ServerLevel level) {
            level.playSound(null, self.blockPosition(), SoundEvents.WOLF_WHINE, SoundSource.PLAYERS, 1.2F, 0.8F);
        }
        sync();
    }

    /** 强制进入疯魔模式（默认时长、1 层护盾、默认疯魔武器）。 */
    public boolean triggerFrenzy() {
        if (!(player instanceof ServerPlayer)) {
            return false;
        }
        SREPlayerPsychoComponent psycho = SREPlayerPsychoComponent.KEY.get(player);
        if (psycho.getPsychoTicks() > 0) {
            return true;
        }
        return psycho.startPsycho(1d, 1);
    }

    // ==================== 技能：回忆（回 SAN，期间无法移动） ====================

    /**
     * 技能键「回忆」：引导数秒回复 SAN，期间无法移动。
     *
     * @return {@code true} 表示真正开始引导（由统一技能系统扣冷却）
     */
    public static boolean tryStartRecover(@Nullable ServerPlayer self) {
        if (self == null || self.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(self)) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(self.level());
        if (game == null || !game.isRole(self, ModRoles.YANDERE)) {
            return false;
        }
        YanderePlayerComponent comp = KEY.get(self);
        if (comp.isStageTwo()) {
            self.displayClientMessage(
                    Component.translatable("message.noellesroles.yandere.recover_fail_stage2")
                            .withStyle(ChatFormatting.GRAY),
                    true);
            return false;
        }
        if (comp.isCrying() || comp.isRecovering()) {
            return false;
        }
        int ticks = recoverTicksTotal();
        comp.recoverTicks = ticks;
        self.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, ticks, 0, false, false, false));
        self.displayClientMessage(
                Component.translatable("message.noellesroles.yandere.recover_start",
                        String.valueOf(ticks / 20)).withStyle(ChatFormatting.LIGHT_PURPLE),
                true);
        comp.sync();
        return true;
    }

    // ==================== 二阶段 ====================

    /**
     * 亲手杀死爱慕对象 → 进入二阶段：全服播报、无 SAN、正常击杀金币、商店追加疯魔模式。
     */
    public void enterStageTwo(ServerPlayer self) {
        if (isStageTwo()) {
            return;
        }
        this.stage = STAGE_TWO;
        this.crushUuid = null;
        this.crushLost = true;
        this.targets.clear();
        this.nearCrushTicks.clear();
        this.cryingTicks = 0;
        this.recoverTicks = 0;
        this.crushKillUnlockedAnnounced = false;

        lockSanity(self);
        self.displayClientMessage(
                Component.translatable("message.noellesroles.yandere.kill_crush").withStyle(ChatFormatting.DARK_RED),
                false);
        self.displayClientMessage(
                Component.translatable("message.noellesroles.yandere.stage2_self").withStyle(ChatFormatting.RED),
                false);

        // 全服屏幕播报（COD 字幕，屏幕中央）
        SubtitleCommand.sendToAll(
                Component.translatable("message.noellesroles.yandere.stage2_title")
                        .withStyle(ChatFormatting.DARK_RED),
                Component.translatable("message.noellesroles.yandere.stage2_subtitle",
                        self.getName().getString()).withStyle(ChatFormatting.RED),
                100, 0xFF3A0000, true, SubtitleS2CPayload.POS_CENTER);

        if (self.level() instanceof ServerLevel level) {
            ParticleFx.burst(level, ParticleTypes.SOUL,
                    self.getX(), self.getY() + 1.0D, self.getZ(), 30, 0.6D, 0.8D, 0.6D, 0.02D);
            level.playSound(null, self.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.6F, 1.2F);
        }
        sync();
        // 商店随阶段变化，通知客户端刷新价格索引
        org.agmas.noellesroles.init.RoleShopHandler.notifyShopChanged();
    }

    // ==================== 商店 ====================

    /**
     * 病娇商店 = 普通杀手商店，但：
     * 刀无限耐久（换成不带耐久的普通刀）、删去手榴弹 / 开锁器 / 疯魔模式、新增前辈的照片；
     * 二阶段追加「疯魔模式（500 金币）」。
     */
    public static List<ShopEntry> buildShopEntries(@Nullable Player player) {
        List<ShopEntry> shop = new ArrayList<>();
        // 刀：普通 ShopEntry = 不写入 MAX_DAMAGE → KillerKnifeDurability 不认，永不损耗。
        shop.add(new ShopEntry(TMMItems.KNIFE.getDefaultInstance(),
                SREConfig.instance().knifePrice, ShopEntry.Type.WEAPON));
        for (ShopEntry entry : ShopContent.getDefaultKnifeEntries()) {
            if (entry == null || entry.stack().isEmpty()) {
                continue;
            }
            // 跳过默认刀（已用无限耐久版本替代）与明确要删除的三件
            if (entry.stack().is(TMMItems.KNIFE)) {
                continue;
            }
            if (entry.stack().is(TMMItems.GRENADE) || entry.stack().is(TMMItems.LOCKPICK)
                    || entry.stack().is(TMMItems.PSYCHO_MODE)) {
                continue;
            }
            shop.add(entry);
        }
        shop.add(new ShopEntry(ModItems.SENPAI_PHOTO.getDefaultInstance(),
                SENPAI_PHOTO_PRICE, ShopEntry.Type.TOOL));

        if (player != null) {
            YanderePlayerComponent comp = KEY.maybeGet(player).orElse(null);
            if (comp != null && comp.isStageTwo()) {
                shop.add(createPsychoEntry());
            }
        }
        return shop;
    }

    private static ShopEntry createPsychoEntry() {
        return new ShopEntry(TMMItems.PSYCHO_MODE.getDefaultInstance(), psychoPriceStageTwo(),
                ShopEntry.Type.WEAPON) {
            @Override
            public boolean canBuy(@NotNull Player player) {
                if (player.getCooldowns().isOnCooldown(TMMItems.PSYCHO_MODE)) {
                    return false;
                }
                return super.canBuy(player);
            }

            @Override
            public boolean onBuy(@NotNull Player player) {
                return SREPlayerShopComponent.usePsychoMode(player);
            }
        };
    }

    // ==================== 事件注册 ====================

    /**
     * 注册病娇的全局事件。
     * <p>
     * 由 {@code ModEventsRegister.registerEvents()} 在模组初始化时调用一次。
     * 刻意<b>不放在 static 块里</b>：CCA 组件类只有在首次实例化时才会初始化，
     * 而病娇只由爱慕者转化产生，靠组件首次实例化来注册事件会太晚（甚至永远不注册）。
     * </p>
     */
    public static void registerEvents() {
        // ── 实际死亡结算：金币 / SAN / 爱慕对象死亡反应 ───────────────
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (!(victim.level() instanceof ServerLevel level)) {
                return;
            }
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
            if (game == null || !game.isRunning()) {
                return;
            }

            // ① 病娇亲手击杀：金币 + SAN（只有真的死透了才会走到这个事件）
            if (killer instanceof ServerPlayer serverKiller
                    && game.isRole(serverKiller, ModRoles.YANDERE)
                    && !victim.getUUID().equals(serverKiller.getUUID())) {
                YanderePlayerComponent comp = KEY.get(serverKiller);
                if (!comp.isCrying()) {
                    if (!comp.isStageTwo()) {
                        // 一阶段：击杀任何玩家只给 25 金币；击杀非目标损失 SAN
                        int income = killIncomeStageOne();
                        if (income > 0) {
                            SREPlayerShopComponent.KEY.get(serverKiller).addToBalance(income);
                        }
                        if (comp.isCrush(victim.getUUID())) {
                            // 爱慕对象：交给下面的 ② 收尾
                        } else if (comp.isTarget(victim.getUUID())) {
                            comp.targets.remove(victim.getUUID());
                            serverKiller.displayClientMessage(
                                    Component.translatable("message.noellesroles.yandere.kill_target")
                                            .withStyle(ChatFormatting.LIGHT_PURPLE),
                                    true);
                        } else {
                            SREPlayerMoodComponent.KEY.get(serverKiller).addMood(-SAN_LOSE_KILL_OTHER);
                            serverKiller.displayClientMessage(
                                    Component.translatable("message.noellesroles.yandere.kill_other")
                                            .withStyle(ChatFormatting.GRAY),
                                    true);
                        }
                        comp.sync();
                    } else {
                        // 二阶段：正常击杀金币（本职业 canUseKiller=false，通用奖励不会触发，这里自己补）
                        int income = GameConstants.getMoneyPerKill();
                        if (income > 0) {
                            SREPlayerShopComponent.KEY.get(serverKiller).addToBalance(income);
                        }
                    }
                }
            }

            // ② 爱慕对象死亡：亲手 → 二阶段；他人/环境 → 哭泣 → 疯魔
            ServerPlayer yandere = null;
            for (ServerPlayer p : level.players()) {
                if (game.isRole(p, ModRoles.YANDERE)) {
                    yandere = p;
                    break;
                }
            }
            if (yandere == null || !GameUtils.isPlayerAliveAndSurvival(yandere)) {
                return;
            }
            YanderePlayerComponent comp = KEY.get(yandere);
            if (!comp.isCrush(victim.getUUID())) {
                return;
            }
            if (killer != null && killer.getUUID().equals(yandere.getUUID())) {
                comp.enterStageTwo(yandere);
            } else {
                comp.startCrying(yandere);
            }
        });

        // ── 一阶段：目标不足时禁止亲手杀爱慕对象 ───────────────────
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (!(victim instanceof ServerPlayer) || !(killer instanceof ServerPlayer serverKiller)) {
                return true;
            }
            if (!(killer.level() instanceof ServerLevel level)) {
                return true;
            }
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
            if (game == null || !game.isRunning() || !game.isRole(serverKiller, ModRoles.YANDERE)) {
                return true;
            }
            YanderePlayerComponent comp = KEY.get(serverKiller);
            if (!comp.isCrush(victim.getUUID())) {
                return true;
            }
            if (comp.canKillCrush(level)) {
                return true;
            }
            if (comp.crushLockedMessageCooldown <= 0) {
                comp.crushLockedMessageCooldown = 40;
                serverKiller.displayClientMessage(
                        Component.translatable("message.noellesroles.yandere.crush_locked",
                                String.valueOf(comp.aliveTargetCount(level)),
                                String.valueOf(comp.requiredTargets(level)))
                                .withStyle(ChatFormatting.RED),
                        true);
            }
            return false;
        });

        // ── 哭泣期间无敌 ───────────────────────────────────────────
        AllowPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (!(victim instanceof ServerPlayer serverVictim)) {
                return true;
            }
            YanderePlayerComponent comp = ModComponents.YANDERE.maybeGet(serverVictim).orElse(null);
            return comp == null || !comp.isCrying();
        });

        // ── 胜利 / 回合结束 ────────────────────────────────────────
        AllowGameEnd.EVENT.register((serverLevel, winStatus, isLooseEndsMode) -> {
            if (isLooseEndsMode) {
                return GameUtils.WinStatus.NOT_MODIFY;
            }
            boolean timeout = winStatus == GameUtils.WinStatus.TIME;
            if (!timeout && winStatus != GameUtils.WinStatus.KILLERS
                    && winStatus != GameUtils.WinStatus.PASSENGERS) {
                return GameUtils.WinStatus.NOT_MODIFY;
            }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
            if (gameWorld == null) {
                return GameUtils.WinStatus.NOT_MODIFY;
            }
            ServerPlayer yandere = null;
            int aliveCount = 0;
            for (ServerPlayer p : serverLevel.players()) {
                if (!GameUtils.isPlayerAliveAndSurvival(p)) {
                    continue;
                }
                aliveCount++;
                if (gameWorld.isRole(p, ModRoles.YANDERE)) {
                    yandere = p;
                }
            }
            if (yandere == null) {
                return GameUtils.WinStatus.NOT_MODIFY;
            }
            YanderePlayerComponent comp = KEY.get(yandere);
            boolean crushAlive = false;
            if (comp.getCrushUuid() != null) {
                Player crush = serverLevel.getPlayerByUUID(comp.getCrushUuid());
                crushAlive = crush != null && GameUtils.isPlayerAliveAndSurvival(crush);
            }
            // 病娇独赢：仅剩病娇自己，或仅剩病娇与爱慕对象
            if (aliveCount == 1 || (aliveCount == 2 && crushAlive)) {
                RoleUtils.customWinnerWin(serverLevel, ModRoles.YANDERE_ID.getPath(), ModRoles.YANDERE.color());
                return GameUtils.WinStatus.CUSTOM;
            }
            // 超时：条件不满足就让正常超时结算；杀手/乘客结局：病娇存活则继续
            return timeout ? GameUtils.WinStatus.NOT_MODIFY : GameUtils.WinStatus.NONE;
        });
    }

    // ==================== NBT 同步 ====================

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider lookup) {
        if (crushUuid != null) {
            tag.putUUID("crushUuid", crushUuid);
        }
        tag.putBoolean("crushLost", crushLost);
        tag.putInt("stage", stage);
        tag.putInt("cryingTicks", cryingTicks);
        tag.putInt("recoverTicks", recoverTicks);
        ListTag list = new ListTag();
        for (UUID uuid : targets) {
            list.add(StringTag.valueOf(uuid.toString()));
        }
        tag.put("targets", list);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider lookup) {
        this.crushUuid = tag.hasUUID("crushUuid") ? tag.getUUID("crushUuid") : null;
        this.crushLost = tag.getBoolean("crushLost");
        this.stage = tag.contains("stage") ? tag.getInt("stage") : STAGE_ONE;
        this.cryingTicks = tag.getInt("cryingTicks");
        this.recoverTicks = tag.getInt("recoverTicks");
        this.targets.clear();
        ListTag list = tag.getList("targets", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            try {
                this.targets.add(UUID.fromString(list.getString(i)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        // 高亮状态变化后清缓存，确保本能即时更新；时间回溯会在服务端调用本方法，
        // 只能清客户端缓存（内部判环境），不能直接引用客户端类。
        ClientHighlightCache.clearOnClient(player);
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider lookup) {
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider lookup) {
    }
}
