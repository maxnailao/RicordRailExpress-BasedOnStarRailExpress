package org.agmas.noellesroles.game.apocalypse;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameInitialized;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnRoleSkillUse;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.ParticleFx;
import net.exmo.sre.meeting.MeetingManager;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.ModifierRemoved;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.apocalypse.ApocalypseSyncPayload.Highlight;
import org.agmas.noellesroles.game.apocalypse.ApocalypseSyncPayload.Line;
import org.agmas.noellesroles.game.apocalypse.ApocalypseSyncPayload.LineState;
import org.agmas.noellesroles.game.apocalypse.ApocalypseSyncPayload.Stage;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.game.moment.MomentManager;
import org.agmas.noellesroles.game.moment.MomentType;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.ReplayEventLog;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SERoles;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Act;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSyncPayload.Event;

public final class ApocalypseManager {
    public static final ResourceLocation JUDGE_TIMEOUT = Noellesroles.id("blood_judge_timeout");

    public enum Knight {
        WHITE(Act.ACT_1_HORSEMEN), RED(Act.ACT_1_HORSEMEN), BLACK(Act.ACT_1_HORSEMEN), PALE(Act.ACT_1_HORSEMEN),
        SOUL(Act.ACT_2_DUALITY), JUDGEMENT(Act.ACT_2_DUALITY);

        public final Act act;

        Knight(Act act) { this.act = act; }

        private static final Knight[] ALL = values();
        private final String id = name().toLowerCase(Locale.ROOT);

        public String id() {
            return id;
        }

        SRERole host() {
            return switch (this) {
                case WHITE -> ModRoles.POISONER;
                case RED -> ModRoles.ILIKEMONEY;
                case BLACK -> ModRoles.PELICAN;
                case PALE -> SERoles.NECROMANCER;
                case SOUL -> ModRoles.XUNDAOZHE;
                case JUDGEMENT -> ModRoles.CORRUPT_COP;
            };
        }

        ApocalypseKnightRole role() {
            return (ApocalypseKnightRole) switch (this) {
                case WHITE -> ModRoles.WHITE_KNIGHT;
                case RED -> ModRoles.RED_KNIGHT;
                case BLACK -> ModRoles.BLACK_KNIGHT;
                case PALE -> ModRoles.PALE_KNIGHT;
                case SOUL -> ModRoles.SOUL_APOSTLE;
                case JUDGEMENT -> ModRoles.BLOOD_JUDGE;
            };
        }

        static Knight forRole(SRERole role, boolean awakened) {
            if (role == null) return null;
            for (Knight knight : ALL) {
                if (role == (awakened ? knight.role() : knight.host())) return knight;
            }
            return null;
        }
    }

    static final class Progress {
        final Set<UUID> poisonKills = new HashSet<>();
        final Set<UUID> swallowed = new HashSet<>();
        final DualityCombat.State dual = new DualityCombat.State();
        int moodUses;
        int revives;
        int trial;
        int exposure;
        int digested;
        int digest;
        int weaponCooldown;
        int bountyCooldown;
        int hookCooldown;
        int bountyTime;
        int bountyExposure;
        int soulfire;
        int harvestedSouls;
        UUID bounty;
        ResourceLocation pendingSkillId;
        int pendingSkillCooldown;
        List<Line> sealedLines = List.of();
        boolean sealed;
        boolean trialStarted;
        boolean digestWarning;
        Knight host;
        SRERole originalRole;

        void queueSkillCooldown(Knight knight, int cooldown) {
            pendingSkillId = Noellesroles.id("apocalypse_" + knight.id());
            pendingSkillCooldown = cooldown;
        }
    }

    static final class Round {
        final Map<UUID, Progress> progress = new HashMap<>();
        final Map<UUID, SentStatus> sent = new HashMap<>();
        final Set<UUID> doctors = new HashSet<>();
        final Set<UUID> sheriffs = new HashSet<>();
        final Set<UUID> timeoutDeaths = new HashSet<>();
        final EnumSet<Knight> revealed = EnumSet.noneOf(Knight.class);
        boolean lastPaused;
        final TrumpetOmenManager omen = new TrumpetOmenManager();
        final ApocalypseCombat combat = new ApocalypseCombat();
        boolean initialized, startingTeamsCaptured;
        int startingCount;
        boolean judgeDirectVictory;
        UUID winningJudge;
        long ticks;
        int initialDuration;
        int omenCount;
        boolean everRevealed;
        boolean corruptCopStarted;
        SREGameRoundEndComponent.RoundEndData previousResult;
        List<PlayerBodyEntity> bodies = List.of();
        boolean bodiesDirty = true;

        Progress progress(ServerPlayer player) {
            return progress.computeIfAbsent(player.getUUID(), id -> new Progress());
        }
    }

    private record SentStatus(ApocalypseSyncPayload packet, Map<Integer, BlockPos> fallbackPositions) {
        private static SentStatus from(ApocalypseSyncPayload packet) {
            Map<Integer, BlockPos> positions = null;
            for (Highlight mark : packet.highlights()) {
                if (mark.fallbackPosition() == null) continue;
                if (positions == null) positions = new HashMap<>();
                positions.put(mark.entityId(), mark.fallbackPosition());
            }
            return new SentStatus(packet, positions == null ? Map.of() : positions);
        }
    }

    private record StatusViewer(ServerPlayer player, boolean alive, Knight knight, Knight host,
                                Progress progress, SentStatus previous) {}

    private record HighlightTarget(Entity entity, int color, boolean instinctOnly, Collection<ServerPlayer> tracking) {
        private HighlightTarget(Entity entity, int color, boolean instinctOnly) {
            this(entity, color, instinctOnly, PlayerLookup.tracking(entity));
        }

        private Highlight forViewer(ServerPlayer viewer, SentStatus previous, boolean refreshPositions) {
            int id = entity.getId();
            BlockPos position = null;
            if (!tracking.contains(viewer)) {
                if (previous != null && !refreshPositions) position = previous.fallbackPositions().get(id);
                if (position == null) position = entity.blockPosition();
            }
            return new Highlight(id, color, instinctOnly, position);
        }
    }

    private static final Map<ServerLevel, Round> ROUNDS = new HashMap<>();

    private ApocalypseManager() {}

