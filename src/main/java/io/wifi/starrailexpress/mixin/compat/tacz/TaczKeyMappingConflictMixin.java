package io.wifi.starrailexpress.mixin.compat.tacz;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/**
 * 解决 Fabric 原版 {@link KeyMapping#MAP} 单槽位按键冲突：
 * TaCZ 注册的开火（左键）/瞄准（右键）等按键（{@code key.category.tacz}）在
 * {@code resetMapping()} 时会覆盖原版 {@code keyAttack} / {@code keyUse} 与其他模组按键，
 * 导致未手持 TaCZ 枪械时左右键完全失效。
 * <p>
 * 规则：
 * <ul>
 *     <li>{@code MAP} 始终优先保留非 TaCZ 按键，确保未持枪时原版左右键与其他模组快捷键 100% 正常；</li>
 *     <li>{@code click} / {@code set} 在分发给主按键的同时，同步分发给键位匹配的 TaCZ 按键，
 *     使持枪时开火/瞄准与非持枪时原版操作彻底互不干扰。</li>
 * </ul>
 */
@Mixin(KeyMapping.class)
public abstract class TaczKeyMappingConflictMixin {

    @Unique
    private static final String TACZ_CATEGORY = "key.category.tacz";

    @Shadow
    @Final
    private static Map<String, KeyMapping> ALL;

    @Shadow
    @Final
    private static Map<InputConstants.Key, KeyMapping> MAP;

    @Shadow
    private InputConstants.Key key;

    @Shadow
    private int clickCount;

    @Inject(method = "resetMapping", at = @At("TAIL"))
    private static void rre$preferNonTaczKeyMappings(CallbackInfo ci) {
        for (KeyMapping mapping : ALL.values()) {
            if (!TACZ_CATEGORY.equals(mapping.getCategory())) {
                TaczKeyMappingConflictMixin accessor = (TaczKeyMappingConflictMixin) (Object) mapping;
                if (accessor.key != null && !InputConstants.UNKNOWN.equals(accessor.key)) {
                    MAP.put(accessor.key, mapping);
                }
            }
        }
    }

    @Inject(method = "click", at = @At("TAIL"))
    private static void rre$dispatchClickToTaczKeys(InputConstants.Key key, CallbackInfo ci) {
        if (key == null || InputConstants.UNKNOWN.equals(key)) {
            return;
        }
        KeyMapping primary = MAP.get(key);
        for (KeyMapping mapping : ALL.values()) {
            if (mapping != primary && TACZ_CATEGORY.equals(mapping.getCategory())) {
                TaczKeyMappingConflictMixin accessor = (TaczKeyMappingConflictMixin) (Object) mapping;
                if (key.equals(accessor.key)) {
                    accessor.clickCount++;
                }
            }
        }
    }

    @Inject(method = "set", at = @At("TAIL"))
    private static void rre$dispatchSetToTaczKeys(InputConstants.Key key, boolean held, CallbackInfo ci) {
        if (key == null || InputConstants.UNKNOWN.equals(key)) {
            return;
        }
        KeyMapping primary = MAP.get(key);
        for (KeyMapping mapping : ALL.values()) {
            if (mapping != primary && TACZ_CATEGORY.equals(mapping.getCategory())) {
                TaczKeyMappingConflictMixin accessor = (TaczKeyMappingConflictMixin) (Object) mapping;
                if (key.equals(accessor.key)) {
                    mapping.setDown(held);
                }
            }
        }
    }
}
