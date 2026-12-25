package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.update.UpdateChecker;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /c0ral (alias /coral) shows the c0ral help page, or runs /c0ral update and /c0ral setup.
 */
public final class C0ralHelpCommand implements BasicCommand {

    private static final String UPDATE_PERMISSION = "c0ral.admin.update";
    private static final String SETUP_PERMISSION = "c0ral.admin.setup";

    private final C0ralPlugin plugin;
    private final RoleManager roles;
    private final UpdateChecker updateChecker;
    private final C0ralSetupDialog setupDialog;
    private final AboutCommand aboutCommand;

    public C0ralHelpCommand(C0ralPlugin plugin, RoleManager roles, UpdateChecker updateChecker,
                            C0ralSetupDialog setupDialog, AboutCommand aboutCommand) {
        this.plugin = plugin;
        this.roles = roles;
        this.updateChecker = updateChecker;
        this.setupDialog = setupDialog;
        this.aboutCommand = aboutCommand;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        boolean visitorModeEnabled = roles.isVisitorModeEnabled();
        if (args.length >= 1) {
            String subcommand = args[0].toLowerCase(Locale.ROOT);
            if (subcommand.equals("about")) {
                aboutCommand.show(sender);
                return;
            }
            if (isPageNumber(subcommand)) {
                showHelp(sender, visitorModeEnabled, parsePage(subcommand));
                return;
            }
            if (subcommand.equals("help")) {
                if (args.length >= 2) {
                    String target = args[1].toLowerCase(Locale.ROOT);
                    if (isPageNumber(target)) {
                        showHelp(sender, visitorModeEnabled, parsePage(target));
                        return;
                    }
                    Component page = C0ralHelp.helpForTopic(args[1], visitorModeEnabled);
                    if (page != null) {
                        sender.sendMessage(page);
                    } else {
                        sender.sendMessage(brand(" no help page for '" + args[1]
                                + "'. Run /c0ral for the command list.", NamedTextColor.RED));
                    }
                    return;
                }
                showHelp(sender, visitorModeEnabled, 1);
                return;
            }
            if (subcommand.equals("update")) {
                handleUpdate(sender);
                return;
            }
            if (subcommand.equals("setup")) {
                handleSetup(sender);
                return;
            }
        }
        showHelp(sender, visitorModeEnabled, 1);
    }

    private static boolean isPageNumber(String value) {
        if (value == null || value.isEmpty() || value.length() > 4) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (!Character.isDigit(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static int parsePage(String value) {
        try {
            return Math.max(1, Integer.parseInt(value));
        } catch (NumberFormatException ex) {
            return 1;
        }
    }

    private void showHelp(CommandSender sender, boolean visitorModeEnabled, int page) {
        if (sender instanceof Player || page > 1) {
            sender.sendMessage(C0ralHelp.component(visitorModeEnabled, page));
            return;
        }
        int pageCount = C0ralHelp.pageCount(visitorModeEnabled);
        for (int current = 1; current <= pageCount; current++) {
            sender.sendMessage(C0ralHelp.component(visitorModeEnabled, current));
        }
    }

    private void handleSetup(CommandSender sender) {
        if (!roles.hasPermission(sender, SETUP_PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /c0ral setup.", NamedTextColor.RED));
            return;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text(
                    "Only players can open /c0ral setup. Edit config.yml from the console.",
                    NamedTextColor.RED));
            return;
        }
        setupDialog.open(player);
    }

    private void handleUpdate(CommandSender sender) {
        if (!roles.hasPermission(sender, UPDATE_PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /c0ral update.", NamedTextColor.RED));
            return;
        }

        sender.sendMessage(brand(" checking for updates...", NamedTextColor.WHITE));
        try {
            updateChecker.refresh(info -> {
                if (info == null) {
                    if (updateChecker.lastCheckFailed()) {
                        sender.sendMessage(brand(" could not check for updates. See console.",
                                NamedTextColor.RED));
                    } else {
                        sender.sendMessage(brand(" is already on the latest version ("
                                + plugin.getPluginMeta().getVersion() + ").", NamedTextColor.GREEN));
                    }
                    return;
                }

                if (!info.canInstall()) {
                    sender.sendMessage(brand(" " + info.version()
                            + " is available, but it has no verified jar asset. Open:", NamedTextColor.WHITE));
                    Component link = Component.text(info.url(), NamedTextColor.WHITE)
                            .decorate(TextDecoration.UNDERLINED)
                            .clickEvent(ClickEvent.openUrl(info.url()))
                            .hoverEvent(HoverEvent.showText(
                                    Component.text("Click to open: " + info.url(), NamedTextColor.GRAY)));
                    sender.sendMessage(link);
                    return;
                }

                sender.sendMessage(brand(" downloading and verifying " + info.version() + "...",
                        NamedTextColor.WHITE));
                updateChecker.downloadAndInstall(info, result -> sender.sendMessage(brand(
                        " " + result.message(),
                        result.success() ? NamedTextColor.GREEN : NamedTextColor.RED)));
            });
        } catch (LinkageError ex) {
            plugin.getLogger().warning("c0ral update check failed because the plugin jar changed "
                    + "while the server was running: " + ex);
            sender.sendMessage(brand(" update failed because the server is still using an older jar. "
                    + "Restart the server, then try again.", NamedTextColor.RED));
        }
    }

    private static Component brand(String text, NamedTextColor color) {
        return Component.text("c0ral", C0ralColors.BRAND)
                .append(Component.text(text, color));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return List.of("about", "help", "update", "setup").stream()
                    .filter(value -> value.startsWith(prefix))
                    .toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("help")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> topics = new java.util.ArrayList<>(C0ralHelp.topicNames());
            topics.addAll(List.of("role", "roles", "moderation", "mod", "c0ral", "coral"));
            return topics.stream()
                    .distinct()
                    .filter(value -> value.startsWith(prefix))
                    .sorted()
                    .toList();
        }
        return List.of();
    }
}
