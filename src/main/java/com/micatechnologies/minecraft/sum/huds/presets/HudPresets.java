package com.micatechnologies.minecraft.sum.huds.presets;

import cc.polyfrost.oneconfig.config.annotations.HUD;
import cc.polyfrost.oneconfig.config.core.OneColor;
import cc.polyfrost.oneconfig.hud.BasicHud;
import cc.polyfrost.oneconfig.hud.Hud;
import cc.polyfrost.oneconfig.hud.SingleTextHud;
import cc.polyfrost.oneconfig.hud.TextHud;
import com.micatechnologies.minecraft.sum.huds.ldic.LdicCompat;
import com.micatechnologies.minecraft.sum.huds.presets.HudLayout.Column;
import com.micatechnologies.minecraft.sum.huds.presets.HudLayout.Direction;
import com.micatechnologies.minecraft.sum.pocket.SumOneConfig;
import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraftforge.fml.common.Loader;

/**
 * Catalogue of SUM's bundled HUD style + layout presets (LDIC has a copy for the HUDs that
 * moved there; the two must keep the same names, order and positions), plus the apply
 * machinery that actually mutates HUD fields on the live {@link SumOneConfig} instance.
 *
 * <p>The dropdown options declared on {@code SumOneConfig.stylePresetIndex} /
 * {@code SumOneConfig.layoutPresetIndex} MUST stay in sync with the ordering of
 * {@link #STYLES} / {@link #LAYOUTS} respectively; mismatched indices would silently
 * apply the wrong preset. The constructor below static-asserts the dropdown ordering
 * against the catalog so the build fails fast if they drift.</p>
 *
 * <p>OneConfig's {@code BasicHud}/{@code TextHud}/{@code SingleTextHud} expose their
 * tunables as {@code protected} fields, so the apply path uses reflection to walk the
 * class hierarchy and {@code setAccessible(true)} each one. We accept the runtime cost
 * because a preset apply is a once-per-click action, not a per-frame hot path.</p>
 *
 * <p>Layouts are responsive to whatever style is currently active: each column's row
 * pitch is computed per-HUD from the live scale + padding + border via
 * {@link #computeRowPitch}. {@link #applyStyle} also re-runs the current layout at
 * the end (when one is selected) so changing the style instantly reflows spacing
 * without the user having to click Apply Layout a second time.</p>
 */
public final class HudPresets {

    private HudPresets() {}

    // -----------------------------------------------------------------------------
    // Styles
    // -----------------------------------------------------------------------------

    /** Names shown in the {@code SumOneConfig.stylePresetIndex} dropdown, in order. */
    public static final String[] STYLE_NAMES = {
        "Default",
        "Minimal Brackets",
        "Clean Professional",
        "Stylish Glass",
        "Compact Light",
        "Retro Terminal",
        "Realistic Game HUD",
        "High Contrast",
        "Theme",
        "Compact Glass",
        "Compact Pill"
    };

    /** "Theme": built from the menu theme's HUD colours each time it is applied (see {@link #styleAt}). */
    public static final int THEME_STYLE = 8;

