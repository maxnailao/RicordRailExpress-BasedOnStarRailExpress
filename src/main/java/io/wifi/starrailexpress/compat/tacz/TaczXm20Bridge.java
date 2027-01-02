package io.wifi.starrailexpress.compat.tacz;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import cn.sh1rocu.tacz.api.LogicalSide;
import com.tacz.guns.api.DefaultAssets;
import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.GunReloadEvent;
import com.tacz.guns.api.event.common.GunShootEvent;
import com.tacz.guns.api.event.server.AmmoHitBlockEvent;
import com.tacz.guns.api.event.server.GunSoundBroadcastEvent;
import com.tacz.guns.api.item.IAmmo;
import com.tacz.guns.api.item.IAmmoBox;
import com.tacz.guns.api.item.IAttachment;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.attachment.AttachmentType;
import com.tacz.guns.api.item.builder.AmmoItemBuilder;
import com.tacz.guns.api.item.builder.AttachmentItemBuilder;
import com.tacz.guns.api.item.gun.FireMode;
import com.tacz.guns.api.resource.ResourceManager;
import com.tacz.guns.init.ModItems;
import com.tacz.guns.sound.SoundManager;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.sounds.SoundSource;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.anticheat.ClickAntiCheat;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.event.OnShieldBroken;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.traindummy.TrainDummyCombat;
import io.wifi.starrailexpress.traindummy.TrainDummyEntity;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.block.scene.TrainTargetBlock;
import org.agmas.noellesroles.content.entity.IllusionDecoyEntity;
import org.agmas.noellesroles.content.entity.SculptorStatueEntity;
import org.agmas.noellesroles.content.entity.UndeadEntity;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostActions;
import org.agmas.noellesroles.game.roles.killer.snow_hunter.SnowHunterPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooEggHandler;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;

/**
 * TaCZ-Refabricated 实际桥接实现：
 * <ul>
 *     <li>向 TaCZ 注册内置的 XM-20 枪包 {@code /assets/starrailexpress/custom/xm20_gunpack}；</li>
 *     <li>通过 TaCZ 公开事件把雪原猎手射击冷却、50 格破盾击毙、特殊目标命中与列车标靶逻辑完整接回。</li>
 * </ul>
 */
final class TaczXm20Bridge {

    private static final String EMBEDDED_GUNPACK_PATH = "/assets/starrailexpress/custom/xm20_gunpack";
    private static final int XM20_MAX_TOTAL_AMMO = 2;

    static final ResourceKey<CreativeModeTab> TACZ_X_RICORD_TAB = ResourceKey.create(
            Registries.CREATIVE_MODE_TAB,
            SRE.id("tacz_x_ricord")
    );

    private TaczXm20Bridge() {
    }

    static void init() {
        ResourceManager.registerExportResource(SRE.class, EMBEDDED_GUNPACK_PATH);
        registerCreativeTab();
        registerEvents();
        SRE.LOGGER.info("[TaCZ] Registered embedded XM-20 gunpack, TACZxRicord tab and gameplay hooks.");
    }

    private static void registerCreativeTab() {
        Registry.register(
                BuiltInRegistries.CREATIVE_MODE_TAB,
                TACZ_X_RICORD_TAB,
                FabricItemGroup.builder()
                        .title(Component.literal("TACZxRicord"))
                        .icon(TaczXm20Bridge::createXm20Stack)
                        .displayItems((params, output) -> {
                            ItemStack gun = createXm20Stack();
                            if (!gun.isEmpty()) {
                                output.accept(gun);
                            }
                            ItemStack scope = createXm20ScopeStack();
                            if (!scope.isEmpty()) {
                                output.accept(scope);
                            }
                            ItemStack ammo = createXm20AmmoStack(1);
                            if (!ammo.isEmpty()) {
                                output.accept(ammo);
                            }
                        })
                        .build()
        );
    }

    static boolean isTaczXm20(ItemStack stack) {
        IGun gun = IGun.getIGunOrNull(stack);
        if (gun == null) {
            return false;
        }
        ResourceLocation gunId = gun.getGunId(stack);
        return TaczXm20Compat.XM20_GUN_ID.equals(gunId);
    }

