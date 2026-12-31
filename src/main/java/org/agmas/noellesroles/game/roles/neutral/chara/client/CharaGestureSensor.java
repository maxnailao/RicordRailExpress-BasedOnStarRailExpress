package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.world.phys.EntityHitResult;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;

/** 只观察输入和姿态；不取消输入、不发送动作包、不修改视角。 */
public final class CharaGestureSensor {
    private record Look(long at, float yaw, float pitch, Vec3 position) {}
    private static final ArrayDeque<Look> looks = new ArrayDeque<>();
    private static final ArrayDeque<Long> crouches = new ArrayDeque<>();
    private static final ArrayDeque<Long> swings = new ArrayDeque<>();
    private static final ArrayDeque<Long> eraseToggles = new ArrayDeque<>();
    private static boolean eraseCooling;
    private static final Map<String, Long> ready = new HashMap<>();
    private static long lastSpoke, globalReady;
    private static String lastSpokenKey = "";
    private static boolean lastSpokenTaunt;
    private static boolean crouched, swinging, inventorySeen;
    private static boolean wasCharaThisRound, ownCorpseCommented;
    private static int lastCharaLevel, ownCorpseTicks;
    private static int knifeTicks, wallTicks, inventoryTicks, dropAttempts, mercyAttempts;

    private CharaGestureSensor() {}

    public static void onCharaSpoke(String key) {
        lastSpoke = Util.getMillis();
        lastSpokenKey = key;
        lastSpokenTaunt = switch (key) {
            case "whiff", "whiff_streak", "guard_whiff", "slash_whiff", "erase_single_whiff",
                    "erase_toggle_fidget", "erase_toggle_cd", "draw_abort", "star_hurry", "no_shadow", "corrupt", "drop_roast", "mercy_spam" -> true;
            default -> false;
        };
    }

    public static void onCharaSpoke(String key, boolean taunt) {
        lastSpoke = Util.getMillis();
        lastSpokenKey = key;
        lastSpokenTaunt = taunt;
    }

    public static int recordDropAttempt() { return ++dropAttempts; }
    public static int recordMercyAttempt() { return ++mercyAttempts; }
    public static int dropAttempts() { return dropAttempts; }
    public static int mercyAttempts() { return mercyAttempts; }

    static void recordEraseToggle(long now, boolean cooling) {
        if (cooling != eraseCooling) eraseToggles.clear();
        eraseCooling = cooling;
        if (!CharaClientConfig.enabled() || CharaMetaMemory.inCalm()) {
            eraseToggles.clear();
            return;
        }
        prune(eraseToggles, now, cooling ? 3000 : 3500);
        eraseToggles.addLast(now);
        if (eraseToggles.size() >= (cooling ? 3 : 4)) {
            eraseToggles.clear();
            CharaDialogueOverlay.eraseFidget(cooling);
        }
    }

    public static void resetRound() {
        eraseToggles.clear();
        wasCharaThisRound = ownCorpseCommented = false;
        lastCharaLevel = ownCorpseTicks = 0;
        looks.clear();
        crouches.clear();
        swings.clear();
        ready.clear();
        lastSpoke = globalReady = 0;
        lastSpokenKey = "";
        lastSpokenTaunt = false;
        crouched = swinging = inventorySeen = false;
        knifeTicks = wallTicks = inventoryTicks = dropAttempts = mercyAttempts = 0;
    }

    private static boolean fresh(long now) { return lastSpoke > 0 && now - lastSpoke <= 6500; }

    private static boolean say(String key, int attitude, boolean reply) {
        long now = Util.getMillis();
        if (CharaMetaMemory.inCalm() || now < globalReady || now < ready.getOrDefault(key, 0L)) return false;
        CharaDialogueOverlay.sayGesture(key);
        CharaMetaMemory.onGesture(attitude);
        globalReady = now + (reply ? 14_000 : 22_000);
        ready.put(key, now + 55_000);
        looks.clear();
        return true;
    }

