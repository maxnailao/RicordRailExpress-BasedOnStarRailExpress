package org.agmas.noellesroles.game.apocalypse.client;

import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.apocalypse.ApocalypseCinematicPayload;

final class ApocalypseCinematic {
    static final long DURATION_MS = 4800;
    private static final int DOCK_HEIGHT = 38;
    private static final int GOLD = 0xFFFFDA96;

    private final ApocalypseCinematicPayload event;
    private final Component name;
    private final Component heading;
    private final Component motto;
    private final ResourceLocation flag;
    private final int knight;
    private final int accent;
    private final long startedAt;

    ApocalypseCinematic(ApocalypseCinematicPayload event, Component name, ResourceLocation flag, int knight, long startedAt) {
        this.event = event;
        this.name = name;
        this.flag = flag;
        this.knight = knight;
        this.startedAt = startedAt;
        accent = ApocalypseClient.SEAL_COLORS[knight];
        heading = Component.translatable("apocalypse.cinematic.stage." + Mth.clamp(event.stage(), 1, 6));
        motto = Component.translatable("apocalypse.cinematic.motto." + event.knight());
    }

    long elapsed() {
        return Util.getMillis() - startedAt;
    }

    void render(GuiGraphics graphics, Font font, int dockY) {
        long time = elapsed();
        if (time < 0 || time >= DURATION_MS) return;

        int centerX = graphics.guiWidth() / 2;
        int height = graphics.guiHeight();
        float layoutScale = Mth.clamp(height / 360F, 0.45F, 1F);
        float burstY = Math.min(height * 0.34F, height * 0.5F - 8F - 73F * layoutScale);
        int halfWidth = Math.min(centerX - 10, Math.max(94,
                (Math.max(font.width(name), font.width(heading)) + 55) / 2));
        if (halfWidth < 34) return;

        float dock = ease(unit((time - 1600F) / 550F));
        float visibility = (1F - ease(unit((time - 4100F) / 700F))) * ease(unit(time / 120F));
        float ornament = visibility * (1F - dock);
        if (dock > 0F) {
            int panelHalf = Mth.ceil(halfWidth * Mth.lerp(dock, 0.70F, 1F));
            drawBadge(graphics, centerX, panelHalf, Mth.lerp(dock, burstY + 10F, dockY), visibility * dock);
        }
        if (ornament > 0.01F) {
            drawHalo(graphics, centerX, burstY, layoutScale, time, ornament);
            drawShards(graphics, centerX, burstY, layoutScale, time, ornament);
        }

        float flagX = Mth.lerp(dock, centerX, centerX - halfWidth + 16);
        float flagY = Mth.lerp(dock, burstY, dockY + DOCK_HEIGHT * 0.5F);
        float slam = Mth.lerp(ease(unit((time - 70F) / 250F)), 3.2F, 2.4F);
        drawFlag(graphics, flagX, flagY, Mth.lerp(dock, slam * layoutScale, 1.03F), visibility);

        float labelX = Mth.lerp(dock, centerX, centerX + 10F);
        int textWidth = halfWidth * 2 - 43;
        float nameY = Mth.lerp(dock, burstY + 31F * layoutScale, dockY + 4);
        float nameScale = Mth.lerp(dock, 1.65F * layoutScale, 1F);
        float availableWidth = Mth.lerp(dock, centerX * 2F - 20F, textWidth);
        drawLabel(graphics, font, name, labelX, nameY, nameScale, availableWidth,
                tint(SRETheme.blendColors(accent, 0xFFFFF5E4, 0.34F), visibility));
        if (time > 300 && time < 1100) {
            float sweep = (time - 300F) / 800F;
            float halfName = Math.min(availableWidth, font.width(name) * nameScale) * 0.5F;
            int glintX = Math.round(labelX + Mth.lerp(sweep, -halfName - 10F, halfName + 10F));
            graphics.enableScissor(glintX - 6, (int) nameY - 1,
                    glintX + 7, Mth.ceil(nameY + font.lineHeight * nameScale + 1));
            drawLabel(graphics, font, name, labelX, nameY, nameScale, availableWidth,
                    tint(knight == 4 ? 0xFFFFF6E0 : 0xFFFFF3DA, visibility * Mth.sin(sweep * Mth.PI)));
            graphics.disableScissor();
        }
        drawLabel(graphics, font, heading, labelX, Mth.lerp(dock, burstY + 51F * layoutScale, dockY + 15),
                Mth.lerp(dock, layoutScale, 0.78F), Math.max(20F, textWidth), tint(knight >= 4 ? 0xD8DCE6 : GOLD, visibility));
        if (ornament > 0.02F) {
            drawLabel(graphics, font, motto, centerX, burstY + 65F * layoutScale, layoutScale,
                    centerX * 2F - 24F, tint(0xFFFFECE0, ornament));
        }
        drawSeals(graphics, labelX, burstY, layoutScale, time, dock, dockY, visibility);
    }

