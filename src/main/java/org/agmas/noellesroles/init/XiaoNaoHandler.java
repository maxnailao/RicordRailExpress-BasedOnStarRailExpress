package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.event.OnTeammateKilledTeammate;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.TeamKillViolationHandler;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.roles.innocence.avenger.AvengerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.blood_feudist.BloodFeudistPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.thousand_faces.ThousandFacesPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.packet.BroadcastMessageS2CPacket;
import org.agmas.noellesroles.packet.CorruptCopSpawnS2CPacket;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.utils.RoleUtils;

/**
 * 小脑惩罚
 */
public class XiaoNaoHandler {

    public static void registerEvent() {
        TeamKillViolationHandler.registerEvent();
        OnTeammateKilledTeammate.EVENT.register((victim, killer, isInnocent, deathReason) -> {
            if (org.agmas.noellesroles.game.apocalypse.ApocalypseManager.crusadeTarget(victim)) return;
            if (GameUtils.isPlayerAliveAndSurvival(killer)) {
                if (isInnocent) {
                    // 千面人伪装成其他职业期间不触发小脑惩罚：
                    // 它实际仍是中立，只是外表/职业变成了好人，误杀好人不应被判为队友误杀。
                    ThousandFacesPlayerComponent thousandFaces = ThousandFacesPlayerComponent.KEY
                            .maybeGet(killer).orElse(null);
                    if (thousandFaces != null && thousandFaces.isActive() && thousandFaces.isDisguised()) {
                        return;
                    }
                    SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
                    if (gameWorldComponent.isRole(victim, TMMRoles.DISCOVERY_CIVILIAN)) {
                        // 跳过游客惩罚
                        return;
                    }
                    // 跳过家族成员（教父、教徒、侍卫）的惩罚——好人不应该因为打家族成员而受小脑惩罚
                    if (gameWorldComponent.getRole(victim) != null
                            && gameWorldComponent.getRole(victim).isMafiaTeam()) {
                        return;
                    }
                    // 魔术师：好人误杀魔术师不会受到小脑惩罚
                    if (gameWorldComponent.isRole(victim, ModRoles.MAGICIAN)) {
                        return;
                    }
                    // 检查是否是复仇者击杀复仇目标的凶手，如果是则不算误杀
                    if (gameWorldComponent.isRole(killer, ModRoles.AVENGER)) {
                        AvengerPlayerComponent avengerComp = ModComponents.AVENGER.get(killer);
                        if (avengerComp != null && avengerComp.killerUuid != null
                                && avengerComp.killerUuid.equals(victim.getUUID())) {
                            // 复仇者击杀的是杀死复仇目标的凶手，不算误杀
                            return;
                        }
                    }

                    if (gameWorldComponent.isRole(victim, ModRoles.VOODOO)) {
                        return;
                    }

                    // 逃票者被平民阵营玩家击杀不触发小脑惩罚，仅提示击杀者（此分支 killer 必为平民阵营）
                    if (gameWorldComponent.isRole(victim, ModRoles.TAOPIAOZHE)) {
                        killer.displayClientMessage(
                                Component.translatable("message.noellesroles.taopiaozhe.passive_hint")
                                        .withStyle(ChatFormatting.GRAY),
                                false);
                        return;
                    }

                    //检查是否是黑警击杀，黑警击杀不算误杀
                    if (gameWorldComponent.isRole(killer, ModRoles.CORRUPT_COP)) {
                        return;
                    }
                    // 小脑(误杀)惩罚写这里
                    TeamKillViolationHandler.handle(victim, killer, isInnocent, deathReason);
                    boolean punished = false;
                    if (NoellesRolesConfig.HANDLER.instance().accidentalKillPunishment) {
                        if (isXiaoNaoReason(deathReason)) {
                            punished = true;
                            // 排行榜统计：与真正执行惩罚的位置同步，所以
                            // 逃票者/家族/疯狂魔术师/复仇者等“不算误杀”的分支不会计入
                            io.wifi.starrailexpress.api.replay.board.XiaoNaoBoardStats.record(victim, killer);
                            // 被误杀的一方：补偿一张平民卡
                            io.wifi.starrailexpress.progression.DeathRewardService.grantMisKilledCivilian(victim);

                            // 先结算误杀者死亡（含恋人连带死亡），再检查是否仍有存活的腐败修饰符警察可转变为黑警
                            GameUtils.killPlayer(killer, true, null, Noellesroles.id("shot_innocent"));
                            handleCorruptionModifier(victim, killer, gameWorldComponent);
                            // 仇杀客事件：误杀发生时强化仇杀客
                            for (ServerPlayer player : victim.serverLevel().players()) {
                                if (gameWorldComponent.isRole(player, ModRoles.BLOOD_FEUDIST)) {
                                    BloodFeudistPlayerComponent bfComp = ModComponents.BLOOD_FEUDIST.get(player);
                                    if (bfComp != null) {
                                        bfComp.onAccidentalKill();
                                    }
                                }
                            }
                        }
                    }
                    // 西部牛仔误杀惩罚（不影响红海军）。
                    // 牛仔已改为左轮手枪起手（德林加手枪已移除），所以这里认左轮的 death reason。
                    // 同时保留 derringer_shot：牛仔若在特殊模式捡到德林加，惩罚口径保持一致。
                    //
                    // ★ 决斗例外：决斗是牛仔主动发起的合法对决，被拉进来的人本来就可能是平民，
                    //   打中他是**规则内的胜负判定**，不算"误杀"。所以只要任一方处于决斗领域
                    //   （或死亡原因就是决斗处决），一律不触发惩罚 —— 否则赢一场就理智掉光。
                    if (!punished && gameWorldComponent.isRole(killer, ModRoles.NIUZAI_JUEDOUBA)
                            && (deathReason.getPath().equals("revolver_shot")
                                    || deathReason.getPath().equals("derringer_shot"))
                            && !org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager
                                    .isDuelRelated(killer, victim, deathReason)) {
                        if (NoellesRolesConfig.HANDLER.instance().accidentalKillPunishment) {
                            io.wifi.starrailexpress.api.replay.board.XiaoNaoBoardStats.record(victim, killer);
                            io.wifi.starrailexpress.progression.DeathRewardService.grantMisKilledCivilian(victim);
                            GameUtils.killPlayer(killer, true, null, Noellesroles.id("shot_innocent"));
                            handleCorruptionModifier(victim, killer, gameWorldComponent);
                            for (ServerPlayer player : victim.serverLevel().players()) {
                                if (gameWorldComponent.isRole(player, ModRoles.BLOOD_FEUDIST)) {
                                    BloodFeudistPlayerComponent bfComp = ModComponents.BLOOD_FEUDIST.get(player);
                                    if (bfComp != null) {
                                        bfComp.onAccidentalKill();
                                    }
                                }
                            }
                        }
                    }
                }
            }
        });
    }

