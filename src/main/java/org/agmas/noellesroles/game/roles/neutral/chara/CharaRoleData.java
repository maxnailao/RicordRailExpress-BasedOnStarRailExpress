package org.agmas.noellesroles.game.roles.neutral.chara;

import java.util.ArrayList;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.PriorityQueue;
import java.util.Comparator;
import net.minecraft.world.item.Item;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.agmas.noellesroles.game.economy.MoneyFlow;

public final class CharaRoleData extends SimpleRoleData {
    public static final int MAX_EXP = 100;
    public static final int ABSORB_EXP_CAP = 22;
    public static final int CHECK_BONUS_EXP = 3;
    public static final int RIVAL_BONUS_EXP = 4;

    final Set<UUID> spared = new HashSet<>();
    int required, kills, level = 1;
    int hp = 20, maxHp = 20;
    private int hpBeforeDesperado;
    final Set<UUID> met = new HashSet<>();
    int nextMemory;
    int souls, threshold, absorbedSouls, hope, heroicDeeds, hopeStage = 1;
    boolean absorbCapNotified, milestoneLv7, milestoneLv13, milestoneAlmost;
    boolean expEarlySteadySpoken;
    int expSurgeCount, expJumpCount, expAbsorbSurgeCount;
    int judges, survivors, limit;
    CharaPackets.Choice actMode = CharaPackets.Choice.CHECK;
    final CharaNotebook notebook = new CharaNotebook();
    final Set<UUID> uneasyRewarded = new HashSet<>();
    final Map<UUID, Long> calmDeedReadyAt = new HashMap<>();
    public static final int BOND_TICKS = 90;
    private static final int STRUGGLE_TICKS = 28;
    private int activeTicks;
    private boolean refugeeHintedFrisk, refugeeRevealedFallen;
    boolean refugeeSaveCommented, refugeeRefuseCommented;
    private boolean nearCorpse;
    private final Set<UUID> seenBodies = new HashSet<>();
    boolean judgeLoss, pacified, crit, pendingCritBreak;
    float releaseTicks;
    long releaseAt = -1;
    final CharaCombatTrace knifeTrace = new CharaCombatTrace();
    int delegatedTarget = -1;
    boolean hitPerfect, lastHitRiposte, riposteActive;
    int perfectStreak, ripostePendingCd;
    int parryStreak, maxParryStreak, maxPerfectStreak;
    long riposteUntil, frenzyUntil;
    UUID riposteTarget;
    int awakenBaseTicks;
    boolean awakenHalfCue;
    private int knifeRevision;
    long chargeStartTick = -1, lastSlash = -10, confirmUntil, staggerUntil, mercyAt, bondEnd;
    ServerPlayer bond;
    int bondStruggle, whiffStreak;
    long saveExposedUntil = -1, loadLockUntil;
    UUID hitTarget;
    long hitTick = -1, shieldTick = -1;
    private record Timed(long due, Runnable action) {}
    private final PriorityQueue<Timed> events = new PriorityQueue<>(Comparator.comparingLong(Timed::due));
    boolean refugeeHijack;
    int successfulLoads;
    String firstSavedName = "";
    boolean refusedErase;
    boolean soulless, peaceSaved, judgementActive, erased;
    long guardUntil, guardReady, stabUntil;
    CharaPackets.GenocideChoice genocideActMode = CharaPackets.GenocideChoice.CHECK;
    boolean eraseSingle;
    long huntCheckReadyAt, breakReadyAt, eraseReadyAt, genocideActGlobalAt, bellCutReadyAt;
    final Map<String, String> huntRecords = new LinkedHashMap<>();
    long safeUntil, knifeAt, actAt;
    long healReadyAt;
    int healsUsed;
    int chocolatesBought;
    long lastChocolateDenyTick = -40;
    SaveStarEntity star;
    org.agmas.noellesroles.api.time.TimeRewindSnapshot snapshot;
    boolean capturing, restoring, timeoutLoss;
    long rescueAt;
    boolean peaceShown;
    final CharaRestraint restraint = new CharaRestraint();
    private boolean seenApocalypseHorsemen, seenBloodJudge, seenSeventhSeal, seenDesperado;
    private PlayerBodyEntity body;
    private int channel;
    private int spareCount, lastSelected;
    private net.minecraft.world.phys.Vec3 lastFootstep;

    public CharaRoleData(RoleDataContext context) {
        super(context);
        scaleToRound();
    }

    static int maxHp(int lv) {
        return lv >= 20 ? 99 : 16 + 4 * Math.max(1, lv);
    }

    void changeLevel(int lv) {
        level = lv;
        if (lv < 13) eraseSingle = false;
        if (lv < 7) clearRiposte();
        if (lv < 19) frenzyUntil = 0;
        if (lv >= 2 && player instanceof ServerPlayer sp) CharaMeta.markFallen(sp);
        if (lv == 1) {
            hp = maxHp = 20;
            return;
        }
        int next = maxHp(lv);
        hp = hp <= 0 ? 0 : Math.clamp(Math.round((float) hp * next / Math.max(1, maxHp)), 1, next);
        maxHp = next;
    }

