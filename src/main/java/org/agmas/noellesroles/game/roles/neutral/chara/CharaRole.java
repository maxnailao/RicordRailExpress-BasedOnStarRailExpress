package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.util.TrueFalseResult;
import java.util.function.Consumer;
import net.exmo.sre.meeting.MeetingManager;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

public final class CharaRole extends CustomWinnerRole {
    public CharaRole() {
        super(Noellesroles.id("chara"), 0xED2539, false, false, MoodType.FAKE, 600, true);
        setRoleData(CharaRoleData::new);
        setNeutrals(true);
        setDefaultMax(1);
    }

    static CharaRoleData data(Player p) {
        return p != null && SREGameWorldComponent.KEY.get(p.level()).getRole(p) instanceof CharaRole
                ? RoleData.getNullable(CharaRoleData.class, p) : null;
    }

    public static boolean fallen(Player player) {
        var d = data(player);
        return d != null && d.level >= 2;
    }

    public static boolean human(Player target) {
        var d = data(target);
        return d != null && d.level == 1;
    }

    static boolean blocked(ServerPlayer p) {
        return CharaMeta.locked(p.level()) || MeetingManager.isActive(p.serverLevel()) || RefugeeComponent.KEY.get(p.level()).isAnyRevivals;
    }

    static boolean active(ServerPlayer p) {
        var game = SREGameWorldComponent.KEY.get(p.level());
        return game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE && game.isSkillAvailable && GameUtils.isPlayerAliveAndSurvival(p)
                && !blocked(p) && !p.hasEffect(ModEffects.SAFE_TIME) && !p.hasEffect(ModEffects.USED_BANED);
    }

    static void sound(ServerPlayer p, SoundEvent event) {
        p.playNotifySound(event, SoundSource.PLAYERS, 0.8F, 1F);
    }

    static void tell(ServerPlayer p, String key) {
        p.displayClientMessage(Component.translatable("message.noellesroles.chara." + key)
                .withStyle(ChatFormatting.RED), true);
    }

    static boolean canAbsorb(ServerPlayer p, PlayerBodyEntity body) {
        var c = body.getComponent();
        return !body.isRemoved() && !body.isNonInteractable() && p.level() == body.level() && p.distanceToSqr(body) <= 9
                && !c.isFakeBody && !c.vultured && !c.isAshen() && !p.getUUID().equals(c.getKillerUuid())
                && !body.getTags().contains("noellesroles.chara_drained");
    }

    static void each(ServerLevel level, Consumer<ServerPlayer> action) {
        for (var p : level.players()) {
            try {
                action.accept(p);
            } catch (RuntimeException | LinkageError e) {
                Noellesroles.LOGGER.warn("Chara {}", p.getUUID(), e);
            }
        }
    }

    private static void cleanup(Player p) {
        var d = RoleData.getNullable(CharaRoleData.class, p);
        if (d != null) d.clearStar();
    }

