package org.agmas.noellesroles.game.roles.killer.snow_hunter;

import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.DefaultStateSyncGate;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.packet.SnowHunterRadarS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

public class SnowHunterPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {

    public static final ComponentKey<SnowHunterPlayerComponent> KEY = ModComponents.SNOW_HUNTER;

    private static final ResourceLocation PRONE_SPEED_MODIFIER_ID =
            Noellesroles.id("snow_hunter_sniper_stance_speed");
    private static final double PRONE_SPEED_MULTIPLIER = -0.55D;

    private final Player player;
    private final DefaultStateSyncGate syncGate;

    public int skillActiveTicks = 0;
    public int skillCooldownTicks = 0;
    public boolean radarActive = false;

    public boolean sniperStance = false;
    public int sniperStanceTicks = 0;
    public boolean camouflaged = false;
    public int sniperStanceCooldownTicks = 0;

    public static final int SKILL_DURATION = 8 * 20;
    public static final int SKILL_COOLDOWN = 30 * 20;
    public static final int SKILL_COST = 50;

    public static final int CAMOUFLAGE_DELAY_TICKS = 10 * 20;
    public static final int SNIPER_STANCE_SKILL_COOLDOWN = 30 * 20;
    public static final int SNIPER_STANCE_COOLDOWN_TICKS = 20 * 20;
    public static final int NORMAL_SNIPER_COOLDOWN_TICKS = 30 * 20;

