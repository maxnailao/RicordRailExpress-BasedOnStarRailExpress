package io.wifi.starrailexpress;

import com.google.common.reflect.Reflection;
import io.wifi.ConfigCompact.ConfigEvents;
import io.wifi.StarRailExpressID;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.replay.EmptyGameReplayManager;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import io.wifi.starrailexpress.api.replay.ReplayApiInitializer;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.chat.ChatFilter;
import io.wifi.starrailexpress.content.block.DoorPartBlock;
import io.wifi.starrailexpress.data.PlayerEconomyManager;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.roles.SpecialGameModeModifiers;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.*;
import io.wifi.starrailexpress.network.NetworkStatistics;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.packet.SyncRoomToPlayerPayload;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import io.wifi.starrailexpress.register.SRECommandRegister;
import io.wifi.starrailexpress.register.SREEventRegister;
import io.wifi.starrailexpress.register.SREPayloadRegister;
import io.wifi.starrailexpress.register.SREReceiverRegister;
import io.wifi.starrailexpress.stats.PlayerStatsManager;
import io.wifi.starrailexpress.util.CustomMotdManager;
import io.wifi.starrailexpress.util.Scheduler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.roles.neutral.panda.PandaComponent;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pro.fazeclan.river.stupid_express.StupidExpressConfig;

