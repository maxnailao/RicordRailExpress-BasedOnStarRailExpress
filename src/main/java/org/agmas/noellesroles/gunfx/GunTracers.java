package org.agmas.noellesroles.gunfx;

import io.wifi.starrailexpress.index.SREBlocks;
import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.NRSounds;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 枪械射击轨迹广播与狙击枪写实弹道声效/材质命中特效：
 * <ul>
 *   <li>普通枪械：发送弹道终点给周围客户端渲染；</li>
 *   <li>狙击枪（原版即时着弹与 TaCZ XM-20 共用）：
 *     <ul>
 *       <li>弹道线段距附近玩家耳边 ≤ 4 格时，在最近点精准播放 3D 超音速裂空+多普勒呼啸音效；</li>
 *       <li>着弹点按雪地 / 泥土草地 / 木材 / 砖石墙面 / 金属跳弹 / 玻璃六类材质播放专属合成音效与定向粒子特效（不破坏地图方块）。</li>
 *     </ul>
 *   </li>
 * </ul>
 */
public final class GunTracers {

    private static final int MAX_BARRIER_SKIPS = 8;
    private static final double FLYBY_MAX_EAR_DIST = 4.0D;
    private static final double FLYBY_MIN_ALONG_DIST = 1.5D;

    private static final List<DelayedFlybySound> DELAYED_FLYBY = new ArrayList<>();

    private record DelayedFlybySound(
            UUID listenerId,
            double x, double y, double z,
            float volume, float pitch, long seed,
            int remainingTicks
    ) {
        DelayedFlybySound dec() {
            return new DelayedFlybySound(listenerId, x, y, z, volume, pitch, seed, remainingTicks - 1);
        }
    }

    public enum ImpactMaterial {
        GLASS,
        SNOW,
        METAL,
        WOOD,
        GROUND,
        WALL
    }

    private GunTracers() {
    }

    /** 服务端每 tick 推进延迟播放的弹道掠过耳边音效（适配 TaCZ XM-20 物理弹速，供 END_SERVER_TICK 调用）。 */
    public static void tickScheduledFlyby(MinecraftServer server) {
        if (DELAYED_FLYBY.isEmpty()) {
            return;
        }
        var holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(NRSounds.SNIPER_FLYBY);
        for (int i = DELAYED_FLYBY.size() - 1; i >= 0; i--) {
            DelayedFlybySound entry = DELAYED_FLYBY.get(i).dec();
            if (entry.remainingTicks() <= 0) {
                DELAYED_FLYBY.remove(i);
                ServerPlayer listener = server.getPlayerList().getPlayer(entry.listenerId());
                if (listener != null) {
                    listener.connection.send(new ClientboundSoundPacket(
                            holder, SoundSource.PLAYERS,
                            entry.x(), entry.y(), entry.z(),
                            entry.volume(), entry.pitch(), entry.seed()));
                }
            } else {
                DELAYED_FLYBY.set(i, entry);
            }
        }
    }

    /** @param hit 命中的实体（null=未命中，按视线方向延伸该枪的射程）。 */
    public static void broadcast(ServerPlayer shooter, @Nullable Entity hit, ItemStack gun) {
        if (!NoellesRolesConfig.instance().gunTracerEffect) {
            return;
        }
        Vec3 to = hit != null
                ? hit.getBoundingBox().getCenter()
                : shooter.getEyePosition().add(shooter.getViewVector(1.0F).normalize().scale(rangeFor(gun)));
        broadcast(shooter, to, false);
    }

