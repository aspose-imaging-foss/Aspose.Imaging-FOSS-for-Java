package com.aspose.imaging.foss;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Base64;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import static org.junit.jupiter.api.Assertions.*;

class AsyncFileTest {
    @TempDir Path directory;

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/reference-samples.csv", numLinesToSkip = 1)
    void fileResultsAndCancellation(String sample, String base64, ImageFormat format,
                                   Integer width, Integer height, Integer depth, Integer frames) throws IOException {
        Path path = Files.write(directory.resolve(sample), Base64.getDecoder().decode(base64));
        var expected = new ImageInfo(format, width, height, depth, frames);
        var checks = new AtomicInteger();
        var result = ImageProbe.probeAsync(path, Runnable::run, () -> {
            checks.incrementAndGet();
            return false;
        });
        assertEquals(expected, result.toCompletableFuture().join());
        assertTrue(checks.get() > 0);
        // Replay the same input and request cancellation at each observed checkpoint.
        for (int checkpoint = 1; checkpoint <= checks.get(); checkpoint++) {
            var remaining = new AtomicInteger(checkpoint);
            assertCancelled(ImageProbe.probeAsync(path, Runnable::run, () -> remaining.decrementAndGet() == 0));
        }
    }

    @Test
    void opensFileWhenExecutorRuns() throws IOException {
        Path path = directory.resolve("input");
        var work = new AtomicReference<Runnable>();
        var result = ImageProbe.probeAsync(path, work::set, () -> false).toCompletableFuture();
        assertFalse(result.isDone());
        Files.write(path, new byte[] {'G', 'I', 'F', '8', '9', 'a'});
        work.get().run();
        assertEquals(new ImageInfo(ImageFormat.GIF), result.join());
    }

    @Test
    void cancellationWhileQueuedPrecedesOpeningMissingFile() {
        var work = new AtomicReference<Runnable>();
        var cancelled = new AtomicBoolean();
        var result = ImageProbe.probeAsync(directory.resolve("missing"), work::set, cancelled::get);
        cancelled.set(true);
        work.get().run();
        assertCancelled(result);
    }

    @Test
    void missingFileCompletesStageWithIoError() {
        var result = ImageProbe.probeAsync(directory.resolve("missing"), Runnable::run, () -> false);
        var error = assertThrows(CompletionException.class, () -> result.toCompletableFuture().join());
        assertInstanceOf(NoSuchFileException.class, error.getCause());
    }

    private static void assertCancelled(CompletionStage<ImageInfo> stage) {
        var error = assertThrows(CompletionException.class, () -> stage.toCompletableFuture().join());
        assertInstanceOf(CancellationException.class, error.getCause());
    }
}
