package com.micatechnologies.minecraft.sum.huds.presets;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Immutable description of a HUD layout — which HUDs are visible, where, and how
 * they stack relative to a column anchor. Coordinates are in 1080p reference space;
 * OneConfig anchors them by thirds at apply time so they scale correctly across
 * resolutions.
 *
 * <p>Layouts are expressed as a list of {@link Column}s. A column declares an anchor
 * point (x, y) and a {@link Direction}; HUDs listed in the column are stacked
 * outwards from the anchor with row pitch computed from the current style's scale +
 * padding (see {@link LayoutPlanner}). That responsive row pitch is the
 * whole point of the column abstraction — fixed y coordinates would leave gigantic
 * gaps at small scales and overlap at large scales.</p>
 *
 * <p>For one-shot placements (a single HUD that isn't part of a stacked group), use
 * {@link Builder#place} — it just adds a one-row column.</p>
 *
 * <p>A row may hold several HUDs side by side ({@link Builder#rows}). Each {@link Cell} but
 * one has a budget: the widest text it must hold, measured with {@link HudText}, which sets
 * where the next cell starts at the live style's size. The one open cell may grow freely, so
 * it sits at the row's open end: last in a left-anchored column (it grows to the right), first
 * in a right-anchored one (it grows to the left).</p>
 *
 * <pre>{@code
 *     HudLayout.builder("Explorer")
 *         .place("coordsHud", 960f, 10f)                                       // solo
 *         .column(10f,   1050f, Direction.UP,  "dayCounterHud", "timeHud",
 *                                              "directionHud", "speedHud")     // stack bottom-up
 *         .column(1920f, 1050f, Direction.UP,  "fpsHud", "ftiHud", "tpsHud",
 *                                              "memoryHud", "playtimeHud")     // stack bottom-up
 *         .build();
 * }</pre>
 *
 * Anything not added via {@code .place}, {@code .column} or {@code .rows} is implicitly
 * disabled when this layout is applied.
 */
public final class HudLayout {

    /** Which way rows extend from the column anchor. */
    public enum Direction {
        /** Row 0 sits at the anchor, row 1 sits one pitch below it, etc. */
        DOWN,
        /** Row 0 sits at the anchor, row 1 sits one pitch above it, etc. */
        UP
    }

    /** Which edge of the screen a column hangs from, by OneConfig's thirds of the 1920 width. */
    public enum Align {
        LEFT, CENTRE, RIGHT;

        /** The anchor OneConfig picks for a zero-width HUD placed at reference {@code x}. */
        public static Align of(float x) {
            if (x <= 1920f / 3f) {
                return LEFT;
            }
            return x >= 1920f / 3f * 2f ? RIGHT : CENTRE;
        }
    }

    /** Unscaled height a one-line text HUD takes in a column, gap included: OneConfig's 12 px line. */
    public static final float TEXT_ROW = 12f;

    public final String name;
    public final List<Column> columns;

    private HudLayout(String name, List<Column> columns) {
        this.name = name;
        this.columns = columns;
    }

    public static Builder builder(String name) {
        return new Builder(name);
    }

    /** A HUD in a row, with the widest text it must hold ({@code null}: open, it may grow). */
    public static final class Cell {
        public final String hud;
        public final String budget;

        private Cell(String hud, String budget) {
            this.hud = hud;
            this.budget = budget;
        }
    }

    /** One line of a column: one HUD, or several side by side. */
    public static final class Row {
        public final List<Cell> cells;
        /** Unscaled height of the row's content plus its gap; {@link #TEXT_ROW} for text. */
        public final float height;

        private Row(float height, List<Cell> cells) {
            this.height = height;
            this.cells = cells;
        }
    }

    /** A HUD whose width {@code budget} (measured with {@link HudText}) holds every value it shows. */
    public static Cell cell(String hud, String budget) {
        if (budget == null || budget.isEmpty()) {
            throw new IllegalArgumentException("a bounded cell needs a budget: " + hud);
        }
        return new Cell(hud, budget);
    }

    /** A HUD at the open end of its row, free to grow. */
    public static Cell open(String hud) {
        return new Cell(hud, null);
    }

    /** A text row. */
    public static Row row(Cell... cells) {
        return tall(TEXT_ROW, cells);
    }

    /** A row whose content is {@code height} unscaled pixels tall, gap included (an icon row). */
    public static Row tall(float height, Cell... cells) {
        if (cells.length == 0) {
            throw new IllegalArgumentException("a row needs a cell");
        }
        return new Row(height, Collections.unmodifiableList(new ArrayList<>(Arrays.asList(cells))));
    }

    /** A vertical stack of rows anchored at (x, anchorY) and extending {@link #direction}. */
    public static final class Column {
        public final float x;
        public final float anchorY;
        public final Direction direction;
        /** Every HUD in the column, row by row and left to right. */
        public final List<String> hudNames;
        public final List<Row> rows;

        /** A column of one HUD per row. */
        public Column(float x, float anchorY, Direction direction, List<String> hudNames) {
            this.x = x;
            this.anchorY = anchorY;
            this.direction = direction;
            this.hudNames = hudNames;
            List<Row> r = new ArrayList<>(hudNames.size());
            for (String n : hudNames) {
                r.add(row(open(n)));
            }
            this.rows = Collections.unmodifiableList(r);
        }

        private Column(float x, float anchorY, Direction direction, List<Row> rows, boolean checked) {
            this.x = x;
            this.anchorY = anchorY;
            this.direction = direction;
            this.rows = rows;
            List<String> names = new ArrayList<>();
            for (Row r : rows) {
                for (Cell c : r.cells) {
                    names.add(c.hud);
                }
            }
            this.hudNames = Collections.unmodifiableList(names);
        }
    }

    public static final class Builder {
        private final String name;
        private final List<Column> columns = new ArrayList<>();

        private Builder(String name) {
            this.name = name;
        }

        /**
         * Add a single-HUD "column" — sugar for an isolated placement that doesn't
         * stack with anything else. Direction is irrelevant since the column has
         * only one row, so it's left as DOWN by convention.
         */
        public Builder place(String hudFieldName, float x, float y) {
            columns.add(new Column(x, y, Direction.DOWN,
                Collections.singletonList(hudFieldName)));
            return this;
        }

        /**
         * Add a multi-row stacked column anchored at {@code (x, anchorY)}. The first
         * HUD name sits at the anchor; subsequent names extend along
         * {@code direction}. Row pitch is computed at apply time from each HUD's
         * current scale, so the column auto-tightens at small font scales and
         * spreads at large ones.
         */
        public Builder column(float x, float anchorY, Direction direction,
                              String... hudNames) {
            List<String> names = new ArrayList<>(hudNames.length);
            Collections.addAll(names, hudNames);
            columns.add(new Column(x, anchorY, direction, names));
            return this;
        }

        /**
         * Add a column whose rows may hold several HUDs side by side. Only the cell at the row's
         * open end may be {@link #open}: the last one in a left- or centre-anchored column, the
         * first in a right-anchored one; a row in a centre column holds one HUD.
         */
        public Builder rows(float x, float anchorY, Direction direction, Row... rows) {
            Align align = Align.of(x);
            for (Row r : rows) {
                int n = r.cells.size();
                if (align == Align.CENTRE && n > 1) {
                    throw new IllegalArgumentException("a centre column has one HUD per row: " + name);
                }
                for (int i = 0; i < n; i++) {
                    boolean openEnd = align == Align.RIGHT ? i == 0 : i == n - 1;
                    if (!openEnd && r.cells.get(i).budget == null) {
                        throw new IllegalArgumentException("only the row's open end may grow: "
                            + r.cells.get(i).hud + " in " + name);
                    }
                }
            }
            columns.add(new Column(x, anchorY, direction,
                Collections.unmodifiableList(new ArrayList<>(Arrays.asList(rows))), true));
            return this;
        }

        public HudLayout build() {
            return new HudLayout(name, Collections.unmodifiableList(columns));
        }
    }
}
