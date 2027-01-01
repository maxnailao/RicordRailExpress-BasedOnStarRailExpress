package org.agmas.noellesroles.init;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.chara.SaveStarEntity;
import org.agmas.noellesroles.content.block_entity.DevilRouletteTableEntity;
import org.agmas.noellesroles.content.entity.*;

public class ModEntities {
    public static final EntityType<SkyFlareEntity> SKY_FLARE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, Noellesroles.id("sky_flare"),
            EntityType.Builder.of(SkyFlareEntity::new, MobCategory.MISC)
                    .sized(0.6F, 0.6F).clientTrackingRange(6).updateInterval(1)
                    .noSave().noSummon().build("sky_flare"));
    public static final EntityType<SaveStarEntity> SAVE_STAR = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, Noellesroles.id("chara_save_star"),
            EntityType.Builder.of(SaveStarEntity::new, MobCategory.MISC)
                    .sized(0.7F, 1F).noSave().noSummon().build("chara_save_star"));
    public static final EntityType<RoleMineEntity> ROLE_MINE_ENTITY_ENTITY_TYPE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "cube"),
            EntityType.Builder.of(RoleMineEntity::new, MobCategory.MISC).sized(0.75f, 0.75f).build("cube"));
    public static final EntityType<WheelchairEntity> WHEELCHAIR = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("wheelchair"),
            EntityType.Builder.of(WheelchairEntity::new, MobCategory.MISC).sized(0.8f, 1.6f) // 0.8 宽度，1.6
                                                                                             // 高度
                    .build("wheelchair"));

    public static final EntityType<DurabilityBoatEntity> DURABILITY_BOAT = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("thenewboat"),
            EntityType.Builder.of(DurabilityBoatEntity::new, MobCategory.MISC)
                    .sized(1.375f, 0.5625f)
                    .build("thenewboat"));

    public static final EntityType<WheelchairFieldItemEntity> WHEELCHAIR_FIELD_ITEM = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("wheelchair_field_item"),
            EntityType.Builder
                    .<WheelchairFieldItemEntity>of(WheelchairFieldItemEntity::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    .build("wheelchair_field_item"));

    @SuppressWarnings("deprecation")
    public static final EntityType<SmokeGrenadeEntity> SMOKE_GRENADE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "smoke_grenade"),
            FabricEntityTypeBuilder.<SmokeGrenadeEntity>create(MobCategory.MISC, SmokeGrenadeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F))
                    .trackRangeBlocks(4)
                    .trackedUpdateRate(10)
                    .build());

    @SuppressWarnings("deprecation")
    public static final EntityType<WallBreakGrenadeEntity> WALL_BREAK_GRENADE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("wall_break_grenade"),
            FabricEntityTypeBuilder
                    .<WallBreakGrenadeEntity>create(MobCategory.MISC, WallBreakGrenadeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F))
                    .trackRangeBlocks(4)
                    .trackedUpdateRate(10)
                    .build());

    @SuppressWarnings("deprecation")
    public static final EntityType<ThrowingKnifeEntity> THROWING_KNIFE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "throwing_knife"),
            FabricEntityTypeBuilder.<ThrowingKnifeEntity>create(MobCategory.MISC, ThrowingKnifeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.2F, 0.2F))
                    .trackRangeBlocks(4)
                    .trackedUpdateRate(10)
                    .build());

    /** 飞斧实体 - 强盗蓄力投掷武器：直线飞行、穿透击杀 2 名玩家、撞墙钉住 5 秒后消失；渲染为翻滚的斧头物品模型 */
    @SuppressWarnings("deprecation")
    public static final EntityType<FlyingAxeEntity> FLYING_AXE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "flying_axe"),
            FabricEntityTypeBuilder.<FlyingAxeEntity>create(MobCategory.MISC, FlyingAxeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.4F, 0.4F))
                    .trackRangeBlocks(4)
                    .trackedUpdateRate(10)
                    .build());

    /**
     * RPG-7 火箭弹抛射物 - 高速飞行，命中方块/实体引爆
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<Rpg7RocketEntity> RPG7_ROCKET = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "rpg7_rocket"),
            FabricEntityTypeBuilder.<Rpg7RocketEntity>create(MobCategory.MISC, Rpg7RocketEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F))
                    .trackRangeBlocks(128)
                    .trackedUpdateRate(2)
                    .build());

    /**
     * 氯气弹实体 - 可投掷物品，落地时使范围内玩家中毒
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<ChlorineBombEntity> CHLORINE_BOMB = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "chlorine_bomb"),
            FabricEntityTypeBuilder.<ChlorineBombEntity>create(MobCategory.MISC, ChlorineBombEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F))
                    .trackRangeBlocks(4)
                    .trackedUpdateRate(10)
                    .build());

    /**
     * 毒气瓶投掷实体 - 可投掷物品，落地时生成毒气云
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<PoisonGasTankEntity> POISON_GAS_TANK_ENTITY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "poison_gas_tank"),
            FabricEntityTypeBuilder.<PoisonGasTankEntity>create(MobCategory.MISC, PoisonGasTankEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F))
                    .trackRangeBlocks(4)
                    .trackedUpdateRate(10)
                    .build());

    /**
     * 毒气云实体 - 气体扩散，60秒消散，停留8秒中毒
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<PoisonGasCloudEntity> POISON_GAS_CLOUD_ENTITY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "poison_gas_cloud"),
            FabricEntityTypeBuilder.<PoisonGasCloudEntity>create(MobCategory.MISC, PoisonGasCloudEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5F, 0.5F))
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(1)
                    .build());

    @SuppressWarnings("deprecation")
    public static final EntityType<HurricaneEntity> HURRICANE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("hurricane"),
            FabricEntityTypeBuilder.<HurricaneEntity>create(MobCategory.MISC, HurricaneEntity::new)
                    .dimensions(EntityDimensions.fixed(2.5F, 6.0F))
                    .trackRangeBlocks(96)
                    .trackedUpdateRate(1)
                    .build());

    @SuppressWarnings("deprecation")
    public static final EntityType<MummyEntity> MUMMY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("mummy"),
            FabricEntityTypeBuilder.<MummyEntity>create(MobCategory.CREATURE, MummyEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.95F))
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(2)
                    .build());

    /**
     * 净化弹实体 - 可投掷物品，落地时取消范围内玩家中毒状态
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<PurifyBombEntity> PURIFY_BOMB = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "purify_bomb"),
            FabricEntityTypeBuilder.<PurifyBombEntity>create(MobCategory.MISC, PurifyBombEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F))
                    .trackRangeBlocks(4)
                    .trackedUpdateRate(10)
                    .build());

    /**
     * 压力试剂投掷实体 - 魔女共犯专属，落点展开压力领域
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<org.agmas.noellesroles.game.roles.neutral.witch_accomplice.PressureReagentEntity> PRESSURE_REAGENT = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "pressure_reagent"),
            FabricEntityTypeBuilder.<org.agmas.noellesroles.game.roles.neutral.witch_accomplice.PressureReagentEntity>create(
                    MobCategory.MISC,
                    org.agmas.noellesroles.game.roles.neutral.witch_accomplice.PressureReagentEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F))
                    .trackRangeBlocks(4)
                    .trackedUpdateRate(10)
                    .build());

    /**
     * 泥沼陷阱实体 - 设陷者专属隐形陷阱，触发后范围困陷
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<org.agmas.noellesroles.content.entity.MudTrapEntity> MUD_TRAP = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "mud_trap"),
            FabricEntityTypeBuilder.<org.agmas.noellesroles.content.entity.MudTrapEntity>create(MobCategory.MISC,
                    org.agmas.noellesroles.content.entity.MudTrapEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5F, 0.1F))
                    .trackRangeBlocks(32)
                    .trackedUpdateRate(20)
                    .build());

    /**
     * 捕网实体 - 设陷者大招捕网枪的投掷物，渲染为蜘蛛网方块
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<org.agmas.noellesroles.content.entity.TrapperNetEntity> TRAPPER_NET = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "trapper_net"),
            FabricEntityTypeBuilder.<org.agmas.noellesroles.content.entity.TrapperNetEntity>create(MobCategory.MISC,
                    org.agmas.noellesroles.content.entity.TrapperNetEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 0.6F))
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(2)
                    .build());

    /**
     * 绊线陷阱实体 - 设陷者贴墙绊线，只有被枪击落才会消失
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<TripwireTrapEntity> TRIPWIRE_TRAP = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "tripwire_trap"),
            FabricEntityTypeBuilder.<TripwireTrapEntity>create(MobCategory.MISC, TripwireTrapEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5F, 0.1F))
                    .trackRangeBlocks(32)
                    .trackedUpdateRate(20)
                    .build());

    /**
     * 捕兽夹实体 - 盗猎者购买后放置在地面的捕兽夹，对所有玩家可见
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<BearTrapEntity> BEAR_TRAP = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "bear_trap"),
            FabricEntityTypeBuilder.<BearTrapEntity>create(MobCategory.MISC, BearTrapEntity::new)
                    .dimensions(EntityDimensions.fixed(1.3F, 0.5F))
                    .trackRangeBlocks(32)
                    .trackedUpdateRate(10)
                    .build());

    /** 信鸽实体 - 信使快递邮件 */
    @SuppressWarnings("deprecation")
    public static final EntityType<PigeonEntity> PIGEON = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "pigeon"),
            FabricEntityTypeBuilder.<PigeonEntity>create(MobCategory.MISC, PigeonEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5F, 0.9F))
                    .trackRangeBlocks(128)
                    .trackedUpdateRate(2)
                    .build());

    /**
     * 傀儡本体实体 - 傀儡师使用假人技能时生成的本体
     */
    @SuppressWarnings("deprecation")
    /** 布袋鬼活化草人，使用独立地面寻路实体与本人皮肤渲染。 */
    public static final EntityType<SackGhostEffigyEntity> SACK_GHOST_EFFIGY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, Noellesroles.id("sack_ghost_effigy"),
            EntityType.Builder.of(SackGhostEffigyEntity::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(16).updateInterval(1)
                    .noSave().build("sack_ghost_effigy"));

    public static final EntityType<PuppeteerBodyEntity> PUPPETEER_BODY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "puppeteer_body"),
            FabricEntityTypeBuilder.<PuppeteerBodyEntity>create(MobCategory.MISC, PuppeteerBodyEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.8F)) // 玩家尺寸
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(2)
                    .build());

    /**
     * 鬼魅幻影实体 - 鬼魅使用幽影技能时生成的幻影
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<GhostPhantomEntity> GHOST_PHANTOM = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "ghost_phantom"),
            FabricEntityTypeBuilder.<GhostPhantomEntity>create(MobCategory.MISC, GhostPhantomEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.8F)) // 玩家尺寸
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(2)
                    .build());

    /**
     * 鬼影残影实体 - 鬼影释放鬼影步时留在原地的假人诱饵，本体现身后消失
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<org.agmas.noellesroles.game.roles.killer.ghostying.GhostyingAfterimageEntity> GHOSTYING_AFTERIMAGE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("ghostying_afterimage"),
            FabricEntityTypeBuilder.<org.agmas.noellesroles.game.roles.killer.ghostying.GhostyingAfterimageEntity>create(
                    MobCategory.MISC,
                    org.agmas.noellesroles.game.roles.killer.ghostying.GhostyingAfterimageEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.8F)) // 玩家尺寸
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(2)
                    .build());

    /**
     * 咸鱼假尸体实体 - 咸鱼晒咸鱼技能时生成的假尸体
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<SaltedFishBodyEntity> SALTED_FISH_BODY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("salted_fish_body"),
            FabricEntityTypeBuilder.<SaltedFishBodyEntity>create(MobCategory.MISC, SaltedFishBodyEntity::new)
                    .dimensions(EntityDimensions.fixed(1.0F, 0.25F))
                    .trackRangeBlocks(128)
                    .trackedUpdateRate(2)
                    .build());

    /**
     * 宿命的罪人假尸体实体 - 罪人死亡时替换的尸体
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<DoomedSinnerBodyEntity> DOOMED_SINNER_BODY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("doomed_sinner_body"),
            FabricEntityTypeBuilder.<DoomedSinnerBodyEntity>create(MobCategory.MISC, DoomedSinnerBodyEntity::new)
                    .dimensions(EntityDimensions.fixed(1.0F, 0.25F))
                    .trackRangeBlocks(128)
                    .trackedUpdateRate(2)
                    .build());

    // @SuppressWarnings("deprecation")
    // public static final EntityType<ManipulatorBodyEntity> MANIPULATOR_BODY =
    // Registry.register(
    // BuiltInRegistries.ENTITY_TYPE,
    // ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID,
    // "manipulator_body"),
    // FabricEntityTypeBuilder
    // .<ManipulatorBodyEntity>create(MobCategory.MISC, ManipulatorBodyEntity::new)
    // .dimensions(EntityDimensions.fixed(0.6F, 1.8F))
    // .trackRangeBlocks(64)
    // .trackedUpdateRate(2)
    // .build());

    /**
     * 亡灵实体 - 亡灵之主召唤的无意识亡灵（玩家外观 + 追击感染 AI）
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<UndeadEntity> UNDEAD = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("undead"),
            FabricEntityTypeBuilder.<UndeadEntity>create(MobCategory.MISC, UndeadEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.8F)) // 玩家尺寸
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(2)
                    .build());

    /**
     * 变形者「举刀假人」实体 - 手持匕首向前突进、贴近目标即击杀的假人（玩家外观）
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<MorphlingKnifeDummyEntity> MORPHLING_KNIFE_DUMMY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("morphling_knife_dummy"),
            FabricEntityTypeBuilder.<MorphlingKnifeDummyEntity>create(MobCategory.MISC, MorphlingKnifeDummyEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.8F)) // 玩家尺寸
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(2)
                    .build());

    /**
     * 锁实体 - 保护门不被撬锁器打开
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<LockEntity> LOCK_ENTITY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "lock"),
            FabricEntityTypeBuilder.<LockEntity>create(MobCategory.MISC, LockEntity::new)
                    .dimensions(EntityDimensions.fixed(0.2F, 0.2F))
                    .trackRangeBlocks(32)
                    .build());

    /**
     * 闪光弹实体 - 可投掷物品，落地时使范围内玩家致盲
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<FlashGrenadeEntity> FLASH_GRENADE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "flash_grenade"),
            FabricEntityTypeBuilder.<FlashGrenadeEntity>create(MobCategory.MISC, FlashGrenadeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F))
                    .trackRangeBlocks(4)
                    .trackedUpdateRate(10)
                    .build());
    /**
     * 傀戏傀儡实体类型
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<KuiXiPuppetEntity> KUIXI_PUPPET = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("kuixi_puppet"),
            FabricEntityTypeBuilder.create(MobCategory.MISC, KuiXiPuppetEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6f, 1.8f)) // 玩家大小
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(2)
                    .build());
    /**
     * .dimensions(EntityDimensions.fixed(0.6F, 1.8F)) // 玩家尺寸
     * .trackRangeBlocks(64)
     * .trackedUpdateRate(2)
     * .build()
     * 诱饵弹实体 - 可投掷物品，落地时播放5声左轮手枪射击声
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<DecoyGrenadeEntity> DECOY_GRENADE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "decoy_grenade"),
            FabricEntityTypeBuilder.<DecoyGrenadeEntity>create(MobCategory.MISC, DecoyGrenadeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F))
                    .trackRangeBlocks(4)
                    .trackedUpdateRate(10)
                    .build());

    @SuppressWarnings("deprecation")
    public static final EntityType<SilenceTotemEntity> SILENCE_TOTEM = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "silence_totem"),
            FabricEntityTypeBuilder.<SilenceTotemEntity>create(MobCategory.MISC, SilenceTotemEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F))
                    .trackRangeBlocks(32)
                    .trackedUpdateRate(10)
                    .build());

    /**
     * 照明弹实体 - 投掷后飞行，撞到方块时放置照明弹方块，10秒后消失
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<FlareEntity> FLARE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "flare"),
            FabricEntityTypeBuilder.<FlareEntity>create(MobCategory.MISC, FlareEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F))
                    .trackRangeBlocks(4)
                    .trackedUpdateRate(10)
                    .build());

    @SuppressWarnings("deprecation")
    public static final EntityType<io.wifi.starrailexpress.content.entity.NoteEntity> GIANT_NOTE = Registry
            .register(
                    BuiltInRegistries.ENTITY_TYPE,
                    Noellesroles.id("giant_note"),
                    FabricEntityTypeBuilder.<io.wifi.starrailexpress.content.entity.NoteEntity>create(
                            MobCategory.MISC,
                            io.wifi.starrailexpress.content.entity.NoteEntity::new)
                            .dimensions(EntityDimensions.fixed(2.5F, 2.5F))
                            .trackRangeBlocks(128)
                            .trackedUpdateRate(10)
                            .build());

    /** 轮盘赌展示实体 */
    @SuppressWarnings("deprecation")
    public static final EntityType<DevilRouletteTableEntity.TableTextDisplay> TABLE_TEXT_DISpLAY = Registry
            .register(
                    BuiltInRegistries.ENTITY_TYPE,
                    ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID,
                            "table_text_display"),
                    FabricEntityTypeBuilder.<DevilRouletteTableEntity.TableTextDisplay>create(
                            MobCategory.MISC,
                            DevilRouletteTableEntity.TableTextDisplay::new)
                            // .dimensions(EntityDimensions.fixed(0.2F, 0.2F))
                            .trackRangeBlocks(32)
                            .build());
    @SuppressWarnings("deprecation")
    public static final EntityType<DevilRouletteTableEntity.TableItemDisplay> TABLE_ITEM_DISPLAY = Registry
            .register(
                    BuiltInRegistries.ENTITY_TYPE,
                    ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID,
                            "table_item_display"),
                    FabricEntityTypeBuilder.<DevilRouletteTableEntity.TableItemDisplay>create(
                            MobCategory.MISC,
                            DevilRouletteTableEntity.TableItemDisplay::new)
                            // .dimensions(EntityDimensions.fixed(0.2F, 0.2F))
                            .trackRangeBlocks(32)
                            .build());

    /** 滚石实体 - 沿方向滚动碾死玩家 */
    @SuppressWarnings("deprecation")
    public static final EntityType<RollingStoneEntity> ROLLING_STONE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("rolling_stone"),
            FabricEntityTypeBuilder.<RollingStoneEntity>create(MobCategory.MISC, RollingStoneEntity::new)
                    .dimensions(EntityDimensions.fixed(2.0F, 2.0F))
                    .trackRangeBlocks(128)
                    .trackedUpdateRate(2)
                    .build());

    /** 滚木实体 - 沿方向滚动碾死玩家 */
    @SuppressWarnings("deprecation")
    public static final EntityType<RollingLogEntity> ROLLING_LOG = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("rolling_log"),
            FabricEntityTypeBuilder.<RollingLogEntity>create(MobCategory.MISC, RollingLogEntity::new)
                    .dimensions(EntityDimensions.fixed(2.0F, 2.0F))
                    .trackRangeBlocks(128)
                    .trackedUpdateRate(2)
                    .build());

    /** 移动平台实体 - 可站立、往返移动 */
    @SuppressWarnings("deprecation")
    public static final EntityType<MovingPlatformEntity> MOVING_PLATFORM = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("moving_platform"),
            FabricEntityTypeBuilder.<MovingPlatformEntity>create(MobCategory.MISC, MovingPlatformEntity::new)
                    .dimensions(EntityDimensions.fixed(1.0F, 0.2F))
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(1)
                    .build());

    public static final EntityType<ArcaneGateEntity> ARCANE_GATE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, Noellesroles.id("arcane_gate"),
            EntityType.Builder.<ArcaneGateEntity>of(ArcaneGateEntity::new, MobCategory.MISC)
                    .sized(2.4f, 2.4f).clientTrackingRange(6).noSave().noSummon().build("arcane_gate"));

    /**
     * 时空旅者传送门实体 - 类似地狱门的传送门，两两配对
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<RuikePortalEntity> RUIKE_PORTAL = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("ruike_portal"),
            FabricEntityTypeBuilder.<RuikePortalEntity>create(MobCategory.MISC, RuikePortalEntity::new)
                    .dimensions(EntityDimensions.fixed(0.75F, 1.25F))
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(2)
                    .build());

    /** 幻魔者恼鬼实体 - 不攻击玩家，仅作为视觉效果 */
    @SuppressWarnings("deprecation")
    public static final EntityType<org.agmas.noellesroles.game.roles.killer.huanmozhe.HuanmozheVexEntity> HUANMOZHE_VEX = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "huanmozhe_vex"),
            FabricEntityTypeBuilder.<org.agmas.noellesroles.game.roles.killer.huanmozhe.HuanmozheVexEntity>create(
                    MobCategory.MONSTER,
                    org.agmas.noellesroles.game.roles.killer.huanmozhe.HuanmozheVexEntity::new)
                    .dimensions(EntityDimensions.fixed(0.4F, 0.8F))
                    .trackRangeBlocks(32)
                    .trackedUpdateRate(3)
                    .build());

    /**
     * 幻术师假人实体 - 三种行为模式（追击/跟随/静止），被击中释放闪光弹
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<IllusionDecoyEntity> ILLUSION_DECOY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("illusion_decoy"),
            FabricEntityTypeBuilder.<IllusionDecoyEntity>create(MobCategory.MISC, IllusionDecoyEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.8F)) // 玩家尺寸
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(2)
                    .build());

    /**
     * 对话 NPC 实体 - 玩家人物形态，右键打开分支对话界面
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<org.agmas.noellesroles.content.entity.DialogNpcEntity> DIALOG_NPC = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("dialog_npc"),
            FabricEntityTypeBuilder.<org.agmas.noellesroles.content.entity.DialogNpcEntity>create(MobCategory.MISC,
                    org.agmas.noellesroles.content.entity.DialogNpcEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.8F)) // 玩家尺寸
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(2)
                    .build());

    /**
     * 棺材实体 - 纯装饰道具，没有碰撞体积，玩家可直接穿过；
     * 可通过 /summon noellesroles:coffin 生成，攻击可移除。
     */
    public static final EntityType<CoffinEntity> COFFIN = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("coffin"),
            EntityType.Builder.of(CoffinEntity::new, MobCategory.MISC)
                    .sized(1.0F, 0.7F)
                    .clientTrackingRange(10)
                    .build("coffin"));

    /**
     * 雕刻家的未雕刻石料：两格高、无重力、不可摧毁的石头实体。
     * 手持雕刻工具右键后变成雕像假人。
     */
    public static final EntityType<SculptorStoneEntity> SCULPTOR_STONE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("sculptor_stone"),
            EntityType.Builder.of(SculptorStoneEntity::new, MobCategory.MISC)
                    .sized(1.0F, 2.0F)
                    .clientTrackingRange(64)
                    .updateInterval(20)
                    .build("sculptor_stone"));

    /**
     * 雕刻家的雕像假人：一次刀击或枪击即可摧毁，不结算击杀奖励。
     */
    public static final EntityType<SculptorStatueEntity> SCULPTOR_STATUE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("sculptor_statue"),
            EntityType.Builder.of(SculptorStatueEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .eyeHeight(1.62F)
                    .clientTrackingRange(64)
                    .updateInterval(2)
                    .build("sculptor_statue"));

    /**
     * 雪原猎手部署的「无线电雷达」地面实体（占地 0.8×0.8，高 1.35，可被致死攻击摧毁）。
     */
    public static final EntityType<org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity> RADIO_RADAR = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("radio_radar"),
            EntityType.Builder
                    .<org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity>of(
                            org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity::new,
                            MobCategory.MISC)
                    .sized(0.8F, 1.35F)
                    .clientTrackingRange(96)
                    .updateInterval(2)
                    .noSave()
                    .build("radio_radar"));

    /**
     * 密客侦察无人机 - 无重力飞行，本体留原地、画面靠 setCameraEntity 切到本机。
     * clientTrackingRange(32) 保证控制端在最多 32 区块内始终追踪到该实体（远程相机不丢失）。
     */
    @SuppressWarnings("deprecation")
    public static final EntityType<org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity> CIPHER_DRONE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("cipher_drone"),
            EntityType.Builder
                    .<org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity>of(
                            org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity::new,
                            MobCategory.MISC)
                    .sized(0.75F, 0.625F) // 受枪命中范围较原(0.6×0.5)加大 25%
                    .clientTrackingRange(32)
                    .updateInterval(1)
                    .build("cipher_drone"));

    /**
     * 初始化实体
     * 注册实体属性（LivingEntity 需要）
     */
    public static void init() {
        // 轮椅
        FabricDefaultAttributeRegistry.register(WHEELCHAIR, WheelchairEntity.createAttributes());
        // 注册傀儡本体实体属性（LivingEntity 必须注册属性才能生成）
        FabricDefaultAttributeRegistry.register(PUPPETEER_BODY, LivingEntity.createLivingAttributes());
        FabricDefaultAttributeRegistry.register(SACK_GHOST_EFFIGY, SackGhostEffigyEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(SALTED_FISH_BODY,
                io.wifi.starrailexpress.content.entity.PlayerBodyEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(DOOMED_SINNER_BODY,
                io.wifi.starrailexpress.content.entity.PlayerBodyEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(PIGEON, PigeonEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(KUIXI_PUPPET, KuiXiPuppetEntity.createAttributes());
        // 注册鬼魅幻影实体属性
        FabricDefaultAttributeRegistry.register(GHOST_PHANTOM, LivingEntity.createLivingAttributes());
        // 注册鬼影残影实体属性（LivingEntity 必须注册属性才能生成）
        FabricDefaultAttributeRegistry.register(GHOSTYING_AFTERIMAGE, LivingEntity.createLivingAttributes());
        // 注册对话 NPC 实体属性
        FabricDefaultAttributeRegistry.register(DIALOG_NPC,
                org.agmas.noellesroles.content.entity.DialogNpcEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(MUMMY, net.minecraft.world.entity.monster.Husk.createAttributes());
        FabricDefaultAttributeRegistry.register(UNDEAD, UndeadEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(MORPHLING_KNIFE_DUMMY, MorphlingKnifeDummyEntity.createAttributes());
        // 幻魔者恼鬼实体属性
        FabricDefaultAttributeRegistry.register(HUANMOZHE_VEX,
                org.agmas.noellesroles.game.roles.killer.huanmozhe.HuanmozheVexEntity.createAttributes());
        // 幻术师假人实体属性
        FabricDefaultAttributeRegistry.register(ILLUSION_DECOY, IllusionDecoyEntity.createAttributes());
        // 密客无人机属性
        FabricDefaultAttributeRegistry.register(CIPHER_DRONE,
                org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity.createAttributes());
        // 雕刻家雕像假人：复用傀儡本体需要的玩家属性（20 点生命）
        FabricDefaultAttributeRegistry.register(SCULPTOR_STATUE, LivingEntity.createLivingAttributes());
    }
    @SuppressWarnings("deprecation")
    public static final EntityType<pro.fazeclan.river.stupid_express.role.arsonist.LargeOilCanEntity> LARGE_OIL_CAN = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            pro.fazeclan.river.stupid_express.StupidExpress.id("large_oil_can"),
            FabricEntityTypeBuilder.<pro.fazeclan.river.stupid_express.role.arsonist.LargeOilCanEntity>create(MobCategory.MISC,
                    pro.fazeclan.river.stupid_express.role.arsonist.LargeOilCanEntity::new)
                    .dimensions(EntityDimensions.fixed(0.45F, 0.45F))
                    .trackRangeBlocks(128)
                    .trackedUpdateRate(1)
                    .build());
}
