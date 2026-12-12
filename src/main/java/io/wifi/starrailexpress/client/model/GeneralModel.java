package io.wifi.starrailexpress.client.model;

import io.wifi.starrailexpress.client.disguise.ClientDisguiseSkinResolver;
import io.wifi.starrailexpress.client.util.SkinAssetIndex;
import io.wifi.starrailexpress.content.item.SkinableItem;
import io.wifi.starrailexpress.index.SRECosmetics;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ItemSkinManager;
import io.wifi.starrailexpress.util.ShengxuanSkinHandler;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;

public class GeneralModel implements UnbakedModel, BakedModel {

    /**
     * indexed by skin, then variant!
     */
    private final Map<String, Map<GeneralModelLoadingPlugin.Variant, BakedModel>> bakeModels = new HashMap<>();
    private final UnbakedModel defaultUnbakedModel;
    private final ModelResourceLocation defaultModelLocation;
    private BakedModel defaultBakedModel = null;
    private String itemType;

    /**
     * 物品模型「最靠前的 Z」——贴纸渲染用它决定贴纸平面落在哪。
     *
     * <p>
     * 物品模型的顶点在 [0,1]³ 里：2D 平面物品的正面在 z≈0.53125，
     * 而 3D 皮肤（爪子 / 星光刀这类）在 +Z 方向可能更厚。贴纸如果固定画在 0.53125，
     * 在 3D 皮肤上就会被模型包在里面看不见。这里在烘焙时逐模型取所有 quad 的最大 Z，
     * 贴纸平面放在「整个模型最前面」再往 +Z 让 0.002，保证任何皮肤下都看得到。
     */
    private static final float DEFAULT_STICKER_FRONT_Z = 0.53125F;
    private final Map<BakedModel, Float> stickerFrontZ = new IdentityHashMap<>();

    /**
     * 当前这次物品渲染实际使用到的模型正面 Z（由 {@link #emitItemQuads} 写入，
     * 随后由贴纸渲染阶段读取）。用 ThreadLocal 是因为渲染线程固定、且物品渲染可能嵌套。
     */
    private static final ThreadLocal<Float> CURRENT_STICKER_FRONT_Z = ThreadLocal
            .withInitial(() -> DEFAULT_STICKER_FRONT_Z);

    /** 当前物品渲染的贴纸平面 Z（没有经过 {@link #emitItemQuads} 时是 2D 默认值）。 */
    public static float peekStickerFrontZ() {
        return CURRENT_STICKER_FRONT_Z.get();
    }

    /** 每次物品开始渲染前重置，避免上一个物品（尤其是 3D 皮肤）的 Z 漏给下一个物品。 */
    public static void resetStickerFrontZ() {
        CURRENT_STICKER_FRONT_Z.set(DEFAULT_STICKER_FRONT_Z);
    }

    /**
     * 渲染管线当前正在渲染的 stack 与持有者实体（由 ItemRendererRenderStackMixin 成对 push/pop）。
     * 使用栈结构确保嵌套物品渲染安全，既消除跨玩家污染，又支持伪装/变形职业实时套用目标玩家武器皮肤。
     */
    private static final ThreadLocal<List<ItemStack>> RENDER_STACK_CHAIN = ThreadLocal.withInitial(ArrayList::new);
    private static final ThreadLocal<List<LivingEntity>> RENDER_ENTITY_CHAIN = ThreadLocal.withInitial(ArrayList::new);

    public static void pushCurrentRenderStack(@Nullable ItemStack stack) {
        RENDER_STACK_CHAIN.get().add(stack);
    }

    public static void popCurrentRenderStack() {
        List<ItemStack> list = RENDER_STACK_CHAIN.get();
        if (!list.isEmpty()) {
            list.remove(list.size() - 1);
        }
    }

    public static void setCurrentRenderStack(@Nullable ItemStack stack) {
        List<ItemStack> list = RENDER_STACK_CHAIN.get();
        list.clear();
        if (stack != null && !stack.isEmpty()) {
            list.add(stack);
        }
    }

    @Nullable
    private static ItemStack peekCurrentRenderStack() {
        List<ItemStack> list = RENDER_STACK_CHAIN.get();
        return list.isEmpty() ? null : list.get(list.size() - 1);
    }

