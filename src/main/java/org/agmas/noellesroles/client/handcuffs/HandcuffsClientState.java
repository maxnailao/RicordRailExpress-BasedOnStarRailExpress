package org.agmas.noellesroles.client.handcuffs;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.ConvictHandcuffsItem;
import org.agmas.noellesroles.content.item.HandCuffsItem;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 客户端手铐演出状态机：
 * <ul>
 *   <li>跟踪场上每位玩家的被铐状态、前/后铐模式、上铐瞬间锁紧动画（0.40s）与解铐弹开退场动画（0.45s）。</li>
 *   <li>实时计算挣扎强度、拉扯脉冲、铁链微抖相位与第一人称相机微抖，并在触发受限按键（攻/用/跳）时反馈链条拉扯与金属哗啦声。</li>
 *   <li>同时提供耐久挣脱进度（0~1）与提示闪光计时供 HUD 渲染。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class HandcuffsClientState {
    public static final int LOCK_ANIM_DURATION_TICKS = 8;
    public static final int UNLOCK_ANIM_DURATION_TICKS = 9;
    public static final int RELEASE_BANNER_TICKS = 36;

    private static final Map<UUID, PlayerCuffVisual> STATES = new HashMap<>();
    private static boolean registered = false;

    /** 本地玩家尝试按下被禁用按键时的节流冷却（毫秒） */
    private static long lastRestrainedClickMs = 0L;
    /** 本地玩家解铐成功后的 HUD 提示倒计时（tick） */
    private static int localReleaseBannerTicks = 0;
    private static boolean localReleasedByBreak = false;

    private HandcuffsClientState() {}

    public static void register() {
        if (registered) return;
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(HandcuffsClientState::onClientTick);
    }

    public static void clear() {
        STATES.clear();
        localReleaseBannerTicks = 0;
        localReleasedByBreak = false;
    }

    /**
     * 当本地玩家在被铐状态下尝试攻击/右键/跳跃时由 {@code HandCuffsKeyBindingMixin} 触发：
     * 产生即时的链条拉扯脉冲、镜头微震与清脆金属哗啦声。
     */
    public static void onRestrainedActionAttempt() {
        long now = System.currentTimeMillis();
        if (now - lastRestrainedClickMs < 260L) return;
        lastRestrainedClickMs = now;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return;
        if (!HandCuffsItem.hasHandCuff(mc.player)) return;

        PlayerCuffVisual state = STATES.computeIfAbsent(mc.player.getUUID(), id -> new PlayerCuffVisual());
        state.strugglePulse = 1.0F;
        state.cameraJolt = 1.0F;
        state.restrainedHintFlashTicks = 18;

        // 本地立即反馈：铁链拉紧哗啦声 + 轻微棘轮咔哒
        boolean convict = ConvictHandcuffsItem.hasConvictHandCuff(mc.player);
        mc.level.playLocalSound(
                mc.player.getX(), mc.player.getY() + 1.0, mc.player.getZ(),
                SoundEvents.CHAIN_HIT, SoundSource.PLAYERS,
                0.55F, convict ? 0.85F : (1.18F + mc.player.getRandom().nextFloat() * 0.16F), false);
        mc.level.playLocalSound(
                mc.player.getX(), mc.player.getY() + 1.0, mc.player.getZ(),
                SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.PLAYERS,
                0.35F, convict ? 0.72F : 1.55F, false);
    }

    public static PlayerCuffVisual get(Player player) {
        if (player == null) return null;
        return STATES.get(player.getUUID());
    }

    public static int getLocalReleaseBannerTicks() {
        return localReleaseBannerTicks;
    }

    public static boolean isLocalReleasedByBreak() {
        return localReleasedByBreak;
    }

    private static void onClientTick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            if (!STATES.isEmpty()) clear();
            return;
        }
        if (localReleaseBannerTicks > 0) {
            localReleaseBannerTicks--;
        }

        // 遍历当前世界内所有玩家更新演出状态
        for (Player player : mc.level.players()) {
            boolean cuffedNow = HandCuffsItem.hasHandCuff(player);
            PlayerCuffVisual state = STATES.get(player.getUUID());
            if (!cuffedNow && state == null) continue;

            if (state == null) {
                state = new PlayerCuffVisual();
                STATES.put(player.getUUID(), state);
            }

            state.prevLockTicks = state.lockTicks;
            state.prevUnlockTicks = state.unlockTicks;
            state.prevStruggleIntensity = state.struggleIntensity;
            state.prevStrugglePulse = state.strugglePulse;
            state.prevCameraJolt = state.cameraJolt;
            state.prevChainPhase = state.chainPhase;
            state.prevSmoothProgress = state.smoothProgress;
            state.lastSeenGameTime = mc.level.getGameTime();

            if (state.restrainedHintFlashTicks > 0) {
                state.restrainedHintFlashTicks--;
            }

            boolean isLocal = player == mc.player;

            if (cuffedNow) {
                ItemStack cuffStack = HandCuffsItem.getHandCuffItemStack(player);
                boolean front = HandCuffsItem.isCuffedFromFront(player);
                boolean convict = ConvictHandcuffsItem.hasConvictHandCuff(player);
                int maxDamage = Math.max(1, cuffStack.getMaxDamage());
                int damage = cuffStack.getDamageValue();

                // 状态跳变：刚被铐上！触发锁紧卡扣演出 + 金属咔哒音效
                if (!state.wasCuffed) {
                    state.wasCuffed = true;
                    state.lockTicks = LOCK_ANIM_DURATION_TICKS;
                    state.prevLockTicks = LOCK_ANIM_DURATION_TICKS;
                    state.unlockTicks = 0;
                    state.prevUnlockTicks = 0;
                    state.strugglePulse = 0.85F;
                    state.cameraJolt = isLocal ? 1.15F : 0.0F;
                    state.lastDamage = damage;
                    state.lastMaxDamage = maxDamage;
                    state.smoothProgress = convict ? 0.0F : Mth.clamp(damage / (float) maxDamage, 0.0F, 1.0F);
                    state.prevSmoothProgress = state.smoothProgress;
                    state.frontCuffed = front;
                    state.convictCuffed = convict;
                    state.sneakHoldTicks = 0;

                    if (isLocal) {
                        localReleaseBannerTicks = 0;
                    }
                    spawnMetalSparks(mc, player, 5);
                } else {
                    state.frontCuffed = front;
                    state.convictCuffed = convict;
                    if (state.lockTicks > 0) {
                        state.lockTicks--;
                    }
                    // 检测耐久度推进（挣脱拉扯一格！）
                    if (!convict && damage > state.lastDamage) {
                        state.strugglePulse = 1.0F;
                        state.cameraJolt = isLocal ? 0.95F : 0.0F;
                        state.sneakHoldTicks = 0;
                        spawnMetalSparks(mc, player, 4);
                    }
                    state.lastDamage = damage;
                    state.lastMaxDamage = maxDamage;
                }

                // 潜行挣扎判定（Shift 长按）：不再持续高频乱甩，而是与每秒一次的金属挣扎音效同步，
                // 每间隔 20 tick（1 秒）触发一次干脆短促的拉扯震动脉冲（约 0.25s 后回稳）。
                boolean sneaking = player.isShiftKeyDown() && !player.isSpectator();
                state.struggleIntensity = Mth.lerp(sneaking ? 0.25F : 0.20F,
                        state.struggleIntensity, sneaking ? 1.0F : 0.0F);
                // 脉冲快速衰减（约 5 tick = 0.25s 完整完成“震一下 -> 回稳”）
                state.strugglePulse = Math.max(0.0F, state.strugglePulse - 0.20F);
                state.cameraJolt = Math.max(0.0F, state.cameraJolt - 0.22F);

                if (sneaking) {
                    state.sneakHoldTicks++;
                    // 对重刑犯不可破坏手铐或服务端耐久尚未跳变的间隔点，按 20 tick 节奏定时“震一下”
                    if (state.sneakHoldTicks == 4 || (state.sneakHoldTicks > 4 && (state.sneakHoldTicks - 4) % 20 == 0)) {
                        if (state.strugglePulse < 0.35F) {
                            state.strugglePulse = 0.85F;
                            if (isLocal) {
                                state.cameraJolt = Math.max(state.cameraJolt, 0.72F);
                                if (convict) {
                                    mc.level.playLocalSound(player.getX(), player.getY() + 1.0, player.getZ(),
                                            SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 0.50F, 0.82F, false);
                                }
                            }
                            spawnMetalSparks(mc, player, 3);
                        }
                    }
                } else {
                    state.sneakHoldTicks = 0;
                }

                // 连续进度插值（结合已扣耐久 + 当前长按蓄力进度，进度条如丝般顺滑）
                float baseRatio = convict ? 0.0F : Mth.clamp(damage / (float) maxDamage, 0.0F, 1.0F);
                float subStep = (!convict && sneaking)
                        ? Mth.clamp((state.sneakHoldTicks % 20) / 20.0F, 0.0F, 0.92F) / maxDamage
                        : 0.0F;
                float targetProgress = Mth.clamp(baseRatio + subStep, 0.0F, 1.0F);
                state.smoothProgress = Mth.lerp(0.32F, state.smoothProgress, targetProgress);

                // 铁链微抖相位：平时缓慢柔和，仅在“震一下”脉冲瞬间短促加振
                float speedBoost = 0.12F + state.strugglePulse * 0.95F;
                state.chainPhase += speedBoost;
            } else {
                // 状态跳变：手铐刚刚解开/挣脱！触发弹开掉落演出与解锁音效
                if (state.wasCuffed) {
                    state.wasCuffed = false;
                    state.lockTicks = 0;
                    state.prevLockTicks = 0;
                    state.unlockTicks = UNLOCK_ANIM_DURATION_TICKS;
                    state.prevUnlockTicks = UNLOCK_ANIM_DURATION_TICKS;
                    state.struggleIntensity = 0.0F;
                    state.strugglePulse = 0.0F;
                    state.cameraJolt = isLocal ? 0.85F : 0.0F;

                    boolean brokeFree = !state.convictCuffed
                            && state.lastMaxDamage > 0
                            && (state.lastDamage >= state.lastMaxDamage - 1 || state.sneakHoldTicks > 0);
                    if (isLocal) {
                        localReleaseBannerTicks = RELEASE_BANNER_TICKS;
                        localReleasedByBreak = brokeFree;
                    }
                    spawnMetalSparks(mc, player, brokeFree ? 10 : 6);
                } else if (state.unlockTicks > 0) {
                    state.unlockTicks--;
                    state.cameraJolt = Math.max(0.0F, state.cameraJolt - 0.16F);
                    state.chainPhase += 0.35F;
                }
            }
        }

        // 定期清理已离开视野且无退场动画的旧玩家状态
        long nowTick = mc.level.getGameTime();
        Iterator<Map.Entry<UUID, PlayerCuffVisual>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            PlayerCuffVisual v = it.next().getValue();
            if (!v.wasCuffed && v.unlockTicks <= 0 && nowTick - v.lastSeenGameTime > 40L) {
                it.remove();
            }
        }
    }

    private static void spawnMetalSparks(Minecraft mc, Player player, int count) {
        if (mc.level == null || player.isInvisible()) return;
        float yawRad = (float) Math.toRadians(player.yBodyRot);
        float forwardSign = HandCuffsItem.isCuffedFromFront(player) ? 1.0F : -1.0F;
        double fx = -Math.sin(yawRad) * 0.28 * forwardSign;
        double fz = Math.cos(yawRad) * 0.28 * forwardSign;
        double bx = player.getX() + fx;
        double by = player.getY() + 0.92;
        double bz = player.getZ() + fz;
        var rng = player.getRandom();
        for (int i = 0; i < count; i++) {
            double vx = (rng.nextDouble() - 0.5) * 0.14;
            double vy = 0.04 + rng.nextDouble() * 0.10;
            double vz = (rng.nextDouble() - 0.5) * 0.14;
            mc.level.addParticle(ParticleTypes.CRIT, bx, by, bz, vx, vy, vz);
        }
    }

    public static final class PlayerCuffVisual {
        public boolean wasCuffed;
        public boolean frontCuffed;
        public boolean convictCuffed;

        public int lockTicks;
        public int prevLockTicks;
        public int unlockTicks;
        public int prevUnlockTicks;

        public float struggleIntensity;
        public float prevStruggleIntensity;
        public float strugglePulse;
        public float prevStrugglePulse;
        public float cameraJolt;
        public float prevCameraJolt;
        public float chainPhase;
        public float prevChainPhase;

        public int lastDamage;
        public int lastMaxDamage = 10;
        public int sneakHoldTicks;
        public float smoothProgress;
        public float prevSmoothProgress;
        public int restrainedHintFlashTicks;
        public long lastSeenGameTime;

        public boolean isUnlocking() {
            return !wasCuffed && unlockTicks > 0;
        }

        /** 上铐锁紧进度：0 = 刚接触瞬间，1 = 完全锁紧到位 */
        public float lockProgress(float partialTick) {
            if (lockTicks <= 0 && prevLockTicks <= 0) return 1.0F;
            float remaining = Mth.lerp(partialTick, prevLockTicks, lockTicks);
            return 1.0F - Mth.clamp(remaining / LOCK_ANIM_DURATION_TICKS, 0.0F, 1.0F);
        }

        /** 解铐弹开进度：0 = 刚松开，1 = 已脱离消失 */
        public float unlockProgress(float partialTick) {
            if (unlockTicks <= 0 && prevUnlockTicks <= 0) return 0.0F;
            float remaining = Mth.lerp(partialTick, prevUnlockTicks, unlockTicks);
            return 1.0F - Mth.clamp(remaining / UNLOCK_ANIM_DURATION_TICKS, 0.0F, 1.0F);
        }

        /** 是否正在长按潜行挣扎（供 HUD 显示“正在用力挣扎...”状态） */
        public float struggle(float partialTick) {
            return Mth.clamp(Mth.lerp(partialTick, prevStruggleIntensity, struggleIntensity), 0.0F, 1.0F);
        }

        /** 离散的“震一下”拉扯脉冲（仅在声音/耐久推进/受限按键瞬间触发，约 0.25s 衰减回 0） */
        public float pulse(float partialTick) {
            return Mth.clamp(Mth.lerp(partialTick, prevStrugglePulse, strugglePulse), 0.0F, 1.0F);
        }

        public float jolt(float partialTick) {
            return Mth.lerp(partialTick, prevCameraJolt, cameraJolt);
        }

        public float phase(float partialTick) {
            return Mth.lerp(partialTick, prevChainPhase, chainPhase);
        }

        public float progress(float partialTick) {
            return Mth.lerp(partialTick, prevSmoothProgress, smoothProgress);
        }
    }
}
