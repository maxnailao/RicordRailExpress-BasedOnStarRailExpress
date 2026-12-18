package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.event.client.OnConfigSynced;
import me.shedaniel.autoconfig.AutoConfig;
import me.shedaniel.autoconfig.annotation.ConfigEntry;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.packet.FinalDuelSettingsC2SPacket;

import java.util.List;

final class FinalDuelSettingsClient {
    private static FinalDuelSettingsC2SPacket lastSynced;

    private FinalDuelSettingsClient() {
    }

    static void register() {
        // 当前开发映射下 Cloth 的整数滑块会覆盖原版 final 方法，改用同范围的数字输入框。
        AutoConfig.getGuiRegistry(NoellesRolesConfig.class).registerPredicateProvider(
                (key, field, config, defaults, registry) -> {
                    var bounds = field.getAnnotation(ConfigEntry.BoundedDiscrete.class);
                    var target = (NoellesRolesConfig) config;
                    return List.of(ConfigEntryBuilder.create()
                            .startIntField(Component.translatable(key), target.finalDuelEventChance)
                            .setDefaultValue(((NoellesRolesConfig) defaults).finalDuelEventChance)
                            .setMin((int) bounds.min()).setMax((int) bounds.max())
                            .setSaveConsumer(value -> target.finalDuelEventChance = value)
                            .build());
                }, field -> field.getDeclaringClass() == NoellesRolesConfig.class
                        && field.getName().equals("finalDuelEventChance"));

        OnConfigSynced.EVENT.register((id, client) -> {
            if (id.equals(NoellesRolesConfig.class.getName())) {
                lastSynced = settings(NoellesRolesConfig.instance());
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> lastSynced = null);
        NoellesRolesConfig.HANDLER.getHandler().registerSaveListener((holder, config) -> {
            // 单机与内置服务器共用配置实例，只有远程管理员修改决斗选项时才发包。
            Minecraft client = Minecraft.getInstance();
            if (lastSynced != null && client.isSameThread() && !client.hasSingleplayerServer()
                    && client.player != null && client.player.hasPermissions(2)) {
                var next = settings(config);
                if (!next.equals(lastSynced)) ClientPlayNetworking.send(next);
            }
            return InteractionResult.PASS;
        });
    }

    private static FinalDuelSettingsC2SPacket settings(NoellesRolesConfig config) {
        return new FinalDuelSettingsC2SPacket(config.enableFinalDuelEvent, config.finalDuelEventChance);
    }
}
