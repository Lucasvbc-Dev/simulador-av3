package com.filesim.journal;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;


public class JournalEntry {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    public enum Status { PENDING, COMMITTED, ABORTED }

    public enum OperationType {
        CREATE_FILE, CREATE_DIR,
        DELETE_FILE, DELETE_DIR,
        RENAME_FILE, RENAME_DIR,
        COPY_FILE, COPY_DIR,
        WRITE_FILE
    }

    private final long id;
    private final OperationType operation;
    private final String sourcePath;
    private final String destinationPath;
    private final String extraData;
    private final LocalDateTime timestamp;
    private Status status;

    public JournalEntry(long id, OperationType operation,
                        String sourcePath, String destinationPath,
                        String extraData) {
        this.id = id;
        this.operation = operation;
        this.sourcePath = sourcePath;
        this.destinationPath = destinationPath;
        this.extraData = extraData;
        this.timestamp = LocalDateTime.now();
        this.status = Status.PENDING;
    }


    public long getId()                  { return id; }
    public OperationType getOperation()  { return operation; }
    public String getSourcePath()        { return sourcePath; }
    public String getDestinationPath()   { return destinationPath; }
    public String getExtraData()         { return extraData; }
    public LocalDateTime getTimestamp()  { return timestamp; }
    public Status getStatus()            { return status; }


    public void commit()  { this.status = Status.COMMITTED; }
    public void abort()   { this.status = Status.ABORTED; }



    public String serialize() {
        return String.format("%d|%s|%s|%s|%s|%s|%s",
                id,
                timestamp.format(FMT),
                status.name(),
                operation.name(),
                sourcePath,
                destinationPath != null ? destinationPath : "",
                extraData != null ? extraData.replace("\n", "\\n").replace("|", "\\|") : "");
    }


    public static JournalEntry deserialize(String line) {
        String[] parts = line.split("\\|", 7);
        if (parts.length < 7) throw new IllegalArgumentException("Linha de journal inválida: " + line);

        long id            = Long.parseLong(parts[0]);
        LocalDateTime ts   = LocalDateTime.parse(parts[1], FMT);
        Status status      = Status.valueOf(parts[2]);
        OperationType op   = OperationType.valueOf(parts[3]);
        String src         = parts[4];
        String dst         = parts[5].isEmpty() ? null : parts[5];
        String extra       = parts[6].replace("\\n", "\n").replace("\\|", "|");

        JournalEntry entry = new JournalEntry(id, op, src, dst, extra.isEmpty() ? null : extra);
        entry.status = status;
        // Override the auto-set timestamp with the persisted one
        try {
            java.lang.reflect.Field f = JournalEntry.class.getDeclaredField("timestamp");
            f.setAccessible(true);
            f.set(entry, ts);
        } catch (Exception ignored) { /* mantém timestamp atual se falhar */ }

        return entry;
    }

    @Override
    public String toString() {
        return String.format("[#%04d] %s  %-12s  %-20s  %s → %s",
                id,
                timestamp.format(FMT),
                status.name(),
                operation.name(),
                sourcePath,
                destinationPath != null ? destinationPath : "(none)");
    }
}
