package org.agmas.noellesroles.game.roles.killer.snow_hunter;

import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.DefaultStateSyncGate;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.blackke.BlackkePlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.duomaomao_meimeihide.DuomaomaoMeimeiHidePlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.gunmugunmu.GunmuRoleData;
import org.agmas.noellesroles.game.roles.innocence.salted_fish.SaltedFishPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaEventHandler;
import org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.packet.SnowHunterMinimapScanS2CPacket;
import org.agmas.noellesroles.packet.SnowHunterRadarLockS2CPacket;
import org.agmas.noellesroles.packet.SnowHunterRadarS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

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

    /** 常驻左下角小地图雷达档位（0=25格, 1=50格, 2=75格, 3=100格） */
    public int radarTier = 0;
    /** 本局已解锁的最高雷达档位（缩小后再扩回已解锁档位不消耗金币） */
    public int radarMaxUnlockedTier = 0;
    /** 当前是否已部署无线电雷达实体（同步给雪原猎手本人） */
    public boolean radarDeployed = false;
    /** 本局是否已首次部署过无线电雷达（首次免费，后续再次部署均需花费 25 金币） */
    public boolean radarHasDeployedOnce = false;
    /** 本局无线电雷达遭他人摧毁次数 */
    public int radarDestroyedCount = 0;
    /** 服务端当前存活的无线电雷达实体 UUID（同时最多存在一个） */
    private UUID activeRadarEntityUuid = null;
    /** 当前已部署无线电雷达的世界坐标（同步给雪原猎手本人用于 HUD 实时距离显示） */
    public double deployedRadarX = 0.0D;
    public double deployedRadarY = 0.0D;
    public double deployedRadarZ = 0.0D;
    /** 当前正在执行的雷达扫描周期（ticks：5s=100, 7s=140, 10s=200），切换距离后待本次扫描完成再切换 */
    public int currentScanIntervalTicks = MINIMAP_SCAN_INTERVAL_NEAR;
    /** 服务端定期小地图扫描计数器 */
    private int minimapScanTicker = 0;
    /** 上一 tick 是否处于信号丢失状态（被黑客黑入或超出 150 格，用于边沿清空小地图缓存） */
    private boolean wasSignalLostLastTick = false;

    public static final int RADAR_REDEPLOY_COST = 25;
    /** 无线电雷达最大有效连接距离（超出 150 格即信号丢失 SIGNAL LOST） */
    public static final double RADAR_MAX_SIGNAL_DISTANCE = 150.0D;

    public static final int[] RADAR_RANGES = { 25, 50, 75, 100 };
    public static final int[] RADAR_UPGRADE_COSTS = { 25, 50, 75 };
    /** 距离雷达 ≤ 50 格：每 5 秒扫描一次 */
    public static final int MINIMAP_SCAN_INTERVAL_NEAR = 5 * 20;
    /** 距离雷达 50~100 格：每 7 秒扫描一次 */
    public static final int MINIMAP_SCAN_INTERVAL_MID = 7 * 20;
    /** 距离雷达 100~150 格（及以上）：每 10 秒扫描一次 */
    public static final int MINIMAP_SCAN_INTERVAL_FAR = 10 * 20;
    public static final int MINIMAP_SCAN_INTERVAL_TICKS = MINIMAP_SCAN_INTERVAL_NEAR;
    public static final int RADAR_LOCK_SCAN_INTERVAL_TICKS = 20;

    public static final int SKILL_DURATION = 8 * 20;
    public static final int SKILL_COOLDOWN = 30 * 20;
    public static final int SKILL_COST = 50;

    public static final int CAMOUFLAGE_DELAY_TICKS = 5 * 20;
    public static final int SNIPER_STANCE_SKILL_COOLDOWN = 5 * 20;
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
        radarTier = 0;
        radarMaxUnlockedTier = 0;
        radarDeployed = false;
        radarHasDeployedOnce = false;
        radarDestroyedCount = 0;
        if (player instanceof ServerPlayer sp) {
            discardActiveRadarEntity(sp);
        }
        activeRadarEntityUuid = null;
        deployedRadarX = 0.0D;
        deployedRadarY = 0.0D;
        deployedRadarZ = 0.0D;
        currentScanIntervalTicks = MINIMAP_SCAN_INTERVAL_NEAR;
        minimapScanTicker = 0;
        wasSignalLostLastTick = false;
        removeProneSpeedModifier();
        if (wasStance && player.getPose() == Pose.SWIMMING && !player.isInWater()) {
            player.setPose(Pose.STANDING);
        }
        sync();
        syncGate.clear();
        if (player instanceof ServerPlayer sp) {
            ServerPlayNetworking.send(sp, SnowHunterRadarLockS2CPacket.clearPacket());
            ServerPlayNetworking.send(sp, SnowHunterMinimapScanS2CPacket.clearPacket());
            if (wasActive) {
                broadcastRadarStopIfNoneActive(sp);
            }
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

    public int getRadarRange() {
        return RADAR_RANGES[Mth.clamp(radarTier, 0, RADAR_RANGES.length - 1)];
    }

    public int getMaxUnlockedRadarRange() {
        return RADAR_RANGES[Mth.clamp(radarMaxUnlockedTier, 0, RADAR_RANGES.length - 1)];
    }

    public boolean canExpandRadar() {
        return radarTier < RADAR_RANGES.length - 1;
    }

    public boolean canShrinkRadar() {
        return radarTier > 0;
    }

    public boolean isRadarDeployed() {
        return radarDeployed;
    }

    /** 根据与已部署雷达实体的距离计算下一次扫描周期（ticks）：≤50格=5s，50~100格=7s，>100格=10s。 */
    public static int computeScanIntervalTicksForDistance(double distanceBlocks) {
        if (distanceBlocks <= 50.0D) {
            return MINIMAP_SCAN_INTERVAL_NEAR;
        }
        if (distanceBlocks <= 100.0D) {
            return MINIMAP_SCAN_INTERVAL_MID;
        }
        return MINIMAP_SCAN_INTERVAL_FAR;
    }

    /** 计算玩家当前距离已部署雷达实体的直线格数（未部署返回 -1）。 */
    public double getDistanceToDeployedRadar(Player observer) {
        if (!radarDeployed || observer == null) {
            return -1.0D;
        }
        double dx = observer.getX() - deployedRadarX;
        double dy = observer.getY() - deployedRadarY;
        double dz = observer.getZ() - deployedRadarZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** 判断玩家当前是否超出已部署无线电雷达的 150 格信号覆盖范围。 */
    public boolean isRadarOutOfRange(Player observer) {
        if (!radarDeployed || observer == null) {
            return false;
        }
        return getDistanceToDeployedRadar(observer) > RADAR_MAX_SIGNAL_DISTANCE;
    }

    /** 判断玩家当前是否处于雷达信号丢失状态（被黑客黑入或距雷达超出 150 格）。 */
    public boolean isRadarSignalLost(Player observer) {
        if (!radarDeployed || observer == null) {
            return false;
        }
        return BlackkePlayerComponent.isHacked(observer) || isRadarOutOfRange(observer);
    }

    /**
     * 计算当前雷达信号等级（用于 Wi-Fi 图标显示）：
     * 3 = 满格（≤50格 / 5s），2 = 中格（50~100格 / 7s），1 = 弱格（100~150格 / 10s），0 = 信号丢失（>150格或被黑入）。
     */
    public int getRadarSignalLevel(Player observer) {
        if (!radarDeployed || observer == null || BlackkePlayerComponent.isHacked(observer)) {
            return 0;
        }
        double dist = getDistanceToDeployedRadar(observer);
        if (dist < 0.0D || dist > RADAR_MAX_SIGNAL_DISTANCE) {
            return 0;
        }
        if (dist <= 50.0D) {
            return 3;
        }
        if (dist <= 100.0D) {
            return 2;
        }
        return 1;
    }

    /** 计算部署无线电雷达所需价格：首次部署免费（0 金币），后续再次部署均需 25 金币。 */
    public int getDeployRadarPrice() {
        return radarHasDeployedOnce ? RADAR_REDEPLOY_COST : 0;
    }

    private RadioRadarEntity findActiveRadarEntity(ServerPlayer sp) {
        if (activeRadarEntityUuid == null) {
            return null;
        }
        Entity e = sp.serverLevel().getEntity(activeRadarEntityUuid);
        if (e instanceof RadioRadarEntity radar && !radar.isRemoved()) {
            return radar;
        }
        return null;
    }

    private void discardActiveRadarEntity(ServerPlayer sp) {
        RadioRadarEntity existing = findActiveRadarEntity(sp);
        if (existing != null) {
            existing.discard();
        }
        // 兜底清理同主人的残留实体（保证同时最多存在一个）
        for (Entity e : sp.serverLevel().getAllEntities()) {
            if (e instanceof RadioRadarEntity radar && !radar.isRemoved()
                    && radar.getOwnerUuid().map(sp.getUUID()::equals).orElse(false)) {
                radar.discard();
            }
        }
        activeRadarEntityUuid = null;
    }

    /**
     * 检查玩家当前位置上方是否存在遮挡的实心方块：
     * 使用 {@link BlockState#isRedstoneConductor} 判定实心完整方块；
     * 树叶、萤石、玻璃、海晶灯、屏障等非实心方块不视为遮挡。
     */
    public static boolean hasClearSkyForRadar(Player player) {
        if (player == null || player.level() == null) {
            return false;
        }
        Level level = player.level();
        BlockPos feet = player.blockPosition();
        int maxY = level.getMaxBuildHeight();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = feet.getY() + 1; y < maxY; y++) {
            cursor.set(feet.getX(), y, feet.getZ());
            BlockState state = level.getBlockState(cursor);
            if (state.isAir()) {
                continue;
            }
            if (state.is(BlockTags.LEAVES)
                    || state.is(Blocks.GLOWSTONE)
                    || state.is(Blocks.SEA_LANTERN)
                    || state.is(Blocks.BARRIER)
                    || state.is(Blocks.LIGHT)) {
                continue;
            }
            if (state.isRedstoneConductor(level, cursor)) {
                return false;
            }
        }
        return true;
    }

    /** 在雪原猎手脚下部署无线电雷达实体（同时最多存在一个；头顶不能有遮挡的实心方块）。 */
    public boolean deployRadar(ServerPlayer sp) {
        if (!hasClearSkyForRadar(sp)) {
            return false;
        }
        RadioRadarEntity existing = findActiveRadarEntity(sp);
        if (existing != null) {
            if (!radarDeployed) {
                radarDeployed = true;
                sync();
            }
            return false;
        }
        // 兜底检查是否已有同主人雷达
        for (Entity e : sp.serverLevel().getAllEntities()) {
            if (e instanceof RadioRadarEntity radar && !radar.isRemoved()
                    && radar.getOwnerUuid().map(sp.getUUID()::equals).orElse(false)) {
                activeRadarEntityUuid = radar.getUUID();
                radarDeployed = true;
                sync();
                return false;
            }
        }

        RadioRadarEntity radar = new RadioRadarEntity(ModEntities.RADIO_RADAR, sp.serverLevel());
        radar.setPos(sp.getX(), sp.getY(), sp.getZ());
        radar.setYRot(sp.getYRot());
        radar.setOwner(sp.getUUID());
        sp.serverLevel().addFreshEntity(radar);

        activeRadarEntityUuid = radar.getUUID();
        deployedRadarX = radar.getX();
        deployedRadarY = radar.getY();
        deployedRadarZ = radar.getZ();
        radarDeployed = true;
        radarHasDeployedOnce = true;
        currentScanIntervalTicks = MINIMAP_SCAN_INTERVAL_NEAR;
        minimapScanTicker = 0;
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.55F, 1.45F);
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.7F, 1.2F);
        sync();
        return true;
    }

    /** 雪原猎手主动拆毁当前雷达（0 金币，不计入遭摧毁次数）。 */
    public boolean demolishRadar(ServerPlayer sp) {
        RadioRadarEntity existing = findActiveRadarEntity(sp);
        if (existing == null) {
            for (Entity e : sp.serverLevel().getAllEntities()) {
                if (e instanceof RadioRadarEntity radar && !radar.isRemoved()
                        && radar.getOwnerUuid().map(sp.getUUID()::equals).orElse(false)) {
                    existing = radar;
                    break;
                }
            }
        }
        if (existing == null) {
            if (radarDeployed) {
                radarDeployed = false;
                activeRadarEntityUuid = null;
                sync();
            }
            return false;
        }
        existing.demolishByOwner();
        activeRadarEntityUuid = null;
        radarDeployed = false;
        minimapScanTicker = 0;
        ServerPlayNetworking.send(sp, SnowHunterMinimapScanS2CPacket.clearPacket());
        if (skillActiveTicks > 0 || radarActive) {
            skillActiveTicks = 0;
            radarActive = false;
            skillCooldownTicks = SKILL_COOLDOWN;
            ServerPlayNetworking.send(sp, SnowHunterRadarLockS2CPacket.clearPacket());
            broadcastRadarStopIfNoneActive(sp);
            sp.playNotifySound(SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.75F, 0.95F);
        }
        sync();
        return true;
    }

    /** 无线电雷达被他人摧毁时回调。 */
    public void onRadarEntityDestroyed(ServerPlayer sp, UUID radarUuid, boolean byAttack) {
        if (activeRadarEntityUuid != null && radarUuid != null && !activeRadarEntityUuid.equals(radarUuid)) {
            return;
        }
        activeRadarEntityUuid = null;
        radarDeployed = false;
        minimapScanTicker = 0;
        boolean wasLockActive = skillActiveTicks > 0 || radarActive;
        if (wasLockActive) {
            skillActiveTicks = 0;
            radarActive = false;
            skillCooldownTicks = SKILL_COOLDOWN;
            ServerPlayNetworking.send(sp, SnowHunterRadarLockS2CPacket.clearPacket());
            broadcastRadarStopIfNoneActive(sp);
        }
        if (byAttack) {
            radarDestroyedCount++;
            sp.playNotifySound(SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9F, 0.85F);
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.snow_hunter.radar_destroyed_cost",
                            RADAR_REDEPLOY_COST).withStyle(ChatFormatting.RED),
                    true);
        }
        ServerPlayNetworking.send(sp, SnowHunterMinimapScanS2CPacket.clearPacket());
        sync();
    }

    /**
     * 计算下一次「扩大雷达扫描范围」所需价格：
     * - 正常升级依次为 25 -> 50 -> 75；
     * - 若已升至更高档（含升满后缩小），再升回已解锁档位时价格为 0。
     */
    public int getNextExpandPrice() {
        if (radarTier >= RADAR_RANGES.length - 1) {
            return 0;
        }
        if (radarTier < radarMaxUnlockedTier) {
            return 0;
        }
        return RADAR_UPGRADE_COSTS[Mth.clamp(radarTier, 0, RADAR_UPGRADE_COSTS.length - 1)];
    }

    public boolean expandRadar(ServerPlayer sp) {
        if (!canExpandRadar()) {
            return false;
        }
        radarTier++;
        if (radarTier > radarMaxUnlockedTier) {
            radarMaxUnlockedTier = radarTier;
        }
        // 不立即刷新扫描、不重置 5 秒计时器，等待下一次正常扫描周期生效
        sync();
        return true;
    }

    public boolean shrinkRadar(ServerPlayer sp) {
        if (!canShrinkRadar()) {
            return false;
        }
        radarTier--;
        // 不立即刷新扫描、不重置 5 秒计时器，等待下一次正常扫描周期生效
        sync();
        return true;
    }

    /** 判断目标是否具有静步效果（如特工开启潜行技能、静步、静默潜行、脚步消失等），雷达波无法扫描此类目标 */
    public static boolean hasSilentStepEffect(Player target) {
        if (target == null) {
            return false;
        }
        if (target.hasEffect(ModEffects.JINGBU)
                || target.hasEffect(ModEffects.JINGMOQIANXING)
                || target.hasEffect(ModEffects.FOOTSTEP_VANISH)) {
            return true;
        }
        var tegong = ModComponents.TEGONG.maybeGet(target).orElse(null);
        return tegong != null && tegong.skillActive;
    }

    /**
     * 判断目标玩家是否处于「原本杀手直觉无法透视」的职业或状态（小透明、秉烛人、装死咸鱼/亡语杀手、
     * 伪装中的躲藏专家、未现身木乃伊、黑白熊形态、怀旧者里世界、滚木隐身/面罩、特工反透视、8格内鬼祟、
     * 雇佣兵、滑头鬼、赌徒、坠木、皮革嘎的、鹈鹕肚内等）。
     * 常驻小地图雷达与「雷达锁定」技能均无法探测此类目标。
     */
    public static boolean isUndetectableByRadar(ServerPlayer observer, ServerPlayer target,
            SREGameWorldComponent gameWorld) {
        if (target == null) {
            return true;
        }
        if (PelicanManager.isStashed(target)) {
            return true;
        }
        if (gameWorld != null) {
            // 常驻反杀手直觉职业：小透明、秉烛人、雇佣兵、滑头鬼、赌徒、坠木、皮革嘎的
            if (gameWorld.isRole(target, ModRoles.GHOST)
                    || gameWorld.isRole(target, ModRoles.CANDLE_BEARER)
                    || gameWorld.isRole(target, ModRoles.MERCENARY)
                    || gameWorld.isRole(target, ModRoles.PRANKSTER)
                    || gameWorld.isRole(target, ModRoles.GAMBLER)
                    || gameWorld.isRole(target, ModRoles.ZHUIMU)
                    || gameWorld.isRole(target, ModRoles.PIGE)) {
                return true;
            }
            // 未现身的木乃伊
            if (gameWorld.isRole(target, ModRoles.MUNAIYI_DESERT)) {
                var mummy = MunaiyiDesertPlayerComponent.KEY.maybeGet(target).orElse(null);
                if (mummy != null && !mummy.isRevealed()) {
                    return true;
                }
            }
            // 黑白熊形态
            if (gameWorld.isRole(target, ModRoles.MONOKUMA)
                    && MonokumaEventHandler.isMonokumaBearForm(target)) {
                return true;
            }
            // 怀旧者里世界
            if (gameWorld.isRole(target, ModRoles.NOSTALGIST)
                    && target.hasEffect(ModEffects.NOSTALGIST_BACKWORLD)) {
                return true;
            }
            // 咸鱼隐身兜底
            if (gameWorld.isRole(target, ModRoles.SALTED_FISH) && target.isInvisible()) {
                return true;
            }
        }
        // 装死中的咸鱼
        var saltedFish = SaltedFishPlayerComponent.KEY.maybeGet(target).orElse(null);
        if (saltedFish != null && saltedFish.isActive()) {
            return true;
        }
        // 装死中的亡语杀手（以及共用装死组件的角色）
        var insaneKiller = InsaneKillerPlayerComponent.KEY.maybeGet(target).orElse(null);
        if (insaneKiller != null && (insaneKiller.isActive || insaneKiller.inNearDeath())) {
            return true;
        }
        // 伪装中的躲藏专家（躲藏大师）
        var hideMaster = DuomaomaoMeimeiHidePlayerComponent.KEY.maybeGet(target).orElse(null);
        if (hideMaster != null && hideMaster.isHiding()) {
            return true;
        }
        // 滚木隐身/面罩防透视形态
        if (GunmuRoleData.form(target) != GunmuRoleData.NORMAL) {
            return true;
        }
        // 特工技能反透视
        var tegong = ModComponents.TEGONG.maybeGet(target).orElse(null);
        if (tegong != null && tegong.skillActive) {
            return true;
        }
        // 鬼祟修饰符：8 格范围内反杀手直觉
        if (observer != null) {
            try {
                WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(target.level());
                if (modifiers != null
                        && modifiers.isModifier(target.getUUID(), TraitorAndModifiers.SNEAKY)
                        && observer.distanceToSqr(target) <= 64.0D) {
                    return true;
                }
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    public void sendMinimapScan(ServerPlayer sp, int nextIntervalTicks) {
        if (!radarDeployed || isRadarSignalLost(sp)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        int range = getRadarRange();
        double rangeSq = (double) range * (double) range;
        double maxVertical = Math.max(24.0, (double) range);
        double ox = sp.getX();
        double oy = sp.getY();
        double oz = sp.getZ();

        List<SnowHunterMinimapScanS2CPacket.Blip> blips = new ArrayList<>();
        for (ServerPlayer other : sp.serverLevel().players()) {
            if (other == sp || !GameUtils.isPlayerAliveAndSurvival(other)) {
                continue;
            }
            if (hasSilentStepEffect(other) || isUndetectableByRadar(sp, other, gameWorld)) {
                continue;
            }
            double dx = other.getX() - ox;
            double dz = other.getZ() - oz;
            double dy = other.getY() - oy;
            if (dx * dx + dz * dz <= rangeSq && Math.abs(dy) <= maxVertical) {
                byte colorCode = SnowHunterMinimapScanS2CPacket.COLOR_OTHER_GREEN;
                var targetRole = gameWorld != null ? gameWorld.getRole(other) : null;
                if (targetRole != null) {
                    if (targetRole.canUseKiller()) {
                        colorCode = SnowHunterMinimapScanS2CPacket.COLOR_KILLER_RED;
                    } else if (targetRole.isNeutralForKiller()) {
                        colorCode = SnowHunterMinimapScanS2CPacket.COLOR_NEUTRAL_KILLER_PURPLE;
                    }
                }
                blips.add(new SnowHunterMinimapScanS2CPacket.Blip(other.getX(), other.getY(), other.getZ(), colorCode));
            }
        }
        ServerPlayNetworking.send(sp, new SnowHunterMinimapScanS2CPacket(range, nextIntervalTicks, ox, oy, oz, blips));
        RadioRadarEntity radar = findActiveRadarEntity(sp);
        if (radar != null) {
            radar.emitScanBeep();
        }
    }

    public void sendRadarLockSnapshot(ServerPlayer sp, int pulseIndex) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        List<SnowHunterRadarLockS2CPacket.TargetSnapshot> snapshots = new ArrayList<>();
        for (ServerPlayer other : sp.serverLevel().players()) {
            if (other == sp || !GameUtils.isPlayerAliveAndSurvival(other)) {
                continue;
            }
            if (isUndetectableByRadar(sp, other, gameWorld)) {
                continue;
            }
            byte poseCode = 0;
            Pose pose = other.getPose();
            if (pose == Pose.SWIMMING || pose == Pose.FALL_FLYING || pose == Pose.SLEEPING) {
                poseCode = 2;
            } else if (pose == Pose.CROUCHING || other.isShiftKeyDown()) {
                poseCode = 1;
            }
            byte colorCode = SnowHunterRadarLockS2CPacket.COLOR_OTHER_GREEN;
            var targetRole = gameWorld != null ? gameWorld.getRole(other) : null;
            if (targetRole != null) {
                if (targetRole.canUseKiller()) {
                    colorCode = SnowHunterRadarLockS2CPacket.COLOR_KILLER_RED;
                } else if (targetRole.isNeutralForKiller()) {
                    colorCode = SnowHunterRadarLockS2CPacket.COLOR_NEUTRAL_KILLER_PURPLE;
                }
            }
            snapshots.add(new SnowHunterRadarLockS2CPacket.TargetSnapshot(
                    other.getX(),
                    other.getY(),
                    other.getZ(),
                    other.yBodyRot,
                    poseCode,
                    colorCode));
        }
        ServerPlayNetworking.send(sp, new SnowHunterRadarLockS2CPacket(pulseIndex, snapshots));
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
        // 同时向雪原猎手本人立即发出第 1 次「雷达锁定」金黄色静止轮廓快照（共 8 次，每 1 秒刷新一次）
        if (player instanceof ServerPlayer sp) {
            sendRadarLockSnapshot(sp, 1);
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
            tag.putInt("radarTier", radarTier);
            tag.putInt("radarMaxUnlockedTier", radarMaxUnlockedTier);
            tag.putBoolean("radarDeployed", radarDeployed);
            tag.putBoolean("radarHasDeployedOnce", radarHasDeployedOnce);
            tag.putInt("radarDestroyedCount", radarDestroyedCount);
            tag.putDouble("deployedRadarX", deployedRadarX);
            tag.putDouble("deployedRadarY", deployedRadarY);
            tag.putDouble("deployedRadarZ", deployedRadarZ);
            tag.putInt("currentScanIntervalTicks", currentScanIntervalTicks);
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
            if (radarDeployed || radarHasDeployedOnce || activeRadarEntityUuid != null) {
                discardActiveRadarEntity(sp);
                radarDeployed = false;
                radarHasDeployedOnce = false;
                radarDestroyedCount = 0;
                ServerPlayNetworking.send(sp, SnowHunterMinimapScanS2CPacket.clearPacket());
                sync();
            }
            if (skillActiveTicks > 0 || radarActive) {
                skillActiveTicks = 0;
                radarActive = false;
                sync();
                ServerPlayNetworking.send(sp, SnowHunterRadarLockS2CPacket.clearPacket());
                broadcastRadarStopIfNoneActive(sp);
            }
            minimapScanTicker = 0;
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || !gameWorld.isRole(sp, ModRoles.SNOW_HUNTER)) {
            if (sniperStance || camouflaged) {
                exitSniperStance(sp, false, false);
            }
            if (radarDeployed || activeRadarEntityUuid != null) {
                discardActiveRadarEntity(sp);
                radarDeployed = false;
                ServerPlayNetworking.send(sp, SnowHunterMinimapScanS2CPacket.clearPacket());
                sync();
            }
            if (skillActiveTicks > 0 || radarActive) {
                skillActiveTicks = 0;
                radarActive = false;
                sync();
                ServerPlayNetworking.send(sp, SnowHunterRadarLockS2CPacket.clearPacket());
                broadcastRadarStopIfNoneActive(sp);
            }
            minimapScanTicker = 0;
            return;
        }

        // 校验已部署的无线电雷达实体是否依然存活（防止被指令/意外移除后状态失步）
        RadioRadarEntity activeRadar = radarDeployed ? findActiveRadarEntity(sp) : null;
        if (radarDeployed && activeRadar == null) {
            radarDeployed = false;
            activeRadarEntityUuid = null;
            minimapScanTicker = 0;
            currentScanIntervalTicks = MINIMAP_SCAN_INTERVAL_NEAR;
            ServerPlayNetworking.send(sp, SnowHunterMinimapScanS2CPacket.clearPacket());
            if (skillActiveTicks > 0 || radarActive) {
                skillActiveTicks = 0;
                radarActive = false;
                skillCooldownTicks = SKILL_COOLDOWN;
                ServerPlayNetworking.send(sp, SnowHunterRadarLockS2CPacket.clearPacket());
                broadcastRadarStopIfNoneActive(sp);
                sp.playNotifySound(SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.85F, 0.9F);
                sp.displayClientMessage(
                        Component.translatable("message.noellesroles.snow_hunter.radar_lock_interrupted_removed")
                                .withStyle(ChatFormatting.RED),
                        true);
            }
            sync();
        } else if (activeRadar != null) {
            double rx = activeRadar.getX();
            double ry = activeRadar.getY();
            double rz = activeRadar.getZ();
            if (Math.abs(rx - deployedRadarX) > 0.05D
                    || Math.abs(ry - deployedRadarY) > 0.05D
                    || Math.abs(rz - deployedRadarZ) > 0.05D) {
                deployedRadarX = rx;
                deployedRadarY = ry;
                deployedRadarZ = rz;
                sync();
            }
        }

        // 未部署雷达、被黑客黑入或距雷达超出 150 格期间：停止扫描并强制中断正在进行的雷达锁定技能
        boolean hacked = BlackkePlayerComponent.isHacked(sp);
        boolean outOfRange = radarDeployed && isRadarOutOfRange(sp);
        boolean signalLost = hacked || outOfRange;
        if (!radarDeployed) {
            minimapScanTicker = 0;
            if (skillActiveTicks > 0 || radarActive) {
                skillActiveTicks = 0;
                radarActive = false;
                skillCooldownTicks = SKILL_COOLDOWN;
                ServerPlayNetworking.send(sp, SnowHunterRadarLockS2CPacket.clearPacket());
                broadcastRadarStopIfNoneActive(sp);
                sp.playNotifySound(SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.85F, 0.9F);
                sp.displayClientMessage(
                        Component.translatable("message.noellesroles.snow_hunter.radar_lock_interrupted_removed")
                                .withStyle(ChatFormatting.RED),
                        true);
                sync();
            }
        } else if (signalLost) {
            if (!wasSignalLostLastTick) {
                ServerPlayNetworking.send(sp, SnowHunterMinimapScanS2CPacket.clearPacket());
            }
            if (skillActiveTicks > 0 || radarActive) {
                skillActiveTicks = 0;
                radarActive = false;
                skillCooldownTicks = SKILL_COOLDOWN;
                ServerPlayNetworking.send(sp, SnowHunterRadarLockS2CPacket.clearPacket());
                broadcastRadarStopIfNoneActive(sp);
                sp.playNotifySound(SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9F, 0.82F);
                sp.displayClientMessage(
                        Component.translatable(hacked
                                        ? "message.noellesroles.snow_hunter.radar_lock_interrupted_hack"
                                        : "message.noellesroles.snow_hunter.radar_lock_interrupted_range")
                                .withStyle(ChatFormatting.RED),
                        true);
                sync();
            }
            minimapScanTicker = 0;
        } else {
            // 常驻左下角小地图雷达：按与雷达的距离分档周期（≤50格=5s, 50~100格=7s, 100~150格=10s）
            // 仅在本次扫描完成后才按最新距离采用下一次扫描周期，中途切换距离不打断当前周期
            if (minimapScanTicker <= 0) {
                double dist = getDistanceToDeployedRadar(sp);
                int nextInterval = computeScanIntervalTicksForDistance(dist < 0.0D ? 0.0D : dist);
                boolean intervalChanged = currentScanIntervalTicks != nextInterval;
                currentScanIntervalTicks = nextInterval;
                sendMinimapScan(sp, nextInterval);
                minimapScanTicker = nextInterval;
                if (intervalChanged) {
                    sync();
                }
            }
            minimapScanTicker--;
        }
        wasSignalLostLastTick = signalLost;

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
            if (skillActiveTicks > 0 && skillActiveTicks % RADAR_LOCK_SCAN_INTERVAL_TICKS == 0) {
                // 第 2 ~ 8 次每秒扫描脉冲（第 1 次已在激活瞬间发送，共 8 次）
                int pulseIndex = 1 + (SKILL_DURATION - skillActiveTicks) / RADAR_LOCK_SCAN_INTERVAL_TICKS;
                sendRadarLockSnapshot(sp, pulseIndex);
            }
            if (skillActiveTicks <= 0) {
                skillCooldownTicks = SKILL_COOLDOWN;
                ServerPlayNetworking.send(sp, SnowHunterRadarLockS2CPacket.clearPacket());
                sync();
            }
        } else if (radarActive) {
            radarActive = false;
            ServerPlayNetworking.send(sp, SnowHunterRadarLockS2CPacket.clearPacket());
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
        tag.putInt("radarTier", radarTier);
        tag.putInt("radarMaxUnlockedTier", radarMaxUnlockedTier);
        tag.putBoolean("radarDeployed", radarDeployed);
        tag.putBoolean("radarHasDeployedOnce", radarHasDeployedOnce);
        tag.putInt("radarDestroyedCount", radarDestroyedCount);
        tag.putDouble("deployedRadarX", deployedRadarX);
        tag.putDouble("deployedRadarY", deployedRadarY);
        tag.putDouble("deployedRadarZ", deployedRadarZ);
        tag.putInt("currentScanIntervalTicks", currentScanIntervalTicks);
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
        if (tag.contains("radarTier")) {
            radarTier = Mth.clamp(tag.getInt("radarTier"), 0, RADAR_RANGES.length - 1);
        }
        if (tag.contains("radarMaxUnlockedTier")) {
            radarMaxUnlockedTier = Mth.clamp(tag.getInt("radarMaxUnlockedTier"), radarTier, RADAR_RANGES.length - 1);
        }
        if (tag.contains("radarDeployed")) {
            radarDeployed = tag.getBoolean("radarDeployed");
        }
        if (tag.contains("radarHasDeployedOnce")) {
            radarHasDeployedOnce = tag.getBoolean("radarHasDeployedOnce");
        }
        if (tag.contains("radarDestroyedCount")) {
            radarDestroyedCount = Math.max(0, tag.getInt("radarDestroyedCount"));
        }
        if (tag.contains("deployedRadarX")) {
            deployedRadarX = tag.getDouble("deployedRadarX");
            deployedRadarY = tag.getDouble("deployedRadarY");
            deployedRadarZ = tag.getDouble("deployedRadarZ");
        }
        if (tag.contains("currentScanIntervalTicks")) {
            int iv = tag.getInt("currentScanIntervalTicks");
            currentScanIntervalTicks = iv > 0 ? iv : MINIMAP_SCAN_INTERVAL_NEAR;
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
