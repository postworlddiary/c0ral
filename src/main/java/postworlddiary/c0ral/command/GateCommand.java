package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /gate open|close toggles the server whitelist. Gate open means the whitelist is off so new
 * players can join as visitors; gate closed means the whitelist is on while visitors stay allowed.
 */
public final class GateCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.visitor";

    private final RoleManager roles;

    public GateCommand(RoleManager roles) {
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /gate.", NamedTextColor.RED));
            return;
        }
        if (!roles.isVisitorModeEnabled()) {
            sender.sendMessage(Component.text(
                    "Visitor mode and its gate are disabled. Use /whitelist on|off or set visitor-mode.enabled: true in config.yml.",
                    NamedTextColor.RED));
            return;
        }

        if (args.length == 0) {
            sendStatus(sender);
            return;
        }
        if (args.length != 1) {
            sendUsage(sender);
            return;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "open" -> {
                Bukkit.setWhitelist(false);
                sender.sendMessage(brand(" gate is open: whitelist is off. "
                        + "New players can join as visitors.", NamedTextColor.GREEN));
            }
            case "close" -> {
                roles.whitelistAllVisitors();
                Bukkit.setWhitelist(true);
                sender.sendMessage(brand(" gate is closed: whitelist is on. "
                        + "Visitors stay whitelisted.", NamedTextColor.GREEN));
            }
            case "status" -> sendStatus(sender);
            default -> sendUsage(sender);
        }
    }

    private void sendStatus(CommandSender sender) {
        boolean closed = Bukkit.hasWhitelist();
        sender.sendMessage(brand(" gate is " + (closed ? "closed" : "open")
                + " (whitelist " + (closed ? "on" : "off") + ").", NamedTextColor.WHITE));
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(Component.text("Usage: /gate open|close", NamedTextColor.RED));
    }

    private static Component brand(String text, NamedTextColor color) {
        return Component.text("c0ral", C0ralColors.BRAND).append(Component.text(text, color));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (!roles.isVisitorModeEnabled() || args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return List.of("open", "close", "status").stream()
                .filter(value -> value.startsWith(prefix))
                .toList();
    }
}
