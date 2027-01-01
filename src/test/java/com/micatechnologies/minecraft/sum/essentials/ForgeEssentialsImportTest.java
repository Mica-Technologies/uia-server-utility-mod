package com.micatechnologies.minecraft.sum.essentials;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.micatechnologies.minecraft.sum.essentials.EssentialsConfig.Access;
import com.micatechnologies.minecraft.sum.essentials.EssentialsSavedData.PlayerRecord;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Samples are what ForgeEssentials 12.5.1 wrote on a test server. */
class ForgeEssentialsImportTest {

    private static final UUID ANA = UUID.fromString("13e3b252-b051-3f1a-a391-3130352f76b5");
    private static final String SPOT = "{\"dim\":-1,\"pitch\":10.0,\"yaw\":90.0,\"xd\":-916.5,\"yd\":4.0,\"zd\":47.5}";

    @TempDir
    Path feData;

    private void write(String file, String text) throws IOException {
        Path path = feData.resolve("json").resolve(file);
        Files.createDirectories(path.getParent());
        Files.write(path, text.getBytes(StandardCharsets.UTF_8));
    }

    private static JsonObject json(String text) {
        return new JsonParser().parse(text).getAsJsonObject();
    }

    private EssentialsSavedData imported(EssentialsSavedData data) {
        new ForgeEssentialsImport(feData.toFile(), data).importData();
        // Through a save and back, as on a real server.
        EssentialsSavedData loaded = new EssentialsSavedData();
        loaded.readFromNBT(data.writeToNBT(new NBTTagCompound()));
        return loaded;
    }

    @Test
    void importsEverything() throws IOException {
        write("Warp/245@41.json", SPOT);
        write("Kit/starter.json", "{\"name\":\"starter\",\"cooldown\":300,\"items\":[{\"itemID\":\"minecraft:stone\","
            + "\"stackSize\":32,\"damage\":2}],\"armor\":[null,null,null,{\"itemID\":\"minecraft:iron_helmet\","
            + "\"stackSize\":1,\"damage\":0}]}");
        write("Kit/plain.json", "{\"name\":\"plain\",\"cooldown\":-1,\"items\":[],\"armor\":[null,null,null,null]}");
        write("PlayerInfo/" + ANA + ".json", "{\"home\":" + SPOT + ",\"lastTeleportOrigin\":" + SPOT
            + ",\"namedTimeout\":{\"KIT_plain\":\"Dec 29, 2036 12:32:14 PM\",\"KIT_starter\":\"Jan 1, 2020 1:00:00 AM\"}}");
        write("PersonalWarp/" + ANA + ".json", "{\"Mine\":" + SPOT + "}");
        write("Mails/" + ANA + ".json", "{\"user\":\"(" + ANA + "|Ana)\",\"mails\":[{\"sender\":\"("
            + "931ffc2d-2e21-393e-9906-f6205ec0cbae|Ben)\",\"message\":\"hi\",\"timestamp\":\"Jan 1, 2027 12:31:23 PM\"}]}");

        EssentialsSavedData data = imported(new EssentialsSavedData());

        Spot warp = data.warps.get("245@41");
        assertEquals(-1, warp.dimension);
        assertEquals(-916.5, warp.x);
        assertEquals(90f, warp.yaw);
        assertEquals(300, data.kits.get("starter").cooldownSeconds);
        assertEquals("minecraft:stone", data.kits.get("starter").items.get(0).getString("id"));
        assertEquals(32, data.kits.get("starter").items.get(0).getByte("Count"));
        assertTrue(data.kits.get("starter").armor.get(0).isEmpty());
        assertEquals("minecraft:iron_helmet", data.kits.get("starter").armor.get(3).getString("id"));
        PlayerRecord ana = data.player(ANA);
        assertEquals("[home, mine]", ana.homes.keySet().toString());
        assertNotNull(ana.back);
        assertEquals(Long.MAX_VALUE, ana.kitReadyAt.get("plain"));
        assertNull(ana.kitReadyAt.get("starter"), "an expired cooldown is not worth keeping");
        assertEquals("Ben", ana.mail.get(0).sender);
        assertEquals("hi", ana.mail.get(0).text);
    }