    private void drawBadge(GuiGraphics graphics, int center, int halfWidth, float top, float opacity) {
        int x = center - halfWidth;
        int end = center + halfWidth;
        int y = Math.round(top);
        int bottom = y + DOCK_HEIGHT;
        try (var v=ApocalypseVector2D.begin(graphics,false)) {
            v.quad(x+2,y,end-2,y,end-2,bottom,x+2,bottom,tint(0x201625,opacity*.94f),tint(0x100D17,opacity*.84f));
        }
        int trim = tint(knight >= 4 ? 0xD8DCE6 : accent, opacity * 0.76F);
        int inner = tint(knight >= 4 ? 0x8C93A3 : accent, opacity * 0.28F);
        try (var v=ApocalypseVector2D.begin(graphics,true)) {
            v.segment(x+5,y,end-5,y,.74,trim);
            v.segment(x+5,bottom,end-5,bottom,.74,trim);
            for (int side=-1;side<=1;side+=2) {
                int edge=center+side*(halfWidth-2);
                v.segment(edge,y+4,edge,bottom-4,.7,inner);
                v.glowSegment(edge,y+4,edge-side*4,y,.86,trim);
                v.glowSegment(edge,bottom-4,edge-side*4,bottom,.86,trim);
                v.shard(edge-side*8,y+2,12,side<0 ? 0 : Mth.PI,tint(accent,opacity));
            }
        }
    }

