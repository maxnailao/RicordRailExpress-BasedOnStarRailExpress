
package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.Harpymodloader;
import org.ladysnake.cca.api.v3.component.ComponentKey;

import java.util.*;

public class TMMRoles {
    public static final Map<ResourceLocation, SRERole> ROLES = new HashMap<>();
    public static final List<ComponentKey<? extends RoleComponent>> COMPONENT_KEYS = new ArrayList<>();
    public static final SRERole DISCOVERY_CIVILIAN = registerRole(
            new OriginalRole(SRE.id("discovery_civilian"), 0x5CFF4A, false, false, SRERole.MoodType.NONE, -1, true))
            .setCanPickUpRevolver(false).setNeutrals(true).setCanBeRandomedByOtherRoles(false).setOtherModeRole(true);
    public static final SRERole CIVILIAN = registerRole(new OriginalRole(SRE.id("civilian"), 0x36E51B, true, false,
            SRERole.MoodType.REAL, GameConstants.getInTicks(0, 10), false));
    public static final SRERole VIGILANTE = registerRole(new OriginalRole(SRE.id("vigilante"), 0x1B8AE5, true, false,
            SRERole.MoodType.REAL, GameConstants.getInTicks(0, 10), false) {
        @Override
        public List<ItemStack> getDefaultItems() {
            return List.of(new ItemStack(TMMItems.REVOLVER).copy());
        }
    }.setVigilanteTeam(true).setDefaultMax(0).setCanSetSpawnInfoInConfig(false));
    public static final SRERole KILLER = registerRole(
            new OriginalRole(SRE.id("killer"), 0xC13838, false, true, SRERole.MoodType.FAKE, -1, true));
    public static final SRERole LOOSE_END = registerRole(
            new LooseEndRole(SRE.id("loose_end"), 0x9F0000, false, false, SRERole.MoodType.NONE, -1, false,
                    List.of(new MobEffectInstance(
                            MobEffects.MOVEMENT_SPEED, 30 * 20, 1, true, false, true
                    ), new MobEffectInstance(
                            MobEffects.WATER_BREATHING, 30 * 20, 2, true, false, true
                    ), new MobEffectInstance(
                            MobEffects.DOLPHINS_GRACE, 30 * 20, 1, true, false, true
                    ))))
            .setCanSeeTime(true).setCanUseInstinct(true).setCanBeRandomedByOtherRoles(false);

    public static SRERole registerRole(SRERole role, String... flags) {
        return registerRole(role.addFlag(flags));
    }

    public static SRERole registerRole(SRERole role) {
        ROLES.put(role.identifier(), role);
        if (role.getComponentKey() != null) {
            COMPONENT_KEYS.add(role.getComponentKey());
        }
        return role;
    }

    public static void addRoleComponents(ComponentKey<? extends RoleComponent> componentKeyToAdd) {
        COMPONENT_KEYS.add(componentKeyToAdd);
    }

    public static HashSet<String> getAllFlags() {
        HashSet<String> filters = new HashSet<>();
        for (var it : ROLES.values()) {
            filters.addAll(it.getFlags());
        }
        return filters;
    }

    public static SRERole getRole(ResourceLocation id) {
        return ROLES.getOrDefault(id, null);
    }

    /**
     * 自选职业卡黑名单：按职业 {@link ResourceLocation} 的 path 精确禁用（跨命名空间通用）。
     * <p>
     * 仅保留<b>开局不会自然刷新</b>的局内转化 / 召唤 / 修饰符衍生 / 事件专属 / 未开放职业。
     * 所有可在谋杀模式开局自然刷新（含彩蛋、东方、特殊地图、特殊警长、双向绑定成对）的职业均允许进入自选池，
     * 并由 {@link io.wifi.starrailexpress.progression.SelfSelectGate} 与
     * {@link io.wifi.starrailexpress.progression.SelfSelectValidator} 按对局模式、地图、人数、阵营预算及绑定规则严格校验。
     * </p>
     */
    public static final Set<String> SELF_SELECT_DENY_PATHS = Set.of(
            // 教父招募转化的家族成员（开局只刷教父）
            "mafioso", "janitor", "nutritionist", "parasol",
            // 蜂后复活尸体召唤的蜜蜂成员（开局只刷蜂后）
            "bee_worker", "bee_wasp",
            // 局内技能 / 理智 / 击杀 / 修饰符转化衍生的职业
            "majo", "priest", "remilia_blood_servant", "better_vigilante",
            "traitor", "monokuma", "cat_killer",
            // 事件专属与未开放自然刷新的职业
            "fake_steve", "manipulator",
            // 亡命徒及其他模式变体
            "loose_end", "super_loose_end", "tufu_morelooseend", "qingsuanzhe_morelooseend");

    /**
     * 是否可由「自选职业卡」（以及平民卡指定职业）选择。
     * <p>
     * 允许所有可在谋杀模式开局自然刷新的职业（包括普通职业、彩蛋职业、东方职业、特殊地图职业、警长阵营以及开局成对绑定职业），
     * 排除原版基础职业（{@code VANNILA_ROLES}）、其他模式专属职业（{@code isOtherModeRole()}）、
     * 显式禁止自选的转化/事件职业（{@code !isSelfSelectable()} 或 {@link #SELF_SELECT_DENY_PATHS}），
     * 以及既非动态池也无绑定关系且 {@code defaultMaxCount <= 0} 的未启用职业。
     * </p>
     */
    public static boolean isSelfSelectableRole(SRERole role) {
        if (role == null) {
            return false;
        }
        // 自选黑名单：命中即禁用（按 path 精确匹配）
        if (SELF_SELECT_DENY_PATHS.contains(role.identifier().getPath())) {
            return false;
        }
        // 显式声明不可自选（转化 / 派生 / 事件生成的职业走这里）
        if (!role.isSelfSelectable()) {
            return false;
        }
        // 只允许谋杀模式体系的职业（排除原版基础职业与其他模式专属职业）
        if (Harpymodloader.VANNILA_ROLES.contains(role) || role.isOtherModeRole()) {
            return false;
        }
        // 动态刷新池（彩蛋、东方、特殊地图、警长阵营）或开局双向绑定成对职业虽可能 defaultMaxCount <= 0，
        // 但在满足对应刷新规则时均可自然刷新，因此允许自选并在开局按规则复查。
        boolean dynamicOrLinkedSpawn = (role instanceof EggRole)
                || (role instanceof TouhouRole)
                || role.isSpecialMapRole()
                || role.isVigilanteTeam()
                || !role.occupationRoles.isEmpty()
                || !role.occupationedRoles.isEmpty();
        if (role.defaultMaxCount <= 0 && !dynamicOrLinkedSpawn) {
            return false;
        }
        return true;
    }
}
