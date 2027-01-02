package org.agmas.noellesroles.game.roles.neutral.chara;

import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRules;
import org.agmas.noellesroles.game.roles.neutral.wanghun.BloodScytheItem;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WraithStashManager;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.anticheat.ClickAntiCheat;
import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostActions;
import org.agmas.noellesroles.game.roles.killer.nostalgist.NostalgistPlayerComponent;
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
import java.util.UUID;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole;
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
    static final int ABSORB_CAP = CharaRoleData.ABSORB_EXP_CAP;
    public static final int BASE_MAX_SPRINT_TIME = (int) (TMMRoles.CIVILIAN.getMaxSprintTime() * 2.5);

    static final ResourceLocation CHARA_CRIT_BREAK_PHASE = Noellesroles.id("chara_crit_break");
    static final ResourceLocation CHARA_WARD_PHASE = Noellesroles.id("chara_ward");
    public static final ResourceLocation CHARA_HP_PHASE = Noellesroles.id("chara_hp");
    public static final ResourceLocation CHARA_REFUSE_PHASE = Noellesroles.id("chara_refuse");
    public CharaRole() {
        super(Noellesroles.id("chara"), 0xED2539, false, false, MoodType.FAKE,
                BASE_MAX_SPRINT_TIME, true);
        setMaxSprintTime(player -> isGenocideActive(player) ? Integer.MAX_VALUE : BASE_MAX_SPRINT_TIME);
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

    /** 亡魂虫洞结束后固定扣十点虚拟生命；返回是否需要结算真正死亡。 */
    public static boolean takeWanghunImpaleDamage(ServerPlayer target, ServerPlayer attacker) {
        var d = data(target);
        if (d == null || d.level < 2) return false;
        d.hp = Math.max(0, d.hp - 10);
        d.publish();
        sound(target, CharaSounds.HEART_CRACK);
        if (d.hp == 0) return true;
        d.safeUntil = target.level().getGameTime() + 25;
        CharaPackets.play(target, CharaPackets.Scene.REFUSE_LITE);
        CharaPackets.say(target, "hurt_low", d.hp);
        CharaCrossRole.onCharaDamagedBy(target, attacker);
        return false;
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
        return !org.agmas.noellesroles.content.item.HandCuffsItem.hasHandCuff(p) && loadAllowed(p, false);
    }

    static boolean loadAllowed(ServerPlayer p, boolean belly) {
        var game = SREGameWorldComponent.KEY.get(p.level());
        return p.isAlive() && !p.hasDisconnected() && game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && (game.isSkillAvailable || RefugeeComponent.allowsCombat(p))
                && !blocked(p) && !p.hasEffect(ModEffects.SAFE_TIME)
                && (!p.hasEffect(ModEffects.MOVE_BANED) || belly && WraithStashManager.isStashed(p))
                && !ModEffects.isInAnyDomain(p)
                && (belly ? p.isSpectator() && !p.hasEffect(ModEffects.GHOST_CURSE)
                        && !p.hasEffect(ModEffects.OTHERWORLD_AURA) && !p.hasEffect(ModEffects.TAROT_ASSEMBLY)
                        && org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager.isStashedAlive(p)
                        : GameUtils.isPlayerAliveAndSurvival(p) && !p.hasEffect(ModEffects.USED_BANED)
                            && !p.hasEffect(ModEffects.SKILL_BANED)
                            && !org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager.isStashed(p))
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
        if (path.equals("judgement_revolver")) return false;
        if (path.equals("poison") || explosion(path)) return !fallen(victim);
        return switch (path) {
            case "meeting", "voted_out", "void", "out_of_world", "fell_out_of_train", "fall_damage",
                    "disconnected", "timeout", "suicide", "death_afk", "black_white", "amon_usurp",
                    "backfire", "sniper_rifle_backfire", "conspiracy_backfire", "blood_judge_timeout", "stalker_execution",
                    "roulette_devil_duel", "cowboy_duel",
                    "flamethrower_burned", "ignited", "cant_swim_drowned", "drowned", "swim_in_lava",
                    "manhole_suffocation", "stalactite_impale", "boulder_crush", "log_crush", "incinerator_pushed",
                    "frozen", "thirst", "starved", "god_command", "hot_potato", "voodoo", "heart_attack",
                    "scared_to_death", "raven_body_death", "recorder_mistake", "blackout_timeout",
                    "bee_used_out_skill", "bee_worker_timeout", "pelican_digest",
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
                && psychoShields(SREPlayerPsychoComponent.KEY.get(player)) == 0 && !CharaSave.canAutoRefuse(player, data);
    }

    private static boolean judgementWeapon(String path) {
        return path.equals("judgement_revolver") || path.equals("pale_scythe") || path.equals("pale_soulfire");
    }

    static boolean isHeavyWeapon(ResourceLocation reason) {
        if (reason == null) return false;
        String path = reason.getPath();
        if (judgementWeapon(path)) return true;
        return switch (path) {
            case "chara_erase_slash", "sniper_rifle", "short_shotgun", "desert_eagle_shot", "desert_eagle",
                    "zero_one_five_shot", "execute", "dream_axe", "dream_diamond_sword",
                    "dream_mace", "strife_greatsword", "scarlet_perception_sword",
                    "yinyang_sword_aoe", "pige_sword_kill" -> true;
            default -> path.contains("sniper") || path.contains("shotgun")
                    || path.contains("deagle") || path.contains("desert_eagle");
        };
    }

    private static boolean bloodScythe(Player killer) {
        var source = WanghunRole.data(killer);
        return source != null && (source.pendingCause == WanghunRules.Cause.SCYTHE
                || BloodScytheItem.isScythe(killer.getMainHandItem()));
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
        else if (judgementWeapon(path)) damage = (data.maxHp + 1) / 2;
        else if (isHeavyWeapon(reason) || GameConstants.DeathReasons.KNIFE.equals(reason) && bloodScythe(killer))
            damage = 18 + Math.round(data.maxHp * .32F);
        else damage = 12 + Math.round(data.maxHp * .25F);
        data.hp = Math.max(0, data.hp - damage);
        data.publish();
        if (data.hp == 0) return true;
        if (!blastOrPoison && killer instanceof ServerPlayer attacker && attacker != player) {
            if (!attacker.isCreative() && !attacker.isSpectator())
                CharaMeta.round(player.serverLevel()).trackWeaponHit(attacker, path);
            CharaKillerAlerts.onContact(player, attacker, data, false);
        }
        data.safeUntil = now + 25;
        var away = killer == null || killer == player ? player.getLookAngle().reverse()
                : player.position().subtract(killer.position()).normalize();
        player.push(away.x * .3, .12, away.z * .3);
        player.hurtMarked = true;
        sound(player, CharaSounds.HEART_CRACK);
        CharaPackets.play(player, CharaPackets.Scene.REFUSE_LITE);
        CharaPackets.say(player, "hurt_low", data.hp);
        if (!blastOrPoison) CharaCrossRole.onCharaDamagedBy(player, killer);
        if (path.equals("sniper_rifle")) CharaCrossRole.sniperSurvived(player, killer);
        if (GameConstants.DeathReasons.KNIFE.equals(reason) && killer instanceof ServerPlayer attacker)
            CharaSoulEchoes.onVeteranStabbedCharaLv18(attacker, player);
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

    public static final int GUARD_TICKS = 30;

    static void guard(ServerPlayer player) {
        var data = data(player);
        long now = player.level().getGameTime();
        if (data == null || data.level < 2 || !active(player) || CharaMeta.fireBlocked(player)
                || !player.getMainHandItem().is(CharaItems.KNIFE) || !CharaItems.awakened(player.getMainHandItem())
                || player.isUsingItem() || data.chargeStartTick >= 0 || data.staggerUntil > now || data.guardUntil > now
                || data.releaseAt >= 0 && now - data.releaseAt < 5) return;
        if (data.guardReady > now) {
            player.displayClientMessage(Component.translatable("hud.noellesroles.chara.block", (data.guardReady - now + 19) / 20)
                    .withStyle(style -> style.withFont(Noellesroles.id("ut_pixel"))), true);
            return;
        }
        // 选择弹反就放弃追刀。按错过追刀的规则结算，成功格挡仍可刷新。
        if (data.riposteActive) {
            ensureKnifeCooldown(player, data, data.ripostePendingCd);
            data.clearRiposte();
        }
        if (data.stabUntil != 0) data.finishWhiff(player);
        data.guardUntil = now + GUARD_TICKS;
        CharaPackets.knifeAction(player, "guard", GUARD_TICKS);
        data.guardReady = now + (CharaMeta.isGenocideOwner(player) ? 200 : 360);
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
        if (data == null || data.guardUntil <= player.level().getGameTime() || !active(player) || CharaMeta.fireBlocked(player)
                || !player.getMainHandItem().is(CharaItems.KNIFE) || !CharaItems.awakened(player.getMainHandItem())) return false;
        data.guardUntil = 0;
        // 无来源爆炸也能成功格挡，只是没有可被反击的攻击者。
        data.knifeAt = 0;
        player.getCooldowns().removeCooldown(CharaItems.KNIFE);
        boolean scythe = !blast && attacker instanceof ServerPlayer && bloodScythe(attacker);
        boolean shot = canCounter && !scythe && (CharaItems.gun(attacker.getMainHandItem()) || CharaItems.gun(attacker.getOffhandItem()));
        CharaPackets.knifeAction(player, shot ? "deflect" : "parry", 10);
        if (canCounter) repel(player, attacker, 40);
        soundWorld(player, CharaSounds.BLOCK);
        CharaPackets.fx(player, shot || scythe ? CharaPackets.FxType.DEFLECT : CharaPackets.FxType.BLOCK, player.getEyePosition().add(player.getLookAngle().scale(.85)));
        boolean countered = canCounter && CharaMeta.counter(player, attacker, data);
        if (scythe) CharaCrossRole.parryWanghun(player, (ServerPlayer) attacker, countered);
        if (canCounter && attacker instanceof ServerPlayer sp) CharaKillerAlerts.onContact(player, sp, data, true);
        data.parryStreak++;
        data.maxParryStreak = Math.max(data.maxParryStreak, data.parryStreak);
        data.publish();
        if (!countered && !scythe) {
            if (data.parryStreak >= 2) CharaPackets.say(player, "parry_streak");
            else if (canCounter) data.narrate(player, shot ? "deflect" : "parry", attacker.getScoreboardName());
        }
        if (canCounter) CharaReplay.parry(player, attacker, countered);
        return true;
    }

    static void repel(Player victim, Player attacker, int duration) {
        attacker.addEffect(new MobEffectInstance(MobEffects.GLOWING, duration, 0, false, false));
        var away = attacker.position().subtract(victim.position()).normalize().scale(.65);
        attacker.push(away.x, .18, away.z);
        attacker.hurtMarked = true;
    }

    // 疯狂组件即使从未启动也默认存着一层护甲，只有倒计时生效时才能抵挡伤害。
    private static int psychoShields(SREPlayerPsychoComponent psycho) {
        return psycho.getPsychoTicks() > 0 ? Math.max(0, psycho.getArmour()) : 0;
    }

    static int shieldCount(Player target) {
        var armor = SREArmorPlayerComponent.KEY.get(target);
        return armor.getArmor() + SREWeakArmorPlayerComponent.KEY.get(target).getWeakArmor()
                + psychoShields(SREPlayerPsychoComponent.KEY.get(target));
    }

    public static boolean critBreak(Player victim, Player killer, ResourceLocation reason) {
        if (GameConstants.DeathReasons.KNIFE.equals(reason) && killer instanceof ServerPlayer owner && knifeImpact(owner, victim)) {
            var ownerData = data(owner);
            if (ownerData != null) ownerData.notebook.strike(owner, victim);
            if (ownerData != null && ownerData.pendingCritBreak) {
                ownerData.pendingCritBreak = false;
                breakShield(victim, owner, reason);
            }
        }
        return true;
    }

    static boolean breakShield(Player target, ServerPlayer owner, @Nullable ResourceLocation reason) {
        var armor = SREArmorPlayerComponent.KEY.get(target);
        if (armor.getPermanentArmor() > 0) {
            armor.setArmor(armor.getPermanentArmor() - 1, false);
        } else if (armor.getTimedArmorCount() > 0) {
            armor.removeArmor();
        } else {
            var wizard = RoleData.getNullable(WizardRoleData.class, target);
            if (armor.hasPotionShield()) {
                armor.setPotionShield(false);
                if (wizard != null) {
                    wizard.potionShieldTicks = 0;
                    wizard.sync();
                }
            } else {
                var weak = SREWeakArmorPlayerComponent.KEY.get(target);
                if (reason == null ? weak.getWeakArmor() > 0 : weak.canBlockDeathReason(reason)) weak.consumeWeakArmor();
                else {
                    var psycho = SREPlayerPsychoComponent.KEY.get(target);
                    int layers = psychoShields(psycho);
                    if (layers == 0) return false;
                    psycho.setArmour(layers - 1);
                }
            }
        }
        OnShieldBroken.EVENT.invoker().onShieldBroken(target, owner);
        return true;
    }

    static void receiveStab(CharaPackets.Stab msg, ServerPlayNetworking.Context context) {
        var owner = context.player();
        var d = data(owner);
        long now = owner.level().getGameTime();
        if (d == null || d.level < 2 || d.releaseAt < 0 || now < d.releaseAt || now - d.releaseAt >= 5 || msg.ticks() < 8
                || msg.ticks() > CharaItems.KNIFE_RETURN_END_TICKS || !owner.getMainHandItem().is(CharaItems.KNIFE)
                || !CharaItems.awakened(owner.getMainHandItem()) || !active(owner) || CharaMeta.disarmed(owner)
                || d.knifeAt > now || !Float.isFinite(msg.yaw()) || !(Math.abs(msg.pitch()) <= 90)) return;
        long released = d.releaseAt;
        d.releaseAt = -1;
        boolean early = d.releaseTicks < 8;
        if (Math.abs(d.releaseTicks - msg.ticks()) <= 1) d.releaseTicks = msg.ticks();
        if (d.releaseTicks < 8) return;
        d.stabUntil = released + 5;
        if (early) owner.getCooldowns().addCooldown(CharaItems.KNIFE, (int) (released + 80 - now));
        var entity = owner.serverLevel().getEntity(msg.target());
        d.crit = CharaItems.isPerfectWindow(d.releaseTicks, isWidenedTarget(owner, entity))
                || entity instanceof Player victim && CharaMeta.isVulnerable(owner.level(), victim);
        CharaPackets.knifeAction(owner, d.crit ? "perfect" : "stab", d.crit ? 10 : 7);
        try {
            resolveStab(owner, d, entity, msg, context, released);
        } finally {
            // 没有结算到目标时立刻锁住本刀，防止旧刺击包在空刀提示前再次选人。
            if (d.stabUntil != 0) d.knifeAt = released + 80;
        }
    }

    private static void resolveStab(ServerPlayer owner, CharaRoleData d, Entity entity, CharaPackets.Stab msg,
                                    ServerPlayNetworking.Context context, long released) {
        if (entity == null || entity == owner || !d.knifeTrace.accepts(owner, entity,
                Vec3.directionFromRotation(msg.pitch(), msg.yaw()), CharaCombatTrace.knifeRange(entity, d.crit), released)) return;
        if (!(entity instanceof ServerPlayer target)) {
            // 假人、幻影、无人机等仍走各自的破坏和耐久回调。
            d.delegatedTarget = entity.getId();
            try {
                new KnifeStabPayload.Receiver().receive(new KnifeStabPayload(msg.target()), context);
            } finally {
                d.delegatedTarget = -1;
            }
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(target) || ClickAntiCheat.isLocked(owner)
                || !SackGhostActions.allowAttack(owner)) return;
        var nostalgia = NostalgistPlayerComponent.KEY.maybeGet(target).orElse(null);
        if (nostalgia != null && nostalgia.isActiveBackWorld()
                && !CharaMeta.isGenocideOverwrite(owner, target, GameConstants.DeathReasons.KNIFE)) return;
        if (!strike(owner, target)) return;
        GameUtils.killPlayer(target, true, owner, GameConstants.DeathReasons.KNIFE);
        owner.swing(InteractionHand.MAIN_HAND);
    }

    public static boolean canStab(ServerPlayer owner, Entity target) {
        var data = data(owner);
        long now = owner.level().getGameTime();
        return data != null && data.level > 1 && data.stabUntil > now && data.knifeAt <= now && active(owner)
                && !CharaMeta.disarmed(owner) && target != null && target != owner && data.delegatedTarget == target.getId()
                && CharaItems.awakened(owner.getMainHandItem());
    }

    public static boolean knifeImpact(Player attacker, Player victim) {
        var data = data(attacker);
        return data != null && data.hitTick == attacker.level().getGameTime() && victim.getUUID().equals(data.hitTarget);
    }

    static boolean isWidenedTarget(ServerPlayer owner, @Nullable Entity target) {
        var d = data(owner);
        var level = owner.level();
        return d != null && (d.isFrenzyActive(level.getGameTime()) || d.level >= 7 && target instanceof Player victim
                && (CharaMeta.isPreyMarkedBy(level, owner.getUUID(), victim.getUUID())
                || CharaMeta.isAnySlotBroken(level, victim) || CharaMeta.isVulnerable(level, victim)));
    }

    public static boolean isPerfectStabReach(ServerPlayer owner, ServerPlayer target) {
        var d = data(owner);
        return d != null && d.stabUntil > owner.level().getGameTime()
                && (CharaItems.isPerfectWindow(d.releaseTicks, isWidenedTarget(owner, target))
                || CharaMeta.isVulnerable(owner.level(), target));
    }

    private static void lunge(ServerPlayer owner, Entity target) {
        var dir = target.position().subtract(owner.position()).multiply(1, 0, 1);
        if (dir.lengthSqr() > .04) step(owner, dir.normalize().scale(dir.length() < 1.1 ? .32 : .56));
    }

    private static void step(ServerPlayer owner, Vec3 dir) {
        owner.setDeltaMovement(dir.x, Math.max(owner.getDeltaMovement().y, .06), dir.z);
        owner.hurtMarked = true;
        owner.fallDistance = 0;
    }

    static void knifeCooldown(ServerPlayer owner, CharaRoleData data, int ticks) {
        data.knifeAt = owner.level().getGameTime() + ticks;
        owner.getCooldowns().addCooldown(CharaItems.KNIFE, ticks);
    }

    static void ensureKnifeCooldown(ServerPlayer owner, CharaRoleData data, int minimum) {
        // 松手后先写物品冷却，刺击包未到时职业计时可能仍为零。失手不能缩短任何一边。
        var cooldowns = owner.getCooldowns();
        var entry = cooldowns.cooldowns.get(CharaItems.KNIFE);
        int remaining = entry == null ? 0 : entry.endTime - cooldowns.tickCount;
        long now = owner.level().getGameTime();
        data.knifeAt = Math.max(data.knifeAt, now + Math.max(minimum, remaining));
        if (data.knifeAt > now + remaining) cooldowns.addCooldown(CharaItems.KNIFE, (int) (data.knifeAt - now));
    }

    public static boolean isRiposteImpact(Player attacker, Player victim) {
        var data = data(attacker);
        return data != null && data.lastHitRiposte && data.hitTick == attacker.level().getGameTime()
                && victim.getUUID().equals(data.hitTarget);
    }

    public static boolean strike(ServerPlayer owner, Entity target) {
        var data = data(owner);
        if (data == null) return false;
        long now = owner.level().getGameTime();
        data.stabUntil = 0;
        data.releaseAt = -1;
        boolean vulnerable = target instanceof Player victim && CharaMeta.isVulnerable(owner.level(), victim);
        boolean perfect = data.crit;
        boolean genocide = CharaMeta.isGenocideOwner(owner);
        if (target instanceof Player victim) {
            if (victim instanceof ServerPlayer hit) CharaCrossRole.encounter(owner, hit);
            if (parry(victim, owner)) {
                knifeCooldown(owner, data, genocide ? 50 : 80);
                return false;
            }
            if (vulnerable) CharaMeta.consumeVulnerable(owner.level(), victim);
            if (CharaMeta.dodge(victim, owner)) {
                if (data.level >= 7 && perfect && victim instanceof ServerPlayer hit)
                    armRiposte(owner, data, hit, genocide ? 40 : 60);
                else knifeCooldown(owner, data, genocide ? 50 : 80);
                return false;
            }
            if (genocide && victim instanceof ServerPlayer hit && CharaSoulEchoes.isSoulSafe(hit)) {
                knifeCooldown(owner, data, 50);
                CharaPackets.fx(owner, CharaPackets.FxType.BLOCK, hit.position().add(0, 1.0, 0));
                soundWorld(hit, CharaSounds.BLOCK);
                return false;
            }
            if (data.level <= 18 && victim instanceof ServerPlayer hit) CharaMeta.flashVessel(hit, owner);
        }
        data.hitPerfect = data.pendingCritBreak = perfect;
        data.lastHitRiposte = false;
        data.hitTick = now;
        data.hitTarget = target.getUUID();
        data.whiffStreak = 0;
        if (perfect) {
            lunge(owner, target);
            if (data.level >= 7 && target instanceof ServerPlayer victim) {
                // 破盾与拒死都可能发生在伤害链后段，下一刻才知道是否能追刀。
                data.later(1, () -> {
                    if (data.hitTick == now && !data.lastHitRiposte && data.knifeAt > now
                            && victim.level() == owner.level()
                            && GameUtils.isPlayerAliveAndSurvival(owner) && GameUtils.isPlayerAliveAndSurvival(victim)
                            && !victim.hasDisconnected())
                        armRiposte(owner, data, victim, CharaMeta.isGenocideOwner(owner) ? 40 : 60);
                });
            }
        } else data.perfectStreak = 0;
        int base = GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.KNIFE, 600);
        int cooldown = Math.max(Math.round(base * .60F), Math.round(base * .75F) - data.level / 6 * 20);
        if (genocide) cooldown = perfect ? 80 : 140;
        else if (perfect) cooldown = Math.max(240, cooldown - 100);
        knifeCooldown(owner, data, cooldown);
        owner.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(), CharaSounds.DAMAGE,
                SoundSource.PLAYERS, 1F, perfect ? 1.08F : 1F);
        CharaPackets.knifeAction(owner, "impact", 0);
        CharaPackets.slash(owner, !perfect ? CharaPackets.FxType.KNIFE_HIT
                        : data.releaseTicks > CharaItems.KNIFE_SWEEP_TICKS ? CharaPackets.FxType.KNIFE_RISE : CharaPackets.FxType.KNIFE_CRIT, target);
        if (perfect) data.later(17, () -> {
            if (data.hitTick == now && data.perfectStreak < 2) CharaPackets.say(owner, "crit");
        });
        return true;
    }

    private static void armRiposte(ServerPlayer owner, CharaRoleData data, ServerPlayer victim, int fallbackCd) {
        if (data.level < 7 || data.guardUntil != 0 || data.staggerUntil > owner.level().getGameTime()
                || !active(owner) || CharaMeta.disarmed(owner)) return;
        data.riposteUntil = owner.level().getGameTime() + 24;
        data.riposteTarget = victim.getUUID();
        data.ripostePendingCd = fallbackCd;
        data.riposteActive = true;
        CharaPackets.knifeAction(owner, "riposte_ready", 24);
        data.knifeAt = 0;
        owner.getCooldowns().removeCooldown(CharaItems.KNIFE);
        owner.playNotifySound(CharaSounds.UI_SELECT, SoundSource.PLAYERS, .7F, 1.35F);
        data.publish();
    }

    private static ServerPlayer riposteTarget(ServerPlayer owner, UUID preferred) {
        var aimed = CharaCombatTrace.pick(owner, e -> e instanceof ServerPlayer p
                && GameUtils.isPlayerAliveAndSurvival(p) && (CharaMeta.isGenocideOwner(owner) || RouletteDevilRole.canTarget(p)),
                e -> 4.2);
        if (aimed instanceof ServerPlayer hit) return hit;
        if (preferred != null && owner.serverLevel().getPlayerByUUID(preferred) instanceof ServerPlayer victim
                && victim != owner && victim.level() == owner.level() && GameUtils.isPlayerAliveAndSurvival(victim)
                && (CharaMeta.isGenocideOwner(owner) || RouletteDevilRole.canTarget(victim)) && owner.distanceToSqr(victim) <= 4.2 * 4.2
                && CharaCombatTrace.visible(owner, victim)
                && owner.getLookAngle().dot(victim.getEyePosition().subtract(owner.getEyePosition()).normalize()) >= .57)
            return victim;
        return null;
    }

    static void performRiposte(ServerPlayer owner) {
        var data = data(owner);
        long now = owner.level().getGameTime();
        if (data == null || !data.riposteActive || data.riposteUntil <= now || !active(owner)
                || CharaMeta.fireBlocked(owner) || ClickAntiCheat.isLocked(owner) || !SackGhostActions.allowAttack(owner)
                || !owner.getMainHandItem().is(CharaItems.KNIFE) || !CharaItems.awakened(owner.getMainHandItem())) return;
        var preferred = data.riposteTarget;
        data.clearRiposte();
        var victim = riposteTarget(owner, preferred);
        step(owner, Vec3.directionFromRotation(0, owner.getYRot()).scale(.36));
        owner.serverLevel().playSound(null, owner.getX(), owner.getY(), owner.getZ(), CharaSounds.SLASH,
                SoundSource.PLAYERS, 1F, 1.18F);
        CharaPackets.knifeAction(owner, "riposte", 10);
        data.publish();
        if (victim == null) {
            data.perfectStreak = 0;
            knifeCooldown(owner, data, 40);
            return;
        }
        CharaCrossRole.encounter(owner, victim);
        if (parry(victim, owner)) {
            knifeCooldown(owner, data, 60);
            return;
        }
        if (CharaMeta.dodge(victim, owner, false)) {
            knifeCooldown(owner, data, 40);
            CharaPackets.fx(owner, CharaPackets.FxType.BLOCK, victim.getEyePosition());
            return;
        }
        lunge(owner, victim);
        CharaPackets.knifeAction(owner, "impact", 0);
        data.crit = data.hitPerfect = data.lastHitRiposte = data.pendingCritBreak = true;
        data.hitTick = now;
        data.hitTarget = victim.getUUID();
        data.whiffStreak = 0;
        knifeCooldown(owner, data, CharaMeta.isGenocideOwner(owner) ? 70 : 160);
        owner.serverLevel().playSound(null, victim.getX(), victim.getY(), victim.getZ(), CharaSounds.HEAVY_DAMAGE,
                SoundSource.PLAYERS, .95F, 1.12F);
        CharaPackets.slash(owner, CharaPackets.FxType.KNIFE_RIPOSTE, victim);
        GameUtils.killPlayer(victim, true, owner, GameConstants.DeathReasons.KNIFE);
        owner.swing(InteractionHand.MAIN_HAND);
        if (GameUtils.isPlayerAliveAndSurvival(victim))
            data.later(12, () -> CharaPackets.say(owner, "riposte_hit"));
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

    private static void perfectKill(ServerPlayer owner, Player victim, CharaRoleData d, boolean genocide) {
        long now = owner.level().getGameTime();
        if (!genocide) owner.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 0));
        d.perfectStreak++;
        d.maxPerfectStreak = Math.max(d.maxPerfectStreak, d.perfectStreak);
        if (d.perfectStreak >= 2) d.later(16, () -> CharaPackets.say(owner, "perfect_streak"));
        if (genocide) {
            // 刀冷却压至 50 刻，连斩态持续 110 刻（5.5 秒），留出 3 秒充裕的绿区翻倍衔接窗。
            d.frenzyUntil = now + 110;
            if (d.knifeAt > now + 50) knifeCooldown(owner, d, 50);
            d.later(14, () -> CharaPackets.say(owner, "genocide_frenzy"));
        }
        if (d.level < 13) return;
        var game = SREGameWorldComponent.KEY.get(owner.level());
        boolean[] affected = {false};
        each(owner.serverLevel(), other -> {
            if (other == owner || other == victim || other.distanceToSqr(victim) > 2.6 * 2.6
                    || !GameUtils.isPlayerAliveAndSurvival(other) || CharaMeta.isExemptRole(game, other)
                    || !CharaCombatTrace.visible(victim, other)) return;
            var away = other.position().subtract(victim.position()).multiply(1, 0, 1).normalize().scale(.42);
            other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0));
            other.push(away.x, .12, away.z);
            other.hurtMarked = true;
            other.playNotifySound(CharaSounds.HEART_CRACK, SoundSource.PLAYERS, .7F, 1.05F);
            affected[0] = true;
        });
        if (affected[0]) {
            CharaPackets.fx(owner, CharaPackets.FxType.KNIFE_SHOCKWAVE, victim.position().add(0, .9, 0));
            d.later(14, () -> CharaPackets.say(owner, "shockwave_kill"));
        }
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
        return data != null && data.canGainFromBody() && !body.isRemoved() && !body.isNonInteractable() && p.level() == body.level()
                && p.distanceToSqr(body) <= (double) corpseSenseRange(data.level) * corpseSenseRange(data.level)
                && !c.isFakeBody && !c.vultured && !c.isAshen() && !p.getUUID().equals(c.getKillerUuid())
                && !body.getTags().contains("noellesroles.chara_drained");
    }

    static void each(ServerLevel level, Consumer<ServerPlayer> action) {
        each(level.players(), action);
    }

    static void each(Iterable<ServerPlayer> players, Consumer<ServerPlayer> action) {
        for (var p : players) {
            try {
                action.accept(p);
            } catch (RuntimeException | LinkageError e) {
                Noellesroles.LOGGER.warn("Chara {}", p.getUUID(), e);
            }
        }
    }

    private static void cleanup(Player p) {
        var d = RoleData.getNullable(CharaRoleData.class, p);
        if (d != null) {
            if (p instanceof ServerPlayer owner) CharaPackets.knifeAction(owner, "clear", 0);
            d.resetKnife();
            d.restraint.reset();
            d.clearStar();
        }
    }

    public static boolean isGenocideActive(Player player) {
        if (player == null) return false;
        if (player instanceof ServerPlayer sp) return CharaMeta.isGenocideOwner(sp);
        if (player.level().isClientSide) return CharaMeta.isLocalGenocideOwner(player);
        var d = data(player);
        return d != null && d.judgementActive;
    }

    public static void onRefugeePendingDeath(ServerPlayer player) {
        var d = data(player);
        if (d != null && !d.refugeeHijack) CharaMeta.onNativeCharaRefugeeDeath(player, d);
    }

    private static void rewardMark(ServerPlayer p, Player victim, CharaRoleData d) {
        SREPlayerShopComponent.KEY.get(p).addToBalance(20, MoneyFlow.IncomeType.SKILL);
        long now = p.level().getGameTime();
        if (d.knifeAt > now) {
            int remaining = (int) ((d.knifeAt - now) / 2);
            d.knifeAt = now + remaining;
            if (remaining > 0) p.getCooldowns().addCooldown(CharaItems.KNIFE, remaining);
            else p.getCooldowns().removeCooldown(CharaItems.KNIFE);
        }
        d.later(8, () -> CharaPackets.say(p, "gcheck_bounty", victim.getScoreboardName()));
        CharaReplay.huntBounty(p, victim);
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
                if (psychoShields(psycho) > 0) psycho.setArmour(0);
                return true;
            }
            if (data == null || bypassHealth(victim, reason)) return true;
            // 毒发只回调一次，普通受击保护不能吞掉这次伤害。
            if (reason.getPath().equals("poison")) return true;
            if (parry(victim, killer, explosion(reason.getPath()))) return false;
            return data.safeUntil <= victim.level().getGameTime();
        });
        // 仅在所有 AllowPlayerDeathWithKiller 拦截均放行后才执行暴击额外破盾，避免无敌/免疫目标被白拆盾。
        AllowPlayerDeathWithKiller.EVENT.register(CHARA_CRIT_BREAK_PHASE, CharaRole::critBreak);
        OnShieldBroken.EVENT.register((victim, attacker) -> {
            if (!(attacker instanceof ServerPlayer owner) || !knifeImpact(owner, victim)) return;
            var data = data(owner);
            if (data.shieldTick == data.hitTick) return;
            data.shieldTick = data.hitTick;
            CharaPackets.fx(owner, CharaPackets.FxType.KNIFE_SHIELD, victim.position().add(0, 1, 0));
            // 暴击可能先破盾再击杀，下一刻确认存活，冷却仍从命中时算起。
            long impact = data.hitTick;
            data.later(1, () -> {
                if (data.hitTick == impact && !data.hitPerfect && data.knifeAt > impact + 50 && CharaMeta.isGenocideOwner(owner)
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
                if (end.getWinStatus().isInnocentWin() && GameUtils.isPlayerAliveAndSurvival(p)
                        && CharaMeta.wasPacified(level, p)) CharaPackets.say(p, "pacified_win");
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
                String recap = erased && !d.firstSavedName.isEmpty() ? "lobby_first_save"
                        : erased && d.refusedErase ? "lobby_refused_erase" : lobbyLine(d, erased, peace);
                CharaPackets.say(p, recap);
                if (recap.equals("lobby_peace") && d.notebook.hesitations > 0) CharaPackets.say(p, "memory.peace");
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
            // 死亡清理会移除标记，先取快照，待本次死亡处理完再一次性结算经验。
            boolean marked = killer instanceof ServerPlayer && killer != victim
                    && CharaMeta.isPreyMarkedBy(killer.level(), killer.getUUID(), victim.getUUID());
            CharaMeta.onFinalDeath(victim, killer, reason);
            var victimData = data(victim);
            if (victimData != null && reason != null && "chara_genocide_timeout".equals(reason.getPath())) victimData.timeoutLoss = true;
            cleanup(victim);
            if (victimData != null) victimData.publish();
            if (!(killer instanceof ServerPlayer p) || victim == p) return;
            CharaMeta.markRecentKill(p.serverLevel(), p.getUUID(), 360);
            var d = data(p);
            if (marked && d != null && !d.erased && !RefugeeComponent.KEY.get(p.level()).isAnyRevivals)
                rewardMark(p, victim, d);
            boolean genocide = d != null && !d.erased && CharaMeta.isGenocideOwner(p);
            boolean knifeKill = d != null && !d.erased && GameConstants.DeathReasons.KNIFE.equals(reason)
                    && knifeImpact(p, victim);
            boolean riposteKill = knifeKill && d.lastHitRiposte;
            if (riposteKill) CharaPackets.say(p, "riposte_kill");
            if (knifeKill && d.hitPerfect) perfectKill(p, victim, d, genocide);
            if (genocide) {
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
                CharaSoulEchoes.onChefKilledLv18(p, spVictim);
                try {
                    oldPreyCount = CharaArchiveSavedData.get(p.serverLevel()).recordCharaKill(p, spVictim);
                } catch (RuntimeException | LinkageError e) {
                    Noellesroles.LOGGER.warn("Chara 猎物记录失败 {}", p.getUUID(), e);
                }
            }
            SREPlayerShopComponent.KEY.get(p).addToBalance(rival ? RIVAL_KILL_COINS : KILL_COINS, MoneyFlow.IncomeType.KILL);
            if (d.level == 1) CharaPackets.knifeAction(p, "awaken", 12);
            else if (knifeKill) {
                CharaPackets.knifeAction(p, "finish", 0);
                if (d.hitPerfect) CharaPackets.fx(p, CharaPackets.FxType.KNIFE_SOUL, victim.position().add(0, 1.18, 0));
            }
            boolean eraseKill = CharaMeta.ERASE_SLASH.equals(reason);
            boolean cuffKill = d.level > 1 && d.restraint.killed(p, victim.getUUID(), eraseKill);
            d.kills++;
            d.fall(p);
            d.notebook.kill(p, victim, d);
            if (d.level >= 19) return;
            int prevLv = d.level;
            var dead = victim instanceof ServerPlayer sp ? sp : null;
            int remaining = CharaMeta.countSurvivors(p.serverLevel(), p, dead, null);
            int aliveBeforeKill = dead != null && CharaMeta.isExemptRole(SREGameWorldComponent.KEY.get(p.level()), dead)
                    ? remaining : remaining + 1;
            int baseExp = CharaRoleData.killExp(aliveBeforeKill);
            int gainedExp = baseExp + (rival ? CharaRoleData.RIVAL_BONUS_EXP : 0)
                    + (marked ? CharaRoleData.CHECK_BONUS_EXP : 0);
            boolean milestoneFired = d.gain(p, gainedExp, remaining);
            if (milestoneFired || riposteKill || cuffKill || eraseKill) return;
            int newLv = d.level;

            int preyCount = oldPreyCount;
            int lvDelta = newLv - prevLv;
            boolean perfect = knifeKill && d.hitPerfect;
            if (perfect && (d.perfectStreak >= 2 || newLv >= 13 || preyCount >= 3)) return;
            Runnable line;
            if (preyCount >= 3) {
                line = () -> d.narrate(p, "kill_old_prey", victim.getScoreboardName(), preyCount);
            } else if (!d.expEarlySteadySpoken && aliveBeforeKill >= 10 && baseExp <= 16 && newLv >= 3 && newLv <= 5) {
                d.expEarlySteadySpoken = true;
                line = () -> CharaPackets.say(p, "exp_early_steady");
            } else if (baseExp >= 26 && d.expSurgeCount < 2) {
                d.expSurgeCount++;
                line = () -> CharaPackets.say(p, "exp_surge", gainedExp);
            } else if (lvDelta >= 3 && d.expJumpCount < 2) {
                d.expJumpCount++;
                line = () -> CharaPackets.say(p, "exp_jump", newLv);
            } else if (perfect) {
                return;
            } else if (lvDelta > 0 && p.getRandom().nextFloat() < 0.40F) {
                line = () -> CharaPackets.say(p, "exp_rise", gainedExp, newLv);
            } else {
                String stage = newLv < 7 ? "kill_early" : newLv < 13 ? "kill_mid" : "kill_late";
                line = () -> d.narrate(p, stage, victim.getScoreboardName());
            }
            d.later(17, line);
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
        return CharaMeta.countSurvivors(owner.serverLevel(), owner, null, null) == 0;
    }

    private static String lobbyLine(CharaRoleData d, boolean erased, boolean peace) {
        if (d.refugeeHijack)
            return erased ? "lobby_hijack_win" : d.timeoutLoss ? "lobby_hijack_timeout" : "lobby_hijack_repel";
        if (erased) {
            if (d.notebook.hadSavedAny()) return "lobby_betrayal";
            if (d.maxPerfectStreak >= 3 || d.maxParryStreak >= 2) return "lobby_flawless_blade";
            return "lobby_win";
        }
        if (peace) return d.notebook.hesitations >= 3 ? "lobby_hesitant_saint" : "lobby_peace";
        if (d.timeoutLoss) return "lobby_timeout";
        if (d.judgeLoss) return "lobby_judge_loss";
        return d.level == 1 ? "lobby_peace_loss" : "lobby_loss";
    }

    @Override public WinStatus checkWin(ServerPlayer p, WinStatus status) {
        if (CharaMeta.locked(p.level())) return WinStatus.NONE;
        if (!fallen(p) || !GameUtils.isPlayerAliveAndSurvival(p)) return WinStatus.NOT_MODIFY;
        if (CharaMeta.isGenocideOwner(p) || CharaMeta.isGenocideRunning(p.serverLevel())) return WinStatus.NONE;
        if (status == WinStatus.TIME) return WinStatus.NOT_MODIFY;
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
