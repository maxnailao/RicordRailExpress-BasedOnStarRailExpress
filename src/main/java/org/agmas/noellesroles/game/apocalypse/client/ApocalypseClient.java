package org.agmas.noellesroles.game.apocalypse.client;

import dev.doctor4t.ratatouille.util.TextUtils;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.RolePassive;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.particle.HandParticle;
import io.wifi.starrailexpress.client.render.TMMRenderLayers;
import org.agmas.noellesroles.game.apocalypse.DualityCombat;
import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.util.TMMItemTooltips;
import io.wifi.starrailexpress.event.ClientHeldItemSwitchEvent;
import io.wifi.starrailexpress.event.OnGetInstinctHighlight;
import io.wifi.starrailexpress.index.TMMSounds;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.MomentMusicClient;
import org.agmas.noellesroles.client.hud.UniversalShieldHud;
import org.agmas.noellesroles.game.apocalypse.ApocalypseCinematicPayload;
import org.agmas.noellesroles.game.apocalypse.ApocalypseItems;
import org.agmas.noellesroles.game.apocalypse.ApocalypseSyncPayload;
import org.agmas.noellesroles.game.apocalypse.ApocalypseSyncPayload.Highlight;
import org.agmas.noellesroles.game.apocalypse.ApocalypseSyncPayload.Line;
import org.agmas.noellesroles.game.apocalypse.ApocalypseSyncPayload.LineState;
import org.agmas.noellesroles.game.apocalypse.ApocalypseSyncPayload.Stage;
import org.agmas.noellesroles.game.moment.MomentType;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.constants.SERoles;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.UUID;

public final class ApocalypseClient {
    private static final int PADDING = 7;
    private static final int FLASH_MILLIS = 1500;
    private static final String STATUS_BAR_ID = "apocalypse_moment";
    private static final Field STATUS_BARS = statusBarsField();
    static final int[] SEAL_COLORS = { 0xFF73F57A, 0xFFFF3833, 0xFFA34DFF, 0xFF70F2FF, 0xFFF4C860, 0xFFC81E32 };
    private static final int[] SHADER_COLORS = { 0xFF3CE05A, 0xFFF5291F, 0xFF7D24D6, 0xFF2EC8E6, 0xFFF4C860, 0xFFC81E32 };
    private static final float[] AMBIENT_LEVELS = { 0F, 0.72F, 0.84F, 0.96F, 1.08F };

    private static final Map<String, Long> flashes = new HashMap<>();
    private static final Map<Integer, Highlight> highlights = new HashMap<>();
    private static final float[] previousKnightWeights = new float[4];
    private static final float[] knightWeights = new float[4];
    private static ApocalypseSyncPayload snapshot;
    private static ClientLevel syncedLevel;
    private static long stageChangedAt;

    private static int revealedMask;
    private static int lastStatusBarMask;
    private static int postAccent = 0;
    private static long renderedWorldFrame;
    private static float previousAmbient;
    private static float ambient;
    private static ApocalypseCinematic cinematic;
    private static int bountyCooldown;
    private static int paleHookCooldown;
    private static int bountyRemaining;
    private static long shakeStartTick = Long.MIN_VALUE / 2;
    private static int shakeDurationTicks = 0;
    private static float shakePeakStrength = 0F;
    private static Item lastMainHandItem = null;

    private ApocalypseClient() { }

    private static void judgementFlash(int color, float size, float alpha) {
        SREClient.handParticleManager.spawn(new HandParticle()
                .setTexture(io.wifi.StarRailExpressID.watheId("textures/particle/gunshot.png"))
                .setPos(.10F, .27F, -.21F).setMaxAge(3).setSize(size)
                .setVelocity(0, 0, 0).setLight(15, 15)
                .setColor(new java.awt.Color(color)).setAlpha(alpha, 0)
                .setRenderLayer(TMMRenderLayers::additive));
    }

