package org.agmas.noellesroles.client.crate;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.screen.CS2BatchOpeningScreen;
import org.agmas.noellesroles.client.screen.CS2BoxPreviewScreen;
import org.agmas.noellesroles.client.screen.CS2CaseOpeningScreen;
import org.agmas.noellesroles.client.screen.CS2OpenCountScreen;
import org.agmas.noellesroles.client.screen.CS2WarehouseScreen;
import org.agmas.noellesroles.cs2.network.CrateInspectStateC2SPayload;
import org.agmas.noellesroles.cs2.network.CrateInspectStateS2CPayload;
import org.agmas.noellesroles.cs2.network.CrateOpenShowcaseS2CPayload;
import org.joml.Vector3f;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 玩家世界内开箱围观动画客户端状态管理器。
 *
 * <p>职责：
 * <ul>
 *     <li>同步本地玩家在仓库/奖池/连抽界面中选中的箱子 ID 给服务端；</li>
 *     <li>接收同维度玩家的捧箱摆弄状态与开箱掉落列表（单开/连开逐个弹出）；</li>
 *     <li>驱动第三人称捧箱敲击与开箱姿态（供 {@code PlayerModelEmoteMixin} 委托调用，无新增 Mixin）；</li>
 *     <li>定时发射敲击音效、开箱品质粒子与逐个弹出的掉落展示对象。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class CrateShowcaseClient {

    public static final long POP_INTERVAL_MS = 320L;
    public static final long POP_LIFETIME_MS = 3000L;
    public static final long OPEN_HOLD_TAIL_MS = 1350L;
    public static final long KNOCK_PERIOD_MS = 1450L;
    public static final long OPEN_BURST_MS = 650L;

    /** 高对比世界悬浮品质色（0普通 ~ 6传承），确保在 3D 世界背景下清晰易辨 */
    private static final int[] WORLD_QUALITY_COLORS = {
            0xFFE8E8E8, // 0 普通
            0xFF55FF77, // 1 罕见
            0xFF55BBFF, // 2 稀有
            0xFFCC66FF, // 3 史诗
            0xFFFFBB33, // 4 传说
            0xFFFF4444, // 5 神话
            0xFFFFD866  // 6 传承
    };

    private static final String[] QUALITY_LABELS = {
            "普通", "罕见", "稀有", "史诗", "传说", "神话", "传承"
    };

    public static final class ActivePop {
        public final String rewardId;
        public final int quality;
        public final String displayName;
        public final long spawnMs;
        public final int fanIndex;
        public final float spinSeed;

        public ActivePop(String rewardId, int quality, String displayName, long spawnMs, int fanIndex) {
            this.rewardId = rewardId;
            this.quality = quality;
            this.displayName = displayName;
            this.spawnMs = spawnMs;
            this.fanIndex = fanIndex;
            this.spinSeed = (fanIndex * 53.0F) % 360.0F;
        }
    }

    public static final class PlayerCrateState {
        public String inspectingBoxId = "";
        public long inspectStartMs = 0L;
        public long lastKnockCycle = -1L;

        public String openingBoxId = "";
        public long lastOpenEventMs = 0L;
        public long nextPopMs = 0L;
        public int popSequence = 0;

        public final ArrayDeque<CrateOpenShowcaseS2CPayload.ShowcaseDrop> pendingDrops = new ArrayDeque<>();
        public final List<ActivePop> activePops = new ArrayList<>();

        public boolean isEmpty() {
            return inspectingBoxId.isEmpty()
                    && openingBoxId.isEmpty()
                    && pendingDrops.isEmpty()
                    && activePops.isEmpty();
        }
    }

    private static final Map<UUID, PlayerCrateState> STATES = new ConcurrentHashMap<>();
    private static String localInspectingBox = "";

    private CrateShowcaseClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CrateInspectStateS2CPayload.ID, (payload, context) ->
                context.client().execute(() -> onRemoteInspectState(payload.playerUuid(), payload.boxId())));

        ClientPlayNetworking.registerGlobalReceiver(CrateOpenShowcaseS2CPayload.ID, (payload, context) ->
                context.client().execute(() -> onRemoteCrateOpen(payload)));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            STATES.clear();
            localInspectingBox = "";
        });

        ClientTickEvents.END_CLIENT_TICK.register(CrateShowcaseClient::onClientTick);
        WorldRenderEvents.AFTER_ENTITIES.register(CrateShowcaseWorldRenderer::render);
    }

    /**
     * 更新本地玩家当前正在仓库/连抽/奖池中选中的箱子 ID；传空串表示放下箱子。
     * 自动去重，相同状态不重复发包。
     */
    public static void setLocalInspectingBox(String boxId) {
        String normalized = (boxId == null) ? "" : boxId.trim();
        if (normalized.equals(localInspectingBox)) {
            return;
        }
        localInspectingBox = normalized;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            onRemoteInspectState(mc.player.getUUID(), normalized);
        }
        if (mc.getConnection() != null) {
            ClientPlayNetworking.send(new CrateInspectStateC2SPayload(normalized));
        }
    }

    private static boolean isCrateUiOpen(Screen screen) {
        return screen instanceof CS2WarehouseScreen
                || screen instanceof CS2OpenCountScreen
                || screen instanceof CS2BoxPreviewScreen
                || screen instanceof CS2CaseOpeningScreen
                || screen instanceof CS2BatchOpeningScreen;
    }

    private static void onRemoteInspectState(UUID uuid, String boxId) {
        if (uuid == null) return;
        String clean = (boxId == null) ? "" : boxId.trim();
        if (clean.isEmpty()) {
            PlayerCrateState state = STATES.get(uuid);
            if (state != null) {
                state.inspectingBoxId = "";
                state.lastKnockCycle = -1L;
                if (state.isEmpty()) {
                    STATES.remove(uuid);
                }
            }
            return;
        }
        PlayerCrateState state = STATES.computeIfAbsent(uuid, k -> new PlayerCrateState());
        if (!clean.equals(state.inspectingBoxId)) {
            state.inspectingBoxId = clean;
            state.inspectStartMs = Util.getMillis();
            state.lastKnockCycle = -1L;
        }
    }

    private static void onRemoteCrateOpen(CrateOpenShowcaseS2CPayload payload) {
        if (payload.playerUuid() == null || payload.drops() == null || payload.drops().isEmpty()) {
            return;
        }
        long now = Util.getMillis();
        PlayerCrateState state = STATES.computeIfAbsent(payload.playerUuid(), k -> new PlayerCrateState());
        state.openingBoxId = (payload.boxId() != null && !payload.boxId().isEmpty())
                ? payload.boxId()
                : (!state.inspectingBoxId.isEmpty() ? state.inspectingBoxId : "wooden_crate");

        boolean wasIdle = state.pendingDrops.isEmpty() && state.activePops.isEmpty();
        if (wasIdle) {
            state.popSequence = 0;
            state.nextPopMs = now;
        }
        for (CrateOpenShowcaseS2CPayload.ShowcaseDrop drop : payload.drops()) {
            if (state.pendingDrops.size() >= 32) break;
            state.pendingDrops.addLast(drop);
        }
        if (state.nextPopMs < now) {
            state.nextPopMs = now;
        }
    }

    private static void onClientTick(Minecraft mc) {
        // 安全兜底：只要离开仓库/开箱系列界面，自动放下箱子，绝不会卡住捧箱姿态
        if (!localInspectingBox.isEmpty() && !isCrateUiOpen(mc.screen)) {
            setLocalInspectingBox("");
        }

        ClientLevel level = mc.level;
        if (level == null || STATES.isEmpty()) {
            return;
        }

        long now = Util.getMillis();
        Player localPlayer = mc.player;
        boolean localFirstPerson = mc.options.getCameraType().isFirstPerson();

        Iterator<Map.Entry<UUID, PlayerCrateState>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, PlayerCrateState> entry = it.next();
            UUID uuid = entry.getKey();
            PlayerCrateState state = entry.getValue();
            Player player = level.getPlayerByUUID(uuid);
            boolean isSelf = localPlayer != null && uuid.equals(localPlayer.getUUID());
            boolean suppressLocalAudio = isSelf && localFirstPerson;

            // 1. 推进待弹出的连续开箱掉落
            if (!state.pendingDrops.isEmpty() && now >= state.nextPopMs) {
                CrateOpenShowcaseS2CPayload.ShowcaseDrop drop = state.pendingDrops.pollFirst();
                if (drop != null) {
                    int fan = state.popSequence++;
                    state.activePops.add(new ActivePop(drop.rewardId(), drop.quality(), drop.displayName(), now, fan));
                    if (state.activePops.size() > 14) {
                        state.activePops.remove(0);
                    }
                    state.lastOpenEventMs = now;
                    state.nextPopMs = now + POP_INTERVAL_MS;

                    if (player != null && !player.isInvisible() && !suppressLocalAudio) {
                        spawnOpenBurstEffects(level, player, drop.quality(), fan == 0, localPlayer);
                    }
                }
            }

            // 2. 捧箱摆弄时的周期敲击音效与微小粒子
            if (player != null && !player.isInvisible()
                    && !state.inspectingBoxId.isEmpty()
                    && (now - state.lastOpenEventMs) > OPEN_BURST_MS) {
                long elapsed = Math.max(0L, now - state.inspectStartMs);
                long cycle = elapsed / KNOCK_PERIOD_MS;
                float phase = (elapsed % KNOCK_PERIOD_MS) / (float) KNOCK_PERIOD_MS;
                if (phase >= 0.64F && cycle != state.lastKnockCycle) {
                    state.lastKnockCycle = cycle;
                    if (!suppressLocalAudio) {
                        spawnKnockEffects(level, player, state.inspectingBoxId, localPlayer);
                    }
                }
            }

            // 3. 清理过期弹出展示
            state.activePops.removeIf(pop -> (now - pop.spawnMs) >= POP_LIFETIME_MS);

            // 4. 开箱展示收尾后清空 openingBoxId
            if (!state.openingBoxId.isEmpty()
                    && state.pendingDrops.isEmpty()
                    && state.activePops.isEmpty()
                    && (now - state.lastOpenEventMs) >= OPEN_HOLD_TAIL_MS) {
                state.openingBoxId = "";
            }

            if (state.isEmpty()) {
                it.remove();
            }
        }
    }

    private static void spawnKnockEffects(ClientLevel level, Player player, String boxId, Player viewer) {
        if (viewer != null && player.distanceToSqr(viewer) > 18.0 * 18.0) {
            return;
        }
        Vec3 chestPos = crateFrontPos(player);
        boolean crystalOrMetal = boxId.contains("amethyst") || boxId.contains("emerald")
                || boxId.contains("lapis") || boxId.contains("gold") || boxId.contains("redstone");
        SoundEvent sound = crystalOrMetal ? SoundEvents.AMETHYST_BLOCK_HIT : SoundEvents.WOOD_HIT;
        level.playLocalSound(chestPos.x, chestPos.y, chestPos.z, sound, SoundSource.PLAYERS,
                0.22F, crystalOrMetal ? 1.25F : 1.15F, false);

        for (int i = 0; i < 2; i++) {
            double ox = (level.random.nextDouble() - 0.5) * 0.16;
            double oz = (level.random.nextDouble() - 0.5) * 0.16;
            level.addParticle(ParticleTypes.CRIT,
                    chestPos.x + ox, chestPos.y + 0.14, chestPos.z + oz,
                    ox * 0.35, 0.08, oz * 0.35);
        }
    }

    private static void spawnOpenBurstEffects(ClientLevel level, Player player, int quality,
                                              boolean firstInBatch, Player viewer) {
        if (viewer != null && player.distanceToSqr(viewer) > 28.0 * 28.0) {
            return;
        }
        Vec3 origin = crateFrontPos(player);

        if (firstInBatch) {
            level.playLocalSound(origin.x, origin.y, origin.z,
                    SoundEvents.CHEST_OPEN, SoundSource.PLAYERS, 0.42F, 1.12F, false);
        }

        // 按品质播放不同清脆度音效（旁人一听就知道出货了）
        if (quality >= 5) {
            level.playLocalSound(origin.x, origin.y, origin.z,
                    SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.55F, 1.28F, false);
        } else if (quality >= 4) {
            level.playLocalSound(origin.x, origin.y, origin.z,
                    SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.50F, 1.35F, false);
        } else {
            level.playLocalSound(origin.x, origin.y, origin.z,
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.34F,
                    0.95F + Mth.clamp(quality, 0, 5) * 0.12F, false);
        }

        int rgb = worldQualityColor(quality);
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        DustParticleOptions dust = new DustParticleOptions(new Vector3f(r, g, b), quality >= 4 ? 1.25F : 0.95F);

        int count = quality >= 5 ? 14 : (quality >= 4 ? 10 : 6);
        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0 * i) / count + level.random.nextDouble() * 0.3;
            double spd = 0.06 + level.random.nextDouble() * 0.09;
            level.addParticle(dust,
                    origin.x, origin.y + 0.15, origin.z,
                    Math.cos(angle) * spd, 0.12 + level.random.nextDouble() * 0.08, Math.sin(angle) * spd);
        }
        if (quality >= 4) {
            for (int i = 0; i < 6; i++) {
                double ox = (level.random.nextDouble() - 0.5) * 0.45;
                double oz = (level.random.nextDouble() - 0.5) * 0.45;
                level.addParticle(ParticleTypes.END_ROD,
                        origin.x + ox, origin.y + 0.25, origin.z + oz,
                        ox * 0.18, 0.11, oz * 0.18);
            }
        }
    }

    public static Vec3 crateFrontPos(Player player) {
        float bodyYawRad = player.yBodyRot * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(bodyYawRad) * 0.46;
        double fz = Mth.cos(bodyYawRad) * 0.46;
        return new Vec3(player.getX() + fx, player.getY() + 1.02, player.getZ() + fz);
    }

    // ==================== 供 Renderer / Model Pose 调用的轻量只读 API ====================

    public static String getVisibleCrateBoxId(UUID uuid) {
        PlayerCrateState state = STATES.get(uuid);
        if (state == null) return "";
        if (!state.openingBoxId.isEmpty()) return state.openingBoxId;
        return state.inspectingBoxId;
    }

    public static float getKnockPulse(UUID uuid, long nowMs) {
        PlayerCrateState state = STATES.get(uuid);
        if (state == null || state.inspectingBoxId.isEmpty()) return 0.0F;
        if (nowMs - state.lastOpenEventMs < OPEN_BURST_MS) return 0.0F;
        return computeDoubleTapPulse(Math.max(0L, nowMs - state.inspectStartMs));
    }

    public static float getOpenBurst(UUID uuid, long nowMs) {
        PlayerCrateState state = STATES.get(uuid);
        if (state == null || state.lastOpenEventMs <= 0L) return 0.0F;
        long dt = nowMs - state.lastOpenEventMs;
        if (dt < 0L || dt >= OPEN_BURST_MS) return 0.0F;
        float t = dt / (float) OPEN_BURST_MS;
        // 快速弹开再柔和回落
        return (float) Math.sin(Math.min(1.0F, t * 1.4F) * Math.PI) * (1.0F - t * 0.45F);
    }

    public static Map<UUID, PlayerCrateState> states() {
        return STATES;
    }

    public static int worldQualityColor(int quality) {
        return WORLD_QUALITY_COLORS[Mth.clamp(quality, 0, WORLD_QUALITY_COLORS.length - 1)];
    }

    public static String qualityLabel(int quality) {
        return QUALITY_LABELS[Mth.clamp(quality, 0, QUALITY_LABELS.length - 1)];
    }

    /**
     * 每 {@link #KNOCK_PERIOD_MS} 周期尾部产生两下利落的“咚-咚”敲击脉冲（范围 0..1）。
     */
    private static float computeDoubleTapPulse(long elapsedMs) {
        float phase = (elapsedMs % KNOCK_PERIOD_MS) / (float) KNOCK_PERIOD_MS;
        float tap1 = (phase >= 0.62F && phase < 0.76F)
                ? Mth.sin(((phase - 0.62F) / 0.14F) * Mth.PI)
                : 0.0F;
        float tap2 = (phase >= 0.80F && phase < 0.94F)
                ? Mth.sin(((phase - 0.80F) / 0.14F) * Mth.PI)
                : 0.0F;
        return Math.max(tap1, tap2);
    }

    /**
     * 由 {@code PlayerModelEmoteMixin} 在无其他表情播放时委托调用，
     * 覆盖双臂捧箱、右臂敲击、开箱举箱与低头端详的姿态。
     *
     * @return 若修改了模型姿态返回 {@code true}，调用方需重新同步袖套与帽子外层。
     */
    public static boolean applyPlayerPose(LivingEntity entity, PlayerModel<?> model, float ageInTicks) {
        if (!(entity instanceof AbstractClientPlayer player) || player.isInvisible()) {
            return false;
        }
        PlayerCrateState state = STATES.get(player.getUUID());
        if (state == null || (state.inspectingBoxId.isEmpty() && state.openingBoxId.isEmpty())) {
            return false;
        }

        long now = Util.getMillis();
        float openBurst = getOpenBurst(player.getUUID(), now);
        float sway = Mth.sin(ageInTicks * 0.10F);

        if (openBurst > 0.01F) {
            // 开箱出货瞬间：双臂顺势上抬并向外掀开箱盖，抬头欣赏弹出物品
            model.leftArm.xRot = Mth.lerp(openBurst, -0.88F, -1.24F);
            model.leftArm.yRot = Mth.lerp(openBurst, 0.42F, 0.58F);
            model.leftArm.zRot = Mth.lerp(openBurst, 0.06F, -0.22F);

            model.rightArm.xRot = Mth.lerp(openBurst, -0.88F, -1.24F);
            model.rightArm.yRot = Mth.lerp(openBurst, -0.42F, -0.58F);
            model.rightArm.zRot = Mth.lerp(openBurst, -0.06F, 0.22F);

            model.head.xRot = Mth.lerp(openBurst, 0.30F, -0.18F);
            model.head.zRot = sway * 0.04F;
        } else {
            // 捧箱端详：左手稳托箱底，右手托持并周期性轻敲箱顶“咚-咚”
            float knock = computeDoubleTapPulse(Math.max(0L, now - state.inspectStartMs));

            model.leftArm.xRot = -0.86F + sway * 0.04F;
            model.leftArm.yRot = 0.44F;
            model.leftArm.zRot = 0.06F;

            model.rightArm.xRot = -0.86F - sway * 0.04F - knock * 0.38F;
            model.rightArm.yRot = -0.44F + knock * 0.18F;
            model.rightArm.zRot = -0.06F - knock * 0.10F;

            model.head.xRot = 0.34F + sway * 0.035F - knock * 0.04F;
            model.head.zRot = sway * 0.065F;
        }
        return true;
    }
}
