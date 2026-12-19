package io.wifi.starrailexpress.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.util.SkinAssetIndex;
import io.wifi.starrailexpress.util.ItemSkinManager;
import io.wifi.starrailexpress.util.XueyujihaiSkinHandler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 血狱棘骸（传承枪皮）第一人称持枪 / 切枪状态机。
 *
 * <p>切枪剧本（总 0.80s）：
 * <ol>
 *     <li>0.00–0.60s：枪被抛向上空（垂直抛物线），在空中绕水平轴上下翻转一整圈，再落回手中；</li>
 *     <li>0.60–0.80s：手指合拢握住握把，交回正常持枪姿态。</li>
 * </ol>
 *
 * <p>轴语义（按实机画面校准）：X=左右（负=左）、Y=上下（正=上）、Z=深度。
 * 所以“上抛”沿 Y 轴，“上下翻转”绕 X 轴；不是绕 Y/Z 的左右旋转。
 *
 * <p>枪的自转/上抛只作用于枪（完整枪模 + 覆盖层）；手模由
 * {@link XueyujihaiGunOverlayRenderer} 在无自转的姿态下绘制，保持静止。
 */
@Environment(EnvType.CLIENT)
public final class XueyujihaiGunManager {

    private XueyujihaiGunManager() {
    }

    /** 切枪动作总时长：0.80s。 */
    private static final long DRAW_TOTAL_NS = 800_000_000L;
    /** 前 75% 为“上抛 + 空中翻转 + 落回”，后 25% 为握紧。 */
    private static final float TOSS_FRACTION = 0.75F;
    /** 上抛高度（物品空间 Y 轴，正值=向上），0.32 格约等于一个枪身高度。 */
    private static final float TOSS_HEIGHT = 0.32F;

    /**
     * 翻转枢轴：握把实际落点相对拳心的 Y/Z 偏移。
     * display 从基准 [-3.14, -3.652, -7.532]/0.55 改到 [-2.20, -3.20, -7.532]/0.65：
     * 平移增量 + 缩放增量共同决定握把位置；绕 X 轴翻转时取 Y/Z 分量。
     */
    private static final float SPIN_PIVOT_Y = 0.06975F;
    private static final float SPIN_PIVOT_Z = 0.085586F;

    /** 相机层枢轴：沿用星光实测拳位。 */
    private static final float CAM_PIVOT_X = 0.32F;
    private static final float CAM_PIVOT_Y = -0.25F;

    // ===== 手臂起手增量（进度 0 时最大，进度 1 归零）=====
    private static final float DRAW_CAM_X = 0.10F;
    private static final float DRAW_CAM_Y = -0.18F;
    private static final float DRAW_CAM_Z = 0.08F;
    private static final float DRAW_CAM_RZ = -14.0F;
    private static final float DRAW_CAM_RX = 5.0F;

    private static boolean drawRunning = false;
    private static long drawStartNanos = 0L;
    private static boolean prevHolding = false;

    /** 本地玩家是否手持血狱棘骸（只认主手物品实际皮肤）。 */
    public static boolean isXueyuGun(ItemStack stack) {
        Minecraft client = Minecraft.getInstance();
        return client.player != null && isXueyuGun(client.player, stack);
    }

    /** 严格按指定玩家与物品栈判断，避免把动作套到别人的枪上。 */
    public static boolean isXueyuGun(Player player, ItemStack stack) {
        if (player == null || !XueyujihaiSkinHandler.hasSkinEquipped(player, stack)) {
            return false;
        }
        return SkinAssetIndex.hasSkin(ItemSkinManager.SkinTypes.REVOLVER, XueyujihaiSkinHandler.SKIN_ID);
    }