    public static void pushCurrentRenderEntity(@Nullable LivingEntity entity) {
        RENDER_ENTITY_CHAIN.get().add(entity);
    }

    public static void popCurrentRenderEntity() {
        List<LivingEntity> list = RENDER_ENTITY_CHAIN.get();
        if (!list.isEmpty()) {
            list.remove(list.size() - 1);
        }
    }

    @Nullable
    private static LivingEntity peekCurrentRenderEntity() {
        List<LivingEntity> list = RENDER_ENTITY_CHAIN.get();
        return list.isEmpty() ? null : list.get(list.size() - 1);
    }

    public GeneralModel(String itemType, ModelResourceLocation defaulLocation, UnbakedModel defaultUnbakedModel) {
        this.defaultUnbakedModel = defaultUnbakedModel;
        this.defaultModelLocation = defaulLocation;
        this.itemType = itemType;
    }

    /** 供 ItemOverrides Mixin 判定该包装模型是否为弓/弩类型 */
    public String getItemType() {
        return itemType;
    }

    @Override
    public Collection<ResourceLocation> getDependencies() {
        return defaultUnbakedModel.getDependencies();
    }

    @Override
    public void resolveParents(Function<ResourceLocation, UnbakedModel> modelLoader) {
        defaultUnbakedModel.resolveParents(modelLoader);
    }

    @Override
    public @Nullable BakedModel bake(ModelBaker baker, Function<Material, TextureAtlasSprite> textureGetter,
            ModelState settings) {
        var itml = defaultModelLocation.id();
        defaultBakedModel = baker.bake(itml.withPath("item/" + itml.getPath()),
                settings);
        registerStickerFrontZ(defaultBakedModel);
        for (ItemSkinManager.Skin skin : ItemSkinManager.getSkins(itemType).values()) {
            Map<GeneralModelLoadingPlugin.Variant, BakedModel> variantMap = new HashMap<>();
            for (GeneralModelLoadingPlugin.Variant variant : GeneralModelLoadingPlugin.Variant.values()) {
                // pulling 系列仅弓 / 弩需要，其它类型无 <皮肤>_pulling_x.json，跳过
                if (variant.getSerializedName().startsWith("pulling")
                        && !ItemSkinManager.SkinTypes.BOW.equals(itemType)
                        && !ItemSkinManager.SkinTypes.CROSSBOW.equals(itemType)) {
                    continue;
                }
                var modelLocation = GeneralModelLoadingPlugin.getModelLocation(itemType, skin.getName(), variant);
                // 皮肤素材包未安装时对应模型 JSON 不存在，跳过避免 baker.bake 刷缺失模型错误
                if (!SkinAssetIndex.hasModel(modelLocation)) {
                    continue;
                }
                var bakedModel = baker.bake(modelLocation, settings);
                if (bakedModel != null) {
                    registerStickerFrontZ(bakedModel);
                    variantMap.put(variant, bakedModel);
                }
            }
            if (!variantMap.isEmpty() && !"default".equals(skin.getName())) {
                bakeModels.put(skin.getName(), variantMap);
            }
        }

        return this;
    }

    /**
     * 记录某个烘焙模型「最靠前的 Z」，供贴纸平面定位。
     * 取所有方向 + 无方向的 quad 顶点 Z 的最大值；取不到时保持默认值。
     */
    private void registerStickerFrontZ(@Nullable BakedModel model) {
        if (model == null) {
            return;
        }
        try {
            stickerFrontZ.put(model, computeStickerFrontZ(model));
        } catch (RuntimeException ignored) {
            // 个别第三方 BakedModel 的 getQuads 可能不支持（FRAPI 模型），退回默认平面即可
        }
    }

    private static float computeStickerFrontZ(BakedModel model) {
        RandomSource random = RandomSource.create(42L);
        float max = -Float.MAX_VALUE;
        for (Direction direction : Direction.values()) {
            max = Math.max(max, maxQuadZ(model.getQuads(null, direction, random)));
        }
        max = Math.max(max, maxQuadZ(model.getQuads(null, null, random)));
        return max == -Float.MAX_VALUE ? DEFAULT_STICKER_FRONT_Z : max + 0.002F;
    }

