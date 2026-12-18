package org.agmas.noellesroles.gunfx;

import io.wifi.starrailexpress.index.SREBlocks;
import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.Nullable;

/**
 * 枪械射击轨迹广播（所有枪通用）：把弹道终点发给射手与周围观察者，
 * 客户端 {@link GunTracerRenderer} 渲染渐隐轨迹线与狙击枪专属超音速气浪/墙面与玻璃弹痕。
 * 由服务端配置 {@link NoellesRolesConfig#gunTracerEffect} 控制（默认开启）。
 */
public final class GunTracers {

    private static final int MAX_BARRIER_SKIPS = 8;

    private GunTracers() {
    }

    /** @param hit 命中的实体（null=未命中，按视线方向延伸该枪的射程）。 */
    public static void broadcast(ServerPlayer shooter, @Nullable Entity hit, ItemStack gun) {
        // 服务端侧开关：关闭时不广播任何轨迹线
        if (!NoellesRolesConfig.instance().gunTracerEffect) {
            return;
        }
        Vec3 to = hit != null
                ? hit.getBoundingBox().getCenter()
                : shooter.getEyePosition().add(shooter.getViewVector(1.0F).normalize().scale(rangeFor(gun)));
        broadcast(shooter, to, false);
    }

    /**
     * 狙击枪专用弹道广播与墙面/玻璃命中特效：
     * <ul>
     *   <li>自动跳过透明屏障/灯光方块进行精确方块射线检测，使弹道精准停留在命中的墙面或玻璃表面；</li>
     *   <li>未命中实体而命中方块时，在落点按材质生成玻璃碎裂飞溅或墙面碎屑火花粒子与命中音效（不破坏地图方块）。</li>
     * </ul>
     */
    public static void broadcastSniper(ServerPlayer shooter, @Nullable Entity hit) {
        ServerLevel level = shooter.serverLevel();
        Vec3 eye = shooter.getEyePosition();
        Vec3 dir = shooter.getViewVector(1.0F).normalize();
        double maxRange = 200.0D;

        BlockHitResult blockHit = clipIgnoringBarriers(level, eye, dir, maxRange, shooter);

        Vec3 to;
        boolean hitBlockSurface = false;
        if (hit != null) {
            to = hit.getBoundingBox().getCenter();
        } else if (blockHit != null) {
            to = blockHit.getLocation();
            hitBlockSurface = true;
        } else {
            to = eye.add(dir.scale(maxRange));
        }

        if (NoellesRolesConfig.instance().gunTracerEffect) {
            broadcast(shooter, to, false);
        }

        if (hitBlockSurface && blockHit != null) {
            spawnSniperBlockImpactFx(level, blockHit, dir);
        }
    }

    private static @Nullable BlockHitResult clipIgnoringBarriers(Level level, Vec3 eye, Vec3 dir,
            double maxRange, Entity shooter) {
        Vec3 end = eye.add(dir.scale(maxRange));
        Vec3 clipStart = eye;
        double maxDistSqr = maxRange * maxRange;

        for (int skip = 0; skip < MAX_BARRIER_SKIPS; skip++) {
            BlockHitResult hit = level.clip(new ClipContext(
                    clipStart, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
            if (hit.getType() == HitResult.Type.MISS) {
                return null;
            }
            if (isBarrierBlock(level, hit.getBlockPos())) {
                clipStart = hit.getLocation().add(dir.scale(0.2D));
                if (clipStart.distanceToSqr(eye) >= maxDistSqr) {
                    return null;
                }
                continue;
            }
            return hit;
        }
        return null;
    }

    private static void spawnSniperBlockImpactFx(ServerLevel level, BlockHitResult blockHit, Vec3 rayDir) {
        BlockPos pos = blockHit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return;
        }

        Direction face = blockHit.getDirection();
        Vec3 normal = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
        Vec3 hitPos = blockHit.getLocation().add(normal.scale(0.06D));

        if (isGlassLike(state)) {
            // 玻璃/窗格/冰面：飞溅玻璃碎渣 + 冰晶微闪 + 清脆玻璃击裂音效（不破坏原方块）
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                    hitPos.x, hitPos.y, hitPos.z, 18, 0.12D, 0.12D, 0.12D, 0.18D);
            level.sendParticles(ParticleTypes.END_ROD,
                    hitPos.x, hitPos.y, hitPos.z, 5, 0.08D, 0.08D, 0.08D, 0.06D);
            level.sendParticles(ParticleTypes.CRIT,
                    hitPos.x, hitPos.y, hitPos.z, 6, 0.10D, 0.10D, 0.10D, 0.16D);
            level.playSound(null, hitPos.x, hitPos.y, hitPos.z,
                    SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.72F,
                    1.32F + level.random.nextFloat() * 0.22F);
        } else {
            // 墙体/石材/金属/木质：方块碎屑飞溅 + 高温跳弹火花 + 冲击烟尘 + 弹着音效
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                    hitPos.x, hitPos.y, hitPos.z, 14, 0.10D, 0.10D, 0.10D, 0.16D);
            level.sendParticles(ParticleTypes.CRIT,
                    hitPos.x, hitPos.y, hitPos.z, 7, 0.08D, 0.08D, 0.08D, 0.24D);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    hitPos.x, hitPos.y, hitPos.z, 4, 0.06D, 0.06D, 0.06D, 0.18D);
            level.sendParticles(ParticleTypes.SMOKE,
                    hitPos.x, hitPos.y, hitPos.z, 5, 0.07D, 0.07D, 0.07D, 0.03D);
            level.sendParticles(ParticleTypes.CLOUD,
                    hitPos.x + normal.x * 0.05D, hitPos.y + normal.y * 0.05D, hitPos.z + normal.z * 0.05D,
                    2, 0.05D, 0.05D, 0.05D, 0.02D);

