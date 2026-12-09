package org.agmas.noellesroles.game.roles.killer.snow_hunter;

import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.packet.SnowHunterRadarS2CPacket;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

public class SnowHunterPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {

    public static final ComponentKey<SnowHunterPlayerComponent> KEY = ModComponents.SNOW_HUNTER;

    private final Player player;

    public int skillActiveTicks = 0;
    public int skillCooldownTicks = 0;

    public static final int SKILL_DURATION = 8 * 20;
    public static final int SKILL_COOLDOWN = 30 * 20;
    public static final int SKILL_COST = 50;

    public SnowHunterPlayerComponent(@NotNull Player player) {
        this.player = player;
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    @Override
    public void init() {
        boolean wasActive = skillActiveTicks > 0;
        skillActiveTicks = 0;
        skillCooldownTicks = 0;
        sync();
        if (wasActive && player instanceof ServerPlayer sp) {
            broadcastRadarStopIfNoneActive(sp);
        }
    }

    @Override
    public void clear() {
        init();
    }

    public boolean isSkillActive() {
        return skillActiveTicks > 0;
    }

    public void activateSkill() {
        skillActiveTicks = SKILL_DURATION;
        sync();
        // 向全员下发顶部雷达扫描动画（取消原上方文字广播；区分雪原猎手本人与其他玩家视角）
        if (player instanceof ServerPlayer sp) {
            for (ServerPlayer target : sp.serverLevel().getServer().getPlayerList().getPlayers()) {
                boolean isSelf = target.getUUID().equals(sp.getUUID());
                ServerPlayNetworking.send(target, new SnowHunterRadarS2CPacket(SKILL_DURATION, isSelf));
            }
        }
    }

    private void broadcastRadarStopIfNoneActive(ServerPlayer sp) {
        var server = sp.serverLevel().getServer();
        if (server == null) return;
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            if (other != sp && GameUtils.isPlayerAliveAndSurvival(other)) {
                SnowHunterPlayerComponent otherComp = ModComponents.SNOW_HUNTER.getNullable(other);
                if (otherComp != null && otherComp.isSkillActive()) {
                    return;
                }
            }
        }
        SnowHunterRadarS2CPacket stopPacket = new SnowHunterRadarS2CPacket(0, false);
        for (ServerPlayer target : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(target, stopPacket);
        }
    }

    public void sync() {
        ModComponents.SNOW_HUNTER.sync(this.player);
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (!gameWorld.isRunning()) {
            if (skillActiveTicks > 0) {
                skillActiveTicks = 0;
                sync();
                broadcastRadarStopIfNoneActive(sp);
            }
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp)) {
            if (skillActiveTicks > 0) {
                skillActiveTicks = 0;
                sync();
                broadcastRadarStopIfNoneActive(sp);
            }
            return;
        }

        if (skillActiveTicks > 0) {
            skillActiveTicks--;
            if (skillActiveTicks <= 0) {
                skillCooldownTicks = SKILL_COOLDOWN;
                sync();
            }
        }
        if (skillCooldownTicks > 0) {
            skillCooldownTicks--;
        }

        if (skillActiveTicks > 0 && skillActiveTicks % 20 == 0) {
            sync();
        }
        if (skillCooldownTicks > 0 && skillCooldownTicks % 20 == 0) {
            sync();
        }
    }

    @Override
    public void clientTick() {
        if (skillActiveTicks > 0) {
            skillActiveTicks--;
            if (skillActiveTicks <= 0) {
                skillCooldownTicks = SKILL_COOLDOWN;
            }
        }
        if (skillCooldownTicks > 0) {
            skillCooldownTicks--;
        }
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("skillActiveTicks", skillActiveTicks);
        tag.putInt("skillCooldownTicks", skillCooldownTicks);
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        skillActiveTicks = tag.getInt("skillActiveTicks");
        skillCooldownTicks = tag.getInt("skillCooldownTicks");
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        writeToNbt(tag, registryLookup);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        readFromNbt(tag, registryLookup);
    }
}