    static String getTaczVariantKey(ItemStack stack) {
        IGun gun = IGun.getIGunOrNull(stack);
        if (gun != null) {
            return "tacz:gun/" + gun.getGunId(stack);
        }
        IAmmo ammo = IAmmo.getIAmmoOrNull(stack);
        if (ammo != null) {
            return "tacz:ammo/" + ammo.getAmmoId(stack);
        }
        IAttachment attachment = IAttachment.getIAttachmentOrNull(stack);
        if (attachment != null) {
            return "tacz:attachment/" + attachment.getAttachmentId(stack);
        }
        if (stack.getItem() instanceof IAmmoBox ammoBox) {
            return "tacz:ammo_box/" + ammoBox.getAmmoId(stack);
        }
        return null;
    }

    static boolean isAimingTaczXm20(Player player) {
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (!isTaczXm20(player.getMainHandItem())) {
            return false;
        }
        IGunOperator operator = IGunOperator.fromLivingEntity(player);
        return operator != null && (operator.getSynIsAiming() || operator.getSynAimingProgress() > 0.35F);
    }

    static ItemStack createXm20Stack() {
        // 直接构造 ModernKineticGunItem 栈并写入 GunId，避免在模组初始化早期
        // （TaCZ 枪包索引尚未加载完成时）调用 GunItemBuilder#build 返回空栈。
        ItemStack stack = new ItemStack(ModItems.MODERN_KINETIC_GUN, 1);
        IGun gun = IGun.getIGunOrNull(stack);
        if (gun != null) {
            gun.setGunId(stack, TaczXm20Compat.XM20_GUN_ID);
            gun.setFireMode(stack, FireMode.SEMI);
            gun.setCurrentAmmoCount(stack, 0);
            gun.setBulletInBarrel(stack, false);
        }
        return stack;
    }

    static ItemStack createXm20AmmoStack(int count) {
        return AmmoItemBuilder.create()
                .setId(TaczXm20Compat.XM20_AMMO_ID)
                .setCount(count)
                .build();
    }

    static ItemStack createXm20ScopeStack() {
        return AttachmentItemBuilder.create()
                .setId(TaczXm20Compat.XM20_DEFAULT_SCOPE_ID)
                .build();
    }

    static boolean hasTaczScopeAttached(ItemStack gunStack) {
        IGun gun = IGun.getIGunOrNull(gunStack);
        if (gun == null || !isTaczXm20(gunStack)) {
            return false;
        }
        return !DefaultAssets.isEmptyAttachmentId(gun.getAttachmentId(gunStack, AttachmentType.SCOPE));
    }

