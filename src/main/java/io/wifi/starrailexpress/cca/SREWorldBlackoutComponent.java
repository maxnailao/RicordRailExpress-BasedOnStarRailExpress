package io.wifi.starrailexpress.cca;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMProperties;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class SREWorldBlackoutComponent implements ServerTickingComponent {
    public static final ComponentKey<SREWorldBlackoutComponent> KEY = ComponentRegistry.getOrCreate(SRE.id("blackout"),
            SREWorldBlackoutComponent.class);
    private final Level world;
    public final List<BlackoutDetails> blackouts = new ArrayList<>();
    public int blackOutRemainingTicks = 0;
    /** 记录最后一次触发关灯的玩家 UUID（用于 MVP 积分） */
    public UUID lastBlackoutTriggeredBy = null;

    public SREWorldBlackoutComponent(Level world) {
        this.world = world;
    }

    public void reset() {
        for (BlackoutDetails detail : this.blackouts)
            detail.end(this.world);
        this.blackouts.clear();
        this.blackOutRemainingTicks = 0;
        this.lastBlackoutTriggeredBy = null;
    }

    @Override
    public void serverTick() {
        if (!world.isClientSide) {
            if (world.getServer().tickRateManager().isFrozen()) {
                return;
            }
        }
        for (int i = 0; i < this.blackouts.size(); i++) {
            BlackoutDetails detail = this.blackouts.get(i);
            detail.tick(this.world);
            if (detail.time <= 0) {
                detail.end(this.world);
                this.blackouts.remove(i);
                i--;
            }
        }
        if (this.blackOutRemainingTicks > 0)
            this.blackOutRemainingTicks--;
    }

    public boolean isBlackoutActive() {
        return this.blackOutRemainingTicks > 0;
    }

    public boolean triggerBlackout() {
        return triggerBlackout(true);
    }

    /**
     * 以center为中心，触发半径为distance的关灯
     * @param center
     * @param distance
     * @param haveSound
     * @param duration
     * @return
     */
    public boolean triggerBlackout(BlockPos center, int distance, boolean haveSound, int duration) {
        for (var pos : blackoutPositions()) {
            if (pos.distSqr(center) > distance * distance)
                continue;
            BlockState state = this.world.getBlockState(pos);
            if (!state.hasProperty(BlockStateProperties.LIT) || !state.hasProperty(TMMProperties.ACTIVE)
                    || (state.getBlock() instanceof io.wifi.starrailexpress.customblock.CustomBlock
                            && !io.wifi.starrailexpress.customblock.CustomBlockLoader.isBlackoutAffected(world, pos)))
                continue;
            if (duration > this.blackOutRemainingTicks)
                this.blackOutRemainingTicks = duration;
            int maxFloatRange = (int) ((float) duration * GameConstants.getBlackoutRandomRangePercent());
            maxFloatRange = Math.max(1, maxFloatRange);
            int randomInt = this.world.random.nextInt(0,
                    maxFloatRange);
            randomInt = Math.min(duration, randomInt);
            BlackoutDetails detail = new BlackoutDetails(pos, duration - randomInt,
                    state.getValue(BlockStateProperties.LIT));
            detail.init(this.world);
            this.blackouts.add(detail);
        }
        if (haveSound)
            playBlackoutSound(center, distance);
        return true;
    }

    public boolean triggerBlackout(boolean haveSound, int duration) {

        for (var pos : blackoutPositions()) {
            BlockState state = this.world.getBlockState(pos);
            if (!state.hasProperty(BlockStateProperties.LIT) || !state.hasProperty(TMMProperties.ACTIVE)
                    || (state.getBlock() instanceof io.wifi.starrailexpress.customblock.CustomBlock
                            && !io.wifi.starrailexpress.customblock.CustomBlockLoader.isBlackoutAffected(world, pos)))
                continue;
            if (duration > this.blackOutRemainingTicks)
                this.blackOutRemainingTicks = duration;
            int maxFloatRange = (int) ((float) duration * GameConstants.getBlackoutRandomRangePercent());
            maxFloatRange = Math.max(1, maxFloatRange);
            int randomInt = this.world.random.nextInt(0,
                    maxFloatRange);
            randomInt = Math.min(duration, randomInt);
            BlackoutDetails detail = new BlackoutDetails(pos, duration - randomInt,
                    state.getValue(BlockStateProperties.LIT));
            detail.init(this.world);
            this.blackouts.add(detail);
        }
        if (haveSound)
            playBlackoutSound();
        return true;
    }

    private java.util.Collection<BlockPos> blackoutPositions() {
        if (!(world instanceof ServerLevel level)) return GameUtils.resetPoints;
        var customPositions = io.wifi.starrailexpress.customblock.CustomBlockRuntime.loadedPositions(level);
        if (customPositions.isEmpty()) return GameUtils.resetPoints;
        var positions = new java.util.LinkedHashSet<>(GameUtils.resetPoints);
        var area = AreasWorldComponent.KEY.get(level).getPlayArea();
        for (BlockPos pos : customPositions) {
            if (area.contains(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)
                    && io.wifi.starrailexpress.customblock.CustomBlockLoader.isBlackoutAffected(level, pos)) {
                positions.add(pos);
            }
        }
        return positions;
    }

    public void playBlackoutSound() {
        playBlackoutSound(null, -1);
    }

    /**
     * 播放关灯音效并施加黑暗/失明。
     * 当 {@code center != null && distance > 0} 时为区域关灯，仅影响距离 {@code center} 不超过 {@code distance} 格的玩家；
     * 否则为全局关灯，影响全图存活玩家。
     */
    public void playBlackoutSound(BlockPos center, int distance) {
        if (this.world instanceof ServerLevel serverWorld) {
            double maxDistSqr = (center != null && distance > 0) ? (double) distance * (double) distance : -1.0;
            for (ServerPlayer player : serverWorld.players()) {
                if (GameUtils.isPlayerAliveAndSurvival(player)) {
                    if (maxDistSqr > 0 && player.blockPosition().distSqr(center) > maxDistSqr) {
                        continue;
                    }
                    final var role = SREGameWorldComponent.KEY.get(world).getRole(player);
                    if (role != null) {
                        if ((!role.canUseKiller() && !role.isNeutralForKiller()
                                && !role.canIgnoreBlackout(player))) {
                            player.addEffect(
                                    new MobEffectInstance(MobEffects.BLINDNESS, 140, 0, false, false, false));
                            player.addEffect(
                                    new MobEffectInstance(MobEffects.DARKNESS, 140, 0, false, false, false));
                        }
                    }
                    player.connection.send(new ClientboundSoundPacket(
                            BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.AMBIENT_BLACKOUT),
                            SoundSource.PLAYERS,
                            player.getX(), player.getY(), player.getZ(), 100f, 1f, player.getRandom().nextLong()));
                }
            }

        }
    }

    public static int getMaxDuration(Level world) {
        int duration = (int) (GameConstants.getBlackoutMaxDuration());
        return duration;
    }

    public boolean triggerBlackout(boolean haveSound) {
        if (this.blackOutRemainingTicks > 0)
            return false;
        int duration = getMaxDuration(world);
        return triggerBlackout(haveSound, duration);
    }

    @Override
    public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        ListTag list = new ListTag();
        for (BlackoutDetails detail : this.blackouts)
            list.add(detail.writeToNbt());
        tag.put("blackouts", list);

    }

    @Override
    public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.blackouts.clear();
        for (Tag element : tag.getList("blackouts", 10)) {
            BlackoutDetails detail = new BlackoutDetails((CompoundTag) element);
            detail.init(this.world);
            this.blackouts.add(detail);
        }

    }

    public static class BlackoutDetails {
        private final BlockPos pos;
        private final boolean original;
        private int time;

        public BlackoutDetails(BlockPos pos, int time, boolean original) {
            this.pos = pos;
            this.time = time;
            this.original = original;
        }

        public BlackoutDetails(@NotNull CompoundTag tag) {
            this.pos = new BlockPos(tag.getInt("x"), tag.getInt("y"), tag.getInt("z"));
            this.time = tag.getInt("time");
            this.original = tag.getBoolean("original");
        }

        public void init(@NotNull Level world) {
            BlockState state = world.getBlockState(this.pos);
            if (!state.hasProperty(BlockStateProperties.LIT) || !state.hasProperty(TMMProperties.ACTIVE)
                    || (state.getBlock() instanceof io.wifi.starrailexpress.customblock.CustomBlock
                            && !io.wifi.starrailexpress.customblock.CustomBlockLoader.isBlackoutAffected(world, pos)))
                return;
            world.setBlockAndUpdate(this.pos,
                    state.setValue(BlockStateProperties.LIT, false).setValue(TMMProperties.ACTIVE, false));
            world.playSound(null, this.pos, TMMSounds.BLOCK_LIGHT_TOGGLE, SoundSource.BLOCKS, 0.5f, 1f);
        }

        public void end(@NotNull Level world) {
            BlockState state = world.getBlockState(this.pos);
            if (!state.hasProperty(BlockStateProperties.LIT) || !state.hasProperty(TMMProperties.ACTIVE)
                    || (state.getBlock() instanceof io.wifi.starrailexpress.customblock.CustomBlock
                            && !io.wifi.starrailexpress.customblock.CustomBlockLoader.isBlackoutAffected(world, pos)))
                return;
            world.setBlockAndUpdate(this.pos,
                    state.setValue(BlockStateProperties.LIT, this.original).setValue(TMMProperties.ACTIVE, true));
            world.playSound(null, this.pos, TMMSounds.BLOCK_LIGHT_TOGGLE, SoundSource.BLOCKS, 0.5f, 0.5f);
        }

        public void tick(Level world) {
            if (this.time > 0)
                this.time--;
            if (this.time > 4)
                return;
            BlockState state = world.getBlockState(this.pos);
            if (!state.hasProperty(BlockStateProperties.LIT) || !state.hasProperty(TMMProperties.ACTIVE)
                    || (state.getBlock() instanceof io.wifi.starrailexpress.customblock.CustomBlock
                            && !io.wifi.starrailexpress.customblock.CustomBlockLoader.isBlackoutAffected(world, pos)))
                return;
            switch (this.time) {
                case 0 -> this.end(world);
                case 1, 3 -> {
                    world.setBlockAndUpdate(this.pos, state.setValue(BlockStateProperties.LIT, false));
                    world.playSound(null, this.pos, TMMSounds.BLOCK_BUTTON_TOGGLE_NO_POWER, SoundSource.BLOCKS, 0.1f,
                            1f);
                }
                case 2, 5 -> {
                    world.setBlockAndUpdate(this.pos, state.setValue(BlockStateProperties.LIT, true));
                    world.playSound(null, this.pos, TMMSounds.BLOCK_BUTTON_TOGGLE_NO_POWER, SoundSource.BLOCKS, 0.1f,
                            1f);
                }
            }
        }

        public CompoundTag writeToNbt() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("x", this.pos.getX());
            tag.putInt("y", this.pos.getY());
            tag.putInt("z", this.pos.getZ());
            tag.putInt("time", this.time);
            tag.putBoolean("original", this.original);
            return tag;
        }
    }
    
    public static SREWorldBlackoutComponent getInstance(Player player) {
        return KEY.get(player.level());
    }
    public static SREWorldBlackoutComponent getInstance(Level level) {
        return KEY.get(level);
    }
}