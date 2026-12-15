package io.wifi.starrailexpress.client.data;

import com.google.gson.Gson;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.rateup.RoleRateUpState;
import org.agmas.harpymodloader.modifiers.SREModifier;

public final class ClientRoleRateUpCache {
    private static final Gson GSON = new Gson();
    private static volatile RoleRateUpState state = new RoleRateUpState();
    private static volatile int revision;

    private ClientRoleRateUpCache() {
    }

    public static void update(String json) {
        try {
            RoleRateUpState parsed = GSON.fromJson(json, RoleRateUpState.class);
            if (parsed != null) {
                state = parsed.normalized();
                revision++;
            }
        } catch (RuntimeException ignored) {
            // Keep the last valid state if parsing fails.
        }
    }

    public static RoleRateUpState snapshot() {
        return state.copy();
    }

    public static int revision() {
        return revision;
    }

    public static int activeRate(Object entry) {
        if (!state.enabled) {
            return 0;
        }
        if (entry instanceof SRERole role) {
            return state.rateForRole(role.identifier().toString());
        }
        if (entry instanceof SREModifier modifier) {
            return state.rateForModifier(modifier.identifier().toString());
        }
        return 0;
    }

    public static void clear() {
        state = new RoleRateUpState();
        revision++;
    }
}
