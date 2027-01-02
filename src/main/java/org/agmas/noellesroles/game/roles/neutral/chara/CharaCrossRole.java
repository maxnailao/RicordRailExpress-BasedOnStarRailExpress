package org.agmas.noellesroles.game.roles.neutral.chara;

import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRoleData;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRules;
import org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager;
import org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyPlayerComponent;
import io.wifi.starrailexpress.index.TMMItems;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.killer.miejianguo.MieRole;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole;
import org.agmas.noellesroles.role.NightwatchmanRole;
import org.agmas.noellesroles.game.roles.innocence.mage.MageRole;
import org.agmas.noellesroles.role_data.neutral.AmonRoleData;
import org.agmas.noellesroles.role_data.killer.DelayerRoleData;
import org.agmas.noellesroles.role_data.killer.DIORoleData;
import org.agmas.noellesroles.role_data.killer.MaChenXuRoleData;
import org.agmas.noellesroles.game.roles.killer.jialekiller.JiaLeKillerRoleData;
import org.agmas.noellesroles.game.roles.neutral.gambler.GamblerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.fool.FoolPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.fortuneteller.FortunetellerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager;
import org.agmas.noellesroles.utils.MCItemsUtils;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import org.agmas.noellesroles.content.item.RiotShieldHandler;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.network.original.SniperLaserAimC2SPayload;
import io.wifi.starrailexpress.compat.tacz.TaczXm20Compat;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.util.SniperProjectileUtil;
import org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaEventHandler;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.game.roles.neutral.kidnapper.KidnappedCCA;
import org.agmas.noellesroles.game.roles.neutral.kidnapper.KidnapperPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import pro.fazeclan.river.stupid_express.constants.SEEffects;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.AllowPlayerControlled;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameStarted;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnShieldBroken;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.agmas.noellesroles.game.roles.neutral.thief.ThiefPlayerComponent;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.WizardRoleData;
import org.agmas.noellesroles.utils.RoleUtils;

/** 仅在服务端结算跨职业交互，向参与者单独发送反馈。 */
public final class CharaCrossRole {
    private static final int RED = 0xFFFF243C;
    private static final int DURATION = 200;
    private static final Map<ServerLevel, CharaCrossRole> ROUNDS = new IdentityHashMap<>();
    private final Set<UUID> conspiracyFirstUsed = new HashSet<>();
    private final Set<UUID> refusedAt19 = new HashSet<>();
    private final Set<VoodooBinding> voodooBoundWarned = new HashSet<>();
    private final Map<UUID, Backlash> backlash = new HashMap<>();
    private final Map<UUID, UUID> controls = new HashMap<>();


    private final Set<UUID> cowboyJusticeUsed = new HashSet<>();
    private final Map<UUID, JusticeDraw> justiceDraws = new HashMap<>();

    private static final class JusticeDraw {
        final UUID target;
        int ticks = 120;

        JusticeDraw(ServerPlayer target) {
            this.target = target.getUUID();
        }
    }

    public static boolean handleCowboyChallengeLv19(ServerPlayer cowboy, ServerPlayer target) {
        var current = round(cowboy.serverLevel());
        var comp = CowboyPlayerComponent.KEY.get(cowboy);
        if (current.cowboyJusticeUsed.contains(cowboy.getUUID())) {
            comp.setDuelCooldown(300);
            cowboy.closeContainer();
            CharaRole.sound(cowboy, CharaSounds.CUT_BUTTON);
            line(cowboy, "cowboy_lv19_repeat");
            return false;
        }
        var shop = SREPlayerShopComponent.KEY.get(cowboy);
        if (shop.balance < CowboyDuelManager.COST) {
            cowboy.displayClientMessage(Component.translatable("message.noellesroles.niuzai_juedouba.duel_no_coin",
                    CowboyDuelManager.COST).withStyle(net.minecraft.ChatFormatting.RED), true);
            return false;
        }
        shop.spendCoins(CowboyDuelManager.COST, MoneyFlow.ExpenseType.SKILL);
        current.cowboyJusticeUsed.add(cowboy.getUUID());
        comp.setDuelCooldown(CowboyDuelManager.COOLDOWN_TICKS);
        ConfigWorldComponent.onPlayerUsedSkill(cowboy);
        cowboy.closeContainer();
        SREArmorPlayerComponent.KEY.get(cowboy).addTimedArmor(1, 120);
        cowboy.getCooldowns().removeCooldown(TMMItems.REVOLVER);
        for (var stack : cowboy.getInventory().items) {
            if (justiceRevolver(stack)) cowboy.getCooldowns().removeCooldown(stack.getItem());
        }
        current.justiceDraws.put(cowboy.getUUID(), new JusticeDraw(target));
        justiceReady(cowboy, 6);
        CharaPackets.mark(target, cowboy, 120, RED);
        CharaSoulEchoes.onYellowVisual(cowboy, cowboy.position().add(0, 1.1, 0));
        cowboy.serverLevel().playSound(null, cowboy.getX(), cowboy.getY(), cowboy.getZ(),
                SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1F, 1.1F);
        CharaRole.soundWorld(target, CharaSounds.CUT_BUTTON);
        line(target, "cowboy_lv19");
        line(cowboy, "cowboy_lv19_other");
        CharaReplay.cross("cowboy_justice", target, cowboy);
        return true;
    }

    private static void justiceReady(ServerPlayer cowboy, int seconds) {
        cowboy.displayClientMessage(Component.translatable("hud.noellesroles.chara.cowboy_justice_ready", seconds)
                .withStyle(style -> style.withColor(0xFFDA69)), true);
    }

    private static boolean justiceAlive(ServerPlayer player) {
        return player != null && !player.isRemoved() && !player.hasDisconnected()
                && player.isAlive() && !player.isSpectator();
    }

    private static boolean validJustice(ServerLevel level, ServerPlayer cowboy, ServerPlayer target) {
        var game = SREGameWorldComponent.KEY.get(level);
        return justiceAlive(cowboy) && justiceAlive(target) && cowboy.level() == level && target.level() == level
                && game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && game.isRole(cowboy, ModRoles.NIUZAI_JUEDOUBA) && isChara(target) && isLv19Chara(target);
    }

    static void clearJustice(ServerLevel level, UUID id) {
        var current = ROUNDS.get(level);
        if (current != null) current.justiceDraws.entrySet().removeIf(entry ->
                id.equals(entry.getKey()) || id.equals(entry.getValue().target));
    }

    private static boolean justiceRevolver(net.minecraft.world.item.ItemStack stack) {
        return !stack.is(ModItems.FAKE_REVOLVER)
                && !(stack.getItem() instanceof io.wifi.starrailexpress.content.item.DerringerItem)
                && (stack.is(TMMItems.REVOLVER)
                || stack.getItem() instanceof io.wifi.starrailexpress.content.item.RevolverItem
                || stack.getItem() instanceof io.wifi.starrailexpress.content.item.StandardRevolverItem
                || stack.getItem() instanceof org.agmas.noellesroles.content.item.BanditRevolverItem
                || stack.getItem() instanceof org.agmas.noellesroles.content.item.OnceRevolverItem
                || stack.getItem() instanceof org.agmas.noellesroles.content.item.PatrollerRevolverItem
                || stack.getItem() instanceof org.agmas.noellesroles.content.item.SheriffRevolverItem);
    }

