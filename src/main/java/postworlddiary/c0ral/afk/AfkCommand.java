package postworlddiary.c0ral.afk;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import postworlddiary.c0ral.roles.RoleManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * /afk [reason] — Essentials-style AFK toggle.
 */
public final class AfkCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.afk";

    private final AfkManager afk;
    private final RoleManager roles;

    public AfkCommand(AfkManager afk, RoleManager roles) {
        this.afk = afk;
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();

        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /afk.", NamedTextColor.RED));
            return;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use /afk.", NamedTextColor.RED));
            return;
        }

        String reason = args.length == 0 ? null : String.join(" ", args);
        afk.toggle(player, reason);
    }
}
