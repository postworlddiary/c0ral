package postworlddiary.c0ral.profile;

import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.storage.DebouncedFileSaver;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Stores profile metadata that is not part of the vanilla player data: pronouns, Discord, bio,
 * and when the player was first/last seen by the server.
 */
public final class ProfileManager {

    private final C0ralPlugin plugin;
    private final Path file;
    private final DebouncedFileSaver saver;
    private final Map<UUID, ProfileData> profiles = new HashMap<>();

    public ProfileManager(C0ralPlugin plugin) {
        this.plugin = plugin;
        this.file = plugin.getDataFolder().toPath().resolve("profiles.yml");
        this.saver = new DebouncedFileSaver(plugin, file, "profiles.yml", this::serialize);
    }

    public void load() {
        profiles.clear();
        if (!Files.exists(file)) {
            return;
        }

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file.toFile());
        for (String key : config.getKeys(false)) {
            ConfigurationSection section = config.getConfigurationSection(key);
            if (section == null) {
                continue;
            }

            try {
                UUID uuid = UUID.fromString(key);
                ProfileData data = new ProfileData(uuid);
                data.name = section.getString("name");
                data.joined = section.getLong("joined", 0L);
                data.lastSeen = section.getLong("last-seen", 0L);
                data.lastWorld = section.getString("last-location.world");
                data.lastX = section.getDouble("last-location.x");
                data.lastY = section.getDouble("last-location.y");
                data.lastZ = section.getDouble("last-location.z");
                data.pronouns = section.getString("pronouns");
                data.discord = section.getString("discord");
                data.country = section.getString("country");
                data.bio = section.getString("bio");
                profiles.put(uuid, data);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping invalid profile entry for UUID '" + key + "'.");
            }
        }
    }

    public void save() {
        saver.flushSync();
    }

    private String serialize() {
        YamlConfiguration config = new YamlConfiguration();
        for (ProfileData data : profiles.values()) {
            String path = data.uuid.toString();
            config.set(path + ".name", data.name);
            config.set(path + ".joined", data.joined);
            config.set(path + ".last-seen", data.lastSeen);
            if (data.lastWorld != null) {
                config.set(path + ".last-location.world", data.lastWorld);
                config.set(path + ".last-location.x", data.lastX);
                config.set(path + ".last-location.y", data.lastY);
                config.set(path + ".last-location.z", data.lastZ);
            }
            config.set(path + ".pronouns", data.pronouns);
            config.set(path + ".discord", data.discord);
            config.set(path + ".country", data.country);
            config.set(path + ".bio", data.bio);
        }
        return config.saveToString();
    }

    public ProfileData get(UUID uuid) {
        return profiles.get(uuid);
    }

    public ProfileData findByName(String name) {
        for (ProfileData data : profiles.values()) {
            if (data.name != null && data.name.equalsIgnoreCase(name)) {
                return data;
            }
        }
        return null;
    }

    public ProfileData recordJoin(Player player) {
        ProfileData data = profiles.computeIfAbsent(player.getUniqueId(), ProfileData::new);
        data.name = player.getName();
        if (data.joined <= 0L) {
            long firstPlayed = player.getFirstPlayed();
            data.joined = firstPlayed > 0L ? firstPlayed : System.currentTimeMillis();
        }
        data.lastSeen = System.currentTimeMillis();
        saver.markDirty();
        return data;
    }

    public void recordQuit(Player player) {
        ProfileData data = profiles.computeIfAbsent(player.getUniqueId(), ProfileData::new);
        data.name = player.getName();
        data.lastSeen = System.currentTimeMillis();
        Location location = player.getLocation();
        if (location.getWorld() != null) {
            data.lastWorld = location.getWorld().getName();
            data.lastX = location.getX();
            data.lastY = location.getY();
            data.lastZ = location.getZ();
        }
        saver.markDirty();
    }

    public void setPronouns(UUID uuid, String pronouns) {
        ProfileData data = profiles.computeIfAbsent(uuid, ProfileData::new);
        data.pronouns = blankToNull(pronouns);
        saver.markDirty();
    }

    public void setDiscord(UUID uuid, String discord) {
        ProfileData data = profiles.computeIfAbsent(uuid, ProfileData::new);
        data.discord = blankToNull(discord);
        saver.markDirty();
    }

    public void setCountry(UUID uuid, String country) {
        ProfileData data = profiles.computeIfAbsent(uuid, ProfileData::new);
        data.country = blankToNull(country);
        saver.markDirty();
    }

    public void setBio(UUID uuid, String bio) {
        ProfileData data = profiles.computeIfAbsent(uuid, ProfileData::new);
        data.bio = blankToNull(bio);
        saver.markDirty();
    }

    public void clearProfile(UUID uuid) {
        ProfileData data = profiles.get(uuid);
        if (data == null) {
            return;
        }
        data.pronouns = null;
        data.discord = null;
        data.country = null;
        data.bio = null;
        saver.markDirty();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public static final class ProfileData {
        private final UUID uuid;
        private String name;
        private long joined;
        private long lastSeen;
        private String lastWorld;
        private double lastX;
        private double lastY;
        private double lastZ;
        private String pronouns;
        private String discord;
        private String country;
        private String bio;

        private ProfileData(UUID uuid) {
            this.uuid = uuid;
        }

        public UUID uuid() {
            return uuid;
        }

        public String name() {
            return name;
        }

        public long joined() {
            return joined;
        }

        public long lastSeen() {
            return lastSeen;
        }

        public String lastWorld() {
            return lastWorld;
        }

        public double lastX() {
            return lastX;
        }

        public double lastY() {
            return lastY;
        }

        public double lastZ() {
            return lastZ;
        }

        public String pronouns() {
            return pronouns;
        }

        public String discord() {
            return discord;
        }

        public String country() {
            return country;
        }

        public String bio() {
            return bio;
        }
    }
}
