package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.veteran.VeteranKnifeHandler;
import org.agmas.noellesroles.game.roles.neutral.chef.ChefTrayManager;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.innocence.GreatDetectiveRoleData;
import org.joml.Vector3f;

/**
 * 服务端七魂共鸣扩展（黄/橙/绿/紫/浅蓝五魂与 LV 1–18 轻台词彩蛋）。
 *
 * <p>严格服务端逻辑，禁止引用任何客户端类；所有状态按对局世界隔离并在局终/断线时清理。</p>
 */
public final class CharaSoulEchoes {
    enum SoulKind { YELLOW, ORANGE, GREEN, PURPLE, CYAN }

    private static final int COLOR_ORANGE = 0xFFFF9224;
    private static final int COLOR_GREEN = 0xFF39E65C;
    private static final int COLOR_PURPLE = 0xFFC84BFF;
    private static final int COLOR_CYAN = 0xFF42E8FF;
    private static final DustParticleOptions GREEN_DUST = new DustParticleOptions(new Vector3f(0.22F, 0.90F, 0.36F), 0.65F);

    private static final Map<ServerLevel, CharaSoulEchoes> ROUNDS = new IdentityHashMap<>();

    private final EnumSet<SoulKind> triggeredSouls = EnumSet.noneOf(SoulKind.class);
    private int multiSoulSpoken;
    private final Map<UUID, Long> soulSafeUntil = new HashMap<>();
    private final Map<UUID, Long> suppressPierceUntil = new HashMap<>();

    // 橙魂 · 斗士
    private final Set<UUID> orangeUsed = new HashSet<>();
    private final Map<UUID, OrangeState> orangeActive = new HashMap<>();
    private final Set<UUID> lv18BoxerSpoken = new HashSet<>();
    private final Set<UUID> lv18BoxerCounterSpoken = new HashSet<>();

    // 绿魂 · 厨师
    private int greenShieldsGranted;
    private final Set<UUID> greenShieldedOnce = new HashSet<>();
    private final Map<UUID, Long> greenShieldUntil = new HashMap<>();
    private boolean greenChefAssisted;
    private final Set<UUID> lv18ChefTakeSpoken = new HashSet<>();
    private final Set<UUID> lv18ChefKillSpoken = new HashSet<>();

    // 紫魂 · 大侦探
    private final Set<UUID> purpleUsed = new HashSet<>();
    private final Set<UUID> lv18DetectiveCorpseSpoken = new HashSet<>();

    // 浅蓝魂 · 老兵
    private final Set<UUID> cyanUsed = new HashSet<>();
    private final Map<UUID, CyanState> cyanStates = new HashMap<>();
    private final Set<UUID> lv18VetSenseSpoken = new HashSet<>();
    private final Set<UUID> lv18VetStabSpoken = new HashSet<>();

    private static final class OrangeState {
        Vec3 lastPos;
        long lastMoveTick;

        OrangeState(Vec3 pos, long now) {
            this.lastPos = pos;
            this.lastMoveTick = now;
        }
    }

    private static final class CyanState {
        Vec3 lastPos;
        int stillTicks;
        boolean ready;
        long lastReadyTick;
        long dashStabUntil;
        long counterUntil;
        UUID counterChara;

        CyanState(Vec3 pos) {
            this.lastPos = pos;
        }
    }

    private CharaSoulEchoes() {}

    private static CharaSoulEchoes round(ServerLevel level) {
        return ROUNDS.computeIfAbsent(level, ignored -> new CharaSoulEchoes());
    }

    static void reset(ServerLevel level) {
        ROUNDS.remove(level);
    }

    static void leave(ServerPlayer player) {
        var current = ROUNDS.get(player.serverLevel());
        if (current == null) return;
        UUID id = player.getUUID();
        current.soulSafeUntil.remove(id);
        current.suppressPierceUntil.remove(id);
        current.orangeActive.remove(id);
        current.greenShieldUntil.remove(id);
        current.cyanStates.remove(id);
    }

    static void protectWanghun(ServerPlayer target, ServerPlayer chara) {
        cancelCharaFollowup(chara);
        round(target.serverLevel()).soulSafeUntil.put(target.getUUID(), target.level().getGameTime() + 25);
    }

    public static boolean isSoulSafe(ServerPlayer player) {
        if (player == null) return false;
        var current = ROUNDS.get(player.serverLevel());
        return current != null && current.soulSafeUntil.getOrDefault(player.getUUID(), 0L) > player.level().getGameTime();
    }

    static boolean suppressPierceLine(ServerPlayer victim) {
        if (victim == null) return false;
        var current = ROUNDS.get(victim.serverLevel());
        return current != null && current.suppressPierceUntil.getOrDefault(victim.getUUID(), 0L) >= victim.level().getGameTime();
    }

