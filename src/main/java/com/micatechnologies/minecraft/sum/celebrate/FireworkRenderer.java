package com.micatechnologies.minecraft.sum.celebrate;

import com.micatechnologies.minecraft.sum.celebrate.FireworkShell.Size;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.particle.ParticleSimpleAnimated;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Draws {@link FireworkShell}s. Sparks go straight to the particle manager: vanilla's own route
 * drops any particle more than 32 blocks away, and these are meant to be seen across a city.
 */
@SideOnly(Side.CLIENT)
public class FireworkRenderer {

    /** Vanilla's firework spark, eight frames that fade as they age. */
    private static final int SPARK_TEXTURE = 160;
    private static final int SPARK_FRAMES = 8;
    /** Share of its speed a burst spark keeps each tick. */
    private static final double DRAG = 0.93;
    /** Shells in the air at once. More than this is a slideshow rather than a firework show. */
    private static final int MAX_SHELLS = 80;
    private static final int GOLD = 0xFFC870;

    private static final List<Flight> FLIGHTS = new ArrayList<>();
    private static WorldClient flightWorld;

    private static final class Flight {
        final FireworkShell shell;
        final Random random;
        final double driftX;
        final double driftZ;
        int age;

        Flight(FireworkShell shell) {
            this.shell = shell;
            this.random = new Random(shell.seed);
            double lean = shell.size.height * 0.08;
            this.driftX = (random.nextDouble() - 0.5) * 2 * lean;
            this.driftZ = (random.nextDouble() - 0.5) * 2 * lean;
        }

        /** Where the shell is at {@code progress} from 0 to 1: fast off the ground, slowing to a stop. */
        Vec3d at(double progress) {
            double rise = 1 - (1 - progress) * (1 - progress);
            return new Vec3d(shell.x + driftX * progress, shell.y + shell.size.height * rise,
                shell.z + driftZ * progress);
        }
    }

