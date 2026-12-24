package postworlddiary.c0ral.afk;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /afk [reason] toggles AFK manually. /afk auto [on|off] turns automatic AFK on or off for
 * the player.
 */
public final class AfkCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.afk";

    private final AfkManager afk;
    private final RoleManager roles;

    public AfkCommand(AfkManager afk, RoleManager roles) {
        this.afk = afk;
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();

        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /afk.", NamedTextColor.RED));
            return;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use /afk.", NamedTextColor.RED));
            return;
        }

        if (args.length >= 1 && args[0].equalsIgnoreCase("auto")) {
            handleAuto(player, args);
            return;
        }

        String reason = args.length == 0 ? null : String.join(" ", args);
        afk.toggle(player, reason);
    }

    private void handleAuto(Player player, String[] args) {
        if (args.length > 2) {
            sendAutoUsage(player);
            return;
        }

        boolean enabled;
        if (args.length == 1) {
            enabled = !roles.isAutoAfkEnabled(player.getUniqueId());
        } else if (args[1].equalsIgnoreCase("on")) {
            enabled = true;
        } else if (args[1].equalsIgnoreCase("off")) {
            enabled = false;
        } else {
            sendAutoUsage(player);
            return;
        }

        roles.setAutoAfkEnabled(player.getUniqueId(), enabled);
        if (enabled) {
            afk.resetActivity(player);
        }
        player.sendMessage(Component.text(
                enabled
                        ? "Automatic AFK is now on. You will be marked AFK after "
                                + afk.autoAfkMinutes() + " minutes of inactivity."
                        : "Automatic AFK is now off.",
                enabled ? NamedTextColor.GREEN : NamedTextColor.WHITE));
    }

    private void sendAutoUsage(Player player) {
        player.sendMessage(Component.text("Usage: /afk auto [on|off]", NamedTextColor.RED));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (!roles.hasPermission(source.getSender(), PERMISSION)) {
            return List.of();
        }
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return "auto".startsWith(prefix) ? List.of("auto") : List.of();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("auto")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return List.of("on", "off").stream()
                    .filter(option -> option.startsWith(prefix))
                    .toList();
        }
        return List.of();
    }
}
