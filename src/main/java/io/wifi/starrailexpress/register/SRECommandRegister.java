package io.wifi.starrailexpress.register;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.command.*;
import io.wifi.starrailexpress.content.command.argument.GameModeArgumentType;
import io.wifi.starrailexpress.content.command.argument.MapLoadArgumentType;
import io.wifi.starrailexpress.content.command.argument.SkinArgumentType;
import io.wifi.starrailexpress.content.command.argument.TimeOfDayArgumentType;
import io.wifi.starrailexpress.content.vote.command.SREVoteCommand;
import io.wifi.starrailexpress.schedule.ScheduleManager;
import net.exmo.sre.mod_whitelist.server.command.ModWhitelistCommand;
import net.fabricmc.fabric.api.command.v2.ArgumentTypeRegistry;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.synchronization.SingletonArgumentInfo;

/**
 * 命令参数类型与命令注册，从 {@link SRE#onInitialize()} 中按类别剥离归一化而来。
 */
public class SRECommandRegister {

    public static void registerCommandArgumentTypes() {
        ArgumentTypeRegistry.registerArgumentType(SRE.id("timeofday"), TimeOfDayArgumentType.class,
                SingletonArgumentInfo.contextFree(TimeOfDayArgumentType::timeofday));
        ArgumentTypeRegistry.registerArgumentType(SRE.id("gamemode"), GameModeArgumentType.class,
                SingletonArgumentInfo.contextFree(GameModeArgumentType::gameMode));
        ArgumentTypeRegistry.registerArgumentType(SRE.id("skin"), SkinArgumentType.class,
                SingletonArgumentInfo.contextFree(SkinArgumentType::string));
        ArgumentTypeRegistry.registerArgumentType(SRE.id("map_load"), MapLoadArgumentType.class,
                SingletonArgumentInfo.contextFree(MapLoadArgumentType::string));
        io.wifi.starrailexpress.customcontent.CustomContentArgument.register();
    }

