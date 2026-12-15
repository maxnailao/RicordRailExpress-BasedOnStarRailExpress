package io.wifi.starrailexpress.register;

import com.google.gson.JsonObject;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.replay.GameReplayData;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import io.wifi.starrailexpress.api.replay.board.ReplayBoardService;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import io.wifi.starrailexpress.content.vote.VoteManager;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.SecurityCameraChunkTickets;
import io.wifi.starrailexpress.game.PlayerMountainHandler;
import io.wifi.starrailexpress.game.data.ServerMapConfig;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.mapsystem.FastMapPaster;
import io.wifi.starrailexpress.mapsystem.MapAsyncExecutor;
import io.wifi.starrailexpress.mapsystem.MapPackageLoader;
import io.wifi.starrailexpress.mapsystem.MapPackageRepository;
import io.wifi.starrailexpress.mapsystem.MapPlacementRegistry;
import io.wifi.starrailexpress.mapsystem.editor.MapEditSessionManager;
import io.wifi.starrailexpress.network.*;
import io.wifi.starrailexpress.scenery.server.SceneAssetServer;
import io.wifi.starrailexpress.tutorial.TutorialGameMode;
import net.exmo.sre.sync.MysqlPlayerDataStore;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import org.agmas.noellesroles.api.time.TimeRewind;
import pro.fazeclan.river.stupid_express.StupidExpressConfig;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

/**
 * 游戏事件、服务器生命周期与玩家连接相关事件注册，
 * 从 {@link SRE#onInitialize()} 中按类别剥离归一化而来。
 */
public class SREEventRegister {

    public static void registerEventHandlers() {
        PlayerInteractionHandler.register();
        EntityInteractionHandler.register();
        AFKEventHandler.register();
        PlayerMountainHandler.register();
        io.wifi.starrailexpress.progression.DeathRewardService.registerEvent();
        net.exmo.sre.planecrash.PlaneCrashManager.register();
        ServerTickEvents.END_WORLD_TICK.register(SecurityCameraChunkTickets::refreshTrackedEntities);
        OnPlayerDeath.EVENT.register((player, reason) -> {
            if (player instanceof ServerPlayer serverPlayer) {
                SecurityMonitorBlock.exitSecurityMode(serverPlayer);
            }
        });

        OnGameEnd.EVENT.register((serverLevel, __cca) -> {
            SecurityCameraChunkTickets.release(serverLevel);
            RefugeeComponent.KEY.get(serverLevel).clear();
            io.wifi.starrailexpress.progression.PendingRoleCards.cancelRound(serverLevel);
        });

        // 游戏开始：通知客户端（驱动 OnGameStartedClient 事件），并向本局玩家播放默认开场镜头
        OnGameStarted.EVENT.register(serverLevel -> {
            SecurityCameraChunkTickets.onGameStarted(serverLevel);
            RefugeeComponent.KEY.get(serverLevel).clear();
            // 新手教程：不打开开局运镜、地图规则卡和欢迎字幕，教程字幕由教程模式自己发
            if (SREGameWorldComponent.KEY.get(serverLevel).getGameMode() instanceof TutorialGameMode) {
                return;
            }
            boolean deferIntro = defersIntroUntilRolesChosen(serverLevel);
            String authoritativeMapId = io.wifi.starrailexpress.cca.AreasWorldComponent.KEY.get(serverLevel).mapName;
            net.exmo.sre.planecrash.PlaneCrashManager.onGameStarted(serverLevel);
            boolean planeIntro = !deferIntro && net.exmo.sre.planecrash.PlaneCrashManager.startIntro(serverLevel);
            for (ServerPlayer player : serverLevel.players()) {
                // 权威地图 id 同时驱动「未走地图投票」时的开场简报
                PacketTracker.sendToClient(player, new OnGameStartedPayload(authoritativeMapId));
                // 轮选模式职业尚未确定，开场镜头延后到 OnGameTrueStarted；飞机已接管则不重复发默认镜头
                if (!deferIntro && !planeIntro) {
                    sendDefaultIntroIfParticipant(player);
                }
            }
        });
        OnGameTrueStarted.EVENT.register(serverLevel -> {
            io.wifi.starrailexpress.progression.PendingRoleCards.verifyPending(serverLevel);

            if (!defersIntroUntilRolesChosen(serverLevel)) {
                return;
            }
            if (net.exmo.sre.planecrash.PlaneCrashManager.startIntro(serverLevel)) {
                return;
            }
            for (ServerPlayer player : serverLevel.players()) {
                sendDefaultIntroIfParticipant(player);
            }
        });
    }

    /** 轮选类游戏模式的开场镜头要等职业确定后才能播（对应 OnGameTrueStarted）。 */
    private static boolean defersIntroUntilRolesChosen(ServerLevel serverLevel) {
        var mode = SREGameWorldComponent.KEY.get(serverLevel).getGameMode();
        return mode instanceof io.wifi.starrailexpress.game.modes.funny.SRERoleRotationGameMode
                || mode instanceof io.wifi.starrailexpress.game.modes.funny.SRERoleRotationSingleSelectGameMode;
    }

