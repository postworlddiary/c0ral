package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.chat.ChatListener;
import postworlddiary.c0ral.message.MailManager;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.roles.RoleManager;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * /mail sends mail to online or offline players and shows your inbox. Unread mail is counted in
 * the private join message.
 */
public final class MailCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.mail";
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-M-d H:m", Locale.US).withZone(ZoneOffset.UTC);

    private final C0ralPlugin plugin;
    private final MailManager mail;
    private final ProfileManager profiles;
    private final RoleManager roles;

    public MailCommand(C0ralPlugin plugin, MailManager mail, ProfileManager profiles, RoleManager roles) {
        this.plugin = plugin;
        this.mail = mail;
        this.profiles = profiles;
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /mail.", NamedTextColor.RED));
            return;
        }

        if (args.length == 0) {
            readInbox(sender);
            return;
        }

        String subcommand = args[0].toLowerCase(Locale.ROOT);
        switch (subcommand) {
            case "read", "inbox" -> readInbox(sender);
            case "clear" -> clearInbox(sender);
            case "send" -> {
                if (args.length < 3) {
                    sendUsage(sender);
                    return;
                }
                sendMail(sender, args[1], MsgCommand.joinArgs(args, 2));
            }
            default -> {
                if (args.length < 2) {
                    sendUsage(sender);
                    return;
                }
                sendMail(sender, args[0], MsgCommand.joinArgs(args, 1));
            }
        }
    }

    private void readInbox(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can read their mail.", NamedTextColor.RED));
            return;
        }
        List<MailManager.MailMessage> inbox = mail.inbox(player.getUniqueId());
        if (inbox.isEmpty()) {
            player.sendMessage(Component.text("You have no mail.", NamedTextColor.WHITE));
            return;
        }

        int unread = mail.unreadCount(player.getUniqueId());
        player.sendMessage(Component.text("Mail (" + inbox.size() + " messages, "
                + unread + " unread):", NamedTextColor.WHITE));
        for (MailManager.MailMessage message : inbox) {
            Component header = Component.text("From ", NamedTextColor.GRAY)
                    .append(Component.text(message.fromName(), NamedTextColor.WHITE))
                    .append(Component.text(" at " + formatDate(message.sent()), NamedTextColor.GRAY));
            Component body = Component.text("  ", NamedTextColor.WHITE)
                    .append(ChatListener.legacyMessageAndLinkify(message.message())
                            .colorIfAbsent(NamedTextColor.WHITE));
            player.sendMessage(header);
            player.sendMessage(body);
        }
        mail.markAllRead(player.getUniqueId());
    }

    private void clearInbox(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can clear their mail.", NamedTextColor.RED));
            return;
        }
        int cleared = mail.clear(player.getUniqueId());
        if (cleared == 0) {
            player.sendMessage(Component.text("You have no mail.", NamedTextColor.WHITE));
            return;
        }
        player.sendMessage(Component.text("Cleared " + cleared + " mail messages.", NamedTextColor.GREEN));
    }

    private void sendMail(CommandSender sender, String targetName, String message) {
        if (message.isBlank()) {
            sendUsage(sender);
            return;
        }
        int max = Math.max(1, plugin.getConfig().getInt("messages.max-length", 256));
        if (message.length() > max) {
            sender.sendMessage(Component.text(
                    "That message is too long (maximum " + max + " characters).", NamedTextColor.RED));
            return;
        }

        Player online = MsgCommand.findOnline(targetName);
        UUID targetId;
        String displayName;
        if (online != null) {
            targetId = online.getUniqueId();
            displayName = online.getName();
        } else {
            ProfileManager.ProfileData profile = profiles.findByName(targetName);
            if (profile != null) {
                targetId = profile.uuid();
                displayName = profile.name() != null && !profile.name().isBlank()
                        ? profile.name()
                        : targetName;
            } else {
                OfflinePlayer offline = Bukkit.getOfflinePlayerIfCached(targetName);
                if (offline == null || offline.getName() == null || !offline.hasPlayedBefore()) {
                    OfflinePlayer candidate = Bukkit.getOfflinePlayer(targetName);
                    if (candidate.getName() == null || !candidate.hasPlayedBefore()) {
                        sender.sendMessage(Component.text(
                                "No player found named " + targetName + ".", NamedTextColor.RED));
                        return;
                    }
                    offline = candidate;
                }
                targetId = offline.getUniqueId();
                displayName = offline.getName();
            }
        }

        if (sender instanceof Player player && player.getUniqueId().equals(targetId)) {
            sender.sendMessage(Component.text("You cannot mail yourself.", NamedTextColor.RED));
            return;
        }

        UUID senderId = sender instanceof Player player ? player.getUniqueId() : null;
        mail.send(targetId, senderId, sender.getName(), message);
        sender.sendMessage(Component.text("Mail sent to " + displayName + ".", NamedTextColor.GREEN));

        if (online != null) {
            online.sendMessage(Component.text("You have new mail from " + sender.getName()
                    + ". Use /mail to read it.", NamedTextColor.WHITE));
        }
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(Component.text(
                "Usage: /mail [read|clear], or /mail <player> <message>",
                NamedTextColor.RED));
    }

    private static String formatDate(long epochMillis) {
        if (epochMillis <= 0L) {
            return "Unknown";
        }
        return DATE_FORMAT.format(Instant.ofEpochMilli(epochMillis));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (!roles.hasPermission(source.getSender(), PERMISSION)) {
            return List.of();
        }
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.add("read");
            options.add("clear");
            options.add("send");
            for (Player online : Bukkit.getOnlinePlayers()) {
                options.add(online.getName());
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("send")) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                options.add(online.getName());
            }
        } else {
            return List.of();
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream()
                .filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix))
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }
}
