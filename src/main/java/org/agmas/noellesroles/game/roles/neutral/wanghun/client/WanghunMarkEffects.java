package org.agmas.noellesroles.game.roles.neutral.wanghun.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRules;
import org.joml.Vector3f;
import java.util.UUID;

/** 仅本地亡魂收到的烙印仪式，粒子从目标周身收束成头顶血印。 */
public final class WanghunMarkEffects {
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(.83F, .055F, .16F), .8F);
    private static UUID target;
    private static long start;
    private WanghunMarkEffects() {}
    public static boolean active() { return target != null; }
    public static void clear() { target = null; start = 0; }
    static void receive(CompoundTag tag) {
        var client = Minecraft.getInstance();
        if (client.player == null || !client.player.getUUID().equals(tag.getUUID("owner"))) return;
        target = tag.getUUID("target"); start = tag.getLong("tick");
    }
    static void tick(Minecraft client) {
        if (target == null || client.player == null || client.level == null) return;
        var data = WanghunRole.data(client.player);
        var other = client.level.getPlayerByUUID(target);
        long age = client.level.getGameTime() - start;
        if (data == null || client.player.isSpectator() || data.phase == WanghunRules.Phase.FINISHED
                || data.phase == WanghunRules.Phase.TRIAL || other == null || !other.isAlive() || other.isSpectator()
                || age < 0 || age > 24 || (age > 3 && !target.equals(data.mark))) { clear(); return; }
        if (age % 2 != 0) return;
        double radius = .62 * (1 - age / 32D);
        for (int i = 0; i < 12; i++) {
            double angle = Math.PI * 2 * i / 12 + age * .13;
            double y = age < 12 ? .2 + age * .12 : other.getBbHeight() + .28;
            client.level.addParticle(RED, other.getX() + Math.cos(angle) * radius, other.getY() + y,
                    other.getZ() + Math.sin(angle) * radius, 0, .004, 0);
        }
    }
}
