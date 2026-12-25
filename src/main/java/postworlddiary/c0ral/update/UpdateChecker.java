package postworlddiary.c0ral.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;
import postworlddiary.c0ral.C0ralPlugin;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Checks the GitHub releases page for a newer c0ral version and can download it.
 */
public final class UpdateChecker {

    private static final String RELEASES_URL =
            "https://api.github.com/repos/postworlddiary/c0ral/releases?per_page=10";
    private static final String RELEASES_PAGE = "https://github.com/postworlddiary/c0ral/releases";
    private static final long CHECK_PERIOD_TICKS = 20L * 60L * 60L;

    private final C0ralPlugin plugin;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private volatile UpdateInfo availableUpdate;
    private volatile boolean lastCheckFailed;
    private volatile Consumer<UpdateInfo> updateListener;
    private volatile String announcedVersion;
    private BukkitTask task;

    public UpdateChecker(C0ralPlugin plugin) {
        this.plugin = plugin;
    }

    public UpdateInfo availableUpdate() {
        return availableUpdate;
    }

    public boolean lastCheckFailed() {
        return lastCheckFailed;
    }

    public void setUpdateListener(Consumer<UpdateInfo> updateListener) {
        this.updateListener = updateListener;
    }

    private void publishUpdate(UpdateInfo info) {
        availableUpdate = info;
        if (info == null) {
            return;
        }
        Consumer<UpdateInfo> listener = updateListener;
        if (listener == null || info.version().equals(announcedVersion)) {
            return;
        }
        announcedVersion = info.version();
        runOnMain(() -> listener.accept(info));
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin,
                () -> Thread.ofVirtual().name("c0ral-update-check")
                        .start(() -> publishUpdate(fetchLatest())),
                40L, CHECK_PERIOD_TICKS);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /**
     * Runs a fresh update check off the main thread, then invokes {@code callback} on the main thread.
     */
    public void refresh(Consumer<UpdateInfo> callback) {
        Thread.ofVirtual().name("c0ral-update-check").start(() -> {
            UpdateInfo info = fetchLatest();
            availableUpdate = info;
            if (callback != null) {
                runOnMain(() -> callback.accept(info));
            }
        });
    }

    public void downloadAndInstall(UpdateInfo info, Consumer<InstallResult> callback) {
        Thread.ofVirtual().name("c0ral-update-download").start(() -> {
            InstallResult result = install(info);
            if (callback != null) {
                runOnMain(() -> callback.accept(result));
            }
        });
    }

    private void runOnMain(Runnable task) {
        try {
            Bukkit.getScheduler().runTask(plugin, task);
        } catch (RuntimeException ignored) {
            // Plugin disabled while the network task was running.
        }
    }

    private UpdateInfo fetchLatest() {
        try {
            String currentText = plugin.getPluginMeta().getVersion();
            C0ralVersion current = C0ralVersion.parse(currentText);
            if (current == null) {
                lastCheckFailed = true;
                return null;
            }

            HttpResponse<String> response = null;
            String failure = null;
            for (int attempt = 1; attempt <= 3; attempt++) {
                try {
                    HttpRequest request = HttpRequest.newBuilder(
                                    URI.create(RELEASES_URL + "&cb=" + System.nanoTime()
                                            + "-" + attempt))
                            .timeout(Duration.ofSeconds(20))
                            .header("Accept", "application/vnd.github+json")
                            .header("User-Agent", "c0ral/" + currentText)
                            .GET()
                            .build();
                    response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                    if (response.statusCode() == 200) {
                        break;
                    }
                    failure = "HTTP " + response.statusCode();
                    if (response.statusCode() < 500 && response.statusCode() != 429) {
                        break;
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    failure = "interrupted";
                    break;
                } catch (Exception ex) {
                    failure = ex.getClass().getSimpleName()
                            + (ex.getMessage() == null ? "" : ": " + ex.getMessage());
                }
                if (attempt < 3) {
                    try {
                        Thread.sleep(1_000L);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        failure = "interrupted";
                        break;
                    }
                }
            }
            if (response == null || response.statusCode() != 200) {
                lastCheckFailed = true;
                plugin.getLogger().warning("c0ral update check failed: "
                        + (failure == null ? "no response from GitHub" : failure));
                return null;
            }

            JsonElement root = JsonParser.parseString(response.body());
            if (!root.isJsonArray()) {
                lastCheckFailed = true;
                return null;
            }

            UpdateInfo newest = null;
            C0ralVersion newestVersion = null;
            JsonArray releases = root.getAsJsonArray();
            for (JsonElement element : releases) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject release = element.getAsJsonObject();
                if (release.has("draft") && release.get("draft").getAsBoolean()) {
                    continue;
                }
                if (!release.has("tag_name") || release.get("tag_name").isJsonNull()) {
                    continue;
                }
                C0ralVersion candidate = C0ralVersion.parse(release.get("tag_name").getAsString());
                if (candidate == null || candidate.compareTo(current) <= 0) {
                    continue;
                }
                if (newestVersion == null || candidate.compareTo(newestVersion) > 0) {
                    String releaseUrl = stringValue(release, "html_url");
                    if (releaseUrl == null) {
                        releaseUrl = RELEASES_PAGE;
                    }
                    String assetName = null;
                    String downloadUrl = null;
                    String sha256 = null;
                    if (release.has("assets") && release.get("assets").isJsonArray()) {
                        for (JsonElement assetElement : release.getAsJsonArray("assets")) {
                            if (!assetElement.isJsonObject()) {
                                continue;
                            }
                            JsonObject asset = assetElement.getAsJsonObject();
                            String name = stringValue(asset, "name");
                            String url = stringValue(asset, "browser_download_url");
                            if (name == null || url == null
                                    || !name.toLowerCase(Locale.ROOT).endsWith(".jar")) {
                                continue;
                            }
                            String digest = stringValue(asset, "digest");
                            String hash = null;
                            if (digest != null) {
                                int colon = digest.indexOf(':');
                                if (colon > 0 && digest.substring(0, colon).equalsIgnoreCase("sha256")) {
                                    hash = digest.substring(colon + 1).trim().toLowerCase(Locale.ROOT);
                                } else if (digest.matches("[0-9a-fA-F]{64}")) {
                                    hash = digest.toLowerCase(Locale.ROOT);
                                }
                            }
                            assetName = name;
                            downloadUrl = url;
                            sha256 = hash;
                            if (name.toLowerCase(Locale.ROOT).contains("c0ral")) {
                                break;
                            }
                        }
                    }
                    newest = new UpdateInfo(candidate.display(), releaseUrl, assetName, downloadUrl, sha256);
                    newestVersion = candidate;
                }
            }
            lastCheckFailed = false;
            return newest;
        } catch (Exception ex) {
            lastCheckFailed = true;
            plugin.getLogger().warning("c0ral update check failed: "
                    + ex.getClass().getSimpleName()
                    + (ex.getMessage() == null ? "" : ": " + ex.getMessage()));
            return null;
        }
    }