    public static boolean isXiaoNaoReason(ResourceLocation deathReason) {
        return deathReason.getPath().equals("strife_greatsword")
                || deathReason.getPath().equals("dianxue")
                || deathReason.getPath().equals("revolver_shot")
                || deathReason.getPath().equals("fall_damage")
                || deathReason.getPath().equals("cant_swim_drowned")
                || deathReason.getPath().equals("swim_in_lava")
                || deathReason.getPath().equals("general_attack")
                || deathReason.getPath().equals("sniper_rifle")
                || deathReason.getPath().equals("nunchuck_hit")
                || deathReason.getPath().equals("bat_hit")
                || deathReason.getPath().equals("scarlet_perception_sword")
                || deathReason.getPath().equals("gun_shot")
                || deathReason.getPath().equals("hoan_meirin_attack")
                || deathReason.getPath().equals("arrow")
                || deathReason.getPath().equals("hunt_arrow")
                || deathReason.getPath().equals("trident")
                || deathReason.getPath().equals("knife_stab")
                || deathReason.getPath().equals("stalker_knife")
                || deathReason.getPath().equals("knife")
                || deathReason.getPath().equals("fell_out_of_train")
                || deathReason.getPath().equals("poison")
                || deathReason.getPath().equals("throwing_knife")
                || deathReason.getPath().equals("throwing_axe")
                || deathReason.getPath().equals("bowen")
                || deathReason.getPath().equals("baton_kill")
                || deathReason.getPath().equals("fire_axe")
                || deathReason.getPath().equals("ninja_knife")
                || deathReason.getPath().equals("ninja_shuriken")
                || deathReason.getPath().equals("short_shotgun")
                || deathReason.getPath().equals("grenade")
                || deathReason.getPath().equals("zero_one_five_shot")
                || deathReason.getPath().equals("incinerator_pushed")
                || deathReason.getPath().equals("manhole_suffocation")
                || deathReason.getPath().equals("stalactite_impale")
                || deathReason.getPath().equals("flamethrower_burned")
                || deathReason.getPath().equals("boulder_crush")
                || deathReason.getPath().equals("wizard_fire_arrow")
                || deathReason.getPath().equals("wizard_fireball")
                || deathReason.getPath().equals("undead_infection")
                || deathReason.getPath().equals("silenced_pistol_shot");
    }

