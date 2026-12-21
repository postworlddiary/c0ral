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
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.tablist.TablistManager;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * /role &lt;username&gt; [role|list] shows a player's role, lists configured roles, or assigns a
 * role from roles.json without restarting the server.
 */
public final class RoleCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.admin.roles";

    private final RoleManager roles;
    private final NicknameManager nicknames;
    private final AfkManager afk;
    private final TablistManager tablist;

    public RoleCommand(RoleManager roles, NicknameManager nicknames, AfkManager afk,
                       TablistManager tablist) {
        this.roles = roles;
        this.nicknames = nicknames;
        this.afk = afk;
        this.tablist = tablist;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();

        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /role.", NamedTextColor.RED));
            return;
        }

        if (args.length == 0 || args.length > 2) {
            sendUsage(sender);
            return;
        }

        if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
            List<String> names = roles.roleNames();
            sender.sendMessage(Component.text("Roles: ", NamedTextColor.GOLD)
                    .append(Component.text(String.join(", ", names), NamedTextColor.WHITE)));
            return;
        }

        String name = args[0];
        Player online = Bukkit.getPlayerExact(name);
        OfflinePlayer target = online;
        if (target == null) {
            target = Bukkit.getOfflinePlayerIfCached(name);
        }
        if (target == null) {
            sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
            return;
        }

        UUID uuid = target.getUniqueId();
        if (args.length == 1) {
            sender.sendMessage(Component.text(name + " has role " + roles.getRoleName(uuid) + ".",
                    NamedTextColor.GRAY));
            return;
        }

        String requested = args[1].toLowerCase(Locale.ROOT);
        if (!roles.setRole(uuid, requested)) {
            sender.sendMessage(Component.text("Unknown role " + args[1] + ". Available: "
                    + String.join(", ", roles.roleNames()), NamedTextColor.RED));
            return;
        }

        if (online != null) {
            nicknames.apply(online);
            afk.refresh(online);
            tablist.updateAll();
        }

        sender.sendMessage(Component.text("Role for " + name + " set to " + requested + ".",
                NamedTextColor.GREEN));
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(Component.text("Usage: /role <username> [role] or /role list",
                NamedTextColor.RED));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> names = new ArrayList<>();
            if ("list".startsWith(prefix)) {
                names.add("list");
            }
            for (Player player : Bukkit.getOnlinePlayers()) {
                names.add(player.getName());
            }
            names.sort(String.CASE_INSENSITIVE_ORDER);
            return names.stream()
                    .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .toList();
        }

        if (args.length == 2 && !args[0].equalsIgnoreCase("list")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return roles.roleNames().stream()
                    .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .toList();
        }

        return List.of();
    }
}
