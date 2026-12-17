package org.badlion.titans;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.UUID;

/** Shares the launcher's per-UUID proof lock. The files contain no account credentials. */
public final class SessionJoinCoordinator {
    private SessionJoinCoordinator() {}

    public static Guard acquire(UUID account, Duration timeout) throws IOException {
        Path directory = directory();
        Files.createDirectories(directory);
        FileChannel channel = FileChannel.open(directory.resolve(account + ".lock"),
                StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
        boolean acquired = false;
        long started = System.nanoTime(), limit = Math.min(timeout.toNanos(), Duration.ofSeconds(60).toNanos());
        try {
            while (true) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Session proof cancelled");
                try {
                    FileLock lock = channel.tryLock(0, Long.MAX_VALUE, false);
                    if (lock != null) { acquired = true; return new Guard(channel, lock); }
                } catch (OverlappingFileLockException busy) { /* Another worker in this JVM owns the proof. */ }
                if (System.nanoTime() - started >= limit) throw new IOException("Another Minecraft session proof is still running");
                try { Thread.sleep(25); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new InterruptedIOException("Session proof cancelled"); }
            }
        } finally { if (!acquired) channel.close(); }
    }

    private static Path directory() throws IOException {
        String local = System.getenv("LOCALAPPDATA");
        if (local != null && !local.isBlank()) return Path.of(local, "badlion-client", "session-joins");
        String home = System.getenv("HOME");
        if (home == null || home.isBlank()) home = System.getProperty("user.home");
        if (home == null || home.isBlank()) throw new IOException("No session coordination directory");
        return Path.of(home, ".cache", "badlion-client", "session-joins");
    }

    public static final class Guard implements AutoCloseable {
        private final FileChannel channel;
        private final FileLock lock;
        private Guard(FileChannel channel, FileLock lock) { this.channel = channel; this.lock = lock; }
        @Override public void close() throws IOException {
            try { if (lock.isValid()) lock.release(); } finally { channel.close(); }
        }
    }
}
