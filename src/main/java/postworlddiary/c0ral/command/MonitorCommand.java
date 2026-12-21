package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.monitor.MonitorManager;
import postworlddiary.c0ral.roles.RoleManager;

/**
 * /monitor toggles chest monitoring alerts for staff.
 */
public final class MonitorCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.admin.monitor";

    private final MonitorManager monitor;
    private final RoleManager roles;

    public MonitorCommand(MonitorManager monitor, RoleManager roles) {
        this.monitor = monitor;
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /monitor.", NamedTextColor.RED));
            return;
        }

        boolean enabled = monitor.toggle(sender);
        sender.sendMessage(Component.text("c0ral", C0ralColors.BRAND)
                .append(Component.text(
                        enabled ? " chest monitoring enabled." : " chest monitoring disabled.",
                        enabled ? NamedTextColor.GREEN : NamedTextColor.GRAY)));
    }
}
