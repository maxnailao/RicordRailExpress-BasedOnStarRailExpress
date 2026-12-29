package org.agmas.noellesroles.game.transition;

import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameInitialized;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.constants.SERoles;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.agmas.noellesroles.game.transition.RoleTransitionTheme.*;
import static org.agmas.noellesroles.game.transition.RoleTransitionTier.*;

public final class RoleTransitionRules {
    public enum Cause {
        GAMEPLAY, REASSIGNMENT, REVIVAL, SILENT
    }

    private static final Rule FACTION_NORMAL = new Rule(FACTION, NORMAL, 0, false, true);
    private static final Rule AWAKENING_NORMAL = new Rule(AWAKENING, NORMAL, 0, false, true);
    private static final Rule AWAKENING_GRAND = new Rule(AWAKENING, GRAND, 0, false, true);
    private static final Rule PRIEST = new Rule(AWAKENING, GRAND, 0, false, false);
    private static final Rule CORRUPTION_NORMAL = new Rule(CORRUPTION, NORMAL, 0, false, true);
    private static final Rule CORRUPTION_GRAND = new Rule(CORRUPTION, GRAND, 0, false, true);
    private static final Rule DISGUISE_NORMAL = new Rule(DISGUISE, NORMAL, 0, false, true);
    private static final Rule FATE_NORMAL = new Rule(FATE, NORMAL, 0, false, true);
    private static final Rule FATE_GRAND = new Rule(FATE, GRAND, 0, false, true);
    private static final long QUICK_WINDOW_MS = 3000;

    private static final Map<RolePair, Rule> PAIRS = Map.of(
            new RolePair(ModRoles.CLOCKMAKER_ID, ModRoles.PRIEST_ID), PRIEST,
            new RolePair(ModRoles.PRE_WITCH_ID, ModRoles.MAJO_ID), CORRUPTION_GRAND,
            new RolePair(ModRoles.CONVICT_ID, ModRoles.JAILER_ID), AWAKENING_NORMAL,
            new RolePair(BounsRoles.BEE_WORKER.identifier(), BounsRoles.BEE_QUEEN.identifier()), AWAKENING_NORMAL,
            new RolePair(BounsRoles.BEE_WASP.identifier(), BounsRoles.BEE_QUEEN.identifier()), AWAKENING_NORMAL,
            new RolePair(ModRoles.NOSTALGIST_ID, TMMRoles.KILLER.identifier()), CORRUPTION_NORMAL,
            new RolePair(ModRoles.BANYANZHE_ID, ModRoles.IMITATOR_ID), DISGUISE_NORMAL);

    private static final Map<ResourceLocation, Rule> BY_SOURCE = Map.of(
            ModRoles.ADMIRER_ID, CORRUPTION_NORMAL,
            ModRoles.HUANYING_ID, DISGUISE_NORMAL,
            SERoles.AMNESIAC.identifier(), DISGUISE_NORMAL,
            ModRoles.THOUSAND_FACES_ID, DISGUISE_NORMAL,
            ModRoles.PUPPETEER_ID, DISGUISE_NORMAL,
            ModRoles.GAMBLER_ID, FATE_GRAND,
            SERoles.INITIATE.identifier(), FATE_NORMAL);

    private static final Map<ResourceLocation, Rule> BY_TARGET = Map.ofEntries(
            Map.entry(ModRoles.BETTER_VIGILANTE.identifier(), AWAKENING_GRAND),
            Map.entry(TraitorAndModifiers.TRAITOR_ID, CORRUPTION_GRAND),
            Map.entry(ModRoles.CORRUPT_COP_ID, new Rule(CORRUPTION, GRAND, 0xC92434, true, false)),
            Map.entry(ModRoles.WHITE_KNIGHT.identifier(), knight(0x73F57A)),
            Map.entry(ModRoles.RED_KNIGHT.identifier(), knight(0xFF3833)),
            Map.entry(ModRoles.BLACK_KNIGHT.identifier(), knight(0xA34DFF)),
            Map.entry(ModRoles.SOUL_APOSTLE.identifier(), knight(0xF4C860)),
            Map.entry(ModRoles.BLOOD_JUDGE.identifier(), knight(0xC81E32)),
            Map.entry(ModRoles.PALE_KNIGHT.identifier(), knight(0x70F2FF)),
            Map.entry(RedHouseRoles.REMILIA_BLOOD_SERVANT_ID, CORRUPTION_NORMAL),
            Map.entry(ModRoles.MAFIOSO_ID, CORRUPTION_NORMAL),
            Map.entry(ModRoles.JANITOR_ID, CORRUPTION_NORMAL),
            Map.entry(ModRoles.NUTRITIONIST_ID, CORRUPTION_NORMAL),
            Map.entry(ModRoles.PARASOL_ID, CORRUPTION_NORMAL),
            Map.entry(BounsRoles.BEE_WORKER.identifier(), FATE_NORMAL),
            Map.entry(BounsRoles.BEE_WASP.identifier(), FATE_NORMAL));

    private static final Map<ServerLevel, Round> ROUNDS = new HashMap<>();

    private RoleTransitionRules() {
    }

