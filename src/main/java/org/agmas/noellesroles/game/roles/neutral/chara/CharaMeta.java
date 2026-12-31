package org.agmas.noellesroles.game.roles.neutral.chara;

import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilSessions;
import org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager;
import org.agmas.noellesroles.content.item.GroselleJourneyManager;
import org.agmas.noellesroles.game.roles.killer.warlock.WarlockDomainManager;
import org.agmas.noellesroles.game.roles.neutral.kidnapper.KidnappedCCA;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.Noellesroles;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.apocalypse.SeventhSealManager;
import org.agmas.noellesroles.game.moment.*;
import org.agmas.noellesroles.init.*;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.utils.RoleUtils;

import static org.agmas.noellesroles.game.moment.MomentType.CHARA_JUDGEMENT;
import static org.agmas.noellesroles.game.roles.neutral.chara.CharaRole.*;

/** 每个对局独立保存不可被 LOAD 回滚的次数和效果。 */
public final class CharaMeta {
    static final Map<Level, CharaMeta> ROUNDS = new IdentityHashMap<>();
    private static final class NativeRefugeeTrack {
        boolean revivedAsLooseEnd, killedAsLooseEnd, rewindSpoken;
    }
    private final Map<UUID, NativeRefugeeTrack> nativeCharaRefugees = new HashMap<>();
    private static final Map<ServerLevel, Set<UUID>> NATIVE_REFUGEES_AT_END = new IdentityHashMap<>();
    private record NativeLine(long due, UUID player, String key) {}
    private final PriorityQueue<NativeLine> nativeLines = new PriorityQueue<>(Comparator.comparingLong(NativeLine::due));

    private void nativeLine(ServerPlayer player, int delay, String key) {
        nativeLines.add(new NativeLine(player.level().getGameTime() + delay, player.getUUID(), key));
    }

    public static void onNativeCharaRefugeeDeath(ServerPlayer player, CharaRoleData data) {
        if (player == null || data == null || data.refugeeHijack) return;
        var round = round(player.serverLevel());
        round.nativeCharaRefugees.put(player.getUUID(), new NativeRefugeeTrack());
        if (data.level >= 2) {
            var tag = new CompoundTag();
            tag.putBoolean("nativeCharaRefugeeCountdown", true);
            ServerPlayNetworking.send(player, new CharaPackets.State(tag));
        }
        round.nativeLine(player, 25, data.soulless && data.level >= 2 ? "refugee_self.death_soulless"
                : data.level >= 19 ? "refugee_self.death_genocide"
                : data.level >= 2 ? "refugee_self.death_fallen" : "refugee_self.death_frisk");
    }

    public static void onNativeCharaRefugeeCancelled(ServerPlayer player) {
        if (player == null) return;
        var round = ROUNDS.get(player.level());
        var track = round == null ? null : round.nativeCharaRefugees.get(player.getUUID());
        if (track == null || track.revivedAsLooseEnd) return;
        round.nativeCharaRefugees.remove(player.getUUID());
        if (!player.hasDisconnected()) {
            var tag = new CompoundTag();
            tag.putBoolean("nativeCharaRefugeeCountdown", false);
            ServerPlayNetworking.send(player, new CharaPackets.State(tag));
        }
    }

    public static void onNativeCharaRevivedAsLooseEnd(ServerPlayer player) {
        var round = ROUNDS.get(player.level());
        var track = round == null ? null : round.nativeCharaRefugees.get(player.getUUID());
        if (track == null || track.revivedAsLooseEnd) return;
        track.revivedAsLooseEnd = true;
        var tag = new CompoundTag();
        tag.putBoolean("nativeCharaRefugeeCountdown", false);
        tag.putBoolean("charaRefugeeExperienced", true);
        ServerPlayNetworking.send(player, new CharaPackets.State(tag));
        round.nativeLine(player, 30, "refugee_self.awaken");
    }

    public static void onNativeCharaLooseEndKill(ServerPlayer killer) {
        var round = ROUNDS.get(killer.level());
        var track = round == null ? null : round.nativeCharaRefugees.get(killer.getUUID());
        if (track == null || !track.revivedAsLooseEnd || track.killedAsLooseEnd
                || !ModRoles.isLooseEndVariant(SREGameWorldComponent.KEY.get(killer.level()).getRole(killer))) return;
        track.killedAsLooseEnd = true;
        round.nativeLine(killer, 16, "refugee_self.loose_kill");
    }

    public static void onNativeCharaLooseEndRewind(ServerLevel level) {
        var round = ROUNDS.get(level);
        if (round == null) return;
        each(level, p -> {
            var track = round.nativeCharaRefugees.get(p.getUUID());
            if (track != null && track.revivedAsLooseEnd && !track.rewindSpoken) {
                track.rewindSpoken = true;
                round.nativeLine(p, 20, "refugee_self.rewind");
            }
        });
    }

    public static boolean wasNativeCharaRevivedAsLooseEnd(ServerLevel level, UUID id) {
        var round = ROUNDS.get(level);
        var track = round == null ? null : round.nativeCharaRefugees.get(id);
        return track != null && track.revivedAsLooseEnd || NATIVE_REFUGEES_AT_END.getOrDefault(level, Set.of()).contains(id);
    }

    private void tickNativeLines(ServerLevel level) {
        while (!nativeLines.isEmpty() && nativeLines.peek().due() <= level.getGameTime()) {
            var line = nativeLines.remove();
            var player = level.getServer().getPlayerList().getPlayer(line.player());
            if (player == null || player.hasDisconnected() || player.level() != level) continue;
            try {
                CharaPackets.say(player, line.key());
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Chara 难民对话发送失败 {}", line.player(), error);
            }
        }
    }

    final CharaPeaceManager peace = new CharaPeaceManager();
    final CharaVisionManager vision = new CharaVisionManager(this);
    int knifeRevision;
    final Map<UUID, Long> vulnerableUntil = new HashMap<>();
    private final Set<UUID> fallenPlayers = new HashSet<>();
    static final Map<ServerLevel, Set<UUID>> PACIFIED_AT_END = new IdentityHashMap<>();
    private static final Map<ServerLevel, Set<UUID>> FALLEN_AT_END = new IdentityHashMap<>();
    private static final Set<UUID> COMMAND_FORCED_CHARA = new HashSet<>();

    public static void onRoleForcedByCommand(ServerPlayer executor, ServerPlayer target, SRERole previousRole, SRERole newRole) {
        if (target == null || target.hasDisconnected()) return;
        if (newRole == ModRoles.CHARA) {
            COMMAND_FORCED_CHARA.add(target.getUUID());
            if (executor == null || executor == target) {
                CharaPackets.say(target, "meta.cmd_force_self");
            } else {
                if (!executor.hasDisconnected()) CharaPackets.say(executor, "meta.cmd_force_other", target.getScoreboardName());
                CharaPackets.say(target, "meta.cmd_force_target", executor.getScoreboardName());
            }
        } else if (previousRole == ModRoles.CHARA) {
            COMMAND_FORCED_CHARA.remove(target.getUUID());
            var listener = executor != null && !executor.hasDisconnected() ? executor : target;
            CharaPackets.say(listener, "meta.cmd_force_cancel");
        }
    }

    public static void onRoleReassigned(ServerPlayer target, SRERole oldRole, SRERole newRole) {
        if (target == null || target.hasDisconnected()) return;
        if (newRole == ModRoles.CHARA) {
            if (RefugeeComponent.KEY.get(target.level()).isHijacker(target.getUUID())) return;
            noteChara(target);
            COMMAND_FORCED_CHARA.remove(target.getUUID());
            CharaPackets.say(target, "meta.cmd_change_in");
        } else if (oldRole == ModRoles.CHARA) {
            CharaPackets.say(target, "meta.cmd_change_out");
        }
    }

    static boolean consumeCommandForced(UUID id) {
        return id != null && COMMAND_FORCED_CHARA.remove(id);
    }

    static void clearCommandForced(UUID id) {
        if (id != null) COMMAND_FORCED_CHARA.remove(id);
    }

    static void clearAllCommandForced() {
        COMMAND_FORCED_CHARA.clear();
    }

    static void markFallen(ServerPlayer player) {
        if (player != null) round(player.serverLevel()).fallenPlayers.add(player.getUUID());
    }

    public static boolean wasFallen(ServerLevel level, UUID id) {
        if (level == null || id == null) return false;
        var current = ROUNDS.get(level);
        return current != null && current.fallenPlayers.contains(id)
                || FALLEN_AT_END.getOrDefault(level, Set.of()).contains(id)
                || CharaRole.fallen(level.getServer().getPlayerList().getPlayer(id));
    }

    public static boolean isSettlementFrisk(ServerLevel level, UUID id) {
        if (level == null || id == null) return false;
        var online = level.getServer().getPlayerList().getPlayer(id);
        var d = CharaRole.data(online);
        if (d != null) return d.level < 2;
        var round = ROUNDS.get(level);
        if (round != null && round.fallenPlayers.contains(id)) return false;
        return !FALLEN_AT_END.getOrDefault(level, Set.of()).contains(id);
    }

    private boolean nativeCharaPresent;
    private long nextHijackBell;

    static void noteChara(ServerPlayer player) {
        if (!RefugeeComponent.KEY.get(player.level()).isHijacker(player.getUUID()))
            round(player.serverLevel()).nativeCharaPresent = true;
    }

    public static boolean nativeCharaPresent(ServerLevel level) {
        var round = ROUNDS.get(level);
        return round != null && round.nativeCharaPresent;
    }

    public static void hijackOmen(ServerPlayer player, long due) {
        var tag = new CompoundTag();
        tag.putBoolean("refugeeHijackOmen", due > 0);
        tag.putLong("refugeeHijackDueTick", due);
        ServerPlayNetworking.send(player, new CharaPackets.State(tag));
    }

    public static void whisper(ServerPlayer player, boolean late) {
        CharaPackets.say(player, late ? "refugee_omen_late" : "refugee_omen_early");
    }

    public static void beginRefugeeHijackGenocide(ServerPlayer player, CharaRoleData d) {
        d.refugeeHijack = d.soulless = true;
        d.changeLevel(19);
        d.souls = d.threshold;
        d.genocideActMode = CharaPackets.GenocideChoice.CHECK;
        d.eraseSingle = false;
        d.equip();
        player.getInventory().selected = 0;
        player.connection.send(new ClientboundSetCarriedItemPacket(0));
        CharaReplay.hijack(player, "start");
        advance(player, d, 18);
        d.publish();
    }

    public static void interceptMeetingDuringHijack(ServerLevel level, ServerPlayer reporter) {
        var round = round(level);
        var message = Component.translatable("message.noellesroles.chara.hijack_nobody")
                .withStyle(style -> style.withFont(Noellesroles.id("ut_pixel")).withColor(0xFF3047));
        if (level.getGameTime() < round.nextHijackBell) {
            reporter.displayClientMessage(message, true);
            return;
        }
        round.nextHijackBell = level.getGameTime() + 60;
        round.cutBell(level, reporter.getEyePosition());
        each(level, p -> p.displayClientMessage(message, true));
    }

    static CharaMeta round(ServerLevel level) {
        return ROUNDS.computeIfAbsent(level, ignored -> new CharaMeta());
    }

    static void markRecentKill(ServerLevel level, UUID id, int ticks) {
        CharaPeaceManager.markRecentKill(level, id, ticks);
    }

    static void markRecentBody(ServerLevel level, UUID id, int ticks) {
        CharaPeaceManager.markRecentBody(level, id, ticks);
    }

    static boolean hasRecentKill(ServerLevel level, UUID id) {
        return CharaPeaceManager.hasRecentKill(level, id);
    }

    static boolean hasRecentBody(ServerLevel level, UUID id) {
        return CharaPeaceManager.hasRecentBody(level, id);
    }

    static void grantSaveImmunity(ServerPlayer player, int ticks) {
        CharaPeaceManager.grantSaveImmunity(player, ticks);
    }

    static boolean isSaveImmune(ServerLevel level, UUID id) {
        return CharaPeaceManager.isSaveImmune(level, id);
    }

