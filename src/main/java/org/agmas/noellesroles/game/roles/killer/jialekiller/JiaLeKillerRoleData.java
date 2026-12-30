package org.agmas.noellesroles.game.roles.killer.jialekiller;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaCrossRole;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.innocence.jidongzhe.JidongzheRole;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.JiaLeOpenSelectS2CPacket;
import org.agmas.noellesroles.packet.JidongzheSlidePoseS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * JiaLe 杀手的所有局内数据与主流程。
 *
 * <p>设计要点：</p>
 * <ul>
 *     <li>击杀计数与解锁次数集中在这里，角色类只做薄转发；</li>
 *     <li>冷却用「结束时刻」而不是每 tick 自减，会议/时停期间不会继续走；</li>
 *     <li>客户端只同步 HUD 与选择界面真正需要的小字段（击杀、选择次数、已解锁列表、
 *     当前能力、当前能力剩余冷却），能力内部状态（锚点坐标、恼鬼 UUID、滑铲位移等）
 *     只留在服务端；</li>
 *     <li>所有能力数值调整（削弱/加强）都写在 {@link JiaLeAbilityActions} 里。</li>
 * </ul>
 */
public class JiaLeKillerRoleData extends SimpleRoleData {

    /** 里程碑：第 1/3/5/7 个击杀各给一次选择机会。 */
    private static final int[] MILESTONES = { 1, 3, 5, 7 };

    /** 一局最多四次选择。 */
    public static final int MAX_CHOICES = MILESTONES.length;

    // ==================== 同步字段 ====================
    public int kills = 0;
    public int choices = 0;
    public final List<String> unlocked = new ArrayList<>();
    public String active = "";
    /** 当前能力的剩余冷却秒数（客户端 HUD 用）。 */
    public int clientActiveCooldown = 0;
    public String clientActiveCooldownId = "";
    /** 食尸冷却剩余秒数（客户端用来隐藏可搜刮提示）。 */
    public int clientGhoulCooldown = 0;
    public boolean clientPhase = false;
    public boolean clientJester = false;
    public boolean clientVoodoo = false;
    public boolean clientAnchor = false;

    // ==================== 服务端私有状态 ====================
    private final Map<String, Long> readyAt = new HashMap<>();
    private long stealthEndAt = 0L;

    @Nullable
    private UUID decoyId = null;
    @Nullable
    private UUID trapId = null;
    private final List<UUID> vexIds = new ArrayList<>();
    private int vexTicks = 0;
    @Nullable
    private UUID vexTarget = null;

    public boolean anchorPlaced = false;
    public double anchorX = 0, anchorY = 0, anchorZ = 0;

    /** 相位转移状态：0 空闲 / 1 前摇 / 2 相位 / 3 后摇。 */
    private int phaseState = 0;
    private int phaseTicks = 0;

    public boolean fakeDeathActive = false;

    public boolean jesterUsed = false;
    public boolean jesterDeathPending = false;
    public boolean voodooUsed = false;

    /** 阴谋书页：目标 UUID → 剩余死亡倒计时（刻）。 */
    private final Map<UUID, Integer> conspiracyTicks = new HashMap<>();

    /** 食尸：已打开过的尸体与本次已拿取数量。 */
    private final Set<UUID> openedCorpses = new HashSet<>();
    public int ghoulItemsTaken = 0;
    private long ghoulReadyAt = 0L;

    // 滑铲
    private boolean sliding = false;
    private double slideDirX = 0, slideDirZ = 0;
    private double slideTravelled = 0, slideDistance = 0;
    private int slideTicks = 0, slideCap = 0;
    private Vec3 slidePrevPos = null;

    private int syncTickCounter = 0;

    public JiaLeKillerRoleData(RoleDataContext context) {
        super(context);
    }

    @Nullable
    public static JiaLeKillerRoleData of(@Nullable Player player) {
        if (player == null) {
            return null;
        }
        return RoleData.getNullable(JiaLeKillerRoleData.class, player);
    }

    /** 玩家当前是否装备了指定能力（供陷阱实体等外部逻辑判断）。 */
    public boolean hasAbility(JiaLeAbility ability) {
        return ability != null && unlocked.contains(ability.id());
    }

    public static boolean isUsingAbility(@Nullable Player player, JiaLeAbility ability) {
        JiaLeKillerRoleData data = of(player);
        return data != null && data.hasAbility(ability);
    }

