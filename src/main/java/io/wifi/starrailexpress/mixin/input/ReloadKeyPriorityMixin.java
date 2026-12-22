package io.wifi.starrailexpress.mixin.input;

import com.mojang.blaze3d.platform.InputConstants;
import io.wifi.starrailexpress.client.InputHandler;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 换弹键位冲突时的优先级处理。
 * <p>
 * 原版 {@link KeyMapping#MAP} 每个物理按键只保留一个映射：当本模组的换弹键
 * （默认 R）与其它模组（例如 TaCZ 的换弹键也是 R）或原版按键同键时，
 * {@link InputHandler#sniperReloadKeybind} 可能收不到点击，导致无法换弹。
 * <p>
 * 手持本模组以换弹键换弹的枪械（狙击枪 / 沙漠之鹰 / 喷火枪）期间，本注入会把
 * 该按键的点击与按住状态直接派发给 {@link InputHandler#sniperReloadKeybind}，
 * 并拦截其它同键位映射（包括 TaCZ 的按键派发），保证换弹优先级最高；
 * 未手持这些枪械时不改变任何原有按键行为。
 */
@Mixin(KeyMapping.class)
public abstract class ReloadKeyPriorityMixin {

    @Shadow
    private InputConstants.Key key;

    @Shadow
    private int clickCount;

    @Shadow
    private boolean isDown;

    @Inject(method = "click", at = @At("HEAD"), cancellable = true)
    private static void rre$clickPriorityReload(InputConstants.Key pressedKey, CallbackInfo ci) {
        ReloadKeyPriorityMixin reload = rre$reloadMappingFor(pressedKey);
        if (reload == null) {
            return;
        }
        reload.clickCount++;
        ci.cancel();
    }

    @Inject(method = "set", at = @At("HEAD"), cancellable = true)
    private static void rre$setPriorityReload(InputConstants.Key pressedKey, boolean held, CallbackInfo ci) {
        ReloadKeyPriorityMixin reload = rre$reloadMappingFor(pressedKey);
        if (reload != null) {
            reload.isDown = held;
            ci.cancel();
            return;
        }
        // 持枪按下后中途切枪：松开时仍要清掉换弹映射的按下状态，避免状态卡死。
        KeyMapping reloadMapping = InputHandler.sniperReloadKeybind;
        if (!held && reloadMapping != null) {
            ReloadKeyPriorityMixin accessor = (ReloadKeyPriorityMixin) (Object) reloadMapping;
            if (pressedKey != null && accessor.key != null && pressedKey.equals(accessor.key)
                    && accessor.isDown) {
                accessor.isDown = false;
                ci.cancel();
            }
        }
    }

    /** 当前按下的键是否应优先派发给本模组换弹映射；是则返回该映射，否则返回 null。 */
    @Unique
    private static ReloadKeyPriorityMixin rre$reloadMappingFor(InputConstants.Key pressedKey) {
        if (pressedKey == null || InputConstants.UNKNOWN.equals(pressedKey)) {
            return null;
        }
        KeyMapping reloadMapping = InputHandler.sniperReloadKeybind;
        if (reloadMapping == null) {
            return null;
        }
        ReloadKeyPriorityMixin accessor = (ReloadKeyPriorityMixin) (Object) reloadMapping;
        if (accessor.key == null || !pressedKey.equals(accessor.key)) {
            return null;
        }
        Minecraft client = Minecraft.getInstance();
        return client != null && InputHandler.shouldPrioritizeReloadKey(client.player) ? accessor : null;
    }
}
