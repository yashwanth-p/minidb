package dbinternals;

import java.nio.ByteBuffer;
import java.util.zip.CRC32;

/**
 * Turns a LogRecord into bytes and back. It knows the layout and never touches a file.
 *
 * <pre>
 *   offset  0      4       5         9           13
 *           | crc  | type  | keyLen  | valueLen  | key ... | value ... |
 *   bytes     4      1       4         4           keyLen    valueLen
 * </pre>
 *
 * put("cat", "meow") takes 13 + 3 + 4 = 20 bytes.
 *
 * The crc covers everything after itself, including the type and both lengths. If it
 * covered only the value, a damaged length or a put turned into a delete would go unnoticed.
 */
final class RecordFormat {

    static final int CRC_SIZE = 4;
    static final int HEADER_SIZE = CRC_SIZE + 1 + 4 + 4;

    // Limits exist so that a damaged length cannot make the reader allocate gigabytes.
    // The writer enforces them too, so we never write a record we would refuse to read.
    static final int MAX_KEY_SIZE = 1024;
    static final int MAX_VALUE_SIZE = 1024 * 1024;

    private RecordFormat() {
    }

    static ByteBuffer encode(LogRecord record) {
        int keyLen = record.key().length;
        int valueLen = record.value().length;
        if (keyLen > MAX_KEY_SIZE || valueLen > MAX_VALUE_SIZE) {
            throw new IllegalArgumentException(
                    "record too large: key " + keyLen + " bytes, value " + valueLen + " bytes");
        }
        if (record.type() == LogRecord.Type.DELETE && valueLen != 0) {
            throw new IllegalArgumentException("a delete cannot carry a value");
        }

        // A ByteBuffer is a byte[] plus a position. Each put writes at the position and
        // moves it forward. Numbers are big-endian by default: 3 becomes 00 00 00 03.
        ByteBuffer buf = ByteBuffer.allocate(HEADER_SIZE + keyLen + valueLen);
        buf.putInt(0); // the crc goes here once the rest is in place
        buf.put(record.type().code);
        buf.putInt(keyLen);
        buf.putInt(valueLen);
        buf.put(record.key());
        buf.put(record.value());

        buf.putInt(0, crcOf(buf.array())); // writes at index 0 and leaves the position alone

        // The position is now at the end. flip() moves it back to 0 so that whoever gets
        // the buffer reads it from the start.
        return buf.flip();
    }

    /**
     * Given the 13 header bytes, says how many bytes of key and value follow.
     *
     * This has to run before the crc check, because we need the lengths to know how much
     * to read. The lengths are therefore still untrusted here, hence the limits.
     */
    static int bodySize(ByteBuffer header) throws CorruptRecordException {
        int keyLen = header.getInt(5);
        int valueLen = header.getInt(9);
        // Java ints are signed, so a flipped top bit shows up as a negative length.
        if (keyLen < 0 || keyLen > MAX_KEY_SIZE || valueLen < 0 || valueLen > MAX_VALUE_SIZE) {
            throw new CorruptRecordException(
                    "impossible lengths: key " + keyLen + ", value " + valueLen);
        }
        return keyLen + valueLen;
    }

    /** Decodes one complete record: exactly the header plus bodySize() bytes. */
    static LogRecord decode(byte[] bytes) throws CorruptRecordException {
        ByteBuffer buf = ByteBuffer.wrap(bytes);
        int storedCrc = buf.getInt();
        int actualCrc = crcOf(bytes);
        if (storedCrc != actualCrc) {
            throw new CorruptRecordException(
                    "crc mismatch: stored %08x, computed %08x".formatted(storedCrc, actualCrc));
        }

        // From here on the bytes are what the writer wrote.
        LogRecord.Type type = typeOf(buf.get());
        byte[] key = new byte[buf.getInt()];
        byte[] value = new byte[buf.getInt()];
        buf.get(key);
        buf.get(value);
        return new LogRecord(type, key, value);
    }

    private static LogRecord.Type typeOf(byte code) throws CorruptRecordException {
        for (LogRecord.Type type : LogRecord.Type.values()) {
            if (type.code == code) {
                return type;
            }
        }
        throw new CorruptRecordException("unknown record type " + code);
    }

    private static int crcOf(byte[] record) {
        CRC32 crc = new CRC32();
        crc.update(record, CRC_SIZE, record.length - CRC_SIZE);
        return (int) crc.getValue(); // a 32-bit number that Java hands back in a long
    }
}
