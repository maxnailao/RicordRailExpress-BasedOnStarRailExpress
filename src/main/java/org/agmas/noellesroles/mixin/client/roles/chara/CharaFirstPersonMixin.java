package org.agmas.noellesroles.mixin.client.roles.chara;

import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Shadow;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// FirstPerson 默认用全身模型替换手持渲染，真刀需要保留独立的第一人称动作。
@Pseudo
@Mixin(targets = "dev.tr7zw.firstperson.LogicHandler", remap = false)
public abstract class CharaFirstPersonMixin {
    @Shadow public abstract void addAutoVanillaHandsItem(Item item);

    @Inject(method = "reloadAutoVanillaHandsSettings", at = @At("RETURN"))
    private void chara$useKnifeView(CallbackInfo ci) {
        addAutoVanillaHandsItem(CharaItems.KNIFE);
    }
}
