package org.agmas.noellesroles.game.roles.neutral.wanghun;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRole;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaCrossRole;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.chat.RoleChatPhases;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRules.*;

/** 独立中立亡魂，技能、胜负与跨系统接入集中在这里。 */
public final class WanghunRole extends CustomWinnerRole {
    public static final ResourceLocation ID = Noellesroles.id("wanghun");
    public static final ResourceLocation MARK = Noellesroles.id("wanghun_mark"), CHAIN = Noellesroles.id("wanghun_chain"),
            SUMMON = Noellesroles.id("wanghun_summon"), THRUST = Noellesroles.id("wanghun_thrust"),
            BLESSING = Noellesroles.id("wanghun_blessing");
    public static final ResourceLocation SACRIFICE = Noellesroles.id("wanghun_sacrifice"), BACKLASH = Noellesroles.id("wanghun_backlash");
    private static final ResourceLocation END_PHASE = Noellesroles.id("wanghun_resolution");
    private static final ResourceLocation STASH_PHASE = Noellesroles.id("wanghun_stash");
    private static java.util.function.Predicate<UUID> clientMarkProbe = id -> false;
    public static void setClientMarkProbe(java.util.function.Predicate<UUID> probe) { clientMarkProbe = probe; }

    public WanghunRole() {
        super(ID, 0x9B102D, false, false, MoodType.NONE, -1, true);
        setNeutrals(true);
        setCanUseInstinct(false);
        setInstinctNightVision(false);
        setRoleData(WanghunRoleData::new);
        setDefaultEnableNeededPlayerCount(MIN_PLAYERS);
        setDefaultEnableChance(1000);
        setDefaultMax(1);
        setSelfSelectable(false);
        setCanBeRandomedByOtherRoles(false);
    }

    public static WanghunRoleData data(Player player) {
        return player != null && SREGameWorldComponent.KEY.get(player.level()).getRole(player) instanceof WanghunRole
                ? RoleData.getNullable(WanghunRoleData.class, player) : null;
    }

    public static boolean rawAlive(Player player) {
        return player != null && player.isAlive() && !player.isSpectator() && !player.isCreative();
    }
    public static boolean activeTarget(Player player) {
        return rawAlive(player) && SREGameWorldComponent.KEY.get(player.level()).getRole(player) != null
                && !WraithStashManager.isStashed(player) && !PelicanManager.isStashed(player) && !pulling(player);
    }
    public static boolean activeOwner(ServerPlayer player) {
        // 创造模式是临时调试状态，不能因此结束职业生命周期并清空 HUD。
        return player != null && player.isAlive() && !player.isSpectator() && !PelicanManager.isStashed(player)
                && SREGameWorldComponent.KEY.get(player.level()).isRunning();
    }
    public static boolean canAct(ServerPlayer player) {
        return activeOwner(player) && !player.isCreative() && !player.hasEffect(ModEffects.USED_BANED)
                && !player.hasEffect(ModEffects.SKILL_BANED) && !player.hasEffect(ModEffects.MOVE_BANED)
                && !net.exmo.sre.meeting.MeetingManager.isActive(player.serverLevel());
    }

    /** 标记仅接受真实参赛角色，终局碎印在施放时判定。 */
    public static boolean markable(Player target) {
        return activeTarget(target);
    }