    private static void handleCorruptionModifier(ServerPlayer xiaoNaoVictim, ServerPlayer xiaoNaoKiller,
            SREGameWorldComponent gameWorldComponent) {
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(xiaoNaoKiller.level());
        // 如果受害者有恋人，受害者即将完成死亡，恋人也将随之殉情，同样不应转变黑警
        java.util.UUID victimLoverUuid = null;
        if (xiaoNaoVictim != null) {
            try {
                var lovers = pro.fazeclan.river.stupid_express.modifier.lovers.cca.LoversComponent.KEY
                        .maybeGet(xiaoNaoVictim).orElse(null);
                if (lovers != null && lovers.getLover() != null) {
                    victimLoverUuid = lovers.getLover();
                }
            } catch (Throwable ignored) {
            }
        }

        for (ServerPlayer p : xiaoNaoKiller.serverLevel().getServer().getPlayerList().getPlayers()) {
            // 自己小脑了别人：自己会因小脑死亡，不应转变也不应全体通报
            if (p.getUUID().equals(xiaoNaoKiller.getUUID())) continue;
            // 别人给自己小脑了：OnTeammateKilledTeammate 触发时受害者尚未执行最终死亡结算，必须显式排除
            if (xiaoNaoVictim != null && p.getUUID().equals(xiaoNaoVictim.getUUID())) continue;
            // 受害者的恋人即将连带死亡，也不应转变
            if (victimLoverUuid != null && p.getUUID().equals(victimLoverUuid)) continue;
            if (TraitorAndModifiers.CORRUPTION_TRIGGERED.contains(p.getUUID())) continue;
            // 已死亡/濒死/旁观的玩家即使拥有腐败修饰符也不应转变为黑警或全图通报
            if (!GameUtils.isPlayerAliveAndSurvival(p) || !p.isAlive() || p.isDeadOrDying() || p.isSpectator()) continue;
            if (!modifiers.isModifier(p.getUUID(), TraitorAndModifiers.CORRUPTION)) continue;

            TraitorAndModifiers.CORRUPTION_TRIGGERED.add(p.getUUID());

            RoleUtils.clearAllSatisfiedItems(p, TMMItemTags.GUNS);

            RoleUtils.changeRole(p, ModRoles.CORRUPT_COP);
            RoleUtils.sendWelcomeAnnouncement(p, ModRoles.CORRUPT_COP);

            modifiers.removeModifier(p.getUUID(), TraitorAndModifiers.CORRUPTION);

            for (ServerPlayer target : xiaoNaoKiller.serverLevel().getServer().getPlayerList().getPlayers()) {
                boolean isSelf = target.getUUID().equals(p.getUUID());
                ServerPlayNetworking.send(target, new BroadcastMessageS2CPacket(
                        Component.translatable("modifier.noellesroles.corruption.trigger")
                                .withStyle(ChatFormatting.YELLOW)));
                ServerPlayNetworking.send(target, new CorruptCopSpawnS2CPacket(isSelf));
            }
            break;
        }
    }

}
