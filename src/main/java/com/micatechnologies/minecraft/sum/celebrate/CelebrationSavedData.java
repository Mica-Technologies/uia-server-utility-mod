package com.micatechnologies.minecraft.sum.celebrate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

/**
 * Where every Celebration Firework is, and who has already had their show for which holiday.
 *
 * <p>Launchers are listed here, rather than found by looking for blocks, so that a holiday show
 * can use one whose chunk is not loaded but which is still in sight of someone.
 */
public class CelebrationSavedData extends WorldSavedData {

    private static final String NAME = "sum_celebrations";

    /** A Celebration Firework block. */
    static final class Launcher {
        final int dimension;
        final BlockPos pos;
        /** Whether it fires by itself on holidays. */
        boolean holidays = true;

        Launcher(int dimension, BlockPos pos) {
            this.dimension = dimension;
            this.pos = pos.toImmutable();
        }
    }

    private final Map<String, Launcher> launchers = new LinkedHashMap<>();
    /** Player to "holiday:year". */
    private final Map<UUID, Set<String>> shown = new HashMap<>();

    public CelebrationSavedData() { super(NAME); }
    public CelebrationSavedData(String name) { super(name); }

    public static CelebrationSavedData get(World world) {
        MapStorage storage = world.getMapStorage();
        if (storage == null) return new CelebrationSavedData();
        CelebrationSavedData data = (CelebrationSavedData) storage.getOrLoadData(CelebrationSavedData.class, NAME);
        if (data == null) {
            data = new CelebrationSavedData();
            storage.setData(NAME, data);
        }
        return data;
    }

    private static String key(int dimension, BlockPos pos) {
        return dimension + ":" + pos.toLong();
    }

    /** Adds the launcher if it is not already listed. */
    Launcher add(int dimension, BlockPos pos) {
        return launchers.computeIfAbsent(key(dimension, pos), k -> {
            markDirty();
            return new Launcher(dimension, pos);
        });
    }

    void remove(int dimension, BlockPos pos) {
        if (launchers.remove(key(dimension, pos)) != null) markDirty();
    }

    @Nullable
    Launcher find(int dimension, BlockPos pos) {
        return launchers.get(key(dimension, pos));
    }

    /** A copy, so callers may remove launchers while going through it. */
    List<Launcher> all() {
        return new ArrayList<>(launchers.values());
    }

    void setHolidays(Launcher launcher, boolean on) {
        launcher.holidays = on;
        markDirty();
    }

    boolean hasSeen(UUID player, String holidayId, int year) {
        Set<String> seen = shown.get(player);
        return seen != null && seen.contains(holidayId + ":" + year);
    }

    void markSeen(UUID player, String holidayId, int year) {
        Set<String> seen = shown.computeIfAbsent(player, k -> new HashSet<>());
        // Earlier years can never come round again.
        seen.removeIf(entry -> !entry.endsWith(":" + year));
        seen.add(holidayId + ":" + year);
        markDirty();
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        launchers.clear();
        shown.clear();
        NBTTagList list = nbt.getTagList("Launchers", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            Launcher launcher = new Launcher(tag.getInteger("Dim"), BlockPos.fromLong(tag.getLong("Pos")));
            launcher.holidays = tag.getBoolean("Holidays");
            launchers.put(key(launcher.dimension, launcher.pos), launcher);
        }
        NBTTagList players = nbt.getTagList("Shown", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < players.tagCount(); i++) {
            NBTTagCompound tag = players.getCompoundTagAt(i);
            Set<String> seen = new HashSet<>();
            NBTTagList entries = tag.getTagList("Seen", Constants.NBT.TAG_STRING);
            for (int j = 0; j < entries.tagCount(); j++) {
                seen.add(entries.getStringTagAt(j));
            }
            shown.put(tag.getUniqueId("Player"), seen);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        NBTTagList list = new NBTTagList();
        for (Launcher launcher : launchers.values()) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("Dim", launcher.dimension);
            tag.setLong("Pos", launcher.pos.toLong());
            tag.setBoolean("Holidays", launcher.holidays);
            list.appendTag(tag);
        }
        nbt.setTag("Launchers", list);
        NBTTagList players = new NBTTagList();
        for (Map.Entry<UUID, Set<String>> entry : shown.entrySet()) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setUniqueId("Player", entry.getKey());
            NBTTagList seen = new NBTTagList();
            for (String s : entry.getValue()) {
                seen.appendTag(new NBTTagString(s));
            }
            tag.setTag("Seen", seen);
            players.appendTag(tag);
        }
        nbt.setTag("Shown", players);
        return nbt;
    }
}
