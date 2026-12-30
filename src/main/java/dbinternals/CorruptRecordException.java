package dbinternals;

import java.io.IOException;

/** The bytes on disk are not a record we could have written. */
public class CorruptRecordException extends IOException {
    public CorruptRecordException(String message) {
        super(message);
    }
}