    private static void syncPacifiedToKillers(ServerLevel level) {
        CharaPeaceManager.syncPacifiedToKillers(level);
    }

    private static java.util.function.Predicate<Player> localPacified = player -> false;

    public static void setLocalPacifiedProbe(java.util.function.Predicate<Player> probe) {
        localPacified = probe;
    }

    public static boolean isPacified(Level level, Player player) {
        if (level != null && level.isClientSide) return localPacified.test(player);
        return CharaPeaceManager.isPacified(level, player);
    }

    public static boolean hasPacified(ServerLevel level) {
        return CharaPeaceManager.hasPacified(level);
    }

    public static boolean checkBeforeSettlement(ServerLevel level) {
        var round = ROUNDS.get(level);
        if (round == null || !round.running || round.owner == null || paused(level)) return false;
        var data = data(round.owner);
        if (data != null && GameUtils.isPlayerAliveAndSurvival(round.owner)) round.checkJudgement(level, data);
        return locked(level);
    }

    static boolean wasPacified(ServerLevel level, Player player) {
        return CharaPeaceManager.wasPacified(level, player);
    }

    public static boolean pacify(ServerLevel level, ServerPlayer target, ServerPlayer frisk) {
        return CharaPeaceManager.pacify(level, target, frisk);
    }

    public static boolean disarmed(Player player) {
        return CharaPeaceManager.disarmed(player);
    }

    static void calm(ServerPlayer owner, ServerPlayer target) {
        CharaPeaceManager.calm(owner, target);
    }

    static void protect(ServerPlayer owner, ServerPlayer target) {
        CharaPeaceManager.protect(owner, target);
    }

    static void withdraw(ServerPlayer owner) {
        CharaPeaceManager.withdraw(owner);
    }

    static boolean hasWard(ServerPlayer target) {
        return CharaPeaceManager.hasWard(target);
    }

    private static boolean saveLife(Player victim, Player killer) {
        return CharaPeaceManager.saveLife(victim, killer);
    }

    private static boolean canWake(ServerLevel level, ServerPlayer rescuer, ServerPlayer pacified) {
        return CharaPeaceManager.canWake(level, rescuer, pacified);
    }

    private static void touchWake(ServerLevel level, ServerPlayer rescuer, ServerPlayer pacified) {
        CharaPeaceManager.touchWake(level, rescuer, pacified);
    }

    private void tickPeace(ServerLevel level) {
        peace.tickPeace(level);
    }

    private static final ResourceLocation ERASE_SLASH = Noellesroles.id("chara_erase_slash");
    private record PendingSlash(ServerPlayer caster, CharaPackets.Slash slash) {}
    private record PreyMark(UUID ownerId, long until) {}
    public static final int SLOT_BREAK_SHOP_TICKS = 11 * 20;

    private static final class BrokenSlot {
        final int slot, alt;
        final long until;
        final boolean keyItem;
        ItemStack releasedKnife = ItemStack.EMPTY;
        long releasedAt;

        BrokenSlot(int slot, int alt, long until, boolean keyItem) {
            this.slot = slot;
            this.alt = alt;
            this.until = until;
            this.keyItem = keyItem;
        }
    }
    private final Map<UUID, PreyMark> preyMarks = new HashMap<>();
    private final Map<UUID, BrokenSlot> brokenSlots = new HashMap<>();
    private Vec3 armedBellPos;
    private final Map<UUID, Long> cuts = new HashMap<>();
    final Map<UUID, Judge> judges = new HashMap<>();
    ServerPlayer owner;
    private final Map<UUID, PendingSlash> pendingSlashes = new HashMap<>();
    private int publicTier;
    private boolean lv13DreadAnnounced, lastJudgeAnnounced;

    // 原版通知音不经过客户端对白开关，按连接记录是否接收氛围心跳。
    private static final Set<UUID> HEARTBEAT_LISTENERS = new HashSet<>();

    static void setHeartbeatEnabled(ServerPlayer player, boolean enabled) {
        if (enabled) HEARTBEAT_LISTENERS.add(player.getUUID());
        else HEARTBEAT_LISTENERS.remove(player.getUUID());
    }

