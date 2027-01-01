package com.micatechnologies.minecraft.sum.worlds;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorldListTest {

    private static final String FLAT = "3;minecraft:bedrock,30*minecraft:stone,minecraft:grass;1;village";

    @TempDir
    File save;

    @BeforeAll
    static void start() {
        net.minecraftforge.fml.relauncher.FMLInjectionData.class.getName();
        Bootstrap.register();
    }

    private void write(String path, String text) throws IOException {
        File file = new File(save, path);
        Files.createDirectories(file.getParentFile().toPath());
        Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static String fe(String name, int dimension, String provider) {
        return "{\"name\":\"" + name + "\",\"dimensionId\":" + dimension + ",\"provider\":\"" + provider
            + "\",\"worldType\":\"FLAT\",\"biomes\":[],\"seed\":1234567890123456789,\"generatorOptions\":\"" + FLAT
            + "\",\"mapFeaturesEnabled\":true}";
    }

    @Test
    void onlyFoldersInsideTheSaveAreSafe() {
        for (String good : new String[] {"FEMultiworld/admin", "sum/worlds/mine_2", "FEMultiworld/My World"}) {
            assertTrue(SumWorld.isSafeFolder(good), good);
        }
        for (String bad : new String[] {"", "region", "..", "../other", "sum/../../x", "sum/worlds/..", "/etc", "C:/x", "a\\b/c",
            "sum/worlds/", "sum//x", "./x", "sum/x."}) {
            assertFalse(SumWorld.isSafeFolder(bad), bad);
        }
        assertNotNull(new SumWorld("a", 0, "sum/worlds/a", "flat", 1, "").problem());
        assertNotNull(new SumWorld("a", -1, "sum/worlds/a", "flat", 1, "").problem());
        assertNull(new SumWorld("a", 2, "sum/worlds/a", "flat", 1, "").problem());
    }

    @Test
    void takesOverForgeEssentialsWorldsWhereTheyAre() throws IOException {
        write("FEData/json/Multiworld/admin.json", fe("admin", 10, "normal"));
        write("FEData/json/Multiworld/broken.json", "{\"name\":");
        write("FEData/json/Multiworld/fire.json", fe("fire", 12, "nether"));
        write("FEData/json/Multiworld/gone.json", fe("gone", 13, "normal"));
        write("FEData/json/Multiworld/out.json", fe("../region", 14, "normal"));
        assertTrue(new File(save, "FEMultiworld/admin").mkdirs());
        assertTrue(new File(save, "FEMultiworld/fire").mkdirs());
        assertTrue(new File(save, "region").mkdirs());
        NBTTagCompound data = new NBTTagCompound();
        data.setInteger("SpawnX", 5);
        data.setInteger("SpawnY", 40);
        data.setInteger("SpawnZ", -7);
        NBTTagCompound level = new NBTTagCompound();
        level.setTag("Data", data);
        try (FileOutputStream out = new FileOutputStream(new File(save, "FEMultiworld/admin/level.dat"))) {
            CompressedStreamTools.writeCompressed(level, out);
        }

        WorldList list = new WorldList();
        assertEquals(Collections.singletonList("admin"), list.addForgeEssentials(save));
        SumWorld admin = list.find("Admin");
        assertEquals(10, admin.dimension);
        assertEquals("FEMultiworld/admin", admin.folder);
        assertEquals(1234567890123456789L, admin.seed);
        assertEquals(FLAT, admin.options);
        assertEquals(WorldType.FLAT, admin.worldType());
        assertArrayEquals(new int[] {5, 40, -7}, admin.spawn);

        File file = new File(save, "sum/worlds.json");
        list.write(file);
        SumWorld again = WorldList.read(file).find("admin");
        assertEquals(1234567890123456789L, again.seed);
        assertArrayEquals(admin.spawn, again.spawn);
        assertTrue(new WorldList().addForgeEssentials(new File(save, "nothing")).isEmpty());
    }

    @Test
    void doesNotTakeABrokenListForAnEmptyOne() throws IOException {
        assertTrue(WorldList.read(new File(save, "sum/worlds.json")).worlds.isEmpty());
        for (String broken : new String[] {"", "{\"worlds\": [", "{\"worlds\": null}", "{\"worlds\": [null]}"}) {
            write("sum/worlds.json", broken);
            assertThrows(IOException.class, () -> WorldList.read(new File(save, "sum/worlds.json")), broken);
        }
    }
}
