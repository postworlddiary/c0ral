package postworlddiary.c0ral.backup;

import postworlddiary.c0ral.C0ralPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Creates timestamped zip backups of worlds, plugins, and server files, optionally on a timer
 * and optionally uploaded to a configured cloud provider.
 */
public final class BackupManager {

    private static final DateTimeFormatter NAME_FORMAT =
            DateTimeFormatter.ofPattern("MMMM-d-yyyy-hhmma", Locale.US);
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US);

    private final C0ralPlugin plugin;
    private final CloudUploader cloudUploader;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private BukkitTask autoTask;

    public BackupManager(C0ralPlugin plugin) {
        this.plugin = plugin;
        this.cloudUploader = new CloudUploader(plugin);
    }

    public void start() {
        stop();
        FileConfiguration config = plugin.getConfig();
        if (!config.getBoolean("backups.auto.enabled", true)) {
            return;
        }

        long intervalMinutes = Math.max(1L, config.getLong("backups.auto.interval-minutes", 360L));
        long initialMinutes = Math.max(0L, config.getLong("backups.auto.initial-delay-minutes", 5L));
        long intervalTicks = Math.min(Long.MAX_VALUE / 2, intervalMinutes * 60L * 20L);
        long delayTicks = Math.max(1L, Math.min(Long.MAX_VALUE / 2, initialMinutes * 60L * 20L));

        autoTask = Bukkit.getScheduler().runTaskTimer(
                plugin, () -> startBackup(false, null), delayTicks, intervalTicks);
    }

    public void stop() {
        if (autoTask != null) {
            autoTask.cancel();
            autoTask = null;
        }
    }

    public boolean isRunning() {
        return running.get();
    }

    public boolean startManualBackup(CommandSender sender) {
        return startBackup(true, sender);
    }

    private boolean startBackup(boolean manual, CommandSender notify) {
        if (!running.compareAndSet(false, true)) {
            if (notify != null) {
                notifySender(notify, Component.text("A backup is already running.", NamedTextColor.RED));
            }
            return false;
        }

        BackupPlan plan;
        try {
            plan = buildPlan();
        } catch (Exception ex) {
            running.set(false);
            plugin.getLogger().log(Level.SEVERE, "Could not prepare backup", ex);
            notifySender(notify, Component.text(
                    "Backup failed to start: " + ex.getMessage(), NamedTextColor.RED));
            return false;
        }

        if (notify != null) {
            notifySender(notify, Component.text("Backup started...", NamedTextColor.GRAY));
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> runBackup(plan, manual, notify));
        return true;
    }

    private BackupPlan buildPlan() throws IOException {
        FileConfiguration config = plugin.getConfig();
        Path serverRoot = plugin.getServer().getWorldContainer()
                .toPath().toAbsolutePath().normalize();
        Path backupDir = resolveBackupDirectory();
        Files.createDirectories(backupDir);

        String serverName = sanitizeName(config.getString("backups.server-name", "server"));
        if (serverName.isBlank()) {
            serverName = "server";
        }
        String baseName = serverName + "-"
                + NAME_FORMAT.format(LocalDateTime.now()).toLowerCase(Locale.ROOT);
        Path zipPath = uniqueZipPath(backupDir, baseName);

        List<RootEntry> roots = new ArrayList<>();

        if (config.getBoolean("backups.include.worlds", true)) {
            Set<Path> worldFolders = new LinkedHashSet<>();
            for (World world : Bukkit.getWorlds()) {
                worldFolders.add(world.getWorldFolder().toPath().toAbsolutePath().normalize());
            }
            try (Stream<Path> children = Files.list(serverRoot)) {
                children.filter(Files::isDirectory)
                        .filter(path -> Files.exists(path.resolve("level.dat")))
                        .map(path -> path.toAbsolutePath().normalize())
                        .forEach(worldFolders::add);
            } catch (IOException ignored) {
                // Loaded worlds above are still backed up.
            }
            for (Path worldFolder : worldFolders) {
                if (Files.isDirectory(worldFolder) && !worldFolder.startsWith(backupDir)) {
                    roots.add(new RootEntry(worldFolder, worldFolder.getFileName().toString()));
                }
            }
        }

        if (config.getBoolean("backups.include.plugins", true)) {
            Path dataFolder = plugin.getDataFolder().toPath().toAbsolutePath().normalize();
            Path pluginsDir = dataFolder.getParent();
            if (pluginsDir != null && Files.isDirectory(pluginsDir)
                    && !pluginsDir.startsWith(backupDir)) {
                roots.add(new RootEntry(pluginsDir, "plugins"));
            }
        }

        if (config.getBoolean("backups.include.server-files", true)) {
            List<String> names = List.of(
                    "server.properties", "bukkit.yml", "spigot.yml", "paper.yml",
                    "commands.yml", "permissions.yml", "help.yml", "ops.json",
                    "whitelist.json", "banned-players.json", "banned-ips.json", "eula.txt");
            for (String name : names) {
                Path file = serverRoot.resolve(name);
                if (Files.isRegularFile(file)) {
                    roots.add(new RootEntry(file, name));
                }
            }
            Path configDir = serverRoot.resolve("config");
            if (Files.isDirectory(configDir)) {
                roots.add(new RootEntry(configDir, "config"));
            }
        }

        int keep = config.getInt("backups.keep", 10);
        return new BackupPlan(backupDir, zipPath, roots, keep, serverName);
    }

    private void runBackup(BackupPlan plan, boolean manual, CommandSender notify) {
        BackupStats stats = new BackupStats();
        Path tempFile = plan.backupDir().resolve(plan.zipPath().getFileName() + ".part");
        String cloudNote = "";

        try {
            Files.createDirectories(plan.backupDir());
            try (OutputStream out = Files.newOutputStream(tempFile,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
                 ZipOutputStream zip = new ZipOutputStream(out)) {
                Set<String> added = new HashSet<>();
                for (RootEntry root : plan.roots()) {
                    addRoot(zip, root, plan.backupDir(), stats, added);
                }
            }

            Files.move(tempFile, plan.zipPath(), StandardCopyOption.REPLACE_EXISTING);
            long size = Files.size(plan.zipPath());

            prune(plan.backupDir(), plan.prefix(), plan.keep());

            if (cloudUploader.isEnabled()
                    && (!manual || plugin.getConfig().getBoolean("backups.cloud.upload-manual", true))) {
                CloudUploader.Result result = cloudUploader.upload(plan.zipPath());
                if (result.success()) {
                    plugin.getLogger().info("Uploaded backup " + plan.zipPath().getFileName()
                            + " to cloud (" + result.message() + ").");
                    cloudNote = " Uploaded to cloud.";
                } else {
                    plugin.getLogger().warning("Cloud upload failed for " + plan.zipPath().getFileName()
                            + ": " + result.message());
                    cloudNote = " Cloud upload failed: " + result.message();
                }
            }

            String skippedNote = stats.skipped > 0
                    ? " (" + stats.skipped + " skipped while copying)"
                    : "";
            plugin.getLogger().info("Backup created: " + plan.zipPath().getFileName()
                    + " (" + humanSize(size) + ")" + skippedNote);

            notifySender(notify, Component.text("Backup created: ", NamedTextColor.GRAY)
                    .append(Component.text(plan.zipPath().getFileName().toString(), NamedTextColor.WHITE))
                    .append(Component.text(" (" + humanSize(size) + ")", NamedTextColor.GRAY))
                    .append(Component.text(cloudNote, cloudNote.contains("failed")
                            ? NamedTextColor.RED : NamedTextColor.GREEN)));
        } catch (Exception ex) {
            try {
                Files.deleteIfExists(tempFile);
            } catch (IOException ignored) {
                // Nothing else to clean up.
            }
            plugin.getLogger().log(Level.SEVERE, "Backup failed", ex);
            notifySender(notify, Component.text(
                    "Backup failed: " + (ex.getMessage() != null ? ex.getMessage() : ex.toString()),
                    NamedTextColor.RED));
        } finally {
            running.set(false);
        }
    }

    private void addRoot(ZipOutputStream zip, RootEntry entry, Path backupDir,
                         BackupStats stats, Set<String> added) {
        Path root = entry.path();
        if (!Files.exists(root)) {
            return;
        }
        if (Files.isDirectory(root)) {
            try (Stream<Path> stream = Files.walk(root)) {
                List<Path> paths = stream.sorted().toList();
                for (Path path : paths) {
                    Path normalized = path.toAbsolutePath().normalize();
                    if (normalized.startsWith(backupDir)) {
                        continue;
                    }
                    String relative = root.relativize(path).toString().replace('\\', '/');
                    String zipName = relative.isEmpty() ? entry.name() : entry.name() + "/" + relative;
                    addZipEntry(zip, path, zipName, stats, added);
                }
            } catch (IOException ex) {
                plugin.getLogger().warning("Could not scan " + root + " for backup: " + ex.getMessage());
            }
        } else {
            addZipEntry(zip, root, entry.name(), stats, added);
        }
    }

    private void addZipEntry(ZipOutputStream zip, Path path, String zipName,
                             BackupStats stats, Set<String> added) {
        try {
            if (Files.isDirectory(path)) {
                String directoryName = zipName.endsWith("/") ? zipName : zipName + "/";
                if (added.add(directoryName)) {
                    zip.putNextEntry(new ZipEntry(directoryName));
                    zip.closeEntry();
                }
                return;
            }
            if (!Files.isRegularFile(path)) {
                return;
            }
            if (!added.add(zipName)) {
                return;
            }

            long lastModified = Files.getLastModifiedTime(path).toMillis();
            try (InputStream in = Files.newInputStream(path)) {
                ZipEntry entry = new ZipEntry(zipName);
                entry.setTime(lastModified);
                zip.putNextEntry(entry);
                in.transferTo(zip);
                zip.closeEntry();
            }
            stats.files++;
            stats.bytes += Files.size(path);
        } catch (IOException ex) {
            stats.skipped++;
            added.remove(zipName);
            plugin.getLogger().fine("Skipped " + path + " in backup: " + ex.getMessage());
        }
    }

    private void prune(Path backupDir, String prefix, int keep) {
        if (keep <= 0 || !Files.isDirectory(backupDir)) {
            return;
        }

        try (Stream<Path> stream = Files.list(backupDir)) {
            List<Path> backups = stream
                    .filter(Files::isRegularFile)
                    .filter(path -> {
                        String name = path.getFileName().toString();
                        return name.startsWith(prefix + "-") && name.endsWith(".zip");
                    })
                    .sorted(Comparator.comparingLong(this::lastModified).reversed())
                    .toList();
            for (int i = keep; i < backups.size(); i++) {
                Path old = backups.get(i);
                try {
                    Files.deleteIfExists(old);
                    plugin.getLogger().info("Deleted old backup: " + old.getFileName());
                } catch (IOException ex) {
                    plugin.getLogger().warning("Could not delete old backup "
                            + old.getFileName() + ": " + ex.getMessage());
                }
            }
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not prune old backups: " + ex.getMessage());
        }
    }

    private long lastModified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException ex) {
            return 0L;
        }
    }

    public Path backupDirectory() {
        return resolveBackupDirectory();
    }

    private Path resolveBackupDirectory() {
        Path serverRoot = plugin.getServer().getWorldContainer()
                .toPath().toAbsolutePath().normalize();
        String configured = plugin.getConfig().getString("backups.directory", "backups");
        Path dir = Path.of(configured == null || configured.isBlank() ? "backups" : configured);
        if (!dir.isAbsolute()) {
            dir = serverRoot.resolve(dir);
        }
        return dir.toAbsolutePath().normalize();
    }

    public List<Path> listBackups() {
        Path dir = backupDirectory();
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(dir)) {
            return stream
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".zip"))
                    .sorted(Comparator.comparingLong(this::lastModified).reversed())
                    .toList();
        } catch (IOException ex) {
            return List.of();
        }
    }

    public String formatTimestamp(Path path) {
        return DATE_FORMAT.format(Instant.ofEpochMilli(lastModified(path))
                .atZone(ZoneId.systemDefault()));
    }

    public static String humanSize(long bytes) {
        if (bytes < 1024L) {
            return bytes + " B";
        }
        double value = bytes;
        String[] units = {"KB", "MB", "GB", "TB"};
        int index = -1;
        do {
            value /= 1024.0;
            index++;
        } while (value >= 1024.0 && index < units.length - 1);
        return String.format(Locale.ROOT, "%.1f %s", value, units[index]);
    }

    private Path uniqueZipPath(Path directory, String baseName) {
        Path candidate = directory.resolve(baseName + ".zip");
        int suffix = 2;
        while (Files.exists(candidate)) {
            candidate = directory.resolve(baseName + "-" + suffix + ".zip");
            suffix++;
        }
        return candidate;
    }

    private static String sanitizeName(String value) {
        if (value == null) {
            return "server";
        }
        String cleaned = value.trim().replaceAll("[^A-Za-z0-9._-]", "-");
        cleaned = cleaned.replaceAll("^-+", "").replaceAll("-+$", "");
        return cleaned;
    }

    private void notifySender(CommandSender sender, Component message) {
        if (sender == null) {
            return;
        }
        if (Bukkit.isPrimaryThread()) {
            sender.sendMessage(message);
            return;
        }
        try {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (plugin.isEnabled()) {
                    sender.sendMessage(message);
                }
            });
        } catch (RuntimeException ignored) {
            // Plugin is disabling; the log already has the result.
        }
    }

    private record RootEntry(Path path, String name) {
    }

    private record BackupPlan(Path backupDir, Path zipPath, List<RootEntry> roots,
                              int keep, String prefix) {
    }

    private static final class BackupStats {
        private long bytes;
        private int files;
        private int skipped;
    }
}
