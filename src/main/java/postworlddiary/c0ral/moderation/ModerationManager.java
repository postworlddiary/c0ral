package postworlddiary.c0ral.moderation;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.storage.DebouncedFileSaver;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Stores moderation state and player connection history in moderation.yml:
 *
 * <ul>
 *   <li>active and past bans, IP bans, mutes, warnings, and kicks per player</li>
 *   <li>each player's known usernames and IP addresses (used for /history and alts)</li>
 *   <li>IP bans keyed by address</li>
 * </ul>
 *
 * All gameplay reads are served from memory. Writes are debounced through
 * {@link DebouncedFileSaver} so joins and commands never block the server on disk I/O.
 */
public final class ModerationManager {

    /** Warnings expire after 30 days unless an admin makes them permanent. */
    public static final long WARNING_DURATION_MS = 30L * 24L * 60L * 60L * 1000L;

    private final C0ralPlugin plugin;
    private final Path file;
    private final DebouncedFileSaver saver;

    private final Map<UUID, PlayerRecord> players = new HashMap<>();
    private final Map<UUID, Action> activeBans = new HashMap<>();
    private final Map<UUID, Action> activeMutes = new HashMap<>();
    private final Map<String, Action> ipBans = new HashMap<>();

    public ModerationManager(C0ralPlugin plugin) {
        this.plugin = plugin;
        this.file = plugin.getDataFolder().toPath().resolve("moderation.yml");
        this.saver = new DebouncedFileSaver(plugin, file, "moderation.yml", this::serialize);
    }

    public void load() {
        synchronized (this) {
            players.clear();
            activeBans.clear();
            activeMutes.clear();
            ipBans.clear();

            if (!Files.exists(file)) {
                return;
            }

            try {
                YamlConfiguration config = YamlConfiguration.loadConfiguration(file.toFile());

                ConfigurationSection playersSection = config.getConfigurationSection("players");
                if (playersSection != null) {
                    for (String key : playersSection.getKeys(false)) {
                        UUID uuid;
                        try {
                            uuid = UUID.fromString(key);
                        } catch (IllegalArgumentException ex) {
                            plugin.getLogger().warning(
                                    "Skipping invalid moderation entry for UUID '" + key + "'.");
                            continue;
                        }
                        ConfigurationSection section = playersSection.getConfigurationSection(key);
                        if (section == null) {
                            continue;
                        }

                        PlayerRecord record = new PlayerRecord(uuid);
                        record.name = section.getString("name");
                        if (record.name != null && !record.name.isBlank()) {
                            record.names.add(record.name);
                        }
                        for (String name : section.getStringList("names")) {
                            if (name != null && !name.isBlank()) {
                                record.names.add(name);
                            }
                        }
                        for (String ip : section.getStringList("ips")) {
                            if (ip != null && !ip.isBlank()) {
                                record.ips.add(ip);
                            }
                        }
                        record.lastIp = section.getString("last-ip");
                        record.lastSeen = section.getLong("last-seen", 0L);

                        for (Map<?, ?> raw : section.getMapList("actions")) {
                            Action action = readAction(raw);
                            if (action != null) {
                                record.actions.add(action);
                            }
                        }
                        players.put(uuid, record);
                    }
                }

                for (Map<?, ?> raw : config.getMapList("ip-bans")) {
                    Action action = readAction(raw);
                    if (action == null || action.detail == null || action.detail.isBlank()) {
                        continue;
                    }
                    ipBans.put(action.detail, action);
                }
            } catch (Exception ex) {
                plugin.getLogger().log(Level.SEVERE, "Could not load moderation.yml", ex);
            }
            rebuildActive();
        }
    }

    public void save() {
        saver.flushSync();
    }

    private void markDirty() {
        saver.markDirty();
    }