    public static void registerCommands() {
        StreamingSpectatorCommand.registerEvents();
        ScheduleManager.registerEvents();
        CommandRegistrationCallback.EVENT.register(((dispatcher, registryAccess, environment) -> {
            org.agmas.noellesroles.game.roles.neutral.chara.CharaCommand.register(dispatcher);
            var prob = net.minecraft.commands.Commands.literal("sre:prob").requires(s -> s.hasPermission(2))
                    .executes(c -> io.wifi.starrailexpress.network.prob.Probability.open(c.getSource().getPlayerOrException(), 0, true));
            var tabs = java.util.List.of("roles", "modifiers", "maps");
            for (String tab : tabs) prob.then(net.minecraft.commands.Commands.literal(tab)
                    .executes(c -> io.wifi.starrailexpress.network.prob.Probability.open(c.getSource().getPlayerOrException(), tabs.indexOf(tab), true)));
            dispatcher.register(prob);
            ServerUtilsCommands.register(dispatcher,registryAccess,environment);
			ModWhitelistCommand.registerGlobal(dispatcher);
            SREHelpCommand.register(dispatcher);
            SREVoteCommand.register(dispatcher, registryAccess);
            NarratorCommand.register(dispatcher, registryAccess);
            GiveRoomKeyCommand.register(dispatcher);
            ListRoleInRoundCommand.register(dispatcher);
            StartCommand.register(dispatcher);
            TutorialCommand.register(dispatcher);
            NonOPKickCommand.register(dispatcher, registryAccess);
            StopCommand.register(dispatcher);
            SetVisualCommand.register(dispatcher);
            ForceTeamCommand.register(dispatcher);
            SetTimerCommand.register(dispatcher);
            SetDeathPenaltyCommand.register(dispatcher);
            MoneyCommand.register(dispatcher);
            CustomReplayEventCommand.register(dispatcher, registryAccess);
            ReplayScreenCommand.register(dispatcher);
            net.exmo.sre.record.MatchRecordCommand.register(dispatcher);
            SetAutoTrainResetCommand.register(dispatcher);
            SetBoundCommand.register(dispatcher);
            AutoStartCommand.register(dispatcher);
            ParticipationCommand.register(dispatcher);
            AutoShutdownWhenNotRunningCommand.register(dispatcher);
            ConfigCommand.register(dispatcher);
            io.wifi.starrailexpress.leaderboard.LeaderboardCommand.register(dispatcher);
            io.wifi.starrailexpress.leaderboard.VerifyCommand.register(dispatcher);
            SwitchMapCommand.register(dispatcher);
            MapManagerCommand.register(dispatcher);
            io.wifi.starrailexpress.mapsystem.MapSystemCommand.register(dispatcher);
            ReloadReadyAreaCommand.register(dispatcher);
            EntityDataCommand.register(dispatcher);
            MoodChangeCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.MapVoteCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.CreateWaypointCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.DeleteWaypointCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.ToggleWaypointsCommand.register(dispatcher);
            AFKCommand.register(dispatcher);
            ShowStatsCommand.register(dispatcher);
            ShowSelectedMapUICommand.register(dispatcher);
            NetworkStatsCommand.register(dispatcher);
            FourthRoomCommand.register(dispatcher);
            ReloadMapConfigCommand.register(dispatcher);
            ProgressionCommand.register(dispatcher);
            io.wifi.starrailexpress.battlepass.command.VoucherCommand.register(dispatcher);
            io.wifi.starrailexpress.battlepass.command.BattlePassAdminCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.MailCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.XiaoNaoBoardCommand.register(dispatcher);
            BackpackCommand.register(dispatcher);
            BackpackGrantCommand.register(dispatcher);
            CardLimitCommand.register(dispatcher);
            AdminManageCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.OfflineCardsCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.RoleRosterCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.RoleRateUpCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.PlushCommand.register(dispatcher);
            PlayerInventoryCommand.register(dispatcher);
            StreamingSpectatorCommand.register(dispatcher);
            ShieldCommand.register(dispatcher);
            StaminaCommand.register(dispatcher);
            SceneCommand.register(dispatcher);
            BreakingAndFakeBlockCommand.register(dispatcher, registryAccess, environment);
            SceneEventCommand.register(dispatcher);
            SceneTaskCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.MinigameTaskCommand.register(dispatcher);
            io.wifi.starrailexpress.cca.network.SkinsNetworkSyncCommand.register(dispatcher);
            io.wifi.starrailexpress.customrole.CustomRoleReloadCommand.register(dispatcher);
            io.wifi.starrailexpress.custommodifier.CustomModifierReloadCommand.register(dispatcher);
            io.wifi.starrailexpress.customitem.CustomItemReloadCommand.register(dispatcher);
            io.wifi.starrailexpress.customblock.CustomBlockReloadCommand.register(dispatcher);
            dispatcher.register(net.minecraft.commands.Commands.literal("sre:reload")
                    .requires(source -> source.hasPermission(3))
                    .executes(io.wifi.starrailexpress.content.command.SREReloadCommand::reloadAll));
            // 自定义内容统一指令：/sre:give、/sre:setblock（参数借原版物品参数解析组件，需要 buildContext）
            io.wifi.starrailexpress.customcontent.CustomContentCommands.register(dispatcher, registryAccess);
            io.wifi.starrailexpress.content.command.GiveMusicBoxCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.GiveCS2BoxCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.MythicAdminCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.GiveCoinCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.GiveShardCommand.register(dispatcher);
            // 称号管理（管理员发放 / 收回 / 列举）
            io.wifi.starrailexpress.content.command.TitleCommand.register(dispatcher);
            // 背饰穿脱管理指令（/sre:back 与 /maid，不写入仓库）
            io.wifi.starrailexpress.content.command.BackAccessoryCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.ScheduleCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.MorphCommand.register(dispatcher);
            io.wifi.starrailexpress.content.command.EntityDisguiseCommand.register(dispatcher, registryAccess);
            // CoinModifier.register(dispatcher, registryAccess);
            net.exmo.sre.nametag.NameTagCommand.register(dispatcher, registryAccess);
            net.exmo.sre.subtitle.SubtitleCommand.register(dispatcher, registryAccess);
            net.exmo.sre.camera.AdvancedCameraCommand.register(dispatcher);
            // 公告发布管理
            io.wifi.starrailexpress.announcement.AnnouncementCommand.register(dispatcher);
            // io.wifi.starrailexpress.contents.command.UnlockAllRolesCommand.register(dispatcher);
        }));
    }
}
