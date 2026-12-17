package io.wifi.starrailexpress.client.tutorial;

import io.wifi.starrailexpress.SRE;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * 首次进入多人服务器时显示的新手教程询问。所有状态和世界创建都只在物理客户端执行。
 */
public final class FirstJoinTutorialClient {
    private static final Path STATE_FILE = FabricLoader.getInstance().getConfigDir()
            .resolve("starrailexpress/first_join_tutorial_servers.txt");
    private static final String BASE_WORLD_NAME = "瑞科德列车新手教程";
    private static final String STRUCTURE_ID = "minecraft:1";
    private static boolean initialized;
    private static boolean creatingWorld;
    private static boolean structurePending;
    private static String pendingWorldName;

    private FirstJoinTutorialClient() {
    }

    public static void register() {
        if (initialized) return;
        initialized = true;
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> {
            if (client.isSingleplayer() || client.getCurrentServer() == null) return;
            String serverKey = serverKey(client);
            if (serverKey.isBlank() || hasSeen(serverKey)) return;
            client.setScreen(new PromptScreen(client.screen, serverKey));
        }));
        ClientTickEvents.END_CLIENT_TICK.register(FirstJoinTutorialClient::tick);
    }

    private static void tick(Minecraft client) {
        if (creatingWorld && client.level == null && client.getConnection() == null) {
            creatingWorld = false;
            String worldName = pendingWorldName;
            pendingWorldName = null;
            if (worldName != null) {
                WorldOpenFlows flows = client.createWorldOpenFlows();
                LevelSettings settings = new LevelSettings(
                        worldName, GameType.SURVIVAL, false, Difficulty.NORMAL, true,
                        new GameRules(), WorldDataConfiguration.DEFAULT);
                flows.createFreshLevel(worldName, settings,
                        new WorldOptions(WorldOptions.randomSeed(), false, false),
                        FirstJoinTutorialClient::flatDimensions, new TitleScreen(false));
                // createFreshLevel 启动的是本地单人存档，远程服务器不会收到任何生成请求。
                structurePending = true;
            }
        }
        if (structurePending && client.isSingleplayer() && client.level != null
                && client.getSingleplayerServer() != null) {
            structurePending = false;
            placeStructure(client);
        }
    }

    private static WorldDimensions flatDimensions(net.minecraft.core.RegistryAccess registryAccess) {
        WorldDimensions normal = WorldPresets.createNormalWorldDimensions(registryAccess);
        FlatLevelGeneratorSettings settings = FlatLevelGeneratorSettings.getDefault(
                registryAccess.lookupOrThrow(Registries.BIOME),
                registryAccess.lookupOrThrow(Registries.STRUCTURE_SET),
                registryAccess.lookupOrThrow(Registries.PLACED_FEATURE));
        settings = settings.withBiomeAndLayers(
                List.of(new FlatLayerInfo(1, Blocks.BEDROCK), new FlatLayerInfo(3, Blocks.DIRT),
                        new FlatLayerInfo(1, Blocks.GRASS_BLOCK)), Optional.empty(), settings.getBiome());
        return normal.replaceOverworldGenerator(registryAccess, new FlatLevelSource(settings));
    }

    private static void placeStructure(Minecraft client) {
        var server = client.getSingleplayerServer();
        server.execute(() -> server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4),
                "place template " + STRUCTURE_ID + " 0 4 0"));
    }

    private static String serverKey(Minecraft client) {
        var data = client.getCurrentServer();
        return data == null ? "" : data.ip.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static boolean hasSeen(String key) {
        try {
            return Files.exists(STATE_FILE) && Files.readAllLines(STATE_FILE, StandardCharsets.UTF_8).contains(key);
        } catch (IOException e) {
            SRE.LOGGER.warn("读取首次加入教程状态失败", e);
            return false;
        }
    }

    private static void markSeen(String key) {
        try {
            Files.createDirectories(STATE_FILE.getParent());
            if (!hasSeen(key)) Files.writeString(STATE_FILE, key + System.lineSeparator(), StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException e) {
            SRE.LOGGER.warn("保存首次加入教程状态失败", e);
        }
    }

    private static String nextWorldName(Minecraft client) {
        String name = BASE_WORLD_NAME;
        int suffix = 2;
        while (client.getLevelSource().levelExists(name)) name = BASE_WORLD_NAME + "-" + suffix++;
        return name;
    }

    private static final class PromptScreen extends Screen {
        private final Screen parent;
        private final String serverKey;

        private PromptScreen(Screen parent, String serverKey) {
            super(Component.translatable("first_join_tutorial.title"));
            this.parent = parent;
            this.serverKey = serverKey;
        }

        @Override
        protected void init() {
            int center = width / 2;
            addRenderableWidget(Button.builder(Component.translatable("first_join_tutorial.start"), button -> {
                markSeen(serverKey);
                creatingWorld = true;
                pendingWorldName = nextWorldName(minecraft);
                minecraft.disconnect(new TitleScreen(false));
                minecraft.setScreen(null);
            }).bounds(center - 105, height / 2 + 18, 100, 20).build());
            addRenderableWidget(Button.builder(Component.translatable("first_join_tutorial.skip"), button -> {
                markSeen(serverKey);
                minecraft.setScreen(parent);
            }).bounds(center + 5, height / 2 + 18, 100, 20).build());
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(graphics, mouseX, mouseY, partialTick);
            graphics.drawCenteredString(font, title, width / 2, height / 2 - 42, 0xFFFFFF);
            graphics.drawCenteredString(font, Component.translatable("first_join_tutorial.message"), width / 2,
                    height / 2 - 15, 0xD8D8D8);
            super.render(graphics, mouseX, mouseY, partialTick);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