    /** 在武器消耗和误伤判定前消费合法救援；射线仍须命中锁链或受缚者。 */
    public static boolean rescue(ServerPlayer attacker, net.minecraft.world.entity.Entity hit, boolean gun) {
        if (hit instanceof WanghunChainTarget chain) return chain.hit(attacker, gun);
        if (!(hit instanceof ServerPlayer victim)) return false;
        var data = chaining(victim.getUUID());
        if (data == null || attacker == victim || attacker == data.getPlayer() || !canAct(attacker)
                || !canInterrupt(attacker.level().getGameTime() - data.chain.start)
                || attacker.level() != victim.level() || !attacker.hasLineOfSight(victim)) return false;
        var stack = attacker.getMainHandItem();
        if (stack.isEmpty() || attacker.getCooldowns().isOnCooldown(stack.getItem())
                || (gun ? !realGun(stack) : !(stack.getItem() instanceof KnifeItem)
                || stack.getItem() instanceof org.agmas.noellesroles.content.item.FakeKnifeItem)) return false;
        Vec3 eye = attacker.getEyePosition(), end = eye.add(attacker.getLookAngle().scale(gun ? 30 : 3));
        if (victim.getBoundingBox().inflate(.015).clip(eye, end).isEmpty()) return false;
        var first = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(attacker, eye, end,
                attacker.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1),
                e -> e.isPickable() && e != attacker, eye.distanceToSqr(end));
        if (first == null || first.getEntity() != victim && !(first.getEntity() instanceof WanghunChainTarget)) return false;
        data.cancelChain();
        record((ServerPlayer)data.getPlayer(), "rescue", attacker.getDisplayName());
        return true;
    }

    public static ServerPlayer aim(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition(), delta = player.getLookAngle().scale(range);
        Vec3 end = player.level().clip(new net.minecraft.world.level.ClipContext(eye, eye.add(delta),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getLocation();
        var hit = ProjectileUtil.getEntityHitResult(player, eye, end, player.getBoundingBox().expandTowards(delta).inflate(1),
                e -> e instanceof ServerPlayer other && other != player && activeTarget(other), eye.distanceToSqr(end));
        return hit != null && hit.getEntity() instanceof ServerPlayer target
                && player.hasLineOfSight(target) ? target : null;
    }

    /** 可见性只改变观察者的渲染，服务端受伤和碰撞完全保留。 */
    public static boolean visibleTo(Player target, Player observer) {
        if (target == null || observer == null || target == observer) return true;
        var data = data(target);
        if (data == null || data.phase != Phase.PHASE_ONE) return true;
        if (observer.isSpectator() || CharaRole.isGenocideActive(observer)) return true;
        var role = SREGameWorldComponent.KEY.get(observer.level()).getRole(observer);
        return !WanghunRules.hiddenFrom(data.phase, role != null && role.canUseKiller(),
                SREGameTimeComponent.KEY.get(observer.level()).getTime(), SREPlayerMoodComponent.KEY.get(observer).getMood(),
                observer.getBoundingBox().getCenter().distanceToSqr(target.getBoundingBox().getCenter()));
    }

    /** 只对服务端当前正在结算的真实链锁生效，不能让普通攻击借用穿盾规则。 */
    private static boolean chainExecution(io.wifi.starrailexpress.DeathInfo info) {
        var data = data(info.killer());
        return data != null && data.pendingCause == Cause.CHAIN && SACRIFICE.equals(info.deathReason())
                && info.victim().getUUID().equals(data.pendingVictim);
    }

    public static WanghunRoleData chaining(UUID target) {
        var server = SRE.SERVER;
        if (server == null) return null;
        for (var owner : server.getPlayerList().getPlayers()) {
            var data = data(owner);
            if (data != null && data.chain != null && data.chain.target.equals(target)) return data;
        }
        return null;
    }

    public static boolean locked(Player player) {
        if (WraithStashManager.isStashed(player)) return true;
        if (pulling(player)) return true;
        if (SRE.SERVER!=null) for(var owner:SRE.SERVER.getPlayerList().getPlayers()) {
            var own=data(owner);if(own!=null&&own.impales.stream().anyMatch(p->p.target().equals(player.getUUID())))return true;
        }
        var data = chaining(player.getUUID());
        return data != null && data.chain.bound;
    }

    public static boolean marked(Player target) {
        if (target == null) return false;
        if (target.level().isClientSide) return clientMarkProbe.test(target.getUUID());
        if (SRE.SERVER == null) return false;
        for (var owner : SRE.SERVER.getPlayerList().getPlayers()) {
            var data = data(owner);
            if (data != null && target.getUUID().equals(data.mark) && activeTarget(target)) return true;
        }
        return false;
    }

    public static boolean pulling(Player target) {
        if (target == null || target.level().isClientSide || SRE.SERVER == null) return false;
        for (var owner : SRE.SERVER.getPlayerList().getPlayers()) {
            var data = data(owner);
            if (data != null && data.isPulling(target.getUUID())) return true;
        }
        return false;
    }

    /** 返回 true 表示该次普通死亡请求已在前置阶段安全消费。 */
    public static boolean interceptDeath(Player victim, Player killer, ResourceLocation reason, boolean forced) {
        if (victim instanceof ServerPlayer target && killer != victim) {
            var source = data(killer);
            if (source != null && (forced || source.pendingCause!=null || WanghunInteractions.projection(target))
                    && WanghunInteractions.intercept(source, target, reason)) return true;
            if (forced && source != null && source.secondPhase() && !source.finishing && source.interceptKill(target)) return true;
        }
        if (forced) return false;
        if (WraithStashManager.isStashed(victim) || killer != null && locked(killer)) return true;
        var data = chaining(victim.getUUID());
        if (data == null || killer == null || killer == victim || killer == data.getPlayer()
                || !activeTarget(killer) || killer.hasEffect(ModEffects.MOVE_BANED)
                || killer.hasEffect(ModEffects.USED_BANED) || killer.hasEffect(ModEffects.SKILL_BANED)
                || !canInterrupt(victim.level().getGameTime() - data.chain.start)) return false;
        if (!rescueWeapon(killer, reason)) return false;
        data.cancelChain();
        record((ServerPlayer) data.getPlayer(), "rescue", victim.getDisplayName());
        return true;
    }

    private static boolean rescueWeapon(Player attacker, ResourceLocation reason) {
        if (reason == null) return false;
        String path = reason.getPath();
        boolean knife = path.equals("knife_stab") && attacker.getMainHandItem().getItem() instanceof KnifeItem
                && !(attacker.getMainHandItem().getItem() instanceof org.agmas.noellesroles.content.item.FakeKnifeItem);
        boolean gun = java.util.Set.of("gun_shot", "revolver_shot", "derringer_shot", "silenced_pistol_shot",
                "desert_eagle_shot", "shotgun_shot", "sniper_shot", "sniper_rifle_shot").contains(path)
                && realGun(attacker.getMainHandItem());
        return knife || gun;
    }

    public static boolean realGun(ItemStack stack) {
        return !stack.isEmpty() && stack.is(TMMItemTags.GUNS)
                && !(stack.getItem() instanceof org.agmas.noellesroles.content.item.FakeRevolverItem);
    }

    public static Vec3 safePoint(ServerLevel level, Vec3 at, ServerPlayer target) {
        for (int dy = 0; dy <= 4; dy++) for (int radius = 0; radius <= 3; radius++)
            for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                Vec3 p = at.add(dx, dy, dz);
                var box = target.getBoundingBox().move(p.subtract(target.position()));
                if (p.y > level.getMinBuildHeight() && level.getWorldBorder().isWithinBounds(box)
                        && level.noCollision(target, box) && level.getBlockState(net.minecraft.core.BlockPos.containing(p).below())
                        .isCollisionShapeFullBlock(level, net.minecraft.core.BlockPos.containing(p).below())) return p;
            }
        var spawn = level.getSharedSpawnPos();
        return Vec3.atBottomCenterOf(spawn);
    }

    public static void record(ServerPlayer owner, String kind, Component target) {
        var data=data(owner);if(data!=null)data.statistics.event(owner,kind,target);
        // 一阶段献祭保留内部回放与统计，但不公开播报死者和亡魂姓名。
        SRE.REPLAY_MANAGER.recordCustomEvent(Component.translatable("replay.noellesroles.wanghun." + kind,
                owner.getDisplayName(), target), "permanent".equals(kind));
    }

    public static void broadcast(ServerLevel level, String key) {
        var message = Component.translatable("message.noellesroles.wanghun." + key);
        for (var player : level.players()) player.sendSystemMessage(message);
    }

    public static void sacrificed(ServerPlayer owner, ServerPlayer target) {
        for (var observer : owner.serverLevel().players()) observer.sendSystemMessage(Component.translatable(
                "message.noellesroles.wanghun.sacrifice", target.getDisplayName()));
    }

    public static void sendThrust(ServerPlayer owner, Vec3 anchor, ServerPlayer target) {
        var tag = new CompoundTag();
        tag.putUUID("owner", owner.getUUID()); tag.putBoolean("thrust", true); tag.putLong("tick", owner.level().getGameTime());
        tag.putString("dimension", owner.level().dimension().location().toString());
        tag.putDouble("x", anchor.x); tag.putDouble("y", anchor.y); tag.putDouble("z", anchor.z);
        Vec3 end = target == null ? owner.level().clip(new net.minecraft.world.level.ClipContext(owner.getEyePosition(),
                owner.getEyePosition().add(owner.getLookAngle().scale(THRUST_RANGE)), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, owner)).getLocation()
                : target.position();
        tag.putDouble("ex", end.x); tag.putDouble("ey", end.y); tag.putDouble("ez", end.z);
        // 客户端收到目标 UUID 会复制并拉动模型，终局只显示锁链轨迹。
        if (target != null && !CharaCrossRole.isLv19Chara(target)) tag.putUUID("target", target.getUUID());
        for (var observer : owner.serverLevel().players())
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(observer, new WanghunPackets.State(tag));
    }

    public static void each(ServerLevel level, Consumer<WanghunRoleData> action) {
        for (var player : List.copyOf(level.players())) {
            try {
                var data = data(player);
                if (data != null) action.accept(data);
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Wanghun {}", player.getUUID(), error);
            }
        }
    }

    public static boolean hasActiveSecondPhase(ServerLevel level) {
        for (var player : level.players()) {
            try {
                var data = data(player);
                if (data != null && data.secondPhase() && !data.finishing && rawAlive(player)) return true;
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Wanghun phase {}", player.getUUID(), error);
            }
        }
        return false;
    }

    /** 抹除接管时钟，返回召唤前的状态，避免抉择结束后仍然冻结。 */
    public static boolean abortForWorldErase(ServerLevel level) {
        boolean frozen = SREGameTimeComponent.KEY.get(level).timeFrozen;
        for (var player : List.copyOf(level.players())) {
            try {
                var data = data(player);
                if (data == null || !data.secondPhase() || data.finishing) continue;
                frozen = data.frozenBeforeSummon();
                data.finish(false, false);
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Wanghun erase {}", player.getUUID(), error);
            }
        }
        return frozen;
    }

    /** 复用统一技能选择包，服务端只允许选择当前阶段的技能。 */
    public static boolean selectSkill(ServerPlayer player, int slot) {
        var data = data(player);
        return data != null && canAct(player) && data.selectableSlots().contains(slot) && RoleSkill.selectSkill(player, slot);
    }

    public static void register() {
        ModRoles.WANGHUN.addTwoWayOpposingRole(ModRoles.PELICAN);
        var rescuePhase=Noellesroles.id("wanghun_rescue_gun");
        AllowShootRevolverDrop.EVENT.addPhaseOrdering(rescuePhase,Event.DEFAULT_PHASE);
        AllowShootRevolverDrop.EVENT.register(rescuePhase,(attacker,target)->{
            var held=chaining(target.getUUID());
            return held!=null&&attacker!=target&&attacker!=held.getPlayer()
                    &&canInterrupt(target.level().getGameTime()-held.chain.start)
                    ? TrueFalseResult.FALSE : TrueFalseResult.PASS;
        });
        io.wifi.starrailexpress.rules.ArmorRules.canStickArmor.add(WanghunRole::chainExecution);
        WanghunChainTarget.init();
        WanghunStatistics.init();
        WanghunRewind.register();
        WanghunPackets.register();
        RoleSkill.register(ModRoles.WANGHUN,
                RoleSkill.skill(MARK, "skill.noellesroles.wanghun.mark", c -> {
                    var data = data(c.player()); return data != null && data.mark(aim(c.player(), MARK_RANGE));
                }).cooldownTicks(MARK_CD).noCastCCA(true).build(),
                RoleSkill.skill(CHAIN, "skill.noellesroles.wanghun.chain", c -> {
                    var data = data(c.player()); return data != null && data.startChain();
                }).cooldownTicks(CHAIN_CD).noCastCCA(true).build(),
                RoleSkill.skill(SUMMON, "skill.noellesroles.wanghun.summon", c -> {
                    var data = data(c.player()); return data != null && data.summon();
                }).noCastCCA(true).build(),
                RoleSkill.skill(THRUST, "skill.noellesroles.wanghun.thrust", c -> {
                    var data = data(c.player()); return data != null && data.thrust();
                }).cooldownTicks(THRUST_CD).noCastCCA(true).build(),
                RoleSkill.skill(BLESSING, "skill.noellesroles.wanghun.blessing", c -> {
                    var data = data(c.player()); return data != null && data.acceptBlessing();
                }).noCastCCA(true).build());
        ServerTickEvents.END_WORLD_TICK.register(level -> each(level, WanghunRoleData::step));
        AfterShieldAllowPlayerDeathWithKiller.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, STASH_PHASE);
        AfterShieldAllowPlayerDeathWithKiller.EVENT.addPhaseOrdering(CharaRole.CHARA_REFUSE_PHASE, STASH_PHASE);
        AfterShieldAllowPlayerDeathWithKiller.EVENT.addPhaseOrdering(CharaRole.CHARA_HP_PHASE, STASH_PHASE);
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register(STASH_PHASE, (victim, killer, reason) -> {
            var data = data(killer);
            return !(victim instanceof ServerPlayer target) || data == null || !data.interceptKill(target);
        });
        OnShieldBroken.EVENT.register((victim, attacker) -> {
            var data = data(victim); if (data != null) data.breakShield();
        });
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> {
            WraithStashManager.trulyDied(victim instanceof ServerPlayer sp ? sp : null);
            if (victim instanceof ServerPlayer target) each(target.serverLevel(), data -> {
                data.clearMarkIf(target.getUUID());
                if (target.getUUID().equals(data.pendingVictim) && data.pendingCause == Cause.CHAIN)
                    data.confirmedPermanent = true;
                data.resolve();
            });
        });
        AllowGameEnd.EVENT.addPhaseOrdering(END_PHASE, Event.DEFAULT_PHASE);
        AllowGameEnd.EVENT.register(END_PHASE, (level, status, loose) -> {
            if (CharaMeta.locked(level)) return GameUtils.WinStatus.NOT_MODIFY;
            for (var player : level.players()) {
                var data = data(player);
                if (data == null) continue;
                if (data.finishing) return GameUtils.WinStatus.NONE;
                if (data.secondPhase()) { data.step(); return data.won ? GameUtils.WinStatus.CUSTOM : GameUtils.WinStatus.NONE; }
            }
            return GameUtils.WinStatus.NOT_MODIFY;
        });
        AllowPlayerWin.EVENT.register((level, player, role, status, end, game) -> role instanceof WanghunRole
                ? status == GameUtils.WinStatus.CUSTOM && "wanghun".equals(end.CustomWinnerID)
                && data(player) != null && data(player).won ? TrueFalseResult.TRUE : TrueFalseResult.FALSE : TrueFalseResult.PASS);
        OnGameStarted.EVENT.register(level -> each(level, WanghunRoleData::resetRound));
        OnGameEnd.EVENT.register((level, game) -> each(level, data -> {
            data.guns.clear(); data.clear();
            WanghunRewind.cleanupMarkers((ServerPlayer)data.getPlayer());
        }));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            var player = handler.player;
            var own = data(player); if (own != null) own.clear();
            var holder = WraithStashManager.owner(player.getUUID());
            if (holder != null) WraithStashManager.release(holder, player, holder.getPlayer().position(), false);
            for (var level : server.getAllLevels()) each(level, data -> {
                data.clearMarkIf(player.getUUID());
                if (data.chain != null && data.chain.target.equals(player.getUUID())) data.cancelChain();
            });
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> each(handler.player.serverLevel(),
                data -> WanghunPackets.send(handler.player, data)));
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register(RoleChatPhases.CHAT_BAN_PHASE,
                (message, sender, params) -> !WraithStashManager.isStashed(sender));
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof Player victim && WraithStashManager.isStashed(victim)) return false;
            if (source.getEntity() instanceof Player attacker && locked(attacker)) return false;
            return true;
        });
        AttackEntityCallback.EVENT.register((attacker, level, hand, victim, hit) ->
                locked(attacker) || victim instanceof Player target && WraithStashManager.isStashed(target)
                        ? InteractionResult.FAIL : InteractionResult.PASS);
        org.agmas.harpymodloader.events.ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (!(player instanceof ServerPlayer target)) return;
            var holder = WraithStashManager.owner(target.getUUID());
            if (holder != null) WraithStashManager.release(holder, target, holder.getPlayer().position(), false);
            for (var level : target.server.getAllLevels()) each(level, data -> {
                data.clearMarkIf(target.getUUID());
                if (data.chain != null && data.chain.target.equals(target.getUUID())) data.cancelChain();
            });
        });
    }

    @Override public List<ItemStack> getDefaultItems() { return List.of(); }
    @Override public List<ShopEntry> getShopEntries() {
        var config = io.wifi.starrailexpress.SREConfig.instance();
        return List.of(
                new ShopEntry(io.wifi.starrailexpress.index.TMMItems.LOCKPICK.getDefaultInstance(),
                        config.lockpickPrice, ShopEntry.Type.TOOL),
                new ShopEntry(io.wifi.starrailexpress.index.TMMItems.CROWBAR.getDefaultInstance(),
                        config.crowbarPrice, ShopEntry.Type.TOOL));
    }
    @Override public boolean haveInstinctNightVision(Player player) { return false; }
    @Override public GameUtils.WinStatus checkWin(ServerPlayer player, GameUtils.WinStatus status) { return GameUtils.WinStatus.NOT_MODIFY; }
    @Override public boolean didPlayerWin(ServerPlayer player, boolean original, GameUtils.WinStatus status) {
        var data = data(player);
        return data != null && data.won && !data.timeoutDefeated && status == GameUtils.WinStatus.CUSTOM
                && "wanghun".equals(SREGameRoundEndComponent.KEY.get(player.level()).CustomWinnerID);
    }
    @Override public void onDeath(Player victim, boolean body, Player killer, ResourceLocation reason) {
        var data = data(victim); if (data != null) data.finish(false, false);
    }
    @Override public void onRemove(ServerPlayer player) { var data = data(player); if (data != null) data.clear(); }
    @Override public InteractionResult onDropItem(Player player, ItemStack stack) {
        return BloodScytheItem.isScythe(stack) ? InteractionResult.FAIL : InteractionResult.PASS;
    }
}
