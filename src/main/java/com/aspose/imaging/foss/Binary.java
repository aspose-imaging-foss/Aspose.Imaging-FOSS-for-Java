package com.aspose.imaging.foss;

import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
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

    /** Replay the remaining signature bytes and continue on the original stream. */
    static InputStream fromOffset(byte[] prefix, int offset, InputStream tail) throws IOException {
        int remaining = prefix.length - offset;
        if (remaining <= 0) return tail;
        PushbackInputStream input = new PushbackInputStream(tail, remaining);
        input.unread(prefix, offset, remaining);
        return input;
    }

    static boolean skip(InputStream in, long count, BooleanSupplier cancel) throws IOException {
        while (count > 0) {
            check(cancel);
            long skipped = in.skip(Math.min(count, 65536));
            if (skipped == 0) {
                int batch = (int) Math.min(count, 8192);
                if (read(in, batch, cancel).length < batch) return false;
                skipped = batch;
            }
            count -= skipped;
        }
        return true;
    }

    static boolean matches(byte[] data, int offset, String bytes) {
        if (data.length - offset < bytes.length()) return false;
        for (int i = 0; i < bytes.length(); i++) {
            if ((data[offset + i] & 255) != bytes.charAt(i)) return false;
        }
        return true;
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
