package com.micatechnologies.minecraft.sum.celebrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Random;
import java.util.UUID;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

class CelebrationSavedDataTest {

    @Test
    void survivesASave() {
        CelebrationSavedData data = new CelebrationSavedData();
        BlockPos pos = new BlockPos(-120, 70, 4000);
        data.setHolidays(data.add(-1, pos), false);
        data.add(0, pos);
        UUID player = new UUID(1, 2);
        data.markSeen(player, "christmas", 2026);
        data.markSeen(player, "new_years", 2027);

        CelebrationSavedData loaded = new CelebrationSavedData();
        loaded.readFromNBT(data.writeToNBT(new NBTTagCompound()));

        assertEquals(2, loaded.all().size());
        assertFalse(loaded.find(-1, pos).holidays);
        assertTrue(loaded.find(0, pos).holidays);
        assertTrue(loaded.hasSeen(player, "new_years", 2027));
        assertFalse(loaded.hasSeen(player, "new_years", 2028));
        assertFalse(loaded.hasSeen(player, "christmas", 2026), "last year's marks are dropped");
    }

    @Test
    void addingTwiceKeepsTheSettings() {
        CelebrationSavedData data = new CelebrationSavedData();
        data.setHolidays(data.add(0, BlockPos.ORIGIN), false);
        assertFalse(data.add(0, BlockPos.ORIGIN).holidays);
        data.remove(0, BlockPos.ORIGIN);
        assertNull(data.find(0, BlockPos.ORIGIN));
    }

    @Test
    void shellsSurviveTheNetwork() {
        FireworkShell shell = FireworkShell.random(1.5, 64, -3.5, FireworkShell.Size.HUGE, FireworkShows.MIXED, new Random(4));
        ByteBuf buf = Unpooled.buffer();
        shell.writeTo(buf);
        FireworkShell read = FireworkShell.readFrom(buf);
        assertNotNull(read);
        assertEquals(0, buf.readableBytes());
        assertEquals(shell.size, read.size);
        assertEquals(shell.shape, read.shape);
        assertEquals(shell.seed, read.seed);
        assertEquals(shell.z, read.z);
        assertEquals(shell.secondColor, read.secondColor);
    }
}
