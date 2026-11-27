# Aspose.Imaging FOSS for Java

A Java 17+ port of the Aspose.Imaging.Foss C# image header library. The reference revision is `0f8899ff8372f6fd5b0d374a1c6b532b7c4cf92f`. The library uses only the JDK at runtime.

## Current support

`ImageProbe.detectFormat` identifies PNG (including APNG), JPEG, GIF, BMP, WebP, ICO, TIFF, PSD, EMF, WMF, DICOM, DjVu, AVIF and HEIC from the first 132 bytes or fewer. An unrecognized signature returns `ImageFormat.UNKNOWN`.

`ImageProbe.probe` returns an `ImageInfo` record. All 14 supported formats expose metadata as shown below.

| Format | Available metadata |
| --- | --- |
| PNG / APNG | Dimensions and bit depth from IHDR. A complete acTL before the first IDAT supplies the animation frame count. Reaching IDAT first gives one frame. |
| JPEG | Dimensions and sample precision from the start-of-frame marker. A deferred height is null. |
| BMP | Dimensions and bit count for OS/2 core and later DIB headers. Top-down images report the magnitude of the height. |
| PSD | Dimensions and per-channel bit depth from the file header. |
| EMF | Pixel dimensions calculated from the inclusive device-space bounding rectangle. |
| WMF | Pixel dimensions of placeable metafiles at 96 DPI. Standard WMF files report only the format. |
| GIF | Logical screen dimensions and the number of complete image descriptors encountered. |
| WebP | Canvas dimensions for VP8, VP8L and VP8X. Static images report one frame. Animated files report the number of frame chunks in a complete, correctly ordered RIFF container. |
| ICO | Width, height and bit depth of the first directory entry, plus the number of images declared in the directory. |
| DjVu | Page dimensions from INFO. Single pages report one frame. Complete bundled documents count inline pages, excluding dictionaries and thumbnails. Indirect documents have an unknown page count. |
| TIFF | First-page dimensions, bits per sample from the first channel, and the page count from the IFD chain. Both byte orders and out-of-line values are supported. |
| AVIF / HEIC | Encoded width and height from the primary item’s associated `ispe` property. If the association is unavailable, the largest `ispe` by pixel area supplies the dimensions. Bit depth and frame count are unknown. |
| DICOM | Width from Columns, height from Rows, and bit depth from BitsAllocated. Supports implicit VR little endian and explicit VR in either byte order. Pixel data is never decoded. |

Unavailable fields are null. Truncated data preserves fields already read. I/O errors propagate to the caller.

```java
import com.aspose.imaging.foss.ImageInfo;
import com.aspose.imaging.foss.ImageProbe;
import java.nio.file.Path;

// Inside a method that handles IOException:
ImageInfo image = ImageProbe.probe(Path.of("pages.tif"));
System.out.println(image.width() + " x " + image.height());
System.out.println(image.frameCount());
```

Paths and seekable channels are read from the beginning. Input streams start at their current position. Caller-owned streams and channels stay open. For TIFF, DjVu, AVIF and HEIC, paths, seekable channels and byte arrays allow direct access to directories and chunks. Forward-only streams for these formats are copied to a temporary file that is deleted after probing. GIF, WebP, PNG, JPEG and DICOM are read sequentially.

## Cooperative cancellation

`probeAsync` accepts a path, input stream or seekable channel, a caller-supplied executor, and a cancellation predicate. The path overload opens and closes the file on the supplied executor. It checks for cancellation before opening the file. Use an executor backed by a worker thread to run the probe in the background.

```java
// Given an Executor named executor:
var cancelled = new java.util.concurrent.atomic.AtomicBoolean();
var result = ImageProbe.probeAsync(Path.of("pages.tif"), executor, cancelled::get);
// Call cancelled.set(true) to request cancellation.
```

Cancellation is checked before I/O and before delivering the result. An in-flight blocking read finishes before cancellation completes. The caller can reuse the input after the returned stage completes. Cancellation completes the stage exceptionally with a `CancellationException` cause. Thread interruption is unnecessary.

## Build and test

From the project root, run `mvn verify` with Maven 3.9+ and JDK 17+. The JAR is written to `target/aspose-imaging-foss-0.1.0-SNAPSHOT.jar`. JUnit is used only for tests. The file probe tests use the 19 named samples from `RobustnessTests.Samples()` at the C# revision above. The sample bytes and all five expected fields are stored in `src/test/resources/reference-samples.csv`.

## Porting milestones

1. **Complete.** Public result model, detection for all 14 formats, TIFF and DICOM metadata, forward-only TIFF input, and cooperative cancellation during DICOM reads.
2. **Complete.** Ported PNG/APNG, JPEG, BMP, PSD, EMF and WMF metadata. Verified dimensions, bit depth and frame counts against the C# reference.
3. **Complete.** Ported GIF, WebP, ICO and DjVu metadata, including animation frames and bundled pages.
4. **Complete.** Ported AVIF and HEIC primary image selection, including property associations and fallback dimensions.
5. **Complete.** Added asynchronous file probing and verified cancellation and packaged JAR results across all 14 formats against the C# reference samples.
