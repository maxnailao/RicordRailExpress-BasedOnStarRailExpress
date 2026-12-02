package org.agmas.noellesroles.utils;

import org.agmas.harpymodloader.modifiers.HMLModifiers;

import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.SREAbstractInfoClass;
import net.minecraft.network.chat.Component;

import java.text.Collator;
import java.util.*;

public class FlagUtils {
    public static HashSet<String> getAllFlags() {
        HashSet<String> set = new HashSet<String>();
        set.addAll(getAllRoleFlags());
        set.addAll(getAllModifierFlags());
        return set;
    }

    public static Collator COLLATOR = Collator.getInstance();
    public static Comparator<String> comparator = (a, b) -> {
        if (a.startsWith("inner.") && !b.startsWith("inner."))
            return -1;
        if (!a.startsWith("inner.") && b.startsWith("inner."))
            return 1;
        String aText = getFlagName(a).getString();
        String bText = getFlagName(b).getString();
        return COLLATOR.compare(aText, bText);
    };

    public static LinkedHashSet<String> getAllFlagsSorted() {
        ArrayList<String> list = new ArrayList<>(getAllFlags());
        list.sort(comparator);
        return new LinkedHashSet<>(list);
    }

    public static Component getFlagName(String flag) {
        if (flag.isBlank())
            return Component.empty();
        String path = "screen.roleintroduce.flag." + flag;
        return Component.translatableWithFallback(path, flag.toUpperCase().replaceAll("_", " "));
    }

    public static void applyCustomFlags(SREAbstractInfoClass info, List<String> tags) {
        if (info == null || tags == null) {
            return;
        }
        for (String tag : tags) {
            String value = tag == null ? "" : tag.trim();
            if (!value.isEmpty()) {
                info.getFlags().add(value);
            }
        }
    }

    public static HashSet<String> getAllRoleFlags() {
        return TMMRoles.getAllFlags();
    }

    public static HashSet<String> getAllModifierFlags() {
        return HMLModifiers.getAllFlags();
    }
}
