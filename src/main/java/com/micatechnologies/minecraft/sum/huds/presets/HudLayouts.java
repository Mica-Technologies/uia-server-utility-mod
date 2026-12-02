package com.micatechnologies.minecraft.sum.huds.presets;

import static com.micatechnologies.minecraft.sum.huds.presets.HudLayout.cell;
import static com.micatechnologies.minecraft.sum.huds.presets.HudLayout.open;
import static com.micatechnologies.minecraft.sum.huds.presets.HudLayout.row;
import static com.micatechnologies.minecraft.sum.huds.presets.HudLayout.tall;

import com.micatechnologies.minecraft.sum.huds.presets.HudLayout.Direction;

/**
 * The bundled layout presets, shared with LDIC (which has its own copy for its HUDs: keep the
 * names, order and positions identical, so one layout name means the same place in both mods).
 * Each layout names both mods' HUDs; each mod places the ones it has and leaves room for the
 * other's rows. Pure (no OneConfig), so it is unit-tested.
 *
 * <p>New layouts are appended, never inserted or reordered: OneConfig saves the selection by
 * index, and the dropdown on {@code SumOneConfig.layoutPresetIndex} must list {@link #NAMES} in
 * this order.</p>
 */
public final class HudLayouts {

    private HudLayouts() {
    }

    /** The layout a fresh install starts with. */
    public static final String FRESH_INSTALL = "Alto Compact";

    /** Names shown in the {@code SumOneConfig.layoutPresetIndex} dropdown, in order. */
    public static final String[] NAMES = {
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
        "Visual Compact",
        "Alto Compact"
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

        // Explorer 2 (SUM) — the comprehensive city-RP layout, the modpack default until
        // Alto Compact. Bottom corners match the original Explorer (nav left, perf right).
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
            .build(),

        // Alto Compact — the Alto modpack default (2026-12-01): everything Explorer 2 (SUM)
        // shows, in a few dense clusters with related HUDs side by side, the centre of the
        // screen clear and the lower-right corner free for planuia-mod's minimap.
        //   Top left:     HP · Food · XP / Tool · Effects / Plot
        //   Top centre:   coordinates over facing
        //   Top right:    from y 20, below the band planuia-mod's one-line "Target:" uses:
        //                 Wallet · Bank / Phone · Jobs · Loyalty / Pocket / favourites icons /
        //                 FPS · TPS · Frame time / Ping · Memory
        //   Bottom left:  Time · Day · Played / Speed · Biome / Now playing (bottom up)
        // Every row holds one mod's HUDs only, so a row collapses cleanly when the other mod
        // is absent. Budgets are the widest values each bounded HUD shows (see HudText); the
        // open HUD (wallet, effects, biome...) sits at the row's open end and may grow.
        HudLayout.builder("Alto Compact")
            .rows(2f, 2f, Direction.DOWN,
                row(cell("healthHud", "HP: 100.0 / 100.0"), cell("hungerHud", "Food: 20 / 20"),
                    open("xpHud")),
                row(cell("durabilityHud", "Tool: 9999 (100%)"), open("activeEffectsHud")),
                row(open("plotInfoHud")))
            .column(960f, 2f, Direction.DOWN, "coordsHud", "directionHud")
            .rows(1918f, 20f, Direction.DOWN,
                row(open("walletHud"), cell("bankBalanceHud", "Bank: $9,999,999.99")),
                row(open("phoneNumberHud"), cell("jobsHud", "Jobs: 999 open"),
                    cell("loyaltyHud", "Loyalty: 9999m / 9999m")),
                row(open("pocketTextHud")),
                // The favourites row: 22 px icons, plus the 4 px gap a text row has.
                tall(26f, open("pocketHud")),
                row(open("fpsHud"), cell("tpsHud", "TPS: 20.00"), cell("ftiHud", "FTI: 1000ms")),
                row(open("pingHud"), cell("memoryHud", "Memory: 99.9 / 99.9 GB")))
            .rows(2f, 1078f, Direction.UP,
                row(cell("timeHud", "Time: 12:59 PM"), cell("dayCounterHud", "Day: 99999"),
                    open("playtimeHud")),
                row(cell("speedHud", "Speed: 999.99 km/h"), open("biomeHud")),
                row(open("nowPlayingHud")))
            .build()
    };

    static {
        if (NAMES.length != LAYOUTS.length) {
            throw new IllegalStateException(
                "NAMES (" + NAMES.length + ") and LAYOUTS (" + LAYOUTS.length + ") out of sync");
        }
    }

    /** Index of {@code name} in {@link #NAMES}, or 0 (Off) if missing. */
    public static int indexOf(String name) {
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i].equals(name)) {
                return i;
            }
        }
        return 0;
    }
}