    /**
     * 原版狙击枪（立即着弹）专用弹道广播、擦耳超音速飞过音效与多材质方块命中特效。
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
            Vec3 rayEnd = eye.add(dir.scale(maxRange));
            Optional<Vec3> exactClip = hit.getBoundingBox().inflate(0.18D).clip(eye, rayEnd);
            if (exactClip.isPresent()) {
                to = exactClip.get();
            } else {
                // 延迟补偿兜底：把目标中心投影到射手准星射线上，绝不把弹道拉偏到脚底或偏离准星
                double projDist = Math.max(0.5D, hit.getBoundingBox().getCenter().subtract(eye).dot(dir));
                to = eye.add(dir.scale(Math.min(maxRange, projDist)));
            }
        } else if (blockHit != null) {
            to = blockHit.getLocation();
            hitBlockSurface = true;
        } else {
            to = eye.add(dir.scale(maxRange));
        }

        if (NoellesRolesConfig.instance().gunTracerEffect) {
            broadcastLongRange(shooter, to, false);
        }

        // 即时着弹：立刻在弹道最近耳边点触发超音速划过音效
        playSniperFlybySounds(level, shooter, eye, to, 0.0D);

        if (hitBlockSurface && blockHit != null) {
            spawnSniperBlockImpactFx(level, blockHit, dir);
        }
    }

    public static void broadcastTaczSniper(ServerPlayer shooter, double maxRange, double speedBlocksPerTick) {
        broadcastTaczSniper(shooter, shooter.getViewVector(1.0F).normalize(), maxRange, speedBlocksPerTick);
    }

    /**
     * 物理弹丸狙击枪（如 TaCZ XM-20，320 m/s = 16 格/tick）开火时按指定射击方向（含倍镜实时晃动角）
     * 广播自定义 3D 超音速弹道，并按实际弹速计算飞抵附近玩家耳边最近点的延迟 tick。
     */
    public static void broadcastTaczSniper(ServerPlayer shooter, Vec3 fireDir, double maxRange, double speedBlocksPerTick) {
        ServerLevel level = shooter.serverLevel();
        Vec3 eye = shooter.getEyePosition();
        Vec3 dir = (fireDir != null && fireDir.lengthSqr() > 1.0E-6D)
                ? fireDir.normalize()
                : shooter.getViewVector(1.0F).normalize();
        BlockHitResult blockHit = clipIgnoringBarriers(level, eye, dir, maxRange, shooter);
        Vec3 end = blockHit != null ? blockHit.getLocation() : eye.add(dir.scale(maxRange));

        // 精确对候选实体的碰撞箱做射线求交（避免 ProjectileUtil.getEntityHitResult 返回 entity.position() 导致落点掉到脚底）
        double bestDistSqr = eye.distanceToSqr(end);
        Vec3 to = end;
        AABB searchBox = new AABB(eye, end).inflate(1.2D);
        for (Entity candidate : level.getEntities(shooter, searchBox,
                e -> !e.isSpectator() && e.isPickable() && e.isAlive())) {
            AABB box = candidate.getBoundingBox().inflate(0.15D);
            Optional<Vec3> clipPt = box.clip(eye, end);
            if (clipPt.isPresent()) {
                double dSq = eye.distanceToSqr(clipPt.get());
                if (dSq < bestDistSqr) {
                    bestDistSqr = dSq;
                    to = clipPt.get();
                }
            }
        }

        if (NoellesRolesConfig.instance().gunTracerEffect) {
            broadcastLongRange(shooter, to, false);
        }
        playSniperFlybySounds(level, shooter, eye, to, speedBlocksPerTick);
    }

    /** 向同维度 220 格内玩家及射手广播远距狙击弹道，突破原版 tracking 视野限制。 */
    private static void broadcastLongRange(ServerPlayer shooter, Vec3 to, boolean smoke) {
        GunTracerS2CPacket packet = new GunTracerS2CPacket(shooter.getId(), to.x, to.y, to.z, smoke);
        double maxDistSqr = 220.0D * 220.0D;
        Vec3 shooterPos = shooter.position();
        for (ServerPlayer viewer : shooter.serverLevel().players()) {
            if (viewer == shooter
                    || viewer.distanceToSqr(shooterPos) <= maxDistSqr
                    || viewer.distanceToSqr(to) <= maxDistSqr) {
                ServerPlayNetworking.send(viewer, packet);
            }
        }
    }

