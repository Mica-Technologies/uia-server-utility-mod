package com.micatechnologies.minecraft.sum.huds.ldic;

import com.micatechnologies.minecraft.ldic.api.HudColours;
import com.micatechnologies.minecraft.ldic.api.HudOffset;
import com.micatechnologies.minecraft.ldic.api.LdicApi;

/**
 * The only class in SUM that names an LDIC type, and only LDIC's {@code api} package. Never
 * touch it directly: go through {@link LdicCompat}, which calls it only when LDIC is installed
 * (and, for everything but {@link #apiVersion}, only when its API is version 3 or newer). What it
 * hands back is plain ints, floats and arrays, so no caller names an LDIC type either.
 */
final class LdicHudBridge {

    private LdicHudBridge() {
    }

    /** The installed LDIC's API version (a field LDIC sets at run time, not a compile-time copy). */
    static int apiVersion() {
        return LdicApi.API_VERSION;
    }

    /** This frame's {dx, dy} for the HUD {@code id} with the given saved box. */
    static float[] place(String id, float x, float y, float width, float height) {
        HudOffset o = LdicApi.hud().place(id, x, y, width, height);
        return new float[] {o.x(), o.y()};
    }

    /** ARGB {background, text, accent} of LDIC's menu theme. */
    static int[] themeColours() {
        HudColours c = LdicApi.hud().themeColours();
        return new int[] {c.background(), c.text(), c.accent()};
    }

    static void addThemeListener(Runnable listener) {
        LdicApi.hud().addThemeListener(listener);
    }
}
