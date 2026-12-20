package org.agmas.noellesroles.game.apocalypse;

/** 冥链特效包按枚举顺序传输阶段编号。 */
public enum HookPhase {
    EXTEND, LATCH_PULL, RELEASE_HIT, RETRACT_WALL, RETRACT_MISS;

    public static final double STEP = 3.2;
}
