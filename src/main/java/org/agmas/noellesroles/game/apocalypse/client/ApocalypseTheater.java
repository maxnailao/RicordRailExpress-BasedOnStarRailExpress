package org.agmas.noellesroles.game.apocalypse.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseCinematic.tint;

public enum ApocalypseTheater {
    DAWN(0xffd479), JUDGE(0xff3048), FAMINE(0x9851ec);

    private final int color;

    ApocalypseTheater(int color) { this.color = color; }

    public static ApocalypseTheater forWinner(String id) {
        if (id == null) return null;
        return switch (id.substring(id.indexOf(':') + 1)) {
            case "seventh_seal_dawn" -> DAWN;
            case "sixth_seal_judgement" -> JUDGE;
            case "black_knight_famine" -> FAMINE;
            default -> null;
        };
    }

    public void backdrop(GuiGraphics g, float t, float alpha) {
        double w = g.guiWidth(), h = g.guiHeight(), x = w / 2, y = h * .36, r = h * .29;
        try (var v = ApocalypseVector2D.begin(g, true)) {
            if (this == DAWN) {
                v.godRays(x, y, h * .86, t * .08, 14, tint(color, alpha * .19f));
                for (int d : new int[]{-1, 1}) {
                    double radius = r * (1 + d * .12);
                    v.ring(x, y, radius, .75, 0, Math.TAU, 96, tint(color, alpha * .48f));
                    for (int i = 0; i < 64; i++) {
                        double a = t * d * .09 + i * Math.TAU / 64;
                        v.glowLine(x + radius * Math.cos(a), y + radius * Math.sin(a), a,
                                d * (i % 8 == 0 ? 7 : 2), .6, tint(color, alpha * .6f));
                    }
                }
            } else if (this == JUDGE) {
                v.glowRing(x, y, r, 4, 0, Math.TAU, 120, tint(color, alpha * .56f));
                v.godRays(x, y, r * 1.56, t * .13, 49, tint(color, alpha * .24f));
                for (int side : new int[]{-1, 1}) {
                    double last = 0;
                    for (int i = 1; i <= 42; i++) {
                        double dx = 4 + 13 * Math.abs(Math.sin(i * 87.2 + t * 2));
                        double edge = side < 0 ? 0 : w;
                        float pulse = .18f + .15f * Mth.sin(t * 3 + i * .4f);
                        v.glowSegment(edge - side * last, (i - 1) * h / 42, edge - side * dx, i * h / 42,
                                .85, tint(Math.sin(t * 3 + i * .34) * side > 0 ? color : 0x468aff, alpha * pulse));
                        last = dx;
                    }
                }
            } else {
                for (int i = 0; i < 16; i++) {
                    v.glowRing(x, y, r * (.23 + .064 * i), 1.4, .76 * i - t * (.54 - .018 * i),
                            3.7, 56, tint(color, alpha * (.36f - i * .014f)));
                }
            }
            for (int i = 0; i < 72; i++) {
                double p = (i * .618 + t * (.043 + .009 * (i % 5))) % 1;
                double px = (i * .381966 % 1) * w + Math.sin(i + p * 9) * (this == FAMINE ? 32 : 9);
                double py = h * (1 - p);
                int ink = tint(this == FAMINE && i % 3 == 0 ? 0xf7c268 : color,
                        alpha * .72f * (float)Math.sin(p * Math.PI));
                if (this == DAWN && i % 6 == 0) v.feather(px, py, 8, t + i, ink);
                else v.shard(px, py, 1.4 + i % 3, -1.6 + .4 * Math.sin(i + t), ink);
            }
        }
    }

    public void landing(GuiGraphics g, float x, float y, float p, float alpha) {
        if (p < 0 || p >= 1) return;
        try (var v = ApocalypseVector2D.begin(g, true)) {
            double r = 26 + 86 * (1 - (1 - p) * (1 - p));
            int ink = tint(color, alpha * (1 - p));
            v.glowRing(x, y, r, 1.8, 0, Math.TAU, 84, ink);
            if (this == DAWN) v.starPolygon(x, y, r, -Math.PI / 2, 7, 3, 1.2, ink);
            else if (this == JUDGE) v.sawGear(x, y, r, p, ink, tint(0x438aff, alpha * (1 - p)));
            else v.godRays(x, y, r * 1.4, -p, 23, ink);
        }
    }
}
