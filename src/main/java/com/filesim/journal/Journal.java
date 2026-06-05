package com.filesim.journal;

import java.io.*;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

public class Journal {

    private static final String JOURNAL_EXTENSION = ".journal";

    private final String journalFilePath;
    private final List<JournalEntry> entries;
    private final AtomicLong idSequence;

    public Journal(String fsFilePath) {
        this.journalFilePath = fsFilePath + JOURNAL_EXTENSION;
        this.entries = new ArrayList<>();
        this.idSequence = new AtomicLong(0);
        loadFromDisk();
    }


    public JournalEntry begin(JournalEntry.OperationType op,
                              String src, String dst, String extraData) {
        JournalEntry entry = new JournalEntry(idSequence.incrementAndGet(), op, src, dst, extraData);
        entries.add(entry);
        appendToDisk(entry);
        return entry;
    }


    public void commit(JournalEntry entry) {
        entry.commit();
        rewriteDisk();
    }


    public void abort(JournalEntry entry) {
        entry.abort();
        rewriteDisk();
    }



    public List<JournalEntry> getAllEntries() {
        return Collections.unmodifiableList(entries);
    }

    public List<JournalEntry> getPendingEntries() {
        List<JournalEntry> pending = new ArrayList<>();
        for (JournalEntry e : entries) {
            if (e.getStatus() == JournalEntry.Status.PENDING) pending.add(e);
        }
        return pending;
    }

    public List<JournalEntry> getCommittedEntries() {
        List<JournalEntry> committed = new ArrayList<>();
        for (JournalEntry e : entries) {
            if (e.getStatus() == JournalEntry.Status.COMMITTED) committed.add(e);
        }
        return committed;
    }

    public int size() { return entries.size(); }

    public void clear() {
        entries.clear();
        idSequence.set(0);
        rewriteDisk();
    }


    private void appendToDisk(JournalEntry entry) {
        try (BufferedWriter bw = new BufferedWriter(
                new FileWriter(journalFilePath, true))) {
            bw.write(entry.serialize());
            bw.newLine();
        } catch (IOException e) {
            System.err.println("[JOURNAL] Aviso: não foi possível persistir entrada: " + e.getMessage());
        }
    }

    private void rewriteDisk() {
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(journalFilePath, false))) {
            for (JournalEntry e : entries) {
                bw.write(e.serialize());
                bw.newLine();
            }
        } catch (IOException e) {
            System.err.println("[JOURNAL] Aviso: não foi possível reescrever journal: " + e.getMessage());
        }
    }

    private void loadFromDisk() {
        Path path = Paths.get(journalFilePath);
        if (!Files.exists(path)) return;

        try (BufferedReader br = new BufferedReader(new FileReader(journalFilePath))) {
            String line;
            long maxId = 0;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                try {
                    JournalEntry entry = JournalEntry.deserialize(line);
                    entries.add(entry);
                    if (entry.getId() > maxId) maxId = entry.getId();
                } catch (Exception e) {
                    System.err.println("[JOURNAL] Linha ignorada (corrompida): " + line);
                }
            }
            idSequence.set(maxId);
        } catch (IOException e) {
            System.err.println("[JOURNAL] Não foi possível carregar journal: " + e.getMessage());
        }
    }

    public String getJournalFilePath() {
        return journalFilePath;
    }


    public void printAll() {
        if (entries.isEmpty()) {
            System.out.println("  (journal vazio)");
            return;
        }
        System.out.println("  " + "─".repeat(90));
        System.out.printf("  %-6s %-23s %-12s %-20s %-20s %s%n",
                "ID", "Timestamp", "Status", "Operação", "Origem", "Destino");
        System.out.println("  " + "─".repeat(90));
        for (JournalEntry e : entries) {
            String status = e.getStatus() == JournalEntry.Status.COMMITTED ? "✔ COMMITTED"
                    : e.getStatus() == JournalEntry.Status.ABORTED ? "✘ ABORTED" : "… PENDING";
            System.out.printf("  #%-5d %-23s %-12s %-20s %-20s %s%n",
                    e.getId(),
                    e.getTimestamp().toString().substring(0, 23),
                    status,
                    e.getOperation(),
                    e.getSourcePath(),
                    e.getDestinationPath() != null ? e.getDestinationPath() : "—");
        }
        System.out.println("  " + "─".repeat(90));
    }
}