            SoundType soundType = state.getSoundType();
            level.playSound(null, hitPos.x, hitPos.y, hitPos.z,
                    soundType.getBreakSound(), SoundSource.BLOCKS, 0.65F,
                    1.22F + level.random.nextFloat() * 0.18F);
            if (isHardSurface(state)) {
                level.playSound(null, hitPos.x, hitPos.y, hitPos.z,
                        SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.18F,
                        1.85F + level.random.nextFloat() * 0.15F);
            }
        }
    }

    public static boolean isGlassLike(BlockState state) {
        if (state.is(Blocks.GLASS) || state.is(Blocks.GLASS_PANE) || state.is(Blocks.TINTED_GLASS)
                || state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE)) {
            return true;
        }
        var block = state.getBlock();
        if (block instanceof TransparentBlock || block instanceof StainedGlassBlock
                || block instanceof StainedGlassPaneBlock) {
            return true;
        }
        String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
        if (block instanceof IronBarsBlock && (path.contains("glass") || path.contains("window") || path.contains("pane"))) {
            return true;
        }
        return path.contains("glass") || path.contains("window");
    }

    private static boolean isHardSurface(BlockState state) {
        SoundType st = state.getSoundType();
        return st == SoundType.STONE || st == SoundType.METAL || st == SoundType.ANVIL
                || st == SoundType.COPPER || st == SoundType.DEEPSLATE || st == SoundType.NETHERITE_BLOCK;
    }

    public static boolean isBarrierBlock(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.BARRIER)
                || state.is(Blocks.LIGHT)
                || state.is(SREBlocks.TRAIN_LIGHT)
                || state.is(SREBlocks.REMOTE_REDSTONE)
                || state.is(TMMBlocks.BARRIER_PANEL)
                || state.is(TMMBlocks.LIGHT_BARRIER);
    }

    public static void broadcastCustom(ServerPlayer shooter, @Nullable Entity hit, double range, boolean smoke) {
        Vec3 eye = shooter.getEyePosition();
        Vec3 to = hit != null ? hit.getBoundingBox().getCenter()
                : eye.add(shooter.getViewVector(1.0F).normalize().scale(range));
        if (hit == null) {
            var collision = shooter.level().clip(new ClipContext(eye, to,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
            if (collision.getType() == HitResult.Type.BLOCK) {
                to = collision.getLocation();
            }
        }
        broadcast(shooter, to, smoke);
    }

    private static void broadcast(ServerPlayer shooter, Vec3 to, boolean smoke) {
        GunTracerS2CPacket packet = new GunTracerS2CPacket(shooter.getId(), to.x, to.y, to.z, smoke);
        for (ServerPlayer tracking : PlayerLookup.tracking(shooter)) {
            ServerPlayNetworking.send(tracking, packet);
        }
        ServerPlayNetworking.send(shooter, packet);
    }

    /**
     * 未命中实体时的弹道延伸距离：按每把枪各自的射程取值
     * （对应各枪客户端 {@code getGunTarget} 的射线检测距离）。
     */
    public static double rangeFor(ItemStack gun) {
        if (io.wifi.starrailexpress.content.item.SniperRifleItem.isSniperRifle(gun)
                || io.wifi.starrailexpress.compat.tacz.TaczXm20Compat.isTaczXm20(gun)) {
            return 200.0D;
        }
        if (gun.is(ModItems.PATROLLER_REVOLVER)) {
            return 15.0D;
        }
        if (gun.is(TMMItems.REVOLVER)
                || gun.is(TMMItems.STANDARD_REVOLVER)
                || gun.is(TMMItems.DERRINGER)) {
            return 20.0D;
        }
        return 20.0D;
    }
}
