package org.agmas.noellesroles.init;

import org.agmas.noellesroles.game.roles.killer.miejianguo.MieRole;
import org.agmas.noellesroles.game.roles.innocence.lvguifen.GiantRoleData;
import org.agmas.noellesroles.game.roles.innocence.gangtiedan.ArmorRoleData;
import org.agmas.noellesroles.game.roles.innocence.dagou.DogRoleData;
import org.agmas.noellesroles.game.roles.innocence.xiaohuanxiong.RaccoonRole;
import org.agmas.noellesroles.game.roles.innocence.qiyidazhuan.PortalRoleData;
import org.agmas.noellesroles.game.roles.innocence.zapi.ZapiRole;
import org.agmas.noellesroles.game.roles.innocence.gunmugunmu.GunmuRoleData;
import io.wifi.starrailexpress.SRE;
import org.agmas.noellesroles.game.roles.innocence.penguin.PenguinRole;
import io.wifi.starrailexpress.api.RolePassive;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.agmas.noellesroles.packet.WuyageMusicS2CPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.noellesroles.role_data.killer.AssassinRoleData;
import org.agmas.noellesroles.role_data.killer.MaChenXuRoleData;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostItems;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.RicesRoleRhapsody;
import org.agmas.noellesroles.component.FoodDrinkGlowComponent;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.component.PlayerVolumeComponent;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.game.roles.innocence.alchemist.AlchemistPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.attendant.AttendantHandler;
import org.agmas.noellesroles.game.roles.innocence.coroner.CoronerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.fortuneteller.FortunetellerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.ghost.GhostPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.hoan_meirin.HoanMeirinPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.monitor.MonitorPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.painter.PainterPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.salted_fish.SaltedFishPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.kalabiqiumiao.KalabiqiumiaoPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.shushi.ShuShiPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.blood_feudist.BloodFeudistPlayerComponent;
import org.agmas.noellesroles.role_data.killer.DIORoleData;
import org.agmas.noellesroles.role_data.killer.DelayerRoleData;
import org.agmas.noellesroles.role_data.neutral.AmonRoleData;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.spellbreaker.SpellbreakerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.watcher.WatcherPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.eling_apex.ElingApexPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.candlebearer.CandleBearerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.commander.CommanderHandler;
import org.agmas.noellesroles.game.roles.neutral.mercenary.MercenaryPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.mortician.MorticianBodyMakerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.nian_shou.NianShouPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.recorder.RecorderPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.thief.ThiefPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.thousand_faces.ThousandFacesPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.vulture.VulturePlayerComponent;
import org.agmas.noellesroles.role_data.special.SuperLooseEndRoleData;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.role_data.innocence.ClockmakerRoleData;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SEItems;
import pro.fazeclan.river.stupid_express.constants.SERoles;

import java.util.UUID;

public class ModRolesInitialEventRegister {

