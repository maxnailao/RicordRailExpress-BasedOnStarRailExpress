package org.agmas.noellesroles.game.apocalypse.client;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Act;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Era;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager.Knight;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.StringJoiner;

import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseCinematic.*;
import static org.agmas.noellesroles.game.apocalypse.client.ChronicleClient.*;

public final class ChronicleScreen extends Screen {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd").withZone(ZoneId.systemDefault());
    private static final int ROWS = 8;
    private static final int[] X = {42, 74, 256, 288, 104, 226, 165};
    private static final int[] Y = {216, 155, 155, 216, 90, 90, 63};
    private final Screen parent;
    private int scroll;

    public ChronicleScreen(Screen parent) {
        super(label("title"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void onClose() { minecraft.setScreen(parent); }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (snapshot == null) return false;
        scroll = Mth.clamp(scroll - (int) Math.signum(vertical), 0, Math.max(0, snapshot.history().size() - ROWS));
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        g.fillGradient(0, 0, width, height, 0xFF171726, SRETheme.OBSIDIAN_DEEP);
        float scale = Math.min(width / 568F, height / 302F);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(width / 2F - 278 * scale, height / 2F - 145 * scale, 0);
        pose.scale(scale, scale, 1);
        g.fillGradient(0, 0, 556, 290, 0xFF191923, SRETheme.OBSIDIAN);
        g.renderOutline(0, 0, 556, 290, SRETheme.BRASS);
        g.renderOutline(4, 4, 548, 282, 0xFF59442D);
        for (int x : new int[]{5, 551}) for (int y : new int[]{5, 285}) {
            diamond(g, x, y, 3, Mth.PI / 4, SRETheme.GILT);
            diamond(g, x, y, 1.5F, Mth.PI / 4, SRETheme.OBSIDIAN);
        }
        g.fill(16, 34, 540, 35, 0xFF6E5436);
        g.fill(330, 45, 331, 270, 0xFF6E5436);
        drawLabel(g, font, title, 80, 14, 1.1F, 138, SRETheme.GILT);
        drawLabel(g, font, Component.literal("ESC  ×"), 515, 15, 0.9F, 50, SRETheme.MUTED);
        var data = snapshot;
        if (data != null) {
            drawLabel(g, font, label("heading", data.cycleNumber(), data.currentAct().ordinal() + 1),
                    278, 12, 1.35F, 200, SRETheme.IVORY);
            seals(g, data);
            history(g, data.history());
        }
        pose.popPose();
        super.render(g, mx, my, partial);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        float scale = Math.min(width / 568F, height / 302F);
        if (button == 0 && Math.abs(x - width / 2F - 237 * scale) < 30 * scale
                && Math.abs(y - height / 2F + 126 * scale) < 12 * scale) {
            onClose();
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    private void seals(GuiGraphics g, ApocalypseChronicleSavedData data) {
        var poses=g.pose();
        poses.pushPose();
        poses.translate(165,210,0);
        poses.scale(1,142f/123,1);
        try (var v=ApocalypseVector2D.begin(g,false)) {
            v.glowRing(0,0,123,.8,Mth.PI,Mth.PI,144,0x99695237);
            v.ring(0,0,126,.4,Mth.PI,Mth.PI,144,0x775B492F);
            for (int i=0;i<=32;i++) {
                double a=Mth.PI*i/32;
                v.shard(129*Math.cos(a),-129*Math.sin(a),i%4==0 ? 4 : 2,-a,SRETheme.MUTED);
            }
        } finally {
            poses.popPose();
        }
        for (var seal : Knight.values()) {
            int i = seal.ordinal(), x = X[i], y = Y[i], radius = i < 4 ? 12 : 18;
            var entry = data.inscription(seal);
            seat(g, x, y, radius, entry != null);
            emblem(g, i, x, y, radius - 3, entry == null ? 0.28F : 1);
            int top = y + radius + 4;
            drawLabel(g, font, label(seal.id()), x, top, 0.95F, 62, entry == null ? DARK : SILVER);
            if (entry != null) {
                drawLabel(g, font, Component.literal(entry.carrierName()), x, top + 11, 1, 65, SRETheme.GILT);
                drawLabel(g, font, label("round", entry.roundIndex()), x, top + 22, 0.85F, 60, DARK);
            }
        }
        seat(g, 165, 63, 19, data.currentAct() == Act.ACT_3_SEVENTH_SEAL);
        emblem(g, 6, 165, 63, 15, data.currentAct() == Act.ACT_3_SEVENTH_SEAL ? 1 : 0.38F);
        int cracks = data.currentAct() == Act.ACT_2_DUALITY ? data.count(Act.ACT_2_DUALITY) : 0;
        try (var v=ApocalypseVector2D.begin(g,true)) {
            for (int i=0;i<cracks;i++) {
                int d=i==0 ? 1 : -1;
                v.glowSegment(165+9*d,63-16*d,165+3*d,63-7*d,.84,SILVER);
                v.glowSegment(165+3*d,63-7*d,165+7*d,63-6*d,.72,SILVER);
                v.glowSegment(165+7*d,63-6*d,165,63,.62,SILVER);
                v.glowSegment(165+3*d,63-7*d,165-d,63-11*d,.48,DARK);
            }
        }
        drawLabel(g, font, label("seventh"), 165, 87, 0.9F, 66, DARK);
        try (var v=ApocalypseVector2D.begin(g,false)) {
            v.disc(165,180,21,0xFF392D22,SRETheme.OBSIDIAN);
            v.starPolygon(165,180,24,0,4,1,.9,SRETheme.BRASS);
            v.glowRing(165,180,16,.62,0,Mth.TWO_PI,72,0xACCB9C60);
        }
        drawLabel(g, font, Component.literal("I".repeat(data.currentAct().ordinal() + 1)), 165, 174, 1.4F, 28, SRETheme.GILT);
        drawLabel(g, font, label("count", data.actAwakeningCount()), 165, 216, 1, 136, SILVER);
    }

    private static void seat(GuiGraphics g, int x, int y, int radius, boolean lit) {
        try (var v=ApocalypseVector2D.begin(g,false)) {
            int rim=lit ? SRETheme.GILT : 0xFF54493F;
            v.radialGlow(x,y,radius*1.55,lit ? 0x7DDD9752 : 0x65202233);
            v.disc(x,y,radius,lit ? 0xFF382C3C : 0xFF1B1C26,0xFF090914);
            v.glowRing(x,y,radius,.81,0,Mth.TWO_PI,72,rim);
            v.ring(x,y,radius-2,.45,0,Mth.TWO_PI,64,ApocalypseVector2D.fade(rim,.48));
        }
    }

    private void history(GuiGraphics g, List<ApocalypseChronicleSavedData.CycleRecord> records) {
        drawLabel(g, font, label("history"), 442, 47, 1.1F, 180, SRETheme.GILT);
        if (records.isEmpty()) drawLabel(g, font, label("empty"), 442, 153, 1, 185, DARK);
        scroll = Math.min(scroll, Math.max(0, records.size() - ROWS));
        for (int i = 0; i < ROWS && i + scroll < records.size(); i++) {
            var record = records.get(i + scroll);
            int y = 66 + 26 * i;
            g.fill(342, y, 538, y + 24, i % 2 == 0 ? 0xFF20202B : 0xFF191923);
            boolean dawn = record.era() == Era.DAWN;
            if (dawn) emblem(g, 6, 355, y + 12, 8, 1);
            else try (var v=ApocalypseVector2D.begin(g,true)) {
                for (int j=0;j<4;j++)
                    v.glowRing(355,y+12,7,1.12,j*Mth.HALF_PI,1.23,16,0xFF8A111D);
                v.shard(355,y+13,5,-1.19,0xFFFF8055);
            }
            drawLabel(g, font, label(dawn ? "dawn" : "ashes", record.cycle()), 407, y + 3, 0.95F, 81,
                    dawn ? 0xFFF7F4FF : 0xFFFF8055);
            drawLabel(g, font, Component.literal(DATE.format(Instant.ofEpochMilli(record.finishedAt()))),
                    496, y + 3, 0.9F, 76, DARK);
            StringJoiner names = new StringJoiner(" · ");
            for (Knight seal : Knight.values()) {
                var entry = record.seals().get(seal);
                if (entry != null) {
                    String name = entry.carrierName();
                    names.add(name.substring(0, name.offsetByCodePoints(0, Math.min(2, name.codePointCount(0, name.length())))));
                }
            }
            drawLabel(g, font, Component.literal(names.toString()), 450, y + 14, 0.85F, 166, SRETheme.MUTED);
        }
        if (records.size() > ROWS) {
            int y = 66 + 206 * scroll / records.size();
            g.fill(540, y, 542, y + 206 * ROWS / records.size(), SRETheme.BRASS);
        }
    }
}
