package org.agmas.noellesroles.game.roles.neutral.chara;

import org.agmas.noellesroles.game.roles.neutral.wanghun.WraithStashManager;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.ConvictHandcuffsItem;
import org.agmas.noellesroles.content.item.HandCuffsItem;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.role.ModRoles;

/** 手铐与胃袋共用一个读档动作。只有服务器观察到的连续按住时间有效。 */
final class CharaRestraint {
    private final Map<UUID, Integer> arrests = new HashMap<>(), escapes = new HashMap<>();
    private ItemStack cuffs = ItemStack.EMPTY;
    private UUID pelican;
    private boolean toy, convict, struggle, startedLine, coldLine, swallowed;
    private int attempts, duration;
    long eraseKillTick = -1;
    private long readyAt, nextAttempt, lastPulse, start;
    private SaveStarEntity loading;

    private boolean cuffed() { return cuffs != ItemStack.EMPTY; }

    private static void line(ServerPlayer player, String key) {
        CharaPackets.say(player, "cross.bind_" + key);
    }

    private static void say(ServerPlayer player, CharaRoleData data, String key) {
        line(player, (data.level == 1 ? "frisk_" : "chara_") + key);
    }

    private static ItemStack currentCuffs(ServerPlayer p) {
        // 挣断的手铐可能仍是额外槽中数量为零的原物品栈。
        var stack = HandCuffsItem.getHandCuffItemStack(p);
        return stack.getItem() instanceof HandCuffsItem ? stack : ItemStack.EMPTY;
    }

    void update(ServerPlayer p, CharaRoleData d, long now) {
        var next = currentCuffs(p);
        var owner = PelicanManager.getPelicanForStashed(p.getUUID());
        boolean changed = next != cuffs || !Objects.equals(owner, pelican);
        if (changed) {
            boolean wasInBelly = pelican != null;
            boolean entered = owner != null && !owner.equals(pelican);
            boolean removed = cuffed() && next == ItemStack.EMPTY;
            boolean wasToy = toy;
            cuffs = next;
            pelican = owner;
            toy = HandCuffsItem.isWearingToyHandcuffs(p);
            convict = ConvictHandcuffsItem.hasConvictHandCuff(p);
            attempts = 0;
            startedLine = coldLine = struggle = false;
            nextAttempt = 0;
            cancel();
            if (entered) {
                readyAt = now + 20;
                var eater = p.serverLevel().getPlayerByUUID(owner);
                swallowed = eater != null && SREGameWorldComponent.KEY.get(p.level()).isRole(eater, ModRoles.PELICAN);
                say(p, d, cuffed() ? "both" : "belly");
            } else if (owner == null) {
                swallowed = false;
                readyAt = 0;
                if (removed) {
                    boolean knife = d.level > 1 && p.getMainHandItem().is(CharaItems.KNIFE)
                            && d.knifeAt <= now && !p.getCooldowns().isOnCooldown(CharaItems.KNIFE);
                    say(p, d, wasToy ? "toy_free" : knife ? "knife" : "free");
                } else if (cuffed() && !wasInBelly) {
                    var id = HandCuffsItem.getCuffer(p);
                    int count = id == null ? 1 : arrests.merge(id, 1, Integer::sum);
                    if (toy) say(p, d, "toy");
                    else if (count == 1) say(p, d, "lock");
                    else if (d.level >= 2 && count <= 3) say(p, d, "lock" + count);
                }
            }
            duration = owner != null ? (swallowed && d.level < 19 ? d.level == 1 ? 40 : 30 : 0) : cuffed() ? 20 : 0;
            d.publish();
        }
        if (convict && !struggle && owner == null && p.isShiftKeyDown()) {
            struggle = true;
            say(p, d, d.level > 1 && d.star != null ? "key" : "struggle");
        }
        if (loading != null && (now - lastPulse > 4 || !valid(p, d, now))) {
            cancel();
            d.publish();
        }
    }

    void write(CompoundTag tag, long now) {
        if (duration == 0) return;
        tag.putInt("escapeTicks", duration);
        tag.putInt("escapeWait", (int) Math.max(0, readyAt - now));
        if (loading != null) tag.putInt("escapeProgress", (int) (now - start));
    }

    void cancel() { loading = null; }

    void reset() {
        cancel();
        duration = 0;
        cuffs = ItemStack.EMPTY;
        pelican = null;
        toy = convict = swallowed = false;
    }