    /**
     * 物理弹丸狙击枪（如 TaCZ XM-20，320 m/s = 16 格/tick）开火时触发的弹道擦耳音效。
     * 按实际弹速计算飞抵附近玩家耳边最近点的延迟 tick，确保音效与子弹掠过严格同步。
     */
    public static void triggerSniperFlyby(ServerPlayer shooter, double maxRange, double speedBlocksPerTick) {
        broadcastTaczSniper(shooter, maxRange, speedBlocksPerTick);
    }

    /**
     * 检测弹道线段 {@code [start, end]} 附近（≤ 4 格）的所有非射手玩家，
     * 在弹道距该玩家耳边最近的三维点播放专属超音速裂空+多普勒呼啸 3D 音效。
     */
    public static void playSniperFlybySounds(ServerLevel level, ServerPlayer shooter,
            Vec3 start, Vec3 end, double speedBlocksPerTick) {
        Vec3 seg = end.subtract(start);
        double segLenSqr = seg.lengthSqr();
        if (segLenSqr < 4.0D) {
            return;
        }
        double segLen = Math.sqrt(segLenSqr);
        var holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(NRSounds.SNIPER_FLYBY);

        for (ServerPlayer listener : level.players()) {
            if (listener == shooter || listener.isSpectator()) {
                continue;
            }
            Vec3 earPos = listener.getEyePosition();
            double projT = Mth.clamp(earPos.subtract(start).dot(seg) / segLenSqr, 0.0D, 1.0D);
            double alongDist = projT * segLen;
            if (alongDist < FLYBY_MIN_ALONG_DIST) {
                continue;
            }
            Vec3 closest = start.add(seg.scale(projT));
            double earDist = earPos.distanceTo(closest);
            if (earDist > FLYBY_MAX_EAR_DIST) {
                continue;
            }

            float closeness = 1.0F - (float) (earDist / FLYBY_MAX_EAR_DIST);
            float volume = 0.48F + 0.72F * closeness;
            float pitch = 0.94F + 0.16F * closeness + (level.random.nextFloat() - 0.5F) * 0.08F;
            long seed = level.random.nextLong();

            int delayTicks = speedBlocksPerTick > 0.0D
                    ? Math.max(0, (int) Math.round(alongDist / speedBlocksPerTick))
                    : 0;
            if (delayTicks <= 0) {
                listener.connection.send(new ClientboundSoundPacket(
                        holder, SoundSource.PLAYERS,
                        closest.x, closest.y, closest.z,
                        volume, pitch, seed));
            } else {
                if (DELAYED_FLYBY.size() < 128) {
                    DELAYED_FLYBY.add(new DelayedFlybySound(
                            listener.getUUID(), closest.x, closest.y, closest.z,
                            volume, pitch, seed, delayTicks));
                }
            }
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

    /**
     * 按命中方块材质下发自定义 3D 着弹特效包并播放专属着弹音效（零原版粒子，原版狙击枪与 TaCZ XM-20 共用，不破坏地图方块）。
     */
    public static void spawnSniperBlockImpactFx(ServerLevel level, BlockHitResult blockHit, Vec3 incomingDir) {
        BlockPos pos = blockHit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || isBarrierBlock(level, pos)) {
            return;
        }

        Direction face = blockHit.getDirection();
        Vec3 normal = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
        Vec3 hitPos = blockHit.getLocation();
        Vec3 dir = incomingDir.lengthSqr() > 1.0E-6D ? incomingDir.normalize() : normal.scale(-1.0D);

        ImpactMaterial material = classifyImpactMaterial(state);
        int blockTintRgb = state.getMapColor(level, pos).col;
        long seed = level.random.nextLong();

        // 向同维度 180 格内所有客户端下发自定义 3D 材质着弹特效包（零原版方块/火焰粒子）
        SniperImpactFxS2CPacket fxPacket = new SniperImpactFxS2CPacket(
                hitPos.x, hitPos.y, hitPos.z,
                (byte) face.ordinal(),
                (float) dir.x, (float) dir.y, (float) dir.z,
                (byte) material.ordinal(),
                blockTintRgb,
                seed
        );
        double maxDistSqr = 180.0D * 180.0D;
        for (ServerPlayer viewer : level.players()) {
            if (viewer.distanceToSqr(hitPos) <= maxDistSqr) {
                ServerPlayNetworking.send(viewer, fxPacket);
            }
        }

        float pitchJitter = 0.94F + level.random.nextFloat() * 0.14F;
        switch (material) {
            case GLASS -> playImpactSound(level, hitPos, NRSounds.SNIPER_IMPACT_GLASS, 0.95F, pitchJitter);
            case SNOW -> playImpactSound(level, hitPos, NRSounds.SNIPER_IMPACT_SNOW, 0.92F, pitchJitter);
            case METAL -> playImpactSound(level, hitPos, NRSounds.SNIPER_IMPACT_METAL, 0.96F, pitchJitter);
            case WOOD -> playImpactSound(level, hitPos, NRSounds.SNIPER_IMPACT_WOOD, 0.92F, pitchJitter);
            case GROUND -> playImpactSound(level, hitPos, NRSounds.SNIPER_IMPACT_GROUND, 0.95F, pitchJitter);
            case WALL -> playImpactSound(level, hitPos, NRSounds.SNIPER_IMPACT_WALL, 0.95F, pitchJitter);
        }
    }

    private static void playImpactSound(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.BLOCKS, volume, pitch);
    }

