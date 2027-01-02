package org.agmas.noellesroles.mixin;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.gui.CustomInventoryMenu;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import org.agmas.noellesroles.content.item.TestKidnapRopeItem;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.menu.DetectiveInspectScreenHandler;
import org.agmas.noellesroles.menu.PostmanScreenHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerMenu.class)
public class AbstractContainerMenuMixin {
    @Inject(method = "doClick", at = @At("HEAD"), cancellable = true)
    public void doClick(int i, int j, ClickType clickType, Player player, CallbackInfo ci) {
        final var instance1 = (AbstractContainerMenu) (Object) this;
        // 测试绳子锁定：穿戴在胸甲栏（Inventory 容器槽位 38）后，仅创造模式可摘下，其他模式拦截一切取下/替换操作
        if (!player.isCreative() && i >= 0 && i < instance1.slots.size()) {
            Slot clicked = instance1.slots.get(i);
            if (clicked.container == player.getInventory()
                    && clicked.getContainerSlot() == 38
                    && clicked.getItem().is(ModItems.TEST_KIDNAP_ROPE)) {
                ci.cancel();
                if (!player.level().isClientSide) {
                    instance1.sendAllDataToRemote();
                }
                return;
            }
        }
        if (SRE.isLobby)
            return;
        if (CharaMeta.isBrokenContainerClick(player, instance1, i, j, clickType)) {
            ci.cancel();
            if (!player.level().isClientSide) instance1.sendAllDataToRemote();
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
        if (instance1 instanceof CustomInventoryMenu)
            return;
        if (!(instance1 instanceof InventoryMenu || instance1 instanceof PostmanScreenHandler
                || instance1 instanceof DetectiveInspectScreenHandler  ||instance1.getClass().getPackage().getName().contains("supplementaries"))) {
            ci.cancel();
        }
    }
}
