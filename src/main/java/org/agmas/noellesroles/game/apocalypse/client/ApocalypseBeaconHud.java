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

    static void clear() { active.clear(); }

    static void add(int id, String kind, Vec3 position, int duration) {
        active.put(id, new Beacon(kind, position, Util.getMillis() + duration * 50L));
    }

    static void render(GuiGraphics g, Minecraft mc) {
        long now = Util.getMillis();
        active.values().removeIf(b -> now >= b.end);
        var cam = mc.gameRenderer.getMainCamera();
        int cx = g.guiWidth()/2, cy = g.guiHeight()/2;
        double focal = cy / Math.tan(Math.toRadians(mc.options.fov().get() * .5));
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
            boolean siren = b.kind.equals("siren");
            int color = tint(siren ? now/100%2 == 0 ? 0xC81E32 : 0x2E7BFF :
                    b.kind.equals("broken") ? 0x8C93A3 : b.kind.equals("risen") ? 0xFFF6E0 : 0xF4C860, alpha);
            if (b.kind.equals("broken")) {
                line(g, px-4, py-4, px+4, py+4, 1, color);
                line(g, px+4, py-4, px-4, py+4, 1, color);
            } else if (siren) diamond(g, px, py, 3, Mth.PI/4, color);
            else emblem(g, px, py, 4, 8, 0, color, color);
            g.drawCenteredString(mc.font, Math.round(delta.length())+"m", (int)px, (int)py+6, color);
        }
    }
}