    private boolean valid(ServerPlayer p, CharaRoleData d, long now) {
        return duration > 0 && loading != null && d.star == loading && !loading.isRemoved()
                && loading.level() == p.level() && loading.tickCount >= 20 && now >= readyAt
                && now >= d.loadLockUntil && d.bond == null && !d.refugeeHijack && !d.restoring
                && !CharaCrossRole.controlled(p) && !SREAbilityPlayerComponent.KEY.get(p).hasCooldown()
                && Objects.equals(pelican, PelicanManager.getPelicanForStashed(p.getUUID()))
                && cuffs == currentCuffs(p)
                && CharaRole.loadAllowed(p, pelican != null);
    }

    void input(ServerPlayer p, CharaRoleData d, int action) {
        long now = p.level().getGameTime();
        if (WraithStashManager.isStashed(p)) {
            if (action == 1 && now >= nextAttempt) {
                nextAttempt = now + 8;
                CharaSave.load(p, d, true);
            }
            return;
        }
        if (action == 0) {
            if (loading != null) {
                cancel();
                d.publish();
            }
            return;
        }
        if (action == 1) {
            if (duration == 0 || now < nextAttempt || loading != null || !CharaRole.loadAllowed(p, pelican != null)) return;
            nextAttempt = now + 8;
            if (d.star == null) {
                if (attempts++ == 0) say(p, d, "missing");
                else if (attempts == 2 && d.level > 1) say(p, d, "again");
                return;
            }
            if (SREAbilityPlayerComponent.KEY.get(p).hasCooldown()) {
                if (!coldLine && d.level > 1 && cuffed() && pelican == null) say(p, d, "wait");
                coldLine = true;
                return;
            }
            loading = d.star;
            if (!valid(p, d, now) || !CharaSave.usableStar(p, d)) {
                cancel();
                CharaRole.tell(p, "unavailable");
                return;
            }
            start = lastPulse = now;
            if (!startedLine) say(p, d, pelican == null ? "start" : cuffed() ? "both_start" : "belly_start");
            startedLine = true;
            if (pelican != null) {
                if (p.serverLevel().getPlayerByUUID(pelican) instanceof ServerPlayer eater)
                    CharaRole.sound(eater, SoundEvents.AMETHYST_BLOCK_CHIME);
            } else {
                p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, .55F, 1.2F);
                p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 6, .2, .1, .2, .015);
            }
            d.publish();
        } else if (action == 2 && loading != null) {
            if (now - lastPulse > 4 || !valid(p, d, now)) {
                cancel();
                d.publish();
                return;
            }
            lastPulse = now;
            if (now - start >= duration) {
                cancel();
                if (!CharaSave.load(p, d, true)) d.publish();
            }
        }
    }

    ServerPlayer witness(ServerPlayer p) {
        var id = HandCuffsItem.getCuffer(p);
        if (id == null || PelicanManager.isStashed(p)) return null;
        return p.serverLevel().getPlayerByUUID(id) instanceof ServerPlayer other
                && other != p && GameUtils.isPlayerAliveAndSurvival(other)
                && other.distanceToSqr(p) <= 144 && other.hasLineOfSight(p) ? other : null;
    }

    private void notifyWitness(ServerPlayer other, CharaRoleData d) {
        if (other == null) return;
        int count = escapes.merge(other.getUUID(), 1, Integer::sum);
        if (count == 1) line(other, d.level == 1 ? "witness" : "witness_chara");
        else if (count == 2) line(other, "witness_again");
    }

    void refused(ServerPlayer p, CharaRoleData d, ServerPlayer witness) {
        cancel();
        if (!HandCuffsItem.hasHandCuff(p) || pelican != null) return;
        say(p, d, "refuse");
        notifyWitness(witness, d);
    }

    void loaded(ServerPlayer p, CharaRoleData d, ServerPlayer witness, Player captor) {
        if (pelican != null) {
            say(p, d, cuffed() ? "both_end" : "belly_end");
            if (captor instanceof ServerPlayer eater) line(eater, cuffed() ? "eater_both" : "eater");
        } else {
            say(p, d, toy ? "toy_end" : d.level > 1 && p.getRandom().nextInt(5) == 0 ? "screen" : "end");
            notifyWitness(witness, d);
        }
    }

    void broken(ServerPlayer p, CharaRoleData d, ServerPlayer breaker) {
        if (!HandCuffsItem.hasHandCuff(p)) return;
        boolean same = breaker.getUUID().equals(HandCuffsItem.getCuffer(p));
        say(p, d, same && d.level > 1 ? "smart" : "broken");
        if (same && witness(p) == breaker) line(breaker, "stayed");
    }

    boolean killed(ServerPlayer p, UUID victim, boolean erase) {
        if (arrests.remove(victim) == null) return false;
        if (erase) eraseKillTick = p.level().getGameTime();
        line(p, erase ? "chara_erase" : "chara_revenge");
        return true;
    }
}
