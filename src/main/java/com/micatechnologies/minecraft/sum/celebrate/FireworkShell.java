package com.micatechnologies.minecraft.sum.celebrate;

import io.netty.buffer.ByteBuf;
import java.util.Random;

/**
 * One firework, from leaving the ground to burning out. The server decides what it is; clients
 * draw it. It is never an entity, so a big show costs the server almost nothing.
 */
final class FireworkShell {

    /** How the burst looks. */
    enum Shape { PEONY, CHRYSANTHEMUM, WILLOW, RING, DOUBLE, STAR, HEART, CRACKLE }

    private static final Shape[] SHAPES = Shape.values();

    /** What a launcher fires. */
    enum Size {
        SMALL(12, 18, 6), LARGE(48, 34, 20), HUGE(70, 42, 32);

        /** Blocks climbed before bursting. */
        final int height;
        final int liftTicks;
        /** Radius of the burst in blocks. */
        final int radius;

        Size(int height, int liftTicks, int radius) {
            this.height = height;
            this.liftTicks = liftTicks;
            this.radius = radius;
        }
    }

    final double x;
    final double y;
    final double z;
    final Size size;
    final Shape shape;
    final int color;
    final int secondColor;
    /** Makes every client draw the same burst. */
    final long seed;

    FireworkShell(double x, double y, double z, Size size, Shape shape, int color, int secondColor, long seed) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.size = size;
        this.shape = shape;
        this.color = color;
        this.secondColor = secondColor;
        this.seed = seed;
    }

    /** A random shell in colours taken from {@code palette}. */
    static FireworkShell random(double x, double y, double z, Size size, int[] palette, Random random) {
        return new FireworkShell(x, y, z, size, SHAPES[random.nextInt(SHAPES.length)],
            palette[random.nextInt(palette.length)], palette[random.nextInt(palette.length)], random.nextLong());
    }

    void writeTo(ByteBuf buf) {
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeByte(size.ordinal());
        buf.writeByte(shape.ordinal());
        buf.writeInt(color);
        buf.writeInt(secondColor);
        buf.writeLong(seed);
    }

    static FireworkShell readFrom(ByteBuf buf) {
        return new FireworkShell(buf.readDouble(), buf.readDouble(), buf.readDouble(),
            Size.values()[Math.floorMod(buf.readByte(), Size.values().length)],
            SHAPES[Math.floorMod(buf.readByte(), SHAPES.length)], buf.readInt(), buf.readInt(), buf.readLong());
    }
}