    static boolean isScopeCandidate(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.is(TMMItems.SCOPE)) {
            return true;
        }
        IAttachment att = IAttachment.getIAttachmentOrNull(stack);
        return att != null && att.getType(stack) == AttachmentType.SCOPE;
    }

    static boolean hasScopeItemInInventory(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (isScopeCandidate(player.getInventory().getItem(i))) {
                return true;
            }
        }
        return false;
    }

    static void handleServerScopeAction(ServerPlayer player, ItemStack gunStack, boolean install, boolean inSniperStance) {
        IGun gun = IGun.getIGunOrNull(gunStack);
        if (gun == null || !isTaczXm20(gunStack)) {
            return;
        }
        boolean alreadyOnCooldown = player.getCooldowns().isOnCooldown(gunStack.getItem());
        if (alreadyOnCooldown && !inSniperStance) {
            return;
        }
        if (install) {
            if (hasTaczScopeAttached(gunStack)) {
                return;
            }
            ItemStack scopeToInstall = ItemStack.EMPTY;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack invStack = player.getInventory().getItem(i);
                if (isScopeCandidate(invStack)) {
                    scopeToInstall = invStack.is(TMMItems.SCOPE)
                            ? createXm20ScopeStack()
                            : invStack.copyWithCount(1);
                    if (gun.allowAttachment(gunStack, scopeToInstall)) {
                        invStack.shrink(1);
                        break;
                    }
                    scopeToInstall = ItemStack.EMPTY;
                }
            }
            if (scopeToInstall.isEmpty()) {
                return;
            }
            gun.installAttachment(player.registryAccess(), gunStack, scopeToInstall);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    TMMSounds.ITEM_SCOPE_ATTACH, SoundSource.PLAYERS, 0.5f, 1f);
            if (!player.isCreative() && !alreadyOnCooldown) {
                player.getCooldowns().addCooldown(gunStack.getItem(), 20);
            }
        } else {
            if (!hasTaczScopeAttached(gunStack)) {
                return;
            }
            ItemStack unloaded = gun.getAttachment(player.registryAccess(), gunStack, AttachmentType.SCOPE);
            gun.unloadAttachment(player.registryAccess(), gunStack, AttachmentType.SCOPE);
            if (unloaded != null && !unloaded.isEmpty()) {
                if (!player.getInventory().add(unloaded.copy())) {
                    player.drop(unloaded.copy(), false);
                }
            }
            IGunOperator operator = IGunOperator.fromLivingEntity(player);
            if (operator != null) {
                operator.aim(false);
            }
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    TMMSounds.ITEM_SCOPE_DETACH, SoundSource.PLAYERS, 0.5f, 1f);
            if (!player.isCreative() && !alreadyOnCooldown) {
                player.getCooldowns().addCooldown(gunStack.getItem(), 20);
            }
        }
    }

    private static boolean isGunBlocked(Player player, ItemStack gunStack) {
        // TaCZ 的多种枪共用物品类型，原版 XM-20 的开局冷却不会作用到这里。
        return player.hasEffect(ModEffects.SAFE_TIME) || player.getCooldowns().isOnCooldown(gunStack.getItem());
    }

    private static void registerEvents() {
        // 1. 射击前校验：冷却、角色限制、麻袋封锁与防连点拦截
        GunShootEvent.CALLBACK.register(event -> {
            ItemStack gunStack = event.getGunItemStack();
            if (!isTaczXm20(gunStack)) {
                return;
            }
            LivingEntity shooter = event.getShooter();
            if (!(shooter instanceof Player player)) {
                return;
            }
            if (isGunBlocked(player, gunStack)) {
                event.setCanceled(true);
                return;
            }
            if (event.getLogicalSide() == LogicalSide.SERVER && player instanceof ServerPlayer sp) {
                if (CharaMeta.fireBlocked(sp) || SackGhostActions.itemsBlocked(sp) || !SackGhostActions.allowAttack(sp) || ClickAntiCheat.isLocked(sp)) {
                    event.setCanceled(true);
                    return;
                }
                if (!GameUtils.isPlayerAliveAndSurvival(sp)) {
                    event.setCanceled(true);
                    return;
                }
                var game = SREGameWorldComponent.KEY.get(sp.level());
                var role = game.getRole(sp);
                if (role != null && !role.onUseGun(sp)) {
                    event.setCanceled(true);
                    return;
                }
                // XM-20 物理弹速 320 m/s（16 格/tick）：按本次实时晃动瞄准方向广播自定义 3D 超音速体积弹道与擦耳音效
                net.minecraft.world.phys.Vec3 fireDir = TaczSwayAimServer.resolveActiveShotDirection(sp);
                org.agmas.noellesroles.gunfx.GunTracers.broadcastTaczSniper(sp, fireDir, 200.0D, 16.0D);
            }
        });

        // 1.5 换弹前校验：射击冷却期间禁止换弹，且满弹（膛内+弹匣 >= 2）时禁止重复触发换弹
        GunReloadEvent.CALLBACK.register(event -> {
            ItemStack gunStack = event.getGunItemStack();
            if (!isTaczXm20(gunStack)) {
                return;
            }
            LivingEntity entity = event.getEntity();
            if (!(entity instanceof Player player)) {
                return;
            }
            boolean shouldCancel = false;
            if (isGunBlocked(player, gunStack)) {
                shouldCancel = true;
            } else {
                IGun gun = IGun.getIGunOrNull(gunStack);
                if (gun != null) {
                    int totalAmmo = gun.getCurrentAmmoCount(gunStack) + (gun.hasBulletInBarrel(gunStack) ? 1 : 0);
                    if (totalAmmo >= XM20_MAX_TOTAL_AMMO) {
                        shouldCancel = true;
                    }
                }
            }
            if (!shouldCancel && event.getLogicalSide() == LogicalSide.SERVER && player instanceof ServerPlayer sp) {
                if (SackGhostActions.itemsBlocked(sp) || !GameUtils.isPlayerAliveAndSurvival(sp)) {
                    shouldCancel = true;
                }
            }
            if (shouldCancel) {
                event.setCanceled(true);
            }
        });

        // 2. 命中实体：完整接入 RicordRailExpress 的击杀、50 格破盾、特殊目标与“命中才进冷却”规则
        // （仅保留 TaCZ 原生冰蓝曳光弹道与弹孔，不再叠加 GunTracers 二次射线弹道；未命中任何目标时不进入枪械冷却）
        EntityHurtByGunEvent.PRE.register(event -> {
            if (event.getLogicalSide() != LogicalSide.SERVER) {
                return;
            }
            if (!TaczXm20Compat.XM20_GUN_ID.equals(event.getGunId())) {
                return;
            }
            LivingEntity attacker = event.getAttacker();
            Entity hitEntity = event.getHurtEntity();
            if (!(attacker instanceof ServerPlayer player) || hitEntity == null) {
                return;
            }

            // 弹丸飞行期间玩家可能已切换物品，命中时仍应修改开火用的枪。
            if (UndeadEntity.destroyByGun(hitEntity, player, 200)) {
                player.getCooldowns().removeCooldown(ModItems.MODERN_KINETIC_GUN);
                event.setCanceled(true);
                return;
            }

            if (CuckooEggHandler.isEggInteraction(hitEntity) && hitEntity.distanceTo(player) < 200.0) {
                CuckooEggHandler.tryBreakEggByAttacker(hitEntity, player);
                applyXm20HitCooldown(player, false);
                event.setCanceled(true);
                return;
            }

            if (hitEntity instanceof TrainDummyEntity dummy
                    && dummy.canReceiveHits() && dummy.distanceTo(player) < 200.0) {
                if (player.distanceTo(dummy) >= 50.0) {
                    dummy.clearShields();
                }
                TrainDummyCombat.applyLethal(dummy, player, GameConstants.DeathReasons.SNIPER_RIFLE);
                applyXm20HitCooldown(player, false);
                event.setCanceled(true);
                return;
            }

            if (hitEntity instanceof org.agmas.noellesroles.game.roles.neutral.chara.GunTarget gunTarget
                    && gunTarget.distanceTo(player) < 200.0
                    && gunTarget.shotByGun(player)) {
                applyXm20HitCooldown(player, false);
                event.setCanceled(true);
                return;
            }

            if (SculptorStatueEntity.destroyByGun(hitEntity, player, 200)) {
                applyXm20HitCooldown(player, false);
                event.setCanceled(true);
                return;
            }

            if (hitEntity instanceof IllusionDecoyEntity illusionDecoy
                    && illusionDecoy.distanceTo(player) < 200.0) {
                illusionDecoy.playerHurt(player);
                applyXm20HitCooldown(player, false);
                event.setCanceled(true);
                return;
            }

            if (hitEntity instanceof Player target && target.distanceTo(player) < 200.0) {
                event.setCanceled(true);
                if (!GameUtils.isPlayerAliveAndSurvival(target)) {
                    return;
                }
                var game = SREGameWorldComponent.KEY.get(player.level());
                var role = game.getRole(player);
                if (role != null && !role.onGunHit(player, target)) {
                    return;
                }

                if (org.agmas.noellesroles.game.roles.neutral.chara.CharaRole.parry(target, player)) {
                    if (!game.isRole(player, ModRoles.SNOW_HUNTER)) {
                        applyXm20HitCooldown(player, true);
                    }
                    return;
                }
                double distance = player.distanceTo(target);
                if (distance >= 50.0) {
                    var armorComp = SREArmorPlayerComponent.KEY.get(target);
                    if (armorComp != null && armorComp.getArmor() > 0) {
                        armorComp.breakPermanentArmor();
                        OnShieldBroken.EVENT.invoker().onShieldBroken(target, player);
                    }
                }

                if (game.isInnocent(target) && !player.isCreative()) {
                    if (game.isRole(player, ModRoles.SNOW_HUNTER) || ModRoles.isLooseEndVariant(role)) {
                        // 雪原猎手与亡命徒变体不触发掉落
                    } else if (game.isInnocent(player) && player.getRandom().nextFloat() <= game.getBackfireChance()) {
                        GameUtils.killPlayer(player, true, player, GameConstants.DeathReasons.SNIPER_RIFLE_BACKFIRE);
                        return;
                    } else {
                        player.getInventory().clearOrCountMatchingItems(
                                stack -> SniperRifleItem.isSniperRifle(stack) || isTaczXm20(stack),
                                1, player.getInventory());
                        player.drop(TMMItems.REVOLVER.getDefaultInstance(), false, false);
                    }
                }

                GameUtils.killPlayer(target, true, player, GameConstants.DeathReasons.SNIPER_RIFLE);
                boolean targetDied = !GameUtils.isPlayerAliveAndSurvival(target);
                // 雪原猎手：目标未死亡（打到护盾/被算命保护/免疫等）时不进入狙击枪冷却
                if (!game.isRole(player, ModRoles.SNOW_HUNTER) || targetDied) {
                    applyXm20HitCooldown(player, targetDied);
                }
                return;
            }

            if (hitEntity instanceof LivingEntity && hitEntity.distanceTo(player) < 200.0) {
                applyXm20HitCooldown(player, false);
            }
        });

        // 4. 命中方块：列车标靶 + 各材质专属着弹音效与定向飞溅特效（雪/土/木/墙/金属跳弹/玻璃）
        AmmoHitBlockEvent.CALLBACK.register(event -> {
            if (event.getAmmo() == null || !TaczXm20Compat.XM20_GUN_ID.equals(event.getAmmo().getGunId())) {
                return;
            }
            if (event.getLevel() instanceof ServerLevel serverLevel) {
                if (event.getState().getBlock() instanceof TrainTargetBlock) {
                    TrainTargetBlock.onHit(serverLevel, event.getHitResult().getBlockPos());
                }
                org.agmas.noellesroles.gunfx.GunTracers.spawnSniperBlockImpactFx(
                        serverLevel, event.getHitResult(), event.getAmmo().getDeltaMovement());
            }
        });

        // 4. 全图狙击枪声：通过 TACZ-ForRicordRailExpress 公开事件将 XM-20 开火枪声切换为同维度全图广播（无需 Mixin）
        GunSoundBroadcastEvent.CALLBACK.register(event -> {
            if (!TaczXm20Compat.XM20_GUN_ID.equals(event.getGunId())) {
                return;
            }
            if (SoundManager.SHOOT_3P_SOUND.equals(event.getSoundName())
                    || SoundManager.SILENCE_3P_SOUND.equals(event.getSoundName())) {
                event.setGlobal(true);
            }
        });
    }

    /** 仅在 XM-20 命中有效目标后施加射击冷却；雪原猎手仅在目标玩家实际死亡时进入冷却。 */
    private static void applyXm20HitCooldown(ServerPlayer player, boolean playerKill) {
        if (player.isCreative()) {
            return;
        }
        int cooldownTicks = GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.XM_20, 80);
        var game = SREGameWorldComponent.KEY.get(player.level());
        if (game.isRole(player, ModRoles.SNOW_HUNTER)) {
            if (!playerKill) {
                return;
            }
            var snowComp = ModComponents.SNOW_HUNTER.get(player);
            cooldownTicks = (snowComp != null && snowComp.isSniperStance())
                    ? SnowHunterPlayerComponent.SNIPER_STANCE_COOLDOWN_TICKS
                    : SnowHunterPlayerComponent.NORMAL_SNIPER_COOLDOWN_TICKS;
        } else if (game.isRole(player, ModRoles.LIQUIDATOR_LOOSE_END)) {
            cooldownTicks = playerKill ? 60 : 20;
        }
        player.getCooldowns().addCooldown(ModItems.MODERN_KINETIC_GUN, CharaMeta.gunCooldown(player, cooldownTicks));
    }
}