    /** 任意魂色挡下 Chara 致命一击时，立刻清除完美暴击追刀/破盾标记，避免 1 tick 后误刷 Chara 刀冷却。 */
    private static void cancelCharaFollowup(ServerPlayer chara) {
        var data = CharaRole.data(chara);
        if (data == null) return;
        data.hitPerfect = false;
        data.pendingCritBreak = false;
        data.hitTick = 0;
        data.clearRiposte();
    }

    // ── LV 19 开启联动 ──────────────────────────────────────────────────

    public static void onGenocideStart(ServerLevel level, ServerPlayer owner) {
        var game = SREGameWorldComponent.KEY.get(level);
        var current = round(level);
        long now = level.getGameTime();
        int stocked = ChefTrayManager.stockedTrayCount(level);
        CharaRole.each(level, p -> {
            if (!GameUtils.isPlayerAliveAndSurvival(p) || p.isSpectator()) return;
            if (game.isRole(p, ModRoles.CHEF)) {
                if (stocked == 0) {
                    var ability = SREAbilityPlayerComponent.KEY.get(p);
                    ResourceLocation traySkill = SRE.id("chef_place_tray");
                    var state = ability.getSkillState(traySkill);
                    if (state.charges == 0) state.charges = 1;
                    ability.setSkillCooldown(traySkill, 0);
                    ability.cooldown = 0;
                    ability.sync();
                    CharaCrossRole.line(p, "green_tray_wake");
                } else {
                    CharaCrossRole.line(p, "green_tray_warm");
                }
            } else if (game.isRole(p, ModRoles.VETERAN)) {
                VeteranKnifeHandler.grantInitialKnifeIfMissing(p);
            } else if (game.isRole(p, ModRoles.FIGHTER) && !current.orangeUsed.contains(p.getUUID())) {
                var comp = ModComponents.FIGHTER.get(p);
                if (comp.isInvulnerable && comp.invulnerabilityTicks > 0) {
                    current.orangeActive.put(p.getUUID(), new OrangeState(p.position(), now));
                    CharaPackets.hud(p, "soul_orange_ready", COLOR_ORANGE);
                }
            }
        });
    }

    // ── 黄魂彩心与多魂共鸣登记 ──────────────────────────────────────────

    static void onYellowVisual(ServerPlayer source, Vec3 pos) {
        CharaPackets.fx(source, CharaPackets.FxType.SOUL_YELLOW, pos);
    }

    static void onYellowTriggered(ServerPlayer cowboy, ServerPlayer chara) {
        CharaPackets.fx(cowboy, CharaPackets.FxType.SOUL_YELLOW, cowboy.position().add(0, 1.1, 0));
        recordSoulTriggered(cowboy.serverLevel(), chara, SoulKind.YELLOW);
    }

    private static void recordSoulTriggered(ServerLevel level, ServerPlayer chara, SoulKind kind) {
        var current = round(level);
        if (!current.triggeredSouls.add(kind) || chara == null || chara.hasDisconnected()) return;
        int count = current.triggeredSouls.size();
        var data = CharaRole.data(chara);
        if (data == null || !CharaCrossRole.isLv19Chara(chara)) return;
        if (count >= 2 && current.multiSoulSpoken < 2) {
            current.multiSoulSpoken = 2;
            data.later(45, () -> {
                if (!chara.hasDisconnected() && GameUtils.isPlayerAliveAndSurvival(chara) && CharaCrossRole.isLv19Chara(chara)) {
                    CharaCrossRole.line(chara, "souls_echo_2");
                    CharaReplay.cross("souls_echo", chara, chara);
                }
            });
        } else if (count >= 3 && current.multiSoulSpoken < 3) {
            current.multiSoulSpoken = 3;
            data.later(45, () -> {
                if (!chara.hasDisconnected() && GameUtils.isPlayerAliveAndSurvival(chara) && CharaCrossRole.isLv19Chara(chara)) {
                    CharaCrossRole.line(chara, "souls_echo_3");
                }
            });
        }
    }

    // ── 统一 Tick 调度 ──────────────────────────────────────────────────

    static void tick(ServerLevel level) {
        var current = ROUNDS.get(level);
        if (current == null) return;
        long now = level.getGameTime();
        current.soulSafeUntil.values().removeIf(until -> until <= now);
        current.suppressPierceUntil.values().removeIf(until -> until < now);
        current.greenShieldUntil.values().removeIf(until -> until <= now);
        if (!CharaMeta.isGenocideActive(level)) {
            current.orangeActive.clear();
            current.cyanStates.clear();
            return;
        }
        current.tickOrange(level, now);
        current.tickGreen(level, now);
        current.tickCyan(level, now);
    }

