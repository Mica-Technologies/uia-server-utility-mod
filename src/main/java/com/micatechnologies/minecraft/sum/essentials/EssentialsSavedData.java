package com.micatechnologies.minecraft.sum.essentials;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

/**
 * Everything the everyday commands remember: spawn, warps, kits, and each player's homes, way back,
 * kit cooldowns and mail. One file for the whole server. Callers that change a map or list taken
 * from here must call {@link #markDirty()}.
 */
public class EssentialsSavedData extends WorldSavedData {

    private static final String NAME = "sum_essentials";

    static final class Mail {
        final String sender;
        final String text;
        final long sentAt;

        Mail(String sender, String text, long sentAt) {
            this.sender = sender;
            this.text = text;
            this.sentAt = sentAt;
        }
    }

    static final class PlayerRecord {
        final Map<String, Spot> homes = new TreeMap<>();
        /** Kit name to the time in milliseconds it can next be taken. */
        final Map<String, Long> kitReadyAt = new HashMap<>();
        final List<Mail> mail = new ArrayList<>();
        /** Where /back goes, or null. */
        @Nullable
        Spot back;
    }

    /** Set by /setspawn. Null means the world's own spawn point. */
    @Nullable
    private Spot spawn;
    final Map<String, Spot> warps = new TreeMap<>();
    final Map<String, Kit> kits = new TreeMap<>();
    private final Map<UUID, PlayerRecord> players = new HashMap<>();
    /** True once ForgeEssentials data has been looked for and brought over. */
    private boolean imported;

    public EssentialsSavedData() { super(NAME); }
    public EssentialsSavedData(String name) { super(name); }

    public static EssentialsSavedData get(MinecraftServer server) {
        MapStorage storage = server.getWorld(0).getMapStorage();
        if (storage == null) return new EssentialsSavedData();
        EssentialsSavedData data = (EssentialsSavedData) storage.getOrLoadData(EssentialsSavedData.class, NAME);
        if (data == null) {
            data = new EssentialsSavedData();
            storage.setData(NAME, data);
        }
        return data;
    }

    PlayerRecord player(UUID id) {
        return players.computeIfAbsent(id, k -> new PlayerRecord());
    }

    @Nullable
    Spot getSpawn() { return spawn; }

    void setSpawn(@Nullable Spot spot) {
        spawn = spot;
        markDirty();
    }

    boolean isImported() { return imported; }

    void setImported() {
        imported = true;
        markDirty();
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        imported = nbt.getBoolean("ForgeEssentialsImported");
        spawn = nbt.hasKey("Spawn") ? Spot.fromNbt(nbt.getCompoundTag("Spawn")) : null;
        warps.clear();
        readSpots(nbt.getCompoundTag("Warps"), warps);
        kits.clear();
        NBTTagCompound kitTags = nbt.getCompoundTag("Kits");
        for (String name : kitTags.getKeySet()) {
            kits.put(name, Kit.fromNbt(kitTags.getCompoundTag(name)));
        }
        players.clear();
        NBTTagList list = nbt.getTagList("Players", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            PlayerRecord record = new PlayerRecord();
            readSpots(tag.getCompoundTag("Homes"), record.homes);
            if (tag.hasKey("Back")) record.back = Spot.fromNbt(tag.getCompoundTag("Back"));
            NBTTagCompound ready = tag.getCompoundTag("KitReadyAt");
            for (String name : ready.getKeySet()) {
                record.kitReadyAt.put(name, ready.getLong(name));
            }
            NBTTagList mail = tag.getTagList("Mail", Constants.NBT.TAG_COMPOUND);
            for (int j = 0; j < mail.tagCount(); j++) {
                NBTTagCompound m = mail.getCompoundTagAt(j);
                record.mail.add(new Mail(m.getString("From"), m.getString("Text"), m.getLong("At")));
            }
            players.put(tag.getUniqueId("Id"), record);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setBoolean("ForgeEssentialsImported", imported);
        if (spawn != null) nbt.setTag("Spawn", spawn.toNbt());
        nbt.setTag("Warps", writeSpots(warps));
        NBTTagCompound kitTags = new NBTTagCompound();
        kits.forEach((name, kit) -> kitTags.setTag(name, kit.toNbt()));
        nbt.setTag("Kits", kitTags);
        NBTTagList list = new NBTTagList();
        players.forEach((id, record) -> {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setUniqueId("Id", id);
            tag.setTag("Homes", writeSpots(record.homes));
            if (record.back != null) tag.setTag("Back", record.back.toNbt());
            NBTTagCompound ready = new NBTTagCompound();
            record.kitReadyAt.forEach(ready::setLong);
            tag.setTag("KitReadyAt", ready);
            NBTTagList mail = new NBTTagList();
            for (Mail m : record.mail) {
                NBTTagCompound mailTag = new NBTTagCompound();
                mailTag.setString("From", m.sender);
                mailTag.setString("Text", m.text);
                mailTag.setLong("At", m.sentAt);
                mail.appendTag(mailTag);
            }
            tag.setTag("Mail", mail);
            list.appendTag(tag);
        });
        nbt.setTag("Players", list);
        return nbt;
    }

    private static void readSpots(NBTTagCompound from, Map<String, Spot> into) {
        for (String name : from.getKeySet()) {
            into.put(name, Spot.fromNbt(from.getCompoundTag(name)));
        }
    }

    private static NBTTagCompound writeSpots(Map<String, Spot> spots) {
        NBTTagCompound tag = new NBTTagCompound();
        spots.forEach((name, spot) -> tag.setTag(name, spot.toNbt()));
        return tag;
    }
}
