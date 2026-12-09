package io.wifi.starrailexpress.cca;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.ArrayList;
import java.util.UUID;

public class SREPlayerPoisonComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<SREPlayerPoisonComponent> KEY = ComponentRegistry.getOrCreate(SRE.id("poison"),
            SREPlayerPoisonComponent.class);
    public static final Tuple<Integer, Integer> clampTime = new Tuple<>(800, 1400);

    /**
     * 中毒后多久开始播放「心跳 + 视野脉冲」预警（刻）：8 秒。
     *
     * <p>预热结束后，预警会按本次中毒剩余时间从轻到重推进：心跳间隔 60 → 10 刻、音量 0.5 → 1.0，
     * 越接近毒发越急。归一化用的是这次中毒的实际总时长（{@code initialPoisonTicks}），
     * 所以 20 秒的毒针和 40~70 秒的床/马桶毒都能得到完整的渐强曲线。
     */
    public static final int WARNING_DELAY_TICKS = 160;
    /** 心跳最快/最慢间隔（刻）。 */
    private static final int MIN_HEARTBEAT_INTERVAL = 10;
    private static final int MAX_HEARTBEAT_INTERVAL = 60;
    /** 心跳最轻/最响音量。 */
    private static final float MIN_HEARTBEAT_VOLUME = 0.5F;
    private static final float MAX_HEARTBEAT_VOLUME = 1.0F;
    private final Player player;
    public int poisonTicks = -1;
    private boolean fakePoison;

    public boolean isFakePoisoned() {
        return fakePoison && poisonTicks > 0;
    }
    private int initialPoisonTicks = 0;
    private int poisonPulseCooldown = 0;
    public float pulseProgress = 0f;
    public boolean pulsing = false;
    public UUID poisoner;
    private SREGameWorldComponent gameWorldComponent = null;
    public static ArrayList<String> canSyncedRolePaths = new ArrayList<>();

    public void setFakePoisonTicks(int ticks) {
        if (ticks > 0 && (poisonTicks <= 0 || fakePoison) && currentRoleCanBePoisoned()) {
            poisonTicks = ticks;
            initialPoisonTicks = ticks;
            fakePoison = true;
            poisoner = null;
            sync_with_all();
        }
    }

    public int getPoisonTicks() {
        return this.poisonTicks;
    }

    public SREPlayerPoisonComponent(Player player) {
        this.player = player;
        gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level());
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        if (player == this.player)
            return true;
        if (gameWorldComponent == null) {
            gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level());
        }
        if (gameWorldComponent != null) {
            var role = gameWorldComponent.getRole(player);
            if (role != null) {
                return canSyncedRolePaths.contains(role.identifier().getPath());
            }
        }
        return false;
    }

    @Override
    public Player getPlayer() {
        return this.player;
    }

    public void sync() {
        KEY.sync(this.player);
    }

    @Override
    public void init() {
        this.fakePoison = false;
        this.poisonTicks = -1;
        this.poisonPulseCooldown = 0;
        this.initialPoisonTicks = 0;
        this.pulseProgress = 0f;
        this.pulsing = false;
        this.sync_with_all();
    }

    @Override
    public void clear() {
        this.init();
    }

    /**
     * 解毒（无来源）：清除中毒状态，若此前确实处于中毒中则记录一条回放事件。
     */
    public void cure() {
        cure(null);
    }

    /**
     * 解毒（带来源）：{@code healthBy} 为施药者，非空时回放事件会带上「谁治好了谁」。
     * 注意只在真正处于中毒状态（poisonTicks > 0）时才记录，避免空放解毒剂刷回放。
     */
    public void cure(@Nullable Player healthBy) {
        if (poisonTicks > 0) {
            if (healthBy != null) {
                SRE.REPLAY_MANAGER.recordCustomEvent(
                        Component.translatable("replay.event.poison.health.with_source",
                                GameReplayUtils.getReplayPlayerDisplayText(healthBy, true),
                                GameReplayUtils.getReplayPlayerDisplayText(player, true)));
            } else {
                SRE.REPLAY_MANAGER.recordCustomEvent(
                        Component.translatable("replay.event.poison.health",
                                GameReplayUtils.getReplayPlayerDisplayText(player, true)));
            }
        }
        this.init();
    }

    public void sync_with_all() {
        for (var p : this.player.getServer().getPlayerList().getPlayers()) {
            KEY.syncWith(p, this.player.asComponentProvider());
        }
        KEY.sync(this.player);
    }

    public boolean checkIsGameRunning() {
        if (gameWorldComponent == null) {
            gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level());
        }
        return gameWorldComponent.gameStatus.equals(SREGameWorldComponent.GameStatus.ACTIVE);
    }

    @Override
    public void clientTick() {
        if (!checkIsGameRunning()) {
            this.poisonTicks = 0;
            this.poisonPulseCooldown = 0;
            this.poisoner = null;
            return;
        }
        if (this.poisonTicks > 0)
            this.poisonTicks--;
        if (this.poisonTicks > 0) {
            // 用「本次中毒的实际总时长」归一化，而不是固定的 clampTime 上限：
            // 毒针只有 20 秒，按 1400 刻算会让心跳一上来就很响、很急。
            int total = this.initialPoisonTicks > 0
                    ? Math.max(this.initialPoisonTicks, this.poisonTicks)
                    : clampTime.getB();
            int elapsed = Math.max(0, total - this.poisonTicks);
            // 预警延迟不超过总时长的一半，避免短毒完全听不到预警。
            int delay = Math.min(WARNING_DELAY_TICKS, total / 2);
            if (elapsed < delay) {
                return;
            }

            int warnWindow = Math.max(1, total - delay);
            float urgency = Math.min(1F, (elapsed - delay) / (float) warnWindow);

            int dynamicCooldown = Math.round(MAX_HEARTBEAT_INTERVAL
                    - (MAX_HEARTBEAT_INTERVAL - MIN_HEARTBEAT_INTERVAL) * urgency);

            if (this.poisonPulseCooldown <= 0) {
                this.poisonPulseCooldown = dynamicCooldown;

                this.pulsing = true;

                float volume = MIN_HEARTBEAT_VOLUME
                        + (MAX_HEARTBEAT_VOLUME - MIN_HEARTBEAT_VOLUME) * urgency;

                this.player.playNotifySound(
                        SoundEvents.WARDEN_HEARTBEAT,
                        SoundSource.PLAYERS,
                        volume,
                        1f);
            } else {
                this.poisonPulseCooldown--;
            }
        } else {
            this.poisonPulseCooldown = 0;
        }
    }

    @Override
    public void serverTick() {
        // 职业自带中毒免疫（SRERole#canBePoisoned() == false）：直接清掉已有中毒状态。
        if (this.poisonTicks > 0 && !currentRoleCanBePoisoned()) {
            this.poisonTicks = -1;
            this.poisoner = null;
            this.sync();
            return;
        }
        if (this.poisonTicks > 0) {
            this.poisonTicks--;
            if (this.poisonTicks == 0) {
                if (fakePoison) {
                    init();
                    return;
                }
                this.poisonTicks = -1;
                GameUtils.killPlayer(this.player, true,
                        this.poisoner == null ? null : this.player.level().getPlayerByUUID(this.poisoner),
                        GameConstants.DeathReasons.POISON);
                this.poisoner = null;
                this.sync();
                
                // 清除感染状态（中毒致死时清除感染）
                InfectedPlayerComponent infectedComponent = org.agmas.noellesroles.component.ModComponents.INFECTED.get(this.player);
                if (infectedComponent.infectedTicks > 0) {
                    infectedComponent.cure();
                }
            }
        }
    }

    /**
     * 当前职业是否允许被中毒。无游戏世界组件 / 无职业时视为允许（保持原行为）。
     */
    private boolean currentRoleCanBePoisoned() {
        if (gameWorldComponent == null) {
            gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level());
        }
        if (gameWorldComponent == null) {
            return true;
        }
        var role = gameWorldComponent.getRole(this.player);
        return role == null || role.canBePoisoned();
    }

    public void setPoisonTicks(int ticks, UUID poisoner) {
        if (ticks > 0 && !currentRoleCanBePoisoned()) {
            return;
        }
        // 回放记录：仅在「从无中毒 -> 有中毒」这一刻记一次，避免续毒刷新时长时重复刷屏
        if (poisonTicks <= 0 && ticks > 0) {
            if (poisoner != null) {
                var poisonerPlayer = player.level().getPlayerByUUID(poisoner);
                SRE.REPLAY_MANAGER.recordCustomEvent(
                        Component.translatable("replay.event.poison.trigger.with_source",
                                GameReplayUtils.getReplayPlayerDisplayText(poisonerPlayer, true),
                                GameReplayUtils.getReplayPlayerDisplayText(player, true),
                                String.format("%.1f", ticks / 20f)));
            } else {
                SRE.REPLAY_MANAGER.recordCustomEvent(
                        Component.translatable("replay.event.poison.trigger",
                                GameReplayUtils.getReplayPlayerDisplayText(player, true),
                                String.format("%.1f", ticks / 20f)));
            }
        }
        this.poisoner = poisoner;
        this.poisonTicks = ticks;
        this.fakePoison = false;
        if (this.initialPoisonTicks == 0)
            this.initialPoisonTicks = ticks;
        this.sync();
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.poisoner != null || fakePoison) {
            if (this.poisoner != null) tag.putUUID("poisoner", this.poisoner);
            if (this.poisonTicks >= 0)
                tag.putInt("poisonTicks", this.poisonTicks);
            if (fakePoison) tag.putBoolean("fakePoison", true);
            if (this.initialPoisonTicks >= 0)
                tag.putInt("initialPoisonTicks", this.initialPoisonTicks);
        }
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.poisoner = tag.contains("poisoner") ? tag.getUUID("poisoner") : null;
        this.poisonTicks = tag.contains("poisonTicks") ? tag.getInt("poisonTicks") : -1;
        this.fakePoison = tag.getBoolean("fakePoison");
        this.initialPoisonTicks = tag.contains("initialPoisonTicks") ? tag.getInt("initialPoisonTicks") : 0;
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}