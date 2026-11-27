package com.aspose.imaging.foss;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class HeaderMetadataTest {
    @TempDir Path dir;

    private static byte[] hex(String text) {
        return HexFormat.of().parseHex(text.replace(" ", ""));
    }

    private static byte[] join(byte[]... parts) {
        var bytes = new ByteArrayOutputStream();
        for (byte[] part : parts) bytes.writeBytes(part);
        return bytes.toByteArray();
    }

    private static final byte[] IHDR = hex("89504e470d0a1a0a 0000000d 49484452 00000017 0000000b 0802000000 00000000");
    private static final byte[] CONTROL = hex("00000008 6163544c 00000017 00000007 00000000");
    private static final byte[] IDAT = hex("00000000 49444154");

    private void checkInputs(byte[] data, ImageInfo expected) throws IOException {
        assertEquals(expected, ImageProbe.probe(data));
        Path path = Files.write(dir.resolve("input.bin"), data);
        assertEquals(expected, ImageProbe.probe(path));
        try (SeekableByteChannel ch = Files.newByteChannel(path)) {
            ch.position(data.length);
            assertEquals(expected, ImageProbe.probeAsync(ch, Runnable::run, () -> false).toCompletableFuture().join());
            assertTrue(ch.isOpen());
        }
        InputStream stream = new FilterInputStream(new ByteArrayInputStream(data)) {
            @Override public int read(byte[] b, int off, int len) throws IOException {
                return super.read(b, off, Math.min(len, 3));
            }
            @Override public long skip(long count) { return 0; }
            @Override public boolean markSupported() { return false; }
            @Override public void close() { fail("Closed the caller's stream"); }
        };
        assertEquals(expected, ImageProbe.probeAsync(stream, Runnable::run, () -> false).toCompletableFuture().join());
    }

    @Test
    void pngFrameCountAndPartialHeaders() throws IOException {
        var staticImage = new ImageInfo(ImageFormat.PNG, 23, 11, 8, 1);
        var unknownFrames = new ImageInfo(ImageFormat.PNG, 23, 11, 8, null);
        checkInputs(join(IHDR, IDAT, CONTROL), staticImage);
        checkInputs(Arrays.copyOf(IHDR, 25), unknownFrames);
        checkInputs(Arrays.copyOf(IHDR, 24), new ImageInfo(ImageFormat.PNG));
        byte[] wrongChunk = IHDR.clone();
        wrongChunk[12] = 'X';
        checkInputs(wrongChunk, new ImageInfo(ImageFormat.PNG));
        checkInputs(join(IHDR, Arrays.copyOf(CONTROL, 19)), unknownFrames);
        byte[] invalidCount = CONTROL.clone();
        invalidCount[8] = (byte) 0x80;
        checkInputs(join(IHDR, invalidCount), unknownFrames);
        try (InputStream fixture = getClass().getResourceAsStream("/animation.png")) {
            assertNotNull(fixture);
            checkInputs(fixture.readAllBytes(), new ImageInfo(ImageFormat.PNG, 12, 7, 8, 2));
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {80, 86, 87, 88, 300})
    void apngChunkAcrossSignatureWindow(int size) throws IOException {
        byte[] ancillary = ByteBuffer.allocate(12 + size).putInt(size).putInt(0x74455874).array();
        checkInputs(join(IHDR, ancillary, CONTROL), new ImageInfo(ImageFormat.PNG, 23, 11, 8, 23));
    }

    @ParameterizedTest
    @ValueSource(ints = {125, 300})
    void jpegMarkersAcrossSignatureWindow(int padding) throws IOException {
        byte[] app = ByteBuffer.allocate(padding + 6).put(hex("ffd8 ffe1")).putShort((short) (padding + 2)).array();
        byte[] sof = hex("ffffd1 ff01 ffc4 0004 ffc0 ffc2 0007 0c 0000 0400");
        checkInputs(join(app, sof), new ImageInfo(ImageFormat.JPEG, 1024, null, 12, 1));
        checkInputs(join(app, Arrays.copyOf(sof, sof.length - 1)), new ImageInfo(ImageFormat.JPEG));
        checkInputs(join(app, hex("ffda0002"), sof), new ImageInfo(ImageFormat.JPEG));
        checkInputs(join(app, hex("ffe10001"), sof), new ImageInfo(ImageFormat.JPEG));
    }

    @ParameterizedTest
    @ValueSource(ints = {12, 16, 40, 52, 56, 64, 108, 124})
    void bmpDibVariants(int dib) throws IOException {
        ByteBuffer b = ByteBuffer.allocate(dib == 12 ? 26 : 30).order(ByteOrder.LITTLE_ENDIAN);
        b.put((byte) 'B').put((byte) 'M').position(14);
        b.putInt(dib);
        if (dib == 12) b.putShort((short) 300).putShort((short) 200);
        else b.putInt(300).putInt(-200);
        b.putShort((short) 1).putShort((short) 24);
        checkInputs(b.array(), new ImageInfo(ImageFormat.BMP, 300, 200, 24, 1));
        checkInputs(Arrays.copyOf(b.array(), b.capacity() - 1), new ImageInfo(ImageFormat.BMP));
        if (dib != 12) {
            b.putInt(18, -1).putInt(22, Integer.MIN_VALUE).putShort(28, (short) 0);
            checkInputs(b.array(), new ImageInfo(ImageFormat.BMP, null, null, null, 1));
        }
    }

    @Test
    void psdReadsBigEndianDimensions() throws IOException {
        byte[] data = hex("38425053 0001 000000000000 0003 00000190 000001f4 0010");
        checkInputs(data, new ImageInfo(ImageFormat.PSD, 500, 400, 16, 1));
        checkInputs(Arrays.copyOf(data, 23), new ImageInfo(ImageFormat.PSD));
        data[18] = (byte) 0x80;
        checkInputs(data, new ImageInfo(ImageFormat.PSD, null, 400, 16, 1));
    }

    @Test
    void emfInclusiveBounds() throws IOException {
        ByteBuffer b = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0, 1).putInt(40, 0x464d4520);
        b.position(8);
        b.putInt(-5).putInt(-7).putInt(4).putInt(-7);
        checkInputs(b.array(), new ImageInfo(ImageFormat.EMF, 10, 1, null, 1));
        b.putInt(8, Integer.MIN_VALUE).putInt(16, Integer.MAX_VALUE).putInt(20, -8);
        checkInputs(b.array(), new ImageInfo(ImageFormat.EMF, null, null, null, 1));
    }

    @Test
    void wmfAt96Dpi() throws IOException {
        byte[] data = hex("9ac6cdd7 0000 b80b dc05 0000 0000 a005");
        checkInputs(data, new ImageInfo(ImageFormat.WMF, 200, 100, null, 1));
        data[14] = data[15] = 0;
        checkInputs(data, new ImageInfo(ImageFormat.WMF));
        checkInputs(hex("010009000003 00000000000000000000"), new ImageInfo(ImageFormat.WMF));
    }

    @Test
    void cancellationDuringAncillaryChunkSkip() {
        var cancel = new AtomicBoolean();
        byte[] ancillary = ByteBuffer.allocate(312).putInt(300).putInt(0x74455874).array();
        InputStream input = new ByteArrayInputStream(join(IHDR, ancillary, CONTROL)) {
            @Override public long skip(long n) {
                cancel.set(true);
                return super.skip(n);
            }
        };
        var task = ImageProbe.probeAsync(input, Runnable::run, cancel::get).toCompletableFuture();
        assertInstanceOf(CancellationException.class, assertThrows(CompletionException.class, task::join).getCause());
    }
}
