package org.agmas.noellesroles.role;

import org.agmas.noellesroles.game.roles.innocence.steve.SteveRole;
import org.agmas.noellesroles.game.roles.killer.miejianguo.MieRole;
import org.agmas.noellesroles.game.roles.innocence.lvguifen.GiantRole;
import org.agmas.noellesroles.game.roles.innocence.gangtiedan.ArmorRoleData;
import org.agmas.noellesroles.game.roles.innocence.dagou.DogRole;
import org.agmas.noellesroles.game.roles.innocence.xiaohuanxiong.RaccoonRole;
import org.agmas.noellesroles.game.roles.innocence.qiyidazhuan.PortalRoleData;
import org.agmas.noellesroles.game.roles.innocence.zapi.ZapiRole;
import org.agmas.noellesroles.game.roles.innocence.gunmugunmu.GunmuRoleData;
import com.mojang.serialization.Codec;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.*;
import org.agmas.noellesroles.game.roles.innocence.penguin.PenguinRole;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.role_data.innocence.HeadpatLoverRoleData;
import org.agmas.noellesroles.role_data.killer.MaChenXuRoleData;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostRole;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRole;
import org.agmas.noellesroles.component.FoodDrinkGlowComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.coward.CowardRoleData;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.content.item.StalkerKnifeItem;
import org.agmas.noellesroles.game.roles.innocence.adventurer.AdventurerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.adventurer.AdventurerRole;
import org.agmas.noellesroles.game.roles.innocence.alchemist.AlchemistPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.witch.WitchPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.avenger.AvengerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.boxer.BoxerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.broadcaster.BroadcasterPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.cake_maker.CakeMakerRole;
import org.agmas.noellesroles.game.roles.innocence.detective.AgentPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.driver.DiverPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.fool.FoolPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.glitch_robot.GlitchRobotPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.great_detective.GreatDetectiveRole;
import org.agmas.noellesroles.game.roles.innocence.locksmith_inspiration.LocksmithInspirationComponent;
import org.agmas.noellesroles.game.roles.innocence.monitor.MonitorPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.mortician.MorticianRole;
import org.agmas.noellesroles.game.roles.killer.ghoul.GhoulRole;
import org.agmas.noellesroles.game.roles.innocence.painter.PainterPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.photographer.PhotographerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.psychologist.PsychologistPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.recaller.RecallerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.salted_fish.SaltedFishPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.skeleton.SkeletonRole;
import org.agmas.noellesroles.game.roles.innocence.mage.MageRole;
import org.agmas.noellesroles.game.roles.innocence.jingjiren_wow.JingjirenWowPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.kalabiqiumiao.KalabiqiumiaoPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.duomaomao_meimeihide.DuomaomaoMeimeiHidePlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.super_star.SuperStarPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.niyanjingshibushixiale.NiyajingshiPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.pathfinder.PathfinderPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.weixiugong.WeixiugongPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.bomber.BomberPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.conspirator.ConspiratorPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorRole;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.ninja.NinjaRole;
import org.agmas.noellesroles.game.roles.killer.nostalgist.NostalgistRole;
import org.agmas.noellesroles.game.roles.killer.spellbreaker.SpellbreakerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.undead_lord.UndeadLordRole;
import org.agmas.noellesroles.game.roles.killer.watcher.WatcherRole;
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinRole;
import org.agmas.noellesroles.game.roles.neutral.admirer.AdmirerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.candlebearer.CandleBearerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.dual_gunner.DualGunnerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.chef.ChefRole;
import org.agmas.noellesroles.game.roles.neutral.doomedsinner.DoomedSinnerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.gambler.GamblerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.gambler.GamblerRole;
import org.agmas.noellesroles.game.roles.neutral.jester.JesterHandler;
import org.agmas.noellesroles.game.roles.neutral.mercenary.MercenaryPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaRole;
import org.agmas.noellesroles.game.roles.neutral.nian_shou.NianShouPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.nian_shou.NianShouRole;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.recorder.RecorderPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.thief.ThiefPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.thousand_faces.ThousandFacesPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.vulture.VulturePlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.yandere.YanderePlayerComponent;
import org.agmas.noellesroles.role_data.neutral.ReasonerRoleData;
import org.agmas.noellesroles.game.roles.special.better_vigilante.BetterVigilantePlayerComponent;
import org.agmas.noellesroles.game.roles.vigilante.patroller.PatrollerPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.RandomColorUtil;
import org.jetbrains.annotations.Nullable;

import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.constants.SERoles;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * 角色定义类
 *
 * 在这里定义所有自定义角色
 *
 * ==================== 角色参数说明 ====================
 *
 * Role 构造函数参数：
 * 1. identifier - 角色唯一标识符 (Identifier)
 * 2. color - 角色颜色 (int RGB)，用于 UI 显示
 * 3. isInnocent - 是否为无辜者阵营 (boolean)
 * true = 乘客阵营（需要完成任务，被杀手视为目标）
 * false = 非乘客阵营
 * 4. canUseKiller - 是否可以使用杀手功能 (boolean)
 * true = 可以使用刀、地道、杀手聊天、杀手商店
 * false = 不能使用杀手功能
 * 5. moodType - 心情类型 (Role.MoodType)
 * REAL = 真实心情（乘客用）
 * FAKE = 假心情（杀手用，不会真正疯狂）
 * 6. maxSprintTime - 最大冲刺时间 (int)
 * 使用 TMMRoles.CIVILIAN.getMaxSprintTime() 获取默认值
 * Integer.MAX_VALUE = 无限冲刺
 * 7. hideOnScoreboard - 是否在计分板上隐藏 (boolean)
 * true = 隐藏（杀手/中立通常隐藏）
 * false = 显示（乘客通常显示）
 *
 * ==================== 阵营类型 ====================
 *
 * | 阵营 | isInnocent | canUseKiller | 说明 |
 * |----------|------------|--------------|------|
 * | 乘客 | true | false | 普通平民，需要完成任务 |
 * | 杀手 | false | true | 可以杀人，使用地道和杀手商店 |
 * | 中立 | false | false | 特殊胜利条件，无杀手能力 |
 * | 邪恶乘客 | true | true | 乘客阵营但有杀手能力（特殊） |
 */
public class ModRoles {

    @SuppressWarnings("deprecation")
    public static final AttachmentType<String> ENTITY_NOTE_MAKER = AttachmentRegistry.<String>builder()
            .persistent(Codec.STRING)
            .buildAndRegister(Noellesroles.id("entity_note_maker"));

    // ==================== 角色 ID 定义 ====================
    // 建议格式：MOD_ID:role_name

    // 乘客阵营角色 ID
    public static ResourceLocation INTELLIGENCE_ID = Noellesroles.id("intelligence");
    public static ResourceLocation CHILD_ID = Noellesroles.id("child");

    public static final ResourceLocation MA_CHEN_XU_ID = Noellesroles.id("ma_chen_xu");
    public static ResourceLocation JESTER_ID = Noellesroles.id("jester");
    public static ResourceLocation CONDUCTOR_ID = Noellesroles.id("conductor");
    public static ResourceLocation BARTENDER_ID = Noellesroles.id("bartender");
    public static ResourceLocation NOISEMAKER_ID = Noellesroles.id("noisemaker");
    public static ResourceLocation AWESOME_BINGLUS_ID = Noellesroles.id("awesome_binglus");
    public static ResourceLocation VOODOO_ID = Noellesroles.id("voodoo");
    public static ResourceLocation RECALLER_ID = Noellesroles.id("recaller");
    public static final ResourceLocation BETTER_VIGILANTE_ID = Noellesroles.id("better_vigilante");
    public static ResourceLocation BROADCASTER_ID = Noellesroles.id("broadcaster");
    public static ResourceLocation GHOST_ID = Noellesroles.id("ghost");
    public static ResourceLocation DOCTOR_ID = Noellesroles.id("doctor");
    public static ResourceLocation ATTENDANT_ID = Noellesroles.id("attendant");
    public static ResourceLocation CORONER_ID = Noellesroles.id("coroner");
    public static ResourceLocation PATROLLER_ID = Noellesroles.id("patroller");
    public static final ResourceLocation SHERIFF_ID = Noellesroles.id("sheriff");
    // 点穴大师角色 ID - 警长阵营
    public static final ResourceLocation DIANXUE_MASTER_ID = Noellesroles.id("dianxue_master");
    // 机动者角色 ID - 平民阵营
    public static final ResourceLocation JIDONGZHE_ID = Noellesroles.id("jidongzhe");
    /** 领袖职业 ID（当前未实装该职业，保留以对齐角色分配逻辑） */
    public static ResourceLocation LEADER_ID = Noellesroles.id("leader");
    // 鬼眼·杨间角色 ID - 警长阵营
    public static final ResourceLocation GHOST_EYE_ID = Noellesroles.id("ghost_eye");
    public static final ResourceLocation LEON_ID = Noellesroles.id("leon");
    // 西部牛仔角色 ID - 警长阵营
    public static final ResourceLocation NIUZAI_JUEDOUBA_ID = Noellesroles.id("niuzai_juedouba");
    public static final ResourceLocation GLITCH_ROBOT_ID = Noellesroles.id("glitch_robot");
    public static final ResourceLocation ASSASSIN_ID = Noellesroles.id("assassin");
    // 荡索者（杀手阵营·钩爪）
    public static final ResourceLocation RECON_BOT_ID = Noellesroles.id("recon_bot");
    public static final ResourceLocation AVENGER_ID = Noellesroles.id("avenger");
    public static final ResourceLocation PRANKSTER_ID = Noellesroles.id("prankster");
    public static final ResourceLocation BLACKKE_ID = Noellesroles.id("blackke");
    public static final ResourceLocation WITCH_ID = Noellesroles.id("witch");
    public static final ResourceLocation ENGINEER_ID = Noellesroles.id("engineer");
    public static final ResourceLocation FIGHTER_ID = Noellesroles.id("fighter");
    public static final ResourceLocation WORKER_ID = Noellesroles.id("worker");
    public static final ResourceLocation AGENT_ID = Noellesroles.id("agent");
    public static final ResourceLocation ATHLETE_ID = Noellesroles.id("athlete");
    public static final ResourceLocation SUPERSTAR_ID = Noellesroles.id("star");
    public static final ResourceLocation VETERAN_ID = Noellesroles.id("veteran");
    public static final ResourceLocation SINGER_ID = Noellesroles.id("singer");
    public static final ResourceLocation PSYCHOLOGIST_ID = Noellesroles.id("psychologist");
    public static final ResourceLocation PHOTOGRAPHER_ID = Noellesroles.id("photographer");
    public static final ResourceLocation PAINTER_ID = Noellesroles.id("painter");
    // 雕刻家角色 ID - 乘客阵营
    public static final ResourceLocation SCULPTOR_ID = Noellesroles.id("sculptor");
    // 守夜人角色 ID - 乘客阵营
    public static final ResourceLocation NIGHTWATCHMAN_ID = Noellesroles.id("nightwatchman");
    public static ResourceLocation ELF_ID = Noellesroles.id("elf");
    public static ResourceLocation WIND_YAOSE_ID = Noellesroles.id("wind_yaose");
    public static ResourceLocation CHEF_ID = Noellesroles.id("chef");
    public static ResourceLocation MAGICIAN_ID = Noellesroles.id("magician");
    public static ResourceLocation CLOCKMAKER_ID = Noellesroles.id("clockmaker");
    public static final ResourceLocation PRIEST_ID = Noellesroles.id("priest");
    public static final ResourceLocation RESCUER_ID = Noellesroles.id("rescuer");
    public static final ResourceLocation FIREFIGHTER_ID = Noellesroles.id("firefighter");
    public static final ResourceLocation ACCOUNTANT_ID = Noellesroles.id("accountant");
    public static final ResourceLocation ALCHEMIST_ID = Noellesroles.id("alchemist");
    public static final ResourceLocation SHUSHI_ID = Noellesroles.id("shushi");
    public static final ResourceLocation DIVER_ID = Noellesroles.id("diver");
    public static final ResourceLocation SWAST_ID = Noellesroles.id("swast");
    public static final ResourceLocation MARTIAL_ARTS_INSTRUCTOR_ID = Noellesroles.id("martial_arts_instructor");
    public static final ResourceLocation SEA_KING_ID = Noellesroles.id("sea_king");
    public static final ResourceLocation WATER_GHOST_ID = Noellesroles.id("water_ghost");
    // 敛财者角色 ID
    public static final ResourceLocation ILIKEMONEY_ID = Noellesroles.id("ilikemoney");

    // 飞行员角色 ID
    public static final ResourceLocation PILOT_ID = Noellesroles.id("pilot");
    // 影隼角色 ID
    public static final ResourceLocation SHADOW_FALCON_ID = Noellesroles.id("shadow_falcon");
    // 肉汁角色 ID
    public static final ResourceLocation MEATBALL_ID = Noellesroles.id("meatball");
    // 殡仪员角色 ID
    public static final ResourceLocation MORTICIAN_ID = Noellesroles.id("mortician");
    // 大侦探角色 ID
    public static final ResourceLocation GREAT_DETECTIVE_ID = Noellesroles.id("great_detective");
    // 建筑师角色 ID
    public static final ResourceLocation BUILDER_ID = Noellesroles.id("builder");
    // 管家角色 ID
    public static final ResourceLocation HOUSEKEEPER_ID = Noellesroles.id("housekeeper");
    // 玉将军角色 ID
    public static final ResourceLocation JADE_GENERAL_ID = Noellesroles.id("jade_general");
    // 巫师角色 ID
    public static final ResourceLocation WIZARD_ID = Noellesroles.id("wizard");
    public static final ResourceLocation CAKE_MAKER_ID = Noellesroles.id("cake_maker");
    public static final ResourceLocation ADVENTURER_ID = Noellesroles.id("adventurer");
    public static final ResourceLocation SALTED_FISH_ID = Noellesroles.id("salted_fish");
    public static final ResourceLocation HEADPAT_LOVER_ID = Noellesroles.id("headpat_lover");
    // 纸片人角色 ID - 平民阵营
    public static final ResourceLocation KALABIQIUMIAO_ID = Noellesroles.id("kalabiqiumiao");
    // 躲藏专家角色 ID - 平民阵营
    public static final ResourceLocation DUOMAOMAO_MEIMEIHIDE_ID = Noellesroles.id("duomaomao_meimeihide");
    // 史莱姆角色 ID - 平民阵营
    public static final ResourceLocation SHILAIMU_ID = Noellesroles.id("shilaimu");
    // 亡灵之主角色 ID
    public static final ResourceLocation UNDEAD_LORD_ID = Noellesroles.id("undead_lord");

    // 亡命徒阵营变体角色 ID
    public static final ResourceLocation BUTCHER_LOOSE_END_ID = Noellesroles.id("tufu_morelooseend");
    public static final ResourceLocation LIQUIDATOR_LOOSE_END_ID = Noellesroles.id("qingsuanzhe_morelooseend");

    // 悍匪角色 ID
    public static final ResourceLocation GANGSTERS_ID = Noellesroles.id("gangsters");
    // 钳工角色 ID
    public static final ResourceLocation FITTER_ID = Noellesroles.id("fitter");

    // 杀手阵营角色 ID
    public static ResourceLocation MORPHLING_ID = Noellesroles.id("morphling");
    public static ResourceLocation PARTY_KILLER_ID = Noellesroles.id("party_killer");
    public static ResourceLocation PHANTOM_ID = Noellesroles.id("phantom");
    public static ResourceLocation SWAPPER_ID = Noellesroles.id("swapper");
    public static ResourceLocation EXECUTIONER_ID = Noellesroles.id("executioner");
    public static ResourceLocation SHOOTING_FRENZY_ID = Noellesroles.id("shooting_frenzy");
    public static ResourceLocation GAMBLER_ID = Noellesroles.id("gambler");
    public static ResourceLocation POISONER_ID = Noellesroles.id("poisoner");
    public static ResourceLocation SPELLBREAKER_ID = Noellesroles.id("spellbreaker");

    public static ResourceLocation LOCKSMITH_ID = Noellesroles.id("locksmith");
    public static ResourceLocation EXAMPLER_ID = Noellesroles.id("exampler");
    public static final ResourceLocation NINJA_ID = Noellesroles.id("ninja");

    public static ResourceLocation INSANE_KILLER_ID = Noellesroles
            .id("the_insane_damned_paranoid_killer");
    public static ResourceLocation DELAYER_ID = Noellesroles.id("delayer");

    public static final ResourceLocation CONSPIRATOR_ID = Noellesroles.id("conspirator");
    public static final ResourceLocation CLEANER_ID = Noellesroles.id("cleaner");
    public static final ResourceLocation TRAPPER_ID = Noellesroles.id("trapper");
    public static final ResourceLocation BOMBER_ID = Noellesroles.id("bomber");
    public static final ResourceLocation LOST_KILLER_ID = Noellesroles.id("lost_killer");
    // 鬼魅角色 ID - 杀手阵营
    public static final ResourceLocation BETTER_KILLER_GHOST_ID = Noellesroles.id("betterkillerghost");
    // 暗影角色 ID - 杀手阵营
    public static final ResourceLocation GHOSTOFANYING_ID = Noellesroles.id("ghostofanying");
    // 特工角色 ID - 警长阵营
    public static final ResourceLocation TEGONG_ID = Noellesroles.id("tegong");
    // 净化者角色 ID - 平民阵营
    public static final ResourceLocation JINGHUAZHE_ID = Noellesroles.id("jinghuazhe");
    // 时空旅者角色 ID - 平民阵营
    public static final ResourceLocation RUIKE_ID = Noellesroles.id("ruike");
    // 梦魇角色 ID - 杀手阵营
    public static final ResourceLocation MENGYAN_ID = Noellesroles.id("mengyan_zuoemengquba");
    // 殉道者角色 ID - 平民阵营
    public static final ResourceLocation XUNDAOZHE_ID = Noellesroles.id("xundaozhe");
    // 末影人角色 ID - 杀手阵营
    public static final ResourceLocation MOYINGREN_ENDERMAN_ID = Noellesroles.id("moyingren_enderman");
    public static final ResourceLocation MANIPULATOR_ID = Noellesroles.id("manipulator");
    public static final ResourceLocation BANDIT_ID = Noellesroles.id("bandit");
    public static final ResourceLocation BLOOD_FEUDIST_ID = Noellesroles.id("blood_feudist");
    public static final ResourceLocation GUEST_GHOST_ID = Noellesroles.id("guest_ghost");
    public static final ResourceLocation XUNGUIREN_ID = Noellesroles.id("xunguiren");
    public static final ResourceLocation SILENCER_ID = Noellesroles.id("silencer");
    public static final ResourceLocation WATCHER_ID = Noellesroles.id("watcher");
    public static final ResourceLocation IMITATOR_ID = Noellesroles.id("imitator");
    /** JiaLe 杀手 - 杀手阵营，靠击杀解锁其他职业的道具/技能。 */
    public static final ResourceLocation JIALE_KILLER_ID = Noellesroles.id("jiale_killer");
    // 扮演者角色 ID - 杀手阵营（未回忆阶段伪装为平民职业，回忆后转变为模仿者）
    public static final ResourceLocation BANYANZHE_ID = Noellesroles.id("banyanzhe");
    public static final ResourceLocation NOSTALGIST_ID = Noellesroles.id("nostalgist");
    public static final ResourceLocation WRAITH_ASSASSIN_ID = Noellesroles.id("wraith_assassin");

    // 盗猎者角色 ID
    public static final ResourceLocation POACHER_ID = Noellesroles.id("poacher");
    // 掠夺者角色 ID - 杀手阵营
    public static final ResourceLocation LUEDUOZHE_ID = Noellesroles.id("lueduozhe");
    // 召回杀手角色 ID
    public static ResourceLocation RECALL_KILLER_ID = Noellesroles.id("recall_killer");
    // 雪原猎手角色 ID
    public static final ResourceLocation SNOW_HUNTER_ID = Noellesroles.id("snow_hunter");
    // 食尸鬼角色 ID - 杀手阵营
    public static final ResourceLocation GHOUL_ID = Noellesroles.id("ghoul");
    // 幻魔者角色 ID - 杀手阵营
    public static final ResourceLocation HUANMOZHE_ID = Noellesroles.id("huanmozhe");
    // 幻术师角色 ID - 杀手阵营
    public static final ResourceLocation HUANSHUSHI_ID = Noellesroles.id("huanshushi");
    // 雪怪角色 ID
    public static final ResourceLocation SNOWGUAI_WOW_ID = Noellesroles.id("snowguai_wow");
    // 木乃伊角色 ID - 独立中立阵营（沙漠地图限定）
    public static final ResourceLocation MUNAIYI_DESERT_ID = Noellesroles.id("munaiyi_desert");
    // 病娇角色 ID - 独立中立阵营
    public static final ResourceLocation YANDERE_ID = Noellesroles.id("yandere");
        // 售衣员角色 ID - 平民阵营
        public static final ResourceLocation SHOUYIYUAN_ID = Noellesroles.id("shouyiyuan");
    // 慈善家角色 ID - 平民阵营
    public static final ResourceLocation PHILANTHROPIST_ID = Noellesroles.id("philanthropist");
    // 天气预报员角色 ID - 平民阵营
    public static final ResourceLocation TIANQIYUBAOYUAN_ID = Noellesroles.id("tianqiyubaoyuan");
    // 骷髅角色 ID - 平民阵营（无限体力 / 理智不掉 / 模型是骷髅，但一碰就散架）
    public static final ResourceLocation SKELETON_ID = Noellesroles.id("skeleton");
    // 魔法师角色 ID - 平民阵营（注意：与已有的「魔术师 magician」「巫师 wizard」「女巫 witch」区分）
    public static final ResourceLocation MAGE_ID = Noellesroles.id("mage");
    // 盲人角色 ID - 平民阵营
    public static final ResourceLocation NIYAJINGSHIBUSHIXIALE_ID = Noellesroles.id("niyanjingshibushixiale");
    // 引路人角色 ID - 保留原 ID，兼容旧配置
    public static final ResourceLocation PATHFINDER_ID = Noellesroles.id("tanluzhe_letsgo");
    // 侦搜者角色 ID - 平民阵营
    public static final ResourceLocation ZHENSOUZHE_ID = Noellesroles.id("zhensouzhe_zhencha");
    // 经纪人角色 ID - 平民阵营
    public static final ResourceLocation JINGJIREN_WOW_ID = Noellesroles.id("jingjiren_wow");
    // 维修工角色 ID - 平民阵营
    public static final ResourceLocation WEIXIUGONG_ID = Noellesroles.id("weixiugong_shifunishizuoshenmegongzuode");
    // 信徒角色 ID - 平民阵营
    public static final ResourceLocation BELIEVER_ID = Noellesroles.id("believer");
    // 猎魔人角色 ID
    public static final ResourceLocation LIEMOREN_ID = Noellesroles.id("liemoren_killmohuman");
    // 恶灵角色 ID - 杀手阵营
    public static final ResourceLocation ELING_APEX_ID = Noellesroles.id("eling_apex");
    // 诱杀者角色 ID - 杀手阵营
    public static final ResourceLocation KILLMAN_ID = Noellesroles.id("youshazhe_killman");
    // 鬼影角色 ID - 杀手阵营
    public static final ResourceLocation GHOSTYING_ID = Noellesroles.id("ghostying_guiying");
    // 狼人角色 ID - 杀手阵营（注意：与狼人杀模式组件 noellesroles:werewolf 区分）
    public static final ResourceLocation WEREWOLF_KILLER_ID = Noellesroles.id("werewolf_killer");
    // 寻血猎犬角色 ID - 杀手阵营（狼人阵营）
    public static final ResourceLocation BLOODHOUND_ID = Noellesroles.id("bloodhound");

    // 绑匪角色 ID - 独立中立
    public static final ResourceLocation KIDNAPPER_ID = Noellesroles.id("kidnapper");

    // 坠木角色 ID - 独立中立
    public static final ResourceLocation ZHUIMU_ID = Noellesroles.id("zhuimu_dream");
    // 皮革嘎的角色 ID - 独立中立
    public static final ResourceLocation PIGE_ID = Noellesroles.id("pigegade_piggod");

    // 中立阵营
    public static final ResourceLocation CORRUPT_COP_ID = Noellesroles.id("corrupt_cop");
    public static final ResourceLocation STALKER_ID = Noellesroles.id("stalker");
    public static final ResourceLocation ADMIRER_ID = Noellesroles.id("admirer");
    public static final ResourceLocation PUPPETEER_ID = Noellesroles.id("puppeteer");
    public static final ResourceLocation MONITOR_ID = Noellesroles.id("monitor");
    public static final ResourceLocation COWARD_ID = Noellesroles.id("coward");
    public static final ResourceLocation COMMANDER_ID = Noellesroles.id("commander");
    public static final ResourceLocation RECORDER_ID = Noellesroles.id("recorder");
    public static ResourceLocation VULTURE_ID = Noellesroles.id("vulture");
    public static ResourceLocation PELICAN_ID = Noellesroles.id("pelican");
    public static ResourceLocation GODFATHER_ID = Noellesroles.id("godfather");
    public static ResourceLocation MAFIOSO_ID = Noellesroles.id("mafioso");
    public static ResourceLocation JANITOR_ID = Noellesroles.id("janitor");
    public static ResourceLocation NUTRITIONIST_ID = Noellesroles.id("nutritionist");
    public static ResourceLocation PARASOL_ID = Noellesroles.id("parasol");
    public static final ResourceLocation NIAN_SHOU_ID = Noellesroles.id("nianshou");
    public static final ResourceLocation OLDMAN_ID = Noellesroles.id("oldman");
    public static final ResourceLocation THIEF_ID = Noellesroles.id("thief");
    public static final ResourceLocation MERCENARY_ID = Noellesroles.id("mercenary");
    public static final ResourceLocation WARLOCK_ID = Noellesroles.id("warlock");
    public static final ResourceLocation EMBALMER_ID = Noellesroles.id("embalmer");
    public static final ResourceLocation SKINCRAWLER_ID = Noellesroles.id("skincrawler");
    public static final ResourceLocation CANDLE_BEARER_ID = Noellesroles.id("candlebearer");
    public static final ResourceLocation RAVEN_ID = Noellesroles.id("raven");
    public static final ResourceLocation DUAL_GUNNER_ID = Noellesroles.id("shuangqianghuigeichudaan_shuangqiangke");
    public static final ResourceLocation CONVICT_ID = Noellesroles.id("convict");
    public static final ResourceLocation JAILER_ID = Noellesroles.id("jailer");
    /** Fake Steve event role; players retain their original role after replacement. */
    public static final ResourceLocation FAKE_STEVE_ID = Noellesroles.id("fake_steve");
    // 预备魔女（特殊中立）/ 魔女（预备魔女转化后的杀手形态）
    public static final ResourceLocation PRE_WITCH_ID = Noellesroles.id("pre_witch");
    public static final ResourceLocation WITCH_ACCOMPLICE_ID = Noellesroles.id("witch_accomplice");
    public static final ResourceLocation CIPHER_ID = Noellesroles.id("cipher");
    public static final ResourceLocation MAJO_ID = Noellesroles.id("majo");
    public static final ResourceLocation REASONER_ID = Noellesroles.id("reasoner");
    public static final ResourceLocation AMON_ID = Noellesroles.id("amon");
    public static final ResourceLocation DOOMED_SINNER_ID = Noellesroles.id("doomed_sinner");
    public static final ResourceLocation THOUSAND_FACES_ID = Noellesroles.id("thousand_faces");
    public static final ResourceLocation FORTUNETELLER_ID = Noellesroles.id("fortuneteller");
    // 占卜家角色 ID
    public static final ResourceLocation DIVINER_ID = Noellesroles.id("diviner");
    // 疫使 ID - 杀手方中立
    public static final ResourceLocation INFECTED_ID = Noellesroles.id("infected");

    // 葬仪 ID - 杀手方中立
    public static final ResourceLocation MORTICIAN_BODYMAKER_ID = Noellesroles.id("mortician_bodymaker");

    // 幻音师 ID - 杀手方中立
    public static final ResourceLocation PHANTOM_MUSICIAN_ID = Noellesroles.id("musician_phantom");
    public static final ResourceLocation CUPID_ID = Noellesroles.id("cupid");
    // Dream（Dream）ID - 杀手阵营
    public static final ResourceLocation DREAM_ID = Noellesroles.id("dream");

    public static final ResourceLocation WAYFARER_ID = Noellesroles.id("wayfarer");
    public static final ResourceLocation DIO_ID = Noellesroles.id("dio");
    public static final ResourceLocation JOJO_ID = Noellesroles.id("jojo");

