package com.micatechnologies.minecraft.sum.huds;

/**
 * Pure text/number formatting helpers extracted from the individual HUD {@code getText} methods.
 * The HUD classes themselves extend OneConfig's {@code Hud} (a {@code compileOnly} dependency
 * absent at test runtime), so the formatting math is homed here — in a class with no OneConfig
 * or Minecraft dependencies — where it can be unit-tested. Each HUD computes its live inputs
 * (from {@code Minecraft.getMinecraft()} etc.) and delegates the final string formatting here.
 *
 * <p>Only SUM's own HUDs use it; the general-purpose HUDs (and their formatters) are LDIC's.</p>
 */
public final class HudFormat {

    private HudFormat() {}

    /**
     * Distance to the nearest edge of a square, origin-centered border of the given radius:
     * {@code radius - max(|x|, |z|)}, rounded. Positive inside, negative outside.
     */
    public static long borderDistance(double radius, double x, double z) {
        return Math.round(radius - Math.max(Math.abs(x), Math.abs(z)));
    }

    /** Loyalty progress: accrued minutes, plus the next milestone's minutes when there is one. */
    public static String loyalty(int loyaltyTicks, int nextMilestoneTicks) {
        int curMin = loyaltyTicks / (20 * 60);
        if (nextMilestoneTicks < 0) {
            return curMin + "m";
        }
        int nextMin = nextMilestoneTicks / (20 * 60);
        return curMin + "m / " + nextMin + "m";
    }

    /** Plot label: name, optionally suffixed with " (owner)". Assumes a non-empty plot name. */
    public static String plotInfo(String plotName, String plotOwner, boolean showOwner) {
        if (!showOwner || plotOwner.isEmpty()) {
            return plotName;
        }
        return plotName + " (" + plotOwner + ")";
    }
}
