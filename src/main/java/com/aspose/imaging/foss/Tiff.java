package com.aspose.imaging.foss;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import static com.aspose.imaging.foss.Binary.*;

final class Tiff {
    @FunctionalInterface
    interface Source {
        byte[] readAt(long offset, int size) throws IOException;
    }

    private Tiff() {}

    static Source array(byte[] bytes) {
        return (offset, size) -> offset >= bytes.length ? new byte[0]
                : Arrays.copyOfRange(bytes, (int) offset, (int) Math.min(offset + size, bytes.length));
    }

    static Source channel(SeekableByteChannel channel, InputStream in, BooleanSupplier cancel) {
        return (offset, size) -> {
            check(cancel);
            if (offset >= channel.size()) return new byte[0];
            channel.position(offset);
            return read(in, size, cancel);
        };
    }

    static ImageInfo fromStream(byte[] prefix, InputStream in, BooleanSupplier cancel) throws IOException {
        // IFDs and sample arrays may point backwards. Keep large forward-only inputs off the heap.
        Path temp = Files.createTempFile("imaging-tiff-", ".tmp");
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
                return probe(prefix, channel(file, java.nio.channels.Channels.newInputStream(file), cancel), cancel);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static ImageInfo probe(byte[] header, Source source, BooleanSupplier cancel) throws IOException {
        boolean big = header[0] == 'M';
        long offset = u32(Arrays.copyOf(header, 8), 4, big);
        Set<Long> visited = new HashSet<>();
        Integer width = null, height = null, depth = null;
        while (offset != 0 && visited.size() < 65536 && !visited.contains(offset)) {
            check(cancel);
            byte[] countField = source.readAt(offset, 2);
            if (countField.length != 2) break;
            visited.add(offset);
            int count = u16(countField, 0, big);
            long entries = offset + 2;
            if (visited.size() == 1) {
                for (int i = 0; i < count; i++) {
                    check(cancel);
                    byte[] entry = source.readAt(entries + 12L * i, 12);
                    if (entry.length < 12) break;
                    switch (u16(entry, 0, big)) {
                        case 256 -> width = firstValue(entry, source, big);
                        case 257 -> height = firstValue(entry, source, big);
                        case 258 -> depth = firstValue(entry, source, big);
                    }
                }
            }
            byte[] next = source.readAt(entries + 12L * count, 4);
            if (next.length != 4) break;
            offset = u32(next, 0, big);
        }
        return new ImageInfo(ImageFormat.TIFF, width, height, depth, ImageInfo.positive(visited.size()));
    }

    private static Integer firstValue(byte[] entry, Source source, boolean big) throws IOException {
        int size = switch (u16(entry, 2, big)) {
            case 3 -> 2; // SHORT
            case 4 -> 4; // LONG
            default -> 0;
        };
        long count = u32(entry, 4, big);
        if (size == 0 || count == 0) return null;
        int pos = 8;
        if (count * size > 4) {
            entry = source.readAt(u32(entry, pos, big), size);
            if (entry.length != size) return null;
            pos = 0;
        }
        return ImageInfo.positive(size == 2 ? u16(entry, pos, big) : u32(entry, pos, big));
    }
}
