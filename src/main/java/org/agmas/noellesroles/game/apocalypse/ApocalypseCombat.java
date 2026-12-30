package org.agmas.noellesroles.game.apocalypse;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaCrossRole;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.block_entity.PlateTrayBlockEntity;
import io.wifi.starrailexpress.content.block_entity.TrimmedBedBlockEntity;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload;
import io.wifi.starrailexpress.rules.ArmorRules;
import io.wifi.starrailexpress.util.ParticleFx;
import io.wifi.starrailexpress.util.PlayerStaminaGetter;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager.Knight;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager.Progress;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager.Round;
import org.agmas.noellesroles.game.apocalypse.ApocalypseSyncPayload.Line;
import org.agmas.noellesroles.game.apocalypse.ApocalypseSyncPayload.LineState;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.XiaoNaoHandler;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.ReplayEventLog;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import static org.agmas.noellesroles.game.apocalypse.ApocalypseManager.*;

public final class ApocalypseCombat {
    private static final ResourceLocation STRIFE = Noellesroles.id("strife_greatsword");
    private static final ResourceLocation SCYTHE = Noellesroles.id("pale_scythe");
    private static final ResourceLocation KNIGHT_SPEED = Noellesroles.id("apocalypse_knight_speed");
    private static final ResourceLocation PALE_RESISTANCE = Noellesroles.id("apocalypse_pale_knockback_resistance");
    private static final ResourceLocation JUDGE_RESISTANCE = Noellesroles.id("apocalypse_judge_knockback_resistance");
    private static final ResourceLocation JUDGE_DOMINANCE = Noellesroles.id("apocalypse_judge_dominance_speed");
    private static final ResourceLocation SOULFIRE = Noellesroles.id("pale_soulfire");
    private static final TagKey<net.minecraft.world.item.Item> KNIVES =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/knife"));

    private static final class Mark {
        final UUID owner;
        int time;

        Mark(UUID owner, int time) {
            this.owner = owner;
            this.time = time;
        }
    }

    private static final class Mist {
        final UUID owner;
        final Vec3 position;
        final Map<UUID, Integer> exposures = new HashMap<>();
        int time;

        Mist(UUID owner, Vec3 position, int time) {
            this.owner = owner;
            this.position = position;
            this.time = time;
        }
    }

    private final Map<UUID, Mark> marks = new HashMap<>();
    private final List<Mist> mists = new ArrayList<>();

