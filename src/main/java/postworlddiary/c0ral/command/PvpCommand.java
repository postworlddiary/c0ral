package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /pvp toggles player-vs-player combat on or off. /pvp on and /pvp off still work too.
 */
public final class PvpCommand implements BasicCommand {

    private final C0ralPlugin plugin;
    private final RoleManager roles;

    public PvpCommand(C0ralPlugin plugin, RoleManager roles) {
        this.plugin = plugin;
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use /pvp.", NamedTextColor.RED));
            return;
        }

        if (!plugin.getConfig().getBoolean("pvp.enabled", true)) {
            player.sendMessage(Component.text(
                    "The c0ral opt-in PvP system is disabled on this server. Normal vanilla PvP is active.",
                    NamedTextColor.RED));
            return;
        }

        if (args.length == 0) {
            boolean enabled = !roles.isPvpEnabled(player.getUniqueId());
            roles.setPvpEnabled(player.getUniqueId(), enabled);
            player.sendMessage(Component.text(
                    enabled
                            ? "PvP enabled. Other players can damage you, but you will respawn "
                            + "where you die and keep your items, XP, and hunger."
                            : "PvP disabled. Other players cannot damage you.",
                    NamedTextColor.GREEN));
            return;
        }

        if (args.length != 1) {
            sendUsage(player);
            return;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "on" -> {
                boolean changed = roles.setPvpEnabled(player.getUniqueId(), true);
                player.sendMessage(Component.text(
                        changed
                                ? "PvP enabled. Other players can damage you, but you will respawn "
                                + "where you die and keep your items, XP, and hunger."
                                : "PvP is already on.",
                        changed ? NamedTextColor.GREEN : NamedTextColor.WHITE));
            }
            case "off" -> {
                boolean changed = roles.setPvpEnabled(player.getUniqueId(), false);
                player.sendMessage(Component.text(
                        changed ? "PvP disabled. Other players cannot damage you." : "PvP is already off.",
                        changed ? NamedTextColor.GREEN : NamedTextColor.WHITE));
            }
            default -> sendUsage(player);
        }
    }

    private void sendUsage(Player player) {
        player.sendMessage(Component.text("Usage: /pvp (toggles PvP) or /pvp on|off", NamedTextColor.RED));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return List.of("on", "off").stream()
                .filter(value -> value.startsWith(prefix))
                .toList();
    }
}