    private static ServerPlayer findLv19Chara(ServerLevel level) {
        for (ServerPlayer p : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p) && CharaCrossRole.isLv19Chara(p)) return p;
        }
        return null;
    }

    private static ServerPlayer findLivingRole(ServerLevel level, io.wifi.starrailexpress.api.SRERole role) {
        var game = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer p : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p) && !p.isSpectator() && game.isRole(p, role)) return p;
        }
        return null;
    }

    private static ServerPlayer findNearbyChara(ServerPlayer viewer, double maxDistSq) {
        for (ServerPlayer other : viewer.serverLevel().players()) {
            if (other == viewer || !GameUtils.isPlayerAliveAndSurvival(other) || !CharaCrossRole.isChara(other)) continue;
            if (other.distanceToSqr(viewer) <= maxDistSq && viewer.hasLineOfSight(other)) return other;
        }
        return null;
    }

    private static boolean hasVeteranKnife(ServerPlayer player) {
        if (VeteranKnifeHandler.isVeteranKnife(player.getMainHandItem())
                || VeteranKnifeHandler.isVeteranKnife(player.getOffhandItem())) return true;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (VeteranKnifeHandler.isVeteranKnife(player.getInventory().getItem(i))) return true;
        }
        return false;
    }

    // ════════════════════════════════════════════════════════════════════
    // 1. 🧡 橙魂 · 勇气（斗士 FIGHTER）
    // ════════════════════════════════════════════════════════════════════

    public static void onBoxerAbilityUsed(ServerPlayer boxer) {
        if (boxer == null || !GameUtils.isPlayerAliveAndSurvival(boxer)) return;
        ServerLevel level = boxer.serverLevel();
        var current = round(level);
        if (CharaMeta.isGenocideActive(level)) {
            if (current.orangeUsed.contains(boxer.getUUID())) return;
            long now = level.getGameTime();
            current.orangeActive.put(boxer.getUUID(), new OrangeState(boxer.position(), now));
            CharaPackets.hud(boxer, "soul_orange_ready", COLOR_ORANGE);
            return;
        }
        // LV 1–18 轻台词彩蛋：附近 10 格内有 Chara 看见开钢筋铁骨
        if (!current.lv18BoxerSpoken.contains(boxer.getUUID())) {
            ServerPlayer chara = findNearbyChara(boxer, 100.0);
            var data = chara == null ? null : CharaRole.data(chara);
            if (chara != null && data != null && data.level <= 18 && current.lv18BoxerSpoken.add(boxer.getUUID())) {
                CharaCrossRole.line(chara, data.level == 1 ? "boxer_lv1_frisk" : "boxer_lv2_chara");
            }
        }
    }

    public static void onBoxerCounterCharaLv18(ServerPlayer boxer, ServerPlayer attacker) {
        if (boxer == null || attacker == null || !CharaCrossRole.isChara(attacker) || CharaCrossRole.isLv19Chara(attacker)) return;
        var data = CharaRole.data(attacker);
        if (data == null || data.level <= 1) return;
        var current = round(boxer.serverLevel());
        if (!current.lv18BoxerCounterSpoken.add(boxer.getUUID())) return;
        CharaCrossRole.exchange(attacker, boxer, "boxer_lv2_counter");
    }

    private void tickOrange(ServerLevel level, long now) {
        if (orangeActive.isEmpty()) return;
        var game = SREGameWorldComponent.KEY.get(level);
        var finished = new ArrayList<UUID>();
        for (var entry : orangeActive.entrySet()) {
            try {
                var boxer = level.getServer().getPlayerList().getPlayer(entry.getKey());
                if (boxer == null || boxer.hasDisconnected() || boxer.serverLevel() != level || !GameUtils.isPlayerAliveAndSurvival(boxer)
                        || !game.isRole(boxer, ModRoles.FIGHTER)) {
                    finished.add(entry.getKey());
                    continue;
                }
                var state = entry.getValue();
                Vec3 pos = boxer.position();
                if (pos.subtract(state.lastPos).horizontalDistanceSqr() >= 0.008) {
                    state.lastMoveTick = now;
                }
                state.lastPos = pos;
                var comp = ModComponents.FIGHTER.get(boxer);
                if (!comp.isInvulnerable || comp.invulnerabilityTicks <= 0) {
                    finished.add(entry.getKey());
                    if (orangeUsed.add(boxer.getUUID())) {
                        ServerPlayer chara = findLv19Chara(level);
                        if (chara != null) {
                            chara.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 0));
                            CharaCrossRole.exchange(chara, boxer, "orange_whiff");
                            CharaReplay.cross("orange_whiff", boxer, chara);
                        }
                    }
                }
            } catch (RuntimeException | LinkageError err) {
                finished.add(entry.getKey());
                SRE.LOGGER.warn("[CharaSoulEchoes] orange tick failed {}", entry.getKey(), err);
            }
        }
        finished.forEach(orangeActive::remove);
    }

    private boolean tryOrangeIntercept(ServerPlayer boxer, ServerPlayer chara) {
        var game = SREGameWorldComponent.KEY.get(boxer.level());
        if (!game.isRole(boxer, ModRoles.FIGHTER) || orangeUsed.contains(boxer.getUUID())) return false;
        var comp = ModComponents.FIGHTER.get(boxer);
        var state = orangeActive.remove(boxer.getUUID());
        if (!comp.isInvulnerable || state == null) return false;

        long now = boxer.level().getGameTime();
        orangeUsed.add(boxer.getUUID());
        boolean moving = (now - state.lastMoveTick) <= 6
                || boxer.position().subtract(state.lastPos).horizontalDistanceSqr() >= 0.008;
        if (!moving) {
            suppressPierceUntil.put(boxer.getUUID(), now + 2);
            CharaCrossRole.exchange(chara, boxer, "orange_still");
            CharaReplay.cross("orange_still", boxer, chara);
            return false;
        }

        // 橙魂迎锋硬闯：击穿 LV 19 终局覆写并反震 Chara 25% 最大 HP
        cancelCharaFollowup(chara);
        comp.invulnerabilityTicks = 0;
        comp.isInvulnerable = false;
        comp.sync();
        soulSafeUntil.put(boxer.getUUID(), now + 25);
        CharaPackets.fx(boxer, CharaPackets.FxType.SOUL_ORANGE, boxer.position().add(0, 1.1, 0));
        CharaRole.soundWorld(boxer, CharaSounds.BLOCK);
        CharaRole.soundWorld(chara, CharaSounds.HEAVY_DAMAGE);
        CharaCrossRole.pushAway(boxer, chara);

        var data = CharaRole.data(chara);
        if (data != null) {
            int damage = Math.max(1, Math.round(data.maxHp * 0.25F));
            if (data.hp <= damage) {
                data.hp = 0;
                data.publish();
                CharaCrossRole.line(chara, "orange_kill");
                CharaCrossRole.line(boxer, "orange_kill_other");
                CharaReplay.cross("orange_kill", boxer, chara);
                recordSoulTriggered(boxer.serverLevel(), chara, SoulKind.ORANGE);
                GameUtils.forceKillPlayer(chara, true, boxer, GameConstants.DeathReasons.BAT);
            } else {
                data.frenzyUntil = 0;
                CharaCrossRole.applySkillDamage(chara, data, damage);
                int remain = (int) Math.max(0, data.knifeAt - now);
                CharaRole.knifeCooldown(chara, data, Math.max(remain, 70));
                chara.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1));
                chara.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80));
                CharaPackets.play(chara, CharaPackets.Scene.REFUSE_LITE);
                CharaCrossRole.exchange(chara, boxer, "orange_counter");
                CharaReplay.cross("orange_counter", boxer, chara);
                CharaCrossRole.onCharaDamagedBy(chara, boxer);
                recordSoulTriggered(boxer.serverLevel(), chara, SoulKind.ORANGE);
            }
        }
        return true;
    }

    // ════════════════════════════════════════════════════════════════════
    // 2. 💚 绿魂 · 仁慈（厨师 CHEF）
    // ════════════════════════════════════════════════════════════════════

    private void tickGreen(ServerLevel level, long now) {
        if (now % 10 != 0 || greenShieldsGranted >= 3) return;
        for (var tray : ChefTrayManager.stockedTrays(level)) {
            double x = tray.pos.getX() + 0.5;
            double y = tray.pos.getY() + 0.35;
            double z = tray.pos.getZ() + 0.5;
            level.sendParticles(GREEN_DUST, x, y, z, 2, 0.18, 0.08, 0.18, 0.01);
        }
    }

    public static void onChefTrayTaken(ServerPlayer taker, ChefTrayManager.Tray tray) {
        if (taker == null || tray == null || !GameUtils.isPlayerAliveAndSurvival(taker)) return;
        ServerLevel level = taker.serverLevel();
        var current = round(level);
        if (CharaCrossRole.isChara(taker)) {
            var data = CharaRole.data(taker);
            if (data != null && data.level <= 18 && current.lv18ChefTakeSpoken.add(taker.getUUID())) {
                CharaCrossRole.line(taker, data.level == 1 ? "chef_take_frisk" : "chef_take_chara");
            }
            return;
        }
        if (!CharaMeta.isGenocideActive(level)) return;
        if (current.greenShieldsGranted >= 3 || !current.greenShieldedOnce.add(taker.getUUID())) return;

        current.greenShieldsGranted++;
        long now = level.getGameTime();
        current.greenShieldUntil.put(taker.getUUID(), now + 360);
        CharaPackets.fx(taker, CharaPackets.FxType.SOUL_GREEN, taker.position().add(0, 1.1, 0));
        taker.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.65F, 1.2F);
        CharaPackets.hud(taker, "soul_green_shield", COLOR_GREEN);
        CharaCrossRole.line(taker, "green_shield_gain");
        if (!current.greenChefAssisted) {
            current.greenChefAssisted = true;
            ServerPlayer chef = findLivingRole(level, ModRoles.CHEF);
            if (chef != null && chef != taker) CharaCrossRole.line(chef, "green_chef_assist");
        }
    }

    public static boolean tryShatterChefTray(ServerPlayer player, ChefTrayManager.Tray tray) {
        if (player == null || tray == null || !CharaCrossRole.isLv19Chara(player)) return false;
        var held = player.getMainHandItem();
        if (!held.is(CharaItems.KNIFE) || !CharaItems.awakened(held)) return false;
        shatterChefTray(player, tray);
        return true;
    }

    public static void shatterTraysAlongSlash(ServerLevel level, ServerPlayer caster,
                                              Vec3 s1, Vec3 e1, Vec3 s2, Vec3 e2, boolean single) {
        if (caster == null || !CharaCrossRole.isLv19Chara(caster)) return;
        for (var tray : ChefTrayManager.allTrays(level)) {
            Vec3 center = Vec3.atCenterOf(tray.pos);
            boolean hit = nearSegment(center, s1, e1) || (!single && nearSegment(center, s2, e2));
            if (hit) shatterChefTray(caster, tray);
        }
    }

    private static boolean nearSegment(Vec3 point, Vec3 a, Vec3 b) {
        double midY = (a.y + b.y) * 0.5;
        if (Math.abs(point.y - midY) > 2.4) return false;
        double vx = b.x - a.x, vz = b.z - a.z;
        double lenSq = vx * vx + vz * vz;
        double t = lenSq < 1.0E-6 ? 0.0 : Math.clamp(((point.x - a.x) * vx + (point.z - a.z) * vz) / lenSq, 0.0, 1.0);
        double dx = point.x - (a.x + vx * t);
        double dz = point.z - (a.z + vz * t);
        return dx * dx + dz * dz <= 1.6 * 1.6;
    }

    private static void shatterChefTray(ServerPlayer chara, ChefTrayManager.Tray tray) {
        ServerLevel level = chara.serverLevel();
        boolean hadFood = !tray.isEmpty();
        if (!ChefTrayManager.removeTray(level, tray)) return;
        Vec3 pos = Vec3.atCenterOf(tray.pos);
        level.playSound(null, pos.x, pos.y, pos.z, CharaSounds.CUT_BUTTON, SoundSource.PLAYERS, 0.85F, 0.9F);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.7F, 1.1F);
        CharaPackets.fx(chara, CharaPackets.FxType.KNIFE_SHIELD, pos.add(0, 0.2, 0));
        if (hadFood) {
            var data = CharaRole.data(chara);
            if (data != null) {
                data.hp = Math.min(data.maxHp, data.hp + 10);
                data.publish();
            }
            CharaCrossRole.line(chara, "green_tray_smash");
            ServerPlayer chef = findLivingRole(level, ModRoles.CHEF);
            if (chef != null) CharaCrossRole.line(chef, "green_tray_smash_other");
            CharaReplay.cross("green_tray_smash", chara, chef != null ? chef : chara);
        }
    }

    public static void onChefKilledLv18(ServerPlayer chara, ServerPlayer victim) {
        if (chara == null || victim == null || CharaCrossRole.isLv19Chara(chara)) return;
        if (!SREGameWorldComponent.KEY.get(victim.level()).isRole(victim, ModRoles.CHEF)) return;
        var current = round(chara.serverLevel());
        if (!current.lv18ChefKillSpoken.add(chara.getUUID())) return;
        var data = CharaRole.data(chara);
        if (data != null) data.later(16, () -> {
            if (!chara.hasDisconnected() && GameUtils.isPlayerAliveAndSurvival(chara))
                CharaCrossRole.line(chara, "chef_kill_lv2");
        });
    }

    private boolean tryGreenShieldIntercept(ServerPlayer victim, ServerPlayer chara) {
        long now = victim.level().getGameTime();
        Long until = greenShieldUntil.get(victim.getUUID());
        if (until == null || until <= now) return false;
        greenShieldUntil.remove(victim.getUUID());
        cancelCharaFollowup(chara);
        soulSafeUntil.put(victim.getUUID(), now + 25);
        CharaPackets.fx(victim, CharaPackets.FxType.SOUL_GREEN, victim.position().add(0, 1.1, 0));
        CharaRole.soundWorld(victim, CharaSounds.BLOCK);
        CharaCrossRole.pushAway(victim, chara);
        CharaCrossRole.pushAway(chara, victim);
        CharaCrossRole.exchange(chara, victim, "green_block");
        CharaReplay.cross("green_block", victim, chara);
        recordSoulTriggered(victim.serverLevel(), chara, SoulKind.GREEN);
        return true;
    }

    // ════════════════════════════════════════════════════════════════════
    // 3. 💜 紫魂 · 毅力（大侦探 GREAT_DETECTIVE）
    // ════════════════════════════════════════════════════════════════════

    public static void onDetectiveInvestigatedCharaCorpse(ServerPlayer detective, UUID killerUuid) {
        if (detective == null || killerUuid == null || CharaMeta.isGenocideActive(detective.level())) return;
        ServerLevel level = detective.serverLevel();
        ServerPlayer killer = level.getServer().getPlayerList().getPlayer(killerUuid);
        if (killer == null || !CharaCrossRole.isChara(killer)) return;
        var data = CharaRole.data(killer);
        if (data == null || data.level <= 1 || data.level >= 19) return;
        var current = round(level);
        if (!current.lv18DetectiveCorpseSpoken.add(detective.getUUID())) return;
        detective.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.35F, 0.85F);
        CharaCrossRole.line(detective, "detective_corpse_lv2");
    }

    private boolean tryPurpleIntercept(ServerPlayer detective, ServerPlayer chara) {
        var game = SREGameWorldComponent.KEY.get(detective.level());
        if (!game.isRole(detective, ModRoles.GREAT_DETECTIVE) || purpleUsed.contains(detective.getUUID())) return false;
        long now = detective.level().getGameTime();
        purpleUsed.add(detective.getUUID());

        GreatDetectiveRoleData book = RoleData.getNullable(GreatDetectiveRoleData.class, detective);
        boolean hasRecord = book != null && (!book.clues.isEmpty() || !book.deathNotes.isEmpty());
        if (!hasRecord) {
            suppressPierceUntil.put(detective.getUUID(), now + 2);
            CharaCrossRole.exchange(chara, detective, "purple_blank");
            return false;
        }
        boolean hasCharaClue = (book.clues.containsKey(chara.getUUID()) && !book.clues.get(chara.getUUID()).isEmpty())
                || (book.deathNotes.containsKey(chara.getUUID()) && !book.deathNotes.get(chara.getUUID()).isEmpty());

        cancelCharaFollowup(chara);
        int invTicks = hasCharaClue ? 64 : 50;
        // 撕毁《推理之书》并中断勘察引导，换取紫魂加长无敌帧与全员共享轮廓
        book.cancelChannel();
        for (int i = 0; i < detective.getInventory().getContainerSize(); i++) {
            if (detective.getInventory().getItem(i).is(ModItems.DEDUCTION_BOOK)) {
                detective.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }
        book.cooldown = now + 24000L;
        book.sync();

        soulSafeUntil.put(detective.getUUID(), now + invTicks);
        detective.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, invTicks, 1));
        detective.addEffect(new MobEffectInstance(MobEffects.GLOWING, invTicks));
        chara.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120));
        CharaRole.each(detective.serverLevel(), viewer -> {
            if (viewer != chara && GameUtils.isPlayerAliveAndSurvival(viewer)) {
                CharaPackets.mark(viewer, chara, 120, COLOR_PURPLE);
            }
        });
        CharaPackets.fx(detective, CharaPackets.FxType.SOUL_PURPLE, detective.position().add(0, 1.1, 0));
        CharaRole.soundWorld(detective, CharaSounds.HEART_CRACK);
        detective.level().playSound(null, detective.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9F, 0.72F);
        CharaPackets.hud(detective, "soul_purple_inv", COLOR_PURPLE, String.format("%.1f", invTicks / 20.0F));
        String key = hasCharaClue ? "purple_persist_deep" : "purple_persist";
        CharaCrossRole.exchange(chara, detective, key);
        CharaReplay.cross("purple_persist", detective, chara);
        recordSoulTriggered(detective.serverLevel(), chara, SoulKind.PURPLE);
        return true;
    }

    // ════════════════════════════════════════════════════════════════════
    // 4. 🩵 浅蓝魂 · 耐心（退伍军人 VETERAN）
    // ════════════════════════════════════════════════════════════════════

    public static void onVeteranSensedCharaKnife(ServerPlayer veteran, Player holder) {
        if (veteran == null || holder == null || !CharaCrossRole.isChara(holder)
                || CharaMeta.isGenocideActive(veteran.level())) return;
        var current = round(veteran.serverLevel());
        if (!current.lv18VetSenseSpoken.add(veteran.getUUID())) return;
        CharaCrossRole.line(veteran, "veteran_sense_chara");
    }

    public static void onVeteranStabbedCharaLv18(ServerPlayer veteran, ServerPlayer chara) {
        if (veteran == null || chara == null || CharaCrossRole.isLv19Chara(chara)) return;
        if (!SREGameWorldComponent.KEY.get(veteran.level()).isRole(veteran, ModRoles.VETERAN)) return;
        var current = round(veteran.serverLevel());
        if (!current.lv18VetStabSpoken.add(veteran.getUUID())) return;
        CharaCrossRole.exchange(chara, veteran, "veteran_lv2_stab");
    }

    /** 静息满 2 秒后触发 G 键突刺时保留 1.2 秒衔接窗，避免刚一突刺就被位移清空静息态。 */
    public static void onVeteranDash(ServerPlayer veteran) {
        if (veteran == null || !CharaMeta.isGenocideActive(veteran.level())) return;
        var current = ROUNDS.get(veteran.serverLevel());
        if (current == null || current.cyanUsed.contains(veteran.getUUID())) return;
        var state = current.cyanStates.get(veteran.getUUID());
        if (state != null && state.ready) {
            state.dashStabUntil = veteran.level().getGameTime() + 24;
        }
    }

    private void tickCyan(ServerLevel level, long now) {
        var game = SREGameWorldComponent.KEY.get(level);
        var activeVets = new HashSet<UUID>();
        CharaRole.each(level, p -> {
            if (!GameUtils.isPlayerAliveAndSurvival(p) || p.isSpectator()
                    || !game.isRole(p, ModRoles.VETERAN) || cyanUsed.contains(p.getUUID())) return;
            activeVets.add(p.getUUID());
            var state = cyanStates.computeIfAbsent(p.getUUID(), ignored -> new CyanState(p.position()));
            Vec3 pos = p.position();
            double moveSq = pos.subtract(state.lastPos).horizontalDistanceSqr();
            state.lastPos = pos;

            if (state.counterUntil > 0) {
                long rem = state.counterUntil - now;
                if (rem <= 0) {
                    state.counterUntil = 0;
                    expireCyanCounter(level, p, state.counterChara);
                    return;
                }
                if (rem % 20 == 0) {
                    CharaPackets.hud(p, "soul_cyan_window", COLOR_CYAN, (int) Math.max(1, rem / 20));
                }
                return;
            }

            if (moveSq < 0.0012) {
                if (state.stillTicks < 40) state.stillTicks++;
                if (state.stillTicks == 40 && !state.ready) {
                    state.ready = true;
                    state.lastReadyTick = now;
                    CharaPackets.hud(p, "soul_cyan_ready", COLOR_CYAN);
                    p.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.35F, 1.4F);
                } else if (state.ready) {
                    state.lastReadyTick = now;
                }
            } else if (moveSq >= 0.0025) {
                if (state.ready || state.stillTicks >= 15) {
                    state.lastReadyTick = now;
                }
                state.stillTicks = 0;
                state.ready = false;
            }
        });
        cyanStates.keySet().retainAll(activeVets);
    }

    private void expireCyanCounter(ServerLevel level, ServerPlayer vet, UUID charaId) {
        if (!cyanUsed.add(vet.getUUID())) return;
        cyanStates.remove(vet.getUUID());
        VeteranKnifeHandler.removeKnife(vet);
        ServerPlayer chara = charaId == null ? findLv19Chara(level) : level.getServer().getPlayerList().getPlayer(charaId);
        if (chara != null && chara.serverLevel() == level && GameUtils.isPlayerAliveAndSurvival(chara)
                && CharaCrossRole.isLv19Chara(chara)) {
            var data = CharaRole.data(chara);
            if (data != null) {
                CharaRole.knifeCooldown(chara, data, 0);
                chara.getCooldowns().removeCooldown(CharaItems.KNIFE);
                data.publish();
            }
            CharaCrossRole.exchange(chara, vet, "cyan_whiff");
            CharaReplay.cross("cyan_whiff", vet, chara);
        }
    }

    private boolean tryCyanEraseIntercept(ServerPlayer vet, ServerPlayer chara) {
        var game = SREGameWorldComponent.KEY.get(vet.level());
        if (!game.isRole(vet, ModRoles.VETERAN) || cyanUsed.contains(vet.getUUID())) return false;
        var state = cyanStates.get(vet.getUUID());
        if (state == null || state.counterUntil > 0) return false;
        long now = vet.level().getGameTime();
        double moveSq = vet.position().subtract(state.lastPos).horizontalDistanceSqr();
        if (state.ready && moveSq < 0.0025) {
            state.ready = false;
            state.stillTicks = 0;
            state.dashStabUntil = 0;
            soulSafeUntil.put(vet.getUUID(), now + 20);
            CharaPackets.fx(vet, CharaPackets.FxType.SOUL_CYAN, vet.position().add(0, 1.1, 0));
            CharaRole.soundWorld(vet, CharaSounds.JUDGE_EYEFLASH);
            // 有刀则开启 3 秒反刺窗口并刷新突刺冷却；已无刀则和平收口，不强加空刀惩罚
            if (hasVeteranKnife(vet)) {
                state.counterUntil = now + 60;
                state.counterChara = chara.getUUID();
                var ability = SREAbilityPlayerComponent.KEY.get(vet);
                if (ability.cooldown > 0) ability.setCooldown(0);
                CharaPackets.hud(vet, "soul_cyan_window", COLOR_CYAN, 3);
            } else {
                cyanUsed.add(vet.getUUID());
                cyanStates.remove(vet.getUUID());
            }
            CharaCrossRole.exchange(chara, vet, "cyan_dodge");
            CharaReplay.cross("cyan_dodge", vet, chara);
            recordSoulTriggered(vet.serverLevel(), chara, SoulKind.CYAN);
            return true;
        }
        if (state.lastReadyTick > 0 && now - state.lastReadyTick <= 12) {
            cyanUsed.add(vet.getUUID());
            cyanStates.remove(vet.getUUID());
            suppressPierceUntil.put(vet.getUUID(), now + 2);
            CharaCrossRole.exchange(chara, vet, "cyan_flinch");
            CharaReplay.cross("cyan_flinch", vet, chara);
        }
        return false;
    }

    /** 老兵在 LV 19 静息/突刺衔接/反刺窗内用小刀命中时接管结算（无视弹反削 35% 最大 HP 并崩断小刀）。 */
    public static boolean resolveVeteranPatienceStab(ServerPlayer vet, ServerPlayer target) {
        if (vet == null || target == null || vet == target || vet.level() != target.level()
                || !GameUtils.isPlayerAliveAndSurvival(vet) || !GameUtils.isPlayerAliveAndSurvival(target)
                || CharaRole.blocked(vet)) return false;
        var game = SREGameWorldComponent.KEY.get(vet.level());
        if (!game.isRole(vet, ModRoles.VETERAN) || !VeteranKnifeHandler.isVeteranKnife(vet.getMainHandItem())) return false;
        ServerLevel level = vet.serverLevel();
        if (!CharaMeta.isGenocideActive(level)) return false;
        var current = ROUNDS.get(level);
        if (current == null || current.cyanUsed.contains(vet.getUUID())) return false;
        var state = current.cyanStates.get(vet.getUUID());
        if (state == null) return false;
        long now = level.getGameTime();
        boolean primed = state.ready || state.counterUntil > now || state.dashStabUntil > now;
        if (!primed) return false;

        if (!CharaCrossRole.isLv19Chara(target)) {
            if (state.counterUntil > now) {
                current.expireCyanCounter(level, vet, state.counterChara);
            }
            return false;
        }

        var data = CharaRole.data(target);
        if (data == null) return false;

        current.cyanUsed.add(vet.getUUID());
        current.cyanStates.remove(vet.getUUID());
        vet.swing(InteractionHand.MAIN_HAND);

        int damage = Math.max(1, Math.round(data.maxHp * 0.35F));
        CharaPackets.fx(vet, CharaPackets.FxType.SOUL_CYAN, target.position().add(0, 1.1, 0));
        CharaRole.soundWorld(target, CharaSounds.HEAVY_DAMAGE);
        if (data.hp <= damage) {
            data.hp = 0;
            data.publish();
            CharaCrossRole.line(target, "cyan_kill");
            CharaCrossRole.line(vet, "cyan_kill_other");
            CharaReplay.cross("cyan_kill", vet, target);
            recordSoulTriggered(level, target, SoulKind.CYAN);
            ItemStack usedKnife = vet.getMainHandItem();
            GameUtils.forceKillPlayer(target, true, vet, GameConstants.DeathReasons.KNIFE);
            // 死亡回调已消费主手刀时，不能再误删副手的第二把刀。
            if (vet.getMainHandItem() == usedKnife) VeteranKnifeHandler.removeKnife(vet);
        } else {
            VeteranKnifeHandler.removeKnife(vet);
            data.frenzyUntil = 0;
            CharaCrossRole.applySkillDamage(target, data, damage);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80));
            CharaPackets.play(target, CharaPackets.Scene.REFUSE_LITE);
            CharaCrossRole.exchange(target, vet, "cyan_stab");
            CharaReplay.cross("cyan_stab", vet, target);
            CharaCrossRole.onCharaDamagedBy(target, vet);
            recordSoulTriggered(level, target, SoulKind.CYAN);
        }
        return true;
    }

    // ── LV 19 终局覆写统一拦截入口 ──────────────────────────────────────

    public static boolean interceptGenocideHit(Player victim, Player killer, ResourceLocation reason) {
        if (!(victim instanceof ServerPlayer target) || !(killer instanceof ServerPlayer chara)
                || !CharaCrossRole.isLv19Chara(chara) || target == chara) return false;
        var current = ROUNDS.get(target.serverLevel());
        if (current == null) return false;
        long now = target.level().getGameTime();
        if (current.soulSafeUntil.getOrDefault(target.getUUID(), 0L) > now) {
            cancelCharaFollowup(chara);
            return true;
        }
        if (current.tryOrangeIntercept(target, chara)) return true;
        if (current.tryGreenShieldIntercept(target, chara)) return true;
        if (CharaMeta.ERASE_SLASH.equals(reason) && current.tryCyanEraseIntercept(target, chara)) return true;
        return current.tryPurpleIntercept(target, chara);
    }
}
