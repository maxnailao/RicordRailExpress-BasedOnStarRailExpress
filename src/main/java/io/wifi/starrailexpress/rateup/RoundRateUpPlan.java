package io.wifi.starrailexpress.rateup;

import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.modifiers.SREModifier;

import java.util.Map;
import java.util.Set;

public final class RoundRateUpPlan {
    public final Map<ResourceLocation, Integer> triggeredRoles;
    public final Map<ResourceLocation, Integer> triggeredModifiers;

    private final Set<ResourceLocation> eligibleCompanions;

    public RoundRateUpPlan(Map<ResourceLocation, Integer> roles, Map<ResourceLocation, Integer> modifiers) {
        this(roles, modifiers, Set.of());
    }

    RoundRateUpPlan(Map<ResourceLocation, Integer> roles, Map<ResourceLocation, Integer> modifiers,
            Set<ResourceLocation> eligibleCompanions) {
        triggeredRoles = Map.copyOf(roles);
        triggeredModifiers = Map.copyOf(modifiers);
        this.eligibleCompanions = Set.copyOf(eligibleCompanions);
    }

    public boolean isCompanionEligible(SRERole role) {
        return eligibleCompanions.contains(role.identifier());
    }

    public static int getTriggeredRoleRate(SRERole role) {
        return role == null ? 0 : RoleRateUpManager.getCurrentRoundPlan().triggeredRoles
                .getOrDefault(role.identifier(), 0);
    }

    public static int getTriggeredModifierRate(SREModifier modifier) {
        return modifier == null ? 0 : RoleRateUpManager.getCurrentRoundPlan().triggeredModifiers
                .getOrDefault(modifier.identifier(), 0);
    }

    public static boolean isRoleTriggered(SRERole role) {
        return getTriggeredRoleRate(role) > 0;
    }

    public static boolean isModifierTriggered(SREModifier modifier) {
        return getTriggeredModifierRate(modifier) > 0;
    }
}
