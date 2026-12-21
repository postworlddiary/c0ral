package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import postworlddiary.c0ral.roles.RoleManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * /amnesia floods every player's chat with blank lines and then confirms that chat was cleared.
 */
public final class AmnesiaCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.amnesia";
    private static final int BLANK_LINES = 60;

    private final RoleManager roles;

    public AmnesiaCommand(RoleManager roles) {
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        clear(source.getSender());
    }

    /**
     * Clears chat for everyone. Returns false when the sender lacks permission.
     */
    public boolean clear(CommandSender sender) {
        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /amnesia.", NamedTextColor.RED));
            return false;
        }

        Component cleared = Component.text("Your chat has been cleared.", NamedTextColor.GREEN);

        for (Player player : Bukkit.getOnlinePlayers()) {
            for (int i = 0; i < BLANK_LINES; i++) {
                // A space is used instead of an empty component so clients always render a blank line.
                player.sendMessage(Component.space());
            }
            player.sendMessage(cleared);
        }
        return true;
    }
}
