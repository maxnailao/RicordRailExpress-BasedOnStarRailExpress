package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.PostProcessor;
import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.game.apocalypse.client.ApocalypseClient;
import org.agmas.noellesroles.game.apocalypse.client.ChronicleClient;
import org.agmas.noellesroles.client.roulette.RoulettePresentation;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaEffects;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import org.agmas.noellesroles.game.apocalypse.client.DualityHud;
import org.agmas.noellesroles.game.apocalypse.client.SeventhSealVoteHud;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;

import java.util.function.BooleanSupplier;

public class TimeStopShader {
    private static final long APOCALYPSE_CLOCK_START = System.nanoTime();
    public static TimeStopShader instance = new TimeStopShader();
    private PostProcessor m_post;
    private PostProcessor.PostPassEntry genocidePass;
    private long lastGenocideFrame = -1;
    private float genocideVisibility = 1;
    private long lastApocalypseFrame = -1;

    // 时间停止状态
    private float timeStopProgress = 0.0f; // 时间停止动画强度 (0~1)，仅前 1.5 秒有效
    private float stopAmount = 0.0f; // 时间停止灰白程度 (0~1)
    private float totalTime = 0.0f; // 累计时间，用于着色器脉动
    private float effectStartTime = 0; // 本次效果开始时的 totalTime

    // 黑屏状态
    private float blackScreenStrength = 0.0f; // 黑屏强度 (0~1)
    @SuppressWarnings("unused")
    private boolean hasBlackMonitorEffect = false;// 是否有黑屏监控效果
    private boolean mirrorBlack = false; // 破镜重圆触发的黑屏（消退更慢）

    // 水墨风状态
    private float inkStrength = 0.0f; // 水墨风强度 (0~1)

    // 时间回溯恍惚滤镜强度 (0~1)
    private float rewindStrength = 0.0f;

    // 怀旧者里世界灰白滤镜强度 (0~1)
    private float nostalgistGray = 0.0f;

    // 绑匪审判阶段红色滤镜强度 (0~1)
    private float judgmentRed = 0.0f;

    // 上一次的状态（用于检测效果开始或刷新）
    private boolean lastHasTimeStop = false;
    private int lastDuration = 0;

    private boolean lastHasBlackMonitor = false; // 上一次是否有黑屏监控效果

    // 常量
    private static final float ANIMATION_DURATION = 1.95f; // 动画总时长（秒），延长 30%
    private static final float RECOVER_ADVANCE = 1.4f; // 提前恢复时间（秒），加快 30%
    private static final float STOP_TRANSITION_SPEED = 0.4f; // stopAmount 过渡速度，加快 30%

    // 水墨风淡入淡出速度
    private static final float INK_FADE_IN_SPEED = 0.03f;
    private static final float INK_FADE_OUT_SPEED = 0.05f;

    // 绑匪审判阶段红色滤镜：最大强度 / 淡入淡出速度（按帧近似 60fps）
    private static final float JUDGMENT_MAX_STRENGTH = 0.55f;
    private static final float JUDGMENT_FADE_IN_SPEED = 0.02f;
    private static final float JUDGMENT_FADE_OUT_SPEED = 0.03f;

    public void initPostProcessor() {
        if (m_post != null)
            return;
        m_post = new PostProcessor();
        initSanityPostProcess();
    }

    public void resize(int w, int h) {
        if (m_post == null)
            return;
        m_post.resize(w, h);
    }

    private boolean processPlayer(LocalPlayer player, BooleanSupplier action) {
        return player != null && action.getAsBoolean();
    }

