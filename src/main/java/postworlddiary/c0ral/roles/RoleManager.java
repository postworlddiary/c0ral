package postworlddiary.c0ral.roles;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import postworlddiary.c0ral.C0ralPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Minimal PermissionsEX-style role system backed by two JSON files:
 * roles.json (role definitions, edited by hand, supports comments) and
 * players.json (UUID -> role + visitor flag, written by the plugin).
 */
public final class RoleManager {

    private static final String VISITOR_PREFIX = "[Visitor]";
    private static final Set<String> BUILTIN_BASIC = Set.of(
            "c0ral.tps", "c0ral.name", "c0ral.realname", "c0ral.seen", "c0ral.profile", "c0ral.afk");

    private final C0ralPlugin plugin;
    private final Path rolesFile;
    private final Path playersFile;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Map<String, Role> roles = new HashMap<>();
    private final Map<UUID, PlayerData> players = new HashMap<>();

    public RoleManager(C0ralPlugin plugin) {
        this.plugin = plugin;
        this.rolesFile = plugin.getDataFolder().toPath().resolve("roles.json");
        this.playersFile = plugin.getDataFolder().toPath().resolve("players.json");
    }

    public void load() {
        loadRoles();
        loadPlayers();
    }

    public void save() {
        savePlayers();
    }

