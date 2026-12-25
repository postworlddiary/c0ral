package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.text.C0ralFormat;
import postworlddiary.c0ral.text.LegacyText;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * /seen &lt;player&gt; shows a player's online state, role, visitor state, nickname, profile
 * timestamps, and for admins their last logout location.
 */
public final class SeenCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.seen";
    private static final String ADMIN_LOCATION_PERMISSION = "c0ral.admin.spectate";
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter
            .ofPattern("MMM d, yyyy h:mm a", Locale.US)
            .withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter EXACT_FORMAT = DateTimeFormatter
            .ofPattern("MMM d, yyyy h:mm:ss a z", Locale.US)
            .withZone(ZoneId.systemDefault());

    private final ProfileManager profiles;
    private final RoleManager roles;
    private final NicknameManager nicknames;

    public SeenCommand(ProfileManager profiles, RoleManager roles, NicknameManager nicknames) {
        this.profiles = profiles;
        this.roles = roles;
        this.nicknames = nicknames;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();

        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /seen.", NamedTextColor.RED));
            return;
        }

        if (args.length != 1) {
            sender.sendMessage(Component.text("Usage: /seen <player>", NamedTextColor.RED));
            return;
        }

        String name = args[0];
        Player online = Bukkit.getPlayerExact(name);
        OfflinePlayer target;
        ProfileManager.ProfileData profile;

        if (online != null) {
            target = online;
            profile = profiles.get(online.getUniqueId());
        } else {
            profile = profiles.findByName(name);
            if (profile != null) {
                target = Bukkit.getOfflinePlayer(profile.uuid());
            } else {
                OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
                if (cached == null) {
                    sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
                    return;
                }
                target = cached;
                profile = profiles.get(cached.getUniqueId());
            }
        }

        UUID uuid = target.getUniqueId();
        String realName = target.getName() != null ? target.getName() : name;
        boolean isOnline = target.isOnline();
        long joined = profile != null && profile.joined() > 0L
                ? profile.joined()
                : target.getFirstPlayed();
        long lastSeen = profile != null && profile.lastSeen() > 0L
                ? profile.lastSeen()
                : target.getLastSeen();
        String role = roles.getRoleName(uuid);
        boolean visitor = roles.isVisitor(uuid);
        String nickname = nicknames.getNickname(uuid);

        List<Component> lines = new ArrayList<>();
        Component status = Component.text(isOnline ? "Online" : "Offline",
                        isOnline ? NamedTextColor.GREEN : NamedTextColor.RED)
                .decorate(TextDecoration.BOLD);
        lines.add(Component.text(realName, NamedTextColor.WHITE)
                .append(Component.text(": ", NamedTextColor.GRAY))
                .append(status));
        if (nickname != null && !nickname.isBlank()) {
            lines.add(Component.text("Nickname: ", NamedTextColor.GRAY)
                    .append(LegacyText.parse(nickname).colorIfAbsent(NamedTextColor.WHITE)));
        }
        lines.add(line("Role: ", role));
        lines.add(line("Visitor: ", visitor ? "Yes" : "No"));
        lines.add(line("First joined: ", formatDate(joined)));
        lines.add(lastSeenLine(isOnline, lastSeen));

        if (roles.hasPermission(sender, ADMIN_LOCATION_PERMISSION)) {
            Component locationLine = locationLine(profile, target, isOnline);
            if (locationLine != null) {
                lines.add(locationLine);
            }
        }

        sender.sendMessage(C0ralFormat.panel(lines));
    }

    private static Component lastSeenLine(boolean online, long lastSeen) {
        if (online) {
            return line("Last seen: ", Component.text("Now", NamedTextColor.WHITE)
                    .decorate(TextDecoration.BOLD));
        }
        if (lastSeen <= 0L) {
            return line("Last seen: ", Component.text("Unknown", NamedTextColor.WHITE));
        }
        String relative = relativeTime(lastSeen);
        String exact = EXACT_FORMAT.format(Instant.ofEpochMilli(lastSeen));
        Component value = Component.text(relative, NamedTextColor.WHITE)
                .decorate(TextDecoration.BOLD)
                .hoverEvent(HoverEvent.showText(Component.text(
                        "Exact time: " + exact, NamedTextColor.GRAY)));
        return line("Last seen: ", value);
    }

    private static String relativeTime(long epochMillis) {
        long seconds = Math.max(0L, (System.currentTimeMillis() - epochMillis) / 1000L);
        if (seconds < 60L) {
            return "just now";
        }
        long minutes = seconds / 60L;
        if (minutes < 60L) {
            return minutes + (minutes == 1L ? " minute ago" : " minutes ago");
        }
        long hours = minutes / 60L;
        if (hours < 24L) {
            return hours + (hours == 1L ? " hour ago" : " hours ago");
        }
        long days = hours / 24L;
        if (days < 30L) {
            return days + (days == 1L ? " day ago" : " days ago");
        }
        long months = days / 30L;
        if (months < 12L) {
            return months + (months == 1L ? " month ago" : " months ago");
        }
        long years = days / 365L;
        return years + (years == 1L ? " year ago" : " years ago");
    }

    private static Component locationLine(ProfileManager.ProfileData profile, OfflinePlayer target,
                                          boolean online) {
        String world = null;
        double x = 0.0;
        double y = 0.0;
        double z = 0.0;
        if (profile != null && profile.lastWorld() != null && !profile.lastWorld().isBlank()) {
            world = profile.lastWorld();
            x = profile.lastX();
            y = profile.lastY();
            z = profile.lastZ();
        } else {
            Location location = target.getLocation();
            if (location != null && location.getWorld() != null) {
                world = location.getWorld().getName();
                x = location.getX();
                y = location.getY();
                z = location.getZ();
            }
        }
        if (world == null || world.isBlank()) {
            return null;
        }
        String label = online ? "Location: " : "Last logout: ";
        String display = formatCoordinate(x) + ", " + formatCoordinate(y) + ", "
                + formatCoordinate(z) + " in " + world;
        String command = "/target " + formatCommandCoordinate(x) + " " + formatCommandCoordinate(y)
                + " " + formatCommandCoordinate(z) + " " + world;
        Component location = Component.text(display, NamedTextColor.WHITE)
                .decorate(TextDecoration.UNDERLINED)
                .clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(Component.text(
                        "Click to teleport there in admin mode", NamedTextColor.GRAY)));
        return Component.text(label, NamedTextColor.GRAY).append(location);
    }

    private static String formatCoordinate(double value) {
        return String.format(Locale.US, "%.1f", value);
    }

    private static String formatCommandCoordinate(double value) {
        return String.format(Locale.US, "%.3f", value);
    }

    private static Component line(String label, String value) {
        return Component.text(label, NamedTextColor.GRAY)
                .append(Component.text(value, NamedTextColor.WHITE));
    }

    private static Component line(String label, Component value) {
        return Component.text(label, NamedTextColor.GRAY).append(value);
    }

    private static String formatDate(long epochMillis) {
        if (epochMillis <= 0L) {
            return "Unknown";
        }
        return DATE_FORMAT.format(Instant.ofEpochMilli(epochMillis));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }
}
