package org.agmas.noellesroles.game.roles.neutral.chara.client;

import org.agmas.noellesroles.client.transition.LooseEndCinematicClient;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.hud.TrainBottomHudLayout;
import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.Util;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.content.item.KnifeItem;
import net.minecraft.nbt.StringTag;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
import org.agmas.noellesroles.role.ModRoles;
import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import org.agmas.noellesroles.client.NoellesrolesClient;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import io.wifi.starrailexpress.event.OnGetInstinctHighlight;
import io.wifi.starrailexpress.util.ClientHighlightCache;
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
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRoleData;
import org.agmas.noellesroles.game.roles.neutral.chara.SaveStarEntity;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModItems;

public final class CharaHud {
    private static boolean nativeCharaRefugeeCountdown;
    private static long nativeCharaRefugeeCountdownAtMs;
    private static boolean refugeeRoundRunning;
    public static boolean isNativeCharaRefugeeCountdown() { return nativeCharaRefugeeCountdown; }

    private static void setNativeCharaRefugeeCountdown(boolean active) {
        nativeCharaRefugeeCountdown = active;
        nativeCharaRefugeeCountdownAtMs = active ? Util.getMillis() : 0;
    }

    private static CompoundTag state = new CompoundTag();
    private static int held, target = -1;
    private record Marked(long untilMillis, int color) {}
    private static final Map<UUID, Marked> markedPlayers = new HashMap<>();
    private static final Set<UUID> pacifiedAllies = new HashSet<>();

    private static boolean instinctBeforeSave;
    static final Map<UUID, CharaPackets.Entry> vision = new HashMap<>();

    private static int backlashTicks, backlashTotal;
    private static String backlashFrom = "", backlashTo = "";
    private static boolean manipulatorCharaActive;

    private static void clearCrossRole() {
        backlashTicks = backlashTotal = 0;
        backlashFrom = backlashTo = "";
        manipulatorCharaActive = false;
    }

    private static boolean receiveCrossRole(CompoundTag tag) {
        if (tag.contains("conspiracyBacklashTicks")) {
            backlashTicks = tag.getInt("conspiracyBacklashTicks");
            backlashTotal = tag.getInt("conspiracyBacklashTotal");
            backlashFrom = tag.getString("conspiracyFrom");
            backlashTo = tag.getString("conspiracyTo");
            return true;
        }
        if (!tag.contains("manipulatorCharaActive")) return false;
        manipulatorCharaActive = tag.getBoolean("manipulatorCharaActive");
        return true;
    }

    private static int backlashTop() {
        return StatusBarHUD.getInstance().getOccupiedBottomEdge() + 12;
    }

    static int backlashBottom() {
        return backlashTicks > 0 ? backlashTop() + 34 : 0;
    }

    private static void renderCrossRole(GuiGraphics g, float partialTick) {
        if (manipulatorCharaActive) CharaUiMeta.renderControlCracks(g);
        if (backlashTicks <= 0) return;
        int cx = g.guiWidth() / 2, top = backlashTop();
        int width = Math.min(236, g.guiWidth() - 12), left = cx - width / 2;
        float remaining = Math.max(0, backlashTicks - partialTick);
        long age = (long) ((backlashTotal - remaining) * 50);
        float progress = Math.clamp(age / 1600F, 0F, 1F);
        g.fill(left, top, left + width, top + 34, 0xE6000000);
        g.renderOutline(left, top, width, 34, 0xFFFF243C);
        g.renderOutline(left + 2, top + 2, width - 4, 30, 0xA88D1028);
        boolean effects = CharaClientConfig.enabled() && !CharaMetaMemory.inCalm();
        if (!effects) progress = progress < .5F ? 0F : 1F;
        else if (progress == 1F && age % 2140 < 75) cx += CharaClientConfig.full() ? 2 : 1;
        CharaFont.overwrite(g, backlashFrom, backlashTo, progress, age, cx, top + 6, 1.0F, 0xFFFF243C, false, Math.min(220, width - 12));
        int tenths = Math.max(1, (int) Math.ceil(remaining / 2F));
        String timer = "00:" + (tenths < 100 ? "0" : "") + tenths / 10 + "." + tenths % 10;
        String hint = Component.translatable("hud.noellesroles.chara.conspiracy_backlash_hint").getString();
        var font = Minecraft.getInstance().font;
        String line = timer + "  " + hint;
        int lineWidth = Math.min(width - 12, font.width(CharaFont.text(line)));
        CharaFont.fit(g, line, (g.guiWidth() - lineWidth) / 2, top + 19, lineWidth, 0xFFFF243C, false);
    }

    private static void clearMarks(Minecraft client) {
        clearCrossRole();
        instinctBeforeSave = false;
        vision.clear();
        markedPlayers.clear();
        pacifiedAllies.clear();
        ClientHighlightCache.clearOnClient(client.player);
    }

    public static boolean isLocalPacified() {
        if (pacifiedAllies.isEmpty()) return false;
        var player = Minecraft.getInstance().player;
        return player != null && pacifiedAllies.contains(player.getUUID())
                && GameUtils.isGameRunning(player) && GameUtils.isPlayerAliveAndSurvival(player);
    }

    private static boolean receiveMarks(Minecraft client, CompoundTag tag) {
        if (tag.contains("markTarget")) {
            var targetId = UUID.fromString(tag.getString("markTarget"));
            markedPlayers.put(targetId, new Marked(Util.getMillis() + tag.getInt("markTicks") * 50L, tag.getInt("markColor")));
        } else if (tag.contains("pacifiedAllies")) {
            boolean wasPacified = isLocalPacified();
            pacifiedAllies.clear();
            for (var id : tag.getList("pacifiedAllies", Tag.TAG_STRING)) pacifiedAllies.add(UUID.fromString(id.getAsString()));
            if (isLocalPacified()) {
                if (!wasPacified) instinctBeforeSave = SREClient.isInstinctToggleEnabled;
                SREClient.disableInstinct();
            } else if (wasPacified && SREGameWorldComponent.KEY.get(client.player.level()).isKillerTeam(client.player)) {
                SREClient.isInstinctToggleEnabled = instinctBeforeSave;
                instinctBeforeSave = false;
            }
        } else return false;
        ClientHighlightCache.clearOnClient(client.player);
        return true;
    }

    private CharaHud() {}

    public static boolean isHuman() { return state.getInt("lv") <= 1; }
    public static boolean useUtShop() { return visible() && !isHuman(); }

    static CharaPackets.GenocideChoice genocideMode() {
        return switch (state.getString("gMode")) {
            case "BREAK" -> CharaPackets.GenocideChoice.BREAK;
            case "ERASE" -> CharaPackets.GenocideChoice.ERASE;
            default -> CharaPackets.GenocideChoice.CHECK;
        };
    }

    static String cooldownKey(CharaPackets.GenocideChoice mode) {
        return switch (mode) {
            case CHECK -> "gCheckCd";
            case BREAK -> "gBreakCd";
            case ERASE -> "gEraseCd";
        };
    }