    private void rebuildActive() {
        activeBans.clear();
        activeMutes.clear();
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, PlayerRecord> entry : players.entrySet()) {
            UUID uuid = entry.getKey();
            for (Action action : entry.getValue().actions) {
                if (action.revoked || !isLive(action, now)) {
                    continue;
                }
                if (action.type == ActionType.BAN) {
                    activeBans.put(uuid, action);
                } else if (action.type == ActionType.MUTE) {
                    activeMutes.put(uuid, action);
                }
            }
        }
    }

    private static boolean isLive(Action action, long now) {
        return action.expires == 0L || action.expires > now;
    }

    private PlayerRecord recordFor(UUID uuid, String name) {
        PlayerRecord record = players.computeIfAbsent(uuid, PlayerRecord::new);
        if (name != null && !name.isBlank()) {
            if (!name.equals(record.name)) {
                record.name = name;
            }
            record.names.add(name);
        }
        return record;
    }

    /**
     * Records a login attempt's username and IP address. Called off the main thread from
     * AsyncPlayerPreLoginEvent.
     */
    public synchronized void recordConnection(UUID uuid, String name, String ip) {
        PlayerRecord record = recordFor(uuid, name);
        if (ip != null && !ip.isBlank()) {
            if (!ip.equals(record.lastIp)) {
                record.lastIp = ip;
            }
            record.ips.add(ip);
        }
        record.lastSeen = System.currentTimeMillis();
        markDirty();
    }

    public synchronized void recordSeen(UUID uuid, String name) {
        PlayerRecord record = recordFor(uuid, name);
        record.lastSeen = System.currentTimeMillis();
        markDirty();
    }

    public synchronized UUID findUuidByName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        UUID fallback = null;
        for (Map.Entry<UUID, PlayerRecord> entry : players.entrySet()) {
            PlayerRecord record = entry.getValue();
            if (record.name != null && record.name.equalsIgnoreCase(name)) {
                return entry.getKey();
            }
            for (String known : record.names) {
                if (known.equalsIgnoreCase(name)) {
                    if (fallback == null) {
                        fallback = entry.getKey();
                    }
                    break;
                }
            }
        }
        return fallback;
    }

    public synchronized Action activeBan(UUID uuid) {
        Action action = activeBans.get(uuid);
        if (action == null) {
            return null;
        }
        if (!isLive(action, System.currentTimeMillis())) {
            activeBans.remove(uuid);
            return null;
        }
        return action;
    }

    public synchronized Action activeMute(UUID uuid) {
        Action action = activeMutes.get(uuid);
        if (action == null) {
            return null;
        }
        if (!isLive(action, System.currentTimeMillis())) {
            activeMutes.remove(uuid);
            return null;
        }
        return action;
    }

    public synchronized Action activeIpBan(String ip) {
        if (ip == null || ip.isBlank()) {
            return null;
        }
        Action action = ipBans.get(ip);
        if (action == null) {
            return null;
        }
        if (!isLive(action, System.currentTimeMillis())) {
            ipBans.remove(ip);
            return null;
        }
        return action;
    }

    public synchronized boolean isMuted(UUID uuid) {
        return activeMute(uuid) != null;
    }

    public synchronized Action ban(UUID uuid, String name, String issuer, String reason,
                                   long durationMillis) {
        PlayerRecord record = recordFor(uuid, name);
        long now = System.currentTimeMillis();
        revokeActive(record, ActionType.BAN, issuer, now);
        Action action = newAction(ActionType.BAN, issuer, reason, now, durationMillis, null);
        record.actions.add(action);
        activeBans.put(uuid, action);
        markDirty();
        return action;
    }

    public synchronized void banIps(UUID uuid, String name, Collection<String> ips, String issuer,
                                    String reason, long durationMillis) {
        PlayerRecord record = recordFor(uuid, name);
        long now = System.currentTimeMillis();
        for (String ip : ips) {
            if (ip == null || ip.isBlank()) {
                continue;
            }
            Action existing = ipBans.get(ip);
            if (existing != null && !existing.revoked) {
                revoke(existing, issuer, now);
            }
            revokeActiveDetail(record, ActionType.IPBAN, ip, issuer, now);
            Action action = newAction(ActionType.IPBAN, issuer, reason, now, durationMillis, ip);
            record.actions.add(action);
            ipBans.put(ip, action);
        }
        markDirty();
    }

    public synchronized boolean unban(UUID uuid, String issuer) {
        PlayerRecord record = players.get(uuid);
        if (record == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (Action action : record.actions) {
            if (action.revoked) {
                continue;
            }
            if (action.type == ActionType.BAN && isLive(action, now)) {
                revoke(action, issuer, now);
                activeBans.remove(uuid);
                changed = true;
            } else if (action.type == ActionType.IPBAN && isLive(action, now)) {
                revoke(action, issuer, now);
                if (action.detail != null) {
                    ipBans.remove(action.detail);
                }
                changed = true;
            }
        }
        if (changed) {
            markDirty();
        }
        return changed;
    }

    public synchronized Action mute(UUID uuid, String name, String issuer, String reason,
                                    long durationMillis) {
        PlayerRecord record = recordFor(uuid, name);
        long now = System.currentTimeMillis();
        revokeActive(record, ActionType.MUTE, issuer, now);
        Action action = newAction(ActionType.MUTE, issuer, reason, now, durationMillis, null);
        record.actions.add(action);
        activeMutes.put(uuid, action);
        markDirty();
        return action;
    }

    public synchronized boolean unmute(UUID uuid, String issuer) {
        PlayerRecord record = players.get(uuid);
        if (record == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        boolean changed = revokeActive(record, ActionType.MUTE, issuer, now);
        if (changed) {
            activeMutes.remove(uuid);
            markDirty();
        }
        return changed;
    }

    public synchronized Action warn(UUID uuid, String name, String issuer, String reason,
                                    long durationMillis) {
        PlayerRecord record = recordFor(uuid, name);
        long now = System.currentTimeMillis();
        Action action = newAction(ActionType.WARN, issuer, reason, now, durationMillis, null);
        record.actions.add(action);
        markDirty();
        return action;
    }

    public synchronized Action recordKick(UUID uuid, String name, String issuer, String reason) {
        PlayerRecord record = recordFor(uuid, name);
        Action action = newAction(ActionType.KICK, issuer, reason, System.currentTimeMillis(), 0L, null);
        record.actions.add(action);
        markDirty();
        return action;
    }

    public synchronized List<Action> actions(UUID uuid) {
        PlayerRecord record = players.get(uuid);
        if (record == null || record.actions.isEmpty()) {
            return List.of();
        }
        return List.copyOf(record.actions);
    }

    public synchronized List<String> knownIps(UUID uuid) {
        PlayerRecord record = players.get(uuid);
        if (record == null || record.ips.isEmpty()) {
            return List.of();
        }
        return List.copyOf(record.ips);
    }

    public synchronized String lastIp(UUID uuid) {
        PlayerRecord record = players.get(uuid);
        return record != null ? record.lastIp : null;
    }

    public synchronized long lastSeen(UUID uuid) {
        PlayerRecord record = players.get(uuid);
        return record != null ? record.lastSeen : 0L;
    }

    /**
     * Other usernames used by this account (name changes), sorted, excluding the current name.
     */
    public synchronized List<String> aliases(UUID uuid) {
        PlayerRecord record = players.get(uuid);
        if (record == null) {
            return List.of();
        }
        Set<String> aliases = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (String name : record.names) {
            if (name != null && !name.isBlank()
                    && (record.name == null || !name.equalsIgnoreCase(record.name))) {
                aliases.add(name);
            }
        }
        return new ArrayList<>(aliases);
    }

    /**
     * Other accounts that have connected from any IP address this account has used.
     */
    public synchronized List<String> alts(UUID uuid) {
        PlayerRecord record = players.get(uuid);
        if (record == null || record.ips.isEmpty()) {
            return List.of();
        }
        Set<String> alts = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Map.Entry<UUID, PlayerRecord> entry : players.entrySet()) {
            if (entry.getKey().equals(uuid)) {
                continue;
            }
            PlayerRecord other = entry.getValue();
            if (!Collections.disjoint(record.ips, other.ips)) {
                alts.add(other.name != null ? other.name : entry.getKey().toString());
            }
        }
        return new ArrayList<>(alts);
    }

    private boolean revokeActive(PlayerRecord record, ActionType type, String issuer, long now) {
        boolean changed = false;
        for (Action action : record.actions) {
            if (!action.revoked && action.type == type && isLive(action, now)) {
                revoke(action, issuer, now);
                changed = true;
            }
        }
        return changed;
    }

    private boolean revokeActiveDetail(PlayerRecord record, ActionType type, String detail,
                                       String issuer, long now) {
        boolean changed = false;
        for (Action action : record.actions) {
            if (!action.revoked && action.type == type && isLive(action, now)
                    && detail != null && detail.equals(action.detail)) {
                revoke(action, issuer, now);
                changed = true;
            }
        }
        return changed;
    }

    private static void revoke(Action action, String issuer, long now) {
        action.revoked = true;
        action.revokedAt = now;
        action.revokedBy = issuer == null ? "Console" : issuer;
    }

    private static Action newAction(ActionType type, String issuer, String reason, long now,
                                    long durationMillis, String detail) {
        Action action = new Action();
        action.type = type;
        action.issuer = issuer == null || issuer.isBlank() ? "Console" : issuer;
        action.reason = reason == null ? "" : reason.trim();
        action.issued = now;
        action.expires = expiry(now, durationMillis);
        action.detail = detail;
        return action;
    }

    private static long expiry(long now, long durationMillis) {
        if (durationMillis <= 0L) {
            return 0L;
        }
        if (durationMillis > Long.MAX_VALUE - now) {
            return Long.MAX_VALUE;
        }
        return now + durationMillis;
    }

    private String serialize() {
        synchronized (this) {
            YamlConfiguration config = new YamlConfiguration();

            for (Map.Entry<UUID, PlayerRecord> entry : players.entrySet()) {
                PlayerRecord record = entry.getValue();
                String base = "players." + entry.getKey();
                config.set(base + ".name", record.name);
                config.set(base + ".names", new ArrayList<>(record.names));
                config.set(base + ".ips", new ArrayList<>(record.ips));
                config.set(base + ".last-ip", record.lastIp);
                config.set(base + ".last-seen", record.lastSeen);

                List<Map<String, Object>> actionList = new ArrayList<>();
                for (Action action : record.actions) {
                    actionList.add(writeAction(action));
                }
                config.set(base + ".actions", actionList);
            }

            List<Map<String, Object>> ipList = new ArrayList<>();
            for (Action action : ipBans.values()) {
                if (!action.revoked) {
                    ipList.add(writeAction(action));
                }
            }
            config.set("ip-bans", ipList);
            return config.saveToString();
        }
    }

    private static Map<String, Object> writeAction(Action action) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", action.type.name());
        map.put("reason", action.reason == null ? "" : action.reason);
        map.put("issuer", action.issuer == null ? "" : action.issuer);
        map.put("issued", action.issued);
        map.put("expires", action.expires);
        map.put("revoked", action.revoked);
        if (action.revoked) {
            map.put("revoked-at", action.revokedAt);
            map.put("revoked-by", action.revokedBy == null ? "" : action.revokedBy);
        }
        if (action.detail != null) {
            map.put("detail", action.detail);
        }
        return map;
    }

    private static Action readAction(Map<?, ?> raw) {
        ActionType type;
        try {
            type = ActionType.valueOf(stringOr(raw.get("type"), "").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
        Action action = new Action();
        action.type = type;
        action.reason = stringOr(raw.get("reason"), "");
        action.issuer = stringOr(raw.get("issuer"), "Console");
        action.issued = longOr(raw.get("issued"));
        action.expires = longOr(raw.get("expires"));
        action.revoked = boolOr(raw.get("revoked"));
        action.revokedAt = longOr(raw.get("revoked-at"));
        action.revokedBy = stringOr(raw.get("revoked-by"), "");
        String detail = stringOr(raw.get("detail"), "");
        action.detail = detail.isBlank() ? null : detail;
        return action;
    }

    private static String stringOr(Object value, String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    private static long longOr(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
                return 0L;
            }
        }
        return 0L;
    }

    private static boolean boolOr(Object value) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        return value != null && Boolean.parseBoolean(String.valueOf(value));
    }

    public enum ActionType {
        BAN,
        IPBAN,
        MUTE,
        WARN,
        KICK
    }

    /**
     * One moderation record. Mutable so an active record can be revoked while remaining in the
     * player's history.
     */
    public static final class Action {
        private ActionType type;
        private String reason;
        private String issuer;
        private long issued;
        private long expires;
        private boolean revoked;
        private long revokedAt;
        private String revokedBy;
        private String detail;

        public ActionType type() {
            return type;
        }

        public String reason() {
            return reason == null ? "" : reason;
        }

        public String issuer() {
            return issuer == null || issuer.isBlank() ? "Console" : issuer;
        }

        public long issued() {
            return issued;
        }

        public long expires() {
            return expires;
        }

        public boolean permanent() {
            return expires == 0L;
        }

        public boolean revoked() {
            return revoked;
        }

        public long revokedAt() {
            return revokedAt;
        }

        public String revokedBy() {
            return revokedBy == null ? "" : revokedBy;
        }

        public String detail() {
            return detail;
        }

        public boolean activeNow() {
            return !revoked && (expires == 0L || expires > System.currentTimeMillis());
        }

        public boolean expiredNow() {
            return !revoked && expires != 0L && expires <= System.currentTimeMillis();
        }
    }

    private static final class PlayerRecord {
        private final UUID uuid;
        private String name;
        private final Set<String> names = new LinkedHashSet<>();
        private final Set<String> ips = new LinkedHashSet<>();
        private String lastIp;
        private long lastSeen;
        private final List<Action> actions = new ArrayList<>();

        private PlayerRecord(UUID uuid) {
            this.uuid = uuid;
        }
    }
}
