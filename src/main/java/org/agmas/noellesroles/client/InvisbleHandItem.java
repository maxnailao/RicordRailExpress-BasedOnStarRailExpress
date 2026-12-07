package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.cca.ExtraSlotComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.event.AllowItemShowInHand;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.GhostArtItem;
import org.agmas.noellesroles.content.item.HandCuffsItem;
import org.agmas.noellesroles.content.item.StalkerKnifeItem;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;

public class InvisbleHandItem {

    public static void register() {
        AllowItemShowInHand.EVENT.register((player, stack, mainHand) ->
                stack.getItem() instanceof GhostArtItem ? ItemStack.EMPTY : null);
        // 怀旧者里世界：隐藏手持物品（主手 + 副手）
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (SREClient.gameComponent!=null&&SREClient.gameComponent.getRole(player) != null){
                if (SREClient.gameComponent.getRole(player).equals(ModRoles.SALTED_FISH)) {
                    if (player.isInvisible()) {
                        return ItemStack.EMPTY;
                    }
                }
            }
            if (player.hasEffect(ModEffects.NOSTALGIST_BACKWORLD)) {
                return ItemStack.EMPTY;
            }
            if (player.hasEffect(ModEffects.WRAITH_DIMENSION) && !player.hasEffect(ModEffects.WRAITH_MANIFEST)) {
                return ItemStack.EMPTY;
            }
            // 躲藏专家：变身方块期间隐藏手持物品，避免悬浮物品暴露伪装
            var hideComp = org.agmas.noellesroles.game.roles.innocence.duomaomao_meimeihide.DuomaomaoMeimeiHidePlayerComponent.KEY
                    .maybeGet(player).orElse(null);
            if (hideComp != null && hideComp.isHiding()) {
                return ItemStack.EMPTY;
            }
            return null; // 不修改
        });
        // 显示手铐（改由 HandCuffsFeatureRenderer 动态渲染，副手此处隐藏避免重复）
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (mainHand)
                return null;
            var item = ExtraSlotComponent.getSlot(player, HandCuffsItem.SLOT_HANDCUFFS);
            if (item.getItem() instanceof HandCuffsItem) {
                return ItemStack.EMPTY;
            }
            return null; // 不修改
        });
        // 隐藏指定的物品
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (!mainHand)
                return null;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            if (gameWorld.isRole(player, ModRoles.VETERAN) && itemStack.is(TMMItems.KNIFE)) {
                return ModItems.SP_KNIFE.getDefaultInstance();
            }

            return null; // 不修改
        });

        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if(!mainHand){
                if(itemStack.getItem() instanceof StalkerKnifeItem){
                    if(!(player.getMainHandItem().getItem() instanceof StalkerKnifeItem)){
                        return ItemStack.EMPTY;
                    }
                }
            }
            if (SREClient.gameComponent != null && SREClient.gameComponent.getRole(player) != null
                    && SREClient.gameComponent.getRole(player).equals(ModRoles.STALKER)) {
                if (player.isCrouching()){
                    return ItemStack.EMPTY;
                }
            } else if (SREClient.gameComponent != null && SREClient.gameComponent.getRole(player) != null
                    && SREClient.gameComponent.getRole(player).equals(ModRoles.EXECUTIONER)) {
                        var ps = SREPlayerPsychoComponent.KEY.get(player);
                if (ps.psychoTicks>0&&ps.type == 1) {
                    return TMMItems.REVOLVER.getDefaultInstance();
                }
            }
            return null;
        });

        // 捆绳：拿在手里时仅持有者自己可见，其他玩家渲染该玩家手持物时替换为空
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (!itemStack.is(ModItems.KIDNAP_ROPE))
                return null; // 不修改
            if (player == net.minecraft.client.Minecraft.getInstance().player)
                return null; // 持有者本人手中仍然可见
            return ItemStack.EMPTY;
        });

    }
}
