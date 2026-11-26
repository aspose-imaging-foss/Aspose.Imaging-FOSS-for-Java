package com.aspose.imaging.foss;

/** Metadata available in the image header. Missing numeric fields are null. */
public record ImageInfo(ImageFormat format, Integer width, Integer height, Integer bitDepth, Integer frameCount) {
    ImageInfo(ImageFormat format) {
        this(format, null, null, null, null);
    }

    static Integer positive(long value) {
        return value > 0 && value <= Integer.MAX_VALUE ? (int) value : null;
    }
}
