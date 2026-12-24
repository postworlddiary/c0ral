package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.moderation.ModerationDuration;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /stop with an optional warned shutdown: /stop warn 5m broadcasts a shutdown notice and stops
 * the server when the timer ends.
 */
public final class StopCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.admin.stop";

    private final C0ralPlugin plugin;
    private final RoleManager roles;
    private BukkitTask pendingTask;

    public StopCommand(C0ralPlugin plugin, RoleManager roles) {
        this.plugin = plugin;
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /stop.", NamedTextColor.RED));
            return;
        }

        if (args.length == 0) {
            cancelPending();
            sender.sendMessage(Component.text("Stopping the server.", NamedTextColor.WHITE));
            plugin.getServer().shutdown();
            return;
        }

        String subcommand = args[0].toLowerCase(Locale.ROOT);
        if (subcommand.equals("cancel")) {
            if (pendingTask == null) {
                sender.sendMessage(Component.text("No shutdown is scheduled.", NamedTextColor.RED));
                return;
            }
            String issuer = issuer(sender);
            cancelPending();
            Component message = Component.text("Scheduled shutdown cancelled by ", NamedTextColor.GREEN)
                    .append(Component.text(issuer, NamedTextColor.WHITE))
                    .append(Component.text(".", NamedTextColor.GREEN));
            broadcast(message);
            return;
        }

        if (!subcommand.equals("warn") || args.length < 2) {
            sendUsage(sender);
            return;
        }

        Long millis = ModerationDuration.parse(args[1]);
        if (millis == null) {
            sender.sendMessage(Component.text(
                    "Invalid duration. Examples: 30s, 5m, 5hr, 1d1hr2m.", NamedTextColor.RED));
            return;
        }

        if (pendingTask != null) {
            pendingTask.cancel();
            pendingTask = null;
        }

        long delayTicks = Math.max(1L, Math.min(Long.MAX_VALUE / 2, millis / 50L));
        String issuer = issuer(sender);
        Component message = Component.text("Shutdown initiated by ", NamedTextColor.GRAY)
                .append(Component.text(issuer, NamedTextColor.WHITE))
                .append(Component.text(". Server offline in ", NamedTextColor.GRAY))
                .append(Component.text(ModerationDuration.format(millis), NamedTextColor.WHITE))
                .append(Component.text(".", NamedTextColor.GRAY));
        broadcast(message);

        pendingTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            pendingTask = null;
            plugin.getServer().shutdown();
        }, delayTicks);
    }

    private void cancelPending() {
        if (pendingTask != null) {
            pendingTask.cancel();
            pendingTask = null;
        }
    }

    private void broadcast(Component message) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            online.sendMessage(message);
        }
        Bukkit.getConsoleSender().sendMessage(message);
    }

    private static String issuer(CommandSender sender) {
        return sender instanceof Player player ? player.getName() : "Console";
    }

    private static void sendUsage(CommandSender sender) {
        sender.sendMessage(Component.text(
                "Usage: /stop, /stop warn <duration>, or /stop cancel", NamedTextColor.RED));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return List.of("warn", "cancel").stream()
                    .filter(value -> value.startsWith(prefix))
                    .toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("warn")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return List.of("30s", "1m", "5m", "15m", "1hr").stream()
                    .filter(value -> value.startsWith(prefix))
                    .toList();
        }
        return List.of();
    }
}