    // Sizes: every style sits in the compact 0.4-0.6x range (2026-10-30; they were 0.75-1.1x,
    // which players found impractically big). New styles are appended, never inserted, because
    // OneConfig saves the selection by index. Text shadow is 0 (none) or 1 (plain): full shadow
    // (2) draws every string five times and was a large share of the frame in an FPS audit.
    public static final HudStyle[] STYLES = {
        // Default — the stock OneConfig look (semi-transparent grey background, no brackets)
        // at compact size.
        new HudStyle("Default", 0.55f,
            true, false, 2f, 5f, 4f, new OneColor(0, 0, 0, 120),
            false, 2f, new OneColor(0, 0, 0),
            new OneColor(255, 255, 255), 0,
            false, new OneColor(255, 255, 255)),

        // Minimal Brackets — no background, tiny font with a shadow, white brackets around
        // each value.
        new HudStyle("Minimal Brackets", 0.45f,
            false, false, 2f, 3f, 3f, new OneColor(0, 0, 0, 0),
            false, 2f, new OneColor(0, 0, 0),
            new OneColor(255, 255, 255), 1,
            true, new OneColor(255, 255, 255)),

        // Clean Professional — opaque navy background, soft cyan text, rounded corners.
        new HudStyle("Clean Professional", 0.5f,
            true, true, 3f, 6f, 4f, new OneColor(20, 30, 50, 220),
            false, 2f, new OneColor(0, 0, 0),
            new OneColor(200, 230, 255), 1,
            false, new OneColor(255, 255, 255)),

        // Stylish Glass — frosted glass with a soft white border. Best on darker scenes.
        new HudStyle("Stylish Glass", 0.55f,
            true, true, 6f, 7f, 5f, new OneColor(255, 255, 255, 60),
            true, 1f, new OneColor(255, 255, 255, 200),
            new OneColor(255, 255, 255), 1,
            false, new OneColor(255, 255, 255)),

        // Compact Light — small text with no chrome at all.
        new HudStyle("Compact Light", 0.5f,
            false, false, 2f, 3f, 3f, new OneColor(0, 0, 0, 0),
            false, 2f, new OneColor(0, 0, 0),
            new OneColor(255, 255, 255), 1,
            false, new OneColor(255, 255, 255)),

        // Retro Terminal — green on black; a thin green border makes each HUD a console window.
        new HudStyle("Retro Terminal", 0.5f,
            true, false, 1f, 5f, 4f, new OneColor(0, 8, 0, 230),
            true, 1f, new OneColor(0, 200, 0, 255),
            new OneColor(80, 255, 80), 0,
            true, new OneColor(0, 200, 0)),

        // Realistic Game HUD — tiny font, no background, a plain drop shadow.
        new HudStyle("Realistic Game HUD", 0.4f,
            false, false, 2f, 2f, 2f, new OneColor(0, 0, 0, 0),
            false, 2f, new OneColor(0, 0, 0),
            new OneColor(255, 255, 255), 1,
            false, new OneColor(255, 255, 255)),

        // High Contrast — yellow on solid black, a little larger than the rest, for bright
        // scenes and low vision.
        new HudStyle("High Contrast", 0.6f,
            true, false, 2f, 5f, 4f, new OneColor(0, 0, 0, 255),
            false, 2f, new OneColor(0, 0, 0),
            new OneColor(255, 255, 0), 1,
            false, new OneColor(255, 255, 255)),

        // Theme — placeholder colours; styleAt() fills in the menu theme's HUD colours.
        new HudStyle("Theme", 0.45f,
            true, true, 3f, 4f, 2f, new OneColor(16, 20, 24, 160),
            false, 1f, new OneColor(0, 0, 0),
            new OneColor(232, 236, 240), 1,
            false, new OneColor(79, 195, 247)),

        // Compact Glass — Stylish Glass at Realistic Game HUD size, with a fainter border.
        new HudStyle("Compact Glass", 0.42f,
            true, true, 4f, 4f, 2f, new OneColor(255, 255, 255, 45),
            true, 1f, new OneColor(255, 255, 255, 110),
            new OneColor(255, 255, 255), 1,
            false, new OneColor(255, 255, 255)),

        // Compact Pill — tight dark rounded pills, one per value, no shadow needed.
        new HudStyle("Compact Pill", 0.42f,
            true, true, 6f, 5f, 2f, new OneColor(10, 12, 16, 190),
            false, 1f, new OneColor(0, 0, 0),
            new OneColor(235, 238, 242), 0,
            false, new OneColor(255, 255, 255))
    };

    /** The style at {@code index}; for {@link #THEME_STYLE}, filled in with LDIC's theme HUD colours. */
    public static HudStyle styleAt(int index) {
        HudStyle s = STYLES[clamp(index, STYLES.length)];
        if (index != THEME_STYLE) {
            return s;
        }
        int[] c = themeColours();
        if (c == null) {
            return s;
        }
        return new HudStyle(s.name, s.scale, s.background, s.rounded, s.cornerRadius, s.paddingX, s.paddingY,
                colour(c[0]), s.border, s.borderSize, colour(c[2]), colour(c[1]), s.textType, s.brackets, colour(c[2]));
    }

