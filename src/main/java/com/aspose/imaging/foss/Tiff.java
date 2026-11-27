package com.aspose.imaging.foss;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import static com.aspose.imaging.foss.Binary.*;

final class Tiff {
    private Tiff() {}

    static ImageInfo probe(byte[] header, RandomInput source, BooleanSupplier cancel) throws IOException {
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

    private static Integer firstValue(byte[] entry, RandomInput source, boolean big) throws IOException {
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
