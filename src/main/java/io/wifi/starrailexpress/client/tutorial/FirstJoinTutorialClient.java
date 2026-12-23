package io.wifi.starrailexpress.client.tutorial;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.storage.LevelResource;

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
    private static final ResourceLocation STRUCTURE_ID = SRE.id("tutorial/start");
    private static boolean initialized;
    private static Request requested;
    private static PendingJoin pendingJoin;

    private record Request(String serverKey, String worldName) {}
    private record PendingJoin(MinecraftServer server, String serverKey) {}

    private FirstJoinTutorialClient() {
    }

    public static void register() {
        if (initialized) return;
        initialized = true;
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> {
            PendingJoin join = pendingJoin;
            pendingJoin = null;
            if (join != null && join.server() == client.getSingleplayerServer() && client.player != null) {
                var playerId = client.player.getUUID();
                join.server().execute(() -> {
                    ServerPlayer player = join.server().getPlayerList().getPlayer(playerId);
                    if (player != null && placeStructure(player)) {
                        client.execute(() -> markSeen(join.serverKey()));
                    }
                });
                return;
            }
            if (client.isSingleplayer() || client.getCurrentServer() == null) return;
            String serverKey = serverKey(client);
            if (serverKey.isBlank() || hasSeen(serverKey)) return;
            client.setScreen(new PromptScreen(client.screen, serverKey));
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> pendingJoin = null);
        ClientTickEvents.END_CLIENT_TICK.register(FirstJoinTutorialClient::tick);
    }

    private static void tick(Minecraft client) {
        if (requested == null || client.level != null || client.getConnection() != null) return;
        Request request = requested;
        requested = null;
        LevelSettings settings = new LevelSettings(request.worldName(), GameType.SURVIVAL, false, Difficulty.NORMAL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        client.createWorldOpenFlows().createFreshLevel(request.worldName(), settings,
                new WorldOptions(WorldOptions.randomSeed(), false, false),
                FirstJoinTutorialClient::flatDimensions, new TitleScreen(false));
        // 创建失败时原版也会正常返回，只有本次真正启动的内置服务器才能接收模板。
        var server = client.getSingleplayerServer();
        if (server != null && server.getWorldPath(LevelResource.ROOT).normalize().endsWith(request.worldName())) {
            pendingJoin = new PendingJoin(server, request.serverKey());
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

    private static boolean placeStructure(ServerPlayer player) {
        var level = player.serverLevel();
        var template = level.getServer().getStructureManager().get(STRUCTURE_ID);
        BlockPos spawn = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, player.blockPosition());
        // 模板中的命令方块在 (2, 0, 1)，顶部按钮应位于出生点正前方两格。
        BlockPos origin = spawn.offset(-2, 0, 1);
        if (template.isEmpty() || !template.get().placeInWorld(level, origin, origin,
                new StructurePlaceSettings(), level.random, Block.UPDATE_CLIENTS)
                || !level.getBlockState(origin.offset(2, 1, 1)).is(Blocks.STONE_BUTTON)
                || !level.getBlockState(origin.offset(2, 0, 1)).is(Blocks.COMMAND_BLOCK)) {
            SRE.LOGGER.warn("无法放置教程结构 {}，下次进入服务器时将再次提示", STRUCTURE_ID);
            return false;
        }
        player.teleportTo(level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0F, 16F);
        return true;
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
                requested = new Request(serverKey, nextWorldName(minecraft));
                minecraft.disconnect(new TitleScreen(false));
                minecraft.setScreen(null);
            }).bounds(center - 105, height / 2 + 18, 100, 20).build());
            addRenderableWidget(Button.builder(Component.translatable("first_join_tutorial.skip"), button -> {
                markSeen(serverKey);
                minecraft.setScreen(parent);
            }).bounds(center + 5, height / 2 + 18, 100, 20).build());
        }

        @Override
        public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            UiSurface.backdrop(graphics, width, height);
            int pw = Math.min(340, width - 32);
            int ph = 132;
            int px = (width - pw) / 2;
            int py = (height - ph) / 2;
            UiSurface.modalFrame(graphics, font, px, py, pw, ph, title, null, SRETheme.GOLD);
            graphics.drawCenteredString(font, Component.translatable("first_join_tutorial.message"), width / 2,
                    py + 44, SRETheme.BODY);
            super.render(graphics, mouseX, mouseY, partialTick);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
