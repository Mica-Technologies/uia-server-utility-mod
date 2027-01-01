package com.micatechnologies.minecraft.sum.worlds;

import javax.annotation.Nullable;
import net.minecraft.world.WorldType;

/** An extra world, as it is kept in {@code sum/worlds.json}. */
final class SumWorld {

    /** Flat, with nothing in it. */
    private static final String VOID_OPTIONS = "3;minecraft:air;127;";

    String name = "";
    int dimension;
    /** Where its files are, inside the save folder. */
    String folder = "";
    /** One of the game's world types, such as default or flat. */
    String type = "default";
    long seed;
    String options = "";
    boolean structures = true;
    /** Where visitors arrive: x, y and z, or null for the ground at the overworld's spawn point. */
    @Nullable
    int[] spawn;

    SumWorld() {}

    SumWorld(String name, int dimension, String folder, String type, long seed, String options) {
        this.name = name;
        this.dimension = dimension;
        this.folder = folder;
        boolean isVoid = "void".equalsIgnoreCase(type);
        this.type = isVoid ? "flat" : type;
        this.seed = seed;
        this.options = isVoid ? VOID_OPTIONS : options;
    }

    WorldType worldType() {
        WorldType found = WorldType.byName(type);
        if (found == null) {
            for (WorldType one : WorldType.WORLD_TYPES) {
                if (one != null && one.getName().equalsIgnoreCase(type)) return one;
            }
        }
        return found == null ? WorldType.DEFAULT : found;
    }

    /** What is wrong with it, or null. A bad folder could reach files that are none of its business. */
    @Nullable
    String problem() {
        if (name == null || name.isEmpty()) return "it has no name";
        if (dimension >= -1 && dimension <= 1) return "dimension " + dimension + " is the game's own";
        if (folder == null || !isSafeFolder(folder)) return "its folder is not inside the save folder";
        if (type == null || options == null) return "its type is missing";
        if (spawn != null && spawn.length != 3) return "its spawn point is not three numbers";
        return null;
    }

    /** At least one folder down, so never the save folder itself, and no way back up. */
    static boolean isSafeFolder(String folder) {
        String[] parts = folder.split("/", -1);
        if (parts.length < 2) return false;
        for (String part : parts) {
            if (!part.matches("[A-Za-z0-9_][A-Za-z0-9_ .\\-]*") || part.endsWith(".") || part.endsWith(" ")) return false;
        }
        return true;
    }
}
