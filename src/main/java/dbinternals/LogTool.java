package dbinternals;

import java.io.IOException;
import java.nio.file.Path;

/** A small command for trying the log by hand. */
public class LogTool {

    public static void main(String[] args) throws IOException {
        String command = args.length < 2 ? "" : args[1];
        boolean valid = switch (command) {
            case "put" -> args.length == 4;
            case "delete" -> args.length == 3;
            case "list" -> args.length == 2;
            default -> false;
        };
        if (!valid) {
            System.err.println("""
                    usage: LogTool <file> put <key> <value>
                           LogTool <file> delete <key>
                           LogTool <file> list""");
            System.exit(2);
        }

        String filePath = args[0];
        try (LogFile log = LogFile.open(Path.of(filePath))) {
            switch (command) {
                case "put" -> append(log, LogRecord.put(args[2], args[3]));
                case "delete" -> append(log, LogRecord.delete(args[2]));
                default -> {
                    for (LogFile.Entry entry : log.readAll()) {
                        System.out.println("byte " + entry.offset() + ": " + entry.record());
                    }
                }
            }
        } catch (CorruptRecordException e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }

    private static void append(LogFile log, LogRecord record) throws IOException {
        System.out.println("wrote at byte " + log.append(record) + ": " + record);
    }
}
