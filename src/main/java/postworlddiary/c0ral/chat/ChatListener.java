package postworlddiary.c0ral.chat;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.afk.AfkManager;
import postworlddiary.c0ral.moderation.ModerationManager;
import postworlddiary.c0ral.moderation.ModerationMessages;
import postworlddiary.c0ral.nickname.NicknameManager;

import java.util.UUID;

/**
 * Forces every player chat message through a renderer that prepends the sender's player head
 * (the native 1.21.9+ chat object feature) and uses their nickname. The head and sender prefix
 * are built once per message and cached per player instead of once per viewer.
 */
public final class ChatListener implements Listener {

    private final C0ralPlugin plugin;
    private final NicknameManager nicknames;
    private final AfkManager afk;
    private final PlayerHeadRenderer heads;
    private final ModerationManager moderation;

    public ChatListener(C0ralPlugin plugin, NicknameManager nicknames, AfkManager afk,
                        PlayerHeadRenderer heads, ModerationManager moderation) {
        this.plugin = plugin;
        this.nicknames = nicknames;
        this.afk = afk;
        this.heads = heads;
        this.moderation = moderation;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player source = event.getPlayer();
        ModerationManager.Action mute = moderation.activeMute(source.getUniqueId());
        if (mute != null) {
            event.setCancelled(true);
            Component notice = ModerationMessages.mutedScreen(mute);
            Bukkit.getScheduler().runTask(plugin, () -> source.sendMessage(notice));
            return;
        }
        boolean playerHeads = plugin.getConfig().getBoolean("chat.player-heads", false);
        boolean afk = this.afk.isAfk(source);
        if (afk) {
            Bukkit.getScheduler().runTask(plugin, () -> this.afk.autoClear(source));
        }

        Component base = Component.empty();
        if (playerHeads) {
            base = base.append(heads.playerHead(source)).append(Component.space());
        }
        if (afk) {
            base = base.append(Component.text("[AFK] ", NamedTextColor.GRAY));
        }
        Component prefix = nicknames.chatPrefix(source);
        if (prefix != null) {
            base = base.append(prefix).append(Component.space());
        }
        Component sender = base
                .append(Component.text("<", NamedTextColor.GRAY))
                .append(nicknames.chatName(source))
                .append(Component.text("> ", NamedTextColor.GRAY));

        event.renderer((chatSource, sourceDisplayName, message, viewer) ->
                sender.append(message.colorIfAbsent(NamedTextColor.WHITE)));
    }

    public void invalidateHead(UUID uuid) {
        heads.invalidate(uuid);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        heads.invalidate(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        heads.invalidate(event.getPlayer().getUniqueId());
    }
}
