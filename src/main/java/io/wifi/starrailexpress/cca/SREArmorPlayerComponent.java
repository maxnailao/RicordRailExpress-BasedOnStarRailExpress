package io.wifi.starrailexpress.cca;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.ArrayList;
import java.util.Map;
import java.util.TreeMap;

public class SREArmorPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<SREArmorPlayerComponent> KEY = ComponentRegistry.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "armor"), SREArmorPlayerComponent.class);
    private final Player player;
    private SREGameWorldComponent gameWorldComponent = null;

    public static ArrayList<String> canSyncedRolePaths = new ArrayList<>();
    public int armor = 0;
    public final TreeMap<Long, Integer> timedArmor = new TreeMap<>();
    private boolean potionShield;

    public int getArmor() {
        int timed = 0;
        for (int v : timedArmor.values()) {
            timed += v;
        }
        return Math.max(0, armor) + timed + (potionShield ? 1 : 0);
    }

    public boolean hasPotionShield() {
        return potionShield;
    }

    public void setPotionShield(boolean active) {
        if (potionShield != active) {
            potionShield = active;
            sync();
        }
    }

    public void breakPermanentArmor() {
        this.armor = 0;
        this.potionShield = false;
        this.sync();
    }

    public void setArmor(int layers, boolean bartenderVisible) {
        this.armor = Math.max(0, layers);
        this.sync();
    }

    public void addArmor() {
        addArmor(1);
    }

    /**
     * 增加若干层永久护盾（基础护盾，不带过期时间）。
     * <p>
     * 与 {@link #removeArmor(int)} 对称；亡命徒复活时按存活人数发放的基础护盾走这里，
     * 不要再用 {@code removeArmor(负数)} 的旧写法——它已经被参数校验挡掉，不会加盾。
     */
    public void addArmor(int layers) {
        if (layers <= 0) {
            return;
        }
        this.armor += layers;
        this.sync();
    }

    public void addTimedArmor(int layers, int ticks) {
        addTimedArmor(layers, ticks, true, false);
    }

    public void addTimedArmor(int layers, int ticks, boolean stackArmor) {
        addTimedArmor(layers, ticks, stackArmor, false);
    }

    public void addTimedArmor(int layers, int ticks, boolean stackArmor, boolean bartenderVisible) {
        if (layers <= 0 || ticks <= 0) {
            return;
        }
        if (!stackArmor) {
            timedArmor.clear();
        }
        long expireTime = this.player.level().getGameTime() + ticks;
        timedArmor.merge(expireTime, layers, Integer::sum);
        this.sync();
    }

    public void removeArmor() {
        removeArmor(1);
    }

    public void removeArmor(int amount) {
        if (amount <= 0) {
            return;
        }
        int remaining = amount;
        while (remaining > 0 && !timedArmor.isEmpty()) {
            Map.Entry<Long, Integer> first = timedArmor.firstEntry();
            int count = first.getValue();
            if (count <= remaining) {
                timedArmor.remove(first.getKey());
                remaining -= count;
            } else {
                timedArmor.put(first.getKey(), count - remaining);
                remaining = 0;
            }
        }
        if (remaining > 0 && this.potionShield) {
            this.potionShield = false;
            remaining--;
        }
        if (remaining > 0) {
            this.armor = Math.max(0, this.armor - remaining);
        }
        this.sync();
    }

    public void init() {
        clear();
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
                return canSyncedRolePaths.stream().anyMatch((p) -> p.equals(role.identifier().getPath()));
            }
        }
        return false;
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    public SREArmorPlayerComponent(Player player) {
        this.player = player;
        if (gameWorldComponent == null) {
            gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level());
        }
    }

    public void sync() {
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
            resetArmor();
            return;
        }
        if (!timedArmor.isEmpty()) {
            timedArmor.headMap(this.player.level().getGameTime(), true).clear();
        }
    }

    public static int tick_ = 0;

    @Override
    public void serverTick() {
        if (!checkIsGameRunning()) {
            if (this.armor != 0 || !this.timedArmor.isEmpty() || this.potionShield) {
                clear();
            }
            return;
        }
        if (!timedArmor.isEmpty()) {
            long now = this.player.level().getGameTime();
            int before = timedArmor.size();
            timedArmor.headMap(now, true).clear();
            if (timedArmor.size() != before) {
                this.sync();
            }
        }
    }

    public boolean giveArmor() {
        if (this.armor < 1)
            armor = 1;
        this.sync();
        return true;
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.armor > 0)
            tag.putInt("armor", this.armor);
        if (this.potionShield)
            tag.putBoolean("potionShield", true);
        if (!this.timedArmor.isEmpty()) {
            ListTag list = new ListTag();
            for (Map.Entry<Long, Integer> entry : this.timedArmor.entrySet()) {
                CompoundTag item = new CompoundTag();
                item.putLong("expire", entry.getKey());
                item.putInt("count", entry.getValue());
                list.add(item);
            }
            tag.put("timedArmor", list);
        }
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.armor = tag.contains("armor") ? tag.getInt("armor") : 0;
        this.potionShield = tag.getBoolean("potionShield");
        this.timedArmor.clear();
        if (tag.contains("timedArmor", Tag.TAG_LIST)) {
            ListTag list = tag.getList("timedArmor", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag item = list.getCompound(i);
                long expire = item.getLong("expire");
                int count = item.getInt("count");
                if (count > 0) {
                    this.timedArmor.merge(expire, count, Integer::sum);
                }
            }
        }
    }

    @Override
    public void clear() {
        resetArmor();
        this.sync();
    }

    private void resetArmor() {
        this.armor = 0;
        this.timedArmor.clear();
        this.potionShield = false;
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
