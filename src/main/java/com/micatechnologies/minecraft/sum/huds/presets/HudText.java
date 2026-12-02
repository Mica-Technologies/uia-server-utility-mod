package com.micatechnologies.minecraft.sum.huds.presets;

/**
 * Text widths in the vanilla font at scale 1, for laying out HUDs side by side without a
 * Minecraft font renderer (so layouts are planned the same way in LDIC and SUM, and in tests).
 *
 * <p>The table was measured from 1.12.2's {@code textures/font/ascii.png} the way
 * {@code FontRenderer} (and LDIC's {@code BitmapFont}) measure it: the glyph's last opaque column
 * plus one pixel of spacing, 4 for a space. A resource pack with its own font can differ, which
 * the gap between cells ({@link LayoutPlanner#GAP}) absorbs for small differences.</p>
 */
public final class HudText {

    private HudText() {
    }

    /** Advance of characters 32 (space) to 126 ({@code ~}). */
    private static final int[] ASCII = {
        4, 2, 5, 6, 6, 6, 6, 3, 5, 5, 5, 6, 2, 6, 2, 6,
        6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 2, 2, 5, 6, 5, 6,
        7, 6, 6, 6, 6, 6, 6, 6, 6, 4, 6, 6, 6, 6, 6, 6,
        6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 4, 6, 4, 6, 6,
        3, 6, 6, 6, 6, 6, 5, 6, 6, 2, 6, 5, 3, 6, 6, 6,
        6, 6, 6, 6, 4, 6, 6, 6, 6, 6, 6, 5, 2, 5, 7
    };

    /** Width assumed for a character outside printable ASCII (the unicode pages are drawn up to 8 wide). */
    static final int OTHER = 8;

    /** Width of {@code text} in unscaled GUI pixels. */
    public static float width(String text) {
        int w = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            w += c >= 32 && c <= 126 ? ASCII[c - 32] : OTHER;
        }
        return w;
    }
}
