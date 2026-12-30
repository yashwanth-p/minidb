package dbinternals;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.ByteBuffer;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

/** Checks the byte layout alone, without any file. */
class RecordFormatTest {

    // Spells out the exact bytes. If someone reorders the fields, writing and reading
    // would still agree with each other, but old files would become unreadable.
    // This test is what catches that.
    @Test
    void putCatMeowIsTheseTwentyBytes() {
        byte[] bytes = RecordFormat.encode(LogRecord.put("cat", "meow")).array();

        assertEquals(20, bytes.length);
        // Skip the 4 crc bytes; the tests below cover them.
        String afterCrc = HexFormat.of().formatHex(bytes, 4, bytes.length);
        assertEquals("01"           // type: put
                + "00000003"        // keyLen
                + "00000004"        // valueLen
                + "636174"          // c a t
                + "6d656f77",       // m e o w
                afterCrc);
    }

    @Test
    void decodeGivesBackWhatWasEncoded() throws Exception {
        LogRecord decoded = RecordFormat.decode(
                RecordFormat.encode(LogRecord.put("cat", "meow")).array());

        assertEquals(LogRecord.Type.PUT, decoded.type());
        assertArrayEquals("cat".getBytes(), decoded.key());
        assertArrayEquals("meow".getBytes(), decoded.value());
    }

    // Both have a zero-length value. Only the type byte tells them apart.
    @Test
    void deleteIsNotTheSameAsPuttingAnEmptyValue() throws Exception {
        LogRecord empty = RecordFormat.decode(RecordFormat.encode(LogRecord.put("cat", "")).array());
        LogRecord gone = RecordFormat.decode(RecordFormat.encode(LogRecord.delete("cat")).array());

        assertEquals(0, empty.value().length);
        assertEquals(0, gone.value().length);
        assertEquals(LogRecord.Type.PUT, empty.type());
        assertEquals(LogRecord.Type.DELETE, gone.type());
    }

    // Damage each bit of the record in turn, crc and lengths included. None may slip through.
    @Test
    void everySingleFlippedBitIsNoticed() {
        byte[] good = RecordFormat.encode(LogRecord.put("cat", "meow")).array();
        for (int bit = 0; bit < good.length * 8; bit++) {
            byte[] bad = good.clone();
            bad[bit / 8] ^= (byte) (1 << (bit % 8));
            assertThrows(CorruptRecordException.class, () -> RecordFormat.decode(bad),
                    "bit " + bit + " was flipped and nobody noticed");
        }
    }

    // About 2 GB. We must refuse from the header alone, before allocating anything.
    @Test
    void absurdLengthIsRejectedFromTheHeader() {
        ByteBuffer header = ByteBuffer.allocate(RecordFormat.HEADER_SIZE);
        header.putInt(9, Integer.MAX_VALUE);

        assertThrows(CorruptRecordException.class, () -> RecordFormat.bodySize(header));
    }

    @Test
    void writerRefusesWhatTheReaderWouldReject() {
        String tooLong = "k".repeat(RecordFormat.MAX_KEY_SIZE + 1);

        assertThrows(IllegalArgumentException.class,
                () -> RecordFormat.encode(LogRecord.put(tooLong, "v")));
    }
}