    private static float maxQuadZ(List<BakedQuad> quads) {
        float max = -Float.MAX_VALUE;
        for (BakedQuad quad : quads) {
            int[] data = quad.getVertices();
            int stride = Math.max(1, data.length / 4);
            for (int i = 0; i < 4; i++) {
                int base = i * stride;
                if (base + 2 >= data.length) {
                    break;
                }
                max = Math.max(max, Float.intBitsToFloat(data[base + 2]));
            }
        }
        return max;
    }

    /**
     * 发射一个已解析的模型，并把它的贴纸平面 Z 交给贴纸渲染阶段。
     * 所有 {@code emitItemQuads} 出口都必须走这里，否则该皮肤下的贴纸会落回 2D 默认平面。
     */
    private void emitResolved(BakedModel model, ItemStack stack, Supplier<RandomSource> randomSupplier,
            RenderContext context) {
        CURRENT_STICKER_FRONT_Z.set(stickerFrontZ.getOrDefault(model, DEFAULT_STICKER_FRONT_Z));
        model.emitItemQuads(stack, randomSupplier, context);
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    private static final Set<ItemDisplayContext> IN_HAND = EnumSet.of(ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
            ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, ItemDisplayContext.HEAD, ItemDisplayContext.FIXED);

    @Override
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> randomSupplier, RenderContext context) {
        var mode = context.itemTransformationMode();
        var variant = mode.firstPerson() || IN_HAND.contains(mode) ? GeneralModelLoadingPlugin.Variant.IN_HAND
                : GeneralModelLoadingPlugin.Variant.DEFAULT;

        // 统一解析有效皮肤名：若持有者当前伪装/变形为其他玩家，优先使用被伪装目标玩家的已装备武器皮肤
        Player holder = resolveEffectiveHolder(stack);
        String skinName = resolveEffectiveSkinName(stack, holder);
        var skin = ItemSkinManager.Skin.fromString(itemType, skinName);
        Player formOwner = resolveDualFormOwner(holder);

        // 圣宣皮肤特殊处理：根据当前形态选择模型
        if (skin != null && ShengxuanSkinHandler.SKIN_ID.equals(skin.getName())) {
            if (formOwner != null) {
                String formSuffix = ShengxuanSkinHandler.getCurrentFormSuffix(formOwner);
                String formSkinName = skin.getName() + formSuffix;
                if (bakeModels.containsKey(formSkinName)) {
                    var variantMap = bakeModels.get(formSkinName);
                    BakedModel resolved = resolveVariantModel(variantMap, variant);
                    if (resolved != null) {
                        emitResolved(resolved, stack, randomSupplier, context);
                        return;
                    }
                }
            }
        }

        // 暗星皮肤特殊处理：根据当前形态选择模型（天使⇄恶魔）
        if (skin != null && io.wifi.starrailexpress.util.AnxingSkinHandler.SKIN_ID.equals(skin.getName())) {
            if (formOwner != null) {
                String formSuffix = io.wifi.starrailexpress.util.AnxingSkinHandler.getCurrentFormSuffix(formOwner);
                String formSkinName = skin.getName() + formSuffix;
                if (bakeModels.containsKey(formSkinName)) {
                    var variantMap = bakeModels.get(formSkinName);
                    BakedModel resolved = resolveVariantModel(variantMap, variant);
                    if (resolved != null) {
                        emitResolved(resolved, stack, randomSupplier, context);
                        return;
                    }
                }
            }
        }

        // 坚守者之怒：根据当前形态选择模型（形态1 ⇄ 形态2）
        if (skin != null && io.wifi.starrailexpress.util.JianshouzheSkinHandler.SKIN_ID.equals(skin.getName())) {
            if (formOwner != null) {
                String formSuffix = io.wifi.starrailexpress.util.JianshouzheSkinHandler.getCurrentFormSuffix(formOwner);
                String formSkinName = skin.getName() + formSuffix;
                if (bakeModels.containsKey(formSkinName)) {
                    var variantMap = bakeModels.get(formSkinName);
                    BakedModel resolved = resolveVariantModel(variantMap, variant);
                    if (resolved != null) {
                        emitResolved(resolved, stack, randomSupplier, context);
                        return;
                    }
                }
            }
        }

        // 恶魔之刃：举刀（蓄力/使用刀）时切换为形态2，平时形态1（纯客户端瞬时状态，无需同步）
        if (skin != null && "knife_emozhidao_1".equals(skin.getName())) {
            Player useActor = holder != null ? holder : Minecraft.getInstance().player;
            if (useActor != null && useActor.isUsingItem() && useActor.getUseItem().is(TMMItems.KNIFE)) {
                var variantMap = bakeModels.get("knife_emozhidao_2");
                if (variantMap != null && variantMap.containsKey(variant)) {
                    emitResolved(variantMap.get(variant), stack, randomSupplier, context);
                    return;
                }
            }
        }

        // 弓 / 弩：手持且正在拉弓时，按蓄力进度切换 pulling_0/1/2 三档皮肤变体
        if (skin != null
                && variant == GeneralModelLoadingPlugin.Variant.IN_HAND
                && (ItemSkinManager.SkinTypes.BOW.equals(itemType)
                        || ItemSkinManager.SkinTypes.CROSSBOW.equals(itemType))) {
            Player useActor = holder != null ? holder : Minecraft.getInstance().player;
            if (useActor != null && useActor.isUsingItem()) {
                ItemStack use = useActor.getUseItem();
                if (use.is(TMMItems.BOW) || use.is(TMMItems.CROSSBOW)
                        || use.is(net.minecraft.world.item.Items.BOW)
                        || use.is(net.minecraft.world.item.Items.CROSSBOW)) {
                    var pullMap = bakeModels.get(skin.getName());
                    if (pullMap != null) {
                        int ticks = useActor.getTicksUsingItem();
                        GeneralModelLoadingPlugin.Variant stage = ticks >= 20
                                ? GeneralModelLoadingPlugin.Variant.PULLING_2
                                : ticks >= 7
                                        ? GeneralModelLoadingPlugin.Variant.PULLING_1
                                        : GeneralModelLoadingPlugin.Variant.PULLING_0;
                        // 若对应档位缺文件，向低档回退，保证至少显示一个拉弓形态
                        GeneralModelLoadingPlugin.Variant[] order = { stage,
                                GeneralModelLoadingPlugin.Variant.PULLING_1,
                                GeneralModelLoadingPlugin.Variant.PULLING_0 };
                        for (GeneralModelLoadingPlugin.Variant v : order) {
                            if (pullMap.containsKey(v)) {
                                emitResolved(pullMap.get(v), stack, randomSupplier, context);
                                return;
                            }
                        }
                    }
                }
            }
        }

        if (skin != null && bakeModels.containsKey(skin.getName())) {
            var variantMap = bakeModels.get(skin.getName());
            BakedModel resolved = resolveVariantModel(variantMap, variant);
            if (resolved != null) {
                emitResolved(resolved, stack, randomSupplier, context);
                return;
            }
        }
        emitResolved(getDefaultModel(), stack, randomSupplier, context);
    }