    // 愚者 (好人阵营)
    public static final ResourceLocation THE_FOOL_ID = Noellesroles.id("the_fool");
    // 休假警员 (平民阵营)
    public static final ResourceLocation RESTING_POLICE_ID = Noellesroles.id("resting_police");
    // 哑女 (平民阵营)
    public static final ResourceLocation DUMB_WOMAN_ID = Noellesroles.id("dumb_woman");
    // 幻灵 (平民阵营，附身机制)
    public static final ResourceLocation HUANYING_ID = Noellesroles.id("wcwobeiguifushenle_huanling");
    // 智力障碍患者 (平民阵营，与监护人绑定生成)
    public static final ResourceLocation ZHIZHANG_ID = Noellesroles.id("zhizhang");
    // 监护人 (平民阵营，与智力障碍患者绑定生成)
    public static final ResourceLocation GUARDIAN_ID = Noellesroles.id("guardian");
    // 钓鱼佬 (平民阵营，仅在水图刷新)
    public static final ResourceLocation THENEWFISHER_ID = Noellesroles.id("thenewfisher");
    // 水手 (平民阵营，仅在水图刷新)
    public static final ResourceLocation THEBOATBOAT_ID = Noellesroles.id("theboatboat");
    // 顽童 (平民阵营)
    public static final ResourceLocation WANTONG_XIAOPIHAI_ID = Noellesroles.id("wantong_xiaopihai");
    // 海盗 (杀手阵营，仅在水图刷新)
    public static final ResourceLocation JIALIEBIADAO_ID = Noellesroles.id("jialebihaidao");
    // 黑白 (中立阵营)
    public static final ResourceLocation MONOKUMA_ID = Noellesroles.id("monokuma");
    // 嘉豪 (平民阵营)
    public static final ResourceLocation JIAHAO_ID = Noellesroles.id("jiahao_wanglihao");
    // 乌鸦 (平民阵营)
    public static final ResourceLocation WUYAGE_NANBANJIUUBIEBAN_ID = Noellesroles.id("wuyage_nanbanjiuubieban");
    // 铁傀儡 (平民阵营)
    public static final ResourceLocation IMIRONMAN_TIEKUILEI_ID = Noellesroles.id("imironman_tiekuilei");
    // 逃票者 (平民阵营)
    public static final ResourceLocation TAOPIAOZHE_ID = Noellesroles.id("qingchushinidechepiao_taopiaozhe");

    /**
     *  情报官 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 技能：放置监视器（最多2个，冷却60秒），范围内有人死亡时触发并高亮周围玩家
     * - 商店：情报报告（300金币，一次性，显示当前存活杀手角色）
     */

    public static SRERole INTELLIGENCE = TMMRoles.registerRole(new NormalRole(
            INTELLIGENCE_ID,
            new Color(32, 201, 151).getRGB(), // 蓝绿色（与监察员一致）
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.REAL,  //真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),    //标准冲刺时间
            false   // 显示计分板
    )).setCanSeeCoin(true).setCanSeeTime(false).setDefaultMax(1)
            .setComponentKey(ModComponents.INTELLIGENCE);

    /**
     * 盗猎者角色 - 杀手阵营
     * - 属于杀手阵营 (isInnocent = false)
     * - 可以使用杀手能力 (canUseKiller = true)
     * - 假心情系统
     * - 无限冲刺时间
     * - 隐藏计分板
     * - 初始道具：弓
     * - 击杀收入：50 金币
     * - 主动技能：毒箭补给（获得 1 支毒箭，冷却 40 秒）
     * - 商店：刀(130g)、开锁器(80g)、撬棍(35g)、毒箭(40g)、缓慢箭(75g)、弩(100g)、捕兽夹(75g)
     */
    public static SRERole POACHER = TMMRoles.registerRole(new NormalRole(
            POACHER_ID, // 角色 ID
            new Color(139, 69, 19).getRGB(), // 棕色 - 代表盗猎者/野外
            false, // isInnocent = 非平民阵营（杀手）
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺时间
            true // 隐藏计分板
    )).setComponentKey(ModComponents.POACHER).setCanSeeCoin(true).setCanSeeTime(true);

    /**
     * 掠夺者 - 杀手阵营
     * - 初始道具：弩
     * - 弩击杀后30秒冷却
     * - 箭矢飞行15格后自动销毁
     * - 商店：关灯(150g)、撬锁器(80g)、毒箭(50g)、特殊疯魔(350g)
     * - 疯魔模式：快速装填3弩+2毒箭，锁定主手，无击杀冷却，自定义皮肤
     */
    public static SRERole LUEDUOZHE = TMMRoles.registerRole(new NormalRole(
            LUEDUOZHE_ID,
            new Color(64, 64, 64).getRGB(), // 深灰色
            false, // isInnocent = 非平民阵营（杀手）
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺时间
            true // 隐藏计分板
    ) {
        @Override
        public ResourceLocation getPsychoSkin(Player player, boolean isSlim) {
            return Noellesroles.id("textures/entity/custom_psycho/raider.png");
        }
    }).setComponentKey(ModComponents.RAIDER).setCanSeeCoin(true).setCanSeeTime(true);

    /**
     *  鬼魅 - 杀手阵营
     * - 属于杀手阵营 (isInnocent = false)
     * - 可以使用杀手能力 (canUseKiller = false)
     * - 虚假心情系统
     * - 无限冲刺时间
     * - 在计分板上显示
     * -
     */
    public static SRERole BETTER_KILLER_GHOST = TMMRoles.registerRole(new NormalRole(
                    BETTER_KILLER_GHOST_ID,
                    new Color(128, 0, 128).getRGB(), // 深紫色
                    false, // isInnocent：不是平民
                    true, // canUseKiller：能使用杀手技能
                    SRERole.MoodType.FAKE, // 假心情条
                    Integer.MAX_VALUE, // 无限冲刺时间
                    false // 是否隐藏计分板（按你需求改）
            ))
            .setCanSeeCoin(true)
            .setComponentKey(ModComponents.BETTER_KILLER_GHOST)
            .setCanSeeTime(true);



    /**
     *  召回杀手 - 杀手阵营
     * - 属于杀手阵营 (isInnocent = false)
     * - 可以使用杀手能力 (canUseKiller = false)
     * - 虚假心情系统
     * - 无限冲刺时间
     * - 在计分板上显示
     * - 类似recaller的技能
     */
    public static SRERole RECALL_KILLER = TMMRoles.registerRole(new NormalRole(
                    RECALL_KILLER_ID,
                    new Color(128, 0, 128).getRGB(),
                    false, // isInnocent：不是平民
                    true, // canUseKiller：能使用杀手技能
                    SRERole.MoodType.FAKE, // 假心情条
                    Integer.MAX_VALUE, // 无限冲刺时间
                    false // 是否隐藏计分板（按你需求改）
            ))
            .setCanSeeCoin(true)
            .setCanSeeTime(true)
            .setComponentKey(ModComponents.RECALL_KILLER);

    /**
     *  熊孩子角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 无技能
     */

    public static SRERole CHILD = TMMRoles.registerRole(new NormalRole(
            CHILD_ID,
            new Color(139, 69, 19).getRGB(), // 颜色棕色
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.REAL,  //真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),    //标准冲刺时间
            false   // 显示计分板
    )).setCanSeeCoin(true).setCanSeeTime(false).setDefaultMax(1);

