package postworlddiary.c0ral.afk;

import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.nickname.NicknameManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Essentials-style /afk: toggles AFK, marks the tab list entry, and clears on chat or movement.
 */
public final class AfkManager implements Listener {

    private final C0ralPlugin plugin;
    private final NicknameManager nicknames;
    private final Set<UUID> afkPlayers = ConcurrentHashMap.newKeySet();

    public AfkManager(C0ralPlugin plugin, NicknameManager nicknames) {
        this.plugin = plugin;
        this.nicknames = nicknames;
    }

    public boolean isAfk(Player player) {
        return afkPlayers.contains(player.getUniqueId());
    }

    public void toggle(Player player, String reason) {
        if (isAfk(player)) {
            setAfk(player, false, null, true);
        } else {
            setAfk(player, true, reason, true);
        }
    }

    public void setAfk(Player player, boolean afk, String reason, boolean announce) {
        UUID uuid = player.getUniqueId();

        if (afk) {
            if (!afkPlayers.add(uuid)) {
                return;
            }
            refresh(player);
            player.sendMessage(Component.text("You are now AFK.", NamedTextColor.GRAY));
            if (announce) {
                Component message = Component.text("* ", NamedTextColor.GRAY)
                        .append(Component.text(nicknames.getDisplayName(player), NamedTextColor.WHITE))
                        .append(Component.text(" is now AFK.", NamedTextColor.GRAY));
                if (reason != null && !reason.isBlank()) {
                    message = message.append(Component.text(" (" + reason + ")", NamedTextColor.GRAY));
                }
                broadcastExcept(player, message);
            }
        } else {
            if (!afkPlayers.remove(uuid)) {
                return;
            }
            refresh(player);
            player.sendMessage(Component.text("You are no longer AFK.", NamedTextColor.GRAY));
            if (announce) {
                broadcastExcept(player, Component.text("* ", NamedTextColor.GRAY)
                        .append(Component.text(nicknames.getDisplayName(player), NamedTextColor.WHITE))
                        .append(Component.text(" is no longer AFK.", NamedTextColor.GRAY)));
            }
        }
    }

    /**
     * Clears AFK when the player chats or moves. No broadcast, just a quiet return message.
     */
    public void autoClear(Player player) {
        if (!afkPlayers.remove(player.getUniqueId())) {
            return;
        }
        refresh(player);
        player.sendMessage(Component.text("You are no longer AFK.", NamedTextColor.GRAY));
    }

    public void remove(Player player) {
        afkPlayers.remove(player.getUniqueId());
    }

    public Component decorate(Player player, Component name) {
        if (!isAfk(player)) {
            return name;
        }
        return Component.text("[AFK] ", NamedTextColor.GRAY).append(name);
    }

    public void refresh(Player player) {
        nicknames.refreshTabListName(player, isAfk(player));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (afkPlayers.isEmpty()) {
            return;
        }
        Player player = event.getPlayer();
        if (!isAfk(player)) {
            return;
        }

        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) {
            return;
        }

        if (from.getBlockX() != to.getBlockX()
                || from.getBlockY() != to.getBlockY()
                || from.getBlockZ() != to.getBlockZ()) {
            autoClear(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        remove(event.getPlayer());
    }

    private void broadcastExcept(Player except, Component message) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!online.equals(except)) {
                online.sendMessage(message);
            }
        }
        Bukkit.getConsoleSender().sendMessage(message);
    }
}
