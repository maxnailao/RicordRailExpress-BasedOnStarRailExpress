package pro.fazeclan.river.stupid_express.modifier.refugee.cca;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.RemoveStatusBarPayload;
import io.wifi.starrailexpress.network.TriggerStatusBarPayload;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.api.time.TimeRewind;
import org.agmas.noellesroles.api.time.TimeRewindAreaSnapshot;
import org.agmas.noellesroles.api.time.TimeRewindSnapshot;
import org.agmas.noellesroles.game.moment.MomentManager;
import org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEventsRegister;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilSessions;
import org.agmas.noellesroles.utils.RoleUtils;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import org.ladysnake.cca.api.v3.util.CheckEnvironment;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.utils.StupidRoleUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

public class RefugeeComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<RefugeeComponent> KEY = ComponentRegistry.getOrCreate(
            StupidExpress.id("refugee"),
            RefugeeComponent.class);

    private final HashMap<UUID, PlayerStatsBeforeRefugee> players_stats = new HashMap<>();
    private final HashMap<UUID, TimeRewindSnapshot> playerSnapshots = new HashMap<>();
    private TimeRewindAreaSnapshot areaSnapshot;
    private final Level level;

    @Override
    public boolean shouldSyncWith(ServerPlayer sp) {
        return true;
    }
    public void clear(){
        this.pendingRevivals.clear();
        this.pendingWho = null;
        this.isPendingRestore = false;
        clearSnapshots();
    }

    public void removePlayerSnapshot(UUID playerId) {
        players_stats.remove(playerId);
        playerSnapshots.remove(playerId);
    }

    private void clearSnapshots() {
        players_stats.clear();
        playerSnapshots.clear();
        areaSnapshot = null;
    }

    public List<RefugeeData> getPendingRevivals() {
        return pendingRevivals;
    }

    private final List<RefugeeData> pendingRevivals = new ArrayList<>();
    public boolean isAnyRevivals = false;
    public boolean isPendingRestore = false;
    private Player pendingWho = null;

    public RefugeeComponent(Level level) {
        this.level = level;
    }

    @Override
    public void serverTick() {
        if (pendingRevivals.isEmpty() && !isPendingRestore) {
            return;
        }

        long currentTime = level.getGameTime();
        pendingRevivals.removeIf((data) -> {
            if (data.isDead)
                return true;
            return false;
        });
        for (RefugeeData data : pendingRevivals) {
            if (!data.isRevive && currentTime >= data.revivalTime) {
                reviveLooseEnd(data);
                data.isRevive = true;
            }
            if (data.isRevive && !data.isDead && currentTime >= data.revivalTime + 3000) {
                data.isDead = true;
                for (var player : level.players()) {
                    if (player.getUUID().equals(data.uuid)) {
                        if (GameUtils.isPlayerAliveAndSurvival(player)) {
                            GameUtils.killPlayer(player, true, null, StupidExpress.id("loose_end"), true);
                            break;
                        }
                    }
                }
                this.sync();
            }
        }
        pendingRevivals.removeIf((data) -> {
            if (data.isDead)
                return true;
            return false;
        });
        // 每200 tick（10秒）发送一次倒计时提示
        if (currentTime % 200 == 0) {
            sendCountdownMessages();
            this.sync();
        }
        if (isPendingRestore) {
            isPendingRestore = false;
            Player who = pendingWho;
            pendingWho = null;
            afterLooseEndTryRestore(who);
        }
    }

    private void sendCountdownMessages() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        long currentTime = level.getGameTime();
        for (RefugeeData data : pendingRevivals) {
            ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(data.uuid);
            if (player == null) {
                continue;
            }

            long ticksRemaining = data.revivalTime - currentTime;
            int secondsRemaining = (int) ((ticksRemaining + 19) / 20);

            // 只在特定时间点发送消息（60秒、30秒、10秒）
            if (secondsRemaining == 60 || secondsRemaining == 30 || secondsRemaining == 10) {
                player.sendSystemMessage(
                        Component.translatable("hud.stupid_express.refugee.countdown", secondsRemaining), true);
            }
        }
    }

    public void sync() {
        KEY.sync(this.level);
    }

    private static int lastTime = -1;

    private void reviveLooseEnd(RefugeeData data) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(data.uuid);
        if (player == null) {
            return; // Player is offline
        }

        var i = GameUtils.roomToPlayer.get(data.uuid);
        if (i == null) {
            i = 1;
        }
        MonokumaPlayerComponent.KEY.get(player).clear();
        WorldModifierComponent.KEY.get(player.serverLevel()).removeModifier(data.uuid, SEModifiers.REFUGEE);

        final var areasWorldComponent = AreasWorldComponent.KEY.get(serverLevel);
        final var roomPosition = areasWorldComponent.getRoomPosition(i);
        // Teleport to death location
        player.teleportTo(serverLevel, roomPosition.x, roomPosition.y, roomPosition.z, player.getYRot(),
                player.getXRot());
        SREArmorPlayerComponent bartenderPlayerComponent = SREArmorPlayerComponent.KEY.get(player);
        int size = serverLevel.getPlayers(GameUtils::isPlayerAliveAndSurvival).size();
        bartenderPlayerComponent.removeArmor(-1 * (Math.clamp(size / 6, 1, 3)));
        player.setGameMode(GameType.ADVENTURE);
        SREWorldBlackoutComponent.KEY.get(player.level()).triggerBlackout();
        // Remove body entity
        var bodies = serverLevel.getAllEntities();

        List<Entity> bodiesToRemove = new ArrayList<>();
        for (var body : bodies) {
            if (body instanceof PlayerBodyEntity bodyEntity) {
                if (bodyEntity.getPlayerUuid().equals(data.uuid)) {
                    bodiesToRemove.add(body);
                    break;
                }
            }
        }
        bodiesToRemove.forEach(Entity::discard);
        player.getInventory().clearContent();

        // 随机选择亡命徒阵营角色：亡命徒/屠夫/清算者
        SRERole[] looseEndVariants = { TMMRoles.LOOSE_END, ModRoles.BUTCHER_LOOSE_END, ModRoles.LIQUIDATOR_LOOSE_END };
        SRERole selectedRole = looseEndVariants[player.getRandom().nextInt(looseEndVariants.length)];

        // Change role to selected loose end variant and remove REFUGEE modifier
        StupidRoleUtils.changeRole(player, selectedRole, false, false);
        // 屠夫额外 +1 层护盾（在上方按存活人数给予的基础护盾之上叠加）
        if (selectedRole == ModRoles.BUTCHER_LOOSE_END) {
            bartenderPlayerComponent.removeArmor(-1);
        }
        SRE.REPLAY_MANAGER.recordPlayerRevival(player.getUUID(), selectedRole);
        StupidRoleUtils.sendWelcomeAnnouncement(player);

        // 亡命徒复活倒计时归零时，释放鹈鹕肚子里的所有玩家
        org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager.onLastStand(serverLevel);
        org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent.onLastStand(serverLevel);

        TrainVoicePlugin.resetPlayer(player.getUUID());
        SREGameTimeComponent gameTimeComponent = SREGameTimeComponent.KEY.get(serverLevel);
        lastTime = gameTimeComponent.getTime();
        gameTimeComponent.setTime(gameTimeComponent.getTime() + 120 * 20);
        WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(serverLevel);
        worldModifierComponent.removeModifier(player.getUUID(), SEModifiers.REFUGEE);
        if (!isAnyRevivals) {
            SavePlayersStats();
        }

        // Effects and notifications
        // 变更：亡命徒发光时间由 30s 调整为 5 分钟（300s）
        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 5 * 60 * 20, 0, false, false));
        for (final ServerPlayer p : player.getServer().getPlayerList().getPlayers()) {
            SRENetworkMessageUtils.sendSubtitle(p,
                    Component.translatable("title.stupid_express.refugee.subtlte.active")
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
            SRENetworkMessageUtils.sendTitle(p,
                    Component.translatable("title.stupid_express.refugee.active").withStyle(ChatFormatting.DARK_RED));
        }
        serverLevel.players().forEach(p -> {
            ServerPlayNetworking.send(p, new TriggerStatusBarPayload("loose_end"));
            p.playNotifySound(SoundEvents.WITHER_DEATH, SoundSource.PLAYERS, 1.0f, 1.0f);
            p.addEffect(new MobEffectInstance(MobEffects.WEAVING, 150 * 20, 0, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
            p.playNotifySound(SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.0f, 1.0f);

            p.displayClientMessage(Component.translatable("hud.stupid_express.refugee.revived", player.getName()),
                    true);
        });
        isAnyRevivals = true;
        for (ServerPlayer participant : serverLevel.players()) {
            RouletteDevilRole.suspendForRefugee(participant);
        }
        MomentManager.yieldToDesperado(serverLevel);
        var gameWorldComponent = SREGameWorldComponent.KEY.get(this.level);
        // 给所有鹈鹕玩家施加技能禁用效果，持续时间与亡命徒时刻一致（3000 ticks = 150秒）
        for (var p : serverLevel.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p) && gameWorldComponent.isRole(p, ModRoles.PELICAN)) {
                p.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, 3000, 0, false, false, true));
            }
        }
        gameWorldComponent.disableSkillsAndSync();
        this.sync();
    }

    public void SavePlayersStats() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        RouletteDevilSessions.cancelAllForRefugee(serverLevel.getServer());
        List<ServerPlayer> players = serverLevel.players();
        clearSnapshots();
        for (var player : players) {
            var ppc = SREPlayerPsychoComponent.KEY.get(player);
            if (ppc.psychoTicks > 0) {
                ppc.stopPsychoAndRefreshPsychoCount(true);
                ppc.sync();
                SREPlayerShopComponent srePlayerShopComponent = SREPlayerShopComponent.KEY.get(player);
                srePlayerShopComponent.addToBalance((int) (SREConfig.instance().psychoModePrice * 0.75));
                srePlayerShopComponent.sync();
            }
            boolean isAlive = GameUtils.isPlayerAliveAndSurvival(player);
            if (isAlive) {
                PlayerStatsBeforeRefugee stats = PlayerStatsBeforeRefugee.SaveFromPlayer(player, true);
                players_stats.put(player.getUUID(), stats);
                player.stopRiding();
                player.stopSleeping();
                try {
                    playerSnapshots.put(player.getUUID(), TimeRewind.capture(player));
                } catch (RuntimeException exception) {
                    StupidExpress.LOGGER.error("Failed to capture loose-end rewind for {}",
                            player.getScoreboardName(), exception);
                }
            }
        }
        var area = AreasWorldComponent.KEY.get(serverLevel).getPlayArea();
        if (area != null) {
            try {
                areaSnapshot = TimeRewind.captureArea(serverLevel, area);
            } catch (RuntimeException exception) {
                StupidExpress.LOGGER.error("Failed to capture loose-end area rewind", exception);
            }
        }
        SREGameWorldComponent.KEY.get(level).sync();
    }

    public void LoadPlayersStats() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        List<ServerPlayer> players = serverLevel.players();
        var gameWorldComponent = SREGameWorldComponent.KEY.get(level);
        var entities = serverLevel.getAllEntities();
        var bodies = new HashMap<UUID, PlayerBodyEntity>();
        for (var entity : entities) {
            if (entity instanceof PlayerBodyEntity body) {
                bodies.put(body.getPlayerUuid(), body);
            }
        }
        WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(this.level);
        for (var player : players) {
            var ppc = SREPlayerPsychoComponent.KEY.get(player);
            if (ppc.psychoTicks > 0) {
                ppc.stopPsychoAndRefreshPsychoCount(false);
            }
            var r = gameWorldComponent.getRole(player);
            if (r != null) {
                if (ModRoles.isLooseEndVariantPath(r)
                        || r.identifier().getPath().equals(ModRoles.MONOKUMA.identifier().getPath())) {
                    continue;
                }
            }
            var data = players_stats.get(player.getUUID());
            if (data == null || player.hasDisconnected()) {
                continue;
            }

            var snapshot = playerSnapshots.get(player.getUUID());
            boolean restored = false;
            if (snapshot != null) {
                boolean wasAlive = GameUtils.isPlayerAliveAndSurvival(player);
                if (PlayerStatsBeforeRefugee.beforeLoadFunc != null) {
                    PlayerStatsBeforeRefugee.beforeLoadFunc.accept(player);
                }
                var result = TimeRewind.restore(player, snapshot);
                if (!result.isSuccess()) {
                    StupidExpress.LOGGER.warn("Loose-end rewind for {} reported {}",
                            player.getScoreboardName(), result.failures());
                }
                restored = result.failures().stream().noneMatch(failure ->
                        failure.scope().equals("player") || failure.scope().equals("vanilla"));
                if (restored) {
                    if (!data.pos().equals(snapshot.position())) {
                        // 旧快照优先使用傀儡的位置，避免把玩家送回旁观操控时的位置。
                        player.teleportTo(data.pos().x, data.pos().y, data.pos().z);
                    }
                    player.setCamera(player);
                    if (!wasAlive && SRE.REPLAY_MANAGER != null) {
                        SRE.REPLAY_MANAGER.recordPlayerRevival(player.getUUID(), r);
                    }
                }
            }
            if (!restored) {
                PlayerStatsBeforeRefugee.LoadToPlayer(player, data, r, this, worldModifierComponent, snapshot == null);
            }
            var body = bodies.remove(player.getUUID());
            if (body != null) {
                body.discard();
            }
        }
        TimeRewindAreaSnapshot capturedArea = areaSnapshot;
        clearSnapshots();
        if (capturedArea != null) {
            try {
                var result = TimeRewind.restoreArea(serverLevel, capturedArea);
                if (!result.isSuccess()) {
                    StupidExpress.LOGGER.warn("Loose-end area rewind reported {}", result.failures());
                }
            } catch (RuntimeException exception) {
                StupidExpress.LOGGER.error("Failed to restore loose-end area rewind", exception);
            }
        }
        SREGameWorldComponent.KEY.get(level).sync();
    }

    public void onLooseEndDeath(Player who, ResourceLocation deathReason) {
        if (!(who instanceof ServerPlayer sp)) {
            return;
        }
        SREGameTimeComponent gameTimeComponent = SREGameTimeComponent.KEY.get(sp.level());
        gameTimeComponent.setTime(lastTime);
        var gameWorldComponent = SREGameWorldComponent.KEY.get(sp.level());
        var a = sp.getServer().getPlayerList().getPlayers().stream().anyMatch((p) -> {
            if (!GameUtils.isPlayerAliveAndSurvival(p) || p.getUUID().equals(who.getUUID())) {
                return false;
            }
            var r = gameWorldComponent.getRole(p);
            return ModRoles.isLooseEndVariantPath(r);
        });
        if (a) {
            return;
        }

        if (deathReason.equals(GameConstants.DeathReasons.DISCONNECT)) {
            afterLooseEndTryRestore(who);
            return;
        }
        isPendingRestore = true;
        pendingWho = who;
        sp.setGameMode(GameType.SPECTATOR);
    }

    public void afterLooseEndTryRestore(Player who) {
        if (!(who instanceof ServerPlayer sp)) {
            return;
        }
        var gameWorldComponent = SREGameWorldComponent.KEY.get(sp.level());
        var a = sp.getServer().getPlayerList().getPlayers().stream().anyMatch((p) -> {
            if (!GameUtils.isPlayerAliveAndSurvival(p) || p.getUUID().equals(who.getUUID())) {
                return false;
            }
            var r = gameWorldComponent.getRole(p);
            return ModRoles.isLooseEndVariantPath(r);
        });
        if (a) {
            return;
        }
        sp.setGameMode(GameType.SPECTATOR);
        isAnyRevivals = false;
        StupidExpress.LOGGER.info("Try to restore player's stat");
        for (var rev : this.pendingRevivals) {
            if (rev.uuid.equals(who.getUUID())) {
                rev.isDead = true;
            }
        }
        isAnyRevivals = false;
        gameWorldComponent.enableSkillsAndSync();
        for (final ServerPlayer p : sp.getServer().getPlayerList().getPlayers()) {
            SRENetworkMessageUtils.sendTitle(p,
                    Component.translatable("title.stupid_express.refugee.died").withStyle(ChatFormatting.GOLD));
            SRENetworkMessageUtils.sendSubtitle(p,
                    Component.translatable("title.stupid_express.refugee.died.subtitle")
                            .withStyle(ChatFormatting.AQUA));
        }

        sp.getServer().getPlayerList().getPlayers().forEach((p) -> {
            ServerPlayNetworking.send(p, new RemoveStatusBarPayload("loose_end"));
            p.playNotifySound(SoundEvents.ENDER_DRAGON_DEATH, SoundSource.PLAYERS, 1.0f, 1.0f);
            if (p.hasEffect(MobEffects.WEAVING)) {
                p.removeEffect(MobEffects.WEAVING);
            }
            p.displayClientMessage(Component.translatable("gui.stupid_express.refugee.all_death"), true);
        });

        LoadPlayersStats();
        MomentManager.resumeFromDesperado(sp.serverLevel());
        sp.serverLevel().players().forEach(p ->
                p.addEffect(new MobEffectInstance(ModEffects.BLACK_MONITOR, 40, 0, false, false)));
        ModEventsRegister.reJudgeSpectatorsPenalty(level); // 重新送上1新鲜的penalty
        this.sync();
    }

    public void addPendingRevival(UUID uuid, double x, double y, double z) {
        // 2 minutes = 120 seconds = 2400 ticks
        long revivalTime = level.getGameTime() + 2400;
        pendingRevivals.add(new RefugeeData(uuid, revivalTime, false));
        this.sync();
    }

    public long getRevivalTime(UUID uuid) {
        for (RefugeeData data : pendingRevivals) {
            if (data.uuid.equals(uuid)) {
                return data.revivalTime;
            }
        }
        return -1;
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void writeSyncPacket(RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        CompoundTag tag = new CompoundTag();
        this.writeToSyncNbt(tag, buf.registryAccess());
        buf.writeNbt(tag);
    }

    @CheckEnvironment(EnvType.CLIENT)
    public void applySyncPacket(RegistryFriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        if (tag != null) {
            this.readFromSyncNbt(tag, buf.registryAccess());
        }
    }

    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        pendingRevivals.clear();
        if (tag.contains("pending_revivals")) {
            ListTag list = tag.getList("pending_revivals", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag item = list.getCompound(i);
                pendingRevivals.add(new RefugeeData(
                        item.getUUID("uuid"),
                        item.getLong("revival_time"),
                        item.getBoolean("is_revive")));
            }
        }
        isAnyRevivals = tag.getBoolean("isAnyRevivals");
    }

    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        ListTag list = new ListTag();
        for (RefugeeData data : pendingRevivals) {
            CompoundTag item = new CompoundTag();
            item.putUUID("uuid", data.uuid);
            item.putLong("revival_time", data.revivalTime);
            item.putBoolean("is_revive", data.isRevive);

            list.add(item);
        }
        tag.put("pending_revivals", list);
        tag.putBoolean("isAnyRevivals", isAnyRevivals);
    }

    public static class RefugeeData {
        final UUID uuid;
        final long revivalTime;

        public boolean isRevive() {
            return isRevive;
        }

        public RefugeeData setRevive(boolean revive) {
            isRevive = revive;
            return this;
        }

        public long getRevivalTime() {
            return revivalTime;
        }

        public UUID getUuid() {
            return uuid;
        }

        boolean isRevive, isDead = false;

        RefugeeData(UUID uuid, long revivalTime, boolean isRevive) {
            this.uuid = uuid;
            this.revivalTime = revivalTime;
            this.isRevive = isRevive;

        }
    }

    public void reset() {
        if (isAnyRevivals && level instanceof ServerLevel serverLevel) {
            MomentManager.resumeFromDesperado(serverLevel);
        }
        clearSnapshots();
        this.isAnyRevivals = false;
        this.pendingRevivals.clear();
        this.isPendingRestore = false;
        this.pendingWho = null;
        this.sync();
    }

    public static void register() {
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, bound) -> {
            var gameWorld = SREGameWorldComponent.KEY.get(sender.level());
            var role = gameWorld.getRole(sender);
            if (ModRoles.isLooseEndVariant(role)
                    && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sender))
                return false;
            return true;
        });
    }
}