    public static void register() {
        CharaSave.register();
        CharaMeta.register();
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                CharaArchiveSavedData.get(server.overworld()).sync(handler.player, CharaPackets.SyncReason.JOIN));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                CharaArchiveSavedData.get(server.overworld()).disconnect(handler.player.getUUID()));
        OnGameEnd.EVENT.register((level, game) -> {
            try {
                CharaArchiveSavedData.get(level).finish(level, game);
            } catch (RuntimeException | LinkageError e) {
                Noellesroles.LOGGER.warn("Chara 跨局档案结算失败", e);
            }
        });
        OnDeathWithBody.EVENT.register((victim, killer, reason, body) -> {
            var d = data(killer);
            if (d != null && d.level >= 7 && body != null && !body.getComponent().isAshen())
                body.setDeathReason("noellesroles:chara_overwrite");
        });
        RoleSkill.register(ModRoles.CHARA,
                RoleSkill.skill(Noellesroles.id("chara_save"), "skill.noellesroles.chara.save",
                        ctx -> CharaSave.use(ctx.player(), ctx.player().isShiftKeyDown())).noCastCCA(true).build(),
                RoleSkill.skill(Noellesroles.id("chara_reset"), "skill.noellesroles.chara.reset",
                        ctx -> CharaSave.use(ctx.player(), true)).shifted(true).noCastCCA(true).build());
        OnGameStarted.EVENT.register(level -> each(level, p -> {
            CharaArchiveSavedData.get(level).start(p);
            cleanup(p);
            var d = data(p);
            if (d != null) {
                d.scaleToRound();
                d.equip();
                d.publish();
            }
        }));
        OnGameTrueStarted.EVENT.register(level -> each(level, p -> {
            var d = data(p);
            if (d != null) {
                d.equip();
                d.publish();
            }
        }));
        OnGameEnd.EVENT.register((level, game) -> each(level, p -> {
            cleanup(p);
            var d = data(p);
            if (d != null && peaceful(p, d, io.wifi.starrailexpress.cca.SREGameRoundEndComponent.KEY
                    .get(level).getWinStatus()) && !d.peaceShown) {
                d.peaceShown = true;
                CharaPackets.play(p, CharaPackets.Scene.PEACE);
                p.playNotifySound(CharaSounds.CHARA_PACIFIST_WIN, SoundSource.MUSIC, 1, 1);
            }
        }));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> cleanup(handler.player));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> cleanup(player));
        AllowPlayerWin.EVENT.register((level, player, role, status, end, game) -> {
            if (!(role instanceof CharaRole)) return TrueFalseResult.PASS;
            var d = data(player);
            return d != null && (peaceful(player, d, status) || status == WinStatus.CUSTOM
                    && d.level == 20 && "chara".equals(end.CustomWinnerID))
                    ? TrueFalseResult.TRUE : TrueFalseResult.FALSE;
        });
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> {
            cleanup(victim);
            if (!(killer instanceof ServerPlayer p) || victim == p) return;
            var d = data(p);
            boolean rival = false;
            try {
                if (victim instanceof ServerPlayer sp && data(sp) != null)
                    CharaArchiveSavedData.get(sp.serverLevel()).killed(sp, p);
                if (d != null) rival = CharaArchiveSavedData.get(p.serverLevel()).nemesis(p, victim.getUUID());
            } catch (RuntimeException | LinkageError e) {
                Noellesroles.LOGGER.warn("Chara 宿敌记录失败 {}", p.getUUID(), e);
            }
            if (d == null) return;
            if (d.erased) return;
            d.kills++;
            d.fall(p);
            d.gain(p, rival ? 27 : 20);
            if (GameConstants.DeathReasons.KNIFE.equals(reason) && p.getMainHandItem().is(CharaItems.KNIFE)) {
                each(p.serverLevel(), viewer -> {
                    if (viewer == victim || viewer == p || viewer.distanceToSqr(victim) <= 64
                            && viewer.hasLineOfSight(victim)) {
                        CharaPackets.play(viewer, CharaPackets.Scene.SLASH);
                        sound(viewer, CharaSounds.SLASH);
                    }
                });
            }
        });
        AttackEntityCallback.EVENT.register((p, world, hand, entity, hit) -> {
            if (entity instanceof SaveStarEntity star) {
                if (p instanceof ServerPlayer sp) star.destroyByPlayer(sp);
                return InteractionResult.SUCCESS;
            }
            return p.getItemInHand(hand).is(CharaItems.KNIFE) ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((p, world, hand, entity, hit) -> {
            if (entity instanceof SaveStarEntity) return InteractionResult.SUCCESS;
            if (entity instanceof Player target && p.getItemInHand(hand).is(CharaItems.ACT)) {
                if (p instanceof ServerPlayer sp) CharaItems.spare(sp, target);
                return InteractionResult.SUCCESS;
            }
            if (entity instanceof PlayerBodyEntity body && p.isShiftKeyDown() && data(p) != null) {
                if (p instanceof ServerPlayer sp && active(sp) && data(p).level > 1 && canAbsorb(sp, body))
                    data(p).absorb(body);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }

    private static boolean peaceful(ServerPlayer p, CharaRoleData d, WinStatus status) {
        return status.isInnocentWin() && d.level == 1 && d.kills == 0 && d.spared.size() >= d.required
                && SREGameWorldComponent.KEY.get(p.level()).getPlayerKills(p.getUUID()) == 0
                && GameUtils.isPlayerAliveAndSurvival(p);
    }

    @Override public WinStatus checkWin(ServerPlayer p, WinStatus status) {
        // 只由终局计时器宣告独赢，常规判定不能抢先结束演出。
        return CharaMeta.locked(p.level()) ? WinStatus.NONE : WinStatus.NOT_MODIFY;
    }
}
