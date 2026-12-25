package postworlddiary.c0ral.discord;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /discord configure opens the Discord setup dialog, /discord disable|enable hides or shows a
 * player's mirrored chat messages, and /discord shows integration status.
 */
public final class DiscordCommand implements BasicCommand {

    private static final String ADMIN_PERMISSION = "c0ral.discord.admin";

    private final C0ralPlugin plugin;
    private final DiscordManager discord;
    private final RoleManager roles;
    private final DiscordSetupDialog setupDialog;

    public DiscordCommand(C0ralPlugin plugin, DiscordManager discord, RoleManager roles,
                          DiscordSetupDialog setupDialog) {
        this.plugin = plugin;
        this.discord = discord;
        this.roles = roles;
        this.setupDialog = setupDialog;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (args.length >= 1) {
            String subcommand = args[0].toLowerCase(Locale.ROOT);
            if (subcommand.equals("configure") || subcommand.equals("setup")
                    || subcommand.equals("config")) {
                handleConfigure(sender);
                return;
            }
            if (subcommand.equals("disable") || subcommand.equals("off")
                    || subcommand.equals("hide")) {
                handlePrivacy(sender, true);
                return;
            }
            if (subcommand.equals("enable") || subcommand.equals("on")
                    || subcommand.equals("show")) {
                handlePrivacy(sender, false);
                return;
            }
            if (subcommand.equals("status")) {
                handleStatus(sender);
                return;
            }
            if (subcommand.equals("silence")) {
                handleSilence(sender);
                return;
            }
            sendUsage(sender);
            return;
        }
        handleStatus(sender);
    }

    private void handleConfigure(CommandSender sender) {
        if (!roles.hasPermission(sender, ADMIN_PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to configure Discord integration.",
                    NamedTextColor.RED));
            return;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text(
                    "Only players can open /discord configure. Edit discord.* in config.yml from "
                            + "the console.",
                    NamedTextColor.RED));
            return;
        }
        setupDialog.open(player);
    }

    private void handlePrivacy(CommandSender sender, boolean hidden) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text(
                    "Only players can choose whether their messages are hidden from Discord.",
                    NamedTextColor.RED));
            return;
        }
        discord.setHidden(player.getUniqueId(), hidden);
        String suffix = discord.isActive() ? "" : " (Discord integration is currently disabled.)";
        if (hidden) {
            player.sendMessage(brand(
                    " your chat messages will now be hidden from Discord." + suffix,
                    NamedTextColor.GREEN));
        } else {
            player.sendMessage(brand(
                    " your chat messages will now be shown on Discord again." + suffix,
                    NamedTextColor.GREEN));
        }
    }

    private void handleStatus(CommandSender sender) {
        if (discord.isSilenced()) {
            sender.sendMessage(brand(" Discord integration is silenced. The bot is temporarily "
                    + "disconnected. Run /discord silence to reconnect.", NamedTextColor.WHITE));
        } else if (discord.isActive()) {
            if (discord.isWebhookMode()) {
                sender.sendMessage(brand(" Discord integration is enabled in webhook mode. "
                        + "Discord /list and /recent require a bot token.", NamedTextColor.GREEN));
            } else {
                String connection = discord.isGatewayReady() ? "connected" : "connecting";
                sender.sendMessage(brand(" Discord integration is enabled (" + connection + "). Channel: "
                        + discord.channelDisplay() + " in " + discord.guildDisplay() + ".",
                        NamedTextColor.GREEN));
            }
            if (discord.isChatMirroringActive()) {
                sender.sendMessage(brand(" Chat mirroring is on. Players can run /discord disable "
                        + "to hide their messages.", NamedTextColor.WHITE));
            } else {
                sender.sendMessage(brand(" Chat mirroring is off.", NamedTextColor.WHITE));
            }
        } else {
            sender.sendMessage(brand(" Discord integration is disabled.", NamedTextColor.WHITE));
        }
        if (sender instanceof Player player) {
            if (discord.isHidden(player.getUniqueId())) {
                sender.sendMessage(brand(" Your messages are hidden from Discord. ", NamedTextColor.WHITE)
                        .append(actionButton("/discord enable", "[Show my messages]",
                                "Click to show your chat messages on Discord again")));
            } else {
                sender.sendMessage(brand(" Your messages are shown on Discord when mirroring is on. ",
                        NamedTextColor.WHITE)
                        .append(actionButton("/discord disable", "[Hide my messages]",
                                "Click to hide your chat messages from Discord")));
            }
        }
    }

    private void handleSilence(CommandSender sender) {
        if (!roles.hasPermission(sender, ADMIN_PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to silence the Discord bot.",
                    NamedTextColor.RED));
            return;
        }
        boolean nowSilenced = discord.toggleSilence();
        if (nowSilenced) {
            sender.sendMessage(brand(" Discord bot silenced. It is temporarily disconnected until "
                    + "you run /discord silence again.", NamedTextColor.GREEN));
        } else {
            sender.sendMessage(brand(" Discord bot re-enabled.", NamedTextColor.GREEN));
        }
    }

    private static Component actionButton(String command, String label, String hover) {
        return Component.text(label, NamedTextColor.GREEN)
                .clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(Component.text(hover, NamedTextColor.GRAY)));
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(brand(" usage: /discord [status|disable|enable|configure|silence]",
                NamedTextColor.WHITE));
        if (roles.hasPermission(sender, ADMIN_PERMISSION)) {
            sender.sendMessage(brand(" admins: /discord configure opens the Discord setup dialog, "
                    + "/discord silence disconnects or reconnects the bot.", NamedTextColor.WHITE));
        }
    }

    private static Component brand(String text, NamedTextColor color) {
        return Component.text("c0ral", C0ralColors.BRAND).append(Component.text(text, color));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        CommandSender sender = source.getSender();
        List<String> options = new ArrayList<>();
        options.add("status");
        options.add("disable");
        options.add("enable");
        if (roles.hasPermission(sender, ADMIN_PERMISSION)) {
            options.add("configure");
            options.add("setup");
            options.add("silence");
        }
        return options.stream()
                .filter(value -> value.startsWith(prefix))
                .toList();
    }
}
