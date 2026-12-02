package com.micatechnologies.minecraft.sum.huds.ldic;

import com.micatechnologies.minecraft.sum.Sum;
import net.minecraftforge.fml.common.Loader;

/**
 * SUM's optional LDIC integration for its HUDs: moving clear of HUD areas other mods reserve
 * (LDIC places SUM's HUDs together with its own), and LDIC's menu-theme HUD colours with a
 * listener for theme changes. Needs LDIC with API version 3 (2026.12.02+1) or newer; without it
 * every method here is a no-op and SUM's HUDs behave as they always did.
 *
 * <p>Names no LDIC type, so it loads without LDIC. Everything LDIC-facing is in
 * {@link LdicHudBridge}, which is only touched after {@link Loader#isModLoaded} said yes. A
 * failure inside LDIC turns the integration off for the session (logged once) rather than
 * breaking SUM's HUDs. Client thread only.</p>
 */
public final class LdicCompat {

    /** Whether LDIC is installed at all (any version). */
    public static final boolean LOADED = Loader.isModLoaded("ldic");

    /** LDIC's API version, 0 without LDIC (or when it could not be read). */
    public static final int API_VERSION = readApiVersion();

    private static boolean enabled = API_VERSION >= 3;

    private LdicCompat() {
    }

    private static int readApiVersion() {
        if (!LOADED) {
            return 0;
        }
        try {
            return LdicHudBridge.apiVersion();
        } catch (RuntimeException | LinkageError e) {
            Sum.LOGGER.warn("SUM: could not read LDIC's API version; LDIC's HUD integration is off", e);
            return 0;
        }
    }

    /** Whether LDIC's API version 3 HUD features are available (and have not failed). */
    public static boolean available() {
        return enabled;
    }

    /**
     * This frame's offset {dx, dy} for SUM's HUD {@code id} (a constant {@code sum:name}) at its
     * saved box; null when there is nothing to do (no LDIC 3+). Call once per frame the HUD
     * draws, never on OneConfig's Edit HUD screen.
     */
    public static float[] place(String id, float x, float y, float width, float height) {
        if (!enabled) {
            return null;
        }
        try {
            return LdicHudBridge.place(id, x, y, width, height);
        } catch (RuntimeException | LinkageError e) {
            fail("place HUDs", e);
            return null;
        }
    }

    /** LDIC's menu-theme HUD colours as ARGB {background, text, accent}; null without LDIC 3+. */
    public static int[] themeColours() {
        if (!enabled) {
            return null;
        }
        try {
            return LdicHudBridge.themeColours();
        } catch (RuntimeException | LinkageError e) {
            fail("read the theme colours", e);
            return null;
        }
    }

    /** Runs {@code listener} after each LDIC menu theme load; does nothing without LDIC 3+. */
    public static void addThemeListener(Runnable listener) {
        if (!enabled) {
            return;
        }
        try {
            LdicHudBridge.addThemeListener(listener);
        } catch (RuntimeException | LinkageError e) {
            fail("listen for theme changes", e);
        }
    }

    private static void fail(String what, Throwable e) {
        if (enabled) {
            enabled = false;
            Sum.LOGGER.error("SUM: could not {} through LDIC; LDIC's HUD integration is off for this session", what, e);
        }
    }
}
