package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import postworlddiary.c0ral.backup.BackupManager;
import postworlddiary.c0ral.roles.RoleManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /backup [create|list|setup] — manual backups and backup warning settings for admins.
 */
public final class BackupCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.backup";
    private static final int MAX_LIST = 15;

    private final BackupManager backups;
    private final RoleManager roles;
    private final BackupSetupDialog setupDialog;

    public BackupCommand(BackupManager backups, RoleManager roles, BackupSetupDialog setupDialog) {
        this.backups = backups;
        this.roles = roles;
        this.setupDialog = setupDialog;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();

        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /backup.", NamedTextColor.RED));
            return;
        }

        if (args.length == 0
                || args[0].equalsIgnoreCase("create")
                || args[0].equalsIgnoreCase("now")
                || args[0].equalsIgnoreCase("run")) {
            backups.startManualBackup(sender);
            return;
        }

        if (args[0].equalsIgnoreCase("setup")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Component.text(
                        "Only players can open /backup setup.", NamedTextColor.RED));
                return;
            }
            setupDialog.open(player);
            return;
        }

        if (args[0].equalsIgnoreCase("list")) {
            listBackups(sender);
            return;
        }

        sendUsage(sender);
    }

    private void listBackups(CommandSender sender) {
        List<Path> files = backups.listBackups();
        if (files.isEmpty()) {
            sender.sendMessage(Component.text("No backups found.", NamedTextColor.WHITE));
            return;
        }

        sender.sendMessage(Component.text("Backups (" + files.size() + "):", NamedTextColor.WHITE));
        int count = Math.min(MAX_LIST, files.size());
        for (int i = 0; i < count; i++) {
            Path file = files.get(i);
            long size = 0L;
            try {
                size = Files.size(file);
            } catch (IOException ignored) {
                // Leave size at 0 for unreadable files.
            }
            sender.sendMessage(Component.text(" - ", NamedTextColor.DARK_GRAY)
                    .append(Component.text(file.getFileName().toString(), NamedTextColor.WHITE))
                    .append(Component.text(" (" + BackupManager.humanSize(size)
                            + ", " + backups.formatTimestamp(file) + ")", NamedTextColor.GRAY)));
        }
        if (files.size() > count) {
            sender.sendMessage(Component.text(
                    " ... and " + (files.size() - count) + " more.", NamedTextColor.GRAY));
        }
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(Component.text("Usage: /backup [create|list|setup]", NamedTextColor.RED));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return List.of("create", "list", "setup").stream()
                    .filter(option -> option.startsWith(prefix))
                    .toList();
        }
        return List.of();
    }
}
