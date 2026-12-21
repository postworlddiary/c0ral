package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.profile.ProfileRenderer;
import postworlddiary.c0ral.profile.ProfileSetupDialog;
import postworlddiary.c0ral.roles.RoleManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /profile [user] and /profile setup.
 */
public final class ProfileCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.profile";

    private final ProfileManager profiles;
    private final NicknameManager nicknames;
    private final ProfileSetupDialog setup;
    private final RoleManager roles;

    public ProfileCommand(ProfileManager profiles, NicknameManager nicknames,
                          ProfileSetupDialog setup, RoleManager roles) {
        this.profiles = profiles;
        this.nicknames = nicknames;
        this.setup = setup;
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();

        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /profile.", NamedTextColor.RED));
            return;
        }

        if (args.length > 1) {
            sendUsage(sender);
            return;
        }

        if (args.length == 1 && args[0].equalsIgnoreCase("setup")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Component.text("Only players can set up a profile.", NamedTextColor.RED));
                return;
            }
            setup.open(player);
            return;
        }

        if (args.length == 1 && args[0].equalsIgnoreCase("clear")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Component.text("Only players can clear a profile.", NamedTextColor.RED));
                return;
            }
            setup.cancel(player);
            profiles.clearProfile(player.getUniqueId());
            player.sendMessage(Component.text("Your profile has been cleared.", NamedTextColor.GREEN));
            return;
        }

        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sendUsage(sender);
                return;
            }
            showProfile(sender, player.getName());
            return;
        }

        showProfile(sender, args[0]);
    }

    private void showProfile(CommandSender sender, String name) {
        Player online = Bukkit.getPlayerExact(name);
        OfflinePlayer target;
        ProfileManager.ProfileData data;

        if (online != null) {
            target = online;
            data = profiles.get(online.getUniqueId());
        } else {
            data = profiles.findByName(name);
            if (data != null) {
                target = Bukkit.getOfflinePlayer(data.uuid());
            } else {
                OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
                target = cached != null ? cached : Bukkit.getOfflinePlayer(name);
                data = profiles.get(target.getUniqueId());
            }
        }

        if (target == null || (!target.isOnline() && !target.hasPlayedBefore() && data == null)) {
            sender.sendMessage(Component.text("No profile found for " + name + ".", NamedTextColor.RED));
            return;
        }

        String realName = target.getName() != null ? target.getName() : name;
        long joined = data != null && data.joined() > 0L ? data.joined() : target.getFirstPlayed();
        long lastSeen = target.isOnline()
                ? System.currentTimeMillis()
                : data != null && data.lastSeen() > 0L ? data.lastSeen() : target.getLastSeen();

        sender.sendMessage(ProfileRenderer.render(
                realName,
                nicknames.getNickname(target.getUniqueId()),
                joined,
                lastSeen,
                data != null ? data.pronouns() : null,
                data != null ? data.discord() : null,
                data != null ? data.country() : null,
                data != null ? data.bio() : null));
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(Component.text(
                "Usage: /profile [user], /profile setup, or /profile clear", NamedTextColor.RED));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length != 1) {
            return List.of();
        }

        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> suggestions = new ArrayList<>();
        suggestions.add("setup");
        suggestions.add("clear");
        for (Player player : Bukkit.getOnlinePlayers()) {
            suggestions.add(player.getName());
        }

        return suggestions.stream()
                .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(prefix))
                .distinct()
                .toList();
    }
}
