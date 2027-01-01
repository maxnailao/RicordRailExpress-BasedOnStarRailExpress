package io.wifi.starrailexpress.client.model;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.util.SkinAssetIndex;
import io.wifi.starrailexpress.content.item.SkinableItem;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.HashMap;

public class GeneralModelLoadingPlugin implements ModelLoadingPlugin {

    public static final HashMap<String, ModelResourceLocation> MODEL_IDS = new HashMap<>();
    static {
        for (Item skinnableitem : TMMItems.SkinableItem) {
            if (skinnableitem instanceof SkinableItem it) {
                String skinId = it.getItemSkinType();
                var model = ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(it));
                MODEL_IDS.putIfAbsent(skinId, model);
            }
        }
    }

    public static ResourceLocation getModelLocation(String itemType, String skin, Variant variant) {
        var MODEL_ID = MODEL_IDS.get(itemType);
        if (MODEL_ID == null) {
            return null;
        }
        if (skin == "default") {
            return MODEL_ID.id().withPath(path -> "item/%s".formatted(MODEL_ID.id().getPath()));
        }
        var skinPart = "%s".formatted(skin);
        var variantPart = variant == Variant.DEFAULT ? "" : "_%s".formatted(variant.getSerializedName());

        return SRE.id("item/skins/%s/%s%s".formatted(MODEL_ID.id().getPath(), skinPart, variantPart));
    }

    @Override
    public void onInitializeModelLoader(Context pluginContext) {
        // 皮肤贴图与模型已拆出至 ricord_skins 素材包：先重建可用性索引，只注册真实存在的皮肤模型，
        // 素材包未安装时不会对着上百个不存在的路径刷缺失模型告警
        SkinAssetIndex.rebuild();

        // make sure all models get loaded
        for (var entry : ItemSkinManager.getSkins().entrySet()) {
            for (ItemSkinManager.Skin skin : entry.getValue().values()) {
                if (ItemSkinManager.SkinTypes.HAT.equals(entry.getKey())
                        || ItemSkinManager.SkinTypes.BACK.equals(entry.getKey())) {
                    // 帽子/背饰皮肤无固定手持物品载体，直接按 skins/{type}/{name}.json 注册烘焙（如存在）
                    var accessoryModel = SRE.id("item/skins/%s/%s".formatted(entry.getKey(), skin.getName()));
                    if (SkinAssetIndex.hasModel(accessoryModel)) {
                        pluginContext.addModels(accessoryModel);
                    }
                    continue;
                }
                for (Variant variant : Variant.values()) {
                    // pulling 系列变体只对弓 / 弩有意义，其它类型无对应模型文件，跳过避免缺失模型告警
                    if (variant.getSerializedName().startsWith("pulling")
                            && !ItemSkinManager.SkinTypes.BOW.equals(entry.getKey())
                            && !ItemSkinManager.SkinTypes.CROSSBOW.equals(entry.getKey())) {
                        continue;
                    }
                    // 无物品载体的皮肤类型在 MODEL_IDS 中没有映射，跳过避免空指针
                    var modelLocation = getModelLocation(entry.getKey(), skin.getName(), variant);
                    if (modelLocation == null || !SkinAssetIndex.hasModel(modelLocation)) {
                        continue;
                    }
                    pluginContext.addModels(modelLocation);
                }
            }
        }

        // 血狱棘骸 荆棘弹道段模型：世界渲染器沿弹道重复摆放。
        pluginContext.addModels(SRE.id("item/xueyu_tracer_thorn"));

        // 血狱棘骸第一人称覆盖层：枪体/翅膀要在手模上方，握把留在下方。
        // 它是独立模型，不被 GeneralModel 包装，客户端在画完手后手动渲染。
        ResourceLocation xueyuOverlay = SRE.id("item/skins/revolver/revolver_xueyujihai_in_hand_overlay");
        if (SkinAssetIndex.hasRawModel(xueyuOverlay)) {
            pluginContext.addModels(xueyuOverlay);
        }
        // 第一人称骨骼动画拆分模型：静态完整/覆盖层 + 8 根骨骼。
        String[] xueyuSplit = {
                "item/skins/revolver/revolver_xueyujihai_full_static",
                "item/skins/revolver/revolver_xueyujihai_overlay_static",
                "item/skins/revolver/revolver_xueyujihai_anim_0",
                "item/skins/revolver/revolver_xueyujihai_anim_1",
                "item/skins/revolver/revolver_xueyujihai_anim_2",
                "item/skins/revolver/revolver_xueyujihai_anim_3",
                "item/skins/revolver/revolver_xueyujihai_anim_4",
                "item/skins/revolver/revolver_xueyujihai_anim_5",
                "item/skins/revolver/revolver_xueyujihai_anim_6",
                "item/skins/revolver/revolver_xueyujihai_anim_7",
        };
        for (String path : xueyuSplit) {
            ResourceLocation id = SRE.id(path);
            if (SkinAssetIndex.hasRawModel(id)) {
                pluginContext.addModels(id);
            }
        }

        pluginContext.modifyModelOnLoad().register((unbakedModel, context) -> {
            if (unbakedModel instanceof net.minecraft.client.renderer.block.model.BlockModel model
                    && MasonJarModel.matches(context.resourceId())) {
                return new MasonJarModel(model);
            }
            if (BloodletterModel.ID.equals(context.resourceId())) {
                return BloodletterModel.load(unbakedModel);
            }
            if (context.topLevelId() != null) {
                var item = BuiltInRegistries.ITEM.get(context.topLevelId().id());
                if (item instanceof SkinableItem it) {
                    var itemName = it.getItemSkinType();
                    // 皮肤类型为 null 的物品不使用皮肤系统，直接使用原始模型
                    if (itemName == null) {
                        return unbakedModel;
                    }
                    return new GeneralModel(itemName, context.topLevelId(),unbakedModel);
                }
                // 原版弓没有 SkinableItem 载体，但装备了弓皮肤时也应套用皮肤模型 → 同样包装为 GeneralModel。
                // 拉弓时由 ItemOverrides.resolve 的 Mixin 旁路原版 pulling 覆盖，交给 GeneralModel.emitItemQuads 选皮肤三档变体；
                // 未装备弓皮肤的玩家则保持原版拉弓动画。
                if (item == Items.BOW) {
                    return new GeneralModel(ItemSkinManager.SkinTypes.BOW, context.topLevelId(), unbakedModel);
                }
            }

            // var mid = context.topLevelId();
            // if (MODEL_IDS.values().contains(mid)) {
            // return new GeneralModel(MODEL_IDS_MAPPINGS.get(mid), unbakedModel);
            // }
            return unbakedModel;
        });
    }

    public enum Variant implements StringRepresentable {
        DEFAULT("default"),
        IN_HAND("in_hand"),
        // 弓 / 弩拉弓蓄力的三档变体，对应模型文件 <皮肤名>_pulling_0/1/2.json
        PULLING_0("pulling_0"),
        PULLING_1("pulling_1"),
        PULLING_2("pulling_2");

        private final String name;

        Variant(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }
}