    /** 向本局参与者（冒险模式）播放"由远及近到玩家位置"的默认开场镜头。 */
    private static void sendDefaultIntroIfParticipant(ServerPlayer player) {
        if (player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.ADVENTURE) {
            net.exmo.sre.camera.AdvancedCameraCommand.sendIntro(player,
                    net.exmo.sre.camera.AdvancedCameraCommand.DEFAULT_INTRO_DURATION,
                    net.exmo.sre.camera.AdvancedCameraCommand.DEFAULT_INTRO_DISTANCE,
                    net.exmo.sre.camera.AdvancedCameraCommand.DEFAULT_INTRO_HEIGHT);
        }
    }

    public static void registerServerLifecycleEvents() {
        // 赞助者 plush 右键打开介绍 GUI 的交互拦截（只需注册一次）
        io.wifi.starrailexpress.sponsor.SponsorIntroEvents.register();
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            SRE.LOGGER.info("[CONFIG] Sync configs to {}", handler.getPlayer().getName().getString());
            SREConfig.HANDLER.syncToClient(handler.getPlayer());
            StupidExpressConfig.HANDLER.syncToClient(handler.getPlayer());
        });
        // 玩家加入时同步当前赞助者名单
        ServerPlayConnectionEvents.JOIN.register((handler, sender,
                server) -> io.wifi.starrailexpress.sponsor.SponsorManager.syncTo(handler.getPlayer()));
        // 玩家加入时同步称号定义表，并把已装备的称号重新应用到记分板
        ServerPlayConnectionEvents.JOIN.register((handler, sender,
                server) -> io.wifi.starrailexpress.content.title.TitleNetwork
                        .onPlayerJoin(handler.getPlayer()));
        EntitySleepEvents.ALLOW_SLEEP_TIME.register((player, pos, isNight) -> {
            if (SREGameWorldComponent.KEY.get(player.level()).isRunning())
                return InteractionResult.SUCCESS;
            return InteractionResult.PASS;
        });
        GameUtils.registerEventForServerTickForDoingResetTasks();
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            SRE.REPLAY_MANAGER.flushReplaySaves();
            FastMapPaster.clearJobs();
            GameUtils.serverTaskQueue.clear();
            GameUtils.isStartingGame = false;
            MapAsyncExecutor.stop();
            MapEditSessionManager.onServerStopping(server);
            MapPlacementRegistry.onServerStopping(server);
            MapPackageLoader.clearAll();
            MapPackageRepository.clearAllCaches();
            MapIntroData.invalidate();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register((server) -> {
            SRE.SERVER = null;
            io.wifi.starrailexpress.synccontent.ContentSyncServer.invalidateAll();
            io.wifi.starrailexpress.customblock.CustomBlockRuntime.clearAll();
            io.wifi.starrailexpress.customitem.CustomItemRuntime.clearAll();
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            SRE.SERVER = server;
            MapAsyncExecutor.start();
            VoteManager.init(server);
            VoteManager.registerEvents(); // 注册JOIN事件
            SRE.initConstants();
            SRE.GAME = new SREMurderGameMode(SRE.id("murder"));
            ServerMapConfig.getInstance(server);
            MapPlacementRegistry.onServerStarted(server);
            MapEditSessionManager.onServerStarted(server);
            net.exmo.sre.client.chat.ChatDialogueManager.getInstance(server);
            SRE.REPLAY_MANAGER = new GameReplayManager(server);
            // 小脑排行榜：把上次的统计读回内存（重启后榜单不空）
            io.wifi.starrailexpress.api.replay.board.XiaoNaoBoardStats.restoreFromSaved(server);
            // 并把已存在的榜单投屏按当前数据画一次（只做一次，不做周期刷新）
            io.wifi.starrailexpress.api.replay.board.XiaoNaoBoardService.restoreOnStartup(server);
            SyncMapConfigPayload.sendToAllPlayers();
            io.wifi.starrailexpress.customcontent.CustomContentReload.all(server);
            // 拉取赞助者名单（异步）
            io.wifi.starrailexpress.sponsor.SponsorManager.fetchAsync(server);
        });
        ServerTickEvents.START_SERVER_TICK.register(serv -> {
            io.wifi.starrailexpress.game.voting.MapVotingManager.getInstance().tick();
        });
        ServerTickEvents.END_SERVER_TICK.register(serv -> {
            VoteManager.onServerTick();
            ReplayBoardService.tick(serv);
            SceneAssetServer.tick(serv);
            FastMapPaster.tick(serv);
            io.wifi.starrailexpress.content.block.SpaceAirGravityRuntime.flush();
            MapEditSessionManager.tick(serv);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            SRE.isLobby = SREConfig.instance().isLobby;
            sender.sendPacket(new IsLobbyConfigPayload(SRE.isLobby));
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            JsonObject obj = new JsonObject();
            obj.addProperty("uuid", player.getUUID().toString());
            obj.addProperty("username", player.getGameProfile().getName());
            MysqlPlayerDataStore.saveBatchForceAsync(
                    player.getUUID(),
                    java.util.Map.of("player_identity", obj.toString()),
                    System.currentTimeMillis());
        });
        // CS2 新系统初始化：对未初始化的玩家清空旧皮肤数据
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            io.wifi.starrailexpress.cca.SREPlayerSkinsComponent skinsComp =
                    io.wifi.starrailexpress.cca.SREPlayerSkinsComponent.KEY.get(player);
            if (!skinsComp.isCs2Initialized()) {
                // 清空旧皮肤数据（装备 + 解锁）
                skinsComp.clearAllOldSkins();
                skinsComp.setCs2Initialized(true);
                // 同步清空 PlayerEconomyManager 运行时数据
                io.wifi.starrailexpress.data.PlayerEconomyManager.resetSkins(player);
                // 同步到客户端
                io.wifi.starrailexpress.cca.SREPlayerSkinsComponent.KEY.sync(player);
                SRE.LOGGER.info("[CS2] Initialized player {}, cleared old skins", player.getName().getString());
            }
            // 货币系统初始化：一次性重置旧货币残留
            if (!skinsComp.isCurrencyReset()) {
                skinsComp.setCurrencyReset(true);
                skinsComp.setCoinNumDirect(0);
                skinsComp.setLootChanceDirect(0);
                // 同步到 PlayerEconomyManager 运行时数据
                io.wifi.starrailexpress.data.PlayerEconomyManager.resetCurrency(player);
                io.wifi.starrailexpress.cca.SREPlayerSkinsComponent.KEY.sync(player);
                SRE.LOGGER.info("[CS2] Reset currency for player {}", player.getName().getString());
            }
            // 音乐盒系统初始化：一次性清空旧音乐盒数据
            if (!skinsComp.isMusicBoxReset()) {
                skinsComp.setMusicBoxReset(true);
                io.wifi.starrailexpress.content.musicbox.MusicBoxPlayerComponent musicComp =
                        io.wifi.starrailexpress.content.musicbox.MusicBoxPlayerComponent.KEY.get(player);
                musicComp.clearAllData();
                io.wifi.starrailexpress.content.musicbox.MusicBoxPlayerComponent.KEY.sync(player);
                SRE.LOGGER.info("[CS2] Reset music boxes for player {}", player.getName().getString());
            }
        });
    }

    public static void registerServerPlayConnectionEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(handler.player.level());
            if (SRE.REPLAY_MANAGER != null) {
                var role = gameWorldComponent.getRole(handler.player);
                if (role != null) {
                    SRE.REPLAY_MANAGER.addEvent(GameReplayData.EventType.PLAYER_JOIN, handler.player.getUUID(), null,
                            null,
                            handler.player.getScoreboardName());
                }
            }
            io.wifi.starrailexpress.synccontent.ContentSyncServer.handshakeTo(handler.player);
            SceneAssetServer.sendCurrentManifest(handler.player);
            MapEditSessionManager.onPlayerJoin(handler.player);
            // 同步当前路径点给新加入的玩家
            io.wifi.starrailexpress.util.WaypointSync.syncTo(handler.player);
            // 商店价格同步握手（仅哈希；客户端本地命中则无需服务端再发完整内容）
            io.wifi.starrailexpress.shop.ShopPriceSyncServer.syncTo(handler.player);
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                SecurityMonitorBlock.exitSecurityMode(player));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> server.getAllLevels().forEach(SecurityCameraChunkTickets::release));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            SecurityCameraChunkTickets.untrackForPlayer(handler.player);
            TimeRewind.cancelSmoothRestore(handler.player);
            io.wifi.starrailexpress.anticheat.ClickAntiCheat.onPlayerDisconnect(handler.player.getUUID());
            io.wifi.starrailexpress.customblock.CustomBlockRuntime.clearPlayer(handler.player.getUUID());
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(handler.player.level());
            var psychocca = SREPlayerPsychoComponent.KEY.get(handler.player);
            if (psychocca.psychoTicks > 0) {
                psychocca.stopPsychoAndRefreshPsychoCount(true);
                psychocca.sync();
            }
            var rfcca = RefugeeComponent.KEY.get(handler.player.level());
            if (rfcca.isAnyRevivals) {
                rfcca.removePlayerSnapshot(handler.player.getUUID());
            }
            if (SRE.REPLAY_MANAGER != null) {
                var role = gameWorldComponent.getRole(handler.player);
                if (role != null) {
                    SRE.REPLAY_MANAGER.addEvent(GameReplayData.EventType.PLAYER_LEAVE, handler.player.getUUID(), null,
                            null,
                            handler.player.getScoreboardName());
                }
            }
            // 玩家掉线时清理小游戏队列/会话，避免幽灵玩家占座
            io.wifi.starrailexpress.content.minigame.mahjong.MahjongSessionManager.INSTANCE.handleLeave(handler.player);
            io.wifi.starrailexpress.content.minigame.doudizhu.DoudizhuSessionManager.INSTANCE.handleLeave(handler.player);
            io.wifi.starrailexpress.content.minigame.gomoku.GomokuSessionManager.INSTANCE.handleLeave(handler.player);
        });
    }

    public static void registerPlayerCopyEvent() {
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            SyncMapConfigPayload.sendToPlayer(newPlayer);
        });
    }
}