    public static void register() {
        OnGameInitialized.EVENT.register(ROUNDS::remove);
        OnGameEnd.EVENT.register((level, game) -> ROUNDS.remove(level));
        ServerWorldEvents.UNLOAD.register((server, level) -> ROUNDS.remove(level));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                forget(ROUNDS.get(origin), player.getUUID()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID uuid = handler.player.getUUID();
            for (Round round : ROUNDS.values()) {
                forget(round, uuid);
            }
        });
    }

    private static void forget(Round round, UUID uuid) {
        if (round != null) {
            round.lastChanges.remove(uuid);
            round.enteredPuppet.remove(uuid);
        }
    }

    public static ResourceLocation captureOldDisplayRole(Player player, SRERole oldRole) {
        if (ModRoles.BANYANZHE_ID.equals(oldRole.identifier())) {
            var disguise = ModComponents.BANYANZHE.maybeGet(player).orElse(null);
            if (disguise != null && disguise.disguiseRoleId != null) {
                return disguise.disguiseRoleId;
            }
        }
        return oldRole.identifier();
    }

    public static void send(ServerPlayer player, SRERole oldRole, SRERole newRole, ResourceLocation oldDisplayRole,
            boolean noEventCall, Cause cause) {
        if (cause == Cause.SILENT || oldDisplayRole == null || oldRole == null || newRole == null
                || oldRole.identifier().equals(newRole.identifier())) {
            return;
        }
        var payload = resolve(player, oldRole, newRole, oldDisplayRole, noEventCall, cause);
        if (payload != null) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    @Nullable
    private static RoleTransitionPayload resolve(ServerPlayer player, SRERole oldRole, SRERole newRole,
            ResourceLocation oldDisplayRole, boolean noEventCall, Cause cause) {
        if (SREGameWorldComponent.KEY.get(player.serverLevel()).getGameStatus() != GameStatus.ACTIVE) {
            return null;
        }

        var source = oldRole.identifier();
        var target = newRole.identifier();
        Round round = ROUNDS.computeIfAbsent(player.serverLevel(), level -> new Round());
        long now = Util.getMillis();
        if (ModRoles.MONOKUMA_ID.equals(target) || ModRoles.isLooseEndVariant(newRole)
                || newRole == ModRoles.CHARA && RefugeeComponent.KEY.get(player.level()).isHijacker(player.getUUID())) {
            round.lastChanges.put(player.getUUID(), new Change(now, target, false));
            return null;
        }
        boolean puppet = cause == Cause.GAMEPLAY && ModRoles.PUPPETEER_ID.equals(source) && newRole.isKillerTeam();
        boolean repeatedPuppet = puppet && !round.enteredPuppet.add(player.getUUID());
        var previous = round.lastChanges.get(player.getUUID());
        boolean quick = noEventCall || ModRoles.THOUSAND_FACES_ID.equals(target)
                || ModRoles.PUPPETEER_ID.equals(target) || repeatedPuppet
                || previous != null && now - previous.time() < QUICK_WINDOW_MS;

        if (ModRoles.CORRUPT_COP_ID.equals(target) && cause == Cause.GAMEPLAY) quick = false;
        Rule rule = cause == Cause.REASSIGNMENT ? FACTION_NORMAL
                : select(source, target, newRole, cause == Cause.REVIVAL, puppet);
        round.lastChanges.put(player.getUUID(), new Change(now, target, quick));
        return new RoleTransitionPayload(source, target, oldDisplayRole, rule.theme().id(), rule.tier().id(),
                quick, rule.accent(), rule.mute(), rule.banner() && !quick, false);
    }

    public static boolean isQuickChange(ServerPlayer player, ResourceLocation role) {
        Round round = ROUNDS.get(player.serverLevel());
        Change change = round == null ? null : round.lastChanges.get(player.getUUID());
        return change != null && change.quick() && change.role().equals(role)
                && Util.getMillis() - change.time() < 2000;
    }

    private static Rule select(ResourceLocation source, ResourceLocation target, SRERole newRole,
            boolean revived, boolean puppet) {
        Rule pair = PAIRS.get(new RolePair(source, target));
        if (pair != null) {
            return pair;
        }
        Rule destination = BY_TARGET.get(target);
        if (destination != null && !destination.banner()) {
            return destination;
        }
        if (revived) {
            return destination == FATE_NORMAL ? FATE_NORMAL : CORRUPTION_NORMAL;
        }
        if (puppet) {
            return DISGUISE_NORMAL;
        }
        if ((ModRoles.CONVICT_ID.equals(source) || ModRoles.VULTURE_ID.equals(source))
                && newRole.isKillerTeam()) {
            return CORRUPTION_NORMAL;
        }
        if (destination != null) {
            return destination;
        }
        return BY_SOURCE.getOrDefault(source, FACTION_NORMAL);
    }

    public static RoleTransitionPayload createPreWitchPreview(boolean quick) {
        return new RoleTransitionPayload(ModRoles.PRE_WITCH_ID, ModRoles.MAJO_ID, ModRoles.PRE_WITCH_ID,
                CORRUPTION.id(), GRAND.id(), quick, 0, false, !quick, false, true);
    }

    public static RoleTransitionPayload openingTicket(ResourceLocation role) {
        return new RoleTransitionPayload(role, role, role, FACTION.id(), NORMAL.id(), false, 0, false, false, true);
    }

    private static Rule knight(int accent) {
        return new Rule(CORRUPTION, GRAND, accent, true, false);
    }

    private record Rule(RoleTransitionTheme theme, RoleTransitionTier tier, int accent, boolean mute,
            boolean banner) {
    }

    private record RolePair(ResourceLocation oldRole, ResourceLocation newRole) {
    }

    private record Change(long time, ResourceLocation role, boolean quick) {
    }

    private static final class Round {
        private final Map<UUID, Change> lastChanges = new HashMap<>();
        private final Set<UUID> enteredPuppet = new HashSet<>();
    }
}