public class SRE extends StarRailExpressID implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static MinecraftServer SERVER;
    public static SREMurderGameMode GAME;
    // 服务端会覆盖此项目，此项目用于客户端。
    public static GameReplayManager REPLAY_MANAGER = new EmptyGameReplayManager();
    public static final SRENetworking NETWORKING = new SRENetworking();
    public static boolean isLobby = false;
    // 各类"列表式"注册点已按类别归一化至 io.wifi.starrailexpress.rules 包：
    // ChatHudRules - canUseChatHud / canUseChatHudPlayer / cantUseChatHud
    // ReplayRules - canSendReplay / cantSendReplay
    // CollisionRules - canCollide / cantPushableBy / canCollideEntity
    // ArmorRules - canStickArmor
    // DropRules - canDropItem / canDrop
    // RoleVisibilityRules - canUseOtherPerson

    public static @NotNull ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, name);
    }

    public static void SendRoomInfoToPlayer(ServerPlayer player) {
        ServerPlayNetworking.send(player, new SyncRoomToPlayerPayload(GameUtils.roomToPlayer));
    }

    public static boolean canSeeBarrier() {
        if (FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT)) {
            return SREClient.canSeeBarrier();
        }
        return false;
    }

    @Override
    public void onInitialize() {
        // 必须在任何实体构造前完成帽子/背饰实体数据 ID 分配，否则首个玩家（如 FakePlayer）构造时数组越界崩溃
        io.wifi.starrailexpress.util.PlayerHatSync.ensureInitialized();
        io.wifi.starrailexpress.util.PlayerBackSync.ensureInitialized();
        io.wifi.starrailexpress.util.PlayerPsychoSync.ensureInitialized();
        // TaCZ-Refabricated 适配：注册内置 XM-20 栓动狙击枪包及玩法事件钩子
        io.wifi.starrailexpress.compat.tacz.TaczXm20Compat.init();
        CustomMotdManager.init();
        initConfig();
        initConstants();
        initWaypoints();
        initReplayApi();
        SREEventRegister.registerEventHandlers();
        SREEventRegister.registerServerLifecycleEvents();
        io.wifi.starrailexpress.tutorial.TutorialEventHooks.init();
        initRegistries();
        SRESkinRegistry.register();
        initNetworkStatistics();
        SRECommandRegister.registerCommandArgumentTypes();
        SRECommandRegister.registerCommands();
        SREEventRegister.registerServerPlayConnectionEvents();
        io.wifi.starrailexpress.event.LaowuScarfEvents.register();
        io.wifi.starrailexpress.event.KnifeSkinKillEvents.register();
        org.agmas.noellesroles.game.roles.killer.snow_hunter.SnowHunterSettlementTracker.register();
        ChatFilter.register();
        PlayerStatsManager.registerEvents();
        PlayerEconomyManager.registerEvents();
        io.wifi.starrailexpress.morph.MorphManager.registerEvents();
        io.wifi.starrailexpress.disguise.EntityDisguiseManager.registerEvents();
        ProgressionDataManager.registerEvents();
        io.wifi.starrailexpress.battlepass.GildedVoucherManager.registerEvents();
        io.wifi.starrailexpress.battlepass.BattlePassDataManager.registerEvents();
        io.wifi.starrailexpress.battlepass.PassMatchTracker.registerEvents();
        io.wifi.starrailexpress.content.mail.OfflineMailService.registerEvents();
        io.wifi.starrailexpress.backpack.BackpackManager.registerEvents();
        io.wifi.starrailexpress.roster.RoleRosterManager.registerEvents();
        io.wifi.starrailexpress.rateup.RoleRateUpManager.registerEvents();
        // 排行榜推送：把对局数 / 小脑 / 击杀三项榜单定期推给网站（默认关闭，需在 config 里开启）
        io.wifi.starrailexpress.leaderboard.LeaderboardPusher.register();
        SREPayloadRegister.registerPayloadTypes();
        SREReceiverRegister.registerGlobalReceivers();
        io.wifi.starrailexpress.content.command.AdminManageCommand.registerReceivers();
        io.wifi.starrailexpress.content.command.CardLimitCommand.registerReceivers();
        io.wifi.starrailexpress.backpack.CardTradeService.register();
        initScheduler();
        initCCAAuto();
        initSkinsNetworkSync();
        SpecialGameModeRoles.init();
        SpecialGameModeModifiers.init();

        // CS2 开箱系统初始化
        initCS2System();

        // 公告系统初始化
        io.wifi.starrailexpress.announcement.AnnouncementManager.getInstance()
                .init(java.nio.file.Paths.get("config"));

        // 活动系统初始化
        io.wifi.starrailexpress.event.EventManager.getInstance()
                .init(java.nio.file.Paths.get("config"));

        // 赛季通行证系统配置初始化
        io.wifi.starrailexpress.battlepass.BattlePassConfigManager.init();

    }

    private void initCCAAuto() {
        TMMRoles.addRoleComponents(SREPlayerAFKComponent.KEY);
        TMMRoles.addRoleComponents(DynamicShopComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerPsychoComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerMoodComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerNoteComponent.KEY);
        TMMRoles.addRoleComponents(PandaComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerPoisonComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerShopComponent.KEY);
        TMMRoles.addRoleComponents(ExtraSlotComponent.KEY);
        // 注册鬼魅角色组件
        TMMRoles.addRoleComponents(org.agmas.noellesroles.component.ModComponents.BETTER_KILLER_GHOST);
        // 注册盗猎者角色组件
        TMMRoles.addRoleComponents(org.agmas.noellesroles.component.ModComponents.POACHER);
        // 注册情报官角色组件
        TMMRoles.addRoleComponents(org.agmas.noellesroles.component.ModComponents.INTELLIGENCE);
        // 注册哑女角色组件
        TMMRoles.addRoleComponents(org.agmas.noellesroles.component.ModComponents.DUMB_WOMAN);
        // 注册术士角色组件
        TMMRoles.addRoleComponents(org.agmas.noellesroles.component.ModComponents.SHUSHI);
        // 注册人质组件（绑匪）：纳入对局开始/结束的统一 clear()，
        // 避免 isKidnapped 跨局残留导致玩家一直被禁言/禁锢
        TMMRoles.addRoleComponents(org.agmas.noellesroles.component.ModComponents.KIDNAPPED);
        // 教父组件必须进统一清理名单：familyMembers / loadedBullets / recruitCooldownUntil
        // 原先跨局残留，导致新一局招募 1 人进度直接显示上一局的累计值（如 4/4）
        TMMRoles.addRoleComponents(org.agmas.noellesroles.game.roles.neutral.mafia.GodfatherComponent.KEY);
    }

    private void initConfig() {
        ConfigEvents.register();
        SREConfig.HANDLER.nothing();
        HarpyModLoaderConfig.HANDLER.nothing();
        NoellesRolesConfig.HANDLER.nothing();
        StupidExpressConfig.HANDLER.nothing();
    }

    public static void initConstants() {
        GameConstants.init();
    }

    private void initWaypoints() {
        io.wifi.starrailexpress.util.WaypointInitUtil.initialize();
    }

    private void initReplayApi() {
        ReplayApiInitializer.init();
    }

    private void initRegistries() {
        Reflection.initialize(SREDataComponentTypes.class);
        TMMSounds.initialize();
        io.wifi.starrailexpress.content.musicbox.MusicBoxSounds.initialize();
        io.wifi.starrailexpress.content.musicbox.MusicBoxRegistry.registerBuiltins();
        TMMEntities.initialize();
        TMMBlocks.initialize();
        TMMItems.initialize();
        TMMBlockEntities.initialize();
        io.wifi.starrailexpress.index.SREDisplayBlocks.initialize();
        TMMParticles.initialize();
        TMMDescItems.register();
    }

    private void initNetworkStatistics() {
        NetworkStatistics.getInstance().initialize();
    }

    private void initScheduler() {
        Scheduler.init();
    }

    /**
     * CS2 开箱系统初始化
     */
    private void initCS2System() {
        java.nio.file.Path configDir = net.fabricmc.loader.api.FabricLoader.getInstance()
                .getGameDir().resolve("config");
        // 红石箱子自定义奖池初始化（需在 CS2BoxManager.reload() 之前）
        org.agmas.noellesroles.cs2.crate.RedstoneCratePoolManager.getInstance();
        // 箱子配置加载（基于 CrateRegistry 动态构建 8 类标准箱子）
        org.agmas.noellesroles.cs2.CS2BoxManager.getInstance().reload();
        // 当期神话饰品每周配额初始化
        org.agmas.noellesroles.cs2.crate.WeeklyMythicQuotaManager.getInstance();
        // 神话商店动态货架初始化
        org.agmas.noellesroles.cs2.crate.MythicShopManager.getInstance();
        // 商店配置加载（自动迁移旧配置，默认仅上架音乐盒箱子与音乐盒钥匙各 100）
        org.agmas.noellesroles.cs2.ShopConfig.getInstance().load(
                configDir.resolve("shopprice.json"));
        // 黑市系统初始化
        org.agmas.noellesroles.cs2.CS2BlackMarketManager.getInstance().init(configDir);
        // 每日商店初始化
        org.agmas.noellesroles.cs2.DailyShopManager.getInstance().init(configDir);
        // 玩家上线时清理旧箱子/旧钥匙 + 通知黑市离线收入 + 同步箱子与商店配置
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            server.execute(() -> {
                var player = handler.getPlayer();
                int purged = io.wifi.starrailexpress.cca.CS2InventoryComponent.KEY.get(player)
                        .purgeLegacyCratesAndKeys();
                if (purged > 0) {
                    LOGGER.info("[CS2] Purged {} legacy crate/key entries from {}",
                            purged, player.getName().getString());
                }
                int pending = org.agmas.noellesroles.cs2.CS2BlackMarketManager.getInstance()
                        .getPendingCoins(player.getUUID().toString());
                if (pending > 0) {
                    player.displayClientMessage(
                            net.minecraft.network.chat.Component.literal(
                                    "\uD83D\uDCB0 你有 " + pending + " 黑市离线收入待领取，请前往商店-黑市领取")
                                    .withStyle(net.minecraft.ChatFormatting.GOLD), false);
                }

                // 同步所有箱子名称配置到客户端
                try {
                    var boxManager = org.agmas.noellesroles.cs2.CS2BoxManager.getInstance();
                    com.google.gson.JsonObject root = new com.google.gson.JsonObject();
                    com.google.gson.JsonObject namesObj = new com.google.gson.JsonObject();
                    com.google.gson.JsonObject keysObj = new com.google.gson.JsonObject();
                    for (org.agmas.noellesroles.cs2.CS2BoxConfig cfg : boxManager.getAllBoxes()) {
                        namesObj.addProperty(cfg.getBoxId(), cfg.getBoxName());
                        keysObj.addProperty(cfg.getBoxId(), cfg.getKeyName() != null ? cfg.getKeyName() : "");
                    }
                    root.add("boxNames", namesObj);
                    root.add("keyNames", keysObj);
                    String json = new com.google.gson.Gson().toJson(root);
                    net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(
                            player,
                            new org.agmas.noellesroles.cs2.network.BoxConfigSyncS2CPayload(json));
                } catch (Exception e) {
                    LOGGER.warn("[CS2] Failed to sync box config to player {}", player.getName().getString(), e);
                }

                // 同步商店配置到客户端（直接发送已校验的内存配置）
                try {
                    String shopJson = org.agmas.noellesroles.cs2.ShopConfig.getInstance().toJsonString();
                    net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(
                            player,
                            new org.agmas.noellesroles.cs2.network.ShopConfigSyncS2CPayload(shopJson));
                } catch (Exception e) {
                    LOGGER.warn("[CS2] Failed to sync shop config to player {}", player.getName().getString(), e);
                }

                // 同步神话商店动态货架到客户端
                try {
                    var mythicEntries = org.agmas.noellesroles.cs2.crate.MythicShopManager.getInstance().entries();
                    net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(
                            player,
                            new org.agmas.noellesroles.cs2.network.MythicShopSyncS2CPayload(mythicEntries, ""));
                } catch (Exception e) {
                    LOGGER.warn("[CS2] Failed to sync mythic shop to player {}", player.getName().getString(), e);
                }
            });
        });
        // 箱子掉落系统注册
        org.agmas.noellesroles.cs2.CS2BoxDropManager.register();
        LOGGER.info("[CS2] CS2 开箱系统已初始化");
    }

    /**
     * 初始化皮肤网络同步系统
     */
    private void initSkinsNetworkSync() {
        try {
            io.wifi.starrailexpress.cca.network.SkinsNetworkSyncInitializer.registerEvents();
            // 可以在此配置网络服务器地址
            // SkinsNetworkSyncInitializer.setNetworkServer("localhost", 8888);
            if (!SREConfig.instance().mysqlPlayerSyncEnabled) {
                return;
            }
            LOGGER.info("皮肤网络同步系统已初始化");
        } catch (Exception e) {
            LOGGER.error("初始化皮肤网络同步系统时出错", e);
        }
    }

    public static boolean isSkyVisible(@NotNull Entity player) {
        BlockPos eyePos = BlockPos.containing(player.getEyePosition());
        boolean canSeeSky = player.level().canSeeSky(eyePos);
        return canSeeSky;
    }

    public static boolean isSkyVisibleAdjacent(@NotNull Entity player) {
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        BlockPos playerPos = BlockPos.containing(player.getEyePosition());
        for (int x = -1; x <= 1; x += 2) {
            for (int z = -1; z <= 1; z += 2) {
                mutable.set(playerPos.getX() + x, playerPos.getY(), playerPos.getZ() + z);
                final var chunkPos = player.chunkPosition();
                final var chunk = player.level().getChunk(chunkPos.x, chunkPos.z);
                final var i = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING)
                        .getFirstAvailable(mutable.getX() & 15, mutable.getZ() & 15) - 1;
                if (i < player.getY() + 3) {
                    return !(player.level().getBlockState(playerPos).getBlock() instanceof DoorPartBlock);
                }
            }
        }
        return false;
    }

    public static boolean isExposedToWind(@NotNull Entity player) {
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        BlockPos playerPos = BlockPos.containing(player.getEyePosition());
        for (int x = 0; x <= 10; x++) {
            mutable.set(playerPos.getX() - x, player.getEyePosition().y(), playerPos.getZ());
            if (!player.level().canSeeSky(mutable)) {
                return false;
            }
        }
        return true;
    }

    public static final ResourceLocation COMMAND_ACCESS = id("commandaccess");

    public static boolean isPlayerInGame(Player player) {
        return GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player);
    }

    public static long getTicksFromGameStart() {
        if (SERVER == null) {
            return 0;
        }
        return SREGameTimeComponent.KEY.get(SERVER.overworld()).getTicksFromGameStart();
    }

    public static class SRENetworking {
        public void sendToAllPlayers(CustomPacketPayload packet) {
            if (SERVER != null) {
                for (ServerPlayer player : SERVER.getPlayerList().getPlayers()) {
                    PacketTracker.sendToClient(player, packet);
                }
            }
        }
    }
}