    private void drawHalo(GuiGraphics graphics, float x, float y, float scale, long time, float opacity) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0F);
        pose.scale(scale, scale, 1F);
        float rotation = time * 0.0018F;
        int rim = tint(accent, opacity * 0.74F);
        int glow = tint(accent, opacity * 0.23F);
        switch (knight) {
            case 4, 5 -> {
                try (var v = ApocalypseVector2D.begin(graphics,true)) {
                    v.radialGlow(0,0,54,glow);
                    if (knight==4) {
                        v.godRays(0,0,61,rotation*.21,16,glow);
                        v.octagram(0,0,35,rotation*.45,rim);
                        v.octagram(0,0,27,-rotation*.45,tint(0xFFE3A3,opacity*.68f));
                        v.glowRing(0,0,30,.68,0,Mth.TWO_PI,96,rim);
                    } else {
                        int blue=tint(0x2E7BFF,opacity);
                        v.sawGear(0,0,39,(time/300)*Mth.PI/6,rim,blue);
                        double tilt=.39*Math.cos(time*.011)*Math.exp(-time*.003);
                        v.metallicScale(0,-9,25,tilt,0,tint(0xFFBE87,opacity),blue);
                    }
                }
            }
            default -> {
                try (var v=ApocalypseVector2D.begin(graphics,true)) {
                    v.radialGlow(0,0,49,glow);
                    v.glowRing(0,0,33,.74,rotation,Mth.TWO_PI,72,rim);
                    switch (knight) {
                        case 0 -> {
                            v.starPolygon(0,0,30,rotation,6,2,.94,rim);
                            v.starPolygon(0,0,25,-rotation,6,1,.77,rim);
                        }
                        case 1 -> {
                            float slide=14*(1-ease(unit(time/380f)));
                            v.glowSegment(-37,19+slide,37,-19+slide,1.6,rim);
                            v.glowSegment(-33,-22-slide,34,20-slide,1.3,tint(GOLD,opacity));
                        }
                        case 2 -> v.starPolygon(0,0,26+10*(1-ease(unit(time/490f))),rotation,13,5,.78,rim);
                        case 3 -> {
                            v.starPolygon(0,0,30,rotation*.4,4,1,.9,rim);
                            v.godRays(0,0,36,-rotation*.25,8,rim);
                        }
                    }
                }
            }
        }
        pose.popPose();
    }

    private void drawShards(GuiGraphics graphics, float x, float y, float scale, long time, float opacity) {
        if (knight >= 4) {
            float t = unit(time/1450f);
            try (var v=ApocalypseVector2D.begin(graphics,true)) {
                for (int i=0;i<16;i++) {
                    double a=i*Math.PI/8+t*(knight==4 ? 1.42 : .25);
                    double r=22+54*Math.sin(t*Math.PI/2);
                    double px=x+scale*(Math.cos(a)*r+(knight==5 ? 110*t-55 : 0));
                    double py=y+scale*(Math.sin(a)*r*.67+(knight==5 ? 96*t-48 : -59*t));
                    int ink=tint(knight==4 ? 0xFFE3A3 : i%2==0 ? 0xC81E32 : 0x2E7BFF,opacity*(1-t*t));
                    if (knight==4) v.feather(px,py,scale*(11+i%4*2),a-1.2,ink);
                    else v.shard(px,py,scale*(11+i%5*3),.82+.33*Math.cos(a),ink);
                }
            }
            return;
        }
        float split = unit((time - 150F) / 400F);
        if (split >= 1F) return;
        float flight = 1F - (1F - split) * (1F - split);
        for (int index = 0; index < 10; index++) {
            float angle = index * Mth.TWO_PI / 10F;
            float radius = (18F + flight * (33F + index % 3 * 9F)) * scale;
            float px = x + Mth.cos(angle) * radius;
            float py = y + Mth.sin(angle) * radius * 0.72F + flight * flight * 8F;
            try (var v=ApocalypseVector2D.begin(graphics,true)) {
                v.shard(px,py,(10+index%3)*scale,angle+flight,tint(index%3==0 ? GOLD : accent,opacity*(1-split)));
            }
        }
    }

    private void drawSeals(GuiGraphics graphics, float x, float y, float scale, long time, float dock, int dockY, float opacity) {
        if (knight >= 4) {
            float cy=Mth.lerp(dock,y-47*scale,dockY+30);
            try (var v=ApocalypseVector2D.begin(graphics,true)) {
                int silver=tint(0x8C93A3,opacity);
                v.segment(x-51,cy,x+51,cy,.6,tint(0x8C93A3,.45f*opacity));
                for (int i=0;i<4;i++) {
                    float cx=x+(i<2 ? i-4 : i+1)*11;
                    v.starPolygon(cx,cy,3,0,4,1,.56,silver);
                    v.radialGlow(cx,cy,3,tint(ApocalypseClient.SEAL_COLORS[i],opacity*.55f));
                }
                for (int i=4;i<6;i++) {
                    float cx=x+(i==4 ? -17 : 17);
                    float a=opacity*((event.revealedMask() & 1<<i)!=0 ? 1 : .26f);
                    int ink=tint(ApocalypseClient.SEAL_COLORS[i],a);
                    if (i==4) v.octagram(cx,cy,5.1,0,ink);
                    else v.sawGear(cx,cy,5.6,0,ink,tint(0x2E7BFF,a));
                    if (i==knight && time<600) v.radialGlow(cx,cy,15,tint(ink,a*Mth.sin(time*Mth.PI/600)));
                }
                v.starPolygon(x,cy-1,5.5,-Mth.HALF_PI,7,3,.55,silver);
            }
            return;
        }
        float spread = ease(unit((time - 70F) / 420F));
        for (int index = 0; index < 4; index++) {
            float slot = index - 1.5F;
            float atX = x + slot * Mth.lerp(dock, 16F * scale * spread, 10F);
            float atY = Mth.lerp(dock, y - (37F - slot * slot * 3.5F) * scale * spread, dockY + 30);
            float size = Mth.lerp(dock, 6F * scale, 3.0F);
            boolean lit = (event.revealedMask() & (1 << index)) != 0;
            int color = lit ? ApocalypseClient.SEAL_COLORS[index] : 0xFF524756;
            float flare = index == knight ? 1F - unit(Math.abs(time - 320F) / 260F) : 0F;
            try (var v=ApocalypseVector2D.begin(graphics,true)) {
                v.radialGlow(atX,atY,size+10*flare,tint(color,opacity*(.3f+.7f*flare)));
                v.starPolygon(atX,atY,size,0,4,1,.9,tint(color,opacity));
                if (lit) v.shard(atX,atY,size,-Mth.HALF_PI,tint(GOLD,opacity));
            }
        }
    }

    private void drawFlag(GuiGraphics graphics, float x, float y, float scale, float opacity) {
        if (flag == null || opacity < 0.025F) return;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0F);
        pose.scale(scale, scale, 1F);
        graphics.setColor(1F, 1F, 1F, opacity);
        graphics.blitSprite(flag, -7, -8, 14, 17);
        graphics.setColor(1F, 1F, 1F, 1F);
        pose.popPose();
    }

    static void drawLabel(GuiGraphics graphics, Font font, Component text, float x, float y,
            float scale, float maxWidth, int color) {
        if ((color >>> 24) < 8) return;
        float fitted = Math.min(scale, maxWidth / Math.max(1, font.width(text)));
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0F);
        pose.scale(fitted, fitted, 1F);
        graphics.drawCenteredString(font, text, 0, 0, color);
        pose.popPose();
    }

    static void emblem(GuiGraphics g, float x, float y, float radius, int count, float angle, int first, int second) {
        try (var v=ApocalypseVector2D.begin(g,true)) {
            if (count==8) v.octagram(x,y,radius,angle,first);
            else v.sawGear(x,y,radius,angle,first,second);
        }
    }

    static void diamond(GuiGraphics graphics, float x, float y, float size, float rotation, int color) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0F);
        pose.mulPose(Axis.ZP.rotation(rotation));
        pose.scale(size, size, 1F);
        graphics.fill(-1, -1, 1, 1, color);
        pose.popPose();
    }

    static void line(GuiGraphics graphics, float x1, float y1, float x2, float y2, int width, int color) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x1, y1, 0F);
        pose.mulPose(Axis.ZP.rotation((float) Math.atan2(y2 - y1, x2 - x1)));
        int length = Mth.ceil((float) Math.hypot(x2 - x1, y2 - y1));
        graphics.fill(0, -width / 2, length, (width + 1) / 2, color);
        pose.popPose();
    }

    static int tint(int rgb, float opacity) {
        return (Math.round(unit(opacity) * 255F) << 24) | (rgb & 0xFFFFFF);
    }

    private static float unit(float value) {
        return Mth.clamp(value, 0F, 1F);
    }

    private static float ease(float t) {
        return t < 0.5F ? 4F * t * t * t : 1F - (float) Math.pow(-2F * t + 2F, 3) / 2F;
    }
}
