package io.wifi.starrailexpress.content.block;

import com.mojang.serialization.MapCodec;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import io.wifi.starrailexpress.content.block_entity.SecurityMonitorBlockEntity;
import io.wifi.starrailexpress.game.SecurityCameraChunkTickets;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.SecurityCameraModePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;

import java.awt.*;
import java.util.List;

public class SecurityMonitorBlock extends BaseEntityBlock implements TaskInstinctShowableInterface {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    protected static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 12.0D, 16.0D);

    public static final MapCodec<SecurityMonitorBlock> CODEC = simpleCodec(SecurityMonitorBlock::new);

    public SecurityMonitorBlock(BlockBehaviour.Properties settings) {
        super(settings);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SecurityMonitorBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player,
            BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (stack.is(ModItems.MONITORING_TERMINAL)) {
            return InteractionResult.PASS; // 传递给物品处理
        }
        if (world.isClientSide) {
            return InteractionResult.SUCCESS; // 客户端直接返回，主要逻辑在服务端
        }
        // 检查玩家是否按下了Shift键
        if (player.isShiftKeyDown()) {
            // 退出监控模式
            exitSecurityMode((ServerPlayer) player);
            return InteractionResult.SUCCESS;
        } else {
            if (player instanceof ServerPlayer serverPlayer) {
                openMonitorRemotely(serverPlayer, pos);
            }
            return InteractionResult.SUCCESS;
        }
    }

    public static boolean openMonitorRemotely(ServerPlayer player, BlockPos monitorPos) {
        Level world = player.level();
        BlockEntity blockEntity = world.getBlockEntity(monitorPos);
        if (!(blockEntity instanceof SecurityMonitorBlockEntity monitorEntity)) {
            player.displayClientMessage(Component.literal("绑定的监控器不存在或已损坏").withStyle(ChatFormatting.RED), true);
            return false;
        }

        List<BlockPos> cameraPositions = monitorEntity.getCameraPositions();
        if (cameraPositions.isEmpty()) {
            player.displayClientMessage(Component.literal("此监控器未连接任何摄像头").withStyle(ChatFormatting.RED), true);
            return false;
        }

        var previous = SecurityCameraChunkTickets.getView(player);
        int previousIndex = previous != null && previous.monitorPos().equals(monitorPos)
                ? cameraPositions.indexOf(previous.cameraPos().subtract(monitorPos)) : -1;
        int cameraId = (previousIndex + 1) % cameraPositions.size();
        BlockPos cameraPos = monitorPos.offset(cameraPositions.get(cameraId));
        BlockState cameraState = world.getBlockState(cameraPos);
        Direction facing = cameraState.getBlock() instanceof CameraBlock
                ? cameraState.getValue(CameraBlock.FACING) : null;
        float yaw = facing == null ? 0.0F : facing.getOpposite().toYRot();
        player.displayClientMessage(Component.literal("切换到摄像头 " + (cameraId + 1) +
                ": X=" + cameraPos.getX() + ", Y=" + cameraPos.getY() + ", Z=" + cameraPos.getZ()
                + (facing == null ? "" : ", 方向=" + facing.getName()))
                .withStyle(ChatFormatting.AQUA), true);
        if (previous == null) {
            player.displayClientMessage(Component.literal("已进入监控模式").withStyle(ChatFormatting.GREEN), true);
        }
        PacketTracker.sendToClient(player, new SecurityCameraModePayload(true, cameraPos, monitorPos, yaw, cameraId));
        SecurityCameraChunkTickets.trackForPlayer(player.serverLevel(), player, monitorPos, cameraPos);
        return true;
    }

    public static void exitSecurityMode(ServerPlayer player) {
        var view = SecurityCameraChunkTickets.getView(player);
        if (view != null && SecurityCameraChunkTickets.untrackForPlayer(player) && !view.followingPlayer()) {
            player.displayClientMessage(Component.literal("已退出监控模式").withStyle(ChatFormatting.RED), true);
            PacketTracker.sendToClient(player,
                    new SecurityCameraModePayload(false, BlockPos.ZERO, BlockPos.ZERO, 0.0F, -1));
        }
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        return null;
    }

    @Override
    public boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player) {
        var roleCCA = SRERoleWorldComponent.KEY.get(level);
        return roleCCA.isRole(player, ModRoles.DELAYER);
    }

    @Override
    public Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player) {
        return java.awt.Color.WHITE;
    }
}