    /** 客户端初始化时注册一次：检测「刚切到本皮肤」的上升沿并起手。 */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Player player = client.player;
            if (player == null || client.level == null) {
                prevHolding = false;
                drawRunning = false;
                return;
            }
            boolean firstPerson = client.options.getCameraType().isFirstPerson();
            boolean holding = firstPerson && isXueyuGun(player, player.getMainHandItem());
            if (holding && !prevHolding) {
                startDraw();
            }
            if (!holding) {
                drawRunning = false;
                XueyujihaiInspectAnimation.stop();
            }
            XueyujihaiInspectAnimation.tick(holding);
            prevHolding = holding;
        });
    }

    public static void startDraw() {
        if (drawRunning) {
            return;
        }
        XueyujihaiInspectAnimation.stop();
        drawRunning = true;
        drawStartNanos = System.nanoTime();
    }

    public static boolean drawActive() {
        if (!drawRunning) {
            return false;
        }
        if (System.nanoTime() - drawStartNanos >= DRAW_TOTAL_NS) {
            drawRunning = false;
            return false;
        }
        return true;
    }

    private static float drawProgress() {
        float t = (System.nanoTime() - drawStartNanos) / (float) DRAW_TOTAL_NS;
        if (t <= 0.0F) {
            return 0.0F;
        }
        if (t >= 1.0F) {
            return 1.0F;
        }
        return t;
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }

    private static float easeInOutCubic(float t) {
        if (t <= 0.0F) {
            return 0.0F;
        }
        if (t >= 1.0F) {
            return 1.0F;
        }
        return t < 0.5F
                ? 4.0F * t * t * t
                : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 3.0F) * 0.5F;
    }

    /** 上抛/落回阶段的 0→1 进度；过了这段直接 1（高度/角度归零）。 */
    private static float tossProgress(float progress) {
        if (progress >= TOSS_FRACTION) {
            return 1.0F;
        }
        return progress / TOSS_FRACTION;
    }

    /** 空中翻转角度：0 → 360°，落回时归 0（360° 与 0° 视觉等价）。 */
    private static float flipDegrees(float toss) {
        if (toss >= 1.0F) {
            return 0.0F;
        }
        return 360.0F * easeInOutCubic(toss);
    }

    /** 相机层：整体从右下抬起，绕拳枢轴，末帧归零；检视动作同样走相机层移动手 + 枪。 */
    public static void applyCam(PoseStack poseStack) {
        if (drawActive()) {
            float inv = 1.0F - easeOutCubic(drawProgress());
            poseStack.translate(DRAW_CAM_X * inv, DRAW_CAM_Y * inv, DRAW_CAM_Z * inv);
            poseStack.translate(CAM_PIVOT_X, CAM_PIVOT_Y, 0.0F);
            poseStack.mulPose(Axis.XP.rotationDegrees(DRAW_CAM_RX * inv));
            poseStack.mulPose(Axis.ZP.rotationDegrees(DRAW_CAM_RZ * inv));
            poseStack.translate(-CAM_PIVOT_X, -CAM_PIVOT_Y, 0.0F);
        }
        XueyujihaiInspectAnimation.applyCam(poseStack);
    }

    /**
     * 物品层：上抛 + 空中上下翻转。只作用于枪，手模不经过这里。
     * 上抛沿 Y（上）；翻转绕 X（左右横轴），看起来是枪口向上翻过去，而不是左右转。
     * 检视的三枪后坐力与剧烈抖动同样只作用于枪。
     */
    public static void applyItem(PoseStack poseStack) {
        if (drawActive()) {
            float toss = tossProgress(drawProgress());

            // 垂直抛物线：toss=0/1 在手中，toss=0.5 最高。
            float up = TOSS_HEIGHT * (float) Math.sin(Math.PI * toss);
            if (up != 0.0F) {
                poseStack.translate(0.0F, up, 0.0F);
            }

            // 绕左右横轴（X）做上下翻转，枢轴在握把落点。
            float angle = flipDegrees(toss);
            if (angle != 0.0F) {
                poseStack.translate(0.0F, SPIN_PIVOT_Y, SPIN_PIVOT_Z);
                poseStack.mulPose(Axis.XP.rotationDegrees(angle));
                poseStack.translate(0.0F, -SPIN_PIVOT_Y, -SPIN_PIVOT_Z);
            }
        }
        XueyujihaiInspectAnimation.applyItem(poseStack);
    }

    /** 手部握持曲度：上抛阶段张开 0.28，落回后逐渐攥紧到 0.92。 */
    public static float handCurl() {
        if (!drawActive()) {
            return 0.92F;
        }
        float p = drawProgress();
        if (p < TOSS_FRACTION) {
            return 0.28F;
        }
        float k = (p - TOSS_FRACTION) / (1.0F - TOSS_FRACTION);
        return 0.28F + 0.64F * easeOutCubic(k);
    }
}
