package io.wifi.starrailexpress.client;

/** 坐标以击杀点地面为原点，X 沿视野向右，Z 向远处。每一帧只生成当下的轮廓。 */
enum KnifeKillPattern {
    AMETHYST(0x552299), BLOODLETTER(0x920D36);

    static final int TICKS = 32;
    final int tint;

    KnifeKillPattern(int tint) {
        this.tint = tint;
    }

    enum Ink {
        VIOLET(0x6728D2, 1.0f), LILAC(0xCE78FF, .82f), ICE(0xF8E6FF, .56f),
        BONE(0xFFDFBD, .78f), WINE(0x83052A, 1.05f), RED(0xFF164E, .8f);

        final int rgb;
        final float size;

        Ink(int rgb, float size) {
            this.rgb = rgb;
            this.size = size;
        }
    }

    interface Dots {
        void put(Ink ink, double x, double y, double z);
    }

    void draw(int tick, Dots dots) {
        if (tick < 0 || tick >= TICKS) return;
        if (this == AMETHYST) scythe(tick, dots);
        else bloodletter(tick, dots);
    }

    private static double ease(double t) {
        t = Math.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static void scythe(int t, Dots dots) {
        // 镰光斜掠，双弧在两端相交。只画移动的弧段，短寿命粒子留下拖尾。
        if (t <= 12) {
            for (int i = 0; i <= 16; i++) {
                double u = (t + 1 - i / 4.0) / 10;
                if (u < 0 || u > 1) continue;
                double a = (u - .5) * 3.9;
                double x = Math.sin(a), z = -Math.cos(a);
                double y = 1.32 - .52 * x + .18 * z;
                dots.put(Ink.ICE, 1.22 * x, y, .66 * z);
                double width = .24 * Math.sin(Math.PI * u);
                dots.put(Ink.LILAC, (1.22 - width) * x, y + width, (.66 - width) * z);
            }
        }
        // 五束晶柱从地面扇形长出，尖端分面；由中央向外依次碎裂。
        for (int i = -2; i <= 2; i++) {
            int start = 4 + Math.abs(i) * 2;
            if (t < start) continue;
            double height = 2.15 - .45 * Math.abs(i);
            double z = (i & 1) == 0 ? .18 : -.16;
            int age = t - start;
            if (age < 14) {
                double growth = ease((age + 1) / 8.0);
                for (int k = 0; k <= 6; k++) {
                    double u = (k + (t % 3) / 3.0) / 7;
                    double x = i * (.21 + .22 * u * growth);
                    double y = .04 + u * height * growth;
                    double width = .14 * Math.min(1, (1 - u) * 3) * growth;
                    dots.put(Ink.VIOLET, x - width, y, z);
                    dots.put(k >= 5 ? Ink.ICE : Ink.LILAC, x + width, y, z);
                }
                dots.put(Ink.ICE, i * (.21 + .22 * growth), .04 + height * growth, z);
            } else {
                double p = (age - 14) / 10.5;
                for (int k = 0; k < 6; k++) {
                    double a = k * 2.4 + i;
                    double y = height * (.55 + .08 * k) + p * (1.2 + .24 * k) - 4.2 * p * p;
                    if (y > 0) dots.put(k % 3 == 0 ? Ink.ICE : Ink.LILAC,
                            i * .43 + Math.cos(a) * p, y, z + Math.sin(a) * p);
                }
            }
        }
    }

    private static void bloodletter(int t, Dots dots) {
        // 白骨作根，四枚血钩依次从地面勾起，弯向同一颗血珠。
        for (int i = 0; i < 4; i++) {
            int age = t - 2 * i;
            if (age < 0) continue;
            double a = .12 + i * Math.PI / 2;
            double growth = ease((age + 1) / 9.0);
            double close = ease((t - 11) / 7.0);
            double drain = ease((t - 17) / 8.0);
            for (int k = 0; k <= 16; k++) {
                double u = growth * k / 16;
                if (u < drain || drain >= 1) continue;
                double r = .59 + .32 * Math.sin(Math.PI * u) - (.18 + .41 * close) * u * u;
                double y = .06 + (1.74 - .42 * close) * u + .34 * Math.sin(Math.PI * u);
                double angle = a + .34 * u;
                double x = Math.cos(angle), z = Math.sin(angle);
                dots.put(u < .24 ? Ink.BONE : Ink.WINE, r * x, y, r * z);
                if (k % 2 == 0) {
                    double edge = r - .13 * (1 - u);
                    dots.put(u < .24 ? Ink.BONE : Ink.RED, edge * x, y + .04, edge * z);
                }
            }
        }
        // 收束时红珠内旋，最后沿骨根回落，留下血色余烬。
        if (t < 14) return;
        double p = ease((t - 14) / 12.0);
        double drop = ease((t - 25) / 6.0);
        for (int i = 0; i < 18; i++) {
            double a = i * 2.4 + .44 * t;
            double r = (1 - p) * (.54 + .3 * Math.sin(i)) + .09 + drop * .22;
            double y = 1.38 - drop * 1.25 + (.42 - .34 * p) * Math.cos(i * 1.7);
            dots.put(i % 3 == 0 ? Ink.WINE : Ink.RED, r * Math.cos(a), y, r * Math.sin(a));
        }
    }
}
