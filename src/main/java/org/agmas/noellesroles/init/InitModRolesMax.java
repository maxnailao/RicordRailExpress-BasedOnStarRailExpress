package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.rateup.RoleRateUpManager;
import io.wifi.starrailexpress.rateup.RoundRateUpPlan;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.SREConfig.AutoPresetInfo;
import io.wifi.starrailexpress.api.EggRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.TouhouRole;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.MapManager;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentManager;
import org.agmas.harpymodloader.modded_murder.ModdedWeights;
import org.agmas.harpymodloader.modifiers.EggModifier;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.harpymodloader.modifiers.TouhouModifier;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.config.NoellesRolesConfig.SpawnInfo;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager.Knight;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;

import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public class InitModRolesMax {
    /**
     * 预备魔女命中魔女监牢时的本局权重下限。中立池里几十个职业的权重都是 1，100 能让它在 3 个中立槽位里
     * 稳定抽出（约九成）：既做到「较高概率」，也保留偶尔没刷出的变化。
     * 这是下限而非硬值：用户在 config/harpymodloader.json 的 roleWeights 里写更高的值会直接生效（见
     * applySpecialMapRoles），不用重新编译。
     */
    private static final float PRE_WITCH_MAP_WEIGHT = 100f;

    public static Random random = new Random();
    public static boolean isEggEnabled = false;
    public static boolean isTouhouEnabled = false;

    public static void autoChangePresent() {
        // 自动切换预设：游戏结束时应用配置的预设，使其在下一局游戏中生效
        io.wifi.starrailexpress.SREConfig sreConfig = io.wifi.starrailexpress.SREConfig.instance();
        if (sreConfig.enableRoundBasedAutoPreset) {
            // 按游戏轮数自动切换预设
            sreConfig.roundBasedCurrentRound++;
            int round = sreConfig.roundBasedCurrentRound;
            int need = 0;
            AutoPresetInfo selectedInfo = null;
            for (AutoPresetInfo info : SREConfig.instance().roundBasedPreset) {
                need += info.advanceCount;
                if (round >= need) {
                    selectedInfo = info;
                    break;
                }
            }
            String nextPreset;
            if (selectedInfo != null) {
                nextPreset = selectedInfo.presetName;
            } else {
                nextPreset = sreConfig.roundBasedPresetAllRoles;
                sreConfig.enableRoundBasedAutoPreset = false;
                SREConfig.HANDLER.save();
                org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.save();
            }
            org.agmas.harpymodloader.config.HarpyModLoaderConfig hml = org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER
                    .instance();
            if (nextPreset == null || nextPreset.isBlank()) {
                // 全部职业启用：清空禁用列表
                hml.getDisabled().clear();
                hml.disabledModifiers.clear();
                sreConfig.enableRoundBasedAutoPreset = false;
                SREConfig.HANDLER.save();
                org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.save();
                SRE.LOGGER.info("[AutoPreset] 第{}局结束，已启用全部职业", round);
            } else {
                boolean applied = org.agmas.noellesroles.commands.PresetCommand.applyPresetByName(nextPreset);
                if (applied) {
                    SRE.LOGGER.info("[AutoPreset] 第{}局结束，已自动应用预设: {}", round, nextPreset);
                } else {
                    SRE.LOGGER.warn("[AutoPreset] 第{}局结束，未找到预设 '{}'，跳过自动切换", round, nextPreset);
                }
            }
            // 保存当前使用预设和已进行轮数到配置
            sreConfig.roundBasedCurrentPreset = (nextPreset != null) ? nextPreset : "";
            io.wifi.starrailexpress.SREConfig.HANDLER.save();
        }
    }

    public static int SPLIT_PERSONALITY_CHANCE = 10; // 10 in 100
    public static int REFUGEE_CHANCE = 10; // 10 in 100
    public static int EGGS_CHANCE = 10;
    public static int TOUHOU_CHANCE = 10;

    public static void registerStatics() {
        Harpymodloader.setRoleMaximum(ModRoles.ROULETTE_DEVIL_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.CHARA.identifier(), 1);
        // ==================== 设置角色数量限制 ====================
        // 某些角色可能需要限制每局游戏中的数量
        // 复仇者每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.AVENGER_ID, 1);

        // 滑头鬼每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.PRANKSTER_ID, 1);

        // 女巫每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.WITCH_ID, 1);

        // 寻血猎犬每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.BLOODHOUND_ID, 1);

        // Hacker role max 1 per game
        Harpymodloader.setRoleMaximum(ModRoles.BLACKKE_ID, 1);

        // 侦搜者每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.ZHENSOUZHE_ID, 1);

        // 不应该刷新
        Harpymodloader.setRoleMaximum(SpecialGameModeRoles.CUSTOM_PENDING, 0);

        // 工程师每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.ENGINEER_ID, 1);
        Harpymodloader.setRoleMaximum(BounsRoles.BASEBALL_PLAYER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.LOCKSMITH_ID, 0);
        // 斗士每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.FIGHTER_ID, 1);

        // 工人每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.WORKER_ID, 1);

        // 小偷每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.THIEF_ID, 1);

        // 秉烛人每局最多 1 个（具体是否出现由动态规则控制）
        Harpymodloader.setRoleMaximum(ModRoles.CANDLE_BEARER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.REASONER_ID, 1);

        // 鹈鹕每局最多 1 个（具体是否出现由动态概率控制）
        Harpymodloader.setRoleMaximum(ModRoles.PELICAN_ID, 1);

        // 探员每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.AGENT_ID, 1);
        // 黑警每局最多 1 个（具体是否出现由动态概率控制）
        Harpymodloader.setRoleMaximum(ModRoles.CORRUPT_COP_ID, 1);

        // 邮差每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.COURIER_ID, 1);

        // 私家侦探每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.AGENT_ID, 1);

        // 运动员每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.ATHLETE_ID, 1);

        // 明星：不单独刷新，只能作为经纪人的关联职业出现（每局由 registerDynamic 决定）
        Harpymodloader.setRoleMaximum(ModRoles.SUPERSTAR_ID, 0);

        // 退伍军人每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.VETERAN_ID, 1);

        // 歌手：不单独刷新，只能作为经纪人的关联职业出现（每局由 registerDynamic 决定）
        Harpymodloader.setRoleMaximum(ModRoles.SINGER_ID, 0);

        // 经纪人每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.JINGJIREN_WOW_ID, 1);

        // 心理学家每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.PSYCHOLOGIST_ID, 1);

        // 咒术师每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.WARLOCK_ID, 1);

        // 嬉命人每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.EMBALMER_ID, 1);

        // 窃皮者每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.SKINCRAWLER_ID, 1);

        // 摄影师每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.PHOTOGRAPHER_ID, 1);

        // 阴谋家每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.CONSPIRATOR_ID, 1);

        // 设陷者每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.TRAPPER_ID, 1);

        // 炸弹客每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.BOMBER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.WATCHER_ID, 1);

        // 跟踪者每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.STALKER_ID, 1);

        // 慕恋者每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.ADMIRER_ID, 1);

        Harpymodloader.setRoleMaximum(ModRoles.POISONER, 1);

        Harpymodloader.setRoleMaximum(ModRoles.ADMIRER_ID, 1);

        // 傀儡师每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.PUPPETEER_ID, 1);

        // 记录员每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.RECORDER_ID, 1);

        // 监察员每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.MONITOR_ID, 1);

        // 故障机器人每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.GLITCH_ROBOT_ID, 1);

        // 年兽每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.NIAN_SHOU_ID, 1);

        // 游侠

        // 猎魔人每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.LIEMOREN_ID, 1);

        // 巡警

        // 特警（默认为0，在动态设置中根据地图判断）

        // 武术教官（默认为0，在动态设置中根据警卫数量判断）

        // 魔术师
        Harpymodloader.setRoleMaximum(ModRoles.MAGICIAN_ID, 1);

        // 迷失杀手 - 由动态概率控制
        Harpymodloader.setRoleMaximum(ModRoles.LOST_KILLER_ID, 0);

        // 强盗
        Harpymodloader.setRoleMaximum(ModRoles.BANDIT_ID, 1);
        // 悍匪
        Harpymodloader.setRoleMaximum(ModRoles.GANGSTERS_ID, 1);
        // 钳工
        Harpymodloader.setRoleMaximum(ModRoles.FITTER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.DIO_ID, 0);

        // 仇杀客 - 仅在12人及以上对局生成
        Harpymodloader.setRoleMaximum(ModRoles.BLOOD_FEUDIST_ID, 1);

        // 钟表匠 - 仅在12人及以上对局生成
        // 注意：具体限制在 InitModRolesMax 中设置

        // 更好的义警 - 仅在12人及以上对局生成，0.5%概率

        // 红海军 - 设置为0（不会自然生成，只能通过远征队修饰符获得）
        Harpymodloader.setRoleMaximum(ModRoles.BETTER_VIGILANTE_ID, 0);

        // 作家 - 默认为0，在 InitModRolesMax 中动态设置（0.5%概率刷新）
        Harpymodloader.setRoleMaximum(BounsRoles.WRITER_ID, 0);

        // 电报员 - 默认为0，在 InitModRolesMax 中动态设置（0.5%概率刷新）
        Harpymodloader.setRoleMaximum(BounsRoles.TELEGRAPHER_ID, 0);

        // NiKo - 彩蛋警方，默认为0，通过彩蛋概率刷新
        Harpymodloader.setRoleMaximum(BounsRoles.NIKOPLAY_ID, 0);

        // 设置角色最大数量
        Harpymodloader.setRoleMaximum(ModRoles.POISONER_ID, 0);
        // 和医生一起生成
        Harpymodloader.setRoleMaximum(ModRoles.DOCTOR_ID, 0);
        Harpymodloader.setRoleMaximum(ModRoles.ATTENDANT_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.CORONER_ID, 1);

        // ── 绑定职业：**全部双向** ──
        //
        // 以前这里只注册了单向（主职业 → 绑定职业），于是"选主职业会带出绑定职业，
        // 但反过来选绑定职业不会带出主职业"。现在统一补上反向，两边任选其一都会把另一个带出来。
        //
        // addOccupationRoleOnce 保证注册幂等；展开时复用组合内已有的职业实例。
        Harpymodloader.addOccupationRole(ModRoles.ENGINEER, ModRoles.LOCKSMITH);
        Harpymodloader.addOccupationRole(ModRoles.LOCKSMITH, ModRoles.ENGINEER);

        Harpymodloader.addOccupationRole(RedHouseRoles.FURANDORU, RedHouseRoles.PACHURI);
        Harpymodloader.addOccupationRole(RedHouseRoles.PACHURI, RedHouseRoles.FURANDORU);

        Harpymodloader.addOccupationRole(ModRoles.MA_CHEN_XU, ModRoles.GUEST_GHOST);
        Harpymodloader.addOccupationRole(ModRoles.GUEST_GHOST, ModRoles.MA_CHEN_XU);

        Harpymodloader.addOccupationRole(ModRoles.GANGSTERS, ModRoles.FITTER);
        Harpymodloader.addOccupationRole(ModRoles.FITTER, ModRoles.GANGSTERS);

        RoleAssignmentManager.addOccupationRole(ModRoles.POISONER, ModRoles.DOCTOR);
        RoleAssignmentManager.addOccupationRole(ModRoles.DOCTOR, ModRoles.POISONER);

        RoleAssignmentManager.addOccupationRole(ModRoles.INFECTED, ModRoles.DOCTOR);
        RoleAssignmentManager.addOccupationRole(ModRoles.DOCTOR, ModRoles.INFECTED);

        RoleAssignmentManager.addOccupationRole(RedHouseRoles.BAKA, ModRoles.EXAMPLER);
        RoleAssignmentManager.addOccupationRole(ModRoles.EXAMPLER, RedHouseRoles.BAKA);

        RoleAssignmentManager.addOccupationRole(ModRoles.DIO, ModRoles.JOJO);
        RoleAssignmentManager.addOccupationRole(ModRoles.JOJO, ModRoles.DIO);

        RoleAssignmentManager.addOccupationRole(ModRoles.WATER_GHOST, ModRoles.DIVER);
        RoleAssignmentManager.addOccupationRole(ModRoles.DIVER, ModRoles.WATER_GHOST);

        // 智力障碍患者与监护人绑定生成
        RoleAssignmentManager.addOccupationRole(ModRoles.ZHIZHANG, ModRoles.GUARDIAN);
        RoleAssignmentManager.addOccupationRole(ModRoles.GUARDIAN, ModRoles.ZHIZHANG);

        // 经纪人与歌手/明星绑定生成（每局只带其中一名或两名，见 registerDynamic）
        RoleAssignmentManager.addOccupationRole(ModRoles.JINGJIREN_WOW, ModRoles.SINGER);
        RoleAssignmentManager.addOccupationRole(ModRoles.SINGER, ModRoles.JINGJIREN_WOW);
        RoleAssignmentManager.addOccupationRole(ModRoles.JINGJIREN_WOW, ModRoles.SUPERSTAR);
        RoleAssignmentManager.addOccupationRole(ModRoles.SUPERSTAR, ModRoles.JINGJIREN_WOW);

        // 影隼 ←→ 领航员
        RoleAssignmentManager.addOccupationRole(ModRoles.SHADOW_FALCON, ModRoles.PILOT);
        RoleAssignmentManager.addOccupationRole(ModRoles.PILOT, ModRoles.SHADOW_FALCON);

        // 追梦人 ←→ 鸽子
        RoleAssignmentManager.addOccupationRole(ModRoles.ZHUIMU, ModRoles.PIGE);
        RoleAssignmentManager.addOccupationRole(ModRoles.PIGE, ModRoles.ZHUIMU);

        // 重刑犯 ←→ 狱警
        RoleAssignmentManager.addOccupationRole(ModRoles.CONVICT, ModRoles.JAILER);
        RoleAssignmentManager.addOccupationRole(ModRoles.JAILER, ModRoles.CONVICT);

        // 预备魔女 ←→ 魔女共犯（同在魔女监牢地图，双向绑定刷新；与重刑犯/狱警同一套机制）
        RoleAssignmentManager.addOccupationRole(ModRoles.PRE_WITCH, ModRoles.WITCH_ACCOMPLICE);
        RoleAssignmentManager.addOccupationRole(ModRoles.WITCH_ACCOMPLICE, ModRoles.PRE_WITCH);

        Harpymodloader.setRoleMaximum(ModRoles.CONDUCTOR_ID, 0);
        Harpymodloader.setRoleMaximum(RedHouseRoles.MAID_SAKUYA, 0);
        Harpymodloader.setRoleMaximum(ModRoles.DIO, 0);
        Harpymodloader.setRoleMaximum(ModRoles.BETTER_VIGILANTE, 0);
        // 智力障碍患者与监护人默认为0
        Harpymodloader.setRoleMaximum(ModRoles.ZHIZHANG_ID, 0);
        Harpymodloader.setRoleMaximum(ModRoles.GUARDIAN_ID, 0);
        Harpymodloader.setRoleMaximum(RedHouseRoles.BAKA, 0);
        Harpymodloader.setRoleMaximum(RedHouseRoles.HOAN_MEIRIN, 0);
        Harpymodloader.setRoleMaximum(RedHouseRoles.PACHURI, 0);
        Harpymodloader.setRoleMaximum(RedHouseRoles.FURANDORU, 0);
        Harpymodloader.setRoleMaximum(RedHouseRoles.REMILIA, 0);
        // 蕾米莉亚的血仆只能由蕾米莉亚击杀玩家转换而来，永不随机刷新
        Harpymodloader.setRoleMaximum(RedHouseRoles.REMILIA_BLOOD_SERVANT, 0);
        Harpymodloader.setRoleMaximum(ModRoles.EXAMPLER, 0);
        Harpymodloader.setRoleMaximum(ModRoles.MANIPULATOR, 0);
        Harpymodloader.setRoleMaximum(ModRoles.EXECUTIONER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.VULTURE_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.JESTER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.MORPHLING_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.SILENCER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.BARTENDER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.NOISEMAKER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.PHANTOM_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.AWESOME_BINGLUS_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.SWAPPER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.VOODOO_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.CORONER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.RECALLER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.BROADCASTER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.GAMBLER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.GLITCH_ROBOT_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.GHOST_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.THIEF_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.MERCENARY_ID, 0);
        Harpymodloader.setRoleMaximum(ModRoles.BANDIT_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.BOMBER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.OLDMAN_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.JOJO_ID, 0);
        Harpymodloader.setRoleMaximum(ModRoles.CHEF_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.FORTUNETELLER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.WIND_YAOSE_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.RESCUER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.FIREFIGHTER_ID, 0);

        // 哑女每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.DUMB_WOMAN_ID, 1);

        Harpymodloader.setRoleMaximum(ModRoles.DIVER_ID, 0);
        Harpymodloader.setRoleMaximum(ModRoles.WATER_GHOST_ID, 0);
        Harpymodloader.setRoleMaximum(ModRoles.SEA_KING_ID, 0);
        // 钓鱼佬默认为0，仅在水图动态启用
        Harpymodloader.setRoleMaximum(ModRoles.THENEWFISHER_ID, 0);
        // 水手默认为0，仅在水图动态启用
        Harpymodloader.setRoleMaximum(ModRoles.THEBOATBOAT_ID, 0);
        // 海盗默认为0，仅在水图动态启用
        Harpymodloader.setRoleMaximum(ModRoles.JIALIEBIADAO_ID, 0);

        // 叛徒设置为0
        Harpymodloader.setRoleMaximum(TraitorAndModifiers.TRAITOR_ID, 0);

        // 飞行员和影隼初始为0
        // （绑定关系已在上面「绑定职业：全部双向」区块统一注册，此处不再重复）

        // 梦魇每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.MENGYAN_ID, 1);

        // 雪怪每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.SNOWGUAI_WOW_ID, 1);
        // 售衣员每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.SHOUYIYUAN_ID, 1);
        // 盲人每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.NIYAJINGSHIBUSHIXIALE_ID, 1);
        // 逃票者每局只能有 1 个
        Harpymodloader.setRoleMaximum(ModRoles.TAOPIAOZHE_ID, 1);

        // 坠木和皮革嘎的默认为0（概率刷新）
        Harpymodloader.setRoleMaximum(ModRoles.ZHUIMU_ID, 0);
        Harpymodloader.setRoleMaximum(ModRoles.PIGE_ID, 0);
        // （坠木 ←→ 皮革嘎的绑定已在上面「绑定职业：全部双向」区块统一注册，此处不再重复）

        // 重刑犯与狱警：默认 0，仅在监狱图由 autoRoleMaxCount 经 getRoundMaxCount 动态启用为 1
        Harpymodloader.setRoleMaximum(ModRoles.CONVICT_ID, 0);
        Harpymodloader.setRoleMaximum(ModRoles.JAILER_ID, 0);
        // （重刑犯 ←→ 狱警 的绑定已在上面统一注册双向，此处不再重复）

        // 预备魔女与魔女：默认 0。预备魔女是特殊地图职业（specialMapRole = WITCH_PRISON），
        // 本局上限由 applySpecialMapRoles 按 witchPrisonRolesMaps 决定（与雪怪 / 木乃伊同一套机制）；
        // 魔女的 getRoundMaxCount 恒为 0（只能由预备魔女转化产生）
        Harpymodloader.setRoleMaximum(ModRoles.PRE_WITCH_ID, 0);
        Harpymodloader.setRoleMaximum(ModRoles.MAJO_ID, 0);
        // 魔女共犯：与预备魔女同图绑定刷新，默认 0；命中魔女监牢地图时由 applySpecialMapRoles 放开为 1
        Harpymodloader.setRoleMaximum(ModRoles.WITCH_ACCOMPLICE_ID, 0);
    }

    public static void registerDynamic() {
        GameInitializeEvent.EVENT.register((serverLevel, gameWorldComponent, players) -> {
            Harpymodloader.clearRoleWeight(ModRoles.XUNDAOZHE_ID);
            Harpymodloader.clearRoleWeight(ModRoles.CORRUPT_COP_ID);
            // 从配置应用角色概率
            applyRoleChanceFromConfig();

            autoChangePresent();

            // 获取当前地图ID
            String currentMap = "unknown";
            if (serverLevel.getServer() != null) {
                var areas = io.wifi.starrailexpress.cca.AreasWorldComponent.KEY.get(serverLevel);
                if (areas != null && areas.mapName != null) {
                    currentMap = areas.mapName;
                }
            }
            Random random = new Random();
            applyManagerArtistBinding(random);
            // 自选卡的一致性复查：玩家选卡之后地图**仍可能被换掉**，
            // 所以在真正开始分配角色之前，用实际地图再核一次。
            // 不满足（人数不够 / 地图不对 / 职业不可选）就撤销占位并把自选卡退回去。
            io.wifi.starrailexpress.progression.SelfSelectValidator.revalidate(
                    serverLevel, currentMap, players);

            NoellesRolesConfig config = NoellesRolesConfig.instance();
            RoleRateUpManager.prepareRound(serverLevel, currentMap, players, config, random);
            autoRoleMaxCount(serverLevel, gameWorldComponent, players);
            Harpymodloader.setRoleMaximum(ModRoles.FIREFIGHTER_ID, 0);
            autoModifierMaxCount(serverLevel, gameWorldComponent, players);

            final int players_count = players.size();
            initModifiersCount(players_count);

            // 彩蛋角色/修饰符数量
            if (players_count >= NoellesRolesConfig.instance().minPlayerForEggRoles
                    && random.nextInt(0, 100) <= EGGS_CHANCE) {
                isEggEnabled = true;
                Harpymodloader.setRoleMaximum(ModRoles.DIO, 1);
                for (var a : TMMRoles.ROLES.values()) {
                    if (a instanceof EggRole) {
                        int max = a.getRoundMaxCount(serverLevel, gameWorldComponent, players, currentMap);
                        if (max >= 0) {
                            Harpymodloader.setRoleMaximum(a, max);
                        }
                    }
                }

                for (var a : HMLModifiers.snapshot()) {
                    if (a instanceof EggModifier) {
                        int max = a.getRoundMaxCount(serverLevel, gameWorldComponent, players, currentMap);
                        if (max >= 0) {
                            Harpymodloader.MODIFIER_MAX.put(a.identifier(), max);
                        }
                    }
                }
            } else {
                Harpymodloader.setRoleMaximum(ModRoles.DIO, 0);
                isEggEnabled = false;

                for (var a : HMLModifiers.snapshot()) {
                    if (a instanceof EggModifier) {
                        Harpymodloader.MODIFIER_MAX.put(a.identifier(), 0);
                    }
                }
                for (var a : TMMRoles.ROLES.values()) {
                    if (a instanceof EggRole) {
                        Harpymodloader.setRoleMaximum(a, 0);
                    }
                }
            }

            // 获取地图是否可跳跃
            boolean canJumpMap = false;
            var areas = io.wifi.starrailexpress.cca.AreasWorldComponent.KEY.get(serverLevel);
            if (areas != null && areas.areasSettings != null) {
                canJumpMap = areas.areasSettings.canJump;
            }
            {
                // 杀手中立（只处理没有配置的职业：无概率 且 无显式 setMax）
                var neutralRoles = new ArrayList<SRERole>(TMMRoles.ROLES.values());
                neutralRoles.removeIf((r) -> {
                    if (r.isNeutrals() && r.isNeutralForKiller() && (r.spawnInfo.enableChance < 0)
                            && r.defaultMaxCount <= 0)
                        return false;
                    return true;
                });
                Collections.shuffle(neutralRoles);
                for (var r : neutralRoles) {
                    Harpymodloader.setRoleMaximum(r, 0);
                }
                int neutralForKillers = 0;
                neutralForKillers = players_count / 6;
                // 减去已有配置的职业数，避免超额分配
                neutralForKillers -= (int) TMMRoles.ROLES.values().stream()
                        .filter(r -> r.isNeutrals() && r.isNeutralForKiller()
                                && (r.spawnInfo.enableChance >= 0 || r.defaultMaxCount > 0))
                        .count();
                neutralForKillers = Math.max(0, neutralForKillers);
                for (int i = 0; i < neutralForKillers && i < neutralRoles.size(); i++) {
                    Harpymodloader.setRoleMaximum(neutralRoles.get(i), 1);
                }
            }
            // 动态大小

            // 东方角色/修饰符数量
            if (players_count >= config.minPlayerForTouhouRoles && random.nextInt(0, 100) < TOUHOU_CHANCE) {
                isTouhouEnabled = true;
                for (var a : TMMRoles.ROLES.values()) {
                    if (a instanceof TouhouRole) {
                        int max = a.getRoundMaxCount(serverLevel, gameWorldComponent, players, currentMap);
                        if (max >= 0) {
                            Harpymodloader.setRoleMaximum(a, max);
                        }
                    }
                }
                for (var a : HMLModifiers.snapshot()) {
                    if (a instanceof TouhouModifier) {
                        int max = a.getRoundMaxCount(serverLevel, gameWorldComponent, players, currentMap);
                        if (max >= 0) {
                            Harpymodloader.MODIFIER_MAX.put(a.identifier(), max);
                        }
                    }
                }
                if (Harpymodloader.ROLE_MAX.getOrDefault(ModRoles.DIO, 0) > 0) {
                    Harpymodloader.setRoleMaximum(RedHouseRoles.MAID_SAKUYA, 1);
                }
                Harpymodloader.setRoleMaximum(RedHouseRoles.BAKA_ID, 1);
                Harpymodloader.setRoleMaximum(RedHouseRoles.PACHURI, 1);
                Harpymodloader.setRoleMaximum(RedHouseRoles.REMILIA, 1);
                Harpymodloader.setRoleMaximum(RedHouseRoles.FURANDORU, 1);
                if (canJumpMap) {
                    Harpymodloader.setRoleMaximum(RedHouseRoles.HOAN_MEIRIN, 1);
                } else {
                    Harpymodloader.setRoleMaximum(RedHouseRoles.HOAN_MEIRIN, 0);
                }
            } else {
                isTouhouEnabled = false;
                for (var a : TMMRoles.ROLES.values()) {
                    if (a instanceof TouhouRole) {
                        Harpymodloader.setRoleMaximum(a, 0);
                    }
                }
                for (var a : HMLModifiers.snapshot()) {
                    if (a instanceof TouhouModifier) {
                        Harpymodloader.setModifierMaximum(a, 0);
                    }
                }
            }

            applySpecialMapRoles(currentMap, config);
            applySpecialVigilanteRoles(players_count, config, random, currentMap);
            // 必须在 applySpecialMapRoles 之后，本局上限此时才是最终值
            logPreWitchSpawnCheck(serverLevel, currentMap, players_count);

            // 智力障碍患者与监护人：按概率成对刷新。
            // 监护人恒为 0，只能由智力障碍患者的关联职业展开自动补齐，因此不会出现"只有监护人没有患者"的情况。
            if (players_count >= config.minPlayerForZhizhang
                    && (RoundRateUpPlan.isRoleTriggered(ModRoles.ZHIZHANG)
                            || random.nextInt(0, 100) < config.chanceOfZhizhang)) {
                Harpymodloader.setRoleMaximum(ModRoles.ZHIZHANG_ID, 1);
            } else {
                Harpymodloader.setRoleMaximum(ModRoles.ZHIZHANG_ID, 0);
            }
            Harpymodloader.setRoleMaximum(ModRoles.GUARDIAN_ID, 0);

            // 坠木和皮革嘎的：每把概率刷新，不占用中立位
            if (players_count >= 8 && (RoundRateUpPlan.isRoleTriggered(ModRoles.ZHUIMU)
                    || RoundRateUpPlan.isRoleTriggered(ModRoles.PIGE) || random.nextInt(0, 100) < 5)) {
                Harpymodloader.setRoleMaximum(ModRoles.ZHUIMU_ID, 1);
                Harpymodloader.setRoleMaximum(ModRoles.PIGE_ID, 1);
            } else {
                Harpymodloader.setRoleMaximum(ModRoles.ZHUIMU_ID, 0);
                Harpymodloader.setRoleMaximum(ModRoles.PIGE_ID, 0);
            }

            applyTriggeredSpecialPools(serverLevel, gameWorldComponent, players, currentMap, config);
            Harpymodloader.setRoleMaximum(ModRoles.SINGER_ID, 0);
            Harpymodloader.setRoleMaximum(ModRoles.SUPERSTAR_ID, 0);
            for (SRERole host : List.of(ModRoles.XUNDAOZHE, ModRoles.CORRUPT_COP)) {
                Knight seal = host == ModRoles.XUNDAOZHE ? Knight.SOUL : Knight.JUDGEMENT;
                if (!ApocalypseManager.isActiveActHost(serverLevel, host)
                        || ApocalypseChronicleSavedData.get(serverLevel).inscription(seal) != null
                        || SREDisableManager.isRoleDisabled(host) || host.spawnInfo.enableChance == 0
                        || host.spawnInfo.maxSpawn == 0) continue;
                int maximum = Harpymodloader.ROLE_MAX.getOrDefault(host.identifier(), 1);
                if (maximum <= 0 || gameWorldComponent.getRoles().values().stream().filter(host::equals).count() >= maximum) continue;
                float base = HarpyModLoaderConfig.HANDLER.instance().useCustomRoleWeights
                        ? ModdedWeights.getRoleWeight(host) : 1F;
                float boost = ApocalypseManager.config().act2HostWeightBoost;
                if (base > 0 && boost > 1) Harpymodloader.setRoleWeight(host, base * boost);
            }
            RoleRateUpManager.broadcastRoundAnnouncement(serverLevel, players);
            SRE.LOGGER.info("[wanghun] 参与人数={} 最低人数={} 中立名额={} 启用概率={}/10000 本局上限={} 禁用={}",
                    players.size(), ModRoles.WANGHUN.spawnInfo.minEnabledPlayer,
                    RoleCountManager.getNeutralCount(players.size()), ModRoles.WANGHUN.spawnInfo.enableChance,
                    Harpymodloader.ROLE_MAX.getOrDefault(ModRoles.WANGHUN_ID, 0),
                    SREDisableManager.isRoleDisabled(ModRoles.WANGHUN));
        });
    }

    /**
     * 经纪人绑定刷新歌手/明星：经纪人刷新时至少带一名歌手或明星，两者可以同时出现，也可以只出现一个。
     * 歌手与明星不再单独进入角色池，只能作为经纪人的关联职业展开产生。
     *
     * <p>这里是本局的临时分配关系：每局先解除上一局留下的绑定，再按掷骰结果重新绑定。
     * 职业介绍里展示的关联职业由 addBothRelatedRole 单独维护，不随本局掷骰结果漂移。
     */
    private static void applyManagerArtistBinding(Random random) {
        boolean forcedSinger = Harpymodloader.FORCED_MODDED_ROLE_FLIP.containsValue(ModRoles.SINGER)
                || io.wifi.starrailexpress.progression.PendingRoleCards.hasPendingCivilianChoice(ModRoles.SINGER);
        boolean forcedStar = Harpymodloader.FORCED_MODDED_ROLE_FLIP.containsValue(ModRoles.SUPERSTAR)
                || io.wifi.starrailexpress.progression.PendingRoleCards.hasPendingCivilianChoice(ModRoles.SUPERSTAR);
        boolean singerEnabled = !SREDisableManager.isRoleDisabled(ModRoles.SINGER);
        boolean starEnabled = !SREDisableManager.isRoleDisabled(ModRoles.SUPERSTAR);
        boolean withSinger = singerEnabled && (forcedSinger || random.nextBoolean());
        boolean withStar = starEnabled && (forcedStar || random.nextBoolean());
        if (!withSinger && !withStar) {
            // 两者都禁用时仍保留必需绑定，让整组资格检查拒绝经纪人单独刷新。
            withSinger = singerEnabled;
            withStar = !singerEnabled;
        }

        // 先解除上一局留下的绑定，再按本局结果重新绑定
        //
        // ★ 现在绑定是**双向**的，所以两个方向都要清：
        //   removeOccupationRole 是"对称清理"（它同时会摘掉对方的 occupationRoles），
        //   但只调用 JINGJIREN_WOW.removeOccupationRole(...) 的话，
        //   SINGER/SUPERSTAR 身上指向 JINGJIREN_WOW 的那条**不会被清掉**，会跨局残留累积。
        ModRoles.JINGJIREN_WOW.removeOccupationRole(ModRoles.SINGER, ModRoles.SUPERSTAR);
        ModRoles.SINGER.removeOccupationRole(ModRoles.JINGJIREN_WOW);
        ModRoles.SUPERSTAR.removeOccupationRole(ModRoles.JINGJIREN_WOW);
        if (withSinger) {
            RoleAssignmentManager.addOccupationRole(ModRoles.JINGJIREN_WOW, ModRoles.SINGER);
            RoleAssignmentManager.addOccupationRole(ModRoles.SINGER, ModRoles.JINGJIREN_WOW);
        }
        if (withStar) {
            RoleAssignmentManager.addOccupationRole(ModRoles.JINGJIREN_WOW, ModRoles.SUPERSTAR);
            RoleAssignmentManager.addOccupationRole(ModRoles.SUPERSTAR, ModRoles.JINGJIREN_WOW);
        }
        // 职业介绍中的互相展示始终保留，不受本局绑定结果影响
        ModRoles.JINGJIREN_WOW.addBothRelatedRole(ModRoles.SINGER, ModRoles.SUPERSTAR);
    }

    /**
     * 某个地图类型的名单为空时给出告警：空名单 = 不限地图，
     * 该类型的特殊地图职业会在**所有地图**刷新（自选同理）。
     *
     * @param mapRoleType 该名单对应的地图类型
     * @param listName    配置键名，便于用户直接去改
     */
    private static void warnIfMapListEmpty(NoellesRolesConfig config, List<String> list,
            SRERole.SpecialMapRoleMap mapRoleType, String listName) {
        if (list != null && !list.isEmpty()) {
            return;
        }
        // 只有确实存在这类职业时才值得告警
        List<String> affected = new ArrayList<>();
        for (var role : TMMRoles.ROLES.values()) {
            if (role.getSpecialMapRole() == mapRoleType) {
                affected.add(role.identifier().getPath());
            }
        }
        if (affected.isEmpty()) {
            return;
        }
        SRE.LOGGER.warn("[SpecialMap] config 里的 {} 是空的 —— 空名单表示**不限地图**，"
                        + "以下职业会在任何地图刷新/可自选：{}。想限制请填入地图名（如 [\"xueyuan_1\"]）。",
                listName, affected);
    }

    private static void applySpecialMapRoles(String currentMap, NoellesRolesConfig config) {
        // 空的地图名单等价于"不限地图"（见 NoellesRolesConfig.matchesMapList），
        // 特殊地图职业会因此在**任何地图**都刷新/可自选。这几乎总是配置漏填，
        // 所以在日志里明确点出来，省得再去猜"为什么雪原猎手在监狱图也能选"。
        warnIfMapListEmpty(config, config.snowRolesMaps, SRERole.SpecialMapRoleMap.SNOW, "snowRolesMaps");
        warnIfMapListEmpty(config, config.prisonRolesMaps, SRERole.SpecialMapRoleMap.PRISON, "prisonRolesMaps");
        warnIfMapListEmpty(config, config.witchPrisonRolesMaps, SRERole.SpecialMapRoleMap.WITCH_PRISON,
                "witchPrisonRolesMaps");
        warnIfMapListEmpty(config, config.trapRolesMaps, SRERole.SpecialMapRoleMap.TRAP, "trapRolesMaps");
        warnIfMapListEmpty(config, config.desertRolesMaps, SRERole.SpecialMapRoleMap.DESERT, "desertRolesMaps");
        warnIfMapListEmpty(config, config.underwaterRolesMaps, SRERole.SpecialMapRoleMap.UNDERWATER,
                "underwaterRolesMaps");
        warnIfMapListEmpty(config, config.airRolesMaps, SRERole.SpecialMapRoleMap.FLY, "airRolesMaps");

        for (var role : TMMRoles.ROLES.values()) {
            if (!role.isSpecialMapRole()) {
                continue;
            }
            boolean mapMatched = isSpecialMapRoleEnabled(role, currentMap, config);
            if (mapMatched) {
                Harpymodloader.setRoleMaximum(role, Math.max(0, role.spawnInfo.maxSpawn));
            } else {
                Harpymodloader.setRoleMaximum(role, 0);
            }
            // 预备魔女是魔女监牢的招牌角色，只把本局上限设成 1 并不够：它还要和几十个中立职业按权重抢
            // 中立槽位，权重 10 时每局出场率只有三成左右。命中地图时把本局权重拉高，未命中则清掉，
            // 避免跨局残留（ROLE_WEIGHT 影响的是出场率，ROLE_MAX 才是本局上限）。
            if (role == ModRoles.PRE_WITCH) {
                if (mapMatched) {
                    // 取下限：用户把 config/harpymodloader.json 的 roleWeights 调得更高时听用户的
                    float configuredWeight = HarpyModLoaderConfig.HANDLER.instance().useCustomRoleWeights
                            ? ModdedWeights.getRoleWeight(role)
                            : 1f;
                    Harpymodloader.setRoleWeight(role, Math.max(PRE_WITCH_MAP_WEIGHT, configuredWeight));
                } else {
                    Harpymodloader.clearRoleWeight(role.identifier());
                }
            }
        }
    }

    public static boolean isPureCompanionRole(SRERole role) {
        return role == ModRoles.GUARDIAN || role == ModRoles.SINGER || role == ModRoles.SUPERSTAR
                || role == ModRoles.LOCKSMITH || role == ModRoles.GUEST_GHOST || role == ModRoles.FIREFIGHTER
                || role == ModRoles.DOCTOR || role == ModRoles.EXAMPLER;
    }

    private static void applyTriggeredSpecialPools(ServerLevel level, SREGameWorldComponent game,
            List<ServerPlayer> players, String map, NoellesRolesConfig config) {
        int count = players.size();
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (!RoundRateUpPlan.isRoleTriggered(role) || isPureCompanionRole(role)
                    || role.isSpecialVigilante() || !isSpecialMapRoleEnabled(role, map, config)) {
                continue;
            }
            boolean egg = role instanceof EggRole && !isEggEnabled && count >= config.minPlayerForEggRoles;
            boolean touhou = role instanceof TouhouRole && !isTouhouEnabled
                    && count >= config.minPlayerForTouhouRoles;
            if (role == ModRoles.DIO || role == RedHouseRoles.MAID_SAKUYA) {
                Harpymodloader.setRoleMaximum(role, 1);
            } else if (egg || touhou) {
                int maximum = role.getRoundMaxCount(level, game, players, map);
                if (maximum > 0) {
                    Harpymodloader.setRoleMaximum(role, maximum);
                }
            }
        }
        for (SREModifier modifier : HMLModifiers.snapshot()) {
            if (!RoundRateUpPlan.isModifierTriggered(modifier)) {
                continue;
            }
            boolean egg = modifier instanceof EggModifier && !isEggEnabled && count >= config.minPlayerForEggRoles;
            boolean touhou = modifier instanceof TouhouModifier && !isTouhouEnabled
                    && count >= config.minPlayerForTouhouRoles;
            if (egg || touhou) {
                int maximum = modifier.getRoundMaxCount(level, game, players, map);
                if (maximum > 0 || maximum == -2) {
                    Harpymodloader.setModifierMaximum(modifier, maximum);
                }
            }
        }
    }

    private static void applySpecialVigilanteRoles(int playersCount, NoellesRolesConfig config, Random random,
            String currentMap) {
        int limit = getSpecialVigilanteLimit(playersCount, config);
        ArrayList<SRERole> specialVigilantes = new ArrayList<>();
        for (var role : TMMRoles.ROLES.values()) {
            if (role.isSpecialVigilante()) {
                specialVigilantes.add(role);
                Harpymodloader.setRoleMaximum(role, 0);
            }
        }
        if (limit <= 0) {
            return;
        }
        // 扣除已通过自选卡（及其绑定同伴）占用的特殊警长名额，防止自选 + 随机突破本局特殊警长总数上限
        List<SRERole> forcedRequired = RoleAssignmentManager
                .getRequiredRoles(new ArrayList<>(Harpymodloader.FORCED_MODDED_ROLE_FLIP.values()));
        int forcedSpecialCount = 0;
        for (SRERole forced : forcedRequired) {
            if (forced != null && forced.isSpecialVigilante()) {
                forcedSpecialCount++;
            }
        }
        limit = Math.max(0, limit - forcedSpecialCount);
        if (limit <= 0) {
            return;
        }

        ArrayList<SRERole> selected = new ArrayList<>();
        for (var role : specialVigilantes) {
            if (SREDisableManager.isRoleDisabled(role) || !isSpecialMapRoleEnabled(role, currentMap, config)) {
                continue;
            }
            int chance = role.spawnInfo.enableChance >= 0 ? role.spawnInfo.enableChance : role.defaultEnableChance;
            boolean up = RoundRateUpPlan.isRoleTriggered(role);
            if (up || (chance >= 0 && random.nextInt(0, 10000) < chance)) {
                selected.add(role);
                if (!up && role.canRefreshableSpecialVigilante()) {
                    int secondChance = role.getRefreshableSpecialVigilanteChance();
                    if (secondChance >= 0 && random.nextInt(0, 10000) < secondChance) {
                        selected.add(role);
                    }
                }
            }
        }

        Collections.shuffle(selected, random);
        selected.sort(java.util.Comparator.comparingInt(RoundRateUpPlan::getTriggeredRoleRate).reversed());
        for (var role : selected.subList(0, Math.min(limit, selected.size()))) {
            Harpymodloader.setRoleMaximum(role, Harpymodloader.ROLE_MAX.getOrDefault(role.identifier(), 0) + 1);
        }
    }

    public static int getSpecialVigilanteLimit(int playersCount, NoellesRolesConfig config) {
        if (playersCount >= config.minPlayerForSpecialPolice5) {
            return 5;
        }
        if (playersCount >= config.minPlayerForSpecialPolice4) {
            return 4;
        }
        if (playersCount >= config.minPlayerForSpecialPolice3) {
            return 3;
        }
        if (playersCount >= config.minPlayerForSpecialPolice2) {
            return 2;
        }
        if (playersCount >= config.minPlayerForSpecialPolice1) {
            return 1;
        }
        return 0;
    }

    /**
     * 该特殊地图职业在当前地图上是否启用。
     *
     * <p>公开出来是为了让自选职业卡也能用同一套判断 —— 避免"自然刷新被地图挡住、
     * 自选却能选"的口径不一致。
     */
    public static boolean isSpecialMapRoleEnabled(SRERole role, String currentMap, NoellesRolesConfig config) {
        return switch (role.getSpecialMapRole()) {
            case ALL -> true;
            case QIYUCUN -> NoellesRolesConfig.matchesMapList(config.maChenXuMaps, currentMap);
            case BIGMAP -> NoellesRolesConfig.matchesMapList(config.swastMaps, currentMap);
            case UNDERWATER -> NoellesRolesConfig.matchesMapList(config.underwaterRolesMaps, currentMap);
            case FLY -> NoellesRolesConfig.matchesMapList(config.airRolesMaps, currentMap);
            case TRAP -> NoellesRolesConfig.matchesMapList(config.trapRolesMaps, currentMap);
            case SNOW -> NoellesRolesConfig.matchesMapList(config.snowRolesMaps, currentMap);
            case DESERT -> NoellesRolesConfig.matchesMapList(config.desertRolesMaps, currentMap);
            case WITCH_PRISON -> NoellesRolesConfig.matchesMapList(config.witchPrisonRolesMaps, currentMap);
            case PRISON -> NoellesRolesConfig.matchesMapList(config.prisonRolesMaps, currentMap);
        };
    }

    /**
     * 把"预备魔女能不能自然刷新"的前提直接写进日志，省掉反复猜配置：
     * 当前地图是否在 witchPrisonRolesMaps 里、配置的地图名在本世界 train_maps 里是否真的存在、
     * 玩家数是否过 neutralMinPlayerCount 门槛（决定中立槽位）、以及本局最终算出的角色上限。
     * 任一条件不满足，这局就不会自然刷新预备魔女。
     */
    private static void logPreWitchSpawnCheck(ServerLevel serverLevel, String currentMap, int playersCount) {
        NoellesRolesConfig config = NoellesRolesConfig.instance();
        List<String> configuredMaps = config.witchPrisonRolesMaps;
        boolean mapMatched = NoellesRolesConfig.matchesMapList(configuredMaps, currentMap);
        int neutralSlots = RoleCountManager.getNeutralCount(playersCount);
        SRE.LOGGER.info(
                "[pre_witch] 地图={} 配置地图={} 命中={} 玩家数={} 中立槽位={} 本局上限={} 本局权重={} 开局概率={} 配置上限={}",
                currentMap, configuredMaps, mapMatched, playersCount, neutralSlots,
                Harpymodloader.ROLE_MAX.getOrDefault(ModRoles.PRE_WITCH_ID, 0),
                Harpymodloader.ROLE_WEIGHT.getOrDefault(ModRoles.PRE_WITCH_ID, 0f),
                ModRoles.PRE_WITCH.spawnInfo.enableChance, ModRoles.PRE_WITCH.spawnInfo.maxSpawn);
        if (!mapMatched) {
            SRE.LOGGER.warn(
                    "[pre_witch] 地图 {} 不在 witchPrisonRolesMaps {} 中，本局不刷新预备魔女（列表留空表示不限制地图）",
                    currentMap, configuredMaps);
            if (!configuredMaps.isEmpty()) {
                List<String> availableMaps = MapManager.getAvailableMaps(serverLevel);
                List<String> missing = new ArrayList<>();
                for (String configured : configuredMaps) {
                    // 复用同一套比对：以本世界真实地图名列表作为白名单去查配置的每一个名字
                    if (!NoellesRolesConfig.matchesMapList(availableMaps, configured)) {
                        missing.add(configured);
                    }
                }
                if (missing.isEmpty()) {
                    SRE.LOGGER.warn("[pre_witch] 配置的地图名在本世界 train_maps 里都存在（本世界共 {} 张地图），只是本局没抽到它们",
                            availableMaps.size());
                } else {
                    SRE.LOGGER.warn("[pre_witch] 配置的地图名 {} 在本世界 train_maps 里不存在，任何一局都不会命中；本世界实际地图：{}",
                            missing, availableMaps);
                }
            }
        } else if (neutralSlots <= 0) {
            SRE.LOGGER.warn(
                    "[pre_witch] 中立槽位为 0（参与人数={}，harpymodloader.json 的 neutralMinPlayerCount={}，也请检查强制中立名额），本局任何中立职业都不会刷新",
                    playersCount, HarpyModLoaderConfig.HANDLER.instance().neutralMinPlayerCount);
        }
    }

    private static void autoRoleMaxCount(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        var areacca = AreasWorldComponent.KEY.get(serverLevel);
        var mapName = areacca.mapName;
        for (var entry : TMMRoles.ROLES.entrySet()) {
            if (entry.getValue() instanceof TouhouRole)
                continue;
            if (entry.getValue() instanceof EggRole)
                continue;
            ResourceLocation name = entry.getKey();
            SRERole role = entry.getValue();
            int count = role.getRoundMaxCount(serverLevel, gameWorldComponent, players, mapName);
            if (count >= 0) {
                Harpymodloader.setRoleMaximum(name, count);
            }
        }
    }

    private static void autoModifierMaxCount(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        var areacca = AreasWorldComponent.KEY.get(serverLevel);
        var mapName = areacca.mapName;
        for (SREModifier modifier : HMLModifiers.snapshot()) {
            if (modifier instanceof TouhouModifier)
                continue;
            if (modifier instanceof EggModifier)
                continue;
            int count = modifier.getRoundMaxCount(serverLevel, gameWorldComponent, players, mapName);
            if (count >= 0 || count == -2) {
                Harpymodloader.MODIFIER_MAX.put(modifier.identifier(), count);
            }
        }
    }

    /**
     * 从配置应用角色概率设置
     */
    public static void applyRoleChanceFromConfig() {
        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();

        for (var entry : HMLModifiers.snapshot()) {
            SpawnInfo spinfo = config.modifierDetails.getSpawnInfo(entry);
            if (spinfo != null && entry.canSetSpawnInfoInConfig())
                entry.setSpawnInfo(spinfo);
        }
        for (var entry : TMMRoles.ROLES.entrySet()) {
            SpawnInfo spinfo = config.roleDetails.getSpawnInfo(entry.getValue());
            if (spinfo != null && entry.getValue().canSetSpawnInfoInConfig())
                entry.getValue().setSpawnInfo(spinfo);
        }

        // 对没有 enableChance 的杀手方中立职业，默认 max=1、概率 75%
        for (var entry : TMMRoles.ROLES.entrySet()) {
            var role = entry.getValue();
            if (role.spawnInfo.enableChance < 0 && role.isNeutralForKiller()) {
                role.setDefaultMax(1);
                role.spawnInfo.enableChance = 7500;
            }
        }
    }

    private static void setRandomModifierLimit(SREModifier modifier, int maximum) {
        Harpymodloader.setModifierMaximum(modifier,
                RoundRateUpPlan.isModifierTriggered(modifier) ? Math.max(1, maximum) : maximum);
    }

    public static void initModifiersCount(int players) {
        Random random = new Random();
        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
        // LOVERS
        EGGS_CHANCE = config.chanceOfEggRoles;
        if (EGGS_CHANCE < 0) {
            EGGS_CHANCE = 0;
        }
        TOUHOU_CHANCE = config.chanceOfTouhouRoles;

        /// TINY
        setRandomModifierLimit(SEModifiers.TINY, players / random.nextInt(4, 18));

        /// TALL
        setRandomModifierLimit(SEModifiers.TALL, players / random.nextInt(4, 18));

        /// FEATHER
        setRandomModifierLimit(SEModifiers.FEATHER, players / random.nextInt(8, 32));

        /// TASKMASTER
        if (RoundRateUpPlan.isModifierTriggered(SEModifiers.TASKMASTER)
                || random.nextInt(0, 100) < config.chanceOfTaskmaster) {
            setRandomModifierLimit(SEModifiers.TASKMASTER, players / random.nextInt(8, 24));
        } else {
            Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("taskmaster"), 0);
        }

        /// SECRETIVE
        if (players >= config.minPlayerForSecretive && (RoundRateUpPlan.isModifierTriggered(SEModifiers.SECRETIVE)
                || random.nextInt(0, 100) < config.chanceOfSecretive)) {
            setRandomModifierLimit(SEModifiers.SECRETIVE, players / random.nextInt(8, 24));
        } else {
            Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("secretive"), 0);
        }

        /// SPLIT_PERSONALITY
        if (Harpymodloader.MODIFIER_MAX.getOrDefault(SEModifiers.SPLIT_PERSONALITY.identifier(), 0) > 0) {
        } else {
            if (players >= config.minPlayerForLovers
                    && (RoundRateUpPlan.isModifierTriggered(SEModifiers.LOVERS)
                            || random.nextInt(0, 100) <= config.chanceOfModifierLovers)) {
                StupidExpress.LOGGER.info("Modifier [Lovers] enabled in this round!");
                Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("lovers"), 1);
            } else {
                Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("lovers"), 0);
            }
        }
    }
}
