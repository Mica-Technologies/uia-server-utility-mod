package com.micatechnologies.minecraft.sum.essentials;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class ExtrasTest {

    private static JsonObject json(String text) { return new JsonParser().parse(text).getAsJsonObject(); }

    @Test
    void dyingCostsAShareOrAnAmount() {
        assertEquals(100, WalletEvents.toll(1000, 0.1));
        assertEquals(1.23, WalletEvents.toll(12.34, 0.1));
        assertEquals(50, WalletEvents.toll(1000, 50));
        assertEquals(20, WalletEvents.toll(20, 50));
        assertEquals(0, WalletEvents.toll(1000, 0));
        assertEquals(0, WalletEvents.toll(0, 0.1));
        assertEquals(0, WalletEvents.toll(Double.NaN, 0.1));
    }

    @Test
    void readsForgeEssentialsWallets() {
        assertEquals(1000, ForgeEssentialsImport.wallet(json("{\"amount\":1000,\"fraction\":0.0}")));
        assertEquals(12.35, ForgeEssentialsImport.wallet(json("{\"amount\":12,\"fraction\":0.345}")), 0.011);
        assertEquals(0, ForgeEssentialsImport.wallet(json("{\"amount\":-5}")));
        assertEquals(0, ForgeEssentialsImport.wallet(json("{}")));
    }

    @Test
    void readsSigns() {
        assertEquals("/warp shop north", Signs.command("warp", " shop ", "north"));
        assertEquals("/spawn", Signs.command("/spawn", "", ""));
        assertEquals("\u00a7cRed & \u00a7lbold", Signs.colored("&cRed & &lbold"));
        assertEquals("&cRed", Signs.plain("\u00a7cRed"));
        assertEquals("", Signs.line(null));
    }
}
