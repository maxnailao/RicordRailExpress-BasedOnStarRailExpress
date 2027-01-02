package org.agmas.noellesroles.mixin.client.roles.chara;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyMapping.class)
public interface CharaKeyAccessor {
    @Accessor("isDown")
    boolean chara$held();
}