    public static void register() {
        SeventhSealManager.register();
        ApocalypseSyncPayload.register();
        ApocalypseCommand.register();
        RoleSkill.register(Knight.SOUL.role(), skill("soul", DualityCombat::soul).noCastCCA(true).showOnHud(false).build());
        registerSkill(Knight.JUDGEMENT, config().courtCooldownSeconds, DualityCombat::court);
        DualityCombat.register();
        registerSkill(Knight.WHITE, config().whitePulseCooldownSeconds, WhiteKnightRole::pulse);
        registerSkill(Knight.RED, config().redRageCooldownSeconds, RedKnightRole::rage);
        registerSkill(Knight.PALE, config().paleReapCooldownSeconds, PaleKnightRole::reap);
        RoleSkill.register(Knight.BLACK.role(),
                skill("black", BlackKnightRole::devour).cooldownTicks(ticks(config().blackDevourCooldownSeconds)).build(),
                skill("release", BlackKnightRole::release).shifted(true).noCastCCA(true).build());
        OnRoleSkillUse.AFTER.register(ApocalypseManager::applySkillCooldown);
        OnGameInitialized.EVENT.register(level -> {
            clear(level);
            Round round = round(level);
            round.initialized = true;
            var results = SREGameRoundEndComponent.KEY.get(level).players;
            round.previousResult = results.isEmpty() ? null : results.getFirst();
        });
        OnGameTrueStarted.EVENT.register(level -> {
            Round round = round(level);
            if (round.startingTeamsCaptured) return;
            captureTeams(level, round);
            round.initialDuration = SREGameTimeComponent.KEY.get(level).getResetTime();
            ApocalypseChronicleSavedData.get(level).beginRound(level);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                ApocalypseChronicleSavedData.get(handler.player.serverLevel()).packet().send(handler.player));
        ModdedRoleRemoved.EVENT.register(ApocalypseManager::onRoleRemoved);
        ModifierRemoved.EVENT.register(ApocalypseManager::onModifierRemoved);
        io.wifi.starrailexpress.event.OnDeathWithBody.EVENT.register((victim, killer, reason, body) -> {
            if (!(victim instanceof ServerPlayer player)) return;
            clearSeals(player);
            if (body == null) return;
            var current = currentRound(player.serverLevel());
            if (current != null) current.bodiesDirty = true;
            if (SeventhSealManager.isAshDeath(reason)) {
                body.addTag("seventh_seal_ash");
                body.getComponent().setAshen(true);
            }
            var corpse = body.getComponent().getCorpseInventory();
            boolean changed = false;
            for (int slot = 0; slot < corpse.getContainerSize(); slot++) {
                if (!ApocalypseItems.isSeal(corpse.getItem(slot))) continue;
                corpse.setItem(slot, ItemStack.EMPTY);
                changed = true;
            }
            if (changed) body.getComponent().sync();
        });
        OnGameEnd.EVENT.register((level, component) -> {
            Round round = currentRound(level);
            var result = SREGameRoundEndComponent.KEY.get(level);
            // 胜负枚举跨局保留，只有本局 setRoundEndData 重新创建的名单才代表实际结算。
            boolean settled = round != null && round.initialized && !result.players.isEmpty()
                    && result.players.getFirst() != round.previousResult && switch (result.getWinStatus()) {
                        case NONE, NOT_MODIFY, NO_PLAYER -> false;
                        default -> true;
                    };
            // 先收掉本局界面，避免清理包覆盖随后发出的轮回演出。
            ApocalypseChronicleSyncPayload.effect(Event.CLEAR).broadcast(level);
            var data = ApocalypseChronicleSavedData.get(level);
            boolean judgeWon = settled && ((round != null && round.judgeDirectVictory)
                    || "sixth_seal_judgement".equals(result.CustomWinnerID));
            if (judgeWon && (data.currentAct() == Act.ACT_2_DUALITY || data.currentAct() == Act.ACT_3_SEVENTH_SEAL)) {
                SeventhSealManager.clear(level);
                clear(level);
                SeventhSealManager.finishJudgeVictory(level, data, round == null ? null : round.winningJudge);
                return;
            }
            boolean seventhHandled = SeventhSealManager.end(level, settled);
            clear(level);
            if (seventhHandled) return;
            if (settled) data.settle(level, true);
            else data.interruptSeventhSeal(level);
        });
        OnPlayerDeathWithKiller.EVENT.register(ApocalypseManager::beforeDeath);
        OnPlayerDeathWithKiller.FINAL_EVENT.register(ApocalypseManager::afterDeath);
        ServerTickEvents.START_WORLD_TICK.register(ApocalypseManager::tickShieldPause);
        ServerTickEvents.END_WORLD_TICK.register(ApocalypseManager::tick);
        ServerWorldEvents.UNLOAD.register((server, level) -> ROUNDS.remove(level));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                forgetSync(handler.player, handler.player.serverLevel()));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            forgetSync(player, origin);
            forgetSync(player, destination);
            ApocalypseChronicleSavedData.get(destination).packet().send(player);
        });
        ApocalypseCombat.register();
    }

    private static void forgetSync(ServerPlayer player, ServerLevel level) {
        Round round = ROUNDS.get(level);
        if (round != null) {
            round.combat.interruptHooks(player, true);
            round.sent.remove(player.getUUID());
            round.omen.forget(player);
            DualityCombat.interrupt(player, round);
        }
    }

    private static void registerSkill(Knight knight, int seconds, java.util.function.Predicate<ServerPlayer> ability) {
        RoleSkill.register(knight.role(), skill(knight.id(), ability).cooldownTicks(ticks(seconds)).build());
    }

    private static boolean applySkillCooldown(Player player, SRERole role) {
        if (!(player instanceof ServerPlayer serverPlayer) || !ApocalypseKnightRole.isKnight(role)) return true;
        Round round = ROUNDS.get(serverPlayer.serverLevel());
        Progress progress = round == null ? null : round.progress.get(player.getUUID());
        if (progress != null && progress.pendingSkillId != null && progress.pendingSkillCooldown > 0) {
            var ability = SREAbilityPlayerComponent.KEY.get(player);
            // RoleSkill writes the registered default before AFTER. Sync the legacy mirror with the actual cooldown.
            ability.cooldown = progress.pendingSkillCooldown;
            ability.setSkillCooldown(progress.pendingSkillId, progress.pendingSkillCooldown);
            progress.pendingSkillId = null;
            progress.pendingSkillCooldown = 0;
        }
        return true;
    }

    private static RoleSkill.Builder skill(String key, java.util.function.Predicate<ServerPlayer> ability) {
        return RoleSkill.skill(Noellesroles.id("apocalypse_" + key), "skill.noellesroles.apocalypse." + key,
                context -> ability.test(context.player())).announceToSelf(false).showOnHud(true);
    }

    public static boolean isActiveActHost(ServerLevel level, SRERole role) {
        Knight seal = Knight.forRole(role, false);
        return seal != null && seal.act == ApocalypseChronicleSavedData.get(level).currentAct();
    }

    public static int revelationSpawnChance(ServerLevel level, SRERole role, int defaultChance) {
        if (defaultChance <= 0 || !isActiveActHost(level, role)) return 0;
        if (role == ModRoles.XUNDAOZHE) return 0;
        if (role != ModRoles.CORRUPT_COP) return defaultChance;
        return ApocalypseChronicleSavedData.get(level).inscription(Knight.JUDGEMENT) == null
                ? config().act2RevelationChance : config().act2InscribedRevelationChance;
    }

    public static void onCorruptCopAscended(ServerPlayer player) {
        var level = player.serverLevel();
        var modifier = NRModifiers.REVELATION;
        int chance = revelationSpawnChance(level, RoleUtils.getPlayerRole(player), modifier.spawnInfo.enableChance);
        if (chance <= 0 || hasRevelation(player)
                || org.agmas.harpymodloader.SREDisableManager.isModifierDisabled(modifier)) return;
        var modifiers = WorldModifierComponent.KEY.get(level);
        int max = org.agmas.harpymodloader.Harpymodloader.MODIFIER_MAX.getOrDefault(modifier.identifier(), 0);
        if (max != -2 && (max <= 0 || level.players().stream()
                .filter(checkedPlayer(other -> modifiers.isModifier(other, modifier))).count() >= max)) return;
        if (player.getRandom().nextInt(10000) < chance) grantTrial(player);
    }

    public static void onCorruptCopStarted(ServerLevel level) {
        if (!running(level) || ApocalypseChronicleSavedData.get(level).currentAct() != Act.ACT_2_DUALITY) return;
        round(level).corruptCopStarted = true;
        var modifier = NRModifiers.REVELATION;
        if (modifier.spawnInfo.enableChance <= 0 || org.agmas.harpymodloader.SREDisableManager.isModifierDisabled(modifier)) return;
        int chance = config().act2SoulCallChance;
        eachPlayer(level, martyr -> {
            if (!martyr.isAlive() || !alive(martyr) || RoleUtils.getPlayerRole(martyr) != ModRoles.XUNDAOZHE
                    || hasRevelation(martyr) || martyr.getRandom().nextInt(10000) >= chance) return;
            grantTrial(martyr);
            martyr.playNotifySound(SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1F, .55F);
            var notice = message("soul.call").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            martyr.sendSystemMessage(notice);
            martyr.displayClientMessage(notice, true);
        });
    }

    static void eachPlayer(ServerLevel level, Consumer<ServerPlayer> action) {
        eachPlayer(level.players(), action);
    }

    static void eachPlayer(Iterable<ServerPlayer> players, Consumer<ServerPlayer> action) {
        for (var player : players) {
            try {
                action.accept(player);
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Apocalypse update failed for {}", player.getUUID(), error);
            }
        }
    }

    static Predicate<ServerPlayer> checkedPlayer(Predicate<ServerPlayer> condition) {
        return player -> {
            try {
                return condition.test(player);
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Cannot check apocalypse player {}", player.getUUID(), error);
                return false;
            }
        };
    }

    static boolean hasLivingBloodJudge(ServerLevel level) {
        return firstLivingBloodJudge(level) != null;
    }

    static ServerPlayer firstLivingBloodJudge(ServerLevel level) {
        for (var player : level.players()) {
            try {
                if (player.isAlive() && alive(player) && RoleUtils.getPlayerRole(player) == ModRoles.BLOOD_JUDGE)
                    return player;
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Cannot check judge {}", player.getUUID(), error);
            }
        }
        return null;
    }

    static void onAct1SealsCompleted(ServerLevel level) {
        broadcast(level, message("chronicle.act1_ready").withColor(0xFFE6A3), SoundEvents.BELL_RESONATE, 0.72F);
    }

    static void onSixSealsCompleted(ServerLevel level) {
        if (!running(level) || SeventhSealManager.isActiveOrResolved(level)) return;
        if (hasLivingBloodJudge(level)) {
            broadcast(level, message("seventh.suppressed_by_judge").withColor(0xFF8C78), SoundEvents.BELL_RESONATE, 0.58F);
        } else {
            SeventhSealManager.buffer(level, config().seventhSealBufferSeconds);
        }
    }

    static void onActChanged(ServerLevel level) {
        for (ServerLevel world : level.getServer().getAllLevels()) {
            Round round = currentRound(world);
            if (round != null || running(world)) revokeAllRevelations(world, round, false);
        }
    }

    public static ApocalypseConfig config() {
        var settings = NoellesRolesConfig.instance().apocalypse;
        settings.normalizePaleSettings();
        settings.normalizeAct2Settings();
        return settings;
    }

    static Round round(ServerLevel level) {
        return ROUNDS.computeIfAbsent(level, ignored -> new Round());
    }

    static Round currentRound(ServerLevel level) {
        return ROUNDS.get(level);
    }

    static boolean running(ServerLevel level) {
        return SREGameWorldComponent.KEY.get(level).isRunning();
    }

    public static boolean paused(ServerLevel level) {
        return MomentManager.isPaused(level, MomentType.APOCALYPSE)
                || MomentManager.isPaused(level, MomentType.APOCALYPSE_DUALITY)
                || MeetingManager.isActive(level);
    }

    static boolean combatPaused(ServerLevel level) {
        return MeetingManager.isActive(level) || SeventhSealManager.frozen(level)
                || pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent.KEY.get(level).isPendingRestore;
    }

    static int ticks(int seconds) {
        return Math.max(1, seconds) * 20;
    }

    static int seconds(int ticks) {
        return (Math.max(0, ticks) + 19) / 20;
    }

    static ServerPlayer findPlayer(ServerLevel level, UUID id) {
        return level.getPlayerByUUID(id) instanceof ServerPlayer result ? result : null;
    }

    static boolean alive(Player player) {
        return player != null && GameUtils.isPlayerAliveAndSurvival(player);
    }

    static boolean usable(ServerPlayer player, Knight knight) {
        return alive(player) && running(player.serverLevel()) && !combatPaused(player.serverLevel())
                && (knight != Knight.BLACK || !paused(player.serverLevel()))
                && (SREGameWorldComponent.KEY.get(player.serverLevel()).isSkillAvailable
                    || pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent.allowsCombat(player))
                && RoleUtils.getPlayerRole(player) == knight.role();
    }

    private static void captureTeams(ServerLevel level, Round round) {
        if (round.startingTeamsCaptured) return;
        var roles = SREGameWorldComponent.KEY.get(level).getRoles();
        round.startingCount = roles.size();
        roles.forEach((id, role) -> {
            if (role == ModRoles.DOCTOR) round.doctors.add(id);
            if (role.isVigilanteTeam()) round.sheriffs.add(id);
        });
        round.startingTeamsCaptured = true;
    }

    static List<PlayerBodyEntity> bodies(ServerLevel level) {
        return List.copyOf(level.getEntities(TMMEntities.PLAYER_BODY, ApocalypseManager::realBody));
    }

    static boolean realBody(PlayerBodyEntity body) {
        return !body.isRemoved() && body.getPlayerUuid() != null && !body.isCorrupted()
                && !PlayerBodyEntityComponent.KEY.get(body).isFakeBody;
    }

    // 世界末尾才顺延会让只剩一刻的护盾先被组件清除。
    private static void tickShieldPause(ServerLevel level) {
        Round round = ROUNDS.get(level);
        if (round == null || !running(level) || SeventhSealManager.frozen(level)) return;
        boolean paused = paused(level);
        boolean syncPause = paused != round.lastPaused || level.getGameTime() % 20 == 0;
        if (!paused && !round.lastPaused) return;
        round.lastPaused = paused;
        eachPlayer(level, player -> {
            var armor = SREArmorPlayerComponent.KEY.get(player);
            if (paused && !armor.timedArmor.isEmpty()) {
                Knight knight = Knight.forRole(RoleUtils.getPlayerRole(player), true);
                if (knight != null && (knight == Knight.BLACK || combatPaused(level)) && (alive(player) || player.isCreative() && player.isAlive()
                        && round.revealed.contains(knight))) {
                    ApocalypseCombat.pauseTimedShield(player, syncPause || !armor.isTimedArmorPaused());
                    return;
                }
            }
            if (armor.isTimedArmorPaused()) {
                armor.setTimedArmorPaused(false);
                armor.sync();
            }
        });
    }

    private static void tick(ServerLevel level) {
        if (SeventhSealManager.frozen(level)) return;
        if (!running(level)) return;
        Round round = ROUNDS.get(level);
        if (round == null) return;
        boolean paused = paused(level);
        boolean combatPaused = combatPaused(level);
        if (!combatPaused) round.ticks++;
        if (!paused && round.initialDuration > 0 && !round.everRevealed && round.omenCount < 2
                && SREGameWorldComponent.KEY.get(level).getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && ApocalypseChronicleSavedData.get(level).currentAct() == Act.ACT_2_DUALITY) {
            long elapsed = SREGameTimeComponent.KEY.get(level).getTicksFromGameStart();
            if (elapsed * 4 >= (2L + round.omenCount) * round.initialDuration) {
                round.omenCount++;
                if (config().act2AmbientOmenEnabled) ApocalypseChronicleSyncPayload.effect(Event.OMEN).broadcast(level);
            }
        }
        if (!paused && round.revealed.contains(Knight.JUDGEMENT) && !SeventhSealManager.isActiveOrResolved(level)) {
            eachPlayer(level, player -> DualityCombat.tickJudgement(player, round));
        }
        List<ServerPlayer> alive = new ArrayList<>();
        List<ServerPlayer> knights = new ArrayList<>();
        eachPlayer(level, player -> {
            if (!alive(player)) return;
            alive.add(player);
            if (player.isAlive() && Knight.forRole(RoleUtils.getPlayerRole(player), true) != null) knights.add(player);
        });
        boolean momentEnded = !paused && !round.revealed.isEmpty() && knights.isEmpty()
                && level.players().stream().noneMatch(checkedPlayer(player -> player.isAlive()
                        && (player.isCreative() || PelicanManager.isStashed(player))
                        && round.revealed.contains(Knight.forRole(RoleUtils.getPlayerRole(player), true))));
        if (momentEnded) endMoment(level, round);
        // 单独注入雷裁时可能尚无号角，此时仍要推进静默与解链。
        if (!combatPaused && !round.omen.active() && !round.revealed.contains(Knight.SOUL)
                && !round.revealed.contains(Knight.JUDGEMENT)) {
            for (var player : level.players()) {
                var progress = round.progress.get(player.getUUID());
                if (progress == null || progress.dual.silence <= 0) continue;
                try {
                    DualityCombat.tick(player, progress.dual, round);
                    int left = progress.dual.silence;
                    if (left % 20 == 0 || left % 20 == 19)
                        DualityCombat.signal(player, "silence", tag -> tag.putInt("silence", seconds(left)));
                } catch (RuntimeException | LinkageError error) {
                    Noellesroles.LOGGER.warn("Cannot advance silence for {}", player.getUUID(), error);
                }
            }
        }
        round.omen.tick(level, round, alive, paused);
        int revealedMask = revealedMask(round);
        boolean combatActive = revealedMask != 0 || !knights.isEmpty();
        boolean relevant = combatActive || round.omen.active() || alive.stream()
                .anyMatch(checkedPlayer(ApocalypseManager::hasRevelation));
        if (relevant && (round.bodiesDirty || level.getGameTime() % 10 == 0)) {
            round.bodies = bodies(level);
            round.bodiesDirty = false;
        }
        if (combatPaused || !combatActive) {
            round.combat.interruptHooks(null, combatPaused);
        } else {
            // 先推进旧冷却，避免本 tick 刚命中或收链就少算一帧。
            for (ServerPlayer knight : knights) {
                Progress progress = round.progress.get(knight.getUUID());
                if (progress != null && progress.hookCooldown > 0) progress.hookCooldown = Math.max(0,
                        progress.hookCooldown - SeventhSealManager.cooldownStep(level));
            }
            round.combat.tick(level, round, alive);
        }
        if (combatPaused && relevant && level.getGameTime() % 40 == 0) round.combat.refreshPaused(level, round);
        if (!momentEnded && !relevant && round.sent.isEmpty()) return;
        boolean refreshTimers = level.getGameTime() % 20 == 0;
        List<StatusViewer> viewers = new ArrayList<>();
        eachPlayer(level, player -> {
            SRERole role = RoleUtils.getPlayerRole(player);
            boolean playerAlive = alive(player);
            Knight knight = Knight.forRole(role, true);
            if (!playerAlive && (!player.isCreative() || !player.isAlive() || !round.revealed.contains(knight))) {
                knight = null;
            }
            Knight host = playerAlive && knight == null && hasRevelation(player)
                    ? Knight.forRole(role, false) : null;
            var previous = round.sent.get(player.getUUID());
            if (!momentEnded && host == null && !combatActive && !round.omen.active() && previous == null) return;
            Progress progress = host != null || knight != null ? round.progress(player) : null;
            if (host != null && progress.host != host) {
                resetTrial(progress);
                progress.host = host;
            }
            if (knight == Knight.RED || knight == Knight.PALE) {
                progress.weaponCooldown = ApocalypseCombat.weaponCooldown(player, knight);
            }
            if (knight != null && !combatPaused && playerAlive && !(paused && knight == Knight.BLACK)) {
                if (progress.exposure > 0) progress.exposure--;
                if (progress.bountyCooldown > 0) progress.bountyCooldown = Math.max(0,
                        progress.bountyCooldown - SeventhSealManager.cooldownStep(level));
                round.combat.tickKnight(player, knight, progress, round);
            }
            viewers.add(new StatusViewer(player, playerAlive, knight, host, progress, previous));
        });
        if (viewers.isEmpty()) return;

        boolean refreshPositions = level.getGameTime() % 10 == 0;
        List<HighlightTarget> targets = highlightTargets(round, knights);
        for (StatusViewer viewer : viewers) {
            ServerPlayer player = viewer.player();
            try {
                Knight knight = viewer.knight();
                Knight host = viewer.host();
                Progress progress = viewer.progress();
                SentStatus previous = viewer.previous();
                List<Line> lines = List.of();
                Stage stage = Stage.HIDDEN;
                boolean resonance = false;
                if (host != null) {
                    resonance = host.act == Act.ACT_1_HORSEMEN && !round.revealed.isEmpty();
                    if (!progress.sealed || progress.sealedLines.isEmpty()) {
                        lines = trial(player, host, progress, round, alive, resonance, paused || progress.sealed);
                        if (progress.sealed) progress.sealedLines = List.copyOf(lines);
                    } else {
                        lines = progress.sealedLines;
                    }
                    stage = progress.sealed ? Stage.SEALED : Stage.HOST;
                } else if (knight != null) {
                    stage = Stage.KNIGHT;
                    lines = round.combat.status(player, knight, progress, round);
                }
                Knight display = knight == null ? host : knight;
                List<Highlight> highlights = highlights(player, knight, host,
                        round, targets, previous, refreshPositions);
                boolean red = knight == Knight.RED;
                var packet = new ApocalypseSyncPayload(display == null ? "" : display.id(), stage, resonance,
                        revealedMask, lines, highlights, red ? progress.bountyCooldown : 0, red ? progress.bounty : null,
                        red && progress.bounty != null ? progress.bountyTime : 0, (red || knight == Knight.PALE) && combatPaused,
                        knight == Knight.PALE ? progress.hookCooldown : 0);
                if (!momentEnded && !packet.shouldSend(previous == null ? null : previous.packet(), refreshTimers)) continue;
                if (!player.connection.isAcceptingMessages() || !ServerPlayNetworking.canSend(player, ApocalypseSyncPayload.ID)) continue;
                ServerPlayNetworking.send(player, packet);
                if (stage == Stage.HIDDEN && revealedMask == 0 && highlights.isEmpty()) {
                    round.sent.remove(player.getUUID());
                } else {
                    round.sent.put(player.getUUID(), SentStatus.from(packet));
                }
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Cannot sync apocalypse status for {}", player.getUUID(), error);
            }
        }
    }

    private static List<Line> trial(ServerPlayer player, Knight knight, Progress p, Round round,
            List<ServerPlayer> alive, boolean resonance, boolean paused) {
        if (knight.act == Act.ACT_2_DUALITY)
            return DualityCombat.trial(player, knight, p, round, alive, paused);
        var c = config();
        var level = player.serverLevel();
        var lines = new ArrayList<Line>();
        int goal;
        boolean ready;
        boolean advance;
        String key = knight.id() + ".trial";
        Object[] args = {};
        int cost = 0;
        switch (knight) {
            case WHITE -> {
                int kills = resonance ? c.whiteResonanceKills : c.whiteKills;
                boolean killed = p.poisonKills.size() >= kills;
                boolean doctorsDead = round.doctors.stream().noneMatch(id -> alive(level.getPlayerByUUID(id)));
                lines.add(check("white.kills", killed, p.poisonKills.size(), kills));
                if (!resonance) lines.add(check("white.doctor", doctorsDead));
                ready = killed && (resonance || doctorsDead);
                advance = alive.stream().filter(WhiteKnightRole::poisoned).limit(c.whiteSimultaneousPoison).count()
                        >= c.whiteSimultaneousPoison;
                goal = ticks(resonance ? c.whiteResonanceSeconds : c.whiteTrialSeconds);
                args = new Object[]{c.whiteSimultaneousPoison};
            }
            case RED -> {
                int uses = resonance ? c.redResonanceHeals : c.redHeals;
                int balance = resonance ? c.redResonanceBalance : c.redBalance;
                int gold = SREPlayerShopComponent.KEY.get(player).balance;
                boolean noSheriffs = round.sheriffs.isEmpty();
                int percent = (int) Math.ceil(100.0 * alive.size() / Math.max(1, round.startingCount));
                boolean condition = noSheriffs ? percent <= c.redSurvivorPercent
                        : round.sheriffs.stream().noneMatch(id -> alive(level.getPlayerByUUID(id)));
                lines.add(check("red.heals", p.moodUses >= uses, p.moodUses, uses));
                lines.add(check("red.gold", gold >= balance, gold, balance));
                if (!resonance) {
                    lines.add(noSheriffs ? check("red.survivors", condition, percent, c.redSurvivorPercent)
                            : check("red.sheriffs", condition));
                }
                cost = resonance ? c.redResonanceSacrifice : c.redSacrifice;
                ready = p.moodUses >= uses && gold >= Math.max(balance, cost) && (resonance || condition);
                advance = nearBody(player, round, resonance || noSheriffs ? Set.of() : round.sheriffs);
                goal = ticks(resonance ? c.redResonanceSeconds : c.redTrialSeconds);
                if (resonance) key = "red.trial_resonance";
                else if (noSheriffs) key = "red.trial_any";
                args = new Object[]{cost};
            }
            case BLACK -> {
                List<UUID> belly = PelicanManager.getBelly(player.getUUID());
                var roles = SREGameWorldComponent.KEY.get(level);
                boolean civilian = false;
                boolean sheriff = false;
                boolean killer = false;
                for (UUID captive : belly) {
                    SRERole role = roles.getRole(captive);
                    if (role == null) continue;
                    sheriff |= role.isVigilanteTeam();
                    killer |= role.canUseKiller() && !role.isVigilanteTeam();
                    civilian |= role.isInnocent() && !role.isVigilanteTeam();
                }
                int uniqueTarget = Math.min(c.blackUniqueMaximum,
                        Math.max(c.blackUniqueMinimum, blackTarget(level) - c.blackUniqueBelowVictory));
                int heldTarget = resonance ? c.blackResonanceHeld : c.blackHeld;
                boolean held = belly.size() >= heldTarget && (resonance ? sheriff || killer : civilian && sheriff && killer);
                if (resonance) {
                    lines.add(check("black.held_resonance", held, belly.size(), heldTarget));
                } else {
                    lines.add(check("black.swallowed", p.swallowed.size() >= uniqueTarget, p.swallowed.size(), uniqueTarget));
                    lines.add(check("black.held", held, belly.size(), heldTarget, mark(civilian), mark(sheriff), mark(killer)));
                }
                ready = held && (resonance || p.swallowed.size() >= uniqueTarget);
                advance = true;
                goal = ticks(resonance ? c.blackResonanceSeconds : c.blackTrialSeconds);
            }
            case PALE -> {
                int target = resonance ? c.paleResonanceCorpses : c.paleCorpses;
                boolean solo = alive.stream().noneMatch(other -> other != player
                        && isKiller(RoleUtils.getPlayerRole(other)));
                if (!resonance) {
                    lines.add(check("pale.revived", p.revives >= c.paleRevives, p.revives, c.paleRevives));
                    lines.add(check("pale.last_killer", solo));
                }
                lines.add(check("pale.corpses", round.bodies.size() >= target, round.bodies.size(), target));
                ready = round.bodies.size() >= target && (resonance || solo && p.revives >= c.paleRevives);
                advance = nearBody(player, round, Set.of());
                goal = ticks(resonance ? c.paleResonanceSeconds : c.paleTrialSeconds);
            }
            default -> throw new IllegalStateException();
        }
        if (!paused) {
            if (ready && advance) {
                p.trial++;
                if (knight == Knight.BLACK) {
                    if (!p.trialStarted) {
                        broadcast(level, message("trial", player.getDisplayName()), SoundEvents.WARDEN_HEARTBEAT, 0.65F);
                        p.trialStarted = true;
                    }
                    if (p.trial == 1 || p.trial % ticks(c.blackHeartbeatSeconds) == 0) {
                        if (p.trial != 1) sound(level, SoundEvents.WARDEN_HEARTBEAT, 0.6F);
                        ParticleFx.sendCustom(level, Noellesroles.id("apocalypse_trial"), player.position(),
                                ticks(c.blackHeartbeatSeconds) + 5, player.getId(), knight.ordinal());
                    }
                } else {
                    if (p.trial == 1 || p.trial % 20 == 0) {
                        ParticleFx.sendCustom(level, Noellesroles.id("apocalypse_trial"), player.position(),
                                26, player.getId(), knight.ordinal());
                        player.playNotifySound(SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.45F, 0.85F + 0.35F * p.trial / Math.max(1, goal));
                    }
                }
                if (p.trial >= goal && issueSeal(player, knight)) {
                    if (cost > 0) SREPlayerShopComponent.KEY.get(player).addToBalance(-cost);
                    p.trial = goal;
                }
            } else {
                resetTrial(p);
            }
        }
        int progress = p.trial >= goal ? goal : p.trial / 5 * 5;
        lines.add(line(key, p.trial >= goal ? LineState.COMPLETE : LineState.TRIAL, progress, goal, args));
        return lines;
    }

    static boolean isKiller(SRERole role) {
        return role != null && role.isKiller();
    }

    static boolean nearBody(ServerPlayer player, Round round, Set<UUID> eligible) {
        if (!player.isShiftKeyDown()) return false;
        double range = config().ritualCorpseRange;
        return round.bodies.stream().anyMatch(body -> !body.isRemoved() && !body.isNonInteractable()
                && (eligible.isEmpty() || eligible.contains(body.getPlayerUuid()))
                && player.distanceToSqr(body) <= range * range);
    }

    private static String mark(boolean present) {
        return present ? "✓" : "○";
    }

    static Line check(String key, boolean complete, Object... args) {
        return line(key, complete ? LineState.COMPLETE : LineState.PENDING, 0, 0, args);
    }

    static Line line(String key, LineState state, int progress, int target, Object... args) {
        return new Line("apocalypse.hud." + key, java.util.Arrays.stream(args).map(String::valueOf).toList(),
                state, progress, target);
    }

    static MutableComponent message(String key, Object... args) {
        return Component.translatable("message.noellesroles.apocalypse." + key, args);
    }

    static void broadcast(ServerLevel level, Component message, SoundEvent sound, float pitch) {
        eachPlayer(level, player -> {
            player.displayClientMessage(message, true);
            player.sendSystemMessage(message);
        });
        if (sound != null) sound(level, sound, pitch);
    }

    static void sound(ServerLevel level, SoundEvent sound, float pitch) {
        eachPlayer(level, player -> player.playNotifySound(sound, SoundSource.MASTER, 0.8F, pitch));
    }

    static boolean hasRevelation(ServerPlayer player) {
        return player != null && isActiveActHost(player.serverLevel(), RoleUtils.getPlayerRole(player))
                && WorldModifierComponent.KEY.get(player.serverLevel()).isModifier(player, NRModifiers.REVELATION);
    }

    public static boolean isSoulTrialOrSealed(ServerPlayer player) {
        var current = currentRound(player.serverLevel());
        if (current == null || !player.isAlive() || !alive(player) || RoleUtils.getPlayerRole(player) != Knight.SOUL.host()
                || !hasRevelation(player)) return false;
        var progress = current.progress.get(player.getUUID());
        return progress != null && progress.sealed;
    }

    public static boolean isSoulCocoonTrialActive(ServerPlayer martyr) {
        var level = martyr.serverLevel();
        var current = currentRound(level);
        return current != null && current.corruptCopStarted && running(level) && martyr.isAlive() && alive(martyr)
                && RoleUtils.getPlayerRole(martyr) == ModRoles.XUNDAOZHE && hasRevelation(martyr)
                && current.omen.deaths >= DualityCombat.soulDeaths(current);
    }

    public static boolean tryAwakenSoulFromRevival(ServerPlayer martyr, ServerPlayer target) {
        if (!alive(target) || !isSoulCocoonTrialActive(martyr) || DualityCombat.cocoonBlocked(martyr)
                || !reveal(martyr, Knight.SOUL, RevealSource.COCOON, true)) return false;
        var dual = round(martyr.serverLevel()).progress(martyr).dual;
        dual.reviveCount = 1;
        dual.reviveCd = ticks(config().reviveCooldownSeconds);
        SREArmorPlayerComponent.KEY.get(target).addTimedArmor(1, 300, true);
        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 120, 0, false, false));
        DualityCombat.fx(martyr, "ring", target.position(), 300, target.getId(), martyr.getId());
        return true;
    }

    private static void grantRevelationToChosenHosts(ServerLevel level, ServerPlayer awakener) {
        if (NRModifiers.REVELATION.spawnInfo.enableChance <= 0) return;
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(level);
        List<ServerPlayer> newlyGranted = new ArrayList<>();
        eachPlayer(level, other -> {
            if (other == awakener || !alive(other)) return;
            if (!isActiveActHost(level, RoleUtils.getPlayerRole(other))) return;
            if (modifiers.isModifier(other, NRModifiers.REVELATION)) return;
            modifiers.addModifier(other.getUUID(), NRModifiers.REVELATION, false);
            newlyGranted.add(other);
        });
        if (newlyGranted.isEmpty()) return;
        modifiers.sync();
        Component notice = message("revelation_granted").withColor(NRModifiers.REVELATION.color());
        eachPlayer(newlyGranted, granted -> {
            ModifierAssigned.EVENT.invoker().assignModifier(granted, NRModifiers.REVELATION);
            granted.sendSystemMessage(notice);
        });
    }

    private static void revokeAllRevelations(ServerLevel level, Round round, boolean notify) {
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(level);
        List<ServerPlayer> revoked = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            try {
                boolean hadModifier = modifiers.isModifier(player, NRModifiers.REVELATION);
                if (hadModifier) {
                    modifiers.removeModifier(player.getUUID(), NRModifiers.REVELATION, false);
                    revoked.add(player);
                }
                Progress progress = round == null ? null : round.progress.get(player.getUUID());
                if (hadModifier || (progress != null && (progress.sealed || progress.trial > 0))) {
                    clearRevelationProgress(player, progress);
                }
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Cannot revoke revelation for {}", player.getUUID(), error);
            }
        }
        if (revoked.isEmpty()) return;
        modifiers.sync();
        Component notice = message("revelation_revoked").withStyle(ChatFormatting.GRAY);
        for (ServerPlayer player : revoked) {
            try {
                ModifierRemoved.EVENT.invoker().removeModifier(player, NRModifiers.REVELATION);
                if (notify && alive(player)) {
                    player.displayClientMessage(notice, true);
                    player.sendSystemMessage(notice);
                }
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Cannot revoke revelation for {}", player.getUUID(), error);
            }
        }
    }

    private static void clearRevelationProgress(ServerPlayer player, Progress progress) {
        clearSeals(player);
        if (progress == null) return;
        progress.sealed = false;
        progress.sealedLines = List.of();
        if (progress.host == Knight.SOUL || progress.host == Knight.JUDGEMENT)
            DualityCombat.cancelTrial(player, progress);
        progress.host = null;
        resetTrial(progress);
    }

    private static void onModifierRemoved(Player player, org.agmas.harpymodloader.modifiers.SREModifier modifier) {
        if (!NRModifiers.REVELATION.equals(modifier) || !(player instanceof ServerPlayer serverPlayer)) return;
        Round current = currentRound(serverPlayer.serverLevel());
        clearRevelationProgress(serverPlayer, current == null ? null : current.progress.get(serverPlayer.getUUID()));
    }

    static void grantTrial(ServerPlayer player) {
        var modifiers = WorldModifierComponent.KEY.get(player.serverLevel());
        if (!modifiers.isModifier(player, NRModifiers.REVELATION)) {
            modifiers.addModifier(player.getUUID(), NRModifiers.REVELATION, true);
            ModifierAssigned.EVENT.invoker().assignModifier(player, NRModifiers.REVELATION);
        }
        round(player.serverLevel()).sent.remove(player.getUUID());
    }

    private static void endMoment(ServerLevel level, Round round) {
        round.omen.stop(level);
        round.revealed.clear();
        round.combat.clearHazards(level);
        revokeAllRevelations(level, round, true);
        MomentManager.end(level, MomentType.APOCALYPSE);
        MomentManager.end(level, MomentType.APOCALYPSE_DUALITY);
        ReplayEventLog.record("replay.event.apocalypse.end");
    }

    static void prepareHost(ServerPlayer player, Knight knight) {
        var level = player.serverLevel();
        var round = round(level);
        var prior = RoleUtils.getPlayerRole(player);
        if (prior == ModRoles.BLACK_KNIGHT) PelicanManager.onPelicanDeath(player);
        if (RoleUtils.getPlayerRole(player) != knight.host())
            RoleUtils.changeRole(player, knight.host(), true, true, true);
        // 最后一名骑士回到宿主时先结束旧时刻，否则下一刻会撤回刚发出的新印。
        if (ApocalypseKnightRole.isKnight(prior) && !round.revealed.isEmpty()
                && level.players().stream().noneMatch(checkedPlayer(other -> ApocalypseKnightRole.isKnight(RoleUtils.getPlayerRole(other))
                    && (alive(other) || other.isCreative() || PelicanManager.isStashed(other))))) endMoment(level, round);
        clearRevelationProgress(player, round.progress(player));
    }

    static boolean issueSeal(ServerPlayer player, Knight knight) {
        return issueSeal(player, knight, false);
    }

    static boolean issueSeal(ServerPlayer player, Knight knight, boolean forced) {
        if (!isActiveActHost(player.serverLevel(), knight.host())
                || !running(player.serverLevel()) || (!alive(player) && !(forced && player.isCreative() && player.isAlive()))
                || RoleUtils.getPlayerRole(player) != knight.host()) return false;
        if (!forced && !hasRevelation(player)) return false;
        if (forced) grantTrial(player);
        Progress progress = round(player.serverLevel()).progress(player);
        if (progress.sealed) return false;
        progress.host = knight;
        ItemStack seal = new ItemStack(ApocalypseItems.seal(knight));
        if (player.getInventory().getFreeSlot() < 0 || !player.getInventory().add(seal)) return false;
        progress.sealed = true;
        if (knight.act == Act.ACT_2_DUALITY) {
            DualityCombat.signal(player, knight == Knight.SOUL ? "chime" : "stamp");
            return true;
        }
        player.playNotifySound(SoundEvents.BELL_RESONATE, SoundSource.MASTER, 0.9F, 0.75F);
        player.playNotifySound(SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.85F, 0.9F);
        return true;
    }

    static boolean reveal(ServerPlayer player, Knight knight, boolean forced) {
        return reveal(player, knight, forced, !forced);
    }

    private enum RevealSource { SEAL, COMMAND, COCOON }

    static boolean reveal(ServerPlayer player, Knight knight, boolean forced, boolean record) {
        return reveal(player, knight, forced ? RevealSource.COMMAND : RevealSource.SEAL, record);
    }

    private static boolean reveal(ServerPlayer player, Knight knight, RevealSource source, boolean record) {
        boolean forced = source == RevealSource.COMMAND;
        if (!isActiveActHost(player.serverLevel(), knight.host())) return false;
        ServerLevel level = player.serverLevel();
        if (!forced && DualityCombat.silenced(player)) return false;
        if (!running(level) || paused(level)) return false;
        Round round = round(level);
        Progress progress = round.progress(player);
        // 创造模式只能通过调试指令或已发到手的测试印进入觉醒。
        if (!alive(player) && !(player.isCreative() && player.isAlive() && (forced || progress.sealed))) return false;
        SRERole prior = RoleUtils.getPlayerRole(player);
        if (prior == null || !forced && (prior != knight.host() || !hasRevelation(player)
                || source == RevealSource.SEAL && !progress.sealed)) return false;
        if (!ApocalypseKnightRole.isKnight(prior)) progress.originalRole = prior;
        if (PelicanManager.isBellyRole(player) && knight != Knight.BLACK) PelicanManager.onPelicanDeath(player);
        clearSeals(player);
        progress.exposure = ticks(config().exposureSeconds);
        progress.digest = ticks(config().blackDigestSeconds);
        progress.sealed = false;
        progress.sealedLines = List.of();
        // 转职事件已清空旧职业的统一和独立技能冷却，并将新状态发给本人。
        boolean dual = knight.act == Act.ACT_2_DUALITY;
        if (dual) DualityCombat.prepare(player, knight);
        RoleUtils.changeRole(player, knight.role(), true, true, !dual);
        if (dual) DualityCombat.equip(player, knight);
        if (knight == Knight.JUDGEMENT) DualityCombat.startJudgement(player, progress.dual, round);
        knight.role().awaken(player);
        ApocalypseCombat.grantAwakeningShield(player, knight);
        ApocalypseCombat.applyKnightSpeed(player, round);
        ApocalypseCombat.showAwakening(player, knight);
        if (!dual) visualLightning(level, player.getX(), player.getY(), player.getZ());
        if (!dual) visualLightning(level, player.getX() + 2.2, player.getY(), player.getZ() - 1.4);
        var blackout = SREWorldBlackoutComponent.KEY.get(level);
        boolean startBlackout = !blackout.isBlackoutActive();
        if (startBlackout) blackout.triggerBlackout(false, 70);
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.NIGHT_VISION, 100, 0, false, false, false));
        if (!dual) player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 80, 0, false, false, false));
        boolean firstInAct = round.revealed.stream().noneMatch(k -> k.act == knight.act);
        boolean newlyRevealed = round.revealed.add(knight);
        int stage = Math.max(1, round.revealed.size());
        int mask = revealedMask(round);
        MomentType momentType = dual ? MomentType.APOCALYPSE_DUALITY : MomentType.APOCALYPSE;
        if (firstInAct && !MomentManager.isActive(level, momentType)) {
            if (!MomentManager.trigger(level, momentType)) {
                MomentManager.begin(level, momentType);
            }
            if (MomentManager.isActive(level, momentType)) {
                ReplayEventLog.record("replay.event.moment.apocalypse");
            }
        }
        if (knight == Knight.JUDGEMENT) onCorruptCopStarted(level);
        if (firstInAct && newlyRevealed) {
            if (dual) round.omen.start(level, 1, 0);
            else grantRevelationToChosenHosts(level, player);
        }
        ReplayEventLog.record("replay.event.apocalypse.awaken", ReplayEventLog.player(player),
                stage, knight.role().getName());
        if (dual) stage = knight.ordinal() + 1;
        else stage = Integer.bitCount(mask & 15);
        Component stageMessage = newlyRevealed
                ? message("stage." + stage, knight.role().getName()).withColor(knight.role().color()) : null;
        float thunderPitch = newlyRevealed ? 0.5F + stage * 0.1F : 0.72F;
        var cinematic = new ApocalypseCinematicPayload(knight.id(), stage, mask, player.getScoreboardName());
        for (ServerPlayer viewer : level.players()) {
            try {
                if (!viewer.connection.isAcceptingMessages()) continue;
                if (startBlackout) viewer.playNotifySound(TMMSounds.AMBIENT_BLACKOUT, SoundSource.MASTER, 0.75F, 1.0F);
                if (ServerPlayNetworking.canSend(viewer, ApocalypseCinematicPayload.ID)) {
                    ServerPlayNetworking.send(viewer, cinematic);
                }
                if (stageMessage != null) viewer.sendSystemMessage(stageMessage);
                if (!dual) viewer.playNotifySound(SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.MASTER, 0.85F, thunderPitch);
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Cannot send apocalypse reveal to {}", viewer.getUUID(), error);
            }
        }
        round.everRevealed = true;
        if (record) ApocalypseChronicleSavedData.get(level).recordAwakening(level, knight, player);
        return true;
    }

    private static void visualLightning(ServerLevel level, double x, double y, double z) {
        var bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(x, y, z);
        bolt.setVisualOnly(true);
        level.addFreshEntity(bolt);
    }

    private static int revealedMask(Round round) {
        int mask = 0;
        for (Knight k : round.revealed) {
            mask |= (1 << k.ordinal());
        }
        return mask;
    }

    private static List<HighlightTarget> highlightTargets(Round round, List<ServerPlayer> knights) {
        if (knights.isEmpty()) return List.of();
        List<HighlightTarget> targets = new ArrayList<>(knights.size() + 1);
        eachPlayer(knights, target -> {
            Progress progress = round.progress.get(target.getUUID());
            Knight knight = Knight.forRole(RoleUtils.getPlayerRole(target), true);
            if (knight == null || progress == null) return;
            int color = 0xFF000000 | knight.role().color();
            boolean global = progress.exposure > 0;
            if (knight.act == Act.ACT_2_DUALITY && !global) return;
            if (knight == Knight.JUDGEMENT && round.ticks / 10 % 2 == 1) color = 0xFF2E7BFF;
            targets.add(new HighlightTarget(target, color, !global));
        });
        eachPlayer(knights, owner -> {
            if (RoleUtils.getPlayerRole(owner) != ModRoles.RED_KNIGHT) return;
            Progress progress = round.progress.get(owner.getUUID());
            if (progress == null || progress.bounty == null) return;
            ServerPlayer target = findPlayer(owner.serverLevel(), progress.bounty);
            if (alive(target) && (progress.bountyExposure > 0
                    || ApocalypseKnightRole.isKnight(RoleUtils.getPlayerRole(target)))) {
                targets.add(new HighlightTarget(target, 0xFFFF353E, false));
            }
        });
        return targets;
    }

    private static List<Highlight> highlights(ServerPlayer viewer, Knight own, Knight host, Round round,
            List<HighlightTarget> targets, SentStatus previous, boolean refreshPositions) {

        Map<Integer, Highlight> marks = new LinkedHashMap<>();
        for (HighlightTarget target : targets) {
            if (round.omen.inside(target.entity()) || target.entity() == viewer || (target.instinctOnly() && own == null)) continue;
            marks.put(target.entity().getId(), target.forViewer(viewer, previous, refreshPositions));
        }
        round.omen.highlights(viewer, own, round, (entity, color) -> marks.put(entity.getId(),
                new HighlightTarget(entity, color, false).forViewer(viewer, previous, refreshPositions)));
        if ((host == Knight.SOUL && round.corruptCopStarted) || own == Knight.PALE || own == Knight.SOUL) {
            double range = config().soulHighlightRange;
            for (PlayerBodyEntity body : round.bodies) {
                if (host == Knight.SOUL && (viewer.distanceToSqr(body) > range * range
                        || !DualityCombat.validSoulBody(body))) continue;
                if (!body.isRemoved()) {
                    int color = host == Knight.SOUL ? 0xFFE8C87A : own == Knight.SOUL ? 0xFFFFE3A3 : 0xFFACE8BF;
                    var target = new HighlightTarget(body, color, false);
                    marks.put(body.getId(), target.forViewer(viewer, previous, refreshPositions));
                }
            }
        }
        return List.copyOf(marks.values());
    }

    public static void usedMoodRecovery(ServerPlayer player) {
        if (running(player.serverLevel())) round(player.serverLevel()).progress(player).moodUses++;
    }

    public static void revivedKiller(ServerPlayer player, SRERole revivedRole) {
        if (RoleUtils.getPlayerRole(player) == SERoles.NECROMANCER && isKiller(revivedRole)) {
            round(player.serverLevel()).progress(player).revives++;
        }
    }

    public static void swallowed(ServerPlayer owner, ServerPlayer target) {
        Round round = round(owner.serverLevel());
        if (RoleUtils.getPlayerRole(owner) == ModRoles.PELICAN) round.progress(owner).swallowed.add(target.getUUID());
        clearMark(target);
    }

    public static void released(ServerPlayer owner) {
        Round round = ROUNDS.get(owner.serverLevel());
        Progress progress = round == null ? null : round.progress.get(owner.getUUID());
        if (progress != null) {
            if (RoleUtils.getPlayerRole(owner) == ModRoles.BLACK_KNIGHT
                    && PelicanManager.getBelly(owner.getUUID()).isEmpty()) {
                progress.digest = ticks(config().blackDigestSeconds);
                progress.digestWarning = false;
            } else {
                resetTrial(progress);
            }
        }
    }

    private static void resetTrial(Progress progress) {
        progress.trial = 0;
        progress.trialStarted = false;
    }

    private static void onRoleRemoved(Player player, SRERole role) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        Round current = currentRound(serverPlayer.serverLevel());
        if (current != null) current.combat.interruptHooks(serverPlayer, false);
        boolean knight = ApocalypseKnightRole.isKnight(role);
        if (!knight && Knight.forRole(role, false) == null) return;
        Progress progress = current == null ? null : current.progress.get(serverPlayer.getUUID());
        if (knight) {
            DualityCombat.remove(serverPlayer, progress);
            ApocalypseCombat.clearShields(serverPlayer);
            ApocalypseCombat.clearKnightSpeed(serverPlayer, progress);
            return;
        }
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(serverPlayer.serverLevel());
        if (modifiers.isModifier(serverPlayer, NRModifiers.REVELATION)) {
            modifiers.removeModifier(serverPlayer.getUUID(), NRModifiers.REVELATION, true);
            ModifierRemoved.EVENT.invoker().removeModifier(serverPlayer, NRModifiers.REVELATION);
        }
        if (progress == null) return;
        clearRevelationProgress(serverPlayer, progress);
    }

    private static void beforeDeath(Player victim, Player killer, ResourceLocation reason) {
        if (!(victim instanceof ServerPlayer player)) return;
        Round round = ROUNDS.get(player.serverLevel());
        if (round == null) return;
        DualityCombat.interrupt(player, round);
        if (MomentManager.isRewindActive(player.serverLevel())) return;
        clearSeals(player);
        Progress progress = round.progress.get(player.getUUID());
        if (progress != null) {
            if (progress.host == Knight.SOUL || progress.host == Knight.JUDGEMENT)
                DualityCombat.cancelTrial(player, progress);
            progress.sealed = false;
            progress.sealedLines = List.of();
            resetTrial(progress);
        }
        if (killer instanceof ServerPlayer attacker && attacker != player) {
            var victimRole = RoleUtils.getPlayerRole(player);
            var victimState = round.progress(player).dual;
            victimState.guiltyVictim = DualityCombat.guilty(player, round);
            victimState.qualifiedVictim = (victimRole != null && !victimRole.isInnocent()) || victimState.guiltyVictim;
            round.combat.resolveBounty(player, attacker, reason, round);
        }
    }

    private static void afterDeath(Player victim, Player killer, ResourceLocation reason) {
        if (!(victim instanceof ServerPlayer player) || alive(player)) return;
        Round round = ROUNDS.get(player.serverLevel());
        if (round == null) return;
        if (MomentManager.isRewindActive(player.serverLevel())) {
            round.combat.onDeath(player, round.progress.get(player.getUUID()));
            return;
        }
        round.omen.deaths++;
        if (killer instanceof ServerPlayer attacker && attacker != player) {
            var state = round.progress(attacker).dual;
            state.kills++;
            if (RoleUtils.getPlayerRole(attacker) == ModRoles.BLOOD_JUDGE) {
                state.judgeKills++;
                DualityCombat.completeWarrant(attacker, player, state, round);
            }
            state.qualifiedKill |= round.progress(player).dual.qualifiedVictim;
        }
        var level = player.serverLevel();
        if (RoleUtils.getPlayerRole(player) == ModRoles.BLOOD_JUDGE && !hasLivingBloodJudge(level)
                && ApocalypseChronicleSavedData.get(level).seventhSealReady()
                && !SeventhSealManager.isActiveOrResolved(level)) {
            SeventhSealManager.loosenFromJudgeDefeat(level, "killed");
        }
        if (GameConstants.DeathReasons.POISON.equals(reason) && killer instanceof ServerPlayer poisoner
                && RoleUtils.getPlayerRole(poisoner) == ModRoles.POISONER) {
            Progress progress = round.progress(poisoner);
            progress.poisonKills.add(player.getUUID());
        }
        round.combat.onDeath(player, round.progress.get(player.getUUID()));
    }

    public static boolean hasMark(ServerPlayer player) {
        Round round = ROUNDS.get(player.serverLevel());
        return round != null && round.combat.hasMark(player);
    }

    public static void clearMark(ServerPlayer player) {
        Round round = ROUNDS.get(player.serverLevel());
        if (round != null && round.combat.clearMark(player)) {
            ReplayEventLog.recordPlayers("replay.event.apocalypse.mark_cleared", player);
        }
    }

    static void clearSeals(ServerPlayer player) {
        for (Knight knight : Knight.values()) RoleUtils.clearAllSatisfiedItems(player, ApocalypseItems.seal(knight));
    }

    static void clear(ServerLevel level) {
        Round round = ROUNDS.remove(level);
        if (round != null) {
            round.omen.stop(level);
            round.combat.interruptHooks(null, false);
            eachPlayer(level, player -> {
                clearSeals(player);
                round.combat.cleanup(player, round);
                Progress progress = round.progress.get(player.getUUID());
                if (ApocalypseKnightRole.isKnight(RoleUtils.getPlayerRole(player))
                        || progress != null && progress.originalRole != null) {
                    SREAbilityPlayerComponent.KEY.get(player).resetAllCooldowns();
                }
                if ((!round.revealed.isEmpty() || round.sent.containsKey(player.getUUID()))
                        && ServerPlayNetworking.canSend(player, ApocalypseSyncPayload.ID)) {
                    ServerPlayNetworking.send(player, new ApocalypseSyncPayload("", Stage.HIDDEN, false, List.of()));
                }
            });
        }
        MomentManager.end(level, MomentType.APOCALYPSE);
        MomentManager.end(level, MomentType.APOCALYPSE_DUALITY);
    }

    static void reset(ServerLevel level) {
        Round round = ROUNDS.get(level);
        if (round != null) {
            eachPlayer(level, player -> {
                Progress p = round.progress.get(player.getUUID());
                if (p == null || p.originalRole == null || !ApocalypseKnightRole.isKnight(RoleUtils.getPlayerRole(player))) return;
                if (RoleUtils.getPlayerRole(player) == ModRoles.BLACK_KNIGHT) PelicanManager.onPelicanDeath(player);
                DualityCombat.remove(player, p);
                RoleUtils.clearAllSatisfiedItems(player, ApocalypseItems.CONQUEST_BOW);
                RoleUtils.clearAllSatisfiedItems(player, ApocalypseItems.PESTILENCE_ARROW);
                RoleUtils.clearAllSatisfiedItems(player, ApocalypseItems.STRIFE_GREATSWORD);
                RoleUtils.clearAllSatisfiedItems(player, ApocalypseItems.PALE_SCYTHE);
                RoleUtils.changeRole(player, p.originalRole, true, false, false, true);
            });
            revokeAllRevelations(level, round, false);
        }
        clear(level);
        if (running(level) && round != null && round.initialized) {
            Round fresh = round(level);
            fresh.initialized = true;
            if (round.startingTeamsCaptured) captureTeams(level, fresh);
            fresh.initialDuration = round.initialDuration;
            fresh.previousResult = round.previousResult;
            fresh.omenCount = round.omenCount;
            fresh.everRevealed = round.everRevealed;
        }
    }

    static int revealed(ServerLevel level) {
        var round = ROUNDS.get(level);
        return round == null ? 0 : round.revealed.size();
    }

    static long hosts(ServerLevel level) {
        return level.players().stream().filter(checkedPlayer(player -> alive(player) && hasRevelation(player))).count();
    }

    static int blackTarget(ServerLevel level) {
        return config().blackVictoryTarget > 0 ? config().blackVictoryTarget : PelicanManager.getRequiredCount(level);
    }

    static boolean blackVictory(ServerPlayer player) {
        Round round = ROUNDS.get(player.serverLevel());
        return round != null && !paused(player.serverLevel())
                && PelicanManager.hasBlackKnightVictory(player, round.progress(player).digested, blackTarget(player.serverLevel()));
    }

    static boolean pulse(ServerPlayer player) { return round(player.serverLevel()).combat.pulse(player); }
    static boolean rage(ServerPlayer player) { return round(player.serverLevel()).combat.rage(player); }
    static boolean devour(ServerPlayer player) { return round(player.serverLevel()).combat.devour(player); }
    static boolean hook(ServerPlayer player) { return round(player.serverLevel()).combat.hook(player); }

    static boolean reap(ServerPlayer player) { return round(player.serverLevel()).combat.reap(player); }
    static void markBounty(ServerPlayer player, UUID target) { round(player.serverLevel()).combat.bounty(player, target); }
}
