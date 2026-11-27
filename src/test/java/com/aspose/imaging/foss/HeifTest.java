package com.aspose.imaging.foss;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.*;

class HeifTest extends ProbeInputs {
    private static byte[] box(String type, byte[]... parts) {
        byte[] payload = join(parts);
        return ByteBuffer.allocate(8 + payload.length).putInt(8 + payload.length)
                .put(type.getBytes(StandardCharsets.US_ASCII)).put(payload).array();
    }

    private static byte[] ispe(int width, int height) {
        return box("ispe", ByteBuffer.allocate(12).putInt(0).putInt(width).putInt(height).array());
    }

    private static final byte[] FTYP = box("ftyp", hex("68656963 00000000")); // heic
    private static final byte[] PRIMARY = box("pitm", hex("00000000 0007"));
    private static final byte[] PRIMARY_SMALL = box("ipma", hex("00000000 00000001 0007 01 82"));

    private static byte[] container(byte[] primary, byte[] properties, byte[]... associations) {
        return join(FTYP, box("meta", new byte[4], primary, box("iprp", join(associations), box("ipco", properties))));
    }

    private static ImageInfo heic(Integer width, Integer height) {
        return new ImageInfo(ImageFormat.HEIC, width, height, null, null);
    }

    @ParameterizedTest
    @CsvSource({"primary.avif,AVIF,73,41", "cropped.heic,HEIC,74,64"})
    void reportsEncodedPrimaryDimensions(String file, ImageFormat format, int width, int height) throws IOException {
        try (InputStream sample = getClass().getResourceAsStream("/" + file)) {
            assertNotNull(sample);
            checkInputs(sample.readAllBytes(), new ImageInfo(format, width, height, null, null));
        }
    }

    @Test
    void primaryItemTakesPrecedenceOverLargestProperty() throws IOException {
        byte[] properties = join(ispe(150, 90), ispe(37, 19));
        checkInputs(container(PRIMARY, properties, PRIMARY_SMALL), heic(37, 19));
        // An incomplete association entry cannot establish which property belongs to the item.
        byte[] truncated = box("ipma", hex("00000000 00000001 0007 02 82"));
        checkInputs(container(PRIMARY, properties, truncated), heic(150, 90));
    }

    @Test
    void handlesWideIdsAndIndicesAcrossAssociationBoxes() throws IOException {
        byte[] primary = box("pitm", hex("01000000 f0000007"));
        byte[][] fillers = new byte[128][];
        Arrays.fill(fillers, box("free"));
        byte[] properties = join(ispe(150, 90), join(fillers), ispe(11, 7));
        byte[] other = box("ipma", hex("01000001 00000001 f0000007 01 8002"));
        byte[] association = box("ipma", hex("01000001 00000002 00000007 01 8001 f0000007 02 8002 8082"));
        checkInputs(container(primary, properties, other, association), heic(11, 7));
    }

    @Test
    void fallbackUsesUnsignedAreaAndLastPropertyInATie() throws IOException {
        checkInputs(container(PRIMARY, join(ispe(12, 30), ispe(15, 24))), heic(15, 24));
        checkInputs(container(PRIMARY, join(ispe(-1, -1), ispe(2, 2))), heic(null, null));
        checkInputs(container(PRIMARY, ispe(Integer.MIN_VALUE, 8)), heic(null, 8));
        checkInputs(container(PRIMARY, ispe(14, 0)), heic(14, null));
    }

    @Test
    void boxesAreBoundedByTheirParentAndPhysicalEnd() throws IOException {
        byte[] children = box("iprp", box("ipco", ispe(11, 9)));
        byte[] extended = hex("00000001 6d657461 ffffffffffffffff");
        byte[] toEnd = hex("00000000 6d657461");
        for (byte[] header : new byte[][] {extended, toEnd}) {
            byte[] data = join(FTYP, header, new byte[4], children);
            checkInputs(data, heic(11, 9));
            checkInputs(Arrays.copyOf(data, data.length - 1), heic(null, null));
        }
        checkInputs(join(FTYP, box("meta", new byte[4]), children), heic(null, null));
        checkInputs(join(FTYP, hex("00000001 6d657461 000000000000000f"), new byte[4], children), heic(null, null));
    }

    @Test
    void limitsPropertyAndAssociationPayloads() throws IOException {
        byte[] oversizedIspe = ByteBuffer.allocate(65).putInt(0).putInt(500).putInt(500).array();
        byte[] properties = join(ispe(150, 90), ispe(11, 7), box("ispe", oversizedIspe));
        byte[] validEntry = hex("00000000 00000001 0007 01 82");
        byte[] oversized = box("ipma", Arrays.copyOf(validEntry, 1024 * 1024 + 1));
        assertEquals(heic(150, 90), ImageProbe.probe(container(PRIMARY, properties, oversized)));
        assertEquals(heic(11, 7), ImageProbe.probe(container(PRIMARY, properties, oversized, PRIMARY_SMALL)));
        byte[][] propertiesAtLimit = new byte[0x8000][];
        Arrays.fill(propertiesAtLimit, box("free"));
        propertiesAtLimit[0x7ffe] = ispe(3, 2);
        propertiesAtLimit[0x7fff] = ispe(5, 4);
        assertEquals(heic(3, 2), ImageProbe.probe(container(PRIMARY, join(propertiesAtLimit))));
    }
}
