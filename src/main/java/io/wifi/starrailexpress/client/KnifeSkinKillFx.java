package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import io.wifi.starrailexpress.event.KnifeSkinKillEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.EnumMap;

/** 一个单播通知同时驱动击杀点粒子和本地屏幕染色，不在服务端生成世界粒子。 */
public final class KnifeSkinKillFx {
    private static final ArrayDeque<Strike> ACTIVE = new ArrayDeque<>();
    private static final EnumMap<KnifeKillPattern.Ink, DustParticleOptions> DUST =
            new EnumMap<>(KnifeKillPattern.Ink.class);

    private KnifeSkinKillFx() {}

    public static void register() {
        for (var ink : KnifeKillPattern.Ink.values()) {
            var color = new Vector3f(ink.rgb >> 16, (ink.rgb >> 8) & 255, ink.rgb & 255).div(255f);
            DUST.put(ink, new DustParticleOptions(color, ink.size));
        }
        CustomParticleHandlers.register(KnifeSkinKillEvents.AMETHYST,
                (level, pos, ticks, params) -> start(level, pos, KnifeKillPattern.AMETHYST));
        CustomParticleHandlers.register(KnifeSkinKillEvents.BLOODLETTER,
                (level, pos, ticks, params) -> start(level, pos, KnifeKillPattern.BLOODLETTER));
        ClientTickEvents.END_CLIENT_TICK.register(KnifeSkinKillFx::tick);
    }

    private static void start(ClientLevel level, Vec3 origin, KnifeKillPattern pattern) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || level != client.level) return;
        // 固定击杀瞬间的朝向，玩家转身后晶簇和血钩仍留在原地。
        Vec3 delta = origin.subtract(client.player.position());
        Vec3 forward = new Vec3(delta.x, 0, delta.z).normalize();
        if (forward.lengthSqr() < .5) forward = new Vec3(0, 0, 1);
        if (ACTIVE.size() >= 4) ACTIVE.removeFirst();
        ACTIVE.addLast(new Strike(level, origin, forward, pattern));
    }

    // 最后一刀可能和胜负结算同帧。短效动画自行到期，切换世界时才提前结束。
    private static void tick(Minecraft client) {
        if (ACTIVE.isEmpty()) return;
        if (client.player == null || ACTIVE.getLast().level != client.level) {
            ACTIVE.clear();
            return;
        }
        if (client.isPaused()) return;
        var density = client.options.particles().get();
        var it = ACTIVE.iterator();
        while (it.hasNext()) {
            Strike s = it.next();
            if (s.level != client.level || s.age >= KnifeKillPattern.TICKS) {
                it.remove();
                continue;
            }
            if (density != ParticleStatus.MINIMAL) {
                s.reduced = density == ParticleStatus.DECREASED;
                s.pattern.draw(s.age, s);
            }
            s.age++;
        }
    }

    // 连杀时以最新一次为准，避免多层染色叠加遮挡视线。
    public static void renderTint(GuiGraphics gui) {
        Strike s = ACTIVE.peekLast();
        Minecraft client = Minecraft.getInstance();
        if (s == null || client.options.hideGui || client.level != s.level || client.player == null) return;
        float fade = 1 - s.age / (float) KnifeKillPattern.TICKS;
        int alpha = (int) (96 * fade * fade);
        if (alpha == 0) return;
        int edge = (alpha << 24) | s.pattern.tint;
        int center = ((alpha / 3) << 24) | s.pattern.tint;
        int w = gui.guiWidth(), h = gui.guiHeight();
        gui.fillGradient(0, 0, w, h / 2, edge, center);
        gui.fillGradient(0, h / 2, w, h, center, edge);
    }

    private static final class Strike implements KnifeKillPattern.Dots {
        final ClientLevel level;
        final Vec3 origin;
        final Vec3 forward;
        final KnifeKillPattern pattern;
        int age;
        boolean reduced;
        int emitted;

        Strike(ClientLevel level, Vec3 origin, Vec3 forward, KnifeKillPattern pattern) {
            this.level = level;
            this.origin = origin;
            this.forward = forward;
            this.pattern = pattern;
        }

        @Override
        public void put(KnifeKillPattern.Ink ink, double x, double y, double z) {
            if (reduced && (++emitted % 3 == 0)) return;
            var particle = Minecraft.getInstance().particleEngine.createParticle(DUST.get(ink),
                    origin.x - forward.z * x + forward.x * z, origin.y + y,
                    origin.z + forward.x * x + forward.z * z, 0, 0, 0);
            if (particle != null) {
                particle.setParticleSpeed(0, 0, 0);
                particle.setLifetime(3);
            }
        }
    }
}
