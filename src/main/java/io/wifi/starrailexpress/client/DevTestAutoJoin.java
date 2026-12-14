package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;

import java.util.List;
import java.util.Locale;

/**
 * 开发端测试模式：开启后，每次启动客户端都会自动进入测试存档。
 * <p>
 * 只在开发环境（{@link FabricLoader#isDevelopmentEnvironment()}）注册，正式导出的 jar 里不会执行。
 * 存档 ID 取自 {@link SREClientConfig#devTestWorldId}，默认 {@code aaaabakacanyuecat}。
 * <p>
 * 只尝试一次：进入世界后不再重复触发；从世界退出回到主菜单也不会再次进入。
 */
@Environment(EnvType.CLIENT)
public final class DevTestAutoJoin {

    /** 进入世界前在主菜单停留的 tick 数，避免主菜单刚创建时立刻切屏导致初始化冲突。 */
    private static final int WAIT_TICKS = 20;

    private static boolean attempted = false;
    private static int titleScreenTicks = 0;

    private DevTestAutoJoin() {
    }

    public static void register() {
        // 只在 IDEA 等开发环境注册；正式导出的客户端里这段逻辑完全不生效。
        if (!FabricLoader.getInstance().isDevelopmentEnvironment()) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(DevTestAutoJoin::tick);
    }

    private static void tick(Minecraft client) {
        if (attempted) {
            return;
        }
        if (client.level != null || !(client.screen instanceof TitleScreen)) {
            titleScreenTicks = 0;
            return;
        }

        SREClientConfig config = SREClientConfig.instance();
        if (config == null || !config.devTestMode) {
            titleScreenTicks = 0;
            return;
        }

        if (++titleScreenTicks < WAIT_TICKS) {
            return;
        }
        attempted = true;

        String requested = config.devTestWorldId;
        if (requested == null || requested.isBlank()) {
            requested = "aaaabakacanyuecat";
        }

        String levelId = resolveLevelId(client, requested);
        if (levelId == null) {
            SRE.LOGGER.warn("[DevTestMode] 测试存档 {} 不存在（应放在 {}），跳过自动进入。",
                    requested, client.getLevelSource().getBaseDir().resolve(requested));
            return;
        }

        final String resolvedId = levelId;
        SRE.LOGGER.info("[DevTestMode] 测试模式已开启，自动进入存档 {}（{}）。", requested, resolvedId);
        client.createWorldOpenFlows().openWorld(resolvedId,
                () -> SRE.LOGGER.warn("[DevTestMode] 自动进入存档 {} 失败。", resolvedId));
    }

    /**
     * 把“存档名”解析成文件夹 ID。
     * 单机存档的文件夹名（level id）和世界显示名可能不同，所以先按文件夹名找，
     * 再按 level.dat 里的世界名匹配；开发期的测试存档文件夹叫 {@code world}，显示名则是
     * {@code aaabakacanyuecat}，两者都能命中。
     */
    private static String resolveLevelId(Minecraft client, String requested) {
        LevelStorageSource source = client.getLevelSource();
        if (source.levelExists(requested)) {
            return requested;
        }
        try {
            LevelStorageSource.LevelCandidates candidates = source.findLevelCandidates();
            List<LevelSummary> summaries = source.loadLevelSummaries(candidates).join();
            String normalizedTarget = normalizeWorldName(requested);
            for (LevelSummary summary : summaries) {
                if (summary.getLevelName().equalsIgnoreCase(requested)) {
                    return summary.getLevelId();
                }
            }
            // 允许开头 a 的数量写错（例如 aaaabakacanyuecat / aaabakacanyuecat）
            for (LevelSummary summary : summaries) {
                if (normalizeWorldName(summary.getLevelName()).equals(normalizedTarget)) {
                    return summary.getLevelId();
                }
            }
        } catch (Exception e) {
            SRE.LOGGER.warn("[DevTestMode] 读取存档列表失败。", e);
        }
        return null;
    }

    private static String normalizeWorldName(String name) {
        String normalized = name.trim().toLowerCase(Locale.ROOT);
        int i = 0;
        while (i < normalized.length() && normalized.charAt(i) == 'a') {
            i++;
        }
        return normalized.substring(i);
    }
}
