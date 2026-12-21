package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import postworlddiary.c0ral.roles.RoleManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

/**
 * Essentials-style /tps output using Paper's 1m, 5m, and 15m TPS averages.
 */
public final class TpsCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.tps";

    private final RoleManager roles;

    public TpsCommand(RoleManager roles) {
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        if (!roles.hasPermission(source.getSender(), PERMISSION)) {
            source.getSender().sendMessage(
                    Component.text("You do not have permission to use /tps.", NamedTextColor.RED));
            return;
        }

        double[] tps = Bukkit.getTPS();

        Component message = Component.text("TPS from last 1m, 5m, 15m: ", NamedTextColor.GOLD)
                .append(Component.text(format(tps[0]), NamedTextColor.GREEN))
                .append(Component.text(", ", NamedTextColor.GREEN))
                .append(Component.text(format(tps[1]), NamedTextColor.GREEN))
                .append(Component.text(", ", NamedTextColor.GREEN))
                .append(Component.text(format(tps[2]), NamedTextColor.GREEN));

        source.getSender().sendMessage(message);
    }

    private String format(double tps) {
        return String.format(Locale.ROOT, "%.1f", Math.min(20.0, tps));
    }
}
