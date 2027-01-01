package pro.fazeclan.river.stupid_express.modifier.refugee.cca;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSpectators;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaArchiveSavedData;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets;
import org.agmas.noellesroles.game.moment.MomentType;
import org.agmas.noellesroles.game.apocalypse.SeventhSealManager;

import org.agmas.noellesroles.game.chat.RoleChatPhases;
import org.agmas.noellesroles.role_data.neutral.MonokumaRoleData;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.RemoveStatusBarPayload;
import io.wifi.starrailexpress.network.TriggerStatusBarPayload;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostItems;
import org.agmas.noellesroles.api.time.TimeRewind;
import org.agmas.noellesroles.api.time.TimeRewindAreaSnapshot;
import org.agmas.noellesroles.api.time.TimeRewindSnapshot;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import io.wifi.starrailexpress.api.data.RoleData;
import org.agmas.noellesroles.game.moment.MomentManager;
import org.agmas.noellesroles.role_data.neutral.AmonRoleData;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.game.transition.LooseEndAwakenPayload;
import org.agmas.noellesroles.game.transition.LooseEndOmenPayload;
import org.agmas.noellesroles.game.transition.RoleTransitionRules;
import org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEventsRegister;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRoleData;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilSessions;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.agmas.noellesroles.utils.RoleUtils;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import org.ladysnake.cca.api.v3.util.CheckEnvironment;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.utils.StupidRoleUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

