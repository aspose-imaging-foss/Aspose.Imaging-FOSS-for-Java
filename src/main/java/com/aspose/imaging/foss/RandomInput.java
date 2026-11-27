package com.aspose.imaging.foss;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.function.BooleanSupplier;
import static com.aspose.imaging.foss.Binary.*;

interface RandomInput {
    long length() throws IOException;
    byte[] readAt(long offset, int size) throws IOException;

    @FunctionalInterface
    interface Parser {
        ImageInfo probe(byte[] header, RandomInput source, BooleanSupplier cancel) throws IOException;
    }

    static RandomInput array(byte[] bytes) {
        return new RandomInput() {
            public long length() { return bytes.length; }

            public byte[] readAt(long offset, int size) {
                if (offset >= bytes.length) return new byte[0];
                return Arrays.copyOfRange(bytes, (int) offset, (int) Math.min(offset + size, bytes.length));
            }
        };
    }

    static RandomInput channel(SeekableByteChannel channel, InputStream in, BooleanSupplier cancel) {
        return new RandomInput() {
            public long length() throws IOException {
                check(cancel);
                return channel.size();
            }

            public byte[] readAt(long offset, int size) throws IOException {
                if (offset >= length()) return new byte[0];
                channel.position(offset);
                return read(in, size, cancel);
            }
        };
    }

    static ImageInfo fromStream(byte[] prefix, InputStream in, BooleanSupplier cancel, Parser parser) throws IOException {
        // Containers may refer to data at earlier offsets. Keep large forward-only inputs off the heap.
        Path temp = Files.createTempFile("imaging-probe-", ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(temp)) {
                out.write(prefix);
                byte[] buffer = new byte[65536];
                while (true) {
                    check(cancel);
                    int n = in.read(buffer);
                    check(cancel);
                    if (n < 0) break;
                    if (n == 0) throw new IOException("Stream made no progress");
                    out.write(buffer, 0, n);
                }
            }
            try (SeekableByteChannel file = Files.newByteChannel(temp)) {
                return parser.probe(prefix, channel(file, Channels.newInputStream(file), cancel), cancel);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
