package io.wifi.starrailexpress.rateup;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.EggRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.TouhouRole;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.network.RoleRateUpSyncPayload;
import net.exmo.sre.sync.MysqlPlayerDataStore;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentManager;
import org.agmas.harpymodloader.modifiers.EggModifier;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.harpymodloader.modifiers.TouhouModifier;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.InitModRolesMax;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public final class RoleRateUpManager {

    public static final UUID CONFIG_UUID = new UUID(0L, 0x5_2_0_5_7_E_4_2L);
    public static final String PART = "role_rate_up";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final long SAVE_TIMEOUT_MS = 4_000L;
    private static final Path LOCAL_FILE = FabricLoader.getInstance().getConfigDir().resolve("sre_role_rate_up.json");

    private static volatile RoleRateUpState state = new RoleRateUpState();
    private static volatile MinecraftServer server;
    private static volatile RoundRateUpPlan currentRoundPlan = new RoundRateUpPlan(Map.of(), Map.of());
    private static boolean announced;

    private RoleRateUpManager() {
    }

    public static void registerEvents() {
        ServerLifecycleEvents.SERVER_STARTED.register(RoleRateUpManager::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> flushBlocking());
        ServerLifecycleEvents.SERVER_STOPPED.register(stoppedServer -> {
            server = null;
            clearRoundPlan();
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, joinedServer) -> syncTo(handler.getPlayer()));
    }

    public static RoleRateUpState getState() {
        return state.copy();
    }

    // 生命周期 / 加载

    private static void onServerStarted(MinecraftServer startedServer) {
        server = startedServer;
        // 先读本地文件（即使数据库不可用也有配置可用）
        RoleRateUpState local = readLocalFile();
        if (local != null) {
            state = local;
        }
        broadcast();
        // 再尝试从数据库覆盖（数据库版本更新时为准）
        if (!isDatabaseEnabled()) {
            return;
        }
        MysqlPlayerDataStore.loadBatchAsync(CONFIG_UUID, List.of(PART))
                .whenComplete((records, throwable) -> {
                    MinecraftServer srv = server;
                    if (srv != startedServer) {
                        return;
                    }
                    srv.execute(() -> {
                        if (server != startedServer) {
                            return;
                        }
                        if (throwable != null) {
                            SRE.LOGGER.warn("[RoleRateUp] 从数据库加载概率 UP配置失败", throwable);
                            return;
                        }
                        MysqlPlayerDataStore.SyncRecord record = records.get(PART);
                        if (record == null || record.payload() == null || record.payload().isBlank()) {
                            return;
                        }
                        RoleRateUpState remote = fromJson(record.payload());
                        if (remote != null && remote.version >= state.version) {
                            state = remote;
                            writeLocalFile();
                            broadcast();
                        }
                    });
                });
    }

    // 修改入口（均在服务端线程调用）

    public enum SaveResult { SAVED, INVALID, CONFLICT, INELIGIBLE }

    public static SaveResult setFromJson(String json) {
        RoleRateUpState incoming = fromJson(json);
        if (incoming == null) {
            return SaveResult.INVALID;
        }
        if (incoming.version != state.version) {
            return SaveResult.CONFLICT;
        }
        for (String id : incoming.roleRates.keySet()) {
            if (!isConfigurableRole(TMMRoles.ROLES.get(ResourceLocation.parse(id)))) {
                return SaveResult.INELIGIBLE;
            }
        }
        state = incoming;
        afterMutated();
        return SaveResult.SAVED;
    }

    public static void setEnabled(boolean enabled) {
        if (state.enabled == enabled) {
            return;
        }
        state.enabled = enabled;
        afterMutated();
    }

    public static void setAnnounceOnStart(boolean value) {
        state.announceOnStart = value;
        afterMutated();
    }

    public static void setRoleRate(String roleId, int rate) {
        setRate(state.roleRates, roleId, rate);
    }

    public static void setModifierRate(String modifierId, int rate) {
        setRate(state.modifierRates, modifierId, rate);
    }

    private static void setRate(Map<String, Integer> rates, String id, int rate) {
        if (rate <= 0) {
            rates.remove(id);
        } else {
            rates.put(id, rate);
        }
        afterMutated();
    }

    public static void clearRoles() {
        state.roleRates.clear();
        afterMutated();
    }

    public static void clearModifiers() {
        state.modifierRates.clear();
        afterMutated();
    }

    public static void clearAll() {
        state.roleRates.clear();
        state.modifierRates.clear();
        afterMutated();
    }

    public static boolean reloadFromDisk() {
        RoleRateUpState local = readLocalFile();
        if (local == null) {
            return false;
        }
        local.version = Math.max(local.version, state.version);
        state = local;
        afterMutated();
        return true;
    }

    private static void afterMutated() {
        state.version = Math.max(System.currentTimeMillis(), state.version == Long.MAX_VALUE
                ? Long.MAX_VALUE : state.version + 1L);
        state.normalized();
        writeLocalFile();
        saveToDatabase();
        broadcast();
    }

    // 网络同步

    private static void broadcast() {
        MinecraftServer srv = server;
        if (srv == null) {
            return;
        }
        String json = toJson(state);
        for (ServerPlayer player : srv.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, new RoleRateUpSyncPayload(json));
        }
    }

    public static void syncTo(ServerPlayer player) {
        ServerPlayNetworking.send(player, new RoleRateUpSyncPayload(toJson(state)));
    }

    // 持久化

    private static boolean isDatabaseEnabled() {
        return SREConfig.instance().mysqlPlayerSyncEnabled && MysqlPlayerDataStore.isAvailable();
    }

    private static void saveToDatabase() {
        if (!isDatabaseEnabled()) {
            return;
        }
        long updatedAt = Math.max(1L, state.version);
        MysqlPlayerDataStore.saveBatchAsync(CONFIG_UUID, Map.of(PART, toJson(state)), updatedAt)
                .whenComplete((success, throwable) -> {
                    if (throwable != null) {
                        SRE.LOGGER.warn("[RoleRateUp] 保存概率 UP配置到数据库失败", throwable);
                    }
                });
    }

    private static void flushBlocking() {
        writeLocalFile();
        if (!isDatabaseEnabled()) {
            return;
        }
        MysqlPlayerDataStore.saveBatchBlocking(CONFIG_UUID, Map.of(PART, toJson(state)),
                Math.max(1L, state.version), SAVE_TIMEOUT_MS);
    }

    private static RoleRateUpState readLocalFile() {
        try {
            if (!Files.exists(LOCAL_FILE)) {
                return null;
            }
            String json = Files.readString(LOCAL_FILE, StandardCharsets.UTF_8);
            RoleRateUpState local = fromJson(json);
            if (local == null) {
                SRE.LOGGER.warn("[RoleRateUp] 本地概率 UP 配置格式无效");
            }
            return local;
        } catch (IOException exception) {
            SRE.LOGGER.warn("[RoleRateUp] 读取本地概率 UP配置失败", exception);
            return null;
        }
    }

    private static void writeLocalFile() {
        try {
            Files.createDirectories(LOCAL_FILE.getParent());
            Files.writeString(LOCAL_FILE, toJson(state), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            SRE.LOGGER.warn("[RoleRateUp] 写入本地概率 UP配置失败", exception);
        }
    }

    private static RoleRateUpState fromJson(String json) {
        try {
            RoleRateUpState parsed = GSON.fromJson(json, RoleRateUpState.class);
            return parsed == null ? null : parsed.normalized();
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static String toJson(RoleRateUpState value) {
        return GSON.toJson(value);
    }

    public static RoundRateUpPlan getCurrentRoundPlan() {
        return currentRoundPlan;
    }

    public static void clearRoundPlan() {
        currentRoundPlan = new RoundRateUpPlan(Map.of(), Map.of());
        announced = false;
    }

    public static boolean isPureCompanionRole(SRERole role) {
        return InitModRolesMax.isPureCompanionRole(role);
    }

    public static void prepareRound(ServerLevel level, String map, List<ServerPlayer> players,
            NoellesRolesConfig config, Random random) {
        clearRoundPlan();
        RoleRateUpState snapshot = state.copy();
        int playerCount = players.size();
        var eligibleCompanions = new java.util.HashSet<ResourceLocation>();
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (meetsRoleRestrictions(role, level, map, playerCount, config)) {
                eligibleCompanions.add(role.identifier());
            }
        }
        if (!snapshot.enabled) {
            currentRoundPlan = new RoundRateUpPlan(Map.of(), Map.of(), eligibleCompanions);
            return;
        }
        Map<ResourceLocation, Integer> roles = new LinkedHashMap<>();
        Map<ResourceLocation, Integer> modifiers = new LinkedHashMap<>();
        snapshot.roleRates.forEach((id, rate) -> {
            ResourceLocation key = ResourceLocation.parse(id);
            SRERole role = TMMRoles.ROLES.get(key);
            if (random.nextInt(100) < rate
                    && isEligibleRole(role, candidate -> eligibleCompanions.contains(candidate.identifier()))) {
                roles.put(key, rate);
            }
        });
        Map<ResourceLocation, SREModifier> registeredModifiers = new LinkedHashMap<>();
        for (SREModifier modifier : HMLModifiers.snapshot()) {
            registeredModifiers.put(modifier.identifier(), modifier);
        }
        snapshot.modifierRates.forEach((id, rate) -> {
            SREModifier modifier = registeredModifiers.get(ResourceLocation.parse(id));
            if (random.nextInt(100) < rate && isEligibleModifier(modifier, map, playerCount, config)) {
                modifiers.put(modifier.identifier(), rate);
            }
        });
        currentRoundPlan = new RoundRateUpPlan(roles, modifiers, eligibleCompanions);
    }

    /** 仅判断是否有开局刷新入口，局内转职权限与本局地图、人数另行判断。 */
    public static boolean isConfigurableRole(SRERole role) {
        if (role == null || role.isOtherModeRole() || Harpymodloader.VANNILA_ROLES.contains(role)
                || Harpymodloader.SPECIAL_ROLES.contains(role) || isPureCompanionRole(role)
                || role == ModRoles.MERCENARY) {
            return false;
        }
        // 默认上限为零时只允许有独立动态刷新入口的职业。
        return role.defaultMaxCount > 0 || role == ModRoles.ZHIZHANG || role == ModRoles.DIO
                || role == RedHouseRoles.MAID_SAKUYA
                || role == ModRoles.ADVENTURER;
    }

    private static boolean isEligibleRole(SRERole role, java.util.function.Predicate<SRERole> eligible) {
        return isConfigurableRole(role) && eligible.test(role)
                && (!RoleAssignmentManager.hasCompanionRole(role)
                || !RoleAssignmentManager.getCompatibleCompanionGroup(role, List.of(), List.of(), eligible).isEmpty());
    }

    private static boolean meetsRoleRestrictions(SRERole role, ServerLevel level, String map, int playerCount,
            NoellesRolesConfig config) {
        var areas = AreasWorldComponent.KEY.get(level);
        boolean canJump = areas != null && areas.areasSettings != null && areas.areasSettings.canJump;
        return !SREDisableManager.isRoleDisabled(role)
                && InitModRolesMax.isSpecialMapRoleEnabled(role, map, config)
                && (role.spawnInfo.minEnabledPlayer < 0 || playerCount >= role.spawnInfo.minEnabledPlayer)
                && (role.spawnInfo.maxEnabledPlayer < 0 || playerCount <= role.spawnInfo.maxEnabledPlayer)
                && (role.spawnInfo.map.isEmpty() || role.spawnInfo.map.contains(map))
                && (!(role instanceof EggRole) || playerCount >= config.minPlayerForEggRoles)
                && (!(role instanceof TouhouRole) || playerCount >= config.minPlayerForTouhouRoles)
                && (role != ModRoles.ZHIZHANG || playerCount >= config.minPlayerForZhizhang)
                && (role != ModRoles.ZHUIMU && role != ModRoles.PIGE || playerCount >= 8)
                && (role != RedHouseRoles.HOAN_MEIRIN || canJump);
    }

    private static boolean isEligibleModifier(SREModifier modifier, String map, int playerCount,
            NoellesRolesConfig config) {
        return modifier != null && !modifier.isOtherModeRole() && !SREDisableManager.isModifierDisabled(modifier)
                && (modifier.spawnInfo.minEnabledPlayer < 0 || playerCount >= modifier.spawnInfo.minEnabledPlayer)
                && (modifier.spawnInfo.maxEnabledPlayer < 0 || playerCount <= modifier.spawnInfo.maxEnabledPlayer)
                && (modifier.spawnInfo.map.isEmpty() || modifier.spawnInfo.map.contains(map))
                && (!(modifier instanceof EggModifier) || playerCount >= config.minPlayerForEggRoles)
                && (!(modifier instanceof TouhouModifier) || playerCount >= config.minPlayerForTouhouRoles)
                && (modifier != SEModifiers.SECRETIVE || playerCount >= config.minPlayerForSecretive)
                && (modifier != SEModifiers.LOVERS || playerCount >= config.minPlayerForLovers);
    }

    public static void broadcastRoundAnnouncement(ServerLevel level, List<ServerPlayer> players) {
        if (announced || !state.enabled || !state.announceOnStart) {
            return;
        }
        announced = true;

        var areas = AreasWorldComponent.KEY.get(level);
        String map = areas != null && areas.mapName != null ? areas.mapName : "unknown";
        int playerCount = players.size();
        NoellesRolesConfig config = NoellesRolesConfig.instance();
        boolean hasSpecialVigilanteSlot = InitModRolesMax.getSpecialVigilanteLimit(playerCount, config) > 0;
        boolean hasNeutralSlot = RoleCountManager.getNeutralCount(playerCount) > 0;
        MutableComponent roles = Component.empty();
        MutableComponent modifiers = Component.empty();
        // Announce statically eligible UP entries only, avoiding leaking per-round random roll outcomes.
        state.roleRates.forEach((id, rate) -> {
            ResourceLocation key = ResourceLocation.parse(id);
            SRERole role = TMMRoles.ROLES.get(key);
            if (!isEligibleRole(role, currentRoundPlan::isCompanionEligible)) {
                return;
            }
            if (role.isSpecialVigilante() && !hasSpecialVigilanteSlot) {
                return;
            }
            boolean neutralPool = ((!role.canUseKiller() && !role.isInnocent()) || role.isNeutrals())
                    && role != TMMRoles.CIVILIAN;
            if (neutralPool && !hasNeutralSlot) {
                return;
            }
            appendRate(roles, role.getName(), rate);
        });
        for (SREModifier modifier : HMLModifiers.snapshot()) {
            ResourceLocation id = modifier.identifier();
            int rate = state.rateForModifier(id.toString());
            if (rate > 0 && isEligibleModifier(modifier, map, playerCount, config)) {
                appendRate(modifiers, modifier.getName(), rate);
            }
        }
        for (ServerPlayer player : players) {
            if (!roles.getSiblings().isEmpty()) {
                player.sendSystemMessage(Component.translatable("gui.sre.role_rate_up.announcement.roles", roles));
            }
            if (!modifiers.getSiblings().isEmpty()) {
                player.sendSystemMessage(Component.translatable("gui.sre.role_rate_up.announcement.modifiers", modifiers));
            }
        }
    }

    private static void appendRate(MutableComponent list, Component name, int rate) {
        if (!list.getSiblings().isEmpty()) {
            list.append(" · ");
        }
        list.append(name).append(" " + rate + "%");
    }
}
