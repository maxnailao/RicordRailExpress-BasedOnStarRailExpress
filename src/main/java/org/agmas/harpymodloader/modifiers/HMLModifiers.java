package org.agmas.harpymodloader.modifiers;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashSet;

public class HMLModifiers {

    public static final ArrayList<SREModifier> MODIFIERS = new ArrayList<>();

    public static final Object LOCK = new Object();

    public static SREModifier getModifier(ResourceLocation id) {
        synchronized (LOCK) {
            return MODIFIERS.stream().filter(modifier -> java.util.Objects.equals(modifier.identifier(), id))
                    .findFirst().orElse(null);
        }
    }

    public static SREModifier getModifierByPath(String path) {
        synchronized (LOCK) {
            return MODIFIERS.stream().filter(modifier -> modifier.identifier() != null
                    && modifier.identifier().getPath().equals(path)).findFirst().orElse(null);
        }
    }

    public static void init() {
    }

    public static SREModifier register(SREModifier modifier) {
        return registerModifier(modifier);
    }

    public static SREModifier register(SREModifier modifier, String... flags) {
        return registerModifier(modifier, flags);
    }

    public static SREModifier registerModifier(SREModifier modifier, String... flags) {
        return registerModifier(modifier.addFlag(flags));
    }

    public static SREModifier registerModifier(SREModifier modifier) {
        synchronized (LOCK) {
            MODIFIERS.add(modifier);
            return modifier;
        }
    }

    public static SREModifier registerCustomModifier(SREModifier modifier) {
        synchronized (LOCK) {
            if (getModifier(modifier.identifier()) != null) {
                return null;
            }
            return registerModifier(modifier);
        }
    }

    public static boolean unregisterCustomModifier(SREModifier modifier) {
        synchronized (LOCK) {
            return MODIFIERS.remove(modifier);
        }
    }

    public static java.util.List<SREModifier> snapshot() {
        synchronized (LOCK) {
            return java.util.List.copyOf(MODIFIERS);
        }
    }

    public static HashSet<String> getAllFlags() {
        HashSet<String> filters = new HashSet<>();
        for (var it : snapshot()) {
            filters.addAll(it.getFlags());
        }
        return filters;
    }
}
