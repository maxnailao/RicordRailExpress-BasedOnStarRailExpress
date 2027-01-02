package io.wifi.starrailexpress.backpack;

import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;

/** 可交换的仓库卡种。自选卡有独立的库存字段。 */
public enum TradeCard {
    CIVILIAN(FactionCardType.CIVILIAN),
    KILLER(FactionCardType.KILLER),
    NEUTRAL(FactionCardType.NEUTRAL),
    NEUTRAL_FOR_KILLER(FactionCardType.NEUTRAL_FOR_KILLER),
    SELF_SELECT(FactionCardType.NONE);

    public final FactionCardType faction;

    TradeCard(FactionCardType faction) {
        this.faction = faction;
    }

    public int count(BackpackState state) {
        return this == SELF_SELECT ? state.selfSelectCards : state.cards.getOrDefault(faction, 0);
    }

    void change(BackpackState state, int delta) {
        if (this == SELF_SELECT) state.selfSelectCards += delta;
        else state.cards.put(faction, count(state) + delta);
    }
}
