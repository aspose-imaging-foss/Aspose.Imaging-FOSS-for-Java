package com.aspose.imaging.foss;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.function.BooleanSupplier;
import static com.aspose.imaging.foss.Binary.*;

final class Dicom {
    private static final Set<String> LONG_VR = Set.of("OB", "OW", "OF", "OD", "OL", "SQ", "UC", "UR", "UT", "UN");

    private Dicom() {}

    private static long length(InputStream in, boolean implicit, boolean big, BooleanSupplier cancel) throws IOException {
        byte[] field = read(in, 4, cancel);
        if (field.length != 4) return -1;
        if (!implicit) {
            String vr = new String(field, 0, 2, StandardCharsets.US_ASCII);
            if (!LONG_VR.contains(vr)) return u16(field, 2, big);
            field = read(in, 4, cancel);
            if (field.length != 4) return -1;
        }
        long value = u32(field, 0, big);
        return value == 0xffff_ffffL ? -1 : value;
    }

    private static boolean skip(InputStream in, long count, BooleanSupplier cancel) throws IOException {
        while (count > 0) {
            check(cancel);
            long skipped = in.skip(Math.min(count, 65536));
            if (skipped == 0) {
                if (read(in, 1, cancel).length == 0) return false;
                skipped = 1;
            }
            count -= skipped;
        }
        return true;
    }

    static ImageInfo probe(InputStream in, BooleanSupplier cancel) throws IOException {
        String syntax = "";
        byte[] tag = read(in, 4, cancel);
        while (tag.length == 4 && u16(tag, 0, false) == 2) {
            long n = length(in, false, false, cancel);
            if (n < 0) return new ImageInfo(ImageFormat.DICOM);
            if (u16(tag, 2, false) == 0x10) {
                if (n > 64) return new ImageInfo(ImageFormat.DICOM);
                byte[] uid = read(in, (int) n, cancel);
                if (uid.length != n) return new ImageInfo(ImageFormat.DICOM);
                int end = uid.length;
                while (end > 0 && (uid[end - 1] == 0 || uid[end - 1] == ' ')) end--;
                syntax = new String(uid, 0, end, StandardCharsets.US_ASCII);
            } else if (!skip(in, n, cancel)) {
                return new ImageInfo(ImageFormat.DICOM);
            }
            tag = read(in, 4, cancel);
        }
        boolean implicit = syntax.equals("1.2.840.10008.1.2");
        boolean big = syntax.equals("1.2.840.10008.1.2.2");
        int rows = -1, columns = -1, bits = -1;
        for (int i = 0; i < 100_000; i++) {
            if (i > 0) tag = read(in, 4, cancel);
            if (tag.length < 4) break;
            int group = u16(tag, 0, big), element = u16(tag, 2, big);
            if (group == 0x7fe0 && element == 0x10) break;
            long n = length(in, implicit, big, cancel);
            if (n < 0) break;
            if (group == 0x28 && n == 2 && (element == 0x10 || element == 0x11 || element == 0x100)) {
                byte[] value = read(in, 2, cancel);
                if (value.length < 2) break;
                int number = u16(value, 0, big);
                switch (element) {
                    case 0x10 -> rows = number;
                    case 0x11 -> columns = number;
                    case 0x100 -> bits = number;
                }
                if (rows >= 0 && columns >= 0 && bits >= 0) break;
            } else if (!skip(in, n, cancel)) break;
        }
        return new ImageInfo(ImageFormat.DICOM, ImageInfo.positive(columns), ImageInfo.positive(rows),
                ImageInfo.positive(bits), null);
    }
}
