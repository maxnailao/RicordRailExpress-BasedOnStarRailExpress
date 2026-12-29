package io.wifi.starrailexpress.backpack;

import com.google.gson.Gson;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;

/** Run with assertions enabled against build/classes/java/main and Gson. */
public class LotteryReceiptTest {
    public static void main(String[] args) {
        Gson gson = new Gson();
        BackpackState original = gson.fromJson("{}", BackpackState.class).normalized();
        original.cards.put(FactionCardType.CIVILIAN, 9);
        original.selfSelectCards = 9;
        assert original.queueLottery("batch-1", 1, 1);
        assert original.fillLottery(10);
        assert original.cards.get(FactionCardType.CIVILIAN) == 10;
        assert original.lotteryReserve.get(FactionCardType.CIVILIAN) == 20;
        assert original.lotteryReserve.get(FactionCardType.NEUTRAL) == 11;
        assert original.selfSelectCards == 10 && original.lotterySelectReserve == 2;
        var copy = BackpackState.createDefault();
        copy.copyFrom(gson.fromJson(gson.toJson(original), BackpackState.class));
        assert !copy.queueLottery("batch-1", 1, 1);
        assert !copy.fillLottery(10);
        copy.cards.put(FactionCardType.CIVILIAN, 3);
        copy.selfSelectCards = 5;
        assert copy.fillLottery(10);
        assert copy.lotteryReserve.get(FactionCardType.CIVILIAN) == 13;
        assert copy.selfSelectCards == 7 && copy.lotterySelectReserve == 0;
        assert copy.queueLottery("batch-2", 2, 0);
        assert copy.fillLottery(0);
        assert copy.lotteryReserve.isEmpty();
        assert copy.cards.get(FactionCardType.CIVILIAN) == 25;
        assert copy.cards.get(FactionCardType.NEUTRAL) == 23;
        System.out.println("PASS lottery receipt, legacy save, overflow, serialization, retry and refill");
    }
}