    @Nullable
    public JiaLeAbility activeAbility() {
        return JiaLeAbility.byId(active);
    }

    // ==================== 击杀 / 里程碑 ====================

    private static int earnedChoices(int kills) {
        int earned = 0;
        for (int milestone : MILESTONES) {
            if (kills >= milestone) {
                earned++;
            }
        }
        return earned;
    }

    /** 下一次解锁还需要多少击杀；已满返回 -1。 */
    public int nextMilestone() {
        for (int milestone : MILESTONES) {
            if (kills < milestone) {
                return milestone;
            }
        }
        return -1;
    }

    /** 由角色 onKill 调用；killer 必须是本数据所属玩家。 */
    public void onKill(@Nullable Player killer) {
        if (killer != this.player) {
            return;
        }
        int before = earnedChoices(kills);
        kills++;
        int after = earnedChoices(kills);
        choices = Math.max(0, after - unlocked.size());
        if (after > before) {
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.jiale_killer.milestone",
                        String.valueOf(kills), String.valueOf(choices)).withStyle(ChatFormatting.GOLD), true);
            }
        }
        sync();
    }

    // ==================== 选择 / 切换 ====================

    /** 服务端打开选择界面（没有选择次数时也允许打开，用于查看已解锁能力）。 */
    public void openSelection(ServerPlayer player) {
        ServerPlayNetworking.send(player, new JiaLeOpenSelectS2CPacket());
    }

    /**
     * 选择一个能力。服务端会完整复检：职业数据、存活、选择次数、是否重复。
     *
     * @return 是否成功
     */
    public boolean selectAbility(ServerPlayer player, @Nullable String abilityId) {
        if (player != this.player) {
            return false;
        }
        JiaLeAbility ability = JiaLeAbility.byId(abilityId);
        if (ability == null) {
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.need_alive")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        if (unlocked.contains(ability.id())) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.already_unlocked")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        if (choices <= 0) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.no_choice")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        unlocked.add(ability.id());
        choices = Math.max(0, earnedChoices(kills) - unlocked.size());

        if (ability.kind() == JiaLeAbility.Kind.ACTIVE && activeAbility() == null) {
            active = ability.id();
        }
        if (ability.kind() == JiaLeAbility.Kind.ITEM) {
            grantItem(player, ability);
        }

        player.displayClientMessage(Component.translatable("message.noellesroles.jiale_killer.unlocked",
                Component.translatable(ability.nameKey()), String.valueOf(choices)).withStyle(ChatFormatting.GREEN),
                true);
        sync();
        return true;
    }

    private void grantItem(ServerPlayer player, JiaLeAbility ability) {
        ItemStack stack = ability.createGrantStack();
        if (stack == null) {
            return;
        }
        if (!RoleUtils.insertStackInFreeSlot(player, stack)) {
            player.drop(stack, false);
        }
    }

    /**
     * Shift + G：打开选择界面（有选择次数时可解锁，没有时只查看）。
     */
    public void manage(ServerPlayer player) {
        if (player != this.player) {
            return;
        }
        openSelection(player);
    }

    /**
     * 切换技能键（Y）：在已解锁的主动能力之间循环。
     */
    public void cycleActive(ServerPlayer player) {
        if (player != this.player) {
            return;
        }
        List<JiaLeAbility> actives = new ArrayList<>();
        for (String id : unlocked) {
            JiaLeAbility ability = JiaLeAbility.byId(id);
            if (ability != null && ability.kind() == JiaLeAbility.Kind.ACTIVE) {
                actives.add(ability);
            }
        }
        if (actives.isEmpty()) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.no_switch")
                            .withStyle(ChatFormatting.GRAY),
                    true);
            return;
        }
        JiaLeAbility current = activeAbility();
        int index = current == null ? -1 : actives.indexOf(current);
        JiaLeAbility next = actives.get((index + 1) % actives.size());
        active = next.id();
        player.displayClientMessage(Component.translatable("message.noellesroles.jiale_killer.switched",
                Component.translatable(next.nameKey())).withStyle(ChatFormatting.AQUA), true);
        sync();
    }

    /**
     * G：使用当前选中的主动能力。
     */
    public boolean useActive(ServerPlayer player) {
        if (player != this.player) {
            return false;
        }
        JiaLeAbility ability = activeAbility();
        if (ability == null) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.no_active")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        if (ability.kind() != JiaLeAbility.Kind.ACTIVE) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.not_active",
                            Component.translatable(ability.nameKey())).withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        int cooldown = cooldownSeconds(ability);
        // 相位转移进行中时，G 是「提前退出」，不能被 45 秒冷却挡住。
        if (cooldown > 0 && !(ability == JiaLeAbility.PHASE && phaseState == 2)) {
            player.displayClientMessage(Component.translatable("message.noellesroles.jiale_killer.cooldown",
                    String.valueOf(cooldown)).withStyle(ChatFormatting.RED), true);
            return false;
        }

        // 锚点：第一次按只放点，不进入冷却；第二次才传送。
        if (ability == JiaLeAbility.ANCHOR && !anchorPlaced) {
            anchorPlaced = true;
            anchorX = player.getX();
            anchorY = player.getY();
            anchorZ = player.getZ();
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.anchor_placed")
                            .withStyle(ChatFormatting.AQUA),
                    true);
            player.serverLevel().sendParticles(ParticleTypes.END_ROD, anchorX, anchorY + 0.2D, anchorZ, 12,
                    0.35D, 0.2D, 0.35D, 0.01D);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.ENDER_EYE_LAUNCH,
                    SoundSource.PLAYERS, 1.0F, 1.2F);
            sync();
            return true;
        }

        // 亡语杀手的「假死」是技能：按技能键切换假死状态（以尸体形态出现），
        // 不是「被击杀时触发」的被动。
        if (ability == JiaLeAbility.FAKE_DEATH) {
            if (!hasAbility(JiaLeAbility.FAKE_DEATH)) {
                return false;
            }
            fakeDeathActive = !fakeDeathActive;
            var insane = org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.KEY
                    .get(player);
            insane.isActive = fakeDeathActive;
            insane.sync();
            ServerPlayNetworking.send(player,
                    new org.agmas.noellesroles.packet.ToggleInsaneSkillC2SPacket(fakeDeathActive));
            if (fakeDeathActive) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.insane_killer.ability_activated")
                                .withStyle(ChatFormatting.GREEN),
                        true);
            } else {
                setCooldown(JiaLeAbility.FAKE_DEATH, 45);
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.insane_killer.ability_deactivated")
                                .withStyle(ChatFormatting.RED),
                        true);
            }
            sync();
            return true;
        }

        JiaLeAbilityActions.Result result = JiaLeAbilityActions.activate(this, player, ability);
        if (result == JiaLeAbilityActions.Result.FAIL) {
            return false;
        }
        if (result == JiaLeAbilityActions.Result.SUCCESS) {
            setReady(ability, now() + ability.cooldownSeconds() * 20L);
        }
        sync();
        return true;
    }

    // ==================== 冷却 ====================

    private long now() {
        return GameUtils.getTicksFromGameStart(player.level());
    }

    public int cooldownSeconds(JiaLeAbility ability) {
        Long end = readyAt.get(ability.id());
        if (end == null) {
            return 0;
        }
        long remain = end - now();
        return remain <= 0 ? 0 : (int) ((remain + 19L) / 20L);
    }

    private void setReady(JiaLeAbility ability, long end) {
        readyAt.put(ability.id(), end);
    }

    /** 外部（相位转移等）用：直接设置某能力的冷却。 */
    public void setCooldown(JiaLeAbility ability, int seconds) {
        setReady(ability, now() + seconds * 20L);
    }

    // ==================== 被动：小丑疯魔 / 巫毒 ====================

    /**
     * 小丑疯魔[削弱]：被好人击杀时触发 12 秒疯魔并取消这次死亡；疯魔结束后直接死亡。
     *
     * @return 是否触发（true 表示调用方需要取消本次死亡）
     */
    public boolean tryJesterMadness(ServerPlayer player) {
        if (jesterUsed || !hasAbility(JiaLeAbility.JESTER_MADNESS)) {
            return false;
        }
        SREPlayerPsychoComponent psycho = SREPlayerPsychoComponent.KEY.get(player);
        if (!psycho.startPsycho_time(12 * 20, 0)) {
            return false;
        }
        jesterUsed = true;
        jesterDeathPending = true;
        player.displayClientMessage(
                Component.translatable("message.noellesroles.jiale_killer.jester_madness")
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD),
                true);
        sync();
        return true;
    }

    /** 疯魔结束回调：小丑疯魔的收尾直接死亡。 */
    public void onPsychoOver() {
        if (!jesterDeathPending) {
            return;
        }
        jesterDeathPending = false;
        sync();
        if (player instanceof ServerPlayer sp) {
            tryVoodoo(sp);
            GameUtils.forceKillPlayer(sp, true, null, Noellesroles.id("jiale_jester_madness"));
        }
    }

    /**
     * 巫毒绑定[调整]：死亡时随机带走一名存活的平民。
     *
     * @return 是否触发
     */
    public boolean tryVoodoo(ServerPlayer player) {
        if (voodooUsed || !hasAbility(JiaLeAbility.VOODOO)) {
            return false;
        }
        voodooUsed = true;
        sync();
        if (!(player.level() instanceof ServerLevel level)) {
            return true;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
        List<ServerPlayer> candidates = new ArrayList<>();
        for (ServerPlayer target : level.players()) {
            if (target == player || !GameUtils.isPlayerAliveAndSurvival(target)) {
                continue;
            }
            if (gameWorld.isInnocent(target)) {
                var role = gameWorld.getRole(target);
                // 「平民」不含警长/义警队伍。
                if (role != null && role.isVigilanteTeam()) {
                    continue;
                }
                candidates.add(target);
            }
        }
        if (candidates.isEmpty()) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.voodoo_no_target")
                            .withStyle(ChatFormatting.GRAY),
                    true);
            return true;
        }
        ServerPlayer victim = candidates.get(level.random.nextInt(candidates.size()));
        player.displayClientMessage(Component.translatable("message.noellesroles.jiale_killer.voodoo_take",
                victim.getName()).withStyle(ChatFormatting.DARK_RED), true);
        if (CharaCrossRole.handleVoodooTrigger(player, victim)) return true;
        GameUtils.forceKillPlayer(victim, true, player, Noellesroles.id("jiale_voodoo"));
        return true;
    }

    // ==================== 假死（技能 / 视觉伪装） ====================

    // 假死的实际状态只有 fakeDeathActive；尸体形态由客户端渲染 mixin 处理。

    /** 死亡/换职时关闭假死，避免客户端残留尸体体。 */
    public void cancelFakeDeath(ServerPlayer player) {
        if (!fakeDeathActive) {
            return;
        }
        fakeDeathActive = false;
        var insane = org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.KEY
                .get(player);
        if (insane.isActive) {
            insane.isActive = false;
            insane.sync();
        }
        ServerPlayNetworking.send(player,
                new org.agmas.noellesroles.packet.ToggleInsaneSkillC2SPacket(false));
        sync();
    }

    // ==================== 相位转移 ====================

    public boolean startPhase(ServerPlayer player) {
        if (hasAbility(JiaLeAbility.PHASE) == false) {
            return false;
        }
        if (phaseState == 2) {
            endPhase(player, true);
            return true;
        }
        if (phaseState != 0 || cooldownSeconds(JiaLeAbility.PHASE) > 0) {
            return false;
        }
        phaseState = 1;
        phaseTicks = 30;
        player.addEffect(new MobEffectInstance(ModEffects.USED_BANED, 32, 0, false, false, true));
        player.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, 32, 0, false, false, true));
        if (player.level() instanceof ServerLevel level) {
            level.playSound(null, player.blockPosition(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.7F, 0.5F);
        }
        player.displayClientMessage(
                Component.translatable("message.noellesroles.jiale_killer.phase_shifting")
                        .withStyle(ChatFormatting.DARK_PURPLE),
                true);
        sync();
        return true;
    }

    private void enterPhase(ServerPlayer player) {
        phaseState = 2;
        phaseTicks = 160;
        player.removeEffect(ModEffects.USED_BANED);
        player.removeEffect(ModEffects.SKILL_BANED);
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 162, 0, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 162, 1, false, false, true));
        player.addEffect(new MobEffectInstance(ModEffects.USED_BANED, 162, 0, false, false, true));
        player.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, 162, 0, false, false, true));
        setCooldown(JiaLeAbility.PHASE, JiaLeAbility.PHASE.cooldownSeconds());
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0D, player.getZ(), 30, 0.5D,
                    0.8D, 0.5D, 0.5D);
            level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F,
                    0.5F);
        }
        sync();
    }

    private void endPhase(ServerPlayer player, boolean early) {
        if (phaseState != 2) {
            return;
        }
        player.removeEffect(MobEffects.INVISIBILITY);
        player.removeEffect(MobEffects.MOVEMENT_SPEED);
        player.removeEffect(ModEffects.USED_BANED);
        player.removeEffect(ModEffects.INVINCIBLE);
        phaseState = 3;
        phaseTicks = 30;
        player.addEffect(new MobEffectInstance(ModEffects.USED_BANED, 32, 0, false, false, true));
        player.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, 32, 0, false, false, true));
        if (player.level() instanceof ServerLevel level) {
            level.playSound(null, player.blockPosition(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.7F, 1.5F);
            level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0D, player.getZ(), 30, 0.5D,
                    0.8D, 0.5D, 0.5D);
        }
        sync();
    }

    // ==================== 阴谋书页 ====================

    /**
     * 阴谋书页[削弱]：猜中 → 40 秒后目标死亡；猜错 → 自己立刻死亡。
     *
     * @return 是否猜中
     */
    public boolean makeConspiracyGuess(ServerPlayer player, @Nullable UUID targetUuid,
            @Nullable ResourceLocation guessedRole) {
        if (player != this.player || targetUuid == null || guessedRole == null) {
            return false;
        }
        Player target = player.level().getPlayerByUUID(targetUuid);
        if (target == null) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        var actualRole = gameWorld.getRole(target);
        if (actualRole == null) {
            return false;
        }
        if (actualRole.identifier().equals(guessedRole)) {
            conspiracyTicks.put(targetUuid, 40 * 20);
            player.displayClientMessage(Component.translatable("message.noellesroles.jiale_killer.conspiracy_correct",
                    target.getName()).withStyle(ChatFormatting.GREEN), true);
            target.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.conspiracy_marked")
                            .withStyle(ChatFormatting.DARK_PURPLE),
                    true);
            sync();
            return true;
        }
        player.displayClientMessage(
                Component.translatable("message.noellesroles.jiale_killer.conspiracy_wrong")
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
                true);
        GameUtils.forceKillPlayer(player, true, null, Noellesroles.id("jiale_conspiracy_backfire"));
        if (actualRole == ModRoles.CHARA)
            CharaCrossRole.onConspiracyWrongOnChara(player, target, GameUtils.isPlayerEliminated(player));
        else if (ModRoles.CHARA.identifier().equals(guessedRole)) CharaCrossRole.onConspiracyMisguessedChara(player);
        return false;
    }

    private void tickConspiracy(ServerPlayer player) {
        if (conspiracyTicks.isEmpty()) {
            return;
        }
        List<UUID> finished = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : conspiracyTicks.entrySet()) {
            int remain = entry.getValue() - 1;
            if (remain <= 0) {
                finished.add(entry.getKey());
            } else {
                entry.setValue(remain);
            }
        }
        for (UUID uuid : finished) {
            conspiracyTicks.remove(uuid);
            Player target = player.level().getPlayerByUUID(uuid);
            if (target != null && !CharaCrossRole.isChara(target) && GameUtils.isPlayerAliveAndSurvival(target)) {
                GameUtils.forceKillPlayer(target, true, player, Noellesroles.id("jiale_conspiracy"));
                player.displayClientMessage(Component.translatable("message.noellesroles.jiale_killer.conspiracy_killed",
                        target.getName()).withStyle(ChatFormatting.GOLD), true);
            }
        }
    }

    // ==================== 食尸 ====================

    public boolean canLootCorpse(PlayerBodyEntity body) {
        if (!hasAbility(JiaLeAbility.GHOUL_EAT)) {
            return false;
        }
        if (body.isCorrupted()) {
            return false;
        }
        if (player.level().isClientSide ? clientGhoulCooldown > 0 : now() < ghoulReadyAt) {
            return false;
        }
        return !openedCorpses.contains(body.getUUID());
    }

    public void onCorpseChestClosed(ServerPlayer player, PlayerBodyEntity body) {
        openedCorpses.add(body.getUUID());
        ghoulReadyAt = now() + JiaLeAbility.GHOUL_EAT.cooldownSeconds() * 20L;
        clientGhoulCooldown = JiaLeAbility.GHOUL_EAT.cooldownSeconds();
        setCooldown(JiaLeAbility.GHOUL_EAT, JiaLeAbility.GHOUL_EAT.cooldownSeconds());
        body.setCorrupted(true);
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.SMOKE, body.getX(), body.getY() + 0.4D, body.getZ(), 20, 0.5D, 0.3D,
                    0.5D, 0.02D);
        }
        if (body.getPlayerUuid() != null && player.getServer() != null) {
            ServerPlayer dead = player.getServer().getPlayerList().getPlayer(body.getPlayerUuid());
            if (dead != null) {
                SREPlayerShopComponent deadShop = SREPlayerShopComponent.KEY.get(dead);
                int gained = Math.max(0, deadShop.balance * 40 / 100);
                if (gained > 0) {
                    deadShop.setBalance(deadShop.balance - gained);
                    SREPlayerShopComponent.KEY.get(player).addToBalance(gained);
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.jiale_killer.ghoul_coins",
                                    String.valueOf(gained)).withStyle(ChatFormatting.GOLD),
                            true);
                }
            }
        }
        resetGhoulSession();
        sync();
    }

    public void resetGhoulSession() {
        ghoulItemsTaken = 0;
    }

    // ==================== 滑铲 ====================

    public boolean startSlide(ServerPlayer player) {
        if (sliding || !GameUtils.isPlayerAliveAndSurvival(player) || cooldownSeconds(JiaLeAbility.SLIDE) > 0) {
            return false;
        }
        float yawRadians = (float) (player.getYRot() * Math.PI / 180.0D);
        slideDirX = -Math.sin(yawRadians);
        slideDirZ = Math.cos(yawRadians);
        sliding = true;
        slideTravelled = 0;
        slideDistance = JidongzheRole.SLIDE_MAX_DISTANCE;
        slideTicks = 0;
        slideCap = JidongzheRole.SLIDE_MAX_TICKS + JidongzheRole.SLIDE_TICK_TOLERANCE;
        slidePrevPos = player.position();
        applySlideStepHeight(player, true);
        broadcastSlidePose(player, true, slideCap);
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.1D, player.getZ(), 10, 0.3D,
                    0.08D, 0.3D, 0.06D);
        }
        setCooldown(JiaLeAbility.SLIDE, JiaLeAbility.SLIDE.cooldownSeconds());
        return true;
    }

    private void tickSlide(ServerPlayer player) {
        if (!sliding) {
            return;
        }
        Vec3 pos = player.position();
        if (slidePrevPos != null) {
            slideTravelled += pos.subtract(slidePrevPos).horizontalDistance();
        }
        slidePrevPos = pos;
        slideTicks++;
        if (slideTravelled >= slideDistance || slideTicks >= slideCap) {
            endSlide(player);
            return;
        }
        double progress = Math.min(1.0D, slideTravelled / slideDistance);
        double ratio = JidongzheRole.SLIDE_START_SPEED_RATIO
                - (JidongzheRole.SLIDE_START_SPEED_RATIO - JidongzheRole.SLIDE_END_SPEED_RATIO) * progress;
        double speed = JidongzheRole.SLIDE_SPEED_PER_TICK * ratio;
        Vec3 current = player.getDeltaMovement();
        player.setDeltaMovement(slideDirX * speed, current.y, slideDirZ * speed);
        player.hurtMarked = true;
    }

    private void endSlide(ServerPlayer player) {
        if (!sliding) {
            return;
        }
        sliding = false;
        applySlideStepHeight(player, false);
        broadcastSlidePose(player, false, 0);
    }

    private void applySlideStepHeight(ServerPlayer player, boolean enable) {
        AttributeInstance attribute = player.getAttribute(Attributes.STEP_HEIGHT);
        if (attribute == null) {
            return;
        }
        attribute.removeModifier(JidongzheRole.SLIDE_STEP_MODIFIER_ID);
        if (enable) {
            attribute.addTransientModifier(new AttributeModifier(JidongzheRole.SLIDE_STEP_MODIFIER_ID,
                    JidongzheRole.SLIDE_STEP_HEIGHT_BONUS, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private void broadcastSlidePose(ServerPlayer player, boolean start, int durationTicks) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        JidongzheSlidePoseS2CPacket packet = new JidongzheSlidePoseS2CPacket(player.getId(), start, durationTicks);
        for (ServerPlayer target : level.players()) {
            ServerPlayNetworking.send(target, packet);
        }
    }

    // ==================== 恼鬼 ====================

    public void setVexState(List<UUID> ids, int ticks, @Nullable UUID target) {
        vexIds.clear();
        vexIds.addAll(ids);
        vexTicks = ticks;
        vexTarget = target;
        sync();
    }

    private void tickVex(ServerPlayer player) {
        if (vexTicks <= 0) {
            return;
        }
        vexTicks--;
        if (vexTicks % 20 == 0) {
            if (player.level() instanceof ServerLevel level) {
                List<Vec3> positions = new ArrayList<>();
                for (UUID id : vexIds) {
                    if (level.getEntity(id) instanceof org.agmas.noellesroles.game.roles.killer.huanmozhe.HuanmozheVexEntity vex
                            && vex.isAlive()) {
                        positions.add(vex.position());
                    }
                }
                if (!positions.isEmpty()) {
                    SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
                    for (ServerPlayer target : level.players()) {
                        if (target == player || !GameUtils.isPlayerAliveAndSurvival(target)) {
                            continue;
                        }
                        if (!gameWorld.isInnocent(target)) {
                            continue;
                        }
                        boolean inRange = false;
                        for (Vec3 vexPos : positions) {
                            if (target.position().distanceToSqr(vexPos) <= 25.0D) {
                                inRange = true;
                                break;
                            }
                        }
                        if (!inRange) {
                            continue;
                        }
                        io.wifi.starrailexpress.cca.SREPlayerMoodComponent mood = io.wifi.starrailexpress.cca.SREPlayerMoodComponent.KEY
                                .get(target);
                        mood.addMood(-0.05F);
                        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, false, true));
                        // 加强：san 值较低的目标额外承受低理智的眩晕表现
                        if (mood.getMood() < 0.4F) {
                            mood.addMood(-0.03F);
                            target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 60, 0, false, false, true));
                            target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false, true));
                        }
                    }
                }
            }
        }
        if (vexTicks <= 0) {
            discardVexes(player);
        }
    }

    public void discardVexes(ServerPlayer player) {
        if (player.level() instanceof ServerLevel level) {
            for (UUID id : vexIds) {
                var entity = level.getEntity(id);
                if (entity != null) {
                    entity.discard();
                }
            }
        }
        vexIds.clear();
        vexTicks = 0;
        vexTarget = null;
        sync();
    }

    // ==================== 每 tick ====================

    @Override
    public void clear() {
        // 换职/重置时清掉由本数据召唤的实体，避免恼鬼/假人/陷阱残留到下一局。
        if (player.level() instanceof ServerLevel level) {
            for (UUID id : vexIds) {
                var entity = level.getEntity(id);
                if (entity != null) {
                    entity.discard();
                }
            }
            if (decoyId != null) {
                var entity = level.getEntity(decoyId);
                if (entity != null) {
                    entity.discard();
                }
            }
            if (trapId != null) {
                var entity = level.getEntity(trapId);
                if (entity != null) {
                    entity.discard();
                }
            }
        }
        vexIds.clear();
        vexTicks = 0;
        decoyId = null;
        trapId = null;
        sliding = false;
        if (player instanceof ServerPlayer sp) {
            applySlideStepHeight(sp, false);
            if (phaseState != 0) {
                sp.removeEffect(MobEffects.INVISIBILITY);
                sp.removeEffect(ModEffects.USED_BANED);
                sp.removeEffect(ModEffects.INVINCIBLE);
            }
        }
        fakeDeathActive = false;
        if (player instanceof ServerPlayer sp) {
            var insane = org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.KEY.get(sp);
            if (insane.isActive) {
                insane.isActive = false;
                insane.sync();
            }
            ServerPlayNetworking.send(sp,
                    new org.agmas.noellesroles.packet.ToggleInsaneSkillC2SPacket(false));
        }
        phaseState = 0;
        phaseTicks = 0;
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.JIALE_KILLER)) {
            return;
        }

        if (GameUtils.isPlayerAliveAndSurvival(sp)) {
            // 假人被动（照抄幻术师）：选中「假人」后免疫闪光弹的 RAID_OMEN 致盲。
            if (hasAbility(JiaLeAbility.DECOY) && sp.hasEffect(MobEffects.RAID_OMEN)) {
                sp.removeEffect(MobEffects.RAID_OMEN);
            }
            // 静默潜行：身形若隐若现（每 20 刻闪 10 刻隐身）
            if (now() < stealthEndAt && now() % 20L == 0L) {
                sp.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 10, 0, true, false, false));
            }
            tickVex(sp);
            tickSlide(sp);
            if (phaseTicks > 0) {
                phaseTicks--;
                if (phaseTicks <= 0) {
                    switch (phaseState) {
                        case 1 -> enterPhase(sp);
                        case 2 -> endPhase(sp, false);
                        case 3 -> {
                            phaseState = 0;
                            sp.removeEffect(ModEffects.USED_BANED);
                            sp.removeEffect(ModEffects.SKILL_BANED);
                            sync();
                        }
                        default -> {
                        }
                    }
                } else if (phaseState == 2 && phaseTicks % 20 == 0) {
                    if (sp.level() instanceof ServerLevel level) {
                        level.sendParticles(ParticleTypes.PORTAL, sp.getX(), sp.getY() + 0.8D, sp.getZ(), 8, 0.4D,
                                0.6D, 0.4D, 0.02D);
                    }
                }
            }
        } else {
            // 死亡时收尾滑铲/相位，避免复活后残留踏步高度或相位状态。
            if (sliding) {
                endSlide(sp);
            }
            if (phaseState != 0) {
                phaseState = 0;
                phaseTicks = 0;
                sp.removeEffect(MobEffects.INVISIBILITY);
                sp.removeEffect(MobEffects.MOVEMENT_SPEED);
                sp.removeEffect(ModEffects.USED_BANED);
                sp.removeEffect(ModEffects.INVINCIBLE);
            }
        }
        tickConspiracy(sp);

        // 客户端 HUD：只同步「当前能力剩余秒数」和阶段标志，避免每 tick 发包
        syncTickCounter++;
        if (syncTickCounter >= 20) {
            syncTickCounter = 0;
            int sec = activeAbility() == null ? 0 : cooldownSeconds(activeAbility());
            String id = activeAbility() == null ? "" : activeAbility().id();
            int ghoulSec = (int) Math.max(0L, (ghoulReadyAt - now() + 19L) / 20L);
            boolean changed = sec != clientActiveCooldown || !id.equals(clientActiveCooldownId)
                    || ghoulSec != clientGhoulCooldown;
            if (changed) {
                clientActiveCooldown = sec;
                clientActiveCooldownId = id;
                clientGhoulCooldown = ghoulSec;
                sync();
            }
        }
    }

    /** 静默潜行：记录结束时刻，不额外存状态。 */
    public void markStealthEnd(int seconds) {
        stealthEndAt = now() + seconds * 20L;
    }

    public void setDecoy(@Nullable UUID id) {
        decoyId = id;
    }

    @Nullable
    public UUID decoyId() {
        return decoyId;
    }

    public void setTrap(@Nullable UUID id) {
        trapId = id;
    }

    @Nullable
    public UUID trapId() {
        return trapId;
    }

    public boolean trapAlive(ServerLevel level) {
        if (trapId == null) {
            return false;
        }
        var entity = level.getEntity(trapId);
        return entity != null && !entity.isRemoved();
    }

    // ==================== 同步 ====================

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider provider) {
        tag.putInt("kills", kills);
        tag.putInt("choices", choices);
        ListTag list = new ListTag();
        for (String id : unlocked) {
            list.add(StringTag.valueOf(id));
        }
        tag.put("unlocked", list);
        tag.putString("active", active == null ? "" : active);
        JiaLeAbility activeAbility = activeAbility();
        tag.putInt("activeCd", activeAbility == null ? 0 : cooldownSeconds(activeAbility));
        tag.putInt("ghoulCd", clientGhoulCooldown);
        tag.putBoolean("phase", phaseState == 2);
        tag.putBoolean("jester", jesterDeathPending);
        tag.putBoolean("voodoo", voodooUsed);
        tag.putBoolean("anchor", anchorPlaced);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider provider) {
        kills = tag.getInt("kills");
        choices = tag.getInt("choices");
        unlocked.clear();
        if (tag.contains("unlocked", Tag.TAG_LIST)) {
            ListTag list = tag.getList("unlocked", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                String id = list.getString(i);
                if (JiaLeAbility.byId(id) != null) {
                    unlocked.add(id);
                }
            }
        }
        active = tag.getString("active");
        clientActiveCooldown = tag.getInt("activeCd");
        clientGhoulCooldown = tag.getInt("ghoulCd");
        JiaLeAbility activeAbility = activeAbility();
        clientActiveCooldownId = activeAbility == null ? "" : activeAbility.id();
        clientPhase = tag.getBoolean("phase");
        clientJester = tag.getBoolean("jester");
        clientVoodoo = tag.getBoolean("voodoo");
        clientAnchor = tag.getBoolean("anchor");
    }
}
