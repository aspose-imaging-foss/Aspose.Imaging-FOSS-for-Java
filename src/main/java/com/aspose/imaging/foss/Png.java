package com.aspose.imaging.foss;

import java.io.IOException;
import java.io.InputStream;
import java.util.function.BooleanSupplier;
import static com.aspose.imaging.foss.Binary.*;
import static com.aspose.imaging.foss.ImageInfo.positive;

final class Png {
    private Png() {}

    static ImageInfo probe(byte[] header, InputStream tail, BooleanSupplier cancel) throws IOException {
        if (header.length < 25 || u32(header, 8, true) != 13 || !matches(header, 12, "IHDR")) {
            return new ImageInfo(ImageFormat.PNG);
        }
        // The first chunk after IHDR starts at byte 33.
        Integer frames = header.length < 33 ? null : frameCount(fromOffset(header, 33, tail), cancel);
        return new ImageInfo(ImageFormat.PNG, positive(u32(header, 16, true)), positive(u32(header, 20, true)),
                positive(header[24] & 255), frames);
    }

    private static Integer frameCount(InputStream input, BooleanSupplier cancel) throws IOException {
        while (true) {
            byte[] chunk = read(input, 8, cancel);
            if (chunk.length < 8 || matches(chunk, 4, "IEND")) return null;
            if (matches(chunk, 4, "IDAT")) return 1;
            long length = u32(chunk, 0, true);
            if (matches(chunk, 4, "acTL")) {
                if (length != 8) return null;
                byte[] data = read(input, 12, cancel); // Frame count, play count and CRC.
                return data.length == 12 ? positive(u32(data, 0, true)) : null;
            }
            if (!skip(input, length + 4, cancel)) return null;
        }
    }
}