    private void initSanityPostProcess() {
        Minecraft mc = Minecraft.getInstance();

        // 时间停止着色器
        m_post.addSinglePassEntry("timestop", pass -> processPlayer(mc.player, () -> {
            if (!mc.player.hasEffect(ModEffects.TIME_STOP) && !mc.player.hasEffect(ModEffects.TIME_STOP_FILTER))
                return false;
            var effect = pass.getEffect();
            if (effect == null)
                return false;

            // 更新时间（近似 60fps）
            totalTime += 0.016f;

            MobEffectInstance timeStopEffect = mc.player.getEffect(ModEffects.TIME_STOP);
            if (timeStopEffect == null) {
                timeStopEffect = mc.player.getEffect(ModEffects.TIME_STOP_FILTER);
            }
            boolean hasTimeStop = timeStopEffect != null;
            int currentDuration = hasTimeStop ? timeStopEffect.getDuration() : 0;

            // 检测效果开始或刷新：从无到有，或持续时间增加（例如药水刷新）
            boolean effectStarted = false;
            if (hasTimeStop) {
                if (!lastHasTimeStop) {
                    effectStarted = true;
                } else if (currentDuration > lastDuration) {
                    effectStarted = true;
                }
            }

            if (effectStarted) {
                effectStartTime = totalTime; // 重置动画开始时间
            }

            lastHasTimeStop = hasTimeStop;
            lastDuration = currentDuration;

            // 效果已持续时间（秒）
            float effectTime = hasTimeStop ? totalTime - effectStartTime : 0.0f;

            // ========== 1. 计算动画强度 timeStopProgress ==========
            if (hasTimeStop && effectTime < ANIMATION_DURATION) {
                // 分段：0-0.65s 上升，0.65-1.3s 保持，1.3-1.95s 下降（延长 30%）
                if (effectTime < 0.65f) {
                    timeStopProgress = (effectTime / 0.65f) * 0.7f; // 0 → 0.7（幅度减少 30%）
                } else if (effectTime < 1.3f) {
                    timeStopProgress = 0.7f; // 保持 0.7
                } else {
                    timeStopProgress = 0.7f - (effectTime - 1.3f) / 0.65f * 0.7f; // 0.7 → 0
                }
                timeStopProgress = Mth.clamp(timeStopProgress, 0.0f, 1.0f);
            } else {
                timeStopProgress = 0.0f;
            }

            // ========== 2. 计算灰白目标值 stopAmount ==========
            float targetStop = 0.0f;
            if (hasTimeStop) {
                if (currentDuration == -1) { // 无限效果
                    targetStop = 1.0f;
                } else {
                    float remainingSec = currentDuration / 20.0f;
                    if (remainingSec <= RECOVER_ADVANCE) {
                        // 剩余 ≤ 2 秒，线性减小
                        targetStop = Math.max(0.0f, remainingSec / RECOVER_ADVANCE);
                    } else {
                        targetStop = 1.0f; // 保持灰白
                    }
                }
            }
            // 平滑过渡（加快速度）
            stopAmount += (targetStop - stopAmount) * STOP_TRANSITION_SPEED;
            stopAmount = Mth.clamp(stopAmount, 0.0f, 1.0f);

            // ========== 3. 设置 Uniform 参数 ==========
            var timeProgressUniform = effect.safeGetUniform("TimeProgress");
            if (timeProgressUniform != null) {
                timeProgressUniform.set(timeStopProgress);
            }

            var stopAmountUniform = effect.safeGetUniform("StopAmount");
            if (stopAmountUniform != null) {
                stopAmountUniform.set(stopAmount);
            }

            var timeTotalUniform = effect.safeGetUniform("TimeTotal");
            if (timeTotalUniform != null) {
                timeTotalUniform.set(totalTime);
            }

            var effectTimeUniform = effect.safeGetUniform("EffectTime");
            if (effectTimeUniform != null) {
                effectTimeUniform.set(effectTime);
            }

            // 只要动画或灰白还可见，就继续渲染
            return timeStopProgress > 0.01f || stopAmount > 0.01f;
        }));

        // 黑屏监控着色器
        m_post.addSinglePassEntry("black", pass -> processPlayer(mc.player, () -> {
            boolean flag = mc.player.hasEffect(ModEffects.BLACK_MONITOR)
                    || MirrorReunionSceneManager.INSTANCE.wantsBlackMonitor();
            if (MirrorReunionSceneManager.INSTANCE.wantsBlackMonitor()) {
                mirrorBlack = true;
            }
            if (!flag) {
                // 如果没有效果，逐渐减少黑屏强度（魔女黑屏消退更慢）
                float step = mirrorBlack ? 0.01f : 0.05f;
                if (blackScreenStrength > 0) {
                    blackScreenStrength = Math.max(0, blackScreenStrength - step);
                }
                if (blackScreenStrength <= 0.01f) {
                    mirrorBlack = false;
                    lastHasBlackMonitor = false;
                    return false;
                }
                var fading = pass.getEffect();
                if (fading != null) {
                    var blackStrengthUniform = fading.safeGetUniform("BlackStrength");
                    if (blackStrengthUniform != null) {
                        blackStrengthUniform.set(blackScreenStrength);
                    }
                }
                return true;
            }

            var effect = pass.getEffect();
            if (effect == null)
                return false;

            // 检测效果是否开始或刷新
            boolean hasBlackMonitor = mc.player.hasEffect(ModEffects.BLACK_MONITOR);
            boolean effectStarted = false;
            if (hasBlackMonitor) {
                if (!lastHasBlackMonitor) {
                    effectStarted = true;
                }
            }

            lastHasBlackMonitor = hasBlackMonitor;

            // 如果效果刚开始，重置黑屏强度
            if (effectStarted) {
                blackScreenStrength = 0.0f;
            }

            // 逐渐增加黑屏强度到1.0
            if (hasBlackMonitor && blackScreenStrength < 1.0f) {
                blackScreenStrength += 0.02f;
                blackScreenStrength = Math.min(1.0f, blackScreenStrength);
            }

            // 设置uniform参数
            var blackStrengthUniform = effect.safeGetUniform("BlackStrength");
            if (blackStrengthUniform != null) {
                blackStrengthUniform.set(blackScreenStrength);
            }

            var timeUniform = effect.safeGetUniform("Time");
            if (timeUniform != null) {
                timeUniform.set(totalTime);
            }

            // 只要黑屏还可见，就继续渲染
            return blackScreenStrength > 0.01f;
        }));

        // 水墨风着色器
        m_post.addSinglePassEntry("monokuma_ink", pass -> processPlayer(mc.player, () -> {
            if (mc.player == null)
                return false;

            totalTime += 0.016f;

            // 检查是否应该显示水墨效果：狂暴前奏阶段
            boolean isActive = mc.player.hasEffect(ModEffects.MONOKUMA_FRENZY);
            if (SREClient.gameComponent == null || !SREClient.gameComponent.isRole(mc.player, ModRoles.MONOKUMA))
                return false;

            if (isActive) {
                inkStrength = Math.min(1.0f, inkStrength + INK_FADE_IN_SPEED);
            } else {
                inkStrength = Math.max(0.0f, inkStrength - INK_FADE_OUT_SPEED);
            }

            if (inkStrength <= 0.01f)
                return false;

            var effect = pass.getEffect();
            if (effect == null)
                return false;

            var strengthUniform = effect.safeGetUniform("Strength");
            if (strengthUniform != null) {
                strengthUniform.set(inkStrength);
            }

            var timeUniform = effect.safeGetUniform("Time");
            if (timeUniform != null) {
                timeUniform.set(totalTime);
            }

            return true;
        }));

        // 时间回溯恍惚滤镜（滞时鬼回溯时全场触发）
        m_post.addSinglePassEntry("time_rewind", pass -> processPlayer(mc.player, () -> {
            if (mc.player == null)
                return false;

            totalTime += 0.016f;

            boolean packetActive = TimeRewindClientEffect.isActive();
            boolean isActive = packetActive || mc.player.hasEffect(ModEffects.TIME_REWIND_DAZE);
            if (packetActive) {
                // 真正的回溯由服务器发包驱动；不依赖药水同步，单人回溯也能看到特效。
                rewindStrength = TimeRewindClientEffect.strength(0.0f);
            } else if (isActive) {
                rewindStrength = Math.min(1.0f, rewindStrength + 0.08f); // 快速淡入
            } else {
                rewindStrength = Math.max(0.0f, rewindStrength - 0.04f); // 缓慢淡出
            }
            if (rewindStrength <= 0.01f)
                return false;

            var effect = pass.getEffect();
            if (effect == null)
                return false;

            var strengthUniform = effect.safeGetUniform("Strength");
            if (strengthUniform != null) {
                strengthUniform.set(rewindStrength);
            }
            var timeUniform = effect.safeGetUniform("Time");
            if (timeUniform != null) {
                timeUniform.set(totalTime);
            }
            return true;
        }));

        // 怀旧者里世界灰白滤镜（NOSTALGIST_BACKWORLD）+ 寻血猎犬疯魔灰白（BLOODHOUND_FRENZY，保留红色透视）
        m_post.addSinglePassEntry("nostalgist_gray", pass -> processPlayer(mc.player, () -> {
            totalTime += 0.016f;

            boolean bloodhoundFrenzy = mc.player.hasEffect(ModEffects.BLOODHOUND_FRENZY);
            boolean active = mc.player.hasEffect(ModEffects.NOSTALGIST_BACKWORLD)
                    || bloodhoundFrenzy;
            if (active) {
                nostalgistGray = Math.min(1.0f, nostalgistGray + 0.05f);
            } else {
                nostalgistGray = Math.max(0.0f, nostalgistGray - 0.08f);
            }
            if (nostalgistGray <= 0.01f)
                return false;

            var effect = pass.getEffect();
            if (effect == null)
                return false;

            var strengthUniform = effect.safeGetUniform("Strength");
            if (strengthUniform != null) {
                strengthUniform.set(nostalgistGray);
            }
            var timeTotalUniform = effect.safeGetUniform("TimeTotal");
            if (timeTotalUniform != null) {
                timeTotalUniform.set(totalTime);
            }
            // 寻血猎犬疯魔：保留红色透视轮廓；怀旧者：纯灰白（KeepRed=0）
            var keepRedUniform = effect.safeGetUniform("KeepRed");
            if (keepRedUniform != null) {
                keepRedUniform.set(bloodhoundFrenzy ? 1.0f : 0.0f);
            }
            return true;
        }));

        // 绑匪审判阶段红色滤镜（由全局标记 isKidnapperJudgmentActive 驱动，全场演出）
        m_post.addSinglePassEntry("kidnapper_judgment", pass -> processPlayer(mc.player, () -> {
            if (SREClient.gameComponent == null)
                return false;

            totalTime += 0.016f;

            boolean active = SREClient.gameComponent.isRunning()
                    && SREClient.gameComponent.isKidnapperJudgmentActive();
            if (active) {
                judgmentRed = Math.min(1.0f, judgmentRed + JUDGMENT_FADE_IN_SPEED);
            } else {
                judgmentRed = Math.max(0.0f, judgmentRed - JUDGMENT_FADE_OUT_SPEED);
            }
            if (judgmentRed <= 0.01f)
                return false;

            var effect = pass.getEffect();
            if (effect == null)
                return false;

            var strengthUniform = effect.safeGetUniform("Strength");
            if (strengthUniform != null) {
                strengthUniform.set(judgmentRed * JUDGMENT_MAX_STRENGTH);
            }
            var timeUniform = effect.safeGetUniform("Time");
            if (timeUniform != null) {
                timeUniform.set(totalTime);
            }
            return true;
        }));
        m_post.addSinglePassEntry("apocalypse", this::configureApocalypse);
        genocidePass = m_post.addSinglePassEntry("chara_genocide", this::configureCharaGenocide);
    }