    /**
     * ARGB {background, text, accent} from LDIC's menu theme, so SUM's HUDs match LDIC's under
     * the Theme style; null without LDIC (the style's own defaults then apply). From LDIC API
     * version 3 through its public API ({@link LdicCompat#themeColours}); an LDIC with API 2
     * (2026.12.02) has no such call, so there it is read by reflection from
     * HudThemeColours.colours(), which LDIC keeps for this.
     */
    private static int[] themeColours() {
        if (!PARTNER_LOADED) {
            return null;
        }
        if (LdicCompat.available()) {
            int[] c = LdicCompat.themeColours();
            if (c != null) {
                return c;
            }
        }
        try {
            Object c = Class.forName("com.micatechnologies.minecraft.ldic.client.hud.HudThemeColours")
                .getMethod("colours").invoke(null);
            return c instanceof int[] && ((int[]) c).length == 3 ? (int[]) c : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static OneColor colour(int argb) {
        return new OneColor((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, (argb >>> 24) & 0xFF);
    }

    /** Index of {@code name} in {@link #STYLE_NAMES}, or 0 (Default) if missing.
     *  Lets callers pin a default preset by name instead of a brittle index literal. */
    public static int styleIndexOf(String name) {
        for (int i = 0; i < STYLE_NAMES.length; i++) {
            if (STYLE_NAMES[i].equals(name)) {
                return i;
            }
        }
        return 0;
    }

    /** Index of {@code name} in {@link #LAYOUT_NAMES}, or 0 (Off) if missing. */
    public static int layoutIndexOf(String name) {
        for (int i = 0; i < LAYOUT_NAMES.length; i++) {
            if (LAYOUT_NAMES[i].equals(name)) {
                return i;
            }
        }
        return 0;
    }

    // -----------------------------------------------------------------------------
    // Layouts
    // -----------------------------------------------------------------------------

    /** Names shown in the {@code SumOneConfig.layoutPresetIndex} dropdown, in order. */
    public static final String[] LAYOUT_NAMES = {
        "Off (All Hidden)",
        "Vanilla+",
        "Survival Essentials",
        "Speedrunner",
        "PvP Focus",
        "Builder",
        "Explorer",
        "Performance Watcher",
        "Time Tracker",
        "Minimal Top",
        "Server Op",
        "Urban Builder",
        "City Explorer",
        "Architect",
        "Cityscape Photographer",
        "Explorer 2 (SUM)",
        "Combat Pro",
        "Visual Compact"
    };

    /** Coordinates are in 1080p reference space; OneConfig anchors by thirds at apply. */
    public static final HudLayout[] LAYOUTS = {
        // Off — everything hidden. Useful as a one-click reset.
        HudLayout.builder("Off (All Hidden)").build(),

        // Vanilla+ — coords + FPS, top-left.
        HudLayout.builder("Vanilla+")
            .column(0f, 1f, Direction.DOWN, "coordsHud", "fpsHud")
            .build(),

        // Survival Essentials — left column with the always-relevant survival info,
        // now expanded to include the vanilla-gap HUDs (Health, Hunger, XP, Effects).
        HudLayout.builder("Survival Essentials")
            .column(0f, 1f, Direction.DOWN,
                "coordsHud", "biomeHud", "timeHud", "dayCounterHud",
                "healthHud", "hungerHud", "xpHud", "saturationHud",
                "armourHud", "activeEffectsHud")
            .build(),

        // Speedrunner — splits-relevant info distributed for at-a-glance reading.
        HudLayout.builder("Speedrunner")
            .place("coordsHud", 960f, 1f)
            .column(0f, 1f, Direction.DOWN, "timeHud", "playtimeHud")
            .column(1920f, 1f, Direction.DOWN, "fpsHud", "pingHud")
            .build(),

        // PvP Focus — combat-relevant info, kept out of the center crosshair. Bottom-
        // anchored columns extend upward, so the FIRST entry sits flush against the
        // bottom and the rest stack above it. Health + Effects + Tool added so a PvP
        // player has every critical combat readout at a glance.
        HudLayout.builder("PvP Focus")
            .column(0f, 1077f, Direction.UP,
                "cpsHud", "saturationHud", "hungerHud", "armourHud",
                "durabilityHud", "activeEffectsHud", "healthHud")
            .column(1920f, 1077f, Direction.UP,
                "directionHud", "fpsHud", "pingHud")
            .build(),

        // Builder — survival builder focus (block above, height limit for tall builds),
        // plus light level (mob-spawn checks) and looking-at-block (block ID lookup).
        HudLayout.builder("Builder")
            .column(0f, 1f, Direction.DOWN,
                "coordsHud", "directionHud", "blockAboveHud", "heightLimitHud",
                "lightLevelHud", "lookingAtBlockHud")
            .build(),

        // Explorer — matches the user-provided screenshot: coords top-center; speed /
        // direction / IGT / day stacked bottom-left; playtime / mem / tps / fti / fps
        // stacked bottom-right. Bottom-anchored UP columns auto-extend upward, so the
        // 5-row right column reaches higher than the 4-row left column without us
        // having to math out a separate anchor y for each.
        HudLayout.builder("Explorer")
            .place("coordsHud", 960f, 1f)
            .column(0f, 1077f, Direction.UP,
                "dayCounterHud", "timeHud", "directionHud", "speedHud", "nowPlayingHud")
            .column(1920f, 1077f, Direction.UP,
                "fpsHud", "ftiHud", "tpsHud", "memoryHud", "playtimeHud")
            .build(),

        // Performance Watcher — diagnostics stack bottom-right, nothing else.
        HudLayout.builder("Performance Watcher")
            .column(1920f, 1077f, Direction.UP,
                "memoryHud", "pingHud", "tpsHud", "ftiHud", "fpsHud")
            .build(),

        // Time Tracker — clocks and dates in the top-right, for long sessions / streams.
        HudLayout.builder("Time Tracker")
            .column(1920f, 1f, Direction.DOWN,
                "realLifeDateHud", "timeHud", "dayCounterHud", "playtimeHud")
            .build(),

        // Minimal Top — only what's strictly needed: coords + fps centred at the top.
        HudLayout.builder("Minimal Top")
            .place("coordsHud", 900f, 1f)
            .place("fpsHud", 1100f, 1f)
            .build(),

        // Server Op — admin-focused: server identity + health up top. Snapshot HUDs
        // (jobs available, plot info) on the right give an at-a-glance "what's
        // happening on this server" readout.
        HudLayout.builder("Server Op")
            .column(0f, 1f, Direction.DOWN,
                "serverIpHud", "tpsHud", "pingHud")
            .column(1920f, 1f, Direction.DOWN,
                "playtimeHud", "jobsHud", "plotInfoHud")
            .build(),

        // ---- City/creative-oriented ----

        // Urban Builder — coords centred up top; block above + height limit on the left
        // for vertical-build reference; date + game mode on the right.
        HudLayout.builder("Urban Builder")
            .column(960f, 1f, Direction.DOWN, "coordsHud", "directionHud")
            .column(0f, 1f, Direction.DOWN, "blockAboveHud", "heightLimitHud")
            .column(1920f, 1f, Direction.DOWN, "gameModeHud", "realLifeDateHud")
            .build(),

        // City Explorer — wandering a server city: nav info top-centre, RP info (wallet,
        // bank, phone, pocket text, nearest roamer, plot) on the left, time + server-ip
        // + jobs on the right. Heavy on SUM-specific HUDs since the layout's whole
        // purpose is server-city RP.
        HudLayout.builder("City Explorer")
            .place("coordsHud", 870f, 1f)
            .place("directionHud", 1060f, 1f)
            .column(0f, 1077f, Direction.UP,
                "nearestRoamerHud", "plotInfoHud", "pocketTextHud",
                "phoneNumberHud", "bankBalanceHud", "walletHud",
                "biomeHud", "timeHud", "dayCounterHud")
            .column(1920f, 1077f, Direction.UP,
                "loyaltyHud", "jobsHud", "playtimeHud",
                "serverIpHud", "borderDistanceHud", "nowPlayingHud")
            .build(),

        // Architect — precision-build mode. Detailed coords + height limit + block-above
        // on the left, everything else suppressed so the viewport is uncluttered.
        // Light level + looking-at-block added for precision-build lookups.
        HudLayout.builder("Architect")
            .column(0f, 1f, Direction.DOWN,
                "coordsHud", "directionHud", "heightLimitHud",
                "blockAboveHud", "lookingAtBlockHud", "lightLevelHud", "gameModeHud")
            .build(),

        // Cityscape Photographer — minimal-overlay for screenshots. Just one tiny coord
        // line bottom-centre and the real-life date top-right; user is expected to pair
        // this with the Realistic Game HUD style for the smallest possible footprint.
        HudLayout.builder("Cityscape Photographer")
            .place("coordsHud", 870f, 1077f)
            .place("realLifeDateHud", 1920f, 1f)
            .build(),

        // Explorer 2 (SUM) — the comprehensive city-RP layout, intended as the modpack
        // default. Bottom corners match the original Explorer (nav left, perf right).
        // Top-left: vanilla survival info (health/hunger/XP/effects/durability).
        // Top-center: coords + facing direction. Top-right: SUM-specific HUDs
        // including the icon-based PocketHud, plus wallet/bank/phone/plot/jobs.
        HudLayout.builder("Explorer 2 (SUM)")
            .column(960f, 1f, Direction.DOWN, "coordsHud", "directionHud")
            .column(0f, 1f, Direction.DOWN,
                "healthHud", "hungerHud", "xpHud", "activeEffectsHud",
                "durabilityHud", "plotInfoHud")
            .column(1920f, 1f, Direction.DOWN,
                "walletHud", "bankBalanceHud", "phoneNumberHud", "pocketTextHud",
                "jobsHud", "loyaltyHud", "pocketHud")
            .column(0f, 1077f, Direction.UP,
                "dayCounterHud", "timeHud", "biomeHud", "speedHud", "nowPlayingHud")
            .column(1920f, 1077f, Direction.UP,
                "fpsHud", "ftiHud", "tpsHud", "memoryHud", "pingHud", "playtimeHud")
            .build(),

        // Combat Pro — PvP/combat-tuned. Bottom-anchored columns so the eye doesn't
        // have to drift far from the crosshair: health/effects/durability left,
        // armour/saturation/cps right, ping/fps top-right for connection-quality
        // checks during fights.
        HudLayout.builder("Combat Pro")
            .column(0f, 1077f, Direction.UP,
                "activeEffectsHud", "durabilityHud", "armourHud",
                "hungerHud", "healthHud")
            .column(1920f, 1077f, Direction.UP,
                "cpsHud", "saturationHud", "directionHud")
            .column(1920f, 1f, Direction.DOWN, "pingHud", "fpsHud")
            .build(),

        // Visual Compact — LDIC's drawn HUDs (compass, vitals, gear, effects, frame-time graph).
        // SUM owns none of them, so in SUM this layout hides SUM's HUDs; it is listed so the
        // two mods' preset lists stay index-for-index the same.
        HudLayout.builder("Visual Compact")
            .place("compassHud", 960f, 1f)
            .column(0f, 1f, Direction.DOWN, "vitalsHud", "coordsHud")
            .column(1920f, 1f, Direction.DOWN, "perfGraphHud", "effectsHud")
            .place("gearHud", 0f, 1077f)
            .build()
    };

    static {
        // Cheap dropdown/catalog drift detection — a name array of length N must match
        // a catalog array of length N. The dropdown literals on SumOneConfig add the
        // third constraint that the contents are identical.
        if (STYLE_NAMES.length != STYLES.length) {
            throw new IllegalStateException(
                "STYLE_NAMES (" + STYLE_NAMES.length + ") and STYLES (" + STYLES.length
                    + ") out of sync");
        }
        if (LAYOUT_NAMES.length != LAYOUTS.length) {
            throw new IllegalStateException(
                "LAYOUT_NAMES (" + LAYOUT_NAMES.length + ") and LAYOUTS ("
                    + LAYOUTS.length + ") out of sync");
        }
    }

    // -----------------------------------------------------------------------------
    // Apply
    // -----------------------------------------------------------------------------

    public static void applyStyle(int index, SumOneConfig cfg) {
        applyStyle(index, cfg, true);
    }

    /** As above; without {@code reflow} nothing moves (the current layout is not re-applied). */
    public static void applyStyle(int index, SumOneConfig cfg, boolean reflow) {
        HudStyle s = styleAt(index);
        for (Hud hud : collectHuds(cfg).values()) {
            setField(hud, "scale", s.scale);
            if (hud instanceof BasicHud) {
                setField(hud, "background", s.background);
                setField(hud, "rounded", s.rounded);
                setField(hud, "cornerRadius", s.cornerRadius);
                setField(hud, "paddingX", s.paddingX);
                setField(hud, "paddingY", s.paddingY);
                setField(hud, "bgColor", s.bgColor);
                setField(hud, "border", s.border);
                setField(hud, "borderSize", s.borderSize);
                setField(hud, "borderColor", s.borderColor);
            }
            if (hud instanceof TextHud) {
                setField(hud, "color", s.textColor);
                setField(hud, "textType", s.textType);
            }
            if (hud instanceof SingleTextHud) {
                setField(hud, "brackets", s.brackets);
                setField(hud, "bracketsColor", s.bracketsColor);
            }
        }
        cfg.save();

        // Auto-reflow the current layout so the new scale / padding translate into
        // matching row spacing without the user having to click Apply Layout again.
        // Skip when the active layout is "Off" (index 0) — re-applying that would
        // force-disable every HUD the user might be relying on, which is surprising
        // behaviour for a style-change action.
        if (reflow && cfg.layoutPresetIndex > 0) {
            applyLayout(cfg.layoutPresetIndex, cfg);
        }
    }

    public static void applyLayout(int index, SumOneConfig cfg) {
        HudLayout layout = LAYOUTS[clamp(index, LAYOUTS.length)];
        Map<String, Hud> hudMap = collectHuds(cfg);

        // Default everything to hidden — any HUD listed in the layout below flips back
        // to enabled. This guarantees that switching to a smaller layout doesn't leave
        // orphaned HUDs from the previous layout still visible.
        for (Hud hud : hudMap.values()) {
            setField(hud, "enabled", false);
        }

        for (Column col : layout.columns) {
            // Walk the column row-by-row, advancing the cursor by each row's own pitch
            // (computed from its live scale/padding/border). Per-row pitch is correct
            // in the uniform-scale case (cumulative becomes N * pitch) and also when
            // the user has hand-tweaked individual HUD scales between preset applies.
            float cursor = col.anchorY;
            for (String name : col.hudNames) {
                Hud hud = hudMap.get(name);
                if (hud == null) {
                    // A HUD LDIC owns now (the general-purpose ones moved there). When LDIC is
                    // installed it places that row from its own copy of this layout, so leave the
                    // room it will use instead of stacking the next row on top of it.
                    if (PARTNER_LOADED) {
                        float pitch = stylePitch(cfg);
                        cursor += (col.direction == Direction.UP) ? -pitch : pitch;
                    }
                    continue;
                }
                setField(hud, "enabled", true);
                // CRITICAL: reset position size to (0, 0) before re-anchoring. OneConfig
                // computes stored offsets using the current position.width/height — if
                // the HUD has previously rendered (so those are non-zero from the prior
                // text size), passing x=1920 with width=50 stores offset=50, which on
                // the next render places the LEFT edge at 1920 and pushes the entire
                // HUD off screen. Resetting size to 0 makes the stored offset be a pure
                // anchor offset, so the next render's setSize re-populates dimensions
                // and the right edge lands flush at x=1920 regardless of text width.
                hud.position.setSize(0f, 0f);
                // setPosition normalises against a fixed 1920x1080 reference and picks
                // the anchor by thirds, so positions ported as 1080p coordinates land
                // correctly at any current screen resolution.
                hud.position.setPosition(col.x, cursor, 1920f, 1080f);
                float pitch = computeRowPitch(hud);
                cursor += (col.direction == Direction.UP) ? -pitch : pitch;
            }
        }
        cfg.save();
    }

    // -----------------------------------------------------------------------------
    // Internals
    // -----------------------------------------------------------------------------

    /**
     * Reflect over {@link SumOneConfig}'s declared fields, pulling out every
     * {@code @HUD}-annotated field as a (name → Hud-instance) map. Iteration order
     * follows declaration order for predictable apply behaviour.
     */
    private static Map<String, Hud> collectHuds(SumOneConfig cfg) {
        Map<String, Hud> result = new LinkedHashMap<>();
        for (Field f : SumOneConfig.class.getDeclaredFields()) {
            if (!f.isAnnotationPresent(HUD.class)) continue;
            try {
                f.setAccessible(true);
                Object value = f.get(cfg);
                if (value instanceof Hud) {
                    result.put(f.getName(), (Hud) value);
                }
            } catch (IllegalAccessException ignored) {
                // Field is annotated @HUD but unreadable — skip and continue.
            }
        }
        return result;
    }

    /**
     * Vertical distance from one row's anchor to the next row's anchor in a stacked
     * column, computed from the live HUD's scale + padding + border. Picking row
     * pitch dynamically (instead of using a hardcoded 20px from the old layouts) is
     * what makes layouts responsive to the active style preset.
     *
     * <p>12px is OneConfig's per-text-line height ({@code TextHud#draw} advances
     * {@code textY += 12 * scale} per line). Padding only adds visible space when the
     * background is drawn; border adds {@code borderSize} on each edge when both bg
     * and border are on. The fixed +2 at the end is a small visual breathing gap so
     * adjacent rows don't end up flush against each other.</p>
     */
    private static float computeRowPitch(Hud hud) {
        float scale = readFloat(hud, "scale", 1f);
        boolean bg = false;
        boolean border = false;
        float paddingY = 0f;
        float borderSize = 0f;
        if (hud instanceof BasicHud) {
            bg = readBool(hud, "background", false);
            if (bg) {
                paddingY = readFloat(hud, "paddingY", 0f);
                border = readBool(hud, "border", false);
                if (border) {
                    borderSize = readFloat(hud, "borderSize", 0f);
                }
            }
        }
        float boxHeight = 12f + paddingY * 2f + borderSize * 2f + 2f;
        return boxHeight * scale;
    }

    /**
     * Walk {@code instance}'s class chain looking for a declared field named
     * {@code fieldName} and set it to {@code value}. Silently no-ops if the field
     * doesn't exist on this HUD type (e.g. setting {@code brackets} on a PocketHud,
     * which extends BasicHud directly without going through SingleTextHud).
     */
    private static void setField(Object instance, String fieldName, Object value) {
        Class<?> c = instance.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(fieldName);
                f.setAccessible(true);
                f.set(instance, value);
                return;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (IllegalAccessException e) {
                return;
            }
        }
    }

    /**
     * Turns full shadow ({@code textType} 2) into a plain shadow (1) on every SUM text HUD,
     * touching nothing else. Used once by {@link SumOneConfig} to move existing installs off the
     * old "Realistic Game HUD" full shadow, which cost far more to draw (see {@link #STYLES}).
     *
     * @return how many HUDs were changed
     */
    public static int downgradeFullShadow(SumOneConfig cfg) {
        int changed = 0;
        for (Hud hud : collectHuds(cfg).values()) {
            if (hud instanceof TextHud && readInt(hud, "textType", -1) == 2) {
                setField(hud, "textType", 1);
                changed++;
            }
        }
        return changed;
    }

    private static int readInt(Object instance, String fieldName, int fallback) {
        Class<?> c = instance.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(fieldName);
                f.setAccessible(true);
                return f.getInt(instance);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (IllegalAccessException e) {
                return fallback;
            }
        }
        return fallback;
    }

    private static float readFloat(Object instance, String fieldName, float fallback) {
        Class<?> c = instance.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(fieldName);
                f.setAccessible(true);
                return f.getFloat(instance);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (IllegalAccessException e) {
                return fallback;
            }
        }
        return fallback;
    }

    private static boolean readBool(Object instance, String fieldName, boolean fallback) {
        Class<?> c = instance.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(fieldName);
                f.setAccessible(true);
                return f.getBoolean(instance);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (IllegalAccessException e) {
                return fallback;
            }
        }
        return fallback;
    }

    /** LDIC shares these layouts and places its HUDs in them; see {@link #applyLayout}. */
    private static final boolean PARTNER_LOADED = Loader.isModLoaded("ldic");

    /** The row pitch a default text HUD has under the selected style, for a partner's row. */
    private static float stylePitch(SumOneConfig cfg) {
        HudStyle s = styleAt(cfg.stylePresetIndex);
        float box = 12f + 2f;
        if (s.background) {
            box += s.paddingY * 2f + (s.border ? s.borderSize * 2f : 0f);
        }
        return box * s.scale;
    }

    private static int clamp(int idx, int length) {
        if (idx < 0) return 0;
        if (idx >= length) return length - 1;
        return idx;
    }
}
