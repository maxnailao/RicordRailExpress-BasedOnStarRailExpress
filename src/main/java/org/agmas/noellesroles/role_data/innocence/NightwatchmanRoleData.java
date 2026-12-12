package org.agmas.noellesroles.role_data.innocence;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 守夜人（Nightwatchman）职业数据。
 *
 * <p>
 * 状态只描述「下一次黑灯要庇护谁」与「本次黑灯正在庇护谁」：
 * </p>
 * <ul>
 * <li>{@link #pendingShelter}：技能已选定、等待下一次黑灯开始的目标；</li>
 * <li>{@link #activeShelterTarget}：本次黑灯已开始、正在施加静止/无敌的目标；</li>
 * <li>{@link #usedTargets}：已经庇护过的玩家（每名玩家仅一次）。</li>
 * </ul>
 *
 * <p>
 * 真正的黑灯监听、效果施加、取消与身份揭示集中在 {@code NightwatchmanRole}，
 * 这里只做纯数据，避免 RoleData 里塞世界逻辑。
 * </p>
 */
public class NightwatchmanRoleData extends SimpleRoleData {

    private UUID pendingShelter;
    private UUID activeShelterTarget;
    private final Set<UUID> usedTargets = new HashSet<>();

    public NightwatchmanRoleData(RoleDataContext context) {
        super(context);
    }

    /** 已选定、等待下一次黑灯的目标；没有则为 null。 */
    public UUID pendingShelter() {
        return this.pendingShelter;
    }

    /** 本次黑灯正在庇护的目标；不在黑灯中则为 null。 */
    public UUID activeShelterTarget() {
        return this.activeShelterTarget;
    }

    /** 是否已经庇护过该玩家（每名玩家仅一次）。 */
    public boolean hasUsedOn(UUID target) {
        return target != null && this.usedTargets.contains(target);
    }

    /**
     * 技能成功时调用：记录目标并等待下一次黑灯。
     *
     * @return 目标已庇护过时返回 false（调用方据此退款/提示）
     */
    public boolean shelter(UUID target) {
        if (target == null || this.usedTargets.contains(target)) {
            return false;
        }
        this.usedTargets.add(target);
        this.pendingShelter = target;
        sync();
        return true;
    }

    /** 黑灯开始且目标不是关灯者：把待庇护目标转为本次黑灯的生效目标。 */
    public void startActiveProtection() {
        this.activeShelterTarget = this.pendingShelter;
        this.pendingShelter = null;
        sync();
    }

    public void clearPendingShelter() {
        if (this.pendingShelter != null) {
            this.pendingShelter = null;
            sync();
        }
    }

    public void clearActiveProtection() {
        if (this.activeShelterTarget != null) {
            this.activeShelterTarget = null;
            sync();
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return player == this.player;
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.pendingShelter != null) {
            tag.putUUID("PendingShelter", this.pendingShelter);
        }
        if (this.activeShelterTarget != null) {
            tag.putUUID("ActiveShelter", this.activeShelterTarget);
        }
        ListTag used = new ListTag();
        for (UUID uuid : this.usedTargets) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("uuid", uuid);
            used.add(entry);
        }
        tag.put("UsedTargets", used);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.pendingShelter = tag.hasUUID("PendingShelter") ? tag.getUUID("PendingShelter") : null;
        this.activeShelterTarget = tag.hasUUID("ActiveShelter") ? tag.getUUID("ActiveShelter") : null;
        this.usedTargets.clear();
        ListTag used = tag.getList("UsedTargets", Tag.TAG_COMPOUND);
        for (int i = 0; i < used.size(); i++) {
            CompoundTag entry = used.getCompound(i);
            if (entry.hasUUID("uuid")) {
                this.usedTargets.add(entry.getUUID("uuid"));
            }
        }
    }
}
