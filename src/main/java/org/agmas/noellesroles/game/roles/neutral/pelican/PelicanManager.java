package org.agmas.noellesroles.game.roles.neutral.pelican;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaCrossRole;

import org.agmas.noellesroles.commands.BroadcastCommand;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.ChatFormatting;
import org.agmas.noellesroles.game.chat.RoleChatPhases;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameConstants;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.infected.InfectedWinChecker;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.content.item.BombItem;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.agmas.noellesroles.voice.NoellesrolesVoiceChatPlugin;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class PelicanManager {
    private static final Map<UUID, UUID> pelicanByStashed = new ConcurrentHashMap<>();
    private static final Map<UUID, Deque<UUID>> stashedByPelican = new ConcurrentHashMap<>();
    private static final Map<UUID, GameType> stashedPreviousGameMode = new ConcurrentHashMap<>();
    // 标记在鹈鹕肚内死亡的玩家，防止后续释放逻辑把他们复活
    private static final Set<UUID> stashedDead = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> digestedPlayers = ConcurrentHashMap.newKeySet();
    private static int stashedStateSyncTicker = 0;
    private static final int STASHED_STATE_SYNC_INTERVAL_TICKS = 10;

    private PelicanManager() {
    }

    private static boolean registered;

    private static void registerChatEvents() {
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register(RoleChatPhases.PRIVATE_CHANNEL_PHASE, (message, sender, bound) -> {
            if (!isStashed(sender)) return true;
            // 即使吞噬关系异常或吞噬者离线，也不能回落到公屏。
            if (!isBellyRole(sender)) {
                sendBellyChat(sender, message.signedContent(), true);
            }
            return false;
        });
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register(RoleChatPhases.CHANNEL_BRIDGE_PHASE, (message, sender, bound) -> {
            if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sender) && isBellyRole(sender)) {
                sendBellyChat(sender, message.signedContent(), false);
            }
            return true;
        });
    }

    private static void sendBellyChat(ServerPlayer sender, String text, boolean inside) {
        Set<UUID> receivers = getBellyReceivers(sender.getUUID());
        if (!inside && receivers.isEmpty()) return;
        Component broadcast = Component.translatable(
                inside ? "message.pelican.recieve_broadcast_prefix" : "message.pelican.broadcast_prefix",
                Component.empty().append(sender.getDisplayName()).withStyle(ChatFormatting.GREEN),
                Component.literal(text).withStyle(ChatFormatting.WHITE))
                .withStyle(inside ? ChatFormatting.DARK_PURPLE : ChatFormatting.YELLOW);
        BroadcastCommand.BroadcastMessage(sender, broadcast);
        if (inside) sender.displayClientMessage(broadcast, false);
        for (UUID id : receivers) {
            ServerPlayer receiver = sender.server.getPlayerList().getPlayer(id);
            if (receiver == null) continue;
            BroadcastCommand.BroadcastMessage(receiver, broadcast);
            receiver.displayClientMessage(broadcast, false);
        }
    }

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        registerChatEvents();
        ServerTickEvents.END_WORLD_TICK.register(PelicanManager::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> clearAll());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer player = handler.player;
            if (isStashed(player)) {
                releasePlayer(player);
            }
            if (stashedByPelican.containsKey(player.getUUID()) && isBlackKnight(player)) {
                releaseAllForPelican(player.getUUID(), server);
            }
        });
    }

    private static void tick(ServerLevel world) {
        if (world.dimension() != Level.OVERWORLD)
            return;
        if (pelicanByStashed.isEmpty())
            return;

        boolean syncCamera = false;
        if (stashedStateSyncTicker-- <= 0) {
            stashedStateSyncTicker = STASHED_STATE_SYNC_INTERVAL_TICKS;
            syncCamera = true;
        }

        MinecraftServer server = world.getServer();
        for (Map.Entry<UUID, UUID> entry : List.copyOf(pelicanByStashed.entrySet())) {
            UUID targetId = entry.getKey();
            UUID pelicanId = entry.getValue();
            ServerPlayer target = server.getPlayerList().getPlayer(targetId);
            ServerPlayer pelican = server.getPlayerList().getPlayer(pelicanId);
            if (target == null)
                continue;
            if (pelican == null || !isBellyRole(pelican) || !GameUtils.isPlayerAliveAndSurvival(pelican)) {
                releasePlayer(target);
                continue;
            }
            if (target.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
                target.setGameMode(GameType.SPECTATOR);
            }
            target.setInvisible(true);
            if (target.level() != pelican.level() || target.distanceToSqr(pelican) > 4.0D) {
                target.teleportTo(pelican.serverLevel(), pelican.getX(), pelican.getY(), pelican.getZ(),
                        pelican.getYRot(), pelican.getXRot());
                syncCamera = true;
            }
            if (syncCamera) {
                target.connection.send(new ClientboundSetCameraPacket(pelican));
            }
        }
    }

    public static void stashPlayer(ServerPlayer pelican, ServerPlayer target) {
        UUID pelicanId = pelican.getUUID();
        UUID targetId = target.getUUID();

        stashedDead.remove(targetId);
        stashedPreviousGameMode.put(targetId, target.gameMode.getGameModeForPlayer());
        pelicanByStashed.put(targetId, pelicanId);
        stashedByPelican.computeIfAbsent(pelicanId, id -> new ArrayDeque<>()).addLast(targetId);
        redirectExecutionerTargetsToPelican(targetId, pelican);

        target.stopRiding();
        target.setShiftKeyDown(false);
        target.setInvisible(true);
        target.setGameMode(GameType.SPECTATOR);
        target.teleportTo(pelican.serverLevel(), pelican.getX(), pelican.getY(), pelican.getZ(),
                pelican.getYRot(), pelican.getXRot());
        target.connection.send(new ClientboundSetCameraPacket(pelican));

        // 被吞噬玩家进入 DeathPenalty，视角锁定在鹈鹕身上；清除可能存在的起搏器保护
        DeathPenaltyComponent.KEY.get(target).setPenaltyWithCameraLimit(-1, pelican, true);
        DefibrillatorComponent.KEY.get(target).init();

        // 添加很长时间的禁用技能、禁用聊天栏和禁用使用物品药水效果
        target.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, Integer.MAX_VALUE, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.CHAT_BAN, Integer.MAX_VALUE, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, Integer.MAX_VALUE, 0, false, false, false));

        // 如果目标处于疯狂模式（psycho），立刻结束
        SREPlayerPsychoComponent psychoComp = SREPlayerPsychoComponent.KEY.get(target);
        if (psychoComp.getPsychoTicks() > 0) {
            psychoComp.stopPsychoAndSync();
        }

        // 如果目标中毒，立刻治愈
        SREPlayerPoisonComponent poisonComp = SREPlayerPoisonComponent.KEY.get(target);
        if (poisonComp.poisonTicks > 0) {
            poisonComp.init();
        }

        // 如果目标被感染，立刻治愈
        InfectedPlayerComponent infectedComp = ModComponents.INFECTED.get(target);
        if (infectedComp.infectedTicks > 0) {
            infectedComp.cure();
        }

        // 如果疫使被鹈鹕吃了，治愈场上所有玩家的感染状态
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(target.level());
        if (gameWorld != null && gameWorld.isRole(target, ModRoles.INFECTED)) {
            for (ServerPlayer p : target.serverLevel().players()) {
                InfectedPlayerComponent otherInfected = ModComponents.INFECTED.get(p);
                if (otherInfected.infectedTicks > 0) {
                    otherInfected.cure();
                }
            }
        }

        NoellesrolesVoiceChatPlugin.onPelicanStash(targetId, pelicanId);
        ApocalypseManager.swallowed(pelican, target);
        CharaCrossRole.onSwallowed(target);

        // 记录回放：鹈鹕吞噬玩家
        SRE.REPLAY_MANAGER.recordCustomEvent(Component.translatable("replay.pelican.eat",
                GameReplayUtils.getReplayPlayerDisplayText(pelican, true),
                GameReplayUtils.getReplayPlayerDisplayText(target, true)));
    }

    private static void redirectExecutionerTargetsToPelican(UUID stashedTargetId, ServerPlayer pelican) {
        SREGameWorldComponent pelicanWorld = SREGameWorldComponent.KEY.get(pelican.level());
        if (pelicanWorld == null
                || !isBellyRole(pelican)
                || !GameUtils.isPlayerAliveAndSurvival(pelican)
                || PelicanManager.isStashed(pelican)) {
            return;
        }
        for (ServerPlayer candidate : pelican.getServer().getPlayerList().getPlayers()) {
            SREGameWorldComponent candidateWorld = SREGameWorldComponent.KEY.get(candidate.level());
            if (candidateWorld == null || !candidateWorld.isRole(candidate, ModRoles.EXECUTIONER)) {
                continue;
            }
            ExecutionerPlayerComponent executioner = ExecutionerPlayerComponent.KEY.get(candidate);
            if (stashedTargetId.equals(executioner.target)) {
                executioner.target = pelican.getUUID();
                executioner.targetSelected = true;
                executioner.sync();
            }
        }
    }

    public static void releasePlayer(ServerPlayer target) {
        UUID targetId = target.getUUID();
        UUID pelicanId = pelicanByStashed.remove(targetId);
        if (pelicanId == null) {
            return;
        }
        Deque<UUID> belly = stashedByPelican.get(pelicanId);
        if (belly != null) {
            belly.remove(targetId);
            if (belly.isEmpty()) {
                stashedByPelican.remove(pelicanId);
            }
        }
        GameType restoreMode = stashedPreviousGameMode.getOrDefault(targetId, GameType.ADVENTURE);
        stashedPreviousGameMode.remove(targetId);

        // 恢复聊天并清除 DeathPenalty/起搏器
        DeathPenaltyComponent.KEY.get(target).init();
        DefibrillatorComponent.KEY.get(target).init();

        // 清除被吞噬时添加的禁用技能、禁用聊天栏和禁用使用物品效果
        target.removeEffect(ModEffects.SKILL_BANED);
        target.removeEffect(ModEffects.CHAT_BAN);
        target.removeEffect(ModEffects.USED_BANED);

        // 如果该玩家在被释放前已经在肚内死亡，则不尝试复活/改变其游戏模式或传送，
        // 以免后续释放（例如鹈鹕死亡）将其复活。仅清理跟踪状态并触发语音释放。
        if (stashedDead.contains(targetId)) {
            stashedDead.remove(targetId);
            target.setInvisible(false);
            target.connection.send(new ClientboundSetCameraPacket(target));
            NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);

            // 被吐出的玩家若带着炸弹，肚内倒计时展示到此失效：全场清除显示
            // （炸弹本身继续倒计时，之后按普通炸弹流程炸他本人）
            if (MCItemsUtils.getFirstMatchedItem(target, s -> s.is(ModItems.BOMB)) != null) {
                BombItem.broadcastPelicanBombCountdown(target.serverLevel(), -1);
            }
            return;
        }

        target.setGameMode(restoreMode == GameType.SPECTATOR ? GameType.ADVENTURE : restoreMode);
        target.setInvisible(false);
        target.teleportTo(target.serverLevel(), target.getX(), target.getY(), target.getZ(),
                target.getYRot(), target.getXRot());
        target.connection.send(new ClientboundSetCameraPacket(target));

        ServerPlayer pelican = target.serverLevel().getServer().getPlayerList().getPlayer(pelicanId);
        if (pelican != null) {
            ApocalypseManager.released(pelican);
            PelicanPlayerComponent component = PelicanPlayerComponent.KEY.get(pelican);
            if (component.bellyPlayerIds.remove(targetId)) {
                component.bellyNames.remove(target.getName().getString());
                component.sync();
            }
        }

        // 如果被释放的是疫使，重新检查疫使时刻的触发条件
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(target.level());
        if (gameWorld != null && gameWorld.isRole(target, ModRoles.INFECTED)) {
            InfectedWinChecker.onInfectedReleasedFromPelican((ServerLevel) target.level());
        }

        NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);

        // 被吐出的玩家若带着炸弹，肚内倒计时展示到此失效：全场清除显示
        // （炸弹本身继续倒计时，之后按普通炸弹流程炸他本人）
        if (MCItemsUtils.getFirstMatchedItem(target, s -> s.is(ModItems.BOMB)) != null) {
            BombItem.broadcastPelicanBombCountdown(target.serverLevel(), -1);
        }
    }

    public static boolean releaseLast(ServerPlayer pelican) {
        Deque<UUID> belly = stashedByPelican.get(pelican.getUUID());
        UUID targetId = belly == null ? null : belly.peekLast();
        if (targetId == null) {
            return false;
        }
        ServerPlayer target = pelican.serverLevel().getServer().getPlayerList().getPlayer(targetId);
        if (target == null) {
            return false;
        }
        releasePlayer(target);
        SRE.REPLAY_MANAGER.recordCustomEvent(Component.translatable("replay.pelican.spit",
                GameReplayUtils.getReplayPlayerDisplayText(pelican, true),
                GameReplayUtils.getReplayPlayerDisplayText(target, true)));
        return true;
    }

    public static boolean digestOldest(ServerPlayer knight) {
        UUID ownerId = knight.getUUID();
        Deque<UUID> belly = stashedByPelican.get(ownerId);
        while (belly != null && !belly.isEmpty()) {
            UUID targetId = belly.getFirst();
            ServerPlayer target = knight.getServer().getPlayerList().getPlayer(targetId);
            if (target != null) {
                if (killStashedPlayer(target, knight, GameConstants.DeathReasons.PELICAN_EATEN, false, true)) {
                    return true;
                }
                if (isStashed(targetId) && belly.remove(targetId)) belly.addLast(targetId);
                return false;
            }
            belly.removeFirst();
            removeStashedPlayer(targetId);
        }
        if (belly != null) stashedByPelican.remove(ownerId, belly);
        return false;
    }

    public static boolean killStashedPlayer(ServerPlayer target, @Nullable ServerPlayer killer,
            ResourceLocation deathReason, boolean spawnBody, boolean markDigested) {
        if (!isStashed(target)) return false;
        UUID targetId = target.getUUID();
        if (killer != null && isBlackKnight(killer) && GameConstants.DeathReasons.PELICAN_EATEN.equals(deathReason)
                && CharaCrossRole.escapeDigestion(target, killer)) return false;
        GameType restoreMode = stashedPreviousGameMode.getOrDefault(targetId, GameType.ADVENTURE);
        if (restoreMode == GameType.SPECTATOR || restoreMode == GameType.CREATIVE) {
            restoreMode = GameType.ADVENTURE;
        }

        target.setGameMode(restoreMode);
        if (target.isSpectator() || target.isCreative()) return false;

        // Death callbacks inspect this marker to skip resurrection.
        boolean addedDigestionMark = markDigested && digestedPlayers.add(targetId);
        boolean died;
        try {
            GameUtils.forceKillPlayer(target, spawnBody, killer, deathReason);
        } finally {
            died = !target.isAlive() || target.isSpectator() || stashedDead.contains(targetId);
            try {
                if (died && isStashed(targetId)) onStashedPlayerDeath(target);
                if (!died && addedDigestionMark) digestedPlayers.remove(targetId);
            } finally {
                if ((died || isStashed(targetId)) && !target.isSpectator()) {
                    target.setGameMode(GameType.SPECTATOR);
                }
            }
        }
        return died;
    }

    public static boolean isDigested(Player player) {
        return digestedPlayers.contains(player.getUUID());
    }

    public static boolean hasBlackKnightVictory(ServerPlayer knight, int digestedCount, int requiredCount) {
        ServerLevel level = knight.serverLevel();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRunning() || !isBlackKnight(knight) || isStashed(knight)
                || !GameUtils.isPlayerAliveAndSurvival(knight)) {
            return false;
        }
        UUID knightId = knight.getUUID();
        Deque<UUID> belly = stashedByPelican.get(knightId);
        int heldCount = belly == null ? 0 : belly.size();
        return (requiredCount > 0 && digestedCount + heldCount >= requiredCount)
                || level.players().stream().noneMatch(player -> player != knight
                        && game.getRole(player) != null && GameUtils.isPlayerAliveAndSurvival(player)
                        && !knightId.equals(getPelicanForStashed(player.getUUID())));
    }

    public static int getRequiredCount(ServerLevel level) {
        int totalParticipants = SREGameWorldComponent.KEY.get(level).getPlayerCount();
        double percent = NoellesRolesConfig.HANDLER.instance().pelicanEatPercentage;
        return Math.max(1, (int) Math.ceil(totalParticipants * (percent / 100.0D)) - 1);
    }

    public static void releaseAllForPelican(UUID pelicanId, MinecraftServer server) {
        releaseAllForPelican(pelicanId, server, null);
    }

    /**
     * 强制吐出鹈鹕肚内所有玩家；replayKey 非空时，对每个被吐出者记录回放事件（用于区分亡命徒时刻 / 其它场景）。
     */
    public static void releaseAllForPelican(UUID pelicanId, MinecraftServer server, String replayKey) {
        Deque<UUID> belly = stashedByPelican.get(pelicanId);
        ServerPlayer pelican = server.getPlayerList().getPlayer(pelicanId);
        // 清理强制吐出场景遗留的冷却，即使肚内队列已经被会议流程清空。
        if (belly == null || belly.isEmpty()) {
            if (pelican != null) {
                PelicanPlayerComponent comp = PelicanPlayerComponent.KEY.get(pelican);
                comp.bellyPlayerIds.removeIf(id -> !isStashed(id));
                comp.bellyNames.clear();
                comp.eatCooldownUntil = 0;
                comp.cooldownTicks = 0;
                comp.sync();
            }
            return;
        }
        for (UUID targetId : new ArrayList<>(belly)) {
            ServerPlayer target = server.getPlayerList().getPlayer(targetId);
            if (target != null) {
                releasePlayer(target);
                if (replayKey != null) {
                    SRE.REPLAY_MANAGER.recordCustomEvent(Component.translatable(replayKey,
                            GameReplayUtils.getReplayPlayerDisplayText(pelican, true),
                            GameReplayUtils.getReplayPlayerDisplayText(target, true)));
                }
            } else {
                pelicanByStashed.remove(targetId);
                stashedPreviousGameMode.remove(targetId);
                belly.remove(targetId);
                if (pelican != null) {
                    ApocalypseManager.released(pelican);
                }
            }
        }
        if (belly.isEmpty())
            stashedByPelican.remove(pelicanId);

        // 同步清理鹈鹕组件中的肚内玩家列表，防止再次按技能键时重复显示"吐出玩家"
        if (pelican != null) {
            PelicanPlayerComponent comp = PelicanPlayerComponent.KEY.get(pelican);
            comp.bellyPlayerIds.clear();
            comp.bellyNames.clear();
            // 亡命徒时刻是一次完整的强制吐出，不能把吐出前的吞食冷却带到后续阶段。
            comp.eatCooldownUntil = 0;
            comp.cooldownTicks = 0;
            comp.sync();
        }

        // 如果被释放的玩家中有疫使，重新检查疫使时刻触发条件
        ServerLevel overworld = server.overworld();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(overworld);
        if (gameWorld != null) {
            InfectedWinChecker.onInfectedReleasedFromPelican(overworld);
        }
    }

    public static void releaseAllInWorld(ServerLevel world) {
        for (UUID pelicanId : List.copyOf(stashedByPelican.keySet())) {
            releaseAllForPelican(pelicanId, world.getServer());
        }
    }

    public static boolean isStashed(Player player) {
        return player != null && pelicanByStashed.containsKey(player.getUUID());
    }

    public static boolean isStashedAlive(ServerPlayer player) {
        UUID targetId = player.getUUID();
        UUID ownerId = pelicanByStashed.get(targetId);
        if (ownerId == null || !player.isAlive() || stashedDead.contains(targetId) || isDigested(player)) return false;
        var belly = stashedByPelican.get(ownerId);
        if (belly == null || !belly.contains(targetId)) return false;
        var owner = player.serverLevel().getPlayerByUUID(ownerId);
        return owner != null && owner.isAlive() && isBellyRole(owner) && GameUtils.isPlayerAliveAndSurvival(owner);
    }

    /** 鹈鹕本人及腹中被吞玩家不接入其他职业专属频道，避免信息串线。 */
    public static boolean isExcludedFromOtherRoleChannels(Player player, SREGameWorldComponent gameWorld) {
        if (player == null) return false;
        if (isStashed(player.getUUID())) return true;
        return gameWorld != null && isBellyRole(player);
    }

    public static boolean isStashed(UUID playerId) {
        return playerId != null && pelicanByStashed.containsKey(playerId);
    }

    public static UUID getPelicanForStashed(UUID playerId) {
        return pelicanByStashed.get(playerId);
    }

    public static boolean isBellyRole(Player player) {
        var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
        return role == ModRoles.PELICAN || role == ModRoles.BLACK_KNIGHT;
    }

    static boolean isBlackKnight(Player player) {
        return SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.BLACK_KNIGHT);
    }

    public static List<UUID> getBelly(UUID owner) {
        Deque<UUID> belly = stashedByPelican.get(owner);
        return belly == null ? List.of() : List.copyOf(belly);
    }

    /** 只读视图：每只鹈鹕 -> 肚内玩家队列（供会议联动使用）。 */
    public static Map<UUID, Deque<UUID>> getStashedByPelican() {
        return Collections.unmodifiableMap(stashedByPelican);
    }

    /** 标记某玩家已在肚内死亡，防止释放时复活。 */
    public static void markStashedDead(UUID playerId) {
        stashedDead.add(playerId);
    }

    public static Set<UUID> getBellyReceivers(UUID senderId) {
        if (senderId == null)
            return Set.of();
        UUID pelicanId = pelicanByStashed.get(senderId);
        if (pelicanId != null) {
            Set<UUID> receivers = ConcurrentHashMap.newKeySet();
            receivers.add(pelicanId);
            Deque<UUID> belly = stashedByPelican.get(pelicanId);
            if (belly != null)
                receivers.addAll(belly);
            receivers.remove(senderId);
            return receivers;
        }
        Deque<UUID> belly = stashedByPelican.get(senderId);
        if (belly == null || belly.isEmpty())
            return Set.of();
        return Set.copyOf(belly);
    }

    public static boolean shouldCancelVoice(UUID senderId, UUID receiverId) {
        if (senderId == null || receiverId == null || senderId.equals(receiverId))
            return false;
        UUID senderPelican = pelicanByStashed.get(senderId);
        if (senderPelican != null) {
            return !receiverId.equals(senderPelican) && !senderPelican.equals(pelicanByStashed.get(receiverId));
        }
        UUID receiverPelican = pelicanByStashed.get(receiverId);
        if (receiverPelican != null) {
            return !senderId.equals(receiverPelican);
        }
        return false;
    }

    public static void clearAll() {
        pelicanByStashed.clear();
        stashedByPelican.clear();
        stashedPreviousGameMode.clear();
        stashedDead.clear();
        digestedPlayers.clear();
    }

    static UUID removeStashedPlayer(UUID targetId) {
        UUID pelicanId = pelicanByStashed.remove(targetId);
        if (pelicanId != null) {
            Deque<UUID> belly = stashedByPelican.get(pelicanId);
            if (belly != null) {
                belly.remove(targetId);
                if (belly.isEmpty()) stashedByPelican.remove(pelicanId);
            }
        }
        stashedPreviousGameMode.remove(targetId);
        return pelicanId;
    }

    public static void onStashedPlayerDeath(ServerPlayer target) {
        UUID targetId = target.getUUID();
        UUID pelicanId = removeStashedPlayer(targetId);
        if (pelicanId != null) {
            ServerPlayer pelican = target.getServer().getPlayerList().getPlayer(pelicanId);
            if (pelican != null) {
                ApocalypseManager.released(pelican);
                PelicanPlayerComponent component = PelicanPlayerComponent.KEY.get(pelican);
                if (component.bellyPlayerIds.remove(targetId)) {
                    component.bellyNames.remove(target.getName().getString());
                    component.sync();
                }
            }
        }

        // 标记该玩家在肚内已死亡，后续任何释放流程都不应尝试复活或改变其死亡状态
        stashedDead.add(targetId);

        // 恢复聊天并清除 DeathPenalty/起搏器
        DeathPenaltyComponent.KEY.get(target).init();
        DefibrillatorComponent.KEY.get(target).init();

        // 清除被吞噬时添加的禁用技能、禁用聊天栏和禁用使用物品效果
        target.removeEffect(ModEffects.SKILL_BANED);
        target.removeEffect(ModEffects.CHAT_BAN);
        target.removeEffect(ModEffects.USED_BANED);

        // 不要在死亡处理期间强制改变玩家为冒险模式，允许死亡流程将玩家置为旁观者
        target.setInvisible(false);
        target.connection.send(new ClientboundSetCameraPacket(target));

        NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);
    }

    public static void onPelicanDeath(ServerPlayer pelican) {
        if (isBlackKnight(pelican)) {
            releaseAllForPelican(pelican.getUUID(), pelican.serverLevel().getServer(), "replay.pelican.spit_death");
            return;
        }
        UUID pelicanId = pelican.getUUID();
        Deque<UUID> belly = stashedByPelican.get(pelicanId);
        if (belly == null || belly.isEmpty())
            return;
        for (UUID targetId : new ArrayList<>(belly)) {
            ServerPlayer target = pelican.getServer().getPlayerList().getPlayer(targetId);
            // 无论玩家是否在线，都必须从追踪映射中移除，防止离线玩家重连后被意外复活
            pelicanByStashed.remove(targetId);
            stashedPreviousGameMode.remove(targetId);
            if (target != null) {

                // 恢复聊天并清除 DeathPenalty/起搏器
                DeathPenaltyComponent.KEY.get(target).init();
                DefibrillatorComponent.KEY.get(target).init();
                // 清除被吞噬时添加的禁用技能、禁用聊天栏和禁用使用物品效果
                target.removeEffect(ModEffects.SKILL_BANED);
                target.removeEffect(ModEffects.CHAT_BAN);
                target.removeEffect(ModEffects.USED_BANED);
            // 如果该玩家在肚内已死亡，跳过复活/改模式/传送。
            if (stashedDead.contains(targetId)) {
                stashedDead.remove(targetId);
                target.setInvisible(false);
                target.connection.send(new ClientboundSetCameraPacket(target));
                NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);
                target.displayClientMessage(
                    Component.translatable("message.noellesroles.pelican.spat_out_dead"),
                    true);
                // 记录回放：鹈鹕死亡，肚内玩家被吐出（肚内已死亡分支）
                SRE.REPLAY_MANAGER.recordCustomEvent(Component.translatable("replay.pelican.spit_death",
                        GameReplayUtils.getReplayPlayerDisplayText(pelican, true),
                        GameReplayUtils.getReplayPlayerDisplayText(target, true)));
            } else {
                target.setGameMode(GameType.ADVENTURE);
                target.setInvisible(false);
                target.teleportTo(pelican.serverLevel(), pelican.getX(), pelican.getY(), pelican.getZ(),
                    pelican.getYRot(), pelican.getXRot());
                target.connection.send(new ClientboundSetCameraPacket(target));
                NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);
                target.displayClientMessage(
                    Component.translatable("message.noellesroles.pelican.spat_out_dead"),
                    true);
                // 记录回放：鹈鹕死亡，肚内玩家被吐出
                SRE.REPLAY_MANAGER.recordCustomEvent(Component.translatable("replay.pelican.spit_death",
                        GameReplayUtils.getReplayPlayerDisplayText(pelican, true),
                        GameReplayUtils.getReplayPlayerDisplayText(target, true)));
            }
            }
            belly.remove(targetId);
        }
        stashedByPelican.remove(pelicanId);

        // 如果被释放的玩家中有疫使，重新检查疫使时刻触发条件
        ServerLevel overworld = pelican.serverLevel();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(overworld);
        if (gameWorld != null) {
            InfectedWinChecker.onInfectedReleasedFromPelican(overworld);
        }
    }

    public static void onLastStand(ServerLevel world) {
        for (UUID pelicanId : List.copyOf(stashedByPelican.keySet())) {
            releaseAllForPelican(pelicanId, world.getServer(), "replay.pelican.spit_desperado");
        }
    }

    /**
     * 爆腹引爆（肚内炸弹倒计时归零时由 BombItem 调用，holder=带炸弹的肚内玩家）：
     * 先杀肚内全员（含 holder）并 markStashedDead 防复活，最后杀鹈鹕——
     * 顺序不能反，否则杀鹈鹕触发 onPelicanDeath 会把还没处理的人吐出去复活。
     * killer=null：不计炸弹客击杀、不走 BombItem.explode 的炸弹客+90收入。
     */
    public static void detonateInsidePelican(ServerPlayer holder) {
        UUID holderId = holder.getUUID();
        UUID pelicanId = pelicanByStashed.get(holderId);
        ServerPlayer pelican = pelicanId == null ? null
                : holder.serverLevel().getServer().getPlayerList().getPlayer(pelicanId);
        if (pelican == null) {
            // 鹈鹕已不在场（极端情况）：只炸死持弹者本人
            if (isStashed(holder)) {
                if (!killStashedPlayer(holder, null, GameConstants.DeathReasons.PELICAN_BOMB_DEATH, true, false)) {
                    releasePlayer(holder);
                }
            } else {
                GameUtils.forceKillPlayer(holder, true, null, GameConstants.DeathReasons.PELICAN_BOMB_DEATH);
            }
            return;
        }
        ServerLevel level = pelican.serverLevel();
        level.playSound(null, pelican.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.PLAYERS, 2.0f, 1.0f);
        level.sendParticles(ParticleTypes.EXPLOSION, pelican.getX(), pelican.getY(), pelican.getZ(),
                3, 0.5, 0.5, 0.5, 0.0D);

        Deque<UUID> belly = stashedByPelican.get(pelicanId);
        if (belly != null) {
            for (UUID id : new ArrayList<>(belly)) {
                ServerPlayer stashed = level.getServer().getPlayerList().getPlayer(id);
                if (stashed == null || stashedDead.contains(id)) {
                    markStashedDead(id);
                    removeStashedPlayer(id);
                } else {
                    MCItemsUtils.clearItem(stashed, ModItems.BOMB);
                    if (!killStashedPlayer(stashed, null, GameConstants.DeathReasons.PELICAN_BOMB_DEATH, true, false)) {
                        releasePlayer(stashed);
                    }
                }
            }
        }
        MCItemsUtils.clearItem(pelican, ModItems.BOMB);
        GameUtils.forceKillPlayer(pelican, true, null, GameConstants.DeathReasons.PELICAN_BOMB_DEATH);
        stashedByPelican.remove(pelicanId);

        SRE.REPLAY_MANAGER.recordCustomEvent(Component.translatable("replay.pelican.bomb_detonate",
                GameReplayUtils.getReplayPlayerDisplayText(pelican, true),
                GameReplayUtils.getReplayPlayerDisplayText(holder, true)));
    }
}
