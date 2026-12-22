package postworlddiary.c0ral.storage;

import org.bukkit.Bukkit;
import postworlddiary.c0ral.C0ralPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Debounces runtime persistence and writes snapshots off the main server thread. Serializers run
 * on the main thread so they can safely read plugin-owned maps; only disk I/O happens async.
 */
public final class DebouncedFileSaver {

    private static final long DEFAULT_DELAY_TICKS = 40L;

    private final C0ralPlugin plugin;
    private final Path file;
    private final String description;
    private final Supplier<String> serializer;
    private final long delayTicks;
    private final AtomicBoolean scheduled = new AtomicBoolean(false);
    private final Object writeLock = new Object();
    private volatile boolean dirty;

    public DebouncedFileSaver(C0ralPlugin plugin, Path file, String description, Supplier<String> serializer) {
        this(plugin, file, description, serializer, DEFAULT_DELAY_TICKS);
    }

    public DebouncedFileSaver(C0ralPlugin plugin, Path file, String description,
                              Supplier<String> serializer, long delayTicks) {
        this.plugin = plugin;
        this.file = file;
        this.description = description;
        this.serializer = serializer;
        this.delayTicks = Math.max(1L, delayTicks);
    }

    public void markDirty() {
        dirty = true;
        if (!plugin.isEnabled()) {
            return;
        }
        if (!scheduled.compareAndSet(false, true)) {
            return;
        }
        try {
            Bukkit.getScheduler().runTaskLater(plugin, this::flushScheduled, delayTicks);
        } catch (RuntimeException ex) {
            scheduled.set(false);
        }
    }

    private void flushScheduled() {
        scheduled.set(false);
        if (!dirty) {
            return;
        }
        dirty = false;

        String content = snapshot();
        if (content == null) {
            return;
        }
        if (!plugin.isEnabled()) {
            write(content);
            return;
        }
        try {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> write(content));
        } catch (RuntimeException ex) {
            write(content);
        }
    }

    /**
     * Synchronous flush for plugin shutdown. Waits for any in-flight async write to finish first.
     */
    public void flushSync() {
        scheduled.set(false);
        dirty = false;
        String content = snapshot();
        if (content != null) {
            write(content);
        }
    }

    private String snapshot() {
        try {
            return serializer.get();
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not serialize " + description, ex);
            return null;
        }
    }

    private void write(String content) {
        synchronized (writeLock) {
            try {
                Path parent = file.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                Path temp = file.resolveSibling(file.getFileName().toString() + ".tmp");
                Files.writeString(temp, content, StandardCharsets.UTF_8);
                try {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "Could not save " + description, ex);
            }
        }
    }
}