public class RefugeeComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<RefugeeComponent> KEY = ComponentRegistry.getOrCreate(
            StupidExpress.id("refugee"),
            RefugeeComponent.class);

    private final HashMap<UUID, PlayerStatsBeforeRefugee> players_stats = new HashMap<>();
    private final HashMap<UUID, TimeRewindSnapshot> playerSnapshots = new HashMap<>();
    private final HashMap<UUID, CompoundTag> suspendedAmons = new HashMap<>();
    private TimeRewindAreaSnapshot areaSnapshot;
    private final Level level;
    // 同一世界跨局轮换，避免每局只有一名难民时重复抽到同一职业。
    private final List<SRERole> remainingVariants = new ArrayList<>(3);
    private SRERole lastVariant;

    @Override
    public boolean shouldSyncWith(ServerPlayer sp) {
        return true;
    }
    public void clear(){
        clearCharaRewind("stop");
        isAnyRevivals = false;
        this.pendingRevivals.clear();
        this.pendingWho = null;
        this.isPendingRestore = false;
        this.wasTimeFrozen = false;
        this.lastTime = -1;
        this.suspendedAmons.clear();
        clearSnapshots();
    }

    /** 仅在对局结束时清空未消耗的 OP 强制劫持预约，避免开局重置误清大厅预挂的标记。 */
    public void clearForcedHijacks() {
        forcedRefugeeHijack.clear();
    }

    public void removePlayerSnapshot(UUID playerId) {
        players_stats.remove(playerId);
        playerSnapshots.remove(playerId);
        suspendedAmons.remove(playerId);
    }

    private void clearSnapshots() {
        players_stats.clear();
        playerSnapshots.clear();
        areaSnapshot = null;
    }

    public List<RefugeeData> getPendingRevivals() {
        return pendingRevivals;
    }

    private final List<RefugeeData> pendingRevivals = new ArrayList<>();
    public boolean isAnyRevivals = false;
    public boolean isCharaHijackActive = false;
    public boolean isNativeCharaRewindActive = false;
    private UUID charaRewindUuid;
    private String pendingCharaRewindKind;
    private final java.util.Set<UUID> forcedRefugeeHijack = new java.util.HashSet<>();

    public boolean isCharaRewindActive() {
        return isCharaHijackActive || isNativeCharaRewindActive;
    }

    public @org.jetbrains.annotations.Nullable UUID charaRewindOwner() {
        return isCharaRewindActive() ? charaRewindUuid : null;
    }

    public boolean isCharaRewindOwner(UUID id) {
        return isCharaRewindActive() && id != null && id.equals(charaRewindUuid);
    }

    public boolean rewindActive() {
        return isAnyRevivals || isCharaRewindActive();
    }

    public boolean isHijacker(UUID id) {
        return isCharaHijackActive && isCharaRewindOwner(id);
    }

    public void forceHijack(UUID id) {
        forcedRefugeeHijack.add(id);
        for (var data : pendingRevivals) {
            if (data.uuid.equals(id) && !data.isRevive) {
                data.pityExempt = false;
                if (data.hijackState == 2) data.hijackState = 0;
            }
        }
    }

    public @org.jetbrains.annotations.Nullable String hijackExclusionReason(ServerLevel world) {
        if (isAnyRevivals) return "desperado";
        if (isCharaRewindActive()) return "hijack";
        if (CharaMeta.nativeCharaPresent(world)) return "native_chara";
        if (MomentManager.hasTriggered(world, MomentType.CHARA_JUDGEMENT)) return "judgement_used";
        for (var role : gameWorldComponent(world).getRoles().values()) {
            if (role != null && (role == ModRoles.GODFATHER || role.isMafiaTeam())) return "godfather";
        }
        if (SeventhSealManager.frozen(world) || SeventhSealManager.isBuffering(world)
                || SeventhSealManager.battle(world)) return "seventh_seal";
        if (CharaMeta.locked(world)) return "locked";
        return null;
    }

    private boolean excluded(ServerLevel world) {
        return hijackExclusionReason(world) != null;
    }

    private void decideHijack(RefugeeData data, ServerPlayer player, long left) {
        if (data.hijackState == 0) {
            data.pityExempt = excluded(player.serverLevel());
            int chance = CharaArchiveSavedData.get(player.serverLevel()).hijackChance(data.uuid);
            boolean hit = !data.pityExempt && (forcedRefugeeHijack.contains(data.uuid)
                    || chance > 0 && player.getRandom().nextInt(100) < chance);
            data.hijackState = hit ? 1 : 2;
            if (hit) CharaMeta.hijackOmen(player, data.revivalTime);
        }
        if (data.hijackState != 1 || left <= 0) return;
        if (left <= 200 && !data.late) {
            data.early = data.late = true;
            CharaMeta.whisper(player, true);
        } else if (left <= 480 && !data.early) {
            data.early = true;
            CharaMeta.whisper(player, false);
        }
    }

    private void clearCharaRewind(String action) {
        boolean active = isCharaRewindActive();
        isCharaHijackActive = isNativeCharaRewindActive = false;
        charaRewindUuid = null;
        pendingCharaRewindKind = null;
        if (active && level instanceof ServerLevel world) {
            CharaSpectators.finish(world, action);
            MomentManager.resumeFromCharaHijack(world);
        }
    }

    public static boolean allowsCombat(Player player) {
        var state = KEY.get(player.level());
        if (!state.isAnyRevivals || state.isPendingRestore) return false;
        var role = RoleUtils.getPlayerRole(player);
        return role != null && (role == ModRoles.CHARA || role == ModRoles.WHITE_KNIGHT
                || role == ModRoles.RED_KNIGHT || role == ModRoles.PALE_KNIGHT
                || role == ModRoles.SOUL_APOSTLE || role == ModRoles.BLOOD_JUDGE);
    }

    public boolean isPendingRestore = false;
    private Player pendingWho = null;
    private boolean wasTimeFrozen;

    public RefugeeComponent(Level level) {
        this.level = level;
    }

    @Override
    public void serverTick() {
        if (pendingRevivals.isEmpty() && !isPendingRestore && !isCharaRewindActive()) {
            return;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        if (isCharaRewindActive()) CharaSpectators.tick(serverLevel);
        long currentTime = level.getGameTime();
        // 时停期间倒计时也冻结，否则解冻瞬间会同时触发复活与强制结束。
        boolean timeFrozen = SREGameTimeComponent.KEY.get(level).timeFrozen;
        boolean freezeChanged = wasTimeFrozen != timeFrozen;
        wasTimeFrozen = timeFrozen;
        // 亡命时刻因为「亡命徒已经不在场上」而需要收尾时置位：
        // 例如最后一名亡命徒掉线，或在时限内被别的机制带走却没有走到死亡事件。
        boolean lostTrackedLooseEnd = false;

        for (RefugeeData data : new ArrayList<>(pendingRevivals)) {
            if (data.isDead) {
                continue;
            }
            ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(data.uuid);
            // 玩家已离线：取消这次转化，避免亡命时刻被一个不在场的人永久拖住。
            if (player == null || player.hasDisconnected() || player.serverLevel() != serverLevel) {
                data.isDead = true;
                lostTrackedLooseEnd |= data.isRevive;
                continue;
            }
            // 还没到复活点的难民已经被别的手段（除颤器/死灵法师/骷髅等）救活：
            // 取消转化，绝不能把一名活着的玩家强行改成亡命徒并清空其背包。
            if (!data.isRevive && (GameUtils.isPlayerAliveAndSurvival(player)
                    || !WorldModifierComponent.KEY.get(level).isModifier(data.uuid, SEModifiers.REFUGEE))) {
                if (data.hijackState == 1) CharaMeta.hijackOmen(player, 0);
                data.isDead = true;
                CharaMeta.onNativeCharaRefugeeCancelled(player);
                continue;
            }
            // 除颤器正在拉人：让它的复活流程先走完，不要抢着把人变成亡命徒。
            if (!data.isRevive && DefibrillatorComponent.KEY.get(player).isDead) {
                if (data.hijackState == 1) CharaMeta.hijackOmen(player, 0);
                data.isDead = true;
                CharaMeta.onNativeCharaRefugeeCancelled(player);
                continue;
            }
            if (!data.isRevive && data.hijackState == 1 && isCharaRewindActive()) {
                data.hijackState = 2;
                data.pityExempt = true;
                CharaMeta.hijackOmen(player, 0);
            }
            if (timeFrozen || isCharaRewindActive() && !data.isRevive) {
                data.revivalTime++;
                continue;
            }
            if (!data.isRevive && data.revivalTime - currentTime <= 500)
                decideHijack(data, player, data.revivalTime - currentTime);
            if (!data.isRevive && !data.omenSent && currentTime >= data.revivalTime - 60) {
                data.omenSent = true;
                var omen = new LooseEndOmenPayload(3000);
                for (ServerPlayer viewer : serverLevel.players()) {
                    ServerPlayNetworking.send(viewer, omen);
                }
            }
            if (!data.isRevive && currentTime >= data.revivalTime) {
                data.isRevive = true;
                boolean forced = forcedRefugeeHijack.remove(data.uuid);
                boolean blocked = excluded(serverLevel);
                data.pityExempt = blocked;
                if (data.hijackState == 1) CharaMeta.hijackOmen(player, 0);
                boolean hijack = !blocked && (forced || data.hijackState == 1
                        && CharaArchiveSavedData.get(serverLevel).hijackChance(data.uuid) > 0);
                reviveLooseEnd(data, hijack);
            }
            // 亡命时刻最长 150 秒：到点强制结算。
            if (data.isRevive && !data.isDead && currentTime >= data.revivalTime + LOOSE_END_MOMENT_TICKS) {
                data.isDead = true;
                if (GameUtils.isPlayerAliveAndSurvival(player)) {
                    GameUtils.killPlayer(player, true, null, StupidExpress.id("loose_end"), true);
                } else if (isAnyRevivals && !hasOtherLooseEndAlive(player)) {
                    // 目标已经不在存活状态（死亡事件没有触发回溯）：仍然要结束亡命时刻，
                    // 否则技能禁用 / 语音静音 / 禁用会议会永久挂在这局上。
                    lostTrackedLooseEnd = true;
                }
            }
        }
        boolean removed = pendingRevivals.removeIf(data -> data.isDead);

        // 兜底：时刻仍处于激活状态，但场上已没有任何存活的亡命徒（含变体）——收尾回溯。
        if (lostTrackedLooseEnd && isAnyRevivals && !hasOtherLooseEndAlive(null)
                && pendingRevivals.stream().noneMatch(data -> data.isRevive && !data.isDead)) {
            isPendingRestore = true;
            pendingWho = null; // 回溯本身与具体是谁死亡无关，交给 afterLooseEndTryRestore 兜底。
        }

        // 兜底：审判期间若宿主已不在场上且未进入 LV 20 抹除锁定，主动触发回溯防卡死。
        if (isCharaRewindActive() && !isPendingRestore && !CharaMeta.locked(serverLevel)) {
            ServerPlayer owner = charaRewindUuid == null ? null
                    : serverLevel.getServer().getPlayerList().getPlayer(charaRewindUuid);
            boolean inCowboyDuel = charaRewindUuid != null && CowboyDuelManager.isInDuel(charaRewindUuid);
            if (owner == null || owner.hasDisconnected()
                    || (!inCowboyDuel && (owner.serverLevel() != serverLevel
                    || !GameUtils.isPlayerAliveAndSurvival(owner)
                    || gameWorldComponent(serverLevel).getRole(owner) != ModRoles.CHARA))) {
                if (owner != null && !owner.hasDisconnected()) {
                    onCharaRewindFailed(owner, null);
                } else {
                    if (pendingCharaRewindKind == null)
                        pendingCharaRewindKind = isCharaHijackActive ? "hijack" : "abort";
                    isPendingRestore = true;
                }
            }
        }

        // 每200 tick（10秒）发送一次倒计时提示
        if (!isCharaRewindActive() && currentTime % 200 == 0) {
            sendCountdownMessages();
        }
        if (removed || freezeChanged) {
            this.sync();
        }
        if (isPendingRestore) {
            isPendingRestore = false;
            Player who = pendingWho;
            pendingWho = null;
            if (isCharaRewindActive()) restoreCharaRewind(serverLevel);
            else afterLooseEndTryRestore(who);
        }
    }

    /**
     * 场上是否还有另一名存活的亡命徒（含屠夫/清算者等变体）。
     *
     * @param exclude 需要排除的玩家（通常是刚刚死亡/即将死亡的那名亡命徒），可为 {@code null}
     */
    private boolean hasOtherLooseEndAlive(Player exclude) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        var gameWorldComponent = SREGameWorldComponent.KEY.get(serverLevel);
        for (ServerPlayer p : serverLevel.getServer().getPlayerList().getPlayers()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p)) {
                continue;
            }
            if (exclude != null && p.getUUID().equals(exclude.getUUID())) {
                continue;
            }
            if (ModRoles.isLooseEndVariantPath(gameWorldComponent.getRole(p))) {
                return true;
            }
        }
        return false;
    }

    private void sendCountdownMessages() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        long currentTime = level.getGameTime();
        for (RefugeeData data : pendingRevivals) {
            if (data.isRevive || data.isDead || data.hijackState == 1) continue;
            ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(data.uuid);
            if (player == null) {
                continue;
            }

            long ticksRemaining = data.revivalTime - currentTime;
            int secondsRemaining = (int) ((ticksRemaining + 19) / 20);

            // 只在特定时间点发送消息（60秒、30秒、10秒）
            if (secondsRemaining == 60 || secondsRemaining == 30 || secondsRemaining == 10) {
                player.sendSystemMessage(
                        Component.translatable("hud.stupid_express.refugee.countdown", secondsRemaining), true);
            }
        }
    }

    public void sync() {
        KEY.sync(this.level);
    }

    /** 亡命时刻从亡命徒复活起的最大持续时间：150 秒（3000 tick）。 */
    public static final int LOOSE_END_MOMENT_TICKS = 3000;

    /**
     * 本次亡命时刻开始（第一名亡命徒复活）时的游戏时间。
     * <p>
     * 必须是实例字段：它是「回溯到哪个时刻」的唯一依据，跨局/跨世界不能复用；
     * 旧实现是 static，上一局的值会带进下一局，把游戏时钟直接改成上一局的数字。
     */
    private int lastTime = -1;

    private void reviveLooseEnd(RefugeeData data, boolean hijack) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(data.uuid);
        if (player == null) {
            return; // Player is offline
        }
        var oldRole = gameWorldComponent(serverLevel).getRole(player);
        var oldRoleId = oldRole == null ? TMMRoles.CIVILIAN.identifier()
                : RoleTransitionRules.captureOldDisplayRole(player, oldRole);

        if (SackGhostItems.isFinalDeath(player)) {
            data.isDead = true;
            return;
        }

        CowboyDuelManager.endArena();
        var i = GameUtils.roomToPlayer.get(data.uuid);
        if (i == null) {
            i = 1;
        }
        io.wifi.starrailexpress.api.data.RoleData.ifPresent(MonokumaRoleData.class, player, MonokumaRoleData::clear);
        WorldModifierComponent.KEY.get(player.serverLevel()).removeModifier(data.uuid, SEModifiers.REFUGEE);

        final var areasWorldComponent = AreasWorldComponent.KEY.get(serverLevel);
        var room = areasWorldComponent.getRoomPosition(i);
        final var roomPosition = room != null ? room
                : data.revivalFallback != null ? data.revivalFallback : player.position();
        player.teleportTo(serverLevel, roomPosition.x, roomPosition.y, roomPosition.z, player.getYRot(),
                player.getXRot());
        int survivors = serverLevel.getPlayers(GameUtils::isPlayerAliveAndSurvival).size();
        player.setGameMode(GameType.ADVENTURE);
        if (!hijack) SREWorldBlackoutComponent.KEY.get(player.level()).triggerBlackout();
        // Remove body entity
        var bodies = serverLevel.getAllEntities();

        List<Entity> bodiesToRemove = new ArrayList<>();
        for (var body : bodies) {
            if (body instanceof PlayerBodyEntity bodyEntity) {
                if (bodyEntity.getPlayerUuid().equals(data.uuid)) {
                    bodiesToRemove.add(body);
                    break;
                }
            }
        }
        bodiesToRemove.forEach(Entity::discard);
        player.getInventory().clearContent();

        if (hijack) {
            data.isDead = true;
            reviveCharaHijack(serverLevel, player, oldRoleId, roomPosition);
            return;
        }
        if (!data.pityExempt) CharaArchiveSavedData.get(serverLevel).finishHijackRoll(player, false);
        SRERole selectedRole = nextLooseEndVariant(player);

        // Change role to selected loose end variant and remove REFUGEE modifier
        StupidRoleUtils.changeRole(player, selectedRole, false, false);
        if (selectedRole == TMMRoles.LOOSE_END) {
            org.agmas.noellesroles.game.modifier.refugee.RefugeeDesperadoFx.replaceStarterWeapons(player);
        }
        SREArmorPlayerComponent.KEY.get(player).setArmor(Math.clamp(survivors / 6, 1, 3), true);
        SRE.REPLAY_MANAGER.recordPlayerRevival(player.getUUID(), selectedRole);

        // 回溯快照必须在释放胃袋之后采集，确保未消化者按活人保存。
        PelicanManager.onLastStand(serverLevel);
        org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent.onLastStand(serverLevel);

        TrainVoicePlugin.resetPlayer(player.getUUID());
        SREGameTimeComponent gameTimeComponent = SREGameTimeComponent.KEY.get(serverLevel);
        // 只有「本次亡命时刻的第一名亡命徒」才记录回溯时间点并采集整局快照。
        // 同一时刻后续复活的亡命徒如果覆盖 lastTime/SavePlayersStats，回溯目标会和快照对不上：
        // 玩家会被送回更晚的时间线，而物品/金币仍来自更早的快照。
        boolean momentStart = !isAnyRevivals;
        if (momentStart) {
            lastTime = gameTimeComponent.getTime();
        }
        gameTimeComponent.setTime(gameTimeComponent.getTime() + 120 * 20);
        WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(serverLevel);
        worldModifierComponent.removeModifier(player.getUUID(), SEModifiers.REFUGEE);
        if (momentStart) {
            SavePlayersStats();
        }

        // Effects and notifications
        // 变更：亡命徒发光时间由 30s 调整为 5 分钟（300s）
        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 5 * 60 * 20, 0, false, false));
        var awaken = new LooseEndAwakenPayload(player.getUUID(), oldRoleId, selectedRole.identifier(),
                roomPosition.x, roomPosition.y, roomPosition.z, false, false);
        serverLevel.players().forEach(p -> {
            ServerPlayNetworking.send(p, new TriggerStatusBarPayload("loose_end"));
            ServerPlayNetworking.send(p, awaken);
            p.addEffect(new MobEffectInstance(MobEffects.WEAVING, 150 * 20, 0, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));

            p.displayClientMessage(Component.translatable("hud.stupid_express.refugee.revived", player.getName()),
                    true);
        });
        isAnyRevivals = true;
        for (ServerPlayer participant : serverLevel.players()) {
            RouletteDevilRole.suspendForRefugee(participant);
        }
        MomentManager.yieldToDesperado(serverLevel);
        var gameWorldComponent = SREGameWorldComponent.KEY.get(this.level);
        for (var p : serverLevel.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p) && PelicanManager.isBellyRole(p)) {
                p.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, 3000, 0, false, false, true));
            }
        }
        gameWorldComponent.disableSkillsAndSync();
        CharaMeta.onNativeCharaRevivedAsLooseEnd(player);
        this.sync();
    }

    public boolean beginNativeCharaGenocideRewind(ServerLevel world, ServerPlayer owner) {
        if (rewindActive() || isPendingRestore || owner == null) return false;
        isNativeCharaRewindActive = true;
        charaRewindUuid = owner.getUUID();
        lastTime = SREGameTimeComponent.KEY.get(world).getTime();
        SavePlayersStats();
        MomentManager.yieldToCharaHijack(world);
        sync();
        return true;
    }

    private void reviveCharaHijack(ServerLevel world, ServerPlayer player, ResourceLocation oldRole, Vec3 pos) {
        isCharaHijackActive = true;
        charaRewindUuid = player.getUUID();
        lastTime = SREGameTimeComponent.KEY.get(world).getTime();
        PelicanManager.onLastStand(world);
        org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent.onLastStand(world);
        TrainVoicePlugin.resetPlayer(charaRewindUuid);
        SavePlayersStats();
        MomentManager.yieldToCharaHijack(world);
        StupidRoleUtils.changeRole(player, ModRoles.CHARA, false, false);
        player.displayClientMessage(Component.empty(), true);
        SREArmorPlayerComponent.KEY.get(player).setArmor(0, false);
        var shop = SREPlayerShopComponent.KEY.get(player);
        shop.setBalance(100);
        shop.sync();
        CharaArchiveSavedData.get(world).finishHijackRoll(player, true);
        CharaArchiveSavedData.get(world).recordHijackStart(player);
        SRE.REPLAY_MANAGER.recordPlayerRevival(charaRewindUuid, ModRoles.CHARA);
        var awaken = new LooseEndAwakenPayload(charaRewindUuid, oldRole, ModRoles.CHARA.identifier(),
                pos.x, pos.y, pos.z, false, true);
        for (var viewer : world.players()) {
            try {
                ServerPlayNetworking.send(viewer, awaken);
            } catch (RuntimeException | LinkageError error) {
                StupidExpress.LOGGER.warn("Hijack opening failed for {}", viewer.getUUID(), error);
            }
        }
        CharaMeta.beginRefugeeHijackGenocide(player, RoleData.getNullable(CharaRoleData.class, player));
        sync();
    }

    public void onCharaRewindEraseWin() {
        discardCharaRewind("win");
    }

    public void abortNativeCharaRewind() {
        if (!isNativeCharaRewindActive) return;
        discardCharaRewind("cancel");
    }

    private void discardCharaRewind(String action) {
        clearSnapshots();
        suspendedAmons.clear();
        lastTime = -1;
        isPendingRestore = false;
        clearCharaRewind(action);
        sync();
    }

    public void onCharaRewindFailed(ServerPlayer player, @org.jetbrains.annotations.Nullable ResourceLocation reason) {
        if (!isCharaRewindOwner(player.getUUID())) return;
        boolean disconnect = GameConstants.DeathReasons.DISCONNECT.equals(reason);
        if (isCharaHijackActive) pendingCharaRewindKind = "hijack";
        else if (reason != null && "chara_genocide_timeout".equals(reason.getPath())) pendingCharaRewindKind = "timeout";
        else pendingCharaRewindKind = disconnect || reason == null ? "abort" : "repel";
        MCItemsUtils.clearItem(player);
        player.setGameMode(GameType.SPECTATOR);
        if (disconnect) restoreCharaRewind(player.serverLevel());
        else isPendingRestore = true;
    }

    private void restoreCharaRewind(ServerLevel world) {
        var clock = SREGameTimeComponent.KEY.get(world);
        int fromSec = Math.max(0, clock.getTime() / 20);
        int toSec = lastTime >= 0 ? Math.max(0, lastTime / 20) : fromSec;
        if (lastTime >= 0) clock.setTime(lastTime);
        lastTime = -1;
        String kind = pendingCharaRewindKind != null ? pendingCharaRewindKind : (isCharaHijackActive ? "hijack" : "abort");
        LoadPlayersStats();
        clearCharaRewind("rewind");
        var packet = CharaPackets.rewind(kind, fromSec, toSec);
        for (var p : world.players()) {
            try {
                p.addEffect(new MobEffectInstance(ModEffects.BLACK_MONITOR, 40, 0, false, false));
                ServerPlayNetworking.send(p, packet);
            } catch (RuntimeException | LinkageError error) {
                StupidExpress.LOGGER.warn("Chara rewind failed for {}", p.getUUID(), error);
            }
        }
        ModEventsRegister.reJudgeSpectatorsPenalty(level);
        sync();
    }

    public void SavePlayersStats() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        RouletteDevilSessions.cancelAllForRefugee(serverLevel.getServer());
        List<ServerPlayer> players = serverLevel.players();
        clearSnapshots();
        var area = AreasWorldComponent.KEY.get(serverLevel).getPlayArea();
        var puppetPositions = new HashMap<UUID, Vec3>();
        if (area != null) {
            for (var body : serverLevel.getEntitiesOfClass(PuppeteerBodyEntity.class, area)) {
                try {
                    if (body.getOwner() instanceof ServerPlayer owner)
                        puppetPositions.putIfAbsent(owner.getUUID(), body.position());
                } catch (RuntimeException | LinkageError error) {
                    StupidExpress.LOGGER.warn("Failed to resolve puppet owner for {}", body.getUUID(), error);
                }
            }
        }
        for (var player : players) {
            try {
                var ppc = SREPlayerPsychoComponent.KEY.get(player);
                if (ppc.psychoTicks > 0) {
                    ppc.stopPsychoAndRefreshPsychoCount(true);
                    ppc.sync();
                    SREPlayerShopComponent srePlayerShopComponent = SREPlayerShopComponent.KEY.get(player);
                    srePlayerShopComponent.addToBalance((int) (SREConfig.instance().psychoModePrice * 0.75));
                    srePlayerShopComponent.sync();
                }
                boolean isAlive = GameUtils.isPlayerAliveAndSurvival(player);
                if (isAlive && !isCharaRewindOwner(player.getUUID())) {
                    PlayerStatsBeforeRefugee stats = PlayerStatsBeforeRefugee.SaveFromPlayer(player,
                            puppetPositions.getOrDefault(player.getUUID(), player.position()));
                    players_stats.put(player.getUUID(), stats);
                    RoleData.ifPresent(CharaRoleData.class, player, CharaRoleData::saveDesperadoHealth);
                    player.stopRiding();
                    player.stopSleeping();
                    try {
                        playerSnapshots.put(player.getUUID(), TimeRewind.capture(player));
                    } catch (RuntimeException | LinkageError exception) {
                        StupidExpress.LOGGER.error("Failed to capture loose-end rewind for {}",
                                player.getScoreboardName(), exception);
                    }
                    // 只有亡命时刻挂起阿蒙，审判中切旁观会让存活者被误判为已清场。
                    if (isCharaRewindActive()) continue;
                    AmonRoleData amon = RoleData.getNullable(AmonRoleData.class, player);
                    if (amon != null) {
                        CompoundTag amonState = new CompoundTag();
                        amon.writeToRewindNbt(amonState, player.registryAccess());
                        suspendedAmons.put(player.getUUID(), amonState);
                        amon.suspendForRefugee();
                    }
                }
            } catch (RuntimeException | LinkageError error) {
                StupidExpress.LOGGER.error("Failed to save refugee state for {}", player.getUUID(), error);
            }
        }
        if (area != null) {
            try {
                areaSnapshot = TimeRewind.captureArea(serverLevel, area);
            } catch (RuntimeException | LinkageError exception) {
                StupidExpress.LOGGER.error("Failed to capture loose-end area rewind", exception);
            }
        }
        SREGameWorldComponent.KEY.get(level).sync();
    }

    public void LoadPlayersStats() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        // 计划中换维度的幸存者也要送回锚点，传送时不能迭代正在变化的世界玩家列表。
        List<ServerPlayer> players = isCharaRewindActive()
                ? serverLevel.getServer().getPlayerList().getPlayers().stream()
                        .filter(player -> players_stats.containsKey(player.getUUID())).toList()
                : serverLevel.players();
        var gameWorldComponent = SREGameWorldComponent.KEY.get(level);
        var entities = serverLevel.getAllEntities();
        var bodies = new HashMap<UUID, PlayerBodyEntity>();
        for (var entity : entities) {
            if (entity instanceof PlayerBodyEntity body) {
                bodies.put(body.getPlayerUuid(), body);
            }
        }
        WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(this.level);
        for (var player : players) {
            try {
                restorePlayerAfterLooseEnd(player, gameWorldComponent, worldModifierComponent, bodies);
            } catch (RuntimeException | LinkageError exception) {
                // 回溯要遍历全服玩家：单个玩家的组件/数据出错时只跳过该玩家，
                // 不能让整局回溯中断，更不能把 server tick 带崩
                // （否则亡命徒一死就崩服，其他人永远回不来）。
                StupidExpress.LOGGER.error("Failed to restore loose-end state for {}",
                        player.getScoreboardName(), exception);
                var body = bodies.remove(player.getUUID());
                if (body != null) {
                    body.discard();
                }
            }
        }
        resumeAmons(serverLevel);
        TimeRewindAreaSnapshot capturedArea = areaSnapshot;
        clearSnapshots();
        if (capturedArea != null) {
            try {
                var result = TimeRewind.restoreArea(serverLevel, capturedArea);
                if (!result.isSuccess()) {
                    StupidExpress.LOGGER.warn("Loose-end area rewind reported {}", result.failures());
                }
            } catch (RuntimeException | LinkageError exception) {
                StupidExpress.LOGGER.error("Failed to restore loose-end area rewind", exception);
            }
        }
        SREGameWorldComponent.KEY.get(level).sync();
    }

    private void resumeAmons(ServerLevel world) {
        for (var entry : suspendedAmons.entrySet()) {
            try {
                var sp = world.getServer().getPlayerList().getPlayer(entry.getKey());
                if (sp == null || !gameWorldComponent(world).isRole(sp, ModRoles.AMON)) continue;
                var amon = RoleData.getNullable(AmonRoleData.class, sp);
                if (amon == null) continue;
                amon.resumeAfterRefugee(entry.getValue());
            } catch (RuntimeException | LinkageError error) {
                StupidExpress.LOGGER.error("Failed to restore Amon {}", entry.getKey(), error);
            }
        }
        suspendedAmons.clear();
    }

    /**
     * 回溯单个玩家在亡命时刻开始时的状态：物品栏 / 金币 / 理智 / 位置 / 组件快照。
     *
     * <p>
     * 由 {@link #LoadPlayersStats()} 逐个玩家调用，调用方负责隔离单个玩家的异常。
     * </p>
     *
     * @param bodies 场上残留的傀儡尸体；回溯成功后丢弃该玩家对应的那一具
     */
    private void restorePlayerAfterLooseEnd(ServerPlayer player, SREGameWorldComponent gameWorldComponent,
            WorldModifierComponent worldModifierComponent, HashMap<UUID, PlayerBodyEntity> bodies) {
        if (isCharaRewindOwner(player.getUUID())) return;
        if (SackGhostItems.isFinalDeath(player) || org.agmas.noellesroles.game.apocalypse.SeventhSealManager.ashen(player.level(), player.getUUID())) return;
        var ppc = SREPlayerPsychoComponent.KEY.get(player);
        if (ppc.psychoTicks > 0) {
            ppc.stopPsychoAndRefreshPsychoCount(false);
        }
        var r = gameWorldComponent.getRole(player);
        if (!isCharaRewindActive() && r != null) {
            if (ModRoles.isLooseEndVariantPath(r)
                    || r.identifier().getPath().equals(ModRoles.MONOKUMA.identifier().getPath())) {
                return;
            }
        }
        var data = players_stats.get(player.getUUID());
        if (data == null || player.hasDisconnected()) {
            return;
        }

        var snapshot = playerSnapshots.get(player.getUUID());
        boolean restored = false;
        if (snapshot != null) {
            boolean wasAlive = GameUtils.isPlayerAliveAndSurvival(player);
            if (PlayerStatsBeforeRefugee.beforeLoadFunc != null) {
                PlayerStatsBeforeRefugee.beforeLoadFunc.accept(player);
            }
            var result = TimeRewind.restore(player, snapshot);
            if (!result.isSuccess()) {
                StupidExpress.LOGGER.warn("Loose-end rewind for {} reported {}",
                        player.getScoreboardName(), result.failures());
            }
            restored = result.failures().stream().noneMatch(failure ->
                    failure.scope().equals("player") || failure.scope().equals("vanilla"));
            if (restored) {
                if (!data.pos().equals(snapshot.position())) {
                    // 旧快照优先使用傀儡的位置，避免把玩家送回旁观操控时的位置。
                    player.teleportTo(data.pos().x, data.pos().y, data.pos().z);
                }
                player.setCamera(player);
                if (!wasAlive && SRE.REPLAY_MANAGER != null) {
                    SRE.REPLAY_MANAGER.recordPlayerRevival(player.getUUID(), r);
                }
            }
        }
        if (!restored) {
            if (player.level() != level && level instanceof ServerLevel target) {
                player.teleportTo(target, data.pos().x, data.pos().y, data.pos().z, data.rotation().y, data.rotation().x);
            }
            PlayerStatsBeforeRefugee.LoadToPlayer(player, data, r, this, worldModifierComponent, snapshot == null);
        }
        RoleData.ifPresent(CharaRoleData.class, player, CharaRoleData::restoreDesperadoHealth);
        var body = bodies.remove(player.getUUID());
        if (body != null) {
            body.discard();
        }
    }

    /**
     * 亡命徒（含屠夫/清算者等变体）死亡时的统一入口。
     *
     * <p>
     * 只有「难民触发的亡命时刻」才存在回溯：普通对局里直接拿到亡命徒职业时，
     * 这里没有时间点也没有快照，必须按普通死亡处理，绝不能改写游戏时钟。
     * </p>
     *
     * <p>
     * 回溯/恢复只在「最后一名亡命徒死亡」时触发；还有其它变体存活时时刻继续，
     * 此时改写游戏时间会破坏整局计时（旧实现在判断存活变体之前就回拨时间，
     * 多名亡命徒时时钟会来回跳，胜负与剩余时间都会算错）。
     * </p>
     */
    public void onLooseEndDeath(Player who, ResourceLocation deathReason) {
        if (!(who instanceof ServerPlayer sp)) {
            return;
        }
        if (org.agmas.noellesroles.game.apocalypse.SeventhSealManager.isAshDeath(deathReason)) {
            pendingRevivals.removeIf(r -> r.uuid.equals(who.getUUID()));
            removePlayerSnapshot(who.getUUID());
            if (isAnyRevivals && !hasOtherLooseEndAlive(who)) {
                reset();
                gameWorldComponent(sp.serverLevel()).enableSkillsAndSync();
                for (var viewer : sp.serverLevel().players()) {
                    ServerPlayNetworking.send(viewer, new RemoveStatusBarPayload("loose_end"));
                }
            }
            return;
        }
        // 先清空亡命徒背包：回溯以玩家快照 + 区域快照为准，死亡时掉到地上的散件
        // 若落在区域快照覆盖不到的位置（例如掉出列车），会残留到回溯后的对局里。
        // 屠夫/清算者的专属武器同样适用。
        MCItemsUtils.clearItem(who);

        if (!isAnyRevivals) {
            return;
        }
        if (hasOtherLooseEndAlive(who)) {
            return;
        }

        // 最后一名亡命徒死亡：游戏时间回到本次亡命时刻开始的时刻（与 SavePlayersStats 对齐）。
        if (lastTime >= 0) {
            SREGameTimeComponent.KEY.get(sp.level()).setTime(lastTime);
        }

        if (GameConstants.DeathReasons.DISCONNECT.equals(deathReason)) {
            afterLooseEndTryRestore(who);
            return;
        }
        isPendingRestore = true;
        pendingWho = who;
        sp.setGameMode(GameType.SPECTATOR);
    }

    /**
     * 亡命时刻失败 → 整局回溯到时刻开始时的状态。
     *
     * @param who 最后一名死亡的亡命徒；允许为 {@code null}（例如掉线/异常收尾时只关心回溯本身）
     */
    public void afterLooseEndTryRestore(Player who) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ServerPlayer sp = who instanceof ServerPlayer s ? s : firstPlayer(serverLevel);
        if (sp == null) {
            return;
        }
        if (hasOtherLooseEndAlive(who)) {
            return;
        }
        // 只有真正死在亡命徒席位上的玩家才需要保持旁观；兜底玩家不能被动。
        if (who instanceof ServerPlayer deadLooseEnd) {
            deadLooseEnd.setGameMode(GameType.SPECTATOR);
        }
        isAnyRevivals = false;
        StupidExpress.LOGGER.info("Try to restore player's stat");
        if (who != null) {
            for (var rev : this.pendingRevivals) {
                if (rev.uuid.equals(who.getUUID())) {
                    rev.isDead = true;
                }
            }
        }
        gameWorldComponent(serverLevel).enableSkillsAndSync();
        for (final ServerPlayer p : serverLevel.getServer().getPlayerList().getPlayers()) {
            SRENetworkMessageUtils.sendTitle(p,
                    Component.translatable("title.stupid_express.refugee.died").withStyle(ChatFormatting.GOLD));
            SRENetworkMessageUtils.sendSubtitle(p,
                    Component.translatable("title.stupid_express.refugee.died.subtitle")
                            .withStyle(ChatFormatting.AQUA));
        }

        serverLevel.getServer().getPlayerList().getPlayers().forEach((p) -> {
            ServerPlayNetworking.send(p, new RemoveStatusBarPayload("loose_end"));
            p.playNotifySound(SoundEvents.ENDER_DRAGON_DEATH, SoundSource.PLAYERS, 1.0f, 1.0f);
            if (p.hasEffect(MobEffects.WEAVING)) {
                p.removeEffect(MobEffects.WEAVING);
            }
            p.displayClientMessage(Component.translatable("gui.stupid_express.refugee.all_death"), true);
        });

        LoadPlayersStats();
        CharaMeta.onNativeCharaLooseEndRewind(serverLevel);
        MomentManager.resumeFromDesperado(serverLevel);
        serverLevel.players().forEach(p ->
                p.addEffect(new MobEffectInstance(ModEffects.BLACK_MONITOR, 40, 0, false, false)));
        ModEventsRegister.reJudgeSpectatorsPenalty(level); // 重新送上1新鲜的penalty
        this.sync();
    }

    /** 取本关卡的第一个在线玩家，作为回溯流程的兜底上下文。 */
    private static ServerPlayer firstPlayer(ServerLevel serverLevel) {
        List<ServerPlayer> players = serverLevel.players();
        return players.isEmpty() ? null : players.get(0);
    }

    private static SREGameWorldComponent gameWorldComponent(ServerLevel serverLevel) {
        return SREGameWorldComponent.KEY.get(serverLevel);
    }

    public void addPendingRevival(UUID uuid, double x, double y, double z) {
        addPendingRevival(uuid, x, y, z, DEFAULT_REVIVAL_TICKS);
    }

    public void addPendingRevival(UUID uuid, double x, double y, double z, int durationTicks) {
        int totalTicks = Math.max(0, durationTicks);
        pendingRevivals.removeIf(data -> uuid.equals(data.uuid) && !data.isRevive);
        pendingRevivals.add(new RefugeeData(uuid, level.getGameTime() + totalTicks, false, totalTicks,
                new Vec3(x, y, z)));
        this.sync();
    }

    private static List<SRERole> looseEndVariants() {
        return List.of(TMMRoles.LOOSE_END, ModRoles.BUTCHER_LOOSE_END, ModRoles.LIQUIDATOR_LOOSE_END);
    }

    /** 演出预览独立抽取，不消耗实际复活的轮次。 */
    public static SRERole pickLooseEndVariant(Player player) {
        var variants = looseEndVariants();
        return variants.get(player.getRandom().nextInt(variants.size()));
    }

    private SRERole nextLooseEndVariant(Player player) {
        if (remainingVariants.isEmpty()) {
            remainingVariants.addAll(looseEndVariants());
            java.util.Collections.shuffle(remainingVariants);
            if (remainingVariants.getLast() == lastVariant) {
                java.util.Collections.swap(remainingVariants, remainingVariants.size() - 1,
                        player.getRandom().nextInt(remainingVariants.size() - 1));
            }
        }
        lastVariant = remainingVariants.removeLast();
        return lastVariant;
    }

    private static final int DEFAULT_REVIVAL_TICKS = 2400;

    public long getRevivalTime(UUID uuid) {
        for (int i = 0; i < pendingRevivals.size(); i++) {
            var data = pendingRevivals.get(i);
            if (data.uuid.equals(uuid) && !data.isRevive && !data.isDead) {
                return data.revivalTime;
            }
        }
        return -1;
    }

    public int getTotalTicks(UUID uuid) {
        for (int i = 0; i < pendingRevivals.size(); i++) {
            var data = pendingRevivals.get(i);
            if (data.uuid.equals(uuid) && !data.isRevive && !data.isDead) {
                return data.totalTicks;
            }
        }
        return DEFAULT_REVIVAL_TICKS;
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void writeSyncPacket(RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        CompoundTag tag = new CompoundTag();
        this.writeToSyncNbt(tag, buf.registryAccess());
        buf.writeNbt(tag);
    }

    @CheckEnvironment(EnvType.CLIENT)
    public void applySyncPacket(RegistryFriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        if (tag != null) {
            this.readFromSyncNbt(tag, buf.registryAccess());
        }
    }

    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        pendingRevivals.clear();
        if (tag.contains("pending_revivals")) {
            ListTag list = tag.getList("pending_revivals", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag item = list.getCompound(i);
                pendingRevivals.add(new RefugeeData(
                        item.getUUID("uuid"),
                        item.getLong("revival_time"),
                        item.getBoolean("is_revive"),
                        item.contains("total_ticks") ? item.getInt("total_ticks") : DEFAULT_REVIVAL_TICKS,
                        null));
            }
        }
        isAnyRevivals = tag.getBoolean("isAnyRevivals");
        isCharaHijackActive = tag.getBoolean("isCharaHijackActive");
        isNativeCharaRewindActive = tag.getBoolean("isNativeCharaRewindActive");
    }

    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        ListTag list = new ListTag();
        for (RefugeeData data : pendingRevivals) {
            CompoundTag item = new CompoundTag();
            item.putUUID("uuid", data.uuid);
            item.putLong("revival_time", data.revivalTime);
            item.putBoolean("is_revive", data.isRevive);
            item.putInt("total_ticks", data.totalTicks);

            list.add(item);
        }
        tag.put("pending_revivals", list);
        tag.putBoolean("isAnyRevivals", isAnyRevivals);
        tag.putBoolean("isCharaHijackActive", isCharaHijackActive);
        tag.putBoolean("isNativeCharaRewindActive", isNativeCharaRewindActive);
    }

    public static class RefugeeData {
        final UUID uuid;
        final int totalTicks;
        final Vec3 revivalFallback;
        boolean omenSent;
        int hijackState; // 0 未判定，1 劫持，2 普通
        boolean pityExempt, early, late;
        /** 计划复活/强制结算的世界时间；时停期间会同步顺延。 */
        long revivalTime;

        public boolean isRevive() {
            return isRevive;
        }

        public RefugeeData setRevive(boolean revive) {
            isRevive = revive;
            return this;
        }

        public long getRevivalTime() {
            return revivalTime;
        }

        public UUID getUuid() {
            return uuid;
        }

        boolean isRevive, isDead = false;

        RefugeeData(UUID uuid, long revivalTime, boolean isRevive, int totalTicks, Vec3 revivalFallback) {
            this.uuid = uuid;
            this.revivalTime = revivalTime;
            this.isRevive = isRevive;
            this.totalTicks = totalTicks;
            this.revivalFallback = revivalFallback;

        }
    }

    public void reset() {
        clearCharaRewind("stop");
        suspendedAmons.clear();
        if (isAnyRevivals && level instanceof ServerLevel serverLevel) {
            MomentManager.resumeFromDesperado(serverLevel);
        }
        clearSnapshots();
        this.isAnyRevivals = false;
        this.pendingRevivals.clear();
        this.isPendingRestore = false;
        this.pendingWho = null;
        this.wasTimeFrozen = false;
        // 回溯时间点必须随对局一起清空，否则会以「-1 / 上一局的时间」参与下一局判定。
        this.lastTime = -1;
        this.sync();
    }

    public static void register() {
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register(RoleChatPhases.CHAT_BAN_PHASE, (message, sender, bound) -> {
            if (CharaSpectators.restricted(sender.getUUID())) return false;
            var gameWorld = SREGameWorldComponent.KEY.get(sender.level());
            var role = gameWorld.getRole(sender);
            if (ModRoles.isLooseEndVariant(role)
                    && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sender))
                return false;
            return true;
        });
    }
}
