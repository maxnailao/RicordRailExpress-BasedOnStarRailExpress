package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.EggRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREWeakArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.starrailexpress.util.TrueFalseResult;
import java.util.List;
import java.util.function.Consumer;
import net.exmo.sre.meeting.MeetingManager;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.WizardRoleData;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

public final class CharaRole extends EggRole implements org.agmas.noellesroles.game.apocalypse.CustomWinnerRoleInterface {
    public static final int CHOCOLATE_PRICE = 100;
    public static final int CHOCOLATE_MAX_PURCHASES = 2;
    public static final int CHOCOLATE_HEAL = 35;
    public static final int KILL_COINS = 60;
    public static final int RIVAL_KILL_COINS = 80;
    public static final int ABSORB_COINS = 25;

    static final ResourceLocation CHARA_CRIT_BREAK_PHASE = Noellesroles.id("chara_crit_break");
    static final ResourceLocation CHARA_WARD_PHASE = Noellesroles.id("chara_ward");
    static final ResourceLocation CHARA_HP_PHASE = Noellesroles.id("chara_hp");
    static final ResourceLocation CHARA_REFUSE_PHASE = Noellesroles.id("chara_refuse");
    public CharaRole() {
        super(Noellesroles.id("chara"), 0xED2539, false, false, MoodType.FAKE,
                (int) (TMMRoles.CIVILIAN.getMaxSprintTime() * 2.5), true);
        setStaminaRecoveryMultiplier(3f);
        setRoleData(CharaRoleData::new);
        setNeutrals(true);
        setCanUseInstinct(true);
        setDefaultMax(1);
        setCanBeRandomedByOtherRoles(false);
    }

    private static final class Shop {
        static final List<ShopEntry> ENTRIES = List.of(
                new ShopEntry(ModItems.CHOCOLATE.getDefaultInstance(), CHOCOLATE_PRICE, ShopEntry.Type.TOOL) {
                    @Override public boolean canDisplay(Player p) { return p == null || fallen(p); }

                    @Override public boolean canBuy(Player p) {
                        if (!fallen(p)) return false;
                        var d = data(p);
                        if (d == null || d.chocolatesBought >= CHOCOLATE_MAX_PURCHASES) {
                            setFailedMessage(Component.translatable("message.noellesroles.chara.shop_no_chocolate"));
                            return false;
                        }
                        return super.canBuy(p);
                    }

                    @Override public boolean onBuy(Player p) {
                        if (!super.onBuy(p)) return false;
                        if (p instanceof ServerPlayer sp) {
                            var d = data(sp);
                            if (d != null) {
                                d.chocolatesBought++;
                                d.publish();
                                CharaPackets.say(sp, "buy_chocolate");
                            }
                        }
                        return true;
                    }
                },
                new ShopEntry(TMMItems.CROWBAR.getDefaultInstance(), SREConfig.instance().crowbarPrice, ShopEntry.Type.TOOL) {
                    @Override public int price() { return SREConfig.instance().crowbarPrice; }
                    @Override public boolean canDisplay(Player p) { return p == null || fallen(p); }
                    @Override public boolean canBuy(Player p) { return fallen(p) && super.canBuy(p); }
                });
    }

    @Override public List<ShopEntry> getShopEntries() { return getShopEntries(null); }

    @Override public List<ShopEntry> getShopEntries(@org.jetbrains.annotations.Nullable Player player) {
        return Shop.ENTRIES;
    }

    @Override public boolean haveInstinctNightVision(Player player) { return fallen(player); }

    static CharaRoleData data(Player p) {
        return p != null && SREGameWorldComponent.KEY.get(p.level()).getRole(p) instanceof CharaRole
                ? RoleData.getNullable(CharaRoleData.class, p) : null;
    }

    public static int combatHealth(Player player) {
        var d = data(player);
        return d != null && d.level >= 2 ? d.hp : 0;
    }

    public static int quarterCooldown(int ticks) {
        return Math.max(1, Math.round(ticks / 4F));
    }

    public static boolean fallen(Player player) {
        var d = data(player);
        return d != null && d.level >= 2;
    }

    public static boolean human(Player target) {
        var d = data(target);
        return d != null && d.level == 1;
    }

    static boolean blocked(ServerPlayer p) {
        return CharaMeta.locked(p.level()) || MeetingManager.isActive(p.serverLevel()) || RefugeeComponent.KEY.get(p.level()).isPendingRestore;
    }

    static boolean active(ServerPlayer p) {
        var game = SREGameWorldComponent.KEY.get(p.level());
        return game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && (game.isSkillAvailable || RefugeeComponent.allowsCombat(p)) && GameUtils.isPlayerAliveAndSurvival(p)
                && !blocked(p) && !p.hasEffect(ModEffects.SAFE_TIME) && !p.hasEffect(ModEffects.USED_BANED)
                && !p.hasEffect(ModEffects.MOVE_BANED) && !p.hasEffect(ModEffects.SKILL_BANED)
                && !org.agmas.noellesroles.content.item.HandCuffsItem.hasHandCuff(p)
                && !ModEffects.isInAnyDomain(p)
                && !org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager.isStashed(p)
                && !org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager.isDueling(p);
    }

