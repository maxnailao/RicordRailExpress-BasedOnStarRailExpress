package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.network.packet.*;
import io.wifi.starrailexpress.network.packet.EditNewspaperPacket;
import io.wifi.starrailexpress.network.packet.EnableTaskHighlightPacket;
import io.wifi.starrailexpress.network.packet.ShowCustomNewspaperPacket;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import org.agmas.noellesroles.packet.MomentMusicS2CPacket;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.content.item.Rpg7ShootPayload;
import org.agmas.noellesroles.content.item.SilencedPistolShootPayload;
import org.agmas.noellesroles.content.item.DualPistolShootPayload;
import org.agmas.noellesroles.content.item.DesertEagleShootPayload;
import org.agmas.noellesroles.content.item.ZeroOneFiveSecondShotPayload;
import org.agmas.noellesroles.content.item.ZeroOneFiveShootPayload;
import org.agmas.noellesroles.packet.*;
import org.agmas.noellesroles.game.minigame.roulette.RouletteNetworking;
import org.agmas.noellesroles.game.minigame.roulette.RouletteSupply;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilSessions;

public class ModPackets {
    // ==================== 网络包ID定义 ====================
    public static final CustomPacketPayload.Type<MorphC2SPacket> MORPH_PACKET = MorphC2SPacket.ID;
    public static final CustomPacketPayload.Type<SwapperC2SPacket> SWAP_PACKET = SwapperC2SPacket.ID;
    public static final CustomPacketPayload.Type<AbilityC2SPacket> ABILITY_PACKET = AbilityC2SPacket.ID;
    public static final CustomPacketPayload.Type<OpenIntroPayload> OPEN_INTRO_PACKET = OpenIntroPayload.ID;
    public static final CustomPacketPayload.Type<VultureEatC2SPacket> VULTURE_PACKET = VultureEatC2SPacket.ID;
    public static final CustomPacketPayload.Type<ThiefStealC2SPacket> THIEF_PACKET = ThiefStealC2SPacket.ID;
    public static final CustomPacketPayload.Type<ManipulatorC2SPacket> MANIPULATOR_PACKET = ManipulatorC2SPacket.ID;
    public static final CustomPacketPayload.Type<AmonSelectTargetC2SPacket> AMON_SELECT_TARGET_PACKET = AmonSelectTargetC2SPacket.ID;

    public static final CustomPacketPayload.Type<ExecutionerSelectTargetC2SPacket> EXECUTIONER_SELECT_TARGET_PACKET = ExecutionerSelectTargetC2SPacket.ID;
    public static final CustomPacketPayload.Type<InsaneKillerAbilityC2SPacket> INSANE_KILLER_ABILITY_PACKET = InsaneKillerAbilityC2SPacket.ID;
    public static final CustomPacketPayload.Type<RecorderC2SPacket> RECORDER_PACKET = RecorderC2SPacket.TYPE;
        public static final CustomPacketPayload.Type<MercenaryContractSignC2SPacket> MERCENARY_CONTRACT_SIGN_PACKET = MercenaryContractSignC2SPacket.TYPE;
    public static final CustomPacketPayload.Type<MonitorMarkC2SPacket> MONITOR_MARK_PACKET = MonitorMarkC2SPacket.ID;
    public static final CustomPacketPayload.Type<WaterGhostUseSkillC2SPacket> WATER_GHOST_SKILL_PACKET = WaterGhostUseSkillC2SPacket.TYPE;

    public static final CustomPacketPayload.Type<MorticianToggleModeC2SPacket> MORTICIAN_TOGGLE_MODE_PACKET = MorticianToggleModeC2SPacket.TYPE;

    public static final CustomPacketPayload.Type<MorticianCreateBodyC2SPacket> MORTICIAN_CREATE_BODY_PACKET = MorticianCreateBodyC2SPacket.TYPE;

    public static final CustomPacketPayload.Type<ImitatorSwitchSlotC2SPacket> IMITATOR_SWITCH_SLOT_PACKET = ImitatorSwitchSlotC2SPacket.TYPE;

    public static final CustomPacketPayload.Type<PhilanthropistC2SPacket> PHILANTHROPIST_DONATE_PACKET = PhilanthropistC2SPacket.ID;

