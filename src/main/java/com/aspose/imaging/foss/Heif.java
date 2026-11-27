package com.aspose.imaging.foss;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import static com.aspose.imaging.foss.Binary.*;
import static com.aspose.imaging.foss.ImageInfo.positive;

/** ISO base media file boxes shared by HEIC and AVIF. */
final class Heif {
    private record Box(String type, long payload, long end) {}
    private record Dimensions(long width, long height) {
        long unsignedArea() { return width * height; }
    }

    private static final int MAX_PROPERTY_INDEX = 0x7fff;
    private final RandomInput input;
    private final BooleanSupplier cancel;

    private Heif(RandomInput input, BooleanSupplier cancel) {
        this.input = input;
        this.cancel = cancel;
    }

    static ImageInfo probe(ImageFormat format, RandomInput input, BooleanSupplier cancel) throws IOException {
        Dimensions size = new Heif(input, cancel).imageSize();
        return size == null ? new ImageInfo(format)
                : new ImageInfo(format, positive(size.width), positive(size.height), null, null);
    }

    private Box next(long position, long end) throws IOException {
        long available = end - position;
        if (available < 8) return null;
        check(cancel);
        byte[] header = input.readAt(position, 8);
        if (header.length < 8) return null;
        long size = u32(header, 0, true);
        int headerSize = 8;
        if (size == 1) {
            headerSize = 16;
            if (available < headerSize) return null;
            byte[] ext = input.readAt(position + 8, 8);
            if (ext.length < 8) return null;
            size = (u32(ext, 0, true) << 32) | u32(ext, 4, true);
        } else if (size == 0) {
            size = available;
        }
        // Clamp unsigned box sizes before adding the offset, even above Long.MAX_VALUE.
        if (Long.compareUnsigned(size, available) > 0) size = available;
        if (size < headerSize) return null;
        return new Box(new String(header, 4, 4, StandardCharsets.US_ASCII), position + headerSize, position + size);
    }

    private Box find(long start, long end, String type) throws IOException {
        for (Box box = next(start, end); box != null; box = next(box.end, end)) {
            if (box.type.equals(type)) return box;
        }
        return null;
    }

    private byte[] payload(Box box, int limit) throws IOException {
        long size = box.end - box.payload;
        return size <= limit ? input.readAt(box.payload, (int) size) : new byte[0];
    }

    private Dimensions imageSize() throws IOException {
        Box meta = find(0, input.length(), "meta");
        if (meta == null || meta.end - meta.payload < 4) return null;
        long children = meta.payload + 4; // Skip the FullBox version and flags.
        Box iprp = find(children, meta.end, "iprp");
        if (iprp == null) return null;
        Box ipco = find(iprp.payload, iprp.end, "ipco");
        if (ipco == null) return null;

        Map<Integer, Dimensions> sizes = new HashMap<>();
        Dimensions largest = null;
        int index = 0;
        for (Box box = next(ipco.payload, ipco.end); box != null; box = next(box.end, ipco.end)) {
            if (++index > MAX_PROPERTY_INDEX) break;
            if (!box.type.equals("ispe")) continue;
            byte[] data = payload(box, 64);
            if (data.length < 12) continue;
            Dimensions size = new Dimensions(u32(data, 4, true), u32(data, 8, true));
            sizes.put(index, size);
            if (largest == null || Long.compareUnsigned(size.unsignedArea(), largest.unsignedArea()) >= 0) {
                largest = size;
            }
        }
        if (largest == null) return null;

        Box pitm = find(children, meta.end, "pitm");
        if (pitm == null) return largest;
        byte[] primary = payload(pitm, 64);
        if (primary.length < 6 || (primary[0] != 0 && primary.length < 8)) return largest;
        long item = primary[0] == 0 ? u16(primary, 4, true) : u32(primary, 4, true);
        for (Box box = next(iprp.payload, iprp.end); box != null; box = next(box.end, iprp.end)) {
            if (box.type.equals("ipma")) {
                Dimensions size = associatedSize(payload(box, 1024 * 1024), item, sizes);
                if (size != null) return size;
            }
        }
        return largest;
    }

    private Dimensions associatedSize(byte[] data, long primary, Map<Integer, Dimensions> sizes) {
        if (data.length < 8) return null;
        int idBytes = data[0] == 0 ? 2 : 4;
        boolean wide = (data[3] & 1) != 0;
        int indexBytes = wide ? 2 : 1;
        int pos = 8;
        long entries = u32(data, 4, true);
        for (long entry = 0; entry < entries; entry++) {
            check(cancel);
            if (pos + idBytes >= data.length) return null;
            long item = idBytes == 2 ? u16(data, pos, true) : u32(data, pos, true);
            pos += idBytes;
            int count = data[pos++] & 255;
            int end = pos + count * indexBytes;
            if (end > data.length) return null;
            if (item == primary) {
                for (; pos < end; pos += indexBytes) {
                    // The high bit is the essential-property flag in either encoding.
                    int index = wide ? u16(data, pos, true) & MAX_PROPERTY_INDEX : data[pos] & 0x7f;
                    Dimensions size = sizes.get(index);
                    if (size != null) return size;
                }
                return null;
            }
            pos = end;
        }
        return null;
    }
}