    public static void register() {

        // 初始化亡灵之主事件（亡者复苏 / 角色初始化）
        org.agmas.noellesroles.game.roles.killer.undead_lord.UndeadLordHandler.init();

        // ========== 添加：游戏结束时强制重置黑警组件 ==========
        OnGameEnd.EVENT.register((serverLevel, gameWorldComponent) -> {
            for (var player : serverLevel.players()) {
                var comp = ModComponents.CORRUPT_COP.maybeGet(player).orElse(null);
                if (comp != null) {
                    comp.reset();  // 使用Reset 方法
                }
            }
        });

        // 游戏真正开始时也重置一次
        OnGameTrueStarted.EVENT.register((serverLevel) -> {
            for (var player : serverLevel.players()) {
                var comp = ModComponents.CORRUPT_COP.maybeGet(player).orElse(null);
                if (comp != null) {
                    comp.reset();
                }
            }
        });

        // 初始化仇杀客事件
        BloodFeudistPlayerComponent.registerEvents();
        // 欧拉一拳（不限职业，按玩家 UUID 维护连打状态，事件只注册一次）
        org.agmas.noellesroles.content.item.ora.OraPunchManager.registerEvents();
        // 初始化熊孩子音频事件
        org.agmas.noellesroles.game.roles.innocence.child.ChildPunchHandler.register();
        // 初始化武术家击打事件
        org.agmas.noellesroles.game.roles.innocence.wushujia.WushujiaPunchHandler.register();
        // 初始化皮革嘎的的铁剑攻击事件
        org.agmas.noellesroles.game.roles.neutral.pigegade.PigeSwordHandler.register();
        ModdedRoleAssigned.EVENT.register((player, role) -> {
            if (RoleUtils.compareRole(role, ModRoles.CONSPIRATOR)) {
                ModEventsRegister.reJudgeSpectatorsPenalty(player.level());
            }
            if (role.identifier().equals(ModRoles.BARTENDER.identifier())) {
                FoodDrinkGlowComponent.KEY.get(player).init();
            }
            if (role.identifier().equals(ModRoles.CHEF.identifier())) {
                FoodDrinkGlowComponent.KEY.get(player).init();
            }
            // 扮演者角色初始化：选定扮演职业并挂载其商店，清空杀手初始金币（伪装成普通平民）
            if (role.identifier().equals(ModRoles.BANYANZHE_ID)) {
                var banyanzheComponent = ModComponents.BANYANZHE.maybeGet(player).orElse(null);
                if (banyanzheComponent != null) {
                    banyanzheComponent.pickDisguiseIfAbsent();
                    SREPlayerShopComponent.KEY.get(player).setBalance(0);
                }
            }

            if (role.identifier().equals(ModRoles.DIO.identifier())) {
                RoleData.getOptional(DIORoleData.class, player).ifPresent(DIORoleData::init);
            }
            if (role.identifier().equals(RedHouseRoles.HOAN_MEIRIN.identifier())) {
                var tpc = HoanMeirinPlayerComponent.KEY.get(player);
                tpc.init();
            }
            if (role.identifier().equals(RedHouseRoles.FURANDORU.identifier())) {
                var tpc = GhostPlayerComponent.KEY.get(player);
                tpc.init();
            }
            if (role.identifier().equals(RedHouseRoles.MAID_SAKUYA.identifier())) {
                SREPlayerShopComponent.KEY.get(player).setBalance(100);
            }
            if (role.identifier().equals(ModRoles.JOJO.identifier())) {
                SREPlayerShopComponent.KEY.get(player).setBalance(100);
            }
            // 怀旧者不给予初始金币（覆盖杀手默认初始金币，该事件晚于杀手初始金币发放）
            if (role.identifier().equals(ModRoles.NOSTALGIST.identifier())) {
                SREPlayerShopComponent.KEY.get(player).setBalance(0);
            }
            // 初始化记录员
            if (role.identifier().equals(ModRoles.RECORDER.identifier())) {
                var tpc = RecorderPlayerComponent.KEY.get(player);
                tpc.initRecorder();
            }
            if (role.identifier().equals(ModRoles.EXAMPLER.identifier())) {
                var tpc = SREAbilityPlayerComponent.KEY.get(player);
                tpc.init(false);
                tpc.status = 0;
                tpc.sync();
                return;
            }
            if (role.identifier().equals(ModRoles.THIEF.identifier())) {
                int totalPlayers = SREGameWorldComponent.KEY.get(player.level()).getPlayerCount();
                var tpc = ThiefPlayerComponent.KEY.get(player);
                tpc.updateHonorCost(totalPlayers);
            }
            if (role.identifier().equals(ModRoles.WATCHER.identifier())) {
                var tpc = WatcherPlayerComponent.KEY.get(player);
                tpc.init();
            }
            if (role.identifier().equals(ModRoles.MERCENARY.identifier())) {
                var mercenary = MercenaryPlayerComponent.KEY.get(player);
                mercenary.init();
                mercenary.sync();
            }
            // 坠木角色初始化
            if (role.identifier().equals(ModRoles.ZHUIMU.identifier())) {
                var zhuimu = org.agmas.noellesroles.game.roles.neutral.zhuimu.ZhuimuPlayerComponent.KEY.get(player);
                zhuimu.init();
                zhuimu.sync();
            }
            // 皮革嘎的角色初始化（设置猪形态）
            if (role.identifier().equals(ModRoles.PIGE.identifier())) {
                var pige = org.agmas.noellesroles.game.roles.neutral.pigegade.PigegadePlayerComponent.KEY.get(player);
                pige.init();
                pige.sync();
            }
            // 将坠木和皮革嘎的加入同一个 team，确保互相可见（seeFriendlyInvisibles 保障透视）
            if (role.identifier().equals(ModRoles.ZHUIMU.identifier())
                    || role.identifier().equals(ModRoles.PIGE.identifier())) {
                joinZhuimuPigeTeam(player);
            }
            if (role.identifier().equals(ModRoles.WAYFARER.identifier())) {
                MCItemsUtils.clearItem(player);
                RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_REVOLVER.getDefaultInstance());
                RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_KNIFE.getDefaultInstance());
                // (WayfarerPlayerComponent.KEY.get(player)).reset();
                return;
            }
            if (role.identifier().equals(ModRoles.WIND_YAOSE.identifier())) {
                // 现在在NoellesRolesAbilityPlayerComponent serverTick中处理。
                return;
            }
            if (role.identifier().equals(ModRoles.ACCOUNTANT.identifier())) {
                // 会计角色初始化（由 RoleData 管理）
                var accountantData = io.wifi.starrailexpress.api.data.RoleData.getNullable(
                        org.agmas.noellesroles.role_data.innocence.AccountantRoleData.class, player);
                if (accountantData != null) {
                    accountantData.init();
                }
                return;
            }
            if (role.identifier().equals(ModRoles.ALCHEMIST.identifier())) {
                // 药剂师角色初始化
                var alchemistComponent = AlchemistPlayerComponent.KEY.get(player);
                alchemistComponent.init();
                return;
            }
            if (role.identifier().equals(ModRoles.WITCH.identifier())) {
                // 女巫角色初始化
                var witchComponent = org.agmas.noellesroles.game.roles.neutral.witch.WitchPlayerComponent.KEY.get(player);
                witchComponent.init();
                return;
            }
            if (role.identifier().equals(ModRoles.BLACKKE.identifier())) {
                // Hacker role initialization
                var blackkeComponent = org.agmas.noellesroles.game.roles.innocence.blackke.BlackkePlayerComponent.KEY.get(player);
                blackkeComponent.init();
                return;
            }
            if (role.identifier().equals(ModRoles.SHUSHI.identifier())) {
                // 术士角色初始化
                var shushiComponent = ShuShiPlayerComponent.KEY.get(player);
                shushiComponent.init();
                return;
            }
            // 派对狂角色初始化 - 基于开局玩家数设置threshold
            if (role.identifier().equals(ModRoles.PARTY_KILLER.identifier())) {
                int totalPlayers = SREGameWorldComponent.KEY.get(player.level()).getPlayerCount();
                var partyComponent = org.agmas.noellesroles.game.roles.killer.party.PartyPlayerComponent.KEY
                        .get(player);
                partyComponent.initThreshold(totalPlayers);
                return;
            }
            if (role.identifier().equals(TMMRoles.KILLER.identifier())) {
                player.addItem(TMMItems.KNIFE.getDefaultInstance().copy());
                return;
            }
            if (role.identifier().equals(TMMRoles.VIGILANTE.identifier())) {
                if (!SREItemUtils.hasItem(player, TMMItems.REVOLVER)) {
                    player.addItem(TMMItems.REVOLVER.getDefaultInstance().copy());
                }
                return;
            }
            if (role.identifier().equals(ModRoles.SHERIFF_ID)) {
                // 警卫角色初始化：重置任务计数
                return;
            }
            if (role.identifier().equals(ModRoles.ATTENDANT.identifier())) {
                if (player instanceof ServerPlayer sp)
                    SRE.SendRoomInfoToPlayer(sp);
                return;
            }
            if (role == ModRoles.GUEST_GHOST && player instanceof ServerPlayer serverPlayer) {
                SREPlayerShopComponent.KEY.get(player).setBalance(100);
                SackGhostItems.giveRelic(serverPlayer);
            }
            SREAbilityPlayerComponent abilityPlayerComponent = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY
                    .get(player);
            abilityPlayerComponent.init(false);
            abilityPlayerComponent.cooldown = NoellesRolesConfig.HANDLER.instance().generalCooldownTicks;

            if (role.equals(ModRoles.BROADCASTER)) {
                abilityPlayerComponent.cooldown = 0;
                SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(player);
                playerShopComponent.setBalance(200);
                playerShopComponent.sync();
            }
            if (role.equals(ModRoles.EXECUTIONER)) {
                ExecutionerPlayerComponent executionerPlayerComponent = (ExecutionerPlayerComponent) ExecutionerPlayerComponent.KEY
                        .get(player);
                SREPlayerShopComponent playerShopComponent = (SREPlayerShopComponent) SREPlayerShopComponent.KEY
                        .get(player);
                executionerPlayerComponent.init();
                playerShopComponent.setBalance(100);
                executionerPlayerComponent.sync();
            }
            if (role.equals(ModRoles.VULTURE)) {
                if (VulturePlayerComponent.KEY.isProvidedBy(player)) {
                    VulturePlayerComponent vulturePlayerComponent = VulturePlayerComponent.KEY.get(player);
                    vulturePlayerComponent.init();
                    vulturePlayerComponent.bodiesRequired = Math.max(1, (int) ((player.level().players().size() / 3f)
                            - Math.floor(player.level().players().size() / 6f)));
                    vulturePlayerComponent.sync();
                }
            }
            if (role.equals(ModRoles.PELICAN)) {
                if (PelicanPlayerComponent.KEY.isProvidedBy(player)) {
                    var pelicanComponent = PelicanPlayerComponent.KEY.get(player);
                    pelicanComponent.init();
                    int totalPlayers = SREGameWorldComponent.KEY.get(player.level()).getPlayerCount();
                    double percent = NoellesRolesConfig.HANDLER.instance().pelicanEatPercentage;
                    pelicanComponent.requiredEaten = Math.max(1,
                            (int) Math.ceil(totalPlayers * (percent / 100.0D)) - 1);
                    pelicanComponent.sync();
                }
            }
            if (role.equals(ModRoles.INSANE_KILLER)) {
                final var insaneKillerPlayerComponent = InsaneKillerPlayerComponent.KEY.get(player);
                insaneKillerPlayerComponent.init();
                insaneKillerPlayerComponent.sync();
            }
            if (role.equals(ModRoles.RECORDER)) {
                final var recorderPlayerComponent = RecorderPlayerComponent.KEY.get(player);
                recorderPlayerComponent.initializeRoles();
            }

            // 更新所有记录员的可用角色列表
            for (ServerPlayer p : player.getServer().getPlayerList().getPlayers()) {
                if (SREGameWorldComponent.KEY.get(p.level()).isRole(p, ModRoles.RECORDER)) {
                    RecorderPlayerComponent.KEY.get(p).updateAvailableRoles();
                }
            }
            if (role.equals(ModRoles.RECORDER)) {
                final var recorderPlayerComponent = RecorderPlayerComponent.KEY.get(player);
                recorderPlayerComponent.init();
                recorderPlayerComponent.sync();
            }

            if (role.equals(ModRoles.GAMBLER)) {
                org.agmas.noellesroles.game.roles.neutral.gambler.GamblerPlayerComponent gamblerPlayerComponent = org.agmas.noellesroles.game.roles.neutral.gambler.GamblerPlayerComponent.KEY
                        .get(player);
                gamblerPlayerComponent.init();
                gamblerPlayerComponent.sync();
            }

            if (role.equals(ModRoles.NOISEMAKER)) {
                org.agmas.noellesroles.game.roles.innocence.noise_maker.NoiseMakerPlayerComponent noiseMakerPlayerComponent = org.agmas.noellesroles.game.roles.innocence.noise_maker.NoiseMakerPlayerComponent.KEY
                        .get(player);
                noiseMakerPlayerComponent.init();
                noiseMakerPlayerComponent.sync();
            }
            if (role.equals(ModRoles.GHOST)) {
                org.agmas.noellesroles.game.roles.innocence.ghost.GhostPlayerComponent ghostPlayerComponent = org.agmas.noellesroles.game.roles.innocence.ghost.GhostPlayerComponent.KEY
                        .get(player);
                ghostPlayerComponent.init();
                ghostPlayerComponent.sync();
            }
            if (role.equals(ModRoles.CANDLE_BEARER)) {
                CandleBearerPlayerComponent candleBearer = CandleBearerPlayerComponent.KEY.get(player);
                candleBearer.init();
                RoleUtils.insertStackInFreeSlot(player, Items.CANDLE.getDefaultInstance());
                candleBearer.sync();
            }
            if (role.equals(ModRoles.CAKE_MAKER)) {
                ModComponents.CAKE_MAKER.get(player).init();
            }
            if (role.equals(ModRoles.RAVEN)) {
                ModComponents.RAVEN.get(player).init();
            }
            if (role.equals(ModRoles.AMON)) {
                RoleData.getOptional(AmonRoleData.class, player).ifPresent(AmonRoleData::init);
            }
            if (role.equals(ModRoles.WRAITH_ASSASSIN)) {
                ModComponents.WRAITH_ASSASSIN.get(player).init();
            }
            if (role.equals(ModRoles.ADVENTURER)) {
                ModComponents.ADVENTURER.get(player).init();
            }
            // 操纵师角色初始化
            if (role.equals(ModRoles.MANIPULATOR)) {
                ManipulatorPlayerComponent manipulatorPlayerComponent = ManipulatorPlayerComponent.KEY.get(player);
                manipulatorPlayerComponent.init();
                manipulatorPlayerComponent.sync();
            }
            // 巫毒师角色初始化 - 开局75秒冷却
            if (role.equals(ModRoles.VOODOO)) {
                abilityPlayerComponent.cooldown = 100 * 20;
                abilityPlayerComponent.sync();
                return;
            }
            // 密客角色初始化：开局技能即进入 120 秒冷却（第一架无人机需等待冷却结束才能召唤）
            if (role.equals(ModRoles.CIPHER)) {
                var cipherComponent = org.agmas.noellesroles.game.roles.neutral.cipher.CipherPlayerComponent.KEY.get(player);
                cipherComponent.init();
                abilityPlayerComponent.cooldown = org.agmas.noellesroles.game.roles.neutral.cipher.CipherPlayerComponent.FIRST_COOLDOWN_SECONDS * 20;
                abilityPlayerComponent.sync();
                // 必须 return：后面的 RicesRoleRhapsody.onRoleAssigned 会调 ability.init() 把冷却清零（同巫毒师）
                return;
            }
            if (role.equals(ModRoles.BOMBER)) {
                if (role.equals(ModRoles.MONITOR)) {
                    MonitorPlayerComponent monitorComponent = MonitorPlayerComponent.KEY.get(player);
                    monitorComponent.init();
                    monitorComponent.sync();
                }
                // bomberPlayerComponent.reset(); // 如果有 reset 方法
                ModComponents.BOMBER.sync(player);
            }
            // if (role.equals(SHERIFF)) {
            // player.giveItemStack(TMMItems.REVOLVER.getDefaultStack());
            // org.agmas.noellesroles.game.roles.sheriff.SheriffPlayerComponent
            // sheriffPlayerComponent =
            // org.agmas.noellesroles.game.roles.sheriff.SheriffPlayerComponent.KEY.get(player);
            // sheriffPlayerComponent.reset();
            // sheriffPlayerComponent.sync();
            // }
            // 在角色分配时清除之前的跟踪者状态（如果有）
            // 但是如果跟踪者正在进化（切换角色），不清除状态
            StalkerPlayerComponent stalkerComp = ModComponents.STALKER.get(player);
            if (!stalkerComp.isActiveStalker()) {
                stalkerComp.clearAll();
            }

            // // 在角色分配时清除之前的傀儡师状态（如果有）
            // // 但是如果傀儡师正在操控假人（临时切换角色），不清除状态
            // PuppeteerPlayerComponent puppeteerComp = ModComponents.PUPPETEER.get(player);
            // if (!puppeteerComp.isPuppeteerMarked) {
            // puppeteerComp.clearAll();
            // }
            RicesRoleRhapsody.onRoleAssigned(player, role);
            // 重置和职业初始化共用一次同步，后面的职业分支可能提前返回。
            abilityPlayerComponent.sync();
            if (role.identifier().equals(ModRoles.ELF.identifier())) {
                SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
                shopComponent.setBalance(45);
                return;
            }
            // 猎魔人角色初始化 - 初始金币45（同游侠）
            if (role.identifier().equals(ModRoles.LIEMOREN.identifier())) {
                SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
                shopComponent.setBalance(45);
                return;
            }

            // 纵火犯物品初始化
            if (role.equals(SERoles.ARSONIST)) {
                player.addItem(SEItems.JERRY_CAN.getDefaultInstance().copy());
                player.addItem(SEItems.LIGHTER.getDefaultInstance().copy());
            }
            if (role.equals(ModRoles.NIAN_SHOU)) {
                var comc = NianShouPlayerComponent.KEY.maybeGet(player).orElse(null);
                if (comc != null) {
                    comc.init();
                }
            }
            if (role.equals(ModRoles.PUPPETEER)) {
                var comc = PuppeteerPlayerComponent.KEY.maybeGet(player).orElse(null);
                if (comc != null) {
                    if (!comc.isActivePuppeteer())
                        comc.init();
                }
            }
            // 画家角色初始化
            if (role.equals(ModRoles.PAINTER)) {
                var painterComponent = PainterPlayerComponent.KEY.get(player);
                painterComponent.init();
                painterComponent.sync();
            }
            // 葬仪角色初始化
            if (role.equals(ModRoles.MORTICIAN_BODYMAKER)) {
                var morticianComponent = MorticianBodyMakerPlayerComponent.KEY.get(player);
                morticianComponent.init();
                morticianComponent.sync();
            }
            // 幻音师角色初始化
            if (role.equals(ModRoles.PHANTOM_MUSICIAN)) {
                var pmComponent = org.agmas.noellesroles.game.roles.neutral.phantom_musician.PhantomMusicianPlayerComponent.KEY
                        .get(player);
                pmComponent.init();
                pmComponent.sync();
            }
            if (role.equals(ModRoles.GODFATHER)) {
                if (player instanceof ServerPlayer sp) {
                    for (var p : sp.serverLevel().players()) {
                        if (p != null) {
                            p.playNotifySound(NRSounds.MAFIA, SoundSource.MASTER, 1.0F, 1.0F);
                        }
                    }
                }
            }
            // 熊孩子角色初始化
            if (role.identifier().equals(ModRoles.CHILD.identifier())) {
                var childComp = org.agmas.noellesroles.game.roles.innocence.child.ChildPlayerComponent.KEY.get(player);
                childComp.init();
                childComp.sync();
                return;
            }
            // 顽童角色初始化
            if (role.identifier().equals(ModRoles.WANTONG_XIAOPIHAI.identifier())) {
                var wantongComp = ModComponents.WANTONG.get(player);
                wantongComp.init();
                wantongComp.sync();
                return;
            }
            // 召回杀手角色初始化
            if (role.identifier().equals(ModRoles.RECALL_KILLER.identifier())) {
                var comp = ModComponents.RECALL_KILLER.get(player);
                comp.init();
                comp.sync();
                return;
            }
            // 情报官角色初始化
            if (role.identifier().equals(ModRoles.INTELLIGENCE.identifier())) {
                var comp = ModComponents.INTELLIGENCE.get(player);
                comp.init();
                comp.sync();
                return;
            }
            // 鬼魅角色初始化
            if (role.identifier().equals(ModRoles.BETTER_KILLER_GHOST.identifier())) {
                var comp = ModComponents.BETTER_KILLER_GHOST.get(player);
                comp.init();
                comp.sync();
                return;
            }

            // 时空旅者角色初始化
            if (role.identifier().equals(ModRoles.RUIKE.identifier())) {
                var comp = ModComponents.RUIKE.get(player);
                comp.init();
                comp.sync();
                return;
            }
            // 预备魔女角色初始化：开局随机技能（召回者 / 时空旅者 / 净化者 / 明星 / 死亡回溯）。
            // 框架在本监听器之后还会自己再调一次 onInit → init()，组件内部靠 skillLocked 保证一局只摇一次，
            // 这里先 init() 再 sync()，客户端拿到的就是本局最终技能。
            if (role.identifier().equals(ModRoles.PRE_WITCH.identifier())) {
                var preWitch = ModComponents.PRE_WITCH.get(player);
                preWitch.init();
                preWitch.sync();
                return;
            }
            // 雪原猎手初始化
            if (role.identifier().equals(ModRoles.SNOW_HUNTER.identifier())) {
                var comp = ModComponents.SNOW_HUNTER.get(player);
                comp.init();
            }
            // 恶灵角色初始化
            if (role.identifier().equals(ModRoles.ELING_APEX.identifier())) {
                var comp = ModComponents.ELING_APEX.get(player);
                comp.init();
                comp.sync();
            }
            // 诱杀者角色初始化
            if (role.identifier().equals(ModRoles.KILLMAN.identifier())) {
                var comp = ModComponents.KILLMAN.get(player);
                comp.init();
                comp.sync();
            }
            // 鬼影角色初始化
            if (role.identifier().equals(ModRoles.GHOSTYING.identifier())) {
                var comp = ModComponents.GHOSTYING.get(player);
                comp.init();
                comp.sync();
            }
            // 嘉豪角色初始化
            if (role.identifier().equals(ModRoles.JIAHAO.identifier())) {
                var comp = ModComponents.JIAHAO.get(player);
                comp.init();
                comp.sync();
            }
        });



    }

    static {//技能注册
        PenguinRole.registerSkills(ModRoles.STINKY_PENGUIN);
        //调用熊孩子技能注册
        org.agmas.noellesroles.game.roles.innocence.child.ChildSkillRegistry.register();
        //调用顽童技能注册（收回自己戴上的玩具手铐）
        org.agmas.noellesroles.game.roles.innocence.wantong.WantongSkillRegistry.register();
        RolePassive.register(ModRoles.PHANTOM_MUSICIAN,
                RolePassive.passive(SRE.id("phantom_musician_income"),
                        "passive.noellesroles.phantom_musician.income", 30 * 20, player -> {
                            var gameWorld = SREGameWorldComponent.KEY.get(player.level());
                            if (gameWorld.isRunning() && GameUtils.isPlayerAliveAndSurvival(player)) {
                                SREPlayerShopComponent.KEY.get(player).addToBalance(50);
                            }
                        }));
        // 重刑犯被动收入不在此注册 RolePassive：那会把它显示到 HUD 右下角被动栏。
        // 改由 ConvictPlayerComponent.tickActiveConvict 按配置的间隔/金额周期发放。
        // 魔术师：非强制死亡只能通过左轮/枪击死因致死（其余道具/刀/能力等照常命中但不致死）
        io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim == null || killer == null || victim == killer || victim.level() == null) {
                return true;
            }
            var game = SREGameWorldComponent.KEY.get(victim.level());
            if (game == null || !game.isRole(killer, ModRoles.MAGICIAN)) {
                return true;
            }
            if (io.wifi.starrailexpress.game.GameConstants.DeathReasons.REVOLVER.equals(deathReason)
                    || io.wifi.starrailexpress.game.GameConstants.DeathReasons.GUN_SHOT.equals(deathReason)
                    || io.wifi.starrailexpress.game.GameConstants.DeathReasons.ZERO_ONE_FIVE.equals(deathReason)) {
                return true;
            }
            killer.displayClientMessage(Component.translatable("message.magician.revolver_only")
                    .withStyle(ChatFormatting.DARK_RED), true);
            return false;
        });

        // 嬉命人：两个技能（变身派对 / 调色盘）+ 语音互换 / 调色盘管理器
        RoleSkill.register(ModRoles.EMBALMER,
                RoleSkill.skill(org.agmas.noellesroles.role_data.killer.EmbalmerRoleData.MASQUERADE_SKILL_ID,
                        "skill.noellesroles.embalmer.masquerade",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(player)) {
                                return false;
                            }
                            return org.agmas.noellesroles.role_data.killer.EmbalmerRoleData
                                    .triggerMasquerade(player);
                        }).cooldownTicks(org.agmas.noellesroles.role_data.killer.EmbalmerRoleData.MASQUERADE_COOLDOWN)
                        .showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("embalmer_palette"),
                        "skill.noellesroles.embalmer.palette",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(player)) {
                                return false;
                            }
                            return org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerPaletteManager
                                    .activate(player);
                        }).cooldownSeconds(60).showOnHud(true).announceToSelf(false).build());
        org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerVoiceSwapManager.register();
        org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerPaletteManager.register();

        // 宿命的罪人技能注册：
        // 技能 1「命运的启示」(G)：近距离查看准星目标最近 3 次杀人方式
        // 技能 2「重启」(Shift+G)：随机死因死亡脱离，回房间 + 短暂无敌
        RoleSkill.register(ModRoles.DOOMED_SINNER,
                RoleSkill.skill(SRE.id("doomed_sinner_revelation"),
                        "skill.noellesroles.doomed_sinner.revelation",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) {
                                return false;
                            }
                            ServerPlayer target = context.target() != null
                                    && player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer sp
                                            ? sp
                                            : null;
                            return org.agmas.noellesroles.game.roles.neutral.doomedsinner.DoomedSinnerPlayerComponent
                                    .revealFate(player, target);
                        }).cooldownSeconds(40).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("doomed_sinner_reboot"),
                        "skill.noellesroles.doomed_sinner.reboot",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) {
                                return false;
                            }
                            return org.agmas.noellesroles.game.roles.neutral.doomedsinner.DoomedSinnerPlayerComponent
                                    .reboot(player);
                        }).cooldownSeconds(75).shifted(true).showOnHud(true).announceToSelf(true).build());

        // 守夜人：庇护（G）——黑灯开始前选定一名玩家；黑灯时静止/禁道具/免死，
        // 目标自己关灯则消耗庇护取消本次黑灯并揭示其身份。
        RoleSkill.register(ModRoles.NIGHTWATCHMAN,
                RoleSkill.skill(SRE.id("nightwatchman_shelter"),
                        "skill.noellesroles.nightwatchman.shelter",
                        org.agmas.noellesroles.role.NightwatchmanRole::useShelter)
                        .cooldownSeconds(org.agmas.noellesroles.role.NightwatchmanRole.SKILL_COOLDOWN_SECONDS)
                        .showOnHud(true).announceToSelf(false).build());

        // 千面人技能「千面伪装」：对准 4 格内的尸体使用，消耗 1 次可用次数并变成其职业与皮肤。
        // 次数与死亡/复活逻辑集中在 ThousandFacesPlayerComponent。
        RoleSkill.register(ModRoles.THOUSAND_FACES,
                RoleSkill.skill(ThousandFacesPlayerComponent.SKILL_ID,
                        "skill.noellesroles.thousand_faces.disguise",
                        context -> ThousandFacesPlayerComponent.useDisguise(context.player()))
                        .cooldownSeconds(60).showOnHud(true).announceToSelf(false).build());

        MieRole.registerSkills();

        RoleSkill.register(ModRoles.LVGUIFEN,
                RoleSkill.skill(SRE.id("lvguifen_giant"), "skill.noellesroles.lvguifen",
                        context -> RoleData.test(GiantRoleData.class, context.player(), GiantRoleData::activate))
                        .cooldownTicks(0).showOnHud(true).build());

        RoleSkill.register(ModRoles.GANGTIEDAN,
                RoleSkill.skill(SRE.id("gangtiedan_armor"), "skill.noellesroles.gangtiedan",
                        context -> RoleData.test(ArmorRoleData.class, context.player(), ArmorRoleData::activate))
                        .cooldownTicks(0).showOnHud(true).build());

        RoleSkill.register(ModRoles.DAGOU,
                RoleSkill.skill(SRE.id("dagou_bark"), "skill.noellesroles.dagou.bark",
                        context -> RoleData.test(DogRoleData.class, context.player(), DogRoleData::bark))
                        .cooldownSeconds(20).announceToSelf(false).showOnHud(true).build(),
                RoleSkill.skill(SRE.id("dagou_pounce"), "skill.noellesroles.dagou.pounce",
                        context -> RoleData.test(DogRoleData.class, context.player(), DogRoleData::pounce))
                        .cooldownSeconds(20).showOnHud(true).build(),
                RoleSkill.skill(SRE.id("dagou_bite"), "skill.noellesroles.dagou.bite",
                        context -> RoleData.test(DogRoleData.class, context.player(), dog -> dog.bite(context.target())))
                        .cooldownSeconds(90).showOnHud(true).build());

        RoleSkill.register(ModRoles.XIAOHUANXIONG,
                RoleSkill.skill(SRE.id("raccoon_report"), "skill.noellesroles.xiaohuanxiong",
                        context -> RaccoonRole.query(context.player()))
                        .cooldownTicks(0).showOnHud(true).announceToSelf(false).build());

        RoleSkill.register(ModRoles.QIYIDAZHUAN,
                RoleSkill.skill(PortalRoleData.SKILL, "skill.noellesroles.qiyidazhuan", PortalRoleData::activate)
                        .cooldownSeconds(75).toggleable(true).showOnHud(true).announceToSelf(false).build());

        RoleSkill.register(ModRoles.ZAPI,
                RoleSkill.skill(SRE.id("zapi_mention"), "skill.noellesroles.zapi.mention", ZapiRole::mention)
                        .cooldownTicks(0).showOnHud(true).build(),
                RoleSkill.skill(SRE.id("zapi_mugs"), "skill.noellesroles.zapi.mugs", ZapiRole::mugs)
                        .cooldownSeconds(120).showOnHud(true).build());

        RoleSkill.register(ModRoles.GUNMUGUNMU,
                RoleSkill.skill(SRE.id("gunmugunmu"), "skill.noellesroles.gunmugunmu",
                        context -> RoleData.test(GunmuRoleData.class, context.player(), GunmuRoleData::cast))
                        .cooldownSeconds(45).showOnHud(true).build());

        RoleSkill.register(ModRoles.ASSASSIN,
                RoleSkill.skill(SRE.id("assassin_silent_step"), "skill.noellesroles.assassin.silent_step",
                        context -> RoleData.test(AssassinRoleData.class, context.player(), AssassinRoleData::toggle))
                        .cooldownTicks(0).showOnHud(true).build());

        // 荡索者·钩爪：G 键发射钩爪把自己拉过去；拉取中按跳跃借绳索惯性上荡（不断绳），再按 G 断开（保留动能甩出）
        RoleSkill.register(ModRoles.RECON_BOT,
                RoleSkill.skill(org.agmas.noellesroles.role_data.killer.ReconBotRoleData.GRAPPLE_SKILL_ID,
                                "skill.noellesroles.recon_bot.grapple",
                                context -> org.agmas.noellesroles.role.killer.ReconBotRole.triggerGrapple(context))
                        // 冷却不在释放时开始：钩爪结束（断绳/到达）后由 ReconBotRoleData 写入 25 秒冷却
                        .cooldownTicks(0).toggleable(true).showOnHud(true).announceToSelf(false).build());

        // 智力障碍患者技能注册：探查周围3.5格内有刀的玩家，5秒后高亮3秒，CD60秒
        RoleSkill.register(ModRoles.ZHIZHANG, RoleSkill.skill(
                SRE.id("zhizhang_detect"),
                "skill.noellesroles.zhizhang.detect",
                context -> {
                    ServerPlayer player = context.player();
                    var comp = org.agmas.noellesroles.component.ModComponents.ZHIZHANG.get(player);
                    if (comp == null) return false;
                    return comp.useSkill();
                }).cooldownSeconds(60).build());

        // 监护人技能注册：花费125金币，解除智力障碍患者的debuff 12秒并给予2秒无敌，CD30秒
        RoleSkill.register(ModRoles.GUARDIAN, RoleSkill.skill(
                SRE.id("guardian_protect"),
                "skill.noellesroles.guardian.protect",
                context -> {
                    ServerPlayer player = context.player();
                    var comp = org.agmas.noellesroles.component.ModComponents.GUARDIAN.get(player);
                    if (comp == null) return false;
                    return comp.useSkill();
                }).cooldownSeconds(30).build());

        // 寻血猎犬技能「众神之眼」：红圈由内向外扩散扫描（半径45格），
        // 被扫到的玩家（含小透明/中立）被寻血猎犬透视5秒，冷却25秒
        RoleSkill.register(ModRoles.BLOODHOUND, RoleSkill.skill(
                        SRE.id("bloodhound_eye_of_gods"),
                        "skill.noellesroles.bloodhound.eye_of_gods",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) return false;
                            var comp = ModComponents.BLOODHOUND.maybeGet(player).orElse(null);
                            return comp != null && comp.startScan();
                        })
                .cooldownSeconds(NoellesRolesConfig.HANDLER.instance().bloodhoundScanCooldownSeconds)
                .showOnHud(true).announceToSelf(true).build());
        RolePassive.register(ModRoles.PHANTOM_MUSICIAN,
                RolePassive.passive(SRE.id("phantom_musician_income"),
                        "passive.noellesroles.phantom_musician.income", 30 * 20, player -> {
                            var gameWorld = SREGameWorldComponent.KEY.get(player.level());
                            if (gameWorld.isRunning() && GameUtils.isPlayerAliveAndSurvival(player)) {
                                SREPlayerShopComponent.KEY.get(player).addToBalance(50);
                            }
                        }));

        // 疫使技能注册：按技能键感染目标玩家
        RoleSkill.register(ModRoles.INFECTED, RoleSkill.skill(
                SRE.id("infected_infect"),
                "skill.noellesroles.infected.infect",
                context -> {
                    ServerPlayer player = context.player();
                    UUID targetUuid = context.target();

                    if (targetUuid == null) {
                        return false;
                    }

                    Player target = player.level().getPlayerByUUID(targetUuid);
                    if (target == null) {
                        return false;
                    }

                    if (!GameUtils.isPlayerAliveAndSurvival(target)) {
                        return false;
                    }

                    InfectedPlayerComponent targetComponent = ModComponents.INFECTED.get(target);
                    if (targetComponent.infectedTicks > 0) {
                        return false;
                    }

                    targetComponent.infect(player);

                    if (NRSounds.INFECTED_INFECT != null) {
                        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                NRSounds.SYRINGE_STAB, SoundSource.MASTER, 0.5f, 0.5f);
                    }
                    return true;
                }).cooldownSeconds(80).build());

        // 鹈鹕技能注册：按技能键吞噬鼠标准星对准的玩家，蹲下按技能键释放最后吞噬的玩家
        RoleSkill.register(ModRoles.PELICAN,
                RoleSkill.skill(SRE.id("pelican_eat"), "skill.noellesroles.pelican.eat", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    PelicanPlayerComponent comp = PelicanPlayerComponent.KEY.get(player);
                    if (comp == null || context.target() == null)
                        return false;
                    Player candidate = player.level().getPlayerByUUID(context.target());
                    if (!(candidate instanceof ServerPlayer target)
                            || !GameUtils.isPlayerAliveAndSurvival(target)
                            || player.distanceToSqr(target) > 2.15D * 2.15D
                            || !player.hasLineOfSight(target)) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.pelican.no_target")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    return comp.tryEat(target);
                    // 不在此处设统一技能冷却：统一技能系统无论 handler 是否成功都会进入冷却
                    // （见 RoleSkill.useUnified），会导致"没吃到人也进CD"。鹈鹕冷却由
                    // PelicanPlayerComponent.eatCooldownUntil 管理，仅在成功吞噬后生效（并由 PelicanHud 显示）。
                }).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("pelican_release"), "skill.noellesroles.pelican.release", context -> {
                    PelicanPlayerComponent comp = PelicanPlayerComponent.KEY.get(context.player());
                    return comp != null && comp.releaseLast();
                }).shifted(true).announceToSelf(false).build());

        // 点穴大师技能：推出并定身准星玩家，进入点穴状态；再次按技能取消点穴（35 秒冷却）
        RoleSkill.register(ModRoles.DIANXUE_MASTER, RoleSkill.skill(
                SRE.id("dianxue_master_press"),
                "skill.noellesroles.dianxue_master.press",
                context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator()) return false;
                    var comp = org.agmas.noellesroles.game.roles.vigilante.dianxue_master.DianxueMasterPlayerComponent.KEY.get(player);
                    if (comp == null) return false;
                    // 已在点穴状态：再次发动技能 = 取消点穴（不结算任何效果，无需目标，toggleable 下不消耗冷却）
                    if (comp.isActive()) {
                        comp.cancelPressing();
                        return true;
                    }
                    if (context.target() == null) return false;
                    if (!(player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer target)) return false;
                    if (target == player || !GameUtils.isPlayerAliveAndSurvival(target)) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.dianxue_master.no_target")
                                .withStyle(ChatFormatting.RED), true);
                        return false;
                    }
                    if (player.distanceToSqr(target) > 36.0D || !player.hasLineOfSight(target)) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.dianxue_master.no_target")
                                .withStyle(ChatFormatting.RED), true);
                        return false;
                    }
                    return comp.startPressing(target);
                }).cooldownSeconds(35).showOnHud(true).announceToSelf(false).toggleable(true).build());


        // 阿蒙技能：
        // - G 键：对准星玩家静默种下时之虫（附身期间也可为其他人种虫）
        // - Shift+G 键：附身期间完成夺舍（变成目标、令其死亡、本体处生成尸体）
        RoleSkill.register(ModRoles.AMON,
                RoleSkill.skill(SRE.id("amon_plant_seed"), "skill.noellesroles.amon.plant_seed", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    var comp = RoleData.getNullable(AmonRoleData.class, player);
                    if (comp == null)
                        return false;
                    // G 键始终执行种时之虫（附身期间不夺舍，夺舍改用 Shift+G）
                    if (!context.skillReady())
                        return false;
                    ServerPlayer target = context.target() == null ? null
                            : (player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer sp ? sp : null);
                    return comp.plantSeed(target);
                }).cooldownSeconds(20).toggleable(true).announceToSelf(false).build(),

                // Shift+G：附身期间完成夺舍
                RoleSkill.skill(SRE.id("amon_usurp"), "skill.noellesroles.amon.usurp", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    var comp = RoleData.getNullable(AmonRoleData.class, player);
                    if (comp == null)
                        return false;
                    if (!comp.isPossessing())
                        return false;
                    return comp.finalizePossession();
                }).shifted(true).announceToSelf(false).build());

        // 幻灵技能：
        // - G 键：附身准星玩家（隐身静步寻找期/冒险宽限期均可；附身杀手/中立即死）
        // - Shift+G 键：附身期间主动脱离（转回隐身+静步冒险模式，进入 8s 寻找）
        // 注：附身期间处于旁观模式，旁观可用技能由角色 setCanUseSkillWhileSpectator(true) 豁免
        RoleSkill.register(ModRoles.HUANYING,
                RoleSkill.skill(SRE.id("huanling_possess"), "skill.noellesroles.huanling.possess", context -> {
                    ServerPlayer player = context.player();
                    var comp = org.agmas.noellesroles.game.roles.innocence.huanling.HuanlingPlayerComponent.KEY
                            .get(player);
                    if (comp == null)
                        return false;
                    ServerPlayer target = context.target() == null ? null
                            : (player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer sp ? sp
                                    : null);
                    return comp.possess(target);
                }).showOnHud(true).announceToSelf(false).build(),

                // Shift+G：主动脱离宿主（8s 宽限，隐身+静步冒险寻找）
                RoleSkill.skill(SRE.id("huanling_detach"), "skill.noellesroles.huanling.detach", context -> {
                    var comp = org.agmas.noellesroles.game.roles.innocence.huanling.HuanlingPlayerComponent.KEY
                            .get(context.player());
                    return comp != null && comp.detach();
                }).shifted(true).showOnHud(true).announceToSelf(false).build());

        // 复仇者技能：复仇心切
        // 复仇激活后按 G 键释放：15秒速度2+无限体力+一层护盾+凶手红色透视，
        // 期间只能击杀凶手；凶手死亡则成功，超时未击杀则自身死亡
        RoleSkill.register(ModRoles.AVENGER,
                RoleSkill.skill(SRE.id("avenger_rush"), "skill.noellesroles.avenger.rush", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    var comp = org.agmas.noellesroles.game.roles.innocence.avenger.AvengerPlayerComponent.KEY
                            .get(player);
                    if (comp == null)
                        return false;
                    if (!context.skillReady())
                        return false;
                    return comp.tryUseRush();
                }).announceToSelf(false).build());

        // 葬仪技能注册：使用当前模式的技能
        RoleSkill.register(ModRoles.MORTICIAN_BODYMAKER, context -> {
            ServerPlayer player = context.player();
            MorticianBodyMakerPlayerComponent morticianComponent = MorticianBodyMakerPlayerComponent.KEY.get(player);
            if (morticianComponent != null) {
                morticianComponent.useAbility();
            }
        });

        // 咒术师技能注册（重做版）：窃取发肤（G）/ 蚀骨之咒（V 切换）/ 领域展开（背包点选）
        org.agmas.noellesroles.game.roles.killer.warlock.WarlockDomainManager.register();
        // 西部牛仔：决斗领域（背包点选对手 → 双方传送进领域 1v1）
        org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager.register();
        RoleSkill.register(ModRoles.WARLOCK,
                RoleSkill.skill(SRE.id("warlock_steal"), "skill.noellesroles.warlock.steal", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    var comp = org.agmas.noellesroles.game.roles.killer.warlock.WarlockPlayerComponent.KEY
                            .maybeGet(player).orElse(null);
                    if (comp == null)
                        return false;
                    ServerPlayer target = context.target() != null
                            && player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer sp ? sp : null;
                    return comp.trySteal(target);
                }).cooldownSeconds(18).showOnHud(true).build(),
                RoleSkill.skill(SRE.id("warlock_curse"), "skill.noellesroles.warlock.curse", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    var comp = org.agmas.noellesroles.game.roles.killer.warlock.WarlockPlayerComponent.KEY
                            .maybeGet(player).orElse(null);
                    if (comp == null)
                        return false;
                    ServerPlayer target = context.target() != null
                            && player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer sp ? sp : null;
                    return comp.tryCurse(target);
                }).cooldownSeconds(45).showOnHud(true).build());
        // 领域展开（技能三）改为在背包 LimitedInventoryScreen 点选已被诅咒且存活的目标触发，
        // 见 WarlockScreenMixin / WarlockDomainWidget / WarlockDomainC2SPacket（冷却记在组件里，60s）。

        // 幻音师技能注册：花费100金币传送到30格外随机一人的身边
        RoleSkill.register(ModRoles.PHANTOM_MUSICIAN, context -> {
            ServerPlayer player = context.player();
            var comp = org.agmas.noellesroles.game.roles.neutral.phantom_musician.PhantomMusicianPlayerComponent.KEY
                    .get(player);
            if (comp == null)
                return;
            comp.useTeleport();
        });

        // 鬼魅技能注册：进入/操作幽影模式
        RoleSkill.register(ModRoles.BETTER_KILLER_GHOST, context -> {
            ServerPlayer player = context.player();
            var comp = ModComponents.BETTER_KILLER_GHOST.get(player);
            if (comp == null) return;
            comp.useAbility();
        });

        // 情报官技能注册：放置监视器
        RoleSkill.register(ModRoles.INTELLIGENCE, context -> {
            ServerPlayer player = context.player();
            var comp = ModComponents.INTELLIGENCE.get(player);
            if (comp == null) return;
            SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(player);
            if (ability.cooldown > 0) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.cooldown", ability.cooldown / 20)
                                .withStyle(ChatFormatting.RED),
                        true);
                return;
            }
            if (!comp.canPlaceMonitor()) {
                player.displayClientMessage(
                        Component.literal("监视器已用完").withStyle(ChatFormatting.RED),
                        true);
                return;
            }
            comp.addMonitor(player.getX(), player.getY(), player.getZ(), player.level().dimension().location());
            ability.cooldown = 60 * 20;
            ability.sync();
            player.displayClientMessage(
                    Component.literal("监视器已放置").withStyle(ChatFormatting.GREEN),
                    true);
        });

        // 海王技能注册：20格外水下玩家施加禁锢效果5秒，冷却60秒
        RoleSkill.register(ModRoles.SEA_KING, RoleSkill.skill(
                SRE.id("sea_king_aoe"),
                "skill.noellesroles.sea_king.aoe",
                context -> {
                    ServerPlayer player = context.player();
                    final double radius = 20.0D;
                    final int duration = 5 * 20;
                    int affected = 0;

                    for (var target : player.serverLevel().getEntitiesOfClass(
                            ServerPlayer.class,
                            player.getBoundingBox().inflate(radius),
                            p -> !p.getUUID().equals(player.getUUID()) && GameUtils.isPlayerAliveAndSurvival(p))) {
                        if (player.distanceToSqr(target) > radius * radius) {
                            continue;
                        }
                        if (!(target.isInWater() || target.isUnderWater())) {
                            continue;
                        }

                        target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, duration, 0, false, true, false));
                        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, duration, 0, false, true, false));
                        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, duration, 0, false, true, false));
                        target.addEffect(new MobEffectInstance(ModEffects.TURN_BANED, duration, 0, false, true, false));
                        affected++;
                    }

                    player.level().playSound(null, player.blockPosition(),
                            SoundEvents.TRIDENT_RETURN, SoundSource.MASTER, 5.0F, 1.0F);

                    if (affected > 0) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.sea_king.skill_used", affected)
                                        .withStyle(ChatFormatting.AQUA),
                                true);
                    } else {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.sea_king.skill_no_target")
                                        .withStyle(ChatFormatting.RED),
                                true);
                    }

                    return true; // 始终进入冷却
                }).cooldownSeconds(60).build());

        // 清洁工技能注册：清除附近5格外掉落物，冷却90秒
        RoleSkill.register(ModRoles.CLEANER, RoleSkill.skill(
                SRE.id("cleaner_cleanup"),
                "skill.noellesroles.cleaner.cleanup",
                context -> {
                    ServerPlayer player = context.player();
                    var items = player.level().getEntitiesOfClass(ItemEntity.class,
                            player.getBoundingBox().inflate(5.0), (p) -> true);
                    int count = 0;
                    for (var it : items) {
                        it.discard();
                        count++;
                    }
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F,
                            1.0F + player.level().random.nextFloat() * 0.1F - 0.05F);
                    player.displayClientMessage(Component.translatable(
                            "message.noellesroles.cleaner.cleanned", count)
                            .withStyle(ChatFormatting.GOLD), true);
                    return true;
                }).cooldownSeconds(90).build());

        // 侦搜者：按次付费窥视，技能键可提前结束。
        RoleSkill.register(ModRoles.ZHENSOUZHE, RoleSkill.skill(
                SRE.id("zhensouzhe_watch"),
                "skill.noellesroles.zhensouzhe.watch",
                org.agmas.noellesroles.game.roles.innocence.zhensouzhe.ZhensouzheHandler::watch)
                .showOnHud(true).announceToSelf(false).build());

        // 布谷鸟技能注册：在脚下放置蛋，冷却20秒
        RoleSkill.register(ModRoles.CUCKOO, RoleSkill.skill(
                SRE.id("cuckoo_place_egg"),
                "skill.noellesroles.cuckoo.place_egg",
                context -> {
                    ServerPlayer player = context.player();
                    if (!(player instanceof ServerPlayer sp))
                        return false;
                    var comp = org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooPlayerComponent.KEY.get(player);
                    if (comp == null)
                        return false;
                    return comp.placeEgg(sp);
                }).cooldownSeconds(20).build());

        // 风精灵：30格内玩家音量降至5%，持续30秒，冷却120秒
        RoleSkill.register(ModRoles.WIND_YAOSE, RoleSkill.skill(
                SRE.id("wind_yaose_volume"),
                "skill.noellesroles.wind_yaose.volume",
                context -> {
                    ServerPlayer player = context.player();
                    for (var p : player.level().players()) {
                        if (p.distanceTo(player) <= 30.0) {
                            PlayerVolumeComponent.KEY.get(p).setVolume(600, 0.05f);
                        }
                    }
                    return true;
                }).cooldownSeconds(120).build());

        // 噪音制造者技能注册：制造噪音，冷却60秒
        RoleSkill.register(ModRoles.NOISEMAKER, RoleSkill.skill(
                SRE.id("noisemaker_ability"),
                "skill.noellesroles.noisemaker.ability",
                context -> {
                    ServerPlayer player = context.player();
                    var comp = ModComponents.NOISEMAKER.get(player);
                    if (comp == null)
                        return false;
                    comp.useAbility(); // 组件内部已管理效果逻辑
                    return true;
                }).cooldownSeconds(60).build());

        // 小透明技能注册：隐身，冷却20秒，消耗150金币
        RoleSkill.register(ModRoles.GHOST, RoleSkill.skill(
                SRE.id("ghost_invisibility"),
                "skill.noellesroles.ghost.invisibility",
                context -> {
                    ServerPlayer player = context.player();
                    var comp = org.agmas.noellesroles.game.roles.innocence.ghost.GhostPlayerComponent.KEY.get(player);
                    if (comp == null)
                        return false;
                    if (!comp.abilityUnlocked) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.ghost.not_unlocked")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    return comp.useAbility();
                }).cooldownSeconds(20).build());

        // 木乃伊技能注册（沙漠地图限定独立中立，5 个技能全部非 shifted，V 键循环）：
        // 技能1「木乃伊的诅咒」：打开背包选人叠层，冷却仅在选中成功后由 C2S 接收端记入（handler 返回 false）
        // 技能2「恐吓」：隐身时 3 格内红色字幕；现身时恶魂音效 + 15 格内缓慢/反胃/黑暗 15s
        // 技能3「现身」：诅咒 3 层玩家环形区或棺材旁标记玩家处传送现身 15s（条件不满足不进 CD）
        // 技能4「领地确认」：平地放置棺材，充能机制限制一局最多放置数量（配置默认 3）
        // 技能5「干枯」：仅完整现身可用，周围玩家口渴值下降 40%（保底剩余 5%）
        var munaiyiConfig = NoellesRolesConfig.HANDLER.instance();
        RoleSkill.register(ModRoles.MUNAIYI_DESERT,
                RoleSkill.skill(
                        org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent.SKILL_CURSE,
                        "skill.noellesroles.munaiyi.curse", context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator())
                                return false;
                            var comp = org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent.KEY
                                    .maybeGet(player).orElse(null);
                            if (comp == null)
                                return false;
                            // 打开背包选人；实际施加与冷却记账在选人 C2S 接收端，此处不消耗冷却/充能
                            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
                                    new org.agmas.noellesroles.packet.MunaiyiOpenInventoryS2CPacket());
                            return false;
                        }).cooldownTicks(munaiyiConfig.munaiyiCurseCooldown * 20).showOnHud(true).build(),
                RoleSkill.skill(
                        org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent.SKILL_SCARE,
                        "skill.noellesroles.munaiyi.scare", context -> {
                            var comp = org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent.KEY
                                    .maybeGet(context.player()).orElse(null);
                            if (comp == null)
                                return false;
                            return comp.scare();
                        }).cooldownTicks(munaiyiConfig.munaiyiScareCooldown * 20).showOnHud(true).build(),
                RoleSkill.skill(
                        org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent.SKILL_REVEAL,
                        "skill.noellesroles.munaiyi.reveal", context -> {
                            var comp = org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent.KEY
                                    .maybeGet(context.player()).orElse(null);
                            if (comp == null)
                                return false;
                            return comp.tryReveal();
                        }).cooldownTicks(munaiyiConfig.munaiyiRevealCooldown * 20).showOnHud(true).build(),
                RoleSkill.skill(
                        org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent.SKILL_TERRITORY,
                        "skill.noellesroles.munaiyi.territory", context -> {
                            var comp = org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent.KEY
                                    .maybeGet(context.player()).orElse(null);
                            if (comp == null)
                                return false;
                            return comp.placeCoffin();
                        }).charges(munaiyiConfig.munaiyiMaxCoffins).showOnHud(true).build(),
                RoleSkill.skill(
                        org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent.SKILL_WITHER,
                        "skill.noellesroles.munaiyi.wither", context -> {
                            var comp = org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent.KEY
                                    .maybeGet(context.player()).orElse(null);
                            if (comp == null)
                                return false;
                            return comp.wither();
                        }).cooldownTicks(munaiyiConfig.munaiyiWitherCooldown * 20).showOnHud(true).build());

        // 秉烛人组件管理可补充的隐身次数，5 是储存上限，不能再限制整局使用次数。
        RoleSkill.register(ModRoles.CANDLE_BEARER, RoleSkill.skill(
                SRE.id("candlebearer_invisibility"),
                "skill.noellesroles.candlebearer.invisibility",
                context -> {
                    ServerPlayer player = context.player();
                    var comp = CandleBearerPlayerComponent.KEY.get(player);
                    if (comp == null)
                        return false;
                    return comp.useAbility();
                }).build());

        // 破魔师技能注册：沉默50格外非杀手玩家，冷却130秒
        RoleSkill.register(ModRoles.SPELLBREAKER, RoleSkill.skill(
                SRE.id("spellbreaker_silence"),
                "skill.noellesroles.spellbreaker.silence",
                context -> {
                    ServerPlayer player = context.player();
                    SpellbreakerPlayerComponent.KEY.get(player).useAbility();
                    return true;
                }).cooldownSeconds(130).build());

        // 侍者技能注册：开启灯光，冷却45秒
        RoleSkill.register(ModRoles.ATTENDANT, RoleSkill.skill(
                SRE.id("attendant_light"),
                "skill.noellesroles.attendant.light",
                context -> {
                    ServerPlayer player = context.player();
                    AttendantHandler.openLight(player);
                    return true;
                }).cooldownSeconds(45).build());

        // 守望者技能注册：切换姿态
        RoleSkill.register(ModRoles.WATCHER, RoleSkill.skill(
                SRE.id("watcher_stance"),
                "skill.noellesroles.watcher.stance",
                context -> {
                    ServerPlayer player = context.player();
                    WatcherPlayerComponent.KEY.get(player).toggleStance();
                    return true;
                }).cooldownSeconds(30).build());

        // 方名美铃技能注册：可切换飘浮效果，冷却60秒
        RoleSkill.register(RedHouseRoles.HOAN_MEIRIN, RoleSkill.skill(
                SRE.id("hoan_meirin_levitation"),
                "skill.hoan_meirin.levitation",
                context -> {
                    ServerPlayer player = context.player();
                    if (player.hasEffect(MobEffects.LEVITATION)) {
                        player.removeEffect(MobEffects.LEVITATION);
                        player.displayClientMessage(
                                Component.translatable("hud.hoan_meirin.ability_stop").withStyle(ChatFormatting.AQUA),
                                true);
                        return true;
                    }
                    if (!context.skillReady())
                        return false;
                    player.addEffect(new MobEffectInstance(MobEffects.LEVITATION,
                            10 * 20, 1, true, false, true));
                    player.displayClientMessage(
                            Component.translatable("hud.hoan_meirin.ability_activated").withStyle(ChatFormatting.GREEN),
                            true);
                    return true;
                }).cooldownSeconds(60).toggleable(true).build());

        // 窃贼技能注册：普通按 G 使用技能，按技能切换键(Y) 切换模式
        RoleSkill.register(ModRoles.THIEF,
                RoleSkill.skill(SRE.id("thief_ability"),
                        "skill.noellesroles.thief.ability",
                        context -> {
                            return ThiefPlayerComponent.KEY.get(context.player()).useAbility();
                        }).build(),
                RoleSkill.skill(SRE.id("thief_toggle_mode"),
                        "skill.noellesroles.thief.toggle_mode",
                        context -> {
                            ThiefPlayerComponent.KEY.get(context.player()).toggleMode();
                            return true;
                        }).shifted(true).announceToSelf(false).showOnHud(false).build());

        // 会计技能注册：普通按 G 使用技能，按技能切换键(Y) 切换模式
        RoleSkill.register(ModRoles.ACCOUNTANT,
                RoleSkill.skill(SRE.id("accountant_ability"),
                        "skill.noellesroles.accountant.ability",
                        context -> {
                            var data = io.wifi.starrailexpress.api.data.RoleData.getNullable(
                                    org.agmas.noellesroles.role_data.innocence.AccountantRoleData.class,
                                    context.player());
                            return data != null && data.useAbility();
                        }).announceToSelf(false).showOnHud(false).build(),
                RoleSkill.skill(SRE.id("accountant_toggle_mode"),
                        "skill.noellesroles.accountant.toggle_mode",
                        context -> {
                            var data = io.wifi.starrailexpress.api.data.RoleData.getNullable(
                                    org.agmas.noellesroles.role_data.innocence.AccountantRoleData.class,
                                    context.player());
                            if (data != null) {
                                data.toggleMode();
                            }
                            return true;
                        }).shifted(true).announceToSelf(false).build());

        // 炼金术师技能注册：普通按 G 调制药剂，蹲下+ G 切换药剂
        RoleSkill.register(ModRoles.ALCHEMIST,
                RoleSkill.skill(SRE.id("alchemist_craft"),
                        "skill.noellesroles.alchemist.craft",
                        context -> {
                            AlchemistPlayerComponent.KEY.get(context.player()).craftPotion();
                            return true;
                        }).build(),
                RoleSkill.skill(SRE.id("alchemist_switch_potion"),
                        "skill.noellesroles.alchemist.switch_potion",
                        context -> {
                            AlchemistPlayerComponent.KEY.get(context.player()).switchPotion();
                            return true;
                        }).shifted(true).announceToSelf(false).showOnHud(false).build());

        // 女巫技能注册：普通按 G 炼制药水，蹲下+ G 切换药水
        RoleSkill.register(ModRoles.WITCH,
                RoleSkill.skill(SRE.id("witch_craft"),
                        "skill.noellesroles.witch.craft",
                        context -> {
                            org.agmas.noellesroles.game.roles.neutral.witch.WitchPlayerComponent.KEY.get(context.player()).craftPotion();
                            return true;
                        }).build(),
                RoleSkill.skill(SRE.id("witch_switch_potion"),
                        "skill.noellesroles.witch.switch_potion",
                        context -> {
                            org.agmas.noellesroles.game.roles.neutral.witch.WitchPlayerComponent.KEY.get(context.player()).switchPotion();
                            return true;
                        }).shifted(true).announceToSelf(false).showOnHud(false).build());

        // ==================== 建筑师技能注册：普通按 G 使用技能，按技能切换键(Y) 切换模式 ====================
        RoleSkill.register(ModRoles.BUILDER,
                RoleSkill.skill(SRE.id("builder_ability"),
                        "skill.noellesroles.builder.ability",
                        context -> {
                            var comp = org.agmas.noellesroles.component.ModComponents.BUILDER.get(context.player());
                            if (comp.isBuildMode()) {
                                return comp.useBuildAbility();
                            } else {
                                return comp.useDemolishAbility();
                            }
                        }).build(),
                RoleSkill.skill(SRE.id("builder_toggle_mode"),
                        "skill.noellesroles.builder.toggle_mode",
                        context -> {
                            org.agmas.noellesroles.component.ModComponents.BUILDER.get(context.player()).switchMode();
                            return true;
                        }).shifted(true).announceToSelf(false).showOnHud(false).build());

        // ==================== 厨师技能注册：按 G 在脚底放盘子，按技能切换键切换盘子类型 ====================
        // RKD 的 RoleSkill.Definition 没有 modeSwitch 字段，模式切换技能与建筑师/管家一致用 shifted(true)，
        // 由客户端 V 键（nextAbilityBind）在只有一个可选技能时触发 shifted 变体。
        RoleSkill.register(ModRoles.CHEF,
                RoleSkill.skill(SRE.id("chef_place_tray"),
                        "skill.noellesroles.chef.place_tray",
                        context -> org.agmas.noellesroles.game.roles.neutral.chef.ChefRole.useTrayAbility(context))
                        .charges(2).cooldownSeconds(30).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("chef_switch_tray_mode"),
                        "skill.noellesroles.chef.switch_tray_mode",
                        context -> org.agmas.noellesroles.game.roles.neutral.chef.ChefRole.switchTrayMode(context))
                        .shifted(true).announceToSelf(false).showOnHud(false).build());

        // ==================== 管家技能注册：普通按 G 放置家具，按 Shift+G 切换家具类型 ====================
        RoleSkill.register(ModRoles.HOUSEKEEPER,
                RoleSkill.skill(SRE.id("housekeeper_ability"),
                        "skill.noellesroles.housekeeper.ability",
                        context -> {
                            var comp = org.agmas.noellesroles.component.ModComponents.HOUSEKEEPER.get(context.player());
                            return comp.placeFurniture();
                        }).build(),
                RoleSkill.skill(SRE.id("housekeeper_cycle_type"),
                        "skill.noellesroles.housekeeper.cycle_type",
                        context -> {
                            org.agmas.noellesroles.component.ModComponents.HOUSEKEEPER.get(context.player()).cycleType();
                            return true;
                        }).shifted(true).announceToSelf(false).showOnHud(false).build());

        // ==================== 引路人技能注册：按 G 放置照明灯 ====================
        RoleSkill.register(ModRoles.PATHFINDER,
                RoleSkill.skill(SRE.id("pathfinder_place_light"),
                        "skill.noellesroles.pathfinder.place_light",
                        context -> {
                            var comp = org.agmas.noellesroles.component.ModComponents.PATHFINDER.get(context.player());
                            return comp.placeLight();
                        }).cooldownSeconds(3).showOnHud(true).announceToSelf(true).build());

        // ==================== 经纪人技能注册：按 G 对准明星/歌手签约 ====================
        RoleSkill.register(ModRoles.JINGJIREN_WOW,
                RoleSkill.skill(SRE.id("jingjiren_wow_sign"),
                        "skill.noellesroles.jingjiren_wow.sign",
                        context -> {
                            ServerPlayer player = context.player();
                            if (context.target() == null)
                                return false;
                            if (!(player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer target))
                                return false;
                            var comp = org.agmas.noellesroles.component.ModComponents.JINGJIREN_WOW.get(player);
                            return comp.trySign(player, target);
                        }).cooldownSeconds(3).showOnHud(true).build());

        // ==================== 维修工技能注册：按 G 维护灯光 ====================
        RoleSkill.register(ModRoles.WEIXIUGONG,
                RoleSkill.skill(SRE.id("weixiugong_maintain_light"),
                        "skill.noellesroles.weixiugong.maintain_light",
                        context -> {
                            var comp = org.agmas.noellesroles.component.ModComponents.WEIXIUGONG.get(context.player());
                            return comp.maintainLight();
                        }).showOnHud(true).announceToSelf(true).build());

        // ==================== 信徒技能注册：祷告，随机效果，花费125金币，CD90s ====================
        RoleSkill.register(ModRoles.BELIEVER,
                RoleSkill.skill(SRE.id("believer_pray"),
                        "skill.noellesroles.believer.pray",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) return false;

                            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                            if (shop.balance < 125) {
                                player.displayClientMessage(
                                        Component.translatable("hud.noellesroles.believer.not_enough_money")
                                                .withStyle(ChatFormatting.RED), true);
                                return false;
                            }
                            shop.addToBalance(-125);

                            int roll = player.level().random.nextInt(7);
                            String effectKey;

                            switch (roll) {
                                case 0:
                                    effectKey = "hud.noellesroles.believer.effect.none";
                                    break;
                                case 1: {
                                    effectKey = "hud.noellesroles.believer.effect.blackout";
                                    io.wifi.starrailexpress.cca.SREWorldBlackoutComponent blackout =
                                            io.wifi.starrailexpress.cca.SREWorldBlackoutComponent.KEY.get(player.level());
                                    blackout.blackOutRemainingTicks = Math.max(0, blackout.blackOutRemainingTicks - 7 * 20);
                                    break;
                                }
                                case 2: {
                                    effectKey = "hud.noellesroles.believer.effect.night_vision";
                                    player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 25 * 20, 0, false, false, true));
                                    break;
                                }
                                case 3: {
                                    effectKey = "hud.noellesroles.believer.effect.shield";
                                    io.wifi.starrailexpress.cca.SREArmorPlayerComponent armor =
                                            io.wifi.starrailexpress.cca.SREArmorPlayerComponent.KEY.get(player);
                                    armor.giveArmor();
                                    player.getServer().tell(new net.minecraft.server.TickTask(
                                            player.getServer().getTickCount() + 30 * 20,
                                            () -> {
                                                if (GameUtils.isPlayerAliveAndSurvival(player)) {
                                                    armor.removeArmor();
                                                }
                                            }));
                                    break;
                                }
                                case 4: {
                                    effectKey = "hud.noellesroles.believer.effect.blizzard";
                                    org.agmas.noellesroles.scene.BlizzardManager.delayNextBlizzard(45 * 20);
                                    break;
                                }
                                case 5: {
                                    effectKey = "hud.noellesroles.believer.effect.speed";
                                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 45 * 20, 0, false, false, true));
                                    break;
                                }
                                case 6: {
                                    effectKey = "hud.noellesroles.believer.effect.glowing";
                                    for (Player p : player.level().players()) {
                                        if (p instanceof ServerPlayer sp && GameUtils.isPlayerAliveAndSurvival(sp)) {
                                            sp.addEffect(new MobEffectInstance(MobEffects.GLOWING, 3 * 20, 0, false, false, true));
                                        }
                                    }
                                    break;
                                }
                                default:
                                    effectKey = "hud.noellesroles.believer.effect.none";
                            }

                            player.displayClientMessage(
                                    Component.translatable("hud.noellesroles.believer.pray_complete")
                                            .append(Component.translatable(effectKey))
                                            .withStyle(ChatFormatting.GOLD), true);
                            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                                    SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.0f, 1.0f);
                            return true;
                        }).cooldownSeconds(90).showOnHud(true).announceToSelf(true).build());

        // ==================== 葬仪技能注册：普通按 G 使用技能，按技能切换键(Y) 切换模式 ====================
        RoleSkill.register(ModRoles.MORTICIAN_BODYMAKER,
                RoleSkill.skill(SRE.id("mortician_bodymaker_ability"),
                        "skill.noellesroles.mortician_bodymaker.ability",
                        context -> {
                            return MorticianBodyMakerPlayerComponent.KEY.get(context.player()).useAbility();
                        }).build(),
                RoleSkill.skill(SRE.id("mortician_bodymaker_toggle_mode"),
                        "skill.noellesroles.mortician_bodymaker.toggle_mode",
                        context -> {
                            MorticianBodyMakerPlayerComponent.KEY.get(context.player()).toggleMode();
                            return true;
                        }).shifted(true).announceToSelf(false).showOnHud(false).build());

        // ==================== 验尸官技能注册：搬尸（参照葬仪曳柩，10秒自动落下，90秒冷却） ====================
        RoleSkill.register(ModRoles.CORONER,
                RoleSkill.skill(SRE.id("coroner_carry_body"),
                        "skill.noellesroles.coroner.carry_body",
                        context -> {
                            return CoronerPlayerComponent.KEY.get(context.player()).useAbility();
                        }).build());

        // ==================== 设陷者技能注册：普通按 G 使用技能，按技能切换键(Y) 切换陷阱类型 ====================
        RoleSkill.register(ModRoles.TRAPPER,
                RoleSkill.skill(SRE.id("trapper_ability"),
                        "skill.noellesroles.trapper.ability",
                        context -> {
                            var data = io.wifi.starrailexpress.api.data.RoleData.getNullable(
                                    org.agmas.noellesroles.role_data.killer.TrapperRoleData.class, context.player());
                            return data != null && data.tryPlaceTrap();
                        }).build(),
                RoleSkill.skill(SRE.id("trapper_toggle_mode"),
                        "skill.noellesroles.trapper.toggle_mode",
                        context -> {
                            var data = io.wifi.starrailexpress.api.data.RoleData.getNullable(
                                    org.agmas.noellesroles.role_data.killer.TrapperRoleData.class, context.player());
                            if (data != null) {
                                data.switchTrapType();
                            }
                            return true;
                        }).shifted(true).announceToSelf(false).showOnHud(false).build());

        // ==================== 模仿者技能注册：普通按 G 使用技能，按技能切换键(Y) 切换槽位 ====================
        RoleSkill.register(ModRoles.IMITATOR,
                RoleSkill.skill(SRE.id("imitator_ability"),
                        "skill.noellesroles.imitator.ability",
                        context -> {
                            var comp = org.agmas.noellesroles.component.ModComponents.IMITATOR.get(context.player());
                            if (context.target() != null) {
                                comp.tryCopyAbility(context.player(), context.target());
                            } else {
                                comp.useActiveAbility(context.player(), null);
                            }
                            return true;
                        }).build(),
                RoleSkill.skill(SRE.id("imitator_toggle_slot"),
                        "skill.noellesroles.imitator.toggle_slot",
                        context -> {
                            org.agmas.noellesroles.component.ModComponents.IMITATOR.get(context.player()).switchSlot();
                            return true;
                        }).shifted(true).announceToSelf(false).showOnHud(false).build());

        // ==================== JiaLe 杀手：G 释放当前效仿能力，Shift+G 选择/切换 ====================
        RoleSkill.register(ModRoles.JIALE_KILLER,
                RoleSkill.skill(SRE.id("jiale_ability"),
                        "skill.noellesroles.jiale_killer.ability",
                        context -> {
                            var data = org.agmas.noellesroles.game.roles.killer.jialekiller.JiaLeKillerRoleData
                                    .of(context.player());
                            return data != null && data.useActive(context.player());
                        }).noCastCCA(true).showOnHud(false).build(),
                RoleSkill.skill(SRE.id("jiale_manage"),
                        "skill.noellesroles.jiale_killer.manage",
                        context -> {
                            var data = org.agmas.noellesroles.game.roles.killer.jialekiller.JiaLeKillerRoleData
                                    .of(context.player());
                            if (data != null) {
                                data.manage(context.player());
                            }
                            return true;
                        }).shifted(true).noCastCCA(true).announceToSelf(false).showOnHud(false).build());

        // 幽灵技能注册：可切换隐身效果
        RoleSkill.register(ModRoles.PHANTOM, RoleSkill.skill(
                SRE.id("phantom_invisibility"),
                "skill.noellesroles.phantom.invisibility",
                context -> {
                    ServerPlayer player = context.player();
                    // 疯魔（幽灵幻影）期间强制隐身，禁用技能切换避免冲突
                    if (org.agmas.noellesroles.game.roles.killer.phantom.PhantomFrenzyPlayerComponent.isInFrenzy(player)) {
                        return false;
                    }
                    if (context.skillReady()) {
                        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,
                                NoellesRolesConfig.HANDLER.instance().phantomInvisibilityDuration * 20,
                                0, true, false, true));
                        return true;
                    } else {
                        var effect = player.getEffect(MobEffects.INVISIBILITY);
                        if (effect != null && effect.getDuration() > 0) {
                            player.removeEffect(MobEffects.INVISIBILITY);
                            player.displayClientMessage(
                                    Component.translatable("tip.phantom.exited").withStyle(ChatFormatting.YELLOW),
                                    true);
                            return true;
                        }
                        return false;
                    }
                }).cooldownSeconds(NoellesRolesConfig.instance().phantomInvisibilityCooldown).toggleable(true).build());

        // 指挥官技能注册：切换杀手/普通广播频道
        RoleSkill.register(ModRoles.COMMANDER, RoleSkill.skill(
                SRE.id("commander_switch_channel"),
                "skill.noellesroles.commander.switch_channel",
                context -> {
                    CommanderHandler.tryActiveAbility(context.player());
                    return true;
                }).build());

        // 炸弹人技能注册：购买炸弹
        RoleSkill.register(ModRoles.BOMBER, RoleSkill.skill(
                SRE.id("bomber_buy_bomb"),
                "skill.noellesroles.bomber.buy_bomb",
                context -> {
                    ModComponents.BOMBER.get(context.player()).buyBomb();
                    return true;
                }).build());

        // 仇杀客技能注册：切换效果开关
        RoleSkill.register(ModRoles.BLOOD_FEUDIST, RoleSkill.skill(
                SRE.id("blood_feudist_toggle"),
                "skill.noellesroles.blood_feudist.toggle",
                context -> {
                    ModComponents.BLOOD_FEUDIST.get(context.player()).toggleEffects();
                    return true;
                }).toggleable(true).build());

        // 操纵师技能注册：切换凝视模式
        RoleSkill.register(ModRoles.MANIPULATOR, RoleSkill.skill(
                SRE.id("manipulator_toggle_gaze"),
                "skill.noellesroles.manipulator.toggle_gaze",
                context -> {
                    boolean active = ManipulatorPlayerComponent.KEY.get(context.player()).toggleGazeMode();
                    context.player().displayClientMessage(
                            Component.translatable(active
                                    ? "message.noellesroles.manipulator.gaze_on"
                                    : "message.noellesroles.manipulator.gaze_off")
                                    .withStyle(active ? ChatFormatting.GREEN : ChatFormatting.RED),
                            true);
                    return true;
                }).toggleable(true).build());

        // 钟表匠技能注册：削减他人回合时间
        RoleSkill.register(ModRoles.CLOCKMAKER, RoleSkill.skill(
                SRE.id("clockmaker_use_skill"),
                "skill.noellesroles.clockmaker.use_skill",
                context -> {
                    RoleData.getOptional(ClockmakerRoleData.class, context.player())
                            .ifPresent(ClockmakerRoleData::useSkill);
                    return true;
                }).build());

        // 神父技能注册：打开「天堂制造」咏诵界面（无冷却，可在转职阶段反复打开）
        RoleSkill.register(ModRoles.PRIEST, RoleSkill.skill(
                SRE.id("priest_open_chant"),
                "skill.noellesroles.priest.open_chant",
                context -> org.agmas.noellesroles.game.roles.neutral.priest.PriestRole
                        .openChant(context.player())
        ).showOnHud(true).cooldownTicks(0).build());

        // 机动者技能注册：超载（体力上限翻倍 + 速度 I，击杀可延长）；滑铲是被动，不走技能键
        RoleSkill.register(ModRoles.JIDONGZHE, RoleSkill.skill(
                org.agmas.noellesroles.game.roles.innocence.jidongzhe.JidongzheRole.SKILL_ID,
                "skill.noellesroles.jidongzhe.overload",
                context -> org.agmas.noellesroles.game.roles.innocence.jidongzhe.JidongzheRole
                        .startOverload(context.player())
        ).showOnHud(true)
                .cooldownSeconds(org.agmas.noellesroles.game.roles.innocence.jidongzhe.JidongzheRole.OVERLOAD_COOLDOWN_SECONDS)
                .build());

        // 超级亡命徒技能注册：使用技能，蹲下+ G 为特殊模式
        RoleSkill.register(SpecialGameModeRoles.SUPER_LOOSE_END,
                RoleSkill.skill(SRE.id("super_loose_end_ability"),
                        "skill.noellesroles.super_loose_end.ability",
                        context -> {
                            RoleData.getOptional(SuperLooseEndRoleData.class, context.player()).ifPresent(d -> d.useAbility(false));
                            return true;
                        }).build(),
                RoleSkill.skill(SRE.id("super_loose_end_shift"),
                        "skill.noellesroles.super_loose_end.shift",
                        context -> {
                            RoleData.getOptional(SuperLooseEndRoleData.class, context.player()).ifPresent(d -> d.useAbility(true));
                            return true;
                        }).shifted(true).build());

        // 两个固定技能：普通技能键抽取诡物，潜行技能键展开里世界，物品右键自行施法。
        RoleSkill.register(ModRoles.MA_CHEN_XU,
                RoleSkill.skill(SRE.id("sack_ghost_draw"), "skill.noellesroles.sack.draw", context -> {
                    var data = RoleData.getNullable(MaChenXuRoleData.class, context.player());
                    return data != null && data.drawArt();
                }).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("sack_ghost_realm"), "skill.noellesroles.sack.realm", context -> {
                    var data = RoleData.getNullable(MaChenXuRoleData.class, context.player());
                    return data != null && (data.otherworldActive ? data.drawArt() : data.usePrayerRain());
                }).shifted(true).announceToSelf(false).build());

        RoleSkill.register(ModRoles.WRAITH_ASSASSIN,
                RoleSkill.skill(SRE.id("wraith_assault"), "skill.noellesroles.wraith_assassin.assault",
                        context -> WraithAssassinPlayerComponent.KEY.get(context.player()).useAssault(context.player()))
                        .cooldownSeconds(4).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("wraith_wail"), "skill.noellesroles.wraith_assassin.wail",
                        context -> WraithAssassinPlayerComponent.KEY.get(context.player()).useWail(context.player()))
                        .cooldownSeconds(50).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("wraith_manifest"), "skill.noellesroles.wraith_assassin.manifest",
                        context -> WraithAssassinPlayerComponent.KEY.get(context.player())
                                .useManifest(context.player()))
                        .cooldownSeconds(110).showOnHud(true).announceToSelf(false).build());

        RoleSkill.register(ModRoles.SALTED_FISH,
                RoleSkill.skill(SaltedFishPlayerComponent.SKILL_ID, "skill.noellesroles.salted_fish.sunbathe",
                        context -> SaltedFishPlayerComponent.KEY.get(context.player()).useSkill(context.player()))
                        // 冷却与组件内的 COOLDOWN_TICKS 对齐；toggleable 让「躺着时按技能键主动站起」
                        // 在冷却期间也能触发（否则起身那一刻就被冷却挡住，站不起来）
                        .cooldownTicks(SaltedFishPlayerComponent.COOLDOWN_TICKS)
                        .toggleable(true).showOnHud(true).announceToSelf(false).build());

        // 摸头爱好者：技能键开关「摸头模式」。
        RoleSkill.register(ModRoles.HEADPAT_LOVER,
                RoleSkill.skill(SRE.id("headpat_lover_toggle"),
                                "skill.noellesroles.headpat_lover.toggle",
                                context -> {
                                    var player = context.player();
                                    var data = io.wifi.starrailexpress.api.data.RoleData
                                            .getNullable(org.agmas.noellesroles.role_data.innocence.HeadpatLoverRoleData.class,
                                                    player);
                                    if (data == null) {
                                        return false;
                                    }
                                    data.patMode = !data.patMode;
                                    data.syncToggle();
                                    player.displayClientMessage(
                                            net.minecraft.network.chat.Component
                                                    .translatable(data.patMode
                                                            ? "message.noellesroles.headpat_lover.on"
                                                            : "message.noellesroles.headpat_lover.off")
                                                    .withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE),
                                            true);
                                    return true;
                                })
                        .toggleable(true).showOnHud(true).announceToSelf(false).build());

        // 纸片人技能注册：弦化 —— 变为纸片人（模型与判定箱压扁）30秒，
        // 获得缓降与跳跃提升 II，可自由切换视角，冷却 120 秒
        RoleSkill.register(ModRoles.KALABIQIUMIAO,
                RoleSkill.skill(KalabiqiumiaoPlayerComponent.SKILL_ID, "skill.noellesroles.kalabiqiumiao.stringify",
                        context -> KalabiqiumiaoPlayerComponent.KEY.get(context.player()).useSkill(context.player()))
                        .cooldownSeconds(KalabiqiumiaoPlayerComponent.COOLDOWN_TICKS / 20)
                        .showOnHud(true).announceToSelf(false).build());

        // 寻鬼人技能注册：寻鬼 —— 花费 125 金币，在 8 秒内以 actionbar 罗盘样式指明布袋鬼方位，冷却 90 秒。
        // 金币/目标校验失败时返回 false，不消耗冷却也不扣钱。
        RoleSkill.register(ModRoles.XUNGUIREN,
                RoleSkill.skill(org.agmas.noellesroles.game.roles.innocence.xunguiren.XunguirenPlayerComponent.SKILL_ID,
                        "skill.noellesroles.xunguiren.track",
                        context -> org.agmas.noellesroles.game.roles.innocence.xunguiren.XunguirenPlayerComponent.KEY
                                .get(context.player()).useSkill(context.player()))
                        .cooldownSeconds(90).showOnHud(true).announceToSelf(false).build());

        // 躲藏专家技能注册：变身躲藏 —— 免费变身为准星对准的方块，
        // 持续/冷却与咸鱼「晒太阳」一致（80 秒 / 40 秒，见 NoellesRolesConfig）；
        // 变身期间隐身且无法使用任何道具，
        // toggleable 支持冷却中再按技能键主动退出（退出不会重置冷却）。
        // 注册普通 + 蹲下双定义：统一技能系统会按蹲下状态过滤技能定义，
        // 躲藏玩法中玩家常处于蹲下状态，双定义保证蹲下时也能正常释放/退出；
        // 两个定义冷却状态各自独立，释放成功后手动同步另一侧冷却。
        int duomaomaoHideCooldown = NoellesRolesConfig.HANDLER.instance().duomaomaoMeimeiHideCooldownSeconds;
        RoleSkill.register(ModRoles.DUOMAOMAO_MEIMEIHIDE,
                RoleSkill.skill(
                        org.agmas.noellesroles.game.roles.innocence.duomaomao_meimeihide.DuomaomaoMeimeiHidePlayerComponent.SKILL_ID,
                        "skill.noellesroles.duomaomao_meimeihide.transform",
                        context -> {
                            var comp = org.agmas.noellesroles.game.roles.innocence.duomaomao_meimeihide.DuomaomaoMeimeiHidePlayerComponent.KEY
                                    .get(context.player());
                            boolean used = comp.useSkill(context.player(), context.skillReady());
                            if (used) {
                                syncDuomaomaoHideCooldown(context.player(), duomaomaoHideCooldown);
                            }
                            return used;
                        })
                        .cooldownSeconds(duomaomaoHideCooldown)
                        .toggleable(true).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(
                        org.agmas.noellesroles.game.roles.innocence.duomaomao_meimeihide.DuomaomaoMeimeiHidePlayerComponent.SKILL_ID_SHIFTED,
                        "skill.noellesroles.duomaomao_meimeihide.transform",
                        context -> {
                            var comp = org.agmas.noellesroles.game.roles.innocence.duomaomao_meimeihide.DuomaomaoMeimeiHidePlayerComponent.KEY
                                    .get(context.player());
                            // 变身中：直接退出（不重置冷却）；保护期内的重复触发会被忽略
                            if (comp.isHiding()) {
                                comp.tryExit();
                                return false;
                            }
                            // 蹲下变体以主技能冷却状态为准，避免绕过冷却重复变身
                            var ability = io.wifi.starrailexpress.cca.SREAbilityPlayerComponent.KEY.get(context.player());
                            boolean primaryReady = ability.getSkillState(
                                    org.agmas.noellesroles.game.roles.innocence.duomaomao_meimeihide.DuomaomaoMeimeiHidePlayerComponent.SKILL_ID)
                                    .cooldown <= 0;
                            boolean used = comp.useSkill(context.player(), primaryReady && context.skillReady());
                            if (used) {
                                syncDuomaomaoHideCooldown(context.player(), duomaomaoHideCooldown);
                            }
                            return used;
                        })
                        .cooldownSeconds(duomaomaoHideCooldown)
                        .shifted(true).toggleable(true).announceToSelf(false).build());

        // 出题人不适用于统一的技能注册：其需要不同的触发方式但这个api不兼容。
        // 年兽技能注册：发送红包给目标玩家（客户端选目标）
        RoleSkill.register(ModRoles.NIAN_SHOU, RoleSkill.skill(
                SRE.id("nian_shou_red_packet"),
                "skill.noellesroles.nian_shou.red_packet",
                context -> {
                    ServerPlayer player = context.player();
                    UUID targetUuid = context.target();
                    if (targetUuid == null) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.nianshou.no_target")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    Player target = player.level().getPlayerByUUID(targetUuid);
                    if (!(target instanceof ServerPlayer targetPlayer))
                        return false;
                    NianShouPlayerComponent comp = NianShouPlayerComponent.KEY.get(player);
                    if (comp.getRedPacketCount() <= 0) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.nianshou.no_red_packet")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    comp.useRedPacket();
                    ConfigWorldComponent configWorld = ConfigWorldComponent.KEY.get(targetPlayer.level());
                    configWorld.addRedPacketTimer(targetPlayer.getUUID());
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.nianshou.red_packet_sent", target.getName())
                                    .withStyle(ChatFormatting.GOLD),
                            true);
                    return true;
                }).build());

        // 幸运使者技能注册：保护目标玩家，冷却120秒，消耗200金币
        RoleSkill.register(ModRoles.FORTUNETELLER, RoleSkill.skill(
                SRE.id("fortuneteller_protect"),
                "skill.noellesroles.fortuneteller.protect",
                context -> {
                    ServerPlayer player = context.player();
                    UUID targetUuid = context.target();
                    if (targetUuid == null)
                        return false;
                    Player target = player.level().getPlayerByUUID(targetUuid);
                    if (target == null)
                        return false;
                    SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                    if (shop.balance < 200) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.insufficient_funds")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    shop.addToBalance(-200);
                    FortunetellerPlayerComponent.KEY.get(player).protectPlayer(target);
                    return true;
                }).cooldownSeconds(120).build());

        // 十六夜咲夜技能注册：时间停止5秒，冷却240秒
        RoleSkill.register(RedHouseRoles.MAID_SAKUYA, RoleSkill.skill(
                SRE.id("maid_sakuya_timestop"),
                "skill.maid_sakuya.timestop",
                context -> {
                    ServerPlayer player = context.player();
                    if (player.getCooldowns().isOnCooldown(Items.CLOCK))
                        return false;
                    return TimeStopEffect.tryTriggerStart(player, 20 * 5,
                            Component.translatable("title.maid_sakuya.timestopper")
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                }).cooldownSeconds(240).build());

        // JOJO技能注册：时间停止3秒，冷却240秒
        RoleSkill.register(ModRoles.JOJO, RoleSkill.skill(
                SRE.id("jojo_timestop"),
                "skill.noellesroles.jojo.timestop",
                context -> {
                    ServerPlayer player = context.player();
                    if (player.getCooldowns().isOnCooldown(Items.CLOCK))
                        return false;
                    return TimeStopEffect.tryTriggerStart(player, 20 * 5,
                            Component.translatable("hud.noellesroles.jojo.the_world")
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                }).cooldownSeconds(240).build());

        // DIO技能注册：时间停止，委托组件
        RoleSkill.register(ModRoles.DIO, RoleSkill.skill(
                SRE.id("dio_timestop"),
                "skill.noellesroles.dio.timestop",
                context -> {
                    RoleData.getOptional(DIORoleData.class, context.player()).ifPresent(DIORoleData::tryActivateTimeStop);
                    return true;
                }).build());

        // 滞时鬼技能注册：锚定当前状态，延迟后沿原路平滑回溯（详见 DelayerRoleData）
        RoleSkill.register(ModRoles.DELAYER,
                RoleSkill.skill(SRE.id("delayer_anchor"), "skill.noellesroles.delayer.anchor", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(player))
                        return false;
                    var delayer = RoleData.getNullable(DelayerRoleData.class, player);
                    if (delayer == null || delayer.isAnchored())
                        return false;
                    SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                    int cost = 75;
                    if (shop.balance < cost) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.delayer.no_money", cost)
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    shop.balance -= cost;
                    shop.sync();
                    delayer.anchor();
                    return true;
                }).cooldownSeconds(120).showOnHud(true).build());

        // 武术家技能注册：心流状态，10s持续，冷却60s
        RoleSkill.register(ModRoles.WUSHUJIA, RoleSkill.skill(
                SRE.id("wushujia_flow"),
                "skill.noellesroles.wushujia.flow",
                context -> {
                    var comp = ModComponents.WUSHUJIA.get(context.player());
                    return comp.activateFlow();
                }).cooldownSeconds(60).build());

        // 暗影技能注册：暗影步（隐身+自动位移+粒子）
        // 次数和回转冷却由 GhostofanyingPlayerComponent 内部管理
        RoleSkill.register(ModRoles.GHOSTOFANYING, RoleSkill.skill(
                SRE.id("ghostofanying_shadow_step"),
                "skill.noellesroles.ghostofanying.shadow_step",
                context -> {
                    ServerPlayer player = context.player();
                    var comp = ModComponents.GHOSTOFANYING.get(player);
                    if (comp == null) return false;
                    return comp.useShadowStep();
                }).toggleable(true).announceToSelf(false).showOnHud(true).build());

        // 特工技能注册：潜行模式（10秒速度I+消脚步+反透视），冷却90秒
        RoleSkill.register(ModRoles.TEGONG, RoleSkill.skill(
                SRE.id("tegong_stealth"),
                "skill.noellesroles.tegong.stealth",
                context -> {
                    var comp = ModComponents.TEGONG.get(context.player());
                    return comp.activateSkill();
                }).cooldownSeconds(90).announceToSelf(true).showOnHud(true).build());

        // 净化者技能注册：花费75金币清空准心对准的玩家身上所有效果，射程6格，冷却30秒
        RoleSkill.register(ModRoles.JINGHUAZHE, RoleSkill.skill(
                SRE.id("jinghuazhe_purify"),
                "skill.noellesroles.jinghuazhe.purify",
                context -> {
                    ServerPlayer player = context.player();
                    if (GameUtils.isPlayerEliminated(player)) return false;
                    UUID targetUuid = context.target();
                    if (targetUuid == null) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.jinghuazhe.no_target")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    Player target = player.level().getPlayerByUUID(targetUuid);
                    if (target == null || !GameUtils.isPlayerAliveAndSurvival(target)) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.jinghuazhe.no_target")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    double distance = player.distanceTo(target);
                    if (distance > 6.0) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.jinghuazhe.too_far")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                    if (shop.balance < 75) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.insufficient_funds")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    shop.addToBalance(-150);
                    target.removeAllEffects();
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.jinghuazhe.purified", target.getName().getString())
                                    .withStyle(ChatFormatting.AQUA),
                            true);
                    target.displayClientMessage(
                            Component.translatable("message.noellesroles.jinghuazhe.been_purified")
                                    .withStyle(ChatFormatting.AQUA),
                            true);
                    player.level().playSound(null, player.blockPosition(),
                            SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.5F);
                    return true;
                }).cooldownSeconds(5).build());

        // 时空旅者技能注册：花费125金币在原地放置传送门
        RoleSkill.register(ModRoles.RUIKE, RoleSkill.skill(
                SRE.id("ruike_place_portal"),
                "skill.noellesroles.ruike.place_portal",
                context -> {
                    ServerPlayer player = context.player();
                    if (GameUtils.isPlayerEliminated(player)) return false;

                    // 检查金币
                    SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                    if (shop.balance < 125) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.insufficient_funds")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }

                    // 获取组件
                    var comp = ModComponents.RUIKE.get(player);
                    if (comp == null) return false;

                    // 如果已有2个传送门，销毁最早放置的
                    if (comp.getPortalCount() >= 2) {
                        UUID oldestUuid = comp.portalUuids.get(0);
                        var oldestEntity = player.serverLevel().getEntity(oldestUuid);
                        if (oldestEntity instanceof org.agmas.noellesroles.content.entity.RuikePortalEntity oldPortal) {
                            oldPortal.discard();
                        } else {
                            // 实体已不存在，手动从组件清理
                            comp.removePortal(oldestUuid);
                        }
                    }

                    // 扣除金币
                    shop.addToBalance(-125);

                    // 生成传送门实体
                    var portal = new org.agmas.noellesroles.content.entity.RuikePortalEntity(
                            org.agmas.noellesroles.init.ModEntities.RUIKE_PORTAL,
                            player.level());
                    portal.setPos(player.getX(), player.getY(), player.getZ());
                    portal.setYRot(player.getYRot());
                    portal.setOwnerUUID(player.getUUID());
                    player.serverLevel().addFreshEntity(portal);

                    // 配对逻辑：如果已有1个传送门，新传送门与之配对
                    if (comp.getPortalCount() == 1) {
                        UUID existingPortalUuid = comp.portalUuids.get(0);
                        var existingPortal = player.serverLevel().getEntity(existingPortalUuid);
                        if (existingPortal instanceof org.agmas.noellesroles.content.entity.RuikePortalEntity existing) {
                            // 双向配对
                            existing.setPairUUID(portal.getUUID());
                            portal.setPairUUID(existing.getUUID());
                            player.displayClientMessage(
                                    Component.translatable("message.noellesroles.ruike.portal_paired")
                                            .withStyle(ChatFormatting.AQUA),
                                    true);
                        }
                    } else {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.ruike.portal_placed_first")
                                        .withStyle(ChatFormatting.LIGHT_PURPLE),
                                true);
                    }

                    // 添加传送门到组件
                    comp.addPortal(portal.getUUID());

                    // 播放放置音效
                    player.level().playSound(null, player.blockPosition(),
                            SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 0.5F, 1.0F);

                    return true;
                }).cooldownSeconds(10).build());

        // 梦魇技能注册：打开背包选择玩家施加恐惧
        RoleSkill.register(ModRoles.MENGYAN, RoleSkill.skill(
                SRE.id("mengyan_fear"),
                "skill.noellesroles.mengyan.fear",
                context -> {
                    // 实际逻辑在C2S包处理器中，这里只是标记技能可用
                    // 玩家打开背包后通过选人UI发送C2S包触发
                    return false;
                }).cooldownSeconds(75).showOnHud(false).build());

        // 殉道者技能注册：牺牲复活
        RoleSkill.register(ModRoles.XUNDAOZHE, RoleSkill.skill(
                SRE.id("xundaozhe_revive"),
                "skill.noellesroles.xundaozhe.revive",
                context -> {
                    ServerPlayer player = context.player();
                    var comp = ModComponents.XUNDAOZHE.get(player);
                    return comp.tryStartRevival();
                }).cooldownSeconds(0).build());

        // 雪原猎手技能注册：
        // - 普通技能键：花费50金币开启雷达，获得无距离限制透视8秒，冷却30秒（透视结束后开始）
        // - Shift+技能键：切换「狙击姿态」（仅背包内有狙击枪且未冷却时可开启）
        RoleSkill.register(ModRoles.SNOW_HUNTER,
                RoleSkill.skill(
                        SRE.id("snow_hunter_vision"),
                        "skill.noellesroles.snow_hunter.vision",
                        context -> {
                            ServerPlayer player = context.player();
                            var comp = ModComponents.SNOW_HUNTER.get(player);
                            if (!comp.isRadarDeployed()) {
                                player.displayClientMessage(
                                        Component.translatable("message.noellesroles.snow_hunter.radar_no_connection")
                                                .withStyle(net.minecraft.ChatFormatting.YELLOW),
                                        true);
                                return false;
                            }
                            if (org.agmas.noellesroles.game.roles.innocence.blackke.BlackkePlayerComponent.isHacked(player)) {
                                player.displayClientMessage(
                                        Component.translatable("message.noellesroles.snow_hunter.radar_signal_lost")
                                                .withStyle(net.minecraft.ChatFormatting.RED),
                                        true);
                                return false;
                            }
                            if (comp.isRadarOutOfRange(player)) {
                                player.displayClientMessage(
                                        Component.translatable("message.noellesroles.snow_hunter.radar_out_of_range")
                                                .withStyle(net.minecraft.ChatFormatting.RED),
                                        true);
                                return false;
                            }
                            if (comp.skillCooldownTicks > 0) return false;
                            if (comp.isSkillActive()) return false;
                            io.wifi.starrailexpress.cca.SREPlayerShopComponent shop = io.wifi.starrailexpress.cca.SREPlayerShopComponent.KEY.get(player);
                            if (shop.balance < org.agmas.noellesroles.game.roles.killer.snow_hunter.SnowHunterPlayerComponent.SKILL_COST) {
                                player.displayClientMessage(
                                        Component.translatable("message.noellesroles.insufficient_funds")
                                                .withStyle(net.minecraft.ChatFormatting.RED),
                                        true);
                                return false;
                            }
                            shop.addToBalance(-org.agmas.noellesroles.game.roles.killer.snow_hunter.SnowHunterPlayerComponent.SKILL_COST);
                            comp.activateSkill();
                            return true;
                        }).cooldownSeconds(0).build(),
                RoleSkill.skill(
                        SRE.id("snow_hunter_sniper_stance"),
                        "skill.noellesroles.snow_hunter.sniper_stance",
                        context -> {
                            ServerPlayer player = context.player();
                            var comp = ModComponents.SNOW_HUNTER.get(player);
                            return comp.tryToggleSniperStance(player);
                        })
                        .cooldownSeconds(0)
                        .shifted(true)
                        .toggleable(true)
                        .noCastCCA(true)
                        .showOnHud(false)
                        .announceToSelf(false)
                        .build());

        // 慈善家技能注册：花费100金币，使目标玩家金币增加50
        RoleSkill.register(ModRoles.PHILANTHROPIST, RoleSkill.skill(
                SRE.id("philanthropist_donate"),
                "skill.noellesroles.philanthropist.donate",
                context -> {
                    ServerPlayer player = context.player();
                    UUID targetUuid = context.target();
                    if (targetUuid == null) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.philanthropist.no_target")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    Player target = player.level().getPlayerByUUID(targetUuid);
                    if (!(target instanceof ServerPlayer targetPlayer))
                        return false;
                    if (GameUtils.isPlayerEliminated(targetPlayer)) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.philanthropist.target_invalid")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                    if (shop.balance < 100) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.insufficient_funds_money", 100)
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    shop.addToBalance(-100);
                    SREPlayerShopComponent.KEY.get(targetPlayer).addToBalance(50);
                    // 捐赠成功获得声望值（关灯免疫黑暗的消耗资源）
                    org.agmas.noellesroles.game.roles.innocence.philanthropist.PhilanthropistPlayerComponent.KEY
                            .get(player)
                            .addReputation(org.agmas.noellesroles.game.roles.innocence.philanthropist.PhilanthropistPlayerComponent.DONATE_REPUTATION);
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.philanthropist.donated",
                                            targetPlayer.getName().getString())
                                    .withStyle(ChatFormatting.GOLD),
                            true);
                    targetPlayer.displayClientMessage(
                            Component.translatable("message.noellesroles.philanthropist.received",
                                            player.getName().getString())
                                    .withStyle(ChatFormatting.GOLD),
                            true);
                    return true;
                }).cooldownSeconds(30).build());

        // 食尸沿用原有的公共冷却字段，战无不胜只写独立技能状态。
        RoleSkill.register(ModRoles.WUYAGE_NANBANJIUUBIEBAN, RoleSkill.skill(
                SRE.id("wuyage_invincible"), "skill.noellesroles.wuyage.invincible", context -> {
                    ServerPlayer player = context.player();
                    var game = SREGameWorldComponent.KEY.get(player.level());
                    if (!game.isRunning() || !game.isSkillAvailable || !GameUtils.isPlayerAliveAndSurvival(player)
                            || player.hasEffect(ModEffects.SKILL_BANED)) return false;
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,
                            WuyageMusicS2CPacket.DURATION_SECONDS * 20, 0, false, false, true));
                    ServerPlayNetworking.send(player, new WuyageMusicS2CPacket());
                    return true;
                }).shifted(true).cooldownSeconds(100).noCastCCA(true).showOnHud(true).announceToSelf(true).build());

        // 敛财者技能注册：花费 100 金币恢复 100% 理智值，冷却 90 秒
        RoleSkill.register(ModRoles.ILIKEMONEY, RoleSkill.skill(
                SRE.id("ilikemoney_restore_mood"),
                "skill.noellesroles.ilikemoney.restore_mood",
                context -> {
                    ServerPlayer player = context.player();
                    if (!GameUtils.isPlayerAliveAndSurvival(player)) return false;

                    SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                    if (shop.balance < 100) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.insufficient_funds_money", 100)
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }

                    SREPlayerMoodComponent moodComp = SREPlayerMoodComponent.KEY.get(player);
                    if (moodComp.getMood() >= 1.0f) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.ilikemoney.mood_full")
                                        .withStyle(ChatFormatting.YELLOW),
                                true);
                        return false;
                    }

                    shop.addToBalance(-100);
                    moodComp.setMood(1.0f);
                    org.agmas.noellesroles.game.apocalypse.ApocalypseManager.usedMoodRecovery(player);
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.ilikemoney.mood_restored")
                                    .withStyle(ChatFormatting.GREEN),
                            true);
                    return true;
                }).cooldownSeconds(90).showOnHud(true).announceToSelf(false).build());

        // 售衣员技能注册：手持皮革护甲时对准玩家按G键，将对应物品给予目标玩家，无冷却
        RoleSkill.register(ModRoles.SHOUYIYUAN, RoleSkill.skill(
                SRE.id("shouyiyuan_give_armor"),
                "skill.noellesroles.shouyiyuan.give_armor",
                context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator() || GameUtils.isPlayerEliminated(player)) {
                        return false;
                    }
                    // 获取目标玩家
                    java.util.UUID targetUuid = context.target();
                    if (targetUuid == null) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.shouyiyuan.no_target")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    Player target = player.level().getPlayerByUUID(targetUuid);
                    if (!(target instanceof ServerPlayer targetPlayer) || GameUtils.isPlayerEliminated(targetPlayer)) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.shouyiyuan.target_invalid")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    // 检查手持物品是否为皮革护甲
                    net.minecraft.world.item.ItemStack held = player.getMainHandItem();
                    if (held.getItem() != Items.LEATHER_CHESTPLATE
                            && held.getItem() != Items.LEATHER_LEGGINGS
                            && held.getItem() != Items.LEATHER_BOOTS) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.shouyiyuan.not_leather")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    // 给予目标玩家一份该物品
                    net.minecraft.world.item.ItemStack gift = held.copy();
                    gift.setCount(1);
                    if (!targetPlayer.getInventory().add(gift)) {
                        // 物品栏满了就丢在地上
                        targetPlayer.drop(gift, false);
                    }
                    // 获取物品名称（在减少数量前）
                    String itemName = held.getItem().getDescription().getString();
                    // 减少手持物品数量
                    held.shrink(1);
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.shouyiyuan.gave",
                                            itemName, targetPlayer.getName().getString())
                                    .withStyle(ChatFormatting.GREEN),
                            true);
                    targetPlayer.displayClientMessage(
                            Component.translatable("message.noellesroles.shouyiyuan.received",
                                            itemName, player.getName().getString())
                                    .withStyle(ChatFormatting.GREEN),
                            true);
                    return true;
                }).cooldownSeconds(0).build());

        // 天气预报员技能注册：花费125金币得知下一次普通暴风雪到来的时间
        RoleSkill.register(ModRoles.TIANQIYUBAOYUAN, RoleSkill.skill(
                SRE.id("tianqiyubaoyuan_forecast"),
                "skill.noellesroles.tianqiyubaoyuan.forecast",
                context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(player)) {
                        return false;
                    }
                    SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                    if (shop.balance < 125) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.insufficient_funds_money", 125)
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    shop.addToBalance(-125);
                    int ticks = org.agmas.noellesroles.scene.BlizzardManager.getNextBlizzardIn();
                    int seconds = (ticks + 19) / 20;
                    int minutes = seconds / 60;
                    int remainSeconds = seconds % 60;
                    if (minutes > 0) {
                        String paddedSec = String.format("%02d", remainSeconds);
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.tianqiyubaoyuan.forecast_result_minutes", minutes, paddedSec)
                                        .withStyle(ChatFormatting.AQUA),
                                false);
                    } else {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.tianqiyubaoyuan.forecast_result_seconds", seconds)
                                        .withStyle(ChatFormatting.AQUA),
                                false);
                    }
                    return true;
                }).cooldownSeconds(30).showOnHud(true).announceToSelf(false).build());

        // ==================== 恶灵技能注册：相位转移（1.5s前摇+8s空间状态+1.5s后摇，CD 45s） ====================
        RoleSkill.register(ModRoles.ELING_APEX, RoleSkill.skill(
                SRE.id("eling_apex_phase_shift"),
                "skill.noellesroles.eling_apex.phase_shift",
                context -> {
                    ServerPlayer player = context.player();
                    var comp = ModComponents.ELING_APEX.get(player);
                    if (comp == null) return false;
                    return comp.usePhaseShift();
                }).cooldownSeconds(45).toggleable(true).showOnHud(true).announceToSelf(false).build());

        // ==================== 诱杀者技能注册：诱杀左轮（花貰75金币原地放置陷阱左轮，CD 100s） ====================
        RoleSkill.register(ModRoles.KILLMAN, RoleSkill.skill(
                SRE.id("killman_trap_revolver"),
                "skill.noellesroles.killman.trap",
                context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator()) return false;
                    var comp = ModComponents.KILLMAN.get(player);
                    if (comp == null) return false;
                    return comp.useTrapRevolver();
                }).cooldownSeconds(100).showOnHud(true).announceToSelf(false).build());
        
        // ==================== 鬼影技能注册：鬼影步（向方向键方向瞬移4格+残影假人，释放无CD；
        // 储备与回转由组件维护：最多储备5次，每20秒回转1次存储） ====================
        RoleSkill.register(ModRoles.GHOSTYING, RoleSkill.skill(
                SRE.id("ghostying_blink"),
                "skill.noellesroles.ghostying.blink",
                context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator()) return false;
                    var comp = ModComponents.GHOSTYING.get(player);
                    if (comp == null) return false;
                    return comp.useBlink(player);
                }).showOnHud(true).announceToSelf(false).build());

        // ==================== 幻魔者技能注册：地刺(G)，CD30s；恼鬼召唤通过背包界面点选玩家触发 ====================
        RoleSkill.register(ModRoles.HUANMOZHE,
                RoleSkill.skill(SRE.id("huanmozhe_spike"),
                        "skill.noellesroles.huanmozhe.spike",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) return false;
                            var comp = ModComponents.HUANMOZHE.get(player);
                            if (comp == null) return false;
                            // 检查技能存储
                            if (comp.skillStorage <= 0) {
                                player.displayClientMessage(
                                        Component.translatable("message.noellesroles.huanmozhe.no_storage")
                                                .withStyle(ChatFormatting.RED), true);
                                return false;
                            }
                            boolean success = comp.startSpikeCast(player);
                            if (success) {
                                comp.skillStorage--;
                                comp.sync();
                            }
                            return success;
                        }).cooldownSeconds(30).showOnHud(true).announceToSelf(true).build());

        // ==================== 幻术师技能注册：三个技能通过V键切换，G键释放 ====================
        // 三个技能**各自独立冷却**：技能一/技能二各 30s，技能三（幻影陷阱）10s。
        // 用其中一个不会让另外两个进冷却 —— 冷却由统一技能框架按 SkillState 分开记录。
        RoleSkill.register(ModRoles.HUANSHUSHI,
                RoleSkill.skill(SRE.id("huanshushi_skill1"),
                        "skill.noellesroles.huanshushi.skill1",
                        context -> {
                            ServerPlayer player = context.player();
                            var comp = ModComponents.HUANSHUSHI.get(player);
                            if (comp == null) return false;
                            return comp.useSkill1();
                        }).cooldownSeconds(
                                org.agmas.noellesroles.game.roles.killer.huanshushi.HuanshushiPlayerComponent.SKILL_COOLDOWN_TICKS / 20) // 技能一独立冷却 30s
                        .showOnHud(true).announceToSelf(true).build(),
                RoleSkill.skill(SRE.id("huanshushi_skill2"),
                        "skill.noellesroles.huanshushi.skill2",
                        context -> {
                            ServerPlayer player = context.player();
                            var comp = ModComponents.HUANSHUSHI.get(player);
                            if (comp == null) return false;
                            return comp.useSkill2();
                        }).cooldownSeconds(
                                org.agmas.noellesroles.game.roles.killer.huanshushi.HuanshushiPlayerComponent.SKILL_COOLDOWN_TICKS / 20) // 技能二独立冷却 30s
                        .showOnHud(true).announceToSelf(true).build(),
                RoleSkill.skill(SRE.id("huanshushi_skill3"),
                        "skill.noellesroles.huanshushi.skill3",
                        context -> {
                            ServerPlayer player = context.player();
                            var comp = ModComponents.HUANSHUSHI.get(player);
                            if (comp == null) return false;
                            return comp.useSkill3();
                        }).cooldownSeconds(10) // 技能三独立冷却 10s
                        .showOnHud(true).announceToSelf(true).build());

        // ==================== 嘉豪技能注册：V/Y切换歌曲，G键播放当前歌曲，Shift+G聚光灯+播放音乐 ====================
        RoleSkill.register(ModRoles.JIAHAO,
                RoleSkill.skill(SRE.id("jiahao_music_1"),
                        "skill.noellesroles.jiahao.music_1",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) return false;
                            var comp = ModComponents.JIAHAO.get(player);
                            if (comp == null) return false;
                            return comp.usePlayMusic(0);
                        }).cooldownSeconds(100).showOnHud(true).announceToSelf(true).build(),
                RoleSkill.skill(SRE.id("jiahao_music_2"),
                        "skill.noellesroles.jiahao.music_2",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) return false;
                            var comp = ModComponents.JIAHAO.get(player);
                            if (comp == null) return false;
                            return comp.usePlayMusic(1);
                        }).cooldownSeconds(100).showOnHud(true).announceToSelf(true).build(),
                RoleSkill.skill(SRE.id("jiahao_music_3"),
                        "skill.noellesroles.jiahao.music_3",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) return false;
                            var comp = ModComponents.JIAHAO.get(player);
                            if (comp == null) return false;
                            return comp.usePlayMusic(2);
                        }).cooldownSeconds(100).showOnHud(true).announceToSelf(true).build(),
                RoleSkill.skill(SRE.id("jiahao_spotlight"),
                        "skill.noellesroles.jiahao.spotlight",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) return false;
                            var comp = ModComponents.JIAHAO.get(player);
                            if (comp == null) return false;
                            return comp.useSpotlight();
                        }).cooldownSeconds(100).shifted(true).showOnHud(true).announceToSelf(true).build());

        // ==================== 史莱姆技能注册：按 G 将脚下 3x3 方块临时变成史莱姆块，持续20秒，冷却30秒 ====================
        RoleSkill.register(ModRoles.SHILAIMU,
                RoleSkill.skill(SRE.id("shilaimu_slime_field"),
                        "skill.noellesroles.shilaimu.slime_field",
                        context -> org.agmas.noellesroles.game.roles.innocence.shilaimu.ShilaimuPlayerComponent.KEY
                                .get(context.player()).useSkill(context.player()))
                        .cooldownSeconds(30).showOnHud(true).announceToSelf(false).build());

        // ==================== 铁傀儡技能注册：按 G 击退+击飞准星玩家，最多存储3次，存储恢复CD 30秒，释放间隔CD 6秒 ====================
        RoleSkill.register(ModRoles.IMIRONMAN_TIEKUILEI,
                RoleSkill.skill(
                        org.agmas.noellesroles.game.roles.innocence.imironman.ImironmanPlayerComponent.SKILL_ID,
                        "skill.noellesroles.imironman.iron_punch",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator())
                                return false;
                            var comp = ModComponents.IMIRONMAN_TIEKUILEI.get(player);
                            if (comp == null)
                                return false;
                            return comp.useIronPunch();
                        })
                        .cooldownSeconds(NoellesRolesConfig.HANDLER.instance().imironmanCastIntervalSeconds)
                        .charges(NoellesRolesConfig.HANDLER.instance().imironmanMaxCharges)
                        .showOnHud(true).announceToSelf(true).build());

        // 预备魔女技能：同一个按键，按开局随机到的技能派发
        // （召回者 / 时空旅者 / 净化者 / 明星 / 死亡回溯，冷却由组件回写）
        RoleSkill.register(ModRoles.PRE_WITCH,
                RoleSkill.skill(
                        org.agmas.noellesroles.game.roles.neutral.prewitch.PreWitchSkillDispatcher.PRE_WITCH_SKILL_ID,
                        "skill.noellesroles.prewitch.ability",
                        context -> org.agmas.noellesroles.game.roles.neutral.prewitch.PreWitchSkillDispatcher.use(
                                context.player(), context.target(), false))
                        .cooldownTicks(0).showOnHud(true).announceToSelf(false).build());

        // 魔女技能：同一按键，继承的技能在魔女形态下的表现（净化者→破法者、明星→禁锢）
        RoleSkill.register(ModRoles.MAJO,
                RoleSkill.skill(
                        org.agmas.noellesroles.game.roles.neutral.prewitch.PreWitchSkillDispatcher.MAJO_SKILL_ID,
                        "skill.noellesroles.majo.ability",
                        context -> org.agmas.noellesroles.game.roles.neutral.prewitch.PreWitchSkillDispatcher.use(
                                context.player(), context.target(), true))
                        .cooldownTicks(0).showOnHud(true).announceToSelf(false).build());

        // 船长·舱门调度：对准一扇门使用，花费金币，前摇结束后选择其他房间门传送
        RoleSkill.register(ModRoles.CONDUCTOR,
                RoleSkill.skill(org.agmas.noellesroles.role_data.innocence.ConductorRoleData.SKILL_ID,
                        "skill.noellesroles.conductor.door_warp",
                        context -> {
                            org.agmas.noellesroles.role_data.innocence.ConductorRoleData data =
                                    io.wifi.starrailexpress.api.data.RoleData.getNullable(
                                            org.agmas.noellesroles.role_data.innocence.ConductorRoleData.class,
                                            context.player());
                            return data != null && data.useSkill(context.player());
                        })
                        .cooldownSeconds(org.agmas.noellesroles.role_data.innocence.ConductorRoleData.COOLDOWN_SECONDS)
                        .showOnHud(true).announceToSelf(false).build());

        // Dream（Dream）技能注册：制酒 —— 酿一瓶酒，喝下隐身 5s（期间无法攻击/无法受伤）
        RoleSkill.register(ModRoles.DREAM,
                RoleSkill.skill(SRE.id("dream_brew"), "skill.noellesroles.dream.brew", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    if (!GameUtils.isPlayerAliveAndSurvival(player))
                        return false;
                    // 已持有酒时不能再酿新的
                    if (SREItemUtils.hasItem(player, ModItems.DREAM_WINE)) {
                        player.displayClientMessage(Component
                                .translatable("message.noellesroles.dream.brew_already_has")
                                .withStyle(ChatFormatting.RED), true);
                        return false;
                    }
                    if (!SREItemUtils.insertStackInFreeSlot(player,
                            ModItems.DREAM_WINE.getDefaultInstance())) {
                        player.displayClientMessage(Component
                                .translatable("message.noellesroles.dream.brew_no_space")
                                .withStyle(ChatFormatting.RED), true);
                        return false;
                    }
                    player.level().playSound(null, player.blockPosition(),
                            SoundEvents.BREWING_STAND_BREW,
                            SoundSource.PLAYERS, 1.0f, 1.0f);
                    player.displayClientMessage(Component
                            .translatable("message.noellesroles.dream.brew_done")
                            .withStyle(ChatFormatting.GREEN), true);
                    return true;
                }).cooldownSeconds(NoellesRolesConfig.instance().dreamBrewCooldownSeconds)
                        .showOnHud(true).announceToSelf(true).build());

        // 骷髅技能注册：骷髅音效（嘟嘟哒嘟嘟哒）—— 一串骨节响 + 骨粒，冷却 30 秒（可配置）
        RoleSkill.register(ModRoles.SKELETON,
                RoleSkill.skill(SRE.id("skeleton_rattle"),
                        "skill.noellesroles.skeleton.rattle",
                        context -> org.agmas.noellesroles.game.roles.innocence.skeleton.SkeletonRole
                                .playSkeletonSound(context.player()))
                        .cooldownSeconds(NoellesRolesConfig.instance().skeletonSkillCooldownSeconds)
                        .showOnHud(true).announceToSelf(false).build());

        // 魔法师技能注册：变形术 —— 真正的释放入口在背包选人（C2S），
        // 技能键只负责提示 + 让 HUD 卡片显示冷却（冷却由 MageRole 手动写进同名技能状态）。
        RoleSkill.register(ModRoles.MAGE,
                RoleSkill.skill(org.agmas.noellesroles.game.roles.innocence.mage.MageRole.SKILL_ID,
                        "skill.noellesroles.mage.polymorph",
                        context -> {
                            context.player().displayClientMessage(Component.translatable(
                                    "message.noellesroles.mage.open_inventory",
                                    String.valueOf(NoellesRolesConfig.instance().mageSkillCost))
                                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                            // 返回 false：不在技能键上消耗冷却，冷却只在背包真正施法成功时写入。
                            return false;
                        })
                        .cooldownSeconds(NoellesRolesConfig.instance().mageCooldownSeconds)
                        .showOnHud(true).announceToSelf(false).build());

        // 病娇技能注册：回忆 —— 引导数秒回复理智，期间无法移动（二阶段无理智，不可用）
        RoleSkill.register(ModRoles.YANDERE,
                RoleSkill.skill(SRE.id("yandere_recover"),
                        "skill.noellesroles.yandere.recover",
                        context -> org.agmas.noellesroles.game.roles.neutral.yandere.YanderePlayerComponent
                                .tryStartRecover(context.player()))
                        .cooldownSeconds(NoellesRolesConfig.instance().yandereRecoverCooldownSeconds)
                        .showOnHud(true).announceToSelf(false).build());

    }

    /**
     * 躲藏专家双定义冷却同步：普通/蹲下两个技能定义的冷却状态各自独立，
     * 释放成功后把两个技能状态的冷却都设为完整冷却，保证蹲下/站立两条路径共享同一个冷却。
     */
    private static void syncDuomaomaoHideCooldown(ServerPlayer player, int cooldownSeconds) {
        var ability = io.wifi.starrailexpress.cca.SREAbilityPlayerComponent.KEY.get(player);
        int ticks = cooldownSeconds * 20;
        ability.setSkillCooldown(
                org.agmas.noellesroles.game.roles.innocence.duomaomao_meimeihide.DuomaomaoMeimeiHidePlayerComponent.SKILL_ID, ticks);
        ability.setSkillCooldown(
                org.agmas.noellesroles.game.roles.innocence.duomaomao_meimeihide.DuomaomaoMeimeiHidePlayerComponent.SKILL_ID_SHIFTED, ticks);
    }

    /**
     * 将坠木和皮革嘎的玩家加入同一个 scoreboard team，
     * 并开启 seeFriendlyInvisibles，确保坠木能透视到隐身的皮革嘎的。
     */
    private static void joinZhuimuPigeTeam(ServerPlayer player) {
        try {
            var scoreboard = player.serverLevel().getScoreboard();
            net.minecraft.world.scores.PlayerTeam team = scoreboard.getPlayerTeam("zhuimu_pige");
            if (team == null) {
                team = scoreboard.addPlayerTeam("zhuimu_pige");
                team.setSeeFriendlyInvisibles(true);
            }
            scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
        } catch (Exception e) {
            org.agmas.noellesroles.Noellesroles.LOGGER.error("Failed to join zhuimu_pige team", e);
        }
    }

}
