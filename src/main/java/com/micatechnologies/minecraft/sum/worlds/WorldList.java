package com.micatechnologies.minecraft.sum.worlds;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.micatechnologies.minecraft.sum.Sum;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;

/** The extra worlds of a save, kept in {@code sum/worlds.json}. */
final class WorldList {

    static final String FE_FOLDER = "FEMultiworld";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    boolean forgeEssentialsImported;
    List<SumWorld> worlds = new ArrayList<>();

    @Nullable
    SumWorld find(String name) {
        for (SumWorld world : worlds) {
            if (world.name.equalsIgnoreCase(name)) return world;
        }
        return null;
    }

    static WorldList read(File file) throws IOException {
        if (!file.exists()) return new WorldList();
        try {
            WorldList list = GSON.fromJson(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8), WorldList.class);
            if (list == null || list.worlds == null || list.worlds.contains(null)) throw new IOException(file + " is not complete");
            return list;
        } catch (JsonParseException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    /** Through a second file, so that stopping halfway leaves the old one. */
    void write(File file) throws IOException {
        Files.createDirectories(file.getParentFile().toPath());
        Path next = new File(file.getPath() + ".new").toPath();
        Files.write(next, GSON.toJson(this).getBytes(StandardCharsets.UTF_8));
        Files.move(next, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Adds the worlds ForgeEssentials made. They keep their number, so players and teleports in them
     * stay valid, and their files stay where they are. ForgeEssentials' own files are only read.
     *
     * @return the names of those added
     */
    List<String> addForgeEssentials(File save) {
        List<String> added = new ArrayList<>();
        File[] files = new File(save, "FEData/json/Multiworld").listFiles((dir, name) -> name.endsWith(".json"));
        if (files == null) return added;
        Arrays.sort(files);
        for (File file : files) {
            try {
                JsonObject from = new JsonParser().parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8))
                    .getAsJsonObject();
                SumWorld world = fromForgeEssentials(from);
                File folder = new File(save, world.folder);
                String problem = !"normal".equalsIgnoreCase(from.get("provider").getAsString())
                    ? "SUM only has worlds like the overworld, and this is a " + from.get("provider").getAsString() : world.problem();
                if (problem == null && !folder.isDirectory()) problem = "it has no files";
                if (problem == null && find(world.name) != null) problem = "there already is a world with that name";
                if (problem != null) {
                    Sum.LOGGER.warn("[worlds] left ForgeEssentials' world {} alone: {}.", world.name, problem);
                    continue;
                }
                world.spawn = spawn(new File(folder, "level.dat"));
                worlds.add(world);
                added.add(world.name);
            } catch (IOException | RuntimeException e) {
                Sum.LOGGER.warn("[worlds] skipping {}, which can't be read: {}", file.getName(), e.toString());
            }
        }
        return added;
    }

    static SumWorld fromForgeEssentials(JsonObject from) {
        String name = from.get("name").getAsString();
        SumWorld world = new SumWorld(name, from.get("dimensionId").getAsInt(), FE_FOLDER + "/" + name,
            from.get("worldType").getAsString().toLowerCase(java.util.Locale.ROOT), from.get("seed").getAsLong(),
            from.has("generatorOptions") ? from.get("generatorOptions").getAsString() : "");
        world.structures = !from.has("mapFeaturesEnabled") || from.get("mapFeaturesEnabled").getAsBoolean();
        return world;
    }

    /** ForgeEssentials gave each world a level.dat of its own, with the spawn point in it. */
    @Nullable
    private static int[] spawn(File level) {
        if (!level.isFile()) return null;
        try (InputStream in = new FileInputStream(level)) {
            NBTTagCompound data = CompressedStreamTools.readCompressed(in).getCompoundTag("Data");
            // The height is zero when it was never set; visitors then get the ground there.
            return data.hasKey("SpawnY") ? new int[] {data.getInteger("SpawnX"), data.getInteger("SpawnY"), data.getInteger("SpawnZ")}
                : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
