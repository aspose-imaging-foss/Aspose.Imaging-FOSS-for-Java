package com.aspose.imaging.foss;

import java.io.IOException;
import java.io.InputStream;
import java.util.function.BooleanSupplier;
import static com.aspose.imaging.foss.Binary.*;
import static com.aspose.imaging.foss.ImageInfo.positive;

final class Jpeg {
    private Jpeg() {}

    private static int nextMarker(InputStream input, BooleanSupplier cancel) throws IOException {
        int value;
        do {
            check(cancel);
            value = input.read();
            if (value < 0) return -1;
        } while (value != 0xff);
        do {
            check(cancel);
            value = input.read();
        } while (value == 0xff);
        return value;
    }

    static ImageInfo probe(InputStream input, BooleanSupplier cancel) throws IOException {
        int marker;
        while ((marker = nextMarker(input, cancel)) >= 0) {
            if (marker == 0x01 || (marker >= 0xd0 && marker <= 0xd9)) continue;
            byte[] field = read(input, 2, cancel);
            if (field.length < 2) break;
            int length = u16(field, 0, true);
            if (length < 2 || marker == 0xda) break;
            if (marker >= 0xc0 && marker <= 0xcf && marker != 0xc4 && marker != 0xc8 && marker != 0xcc) {
                byte[] frame = read(input, 5, cancel);
                if (frame.length < 5) break;
                return new ImageInfo(ImageFormat.JPEG, positive(u16(frame, 3, true)),
                        positive(u16(frame, 1, true)), positive(frame[0] & 255), 1);
            }
            if (!skip(input, length - 2, cancel)) break;
        }
        return new ImageInfo(ImageFormat.JPEG);
    }
}
