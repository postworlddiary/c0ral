package postworlddiary.c0ral.skin;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.chat.ChatListener;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.tablist.TablistManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Offline-mode players have no skin properties. When enabled, this looks up premium skins by
 * username so the tab list entries and the chat heads can show the real skin.
 */
public final class SkinManager {

    private final C0ralPlugin plugin;
    private final NicknameManager nicknames;
    private final TablistManager tablist;
    private final ChatListener chatListener;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private final Map<String, Optional<Skin>> cache = new ConcurrentHashMap<>();

    public SkinManager(C0ralPlugin plugin, NicknameManager nicknames, TablistManager tablist,
                       ChatListener chatListener) {
        this.plugin = plugin;
        this.nicknames = nicknames;
        this.tablist = tablist;
        this.chatListener = chatListener;
    }

    /**
     * Adds premium skin textures to a profile during async pre-login, so the player's very first
     * tab list entry already has the correct head.
     */
    public PlayerProfile addSkin(String name, PlayerProfile profile) {
        if (!plugin.getConfig().getBoolean("skins.fetch-offline-skins", true)
                || profile.hasTextures()) {
            return profile;
        }

        Optional<Skin> skin = cachedOrFetch(name);
        return skin.map(value -> applyTo(profile, value)).orElse(profile);
    }

    public void applySkin(Player player) {
        if (!plugin.getConfig().getBoolean("skins.fetch-offline-skins", true)) {
            return;
        }

        PlayerProfile profile = player.getPlayerProfile();
        if (profile.hasTextures()) {
            return;
        }

        String key = player.getName().toLowerCase(Locale.ROOT);
        Optional<Skin> cached = cache.get(key);
        if (cached != null) {
            cached.ifPresent(skin -> apply(player, skin));
            return;
        }

        Thread.ofVirtual().name("c0ral-skin").start(() -> {
            Optional<Skin> result = cachedOrFetch(player.getName());
            try {
                Bukkit.getScheduler().runTask(plugin, () -> result.ifPresent(skin -> apply(player, skin)));
            } catch (RuntimeException ignored) {
                // Plugin disabled while the skin lookup was running.
            }
        });
    }

    private void apply(Player player, Skin skin) {
        if (!player.isOnline()) {
            return;
        }

        PlayerProfile profile = player.getPlayerProfile();
        if (profile.hasTextures()) {
            return;
        }

        player.setPlayerProfile(applyTo(profile, skin));
        chatListener.invalidateHead(player.getUniqueId());
        nicknames.apply(player);
        tablist.updateAll();
    }

    private PlayerProfile applyTo(PlayerProfile profile, Skin skin) {
        PlayerProfile updated = profile.clone();
        if (skin.signature() != null) {
            updated.setProperty(new ProfileProperty("textures", skin.value(), skin.signature()));
        } else {
            updated.setProperty(new ProfileProperty("textures", skin.value()));
        }
        return updated;
    }

    private Optional<Skin> cachedOrFetch(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        Optional<Skin> cached = cache.get(key);
        if (cached != null) {
            return cached;
        }

        Optional<Skin> result = fetchSkin(name);
        cache.put(key, result);
        return result;
    }

    private Optional<Skin> fetchSkin(String name) {
        try {
            String encodedName = URLEncoder.encode(name, StandardCharsets.UTF_8);
            JsonObject account = getJson(
                    "https://api.mojang.com/users/profiles/minecraft/" + encodedName);
            if (account == null || !account.has("id")) {
                return Optional.empty();
            }

            String id = account.get("id").getAsString();
            JsonObject profile = getJson(
                    "https://sessionserver.mojang.com/session/minecraft/profile/" + id + "?unsigned=false");
            if (profile == null || !profile.has("properties")) {
                return Optional.empty();
            }

            JsonArray properties = profile.getAsJsonArray("properties");
            for (JsonElement element : properties) {
                JsonObject property = element.getAsJsonObject();
                if (!property.has("name") || !"textures".equals(property.get("name").getAsString())) {
                    continue;
                }

                String value = property.get("value").getAsString();
                String signature = property.has("signature")
                        ? property.get("signature").getAsString()
                        : null;
                return Optional.of(new Skin(value, signature));
            }
        } catch (Exception ex) {
            plugin.getLogger().fine("Could not fetch skin for " + name + ": " + ex.getMessage());
        }

        return Optional.empty();
    }

    private JsonObject getJson(String url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", "c0ral/" + plugin.getPluginMeta().getVersion())
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            return null;
        }

        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    private record Skin(String value, String signature) {
    }
}
