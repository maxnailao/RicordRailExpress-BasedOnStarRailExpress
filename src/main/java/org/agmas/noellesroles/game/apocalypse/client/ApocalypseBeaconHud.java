package org.agmas.noellesroles.game.apocalypse.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseCinematic.*;

final class ApocalypseBeaconHud {
    private record Beacon(String kind, Vec3 position, long end) {}
    private static final Map<Integer, Beacon> active = new HashMap<>();

    static void removePreview() { active.remove(-1); }

    static void clear() { active.clear(); }

    static void add(int id, String kind, Vec3 position, int duration) {
        active.put(id, new Beacon(kind, position, Util.getMillis() + duration * 50L));
    }

    static void render(GuiGraphics g, Minecraft mc, int headerBottom, int cardTop) {
        long now = Util.getMillis();
        active.values().removeIf(b -> now >= b.end);
        var cam = mc.gameRenderer.getMainCamera();
        int cx = g.guiWidth()/2, cy = g.guiHeight()/2;
        double focal = cy / Math.tan(Math.toRadians(mc.options.fov().get() * .5));
        var occupied = new java.util.ArrayList<org.joml.Vector2f>();
        for (var b : active.values()) {
            var delta = b.position.add(0, 2, 0).subtract(cam.getPosition());
            var view = delta.toVector3f().rotate(new org.joml.Quaternionf(cam.rotation()).conjugate());
            double x = view.x, y = -view.y;
            if (view.z >= 0) x = Math.copySign(Math.max(.5, Math.abs(x)), x);
            double edge = Math.hypot(x/(cx-23), y/(cy-28));
            double projection = Math.max(edge, -view.z/focal);
            if (projection < .001) continue;
            float px = cx + (float)(x/projection), py = cy + (float)(y/projection);
            float alpha = Math.min(1f, (b.end-now)/250f) * Mth.clamp((float)(edge/projection)*2-.8f, 0, 1);
            if (alpha < .03f) continue;
            if (Math.abs(px-cx)<127) py=Math.max(py,headerBottom+19);
            if (px>2*cx-154) py=Math.min(py,cardTop-24);
            if (Math.abs(px-cx)<114) py=Math.min(py,2*cy-81);
            for (var mark:occupied) {
                if (Math.abs(px-mark.x)<40 && Math.abs(py-mark.y)<41)
                    px=Mth.clamp(mark.x+(px<cx ? 41 : -41),22,2*cx-22);
            }
            occupied.add(new org.joml.Vector2f(px,py));
            boolean siren = b.kind.equals("siren");
            int color = tint(siren ? now/100%2 == 0 ? 0xC81E32 : 0x2E7BFF :
                    b.kind.equals("broken") ? 0x8C93A3 : b.kind.equals("risen") ? 0xFFF6E0 : 0xF4C860, alpha);
            double angle=Math.atan2(y,x), u=Math.cos(angle), v=Math.sin(angle);
            float pulse=.5f+.5f*Mth.sin((now%1800)*Mth.TWO_PI/1800);
            try (var pen=ApocalypseVector2D.begin(g,false)) {
                pen.radialGlow(px,py,17+pulse*3,ApocalypseVector2D.fade(color,.68));
                pen.disc(px,py,10,tint(0x262433,alpha),tint(0x090815,.94f*alpha));
                pen.glowRing(px,py,10,.69,angle+.3,Mth.TWO_PI-.6,48,color);
                pen.quad(px+11*u-3*v,py+11*v+3*u,px+11*u+3*v,py+11*v-3*u,
                        px+17*u,py+17*v,px+17*u,py+17*v,color,tint(0xFFF6EA,alpha));
                if (b.kind.equals("broken")) {
                    pen.glowSegment(px-4,py-4,px+4,py+4,1,color);
                    pen.glowSegment(px+4,py-4,px-4,py+4,1,color);
                } else if (siren) {
                    pen.shard(px,py,6,-Mth.HALF_PI,tint(0xFF2649,alpha));
                    pen.shard(px,py,6,Mth.HALF_PI,tint(0x388FFF,alpha));
                    pen.starPolygon(px,py,6,0,4,1,.62,color);
                } else pen.octagram(px,py,6,now%9000*Mth.TWO_PI/9000,color);
            }
            drawLabel(g,mc.font,net.minecraft.network.chat.Component.literal(Math.round(delta.length())+"m"),
                    px,py+(v>.45 ? -21 : 12),.86f,40,tint(0xF5F5FF,alpha));
        }
    }
}
