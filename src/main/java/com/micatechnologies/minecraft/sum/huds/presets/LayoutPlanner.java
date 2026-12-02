package com.micatechnologies.minecraft.sum.huds.presets;

import com.micatechnologies.minecraft.sum.huds.presets.HudLayout.Align;
import com.micatechnologies.minecraft.sum.huds.presets.HudLayout.Cell;
import com.micatechnologies.minecraft.sum.huds.presets.HudLayout.Column;
import com.micatechnologies.minecraft.sum.huds.presets.HudLayout.Direction;
import com.micatechnologies.minecraft.sum.huds.presets.HudLayout.Row;
import java.util.ArrayList;
import java.util.List;

/**
 * Where a layout puts each HUD, worked out without OneConfig (LDIC has the same class for its
 * copy of the layouts; keep the two in step). {@link HudPresets#applyLayout} hands the result
 * to OneConfig's {@code Position.setPosition(x, y, 1920, 1080)} with the HUD's size at zero, so
 * each placement is the HUD's anchor point: its left edge in a left-anchored column, its right
 * edge in a right-anchored one, its centre in a centre one; its top edge going down from the
 * top, its bottom edge going up from the bottom. OneConfig stores the distance from the anchor
 * in GUI pixels, so every step below is in GUI pixels too.
 *
 * <p>Rows: each row's pitch comes from the box metrics of the HUDs in it (scale, padding,
 * border), the HUDs this mod does not own (the partner mod's) from the selected style. A row of
 * only the partner's HUDs keeps its room when the partner is loaded and collapses when it is
 * not. Across a row, each bounded cell's width is its budget text plus padding at its scale,
 * then {@link #GAP}.</p>
 */
public final class LayoutPlanner {

    /** Unscaled space between two HUDs side by side, on top of the left one's budget. */
    public static final float GAP = 8f;

    private LayoutPlanner() {
    }

    /** A HUD's box at its live (or the style's) settings, in unscaled pixels where noted. */
    public static final class Metrics {
        public final float scale;
        /** Added to the text width: both paddings and borders with a background, brackets. */
        public final float extraW;
        /** Added to a row's height: both paddings and borders with a background. */
        public final float extraH;

        public Metrics(float scale, float extraW, float extraH) {
            this.scale = scale;
            this.extraW = extraW;
            this.extraH = extraH;
        }

        /** From OneConfig's BasicHud/SingleTextHud fields. */
        public static Metrics of(float scale, boolean background, float paddingX, float paddingY,
                                 boolean border, float borderSize, boolean brackets) {
            float w = brackets ? HudText.width("[]") : 0f;
            float h = 0f;
            if (background) {
                float b = border ? borderSize * 2f : 0f;
                w += paddingX * 2f + b;
                h += paddingY * 2f + b;
            }
            return new Metrics(scale, w, h);
        }
    }

    /** What the planner needs to know about the HUDs of the mod applying the layout. */
    public interface Host {
        /** Whether this mod has the HUD; any other name is the partner mod's. */
        boolean owns(String hud);

        /** Whether the partner mod is loaded (its rows keep their room). */
        boolean partnerLoaded();

        /** An owned HUD's live box metrics. */
        Metrics metrics(String hud);

        /** The selected style's box metrics, for the partner's HUDs. */
        Metrics styleMetrics();
    }

    /** One owned HUD's anchor point in 1080p reference coordinates. */
    public static final class Placement {
        public final String hud;
        public final float x;
        public final float y;

        Placement(String hud, float x, float y) {
            this.hud = hud;
            this.x = x;
            this.y = y;
        }

        @Override
        public String toString() {
            return hud + "@" + x + "," + y;
        }
    }

    /** The placements of the owned HUDs in {@code layout}, column by column. */
    public static List<Placement> plan(HudLayout layout, Host host) {
        List<Placement> out = new ArrayList<>();
        for (Column col : layout.columns) {
            Align align = Align.of(col.x);
            float cursor = col.anchorY;
            for (Row row : col.rows) {
                float pitch = 0f;
                boolean counted = false;
                for (Cell c : row.cells) {
                    Metrics m = metrics(host, c);
                    if (m != null) {
                        counted = true;
                        pitch = Math.max(pitch, (row.height + m.extraH + 2f) * m.scale);
                    }
                }
                if (!counted) {
                    // Every HUD in the row is the partner's and the partner is absent: no room.
                    continue;
                }
                int n = row.cells.size();
                float x = col.x;
                for (int k = 0; k < n; k++) {
                    // Right-anchored rows are laid out from their right end.
                    Cell c = row.cells.get(align == Align.RIGHT ? n - 1 - k : k);
                    Metrics m = metrics(host, c);
                    if (m == null) {
                        continue;
                    }
                    if (host.owns(c.hud)) {
                        out.add(new Placement(c.hud, x, cursor));
                    }
                    if (c.budget != null) {
                        float step = (HudText.width(c.budget) + m.extraW + GAP) * m.scale;
                        x += align == Align.RIGHT ? -step : step;
                    }
                }
                cursor += col.direction == Direction.UP ? -pitch : pitch;
            }
        }
        return out;
    }

    /** The cell's metrics, or null when it takes no room (the partner's, with the partner absent). */
    private static Metrics metrics(Host host, Cell c) {
        if (host.owns(c.hud)) {
            return host.metrics(c.hud);
        }
        return host.partnerLoaded() ? host.styleMetrics() : null;
    }
}
