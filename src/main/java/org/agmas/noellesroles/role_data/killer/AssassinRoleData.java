package org.agmas.noellesroles.role_data.killer;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.init.FootstepVanishEffectSync;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;

/** 静步按 tick 消耗和恢复，客户端只推算显示，切换和到达上下限时由服务端校正。 */
public final class AssassinRoleData extends SimpleRoleData {
    private static final int MAX_STEP_TICKS = 20 * 20;
    private static final int EXTRA_KNIFE_TICKS = 20 * 20;

    private int stepTicks = MAX_STEP_TICKS;
    private boolean active;
    private int openingKnifeTicks = -1;

    public AssassinRoleData(RoleDataContext context) {
        super(context);
    }

    public boolean isActive() {
        return active;
    }

    public int remainingSeconds() {
        return (stepTicks + 19) / 20;
    }

    public boolean isKnifeLocked() {
        return openingKnifeTicks != 0;
    }

    public boolean toggle() {
        if (!(player instanceof ServerPlayer serverPlayer)) return false;
        if (active) {
            stop();
        } else {
            if (stepTicks <= 0 || !GameUtils.isPlayerAliveAndSurvival(player)) return false;
            FootstepVanishEffectSync.applySilentStep(serverPlayer, stepTicks);
            active = true;
        }
        sync();
        return true;
    }

    private void stop() {
        if (active && player instanceof ServerPlayer serverPlayer) {
            FootstepVanishEffectSync.removeSilentStep(serverPlayer);
        }
        active = false;
    }

    @Override
    public void clear() {
        stop();
    }

    private void tickOpeningKnife() {
        if (openingKnifeTicks > 0) {
            openingKnifeTicks--;
        } else if (openingKnifeTicks < 0) {
            // 分配职业后才会统一施加安全期冷却，首 tick 再叠加，兼容轮选和无安全期模式。
            var safe = player.getEffect(ModEffects.SAFE_TIME);
            openingKnifeTicks = safe != null ? safe.getDuration() + EXTRA_KNIFE_TICKS
                    : (int) Math.max(0, EXTRA_KNIFE_TICKS - GameUtils.getTicksFromGameStart(player.level()));
            if (openingKnifeTicks > 0) {
                player.getCooldowns().addCooldown(ModItems.THROWING_KNIFE, openingKnifeTicks);
            }
        }
    }

    @Override
    public void serverTick() {
        tickOpeningKnife();
        if (active) {
            stepTicks--;
            if (stepTicks <= 0 || !GameUtils.isPlayerAliveAndSurvival(player)
                    || (!player.hasEffect(ModEffects.JINGBU) && !player.hasEffect(ModEffects.JINGMOQIANXING))) {
                stop();
                sync();
            }
        } else if (stepTicks < MAX_STEP_TICKS) {
            stepTicks++;
            if (stepTicks == MAX_STEP_TICKS) sync();
        }
    }

    @Override
    public void clientTick() {
        if (active) {
            if (stepTicks > 0) stepTicks--;
        } else if (stepTicks < MAX_STEP_TICKS) {
            stepTicks++;
        }
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putInt("stepTicks", stepTicks);
        tag.putBoolean("active", active);
        tag.putInt("openingKnifeTicks", openingKnifeTicks);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        stepTicks = tag.getInt("stepTicks");
        active = tag.getBoolean("active");
        openingKnifeTicks = tag.getInt("openingKnifeTicks");
    }
}
