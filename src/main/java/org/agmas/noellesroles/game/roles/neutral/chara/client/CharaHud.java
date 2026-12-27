package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import java.util.List;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;
import net.minecraft.client.renderer.item.ItemProperties;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRole;
import org.agmas.noellesroles.game.roles.neutral.chara.SaveStarEntity;
import org.agmas.noellesroles.init.ModEntities;

public final class CharaHud {
    private static CompoundTag state = new CompoundTag();
    private static int held, target = -1;

    private CharaHud() {}

    public static boolean isHuman() { return state.getInt("lv") <= 1; }

    private static CharaPeace preview;

    public static void register() {
        CharaWorldSlashRenderer.register();
        ItemTooltipCallback.EVENT.register(CharaHud::tooltip);
        ItemProperties.register(CharaItems.KNIFE, Noellesroles.id("real_knife"), (stack, world, holder, seed) ->
                CharaItems.awakened(stack) || holder instanceof net.minecraft.world.entity.player.Player p
                        && (CharaRole.fallen(p) || p == Minecraft.getInstance().player && !isHuman()
                        && SREGameWorldComponent.KEY.get(p.level()).getRole(p) instanceof CharaRole) ? 1F : 0F);
        ClientPlayNetworking.registerGlobalReceiver(CharaPackets.CharaArchiveSyncS2C.ID,
                (packet, ctx) -> CharaClientArchive.receive(packet));
        EntityRendererRegistry.register(ModEntities.SAVE_STAR, SaveStarEntityRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(CharaPackets.State.ID, (packet, ctx) -> {
            if (packet.data().contains("charaTier")) CharaUiMeta.atmosphere(packet.data());
            else if (packet.data().contains("judgement")) CharaEffects.judgement(packet.data());
            else if (packet.data().contains("nemesis")) CharaEffects.mark(packet.data().getString("nemesis"));
            else state = packet.data();
        });
        ClientPlayNetworking.registerGlobalReceiver(CharaPackets.Effect.ID,
                (packet, ctx) -> {
                    if (!CharaClientConfig.enabled() && (packet.scene() == CharaPackets.Scene.CONTRACT
                            || packet.scene() == CharaPackets.Scene.PACIFIST_SOULLESS)) return;
                    switch (packet.scene()) {
                        case CRASH -> CharaUiMeta.previewCrash();
                        case CONTRACT -> ctx.client().setScreen(new CharaEraseContractScreen(true));
                        case PACIFIST_SOULLESS -> {
                            preview = new CharaPeace();
                            CharaCombatOverlay.start(CharaPackets.Scene.PEACE);
                            CharaClientArchive.sound(org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds.ACT_SPARE);
                        }
                        case PEACE -> {
                            CharaClientArchive.peaceful();
                            CharaEffects.play(packet.scene());
                        }
                        default -> CharaEffects.play(packet.scene());
                    }
                });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register(
                (client, world) -> {
                    state = new CompoundTag();
                    CharaEffects.play(CharaPackets.Scene.CLEAR);
                    held = 0;
                    target = -1;
                });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            CharaClientArchive.clear();
            preview = null;
            state = new CompoundTag();
            CharaEffects.play(CharaPackets.Scene.CLEAR);
            held = 0;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            CharaUiMeta.tick(client);
            CharaEffects.tick();
            if (client.player != null && client.screen == null && client.options.keyUse.isDown()
                    && client.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof SaveStarEntity star
                    && client.player.distanceToSqr(star) <= 9) {
                if (target != star.getId()) release();
                target = star.getId();
                if (held++ % 2 == 0) ClientPlayNetworking.send(new CharaPackets.Hold(target));
            } else release();
            for (String key : new String[]{"load", "rescue", "block", "guard", "slashCooldown"}) {
                if (state.getInt(key) > 0) state.putInt(key, state.getInt(key) - 1);
            }
        });
        HudRenderCallback.EVENT.register((graphics, delta) -> {
            var client = Minecraft.getInstance();
            if (client.player == null || client.options.hideGui) return;
            render(graphics, client);
            CharaEffects.render(graphics);
            CharaCombatOverlay.render(graphics, client.font);
            if (preview != null && !preview.render(graphics, true)) preview = null;
        });
    }

    private static void release() {
        if (held > 0 && ClientPlayNetworking.canSend(CharaPackets.Hold.ID))
            ClientPlayNetworking.send(new CharaPackets.Hold(~target));
        held = 0;
    }

    private static void render(GuiGraphics g, Minecraft mc) {
        if (held > 0) {
            int x = g.guiWidth() / 2, y = g.guiHeight() / 2 + 12;
            g.fill(x - 31, y, x + 31, y + 5, 0xFF181210);
            g.fill(x - 30, y + 1, x - 30 + Math.min(60, held * 2), y + 4, 0xFFFFCF31);
        }
        if (state.isEmpty() || !GameUtils.isGameRunning(mc.player) || mc.player.isSpectator()
                || !(SREGameWorldComponent.KEY.get(mc.level).getRole(mc.player) instanceof CharaRole)) return;
        int level = state.getInt("lv"), souls = state.getInt("souls");
        int goal = state.getInt("threshold") + (level >= 19 ? 20 : 0);
        int current = isHuman() ? state.getInt("spared") : souls;
        int required = isHuman() ? state.getInt("required") : goal;
        float progress = Math.min(1, (float) current / Math.max(1, required));
        var title = text(isHuman() ? "human" : "fallen", level);
        var points = isHuman() ? text("spare", current, required) : text("exp", current / 20.0, required / 20.0);
        var star = starLabel(mc);
        var action = isHuman() ? text("act_timer", seconds(remaining(CharaItems.ACT)))
                : state.getInt("guard") > 0 ? text("guard") : text("block", seconds(state.getInt("block")));
        var skill = text("slash", seconds(state.getInt("slashCooldown")));
        int width = Math.max(108, Math.max(mc.font.width(star) + 30, mc.font.width(points) + 16));
        width = Math.max(width, Math.max(mc.font.width(action), mc.font.width(skill)) + 16);
        int height = level >= 7 ? 86 : 74;
        int top = Math.max(8, (g.guiHeight() - height) / 2);
        box(g, 5, top, width, height);
        HEART.draw(g, 0, 17, top + 11, .7F);
        g.drawString(mc.font, title, 28, top + 7, -1, false);
        hp(g, 12, top + 20, width - 14, progress);
        g.drawString(mc.font, points, 12, top + 33, 0xFFFFFF66, false);
        SAVEPOINT.draw(g, mc.player.tickCount / 7 % 2, 18, top + 49, .65F);
        g.drawString(mc.font, star, 28, top + 45, -1, false);
        g.drawString(mc.font, action, 12, top + 58, state.getInt("guard") > 0 ? 0xFFFFFF00 : -1, false);
        if (level >= 7) g.drawString(mc.font, skill, 12, top + 70, 0xFFFF4C57, false);
        if (level == 19) battleBar(g, mc, progress);
        if (mc.player.isUsingItem() && mc.player.getUseItem().is(CharaItems.KNIFE)
                && CharaItems.awakened(mc.player.getUseItem())) {
            float charge = Math.min(1, (mc.player.getTicksUsingItem() + mc.getTimer().getGameTimeDeltaPartialTick(true)) / 8F);
            int centerX = g.guiWidth() / 2, centerY = g.guiHeight() / 2 + 27;
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.setColor(1, 1, 1, .77F);
            TARGET_BAR.draw(g, 0, centerX, centerY, .23F);
            g.setColor(1, 1, 1, 1);
            TARGET_CURSOR.draw(g, mc.player.tickCount / 2 % 2, centerX - 63 + charge * 63, centerY, .23F);
            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        }
    }

    private static Component starLabel(Minecraft client) {
        int cooldown = seconds(state.getInt("load"));
        if (!state.getBoolean("star")) {
            if (isHuman() && state.getBoolean("peaceSaved")) return text("spent");
            return text("save", cooldown);
        }
        var player = client.player;
        var delta = new net.minecraft.world.phys.Vec3(state.getDouble("starX"), state.getDouble("starY"),
                state.getDouble("starZ")).subtract(player.position());
        double relative = Math.toDegrees(Math.atan2(-delta.x, delta.z)) - player.getYRot();
        int index = Math.floorMod((int) Math.round(relative / 45), 8);
        String arrow = "↑↗→↘↓↙←↖".substring(index, index + 1);
        return text(isHuman() ? "passive" : "distance", arrow, Math.round(delta.length()), cooldown,
                seconds(state.getInt("rescue")));
    }

    private static void hp(GuiGraphics graphics, int left, int top, int width, float progress) {
        HP_NAME.draw(graphics, 0, left + 8, top + 5, .5F);
        graphics.fill(left + 20, top + 1, left + width, top + 9, 0xFF94000A);
        graphics.fill(left + 20, top + 1, left + 20 + Math.round((width - 20) * progress), top + 9, 0xFFFFFF00);
    }

    private static void battleBar(GuiGraphics graphics, Minecraft client, float progress) {
        int center = graphics.guiWidth() / 2, top = graphics.guiHeight() - 86;
        graphics.fill(center - 121, top, center + 121, top + 41, 0xF0000000);
        graphics.drawString(client.font, "Chara  LV 19", center - 114, top + 4, -1, false);
        hp(graphics, center - 26, top + 3, 136, progress);
        BTN_FIGHT.draw(graphics, client.player.getMainHandItem().is(CharaItems.KNIFE) ? 1 : 0, center - 90, top + 27, .5F);
        BTN_ACT.draw(graphics, state.getInt("guard") > 0 ? 1 : 0, center - 30, top + 27, .5F);
        BTN_ITEM.draw(graphics, client.player.getMainHandItem().is(CharaItems.CUT) ? 1 : 0, center + 30, top + 27, .5F);
        BTN_MERCY_SHATTER.draw(graphics, 7, center + 90, top + 27, .5F);
    }

    private static int remaining(Item item) {
        var player = Minecraft.getInstance().player;
        if (player == null) return 0;
        var cooldowns = player.getCooldowns();
        var entry = cooldowns.cooldowns.get(item);
        return entry == null ? 0 : Math.max(0, entry.endTime - cooldowns.tickCount);
    }

    private static int seconds(int ticks) { return (ticks + 19) / 20; }

    private static void tooltip(ItemStack stack, Item.TooltipContext context, TooltipFlag flag, List<Component> list) {
        if (!stack.is(CharaItems.KNIFE) && !stack.is(CharaItems.ACT) && !stack.is(CharaItems.CUT)) return;
        var description = Component.translatable(stack.getDescriptionId() + ".desc").withColor(0xFFE7AB);
        var client = Minecraft.getInstance();
        for (var line : client.font.getSplitter().splitLines(description, 228, description.getStyle()))
            list.add(Component.literal(line.getString()).withColor(0xFFE7AB));
        if (stack.is(CharaItems.KNIFE) && CharaItems.awakened(stack))
            list.add(text("block", seconds(state.getInt("block"))).copy().withColor(0xFF6666));
        int ticks = remaining(stack.getItem());
        if (ticks > 0) list.add(Component.translatable("tip.cooldown", seconds(ticks) + "s").withColor(0xFF5555));
    }

    public static void guardPose(com.mojang.blaze3d.vertex.PoseStack poses, float partial) {
        float remaining = state.getInt("guard") - partial;
        float lift = Math.clamp(Math.min(16 - remaining, remaining) / 2F, 0, 1);
        poses.translate(-.18 * lift, .24 * lift, -.12 * lift);
        poses.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(27 * lift));
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("hud.noellesroles.chara." + key, args);
    }
}
