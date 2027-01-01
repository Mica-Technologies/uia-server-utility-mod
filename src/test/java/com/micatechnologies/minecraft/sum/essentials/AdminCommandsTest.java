package com.micatechnologies.minecraft.sum.essentials;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AdminCommandsTest {

    @Test
    void everyPlaceInTheInventoryIsShownOnce() {
        Set<Integer> slots = new HashSet<>();
        for (int i = 0; i < 45; i++) {
            if (InventoryOfPlayer.slot(i) >= 0) assertTrue(slots.add(InventoryOfPlayer.slot(i)));
        }
        assertEquals(41, slots.size());
        assertEquals(9, InventoryOfPlayer.slot(0));
        assertEquals(0, InventoryOfPlayer.slot(27));
        assertEquals(40, InventoryOfPlayer.slot(40));
        assertEquals(-1, InventoryOfPlayer.slot(41));
    }

    @Test
    void readsTheGamesStatistics() {
        JsonObject stats = new JsonParser().parse("{\"stat.playOneMinute\":1200,\"stat.walkOneCm\":100,\"stat.flyOneCm\":250,"
            + "\"achievement.exploreAllBiomes\":{\"value\":0,\"progress\":[\"Plains\"]},\"stat.deaths\":{\"value\":3}}")
            .getAsJsonObject();
        assertEquals(1200, Leaderboard.score("playtime", stats));
        assertEquals(350, Leaderboard.score("distance", stats));
        assertEquals(3, Leaderboard.score("deaths", stats));
        assertEquals(0, Leaderboard.score("jumps", stats));
    }
}