    private InstallResult install(UpdateInfo info) {
        if (!info.canInstall()) {
            return new InstallResult(false, "The latest release has no downloadable jar with a SHA-256 digest.");
        }
        try {
            byte[] data = null;
            String expectedHash = info.sha256();
            String downloadUrl = info.downloadUrl();
            long cacheToken = System.nanoTime();
            for (int attempt = 1; attempt <= 3; attempt++) {
                String attemptUrl = cacheBustedUrl(downloadUrl, attempt, cacheToken);
                HttpRequest request = HttpRequest.newBuilder(URI.create(attemptUrl))
                        .timeout(Duration.ofSeconds(60))
                        .header("Accept", "application/octet-stream")
                        .header("User-Agent", "c0ral/" + plugin.getPluginMeta().getVersion())
                        .GET()
                        .build();
                HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
                if (response.statusCode() != 200) {
                    return new InstallResult(false, "Download failed (HTTP " + response.statusCode() + ").");
                }

                byte[] candidate = response.body();
                String actual = sha256Hex(candidate);
                if (actual.equalsIgnoreCase(expectedHash)) {
                    data = candidate;
                    break;
                }
                plugin.getLogger().warning("c0ral update checksum mismatch for " + info.version()
                        + " on attempt " + attempt + "/3: expected " + expectedHash + ", got " + actual);
                if (attempt < 3) {
                    UpdateInfo fresh = fetchLatest();
                    if (fresh != null && fresh.canInstall() && fresh.version().equals(info.version())) {
                        expectedHash = fresh.sha256();
                        downloadUrl = fresh.downloadUrl();
                    }
                    try {
                        Thread.sleep(1_500L);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
            if (data == null) {
                return new InstallResult(false, "Checksum mismatch; update was not installed.");
            }

            Path jarPath = plugin.getJarFile().toPath().toAbsolutePath().normalize();
            Path updateDir = plugin.getDataFolder().toPath().resolve("update");
            Files.createDirectories(updateDir);

            String fileName = info.assetName();
            if (fileName == null || fileName.isBlank() || !fileName.endsWith(".jar")
                    || fileName.contains("/") || fileName.contains("\\") || fileName.contains("..")) {
                fileName = "c0ral-" + info.version() + ".jar";
            }
            Path verified = updateDir.resolve(fileName);
            Files.write(verified, data, StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);

            try {
                Path backup = jarPath.resolveSibling(jarPath.getFileName().toString() + ".backup");
                if (Files.exists(jarPath)) {
                    Files.copy(jarPath, backup, StandardCopyOption.REPLACE_EXISTING);
                }
                Path temp = jarPath.resolveSibling(jarPath.getFileName().toString() + ".new");
                Files.write(temp, data, StandardOpenOption.CREATE,
                        StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
                Files.move(temp, jarPath, StandardCopyOption.REPLACE_EXISTING);
                return new InstallResult(true, "Downloaded and verified " + info.version()
                        + ". Installed as " + jarPath.getFileName()
                        + ". Restart the server to finish updating.");
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING,
                        "Could not replace the running plugin jar; verified copy kept at " + verified, ex);
                return new InstallResult(true, "Downloaded and verified " + info.version()
                        + ". Could not replace the running jar automatically; verified copy saved to "
                        + verified + ". Restart the server after replacing the plugin jar.");
            }
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "c0ral update download failed", ex);
            return new InstallResult(false, "Update failed: " + ex.getMessage());
        }
    }

    private static String cacheBustedUrl(String url, int attempt, long token) {
        String separator = url.contains("?") ? "&" : "?";
        return url + separator + "c0ral_attempt=" + attempt + "-" + token;
    }

    private static String stringValue(JsonObject object, String key) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return null;
        }
        JsonElement value = object.get(key);
        return value.isJsonPrimitive() ? value.getAsString() : null;
    }

    private static String sha256Hex(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    public record UpdateInfo(String version, String url, String assetName, String downloadUrl,
                             String sha256) {
        public boolean canInstall() {
            return downloadUrl != null && !downloadUrl.isBlank()
                    && sha256 != null && !sha256.isBlank();
        }
    }

    public record InstallResult(boolean success, String message) {
    }
}