    public static ImpactMaterial classifyImpactMaterial(BlockState state) {
        if (isGlassLike(state)) {
            return ImpactMaterial.GLASS;
        }
        if (isSnowLike(state)) {
            return ImpactMaterial.SNOW;
        }
        if (isMetalLike(state)) {
            return ImpactMaterial.METAL;
        }
        if (isWoodLike(state)) {
            return ImpactMaterial.WOOD;
        }
        if (isGroundLike(state)) {
            return ImpactMaterial.GROUND;
        }
        return ImpactMaterial.WALL;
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

    public static boolean isSnowLike(BlockState state) {
        if (state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW)
                || state.is(BlockTags.SNOW)) {
            return true;
        }
        SoundType st = state.getSoundType();
        if (st == SoundType.SNOW || st == SoundType.POWDER_SNOW) {
            return true;
        }
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return path.contains("snow");
    }

    public static boolean isMetalLike(BlockState state) {
        SoundType st = state.getSoundType();
        if (st == SoundType.METAL || st == SoundType.ANVIL || st == SoundType.COPPER
                || st == SoundType.COPPER_BULB || st == SoundType.COPPER_GRATE
                || st == SoundType.CHAIN || st == SoundType.NETHERITE_BLOCK
                || st == SoundType.HEAVY_CORE || st == SoundType.LANTERN) {
            return true;
        }
        if (state.getBlock() instanceof IronBarsBlock) {
            return true;
        }
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return path.contains("iron") || path.contains("steel") || path.contains("metal")
                || path.contains("copper") || path.contains("gold_block") || path.contains("anvil")
                || path.contains("rail") || path.contains("grate");
    }

    public static boolean isWoodLike(BlockState state) {
        if (state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS) || state.is(BlockTags.WOODEN_SLABS)
                || state.is(BlockTags.WOODEN_STAIRS) || state.is(BlockTags.WOODEN_FENCES)
                || state.is(BlockTags.WOODEN_DOORS) || state.is(BlockTags.WOODEN_TRAPDOORS)) {
            return true;
        }
        SoundType st = state.getSoundType();
        return st == SoundType.WOOD || st == SoundType.CHERRY_WOOD
                || st == SoundType.BAMBOO_WOOD || st == SoundType.NETHER_WOOD
                || st == SoundType.SCAFFOLDING;
    }

    public static boolean isGroundLike(BlockState state) {
        if (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.LEAVES)
                || state.is(BlockTags.WOOL) || state.is(BlockTags.WOOL_CARPETS)) {
            return true;
        }
        SoundType st = state.getSoundType();
        return st == SoundType.GRASS || st == SoundType.GRAVEL || st == SoundType.SAND
                || st == SoundType.MUD || st == SoundType.MOSS || st == SoundType.ROOTED_DIRT
                || st == SoundType.SOUL_SAND || st == SoundType.SOUL_SOIL || st == SoundType.WOOL;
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