    static void launch(List<FireworkShell> shells) {
        WorldClient world = Minecraft.getMinecraft().world;
        if (world == null) return;
        if (world != flightWorld) {
            FLIGHTS.clear();
            flightWorld = world;
        }
        for (FireworkShell shell : shells) {
            if (FLIGHTS.size() >= MAX_SHELLS) return;
            FLIGHTS.add(new Flight(shell));
            sound(world, shell.x, shell.y, shell.z, SoundEvents.ENTITY_FIREWORK_LAUNCH,
                shell.size == Size.SMALL ? 1.0F : 5.0F, shell.size == Size.SMALL ? 1.2F : 0.8F);
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || FLIGHTS.isEmpty()) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world != flightWorld) {
            FLIGHTS.clear();
            flightWorld = null;
            return;
        }
        if (mc.isGamePaused()) return;
        for (Iterator<Flight> it = FLIGHTS.iterator(); it.hasNext(); ) {
            Flight flight = it.next();
            if (++flight.age >= flight.shell.size.liftTicks) {
                burst(mc.world, flight);
                it.remove();
            } else {
                trail(mc.world, flight);
            }
        }
    }

    private static void trail(WorldClient world, Flight flight) {
        Size size = flight.shell.size;
        float scale = size == Size.SMALL ? 1.2F : 5.0F;
        int steps = size == Size.SMALL ? 1 : 4;
        for (int i = 0; i < steps; i++) {
            Vec3d at = flight.at((flight.age - i / (double) steps) / size.liftTicks);
            add(new Spark(world, at, new Vec3d((flight.random.nextDouble() - 0.5) * 0.05, -0.05,
                (flight.random.nextDouble() - 0.5) * 0.05), GOLD, scale, 10 + flight.random.nextInt(8), 0.01));
        }
    }

    private static void burst(WorldClient world, Flight flight) {
        FireworkShell shell = flight.shell;
        Random random = flight.random;
        Vec3d at = flight.at(1);
        boolean small = shell.size == Size.SMALL;
        // Generous, because a large shell is mostly watched from fifty blocks away or more.
        float scale = small ? 2.0F : shell.size == Size.LARGE ? 9.0F : 12.0F;
        // The speed that carries a spark as far as the burst's radius before drag stops it.
        double speed = shell.size.radius * (1 - DRAG);
        int count = scaled(small ? 70 : shell.size == Size.LARGE ? 340 : 460);

        add(new Spark(world, at, Vec3d.ZERO, 0xFFFFFF, scale * 5, 5, 0));
        switch (shell.shape) {
            case CHRYSANTHEMUM:
                sphere(world, random, at, shell.color, shell.secondColor, count / 2, speed, scale, 46, 0.012, true, false);
                break;
            case WILLOW:
                sphere(world, random, at, GOLD, GOLD, count / 2, speed * 0.85, scale, 80, 0.022, true, false);
                break;
            case RING:
                sphere(world, random, at, shell.secondColor, shell.secondColor, count / 3, speed * 0.4, scale, 44, 0.012,
                    false, false);
                outline(world, random, at, shell.color, count / 2, speed, scale, FireworkRenderer::circle);
                break;
            case STAR:
                outline(world, random, at, shell.color, count / 2, speed, scale, FireworkRenderer::star);
                break;
            case HEART:
                outline(world, random, at, shell.color, count / 2, speed, scale, FireworkRenderer::heart);
                break;
            case DOUBLE:
                sphere(world, random, at, shell.color, shell.color, count * 2 / 3, speed, scale, 50, 0.012, false, false);
                sphere(world, random, at, shell.secondColor, shell.secondColor, count / 3, speed * 0.5, scale, 50, 0.012,
                    false, false);
                break;
            case CRACKLE:
                sphere(world, random, at, shell.color, 0xFFFFFF, count, speed * 0.9, scale, 56, 0.012, false, true);
                sound(world, at.x, at.y, at.z, SoundEvents.ENTITY_FIREWORK_TWINKLE, small ? 2.0F : 14.0F, 1.0F);
                break;
            case PEONY:
            default:
                sphere(world, random, at, shell.color, shell.secondColor, count, speed, scale, 50, 0.012, false, false);
                break;
        }
        sound(world, at.x, at.y, at.z,
            small ? SoundEvents.ENTITY_FIREWORK_BLAST : SoundEvents.ENTITY_FIREWORK_LARGE_BLAST,
            small ? 2.0F : 16.0F, (small ? 1.1F : 0.7F) + random.nextFloat() * 0.15F);
    }

    /** Honours the player's Particles video setting. */
    private static int scaled(int count) {
        int setting = Minecraft.getMinecraft().gameSettings.particleSetting;
        return setting == 0 ? count : setting == 1 ? count / 2 : count / 4;
    }

    private static void sphere(World world, Random random, Vec3d at, int color, int fade, int count, double speed,
                               float scale, int life, double gravity, boolean trail, boolean twinkle) {
        // Evenly spaced points on a sphere (a golden spiral), so the burst is round and not blotchy.
        double turn = Math.PI * (3 - Math.sqrt(5));
        double offset = random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < count; i++) {
            double y = 1 - 2 * (i + 0.5) / count;
            double r = Math.sqrt(1 - y * y);
            double angle = i * turn + offset;
            double v = speed * (0.92 + random.nextDouble() * 0.12);
            Spark spark = new Spark(world, at, new Vec3d(Math.cos(angle) * r * v, y * v, Math.sin(angle) * r * v),
                color, scale, life + random.nextInt(12), gravity);
            spark.trail = trail;
            spark.twinkle = twinkle;
            if (fade != color) spark.setColorFade(fade);
            add(spark);
        }
    }

    private interface Outline {
        /** The point {@code t} of the way round, as x and y within about -1 to 1. */
        double[] at(double t);
    }

    /** A flat figure, turned to face a random compass direction. */
    private static void outline(World world, Random random, Vec3d at, int color, int count, double speed,
                                float scale, Outline outline) {
        double facing = random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < count; i++) {
            double[] p = outline.at(i / (double) count);
            add(new Spark(world, at, new Vec3d(p[0] * Math.cos(facing) * speed, p[1] * speed,
                p[0] * Math.sin(facing) * speed), color, scale, 50 + random.nextInt(8), 0.010));
        }
    }

    private static double[] circle(double t) {
        return new double[] {Math.cos(t * Math.PI * 2), Math.sin(t * Math.PI * 2) * 0.9};
    }

    private static double[] star(double t) {
        double corner = t * 10;
        int i = (int) corner;
        double part = corner - i;
        double[] a = starCorner(i);
        double[] b = starCorner(i + 1);
        return new double[] {a[0] + (b[0] - a[0]) * part, a[1] + (b[1] - a[1]) * part};
    }

    private static double[] starCorner(int i) {
        double r = i % 2 == 0 ? 1.0 : 0.4;
        double angle = Math.PI / 2 + i * Math.PI / 5;
        return new double[] {Math.cos(angle) * r, Math.sin(angle) * r};
    }

    private static double[] heart(double t) {
        double a = t * Math.PI * 2;
        double x = 16 * Math.pow(Math.sin(a), 3);
        double y = 13 * Math.cos(a) - 5 * Math.cos(2 * a) - 2 * Math.cos(3 * a) - Math.cos(4 * a);
        return new double[] {x / 17, y / 17};
    }

    private static void sound(World world, double x, double y, double z, SoundEvent sound, float volume, float pitch) {
        world.playSound(x, y, z, sound, SoundCategory.AMBIENT, volume, pitch, true);
    }

    private static void add(Spark spark) {
        Minecraft.getMinecraft().effectRenderer.addEffect(spark);
    }

    /** One point of light. */
    private static final class Spark extends ParticleSimpleAnimated {
        boolean trail;
        boolean twinkle;

        Spark(World world, Vec3d at, Vec3d motion, int color, float scale, int life, double gravity) {
            super(world, at.x, at.y, at.z, SPARK_TEXTURE, SPARK_FRAMES, (float) -gravity);
            motionX = motion.x;
            motionY = motion.y;
            motionZ = motion.z;
            particleScale = scale;
            particleMaxAge = life;
            canCollide = false;
            setBaseAirFriction((float) DRAG);
            setColor(color);
        }

        @Override
        public void onUpdate() {
            super.onUpdate();
            if (trail && particleAge % 4 == 0 && particleAge < particleMaxAge * 3 / 4) {
                Spark ember = new Spark(world, new Vec3d(posX, posY, posZ), Vec3d.ZERO, 0, particleScale * 0.6F, 16, 0.006);
                ember.setRBGColorF(particleRed, particleGreen, particleBlue);
                add(ember);
            }
            if (twinkle && particleAge > particleMaxAge / 2) {
                setAlphaF(rand.nextInt(3) == 0 ? 1.0F : 0.1F);
            }
        }
    }
}
