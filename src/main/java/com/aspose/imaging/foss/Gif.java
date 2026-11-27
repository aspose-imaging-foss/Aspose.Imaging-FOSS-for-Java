package com.aspose.imaging.foss;

import java.io.IOException;
import java.io.InputStream;
import java.util.function.BooleanSupplier;
import static com.aspose.imaging.foss.Binary.*;
import static com.aspose.imaging.foss.ImageInfo.positive;

final class Gif {
    private Gif() {}

    private static boolean skipPalette(InputStream input, int flags, BooleanSupplier cancel) throws IOException {
        return (flags & 0x80) == 0 || skip(input, 3L * (2 << (flags & 7)), cancel);
    }

    static ImageInfo probe(byte[] prefix, InputStream tail, BooleanSupplier cancel) throws IOException {
        if (prefix.length < 13) return new ImageInfo(ImageFormat.GIF);
        InputStream input = fromOffset(prefix, 13, tail);
        int frames = 0;
        if (skipPalette(input, prefix[10], cancel)) frames = countFrames(input, cancel);
        return new ImageInfo(ImageFormat.GIF, positive(u16(prefix, 6, false)), positive(u16(prefix, 8, false)),
                null, positive(frames));
    }

    private static int countFrames(InputStream input, BooleanSupplier cancel) throws IOException {
        int frames = 0;
        while (true) {
            check(cancel);
            int block = input.read();
            if (block == 0x2c) {
                byte[] descriptor = read(input, 9, cancel);
                if (descriptor.length < 9) break;
                frames++;
                if (!skipPalette(input, descriptor[8], cancel)) break;
                if (!skip(input, 1, cancel)) break; // LZW minimum code size.
            } else if (block == 0x21) {
                if (!skip(input, 1, cancel)) break; // Extension label.
            } else {
                break;
            }
            // Both images and extensions carry length-prefixed sub-blocks.
            int size;
            do {
                check(cancel);
                size = input.read();
                if (size < 0 || !skip(input, size, cancel)) return frames;
            } while (size != 0);
        }
        return frames;
    }
}
