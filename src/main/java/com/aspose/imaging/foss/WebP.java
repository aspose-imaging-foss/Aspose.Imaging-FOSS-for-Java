package com.aspose.imaging.foss;

import java.io.IOException;
import java.io.InputStream;
import java.util.function.BooleanSupplier;
import static com.aspose.imaging.foss.Binary.*;
import static com.aspose.imaging.foss.ImageInfo.positive;

final class WebP {
    private WebP() {}

    static ImageInfo probe(byte[] header, InputStream tail, BooleanSupplier cancel) throws IOException {
        int width, height;
        Integer frames = 1;
        if (matches(header, 12, "VP8 ") && header.length >= 30 &&
                (header[23] & 255) == 0x9d && header[24] == 1 && header[25] == 0x2a) {
            width = u16(header, 26, false) & 0x3fff;
            height = u16(header, 28, false) & 0x3fff;
        } else if (matches(header, 12, "VP8L") && header.length >= 25 && header[20] == 0x2f) {
            long packed = u32(header, 21, false);
            width = (int) (packed & 0x3fff) + 1;
            height = (int) ((packed >>> 14) & 0x3fff) + 1;
        } else if (matches(header, 12, "VP8X") && header.length >= 30) {
            width = 1 + u16(header, 24, false) + ((header[26] & 255) << 16);
            height = 1 + u16(header, 27, false) + ((header[29] & 255) << 16);
            if ((header[20] & 2) != 0) {
                frames = countFrames(fromOffset(header, 30, tail), u32(header, 4, false),
                        u32(header, 16, false), cancel);
            }
        } else {
            return new ImageInfo(ImageFormat.WEBP);
        }
        return new ImageInfo(ImageFormat.WEBP, positive(width), positive(height), null, frames);
    }

    private static Integer countFrames(InputStream input, long riffSize, long vp8xSize, BooleanSupplier cancel)
            throws IOException {
        long padded = vp8xSize + (vp8xSize & 1);
        long remaining = riffSize - 12 - padded;
        if (vp8xSize < 10 || remaining < 0 || !skip(input, padded - 10, cancel)) return null;
        boolean hasAnimationHeader = false;
        int frames = 0;
        while (remaining > 0) {
            if (remaining < 8) return null;
            byte[] chunk = read(input, 8, cancel);
            if (chunk.length < 8) return null;
            long size = u32(chunk, 4, false);
            padded = size + (size & 1);
            remaining -= 8 + padded;
            if (remaining < 0) return null;
            if (matches(chunk, 0, "ANIM")) {
                if (hasAnimationHeader || size != 6) return null;
                hasAnimationHeader = true;
            } else if (matches(chunk, 0, "ANMF")) {
                if (!hasAnimationHeader || size < 24) return null;
                frames++;
            }
            // Some file streams can skip beyond EOF. Verify the physical end of RIFF.
            if (remaining == 0 && padded > 0) {
                if (!skip(input, padded - 1, cancel) || read(input, 1, cancel).length != 1) return null;
            } else if (!skip(input, padded, cancel)) return null;
        }
        return positive(frames);
    }
}
