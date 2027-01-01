package com.micatechnologies.minecraft.sum.bank;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class BankSavedDataTest {

    private static final UUID PLAYER = new UUID(3L, 4L);

    @Test
    void amountsThatAreNotNumbersNeverReachABalance() {
        BankSavedData data = new BankSavedData();
        assertTrue(data.adjust(PLAYER, 50.0));
        assertFalse(data.adjust(PLAYER, Double.NaN));
        assertFalse(data.adjust(PLAYER, Double.POSITIVE_INFINITY));
        assertFalse(data.adjust(PLAYER, Double.NEGATIVE_INFINITY));
        assertEquals(50.0, data.getBalance(PLAYER));
    }

    @Test
    void overdraftsAreRefusedAndAnExactWithdrawalEmptiesTheAccount() {
        BankSavedData data = new BankSavedData();
        data.adjust(PLAYER, 10.0);
        assertFalse(data.adjust(PLAYER, -10.01));
        assertTrue(data.adjust(PLAYER, -10.0));
        assertEquals(0.0, data.getBalance(PLAYER));
    }
}
