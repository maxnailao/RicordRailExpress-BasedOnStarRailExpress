package io.wifi.ConfigCompact.config_gui_provider;

import me.shedaniel.autoconfig.annotation.ConfigEntry;
import me.shedaniel.autoconfig.gui.registry.GuiRegistry;
import me.shedaniel.autoconfig.gui.registry.api.GuiRegistryAccess;
import me.shedaniel.clothconfig2.api.AbstractConfigListEntry;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;

/**
 * 安全的 {@link ConfigEntry.BoundedDiscrete} 配置项渲染提供器。
 *
 * <p>
 * 规避 Cloth Config 默认 {@code IntegerSliderEntry$Slider} / {@code LongSliderEntry$Slider}
 * 在 1.21.1 运行期因覆写 {@code final AbstractSliderButton.setValue(D)V} 触发的
 * {@link IncompatibleClassChangeError} 崩端问题，统一以带上下界校验的整数/长整数输入框安全渲染。
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class SafeBoundedDiscreteGuiProvider {

    private SafeBoundedDiscreteGuiProvider() {
    }

    public static void register(GuiRegistry registry) {
        registry.registerAnnotationProvider(
                SafeBoundedDiscreteGuiProvider::provide,
                field -> !field.isAnnotationPresent(ConfigEntry.Gui.Excluded.class)
                        && (field.getType() == int.class || field.getType() == Integer.class
                        || field.getType() == long.class || field.getType() == Long.class),
                ConfigEntry.BoundedDiscrete.class
        );
    }

    @SuppressWarnings("rawtypes")
    private static List<AbstractConfigListEntry> provide(
            String i18n, Field field, Object config, Object defaults, GuiRegistryAccess access) {
        ConfigEntry.BoundedDiscrete bounds = field.getAnnotation(ConfigEntry.BoundedDiscrete.class);
        if (bounds == null) {
            return Collections.emptyList();
        }
        try {
            field.setAccessible(true);
            Component label = Component.translatable(i18n);
            ConfigEntryBuilder eb = ConfigEntryBuilder.create();
            if (field.getType() == long.class || field.getType() == Long.class) {
                long cur = field.get(config) instanceof Number n ? n.longValue() : bounds.min();
                long def = field.get(defaults) instanceof Number n ? n.longValue() : bounds.min();
                var entry = eb.startLongField(label, cur)
                        .setDefaultValue(def)
                        .setMin(bounds.min())
                        .setMax(bounds.max())
                        .setSaveConsumer(v -> {
                            try {
                                field.setAccessible(true);
                                field.set(config, v);
                            } catch (IllegalAccessException ignored) {
                            }
                        })
                        .build();
                return Collections.singletonList(entry);
            } else {
                int min = (int) Math.max(Integer.MIN_VALUE, bounds.min());
                int max = (int) Math.min(Integer.MAX_VALUE, bounds.max());
                int cur = field.get(config) instanceof Number n ? n.intValue() : min;
                int def = field.get(defaults) instanceof Number n ? n.intValue() : min;
                var entry = eb.startIntField(label, cur)
                        .setDefaultValue(def)
                        .setMin(min)
                        .setMax(max)
                        .setSaveConsumer(v -> {
                            try {
                                field.setAccessible(true);
                                field.set(config, v);
                            } catch (IllegalAccessException ignored) {
                            }
                        })
                        .build();
                return Collections.singletonList(entry);
            }
        } catch (IllegalAccessException | RuntimeException ignored) {
            return Collections.emptyList();
        }
    }
}
