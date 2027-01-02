package org.agmas.noellesroles.game.roles.neutral.wanghun;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaCrossRole;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRole;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRules.*;

/** 亡魂的全部局内可变状态。服务端推进，个人信息只同步给持有者。 */
public final class WanghunRoleData extends SimpleRoleData implements BloodScytheBearer {
    public Phase phase = Phase.PHASE_ONE;
    public UUID mark;
    public int sacrificeCount, scytheKills, consumedHoles;
    public long markReady, chainReady, thrustReady, summonEnd, trialEnd;
    public boolean shieldBroken, finishing, won, timeoutDefeated;
    public Chain chain;
    public final Map<UUID, WraithStashManager.Entry> stashed = new ConcurrentHashMap<>();
    final List<Gun> guns = new ArrayList<>();
    final List<Pull> pulls = new ArrayList<>();
    final List<WanghunInteractions.Impale> impales = new ArrayList<>();
    final Vec3[] holePositions = new Vec3[HOLES];
    private boolean oldTimeFrozen, frozeTime, oldGlowing, ownShield;
    private int oldArmor;
    private long lastStep = Long.MIN_VALUE;
    public Cause pendingCause;
    public Vec3 pendingAnchor;
    public UUID pendingVictim;
    public boolean confirmedPermanent;
    public final WanghunStatistics statistics=new WanghunStatistics();
    final java.util.Set<UUID> permanentVictims=new java.util.HashSet<>();
    long roundGeneration;
    private long eyeLayoutSeed = java.util.concurrent.ThreadLocalRandom.current().nextLong();
    private int visualRevision;
    boolean restoring;
    private SRERole markedRole;
    private CompoundTag receivedLifecycle = new CompoundTag();
    private ResourceLocation markedDimension;
    private static final ResourceLocation SPEED = Noellesroles.id("wanghun_demon_speed");

    public static final class Chain {
        public final UUID target;
        public final SRERole role;
        public final ResourceLocation dimension;
        public final Vec3 anchor;
        public final long start;
        public final WanghunRestrictions restrictions = new WanghunRestrictions();
        public boolean bound;
        final List<WanghunChainTarget> targets=new ArrayList<>();
        Chain(ServerPlayer target, long now) {
            this.target = target.getUUID();
            role = SREGameWorldComponent.KEY.get(target.level()).getRole(target);
            dimension = target.level().dimension().location();
            anchor = target.position();
            start = now;
        }
        Chain(ServerPlayer target,CompoundTag tag,long shift){
            this.target=target.getUUID();role=SREGameWorldComponent.KEY.get(target.level()).getRole(target);
            dimension=target.level().dimension().location();anchor=new Vec3(tag.getDouble("x"),tag.getDouble("y"),tag.getDouble("z"));
            start=tag.getLong("start")+shift;bound=tag.getBoolean("bound");restrictions.readSnapshot(tag.getCompound("restrictions"),shift);
        }
    }

    public record Gun(UUID target, int slot, ItemStack stack, Vec3 anchor, long due, boolean temporary) {}
    public record Pull(UUID target, SRERole role, Vec3 origin, Vec3 anchor, long end, WanghunRestrictions restrictions) {}
    public boolean isPulling(UUID target) { return pulls.stream().anyMatch(p -> p.target.equals(target)); }

    public WanghunRoleData(RoleDataContext context) { super(context); }
    ServerPlayer owner() { return (ServerPlayer) player; }
    long now() { return player.level().getGameTime(); }
    public boolean secondPhase() { return phase == Phase.SUMMONING || phase == Phase.TRIAL; }
    boolean frozenBeforeSummon() { return oldTimeFrozen; }
    public int remainingHoles() { return shieldBroken ? 0 : HOLES - Integer.bitCount(consumedHoles); }

    @Override public void init() {
        if (player instanceof ServerPlayer owner) {
            oldGlowing = owner.isCurrentlyGlowing();
            skills();
        }
    }

    /** 每世界结束时推进一次，使该刻已经完成的死亡能参与清场优先判定。 */
    public void step() {
        if(restoring)return;
        if(org.agmas.noellesroles.api.time.TimeRewind.isSmoothRewinding(owner()))return;
        long tick = now();
        if (lastStep == tick) return;
        lastStep = tick;
        spitGuns();
        if (phase == Phase.FINISHED) return;
        // 开局分配和大厅指令赋职先于 ACTIVE，不能把尚未开始的职业提前结算。
        if (!SREGameWorldComponent.KEY.get(player.level()).isRunning() && phase == Phase.PHASE_ONE) return;
        if (!WanghunRole.activeOwner(owner())) { finish(false, false); return; }
        validateMark();
        if (mark != null && phase == Phase.PHASE_ONE && tick % 5 == 0) {
            var target = owner().server.getPlayerList().getPlayer(mark);
            var role = target == null ? null : SREGameWorldComponent.KEY.get(target.level()).getRole(target);
            var time = SREGameTimeComponent.KEY.get(player.level());
            if (role != null && role.canUseKiller() && !time.isTimeFrozen()) {
                time.time = Math.max(0, time.time - 1);
                if (tick % 100 == 0) time.sync();
            }
        }
        tickChain();
        tickPulls();
        WanghunInteractions.tick(this);
        if (phase == Phase.SUMMONING && tick >= summonEnd) startTrial();
        if (secondPhase()) {
            SREGameTimeComponent.KEY.get(player.level()).timeFrozen = true;
            player.setGlowingTag(true);
            WraithStashManager.tick(this);
            if (phase == Phase.TRIAL && shieldBroken) ensureWeapon();
        }
        resolve();
        if (tick % 20 == 0 && phase != Phase.FINISHED) publish();
    }

