package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.AllowPlayerControlled;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameStarted;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnShieldBroken;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.agmas.noellesroles.game.roles.neutral.thief.ThiefPlayerComponent;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.WizardRoleData;
import org.agmas.noellesroles.utils.RoleUtils;

/** 仅在服务端结算跨职业交互，向参与者单独发送反馈。 */
public final class CharaCrossRole {
    private static final int RED = 0xFFFF243C;
    private static final int DURATION = 200;
    private static final Map<ServerLevel, CharaCrossRole> ROUNDS = new IdentityHashMap<>();
    private final Set<UUID> conspiracyFirstUsed = new HashSet<>();
    private final Set<UUID> refusedAt19 = new HashSet<>();
    private final Set<VoodooBinding> voodooBoundWarned = new HashSet<>();
    private final Map<UUID, Backlash> backlash = new HashMap<>();
    private final Map<UUID, UUID> controls = new HashMap<>();

    private CharaCrossRole() {}

    private static CharaCrossRole round(ServerLevel level) {
        return ROUNDS.computeIfAbsent(level, ignored -> new CharaCrossRole());
    }

    static void register() {
        OnGameStarted.EVENT.register(CharaCrossRole::reset);
        OnGameEnd.EVENT.register((level, game) -> reset(level));
        ServerWorldEvents.UNLOAD.register((server, level) -> ROUNDS.remove(level));
        ServerTickEvents.END_WORLD_TICK.register(level -> {
            var current = ROUNDS.get(level);
            if (current != null) current.tick(level);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> leave(handler.player));
        AllowPlayerControlled.EVENT.register(CharaCrossRole::allowControl);
        OnShieldBroken.EVENT.register((victim, attacker) -> {
            if (victim instanceof ServerPlayer player) onCharaDamagedBy(player, attacker);
        });
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> {
            if (victim instanceof ServerPlayer player) {
                if (reason != null && !reason.getPath().equals("poison") && !CharaRole.bypassHealth(victim, reason))
                    onCharaDamagedBy(player, killer);
                leave(player);
            }
        });
    }

    private static void reset(ServerLevel level) {
        var current = ROUNDS.remove(level);
        if (current == null) return;
        CharaRole.each(level, player -> {
            if (current.backlash.containsKey(player.getUUID())) syncBacklash(player, null);
            if (current.controls.containsKey(player.getUUID())) syncControl(player, false);
        });
    }

    private static void leave(ServerPlayer player) {
        var level = player.serverLevel();
        var current = ROUNDS.get(level);
        if (current == null) return;
        UUID id = player.getUUID();
        current.backlash.entrySet().removeIf(entry -> {
            if (!id.equals(entry.getKey()) && !id.equals(entry.getValue().chara)) return false;
            if (level.getPlayerByUUID(entry.getKey()) instanceof ServerPlayer writer) syncBacklash(writer, null);
            return true;
        });
        current.controls.entrySet().removeIf(entry -> {
            if (!id.equals(entry.getKey()) && !id.equals(entry.getValue())) return false;
            if (level.getPlayerByUUID(entry.getKey()) instanceof ServerPlayer controller) syncControl(controller, false);
            return true;
        });
    }

