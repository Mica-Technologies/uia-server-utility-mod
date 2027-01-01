package com.micatechnologies.minecraft.sum.nbtedit;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.zip.GZIPInputStream;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagShort;
import net.minecraft.nbt.NBTTagString;

/** Saved data as text a person can edit, and as bytes for a packet. */
final class NbtText {

    private static final long LARGEST = 2 * 1024 * 1024;

    private NbtText() {}

    /** Text as it stands, without quotes; everything else the way commands write it, such as 5b or {a:1}. */
    static String write(NBTBase tag) {
        return tag instanceof NBTTagString ? ((NBTTagString) tag).getString() : tag.toString();
    }

    /**
     * Reads what was typed. In place of {@code old} it stays the same kind: text stays text, even if
     * it looks like a number, and a plain number becomes a byte where there was a byte.
     */
    static NBTBase read(String text, @Nullable NBTBase old) throws NBTException {
        if (old instanceof NBTTagString) return new NBTTagString(text);
        NBTBase tag = JsonToNBT.getTagFromJson("{v:" + text + "}").getTag("v");
        if (tag == null) throw new NBTException("nothing typed", text, 0);
        if (!(old instanceof NBTPrimitive)) return tag;
        if (!(tag instanceof NBTPrimitive)) throw new NBTException("not a number", text, 0);
        NBTPrimitive number = (NBTPrimitive) tag;
        // A letter at the end says which kind is meant.
        if (Character.isLetter(text.trim().charAt(text.trim().length() - 1))) return tag;
        switch (old.getId()) {
            case 1: return new NBTTagByte(number.getByte());
            case 2: return new NBTTagShort(number.getShort());
            case 4: return new NBTTagLong(number.getLong());
            case 5: return new NBTTagFloat(number.getFloat());
            case 6: return new NBTTagDouble(number.getDouble());
            default: return tag;
        }
    }

    static byte[] pack(NBTTagCompound tag) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            CompressedStreamTools.writeCompressed(tag, out);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return out.toByteArray();
    }

    /** Refuses data that unpacks to far more than anything worth editing. */
    static NBTTagCompound unpack(byte[] bytes) throws IOException {
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(bytes)))) {
            return CompressedStreamTools.read(in, new NBTSizeTracker(LARGEST * 8));
        } catch (RuntimeException e) {
            throw new IOException(e);
        }
    }
}
