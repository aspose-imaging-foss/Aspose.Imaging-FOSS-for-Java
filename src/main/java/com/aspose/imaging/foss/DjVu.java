package com.aspose.imaging.foss;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;
import static com.aspose.imaging.foss.Binary.*;
import static com.aspose.imaging.foss.ImageInfo.positive;

final class DjVu {
    private DjVu() {}

    private record Chunk(String kind, long start, long size) {
        long end() { return start + size; }
        long next() { return end() + (size & 1); }
    }

    private static Chunk chunkAt(RandomInput input, long offset, long end, BooleanSupplier cancel) throws IOException {
        if (offset + 8 > end) return null;
        check(cancel);
        byte[] header = input.readAt(offset, 8);
        if (header.length < 8) return null;
        return new Chunk(new String(header, 0, 4, StandardCharsets.US_ASCII), offset + 8, u32(header, 4, true));
    }

    private record Dimensions(Integer width, Integer height) {}

    private static Dimensions pageSize(RandomInput input, long pos, long end, BooleanSupplier cancel) throws IOException {
        Chunk chunk;
        while ((chunk = chunkAt(input, pos, end, cancel)) != null) {
            if (chunk.kind.equals("INFO") && chunk.size >= 4) {
                byte[] data = input.readAt(chunk.start, 4);
                if (data.length == 4) return new Dimensions(positive(u16(data, 0, true)), positive(u16(data, 2, true)));
                break;
            }
            if (chunk.size == 0) break;
            pos = chunk.next();
        }
        return new Dimensions(null, null);
    }

    static ImageInfo probe(byte[] header, RandomInput input, BooleanSupplier cancel) throws IOException {
        if (header.length < 16) return new ImageInfo(ImageFormat.DJVU);
        long end = 12 + u32(header, 8, true);
        if (matches(header, 12, "DJVU")) {
            Dimensions page = pageSize(input, 16, end, cancel);
            return new ImageInfo(ImageFormat.DJVU, page.width, page.height, null, 1);
        }
        if (!matches(header, 12, "DJVM")) return new ImageInfo(ImageFormat.DJVU);
        boolean bundled = false;
        int pages = 0;
        Dimensions page = new Dimensions(null, null);
        long pos = 16;
        Chunk chunk;
        while ((chunk = chunkAt(input, pos, end, cancel)) != null) {
            if (chunk.kind.equals("DIRM")) {
                byte[] flag = input.readAt(chunk.start, chunk.size == 0 ? 0 : 1);
                bundled = flag.length == 1 && (flag[0] & 0x80) != 0;
            } else if (chunk.kind.equals("FORM") && matches(input.readAt(chunk.start, 4), 0, "DJVU")) {
                pages++;
                if (page.width == null) page = pageSize(input, chunk.start + 4, chunk.end(), cancel);
            }
            if (chunk.size == 0) break;
            pos = chunk.next();
        }
        // An indirect or physically truncated document may have more pages.
        Integer count = bundled && pages > 0 && input.readAt(end - 1, 1).length == 1 ? pages : null;
        return new ImageInfo(ImageFormat.DJVU, page.width, page.height, null, count);
    }
}
