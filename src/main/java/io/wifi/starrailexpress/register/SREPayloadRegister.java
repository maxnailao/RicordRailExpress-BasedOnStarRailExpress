package io.wifi.starrailexpress.register;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.replay.ReplayPayload;
import io.wifi.starrailexpress.content.vote.network.VoteCastC2SPacket;
import io.wifi.starrailexpress.content.vote.network.VoteSyncS2CPacket;
import io.wifi.starrailexpress.network.*;
import io.wifi.starrailexpress.network.original.*;
import io.wifi.starrailexpress.network.packet.CustomNarratorPacket;
import io.wifi.starrailexpress.network.packet.ModVersionPacket;
import io.wifi.starrailexpress.network.packet.SyncRoomToPlayerPayload;
import io.wifi.starrailexpress.scenery.network.SceneAssetNetwork;
import io.wifi.starrailexpress.tutorial.TutorialHintS2CPayload;
import io.wifi.starrailexpress.tutorial.TutorialKeybindsDoneC2SPayload;
import io.wifi.starrailexpress.tutorial.TutorialOpenKeybindsS2CPayload;
import io.wifi.starrailexpress.tutorial.TutorialRoleIntroClosedC2SPayload;
import io.wifi.starrailexpress.tutorial.TutorialInstinctEnabledC2SPayload;
import io.wifi.starrailexpress.tutorial.TutorialSubtitleS2CPayload;
import io.wifi.starrailexpress.util.PoisonComponentUtils;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import org.agmas.noellesroles.game.modes.fourthroom.network.*;

/**
 * 网络数据包类型注册，从 {@link SRE#onInitialize()} 中按类别剥离归一化而来。
 */
public class SREPayloadRegister {
    private static boolean registered = false;

