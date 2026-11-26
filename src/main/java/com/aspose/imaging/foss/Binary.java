package com.aspose.imaging.foss;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

final class Binary {
    private Binary() {}

    static void check(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) throw new CancellationException();
    }

    static byte[] read(InputStream stream, int size, BooleanSupplier cancelled) throws IOException {
        byte[] data = new byte[size];
        int used = 0;
        while (used < size) {
            check(cancelled);
            int n = stream.read(data, used, size - used);
            check(cancelled);
            if (n < 0) break;
            if (n == 0) throw new IOException("Stream made no progress");
            used += n;
        }
        return used == size ? data : Arrays.copyOf(data, used);
    }

    static int u16(byte[] data, int pos, boolean big) {
        int a = data[pos] & 255;
        int b = data[pos + 1] & 255;
        return big ? (a << 8) | b : (b << 8) | a;
    }

    static long u32(byte[] data, int pos, boolean big) {
        long a = u16(data, pos, big);
        long b = u16(data, pos + 2, big);
        return big ? (a << 16) | b : (b << 16) | a;
    }
}
