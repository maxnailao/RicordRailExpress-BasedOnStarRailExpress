package org.agmas.noellesroles.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.util.SREClientUtils;
import io.wifi.starrailexpress.event.AllowOtherCameraType;
import io.wifi.starrailexpress.event.OnGettingPlayerSkin;
import io.wifi.starrailexpress.event.OnGettingPlayerSkin.PlayerSkinResult;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.FastColor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 雪原猎手「狙击姿态」地表纹理伪装管理器（客户端）：
 * <ul>
 *   <li>趴下持续 10 秒后，将雪原猎手的皮肤纹理动态替换为身下方块的顶面纹理（1:1 像素平铺至 64x64 玩家皮肤基础层，外层透明并隐藏披风）。</li>
 *   <li>完整兼容雪片（1-8 层）、细雪、羊毛地毯、苔藓地毯、下半砖、楼梯以及草方块/树叶等生物群系着色方块。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class SnowHunterCamouflageManager {

    private static final int MAX_CACHE_SIZE = 64;
    private static final AtomicInteger TEXTURE_COUNTER = new AtomicInteger(0);
    private static final Map<CamoKey, CachedSkin> CACHE = new LinkedHashMap<>(32, 0.75f, true);
    private static boolean registered = false;
    private static boolean wasLocalInSniperStance = false;

    private record CamoKey(ResourceLocation spriteId, int tintRgb, int fallbackMapColor) {
    }

    private record CachedSkin(ResourceLocation textureId, DynamicTexture texture) {
    }

    private record SurfaceSample(BlockPos pos, BlockState state) {
    }

    private SnowHunterCamouflageManager() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        OnGettingPlayerSkin.EVENT.register(SnowHunterCamouflageManager::onGetPlayerSkin);
        // 狙击姿态下放开 F5 切换人称限制（支持第一人称 / 第三人称背面 / 第三人称正面自由切换）
        AllowOtherCameraType.EVENT.register((original, localPlayer) -> {
            if (localPlayer != null && isInSniperStance(localPlayer)) {
                return switch (original) {
                    case FIRST_PERSON -> AllowOtherCameraType.ReturnCameraType.FIRST_PERSON;
                    case THIRD_PERSON_BACK -> AllowOtherCameraType.ReturnCameraType.THIRD_PERSON_BACK;
                    case THIRD_PERSON_FRONT -> AllowOtherCameraType.ReturnCameraType.THIRD_PERSON_FRONT;
                };
            }
            return AllowOtherCameraType.ReturnCameraType.NO_CHANGE;
        });
        // 退出狙击姿态时无条件将底层 options.cameraType 复位为第一人称（绕开 getCameraType 已被 GameOptionsMixin 覆写的影响），
        // 避免下次重新进入狙击姿态时直接跳到上一次残留的第三人称视角；
        // 同时让伏地中的雪原猎手躯干朝向平滑跟随准星偏航，避免身体僵直与枪口夹角过大
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != null) {
                for (Player p : client.level.players()) {
                    if (isInSniperStance(p)) {
                        float diff = net.minecraft.util.Mth.wrapDegrees(p.yHeadRot - p.yBodyRot);
                        if (Math.abs(diff) > 12.0F) {
                            p.yBodyRot += diff * 0.35F;
                        }
                    }
                }
            }
            boolean nowInStance = client.player != null && isInSniperStance(client.player);
            if (wasLocalInSniperStance && !nowInStance && client.options != null) {
                client.options.setCameraType(CameraType.FIRST_PERSON);
            }
            wasLocalInSniperStance = nowInStance;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            wasLocalInSniperStance = false;
            clearCache();
        }));
    }

    public static void clearCache() {
        Minecraft client = Minecraft.getInstance();
        for (CachedSkin cached : CACHE.values()) {
            try {
                if (client != null && client.getTextureManager() != null) {
                    client.getTextureManager().release(cached.textureId());
                } else {
                    cached.texture().close();
                }
            } catch (Exception ignored) {
            }
        }
        CACHE.clear();
    }

    /** 供客户端各渲染 Mixin 统一判断该玩家当前是否处于有效「狙击姿态」。 */
    public static boolean isInSniperStance(@Nullable Player player) {
        if (player == null || SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) {
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        if (!SREClient.gameComponent.isRole(player, ModRoles.SNOW_HUNTER)) {
            return false;
        }
        var comp = ModComponents.SNOW_HUNTER.maybeGet(player).orElse(null);
        return comp != null && comp.isSniperStance();
    }

    /** 供客户端渲染判断该玩家当前是否已激活「狙击姿态」地表纹理伪装（满 10 秒）。 */
    public static boolean isCamouflaged(@Nullable Player player) {
        if (!isInSniperStance(player)) {
            return false;
        }
        var comp = ModComponents.SNOW_HUNTER.maybeGet(player).orElse(null);
        return comp != null && comp.isCamouflaged();
    }

    /** 供客户端模型属性判断雪原猎手当前是否正在释放雷达扫描技能（本人与远端玩家均可见）。 */
    public static boolean isRadarActive(@Nullable Player player) {
        if (player == null || SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) {
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        if (!SREClient.gameComponent.isRole(player, ModRoles.SNOW_HUNTER)) {
            return false;
        }
        var comp = ModComponents.SNOW_HUNTER.maybeGet(player).orElse(null);
        return comp != null && comp.isRadarActive();
    }

    private static @Nullable PlayerSkinResult onGetPlayerSkin(AbstractClientPlayer player) {
        if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) {
            return null;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            return null;
        }
        if (!SREClient.gameComponent.isRole(player, ModRoles.SNOW_HUNTER)) {
            return null;
        }
        var comp = ModComponents.SNOW_HUNTER.maybeGet(player).orElse(null);
        if (comp == null || !comp.isCamouflaged()) {
            return null;
        }

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level == null) {
            return null;
        }

        ResourceLocation camoTexture = getOrBuildCamoTexture(client, player);
        if (camoTexture == null) {
            return null;
        }

        PlayerSkin.Model model = SREClientUtils.getPlayerOriginalSkin(player).model();
        return PlayerSkinResult.playerSkin(camoTexture, model);
    }

    private static @Nullable ResourceLocation getOrBuildCamoTexture(Minecraft client, AbstractClientPlayer player) {
        Level level = player.level();
        SurfaceSample sample = resolveSurfaceBlock(level, player);
        if (sample == null) {
            return null;
        }

        BlockState state = sample.state();
        BlockPos pos = sample.pos();

        BakedModel model = client.getBlockRenderer().getBlockModel(state);
        BakedQuad topQuad = findTopFaceQuad(model, state);
        TextureAtlasSprite sprite = topQuad != null ? topQuad.getSprite() : model.getParticleIcon();
        if (sprite == null) {
            return null;
        }

        int tintRgb = -1;
        if (topQuad != null && topQuad.isTinted()) {
            tintRgb = client.getBlockColors().getColor(state, level, pos, topQuad.getTintIndex());
        } else if (topQuad == null) {
            int probeTint = client.getBlockColors().getColor(state, level, pos, 0);
            if (probeTint != -1) {
                tintRgb = probeTint;
            }
        }

        ResourceLocation spriteId = sprite.contents().name();
        int mapColor = state.getMapColor(level, pos).col;
        CamoKey key = new CamoKey(spriteId, tintRgb, mapColor);

        CachedSkin existing = CACHE.get(key);
        if (existing != null) {
            return existing.textureId();
        }

        NativeImage skinImage = buildCamoSkinImage(client, spriteId, tintRgb, mapColor);
        if (skinImage == null) {
            return null;
        }

        if (CACHE.size() >= MAX_CACHE_SIZE) {
            Iterator<Map.Entry<CamoKey, CachedSkin>> it = CACHE.entrySet().iterator();
            if (it.hasNext()) {
                Map.Entry<CamoKey, CachedSkin> oldest = it.next();
                it.remove();
                try {
                    client.getTextureManager().release(oldest.getValue().textureId());
                } catch (Exception ignored) {
                }
            }
        }

        DynamicTexture dynamicTexture = new DynamicTexture(skinImage);
        String regName = "snow_hunter_camo_" + TEXTURE_COUNTER.incrementAndGet();
        ResourceLocation textureId = client.getTextureManager().register(regName, dynamicTexture);
        CACHE.put(key, new CachedSkin(textureId, dynamicTexture));
        return textureId;
    }

    /**
     * 解析玩家身下的真实地表方块：
     * <ol>
     *   <li>优先检查脚所在格 {@code player.blockPosition()}，兼容雪片（1-7 层）、地毯（羊毛/苔藓地毯）、细雪、下半砖等覆盖层方块；</li>
     *   <li>否则向下探测 {@code y - 0.15}、{@code blockPosition().below()} 与 {@code getOnPos()}，兼容满层雪、整方块、上砖、方块边缘等情况。</li>
     * </ol>
     */
    private static @Nullable SurfaceSample resolveSurfaceBlock(Level level, Player player) {
        BlockPos feetPos = player.blockPosition();
        BlockState feetState = level.getBlockState(feetPos);
        if (isGroundCoverBlock(feetState)) {
            return new SurfaceSample(feetPos, feetState);
        }
        if (isValidSolidSurface(level, feetPos, feetState)) {
            return new SurfaceSample(feetPos, feetState);
        }

        BlockPos slightlyBelow = BlockPos.containing(player.getX(), player.getY() - 0.15D, player.getZ());
        BlockState belowState = level.getBlockState(slightlyBelow);
        if (isGroundCoverBlock(belowState) || isValidModelSurface(belowState)) {
            return new SurfaceSample(slightlyBelow, belowState);
        }

        BlockPos directBelow = feetPos.below();
        BlockState directBelowState = level.getBlockState(directBelow);
        if (isGroundCoverBlock(directBelowState) || isValidModelSurface(directBelowState)) {
            return new SurfaceSample(directBelow, directBelowState);
        }

        BlockPos onPos = player.getOnPos();
        BlockState onState = level.getBlockState(onPos);
        if (isGroundCoverBlock(onState) || isValidModelSurface(onState)) {
            return new SurfaceSample(onPos, onState);
        }

        BlockPos deeper = directBelow.below();
        BlockState deeperState = level.getBlockState(deeper);
        if (isGroundCoverBlock(deeperState) || isValidModelSurface(deeperState)) {
            return new SurfaceSample(deeper, deeperState);
        }

        return null;
    }

    private static boolean isGroundCoverBlock(BlockState state) {
        if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) {
            return false;
        }
        return state.getBlock() instanceof SnowLayerBlock
                || state.getBlock() instanceof CarpetBlock
                || state.is(BlockTags.WOOL_CARPETS)
                || state.is(Blocks.MOSS_CARPET)
                || state.is(Blocks.SNOW)
                || state.is(Blocks.POWDER_SNOW);
    }

    private static boolean isValidSolidSurface(Level level, BlockPos pos, BlockState state) {
        if (!isValidModelSurface(state)) {
            return false;
        }
        return !state.getCollisionShape(level, pos).isEmpty();
    }

    private static boolean isValidModelSurface(BlockState state) {
        return !state.isAir()
                && state.getFluidState().isEmpty()
                && state.getRenderShape() == RenderShape.MODEL;
    }

    /**
     * 获取方块顶面（UP）的 BakedQuad：
     * 先查 Direction.UP（完整方块），再查 unculled quads 中朝向 UP 的面（雪片 1-7 层、地毯、下半砖等非满高方块都在 unculled 列表里）。
     */
    private static @Nullable BakedQuad findTopFaceQuad(BakedModel model, BlockState state) {
        RandomSource random = RandomSource.create(42L);
        List<BakedQuad> upQuads = model.getQuads(state, Direction.UP, random);
        if (!upQuads.isEmpty()) {
            return upQuads.getFirst();
        }
        random.setSeed(42L);
        List<BakedQuad> generalQuads = model.getQuads(state, null, random);
        BakedQuad fallback = null;
        for (BakedQuad quad : generalQuads) {
            if (quad.getDirection() == Direction.UP) {
                return quad;
            }
            if (fallback == null) {
                fallback = quad;
            }
        }
        return fallback;
    }

    /**
     * 将 16x16（或任意分辨率）方块顶面贴图按 1:1 像素比例平铺到 64x64 标准玩家皮肤基础层 UV 区域。
     * 外层装饰层（帽子、外套、袖子、裤腿）保持全透明，避免双层叠块穿帮，贴近真实地表像素颗粒度。
     */
    private static @Nullable NativeImage buildCamoSkinImage(Minecraft client, ResourceLocation spriteId,
            int tintRgb, int fallbackMapColor) {
        ResourceLocation texLoc = ResourceLocation.fromNamespaceAndPath(
                spriteId.getNamespace(), "textures/" + spriteId.getPath() + ".png");

        NativeImage tile = null;
        try {
            Optional<Resource> resOpt = client.getResourceManager().getResource(texLoc);
            if (resOpt.isPresent()) {
                try (InputStream in = resOpt.get().open()) {
                    tile = NativeImage.read(in);
                }
            }
        } catch (Exception e) {
            Noellesroles.LOGGER.debug("Failed to read block texture {} for snow hunter camo", texLoc, e);
        }

        NativeImage skin = new NativeImage(NativeImage.Format.RGBA, 64, 64, true);
        // 整张皮肤先清零透明，确保所有外层区域（hat/jacket/sleeves/pants）不渲染多余空壳
        skin.fillRect(0, 0, 64, 64, 0x00000000);

        try {
            if (tile != null && tile.getWidth() > 0 && tile.getHeight() > 0) {
                final NativeImage sourceTile = tile;
                // 兼容动态长条贴图（如 16x512），只采样第一帧方形区域
                int frameW = sourceTile.getWidth();
                int frameH = Math.min(sourceTile.getHeight(), frameW);

                fillSkinBaseRegions(skin, (u, v) -> {
                    int sx = Math.floorMod(u * frameW / 16, frameW);
                    int sy = Math.floorMod(v * frameH / 16, frameH);
                    int abgr = sourceTile.getPixelRGBA(sx, sy);
                    return applyTintAndOpaque(abgr, tintRgb, fallbackMapColor);
                });
            } else {
                // 极端情况（动态程序化模组方块无静态 PNG）：用地图色生成微质感纯色伪装皮肤
                int baseR = (fallbackMapColor >> 16) & 0xFF;
                int baseG = (fallbackMapColor >> 8) & 0xFF;
                int baseB = fallbackMapColor & 0xFF;
                fillSkinBaseRegions(skin, (u, v) -> {
                    int hash = ((u * 73856093) ^ (v * 19349663)) & 15;
                    int delta = hash - 8;
                    int r = Math.clamp(baseR + delta, 0, 255);
                    int g = Math.clamp(baseG + delta, 0, 255);
                    int b = Math.clamp(baseB + delta, 0, 255);
                    return FastColor.ABGR32.color(255, b, g, r);
                });
            }
        } finally {
            if (tile != null) {
                tile.close();
            }
        }

        return skin;
    }

    @FunctionalInterface
    private interface PixelSampler {
        int sampleAbgr(int u, int v);
    }

    /** 仅填充 64x64 标准玩家皮肤的 6 块基础身体 UV 区域（头、躯干、左/右臂、左/右腿）。 */
    private static void fillSkinBaseRegions(NativeImage skin, PixelSampler sampler) {
        fillRegion(skin, 0, 0, 32, 16, sampler);   // Head base
        fillRegion(skin, 0, 16, 16, 16, sampler);  // Right Leg base
        fillRegion(skin, 16, 16, 24, 16, sampler); // Body base
        fillRegion(skin, 40, 16, 16, 16, sampler); // Right Arm base
        fillRegion(skin, 16, 48, 16, 16, sampler); // Left Leg base
        fillRegion(skin, 32, 48, 16, 16, sampler); // Left Arm base
    }

    private static void fillRegion(NativeImage skin, int x0, int y0, int width, int height, PixelSampler sampler) {
        for (int y = y0; y < y0 + height; y++) {
            for (int x = x0; x < x0 + width; x++) {
                skin.setPixelRGBA(x, y, sampler.sampleAbgr(x, y));
            }
        }
    }

    private static int applyTintAndOpaque(int abgr, int tintRgb, int fallbackMapColor) {
        int a = FastColor.ABGR32.alpha(abgr);
        int r = FastColor.ABGR32.red(abgr);
        int g = FastColor.ABGR32.green(abgr);
        int b = FastColor.ABGR32.blue(abgr);

        // 若方块纹理含透明镂空像素（如树叶、花草类），混合地图底色避免露出黑色空洞
        if (a < 200) {
            int fbR = (fallbackMapColor >> 16) & 0xFF;
            int fbG = (fallbackMapColor >> 8) & 0xFF;
            int fbB = fallbackMapColor & 0xFF;
            float alphaF = a / 255.0f;
            r = Math.round(r * alphaF + fbR * (1.0f - alphaF));
            g = Math.round(g * alphaF + fbG * (1.0f - alphaF));
            b = Math.round(b * alphaF + fbB * (1.0f - alphaF));
        }

        if (tintRgb != -1) {
            int tr = (tintRgb >> 16) & 0xFF;
            int tg = (tintRgb >> 8) & 0xFF;
            int tb = tintRgb & 0xFF;
            r = (r * tr) / 255;
            g = (g * tg) / 255;
            b = (b * tb) / 255;
        }

        return FastColor.ABGR32.color(255, Math.clamp(b, 0, 255), Math.clamp(g, 0, 255), Math.clamp(r, 0, 255));
    }
}
