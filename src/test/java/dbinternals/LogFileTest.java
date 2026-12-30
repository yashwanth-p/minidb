package dbinternals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks the log against real files, each in a temporary folder that JUnit deletes. */
class LogFileTest {

    @TempDir
    Path dir;
    Path file;

    @BeforeEach
    void setUp() {
        file = dir.resolve("test.log");
    }

    @Test
    void newLogIsEmpty() throws Exception {
        assertEquals(List.of(), readBack());
    }

    // Reading goes through a second open, so the answer must come from the file and not
    // from anything the first LogFile kept in memory.
    @Test
    void recordsComeBackInOrderAfterReopening() throws Exception {
        write(LogRecord.put("cat", "meow"), LogRecord.put("cat", "purr"), LogRecord.delete("cat"));

        // Offsets: the first record is 13+3+4 = 20 bytes, and so is the second.
        // The old value is still there, because the log never overwrites.
        assertEquals(List.of(
                "0: put cat = \"meow\"",
                "20: put cat = \"purr\"",
                "40: delete cat"), readBack());
        assertEquals(56, Files.size(file));
    }

    @Test
    void appendingAfterReopeningKeepsOldRecords() throws Exception {
        write(LogRecord.put("a", "1"));
        write(LogRecord.put("b", "2"));

        assertEquals(List.of("0: put a = \"1\"", "15: put b = \"2\""), readBack());
    }

    // Change "meow" to "neow" on disk: a believable value, so only the crc can tell.
    @Test
    void changedByteIsReportedWithItsPosition() throws Exception {
        write(LogRecord.put("dog", "woof"), LogRecord.put("cat", "meow"));
        byte[] bytes = Files.readAllBytes(file);
        bytes[20 + 13 + 3] = 'n'; // second record, past its header and key
        Files.write(file, bytes);

        var error = assertThrows(CorruptRecordException.class, this::readBack);
        assertTrue(error.getMessage().contains("at byte 20"), error.getMessage());
    }

    // What a crash in the middle of an append leaves behind. For now we only report it.
    // The next piece, recovery, will cut the torn record off, and this test will change.
    @Test
    void tornLastRecordIsReportedForNow() throws Exception {
        write(LogRecord.put("dog", "woof"), LogRecord.put("cat", "meow"));
        byte[] bytes = Files.readAllBytes(file);
        Files.write(file, java.util.Arrays.copyOf(bytes, 37)); // 17 of the second record's 20 bytes

        var error = assertThrows(CorruptRecordException.class, this::readBack);
        assertTrue(error.getMessage().contains("at byte 20"), error.getMessage());
    }

    private void write(LogRecord... records) throws Exception {
        try (LogFile log = LogFile.open(file)) {
            for (LogRecord record : records) {
                log.append(record);
            }
        }
    }

    /** Opens the file fresh and describes each record as "offset: record". */
    private List<String> readBack() throws Exception {
        try (LogFile log = LogFile.open(file)) {
            return log.readAll().stream().map(e -> e.offset() + ": " + e.record()).toList();
        }
    }
}
