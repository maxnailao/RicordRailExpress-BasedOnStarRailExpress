package io.wifi.starrailexpress.mixin.client;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaEffects;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaHud;
import org.agmas.noellesroles.client.StormClient;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public class MinecraftClientMixin {
    @Shadow
    @Nullable
    public LocalPlayer player;

    @ModifyReturnValue(method = "shouldEntityAppearGlowing", at = @At("RETURN"))
    public boolean tmm$hasInstinctOutline(boolean original, @Local(argsOnly = true) Entity entity) {
        if (SRE.isLobby)
            return original;
        if (StormClient.blocksSight()) return false;
        // 原版发光也会透墙，不能在本能高亮被屏蔽后回退到原版轮廓。
        if (original && SREClient.hidesYandereOutline(entity)) return false;
        // 使用实时计算而非缓存，确保平民角色（如监护人/智力障碍患者）的高亮轮廓也能正确渲染
        if (SREClient.getInstinctHighlight(entity) != -1)
            return true;
        return original;
    }

    @WrapWithCondition(method = "startUseItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;itemUsed(Lnet/minecraft/world/InteractionHand;)V"))
    private boolean tmm$cancelRevolverUpdateAnimation(ItemInHandRenderer instance, InteractionHand hand) {
        if (SRE.isLobby)
            return true;
        return !Minecraft.getInstance().player.getItemInHand(hand).is(TMMItemTags.HELD_LIKE_GUNS_ITEMS);
    }

    @WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;drop(Z)Z"))
    private boolean sre$boundDrop(LocalPlayer player, boolean all, Operation<Boolean> original) {
        return !CharaHud.rejectDrop(player.getMainHandItem()) && original.call(player, all);
    }

    @WrapOperation(method = "handleKeybinds", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Inventory;selected:I"))
    private void tmm$invalid(@NotNull Inventory instance, int value, Operation<Void> original) {
        if (CharaEffects.rejectBrokenSlot(value)) return;
        if (value == 8 && CharaHud.rejectMercy()) return;
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(instance.player.level());
        if (gameComponent.gameStatus == SREGameWorldComponent.GameStatus.ACTIVE) {
            original.call(instance, value);
            return;
        }
        int oldSlot = instance.selected;
        SREPlayerPsychoComponent component = SREPlayerPsychoComponent.KEY.get(instance.player);

        if (component.getPsychoTicks() > 0) {

            Item psychoItem = TMMItems.BAT;
            SRERole role = SREClient.gameComponent.getRole(player);
            if (role != null) {
                psychoItem = role.getPsychoItem();
            }
            if ((instance.getItem(oldSlot).is(psychoItem)) &&
                    (!instance.getItem(value).is(psychoItem))) {
                // 幽灵幻影疯魔(type=2)：允许切换到空手
                if (!(component.type == 2 && instance.getItem(value).isEmpty()))
                    return;
            }
        }
        original.call(instance, value);

    }
}
