package postworlddiary.c0ral.backup;

import postworlddiary.c0ral.C0ralPlugin;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Level;

/**
 * Uploads completed backup zips to cloud storage. Configured only through config.yml.
 * Supports any S3-compatible endpoint (AWS S3, Cloudflare R2, Backblaze B2, MinIO,
 * DigitalOcean Spaces) via SigV4, and generic HTTP(S) PUT/POST endpoints (for example
 * an Azure Blob SAS URL).
 */
public final class CloudUploader {

    private static final DateTimeFormatter AMZ_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final C0ralPlugin plugin;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public CloudUploader(C0ralPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("backups.cloud.enabled", false);
    }

    public Result upload(Path file) {
        try {
            FileConfiguration config = plugin.getConfig();
            String provider = config.getString("backups.cloud.provider", "s3");
            provider = provider == null ? "s3" : provider.trim().toLowerCase(Locale.ROOT);
            return switch (provider) {
                case "s3" -> uploadS3(config, file);
                case "http", "https" -> uploadHttp(config, file);
                default -> Result.failure("Unknown cloud provider '" + provider + "'");
            };
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Cloud upload failed", ex);
            String message = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
            return Result.failure(message);
        }
    }

    private Result uploadHttp(FileConfiguration config, Path file) throws Exception {
        String url = config.getString("backups.cloud.http.url", "");
        if (url == null || url.isBlank()) {
            return Result.failure("backups.cloud.http.url is empty");
        }

        String filename = file.getFileName().toString();
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        String target = url.contains("%filename%")
                ? url.replace("%filename%", encoded)
                : url.endsWith("/") ? url + encoded : url;

        String method = config.getString("backups.cloud.http.method", "PUT");
        method = method == null ? "PUT" : method.trim().toUpperCase(Locale.ROOT);

        ConfigurationSection headers = config.getConfigurationSection("backups.cloud.http.headers");
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(target))
                .timeout(Duration.ofMinutes(10));
        if (headers != null) {
            for (String key : headers.getKeys(false)) {
                builder.setHeader(key, headers.getString(key, ""));
            }
        }
        if (!hasHeader(headers, "Content-Type")) {
            builder.setHeader("Content-Type", "application/zip");
        }

        HttpRequest.BodyPublisher body = HttpRequest.BodyPublishers.ofFile(file);
        if (method.equals("POST")) {
            builder.POST(body);
        } else {
            builder.PUT(body);
        }

        HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 200 && response.statusCode() < 300) {
            return Result.success("HTTP " + response.statusCode());
        }
        return Result.failure("HTTP " + response.statusCode() + bodySuffix(response.body()));
    }

    private Result uploadS3(FileConfiguration config, Path file) throws Exception {
        ConfigurationSection s3 = config.getConfigurationSection("backups.cloud.s3");
        if (s3 == null) {
            return Result.failure("backups.cloud.s3 section is missing");
        }

        String region = valueOrDefault(s3.getString("region"), "us-east-1").trim();
        String bucket = valueOrDefault(s3.getString("bucket"), "").trim();
        String accessKey = valueOrDefault(s3.getString("access-key-id"), "").trim();
        String secretKey = valueOrDefault(s3.getString("secret-access-key"), "").trim();
        String sessionToken = valueOrDefault(s3.getString("session-token"), "").trim();

        if (bucket.isBlank() || accessKey.isBlank() || secretKey.isBlank()) {
            return Result.failure("S3 bucket, access-key-id, and secret-access-key are required");
        }

        String endpoint = valueOrDefault(s3.getString("endpoint"), "").trim();
        String scheme = "https";
        String host;
        if (endpoint.isBlank()) {
            host = "s3." + region + ".amazonaws.com";
        } else {
            String endpointUrl = endpoint.contains("://") ? endpoint : "https://" + endpoint;
            URI uri = URI.create(endpointUrl);
            scheme = uri.getScheme() != null ? uri.getScheme() : "https";
            if (uri.getHost() == null) {
                return Result.failure("Invalid S3 endpoint");
            }
            host = uri.getHost();
            int port = uri.getPort();
            boolean defaultPort = (scheme.equals("https") && port == 443)
                    || (scheme.equals("http") && port == 80);
            if (port != -1 && !defaultPort) {
                host = host + ":" + port;
            }
        }

        boolean pathStyle = s3.getBoolean("path-style", false);
        String keyPrefix = valueOrDefault(s3.getString("key-prefix"), "");
        if (!keyPrefix.isEmpty() && !keyPrefix.endsWith("/")) {
            keyPrefix += "/";
        }
        String key = keyPrefix + file.getFileName();
        String encodedKey = encodePath(key);

        String requestHost;
        String canonicalUri;
        if (pathStyle) {
            requestHost = host;
            canonicalUri = "/" + encodePathSegment(bucket) + "/" + encodedKey;
        } else {
            String hostName = host;
            String portPart = "";
            int colon = host.lastIndexOf(':');
            if (colon > -1 && colon > host.lastIndexOf(']')) {
                hostName = host.substring(0, colon);
                portPart = host.substring(colon);
            }
            requestHost = bucket + "." + hostName + portPart;
            canonicalUri = "/" + encodedKey;
        }

        String payloadHash = sha256Hex(file);
        Instant now = Instant.now();
        String amzDate = AMZ_DATE.format(now);
        String dateStamp = DATE_STAMP.format(now);

        Map<String, String> signedHeaderMap = new TreeMap<>();
        signedHeaderMap.put("host", requestHost);
        signedHeaderMap.put("x-amz-content-sha256", payloadHash);
        signedHeaderMap.put("x-amz-date", amzDate);
        if (!sessionToken.isBlank()) {
            signedHeaderMap.put("x-amz-security-token", sessionToken);
        }

        StringBuilder canonicalHeaders = new StringBuilder();
        StringBuilder signedHeaders = new StringBuilder();
        for (Map.Entry<String, String> entry : signedHeaderMap.entrySet()) {
            canonicalHeaders.append(entry.getKey()).append(':').append(entry.getValue().trim()).append('\n');
            if (signedHeaders.length() > 0) {
                signedHeaders.append(';');
            }
            signedHeaders.append(entry.getKey());
        }

        String canonicalRequest = "PUT\n"
                + canonicalUri + "\n"
                + "\n"
                + canonicalHeaders
                + "\n"
                + signedHeaders + "\n"
                + payloadHash;

        String scope = dateStamp + "/" + region + "/s3/aws4_request";
        String stringToSign = "AWS4-HMAC-SHA256\n"
                + amzDate + "\n"
                + scope + "\n"
                + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));

        byte[] signingKey = hmacSha256(("AWS4" + secretKey).getBytes(StandardCharsets.UTF_8), dateStamp);
        signingKey = hmacSha256(signingKey, region);
        signingKey = hmacSha256(signingKey, "s3");
        signingKey = hmacSha256(signingKey, "aws4_request");
        String signature = HexFormat.of().formatHex(hmacSha256(signingKey, stringToSign));

        String authorization = "AWS4-HMAC-SHA256 Credential=" + accessKey + "/" + scope
                + ", SignedHeaders=" + signedHeaders + ", Signature=" + signature;

        String url = scheme + "://" + requestHost + canonicalUri;
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(10))
                .setHeader("x-amz-content-sha256", payloadHash)
                .setHeader("x-amz-date", amzDate)
                .setHeader("Authorization", authorization)
                .PUT(HttpRequest.BodyPublishers.ofFile(file));
        if (!sessionToken.isBlank()) {
            builder.setHeader("x-amz-security-token", sessionToken);
        }

        HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 200 && response.statusCode() < 300) {
            return Result.success("S3 " + response.statusCode());
        }
        return Result.failure("S3 " + response.statusCode() + bodySuffix(response.body()));
    }

    private static boolean hasHeader(ConfigurationSection headers, String name) {
        if (headers == null) {
            return false;
        }
        for (String key : headers.getKeys(false)) {
            if (key.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    private static String valueOrDefault(String value, String fallback) {
        return value == null ? fallback : value;
    }

    private static String bodySuffix(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        String trimmed = body.replaceAll("\\s+", " ").trim();
        return ": " + (trimmed.length() > 200 ? trimmed.substring(0, 200) + "..." : trimmed);
    }

    private static String encodePath(String path) {
        String[] parts = path.split("/", -1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                out.append('/');
            }
            out.append(encodePathSegment(parts[i]));
        }
        return out.toString();
    }

    private static String encodePathSegment(String value) {
        StringBuilder out = new StringBuilder();
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 0xFF;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '.' || c == '~') {
                out.append((char) c);
            } else {
                out.append('%').append(String.format("%02X", c));
            }
        }
        return out.toString();
    }

    private static String sha256Hex(Path file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static String sha256Hex(byte[] bytes) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(bytes));
    }

    private static byte[] hmacSha256(byte[] key, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }

    public record Result(boolean success, String message) {
        public static Result success(String message) {
            return new Result(true, message);
        }

        public static Result failure(String message) {
            return new Result(false, message);
        }
    }
}
