package com.aspose.imaging.foss;

import static com.aspose.imaging.foss.Binary.*;
import static com.aspose.imaging.foss.ImageInfo.positive;

final class FixedHeaders {
    private FixedHeaders() {}

    static ImageInfo ico(byte[] header) {
        if (header.length < 14) return new ImageInfo(ImageFormat.ICO);
        int count = u16(header, 4, false);
        if (count == 0) return new ImageInfo(ImageFormat.ICO);
        int width = header[6] & 255;
        int height = header[7] & 255;
        return new ImageInfo(ImageFormat.ICO, width == 0 ? 256 : width, height == 0 ? 256 : height,
                positive(u16(header, 12, false)), count);
    }

    static ImageInfo bmp(byte[] header) {
        if (u32(header, 14, false) == 12) {
            if (header.length < 26) return new ImageInfo(ImageFormat.BMP);
            return new ImageInfo(ImageFormat.BMP, positive(u16(header, 18, false)),
                    positive(u16(header, 20, false)), positive(u16(header, 24, false)), 1);
        }
        if (header.length < 30) return new ImageInfo(ImageFormat.BMP);
        int width = (int) u32(header, 18, false);
        long height = (int) u32(header, 22, false); // Negative for top-down scan lines.
        return new ImageInfo(ImageFormat.BMP, positive(width), positive(Math.abs(height)),
                positive(u16(header, 28, false)), 1);
    }

    static ImageInfo psd(byte[] header) {
        if (header.length < 24) return new ImageInfo(ImageFormat.PSD);
        return new ImageInfo(ImageFormat.PSD, positive(u32(header, 18, true)),
                positive(u32(header, 14, true)), positive(u16(header, 22, true)), 1);
    }

    static ImageInfo emf(byte[] header) {
        long left = (int) u32(header, 8, false);
        long top = (int) u32(header, 12, false);
        long right = (int) u32(header, 16, false);
        long bottom = (int) u32(header, 20, false);
        // Device-space bounds include both endpoints.
        return new ImageInfo(ImageFormat.EMF, positive(right - left + 1), positive(bottom - top + 1), null, 1);
    }

    static ImageInfo wmf(byte[] header) {
        if (header.length < 16 || !matches(header, 0, "\232\306\315\327")) return new ImageInfo(ImageFormat.WMF);
        int unitsPerInch = u16(header, 14, false);
        if (unitsPerInch == 0) return new ImageInfo(ImageFormat.WMF);
        int left = (short) u16(header, 6, false), top = (short) u16(header, 8, false);
        int right = (short) u16(header, 10, false), bottom = (short) u16(header, 12, false);
        int width = Math.abs(right - left) * 96 / unitsPerInch;
        int height = Math.abs(bottom - top) * 96 / unitsPerInch;
        return new ImageInfo(ImageFormat.WMF, positive(width), positive(height), null, 1);
    }
}