    public SnowHunterPlayerComponent(@NotNull Player player) {
        this.player = player;
        this.syncGate = new DefaultStateSyncGate(player);
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    @Override
    public void init() {
        boolean wasActive = skillActiveTicks > 0;
        boolean wasStance = sniperStance || camouflaged;
        skillActiveTicks = 0;
        skillCooldownTicks = 0;
        radarActive = false;
        sniperStance = false;
        sniperStanceTicks = 0;
        camouflaged = false;
        sniperStanceCooldownTicks = 0;
        removeProneSpeedModifier();
        if (wasStance && player.getPose() == Pose.SWIMMING && !player.isInWater()) {
            player.setPose(Pose.STANDING);
        }
        sync();
        syncGate.clear();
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

    public boolean isRadarActive() {
        return skillActiveTicks > 0 || radarActive;
    }

    public boolean isSniperStance() {
        return sniperStance;
    }

    public boolean isCamouflaged() {
        return sniperStance && (camouflaged || sniperStanceTicks >= CAMOUFLAGE_DELAY_TICKS);
    }

    public int getCamouflageRemainingTicks() {
        if (!sniperStance) {
            return CAMOUFLAGE_DELAY_TICKS;
        }
        return Math.max(0, CAMOUFLAGE_DELAY_TICKS - sniperStanceTicks);
    }

    public static boolean hasSniperRifleInInventory(Player player) {
        if (player == null) {
            return false;
        }
        for (ItemStack stack : player.getInventory().items) {
            if (io.wifi.starrailexpress.content.item.SniperRifleItem.isSniperRifle(stack)
                    || io.wifi.starrailexpress.compat.tacz.TaczXm20Compat.isTaczXm20(stack)) {
                return true;
            }
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (io.wifi.starrailexpress.content.item.SniperRifleItem.isSniperRifle(stack)
                    || io.wifi.starrailexpress.compat.tacz.TaczXm20Compat.isTaczXm20(stack)) {
                return true;
            }
        }
        return false;
    }

    public boolean tryToggleSniperStance(ServerPlayer sp) {
        if (sniperStance) {
            exitSniperStance(sp, true, true);
            return true;
        }
        if (sniperStanceCooldownTicks > 0) {
            int seconds = (sniperStanceCooldownTicks + 19) / 20;
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.snow_hunter.sniper_stance_cooldown", seconds)
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        if (!hasSniperRifleInInventory(sp)) {
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.snow_hunter.sniper_stance_need_rifle")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        sniperStance = true;
        sniperStanceTicks = 0;
        camouflaged = false;
        sp.setSprinting(false);
        sp.setPose(Pose.SWIMMING);
        applyProneSpeedModifier();
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.45f, 0.78f);
        sp.displayClientMessage(
                Component.translatable("message.noellesroles.snow_hunter.sniper_stance_on")
                        .withStyle(ChatFormatting.AQUA),
                true);
        sync();
        return true;
    }

    public void exitSniperStance(ServerPlayer sp, boolean notify, boolean applyCooldown) {
        if (!sniperStance && !camouflaged) {
            return;
        }
        sniperStance = false;
        sniperStanceTicks = 0;
        camouflaged = false;
        if (applyCooldown) {
            sniperStanceCooldownTicks = SNIPER_STANCE_SKILL_COOLDOWN;
        }
        removeProneSpeedModifier();
        if (sp.getPose() == Pose.SWIMMING && !sp.isInWater()) {
            sp.setPose(Pose.STANDING);
        }
        if (notify) {
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.4f, 1.15f);
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.snow_hunter.sniper_stance_off")
                            .withStyle(ChatFormatting.GRAY),
                    true);
        }
        sync();
        syncGate.clear();
    }

    private void applyProneSpeedModifier() {
        AttributeInstance attr = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr == null) {
            return;
        }
        if (!attr.hasModifier(PRONE_SPEED_MODIFIER_ID)) {
            attr.addTransientModifier(new AttributeModifier(
                    PRONE_SPEED_MODIFIER_ID,
                    PRONE_SPEED_MULTIPLIER,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private void removeProneSpeedModifier() {
        AttributeInstance attr = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr != null && attr.hasModifier(PRONE_SPEED_MODIFIER_ID)) {
            attr.removeModifier(PRONE_SPEED_MODIFIER_ID);
        }
    }

    public void activateSkill() {
        skillActiveTicks = SKILL_DURATION;
        radarActive = true;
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

    private boolean isPublicDefaultState() {
        return !sniperStance && !camouflaged && !radarActive && skillActiveTicks <= 0;
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer recipient) {
        return syncGate.shouldSyncWith(recipient, isPublicDefaultState());
    }

    @Override
    public void writeToSyncNbtWithPlayer(CompoundTag tag, HolderLookup.Provider registryLookup,
            ServerPlayer recipient) {
        tag.putBoolean("sniperStance", sniperStance);
        tag.putBoolean("camouflaged", camouflaged);
        tag.putBoolean("radarActive", skillActiveTicks > 0);
        if (recipient == this.player) {
            tag.putInt("skillActiveTicks", skillActiveTicks);
            tag.putInt("skillCooldownTicks", skillCooldownTicks);
            tag.putInt("sniperStanceTicks", sniperStanceTicks);
            tag.putInt("sniperStanceCooldownTicks", sniperStanceCooldownTicks);
        }
        syncGate.recordSent(recipient, isPublicDefaultState());
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (!gameWorld.isRunning()) {
            if (sniperStance || camouflaged) {
                exitSniperStance(sp, false, false);
            }
            if (skillActiveTicks > 0 || radarActive) {
                skillActiveTicks = 0;
                radarActive = false;
                sync();
                broadcastRadarStopIfNoneActive(sp);
            }
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || !gameWorld.isRole(sp, ModRoles.SNOW_HUNTER)) {
            if (sniperStance || camouflaged) {
                exitSniperStance(sp, false, false);
            }
            if (skillActiveTicks > 0 || radarActive) {
                skillActiveTicks = 0;
                radarActive = false;
                sync();
                broadcastRadarStopIfNoneActive(sp);
            }
            return;
        }

        if (sniperStance) {
            sniperStanceTicks++;
            if (sp.isSprinting()) {
                sp.setSprinting(false);
            }
            applyProneSpeedModifier();
            if (!camouflaged && sniperStanceTicks >= CAMOUFLAGE_DELAY_TICKS) {
                camouflaged = true;
                sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        SoundEvents.SNOW_PLACE, SoundSource.PLAYERS, 0.35f, 1.35f);
                sp.displayClientMessage(
                        Component.translatable("message.noellesroles.snow_hunter.camouflage_active")
                                .withStyle(ChatFormatting.GREEN),
                        true);
                sync();
            } else if (!camouflaged && sniperStanceTicks % 20 == 0) {
                sync();
            }
        } else {
            removeProneSpeedModifier();
        }

        if (skillActiveTicks > 0) {
            skillActiveTicks--;
            radarActive = skillActiveTicks > 0;
            if (skillActiveTicks <= 0) {
                skillCooldownTicks = SKILL_COOLDOWN;
                sync();
            }
        } else if (radarActive) {
            radarActive = false;
            sync();
        }
        if (skillCooldownTicks > 0) {
            skillCooldownTicks--;
        }
        if (sniperStanceCooldownTicks > 0) {
            sniperStanceCooldownTicks--;
            if (sniperStanceCooldownTicks == 0 || sniperStanceCooldownTicks % 20 == 0) {
                sync();
            }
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
        if (sniperStance) {
            sniperStanceTicks++;
            if (sniperStanceTicks >= CAMOUFLAGE_DELAY_TICKS) {
                camouflaged = true;
            }
        } else {
            sniperStanceTicks = 0;
            camouflaged = false;
        }
        if (skillActiveTicks > 0) {
            skillActiveTicks--;
            radarActive = skillActiveTicks > 0;
            if (skillActiveTicks <= 0) {
                skillCooldownTicks = SKILL_COOLDOWN;
            }
        }
        if (skillCooldownTicks > 0) {
            skillCooldownTicks--;
        }
        if (sniperStanceCooldownTicks > 0) {
            sniperStanceCooldownTicks--;
        }
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("skillActiveTicks", skillActiveTicks);
        tag.putBoolean("radarActive", skillActiveTicks > 0 || radarActive);
        tag.putInt("skillCooldownTicks", skillCooldownTicks);
        tag.putBoolean("sniperStance", sniperStance);
        tag.putInt("sniperStanceTicks", sniperStanceTicks);
        tag.putBoolean("camouflaged", camouflaged);
        tag.putInt("sniperStanceCooldownTicks", sniperStanceCooldownTicks);
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (tag.contains("skillActiveTicks")) {
            skillActiveTicks = tag.getInt("skillActiveTicks");
            radarActive = skillActiveTicks > 0 || tag.getBoolean("radarActive");
        } else if (tag.contains("radarActive")) {
            radarActive = tag.getBoolean("radarActive");
        }
        if (tag.contains("skillCooldownTicks")) {
            skillCooldownTicks = tag.getInt("skillCooldownTicks");
        }
        if (tag.contains("sniperStanceCooldownTicks")) {
            sniperStanceCooldownTicks = tag.getInt("sniperStanceCooldownTicks");
        }
        sniperStance = tag.getBoolean("sniperStance");
        camouflaged = tag.getBoolean("camouflaged");
        if (tag.contains("sniperStanceTicks")) {
            sniperStanceTicks = tag.getInt("sniperStanceTicks");
        } else if (!sniperStance) {
            sniperStanceTicks = 0;
        } else if (camouflaged && sniperStanceTicks < CAMOUFLAGE_DELAY_TICKS) {
            sniperStanceTicks = CAMOUFLAGE_DELAY_TICKS;
        }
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
