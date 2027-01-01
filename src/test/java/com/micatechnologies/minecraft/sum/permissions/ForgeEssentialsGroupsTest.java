package com.micatechnologies.minecraft.sum.permissions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ForgeEssentialsGroupsTest {

    private static final UUID BOT_A = UUID.nameUUIDFromBytes("OfflinePlayer:BotA".getBytes(StandardCharsets.UTF_8));
    private static final UUID BOT_B = UUID.nameUUIDFromBytes("OfflinePlayer:BotB".getBytes(StandardCharsets.UTF_8));

    private final PermissionStore store = new PermissionStore();

    private ForgeEssentialsGroups convert(String text) {
        return ForgeEssentialsGroups.convert(new JsonParser().parse(text.replace('\'', '"')).getAsJsonObject(), store);
    }

    private boolean may(UUID player, String node) {
        return store.resolve(player, false, node).allowed;
    }

    @Test
    void bringsGroupsMembersAndBuildingRights() {
        ForgeEssentialsGroups run = convert("{'groupPermissions':{"
            + "'_ALL_':{'fe.internal.group.priority':'0','x.y':'false'},'_PLAYERS_':{'x.y':'true'},"
            + "'_GUESTS_':{'fe.internal.prefix':'&cGUEST','fe.internal.group.priority':'10','*':'false',"
            + "'fe.protection.break.*':'false','fe.protection.place.*':'false','fe.protection.interact.*':'true',"
            + "'fe.protection.interact.minecraft.chest.*':'false','fe.protection.interact.minecraft.stone.*':'true',"
            + "'fe.protection.trample.minecraft.stone.*':'true','fe.protection.explosion':'false',"
            + "'fe.protection.fire.spread':'false','fe.protection.gamemode':'-1','fe.commands.*':'false',"
            + "'fe.commands.help':'true','command.list':'true'},"
            + "'builders':{'fe.internal.group.priority':'20','worldedit.*':'true','worldedit.anyblock':'false'},"
            + "'staff':{'fe.internal.group.priority':'20','fe.internal.group.includes':'builders','fe.teleport.tp':'true'},"
            + "'_FAKEPLAYERS_':{'fe.protection.*':'true'},'faction_rank_op':{'a':'true'}},"
            + "'playerGroups':{'(" + BOT_A + "|BotA)':['staff']},"
            + "'playerPermissions':{'(" + BOT_B + "|BotB)':{'command.give':'true'}},"
            + "'worldZones':{'0':{'areaZones':[]}}}");
        assertTrue(run.fireKept);
        assertEquals("[builders, everyone, guests, ops, staff]", store.groupNames().toString());
        assertEquals("&cGUEST", store.group("guests").prefix);

        assertFalse(may(BOT_B, "sum.protect.break.minecraft.stone"));
        assertFalse(may(BOT_B, "sum.protect.place.minecraft.stone"));
        assertFalse(may(BOT_B, "sum.protect.interact.minecraft.chest"));
        assertTrue(may(BOT_B, "sum.protect.interact.minecraft.lever"));
        // Never mentioned, so still allowed although "*" is refused.
        assertTrue(may(BOT_B, "sum.protect.pvp"));
        assertTrue(may(BOT_B, "sum.protect.trample"));
        assertFalse(may(BOT_B, "sum.protect.explosion"));
        assertEquals(false, store.group("everyone").nodes.get("sum.protect.explosion"));
        assertTrue(may(BOT_B, "command.give"));
        assertTrue(may(BOT_B, "command.help"));
        assertFalse(may(BOT_B, "command.tp"));
        // What says nothing new is not kept.
        assertFalse(store.group("guests").nodes.containsKey("sum.protect.trample.minecraft.stone"));
        assertFalse(store.group("guests").nodes.containsKey("sum.protect.interact.minecraft.stone"));

        assertNull(store.resolve(BOT_A, false, "sum.protect.break.minecraft.stone"));
        assertTrue(may(BOT_A, "worldedit.region.set"));
        assertFalse(may(BOT_A, "worldedit.anyblock"));
        assertTrue(may(BOT_A, "command.tp"));
        assertTrue(may(BOT_A, "x.y"));
    }

    @Test
    void neverGrantsSumsOwnCommandsByName() {
        // Their admin parts ask for the same name.
        convert("{'groupPermissions':{'_GUESTS_':{'*':'false','fe.economy.command.pay':'true'}}}");
        assertFalse(may(BOT_B, "command.sum"));
        assertFalse(may(BOT_B, "command.balance"));
        assertFalse(may(BOT_B, "sum.jail"));
    }
}
