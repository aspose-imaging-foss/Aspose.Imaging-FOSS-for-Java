# Aspose.Imaging FOSS for Java

A Java 17+ port of the Aspose.Imaging.Foss C# image header library. The reference revision is `0f8899ff8372f6fd5b0d374a1c6b532b7c4cf92f`. The library uses only the JDK at runtime.

## Current support

`ImageProbe.detectFormat` identifies PNG (including APNG), JPEG, GIF, BMP, WebP, ICO, TIFF, PSD, EMF, WMF, DICOM, DjVu, AVIF and HEIC from the first 132 bytes or fewer. An unrecognized signature returns `ImageFormat.UNKNOWN`.

`ImageProbe.probe` returns an `ImageInfo` record. In this milestone, TIFF and DICOM expose metadata. The other twelve formats return their format and null metadata fields.

| Format | Available metadata |
| --- | --- |
| TIFF | First-page dimensions, bits per sample from the first channel, and the page count from the IFD chain. Both byte orders and out-of-line values are supported. |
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

Paths and seekable channels are read from the beginning. Input streams start at their current position. Caller-owned streams and channels stay open. For TIFF, use a path, seekable channel or byte array for direct access to the directories. TIFF input from a forward-only stream is copied to a temporary file, which is deleted when probing finishes or fails. DICOM input is read sequentially.

## Cooperative cancellation

`probeAsync` accepts an input stream or seekable channel, a caller-supplied executor, and a cancellation predicate. For example, pass an `AtomicBoolean` as `ImageProbe.probeAsync(input, executor, cancelled::get)` and call `cancelled.set(true)` to request cancellation. Use an executor backed by a worker thread to run the probe in the background.

Cancellation is checked before I/O and before delivering the result. An in-flight blocking read finishes before cancellation completes. The caller can reuse the input after the returned stage completes. Cancellation completes the stage exceptionally with a `CancellationException` cause. Thread interruption is unnecessary.

## Build and test

From the project root, run `mvn verify` with Maven 3.9+ and JDK 17+. The JAR is written to `target/aspose-imaging-foss-0.1.0-SNAPSHOT.jar`. JUnit is used only for tests.

## Porting milestones

1. **Complete.** Public result model, detection for all 14 formats, TIFF and DICOM metadata, forward-only TIFF input, and cooperative cancellation during DICOM reads.
2. **Next.** Port PNG/APNG, JPEG, BMP, PSD, EMF and WMF metadata. Compare dimensions, bit depth and frame counts with the C# reference.
3. Port GIF, WebP, ICO and DjVu metadata, including animation frames and bundled pages.
4. Port AVIF and HEIC primary image selection, including property associations and fallback dimensions.
5. Complete the async file API, verify cancellation across all formats, and validate the packaged JAR against the C# reference corpus.