    private boolean configureCharaGenocide(net.minecraft.client.renderer.PostPass pass) {
        long frame = CharaEffects.renderedWorldFrame();
        if (frame == lastGenocideFrame || !CharaEffects.wantsPostShader()) return false;
        lastGenocideFrame = frame;
        var mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        boolean blocked = mc.player.hasEffect(MobEffects.BLINDNESS) || mc.player.hasEffect(MobEffects.DARKNESS)
                || mc.gameRenderer.getMainCamera().getFluidInCamera() != FogType.NONE
                || ApocalypseClient.wantsPostShader() || ChronicleClient.isShaderActive() || RoulettePresentation.active()
                || timeStopProgress > .05F || rewindStrength > .05F || blackScreenStrength > .05F;
        genocideVisibility += ((blocked ? 0F : 1F) - genocideVisibility) * CharaEffects.fadeStep();
        if (genocideVisibility < .001F) return false;
        CharaEffects.configure(pass, genocideVisibility);
        return true;
    }

    private boolean configureApocalypse(net.minecraft.client.renderer.PostPass pass) {
        long frame = ApocalypseClient.renderedWorldFrame();
        if (frame == lastApocalypseFrame || !ApocalypseClient.wantsPostShader()) return false;
        var effect = pass.getEffect();
        if (effect == null) return false;
        // Both existing GameRenderer hooks run the shared post processor in the same world frame.
        lastApocalypseFrame = frame;
        float elapsed = (float) (((System.nanoTime() - APOCALYPSE_CLOCK_START) * 1.0e-9) % 86400.0);
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        float progress = ApocalypseClient.shockProgress();
        float decay = 1F - progress;
        int color = ApocalypseClient.postAccent();
        float wWhite = ApocalypseClient.knightWeight(0, partialTick);
        float wRed = ApocalypseClient.knightWeight(1, partialTick);
        float wBlack = ApocalypseClient.knightWeight(2, partialTick);
        float wPale = ApocalypseClient.knightWeight(3, partialTick);
        float sealPower = wWhite + wRed + wBlack + wPale;
        float omen = org.agmas.noellesroles.game.apocalypse.client.ChronicleClient.omenStrength();
        boolean transition = SeventhSealVoteHud.mode() == 0
                && org.agmas.noellesroles.game.apocalypse.client.ChronicleClient.isShaderActive();
        if (transition) {
            float tShock = org.agmas.noellesroles.game.apocalypse.client.ChronicleClient.shockProgress();
            float tDecay = 1F - tShock;
            int pri = org.agmas.noellesroles.game.apocalypse.client.ChronicleClient.primaryColor();
            int sec = org.agmas.noellesroles.game.apocalypse.client.ChronicleClient.secondaryColor();
            effect.safeGetUniform("ActMode").set(5F);
            effect.safeGetUniform("SilenceAmount").set(org.agmas.noellesroles.game.apocalypse.client.ChronicleClient.backdropStrength());
            var finale = effect.safeGetUniform("FinaleProgress");
            if (finale != null) finale.set(org.agmas.noellesroles.game.apocalypse.client.ChronicleClient.timelineProgress());
            effect.safeGetUniform("AccentColor").set((pri >> 16 & 255) / 255F, (pri >> 8 & 255) / 255F, (pri & 255) / 255F);
            effect.safeGetUniform("TrumpetColor").set((sec >> 16 & 255) / 255F, (sec >> 8 & 255) / 255F, (sec & 255) / 255F);
            effect.safeGetUniform("ShockProgress").set(tShock < 1F ? tShock : 0F);
            effect.safeGetUniform("ShockStrength").set(tShock < 1F ? tDecay * tDecay * 0.92F : 0F);
            effect.safeGetUniform("DistortionScale").set(SREClientConfig.instance().disableScreenShake ? 0.16F : 1F);
            effect.safeGetUniform("AmbientStrength").set(0F);
            effect.safeGetUniform("TrumpetStrength").set(0F);
            effect.safeGetUniform("ActTwoWeights").set(0F, 0F);
            effect.safeGetUniform("OmenBalance").set(0F);
            effect.safeGetUniform("SanctuaryInside").set(0F);
            effect.safeGetUniform("DimAmount").set(0F);
            effect.safeGetUniform("AshCurl").set(0F);
            effect.safeGetUniform("CrackAmount").set(0F);
            effect.safeGetUniform("KnightWeights").set(0F, 0F, 0F, 0F);
            effect.safeGetUniform("SealCount").set(1F);
            effect.safeGetUniform("Elapsed").set(elapsed);
            return true;
        }
        float mode = SeventhSealVoteHud.mode();
        effect.safeGetUniform("ActMode").set(mode > 0 ? mode : omen > 0 || DualityHud.active() ? 1F : 0F);
        effect.safeGetUniform("ActTwoWeights").set(Math.max(omen,DualityHud.weight(16)),Math.max(omen,DualityHud.weight(32)));
        effect.safeGetUniform("TrumpetColor").set(DualityHud.color(16),DualityHud.color(8),DualityHud.color(0));
        effect.safeGetUniform("TrumpetStrength").set(DualityHud.strength());
        effect.safeGetUniform("OmenBalance").set(mode == 2F ? SeventhSealVoteHud.voteTilt() : DualityHud.balance());
        effect.safeGetUniform("SanctuaryInside").set(DualityHud.warmth());
        effect.safeGetUniform("DimAmount").set(DualityHud.dim());
        effect.safeGetUniform("AshCurl").set(DualityHud.burn());
        effect.safeGetUniform("SilenceAmount").set(SeventhSealVoteHud.silence());
        var finale = effect.safeGetUniform("FinaleProgress");
        if (finale != null) finale.set(SeventhSealVoteHud.finaleProgress());
        effect.safeGetUniform("CrackAmount").set(SeventhSealVoteHud.crack());
        effect.safeGetUniform("AmbientStrength").set(ApocalypseClient.ambientStrength(partialTick));
        effect.safeGetUniform("ShockProgress").set(progress < 1F ? progress : 0F);
        effect.safeGetUniform("ShockStrength").set(decay * decay);
        effect.safeGetUniform("DistortionScale").set(SREClientConfig.instance().disableScreenShake ? 0.16F : 1F);
        effect.safeGetUniform("AccentColor").set((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F,
                (color & 255) / 255F);
        effect.safeGetUniform("KnightWeights").set(wWhite, wRed, wBlack, wPale);
        effect.safeGetUniform("SealCount").set(sealPower > 0.001F ? sealPower : (float) ApocalypseClient.sealCount());
        effect.safeGetUniform("Elapsed").set(elapsed);
        return true;
    }

    public void renderPostProcess(float partialTicks) {
        if (m_post == null)
            return;
        Minecraft mc = Minecraft.getInstance();
        // 通用处理器跳过旁观者，先直接运行本 pass 并以帧号阻止后续重复绘制。
        if (genocidePass != null && configureCharaGenocide(genocidePass.getInPass())) {
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            RenderSystem.resetTextureMatrix();
            genocidePass.getInPass().process(partialTicks);
            genocidePass.getOutPass().process(partialTicks);
            RenderSystem.disableBlend();
        }
        if (mc.player != null && (mc.player.hasEffect(ModEffects.BLACK_MONITOR)
                || MirrorReunionSceneManager.INSTANCE.wantsBlackMonitor()
                || blackScreenStrength > 0.01f || ApocalypseClient.wantsPostShader() || CharaEffects.wantsPostShader())) {
            m_post.renderAllowCreative(partialTicks);
            return;
        }
        m_post.render(partialTicks);
    }

    public void reset() {
        timeStopProgress = 0.0f;
        stopAmount = 0.0f;
        totalTime = 0.0f;
        effectStartTime = 0;
        lastHasTimeStop = false;
        lastDuration = 0;
        blackScreenStrength = 0.0f;
        hasBlackMonitorEffect = false;
        lastHasBlackMonitor = false;
        mirrorBlack = false;
        inkStrength = 0.0f;
        rewindStrength = 0.0f;
        nostalgistGray = 0.0f;
        judgmentRed = 0.0f;
        lastGenocideFrame = -1;
        genocideVisibility = 1;
        lastApocalypseFrame = -1;
    }

    public void forceStart() {
        // 仅用于测试
    }

    public void forceStop() {
        // 仅用于测试
    }
}
