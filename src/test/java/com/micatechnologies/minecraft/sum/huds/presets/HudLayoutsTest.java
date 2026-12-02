package com.micatechnologies.minecraft.sum.huds.presets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.micatechnologies.minecraft.sum.huds.presets.HudLayout.Cell;
import com.micatechnologies.minecraft.sum.huds.presets.HudLayout.Column;
import com.micatechnologies.minecraft.sum.huds.presets.HudLayout.Direction;
import com.micatechnologies.minecraft.sum.huds.presets.HudLayout.Row;
import com.micatechnologies.minecraft.sum.huds.presets.LayoutPlanner.Metrics;
import com.micatechnologies.minecraft.sum.huds.presets.LayoutPlanner.Placement;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The layout catalogue (shared with LDIC, which pins the same list in its own copy of this test)
 * and the Alto Compact layout's geometry, worked out with OneConfig's anchoring rules in GUI
 * pixels, for both mods' HUDs together and each mod alone. Element sizes use the vanilla font
 * widths ({@link HudText}) of a long but realistic value for each HUD (a bounded one's extreme).
 */
class HudLayoutsTest {

    /** The layout list both mods must have, index for index (saved configs store the index). */
    static final List<String> GOLDEN = Arrays.asList(
        "Off (All Hidden)", "Vanilla+", "Survival Essentials", "Speedrunner", "PvP Focus", "Builder",
        "Explorer", "Performance Watcher", "Time Tracker", "Minimal Top", "Server Op", "Urban Builder",
        "City Explorer", "Architect", "Cityscape Photographer", "Explorer 2 (SUM)", "Combat Pro",
        "Visual Compact", "Alto Compact");

    /** LDIC's HUD fields (LdicOneConfig), the partner mod's names in a layout. */
    static final Set<String> LDIC_HUDS = new LinkedHashSet<>(Arrays.asList(
        "coordsHud", "fpsHud", "directionHud", "timeHud", "biomeHud", "dayCounterHud", "realLifeDateHud",
        "serverIpHud", "resourcePackHud", "gameModeHud", "blockAboveHud", "heightLimitHud",
        "lookingAtBlockHud", "lightLevelHud", "pitchHud", "yawHud", "speedHud", "saturationHud", "armourHud",
        "healthHud", "hungerHud", "xpHud", "activeEffectsHud", "durabilityHud", "memoryHud", "pingHud",
        "tpsHud", "ftiHud", "cpsHud", "clickCounterHud", "placeCountHud", "playtimeHud", "compassHud",
        "vitalsHud", "gearHud", "effectsHud", "perfGraphHud", "customText1", "customText2", "customText3",
        "customText4", "customText5", "customText6", "customText7", "customText8", "customText9",
        "customText10"));

    private static final String CONFIG = "src/main/java/com/micatechnologies/minecraft/sum/pocket/SumOneConfig.java";

    /** SUM's own HUD fields, read from SumOneConfig's source. */
    static final Set<String> SUM_HUDS = sumHuds();

    // ------------------------------------------------------------------------------ catalogue

    @Test
    void namesArePinnedAndAltoCompactIsAppended() {
        assertEquals(GOLDEN, Arrays.asList(HudLayouts.NAMES));
        assertEquals(HudLayouts.NAMES.length, HudLayouts.LAYOUTS.length);
        for (int i = 0; i < HudLayouts.NAMES.length; i++) {
            assertEquals(HudLayouts.NAMES[i], HudLayouts.LAYOUTS[i].name);
        }
        assertEquals("Alto Compact", HudLayouts.FRESH_INSTALL);
        assertEquals(18, HudLayouts.indexOf(HudLayouts.FRESH_INSTALL));
    }

    @Test
    void dropdownListsTheLayoutsInOrderAndDefaultsToTheFreshInstallLayout() throws IOException {
        String src = source(CONFIG);
        assertEquals(GOLDEN, dropdownOptions(src, "Layout Preset"));
        assertTrue(src.contains("layoutPresetIndex = HudPresets.layoutIndexOf(HudLayouts.FRESH_INSTALL)"));
        // The style default is unchanged.
        assertTrue(src.contains("stylePresetIndex = HudPresets.styleIndexOf(\"Realistic Game HUD\")"));
    }

    @Test
    void everyHudInEveryLayoutExistsInOneOfTheMods() throws IOException {
        Set<String> known = new HashSet<>(ldicHuds());
        known.addAll(SUM_HUDS);
        for (HudLayout l : HudLayouts.LAYOUTS) {
            for (Column c : l.columns) {
                for (String n : c.hudNames) {
                    assertTrue(known.contains(n), l.name + " names unknown HUD " + n);
                }
            }
        }
    }

    @Test
    void altoCompactShowsEverythingExplorer2Shows() {
        assertEquals(names(layout("Explorer 2 (SUM)")), names(layout("Alto Compact")));
    }

    @Test
    void altoCompactRowsHoldOneModsHudsEach() throws IOException {
        Set<String> ldic = new HashSet<>(ldicHuds());
        for (Column c : layout("Alto Compact").columns) {
            for (Row r : c.rows) {
                Set<Boolean> owners = new HashSet<>();
                for (Cell cell : r.cells) {
                    owners.add(ldic.contains(cell.hud));
                }
                assertEquals(1, owners.size(), "a row mixes the two mods' HUDs");
            }
        }
    }

    @Test
    void altoCompactBudgetsHoldTheWidestValues() {
        int bounded = 0;
        for (Column c : layout("Alto Compact").columns) {
            for (Row r : c.rows) {
                for (Cell cell : r.cells) {
                    if (cell.budget != null) {
                        bounded++;
                        assertTrue(HudText.width(cell.budget) >= HudText.width(text(cell.hud)),
                            cell.hud + ": budget '" + cell.budget + "' < '" + text(cell.hud) + "'");
                    }
                }
            }
        }
        assertEquals(12, bounded);
    }

    // -------------------------------------------------------------------------------- planner

    @Test
    void aOneHudPerRowColumnKeepsThePitchItAlwaysHad() {
        // Explorer 2's top-left column at Realistic Game HUD (0.4, no background): 14 * 0.4.
        Host ldic = new Host(Ldic.SET, true, STYLES.get("Realistic Game HUD"));
        List<Placement> p = LayoutPlanner.plan(layout("Explorer 2 (SUM)"), ldic);
        assertEquals(1f, find(p, "healthHud").y, 1e-4);
        assertEquals(1f + 5.6f, find(p, "hungerHud").y, 1e-4);
        assertEquals(1f + 5.6f * 4, find(p, "durabilityHud").y, 1e-4);
        // With a background the padding counts: High Contrast is (12 + 8 + 2) * 0.6.
        Host contrast = new Host(Ldic.SET, true, STYLES.get("High Contrast"));
        assertEquals(1f + 13.2f, find(LayoutPlanner.plan(layout("Explorer 2 (SUM)"), contrast), "hungerHud").y, 1e-4);
    }

    @Test
    void thePartnersRowsKeepTheirRoomOnlyWhenItIsLoaded() {
        HudLayout l = HudLayout.builder("t").column(0f, 0f, Direction.DOWN, "a", "partner", "b").build();
        Set<String> own = new HashSet<>(Arrays.asList("a", "b"));
        Metrics m = new Metrics(0.5f, 0f, 0f);
        assertEquals(14f, find(LayoutPlanner.plan(l, new Host(own, true, m)), "b").y, 1e-4);
        assertEquals(7f, find(LayoutPlanner.plan(l, new Host(own, false, m)), "b").y, 1e-4);
    }

    @Test
    void sideBySideCellsStepByTheirBudgetAtTheStylesSize() {
        HudLayout l = HudLayout.builder("t")
            .rows(2f, 2f, Direction.DOWN, HudLayout.row(HudLayout.cell("a", "Day: 42"), HudLayout.open("b")))
            .rows(1918f, 2f, Direction.DOWN, HudLayout.row(HudLayout.open("c"), HudLayout.cell("d", "Day: 42")))
            .build();
        Set<String> own = new HashSet<>(Arrays.asList("a", "b", "c", "d"));
        // "Day: 42": D6 a6 y6 :2 space4 4(6) 2(6) = 36; plus 10 padding and the 8 gap, at 0.5.
        Metrics m = new Metrics(0.5f, 10f, 4f);
        List<Placement> p = LayoutPlanner.plan(l, new Host(own, false, m));
        assertEquals(36f, HudText.width("Day: 42"), 0f);
        assertEquals(2f, find(p, "a").x, 1e-4);
        assertEquals(2f + 27f, find(p, "b").x, 1e-4);
        assertEquals(1918f, find(p, "d").x, 1e-4);
        assertEquals(1918f - 27f, find(p, "c").x, 1e-4);
        assertEquals(2f, find(p, "c").y, 1e-4);
    }

    @Test
    void onlyTheRowsOpenEndMayGrow() {
        assertThrows(IllegalArgumentException.class, () -> HudLayout.builder("t")
            .rows(0f, 0f, Direction.DOWN, HudLayout.row(HudLayout.open("a"), HudLayout.cell("b", "x"))));
        assertThrows(IllegalArgumentException.class, () -> HudLayout.builder("t")
            .rows(1920f, 0f, Direction.DOWN, HudLayout.row(HudLayout.cell("a", "x"), HudLayout.open("b"))));
        assertThrows(IllegalArgumentException.class, () -> HudLayout.builder("t")
            .rows(960f, 0f, Direction.DOWN, HudLayout.row(HudLayout.cell("a", "x"), HudLayout.open("b"))));
    }

    // ------------------------------------------------------------------------------- geometry

    /** Scaled GUI sizes: 720p at GUI 3, 1080p at auto (4), 1080p at 3, 1366x768 at 2, 1080p at 2, 1440p at 2. */
    static final int[][] SCREENS = {{427, 240}, {480, 270}, {640, 360}, {683, 384}, {960, 540}, {1280, 720}};

    @Test
    void altoCompactFitsEveryScreenAtTheDefaultStyle() throws IOException {
        Metrics style = STYLES.get("Realistic Game HUD");
        for (int[] s : SCREENS) {
            for (Mods mods : Mods.values()) {
                List<Box> boxes = boxes(layout("Alto Compact"), mods, style, s[0], s[1]);
                checkTogether(boxes, s[0], s[1], "default style " + mods + " " + s[0] + "x" + s[1]);
                Box hotbar = hotbar(s[0], s[1]);
                for (Box b : boxes) {
                    assertFalse(b.overlaps(hotbar), b + " is over the hotbar at " + s[0] + "x" + s[1]);
                }
            }
        }
    }

    @Test
    void altoCompactFitsEveryStyleFrom1080pAtAutoGuiScale() throws IOException {
        for (Map.Entry<String, Metrics> e : STYLES.entrySet()) {
            for (int[] s : SCREENS) {
                if (s[0] < 480) {
                    continue;
                }
                for (Mods mods : Mods.values()) {
                    checkTogether(boxes(layout("Alto Compact"), mods, e.getValue(), s[0], s[1]), s[0], s[1],
                        e.getKey() + " " + mods + " " + s[0] + "x" + s[1]);
                }
            }
        }
    }

    @Test
    void altoCompactLeavesTheCentreAndTheLowerRightQuarterFreeAndStacksShorter() throws IOException {
        Metrics style = STYLES.get("Realistic Game HUD");
        for (int[] s : SCREENS) {
            int w = s[0];
            int h = s[1];
            List<Box> alto = boxes(layout("Alto Compact"), Mods.BOTH, style, w, h);
            Box lowerRight = new Box("lower right", w / 2f, h / 2f, w / 2f, h / 2f);
            Box centre = new Box("centre", w / 3f, h / 6f, w / 3f, h * 2f / 3f);
            for (Box b : alto) {
                assertFalse(b.overlaps(lowerRight), b + " at " + w + "x" + h);
                assertFalse(b.overlaps(centre), b + " at " + w + "x" + h);
            }
            // Explorer 2 stacks five or six rows in each corner; Alto Compact's left clusters are
            // at most three rows tall.
            assertTrue(extent(alto, 0, w / 3f, 0, h / 2f) < extent(boxes(layout("Explorer 2 (SUM)"), Mods.BOTH,
                style, w, h), 0, w / 3f, 0, h / 2f) * 0.6f);
            assertTrue(extent(alto, 0, w / 3f, h / 2f, h) < extent(boxes(layout("Explorer 2 (SUM)"), Mods.BOTH,
                style, w, h), 0, w / 3f, h / 2f, h) * 0.8f);
        }
    }

    /** Height of the boxes whose left edge is in [x0, x1) and top in [y0, y1). */
    private static float extent(List<Box> boxes, float x0, float x1, float y0, float y1) {
        float top = Float.MAX_VALUE;
        float bottom = -1;
        for (Box b : boxes) {
            if (b.x >= x0 && b.x < x1 && b.y >= y0 && b.y < y1) {
                top = Math.min(top, b.y);
                bottom = Math.max(bottom, b.y + b.h);
            }
        }
        return bottom < 0 ? 0 : bottom - top;
    }

    private static void checkTogether(List<Box> boxes, int w, int h, String where) {
        float side = Math.max(0.22f * h, 48 + 4 + 2);
        Box minimap = new Box("minimap", w - side, h - side, side, side);
        // planuia-mod's "Target:" line: 14 px high from y 3, right-aligned.
        Box target = new Box("target", w * 2f / 3f, 0, w / 3f, 18);
        for (int i = 0; i < boxes.size(); i++) {
            Box a = boxes.get(i);
            assertTrue(a.x >= 0 && a.y >= 0 && a.x + a.w <= w && a.y + a.h <= h, a + " is off screen, " + where);
            assertFalse(a.overlaps(minimap), a + " is in the minimap's corner, " + where);
            assertFalse(a.overlaps(target), a + " is in the target line's band, " + where);
            for (int j = i + 1; j < boxes.size(); j++) {
                assertFalse(a.overlaps(boxes.get(j)), a + " overlaps " + boxes.get(j) + ", " + where);
            }
        }
    }

    /** The hotbar, the offhand slot on its left and the bars above it (182 + 2 * 29 wide, 50 high). */
    private static Box hotbar(int w, int h) {
        return new Box("hotbar", w / 2f - 91 - 29, h - 50, 182 + 58, 50);
    }

    // ----------------------------------------------------------------------------- simulation

    enum Mods { BOTH, LDIC_ONLY, SUM_ONLY }

    /** The HUD boxes both mods draw for {@code layout} under one style, in GUI pixels. */
    static List<Box> boxes(HudLayout layout, Mods mods, Metrics style, int w, int h) throws IOException {
        List<Box> out = new ArrayList<>();
        Set<String> ldic = ldicHuds();
        if (mods != Mods.SUM_ONLY) {
            for (Placement p : LayoutPlanner.plan(layout, new Host(ldic, mods == Mods.BOTH, style))) {
                out.add(box(layout, p, style, w, h));
            }
        }
        if (mods != Mods.LDIC_ONLY) {
            for (Placement p : LayoutPlanner.plan(layout, new Host(SUM_HUDS, mods == Mods.BOTH, style))) {
                out.add(box(layout, p, style, w, h));
            }
        }
        return out;
    }

    /**
     * Where OneConfig draws a HUD placed at {@code p} with its size reset to zero
     * ({@code Position.setPosition(x, y, 1920, 1080)}, then {@code getX(screenWidth)}).
     */
    static Box box(HudLayout layout, Placement p, Metrics style, int w, int h) {
        float x = p.x;
        float y = p.y;
        float ax;
        float ay;
        boolean left = x <= 640f;
        boolean right = x >= 1280f;
        boolean top = y <= 360f;
        boolean bottom = y >= 720f;
        if (left && top) { ax = 0; ay = 0; }
        else if (right && top) { ax = 1; ay = 0; }
        else if (left && bottom) { ax = 0; ay = 1; }
        else if (right && bottom) { ax = 1; ay = 1; }
        else if (top) { ax = 0.5f; ay = 0; }
        else if (left) { ax = 0; ay = 0.5f; }
        else if (right) { ax = 1; ay = 0.5f; }
        else if (bottom) { ax = 0.5f; ay = 1; }
        else { ax = 0.5f; ay = 0.5f; }
        float offX = x - ax * 1920f;
        float offY = y - ay * 1080f;
        float bw;
        float bh;
        if (p.hud.equals("pocketHud")) {
            // Three 22 px slots, 2 px apart, after a "{key}: " label.
            bw = (66 + 4 + HudText.width("LMENU: ") + 2) * style.scale;
            bh = 22 * style.scale;
        } else {
            bw = (HudText.width(text(p.hud)) + style.extraW) * style.scale;
            bh = 8 * style.scale;
        }
        bh += style.extraH * style.scale;
        float bx = offX + ax * w - ax * bw;
        float by = offY + ay * h - ay * bh;
        return new Box(p.hud, bx, by, bw, bh);
    }

    /** The widest text a HUD is assumed to show (independent of the layout's budgets). */
    static String text(String hud) {
        String s = SAMPLES.get(hud);
        assertTrue(s != null, "no sample text for " + hud);
        return s;
    }

    /**
     * A long but realistic value for each HUD, from its format: bounded ones at their extremes
     * (the layout's budgets must hold these), open ones long enough to test their room.
     */
    static final Map<String, String> SAMPLES = new HashMap<>();

    static {
        SAMPLES.put("healthHud", "HP: 100.0 / 100.0");
        SAMPLES.put("hungerHud", "Food: 20 / 20");
        SAMPLES.put("durabilityHud", "Tool: 1561 (100%)");
        SAMPLES.put("tpsHud", "TPS: 20.00");
        SAMPLES.put("ftiHud", "FTI: 1000ms");
        SAMPLES.put("memoryHud", "Memory: 12.3 / 16.0 GB");
        SAMPLES.put("bankBalanceHud", "Bank: $1,234,567.89");
        SAMPLES.put("jobsHud", "Jobs: 99 open");
        SAMPLES.put("loyaltyHud", "Loyalty: 1440m / 2880m");
        SAMPLES.put("timeHud", "Time: 12:59 PM");
        SAMPLES.put("dayCounterHud", "Day: 9999");
        SAMPLES.put("speedHud", "Speed: 120.50 km/h");
        SAMPLES.put("xpHud", "XP: L1234 (99%)");
        SAMPLES.put("activeEffectsHud", "Effects: Speed II, Resistance, Night Vision, +2");
        SAMPLES.put("plotInfoHud", "Plot: Downtown Apartment 4 (alexander)");
        SAMPLES.put("coordsHud", "XYZ: -12345 / 255 / -12345");
        SAMPLES.put("directionHud", "Facing: NW");
        SAMPLES.put("walletHud", "Wallet: $123,456.78");
        SAMPLES.put("phoneNumberHud", "Phone: 555-0123");
        SAMPLES.put("pocketTextHud", "Pocket: Phone, Debit Card, Bills");
        SAMPLES.put("fpsHud", "FPS: 1000");
        SAMPLES.put("pingHud", "Ping: 1234 ms");
        SAMPLES.put("playtimeHud", "Played: 99:59:59");
        SAMPLES.put("biomeHud", "Biome: Extreme Hills Edge");
        SAMPLES.put("nowPlayingHud", "Now Playing: Uptown Vibes");
    }

    /** Box metrics of the bundled styles, as HudPresets.STYLES sets them (scale, background, padding, border, brackets). */
    static final Map<String, Metrics> STYLES = new java.util.LinkedHashMap<>();

    static {
        STYLES.put("Default", Metrics.of(0.55f, true, 5f, 4f, false, 2f, false));
        STYLES.put("Minimal Brackets", Metrics.of(0.45f, false, 3f, 3f, false, 2f, true));
        STYLES.put("Clean Professional", Metrics.of(0.5f, true, 6f, 4f, false, 2f, false));
        STYLES.put("Stylish Glass", Metrics.of(0.55f, true, 7f, 5f, true, 1f, false));
        STYLES.put("Compact Light", Metrics.of(0.5f, false, 3f, 3f, false, 2f, false));
        STYLES.put("Retro Terminal", Metrics.of(0.5f, true, 5f, 4f, true, 1f, true));
        STYLES.put("Realistic Game HUD", Metrics.of(0.4f, false, 2f, 2f, false, 2f, false));
        STYLES.put("High Contrast", Metrics.of(0.6f, true, 5f, 4f, false, 2f, false));
        STYLES.put("Theme", Metrics.of(0.45f, true, 4f, 2f, false, 1f, false));
        STYLES.put("Compact Glass", Metrics.of(0.42f, true, 4f, 2f, true, 1f, false));
        STYLES.put("Compact Pill", Metrics.of(0.42f, true, 5f, 2f, false, 1f, false));
    }

    static final class Box {
        final String name;
        final float x;
        final float y;
        final float w;
        final float h;

        Box(String name, float x, float y, float w, float h) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        boolean overlaps(Box o) {
            float e = 0.01f;
            return x < o.x + o.w - e && o.x < x + w - e && y < o.y + o.h - e && o.y < y + h - e;
        }

        @Override
        public String toString() {
            return String.format("%s[%.1f, %.1f, %.1fx%.1f]", name, x, y, w, h);
        }
    }

    static final class Host implements LayoutPlanner.Host {
        private final Set<String> own;
        private final boolean partner;
        private final Metrics metrics;

        Host(Set<String> own, boolean partner, Metrics metrics) {
            this.own = own;
            this.partner = partner;
            this.metrics = metrics;
        }

        @Override
        public boolean owns(String hud) {
            return own.contains(hud);
        }

        @Override
        public boolean partnerLoaded() {
            return partner;
        }

        @Override
        public Metrics metrics(String hud) {
            return metrics;
        }

        @Override
        public Metrics styleMetrics() {
            return metrics;
        }
    }

    // -------------------------------------------------------------------------------- helpers

    static final class Ldic {
        static final Set<String> SET;

        static {
            try {
                SET = ldicHuds();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    static HudLayout layout(String name) {
        return HudLayouts.LAYOUTS[HudLayouts.indexOf(name)];
    }

    static Set<String> names(HudLayout l) {
        Set<String> out = new HashSet<>();
        for (Column c : l.columns) {
            out.addAll(c.hudNames);
        }
        return out;
    }

    static Placement find(List<Placement> ps, String hud) {
        for (Placement p : ps) {
            if (p.hud.equals(hud)) {
                return p;
            }
        }
        throw new AssertionError(hud + " not placed in " + ps);
    }

    /** LDIC's HUD names (the partner's here). */
    static Set<String> ldicHuds() throws IOException {
        return LDIC_HUDS;
    }

    /** SumOneConfig's @HUD field names, read from its source (OneConfig is not on the test classpath). */
    static Set<String> sumHuds() {
        Set<String> out = new LinkedHashSet<>();
        Matcher m;
        try {
            m = Pattern.compile("@HUD\\((?:[^)\"]|\"[^\"]*\")*\\)\\s+public\\s+\\w+\\s+(\\w+)\\s*=").matcher(source(CONFIG));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        while (m.find()) {
            out.add(m.group(1));
        }
        assertTrue(out.size() >= 12 && out.contains("pocketHud") && out.contains("walletHud"), "found " + out);
        return out;
    }

    static List<String> dropdownOptions(String src, String name) {
        int at = src.indexOf("name = \"" + name + "\"");
        assertTrue(at >= 0, name);
        int open = src.indexOf('{', src.indexOf("options", at));
        int close = src.indexOf('}', open);
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("\"([^\"]*)\"").matcher(src.substring(open, close));
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    static String source(String path) throws IOException {
        return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    }
}