    public static void registerPackets() {
        PayloadTypeRegistry.playC2S().register(PalmChargePacket.ID, PalmChargePacket.CODEC);
        PayloadTypeRegistry.playC2S().register(PortalTrailRequest.ID, PortalTrailRequest.CODEC);
        PayloadTypeRegistry.playC2S().register(PortalDestinationPacket.ID, PortalDestinationPacket.CODEC);
        RouletteNetworking.register();
        RouletteSupply.register();
        PayloadTypeRegistry.playC2S().register(RouletteDevilC2SPacket.ID, RouletteDevilC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(RouletteDevilStateS2CPacket.ID, RouletteDevilStateS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenScreenPayload.ID, OpenScreenPayload.CODEC);
        RouletteDevilSessions.registerNetworking();
        PayloadTypeRegistry.playC2S().register(IdentityScannerRequestC2SPacket.ID, IdentityScannerRequestC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(IdentityScannerStateS2CPacket.ID, IdentityScannerStateS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(GravityFlipS2CPacket.ID, GravityFlipS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(TimeRewindVisualS2CPacket.ID, TimeRewindVisualS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(MomentMusicS2CPacket.ID, MomentMusicS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(FinalDuelBannerS2CPacket.ID, FinalDuelBannerS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(FinalDuelSettingsC2SPacket.ID, FinalDuelSettingsC2SPacket.CODEC);
        FinalDuelSettingsC2SPacket.register();
        // 音游：客户端结算分数上报
        PayloadTypeRegistry.playC2S().register(RhythmGameResultC2SPacket.ID,
                RhythmGameResultC2SPacket.CODEC);
        // 实体伪装：让客户端重新计算玩家尺寸 / 眼高
        PayloadTypeRegistry.playS2C().register(RefreshDimensionsS2CPacket.ID,
                RefreshDimensionsS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(ProblemScreenOpenC2SPacket.ID,
                ProblemScreenOpenC2SPacket.CODEC);
        // 对话 NPC：打开对话界面（S2C）与选项选择（C2S）
        PayloadTypeRegistry.playS2C().register(OpenDialogNpcScreenS2CPacket.ID,
                OpenDialogNpcScreenS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(DialogSelectC2SPacket.ID,
                DialogSelectC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ExecutionerSelectTargetC2SPacket.ID,
                ExecutionerSelectTargetC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ProblemSetEventC2SPacket.ID,
                ProblemSetEventC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(BroadcasterC2SPacket.ID, BroadcasterC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(NinjaAbilityC2SPacket.ID, NinjaAbilityC2SPacket.CODEC);

        PayloadTypeRegistry.playC2S().register(AbilityWithTargetC2SPacket.ID, AbilityWithTargetC2SPacket.CODEC);

        // 雕刻家：打开雕刻选人界面（S2C） + 选择要雕刻的长相（C2S）
        PayloadTypeRegistry.playS2C().register(SculptorCarveOpenS2CPacket.ID, SculptorCarveOpenS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(SculptorCarveC2SPacket.ID, SculptorCarveC2SPacket.CODEC);

        PayloadTypeRegistry.playC2S().register(VendingMachinesBuyC2SPacket.TYPE,
                VendingMachinesBuyC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(LotteryMachineDrawC2SPacket.TYPE,
                LotteryMachineDrawC2SPacket.CODEC);

        PayloadTypeRegistry.playS2C().register(VendingBuyMessageCallBackS2CPacket.ID,
                VendingBuyMessageCallBackS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenLotteryMachineScreenS2CPacket.ID,
                OpenLotteryMachineScreenS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(LotteryMachineResultS2CPacket.ID,
                LotteryMachineResultS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(WheelchairMoveC2SPacket.ID, WheelchairMoveC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(BroadcastMessageS2CPacket.ID, BroadcastMessageS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(CorruptCopSpawnS2CPacket.ID, CorruptCopSpawnS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(SnowHunterRadarS2CPacket.ID, SnowHunterRadarS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(SnowHunterMinimapScanS2CPacket.ID, SnowHunterMinimapScanS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(SnowHunterRadarLockS2CPacket.ID, SnowHunterRadarLockS2CPacket.CODEC);
        // 枪械射击弹道轨迹与狙击枪 3D 材质着弹特效（S2C） + XM-20 倍镜实时晃动瞄准角上报（C2S）
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.gunfx.GunTracerS2CPacket.ID,
                org.agmas.noellesroles.gunfx.GunTracerS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.gunfx.SniperImpactFxS2CPacket.ID,
                org.agmas.noellesroles.gunfx.SniperImpactFxS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(io.wifi.starrailexpress.compat.tacz.TaczSwayAimC2SPacket.ID,
                io.wifi.starrailexpress.compat.tacz.TaczSwayAimC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(io.wifi.starrailexpress.compat.tacz.TaczSwayAimC2SPacket.ID,
                (payload, context) -> context.server().execute(() ->
                        io.wifi.starrailexpress.compat.tacz.TaczSwayAimServer.handlePacket(context.player(), payload)));
        PayloadTypeRegistry.playS2C().register(CanMoveInTimeStopS2CPacket.ID, CanMoveInTimeStopS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ScanAllTaskPointsPayload.ID, ScanAllTaskPointsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ScanAllTaskPointsPayload.ID, ScanAllTaskPointsPayload.CODEC);


        PayloadTypeRegistry.playS2C().register(ShowCustomNewspaperPacket.ID, ShowCustomNewspaperPacket.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(EditNewspaperPacket.ID, EditNewspaperPacket.STREAM_CODEC);

        PayloadTypeRegistry.playC2S().register(PlayerResetS2CPacket.ID, PlayerResetS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ChefCookC2SPacket.ID, ChefCookC2SPacket.CODEC);
        // 厨师「客户端」食物盘 / 饮料盘：服务端广播盘子增删改（S2C），客户端右键改发交互包（C2S）
        PayloadTypeRegistry.playS2C().register(ChefTrayS2CPacket.ID, ChefTrayS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ChefTrayInteractC2SPacket.ID, ChefTrayInteractC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(PlayerResetS2CPacket.ID, PlayerResetS2CPacket.CODEC);

        PayloadTypeRegistry.playC2S().register(GamblerSelectRoleC2SPacket.ID, GamblerSelectRoleC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(GamblerSelectRoleC2SPacket.ID, GamblerSelectRoleC2SPacket.CODEC);

        PayloadTypeRegistry.playC2S().register(MorphC2SPacket.ID, MorphC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.BlackkeSelectTargetC2SPacket.ID,
                org.agmas.noellesroles.packet.BlackkeSelectTargetC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ZhensouzheLinkPacket.ID, ZhensouzheLinkPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(ZhensouzheLinkPacket.ID, ZhensouzheLinkPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.HuanmozheVexTargetC2SPacket.ID,
                org.agmas.noellesroles.packet.HuanmozheVexTargetC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(SilencerC2SPacket.ID, SilencerC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(SilencerHelpC2SPacket.ID, SilencerHelpC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenIntroPayload.ID, OpenIntroPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(NameTagSyncPayload.ID, NameTagSyncPayload.CODEC);

        PayloadTypeRegistry.playC2S().register(OpenIntroPayload.ID, OpenIntroPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(AbilityC2SPacket.ID, AbilityC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(UnifiedSkillInputC2SPacket.ID, UnifiedSkillInputC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(WuyageMusicS2CPacket.ID, WuyageMusicS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(UnifiedSkillSelectC2SPacket.ID, UnifiedSkillSelectC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(ToggleInsaneSkillC2SPacket.ID, ToggleInsaneSkillC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(SwapperC2SPacket.ID, SwapperC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(VultureEatC2SPacket.ID, VultureEatC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(TryThrowItemPacket.ID, TryThrowItemPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.WizardShieldC2SPacket.ID,
                org.agmas.noellesroles.packet.WizardShieldC2SPacket.CODEC);
        // 魔法师「变形术」：背包里点玩家头像 → 把目标变成随机动物
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.MagePolymorphC2SPacket.ID,
                org.agmas.noellesroles.packet.MagePolymorphC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(WizardSwitchSpellC2SPacket.ID, WizardSwitchSpellC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ManipulatorC2SPacket.ID, ManipulatorC2SPacket.CODEC);
        // 木乃伊：诅咒选人（C2S）与打开背包选人（S2C）
        PayloadTypeRegistry.playC2S().register(MunaiyiCurseSelectC2SPacket.ID, MunaiyiCurseSelectC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(MunaiyiOpenInventoryS2CPacket.ID, MunaiyiOpenInventoryS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(AmonSelectTargetC2SPacket.ID, AmonSelectTargetC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ManipulatorControlInputC2SPacket.ID, ManipulatorControlInputC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(CipherDroneControlC2SPacket.ID, CipherDroneControlC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.CipherCloseDroneC2SPacket.ID,
                org.agmas.noellesroles.packet.CipherCloseDroneC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ManipulatorAbilityC2SPacket.ID, ManipulatorAbilityC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(OpenLockGuiS2CPacket.ID, OpenLockGuiS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenLockGuiS2CPacket.ID, OpenLockGuiS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenKeyForgeGuiS2CPacket.ID, OpenKeyForgeGuiS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenVendingMachinesScreenS2CPacket.ID,
                OpenVendingMachinesScreenS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenSupplyCrateScreenS2CPacket.ID,
                OpenSupplyCrateScreenS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(MapStatusBarSyncS2CPacket.ID, MapStatusBarSyncS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(StormStateS2CPacket.ID, StormStateS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(SnowguaiBlizzardInfoS2CPacket.ID, SnowguaiBlizzardInfoS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenGameConsoleS2CPacket.ID, OpenGameConsoleS2CPacket.CODEC);

        PayloadTypeRegistry.playS2C().register(ReasonerOpenScreenS2CPacket.ID, ReasonerOpenScreenS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ReasonerSubmitC2SPacket.ID, ReasonerSubmitC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ReasonerSubmitC2SPacket.ID, ReasonerSubmitC2SPacket::handle);

        // 重刑犯「做出你的抉择」：开启 GUI（S2C）与提交抉择（C2S）
        PayloadTypeRegistry.playS2C().register(ConvictChoiceOpenS2CPacket.ID, ConvictChoiceOpenS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ConvictChoiceSelectC2SPacket.ID, ConvictChoiceSelectC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ConvictChoiceSelectC2SPacket.ID,
                ConvictChoiceSelectC2SPacket::handle);

        // JiaLe 杀手：选择界面开启（S2C）、选择提交（C2S）与切换技能（C2S）
        PayloadTypeRegistry.playS2C().register(JiaLeOpenSelectS2CPacket.ID, JiaLeOpenSelectS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(JiaLeSelectAbilityC2SPacket.ID, JiaLeSelectAbilityC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(JiaLeCycleAbilityC2SPacket.ID, JiaLeCycleAbilityC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(JiaLeSelectAbilityC2SPacket.ID,
                JiaLeSelectAbilityC2SPacket::handle);
        ServerPlayNetworking.registerGlobalReceiver(JiaLeCycleAbilityC2SPacket.ID,
                JiaLeCycleAbilityC2SPacket::handle);

        // 点穴大师：穴位同步（S2C）与点击上报（C2S）
        PayloadTypeRegistry.playS2C().register(DianxueMasterSyncS2CPacket.ID, DianxueMasterSyncS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(DianxueMasterClickC2SPacket.ID, DianxueMasterClickC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DianxueMasterClickC2SPacket.ID, DianxueMasterClickC2SPacket::handle);

        PayloadTypeRegistry.playS2C().register(DoomedSinnerFateRevealS2CPacket.ID, DoomedSinnerFateRevealS2CPacket.CODEC);

        PayloadTypeRegistry.playS2C().register(BloodConfigS2CPacket.ID, BloodConfigS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(BloodConfigS2CPacket.ID, BloodConfigS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(CreateClientSmokeAreaPacket.ID, CreateClientSmokeAreaPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(CreateCreeperBombAreaPacket.ID, CreateCreeperBombAreaPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(BanditRevolverShootPayload.ID,
                BanditRevolverShootPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BanditRevolverShootPayload.ID,
                new BanditRevolverShootPayload.Receiver());

        // 注册消防斧攻击网络包
        PayloadTypeRegistry.playC2S().register(FireAxeStabPayload.ID,
                FireAxeStabPayload.CODEC);

        // 毒针命中网络包（与刀同构：客户端选目标，服务端复检后结算）
        PayloadTypeRegistry.playC2S().register(ToxinStabPayload.ID, ToxinStabPayload.CODEC);

        PayloadTypeRegistry.playC2S().register(InsaneKillerAbilityC2SPacket.ID,
                InsaneKillerAbilityC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(RecorderC2SPacket.TYPE, RecorderC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MercenaryContractSignC2SPacket.TYPE,
                MercenaryContractSignC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MonitorMarkC2SPacket.ID, MonitorMarkC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(WaterGhostUseSkillC2SPacket.TYPE, WaterGhostUseSkillC2SPacket.CODEC);

        // 葬仪模式切换网络包
        PayloadTypeRegistry.playC2S().register(MorticianToggleModeC2SPacket.TYPE, MorticianToggleModeC2SPacket.CODEC);

        // 葬仪造尸网络包
        PayloadTypeRegistry.playC2S().register(MorticianCreateBodyC2SPacket.TYPE, MorticianCreateBodyC2SPacket.CODEC);

        // 模仿者切换槽位网络包
        PayloadTypeRegistry.playC2S().register(ImitatorSwitchSlotC2SPacket.TYPE, ImitatorSwitchSlotC2SPacket.CODEC);

        // 慈善家捐赠网络包
        PayloadTypeRegistry.playC2S().register(PhilanthropistC2SPacket.ID, PhilanthropistC2SPacket.CODEC);

        // 派对狂网络包
        PayloadTypeRegistry.playC2S().register(PartyKillerC2SPacket.TYPE, PartyKillerC2SPacket.CODEC);

        // 注册短管霰弹枪装备音效网络包
        PayloadTypeRegistry.playC2S().register(ShortShotgunEquipPayload.ID, ShortShotgunEquipPayload.CODEC);

        // 注册零一五枪射击网络包
        PayloadTypeRegistry.playC2S().register(ZeroOneFiveShootPayload.ID, ZeroOneFiveShootPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ZeroOneFiveSecondShotPayload.ID, ZeroOneFiveSecondShotPayload.CODEC);

        // 注册海盗燧发枪射击网络包
        PayloadTypeRegistry.playC2S().register(PirateFlintlockShootPayload.ID, PirateFlintlockShootPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(PirateFlintlockShootPayload.ID,
                new PirateFlintlockShootPayload.Receiver());

        // 注册消音手枪射击/装填网络包
        PayloadTypeRegistry.playC2S().register(SilencedPistolShootPayload.ID, SilencedPistolShootPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SilencedPistolShootPayload.ID,
                new SilencedPistolShootPayload.Receiver());

        // 注册 RPG-7 射击/装填网络包
        PayloadTypeRegistry.playC2S().register(Rpg7ShootPayload.ID, Rpg7ShootPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Rpg7ShootPayload.ID, Rpg7ShootPayload::handle);

        // 注册双枪（左手/右手）射击网络包
        PayloadTypeRegistry.playC2S().register(DualPistolShootPayload.ID, DualPistolShootPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DualPistolShootPayload.ID,
                new DualPistolShootPayload.Receiver());

        // 注册沙漠之鹰射击/装填网络包
        PayloadTypeRegistry.playC2S().register(DesertEagleShootPayload.ID, DesertEagleShootPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DesertEagleShootPayload.ID,
                new DesertEagleShootPayload.Receiver());

        // 注册鹈鹕网络包
        PayloadTypeRegistry.playC2S().register(PelicanEatC2SPacket.ID, PelicanEatC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(PelicanReleaseC2SPacket.ID, PelicanReleaseC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(PelicanStateS2CPacket.ID, PelicanStateS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(PelicanProgressS2CPacket.ID, PelicanProgressS2CPacket.CODEC);
        // 鹈鹕肚内炸弹倒计时全场广播（S2C）
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.packet.PelicanBombCountdownS2CPacket.ID,
                org.agmas.noellesroles.packet.PelicanBombCountdownS2CPacket.CODEC);

        // 注册物品展示 ui网络包
        PayloadTypeRegistry.playS2C().register(DisplayItemS2CPacket.ID, DisplayItemS2CPacket.CODEC);

        // 注册赌徒 1% 奇迹特效包（客户端渲染）
        PayloadTypeRegistry.playS2C().register(GamblerMiracleS2CPacket.ID, GamblerMiracleS2CPacket.CODEC);

        // 注册失明症：导盲杖探测揭示包与生物声纹标记包（客户端接收器见 NoellesrolesClient）
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.ContactRevealS2CPacket.ID,
                org.agmas.noellesroles.packet.ContactRevealS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.SoundEchoS2CPacket.ID,
                org.agmas.noellesroles.packet.SoundEchoS2CPacket.CODEC);

        // 注册愚者网络包
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolPrayerC2SPacket.ID,
                org.agmas.noellesroles.game.roles.innocence.fool.FoolPrayerC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolLeaveMeetingC2SPacket.ID,
                org.agmas.noellesroles.game.roles.innocence.fool.FoolLeaveMeetingC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolTarotVoteC2SPacket.ID,
                org.agmas.noellesroles.game.roles.innocence.fool.FoolTarotVoteC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolExecutionerGunShootC2SPacket.ID,
                org.agmas.noellesroles.game.roles.innocence.fool.FoolExecutionerGunShootC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.ID,
                org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolExecutionerGunShootC2SPacket.ID,
                new org.agmas.noellesroles.game.roles.innocence.fool.FoolExecutionerGunShootC2SPacket.Receiver());

        // 注册清除血液粒子网络包
        PayloadTypeRegistry.playS2C().register(ClearBloodParticlesS2CPacket.ID, ClearBloodParticlesS2CPacket.CODEC);

        // 注册启用任务透视网络包
        PayloadTypeRegistry.playS2C().register(EnableTaskHighlightPacket.ID, EnableTaskHighlightPacket.CODEC);

        // 注册咒术师网络包
        PayloadTypeRegistry.playC2S().register(WarlockDomainC2SPacket.ID, WarlockDomainC2SPacket.CODEC);

        // 注册西部牛仔·决斗网络包
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.CowboyDuelC2SPacket.ID,
                org.agmas.noellesroles.packet.CowboyDuelC2SPacket.CODEC);

        // 注册嬉命人网络包
        PayloadTypeRegistry.playC2S().register(EmbalmerC2SPacket.ID, EmbalmerC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(EmbalmerSkinSwapS2CPacket.ID, EmbalmerSkinSwapS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.EmbalmerVoiceSwapC2SPacket.ID,
                org.agmas.noellesroles.packet.EmbalmerVoiceSwapC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.packet.EmbalmerPaletteS2CPacket.ID,
                org.agmas.noellesroles.packet.EmbalmerPaletteS2CPacket.CODEC);

        // 注册窃皮者网络包
        PayloadTypeRegistry.playC2S().register(SkincrawlerC2SPacket.ID, SkincrawlerC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(SkincrawlerSkinS2CPacket.ID, SkincrawlerSkinS2CPacket.CODEC);

        // 注册阿蒙夺舍皮肤顶替网络包
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.packet.AmonSkinS2CPacket.ID,
                org.agmas.noellesroles.packet.AmonSkinS2CPacket.CODEC);

        // 注册阿蒙终幕状态网络包
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.packet.AmonFinaleS2CPacket.ID,
                org.agmas.noellesroles.packet.AmonFinaleS2CPacket.CODEC);

        // 注册物资箱网络包
        PayloadTypeRegistry.playC2S().register(SupplyCrateSaveConfigC2SPacket.ID, SupplyCrateSaveConfigC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SupplyCrateSaveConfigC2SPacket.ID, SupplyCrateSaveConfigC2SPacket::handle);

        // 注册移动平台配置网络包
        PayloadTypeRegistry.playC2S().register(MovingPlatformConfigC2SPacket.TYPE, MovingPlatformConfigC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MovingPlatformConfigC2SPacket.TYPE, MovingPlatformConfigC2SPacket::handle);
        PayloadTypeRegistry.playC2S().register(HurricaneDeviceConfigC2SPacket.TYPE, HurricaneDeviceConfigC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(HurricaneDeviceConfigC2SPacket.TYPE, HurricaneDeviceConfigC2SPacket::handle);
        PayloadTypeRegistry.playC2S().register(TrashCanConfigC2SPacket.TYPE, TrashCanConfigC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(TrashCanConfigC2SPacket.TYPE, TrashCanConfigC2SPacket::handle);

        // 五子棋网络包
        PayloadTypeRegistry.playC2S().register(GomokuJoinC2SPacket.TYPE, GomokuJoinC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(GomokuMoveC2SPacket.TYPE, GomokuMoveC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(GomokuStateS2CPacket.TYPE, GomokuStateS2CPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(GomokuJoinC2SPacket.TYPE, GomokuJoinC2SPacket::handle);
        ServerPlayNetworking.registerGlobalReceiver(GomokuMoveC2SPacket.TYPE, GomokuMoveC2SPacket::handle);

        // 注册反应堆小游戏完成网络包
        PayloadTypeRegistry.playC2S().register(ReactorMinigameCompleteC2SPacket.TYPE, ReactorMinigameCompleteC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ReactorMinigameCompleteC2SPacket.TYPE, ReactorMinigameCompleteC2SPacket::handle);

        // 注册水阀小游戏完成网络包
        PayloadTypeRegistry.playC2S().register(WaterValveMinigameCompleteC2SPacket.TYPE, WaterValveMinigameCompleteC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(WaterValveMinigameCompleteC2SPacket.TYPE, WaterValveMinigameCompleteC2SPacket::handle);
        PayloadTypeRegistry.playC2S().register(DebrisPileMinigameCompleteC2SPacket.TYPE, DebrisPileMinigameCompleteC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DebrisPileMinigameCompleteC2SPacket.TYPE, DebrisPileMinigameCompleteC2SPacket::handle);
        // 象棋网络包
        PayloadTypeRegistry.playC2S().register(XiangqiJoinC2SPacket.TYPE, XiangqiJoinC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(XiangqiMoveC2SPacket.TYPE, XiangqiMoveC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(XiangqiStateS2CPacket.TYPE, XiangqiStateS2CPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(XiangqiJoinC2SPacket.TYPE, XiangqiJoinC2SPacket::handle);
        ServerPlayNetworking.registerGlobalReceiver(XiangqiMoveC2SPacket.TYPE, XiangqiMoveC2SPacket::handle);

        // 斗地主网络包
        PayloadTypeRegistry.playC2S().register(DoudizhuJoinC2SPacket.TYPE, DoudizhuJoinC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(DoudizhuBidC2SPacket.TYPE, DoudizhuBidC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(DoudizhuPlayC2SPacket.TYPE, DoudizhuPlayC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(DoudizhuStateS2CPacket.TYPE, DoudizhuStateS2CPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DoudizhuJoinC2SPacket.TYPE, DoudizhuJoinC2SPacket::handle);
        ServerPlayNetworking.registerGlobalReceiver(DoudizhuBidC2SPacket.TYPE, DoudizhuBidC2SPacket::handle);
        ServerPlayNetworking.registerGlobalReceiver(DoudizhuPlayC2SPacket.TYPE, DoudizhuPlayC2SPacket::handle);

        // 信使邮件包
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.CourierMailSendC2SPacket.TYPE, org.agmas.noellesroles.packet.CourierMailSendC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.CourierMailSendC2SPacket.TYPE, org.agmas.noellesroles.packet.CourierMailSendC2SPacket::handle);
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.CourierMailReceiveC2SPacket.TYPE, org.agmas.noellesroles.packet.CourierMailReceiveC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.CourierMailReceiveC2SPacket.TYPE, org.agmas.noellesroles.packet.CourierMailReceiveC2SPacket::handle);
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.CourierMailReplyC2SPacket.TYPE, org.agmas.noellesroles.packet.CourierMailReplyC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.CourierMailReplyC2SPacket.TYPE, org.agmas.noellesroles.packet.CourierMailReplyC2SPacket::handle);
        // 麻将网络包
        PayloadTypeRegistry.playC2S().register(MahjongJoinC2SPacket.TYPE, MahjongJoinC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MahjongDiscardC2SPacket.TYPE, MahjongDiscardC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MahjongActionC2SPacket.TYPE, MahjongActionC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(MahjongStateS2CPacket.TYPE, MahjongStateS2CPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MahjongJoinC2SPacket.TYPE, MahjongJoinC2SPacket::handle);
        ServerPlayNetworking.registerGlobalReceiver(MahjongDiscardC2SPacket.TYPE, MahjongDiscardC2SPacket::handle);
        ServerPlayNetworking.registerGlobalReceiver(MahjongActionC2SPacket.TYPE, MahjongActionC2SPacket::handle);

        // 积分榜网络包
        PayloadTypeRegistry.playC2S().register(ScoreboardSubmitC2SPacket.TYPE, ScoreboardSubmitC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ScoreboardRequestC2SPacket.TYPE, ScoreboardRequestC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(ScoreboardDataS2CPacket.TYPE, ScoreboardDataS2CPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ScoreboardSubmitC2SPacket.TYPE, ScoreboardSubmitC2SPacket::handle);
        ServerPlayNetworking.registerGlobalReceiver(ScoreboardRequestC2SPacket.TYPE, ScoreboardRequestC2SPacket::handle);

        // === 狼人杀模式网络包 ===
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.modes.werewolf.network.WerewolfActionC2SPacket.TYPE,
                org.agmas.noellesroles.game.modes.werewolf.network.WerewolfActionC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.modes.werewolf.network.WerewolfVoteC2SPacket.TYPE,
                org.agmas.noellesroles.game.modes.werewolf.network.WerewolfVoteC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.werewolf.network.WerewolfPhaseS2CPacket.TYPE,
                org.agmas.noellesroles.game.modes.werewolf.network.WerewolfPhaseS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.werewolf.network.WerewolfPrivateInfoS2CPacket.TYPE,
                org.agmas.noellesroles.game.modes.werewolf.network.WerewolfPrivateInfoS2CPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.game.modes.werewolf.network.WerewolfActionC2SPacket.TYPE,
                (payload, context) -> context.player().server.execute(() -> payload.handle(context.player())));
        ServerPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.game.modes.werewolf.network.WerewolfVoteC2SPacket.TYPE,
                (payload, context) -> context.player().server.execute(() -> payload.handle(context.player())));

        // 船长·舱门调度：服务端下发可选房间门列表，客户端回传选择结果
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.ConductorDoorListS2CPacket.ID,
                org.agmas.noellesroles.packet.ConductorDoorListS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.ConductorSelectDoorC2SPacket.ID,
                org.agmas.noellesroles.packet.ConductorSelectDoorC2SPacket.CODEC);

        // 神父：咏诵台词提交（C2S）、天堂序列状态同步（S2C）、咏诵界面开启（S2C）
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.PriestChantC2SPacket.ID,
                org.agmas.noellesroles.packet.PriestChantC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.packet.PriestHeavenStateS2CPacket.ID,
                org.agmas.noellesroles.packet.PriestHeavenStateS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.packet.PriestChantOpenS2CPacket.ID,
                org.agmas.noellesroles.packet.PriestChantOpenS2CPacket.CODEC);

        // 机动者：滑铲 / 滑铲跳请求（C2S）、跪滑姿态同步（S2C）、体力数值回落（S2C）
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.JidongzheSlideC2SPacket.ID,
                org.agmas.noellesroles.packet.JidongzheSlideC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.packet.JidongzheStaminaS2CPacket.ID,
                org.agmas.noellesroles.packet.JidongzheStaminaS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.packet.JidongzheSlidePoseS2CPacket.ID,
                org.agmas.noellesroles.packet.JidongzheSlidePoseS2CPacket.CODEC);

        // 玩偶制作器：界面开启（S2C）、玩家 ID 提交（C2S）
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.packet.PlushMakerOpenS2CPacket.ID,
                org.agmas.noellesroles.packet.PlushMakerOpenS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.PlushMakerCraftC2SPacket.ID,
                org.agmas.noellesroles.packet.PlushMakerCraftC2SPacket.CODEC);

        // Fake Steve / 怯懦：接管玩家身体时的客户端输入租约（S2C）、幻影显隐（S2C）与观测回报（C2S）。
        // 这三个 payload 之前没有注册，客户端注册接收器时会直接抛异常，导致「接管移动」整条链路失效；
        // 怯懦修饰符因此只剩下加速，无法真正沿路径跑走。
        PayloadTypeRegistry.playS2C().register(FakeSteveHuntS2CPacket.ID, FakeSteveHuntS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(FakeSteveControlS2CPacket.ID,
                FakeSteveControlS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(FakeSteveApparitionS2CPacket.ID,
                FakeSteveApparitionS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(FakeSteveApparitionObservationC2SPacket.ID,
                FakeSteveApparitionObservationC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(FakeSteveApparitionObservationC2SPacket.ID,
                (payload, context) -> org.agmas.noellesroles.game.fake_steve.FakeSteveApparitions
                        .onObservation(context.player(), payload.apparitionId(), payload.stage()));

        // 荡索者·钩爪输入（C2S）：薄转发到 ReconBotRoleData
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.ReconBotGrappleInputC2SPacket.ID,
                org.agmas.noellesroles.packet.ReconBotGrappleInputC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.ReconBotGrappleInputC2SPacket.ID,
                (payload, context) -> {
                    net.minecraft.server.level.ServerPlayer p = context.player();
                    p.server.execute(() -> {
                        org.agmas.noellesroles.role_data.killer.ReconBotRoleData data =
                                org.agmas.noellesroles.role_data.killer.ReconBotRoleData.of(p);
                        if (data != null) {
                            data.applyClientInput(payload.movementBits());
                        }
                    });
                });
        // 举重器材小游戏：S2C 打开界面 & 躺姿同步 / C2S 完成与退出上报
        PayloadTypeRegistry.playS2C().register(OpenWeightliftingMinigameS2CPacket.ID,
                OpenWeightliftingMinigameS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(WeightliftingPoseS2CPacket.ID,
                WeightliftingPoseS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(WeightliftingCompleteC2SPacket.ID,
                WeightliftingCompleteC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(WeightliftingExitC2SPacket.ID,
                WeightliftingExitC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(WeightliftingCompleteC2SPacket.ID,
                (payload, context) -> context.server().execute(() ->
                        org.agmas.noellesroles.game.minigame.weightlifting.WeightliftingMinigameSessions
                                .handleComplete(context.player(), payload.benchPos())));
        ServerPlayNetworking.registerGlobalReceiver(WeightliftingExitC2SPacket.ID,
                (payload, context) -> context.server().execute(() ->
                        org.agmas.noellesroles.game.minigame.weightlifting.WeightliftingMinigameSessions
                                .handleExit(context.player(), payload.benchPos())));
        org.agmas.noellesroles.game.minigame.weightlifting.WeightliftingMinigameSessions.registerEvents();
    }
}
