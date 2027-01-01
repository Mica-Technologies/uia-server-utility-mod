package com.micatechnologies.minecraft.sum.nbtedit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagString;
import org.junit.jupiter.api.Test;

class NbtTextTest {

    @Test
    void aValueStaysTheKindItWas() throws NBTException {
        assertEquals(new NBTTagByte((byte) 5), NbtText.read("5", new NBTTagByte((byte) 1)));
        assertEquals(new NBTTagDouble(2), NbtText.read("2", new NBTTagDouble(1)));
        assertEquals(new NBTTagString("12, {x"), NbtText.read("12, {x", new NBTTagString("a")));
        assertEquals(new NBTTagByte((byte) 5), NbtText.read("5b", new NBTTagInt(1)));
        assertEquals(new NBTTagInt(7), NbtText.read("7", null));
        assertEquals(3, ((NBTTagCompound) NbtText.read("{a:{b:3}}", null)).getCompoundTag("a").getInteger("b"));
        for (String wrong : new String[] {"", "{a:", "}", "[1,"}) {
            assertThrows(NBTException.class, () -> NbtText.read(wrong, null), wrong);
        }
        assertThrows(NBTException.class, () -> NbtText.read("many", new NBTTagInt(1)));
        assertEquals("say \"hi\"", NbtText.write(new NBTTagString("say \"hi\"")));
    }

    @Test
    void packsAndUnpacks() throws IOException {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Name", "x");
        tag.setIntArray("Numbers", new int[] {1, 2, 3});
        assertEquals(tag, NbtText.unpack(NbtText.pack(tag)));
        assertThrows(IOException.class, () -> NbtText.unpack(new byte[] {1, 2, 3}));
        // Small on the wire, far too big in memory.
        NBTTagCompound bomb = new NBTTagCompound();
        bomb.setByteArray("zeros", new byte[20_000_000]);
        byte[] packed = NbtText.pack(bomb);
        assertEquals(true, packed.length < NbtEdit.MAX_BYTES);
        assertThrows(IOException.class, () -> NbtText.unpack(packed));
    }
}
