package com.aspose.imaging.foss;

import java.io.*;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

abstract class ProbeInputs {
    @TempDir Path dir;

    static byte[] hex(String text) {
        return HexFormat.of().parseHex(text.replace(" ", ""));
    }

    static byte[] join(byte[]... parts) {
        var bytes = new ByteArrayOutputStream();
        for (byte[] part : parts) bytes.writeBytes(part);
        return bytes.toByteArray();
    }

    void checkInputs(byte[] data, ImageInfo expected) throws IOException {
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
}