    private static void prune(ArrayDeque<Long> events, long now, long window) {
        while (!events.isEmpty() && now - events.peekFirst() > window) events.removeFirst();
    }

    private static boolean taunt() {
        return lastSpokenTaunt;
    }

    private static int reversals(boolean yaw, long since) {
        int direction = 0, reversals = 0;
        float leg = 0;
        Look previous = null;
        for (Look look : looks) {
            if (look.at < since) continue;
            if (previous != null) {
                float delta = yaw ? Mth.wrapDegrees(look.yaw - previous.yaw) : look.pitch - previous.pitch;
                int sign = delta > 0 ? 1 : delta < 0 ? -1 : 0;
                if (sign != 0) {
                    if (sign == direction) leg += Math.abs(delta);
                    else if (direction == 0) { direction = sign; leg = Math.abs(delta); }
                    else if (Math.abs(delta) >= 1) {
                        if (leg >= (yaw ? 22 : 16)) reversals++;
                        direction = sign;
                        leg = Math.abs(delta);
                    }
                }
            }
            previous = look;
        }
        return reversals;
    }

    public static void tick(Minecraft client) {
        var player = client.player;
        long now = Util.getMillis();
        boolean inventory = client.screen instanceof LimitedInventoryScreen;
        boolean inRound = CharaHud.inRound();
        if (inRound) {
            wasCharaThisRound = true;
            lastCharaLevel = Math.max(1, CharaHud.state().getInt("lv"));
        }
        boolean ownCorpse = false;
        if (CharaClientConfig.enabled() && !CharaMetaMemory.inCalm() && wasCharaThisRound
                && !ownCorpseCommented && player != null && client.level != null && !client.isPaused()
                && client.screen == null && player.isSpectator()
                && SREGameWorldComponent.KEY.get(client.level).isRunning()) {
            for (var body : client.level.getEntitiesOfClass(PlayerBodyEntity.class, player.getBoundingBox().inflate(4.5),
                    body -> player.getUUID().equals(body.getPlayerUuid()) && player.distanceToSqr(body) <= 20.25)) {
                if (client.hitResult instanceof EntityHitResult ehr && ehr.getEntity() == body
                        || player.getLookAngle().normalize().dot(body.getBoundingBox().getCenter()
                                .subtract(player.getEyePosition()).normalize()) >= 0.84) {
                    ownCorpse = true;
                    break;
                }
            }
        }
        ownCorpseTicks = ownCorpse ? ownCorpseTicks + 1 : 0;
        if (ownCorpseTicks >= 60) {
            ownCorpseCommented = true;
            CharaDialogueOverlay.sayGesture(lastCharaLevel >= 2
                    ? "gesture.stare_own_corpse_chara" : "gesture.stare_own_corpse_frisk");
        }
        boolean active = inRound || player != null && !GameUtils.isGameRunning(player)
                && lastSpoke > 0 && now - lastSpoke <= 8000;
        if (!CharaClientConfig.enabled() || player == null || client.level == null || client.isPaused()
                || !active || client.screen != null && !inventory) {
            clearObservation();
            return;
        }
        if (inventory) {
            clearMotion();
            if (CharaClientConfig.full() && inRound && !inventorySeen && ++inventoryTicks >= 220
                    && say("gesture.inv_stare", 0, false)) inventorySeen = true;
            return;
        }
        inventoryTicks = 0;
        inventorySeen = false;
        Look current = new Look(now, player.getYRot(), player.getXRot(), player.position());
        looks.addLast(current);
        while (!looks.isEmpty() && now - looks.peekFirst().at > 1500) looks.removeFirst();
        float yawTotal = 0, reverseYaw = 0, yawShort = 0, pitchShort = 0;
        Look previous = null;
        for (Look look : looks) {
            if (previous != null) {
                float dy = Math.abs(Mth.wrapDegrees(look.yaw - previous.yaw));
                float dp = Math.abs(look.pitch - previous.pitch);
                float signedYaw = Mth.wrapDegrees(look.yaw - previous.yaw);
                if (yawTotal * signedYaw < 0) {
                    reverseYaw += Math.abs(signedYaw);
                    yawTotal += signedYaw;
                    if (reverseYaw > 25) {
                        yawTotal = Math.copySign(reverseYaw, signedYaw);
                        reverseYaw = 0;
                    }
                } else {
                    yawTotal += signedYaw;
                    reverseYaw = 0;
                }
                if (previous.at >= now - 1200) { yawShort += dy; pitchShort += dp; }
            }
            previous = look;
        }
        // 摇头和点头只使用短窗口，旋转保留完整的 1.5 秒窗口。
        var spinOrigin = looks.peekFirst();
        if (CharaClientConfig.full() && inRound && Math.abs(yawTotal) >= 540 && spinOrigin != null
                && looks.stream().allMatch(look -> look.position.distanceToSqr(spinOrigin.position) <= 4)
                && say("gesture.spin", 0, false)) return;
        boolean fresh = fresh(now);
        if (yawShort >= 80 && pitchShort < 36 && reversals(true, now - 1200) >= (fresh ? 2 : 3)
                && (fresh || CharaClientConfig.full() && inRound)
                && say(fresh && taunt() ? "gesture.shake_taunt" : "gesture.shake_general", -2, fresh && taunt())) return;
        if (fresh && pitchShort >= 58 && yawShort < 42 && reversals(false, now - 1200) >= 2
                && say("gesture.nod", 2, true)) return;
        if (!CharaClientConfig.full()) return;
        boolean heldKnife = player.getMainHandItem().is(CharaItems.KNIFE);
        boolean excluded = player.isUsingItem()
                || CharaHud.state().getInt("guard") > 0 && (player.getMainHandItem().is(CharaItems.ACT) || heldKnife)
                || !client.level.getEntitiesOfClass(PlayerBodyEntity.class, player.getBoundingBox().inflate(3),
                        body -> body.distanceToSqr(player) <= 9).isEmpty();
        boolean down = player.isShiftKeyDown();
        if (down && !crouched && !excluded) crouches.addLast(now);
        crouched = down;
        if (excluded) crouches.clear();
        prune(crouches, now, 2200);
        if (crouches.size() >= 4 && say("gesture.crouch_spam", -1, false)) { crouches.clear(); return; }
        if (!inRound) return;
        boolean swing = player.swinging;
        if (swing && player.swingTime == 1 && (client.hitResult == null || client.hitResult.getType() != HitResult.Type.ENTITY)) swings.addLast(now);
        swinging = swing;
        prune(swings, now, 3000);
        if (swings.size() >= 5 && say("gesture.air_swing", 0, false)) { swings.clear(); return; }
        double speed = player.getDeltaMovement().horizontalDistance();
        knifeTicks = heldKnife && !player.isUsingItem() && player.getXRot() >= 52 && speed < .04 ? knifeTicks + 1 : 0;
        if (knifeTicks >= 80 && say(CharaHud.isHuman() ? "gesture.stare_knife_frisk" : "gesture.stare_knife_chara", 1, false)) {
            knifeTicks = 0;
            return;
        }
        boolean wall = client.hitResult != null && client.hitResult.getType() == HitResult.Type.BLOCK
                && player.getEyePosition().distanceToSqr(client.hitResult.getLocation()) <= 1.45 * 1.45 && speed < .06;
        wallTicks = wall ? wallTicks + 1 : 0;
        if (wallTicks >= 100 && say("gesture.wall_stare", 0, false)) wallTicks = 0;
    }

    private static void clearObservation() {
        clearMotion();
        inventoryTicks = 0;
        inventorySeen = false;
    }

    private static void clearMotion() {
        looks.clear();
        crouches.clear();
        swings.clear();
        crouched = swinging = false;
        knifeTicks = wallTicks = 0;
    }
}