    public static void register() {
        ApocalypseItems.clientJudgementShotHook = (player, hand) -> {
            var target = DualityCombat.judgementTarget(player, 28);
            player.setXRot(player.getXRot() - 3.6F);
            judgementFlash(0xFF163C, .36F, 1F);
            judgementFlash(0x69BDFF, .54F, .48F);
            if (target instanceof net.minecraft.world.phys.EntityHitResult)
                io.wifi.starrailexpress.compat.CrosshairaddonsCompat.arrowHit();
            triggerImpactShake(.75F, 5);
        };
        ItemProperties.register(ApocalypseItems.CONQUEST_BOW, ResourceLocation.withDefaultNamespace("pull"),
                (stack, level, entity, seed) -> entity == null || entity.getUseItem() != stack
                        ? 0F : (stack.getUseDuration(entity) - entity.getUseItemRemainingTicks()) / 20F);
        ItemProperties.register(ApocalypseItems.CONQUEST_BOW, ResourceLocation.withDefaultNamespace("pulling"),
                (stack, level, entity, seed) -> entity != null && entity.isUsingItem() && entity.getUseItem() == stack
                        ? 1F : 0F);
        ClientPlayNetworking.registerGlobalReceiver(ApocalypseSyncPayload.ID,
                (payload, context) -> accept(context.client(), payload));
        ClientPlayNetworking.registerGlobalReceiver(ApocalypseCinematicPayload.ID,
                (payload, context) -> context.client().execute(() -> startCinematic(context.client(), payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear(null));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean running = SREClient.gameComponent != null && SREClient.gameComponent.isRunning();
            if (!running || syncedLevel != client.level) {
                if (syncedLevel != null) {
                    if (!running) SeventhSealVoteHud.endGame();
                    clear(running ? client.level : null);
                }
                return;
            }
            previousAmbient = ambient;
            for (int i = 0; i < 4; i++) {
                previousKnightWeights[i] = knightWeights[i];
                float targetWeight = (revealedMask & (1 << i)) != 0 ? 1F : 0F;
                float rate = targetWeight > knightWeights[i] ? 0.14F : 0.22F;
                knightWeights[i] = Mth.lerp(rate, knightWeights[i], targetWeight);
                if (Math.abs(targetWeight - knightWeights[i]) < 0.001F) knightWeights[i] = targetWeight;
            }
            int seals = Mth.clamp(Integer.bitCount(revealedMask), 0, 4);
            float target = MomentMusicClient.current() == MomentType.DESPERADO ? 0F : AMBIENT_LEVELS[seals];
            ambient = Mth.lerp(0.18F, ambient, target);
            if (Math.abs(target - ambient) < 0.001F) ambient = target;
            if (cinematic != null && cinematic.elapsed() >= ApocalypseCinematic.DURATION_MS) cinematic = null;
            if (snapshot != null && !snapshot.bountyPaused() && !client.isPaused() && !SeventhSealVoteHud.locked()) {
                if (bountyCooldown > 0) bountyCooldown--;
                if (paleHookCooldown > 0) paleHookCooldown--;
                if (bountyRemaining > 0) bountyRemaining--;
            }
        });
        OnGetInstinctHighlight.EVENT.register(ApocalypseClient::highlightColor);
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
        WorldRenderEvents.END.register(context -> renderedWorldFrame++);
        ItemTooltipCallback.EVENT.register(ApocalypseClient::appendItemTooltips);
        ClientHeldItemSwitchEvent.EVENT.register(ApocalypseClient::onHeldItemSwitch);
        ApocalypseWorldRenderer.register();
        ApocalypseParticles.register();
        Act2WorldEasterEgg.register();
    }

    private static void appendItemTooltips(ItemStack stack, Item.TooltipContext context,
            net.minecraft.world.item.TooltipFlag flag, List<Component> list) {
        Item item = stack.getItem();
        if (DualityHud.bitterness() > 0 && (stack.getUseAnimation() == net.minecraft.world.item.UseAnim.EAT
                || stack.getUseAnimation() == net.minecraft.world.item.UseAnim.DRINK || stack.is(net.minecraft.world.item.Items.CAKE)))
            list.add(Component.translatable("apocalypse.dual.bitter").withColor(0x8DB34A));
        if (item == ApocalypseItems.SOUL_LANTERN || item == ApocalypseItems.JUDGEMENT_REVOLVER)
            list.add(Component.translatable(item.getDescriptionId() + ".tooltip").withColor(0xD8DCE6));
        if (item == ApocalypseItems.CONQUEST_BOW
                || item == ApocalypseItems.STRIFE_GREATSWORD
                || item == ApocalypseItems.SOUL_LANTERN || item == ApocalypseItems.JUDGEMENT_REVOLVER
                || item == ApocalypseItems.PALE_SCYTHE) {
            addWeaponCooldownTooltip(item, list);
        }
        if (item == ApocalypseItems.CONQUEST_BOW
                || item == ApocalypseItems.PESTILENCE_ARROW
                || item == ApocalypseItems.STRIFE_GREATSWORD
                || item == ApocalypseItems.PALE_SCYTHE
                || ApocalypseItems.isSeal(stack)) {
            list.addAll(TextUtils.getTooltipForItem(item,
                    Style.EMPTY.withColor(TMMItemTooltips.REGULAR_TOOLTIP_COLOR)));
        }
    }

