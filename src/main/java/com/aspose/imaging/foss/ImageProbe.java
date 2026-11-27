package com.aspose.imaging.foss;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import static com.aspose.imaging.foss.Binary.*;

/** Reads signatures and metadata. Caller-supplied streams and channels stay open. */
public final class ImageProbe {
    private static final BooleanSupplier NEVER_CANCEL = () -> false;

    private ImageProbe() {}

    public static ImageFormat detectFormat(byte[] data) {
        return Signatures.identify(data);
    }

    public static ImageFormat detectFormat(InputStream input) throws IOException {
        return Signatures.identify(read(input, Signatures.PREFIX_SIZE, NEVER_CANCEL));
    }

    public static ImageFormat detectFormat(Path path) throws IOException {
        try (InputStream input = Files.newInputStream(path)) {
            return detectFormat(input);
        }
    }

    public static ImageFormat detectFormat(SeekableByteChannel channel) throws IOException {
        channel.position(0);
        return detectFormat(Channels.newInputStream(channel));
    }

    public static ImageInfo probe(byte[] data) throws IOException {
        return probe(new ByteArrayInputStream(data), RandomInput.array(data), NEVER_CANCEL);
    }

    public static ImageInfo probe(Path path) throws IOException {
        return probe(path, NEVER_CANCEL);
    }

    private static ImageInfo probe(Path path, BooleanSupplier cancel) throws IOException {
        check(cancel);
        try (SeekableByteChannel channel = Files.newByteChannel(path)) {
            return probe(channel, cancel);
        }
    }

    public static ImageInfo probe(InputStream input) throws IOException {
        return probe(input, null, NEVER_CANCEL);
    }

    public static ImageInfo probe(SeekableByteChannel channel) throws IOException {
        return probe(channel, NEVER_CANCEL);
    }

    private static ImageInfo probe(SeekableByteChannel channel, BooleanSupplier cancel) throws IOException {
        check(cancel);
        channel.position(0);
        InputStream input = Channels.newInputStream(channel);
        return probe(input, RandomInput.channel(channel, input, cancel), cancel);
    }

    private static ImageInfo probe(InputStream input, RandomInput random, BooleanSupplier cancel) throws IOException {
        byte[] prefix = read(input, Signatures.PREFIX_SIZE, cancel);
        ImageFormat format = Signatures.identify(prefix);
        ImageInfo info = switch (format) {
            case PNG -> Png.probe(prefix, input, cancel);
            case JPEG -> Jpeg.probe(fromOffset(prefix, 2, input), cancel);
            case BMP -> FixedHeaders.bmp(prefix);
            case PSD -> FixedHeaders.psd(prefix);
            case EMF -> FixedHeaders.emf(prefix);
            case WMF -> FixedHeaders.wmf(prefix);
            case GIF -> Gif.probe(prefix, input, cancel);
            case WEBP -> WebP.probe(prefix, input, cancel);
            case ICO -> FixedHeaders.ico(prefix);
            case TIFF -> probeRandom(prefix, input, random, cancel, Tiff::probe);
            case DJVU -> probeRandom(prefix, input, random, cancel, DjVu::probe);
            case AVIF, HEIC -> probeRandom(prefix, input, random, cancel,
                    (header, source, cancelled) -> Heif.probe(format, source, cancelled));
            case DICOM -> Dicom.probe(input, cancel);
            case UNKNOWN -> new ImageInfo(format);
        };
        check(cancel);
        return info;
    }

    private static ImageInfo probeRandom(byte[] prefix, InputStream input, RandomInput random,
                                         BooleanSupplier cancel, RandomInput.Parser parser) throws IOException {
        return random == null ? RandomInput.fromStream(prefix, input, cancel, parser)
                : parser.probe(prefix, random, cancel);
    }

    /** Probe on the supplied executor. Request cancellation via the thread-safe predicate. */
    public static CompletionStage<ImageInfo> probeAsync(InputStream input, Executor executor, BooleanSupplier cancelled) {
        return submit(() -> probe(input, null, cancelled), executor);
    }

    public static CompletionStage<ImageInfo> probeAsync(SeekableByteChannel channel, Executor executor,
                                                        BooleanSupplier cancelled) {
        return submit(() -> probe(channel, cancelled), executor);
    }

    /** Open, probe and close the file on the supplied executor. Check cancellation before opening. */
    public static CompletionStage<ImageInfo> probeAsync(Path path, Executor executor, BooleanSupplier cancelled) {
        return submit(() -> probe(path, cancelled), executor);
    }

    private interface Operation {
        ImageInfo run() throws IOException;
    }

    private static CompletionStage<ImageInfo> submit(Operation operation, Executor executor) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return operation.run();
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }, executor).minimalCompletionStage();
    }
}
