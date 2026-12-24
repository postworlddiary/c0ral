package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.notify.NotificationManager;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /dnd toggles do not disturb for staff system notifications. /dnd on and /dnd off also work.
 */
public final class DndCommand implements BasicCommand {

    private final NotificationManager notifications;

    public DndCommand(NotificationManager notifications) {
        this.notifications = notifications;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use /dnd.", NamedTextColor.RED));
            return;
        }

        boolean muted;
        if (args.length == 0) {
            muted = notifications.toggle(player.getUniqueId());
        } else if (args.length == 1) {
            String value = args[0].toLowerCase(Locale.ROOT);
            if (value.equals("on")) {
                notifications.setDnd(player.getUniqueId(), true);
                muted = true;
            } else if (value.equals("off")) {
                notifications.setDnd(player.getUniqueId(), false);
                muted = false;
            } else {
                sendUsage(player);
                return;
            }
        } else {
            sendUsage(player);
            return;
        }

        player.sendMessage(Component.text(
                muted ? "Do not disturb is now on. Staff system notifications are muted."
                        : "Do not disturb is now off. Staff system notifications are enabled.",
                muted ? NamedTextColor.GRAY : NamedTextColor.GREEN));
    }

    private void sendUsage(Player player) {
        player.sendMessage(Component.text("Usage: /dnd [on|off]", NamedTextColor.RED));
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return List.of("on", "off").stream()
                .filter(option -> option.startsWith(prefix))
                .toList();
    }
}
