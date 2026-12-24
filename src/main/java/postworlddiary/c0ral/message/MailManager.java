package postworlddiary.c0ral.message;

import org.bukkit.configuration.file.YamlConfiguration;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.storage.DebouncedFileSaver;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Stores offline and inbox mail in plugins/c0ral/mail.yml. The joining player's unread count is
 * shown in the private join message and in /mail.
 */
public final class MailManager {

    private final C0ralPlugin plugin;
    private final Path file;
    private final DebouncedFileSaver saver;
    private final Map<UUID, List<MailMessage>> inboxes = new ConcurrentHashMap<>();

    public MailManager(C0ralPlugin plugin) {
        this.plugin = plugin;
        this.file = plugin.getDataFolder().toPath().resolve("mail.yml");
        this.saver = new DebouncedFileSaver(plugin, file, "mail.yml", this::serialize);
    }

    public void load() {
        inboxes.clear();
        if (!Files.exists(file)) {
            return;
        }

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file.toFile());
        for (String key : config.getKeys(false)) {
            UUID recipient;
            try {
                recipient = UUID.fromString(key);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping invalid mail entry for UUID '" + key + "'.");
                continue;
            }

            List<MailMessage> messages = new CopyOnWriteArrayList<>();
            for (Map<?, ?> row : config.getMapList(key)) {
                UUID from = parseUuid(row.get("from"));
                String fromName = row.get("from-name") instanceof String name ? name : "Unknown";
                long sent = row.get("sent") instanceof Number number ? number.longValue() : 0L;
                boolean read = row.get("read") instanceof Boolean flag && flag;
                String message = row.get("message") instanceof String text ? text : "";
                if (!message.isBlank()) {
                    messages.add(new MailMessage(from, fromName, sent, message, read));
                }
            }
            if (!messages.isEmpty()) {
                inboxes.put(recipient, messages);
            }
        }
    }

    public void save() {
        saver.flushSync();
    }

    public int unreadCount(UUID recipient) {
        List<MailMessage> messages = inboxes.get(recipient);
        if (messages == null) {
            return 0;
        }
        int count = 0;
        for (MailMessage message : messages) {
            if (!message.read()) {
                count++;
            }
        }
        return count;
    }

    public List<MailMessage> inbox(UUID recipient) {
        List<MailMessage> messages = inboxes.get(recipient);
        return messages == null ? List.of() : List.copyOf(messages);
    }

    public void send(UUID recipient, UUID sender, String senderName, String message) {
        inboxes.computeIfAbsent(recipient, key -> new CopyOnWriteArrayList<>())
                .add(new MailMessage(sender, senderName, System.currentTimeMillis(), message, false));
        saver.markDirty();
    }

    public int markAllRead(UUID recipient) {
        List<MailMessage> messages = inboxes.get(recipient);
        if (messages == null) {
            return 0;
        }
        int changed = 0;
        for (int i = 0; i < messages.size(); i++) {
            MailMessage message = messages.get(i);
            if (!message.read()) {
                messages.set(i, message.asRead());
                changed++;
            }
        }
        if (changed > 0) {
            saver.markDirty();
        }
        return changed;
    }

    public int clear(UUID recipient) {
        List<MailMessage> removed = inboxes.remove(recipient);
        if (removed == null || removed.isEmpty()) {
            return 0;
        }
        saver.markDirty();
        return removed.size();
    }

    private String serialize() {
        YamlConfiguration config = new YamlConfiguration();
        for (Map.Entry<UUID, List<MailMessage>> entry : inboxes.entrySet()) {
            List<Map<String, Object>> rows = new ArrayList<>();
            for (MailMessage message : entry.getValue()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("from", message.from() != null ? message.from().toString() : "");
                row.put("from-name", message.fromName());
                row.put("sent", message.sent());
                row.put("read", message.read());
                row.put("message", message.message());
                rows.add(row);
            }
            config.set(entry.getKey().toString(), rows);
        }
        return config.saveToString();
    }

    private static UUID parseUuid(Object value) {
        if (!(value instanceof String text) || text.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public record MailMessage(UUID from, String fromName, long sent, String message, boolean read) {

        MailMessage asRead() {
            return new MailMessage(from, fromName, sent, message, true);
        }
    }
}
