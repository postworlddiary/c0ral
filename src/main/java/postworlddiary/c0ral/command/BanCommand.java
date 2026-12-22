package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerKickEvent;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.moderation.ModerationDuration;
import postworlddiary.c0ral.moderation.ModerationManager;
import postworlddiary.c0ral.moderation.ModerationMessages;
import postworlddiary.c0ral.moderation.ModerationSupport;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Handles /ban, /ipban, and /unban (alias /pardon).
 */
public final class BanCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.moderation.ban";

    private final ModerationManager moderation;
    private final ProfileManager profiles;
    private final RoleManager roles;
    private final Kind kind;

    public BanCommand(ModerationManager moderation, ProfileManager profiles, RoleManager roles,
                      Kind kind) {
        this.moderation = moderation;
        this.profiles = profiles;
        this.roles = roles;
        this.kind = kind;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (!ModerationSupport.requirePermission(roles, sender, PERMISSION, label())) {
            return;
        }
        if (args.length < 1) {
            sender.sendMessage(Component.text(usage(), NamedTextColor.RED));
            return;
        }

        String requested = args[0];
        OfflinePlayer target = ModerationSupport.resolve(moderation, profiles, requested);
        if (target == null) {
            sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }
        String name = ModerationSupport.displayName(target, requested);
        String issuer = ModerationSupport.issuer(sender);

        if (kind == Kind.UNBAN) {
            boolean changed = moderation.unban(target.getUniqueId(), issuer);
            if (!changed) {
                sender.sendMessage(Component.text(name + " is not banned.", NamedTextColor.RED));
                return;
            }
            sender.sendMessage(Component.text("Unbanned ", NamedTextColor.GREEN)
                    .append(Component.text(name, NamedTextColor.WHITE))
                    .append(Component.text(".", NamedTextColor.GREEN)));
            return;
        }

        long duration = 0L;
        int reasonIndex = 1;
        if (args.length >= 2) {
            ModerationSupport.DurationArg parsed =
                    ModerationSupport.parseDurationToken(args[1], 2);
            if (parsed != null) {
                duration = parsed.millis();
                reasonIndex = parsed.reasonIndex();
            }
        }
        String reason = ModerationSupport.joinArgs(args, reasonIndex);

        ModerationManager.Action action = moderation.ban(
                target.getUniqueId(), name, issuer, reason, duration);

        List<String> bannedIps = new ArrayList<>();
        if (kind == Kind.IPBAN) {
            Set<String> ips = new LinkedHashSet<>(moderation.knownIps(target.getUniqueId()));
            if (target instanceof Player online && online.getAddress() != null) {
                ips.add(online.getAddress().getAddress().getHostAddress());
            }
            bannedIps.addAll(ips);
            if (!bannedIps.isEmpty()) {
                moderation.banIps(target.getUniqueId(), name, bannedIps, issuer, reason, duration);
            }
        }

        Player online = Bukkit.getPlayer(target.getUniqueId());
        if (online != null) {
            PlayerKickEvent.Cause cause = kind == Kind.IPBAN
                    ? PlayerKickEvent.Cause.IP_BANNED
                    : PlayerKickEvent.Cause.BANNED;
            online.kick(ModerationMessages.banScreen(action, kind == Kind.IPBAN), cause);
        }

        Component confirmation = Component.text(
                kind == Kind.IPBAN ? "IP banned " : "Banned ", NamedTextColor.GREEN)
                .append(Component.text(name, NamedTextColor.WHITE));
        if (action.permanent()) {
            confirmation = confirmation.append(Component.text(" permanently", NamedTextColor.GREEN));
        } else {
            confirmation = confirmation
                    .append(Component.text(" for ", NamedTextColor.GREEN))
                    .append(Component.text(ModerationDuration.format(duration), NamedTextColor.WHITE))
                    .append(Component.text(" (expires " + ModerationMessages.formatDate(action.expires())
                            + ")", NamedTextColor.GRAY));
        }
        if (kind == Kind.IPBAN) {
            if (bannedIps.isEmpty()) {
                confirmation = confirmation.append(Component.text(
                        " (no recorded IP addresses to ban)", NamedTextColor.GRAY));
            } else {
                confirmation = confirmation.append(Component.text(
                        " - IPs: " + String.join(", ", bannedIps), NamedTextColor.GRAY));
            }
        }
        if (!reason.isBlank()) {
            confirmation = confirmation.append(Component.text(" - " + reason, NamedTextColor.GRAY));
        }
        sender.sendMessage(confirmation.append(Component.text(".", NamedTextColor.GREEN)));
    }

    private String label() {
        return switch (kind) {
            case BAN -> "ban";
            case IPBAN -> "ipban";
            case UNBAN -> "unban";
        };
    }

    private String usage() {
        return switch (kind) {
            case BAN -> "Usage: /ban <player> [duration|permanent] [reason]";
            case IPBAN -> "Usage: /ipban <player> [duration|permanent] [reason]";
            case UNBAN -> "Usage: /unban <player>";
        };
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
        }
        if (args.length == 2 && kind != Kind.UNBAN) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return List.of("perm", "1h", "1d", "7d", "30d").stream()
                    .filter(value -> value.startsWith(prefix))
                    .toList();
        }
        return List.of();
    }

    public enum Kind {
        BAN,
        IPBAN,
        UNBAN
    }
}
