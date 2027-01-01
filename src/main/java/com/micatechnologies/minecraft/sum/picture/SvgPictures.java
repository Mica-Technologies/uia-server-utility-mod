package com.micatechnologies.minecraft.sum.picture;

import com.github.weisj.jsvg.SVGDocument;
import com.github.weisj.jsvg.parser.LoaderContext;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.parser.resources.ResourcePolicy;
import com.github.weisj.jsvg.view.FloatSize;
import com.github.weisj.jsvg.view.ViewBox;
import com.micatechnologies.minecraft.sum.picture.PictureDecoder.PictureException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Draws an SVG into a bitmap, once, when it is loaded. From there on it is a picture like any other.
 *
 * <p>The document comes from wherever a player's link points, so it is treated as hostile: nothing
 * outside it is loaded (images, style sheets and fonts by address are ignored; images embedded as
 * {@code data:} still work), scripts are never run because the library has no script engine, and
 * documents that declare XML entities are refused, which is how a tiny file is made to expand to
 * gigabytes or to read local files. The library's own limits cap nesting and path counts.
 */
final class SvgPictures {

    /** Long edge of the bitmap. An SVG has no pixels of its own, so its stated size is ignored. */
    static final int LONG_EDGE = 1024;

    private SvgPictures() {}

    static BufferedImage render(byte[] data) throws PictureException {
        // ISO-8859-1 maps every byte to a character, so this finds the keyword in any ASCII-based
        // encoding without needing to know which one the document uses.
        if (new String(data, StandardCharsets.ISO_8859_1).toUpperCase(Locale.ROOT).contains("<!ENTITY")) {
            throw new PictureException("This SVG uses XML entities, which picture frames don't allow. "
                + "Re-export it as plain SVG.");
        }
        LoaderContext context = LoaderContext.builder()
            .externalResourcePolicy(ResourcePolicy.DENY_EXTERNAL)
            .build();
        SVGDocument svg;
        try {
            svg = new SVGLoader().load(new ByteArrayInputStream(data), null, context);
        } catch (Exception | StackOverflowError e) {
            throw new PictureException("The SVG couldn't be read (" + e.getClass().getSimpleName() + ").");
        }
        if (svg == null) {
            throw new PictureException("The SVG couldn't be read.");
        }
        FloatSize size = svg.size();
        if (!(size.width > 0f) || !(size.height > 0f)
            || Float.isInfinite(size.width) || Float.isInfinite(size.height)) {
            throw new PictureException("The SVG doesn't say how large it is (no viewBox, width or height).");
        }
        double scale = LONG_EDGE / (double) Math.max(size.width, size.height);
        int w = Math.max(1, (int) Math.round(size.width * scale));
        int h = Math.max(1, (int) Math.round(size.height * scale));

        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            svg.render((java.awt.Component) null, g, new ViewBox(w, h));
        } catch (StackOverflowError e) {
            throw new PictureException("The SVG is too complicated to draw.");
        } finally {
            g.dispose();
        }
        return out;
    }
}