    /**
     * 飞行员角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 与影隼绑定生成
     * - 仅在空港(areas_konggang)生成
     * - 可在商店花费175金币购买喷气背包
     * - 技能：按下技能键脱下喷气背包
     */
    public static SRERole PILOT = TMMRoles.registerRole(new NormalRole(
            PILOT_ID, // 角色 ID
            new Color(135, 206, 250).getRGB(), // 天空蓝色 - 代表飞行员/航空
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 显示计分板
    )).setCanSeeCoin(true).setCanBeRandomedByOtherRoles(false)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.FLY).setDefaultMax(0)
            .setComponentKey(org.agmas.noellesroles.component.ModComponents.PILOT);

    /**
     * 影隼角色 - 杀手阵营
     * - 属于杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 假心情系统
     * - 无限体力 (Integer.MAX_VALUE)
     * - 在计分板上隐藏
     * - 与飞行员绑定生成
     * - 仅在空港(areas_konggang)生成
     * - 商店：刀(130g)、飞刀(200g)、跳跃提升2(180g, 30秒)、手榴弹(350g)、撬棍(35g)、撬锁器(100g)
     * - 技能：掠食
     * - 开局60秒冷却
     * - 使用后获得20秒创造模式飞行
     * - 浮空时获得1层临时护盾（被打掉就没了）
     * - 技能持续20秒，冷却240秒
     * - 死亡后为所有存活杀手提供喷气背包
     */
    public static SRERole SHADOW_FALCON = TMMRoles.registerRole(new NormalRole(
            SHADOW_FALCON_ID, // 角色 ID
            new Color(47, 79, 79).getRGB(), // 暗灰色 - 代表影隼的隐匿
            false, // isInnocent = 非平民阵营（杀手）
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限体力
            true // 隐藏计分板
    )).setCanSeeCoin(true).setCanBeRandomedByOtherRoles(false)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.FLY).setDefaultMax(1)
            .setComponentKey(org.agmas.noellesroles.component.ModComponents.SHADOW_FALCON);

    /** 密客（杀手中立阵营）：无人机远程侦察，本体留原地。 */
    public static SRERole CIPHER = TMMRoles.registerRole(new NormalRole(
                    CIPHER_ID, new Color(0, 230, 118).getRGB(), false, false,
                    SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setNeutralForKiller(true)
            .setCanSeeCoin(true).setCanBeRandomedByOtherRoles(false).setDefaultMax(1)
            .setComponentKey(org.agmas.noellesroles.component.ModComponents.CIPHER);

    /**
     * 肉汁角色 - 乘客阵营
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 被动技能：san值消耗较慢
     * - 自带 mood_drain_reduction 效果等级2（减少60% san消耗）
     * - 被动技能：无碰撞
     * - 自带 no_collide 效果，无需担心被玩家碰撞卡位
     * - 被动技能：独处保护
     * - 杀手/中立只能在与你单独相处时击杀你
     * - 条件：4格半径范围内（y轴为3格）没有其他好人
     * - 必须判断造成伤害的来源是否来自非乘客阵营
     * - 被动技能：悬赏
     * - 每完成一个任务会增加自己40金币的悬赏
     * - HUD显示当前悬赏金额
     * - 杀手击杀你会获得所有悬赏
     * - 提示：请尽量通过非任务的方式回复san值
     */
    public static SRERole MEATBALL = TMMRoles
            .registerRole(new org.agmas.noellesroles.game.roles.innocence.meatball.MeatballRole(
                    MEATBALL_ID, // 角色 ID
                    new Color(205, 133, 63).getRGB(), // 棕色 - 代表肉汁
                    true, // isInnocent = 乘客阵营
                    false, // canUseKiller = 无杀手能力
                    SRERole.MoodType.REAL, // 真实心情
                    TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
                    false // 不隐藏计分板
            ).addEffect(
                    new MobEffectInstance(
                            ModEffects.MOOD_DRAIN_REDUCTION,
                            30 * 20, // 持续时间 30s（tick），ambient=true时自动续期
                            0,
                            true, // ambient（环境效果，如信标）
                            false, // showParticles（显示粒子）
                            false // showIcon（显示图标）
                    ))
                    .addEffect(
                            new MobEffectInstance(
                                    ModEffects.NO_COLLIDE,
                                    60 * 20, // 持续时间 60s（tick），ambient=true时自动续期
                                    0,
                                    true, // ambient（环境效果，如信标）
                                    false, // showParticles（显示粒子）
                                    false // showIcon（显示图标）
                            )))
            .setCanSeeCoin(true).setComponentKey(ModComponents.MEATBALL).setDefaultMax(1)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultEnableChance(2500).setDefaultEnableNeededPlayerCount(12);

    /**
     * 殡仪员角色 - 平民阵营
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 被动技能：透视物品掉落物
     * - 10格范围内（y轴3格）的物品掉落物发光
     * - 技能：搜刮尸体
     * - 打开尸体的物品栏
     * - 最多拿取2个物品
     * - 无法拿取命令方块（普通、循环、连锁）
     * - 拿取后物品放到物品栏，关闭页面
     * - 无法再次打开已打开过的尸体
     * - CD 240秒
     */
    public static SRERole MORTICIAN = TMMRoles.registerRole(new MorticianRole(
            MORTICIAN_ID, // 角色 ID
            new Color(105, 105, 105).getRGB(), // 深灰色 - 代表殡仪员
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setComponentKey(ModComponents.MORTICIAN).setDefaultMax(1);

    /**
     * 大侦探角色 - 平民阵营
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 开局自带"推理之书"，右键打开界面
     * - 技能"推理"：对着尸体右键，获取该尸体凶手的一条线索（无凶手则无法推敲）
     * - 一具尸体只能使用一次技能
     * - 某凶手线索 >= 3 条时，可在书上点击"目标情况"查明其与自己的距离（快照）
     */
    public static SRERole GREAT_DETECTIVE = TMMRoles.registerRole(new GreatDetectiveRole(
            GREAT_DETECTIVE_ID, // 角色 ID
            new Color(72, 61, 139).getRGB(), // 暗紫蓝 - 名侦探
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setRoleData(org.agmas.noellesroles.role_data.innocence.GreatDetectiveRoleData::new).setDefaultMax(1);

    /**
     * 建筑师角色 - 平民阵营
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 技能：建造模式（默认）- 按技能键在自身位置建造一堵客户端墙
     * - 墙长4格高3格厚1格，沿视角朝向垂直建造
     * - 只替换空气方块
     * - 墙会在60秒后消失
     * - 技能冷却100秒，开局120秒冷却
     * - 技能：拆除模式 - 按技能键拆除墙体，无冷却
     * - 蹲下按技能键切换模式（不受冷却影响）
     * - 游戏结束时清除所有客户端墙
     */
    public static SRERole BUILDER = TMMRoles.registerRole(new NormalRole(
            BUILDER_ID, // 角色 ID
            new Color(205, 133, 63).getRGB(), // 铜棕色 - 代表建筑师/砖块
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setComponentKey(ModComponents.BUILDER).setDefaultMax(1)
            .setDefaultEnableChance(7000).setDefaultEnableNeededPlayerCount(12);

    /**
     * 管家（平民阵营）。
     * 技能：花费100金币在原地放置临时功能方块（床/沙发/马桶/音符盒），方块30秒后消失。
     * 按 G 放置当前选中的家具，按 Shift+G 循环切换家具类型。
     * 必须在落地时才能放置（空中不可使用）。
     * 床为双格方块，其他为单格方块。
     */
    public static SRERole HOUSEKEEPER = TMMRoles.registerRole(new NormalRole(
            HOUSEKEEPER_ID, // 角色 ID
            new Color(80, 80, 80).getRGB(), // 深灰色 - 代表管家
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setComponentKey(ModComponents.HOUSEKEEPER).setDefaultMax(1)
            .setDefaultEnableChance(7000).setDefaultEnableNeededPlayerCount(12);

    /**
     * 玉将军（平民阵营）。
     * 飞踢（X 技能）：向视线方向位移约五格，可踹开沿途任意房门；踢中目标将其击退两格，
     * 击退撞墙眩晕 4 秒、否则 2 秒，并附加减速 5 秒；命中有概率使目标变老人（无法购买轮椅），
     * 踢得越多概率越高（1%→2%→4%→8% 封顶）。释放后清空自身体力条。冷却 35 秒。
     */
    public static SRERole JADE_GENERAL = TMMRoles.registerRole(new EggRole(
            JADE_GENERAL_ID, // 角色 ID
            new Color(0, 168, 107).getRGB(), // 玉绿色
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setComponentKey(ModComponents.JADE_GENERAL).setDefaultMax(1)
            .setDefaultEnableChance(9000).setDefaultEnableNeededPlayerCount(8);

    /**
     * 巫师（杀手阵营）。开局携带法杖与魔药；所有金币收入转化为魔素（bossbar）。
     * 法杖：右键蓄力火焰箭（最多贯穿 2 名、命中即死），左键击退；魔药：大量魔素 + 60 秒一次攻击免疫。
     * 法术池（潜行+技能键切换，技能键释放）：盔甲护身 / 冰霜震慑 / 笼罩暗影 / Explosion!。
     */
    public static SRERole WIZARD = TMMRoles.registerRole(new NormalRole(
            WIZARD_ID, // 角色 ID
            new Color(123, 104, 238).getRGB(), // 紫罗兰 - 魔法
            false, // isInnocent = 杀手阵营
            true, // canUseKiller = 杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺
            true // 隐藏计分板
    )).setCanSeeCoin(false).setRoleData(org.agmas.noellesroles.role_data.killer.WizardRoleData::new).setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1).setDefaultEnableChance(2500);

    /**
     * 亡灵之主（杀手阵营，控场 / 滚雪球）。
     * 右键尸体发动【亡者复苏】将其转化为无意识亡灵（最多同时 3 个，45 秒冷却）。
     * 亡灵追击活人并以攻击累积感染值，满值 3 秒后死亡并转化为新的亡灵。
     * 专属商店：亡灵延命药剂 / 瘟疫之雾 / 亡者召唤符 / 感染增幅器 / 灵魂锁链 / 时之沙漏。
     */
    public static SRERole UNDEAD_LORD = TMMRoles.registerRole(
            new UndeadLordRole(
                    UNDEAD_LORD_ID, // 角色 ID
                    new Color(148, 0, 211).getRGB(), // 灰紫色 - 亡灵
                    false, // isInnocent = 杀手阵营
                    true, // canUseKiller = 有杀手能力
                    SRERole.MoodType.FAKE, // 假心情
                    Integer.MAX_VALUE, // 无限冲刺
                    true // 隐藏计分板
            )).setCanSeeCoin(true).setRoleData(org.agmas.noellesroles.role_data.killer.UndeadLordRoleData::new)
            .setCanBeRandomedByOtherRoles(false).setDefaultMax(1).setDefaultEnableChance(5000)
            .setDefaultEnableNeededPlayerCount(12);

    public static SRERole GUEST_GHOST = TMMRoles.registerRole(new NormalRole(
            GUEST_GHOST_ID, // 角色 ID
            new Color(175, 245, 130).getRGB(), // 不知道啥颜色
            true, // isInnocent = 非乘客阵营（杀手）
            false, // canUseKiller = 有杀手能力
            SRERole.MoodType.REAL, // 假心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 无限冲刺时间
            true // 隐藏计分板
    )).setCanSeeCoin(true).setOccupiedRoleCount(2).setVigilanteTeam(true).setCanBeRandomedByOtherRoles(false)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.QIYUCUN).setDefaultMax(0);
    public static SRERole MA_CHEN_XU = TMMRoles.registerRole(new SackGhostRole())
            .setRoleData(MaChenXuRoleData::new).setCanSeeCoin(true).setOccupiedRoleCount(2)
            .setCanBeRandomedByOtherRoles(false).setSpecialMapRole(SRERole.SpecialMapRoleMap.QIYUCUN)
            .setDefaultMax(1);

    /**
     * 寻鬼人角色 - 平民阵营（鬼图限定，同布袋鬼刷新机制）
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 仅在鬼图 (maChenXuMaps) 刷新，不被其他角色随机交换（地图限定）
     * - 技能：寻鬼 —— 花费 125 金币，在 8 秒内以 actionbar 罗盘样式指明布袋鬼方位，冷却 90 秒
     * - 登车标语：鬼气为引，罗盘为眼！
     */
    public static SRERole XUNGUIREN = TMMRoles.registerRole(new NormalRole(
            XUNGUIREN_ID, // 角色 ID
            new Color(144, 238, 144).getRGB(), // 浅绿色 - 寻鬼罗盘
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 冲刺时间同平民
            false // 显示计分板
    )).setCanSeeCoin(true).setComponentKey(ModComponents.XUNGUIREN)
            .setCanBeRandomedByOtherRoles(false).setSpecialMapRole(SRERole.SpecialMapRoleMap.QIYUCUN)
            .setDefaultMax(1);

    // DIO 迪奥
    public static SRERole DIO = TMMRoles.registerRole(new EggRole(
            DIO_ID, // 角色 ID
            new Color(255, 215, 0).getRGB(), // 黄色 - 代表 DIO 的金色气场
            false, // isInnocent = 非乘客阵营（杀手）
            true, // canUseKiller = 杀手能力
            SRERole.MoodType.FAKE, // 真实心情
            Integer.MAX_VALUE, // 无限冲刺时间
            true // 不隐藏计分板
    )).setCanSeeCoin(true)
            .setRoleData(org.agmas.noellesroles.role_data.killer.DIORoleData::new)
            .setOccupiedRoleCount(2).setCanSeeBodyDeathReason(true)
            .setCanBeRandomedByOtherRoles(false).setDefaultMax(0);
    // JOJO 承太郎
    public static SRERole JOJO = TMMRoles.registerRole(new EggRole(
            JOJO_ID, // 角色 ID
            Color.YELLOW.getRGB(),
            true, // isInnocent = 非乘客阵营（杀手）
            false, // canUseKiller = 杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setVigilanteTeam(true).setCanBeRandomedByOtherRoles(false).setDefaultMax(0);

    // ==================== 已注册角色定义 ====================
    // 乘客阵营角色
    // 中立偏狼：小镇做题家
    public static SRERole EXAMPLER = TMMRoles.registerRole(
            new NormalRole(EXAMPLER_ID, new Color(213, 95, 214).getRGB(),
                    false, true, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, true))
            .setCanSeeCoin(true).setCanSeeTeammateKiller(true)
            .setCanUseInstinct(true).setDefaultMax(1).setDefaultEnableNeededPlayerCount(12)
            .setDefaultEnableChance(400);

    // 好人：锁匠
    public static SRERole LOCKSMITH = TMMRoles.registerRole(
            new NormalRole(LOCKSMITH_ID, new Color(100, 200, 200).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setComponentKey(LocksmithInspirationComponent.KEY)
            .setCanSetSpawnInfoInConfig(true)
            .setDefaultMax(0);

    public static SRERole OLDMAN = TMMRoles.registerRole(
            new NormalRole(OLDMAN_ID, new Color(112, 146, 190).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    (int) (TMMRoles.CIVILIAN.getMaxSprintTime() * 0.5f), false))
            .setCanSeeCoin(true).setStaminaRecoveryMultiplier(0.5f)
            .setServerGameTickEvent((p, g) -> RoleTickers.oldmanTick(p, g));
    // 算命大师
    public static SRERole FORTUNETELLER = TMMRoles.registerRole(
            new NormalRole(FORTUNETELLER_ID, new Color(239, 228, 176).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setCanSeeTime(false);

    /**
     * 占卜家（乘客阵营）。开局携带【晶球】（对他人不可见）：先在背包界面点选占卜目标，
     * 再用晶球右键尸体开始 3 秒占卜，完成后传送到目标身边（存活→其位置；死亡→其尸体位置；死亡且无尸体→无法传送）。
     * 传送后 10 秒内再次右键晶球可返回原位；超时则晶球进入 50 秒冷却。
     * 占卜成功后有 50% 概率破坏晶球，每具尸体只能占卜一次。占卜家死亡时周围 5 格内的玩家发光 8 秒。
     */
    public static SRERole DIVINER = TMMRoles.registerRole(
            new NormalRole(DIVINER_ID, new Color(148, 0, 211).getRGB(), // 紫水晶色
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setRoleData(org.agmas.noellesroles.role_data.innocence.DivinerRoleData::new)
            .setDefaultMax(1).setDefaultEnableChance(7000);

    public static SRERole SALTED_FISH = TMMRoles.registerRole(
            new NormalRole(SALTED_FISH_ID, new Color(255, 184, 87).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true)
            .setComponentKey(SaltedFishPlayerComponent.KEY)
            .setDefaultMax(1)
            .setDefaultEnableChance(5000);

    /**
     * 摸头爱好者 - 平民阵营
     * - 技能键开关摸头模式，普通右键摸附近玩家
     * - 两次摸头间隔 0.2 秒
     * - 被摸者连续三次被摸回复 10% 理智；该判定有“90 秒没被摸过”的冷却
     * - 摸头者自己每次回复 2% 理智
     */
    public static SRERole HEADPAT_LOVER = TMMRoles.registerRole(
            new HeadpatLoverRole(HEADPAT_LOVER_ID)
                    .setCanSeeCoin(true)
                    .setRoleData(HeadpatLoverRoleData::new)
                    .setDefaultMax(1)
                    .setDefaultEnableChance(5000));

    /**
     * 纸片人 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统、有限体力、显示计分板
     * - 技能：弦化 —— 模型与判定箱变为纸片人（侧面宽度压扁），
     *   可自由切换第一/第三人称视角，获得缓降与跳跃提升 II，
     *   持续 30 秒，冷却 120 秒，技能结束后强制切回第一人称
     * - 介绍：卡拉比丘喵
     * - 登车标语：卡拉比丘死了喵
     */
    public static SRERole KALABIQIUMIAO = TMMRoles.registerRole(
            new NormalRole(KALABIQIUMIAO_ID, new Color(255, 255, 255).getRGB(), // 白色
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true)
            .setComponentKey(KalabiqiumiaoPlayerComponent.KEY)
            .setDefaultMax(1)
            .setDefaultEnableChance(5000);

    /**
     * 躲藏专家 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统、普通体力、显示计分板
     * - 技能：变身躲藏 —— 免费变身为准星对准的方块，
     *   玩家隐身、方块模型跟随玩家移动，变身期间获得静步（同特工静步，屏蔽脚步声），
     *   持续 80 秒，冷却 40 秒（与咸鱼「晒太阳」一致），可主动退出，变身期间无法使用任何道具
     * - 介绍：躲藏专家
     * - 登车标语：快藏好，不要被杀手找到你！
     */
    public static SRERole DUOMAOMAO_MEIMEIHIDE = TMMRoles.registerRole(
            new NormalRole(DUOMAOMAO_MEIMEIHIDE_ID, new Color(107, 142, 35).getRGB(), // 橄榄绿（伪装色）
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true)
            .setComponentKey(DuomaomaoMeimeiHidePlayerComponent.KEY)
            .setDefaultMax(1)
            .setDefaultEnableChance(5000);

    // 忍者
    public static final SRERole NINJA = TMMRoles.registerRole(
            new NinjaRole(
                    NINJA_ID,
                    new Color(44, 44, 44).getRGB(),
                    false, // 杀手阵营
                    true, // 有杀手能力
                    SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE,
                    true)
                    .setComponentKey(ModComponents.NINJA)
                    .setCanSeeCoin(true)
                    .setDefaultMax(1));

    // 暗影（杀手阵营）
    // 技能：暗影步 - 隐身+自动位移，最多存储3次，每次回转CD30秒，开局1次
    // 商店同普通杀手
    public static SRERole GHOSTOFANYING = TMMRoles.registerRole(
            new NormalRole(
                    GHOSTOFANYING_ID,
                    new Color(130, 40, 100).getRGB(), // 紫色中带红
                    false,  // 非乘客阵营（杀手）
                    true,   // 有杀手能力
                    SRERole.MoodType.FAKE, // 虚假心情
                    Integer.MAX_VALUE, // 无限冲刺
                    true    // 隐藏计分板
            )
                    .setComponentKey(ModComponents.GHOSTOFANYING)
                    .setCanSeeCoin(true)
                    .setCanSeeTime(true)
                    .setDefaultMax(1));

    /**
     * 怀旧者（杀手阵营）。
     * - 处于「里世界」时：视角灰白，对所有阵营隐身、奔跑无声无粒子、不可被看见/听见/攻击；
     * 但身处里世界无法击杀任何人，只能潜行/开锁/侦察。
     * - 商店仅出售撬锁器与刀。
     * - 当场上仅剩怀旧者一名杀手时，里世界崩塌，现身为普通杀手并可正常击杀。
     */
    public static SRERole NOSTALGIST = TMMRoles.registerRole(new NostalgistRole(
            NOSTALGIST_ID, // 角色 ID
            new Color(150, 160, 170).getRGB(), // 灰白色 - 代表里世界
            false, // isInnocent = 杀手阵营
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺
            true // 隐藏计分板
    ).addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, 99999, 0, false, false, false)))
            .setComponentKey(ModComponents.NOSTALGIST).setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false).setDefaultMax(1).setDefaultEnableChance(2500);

    public static SRERole WRAITH_ASSASSIN = TMMRoles.registerRole(new WraithAssassinRole(
            WRAITH_ASSASSIN_ID,
            new Color(49, 91, 124).getRGB(),
            false,
            true,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true))
            .setComponentKey(ModComponents.WRAITH_ASSASSIN)
            .setCanSeeCoin(true)
            .setCanUseInstinct(true)
            .setCanSeeTeammateKiller(true)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            .setDefaultEnableChance(2500)
            .setDefaultEnableNeededPlayerCount(12);

    public static SRERole DELAYER = TMMRoles.registerRole(new NormalRole(
            DELAYER_ID,
            new Color(100, 100, 200).getRGB(), // 淡蓝紫色
            false, // 非乘客阵营
            true, // 有杀手能力
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE, // 无限冲刺 / 疲劳
            true // 隐藏计分板
    )).setRoleData(org.agmas.noellesroles.role_data.killer.DelayerRoleData::new).setCanSeeCoin(true).setDefaultMax(1).setDefaultEnableChance(8000);
    public static SRERole ELF = TMMRoles.registerRole(
            new NormalRole(ELF_ID, new Color(106, 255, 179).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setVigilanteTeam(true).setCanSeeCoin(true).setCanPickUpRevolver(false).setCanAutoAddMoney(true)
            .setSpecialVigilante(true).setDefaultMax(1).setDefaultEnableChance(7000)
            .setRefreshableSpecialVigilante(1000, true);
    public static final SRERole STINKY_PENGUIN = TMMRoles.registerRole(new PenguinRole())
            .setDefaultMax(1).setDefaultEnableChance(1000);

    public static final ResourceLocation GUARD_ID = Noellesroles.id("guard");
    public static SRERole GUARD = TMMRoles.registerRole(
            new NormalRole(GUARD_ID, new Color(170, 170, 170).getRGB(), true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false) {
                @Override
                public java.util.function.Predicate<net.minecraft.world.item.Item> cantPickupItem(
                        net.minecraft.world.entity.player.Player player) {
                    return item -> {
                        // 检查是否是左轮手枪或巡警手枪
                        if (item == io.wifi.starrailexpress.index.TMMItems.REVOLVER
                                || item == org.agmas.noellesroles.init.ModItems.PATROLLER_REVOLVER) {
                            // 检查主手、副手和背包是否有警棍
                            if (player.getMainHandItem()
                                    .is(org.agmas.noellesroles.init.ModItems.BATON))
                                return true;
                            if (player.getOffhandItem()
                                    .is(org.agmas.noellesroles.init.ModItems.BATON))
                                return true;
                            for (int i = 0; i < player.getInventory()
                                    .getContainerSize(); i++) {
                                if (player.getInventory().getItem(i).is(
                                        org.agmas.noellesroles.init.ModItems.BATON))
                                    return true;
                            }
                            return false;
                        }
                        return false;
                    };
                }
            }).setCanSeeCoin(true).setCanPickUpRevolver(true).setCanAutoAddMoney(false)
            .setVigilanteTeam(true)
            .setDefaultMax(1).setCanSetSpawnInfoInConfig(false);

    /**
     * 警卫角色
     * - 属于警长阵营 (isInnocent = true, setVigilanteTeam = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 技能：完成两个任务后可获得一把左轮手枪（单局仅触发一次）
     * - 商店：可花费150金币购买手铐
     */
    public static SRERole SHERIFF = TMMRoles.registerRole(
            new NormalRole(SHERIFF_ID, 0x1B8AE5, true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false) {
                private final java.util.Map<java.util.UUID, Integer> sheriffTaskCounts = new java.util.HashMap<>();
                private final java.util.Set<java.util.UUID> sheriffHasReceivedRevolver = new java.util.HashSet<>();

                @Override
                public void onFinishQuest(Player player, String quest) {
                    java.util.UUID playerUuid = player.getUUID();
                    // 如果已经获得过左轮手枪，不再处理
                    if (sheriffHasReceivedRevolver.contains(playerUuid))
                        return;

                    int count = sheriffTaskCounts.getOrDefault(playerUuid, 0) + 1;
                    sheriffTaskCounts.put(playerUuid, count);

                    if (count >= 2) {
                        sheriffHasReceivedRevolver.add(playerUuid);
                        player.addItem(io.wifi.starrailexpress.index.TMMItems.REVOLVER
                                .getDefaultInstance().copy());
                        player.displayClientMessage(
                                net.minecraft.network.chat.Component.translatable(
                                        "message.noellesroles.sheriff.revolver_received")
                                        .withStyle(net.minecraft.ChatFormatting.GOLD),
                                true);
                    }
                }

                @Override
                public void onInit(net.minecraft.server.MinecraftServer server, ServerPlayer player) {
                    // 每局开始时重置任务计数
                    sheriffTaskCounts.remove(player.getUUID());
                    sheriffHasReceivedRevolver.remove(player.getUUID());
                }

                @Override
                public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer,
                        net.minecraft.resources.ResourceLocation deathReason) {
                    // 未解锁左轮手枪前死亡：在死亡位置掉落一把左轮手枪
                    dropUnearnedRevolverOnDeath(victim, sheriffHasReceivedRevolver);
                    super.onDeath(victim, spawnBody, killer, deathReason);
                }
            })
            .setVigilanteTeam(true).setCanPickUpRevolver(true).setCanAutoAddMoney(true);

    /**
     * 点穴大师（警察阵营）。
     * - 属于警长/警察阵营 (isInnocent = true, setVigilanteTeam = true)
     * - 无本能 (canUseInstinct 默认 false)
     * - 正常体力 (TMMRoles.CIVILIAN.getMaxSprintTime)
     * - 正常理智 (SRERole.MoodType.REAL)
     * - 先注册骨架，技能待后续实装
     */
    public static SRERole DIANXUE_MASTER = TMMRoles.registerRole(
                    new NormalRole(DIANXUE_MASTER_ID, new Color(40, 90, 200).getRGB(), // 警蓝色
                            true, false, SRERole.MoodType.REAL,
                            TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setVigilanteTeam(true).setCanSeeCoin(true).setCanPickUpRevolver(false)
            .setComponentKey(ModComponents.DIANXUE_MASTER)
            .setDefaultMax(1);

    /**
     * 鬼眼·杨间（警长阵营）。完成两个任务后获得左轮手枪。
     * - 被动·鬼眼：每隔 16 秒自动扫描周身 20 格，短暂（2 秒）以白色直觉显示所有玩家轮廓。
     * - 主动·诡域（冷却 70 秒）：在脚下展开半径 12 格、持续 6 秒的领域。领域内所有人减速（缓慢 II）；
     * 领域内杀手无法开启透视；除杨间外所有人失明并陷入黑暗。
     */
    public static SRERole GHOST_EYE = TMMRoles.registerRole(
            new EggRole(GHOST_EYE_ID, new Color(132, 196, 200).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false) {
                private final java.util.Map<java.util.UUID, Integer> taskCounts = new java.util.HashMap<>();
                private final java.util.Set<java.util.UUID> hasReceivedRevolver = new java.util.HashSet<>();

                @Override
                public void onFinishQuest(Player player, String quest) {
                    java.util.UUID playerUuid = player.getUUID();
                    // 如果已经获得过左轮手枪，不再处理
                    if (hasReceivedRevolver.contains(playerUuid))
                        return;
                    int count = taskCounts.getOrDefault(playerUuid, 0) + 1;
                    taskCounts.put(playerUuid, count);
                    if (count >= 2) {
                        hasReceivedRevolver.add(playerUuid);
                        player.addItem(io.wifi.starrailexpress.index.TMMItems.REVOLVER
                                .getDefaultInstance().copy());
                        player.displayClientMessage(
                                net.minecraft.network.chat.Component.translatable(
                                        "message.noellesroles.ghost_eye.revolver_received")
                                        .withStyle(net.minecraft.ChatFormatting.GOLD),
                                true);
                    }
                }

                @Override
                public void onInit(net.minecraft.server.MinecraftServer server, ServerPlayer player) {
                    // 每局开始时重置任务计数
                    taskCounts.remove(player.getUUID());
                    hasReceivedRevolver.remove(player.getUUID());
                }

                @Override
                public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer,
                        net.minecraft.resources.ResourceLocation deathReason) {
                    // 未解锁左轮手枪前死亡：在死亡位置掉落一把左轮手枪
                    dropUnearnedRevolverOnDeath(victim, hasReceivedRevolver);
                    super.onDeath(victim, spawnBody, killer, deathReason);
                }
            })
            .setVigilanteTeam(true).setCanPickUpRevolver(true).setCanAutoAddMoney(true)
            .setComponentKey(ModComponents.GHOST_EYE)
            .setSpecialVigilante(true).setDefaultMax(1).setDefaultEnableChance(9000)
            .setDefaultEnableNeededPlayerCount(8);

    /**
     * 警长 / 鬼眼·杨间 共用：在尚未通过完成两个任务解锁左轮手枪、且身上也没有左轮手枪时死亡，
     * 于死亡位置掉落一把左轮手枪。
     */
    private static void dropUnearnedRevolverOnDeath(Player victim, java.util.Set<java.util.UUID> received) {
        if (!(victim instanceof ServerPlayer sp))
            return;
        if (received.contains(sp.getUUID()))
            return;
        for (ItemStack stack : sp.getInventory().items) {
            if (stack.is(io.wifi.starrailexpress.index.TMMItems.REVOLVER))
                return;
        }
        sp.drop(io.wifi.starrailexpress.index.TMMItems.REVOLVER.getDefaultInstance().copy(), false);
    }

    public static SRERole WIND_YAOSE = TMMRoles.registerRole(
            new ExtraEffectRole(WIND_YAOSE_ID, new Color(127, 231, 255).getRGB(),
                    false, false, SRERole.MoodType.FAKE,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false).addEffect(
                            new MobEffectInstance(
                                    MobEffects.INVISIBILITY,
                                    30 * 20, // 持续时间 60s（tick）
                                    1, // 等级（0 = 速度 I）
                                    true, // ambient（环境效果，如信标）
                                    false, // showParticles（显示粒子）
                                    true // showIcon（显示图标）
                            )))
            .setCanSeeCoin(true).setCanPickUpRevolver(false).setNeutrals(true).setCanUseInstinct(true)
            .setNeutralForKiller(true);
    public static SRERole CHEF = TMMRoles.registerRole(
            new ChefRole(CHEF_ID, new Color(229, 255, 0).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setCanPickUpRevolver(true)
            .setRoleData(org.agmas.noellesroles.role_data.neutral.ChefRoleData::new)
            .setComponentKey(FoodDrinkGlowComponent.KEY);
    public static SRERole CAKE_MAKER = TMMRoles.registerRole(
            new CakeMakerRole(CAKE_MAKER_ID, new Color(244, 173, 193).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setCanPickUpRevolver(true).setDefaultEnableNeededPlayerCount(8);
    /**
     * 机动者角色 - 平民阵营
     * - 登车标语：做最快的那个人
     * - 被动·滑铲：着地疾跑中按下蹲键朝当前朝向跪滑出去（空中无法触发；冷却剩余 2.5~1.5 秒期间也无法起滑）
     * （可滑窗口内按剩余冷却分两档：1.5~0.7 秒 0.7→2.1 格；0.7~0 秒 2.1→4.5 格），不额外消耗体力。
     * - 特殊机制·滑铲跳：滑铲期间按下跳键向前跃进，跃距 = 本次滑铲距离 × 0.7，方向取按跳时的玩家朝向
     * （滑行中转领带出斜向跃起），不消耗体力；滑铲动作结束后 0.4 秒内按下跳键仍算衔接跃进。
     * - 主动·超载（冷却 100 秒）：25 秒内体力上限翻倍并获得速度 I，开启时回复「翻倍后上限」65% 的体力，
     * 期间 HUD 显示剩余秒数；超载期间击杀玩家则超载延长 10 秒且体力回满。
     * - 真实心情、看不到游戏计时、体力有限（取自平民基准）
     */
    public static SRERole JIDONGZHE = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.innocence.jidongzhe.JidongzheRole(
                    JIDONGZHE_ID, new Color(70, 190, 210).getRGB(), // 机动青
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true)
            .setRoleData(org.agmas.noellesroles.game.roles.innocence.jidongzhe.JidongzheRoleData::new)
            // 体力上限随超载状态即时计算：服务端结算与客户端 HUD 都会走这个 supplier
            .setMaxSprintTime(org.agmas.noellesroles.game.roles.innocence.jidongzhe.JidongzheRole::staminaCap)
            .setDefaultMax(1);
    // 冒险家
    public static SRERole ADVENTURER = TMMRoles.registerRole(
            new AdventurerRole(ADVENTURER_ID, new Color(34, 139, 34).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, false))
            .setCanSeeCoin(true).setCanPickUpRevolver(true).setCanJumpManhole(true).setCanAcrossFog(true)
            .setComponentKey(AdventurerPlayerComponent.KEY).setDefaultEnableNeededPlayerCount(6)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.TRAP).setDefaultMax(0)
            .setCanBeRandomedByOtherRoles(false);
    // 红尘客
    public static SRERole WAYFARER = TMMRoles.registerRole(
            new NormalRole(WAYFARER_ID, new Color(255, 54, 105).getRGB(),
                    false, false, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, false))
            .setCanSeeCoin(true).setNeutrals(true).setCanPickUpRevolver(false)
            .setComponentKey(ModComponents.WAYFARER).setCanUseInstinct(false).setCanSeeBodyDeathReason(true)
            .setDefaultEnableChance(2500).setDefaultEnableNeededPlayerCount(10);
    public static final ResourceLocation CUCKOO_ID = Noellesroles.id("cuckoo");

    public static SRERole CUCKOO = TMMRoles.registerRole(
            new NormalRole(CUCKOO_ID, new Color(200, 170, 60).getRGB(),
                    false, false, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, true))
            .setCanSeeCoin(true).setComponentKey(ModComponents.CUCKOO).setCanBeRandomedByOtherRoles(false)
            .setCanUseInstinct(true).setNeutrals(true).setDefaultMax(1).setDefaultEnableChance(4500);
    public static SRERole JESTER = TMMRoles
            .registerRole(new NormalRole(JESTER_ID, new Color(186, 85, 211).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
                @Override
                public ResourceLocation getPsychoSkin(Player player, boolean isSlim) {
                    return SRE.id("textures/entity/custom_psycho/jester.png");
                };
            })
            .setNeutralForKiller(true).setCanSeeTeammateKiller(false).setCanUseInstinct(true)
            .setPassiveIncome(true)
            .setServerGameTickEvent((sp, cca) -> JesterHandler.handler(sp, cca))
            .setDefaultMax(1);
    // 船长：技能「舱门调度」的逻辑集中在 ConductorRoleData 中（RoleData API）
    public static SRERole CONDUCTOR = TMMRoles
            .registerRole(new NormalRole(CONDUCTOR_ID, new Color(184, 134, 11).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setRoleData(org.agmas.noellesroles.role_data.innocence.ConductorRoleData::new)
            .setCanSeeCoin(true)
            .setDefaultMax(1);
    public static SRERole BARTENDER = TMMRoles
            .registerRole(new NormalRole(BARTENDER_ID, new Color(217, 241, 240).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setComponentKey(FoodDrinkGlowComponent.KEY).setDefaultMax(1);
    public static SRERole NOISEMAKER = TMMRoles
            .registerRole(new NormalRole(NOISEMAKER_ID, new Color(200, 255, 0).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false) {
                @Override
                public void onDeathWithBody(Player victim, boolean spawnBody, @Nullable Player killer,
                        ResourceLocation deathReason, PlayerBodyEntity playerBodyEntity) {
                    super.onDeathWithBody(victim, spawnBody, killer, deathReason, playerBodyEntity);
                    SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
                            .get(victim.level());
                    if (gameWorldComponent.isRole(victim, ModRoles.NOISEMAKER)) {
                        playerBodyEntity.addEffect(
                                new MobEffectInstance(MobEffects.GLOWING, 20 * 60, 0));
                        var serverLevel = victim.level();
                        for (Player p : serverLevel.players()) {
                            if (p.isSpectator()) {
                                continue;
                            }
                            if (!GameUtils.isPlayerAliveAndSurvival(p)) {
                                continue;
                            }
                            serverLevel.playSound(
                                    p,
                                    victim.getX(),
                                    victim.getY(),
                                    victim.getZ(),
                                    SoundEvents.WITHER_DEATH,
                                    SoundSource.MASTER,
                                    3.0F,
                                    1.0F);
                        }
                    }
                }
            }).setDefaultMax(1);
    public static SRERole AWESOME_BINGLUS = TMMRoles
            .registerRole(new NormalRole(AWESOME_BINGLUS_ID, new Color(155, 255, 168).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setDefaultMax(1);
    public static SRERole VOODOO = TMMRoles
            .registerRole(new NormalRole(VOODOO_ID, new Color(128, 114, 253).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false)
                    .setComponentKey(VoodooPlayerComponent.KEY))
            .setDefaultMax(1);
    public static SRERole RECALLER = TMMRoles
            .registerRole(new NormalRole(RECALLER_ID, new Color(135, 206, 235).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false)
                    .setComponentKey(RecallerPlayerComponent.KEY))
            .setDefaultMax(1);
    public static SRERole BETTER_VIGILANTE = TMMRoles
            .registerRole(new NormalRole(BETTER_VIGILANTE_ID, new Color(0, 255, 255).getRGB(), true, false,
                    SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime(), false)
                    .setComponentKey(BetterVigilantePlayerComponent.KEY))
            .setCanBeRandomedByOtherRoles(false).setDefaultMax(0)
            .setCanUseSpVanillaWeapon(true)
            // 巡警的强化形态，由巡警派生而来，不允许用自选卡直接指定
            .setSelfSelectable(false);
    public static SRERole BROADCASTER = TMMRoles
            .registerRole(new NormalRole(BROADCASTER_ID, new Color(0, 255, 0).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), true)
                    .setComponentKey(BroadcasterPlayerComponent.KEY))
            .setDefaultMax(1);
    public static SRERole GHOST = TMMRoles
            .registerRole(new NormalRole(GHOST_ID, new Color(200, 200, 200).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), true))
            .setDefaultMax(1).setHiddenForRoleRotation(true);
    public static SRERole DOCTOR = TMMRoles
            .registerRole(new NormalRole(DOCTOR_ID, new Color(30, 144, 255).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSetSpawnInfoInConfig(true).setDefaultMax(0);
    public static SRERole ATTENDANT = TMMRoles
            .registerRole(new NormalRole(ATTENDANT_ID, (new Color(198, 185, 36)).getRGB(),
                    true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(),
                    false));
    public static SRERole PATROLLER = TMMRoles
            .registerRole(new NormalRole(PATROLLER_ID, 0x2F6BFF, true, false, SRERole.MoodType.REAL,
                    io.wifi.starrailexpress.game.GameConstants.getInTicks(0, 10), false) {
                @Override
                public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer,
                                    net.minecraft.resources.ResourceLocation deathReason) {
                    // 巡警身上不带枪死亡时，也在死亡位置掉落一把巡警手枪，
                    // 与「带枪死亡会掉枪」的行为保持一致（身上已有枪时交由通用掉枪逻辑处理，避免重复掉落）。
                    if (victim instanceof ServerPlayer sp) {
                        boolean hasGun = false;
                        for (ItemStack stack : sp.getInventory().items) {
                            if (stack.is(org.agmas.noellesroles.init.ModItems.PATROLLER_REVOLVER)
                                    || stack.is(TMMItems.REVOLVER)) {
                                hasGun = true;
                                break;
                            }
                        }
                        if (!hasGun
                                && !sp.getOffhandItem()
                                .is(org.agmas.noellesroles.init.ModItems.PATROLLER_REVOLVER)
                                && !sp.getOffhandItem().is(TMMItems.REVOLVER)) {
                            sp.drop(new ItemStack(org.agmas.noellesroles.init.ModItems.PATROLLER_REVOLVER), false);
                        }
                    }
                    super.onDeath(victim, spawnBody, killer, deathReason);
                }
            })
            .setVigilanteTeam(true).setComponentKey(PatrollerPlayerComponent.KEY)
            .setCanPickUpRevolver(true).setSpecialVigilante(true).setDefaultMax(1)
            .setDefaultEnableChance(8000)
            .setRefreshableSpecialVigilante(2000, true);


    /**
     * 里昂（警长阵营）。
     * - 警长阵营（isInnocent = true, setVigilanteTeam = true），不能使用杀手能力。
     * - 开局拥有一把左轮手枪（{@link io.wifi.starrailexpress.index.TMMItems#REVOLVER}，死亡时掉落）。
     * - 格斗体术（按 G 触发，见 {@link org.agmas.noellesroles.AbilityHandler}）：向面前玩家猛踹一脚，
     * 造成较远击退与减速。
     * - 被动「幸存之人」（见
     * {@link org.agmas.noellesroles.game.roles.vigilante.leon.LeonPlayerComponent}）：
     * 场上剩 6 人时获得蓝色草药（刷新格斗体术），剩 3 人时获得红色草药（套盾，不可叠加）。
     * - 不与远征队等任何修饰符共存（见 {@link org.agmas.noellesroles.game.modifier.NRModifiers}）。
     */
    public static SRERole LEON = TMMRoles
            .registerRole(new NormalRole(LEON_ID, 0x2E6FB0, true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false)
                    .setVigilanteTeam(true)
                    .setComponentKey(
                            org.agmas.noellesroles.game.roles.vigilante.leon.LeonPlayerComponent.KEY))
            .setCanPickUpRevolver(true).setDefaultMax(1).setDefaultEnableChance(5000)
            .setDefaultEnableNeededPlayerCount(12)
            .setSpecialVigilante(true);

    /**
     *  黑警 - 中立阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 无技能
     */
    public static SRERole CORRUPT_COP = TMMRoles.registerRole(new NormalRole(
                    CORRUPT_COP_ID,
                    new Color(0, 0, 0).getRGB(),
                    false, // isInnocent：不是平民
                    false, // canUseKiller：不能使用杀手技能
                    SRERole.MoodType.FAKE, // 假心情条
                    Integer.MAX_VALUE, // 无限冲刺时间
                    false // 是否隐藏计分板（按你需求改）
            ))
            .setNeutrals(true) // 中立阵营
            .setCanSeeCoin(true)
            .setCanSeeTime(true)
            .setComponentKey(ModComponents.CORRUPT_COP)
            .setDefaultMax(1)
            .setDefaultEnableChance(4000)
            .setDefaultEnableNeededPlayerCount(12)
            .addBothRelatedModifier(TraitorAndModifiers.CORRUPTION);


    /**
     * 西部牛仔（警长阵营）。
     * - 警长阵营（isInnocent = true, setVigilanteTeam = true），不能使用杀手能力。
     * - 初始武器：一把左轮手枪（死亡时不掉落）。
     * - 死亡后掉落一把左轮手枪。
     * - 用枪误杀平民时，牛仔自身死亡（小脑惩罚，不影响红海军）。
     * - 商店：绳索（175金币）、雪茄（20金币，抽一口获得 5 秒速度 I）。
     * - 背包界面（按 E）可花费 200 金币拉取一名玩家进行决斗，见 {@code CowboyDuelManager}。
     */
    public static SRERole NIUZAI_JUEDOUBA = TMMRoles.registerRole(
            new NormalRole(NIUZAI_JUEDOUBA_ID, 0x8B4513, true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false) {

                @Override
                public java.util.List<net.minecraft.world.item.ItemStack> getDefaultItems() {
                    java.util.List<net.minecraft.world.item.ItemStack> items = new java.util.ArrayList<>();
                    items.add(io.wifi.starrailexpress.index.TMMItems.REVOLVER.getDefaultInstance());
                    return items;
                }

                @Override
                public java.util.List<io.wifi.starrailexpress.util.ShopEntry> getShopEntries() {
                    java.util.ArrayList<io.wifi.starrailexpress.util.ShopEntry> shop = new java.util.ArrayList<>();
                    // 注：绳索（原 175 金币）已移除，牛仔商店现在只有雪茄。
                    // 雪茄 - 20金币：来自 libs/wathe-extra-items（watheextraitems:cigar）。
                    // 抽一口 30 秒内只能一次，速度效果由 CowboyDuelManager 补（模组本身无增益）。
                    // 该模组未安装时 cigarItem() 返回 null，这里跳过该条目而不是崩。
                    var cigar = org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager
                            .cigarItem();
                    if (cigar != null) {
                        shop.add(new io.wifi.starrailexpress.util.ShopEntry(
                                cigar.getDefaultInstance(),
                                20,
                                io.wifi.starrailexpress.util.ShopEntry.Type.TOOL) {
                            @Override
                            public boolean canBuy(@org.jetbrains.annotations.NotNull
                            net.minecraft.world.entity.player.Player player) {
                                // 背包里只能有一个雪茄：已经有了就不给买
                                return !org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager
                                        .hasCigar(player);
                            }
                        });
                    }
                    return shop;
                }

                @Override
                public void onInit(net.minecraft.server.MinecraftServer server,
                        net.minecraft.server.level.ServerPlayer player) {
                    // 每局开始时重置弹药重置计时器
                    org.agmas.noellesroles.component.ModComponents.COWBOY.get(player).init();
                }
            })
            .setVigilanteTeam(true)
            .setComponentKey(
                    org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyPlayerComponent.KEY)
            .setCanPickUpRevolver(true).setCanAutoAddMoney(true);

    /**
     * 搜救员角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 专属商店：绳索(150金币)、裹尸袋(150金币)
     * - 只在中级及高级场中出现
     */
    // 搜救员角色 - 乘客阵营
    public static SRERole RESCUER = TMMRoles.registerRole(new NormalRole(
            RESCUER_ID, // 角色 ID
            new Color(255, 140, 0).getRGB(), // 橙色 - 代表救援
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setRoleData(org.agmas.noellesroles.role_data.killer.DelayerRoleData::new).setCanSeeCoin(true);

    /**
     * 消防员角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 专属商店：消防斧(150金币)、灭火器(150金币)
     * - 只在中级及高级场中出现
     */
    // 消防员角色 - 乘客阵营
    public static SRERole FIREFIGHTER = TMMRoles.registerRole(new NormalRole(
            FIREFIGHTER_ID, // 角色 ID
            new Color(255, 69, 0).getRGB(), // 红橙色 - 代表消防
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setDefaultMax(0)
            .setRoleData(org.agmas.noellesroles.role_data.innocence.FirefighterRoleData::new);

    /**
     * 会计角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 被动：每60秒获得25金币
     * - 技能：蹲下按技能键切换收入/支出模式，直接按技能键花费175金币发动技能
     * - 收入模式：查看目标玩家金币量是否超过300
     * - 支出模式：查看半径4格内玩家30秒内总支出金币数量的大致范围
     * - 专属商店：存折(100金币)
     */
    // 会计角色 - 乘客阵营
    public static SRERole ACCOUNTANT = TMMRoles.registerRole(new NormalRole(
            ACCOUNTANT_ID, // 角色 ID
            new Color(46, 139, 87).getRGB(), // 海绿色 - 代表会计的稳重与秩序
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setRoleData(org.agmas.noellesroles.role_data.innocence.AccountantRoleData::new);

    /**
     * 敛财者角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 技能：花费 100 金币恢复 100% 理智值，冷却 90 秒
     */
    public static SRERole ILIKEMONEY = TMMRoles.registerRole(new NormalRole(
            ILIKEMONEY_ID, // 角色 ID
            new Color(0, 100, 0).getRGB(), // 深绿色 - 代表敛财者对金钱的渴望
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true);

    /**
     * 药剂师角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 被动：持续蹲下每30秒获取一次药剂素材
     * - 技能：蹲下按技能键切换药剂，直接按技能键调制药剂
     * - 药剂：肾上腺素(100金币)、抗生素(100金币)、鹤顶红(200金币)、狗皮膏药(150金币)
     * - 限制：每种药剂只能调两次
     */
    // 药剂师角色 - 乘客阵营
    public static SRERole ALCHEMIST = TMMRoles.registerRole(new NormalRole(
            ALCHEMIST_ID, // 角色 ID
            new Color(128, 0, 128).getRGB(), // 紫色 - 代表药剂
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setComponentKey(AlchemistPlayerComponent.KEY);

    /**
     * 术士角色
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 技能：按下技能键花费125金币为前方最近玩家施加术语（射线距离6格）
     * - Shift+技能键切换当前术语
     * - 术语：速(15秒速度1) / 疾(减20s技能冷却+3s道具cd) / 缓(5秒缓慢2) / 聪(恢复15%理智)
     */
    // 术士角色 - 乘客阵营
    public static SRERole SHUSHI = TMMRoles.registerRole(new NormalRole(
            SHUSHI_ID, // 角色 ID
            new Color(180, 40, 120).getRGB(), // R180 G40 B120 - 深紫红色
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setComponentKey(ModComponents.SHUSHI);

    /**
     * 潜水员角色
     * - 属于平民阵营 (isInnocent = true)
     * - 无限体力 (Integer.MAX_VALUE)
     * - 自带水下呼吸效果
     * - 可以购买潜水头盔(125金币)和潜水靴(225金币)
     * - 潜水头盔：提供水下呼吸和海豚恩惠1，可以丢出给其他人，渲染为钻石头盔
     * - 潜水靴：自带深海探索者3，渲染为金靴子
     * - 技能：按技能键脱掉身上的装备
     */
    // 潜水员角色 - 乘客阵营
    public static SRERole DIVER = TMMRoles.registerRole(new ExtraEffectRole(
            DIVER_ID, // 角色 ID
            new Color(0, 105, 148).getRGB(), // 深青色 - 代表海洋
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            Integer.MAX_VALUE, // 无限冲刺时间
            false // 不隐藏计分板
    ).addEffect(
            new MobEffectInstance(
                    MobEffects.WATER_BREATHING,
                    30 * 20, // 持续时间 60s（tick）
                    0, // 等级（水下呼吸 I）
                    true, // ambient（环境效果，如信标）
                    false, // showParticles（显示粒子）
                    true // showIcon（显示图标）
            )))
            .setCanSeeCoin(true).setComponentKey(DiverPlayerComponent.KEY)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.UNDERWATER).setDefaultMax(0);

    /**
     * 特警角色
     * - 属于警长阵营 (isInnocent = true, setVigilanteTeam = true)
     * - 仅在特定地图生成（areas1/areas3/areas4/areas7/areas10）
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 无法捡起左轮手枪
     * - 开局物品：狙击枪、马格南子弹×1
     * - 专属商店：马格南子弹(150金币)、瞄准镜(100金币)、铁门钥匙(75金币)
     */
    // 特警角色 - 警长阵营
    public static SRERole SWAST = TMMRoles.registerRole(new NormalRole(
            SWAST_ID, // 角色 ID
            new Color(0, 191, 255).getRGB(), // 深天蓝色 - 代表特警的专业与冷静
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setVigilanteTeam(true).setCanPickUpRevolver(false)
            .setServerGameTickEvent((player, gameComponent) -> {
                org.agmas.noellesroles.game.roles.vigilante.swast.SwastTickHandler.serverTick(player,
                        gameComponent);
            }).setSpecialVigilante(true).setSpecialMapRole(SRERole.SpecialMapRoleMap.BIGMAP)
            .setDefaultMax(1).setDefaultEnableChance(7000);

    /**
     * 武术教官角色
     * - 属于警长阵营 (isInnocent = true, setVigilanteTeam = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 无法捡起左轮手枪
     * - 开局物品：双节棍
     */
    // 武术教官角色 - 警长阵营
    public static SRERole MARTIAL_ARTS_INSTRUCTOR = TMMRoles.registerRole(new NormalRole(
            MARTIAL_ARTS_INSTRUCTOR_ID, // 角色 ID
            new Color(255, 170, 0).getRGB(), // 琥珀金 - 代表武术的荣耀与威严
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            (int) (TMMRoles.CIVILIAN.getMaxSprintTime() * 2.5), // 2.5倍平民体力
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setVigilanteTeam(true).setCanPickUpRevolver(false)
            .setSpecialVigilante(true).setDefaultMax(1).setDefaultEnableChance(6000);

    /**
     * 海王角色
     * - 属于警长阵营 (isInnocent = true, setVigilanteTeam = true)
     * - 仅在areas14地图生成
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 无限体力
     * - 在计分板上显示
     * - 无法捡起左轮手枪
     * - 开局物品：忠诚3的三叉戟
     * - 专属商店：普通三叉戟(150金币)
     */
    // 海王角色 - 警长阵营
    public static SRERole SEA_KING = TMMRoles.registerRole(new ExtraEffectRole(
            SEA_KING_ID, // 角色 ID
            new Color(0, 180, 216).getRGB(), // 海洋蓝 - 代表海王的海洋力量
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            Integer.MAX_VALUE, // 无限体力
            false // 不隐藏计分板
    ).addEffect(
            new MobEffectInstance(
                    MobEffects.WATER_BREATHING,
                    30 * 20, // 持续时间 60s（tick）
                    0, // 等级（水下呼吸 I）
                    true, // ambient（环境效果，如信标）
                    false, // showParticles（显示粒子）
                    true // showIcon（显示图标）
            )))
            .setCanSeeCoin(true).setVigilanteTeam(true).setCanPickUpRevolver(false)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.UNDERWATER).setDefaultMax(1);

    /**
     * 水鬼角色
     *
     * 杀手阵营，假心情，无限体力
     *
     * 武器：激流2三叉戟（Mixin实现）
     *
     * 商店：可花费100金币购买开锁器，150金币购买下雨
     *
     * 技能：按下技能键获得10秒海豚的恩惠1，冷却40秒
     *
     * 被动：在非水中环境超过90秒时会死亡（死因：干涸而死）
     */
    public static SRERole WATER_GHOST = TMMRoles.registerRole(new ExtraEffectRole(
            WATER_GHOST_ID, // 角色 ID
            new Color(30, 100, 180).getRGB(), // 深蓝色 - 代表水鬼的水属性
            false, // isInnocent = 非乘客阵营（杀手）
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限体力
            true // 隐藏计分板
    ).addEffect(
            new MobEffectInstance(
                    MobEffects.WATER_BREATHING,
                    30 * 20, // 持续时间 60s（tick）
                    0, // 等级（水下呼吸 I）
                    true, // ambient（环境效果，如信标）
                    false, // showParticles（显示粒子）
                    true // showIcon（显示图标）
            )))
            .setComponentKey(ModComponents.WATER_GHOST).setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false).setSpecialMapRole(SRERole.SpecialMapRoleMap.UNDERWATER)
            .setDefaultMax(1);

    // 杀手阵营角色
    public static SRERole CLEANER = TMMRoles
            .registerRole(new NormalRole(CLEANER_ID, new Color(255, 1, 124).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setCanPickUpRevolver(true));
    public static SRERole MORPHLING = TMMRoles
            .registerRole(new NormalRole(MORPHLING_ID, new Color(220, 20, 60).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setComponentKey(MorphlingPlayerComponent.KEY))
            .setDefaultMax(1);

    /**
     * 静语者角色 - 杀手阵营
     * - 属于杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 假心情 (MoodType.FAKE)
     * - 无限体力 (Integer.MAX_VALUE)
     * - 计分板隐藏
     * - 技能：打开技能页面点击玩家头像，使目标进入静语阶段
     * - 第一阶段（禁言）：45秒 voice_silence + chat_ban
     * - 第二阶段（求助）：30秒 chat_ban，其它玩家可右键解救
     * - 第三阶段（惩罚）：清空心情+体力，全体静语者+120金币
     */
    public static SRERole SILENCER = TMMRoles
            .registerRole(new NormalRole(SILENCER_ID, new Color(160, 40, 100).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setComponentKey(
                            org.agmas.noellesroles.game.roles.killer.silencer.SilencerPlayerComponent.KEY))
            .setDefaultEnableChance(6000).setDefaultMax(1);

    public static SRERole PARTY_KILLER = TMMRoles.registerRole(new NormalRole(PARTY_KILLER_ID,
            new Color(255, 105, 180).getRGB(), // 派对色
            false, // 非乘客（杀手）
            true, // 有杀手功能
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true)).setComponentKey(ModComponents.PARTY).setCanSeeCoin(true).setDefaultMax(1);
    public static SRERole MANIPULATOR = TMMRoles
            .registerRole(new ManipulatorRole(MANIPULATOR_ID, new Color(90, 20, 61).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setComponentKey(ManipulatorPlayerComponent.KEY))
            .setComponentKey(ModComponents.MANIPULATOR).setDefaultMax(0).setSelfSelectable(false);
    public static SRERole PHANTOM = TMMRoles
            .registerRole(new NormalRole(PHANTOM_ID, new Color(80, 5, 5, 192).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
                @Override
                public Item getPsychoItem() {
                    return TMMItems.KNIFE;
                }
            })
            .setComponentKey(ModComponents.ABILITY).setDefaultMax(1);
    public static SRERole SWAPPER = TMMRoles
            .registerRole(new NormalRole(SWAPPER_ID, new Color(255, 0, 255).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setComponentKey(ModComponents.SWAPPER).setDefaultMax(1);
    public static SRERole EXECUTIONER = TMMRoles
            .registerRole(new NormalRole(EXECUTIONER_ID, new Color(74, 27, 5).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
                @Override

                public Item getPsychoItem() {
                    return TMMItems.REVOLVER;
                };
            }
                    .setComponentKey(ExecutionerPlayerComponent.KEY))
            .setDefaultMax(1);

    public static final SRERole STEVE = TMMRoles.registerRole(new SteveRole(Noellesroles.id("steve")))
            .setCanSeeCoin(true).setDefaultMax(1);

    public static final SRERole MIEJIANGUO = TMMRoles.registerRole(new MieRole(Noellesroles.id("miejianguo")))
            .setCanSeeCoin(true).setDefaultMax(1);

    public static final SRERole LVGUIFEN = TMMRoles.registerRole(new GiantRole(Noellesroles.id("lvguifen")))
            .setCanSeeCoin(true).setDefaultMax(1);

    public static final SRERole GANGTIEDAN = TMMRoles.registerRole(new NormalRole(
            Noellesroles.id("gangtiedan"), 0xE94325, true, false, SRERole.MoodType.REAL,
            TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setRoleData(ArmorRoleData::new).setCanSeeCoin(true).setDefaultMax(1);

    public static final SRERole DAGOU = TMMRoles.registerRole(new DogRole(Noellesroles.id("dagou")))
            .setRoleData(org.agmas.noellesroles.game.roles.innocence.dagou.DogRoleData::new)
            .setDefaultMax(1);

    public static final SRERole XIAOHUANXIONG = TMMRoles.registerRole(
            new RaccoonRole(Noellesroles.id("xiaohuanxiong"))).setCanSeeCoin(true).setDefaultMax(1);

    public static final SRERole QIYIDAZHUAN = TMMRoles.registerRole(new NormalRole(
            Noellesroles.id("qiyidazhuan"), 0xFF7024, true, false, SRERole.MoodType.REAL,
            TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setRoleData(PortalRoleData::new).setDefaultMax(1);

    public static final SRERole ZAPI = TMMRoles.registerRole(new ZapiRole(Noellesroles.id("zapi")))
            .setCanSeeCoin(true).setDefaultMax(1);

    public static final SRERole GUNMUGUNMU = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.innocence.gunmugunmu.GunmuRole(Noellesroles.id("gunmugunmu")))
            .setRoleData(GunmuRoleData::new).setCanSeeCoin(true).setDefaultMax(1);

    /** 刺客（杀手阵营）：飞刀与可随时切换的静步。 */
    public static final SRERole ASSASSIN = TMMRoles.registerRole(
            new org.agmas.noellesroles.role.killer.AssassinRole(ASSASSIN_ID))
            .setRoleData(org.agmas.noellesroles.role_data.killer.AssassinRoleData::new)
            .setDefaultMax(1);

    /**
     * 荡索者（杀手阵营）
     * - 杀手透视（本能）+ 杀手心情条（真实心情，由杀手能力自带）
     * - 主动技能「钩爪」：勾住方块后收绳把自己拉过去（慢→快、保留真实动量），
     *   方向键改变方向与动能，跳跃键不断绳、借绳索惯性向上荡起，再次按技能键断开并甩出，命中玩家则双方被拉到中点
     * - 商店：杀手默认商店但无法购买撬锁器
     * - 狂暴模式改为持双枪，结束清除双枪
     */
    public static SRERole RECON_BOT = TMMRoles.registerRole(new org.agmas.noellesroles.role.killer.ReconBotRole(
                    RECON_BOT_ID,
                    new Color(70, 130, 180).getRGB(), // 钢蓝：机械探路
                    SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE,
                    true))
            .setRoleData(org.agmas.noellesroles.role_data.killer.ReconBotRoleData::new)
            .setCanUseInstinct(true)
            .setDefaultMax(1);

    public static SRERole GAMBLER = TMMRoles
            .registerRole(new GamblerRole(GAMBLER_ID, new Color(72, 61, 139).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime(), true))
            .setCanPickUpRevolver(true).setComponentKey(GamblerPlayerComponent.KEY).setNeutrals(true)
            .setDefaultMax(1).setHiddenForRoleRotation(true);
    public static SRERole POISONER = TMMRoles
            .registerRole(new NormalRole(POISONER_ID, (new Color(115, 0, 57)).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setDefaultEnableChance(5500).setDefaultEnableNeededPlayerCount(12);

    // 疫使与毒师互斥生成
    public static SRERole INFECTED = TMMRoles
            .registerRole(new NormalRole(INFECTED_ID, new Color(66, 181, 0).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setNeutralForKiller(true)
            .setCanUseInstinct(true)
            .setDefaultMax(1)
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultEnableChance(5000).setDefaultEnableNeededPlayerCount(12);

    /**
     * 葬仪角色 - 杀手方中立阵营
     * - 杀手方中立阵营 (isInnocent = false, canUseKiller = false, setNeutralForKiller =
     * true)
     * - 假心情系统
     * - 无限冲刺时间
     * - 在计分板上隐藏
     *
     * 技能（蹲下按技能键切换模式）：
     * - 曳柩：对尸体按下技能键，可以拖动尸体，再次按下放下并进入45秒冷却
     * - 丧钟：5格内其他玩家体力上限每次降低10%，最多40%，施术者死亡后解除，冷却60秒
     * - 清洗：消除3格半径内血液，进入45秒冷却
     *
     * 尸匠：拥有造尸能力（搬运KinsWathe中造尸怪bodymaker的技能）
     * - 造出来的尸体物品栏为空
     *
     * 被动-引渡：杀手/杀手方中立/魔术师死亡时向所有杀手、杀手方中立和魔术师广播
     *
     * 商店：乘务员钥匙(100金币)、裹尸袋(150金币)、血瓶(75金币)
     */
    public static SRERole MORTICIAN_BODYMAKER = TMMRoles
            .registerRole(new NormalRole(MORTICIAN_BODYMAKER_ID, new Color(180, 160, 220).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setComponentKey(ModComponents.MORTICIAN_BODYMAKER)
            .setNeutralForKiller(true)
            .setCanUseInstinct(true)
            .setCanSeeCoin(true)
            .setDefaultMax(1);

    public static SRERole CUPID = TMMRoles
            .registerRole(new NormalRole(CUPID_ID, new Color(255, 105, 180).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setComponentKey(ModComponents.CUPID)
            .setNeutralForKiller(true)
            .setCanUseInstinct(true)
            .setCanSeeCoin(true)
            .setDefaultMax(1)
            .setDefaultEnableChance(5000).setDefaultEnableNeededPlayerCount(8);

    public static SRERole SPELLBREAKER = TMMRoles
            .registerRole(new NormalRole(SPELLBREAKER_ID, (new Color(132, 46, 170)).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setComponentKey(SpellbreakerPlayerComponent.KEY))
            .setCanSeeCoin(true).setDefaultMax(1);

    public static SRERole INSANE_KILLER = TMMRoles
            .registerRole(new NormalRole(
                    INSANE_KILLER_ID,
                    new Color(255, 0, 0, 192).getRGB(), false, true, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, true).setComponentKey(InsaneKillerPlayerComponent.KEY));

    // 中立阵营角色
    public static SRERole COMMANDER = TMMRoles.registerRole(
            new NormalRole(COMMANDER_ID, new Color(185, 122, 87).getRGB(),
                    false, false, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, true))
            .setCanSeeCoin(true).setCanPickUpRevolver(false).setNeutrals(true).setNeutralForKiller(true)
            .setCanUseInstinct(true);
    public static SRERole VULTURE = TMMRoles
            .registerRole(new NormalRole(VULTURE_ID, new Color(210, 105, 30).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setComponentKey(VulturePlayerComponent.KEY))
            .setNeutralForKiller(true).setCanSeeTeammateKiller(false).setCanSeeBodyDeathReason(true)
            .setDefaultEnableNeededPlayerCount(8).setDefaultMax(1);

    /**
     * 鹈鹕角色 (Pelican)
     * - 独立胜利中立阵营 (isInnocent = false, canUseKiller = false, setNeutrals(true))
     * - 不帮助杀手阵营 (setNeutralForKiller(false))
     * - 技能：吞噬面前2.15格内的存活玩家进肚子里
     * - 蹲下+技能：释放最后吞噬的玩家
     * - 胜利条件：吞噬开局玩家数80%的玩家
     * - 本能透视范围：25格
     * - 只在12人及以上对局中出现（可配置）
     * - 刷新几率25%（可配置）
     */
    public static SRERole PELICAN = TMMRoles
            .registerRole(new NormalRole(PELICAN_ID, new Color(111, 138, 36).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setComponentKey(
                            org.agmas.noellesroles.game.roles.neutral.pelican.PelicanPlayerComponent.KEY))
            .setNeutrals(true).setNeutralForKiller(false).setCanSeeTeammateKiller(false).setDefaultMax(1)
            .setCanUseInstinct(true).setCanSeeCoin(true).setCanPickUpRevolver(false)
            .setCanBeRandomedByOtherRoles(false).setDefaultEnableNeededPlayerCount(16)
            .setDefaultEnableChance(4000);

    // ==================== Mafia 家族角色 归到彩蛋里 ====================
    public static SRERole GODFATHER = TMMRoles
            .registerRole(new EggRole(GODFATHER_ID, new Color(199, 21, 133).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true))
            .setNeutrals(true).setCanSeeTeammateKiller(false).setCanUseInstinct(true)
            .setCanSeeCoin(true).setOccupiedRoleCount(3).setDefaultMax(1)
            .setCanBeRandomedByOtherRoles(false)
            .setMafiaTeam(true).setDefaultEnableNeededPlayerCount(18).setDefaultEnableChance(2000);
    public static SRERole MAFIOSO = TMMRoles
            .registerRole(new EggRole(MAFIOSO_ID, new Color(218, 112, 214).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true))
            .setNeutrals(true).setCanSeeTeammateKiller(false).setCanUseInstinct(true)
            .setCanSeeCoin(true).setDefaultMax(0).setCanBeRandomedByOtherRoles(false).setMafiaTeam(true)
            // 黑手党链成员：由黑手党体系产生，不允许用自选卡直接指定
            .setSelfSelectable(false);
    public static SRERole JANITOR = TMMRoles
            .registerRole(new EggRole(JANITOR_ID, new Color(255, 105, 180).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true))
            .setNeutrals(true).setCanSeeTeammateKiller(false).setCanUseInstinct(true)
            .setCanSeeCoin(true).setDefaultMax(0).setCanBeRandomedByOtherRoles(false).setMafiaTeam(true)
            .setSelfSelectable(false);
    public static SRERole NUTRITIONIST = TMMRoles
            .registerRole(new EggRole(NUTRITIONIST_ID, new Color(50, 205, 50).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true))
            .setNeutrals(true).setCanSeeTeammateKiller(false).setCanUseInstinct(true)
            .setCanSeeCoin(true).setDefaultMax(0).setCanBeRandomedByOtherRoles(false).setMafiaTeam(true)
            .setSelfSelectable(false);
    public static SRERole PARASOL = TMMRoles
            .registerRole(new EggRole(PARASOL_ID, new Color(0, 139, 139).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true))
            .setNeutrals(true).setCanSeeTeammateKiller(false).setCanUseInstinct(true)
            .setCanSeeCoin(true).setDefaultMax(0).setCanBeRandomedByOtherRoles(false).setMafiaTeam(true)
            .setSelfSelectable(false);

    // 验尸官
    // 技能（搬尸）：对着尸体按技能键搬起尸体，10秒后自动落下，放下后90秒冷却
    public static SRERole CORONER = TMMRoles
            .registerRole(new CoronerRole(CORONER_ID, new Color(122, 122, 122).getRGB(),
                    TMMRoles.CIVILIAN.getMaxSprintTime()))
            .setComponentKey(ModComponents.CORONER)
            .setCanSeeBodyDeathReason(true).setCanSeeBodyRoleInfo(true).setCanSeeBodyItems(true)
            .setDefaultMax(1).setCanSeeBodyKiller(false);

    // ==================== 自定义角色对象定义 ====================
    // 乘客阵营角色
    /**
     * 复仇者角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 开局白板，没有任何物品
     * - 当绑定的玩家死亡时，获得左轮手枪并看到凶手
     * - 绑定方式：默认随机，可配置为瞄准绑定
     */
    public static SRERole AVENGER = TMMRoles.registerRole(new NormalRole(
            AVENGER_ID, // 角色 ID
            new Color(255, 140, 0).getRGB(), // 橙黄色 - 代表复仇的火焰
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setComponentKey(AvengerPlayerComponent.KEY));

    /**
     * 滑头鬼角色
     * - 不属于乘客阵营 (isInnocent = false)
     * - 不能使用杀手能力 (canUseKiller = false)，但有专属商店
     * - 假心情系统
     * - 标准冲刺时间
     * - 在计分板上隐藏
     * - 被动技能：每10秒获取50金币
     * - 专属商店：空包弹(100)、烟雾弹(300)、撬锁器(50)、关灯(200)
     * - 胜利条件：与杀手同胜
     */
    public static SRERole PRANKSTER = TMMRoles.registerRole(new NormalRole(
            PRANKSTER_ID, // 角色 ID
            new Color(176, 196, 222).getRGB(), // 灰色 - 代表滑头鬼的隐匿
            false, // isInnocent = 非乘客阵营
            false, // canUseKiller = 无杀手能力（使用专属商店）
            SRERole.MoodType.FAKE, // 假心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            true // 隐藏计分板
    )).setNeutralForKiller(true).setCanSeeTeammateKiller(false);;

    /**
     * 女巫角色
     * - 中立阵营（偏狼） (isInnocent = false)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 假心情系统
     * - 无限体力
     * - 隐藏计分板
     * - 透视：所有玩家显示为浅红色边框
     * - 被动：每20秒获取50金币
     * - 技能：蹲下15秒获取素材（无声音），蹲下+技能键切换药水，技能键炼制药水
     * - 药水清单（均为喷溅型）：
     *   1. 速度1 15s  150金币 2素材
     *   2. 缓慢2 10s  100金币 1素材
     *   3. 急迫2 10s  200金币 1素材
     *   4. 隐身1 5s   200金币 2素材
     *   5. 失明1+黑暗1 8s  150金币 2素材
     *   6. 转向受限 8s  150金币 1素材
     *   7. 按键禁用 3s  150金币 1素材
     * - 限制：每种药水只能炼两次
     * - 胜利条件：跟随杀手阵营一同胜利
     */
    public static SRERole WITCH = TMMRoles.registerRole(new NormalRole(
            WITCH_ID, // 角色 ID
            new Color(200, 160, 230).getRGB(), // 浅紫色 - 代表女巫
            false, // isInnocent = 非乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺时间
            true // 隐藏计分板
            )).setComponentKey(WitchPlayerComponent.KEY)
            .setNeutralForKiller(true).setCanSeeTeammateKiller(false)
            .setCanUseInstinct(true).setCanSeeCoin(true);

    /**
     * 寻血猎犬 - 杀手阵营（狼人阵营）
     * - 属于杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 假心情、无限体力、隐藏计分板
     * - 无杀手本能透视（setCanUseInstinct(false)），但始终可透视狼人队友（红色轮廓，见 InstinctRenderer）
     * - 枪械特性：开枪命中后 65% 概率不掉落枪械；用枪击杀奖励 150 金币；枪械冷却 20 秒
     * - 技能「众神之眼」(G键，冷却25秒)：以自身为中心，红圈由内到外扩散至半径45格，
     *   被扫到的玩家（含小透明与中立）被寻血猎犬透视5秒，其屏幕正上方提示「你已被扫描！」
     * - 登车标语：混账敌人的踪迹...
     */
    public static SRERole BLOODHOUND = TMMRoles.registerRole(new NormalRole(
                    BLOODHOUND_ID, // 角色 ID
                    new Color(139, 30, 30).getRGB(), // 暗血红色 - 寻血猎犬
                    false, // isInnocent = 杀手阵营
                    true, // canUseKiller = 有杀手能力
                    SRERole.MoodType.FAKE, // 假心情
                    Integer.MAX_VALUE, // 无限冲刺时间
                    true // 隐藏计分板
            )).setComponentKey(ModComponents.BLOODHOUND)
            .setCanUseInstinct(false) // 无本能透视
            .setCanSeeTeammateKiller(true) // 仅透视狼人队友
            .setCanSeeCoin(true).setCanSeeTime(true)
            .setDefaultMax(1);

    /**
     * Hacker role
     * - Civilian faction (isInnocent = true)
     * - Cannot use killer abilities (canUseKiller = false)
     * - Real mood system
     * - Limited sprint time
     * - Skill: Spend 125 coins to select a player in inventory, apply Audio and Visual Interference for 30s each, 60s cooldown
     * - When target is Commander, force switch to normal channel for 30 seconds
     * - When target is spectator, effects are not applied but coins and cooldown are still consumed
     */
    public static SRERole BLACKKE = TMMRoles.registerRole(new NormalRole(
            BLACKKE_ID, // Role ID
            new Color(0, 200, 83).getRGB(), // Hacker green
            true, // isInnocent = Civilian faction
            false, // canUseKiller = No killer ability
            SRERole.MoodType.REAL, // Real mood
            TMMRoles.CIVILIAN.getMaxSprintTime(), // Limited sprint time
            false // Show scoreboard
    )).setComponentKey(org.agmas.noellesroles.game.roles.innocence.blackke.BlackkePlayerComponent.KEY)
            .setCanSeeCoin(true);

    /**
     * 工程师角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 专属商店：
     * - 加固门道具(75金币)：右键门使其能防一次撬棍，蹲下右键被卡住的门可解除卡住
     * - 警报陷阱(120金币)：放置在门上，撬棍触发时发出警报声
     */
    public static SRERole ENGINEER = TMMRoles.registerRole(new NormalRole(
            ENGINEER_ID, // 角色 ID
            new Color(255, 179, 71).getRGB(), // 琥珀橙 - 代表工程帽/工具
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ));;

    /**
     * 斗士角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 技能"准备姿势"：
     * - 开局冷却45秒
     * - 使用后进入3秒攻击架势，获得"拳头"武器
     * - 进入架势时有1秒无敌
     * - 拳头左键：击退目标并造成4秒缓慢效果
     * - 攻击间隔1.2秒
     * - 使用后冷却80秒
     */
    public static SRERole FIGHTER = TMMRoles.registerRole(new NormalRole(
            FIGHTER_ID, // 角色 ID
            new Color(205, 92, 92).getRGB(), // 猩红色 - 代表热血/格斗
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setComponentKey(BoxerPlayerComponent.KEY));;

    /**
     * 工人角色
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 体力上限为普通平民的三倍（已含矫健加成）
     * - 在计分板上显示
     * - 强制赋予矫健修饰符
     * - 可透视工程师和建筑师
     * - 商店：锤子 (200金币)
     */
    public static SRERole WORKER = TMMRoles.registerRole(new NormalRole(
            WORKER_ID, // 角色 ID
            new Color(255, 215, 0).getRGB(), // 黄色 - 代表劳动/光荣
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime() * 3,
            false // 不隐藏计分板
    )).setCanSeeCoin(true)
      .setDefaultMax(1);

    /**
     * 探员角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 技能"审查"：
     * - 花费100金币
     * - 指针对准一名玩家并按下技能键
     * - 可以查看目标玩家的物品栏界面
     * - 如果目标玩家移动则会关闭界面
     * - 使用后冷却60秒
     */
    public static SRERole AGENT = TMMRoles.registerRole(new NormalRole(
            AGENT_ID, // 角色 ID
            new Color(205, 133, 63).getRGB(), // 棕色 - 代表侦探风衣
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setComponentKey(AgentPlayerComponent.KEY));;

    /**
     * 运动员角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 无限冲刺时间 (Integer.MAX_VALUE)
     * - 在计分板上显示
     * - 技能"疾跑"：
     * - 使用后获得20秒的速度效果（无粒子，不显示效果图标）
     * - 使用后冷却120秒（2分钟）
     */
    public static SRERole ATHLETE = TMMRoles.registerRole(new NormalRole(
            ATHLETE_ID, // 角色 ID
            new Color(65, 105, 225).getRGB(), // 天蓝色 - 代表运动/活力
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            Integer.MAX_VALUE, // 无限冲刺
            false // 不显示计分板
    ));;

    /**
     * 明星角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 被动技能：每20秒自动发光2秒
     * - 主动技能"聚光灯"：
     * - 使用后让10格范围内的玩家视野都看向自己
     * - 30秒冷却
     */
    public static SRERole SUPERSTAR = TMMRoles.registerRole(new NormalRole(
            SUPERSTAR_ID, // 角色 ID
            new Color(255, 240, 120).getRGB(), // 星辉黄 - 代表明星的聚光灯
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setComponentKey(SuperStarPlayerComponent.KEY));

    /**
     * 退伍军人角色
     * - 属于好人阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 特殊能力：
     * - 开局获得一把刀
     * - 左键或右键击杀一人后刀消失
     */
    public static SRERole VETERAN = TMMRoles.registerRole(new NormalRole(
            VETERAN_ID, // 角色 ID
            new Color(85, 107, 47).getRGB(), // 暗橄榄绿 - 代表军装颜色
            true, // isInnocent = 好人阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ));

    /**
     * 歌手角色
     * - 属于好人阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 特殊能力：
     * - 按技能键随机播放原版唱片音乐
     * - 60秒冷却
     */
    public static SRERole SINGER = TMMRoles.registerRole(new NormalRole(
            SINGER_ID, // 角色 ID
            new Color(255, 105, 180).getRGB(), // 热粉色 - 代表音乐与激情
            true, // isInnocent = 好人阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setComponentKey(SingerPlayerComponent.KEY));

    /**
     * 经纪人角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 有限体力
     * - 不可见时间
     * - 被动：可以透视到职业为歌手和明星的玩家
     * - 主动技能：对准明星/歌手进行签约（花费 200 金币，可配置）
     * - 签约后双方互相透视位置
     * - 明星签约后释放技能，被签约的歌手与经纪人同时获得金钱
     * - 歌手签约后商店所有购买半价
     * - 登车标语：成为一名好的经纪人
     */
    public static SRERole JINGJIREN_WOW = TMMRoles.registerRole(new NormalRole(
            JINGJIREN_WOW_ID, // 角色 ID
            new Color(218, 165, 32).getRGB(), // 金盏色 - 代表经纪人的商业头脑
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力
            false // 不隐藏计分板
    ).setComponentKey(JingjirenWowPlayerComponent.KEY))
            .setCanSeeTime(false)
            .setCanSeeCoin(true);

    /**
     * 心理学家角色
     * - 属于好人阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 特殊能力：
     * - san满时，使用技能对准一个人
     * - 对方不动，超过10秒可以把对方san回复满
     * - 3分钟冷却
     */
    public static SRERole PSYCHOLOGIST = TMMRoles.registerRole(new NormalRole(
            PSYCHOLOGIST_ID, // 角色 ID
            new Color(64, 224, 208).getRGB(), // 青绿色 - 代表心灵治愈
            true, // isInnocent = 好人阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setComponentKey(PsychologistPlayerComponent.KEY));

    /**
     * 摄影师角色
     * - 属于好人阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 特殊能力：
     * - 可在商店购买拍立得相机
     * - 闪光灯致盲前方玩家并使隐身玩家发光3秒
     * - 可以拍摄照片记录犯罪现场
     * - 死亡时掉落照片
     */
    public static SRERole PHOTOGRAPHER = TMMRoles.registerRole(new NormalRole(
            PHOTOGRAPHER_ID, // 角色 ID
            new Color(72, 209, 204).getRGB(), // 青石色 - 代表相机镜头
            true, // isInnocent = 好人阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setComponentKey(PhotographerPlayerComponent.KEY));

    /**
     * 画家角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 技能一：绘画灵感 - 触发以下场景时获得画板，每种场景只会给予一次
     * 1. 捡起摄影师丢在地上的照片（exposure:stacked_photographs 或 exposure:photograph）
     * 2. 从地上捡起左轮手枪/巡警手枪
     * 3. 坐着的时间达到40秒
     * - 技能二：求索 - 游戏时间每过4分钟获得一个画板
     * - 技能三：挚友 - 当场上同时存在画家和作家时，同时给予作家和画家一个画板
     */
    public static SRERole PAINTER = TMMRoles.registerRole(new NormalRole(
            PAINTER_ID, // 角色 ID
            new Color(255, 182, 193).getRGB(), // 粉红色 - 代表画家的艺术气息
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setComponentKey(PainterPlayerComponent.KEY).setCanSeeCoin(true).setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(12)
            .setDefaultEnableChance(5000);

    /**
     * 雕刻家角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统、标准冲刺时间、显示计分板
     * - 雕刻家直觉：能看到场上所有石料与雕像假人的位置（穿墙轮廓）
     * - 自带 3 点耐久的雕刻工具，商店可购买石料（175）和雕刻工具（150）
     * - 盯着一名玩家看 10 秒即可记录他的长相
     * - 把石料放在地上（两格高的石头），手持雕刻工具右键石料，
     *   从已记录长相中选择一个，石料变成该玩家外观的雕像假人
     * - 全场最多同时存在两个假人，刀击或枪击一次即摧毁，仅通知雕刻者
     * - 每局开始 / 结束会清理场上残留的石料与雕像
     */
    public static SRERole SCULPTOR = TMMRoles.registerRole(new SculptorRole(
            SCULPTOR_ID,
            new Color(148, 143, 132).getRGB() // 石灰色 - 代表雕刻与石材
    )).setCanSeeCoin(true)
            .setRoleData(org.agmas.noellesroles.role_data.innocence.SculptorRoleData::new)
            .setDefaultMax(1)
            .setDefaultEnableChance(5000);

    /**
     * 守夜人角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统、标准冲刺时间、显示计分板
     * - 技能「庇护」（G）：花费 150 金币、冷却 90 秒，在下一轮黑灯开始前对准一名存活玩家使用
     * - 黑灯开始时，被庇护者进入静止状态：无法移动、无法使用道具、无法被击杀
     * - 若被庇护者自己使用关灯：消耗庇护使本次黑灯立刻无效，并得知其职业身份
     * - 每名玩家只能被庇护一次
     */
    public static SRERole NIGHTWATCHMAN = TMMRoles.registerRole(new NightwatchmanRole(
            NIGHTWATCHMAN_ID,
            new Color(52, 73, 120).getRGB() // 深夜蓝 - 守夜与黑灯
    )).setCanSeeCoin(true)
            .setRoleData(org.agmas.noellesroles.role_data.innocence.NightwatchmanRoleData::new)
            .setDefaultMax(1)
            .setDefaultEnableChance(5000);

    // 杀手阵营角色
    /**
     * 阴谋家角色
     * - 属于杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 可以在商店购买"书页"物品（250金币）
     * - 右键使用书页打开GUI：选择玩家头像，再选择角色
     * - 如果猜测正确，目标玩家40秒后死亡
     * - 猜测错误无惩罚，但书页消耗
     */
    public static SRERole CONSPIRATOR = TMMRoles.registerRole(new NormalRole(
            CONSPIRATOR_ID, // 角色 ID
            new Color(85, 26, 139).getRGB(), // 深紫色 - 代表阴谋与神秘
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 有杀手能力（可以使用地道、杀手聊天）
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 标准冲刺时间
            true // 隐藏计分板
    ).setComponentKey(ConspiratorPlayerComponent.KEY));

    /**
     * 设陷者角色
     * - 属于杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 假心情系统
     * - 标准冲刺时间
     * - 在计分板上隐藏
     * - 技能"灾厄印记"：
     * - 使用技能对准地面设置隐形陷阱
     * - 隐形的灾厄印记，其他玩家踩中会触发
     * - 触发效果：发出巨响暴露位置并发光，施加"标记"
     * - 被标记的玩家被囚禁在原地3秒
     * - 触发两次后囚禁延长到10秒
     * - 触发三次后囚禁延长到25秒
     */
    public static SRERole TRAPPER = TMMRoles.registerRole(new NormalRole(
            TRAPPER_ID, // 角色 ID
            new Color(180, 30, 20).getRGB(), // 深红色 - 代表陷阱与危险
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 标准冲刺时间
            true // 隐藏计分板
    ).setRoleData(org.agmas.noellesroles.role_data.killer.TrapperRoleData::new));

    /**
     * 炸弹客角色
     * - 属于杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 可以在商店购买炸弹
     * - 炸弹倒计时10秒，前5秒隐形
     * - 右键传递炸弹
     */
    public static SRERole BOMBER = TMMRoles.registerRole(new NormalRole(
            BOMBER_ID, // 角色 ID
            new Color(51, 51, 51).getRGB(), // 黑色/深灰色
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 标准冲刺时间
            true // 隐藏计分板
    ).setComponentKey(BomberPlayerComponent.KEY));

    /**
     * 迷失杀手角色 - 杀手阵营
     * - 杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 默认杀手商店
     * - 与魔术师互斥生成
     * - 不占用杀手位 (setOccupiedRoleCount(0))
     * - 没有杀手透视 (setCanUseInstinct(false))
     * - 杀手本能透视你时框与平民一致，看不到杀手同伙和职业信息 (setCanSeeTeammateKiller(false))
     * - 开局自带一把左轮手枪
     */
    public static SRERole LOST_KILLER = TMMRoles.registerRole(new NormalRole(
            LOST_KILLER_ID, // 角色 ID
            new Color(180, 30, 45).getRGB(), // 暗红色 - 独特的迷失感
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 有杀手能力（默认杀手商店）
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺时间
            false // 隐藏计分板
    )).setOccupiedRoleCount(0) // 不占用杀手位
            .setCanUseInstinct(false) // 没有杀手透视
            .setCanSeeTeammateKiller(false) // 杀手本能看不到队友，对杀手的框显示如平民
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1).setDefaultEnableChance(2000).setDefaultEnableNeededPlayerCount(12);

    /**
     * 判断角色是否应该在技能页面（Widget）中显示为可见的杀手同伙。
     * 迷失杀手虽然属于杀手阵营，但被设计为不暴露身份，因此排除。
     */
    public static boolean isVisibleKillerTeammate(io.wifi.starrailexpress.api.SRERole role) {
        if (role == null)
            return false;
        if (role.isKillerTeam() || role.isKiller() || role.isNeutralForKiller()) {
            return !LOST_KILLER_ID.equals(role.identifier());
        }
        return false;
    }

    // 中立阵营角色
    /**
     * 跟踪者角色
     * - 初始为中立阵营 (isInnocent = false, canUseKiller = false)
     * - 假心情系统
     * - 无限冲刺（一阶段）
     * - 在计分板上隐藏
     * - 三阶段进化机制：
     * - 一阶段（潜伏者）：群体窥视积累能量，满150能量进阶
     * - 二阶段（觉醒猎手）：转为杀手阵营，获得刀和一次免疫，杀2人+30能量进阶
     * - 三阶段（狂暴追击者）：蓄力突进处决，180秒倒计时
     */
    public static SRERole STALKER = TMMRoles.registerRole(new NormalRole(
            STALKER_ID, // 角色 ID
            new Color(47, 79, 79).getRGB(), // 暗紫色 #4B0082
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 杀手阵营
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺
            true // 隐藏计分板
    ) {
        @Override
        public Item getPsychoItem() {
            // 潜行者疯魔（猎影狂奔）锁定主手刀
            return org.agmas.noellesroles.init.ModItems.STALKER_KNIFE;
        }

        @Override
        public void serverTick(ServerPlayer player) {
            // 潜行者疯魔（猎影狂奔）期间锁定主手刀，跳过主副手刀交换逻辑
            if (player.getOffhandItem().getItem() instanceof StalkerKnifeItem
                    && !org.agmas.noellesroles.game.roles.killer.stalker.StalkerFrenzyPlayerComponent.isInFrenzy(player)) {
                if (player.getMainHandItem().getItem() instanceof StalkerKnifeItem) {
                    if (player.getCooldowns().isOnCooldown(player.getMainHandItem().getItem())
                            && !player.getCooldowns().isOnCooldown(
                                    player.getOffhandItem().getItem())) {
                        // 交换位置
                        var temp = player.getMainHandItem();
                        var temp2 = player.getOffhandItem();
                        player.setItemInHand(InteractionHand.MAIN_HAND, temp2);
                        player.setItemInHand(InteractionHand.OFF_HAND, temp);

                    }
                    if (player.getCooldowns().isOnCooldown(player.getMainHandItem().getItem())
                            && !player.getCooldowns().isOnCooldown(
                                    player.getOffhandItem().getItem())) {
                        // 交换位置
                        var temp = player.getMainHandItem();
                        var temp2 = player.getOffhandItem();
                        player.setItemInHand(InteractionHand.MAIN_HAND, temp2);
                        player.setItemInHand(InteractionHand.OFF_HAND, temp);

                    }
                }
            }
            super.serverTick(player);
        }
    }.setComponentKey(StalkerPlayerComponent.KEY))
            .setMaxSprintTime(StalkerPlayerComponent.MAX_SPRINT_TIME_IntSupplier);

    /**
     * 慕恋者角色
     * - 中立阵营 (isInnocent = false, canUseKiller = false)
     * - 假心情系统
     * - 标准冲刺时间
     * - 在计分板上隐藏
     * - 技能"群体窥视"：
     * - 按住技能键观察视野内的玩家
     * - 每名被观察玩家每秒 +1 能量
     * - 满300能量后变为随机杀手角色
     */
    public static SRERole ADMIRER = TMMRoles.registerRole(new NormalRole(
            ADMIRER_ID, // 角色 ID
            new Color(255, 192, 203).getRGB(), false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE,
            true)).setComponentKey(AdmirerPlayerComponent.KEY).setNeutralForKiller(true)
            .setCanUseInstinct(true)
            .setCanSeeTeammateKiller(false);;

    /**
     * 傀儡师角色
     * - 初始为中立阵营 (isInnocent = false, canUseKiller = false)
     * - 假心情系统
     * - 标准冲刺时间
     * - 在计分板上隐藏
     * - 阶段一（收集阶段）：
     * - 右键尸体回收（消失），10秒冷却
     * - 收集人数 >= 游戏总人数/6 时变为杀手阵营
     * - 阶段二（杀手阶段）：
     * - 无法再回收尸体
     * - 使用技能制造假人（使用收集的尸体皮肤）
     * - 操控假人时，随机获得杀手职业
     * - 假人和本体物品栏独立
     * - 假人死亡回到本体，本体死亡则真正死亡
     * - 操控限时1分钟，技能冷却3分钟
     * - 本体状态无法购买商店
     */
    public static RandomColorUtil PUPPETEER_COLOR = new RandomColorUtil(50, true);
    public static SRERole PUPPETEER = TMMRoles.registerRole(new NormalRole(
            PUPPETEER_ID, // 角色 ID
            new Color(138, 43, 226).getRGB(), // 深紫罗兰色 - 代表操控与神秘
            false, // isInnocent = 非乘客阵营
            false, // canUseKiller = 无杀手能力（初始）
            SRERole.MoodType.FAKE, // 假心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            true // 隐藏计分板
    ) {
        @Override
        public int getMoodColor() {
            return PUPPETEER_COLOR.getOrRandomColor();
        }
    }).setComponentKey(PuppeteerPlayerComponent.KEY).setAutoReset(false).setNeutralForKiller(true)
            .setCanUseInstinct(true);

    /**
     * 监察员角色
     * - 属于好人阵营 (isInnocent = true)
     * - 技能：标记一名玩家并透视其位置，冷却60秒
     */
    public static SRERole MONITOR = TMMRoles.registerRole(new NormalRole(
            MONITOR_ID, // 角色 ID
            new Color(32, 201, 151).getRGB(), // 蓝绿色
            true, // isInnocent = 好人阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setComponentKey(MonitorPlayerComponent.KEY).setCanSeeCoin(true))
            .setDefaultEnableChance(7500);

    /**
     * 胆小鬼角色（无主动技能，纯被动）
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 看不到本局计时 (canSeeTime = false)
     * - 被动：5 格内没有其他存活玩家时，基础移动速度 +0.01（绝对值，不是 +1%），理智消耗速度 ×2.5
     * - 理智值过低时不减速
     * - 20 格内有人用手枪开火 / 5 格内有人举刀时，0.5% 概率被吓死（各自 5 秒判定冷却，彩蛋）
     * - 不会获得内向修饰符
     */
    public static SRERole COWARD = TMMRoles.registerRole(new NormalRole(
            COWARD_ID, // 角色 ID
            new Color(240, 230, 140).getRGB(), // 浅卡其色 - 代表胆小、不安
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 看不到本局计时
    ).setRoleData(CowardRoleData::new).setCanSeeCoin(true));

    /**
     * 记录员角色
     * - 中立阵营 (isInnocent = false, canUseKiller = false)
     * - 假心情系统
     * - 标准冲刺时间
     * - 在计分板上隐藏
     * - 目标：使用笔记选择人和对应职业，如果正确人数达到2/5,获得独立胜利
     */
    public static SRERole RECORDER = TMMRoles.registerRole(new NormalRole(
            RECORDER_ID, // 角色 ID
            new Color(95, 158, 160).getRGB(), // 矢车菊蓝
            false, // isInnocent = 非乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.FAKE, // 假心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            true // 隐藏计分板
    )).setComponentKey(RecorderPlayerComponent.KEY).setCanUseInstinct(true).setNeutrals(true)
            .setDefaultEnableNeededPlayerCount(10);

    /**
     * 故障机器人角色
     * - 乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 小丑心情 (假心情)
     * - 双倍体力上限
     * - 每局只能有 1 个
     * - 专属商店：夜视仪(150金币)、萤石粉(50金币)
     * - 每1分钟自动获得缓慢10 2秒
     * - 被击倒时生成半径4的缓慢2效果云，持续5秒
     */
    public static SRERole GLITCH_ROBOT = TMMRoles.registerRole(new NormalRole(
            GLITCH_ROBOT_ID, // 角色 ID
            new Color(211, 196, 250).getRGB(), // 灰色 - 代表机器人
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.FAKE, // 小丑心情（假心情）
            TMMRoles.CIVILIAN.getMaxSprintTime() * 2, // 双倍体力上限
            false // 不隐藏计分板
    ), "slay_the_spire").setComponentKey(GlitchRobotPlayerComponent.KEY).setCanSeeCoin(true)
            .setDefaultMax(1);

    /**
     * 年兽角色 - 中立阵营
     * - 中立阵营 (isInnocent = false, canUseKiller = false)
     * - 真实心情
     * - 1.5倍体力
     * - 在杀手视角为好人
     * - 被动：完成任务维持san值
     * - 黑暗环境获得护盾试剂和速度二（一局一次）
     * - 可购买关灯（200金币）
     * - 除岁：所有人获得4个鞭炮，年兽5格内12个鞭炮则年兽死亡
     * - 红包：每2个任务获得1个红包，对他人发放红包可获得100金币
     * - 恭喜发财：剩余5分钟时播放音乐，全场存活玩家获得100金币并回满san
     * - 胜利条件：游戏结束时存活
     */
    public static SRERole NIAN_SHOU = TMMRoles.registerRole(new NianShouRole(
            NIAN_SHOU_ID, // 角色 ID
            new Color(255, 99, 71).getRGB(), // 番茄红 - 代表年兽的喜庆与压迫感
            false, // isInnocent = 非乘客阵营（中立）
            false, // canUseKiller = 无杀手能力（但可以购买关灯）
            SRERole.MoodType.REAL, // 真实心情
            (int) (TMMRoles.CIVILIAN.getMaxSprintTime() * 1.5), // 1.5倍体力
            true // 隐藏计分板
    ).setComponentKey(NianShouPlayerComponent.KEY).setCanSeeCoin(true).setNeutrals(true))
            .setDefaultEnableChance(2000);

    /**
     * 小偷角色 - 中立阵营
     * - 中立阵营 (isInnocent = false, canUseKiller = false)
     * - 假心情 (MoodType.FAKE)
     * - 无限冲刺时间
     * - 技能：蹲下按技能键切换偷钱/偷物品模式，按技能键释放技能（冷却30s，偷取失败不进入冷却）
     * - 偷钱：偷取目标100金币（目标必须至少有100金币）
     * - 偷物品：仿照StupidExpress2的小偷机制
     * - 被动：杀一人获得100金币
     * - 独立胜利条件：手持小偷的荣誉（金锭）回房间睡觉则独立胜利
     * - 小偷的荣誉所需金币数 = 游戏开始总人数 * 75
     */
    public static SRERole THIEF = TMMRoles.registerRole(new NormalRole(
            THIEF_ID, // 角色 ID
            new Color(212, 175, 55).getRGB(), // 金棕色 - 代表财富与贪婪
            false, // isInnocent = 非乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺时间
            true // 隐藏计分板
    ) {
        @Override
        public List<ItemStack> getDefaultItems() {
            ArrayList<ItemStack> itemStacks = new ArrayList<>();
            itemStacks.add(new ItemStack(Items.BUNDLE));
            return itemStacks;
        }
    }).setComponentKey(ThiefPlayerComponent.KEY).setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKiller(false).setDefaultEnableChance(5000)
            .setDefaultEnableNeededPlayerCount(10);

    /**
     * 雇佣兵角色 - 中立阵营（非独立胜利）
     * - 默认无雇佣任务时发光
     * - 默认无雇佣任务时拥有2层护盾
     * - 仅可击杀雇佣目标或打破其护盾者
     */
    public static SRERole MERCENARY = TMMRoles.registerRole(new NormalRole(
            MERCENARY_ID,
            new Color(176, 128, 96).getRGB(),
            false,
            false,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true)).setComponentKey(MercenaryPlayerComponent.KEY).setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKiller(false).setCanUseInstinct(false).setDefaultMax(1)
            .setDefaultEnableChance(1000).setDefaultEnableNeededPlayerCount(12);

    /**
     * 秉烛人角色 - 中立阵营
     * - 仅在12人及以上对局刷新
     * - 独立胜利条件：完成指定次数的尸体秉烛
     * - 技能：消耗次数隐身18秒（次数来自成功为对应尸体秉烛）
     */
    public static SRERole CANDLE_BEARER = TMMRoles.registerRole(new NormalRole(
            CANDLE_BEARER_ID,
            new Color(255, 210, 120).getRGB(),
            false,
            false,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true)).setComponentKey(CandleBearerPlayerComponent.KEY).setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKiller(false).setCanUseInstinct(true)
            .setDefaultEnableNeededPlayerCount(12);

    public static SRERole RAVEN = TMMRoles.registerRole(new org.agmas.noellesroles.game.roles.neutral.raven.RavenRole(
            RAVEN_ID,
            new Color(130, 100, 160).getRGB(),
            false,
            false,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true)).setComponentKey(RavenPlayerComponent.KEY).setCanSeeCoin(true).setNeutrals(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSeeTeammateKiller(false).setCanUseInstinct(true).setInstinctNightVision(true)
            .setDefaultEnableNeededPlayerCount(10);

    /**
     * 双枪客 - 中立独立胜利角色（仅18人及以上对局刷新）
     * - 刷新时必定获得黄油手修饰符，开局向全体玩家播报入场公告“空气中弥漫着左轮的火药味”
     * - 剩余 总人数/2 人时获得双枪-右手并解锁透视；剩余 总人数/3 - 2 人时获得双枪-左手（自动装配副手）
     * - 存活时仅阻止乘客或杀手提前获胜，除坠木/皮革嘎的外独自存活即获胜（判定见 CustomWinnerClass）
     */
    public static SRERole DUAL_GUNNER = TMMRoles.registerRole(new NormalRole(
            DUAL_GUNNER_ID,
            new Color(200, 150, 50).getRGB(), // 黄铜弹壳色 - 火药与双枪的象征
            false,
            false,
            SRERole.MoodType.FAKE, // 虚假心情
            Integer.MAX_VALUE, // 无限体力
            true)).setComponentKey(DualGunnerPlayerComponent.KEY).setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKiller(false).setCanUseInstinct(false)
            .setDefaultMax(1).setDefaultEnableNeededPlayerCount(18);

    /**
     * 重刑犯（convict）—— 中立独立胜利角色，仅在监狱图刷新，与狱警绑定生成。
     * - 中立阵营 (setNeutrals(true))、无限体力、无 san (FAKE 心情)、每局最多 1
     * - 不可被失忆患者/赌徒等转变 (setCanBeRandomedByOtherRoles(false))
     * - 硬地图限制：重写 getRoundMaxCount，非 prisonRolesMaps 配置的监狱图一律返回 0
     * - 做任务得金币 (onFinishQuest)；被动收入由 ConvictPlayerComponent 周期发放（不进 HUD 被动栏）
     * - 开局出生在生成方块上、被戴重刑犯手铐、弹出「做出你的抉择」GUI
     * - 三分支玩法（改过自新/毁灭一切/加入组织）状态存于 ConvictPlayerComponent
     */
    public static SRERole CONVICT = TMMRoles.registerRole(new NormalRole(
            CONVICT_ID,
            new Color(200, 150, 50).getRGB(), // 同双枪客 - 黄铜色
            false, // isInnocent = false（中立）
            false, // canUseKiller = false
            SRERole.MoodType.FAKE, // 无 san / 不会真正疯狂
            Integer.MAX_VALUE, // 无限体力
            true) { // 计分板隐藏
        @Override
        public int getRoundMaxCount(net.minecraft.server.level.ServerLevel serverLevel,
                SREGameWorldComponent gameWorldComponent, List<ServerPlayer> players, String mapName) {
            // 监狱图硬限制：仅 NoellesRolesConfig.prisonRolesMaps 中的地图允许刷新（留空表示不限制）
            if (!org.agmas.noellesroles.config.NoellesRolesConfig.matchesMapList(
                    org.agmas.noellesroles.config.NoellesRolesConfig.instance().prisonRolesMaps, mapName)) {
                return 0;
            }
            return super.getRoundMaxCount(serverLevel, gameWorldComponent, players, mapName);
        }

        @Override
        public void onFinishQuest(Player player, String quest) {
            // 做任务获得金币（同扮演者的任务奖励模式）
            if (!(player instanceof ServerPlayer sp)) {
                return;
            }
            int reward = org.agmas.noellesroles.config.NoellesRolesConfig.instance().convictTaskReward;
            if (reward <= 0) {
                return;
            }
            io.wifi.starrailexpress.cca.SREPlayerShopComponent.KEY.get(sp).addToBalance(reward);
        }

        @Override
        public java.util.function.Predicate<net.minecraft.world.item.Item> cantPickupItem(Player player) {
            return item -> {
                // 仅左轮手枪 / 巡警手枪受门禁；其余物品不受限
                boolean isGun = item == io.wifi.starrailexpress.index.TMMItems.REVOLVER
                        || item == org.agmas.noellesroles.init.ModItems.PATROLLER_REVOLVER;
                if (!isGun) {
                    return false;
                }
                var comp = org.agmas.noellesroles.game.roles.neutral.convict.ConvictPlayerComponent.KEY
                        .maybeGet(player).orElse(null);
                // 改过自新 + 手铐已解除 → 放行捡枪（随后 onPickUpItem 转职狱警）；其余分支一律禁捡
                return comp == null || !comp.canReformPickUpGun();
            };
        }

        @Override
        public InteractionResult onPickUpItem(Player player, ItemStack item) {
            // 改过自新 + 手铐已解除的重刑犯捡起左轮/巡警手枪 → 转职为狱警
            boolean isGun = item.is(io.wifi.starrailexpress.index.TMMItems.REVOLVER)
                    || item.is(org.agmas.noellesroles.init.ModItems.PATROLLER_REVOLVER);
            if (isGun) {
                var comp = org.agmas.noellesroles.game.roles.neutral.convict.ConvictPlayerComponent.KEY
                        .maybeGet(player).orElse(null);
                if (comp != null && comp.canReformPickUpGun()) {
                    org.agmas.noellesroles.utils.RoleUtils.changeRole(player, ModRoles.JAILER);
                    // SUCCESS：核心拾取 Mixin 会直接执行原版拾取，绕过掉落归属、
                    // 热键栏空位与旧角色 canPickUpRevolver 等门禁，确保转职后枪械必定入手
                    return InteractionResult.SUCCESS;
                }
            }
            return super.onPickUpItem(player, item);
        }

        @Override
        public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason) {
            // 重刑犯被好人击杀 → 触发小脑惩罚（除非已选择「毁灭一切」分支）
            if (victim instanceof ServerPlayer serverVictim && killer instanceof ServerPlayer serverKiller) {
                org.agmas.noellesroles.game.roles.neutral.convict.ConvictChoiceManager
                        .onConvictKilledByInnocent(serverVictim, serverKiller, deathReason);
            }
        }
    }).setComponentKey(org.agmas.noellesroles.game.roles.neutral.convict.ConvictPlayerComponent.KEY)
            .setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKiller(false).setCanUseInstinct(false)
            .setCanBeRandomedByOtherRoles(false)
            // 监狱图专属：打上 specialMapRole 后，自选职业卡会自动排除它
            // （TMMRoles.isSelfSelectableRole 会滤掉所有特殊地图职业），
            // 本局上限统一由 InitModRolesMax.applySpecialMapRoles 按 prisonRolesMaps 决定
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.PRISON)
            .setDefaultMax(1);

    /**
     * 狱警（jailer）—— 警长阵营角色，仅在监狱图刷新，与重刑犯绑定生成。
     * - 警长阵营 (isInnocent=true + setVigilanteTeam(true))、可捡左轮 (setCanPickUpRevolver(true))
     * - 每局最多 1；保持默认可被随机（失忆患者可变出 / 赌徒可刷出）
     * - 硬地图限制：重写 getRoundMaxCount，非监狱图一律返回 0
     * - 拥有专属商店与防爆盾技能
     */
    public static SRERole JAILER = TMMRoles.registerRole(new NormalRole(
            JAILER_ID,
            0x2F6BFF, // 同巡警 - 蓝色
            true, // isInnocent = true（警长阵营）
            false, // canUseKiller = false
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false) { // 计分板显示
        @Override
        public int getRoundMaxCount(net.minecraft.server.level.ServerLevel serverLevel,
                SREGameWorldComponent gameWorldComponent, List<ServerPlayer> players, String mapName) {
            // 监狱图硬限制：仅 NoellesRolesConfig.prisonRolesMaps 中的地图允许刷新（留空表示不限制）
            if (!org.agmas.noellesroles.config.NoellesRolesConfig.matchesMapList(
                    org.agmas.noellesroles.config.NoellesRolesConfig.instance().prisonRolesMaps, mapName)) {
                return 0;
            }
            return super.getRoundMaxCount(serverLevel, gameWorldComponent, players, mapName);
        }
    }).setVigilanteTeam(true).setCanPickUpRevolver(true)
            .setCanSeeCoin(true).setCanSeeTime(true)
            // 监狱图专属：打上 specialMapRole 后，自选职业卡会自动排除它
            // （TMMRoles.isSelfSelectableRole 会滤掉所有特殊地图职业），
            // 本局上限统一由 InitModRolesMax.applySpecialMapRoles 按 prisonRolesMaps 决定
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.PRISON)
            .setDefaultMax(1);

    /** Event-only role metadata for the complete Fake Steve system. */
    public static final SRERole FAKE_STEVE = TMMRoles.registerRole(new EggRole(
            FAKE_STEVE_ID, new Color(48, 48, 48).getRGB(), false, false,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setNeutrals(true)
            .setNeutralForKiller(false)
            .setCanSeeTeammateKiller(false)
            .setCanUseInstinct(false)
            .setCanPickUpRevolver(false)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setEventNeutral(true)
            .setSelfSelectable(false);

    /**
     * 预备魔女（pre_witch）—— 特殊中立阵营，仅在魔女监牢地图刷新。
     * <ul>
     * <li>中立阵营 (setNeutrals(true)) + isInnocent=true：因此天然享有"平民规则"——
     * 跟随乘客阵营胜利、击杀好人会触发小脑惩罚、可以拾取左轮手枪</li>
     * <li>真实心情 (MoodType.REAL)：san 值不会自然降低，但目击尸体 / 杀人现场会扣心情值</li>
     * <li>心情值扣完即转化为杀手阵营的魔女（见 PreWitchPlayerComponent）</li>
     * <li>开局随机获得一个技能：召回者 / 时空旅者 / 净化者 / 明星 / 死亡回溯（低概率）</li>
     * <li>特殊地图职业（specialMapRole = WITCH_PRISON）：仅 witchPrisonRolesMaps 配置的地图（魔女监牢）刷新，
     * 与雪怪 / 木乃伊等走同一套机制（InitModRolesMax.applySpecialMapRoles），与狱警 / 重刑犯的
     * prisonRolesMaps 相互独立</li>
     * <li>每局最多 1；不可被失忆患者 / 赌徒等转变 (setCanBeRandomedByOtherRoles(false))</li>
     * </ul>
     */
    public static SRERole PRE_WITCH = TMMRoles.registerRole(new NormalRole(
            PRE_WITCH_ID,
            new Color(135, 206, 235).getRGB(), // 天蓝色
            true, // isInnocent = true（跟随乘客阵营结算，并享有平民的拾枪 / 小脑规则）
            false, // canUseKiller = false
            SRERole.MoodType.REAL, // 真实心情：需要靠理智撑住不变成魔女
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false)) // 计分板显示
            .setComponentKey(org.agmas.noellesroles.game.roles.neutral.prewitch.PreWitchPlayerComponent.KEY)
            .setNeutrals(true)
            .setCanSeeCoin(true)
            .setCanPickUpRevolver(true)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.WITCH_PRISON);

    /**
     * 魔女（majo）—— 预备魔女心情值归零后转化而成的杀手形态。
     * <ul>
     * <li>杀手阵营 (canUseKiller=true)：拥有普通杀手商店、杀手直觉与被动收入</li>
     * <li>不再显示 san (MoodType.FAKE)，不会掉心情，也不会再次转化</li>
     * <li>继承预备魔女的随机技能（净化者→破法者、明星→禁锢，其余技能不变）</li>
     * <li>不会自然刷新：getRoundMaxCount 恒为 0，只由转化产生</li>
     * </ul>
     */
    public static SRERole MAJO = TMMRoles.registerRole(new NormalRole(
            MAJO_ID,
            new Color(255, 40, 40).getRGB(), // 亮红色
            false, // isInnocent = false（杀手阵营）
            true, // canUseKiller = true（普通杀手商店）
            SRERole.MoodType.FAKE, // 魔女不再有 san 值
            Integer.MAX_VALUE, // 无限体力
            true) { // 计分板隐藏
        @Override
        public int getRoundMaxCount(net.minecraft.server.level.ServerLevel serverLevel,
                SREGameWorldComponent gameWorldComponent, List<ServerPlayer> players, String mapName) {
            // 魔女只能由预备魔女转化产生，永远不参与随机刷新
            return 0;
        }
            }).setComponentKey(org.agmas.noellesroles.game.roles.neutral.prewitch.PreWitchPlayerComponent.KEY)
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            // 魔女只能由预备魔女转化产生，不允许用自选卡直接指定，也归入魔女监牢特殊职业分类
            .setSelfSelectable(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.WITCH_PRISON)
            // 与预备魔女互为「相关职业」：职业介绍的「关联内容」里可以互相跳转（仅用于展示，不参与刷新）
            .addBothRelatedRole(ModRoles.PRE_WITCH);

    /**
     * 魔女共犯（witch_accomplice）—— 狼方中立，与预备魔女绑定生成（同在魔女监牢地图刷新）。
     * <ul>
     * <li>狼方中立：setNeutrals(true) + setNeutralForKiller(true)，杀手视为队友，跟随杀手阵营胜利</li>
     * <li>始终透视绑定的预备魔女（蓝色高亮，见 InstinctRenderer）</li>
     * <li>商店：撬锁器(100) / 压力试剂(200)</li>
     * <li>压力试剂：右键播撒，以播撒点为中心展开 30s 领域，领域内玩家持续掉心情，
     *     预备魔女掉得更多；离开领域/领域结束后，被扣心情逐渐恢复其中的 50%</li>
     * </ul>
     */
    public static SRERole WITCH_ACCOMPLICE = TMMRoles.registerRole(new NormalRole(
                    WITCH_ACCOMPLICE_ID,
                    new Color(90, 120, 200).getRGB(), // 幽蓝 - 魔女共犯
                    false, // isInnocent = false（狼方中立）
                    false, // canUseKiller = false（用专属商店，不开杀手商店）
                    SRERole.MoodType.FAKE, // 自身无心情
                    Integer.MAX_VALUE, // 无限体力
                    true)) // 隐藏计分板
            .setComponentKey(org.agmas.noellesroles.game.roles.neutral.witch_accomplice.WitchAccomplicePlayerComponent.KEY)
            .setNeutrals(true)
            .setNeutralForKiller(true)
            .setCanSeeCoin(true)
            .setCanPickUpRevolver(false)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.WITCH_PRISON)
            .addBothRelatedRole(ModRoles.PRE_WITCH);

    public static SRERole REASONER = TMMRoles.registerRole(new NormalRole(
            REASONER_ID,
            new Color(212, 178, 92).getRGB(),
            false,
            false,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true)).setRoleData(ReasonerRoleData::new).setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKiller(false).setCanUseInstinct(true)
            .setDefaultMax(1).setDefaultEnableNeededPlayerCount(10).setDefaultEnableChance(6500);

    /**
     * 阿蒙（诡秘之主）—— 中立彩蛋独立胜利角色，核心机制「寄生」。
     * - 中立独立胜利 (setNeutrals(true)，setNeutralForKiller(false) 杀手视角为好人)
     * - 无武器、不开杀手商店、不能捡枪
     * - 隐秘种下时之虫同化他人，可主动夺舍 / 致命伤时自动夺舍续命
     * - 阿蒙透视：可开启直觉，但只能看到被时之虫标记的宿主（潜伏中或已成熟），见 InstinctRenderer
     * - 胜利条件「夺舍并幸存」在 CustomWinnerClass 判定
     */
    public static SRERole AMON = TMMRoles.registerRole(new EggRole(
            AMON_ID,
            new Color(120, 110, 140).getRGB(),
            false,
            false,
            SRERole.MoodType.FAKE,
            TMMRoles.CIVILIAN.getMaxSprintTime() * 2,
            true) {
        @Override
        public List<ItemStack> getDefaultItems() {
            var itemStacks = new ArrayList<ItemStack>();
            itemStacks.add(Items.BUNDLE.getDefaultInstance());
            return itemStacks;
        }
    }, "lord_of_mysteries")
            .setRoleData(org.agmas.noellesroles.role_data.neutral.AmonRoleData::new)
            .setNeutrals(true).setNeutralForKiller(false)
            .setCanSeeTeammateKiller(false).setCanPickUpRevolver(false)
            // 阿蒙透视：允许使用直觉开关（高亮范围由 InstinctRenderer 限定为被标记的宿主）
            .setCanUseInstinct(true)
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(10)
            .setDefaultEnableChance(2500);

    /**
     * 千面人 —— 特殊中立职业，仅在 12 人以上对局出现。
     * - 在他人本能视野中显示为平民
     * - 开局按「杀手数量 + 1」获得可用次数
     * - 技能【千面伪装】(G)：对准尸体使用，消耗 1 次并真实变成该尸体的职业与皮肤
     * - 伪装后可使用该职业的商店/技能，杀手本能中显示当前职业颜色
     * - 死亡：清空物品、重发房间钥匙、次数 -1、技能 60 秒冷却、随机出生点复活
     * - 只有死亡导致次数归零才会真正死亡
     * - 胜利条件：当前职业所属阵营获胜时随之获胜
     *
     * <p>跨职业状态与技能逻辑集中在 {@link ThousandFacesPlayerComponent}。</p>
     */
    public static SRERole THOUSAND_FACES = TMMRoles.registerRole(new NormalRole(
            THOUSAND_FACES_ID,
            new Color(150, 90, 200).getRGB(), // 紫罗兰 - 千面
            false,
            false,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true))
            .setComponentKey(ThousandFacesPlayerComponent.KEY)
            .setNeutrals(true)
            .setCanSeeTeammateKiller(false)
            .setCanPickUpRevolver(false)
            .setCanUseInstinct(false)
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(12)
            .setDefaultEnableChance(3000);

    /**
     * 宿命的罪人 —— 中立独立胜利角色。
     * - 中立独立胜利（setNeutrals(true)，杀手视角不视为队友）
     * - 通过以不同死因死去累积胜利进度（人数越多需要越多，最低 5 最高 10）
     * - 每次非彻底死亡后在自己的房间复活，尸体数秒后消失
     * - 同一死因死去 3 次则彻底死亡
     * - 技能 1「命运的启示」近距离查看目标杀人方式；技能 2「重启」死亡脱离
     * 胜利条件在 CustomWinnerClass 判定，技能在 ModRolesInitialEventRegister 注册。
     */
    public static SRERole DOOMED_SINNER = TMMRoles.registerRole(new EggRole(
            DOOMED_SINNER_ID,
            new Color(126, 36, 84).getRGB(), // 暗紫红 - 宿命与罪
            false,
            false,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true), "lord_of_mysteries")
            .setComponentKey(DoomedSinnerPlayerComponent.KEY)
            .setNeutrals(true).setCanSeeTeammateKiller(false)
            .setCanUseInstinct(true)
            .setCanSeeCoin(true)
            .setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(12)
            .setDefaultEnableChance(5000);

    /**
     * 魔术师角色 - 好人阵营（从模仿者移植）
     * - 好人阵营 (isInnocent = true)
     * - 能捡枪 (setCanPickUpRevolver(true))
     * - 做任务维持san值
     * - 商店购买假枪（175金币）
     * - 商店购买假疯狂模式（250金币）：获得假球棒，穿上疯狂模式外观，不播放音乐
     * - 如果指挥官在场，加入指挥官频道
     */
    public static SRERole MAGICIAN = TMMRoles.registerRole(new org.agmas.noellesroles.game.roles.innocence.magician.MagicianRole(
            MAGICIAN_ID, // 角色 ID
            new Color(255, 165, 0).getRGB(), // 橙色 - 代表魔术师的魅力
            true, // isInnocent = 好人阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.FAKE, // 假心情：无需恢复理智
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    )).setCanPickUpRevolver(true).setCanSeeCoin(true)
            .setRoleData(org.agmas.noellesroles.role_data.innocence.MagicianRoleData::new)
            .setNeutralForKiller(true).setCanSeeTeammateKiller(false).setNeutrals(false)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultEnableChance(2500)
            .setDefaultEnableNeededPlayerCount(16)
            .setHiddenForRoleRotation(true);

    /**
     * 钟表匠角色 - 好人阵营
     * - 好人阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 特殊能力：
     * - 能看到游戏时间
     * - 按下技能键花费125金币，减少游戏时间45秒
     * - 世界时间加快2000tick
     * - 游戏时间最多减少至1分30秒
     */
    public static SRERole CLOCKMAKER = TMMRoles.registerRole(new NormalRole(
            CLOCKMAKER_ID, // 角色 ID
            new Color(218, 165, 32).getRGB(), // 金色 - 代表钟表与时间
            true, // isInnocent = 好人阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            true // 不显示计分板
    )).setRoleData(org.agmas.noellesroles.role_data.innocence.ClockmakerRoleData::new).setCanSeeTime(true).setCanSeeCoin(true)
            .setDefaultEnableNeededPlayerCount(12);

    /**
     * 神父：特殊中立，由持有神的使命的钟表匠转变而来，随平民获胜。
     * 不参与随机刷新。
     *
     * <p>上游构造签名为 {@code (id, color, RoleTeam.NEUTRALS, MoodType.REAL, maxSprintTime, canSeeTime)}；
     * 本仓库 {@code NormalRole} 使用 {@code (id, color, isInnocent, canUseKiller, ...)}，
     * 故等价写为 isInnocent = true、canUseKiller = false（好人方、不使用杀手能力）。</p>
     */
    public static SRERole PRIEST = TMMRoles.registerRole(new org.agmas.noellesroles.game.roles.neutral.priest.PriestRole(
            PRIEST_ID,
            new Color(244, 232, 192).getRGB(),
            true,
            false,
            SRERole.MoodType.REAL,
            Integer.MAX_VALUE,
            true
    )).setRoleData(org.agmas.noellesroles.role_data.neutral.PriestRoleData::new)
            .setCanSeeTime(true)
            .setCanSeeCoin(true)
            .setDefaultMax(0)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setHiddenForRoleRotation(true)
            .setSelfSelectable(false);

    /**
     * 强盗角色 - 杀手阵营
     * - 杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 假心情系统
     * - 无限冲刺时间
     * - 在计分板上隐藏
     * - 杀手直觉：只能透视半径10格内的玩家，透视杀手队友无距离限制
     * - 开局自带一把匪徒手枪，一把撬棍
     * - 被动技能：杀人之后可以盗取被杀者一半的钱，被杀害的玩家会减少一半的钱
     * - 专属商店：
     * - 刀 (200金币)
     * - 匪徒手枪 (175金币)
     * - 手榴弹 (600金币)
     * - 关灯 (150金币)
     * - 无疯狂模式、无开锁器和撬棍
     */
    public static SRERole // 强盗角色 - 杀手阵营
    BANDIT = TMMRoles.registerRole(new NormalRole(
            BANDIT_ID, // 角色 ID
            new Color(139, 69, 19).getRGB(), // 棕色 - 代表强盗的粗糙感
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺时间
            true // 隐藏计分板
    )).setComponentKey(ModComponents.BANDIT);

    /**
     * 悍匪角色
     * - 属于杀手阵营 (isInnocent = false)
     * - 可以使用杀手能力 (canUseKiller = true)
     * - 假心情系统
     * - 无限体力 (Integer.MAX_VALUE)
     * - 隐藏计分板
     * - 与钳工绑定生成
     * - 初始物品：1个C4炸药 + 1个C4引爆器
     * - 专属商店：短管霰弹枪(185金币)、C4炸药(280金币)、撬棍(25金币)、开锁器(80金币)、反人员地雷(150金币)、关灯(100金币)
     */
    public static SRERole GANGSTERS = TMMRoles.registerRole(new NormalRole(
            GANGSTERS_ID,
            new Color(60, 60, 60).getRGB(),
            false,
            true,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true)).setCanSeeCoin(true).setDefaultMax(1).setDefaultEnableNeededPlayerCount(12)
            .setDefaultEnableChance(7500);

    /**
     * 钳工角色
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 初始物品：拆弹钳（无限次使用，拆C4必定成功）
     * - 专属商店：开灯(175金币)、监控恢复(75金币)
     * - 死亡后拆弹钳传递给附近平民
     */
    public static SRERole FITTER = TMMRoles.registerRole(new NormalRole(
            FITTER_ID,
            new Color(70, 130, 180).getRGB(),
            true,
            false,
            SRERole.MoodType.REAL,
            TMMRoles.CIVILIAN.getMaxSprintTime(),
            false)).setCanSeeCoin(true).setDefaultMax(1);

    public static SRERole BLOOD_FEUDIST = TMMRoles.registerRole(new NormalRole(
            BLOOD_FEUDIST_ID, // 角色 ID
            new Color(178, 34, 34).getRGB(), // 暗红色 - 代表复仇与愤怒
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺时间
            true // 隐藏计分板
    )).setComponentKey(ModComponents.BLOOD_FEUDIST).setCanSeeCoin(true)
            .setDefaultEnableNeededPlayerCount(12);
    public static SRERole WATCHER = TMMRoles.registerRole(new WatcherRole(
            WATCHER_ID,
            new Color(52, 73, 94).getRGB(),
            false,
            true,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true), "slay_the_spire").setComponentKey(ModComponents.WATCHER).setCanSeeCoin(true);

    // 模仿者 - 杀手角色，右键尸体吃掉获得永久能力
    public static SRERole IMITATOR = TMMRoles.registerRole(new NormalRole(
            IMITATOR_ID,
            new Color(100, 0, 0).getRGB(),
            false,
            true,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true) {
        @Override
        public InteractionResult rightClickEntity(Player player, Entity target) {
            if (!io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player))
                return InteractionResult.PASS;
            if (!(player instanceof net.minecraft.server.level.ServerPlayer sp))
                return InteractionResult.PASS;
            if (target instanceof io.wifi.starrailexpress.content.entity.PlayerBodyEntity body) {
                org.agmas.noellesroles.game.roles.killer.imitator.ImitatorPlayerComponent comp = ModComponents.IMITATOR
                        .get(sp);
                if (!comp.isCharging) {
                    comp.startCharging(body.getUUID());
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.PASS;
        }
    }).setComponentKey(ModComponents.IMITATOR).setCanSeeCoin(true);

    /**
     * JiaLe 杀手 - 杀手阵营（疯子......）
     * - 击杀 1/3/5/7 名玩家时各解锁一次选择，可从 22 个其他职业的道具/技能中任选一个；
     * - 道具型能力直接发放道具，主动型能力按 G 释放，Shift+G 切换；
     * - 商店：刀 130 / 撬锁器 80 / 疯魔 500；
     * - 500 金币疯魔对特定 ID 玩家有额外效果（见 {@link JiaLeKillerRole}）。
     */
    public static SRERole JIALE_KILLER = TMMRoles.registerRole(new org.agmas.noellesroles.game.roles.killer.jialekiller.JiaLeKillerRole(
            JIALE_KILLER_ID,
            new java.awt.Color(138, 17, 40).getRGB(),
            false,
            true,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true), "creator_team")
            .setRoleData(org.agmas.noellesroles.game.roles.killer.jialekiller.JiaLeKillerRoleData::new)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            .setDefaultEnableChance(4000)
            .setDefaultEnableNeededPlayerCount(8)
            .setCanSeeCoin(true);

    /**
     * 扮演者角色 - 杀手阵营（一个不知道自己是杀手的杀手）
     * - 开局随机扮演一个平民职业：退伍军人/拳击手（斗士）/巡警/搜救员/工人/监察员/乌鸦/运动员，
     *   登车报幕、U 键职业介绍、商店均显示为扮演的职业（见 BanyanzhePlayerComponent 与报幕 Mixin）
     * - 未回忆阶段：有限体力、真实理智、时间不可见、无透视、可捡枪，
     *   像普通平民一样做任务（每个任务 +金币），小脑惩罚不会死亡（掉枪 + 扣san）
     * - 未回忆时在杀手队友的本能透视中显示彩色边框（InstinctRenderer）
     * - 回忆方式一：聊天栏发送“我想起来了”；回忆方式二：半径 5 格内仅存杀手阵营持续 10 秒（均可配置）
     * - 回忆成功后转变为模仿者（RoleUtils.changeRole）
     */
    public static SRERole BANYANZHE = TMMRoles.registerRole(new NormalRole(
            BANYANZHE_ID,
            new Color(88, 41, 110).getRGB(), // 暗紫色 - 伪装与迷惘
            false, // 杀手阵营（非乘客）
            true, // canUseKiller = true，计入杀手人数与胜利条件
            SRERole.MoodType.REAL, // 真实理智
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力
            false // 时间不可见
    ) {
        @Override
        public void onFinishQuest(Player player, String quest) {
            // 伪装阶段做任务同普通平民：每完成一个任务获得金币（该回调仅会派发给当前职业为扮演者的玩家）
            if (!(player instanceof net.minecraft.server.level.ServerPlayer sp))
                return;
            var banyanzhe = ModComponents.BANYANZHE.maybeGet(sp).orElse(null);
            if (banyanzhe == null || banyanzhe.recalled)
                return;
            int reward = org.agmas.noellesroles.config.NoellesRolesConfig.HANDLER.instance().banyanzheTaskReward;
            if (reward <= 0)
                return;
            io.wifi.starrailexpress.cca.SREPlayerShopComponent.KEY.get(sp).addToBalance(reward);
        }
    }).setComponentKey(ModComponents.BANYANZHE)
            .setCanUseInstinct(false) // 无透视
            .setCanPickUpRevolver(true) // 允许捡枪
            .setCanSeeTeammateKiller(false) // 未回忆时不知道自己有队友
            .setCanSeeCoin(true)
            .setCanAutoAddMoney(false) // 无被动金钱收入（任务派发滴金由 BanyanzheTaskIncomeMixin 一并拦截）
            .setAutoReset(false) // 禁用 onInit 自动 init()：否则会在报幕后清空已选伪装职业，导致后续重新随机与登车标语不符（清理改由 assignRole 前的 onStartGame.clear 完成）
            .setCanBeRandomedByOtherRoles(false) // 避免被其他职业的随机转职抽中导致伪装流程异常
            .setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(12)
            .setDefaultEnableChance(2500);

    /**
     * 愚者角色 - 好人阵营
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 不隐藏计分板
     * - 核心机制：尊名纸条、塔罗会、处刑者手枪
     * - 商店：尊名纸条(50金币)、灵性斗篷(200金币)
     */
    public static SRERole THE_FOOL = TMMRoles
            .registerRole(new org.agmas.noellesroles.game.roles.innocence.fool.FoolRole(
                    THE_FOOL_ID, // 角色 ID
                    new Color(180, 160, 220).getRGB(), // 淡紫色 - 代表神秘与命运
                    true, // isInnocent = 好人阵营
                    false, // canUseKiller = 无杀手能力
                    SRERole.MoodType.REAL, // 真实心情
                    TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
                    false // 不隐藏计分板
            ), "lord_of_mysteries")
            .setComponentKey(org.agmas.noellesroles.game.roles.innocence.fool.FoolPlayerComponent.KEY)
            .setCanSeeCoin(true)
            .setCanPickUpRevolver(true)
            .setCanUseSkillWhileSpectator(true)
            .setDefaultMax(1)
            .setCanBeRandomedByOtherRoles(false)
            .setSpecialVigilante(true)
            // 划分到警长阵营（isVigilanteTeam 为权威的警长归属判定）
            .setVigilanteTeam(true)
            // 出现概率下调一半（3000 -> 1500）
            .setDefaultEnableChance(1500).setDefaultEnableNeededPlayerCount(12);

    /**
     * 黑白角色 - 中立阵营（伪装义警）
     * - 中立阵营 (isInnocent = false, canUseKiller = false)
     * - 对外伪装为义警
     * - 假心情系统
     * - 标准冲刺时间
     * - 三阶段机制：伪装义警 → 狂暴前奏 → 黑白熊
     * - 黑白熊形态无敌+光环效果
     * - 获胜条件：游戏结束时6格内最近玩家的阵营
     */
    public static final SRERole MONOKUMA = TMMRoles.registerRole(new MonokumaRole())
            .setRoleData(org.agmas.noellesroles.role_data.neutral.MonokumaRoleData::new)
            .setNeutralForKiller(false) // 杀手视角为好人
            .setCanSeeTeammateKiller(false)
            .setCanPickUpRevolver(false) // 伪装义警可以捡枪
            .setNeutrals(true)
            .setCanUseInstinct(false) // 不能使用杀手直觉
            .setCanSeeCoin(true)
            .setDefaultMax(0)
            .setSelfSelectable(false)
            .setCanBeRandomedByOtherRoles(false).addBothRelatedModifier(SEModifiers.BLACK_WHITE);

    // ─────────────────────── 信使 Courier ───────────────────────
    public static final ResourceLocation COURIER_ID = Noellesroles.id("courier");
    public static SRERole COURIER = TMMRoles.registerRole(new NormalRole(
            COURIER_ID,
            new Color(210, 180, 140).getRGB(), // 淡棕色 — 信封色
            true, // isInnocent = 平民
            false, // 不能使用杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 冲刺时间
            false // 不能看时间
    )).setDefaultMax(1).setCanSeeCoin(true);

    // ==================== Dream（Dream）====================
    // "噢，皮革噶的，i want to 和你蹦蹦蹦。"
    public static SRERole DREAM = TMMRoles.registerRole(new EggRole(
            DREAM_ID, new Color(0, 168, 107).getRGB(), false,
            true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
        @Override
        public boolean onPsychoGiveItem(Player player,
                io.wifi.starrailexpress.cca.SREPlayerPsychoComponent psychoComponent) {
            // 巨幕面具狂暴走 Psycho 逻辑，但不发球棒/面具到手上
            return true;
        }

        @Override
        public Item getPsychoItem() {
            // 疯魔结束时的清理目标：面具从不入包，等于什么都不清理（避免误清球棒）
            return org.agmas.noellesroles.init.ModItems.DREAM_MASK;
        }
    }).setRoleData(org.agmas.noellesroles.role_data.killer.DreamRoleData::new)
            .setCanUseKiller(true)
            .setCanSeeTeammateKiller(true)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            // 上游的 setCanUseInstinctAndNightVision(true)：本仓库拆成两个 setter
            .setCanUseInstinct(true)
            .setInstinctNightVision(true)
            // 上游的 setCanUseSpVanillaWeapon(true)：能用铁斧/钻石剑/重锤削减他人的虚拟血量，
            // 同时是「虚拟血量条」与「受伤者高亮」的观察者门禁（客户端也要读，见 DreamClientHandler）
            .setCanUseSpVanillaWeapon(true)
            .setCanSeeCoin(true);

    // ==================== 其他变量定义 ====================
    public static ArrayList<SRERole> SHOW_MONEY_ROLES = new ArrayList<>();

    // ==================== 咒术师 ====================
    public static SRERole WARLOCK = TMMRoles.registerRole(new NormalRole(
            WARLOCK_ID, new java.awt.Color(139, 0, 139).getRGB(), false,
            true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
            .setComponentKey(org.agmas.noellesroles.game.roles.killer.warlock.WarlockPlayerComponent.KEY))
            .setCanUseKiller(true).setCanSeeTeammateKiller(true).setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            .setCanUseInstinct(true).setCanSeeCoin(true);

    // ==================== 嬉命人（Embalmer）====================
    /**
     * 嬉命人 - 杀手方中立，与杀手一同获胜，拥有杀手本能。
     *
     * <p>与杀手同队，因此必须能看见杀手队友的职业（准星角色名 / “同伙”文本 / 本能颜色）。
     * 之前误写成 {@code setCanSeeTeammateKiller(false)}，表现为“看不见队友职业”；
     * 同时魔术师这类“伪装成杀手”的职业也不会走【SREClientEvents / InstinctRenderer】里的
     * 伪装替换分支，导致嬉命人一眼就能认出魔术师（本能里显示成中立橙框而不是伪装杀手框）。
     */
    public static SRERole EMBALMER = TMMRoles.registerRole(new NormalRole(
            EMBALMER_ID, new java.awt.Color(255, 140, 140).getRGB(), false,
            false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
            .setRoleData(org.agmas.noellesroles.role_data.killer.EmbalmerRoleData::new))
            .setNeutralForKiller(true).setCanSeeTeammateKiller(true).setNeutrals(true)
            .setCanUseInstinct(true).setCanSeeCoin(true).setDefaultEnableChance(4500);

    // ==================== 窃皮者 ====================
    public static SRERole SKINCRAWLER = TMMRoles.registerRole(new NormalRole(
            SKINCRAWLER_ID, new java.awt.Color(204, 68, 68).getRGB(), false,
            true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
            .setComponentKey(
                    org.agmas.noellesroles.game.roles.killer.skincrawler.SkincrawlerPlayerComponent.KEY))
            .setCanUseKiller(true).setCanSeeTeammateKiller(true)
            .setCanUseInstinct(true).setCanSeeCoin(true);

    /**
     * 幻音师角色 (Phantom Musician)
     * - 杀手方中立阵营 (isInnocent = false, canUseKiller = false)
     * - 假心情系统
     * - 无限冲刺时间
     * - 在计分板上隐藏
     *
     * 被动：每30秒获得50金币
     *
     * 商店音效（图标为音符盒，购买时播放音效）：
     * - 出刀的声音 (50金币, 冷却30秒)
     * - 左轮手枪开火的声音 (75金币, 冷却30秒)
     * - 潜行者觉醒的声音 (100金币, 冷却120秒, MASTER类型全场播放)
     * - 疯狂模式的声音 (450金币, 冷却5分钟)
     * - 撬棍撬门的声音 (75金币, 冷却1分钟)
     * - 随机播放音效 (100金币, 冷却40秒, 图标为音乐唱片)
     *
     * 技能：花费100金币传送到30格外随机一人的身边，冷却120秒
     */
    /**
     * 休假警员 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 显示计分板
     * - 无技能
     * - 初始道具：一次性手枪
     * - 商店：一次性手枪(325g)
     * - 介绍：一名正在休假中的警员
     * - 登车标语：协助警长，找出杀手！
     */
    public static SRERole RESTING_POLICE = TMMRoles.registerRole(new NormalRole(
            RESTING_POLICE_ID,
            new Color(135, 206, 250).getRGB(), // 浅蓝色
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.REAL,  // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),    // 标准冲刺时间
            false   // 显示计分板
    )).setCanSeeCoin(true).setCanSeeTime(false);

    /**
     * 哑女角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 显示计分板
     * - 被动技能：存活时禁言（3秒持续刷新）+ 死亡后解除禁言 + 永久夜视 + 强制夜猫子修饰符
     * - 商店：便签(20g)
     * - 介绍：你拥有语言障碍
     * - 登车标语：小心杀手，活下去
     */
    public static SRERole DUMB_WOMAN = TMMRoles.registerRole(new NormalRole(
            DUMB_WOMAN_ID,
            new Color(192, 192, 192).getRGB(), // 浅灰色
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.REAL,  // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),    // 标准冲刺时间
            false   // 显示计分板
    )).setCanSeeCoin(true).setCanSeeTime(false)
            .setComponentKey(ModComponents.DUMB_WOMAN)
            .setCanIgnoreBlackout(true);

    /**
     * 幻灵角色 - 平民阵营（附身机制）
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统（心情持续锁定 100%）
     * - 被动：隐身 + 无法说话（文字+语音）
     * - 机制：开局隐身+静步寻找附身目标（50s），G 键附身后切换旁观视角锁定宿主；
     *   游戏开局满 3 分钟转换为宿主职业并现身；附身杀手/中立即死；
     *   宿主死亡转回冒险模式 10s 宽限；Shift+G 主动脱离 8s 宽限；失败死因为「附身失败」
     */
    public static SRERole HUANYING = TMMRoles.registerRole(new NormalRole(
            HUANYING_ID,
            new Color(128, 128, 128).getRGB(), // 灰色
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.REAL,  // 真实心情（被动锁定 100%）
            TMMRoles.CIVILIAN.getMaxSprintTime(),    // 标准冲刺时间
            false   // 显示计分板
    )).setCanSeeCoin(true).setCanSeeTime(false)
            .setComponentKey(ModComponents.HUANYING)
            .setCanUseSkillWhileSpectator(true)
            .setDefaultMax(1);

    // ==================== 智力障碍患者与监护人（绑定生成） ====================

    /**
     * 智力障碍患者角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 与监护人绑定生成
     * - 被动：持续获得语音禁用和聊天混乱效果（监护人技能可暂时免疫）
     * - 被动：移动时10%概率视角随机偏移
     * - 技能：探查周围3.5格玩家背包是否有刀，5秒后高亮3秒，CD60秒
     * - 商店：鸡蛋(10)、鱼竿(100)、彩花拉炮(25)
     */
    public static SRERole ZHIZHANG = TMMRoles.registerRole(new NormalRole(
            ZHIZHANG_ID,
            new Color(173, 216, 230).getRGB(), // 浅蓝色
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.REAL,  // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),    // 标准冲刺时间
            false   // 显示计分板
    ) {
        @Override
        public java.util.List<io.wifi.starrailexpress.util.ShopEntry> getShopEntries() {
            java.util.List<io.wifi.starrailexpress.util.ShopEntry> entries = new java.util.ArrayList<>();
            // 鸡蛋 minecraft:egg 10
            var egg = net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getOptional(net.minecraft.resources.ResourceLocation.parse("minecraft:egg"));
            egg.ifPresent(item -> entries.add(
                    new io.wifi.starrailexpress.util.ShopEntry(new net.minecraft.world.item.ItemStack(item), 10,
                            io.wifi.starrailexpress.util.ShopEntry.Type.TOOL)));
            // 鱼竿 minecraft:fishing_rod 100
            var fishingRod = net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getOptional(net.minecraft.resources.ResourceLocation.parse("minecraft:fishing_rod"));
            fishingRod.ifPresent(item -> entries.add(
                    new io.wifi.starrailexpress.util.ShopEntry(new net.minecraft.world.item.ItemStack(item), 100,
                            io.wifi.starrailexpress.util.ShopEntry.Type.TOOL)));
            // 彩花拉炮 supplementaries:confetti_popper 25
            var confettiPopper = net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getOptional(net.minecraft.resources.ResourceLocation.parse("supplementaries:confetti_popper"));
            confettiPopper.ifPresent(item -> entries.add(
                    new io.wifi.starrailexpress.util.ShopEntry(new net.minecraft.world.item.ItemStack(item), 25,
                            io.wifi.starrailexpress.util.ShopEntry.Type.TOOL)));
            return entries;
        }
    }).setCanSeeCoin(true)
            .setComponentKey(ModComponents.ZHIZHANG)
            .setOccupiedRoleCount(2)
            .setCanBeRandomedByOtherRoles(false)
            // 默认不参与刷新：每局由 InitModRolesMax 按概率决定，刷新时监护人由关联职业展开补齐
            .setDefaultMax(0)
            .setDefaultEnableNeededPlayerCount(8);

    /**
     * 监护人角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 与智力障碍患者绑定生成
     * - 技能：花费125金币，解除智力障碍患者的debuff 12秒并给予2秒无敌，CD30秒
     * - 被动：智力障碍患者在监护人视角中浅蓝色高亮（开局即可透视，无需本能）
     */
    public static SRERole GUARDIAN = TMMRoles.registerRole(new NormalRole(
            GUARDIAN_ID,
            Color.WHITE.getRGB(), // 白色
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.REAL,  // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),    // 标准冲刺时间
            false   // 显示计分板
    )).setCanSeeCoin(true)
            .setComponentKey(ModComponents.GUARDIAN)
            .setOccupiedRoleCount(2)
            .setCanBeRandomedByOtherRoles(false)
            // 默认不参与刷新：只能作为智力障碍患者的关联职业成对出现；自选时会通过双向关联一并带出患者
            .setDefaultMax(0)
            .setDefaultEnableNeededPlayerCount(8);

    /**
     * 钓鱼佬角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 仅在水图刷新（InitModRolesMax 中控制）
     * - 无技能
     * - 商店：钓鱼佬鱼竿 (150金币)
     * - 登车标语：钓鱼佬从不空军
     */
    public static SRERole THENEWFISHER = TMMRoles.registerRole(new NormalRole(
            THENEWFISHER_ID,
            new Color(0, 119, 190).getRGB(), // 海蓝色
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.REAL,  // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),    // 标准冲刺时间
            false   // 显示计分板
    ) {
        @Override
        public java.util.List<io.wifi.starrailexpress.util.ShopEntry> getShopEntries() {
            java.util.List<io.wifi.starrailexpress.util.ShopEntry> entries = new java.util.ArrayList<>();
            entries.add(new io.wifi.starrailexpress.util.ShopEntry(
                    new ItemStack(org.agmas.noellesroles.init.ModItems.FISHER_ROD),
                    150,
                    io.wifi.starrailexpress.util.ShopEntry.Type.TOOL));
            return entries;
        }
    }).setCanSeeCoin(true).setSpecialMapRole(SRERole.SpecialMapRoleMap.UNDERWATER);

    /**
     * 水手角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 仅在水图刷新（InitModRolesMax 中控制）
     * - 无技能
     * - 商店：耐久船 (150金币)
     * - 登车标语：水手们！启航！
     */
    public static SRERole THEBOATBOAT = TMMRoles.registerRole(new NormalRole(
            THEBOATBOAT_ID,
            new Color(180, 140, 50).getRGB(), // 黄棕色
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.REAL,  // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),    // 标准冲刺时间
            false   // 显示计分板
    ) {
        @Override
        public java.util.List<io.wifi.starrailexpress.util.ShopEntry> getShopEntries() {
            java.util.List<io.wifi.starrailexpress.util.ShopEntry> entries = new java.util.ArrayList<>();
            entries.add(new io.wifi.starrailexpress.util.ShopEntry(
                    new ItemStack(org.agmas.noellesroles.init.ModItems.DURABILITY_BOAT),
                    150,
                    io.wifi.starrailexpress.util.ShopEntry.Type.TOOL));
            return entries;
        }
    }).setCanSeeCoin(true).setSpecialMapRole(SRERole.SpecialMapRoleMap.UNDERWATER);

    /**
     * 顽童角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间（体力有限）
     * - 显示计分板
     * - 不可见游戏时间
     * - 无技能
     * - 商店：假左轮手枪(100)、玩具手铐(100)
     * - 介绍：一个顽童
     * - 登车标语：天真的孩子
     */
    public static SRERole WANTONG_XIAOPIHAI = TMMRoles.registerRole(new NormalRole(
            WANTONG_XIAOPIHAI_ID,
            new Color(255, 165, 0).getRGB(), // 橙色
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.REAL,  // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),    // 标准冲刺时间
            false   // 显示计分板
    ) {
        @Override
        public java.util.List<io.wifi.starrailexpress.util.ShopEntry> getShopEntries() {
            java.util.List<io.wifi.starrailexpress.util.ShopEntry> entries = new java.util.ArrayList<>();
            // 假左轮手枪 100金币
            entries.add(new io.wifi.starrailexpress.util.ShopEntry(
                    new ItemStack(org.agmas.noellesroles.init.ModItems.FAKE_REVOLVER),
                    100,
                    io.wifi.starrailexpress.util.ShopEntry.Type.WEAPON));
            // 玩具手铐 100金币
            entries.add(new io.wifi.starrailexpress.util.ShopEntry(
                    new ItemStack(org.agmas.noellesroles.init.ModItems.TOY_HANDCUFFS),
                    100,
                    io.wifi.starrailexpress.util.ShopEntry.Type.TOOL));
            return entries;
        }
    }).setCanSeeCoin(true).setCanSeeTime(false);

    public static SRERole PHANTOM_MUSICIAN = TMMRoles
            .registerRole(new NormalRole(PHANTOM_MUSICIAN_ID, new java.awt.Color(180, 120, 220).getRGB(),
                    false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setComponentKey(
                            org.agmas.noellesroles.game.roles.neutral.phantom_musician.PhantomMusicianPlayerComponent.KEY))
            .setNeutralForKiller(true)
            .setNeutrals(true)
            .setCanUseInstinct(true)
            .setCanSeeCoin(true)
            .setDefaultMax(1);

    /**
     * 海盗角色 - 杀手阵营
     * - 杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 假心情系统
     * - 无限冲刺时间
     * - 隐藏计分板
     * - 可以看到游戏时间
     * - 仅在水图刷新（InitModRolesMax 中控制）
     * - 无技能
     * - 商店：海盗弯刀(80)、海盗燧发枪(180)、耐久橡木船(50)、撬棍(30)
     * - 登车标语：抢！抢！抢！！！
     */
    public static SRERole JIALEBIHAIDAO = TMMRoles.registerRole(new NormalRole(
            JIALIEBIADAO_ID,
            new Color(178, 34, 34).getRGB(), // 红棕色
            false,  // 非乘客阵营（杀手）
            true,   // 有杀手能力
            SRERole.MoodType.FAKE,  // 假心情
            Integer.MAX_VALUE,  // 无限冲刺时间
            true    // 隐藏计分板
    ) {
        @Override
        public java.util.List<io.wifi.starrailexpress.util.ShopEntry> getShopEntries() {
            java.util.List<io.wifi.starrailexpress.util.ShopEntry> entries = new java.util.ArrayList<>();
            // 海盗弯刀 80金币
            entries.add(new io.wifi.starrailexpress.util.ShopEntry(
                    new ItemStack(org.agmas.noellesroles.init.ModItems.PIRATE_CUTLASS),
                    80,
                    io.wifi.starrailexpress.util.ShopEntry.Type.WEAPON));
            // 海盗燧发枪 180金币
            entries.add(new io.wifi.starrailexpress.util.ShopEntry(
                    new ItemStack(org.agmas.noellesroles.init.ModItems.PIRATE_FLINTLOCK),
                    180,
                    io.wifi.starrailexpress.util.ShopEntry.Type.WEAPON));
            // 耐久橡木船 50金币
            entries.add(new io.wifi.starrailexpress.util.ShopEntry(
                    new ItemStack(org.agmas.noellesroles.init.ModItems.DURABILITY_BOAT),
                    50,
                    io.wifi.starrailexpress.util.ShopEntry.Type.TOOL));
            // 撬棍 30金币
            entries.add(new io.wifi.starrailexpress.util.ShopEntry(
                    new ItemStack(TMMItems.CROWBAR),
                    30,
                    io.wifi.starrailexpress.util.ShopEntry.Type.TOOL));
            return entries;
        }

        @Override
        public java.util.List<ItemStack> getDefaultItems() {
            return java.util.List.of(
                    new ItemStack(org.agmas.noellesroles.init.ModItems.DURABILITY_BOAT)
            );
        }
    }).setCanSeeCoin(true).setCanSeeTime(true).setSpecialMapRole(SRERole.SpecialMapRoleMap.UNDERWATER);

    /**
     * 武术家角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 有限体力
     * - 显示计分板
     * - 技能：心流状态（10s速度I+连击debuff）
     * - 被动：空手左键击打其他玩家
     */
    public static final ResourceLocation WUSHUJIA_ID = Noellesroles.id("wushujia");

    public static SRERole WUSHUJIA = TMMRoles.registerRole(new NormalRole(
            WUSHUJIA_ID,
            new Color(255, 179, 0).getRGB(), // 橙黄色
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.REAL,  // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),  // 有限体力
            false   // 显示计分板
    )).setCanSeeCoin(true).setCanSeeTime(true).setComponentKey(ModComponents.WUSHUJIA);

    /**
     * 特工角色 - 警长阵营
     * - 属于警长阵营 (isInnocent = true, setVigilanteTeam = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 被动：与警卫相同，拥有被动给予金钱的能力
     * - 初始物品：消音手枪
     * - 商店：消音手枪子弹 100金币
     * - 技能：潜行模式（10秒速度I + 无脚步声 + 反透视），冷却90秒
     */
    public static SRERole TEGONG = TMMRoles.registerRole(new NormalRole(
            TEGONG_ID, // 角色 ID
            new Color(135, 206, 250).getRGB(), // 浅蓝色
            true,   // isInnocent = 乘客阵营
            false,  // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false   // 不隐藏计分板
    )).setVigilanteTeam(true)
      .setCanAutoAddMoney(true)
      .setCanSeeCoin(true)
      .setComponentKey(ModComponents.TEGONG);

    /**
     * 净化者角色 - 平民阵营
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 有限体力
     * - 显示计分板
     * - 技能"净化"：
     * - 花费150金币
     * - 对准心对准的玩家清空身上所有效果
     * - 技能射程6格
     * - 冷却30秒
     */
    public static SRERole JINGHUAZHE = TMMRoles.registerRole(new NormalRole(
            JINGHUAZHE_ID,
            new Color(120, 200, 180).getRGB(), // 浅蓝色中带绿
            true,   // isInnocent = 乘客阵营
            false,  // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力
            false   // 显示计分板
    )).setCanSeeCoin(true).setCanSeeTime(true);

    /**
     * 时空旅者角色 - 平民阵营
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 有限体力
     * - 显示计分板
     * - 时间不可见
     * - 技能：花费125金币在原地放置传送门，传送门两两配对，所有玩家可使用，传送后3秒冷却
     * - 登车标语：在传送门直接穿梭自如
     */
    public static SRERole RUIKE = TMMRoles.registerRole(new NormalRole(
            RUIKE_ID,
            new Color(180, 100, 200).getRGB(), // 紫偏粉色
            true,   // isInnocent = 乘客阵营
            false,  // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力
            false   // 显示计分板
    )).setCanSeeCoin(true).setCanSeeTime(false)
      .setComponentKey(ModComponents.RUIKE)
      .setDefaultMax(1);

    /**
     * 梦魇 - 杀手阵营
     * - 黑红色
     * - 虚假心情
     * - 无限体力
     * - 隐藏计分板
     * - 技能：从背包选择一名玩家施加"恐惧"
     * - 登车标语：让他们恐惧，让他们颜抖！
     */
    public static SRERole MENGYAN = TMMRoles.registerRole(new NormalRole(
            MENGYAN_ID,
            new Color(60, 0, 0).getRGB(), // 黑红色
            false,  // isInnocent = 非乘客阵营
            true,   // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 虚假心情
            Integer.MAX_VALUE, // 无限体力
            true    // 隐藏计分板
    )).setComponentKey(ModComponents.MENGYAN)
      .setCanSeeCoin(true)
      .setDefaultMax(1);

    /**
     * 殉道者 - 平民阵营
     * - 深灰色
     * - 真实心情
     * - 有限体力
     * - 显示计分板
     * - 技能：花费300金币，对准尸体按G键，保持静止5秒后复活目标玩家，殉道者同时死亡（生命耗尽）
     * - 被动：当殉道者存活时，旁观者模式下无法查看其他玩家的身份
     * - 登车标语：牺牲自己，拯救他人
     */
    public static SRERole XUNDAOZHE = TMMRoles.registerRole(new NormalRole(
            XUNDAOZHE_ID,
            new Color(105, 105, 105).getRGB(), // 深灰色
            true,   // isInnocent = 乘客阵营
            false,  // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力
            false   // 显示计分板
    )).setComponentKey(ModComponents.XUNDAOZHE)
      .setCanSeeCoin(true)
      .setDefaultMax(1);

    /**
     * 末影人 - 杀手阵营
     * - 黑紫色
     * - 虚假心情
     * - 无限体力
     * - 隐藏计分板
     * - 技能：无
     * - 商店：同杀手一致，额外可花费100金币购买末影珍珠
     * - 初始道具：末影珍珠两个
     * - 登车标语：穿梭自如
     */
    public static SRERole MOYINGREN_ENDERMAN = TMMRoles.registerRole(new NormalRole(
            MOYINGREN_ENDERMAN_ID,
            new Color(40, 0, 80).getRGB(), // 黑紫色
            false,  // isInnocent = 非乘客阵营（杀手）
            true,   // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 虚假心情
            Integer.MAX_VALUE, // 无限体力
            true    // 隐藏计分板
    )).setCanSeeCoin(true)
      .setDefaultMax(1);

    // 雪原猎手
    public static SRERole SNOW_HUNTER = TMMRoles.registerRole(new NormalRole(
                    SNOW_HUNTER_ID,
                    new Color(176, 224, 230).getRGB(),
                    false,
                    true,
                    SRERole.MoodType.FAKE,
                    TMMRoles.CIVILIAN.getMaxSprintTime() * 2,
                    true
            )).setComponentKey(ModComponents.SNOW_HUNTER)
            .setCanSeeCoin(true)
            .setCanUseInstinct(true)
            .setCanSeeTeammateKiller(true)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.SNOW)
            .setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(12)
            .setCanPickUpRevolver(false)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultEnableChance(10000);

    /**
     * 雪怪 - 独立中立阵营
     * - 浅灰色
     * - 虚假心情
     * - 有限体力
     * - 可见时间
     * - 被动：冻死奖励 +150 金币；残局（仅剩杀手/平民阵营）获得速度 III + 发光
     * - 商店：雪球 15 金币，关灯（3s）100 金币
     * - 登车标语：让他们在暴风雪中沉睡......
     */
    public static SRERole SNOWGUAI_WOW = TMMRoles.registerRole(new NormalRole(
                    SNOWGUAI_WOW_ID,
                    new Color(192, 192, 192).getRGB(), // 浅灰色
                    false,  // isInnocent = false（非乘客阵营）
                    false,  // canUseKiller = false（无杀手能力）
                    SRERole.MoodType.FAKE, // 虚假心情
                    TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力（同平民）
                    true    // canSeeTime = true（可见时间）
            )).setComponentKey(ModComponents.SNOWGUAI_WOW)
            .setNeutrals(true)      // 独立中立阵营
            .setCanSeeCoin(true)    // 可见金币
            .setCanSeeTime(true)    // 可见时间
            .setCanPickUpRevolver(false)  // 不能捡枪
            .setCanUseInstinct(false)     // 不能使用本能
            .setDefaultMax(1)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.SNOW);
    
    /**
     * 木乃伊 - 独立中立阵营（仅沙漠地图刷新，无胜利条件）
     * - 沙色，虚假心情，无限体力，可见时间/金币，不可捾枪，隐藏计分板（沿用雪怪构造参数顺序）
     * - 被动：常驻隐身（释放技能/现身短暂解除）、常驻静步（同特工静步，屏蔽脚步声）、无敌无法被击杀、沙色透视（被棺材标记玩家呈红色）
     * - 技能：诅咒（背包选人叠层）/恐吓（隐身红字字幕或现身恶魂debuff）/现身（诅咒环形区或棺材旁传送）/
     *   领地确认（平地放置棺材，一局最多3个）/干枯（现身时降低周围玩家口渴值40%）
     * - 完整现身期间双臂平举（同原版僵尸），可左键击杀被棺材标记的玩家
     * - 登车标语：守护金字塔，驱逐外来者！
     */
    public static SRERole MUNAIYI_DESERT = TMMRoles.registerRole(new NormalRole(
                    MUNAIYI_DESERT_ID,
                    new Color(216, 184, 114).getRGB(), // 沙色
                    false,  // isInnocent = false（非乘客阵营）
                    false,  // canUseKiller = false（无杀手能力）
                    SRERole.MoodType.FAKE, // 虚假心情（独立中立无胜利条件，隐藏真实阵营）
                    Integer.MAX_VALUE, // 无限体力（同隐形的末影人模式）
                    true    // 隐藏计分板
            )).setComponentKey(ModComponents.MUNAIYI_DESERT)
            .setNeutrals(true)      // 独立中立阵营，无胜利条件（不参与胜利判定）
            .setCanSeeCoin(true)    // 可见金币
            .setCanSeeTime(true)    // 可见时间
            .setCanPickUpRevolver(false)  // 不能捡枪（无击杀需求，依靠现身左键）
            .setCanUseInstinct(false)     // 不使用本能开关，沙色透视由 InstinctRenderer 常驻提供（仿雪怪）
            .setCanBeRandomedByOtherRoles(false) // 不被其他角色随机交换（地图限定）
            .setDefaultMax(1)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.DESERT); // 仅在 desertRolesMaps 配置的沙漠地图刷新

    /**
     * 病娇 - 特殊中立（<b>不再自然刷新</b>，只由携带「扭曲的爱」的爱慕者二阶段转化而来）
     * - 深粉色；真实心情（SAN 消耗 2 倍，SAN 过低不减速）
     * - 一阶段：绑定爱慕对象；注视他回 SAN + 每秒 2 金币；其他玩家累计靠近 30 秒成为目标；
     * 击杀非目标掉 SAN、击杀只给 25 金币；爱慕对象被别人杀死 → 哭泣 10 秒（无敌、缓慢 I）→ 疯魔
     * - 二阶段：目标数达存活人数 2/3 后可亲手杀死爱慕对象；全场播报、无 SAN、正常击杀金币、
     * 商店追加疯魔模式（500）、本能变特殊透视
     * - 本能只透视爱慕对象（粉）与目标（红）；其他杀手看她仍是「爱慕者」
     * - 胜利：与爱慕对象共同存活、或仅自己存活
     * - 商店：普通杀手商店，刀无限耐久；无手榴弹 / 开锁器 / 疯魔模式；新增前辈的照片
     */
    public static SRERole YANDERE = TMMRoles.registerRole(new NormalRole(
                    YANDERE_ID,
                    new Color(255, 20, 147).getRGB(), // 深粉色
                    false,  // isInnocent = false（非乘客阵营）
                    false,  // canUseKiller = false（无杀手能力，击杀金币由组件自行结算）
                    SRERole.MoodType.REAL, // 真实心情（SAN 值）
                    TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力（同平民）
                    true    // canSeeTime = true（可见时间）
            ) {
                @Override
                public java.util.List<io.wifi.starrailexpress.util.ShopEntry> getShopEntries() {
                    return YanderePlayerComponent.buildShopEntries(null);
                }

                @Override
                public java.util.List<io.wifi.starrailexpress.util.ShopEntry> getShopEntries(Player player) {
                    // 二阶段会追加「疯魔模式」，因此必须按玩家状态动态生成
                    return YanderePlayerComponent.buildShopEntries(player);
                }
            }).setComponentKey(ModComponents.YANDERE)
            .setNeutrals(true)      // 独立中立阵营
            .setCanSeeCoin(true)    // 可见金币
            .setCanSeeTime(true)    // 可见时间
            .setCanUseInstinct(true)      // 本能：爱慕对象 + 目标
            .setCanPickUpRevolver(false)  // 不能拾取地上的枪械
            .setDefaultMax(0)             // 不再自然刷新
            .setCanSetSpawnInfoInConfig(false)
            .setCanBeRandomedByOtherRoles(false)
            .setHiddenForRoleRotation(true)
            .setSelfSelectable(false);


    /**
     * 慈善家 - 平民阵营
     * - 打开背包可选择一名玩家，花费100金币使其金币增加50
     * - 技能冷却30秒，每次捐赠获得25点声望值
     * - 关灯时自动消耗75点声望值免疫前期黑暗效果（声望不足则正常受黑暗影响）
     * - 登车标语：慷慨解囊，帮助他人
     */
    public static SRERole PHILANTHROPIST = TMMRoles.registerRole(new NormalRole(
                    PHILANTHROPIST_ID,
                    new Color(255, 215, 0).getRGB(), // 金色
                    true,   // isInnocent = 平民阵营
                    false,  // canUseKiller = 无杀手能力
                    SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(),
                    false
            ) {
                @Override
                public boolean canIgnoreBlackout(Player player) {
                    // 声望免疫：关灯时自动消耗 75 点声望免疫前期黑暗效果（成功消耗后才免疫）
                    var comp = org.agmas.noellesroles.game.roles.innocence.philanthropist.PhilanthropistPlayerComponent.KEY
                            .get(player);
                    return comp != null && comp.tryConsumeBlackoutImmunity();
                }
            }).setCanSeeCoin(true).setCanSeeTime(false)
            .setDefaultMax(1);

    /**
     * 售衣员 - 平民阵营
     * - 在商店中出售皮革护甲（皮革甲/皮革裤/皮革靴，各75金币）
     * - 仅刷新在雪地地图中
     * - 无主动技能
     * - 登车标语：解决大家的保暖问题
     */
    public static SRERole SHOUYIYUAN = TMMRoles.registerRole(new NormalRole(
                    SHOUYIYUAN_ID,
                    new Color(139, 69, 19).getRGB(), // 棕色
                    true,   // isInnocent = 平民阵营
                    false,  // canUseKiller = 无杀手能力
                    SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力
                    false
            )).setCanSeeCoin(true).setCanSeeTime(false)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.SNOW)
            .setDefaultMax(1);

    /**
     * 天气预报员 - 平民阵营
     * - 仅刷新在雪地地图中
     * - 技能：花费125金币得知下一次普通暴风雪到来的时间
     * - 登车标语：提醒大家下一次暴风雪到来的时间
     */
    public static SRERole TIANQIYUBAOYUAN = TMMRoles.registerRole(new NormalRole(
                    TIANQIYUBAOYUAN_ID,
                    new Color(135, 206, 235).getRGB(), // 天蓝色
                    true,   // isInnocent = 平民阵营
                    false,  // canUseKiller = 无杀手能力
                    SRERole.MoodType.REAL, // 真实心情
                    TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力
                    false
            )).setCanSeeCoin(true).setCanSeeTime(true)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.SNOW)
            .setDefaultMax(1);

    /**
     * 盲人角色
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 无心情系统
     * - 2倍平民体力
     * - 可以感知时间
     * - 拥有失明症视野
     * - 登车标语：利用你的听声辩位技巧帮助平民
     */
    public static SRERole NIYAJINGSHIBUSHIXIALE = TMMRoles.registerRole(new NormalRole(
                    NIYAJINGSHIBUSHIXIALE_ID,
                    new Color(80, 80, 80).getRGB(), // 深灰色
                    true,   // isInnocent = 平民阵营
                    false,  // canUseKiller = 无杀手能力
                    SRERole.MoodType.FAKE, // 假心情
                    (int) (TMMRoles.CIVILIAN.getMaxSprintTime() * 1.0), // 1.0倍平民体力
                    false
            ).setComponentKey(NiyajingshiPlayerComponent.KEY))
            .setCanSeeTime(true)
            .setCanIgnoreBlackout(true);

    /**
     * 引路人角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 有限冲刺时间
     * - 不可见时间
     * - 技能：25金币放置照明灯，持续12秒，冷却3秒
     * - 商店：信号枪 200金币，每局限购一次
     * - 登车标语：为平民在黑暗中照明
     */
    public static SRERole PATHFINDER = TMMRoles.registerRole(new NormalRole(
                    PATHFINDER_ID,
                    new Color(255, 200, 150).getRGB(), // 橙色中带些白
                    true,   // isInnocent = 平民阵营
                    false,  // canUseKiller = 无杀手能力
                    SRERole.MoodType.REAL, // 真实心情
                    TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力
                    false   // 不隐藏计分板
            ).setComponentKey(PathfinderPlayerComponent.KEY))
            .setCanSeeTime(false)
            .setCanSeeCoin(true);

    /**
     * 侦搜者角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 有限冲刺时间
     * - 可见时间 (setCanSeeTime = true)
     * - 物品栏选人并完成连线后消耗75金币查生死，存活则描边2秒
     * - 技能键选人消耗125金币窥视8秒，再按退出
     */
    public static SRERole ZHENSOUZHE = TMMRoles.registerRole(new NormalRole(
            ZHENSOUZHE_ID, // 角色 ID
            new Color(0, 51, 153).getRGB(), // 深蓝色 - 代表侦查搜索
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力
            false // 不隐藏计分板
    ))
            .setRoleData(org.agmas.noellesroles.game.roles.innocence.zhensouzhe.ZhensouzheHandler::new)
            .setCanSeeTime(true)
            .setCanSeeCoin(true);

    /**
     * 维修工角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 有限体力
     * - 不可见时间
     * - 技能：花费25金币对准灯光进行维护，被维护的灯在下一次关灯后自动亮起
     * - 登车标语：保护光源
     */
    public static SRERole WEIXIUGONG = TMMRoles.registerRole(new NormalRole(
                    WEIXIUGONG_ID,
                    new Color(205, 127, 50).getRGB(), // 棕橙色
                    true,   // isInnocent = 平民阵营
                    false,  // canUseKiller = 无杀手能力
                    SRERole.MoodType.REAL, // 真实心情
                    TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力
                    false   // 不隐藏计分板
            ).setComponentKey(WeixiugongPlayerComponent.KEY))
            .setCanSeeTime(false)
            .setCanSeeCoin(true);

    /**
     * 信徒角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 有限冲刺时间
     * - 不可见时间
     * - 技能：花费125金币进行祷告，随机获得一种效果，冷却90秒
     * - 登车标语：虔诚的祷告为你带来希望
     */
    public static SRERole BELIEVER = TMMRoles.registerRole(new NormalRole(
                    BELIEVER_ID,
                    new Color(255, 215, 100).getRGB(), // 金色 - 代表信仰与虔诚
                    true,   // isInnocent = 平民阵营
                    false,  // canUseKiller = 无杀手能力
                    SRERole.MoodType.REAL, // 真实心情
                    TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力
                    false   // 不隐藏计分板
            ))
            .setCanSeeTime(false);

    /**
     * 猎魔人角色 - 警长阵营
     * - 属于警长阵营 (isInnocent = true, setVigilanteTeam = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 有限体力
     * - 不可见时间
     * - 初始道具：弩
     * - 被动：同游侠的金钱获取被动
     * - 商店：毒箭(50g)、猎魔箭(250g)
     * - 猎魔箭命中玩家后强制击杀（无视护盾和无敌）
     * - 死亡后掉落左轮手枪
     * - 具有小脑惩罚
     * - 登车标语：妖魔鬼怪速速退散！
     */
    public static SRERole LIEMOREN = TMMRoles.registerRole(new NormalRole(
                    LIEMOREN_ID,
                    new Color(139, 0, 0).getRGB(), // 暗红色 - 代表猎魔人
                    true,   // isInnocent = 平民阵营
                    false,  // canUseKiller = 无杀手能力
                    SRERole.MoodType.REAL, // 真实心情
                    TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力
                    false   // 不隐藏计分板
            ))
            .setVigilanteTeam(true)
            .setCanSeeCoin(true)
            .setCanSeeTime(false)
            .setCanPickUpRevolver(false)
            .setCanAutoAddMoney(true)
            .setDefaultMax(1)
            .setDefaultEnableChance(7000);

    /**
     * 食尸鬼角色 - 杀手阵营
     * - 属于杀手阵营 (isInnocent = false)
     * - 可以使用杀手能力 (canUseKiller = true)
     * - 虚假心情系统
     * - 无限冲刺时间
     * - 隐藏计分板
     * - 技能：搜刮尸体道具（最多2个），尸体变骨架+黑色粒子，获取死者20%金钱，CD 60秒
     * - 不可拾取：双节棍、德林加手枪、保安盾、画板
     * - 商店：刀(130g)、黑灯(165g)、短管霰弹枪(285g)
     * - 登车标语：利用尸体上的道具，杀光他们
     */
    public static SRERole GHOUL = TMMRoles.registerRole(new GhoulRole(
            GHOUL_ID,
            new Color(30, 0, 0).getRGB(), // 黑红色，偏深
            false,  // 杀手阵营
            true,   // 可以使用杀手能力
            SRERole.MoodType.FAKE, // 虚假心情
            Integer.MAX_VALUE, // 无限体力
            true    // 隐藏计分板
    )).setComponentKey(ModComponents.GHOUL)
            .setCanSeeTime(true)
            .setCanSeeCoin(true);

    /**
     * 幻魔者 - 杀手阵营
     * - 技能1：向前8格召唤地刺，击杀路径上的玩家，最多击杀2名，施法前摇2s
     * - 技能2：选择一个玩家，在其周围释放3个恼鬼，恼鬼存在15s，半径5格内玩家每秒掉2点理智+缓慢I
     * - 被动：不死图腾，死亡15秒后复活，复活无声音，10秒无敌，一局一次
     * - 技能存储：商店购买80金币一次，最多3次，初始不给予
     * - 登车标语：劫掠的号角已经吹响
     */
    public static SRERole HUANMOZHE = TMMRoles.registerRole(new NormalRole(
            HUANMOZHE_ID,
            new Color(64, 64, 64).getRGB(), // 深灰色
            false,  // 杀手阵营
            true,   // 可以使用杀手能力
            SRERole.MoodType.FAKE, // 虚假心情
            Integer.MAX_VALUE, // 无限体力
            true    // 隐藏计分板
    )).setComponentKey(ModComponents.HUANMOZHE)
            .setCanSeeTime(true)
            .setCanSeeCoin(true);

    /**
     * 幻术师 - 杀手阵营
     * - 技能1：半径6格内随机释放4个同皮肤举刀假人，向最近平民靠拢，存在10s，被击中释放闪光弹
     * - 技能2：释放4个假人跟随，与玩家行动一致（含视角），被击中释放闪光弹+击中者失明10s
     * - 技能3：释放1个原地假人，被击中释放闪光弹，10格内玩家受黑暗I+失明I+缓慢I 8s + 扣25%理智值
     * - 三个技能共用CD 30s
     * - 被动：免疫霉运效果
     * - 登车标语：劫掠的号角已经吹响
     */
    public static SRERole HUANSHUSHI = TMMRoles.registerRole(new NormalRole(
            HUANSHUSHI_ID,
            new Color(64, 64, 64).getRGB(), // 深灰色
            false,  // 杀手阵营
            true,   // 可以使用杀手能力
            SRERole.MoodType.FAKE, // 虚假心情
            Integer.MAX_VALUE, // 无限体力
            true    // 隐藏计分板
    )).setComponentKey(ModComponents.HUANSHUSHI)
            .setCanSeeTime(true)
            .setCanSeeCoin(true);

    /**
     * 恶灵 - 杀手阵营
     *
     * - 虚假心情
     * - 无限体力
     * - 可见时间
     * - 隐藏计分板
     * - 商店：同普通杀手
     * - 技能：相位转移（1.5s前摇+8s空间状态+1.5s后摇，CD 45s）
     * - 登车标语：他们杀不死我......
     */
    public static SRERole ELING_APEX = TMMRoles.registerRole(
            new NormalRole(
                    ELING_APEX_ID,
                    new Color(80, 0, 120).getRGB(), // 深紫色
                    false,  // 杀手阵营
                    true,   // 可以使用杀手能力
                    SRERole.MoodType.FAKE, // 虚假心情
                    Integer.MAX_VALUE, // 无限体力
                    true    // 隐藏计分板
            )
    ).setComponentKey(ModComponents.ELING_APEX)
            .setCanSeeTime(true)
            .setCanSeeCoin(true);

    /**
     * 诱杀者 - 杀手阵营
     *
     * - 虚假心情
     * - 无限体力
     * - 可见时间
     * - 隐藏计分板
     * - 商店：同普通杀手
     * - 技能：花费75金币在原地放置一个带标记的左轮手枪掉落物（CD 100s）
     *   捡起该左轮的玩家被标记，被标记者开枪后先清空背包内左轮，
     *   再以死因"手枪炸膛"死亡，死亡后不掉落左轮手枪
     * - 介绍：一个诱杀者
     * - 登车标语：让他们自寻死路
     */
    public static SRERole KILLMAN = TMMRoles.registerRole(
            new NormalRole(
                    KILLMAN_ID,
                    new Color(200, 0, 160).getRGB(), // 紫红色
                    false,  // 杀手阵营
                    true,   // 可以使用杀手能力
                    SRERole.MoodType.FAKE, // 虚假心情
                    Integer.MAX_VALUE, // 无限体力
                    true    // 隐藏计分板
            )
    ).setComponentKey(ModComponents.KILLMAN)
            .setCanSeeTime(true)
            .setCanSeeCoin(true);

    /**
     * 鬼影 - 杀手阵营
     *
     * - 虚假心情
     * - 无限体力
     * - 可见时间
     * - 隐藏计分板
     * - 商店：同普通杀手
     * - 技能：鬼影步（向方向键方向瞬移4格，原地留下残影假人，0.7秒后现身残影消失；
     *   释放无冷却但需现身才可使用；最多储备5次，存储回转20秒）
     * - 登车标语：你看到的，只是我的残影
     */
    public static SRERole GHOSTYING = TMMRoles.registerRole(
            new NormalRole(
                    GHOSTYING_ID,
                    new Color(110, 190, 220).getRGB(), // 幽蓝（鬼魅般苍白的蓝色）
                    false,  // 杀手阵营
                    true,   // 可以使用杀手能力
                    SRERole.MoodType.FAKE, // 虚假心情
                    Integer.MAX_VALUE, // 无限体力
                    true    // 隐藏计分板
            )
    ).setComponentKey(ModComponents.GHOSTYING)
            .setCanSeeTime(true)
            .setCanSeeCoin(true);

    /**
     * 狼人 - 杀手阵营
     *
     * - 虚假心情
     * - 无限体力
     * - 可见时间、可见金币
     * - 隐藏计分板
     * - 初始物品：狼刀
     * - 非黑灯状态下同普通杀手；黑灯后透视降低为半径7格，获得夜视+速度2，
     *   狼刀举刀加快65%，黑灯击杀后CD 18秒
     * - 被动：非黑灯状态下击杀玩家减少自身35%的黑灯购买冷却时间
     * - 商店：仅开锁器(80)、关灯(150)、午夜狼嚎(400)
     * - 特殊模式-午夜狼嚎（非疯魔模式）：开启后进入30秒黑灯并播放狼嚎，
     *   期间狼刀举刀落刀无声、击杀CD 6秒、被击杀者出血量增加、狼人获得静步；购买CD 240秒
     * - 登车标语：谁会是下一个倒霉蛋？
     */
    public static SRERole WEREWOLF_KILLER = TMMRoles.registerRole(
            new NormalRole(
                    WEREWOLF_KILLER_ID,
                    new Color(85, 95, 115).getRGB(), // 狼灰蓝 - 夜色中的狼影
                    false,  // 杀手阵营
                    true,   // 可以使用杀手能力
                    SRERole.MoodType.FAKE, // 虚假心情
                    Integer.MAX_VALUE, // 无限体力
                    true    // 隐藏计分板
            )
    ).setComponentKey(ModComponents.WEREWOLF_KILLER)
            .setCanSeeTime(true)
            .setCanSeeCoin(true);

    /**
     * 坠木角色 - 独立中立
     * - 皮肤变为指定皮肤(dream.png)
     * - 虚假心情，无限体力，可见时间
     * - 胜利条件：存活到游戏结束（跟随胜利）
     * - 与皮革嘎的绑定生成，不占用中立位
     * - 被动：无法被除了皮革嘎的和亡命徒击杀，每20s获50金币，仅透视皮革嘎的
     */
    public static SRERole ZHUIMU = TMMRoles.registerRole(
            new NormalRole(
                    ZHUIMU_ID,
                    new Color(100, 200, 100).getRGB(), // 绿色
                    false,  // 非乘客阵营
                    false,  // 无杀手能力
                    SRERole.MoodType.FAKE, // 虚假心情
                    Integer.MAX_VALUE, // 无限体力
                    true    // 隐藏计分板
            )
    ).setComponentKey(ModComponents.ZHUIMU)
            .setNeutrals(true)
            .setCanSeeTime(true)
            .setCanSeeCoin(true)
            .setOccupiedRoleCount(0)
            .setDefaultEnableNeededPlayerCount(8)
            .setCanAutoAddMoney(false);

    /**
     * 皮革嘎的角色 - 独立中立
     * - 模型变为一头猪
     * - 虚假心情，无限体力，可见时间
     * - 胜利条件：击杀坠木（若坠木不是皮革嘎的所杀也判定为皮革嘎的胜利）
     * - 与坠木绑定生成，不占用中立位
     * - 被动：无法被除了亡命徒击杀，每20s获50金币，仅透视坠木
     * - 初始道具：皮革嘎的的铁剑（3击击杀坠木）
     */
    public static SRERole PIGE = TMMRoles.registerRole(
            new NormalRole(
                    PIGE_ID,
                    new Color(255, 150, 150).getRGB(), // 粉色
                    false,  // 非乘客阵营
                    false,  // 无杀手能力
                    SRERole.MoodType.FAKE, // 虚假心情
                    Integer.MAX_VALUE, // 无限体力
                    true    // 隐藏计分板
            ) {
                @Override
                public java.util.List<net.minecraft.world.item.ItemStack> getDefaultItems() {
                    java.util.List<net.minecraft.world.item.ItemStack> items = new java.util.ArrayList<>();
                    items.add(org.agmas.noellesroles.init.ModItems.PIGE_SWORD.getDefaultInstance());
                    return items;
                }
            }
    ).setComponentKey(ModComponents.PIGE)
            .setNeutrals(true)
            .setCanSeeTime(true)
            .setCanSeeCoin(true)
            .setOccupiedRoleCount(0)
            .setDefaultEnableNeededPlayerCount(8)
            .setCanAutoAddMoney(false);

    /**
     * 嘉豪角色
     * - 属于好人阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 有限体力（标准冲刺时间）
     * - 可见时间
     * - 技能（G键）：选择歌曲播放，播放期间皮肤变为嘉豪史蒂夫贴图，持续30秒，CD100秒
     * - 副技能（Shift+G）：花费300金币，使半径8格玩家视角注视于自己，自身高亮15秒
     */
    public static SRERole JIAHAO = TMMRoles.registerRole(new NormalRole(
            JIAHAO_ID,
            new Color(60, 60, 60).getRGB(), // 黑灰色
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.REAL,  // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),    // 有限体力
            false   // 显示计分板
    ).setComponentKey(ModComponents.JIAHAO))
            .setCanSeeTime(true)
            .setDefaultMax(1);

    /**
     * 乌鸦 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 有限体力（标准冲刺时间）
     * - 时间不可见
     * - 技能：对尸体按下技能键食用，食用技能同秃鹫（破坏尸体线索），冷却90秒
     * - 战无不胜：播放前30秒音乐并获得速度 I，独立冷却100秒
     * - 商店：短管霰弹枪(300金币)
     */
    public static SRERole WUYAGE_NANBANJIUUBIEBAN = TMMRoles.registerRole(new NormalRole(
            WUYAGE_NANBANJIUUBIEBAN_ID,
            new Color(45, 45, 60).getRGB(), // 乌鸦黑
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.REAL,  // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),    // 有限体力
            false   // 显示计分板
    ) {
        @Override
        public java.util.List<io.wifi.starrailexpress.util.ShopEntry> getShopEntries() {
            java.util.List<io.wifi.starrailexpress.util.ShopEntry> entries = new java.util.ArrayList<>();
            // 短管霰弹枪 300金币
            entries.add(new io.wifi.starrailexpress.util.ShopEntry(
                    new ItemStack(org.agmas.noellesroles.init.ModItems.SHORT_SHOTGUN),
                    300,
                    io.wifi.starrailexpress.util.ShopEntry.Type.WEAPON));
            return entries;
        }
    }).setCanSeeCoin(true).setCanSeeTime(false);

    // ==================== 亡命徒阵营变体角色 ====================

    /**
     * 屠夫 - 亡命徒阵营变体
     * - 速度 VI + 急迫 III
     * - 初始道具：球棒 + 撬棍
     */
    public static SRERole BUTCHER_LOOSE_END = TMMRoles.registerRole(
            new LooseEndRole(BUTCHER_LOOSE_END_ID, 0x9F0000, false, false, SRERole.MoodType.NONE, -1, false,
                    new ArrayList<>(List.of(
                            new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30 * 20, 5, true, false, true),
                            new MobEffectInstance(MobEffects.DIG_SPEED, 30 * 20, 2, true, false, true)
                    ))))
            .setCanSeeTime(true).setCanUseInstinct(true).setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(0).setOtherModeRole(true)
            // 亡命徒变体：随本局亡命徒玩法生成，不允许用自选卡直接指定
            .setSelfSelectable(false);

    /**
     * 清算者 - 亡命徒阵营变体
     * - 速度 II
     * - 初始道具：狙击枪(已装倍镜+满弹) + 64发子弹 + 2手雷 + 撬棍
     * - 狙击枪击杀后3秒冷却，未击杀1秒冷却
     */
    public static SRERole LIQUIDATOR_LOOSE_END = TMMRoles.registerRole(
            new LooseEndRole(LIQUIDATOR_LOOSE_END_ID, 0x9F0000, false, false, SRERole.MoodType.NONE, -1, false,
                    new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30 * 20, 1, true, false, true)))
            .setCanSeeTime(true).setCanUseInstinct(true).setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(0).setOtherModeRole(true)
            // 亡命徒变体：随本局亡命徒玩法生成，不允许用自选卡直接指定
            .setSelfSelectable(false);

    /**
     * 史莱姆角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 有限体力
     * - 不可见时间
     * - 被动：自带跳跃提升 II 效果
     * - 技能：花费75金币将脚下 3x3 的方块临时变成史莱姆块，持续20秒后恢复原样，冷却30秒
     * - 商店：史莱姆球(10)
     * - 介绍：一个史莱姆
     * - 登车标语：好黏
     */
    public static SRERole SHILAIMU = TMMRoles.registerRole(new NormalRole(
            SHILAIMU_ID,
            new Color(144, 238, 144).getRGB(), // 浅绿色 - 代表史莱姆的黏液质感
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.REAL,  // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),    // 标准冲刺时间（有限体力）
            false   // 显示计分板
    ) {
        @Override
        public java.util.List<io.wifi.starrailexpress.util.ShopEntry> getShopEntries() {
            java.util.List<io.wifi.starrailexpress.util.ShopEntry> entries = new java.util.ArrayList<>();
            // 史莱姆球 10金币
            entries.add(new io.wifi.starrailexpress.util.ShopEntry(
                    new ItemStack(net.minecraft.world.item.Items.SLIME_BALL),
                    10,
                    io.wifi.starrailexpress.util.ShopEntry.Type.TOOL));
            return entries;
        }
    }.setComponentKey(org.agmas.noellesroles.game.roles.innocence.shilaimu.ShilaimuPlayerComponent.KEY))
            .setCanSeeCoin(true)
            .setCanSeeTime(false);

    /**
     * 铁傀儡角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 假心情系统（心情条伪装同故障机器人，见 GlitchRobotMoodMixin）
     * - 体力为正常平民的1.5倍
     * - 不可见时间
     * - 技能：对准玩家按下技能键将其击退2格、击飞4格，并造成缓慢II+失明2秒，
     *   射程2.7格，最多存储3次，存储恢复CD 30秒，释放间隔CD 6秒
     * - 被动：免疫一次球棒伤害，但被球棒击打后获得技能禁用、禁止移动、按键禁用、失明效果5秒
     * - 登车标语：铁壁守关
     */
    public static SRERole IMIRONMAN_TIEKUILEI = TMMRoles.registerRole(new NormalRole(
            IMIRONMAN_TIEKUILEI_ID,
            new Color(192, 192, 192).getRGB(), // 铁色
            true,   // 平民阵营
            false,  // 无杀手能力
            SRERole.MoodType.FAKE, // 假心情
            (int) (TMMRoles.CIVILIAN.getMaxSprintTime() * 1.5), // 体力为正常平民的1.5倍
            false   // 显示计分板
    ).setComponentKey(ModComponents.IMIRONMAN_TIEKUILEI))
            .setCanSeeCoin(true)
            .setCanSeeTime(false);

    /**
     * 逃票者角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 有限冲刺时间
     * - 被动技能：其他玩家在自己半径4.5格内累计存在65秒后，即可在背包内知晓该玩家的阵营归属（显示头像）
     * - 被动豁免：被平民阵营玩家击杀不会触发小脑惩罚，击杀者会收到提示“他只是一个困难的人...”
     * - 登车标语：查票？我可不在这辆车上
     */
    public static SRERole TAOPIAOZHE = TMMRoles.registerRole(new NormalRole(
                    TAOPIAOZHE_ID, // 角色 ID
                    new Color(80, 80, 95).getRGB(), // 深灰蓝色 - 代表躲藏与逃票
                    true, // isInnocent = 平民阵营
                    false, // canUseKiller = 无杀手能力
                    SRERole.MoodType.REAL, // 真实心情
                    TMMRoles.CIVILIAN.getMaxSprintTime(), // 有限体力
                    false // 不隐藏计分板
            ).setComponentKey(org.agmas.noellesroles.game.roles.innocence.taopiaozhe.TaopiaozhePlayerComponent.KEY))
            .setCanSeeTime(false)
            .setCanSeeCoin(true);

    /**
     * 绑匪
     * - 属于特殊中立阵营
     * - 不能使用杀手能力
     * - 假心情系统
     * - 无限体力
     * - 可见时间
     * - 技能（G键）：瞄准附近玩家将其绑架（禁言、禁技能、禁道具、禁背包），
     *  * 绑架期间目标每 tick 被牵引到绑匪身后，可拖到任意位置后再按一次 G 放下。
     *  * 绑架目标若是杀手，60 秒后可自行挣脱
     *  - 特殊时刻（审判阶段）：满 6 人且场上存活人数达标后，按 G（视线无目标时）进入『审判阶段』：
     *  * 绑架技能失效，获得枪与刀，枪击杀人不掉落，枪冷却按绑架人数递减
     *  * （6人获得一层盾 … 10人-80％）；审判阶段绑匪杀死的人记为被绑架（在自己房间被捆绑）。
     *  * 当场上所有其他存活玩家都被绑架时绑匪胜利
     *   - 本能（透视）：所有存活玩家在绑匪眼中显示粉色轮廓，被绑架的人质显示红色轮廓。
     */
    public static SRERole kidnapper = TMMRoles.registerRole(
                    new NormalRole(KIDNAPPER_ID,
                            new Color(64, 64, 64).getRGB(),// 深灰色
                            false,//非乘客阵营
                            false,//无杀手能力
                            SRERole.MoodType.FAKE, // 虚假心情
                            Integer.MAX_VALUE, // 无限体力
                            true//不显示计分板
                    ) {
                        @Override
                        public java.util.List<net.minecraft.world.item.ItemStack> getDefaultItems() {
                            java.util.List<net.minecraft.world.item.ItemStack> items = new java.util.ArrayList<>();
                            // 出生自带一根捆绳
                            items.add(org.agmas.noellesroles.init.ModItems.KIDNAP_ROPE.getDefaultInstance());
                            return items;
                        }
                    }.setComponentKey(org.agmas.noellesroles.game.roles.neutral.kidnapper.KidnapperPlayerComponent.KEY))
            .setNeutrals(true)
            .setCanSeeCoin(true)
            .setCanUseInstinct(true) // 绑匪本能：透视所有玩家（粉色），被绑架人质为红色
            .setCanIgnoreBlackout(true); // 黑灯免疫：熄灯不再给绑匪施加失明/黑暗（减速）

    /**
     * 判断角色是否为亡命徒阵营变体（亡命徒/屠夫/清算者）
     */
    public static boolean isLooseEndVariant(SRERole role) {
        if (role == null) return false;
        var id = role.identifier();
        return id.equals(TMMRoles.LOOSE_END.identifier())
                || id.equals(BUTCHER_LOOSE_END_ID)
                || id.equals(LIQUIDATOR_LOOSE_END_ID);
    }

    /**
     * 判断角色是否为亡命徒阵营变体（通过路径字符串比较）
     */
    public static boolean isLooseEndVariantPath(SRERole role) {
        if (role == null) return false;
        String path = role.identifier().getPath();
        return path.equals(TMMRoles.LOOSE_END.identifier().getPath())
                || path.equals(BUTCHER_LOOSE_END_ID.getPath())
                || path.equals(LIQUIDATOR_LOOSE_END_ID.getPath());
    }

    public static final SRERole CHARA = TMMRoles.registerRole(new CharaRole())
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultEnableChance(100);

    public static final ResourceLocation WANGHUN_ID = org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole.ID;
    public static final SRERole WANGHUN = TMMRoles.registerRole(new org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole());

    public static final ResourceLocation ROULETTE_DEVIL_ID = Noellesroles.id("roulette_devil");
    public static final SRERole ROULETTE_DEVIL = TMMRoles.registerRole(new RouletteDevilRole(ROULETTE_DEVIL_ID))
            .setDefaultEnableChance(3000);

    /**
     * 骷髅 - 平民阵营
     * - 「嘟嘟哒嘟嘟哒」：一具会走路的骷髅
     * - 无限体力（maxSprintTime = Integer.MAX_VALUE）、理智不掉（职业数据每 tick 维持）
     * - 模型是原版骷髅（EntityDisguise 伪装，全客户端可见）
     * - 弱点 1：被刀左键一下直接散架（即死）
     * - 弱点 2：被「能空手打人」的职业（熊孩子 / 武术家 / 红美铃等）在 10 秒内打 3 下也会散架，
     * 且误杀者会吃到小脑惩罚
     * - 弱点 3：白天头顶持续 5 秒无方块遮挡 → 白天自燃（有倒计时预警）
     * - 被动提示：半径 8 格内持刀玩家会看到红字「骷髅可以用刀左键直接打散架」
     * - 技能（G）：骷髅音效（嘟嘟哒嘟嘟哒），冷却 30 秒
     * - 登车标语：一具脆得一碰就散的骨头。
     */
    public static SRERole SKELETON = TMMRoles.registerRole(new SkeletonRole(
            SKELETON_ID,
            new Color(229, 228, 221).getRGB(), // 骨白色
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情（靠职业数据维持满值 → 理智不掉）
            Integer.MAX_VALUE, // 无限体力
            false // 不显示对局计时（与普通平民一致）
    )).setRoleData(org.agmas.noellesroles.role_data.innocence.SkeletonRoleData::new)
            .setCanSeeCoin(true)
            .setCanSeeTime(false)
            .setDefaultMax(1);

    /**
     * 魔法师 - 平民阵营
     * - 注意 ID 是 {@code noellesroles:mage}，与已有的「魔术师 magician」「巫师 wizard」「女巫 witch」不冲突
     * - 技能「变形术」：打开背包点击一名玩家头像 → 花费 175 金币，把对方随机变成
     * 鸡 / 牛 / 羊 / 猪之一，持续 8 秒
     * - 变形期间：目标无法使用任何道具与技能（USED_BANED + SKILL_BANED），但无敌
     * - 冷却 100 秒（统一技能组件独立状态，HUD 自动显示）；背包里的头像在冷却/缺钱时会灰显
     * - 登车标语：把麻烦变成一只鸡。
     */
    public static SRERole MAGE = TMMRoles.registerRole(new MageRole(
            MAGE_ID,
            new Color(120, 90, 200).getRGB(), // 魔法紫
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准体力
            false // 不显示对局计时（与普通平民一致）
    )).setCanSeeCoin(true)
            .setCanSeeTime(false)
            .setDefaultMax(1);

    /**
     * 初始化并注册所有角色
     * 在模组初始化时调用
     */
    public static final SRERole WHITE_KNIGHT = TMMRoles.registerRole(new org.agmas.noellesroles.game.apocalypse.WhiteKnightRole());
    public static final SRERole RED_KNIGHT = TMMRoles.registerRole(new org.agmas.noellesroles.game.apocalypse.RedKnightRole());
    public static final SRERole BLACK_KNIGHT = TMMRoles.registerRole(new org.agmas.noellesroles.game.apocalypse.BlackKnightRole());
    public static final SRERole SOUL_APOSTLE = TMMRoles.registerRole(new org.agmas.noellesroles.game.apocalypse.SoulApostleRole());
    public static final SRERole BLOOD_JUDGE = TMMRoles.registerRole(new org.agmas.noellesroles.game.apocalypse.BloodJudgeRole());
    public static final SRERole PALE_KNIGHT = TMMRoles.registerRole(new org.agmas.noellesroles.game.apocalypse.PaleKnightRole());

    public static void init() {
        SOUL_APOSTLE.addBothRelatedRole(XUNDAOZHE);
        BLOOD_JUDGE.addBothRelatedRole(CORRUPT_COP);
        WHITE_KNIGHT.addBothRelatedRole(POISONER);
        RED_KNIGHT.addBothRelatedRole(ILIKEMONEY);
        BLACK_KNIGHT.addBothRelatedRole(PELICAN);
        PALE_KNIGHT.addBothRelatedRole(pro.fazeclan.river.stupid_express.constants.SERoles.NECROMANCER);
        SREPlayerPoisonComponent.canSyncedRolePaths.add(WHITE_KNIGHT.identifier().getPath());
        BounsRoles.init();
        RouletteDevilRole.register();
        CharaRole.register();
        org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole.register();
        SREPlayerPoisonComponent.canSyncedRolePaths.add(ModRoles.POISONER_ID.getPath());
        SREPlayerPoisonComponent.canSyncedRolePaths.add(ModRoles.BARTENDER_ID.getPath());
        SREArmorPlayerComponent.canSyncedRolePaths.add(ModRoles.BARTENDER_ID.getPath());
        SREPlayerMoodComponent.canSyncedRolePaths.add(ModRoles.MA_CHEN_XU_ID.getPath());
        SREPlayerMoodComponent.canSyncedRolePaths.add(ModRoles.WRAITH_ASSASSIN_ID.getPath());
        SREPlayerPoisonComponent.canSyncedRolePaths.add(ModRoles.INFECTED_ID.getPath());

        // 设置疫使与毒师互斥
        ModRoles.INFECTED.addTwoWayOpposingRole(ModRoles.POISONER);

        // 设置迷失杀手与魔术师互斥
        ModRoles.LOST_KILLER.addTwoWayOpposingRole(ModRoles.MAGICIAN);

        // 设置鹈鹕与纵火犯互斥
        ModRoles.PELICAN.addTwoWayOpposingRole(SERoles.ARSONIST);
        org.agmas.harpymodloader.modded_murder.RoleAssignmentManager.addOccupationRole(SERoles.ARSONIST, FIREFIGHTER);
        org.agmas.harpymodloader.modded_murder.RoleAssignmentManager.addOccupationRole(FIREFIGHTER, SERoles.ARSONIST);
        SERoles.ARSONIST.addBothRelatedRole(FIREFIGHTER);
        // 设置鹈鹕与秉烛人互斥
        ModRoles.PELICAN.addTwoWayOpposingRole(ModRoles.CANDLE_BEARER);
        ModRoles.PELICAN.addTwoWayOpposingRole(SERoles.INITIATE);

        // 设置教父与初学者互斥
        ModRoles.GODFATHER.addTwoWayOpposingRole(SERoles.INITIATE);
        // 设置鹈鹕与教父互斥
        ModRoles.PELICAN.addTwoWayOpposingRole(ModRoles.GODFATHER);
        ModRoles.CHARA.addTwoWayOpposingRole(ModRoles.GODFATHER);
        // 设置鹈鹕与傀儡师互斥
        ModRoles.PELICAN.addTwoWayOpposingRole(ModRoles.PUPPETEER);
        // 设置鹈鹕与渡鸦互斥
        ModRoles.PELICAN.addTwoWayOpposingRole(ModRoles.RAVEN);

        RoleSkill.register(ModRoles.THE_FOOL, FoolPlayerComponent::useSkill);

        // 初始化叛徒职业和新修饰符
        TraitorAndModifiers.init();
        ModifierEffects.init();
    }
}
