package io.github.jopojp.uplink.core.history;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

/**
 * Consistent copies of the history database in {@code <world>/uplink/backups/} (#30), named
 * {@code history-<UTC yyyyMMdd-HHmmss>.db}. Each runs on its own thread; only one at a time. A
 * copy is written to a temporary file first and renamed when complete, and only the newest
 * {@code keep} copies are kept.
 */
public final class HistoryBackups {
    private static final DateTimeFormatter NAME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);
    public static final int DEFAULT_KEEP = 3;

    private final HistoryDatabase database;
    private final Path directory;
    private final int keep;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean();

    public HistoryBackups(HistoryDatabase database, Path directory, int keep, Clock clock) {
        this.database = Objects.requireNonNull(database, "database");
        this.directory = Objects.requireNonNull(directory, "directory");
        if (keep < 1) {
            throw new IllegalArgumentException("keep at least one backup");
        }
        this.keep = keep;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Starts a backup; completes with the new file, or fails (history unavailable, I/O error, already running). */
    public CompletableFuture<Path> create() {
        CompletableFuture<Path> result = new CompletableFuture<>();
        if (!running.compareAndSet(false, true)) {
            result.completeExceptionally(new IllegalStateException("a history backup is already running"));
            return result;
        }
        Thread thread = new Thread(
                () -> {
                    try {
                        result.complete(copy());
                    } catch (Exception e) {
                        result.completeExceptionally(e);
                    } finally {
                        running.set(false);
                    }
                },
                "Uplink history backup");
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    private Path copy() throws Exception {
        Files.createDirectories(directory);
        Path target = directory.resolve("history-" + NAME.format(clock.instant()) + ".db");
        Path temporary = directory.resolve(target.getFileName() + ".tmp");
        try {
            Files.deleteIfExists(temporary);
            database.backupTo(temporary);
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporary);
        }
        prune();
        return target;
    }

    private void prune() throws IOException {
        List<Path> backups;
        try (Stream<Path> files = Files.list(directory)) {
            backups = files.filter(path -> {
                        String name = path.getFileName().toString();
                        return name.startsWith("history-") && name.endsWith(".db");
                    })
                    .sorted()
                    .toList();
        }
        for (Path old : backups.subList(0, Math.max(0, backups.size() - keep))) {
            Files.deleteIfExists(old);
        }
        // Left over when the server stopped during a backup.
        try (Stream<Path> files = Files.list(directory)) {
            for (Path stale : files.filter(path -> path.getFileName().toString().endsWith(".db.tmp"))
                    .toList()) {
                Files.deleteIfExists(stale);
            }
        }
    }
}
