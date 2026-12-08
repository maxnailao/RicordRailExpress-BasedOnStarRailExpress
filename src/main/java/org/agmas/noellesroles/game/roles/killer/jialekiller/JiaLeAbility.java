package org.agmas.noellesroles.game.roles.killer.jialekiller;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * JiaLe 杀手可效仿的 22 个能力。
 *
 * <p>顺序与需求文档一致，选择界面也按这个顺序铺格子。每个能力只有四种形态：</p>
 * <ul>
 *     <li>{@link Kind#ITEM}：选中时直接把对应道具塞进背包（道具本身没有职业限制的才这么做）；</li>
 *     <li>{@link Kind#ACTIVE}：按 G 释放，冷却由 {@link JiaLeKillerRoleData} 自己记录；</li>
 *     <li>{@link Kind#PASSIVE}：选中后被动生效（小丑疯魔、巫毒绑定），不占 G 键；</li>
 *     <li>{@link Kind#SHOP}：解锁商店条目（滑头鬼的关灯）。</li>
 * </ul>
 *
 * <p>注意：这里的冷却只是「由本职业自己结算」的冷却；道具型能力遵循道具本身的冷却
 * （例如拳套 120 秒），不在这里重复计算。</p>
 */
public enum JiaLeAbility {
    BOXER_GLOVE("boxer_glove", Kind.ITEM, 0,
            () -> org.agmas.noellesroles.init.ModItems.BOXING_GLOVE.getDefaultInstance()),
    HALLUCINATION("hallucination", Kind.ITEM, 0,
            () -> org.agmas.noellesroles.init.ModItems.JIALE_HALLUCINATION_BOTTLE.getDefaultInstance()),
    SILENT_STEALTH("silent_stealth", Kind.ACTIVE, 90, null),
    DECOY("decoy", Kind.ACTIVE, 30, null),
    GHOUL_EAT("ghoul_eat", Kind.ACTIVE, 30, null),
    TRAP("trap", Kind.ACTIVE, 35, null),
    BLACKOUT("blackout", Kind.SHOP, 0, null),
    ANCHOR("anchor", Kind.ACTIVE, 60, null),
    VEX("vex", Kind.ACTIVE, 45, null),
    SOUND_WAVE("sound_wave", Kind.ACTIVE, 60, null),
    MINT("mint", Kind.ITEM, 0,
            () -> new ItemStack(org.agmas.noellesroles.init.ModItems.MINT_CANDIES, 3)),
    PASSBOOK("passbook", Kind.ITEM, 0,
            () -> org.agmas.noellesroles.init.ModItems.PASSBOOK.getDefaultInstance()),
    SPEED_POTION("speed_potion", Kind.ITEM, 0,
            () -> org.agmas.noellesroles.init.ModItems.JIALE_SPEED_POTION.getDefaultInstance()),
    JESTER_MADNESS("jester_madness", Kind.PASSIVE, 0, null),
    FAKE_DEATH("fake_death", Kind.ACTIVE, 45, null),
    KUNAI("kunai", Kind.ITEM, 0,
            () -> org.agmas.noellesroles.init.ModItems.NINJA_KNIFE.getDefaultInstance()),
    PHASE("phase", Kind.ACTIVE, 45, null),
    CONSPIRACY_PAGE("conspiracy_page", Kind.ITEM, 0,
            () -> org.agmas.noellesroles.init.ModItems.CONSPIRACY_PAGE.getDefaultInstance()),
    STEAL("steal", Kind.ACTIVE, 30, null),
    SLIDE("slide", Kind.ACTIVE, 5, null),
    VOODOO("voodoo", Kind.PASSIVE, 0, null),
    CLOCKMAKER("clockmaker", Kind.ACTIVE, 90, null);

    public enum Kind {
        ITEM,
        ACTIVE,
        PASSIVE,
        SHOP
    }

    private final String id;
    private final Kind kind;
    private final int cooldownSeconds;
    @Nullable
    private final Supplier<ItemStack> grant;

    JiaLeAbility(String id, Kind kind, int cooldownSeconds, @Nullable Supplier<ItemStack> grant) {
        this.id = id;
        this.kind = kind;
        this.cooldownSeconds = cooldownSeconds;
        this.grant = grant;
    }

    public String id() {
        return id;
    }

    public Kind kind() {
        return kind;
    }

    public int cooldownSeconds() {
        return cooldownSeconds;
    }

    /** 道具型能力选中时发放的物品；非道具型返回 null。 */
    @Nullable
    public ItemStack createGrantStack() {
        return grant == null ? null : grant.get();
    }

    public String nameKey() {
        return "jiale.ability." + id;
    }

    public String descKey() {
        return "jiale.ability." + id + ".desc";
    }

    public String kindKey() {
        return "jiale.ability.kind." + kind.name().toLowerCase(java.util.Locale.ROOT);
    }

    @Nullable
    public static JiaLeAbility byId(@Nullable String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        for (JiaLeAbility ability : values()) {
            if (ability.id.equals(id)) {
                return ability;
            }
        }
        return null;
    }
}
