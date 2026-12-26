package org.agmas.noellesroles.game.apocalypse;

public final class SoulApostleRole extends ApocalypseKnightRole {
    public SoulApostleRole() {
        super("fifth_seal_soul", 0xF4C860, true, false, MoodType.REAL, Integer.MAX_VALUE);
        setCanUseInstinct(false);
        setCanSeeCoin(true);
    }
}