    static void register() {
        ArmorRules.canStickArmor.add(info -> SCYTHE.equals(info.deathReason()));
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player instanceof ServerPlayer serverPlayer) || hand != InteractionHand.MAIN_HAND
                    || !alive(serverPlayer)) return InteractionResult.PASS;
            ServerLevel level = serverPlayer.serverLevel();
            if (!running(level) || combatPaused(level)) return InteractionResult.PASS;
            Round round = round(level);
            Mark mark = round.combat.marks.get(player.getUUID());
            var entity = world.getBlockEntity(hit.getBlockPos());
            if (mark != null) {
                if (entity instanceof PlateTrayBlockEntity tray && tray.getPoisoner() == null) {
                    tray.setPoisoner(mark.owner.toString());
                } else if (entity instanceof TrimmedBedBlockEntity bed && !bed.hasScorpion()) {
                    bed.setHasScorpion(true, mark.owner);
                }
            }
            return InteractionResult.PASS;
        });
    }

    void tick(ServerLevel level, Round round, List<ServerPlayer> alive) {
        activeHooks.values().removeIf(Hook::tick);
        List<UUID> expired = new ArrayList<>();
        marks.forEach((id, mark) -> {
            if (level.getPlayerByUUID(id) != null && --mark.time <= 0) expired.add(id);
        });
        for (UUID id : expired) {
            Mark mark = marks.remove(id);
            ServerPlayer target = findPlayer(level, id);
            if (mark == null || !alive(target)) continue;
            Vec3 position = target.position();
            ParticleFx.sendCustom(level, Noellesroles.id("apocalypse_marked"), position, 0, target.getId());
            GameUtils.killPlayer(target, true, level.getPlayerByUUID(mark.owner), GameConstants.DeathReasons.POISON);
            if (!alive(target)) {
                Mist mist = new Mist(mark.owner, position, ticks(config().whiteMistSeconds));
                mists.add(mist);
                showMist(level, mist);
                ParticleFx.sendCustom(level, Noellesroles.id("apocalypse_pulse"), position, 16, (float) config().whiteMistRadius);
                playAt(level, position, SoundEvents.WITHER_SHOOT, 1.0F, 0.75F);
                playAt(level, position, SoundEvents.BREWING_STAND_BREW, 1.1F, 0.65F);
            }
        }
        if (round.ticks % 60 == 0) {
            marks.keySet().forEach(id -> {
                ServerPlayer target = findPlayer(level, id);
                if (alive(target)) showMarked(target, 75);
            });
        }
        double radius = config().whiteMistRadius;
        int exposureTicks = Math.max(1, (int) Math.round(config().whiteMistExposureSeconds * 20.0));
        for (Iterator<Mist> iterator = mists.iterator(); iterator.hasNext();) {
            Mist mist = iterator.next();
            if (--mist.time <= 0) {
                iterator.remove();
                showMist(level, mist, 0);
                continue;
            }
            if (round.ticks % 40 == 0) showMist(level, mist);
            for (ServerPlayer player : alive) {
                if (player.getUUID().equals(mist.owner) || marks.containsKey(player.getUUID())
                        || player.distanceToSqr(mist.position) > radius * radius) continue;
                int duration = mist.exposures.merge(player.getUUID(), 1, Integer::sum);
                if (duration >= exposureTicks) {
                    mist.exposures.remove(player.getUUID());
                    if (mark(player, mist.owner)) {
                        ReplayEventLog.recordPlayers("replay.event.apocalypse.white_mist_mark", player);
                    }
                }
            }
        }
        if (round.ticks % 10 == 0 && !paused(level)) applyHunger(alive);
    }

    private static void applyHunger(List<ServerPlayer> players) {
        double radius = config().blackAuraRadius;
        List<ServerPlayer> sources = players.stream()
                .filter(p -> RoleUtils.getPlayerRole(p) == ModRoles.BLACK_KNIGHT).toList();
        for (ServerPlayer player : players) {
            if (RoleUtils.getPlayerRole(player) == ModRoles.BLACK_KNIGHT) continue;
            if (sources.stream().anyMatch(source -> source.distanceToSqr(player) <= radius * radius)) {
                SREPlayerMoodComponent.KEY.get(player).addMood(-config().blackAuraMoodLossPerSecond / 2);
                player.addEffect(new MobEffectInstance(ModEffects.APOCALYPSE_HUNGER, 15, 0, false, false, false));
            } else {
                player.removeEffect(ModEffects.APOCALYPSE_HUNGER);
            }
        }
    }

    public static float staminaRecovery(LivingEntity entity) {
        return entity.hasEffect(ModEffects.APOCALYPSE_HUNGER)
                ? config().blackAuraStaminaRecovery : 1.0F;
    }

    private static CustomParticleS2CPayload.Entry auraEffect(ServerPlayer player, Knight knight) {
        return CustomParticleS2CPayload.Entry.at(Noellesroles.id("apocalypse_aura"), player.getX(), player.getY(),
                player.getZ(), 90, player.getId(), knight.ordinal(), (float) config().blackAuraRadius);
    }

    static void showAwakening(ServerPlayer player, Knight knight) {
        var pos = player.position();
        if (knight.ordinal() >= 4) {
            DualityCombat.fx(player, "awaken", pos, 65, player.getId(), knight.ordinal(), player.getYRot());
            return;
        }
        var reveal = CustomParticleS2CPayload.Entry.at(Noellesroles.id("apocalypse_awakening"),
                pos.x, pos.y, pos.z, 65, knight.ordinal());
        ParticleFx.sendCustomBatch(player.serverLevel(), pos, List.of(reveal, auraEffect(player, knight)));
    }

    private static void aura(ServerPlayer player, Knight knight) {
        ParticleFx.sendCustomBatch(player.serverLevel(), player.position(), List.of(auraEffect(player, knight)));
    }

    private static void showMist(ServerLevel level, Mist mist) {
        showMist(level, mist, Math.min(45, mist.time));
    }

    private static void showMist(ServerLevel level, Mist mist, int duration) {
        ParticleFx.sendCustom(level, Noellesroles.id("apocalypse_mist"), mist.position,
                duration, (float) config().whiteMistRadius);
    }

    private static void showMarked(ServerPlayer target, int durationTicks) {
        ParticleFx.sendCustom(target.serverLevel(), Noellesroles.id("apocalypse_marked"),
                target.position(), durationTicks, target.getId());
    }

    private static void showBounty(ServerPlayer target, int durationTicks) {
        ParticleFx.sendCustom(target.serverLevel(), Noellesroles.id("apocalypse_bounty"),
                target.position(), durationTicks, target.getId());
    }

    private static void playAt(ServerLevel level, Vec3 pos, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    void tickKnight(ServerPlayer player, Knight knight, Progress p, Round round) {
        applyKnightSpeed(player, round);
        if (round.ticks % 75 == 0) aura(player, knight);
        switch (knight) {
            case BLACK -> tickDigestion(player, p);
            case RED -> {
                if (p.bounty != null) {
                    ServerPlayer bountyTarget = findPlayer(player.serverLevel(), p.bounty);
                    if (--p.bountyTime <= 0 || !alive(bountyTarget)) {
                        if (bountyTarget != null) showBounty(bountyTarget, 0);
                        p.bounty = null;
                    } else if (round.ticks % 60 == 0) {
                        showBounty(bountyTarget, 75);
                    }
                }
                if (p.bountyExposure > 0) p.bountyExposure--;
            }
            case PALE -> updateSoulfire(player, p, round);
            case WHITE -> {}
        }
    }

    void refreshPaused(ServerLevel level, Round round) {
        for (Mist mist : mists) showMist(level, mist, 45);
        for (ServerPlayer player : level.players()) {
            if (!alive(player)) continue;
            Knight knight = Knight.forRole(RoleUtils.getPlayerRole(player), true);
            if (knight != null) aura(player, knight);
            Progress progress = round.progress.get(player.getUUID());
            if (progress != null && progress.trialStarted && !progress.sealed) {
                ParticleFx.sendCustom(level, Noellesroles.id("apocalypse_trial"), player.position(),
                        45, player.getId());
            }
        }
    }

    private void tickDigestion(ServerPlayer player, Progress p) {
        if (PelicanManager.getBelly(player.getUUID()).isEmpty()) {
            p.digest = ticks(config().blackDigestSeconds);
            p.digestWarning = false;
            return;
        }
        if (p.digest > 0) p.digest--;
        if (!p.digestWarning && p.digest <= ticks(config().blackDigestWarningSeconds)) {
            p.digestWarning = true;
            broadcast(player.serverLevel(), message("digestion", player.getDisplayName(), seconds(p.digest)),
                    SoundEvents.WARDEN_HEARTBEAT, 0.55F);
        }
        if (p.digestWarning && p.digest > 0 && p.digest % ticks(config().blackHeartbeatSeconds) == 0) {
            sound(player.serverLevel(), SoundEvents.WARDEN_HEARTBEAT, 0.55F);
        }
        if (p.digest <= 0) {
            p.digest = ticks(config().blackDigestSeconds);
            p.digestWarning = false;
            if (!PelicanManager.digestOldest(player)) return;
            p.digested++;
            if (SREArmorPlayerComponent.KEY.get(player).getTimedArmorCount() < config().blackMaximumTemporaryShields) {
                grantTemporaryShield(player, config().temporaryShieldSeconds);
            }
            player.addEffect(effect(MobEffects.MOVEMENT_SPEED, config().blackDigestSpeedSeconds, 1));
            ParticleFx.sendCustom(player.serverLevel(), Noellesroles.id("apocalypse_digest"), player.position(), 14);
            playAt(player.serverLevel(), player.position(), SoundEvents.WITHER_BREAK_BLOCK, 1.1F, 0.7F);
            sound(player.serverLevel(), SoundEvents.ENDER_DRAGON_GROWL, 0.72F);
        }
    }

    private void updateSoulfire(ServerPlayer player, Progress p, Round round) {
        int souls = Math.min(config().paleMaximumSoulfire, round.bodies.size() + p.harvestedSouls);
        if (p.soulfire == souls) return;
        p.soulfire = souls;
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        speed.removeModifier(SOULFIRE);
        if (souls > 0) speed.addTransientModifier(new AttributeModifier(SOULFIRE,
                souls * config().paleSpeedPerSoul, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    List<Line> status(ServerPlayer player, Knight knight, Progress p, Round round) {
        return switch (knight) {
            case SOUL, JUDGEMENT -> List.of();
            case WHITE -> List.of(line("white.status", LineState.INFO, 0, 0,
                    marks.values().stream().filter(mark -> mark.owner.equals(player.getUUID())).count(),
                    mists.stream().filter(mist -> mist.owner.equals(player.getUUID())).count()));
            case RED -> {
                ServerPlayer target = p.bounty == null ? null : findPlayer(player.serverLevel(), p.bounty);
                yield target == null ? List.of(line("red.status_idle", LineState.INFO, 0, 0))
                        : List.of(line("red.status", LineState.INFO, 0, 0, target.getScoreboardName(), seconds(p.bountyTime)));
            }
            case BLACK -> {
                int held = PelicanManager.getBelly(player.getUUID()).size();
                yield List.of(line("black.status", LineState.INFO, 0, 0, held, p.digested, held == 0 ? 0 : seconds(p.digest)));
            }
            case PALE -> List.of(line("pale.status", LineState.INFO, 0, 0, p.soulfire, p.harvestedSouls, round.bodies.size()));
        };
    }

    static void hit(Knight knight, ServerPlayer attacker, ServerPlayer victim) {
        if (!usable(attacker, knight) || !alive(victim) || attacker == victim) return;
        Progress p = round(attacker.serverLevel()).progress(attacker);
        Item held = attacker.getMainHandItem().getItem();
        if (p.weaponCooldown > 0 || attacker.getCooldowns().isOnCooldown(held)) return;
        var config = config();
        ServerLevel level = attacker.serverLevel();
        Vec3 hitPos = victim.position();
        boolean brokeShield = false;
        if (knight == Knight.RED) {
            int cd = ticks(config.redSwordCooldownSeconds);
            SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(victim);
            if (armor.getArmor() > 0) {
                brokeShield = true;
                armor.removeArmor();
                SRE.REPLAY_MANAGER.breakArmor(victim.getUUID());
                io.wifi.starrailexpress.event.OnShieldBroken.EVENT.invoker().onShieldBroken(victim, attacker);
                playAt(level, hitPos, SoundEvents.SHIELD_BREAK, 1.2F, 0.85F);
                playAt(level, hitPos, SoundEvents.ANVIL_LAND, 0.8F, 1.3F);
            }
            slash(attacker, knight, hitPos, brokeShield);
            boolean survived = brokeShield && armor.getArmor() > 0;
            p.weaponCooldown = survived ? Math.max(1, cd / 2) : cd;
            attacker.getCooldowns().addCooldown(ApocalypseItems.STRIFE_GREATSWORD, p.weaponCooldown);
            if (survived) {
                victim.addEffect(effect(MobEffects.MOVEMENT_SLOWDOWN, 2, 0));
                return;
            }
            playAt(level, hitPos, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.75F);
            playAt(level, hitPos, SoundEvents.PLAYER_ATTACK_CRIT, 1.1F, 0.9F);
            if (!brokeShield) playAt(level, hitPos, SoundEvents.ANVIL_LAND, 0.55F, 1.55F);
        } else {
            int cd = reducedCooldown(config.paleScytheCooldownSeconds, p.soulfire);
            p.weaponCooldown = cd;
            attacker.getCooldowns().addCooldown(ApocalypseItems.PALE_SCYTHE, cd);
            slash(attacker, knight, hitPos, false);
            playAt(level, hitPos, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.65F);
            playAt(level, hitPos, SoundEvents.WITHER_HURT, 1.1F, 0.75F);
            playAt(level, hitPos, SoundEvents.WARDEN_ROAR, 0.6F, 1.45F);
        }
        GameUtils.killPlayer(victim, true, attacker, knight == Knight.RED ? STRIFE : SCYTHE);
        if (knight == Knight.PALE && !alive(victim)) {
            attacker.addEffect(effect(MobEffects.MOVEMENT_SPEED, config.paleKillSpeedSeconds, 1));
            attacker.playNotifySound(SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 0.75F, 1.4F);
        }
    }

    private static void slash(ServerPlayer attacker, Knight knight, Vec3 hit, boolean shieldBroken) {
        Vec3 origin = attacker.position();
        Vec3 offset = hit.subtract(origin);
        ParticleFx.sendCustom(attacker.serverLevel(), Noellesroles.id("apocalypse_slash"), origin, 10,
                attacker.getYRot(), knight.ordinal(), shieldBroken ? 1F : 0F,
                (float) offset.x, (float) offset.y, (float) offset.z);
    }

    static int weaponCooldown(ServerPlayer player, Knight knight) {
        var cooldowns = player.getCooldowns();
        var instance = cooldowns.cooldowns.get(knight == Knight.RED ? ApocalypseItems.STRIFE_GREATSWORD : ApocalypseItems.PALE_SCYTHE);
        return instance == null ? 0 : Math.max(0, instance.endTime - cooldowns.tickCount);
    }

    private static int reducedCooldown(int seconds, int souls) {
        return Math.max(1, (int) Math.round(ticks(seconds) * (1.0 - souls * config().paleCooldownReductionPerSoul)));
    }

    void arrow(ServerPlayer owner, ServerPlayer target) {
        if (!usable(owner, Knight.WHITE) || !alive(target) || target == owner) return;
        if (mark(target, owner.getUUID())) {
            ReplayEventLog.recordPlayers("replay.event.apocalypse.white_mark", owner, target);
        }
        target.addEffect(effect(MobEffects.MOVEMENT_SLOWDOWN, config().whiteKnightSlowSeconds, 0));
        target.addEffect(effect(MobEffects.CONFUSION, 3, 0));
        playAt(owner.serverLevel(), target.position(), SoundEvents.SPLASH_POTION_BREAK, 1.1F, 0.85F);
        target.playNotifySound(SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 0.6F, 1.35F);
    }

    private boolean mark(ServerPlayer target, UUID owner) {
        if (!alive(target) || RoleUtils.getPlayerRole(target) == ModRoles.WHITE_KNIGHT
                || marks.containsKey(target.getUUID())) return false;
        marks.put(target.getUUID(), new Mark(owner, ticks(config().whiteMarkSeconds)));
        showMarked(target, 75);
        target.displayClientMessage(message("marked").withStyle(ChatFormatting.DARK_GREEN), true);
        return true;
    }

    private static void slowCounterKnight(ServerPlayer target) {
        var role = RoleUtils.getPlayerRole(target);
        if (role == ModRoles.RED_KNIGHT || role == ModRoles.BLACK_KNIGHT) {
            target.addEffect(effect(MobEffects.MOVEMENT_SLOWDOWN, config().whiteKnightSlowSeconds, 0));
        }
    }

    boolean pulse(ServerPlayer player) {
        if (!usable(player, Knight.WHITE)) return false;
        Progress progress = round(player.serverLevel()).progress(player);
        ServerLevel level = player.serverLevel();
        List<ServerPlayer> alivePlayers = level.players().stream().filter(ApocalypseManager::alive).toList();
        List<ServerPlayer> carriers = alivePlayers.stream()
                .filter(p -> WhiteKnightRole.poisoned(p) || marks.containsKey(p.getUUID())).toList();
        if (carriers.isEmpty()) {
            player.displayClientMessage(message("no_infected").withStyle(ChatFormatting.GRAY), true);
            player.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.7F, 1.0F);
            return false;
        }
        double radius = config().whitePulseRadius;
        for (ServerPlayer target : alivePlayers) {
            if (target == player || carriers.stream().noneMatch(carrier -> carrier != target
                    && target.distanceToSqr(carrier) <= radius * radius)) continue;
            Mark mark = marks.get(target.getUUID());
            if (mark != null) {
                mark.time = Math.max(1, mark.time - ticks(config().whitePulseReductionSeconds));
            } else if (!WhiteKnightRole.poisoned(target)) {
                SREPlayerPoisonComponent.KEY.get(target).setPoisonTicks(ticks(config().whiteMarkSeconds), player.getUUID());
            }
            slowCounterKnight(target);
        }
        for (ServerPlayer carrier : carriers) {
            ParticleFx.sendCustom(level, Noellesroles.id("apocalypse_pulse"), carrier.position(), 14, (float) radius);
            playAt(level, carrier.position(), SoundEvents.WITCH_DRINK, 1.1F, 0.75F);
        }
        sound(level, SoundEvents.WARDEN_SONIC_BOOM, 0.65F);
        broadcast(level, message("pulse_count", carriers.size()).withStyle(ChatFormatting.GREEN),
                SoundEvents.WITHER_AMBIENT, 0.7F);
        ReplayEventLog.record("replay.event.apocalypse.white_pulse", ReplayEventLog.player(player), carriers.size());
        progress.queueSkillCooldown(Knight.WHITE, ticks(config().whitePulseCooldownSeconds));
        return true;
    }

    boolean hasMark(ServerPlayer target) {
        return marks.containsKey(target.getUUID());
    }

    boolean clearMark(ServerPlayer target) {
        if (marks.remove(target.getUUID()) == null) return false;
        showMarked(target, 0);
        return true;
    }

    static void applyKnightSpeed(ServerPlayer player) {
        applyKnightSpeed(player, currentRound(player.serverLevel()));
    }

    static void applyKnightSpeed(ServerPlayer player, Round round) {
        var role = RoleUtils.getPlayerRole(player);
        var resistance = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (resistance != null) {
            if (role == ModRoles.PALE_KNIGHT) {
                double amount = config().paleKnockbackResistance;
                var modifier = resistance.getModifier(PALE_RESISTANCE);
                if (modifier == null || modifier.amount() != amount) {
                    resistance.removeModifier(PALE_RESISTANCE);
                    resistance.addTransientModifier(new AttributeModifier(PALE_RESISTANCE, amount,
                            AttributeModifier.Operation.ADD_VALUE));
                }
            } else if (role == ModRoles.BLOOD_JUDGE) {
                double amount = config().judgementKnockbackResistance;
                var modifier = resistance.getModifier(JUDGE_RESISTANCE);
                if (modifier == null || modifier.amount() != amount) {
                    resistance.removeModifier(JUDGE_RESISTANCE);
                    resistance.addTransientModifier(new AttributeModifier(JUDGE_RESISTANCE, amount,
                            AttributeModifier.Operation.ADD_VALUE));
                }
            }
        }
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        double bonus = role == ModRoles.BLOOD_JUDGE ? config().judgementBaseSpeedBonus : config().knightBaseSpeedBonus;
        var current = speed.getModifier(KNIGHT_SPEED);
        if (current == null || current.amount() != bonus) {
            speed.removeModifier(KNIGHT_SPEED);
            if (bonus != 0) {
                speed.addTransientModifier(new AttributeModifier(KNIGHT_SPEED, bonus,
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
        double dominance = role == ModRoles.BLOOD_JUDGE && round != null && round.omen.judgeDominant()
                ? config().judgementDominanceSpeedBonus : 0.0;
        var domMod = speed.getModifier(JUDGE_DOMINANCE);
        if (dominance > 0.0) {
            if (domMod == null || domMod.amount() != dominance) {
                speed.removeModifier(JUDGE_DOMINANCE);
                speed.addTransientModifier(new AttributeModifier(JUDGE_DOMINANCE, dominance,
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        } else if (domMod != null) {
            speed.removeModifier(JUDGE_DOMINANCE);
        }
    }

    static void clearKnightSpeed(ServerPlayer player, Progress p) {
        var resistance = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (resistance != null) {
            resistance.removeModifier(PALE_RESISTANCE);
            resistance.removeModifier(JUDGE_RESISTANCE);
        }
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(KNIGHT_SPEED);
            speed.removeModifier(JUDGE_DOMINANCE);
            speed.removeModifier(SOULFIRE);
        }
        if (p != null) {
            p.hookCooldown = 0;
            p.harvestedSouls = 0;
            p.soulfire = 0;
        }
    }

    void onDeath(ServerPlayer player, Progress p) {
        interruptHooks(player, false);
        clearMark(player);
        clearKnightSpeed(player, p);
    }

    void clearHazards(ServerLevel level) {
        interruptHooks(null, false);
        marks.clear();
        mists.clear();
        for (ServerPlayer player : level.players()) player.removeEffect(ModEffects.APOCALYPSE_HUNGER);
    }

    boolean rage(ServerPlayer player) {
        if (!usable(player, Knight.RED)) return false;
        Progress p = round(player.serverLevel()).progress(player);
        if (!pay(player, config().redRageCost)) return false;
        player.addEffect(effect(MobEffects.MOVEMENT_SPEED, config().redRageSeconds, 1));
        grantTemporaryShield(player, config().temporaryShieldSeconds);
        ParticleFx.sendCustom(player.serverLevel(), Noellesroles.id("apocalypse_rage"),
                player.position(), 20, player.getId());
        playAt(player.serverLevel(), player.position(), SoundEvents.RAVAGER_ROAR, 0.9F, 1.15F);
        playAt(player.serverLevel(), player.position(), SoundEvents.FIRECHARGE_USE, 1.0F, 0.9F);
        player.playNotifySound(SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.55F, 1.4F);
        ReplayEventLog.recordPlayers("replay.event.apocalypse.red_rage", player);
        p.queueSkillCooldown(Knight.RED, ticks(config().redRageCooldownSeconds));
        return true;
    }

    void bounty(ServerPlayer player, UUID targetId) {
        if (!usable(player, Knight.RED)) return;
        Progress p = round(player.serverLevel()).progress(player);
        ServerPlayer target = findPlayer(player.serverLevel(), targetId);
        if (cooling(player, p.bountyCooldown) || target == player || !alive(target)
                || RoleUtils.getPlayerRole(target) == null || !pay(player, config().redBountyCost)) return;
        if (p.bounty != null) {
            ServerPlayer old = findPlayer(player.serverLevel(), p.bounty);
            if (old != null) showBounty(old, 0);
        }
        ReplayEventLog.recordPlayers("replay.event.apocalypse.red_bounty", player, target);
        p.bounty = targetId;
        p.bountyCooldown = ticks(config().redBountyCooldownSeconds);
        p.bountyTime = ticks(config().redBountySeconds);
        p.bountyExposure = ticks(config().redBountyHighlightSeconds);
        showBounty(target, 75);
        playAt(player.serverLevel(), target.position(), SoundEvents.BELL_RESONATE, 1.0F, 0.85F);
        broadcast(player.serverLevel(), message("bounty", target.getDisplayName()).withStyle(ChatFormatting.RED),
                SoundEvents.BELL_BLOCK, 0.9F);
    }

    void resolveBounty(ServerPlayer victim, ServerPlayer killer, ResourceLocation reason, Round round) {
        var victimRole = RoleUtils.getPlayerRole(victim);
        var killerRole = RoleUtils.getPlayerRole(killer);
        if (victimRole == null) return;
        for (ServerPlayer owner : victim.serverLevel().players()) {
            if (!alive(owner) || RoleUtils.getPlayerRole(owner) != ModRoles.RED_KNIGHT) continue;
            Progress p = round.progress.get(owner.getUUID());
            if (p == null || !victim.getUUID().equals(p.bounty) || p.bountyTime <= 0) continue;
            p.bounty = null;
            showBounty(victim, 0);
            if (!victimRole.isInnocent() && alive(killer)) {
                int reward = ApocalypseKnightRole.isKnight(victimRole) ? config().redKnightBountyReward : config().redBountyReward;
                SREPlayerShopComponent.KEY.get(killer).addToBalance(reward);
                grantShield(killer);
                SREPlayerShopComponent.KEY.get(owner).addToBalance(config().redBountyRefund);
                ReplayEventLog.record("replay.event.apocalypse.red_bounty_claim",
                        ReplayEventLog.player(killer), ReplayEventLog.player(victim), reward);
                ParticleFx.sendCustom(killer.serverLevel(), Noellesroles.id("apocalypse_rage"),
                        killer.position(), 14, killer.getId());
                killer.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1.15F);
                owner.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.9F, 1.25F);
            } else if (victimRole.isInnocent() && !victimRole.isVigilanteTeam() && !victimRole.isMafiaTeam()
                    && killerRole != null && killerRole.isInnocent() && XiaoNaoHandler.isXiaoNaoReason(reason)) {
                SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(owner);
                shop.addToBalance(-Math.min(config().redBountyPenalty, shop.balance));
                ReplayEventLog.recordPlayers("replay.event.apocalypse.red_bounty_penalty", owner, victim);
                owner.addEffect(effect(MobEffects.BLINDNESS, config().redBountyPenaltySeconds, 1));
                owner.addEffect(effect(MobEffects.MOVEMENT_SLOWDOWN, config().redBountyPenaltySeconds, 1));
                owner.playNotifySound(SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 0.9F, 0.85F);
                playAt(owner.serverLevel(), owner.position(), SoundEvents.GLASS_BREAK, 1.0F, 0.7F);
            }
        }
    }

    boolean devour(ServerPlayer player) {
        if (!usable(player, Knight.BLACK)) return false;
        Round round = round(player.serverLevel());
        Progress p = round.progress(player);
        Entity target = aim(player, config().blackDevourRange, entity -> entity instanceof ServerPlayer victim
                && alive(victim) && RoleUtils.getPlayerRole(victim) != null
                && !PelicanManager.isStashed(victim) && !PelicanManager.isBellyRole(victim));
        if (target instanceof ServerPlayer victim) {
            Vec3 pos = victim.position();
            if (CharaCrossRole.rejectSwallow(victim, player)) {
                p.queueSkillCooldown(Knight.BLACK, ticks(config().blackDevourCooldownSeconds) / 2);
                return true;
            }
            SREPlayerPoisonComponent.KEY.get(victim).cure(player);
            PelicanManager.stashPlayer(player, victim);
            p.queueSkillCooldown(Knight.BLACK, ticks(config().blackDevourCooldownSeconds));
            ParticleFx.sendCustom(player.serverLevel(), Noellesroles.id("apocalypse_devour"), pos, 10, 2.8F);
            playAt(player.serverLevel(), pos, SoundEvents.GENERIC_EAT, 1.2F, 0.65F);
            playAt(player.serverLevel(), pos, SoundEvents.ENDER_DRAGON_GROWL, 0.75F, 0.85F);
            playAt(player.serverLevel(), player.position(), SoundEvents.PLAYER_BURP, 0.9F, 0.75F);
        } else {
            Entity food = aim(player, config().blackScavengeRange, entity -> {
                if (entity instanceof PlayerBodyEntity body) return round.bodies.contains(body) && !body.isNonInteractable();
                return entity instanceof ItemEntity item && weapon(item.getItem());
            });
            if (food == null) {
                player.displayClientMessage(message("no_devour_target").withStyle(ChatFormatting.GRAY), true);
                player.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.7F, 0.9F);
                return false;
            }
            if (food instanceof PlayerBodyEntity body) {
                ReplayEventLog.record("replay.event.apocalypse.black_eat_corpse",
                        ReplayEventLog.player(player), corpseOwner(player.serverLevel(), body));
            } else if (food instanceof ItemEntity item) {
                ReplayEventLog.record("replay.event.apocalypse.black_eat_weapon",
                        ReplayEventLog.player(player), item.getItem().getHoverName());
            }
            p.queueSkillCooldown(Knight.BLACK, ticks(config().blackScavengeCooldownSeconds));
            Vec3 foodPos = food.position();
            food.discard();
            p.digest = Math.max(1, p.digest - ticks(config().blackDigestReductionSeconds));
            ((PlayerStaminaGetter) player).starrailexpress$setStamina(
                    ModRoles.BLACK_KNIGHT.getMaxSprintTime(player));
            ParticleFx.sendCustom(player.serverLevel(), Noellesroles.id("apocalypse_devour"), foodPos, 10, 2.2F);
            playAt(player.serverLevel(), foodPos, SoundEvents.GENERIC_EAT, 1.15F, 0.75F);
            playAt(player.serverLevel(), foodPos, SoundEvents.ITEM_BREAK, 0.95F, 0.75F);
            playAt(player.serverLevel(), player.position(), SoundEvents.PLAYER_BURP, 0.85F, 0.85F);
        }
        return true;
    }

    private static boolean weapon(ItemStack stack) {
        return stack.is(TMMItemTags.GUNS) || stack.is(KNIVES) || stack.getItem() instanceof SwordItem
                || stack.is(ApocalypseItems.STRIFE_GREATSWORD) || stack.is(ApocalypseItems.PALE_SCYTHE)
                || stack.is(ApocalypseItems.CONQUEST_BOW)
                || GameConstants.DeathReasons.getItemDeathReasons().contains(
                        net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static final int LATCH_TICKS = 3, PULL_TICKS = 8;
    private final Map<UUID, Hook> activeHooks = new HashMap<>();
    private int nextHookId;

    private static final class Hook {
        final int id;
        final ServerPlayer caster;
        final ServerLevel level;
        final Progress progress;
        final Vec3 direction;
        final double range;
        Vec3 tip;
        double distance;
        ServerPlayer victim;
        Vec3 lastPosition;
        int age;
        int blocked;

        Hook(int id, ServerPlayer caster, Progress progress) {
            this.id = id;
            this.caster = caster;
            this.progress = progress;
            level = caster.serverLevel();
            tip = caster.getEyePosition();
            direction = caster.getLookAngle().normalize();
            range = config().paleHookRange;
        }

        void send(HookPhase phase, int duration) {
            boolean launch = phase == HookPhase.EXTEND;
            boolean latch = phase == HookPhase.LATCH_PULL;
            ParticleFx.sendCustom(level, Noellesroles.id("apocalypse_hook"), tip, duration,
                    id, phase.ordinal(), caster.getId(), victim == null ? -1 : victim.getId(),
                    launch ? (float) direction.x : latch ? LATCH_TICKS : 0,
                    launch ? (float) direction.y : latch ? PULL_TICKS : 0,
                    launch ? (float) direction.z : 0, launch ? (float) range : 0);
        }

        void cooldown() {
            progress.hookCooldown = ticks(config().paleHookCooldownSeconds);
        }

        void finish(boolean chargeMiss) {
            if (victim == null) {
                if (chargeMiss) cooldown();
                send(HookPhase.RETRACT_MISS, 8);
            } else {
                if (victim.level() == level) tip = chest(victim);
                send(HookPhase.RELEASE_HIT, 7);
            }
        }

        boolean tick() {
            if (caster.isRemoved() || caster.level() != level || !alive(caster)
                    || RoleUtils.getPlayerRole(caster) != ModRoles.PALE_KNIGHT) {
                finish(false);
                return true;
            }
            if (victim == null) return extend();
            if (!validTarget(victim) || victim.distanceTo(caster) > range + 6) {
                finish(false);
                return true;
            }
            tip = chest(victim);
            if (++age < LATCH_TICKS) {
                hold();
                return false;
            }
            return pull(age - LATCH_TICKS);
        }

        boolean validTarget(ServerPlayer target) {
            return target != caster && !target.isRemoved() && target.level() == level && alive(target)
                    && RoleUtils.getPlayerRole(target) != null && !PelicanManager.isStashed(target)
                    && !ModEffects.isInAnyDomain(target) && !target.hasEffect(ModEffects.INVINCIBLE)
                    && !target.hasEffect(ModEffects.SAFE_TIME);
        }

        boolean extend() {
            double step = Math.min(HookPhase.STEP, range - distance);
            var block = level.clip(new ClipContext(tip, tip.add(direction.scale(step)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            Vec3 end = block.getLocation();
            var hit = ProjectileUtil.getEntityHitResult(level, caster, tip, end,
                    new AABB(tip, end).inflate(0.65),
                    entity -> entity instanceof ServerPlayer target && validTarget(target)
                            && level.clip(new ClipContext(tip, chest(target), ClipContext.Block.COLLIDER,
                                    ClipContext.Fluid.NONE, caster)).getType() == HitResult.Type.MISS
                            && visible(caster, chest(target)), 0.65F);
            if (hit != null) {
                latch((ServerPlayer) hit.getEntity());
                return false;
            }
            tip = end;
            distance += step;
            boolean wall = block.getType() == HitResult.Type.BLOCK;
            if (!wall && distance < range) return false;
            cooldown();
            send(wall ? HookPhase.RETRACT_WALL : HookPhase.RETRACT_MISS, wall ? 7 : 8);
            if (wall) playAt(level, tip, SoundEvents.CHAIN_BREAK, 0.85F, 1.35F);
            else playAt(level, tip, SoundEvents.CHAIN_STEP, 0.70F, 1.25F);
            return true;
        }

        void latch(ServerPlayer target) {
            victim = target;
            cooldown();
            if (victim.isPassenger()) victim.stopRiding();
            tip = chest(victim);
            int slowTicks = Math.max(1, (int) Math.round(config().paleHookSlowSeconds * 20));
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slowTicks, 1));
            victim.addEffect(effect(MobEffects.DARKNESS, config().paleHookDarknessSeconds, 0));
            ReplayEventLog.recordPlayers("replay.event.apocalypse.pale_hook", caster, victim);
            hold();
            send(HookPhase.LATCH_PULL, LATCH_TICKS + PULL_TICKS + 4);
            playAt(level, tip, SoundEvents.CHAIN_PLACE, 1.15F, 0.70F);
            playAt(level, tip, SoundEvents.ANVIL_LAND, 0.35F, 1.65F);
            playAt(level, tip, SoundEvents.SOUL_ESCAPE.value(), 0.95F, 1.15F);
        }

        void hold() {
            victim.setDeltaMovement(0, Math.min(0, victim.getDeltaMovement().y), 0);
            victim.hurtMarked = true;
        }

        Vec3 anchor() {
            Vec3 base = caster.position();
            Vec3 front = base.add(Vec3.directionFromRotation(0, caster.getYRot()).scale(1.85));
            if (safe(front)) return front;
            Vec3 toward = victim.position().subtract(base).multiply(1, 0, 1).normalize();
            for (double d = 1.85; d >= 0.5; d -= 0.25) {
                Vec3 candidate = base.add(toward.scale(d));
                if (safe(candidate)) return candidate;
            }
            return base;
        }

        boolean safe(Vec3 point) {
            return level.noCollision(victim, victim.getBoundingBox().move(point.subtract(victim.position())))
                    && visible(caster, point.add(0, victim.getBbHeight() * 0.54, 0));
        }

        void brake(double factor) {
            victim.setDeltaMovement(victim.getDeltaMovement().multiply(factor, 0, factor));
            victim.hurtMarked = true;
            victim.fallDistance = 0F;
        }

        boolean pull(int elapsed) {
            Vec3 delta = anchor().subtract(victim.position());
            double distance = delta.horizontalDistance();
            boolean arrived = victim.distanceTo(caster) <= 2.35 && distance <= 1.15;
            if (arrived || elapsed >= PULL_TICKS) {
                brake(arrived ? 0.18 : 0.25);
                finish(false);
                return true;
            }
            blocked = lastPosition != null && lastPosition.distanceTo(victim.position()) < 0.12
                    && !visible(caster, tip) ? blocked + 1 : 0;
            if (blocked >= 3) {
                brake(0.25);
                finish(false);
                return true;
            }
            lastPosition = victim.position();
            if (elapsed == 0) playAt(level, tip, SoundEvents.CHAIN_STEP, 0.95F, 0.68F);
            if (elapsed == 3) {
                playAt(level, tip, SoundEvents.CHAIN_STEP, 0.80F, 1.05F);
                playAt(level, tip, SoundEvents.SOUL_ESCAPE.value(), 0.65F, 1.45F);
            }
            double speed = Mth.clamp(distance / Math.max(1.8, (PULL_TICKS - elapsed) * 0.65), 0.48, 1.38);
            Vec3 motion = delta.multiply(1, 0, 1).normalize().scale(Math.min(distance, speed));
            double vy = delta.y >= 0 || victim.horizontalCollision
                    ? Mth.clamp(delta.y * 0.28 + 0.14, 0.08, 0.34)
                    : Mth.clamp(delta.y * 0.20, -0.25, 0.14);
            victim.setDeltaMovement(motion.x, vy, motion.z);
            victim.hurtMarked = true;
            victim.fallDistance = 0F;
            return false;
        }
    }

    private static Vec3 chest(ServerPlayer player) {
        return player.position().add(0, player.getBbHeight() * 0.54, 0);
    }

    void interruptHooks(ServerPlayer participant, boolean chargeMiss) {
        activeHooks.values().removeIf(hook -> {
            if (participant != null && hook.caster != participant && hook.victim != participant) return false;
            if (hook.victim != null && hook.age >= LATCH_TICKS && hook.victim.level() == hook.level
                    && !hook.victim.isRemoved() && hook.victim.isAlive()) {
                hook.brake(0.25);
            }
            hook.finish(chargeMiss);
            return true;
        });
    }

    boolean hook(ServerPlayer player) {
        if (!usable(player, Knight.PALE) || activeHooks.containsKey(player.getUUID())) return false;
        ServerLevel level = player.serverLevel();
        Progress p = round(level).progress(player);
        if (cooling(player, p.hookCooldown)) return false;
        // 单精度浮点数能精确表示的正整数范围内循环。
        nextHookId = nextHookId % 0xFFFFFF + 1;
        Hook hook = new Hook(nextHookId, player, p);
        activeHooks.put(player.getUUID(), hook);
        player.swing(InteractionHand.MAIN_HAND, true);
        hook.send(HookPhase.EXTEND, Mth.ceil(hook.range / HookPhase.STEP) + 2);
        playAt(level, hook.tip, SoundEvents.TRIDENT_THROW.value(), 0.85F, 0.72F);
        playAt(level, hook.tip, SoundEvents.CHAIN_STEP, 0.95F, 0.80F);
        return true;
    }

    private static boolean visible(ServerPlayer player, Vec3 point) {
        return player.level().clip(new ClipContext(player.getEyePosition(), point, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    boolean reap(ServerPlayer player) {
        if (!usable(player, Knight.PALE)) return false;
        Round round = round(player.serverLevel());
        Progress p = round.progress(player);
        Entity target = aim(player, config().paleReapRange,
                entity -> entity instanceof PlayerBodyEntity body && round.bodies.contains(body)
                        && !body.isNonInteractable());
        double range = config().paleReapAutoRange;
        PlayerBodyEntity body = target instanceof PlayerBodyEntity aimed ? aimed : round.bodies.stream()
                .filter(candidate -> !candidate.isRemoved() && !candidate.isNonInteractable()
                        && player.distanceToSqr(candidate) <= range * range
                        && visible(player, candidate.getBoundingBox().getCenter()))
                .min(java.util.Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        if (body == null) return soulburn(player, p, round);
        ReplayEventLog.record("replay.event.apocalypse.pale_reap",
                ReplayEventLog.player(player), corpseOwner(player.serverLevel(), body));
        Vec3 corpsePos = body.position();
        body.discard();
        p.harvestedSouls = Math.min(config().paleMaximumSoulfire, p.harvestedSouls + 1);
        p.weaponCooldown = weaponCooldown(player, Knight.PALE);
        player.addEffect(effect(MobEffects.MOVEMENT_SPEED, config().paleReapSpeedSeconds, 1));
        if (p.weaponCooldown > 0) {
            p.weaponCooldown = Math.max(0, p.weaponCooldown - ticks(config().paleReapReductionSeconds));
            var cooldowns = player.getCooldowns();
            cooldowns.removeCooldown(ApocalypseItems.PALE_SCYTHE);
            if (p.weaponCooldown > 0) cooldowns.addCooldown(ApocalypseItems.PALE_SCYTHE, p.weaponCooldown);
        }
        Vec3 offset = player.position().subtract(corpsePos);
        ParticleFx.sendCustom(player.serverLevel(), Noellesroles.id("apocalypse_reap"), corpsePos, 18,
                (float) offset.x, (float) offset.y, (float) offset.z, player.getId());
        playAt(player.serverLevel(), corpsePos, SoundEvents.WITHER_AMBIENT, 0.85F, 1.35F);
        playAt(player.serverLevel(), player.position(), SoundEvents.BEACON_POWER_SELECT, 1.0F, 1.25F);
        player.playNotifySound(SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.85F, 1.35F);
        round.bodies = bodies(player.serverLevel());
        updateSoulfire(player, p, round);
        p.queueSkillCooldown(Knight.PALE, reducedCooldown(config().paleReapCooldownSeconds, p.soulfire));
        return true;
    }

    private boolean soulburn(ServerPlayer player, Progress p, Round round) {
        if (p.harvestedSouls <= 0) {
            player.displayClientMessage(message("no_reap_body_or_soul").withStyle(ChatFormatting.GRAY), true);
            player.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.7F, 0.9F);
            return false;
        }
        int skillCooldown = reducedCooldown(config().paleReapCooldownSeconds, p.soulfire);
        p.harvestedSouls--;
        for (var debuff : List.of(MobEffects.MOVEMENT_SLOWDOWN, MobEffects.CONFUSION, MobEffects.BLINDNESS,
                MobEffects.DARKNESS, MobEffects.WEAKNESS, ModEffects.TRIPWIRE_SLOW, ModEffects.VISION_FOG,
                ModEffects.SHIJUEGANRAO, ModEffects.TINGJUEGANRAO)) {
            player.removeEffect(debuff);
        }
        player.addEffect(effect(MobEffects.MOVEMENT_SPEED, config().paleSoulburnSpeedSeconds, 1));
        grantCappedTemporaryShield(player, 1, config().temporaryShieldSeconds);
        ServerLevel level = player.serverLevel();
        Vec3 pos = player.position();
        playAt(level, pos, SoundEvents.SOUL_ESCAPE.value(), 1F, 1.2F);
        playAt(level, pos, SoundEvents.WITHER_AMBIENT, 0.75F, 1.65F);
        playAt(level, pos, SoundEvents.BEACON_DEACTIVATE, 1F, 1.35F);
        ParticleFx.sendCustom(level, Noellesroles.id("apocalypse_soulburn"), pos, 22, player.getId());
        ReplayEventLog.recordPlayers("replay.event.apocalypse.pale_soulburn", player);
        updateSoulfire(player, p, round);
        p.queueSkillCooldown(Knight.PALE, skillCooldown);
        return true;
    }

    private static Component corpseOwner(ServerLevel level, PlayerBodyEntity body) {
        UUID id = body.getPlayerUuid();
        if (id != null) {
            var server = level.getServer();
            ServerPlayer owner = server.getPlayerList().getPlayer(id);
            if (owner != null) return ReplayEventLog.player(owner);
            var profiles = server.getProfileCache();
            if (profiles != null) {
                String name = profiles.get(id).map(profile -> profile.getName()).orElse("");
                if (!name.isBlank()) return Component.literal(name);
            }
        }
        Component displayName = body.getDisplayName();
        return displayName != null && !displayName.getString().isBlank()
                ? displayName : Component.translatable("entity.starrailexpress.player_body");
    }

    private static Entity aim(ServerPlayer player, double range, Predicate<Entity> eligible) {
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(range));
        var obstruction = player.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        if (obstruction.getType() != HitResult.Type.MISS) end = obstruction.getLocation();
        var hit = ProjectileUtil.getEntityHitResult(player, start, end,
                player.getBoundingBox().expandTowards(end.subtract(start)).inflate(0.75),
                entity -> entity != player && !entity.isRemoved() && eligible.test(entity), start.distanceToSqr(end));
        return hit == null ? null : hit.getEntity();
    }

    static void grantShield(ServerPlayer player) {
        SREArmorPlayerComponent.KEY.get(player).addArmor();
    }

    static void grantAwakeningShield(ServerPlayer player, Knight knight) {
        int layers = knight == Knight.JUDGEMENT ? config().judgementAwakeningShields : config().awakeningShieldLayers;
        SREArmorPlayerComponent.KEY.get(player).addArmor(layers);
    }

    static void grantCappedTemporaryShield(ServerPlayer player, int maxTimed, int durationSeconds) {
        var armor = SREArmorPlayerComponent.KEY.get(player);
        if (armor.getTimedArmorCount() < Math.max(1, maxTimed)) {
            armor.addTimedArmor(1, ticks(durationSeconds), true);
        }
    }

    private static void grantTemporaryShield(ServerPlayer player, int durationSeconds) {
        SREArmorPlayerComponent.KEY.get(player).addTimedArmor(1, ticks(durationSeconds), true);
    }

    static void pauseTimedShield(ServerPlayer player, boolean syncNow) {
        var armor = SREArmorPlayerComponent.KEY.get(player);
        armor.setTimedArmorPaused(true);
        armor.extendTimedArmor(1L, syncNow);
    }

    static void clearShields(ServerPlayer player) {
        SREArmorPlayerComponent.KEY.get(player).clearTimedArmor();
    }

    void cleanup(ServerPlayer player, Round round) {
        if (ApocalypseKnightRole.isKnight(RoleUtils.getPlayerRole(player))) clearShields(player);
        var cooldowns = player.getCooldowns();
        if (cooldowns.isOnCooldown(ApocalypseItems.CONQUEST_BOW)) cooldowns.removeCooldown(ApocalypseItems.CONQUEST_BOW);
        if (cooldowns.isOnCooldown(ApocalypseItems.STRIFE_GREATSWORD)) cooldowns.removeCooldown(ApocalypseItems.STRIFE_GREATSWORD);
        if (cooldowns.isOnCooldown(ApocalypseItems.PALE_SCYTHE)) cooldowns.removeCooldown(ApocalypseItems.PALE_SCYTHE);
        onDeath(player, round.progress.get(player.getUUID()));
        player.removeEffect(ModEffects.APOCALYPSE_HUNGER);
    }

    private static boolean cooling(ServerPlayer player, int remaining) {
        if (remaining <= 0) return false;
        player.displayClientMessage(message("cooldown", seconds(remaining)).withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    private static boolean pay(ServerPlayer player, int price) {
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
        if (shop.balance < price) {
            player.displayClientMessage(Component.translatable("message.noellesroles.insufficient_funds_money", price),
                    true);
            return false;
        }
        shop.addToBalance(-price);
        return true;
    }

    private static MobEffectInstance effect(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect,
            int seconds, int amplifier) {
        return new MobEffectInstance(effect, ticks(seconds), amplifier, false, true);
    }
}