    private static CharaPeace preview;

    public static void register() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return Noellesroles.id("chara_sprite_preload");
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                CharaSprite.preload();
            }
        });
        CharaMeta.setLocalPacifiedProbe(viewer -> viewer == Minecraft.getInstance().player && isLocalPacified());
        CharaMeta.setLocalBrokenSlotProbe(CharaEffects::isLocalSlotBroken, CharaEffects::rejectBrokenSlot);
        CharaMeta.setLocalSpeedProbe(CharaEffects::localMovementSpeedMultiplier);
        CharaItems.setLocalKnifeProbes(p -> {
            int ticks = Util.getMillis() - lastReleaseAt <= 120 ? lastReleaseTicks : p.getTicksUsingItem();
            return perfectAim(p, ticks) ? 4.2F : 4F;
        }, p -> {
            if (p != Minecraft.getInstance().player || state.getInt("riposte") <= 0) return false;
            state.putInt("riposte", 0);
            knifeMotion("riposte");
            return true;
        }, (p, ticks) -> {
            if (p != Minecraft.getInstance().player) return;
            lastReleaseTicks = ticks;
            lastReleaseAt = Util.getMillis();
            targetFreezeTicks = ticks;
            knifeMotion(perfectAim(p, ticks) ? "perfect" : "stab");
        });
        ClientPlayNetworking.registerGlobalReceiver(CharaPackets.Vision.ID, (packet, ctx) -> {
            vision.clear();
            for (var e : packet.entries()) vision.put(e.id(), e);
            ClientHighlightCache.clearOnClient(ctx.client().player);
        });
        var suppressPhase = Noellesroles.id("chara_suppress_default_instinct");
        OnGetInstinctHighlight.EVENT.addPhaseOrdering(net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE, suppressPhase);
        OnGetInstinctHighlight.EVENT.register((entity, instinct) -> {
            var local = Minecraft.getInstance().player;
            var marked = markedPlayers.get(entity.getUUID());
            if (marked != null && marked.untilMillis > Util.getMillis() && local != null
                    && GameUtils.isPlayerAliveAndSurvival(local) && !entity.isInvisibleTo(local)) return marked.color;
            var e = vision.get(entity.getUUID());
            if (e != null && (!e.instinctOnly() || instinct) && local != null && GameUtils.isPlayerAliveAndSurvival(local)
                    && !entity.isInvisibleTo(local)) {
                if (entity instanceof io.wifi.starrailexpress.content.entity.PlayerBodyEntity body) {
                    var c = body.getComponent();
                    int corpseRange = CharaRole.corpseSenseRange(state.getInt("lv"));
                    if (isHuman() || local.distanceToSqr(body) > (double) corpseRange * corpseRange
                            || c.isFakeBody || c.vultured || c.isAshen()
                            || local.getUUID().equals(c.getKillerUuid())) return -2;
                }
                return e.color() & 0xFFFFFF;
            }
            if (inRound()) {
                if (instinct && entity instanceof SaveStarEntity && state.hasUUID("starId")
                        && entity.getUUID().equals(state.getUUID("starId"))) return 0xFFDF66;
                return -1;
            }
            if (!(entity instanceof Player player)) return -1;
            var viewer = Minecraft.getInstance().player;
            if (pacifiedAllies.contains(player.getUUID()) && viewer != null && viewer != player && SREClient.gameComponent != null
                    && !pacifiedAllies.contains(viewer.getUUID()) && SREClient.gameComponent.isKillerTeam(viewer)) return 0x66D9FF;
            return -1;
        });
        // 晚于常规修饰符（如恋人）但早于 SREClient 默认平民/掉落物高亮，防止 Frisk/Chara 误漏他人轮廓。
        OnGetInstinctHighlight.EVENT.register(suppressPhase, (entity, instinct) -> inRound() ? -2 : -1);
        io.wifi.starrailexpress.event.AllowItemShowInHand.EVENT.register((holder, stack, mainHand) -> {
            if (stack != null && (stack.is(CharaItems.ACT) || stack.is(CharaItems.MERCY) || stack.is(CharaItems.CUT))
                    && Minecraft.getInstance().player != holder) return ItemStack.EMPTY;
            return null;
        });
        ModRoles.CHARA.setInventoryScreenExtensionFactory(CharaInventoryExtension::new);
        io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen.NotAllowItemTakePredicates.add(CharaItems::bound);
        CharaIdentityClient.register();
        CharaWorldSlashRenderer.register();
        CharaWorldEffectsRenderer.register();
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.START.register(context -> CharaEffects.beginFrame());
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_TRANSLUCENT.register(CharaWorldCorruptionRenderer::render);
        ClientPlayNetworking.registerGlobalReceiver(CharaPackets.WorldFx.ID, (packet, context) -> CharaWorldEffectsRenderer.add(packet));
        ItemTooltipCallback.EVENT.register(CharaHud::tooltip);
        ItemProperties.register(CharaItems.MERCY, Noellesroles.id("save_ready"),
                (stack, world, holder, seed) -> CharaItems.ready(stack) ? 1F : 0F);
        ItemProperties.register(CharaItems.KNIFE, Noellesroles.id("real_knife"), (stack, world, holder, seed) ->
                CharaItems.awakened(stack) || holder instanceof net.minecraft.world.entity.player.Player p
                        && (CharaRole.fallen(p) || p == Minecraft.getInstance().player && !isHuman()
                        && SREGameWorldComponent.KEY.get(p.level()).getRole(p) instanceof CharaRole) ? 1F : 0F);
        ClientPlayNetworking.registerGlobalReceiver(CharaPackets.CharaArchiveSyncS2C.ID,
                (packet, ctx) -> CharaClientArchive.receive(packet));
        EntityRendererRegistry.register(ModEntities.SAVE_STAR, SaveStarEntityRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(CharaPackets.State.ID, (packet, ctx) -> {
            if (packet.data().contains("knifeMotion")) {
                knifeMotion(packet.data().getString("knifeMotion"));
                return;
            }
            if (receiveCrossRole(packet.data())) return;
            if (packet.data().contains("nativeCharaRefugeeCountdown")) {
                setNativeCharaRefugeeCountdown(packet.data().getBoolean("nativeCharaRefugeeCountdown"));
                if (packet.data().getBoolean("charaRefugeeExperienced")) CharaMetaMemory.onCharaRefugeeExperience();
                return;
            }
            if (packet.data().getBoolean("charaRoundStart")) {
                clearCrossRole();
                setNativeCharaRefugeeCountdown(false);
            }
            if (packet.data().contains("refugeeHijackOmen") || packet.data().getBoolean("refugeeHijackRewind")) {
                LooseEndCinematicClient.hijackState(packet.data());
                return;
            }
            if (packet.data().contains("brokenSlot")) {
                CharaEffects.updateBroken(packet.data());
                return;
            }
            if (packet.data().contains("nobodyCameTicks")) {
                CharaMusicClient.onBellNobodyCame(packet.data().getInt("nobodyCameTicks"));
                return;
            }
            if (packet.data().getBoolean("pacifistMusic")) {
                CharaMusicClient.startPacifistWin();
                return;
            }
            if (CharaIdentityClient.receive(packet.data())) return;
            if (receiveMarks(ctx.client(), packet.data())) return;
            if (packet.data().contains("charaTier")) CharaUiMeta.atmosphere(packet.data());
            else if (packet.data().contains("judgement")) CharaEffects.judgement(packet.data());
            else if (packet.data().contains("dialogue")) {
                if ("genocide_locked_chara".equals(packet.data().getString("dialogue"))) CharaGenocideHud.lock();
                CharaDialogueOverlay.receive(packet.data());
            }
            else {
                if (packet.data().contains("hp") && packet.data().getInt("hp") < state.getInt("hp"))
                    hurtUntil = Util.getMillis() + 360;
                state = packet.data();
                // 状态包已携带完整职业数据，物品使用和商店判断也要读到同一帧的状态。
                if (state.contains("lv") && ctx.player() != null) {
                    var data = RoleData.getNullable(CharaRoleData.class, ctx.player());
                    if (data != null) data.readFromSyncNbt(state, ctx.player().registryAccess());
                }
                if (state.isEmpty()) {
                    resetKnife();
                    lastGroup = -1;
                    lastItem = 3;
                    shatteredAt = shakeUntil = hurtUntil = 0;
                }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(CharaPackets.Effect.ID,
                (packet, ctx) -> {
                    if (ctx.client().screen instanceof CharaEraseChoiceScreen
                            && (packet.scene() == CharaPackets.Scene.ERASE || packet.scene() == CharaPackets.Scene.CLEAR))
                        ctx.client().setScreen(null);
                    switch (packet.scene()) {
                        case CHOICE, WAIT, CONTRACT -> ctx.client().setScreen(new CharaEraseChoiceScreen(
                                packet.scene() == CharaPackets.Scene.CONTRACT, packet.scene() != CharaPackets.Scene.WAIT));
                        case PACIFIST_SOULLESS -> {
                            if (!CharaClientConfig.enabled()) return;
                            preview = new CharaPeace();
                            CharaCombatOverlay.start(null);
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
                    CharaMusicClient.reset(true);
                    CharaGestureSensor.resetRound();
                    CharaDialogueOverlay.clear();
                    clearMarks(client);
                    setNativeCharaRefugeeCountdown(false);
                    CharaIdentityClient.clear(true);
                    CharaCombatOverlay.reset();
                    state = new CompoundTag();
                    resetKnife();
                    CharaEffects.play(CharaPackets.Scene.CLEAR);
                    held = 0;
                    target = -1;
                });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            CharaWindowMeta.onDisconnect(client);
            CharaGestureSensor.resetRound();
            CharaMusicClient.reset(true);
            clearMarks(client);
            setNativeCharaRefugeeCountdown(false);
            CharaIdentityClient.clear(true);
            CharaCombatOverlay.reset();
            CharaDialogueOverlay.clear();
            CharaClientArchive.clear();
            preview = null;
            state = new CompoundTag();
            resetKnife();
            CharaEffects.play(CharaPackets.Scene.CLEAR);
            held = 0;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            CharaWindowMeta.tick(client);
            boolean running = client.player != null && GameUtils.isGameRunning(client.player);
            if (running != refugeeRoundRunning) setNativeCharaRefugeeCountdown(false);
            if (!running && refugeeRoundRunning) clearMarks(client);
            else if (backlashTicks > 0 && !client.isPaused()) backlashTicks--;
            refugeeRoundRunning = running;
            long now = Util.getMillis();
            if (nativeCharaRefugeeCountdown && now - nativeCharaRefugeeCountdownAtMs >= 1500L
                    && (client.player == null || client.level == null || !SREClient.isPlayerSpectator()
                    || pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent.KEY.get(client.level)
                            .getRevivalTime(client.player.getUUID()) == -1)) {
                setNativeCharaRefugeeCountdown(false);
            }
            if (markedPlayers.values().removeIf(mark -> mark.untilMillis <= now)) ClientHighlightCache.clearOnClient(client.player);
            CharaDialogueOverlay.tick(client);
            CharaGestureSensor.tick(client);
            CharaScreenSensor.tick(client);
            CharaMetaMemory.tick();
            CharaEffects.tick();
            CharaMusicClient.tick(client);
            if (client.player != null && client.screen == null && client.options.keyUse.isDown()
                    && client.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof SaveStarEntity star
                    && !client.player.isSpectator() && client.player.distanceToSqr(star) <= 9) {
                if (target != star.getId()) release();
                target = star.getId();
                if (held++ % 2 == 0) ClientPlayNetworking.send(new CharaPackets.Hold(target));
            } else release();
            if (!client.isPaused()) tickKnife(client);
            if (!client.isPaused()) for (String key : new String[]{"load", "block", "guard", "riposte", "frenzy", "gCheckCd", "gBreakCd", "gEraseCd", "gGlobalCd", "act", "mercy", "stagger", "bond", "healCd", "starWarm", "confirmTicks", "loadLock"}) {
                if (state.getInt(key) > 0) state.putInt(key, state.getInt(key) - 1);
            }
        });
        HudRenderCallback.EVENT.register((graphics, delta) -> {
            var client = Minecraft.getInstance();
            if (client.player == null) return;
            if (CharaCombatOverlay.erasing()) {
                if (client.screen == null) CharaCombatOverlay.render(graphics, client.font);
                return;
            }
            if (client.options.hideGui || client.screen instanceof CharaEraseChoiceScreen) return;
            float partialTick = delta.getGameTimeDeltaPartialTick(true);
            render(graphics, client, partialTick);
            renderCrossRole(graphics, partialTick);
            if (client.screen == null) CharaDialogueOverlay.render(graphics);
            CharaEffects.render(graphics, partialTick);
            CharaCombatOverlay.render(graphics, client.font);
            if (preview != null && !preview.render(graphics, true)) preview = null;
        });
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
                CharaDialogueOverlay.onScreenOpened(screen);
                CharaScreenSensor.onScreenOpened(screen);
                net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterRender(screen).register(
                        (rendered, graphics, mouseX, mouseY, partialTick) -> {
                            if (CharaCombatOverlay.erasing()) CharaCombatOverlay.render(graphics, client.font);
                            else {
                                CharaDialogueOverlay.renderOverScreen(rendered, graphics, mouseX, mouseY);
                                CharaScreenSensor.renderOverScreen(rendered, graphics, mouseX, mouseY);
                                CharaUiMeta.renderScreenTamperOverlay(graphics, rendered.width, rendered.height);
                            }
                        });
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register(
                        (clicked, mouseX, mouseY, button) -> !CharaDialogueOverlay.mouseClicked(clicked, mouseX, mouseY, button));
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseRelease(screen).register(
                        (released, mouseX, mouseY, button) -> {
                            CharaDialogueOverlay.mouseReleased(released, mouseX, mouseY, button);
                            return true;
                        });
                net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.remove(screen).register(closed -> {
                    CharaDialogueOverlay.onScreenClosed(closed);
                    CharaScreenSensor.onScreenClosed(closed);
                });
            });
    }

    private static void release() {
        if (held > 0 && ClientPlayNetworking.canSend(CharaPackets.Hold.ID))
            ClientPlayNetworking.send(new CharaPackets.Hold(~target));
        held = 0;
    }

    private static int lastGroup = -1;
    private static long hoverAt, shatteredAt, shakeUntil, hurtUntil;
    private static long targetFadeUntil;
    private static float targetFreezeTicks;
    private static boolean wasChargingKnife, wideBar, greenCue, turnCue;
    private static String motion = "";
    private static long motionStart, lastReleaseAt;
    private static int lastReleaseTicks;
    private static final int[] FIRST = {0, 2, 3, 8};
    private static int lastItem = 3;
    private static long expandedAt;
    private static final int[] SHARD_X = {-39, -42, -24, -13, -2, 1, 45, 16, 30, 44, 2};
    private static final int[] SHARD_Y = {0, 3, -1, -1, 2, -20, 0, 1, 2, -2, 20};
    private static final CharaSprite[] BUTTONS = {BTN_FIGHT, BTN_ACT, BTN_ITEM, BTN_MERCY};

    static CompoundTag state() { return state; }

    public static boolean isDrawingTargetBar() {
        var player = Minecraft.getInstance().player;
        if (!visible() || isHuman() || player == null) return false;
        return player.getUseItem().is(CharaItems.KNIFE) || Util.getMillis() < targetFadeUntil
                || state.getInt("riposte") > 0 && player.getMainHandItem().is(CharaItems.KNIFE);
    }

    public static boolean visible() {
        return !SREClient.shouldRenderVanillaHud() && SREClient.shouldUseTrainHud() && inRound();
    }

    static boolean inRound() {
        var player = Minecraft.getInstance().player;
        return player != null && !state.isEmpty()
                && !player.isSpectator() && SREGameWorldComponent.KEY.get(player.level()).getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && GameUtils.isPlayerAliveAndSurvival(player)
                && SREGameWorldComponent.KEY.get(player.level()).getRole(player) instanceof CharaRole;
    }

    static void shatter() {
        shatteredAt = Util.getMillis();
        shakeUntil = shatteredAt + 320;
    }

    public static boolean rejectDrop(ItemStack stack) {
        if (!CharaItems.bound(stack)) return false;
        CharaDialogueOverlay.attempt(false, CharaGestureSensor.recordDropAttempt());
        return true;
    }

    public static void inventoryDialogue(GuiGraphics graphics, int mouseX, int mouseY) {
        CharaDialogueOverlay.inventory(graphics, mouseX, mouseY);
    }

    public static boolean rejectMercy() {
        if (!inRound() || isHuman()) return false;
        long now = Util.getMillis();
        if (now >= shakeUntil) playQuiet(CharaSounds.CUT_BUTTON);
        CharaDialogueOverlay.attempt(true, CharaGestureSensor.recordMercyAttempt());
        shakeUntil = now + 160;
        return true;
    }

    static void playQuiet(net.minecraft.sounds.SoundEvent event) {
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
        if (group == 2) {
            if (lastGroup != 2) expandedAt = now;
            lastItem = selected;
        }
        lastGroup = group;
        // 列车状态条的图标下沿距底部 67 像素，留出引导条的位置。
        float scale = Math.min(TrainBottomHudLayout.visibleBarCount() > 0 ? .85F : 1F,
                (graphics.guiWidth() - 8) / 244F);
        guidance(graphics, client, state.getInt("lv"), now, scale);
        graphics.pose().pushPose();
        graphics.pose().translate(Math.round((graphics.guiWidth() - 244 * scale) / 2), graphics.guiHeight() - 60 * scale, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.fill(0, 0, 244, 12, 0xE0000000);
        int level = state.getInt("lv");
        String name = isHuman() ? "Frisk  HOPE " + "I".repeat(Math.clamp(state.getInt("stage"), 1, 3)) : "Chara  LV " + level;
        CharaFont.fit(graphics, name, 2, 1, 62, -1, false);
        float progress = isHuman() ? state.getInt("hope") / 100F : (float) state.getInt("souls") / Math.max(1, state.getInt("threshold"));
        if (level == 19) progress = 1F - (float) (state.getInt("judges") + state.getInt("survivors"))
                / Math.max(1, 2 * SREGameWorldComponent.KEY.get(client.level).getStartingPlayerCount());
        graphics.fill(2, 10, 64, 11, 0xFF503C42);
        graphics.fill(2, 10, 2 + Math.round(62 * Math.clamp(progress, 0, 1)), 11, isHuman() ? 0xFFFFDA6A : 0xFFFF3850);
        hp(graphics, now);
        boolean cut = level >= 2 && selected == 2;
        String skill = isHuman() ? (state.getInt("stage") == 3 ? "SAVE" : "ACT") : cut ? switch (genocideMode()) {
            case CHECK -> "CHK";
            case BREAK -> "BRK";
            case ERASE -> "ERS";
        } : "BLK";
        int cooldown = seconds(state.getInt(isHuman() ? (state.getInt("stage") == 3 ? "mercy" : "act")
                : cut ? cooldownKey(genocideMode()) : "block"));
        if (cooldown > 0) skill += " " + cooldown + "s";
        if (state.getInt("stagger") > 0) skill = text("stagger").getString();
        CharaFont.fit(graphics, starStatusLabel() + " " + skill, 180, 2, 62, 0xFFFFDA6A, true);
        for (int index = 0; index < BUTTONS.length; index++) {
            boolean active = index == group, broken = index == 3 && !isHuman();
            float center = 27.5F + index * 63;
            if (broken && now < shakeUntil) center += Math.round(Math.sin(now * .16) * 2);
            if (broken) {
                BTN_MERCY_BROKEN.draw(graphics, 0, center, 46.5F, .5F);
                fragments(graphics, center, now);
            } else {
                BUTTONS[index].draw(graphics, active ? 1 : 0, center, 46.5F, .5F);
                if (active) HEART.draw(graphics, 0, center - 38.5F * .5F, 46.5F, .5F);
            }
            int middle = Math.round(center);
            if (index == 0 && (!inventory.getItem(1).isEmpty() || selected == 1)) {
                slot(graphics, 0, middle - 10, -1);
                slot(graphics, 1, middle + 10, -1);
            } else if (index == 2 && active) {
                float phase = Math.clamp((now - expandedAt) / 120F, 0, 1);
                float spread = phase * phase * (3 - 2 * phase);
                graphics.pose().pushPose();
                graphics.pose().translate(0, -2, 160);
                int halfSpan = Math.round(10 + 38 * spread);
                graphics.fill(middle - halfSpan - 1, 16, middle + halfSpan + 1, 36, 0xD8000000);
                graphics.fill(middle - 1, 36, middle + 1, 38, 0xFFFFFF00);
                for (int item = 3; item <= 7; item++) {
                    if (item != selected) slot(graphics, item, middle + Math.round((item - 5) * 19 * spread), -1);
                }
                slot(graphics, selected, middle + Math.round((selected - 5) * 19 * spread), -1);
                graphics.pose().popPose();
            } else if (index == 2) {
                int total = 0;
                for (int item = 3; item <= 7; item++) {
                    var stack = inventory.getItem(item);
                    if (stack.isEmpty()) continue;
                    if (inventory.getItem(lastItem).isEmpty()) lastItem = item;
                    total += stack.getCount();
                }
                slot(graphics, lastItem, middle, total);
            } else slot(graphics, FIRST[index], middle, -1);
        }
        graphics.pose().popPose();
        return true;
    }

    static final int CARD_TOP = 91;
    private static final int GOLD = 0xFFFFDA69, CRIMSON = 0xFFED2539;

    private static String label(String key, Object... args) {
        return text(key, args).getString();
    }

    private static String timer(String field) {
        int ticks = state.getInt(field);
        return ticks > 0 ? label("card.seconds", seconds(ticks)) : label("card.ready");
    }

    private static String saveRequirement() {
        int hope = state.getInt("hope");
        if (hope < 70) return label("guide.build");
        if (state.getInt("deeds") < 1) return label("guide.deed");
        if (hope < 100) return label("guide.hope", 100 - hope);
        return label("guide.time", seconds(Math.max(0, 1500 - state.getInt("activeTicks"))));
    }

    private static void frame(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xD8000000);
        g.renderOutline(x, y, w, h, color);
    }

    private static void card(GuiGraphics g, int x, int y, int w, int color, String title, String detail) {
        frame(g, x, y, w, 25, color);
        CharaFont.fit(g, title, x + 4, y + 3, w - 8, color, false);
        CharaFont.fit(g, detail, x + 4, y + 14, w - 8, -1, false);
    }

    private static void guidance(GuiGraphics g, Minecraft client, int level, long now, float scale) {
        int w = g.guiWidth(), h = g.guiHeight();
        String shift = client.options.keyShift.getTranslatedKeyMessage().getString();
        String inventory = client.options.keyInventory.getTranslatedKeyMessage().getString();
        String use = client.options.keyUse.getTranslatedKeyMessage().getString();
        String modeKey = state.getString("mode");
        if (!modeKey.equals("PROTECT") && !modeKey.equals("CALM")) modeKey = "CHECK";
        String mode = label("mode_name." + modeKey);
        int stage = state.getInt("stage"), bells = state.getInt("bellsLeft");
        var heldItem = client.player.getMainHandItem();
        int color = isHuman() ? GOLD : CRIMSON;
        String hint;
        if (heldItem.is(CharaItems.KNIFE) && state.getInt("riposte") > 0) {
            hint = label("guide.knife_riposte", use);
            color = GOLD;
        } else if (heldItem.is(CharaItems.KNIFE) && state.getInt("frenzy") > 0) {
            hint = label("knife_frenzy") + "  " + label("guide.knife", use, shift, use, timer("block"));
            color = 0xFFFF2436 + (int) (32 + 32 * Math.sin(now * .018)) * 0x101;
        } else if (level > 1 && level < 19 && state.getBoolean("nearCorpse")) {
            hint = label("guide.absorb", shift, use);
            color = GOLD;
        } else if (isHuman() && state.getInt("confirmTicks") > 0) {
            hint = label("guide.confirm", seconds(state.getInt("confirmTicks")), use);
            color = 0xFFED2539 + (int) (32 + 32 * Math.sin(now * .012)) * 0x101;
        } else if (heldItem.is(CharaItems.KNIFE)) {
            hint = isHuman() ? label("guide.draw", use)
                    : label("guide.knife", use, shift, use, timer("block"));
        } else if (isHuman() && heldItem.is(CharaItems.ACT)) {
            hint = stage < 2 ? label("guide.check", mode, use)
                    : label("guide.act", mode, use, shift, use, inventory);
        } else if (isHuman() && heldItem.is(CharaItems.MERCY)) {
            if (state.getInt("bond") > 0) hint = label("guide.bond", seconds(state.getInt("bond")));
            else if (state.getInt("mercy") > 0) hint = label("guide.wait", timer("mercy"));
            else hint = stage == 3 ? label("guide.save", use) : label("guide.spare", use, saveRequirement());
        } else if (level >= 2 && heldItem.is(CharaItems.CUT)) {
            String name = label("gmode." + genocideMode());
            hint = level < 7 ? label("guide.gact_locked_switch", name, use) : switch (genocideMode()) {
                case CHECK -> label("guide.gact_check", name, use, shift, use, inventory);
                case BREAK -> label("guide.gact_break", name, use, bells);
                case ERASE -> label("guide.gact_erase", name, use);
            };
        } else {
            hint = label(isHuman() ? "guide.notes" : "guide.shop", inventory);
        }
        int stripY = h - Math.round(60 * scale) - 16;
        int clearance = isDrawingTargetBar() ? 54 : client.crosshairPickEntity instanceof Player
                ? 6 + Math.round(42 * SREClient.playerHUDScale) : 16;
        if (stripY >= h / 2 + clearance) {
            int width = Math.min(244, w - 8), left = (w - width) / 2;
            frame(g, left, stripY, width, 14, color);
            CharaFont.fit(g, hint, left + 4, stripY + 3, width - 8, color, false);
        }

        int width = Math.min(154, (w - 244) / 2 - 12);
        int x = w - width - 6, y = h - CARD_TOP;
        if (width < 94 || y < h / 2 + 4) return;
        String ability = NoellesrolesClient.abilityBind.getTranslatedKeyMessage().getString();
        boolean placed = state.getBoolean("star");
        boolean spent = isHuman() && !placed && state.getBoolean("peaceSaved");
        String star;
        if (state.getBoolean("refugeeHijack")) star = label("card.no_save");
        else if (spent) star = label("card.spent");
        else if (state.getInt("load") > 0) star = label("card.cooldown", timer("load"));
        else if (!placed) star = label(isHuman() ? "card.safety" : "card.empty");
        else if (state.getInt("bond") > 0 || state.getInt("loadLock") > 0) star = label("card.locked");
        else if (state.getInt("starWarm") > 0) star = label("card.warm");
        else star = starLabel() + " " + (isHuman() ? label("card.refuse") : label("card.return", shift, ability));
        card(g, x, y, width, spent ? 0xFF999999 : GOLD, label("card.star", ability), star);
        if (isHuman()) {
            String act = stage < 2 ? label("card.unlock") : label("guide.notes", inventory);
            card(g, x, y + 28, width, -1, label("card.act", mode), timer("act") + " · " + act);
            boolean ready = stage == 3 && state.getInt("mercy") == 0 && state.getInt("bond") == 0;
            String status = state.getInt("bond") > 0 ? timer("bond") : timer("mercy");
            card(g, x, y + 56, width, ready ? GOLD : -1, label(stage == 3 ? "card.save" : "card.spare", status),
                    label("card.hope", state.getInt("hope")));
        } else {
            String cut = label("card.gact", label("gmode_short." + genocideMode()), timer(cooldownKey(genocideMode())));
            if (level >= 7) cut += " · " + label(state.getBoolean("bellArmed") ? "card.gact_bells_armed" : "card.gact_bells", bells);
            card(g, x, y + 28, width, CRIMSON, label("card.block", timer("block")), cut);
            int coins = SREPlayerShopComponent.KEY.get(client.player).balance;
            String food = state.getInt("healsLeft") > 0 && state.getInt("healCd") > 0
                    ? label("card.cooldown", timer("healCd")) : label("card.food", state.getInt("healsLeft"));
            card(g, x, y + 56, width, -1, label("card.shop", inventory, coins), food);
        }
    }

    private static void slot(GuiGraphics graphics, int index, int middle, int preview) {
        var client = Minecraft.getInstance();
        var inventory = client.player.getInventory();
        var stack = inventory.getItem(index);
        boolean broken = index == 8 && !isHuman();
        boolean selected = index == inventory.selected && !broken;
        int left = middle - 9;
        int edge = broken ? 0xFF862332 : selected ? 0xFFFFFF00 : index == 2 && stack.isEmpty() ? 0xFF514B47 : -1;
        graphics.fill(left, 17, left + 18, 35, edge);
        graphics.fill(left + 1, 18, left + 17, 34, selected ? 0xFF382300 : broken ? 0xFF210004 : 0xFF000000);
        if (broken) {
            graphics.pose().pushPose();
            graphics.pose().translate(left + 1, 18, 0);
            CharaEffects.crack(graphics);
            graphics.pose().popPose();
        } else if (!stack.isEmpty()) {
            graphics.renderItem(stack, left + 1, 18, index);
            graphics.renderItemDecorations(client.font, stack, left + 1, 18, "");
        }
        CharaEffects.renderBrokenSlot(graphics, index, left + 1, 18);
        graphics.pose().pushPose();
        graphics.pose().translate(left + 1, 18, 460);
        graphics.pose().scale(.625F, .625F, 1);
        graphics.drawString(client.font, CharaFont.text(Integer.toString(index + 1)), 0, 0, broken ? 0xFFA34048 : 0xFFE8DBBC);
        int count = preview < 0 ? stack.getCount() : preview;
        if (count > (preview < 0 ? 1 : 0)) {
            var number = CharaFont.text(Integer.toString(count));
            graphics.drawString(client.font, number, 26 - client.font.width(number), 17, -1);
        }
        int seconds = seconds(stack.is(CharaItems.CUT) ? state.getInt(cooldownKey(genocideMode())) : remaining(stack.getItem()));
        if (seconds > 0) {
            var label = CharaFont.text(Integer.toString(seconds));
            graphics.drawString(client.font, label, 13 - client.font.width(label) / 2, 8, 0xFFFFD24E);
        }
        graphics.pose().popPose();
    }

    private static void fragments(GuiGraphics graphics, float center, long now) {
        float time = (now - shatteredAt) / 950F;
        if (shatteredAt == 0 || time < 0 || time >= 1) return;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        graphics.setColor(1, 1, 1, Math.min(1, (1 - time) * 3.5F));
        for (int piece = 0; piece < BTN_MERCY_SHATTER.frames; piece++) {
            float pivotX = SHARD_X[piece] * .5F, pivotY = SHARD_Y[piece] * .5F;
            float direction = Math.signum(pivotX);
            float drift = direction * (16 + piece * 13 % 31) * time;
            float fall = (86 * time - 59 - piece * 17 % 42) * time;
            graphics.pose().pushPose();
            graphics.pose().translate(center + pivotX + drift, 46.5F + pivotY + fall, 300);
            graphics.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(direction * time * (105 + piece * 31)));
            BTN_MERCY_SHATTER.draw(graphics, piece, -pivotX, -pivotY, .5F);
            graphics.pose().popPose();
        }
        graphics.setColor(1, 1, 1, 1);
    }

    static String starLabel() {
        if (state.getBoolean("refugeeHijack")) return "★×";
        if (!state.getBoolean("star")) return state.getBoolean("peaceSaved") && isHuman() ? "★×" : "★—";
        var player = Minecraft.getInstance().player;
        var delta = new net.minecraft.world.phys.Vec3(state.getDouble("starX"), state.getDouble("starY"),
                state.getDouble("starZ")).subtract(player.position());
        double relative = Math.toDegrees(Math.atan2(-delta.x, delta.z)) - player.getYRot();
        int index = Math.floorMod((int) Math.round(relative / 45), 8);
        return "★" + CharaFont.DIRECTIONS.substring(index, index + 1) + Math.round(delta.length()) + "m";
    }

    /** 底栏右侧存档星状态：冷却中或预热中优先显示秒数/预热提示，避免按 G 无反馈。 */
    private static String starStatusLabel() {
        if (state.getBoolean("refugeeHijack")) return "★×";
        int loadCd = seconds(state.getInt("load"));
        if (loadCd > 0) return "★" + loadCd + "s";
        if (state.getBoolean("star") && state.getInt("starWarm") > 0) return "★…";
        return starLabel();
    }

    private static void render(GuiGraphics graphics, Minecraft client, float partial) {
        int center = graphics.guiWidth() / 2;
        int bond = state.getInt("bond");
        if (held > 0 || bond > 0) {
            // 引导进度条放在准星正上方，避开准星下方 RoleNameRenderer 玩家名牌。
            int barTop = graphics.guiHeight() / 2 - 18;
            graphics.fill(center - 31, barTop, center + 31, barTop + 5, 0xFF181210);
            int duration = CharaRoleData.BOND_TICKS;
            int progress = held > 0 ? Math.min(60, held * 2) : Math.clamp((duration - bond) * 60 / duration, 0, 60);
            graphics.fill(center - 30, barTop + 1, center - 30 + progress, barTop + 4, 0xFFFFCF31);
        }
        long now = Util.getMillis();
        if (!visible() || isHuman()) return;
        if (client.player.getMainHandItem().is(CharaItems.KNIFE)) knifeGlint(graphics, now);
        boolean charging = client.player.getUseItem().is(CharaItems.KNIFE);
        if (charging) {
            targetFreezeTicks = client.player.getTicksUsingItem() + partial;
            wasChargingKnife = true;
        } else if (wasChargingKnife) {
            wasChargingKnife = false;
            targetFadeUntil = now + 350;
        }
        int riposte = state.getInt("riposte");
        if (!charging && riposte > 0 && client.player.getMainHandItem().is(CharaItems.KNIFE)) {
            int y = graphics.guiHeight() / 2 + 24;
            float ratio = Math.clamp((riposte - partial) / 24F, 0F, 1F);
            int x = center - 84 + Math.round(168 * ratio);
            graphics.fill(center - 84, y, center + 84, y + 5, 0xCC390411);
            graphics.fill(center - 84, y + 1, x, y + 4, CRIMSON);
            graphics.fill(center - 84, y + 2, x, y + 3, GOLD);
            graphics.fill(x - 1, y - 2, x + 1, y + 7, 0xFFFFF3CA);
            graphics.drawCenteredString(client.font, text("knife_double_slash"), center, y + 9, GOLD);
            return;
        }
        if (!charging && now >= targetFadeUntil) return;
        float ticks = targetFreezeTicks;
        float alpha = charging ? 1F : Math.clamp((targetFadeUntil - now) / 350F, 0, 1);
        int top = graphics.guiHeight() / 2 + 14;
        int left = center - 84;
        boolean crit = CharaItems.isPerfectWindow(ticks, wideBar);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        graphics.setColor(1, 1, 1, alpha);
        TARGET_BAR.draw(graphics, 0, center, top + 18, 168F / TARGET_BAR.width);
        int cursorFrame = charging ? (crit ? 1 : 0) : ((int) (now / 55) % 2);
        if (wideBar) {
            int pulse = (int) (156 + 36 * Math.sin(now * .016)) << 24;
            // 加宽绿区严格对应 8..17 刻，确保光标进入边框即可出刀且 100% 完美。
            graphics.fill(center - 28, top + 3, center + 35, top + 33, 0x20FFB328);
            graphics.renderOutline(center - 28, top + 3, 63, 30, pulse | 0xFFCA46);
        }
        TARGET_CURSOR.draw(graphics, cursorFrame, left + CharaItems.knifeCursorPos(ticks) * 7, top + 18, .30F);
        graphics.setColor(1, 1, 1, 1);
    }

    private static void hp(GuiGraphics graphics, long now) {
        int hp = state.getInt("hp"), maxHp = Math.max(1, state.getInt("maxHp"));
        float ratio = (float) hp / maxHp;
        float pulse = ratio < .4F ? .5F + .5F * (float) Math.sin(now * .012) : 0;
        int channel = Math.round(255 - 210 * pulse);
        int color = 0xFFFF0000 | channel << 8;
        int shift = now < hurtUntil ? Math.round((float) Math.sin(now * .13) * 2) : 0;
        HP_NAME.draw(graphics, 0, 74 + shift, 6, .45F);
        graphics.fill(83 + shift, 2, 116 + shift, 10, 0xFF94000A);
        graphics.fill(83 + shift, 2, 83 + shift + Math.round(33 * ratio), 10, color);
        if (isHuman()) {
            CharaFont.fit(graphics, hp + "/" + maxHp, 119, 2, 58, color | channel, false);
            return;
        }
        int left = state.getInt("healsLeft"), cooldown = state.getInt("healCd");
        String food = left == 0 ? " ×0" : cooldown > 0 ? " ·" + seconds(cooldown) + "s" : " ·" + left;
        CharaFont.fit(graphics, hp + "/" + maxHp + food, 119, 2, 58, color | channel, false);
        graphics.fill(83 + shift, 10, 116 + shift, 11, 0xFF573638);
        if (left > 0) {
            float ready = 1F - (float) cooldown / CharaRole.FOOD_HEAL_COOLDOWN;
            graphics.fill(83 + shift, 10, 83 + shift + Math.round(33 * ready), 11, cooldown > 0 ? 0xFFAA702C : 0xFFFFDA6A);
        }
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
        var local = Minecraft.getInstance().player;
        if (stack.is(io.wifi.starrailexpress.index.TMMItems.CROWBAR) && inRound() && local != null
                && (CharaRole.isGenocideActive(local) || state.getBoolean("judgementActive"))) {
            var hint = Component.translatable("hud.noellesroles.chara.crowbar_genocide_cd");
            list.add(CharaClientConfig.enabled() ? CharaFont.style(hint).withColor(0xED2539) : hint.withColor(0xFFB35A));
        }
        boolean chocolate = stack.is(ModItems.CHOCOLATE) && inRound() && !isHuman();
        if (!chocolate && !CharaItems.bound(stack)) return;
        boolean shift = net.minecraft.client.gui.screens.Screen.hasShiftDown();
        String prefix;
        int details;
        if (chocolate) {
            prefix = "item.noellesroles.chocolate.chara";
            tip(list, prefix + ".brief.0", 0xFFE58A);
            tip(list, prefix + ".brief.1", 0xD8D2C5);
            details = 2;
        } else if (stack.is(CharaItems.KNIFE)) {
            boolean real = CharaItems.awakened(stack);
            prefix = "item.noellesroles.chara_knife." + (real ? "real" : "worn");
            tip(list, prefix + ".brief.0", real ? 0xFF6B78 : 0xFFE58A);
            tip(list, prefix + ".brief.1", real ? 0xFFE58A : 0xD8D2C5);
            if (real) {
                int blk = seconds(state.getInt("block"));
                tip(list, "hud.noellesroles.chara." + (blk > 0 ? "block_cd" : "block_ready"), blk > 0 ? 0xFF5555 : 0x8CFF8C, blk);
                if (CharaEffects.isGenocideActive()) tip(list, "hud.noellesroles.chara.genocide_buff", 0xFF3850);
            }
            details = real ? 6 : 2;
        } else if (stack.is(CharaItems.ACT)) {
            String mode = state.getString("mode");
            if (!mode.equals("PROTECT") && !mode.equals("CALM")) mode = "CHECK";
            prefix = "item.noellesroles.chara_act";
            tip(list, prefix + ".mode." + mode, 0xFFE58A);
            tip(list, prefix + ".brief.switch", 0xD8D2C5);
            tip(list, "hud.noellesroles.chara.mode", 0x7AD7FF, Component.translatable("hud.noellesroles.chara.mode_name." + mode));
            details = 3;
        } else if (stack.is(CharaItems.CUT)) {
            prefix = "item.noellesroles.chara_cut";
            tip(list, prefix + ".mode." + genocideMode(), 0xFF6B78);
            tip(list, prefix + ".brief.switch", 0xD8D2C5);
            tip(list, "hud.noellesroles.chara.mode", 0xFF3850, label("gmode." + genocideMode()));
            details = 3;
        } else if (stack.is(CharaItems.MERCY)) {
            boolean ready = CharaItems.ready(stack);
            prefix = ready ? "item.noellesroles.chara_mercy.save" : "item.noellesroles.chara_mercy";
            tip(list, prefix + ".brief.0", ready ? 0xFFF08A : 0xFFDA6A);
            tip(list, prefix + ".brief.1", ready ? 0xFF7078 : 0xD8D2C5);
            details = 3;
        } else return;
        if (shift) for (int i = 0; i < details; i++) {
            String key = prefix + ".shift." + i;
            if (net.minecraft.client.resources.language.I18n.exists(key)) tip(list, key, 0xC7C2BA);
        }
        int ticks = stack.is(CharaItems.CUT) ? state.getInt(cooldownKey(genocideMode())) : remaining(stack.getItem());
        if (chocolate) ticks = Math.max(ticks, state.getInt("healCd"));
        if (ticks > 0) tip(list, "tip.cooldown", 0xFF5555, seconds(ticks) + "s");
        if (!shift) tip(list, "hud.noellesroles.chara.shift_hint", 0x8C8894);
        list.replaceAll(CharaFont::style);
    }

    private static void tip(List<Component> list, String key, int color, Object... args) {
        list.add(CharaFont.style(Component.translatable(key, args)).withColor(color));
    }

    private static void resetKnife() {
        wasChargingKnife = greenCue = turnCue = wideBar = false;
        targetFadeUntil = lastReleaseAt = 0;
        lastReleaseTicks = 0;
        motion = "";
    }

    private static boolean aimedAt(Player player, String key) {
        var targets = state.getList(key, Tag.TAG_STRING);
        return !targets.isEmpty() && KnifeItem.getKnifeTarget(player, 4.2F) instanceof EntityHitResult hit
                && targets.contains(StringTag.valueOf(hit.getEntity().getStringUUID()));
    }

    private static boolean widened(Player player) {
        return state.getInt("frenzy") > 0 || state.getInt("lv") >= 7 && aimedAt(player, "widenedTargets");
    }

    private static boolean perfectAim(Player player, int ticks) {
        return CharaItems.isPerfectWindow(ticks, widened(player)) || aimedAt(player, "vulnerableTargets");
    }

    private static void tickKnife(Minecraft client) {
        var player = client.player;
        if (player == null || !player.getUseItem().is(CharaItems.KNIFE) || isHuman()) {
            greenCue = turnCue = false;
            return;
        }
        int ticks = player.getTicksUsingItem();
        wideBar = widened(player);
        if (!greenCue && CharaItems.isPerfectWindow(ticks, wideBar)) {
            greenCue = true;
            client.getSoundManager().play(SimpleSoundInstance.forUI(CharaSounds.UI_HOVER, 1.45F, .18F));
        }
        if (!turnCue && ticks >= CharaItems.KNIFE_SWEEP_TICKS) {
            turnCue = true;
            client.getSoundManager().play(SimpleSoundInstance.forUI(CharaSounds.UI_HOVER, 1.15F, .22F));
        }
    }

    private static void knifeMotion(String next) {
        long now = Util.getMillis();
        // 本地松手先播，服务端确认同一刀时不重启动作。
        if (motion.equals(next) && now - motionStart < 280) return;
        motion = next;
        motionStart = now;
        if (next.equals("riposte")) {
            wasChargingKnife = false;
            targetFadeUntil = 0;
        }
    }

    public static boolean suppressVanillaKnifeSwing() {
        return !motion.isEmpty() && Util.getMillis() - motionStart < (motion.equals("parry") ? 150 : 280);
    }

    public static void knifePose(PoseStack poses, Player player, ItemStack stack, float partial) {
        if (!CharaItems.awakened(stack)) return;
        long now = Util.getMillis();
        float age = now - motionStart;
        float remaining = state.getInt("guard") - partial;
        int handSign = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
        // 外层混入发生在原版手部平移之前，绕握柄旋转，避免反手时整把刀转出画面。
        poses.translate(.56 * handSign, -.52, -.72);
        if (remaining > 0 || motion.equals("parry") && age < 150) {
            float lift = Math.clamp(Math.min(15 - remaining, remaining) / 2F, 0, 1);
            float recoil = motion.equals("parry") ? Math.max(0, 1 - age / 150F) : 0;
            lift = Math.max(lift, recoil);
            poses.translate(-.18 * handSign * lift, .24 * lift, -.12 * lift + .06 * recoil);
            poses.mulPose(Axis.ZP.rotationDegrees(handSign * (27 * lift + recoil * (34 + 4 * (float) Math.sin(age * .19)))));
        } else if (suppressVanillaKnifeSwing()) {
            if (motion.equals("stab")) {
                float thrust = Math.max(0, Math.min(age / 68F, (210 - age) / 142F));
                poses.translate(-.12 * handSign * thrust, .08 * thrust, -.32 * thrust);
                poses.mulPose(Axis.ZP.rotationDegrees(16 * handSign * thrust));
                poses.translate(-.56 * handSign, .52, .72);
                return;
            }
            float swing = Math.min(1, age / 65F);
            float back = Math.clamp((age - 100) / 180F, 0, 1);
            float weight = 1 - back * back * (3 - 2 * back);
            boolean reverse = motion.equals("riposte");
            float arc = (reverse ? 1 : -1) * (2 * swing - 1) * weight;
            poses.translate(handSign * (-.29 * weight + .25 * arc), .20 * weight + .15 * arc, -.19 * weight);
            poses.mulPose(Axis.ZP.rotationDegrees(handSign * (-48 * arc + (reverse ? 55 : 0) * weight)));
            poses.mulPose(Axis.XP.rotationDegrees(-22 * weight));
        } else if (player.getUseItem().is(CharaItems.KNIFE)) {
            float ticks = player.getTicksUsingItem() + partial;
            float draw = Math.min(1, ticks / 8F);
            boolean green = CharaItems.isPerfectWindow(ticks, wideBar);
            poses.translate(.075 * handSign * draw, -.075 * draw + (green ? .008 * Math.sin(now * .16) : 0),
                    .055 * draw - (green ? .11 : 0));
            poses.mulPose(Axis.ZP.rotationDegrees(-16 * handSign * draw));
            poses.mulPose(Axis.YP.rotationDegrees(12 * handSign * draw));
        } else if (state.getInt("riposte") > 0) {
            float left = state.getInt("riposte") - partial;
            float ready = Math.clamp(Math.min(24 - left, left) / 3F, 0, 1);
            poses.translate(-.54 * handSign * ready, (.05 + .012 * Math.sin(now * .009)) * ready, -.19 * ready);
            poses.mulPose(Axis.ZP.rotationDegrees(104 * handSign * ready));
        }
        poses.translate(-.56 * handSign, .52, .72);
    }

    private static void knifeGlint(GuiGraphics g, long now) {
        long age = now - motionStart;
        if (age >= 140 || !CharaClientConfig.enabled() || !Minecraft.getInstance().options.getCameraType().isFirstPerson()
                || !motion.equals("perfect") && !motion.equals("riposte")) return;
        int sign = motion.equals("riposte") ? 1 : -1;
        float t = age / 140F;
        int alpha = Math.round(74 * (1 - t)) << 24;
        var poses = g.pose();
        poses.pushPose();
        poses.translate(g.guiWidth() / 2F, g.guiHeight() / 2F, 0);
        poses.mulPose(Axis.ZP.rotationDegrees(sign > 0 ? 34 : -34));
        int head = Math.round((t * 2 - 1) * 106) * sign;
        for (int x = -100; x <= 100; x += 4) {
            if (Math.abs(x) < 16 || Math.abs(x - head) > 68) continue;
            int y = x * x / 950;
            g.fill(x, y, x + 4, y + 3, alpha | 0xFF1834);
            g.fill(x, y, x + 4, y + 1, alpha | 0xFFF2DE);
        }
        poses.popPose();
    }

    private static Component text(String key, Object... args) {
        return CharaFont.style(Component.translatable("hud.noellesroles.chara." + key, args));
    }
}
