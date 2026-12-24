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
import postworlddiary.c0ral.afk.AfkManager;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.profile.ProfileManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.tablist.TablistManager;
import postworlddiary.c0ral.text.LegacyText;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * /name set &lt;nickname&gt;, /name remove, and admin variants to set or remove another player's
 * nickname. Alias /nick.
 */
public final class NameCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.name";
    private static final String ADMIN_PERMISSION = "c0ral.name.admin";

    private final NicknameManager nicknames;
    private final TablistManager tablist;
    private final AfkManager afk;
    private final RoleManager roles;
    private final ProfileManager profiles;

    public NameCommand(NicknameManager nicknames, TablistManager tablist, AfkManager afk,
                       RoleManager roles, ProfileManager profiles) {
        this.nicknames = nicknames;
        this.tablist = tablist;
        this.afk = afk;
        this.roles = roles;
        this.profiles = profiles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();

        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use /name.", NamedTextColor.RED));
            return;
        }

        if (!roles.hasPermission(player, PERMISSION)) {
            player.sendMessage(Component.text(
                    "You do not have permission to use /name.", NamedTextColor.RED));
            return;
        }

        if (args.length == 0) {
            sendUsage(player);
            return;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "set" -> handleSet(player, args);
            case "remove" -> handleRemove(player, args);
            default -> sendUsage(player);
        }
    }

    private void handleSet(Player player, String[] args) {
        if (args.length == 2) {
            setSelf(player, args[1]);
            return;
        }
        if (args.length == 3) {
            setOther(player, args[1], args[2]);
            return;
        }
        player.sendMessage(Component.text(
                "Usage: /name set <nickname> or /name set <player> <nickname>",
                NamedTextColor.RED));
    }

    private void handleRemove(Player player, String[] args) {
        if (args.length == 1) {
            removeSelf(player);
            return;
        }
        if (args.length == 2) {
            removeOther(player, args[1]);
            return;
        }
        player.sendMessage(Component.text(
                "Usage: /name remove or /name remove <player>", NamedTextColor.RED));
    }

    private void setSelf(Player player, String nickname) {
        if (!validateName(player, nickname)) {
            return;
        }
        if (!nicknames.isAvailable(nickname, player.getUniqueId())) {
            player.sendMessage(Component.text(
                    "That name is already in use by another player.", NamedTextColor.RED));
            return;
        }

        nicknames.set(player.getUniqueId(), nickname);
        refreshOnline(player);
        player.sendMessage(Component.text("Nickname set to ", NamedTextColor.WHITE)
                .append(LegacyText.parse(nickname).colorIfAbsent(NamedTextColor.WHITE))
                .append(Component.text(".", NamedTextColor.WHITE)));
    }

    private void setOther(Player player, String targetName, String nickname) {
        if (!canManageOthers(player)) {
            return;
        }
        Target target = resolveTarget(targetName);
        if (target == null) {
            player.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }
        if (!validateName(player, nickname)) {
            return;
        }
        if (!nicknames.isAvailable(nickname, target.uuid())) {
            player.sendMessage(Component.text(
                    "That name is already in use by another player.", NamedTextColor.RED));
            return;
        }

        nicknames.set(target.uuid(), nickname);
        Player online = Bukkit.getPlayer(target.uuid());
        if (online != null) {
            refreshOnline(online);
        }
        player.sendMessage(Component.text("Nickname for " + target.name() + " set to ",
                        NamedTextColor.WHITE)
                .append(LegacyText.parse(nickname).colorIfAbsent(NamedTextColor.WHITE))
                .append(Component.text(".", NamedTextColor.WHITE)));
    }

    private void removeSelf(Player player) {
        if (!nicknames.remove(player.getUniqueId())) {
            player.sendMessage(Component.text("You do not have a nickname set.", NamedTextColor.RED));
            return;
        }

        nicknames.reset(player);
        refreshOnline(player);
        player.sendMessage(Component.text("Nickname removed.", NamedTextColor.WHITE));
    }

    private void removeOther(Player player, String targetName) {
        if (!canManageOthers(player)) {
            return;
        }
        Target target = resolveTarget(targetName);
        if (target == null) {
            player.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }
        if (!nicknames.remove(target.uuid())) {
            player.sendMessage(Component.text(
                    target.name() + " does not have a nickname set.", NamedTextColor.RED));
            return;
        }

        Player online = Bukkit.getPlayer(target.uuid());
        if (online != null) {
            nicknames.reset(online);
            refreshOnline(online);
        }
        player.sendMessage(Component.text(
                "Nickname for " + target.name() + " removed.", NamedTextColor.WHITE));
    }

    private boolean canManageOthers(Player player) {
        if (roles.hasPermission(player, ADMIN_PERMISSION)) {
            return true;
        }
        player.sendMessage(Component.text(
                "You do not have permission to change other players' nicknames.",
                NamedTextColor.RED));
        return false;
    }

    private boolean validateName(Player player, String nickname) {
        if (!NicknameManager.isValidName(nickname)) {
            player.sendMessage(Component.text(
                    "Nicknames must be 1-16 visible characters using letters, numbers, and underscores. "
                            + "Legacy color codes like &4&l are allowed.",
                    NamedTextColor.RED));
            return false;
        }
        return true;
    }

    private void refreshOnline(Player player) {
        nicknames.apply(player);
        afk.refresh(player);
        tablist.updateAll();
    }

    private Target resolveTarget(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online == null) {
            for (Player candidate : Bukkit.getOnlinePlayers()) {
                if (candidate.getName().equalsIgnoreCase(name)) {
                    online = candidate;
                    break;
                }
            }
        }
        if (online != null) {
            return new Target(online.getUniqueId(), online.getName());
        }
        ProfileManager.ProfileData profile = profiles.findByName(name);
        if (profile != null) {
            String displayName = profile.name() != null && !profile.name().isBlank()
                    ? profile.name()
                    : name;
            return new Target(profile.uuid(), displayName);
        }
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached != null && cached.getName() != null) {
            return new Target(cached.getUniqueId(), cached.getName());
        }
        return null;
    }

    private void sendUsage(Player player) {
        player.sendMessage(Component.text(
                "Usage: /name set <nickname>, /name remove, /name set <player> <nickname>, "
                        + "or /name remove <player>",
                NamedTextColor.RED));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (!(source.getSender() instanceof Player player) || !roles.hasPermission(player, PERMISSION)) {
            return List.of();
        }

        if (args.length == 1) {
            String current = args[0].toLowerCase(Locale.ROOT);
            return List.of("set", "remove").stream()
                    .filter(option -> option.startsWith(current))
                    .toList();
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("remove")
                && roles.hasPermission(player, ADMIN_PERMISSION)) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
        }

        return List.of();
    }

    private record Target(UUID uuid, String name) {
    }
}
