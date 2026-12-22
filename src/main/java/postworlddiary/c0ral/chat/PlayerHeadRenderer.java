package postworlddiary.c0ral.chat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Builds and caches the native player-head chat object component for chat and the tab list.
 */
public final class PlayerHeadRenderer {

    private final Map<UUID, Component> cache = new ConcurrentHashMap<>();

    public Component playerHead(Player player) {
        UUID uuid = player.getUniqueId();
        Component cached = cache.get(uuid);
        if (cached != null) {
            return cached;
        }

        PlayerHeadObjectContents.Builder head = ObjectContents.playerHead()
                .name(player.getName())
                .id(uuid);
        player.getPlayerProfile().applySkinToPlayerHeadContents(head);

        Component built = Component.object(head.build())
                .fallback(Component.text(player.getName(), NamedTextColor.WHITE));
        cache.put(uuid, built);
        return built;
    }

    public void invalidate(UUID uuid) {
        cache.remove(uuid);
    }
}
