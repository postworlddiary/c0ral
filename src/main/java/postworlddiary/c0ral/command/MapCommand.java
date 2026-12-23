package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /map opens the configured BlueMap or Dynmap website link. Admins configure it in-game with
 * /map setup (or /map configure) when one of those map plugins is installed.
 */
public final class MapCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.map";
    private static final String ADMIN_PERMISSION = "c0ral.map.admin";

    private final C0ralPlugin plugin;
    private final RoleManager roles;
    private final MapSetupDialog setupDialog;

    public MapCommand(C0ralPlugin plugin, RoleManager roles, MapSetupDialog setupDialog) {
        this.plugin = plugin;
        this.roles = roles;
        this.setupDialog = setupDialog;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        String detected = detectedMapPlugin();
        if (detected == null) {
            sender.sendMessage(Component.text(
                    "No map plugin detected. Install BlueMap or Dynmap to use /map.",
                    NamedTextColor.RED));
            return;
        }

        if (args.length >= 1) {
            String subcommand = args[0].toLowerCase(Locale.ROOT);
            if (subcommand.equals("setup") || subcommand.equals("configure")) {
                if (!roles.hasPermission(sender, ADMIN_PERMISSION)) {
                    sender.sendMessage(Component.text(
                            "You do not have permission to configure /map.", NamedTextColor.RED));
                    return;
                }
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Component.text(
                            "Only players can open /map setup. Set map.url in config.yml from the console.",
                            NamedTextColor.RED));
                    return;
                }
                setupDialog.open(player);
                return;
            }
            sendUsage(sender);
            return;
        }

        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /map.", NamedTextColor.RED));
            return;
        }

        String url = plugin.getConfig().getString("map.url", "");
        if (url == null || url.isBlank()) {
            sender.sendMessage(Component.text(
                    "The map link has not been set up yet. Ask an admin to run /map setup.",
                    NamedTextColor.RED));
            return;
        }

        Component link = Component.text(url, NamedTextColor.AQUA)
                .decorate(TextDecoration.UNDERLINED)
                .clickEvent(ClickEvent.openUrl(url))
                .hoverEvent(HoverEvent.showText(
                        Component.text("Click to open the map: " + url, NamedTextColor.GRAY)));
        Component message = Component.text("c0ral", C0ralColors.BRAND)
                .append(Component.text(" map (" + detected + "): ", NamedTextColor.GOLD))
                .append(link);
        sender.sendMessage(message);
    }

    private static String detectedMapPlugin() {
        for (Plugin candidate : Bukkit.getPluginManager().getPlugins()) {
            if (!candidate.isEnabled()) {
                continue;
            }
            String name = candidate.getName();
            if (name.equalsIgnoreCase("BlueMap") || name.equalsIgnoreCase("Dynmap")) {
                return name;
            }
        }
        return null;
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(Component.text(
                "Usage: /map (opens the map) or /map setup (admin link form)",
                NamedTextColor.RED));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        if (!roles.hasPermission(source.getSender(), ADMIN_PERMISSION)) {
            return List.of();
        }
        return List.of("setup", "configure").stream()
                .filter(value -> value.startsWith(prefix))
                .toList();
    }
}
