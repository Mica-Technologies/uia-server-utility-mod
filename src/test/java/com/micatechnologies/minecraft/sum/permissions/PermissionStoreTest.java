package com.micatechnologies.minecraft.sum.permissions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.micatechnologies.minecraft.sum.permissions.PermissionStore.Group;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PermissionStoreTest {

    private static final UUID BOT_A = UUID.nameUUIDFromBytes("OfflinePlayer:BotA".getBytes(StandardCharsets.UTF_8));

    private final PermissionStore store = new PermissionStore();

    private Boolean ask(boolean op, String node) {
        PermissionStore.Answer answer = store.resolve(BOT_A, op, node);
        return answer == null ? null : answer.allowed;
    }

    @Test
    void withNothingSetUpThereIsNoAnswer() {
        assertNull(ask(false, "sum.protect.break.minecraft.stone"));
        assertNull(ask(true, "command.give"));
        assertEquals(Arrays.asList("guests", "everyone"), store.groupsOf(BOT_A, false));
        assertEquals(Arrays.asList("ops", "everyone"), store.groupsOf(BOT_A, true));
    }

    @Test
    void theNearestEntryDecides() {
        Group guests = store.group("guests");
        store.set(guests.nodes, "*", false);
        store.set(guests.nodes, "a.*", true);
        store.set(guests.nodes, "a.b.*", false);
        store.set(guests.nodes, "A.B.C", true);
        assertEquals(false, ask(false, "x"));
        assertEquals(true, ask(false, "a.z"));
        assertEquals(false, ask(false, "a.b"));
        assertEquals(false, ask(false, "a.b.d"));
        assertEquals(true, ask(false, "a.b.c"));
        store.set(guests.nodes, "a.b.c", null);
        assertEquals(false, ask(false, "a.b.c"));
        // "a.*" is about what is under a, not about what starts with it.
        assertEquals(false, ask(false, "ab.c"));
    }

    @Test
    void thePlayerThenPriorityThenIncludesThenEveryone() {
        store.createGroup("builders", 20).nodes.put("n", false);
        Group staff = store.createGroup("staff", 30);
        staff.includes.add("builders");
        // Groups that include each other must not go round for ever.
        store.group("builders").includes.add("staff");
        store.group("everyone").nodes.put("n", true);
        store.player(BOT_A, "BotA").groups.add("staff");
        assertEquals(Arrays.asList("staff", "builders", "everyone"), store.groupsOf(BOT_A, false));
        assertEquals(Arrays.asList("ops", "staff", "builders", "everyone"), store.groupsOf(BOT_A, true));
        assertEquals(false, ask(false, "n"));
        staff.nodes.put("n", true);
        assertEquals(true, ask(false, "n"));
        store.player(BOT_A, "").nodes.put("n", false);
        assertEquals("the player", store.resolve(BOT_A, false, "n").from);
        assertEquals("BotA", store.members("staff").get(0));
    }

    @Test
    void someoneWhoseGroupIsDeletedIsAGuestAgain() {
        store.createGroup("staff", 30);
        store.player(BOT_A, "BotA").groups.add("staff");
        store.deleteGroup("staff");
        assertEquals(Arrays.asList("guests", "everyone"), store.groupsOf(BOT_A, false));
        assertThrows(IllegalArgumentException.class, () -> store.deleteGroup("everyone"));
    }

    @Test
    void savesAndLoads(@TempDir Path dir) throws IOException {
        Group staff = store.createGroup("staff", 30);
        staff.prefix = "&f[&dSTAFF&f]";
        staff.includes.add("guests");
        staff.nodes.put("worldedit.*", true);
        store.player(BOT_A, "BotA").groups.add("staff");
        Path file = dir.resolve("sum/permissions.json");
        store.write(file.toFile());
        store.write(file.toFile());
        PermissionStore loaded = PermissionStore.read(file.toFile());
        assertEquals(store.toJson(), loaded.toJson());
        assertEquals("&f[&dSTAFF&f]", loaded.group("staff").prefix);
        assertTrue(loaded.resolve(BOT_A, false, "worldedit.region.set").allowed);
        assertFalse(Files.exists(dir.resolve("sum/permissions.json.new")));
    }

    @Test
    void aFileThatIsNotRightIsRefusedWhole() {
        for (String text : new String[] {"", "{", "[]", "{}", "{\"groups\":{\"guests\":{\"permissions\":{\"a\":\"flase\"}}}}",
            "{\"groups\":{},\"players\":{\"BotA\":{}}}"}) {
            assertThrows(IOException.class, () -> PermissionStore.fromJson(text), text);
        }
    }
}