    private static boolean explosion(String path) {
        return switch (path) {
            case "grenade", "self_explosion", "bomb_death", "c4_explosion", "nianshou_firecrackers" -> true;
            default -> false;
        };
    }

    static boolean bypassHealth(Player victim, ResourceLocation reason) {
        if (GameUtils.isForcedDeathInProgress(victim) || reason == null) return true;
        String path = reason.getPath();
        if (path.equals("poison") || explosion(path)) return !fallen(victim);
        return switch (path) {
            case "meeting", "voted_out", "void", "out_of_world", "fell_out_of_train", "fall_damage",
                    "disconnected", "timeout", "suicide", "death_afk", "black_white", "amon_usurp",
                    "backfire", "sniper_rifle_backfire", "conspiracy_backfire", "pale_scythe", "pale_soulfire", "blood_judge_timeout", "stalker_execution",
                    "roulette_devil_duel", "cowboy_duel",
                    "flamethrower_burned", "ignited", "cant_swim_drowned", "drowned", "swim_in_lava",
                    "manhole_suffocation", "stalactite_impale", "boulder_crush", "log_crush", "incinerator_pushed",
                    "frozen", "thirst", "starved", "god_command", "hot_potato", "voodoo", "heart_attack",
                    "scared_to_death", "raven_body_death", "recorder_mistake", "blackout_timeout",
                    "bee_used_out_skill", "bee_worker_timeout", "judgement_revolver", "pelican_digest",
                    "self_lost" -> true;
            default -> path.contains("poison") || path.contains("ignite") || path.contains("burn")
                    || path.contains("bomb") || path.contains("roulette") || path.contains("pelican")
                    || path.contains("apocalypse") || path.contains("judgement") || path.contains("timeout") || path.contains("blood_judge");
        };
    }

    /** 判断这一枪命中 LV 1 Frisk 时是否会真正致死（用于警长误杀掉枪，避免打残不死却先掉枪）。 */
    public static boolean humanWillDieFromGun(Player target) {
        if (!human(target) || !(target instanceof ServerPlayer player)) return false;
        var data = data(player);
        if (data == null || !GameUtils.isPlayerAliveAndSurvival(player)) return false;
        if (data.bond != null || player.level().getGameTime() <= data.saveExposedUntil) return true;
        if (player.level().getGameTime() < data.safeUntil) return false;
        if (CharaMeta.hasWard(player)) return false;
        var armor = SREArmorPlayerComponent.KEY.get(player);
        if (armor.getArmor() > 0 || SREWeakArmorPlayerComponent.KEY.get(player).getWeakArmor() > 0) return false;
        var wizard = RoleData.getNullable(WizardRoleData.class, player);
        return !(wizard != null && wizard.potionShieldTicks > 0)
                && SREPlayerPsychoComponent.KEY.get(player).getArmour() <= 0 && !CharaSave.canAutoRefuse(player, data);
    }

    static boolean isHeavyWeapon(ResourceLocation reason) {
        if (reason == null) return false;
        String path = reason.getPath();
        return switch (path) {
            case "chara_erase_slash", "sniper_rifle", "short_shotgun", "desert_eagle_shot", "desert_eagle",
                    "zero_one_five_shot", "execute", "dream_axe", "dream_diamond_sword",
                    "dream_mace", "strife_greatsword", "scarlet_perception_sword",
                    "yinyang_sword_aoe", "pige_sword_kill" -> true;
            default -> path.contains("sniper") || path.contains("shotgun")
                    || path.contains("deagle") || path.contains("desert_eagle");
        };
    }

    private static boolean allowDeath(Player victim, Player killer, ResourceLocation reason) {
        if (!(victim instanceof ServerPlayer player) || bypassHealth(player, reason)) return true;
        var data = data(player);
        if (data == null || data.level < 2 || !GameUtils.isPlayerAliveAndSurvival(player)
                || SREGameWorldComponent.KEY.get(player.level()).getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) return true;
        long now = player.level().getGameTime();
        if (data.bond != null || now <= data.saveExposedUntil) {
            data.cancelBond(player, true, "bond_broken");
            data.hp = 0;
            data.publish();
            return true;
        }
        String path = reason.getPath();
        boolean poison = path.equals("poison");
        if (!poison && now < data.safeUntil) return false;
        boolean blastOrPoison = poison || explosion(path);
        int damage;
        // 整数除法向下取整，避免低等级满血时将 99% 四舍五入成致死伤害。
        if (blastOrPoison) damage = data.maxHp * 99 / 100;
        else if (isHeavyWeapon(reason)) damage = 18 + Math.round(data.maxHp * .32F);
        else damage = 12 + Math.round(data.maxHp * .25F);
        data.hp = Math.max(0, data.hp - damage);
        data.publish();
        if (data.hp == 0) return true;
        if (!blastOrPoison && killer instanceof ServerPlayer attacker && attacker != player
                && !attacker.isCreative() && !attacker.isSpectator())
            CharaMeta.round(player.serverLevel()).trackWeaponHit(attacker, path);
        data.safeUntil = now + 25;
        var away = killer == null || killer == player ? player.getLookAngle().reverse()
                : player.position().subtract(killer.position()).normalize();
        player.push(away.x * .3, .12, away.z * .3);
        player.hurtMarked = true;
        sound(player, CharaSounds.HEART_CRACK);
        CharaPackets.play(player, CharaPackets.Scene.REFUSE_LITE);
        CharaPackets.say(player, "hurt_low", data.hp);
        if (!blastOrPoison) CharaCrossRole.onCharaDamagedBy(player, killer);
        return false;
    }

