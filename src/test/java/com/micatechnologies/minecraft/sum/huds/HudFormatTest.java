package com.micatechnologies.minecraft.sum.huds;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Tests the pure HUD formatters extracted into {@link HudFormat} — the number/label math that
 * SUM's own HUDs' {@code getText} used to inline.
 */
class HudFormatTest {

    // --- borderDistance ---

    @Test
    void borderDistanceIsRadiusMinusMaxAxis() {
        assertEquals(5000, HudFormat.borderDistance(5000, 0, 0));
        assertEquals(1000, HudFormat.borderDistance(5000, 4000, -3000));
        assertEquals(1000, HudFormat.borderDistance(5000, 3000, 4000));
        assertEquals(-1000, HudFormat.borderDistance(5000, 6000, 0), "negative outside the border");
    }

    // --- loyalty ---

    @Test
    void loyaltyShowsCurrentAndNextMinutes() {
        assertEquals("12m / 30m", HudFormat.loyalty(14400, 36000));
        assertEquals("12m", HudFormat.loyalty(14400, -1), "no next milestone → current only");
        assertEquals("0m", HudFormat.loyalty(600, -1), "sub-minute ticks floor to 0m");
    }

    // --- plotInfo ---

    @Test
    void plotInfoAppendsOwnerWhenShown() {
        assertEquals("Apt 4 (alex)", HudFormat.plotInfo("Apt 4", "alex", true));
        assertEquals("Apt 4", HudFormat.plotInfo("Apt 4", "", true), "empty owner → name only");
        assertEquals("Apt 4", HudFormat.plotInfo("Apt 4", "alex", false));
    }
}