    public static boolean isChara(Player player) {
        return SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.CHARA);
    }

    public static boolean isLv19Chara(Player target) {
        var data = CharaRole.data(target);
        return (data != null && data.level >= 19) || CharaRole.isGenocideActive(target);
    }

    private record VoodooBinding(UUID voodoo, UUID chara) {}

    public static void onVoodooBound(ServerPlayer voodoo, Player target) {
        if (!(target instanceof ServerPlayer chara) || voodoo == chara || !isChara(chara)) return;
        var data = CharaRole.data(chara);
        if (data == null || data.level < 7 || !GameUtils.isPlayerAliveAndSurvival(chara)) return;
        var binding = new VoodooBinding(voodoo.getUUID(), chara.getUUID());
        if (!round(chara.serverLevel()).voodooBoundWarned.add(binding)) return;
        data.later(60, () -> {
            if (!chara.hasDisconnected() && GameUtils.isPlayerAliveAndSurvival(chara) && CharaRole.data(chara) == data)
                CharaPackets.say(chara, "cross.voodoo_bound_warn");
        });
    }

    /** 返回真时目标已扛住诅咒，跳过巫毒师的强制击杀。 */
    public static boolean handleVoodooTrigger(ServerPlayer voodoo, ServerPlayer target) {
        if (isLv19Chara(target)) {
            var data = CharaRole.data(target);
            if (data != null) applyVoodooDamage(target, data, Math.max(1, data.maxHp * 35 / 100));
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, false, false, true));
            CharaRole.sound(voodoo, CharaSounds.HEART_CRACK);
            CharaRole.sound(target, CharaSounds.HEART_CRACK);
            CharaPackets.play(voodoo, CharaPackets.Scene.REFUSE_LITE);
            CharaPackets.play(target, CharaPackets.Scene.REFUSE_LITE);
            CharaPackets.say(voodoo, "cross.voodoo_lv19");
            CharaPackets.say(target, "cross.voodoo_lv19_chara");
            CharaReplay.voodooRefused(voodoo, target);
            return true;
        }
        if (!isChara(target)) {
            if (CharaArchiveSavedData.get(target.serverLevel()).isSoulless(target.getUUID())) {
                CharaPackets.say(voodoo, "cross.voodoo_soulless");
                CharaPackets.say(target, "cross.voodoo_soulless_victim");
            }
            return false;
        }
        var data = CharaRole.data(target);
        if (data == null) return false;
        if (data.level <= 1) {
            if (!CharaSave.tryVoodooRefuse(target, voodoo)) return false;
            CharaRole.sound(voodoo, CharaSounds.HEART_CRACK);
            CharaPackets.say(voodoo, "cross.voodoo_frisk_refuse");
            CharaReplay.voodooRefused(voodoo, target);
            return true;
        }
        int damage = data.maxHp * 99 / 100;
        if (data.hp <= damage) {
            CharaPackets.say(voodoo, "cross.voodoo_kill");
            CharaPackets.say(target, "cross.voodoo_kill_chara");
            return false;
        }
        applyVoodooDamage(target, data, damage);
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0, false, false, true));
        CharaRole.sound(voodoo, CharaSounds.HEART_CRACK);
        CharaRole.sound(target, CharaSounds.HEART_CRACK);
        CharaPackets.play(target, CharaPackets.Scene.REFUSE_LITE);
        CharaPackets.say(voodoo, "cross.voodoo_damage");
        CharaPackets.say(target, "cross.voodoo_damage_chara");
        CharaReplay.voodooSurvived(voodoo, target);
        return true;
    }

    private static void applyVoodooDamage(ServerPlayer target, CharaRoleData data, int damage) {
        data.hp = Math.max(1, data.hp - damage);
        data.safeUntil = target.level().getGameTime() + 25;
        data.publish();
    }

    private static final class Backlash {
        final UUID chara;
        final String from, to;
        int ticks = DURATION;

        Backlash(ServerPlayer writer, ServerPlayer target) {
            chara = target.getUUID();
            from = target.getScoreboardName();
            to = writer.getScoreboardName();
        }
    }

    public static void handleConspiracyHitChara(ServerPlayer conspirator, ServerPlayer target, boolean isJiaLe) {
        conspirator.getCooldowns().addCooldown(ModItems.CONSPIRACY_PAGE, 160);
        ConfigWorldComponent.onPlayerUsedSkill(conspirator);
        var current = round(target.serverLevel());
        var data = CharaRole.data(target);
        if (isLv19Chara(target)) {
            CharaRole.sound(conspirator, CharaSounds.CUT_BUTTON);
            CharaPackets.play(conspirator, CharaPackets.Scene.REFUSE_LITE);
            CharaPackets.say(conspirator, "cross.conspirator_lv19");
            CharaPackets.say(target, "cross.conspirator_lv19_target");
            if (current.refusedAt19.add(target.getUUID())) CharaReplay.conspiracyRefused(conspirator, target);
        } else if (data == null || data.level <= 1) {
            CharaPackets.say(conspirator, "cross.conspirator_lv1");
            CharaRole.sound(conspirator, CharaSounds.GLITCH_NOISE);
            CharaPackets.say(target, "cross.conspirator_lv1_target");
        } else if (!current.conspiracyFirstUsed.add(conspirator.getUUID())) {
            CharaRole.sound(conspirator, CharaSounds.CUT_BUTTON);
            CharaPackets.say(conspirator, "cross.conspirator_repeat");
        } else {
            if (!isJiaLe) SREPlayerShopComponent.KEY.get(conspirator).addToBalance(100, MoneyFlow.IncomeType.SKILL);
            var pending = new Backlash(conspirator, target);
            current.backlash.put(conspirator.getUUID(), pending);
            syncBacklash(conspirator, pending);
            CharaRole.sound(conspirator, CharaSounds.CUT_BUTTON);
            CharaRole.sound(conspirator, CharaSounds.GLITCH_NOISE);
            CharaPackets.say(conspirator, "cross.conspirator_reverse");
            CharaPackets.say(target, "cross.conspirator_reverse_chara", pending.to);
            CharaPackets.mark(target, conspirator, 120, RED);
            CharaReplay.conspiracyRefused(conspirator, target);
        }
    }

    private static void syncBacklash(ServerPlayer writer, Backlash pending) {
        if (writer.hasDisconnected()) return;
        var tag = new CompoundTag();
        tag.putInt("conspiracyBacklashTicks", pending == null ? 0 : pending.ticks);
        if (pending != null) {
            tag.putInt("conspiracyBacklashTotal", DURATION);
            tag.putString("conspiracyFrom", pending.from);
            tag.putString("conspiracyTo", pending.to);
        }
        ServerPlayNetworking.send(writer, new CharaPackets.State(tag));
    }

    static void onCharaDamagedBy(ServerPlayer chara, Player killer) {
        if (!(killer instanceof ServerPlayer writer)) return;
        var current = ROUNDS.get(chara.serverLevel());
        if (current == null) return;
        var pending = current.backlash.get(writer.getUUID());
        if (pending == null || !pending.chara.equals(chara.getUUID())) return;
        current.backlash.remove(writer.getUUID());
        syncBacklash(writer, null);
        CharaPackets.say(writer, "cross.conspirator_break");
        CharaPackets.say(chara, "cross.conspirator_break_chara");
    }

    private void tick(ServerLevel level) {
        if (backlash.isEmpty()) return;
        backlash.entrySet().removeIf(entry -> {
            var pending = entry.getValue();
            try {
                var writer = level.getServer().getPlayerList().getPlayer(entry.getKey());
                var chara = level.getServer().getPlayerList().getPlayer(pending.chara);
                if (writer == null || writer.hasDisconnected()) return true;
                if (chara == null || chara.hasDisconnected() || !GameUtils.isPlayerAliveAndSurvival(writer)
                        || !GameUtils.isPlayerAliveAndSurvival(chara) || !isChara(chara)) {
                    syncBacklash(writer, null);
                    return true;
                }
                if (--pending.ticks > 0) {
                    if (pending.ticks % 20 == 0) syncBacklash(writer, pending);
                    return false;
                }
                syncBacklash(writer, null);
                punish(writer, chara);
            } catch (RuntimeException | LinkageError error) {
                SRE.LOGGER.warn("Chara backlash {}", entry.getKey(), error);
            }
            return true;
        });
    }

    private static void punish(ServerPlayer writer, ServerPlayer chara) {
        SREArmorPlayerComponent.KEY.get(writer).clear();
        SREWeakArmorPlayerComponent.KEY.get(writer).clear();
        var wizard = RoleData.getNullable(WizardRoleData.class, writer);
        if (wizard != null && wizard.potionShieldTicks > 0) {
            wizard.potionShieldTicks = 0;
            wizard.sync();
        }
        var psycho = SREPlayerPsychoComponent.KEY.get(writer);
        if (psycho.getArmour() > 0) psycho.setArmour(0);
        writer.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 120, 0));
        writer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 1));
        CharaPackets.mark(chara, writer, 200, RED);
        CharaRole.sound(writer, CharaSounds.HEART_CRACK);
        CharaPackets.play(writer, CharaPackets.Scene.REFUSE_LITE);
        CharaPackets.say(writer, "cross.conspirator_backlash_hit");
        CharaPackets.say(chara, "cross.conspirator_backlash_chara", writer.getScoreboardName());
    }

    public static void onConspiracyWrongOnChara(ServerPlayer writer, Player target, boolean diedFromBackfire) {
        if (diedFromBackfire) {
            CharaPackets.say(writer, "cross.conspirator_wrong_die");
            CharaReplay.conspiracyWrongDie(writer);
        } else if (target instanceof ServerPlayer chara && CharaRole.fallen(chara)) {
            chara.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, .14F, 1F);
            CharaPackets.say(chara, "cross.conspirator_wrong_chara");
        }
    }

    public static void onConspiracyMisguessedChara(ServerPlayer writer) {
        CharaPackets.say(writer, "cross.conspirator_misguess_chara");
    }

    private static boolean allowControl(Player player, Player target) {
        if (!(player instanceof ServerPlayer controller) || !(target instanceof ServerPlayer chara)
                || !isLv19Chara(chara)) return true;
        controller.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0));
        var ability = SREAbilityPlayerComponent.KEY.get(controller);
        int cooldown = GameConstants.getInTicks(0, NoellesRolesConfig.HANDLER.instance().manipulatorCooldown);
        ability.setSkillCooldown(SRE.id("manipulator_toggle_gaze"), Math.max(20, cooldown / 2));
        ability.sync();
        CharaRole.sound(controller, CharaSounds.HEART_CRACK);
        CharaPackets.play(controller, CharaPackets.Scene.REFUSE_LITE);
        CharaPackets.say(controller, "cross.manipulator_lv19_block");
        CharaPackets.say(chara, "cross.manipulator_lv19_chara");
        CharaReplay.manipulatorBlocked(controller, chara);
        return false;
    }

    public static int controlDuration(ServerPlayer controller, Player target, int duration) {
        if (!(target instanceof ServerPlayer chara)) return duration;
        if (CharaRole.human(chara)) CharaPackets.say(chara, "cross.manipulator_frisk");
        if (!CharaRole.fallen(chara)) return duration;
        round(chara.serverLevel()).controls.put(controller.getUUID(), chara.getUUID());
        syncControl(controller, true);
        return Math.max(20, duration / 2);
    }

    static boolean controlled(ServerPlayer player) {
        return InControlCCA.KEY.get(player).isControlling;
    }

    private static void syncControl(ServerPlayer controller, boolean active) {
        if (controller.hasDisconnected()) return;
        var tag = new CompoundTag();
        tag.putBoolean("manipulatorCharaActive", active);
        ServerPlayNetworking.send(controller, new CharaPackets.State(tag));
    }

    public static void stopControl(ServerLevel level, UUID controllerId, UUID hostId) {
        var current = ROUNDS.get(level);
        if (current == null || !current.controls.remove(controllerId, hostId)) return;
        var players = level.getServer().getPlayerList();
        CharaPackets.react(players.getPlayer(hostId), "cross.manipulator_end_chara");
        var controller = players.getPlayer(controllerId);
        if (controller != null) {
            syncControl(controller, false);
            CharaPackets.react(controller, "cross.manipulator_end_ctrl");
        }
    }

    public static void onRecorderGuessedChara(ServerPlayer recorder, Player target, boolean won) {
        if (!(target instanceof ServerPlayer chara) || !isChara(chara)) return;
        var data = CharaRole.data(chara);
        if (data != null && data.level >= 7) {
            CharaPackets.say(recorder, "cross.recorder_hit");
            CharaPackets.say(chara, "cross.recorder_hit_chara");
        }
        if (won) CharaReplay.recorderMeta("win");
    }

    public static void onRecorderMistake(Player target, ResourceLocation guess) {
        if (ModRoles.CHARA.identifier().equals(guess) || target != null && isChara(target)) CharaReplay.recorderMeta("die");
    }

    public static void warnSeed(Player host) {
        if (host instanceof ServerPlayer chara && CharaRole.fallen(chara)) CharaPackets.say(chara, "cross.amon_seed_warn");
    }

    public static boolean rejectParasite(ServerPlayer amon, ServerPlayer host, Set<UUID> maturedHosts) {
        if (!isLv19Chara(host)) return false;
        maturedHosts.remove(host.getUUID());
        CharaRole.sound(amon, CharaSounds.HEART_CRACK);
        CharaPackets.say(amon, "cross.amon_lv19_full");
        CharaPackets.say(host, "cross.amon_lv19_chara");
        return true;
    }

    public static void onUsurp(ServerPlayer amon, ServerPlayer host) {
        if (isChara(host) && GameUtils.isPlayerEliminated(host)) CharaPackets.say(amon, "cross.amon_usurped_chara");
    }

    public static void onPsychologistHealed(Player healer, Player target) {
        if (!(healer instanceof ServerPlayer psychologist) || !(target instanceof ServerPlayer patient)) return;
        if (CharaRole.human(patient)) CharaPackets.say(patient, "cross.psychologist_frisk");
        else if (CharaRole.fallen(patient)) {
            CharaPackets.say(psychologist, "cross.psychologist_chara");
            CharaPackets.say(patient, "cross.psychologist_chara_target");
        } else if (!isChara(patient) && CharaArchiveSavedData.get(patient.serverLevel()).isSoulless(patient.getUUID())) {
            CharaPackets.say(psychologist, "cross.psychologist_soulless");
        }
    }

    public static boolean stealChocolate(ServerPlayer thief, ServerPlayer target) {
        var inventory = target.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (!stack.is(ModItems.CHOCOLATE)) continue;
            if (!RoleUtils.insertStackInFreeSlot(thief, stack.copyWithCount(1))) {
                thief.displayClientMessage(Component.translatable("message.noellesroles.thief.inventory_full").withColor(0xFF5555), true);
                return true;
            }
            var itemName = stack.getDisplayName();
            inventory.removeItem(slot, 1);
            var component = ThiefPlayerComponent.KEY.get(thief);
            component.cooldown = ThiefPlayerComponent.ABILITY_COOLDOWN;
            component.sync();
            CharaPackets.say(thief, "cross.thief_chocolate_thief");
            CharaPackets.say(target, "cross.thief_chocolate");
            CharaPackets.mark(target, thief, 80, RED);
            SRE.REPLAY_MANAGER.recordCustomEvent(Component.translatable("replay.event.thief.steal_item",
                    GameReplayUtils.getReplayPlayerDisplayText(thief, true),
                    GameReplayUtils.getReplayPlayerDisplayText(target, true), itemName));
            return true;
        }
        return false;
    }

    public static void onThiefTouchedKnife(ServerPlayer thief, ServerPlayer target) {
        var component = ThiefPlayerComponent.KEY.get(thief);
        component.cooldown = 100;
        component.sync();
        CharaRole.sound(thief, CharaSounds.HEART_CRACK);
        thief.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 0));
        CharaPackets.say(thief, "cross.thief_knife_cut");
        CharaPackets.say(target, "cross.thief_knife_chara");
    }

    public static void onDetectiveFoundCharaClue(ServerPlayer detective) {
        detective.playNotifySound(CharaSounds.ENCOUNTER, SoundSource.PLAYERS, .3F, 1F);
        CharaPackets.say(detective, "cross.detective_clue_chara");
    }

    public static boolean wasFallenOrHijacked(ServerLevel level, UUID id) {
        return CharaMeta.wasFallen(level, id) || CharaArchiveSavedData.get(level).isSoulless(id);
    }

    public static boolean scanCorpse(ServerPlayer player, PlayerBodyEntity body, String name) {
        UUID id = body.getPlayerUuid();
        if (CharaMeta.isSettlementFrisk(player.serverLevel(), id)) {
            SRENetworkMessageUtils.sendSubtitle(player, Component.translatable("message.noellesroles.identity_scanner.result_target", Component.literal(name)));
            SRENetworkMessageUtils.sendTitle(player, CharaReplay.goldPixel("hud.noellesroles.chara.scanner_frisk"));
        } else if (wasFallenOrHijacked(player.serverLevel(), id)) {
            CharaRole.sound(player, CharaSounds.GLITCH_NOISE);
            SRENetworkMessageUtils.sendSubtitle(player, CharaReplay.crimsonPixel("message.noellesroles.chara.cross.scanner_overwritten", false));
            SRENetworkMessageUtils.sendTitle(player, CharaReplay.crimsonText(Component.literal("Chara")));
        } else return false;
        return true;
    }

    public static void onCorpseCopyRejected(ServerPlayer player, PlayerBodyEntity body, boolean isThousandFaces) {
        player.playNotifySound(CharaSounds.GLITCH_NOISE, SoundSource.PLAYERS, .22F, isThousandFaces ? .9F : 1F);
        CharaPackets.say(player, CharaMeta.isSettlementFrisk(player.serverLevel(), body.getPlayerUuid())
                ? "cross.corpse_copy_frisk" : "cross.corpse_copy_chara");
    }

    public static void onRevive(ServerPlayer necromancer, ServerPlayer revived, ResourceLocation previousRole) {
        if (!ModRoles.CHARA.identifier().equals(previousRole) || !wasFallenOrHijacked(revived.serverLevel(), revived.getUUID())) return;
        CharaPackets.say(necromancer, "cross.necromancer_revive");
        CharaPackets.say(revived, "cross.necromancer_revive_chara");
    }

    public static void onFortunetellerSave(Player target) {
        if (target instanceof ServerPlayer chara && isChara(chara)) CharaPackets.say(chara, "cross.fortuneteller_save");
    }

    public static void onSwallowed(Player target) {
        if (target instanceof ServerPlayer chara && CharaRole.fallen(chara)) CharaPackets.say(chara, "cross.pelican_swallowed");
    }

    public static void onRouletteDuel(ServerPlayer demon, ServerPlayer opponent) {
        if (isChara(demon)) CharaPackets.say(demon, "cross.roulette_duel");
        if (isChara(opponent)) CharaPackets.say(opponent, "cross.roulette_duel");
    }
}