    static void heartbeat(ServerPlayer viewer, float volume, float pitch) {
        if (HEARTBEAT_LISTENERS.contains(viewer.getUUID()))
            viewer.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, volume, pitch);
    }

    private record KillerAlert(UUID charaId, double initialDist, long expireAt) {}
    private final Set<UUID> killerInstinctOn = new HashSet<>();
    private final Map<UUID, Integer> killerNearTicks = new HashMap<>();
    private final Map<UUID, Long> killerNearCd = new HashMap<>();
    private final Map<UUID, Long> killerInstinctCd = new HashMap<>();
    private final Map<UUID, Integer> killerInstinctCount = new HashMap<>();
    private final Map<UUID, Long> killerHitCd = new HashMap<>();
    private final Map<UUID, Long> killerParryCd = new HashMap<>();
    private final Map<UUID, Long> killerDangerCd = new HashMap<>();
    private boolean killerCharaExposed;
    private final Map<UUID, KillerAlert> killerFleeWatch = new HashMap<>();
    private final Map<UUID, Long> charaFledCommentCd = new HashMap<>();

    static boolean isEligibleKiller(ServerLevel level, ServerPlayer player) {
        if (player == null || player.hasDisconnected() || player.serverLevel() != level
                || !GameUtils.isPlayerAliveAndSurvival(player)) return false;
        var game = SREGameWorldComponent.KEY.get(level);
        return game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && game.isKillerTeam(player) && !(game.getRole(player) instanceof CharaRole)
                && !isPacified(level, player) && !locked(level) && !round(level).running;
    }

    static void setKillerInstinct(ServerPlayer player, boolean enabled) {
        var level = player.serverLevel();
        if (enabled && isEligibleKiller(level, player)) round(level).killerInstinctOn.add(player.getUUID());
        else {
            var round = ROUNDS.get(level);
            if (round != null) round.killerInstinctOn.remove(player.getUUID());
        }
    }

    private void forgetKiller(UUID id) {
        killerInstinctOn.remove(id);
        killerNearTicks.remove(id);
        killerFleeWatch.remove(id);
    }

    static void onKillerHitSurvived(ServerPlayer player, ServerPlayer attacker, CharaRoleData data) {
        var level = player.serverLevel();
        if (data.level < 2 || data.level >= 19 || !isEligibleKiller(level, attacker)) return;
        attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 0, false, false, true));
        var round = round(level);
        long now = level.getGameTime();
        UUID id = attacker.getUUID();
        if (now >= round.killerHitCd.getOrDefault(id, 0L)) {
            round.killerHitCd.put(id, now + 360);
            attacker.playNotifySound(CharaSounds.HEART_CRACK, SoundSource.PLAYERS, .55F, .85F);
            CharaPackets.say(attacker, "killer_hit_survived");
        }
        round.notifyKillerAlliesFirstExposure(level, attacker);
    }

    static void onKillerParried(ServerPlayer player, ServerPlayer attacker, CharaRoleData data) {
        var level = player.serverLevel();
        if (data.level < 2 || data.level >= 19 || !isEligibleKiller(level, attacker)) return;
        var round = round(level);
        long now = level.getGameTime();
        UUID id = attacker.getUUID();
        if (now >= round.killerParryCd.getOrDefault(id, 0L)) {
            round.killerParryCd.put(id, now + 360);
            CharaPackets.say(attacker, "killer_parried");
        }
        round.notifyKillerAlliesFirstExposure(level, attacker);
    }

    private void notifyKillerAlliesFirstExposure(ServerLevel level, ServerPlayer attacker) {
        if (killerCharaExposed) return;
        killerCharaExposed = true;
        each(level, ally -> {
            if (ally == attacker || !isEligibleKiller(level, ally)) return;
            heartbeat(ally, .24F, .62F);
            CharaPackets.say(ally, "killer_ally_warn");
        });
    }

    private static boolean facing(ServerPlayer viewer, ServerPlayer target, double threshold) {
        return viewer.getLookAngle().normalize().dot(target.getEyePosition().subtract(viewer.getEyePosition()).normalize()) >= threshold;
    }

    private static boolean threatening(ServerPlayer chara, CharaRoleData data, long now) {
        return data.guardUntil > now
                || chara.isUsingItem() && chara.getUseItem().is(CharaItems.KNIFE) && CharaItems.awakened(chara.getUseItem())
                || chara.getMainHandItem().is(CharaItems.CUT) && data.genocideActMode == CharaPackets.GenocideChoice.ERASE;
    }

    private void tickKillerAlerts(ServerLevel level, long now) {
        var charas = new LinkedHashMap<ServerPlayer, CharaRoleData>();
        if (hasChara) each(level, player -> {
            var d = data(player);
            if (d != null && d.level >= 7 && d.level < 19 && !player.hasDisconnected()
                    && GameUtils.isPlayerAliveAndSurvival(player)) charas.put(player, d);
        });
        if (charas.isEmpty()) {
            killerNearTicks.clear();
            killerFleeWatch.clear();
            return;
        }
        each(level, killer -> {
            if (!isEligibleKiller(level, killer)) {
                forgetKiller(killer.getUUID());
                return;
            }
            // 先结算旧观察窗，避免同一刻的新预警覆盖刚达成的撤离。
            checkKillerFlee(killer, charas, now);
            scanKiller(killer, charas, now);
        });
    }

    private void scanKiller(ServerPlayer killer, Map<ServerPlayer, CharaRoleData> charas, long now) {
        UUID id = killer.getUUID();
        boolean dangerReady = now >= killerDangerCd.getOrDefault(id, 0L);
        boolean scanning = killerInstinctOn.contains(id) && killerInstinctCount.getOrDefault(id, 0) < 2
                && now >= killerInstinctCd.getOrDefault(id, 0L);
        ServerPlayer danger = null, swept = null, nearest = null;
        double bestDistSq = Double.POSITIVE_INFINITY;
        for (var entry : charas.entrySet()) {
            var chara = entry.getKey();
            var d = entry.getValue();
            double distSq = killer.distanceToSqr(chara);
            if (distSq > 256) continue;
            double height = Math.abs(killer.getY() - chara.getY());
            if (dangerReady && danger == null && d.level >= 13 && distSq <= 100 && threatening(chara, d, now)
                    && facing(chara, killer, .72) && chara.hasLineOfSight(killer)) danger = chara;
            if (scanning && swept == null && height <= 4.5 && facing(killer, chara, .88)) swept = chara;
            if (height <= 4 && distSq <= (d.level >= 13 ? 256 : 144) && distSq < bestDistSq) {
                nearest = chara;
                bestDistSq = distSq;
            }
        }
        if (nearest == null) killerNearTicks.remove(id);
        else killerNearTicks.merge(id, 10, Integer::sum);

        // 同一轮采样只发送最高优先级的预警，低优先级不消耗次数或冷却。
        if (danger != null) {
            killerDangerCd.put(id, now + 900);
            killerNearCd.merge(id, now + 400, Math::max);
            alertKiller(killer, danger, now, "killer_danger_close", .34F, .66F);
        } else if (swept != null) {
            killerInstinctCount.merge(id, 1, Integer::sum);
            killerInstinctCd.put(id, now + 1300);
            alertKiller(killer, swept, now, "killer_instinct_chill", .22F, .65F);
        } else if (nearest != null && killerNearTicks.get(id) >= 30 && now >= killerNearCd.getOrDefault(id, 0L)) {
            killerNearTicks.remove(id);
            killerNearCd.put(id, now + 1200);
            alertKiller(killer, nearest, now, "killer_sense_near", .26F, .74F);
        }
    }

    private void alertKiller(ServerPlayer killer, ServerPlayer chara, long now, String key, float volume, float pitch) {
        heartbeat(killer, volume, pitch);
        CharaPackets.say(killer, key);
        killerFleeWatch.put(killer.getUUID(), new KillerAlert(chara.getUUID(), Math.sqrt(killer.distanceToSqr(chara)), now + 80));
    }

    private void checkKillerFlee(ServerPlayer killer, Map<ServerPlayer, CharaRoleData> charas, long now) {
        UUID id = killer.getUUID();
        var alert = killerFleeWatch.get(id);
        if (alert == null) return;
        if (now > alert.expireAt() || !(killer.serverLevel().getPlayerByUUID(alert.charaId()) instanceof ServerPlayer chara)
                || !charas.containsKey(chara)) {
            killerFleeWatch.remove(id);
            return;
        }
        if (Math.sqrt(killer.distanceToSqr(chara)) < alert.initialDist() + 5) return;
        killerFleeWatch.remove(id);
        if (now >= charaFledCommentCd.getOrDefault(alert.charaId(), 0L) && facing(chara, killer, .50)
                && chara.hasLineOfSight(killer) && chara.getRandom().nextFloat() < .75F) {
            CharaPackets.say(chara, "chara_killer_fled");
            charaFledCommentCd.put(alert.charaId(), now + 1200);
        }
    }

    private void sendAtmosphere(ServerPlayer player) {
        var tag = new CompoundTag();
        tag.putInt("charaTier", publicTier);
        tag.putBoolean("bellCut", bells > 0);
        ServerPlayNetworking.send(player, new CharaPackets.State(tag));
    }

    private void updateAtmosphere(ServerLevel level, int tier) {
        if (tier == publicTier) return;
        publicTier = tier;
        each(level, this::sendAtmosphere);
    }

    private static int atmosphereTier(int lv) {
        return lv >= 13 ? 13 : lv >= 7 ? 7 : 0;
    }

    static void refreshAtmosphere(ServerLevel level, @Nullable ServerPlayer leaving) {
        var round = ROUNDS.get(level);
        if (round == null || round.phase != null) return;
        int[] highest = {0};
        each(level, p -> {
            // 离场回调可能早于玩家列表和职业数据清理。
            if (p == leaving || p.hasDisconnected() || !GameUtils.isPlayerAliveAndSurvival(p)) return;
            var d = data(p);
            if (d != null) highest[0] = Math.max(highest[0], d.level);
        });
        round.updateAtmosphere(level, atmosphereTier(highest[0]));
    }

    private enum Finale { PHASE_CHOICE, PHASE_ERASE }
    private Finale phase;
    private final Map<UUID, Vec3> anchors = new HashMap<>();
    int bells, pulse, duration, eraseEnd;
    private int timeRemaining, initialDuration, maxDuration;
    boolean armed, running, previouslyFrozen;

    static final class Judge {
        boolean miss = true, shield = true;
        long safeUntil;
    }


    static void track(ServerPlayer p) {
        round(p.serverLevel()).hasChara = true;
    }

    private static void noisy(ServerPlayer p) {
        CharaVisionManager.noisy(p);
    }

    private void clearVision(ServerPlayer p) {
        vision.clearVision(p);
    }

    private boolean hasChara;
    int lockUntil = -1, nextLock = 120;

    int timeRemaining() { return timeRemaining; }

    int lockInterval() { return judges.size() == 1 ? 80 : 120; }

    private void vision(ServerLevel level) {
        vision.vision(level);
    }

    static void flashVessel(ServerPlayer victim, ServerPlayer attacker) {
        CharaVisionManager.flashVessel(victim, attacker);
    }


    private void syncForms(ServerLevel level) {
        vision.syncForms(level);
    }

    static void register() {
        OnRevolverUsed.EVENT.register((p, target) -> noisy(p));
        OnKillPlayerTriggered.EVENT.register((victim, body, killer, reason, forced) -> {
            if (killer instanceof ServerPlayer p) noisy(p);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            syncPacifiedToKillers(handler.player.serverLevel());
            var round = ROUNDS.get(handler.player.serverLevel());
            if (round != null) {
                round.vision.observers.remove(handler.player.getUUID());
                round.sendAtmosphere(handler.player);
                if (round.phase == Finale.PHASE_CHOICE) CharaPackets.play(handler.player, CharaPackets.Scene.WAIT);
                if (round.phase == Finale.PHASE_ERASE) CharaPackets.play(handler.player, CharaPackets.Scene.ERASE);
            }
        });
        OnGameStarted.EVENT.register(level -> {
            NATIVE_REFUGEES_AT_END.remove(level);
            PACIFIED_AT_END.remove(level);
            FALLEN_AT_END.remove(level);
            reset(level);
            var tag = new CompoundTag();
            tag.putBoolean("charaRoundStart", true);
            each(level, p -> ServerPlayNetworking.send(p, new CharaPackets.State(tag)));
        });
        OnRoleSkillUse.BEFORE.register((player, role) -> !isPacified(player.level(), player));
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register(CharaRole.CHARA_WARD_PHASE,
                (victim, killer, reason) -> bypassHealth(victim, reason) || !saveLife(victim, killer));
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, reason) ->
                GameUtils.isForcedDeathInProgress(victim) || (killer == null || !isPacified(victim.level(), killer))
                        && !dodge(victim, killer, !(killer != null && isRiposteImpact(killer, victim))));
        OnGameEnd.EVENT.register((level, game) -> {
            var round = ROUNDS.get(level);
            var revived = new HashSet<UUID>();
            if (round != null) round.nativeCharaRefugees.forEach((id, track) -> {
                if (track.revivedAsLooseEnd) revived.add(id);
            });
            NATIVE_REFUGEES_AT_END.put(level, Set.copyOf(revived));
            var fallen = new HashSet<UUID>();
            if (round != null) {
                var redeemedAlive = new HashSet<UUID>();
                each(level, player -> {
                    if (round.peace.redeemedKillers.contains(player.getUUID()) && GameUtils.isPlayerAliveAndSurvival(player))
                        redeemedAlive.add(player.getUUID());
                });
                PACIFIED_AT_END.put(level, Set.copyOf(redeemedAlive));
                fallen.addAll(round.fallenPlayers);
            }
            // 结算只公开卡片所需的最终身份，不下发旁观者的血量、阶段或灵魂状态。
            var identities = new CompoundTag();
            each(level, p -> {
                var d = CharaRole.data(p);
                if (d != null) {
                    boolean isFallen = d.level >= 2;
                    if (isFallen) fallen.add(p.getUUID());
                    else fallen.remove(p.getUUID());
                    identities.putBoolean(p.getStringUUID(), isFallen);
                }
            });
            for (UUID id : fallen) identities.putBoolean(id.toString(), true);
            FALLEN_AT_END.put(level, Set.copyOf(fallen));
            if (!identities.isEmpty()) {
                var tag = new CompoundTag();
                tag.put("charaSettlement", identities);
                each(level, p -> ServerPlayNetworking.send(p, new CharaPackets.State(tag)));
            }
            reset(level);
        });
        ServerWorldEvents.UNLOAD.register((server, level) -> {
            NATIVE_REFUGEES_AT_END.remove(level);
            PACIFIED_AT_END.remove(level);
            FALLEN_AT_END.remove(level);
            reset(level);
        });
        ServerTickEvents.END_WORLD_TICK.register(level -> {
            var round = ROUNDS.get(level);
            if (round == null) return;
            if (SREGameWorldComponent.KEY.get(level).getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE)
                round.syncForms(level);
            round.tickNativeLines(level);
            round.weaponHits.forEach(WeaponHit::apply);
            round.weaponHits.clear();
            round.tickPeace(level);
            round.tickBrokenSlots(level);
            round.tickPendingSlashes(level);
            if (round.owner != null) round.tick(level);
            long now = level.getGameTime();
            if (!round.running && now % 10 == 0) {
                if (!locked(level)) round.tickKillerAlerts(level, now);
                if (round.hasChara) {
                    round.hasChara = false;
                    round.vision(level);
                }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            var p = handler.player;
            setHeartbeatEnabled(p, false);
            var refugee = RefugeeComponent.KEY.get(p.level());
            if (refugee.isCharaRewindActive() && !refugee.isCharaRewindOwner(p.getUUID()))
                refugee.removePlayerSnapshot(p.getUUID());
            leave(p.serverLevel(), p);
            failCharaRewind(p.serverLevel(), p, GameConstants.DeathReasons.DISCONNECT);
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p, from, to) -> {
            if (CowboyDuelManager.isInDuel(p.getUUID()) || from != to && CowboyDuelManager.CUSTOM_LEVEL != null
                    && (from == CowboyDuelManager.CUSTOM_LEVEL || to == CowboyDuelManager.CUSTOM_LEVEL)) return;
            leave(from, p);
            failCharaRewind(from, p, null);
        });
        // 最终死亡事件发生在掉落之后，临时枪必须提前回收。
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> {
            var r = ROUNDS.get(victim.level());
            if (r != null) r.forgetKiller(victim.getUUID());
            if (r != null && r.duration > 0 && victim instanceof ServerPlayer p) {
                strip(p);
                if (RefugeeComponent.KEY.get(p.level()).isCharaRewindOwner(p.getUUID())) p.getInventory().clearContent();
            }
        });
        UseItemCallback.EVENT.register((p, level, hand) -> {
            var stack = p.getItemInHand(hand);
            return blockedTool(p, stack) ? InteractionResultHolder.fail(stack) : InteractionResultHolder.pass(stack);
        });
        UseBlockCallback.EVENT.register((p, level, hand, hit) ->
                blockedTool(p, p.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseEntityCallback.EVENT.register((p, level, hand, target, hit) -> {
            if (hand == InteractionHand.MAIN_HAND && p instanceof ServerPlayer rescuer && target instanceof ServerPlayer pacified
                    && canWake(rescuer.serverLevel(), rescuer, pacified)) {
                touchWake(rescuer.serverLevel(), rescuer, pacified);
                return InteractionResult.SUCCESS;
            }
            return blockedTool(p, p.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((p, level, hand, target, hit) ->
                blockedTool(p, p.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    static void onFinalDeath(Player victim, @Nullable Player killer, @Nullable ResourceLocation reason) {
        if (!(victim instanceof ServerPlayer sp)) return;
        if (MomentManager.isDesperadoActive(sp.serverLevel())) {
            if (data(sp) != null) refreshAtmosphere(sp.serverLevel(), sp);
            return;
        }
        var round = ROUNDS.get(sp.level());
        var data = data(sp);
        if (data != null) data.judgeLoss = round != null && round.owner == sp && round.running
                && (Noellesroles.id("chara_genocide_timeout").equals(reason)
                || killer != null && round.judges.containsKey(killer.getUUID()));
        boolean byChara = round != null && round.running && killer == round.owner && sp != round.owner;
        boolean fell = round != null && round.running && round.judges.containsKey(sp.getUUID());
        leave(sp.serverLevel(), sp);
        failCharaRewind(sp.serverLevel(), sp, reason);
        if (fell) round.judgeFell(sp, byChara);
        else if (byChara) {
            int bonus = round.addTime(sp.serverLevel(), 100);
            round.broadcast(sp.serverLevel(), "kill", sp, bonus > 0 ? 5 : 0);
        }
    }

    public static boolean fireBlocked(ServerPlayer p) {
        return locked(p.level()) || disarmed(p) || isHeldSlotBroken(p);
    }

    public static boolean blockedTool(Player p, ItemStack stack) {
        return disarmed(p) && CharaItems.killerTool(stack) || isHeldSlotBroken(p);
    }

    public static boolean defensive(ItemStack stack) {
        return (CharaItems.gun(stack) || stack.is(TMMItems.BAT)
                || stack.is(TMMItems.NUNCHUCK) || stack.is(TMMItems.DEFENSE_VIAL)
                || stack.is(TMMItems.VIRTUAL_DEFENSE_VIAL) || stack.is(ModItems.RIOT_SHIELD)
                || stack.is(ModItems.BATON) || stack.is(ModItems.FLASH_GRENADE)
                || stack.is(ModItems.SMOKE_GRENADE) || stack.is(TMMItems.FIRECRACKER));
    }

    public static boolean sealed(Player p) {
        if (!(p instanceof ServerPlayer)) return false;
        var round = ROUNDS.get(p.level());
        return round != null && round.cuts.getOrDefault(p.getUUID(), 0L) > p.level().getGameTime();
    }

    void writeKnifeTargets(ServerPlayer owner, CompoundTag tag) {
        var widened = new ListTag();
        var vulnerable = new ListTag();
        long now = owner.level().getGameTime();
        var ids = new HashSet<UUID>();
        preyMarks.forEach((id, mark) -> {
            if (mark.until > now && owner.getUUID().equals(mark.ownerId)) ids.add(id);
        });
        brokenSlots.forEach((id, slot) -> {
            if (slot.until > now) ids.add(id);
        });
        vulnerableUntil.forEach((id, until) -> {
            if (until > now) {
                ids.add(id);
                vulnerable.add(StringTag.valueOf(id.toString()));
            }
        });
        ids.forEach(id -> widened.add(StringTag.valueOf(id.toString())));
        tag.put("widenedTargets", widened);
        // 破绽在低等级、绿区外也能触发完美刀距。
        tag.put("vulnerableTargets", vulnerable);
    }

    static void markVulnerable(ServerLevel level, UUID target, long until) {
        var round = round(level);
        round.vulnerableUntil.merge(target, until, Math::max);
        round.knifeRevision++;
    }

    static boolean isVulnerable(Level level, Player target) {
        var round = ROUNDS.get(level);
        return round != null && round.vulnerableUntil.getOrDefault(target.getUUID(), 0L) > level.getGameTime();
    }

    static boolean consumeVulnerable(Level level, Player target) {
        if (!isVulnerable(level, target)) return false;
        var round = ROUNDS.get(level);
        round.vulnerableUntil.remove(target.getUUID());
        round.knifeRevision++;
        return true;
    }

    private static java.util.function.IntPredicate localBrokenSlotProbe = slot -> false;
    private static java.util.function.IntConsumer localBrokenReject = slot -> {};

    public static void setLocalBrokenSlotProbe(java.util.function.IntPredicate probe, java.util.function.IntConsumer reject) {
        localBrokenSlotProbe = probe;
        localBrokenReject = reject;
    }

    private static @Nullable BrokenSlot activeBreak(Player p) {
        var round = ROUNDS.get(p.level());
        var broken = round == null ? null : round.brokenSlots.get(p.getUUID());
        return broken != null && broken.until > p.level().getGameTime() ? broken : null;
    }

    public static boolean isSlotBroken(Player p, int slot) {
        if (p.level().isClientSide) return localBrokenSlotProbe.test(slot);
        var broken = activeBreak(p);
        return broken != null && broken.slot == slot;
    }

    // 原版松手包先于刺击包到达。强制停用不会触发松手，碎格前的松手记录也不会带到新状态。
    public static void recordKnifeRelease(ServerPlayer player) {
        var broken = activeBreak(player);
        if (broken == null) return;
        var stack = player.getUseItem();
        broken.releasedKnife = stack.getItem() instanceof KnifeItem && stack == player.getItemInHand(player.getUsedItemHand())
                && player.getInventory().selected != broken.slot ? stack : ItemStack.EMPTY;
        broken.releasedAt = player.level().getGameTime();
    }

    public static boolean allowKnifeStab(ServerPlayer player) {
        var broken = activeBreak(player);
        if (broken == null) return true;
        var stack = broken.releasedKnife;
        broken.releasedKnife = ItemStack.EMPTY;
        return !stack.isEmpty() && player.getInventory().selected != broken.slot
                && (stack == player.getMainHandItem() || stack == player.getOffhandItem())
                && player.level().getGameTime() - broken.releasedAt < 5;
    }

    public static void rejectScroll(Player p, int slot) {
        if (p.level().isClientSide) localBrokenReject.accept(slot);
    }

    public static boolean isHeldSlotBroken(Player p) {
        return isSlotBroken(p, p.getInventory().selected);
    }

    public static boolean isBrokenContainerClick(Player p, AbstractContainerMenu menu, int slotIndex, int button, ClickType type) {
        if (type == ClickType.SWAP && button >= 0 && button <= 8 && isSlotBroken(p, button)) return true;
        if (menu instanceof InventoryMenu && slotIndex >= 36 && slotIndex <= 44)
            return isSlotBroken(p, slotIndex - 36);
        if (slotIndex >= 0 && slotIndex < menu.slots.size()) {
            var slot = menu.getSlot(slotIndex);
            if (slot.container == p.getInventory() && isSlotBroken(p, slot.getContainerSlot())) return true;
        }
        // 双击收集会扫描其他格，即使点击的是未锁定格也能取出同类物品。
        if (type == ClickType.PICKUP_ALL && !menu.getCarried().isEmpty()) {
            for (int i = 0; i < 9; i++) {
                if (isSlotBroken(p, i) && ItemStack.isSameItemSameComponents(menu.getCarried(), p.getInventory().getItem(i))) return true;
            }
        }
        return false;
    }

    public static boolean isAnySlotBroken(Level level, Player target) {
        var round = ROUNDS.get(level);
        var broken = round == null ? null : round.brokenSlots.get(target.getUUID());
        return broken != null && broken.until > level.getGameTime();
    }

    public static boolean isPreyMarked(Level level, Player target) {
        return isPreyMarkedBy(level, null, target.getUUID());
    }

    public static boolean isPreyMarkedBy(Level level, @Nullable UUID viewerId, UUID targetId) {
        var round = ROUNDS.get(level);
        var mark = round == null ? null : round.preyMarks.get(targetId);
        return mark != null && mark.until > level.getGameTime() && (viewerId == null || viewerId.equals(mark.ownerId));
    }

    private static void switchSlot(ServerPlayer target, int slot) {
        target.stopUsingItem();
        var data = data(target);
        if (data != null) {
            data.releaseAt = -1;
            if (data.chargeStartTick >= 0) data.cancelCharge(target, target.level().getGameTime());
        }
        target.getInventory().selected = slot;
        target.connection.send(new ClientboundSetCarriedItemPacket(slot));
    }

    private static int pickSafeSlot(ServerPlayer target, int broken) {
        int limit = fallen(target) ? 8 : 9;
        for (int i = 0; i < limit; i++)
            if (i != broken && target.getInventory().getItem(i).isEmpty()) return i;
        return broken == 0 ? 1 : 0;
    }

    private void syncBroken(ServerPlayer p, boolean interrupt) {
        if (p.hasDisconnected()) return;
        long now = p.level().getGameTime();
        var broken = brokenSlots.get(p.getUUID());
        var tag = new CompoundTag();
        tag.putInt("brokenSlot", broken == null ? -1 : broken.slot);
        tag.putInt("brokenTicks", broken == null ? 0 : (int) Math.max(0, broken.until - now));
        tag.putInt("brokenShopTicks", (int) Math.max(0, cuts.getOrDefault(p.getUUID(), 0L) - now));
        tag.putBoolean("brokenInterrupt", interrupt);
        tag.putBoolean("brokenShake", interrupt && broken != null && broken.keyItem);
        ServerPlayNetworking.send(p, new CharaPackets.State(tag));
    }

    private void tickBrokenSlots(ServerLevel level) {
        long now = level.getGameTime();
        if (preyMarks.values().removeIf(mark -> mark.until <= now)) knifeRevision++;
        if (vulnerableUntil.values().removeIf(until -> until <= now)) knifeRevision++;
        if (brokenSlots.isEmpty() && cuts.isEmpty()) return;
        each(level, p -> {
            var id = p.getUUID();
            var broken = brokenSlots.get(id);
            boolean expired = cuts.getOrDefault(id, Long.MAX_VALUE) <= now;
            if (expired) cuts.remove(id);
            if (broken != null && broken.until <= now) {
                brokenSlots.remove(id);
                knifeRevision++;
                expired = true;
            } else if (broken != null && p.getInventory().selected == broken.slot) switchSlot(p, broken.alt);
            if (expired) syncBroken(p, false);
        });
    }

    public static void tamperBell(ServerPlayer player, BlockPos bellPos) {
        var data = data(player);
        long now = player.level().getGameTime();
        if (data == null || data.level < 7 || !active(player) || now < data.bellCutReadyAt) return;
        if (data.refugeeHijack || RefugeeComponent.KEY.get(player.level()).isCharaRewindActive()) {
            interceptMeetingDuringHijack(player.serverLevel(), player);
            return;
        }
        data.bellCutReadyAt = now + 60;
        var round = round(player.serverLevel());
        if (round.bells >= 2) tell(player, "spent");
        else if (round.armed) tell(player, "bell_already_armed");
        else {
            if (round.owner == null) round.owner = player;
            round.armed = true;
            round.armedBellPos = Vec3.atCenterOf(bellPos);
            player.playNotifySound(CharaSounds.CUT_BUTTON, SoundSource.PLAYERS, .55F, 1F);
            CharaPackets.fxOnly(player, CharaPackets.FxType.SLOT_BREAK, round.armedBellPos);
            tell(player, "armed");
            CharaReplay.bellArm(player);
        }
        data.publish();
    }

    static void setLevel(ServerPlayer p, CharaRoleData d, int lv) {
        int previous = d.level;
        var round = ROUNDS.get(p.level());
        if (lv < previous && round != null && round.owner == p) round.stop(p.serverLevel());
        if (lv < previous && previous >= 19) {
            var refugee = RefugeeComponent.KEY.get(p.level());
            if (refugee.isNativeCharaRewindActive && refugee.isCharaRewindOwner(p.getUUID()))
                refugee.abortNativeCharaRewind();
        }
        if (lv > 1) d.fall(p);
        if (lv < previous) {
            p.getInventory().clearOrCountMatchingItems(stack -> lv <= 1 && stack.is(CharaItems.CUT)
                    || lv == 1 && stack.is(CharaItems.KNIFE),
                    -1, p.inventoryMenu.getCraftSlots());
        }
        if (lv < 7) d.genocideActMode = CharaPackets.GenocideChoice.CHECK;
        else if (lv < 13 && d.genocideActMode == CharaPackets.GenocideChoice.ERASE)
            d.genocideActMode = CharaPackets.GenocideChoice.BREAK;
        d.changeLevel(lv);
        d.souls = lv == 20 ? d.threshold : CharaRoleData.expForLevel(lv, d.threshold);
        d.equip();
        if (lv < previous) refreshAtmosphere(p.serverLevel(), null);
        advance(p, d, previous);
        d.publish();
    }

    static void advance(ServerPlayer p, CharaRoleData d, int previous) {
        if (d.level < 7 || !GameUtils.isPlayerAliveAndSurvival(p) || locked(p.level())) return;
        var level = p.serverLevel();
        var round = round(level);
        if (round.duration > 0 && round.owner != p) return;
        if (round.owner == null || !GameUtils.isPlayerAliveAndSurvival(round.owner) || d.level >= 19) round.owner = p;
        boolean dread = round.publicTier < 13 && d.level >= 13 && d.level < 19 && !round.lv13DreadAnnounced;
        round.updateAtmosphere(level, Math.max(round.publicTier, atmosphereTier(d.level)));
        if (dread) {
            round.lv13DreadAnnounced = true;
            var game = SREGameWorldComponent.KEY.get(level);
            each(level, viewer -> {
                if (viewer == p || viewer == round.owner || game.getRole(viewer) instanceof CharaRole) return;
                heartbeat(viewer, .45F, .68F);
                CharaPackets.say(viewer, "lv13_dread");
            });
        }
        if (d.level < 19) {
            if (previous < 7 && !d.milestoneLv7) {
                d.milestoneLv7 = true;
                CharaPackets.say(p, "milestone_lv7");
            }
            if (previous < 13 && d.level >= 13 && !d.milestoneLv13) {
                d.milestoneLv13 = true;
                CharaPackets.say(p, "milestone_lv13");
            }
        }
        if (previous < 7) d.equip();
        CharaReplay.levelMilestone(p, previous, d.level);
        if (d.level == 19 && previous < 19 && round.duration == 0) {
            round.owner = p;
            CharaPackets.knifeAction(p, "ascend", 18);
            if (MomentManager.trigger(level, CHARA_JUDGEMENT)) round.begin(level);
            else {
                MomentManager.begin(level, CHARA_JUDGEMENT);
                round.begin(level);
            }
        }
        if (d.level == 20 && !locked(level)) {
            round.owner = p;
            d.erased = true;
            round.stop(level);
            round.phase = Finale.PHASE_CHOICE;
            if (d.refugeeHijack) {
                CharaArchiveSavedData.get(level).recordHijackOutcome(p, "erase");
                CharaReplay.hijack(p, "erase");
            }
            var refugee = RefugeeComponent.KEY.get(level);
            if (refugee.isCharaRewindOwner(p.getUUID())) refugee.onCharaRewindEraseWin();
            round.eraseEnd = level.getServer().getTickCount() + 300;
            round.previouslyFrozen = SREGameTimeComponent.KEY.get(level).timeFrozen;
            SREGameTimeComponent.KEY.get(level).setTimeFrozen(true);
            CharaReplay.eraseChoice(p);
            each(level, viewer -> {
                round.anchors.put(viewer.getUUID(), viewer.position());
                CharaPackets.play(viewer, viewer == p ? CharaPackets.Scene.CHOICE : CharaPackets.Scene.WAIT);
            });
        }
    }

    static void chooseErase(ServerPlayer player) {
        var round = ROUNDS.get(player.level());
        if (round != null && round.owner == player && round.phase == Finale.PHASE_CHOICE)
            round.startErase(player.serverLevel());
    }

    private void startErase(ServerLevel level) {
        phase = Finale.PHASE_ERASE;
        eraseEnd = level.getServer().getTickCount() + 56;
        CharaReplay.eraseDone(owner);
        each(level, viewer -> CharaPackets.play(viewer, CharaPackets.Scene.ERASE));
    }

    private void unlock(ServerLevel level) {
        phase = null;
        anchors.clear();
        SREGameTimeComponent.KEY.get(level).setTimeFrozen(previouslyFrozen);
    }

    static void castHuntCheck(ServerPlayer owner, ServerPlayer target, CharaRoleData data, long now) {
        var round = round(owner.serverLevel());
        var inventory = target.getInventory();
        boolean gun = false, weapon = false;
        for (var stacks : List.of(inventory.items, inventory.offhand)) {
            for (var stack : stacks) {
                gun |= CharaItems.gun(stack);
                weapon |= CharaItems.weapon(stack);
            }
        }
        var judge = round.running ? round.judges.get(target.getUUID()) : null;
        int shields = shieldCount(target) + (judge != null && judge.shield ? 1 : 0);
        String name = target.getScoreboardName();
        String kind = gun ? "gun" : weapon ? "weapon" : "free";
        data.huntRecords.put(name, kind + "|" + shields + "|" + (judge != null ? 1 : 0)
                + "|" + (judge != null && judge.miss ? 1 : 0));
        round.preyMarks.put(target.getUUID(), new PreyMark(owner.getUUID(), now + 160));
        round.knifeRevision++;
        data.huntCheckReadyAt = now + (data.notebook.review(target) || isGenocideOwner(owner) ? 180 : 360);
        data.genocideActGlobalAt = now + 30;
        data.publish();
        // 等印记消退、双方分开后才有机会察觉，不给目标同步施法者或施法时刻。
        if (owner.getRandom().nextFloat() < .3F) {
            UUID id = target.getUUID();
            data.later(210 + owner.getRandom().nextInt(111), () -> {
                var other = owner.serverLevel().getPlayerByUUID(id);
                if (other instanceof ServerPlayer p && active(owner) && !data.erased
                        && GameUtils.isPlayerAliveAndSurvival(p) && !isPreyMarked(owner.level(), p)
                        && p.distanceToSqr(owner) > 100 && !p.hasLineOfSight(owner))
                    CharaPackets.say(p, "memory.gaze");
            });
        }
        owner.playNotifySound(CharaSounds.UI_SELECT, SoundSource.PLAYERS, .6F, .85F);
        if (judge != null) CharaPackets.say(owner, "gcheck.judge", name, shields, judge.miss ? "MISS" : "—");
        else if (gun) CharaPackets.say(owner, "gcheck.gun", name, shields);
        else if (weapon || shields > 0) CharaPackets.say(owner, "gcheck.armed", name, shields);
        else CharaPackets.say(owner, "gcheck.free", name);
        var pos = target.position().add(0, 1.2, 0);
        CharaPackets.fxOnly(owner, CharaPackets.FxType.MARK, pos);
        CharaReplay.huntMark(owner, target);
        CharaCrossRole.encounter(owner, target);
    }

    static void castSlotBreak(ServerPlayer owner, ServerPlayer target, CharaRoleData data, long now) {
        data.breakReadyAt = now + (isGenocideOwner(owner) ? 280 : 440);
        data.genocideActGlobalAt = now + 30;
        if (parry(target, owner)) {
            data.publish();
            return;
        }
        var round = round(owner.serverLevel());
        var id = target.getUUID();
        int slot = Math.clamp(target.getInventory().selected, 0, 8);
        var stack = target.getInventory().getItem(slot);
        boolean key = CharaItems.weapon(stack) || defensive(stack) || CharaItems.killerTool(stack);
        int duration = (round.running && round.judges.containsKey(id) ? 8 : 10) * 20;
        int alt = pickSafeSlot(target, slot);
        round.brokenSlots.put(id, new BrokenSlot(slot, alt, now + duration, key));
        round.knifeRevision++;
        data.publish();
        if (key) round.cuts.put(id, now + SLOT_BREAK_SHOP_TICKS);
        else target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0));
        switchSlot(target, alt);
        round.syncBroken(target, true);
        flashVessel(target, owner);
        var start = owner.getEyePosition().add(owner.getLookAngle().scale(.5));
        var end = target.position().add(0, 1, 0);
        round.broadcastSlash(owner.serverLevel(), new CharaPackets.Slash(start, end, start, start, now, true));
        CharaPackets.fx(target, CharaPackets.FxType.SLOT_BREAK, end);
        soundWorld(target, CharaSounds.CUT_BUTTON);
        if (key) soundWorld(target, CharaSounds.HEART_CRACK);
        CharaPackets.say(target, key ? "break_target_weapon" : "break_target_empty");
        CharaPackets.say(owner, key ? "break_hit_weapon" : "break_hit_empty", target.getScoreboardName());
        CharaReplay.slotBreak(owner, target, key);
    }

    static void castEraseSlash(ServerPlayer player, CharaRoleData data, long now) {
        if (CharaCrossRole.controlled(player)) return;
        var round = round(player.serverLevel());
        boolean single = data.eraseSingle;
        Vec3 eye = player.getEyePosition().add(0, -.22, 0);
        Vec3 look = player.getLookAngle();
        Vec3 start = clip(player, eye, eye.add(look.scale(.75)));
        boolean genocide = isGenocideOwner(player);
        boolean lv19 = genocide || data.level >= 19;
        Vec3 end = start.add(look.scale(lv19 ? 18 : 15));
        int warnTicks = CharaRoleData.eraseWarnTicks(single, lv19);
        CharaPackets.Slash slash;
        if (single) {
            slash = new CharaPackets.Slash(start, clip(player, start, end), start, start,
                    now + warnTicks, false, warnTicks, true, lv19, 1);
        } else {
            var offset = Vec3.directionFromRotation(0, player.getYRot() + 90).scale(.72).add(0, .28, 0);
            var first = clip(player, start, start.add(offset));
            var second = clip(player, start, start.subtract(offset));
            slash = new CharaPackets.Slash(first, clip(player, first, end.subtract(offset)), second,
                    clip(player, second, end.add(offset)), now + warnTicks, false, warnTicks, true, lv19, 2);
        }
        round.pendingSlashes.put(player.getUUID(), new PendingSlash(player, slash));
        data.eraseReadyAt = now + CharaRoleData.eraseCooldownTicks(single, genocide);
        data.genocideActGlobalAt = now + 30;
        soundWorld(player, CharaSounds.SLASH_WARN);
        round.broadcastSlash(player.serverLevel(), slash);
        data.publish();
    }

    private static Vec3 clip(ServerPlayer caster, Vec3 from, Vec3 to) {
        var delta = to.subtract(from);
        if (delta.lengthSqr() < 1.0E-8) return from;
        return caster.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, caster)).getLocation();
    }

    private void broadcastSlash(ServerLevel level, CharaPackets.Slash slash) {
        each(level, viewer -> {
            if (viewer.position().distanceToSqr(slash.start()) <= 64 * 64) ServerPlayNetworking.send(viewer, slash);
        });
    }

    private static net.minecraft.world.phys.AABB slashBounds(ServerPlayer target) {
        return target.getBoundingBox().inflate(CharaCombatTrace.SLASH_WIDTH, .25, CharaCombatTrace.SLASH_WIDTH);
    }

    private static boolean intersectsWide(ServerPlayer target, CharaPackets.Slash slash) {
        var body = target.getBoundingBox();
        var bounds = slashBounds(target);
        for (int i = 0; i < slash.count(); i++) {
            var from = slash.from(i);
            var to = slash.to(i);
            if (from.distanceToSqr(to) < 1.0E-8) continue;
            // 斩线已按方块截断，直接穿过身体时无需再向被掩体遮住的腰部补射。
            if (CharaCombatTrace.contact(body, from, to) != null) return true;
            var edge = CharaCombatTrace.contact(bounds, from, to);
            if (edge != null && CharaCombatTrace.clear(target, from, CharaCombatTrace.nearest(body, edge))) return true;
        }
        return false;
    }

    private static boolean grazes(ServerPlayer target, CharaPackets.Slash slash) {
        var bounds = slashBounds(target);
        var center = bounds.getCenter();
        for (int i = 0; i < slash.count(); i++) {
            var from = slash.from(i);
            var delta = slash.to(i).subtract(from);
            if (delta.lengthSqr() < 1.0E-8) continue;
            double t = Math.clamp(center.subtract(from).dot(delta) / delta.lengthSqr(), 0D, 1D);
            var nearest = from.add(delta.scale(t));
            double gapSq = bounds.distanceToSqr(nearest);
            if (gapSq > 0 && gapSq <= 2.5 * 2.5 && CharaCombatTrace.clear(target, nearest, center)) return true;
        }
        return false;
    }

    private void tickPendingSlashes(ServerLevel level) {
        if (pendingSlashes.isEmpty()) return;
        long now = level.getGameTime();
        var due = new ArrayList<PendingSlash>();
        var it = pendingSlashes.values().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (now >= entry.slash.impact()) {
                due.add(entry);
                it.remove();
            }
        }
        for (var entry : due) detonate(level, entry);
    }

    private void detonate(ServerLevel level, PendingSlash entry) {
        var caster = entry.caster;
        if (caster == null || caster.hasDisconnected() || caster.serverLevel() != level || !active(caster)) return;
        var warning = entry.slash;
        boolean single = warning.count() == 1;
        var slash = new CharaPackets.Slash(warning.start(), clip(caster, warning.start(), warning.end()),
                single ? warning.start() : warning.secondStart(),
                single ? warning.start() : clip(caster, warning.secondStart(), warning.secondEnd()),
                warning.impact(), true, warning.warnTicks(), true, warning.lv19(), warning.count());
        broadcastSlash(level, slash);
        var origin = single ? slash.start() : slash.start().lerp(slash.secondStart(), .5);
        level.playSound(null, origin.x, origin.y, origin.z, CharaSounds.ERASE_SLASH, SoundSource.PLAYERS, .95F, 1F);
        level.playSound(null, origin.x, origin.y, origin.z, CharaSounds.HEAVY_DAMAGE, SoundSource.PLAYERS, .85F, 1F);
        var tip = single ? slash.end() : slash.end().lerp(slash.secondEnd(), .5);
        var horizontal = tip.subtract(origin).multiply(1, 0, 1);
        var direction = horizontal.lengthSqr() > 1.0E-12 ? horizontal.normalize() : Vec3.ZERO;
        var hits = new ArrayList<ServerPlayer>();
        var killed = new ArrayList<ServerPlayer>();
        var broken = new ArrayList<ServerPlayer>();
        var combos = new ArrayList<ServerPlayer>();
        List<ServerPlayer> candidates = new ArrayList<>();
        each(level, target -> {
            if (target == caster || locked(level) || !GameUtils.isPlayerAliveAndSurvival(target)) return;
            if (intersectsWide(target, slash)) candidates.add(target);
            else if (grazes(target, slash)) CharaPackets.say(target, single ? "erase_graze_single" : "erase_graze");
        });
        candidates.sort(Comparator.comparing((ServerPlayer p) -> !(isPreyMarked(level, p) || isAnySlotBroken(level, p)))
                .thenComparing(p -> !(running && judges.containsKey(p.getUUID())))
                .thenComparingDouble(p -> p.position().distanceToSqr(origin))
                .thenComparing(ServerPlayer::getUUID));
        int killsRemaining = slash.count();
        for (var target : candidates) {
            try {
                hits.add(target);
                var impact = target.position().add(0, target.getBbHeight() * .6, 0);
                if (parry(target, caster)) continue;
                var judge = judges.get(target.getUUID());
                boolean protectedJudge = running && judge != null && level.getGameTime() < judge.safeUntil;
                if (dodge(target, caster, true)) {
                    if (protectedJudge) CharaPackets.fx(caster, CharaPackets.FxType.BLOCK, impact);
                    continue;
                }
                var casterData = data(caster);
                if (casterData != null) casterData.notebook.strike(caster, target);
                boolean exposed = isPreyMarked(level, target) || isAnySlotBroken(level, target);
                flashVessel(target, caster);
                boolean shielded = breakShield(target, caster, ERASE_SLASH);
                if (shielded) {
                    broken.add(target);
                    CharaPackets.fx(caster, CharaPackets.FxType.KNIFE_SHIELD, impact);
                    soundWorld(target, CharaSounds.HEART_CRACK);
                }
                if (killsRemaining <= 0 || (shielded && !exposed)) {
                    if (killsRemaining <= 0) CharaPackets.fx(caster, CharaPackets.FxType.KNIFE_SHOCKWAVE, impact);
                    target.push(direction.x * .65, .18, direction.z * .65);
                    target.hurtMarked = true;
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0));
                    target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0));
                    continue;
                }
                GameUtils.killPlayer(target, true, caster, ERASE_SLASH);
                // 击杀赏金回调需要先读取猎物印记。
                if (shielded && preyMarks.remove(target.getUUID()) != null) knifeRevision++;
                if (!GameUtils.isPlayerAliveAndSurvival(target)) {
                    killsRemaining--;
                    killed.add(target);
                    if (shielded) combos.add(target);
                    CharaPackets.fx(caster, CharaPackets.FxType.KNIFE_CRIT, impact);
                } else {
                    CharaPackets.fx(caster, CharaPackets.FxType.BLOCK, impact);
                }
            } catch (RuntimeException | LinkageError e) {
                Noellesroles.LOGGER.warn("Chara ERASE {}", target.getUUID(), e);
            }
        }
        if (!broken.isEmpty()) CharaReplay.eraseShield(caster, broken, single);
        if (!killed.isEmpty()) {
            if (killed.size() == 2) CharaPackets.say(caster, "erase_double_kill");
            else if (!combos.isEmpty()) CharaPackets.say(caster, "erase_combo_kill", combos.getFirst().getScoreboardName());
            else CharaPackets.say(caster, single ? "erase_single_kill" : "erase_kill", killed.getFirst().getScoreboardName());
            CharaReplay.eraseKill(caster, killed, single);
        } else if (!broken.isEmpty()) {
            CharaPackets.say(caster, "erase_shield_break", broken.getFirst().getScoreboardName());
        } else if (hits.isEmpty()) {
            var d = data(caster);
            if (d != null) d.later(8, () -> CharaPackets.say(caster, single ? "erase_single_whiff" : "slash_whiff"));
        }
    }

    static int bellCutsUsed(ServerLevel level) {
        var round = ROUNDS.get(level);
        return round == null ? 0 : round.bells;
    }

    public static boolean interceptBell(ServerLevel level) {
        return interceptBell(level, null);
    }

    public static boolean interceptBell(ServerLevel level, @Nullable ServerPlayer reporter) {
        var round = ROUNDS.get(level);
        if (round == null || !round.armed) return false;
        round.armed = false;
        round.bells++;
        var pos = round.armedBellPos != null ? round.armedBellPos : reporter != null ? reporter.getEyePosition() : null;
        round.armedBellPos = null;
        if (pos != null) round.cutBell(level, pos);
        if (reporter != null && round.owner != null && !round.owner.hasDisconnected()) {
            round.vision.bellRevealed.put(reporter.getUUID(), level.getGameTime() + 160);
            CharaVisionManager.noisy(reporter);
            CharaPackets.say(round.owner, "bell_triggered", reporter.getScoreboardName());
            CharaReplay.bellTrip(reporter);
        } else CharaReplay.bellCut();
        if (round.owner != null && !round.owner.hasDisconnected()) {
            var ownerData = data(round.owner);
            if (ownerData != null) ownerData.publish();
        }
        each(level, round::sendAtmosphere);
        var tag = new CompoundTag();
        tag.putInt("nobodyCameTicks", 240);
        each(level, p -> {
            tell(p, "nobody");
            ServerPlayNetworking.send(p, new CharaPackets.State(tag));
        });
        return true;
    }

    private void cutBell(ServerLevel level, Vec3 pos) {
        level.playSound(null, pos.x, pos.y, pos.z, CharaSounds.CUT_BUTTON, SoundSource.PLAYERS, 1F, 1F);
        level.playSound(null, pos.x, pos.y, pos.z, CharaSounds.HEAVY_DAMAGE, SoundSource.PLAYERS, 1F, 1F);
        broadcastSlash(level, new CharaPackets.Slash(pos.add(-1.1, -1.1, 0), pos.add(1.1, 1.1, 0),
                pos.add(-1.1, 1.1, 0), pos.add(1.1, -1.1, 0), level.getGameTime(), true));
    }

    private static boolean paused(ServerLevel level) {
        return combatPaused(level) || MomentManager.isDesperadoActive(level);
    }

    private static boolean combatPaused(ServerLevel level) {
        var round = ROUNDS.get(level);
        if (round != null && round.owner != null
                && (CowboyDuelManager.isDueling(round.owner) || ModEffects.isInAnyDomain(round.owner))) return true;
        var refugee = pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent.KEY.get(level);
        return net.exmo.sre.meeting.MeetingManager.isActive(level)
                || refugee.isPendingRestore || SeventhSealManager.frozen(level) || SeventhSealManager.isBuffering(level)
                || SeventhSealManager.battle(level)
                || SREGameTimeComponent.KEY.get(level).isTimeFrozen();
    }

    public static boolean isExemptRole(SREGameWorldComponent game, ServerPlayer player) {
        var role = game.getRole(player);
        return role == ModRoles.ZHUIMU || role == ModRoles.PIGE || role == ModRoles.MONOKUMA;
    }

    public static boolean isCountedAlive(ServerPlayer player) {
        return GameUtils.isPlayerAliveAndSurvival(player) || PelicanManager.isStashedAlive(player);
    }

    /** 以主世界职业表统计对手。无法确认存活状态时保留该名额，避免误判清场。 */
    static int countSurvivors(ServerLevel level, ServerPlayer owner, @Nullable ServerPlayer dead,
                              @Nullable Consumer<ServerPlayer> onSurvivor) {
        var game = SREGameWorldComponent.KEY.get(level);
        var duel = CowboyDuelManager.CUSTOM_LEVEL;
        var worlds = duel != null && duel != level ? List.of(level, duel) : List.of(level);
        var seen = new HashSet<UUID>();
        seen.add(owner.getUUID());
        if (dead != null) seen.add(dead.getUUID());
        int count = 0;
        for (var world : worlds) {
            for (var player : world.players()) {
                if (!seen.add(player.getUUID())) continue;
                try {
                    if (!isCountedAlive(player) || isExemptRole(game, player)) continue;
                    if (onSurvivor != null) onSurvivor.accept(player);
                } catch (RuntimeException | LinkageError error) {
                    Noellesroles.LOGGER.warn("Chara 无法统计存活玩家 {}", player.getUUID(), error);
                }
                count++;
            }
        }
        return count;
    }

    private void begin(ServerLevel level) {
        var server = level.getServer();
        RouletteDevilSessions.cancelAllForRefugee(server);
        TarotAssemblyManager.endMeeting(level);
        GroselleJourneyManager.clearAll(server);
        WarlockDomainManager.forceEndAll(server);
        CowboyDuelManager.endArena();
        if (KidnappedCCA.get(owner).isKidnapped) CharaCrossRole.breakBindingOnAscension(owner);
        var refugee = RefugeeComponent.KEY.get(level);
        if (!refugee.isCharaHijackActive) {
            PelicanManager.onLastStand(level);
            org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent.onLastStand(level);
        }

        var game = SREGameWorldComponent.KEY.get(level);
        var officers = new ArrayList<ServerPlayer>();
        var others = new ArrayList<ServerPlayer>();
        var rivals = new ArrayList<ServerPlayer>();
        initialSurvivors = countSurvivors(level, owner, null, player -> {
            if (CowboyDuelManager.isDueling(player) || PelicanManager.isStashed(player)) return;
            var role = game.getRole(player);
            if (role == null || role instanceof CharaRole) return;
            if (role.isVigilanteTeam()) officers.add(player);
            else if (role.isInnocent() && !game.isKillerTeam(player)) others.add(player);
            else rivals.add(player);
        });
        if (officers.isEmpty()) {
            var pool = others.isEmpty() ? rivals : others;
            Collections.shuffle(pool);
            pool.sort(Comparator.comparing(player -> !player.getInventory().hasAnyMatching(CharaItems::gun)));
            int count = game.getStartingPlayerCount() >= 12 ? 2 : 1;
            officers.addAll(pool.subList(0, Math.min(pool.size(), count)));
        }
        for (var officer : officers) judges.put(officer.getUUID(), new Judge());
        initialJudges = judges.size();
        soloPreview = initialJudges == 0 && initialSurvivors == 0
                && (!refugee.isCharaHijackActive || game.getStartingPlayerCount() <= 1);
        // 锚点必须早于临时审判枪、主时钟延长和觉醒，否则回溯会把这些增益带回去。
        if (!soloPreview && !refugee.rewindActive() && !refugee.isPendingRestore
                && !SeventhSealManager.frozen(level) && !SeventhSealManager.isBuffering(level)
                && !SeventhSealManager.battle(level)) {
            refugee.beginNativeCharaGenocideRewind(level, owner);
        }
        hurrySent = false;
        initialDuration = Math.min(2700, 1800 + initialJudges * 300);
        maxDuration = initialDuration + 600;
        timeRemaining = initialDuration;
        duration = initialDuration;
        CharaReplay.genocideStart(owner, officers, initialDuration);
        each(level, officer -> {
            if (!judges.containsKey(officer.getUUID())) return;
            if (!officer.getInventory().hasAnyMatching(CharaItems::gun)) {
                var gun = new ItemStack(TMMItems.REVOLVER);
                CustomData.update(DataComponents.CUSTOM_DATA, gun, tag -> tag.putBoolean("chara_judge_gun", true));
                if (!officer.getInventory().add(gun)) officer.getInventory().placeItemBackInInventory(gun);
                CharaPackets.say(officer, "genocide_judge_gun");
            }
        });
        var clock = SREGameTimeComponent.KEY.get(level);
        int minimum = refugee.isCharaRewindActive() ? maxDuration + 40 : initialDuration;
        if (clock.getTime() < minimum) clock.setTime(minimum);
        var ownerData = data(owner);
        if (ownerData != null) ownerData.awaken(owner);
        openingSent = false;
        lockUntil = -1;
        nextLock = lockInterval();
        setRunning(level, !paused(level));
    }

    private void setRunning(ServerLevel level, boolean value) {
        running = value;
        RouletteDevilSessions.syncAll(level.getServer());
        if (value) {
            killerNearTicks.clear();
            killerFleeWatch.clear();
        }
        buffs(owner, value);
        updateLastJudge();

        var d = data(owner);
        if (d != null) {
            d.judgementActive = value;
            d.publish();
        }
        if (value) {
            boolean opening = !openingSent;
            if (opening) {
                openingSent = true;
                SREWorldBlackoutComponent.KEY.get(level).triggerBlackout(false, 70);
                each(level, officer -> {
                    if (judges.containsKey(officer.getUUID()) && GameUtils.isPlayerAliveAndSurvival(officer))
                        CharaPackets.fx(officer, CharaPackets.FxType.JUDGE_AWAKEN, officer.position());
                });
                if (d != null) d.later(12, () -> {
                    if (!running || owner == null || owner.hasDisconnected()) return;
                    CharaPackets.say(owner, d.refugeeHijack ? "hijack_start" : "judgement_start");
                    each(level, player -> {
                        if (judges.containsKey(player.getUUID()) && GameUtils.isPlayerAliveAndSurvival(player))
                            CharaPackets.say(player, d.refugeeHijack ? "hijack_resolve" : "resolve");
                    });
                });
            }
            broadcast(level, opening ? "start" : "", null);
            vision(level);
        } else each(level, p -> {
            clearVision(p);
            CharaPackets.play(p, CharaPackets.Scene.END_JUDGE);
        });
    }

    private int initialJudges, initialSurvivors;
    private boolean openingSent, soloPreview, hurrySent;
    private static final AttributeModifier KB = new AttributeModifier(Noellesroles.id("chara_genocide_kb"), .40, Operation.ADD_VALUE);

    public static final float GENOCIDE_SPEED_MULTIPLIER = 1.30F;
    private static final AttributeModifier SPEED_ATTR = new AttributeModifier(Noellesroles.id("chara_genocide_speed"),
            GENOCIDE_SPEED_MULTIPLIER - 1.0D, Operation.ADD_MULTIPLIED_TOTAL);
    private static java.util.function.Function<Player, Float> localSpeedProbe = player -> 1.0F;
    private static java.util.function.Predicate<Player> localGenocideOwnerProbe = player -> false;

    public static void setLocalSpeedProbe(java.util.function.Function<Player, Float> probe) {
        localSpeedProbe = probe;
    }

    public static void setLocalGenocideOwnerProbe(java.util.function.Predicate<Player> probe) {
        localGenocideOwnerProbe = probe;
    }

    public static boolean isLocalGenocideOwner(Player player) {
        return player != null && localGenocideOwnerProbe.test(player);
    }

    public static float movementSpeedMultiplier(Player player) {
        if (player == null) return 1.0F;
        if (player.level().isClientSide) return localSpeedProbe.apply(player);
        var round = ROUNDS.get(player.level());
        if (round == null || !round.running) return 1.0F;
        if (player == round.owner) return GENOCIDE_SPEED_MULTIPLIER;
        if (round.judges.size() == 1 && round.judges.containsKey(player.getUUID())) return 1.08F;
        return 1.0F;
    }

    private static void buffs(ServerPlayer p, boolean enabled) {
        if (p == null) return;
        var kb = p.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kb != null) {
            kb.removeModifier(KB.id());
            if (enabled) kb.addTransientModifier(KB);
        }
        var speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SPEED_ATTR.id());
            if (enabled) speed.addTransientModifier(SPEED_ATTR);
        }
    }

    private void updateLastJudge() {
        if (!running || judges.size() != 1) return;
        nextLock = Math.min(nextLock, pulse + 80);
        if (lastJudgeAnnounced || initialJudges < 2 || owner == null || owner.hasDisconnected()) return;
        var soleJudge = owner.serverLevel().getServer().getPlayerList().getPlayer(judges.keySet().iterator().next());
        if (soleJudge != null && !soleJudge.hasDisconnected() && GameUtils.isPlayerAliveAndSurvival(soleJudge)) {
            lastJudgeAnnounced = true;
            CharaPackets.say(soleJudge, "last_judge_self");
            CharaPackets.say(owner, "last_judge_chara");
        }
    }

    private static void strip(ServerPlayer p) {
        p.getInventory().clearOrCountMatchingItems(stack -> stack.getOrDefault(DataComponents.CUSTOM_DATA,
                CustomData.EMPTY).copyTag().getBoolean("chara_judge_gun"), -1, p.inventoryMenu.getCraftSlots());
    }

    public static boolean isGenocideRunning(ServerLevel level) {
        var round = ROUNDS.get(level);
        return round != null && round.owner != null && (round.phase != null || round.running
                || (round.duration > 0 && MomentManager.isActive(level, CHARA_JUDGEMENT)
                && GameUtils.isPlayerAliveAndSurvival(round.owner)));
    }

    public static boolean isGenocideActive(Level level) {
        var current = ROUNDS.get(level);
        return current != null && current.running;
    }

    public static boolean isGenocideOverwrite(Player killer, Player victim, ResourceLocation reason) {
        if (!(killer instanceof ServerPlayer owner) || !(victim instanceof ServerPlayer target)
                || owner == target || owner.level() != target.level() || !isGenocideOwner(owner)
                || CharaRole.blocked(owner) || isExemptRole(SREGameWorldComponent.KEY.get(owner.level()), target)) return false;
        return reason != null && switch (reason.getPath()) {
            case "knife_stab", "chara_erase_slash", "gun_shot", "revolver_shot", "derringer_shot", "silenced_pistol_shot",
                    "desert_eagle_shot", "zero_one_five_shot", "pirate_flintlock_shot", "sniper_rifle", "short_shotgun",
                    "throwing_knife", "throwing_axe", "throwing_axe_hit", "arrow", "trident", "bat_hit" -> true;
            default -> false;
        };
    }

    public static boolean isGenocideOwner(ServerPlayer player) {
        var round = ROUNDS.get(player.level());
        return round != null && round.running && round.owner == player;
    }

    static boolean counter(ServerPlayer player, Player attacker, CharaRoleData d) {
        var round = round(player.serverLevel());
        long now = player.level().getGameTime();
        round.vision.parried.put(attacker.getUUID(), now + 60);
        d.knifeAt = 0;
        player.getCooldowns().removeCooldown(CharaItems.KNIFE);
        if (!isGenocideOwner(player)) {
            markVulnerable(player.serverLevel(), attacker.getUUID(), now + 80);
            return false;
        }
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 1));
        if (!(attacker instanceof ServerPlayer target) || target.level() != player.level()
                || player.distanceToSqr(target) > 324) return false;
        var start = player.getEyePosition();
        var end = target.position().add(0, target.getBbHeight() * .65, 0);
        round.broadcastSlash(player.serverLevel(), new CharaPackets.Slash(start, end, start, start, now, true));
        flashVessel(target, player);
        // 反击斩波本身不造成伤害，可主动拆除任意一种生效中的盾。
        breakShield(target, player, null);
        markVulnerable(player.serverLevel(), target.getUUID(), now + 80);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0));
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0));
        soundWorld(target, CharaSounds.HEAVY_DAMAGE);
        d.narrate(player, "genocide_counter");
        return true;
    }

    private void judgeFell(ServerPlayer victim, boolean byChara) {
        if (owner == null || owner.hasDisconnected()) return;
        var level = victim.serverLevel();
        if (!byChara) {
            CharaReplay.judgeFell(victim, 0);
            broadcast(level, "fell", victim, 0);
            return;
        }
        var d = data(owner);
        if (d != null) {
            long now = level.getGameTime();
            long rem = d.eraseReadyAt - now;
            if (rem > 0) d.eraseReadyAt = now + rem / 2;
            d.publish();
        }
        if (judges.isEmpty()) CharaPackets.say(owner, "genocide_last_judge_dead");
        int bonus = addTime(level, 300);
        int bonusSeconds = Math.ceilDiv(bonus, 20);
        CharaReplay.judgeFell(victim, bonusSeconds);
        broadcast(level, "fell", victim, bonusSeconds);
    }

    private int addTime(ServerLevel level, int ticks) {
        int before = timeRemaining;
        timeRemaining = Math.min(maxDuration, timeRemaining + ticks);
        var clock = SREGameTimeComponent.KEY.get(level);
        if (clock.getTime() < timeRemaining) clock.setTime(timeRemaining);
        duration = Math.max(duration, timeRemaining);
        return timeRemaining - before;
    }

    void broadcast(ServerLevel level, String event, ServerPlayer dead) {
        broadcast(level, event, dead, 0);
    }

    private void broadcast(ServerLevel level, String event, ServerPlayer dead, int bonusSeconds) {
        if (owner == null) return;
        var tag = new CompoundTag();
        tag.putString("judgement", event);
        tag.putBoolean("hijack", RefugeeComponent.KEY.get(level).isCharaHijackActive);
        tag.putBoolean("running", running);
        tag.putUUID("owner", owner.getUUID());
        tag.putInt("time", timeRemaining);
        tag.putInt("duration", Math.max(1, Math.max(initialDuration, timeRemaining)));
        tag.putInt("bonus", bonusSeconds);
        tag.putInt("initial", initialJudges);
        tag.putInt("initialSurvivors", initialSurvivors);
        tag.putInt("judges", judges.size());
        if ("start".equals(event)) {
            tag.putDouble("x", owner.getX());
            tag.putDouble("y", owner.getY());
            tag.putDouble("z", owner.getZ());
        }
        tag.putInt("survivors", countSurvivors(level, owner, dead, null));
        each(level, p -> {
            var packet = tag.copy();
            var judge = judges.get(p.getUUID());
            packet.putInt("viewer", p == owner ? 2 : judge == null ? 0 : 1);
            packet.putBoolean("blue", judge != null && judge.shield);
            packet.putBoolean("miss", judge != null && judge.miss);
            ServerPlayNetworking.send(p, new CharaPackets.State(packet));
        });
    }

    // 枪械可能在判伤之前写入冷却，刀具通常在判伤返回后才写入。同次攻击命中多个目标只折算一次。
    private final Set<WeaponHit> weaponHits = new HashSet<>();

    void trackWeaponHit(ServerPlayer attacker, String path) {
        // 只有箭的命中入口能区分偷猎者的弓和弩。
        if (path.equals("arrow") && SREGameWorldComponent.KEY.get(attacker.level()).isRole(attacker, ModRoles.POACHER)) return;
        ItemStack hand = attacker.getMainHandItem();
        Item weapon = switch (path) {
            case "throwing_knife" -> ModItems.THROWING_KNIFE;
            case "throwing_axe" -> ModItems.THROWING_AXE;
            case "ninja_shuriken_kill" -> ModItems.NINJA_SHURIKEN;
            case "arrow", "hunt_arrow" -> Items.BOW;
            case "trident" -> Items.TRIDENT;
            default -> CharaItems.weapon(hand) ? hand.getItem() : Items.AIR;
        };
        if (weapon == Items.AIR) return;
        var cooldowns = attacker.getCooldowns();
        var existing = cooldowns.cooldowns.get(weapon);
        // 飞行道具从发射时起算。即时攻击不能缩短上一次使用留下的冷却。
        if (existing != null && existing.startTime < cooldowns.tickCount
                && weapon != Items.BOW && weapon != Items.TRIDENT && weapon != ModItems.THROWING_KNIFE
                && weapon != ModItems.THROWING_AXE && weapon != ModItems.NINJA_SHURIKEN) return;
        int fallback = 0;
        if (path.equals("knife_stab") && (hand.is(TMMItems.KNIFE) || hand.is(ModItems.DESPERADO_KNIFE)))
            fallback = GameConstants.ITEM_COOLDOWNS.getOrDefault(weapon, 0);
        else if (path.endsWith("_shot") && CharaItems.gun(hand))
            fallback = gunCooldown(attacker, GameConstants.ITEM_COOLDOWNS.getOrDefault(weapon, 0));
        weaponHits.add(new WeaponHit(attacker, weapon, cooldowns.tickCount, fallback));
    }

    private record WeaponHit(ServerPlayer attacker, Item weapon, int hitTick, int fallback) {
        void apply() {
            if (attacker.hasDisconnected() || !GameUtils.isPlayerAliveAndSurvival(attacker)) return;
            var cooldowns = attacker.getCooldowns();
            var current = cooldowns.cooldowns.get(weapon);
            int start = current == null ? hitTick : current.startTime;
            int duration = current == null || current.endTime <= start ? fallback : current.endTime - start;
            if (duration <= 0) return;
            int remaining = quarterCooldown(duration) - (cooldowns.tickCount - start);
            if (remaining > 0) cooldowns.addCooldown(weapon, remaining);
            else if (current != null) cooldowns.removeCooldown(weapon);
            if (weapon == CharaItems.KNIFE) {
                var state = data(attacker);
                if (state != null) state.knifeAt = attacker.level().getGameTime() + Math.max(0, remaining);
            }
        }
    }

    public static int gunCooldown(ServerPlayer player, int ticks) {
        var round = ROUNDS.get(player.level());
        return round != null && round.running && round.judges.containsKey(player.getUUID())
                ? Math.round(ticks * .7F) : ticks;
    }

    public static boolean dodge(Player victim, Player attacker) {
        return dodge(victim, attacker, true);
    }

    public static boolean dodge(Player victim, Player attacker, boolean allowMiss) {
        if (!(victim instanceof ServerPlayer p)) return false;
        var round = ROUNDS.get(p.level());
        if (round == null || !round.running) return false;
        var judge = round.judges.get(p.getUUID());
        if (judge == null) return false;
        long now = p.level().getGameTime();
        if (now < judge.safeUntil) return true;
        if (allowMiss && judge.miss && attacker == round.owner) {
            judge.miss = false;
            judge.safeUntil = now + 18;
            var side = p.getLookAngle().cross(new net.minecraft.world.phys.Vec3(0, 1, 0)).normalize();
            if (!p.level().noCollision(p, p.getBoundingBox().move(side))) side = side.scale(-1);
            if (p.level().noCollision(p, p.getBoundingBox().move(side))) {
                p.push(side.x * .48, .08, side.z * .48);
                p.hurtMarked = true;
            }
            CharaPackets.fx(p, CharaPackets.FxType.MISS, p.position().add(0, 2, 0));
            CharaReplay.judgeMiss(p, attacker);
            for (var viewer : List.of(p, round.owner)) {
                CharaPackets.say(viewer, "miss");
                sound(viewer, CharaSounds.JUDGE_EYEFLASH);
            }
            round.broadcast(p.serverLevel(), "", null);
            return true;
        }
        if (!judge.shield || attacker == null || attacker == victim) return false;
        judge.shield = false;
        judge.safeUntil = now + 12;
        CharaPackets.fx(p, CharaPackets.FxType.KNIFE_BLUE, p.position().add(0, 1, 0));
        if (attacker instanceof ServerPlayer source && source.getMainHandItem().is(CharaItems.KNIFE))
            CharaPackets.knifeAction(source, "impact", 0);
        CharaReplay.judgeShield(p, attacker);
        sound(p, CharaSounds.HEART_CRACK);
        round.broadcast(p.serverLevel(), "", null);
        return true;
    }

    public static boolean locked(Level level) {
        if (!(level instanceof ServerLevel)) return false;
        var round = ROUNDS.get(level);
        return round != null && round.phase != null;
    }

    private void checkJudgement(ServerLevel level, CharaRoleData data) {
        int oldJudges = data.judges, oldSurvivors = data.survivors;
        data.judges = data.limit = 0;
        data.survivors = countSurvivors(level, owner, null, player -> {
            if (judges.containsKey(player.getUUID())) data.judges++;
        });
        if (!soloPreview && data.judges == 0 && data.survivors == 0 && data.level == 19) {
            CharaPackets.knifeAction(owner, "final", 13);
            data.changeLevel(20);
            advance(owner, data, 19);
            data.publish();
        } else if (oldJudges != data.judges || oldSurvivors != data.survivors || pulse == 10) data.publish();
    }

    private void tick(ServerLevel level) {
        if (phase != null) {
            each(level, viewer -> {
                Vec3 anchor = anchors.computeIfAbsent(viewer.getUUID(), ignored -> viewer.position());
                viewer.setDeltaMovement(Vec3.ZERO);
                if (viewer.position().distanceToSqr(anchor) > .0001)
                    viewer.teleportTo(anchor.x, anchor.y, anchor.z);
            });
            if (level.getServer().getTickCount() - eraseEnd >= 0) {
                if (phase == Finale.PHASE_CHOICE) {
                    startErase(level);
                    return;
                }
                unlock(level);
                var end = SREGameRoundEndComponent.KEY.get(level);
                end.CustomWinnerPlayers.clear();
                // 结算统计晚于职业组件清理，必须在锁定结束时记下唯一胜者。
                end.CustomWinnerPlayers.add(owner.getUUID());
                end.CustomWinnerTitle = Component.translatable("message.noellesroles.chara.erase")
                        .withStyle(style -> style.withFont(org.agmas.noellesroles.Noellesroles.id("ut_pixel")));
                end.CustomWinnerSubtitle = null;
                RoleUtils.customWinnerWin(level, "chara", ModRoles.CHARA.color());
                // 抹除已经完成淡出，下一刻仍由正常停局流程生成结算快照。
                var game = SREGameWorldComponent.KEY.get(level);
                if (game.getGameStatus() == SREGameWorldComponent.GameStatus.STOPPING)
                    game.setFade(GameConstants.FADE_TIME + GameConstants.FADE_PAUSE);
            }
            return;
        }
        if (owner != null && owner.serverLevel() != level && CowboyDuelManager.isInDuel(owner.getUUID())) {
            if (running) setRunning(level, false);
            if (duration > 0 && timeRemaining > 0) {
                var clock = SREGameTimeComponent.KEY.get(level);
                if (clock.getTime() < Math.max(40, timeRemaining)) clock.setTime(Math.max(60, timeRemaining));
            }
            return;
        }
        var d = data(owner);
        boolean desperado = MomentManager.isDesperadoActive(level);
        if (desperado && !GameUtils.isPlayerAliveAndSurvival(owner)) {
            if (running) setRunning(level, false);
            return;
        }
        if (d == null || !GameUtils.isPlayerAliveAndSurvival(owner) || owner.serverLevel() != level) {
            var departed = owner;
            leave(level, departed);
            failCharaRewind(level, departed, null);
            return;
        }
        if (owner == null || duration == 0 || d.erased) return;
        boolean active = !combatPaused(level) && MomentManager.isActive(level, CHARA_JUDGEMENT);
        if (active != running) setRunning(level, active);
        if (d.refugeeHijack || timeRemaining > 0) {
            var clock = SREGameTimeComponent.KEY.get(level);
            if (clock.getTime() < Math.max(40, timeRemaining)) clock.setTime(Math.max(60, timeRemaining));
        }
        if (!running) return;
        if (desperado) {
            if (++pulse % 10 == 0) vision(level);
            return;
        }
        timeRemaining = Math.max(0, timeRemaining - 1);
        if (timeRemaining == 300 && !hurrySent) {
            hurrySent = true;
            CharaPackets.say(owner, "genocide_hurry");
        }
        if (timeRemaining == 0) {
            checkJudgement(level, d);
            if (locked(level) || !running || d.level >= 20) return;
            var doomed = owner;
            d.judgeLoss = true;
            if (!RefugeeComponent.KEY.get(level).isCharaRewindOwner(doomed.getUUID())) {
                CharaReplay.genocideTimeout(doomed);
                CharaPackets.say(doomed, "genocide_timeout");
                each(level, p -> {
                    sound(p, CharaSounds.HEART_SHATTER);
                    CharaPackets.hud(p, "genocide.timeout", 0xFF3047);
                });
            }
            GameUtils.forceKillPlayer(doomed, true, null, Noellesroles.id("chara_genocide_timeout"));
            if (running || duration > 0) stop(level);
            return;
        }
        if (++pulse % 10 == 0) {
            checkJudgement(level, d);
            if (running) vision(level);
            if (running && pulse % 20 == 0) broadcast(level, "", null);
        }
    }

    public static void roleChanged(Level world, UUID id) {
        if (world instanceof ServerLevel level && ROUNDS.containsKey(level)
                && level.getPlayerByUUID(id) instanceof ServerPlayer sp) leave(level, sp);
    }

    private static void failCharaRewind(ServerLevel level, ServerPlayer player, @Nullable ResourceLocation reason) {
        var refugee = RefugeeComponent.KEY.get(level);
        if (!refugee.isCharaRewindOwner(player.getUUID()) || refugee.isPendingRestore) return;
        boolean hijack = refugee.isCharaHijackActive;
        boolean timeout = Noellesroles.id("chara_genocide_timeout").equals(reason);
        if (hijack) {
            String outcome = timeout ? "timeout" : "repel";
            CharaArchiveSavedData.get(level).recordHijackOutcome(player, outcome);
            CharaReplay.hijack(player, outcome);
        } else {
            CharaReplay.genocideRewind(player, timeout);
        }
        refugee.onCharaRewindFailed(player, reason);
        if (!player.hasDisconnected() && !GameConstants.DeathReasons.DISCONNECT.equals(reason)) {
            CharaPackets.say(player, hijack ? (timeout ? "hijack_timeout" : "hijack_loss")
                    : (timeout ? "genocide_rewind_timeout" : "genocide_rewind_loss"));
        }
    }

    static void leave(ServerLevel level, ServerPlayer player) {
        var round = ROUNDS.get(level);
        if (round == null) return;
        var id = player.getUUID();
        if (CharaRole.fallen(player)) round.fallenPlayers.add(id);
        round.forgetKiller(id);
        round.killerFleeWatch.values().removeIf(alert -> alert.charaId().equals(id));
        round.vision.observers.remove(id);
        if (round.duration > 0) strip(player);
        if (round.judges.remove(id) != null) round.updateLastJudge();
        round.clearVision(player);
        round.vision.noise.remove(id);
        round.vision.parried.remove(id);
        round.peace.wards.remove(id);
        round.peace.wakeups.remove(id);
        round.peace.wakeups.values().removeIf(progress -> progress.rescuer().equals(id));
        round.peace.stashedWeapons.remove(id);
        round.peace.redeemedKillers.remove(id);
        if (round.peace.pacifiedKillers.remove(id)) syncPacifiedToKillers(level);
        boolean changed = round.preyMarks.remove(id) != null;
        changed |= round.preyMarks.values().removeIf(mark -> mark.ownerId.equals(id));
        round.vision.bellRevealed.remove(id);
        var broken = round.brokenSlots.remove(id);
        var seal = round.cuts.remove(id);
        if (broken != null || seal != null) round.syncBroken(player, false);
        changed |= round.vulnerableUntil.remove(id) != null;
        if (changed || broken != null) round.knifeRevision++;
        round.pendingSlashes.remove(id);
        if (player == round.owner) {
            if (RefugeeComponent.KEY.get(level).isCharaRewindOwner(id)) {
                round.brokenSlots.clear();
                round.cuts.clear();
                round.preyMarks.clear();
            }
            buffs(player, false);
            round.stop(level);
            round.owner = null;
            var d = data(player);
            if (d != null) {
                d.judgementActive = false;
                d.erased = false;
            }
        }
        refreshAtmosphere(level, player);
        if (round.owner != null && !player.hasDisconnected()) {
            CharaPackets.play(player, CharaPackets.Scene.CLEAR);
            if (player.level() == level && round.publicTier > 0) round.sendAtmosphere(player);
        }
    }

    private static void reset(ServerLevel level) {
        var round = ROUNDS.remove(level);
        syncPacifiedToKillers(level);
        if (round != null) {
            round.nativeCharaRefugees.clear();
            round.nativeLines.clear();
            round.preyMarks.clear();
            round.brokenSlots.clear();
            round.cuts.clear();
            round.bells = 0;
            round.peace.redeemedKillers.clear();
            round.peace.stashedWeapons.clear();
            round.peace.wakeups.clear();
            round.stop(level);
        }
    }

    private void stop(ServerLevel level) {
        if (phase != null) unlock(level);
        if (running) setRunning(level, false);
        if (duration > 0) MomentManager.end(level, CHARA_JUDGEMENT);
        if (duration > 0) each(level, CharaMeta::strip);
        each(level, this::clearVision);
        duration = pulse = 0;
        timeRemaining = initialDuration = maxDuration = 0;
        lockUntil = -1;
        nextLock = 120;
        openingSent = false;
        armed = false;
        armedBellPos = null;
        vision.bellRevealed.clear();
        vulnerableUntil.clear();
        knifeRevision++;
        judges.clear();
        pendingSlashes.clear();
        publicTier = 0;
        each(level, p -> {
            CharaPackets.play(p, CharaPackets.Scene.CLEAR);
            syncBroken(p, false);
            sendAtmosphere(p);
        });
    }
}
