package postworlddiary.c0ral.command;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.message.MessageManager;
import postworlddiary.c0ral.roles.RoleManager;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * /r &lt;message&gt; replies to the last player you exchanged messages with. Alias: /reply.
 */
public final class ReplyCommand implements BasicCommand {

    private static final String PERMISSION = "c0ral.msg";

    private final C0ralPlugin plugin;
    private final MessageManager messages;
    private final RoleManager roles;

    public ReplyCommand(C0ralPlugin plugin, MessageManager messages, RoleManager roles) {
        this.plugin = plugin;
        this.messages = messages;
        this.roles = roles;
    }

    @Override
    public void execute(@NotNull CommandSourceStack source, @NotNull String[] args) {
        CommandSender sender = source.getSender();
        if (!roles.hasPermission(sender, PERMISSION)) {
            sender.sendMessage(Component.text(
                    "You do not have permission to use /r.", NamedTextColor.RED));
            return;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use /r.", NamedTextColor.RED));
            return;
        }
        if (args.length == 0) {
            player.sendMessage(Component.text("Usage: /r <message>", NamedTextColor.RED));
            return;
        }

        UUID partnerId = messages.lastPartner(player.getUniqueId());
        if (partnerId == null) {
            player.sendMessage(Component.text("You have no one to reply to.", NamedTextColor.RED));
            return;
        }

        Player target = Bukkit.getPlayer(partnerId);
        if (target == null) {
            String name = Bukkit.getOfflinePlayer(partnerId).getName();
            if (name == null || name.isBlank()) {
                name = "that player";
            }
            player.sendMessage(Component.text(name + " is not online. Use /mail " + name
                    + " <message> to send mail.", NamedTextColor.RED));
            return;
        }
        if (target.getUniqueId().equals(player.getUniqueId())) {
            player.sendMessage(Component.text("You cannot message yourself.", NamedTextColor.RED));
            return;
        }

        String message = MsgCommand.joinArgs(args, 0);
        if (message.isBlank()) {
            player.sendMessage(Component.text("Usage: /r <message>", NamedTextColor.RED));
            return;
        }
        int max = Math.max(1, plugin.getConfig().getInt("messages.max-length", 256));
        if (message.length() > max) {
            player.sendMessage(Component.text(
                    "That message is too long (maximum " + max + " characters).", NamedTextColor.RED));
            return;
        }

        messages.send(player, target, message);
    }

    @Override
    public @NotNull Collection<String> suggest(@NotNull CommandSourceStack source, @NotNull String[] args) {
        return List.of();
    }
}
