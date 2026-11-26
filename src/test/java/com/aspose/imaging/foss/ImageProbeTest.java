package com.aspose.imaging.foss;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class ImageProbeTest {
    @TempDir Path directory;

    @ParameterizedTest
    @CsvSource({
        "PNG,89504e470d0a1a0a", "JPEG,ffd8ff", "GIF,474946383961",
        "BMP,424d00000000000000000000000028000000", "WEBP,524946460000000057454250",
        "ICO,00000100", "TIFF,4d4d002a", "PSD,38425053", "WMF,010009000003",
        "DJVU,41542654464f524d", "AVIF,00000014667479706d6966310000000061766966",
        "HEIC,0000001466747970686569630000000061766966", "UNKNOWN,424d"
    })
    void signatures(ImageFormat format, String hex) throws IOException {
        byte[] data = HexFormat.of().parseHex(hex);
        assertEquals(format, ImageProbe.detectFormat(data));
        assertEquals(format, ImageProbe.probe(shortReads(data)).format());
    }

    @Test
    void signatureWindowAndInputPosition() throws IOException {
        byte[] data = new byte[300];
        System.arraycopy("DICM".getBytes(StandardCharsets.US_ASCII), 0, data, 128, 4);
        InputStream in = shortReads(data);
        assertEquals(ImageFormat.DICOM, ImageProbe.detectFormat(in));
        assertEquals(168, in.available());
        data[0] = 1;
        System.arraycopy(" EMF".getBytes(StandardCharsets.US_ASCII), 0, data, 40, 4);
        assertEquals(ImageFormat.EMF, ImageProbe.detectFormat(data));

        Arrays.fill(data, (byte) 0);
        ByteBuffer.wrap(data).putInt(300).put("ftypisom".getBytes(StandardCharsets.US_ASCII));
        System.arraycopy("avif".getBytes(StandardCharsets.US_ASCII), 0, data, 132, 4);
        assertEquals(ImageFormat.UNKNOWN, ImageProbe.detectFormat(data));
    }

    private static InputStream shortReads(byte[] data) {
        return new FilterInputStream(new ByteArrayInputStream(data)) {
            @Override public int read(byte[] b, int off, int len) throws IOException {
                return super.read(b, off, Math.min(len, 3));
            }
            @Override public boolean markSupported() { return false; }
            @Override public void close() { fail("Closed caller-owned stream"); }
        };
    }

    private static byte[] tiff(ByteOrder order, int next) {
        ByteBuffer b = ByteBuffer.allocate(154).order(order);
        b.putShort((short) (order == ByteOrder.BIG_ENDIAN ? 0x4d4d : 0x4949)).putShort((short) 42).putInt(32);
        b.position(8);
        b.putShort((short) 0).putInt(next);
        b.position(32);
        b.putShort((short) 3);
        b.putShort((short) 256).putShort((short) 4).putInt(1).putInt(1024);
        b.putShort((short) 257).putShort((short) 3).putInt(1).putShort((short) 512).putShort((short) 0);
        b.putShort((short) 258).putShort((short) 3).putInt(3).putInt(148);
        b.putInt(8); // The second IFD precedes the first one in the file.
        b.position(148);
        b.putShort((short) 12).putShort((short) 12).putShort((short) 12);
        return b.array();
    }

    @Test
    void tiffDirectoriesAndOutOfLineSamples() throws IOException {
        for (ByteOrder order : new ByteOrder[]{ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN}) {
            byte[] data = tiff(order, 32); // Link back to the first page.
            ImageInfo expected = new ImageInfo(ImageFormat.TIFF, 1024, 512, 12, 2);
            assertEquals(expected, ImageProbe.probe(data));
            assertEquals(expected, ImageProbe.probe(shortReads(data)));
            Path path = directory.resolve("pages.tif");
            Files.write(path, data);
            assertEquals(expected, ImageProbe.probe(path));
            try (SeekableByteChannel channel = Files.newByteChannel(path)) {
                channel.position(100);
                assertEquals(expected, ImageProbe.probe(channel));
                assertTrue(channel.isOpen());
            }
            assertEquals(new ImageInfo(ImageFormat.TIFF, 1024, 512, null, 2),
                    ImageProbe.probe(Arrays.copyOf(data, 148)));
        }
    }

    private static byte[] dicom(String syntax) {
        ByteBuffer b = ByteBuffer.allocate(256).order(ByteOrder.LITTLE_ENDIAN);
        b.position(128);
        b.put("DICM".getBytes(StandardCharsets.US_ASCII));
        byte[] uid = syntax.getBytes(StandardCharsets.US_ASCII);
        b.putShort((short) 2).putShort((short) 16).put((byte) 'U').put((byte) 'I');
        b.putShort((short) (uid.length + uid.length % 2)).put(uid);
        if (uid.length % 2 != 0) b.put((byte) 0);
        if (syntax.equals("1.2.840.10008.1.2.2")) b.order(ByteOrder.BIG_ENDIAN);
        int[][] fields = {{16, 257}, {17, 513}, {256, 16}};
        for (int[] field : fields) {
            b.putShort((short) 40).putShort((short) field[0]);
            if (syntax.equals("1.2.840.10008.1.2")) b.putInt(2);
            else b.put((byte) 'U').put((byte) 'S').putShort((short) 2);
            b.putShort((short) field[1]);
        }
        return Arrays.copyOf(b.array(), b.position());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.2.840.10008.1.2", "1.2.840.10008.1.2.1", "1.2.840.10008.1.2.2", "1.2.840.10008.1.2.4.50"})
    void dicomTransferSyntaxes(String syntax) throws IOException {
        byte[] data = dicom(syntax);
        ImageInfo info = new ImageInfo(ImageFormat.DICOM, 513, 257, 16, null);
        assertEquals(info, ImageProbe.probe(shortReads(data)));
        assertEquals(info, ImageProbe.probeAsync(shortReads(data), Runnable::run, () -> false).toCompletableFuture().join());
        assertEquals(new ImageInfo(ImageFormat.DICOM, 513, 257, null, null),
                ImageProbe.probe(Arrays.copyOf(data, data.length - 1)));
    }

    @Test
    void preCancelledChannelIsUntouched() throws IOException {
        Path path = Files.write(directory.resolve("sample.dcm"), dicom("1.2.840.10008.1.2"));
        try (SeekableByteChannel channel = Files.newByteChannel(path)) {
            channel.position(17);
            var result = ImageProbe.probeAsync(channel, Runnable::run, () -> true);
            var error = assertThrows(CompletionException.class, () -> result.toCompletableFuture().join());
            assertInstanceOf(CancellationException.class, error.getCause());
            assertEquals(17, channel.position());
            assertTrue(channel.isOpen());
        }
    }

    @Test
    void cancellationWaitsForActiveDicomRead() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var cancelled = new AtomicBoolean();
        var stream = new ByteArrayInputStream(dicom("1.2.840.10008.1.2")) {
            @Override public int read(byte[] b, int off, int len) {
                if (pos == 132) {
                    started.countDown();
                    try {
                        if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Timed out");
                    } catch (InterruptedException e) {
                        throw new AssertionError("Probe interrupted caller-owned input", e);
                    }
                }
                return super.read(b, off, len);
            }
            @Override public void close() { fail("Closed caller-owned stream"); }
        };
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            var result = ImageProbe.probeAsync(stream, executor, cancelled::get).toCompletableFuture();
            assertTrue(started.await(5, TimeUnit.SECONDS));
            cancelled.set(true);
            assertFalse(result.isDone());
            release.countDown();
            var error = assertThrows(ExecutionException.class, () -> result.get(5, TimeUnit.SECONDS));
            assertInstanceOf(CancellationException.class, error.getCause());
            assertEquals('U', stream.read()); // No reader advanced past the first tag after cancellation.
        } finally {
            release.countDown();
            executor.shutdown();
        }
    }
}
