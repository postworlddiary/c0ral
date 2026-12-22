package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import postworlddiary.c0ral.afk.AfkManager;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.tablist.TablistManager;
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
import java.util.UUID;

/**
 * /visitor &lt;username&gt; [on|off] — puts a player into or out of visitor mode (the
 * whitelist-without-whitelist adventure restriction new players start in).
 */
public final class VisitorCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.visitor";

    private final RoleManager roles;
    private final NicknameManager nicknames;
    private final AfkManager afk;
    private final TablistManager tablist;

    public VisitorCommand(RoleManager roles, NicknameManager nicknames, AfkManager afk,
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
                    "You do not have permission to use /visitor.", NamedTextColor.RED));
            return;
        }
        if (!roles.isVisitorModeEnabled()) {
            sender.sendMessage(Component.text(
                    "Visitor mode is disabled. Enable it in /c0ral setup or set visitor-mode.enabled: true in config.yml.",
                    NamedTextColor.RED));
            return;
        }

        if (args.length < 1 || args.length > 2) {
            sendUsage(sender);
            return;
        }

        if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
            List<String> visitors = roles.visitorNames();
            if (visitors.isEmpty()) {
                sender.sendMessage(Component.text("There are no visitors.", NamedTextColor.GRAY));
            } else {
                sender.sendMessage(Component.text("Visitors (" + visitors.size() + "): ", NamedTextColor.BLUE)
                        .append(Component.text(String.join(", ", visitors), NamedTextColor.WHITE)));
            }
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
            String status = roles.isVisitor(uuid) ? "is a visitor" : "is not a visitor";
            sender.sendMessage(Component.text(name + " " + status + ".", NamedTextColor.GRAY));
            return;
        }

        boolean enable;
        if (args[1].equalsIgnoreCase("on")) {
            enable = true;
        } else if (args[1].equalsIgnoreCase("off")) {
            enable = false;
        } else {
            sendUsage(sender);
            return;
        }

        roles.setVisitor(uuid, enable, online);
        if (enable) {
            roles.ensureWhitelisted(target);
        }

        if (online != null) {
            nicknames.apply(online);
            afk.refresh(online);
            tablist.updateAll();
            online.sendMessage(Component.text(
                    enable ? "You are now in visitor mode." : "You are no longer in visitor mode.",
                    enable ? NamedTextColor.GRAY : NamedTextColor.GREEN));
        }

        sender.sendMessage(Component.text(
                "Visitor mode " + (enable ? "enabled" : "disabled") + " for " + name + ".",
                NamedTextColor.GREEN));
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(Component.text("Usage: /visitor <username> [on|off] or /visitor list",
                NamedTextColor.RED));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (!roles.isVisitorModeEnabled()) {
            return List.of();
        }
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

        if (args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return List.of("on", "off").stream()
                    .filter(value -> value.startsWith(prefix))
                    .toList();
        }

        return List.of();
    }
}