    public static void registerPayloadTypes() {
        if (registered) {
            return;
        }
        registered = true;
        org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.register();
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.apocalypse.SeventhSealRevealS2CPacket.ID,
                org.agmas.noellesroles.game.apocalypse.SeventhSealRevealS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.apocalypse.SeventhSealVoteC2SPacket.ID,
                org.agmas.noellesroles.game.apocalypse.SeventhSealVoteC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.apocalypse.SeventhSealStateS2CPacket.ID,
                org.agmas.noellesroles.game.apocalypse.SeventhSealStateS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSyncPayload.ID,
                org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSyncPayload.CODEC);
        io.wifi.starrailexpress.battlepass.network.BattlePassServerNetwork.registerPayloadTypes();
        io.wifi.starrailexpress.network.prob.Probability.types();
        SceneAssetNetwork.registerPayloadTypes();
        io.wifi.starrailexpress.mapbackground.MapBackgroundNetwork.register();
        PayloadTypeRegistry.playS2C().register(RoundSettlementSnapshotPayload.ID, RoundSettlementSnapshotPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.network.PatS2CPayload.ID,
                io.wifi.starrailexpress.network.PatS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.network.LaowuScarfHissS2CPayload.ID,
                io.wifi.starrailexpress.network.LaowuScarfHissS2CPayload.CODEC);
        // 自定义列车物品·投掷物的区域粒子（服务端发一次，客户端自己渲染）
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.network.CustomAreaParticlePayload.ID,
                io.wifi.starrailexpress.network.CustomAreaParticlePayload.CODEC);
        // 自定义修饰符「死亡后倒计时」状态（只发给当事人，客户端画倒计时 HUD）
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.network.packet.CustomModifierCountdownPacket.ID,
                io.wifi.starrailexpress.network.packet.CustomModifierCountdownPacket.CODEC);
        // 自定义内容同步（职业 / 修饰符 / 列车物品 / 方块共用一套握手 + 压缩下发协议）
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.synccontent.ContentHandshakeS2CPayload.TYPE,
                io.wifi.starrailexpress.synccontent.ContentHandshakeS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.synccontent.ContentRequestC2SPayload.TYPE,
                io.wifi.starrailexpress.synccontent.ContentRequestC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.synccontent.ContentDataS2CPayload.TYPE,
                io.wifi.starrailexpress.synccontent.ContentDataS2CPayload.CODEC);
        io.wifi.starrailexpress.mapsystem.editor.MapEditorNetwork.registerPayloadTypes();
        // 表情系统 / Emote system
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.emote.EmotePlayC2SPayload.ID,
                io.wifi.starrailexpress.emote.EmotePlayC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.emote.EmoteStopC2SPayload.ID,
                io.wifi.starrailexpress.emote.EmoteStopC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.emote.EmotePlayS2CPayload.ID,
                io.wifi.starrailexpress.emote.EmotePlayS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.emote.EmoteStopS2CPayload.ID,
                io.wifi.starrailexpress.emote.EmoteStopS2CPayload.CODEC);
        // 商店价格同步 / Shop price sync
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.shop.network.ShopPriceHandshakeS2CPayload.TYPE,
                io.wifi.starrailexpress.shop.network.ShopPriceHandshakeS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.shop.network.ShopPriceDataS2CPayload.TYPE,
                io.wifi.starrailexpress.shop.network.ShopPriceDataS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.shop.network.ShopPriceRequestC2SPayload.TYPE,
                io.wifi.starrailexpress.shop.network.ShopPriceRequestC2SPayload.CODEC);
        // Mod Whitelist Payload
        PayloadTypeRegistry.playS2C().register(VoteSyncS2CPacket.TYPE, VoteSyncS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(VoteCastC2SPacket.TYPE, VoteCastC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                net.exmo.sre.mod_whitelist.common.network.ModWhitelistPayload.ID,
                net.exmo.sre.mod_whitelist.common.network.ModWhitelistPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                net.exmo.sre.mod_whitelist.common.network.ResourcePackWhitelistPayload.ID,
                net.exmo.sre.mod_whitelist.common.network.ResourcePackWhitelistPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                net.exmo.sre.mod_whitelist.common.network.ShaderPackWhitelistPayload.ID,
                net.exmo.sre.mod_whitelist.common.network.ShaderPackWhitelistPayload.CODEC);

        PayloadTypeRegistry.playS2C().register(
                net.exmo.sre.mod_whitelist.common.network.ModWhitelistConfigPayload.ID,
                net.exmo.sre.mod_whitelist.common.network.ModWhitelistConfigPayload.CODEC);

        PayloadTypeRegistry.playS2C().register(ModVersionPacket.ID, ModVersionPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ModVersionPacket.ID, ModVersionPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(CustomNarratorPacket.ID, CustomNarratorPacket.CODEC);

        PayloadTypeRegistry.playS2C().register(SyncRoomToPlayerPayload.ID, SyncRoomToPlayerPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SyncRoomToPlayerPayload.ID, SyncRoomToPlayerPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(StreamingSpectatorPayload.ID, StreamingSpectatorPayload.CODEC);

        PayloadTypeRegistry.playS2C().register(IsLobbyConfigPayload.ID, IsLobbyConfigPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(IsLobbyConfigPayload.ID, IsLobbyConfigPayload.CODEC);

        PayloadTypeRegistry.playS2C().register(JoinSpecGroupPayload.ID, JoinSpecGroupPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(JoinSpecGroupPayload.ID, JoinSpecGroupPayload.CODEC);

        PayloadTypeRegistry.playS2C().register(OnGameStartedPayload.TYPE, OnGameStartedPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OnGameFinishedPayload.TYPE, OnGameFinishedPayload.CODEC);

        // 高级相机轨道
        PayloadTypeRegistry.playS2C().register(net.exmo.sre.camera.AdvancedCameraPayload.ID,
                net.exmo.sre.camera.AdvancedCameraPayload.CODEC);

        PayloadTypeRegistry.playS2C().register(SyncMapConfigPayload.ID, SyncMapConfigPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(TriggerScreenEdgeEffectPayload.ID, TriggerScreenEdgeEffectPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(UpdateSkinSelectedPayload.ID, UpdateSkinSelectedPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(io.wifi.starrailexpress.network.SkinStickerC2SPayload.ID,
                io.wifi.starrailexpress.network.SkinStickerC2SPayload.CODEC);
        // 贴纸系统：客户端保存某只手上道具的贴纸（服务端校验后写物品组件）
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.network.StickerSaveC2SPayload.ID,
                io.wifi.starrailexpress.network.StickerSaveC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(UpdateNameTagSelectedPayload.ID, UpdateNameTagSelectedPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RemoveStatusBarPayload.ID, RemoveStatusBarPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(AdminInspectRequestC2SPayload.ID, AdminInspectRequestC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(AdminInspectS2CPayload.ID, AdminInspectS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(PlayerCardQuotaQueryC2SPayload.ID, PlayerCardQuotaQueryC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(CardTradePayload.Request.ID, CardTradePayload.Request.CODEC);
        PayloadTypeRegistry.playS2C().register(CardTradePayload.Snapshot.ID, CardTradePayload.Snapshot.CODEC);
        PayloadTypeRegistry.playS2C().register(PlayerCardQuotaSnapshotS2CPayload.ID, PlayerCardQuotaSnapshotS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(PlayerCardQuotaUpdateC2SPayload.ID, PlayerCardQuotaUpdateC2SPayload.CODEC);
        // 管理员后台：快捷语音群聊（隐藏群组）
        PayloadTypeRegistry.playC2S().register(AdminVoiceGroupC2SPayload.ID, AdminVoiceGroupC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(TriggerStatusBarPayload.ID, TriggerStatusBarPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.CustomItemCooldownS2CPayload.ID,
                io.wifi.starrailexpress.network.CustomItemCooldownS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BreakArmorPayload.ID, BreakArmorPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ShootMuzzleS2CPayload.ID, ShootMuzzleS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SniperScopeStateS2CPayload.TYPE,
                SniperScopeStateS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.network.original.SniperLaserAimC2SPayload.TYPE,
                io.wifi.starrailexpress.network.original.SniperLaserAimC2SPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.network.original.SniperLaserSyncS2CPayload.TYPE,
                io.wifi.starrailexpress.network.original.SniperLaserSyncS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.network.original.SpectatorInspectTargetC2SPayload.TYPE,
                io.wifi.starrailexpress.network.original.SpectatorInspectTargetC2SPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.network.original.SpectatorInspectDataS2CPayload.TYPE,
                io.wifi.starrailexpress.network.original.SpectatorInspectDataS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(PoisonComponentUtils.PoisonOverlayPayload.ID,
                PoisonComponentUtils.PoisonOverlayPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(GunDropPayload.ID, GunDropPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ShengxuanFormS2CPayload.ID, ShengxuanFormS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.original.JianshouzheFormS2CPayload.ID, io.wifi.starrailexpress.network.original.JianshouzheFormS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(AnxingFormS2CPayload.ID, AnxingFormS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.original.EmozhidaoKillFxS2CPayload.ID, io.wifi.starrailexpress.network.original.EmozhidaoKillFxS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.original.XingguangKillFxS2CPayload.ID, io.wifi.starrailexpress.network.original.XingguangKillFxS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(TaskCompletePayload.ID, TaskCompletePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(AnnounceWelcomePayload.ID, AnnounceWelcomePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.transition.RoleTransitionPayload.ID,
                org.agmas.noellesroles.game.transition.RoleTransitionPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.transition.LooseEndOmenPayload.ID,
                org.agmas.noellesroles.game.transition.LooseEndOmenPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.transition.LooseEndAwakenPayload.ID,
                org.agmas.noellesroles.game.transition.LooseEndAwakenPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.transition.LooseEndPreviewPayload.ID,
                org.agmas.noellesroles.game.transition.LooseEndPreviewPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(AnnounceEndingPayload.ID, AnnounceEndingPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ReplayPayload.ID, ReplayPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SecurityCameraModePayload.ID, SecurityCameraModePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ShowStatsPayload.ID, ShowStatsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PlayerStatsSyncPayload.ID, PlayerStatsSyncPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PlayerDataPartSyncPayload.ID, PlayerDataPartSyncPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.RoleRosterSyncPayload.ID,
                io.wifi.starrailexpress.network.RoleRosterSyncPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ProgressionQuestToastPayload.ID, ProgressionQuestToastPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ItemPickupToastPayload.ID, ItemPickupToastPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SkillCastAnnouncePayload.ID, SkillCastAnnouncePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.sponsor.SponsorListPayload.ID,
                io.wifi.starrailexpress.sponsor.SponsorListPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.OpenRoleRosterScreenPayload.ID,
                io.wifi.starrailexpress.network.OpenRoleRosterScreenPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(io.wifi.starrailexpress.network.MapIntroRequestPayload.ID,
                io.wifi.starrailexpress.network.MapIntroRequestPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.MapIntroSyncPayload.ID,
                io.wifi.starrailexpress.network.MapIntroSyncPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(io.wifi.starrailexpress.network.MapRotationTogglePayload.ID,
                io.wifi.starrailexpress.network.MapRotationTogglePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.MapRotationSyncPayload.ID,
                io.wifi.starrailexpress.network.MapRotationSyncPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.MapDepartCancelPayload.TYPE,
                io.wifi.starrailexpress.network.MapDepartCancelPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(net.exmo.sre.planecrash.PlaneCrashIntroPayload.ID,
                net.exmo.sre.planecrash.PlaneCrashIntroPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(net.exmo.sre.planecrash.PlaneCrashTremorPayload.ID,
                net.exmo.sre.planecrash.PlaneCrashTremorPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(io.wifi.starrailexpress.network.RoleRosterUpdatePayload.ID,
                io.wifi.starrailexpress.network.RoleRosterUpdatePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(io.wifi.starrailexpress.network.RoleRateUpUpdatePayload.ID,
                io.wifi.starrailexpress.network.RoleRateUpUpdatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.RoleRateUpSyncPayload.ID,
                io.wifi.starrailexpress.network.RoleRateUpSyncPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.OpenRoleRateUpScreenPayload.ID,
                io.wifi.starrailexpress.network.OpenRoleRateUpScreenPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ShowSelectedMapUIPayload.ID, ShowSelectedMapUIPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MapVotingResultsPayload.TYPE, MapVotingResultsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MapLoadProgressPayload.ID, MapLoadProgressPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(CloseUiPayload.ID, CloseUiPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PlayerDeathPayload.ID, PlayerDeathPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(FourthRoomStatePayload.ID, FourthRoomStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(FourthRoomTableEffectsPayload.ID, FourthRoomTableEffectsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenFourthRoomPeekDeckPayload.ID, OpenFourthRoomPeekDeckPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenSkinScreenPaylod.ID, OpenSkinScreenPaylod.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenProgressionScreenPayload.ID, OpenProgressionScreenPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.OpenBackpackScreenPayload.ID,
                io.wifi.starrailexpress.network.OpenBackpackScreenPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenClueArchivePayload.ID, OpenClueArchivePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.OpenRoleUnlockScreenPayload.ID,
                io.wifi.starrailexpress.network.OpenRoleUnlockScreenPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.RoleUnlockedHudPayload.ID,
                io.wifi.starrailexpress.network.RoleUnlockedHudPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.packet.SyncWaypointsPacket.ID,
                io.wifi.starrailexpress.network.packet.SyncWaypointsPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.network.packet.SyncWaypointVisibilityPacket.ID,
                io.wifi.starrailexpress.network.packet.SyncWaypointVisibilityPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.network.packet.SyncSpecificWaypointVisibilityPacket.ID,
                io.wifi.starrailexpress.network.packet.SyncSpecificWaypointVisibilityPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.network.packet.WaypointDeleteC2SPayload.ID,
                io.wifi.starrailexpress.network.packet.WaypointDeleteC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(KnifeStabPayload.ID, KnifeStabPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(GunShootPayload.ID, GunShootPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SniperShootPayload.TYPE, SniperShootPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.network.original.TrainDummySpawnC2SPayload.ID,
                io.wifi.starrailexpress.network.original.TrainDummySpawnC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.network.original.CustomItemFirePayload.TYPE,
                io.wifi.starrailexpress.network.original.CustomItemFirePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(StoreBuyPayload.ID, StoreBuyPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(NoteEditPayload.ID, NoteEditPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RequestOpenClueArchivePayload.ID, RequestOpenClueArchivePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(io.wifi.starrailexpress.network.VoteForMapPayload.ID,
                io.wifi.starrailexpress.network.VoteForMapPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SecurityCameraExitRequestPayload.ID,
                SecurityCameraExitRequestPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(NunchuckHitPayload.ID, NunchuckHitPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(CardPlayPayload.ID, CardPlayPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(BuyFourthRoomItemPayload.ID, BuyFourthRoomItemPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RevealIdentityPayload.ID, RevealIdentityPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(CompleteFourthRoomTaskPayload.ID, CompleteFourthRoomTaskPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(EndTurnPayload.ID, EndTurnPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(UseAssassinationItemPayload.ID, UseAssassinationItemPayload.CODEC);

        // Chat Dialogue
        PayloadTypeRegistry.playS2C().register(net.exmo.sre.client.chat.OpenChatDialoguePayload.ID,
                net.exmo.sre.client.chat.OpenChatDialoguePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(net.exmo.sre.client.chat.ChatDialogueAdvancePayload.ID,
                net.exmo.sre.client.chat.ChatDialogueAdvancePayload.CODEC);

        // Subtitle 字幕报幕
        PayloadTypeRegistry.playS2C().register(net.exmo.sre.subtitle.SubtitleS2CPayload.ID,
                net.exmo.sre.subtitle.SubtitleS2CPayload.CODEC);

        // Mailbox
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.content.mail.OpenMailboxScreenPayload.ID,
                io.wifi.starrailexpress.content.mail.OpenMailboxScreenPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.content.mail.MailAdminDataS2CPayload.ID,
                io.wifi.starrailexpress.content.mail.MailAdminDataS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(io.wifi.starrailexpress.content.mail.MailAdminActionC2SPayload.ID,
                io.wifi.starrailexpress.content.mail.MailAdminActionC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(io.wifi.starrailexpress.content.mail.MailClaimC2SPayload.ID,
                io.wifi.starrailexpress.content.mail.MailClaimC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(io.wifi.starrailexpress.content.mail.MailDeleteC2SPayload.ID,
                io.wifi.starrailexpress.content.mail.MailDeleteC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(io.wifi.starrailexpress.content.mail.MailClaimAllC2SPayload.ID,
                io.wifi.starrailexpress.content.mail.MailClaimAllC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(io.wifi.starrailexpress.content.mail.MailDeleteAllReadC2SPayload.ID,
                io.wifi.starrailexpress.content.mail.MailDeleteAllReadC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(io.wifi.starrailexpress.content.mail.MailMarkReadC2SPayload.ID,
                io.wifi.starrailexpress.content.mail.MailMarkReadC2SPayload.CODEC);

        // 实体交互方块数据包
        PayloadTypeRegistry.playS2C().register(EntityInteractionBlockPayload.OpenUI.TYPE,
                EntityInteractionBlockPayload.OpenUI.CODEC);
        PayloadTypeRegistry.playS2C().register(EntityInteractionBlockPayload.SyncBlockEntity.TYPE,
                EntityInteractionBlockPayload.SyncBlockEntity.CODEC);
        PayloadTypeRegistry.playC2S().register(EntityInteractionBlockPayload.SaveConfig.TYPE,
                EntityInteractionBlockPayload.SaveConfig.CODEC);

        // 小游戏任务点数据包
        PayloadTypeRegistry.playS2C().register(MinigameQuestPayload.OpenConfig.TYPE,
                MinigameQuestPayload.OpenConfig.CODEC);
        PayloadTypeRegistry.playS2C().register(MinigameQuestPayload.OpenGame.TYPE, MinigameQuestPayload.OpenGame.CODEC);
        PayloadTypeRegistry.playC2S().register(MinigameQuestPayload.SaveConfig.TYPE,
                MinigameQuestPayload.SaveConfig.CODEC);
        PayloadTypeRegistry.playC2S().register(MinigameQuestPayload.CompleteGame.TYPE,
                MinigameQuestPayload.CompleteGame.CODEC);
        PayloadTypeRegistry.playS2C().register(TicketPayload.OpenOfficeConfig.TYPE,
                TicketPayload.OpenOfficeConfig.CODEC);
        PayloadTypeRegistry.playS2C().register(TicketPayload.OpenOfficeShop.TYPE,
                TicketPayload.OpenOfficeShop.CODEC);
        PayloadTypeRegistry.playC2S().register(TicketPayload.SaveOfficeConfig.TYPE,
                TicketPayload.SaveOfficeConfig.CODEC);
        PayloadTypeRegistry.playC2S().register(TicketPayload.BuyTicket.TYPE, TicketPayload.BuyTicket.CODEC);
        PayloadTypeRegistry.playS2C().register(EffectGeneratorPayload.OpenConfig.TYPE,
                EffectGeneratorPayload.OpenConfig.CODEC);
        PayloadTypeRegistry.playC2S().register(EffectGeneratorPayload.SaveConfig.TYPE,
                EffectGeneratorPayload.SaveConfig.CODEC);

        // 职业轮选数据包
        PayloadTypeRegistry.playC2S().register(RoleRotationSelectC2SPacket.TYPE, RoleRotationSelectC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(RoleRotationSyncS2CPacket.TYPE, RoleRotationSyncS2CPacket.CODEC);

        // 全局战绩 / 回放查询数据包
        PayloadTypeRegistry.playC2S().register(net.exmo.sre.record.network.RecordListRequestC2SPayload.ID,
                net.exmo.sre.record.network.RecordListRequestC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(net.exmo.sre.record.network.RecordListS2CPayload.ID,
                net.exmo.sre.record.network.RecordListS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(net.exmo.sre.record.network.RecordReplayRequestC2SPayload.ID,
                net.exmo.sre.record.network.RecordReplayRequestC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(net.exmo.sre.record.network.RecordReplayS2CPayload.ID,
                net.exmo.sre.record.network.RecordReplayS2CPayload.CODEC);

        // 音乐盒网络包
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.content.musicbox.network.PlayMusicBoxS2CPayload.ID,
                io.wifi.starrailexpress.content.musicbox.network.PlayMusicBoxS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.content.musicbox.network.SyncMusicBoxS2CPayload.ID,
                io.wifi.starrailexpress.content.musicbox.network.SyncMusicBoxS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.content.musicbox.network.SelectMusicBoxC2SPayload.ID,
                io.wifi.starrailexpress.content.musicbox.network.SelectMusicBoxC2SPayload.CODEC);
        // 音乐盒抽奖网络包
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.content.musicbox.network.DrawMusicBoxLotteryC2SPayload.ID,
                io.wifi.starrailexpress.content.musicbox.network.DrawMusicBoxLotteryC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.content.musicbox.network.MusicBoxLotteryResultS2CPayload.ID,
                io.wifi.starrailexpress.content.musicbox.network.MusicBoxLotteryResultS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.content.musicbox.network.SyncLotteryTicketsS2CPayload.ID,
                io.wifi.starrailexpress.content.musicbox.network.SyncLotteryTicketsS2CPayload.CODEC);

        // CS2 开箱系统网络包
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.OpenBoxC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.OpenBoxC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.cs2.network.OpenBoxResultS2CPayload.ID,
                org.agmas.noellesroles.cs2.network.OpenBoxResultS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.cs2.network.OpenBoxBatchResultS2CPayload.ID,
                org.agmas.noellesroles.cs2.network.OpenBoxBatchResultS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.cs2.network.BoxDropS2CPayload.ID,
                org.agmas.noellesroles.cs2.network.BoxDropS2CPayload.CODEC);

        // CS2 商城网络包
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.ShopBuyC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.ShopBuyC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.ShopSellC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.ShopSellC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.BlackMarketListC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.BlackMarketListC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.BlackMarketBuyC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.BlackMarketBuyC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.BlackMarketCancelC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.BlackMarketCancelC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.cs2.network.BlackMarketSyncS2CPayload.ID,
                org.agmas.noellesroles.cs2.network.BlackMarketSyncS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.BlackMarketSyncRequestC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.BlackMarketSyncRequestC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.BlackMarketClaimC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.BlackMarketClaimC2SPayload.CODEC);

        // CS2 仓库装备网络包
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.EquipSkinC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.EquipSkinC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.EquipMusicBoxC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.EquipMusicBoxC2SPayload.CODEC);

        // 仓库：销毁物品（清理幽灵物品）
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.DestroyWarehouseItemC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.DestroyWarehouseItemC2SPayload.CODEC);

        // 仓库：收藏 / 取消收藏
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.ToggleFavoriteC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.ToggleFavoriteC2SPayload.CODEC);

        // 称号：装备 / 卸下
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.content.title.network.EquipTitleC2SPayload.ID,
                io.wifi.starrailexpress.content.title.network.EquipTitleC2SPayload.CODEC);
        // 称号：定义表同步
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.content.title.network.TitleCatalogS2CPayload.ID,
                io.wifi.starrailexpress.content.title.network.TitleCatalogS2CPayload.CODEC);

        // 物品栏垃圾桶：删除光标上拿着的物品
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.network.DeleteCarriedItemC2SPayload.ID,
                io.wifi.starrailexpress.network.DeleteCarriedItemC2SPayload.CODEC);

        // CS2 箱子预览网络包
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.BoxPreviewRequestC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.BoxPreviewRequestC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.cs2.network.BoxPreviewS2CPayload.ID,
                org.agmas.noellesroles.cs2.network.BoxPreviewS2CPayload.CODEC);

        // CS2 箱子名称配置同步
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.cs2.network.BoxConfigSyncS2CPayload.ID,
                org.agmas.noellesroles.cs2.network.BoxConfigSyncS2CPayload.CODEC);

        // CS2 商店配置同步
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.cs2.network.ShopConfigSyncS2CPayload.ID,
                org.agmas.noellesroles.cs2.network.ShopConfigSyncS2CPayload.CODEC);

        // CS2 每日商店网络包
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.DailyShopSyncRequestC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.DailyShopSyncRequestC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.cs2.network.DailyShopSyncS2CPayload.ID,
                org.agmas.noellesroles.cs2.network.DailyShopSyncS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.DailyShopBuyC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.DailyShopBuyC2SPayload.CODEC);

        // CS2 神话商店网络包
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.MythicShopBuyC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.MythicShopBuyC2SPayload.CODEC);

        // CS2 1% 当期神话饰品全服通报 & 管理员每周配额配置网络包
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.cs2.network.MythicDropAnnounceS2CPayload.ID,
                org.agmas.noellesroles.cs2.network.MythicDropAnnounceS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.MythicAdminSyncRequestC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.MythicAdminSyncRequestC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.cs2.network.MythicAdminSyncS2CPayload.ID,
                org.agmas.noellesroles.cs2.network.MythicAdminSyncS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.MythicAdminSaveC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.MythicAdminSaveC2SPayload.CODEC);
        // CS2 神话商店动态货架同步与管理员保存
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.cs2.network.MythicShopSyncS2CPayload.ID,
                org.agmas.noellesroles.cs2.network.MythicShopSyncS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.MythicShopAdminSaveC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.MythicShopAdminSaveC2SPayload.CODEC);
        // CS2 红石箱子自定义奖池管理员配置
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.cs2.network.RedstonePoolSyncS2CPayload.ID,
                org.agmas.noellesroles.cs2.network.RedstonePoolSyncS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.RedstonePoolAdminSaveC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.RedstonePoolAdminSaveC2SPayload.CODEC);
        // CS2 世界围观开箱小动画（抱箱摆弄 + 开箱连续弹出展示）
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.cs2.network.CrateInspectStateC2SPayload.ID,
                org.agmas.noellesroles.cs2.network.CrateInspectStateC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.cs2.network.CrateInspectStateS2CPayload.ID,
                org.agmas.noellesroles.cs2.network.CrateInspectStateS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.cs2.network.CrateOpenShowcaseS2CPayload.ID,
                org.agmas.noellesroles.cs2.network.CrateOpenShowcaseS2CPayload.CODEC);

        // 自定义形状粒子（服务端只发 id + 原点 + 时长 + 参数，形状由客户端生成）
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload.ID,
                io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload.CODEC);

        // 点击频率反作弊：服务端锁定左右键时通知客户端
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.network.ClickLockoutPayload.TYPE,
                io.wifi.starrailexpress.network.ClickLockoutPayload.CODEC);

        // 变形外观同步（服务端 → 客户端）
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.network.MorphSyncPayload.ID,
                io.wifi.starrailexpress.network.MorphSyncPayload.CODEC);

        // 全员公开已装备外观皮肤同步（刀/枪/球棒/手雷/帽子等，供变形/伪装职业同步目标装备皮肤）
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.network.EquippedCosmeticsSyncPayload.ID,
                io.wifi.starrailexpress.network.EquippedCosmeticsSyncPayload.CODEC);

        // 实体伪装状态同步（服务端 → 客户端）
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.network.EntityDisguiseSyncPayload.ID,
                io.wifi.starrailexpress.network.EntityDisguiseSyncPayload.CODEC);

        // 展示方块（文本 / 方块 / 物品 / 实体展示）数据包：保存后的同步复用原版方块实体更新包，不需要额外类型
        PayloadTypeRegistry.playS2C().register(io.wifi.starrailexpress.network.DisplayBlockPayload.OpenUI.TYPE,
                io.wifi.starrailexpress.network.DisplayBlockPayload.OpenUI.CODEC);
        PayloadTypeRegistry.playC2S().register(io.wifi.starrailexpress.network.DisplayBlockPayload.Save.TYPE,
                io.wifi.starrailexpress.network.DisplayBlockPayload.Save.CODEC);

        // 紧急会议系统网络包
        PayloadTypeRegistry.playS2C().register(net.exmo.sre.meeting.network.MeetingStateS2CPayload.ID,
                net.exmo.sre.meeting.network.MeetingStateS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(net.exmo.sre.meeting.network.MeetingSpeakC2SPayload.ID,
                net.exmo.sre.meeting.network.MeetingSpeakC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(net.exmo.sre.meeting.network.MeetingVoteResultS2CPayload.ID,
                net.exmo.sre.meeting.network.MeetingVoteResultS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(net.exmo.sre.meeting.network.MeetingReportC2SPayload.ID,
                net.exmo.sre.meeting.network.MeetingReportC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(net.exmo.sre.meeting.network.MeetingCooldownS2CPayload.ID,
                net.exmo.sre.meeting.network.MeetingCooldownS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(net.exmo.sre.meeting.network.MeetingSkipC2SPayload.ID,
                net.exmo.sre.meeting.network.MeetingSkipC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(net.exmo.sre.meeting.network.MeetingSkipStateS2CPayload.ID,
                net.exmo.sre.meeting.network.MeetingSkipStateS2CPayload.CODEC);

        // 公告系统网络包
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.announcement.network.AnnouncementRequestC2SPayload.ID,
                io.wifi.starrailexpress.announcement.network.AnnouncementRequestC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.announcement.network.AnnouncementSyncS2CPayload.ID,
                io.wifi.starrailexpress.announcement.network.AnnouncementSyncS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.announcement.network.AnnouncementNewS2CPayload.ID,
                io.wifi.starrailexpress.announcement.network.AnnouncementNewS2CPayload.CODEC);

        // 活动系统网络包
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.event.network.EventRequestC2SPayload.ID,
                io.wifi.starrailexpress.event.network.EventRequestC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.event.network.EventImageRequestC2SPayload.ID,
                io.wifi.starrailexpress.event.network.EventImageRequestC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.event.network.EventAdminAddC2SPayload.ID,
                io.wifi.starrailexpress.event.network.EventAdminAddC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.event.network.EventAdminRemoveC2SPayload.ID,
                io.wifi.starrailexpress.event.network.EventAdminRemoveC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.event.network.EventSyncS2CPayload.ID,
                io.wifi.starrailexpress.event.network.EventSyncS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.event.network.EventImageS2CPayload.ID,
                io.wifi.starrailexpress.event.network.EventImageS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.event.network.EventAdminFeatureC2SPayload.ID,
                io.wifi.starrailexpress.event.network.EventAdminFeatureC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.event.network.EventProgressS2CPayload.ID,
                io.wifi.starrailexpress.event.network.EventProgressS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.event.network.EventClaimC2SPayload.ID,
                io.wifi.starrailexpress.event.network.EventClaimC2SPayload.CODEC);

        // 新手教程：字幕 / 常驻提示 / 按键设置界面 / 完成确认
        PayloadTypeRegistry.playS2C().register(TutorialSubtitleS2CPayload.ID, TutorialSubtitleS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(TutorialHintS2CPayload.ID, TutorialHintS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(TutorialOpenKeybindsS2CPayload.ID,
                TutorialOpenKeybindsS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(TutorialKeybindsDoneC2SPayload.ID,
                TutorialKeybindsDoneC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(TutorialRoleIntroClosedC2SPayload.ID,
                TutorialRoleIntroClosedC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(TutorialInstinctEnabledC2SPayload.ID,
                TutorialInstinctEnabledC2SPayload.CODEC);
    }
}
