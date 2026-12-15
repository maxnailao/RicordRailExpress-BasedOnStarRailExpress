package io.wifi.starrailexpress.rateup;

import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

public final class RoleRateUpState {
    public boolean enabled;
    public boolean announceOnStart = true;
    public Map<String, Integer> roleRates = new LinkedHashMap<>();
    public Map<String, Integer> modifierRates = new LinkedHashMap<>();
    public long version;

    public RoleRateUpState normalized() {
        roleRates = normalize(roleRates);
        modifierRates = normalize(modifierRates);
        return this;
    }

    private static Map<String, Integer> normalize(Map<String, Integer> source) {
        Map<String, Integer> result = new LinkedHashMap<>();
        if (source != null) {
            source.forEach((id, rate) -> {
                if (id != null && rate != null && rate > 0 && ResourceLocation.tryParse(id) != null) {
                    result.put(id, Math.min(100, rate));
                }
            });
        }
        return result;
    }

    public RoleRateUpState copy() {
        var copy = new RoleRateUpState();
        copy.enabled = enabled;
        copy.announceOnStart = announceOnStart;
        copy.version = version;
        copy.roleRates = normalize(roleRates);
        copy.modifierRates = normalize(modifierRates);
        return copy;
    }

    public int rateForRole(String id) {
        return roleRates == null ? 0 : roleRates.getOrDefault(id, 0);
    }

    public int rateForModifier(String id) {
        return modifierRates == null ? 0 : modifierRates.getOrDefault(id, 0);
    }

    public boolean hasAnyRates() {
        return !roleRates.isEmpty() || !modifierRates.isEmpty();
    }
}
