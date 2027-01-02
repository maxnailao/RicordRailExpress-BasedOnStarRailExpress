package org.agmas.noellesroles.game.roles.neutral.wanghun.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.wanghun.BloodScytheAssets;
import org.agmas.noellesroles.game.roles.neutral.wanghun.BloodScytheItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 仅客户端的短期动作与音效缓存，所有分支来自服务端 S2C 确认。 */
public final class BloodScytheClient {
    private static final class Motion {
        final BloodScytheAssets.Motion packet;
        final List<SoundInstance> sounds = new ArrayList<>();
        int cues;
        Motion(BloodScytheAssets.Motion packet) { this.packet = packet; }
    }

    private static final Map<UUID, Motion> motions = new HashMap<>();
    private static ResourceLocation dimension;

    private BloodScytheClient() {}

    public static void register() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public ResourceLocation getFabricId() { return Noellesroles.id("wanghun_scythe"); }
            @Override public void onResourceManagerReload(ResourceManager resources) {
                clear();
                WanghunMusic.clear();
                BloodScytheModel.reload(resources);
                WanghunWorldEffects.reload(resources);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(BloodScytheAssets.Motion.ID, (packet, context) ->
                context.client().execute(() -> receive(packet)));
        ClientTickEvents.END_CLIENT_TICK.register(BloodScytheClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    private static void receive(BloodScytheAssets.Motion packet) {
        var client = Minecraft.getInstance();
        if (client.level == null || !client.level.dimension().location().equals(packet.dimension())) return;
        if (!packet.dimension().equals(dimension)) { clear(); dimension = packet.dimension(); }
        var old = motions.remove(packet.player());
        if (old != null) stop(old);
        if (packet.action() != BloodScytheAssets.Action.CLEAR) motions.put(packet.player(), new Motion(packet));
    }

    public static boolean holding(Player player) {
        return player.isAlive() && !player.isSpectator() && BloodScytheItem.isScythe(player.getMainHandItem());
    }

    public static BloodScytheModel.Frame frame(Player player, float partial) {
        var action = motions.get(player.getUUID());
        if (action == null) {
            // 观察者刚进入追踪范围时，原版 use 状态也能恢复持续举刀姿势。
            if (player.isUsingItem() && BloodScytheItem.isScythe(player.getUseItem()))
                return BloodScytheModel.sample("charge", (player.getTicksUsingItem() + partial) / 20F);
            return BloodScytheModel.idle();
        }
        float seconds = Math.max(0, player.level().getGameTime() - action.packet.tick() + partial) / 20F;
        return switch (action.packet.action()) {
            case CHARGE -> BloodScytheModel.sample("charge", seconds);
            case HIT -> BloodScytheModel.sample("hit", seconds);
            case RETURN -> action.packet.chargeTicks() < BloodScytheItem.CHARGE_TICKS
                    ? BloodScytheModel.cancel(action.packet.chargeTicks(), seconds) : BloodScytheModel.sample("return", seconds);
            case CLEAR -> BloodScytheModel.idle();
        };
    }

    private static void tick(Minecraft client) {
        if (client.level == null) { clear(); return; }
        var current = client.level.dimension().location();
        if (!current.equals(dimension)) { clear(); dimension = current; }
        var iterator = motions.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            var motion = entry.getValue();
            var player = client.level.getPlayerByUUID(entry.getKey());
            long ticks = client.level.getGameTime() - motion.packet.tick();
            boolean charging = motion.packet.action() == BloodScytheAssets.Action.CHARGE;
            int duration = motion.packet.action() == BloodScytheAssets.Action.HIT ? 34 : 24;
            if (player == null || !holding(player) || ticks < -20
                    || (!charging && ticks > duration)
                    || (charging && ticks > 5 && !player.isUsingItem())) {
                stop(motion);
                iterator.remove();
                continue;
            }
            switch (motion.packet.action()) {
                case CHARGE -> {
                    cue(client, player, motion, 1, 0, ticks, BloodScytheAssets.CHARGE);
                    cue(client, player, motion, 2, 13, ticks, BloodScytheAssets.READY);
                }
                case HIT -> {
                    cue(client, player, motion, 1, 0, ticks, BloodScytheAssets.SLASH);
                    cue(client, player, motion, 2, 6, ticks, BloodScytheAssets.HIT);
                    cue(client, player, motion, 4, 11, ticks, BloodScytheAssets.RETURN);
                }
                case RETURN -> cue(client, player, motion, 1, 0, ticks, BloodScytheAssets.RETURN);
                case CLEAR -> { }
            }
        }
    }

    private static void cue(Minecraft client, Player player, Motion motion, int bit, int at, long ticks, SoundEvent event) {
        if ((motion.cues & bit) != 0 || ticks < at) return;
        motion.cues |= bit;
        // 迟到过久的动作不补播过期音效，不在同一帧堆叠整套声音。
        if (ticks - at > 5 || client.player == null || client.player.distanceToSqr(player) > 32 * 32) return;
        var sound = new EntityBoundSoundInstance(event, SoundSource.PLAYERS, .8F, 1F, player, player.getRandom().nextLong());
        motion.sounds.add(sound);
        client.getSoundManager().play(sound);
    }

    private static void stop(Motion motion) {
        for (var sound : motion.sounds) Minecraft.getInstance().getSoundManager().stop(sound);
    }

    public static void clear() {
        for (var motion : motions.values()) stop(motion);
        motions.clear();
        dimension = null;
    }
}