    public static final int FOOD_HEAL_COOLDOWN = 1200;
    static final int FOOD_HEAL_MAX_FRISK = 2;
    static final int FOOD_HEAL_MAX_CHARA = 3;

    static int maxFoodHeals(CharaRoleData data) {
        return data.level <= 1 ? FOOD_HEAL_MAX_FRISK : FOOD_HEAL_MAX_CHARA;
    }

    public static boolean canStartChocolate(Player player, ItemStack stack) {
        return !fallen(player) || canEatChocolate(player, stack, data(player), false);
    }

    private static boolean canEatChocolate(Player player, ItemStack stack, CharaRoleData data, boolean finishing) {
        if (data == null || data.level < 2 || !GameUtils.isPlayerAliveAndSurvival(player)
                || CharaMeta.locked(player.level())
                || SREGameWorldComponent.KEY.get(player.level()).getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            return false;
        }
        long now = player.level().getGameTime();
        if (data.hp < data.maxHp && data.healsUsed < maxFoodHeals(data) && now >= data.healReadyAt) return true;
        if (player instanceof ServerPlayer sp && (finishing || now - data.lastChocolateDenyTick >= 20)) {
            data.lastChocolateDenyTick = now;
            if (data.hp >= data.maxHp) {
                CharaPackets.say(sp, "chocolate_full");
            } else {
                String itemJson = Component.Serializer.toJson(stack.getHoverName(), player.registryAccess());
                if (data.healsUsed >= maxFoodHeals(data)) CharaPackets.say(sp, "eat_limit", itemJson);
                else CharaPackets.say(sp, "eat_cooldown", itemJson, (int) ((data.healReadyAt - now + 19) / 20));
            }
        }
        return false;
    }

    public static boolean onConsumeChocolate(ServerPlayer player, ItemStack stack) {
        var data = data(player);
        if (!canEatChocolate(player, stack, data, true)) return false;
        String itemJson = Component.Serializer.toJson(stack.getHoverName(), player.registryAccess());
        int healed = healFromFood(player, data, stack, CHOCOLATE_HEAL);
        CharaPackets.say(player, data.hp == data.maxHp ? "eat_chocolate_full" : "eat_chocolate", itemJson, healed);
        return true;
    }

    public static void onConsumeFood(ServerPlayer player, ItemStack stack, boolean rich) {
        var data = data(player);
        if (data == null || data.level < 2 || !GameUtils.isPlayerAliveAndSurvival(player) || CharaMeta.locked(player.level())
                || SREGameWorldComponent.KEY.get(player.level()).getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) return;
        String itemJson = Component.Serializer.toJson(stack.getHoverName(), player.registryAccess());
        if (data.hp >= data.maxHp) {
            player.playNotifySound(CharaSounds.ACT_SPARE, SoundSource.PLAYERS, .25F, 1F);
            CharaPackets.say(player, "eat_topped", itemJson);
            return;
        }
        int maxUses = maxFoodHeals(data);
        if (data.healsUsed >= maxUses) {
            CharaPackets.say(player, "eat_limit", itemJson);
            return;
        }
        long now = player.level().getGameTime();
        if (now < data.healReadyAt) {
            CharaPackets.say(player, "eat_cooldown", itemJson, (int) ((data.healReadyAt - now + 19) / 20));
            return;
        }
        int healed = healFromFood(player, data, stack, rich ? 20 : 10);
        CharaPackets.say(player, data.hp == data.maxHp ? "eat_full" : "eat_heal", itemJson, healed);
    }

    private static int healFromFood(ServerPlayer player, CharaRoleData data, ItemStack stack, int baseHeal) {
        int healed = Math.min(data.maxHp - data.hp, baseHeal);
        data.hp += healed;
        data.healsUsed++;
        data.healReadyAt = player.level().getGameTime() + FOOD_HEAL_COOLDOWN;
        data.publish();
        soundWorld(player, CharaSounds.ACT_SPARE);
        CharaReplay.healFood(player, stack, healed);
        return healed;
    }

    static void sound(ServerPlayer p, SoundEvent event) {
        p.playNotifySound(event, SoundSource.PLAYERS, 0.8F, 1F);
    }