    @Test
    void skipsHalfWrittenFilesAndKeepsWhatSumHas() throws IOException {
        write("Kit/typed.json", "{\n  \"name\": \"typed\",\n  \"cooldown\": 10,\n  \"items\": [");
        write("Warp/town.json", SPOT);
        write("Warp/port.json", SPOT);
        EssentialsSavedData data = new EssentialsSavedData();
        data.warps.put("town", new Spot(0, 1, 2, 3, 0, 0));

        data = imported(data);

        assertTrue(data.kits.isEmpty());
        assertEquals(1, data.warps.get("town").x);
        assertNotNull(data.warps.get("port"));
    }

    @Test
    void readsTypedItemData() {
        NBTTagCompound tag = ForgeEssentialsImport.compound(json("{\"S:st\":\"x\",\"l:lo\":4,\"i:in\":3,\"f:fl\":1.5,"
            + "\"S:ls\":[\"a\",\"b\"],\"c:cm\":{\"b:z\":1},\"s:sh\":2,\"c:lc\":[{\"i:q\":1}],\"I:ia\":[5,6],"
            + "\"d:ld\":[1],\"B:ba\":[1,2]}"));
        assertEquals("x", tag.getString("st"));
        assertEquals(4L, tag.getLong("lo"));
        assertEquals(2, tag.getShort("sh"));
        assertEquals(1, tag.getCompoundTag("cm").getByte("z"));
        assertEquals("b", tag.getTagList("ls", 8).getStringTagAt(1));
        assertEquals(1, tag.getTagList("lc", 10).getCompoundTagAt(0).getInteger("q"));
        assertEquals(1, tag.getTagList("ld", 6).tagCount());
        assertArrayEquals(new int[] {5, 6}, tag.getIntArray("ia"));
        assertArrayEquals(new byte[] {1, 2}, tag.getByteArray("ba"));
    }

    @Test
    void readsPermissionsAsAnOrdinaryPlayerHasThem() {
        JsonObject permissions = json("{\"groupPermissions\":{\"_ALL_\":{\"fe.internal.spawn.location\":"
            + "\"[-916.5,4.0,47.5,dim=0,pitch=1.0,yaw=2.0]\",\"fe.teleport.warp.*\":\"true\",\"fe.chat.mail\":\"true\"},"
            + "\"_GUESTS_\":{\"fe.chat.mail\":\"false\",\"fe.teleport.tpa.timeout\":\"20\"},"
            + "\"_OPS_\":{\"fe.teleport.top\":\"true\"}}}");
        assertEquals(Access.OPS, ForgeEssentialsImport.who(permissions, "fe.chat.mail", true));
        assertEquals(Access.EVERYONE, ForgeEssentialsImport.who(permissions, "fe.teleport.warp.warp.*", false));
        assertEquals(Access.OPS, ForgeEssentialsImport.who(permissions, "fe.teleport.top", false));
        assertEquals("20", ForgeEssentialsImport.value(permissions, "fe.teleport.tpa.timeout"));
        Spot spawn = ForgeEssentialsImport.spawn(permissions);
        assertNotNull(spawn);
        assertEquals(47.5, spawn.z);
        assertEquals(2f, spawn.yaw);
        assertNull(ForgeEssentialsImport.spawn(new JsonObject()));
    }

    @Test
    void datesFromOlderAndNewerJavas() {
        assertNotNull(ForgeEssentialsImport.date("Jan 1, 2027 12:31:23 PM"));
        assertEquals(ForgeEssentialsImport.date("Jan 1, 2027 12:31:23 PM"),
            ForgeEssentialsImport.date("Jan 1, 2027 12:31:23\u202fPM"));
        assertNull(ForgeEssentialsImport.date("yesterday"));
    }
}
