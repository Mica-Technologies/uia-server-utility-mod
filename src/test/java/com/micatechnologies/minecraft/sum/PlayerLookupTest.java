package com.micatechnologies.minecraft.sum;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PlayerLookupTest {

    private static final UUID ID = new UUID(1L, 2L);
    private static final Map<UUID, String> KNOWN = Collections.singletonMap(ID, "Builder");

    @Test
    void findsAKnownNameInAnyCase() {
        assertEquals(ID, PlayerLookup.findByName(KNOWN, "bUILDER").getId());
        assertEquals("Builder", PlayerLookup.findByName(KNOWN, "builder").getName());
    }

    @Test
    void unknownNamesAreNullRatherThanLookedUp() {
        assertNull(PlayerLookup.findByName(KNOWN, "nobody"));
        assertNull(PlayerLookup.findKnown(null, "Builder"));
    }
}