    static void soundWorld(ServerPlayer p, SoundEvent event) {
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), event, SoundSource.PLAYERS, 1.15F, 1F);
    }

    static void guard(ServerPlayer player) {
        var data = data(player);
        if (data == null || data.level < 2 || data.stabUntil != 0 || CharaMeta.disarmed(player) || !active(player)) return;
        long now = player.level().getGameTime();
        if (data.guardReady > now) {
            player.displayClientMessage(Component.translatable("hud.noellesroles.chara.block", (data.guardReady - now + 19) / 20)
                    .withStyle(style -> style.withFont(Noellesroles.id("ut_pixel"))), true);
            return;
        }
        data.guardUntil = now + 12;
        data.guardReady = now + (CharaMeta.isGenocideOwner(player) ? 200 : 500);
        data.stabUntil = 0;
        data.publish();
        tell(player, "guard");
    }

    public static boolean parry(Player victim, Player attacker) {
        return parry(victim, attacker, false);
    }

    private static boolean parry(Player victim, Player attacker, boolean blast) {
        if (!(victim instanceof ServerPlayer player)) return false;
        boolean canCounter = attacker != null && attacker != player;
        if (!canCounter && !blast) return false;
        var data = data(player);
        if (data == null || data.guardUntil <= player.level().getGameTime() || !active(player)
                || !player.getMainHandItem().is(CharaItems.KNIFE) || !CharaItems.awakened(player.getMainHandItem())) return false;
        data.guardUntil = 0;
        data.publish();
        if (canCounter) repel(player, attacker, 30);
        soundWorld(player, CharaSounds.BLOCK);
        CharaPackets.fx(player, CharaPackets.FxType.BLOCK, player.getEyePosition().add(player.getLookAngle().scale(.85)));
        if (!canCounter) return true;
        boolean countered = CharaMeta.counter(player, attacker, data);
        if (!countered) data.narrate(player, "parry", attacker.getScoreboardName());
        CharaReplay.parry(player, attacker, countered);
        return true;
    }

    static void repel(Player victim, Player attacker, int duration) {
        attacker.addEffect(new MobEffectInstance(MobEffects.GLOWING, duration, 0, false, false));
        var away = attacker.position().subtract(victim.position()).normalize().scale(.65);
        attacker.push(away.x, .18, away.z);
        attacker.hurtMarked = true;
    }

    static int shieldCount(Player target) {
        var armor = SREArmorPlayerComponent.KEY.get(target);
        var wizard = RoleData.getNullable(WizardRoleData.class, target);
        return armor.getPermanentArmor() + armor.getTimedArmorCount()
                + SREWeakArmorPlayerComponent.KEY.get(target).getWeakArmor()
                + (wizard != null && wizard.potionShieldTicks > 0 ? 1 : 0)
                + (SREPlayerPsychoComponent.KEY.get(target).getArmour() > 0 ? 1 : 0);
    }

    static boolean breakShield(Player target, ServerPlayer owner) {
        var armor = SREArmorPlayerComponent.KEY.get(target);
        if (armor.getPermanentArmor() > 0) {
            armor.setArmor(armor.getPermanentArmor() - 1, false);
        } else if (armor.getTimedArmorCount() > 0) {
            armor.removeArmor();
        } else {
            var wizard = RoleData.getNullable(WizardRoleData.class, target);
            if (wizard != null && wizard.potionShieldTicks > 0) {
                wizard.potionShieldTicks = 0;
                armor.setPotionShield(false);
                wizard.sync();
            } else {
                var weak = SREWeakArmorPlayerComponent.KEY.get(target);
                if (weak.getWeakArmor() > 0) weak.consumeWeakArmor();
                else {
                    var psycho = SREPlayerPsychoComponent.KEY.get(target);
                    if (psycho.getArmour() <= 0) return false;
                    psycho.setArmour(0);
                }
            }
        }
        OnShieldBroken.EVENT.invoker().onShieldBroken(target, owner);
        return true;
    }

    public static boolean canStab(ServerPlayer owner, net.minecraft.world.entity.Entity target) {
        var data = data(owner);
        long now = owner.level().getGameTime();
        return data != null && data.level > 1 && data.stabUntil > now && data.knifeAt <= now && active(owner)
                && !CharaMeta.disarmed(owner) && target != null && target != owner && owner.hasLineOfSight(target)
                && CharaItems.awakened(owner.getMainHandItem());
    }

    public static boolean knifeImpact(Player attacker, Player victim) {
        var data = data(attacker);
        return data != null && data.hitTick == attacker.level().getGameTime() && victim.getUUID().equals(data.hitTarget);
    }

    public static boolean strike(ServerPlayer owner, net.minecraft.world.entity.Entity target) {
        var data = data(owner);
        if (data == null) return false;
        data.stabUntil = 0;
        int base = GameConstants.ITEM_COOLDOWNS.getOrDefault(io.wifi.starrailexpress.index.TMMItems.KNIFE, 600);
        int cooldown = Math.max(Math.round(base * .60F), Math.round(base * .75F) - data.level / 6 * 20);
        boolean crit = data.crit;
        if (target instanceof Player victim) {
            if (parry(victim, owner) || CharaMeta.dodge(victim, owner)) {
                if (CharaMeta.isGenocideOwner(owner)) recoverKnife(owner, data, owner.level().getGameTime());
                else data.knifeAt = owner.level().getGameTime() + 80;
                return false;
            }
            if (data.level <= 18 && victim instanceof ServerPlayer hit) CharaMeta.flashVessel(hit, owner);
            if (CharaMeta.consumeVulnerable(owner.level(), victim)) crit = true;
            data.crit = crit;
            data.pendingCritBreak = crit;
            data.hitTick = owner.level().getGameTime();
            data.hitTarget = victim.getUUID();
        }
        data.whiffStreak = 0;
        if (CharaMeta.isGenocideOwner(owner)) cooldown = crit ? 80 : 140;
        else if (crit) cooldown = Math.max(240, cooldown - 100);
        data.knifeAt = owner.level().getGameTime() + cooldown;
        owner.getCooldowns().addCooldown(CharaItems.KNIFE, cooldown);
        owner.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(), CharaSounds.DAMAGE,
                SoundSource.PLAYERS, 1F, crit ? 1.08F : 1F);
        CharaPackets.fx(owner, crit ? CharaPackets.FxType.KNIFE_CRIT : CharaPackets.FxType.KNIFE_HIT,
                target.position().add(0, target.getBbHeight() * .6, 0));
        if (crit) data.later(17, () -> CharaPackets.say(owner, "crit"));
        return true;
    }

    @Override public boolean onUseKnifeHit(Player player, Player target) {
        if (!player.getMainHandItem().is(CharaItems.KNIFE)) return true;
        return player instanceof ServerPlayer owner && GameUtils.isPlayerAliveAndSurvival(target)
                && canStab(owner, target) && strike(owner, target);
    }

    @Override public InteractionResult onDropItem(Player player, net.minecraft.world.item.ItemStack stack) {
        return CharaItems.bound(stack) ? InteractionResult.FAIL : super.onDropItem(player, stack);
    }

    static void tell(ServerPlayer player, String key) {
        CharaPackets.say(player, key);
    }

    private static void recoverKnife(ServerPlayer owner, CharaRoleData data, long impact) {
        data.knifeAt = impact + 50;
        int remaining = (int) (data.knifeAt - owner.level().getGameTime());
        if (remaining > 0) owner.getCooldowns().addCooldown(CharaItems.KNIFE, remaining);
    }

    static boolean canAbsorb(ServerPlayer p, PlayerBodyEntity body) {
        return !RefugeeComponent.KEY.get(p.level()).isAnyRevivals && p.distanceToSqr(body) <= 9 && senseBody(p, body);
    }

    /** 堕落后按 LV 分档的灵魂尸体感知半径（实际吸收距离仍固定 3 格）。 */
    public static int corpseSenseRange(int lv) {
        return lv >= 13 ? 36 : lv >= 7 ? 28 : 22;
    }

    static boolean senseBody(ServerPlayer p, PlayerBodyEntity body) {
        var c = body.getComponent();
        var data = data(p);
        return data != null && data.level > 1 && data.level < 19 && data.absorbedSouls < 30
                && data.souls < data.threshold - 1 && !body.isRemoved() && !body.isNonInteractable() && p.level() == body.level()
                && p.distanceToSqr(body) <= (double) corpseSenseRange(data.level) * corpseSenseRange(data.level)
                && !c.isFakeBody && !c.vultured && !c.isAshen() && !p.getUUID().equals(c.getKillerUuid())
                && !body.getTags().contains("noellesroles.chara_drained");
    }

    static void each(ServerLevel level, Consumer<ServerPlayer> action) {
        for (var p : level.players()) {
            try {
                action.accept(p);
            } catch (RuntimeException | LinkageError e) {
                Noellesroles.LOGGER.warn("Chara {}", p.getUUID(), e);
            }
        }
    }

    private static void cleanup(Player p) {
        var d = RoleData.getNullable(CharaRoleData.class, p);
        if (d != null) d.clearStar();
    }

    public static boolean isGenocideActive(Player player) {
        if (player instanceof ServerPlayer sp) return CharaMeta.isGenocideOwner(sp);
        var d = data(player);
        return d != null && d.judgementActive;
    }

    public static void onRefugeePendingDeath(ServerPlayer player) {
        var d = data(player);
        if (d != null && !d.refugeeHijack) CharaMeta.onNativeCharaRefugeeDeath(player, d);
    }

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer player)) return true;
            var attacker = source.getEntity();
            if (attacker instanceof Player sourcePlayer && CharaMeta.isPacified(player.level(), sourcePlayer)) return false;
            var data = data(player);
            if (data == null) return true;
            if (data.bond != null && attacker != player) {
                if (attacker != null) data.saveExposedUntil = player.level().getGameTime() + 4;
                data.cancelBond(player, true, "bond_broken");
            }
            if (!(attacker instanceof Player sourcePlayer)) return true;
            if (data.safeUntil > player.level().getGameTime()) return false;
            return !(source.is(DamageTypeTags.IS_PROJECTILE) || sourcePlayer.getMainHandItem().getItem()
                    instanceof io.wifi.starrailexpress.content.item.KnifeItem) || !parry(player, sourcePlayer);
        });
        AllowPlayerDeathWithKiller.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, CHARA_CRIT_BREAK_PHASE);
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> {
            var data = data(victim);
            if (victim instanceof ServerPlayer player && killer != null && killer != player && data != null
                    && (data.bond != null || player.level().getGameTime() <= data.saveExposedUntil)) {
                data.saveExposedUntil = player.level().getGameTime() + 4;
                data.cancelBond(player, true, "bond_broken");
                var armor = SREArmorPlayerComponent.KEY.get(player);
                armor.breakPermanentArmor();
                armor.clearTimedArmor();
                var weak = SREWeakArmorPlayerComponent.KEY.get(player);
                weak.removeWeakArmor(weak.getWeakArmor());
                var psycho = SREPlayerPsychoComponent.KEY.get(player);
                if (psycho.getArmour() > 0) psycho.setArmour(0);
                return true;
            }
            if (data == null || bypassHealth(victim, reason)) return true;
            // 毒发只回调一次，普通受击保护不能吞掉这次伤害。
            if (reason.getPath().equals("poison")) return true;
            if (parry(victim, killer, explosion(reason.getPath()))) return false;
            return data.safeUntil <= victim.level().getGameTime();
        });
        // 仅在所有 AllowPlayerDeathWithKiller 拦截均放行后才执行暴击额外破盾，避免无敌/免疫目标被白拆盾。
        AllowPlayerDeathWithKiller.EVENT.register(CHARA_CRIT_BREAK_PHASE, (victim, killer, reason) -> {
            if (killer instanceof ServerPlayer owner && knifeImpact(owner, victim)) {
                var ownerData = data(owner);
                if (ownerData != null && ownerData.pendingCritBreak) {
                    ownerData.pendingCritBreak = false;
                    breakShield(victim, owner);
                }
            }
            return true;
        });
        OnShieldBroken.EVENT.register((victim, attacker) -> {
            if (!(attacker instanceof ServerPlayer owner) || !knifeImpact(owner, victim)) return;
            var data = data(owner);
            if (data.shieldTick == data.hitTick) return;
            data.shieldTick = data.hitTick;
            // 暴击可能先破盾再击杀，下一刻确认存活，冷却仍从命中时算起。
            long impact = data.hitTick;
            data.later(1, () -> {
                if (data.hitTick == impact && data.knifeAt > impact + 50 && CharaMeta.isGenocideOwner(owner)
                        && GameUtils.isPlayerAliveAndSurvival(victim)) recoverKnife(owner, data, impact);
            });
            data.later(4, () -> {
                if (victim.level() == owner.level() && GameUtils.isPlayerAliveAndSurvival(victim)) {
                    sound(owner, CharaSounds.HEART_CRACK);
                    if (victim instanceof ServerPlayer target) sound(target, CharaSounds.HEART_CRACK);
                }
            });
        });
        AfterShieldAllowPlayerDeathWithKiller.EVENT.addPhaseOrdering(CHARA_WARD_PHASE, Event.DEFAULT_PHASE);
        AfterShieldAllowPlayerDeathWithKiller.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, CHARA_REFUSE_PHASE);
        AfterShieldAllowPlayerDeathWithKiller.EVENT.addPhaseOrdering(CHARA_REFUSE_PHASE, CHARA_HP_PHASE);
        // CharaMeta 的死亡回调会清理印记，赏金必须先结算。
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> {
            if (!(killer instanceof ServerPlayer p) || p == victim
                    || !CharaMeta.isPreyMarkedBy(p.level(), p.getUUID(), victim.getUUID())) return;
            var d = data(p);
            if (d == null || d.erased || RefugeeComponent.KEY.get(p.level()).isAnyRevivals) return;
            SREPlayerShopComponent.KEY.get(p).addToBalance(20, MoneyFlow.IncomeType.SKILL);
            long now = p.level().getGameTime();
            if (d.knifeAt > now) {
                int remaining = (int) ((d.knifeAt - now) / 2);
                d.knifeAt = now + remaining;
                if (remaining > 0) p.getCooldowns().addCooldown(CharaItems.KNIFE, remaining);
                else p.getCooldowns().removeCooldown(CharaItems.KNIFE);
            }
            d.gain(p, 5);
            d.later(8, () -> CharaPackets.say(p, "gcheck_bounty", victim.getScoreboardName()));
            CharaReplay.huntBounty(p, victim);
        });
        CharaCrossRole.register();
        CharaMeta.register();
        CharaSave.register();
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register(CHARA_HP_PHASE, CharaRole::allowDeath);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                CharaArchiveSavedData.get(server.overworld()).sync(handler.player, CharaPackets.SyncReason.JOIN));
        OnGameEnd.EVENT.register((level, game) -> {
            try {
                CharaArchiveSavedData.get(level).finish(level, game);
            } catch (RuntimeException | LinkageError e) {
                Noellesroles.LOGGER.warn("Chara 跨局档案结算失败", e);
            }
        });
        OnDeathWithBody.EVENT.register((victim, killer, reason, body) -> {
            var d = data(killer);
            if (d != null && d.level >= 7 && body != null && !body.getComponent().isAshen())
                body.setDeathReason("noellesroles:chara_overwrite");
        });
        RoleSkill.register(ModRoles.CHARA,
                RoleSkill.skill(Noellesroles.id("chara_save"), "skill.noellesroles.chara.save",
                        ctx -> CharaSave.use(ctx.player(), ctx.player().isShiftKeyDown())).noCastCCA(true).build(),
                RoleSkill.skill(Noellesroles.id("chara_reset"), "skill.noellesroles.chara.reset",
                        ctx -> CharaSave.use(ctx.player(), true)).shifted(true).noCastCCA(true).build());
        OnGameStarted.EVENT.register(level -> CharaArchiveSavedData.get(level).resetRoundHijack());
        OnGameStarted.EVENT.register(level -> each(level, p -> {
            CharaArchiveSavedData.get(level).start(p);
            cleanup(p);
            var d = data(p);
            if (d != null) {
                d.scaleToRound();
                CharaMeta.noteChara(p);
                d.equip();
                d.publish();
                if (CharaMeta.consumeCommandForced(p.getUUID())) {
                    d.later(55, () -> CharaPackets.say(p, "meta.cmd_force_start"));
                }
            }
        }));
        OnGameTrueStarted.EVENT.register(level -> each(level, p -> {
            var d = data(p);
            if (d != null) {
                d.scaleToRound();
                CharaMeta.noteChara(p);
                d.equip();
                d.publish();
                if (CharaMeta.consumeCommandForced(p.getUUID())) {
                    d.later(55, () -> CharaPackets.say(p, "meta.cmd_force_start"));
                }
            }
        }));
        OnGameEnd.EVENT.register((level, game) -> {
            CharaMeta.clearAllCommandForced();
            var end = io.wifi.starrailexpress.cca.SREGameRoundEndComponent.KEY.get(level);
            var peacefulPlayers = new java.util.HashSet<java.util.UUID>();
            each(level, p -> {
                var d = data(p);
                if (d != null && peaceful(p, d, end.getWinStatus())) peacefulPlayers.add(p.getUUID());
            });
            if (!peacefulPlayers.isEmpty()) {
                var tag = new net.minecraft.nbt.CompoundTag();
                tag.putBoolean("pacifistMusic", true);
                each(level, viewer -> {
                    if (peacefulPlayers.contains(viewer.getUUID()) || game.isInnocent(viewer)
                            || GameUtils.isPlayerAliveAndSurvival(viewer) && CharaMeta.wasPacified(level, viewer))
                        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(viewer, new CharaPackets.State(tag));
                });
            }
            boolean erasedRound = end.getWinStatus() == WinStatus.CUSTOM && CharaReplay.isErasedWinner(end.CustomWinnerID);
            boolean looseEndWin = end.getWinStatus() == WinStatus.LOOSE_END
                    || end.getWinStatus() == WinStatus.CUSTOM && "loose_end".equals(end.CustomWinnerID);
            boolean[] metaNoteRecorded = {false};
            each(level, p -> {
                cleanup(p);
                if (looseEndWin && CharaMeta.wasNativeCharaRevivedAsLooseEnd(level, p.getUUID())
                        && (end.CustomWinnerPlayers != null && !end.CustomWinnerPlayers.isEmpty()
                                ? end.CustomWinnerPlayers.contains(p.getUUID()) : ModRoles.isLooseEndVariant(game.getRole(p)))) {
                    CharaPackets.say(p, "lobby_chara_refugee_win");
                }
                var d = data(p);
                if (d == null) return;
                boolean peace = peacefulPlayers.contains(p.getUUID());
                if (peace) CharaArchiveSavedData.get(level).recordPeaceRun(p);
                boolean erased = erasedRound && end.CustomWinnerPlayers.contains(p.getUUID());
                if (!metaNoteRecorded[0] && (erasedRound ? erased : peacefulPlayers.isEmpty() || peace)) {
                    metaNoteRecorded[0] = CharaReplay.recordRoundMetaNote(level, d, erased, peace);
                }
                CharaPackets.say(p, d.refugeeHijack ? erased ? "lobby_hijack_win" : d.timeoutLoss ? "lobby_hijack_timeout" : "lobby_hijack_repel" : d.timeoutLoss ? "lobby_timeout" : erased ? "lobby_win" : peace ? "lobby_peace" : d.judgeLoss ? "lobby_judge_loss"
                        : d.level == 1 ? "lobby_peace_loss" : "lobby_loss");
                if (peace && !d.peaceShown) {
                    d.peaceShown = true;
                    CharaPackets.play(p, CharaPackets.Scene.PEACE);
                }
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            CharaMeta.clearCommandForced(handler.player.getUUID());
            cleanup(handler.player);
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> {
            if (org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager.isInDuel(player.getUUID())
                    || from != to && (from == org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager.CUSTOM_LEVEL
                    || to == org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager.CUSTOM_LEVEL)) return;
            cleanup(player);
        });
        AllowPlayerWin.EVENT.register((level, player, role, status, end, game) -> {
            if (CharaMeta.wasPacified(level, player))
                return status.isInnocentWin() ? TrueFalseResult.TRUE : TrueFalseResult.FALSE;
            if (!(role instanceof CharaRole)) return TrueFalseResult.PASS;
            var d = data(player);
            return d != null && (peaceful(player, d, status) || status == WinStatus.CUSTOM
                    && d.level == 20 && "chara".equals(end.CustomWinnerID))
                    ? TrueFalseResult.TRUE : TrueFalseResult.FALSE;
        });
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> {
            var victimData = data(victim);
            if (victimData != null && reason != null && "chara_genocide_timeout".equals(reason.getPath())) victimData.timeoutLoss = true;
            cleanup(victim);
            if (!(killer instanceof ServerPlayer p) || victim == p) return;
            CharaMeta.markRecentKill(p.serverLevel(), p.getUUID(), 360);
            var d = data(p);
            if (d != null && !d.erased && CharaMeta.isGenocideOwner(p)) {
                d.hp = Math.min(d.maxHp, d.hp + 20);
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 0));
                d.publish();
            }
            CharaMeta.onNativeCharaLooseEndKill(p);
            if (RefugeeComponent.KEY.get(p.level()).isAnyRevivals) return;
            boolean rival = false;
            try {
                if (victim instanceof ServerPlayer sp && data(sp) != null)
                    CharaArchiveSavedData.get(sp.serverLevel()).killed(sp, p);
                if (d != null) rival = CharaArchiveSavedData.get(p.serverLevel()).nemesis(p, victim.getUUID());
            } catch (RuntimeException | LinkageError e) {
                Noellesroles.LOGGER.warn("Chara 宿敌记录失败 {}", p.getUUID(), e);
            }
            if (d == null) return;
            if (d.erased) return;
            int oldPreyCount = 0;
            if (victim instanceof ServerPlayer spVictim) {
                try {
                    oldPreyCount = CharaArchiveSavedData.get(p.serverLevel()).recordCharaKill(p, spVictim);
                } catch (RuntimeException | LinkageError e) {
                    Noellesroles.LOGGER.warn("Chara 猎物记录失败 {}", p.getUUID(), e);
                }
            }
            SREPlayerShopComponent.KEY.get(p).addToBalance(rival ? RIVAL_KILL_COINS : KILL_COINS, MoneyFlow.IncomeType.KILL);
            d.kills++;
            d.fall(p);
            d.gain(p, rival ? 25 : 20);
            if (!d.crit || !knifeImpact(p, victim)) {
                int preyCount = oldPreyCount;
                String stage = d.level < 7 ? "kill_early" : d.level < 13 ? "kill_mid" : "kill_late";
                d.later(17, () -> {
                    if (preyCount >= 3) d.narrate(p, "kill_old_prey", victim.getScoreboardName(), preyCount);
                    else d.narrate(p, stage, victim.getScoreboardName());
                });
            }
        });
        AttackEntityCallback.EVENT.register((p, world, hand, entity, hit) -> {
            if (CharaMeta.isPacified(world, p) && entity instanceof Player) return InteractionResult.FAIL;
            if (entity instanceof SaveStarEntity star) {
                if (p instanceof ServerPlayer sp) star.warnBreakMethod(sp);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((p, world, hand, entity, hit) -> {
            if (entity instanceof PlayerBodyEntity && p instanceof ServerPlayer sp && GameUtils.isPlayerAliveAndSurvival(sp))
                CharaMeta.markRecentBody(sp.serverLevel(), sp.getUUID(), 400);
            if (entity instanceof SaveStarEntity star) {
                // Fabric 在原版旁观判定之前触发回调，FAIL 才会同时阻止挥手和发包。
                if (p.isSpectator()) return InteractionResult.FAIL;
                if (p instanceof ServerPlayer owner && data(p) != null && data(p).star == star) CharaSave.inspect(owner);
                return InteractionResult.SUCCESS;
            }
            if (entity instanceof Player && p.getItemInHand(hand).is(CharaItems.CUT)) {
                if (p.isShiftKeyDown()) return InteractionResult.PASS;
                if (p instanceof ServerPlayer sp) CharaItems.genocideAct(sp);
                return InteractionResult.SUCCESS;
            }
            if (entity instanceof Player && p.getItemInHand(hand).is(CharaItems.ACT)) {
                if (p.isShiftKeyDown()) return InteractionResult.PASS;
                if (p instanceof ServerPlayer sp) CharaItems.act(sp);
                return InteractionResult.SUCCESS;
            }
            if (entity instanceof PlayerBodyEntity body && p.isShiftKeyDown() && data(p) != null) {
                if (p instanceof ServerPlayer sp && active(sp) && data(p).level > 1 && canAbsorb(sp, body))
                    data(p).absorb(body);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }

    private static boolean peaceful(ServerPlayer p, CharaRoleData d, WinStatus status) {
        return status.isInnocentWin() && d.level == 1 && d.kills == 0 && (d.hopeStage >= 2 || d.pacified)
                && SREGameWorldComponent.KEY.get(p.level()).getPlayerKills(p.getUUID()) == 0;
    }

    private static boolean lastSurvivor(ServerPlayer owner) {
        for (var other : owner.serverLevel().players()) {
            if (other == owner) continue;
            try {
                if (CharaMeta.isCountedAlive(other) && !CharaMeta.isExemptRole(SREGameWorldComponent.KEY.get(owner.level()), other)) return false;
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Chara 无法判定玩家存活状态 {}", other.getUUID(), error);
                return false;
            }
        }
        return true;
    }

    @Override public WinStatus checkWin(ServerPlayer p, WinStatus status) {
        if (CharaMeta.locked(p.level())) return WinStatus.NONE;
        if (status == WinStatus.TIME || !fallen(p) || !GameUtils.isPlayerAliveAndSurvival(p)) return WinStatus.NOT_MODIFY;
        if (status != WinStatus.KILLERS && status != WinStatus.PASSENGERS && status != WinStatus.NONE)
            return WinStatus.NOT_MODIFY;
        if (RefugeeComponent.KEY.get(p.level()).isAnyRevivals) return WinStatus.NOT_MODIFY;
        if (lastSurvivor(p)) {
            var d = data(p);
            int previous = d.level;
            d.changeLevel(20);
            CharaMeta.advance(p, d, previous);
            d.publish();
            return WinStatus.NONE;
        }
        return status == WinStatus.NONE ? WinStatus.NOT_MODIFY : WinStatus.NONE;
    }
}