    /** 已通过开火校验后调用；返回真表示绑定目标命中已独立结算，跳过普通枪伤和掉枪。 */
    public static boolean resolveCowboyJusticeShot(ServerPlayer cowboy, net.minecraft.world.item.ItemStack stack,
                                                   net.minecraft.world.entity.Entity hit) {
        if (!justiceRevolver(stack)) return false;
        var current = ROUNDS.get(cowboy.serverLevel());
        if (current == null) return false;
        var draw = current.justiceDraws.remove(cowboy.getUUID());
        if (draw == null) return false;
        var target = cowboy.serverLevel().getServer().getPlayerList().getPlayer(draw.target);
        if (!validJustice(cowboy.serverLevel(), cowboy, target)) return false;
        if (hit != target || cowboy.distanceToSqr(target) >= 30 * 30) {
            justiceMiss(cowboy, target);
            return false;
        }
        var data = CharaRole.data(target);
        if (data == null) return false;
        int damage = Math.max(1, Math.round(data.maxHp * .45F));
        CharaRole.sound(target, CharaSounds.HEAVY_DAMAGE);
        if (data.hp <= damage) {
            data.hp = 0;
            data.publish();
            line(target, "cowboy_justice_kill");
            line(cowboy, "cowboy_justice_kill_other");
            CharaReplay.cross("cowboy_justice_kill", cowboy, target);
            CharaSoulEchoes.onYellowTriggered(cowboy, target);
            // 仍经统一死亡入口完成击杀、审判者计数与回溯，避免再次经过多击血条。
            GameUtils.forceKillPlayer(target, true, cowboy, GameConstants.DeathReasons.REVOLVER);
        } else {
            data.frenzyUntil = 0;
            applySkillDamage(target, data, damage);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0));
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80));
            CharaPackets.play(target, CharaPackets.Scene.REFUSE_LITE);
            exchange(target, cowboy, "cowboy_justice_hit");
            CharaReplay.cross("cowboy_justice_hit", cowboy, target);
            CharaSoulEchoes.onYellowTriggered(cowboy, target);
            onCharaDamagedBy(target, cowboy);
        }
        return true;
    }

    private static void justiceMiss(ServerPlayer cowboy, ServerPlayer target) {
        var data = CharaRole.data(target);
        if (data == null) return;
        CharaRole.knifeCooldown(target, data, 0);
        target.getCooldowns().removeCooldown(CharaItems.KNIFE);
        data.publish();
        exchange(target, cowboy, "cowboy_justice_miss");
        CharaReplay.cross("cowboy_justice_miss", cowboy, target);
    }

    private void tickJustice(ServerLevel level) {
        // 先移除再结算，死亡或回溯回调不会修改正在遍历的状态。
        var expired = new ArrayList<UUID>();
        for (var entry : justiceDraws.entrySet()) {
            try {
                var cowboy = level.getServer().getPlayerList().getPlayer(entry.getKey());
                var target = level.getServer().getPlayerList().getPlayer(entry.getValue().target);
                if (!validJustice(level, cowboy, target)) {
                    expired.add(entry.getKey());
                    continue;
                }
                int ticks = --entry.getValue().ticks;
                if (ticks <= 0) expired.add(entry.getKey());
                else if (ticks % 20 == 0) justiceReady(cowboy, ticks / 20);
            } catch (RuntimeException | LinkageError error) {
                expired.add(entry.getKey());
                SRE.LOGGER.error("[CharaCrossRole] Justice Draw tick failed for {}", entry.getKey(), error);
            }
        }
        for (var id : expired) {
            var draw = justiceDraws.remove(id);
            try {
                var cowboy = level.getServer().getPlayerList().getPlayer(id);
                var target = level.getServer().getPlayerList().getPlayer(draw.target);
                if (draw.ticks <= 0 && validJustice(level, cowboy, target)) justiceMiss(cowboy, target);
            } catch (RuntimeException | LinkageError error) {
                SRE.LOGGER.error("[CharaCrossRole] Justice Draw expiry failed for {}", id, error);
            }
        }
    }

    public static void onCowboyDuelStart(ServerPlayer cowboy, ServerPlayer target) {
        for (var player : List.of(cowboy, target)) {
            var data = CharaRole.data(player);
            if (isChara(player) && data != null && data.level <= 18)
                line(player, data.level == 1 ? "cowboy_enter_frisk" : "cowboy_enter_chara");
        }
    }

    public static void onCowboyDuelWin(ServerPlayer winner, ServerPlayer loser) {
        var data = CharaRole.data(winner);
        if (!isChara(winner) || data == null || data.level > 18) return;
        line(winner, data.level == 1 ? "cowboy_win_frisk" : "cowboy_win_chara");
        if (data.level > 1) line(loser, "cowboy_win_chara_other");
    }

    public static boolean resistCowboyExecution(ServerPlayer loser, ServerPlayer winner) {
        if (!isChara(loser)) return false;
        if (isLv19Chara(loser)) return true;
        var data = CharaRole.data(loser);
        if (data == null) return false;
        if (data.level == 1) return CharaSave.canExternalRefuse(loser)
                && CharaSave.tryExternalRefuse(loser, winner, "cowboy");
        int damage = Math.max(1, Math.round(data.maxHp * .75F));
        if (data.hp <= damage) {
            line(loser, "cowboy_fatal");
            line(winner, "cowboy_kill");
            return false;
        }
        applySkillDamage(loser, data, damage);
        loser.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80));
        CharaPackets.play(loser, CharaPackets.Scene.REFUSE_LITE);
        exchange(loser, winner, "cowboy_survive");
        CharaReplay.cross("cowboy_survive", loser, winner);
        return true;
    }

    private CharaCrossRole() {}

    private static CharaCrossRole round(ServerLevel level) {
        return ROUNDS.computeIfAbsent(level, ignored -> new CharaCrossRole());
    }

    static void register() {
        OnGameStarted.EVENT.register(level -> {
            reset(level);
            round(level);
        });
        OnGameEnd.EVENT.register((level, game) -> reset(level));
        ServerWorldEvents.UNLOAD.register((server, level) -> {
            CharaSoulEchoes.reset(level);
            ROUNDS.remove(level);
        });
        ServerTickEvents.END_WORLD_TICK.register(level -> {
            var current = ROUNDS.get(level);
            if (current != null) current.tick(level);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> leave(handler.player));
        AllowPlayerControlled.EVENT.register(CharaCrossRole::allowControl);
        OnShieldBroken.EVENT.register((victim, attacker) -> {
            if (victim instanceof ServerPlayer player) onCharaDamagedBy(player, attacker);
        });
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> {
            if (victim instanceof ServerPlayer player) {
                var current = ROUNDS.get(player.serverLevel());
                if (current != null) {
                    current.wanghunDeath(player, killer);
                    current.finishOverwrite(player, killer, reason);
                }
                if (reason != null && !reason.getPath().equals("poison") && !CharaRole.bypassHealth(victim, reason))
                    onCharaDamagedBy(player, killer);
                leave(player);
            }
        });
    }

    private static void reset(ServerLevel level) {
        CharaSoulEchoes.reset(level);
        var current = ROUNDS.remove(level);
        if (current == null) return;
        CharaRole.each(level, player -> {
            if (current.backlash.containsKey(player.getUUID())) syncBacklash(player, null);
            if (current.controls.containsKey(player.getUUID())) syncControl(player, false);
        });
    }

    private static void leave(ServerPlayer player) {
        CharaSoulEchoes.leave(player);
        var level = player.serverLevel();
        var current = ROUNDS.get(level);
        if (current == null) return;
        UUID id = player.getUUID();
        clearJustice(level, id);
        current.scopes.keySet().removeIf(pair -> pair.hunter.equals(id) || pair.chara.equals(id));
        current.backlash.entrySet().removeIf(entry -> {
            if (!id.equals(entry.getKey()) && !id.equals(entry.getValue().chara)) return false;
            if (level.getPlayerByUUID(entry.getKey()) instanceof ServerPlayer writer) syncBacklash(writer, null);
            return true;
        });
        current.controls.entrySet().removeIf(entry -> {
            if (!id.equals(entry.getKey()) && !id.equals(entry.getValue())) return false;
            if (level.getPlayerByUUID(entry.getKey()) instanceof ServerPlayer controller) syncControl(controller, false);
            return true;
        });
    }

    public static boolean isChara(Player player) {
        return SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.CHARA);
    }

    public static boolean isLv19Chara(Player target) {
        var data = CharaRole.data(target);
        return (data != null && data.level >= 19) || CharaRole.isGenocideActive(target);
    }

    static void line(ServerPlayer player, String key) {
        if (player != null) CharaPackets.say(player, "cross." + key);
    }

    static void exchange(ServerPlayer chara, ServerPlayer attacker, String key) {
        line(chara, key);
        line(attacker, key + "_other");
        CharaRole.sound(chara, CharaSounds.HEART_CRACK);
        if (attacker != null) CharaRole.sound(attacker, CharaSounds.HEART_CRACK);
    }

    static void pushAway(ServerPlayer source, ServerPlayer target) {
        var direction = target.position().subtract(source.position()).normalize();
        target.push(direction.x * .65, .18, direction.z * .65);
        target.hurtMarked = true;
    }

    private final Set<UUID> wanghunMarked = new HashSet<>();
    private final Set<UUID> wanghunMet = new HashSet<>();
    private final Set<UUID> wanghunShattered = new HashSet<>();
    private final Set<UUID> wanghunParried = new HashSet<>();
    private final Set<UUID> wanghunSlain = new HashSet<>();
    private final Set<UUID> wanghunEscaped = new HashSet<>();

    static boolean escapedWanghun(ServerPlayer chara) {
        var current = ROUNDS.get(chara.serverLevel());
        return current != null && current.wanghunEscaped.contains(chara.getUUID());
    }

    static void escapeWanghun(ServerPlayer chara, ServerPlayer owner, CharaRoleData data) {
        round(chara.serverLevel()).wanghunEscaped.add(chara.getUUID());
        boolean frisk = data.level == 1;
        data.safeUntil = chara.level().getGameTime() + (frisk ? 40 : 25);
        if (!frisk) {
            data.hp = Math.max(1, Math.min(data.hp, data.maxHp / 2));
            chara.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80));
            CharaPackets.mark(owner, chara, 120, RED);
        }
        wanghunExchange(chara, owner, frisk ? "wanghun_frisk_load" : "wanghun_load");
    }

    static void wanghunExchange(ServerPlayer chara, ServerPlayer owner, String key) {
        line(chara, key);
        line(owner, key + "_other");
        CharaReplay.cross(key, chara, owner);
    }

    static void meetWanghun(ServerPlayer chara, CharaRoleData data) {
        if (round(chara.serverLevel()).wanghunMet.add(chara.getUUID()))
            line(chara, data.level == 1 ? "wanghun_frisk_meet" : "wanghun_meet");
    }

    public static void onWanghunMark(ServerPlayer target) {
        var data = CharaRole.data(target);
        if (data == null || !round(target.serverLevel()).wanghunMarked.add(target.getUUID())) return;
        String key = data.level == 1 ? "wanghun_frisk_mark" : "wanghun_mark";
        data.later(18, () -> line(target, key));
    }

    public static void shatterWanghunMark(ServerPlayer chara, ServerPlayer owner) {
        CharaRole.sound(chara, CharaSounds.CUT_BUTTON);
        CharaRole.sound(owner, CharaSounds.HEART_CRACK);
        if (round(chara.serverLevel()).wanghunShattered.add(chara.getUUID()))
            wanghunExchange(chara, owner, "wanghun_shatter");
    }

    public static boolean interceptWanghunChain(WanghunRoleData source, ServerPlayer target) {
        var data = CharaRole.data(target);
        if (data == null) return false;
        var owner = (ServerPlayer) source.getPlayer();
        if (data.level == 1) return CharaSave.tryExternalRefuse(target, owner, "wanghun_frisk_chain");
        boolean finale = isLv19Chara(target);
        int damage = Math.max(1, Math.round(data.maxHp * (finale ? .25F : .75F)));
        if (data.hp <= damage) {
            data.hp = 0;
            data.publish();
            wanghunExchange(target, owner, finale ? "wanghun_end" : "wanghun_sacrifice");
            return false;
        }
        if (!finale) {
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80));
            CharaRole.ensureKnifeCooldown(target, data, 80);
            pushAway(owner, target);
        }
        applySkillDamage(target, data, damage);
        pushAway(target, owner);
        CharaPackets.play(target, CharaPackets.Scene.REFUSE_LITE);
        CharaRole.soundWorld(target, finale ? CharaSounds.CUT_BUTTON : CharaSounds.HEART_CRACK);
        source.chainReady = owner.level().getGameTime() + WanghunRules.CHAIN_CD / 2;
        SREAbilityPlayerComponent.KEY.get(owner).setSkillCooldown(WanghunRole.CHAIN, WanghunRules.CHAIN_CD / 2);
        wanghunExchange(target, owner, finale ? "wanghun_chain_cut" : "wanghun_chain");
        return true;
    }

    /** 镰刃打空血条后只是暂存，释放时仍需保留存活血量。 */
    public static void stashedByScythe(ServerPlayer target) {
        var data = CharaRole.data(target);
        if (data != null && data.level >= 2 && data.hp == 0) {
            data.hp = 1;
            data.publish();
        }
    }

    public static boolean refuseWanghunThrust(ServerPlayer target, ServerPlayer owner) {
        return CharaSave.tryExternalRefuse(target, owner, "wanghun_frisk_thrust");
    }

    /** 绞刺到期时重读等级。只有返回真时才直接暂存，不能再走强抓拦截。 */
    public static boolean resolveWanghunImpale(WanghunRoleData source, ServerPlayer target) {
        var owner = (ServerPlayer) source.getPlayer();
        var data = CharaRole.data(target);
        if (data == null) return false;
        if (isLv19Chara(target)) {
            handleWanghunThrustLv19(owner, target, source);
            return false;
        }
        if (data.level == 1) return !refuseWanghunThrust(target, owner);
        int damage = Math.max(1, Math.round(data.maxHp * .50F));
        if (data.hp <= damage) {
            data.hp = 1;
            data.publish();
            wanghunExchange(target, owner, "wanghun_impale_stash");
            return true;
        }
        applySkillDamage(target, data, damage);
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60));
        CharaPackets.play(target, CharaPackets.Scene.REFUSE_LITE);
        pushAway(owner, target);
        pushAway(target, owner);
        wanghunExchange(target, owner, "wanghun_impale");
        return false;
    }

    public static void handleWanghunThrustLv19(ServerPlayer owner, ServerPlayer target, WanghunRoleData source) {
        var data = CharaRole.data(target);
        if (data == null || source.finishing || !source.secondPhase()) return;
        CharaRole.soundWorld(target, CharaSounds.CUT_BUTTON);
        CharaPackets.fx(target, CharaPackets.FxType.KNIFE_SHIELD, target.position().add(0, 1, 0));
        int damage = Math.max(1, Math.round(data.maxHp * .30F));
        if (data.hp <= damage) {
            data.hp = 0;
            data.publish();
            wanghunExchange(target, owner, "wanghun_end");
            GameUtils.forceKillPlayer(target, true, owner, WanghunRole.SACRIFICE);
            return;
        }
        applySkillDamage(target, data, damage);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30));
        owner.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30));
        owner.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60));
        CharaPackets.play(target, CharaPackets.Scene.REFUSE_LITE);
        wanghunExchange(target, owner, "wanghun_thrust_cut");
    }

    static void parryWanghun(ServerPlayer chara, ServerPlayer owner, boolean countered) {
        if (!countered) {
            owner.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40));
            CharaRole.soundWorld(owner, CharaSounds.HEAVY_DAMAGE);
        }
        if (round(chara.serverLevel()).wanghunParried.add(chara.getUUID()))
            wanghunExchange(chara, owner, "wanghun_parry");
    }

    public static boolean interceptGenocideHitWanghun(Player victim, Player killer, ResourceLocation reason) {
        if (!(victim instanceof ServerPlayer target) || !(killer instanceof ServerPlayer chara)
                || !CharaMeta.isGenocideOverwrite(chara, target, reason)) return false;
        var source = WanghunRole.data(target);
        if (source == null || source.phase != WanghunRules.Phase.TRIAL || source.shieldBroken) return false;
        var armor = SREArmorPlayerComponent.KEY.get(target);
        if (armor.getPermanentArmor() <= 0) return false;
        CharaSoulEchoes.protectWanghun(target, chara);
        armor.setArmor(armor.getPermanentArmor() - 1, false);
        source.breakShield();
        pushAway(chara, target);
        pushAway(target, chara);
        CharaRole.soundWorld(target, CharaSounds.BLOCK);
        CharaRole.soundWorld(target, CharaSounds.HEAVY_DAMAGE);
        CharaPackets.fx(chara, CharaPackets.FxType.KNIFE_SHIELD, target.position().add(0, 1, 0));
        wanghunExchange(chara, target, "wanghun_shield");
        return true;
    }

    private void wanghunDeath(ServerPlayer victim, Player killer) {
        if (!(killer instanceof ServerPlayer attacker)) return;
        var source = WanghunRole.data(attacker);
        if (source != null && source.pendingCause == WanghunRules.Cause.SCYTHE
                && victim.getUUID().equals(source.pendingVictim) && isLv19Chara(victim))
            wanghunExchange(victim, attacker, "wanghun_end");
        if (WanghunRole.data(victim) != null && CharaRole.fallen(attacker) && !isLv19Chara(attacker)
                && wanghunSlain.add(attacker.getUUID())) line(attacker, "wanghun_slain");
    }

    public static boolean blockDomain(ServerPlayer caster) {
        if (!CharaMeta.isGenocideActive(caster.level())) return false;
        line(caster, "domain");
        return true;
    }

    public static boolean blockBanish(ServerPlayer caster, ServerPlayer target) {
        if (!isLv19Chara(target)) return blockDomain(caster);
        caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40));
        caster.getCooldowns().addCooldown(ModItems.GROSELL_TRAVELOG,
                NoellesRolesConfig.HANDLER.instance().grosellTravelogCooldownSeconds * 10);
        exchange(target, caster, "banish");
        CharaReplay.cross("banish", target, caster);
        return true;
    }

    public static void onBanished(ServerPlayer target) {
        if (isChara(target)) line(target, CharaRole.human(target) ? "exile_frisk" : "exile");
    }

    public static boolean captureJudgment(Player victim, Player killer) {
        if (!(victim instanceof ServerPlayer chara) || !(killer instanceof ServerPlayer captor)
                || !isChara(chara) || isLv19Chara(chara) || GameUtils.isForcedDeathInProgress(chara)
                || !KidnapperPlayerComponent.isJudgmentPhase(captor) || !GameUtils.isPlayerAliveAndSurvival(chara)) return false;
        var data = CharaRole.data(chara);
        if (data == null || data.level > 1 && data.hp > 0) return false;
        if (data.level > 1) {
            data.hp = 1;
            data.publish();
        }
        KidnapperPlayerComponent.captureJudgment(captor, chara);
        CharaReplay.cross("capture", chara, captor);
        return true;
    }

    public static boolean applyCharaSkillHit(Player target, ServerPlayer attacker, float normal, float genocide, String cause) {
        if (!(target instanceof ServerPlayer chara)) return false;
        var data = CharaRole.data(chara);
        if (data == null) return false;
        if (data.level == 1) return CharaSave.tryExternalRefuse(chara, attacker, cause);
        boolean finalStage = isLv19Chara(chara);
        int damage = Math.max(1, finalStage ? Math.round(data.maxHp * genocide) : (int) (data.maxHp * normal));
        if (!finalStage && data.hp <= damage) {
            line(chara, cause + "_fatal");
            line(attacker, cause + "_kill");
            return false;
        }
        applySkillDamage(chara, data, damage);
        CharaPackets.play(chara, CharaPackets.Scene.REFUSE_LITE);
        exchange(chara, attacker, cause + (finalStage ? "_final" : "_survive"));
        CharaReplay.cross(cause, chara, attacker);
        return true;
    }

    public static boolean wraithHit(Player target, ServerPlayer attacker) {
        if (!applyCharaSkillHit(target, attacker, .70F, .35F, "wraith")) return false;
        if (isLv19Chara(target)) attacker.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80));
        else if (CharaRole.fallen(target)) pushAway(attacker, (ServerPlayer) target);
        return true;
    }

    public static boolean pressureHit(ServerPlayer target, ServerPlayer master) {
        if (isLv19Chara(target)) {
            CharaMeta.markVulnerable(target.serverLevel(), master.getUUID(), target.level().getGameTime() + 60);
            var ability = SREAbilityPlayerComponent.KEY.get(master);
            var skill = SRE.id("dianxue_master_press");
            int remaining = ability.getSkillState(skill).cooldown / 2;
            ability.cooldown = remaining;
            ability.setSkillCooldown(skill, remaining);
            exchange(target, master, "pressure_final");
            CharaReplay.cross("pressure", target, master);
        } else if (!applyCharaSkillHit(target, master, .75F, 0, "pressure")) return false;
        pushAway(target, master);
        return true;
    }

    private final Map<UUID, Long> infectionUntil = new HashMap<>();

    public static boolean infectionBlocked(ServerPlayer target) {
        var current = ROUNDS.get(target.serverLevel());
        return current != null && current.infectionUntil.getOrDefault(target.getUUID(), 0L) > target.level().getGameTime();
    }

    public static boolean resistInfection(ServerPlayer victim, ServerPlayer lord) {
        if (infectionBlocked(victim)) return true;
        if (!applyCharaSkillHit(victim, lord, .75F, .30F, "infection")) return false;
        if (CharaRole.fallen(victim)) round(victim.serverLevel()).infectionUntil.put(victim.getUUID(), victim.level().getGameTime() + 200);
        return true;
    }

    public static boolean resistFire(ServerPlayer target, ServerPlayer attacker) {
        if (!applyCharaSkillHit(target, attacker, .70F, .35F, "fire")) return false;
        target.clearFire();
        target.removeEffect(SEEffects.BURNING);
        if (isLv19Chara(target)) target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30));
        return true;
    }

    public static boolean rejectSwallow(ServerPlayer target, ServerPlayer attacker) {
        if (!isLv19Chara(target)) return false;
        pushAway(target, attacker);
        exchange(target, attacker, "swallow");
        CharaReplay.cross("swallow", target, attacker);
        return true;
    }

    public static boolean escapeDigestion(ServerPlayer chara, ServerPlayer knight) {
        var data = CharaRole.data(chara);
        if (data == null) return false;
        if (data.level == 1) {
            if (!CharaSave.canExternalRefuse(chara)) return false;
            return CharaSave.tryExternalRefuse(chara, knight, "digest");
        }
        if (data.hp * 2 <= data.maxHp && !isLv19Chara(chara)) return false;
        PelicanManager.releasePlayer(chara);
        applySkillDamage(chara, data, data.maxHp / 2);
        CharaRole.knifeCooldown(chara, data, 160);
        knight.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
        knight.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80));
        exchange(chara, knight, "digest");
        CharaReplay.cross("digest", chara, knight);
        return true;
    }

    private final Map<UUID, Integer> ropeCuts = new HashMap<>();

    public static boolean rejectKidnap(ServerPlayer victim, ServerPlayer captor) {
        if (!isLv19Chara(victim)) return false;
        pushAway(victim, captor);
        exchange(victim, captor, "rope_final");
        CharaReplay.cross("rope_final", victim, captor);
        return true;
    }

    static void breakBindingOnAscension(ServerPlayer player) {
        UUID captorId = KidnappedCCA.get(player).kidnapper;
        breakBinding(player);
        if (captorId != null && player.level().getPlayerByUUID(captorId) instanceof ServerPlayer captor) {
            exchange(player, captor, "rope_final");
            CharaReplay.cross("rope_final", player, captor);
        }
    }

    private static void breakBinding(ServerPlayer player) {
        KidnappedCCA.get(player).release(true);
        for (var effect : List.of(ModEffects.MOVE_BANED, ModEffects.USED_BANED, ModEffects.SKILL_BANED,
                ModEffects.CHAT_BAN, ModEffects.VOICE_SILENCE, ModEffects.NO_COLLIDE)) player.removeEffect(effect);
    }

    public static boolean tickBinding(ServerPlayer player, ServerPlayer captor, KidnappedCCA binding) {
        var data = CharaRole.data(player);
        if (data == null) {
            if (binding.charaDuration > 0) {
                binding.charaDuration = binding.charaProgress = 0;
                binding.sync();
            }
            return false;
        }
        if (isLv19Chara(player)) {
            breakBindingOnAscension(player);
            return true;
        }
        boolean star = data.level == 1;
        boolean repeat = !star && round(player.serverLevel()).ropeCuts.containsKey(player.getUUID());
        int unlock = repeat ? 900 : data.level >= 13 ? 360 : 500;
        int duration = star && !CharaSave.canStarEscapeKidnap(player) ? 0 : repeat ? 120 : 80;
        if (binding.charaDuration != duration || binding.charaStar != star || binding.charaUnlock != unlock) {
            binding.charaStar = star;
            binding.charaUnlock = unlock;
            binding.charaDuration = duration;
            binding.charaProgress = 0;
            binding.sync();
        }
        if (duration == 0) return false;
        var held = player.getMainHandItem();
        boolean ready = binding.kidnappedTicks >= unlock && (binding.boundIdle || binding.kidnappedTicks >= 800)
                && !CharaRole.blocked(player);
        boolean holding = star ? held.is(CharaItems.MERCY) : held.is(CharaItems.KNIFE) && CharaItems.awakened(held);
        if (!ready || !holding || binding.charaProgress > 0 && binding.charaSlot != player.getInventory().selected) {
            if (binding.charaProgress > 0) {
                binding.charaProgress = 0;
                binding.sync();
                line(player, star ? "rope_star_stop" : "rope_stop");
            }
            return false;
        }
        binding.charaSlot = player.getInventory().selected;
        if (++binding.charaProgress < duration) {
            if (binding.charaProgress == 1 || binding.charaProgress % 20 == 0) binding.sync();
            return false;
        }
        if (star && !CharaSave.restore(player, data)) {
            binding.charaProgress = 0;
            binding.sync();
            line(player, "rope_star_stop");
            return false;
        }
        breakBinding(player);
        if (star) {
            data.clearStar();
            CharaPackets.play(player, CharaPackets.Scene.LOAD);
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60));
        } else {
            CharaRole.soundWorld(player, CharaSounds.CUT_BUTTON);
            player.level().playSound(null, player.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1F, .85F);
            CharaRole.knifeCooldown(player, data, 160);
            if (repeat) {
                data.hp = Math.max(1, data.hp - data.maxHp / 4);
                CharaRole.sound(player, CharaSounds.HEART_CRACK);
            }
            round(player.serverLevel()).ropeCuts.merge(player.getUUID(), 1, Integer::sum);
        }
        data.publish();
        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, star ? 100 : 60));
        String action = star ? "rope_star" : repeat ? "rope_again" : "rope_cut";
        line(player, action);
        line(captor, action + "_other");
        CharaReplay.cross(action, player, captor);
        return true;
    }

    private record SightPair(UUID hunter, UUID chara) {}
    private final Map<SightPair, Long> scopes = new HashMap<>();
    private final Map<SightPair, Long> glintReady = new HashMap<>(), stareReady = new HashMap<>();
    private final Set<SightPair> friskWarned = new HashSet<>(), sniperAnswered = new HashSet<>();
    private final Map<UUID, Set<String>> encounters = new HashMap<>();

    static void encounter(ServerPlayer owner, ServerPlayer target) {
        if (!CharaRole.fallen(owner) || !GameUtils.isPlayerAliveAndSurvival(target)) return;
        var game = SREGameWorldComponent.KEY.get(owner.level());
        if (!CharaMeta.isExemptRole(game, target)) return;
        var role = game.getRole(target);
        String key = role == ModRoles.ZHUIMU ? "zhuimu" : role == ModRoles.PIGE ? "pige" : "monokuma";
        var seen = round(owner.serverLevel()).encounters.computeIfAbsent(owner.getUUID(), ignored -> new HashSet<>());
        if (!seen.add(key)) return;
        line(owner, key);
        if (CharaMeta.isGenocideOwner(owner)) line(target, key + "_echo");
        CharaReplay.cross(key, owner, target);
    }

    private void scanSight(ServerLevel level) {
        var game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRunning() || CharaMeta.locked(level)) {
            scopes.clear();
            return;
        }
        var seen = new HashSet<SightPair>();
        CharaRole.each(level, player -> {
            if (!GameUtils.isPlayerAliveAndSurvival(player) || player.isSpectator()) return;
            if (game.isRole(player, ModRoles.SNOW_HUNTER)) {
                var stack = player.getMainHandItem();
                if (!(SniperRifleItem.isSniperRifle(stack) || TaczXm20Compat.isXm20Any(stack))
                        || !(SniperLaserAimC2SPayload.isAiming(player.getUUID()) || TaczXm20Compat.isAimingTaczXm20(player))) return;
                ServerPlayer target = scopedTarget(player);
                if (target == null) return;
                var pair = new SightPair(player.getUUID(), target.getUUID());
                seen.add(pair);
                watch(player, target, pair, level.getGameTime());
            } else if (game.isRole(player, ModRoles.CHARA) && CharaRole.fallen(player)) {
                boolean publicHunt = CharaMeta.isGenocideOwner(player);
                CharaRole.each(level, target -> {
                    if (!CharaMeta.isExemptRole(game, target) || player.distanceToSqr(target) > 100
                            || !publicHunt && !MonokumaEventHandler.isMonokumaBearForm(target)
                            || !player.hasLineOfSight(target) || !target.hasLineOfSight(player)
                            || player.getLookAngle().dot(target.getEyePosition().subtract(player.getEyePosition()).normalize()) < .45) return;
                    encounter(player, target);
                });
            }
        });
        scopes.keySet().retainAll(seen);
    }

    private static ServerPlayer scopedTarget(ServerPlayer hunter) {
        Vec3 start = hunter.getEyePosition();
        Vec3 end = start.add(hunter.getLookAngle().scale(128));
        ServerPlayer closest = null;
        double distance = Double.MAX_VALUE;
        for (ServerPlayer target : hunter.serverLevel().players()) {
            if (target == hunter || target.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(target)) continue;
            var hit = target.getBoundingBox().inflate(.25).clip(start, end);
            if (hit.isEmpty() || start.distanceToSqr(hit.get()) >= distance) continue;
            closest = target;
            distance = start.distanceToSqr(hit.get());
        }
        if (closest == null || !isChara(closest)) return null;
        if (!hunter.hasLineOfSight(closest) && !clearScopeRay(hunter, closest.getEyePosition())) return null;
        return clearScopeRay(hunter, start.add(hunter.getLookAngle().scale(Math.sqrt(distance)))) ? closest : null;
    }

    private static boolean clearScopeRay(ServerPlayer hunter, Vec3 impact) {
        var level = hunter.serverLevel();
        var ray = new ClipContext(hunter.getEyePosition(), impact, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, hunter) {
            @Override public VoxelShape getBlockShape(BlockState state, BlockGetter world, BlockPos pos) {
                return SniperProjectileUtil.isBarrierBlock(level, pos) ? Shapes.empty() : super.getBlockShape(state, world, pos);
            }
        };
        return level.clip(ray).getType() == HitResult.Type.MISS;
    }

    private void watch(ServerPlayer hunter, ServerPlayer chara, SightPair pair, long now) {
        var data = CharaRole.data(chara);
        if (data == null) return;
        long elapsed = now - scopes.computeIfAbsent(pair, ignored -> now);
        if (CharaMeta.isGenocideOwner(chara)) {
            if (elapsed < 18 || now < stareReady.getOrDefault(pair, 0L)) return;
            if (stareReady.put(pair, now + 900) == null) CharaReplay.cross("stare", chara, hunter);
            CharaRole.sound(hunter, CharaSounds.GLITCH_NOISE);
            CharaVisionManager.flashVessel(hunter, chara);
            line(hunter, CharaArchiveSavedData.get(hunter.serverLevel()).isSoulless(hunter.getUUID()) ? "scope_debt" : "scope_stare");
            line(chara, "scope_final");
        } else if (elapsed >= 36) {
            if (data.level == 1 && friskWarned.add(pair)) line(chara, "scope_frisk");
            if (data.level >= 7 && data.level <= 18 && now >= glintReady.getOrDefault(pair, 0L)) {
                glintReady.put(pair, now + 900);
                line(chara, "scope_glint");
            }
        }
    }

    static void sniperSurvived(ServerPlayer chara, Player killer) {
        if (!(killer instanceof ServerPlayer hunter) || isLv19Chara(chara)
                || !SREGameWorldComponent.KEY.get(hunter.level()).isRole(hunter, ModRoles.SNOW_HUNTER)
                || !round(chara.serverLevel()).sniperAnswered.add(new SightPair(hunter.getUUID(), chara.getUUID()))) return;
        line(hunter, "scope_reply");
        hunter.playNotifySound(CharaSounds.ENCOUNTER, SoundSource.PLAYERS, .8F, .65F);
        CharaReplay.cross("scope_reply", chara, hunter);
    }

    private record Overwrite(UUID killer, ResourceLocation reason, SRERole role, String line) {}
    private final Map<UUID, Overwrite> overwrites = new HashMap<>();
    private long nextPierceLine;

    public static void captureGenocideOverwriteTag(ServerPlayer victim, ServerPlayer killer, ResourceLocation reason) {
        var level = victim.serverLevel();
        var role = SREGameWorldComponent.KEY.get(level).getRole(victim);
        String key = null;
        try {
            if (role == ModRoles.WANGHUN) key = "wanghun_overwrite";
            else if (role == ModRoles.ROULETTE_DEVIL) key = "devil";
            else if (role == ModRoles.MUNAIYI_DESERT) key = "mummy";
            else if (MieRole.immune(victim, reason)) key = "reality";
            else if (!CharaSoulEchoes.suppressPierceLine(victim) && protectedFromHit(victim, killer, role, reason)) key = "pierce";
        } catch (RuntimeException | LinkageError error) {
            SRE.LOGGER.warn("Chara protection snapshot {}", victim.getUUID(), error);
        }
        round(level).overwrites.put(victim.getUUID(), new Overwrite(killer.getUUID(), reason, role, key));
    }

    private static boolean protectedFromHit(ServerPlayer victim, ServerPlayer owner, SRERole role, ResourceLocation reason) {
        var game = SREGameWorldComponent.KEY.get(victim.level());
        int psycho = SREPlayerPsychoComponent.KEY.get(victim).getPsychoTicks();
        if (victim.hasEffect(ModEffects.INVINCIBLE) || NightwatchmanRole.sheltered(victim) || MageRole.isPolymorphed(victim)
                || WorldModifierComponent.KEY.get(victim.level()).isModifier(victim.getUUID(), TraitorAndModifiers.LAST_GASP)
                || ModComponents.PUPPETEER.get(victim).isControllingPuppet
                || role == ModRoles.NOSTALGIST && ModComponents.NOSTALGIST.get(victim).isActiveBackWorld()
                || role == ModRoles.BETTER_KILLER_GHOST && ModComponents.BETTER_KILLER_GHOST.get(victim).isInShadowMode
                || role == ModRoles.RAVEN && ModComponents.RAVEN.get(victim).isHunting()
                || role == ModRoles.YANDERE && ModComponents.YANDERE.get(victim).isCrying()
                || role == ModRoles.HUANMOZHE && (ModComponents.HUANMOZHE.get(victim).isInvincible()
                        || !ModComponents.HUANMOZHE.get(victim).revivalUsed)
                || role == ModRoles.JESTER && psycho > 880
                || role == ModRoles.JIALE_KILLER && psycho > 0 && RoleData.test(JiaLeKillerRoleData.class, victim, data -> data.jesterDeathPending)
                || role == ModRoles.MA_CHEN_XU && RoleData.test(MaChenXuRoleData.class, victim, data -> data.protectsFromDeath() || data.canEscapeDeath())
                || role == ModRoles.AMON && RoleData.test(AmonRoleData.class, victim, AmonRoleData::canEscapeDeath)
                || role == ModRoles.INSANE_KILLER && game.isSkillAvailable && ModComponents.INSANE_KILLER.get(victim).getDeathState() == 0
                || role == ModRoles.DIO && RoleData.test(DIORoleData.class, victim, data -> !data.isFinalCarnivalActive && data.hasFinalCarnival())
                || role == ModRoles.DELAYER && RoleData.test(DelayerRoleData.class, victim, DelayerRoleData::isAnchored)
                || role == ModRoles.GAMBLER && game.isSkillAvailable && !GamblerPlayerComponent.KEY.get(victim).usedAbility
                || role == ModRoles.FIGHTER && ModComponents.FIGHTER.get(victim).isInvulnerable
                || role == ModRoles.IMITATOR && ModComponents.IMITATOR.get(victim).isImitatorInvulnerable()
                || role == ModRoles.THE_FOOL && owner.getUUID().equals(FoolPlayerComponent.KEY.get(victim).protectionSource)) return true;
        var stalker = ModComponents.STALKER.get(victim);
        if (stalker.isActiveStalker() && stalker.phase == 1 && !stalker.immunityUsed) return true;
        var ninja = ModComponents.NINJA.get(victim);
        if (ninja.hasShield && !ninja.shieldUsed) return true;
        if (role == ModRoles.SKINCRAWLER) {
            var skin = ModComponents.SKINCRAWLER.get(victim);
            if (skin.stolenSkin != null && !skin.stolenSkin.equals(victim.getUUID()) && skin.blockCharges > 0
                    && (GameConstants.DeathReasons.KNIFE.equals(reason) || reason.getPath().endsWith("_shot"))) return true;
        }
        if (RiotShieldHandler.isBlockingWithRiotShield(victim) && RiotShieldHandler.isBlockableDeathReason(reason)) {
            var facing = victim.getLookAngle().multiply(1, 0, 1).normalize();
            var strike = owner.position().subtract(victim.position()).multiply(1, 0, 1).normalize();
            if (facing.dot(strike) >= .5) return true;
        }
        var contract = MCItemsUtils.getFirstMatchedItem(victim, ModItems.LIFE_AND_DEATH_SHAPE);
        for (ServerPlayer other : victim.serverLevel().players()) {
            if (other == victim || !GameUtils.isPlayerAliveAndSurvival(other)) continue;
            if (game.isRole(other, ModRoles.FORTUNETELLER) && FortunetellerPlayerComponent.KEY.get(other).hasProtected(victim)) return true;
            if (contract != null && game.isRole(other, ModRoles.SUPERSTAR)
                    && other.getScoreboardName().equals(contract.getOrDefault(SREDataComponentTypes.OWNER, ""))) return true;
            if (role == ModRoles.MEATBALL && other != owner && game.isInnocent(other)
                    && Math.abs(other.getY() - victim.getY()) <= 3 && other.position().subtract(victim.position()).horizontalDistanceSqr() <= 16) {
                for (var pos : BlockPos.betweenClosed(victim.blockPosition().offset(-2, -2, -2), victim.blockPosition().offset(2, 2, 2))) {
                    if (victim.position().distanceToSqr(Vec3.atCenterOf(pos)) <= 2.25
                            && victim.level().getBlockState(pos).getBlock() instanceof SmallDoorBlock) return false;
                }
                return true;
            }
        }
        return false;
    }

    private void finishOverwrite(ServerPlayer victim, Player killer, ResourceLocation reason) {
        var hit = overwrites.remove(victim.getUUID());
        if (hit == null || !(killer instanceof ServerPlayer owner) || !owner.getUUID().equals(hit.killer)
                || !hit.reason.equals(reason)) return;
        var level = victim.serverLevel();
        SRERole role = hit.role;
        if (role == ModRoles.WANGHUN) {
            var source = WanghunRole.data(victim);
            if (source != null && source.phase != WanghunRules.Phase.FINISHED) source.finish(false, false);
        }
        TarotAssemblyManager.clearTrackedTarget(level, victim.getUUID());
        if (role instanceof RouletteDevilRole devil) devil.onRemove(victim);
        if (role == ModRoles.MUNAIYI_DESERT) ModComponents.MUNAIYI_DESERT.get(victim).clear();
        if (role == ModRoles.BETTER_KILLER_GHOST) ModComponents.BETTER_KILLER_GHOST.get(victim).exitShadowModeForced();
        if (role == ModRoles.NOSTALGIST) ModComponents.NOSTALGIST.get(victim).clear();
        if (role == ModRoles.RAVEN && ModComponents.RAVEN.get(victim).isHunting()) ModComponents.RAVEN.get(victim).endHunt(false);
        if (role == ModRoles.AMON) RoleData.ifPresent(AmonRoleData.class, victim, AmonRoleData::endFinaleOnDeath);
        if (role == ModRoles.DELAYER) RoleData.ifPresent(DelayerRoleData.class, victim, DelayerRoleData::clear);
        if (role == ModRoles.THE_FOOL) FoolPlayerComponent.KEY.get(victim).clearProtection();
        if (role == ModRoles.HUANMOZHE) {
            var illusion = ModComponents.HUANMOZHE.get(victim);
            illusion.invincibleTimer = 0;
            illusion.sync();
        }
        if (role == ModRoles.NINJA) ModComponents.NINJA.get(victim).clear();
        if (role == ModRoles.FIGHTER) ModComponents.FIGHTER.get(victim).clear();
        if (role == ModRoles.IMITATOR) {
            var imitator = ModComponents.IMITATOR.get(victim);
            imitator.imitBoxerInvulnTicks = 0;
            imitator.sync();
        }
        if (role == ModRoles.YANDERE && ModComponents.YANDERE.get(victim).isCrying()) {
            ModComponents.YANDERE.get(victim).clear();
            victim.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        }
        if (role == ModRoles.JIALE_KILLER || role == ModRoles.JESTER) {
            var psycho = SREPlayerPsychoComponent.KEY.get(victim);
            if (psycho.getPsychoTicks() > 0) psycho.stopPsychoAndSync();
        }
        var puppet = ModComponents.PUPPETEER.get(victim);
        if (puppet.isControllingPuppet) puppet.stopPossessionOnDeath();
        if (MageRole.isPolymorphed(victim) || NightwatchmanRole.sheltered(victim) || role == ModRoles.YANDERE) {
            victim.removeEffect(ModEffects.USED_BANED);
            victim.removeEffect(ModEffects.SKILL_BANED);
            victim.removeEffect(ModEffects.MOVE_BANED);
        }
        NightwatchmanRole.removeShelter(victim);
        MageRole.endPolymorph(victim);
        victim.removeEffect(ModEffects.INVINCIBLE);
        victim.setInvulnerable(false);
        CharaRole.each(level, player -> {
            if (!SREGameWorldComponent.KEY.get(level).isRole(player, ModRoles.FORTUNETELLER)) return;
            var fortune = FortunetellerPlayerComponent.KEY.get(player);
            if (fortune.protectedPlayers.removeIf(info -> victim.getUUID().equals(info.player))) fortune.sync();
        });
        if (hit.line == null) return;
        CharaReplay.cross(hit.line, owner, victim);
        line(victim, hit.line + "_other");
        if (hit.line.equals("pierce")) {
            if (level.getGameTime() < nextPierceLine) return;
            nextPierceLine = level.getGameTime() + 200;
        }
        line(owner, hit.line);
    }

    private record VoodooBinding(UUID voodoo, UUID chara) {}

    public static void onVoodooBound(ServerPlayer voodoo, Player target) {
        if (!(target instanceof ServerPlayer chara) || voodoo == chara || !isChara(chara)) return;
        var data = CharaRole.data(chara);
        if (data == null || data.level < 7 || !GameUtils.isPlayerAliveAndSurvival(chara)) return;
        var binding = new VoodooBinding(voodoo.getUUID(), chara.getUUID());
        if (!round(chara.serverLevel()).voodooBoundWarned.add(binding)) return;
        data.later(60, () -> {
            if (!chara.hasDisconnected() && GameUtils.isPlayerAliveAndSurvival(chara) && CharaRole.data(chara) == data)
                CharaPackets.say(chara, "cross.voodoo_bound_warn");
        });
    }

    /** 返回真时目标已扛住诅咒，跳过巫毒师的强制击杀。 */
    public static boolean handleVoodooTrigger(ServerPlayer voodoo, ServerPlayer target) {
        if (isLv19Chara(target)) {
            var data = CharaRole.data(target);
            if (data != null) applySkillDamage(target, data, Math.max(1, Math.round(data.maxHp * .35F)));
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, false, false, true));
            CharaRole.sound(voodoo, CharaSounds.HEART_CRACK);
            CharaRole.sound(target, CharaSounds.HEART_CRACK);
            CharaPackets.play(voodoo, CharaPackets.Scene.REFUSE_LITE);
            CharaPackets.play(target, CharaPackets.Scene.REFUSE_LITE);
            CharaPackets.say(voodoo, "cross.voodoo_lv19");
            CharaPackets.say(target, "cross.voodoo_lv19_chara");
            CharaReplay.voodooRefused(voodoo, target);
            return true;
        }
        if (!isChara(target)) {
            if (CharaArchiveSavedData.get(target.serverLevel()).isSoulless(target.getUUID())) {
                CharaPackets.say(voodoo, "cross.voodoo_soulless");
                CharaPackets.say(target, "cross.voodoo_soulless_victim");
            }
            return false;
        }
        var data = CharaRole.data(target);
        if (data == null) return false;
        if (data.level <= 1) {
            if (!CharaSave.tryVoodooRefuse(target, voodoo)) return false;
            CharaRole.sound(voodoo, CharaSounds.HEART_CRACK);
            CharaPackets.say(voodoo, "cross.voodoo_frisk_refuse");
            CharaReplay.voodooRefused(voodoo, target);
            return true;
        }
        int damage = data.maxHp * 99 / 100;
        if (data.hp <= damage) {
            CharaPackets.say(voodoo, "cross.voodoo_kill");
            CharaPackets.say(target, "cross.voodoo_kill_chara");
            return false;
        }
        applySkillDamage(target, data, damage);
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0, false, false, true));
        CharaRole.sound(voodoo, CharaSounds.HEART_CRACK);
        CharaRole.sound(target, CharaSounds.HEART_CRACK);
        CharaPackets.play(target, CharaPackets.Scene.REFUSE_LITE);
        CharaPackets.say(voodoo, "cross.voodoo_damage");
        CharaPackets.say(target, "cross.voodoo_damage_chara");
        CharaReplay.voodooSurvived(voodoo, target);
        return true;
    }

    static void applySkillDamage(ServerPlayer target, CharaRoleData data, int damage) {
        data.hp = Math.max(1, data.hp - damage);
        data.safeUntil = target.level().getGameTime() + 25;
        data.publish();
    }

    private static final class Backlash {
        final UUID chara;
        final String from, to;
        int ticks = DURATION;

        Backlash(ServerPlayer writer, ServerPlayer target) {
            chara = target.getUUID();
            from = target.getScoreboardName();
            to = writer.getScoreboardName();
        }
    }

    public static void handleConspiracyHitChara(ServerPlayer conspirator, ServerPlayer target, boolean isJiaLe) {
        conspirator.getCooldowns().addCooldown(ModItems.CONSPIRACY_PAGE, 160);
        ConfigWorldComponent.onPlayerUsedSkill(conspirator);
        var current = round(target.serverLevel());
        var data = CharaRole.data(target);
        if (isLv19Chara(target)) {
            CharaRole.sound(conspirator, CharaSounds.CUT_BUTTON);
            CharaPackets.play(conspirator, CharaPackets.Scene.REFUSE_LITE);
            CharaPackets.say(conspirator, "cross.conspirator_lv19");
            CharaPackets.say(target, "cross.conspirator_lv19_target");
            if (current.refusedAt19.add(target.getUUID())) CharaReplay.conspiracyRefused(conspirator, target);
        } else if (data == null || data.level <= 1) {
            CharaPackets.say(conspirator, "cross.conspirator_lv1");
            CharaRole.sound(conspirator, CharaSounds.GLITCH_NOISE);
            CharaPackets.say(target, "cross.conspirator_lv1_target");
        } else if (!current.conspiracyFirstUsed.add(conspirator.getUUID())) {
            CharaRole.sound(conspirator, CharaSounds.CUT_BUTTON);
            CharaPackets.say(conspirator, "cross.conspirator_repeat");
        } else {
            if (!isJiaLe) SREPlayerShopComponent.KEY.get(conspirator).addToBalance(100, MoneyFlow.IncomeType.SKILL);
            var pending = new Backlash(conspirator, target);
            current.backlash.put(conspirator.getUUID(), pending);
            syncBacklash(conspirator, pending);
            CharaRole.sound(conspirator, CharaSounds.CUT_BUTTON);
            CharaRole.sound(conspirator, CharaSounds.GLITCH_NOISE);
            CharaPackets.say(conspirator, "cross.conspirator_reverse");
            CharaPackets.say(target, "cross.conspirator_reverse_chara", pending.to);
            CharaPackets.mark(target, conspirator, 120, RED);
            CharaReplay.conspiracyRefused(conspirator, target);
        }
    }

    private static void syncBacklash(ServerPlayer writer, Backlash pending) {
        if (writer.hasDisconnected()) return;
        var tag = new CompoundTag();
        tag.putInt("conspiracyBacklashTicks", pending == null ? 0 : pending.ticks);
        if (pending != null) {
            tag.putInt("conspiracyBacklashTotal", DURATION);
            tag.putString("conspiracyFrom", pending.from);
            tag.putString("conspiracyTo", pending.to);
        }
        ServerPlayNetworking.send(writer, new CharaPackets.State(tag));
    }

    static void onCharaDamagedBy(ServerPlayer chara, Player killer) {
        if (!(killer instanceof ServerPlayer writer)) return;
        var current = ROUNDS.get(chara.serverLevel());
        if (current == null) return;
        var pending = current.backlash.get(writer.getUUID());
        if (pending == null || !pending.chara.equals(chara.getUUID())) return;
        current.backlash.remove(writer.getUUID());
        syncBacklash(writer, null);
        CharaPackets.say(writer, "cross.conspirator_break");
        CharaPackets.say(chara, "cross.conspirator_break_chara");
    }

    private void tick(ServerLevel level) {
        tickJustice(level);
        CharaSoulEchoes.tick(level);
        overwrites.clear();
        if (level.getGameTime() % 4 == 0) scanSight(level);
        if (backlash.isEmpty()) return;
        backlash.entrySet().removeIf(entry -> {
            var pending = entry.getValue();
            try {
                var writer = level.getServer().getPlayerList().getPlayer(entry.getKey());
                var chara = level.getServer().getPlayerList().getPlayer(pending.chara);
                if (writer == null || writer.hasDisconnected()) return true;
                if (chara == null || chara.hasDisconnected() || !GameUtils.isPlayerAliveAndSurvival(writer)
                        || !GameUtils.isPlayerAliveAndSurvival(chara) || !isChara(chara)) {
                    syncBacklash(writer, null);
                    return true;
                }
                if (--pending.ticks > 0) {
                    if (pending.ticks % 20 == 0) syncBacklash(writer, pending);
                    return false;
                }
                syncBacklash(writer, null);
                punish(writer, chara);
            } catch (RuntimeException | LinkageError error) {
                SRE.LOGGER.warn("Chara backlash {}", entry.getKey(), error);
            }
            return true;
        });
    }

    private static void punish(ServerPlayer writer, ServerPlayer chara) {
        SREArmorPlayerComponent.KEY.get(writer).clear();
        SREWeakArmorPlayerComponent.KEY.get(writer).clear();
        var wizard = RoleData.getNullable(WizardRoleData.class, writer);
        if (wizard != null && wizard.potionShieldTicks > 0) {
            wizard.potionShieldTicks = 0;
            wizard.sync();
        }
        var psycho = SREPlayerPsychoComponent.KEY.get(writer);
        if (psycho.getArmour() > 0) psycho.setArmour(0);
        writer.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 120, 0));
        writer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 1));
        CharaPackets.mark(chara, writer, 200, RED);
        CharaRole.sound(writer, CharaSounds.HEART_CRACK);
        CharaPackets.play(writer, CharaPackets.Scene.REFUSE_LITE);
        CharaPackets.say(writer, "cross.conspirator_backlash_hit");
        CharaPackets.say(chara, "cross.conspirator_backlash_chara", writer.getScoreboardName());
    }

    public static void onConspiracyWrongOnChara(ServerPlayer writer, Player target, boolean diedFromBackfire) {
        if (diedFromBackfire) {
            CharaPackets.say(writer, "cross.conspirator_wrong_die");
            CharaReplay.conspiracyWrongDie(writer);
        } else if (target instanceof ServerPlayer chara && CharaRole.fallen(chara)) {
            chara.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, .14F, 1F);
            CharaPackets.say(chara, "cross.conspirator_wrong_chara");
        }
    }

    public static void onConspiracyMisguessedChara(ServerPlayer writer) {
        CharaPackets.say(writer, "cross.conspirator_misguess_chara");
    }

    private static boolean allowControl(Player player, Player target) {
        if (!(player instanceof ServerPlayer controller) || !(target instanceof ServerPlayer chara)
                || !isLv19Chara(chara)) return true;
        controller.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0));
        var ability = SREAbilityPlayerComponent.KEY.get(controller);
        int cooldown = GameConstants.getInTicks(0, NoellesRolesConfig.HANDLER.instance().manipulatorCooldown);
        ability.setSkillCooldown(SRE.id("manipulator_toggle_gaze"), Math.max(20, cooldown / 2));
        ability.sync();
        CharaRole.sound(controller, CharaSounds.HEART_CRACK);
        CharaPackets.play(controller, CharaPackets.Scene.REFUSE_LITE);
        CharaPackets.say(controller, "cross.manipulator_lv19_block");
        CharaPackets.say(chara, "cross.manipulator_lv19_chara");
        CharaReplay.manipulatorBlocked(controller, chara);
        return false;
    }

    public static int controlDuration(ServerPlayer controller, Player target, int duration) {
        if (!(target instanceof ServerPlayer chara)) return duration;
        if (CharaRole.human(chara)) CharaPackets.say(chara, "cross.manipulator_frisk");
        if (!CharaRole.fallen(chara)) return duration;
        round(chara.serverLevel()).controls.put(controller.getUUID(), chara.getUUID());
        syncControl(controller, true);
        return Math.max(20, duration / 2);
    }

    static boolean controlled(ServerPlayer player) {
        return InControlCCA.KEY.get(player).isControlling;
    }

    private static void syncControl(ServerPlayer controller, boolean active) {
        if (controller.hasDisconnected()) return;
        var tag = new CompoundTag();
        tag.putBoolean("manipulatorCharaActive", active);
        ServerPlayNetworking.send(controller, new CharaPackets.State(tag));
    }

    public static void stopControl(ServerLevel level, UUID controllerId, UUID hostId) {
        var current = ROUNDS.get(level);
        if (current == null || !current.controls.remove(controllerId, hostId)) return;
        var players = level.getServer().getPlayerList();
        CharaPackets.react(players.getPlayer(hostId), "cross.manipulator_end_chara");
        var controller = players.getPlayer(controllerId);
        if (controller != null) {
            syncControl(controller, false);
            CharaPackets.react(controller, "cross.manipulator_end_ctrl");
        }
    }

    public static void onRecorderGuessedChara(ServerPlayer recorder, Player target, boolean won) {
        if (!(target instanceof ServerPlayer chara) || !isChara(chara)) return;
        var data = CharaRole.data(chara);
        if (data != null && data.level >= 7) {
            CharaPackets.say(recorder, "cross.recorder_hit");
            CharaPackets.say(chara, "cross.recorder_hit_chara");
        }
        if (won) CharaReplay.recorderMeta("win");
    }

    public static void onRecorderMistake(Player target, ResourceLocation guess) {
        if (ModRoles.CHARA.identifier().equals(guess) || target != null && isChara(target)) CharaReplay.recorderMeta("die");
    }

    public static void warnSeed(Player host) {
        if (host instanceof ServerPlayer chara && CharaRole.fallen(chara)) CharaPackets.say(chara, "cross.amon_seed_warn");
    }

    public static boolean rejectParasite(ServerPlayer amon, ServerPlayer host, Set<UUID> maturedHosts) {
        if (!isLv19Chara(host)) return false;
        maturedHosts.remove(host.getUUID());
        CharaRole.sound(amon, CharaSounds.HEART_CRACK);
        CharaPackets.say(amon, "cross.amon_lv19_full");
        CharaPackets.say(host, "cross.amon_lv19_chara");
        return true;
    }

    public static void onUsurp(ServerPlayer amon, ServerPlayer host) {
        if (isChara(host) && GameUtils.isPlayerEliminated(host)) CharaPackets.say(amon, "cross.amon_usurped_chara");
    }

    public static void onPsychologistHealed(Player healer, Player target) {
        if (!(healer instanceof ServerPlayer psychologist) || !(target instanceof ServerPlayer patient)) return;
        if (CharaRole.human(patient)) CharaPackets.say(patient, "cross.psychologist_frisk");
        else if (CharaRole.fallen(patient)) {
            CharaPackets.say(psychologist, "cross.psychologist_chara");
            CharaPackets.say(patient, "cross.psychologist_chara_target");
        } else if (!isChara(patient) && CharaArchiveSavedData.get(patient.serverLevel()).isSoulless(patient.getUUID())) {
            CharaPackets.say(psychologist, "cross.psychologist_soulless");
        }
    }

    public static boolean stealChocolate(ServerPlayer thief, ServerPlayer target) {
        var inventory = target.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (!stack.is(ModItems.CHOCOLATE)) continue;
            if (!RoleUtils.insertStackInFreeSlot(thief, stack.copyWithCount(1))) {
                thief.displayClientMessage(Component.translatable("message.noellesroles.thief.inventory_full").withColor(0xFF5555), true);
                return true;
            }
            var itemName = stack.getDisplayName();
            inventory.removeItem(slot, 1);
            var component = ThiefPlayerComponent.KEY.get(thief);
            component.cooldown = ThiefPlayerComponent.ABILITY_COOLDOWN;
            component.sync();
            CharaPackets.say(thief, "cross.thief_chocolate_thief");
            CharaPackets.say(target, "cross.thief_chocolate");
            CharaPackets.mark(target, thief, 80, RED);
            SRE.REPLAY_MANAGER.recordCustomEvent(Component.translatable("replay.event.thief.steal_item",
                    GameReplayUtils.getReplayPlayerDisplayText(thief, true),
                    GameReplayUtils.getReplayPlayerDisplayText(target, true), itemName));
            return true;
        }
        return false;
    }

    public static void onThiefTouchedKnife(ServerPlayer thief, ServerPlayer target) {
        var component = ThiefPlayerComponent.KEY.get(thief);
        component.cooldown = 100;
        component.sync();
        CharaRole.sound(thief, CharaSounds.HEART_CRACK);
        thief.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 0));
        CharaPackets.say(thief, "cross.thief_knife_cut");
        CharaPackets.say(target, "cross.thief_knife_chara");
    }

    public static void onDetectiveFoundCharaClue(ServerPlayer detective) {
        detective.playNotifySound(CharaSounds.ENCOUNTER, SoundSource.PLAYERS, .3F, 1F);
        CharaPackets.say(detective, "cross.detective_clue_chara");
    }

    public static boolean wasFallenOrHijacked(ServerLevel level, UUID id) {
        return CharaMeta.wasFallen(level, id) || CharaArchiveSavedData.get(level).isSoulless(id);
    }

    public static boolean scanCorpse(ServerPlayer player, PlayerBodyEntity body, String name) {
        UUID id = body.getPlayerUuid();
        if (CharaMeta.isSettlementFrisk(player.serverLevel(), id)) {
            SRENetworkMessageUtils.sendSubtitle(player, Component.translatable("message.noellesroles.identity_scanner.result_target", Component.literal(name)));
            SRENetworkMessageUtils.sendTitle(player, CharaReplay.goldPixel("hud.noellesroles.chara.scanner_frisk"));
        } else if (wasFallenOrHijacked(player.serverLevel(), id)) {
            CharaRole.sound(player, CharaSounds.GLITCH_NOISE);
            SRENetworkMessageUtils.sendSubtitle(player, CharaReplay.crimsonPixel("message.noellesroles.chara.cross.scanner_overwritten", false));
            SRENetworkMessageUtils.sendTitle(player, CharaReplay.crimsonText(Component.literal("Chara")));
        } else return false;
        return true;
    }

    public static void onCorpseCopyRejected(ServerPlayer player, PlayerBodyEntity body, boolean isThousandFaces) {
        player.playNotifySound(CharaSounds.GLITCH_NOISE, SoundSource.PLAYERS, .22F, isThousandFaces ? .9F : 1F);
        CharaPackets.say(player, CharaMeta.isSettlementFrisk(player.serverLevel(), body.getPlayerUuid())
                ? "cross.corpse_copy_frisk" : "cross.corpse_copy_chara");
    }

    public static void onRevive(ServerPlayer necromancer, ServerPlayer revived, ResourceLocation previousRole) {
        if (!ModRoles.CHARA.identifier().equals(previousRole) || !wasFallenOrHijacked(revived.serverLevel(), revived.getUUID())) return;
        CharaPackets.say(necromancer, "cross.necromancer_revive");
        CharaPackets.say(revived, "cross.necromancer_revive_chara");
    }

    public static void onFortunetellerSave(Player target) {
        if (target instanceof ServerPlayer chara && isChara(chara)) CharaPackets.say(chara, "cross.fortuneteller_save");
    }

    public static void onSwallowed(Player target) {
        if (target instanceof ServerPlayer chara) {
            var data = CharaRole.data(chara);
            if (data != null) data.restraint.update(chara, data, chara.level().getGameTime());
        }
    }

    public static void onRouletteDuel(ServerPlayer demon, ServerPlayer opponent) {
        if (isChara(demon)) CharaPackets.say(demon, "cross.roulette_duel");
        if (isChara(opponent)) CharaPackets.say(opponent, "cross.roulette_duel");
    }
}
