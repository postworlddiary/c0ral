package postworlddiary.c0ral.notify;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.storage.DebouncedFileSaver;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sends staff system notifications and tracks /dnd (do not disturb) preferences in dnd.yml.
 * Players with DND on skip all staff notifications and their alert sounds.
 */
public final class NotificationManager {

    public static final String ALERTS_PERMISSION = "c0ral.admin.alerts";
    public static final String VISITOR_PERMISSION = "c0ral.visitor";

    private final C0ralPlugin plugin;
    private final RoleManager roles;
    private final Path file;
    private final DebouncedFileSaver saver;
    private final Set<UUID> dnd = ConcurrentHashMap.newKeySet();

    public NotificationManager(C0ralPlugin plugin, RoleManager roles) {
        this.plugin = plugin;
        this.roles = roles;
        this.file = plugin.getDataFolder().toPath().resolve("dnd.yml");
        this.saver = new DebouncedFileSaver(plugin, file, "dnd.yml", this::serialize);
    }

    public void load() {
        dnd.clear();
        if (!Files.exists(file)) {
            return;
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file.toFile());
        for (String key : config.getKeys(false)) {
            try {
                if (config.getBoolean(key, false)) {
                    dnd.add(UUID.fromString(key));
                }
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping invalid dnd entry for UUID '" + key + "'.");
            }
        }
    }

    public void save() {
        saver.flushSync();
    }

    private String serialize() {
        YamlConfiguration config = new YamlConfiguration();
        for (UUID uuid : dnd) {
            config.set(uuid.toString(), true);
        }
        return config.saveToString();
    }

    public boolean isDnd(UUID uuid) {
        return dnd.contains(uuid);
    }

    /**
     * Toggles DND and returns the new state.
     */
    public boolean toggle(UUID uuid) {
        boolean nowMuted;
        if (dnd.contains(uuid)) {
            dnd.remove(uuid);
            nowMuted = false;
        } else {
            dnd.add(uuid);
            nowMuted = true;
        }
        saver.markDirty();
        return nowMuted;
    }

    public void setDnd(UUID uuid, boolean muted) {
        if (muted) {
            dnd.add(uuid);
        } else {
            dnd.remove(uuid);
        }
        saver.markDirty();
    }

    public void notifyStaff(Component message, String permission) {
        deliver(message, permission, null, 0f, 0f);
    }

    public void notifyAlerts(Component message) {
        deliver(message, ALERTS_PERMISSION, null, 0f, 0f);
    }

    public void notifyAlerts(Component message, Sound sound, float volume, float pitch) {
        deliver(message, ALERTS_PERMISSION, sound, volume, pitch);
    }

    private void deliver(Component message, String permission, Sound sound, float volume, float pitch) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (isDnd(online.getUniqueId())) {
                continue;
            }
            if (!roles.hasPermission(online, permission)) {
                continue;
            }
            online.sendMessage(message);
            if (sound != null) {
                online.playSound(online.getLocation(), sound, SoundCategory.MASTER, volume, pitch);
            }
        }
        Bukkit.getConsoleSender().sendMessage(message);
    }
}
