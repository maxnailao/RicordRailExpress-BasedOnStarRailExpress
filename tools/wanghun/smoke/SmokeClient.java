package org.agmas.noellesroles.smoke;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.client.Screenshot;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.agmas.noellesroles.game.roles.neutral.wanghun.BloodScytheAssets;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.BloodScytheModel;

/** 仅位于 out 测试目录，不随主模组打包。 */
public final class SmokeClient implements ClientModInitializer {
    private int ticks, worldTicks;
    private boolean opened;

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        ticks++;
        try {
            if (!opened && ticks > 100 && client.getOverlay() == null && client.screen != null) {
                opened = true;
                var rules = new GameRules();
                var settings = new LevelSettings("Scythe smoke", GameType.CREATIVE, false, Difficulty.PEACEFUL,
                        true, rules, WorldDataConfiguration.DEFAULT);
                client.createWorldOpenFlows().createFreshLevel("scythe-smoke-" + System.getProperty("smoke.id", "1"),
                        settings, WorldOptions.defaultWithRandomSeed(),
                        registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT)
                                .value().createWorldDimensions(), client.screen);
            }
            if (client.level == null || client.player == null || client.getSingleplayerServer() == null) return;
            if (Boolean.getBoolean("wanghun.roleSmoke")) { RoleSmoke.tick(client); return; }
            worldTicks++;
            if (worldTicks == 60) {
                if (BloodScytheModel.idle().first().m33() != 1F) throw new AssertionError("No animation resource");
                client.setScreen(null);
                client.player.setYRot(0);
                client.player.setXRot(0);
                client.options.bobView().set(false);
                client.options.fov().set(70);
                server(client, player -> {
                    player.setGameMode(GameType.CREATIVE);
                    player.getInventory().setItem(0, new ItemStack(BloodScytheAssets.ITEM));
                    player.getInventory().selected = 0;
                    player.teleportTo(0, -60, 0);
                    player.setYRot(0);
                    player.setXRot(0);
                    player.serverLevel().setDayTime(6000);
                    System.out.println("SCYTHE_SMOKE_READY");
                });
            }
            if (worldTicks == 90) shot(client, "01-first-idle.png");
            if (worldTicks == 100 || worldTicks == 200 || worldTicks == 300)
                client.options.keyUse.setDown(true);
            if (worldTicks == 119) shot(client, "02-first-overhead.png");
            if (worldTicks == 122) expect(client, BloodScytheAssets.Action.CHARGE);
            if (worldTicks == 125) client.options.keyUse.setDown(false);
            if (worldTicks == 136) shot(client, "03-miss-return.png");
            if (worldTicks == 138) expect(client, BloodScytheAssets.Action.RETURN);
            if (worldTicks == 210) server(client, p -> {
                var cow = EntityType.COW.create(p.serverLevel());
                if (cow == null) throw new AssertionError("No cow");
                cow.setNoAi(true);
                cow.moveTo(p.getX(), p.getY(), p.getZ() + 2.3);
                p.serverLevel().addFreshEntity(cow);
            });
            if (worldTicks == 212) client.player.setXRot(12);
            if (worldTicks == 223) server(client, p -> System.out.println("SCYTHE_SMOKE_TARGET "
                    + net.minecraft.world.entity.projectile.ProjectileUtil.getHitResultOnViewVector(p,
                    e -> e instanceof net.minecraft.world.entity.LivingEntity && e != p && e.isAlive(), 3F)
                    + " charge=" + p.getTicksUsingItem()));
            if (worldTicks == 225) client.options.keyUse.setDown(false);
            if (worldTicks == 231) expect(client, BloodScytheAssets.Action.HIT);
            if (worldTicks == 232) shot(client, "04-hit-slash.png");
            if (worldTicks == 260) {
                client.player.setXRot(0);
                server(client, p -> p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class,
                        p.getBoundingBox().inflate(8)).forEach(net.minecraft.world.entity.Entity::discard));
                client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            if (worldTicks == 270) shot(client, "05-third-idle.png");
            if (worldTicks == 319) shot(client, "06-third-overhead.png");
            if (worldTicks == 325) client.options.keyUse.setDown(false);
            if (worldTicks == 360) {
                server(client, p -> p.getInventory().setItem(0, ItemStack.EMPTY));
                client.options.setCameraType(CameraType.FIRST_PERSON);
            }
            if (worldTicks == 370) shot(client, "07-cleanup.png");
            if (worldTicks == 390) { System.out.println("SCYTHE_SMOKE_PASS"); client.stop(); }
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.out.println("SCYTHE_SMOKE_FAIL");
            client.stop();
        }
    }

    private static void expect(Minecraft client, BloodScytheAssets.Action expected) throws Exception {
        var field = org.agmas.noellesroles.game.roles.neutral.wanghun.client.BloodScytheClient.class.getDeclaredField("motions");
        field.setAccessible(true);
        var map = (java.util.Map<?, ?>) field.get(null);
        var motion = map.get(client.player.getUUID());
        if (motion == null) throw new AssertionError("No motion, expected " + expected);
        var packetField = motion.getClass().getDeclaredField("packet");
        packetField.setAccessible(true);
        var packet = (BloodScytheAssets.Motion) packetField.get(motion);
        if (packet.action() != expected) throw new AssertionError("Expected " + expected + " got " + packet.action());
        System.out.println("SCYTHE_SMOKE_ASSERT " + expected);
    }

    private static void server(Minecraft client, java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> action) {
        var server = client.getSingleplayerServer();
        var id = client.player.getUUID();
        server.execute(() -> {
            var player = server.getPlayerList().getPlayer(id);
            if (player != null) action.accept(player);
        });
    }

    private static void shot(Minecraft client, String name) {
        Screenshot.grab(client.gameDirectory, name, client.getMainRenderTarget(), message ->
                System.out.println("SCYTHE_SMOKE_SCREENSHOT " + name + " " + message.getString()));
    }
}