    void scaleToRound() {
        var game = SREGameWorldComponent.KEY.get(player.level());
        int n = game.getStartingPlayerCount() > 0 ? game.getStartingPlayerCount() : game.getPlayerCount();
        if (n <= 1 && player instanceof ServerPlayer sp)
            n = (int) sp.serverLevel().players().stream().filter(GameUtils::isPlayerAliveAndSurvival).count();
        int others = Math.max(1, n - 1);
        limit = 0;
        required = Math.min(others, Math.clamp((n * 55 + 99) / 100, 4, 8));
        threshold = MAX_EXP;
    }

    @Override public void init() {
        scaleToRound();
        if (player instanceof ServerPlayer p) {
            CharaMeta.noteChara(p);
            soulless = CharaArchiveSavedData.get(p.serverLevel()).profile(p.getUUID()).getBoolean("soulless");
        }
        equip();
        publish();
    }

    public void saveDesperadoHealth() {
        hpBeforeDesperado = hp;
    }

    public void restoreDesperadoHealth() {
        if (player instanceof ServerPlayer p) CharaMeta.refreshAtmosphere(p.serverLevel(), null);
        if (hpBeforeDesperado <= 0) return;
        hp = Math.min(maxHp, hpBeforeDesperado);
        hpBeforeDesperado = 0;
        equip();
        publish();
    }

    void equip() {
        if (player instanceof ServerPlayer owner) organizeHotbar(owner);
    }

