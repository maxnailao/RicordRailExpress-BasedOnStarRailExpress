package io.wifi.starrailexpress.client;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 右手切刀。屏幕原点在准星，+Y 向上，+Z 朝玩家，位移按画面高度标定。 */
public final class BloodletterPose {
    public static final float END = 1.40f;
    private static final float DEG = (float) Math.PI / 180;
    private static final Vector3f GRIP = new Vector3f(8, 8.32f, 8);

    public record Frame(Matrix4f blade, Matrix4f palm, Matrix4f hand, Matrix4f arm,
                        float curl, float spread) {}

    private BloodletterPose() {}

    // 从刀柄进入画面算起。刀长轴投影角从画面向右开始计，俯仰正值朝镜头。
    // 秒    握点X    Y     长轴角   俯仰  绕柄滚转   像素大小   臂角    翻腕
    private static final float[][] DRAW = {
        {0,    .690f,-.642f, -32,  0,  62, .031f,  65, 120},
        {.060f,.469f,-.224f, -23,  0,  80, .030f,  65, 120},
        {.129f,.366f,-.049f, -10,  0, 113, .029f,  66, 120},
        {.186f,.339f, .031f,   1,  0, 178, .028f,  68, 120},
        {.241f,.345f, .035f,  11,  0, 231, .028f,  69, 135},
        {.285f,.351f,-.016f,   8,  0, 267, .028f,  70, 155},
        {.315f,.283f,-.075f,  -5,  0, 259, .027f,  67, 167},
        {.362f,.146f,-.205f,   0, -7, 194, .024f,  64, 184},
        {.411f,.101f,-.151f,  20, -9, 159, .024f,  58, 188},
        {.500f,.111f,-.142f,  21,-10, 161, .024f,  57, 188},
        {.612f,.132f,-.174f,  21, -8, 163, .024f,  60, 186},
        {.686f,.168f,-.218f,  27,-21, 171, .024f,  67, 172},
        {.742f,.154f,-.337f,  35,-72, 162, .025f,  72, 145},
        {.790f,.028f,-.414f, -52,-62, 132, .026f,  57, 111},
        {.845f,-.095f,-.301f,-87,-16,  96, .027f,  40,  45},
        {.898f,-.106f,-.195f,-98, -3,  93, .028f,  30,  16},
        {.967f,-.028f,-.154f,-137, 0,  96, .030f,  17,   1},
        {1.04f,.193f,-.162f,-172,  0,  89, .031f,   8, -12},
        {1.09f,.337f,-.184f,-177, -7,  97, .031f,   2,  -7},
        {1.145f,.491f,-.240f,-160,-12,136, .030f,  16,   6},
        {1.210f,.521f,-.257f,-136,-20,160, .026f,  39,  29},
        {1.282f,.455f,-.208f,-143,-16,153, .026f,  35,  22},
        // 模型 +Y 从柄指向刀身，+Z 从骨脊指向红刺。收势时两轴都要远离镜头。
        {END,   .466f,-.220f,-140,-18,155, .026f,  36,  24}
    };

    private static float ease(float a, float b, float t) {
        float f = Math.clamp((t - a) / (b - a), 0f, 1f);
        return f * f * (3 - 2 * f);
    }

    // 用相邻斜率的调和平均保持单调，避免在连续的翻腕关键帧上反复刹停。
    private static float tangent(int i, int column) {
        if (i == 0 || i == DRAW.length - 1) return 0;
        float[] a = DRAW[i - 1], b = DRAW[i], c = DRAW[i + 1];
        float before = (b[column] - a[column]) / (b[0] - a[0]);
        float after = (c[column] - b[column]) / (c[0] - b[0]);
        return before * after <= 0 ? 0 : 2 * before * after / (before + after);
    }

    private static float value(int i, int column, float t) {
        float[] a = DRAW[i], b = DRAW[i + 1];
        float dt = b[0] - a[0], u = (t - a[0]) / dt;
        return a[column] + (b[column] - a[column]) * u * u * (3 - 2 * u)
                + dt * u * (1 - u) * ((1 - u) * tangent(i, column) - u * tangent(i + 1, column));
    }

    public static Frame sample(float t, Matrix4f display) {
        t = Math.clamp(t, 0, END);
        int i = 0;
        while (i + 2 < DRAW.length && t > DRAW[i + 1][0]) i++;
        float x = value(i, 1, t), y = value(i, 2, t);
        float heading = value(i, 3, t), pitch = value(i, 4, t), roll = value(i, 5, t);
        float size = value(i, 6, t), armAngle = value(i, 7, t), wrist = value(i, 8, t);

        // 在原 display 下对齐握点，滚转绕模型的 Y 轴。整刀、护圈和血刃始终是同一刚体。
        Matrix4f blade = new Matrix4f().rotateZ((heading - 90) * DEG).rotateX(pitch * DEG)
                .rotateY(roll * DEG).rotateY(180 * DEG).rotateX(8 * DEG)
                .scale(size * 16 / .82f).mul(display);
        Vector3f g = blade.transformPosition(new Vector3f(GRIP).div(16));
        blade.translateLocal(x - g.x, y - g.y, -g.z);

        // 右手从画外横抓。扣住后，手和刀共用握点，翻腕松指、接稳后回到猩红之爪的半握姿态。
        float reach = 1 - ease(.258f, .319f, t);
        float show = ease(.70f, .86f, t) * (1 - ease(1.11f, 1.205f, t));
        float curl = .15f + .8f * ease(.29f, .349f, t) - .65f * show - .45f * ease(1.21f, END, t);
        float spread = 1 - ease(.312f, .365f, t) + show;
        Matrix4f palm = new Matrix4f().translation(x + .81f * reach, y - .14f * reach, 0);
        // 按猩红之爪的手模与物品显示比例（0.75 / 0.55）换算到血刀的模型像素。
        // 沿握柄压住四指，拇指留在护圈内；随刀柄俯仰，避免回收时整只手绕柄翻面。
        float settle = ease(1.09f, 1.21f, t);
        float handSize = size * (.75f / .55f);
        Matrix4f hand = new Matrix4f(palm)
                .rotateZ((heading + 180 - 8 * settle) * DEG)
                .rotateY((pitch - 29 * settle) * DEG)
                .rotateX((wrist - 32 * settle) * DEG)
                .scale(handSize).translate(-.35f, -2.4f, .4f);
        Matrix4f arm = forearm(palm, armAngle, handSize);

        return new Frame(blade, palm, hand, arm, curl, spread);
    }

    private static Matrix4f forearm(Matrix4f wrist, float angle, float width) {
        return new Matrix4f(wrist).rotateZ(angle * DEG).rotateX(-19 * DEG)
                .translate(0, -.045f, -.024f).scale(width, .075f, width);
    }
}
