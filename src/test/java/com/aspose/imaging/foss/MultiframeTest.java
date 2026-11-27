package com.aspose.imaging.foss;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MultiframeTest extends ProbeInputs {
    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] block(String kind, byte[] data, ByteOrder order) {
        return ByteBuffer.allocate(8 + data.length + (data.length & 1)).order(order)
                .put(ascii(kind)).putInt(data.length).put(data).array();
    }

    private static byte[] riff(String kind, byte[] data) {
        return block(kind, data, ByteOrder.LITTLE_ENDIAN);
    }

    private static byte[] iff(String kind, byte[] data) {
        return block(kind, data, ByteOrder.BIG_ENDIAN);
    }

    private static byte[] webp(byte[]... chunks) {
        return riff("RIFF", join(ascii("WEBP"), join(chunks)));
    }

    private static byte[] document(byte[]... chunks) {
        return join(ascii("AT&T"), iff("FORM", join(ascii("DJVM"), join(chunks))));
    }

    private static byte[] page(int width, int height) {
        byte[] dimensions = ByteBuffer.allocate(4).putShort((short) width).putShort((short) height).array();
        return iff("FORM", join(ascii("DJVU"), iff("INFO", dimensions)));
    }

    @Test
    void gifSkipsColorTablesAndSubBlocks() throws IOException {
        byte[] screen = join(ascii("GIF89a"), hex("2800 1400 800000"), new byte[6],
                hex("21feff"), new byte[255], hex("00"));
        byte[] frame = join(hex("2c 0000 0000 0300 0300 80"), ascii(";,!,;!"), hex("02 03 2c213b 00"));
        checkInputs(join(screen, frame, frame, hex("3b"), frame), new ImageInfo(ImageFormat.GIF, 40, 20, null, 2));
        checkInputs(join(screen, Arrays.copyOf(frame, 9)), new ImageInfo(ImageFormat.GIF, 40, 20, null, null));
        checkInputs(join(screen, Arrays.copyOf(frame, 10)), new ImageInfo(ImageFormat.GIF, 40, 20, null, 1));
        checkInputs(Arrays.copyOf(screen, 12), new ImageInfo(ImageFormat.GIF));
    }

    @Test
    void webpStaticHeaders() throws IOException {
        var expected = new ImageInfo(ImageFormat.WEBP, 32, 16, null, 1);
        checkInputs(webp(riff("VP8 ", hex("000000 9d012a 20c0 10c0"))), expected);
        checkInputs(webp(riff("VP8L", hex("2f 1fc00300"))), expected);
        checkInputs(webp(riff("VP8X", hex("00000000 1f0000 0f0000"))), expected);
        checkInputs(webp(riff("VP8 ", new byte[10])), new ImageInfo(ImageFormat.WEBP));
    }

    @Test
    void webpAnimationRespectsChunkOrderingAndContainerLength() throws IOException {
        byte[] canvas = riff("VP8X", hex("02000000 000000 000000"));
        byte[] anim = riff("ANIM", new byte[6]);
        byte[] frame = riff("ANMF", new byte[24]);
        byte[] metadata = riff("XMP ", new byte[211]);
        var two = new ImageInfo(ImageFormat.WEBP, 1, 1, null, 2);
        var unknown = new ImageInfo(ImageFormat.WEBP, 1, 1, null, null);
        byte[] full = webp(canvas, anim, frame, metadata, frame);
        checkInputs(join(full, frame), two);
        checkInputs(Arrays.copyOf(full, full.length - 1), unknown);
        checkInputs(webp(canvas, frame, anim), unknown);
        checkInputs(webp(canvas, anim, frame, anim), unknown);
        checkInputs(webp(canvas, anim, riff("ANMF", new byte[23])), unknown);
        try (InputStream sample = getClass().getResourceAsStream("/animation.webp")) {
            assertNotNull(sample);
            checkInputs(sample.readAllBytes(), new ImageInfo(ImageFormat.WEBP, 12, 7, null, 3));
        }
    }

    @Test
    void icoZeroDimensionsAndOptionalDepth() throws IOException {
        byte[] header = hex("0000 0100 0400 00100000 0100 2000");
        checkInputs(header, new ImageInfo(ImageFormat.ICO, 256, 16, 32, 4));
        checkInputs(Arrays.copyOf(header, 13), new ImageInfo(ImageFormat.ICO));
        header[6] = 12;
        header[7] = header[12] = 0;
        checkInputs(header, new ImageInfo(ImageFormat.ICO, 12, 256, null, 4));
        header[4] = 0;
        checkInputs(header, new ImageInfo(ImageFormat.ICO));
    }

    @Test
    void djvuBundledPagesExcludeSharedComponents() throws IOException {
        byte[] directory = iff("DIRM", hex("800003"));
        byte[] dictionary = iff("FORM", join(ascii("DJVI"), new byte[141]));
        byte[] first = page(72, 48);
        byte[] full = document(directory, dictionary, first, page(90, 60));
        var dimensionsOnly = new ImageInfo(ImageFormat.DJVU, 72, 48, null, null);
        checkInputs(join(ascii("AT&T"), first), new ImageInfo(ImageFormat.DJVU, 72, 48, null, 1));
        checkInputs(join(full, page(1, 1)), new ImageInfo(ImageFormat.DJVU, 72, 48, null, 2));
        checkInputs(Arrays.copyOf(full, full.length - 1), dimensionsOnly);
        checkInputs(document(iff("DIRM", hex("01")), first), dimensionsOnly);
        checkInputs(document(directory, dictionary), new ImageInfo(ImageFormat.DJVU));
    }
}
