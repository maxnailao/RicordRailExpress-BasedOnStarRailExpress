package org.agmas.noellesroles.mixin.client.roles.chara;

import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LimitedInventoryScreen.class)
abstract class CharaBrokenSlotScreenMixin {
    // 仅限制悬停格的物品操作，关闭背包及其他按键仍由原界面处理。
    @Redirect(method = "keyPressed", at = @At(value = "INVOKE", ordinal = 0, remap = false,
            target = "Lorg/agmas/noellesroles/game/roles/neutral/chara/client/CharaEffects;rejectBrokenSlot(I)Z"))
    private boolean chara$rejectItemKeys(int slot, int key, int scan, int modifiers) {
        var options = Minecraft.getInstance().options;
        if (options.keySwapOffhand.matches(key, scan) || options.keyPickItem.matches(key, scan)
                || options.keyDrop.matches(key, scan)) return CharaEffects.rejectBrokenSlot(slot);
        for (var hotbar : options.keyHotbarSlots)
            if (hotbar.matches(key, scan)) return CharaEffects.rejectBrokenSlot(slot);
        return false;
    }
}
