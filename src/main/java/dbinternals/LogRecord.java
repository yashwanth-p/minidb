package dbinternals;

import java.nio.charset.StandardCharsets;

/**
 * One entry in the log: either "set this key to this value" or "this key is gone".
 *
 * Keys and values are raw bytes, because a storage engine should not care whether they
 * hold text, numbers or an image. The String helpers are only for tests and the demo tool.
 *
 * Careful: a Java record compares byte[] fields by identity, not by content, so two equal
 * looking LogRecords are not equals(). Compare the arrays themselves, as the tests do.
 */
public record LogRecord(Type type, byte[] key, byte[] value) {

    /**
     * The number is what goes on disk. 0 is unused on purpose: a stretch of zero bytes,
     * which a crash can leave behind in a file, then never looks like a valid type.
     */
    public enum Type {
        PUT(1), DELETE(2);

        final byte code;

        Type(int code) {
            this.code = (byte) code;
        }
    }

    public static LogRecord put(String key, String value) {
        return new LogRecord(Type.PUT, utf8(key), utf8(value));
    }

    /** A tombstone. It has no value; the type is what makes it a delete. */
    public static LogRecord delete(String key) {
        return new LogRecord(Type.DELETE, utf8(key), new byte[0]);
    }

    @Override
    public String toString() {
        String k = new String(key, StandardCharsets.UTF_8);
        return type == Type.DELETE
                ? "delete " + k
                : "put " + k + " = \"" + new String(value, StandardCharsets.UTF_8) + "\"";
    }

    private static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }
}
