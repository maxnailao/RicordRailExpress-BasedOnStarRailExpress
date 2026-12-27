package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.Util;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
import org.agmas.noellesroles.role.ModRoles;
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
        ModRoles.CHARA.setInventoryScreenExtensionFactory(CharaInventoryExtension::new);
        io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen.NotAllowItemTakePredicates.add(CharaItems::bound);
        CharaWorldSlashRenderer.register();
        CharaWorldEffectsRenderer.register();
        ClientPlayNetworking.registerGlobalReceiver(CharaPackets.WorldFx.ID, (packet, context) -> CharaWorldEffectsRenderer.add(packet));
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
            else if (packet.data().contains("dialogue")) CharaDialogueOverlay.receive(packet.data());
            else {
                state = packet.data();
                if (state.isEmpty()) lastGroup = -1;
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(CharaPackets.Effect.ID,
                (packet, ctx) -> {
                    if (!CharaClientConfig.enabled() && (packet.scene() == CharaPackets.Scene.CONTRACT
                            || packet.scene() == CharaPackets.Scene.PACIFIST_SOULLESS)) return;
                    switch (packet.scene()) {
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
            CharaDialogueOverlay.clear();
            CharaClientArchive.clear();
            preview = null;
            state = new CompoundTag();
            CharaEffects.play(CharaPackets.Scene.CLEAR);
            held = 0;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            CharaDialogueOverlay.tick(client);
            CharaEffects.tick();
            if (client.player != null && client.screen == null && client.options.keyUse.isDown()
                    && client.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof SaveStarEntity star
                    && client.player.distanceToSqr(star) <= 9) {
                if (target != star.getId()) release();
                target = star.getId();
                if (held++ % 2 == 0) ClientPlayNetworking.send(new CharaPackets.Hold(target));
            } else release();
            for (String key : new String[]{"load", "rescue", "block", "guard", "slashCooldown", "mercy", "stagger", "bond"}) {
                if (state.getInt(key) > 0) state.putInt(key, state.getInt(key) - 1);
            }
        });
        HudRenderCallback.EVENT.register((graphics, delta) -> {
            var client = Minecraft.getInstance();
            if (client.player == null || client.options.hideGui) return;
            render(graphics, client, delta.getGameTimeDeltaPartialTick(true));
            CharaDialogueOverlay.render(graphics);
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

    private static int lastGroup = -1;
    private static long hoverAt, shatteredAt, shakeUntil;
    private static final int[] FIRST = {0, 2, 3, 8, 9};
    private static final int[] WIDTH = {56, 52, 104, 56};
    private static final CharaSprite[] BUTTONS = {BTN_FIGHT, BTN_ACT, BTN_ITEM, BTN_MERCY};

    static CompoundTag state() { return state; }

    public static boolean visible() {
        var player = Minecraft.getInstance().player;
        return player != null && !state.isEmpty() && !SREClient.shouldRenderVanillaHud() && SREClient.shouldUseTrainHud()
                && !player.isSpectator() && SREGameWorldComponent.KEY.get(player.level()).getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && GameUtils.isPlayerAliveAndSurvival(player)
                && SREGameWorldComponent.KEY.get(player.level()).getRole(player) instanceof CharaRole;
    }

    static void shatter() {
        shatteredAt = Util.getMillis();
        shakeUntil = shatteredAt + 320;
    }

    public static boolean rejectMercy() {
        if (!visible() || isHuman()) return false;
        long now = Util.getMillis();
        if (now >= shakeUntil) playQuiet(CharaSounds.CUT_BUTTON);
        shakeUntil = now + 160;
        return true;
    }

    private static void playQuiet(net.minecraft.sounds.SoundEvent event) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, 1F, .16F));
    }

    public static boolean renderUtHotbar(GuiGraphics graphics, net.minecraft.client.DeltaTracker delta) {
        if (!visible()) return false;
        var client = Minecraft.getInstance();
        var inventory = client.player.getInventory();
        int selected = inventory.selected;
        long now = Util.getMillis();
        int group = selected < 2 ? 0 : selected == 2 ? 1 : selected < 8 ? 2 : 3;
        if (lastGroup >= 0 && group != lastGroup && now >= hoverAt) {
            playQuiet(CharaSounds.UI_HOVER);
            hoverAt = now + 80;
        }
        lastGroup = group;
        float scale = Math.min(1F, (graphics.guiWidth() - 12) / 280F);
        graphics.pose().pushPose();
        graphics.pose().translate(graphics.guiWidth() / 2F - 140 * scale, graphics.guiHeight() - 54 * scale, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.fill(0, 0, 280, 12, 0xE0000000);
        HEART.draw(graphics, 0, 6, 6, .55F);
        int level = state.getInt("lv");
        String name = isHuman() ? "Frisk  HOPE " + "I".repeat(Math.clamp(state.getInt("stage"), 1, 3)) : "Chara  LV " + level;
        graphics.drawString(client.font, name, 14, 2, -1, false);
        float progress = isHuman() ? state.getInt("hope") / 100F : (float) state.getInt("souls") / Math.max(1, state.getInt("threshold"));
        if (level == 19) progress = 1F - (float) (state.getInt("judges") + Math.max(0, state.getInt("survivors") - state.getInt("limit")))
                / Math.max(1, 2 * SREGameWorldComponent.KEY.get(client.level).getStartingPlayerCount());
        hp(graphics, 98, 1, 68, Math.clamp(progress, 0, 1));
        String skill = state.getInt("stagger") > 0 ? text("stagger").getString() : isHuman() ? "SAVE " + seconds(state.getInt(state.getInt("stage") == 3 ? "mercy" : "load"))
                : level >= 7 && selected == 2 ? "CUT " + seconds(state.getInt("slashCooldown"))
                : "BLOCK " + seconds(state.getInt("block"));
        String status = starLabel() + "  " + skill;
        graphics.drawString(client.font, status, 277 - client.font.width(status), 2, 0xFFFFDA6A, false);
        int left = 0;
        for (int index = 0; index < 4; index++) {
            boolean active = index == group, broken = index == 3 && !isHuman();
            int width = WIDTH[index];
            int shifted = left + (broken && now < shakeUntil ? (int) Math.round(Math.sin(now * .16) * 2) : 0);
            int center = shifted + width / 2;
            graphics.fill(shifted, 13, shifted + width, 36, broken ? 0xFF82222A : active ? 0xFFFFFF00 : -1);
            graphics.fill(shifted + 1, 14, shifted + width - 1, 35, 0xFF000000);
            int start = center - (FIRST[index + 1] - FIRST[index]) * 10;
            for (int slot = FIRST[index]; slot < FIRST[index + 1]; slot++) {
                int pos = start + (slot - FIRST[index]) * 20 + 2;
                if (slot == selected) {
                    graphics.fill(pos - 2, 14, pos + 18, 35, 0xFFFFAD18);
                    graphics.fill(pos - 1, 15, pos + 17, 34, 0xFF382300);
                }
                var stack = inventory.getItem(slot);
                graphics.renderItem(stack, pos, 16, slot);
                graphics.renderItemDecorations(client.font, stack, pos, 16);
                CharaEffects.renderSealedSlots(graphics, stack, pos, 16, false);
            }
            if (broken) {
                BTN_MERCY_SHATTER.draw(graphics, Math.clamp((int) ((now - shatteredAt) / 55), 0, 10), center, 45, .39F);
                graphics.pose().pushPose();
                graphics.pose().translate(center - 8, 16, 0);
                CharaEffects.crack(graphics);
                graphics.pose().popPose();
            } else {
                BUTTONS[index].draw(graphics, active ? 1 : 0, center + (active ? 4 : 0), 45, .38F);
                if (active) HEART.draw(graphics, 0, center - 21, 45, .52F);
            }
            left += width + 4;
        }
        graphics.pose().popPose();
        return true;
    }

    static String starLabel() {
        if (!state.getBoolean("star")) return state.getBoolean("peaceSaved") && isHuman() ? "★×" : "★—";
        var player = Minecraft.getInstance().player;
        var delta = new net.minecraft.world.phys.Vec3(state.getDouble("starX"), state.getDouble("starY"),
                state.getDouble("starZ")).subtract(player.position());
        double relative = Math.toDegrees(Math.atan2(-delta.x, delta.z)) - player.getYRot();
        int index = Math.floorMod((int) Math.round(relative / 45), 8);
        return "★" + "↑↗→↘↓↙←↖".substring(index, index + 1) + Math.round(delta.length()) + "m";
    }

    private static void render(GuiGraphics graphics, Minecraft client, float partial) {
        int center = graphics.guiWidth() / 2, top = graphics.guiHeight() / 2 + 15;
        int bond = state.getInt("bond");
        if (held > 0 || bond > 0) {
            graphics.fill(center - 31, top, center + 31, top + 5, 0xFF181210);
            int progress = held > 0 ? Math.min(60, held * 2) : (50 - bond) * 60 / 50;
            graphics.fill(center - 30, top + 1, center - 30 + progress, top + 4, 0xFFFFCF31);
        }
        if (!visible() || isHuman() || !client.player.getUseItem().is(CharaItems.KNIFE)) return;
        float ticks = client.player.getTicksUsingItem() + partial;
        int left = center - 84;
        boolean crit = ticks >= 11 && ticks < 17;
        TARGET_BAR.draw(graphics, 0, center, top + 18, .30F);
        graphics.fill(left + 77, top + 2, left + 119, top + 35, crit ? 0xAAFFCE00 : 0x77BD0014);
        graphics.fill(left + 77, top + 34, left + 119, top + 36, 0xFFFFCE10);
        TARGET_CURSOR.draw(graphics, crit ? 1 : 0, left + Math.min(24F, ticks) * 7, top + 18, .30F);
    }

    private static void hp(GuiGraphics graphics, int left, int top, int width, float progress) {
        HP_NAME.draw(graphics, 0, left + 8, top + 5, .5F);
        graphics.fill(left + 20, top + 1, left + width, top + 9, 0xFF94000A);
        graphics.fill(left + 20, top + 1, left + 20 + Math.round((width - 20) * progress), top + 9, 0xFFFFFF00);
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
        if (!CharaItems.bound(stack)) return;
        var description = Component.translatable(stack.getDescriptionId() + ".desc").withColor(0xFFE7AB);
        var client = Minecraft.getInstance();
        for (var line : client.font.getSplitter().splitLines(description, 228, description.getStyle()))
            list.add(Component.literal(line.getString()).withColor(0xFFE7AB));
        if (stack.is(CharaItems.KNIFE) && CharaItems.awakened(stack))
            list.add(text("block", seconds(state.getInt("block"))).copy().withColor(0xFF6666));
        if (stack.is(CharaItems.ACT)) list.add(text("mode", state.getString("mode")));
        int ticks = remaining(stack.getItem());
        if (ticks > 0) list.add(Component.translatable("tip.cooldown", seconds(ticks) + "s").withColor(0xFF5555));
    }

    public static void guardPose(com.mojang.blaze3d.vertex.PoseStack poses, float partial) {
        float remaining = state.getInt("guard") - partial;
        float lift = Math.clamp(Math.min(12 - remaining, remaining) / 2F, 0, 1);
        poses.translate(-.18 * lift, .24 * lift, -.12 * lift);
        poses.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(27 * lift));
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("hud.noellesroles.chara." + key, args);
    }
}