    /** 优先取请求变体（如 IN_HAND），缺失时回退到 DEFAULT 皮肤模型而非原版默认模型 */
    private static @Nullable BakedModel resolveVariantModel(
            @Nullable Map<GeneralModelLoadingPlugin.Variant, BakedModel> variantMap,
            GeneralModelLoadingPlugin.Variant variant) {
        if (variantMap == null || variantMap.isEmpty()) {
            return null;
        }
        BakedModel exact = variantMap.get(variant);
        if (exact != null) {
            return exact;
        }
        return variantMap.get(GeneralModelLoadingPlugin.Variant.DEFAULT);
    }

    /**
     * 解析当前正在渲染的物品栈属于哪位玩家：
     * 1) 第一/第三人称手持物品：直接取 {@code RENDER_ENTITY_CHAIN} 栈顶的持有者；
     * 2) 局内快捷栏（无 GUI 打开时）：若该栈是本地玩家背包内的物品实例，则归属本地玩家；
     * 3) 地面掉落物 / 展示框 / 仓库与商城预览界面：返回 {@code null}，不套用伪装覆盖。
     */
    @Nullable
    private static Player resolveEffectiveHolder(@Nullable ItemStack stack) {
        LivingEntity renderEntity = peekCurrentRenderEntity();
        if (renderEntity instanceof Player p) {
            return p;
        }
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.screen != null) {
            return null;
        }
        Player viewer = mc.player;
        if (stack == viewer.getMainHandItem() || stack == viewer.getOffhandItem()) {
            return viewer;
        }
        var inv = viewer.getInventory();
        for (int i = 0; i < 9; i++) {
            if (inv.getItem(i) == stack) {
                return viewer;
            }
        }
        return null;
    }

    /** 统一解析物品栈最终应显示的皮肤名（伪装覆盖 → 物品栈组件 → 本地手持兜底）。 */
    @Nullable
    private String resolveEffectiveSkinName(ItemStack stack, @Nullable Player holder) {
        if (holder != null) {
            String disguiseSkin = ClientDisguiseSkinResolver.resolveDisguiseWeaponSkin(holder, itemType);
            if (disguiseSkin != null) {
                return disguiseSkin;
            }
        }
        String skinName = stack.get(SREDataComponentTypes.SKIN);
        if (skinName == null) {
            // equipped 兜底仅限本地玩家自己手持的 stack：
            // 渲染他人/地面/容器的无组件 stack 时若回退本地玩家 equipped 皮肤，
            // 会导致"我装备爪子 → 全世界所有普通刀都变 3D 爪"的错误扩散。
            Player viewer = Minecraft.getInstance().player;
            if (viewer != null && (stack == viewer.getMainHandItem() || stack == viewer.getOffhandItem())) {
                skinName = getSkinFromPlayerComponent(stack);
            }
        }
        return skinName;
    }

    /** 双形态皮肤（圣宣/暗星/坚守者之怒）形态查询归属：若伪装为他人且目标实体在世界内则读取目标形态。 */
    @Nullable
    private static Player resolveDualFormOwner(@Nullable Player holder) {
        if (holder != null) {
            UUID ownerId = ClientDisguiseSkinResolver.resolveDisplayedOwnerUuid(holder);
            if (ownerId != null && !ownerId.equals(holder.getUUID()) && holder.level() != null) {
                Player target = holder.level().getPlayerByUUID(ownerId);
                if (target != null) {
                    return target;
                }
            }
            return holder;
        }
        return Minecraft.getInstance().player;
    }

    /**
     * 从玩家的CCA组件获取皮肤名称
     */
    private String getSkinFromPlayerComponent(ItemStack stack) {
        Player player = Minecraft.getInstance().player;
        if (player != null) {
            return ItemSkinManager.getEquippedSkin(player, stack);
        }
        // 如果无法获取玩家或组件，则回退到原始方法
        return SRECosmetics.getSkin(stack);
    }

    /**
     * 双形态皮肤基名 → 当前形态变体名。
     * 圣宣/暗星只注册了基名 + "_1"/"_2" 形态，模型文件仅存在于形态变体上；
     * 任何按皮肤名查 bakeModels 的路径都必须先做这层重映射，
     * 否则会查到基名的"缺失模型"（抽奖/仓库装备的就是基名 ID）。
     * 与 emitItemQuads 中的形态选择逻辑保持一致。
     */
    private String resolveDualFormSkinName(String skinName, @Nullable Player formOwner) {
        Player player = formOwner != null ? formOwner : Minecraft.getInstance().player;
        if (player == null || skinName == null) {
            return skinName;
        }
        if (ShengxuanSkinHandler.SKIN_ID.equals(skinName)) {
            return skinName + ShengxuanSkinHandler.getCurrentFormSuffix(player);
        }
        if (io.wifi.starrailexpress.util.AnxingSkinHandler.SKIN_ID.equals(skinName)) {
            return skinName + io.wifi.starrailexpress.util.AnxingSkinHandler.getCurrentFormSuffix(player);
        }
        if (io.wifi.starrailexpress.util.JianshouzheSkinHandler.SKIN_ID.equals(skinName)) {
            return skinName + io.wifi.starrailexpress.util.JianshouzheSkinHandler.getCurrentFormSuffix(player);
        }
        return skinName;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction face, RandomSource random) {
        return getDefaultModel().getQuads(state, face, random);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return getDefaultModel().useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return getDefaultModel().isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return getDefaultModel().usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer() {
        return getDefaultModel().isCustomRenderer();
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return getDefaultModel().getParticleIcon();
    }

    @Override
    public ItemOverrides getOverrides() {
        return getDefaultModel().getOverrides();
    }

    @Override
    public ItemTransforms getTransforms() {
        ItemTransforms skinTransforms = getSkinHandTransforms();
        return skinTransforms != null ? skinTransforms : getDefaultModel().getTransforms();
    }

    /**
     * 1.21.1 渲染管线只读取根模型的 getTransforms()，皮肤模型 JSON 里的 display 段会被忽略，
     * 导致 3D 皮肤（如星光刀）手持姿势永远是默认模型的。这里把 IN_HAND 变体的手持变换合并进来。
     *
     * 关键：变换必须来自"当前正在被渲染的那个 stack 自身的皮肤"（由 ItemRendererRenderStackMixin
     * 写入 CURRENT_RENDER_STACK），而不是本地玩家——否则本地玩家皮肤的 third_person 会套到所有人身上，
     * 使他人手上的 3D 武器被转到侧对镜头、压成“2D 贴图”状（跨玩家污染）。
     * 只有真正的 3D 皮肤模型(isGui3d=true)才套用皮肤变换；2D 平铺皮肤返回 null 用物品默认变换。
     */
    private @Nullable ItemTransforms getSkinHandTransforms() {
        ItemStack stack = peekCurrentRenderStack();
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (!(stack.getItem() instanceof SkinableItem skinable) || !itemType.equals(skinable.getItemSkinType())) {
            return null;
        }
        // 与 emitItemQuads 保持完全同源的皮肤解析（含伪装/变形目标皮肤覆盖）
        Player holder = resolveEffectiveHolder(stack);
        String skinName = resolveEffectiveSkinName(stack, holder);
        if (skinName == null || "default".equals(skinName)) {
            return null;
        }
        // 双形态基名先重映射到当前形态模型，避免命中缺失模型导致手持变换错乱（圣宣显示 bug 根因）
        skinName = resolveDualFormSkinName(skinName, resolveDualFormOwner(holder));
        var skin = ItemSkinManager.Skin.fromString(itemType, skinName);
        if (skin == null) {
            return null;
        }
        var variantMap = bakeModels.get(skin.getName());
        if (variantMap == null) {
            return null;
        }
        BakedModel handModel = variantMap.get(GeneralModelLoadingPlugin.Variant.IN_HAND);
        if (handModel == null) {
            return null;
        }
        // 仅 3D 皮肤(如星光刀)套用此变换；2D 平铺皮肤(item/generated)返回 null，用默认模型变换。
        if (!handModel.isGui3d()) {
            return null;
        }
        ItemTransforms ht = handModel.getTransforms();
        if (ht == ItemTransforms.NO_TRANSFORMS) {
            return null;
        }
        BakedModel defaultVariant = variantMap.get(GeneralModelLoadingPlugin.Variant.DEFAULT);
        ItemTransforms guiSrc = defaultVariant != null ? defaultVariant.getTransforms()
                : ItemTransforms.NO_TRANSFORMS;
        ItemTransforms dm = getDefaultModel().getTransforms();
        // skinName 现已锁定为“当前 stack 自己的皮肤”，几何与变换同源：
        // 第三人称可安全采用该皮肤自身的 third_person——他人用它自己皮肤的变换，本地用自己皮肤的变换，互不污染。
        return new ItemTransforms(
                ht.getTransform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND),
                ht.getTransform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND),
                ht.getTransform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND),
                ht.getTransform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND),
                dm.getTransform(ItemDisplayContext.HEAD),
                guiSrc.getTransform(ItemDisplayContext.GUI),
                guiSrc.getTransform(ItemDisplayContext.GROUND),
                dm.getTransform(ItemDisplayContext.FIXED));
    }

    private BakedModel getDefaultModel() {
        if (!bakeModels.containsKey("default")) {
            return defaultBakedModel;
        }
        return bakeModels.get("default")
                .getOrDefault(GeneralModelLoadingPlugin.Variant.DEFAULT, defaultBakedModel);
    }
}