    public boolean mark(ServerPlayer target) {
        if (!WanghunRole.canAct(owner()) || phase != Phase.PHASE_ONE || chain != null
                || now() < markReady || target == null || target == player || !WanghunRole.markable(target)
                || player.distanceToSqr(target) > MARK_RANGE * MARK_RANGE || !player.hasLineOfSight(target)
                || !WanghunRole.visibleTo(target, owner())) return false;
        if (CharaCrossRole.isLv19Chara(target)) {
            markReady = now() + MARK_CD / 2;
            SREAbilityPlayerComponent.KEY.get(player).setSkillCooldown(WanghunRole.MARK, MARK_CD / 2);
            CharaCrossRole.shatterWanghunMark(target, owner());
            publish();
            // 返回成功会让 RoleSkill.markSkillUsed 用全额冷却覆盖碎印冷却。
            return false;
        }
        if (target.getUUID().equals(mark)) return false;
        mark = target.getUUID();
        markedRole = SREGameWorldComponent.KEY.get(target.level()).getRole(target);
        markedDimension = target.level().dimension().location();
        markReady = now() + MARK_CD;
        // 新目标替换唯一印记；旧目标正在被链锁拉入时，上方校验禁止转移。
        chainReady = now() + CHAIN_CD;
        SREAbilityPlayerComponent.KEY.get(player).setSkillCooldown(WanghunRole.CHAIN, (int) (chainReady - now()));
        target.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(10, 50, 15));
        target.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(Component.empty()));
        target.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(
                Component.translatable("message.noellesroles.wanghun.marked")));
        WanghunPackets.markEffect(owner(), target);
        CharaCrossRole.onWanghunMark(target);
        publish();
        return true;
    }

    public void clearMark() { mark = null; markedRole = null; markedDimension = null; }

    private void validateMark() {
        if (mark == null) return;
        var target = owner().server.getPlayerList().getPlayer(mark);
        if (target == null || !WanghunRole.markable(target)
                || SREGameWorldComponent.KEY.get(target.level()).getRole(target) != markedRole
                || !target.level().dimension().location().equals(markedDimension)) { clearMark(); publish(); }
    }

    public boolean startChain() {
        if (!WanghunRole.canAct(owner()) || phase != Phase.PHASE_ONE
                || mark == null || chain != null || now() < chainReady) return false;
        var target = owner().server.getPlayerList().getPlayer(mark);
        if (!WanghunRole.activeTarget(target) || target.level() != player.level()
                || player.distanceToSqr(target) > CHAIN_RANGE * CHAIN_RANGE || !player.hasLineOfSight(target)
                || !WanghunRole.visibleTo(target, owner()) || WanghunRole.aim(owner(), CHAIN_RANGE) != target) return false;
        chain = new Chain(target, now());
        chainReady = now() + CHAIN_CD;
        if (WanghunInteractions.looseEnd(target)) {
            chain=null;WanghunInteractions.intercept(this,target,WanghunRole.SACRIFICE);clearMark();publish();return true;
        }
        publish();
        return true;
    }

    private void tickChain() {
        if (chain == null) return;
        var target = owner().server.getPlayerList().getPlayer(chain.target);
        if (!WanghunRole.activeTarget(target) || target.level() != player.level()
                || !target.level().dimension().location().equals(chain.dimension)
                || SREGameWorldComponent.KEY.get(target.level()).getRole(target) != chain.role) {
            cancelChain(); return;
        }
        long elapsed = now() - chain.start;
        if (elapsed >= CHAIN_BIND && !chain.bound) {
            chain.bound = true;
            target.stopUsingItem();
            chain.restrictions.apply(target, false);
        }
        if(WanghunRules.canInterrupt(elapsed)&&chain.targets.isEmpty()){
            chain.targets.add(WanghunChainTarget.create(this,-1));chain.targets.add(WanghunChainTarget.create(this,1));
        }
        if(elapsed>=CHAIN_PULL)chain.targets.forEach(net.minecraft.world.entity.Entity::discard);
        if (chain.bound) {
            target.setDeltaMovement(Vec3.ZERO);
            if (target.position().distanceToSqr(chain.anchor) > .0001)
                target.connection.teleport(chain.anchor.x, chain.anchor.y, chain.anchor.z, target.getYRot(), target.getXRot());
        }
        if (elapsed >= CHAIN_END) {
            var anchor = chain.anchor;
            clearChain(false);
            submitKill(target, Cause.CHAIN, anchor);
            if (!confirmedPermanent && !stashed.containsKey(target.getUUID()))
                WanghunPackets.effect(owner(), "cancel", target.getUUID(), anchor);
        }
    }

    public void cancelChain() { clearChain(true); }

    private void clearChain(boolean notify) {
        if (chain == null) return;
        if (notify) WanghunPackets.effect(owner(), "cancel", chain.target, chain.anchor);
        chain.targets.forEach(net.minecraft.world.entity.Entity::discard);
        var target = owner().server.getPlayerList().getPlayer(chain.target);
        if (target != null && chain.bound) chain.restrictions.restore(target, false);
        chain = null;
        publish();
    }

    public boolean summon() {
        if (CharaMeta.locked(player.level()) || phase != Phase.PHASE_ONE || sacrificeCount < SACRIFICES || chain != null || !WanghunRole.canAct(owner())) return false;
        phase = Phase.SUMMONING;
        summonEnd = now() + SUMMON_TICKS;
        var time = SREGameTimeComponent.KEY.get(player.level());
        oldTimeFrozen = time.timeFrozen;
        frozeTime = true;
        time.setTimeFrozen(true);
        player.setGlowingTag(true);
        WanghunRole.broadcast(owner().serverLevel(), "summoning");
        WanghunRole.record(owner(), "summon", Component.empty());
        skills(); publish();
        return true;
    }

    public void startTrial() {
        if (phase != Phase.SUMMONING || !WanghunRole.activeOwner(owner())) return;
        phase = Phase.TRIAL;
        trialEnd = now() + TRIAL_TICKS;
        clearMark(); cancelChain();
        oldArmor = SREArmorPlayerComponent.KEY.get(player).getPermanentArmor();
        SREArmorPlayerComponent.KEY.get(player).addArmor(1);
        ownShield = true;
        speed(SPEED_BONUS);
        for (int i = 0; i < HOLES; i++) holePositions[i] = hole(i);
        skills();
        RoleSkill.selectSkill(owner(), 3);
        WanghunRole.record(owner(), "trial", Component.empty());
        // 公共阶段状态触发客户端审判音乐，资源恢复后可按服务端进度续播。
        publish();
    }

    public Vec3 hole(int index) {
        double a = Math.PI * 2 * index / HOLES;
        Vec3 back = player.getLookAngle().multiply(1, 0, 1).normalize().scale(-.65);
        Vec3 side = new Vec3(-back.z, 0, back.x).normalize().scale(Math.cos(a) * .7);
        return player.position().add(back).add(side).add(0, 1.4 + Math.sin(a) * .8, 0);
    }

    public boolean thrust() {
        if (phase != Phase.TRIAL || shieldBroken || remainingHoles() == 0 || now() < thrustReady
                || !WanghunRole.canAct(owner())) return false;
        thrustReady = now() + THRUST_CD;
        var remaining = new ArrayList<Integer>();
        for (int i = 0; i < HOLES; i++) if ((consumedHoles & (1 << i)) == 0) remaining.add(i);
        int selected = remaining.get(player.getRandom().nextInt(remaining.size()));
        Vec3 anchor = hole(selected);
        var target = WanghunRole.aim(owner(), THRUST_RANGE);
        if (target != null) {
            consumedHoles |= 1 << selected;
            holePositions[selected] = anchor;
            if (CharaRole.fallen(target)) {
                if (CharaCrossRole.isLv19Chara(target)) {
                    WanghunRole.sendThrust(owner(), anchor, target);
                    CharaCrossRole.handleWanghunThrustLv19(owner(), target, this);
                } else WanghunInteractions.impale(this, target);
                skills();
                publish();
                return true;
            }
            if (WanghunInteractions.looseEnd(target)) {
                WanghunInteractions.intercept(this,target,WanghunRole.SACRIFICE);skills();publish();return true;
            }
            var restrictions = new WanghunRestrictions();
            restrictions.apply(target, false);
            target.stopUsingItem();
            pulls.add(new Pull(target.getUUID(), SREGameWorldComponent.KEY.get(target.level()).getRole(target), target.position(), anchor,
                    now() + THRUST_PULL, restrictions));
        }
        WanghunRole.sendThrust(owner(), anchor, target);
        skills();
        publish();
        return true;
    }

    private void tickPulls() {
        for (var pull : List.copyOf(pulls)) {
            var target = owner().server.getPlayerList().getPlayer(pull.target);
            if (target == null || !WanghunRole.rawAlive(target) || target.level() != player.level()
                    || WraithStashManager.isStashed(target) || org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager.isStashed(target)
                    || SREGameWorldComponent.KEY.get(target.level()).getRole(target) != pull.role) {
                pulls.remove(pull);
                if (target != null) pull.restrictions.restore(target, false);
            } else {
                // 服务端保留起点并锁定行动，逐帧拉入由客户端插值，避免每刻传送造成跳动。
                target.setDeltaMovement(Vec3.ZERO);
                if (target.position().distanceToSqr(pull.origin) > .04)
                    target.connection.teleport(pull.origin.x,pull.origin.y,pull.origin.z,target.getYRot(),target.getXRot());
            }
        }
        var completed = pulls.stream().filter(p -> now() >= p.end).toList();
        pulls.removeAll(completed);
        for (var pull : completed) {
            var target = owner().server.getPlayerList().getPlayer(pull.target);
            if (target != null) pull.restrictions.restore(target, false);
            if (WanghunRole.activeTarget(target) && target.level() == player.level()
                    && SREGameWorldComponent.KEY.get(target.level()).getRole(target) == pull.role)
                // 确认命中的锁链是强制捕获，护盾与普通致死拦截不再吞掉此次命中。
                captureSecondPhase(target, Cause.THRUST, pull.anchor);
        }
        if (!completed.isEmpty()) { skills(); publish(); }
    }

    /** 用完六条锁链后主动消耗一层护盾，复用破盾形态与原技能键。 */
    public boolean acceptBlessing() {
        if (phase != Phase.TRIAL || shieldBroken || remainingHoles() != 0 || !pulls.isEmpty()
                || finishing || !WanghunRole.canAct(owner())) return false;
        var armor = SREArmorPlayerComponent.KEY.get(player);
        if (armor.getPermanentArmor() <= 0) return false;
        armor.setArmor(armor.getPermanentArmor() - 1, false);
        breakShield();
        owner().sendSystemMessage(Component.translatable("message.noellesroles.wanghun.blessing"));
        return true;
    }

    public void breakShield() {
        if (phase != Phase.TRIAL || shieldBroken || finishing) return;
        shieldBroken = true;
        ownShield = false;
        speed(BROKEN_SPEED_BONUS);
        ensureWeapon();
        skills();
        WanghunRole.record(owner(), "shield_break", Component.empty());
        publish();
    }

    private void ensureWeapon() {
        if (BloodScytheItem.isScythe(player.containerMenu.getCarried())) return;
        boolean present = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
            if (BloodScytheItem.isScythe(player.getInventory().getItem(i))) { present = true; break; }
        if (!present) {
            var stack = new ItemStack(BloodScytheAssets.ITEM);
            var binding = new CompoundTag();binding.putUUID("wanghunOwner",player.getUUID());
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(binding));
            int slot = owner().getInventory().getFreeSlot();
            if (slot < 0 || slot > 8) {
                int selected = Math.clamp(owner().getInventory().selected,0,8);
                var previous = owner().getInventory().getItem(selected);
                if (slot >= 0) owner().getInventory().setItem(slot,previous);
                else if (!previous.isEmpty()) owner().drop(previous,false);
                slot = selected;
            }
            owner().getInventory().setItem(slot, stack);
            owner().getInventory().selected = slot;
        }
    }

    private void speed(double amount) {
        var attribute = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute != null) {
            attribute.removeModifier(SPEED);
            if (amount > 0) attribute.addTransientModifier(new AttributeModifier(SPEED, amount, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    /** 完成链锁后强制献祭；普通刀与镰刃仍使用各自的命中和护盾规则。 */
    public boolean submitKill(ServerPlayer target, Cause cause, Vec3 anchor) {
        if (!WanghunRole.activeTarget(target) || phase == Phase.FINISHED || finishing) return false;
        confirmedPermanent = false;
        if (WanghunInteractions.intercept(this, target, cause, cause == Cause.SCYTHE
                ? io.wifi.starrailexpress.game.GameConstants.DeathReasons.KNIFE : WanghunRole.SACRIFICE)) { clearMarkIf(target.getUUID()); publish(); return true; }
        if (cause == Cause.CHAIN && secondPhase()) return stashDirect(target, cause, anchor);
        pendingCause = cause;
        pendingAnchor = anchor;
        pendingVictim = target.getUUID();
        List<Gun> held = phase == Phase.PHASE_ONE && cause == Cause.CHAIN ? extractGuns(target, anchor, false) : List.of();
        try {
            if (cause == Cause.SCYTHE) {
                var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
                if (role == null || !role.onUseKnifeHit(owner(), target)) return false;
            }
            if (cause == Cause.CHAIN) GameUtils.forceKillPlayer(target, false, owner(), WanghunRole.SACRIFICE);
            else GameUtils.killPlayer(target, true, owner(), cause == Cause.SCYTHE
                    ? io.wifi.starrailexpress.game.GameConstants.DeathReasons.KNIFE : WanghunRole.SACRIFICE);
            if (phase == Phase.PHASE_ONE && confirmedPermanent) {
                WanghunPackets.effect(owner(), "sacrifice", target.getUUID(), anchor);
                guns.addAll(held);
                sacrificeCount = Math.min(SACRIFICES, sacrificeCount + 1);
                permanentVictims.add(target.getUUID());
                clearMark();
                WanghunRole.sacrificed(owner(), target);
                WanghunRole.record(owner(), "permanent", target.getDisplayName());
                skills(); publish();
            }
            return true;
        } finally {
            if (!confirmedPermanent && !held.isEmpty()) for (var gun : held) restoreGun(target, gun);
            pendingCause = null; pendingAnchor = null; pendingVictim = null;
        }
    }

    public boolean interceptKill(ServerPlayer victim) {
        if (CharaCrossRole.isLv19Chara(victim)) return false;
        if (!secondPhase() || finishing || !WanghunRole.activeTarget(victim)) return false;
        Cause cause = pendingCause == null ? Cause.DIRECT : pendingCause;
        Vec3 anchor = pendingAnchor == null ? victim.position() : pendingAnchor;
        return captureSecondPhase(victim, cause, anchor);
    }

    private boolean captureSecondPhase(ServerPlayer victim, Cause cause, Vec3 anchor) {
        if (!secondPhase() || finishing || !WanghunRole.activeTarget(victim)) return false;
        if (WanghunInteractions.intercept(this, victim, cause, cause == Cause.DIRECT
                ? io.wifi.starrailexpress.game.GameConstants.DeathReasons.KNIFE : WanghunRole.SACRIFICE)) { clearMarkIf(victim.getUUID()); publish(); return true; }
        return stashDirect(victim, cause, anchor);
    }

    boolean stashDirect(ServerPlayer victim, Cause cause, Vec3 anchor) {
        if (CharaCrossRole.isLv19Chara(victim)) return false;
        var appearance = cause == Cause.SCYTHE ? WanghunPackets.appearance(victim) : null;
        if (!WraithStashManager.stash(this, victim, cause, anchor, cause != Cause.SCYTHE)) return false;
        if (cause == Cause.CHAIN || cause == Cause.THRUST)
            WanghunPackets.effect(owner(), "sacrifice", victim.getUUID(), anchor);
        if (cause == Cause.SCYTHE) {
            CharaCrossRole.stashedByScythe(victim);
            scytheKills++;
            WanghunPackets.effect(owner(), "scythe_corpse", victim.getUUID(), anchor, appearance);
        }
        if (cause == Cause.CHAIN) WanghunRole.sacrificed(owner(), victim);
        clearMarkIf(victim.getUUID());
        publish();
        return true;
    }

    void clearMarkIf(UUID target) { if (target.equals(mark)) clearMark(); }

    List<Gun> extractGuns(ServerPlayer target, Vec3 anchor, boolean temporary) {
        var extracted = new ArrayList<Gun>();
        for (int slot = 0; slot < target.getInventory().getContainerSize(); slot++) {
            var stack = target.getInventory().getItem(slot);
            if (WanghunRole.realGun(stack)) {
                extracted.add(new Gun(target.getUUID(), slot, stack.copy(), anchor, now() + SPIT_DELAY, temporary));
                target.getInventory().setItem(slot, ItemStack.EMPTY);
            }
        }
        target.getInventory().setChanged();
        target.containerMenu.broadcastChanges();
        return extracted;
    }

    void takeGuns(ServerPlayer target, Vec3 anchor, boolean temporary) { guns.addAll(extractGuns(target, anchor, temporary)); }

    private boolean heldForLoad(Gun gun) {
        var entry = gun.temporary ? stashed.get(gun.target) : null;
        return entry != null && entry.role instanceof CharaRole;
    }

    private void spitGuns() {
        // 破牢可晚于吐枪时间，暂存中的 Chara 必须保留原枪到释放时，避免复制或丢失。
        var due = guns.stream().filter(g -> now() >= g.due && !heldForLoad(g)).toList();
        for (var gun : due) {
            guns.remove(gun);
            var item = new ItemEntity(owner().serverLevel(), gun.anchor.x, gun.anchor.y + .15, gun.anchor.z, WanghunRewind.stamp(gun.stack,player.getUUID()));
            item.setDeltaMovement(0, .2, 0);
            item.setDefaultPickUpDelay();
            owner().serverLevel().addFreshEntity(item);
        }
    }

    void returnGuns(ServerPlayer target) {
        var returning = guns.stream().filter(g -> g.temporary && g.target.equals(target.getUUID())).toList();
        guns.removeAll(returning);
        for (var gun : returning) restoreGun(target, gun);
    }

    private static void restoreGun(ServerPlayer target, Gun gun) {
        if (target.getInventory().getItem(gun.slot).isEmpty()) target.getInventory().setItem(gun.slot, gun.stack);
        else if (!target.getInventory().add(gun.stack)) target.drop(gun.stack, false);
        target.getInventory().setChanged();
        target.containerMenu.broadcastChanges();
    }

    public boolean cleared() {
        var game = SREGameWorldComponent.KEY.get(player.level());
        for (var id : game.getRoles().keySet()) {
            if (id.equals(player.getUUID()) || stashed.containsKey(id)) continue;
            var other = owner().server.getPlayerList().getPlayer(id);
            // 正在拉入的玩家仍然存活，必须等捕获完成才能清场结算。
            if (other != null && (WraithStashManager.isStashed(other) || WanghunRole.rawAlive(other)
                    || org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager.isStashedAlive(other))) return false;
        }
        return true;
    }

    public void resolve() {
        if (restoring || CharaMeta.locked(player.level()) || org.agmas.noellesroles.api.time.TimeRewind.isSmoothRewinding(owner())
                || phase != Phase.TRIAL || finishing || !WanghunRole.activeOwner(owner())) return;
        switch (WanghunRules.outcome(phase, cleared(), now(), trialEnd, won || timeoutDefeated)) {
            case WIN -> win();
            case TIMEOUT -> finish(true, false);
            case CONTINUE -> { }
        }
    }

    private void win() {
        if (won || timeoutDefeated || phase != Phase.TRIAL || finishing) return;
        won = true;
        phase = Phase.FINISHED;
        WanghunRole.broadcast(owner().serverLevel(), "victory");
        WanghunRole.record(owner(), "victory", Component.empty());
        cleanupPowers();
        publish();
        RoleUtils.customWinnerWin(owner().serverLevel(), "wanghun", 0x9B102D);
    }

    /** 超时先锁定并强制死亡，再释放暂存，最后恢复时间和普通结算。 */
    public void finish(boolean timeout, boolean leaving) {
        if (finishing || phase == Phase.FINISHED) return;
        boolean calm = phase == Phase.SUMMONING && !CharaMeta.locked(player.level());
        finishing = true;
        phase = Phase.FINISHED;
        timeoutDefeated |= timeout;
        cancelChain();
        try {
            if (timeout && WanghunRole.rawAlive(player)) {
                GameUtils.forceKillPlayer(owner(), true, null, WanghunRole.BACKLASH);
                if (WanghunRole.rawAlive(player)) {
                    SREGameWorldComponent.KEY.get(player.level()).getGameMode().killPlayer(owner(), true, null, WanghunRole.BACKLASH, true);
                }
                if (WanghunRole.rawAlive(player)) {
                    // 个别模式在强制入口之前短路时仍必须结束亡魂行动，不能遗留不死审判。
                    owner().setGameMode(GameType.SPECTATOR);
                    io.wifi.starrailexpress.SRE.REPLAY_MANAGER.recordPlayerKill(null, player.getUUID(), WanghunRole.BACKLASH);
                }
                WanghunRole.record(owner(), "timeout", Component.empty());
            }
            WraithStashManager.releaseAll(this, player.position());
            if (calm) WanghunRole.broadcast(owner().serverLevel(), "calm");
        } finally {
            cleanupPowers();
            publish();
            finishing = false;
        }
    }

    private void cleanupPowers() {
        WanghunInteractions.clear(this);
        cancelChain();
        clearMark();
        for (var pull : List.copyOf(pulls)) {
            var target = owner().server.getPlayerList().getPlayer(pull.target);
            if (target != null) pull.restrictions.restore(target, false);
        }
        pulls.clear();
        speed(0);
        player.setGlowingTag(oldGlowing);
        if (ownShield) {
            var armor = SREArmorPlayerComponent.KEY.get(player);
            if (!shieldBroken && armor.getPermanentArmor() > oldArmor) armor.setArmor(armor.getPermanentArmor() - 1, false);
            ownShield = false;
        }
        if (frozeTime) {
            SREGameTimeComponent.KEY.get(player.level()).setTimeFrozen(oldTimeFrozen || CharaMeta.locked(player.level()));
            frozeTime = false;
        }
        removeWeapon();
        guns.removeIf(g -> g.temporary);
        BloodScytheAssets.animate(owner(), BloodScytheAssets.Action.CLEAR, 0);
        skills();
    }

    void removeWeapon() {
        if (BloodScytheItem.isScythe(player.getUseItem())) player.stopUsingItem();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
            if (BloodScytheItem.isScythe(player.getInventory().getItem(i))) player.getInventory().setItem(i, ItemStack.EMPTY);
        if (BloodScytheItem.isScythe(player.containerMenu.getCarried())) player.containerMenu.setCarried(ItemStack.EMPTY);
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
    }

    /** 冷却中的技能仍可切换，阶段未解锁或已禁用的技能不进入循环。 */
    public java.util.List<Integer> selectableSlots() {
        return switch (phase) {
            case PHASE_ONE -> sacrificeCount >= SACRIFICES ? java.util.List.of(0, 1, 2) : java.util.List.of(0, 1);
            case SUMMONING -> java.util.List.of();
            case TRIAL -> shieldBroken ? java.util.List.of() : remainingHoles() > 0 ? java.util.List.of(3)
                    : pulls.isEmpty() ? java.util.List.of(4) : java.util.List.of();
            case FINISHED -> java.util.List.of();
        };
    }

    void skills() {
        var ability = SREAbilityPlayerComponent.KEY.get(player);
        boolean first = phase == Phase.PHASE_ONE;
        ability.setSkillCooldown(WanghunRole.MARK, first ? (int) Math.max(0, markReady - now()) : 1000000);
        ability.setSkillCooldown(WanghunRole.CHAIN, first ? (int) Math.max(0, chainReady - now()) : 1000000);
        ability.setSkillCooldown(WanghunRole.SUMMON, phase == Phase.PHASE_ONE && sacrificeCount >= SACRIFICES ? 0 : 1000000);
        ability.setSkillCooldown(WanghunRole.THRUST, phase == Phase.TRIAL && !shieldBroken && remainingHoles() > 0
                ? (int) Math.max(0, thrustReady - now()) : 1000000);
        ability.setSkillCooldown(WanghunRole.BLESSING, phase == Phase.TRIAL && !shieldBroken
                && remainingHoles() == 0 && pulls.isEmpty() ? 0 : 1000000);
        var slots = selectableSlots();
        if (!slots.isEmpty() && !slots.contains(ability.getSelectedSkill())) RoleSkill.selectSkill(owner(), slots.getFirst());
    }

    @Override public boolean canWieldBloodScythe() {
        return phase == Phase.TRIAL && shieldBroken && !finishing && !timeoutDefeated
                && (player.level().isClientSide || WanghunRole.canAct(owner()));
    }
    @Override public float bloodScytheReachBonus() { return Math.min(SCYTHE_STACKS, scytheKills) * SCYTHE_REACH_STEP; }
    @Override public boolean onBloodScytheHit(ServerPlayer attacker, ServerPlayer target) {
        return attacker == player && canWieldBloodScythe() && submitKill(target, Cause.SCYTHE, target.position());
    }

    public void publish() { if (player instanceof ServerPlayer) WanghunPackets.publish(this); }

    @Override public void clear() {
        if (!(player instanceof ServerPlayer)) return;
        if (!won) finish(false, true);
        else {
            for (var entry : List.copyOf(stashed.values())) {
                var target = owner().server.getPlayerList().getPlayer(entry.target);
                if (target != null) WraithStashManager.release(this, target, player.position(), true);
            }
            stashed.clear(); cleanupPowers();
        }
        // 换职/离场立即安置尚未吐出的一阶段枪，死亡本身不走 clear，仍在原时刻吐出。
        for (var gun : List.copyOf(guns)) {
            if (!gun.temporary && SREGameWorldComponent.KEY.get(player.level()).isRunning()) {
                owner().serverLevel().addFreshEntity(new ItemEntity(owner().serverLevel(), gun.anchor.x,
                        gun.anchor.y + .15, gun.anchor.z, gun.stack));
            }
        }
        guns.clear();
        statistics.commit(owner());
    }

    public void resetRound() {
        clear();
        statistics.reset();
        statistics.start(now());
        permanentVictims.clear();roundGeneration++;
        eyeLayoutSeed = java.util.concurrent.ThreadLocalRandom.current().nextLong();
        phase = Phase.PHASE_ONE;
        mark = null;
        sacrificeCount = scytheKills = consumedHoles = 0;
        markReady = chainReady = thrustReady = summonEnd = trialEnd = 0;
        won = timeoutDefeated = finishing = shieldBroken = frozeTime = false;
        oldGlowing = player.isCurrentlyGlowing();
        lastStep = Long.MIN_VALUE;
        skills(); publish();
    }

    public CompoundTag publicState() {
        var tag = new CompoundTag();
        tag.putLong("tick",now());
        tag.putUUID("owner", player.getUUID());
        tag.putString("dimension", player.level().dimension().location().toString());
        tag.putString("phase", phase.name()); tag.putBoolean("broken", shieldBroken);
        tag.putLong("end", phase == Phase.SUMMONING ? summonEnd : trialEnd);
        tag.putInt("holes", consumedHoles);
        tag.putLong("generation",roundGeneration);
        tag.putLong("eyeSeed",eyeLayoutSeed);
        tag.putInt("revision",visualRevision);
        if (mark != null) tag.putUUID("mark", mark);
        var ids = new ListTag();
        for (var id : stashed.keySet()) ids.add(StringTag.valueOf(id.toString()));
        tag.put("stash", ids);
        if (chain != null) {
            tag.putUUID("chainTarget", chain.target); tag.putLong("chainStart", chain.start);
            tag.putDouble("x", chain.anchor.x); tag.putDouble("y", chain.anchor.y); tag.putDouble("z", chain.anchor.z);
        }
        var pending = new ListTag();
        for (var gun : guns) {
            if (heldForLoad(gun)) continue;
            var g = new CompoundTag();
            g.putDouble("x", gun.anchor.x); g.putDouble("y", gun.anchor.y); g.putDouble("z", gun.anchor.z); g.putLong("due", gun.due);
            pending.add(g);
        }
        tag.put("gunHoles", pending);
        var visualPulls = new ListTag();
        for (var pull : pulls) {
            var p = point(pull.anchor);p.putUUID("target",pull.target);p.putLong("tick",pull.end-THRUST_PULL);
            p.putDouble("ex",pull.origin.x);p.putDouble("ey",pull.origin.y);p.putDouble("ez",pull.origin.z);
            visualPulls.add(p);
        }
        tag.put("visualPulls",visualPulls);
        var visualImpales = new ListTag();
        for (var entry : impales) {
            var p=point(entry.anchor());p.putUUID("target",entry.target());p.putLong("start",entry.end()-40);
            visualImpales.add(p);
        }
        tag.put("visualImpales",visualImpales);
        tag.putBoolean("won",won);tag.putBoolean("failed",timeoutDefeated);
        return tag;
    }

    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putLong("savedTick",now());tag.putLong("generation",roundGeneration);
        tag.put("statistics",statistics.snapshot());
        tag.putString("phase", phase.name());
        tag.putInt("sacrifices", sacrificeCount); tag.putInt("scytheKills", scytheKills); tag.putInt("holes", consumedHoles);
        tag.putBoolean("broken", shieldBroken); tag.putBoolean("won", won); tag.putBoolean("failed", timeoutDefeated);
        tag.putLong("markReady", markReady); tag.putLong("chainReady", chainReady); tag.putLong("thrustReady", thrustReady);
        tag.putLong("summonEnd", summonEnd); tag.putLong("trialEnd", trialEnd);
        if (mark != null) tag.putUUID("mark", mark);
        tag.putBoolean("forcedVisible", secondPhase()); tag.putBoolean("trialVisuals", phase == Phase.TRIAL);
        if(markedRole!=null)tag.putString("markedRole",markedRole.identifier().toString());
        if(markedDimension!=null)tag.putString("markedDimension",markedDimension.toString());
        tag.putBoolean("oldGlowing", oldGlowing); tag.putBoolean("frozeTime", frozeTime); tag.putBoolean("oldTimeFrozen", oldTimeFrozen);
        tag.putBoolean("ownShield", ownShield); tag.putInt("oldArmor", oldArmor);
        var lifecycle = new CompoundTag();
        var entries = new ListTag();
        for (var entry : stashed.values()) entries.add(entry.snapshot());
        lifecycle.put("stash", entries);
        var queued = new ListTag();
        for (var gun : guns) {
            var g = point(gun.anchor); g.putUUID("target", gun.target); g.putInt("slot", gun.slot);
            g.putLong("due", gun.due); g.putBoolean("temporary", gun.temporary); g.put("stack", gun.stack.save(lookup)); queued.add(g);
        }
        lifecycle.put("guns", queued);
        var holes = new ListTag();
        for (int i=0;i<HOLES;i++) if (holePositions[i]!=null) { var h=point(holePositions[i]);h.putInt("index",i);holes.add(h); }
        lifecycle.put("holes", holes);
        if (chain != null) {
            var c=point(chain.anchor);c.putUUID("target",chain.target);c.putLong("start",chain.start);
            c.putBoolean("bound",chain.bound);c.putString("dimension",chain.dimension.toString());
            if (chain.role!=null)c.putString("role",chain.role.identifier().toString());
            c.put("restrictions",chain.restrictions.snapshot());lifecycle.put("chain",c);
        }
        var pulling = new ListTag();
        for (var pull : pulls) {
            var p=point(pull.anchor);p.put("origin",point(pull.origin));p.putUUID("target",pull.target);p.putLong("end",pull.end);
            p.put("restrictions",pull.restrictions.snapshot());pulling.add(p);
        }
        lifecycle.put("pulls",pulling);
        var impaling = new ListTag();
        for (var entry : impales) {
            var p=point(entry.anchor());p.putUUID("target",entry.target());p.putLong("end",entry.end());
            p.put("restrictions",entry.restrictions().snapshot());impaling.add(p);
        }
        lifecycle.put("impales",impaling);
        tag.put("lifecycle",lifecycle);
        var victims=new ListTag();for(var id:permanentVictims)victims.add(StringTag.valueOf(id.toString()));tag.put("permanentVictims",victims);
    }

    private static CompoundTag point(Vec3 at) {
        var tag=new CompoundTag();tag.putDouble("x",at.x);tag.putDouble("y",at.y);tag.putDouble("z",at.z);return tag;
    }

    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        statistics.restore(tag.getCompound("statistics"));
        try { phase = Phase.valueOf(tag.getString("phase")); } catch (IllegalArgumentException ignored) { phase = Phase.FINISHED; }
        sacrificeCount = Math.clamp(tag.getInt("sacrifices"), 0, SACRIFICES);
        scytheKills = Math.max(0, tag.getInt("scytheKills")); consumedHoles = tag.getInt("holes") & 63;
        shieldBroken = tag.getBoolean("broken"); won = tag.getBoolean("won"); timeoutDefeated = tag.getBoolean("failed");
        mark = tag.hasUUID("mark") ? tag.getUUID("mark") : null;
        markReady = tag.getLong("markReady"); chainReady = tag.getLong("chainReady"); thrustReady = tag.getLong("thrustReady");
        summonEnd = tag.getLong("summonEnd"); trialEnd = tag.getLong("trialEnd");
        receivedLifecycle=tag.getCompound("lifecycle").copy();
    }

    @Override public void writeToRewindNbt(CompoundTag tag,HolderLookup.Provider lookup){
        writeToSyncNbt(tag,lookup);if(player instanceof ServerPlayer)WanghunRewind.capture(this,tag);
    }
    @Override public void readFromRewindNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        if(player instanceof ServerPlayer)WanghunRewind.restore(this,tag,lookup);
        else readFromSyncNbt(tag,lookup);
    }

    /** 回溯适配器完成跨玩家恢复后，再重建本职业的属性和阶段授权。 */
    void reapplyAfterRewind(CompoundTag tag,long shift){
        visualRevision++;
        statistics.rebase(shift);
        oldGlowing=tag.getBoolean("oldGlowing");oldArmor=tag.getInt("oldArmor");ownShield=tag.getBoolean("ownShield");
        oldTimeFrozen=tag.getBoolean("oldTimeFrozen");frozeTime=tag.getBoolean("frozeTime");
        markReady+=shift;chainReady+=shift;thrustReady+=shift;summonEnd+=shift;trialEnd+=shift;
        if(mark!=null){
            var target=owner().server.getPlayerList().getPlayer(mark);
            var role=target==null?null:SREGameWorldComponent.KEY.get(target.level()).getRole(target);
            if(role!=null&&role.identifier().toString().equals(tag.getString("markedRole"))
                    &&target.level().dimension().location().toString().equals(tag.getString("markedDimension"))){markedRole=role;markedDimension=target.level().dimension().location();}
            else clearMark();
        }
        speed(phase==Phase.TRIAL?(shieldBroken?BROKEN_SPEED_BONUS:SPEED_BONUS):0);
        player.setGlowingTag(secondPhase()||oldGlowing);
        SREGameTimeComponent.KEY.get(player.level()).setTimeFrozen(secondPhase() || oldTimeFrozen || CharaMeta.locked(player.level()));
        if(phase==Phase.TRIAL&&shieldBroken)ensureWeapon();else removeWeapon();
        lastStep=Long.MIN_VALUE;skills();publish();
    }
}
