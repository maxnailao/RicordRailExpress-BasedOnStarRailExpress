
package io.wifi.starrailexpress.mixin.item;

import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.content.item.CocktailItem;
import io.wifi.starrailexpress.customitem.CustomItem;
import io.wifi.starrailexpress.customitem.CustomItemLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.HoneyBottleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.component.FoodDrinkGlowComponent;
import org.agmas.noellesroles.content.item.ChefFoodItem;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRole;
import org.agmas.noellesroles.scene.MapStatusBarRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Item.class, PotionItem.class})
public class FoodItemMixin {

    @Inject(method = "finishUsingItem", at = @At("HEAD"))
    public void bartenderVision(ItemStack stack, Level world, LivingEntity user,
            CallbackInfoReturnable<ItemStack> cir) {
        if (user instanceof ServerPlayer p) {
            MapStatusBarRuntime.onFinishUsingItem(stack, world, user);
            if (stack.getItem() instanceof CocktailItem) {
                return;
            }
            // 自定义物品（含自定义饮品）的喝 / 吃由 CustomItemRuntime.onFoodConsumed 统一处理，
            // 里面已经按 CustomItemData#isDrink 分流过了，这里再判一次会重复触发。
            if (stack.getItem() instanceof CustomItem && CustomItemLoader.getData(stack) != null) {
                return;
            }
            if (stack.getItem() instanceof PotionItem || stack.getItem() instanceof HoneyBottleItem) {
                CharaRole.onConsumeFood(p, stack, true);
                SREPlayerMoodComponent.KEY.get(p).drinkCocktail();
                FoodDrinkGlowComponent.playerDrink(p);
                return;
            }
            if (stack.get(DataComponents.FOOD) != null) {
                CharaRole.onConsumeFood(p, stack, stack.getItem() instanceof ChefFoodItem);
                FoodDrinkGlowComponent.playerEat(p);
                return;
            }
        }

    }
}
