package postworlddiary.c0ral.listener;

import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.backup.BackupManager;
import postworlddiary.c0ral.chat.ChatListener;
import postworlddiary.c0ral.message.MailManager;
import postworlddiary.c0ral.moderation.ModerationDuration;
import postworlddiary.c0ral.moderation.ModerationManager;
import postworlddiary.c0ral.moderation.ModerationMessages;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.notify.NotificationManager;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.skin.SkinManager;
import postworlddiary.c0ral.tablist.TablistManager;
import postworlddiary.c0ral.C0ralColors;
import com.destroystokyo.paper.profile.PlayerProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.List;

/**
 * Applies nicknames and skins on join, records profile timestamps, and refreshes the player count.
 */
public final class PlayerConnectionListener implements Listener {

    private static final List<String> DEFAULT_JOIN_LINES = List.of(
            "",
            "&fWelcome back, %player%!",
            "&7Players online: &f%online%&7/&f%max-players%",
            "");
    private static final List<String> DEFAULT_FIRST_JOIN_LINES = List.of(
            "",
            "&fWelcome to the server, %player%!",
            "&7Players online: &f%online%&7/&f%max-players%",
            "");
    private static final List<String> DEFAULT_MAIL_LINES = List.of(
            "&7You have &f%mail%&7 unread mail. Use &f/mail&7 to read it.");

    private final C0ralPlugin plugin;
    private final RoleManager roles;
    private final NicknameManager nicknames;
    private final TablistManager tablist;
    private final ProfileManager profiles;
    private final SkinManager skins;
    private final ModerationManager moderation;
    private final BackupManager backups;
    private final MailManager mail;
    private final NotificationManager notifications;

    public PlayerConnectionListener(C0ralPlugin plugin, RoleManager roles, NicknameManager nicknames,
                                    TablistManager tablist, ProfileManager profiles, SkinManager skins,
                                    ModerationManager moderation, BackupManager backups,
                                    MailManager mail, NotificationManager notifications) {
        this.plugin = plugin;
        this.roles = roles;
        this.nicknames = nicknames;
        this.tablist = tablist;
        this.profiles = profiles;
        this.skins = skins;
        this.moderation = moderation;
        this.backups = backups;
        this.mail = mail;
        this.notifications = notifications;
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
            notifyBanAttempt(event.getName(), ip, ban, false);
            return;
        }
        if (ipBan != null) {
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED,
                    ModerationMessages.banScreen(ipBan, true));
            notifyBanAttempt(event.getName(), ip, ipBan, true);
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
        sendJoinMessage(player, firstTime);
        if (firstTime) {
            broadcastFirstJoin(player);
        }
        if (newVisitor) {
            notifyStaffNewVisitor(player);
        }
    }

    private void sendJoinMessage(Player player, boolean firstTime) {
        FileConfiguration config = plugin.getConfig();
        if (!config.getBoolean("join-message.enabled", true)) {
            return;
        }
        int online = Bukkit.getOnlinePlayers().size();
        int max = Bukkit.getMaxPlayers();
        int unread = mail.unreadCount(player.getUniqueId());

        List<String> lines = configLines(config, "join-message.lines", DEFAULT_JOIN_LINES);
        if (firstTime) {
            List<String> firstLines = configLines(
                    config, "join-message.first-join-lines", DEFAULT_FIRST_JOIN_LINES);
            if (!firstLines.isEmpty()) {
                lines = firstLines;
            }
        }
        for (String line : lines) {
            player.sendMessage(renderJoinLine(line, player, online, max, unread));
        }
        if (unread > 0) {
            for (String line : configLines(config, "join-message.mail-lines", DEFAULT_MAIL_LINES)) {
                player.sendMessage(renderJoinLine(line, player, online, max, unread));
            }
        }
    }

    private static List<String> configLines(FileConfiguration config, String path, List<String> defaults) {
        return config.contains(path) ? config.getStringList(path) : defaults;
    }

    private static Component renderJoinLine(String line, Player player, int online, int max, int unread) {
        if (line == null) {
            return Component.empty();
        }
        String replaced = line
                .replace("%player%", player.getName())
                .replace("%online%", String.valueOf(online))
                .replace("%max-players%", String.valueOf(max))
                .replace("%mail%", String.valueOf(unread));
        return ChatListener.legacyMessageAndLinkify(replaced);
    }

    private void broadcastFirstJoin(Player player) {
        Component message = Component.text(
                "Welcome " + player.getName() + " to the server! It's their first time here.",
                NamedTextColor.WHITE);
        for (Player online : Bukkit.getOnlinePlayers()) {
            online.sendMessage(message);
        }
        plugin.getLogger().info("First join: " + player.getName());
    }

    private void notifyStaffNewVisitor(Player visitor) {
        String name = visitor.getName();
        String command = "/visitor " + name + " off";
        Component message = Component.text("New visitor ", NamedTextColor.WHITE)
                .append(Component.text(name, NamedTextColor.WHITE))
                .append(Component.text(" joined. Use ", NamedTextColor.WHITE))
                .append(Component.text(command, NamedTextColor.WHITE)
                        .decorate(TextDecoration.UNDERLINED)
                        .clickEvent(ClickEvent.runCommand(command))
                        .hoverEvent(HoverEvent.showText(Component.text(
                                "Click to run " + command, NamedTextColor.GRAY))))
                .append(Component.text(" to whitelist them.", NamedTextColor.WHITE));
        notifications.notifyStaff(message, NotificationManager.VISITOR_PERMISSION);
        plugin.getLogger().info("New visitor " + name + " joined.");
    }

    private void notifyBanAttempt(String name, String ip, ModerationManager.Action action, boolean ipBan) {
        String status = action.permanent()
                ? (ipBan ? "an IP ban" : "a permanent ban")
                : (ipBan ? "an IP ban" : "a temporary ban")
                        + " (" + ModerationDuration.formatRemaining(action.expires()) + " left)";
        Component message = Component.text("c0ral", C0ralColors.BRAND)
                .append(Component.text(" moderation: ", NamedTextColor.GRAY))
                .append(Component.text(name, NamedTextColor.WHITE))
                .append(Component.text(" tried to join while banned. Status: " + status + ".",
                        NamedTextColor.WHITE));
        if (ip != null && !ip.isBlank()) {
            message = message.append(Component.text(" IP: " + ip, NamedTextColor.GRAY));
        }
        if (!action.reason().isBlank()) {
            message = message.append(Component.text(" Reason: " + action.reason(), NamedTextColor.GRAY));
        }
        Component alert = message;
        plugin.getServer().getScheduler().runTask(plugin, () -> notifications.notifyAlerts(alert));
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
