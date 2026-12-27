package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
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
            for (String key : new String[]{"load", "rescue"}) {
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
        int lv = state.getInt("lv"), souls = state.getInt("souls");
        int goal = state.getInt("threshold") + (lv >= 19 ? 20 : 0);
        int y = Math.max(42, g.guiHeight() / 2 - 30);
        int accent = isHuman() ? 0xFFFFDF59 : 0xFFFF343C;
        var title = text(isHuman() ? "human" : "fallen", lv);
        var row = isHuman() ? text("spare", state.getInt("spared"), state.getInt("required"))
                : text(state.getBoolean("star") ? "load" : "save", (state.getInt("load") + 19) / 20);
        var detail = isHuman() ? text("act") : text("rescue", (state.getInt("rescue") + 19) / 20);
        int width = Math.max(102, Math.max(mc.font.width(row), mc.font.width(detail)) + 12);
        g.fill(5, y, 5 + width, y + 52, 0xFFFFFFFF);
        g.fill(6, y + 1, 4 + width, y + 51, 0xF0000000);
        g.drawString(mc.font, title, 11, y + 5, accent, false);
        g.drawString(mc.font, text("exp", souls / 20.0, goal / 20.0), 11, y + 16, -1, false);
        g.fill(11, y + 26, width - 1, y + 29, 0xFF50232A);
        g.fill(11, y + 26, 11 + (width - 12) * souls / Math.max(1, goal), y + 29, accent);
        g.drawString(mc.font, row, 11, y + 31, -1, false);
        g.drawString(mc.font, detail, 11, y + 41, accent, false);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("hud.noellesroles.chara." + key, args);
    }
}
