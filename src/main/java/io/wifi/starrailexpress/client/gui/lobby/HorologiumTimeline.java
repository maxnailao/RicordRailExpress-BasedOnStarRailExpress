package io.wifi.starrailexpress.client.gui.lobby;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;

/**
 * <b>午夜天文深井巨轮 · 四幕电影级时间轴编排器</b>。
 *
 * <p>
 * 驱动开屏倾角翻正展翼（{@code 600ms}）、点击进子页巨轮聚能穿屏推镜（{@code 340ms}）与
 * 关屏倾仰收翼退场（{@code 320ms}），彻底取代生硬弹出与黑场硬切，同时保持极高响应效率。
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class HorologiumTimeline {

    public static final float OPEN_DURATION_MS = 600.0F;
    public static final float RETURN_DURATION_MS = 280.0F;
    public static final float DETAIL_DURATION_MS = 340.0F;
    public static final float CLOSE_DURATION_MS = 320.0F;

    private final long openedAtMs;
    private final boolean reducedMotion;
    private final boolean fromDetail;
    private long exitStartMs = -1L;
    private boolean toDetail;

    public HorologiumTimeline(long nowMs, boolean reducedMotion) {
        this(nowMs, reducedMotion, false);
    }

    private HorologiumTimeline(long nowMs, boolean reducedMotion, boolean fromDetail) {
        this.openedAtMs = nowMs;
        this.reducedMotion = reducedMotion;
        this.fromDetail = fromDetail;
    }

    /** 从任意大厅子页返回主轮时使用的 280ms 反向收镜归位时间轴（利落零等待）。 */
    public static HorologiumTimeline forReturnFromDetail(long nowMs, boolean reducedMotion) {
        return new HorologiumTimeline(nowMs, reducedMotion, true);
    }

    public void beginClose(long nowMs) {
        if (exitStartMs < 0L) {
            exitStartMs = nowMs;
            toDetail = false;
        }
    }

    public void beginEnterDetail(long nowMs) {
        if (exitStartMs < 0L) {
            exitStartMs = nowMs;
            toDetail = true;
        }
    }

    public boolean isExiting() {
        return exitStartMs >= 0L;
    }

    public boolean isEnteringDetail() {
        return exitStartMs >= 0L && toDetail;
    }

    public boolean isFinished(long nowMs) {
        if (exitStartMs < 0L) {
            return false;
        }
        if (reducedMotion) {
            return true;
        }
        float elapsed = nowMs - exitStartMs;
        return elapsed >= (toDetail ? DETAIL_DURATION_MS : CLOSE_DURATION_MS);
    }

    public Frame sample(long nowMs) {
        float openDur = fromDetail ? RETURN_DURATION_MS : OPEN_DURATION_MS;
        float openMs = reducedMotion ? openDur : Math.max(0.0F, nowMs - openedAtMs);
        float exitMs = exitStartMs < 0L ? -1.0F : (reducedMotion ? 9999.0F : Math.max(0.0F, nowMs - exitStartMs));
        return new Frame(openMs, exitMs, toDetail, reducedMotion, fromDetail);
    }

    public record Frame(float openMs, float exitMs, boolean toDetail, boolean reducedMotion, boolean fromDetail) {

        /** 整体暗角底幕透明度。 */
        public float backdropAlpha() {
            if (reducedMotion) return exitMs >= 0.0F && !toDetail ? 0.0F : 1.0F;
            if (exitMs < 0.0F) {
                return fromDetail ? 1.0F : easeOutCubic(range(openMs, 0.0F, 260.0F));
            }
            if (toDetail) return 1.0F;
            return 1.0F - easeInOut(range(exitMs, 0.0F, CLOSE_DURATION_MS));
        }

        /** 巨轮主缩放：首次开屏 0.78→1.0；子页归位 1.28→1.0；进子页 1.0→2.38 推镜穿屏；关屏 1.0→0.64。 */
        public float discScale() {
            if (reducedMotion) return 1.0F;
            if (exitMs < 0.0F) {
                if (fromDetail) {
                    return 1.28F - 0.28F * easeOutCubic(range(openMs, 0.0F, RETURN_DURATION_MS));
                }
                return 0.78F + 0.22F * easeOutCubic(range(openMs, 0.0F, 560.0F));
            }
            if (toDetail) {
                float charge = easeOutCubic(range(exitMs, 0.0F, 85.0F));
                float dive = easeInCubic(range(exitMs, 70.0F, DETAIL_DURATION_MS));
                return 1.0F + 0.05F * charge + 1.38F * dive;
            }
            float shrink = easeInCubic(range(exitMs, 40.0F, CLOSE_DURATION_MS));
            return 1.0F - 0.36F * shrink;
        }

        /** 巨轮空间俯仰倾角（度）：首次开屏 40°→0°；子页归位 -6°→0°；关屏 0°→46°。 */
        public float discTiltDeg() {
            if (reducedMotion) return 0.0F;
            if (exitMs < 0.0F) {
                if (fromDetail) {
                    return -6.0F * (1.0F - easeOutCubic(range(openMs, 0.0F, RETURN_DURATION_MS)));
                }
                return 40.0F * (1.0F - easeInOut(range(openMs, 0.0F, 560.0F)));
            }
            if (toDetail) {
                return -8.0F * easeInCubic(range(exitMs, 80.0F, DETAIL_DURATION_MS));
            }
            return 46.0F * easeInOut(range(exitMs, 20.0F, CLOSE_DURATION_MS));
        }

        /** 巨轮整体透明度。 */
        public float discAlpha() {
            if (reducedMotion) return exitMs >= 0.0F && !toDetail ? 0.0F : 1.0F;
            if (exitMs < 0.0F) {
                return fromDetail ? easeOutCubic(range(openMs, 0.0F, 120.0F))
                        : easeOutCubic(range(openMs, 0.0F, 180.0F));
            }
            if (toDetail) return 1.0F;
            return 1.0F - easeInCubic(range(exitMs, 110.0F, CLOSE_DURATION_MS));
        }

        /** 深井内层显化度。 */
        public float wellAlpha() {
            if (reducedMotion || fromDetail) return discAlpha();
            if (exitMs < 0.0F) return easeOutCubic(range(openMs, 90.0F, 460.0F));
            return discAlpha();
        }

        /** 进子页穿屏收尾鎏金曜石幕帘透明度（确保切入子页丝滑零生硬闪烁）。 */
        public float detailCurtainAlpha() {
            if (!toDetail || exitMs < 0.0F) return 0.0F;
            return easeInOut(range(exitMs, 180.0F, DETAIL_DURATION_MS));
        }

        /** 进子页聚能星环脉冲强度。 */
        public float detailFlareAlpha() {
            if (!toDetail || exitMs < 0.0F) return 0.0F;
            float t = range(exitMs, 40.0F, DETAIL_DURATION_MS);
            return Mth.sin(t * Mth.PI);
        }

        /** 左翼第 order 枚主铭牌入场/退场透明度。 */
        public float leftWingAlpha(int order) {
            if (reducedMotion) return exitMs >= 0.0F ? 0.0F : 1.0F;
            if (exitMs >= 0.0F) {
                return 1.0F - easeOutCubic(range(exitMs, 0.0F, toDetail ? 130.0F : 150.0F));
            }
            if (fromDetail) {
                float start = 40.0F + order * 24.0F;
                return easeOutCubic(range(openMs, start, start + 180.0F));
            }
            float start = 140.0F + order * 42.0F;
            return easeOutCubic(range(openMs, start, start + 250.0F));
        }

        /** 左翼第 order 枚主铭牌水平滑移偏移（1920 逻辑像素）。 */
        public float leftWingSlideX(int order) {
            if (reducedMotion) return 0.0F;
            if (exitMs >= 0.0F) {
                float p = easeInCubic(range(exitMs, 0.0F, toDetail ? 140.0F : 160.0F));
                return -140.0F * p;
            }
            if (fromDetail) {
                float start = 40.0F + order * 24.0F;
                return -72.0F * (1.0F - easeOutCubic(range(openMs, start, start + 190.0F)));
            }
            float start = 140.0F + order * 42.0F;
            return -145.0F * (1.0F - easeOutCubic(range(openMs, start, start + 260.0F)));
        }

        /** 右翼第 order 枚铭砖入场/退场透明度。 */
        public float rightTileAlpha(int order) {
            if (reducedMotion) return exitMs >= 0.0F ? 0.0F : 1.0F;
            if (exitMs >= 0.0F) {
                return 1.0F - easeOutCubic(range(exitMs, 0.0F, toDetail ? 130.0F : 150.0F));
            }
            int capped = Math.min(order, 9);
            if (fromDetail) {
                float start = 50.0F + capped * 16.0F;
                return easeOutCubic(range(openMs, start, start + 170.0F));
            }
            float start = 175.0F + capped * 28.0F;
            return easeOutCubic(range(openMs, start, start + 240.0F));
        }

        /** 右翼第 order 枚铭砖水平滑移偏移（1920 逻辑像素）。 */
        public float rightTileSlideX(int order) {
            if (reducedMotion) return 0.0F;
            if (exitMs >= 0.0F) {
                float p = easeInCubic(range(exitMs, 0.0F, toDetail ? 140.0F : 160.0F));
                return 140.0F * p;
            }
            int capped = Math.min(order, 9);
            if (fromDetail) {
                float start = 50.0F + capped * 16.0F;
                return 72.0F * (1.0F - easeOutCubic(range(openMs, start, start + 180.0F)));
            }
            float start = 175.0F + capped * 28.0F;
            return 145.0F * (1.0F - easeOutCubic(range(openMs, start, start + 250.0F)));
        }

        /** 顶栏、左下战绩铭牌与返回月牙的显隐进度。 */
        public float chromeAlpha() {
            if (reducedMotion) return exitMs >= 0.0F ? 0.0F : 1.0F;
            if (exitMs >= 0.0F) {
                return 1.0F - easeOutCubic(range(exitMs, 0.0F, toDetail ? 130.0F : 160.0F));
            }
            if (fromDetail) {
                return easeOutCubic(range(openMs, 35.0F, 210.0F));
            }
            return easeOutCubic(range(openMs, 160.0F, 430.0F));
        }

        /** 开屏掠过左右翼的拉丝鎏金反光进度（0..1，-1 表示结束）。 */
        public float introSheenProgress() {
            if (reducedMotion || exitMs >= 0.0F || fromDetail) return -1.0F;
            if (openMs < 260.0F || openMs > 780.0F) return -1.0F;
            return (openMs - 260.0F) / 520.0F;
        }
    }

    private static float range(float value, float start, float end) {
        if (end <= start) return 1.0F;
        return Mth.clamp((value - start) / (end - start), 0.0F, 1.0F);
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }

    private static float easeInCubic(float t) {
        return t * t * t;
    }

    private static float easeInOut(float t) {
        return t * t * (3.0F - 2.0F * t);
    }
}
