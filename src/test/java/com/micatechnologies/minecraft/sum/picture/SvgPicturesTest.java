package com.micatechnologies.minecraft.sum.picture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.micatechnologies.minecraft.sum.picture.PictureDecoder.Decoded;
import com.micatechnologies.minecraft.sum.picture.PictureDecoder.PictureException;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SvgPicturesTest {

    private static final String NS = "xmlns='http://www.w3.org/2000/svg' xmlns:xlink='http://www.w3.org/1999/xlink'";

    private static Decoded decode(String svg) throws PictureException {
        return PictureDecoder.decode(svg.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void drawsAtAFixedSizeKeepingTheShapeAndTransparency() throws PictureException {
        Decoded d = decode("<svg " + NS + " viewBox='0 0 20 10'><rect width='10' height='10' fill='#ff0000'/></svg>");
        assertEquals(1024, d.width);
        assertEquals(512, d.height);
        assertEquals(0xFFFF0000, d.frames.get(0).getRGB(256, 256));
        assertEquals(0, d.frames.get(0).getRGB(768, 256) >>> 24, "nothing drawn there, so see-through");
    }

    @Test
    void aLongCommentBeforeTheSvgTagIsStillAnSvg() throws PictureException {
        StringBuilder licence = new StringBuilder("<?xml version='1.0'?><!-- ");
        for (int i = 0; i < 100; i++) licence.append("licence text ");
        assertEquals(1024, decode(licence + "--><svg " + NS + " width='5' height='5'></svg>").width);
    }

    @Test
    void aWebPageWithAnInlineSvgIsAWebPage() {
        assertEquals(PictureDecoder.Format.HTML, PictureDecoder.sniff(
            "<html><body><svg></svg>".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void entitiesAreRefused() {
        PictureException e = assertThrows(PictureException.class, () -> decode(
            "<!DOCTYPE svg [<!ENTITY a 'b'>]><svg " + NS + " viewBox='0 0 1 1'><text>&a;</text></svg>"));
        assertTrue(e.getMessage().contains("entities"));
    }

    @Test
    void nothingOutsideTheDocumentIsEverFetched() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            hits.incrementAndGet();
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.start();
        try {
            String at = "http://127.0.0.1:" + server.getAddress().getPort();
            decode("<?xml-stylesheet href='" + at + "/a.css'?><!DOCTYPE svg PUBLIC 'x' '" + at + "/b.dtd'>"
                + "<svg " + NS + " viewBox='0 0 10 10'><style>@import url('" + at + "/c.css');"
                + "@font-face{font-family:f;src:url('" + at + "/d.ttf')}</style>"
                + "<image width='5' height='5' xlink:href='" + at + "/e.png'/>"
                + "<image width='5' height='5' href='" + at + "/f.svg'/>"
                + "<use href='" + at + "/g.svg#x'/><text font-family='f' y='5'>hi</text></svg>");
        } finally {
            server.stop(0);
        }
        assertEquals(0, hits.get());
    }
}
