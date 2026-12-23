package postworlddiary.c0ral.backup;

import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.moderation.ModerationDuration;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.scheduler.BukkitTask;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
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
import java.util.function.Consumer;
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

    private static final List<String> DEFAULT_WARNING_TIMES = List.of("30m", "15m", "5m", "1m");

    private final C0ralPlugin plugin;
    private final CloudUploader cloudUploader;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final List<Long> warningTimes = new ArrayList<>();
    private final List<String> warningLabels = new ArrayList<>();
    private BukkitTask autoTask;
    private int nextWarning = 0;
    private long nextAutoBackupAt = 0L;
    private long autoIntervalMs = 0L;
    private boolean autoRestart = true;
    private volatile boolean maintenanceMode = false;
    private List<Long> warningOffsetsMs = List.of(
            30L * 60_000L, 15L * 60_000L, 5L * 60_000L, 60_000L);

    public BackupManager(C0ralPlugin plugin) {
        this.plugin = plugin;
        this.cloudUploader = new CloudUploader(plugin);
    }

    public void start() {
        stop();
        FileConfiguration config = plugin.getConfig();
        loadWarningSettings(config);
        if (!config.getBoolean("backups.auto.enabled", false)) {
            nextAutoBackupAt = 0L;
            clearWarnings();
            return;
        }

        long intervalMinutes = Math.max(1L, config.getLong("backups.auto.interval-minutes", 360L));
        long initialMinutes = Math.max(0L, config.getLong("backups.auto.initial-delay-minutes", 5L));
        long now = System.currentTimeMillis();
        autoIntervalMs = intervalMinutes * 60_000L;
        autoRestart = config.getBoolean("backups.auto.restart", true);

        long target;
        if (autoRestart) {
            long latest = latestBackupTime();
            if (latest > 0L) {
                target = latest + autoIntervalMs;
                if (target <= now + 30_000L) {
                    // The scheduled backup was missed while the server was down. Give players
                    // the full warning window before restarting again.
                    target = now + 30L * 60_000L;
                }
            } else {
                target = now + initialMinutes * 60_000L;
            }
        } else {
            target = now + initialMinutes * 60_000L;
        }

        scheduleNext(now, target);
        autoTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAuto, 20L, 20L);
    }

    public void stop() {
        if (autoTask != null) {
            autoTask.cancel();
            autoTask = null;
        }
        nextAutoBackupAt = 0L;
        clearWarnings();
    }

    /**
     * Reloads warning times after /backup setup without resetting an already scheduled backup.
     */
    public void reloadWarnings() {
        loadWarningSettings(plugin.getConfig());
        if (nextAutoBackupAt > 0L && nextAutoBackupAt != Long.MAX_VALUE && autoRestart) {
            scheduleNext(System.currentTimeMillis(), nextAutoBackupAt);
        }
    }

    private void loadWarningSettings(FileConfiguration config) {
        if (!config.getBoolean("backups.auto.warnings.enabled", true)) {
            warningOffsetsMs = List.of();
            return;
        }
        List<String> raw = config.contains("backups.auto.warnings.times")
                ? config.getStringList("backups.auto.warnings.times")
                : DEFAULT_WARNING_TIMES;
        List<Long> offsets = new ArrayList<>();
        for (String entry : raw) {
            if (entry == null || entry.isBlank()) {
                continue;
            }
            Long millis = ModerationDuration.parse(entry);
            if (millis != null && millis > 0L && !offsets.contains(millis)) {
                offsets.add(millis);
            }
        }
        offsets.sort(Comparator.reverseOrder());
        warningOffsetsMs = List.copyOf(offsets);
    }

    public boolean isRunning() {
        return running.get();
    }

    /**
     * True while the automatic backup/restart sequence is in progress. New logins are refused with
     * {@link #maintenanceMessage()}.
     */
    public boolean isMaintenanceMode() {
        return maintenanceMode;
    }

    public Component maintenanceMessage() {
        return Component.text(
                "Server is currently backing up and restarting for maintenance.",
                NamedTextColor.RED);
    }

    public boolean startManualBackup(CommandSender sender) {
        return startBackup(true, sender, null);
    }

    private boolean startBackup(boolean manual, CommandSender notify, Consumer<Boolean> onFinished) {
        if (!running.compareAndSet(false, true)) {
            if (notify != null) {
                notifySender(notify, Component.text("A backup is already running.", NamedTextColor.RED));
            }
            return false;
        }

        List<Path> loadedWorlds = new ArrayList<>();
        for (World world : Bukkit.getWorlds()) {
            loadedWorlds.add(world.getWorldFolder().toPath().toAbsolutePath().normalize());
        }

        if (notify != null) {
            notifySender(notify, Component.text("Backup started...", NamedTextColor.GRAY));
        }
        try {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                BackupPlan plan;
                try {
                    plan = buildPlan(loadedWorlds);
                } catch (Exception ex) {
                    running.set(false);
                    plugin.getLogger().log(Level.SEVERE, "Could not prepare backup", ex);
                    notifySender(notify, Component.text(
                            "Backup failed to start: " + ex.getMessage(), NamedTextColor.RED));
                    finishCallback(onFinished, false);
                    return;
                }
                runBackup(plan, manual, notify, onFinished);
            });
        } catch (RuntimeException ex) {
            running.set(false);
            plugin.getLogger().log(Level.SEVERE, "Could not schedule backup", ex);
            notifySender(notify, Component.text(
                    "Backup failed to start: " + ex.getMessage(), NamedTextColor.RED));
            return false;
        }
        return true;
    }

    private void tickAuto() {
        if (!plugin.isEnabled()) {
            return;
        }
        if (nextAutoBackupAt <= 0L || nextAutoBackupAt == Long.MAX_VALUE) {
            return;
        }
        long now = System.currentTimeMillis();
        if (autoRestart) {
            while (nextWarning < warningTimes.size() && now >= warningTimes.get(nextWarning)) {
                String label = warningLabels.get(nextWarning);
                nextWarning++;
                broadcastWarning(label);
            }
        }
        if (now < nextAutoBackupAt || running.get()) {
            return;
        }
        if (autoRestart) {
            nextAutoBackupAt = Long.MAX_VALUE;
            startRestartBackup();
            return;
        }
        long target = now + autoIntervalMs;
        scheduleNext(now, target);
        startBackup(false, null, null);
    }

    private void startRestartBackup() {
        maintenanceMode = true;
        broadcastRestarting();
        boolean started = startBackup(false, null, success -> {
            if (success) {
                finishRestart();
                return;
            }
            maintenanceMode = false;
            long now = System.currentTimeMillis();
            scheduleNext(now, now + autoIntervalMs);
            Component message = Component.text("c0ral", C0ralColors.BRAND)
                    .append(Component.text(" backup failed. The restart was cancelled and maintenance mode is off.",
                            NamedTextColor.RED));
            for (Player online : Bukkit.getOnlinePlayers()) {
                online.sendMessage(message);
            }
            Bukkit.getConsoleSender().sendMessage(message);
        });
        if (!started) {
            maintenanceMode = false;
            long now = System.currentTimeMillis();
            scheduleNext(now, now + autoIntervalMs);
        }
    }

    private void finishRestart() {
        Component screen = maintenanceMessage();
        for (Player online : Bukkit.getOnlinePlayers()) {
            online.kick(screen, PlayerKickEvent.Cause.RESTART_COMMAND);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            plugin.getLogger().info("Restarting server for maintenance after automatic backup.");
            try {
                Bukkit.getServer().restart();
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.SEVERE, "Could not restart the server", ex);
                maintenanceMode = false;
            }
        }, 20L);
    }

    private void scheduleNext(long now, long target) {
        nextAutoBackupAt = target;
        clearWarnings();
        if (!autoRestart) {
            return;
        }
        for (long offsetMs : warningOffsetsMs) {
            long at = target - offsetMs;
            if (at >= now - 1_000L) {
                warningTimes.add(at);
                warningLabels.add(warningLabel(offsetMs));
            }
        }
    }

    private void clearWarnings() {
        warningTimes.clear();
        warningLabels.clear();
        nextWarning = 0;
    }

    private static String warningLabel(long millis) {
        if (millis >= 3_600_000L && millis % 3_600_000L == 0L) {
            long hours = millis / 3_600_000L;
            return hours == 1L ? "1 hour" : hours + " hours";
        }
        if (millis >= 60_000L && millis % 60_000L == 0L) {
            long minutes = millis / 60_000L;
            if (minutes == 1L) {
                return "1 minute";
            }
            if (minutes < 60L) {
                return minutes + " minutes";
            }
        }
        return ModerationDuration.format(millis);
    }

    private void broadcastWarning(String label) {
        Component message = Component.text("c0ral", C0ralColors.BRAND)
                .append(Component.text(" backup: ", NamedTextColor.GOLD))
                .append(Component.text("Server will backup and restart in " + label + ".",
                        NamedTextColor.YELLOW));
        for (Player online : Bukkit.getOnlinePlayers()) {
            online.sendMessage(message);
            online.playSound(online.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT,
                    SoundCategory.MASTER, 1.0f, 1.0f);
        }
        Bukkit.getConsoleSender().sendMessage(message);
    }

    private void broadcastRestarting() {
        Component message = Component.text("c0ral", C0ralColors.BRAND)
                .append(Component.text(" backup: ", NamedTextColor.GOLD))
                .append(Component.text("Restarting!", NamedTextColor.RED, TextDecoration.BOLD));
        for (Player online : Bukkit.getOnlinePlayers()) {
            online.sendMessage(message);
            online.playSound(online.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME,
                    SoundCategory.MASTER, 1.0f, 0.5f);
        }
        Bukkit.getConsoleSender().sendMessage(message);
    }

    private long latestBackupTime() {
        String configuredName = sanitizeName(plugin.getConfig().getString("backups.server-name", "server"));
        String serverName = configuredName.isBlank() ? "server" : configuredName;
        Path dir = resolveBackupDirectory();
        if (!Files.isDirectory(dir)) {
            return 0L;
        }
        long latest = 0L;
        try (Stream<Path> stream = Files.list(dir)) {
            List<Path> backups = stream
                    .filter(Files::isRegularFile)
                    .filter(path -> {
                        String name = path.getFileName().toString();
                        return name.startsWith(serverName + "-") && name.endsWith(".zip");
                    })
                    .toList();
            for (Path path : backups) {
                latest = Math.max(latest, lastModified(path));
            }
        } catch (IOException ignored) {
            // If the directory cannot be read, fall back to the initial delay.
        }
        return latest;
    }

    private void finishCallback(Consumer<Boolean> callback, boolean success) {
        if (callback == null) {
            return;
        }
        if (Bukkit.isPrimaryThread()) {
            callback.accept(success);
            return;
        }
        try {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (plugin.isEnabled()) {
                    callback.accept(success);
                }
            });
        } catch (RuntimeException ignored) {
            // Plugin is disabling; there is no server left to restart.
        }
    }

    private BackupPlan buildPlan(List<Path> loadedWorlds) throws IOException {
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
            Set<Path> worldFolders = new LinkedHashSet<>(loadedWorlds);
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

    private void runBackup(BackupPlan plan, boolean manual, CommandSender notify,
                           Consumer<Boolean> onFinished) {
        BackupStats stats = new BackupStats();
        Path tempFile = plan.backupDir().resolve(plan.zipPath().getFileName() + ".part");
        String cloudNote = "";
        boolean success = false;

        try {
            Files.createDirectories(plan.backupDir());
            try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(
                    Files.newOutputStream(tempFile, StandardOpenOption.CREATE,
                            StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE),
                    64 * 1024))) {
                Set<String> added = new HashSet<>();
                byte[] buffer = new byte[64 * 1024];
                for (RootEntry root : plan.roots()) {
                    addRoot(zip, root, plan.backupDir(), stats, added, buffer);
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
            success = true;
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
            finishCallback(onFinished, success);
        }
    }

    private void addRoot(ZipOutputStream zip, RootEntry entry, Path backupDir,
                         BackupStats stats, Set<String> added, byte[] buffer) {
        Path root = entry.path();
        if (!Files.exists(root)) {
            return;
        }
        if (Files.isDirectory(root)) {
            try (Stream<Path> stream = Files.walk(root)) {
                stream.forEach(path -> {
                    Path normalized = path.toAbsolutePath().normalize();
                    if (normalized.startsWith(backupDir)) {
                        return;
                    }
                    String relative = root.relativize(path).toString().replace('\\', '/');
                    String zipName = relative.isEmpty() ? entry.name() : entry.name() + "/" + relative;
                    addZipEntry(zip, path, zipName, stats, added, buffer);
                });
            } catch (IOException ex) {
                plugin.getLogger().warning("Could not scan " + root + " for backup: " + ex.getMessage());
            }
        } else {
            addZipEntry(zip, root, entry.name(), stats, added, buffer);
        }
    }

    private void addZipEntry(ZipOutputStream zip, Path path, String zipName,
                             BackupStats stats, Set<String> added, byte[] buffer) {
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
            try (InputStream in = new BufferedInputStream(Files.newInputStream(path), 64 * 1024)) {
                ZipEntry entry = new ZipEntry(zipName);
                entry.setTime(lastModified);
                zip.putNextEntry(entry);
                int read;
                long copied = 0L;
                while ((read = in.read(buffer)) != -1) {
                    zip.write(buffer, 0, read);
                    copied += read;
                }
                zip.closeEntry();
                stats.bytes += copied;
            }
            stats.files++;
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
