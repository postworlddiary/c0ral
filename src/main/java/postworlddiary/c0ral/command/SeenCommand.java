package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.text.LegacyText;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * /seen &lt;player&gt; shows a player's online state, role, visitor state, nickname, and profile
 * timestamps.
 */
public final class SeenCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.seen";
    private static final String ADMIN_LOCATION_PERMISSION = "c0ral.admin.spectate";
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-M-d H:m", Locale.US).withZone(ZoneOffset.UTC);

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

        Component message = Component.text("Player: ", NamedTextColor.GRAY)
                .append(Component.text(realName, NamedTextColor.WHITE));
        if (nickname != null && !nickname.isBlank()) {
            message = message.append(Component.newline())
                    .append(Component.text("Nickname: ", NamedTextColor.GRAY))
                    .append(LegacyText.parse(nickname).colorIfAbsent(NamedTextColor.WHITE));
        }
        message = message
                .append(Component.newline())
                .append(line("Online: ", isOnline ? "yes" : "no"))
                .append(Component.newline())
                .append(line("Role: ", role))
                .append(Component.newline())
                .append(line("Visitor: ", visitor ? "yes" : "no"))
                .append(Component.newline())
                .append(line("First joined: ", formatDate(joined)))
                .append(Component.newline())
                .append(line("Last seen: ", isOnline ? "Now" : formatDate(lastSeen)));

        if (roles.hasPermission(sender, ADMIN_LOCATION_PERMISSION)) {
            ProfileManager.ProfileData data = profile;
            if (data != null && data.lastWorld() != null && !data.lastWorld().isBlank()) {
                message = message.append(Component.newline())
                        .append(lastLogoutComponent(data));
            }
        }

        sender.sendMessage(message);
    }

    private static Component lastLogoutComponent(ProfileManager.ProfileData data) {
        String world = data.lastWorld();
        double x = data.lastX();
        double y = data.lastY();
        double z = data.lastZ();
        String display = formatCoordinate(x) + ", " + formatCoordinate(y) + ", "
                + formatCoordinate(z) + " in " + world;
        String command = "/target " + formatCommandCoordinate(x) + " " + formatCommandCoordinate(y)
                + " " + formatCommandCoordinate(z) + " " + world;
        Component location = Component.text(display, NamedTextColor.WHITE)
                .decorate(TextDecoration.UNDERLINED)
                .clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(Component.text(
                        "Click to teleport there in admin mode", NamedTextColor.GRAY)));
        return Component.text("Last logout: ", NamedTextColor.GRAY).append(location);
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
