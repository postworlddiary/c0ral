package postworlddiary.c0ral.chat;

import io.papermc.paper.event.player.AsyncChatEvent;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.afk.AfkManager;
import postworlddiary.c0ral.nickname.NicknameManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * Forces every player chat message through a renderer that prepends the sender's player head
 * (the native 1.21.9+ chat object feature) and uses their nickname.
 */
public final class ChatListener implements Listener {

    private final C0ralPlugin plugin;
    private final NicknameManager nicknames;
    private final AfkManager afk;

    public ChatListener(C0ralPlugin plugin, NicknameManager nicknames, AfkManager afk) {
        this.plugin = plugin;
        this.nicknames = nicknames;
        this.afk = afk;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        boolean playerHeads = plugin.getConfig().getBoolean("chat.player-heads", false);

        event.renderer((source, sourceDisplayName, message, viewer) -> {
            Component rendered = Component.empty();
            if (playerHeads) {
                rendered = rendered
                        .append(playerHead(source))
                        .append(Component.space());
            }

            if (afk.isAfk(source)) {
                Bukkit.getScheduler().runTask(plugin, () -> afk.autoClear(source));
                rendered = rendered.append(Component.text("[AFK] ", NamedTextColor.GRAY));
            }

            Component prefix = nicknames.chatPrefix(source);
            if (prefix != null) {
                rendered = rendered.append(prefix).append(Component.space());
            }

            return rendered
                    .append(Component.text("<", NamedTextColor.GRAY))
                    .append(nicknames.chatName(source))
                    .append(Component.text("> ", NamedTextColor.GRAY))
                    .append(message.colorIfAbsent(NamedTextColor.WHITE));
        });
    }

    private Component playerHead(Player player) {
        PlayerHeadObjectContents.Builder head = ObjectContents.playerHead()
                .name(player.getName())
                .id(player.getUniqueId());

        player.getPlayerProfile().applySkinToPlayerHeadContents(head);

        return Component.object(head.build())
                .fallback(Component.text(player.getName(), NamedTextColor.WHITE));
    }
}
