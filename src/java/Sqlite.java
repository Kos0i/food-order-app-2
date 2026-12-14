import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Supplier;

/** One sqlite3 connection per process. All user values travel separately from SQL text. */
final class Sqlite implements AutoCloseable {
    private final Process worker;
    private final DataOutputStream input;
    private final DataInputStream output;

    Sqlite(String python, String bridge, String database) throws IOException {
        worker = new ProcessBuilder(python, "-u", bridge, database)
            .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        input = new DataOutputStream(new BufferedOutputStream(worker.getOutputStream()));
        output = new DataInputStream(new BufferedInputStream(worker.getInputStream()));
    }
    private void writeText(String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        input.writeInt(bytes.length);
        input.write(bytes);
    }
    private String readText() throws IOException {
        int length = output.readInt();
        if (length == -1) return null;
        byte[] bytes = new byte[length];
        output.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
    List<String[]> query(String sql, Object... parameters) {
        try {
            writeText(sql);
            input.writeInt(parameters.length);
            for (Object value : parameters) {
                if (value instanceof Number n) {
                    input.writeByte(1);
                    input.writeLong(n.longValue());
                } else {
                    input.writeByte(2);
                    writeText((String)value);
                }
            }
            input.flush();
            if (output.readByte() != 0) throw new IllegalStateException(readText());
            int count = output.readInt(), columns = output.readInt();
            List<String[]> rows = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                String[] row = new String[columns];
                for (int j = 0; j < columns; j++) row[j] = readText();
                rows.add(row);
            }
            return rows;
        } catch (IOException e) {
            throw new UncheckedIOException("Нет связи с SQLite", e);
        }
    }
    <T> T transaction(boolean writes, Supplier<T> action) {
        query(writes ? "BEGIN IMMEDIATE" : "BEGIN");
        try {
            T result = action.get();
            query("COMMIT");
            return result;
        } catch (RuntimeException e) {
            query("ROLLBACK");
            throw e;
        }
    }
    @Override public void close() throws IOException {
        input.close();
        output.close();
        try { worker.waitFor(); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
