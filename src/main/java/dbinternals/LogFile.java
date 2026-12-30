package dbinternals;

import java.io.Closeable;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/**
 * An append-only file of records. New records go at the end; old ones are never changed.
 *
 * Not here yet: recovery. If the last record is torn, this class reports it but does not
 * repair it. Use it from one thread and one process at a time.
 */
public class LogFile implements Closeable {

    /** A record and the byte offset in the file where it starts. */
    public record Entry(long offset, LogRecord record) {
    }

    private final FileChannel channel;
    private long end; // where the next record goes

    private LogFile(FileChannel channel, long end) {
        this.channel = channel;
        this.end = end;
    }

    /** Opens the log, creating an empty file if there is none. */
    public static LogFile open(Path file) throws IOException {
        boolean isNew = Files.notExists(file);
        FileChannel channel = FileChannel.open(file,
                StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
        try {
            if (isNew) {
                // Forcing a file saves its contents. Its name lives in the parent
                // directory, so a new file needs the directory forced as well.
                forceDirectory(file.toAbsolutePath().getParent());
            }
            return new LogFile(channel, channel.size());
        } catch (IOException e) {
            channel.close();
            throw e;
        }
    }

    /**
     * Adds a record at the end. When this returns, the record has been forced to disk.
     *
     * @return the offset where the record starts
     */
    public long append(LogRecord record) throws IOException {
        ByteBuffer buf = RecordFormat.encode(record);
        long start = end;
        long position = start;

        // write() may accept only part of the buffer, so keep going until it is empty.
        while (buf.hasRemaining()) {
            position += channel.write(buf, position);
        }

        // Until now the bytes may sit only in the operating system's memory. They would
        // survive this program crashing, but not a power cut. force() asks the OS to push
        // them to the disk. "false" skips metadata we do not need, such as the
        // last-modified time.
        channel.force(false);

        // Move the end only after success. If the write failed halfway, the next append
        // starts at the same place and overwrites the partial bytes.
        end = position;
        return start;
    }

    /** Reads every record from the start. Stops with an error at the first damaged one. */
    public List<Entry> readAll() throws IOException {
        List<Entry> entries = new ArrayList<>();
        long offset = 0;
        while (offset < end) {
            byte[] bytes;
            LogRecord record;
            try {
                bytes = readRecordBytes(offset);
                record = RecordFormat.decode(bytes);
            } catch (CorruptRecordException e) {
                throw new CorruptRecordException(
                        "damaged record at byte " + offset + ": " + e.getMessage());
            }
            entries.add(new Entry(offset, record));
            // Nothing in the file marks where a record begins. The only way to find the
            // next one is to add this one's size, which is why a bad length is so harmful.
            offset += bytes.length;
        }
        return entries;
    }

    private byte[] readRecordBytes(long offset) throws IOException {
        // Two steps: the fixed-size header says how big the whole record is.
        int size = RecordFormat.HEADER_SIZE
                + RecordFormat.bodySize(ByteBuffer.wrap(read(offset, RecordFormat.HEADER_SIZE)));
        return read(offset, size);
    }

    private byte[] read(long offset, int size) throws IOException {
        if (size > end - offset) {
            throw new CorruptRecordException(
                    "needs " + size + " bytes but only " + (end - offset) + " are left");
        }
        ByteBuffer buf = ByteBuffer.allocate(size);
        // Like write(), read() may return fewer bytes than asked for.
        while (buf.hasRemaining()) {
            if (channel.read(buf, offset + buf.position()) < 0) {
                throw new CorruptRecordException("the file became shorter while reading");
            }
        }
        return buf.array();
    }

    private static void forceDirectory(Path directory) throws IOException {
        // Works on macOS and Linux. Windows does not allow opening a directory like this.
        try (FileChannel dir = FileChannel.open(directory, StandardOpenOption.READ)) {
            dir.force(true);
        }
    }

    @Override
    public void close() throws IOException {
        channel.close();
    }
}
