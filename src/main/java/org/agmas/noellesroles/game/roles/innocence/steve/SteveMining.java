package org.agmas.noellesroles.game.roles.innocence.steve;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.content.block.DoorPartBlock;
import io.wifi.starrailexpress.event.OnGameEnd;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.content.block.scene.SceneGateBlock;
import org.agmas.noellesroles.init.ModItems;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** 冒险模式下由服务端验证一次挖掘，不触发连锁掉落，按对局恢复地图。 */
final class SteveMining {
    private record Saved(BlockState state, CompoundTag data) {}
    private static final Map<ServerLevel, Map<BlockPos, Saved>> MINED = new WeakHashMap<>();
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    static void register() {
        AttackBlockCallback.EVENT.register((player, level, hand, pos, face) -> {
            if (hand != InteractionHand.MAIN_HAND || !player.getMainHandItem().is(ModItems.STEVE_PICKAXE))
                return InteractionResult.PASS;
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (player instanceof ServerPlayer sp && SteveRole.canUse(sp)) mine(sp, pos);
            return InteractionResult.SUCCESS;
        });
        OnGameEnd.EVENT.register((level, game) -> restore(level));
        ServerWorldEvents.UNLOAD.register((server, level) -> restore(level));
    }

    private static boolean door(BlockState state) {
        var b = state.getBlock();
        return state.is(BlockTags.DOORS) || state.is(BlockTags.TRAPDOORS) || b instanceof DoorPartBlock
                || b instanceof DoorBlock || b instanceof TrapDoorBlock || b instanceof FenceGateBlock
                || b instanceof SceneGateBlock;
    }

    private static void mine(ServerPlayer sp, BlockPos pos) {
        var level = sp.serverLevel();
        var area = AreasWorldComponent.KEY.get(level).getPlayArea();
        if (area == null || !area.contains(pos.getCenter()) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.hasChunkAt(pos) || !sp.canInteractWithBlock(pos, 0)) return;
        var eye = sp.getEyePosition();
        var hit = level.clip(new ClipContext(eye, eye.add(sp.getLookAngle().scale(sp.blockInteractionRange())),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, sp));
        if (hit.getType() != HitResult.Type.BLOCK || !pos.equals(hit.getBlockPos())) return;
        var state = level.getBlockState(pos);
        if (door(state)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.steve.door"), true);
            return;
        }
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0 || state.liquid()) return;
        var entity = level.getBlockEntity(pos);
        var saved = new Saved(state, entity == null ? null : entity.saveWithFullMetadata(level.registryAccess()));
        // 移除容器时不让 onRemove 把物品掉到地上，否则恢复时会重复生成。
        if (entity != null) level.removeBlockEntity(pos);
        if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS)) {
            if (entity != null) level.setBlockEntity(entity);
            return;
        }
        MINED.computeIfAbsent(level, ignored -> new HashMap<>()).putIfAbsent(pos.immutable(), saved);
        level.levelEvent(2001, pos, Block.getId(state));
        sp.getMainHandItem().hurtAndBreak(1, sp, EquipmentSlot.MAINHAND);
    }

    private static void restore(ServerLevel level) {
        var saved = MINED.remove(level);
        if (saved == null) return;
        saved.forEach((pos, block) -> {
            level.setBlock(pos, block.state(), FLAGS);
            if (block.data() == null) return;
            var entity = level.getBlockEntity(pos);
            if (entity != null) {
                entity.loadWithComponents(block.data(), level.registryAccess());
                entity.setChanged();
                level.sendBlockUpdated(pos, block.state(), block.state(), Block.UPDATE_CLIENTS);
            }
        });
    }
}
