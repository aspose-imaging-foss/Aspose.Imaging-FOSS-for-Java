package com.aspose.imaging.foss;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import static com.aspose.imaging.foss.Binary.*;

final class Signatures {
    static final int PREFIX_SIZE = 132;
    private static final Set<String> HEIC_BRANDS = Set.of("heic", "heix", "hevc", "hevx", "heim", "heis", "hevm", "hevs");

    private Signatures() {}

    private static boolean matches(byte[] data, int offset, String bytes) {
        if (data.length - offset < bytes.length()) return false;
        for (int i = 0; i < bytes.length(); i++) {
            if ((data[offset + i] & 255) != bytes.charAt(i)) return false;
        }
        return true;
    }

    static ImageFormat identify(byte[] h) {
        if (matches(h, 0, "\211PNG\r\n\032\n")) return ImageFormat.PNG;
        if (matches(h, 0, "\377\330\377")) return ImageFormat.JPEG;
        if (matches(h, 0, "GIF89a") || matches(h, 0, "GIF87a")) return ImageFormat.GIF;
        if (h.length >= 18 && matches(h, 0, "BM")) {
            long dib = u32(h, 14, false);
            if (dib == 12 || (dib >= 16 && dib <= 64) || dib == 108 || dib == 124) return ImageFormat.BMP;
        }
        if (matches(h, 0, "RIFF") && matches(h, 8, "WEBP")) return ImageFormat.WEBP;
        if (matches(h, 0, "\0\0\1\0")) return ImageFormat.ICO;
        if (matches(h, 0, "II*\0") || matches(h, 0, "MM\0*")) return ImageFormat.TIFF;
        if (matches(h, 0, "8BPS")) return ImageFormat.PSD;
        if (matches(h, 0, "\1\0\0\0") && matches(h, 40, " EMF")) return ImageFormat.EMF;
        if (h.length >= 6) {
            int type = u16(h, 0, false);
            int version = u16(h, 4, false);
            if (matches(h, 0, "\232\306\315\327") || ((type == 1 || type == 2)
                    && u16(h, 2, false) == 9 && (version == 0x100 || version == 0x300))) return ImageFormat.WMF;
        }
        if (matches(h, 128, "DICM")) return ImageFormat.DICOM;
        if (matches(h, 0, "AT&TFORM")) return ImageFormat.DJVU;
        if (h.length < 12 || !matches(h, 4, "ftyp")) return ImageFormat.UNKNOWN;

        String major = new String(h, 8, 4, StandardCharsets.US_ASCII);
        if (HEIC_BRANDS.contains(major)) return ImageFormat.HEIC;
        if (major.equals("avif") || major.equals("avis")) return ImageFormat.AVIF;
        long size = u32(h, 0, true);
        int end = Math.min(h.length, PREFIX_SIZE);
        if (size != 0) end = (int) Math.min(size, end);
        for (int i = 16; i + 4 <= end; i += 4) {
            if (matches(h, i, "avif") || matches(h, i, "avis")) return ImageFormat.AVIF;
        }
        return major.equals("mif1") || major.equals("mif2") ? ImageFormat.HEIC : ImageFormat.UNKNOWN;
    }
}
