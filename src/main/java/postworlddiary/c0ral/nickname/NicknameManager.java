package postworlddiary.c0ral.nickname;

import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.chat.PlayerHeadRenderer;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.storage.DebouncedFileSaver;
import postworlddiary.c0ral.text.LegacyText;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Stores and applies per-player nicknames. Nicknames replace the player's vanilla name in chat
 * and in the tab list.
 */
public final class NicknameManager {

    private static final Pattern VALID_NAME = Pattern.compile("^[A-Za-z0-9_]{1,16}$");
    private static final int MAX_RAW_LENGTH = 64;

    private final C0ralPlugin plugin;
    private final RoleManager roles;
    private final PlayerHeadRenderer heads;
    private final Path file;
    private final DebouncedFileSaver saver;
    private final Map<UUID, String> nicknames = new ConcurrentHashMap<>();

    public NicknameManager(C0ralPlugin plugin, RoleManager roles, PlayerHeadRenderer heads) {
        this.plugin = plugin;
        this.roles = roles;
        this.heads = heads;
        this.file = plugin.getDataFolder().toPath().resolve("nicknames.yml");
        this.saver = new DebouncedFileSaver(plugin, file, "nicknames.yml", this::serialize);
    }

    public void load() {
        nicknames.clear();
        if (!Files.exists(file)) {
            return;
        }

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file.toFile());
        for (String key : config.getKeys(false)) {
            String nickname = config.getString(key);
            if (nickname == null || nickname.isBlank()) {
                continue;
            }
            try {
                nicknames.put(UUID.fromString(key), nickname);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping invalid nickname entry for UUID '" + key + "'.");
            }
        }
    }

    public void save() {
        saver.flushSync();
    }

    private String serialize() {
        YamlConfiguration config = new YamlConfiguration();
        nicknames.forEach((uuid, nickname) -> config.set(uuid.toString(), nickname));
        return config.saveToString();
    }

    public String getNickname(UUID uuid) {
        return nicknames.get(uuid);
    }

    public UUID findByNickname(String nickname) {
        String plain = LegacyText.strip(nickname);
        for (Map.Entry<UUID, String> entry : nicknames.entrySet()) {
            if (LegacyText.strip(entry.getValue()).equalsIgnoreCase(plain)) {
                return entry.getKey();
            }
        }
        return null;
    }

    public String realName(UUID uuid) {
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            return online.getName();
        }
        OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
        String name = offline.getName();
        return name != null ? name : uuid.toString();
    }

    public List<String> suggestions(String prefix) {
        String lower = LegacyText.strip(prefix).toLowerCase(Locale.ROOT);
        return nicknames.values().stream()
                .map(LegacyText::strip)
                .filter(nickname -> nickname.toLowerCase(Locale.ROOT).startsWith(lower))
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    public static boolean isValidName(String name) {
        if (name == null || name.length() > MAX_RAW_LENGTH) {
            return false;
        }
        String plain = LegacyText.strip(name);
        return VALID_NAME.matcher(plain).matches();
    }

    public String getDisplayName(Player player) {
        return nicknames.getOrDefault(player.getUniqueId(), player.getName());
    }

    /**
     * The visible display name with legacy formatting codes removed, for plain-text contexts
     * such as Discord embeds.
     */
    public String getPlainDisplayName(Player player) {
        return LegacyText.strip(getDisplayName(player));
    }

    public void set(UUID uuid, String nickname) {
        nicknames.put(uuid, nickname);
        saver.markDirty();
    }

    public boolean remove(UUID uuid) {
        if (nicknames.remove(uuid) == null) {
            return false;
        }
        saver.markDirty();
        return true;
    }

    /**
     * Returns true when the name is not already used by another player's real name or nickname.
     */
    public boolean isAvailable(String name, UUID owner) {
        String plain = LegacyText.strip(name);
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!online.getUniqueId().equals(owner) && online.getName().equalsIgnoreCase(plain)) {
                return false;
            }
        }

        for (Map.Entry<UUID, String> entry : nicknames.entrySet()) {
            if (!entry.getKey().equals(owner)
                    && LegacyText.strip(entry.getValue()).equalsIgnoreCase(plain)) {
                return false;
            }
        }

        return true;
    }

    /**
     * Builds the player's decorated display name (role/visitor prefix, color, and nickname).
     */
    public Component displayComponent(Player player) {
        return roles.decorate(player, getDisplayName(player));
    }

    /**
     * The role or visitor prefix shown before the player's name, or null when they have none.
     */
    public Component chatPrefix(Player player) {
        return roles.prefix(player);
    }

    /**
     * The nickname in the role's name color, without the prefix, for chat's angle-bracketed name.
     */
    public Component chatName(Player player) {
        return roles.nameComponent(player, getDisplayName(player));
    }

    /**
     * Applies the nickname and role decoration to the player's chat display name, tab list entry,
     * and name tag.
     */
    public Component tabListName(Player player, String afkLabel) {
        Component name = displayComponent(player);
        if (afkLabel != null && !afkLabel.isBlank()) {
            name = Component.text(afkLabel, NamedTextColor.GRAY).append(Component.space()).append(name);
        }
        if (plugin.getConfig().getBoolean("tablist.player-heads", true) && !Bukkit.getOnlineMode()) {
            name = heads.playerHead(player).append(Component.space()).append(name);
        }
        return name;
    }

    public void refreshTabListName(Player player, String afkLabel) {
        player.playerListName(tabListName(player, afkLabel));
    }

    public void apply(Player player) {
        Component name = displayComponent(player);
        player.displayName(name);
        player.playerListName(tabListName(player, null));
        player.customName(name);
        player.setCustomNameVisible(true);
    }

    /**
     * Restores the player's real name (keeping role/visitor decoration) in chat, the tab list,
     * and the name tag.
     */
    public void reset(Player player) {
        apply(player);
    }
}