    public void organizeHotbar(ServerPlayer owner) {
        boolean updated = false;
        for (int slot = 0; slot < owner.getInventory().getContainerSize(); slot++) {
            var stack = owner.getInventory().getItem(slot);
            if (stack.is(CharaItems.KNIFE) && CharaItems.awakened(stack) != (level > 1)) {
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean("chara_awakened", level > 1));
                updated = true;
            }
            if (stack.is(CharaItems.MERCY) && CharaItems.ready(stack) != (hopeStage == 3)) {
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean("chara_save_ready", hopeStage == 3));
                updated = true;
            }
        }
        if (updated) {
            owner.getInventory().setChanged();
            owner.containerMenu.broadcastChanges();
        }
        if (!owner.containerMenu.getCarried().isEmpty() || owner.isUsingItem()) return;
        var inventory = owner.getInventory();
        var items = inventory.items;
        var planned = new ArrayList<>(items);
        var bound = new HashMap<Item, ItemStack>();
        var pending = new ArrayList<ItemStack>();
        for (int slot = 0; slot < items.size(); slot++) {
            var stack = items.get(slot);
            if (stack.isEmpty()) continue;
            if (CharaItems.bound(stack)) {
                bound.putIfAbsent(stack.getItem(), stack);
            } else if (slot == 0 || slot == 2 || slot == 8 || slot == 1 && !CharaItems.weapon(stack)) {
                pending.add(stack);
            } else continue;
            planned.set(slot, ItemStack.EMPTY);
        }
        var knife = bound.computeIfAbsent(CharaItems.KNIFE, ItemStack::new);
        if (CharaItems.awakened(knife) != (level > 1)) {
            knife = knife.copy();
            CustomData.update(DataComponents.CUSTOM_DATA, knife, tag -> tag.putBoolean("chara_awakened", level > 1));
        }
        planned.set(0, knife);
        if (level == 1) {
            planned.set(2, bound.computeIfAbsent(CharaItems.ACT, ItemStack::new));
            var mercy = bound.computeIfAbsent(CharaItems.MERCY, ItemStack::new);
            if (CharaItems.ready(mercy) != (hopeStage == 3)) {
                mercy = mercy.copy();
                CustomData.update(DataComponents.CUSTOM_DATA, mercy, tag -> tag.putBoolean("chara_save_ready", hopeStage == 3));
            }
            planned.set(8, mercy);
        } else if (level >= 2) planned.set(2, bound.computeIfAbsent(CharaItems.CUT, ItemStack::new));
        if (planned.get(1).isEmpty()) {
            var weapon = pending.stream().filter(CharaItems::weapon).findFirst();
            if (weapon.isPresent()) {
                planned.set(1, weapon.get());
                pending.remove(weapon.get());
            } else {
                for (int slot = 3; slot < planned.size(); slot++) {
                    if (!CharaItems.weapon(planned.get(slot))) continue;
                    planned.set(1, planned.set(slot, ItemStack.EMPTY));
                    break;
                }
            }
        }
        for (int slot = 3; slot <= 7; slot++) {
            if (!planned.get(slot).isEmpty()) continue;
            if (!pending.isEmpty()) planned.set(slot, pending.removeFirst());
            else for (int source = 9; source < planned.size(); source++) {
                if (planned.get(source).isEmpty()) continue;
                planned.set(slot, planned.set(source, ItemStack.EMPTY));
                break;
            }
        }
        for (int slot = 9; !pending.isEmpty() && slot < planned.size(); slot++) {
            if (planned.get(slot).isEmpty()) planned.set(slot, pending.removeFirst());
        }
        // 自动整理不能把锁格物品换到可用槽位。
        for (int slot = 0; slot < 9; slot++) {
            if (items.get(slot) != planned.get(slot) && CharaMeta.isSlotBroken(owner, slot)) return;
        }
        // Frisk 满包时保留布局；堕落后必须腾出绑定槽位，放不下的普通物品安全掉落。
        if (!pending.isEmpty()) {
            if (level <= 1) return;
            for (var stack : pending) owner.drop(stack, false);
        }
        boolean changed = false;
        for (int slot = 0; slot < planned.size(); slot++) {
            if (items.get(slot) == planned.get(slot)) continue;
            inventory.setItem(slot, planned.get(slot));
            changed = true;
        }
        if (changed) {
            inventory.setChanged();
            owner.containerMenu.broadcastChanges();
        }
    }

    public static int eraseWarnTicks(boolean single, boolean lv19) {
        return single ? (lv19 ? 11 : 12) : (lv19 ? 12 : 14);
    }

    public static int eraseCooldownTicks(boolean single, boolean genocide) {
        return single ? (genocide ? 320 : 560) : (genocide ? 440 : 800);
    }

    void chooseEraseForm(boolean single) {
        if (level >= CharaPackets.GenocideChoice.ERASE.requiredLevel()) {
            genocideActMode = CharaPackets.GenocideChoice.ERASE;
            eraseSingle = single;
        }
        // 直接点选刃徽时一次回传模式和刃形，等级不足时也要纠正客户端预测。
        publish();
    }

    void chooseGenocide(CharaPackets.GenocideChoice choice) {
        if (level < choice.requiredLevel()) return;
        genocideActMode = choice;
        publish();
    }

    void choose(CharaPackets.Choice choice) {
        if (hopeStage >= 2 || choice == CharaPackets.Choice.CHECK) {
            actMode = choice;
            publish();
        }
    }

    int hope2Required() {
        return required <= 1 ? 1 : Math.min(3, Math.max(1, (required + 1) / 2));
    }

    void hope(ServerPlayer owner, int amount, boolean deed) {
        if (deed) {
            heroicDeeds++;
            hope = Math.min(100, hope + amount);
        } else if (hope < 70) {
            hope = Math.min(70, hope + amount);
        }
        int stage = canSave() ? 3 : spared.size() >= hope2Required() || hope >= 50 ? 2 : 1;
        if (stage > hopeStage) setHope(owner, stage);
        else publish();
    }

    private boolean canSave() {
        return hope >= 100 && heroicDeeds >= 1 && activeTicks >= 1500;
    }

    void afterSaveSuccess(ServerPlayer owner) {
        pacified = true;
        hope = 70;
        mercyAt = owner.level().getGameTime() + 1000;
        owner.getCooldowns().addCooldown(CharaItems.MERCY, 1000);
        applyHopeStage(owner, 2);
    }

    void setHope(ServerPlayer owner, int stage) {
        applyHopeStage(owner, stage);
        CharaReplay.hopeStage(owner, stage);
        later(8, () -> CharaPackets.say(owner, "hope" + stage));
    }

    private void applyHopeStage(ServerPlayer owner, int stage) {
        hopeStage = stage;
        if (stage == 1) actMode = CharaPackets.Choice.CHECK;
        if (stage == 3) hope = 100;
        // 使用物品或拖动物品时整理会跳过，原地更新也避免赦免返回旧物品栈。
        var mercy = owner.getInventory().getItem(8);
        if (mercy.is(CharaItems.MERCY) && CharaItems.ready(mercy) != (stage == 3)) {
            CustomData.update(DataComponents.CUSTOM_DATA, mercy, tag -> tag.putBoolean("chara_save_ready", stage == 3));
            owner.containerMenu.broadcastChanges();
        }
        equip();
        publish();
    }

    void fall(ServerPlayer p) {
        if (level != 1 || pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent.KEY.get(p.level()).isAnyRevivals) return;
        clearStar();
        changeLevel(2);
        genocideActMode = CharaPackets.GenocideChoice.CHECK;
        huntRecords.clear();
        notebook.inherit(p, this);
        huntCheckReadyAt = breakReadyAt = eraseReadyAt = genocideActGlobalAt = bellCutReadyAt = 0;
        resetAwakening();
        cancelBond(p, false, null);
        CharaMeta.withdraw(p);
        equip();
        CharaRole.sound(p, CharaSounds.CUT_BUTTON);
        CharaPackets.play(p, CharaPackets.Scene.FALL);
        CharaPackets.say(p, "fall");
        CharaReplay.fall(p);
        publish();
    }

    static int killExp(int aliveBeforeKill) {
        return Math.clamp(Math.round(160F / Math.max(1, aliveBeforeKill)), 15, 36);
    }

    static int absorbExp(int aliveOthers) {
        return Math.clamp(Math.round(40F / Math.max(1, aliveOthers)), 4, 8);
    }

    static int levelForExp(int exp, int maxExp) {
        int cap = Math.max(1, maxExp);
        if (exp <= 0) return 2;
        if (exp >= cap) return 19;
        long scaled = (long) exp * 100L;
        long lv7At = (long) cap * 40L;
        long lv13At = (long) cap * 75L;
        if (scaled < lv7At) return 2 + (int) ((scaled * 5L) / lv7At);
        if (scaled < lv13At) return 7 + (int) (((scaled - lv7At) * 6L) / (lv13At - lv7At));
        return 13 + (int) (((scaled - lv13At) * 6L) / ((long) cap * 25L));
    }

    static int expForLevel(int lv, int maxExp) {
        int cap = Math.max(1, maxExp);
        if (lv <= 2) return 0;
        if (lv >= 19) return cap;
        if (lv < 7) return (int) (((long) (lv - 2) * cap * 40L + 499L) / 500L);
        if (lv < 13) return (int) (((long) cap * 40L * 6L + (long) (lv - 7) * cap * 35L + 599L) / 600L);
        return (int) (((long) cap * 75L * 6L + (long) (lv - 13) * cap * 25L + 599L) / 600L);
    }

    boolean canGainFromBody() {
        return level > 1 && level < 19 && absorbedSouls < ABSORB_EXP_CAP && souls < threshold - 1;
    }

    boolean oneKillAway(int opponents) {
        return opponents > 0 && level >= 13 && level < 19 && threshold - souls <= killExp(opponents);
    }

    boolean gain(ServerPlayer p, int amount, int opponents) {
        if (level >= 19) return true;
        boolean hadLv7 = milestoneLv7, hadLv13 = milestoneLv13, hadAlmost = milestoneAlmost;
        souls = Math.min(threshold, souls + amount);
        int previous = level;
        changeLevel(levelForExp(souls, threshold));
        if (level > previous) {
            later(9, () -> CharaRole.sound(p, CharaSounds.LEVEL_UP));
            CharaMeta.advance(p, this, previous);
        }
        if (!milestoneAlmost && oneKillAway(opponents)) {
            milestoneAlmost = true;
            CharaPackets.say(p, "milestone_almost");
        }
        publish();
        return level >= 19 || (!hadLv7 && milestoneLv7) || (!hadLv13 && milestoneLv13)
                || (!hadAlmost && milestoneAlmost);
    }

    boolean isFrenzyActive(long now) {
        return frenzyUntil > now;
    }

    void clearRiposte() {
        riposteUntil = 0;
        riposteTarget = null;
        ripostePendingCd = 0;
        riposteActive = false;
    }

    void finishWhiff(ServerPlayer owner) {
        stabUntil = 0;
        perfectStreak = 0;
        whiffStreak++;
        String taunt = whiffStreak >= 2 ? "whiff_streak" : "whiff";
        later(10, () -> CharaPackets.say(owner, taunt));
    }

    void cancelCharge(ServerPlayer owner, long now) {
        chargeStartTick = -1;
        CharaPackets.knifeAction(owner, "clear", 0);
        if (level != 1) return;
        if (awakenHalfCue) confirmUntil = now + CharaItems.WORN_RESUME_WINDOW;
        awakenBaseTicks = 0;
        awakenHalfCue = false;
        publish();
    }

    void resetAwakening() {
        confirmUntil = 0;
        awakenBaseTicks = 0;
        awakenHalfCue = false;
    }

    void resetKnife() {
        resetAwakening();
        knifeTrace.clearHistory();
        clearRiposte();
        chargeStartTick = hitTick = releaseAt = -1;
        guardUntil = stabUntil = frenzyUntil = 0;
        parryStreak = perfectStreak = 0;
        hitPerfect = pendingCritBreak = lastHitRiposte = false;
    }

    void later(int ticks, Runnable action) {
        events.add(new Timed(player.level().getGameTime() + ticks, action));
    }

    void awaken(ServerPlayer owner) {
        hp = maxHp;
        if (owner instanceof io.wifi.starrailexpress.util.PlayerStaminaGetter stamina
                && stamina.starrailexpress$getStamina() < CharaRole.BASE_MAX_SPRINT_TIME) {
            stamina.starrailexpress$setStamina(CharaRole.BASE_MAX_SPRINT_TIME);
        }
        huntCheckReadyAt = breakReadyAt = eraseReadyAt = genocideActGlobalAt = 0;
        guardReady = knifeAt = 0;
        owner.getCooldowns().removeCooldown(CharaItems.KNIFE);
        owner.getCooldowns().removeCooldown(io.wifi.starrailexpress.index.TMMItems.CROWBAR);
        SREAbilityPlayerComponent.KEY.get(owner).setCooldown(0);
    }

    void narrate(ServerPlayer owner, String key, Object... values) {
        CharaPackets.say(owner, key, values);
    }

    private void clearBond(ServerPlayer owner) {
        bond = null;
        bondStruggle = 0;
        owner.stopUsingItem();
    }

    void cancelBond(ServerPlayer owner, boolean penalize, String messageKey) {
        if (bond == null) return;
        clearBond(owner);
        if (!penalize) return;
        long now = owner.level().getGameTime();
        mercyAt = now + 700;
        owner.getCooldowns().addCooldown(CharaItems.MERCY, 700);
        staggerUntil = now + 50;
        owner.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1));
        loadLockUntil = now + 100;
        CharaPackets.say(owner, messageKey);
        publish();
    }

    private void tickBond(ServerPlayer owner, long now) {
        if (bond == null) return;
        if (level != 1 || CharaCrossRole.controlled(owner) || CharaMeta.isHeldSlotBroken(owner)
                || !CharaRole.active(owner) || !owner.isUsingItem() || owner.getInventory().selected != 8
                || !owner.getUseItem().is(CharaItems.MERCY) || bond.level() != owner.level() || bond.hasDisconnected()
                || !GameUtils.isPlayerAliveAndSurvival(bond) || owner.distanceToSqr(bond) > 20.25 || !CharaCombatTrace.visible(owner, bond)
                || !SREGameWorldComponent.KEY.get(owner.level()).isKillerTeam(bond) || CharaMeta.isPacified(owner.level(), bond)) {
            cancelBond(owner, true, "interrupted");
            return;
        }
        if (bond.isShiftKeyDown()) {
            bondStruggle++;
            if (bondStruggle == 1 || bondStruggle % 12 == 0) {
                bond.playNotifySound(CharaSounds.HEART_CRACK, SoundSource.PLAYERS, .65F, 1.15F);
                owner.playNotifySound(CharaSounds.HEART_CRACK, SoundSource.PLAYERS, .55F, 1.15F);
            }
        } else if (bondStruggle > 0) {
            bondStruggle = Math.max(0, bondStruggle - 2);
        }
        int strugglePercent = Math.min(100, bondStruggle * 100 / STRUGGLE_TICKS);
        if (now % 4 == 0)
            CharaPackets.hud(bond, "save_warning", 0xFF4D4D, strugglePercent);
        if (bondStruggle >= STRUGGLE_TICKS) {
            var target = bond;
            CharaMeta.grantSaveImmunity(target, 400);
            var away = owner.position().subtract(target.position()).multiply(1, 0, 1).normalize();
            owner.push(away.x * .45, .15, away.z * .45);
            owner.hurtMarked = true;
            cancelBond(owner, true, "bond_broken");
            CharaPackets.say(target, "struggle_break");
            CharaReplay.saveBreak(target, owner);
            return;
        }
        if (now % 5 == 0) {
            owner.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15, 1, false, false));
            CharaPackets.mark(bond, owner, 20, 0xFF4D4D);
            for (var viewer : java.util.List.of(owner, bond)) {
                CharaPackets.fxOnly(viewer, CharaPackets.FxType.BOND, owner.position());
                CharaPackets.fxOnly(viewer, CharaPackets.FxType.BOND, bond.position());
            }
        }
        if (now >= bondEnd) {
            var target = bond;
            clearBond(owner);
            if (!CharaMeta.pacify(owner.serverLevel(), target, owner)) publish();
        }
    }

    private void cancelAbsorb(ServerPlayer owner) {
        if (body != null && channel > 0 && !owner.hasDisconnected())
            CharaPackets.fxOnly(owner, CharaPackets.FxType.SOUL_STOP, body.position());
        body = null;
        channel = 0;
    }

    void absorb(PlayerBodyEntity target) {
        if (body != target) {
            body = target;
            channel = 0;
        }
    }

    @Override public void serverTick() {
        var p = (ServerPlayer) player;
        long now = p.level().getGameTime();
        boolean stashed = org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager.isStashedAlive(p);
        if (CharaRole.data(p) == this && (stashed || GameUtils.isPlayerAliveAndSurvival(p)))
            restraint.update(p, this, now);
        if (riposteUntil != 0) {
            boolean current = CharaRole.data(p) == this;
            boolean interrupted = !current || !CharaRole.active(p) || CharaMeta.disarmed(p);
            if (interrupted || now >= riposteUntil) {
                if (!interrupted && riposteActive) CharaPackets.say(p, "riposte_miss");
                if (current && ripostePendingCd > 0 && knifeAt <= now && GameUtils.isPlayerAliveAndSurvival(p))
                    CharaRole.knifeCooldown(p, this, ripostePendingCd);
                CharaPackets.knifeAction(p, "clear", 0);
                clearRiposte();
                if (current) publish();
            }
        }
        if (org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager.isInDuel(p.getUUID())) return;
        if (level >= 2 && p.tickCount % 20 == 0) {
            if (org.agmas.noellesroles.game.apocalypse.SeventhSealManager.frozen(p.level())
                    || org.agmas.noellesroles.game.apocalypse.SeventhSealManager.battle(p.serverLevel())
                    || org.agmas.noellesroles.game.apocalypse.SeventhSealManager.isBuffering(p.serverLevel())) {
                if (!seenSeventhSeal) { seenSeventhSeal = true; CharaPackets.say(p, "chaos.seventh_seal"); }
            } else if (org.agmas.noellesroles.game.moment.MomentManager.isActive(p.serverLevel(),
                    org.agmas.noellesroles.game.moment.MomentType.APOCALYPSE_DUALITY)) {
                if (!seenBloodJudge) { seenBloodJudge = true; CharaPackets.say(p, "chaos.blood_judge"); }
            } else if (org.agmas.noellesroles.game.moment.MomentManager.isActive(p.serverLevel(),
                    org.agmas.noellesroles.game.moment.MomentType.APOCALYPSE)) {
                if (!seenApocalypseHorsemen) { seenApocalypseHorsemen = true; CharaPackets.say(p, "chaos.horsemen"); }
            } else if (org.agmas.noellesroles.game.moment.MomentManager.isDesperadoActive(p.serverLevel())) {
                if (!seenDesperado) { seenDesperado = true; CharaPackets.say(p, "other_chaos"); }
            }
        }
        if (CharaRole.data(p) == this && stashed) {
            // 胃袋与亡魂暂存共用存活查询。锁镜时保留存档星，停止普通职业动作。
            resetKnife();
            events.clear();
            cancelBond(p, false, null);
            cancelAbsorb(p);
            if (star != null && (star.isRemoved() || star.level() != p.level())) clearStar();
            return;
        }
        if (CharaRole.data(p) != this || !GameUtils.isPlayerAliveAndSurvival(p)) {
            resetKnife();
            restraint.reset();
            events.clear();
            cancelBond(p, false, null);
            clearStar();
            cancelAbsorb(p);
            return;
        }
        while (!events.isEmpty() && events.peek().due() <= now) events.remove().action().run();
        tickBond(p, now);
        if (SREGameWorldComponent.KEY.get(p.level()).getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) return;
        if (level >= 2 && knifeRevision != CharaMeta.round(p.serverLevel()).knifeRevision
                || now == healReadyAt || now == huntCheckReadyAt || now == breakReadyAt || now == eraseReadyAt
                || now == genocideActGlobalAt || now == bellCutReadyAt || p.tickCount % 20 == 0
                && (SREAbilityPlayerComponent.KEY.get(p).hasCooldown() || healReadyAt > now || huntCheckReadyAt > now
                || breakReadyAt > now || eraseReadyAt > now || genocideActGlobalAt > now || bellCutReadyAt > now)) publish();
        if (level >= 2 && !erased && activeTicks % 10 == 0 && notebook.refresh(p)) publish();
        activeTicks++;
        if (level >= 2 && !erased && activeTicks % 1200 == 0 && p.getRandom().nextFloat() < .12F) {
            var distant = p.serverLevel().players().stream().filter(other -> other != p && GameUtils.isPlayerAliveAndSurvival(other)
                    && !CharaMeta.isPreyMarked(p.level(), other) && p.distanceToSqr(other) > 100
                    && !other.hasLineOfSight(p)).toList();
            if (!distant.isEmpty()) CharaPackets.say(distant.get(p.getRandom().nextInt(distant.size())), "memory.gaze");
        }
        if (activeTicks >= 240 && p.tickCount % 20 == 0 && !refugeeHijack
                && org.agmas.harpymodloader.component.WorldModifierComponent.KEY.get(p.level()).isModifier(
                        p.getUUID(), pro.fazeclan.river.stupid_express.constants.SEModifiers.REFUGEE)) {
            if (level == 1 && !refugeeHintedFrisk) {
                refugeeHintedFrisk = true;
                CharaPackets.say(p, "refugee_self.frisk_hint");
            } else if (level >= 2 && !refugeeRevealedFallen) {
                refugeeRevealedFallen = true;
                CharaPackets.say(p, soulless ? "refugee_self.fallen_soulless" : "refugee_self.fallen_reveal");
            }
        }
        if (level == 1 && hopeStage < 3) {
            if (canSave()) setHope(p, 3);
            else if (activeTicks <= 1500 && activeTicks % 20 == 0) publish();
        }
        CharaMeta.track(p);
        var inventory = p.getInventory();
        if (level > 1 && inventory.selected == 8) {
            inventory.selected = lastSelected;
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(lastSelected));
        } else if (inventory.selected != 8) lastSelected = inventory.selected;
        if (p.tickCount % 5 == 0 || level > 1 && !inventory.getItem(8).isEmpty()) organizeHotbar(p);
        // 强制切槽会直接 stopUsingItem，不经过松手回调。
        boolean usingKnife = p.getUseItem().is(CharaItems.KNIFE);
        if (usingKnife && level > 1 && chargeStartTick >= 0) knifeTrace.remember(p, now);
        if (chargeStartTick >= 0 && !usingKnife) cancelCharge(p, now);
        if (confirmUntil > 0 && now > confirmUntil && level == 1 && !usingKnife) {
            resetAwakening();
            int count = ++notebook.hesitations;
            CharaPackets.say(p, count == 1 ? "draw_abort" : count == 2 ? "memory.abort_twice" : "memory.abort_more");
            publish();
        }
        if (guardUntil != 0 && (now >= guardUntil || !p.getMainHandItem().is(CharaItems.KNIFE)
                || !CharaItems.awakened(p.getMainHandItem()) || !CharaRole.active(p) || CharaMeta.fireBlocked(p))) {
            CharaPackets.knifeAction(p, "clear", 0);
            guardUntil = 0;
            staggerUntil = now + 14;
            CharaRole.ensureKnifeCooldown(p, this, 14);
            parryStreak = 0;
            later(6, () -> CharaPackets.say(p, "guard_whiff"));
            publish();
        }
        if (stabUntil != 0 && now >= stabUntil) finishWhiff(p);
        if (CharaRole.blocked(p)) {
            cancelAbsorb(p);
            if (nearCorpse) {
                nearCorpse = false;
                publish();
            }
            return;
        }
        if (star != null && (star.isRemoved() || star.level() != p.level())) clearStar();
        if (p.tickCount % 5 == 0) {
            boolean active = CharaRole.active(p);
            if (active) CharaArchiveSavedData.get(p.serverLevel()).encounter(p, this);
            boolean found = false;
            if (active && canGainFromBody()) {
                for (var nearby : p.level().getEntitiesOfClass(PlayerBodyEntity.class, p.getBoundingBox().inflate(3))) {
                    var id = nearby.getPlayerUuid();
                    if (id == null || !CharaRole.canAbsorb(p, nearby) || !p.hasLineOfSight(nearby)) continue;
                    found = true;
                    if (seenBodies.add(id)) CharaPackets.say(p, "corpse");
                    if (body == null && p.isShiftKeyDown()) absorb(nearby);
                    break;
                }
            }
            if (nearCorpse != found) {
                nearCorpse = found;
                publish();
            }
        }
        if (level >= 13) {
            if (now % 12 == 0) {
                if (lastFootstep != null && lastFootstep.distanceToSqr(p.position()) > .0025)
                    p.serverLevel().sendParticles(DustParticleOptions.REDSTONE, p.getX(), p.getY() + .03, p.getZ(), 2, .08, .02, .08, 0);
                lastFootstep = p.position();
            }
            if (now % 80 == 0) CharaRole.each(p.serverLevel(), other -> {
                double distanceSq = other.distanceToSqr(p);
                if (other != p && distanceSq <= 100 && GameUtils.isPlayerAliveAndSurvival(other))
                    CharaMeta.heartbeat(other, .28F - .014F * (float) Math.sqrt(distanceSq), .72F);
            });
        }
        if (body != null) {
            if (!p.isShiftKeyDown() || !CharaRole.active(p) || !CharaRole.canAbsorb(p, body) || !p.hasLineOfSight(body)) {
                cancelAbsorb(p);
            } else {
                if (channel == 0) CharaPackets.fxOnly(p, CharaPackets.FxType.SOUL_DRAW, body.position().add(0, .45, 0));
                if (channel == 0) p.serverLevel().playSound(null, body.blockPosition(), CharaSounds.SOUL_ABSORB,
                        net.minecraft.sounds.SoundSource.PLAYERS, .8F, .7F);
                if (channel % 4 == 0) p.serverLevel().sendParticles(DustParticleOptions.REDSTONE, body.getX(),
                        body.getY() + .3, body.getZ(), 12, .25, .2, .25, .02);
                p.displayClientMessage(Component.translatable("hud.noellesroles.chara.absorb", ++channel * 100 / 36)
                        .withStyle(ChatFormatting.RED).withStyle(style -> style.withFont(org.agmas.noellesroles.Noellesroles.id("ut_pixel"))), true);
                if (channel >= 36) {
                    if (body.addTag("noellesroles.chara_drained")) {
                        CharaPackets.fxOnly(p, CharaPackets.FxType.SOUL_TAKEN, body.position().add(0, .88, 0));
                        nearCorpse = false;
                        var victimId = body.getPlayerUuid();
                        SREPlayerShopComponent.KEY.get(p).addToBalance(CharaRole.ABSORB_COINS, MoneyFlow.IncomeType.SKILL);
                        int aliveOthers = CharaMeta.countSurvivors(p.serverLevel(), p, null, null);
                        int capLeft = Math.max(0, CharaRole.ABSORB_CAP - absorbedSouls);
                        int amount = Math.min(Math.min(absorbExp(aliveOthers), capLeft), Math.max(0, threshold - 1 - souls));
                        absorbedSouls += amount;
                        boolean milestoneFired = gain(p, amount, aliveOthers);
                        if (!absorbCapNotified && absorbedSouls >= CharaRole.ABSORB_CAP) {
                            absorbCapNotified = true;
                            CharaPackets.say(p, "absorb_cap");
                        } else if (!milestoneFired && amount >= 7 && expAbsorbSurgeCount < 2) {
                            expAbsorbSurgeCount++;
                            CharaPackets.say(p, "exp_absorb_surge", amount);
                        } else if (!milestoneFired) {
                            CharaPackets.say(p, "absorb_done");
                        }
                        CharaReplay.absorb(p, victimId, level);
                        body = null;
                    } else cancelAbsorb(p);
                }
            }
        }
    }

    void clearStar() {
        restraint.cancel();
        snapshot = null;
        if (star == null) return;
        var previous = star;
        star = null;
        previous.discard();
        publish();
    }

    @Override public void clear() {
        if (player instanceof ServerPlayer actor) CharaPackets.knifeAction(actor, "clear", 0);
        resetKnife();
        events.clear();
        body = null;
        if (player instanceof ServerPlayer owner) CharaMeta.leave(owner.serverLevel(), owner);
        clearStar();
        if (player instanceof ServerPlayer p && !p.hasDisconnected()) {
            p.getInventory().clearOrCountMatchingItems(CharaItems::bound, -1, p.inventoryMenu.getCraftSlots());
            ServerPlayNetworking.send(p, new CharaPackets.State(new CompoundTag()));
        }
    }

    void publish() {
        if (!(player instanceof ServerPlayer p) || p.hasDisconnected()) return;
        var tag = new CompoundTag();
        writeToSyncNbt(tag, p.registryAccess());
        tag.putInt("judges", judges);
        tag.putInt("survivors", survivors);
        tag.putInt("limit", limit);
        var huntNotes = new CompoundTag();
        huntRecords.forEach(huntNotes::putString);
        tag.put("huntNotes", huntNotes);
        notebook.writePrivate(tag, level >= 2);
        tag.putString("rival", CharaArchiveSavedData.get(p.serverLevel()).profile(p.getUUID()).getString("lastNemesisName"));
        tag.putBoolean("star", star != null);
        tag.putBoolean("wanghunEscaped", CharaCrossRole.escapedWanghun(p));
        if (star != null) tag.putUUID("starId", star.getUUID());
        if (star != null) {
            tag.putDouble("starX", star.getX());
            tag.putDouble("starY", star.getY());
            tag.putDouble("starZ", star.getZ());
            tag.putInt("starWarm", Math.max(0, 20 - star.tickCount));
        }
        long now = p.level().getGameTime();
        restraint.write(tag, now);
        tag.putInt("awakenBase", awakenBaseTicks);
        tag.putInt("confirmTicks", (int) Math.max(0, confirmUntil - now));
        tag.putInt("activeTicks", activeTicks);
        var round = CharaMeta.round(p.serverLevel());
        tag.putBoolean("bellArmed", round.armed);
        knifeRevision = round.knifeRevision;
        round.writeKnifeTargets(p, tag);
        tag.putInt("riposte", (int) Math.max(0, riposteUntil - now));
        tag.putInt("frenzy", (int) Math.max(0, frenzyUntil - now));
        long shared = Math.max(0, genocideActGlobalAt - now);
        tag.putInt("gCheckCd", (int) Math.max(shared, huntCheckReadyAt - now));
        tag.putInt("gBreakCd", (int) Math.max(shared, breakReadyAt - now));
        tag.putInt("gEraseCd", (int) Math.max(shared, eraseReadyAt - now));
        tag.putInt("gGlobalCd", (int) shared);
        tag.putInt("bellsLeft", Math.max(0, 2 - CharaMeta.bellCutsUsed(p.serverLevel())));
        tag.putBoolean("nearCorpse", nearCorpse);
        tag.putInt("loadLock", (int) Math.max(0, loadLockUntil - now));
        tag.putInt("bond", (int) (bond == null ? 0 : Math.max(0, bondEnd - now)));
        tag.putInt("act", (int) Math.max(0, actAt - now));
        tag.putInt("mercy", (int) Math.max(0, mercyAt - now));
        tag.putInt("stagger", (int) Math.max(0, staggerUntil - now));
        tag.putInt("guard", (int) Math.max(0, guardUntil - now));
        tag.putInt("block", (int) Math.max(0, guardReady - now));
        tag.putInt("load", SREAbilityPlayerComponent.KEY.get(p).getCooldown());
        tag.putInt("healCd", (int) Math.max(0, healReadyAt - now));
        tag.putInt("healsLeft", Math.max(0, CharaRole.maxFoodHeals(this) - healsUsed));
        tag.putInt("chocolatesMax", CharaRole.CHOCOLATE_MAX_PURCHASES);
        tag.putBoolean("metaLocked", CharaMeta.locked(p.level()));
        ServerPlayNetworking.send(p, new CharaPackets.State(tag));
    }

    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putInt("hope", hope);
        tag.putInt("stage", hopeStage);
        tag.putInt("deeds", heroicDeeds);
        tag.putString("mode", actMode.name());
        tag.putInt("lv", level);
        tag.putInt("hp", hp);
        tag.putInt("maxHp", maxHp);
        tag.putInt("healsUsed", healsUsed);
        tag.putLong("healReadyAt", healReadyAt);
        tag.putInt("chocolatesBought", chocolatesBought);
        tag.putInt("souls", souls);
        tag.putInt("threshold", threshold);
        tag.putInt("spared", player.level().isClientSide ? spareCount : spared.size());
        tag.putInt("required", required);
        tag.putBoolean("soulless", soulless);
        tag.putBoolean("refugeeHijack", refugeeHijack);
        tag.putString("gMode", genocideActMode.name());
        tag.putBoolean("gEraseSingle", eraseSingle);
        tag.putLong("huntCheckReadyAt", huntCheckReadyAt);
        tag.putLong("breakReadyAt", breakReadyAt);
        tag.putLong("eraseReadyAt", eraseReadyAt);
        tag.putLong("genocideActGlobalAt", genocideActGlobalAt);
        tag.putLong("bellCutReadyAt", bellCutReadyAt);
        tag.putBoolean("peaceSaved", peaceSaved);
        tag.putBoolean("judgementActive", judgementActive);
        tag.putBoolean("erased", erased);
    }

    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        hope = tag.getInt("hope");
        hopeStage = tag.getInt("stage");
        heroicDeeds = tag.getInt("deeds");
        actMode = switch (tag.getString("mode")) {
            case "PROTECT" -> CharaPackets.Choice.PROTECT;
            case "CALM" -> CharaPackets.Choice.CALM;
            default -> CharaPackets.Choice.CHECK;
        };
        level = tag.getInt("lv");
        hp = tag.getInt("hp");
        maxHp = tag.getInt("maxHp");
        healsUsed = tag.getInt("healsUsed");
        healReadyAt = tag.getLong("healReadyAt");
        chocolatesBought = tag.getInt("chocolatesBought");
        souls = tag.getInt("souls");
        threshold = tag.getInt("threshold");
        spareCount = tag.getInt("spared");
        required = tag.getInt("required");
        soulless = tag.getBoolean("soulless");
        refugeeHijack = tag.getBoolean("refugeeHijack");
        genocideActMode = switch (tag.getString("gMode")) {
            case "BREAK" -> CharaPackets.GenocideChoice.BREAK;
            case "ERASE" -> CharaPackets.GenocideChoice.ERASE;
            default -> CharaPackets.GenocideChoice.CHECK;
        };
        eraseSingle = level >= 13 && tag.getBoolean("gEraseSingle");
        huntCheckReadyAt = tag.getLong("huntCheckReadyAt");
        breakReadyAt = tag.getLong("breakReadyAt");
        eraseReadyAt = tag.getLong("eraseReadyAt");
        genocideActGlobalAt = tag.getLong("genocideActGlobalAt");
        bellCutReadyAt = tag.getLong("bellCutReadyAt");
        peaceSaved = tag.getBoolean("peaceSaved");
        judgementActive = tag.getBoolean("judgementActive");
        erased = tag.getBoolean("erased");
    }

    // 外部回溯也不能撤销堕落、重复结算灵魂或重建星体。
    @Override public void writeToRewindNbt(CompoundTag tag, HolderLookup.Provider lookup) {}
    @Override public void readFromRewindNbt(CompoundTag tag, HolderLookup.Provider lookup) {}
}
