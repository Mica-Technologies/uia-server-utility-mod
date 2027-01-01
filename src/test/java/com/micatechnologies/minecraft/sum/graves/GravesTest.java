package com.micatechnologies.minecraft.sum.graves;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GravesTest {

    /** The totals listed on the Minecraft wiki. */
    @Test
    void countsExperienceByLevel() {
        assertEquals(0, Graves.experience(0, 0));
        assertEquals(7, Graves.experience(1, 0));
        assertEquals(352, Graves.experience(16, 0));
        assertEquals(394, Graves.experience(17, 0));
        assertEquals(1395, Graves.experience(30, 0));
        assertEquals(1507, Graves.experience(31, 0));
        assertEquals(1628, Graves.experience(32, 0));
        assertEquals(1451, Graves.experience(30, 0.5F));
    }
}
