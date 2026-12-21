package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import postworlddiary.c0ral.afk.AfkManager;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.tablist.TablistManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /name set &lt;nickname&gt; and /name remove.
 */
public final class NameCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.name";

    private final NicknameManager nicknames;
    private final TablistManager tablist;
    private final AfkManager afk;
    private final RoleManager roles;

    public NameCommand(NicknameManager nicknames, TablistManager tablist, AfkManager afk,
                       RoleManager roles) {
        this.nicknames = nicknames;
        this.tablist = tablist;
        this.afk = afk;
        this.roles = roles;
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
            case "remove" -> handleRemove(player);
            default -> sendUsage(player);
        }
    }

    private void handleSet(Player player, String[] args) {
        if (args.length != 2) {
            player.sendMessage(Component.text("Usage: /name set <nickname>", NamedTextColor.RED));
            return;
        }

        String nickname = args[1];
        if (!NicknameManager.isValidName(nickname)) {
            player.sendMessage(Component.text(
                    "Nicknames must be 1-16 characters using only letters, numbers, and underscores.",
                    NamedTextColor.RED));
            return;
        }

        if (!nicknames.isAvailable(nickname, player.getUniqueId())) {
            player.sendMessage(Component.text(
                    "That name is already in use by another player.", NamedTextColor.RED));
            return;
        }

        nicknames.set(player.getUniqueId(), nickname);
        nicknames.apply(player);
        afk.refresh(player);
        tablist.updateAll();

        player.sendMessage(Component.text("Nickname set to ", NamedTextColor.GRAY)
                .append(Component.text(nickname, NamedTextColor.WHITE))
                .append(Component.text(".", NamedTextColor.GRAY)));
    }

    private void handleRemove(Player player) {
        if (!nicknames.remove(player.getUniqueId())) {
            player.sendMessage(Component.text("You do not have a nickname set.", NamedTextColor.RED));
            return;
        }

        nicknames.reset(player);
        afk.refresh(player);
        tablist.updateAll();

        player.sendMessage(Component.text("Nickname removed.", NamedTextColor.GRAY));
    }

    private void sendUsage(Player player) {
        player.sendMessage(Component.text("Usage: /name <set|remove> [nickname]", NamedTextColor.RED));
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

        return List.of();
    }
}