    private void loadRoles() {
        roles.clear();

        try {
            Files.createDirectories(rolesFile.getParent());
            if (!Files.exists(rolesFile)) {
                plugin.saveResource("roles.json", false);
            }

            String raw = Files.readString(rolesFile, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(stripJsonComments(raw));
            if (!parsed.isJsonObject()) {
                throw new IllegalStateException("roles.json must contain a JSON object");
            }

            JsonObject root = parsed.getAsJsonObject();
            JsonObject rolesObject = root.getAsJsonObject("roles");
            if (rolesObject != null) {
                for (Map.Entry<String, JsonElement> entry : rolesObject.entrySet()) {
                    if (!entry.getValue().isJsonObject()) {
                        continue;
                    }
                    String name = entry.getKey().toLowerCase(Locale.ROOT);
                    JsonObject object = entry.getValue().getAsJsonObject();
                    String prefix = stringOr(object, "prefix", "");
                    String colorValue = stringOr(object, "color", "white");
                    String prefixColorValue = stringOr(object, "prefix-color", colorValue);
                    TextColor color = parseColor(colorValue, NamedTextColor.WHITE);
                    TextColor prefixColor = parseColor(prefixColorValue, color);

                    Set<String> permissions = new HashSet<>();
                    JsonElement permissionsElement = object.get("permissions");
                    if (permissionsElement != null && permissionsElement.isJsonArray()) {
                        JsonArray array = permissionsElement.getAsJsonArray();
                        for (JsonElement permission : array) {
                            if (permission.isJsonPrimitive()) {
                                permissions.add(permission.getAsString());
                            }
                        }
                    }

                    roles.put(name, new Role(name, prefix, prefixColor, color, permissions));
                }
            }
        } catch (Exception ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not load roles.json; using built-in default roles", ex);
        }

        if (roles.isEmpty()) {
            roles.put("default", new Role("default", "", NamedTextColor.WHITE, NamedTextColor.WHITE, BUILTIN_BASIC));
            roles.put("admin", new Role("admin", "[Admin]", NamedTextColor.RED, NamedTextColor.WHITE, Set.of("*")));
        } else {
            roles.putIfAbsent("default", new Role("default", "", NamedTextColor.WHITE, NamedTextColor.WHITE, BUILTIN_BASIC));
            roles.putIfAbsent("admin", new Role("admin", "[Admin]", NamedTextColor.RED, NamedTextColor.WHITE, Set.of("*")));
        }
    }

    private void loadPlayers() {
        players.clear();
        if (!Files.exists(playersFile)) {
            return;
        }

        try {
            String raw = Files.readString(playersFile, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(stripJsonComments(raw));
            if (!parsed.isJsonObject()) {
                return;
            }

            JsonObject root = parsed.getAsJsonObject();
            JsonObject playersObject = root.getAsJsonObject("players");
            if (playersObject == null) {
                return;
            }

            for (Map.Entry<String, JsonElement> entry : playersObject.entrySet()) {
                if (!entry.getValue().isJsonObject()) {
                    continue;
                }

                UUID uuid;
                try {
                    uuid = UUID.fromString(entry.getKey());
                } catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("Skipping invalid player entry for UUID '" + entry.getKey() + "'.");
                    continue;
                }

                JsonObject object = entry.getValue().getAsJsonObject();
                PlayerData data = new PlayerData();
                data.role = stringOr(object, "role", "default").toLowerCase(Locale.ROOT);
                data.visitor = booleanOr(object, "visitor", false);
                data.savedGamemode = nullableString(object, "saved-gamemode");
                players.put(uuid, data);
            }
        } catch (Exception ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not load players.json", ex);
        }
    }

    private void savePlayers() {
        try {
            Files.createDirectories(playersFile.getParent());

            JsonObject root = new JsonObject();
            JsonObject playersObject = new JsonObject();
            for (Map.Entry<UUID, PlayerData> entry : players.entrySet()) {
                PlayerData data = entry.getValue();
                JsonObject object = new JsonObject();
                object.addProperty("role", data.role);
                object.addProperty("visitor", data.visitor);
                if (data.savedGamemode != null) {
                    object.addProperty("saved-gamemode", data.savedGamemode);
                }
                playersObject.add(entry.getKey().toString(), object);
            }
            root.add("players", playersObject);
            Files.writeString(playersFile, gson.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not save players.json", ex);
        }
    }

    /**
     * Checks a permission node against the sender's role. Operators and the console always pass;
     * visitors do not get role permissions. Role grants support exact nodes and wildcards like
     * "*" or "c0ral.*". External Bukkit grants still work.
     */
    public boolean hasPermission(CommandSender sender, String node) {
        if (!(sender instanceof Player player)) {
            return true;
        }
        if (player.isOp()) {
            return true;
        }
        if (isVisitor(player)) {
            return false;
        }

        Role role = roleOf(player.getUniqueId());
        if (role != null && role.allows(node)) {
            return true;
        }
        return player.hasPermission(node);
    }

    /**
     * Creates a default entry the first time a player joins. Truly new players (no profile yet)
     * start as visitors; returning players keep normal access. Returns true when the player was
     * newly created as a visitor, so join notifications can tell staff.
     */
    public boolean handleJoin(Player player, boolean returningPlayer) {
        UUID uuid = player.getUniqueId();
        PlayerData data = players.get(uuid);
        boolean newVisitor = false;

        if (data == null) {
            data = new PlayerData();
            data.role = "default";
            data.visitor = !returningPlayer;
            newVisitor = data.visitor;
            if (data.visitor) {
                data.savedGamemode = player.getGameMode().name();
            }
            players.put(uuid, data);
            savePlayers();
        }

        if (data.visitor) {
            if (data.savedGamemode == null) {
                data.savedGamemode = GameMode.SURVIVAL.name();
            }
            player.setGameMode(GameMode.ADVENTURE);
        } else if (data.savedGamemode != null) {
            player.setGameMode(parseGamemode(data.savedGamemode, GameMode.SURVIVAL));
            data.savedGamemode = null;
            savePlayers();
        }
        return newVisitor;
    }

    public boolean isVisitor(Player player) {
        return isVisitor(player.getUniqueId());
    }

    public boolean isVisitor(UUID uuid) {
        PlayerData data = players.get(uuid);
        return data != null && data.visitor;
    }

    /**
     * Toggles visitor mode. Turning it on puts the player in adventure mode and remembers their
     * previous gamemode; turning it off restores that gamemode. The inventory is never touched.
     */
    public void setVisitor(UUID uuid, boolean visitor, Player online) {
        PlayerData data = players.computeIfAbsent(uuid, id -> {
            PlayerData created = new PlayerData();
            created.role = "default";
            return created;
        });

        if (visitor) {
            if (!data.visitor) {
                if (online != null) {
                    data.savedGamemode = online.getGameMode().name();
                } else if (data.savedGamemode == null) {
                    data.savedGamemode = GameMode.SURVIVAL.name();
                }
                data.visitor = true;
                if (online != null) {
                    online.setGameMode(GameMode.ADVENTURE);
                }
                savePlayers();
            }
        } else {
            if (data.visitor || data.savedGamemode != null) {
                data.visitor = false;
                if (online != null) {
                    GameMode restore = parseGamemode(data.savedGamemode, GameMode.SURVIVAL);
                    data.savedGamemode = null;
                    online.setGameMode(restore);
                }
                savePlayers();
            }
        }
    }

    public String getRoleName(UUID uuid) {
        PlayerData data = players.get(uuid);
        return data != null ? data.role : "default";
    }

    /**
     * All configured role names, sorted for command output and suggestions.
     */
    public List<String> roleNames() {
        List<String> names = new ArrayList<>(roles.keySet());
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    /**
     * Assigns a configured role to a player by UUID and saves players.json. Returns false when the
     * role name is not defined in roles.json.
     */
    public boolean setRole(UUID uuid, String roleName) {
        if (roleName == null || roleName.isBlank()) {
            return false;
        }
        String key = roleName.toLowerCase(Locale.ROOT);
        if (!roles.containsKey(key)) {
            return false;
        }
        PlayerData data = players.get(uuid);
        if (data == null) {
            data = new PlayerData();
            players.put(uuid, data);
        }
        data.role = key;
        savePlayers();
        return true;
    }

    /**
     * Display names for every player currently flagged as a visitor, sorted alphabetically. Names
     * come from online players or the server's cached profiles, falling back to the UUID.
     */
    public List<String> visitorNames() {
        List<String> names = new ArrayList<>();
        for (Map.Entry<UUID, PlayerData> entry : players.entrySet()) {
            if (!entry.getValue().visitor) {
                continue;
            }
            OfflinePlayer offline = Bukkit.getOfflinePlayer(entry.getKey());
            String name = offline.getName();
            names.add(name != null ? name : entry.getKey().toString());
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    /**
     * Returns only the visitor or role prefix (without a trailing space), or null when the player
     * has none. Chat renders this outside the angle brackets while tab list and name tags keep it
     * attached to the name through {@link #decorate}.
     */
    public Component prefix(Player player) {
        if (isVisitor(player)) {
            return Component.text(VISITOR_PREFIX, NamedTextColor.BLUE);
        }
        Role role = roleOf(player.getUniqueId());
        return role != null ? role.prefixComponent() : null;
    }

    /**
     * Returns the nickname colored with the player's role color, or white for visitors and unknown
     * roles. This is the bracketed name in chat, without the role prefix.
     */
    public Component nameComponent(Player player, String nickname) {
        if (isVisitor(player)) {
            return Component.text(nickname, NamedTextColor.WHITE);
        }
        Role role = roleOf(player.getUniqueId());
        return Component.text(nickname, role != null ? role.color() : NamedTextColor.WHITE);
    }

    public Component decorate(Player player, String nickname) {
        Component name = nameComponent(player, nickname);
        Component prefix = prefix(player);
        if (prefix == null) {
            return name;
        }
        return prefix.append(Component.space()).append(name);
    }

    private Role roleOf(UUID uuid) {
        PlayerData data = players.get(uuid);
        if (data == null) {
            return roles.get("default");
        }
        Role role = roles.get(data.role);
        if (role == null) {
            return roles.get("default");
        }
        return role;
    }

    private GameMode parseGamemode(String value, GameMode fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return GameMode.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private TextColor parseColor(String value, TextColor fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String trimmed = value.trim();
        if (trimmed.startsWith("#")) {
            TextColor hex = TextColor.fromHexString(trimmed);
            return hex != null ? hex : fallback;
        }
        NamedTextColor named = NamedTextColor.NAMES.value(trimmed.toLowerCase(Locale.ROOT).replace(' ', '_'));
        return named != null ? named : fallback;
    }

    private static String stringOr(JsonObject object, String key, String fallback) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonPrimitive()) {
            return fallback;
        }
        return element.getAsString();
    }

    private static String nullableString(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return null;
        }
        return element.getAsString();
    }

    private static boolean booleanOr(JsonObject object, String key, boolean fallback) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            return fallback;
        }
        return element.getAsBoolean();
    }

    /**
     * Removes line comments and block comments from JSON while leaving string values alone.
     */
    private static String stripJsonComments(String input) {
        StringBuilder out = new StringBuilder(input.length());
        boolean inString = false;
        boolean escape = false;
        int i = 0;
        while (i < input.length()) {
            char c = input.charAt(i);
            if (inString) {
                out.append(c);
                if (escape) {
                    escape = false;
                } else if (c == '\\') {
                    escape = true;
                } else if (c == '"') {
                    inString = false;
                }
                i++;
                continue;
            }
            if (c == '"') {
                inString = true;
                out.append(c);
                i++;
                continue;
            }
            if (c == '/' && i + 1 < input.length()) {
                char next = input.charAt(i + 1);
                if (next == '/') {
                    i += 2;
                    while (i < input.length() && input.charAt(i) != '\n' && input.charAt(i) != '\r') {
                        i++;
                    }
                    continue;
                }
                if (next == '*') {
                    i += 2;
                    while (i + 1 < input.length()
                            && !(input.charAt(i) == '*' && input.charAt(i + 1) == '/')) {
                        i++;
                    }
                    i = Math.min(input.length(), i + 2);
                    continue;
                }
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    private static final class PlayerData {
        private String role = "default";
        private boolean visitor;
        private String savedGamemode;
    }

    private record Role(String name, String prefix, TextColor prefixColor, TextColor color,
                        Set<String> permissions) {

        private Component prefixComponent() {
            if (prefix == null || prefix.isBlank()) {
                return null;
            }
            return Component.text(prefix, prefixColor);
        }

        private boolean allows(String node) {
            for (String granted : permissions) {
                if (granted.equals("*")) {
                    return true;
                }
                if (granted.endsWith(".*")) {
                    String base = granted.substring(0, granted.length() - 1);
                    if (node.startsWith(base)) {
                        return true;
                    }
                }
                if (granted.equals(node)) {
                    return true;
                }
            }
            return false;
        }
    }
}