    private static void addWeaponCooldownTooltip(Item item, List<Component> list) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        ItemCooldowns cooldowns = mc.player.getCooldowns();
        if (!cooldowns.isOnCooldown(item)) return;
        ItemCooldowns.CooldownInstance entry = cooldowns.cooldowns.get(item);
        if (entry == null) return;
        int timeLeft = entry.endTime - cooldowns.tickCount;
        if (timeLeft <= 0) return;
        int minutes = timeLeft / 1200;
        int seconds = (timeLeft - minutes * 1200) / 20;
        String countdown = (minutes > 0 ? minutes + "m" : "") + (seconds > 0 ? seconds + "s" : "");
        if (!countdown.isEmpty()) {
            list.add(Component.translatable("tip.cooldown", countdown).withColor(TMMItemTooltips.COOLDOWN_COLOR));
        }
    }

    private static void onHeldItemSwitch(net.minecraft.client.player.LocalPlayer player, ItemStack mainHand, ItemStack offHand) {
        Item item = mainHand.getItem();
        boolean changed = item != lastMainHandItem;
        lastMainHandItem = item;
        // 装了 Dynamic Surroundings 时由 data/dsurround/tags/item/effects/{swords,bows}.json 统一发声，避免双重切出音效
        if (!changed || mainHand.isEmpty()) return;
        if (item == ApocalypseItems.JUDGEMENT_REVOLVER) {
            player.playSound(TMMSounds.ITEM_REVOLVER_CLICK,.8f,.85f);
            return;
        }
        if (item == ApocalypseItems.SOUL_LANTERN) {
            player.playSound(SoundEvents.BELL_RESONATE,.35f,1.45f);
            return;
        }
        if (FabricLoader.getInstance().isModLoaded("dsurround")) return;
        if (item == ApocalypseItems.STRIFE_GREATSWORD) {
            player.playSound(TMMSounds.ITEM_KNIFE_PREPARE, 0.7F, 0.78F);
        } else if (item == ApocalypseItems.PALE_SCYTHE) {
            player.playSound(TMMSounds.ITEM_KNIFE_PREPARE, 0.7F, 0.65F);
        } else if (item == ApocalypseItems.CONQUEST_BOW) {
            player.playSound(SoundEvents.CROSSBOW_LOADING_START.value(), 0.55F, 0.95F);
        }
    }

    private static void clear(ClientLevel effectLevel) {
        if (effectLevel == null || syncedLevel != null) DualityHud.clear();
        syncedLevel = null;
        snapshot = null;
        flashes.clear();
        highlights.clear();
        revealedMask = 0;
        postAccent = 0;
        previousAmbient = ambient = 0F;
        Arrays.fill(previousKnightWeights, 0F);
        Arrays.fill(knightWeights, 0F);
        paleHookCooldown = bountyCooldown = bountyRemaining = 0;
        cinematic = null;
        lastMainHandItem = null;
        ApocalypseBorderParticles.clear();
        ApocalypseParticles.useLevel(effectLevel);
        shakeDurationTicks = 0;
        shakePeakStrength = 0F;
        if (lastStatusBarMask != 0) {
            StatusBarHUD.getInstance().removeStatusBar(STATUS_BAR_ID);
            lastStatusBarMask = 0;
        }
    }

    public static float cameraShake(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || shakeDurationTicks <= 0 || shakePeakStrength <= 0F
                || SREClientConfig.instance().disableScreenShake || AdvancedCameraDirector.shouldOverride()) {
            return 0F;
        }
        float age = (mc.level.getGameTime() - shakeStartTick) + partialTick;
        if (age < 0F || age >= shakeDurationTicks) {
            return 0F;
        }
        float fade = 1F - age / shakeDurationTicks;
        return shakePeakStrength * fade * fade;
    }

    static void triggerImpactShake(float strength, int durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float current = cameraShake(0F);
        if (strength >= current) {
            shakeStartTick = mc.level.getGameTime();
            shakeDurationTicks = Math.max(4, durationTicks);
            shakePeakStrength = Mth.clamp(strength, 0F, 3.6F);
        }
    }

    static ApocalypseCinematic preview(ApocalypseCinematicPayload payload, int ordinal) {
        return new ApocalypseCinematic(payload, knightRole(payload.knight()).getName(),
                knightFlagSprite(payload.knight()), ordinal, Util.getMillis());
    }

    public static void previewActOne(String knightId) {
        var mc = Minecraft.getInstance();
        int ordinal = knightOrdinal(knightId);
        if (ordinal < 0 || ordinal >= 4 || mc.player == null || mc.level == null) return;
        var payload = new ApocalypseCinematicPayload(knightId, ordinal + 1, 1 << ordinal, mc.player.getScoreboardName());
        DualityHud.beginAwakening(payload, ordinal);
        var point = mc.player.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, mc.player.getYRot()).scale(4));
        ApocalypseParticles.previewAwakening(mc.level, point, ordinal);
        ApocalypseBorderParticles.onKnightAwakened(ordinal);
        playRevealSounds(payload);
        ApocalypseSounds.ui(SoundEvents.LIGHTNING_BOLT_THUNDER, .5f + .1f * payload.stage(), .85f);
        triggerImpactShake(2.6f + .3f * ordinal, 28);
    }

    static void clearPreview() {
        shakeDurationTicks = 0;
        shakePeakStrength = 0;
        ApocalypseBorderParticles.clear();
        ApocalypseParticles.clearPreview();
        ApocalypseSounds.clearPreview();
    }

    private static void startCinematic(Minecraft client, ApocalypseCinematicPayload payload) {
        if (client.level == null) return;
        if (DualityHud.previewing()) DualityHud.clearPreview();
        if (syncedLevel != client.level) clear(client.level);
        syncedLevel = client.level;
        revealedMask = payload.revealedMask();
        updateStatusBar();
        int ordinal = knightOrdinal(payload.knight());
        SRERole role = knightRole(payload.knight());
        if (ordinal < 0 || role == null) return;
        if (ordinal >= 4) ApocalypseSounds.play(ordinal == 4 ? "soul_awaken" : "judge_awaken", null);
        else if (client.player != null) playRevealSounds(payload);
        postAccent = SHADER_COLORS[ordinal];
        ApocalypseBorderParticles.onKnightAwakened(ordinal);
        cinematic = new ApocalypseCinematic(payload, role.getName(), knightFlagSprite(payload.knight()), ordinal, Util.getMillis());
        shakeStartTick = client.level.getGameTime();
        shakeDurationTicks = 28;
        shakePeakStrength = 2.6F + Mth.clamp(payload.stage() - 1, 0, 3) * 0.3F;
    }

    // 固定音效跟随演出包播放，停电与雷声的变化仍由服务端决定。
    private static void playRevealSounds(ApocalypseCinematicPayload payload) {
        ApocalypseSounds.ui(SoundEvents.GLASS_BREAK, 0.68F, 0.85F);
        ApocalypseSounds.ui(SoundEvents.WITHER_SPAWN, 0.78F, 0.50F);
        switch (payload.knight()) {
            case "white" -> {
                ApocalypseSounds.ui(SoundEvents.ELDER_GUARDIAN_CURSE, 0.70F, 0.62F);
                ApocalypseSounds.ui(SoundEvents.BREWING_STAND_BREW, 0.68F, 0.54F);
            }
            case "red" -> {
                ApocalypseSounds.ui(SoundEvents.RAVAGER_ROAR, 0.86F, 0.68F);
                ApocalypseSounds.ui(SoundEvents.ANVIL_LAND, 0.80F, 0.44F);
                ApocalypseSounds.ui(SoundEvents.FIRECHARGE_USE, 1.14F, 0.60F);
            }
            case "black" -> {
                ApocalypseSounds.ui(SoundEvents.ENDER_DRAGON_GROWL, 0.64F, 0.65F);
                ApocalypseSounds.ui(SoundEvents.PORTAL_TRAVEL, 0.62F, 0.34F);
            }
            case "pale" -> {
                ApocalypseSounds.ui(SoundEvents.WARDEN_SONIC_BOOM, 0.75F, 0.58F);
                ApocalypseSounds.ui(SoundEvents.SOUL_ESCAPE.value(), 0.85F, 0.74F);
                ApocalypseSounds.ui(SoundEvents.WITHER_DEATH, 1.12F, 0.44F);
            }
        }
        ApocalypseSounds.ui(SoundEvents.BELL_RESONATE, 0.65F + payload.stage() * 0.07F, 0.85F);
    }

    public static boolean wantsPostShader() {
        if (SeventhSealVoteHud.mode() != 0 || DualityHud.active() || ChronicleClient.wantsPostShader() || DualityHud.previewing()) return true;
        Minecraft client = Minecraft.getInstance();
        return client.level != null && client.level == syncedLevel && client.player != null
                && SREClient.gameComponent != null && SREClient.gameComponent.isRunning()
                && (ambient > 0.001F || previousAmbient > 0.001F || shockProgress() < 1F);
    }

    public static long renderedWorldFrame() {
        return renderedWorldFrame;
    }

    public static float ambientStrength(float partialTick) {
        if (DualityHud.previewKnight() >= 0) return .72f;
        return Mth.lerp(Mth.clamp(partialTick, 0F, 1F), previousAmbient, ambient);
    }

    public static float knightWeight(int ordinal, float partialTick) {
        if (DualityHud.previewKnight() >= 0) return ordinal == DualityHud.previewKnight() ? 1 : 0;
        if (ordinal < 0 || ordinal >= 4) return 0F;
        return Mth.lerp(Mth.clamp(partialTick, 0F, 1F), previousKnightWeights[ordinal], knightWeights[ordinal]);
    }

    public static float shockProgress() {
        if (DualityHud.previewing()) return DualityHud.previewShock();
        return cinematic == null || MomentMusicClient.current() == MomentType.DESPERADO
                ? 1F : Mth.clamp(cinematic.elapsed() / 760F, 0F, 1F);
    }

    public static int postAccent() {
        if (DualityHud.previewKnight() >= 0) return SHADER_COLORS[DualityHud.previewKnight()];
        return postAccent != 0 ? postAccent : SHADER_COLORS[0];
    }

    public static int sealCount() {
        return Mth.clamp(Integer.bitCount(revealedMask), 1, 4);
    }

    static int revealedMask() {
        return revealedMask;
    }

    public static boolean hasBountyState() {
        return snapshot != null && snapshot.stage() == Stage.KNIGHT && "red".equals(snapshot.knight())
                && Minecraft.getInstance().level == syncedLevel;
    }

    public static int bountyCooldown() {
        return hasBountyState() ? bountyCooldown : 0;
    }

    public static boolean bountyPaused() {
        return hasBountyState() && snapshot.bountyPaused();
    }

    public static UUID bountyTarget() {
        return hasBountyState() && bountyRemaining > 0 ? snapshot.bountyTarget() : null;
    }

    public static int secondsLeft(int ticks) {
        return (Math.max(0, ticks) + 19) / 20;
    }

    public static int bountySeconds() {
        return hasBountyState() ? secondsLeft(bountyRemaining) : 0;
    }

    private static Field statusBarsField() {
        try {
            Field field = StatusBarHUD.class.getDeclaredField("statusBars");
            return field.trySetAccessible() ? field : null;
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static int cinematicDockY(Minecraft client) {
        if (client.screen != null || STATUS_BARS == null) return 44;
        try {
            // StatusBarHUD starts at y=20 (height 12, spacing 12 -> 24 px pitch per bar).
            var bars = (Map<?, ?>) STATUS_BARS.get(StatusBarHUD.getInstance());
            return Math.max(44, 44 + Math.max(0, bars.size() - 1) * 24);
        } catch (IllegalAccessException ignored) {
            return 44;
        }
    }

    static void restoreStatusBar() {
        lastStatusBarMask = 0;
        updateStatusBar();
    }

    private static void updateStatusBar() {
        if (DualityHud.previewing() || (revealedMask & 48) != 0) return;
        int count = Integer.bitCount(revealedMask);
        if (count <= 0) {
            if (lastStatusBarMask != 0) {
                StatusBarHUD.getInstance().removeStatusBar(STATUS_BAR_ID);
                lastStatusBarMask = 0;
            }
            return;
        }
        if (lastStatusBarMask == revealedMask) return;
        lastStatusBarMask = revealedMask;
        String label = Component.translatable("apocalypse.statusbar.stage." + Math.min(4, count), count, 4).getString();
        float progress = Mth.clamp(count / 4.0F, 0.25F, 1.0F);
        StatusBarHUD.getInstance().addStatusBar(STATUS_BAR_ID, label, () -> progress, 60L * 60L * 1000L, true);
    }

    private static void accept(Minecraft client, ApocalypseSyncPayload incoming) {
        if (syncedLevel != client.level) {
            clear(client.level);
            syncedLevel = client.level;
        }
        if (incoming.revealedMask() == 0 && revealedMask != 0) {
            // 最后一名骑士退场时，第七印可能已进入缓冲、投票或决战。
            clear(SeventhSealVoteHud.active() ? client.level : null);
            syncedLevel = client.level;
        }
        highlights.clear();
        for (Highlight mark : incoming.highlights()) {
            highlights.putIfAbsent(mark.entityId(), mark);
        }
        int newSeals = incoming.revealedMask() & ~revealedMask & 15;
        if (newSeals != 0) {
            postAccent = SHADER_COLORS[31 - Integer.numberOfLeadingZeros(newSeals)];
        } else if (postAccent == 0 && (incoming.revealedMask() & 15) != 0) {
            postAccent = SHADER_COLORS[31 - Integer.numberOfLeadingZeros(incoming.revealedMask() & 15)];
        }
        revealedMask = incoming.revealedMask();
        bountyCooldown = incoming.bountyCooldownTicks();
        paleHookCooldown = incoming.secondaryCooldownTicks();
        bountyRemaining = incoming.bountyRemainingTicks();
        updateStatusBar();

        ApocalypseSyncPayload previous = snapshot;
        snapshot = incoming;
        boolean sameKnight = previous != null && incoming.knight().equals(previous.knight());
        long now = Util.getMillis();
        if (!sameKnight || incoming.stage() != previous.stage()) {
            stageChangedAt = now;
            flashes.clear();
        }
        if (incoming.stage() == Stage.HIDDEN || client.player == null) {
            return;
        }

        MutableComponent completed = Component.empty();
        boolean hasCompletion = false;
        if (sameKnight && previous.stage() == Stage.HOST) {
            for (Line line : incoming.lines()) {
                if (line.state() != LineState.COMPLETE || previous.lines().stream().noneMatch(old ->
                        sameCondition(old, line) && old.state() != LineState.COMPLETE)) {
                    continue;
                }
                flashes.put(line.key(), now + FLASH_MILLIS);
                if (hasCompletion) {
                    completed.append(" · ");
                }
                completed.append(lineText(line));
                hasCompletion = true;
            }
        }
        if (hasCompletion) {
            client.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1.2F);
        }

        MutableComponent notice = Component.empty();
        if (hasCompletion) {
            notice.append(Component.translatable("apocalypse.hud.completed", completed));
        }
        if (incoming.resonance() && (!sameKnight || !previous.resonance()) && incoming.stage() == Stage.HOST) {
            client.player.playSound(SoundEvents.BELL_RESONATE, 0.65F, 1.4F);
            appendNotice(notice, Component.translatable("apocalypse.hud.resonance_notice"));
        }
        if (incoming.stage() == Stage.SEALED && (!sameKnight || previous.stage() != Stage.SEALED)) {
            if (knightOrdinal(incoming.knight()) < 4) client.player.playSound(SoundEvents.BELL_BLOCK, 0.8F, 0.55F);
            appendNotice(notice, sealedText(incoming));
        }
        if (!notice.getSiblings().isEmpty()) {
            client.player.displayClientMessage(notice, true);
        }
    }

    private static void appendNotice(MutableComponent notice, Component addition) {
        if (!notice.getSiblings().isEmpty()) {
            notice.append("  ·  ");
        }
        notice.append(addition);
    }

    private static boolean sameCondition(Line left, Line right) {
        return left.key().replace("_resonance", "").equals(right.key().replace("_resonance", ""));
    }

    public static int highlightColor(Entity target, boolean instinct) {
        if (target.level() != syncedLevel || SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) {
            return -1;
        }
        Highlight mark = highlights.get(target.getId());
        return mark != null && (!mark.instinctOnly() || instinct) ? mark.color() : -1;
    }

    private static void renderDistantMarks(GuiGraphics graphics, Minecraft client) {
        if (client.player == null || client.level == null || client.level != syncedLevel
                || client.options.hideGui || SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()
                || SREClient.getDeathPenaltyType(client.player) != 0 || AdvancedCameraDirector.shouldHideHudForCamera()) return;
        var camera = client.gameRenderer.getMainCamera();
        double width = graphics.guiWidth();
        double height = graphics.guiHeight();
        for (Highlight mark : highlights.values()) {
            if (mark.fallbackPosition() == null || client.level.getEntity(mark.entityId()) != null
                    || mark.instinctOnly() && !SREClient.isInstinctEnabled()) continue;
            Vec3 offset = Vec3.atCenterOf(mark.fallbackPosition()).subtract(camera.getPosition());
            double azimuth = Math.toDegrees(Math.atan2(-offset.x, offset.z));
            double yaw = Mth.wrapDegrees(azimuth - camera.getYRot());
            double pitch = -Math.toDegrees(Math.atan2(offset.y, offset.horizontalDistance())) - camera.getXRot();
            Component label = Component.translatable("apocalypse.hud.distant", Math.round(offset.length()));
            int x = (int) Mth.clamp(width * (0.5 + yaw / 100), 12, width - 12);
            int y = (int) Mth.clamp(height * (0.53 + pitch / 100), height * 0.36, height * 0.72);
            graphics.drawCenteredString(client.font, label, x, y, mark.color());
        }
    }

    private static int bottomRightAnchorY(GuiGraphics graphics, Minecraft client) {
        int h = graphics.guiHeight();
        SRERole role = SREClient.getCachedPlayerRole();
        int bottom = h - 20;
        if (role == null) return UniversalShieldHud.reservedTopY(graphics, client, bottom);
        int visibleSkills = (int) RoleSkill.getDefinitions(role).stream()
                .filter(RoleSkill.Definition::showOnHud).count();
        int cardCount = visibleSkills + (RolePassive.getDefinitions(role).isEmpty() ? 0 : 1);
        if (cardCount > 0) bottom -= cardCount * 14 + (cardCount - 1) * 2;
        return UniversalShieldHud.reservedTopY(graphics, client, bottom);
    }

    private static boolean holdingPaleScythe(Minecraft client) {
        return client.player != null && client.player.getMainHandItem().is(ApocalypseItems.PALE_SCYTHE)
                && SREClient.getCachedPlayerRole() == ModRoles.PALE_KNIGHT;
    }

    private static void renderWeaponCooldown(GuiGraphics graphics, Minecraft client, int bottomY) {
        if (client.player == null || client.screen != null || client.options.hideGui
                || !SREClient.isPlayerAliveAndInSurvival() || AdvancedCameraDirector.shouldHideHudForCamera()) return;
        var held = client.player.getMainHandItem();
        Item item = held.getItem();
        if (item != ApocalypseItems.JUDGEMENT_REVOLVER && item != ApocalypseItems.SOUL_LANTERN
                && item != ApocalypseItems.CONQUEST_BOW
                && item != ApocalypseItems.STRIFE_GREATSWORD
                && item != ApocalypseItems.PALE_SCYTHE) return;
        if (holdingPaleScythe(client)) {
            boolean ready = paleHookCooldown == 0;
            Component hook = ready ? Component.translatable("apocalypse.hud.pale_hook_ready")
                    : Component.translatable("apocalypse.hud.pale_hook_cooldown",
                            String.format(Locale.ROOT, "%.1f", paleHookCooldown / 20F));
            int right = graphics.guiWidth() - 6;
            int left = right - client.font.width(hook) - 12;
            int top = bottomY - client.font.lineHeight - 6;
            graphics.fillGradient(left, top, right, bottomY, ready ? 0xCE176273 : 0xCC102936, 0xC2071823);
            graphics.renderOutline(left, top, right - left, bottomY - top, ready ? 0xFFB6FAFF : SEAL_COLORS[3]);
            graphics.drawString(client.font, hook, left + 6, top + 3, ready ? 0xFFDBFFFF : SEAL_COLORS[3], true);
            bottomY = top - 4;
        }
        var cooldowns = client.player.getCooldowns();
        if (!cooldowns.isOnCooldown(item)) return;
        var instance = cooldowns.cooldowns.get(item);
        if (instance == null) return;
        int remaining = instance.endTime - cooldowns.tickCount;
        if (remaining <= 0) return;
        Component text = Component.translatable("apocalypse.hud.weapon_cooldown", held.getHoverName(),
                String.format(Locale.ROOT, "%.1f", remaining / 20F));
        int textWidth = client.font.width(text);
        int width = textWidth + 12;
        int height = client.font.lineHeight + 6;
        int x = graphics.guiWidth() - width - 6;
        int y = Math.max(8, bottomY - height);
        int accent = item == ApocalypseItems.JUDGEMENT_REVOLVER ? 0xFFFF5068
                : item == ApocalypseItems.SOUL_LANTERN ? 0xFFFFDA82
                : item == ApocalypseItems.CONQUEST_BOW ? 0xFF73F57A
                : (item == ApocalypseItems.STRIFE_GREATSWORD ? 0xFFFF6E66 : 0xFFFFCD82);
        graphics.fillGradient(x, y, x + width, y + height, 0xCC2A141A, 0xB8180C12);
        graphics.fill(x, y, x + 2, y + height, accent);
        if (item == ApocalypseItems.JUDGEMENT_REVOLVER)
            graphics.fill(x+width-2,y,x+width,y+height,0xFF478AFF);
        graphics.drawString(client.font, text, x + 6, y + 3, accent, true);
    }

    private static int renderKnightStatus(GuiGraphics graphics, Font font, ApocalypseSyncPayload state, int bottomY) {
        if (state.lines().isEmpty()) return bottomY;
        Line line = state.lines().getFirst();
        Component status = "apocalypse.hud.red.status".equals(line.key())
                ? bountyRemaining > 0 && !line.args().isEmpty()
                        ? Component.translatable(line.key(), line.args().getFirst(), bountySeconds())
                        : Component.translatable("apocalypse.hud.red.status_idle")
                : lineText(line);
        MutableComponent text = status.copy();
        int available = graphics.guiWidth() - 24;
        if (available < 20) return bottomY;
        int textWidth = font.width(text);
        float scale = Math.min(1F, (Math.min(available, 245) - 10F) / Math.max(1, textWidth));
        int width = Mth.ceil(textWidth * scale) + 10;
        int height = Mth.ceil(font.lineHeight * scale) + 6;
        int x = graphics.guiWidth() - width - 6;
        int y = Math.max(8, bottomY - height);
        int accent = knightColor(state.knight());
        graphics.fillGradient(x, y, x + width, y + height, 0xDD221924, 0xC4110D18);
        graphics.fill(x, y, x + 2, y + height, accent);
        graphics.pose().pushPose();
        graphics.pose().translate(x + 6F, y + 3F, 0F);
        graphics.pose().scale(scale, scale, 1F);
        graphics.drawString(font, text, 0, 0, accent, true);
        graphics.pose().popPose();
        return y;
    }

    private static void render(GuiGraphics graphics) {
        if (SeventhSealVoteHud.cinematic()) return;
        Minecraft client = Minecraft.getInstance();
        int bottomRightY = bottomRightAnchorY(graphics, client);
        ApocalypseSyncPayload state = snapshot;
        boolean showCard = state != null && state.stage() != Stage.HIDDEN && canShow(client, state);
        if (client.level != null && (client.level == syncedLevel || DualityHud.previewing()) && !client.options.hideGui
                && client.screen == null && !AdvancedCameraDirector.shouldHideHudForCamera()
                && (DualityHud.previewing() || SREClient.gameComponent != null && SREClient.gameComponent.isRunning())
                && MomentMusicClient.current() != MomentType.DESPERADO) {
            float partial = client.getTimer().getGameTimeDeltaPartialTick(false);
            int skillHudTop = SREClient.isPlayerAliveAndInSurvival() ? bottomRightY : graphics.guiHeight() - 20;
            if (showCard && state.stage() == Stage.KNIGHT) {
                skillHudTop -= client.font.lineHeight + 10;
                skillHudTop -= client.font.lineHeight + 10;
            }
            if (holdingPaleScythe(client)) skillHudTop -= client.font.lineHeight + 10;
            ApocalypseBorderParticles.render(graphics, client, DualityHud.mask(), ambientStrength(partial),
                    DualityHud.active() ? StatusBarHUD.getInstance().getOccupiedBottomEdge()+78
                            : cinematicDockY(client) - 12, Math.max(8, skillHudTop));
        }
        DualityHud.render(graphics, client, bottomRightY);
        renderDistantMarks(graphics, client);
        if (cinematic != null && client.level == syncedLevel && client.screen == null && !client.options.hideGui
                && !DualityHud.previewing() && !ChronicleClient.isShaderActive()) {
            cinematic.render(graphics, client.font, DualityHud.active() ? StatusBarHUD.getInstance().getOccupiedBottomEdge()+40 : cinematicDockY(client));
        }

        if (showCard && state.stage() == Stage.KNIGHT) {
            if (knightOrdinal(state.knight()) >= 4) bottomRightY -= DualityHud.cardHeight();
            else bottomRightY = renderKnightStatus(graphics, client.font, state, bottomRightY - 4);
        }
        renderWeaponCooldown(graphics, client, bottomRightY - 4);

        if (!showCard || state.stage() == Stage.KNIGHT) {
            return;
        }
        Font font = client.font;
        long now = Util.getMillis();
        SRERole role = knightRole(state.knight());
        if (role == null) {
            return;
        }
        Component title = state.resonance() ? Component.translatable("apocalypse.hud.resonance")
                : Component.translatable("apocalypse.hud.title", role.getName());
        List<Row> rows = new ArrayList<>();
        if (state.stage() == Stage.SEALED) {
            float pulse = 0.5F + 0.5F * Mth.sin((now % 1600) * Mth.TWO_PI / 1600F);
            int gold = SRETheme.blendColors(SRETheme.GOLD, 0xFFFFF1BD, pulse);
            rows.add(new Row("", sealedText(state), gold, -1F, 0));
        }
        for (Line line : state.lines()) {
            rows.add(row(line, now));
        }
        int maxWidth = Math.min(246, graphics.guiWidth() / 2 - 22);
        if (maxWidth < 52) {
            return;
        }
        int textWidth = font.width(title);
        for (Row row : rows) {
            textWidth = Math.max(textWidth, font.width(row.text()) + symbolWidth(row));
        }
        int cardWidth = Mth.clamp(textWidth + PADDING * 2, Math.min(maxWidth, 108), maxWidth);
        int insideWidth = cardWidth - PADDING * 2;
        List<FormattedCharSequence> titleLines = font.split(title, insideWidth);
        List<List<FormattedCharSequence>> rowLines = new ArrayList<>(rows.size());
        int lineHeight = font.lineHeight + 2;
        int cardHeight = PADDING * 2 + titleLines.size() * lineHeight + 3;
        for (Row row : rows) {
            List<FormattedCharSequence> wrapped = font.split(row.text(), insideWidth - symbolWidth(row));
            rowLines.add(wrapped);
            cardHeight += wrapped.size() * lineHeight + (row.progress() >= 0F ? 5 : 2);
        }
        int x = graphics.guiWidth() - cardWidth - 8;
        int maxY = Math.max(8, bottomRightY - cardHeight - 10);
        int y = Math.min(UniversalShieldHud.topRightSafeY(client), maxY);
        int accent = knightColor(state.knight());
        float slide = 1F - Mth.clamp((now - stageChangedAt) / 180F, 0F, 1F);

        graphics.pose().pushPose();
        graphics.pose().translate(slide * slide * 8F, 0, 0);
        graphics.fillGradient(x, y, x + cardWidth, y + cardHeight, SRETheme.SURFACE_TOP_SOFT,
                SRETheme.withAlpha(SRETheme.SCREEN_BOTTOM, 205));
        graphics.renderOutline(x, y, cardWidth, cardHeight, SRETheme.CARD_BORDER);
        graphics.fill(x + 1, y + 1, x + cardWidth - 1, y + 2, accent);
        graphics.fillGradient(x + 1, y + 2, x + cardWidth - 1, y + 7,
                SRETheme.withAlpha(accent, 57), SRETheme.withAlpha(accent, 0));

        int textY = y + PADDING;
        for (FormattedCharSequence line : titleLines) {
            graphics.drawString(font, line, x + PADDING, textY,
                    state.resonance() ? SRETheme.TITLE : accent, true);
            textY += lineHeight;
        }
        graphics.fill(x + PADDING, textY, x + cardWidth - PADDING, textY + 1, SRETheme.ROW_SEPARATOR);
        textY += 3;
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            List<FormattedCharSequence> wrapped = rowLines.get(index);
            if (row.flashAlpha() > 0) {
                graphics.fill(x + 2, textY - 1, x + cardWidth - 2, textY + wrapped.size() * lineHeight,
                        SRETheme.withAlpha(SRETheme.GREEN, row.flashAlpha()));
            }
            if (!row.symbol().isEmpty()) {
                graphics.drawString(font, row.symbol(), x + PADDING, textY, row.color(), true);
            }
            int textX = x + PADDING + symbolWidth(row);
            for (FormattedCharSequence line : wrapped) {
                graphics.drawString(font, line, textX, textY, row.color(), true);
                textY += lineHeight;
            }
            if (row.progress() >= 0F) {
                int barWidth = x + cardWidth - PADDING - textX;
                graphics.fill(textX, textY, textX + barWidth, textY + 2, SRETheme.BRONZE);
                graphics.fill(textX, textY, textX + Math.round(barWidth * row.progress()), textY + 2, row.color());
                textY += 3;
            }
            textY += 2;
        }
        graphics.pose().popPose();
    }

    private static int symbolWidth(Row row) {
        return row.symbol().isEmpty() ? 0 : 12;
    }

    private static Row row(Line line, long now) {
        Component text = lineText(line);
        long flashRemaining = flashes.getOrDefault(line.key(), 0L) - now;
        int flash = flashRemaining > 0
                ? (int) (82F * flashRemaining / FLASH_MILLIS * (0.5F + 0.5F * Mth.cos(flashRemaining / 67F)))
                : 0;
        return switch (line.state()) {
            case INFO -> new Row("", text, SRETheme.BODY, -1F, 0);
            case PENDING -> new Row("○", text, 0xFFCFCDCA, -1F, 0);
            case COMPLETE -> new Row("✓", text, SRETheme.GREEN, -1F, flash);
            case TRIAL -> {
                float fraction = Mth.clamp(line.progress() / (float) Math.max(1, line.target()), 0F, 1F);
                yield new Row(line.progress() > 0 ? "◆" : "○", text,
                        line.progress() > 0 ? SRETheme.TITLE : 0xFFCFCDCA, fraction, 0);
            }
        };
    }

    private static boolean canShow(Minecraft client, ApocalypseSyncPayload state) {
        if (client.level != syncedLevel || client.player == null || client.options.hideGui
                || client.screen != null || AdvancedCameraDirector.shouldHideHudForCamera()
                || OpeningPresentationCoordinator.shouldSuppressGameplayHud()
                || SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()
                || !SREClient.isPlayerAliveAndInSurvival()) {
            return false;
        }
        SRERole role = SREClient.gameComponent.getRole(client.player);
        return role != null && (role == knightRole(state.knight()) || role == hostRole(state.knight()));
    }

    private static Component lineText(Line line) {
        MutableComponent content = Component.translatable(line.key(), line.args().toArray());
        if (line.target() > 0 && (line.state() == LineState.TRIAL || line.state() == LineState.COMPLETE)) {
            int elapsed = line.progress() >= line.target() ? Mth.ceil(line.target() / 20F) : line.progress() / 20;
            content.append(" ").append(Component.translatable("apocalypse.hud.trial_time",
                    elapsed, Mth.ceil(line.target() / 20F)));
        }
        return content;
    }

    private static Component sealedText(ApocalypseSyncPayload state) {
        return Component.translatable("apocalypse.hud.sealed",
                Component.translatable("item.noellesroles.apocalypse_seal_" + state.knight()));
    }

    private static SRERole knightRole(String knight) {
        return switch (knight) {
            case "white" -> ModRoles.WHITE_KNIGHT;
            case "red" -> ModRoles.RED_KNIGHT;
            case "black" -> ModRoles.BLACK_KNIGHT;
            case "pale" -> ModRoles.PALE_KNIGHT;
            case "soul" -> ModRoles.SOUL_APOSTLE;
            case "judgement" -> ModRoles.BLOOD_JUDGE;
            default -> null;
        };
    }

    private static SRERole hostRole(String knight) {
        return switch (knight) {
            case "white" -> ModRoles.POISONER;
            case "red" -> ModRoles.ILIKEMONEY;
            case "black" -> ModRoles.PELICAN;
            case "pale" -> SERoles.NECROMANCER;
            case "soul" -> ModRoles.XUNDAOZHE;
            case "judgement" -> ModRoles.CORRUPT_COP;
            default -> null;
        };
    }

    static ResourceLocation knightFlagSprite(String knight) {
        return switch (knight) {
            case "white" -> Noellesroles.id("hud/mood_white_knight_pestilence");
            case "red" -> Noellesroles.id("hud/mood_red_knight_strife");
            case "black" -> Noellesroles.id("hud/mood_black_knight_famine");
            case "pale" -> Noellesroles.id("hud/mood_pale_knight_death");
            case "soul" -> Noellesroles.id("hud/mood_fifth_seal_soul");
            case "judgement" -> Noellesroles.id("hud/mood_sixth_seal_judgement");
            default -> null;
        };
    }

    private static int knightOrdinal(String knight) {
        return switch (knight) {
            case "white" -> 0;
            case "red" -> 1;
            case "black" -> 2;
            case "pale" -> 3;
            case "soul" -> 4;
            case "judgement" -> 5;
            default -> -1;
        };
    }

    private static int knightColor(String knight) {
        return switch (knight) {
            case "white" -> 0xFFBEECCD;
            case "red" -> 0xFFF77B76;
            case "black" -> 0xFFC8A2DB;
            case "pale" -> 0xFF9CCBE9;
            case "soul" -> 0xFFF4C860;
            case "judgement" -> 0xFFC81E32;
            default -> SRETheme.TITLE;
        };
    }

    private record Row(String symbol, Component text, int color, float progress, int flashAlpha) { }

}
