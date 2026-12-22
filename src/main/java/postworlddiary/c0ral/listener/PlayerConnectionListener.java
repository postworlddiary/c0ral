package postworlddiary.c0ral.listener;

import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.backup.BackupManager;
import postworlddiary.c0ral.moderation.ModerationManager;
import postworlddiary.c0ral.moderation.ModerationMessages;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.skin.SkinManager;
import postworlddiary.c0ral.tablist.TablistManager;
import com.destroystokyo.paper.profile.PlayerProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Applies nicknames and skins on join, records profile timestamps, and refreshes the player count.
 */
public final class PlayerConnectionListener implements Listener {

    private final C0ralPlugin plugin;
    private final RoleManager roles;
    private final NicknameManager nicknames;
    private final TablistManager tablist;
    private final ProfileManager profiles;
    private final SkinManager skins;
    private final ModerationManager moderation;
    private final BackupManager backups;

    public PlayerConnectionListener(C0ralPlugin plugin, RoleManager roles, NicknameManager nicknames,
                                    TablistManager tablist, ProfileManager profiles, SkinManager skins,
                                    ModerationManager moderation, BackupManager backups) {
        this.plugin = plugin;
        this.roles = roles;
        this.nicknames = nicknames;
        this.tablist = tablist;
        this.profiles = profiles;
        this.skins = skins;
        this.moderation = moderation;
        this.backups = backups;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }

        String ip = event.getAddress() != null ? event.getAddress().getHostAddress() : null;
        ModerationManager.Action ban = moderation.activeBan(event.getUniqueId());
        ModerationManager.Action ipBan = moderation.activeIpBan(ip);
        moderation.recordConnection(event.getUniqueId(), event.getName(), ip);
        if (ban != null) {
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED,
                    ModerationMessages.banScreen(ban, false));
            return;
        }
        if (ipBan != null) {
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED,
                    ModerationMessages.banScreen(ipBan, true));
            return;
        }
        if (backups.isMaintenanceMode()) {
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, backups.maintenanceMessage());
            return;
        }

        PlayerProfile profile = event.getPlayerProfile();
        PlayerProfile updated = skins.addSkin(event.getName(), profile);
        if (updated != profile) {
            event.setPlayerProfile(updated);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        boolean firstTime = !player.hasPlayedBefore() && profiles.get(player.getUniqueId()) == null;
        boolean returningPlayer = profiles.get(player.getUniqueId()) != null;
        boolean newVisitor = roles.handleJoin(player, returningPlayer);
        nicknames.apply(player);
        profiles.recordJoin(player);
        moderation.recordSeen(player.getUniqueId(), player.getName());
        skins.applySkin(player);
        plugin.getServer().getScheduler().runTask(plugin, tablist::updateAll);
        if (firstTime) {
            broadcastFirstJoin(player);
        }
        if (newVisitor) {
            notifyStaffNewVisitor(player);
        }
    }

    private void broadcastFirstJoin(Player player) {
        Component message = Component.text("Welcome ", NamedTextColor.GOLD)
                .append(Component.text(player.getName(), NamedTextColor.YELLOW))
                .append(Component.text(" to the server! It's their first time here.", NamedTextColor.GOLD));
        for (Player online : Bukkit.getOnlinePlayers()) {
            online.sendMessage(message);
        }
        plugin.getLogger().info("First join: " + player.getName());
    }

    private void notifyStaffNewVisitor(Player visitor) {
        String name = visitor.getName();
        String command = "/visitor " + name + " off";
        Component message = Component.text("New visitor ", NamedTextColor.GRAY)
                .append(Component.text(name, NamedTextColor.BLUE))
                .append(Component.text(" joined. Use ", NamedTextColor.GRAY))
                .append(Component.text(command, NamedTextColor.YELLOW)
                        .clickEvent(ClickEvent.runCommand(command))
                        .hoverEvent(HoverEvent.showText(Component.text(
                                "Click to run " + command, NamedTextColor.GRAY))))
                .append(Component.text(" to whitelist them.", NamedTextColor.GRAY));
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (roles.hasPermission(online, "c0ral.visitor")) {
                online.sendMessage(message);
            }
        }
        plugin.getLogger().info("New visitor " + name + " joined.");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        profiles.recordQuit(event.getPlayer());
        moderation.recordSeen(event.getPlayer().getUniqueId(), event.getPlayer().getName());
        if (!plugin.isEnabled()) {
            return;
        }
        // Run on the next tick so the online count already excludes the player who left.
        plugin.getServer().getScheduler().runTask(plugin, tablist::updateAll);
    }
}
